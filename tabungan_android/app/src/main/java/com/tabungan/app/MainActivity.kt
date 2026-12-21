package com.tabungan.app

import com.tabungan.app.R

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.tabungan.app.ui.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch
import uniffi.tabungan_core.Bill
import uniffi.tabungan_core.TabunganApp
import uniffi.tabungan_core.Transaction
import uniffi.tabungan_core.Wallet

data class ConfirmAction(
    val title: String,
    val message: String,
    val confirmLabel: String? = null,
    val isDestructive: Boolean = false,
    val onConfirm: () -> Unit
)

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        NotificationHelper.createChannel(this)
        BillCheckWorker.schedulePeriodic(this)

        val dbPath = File(filesDir, "tabungan.db").absolutePath
        val core = TabunganApp(dbPath)

        if (core.getWallets(includeArchived = false).isEmpty()) {
            val cashLabel = getString(R.string.label_cash)
            core.addWallet(cashLabel, cashLabel, 0L)
        }
        val expenseCategories = core.getCategories("expense", false)
        if (expenseCategories.isEmpty()) {
            core.addCategory(getString(R.string.label_makan), "expense")
            core.addCategory(getString(R.string.label_transport), "expense")
        }
        val billCategoryName = getString(R.string.label_tagihan)
        if (core.getCategories("expense", false).none {
                it.name.equals(billCategoryName, ignoreCase = true)
            }
        ) {
            core.addCategory(billCategoryName, "expense")
        }
        if (core.getCategories("income", false).isEmpty()) {
            core.addCategory(getString(R.string.label_gaji), "income")
        }

        val prefs = getSharedPreferences("tabungan_prefs", Context.MODE_PRIVATE)
        val initialCurrencySymbol = prefs.getString("currency_symbol", "Rp") ?: "Rp"
        CurrencySymbolState.current = initialCurrencySymbol
        if (!prefs.getBoolean("dummy_notices_seeded", false) && NoticeStore.load(this).isEmpty()) {
            val now = System.currentTimeMillis()
            val dummies = listOf(
                AppNotice(
                    "dummy_1",
                    getString(R.string.label_autodebit_berhasil),
                    getString(R.string.label_bill_name_formatrupiah_bill_amount_sudah_otomatis_dibayar, "Spotify Family", formatRupiah(86_000L)),
                    isWarning = false,
                    createdAt = now - 6 * 60_000L
                ),
                AppNotice(
                    "dummy_2",
                    getString(R.string.label_tagihan_jatuh_tempo),
                    getString(R.string.label_saatnya_bayar_bill_name_sebesar_formatrupiah_bill_amount, "Listrik PLN", formatRupiah(250_000L)),
                    isWarning = true,
                    createdAt = now - 5 * 60_000L
                ),
                AppNotice(
                    "dummy_3",
                    getString(R.string.label_saldo_tidak_cukup),
                    getString(R.string.label_saldo_wname_kurang_untuk_autodebit_bill_name_formatrupiah_bill_amount, "GoPay", "Paket Data", formatRupiah(75_000L)),
                    isWarning = true,
                    createdAt = now - 4 * 60_000L
                ),
                AppNotice(
                    "dummy_4",
                    getString(R.string.label_autodebit_berhasil),
                    getString(R.string.label_bill_name_formatrupiah_bill_amount_sudah_otomatis_dibayar, "Biaya Admin BRI", formatRupiah(6_500L)),
                    isWarning = false,
                    createdAt = now - 3 * 60_000L
                ),
                AppNotice(
                    "dummy_5",
                    getString(R.string.label_tagihan_jatuh_tempo),
                    getString(R.string.label_saatnya_bayar_bill_name_sebesar_formatrupiah_bill_amount, "WiFi IndiHome", formatRupiah(350_000L)),
                    isWarning = true,
                    createdAt = now - 2 * 60_000L
                ),
                AppNotice(
                    "dummy_6",
                    getString(R.string.label_autodebit_berhasil),
                    getString(R.string.label_bill_name_formatrupiah_bill_amount_sudah_otomatis_dibayar, "iCloud 50GB", formatRupiah(15_000L)),
                    isWarning = false,
                    createdAt = now - 1 * 60_000L
                ),
                AppNotice(
                    "dummy_7",
                    getString(R.string.label_tagihan_jatuh_tempo),
                    getString(R.string.label_saatnya_bayar_bill_name_sebesar_formatrupiah_bill_amount, "Cicilan Motor", formatRupiah(850_000L)),
                    isWarning = true,
                    createdAt = now
                )
            )
            dummies.forEach { NoticeStore.addOrUpdate(this, it) }
            prefs.edit().putBoolean("dummy_notices_seeded", true).apply()
        }

        val savedThemeName = prefs.getString("theme_mode", ThemeMode.SYSTEM.name)
        val initialTheme = runCatching { ThemeMode.valueOf(savedThemeName ?: ThemeMode.SYSTEM.name) }
            .getOrDefault(ThemeMode.SYSTEM)
        val savedLanguageTag = prefs.getString("app_language", "id")
        val initialLanguageTag = when (savedLanguageTag) {
            "in" -> "id"
            "en" -> "en"
            else -> "id"
        }
        prefs.edit().putString("app_language", initialLanguageTag).apply()
        applyAppLocale(this, initialLanguageTag)

        setContent {
            var themeMode by remember { mutableStateOf(initialTheme) }
            var appLanguageTag by remember { mutableStateOf(initialLanguageTag) }
            var currencySymbol by remember { mutableStateOf(initialCurrencySymbol) }
            var isUnlocked by remember { mutableStateOf(!AppLockManager.isLockEnabled(this)) }

            val useDarkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
            }

            MaterialTheme(
                colorScheme = if (useDarkTheme) darkColorScheme() else lightColorScheme()
            ) {
                if (!isUnlocked) {
                    AppLockScreen(onUnlocked = { isUnlocked = true })
                } else {
                    MainScreen(
                        core = core,
                        themeMode = themeMode,
                        appLanguageTag = appLanguageTag,
                        currencySymbol = currencySymbol,
                        onThemeModeChange = { mode ->
                            themeMode = mode
                            prefs.edit().putString("theme_mode", mode.name).apply()
                        },
                        onAppLanguageChange = { languageTag ->
                            appLanguageTag = languageTag
                            prefs.edit().putString("app_language", languageTag).apply()
                            applyAppLocale(this@MainActivity, languageTag)
                            NotificationHelper.createChannel(this@MainActivity)
                        },
                        onCurrencySymbolChange = { symbol ->
                            currencySymbol = symbol
                            CurrencySymbolState.current = symbol
                            prefs.edit().putString("currency_symbol", symbol).apply()
                        }
                    )
                }
            }
        }
    }
}

private fun applyAppLocale(context: Context, languageTag: String) {
    val locale = Locale.forLanguageTag(languageTag)
    Locale.setDefault(locale)

    fun updateResources(contextToUpdate: Context) {
        val configuration = Configuration(contextToUpdate.resources.configuration)
        configuration.setLocale(locale)
        configuration.setLocales(LocaleList(locale))
        contextToUpdate.resources.updateConfiguration(
            configuration,
            contextToUpdate.resources.displayMetrics
        )
    }

    updateResources(context)
    updateResources(context.applicationContext)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    core: TabunganApp,
    themeMode: ThemeMode,
    appLanguageTag: String,
    currencySymbol: String,
    onThemeModeChange: (ThemeMode) -> Unit,
    onAppLanguageChange: (String) -> Unit,
    onCurrencySymbolChange: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var lastBackPressTime by remember { mutableLongStateOf(0L) }

    val wallets = remember(refreshKey) { core.getWallets(false) }
    val allWallets = remember(refreshKey) { core.getWallets(true) }
    val archivedWallets = remember(allWallets) { allWallets.filter { it.isArchived } }

    val balances = remember(refreshKey, wallets) {
        wallets.associate { it.id to core.getWalletBalance(it.id) }
    }
    val totalBalance = remember(balances) { balances.values.sum() }
    val transactions = remember(refreshKey) { core.getTransactions(10000L) }

    val expenseCategories = remember(refreshKey) { core.getCategories("expense", false) }
    val incomeCategories = remember(refreshKey) { core.getCategories("income", false) }
    val allCategories = remember(expenseCategories, incomeCategories, appLanguageTag) {
        (expenseCategories + incomeCategories).sortedAlphabetically(appLanguageTag) { it.name }
    }
    val archivedCategories = remember(refreshKey) {
        (core.getCategories("expense", true) + core.getCategories("income", true))
            .filter { it.isArchived }
    }

    val pendingBills = remember(refreshKey) { core.getBills("pending") }
    val paidBills = remember(refreshKey) { core.getBills("paid") }
    val billCategoryId = expenseCategories.firstOrNull {
        it.name.equals(context.getString(R.string.label_tagihan), ignoreCase = true)
    }?.id

    var showAddWalletDialog by remember { mutableStateOf(false) }
    var walletToEdit by remember { mutableStateOf<Wallet?>(null) }
    var showAddTxDialog by remember { mutableStateOf(false) }
    var txToEdit by remember { mutableStateOf<Transaction?>(null) }
    var showAddBillDialog by remember { mutableStateOf(false) }
    var billToEdit by remember { mutableStateOf<Bill?>(null) }
    var showAddCategoryDialog by remember { mutableStateOf(false) }
    var showAddStorageDialog by remember { mutableStateOf(false) }
    var showNotificationsMenu by remember { mutableStateOf(false) }
    var showSetupPinDialog by remember { mutableStateOf(false) }
    var billToPay by remember { mutableStateOf<Bill?>(null) }
    var pendingConfirm by remember { mutableStateOf<ConfirmAction?>(null) }
    var selectedAssetWallet by remember { mutableStateOf<Wallet?>(null) }

    var isLockEnabled by remember { mutableStateOf(AppLockManager.isLockEnabled(context)) }
    var isBiometricEnabled by remember { mutableStateOf(AppLockManager.isBiometricEnabled(context)) }

    var appNotices by remember { mutableStateOf(NoticeStore.load(context)) }
    var unreadCount by remember { mutableIntStateOf(NoticeStore.getUnreadCount(context)) }

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { }
    )

        val notificationAction: @Composable () -> Unit = {
        Box {
            IconButton(
                onClick = {
                    showNotificationsMenu = true
                    NoticeStore.clearUnread(context)
                    unreadCount = 0
                }
            ) {
                BadgedBox(
                    badge = {
                        if (unreadCount > 0) {
                            Badge { Text(unreadCount.toString()) }
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Notifications,
                        contentDescription = context.getString(R.string.label_notifikasi)
                    )
                }
            }

            DropdownMenu(
                expanded = showNotificationsMenu,
                onDismissRequest = { showNotificationsMenu = false },
                modifier = Modifier.width(310.dp)
            ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = context.getString(R.string.label_notification_count, appNotices.size),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(
                        onClick = {
                            NoticeStore.clearAll(context)
                            appNotices = emptyList()
                            unreadCount = 0
                        },
                        enabled = appNotices.isNotEmpty(),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = context.getString(R.string.label_hapus_semua),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (appNotices.isNotEmpty()) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                            }
                        )
                    }
                }
                HorizontalDivider()
                if (appNotices.isEmpty()) {
                    Text(
                        text = context.getString(R.string.label_belum_ada_notifikasi_tagihan_saat_ini),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                } else {
                    val visibleNotices = appNotices.take(5)
                    visibleNotices.forEachIndexed { index, notice ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = notice.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (notice.isWarning) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        Color(0xFF4CAF50)
                                    }
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = notice.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = {
                                    appNotices = NoticeStore.remove(context, notice.id)
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = context.getString(R.string.label_hapus_notifikasi),
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (index < visibleNotices.lastIndex) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )
                        }
                    }
                    if (appNotices.size > 5) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                        Text(
                            text = context.getString(R.string.label_latest_notification_count, appNotices.size),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }


    fun showNotice(message: String) {
        coroutineScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    BackHandler(enabled = true) {
        when {
            showNotificationsMenu -> showNotificationsMenu = false
            selectedAssetWallet != null -> selectedAssetWallet = null
            selectedTab != 0 -> selectedTab = 0
            else -> {
                val now = System.currentTimeMillis()
                if (now - lastBackPressTime < 2000L) {
                    (context as? Activity)?.finish()
                } else {
                    lastBackPressTime = now
                    showNotice(context.getString(R.string.label_tekan_atau_swipe_kembali_lagi_untuk_keluar))
                }
            }
        }
    }

    fun checkDueBills() {
        val now = System.currentTimeMillis() / 1000L
        val dayFmt = SimpleDateFormat("yyyyMMdd", Locale.getDefault())
        val todayKey = dayFmt.format(Date(now * 1000L))

        val currentWallets = core.getWallets(false)
        val currentPending = core.getBills("pending")
        var paidAny = false
        var addedAnyNotice = false
        var latestMessage: String? = null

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
                            paidAny = true
                            val title = context.getString(R.string.label_autodebit_berhasil)
                            val msg = context.getString(
                                R.string.label_bill_name_formatrupiah_bill_amount_sudah_otomatis_dibayar,
                                bill.name,
                                formatRupiah(bill.amount)
                            )
                            NoticeStore.addOrUpdate(
                                context,
                                AppNotice(
                                    id = "bill_paid_${bill.id}_$todayKey",
                                    title = title,
                                    message = msg,
                                    isWarning = false
                                )
                            )
                            addedAnyNotice = true
                            if (latestMessage == null) latestMessage = msg
                            NotificationHelper.showBillNotification(context, bill.id.toInt(), title, msg)
                        } else {
                            val wName = currentWallets.find { it.id == targetWalletId }?.name
                                ?: context.getString(R.string.label_dompet)
                            val title = context.getString(R.string.label_saldo_tidak_cukup)
                            val msg = context.getString(
                                R.string.label_saldo_wname_kurang_untuk_autodebit_bill_name_formatrupiah_bill_amount,
                                wName,
                                bill.name,
                                formatRupiah(bill.amount)
                            )
                            NoticeStore.addOrUpdate(
                                context,
                                AppNotice(
                                    id = "bill_fail_${bill.id}_$todayKey",
                                    title = title,
                                    message = msg,
                                    isWarning = true
                                )
                            )
                            addedAnyNotice = true
                            if (latestMessage == null) latestMessage = msg
                            NotificationHelper.showBillNotification(context, bill.id.toInt(), title, msg)
                        }
                    }
                } else {
                    val title = context.getString(R.string.label_tagihan_jatuh_tempo)
                    val msg = context.getString(
                        R.string.label_saatnya_bayar_bill_name_sebesar_formatrupiah_bill_amount,
                        bill.name,
                        formatRupiah(bill.amount)
                    )
                    NoticeStore.addOrUpdate(
                        context,
                        AppNotice(
                            id = "bill_due_${bill.id}_$todayKey",
                            title = title,
                            message = msg,
                            isWarning = true
                        )
                    )
                    addedAnyNotice = true
                    if (latestMessage == null) latestMessage = msg
                    NotificationHelper.showBillNotification(context, bill.id.toInt(), title, msg)
                }
            }
        }

        if (paidAny) refreshKey++
        appNotices = NoticeStore.load(context)
        unreadCount = NoticeStore.getUnreadCount(context)
        if (addedAnyNotice && latestMessage != null) {
            showNotice(latestMessage!!)
        }
    }

    val backupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val dbFile = File(context.filesDir, "tabungan.db")
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    dbFile.inputStream().use { input -> input.copyTo(out) }
                } ?: error(context.getString(R.string.label_tidak_dapat_membuka_file_tujuan))
            }.onSuccess {
                showNotice(context.getString(R.string.label_cadangan_berhasil_disimpan))
            }.onFailure { err ->
                showNotice(context.getString(R.string.label_backup_failed, err.message ?: context.getString(R.string.label_error)))
            }
        }
    }

    val exportXlsxLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(XlsxExporter.MIME_TYPE)
    ) { uri ->
        if (uri != null) {
            runCatching {
                val out = context.contentResolver.openOutputStream(uri)
                    ?: error(context.getString(R.string.label_tidak_dapat_membuka_file_tujuan))
                XlsxExporter.writeTransactions(
                    out = out,
                    transactions = core.getTransactions(10000L),
                    wallets = core.getWallets(true),
                    categories = core.getCategories("expense", true) + core.getCategories("income", true)
                )
            }.onSuccess {
                showNotice(context.getString(R.string.label_ekspor_excel_berhasil_disimpan))
            }.onFailure { err ->
                showNotice(context.getString(R.string.label_excel_export_failed, err.message ?: context.getString(R.string.label_error)))
            }
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val dbFile = File(context.filesDir, "tabungan.db")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dbFile.outputStream().use { out -> input.copyTo(out) }
                } ?: error(context.getString(R.string.label_tidak_dapat_membaca_file_backup))
            }.onSuccess {
                showNotice(context.getString(R.string.label_pemulihan_berhasil_memuat_ulang_data))
                (context as? Activity)?.recreate()
            }.onFailure { err ->
                showNotice(context.getString(R.string.label_restore_failed, err.message ?: context.getString(R.string.label_error)))
            }
        }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        checkDueBills()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                checkDueBills()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val detailWallet = selectedAssetWallet

    Box(modifier = Modifier.fillMaxSize()) {
        if (detailWallet != null) {
            AssetDetailScreen(
                wallet = detailWallet,
                allWallets = wallets,
                currentBalance = balances[detailWallet.id] ?: 0L,
                transactions = transactions,
                categories = allCategories,
                onBack = { selectedAssetWallet = null }
            )
        } else {
            Scaffold(
                bottomBar = {
                    ExpandingBottomBar(
                        items = appNavItems,
                        selectedIndex = selectedTab,
                        onItemSelected = { selectedTab = it }
                    )
                },
                floatingActionButton = {
                    if (selectedTab == 0 || selectedTab == 2) {
                        FloatingActionButton(
                            onClick = {
                                when (selectedTab) {
                                    0 -> if (wallets.isNotEmpty()) showAddTxDialog = true
                                    2 -> if (wallets.isNotEmpty()) showAddBillDialog = true
                                }
                            }
                        ) {
                            Text(context.getString(R.string.label_text), style = MaterialTheme.typography.headlineSmall)
                        }
                    }
                }
            ) { padding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                ) {
                    when (selectedTab) {
                        0 -> TransTab(
                            transactions = transactions,
                            wallets = wallets,
                            categories = allCategories,
                            notificationAction = notificationAction,
                            onEditTx = { tx -> txToEdit = tx },
                            onDeleteTx = { id ->
                                pendingConfirm = ConfirmAction(
                                    title = context.getString(R.string.label_hapus_transaksi),
                                    message = context.getString(R.string.label_transaksi_yang_dihapus_tidak_dapat_dikembalikan),
                                    confirmLabel = context.getString(R.string.label_hapus),
                                    isDestructive = true
                                ) {
                                    core.deleteTransaction(id)
                                    refreshKey++
                                    showNotice(context.getString(R.string.label_transaksi_berhasil_dihapus))
                                }
                            }
                        )
                        1 -> StatsTab(
                            transactions = transactions,
                            categories = allCategories,
                            notificationAction = notificationAction
                        )
                        2 -> BillsTab(
                            pendingBills = pendingBills,
                            paidBills = paidBills,
                            wallets = wallets,
                            notificationAction = notificationAction,
                            onPayClick = { bill -> billToPay = bill },
                            onEditClick = { bill -> billToEdit = bill },
                            onDeleteClick = { id ->
                                pendingConfirm = ConfirmAction(
                                    title = context.getString(R.string.label_hapus_tagihan),
                                    message = context.getString(R.string.label_tagihan_ini_akan_dihapus_permanen),
                                    confirmLabel = context.getString(R.string.label_hapus),
                                    isDestructive = true
                                ) {
                                    core.deleteBill(id)
                                    refreshKey++
                                    showNotice(context.getString(R.string.label_tagihan_berhasil_dihapus))
                                }
                            }
                        )
                        3 -> AssetTab(
                            wallets = wallets,
                            appLanguageTag = appLanguageTag,
                            balances = balances,
                            totalBalance = totalBalance,
                            onWalletClick = { wallet -> selectedAssetWallet = wallet },
                            onArchiveWallet = { id ->
                                val name = wallets.find { it.id == id }?.name
                                    ?: context.getString(R.string.label_akun_ini)
                                pendingConfirm = ConfirmAction(
                                    title = context.getString(R.string.label_arsipkan_akun),
                                    message = context.getString(R.string.label_akun_name_akan_dipindahkan_ke_arsip_di_tab_other, name),
                                    confirmLabel = context.getString(R.string.label_arsip),
                                    isDestructive = true
                                ) {
                                    core.archiveWallet(id)
                                    refreshKey++
                                    showNotice(context.getString(R.string.label_akun_name_berhasil_diarsipkan, name))
                                }
                            }
                        )
                        4 -> OtherTab(
                            themeMode = themeMode,
                            appLanguageTag = appLanguageTag,
                            currencySymbol = currencySymbol,
                            onAppLanguageChange = onAppLanguageChange,
                            onCurrencySymbolChange = onCurrencySymbolChange,
                            onThemeModeChange = { mode ->
                                onThemeModeChange(mode)
                                showNotice(
                                    context.getString(
                                        R.string.label_tema_diubah_ke_mode_label,
                                        context.getString(mode.labelRes)
                                    )
                                )
                            },
                            wallets = wallets,
                            archivedWallets = archivedWallets,
                            onEditWallet = { wallet -> walletToEdit = wallet },
                            onArchiveWallet = { id ->
                                val name = wallets.find { it.id == id }?.name
                                    ?: context.getString(R.string.label_akun_ini)
                                pendingConfirm = ConfirmAction(
                                    title = context.getString(R.string.label_arsipkan_penyimpanan),
                                    message = context.getString(R.string.label_akun_name_akan_dipindahkan_ke_arsip, name),
                                    confirmLabel = context.getString(R.string.label_arsip),
                                    isDestructive = true
                                ) {
                                    core.archiveWallet(id)
                                    refreshKey++
                                    showNotice(context.getString(R.string.label_penyimpanan_name_berhasil_diarsipkan, name))
                                }
                            },
                            onUnarchiveWallet = { id ->
                                val name = archivedWallets.find { it.id == id }?.name
                                    ?: context.getString(R.string.label_akun_ini)
                                pendingConfirm = ConfirmAction(
                                    title = context.getString(R.string.label_pulihkan_penyimpanan),
                                    message = context.getString(R.string.label_akun_name_akan_ditampilkan_kembali_di_asset, name),
                                    confirmLabel = context.getString(R.string.label_pulihkan)
                                ) {
                                    core.unarchiveWallet(id)
                                    refreshKey++
                                    showNotice(context.getString(R.string.label_penyimpanan_name_berhasil_dipulihkan, name))
                                }
                            },
                            onDeleteWallet = { id ->
                                val name = archivedWallets.find { it.id == id }?.name
                                    ?: context.getString(R.string.label_akun_ini)
                                pendingConfirm = ConfirmAction(
                                    title = context.getString(R.string.label_hapus_permanen),
                                    message = context.getString(R.string.label_akun_name_akan_dihapus_permanen_pastikan_tidak_ada_transaksi_atau_tagihan_yang_masih_terhubung, name),
                                    confirmLabel = context.getString(R.string.label_hapus),
                                    isDestructive = true
                                ) {
                                    runCatching {
                                        core.deleteWallet(id)
                                    }.onSuccess {
                                        refreshKey++
                                        showNotice(context.getString(R.string.label_penyimpanan_name_berhasil_dihapus, name))
                                    }.onFailure {
                                        showNotice(context.getString(R.string.label_gagal_menghapus_name_masih_terhubung_ke_transaksi_tagihan, name))
                                    }
                                }
                            },
                            expenseCategories = expenseCategories,
                            incomeCategories = incomeCategories,
                            archivedCategories = archivedCategories,
                            onAddCategory = { showAddCategoryDialog = true },
                            onArchiveCategory = { id ->
                                val name = allCategories.find { it.id == id }?.name
                                    ?: context.getString(R.string.label_kategori_ini)
                                pendingConfirm = ConfirmAction(
                                    title = context.getString(R.string.label_arsipkan_kategori),
                                    message = context.getString(R.string.label_kategori_name_akan_dipindahkan_ke_arsip, name),
                                    confirmLabel = context.getString(R.string.label_arsip),
                                    isDestructive = true
                                ) {
                                    core.archiveCategory(id)
                                    refreshKey++
                                    showNotice(context.getString(R.string.label_kategori_name_berhasil_diarsipkan, name))
                                }
                            },
                            onUnarchiveCategory = { id ->
                                val name = archivedCategories.find { it.id == id }?.name
                                    ?: context.getString(R.string.label_kategori_ini)
                                pendingConfirm = ConfirmAction(
                                    title = context.getString(R.string.label_pulihkan_kategori),
                                    message = context.getString(R.string.label_kategori_name_akan_aktif_kembali, name),
                                    confirmLabel = context.getString(R.string.label_pulihkan)
                                ) {
                                    core.unarchiveCategory(id)
                                    refreshKey++
                                    showNotice(context.getString(R.string.label_kategori_name_berhasil_dipulihkan, name))
                                }
                            },
                            onDeleteCategory = { id ->
                                val name = archivedCategories.find { it.id == id }?.name
                                    ?: context.getString(R.string.label_kategori_ini)
                                pendingConfirm = ConfirmAction(
                                    title = context.getString(R.string.label_hapus_permanen),
                                    message = context.getString(R.string.label_kategori_name_akan_dihapus_permanen_pastikan_tidak_ada_transaksi_yang_masih_menggunakannya, name),
                                    confirmLabel = context.getString(R.string.label_hapus),
                                    isDestructive = true
                                ) {
                                    runCatching {
                                        core.deleteCategory(id)
                                    }.onSuccess {
                                        refreshKey++
                                        showNotice(context.getString(R.string.label_kategori_name_berhasil_dihapus, name))
                                    }.onFailure {
                                        showNotice(context.getString(R.string.label_gagal_menghapus_name_masih_terhubung_ke_transaksi, name))
                                    }
                                }
                            },
                            onAddStorageClick = { showAddStorageDialog = true },
                            onBackupClick = {
                                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())
                                runCatching {
                                    backupLauncher.launch("tabungan_backup_$stamp.db")
                                }.onFailure { err ->
                                    showNotice(
                                        context.getString(
                                            R.string.label_file_picker_failed,
                                            err.message ?: err.javaClass.simpleName
                                        )
                                    )
                                }
                            },
                            onExportClick = {
                                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())
                                runCatching {
                                    exportXlsxLauncher.launch("tabungan_transaksi_$stamp.xlsx")
                                }.onFailure { err ->
                                    showNotice(
                                        context.getString(
                                            R.string.label_file_picker_failed,
                                            err.message ?: err.javaClass.simpleName
                                        )
                                    )
                                }
                            },
                            onRestoreClick = {
                                runCatching {
                                    restoreLauncher.launch(arrayOf("*/*"))
                                }.onFailure { err ->
                                    showNotice(
                                        context.getString(
                                            R.string.label_file_picker_failed,
                                            err.message ?: err.javaClass.simpleName
                                        )
                                    )
                                }
                            },
                            isLockEnabled = isLockEnabled,
                            isBiometricEnabled = isBiometricEnabled,
                            onSetupPinClick = { showSetupPinDialog = true },
                            onDisableLockClick = {
                                AppLockManager.disableLock(context)
                                isLockEnabled = false
                                isBiometricEnabled = false
                                showNotice(context.getString(R.string.label_kunci_aplikasi_dinonaktifkan))
                            },
                            onToggleBiometric = { enabled ->
                                if (enabled && !AppLockManager.canUseBiometric(context)) {
                                    showNotice(context.getString(R.string.label_biometrik_tidak_tersedia_di_perangkat_ini))
                                } else {
                                    AppLockManager.setBiometricEnabled(context, enabled)
                                    isBiometricEnabled = enabled
                                    showNotice(
                                        if (enabled) context.getString(R.string.label_biometrik_diaktifkan)
                                        else context.getString(R.string.label_biometrik_dinonaktifkan)
                                    )
                                }
                            }
                        )
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 8.dp, start = 16.dp, end = 16.dp)
        )
    }

    if (showSetupPinDialog) {
        SetupPinDialog(
            onDismiss = { showSetupPinDialog = false },
            onPinSaved = { pin ->
                AppLockManager.setPin(context, pin)
                isLockEnabled = true
                showSetupPinDialog = false
                showNotice(context.getString(R.string.label_pin_kunci_aplikasi_berhasil_disimpan))
            }
        )
    }

    pendingConfirm?.let { action ->
        AlertDialog(
            onDismissRequest = { pendingConfirm = null },
            title = { Text(action.title) },
            text = { Text(action.message) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingConfirm = null
                        action.onConfirm()
                    },
                    colors = if (action.isDestructive) {
                        ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    } else {
                        ButtonDefaults.buttonColors()
                    }
                ) {
                    Text(action.confirmLabel ?: context.getString(R.string.label_ya))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingConfirm = null }) {
                    Text(context.getString(R.string.label_batal))
                }
            }
        )
    }

    if (showAddWalletDialog) {
        AddWalletDialog(
            onDismiss = { showAddWalletDialog = false },
            onSave = { name, initial ->
                core.addWallet(name, "Bank", initial)
                refreshKey++
                showNotice(context.getString(R.string.label_akun_name_berhasil_ditambahkan, name))
                showAddWalletDialog = false
            }
        )
    }

    walletToEdit?.let { editingWallet ->
        EditStorageDialog(
            wallet = editingWallet,
            appLanguageTag = appLanguageTag,
            onDismiss = { walletToEdit = null },
            onSave = { name, type, initial ->
                core.updateWallet(editingWallet.id, name, type, initial)
                refreshKey++
                showNotice(context.getString(R.string.label_penyimpanan_name_berhasil_diperbarui, name))
                walletToEdit = null
            }
        )
    }

    if ((showAddTxDialog || txToEdit != null) && wallets.isNotEmpty()) {
        val editingTx = txToEdit
        AddTransactionDialog(
            wallets = wallets,
            categories = allCategories,
            appLanguageTag = appLanguageTag,
            initialTx = editingTx,
            onDismiss = {
                showAddTxDialog = false
                txToEdit = null
            },
            onSave = { kind, amount, walletId, toWalletId, categoryId, note, txDate, adminFee ->
                if (editingTx != null) {
                    core.updateTransaction(
                        id = editingTx.id,
                        kind = kind,
                        amount = amount,
                        adminFee = adminFee,
                        walletId = walletId,
                        toWalletId = toWalletId,
                        categoryId = categoryId,
                        note = note.ifBlank { null },
                        transactionDate = txDate
                    )
                } else {
                    val now = System.currentTimeMillis() / 1000L
                    core.addTransaction(
                        kind = kind,
                        amount = amount,
                        adminFee = adminFee,
                        walletId = walletId,
                        toWalletId = toWalletId,
                        categoryId = categoryId,
                        note = note.ifBlank { null },
                        transactionDate = txDate,
                        createdAt = now
                    )
                }
                refreshKey++
                showNotice(
                    if (editingTx == null) {
                        context.getString(R.string.label_transaksi_berhasil_ditambahkan)
                    } else {
                        context.getString(R.string.label_transaksi_berhasil_diperbarui)
                    }
                )
                showAddTxDialog = false
                txToEdit = null
            }
        )
    }

    if (showAddBillDialog || billToEdit != null) {
        val editingBill = billToEdit
        AddBillDialog(
            wallets = wallets,
            initialBill = editingBill,
            onDismiss = {
                showAddBillDialog = false
                billToEdit = null
            },
            onSave = { name, amount, dueDate, isRecurring, autoDeduct, defaultWalletId, note ->
                if (editingBill != null) {
                    core.updateBill(
                        id = editingBill.id,
                        name = name,
                        amount = amount,
                        dueDate = dueDate,
                        isRecurring = isRecurring,
                        defaultWalletId = defaultWalletId,
                        note = note.ifBlank { null }
                    )
                } else {
                    core.addBill(
                        name,
                        amount,
                        dueDate,
                        isRecurring,
                        billCategoryId,
                        defaultWalletId,
                        note.ifBlank { null }
                    )
                }
                refreshKey++
                val suffix = if (autoDeduct) " (autodebit)" else ""
                showNotice(
                    if (editingBill == null) {
                        context.getString(
                            R.string.label_tagihan_name_berhasil_ditambahkan,
                            name,
                            suffix
                        )
                    } else {
                        context.getString(R.string.label_tagihan_name_berhasil_diperbarui, name)
                    }
                )
                showAddBillDialog = false
                billToEdit = null
            }
        )
    }

    if (showAddStorageDialog) {
        AddStorageDialog(
            appLanguageTag = appLanguageTag,
            onDismiss = { showAddStorageDialog = false },
            onConfirm = { type, name ->
                if (wallets.none { it.name.equals(name, ignoreCase = true) }) {
                    core.addWallet(name, type, 0L)
                    refreshKey++
                    showNotice(context.getString(R.string.label_name_type_berhasil_ditambahkan, name, type))
                } else {
                    showNotice(context.getString(R.string.label_akun_name_sudah_ada, name))
                }
                showAddStorageDialog = false
            }
        )
    }

    billToPay?.let { bill ->
        if (wallets.isNotEmpty()) {
            PayBillDialog(
                bill = bill,
                wallets = wallets,
                balances = balances,
                onDismiss = { billToPay = null },
                onConfirm = { walletId ->
                    val saldo = balances[walletId] ?: 0L
                    if (saldo < bill.amount) {
                        val wName = wallets.find { it.id == walletId }?.name
                            ?: context.getString(R.string.label_dompet)
                        showNotice(context.getString(R.string.label_saldo_wname_tidak_cukup_untuk_bayar_bill_name, wName, bill.name))
                    } else {
                        val now = System.currentTimeMillis() / 1000L
                        val nextDue = if (bill.isRecurring) bill.dueDate + (30L * 86400L) else null
                        core.payBill(bill.id, walletId, now, nextDue)
                        refreshKey++
                        showNotice(context.getString(R.string.label_tagihan_bill_name_berhasil_dibayar, bill.name))
                        billToPay = null
                    }
                }
            )
        }
    }

    if (showAddCategoryDialog) {
        AddCategoryDialog(
            onDismiss = { showAddCategoryDialog = false },
            onSave = { name, kind ->
                core.addCategory(name, kind)
                refreshKey++
                showNotice(context.getString(R.string.label_kategori_name_berhasil_ditambahkan, name))
                showAddCategoryDialog = false
            }
        )
    }
}
