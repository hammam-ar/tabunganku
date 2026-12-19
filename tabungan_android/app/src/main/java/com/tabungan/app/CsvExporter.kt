package com.tabungan.app

import uniffi.tabungan_core.Category
import uniffi.tabungan_core.Transaction
import uniffi.tabungan_core.Wallet
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CsvExporter {
    fun buildTransactionsCsv(
        transactions: List<Transaction>,
        wallets: List<Wallet>,
        categories: List<Category>
    ): String {
        val walletMap = wallets.associateBy { it.id }
        val categoryMap = categories.associateBy { it.id }
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

        val sb = StringBuilder()
        sb.appendLine("Tanggal,Jenis,Nominal,Biaya Admin,Dompet Asal,Dompet Tujuan,Kategori,Catatan")

        transactions.sortedByDescending { it.transactionDate }.forEach { tx ->
            val date = dateFmt.format(Date(tx.transactionDate * 1000L))
            val kind = when (tx.kind) {
                "income" -> "Pemasukan"
                "expense" -> "Pengeluaran"
                else -> "Transfer"
            }
            val fromWallet = walletMap[tx.walletId]?.name ?: "Dompet #${tx.walletId}"
            val toWallet = tx.toWalletId?.let { walletMap[it]?.name ?: "Dompet #$it" }.orEmpty()
            val category = tx.categoryId?.let { categoryMap[it]?.name }.orEmpty()
            val note = tx.note.orEmpty()

            sb.appendLine(
                listOf(
                    escapeCsv(date),
                    escapeCsv(kind),
                    tx.amount.toString(),
                    tx.adminFee.toString(),
                    escapeCsv(fromWallet),
                    escapeCsv(toWallet),
                    escapeCsv(category),
                    escapeCsv(note)
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    private fun escapeCsv(value: String): String {
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\""
        }
        return value
    }
}
