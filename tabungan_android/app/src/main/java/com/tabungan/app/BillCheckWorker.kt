package com.tabungan.app

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.tabungan.app.ui.AUTO_DEBIT_TAG
import com.tabungan.app.ui.formatRupiah
import uniffi.tabungan_core.TabunganApp
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class BillCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return runCatching {
            NotificationHelper.createChannel(applicationContext)
            val prefs = applicationContext.getSharedPreferences(
                "tabungan_prefs",
                Context.MODE_PRIVATE
            )
            val currencySymbol = prefs.getString("currency_symbol", "Rp") ?: "Rp"
            val dbPath = File(applicationContext.filesDir, "tabungan.db").absolutePath
            val core = TabunganApp(dbPath)
            val now = System.currentTimeMillis() / 1000L
            val dayFmt = SimpleDateFormat("yyyyMMdd", Locale.getDefault())
            val todayKey = dayFmt.format(Date(now * 1000L))

            val currentWallets = core.getWallets(false)
            val currentPending = core.getBills("pending")

            currentPending.forEach { bill ->
                val billDayKey = dayFmt.format(Date(bill.dueDate * 1000L))
                if (billDayKey <= todayKey) {
                    val isAuto = bill.note?.contains(AUTO_DEBIT_TAG) == true
                    if (isAuto) {
                        val targetWalletId = bill.defaultWalletId ?: currentWallets.firstOrNull()?.id
                        if (targetWalletId != null) {
                            val saldo = core.getWalletBalance(targetWalletId)
                            if (saldo >= bill.amount) {
                                val nextDue = if (bill.isRecurring) bill.dueDate + (30L * 86400L) else null
                                core.payBill(bill.id, targetWalletId, now, nextDue)
                                val title = applicationContext.getString(R.string.label_autodebit_berhasil)
                                val msg = applicationContext.getString(
                                    R.string.label_bill_name_formatrupiah_bill_amount_sudah_otomatis_dibayar,
                                    bill.name,
                                    formatRupiah(bill.amount, currencySymbol = currencySymbol)
                                )
                                NoticeStore.addOrUpdate(
                                    applicationContext,
                                    AppNotice(
                                        id = "bill_paid_${bill.id}_$todayKey",
                                        title = title,
                                        message = msg,
                                        isWarning = false
                                    )
                                )
                                NotificationHelper.showBillNotification(
                                    applicationContext,
                                    bill.id.toInt(),
                                    title,
                                    msg
                                )
                            } else {
                                val wName = currentWallets.find { it.id == targetWalletId }?.name
                                    ?: applicationContext.getString(R.string.label_dompet)
                                val title = applicationContext.getString(R.string.label_saldo_tidak_cukup)
                                val msg = applicationContext.getString(
                                    R.string.label_saldo_wname_kurang_untuk_autodebit_bill_name_formatrupiah_bill_amount,
                                    wName,
                                    bill.name,
                                    formatRupiah(bill.amount, currencySymbol = currencySymbol)
                                )
                                NoticeStore.addOrUpdate(
                                    applicationContext,
                                    AppNotice(
                                        id = "bill_fail_${bill.id}_$todayKey",
                                        title = title,
                                        message = msg,
                                        isWarning = true
                                    )
                                )
                                NotificationHelper.showBillNotification(
                                    applicationContext,
                                    bill.id.toInt(),
                                    title,
                                    msg
                                )
                            }
                        }
                    } else {
                        val title = applicationContext.getString(R.string.label_tagihan_jatuh_tempo)
                        val msg = applicationContext.getString(
                            R.string.label_saatnya_bayar_bill_name_sebesar_formatrupiah_bill_amount,
                            bill.name,
                            formatRupiah(bill.amount, currencySymbol = currencySymbol)
                        )
                        NoticeStore.addOrUpdate(
                            applicationContext,
                            AppNotice(
                                id = "bill_due_${bill.id}_$todayKey",
                                title = title,
                                message = msg,
                                isWarning = true
                            )
                        )
                        NotificationHelper.showBillNotification(
                            applicationContext,
                            bill.id.toInt(),
                            title,
                            msg
                        )
                    }
                }
            }

            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "tabungan_bill_check_worker"

        fun schedulePeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<BillCheckWorker>(6, TimeUnit.HOURS)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
