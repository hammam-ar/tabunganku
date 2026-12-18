package com.tabungan.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tabungan.app.ui.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch
import uniffi.tabungan_core.Bill
import uniffi.tabungan_core.TabunganApp

data class AppNotice(
    val id: Int,
    val title: String,
    val message: String,
    val isWarning: Boolean = false
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        NotificationHelper.createChannel(this)

        val dbPath = File(filesDir, "tabungan.db").absolutePath
        val core = TabunganApp(dbPath)

        // Data awal: Cash dengan saldo 0
        if (core.getWallets(includeArchived = false).isEmpty()) {
            core.addWallet("Cash", 0L)
        }

        if (core.getCategories("expense", false).isEmpty()) {
            core.addCategory("Makan", "expense")
            core.addCategory("Transport", "expense")
        }
        if (core.getCategories("income", false).isEmpty()) {
            core.addCategory("Gaji", "income")
        }

        val prefs = getSharedPreferences("tabungan_prefs", Context.MODE_PRIVATE)
        val savedThemeName = prefs.getString("theme_mode", ThemeMode.SYSTEM.name)
        val initialTheme = runCatching { ThemeMode.valueOf(savedThemeName ?: ThemeMode.SYSTEM.name) }
            .getOrDefault(ThemeMode.SYSTEM)

        setContent {
            var themeMode by remember { mutableStateOf(initialTheme) }
            val useDarkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
            }

            MaterialTheme(
                colorScheme = if (useDarkTheme) darkColorScheme() else lightColorScheme()
            ) {
                MainScreen(
                    core = core,
                    themeMode = themeMode,
                    onThemeModeChange = { mode ->
                        themeMode = mode
                        prefs.edit().putString("theme_mode", mode.name).apply()
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    core: TabunganApp,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var refreshKey by remember { mutableIntStateOf(0) }

    val wallets = remember(refreshKey) { core.getWallets(false) }
    val balances = remember(refreshKey, wallets) {
        wallets.associate { it.id to core.getWalletBalance(it.id) }
    }
    val totalBalance = remember(balances) { balances.values.sum() }
    val transactions = remember(refreshKey) { core.getTransactions(50L) }
    val expenseCategories = remember(refreshKey) { core.getCategories("expense", false) }
    val incomeCategories = remember(refreshKey) { core.getCategories("income", false) }
    val allCategories = expenseCategories + incomeCategories
    val pendingBills = remember(refreshKey) { core.getBills("pending") }
    val paidBills = remember(refreshKey) { core.getBills("paid") }

    var showAddWalletDialog by remember { mutableStateOf(false) }
    var showAddTxDialog by remember { mutableStateOf(false) }
    var showAddBillDialog by remember { mutableStateOf(false) }
    var showAddCategoryDialog by remember { mutableStateOf(false) }
    var showAddStorageDialog by remember { mutableStateOf(false) }
    var showNotificationsDialog by remember { mutableStateOf(false) }
    var billToPay by remember { mutableStateOf<Bill?>(null) }

    var appNotices by remember { mutableStateOf<List<AppNotice>>(emptyList()) }
    var unreadCount by remember { mutableIntStateOf(0) }

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { }
    )

    fun showNotice(message: String) {
        coroutineScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    // Launcher Backup (simpan tabungan.db ke lokasi pilihan user / Google Drive)
    val backupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val dbFile = File(context.filesDir, "tabungan.db")
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    dbFile.inputStream().use { input ->
                        input.copyTo(out)
                    }
                } ?: error("Tidak dapat membuka file tujuan")
            }.onSuccess {
                showNotice("Backup berhasil disimpan")
            }.onFailure { err ->
                showNotice("Backup gagal: ${err.message ?: "error"}")
            }
        }
    }

    // Launcher Restore (timpa tabungan.db dengan file backup lalu muat ulang Activity)
    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val dbFile = File(context.filesDir, "tabungan.db")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dbFile.outputStream().use { out ->
                        input.copyTo(out)
                    }
                } ?: error("Tidak dapat membaca file backup")
            }.onSuccess {
                showNotice("Restore berhasil, memuat ulang data...")
                (context as? Activity)?.recreate()
            }.onFailure { err ->
                showNotice("Restore gagal: ${err.message ?: "error"}")
            }
        }
    }

    // Minta izin notifikasi (Android 13+) & cek tagihan jatuh tempo
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        val now = System.currentTimeMillis() / 1000L
        val currentWallets = core.getWallets(false)
        val currentPending = core.getBills("pending")
        val collectedNotices = mutableListOf<AppNotice>()
        var paidAny = false

        currentPending.forEach { bill ->
            if (bill.dueDate <= now) {
                val isAuto = bill.note?.contains(AUTO_DEBIT_TAG) == true
                if (isAuto) {
                    val targetWalletId = bill.defaultWalletId ?: currentWallets.firstOrNull()?.id
                    if (targetWalletId != null) {
                        val saldo = core.getWalletBalance(targetWalletId)
                        if (saldo >= bill.amount) {
                            val nextDue = if (bill.isRecurring) bill.dueDate + (30L * 86400L) else null
                            core.payBill(bill.id, targetWalletId, now, nextDue)
                            paidAny = true
                            val title = "Autodebit Berhasil"
                            val msg = "${bill.name} (${formatRupiah(bill.amount)}) sudah otomatis dibayar."
                            collectedNotices.add(AppNotice(bill.id.toInt(), title, msg, isWarning = false))
                            NotificationHelper.showBillNotification(context, bill.id.toInt(), title, msg)
                        } else {
                            val wName = currentWallets.find { it.id == targetWalletId }?.name ?: "dompet"
                            val title = "Saldo Tidak Cukup"
                            val msg = "Saldo $wName kurang untuk autodebit ${bill.name} (${formatRupiah(bill.amount)})."
                            collectedNotices.add(AppNotice(bill.id.toInt(), title, msg, isWarning = true))
                            NotificationHelper.showBillNotification(context, bill.id.toInt(), title, msg)
                        }
                    }
                } else {
                    val title = "Tagihan Jatuh Tempo"
                    val msg = "Saatnya bayar ${bill.name} sebesar ${formatRupiah(bill.amount)}."
                    collectedNotices.add(AppNotice(bill.id.toInt(), title, msg, isWarning = true))
                    NotificationHelper.showBillNotification(context, bill.id.toInt(), title, msg)
                }
            }
        }

        if (paidAny) refreshKey++
        if (collectedNotices.isNotEmpty()) {
            appNotices = collectedNotices
            unreadCount = collectedNotices.size
            showNotice(collectedNotices.first().message)
        }
    }

    val tabTitles = listOf("Transaction", "Statistic", "Bills", "Asset", "Other")

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(tabTitles[selectedTab], fontWeight = FontWeight.Bold) },
                    actions = {
                        IconButton(
                            onClick = {
                                showNotificationsDialog = true
                                unreadCount = 0
                            }
                        ) {
                            BadgedBox(
                                badge = {
                                    if (unreadCount > 0) {
                                        Badge {
                                            Text(unreadCount.toString())
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Notifications,
                                    contentDescription = "Notifikasi"
                                )
                            }
                        }
                    }
                )
            },
            bottomBar = {
                ExpandingBottomBar(
                    items = appNavItems,
                    selectedIndex = selectedTab,
                    onItemSelected = { selectedTab = it }
                )
            },
            floatingActionButton = {
                if (selectedTab == 0 || selectedTab == 2 || selectedTab == 3) {
                    FloatingActionButton(
                        onClick = {
                            when (selectedTab) {
                                0 -> if (wallets.isNotEmpty()) showAddTxDialog = true
                                2 -> if (wallets.isNotEmpty()) showAddBillDialog = true
                                3 -> showAddWalletDialog = true
                            }
                        }
                    ) {
                        Text("+", style = MaterialTheme.typography.headlineSmall)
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
                        onDeleteTx = { id ->
                            core.deleteTransaction(id)
                            refreshKey++
                            showNotice("Transaksi berhasil dihapus")
                        }
                    )
                    1 -> StatsTab(
                        transactions = transactions,
                        categories = allCategories
                    )
                    2 -> BillsTab(
                        pendingBills = pendingBills,
                        paidBills = paidBills,
                        onPayClick = { bill -> billToPay = bill },
                        onDeleteClick = { id ->
                            core.deleteBill(id)
                            refreshKey++
                            showNotice("Tagihan berhasil dihapus")
                        }
                    )
                    3 -> AssetTab(
                        wallets = wallets,
                        balances = balances,
                        totalBalance = totalBalance,
                        onArchiveWallet = { id ->
                            core.archiveWallet(id)
                            refreshKey++
                            showNotice("Akun berhasil diarsipkan")
                        }
                    )
                    4 -> OtherTab(
                        themeMode = themeMode,
                        onThemeModeChange = { mode ->
                            onThemeModeChange(mode)
                            showNotice("Tema diubah ke ${mode.label}")
                        },
                        wallets = wallets,
                        onArchiveWallet = { id ->
                            core.archiveWallet(id)
                            refreshKey++
                            showNotice("Penyimpanan berhasil diarsipkan")
                        },
                        expenseCategories = expenseCategories,
                        incomeCategories = incomeCategories,
                        onAddCategory = { showAddCategoryDialog = true },
                        onArchiveCategory = { id ->
                            core.archiveCategory(id)
                            refreshKey++
                            showNotice("Kategori berhasil diarsipkan")
                        },
                        onAddStorageClick = { showAddStorageDialog = true },
                        onBackupClick = {
                            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())
                            backupLauncher.launch("tabungan_backup_$stamp.db")
                        },
                        onRestoreClick = {
                            restoreLauncher.launch(arrayOf("*/*"))
                        }
                    )
                }
            }
        }

        // Notifikasi singkat di ATAS layar
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 8.dp, start = 16.dp, end = 16.dp)
        )
    }

    // Dialog daftar notifikasi di dalam aplikasi
    if (showNotificationsDialog) {
        AlertDialog(
            onDismissRequest = { showNotificationsDialog = false },
            title = { Text("Notifikasi") },
            text = {
                if (appNotices.isEmpty()) {
                    Text(
                        "Belum ada notifikasi tagihan saat ini.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        appNotices.forEach { notice ->
                            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = notice.title,
                                        style = MaterialTheme.typography.labelLarge,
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
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNotificationsDialog = false }) {
                    Text("Tutup")
                }
            }
        )
    }

    // Dialogs
    if (showAddWalletDialog) {
        AddWalletDialog(
            onDismiss = { showAddWalletDialog = false },
            onSave = { name, initial ->
                core.addWallet(name, initial)
                refreshKey++
                showNotice("Akun $name berhasil ditambahkan")
                showAddWalletDialog = false
            }
        )
    }

    if (showAddTxDialog && wallets.isNotEmpty()) {
        AddTransactionDialog(
            wallets = wallets,
            categories = allCategories,
            onDismiss = { showAddTxDialog = false },
            onSave = { kind, amount, walletId, toWalletId, categoryId, note, txDate ->
                val now = System.currentTimeMillis() / 1000L
                core.addTransaction(
                    kind = kind,
                    amount = amount,
                    walletId = walletId,
                    toWalletId = toWalletId,
                    categoryId = categoryId,
                    note = note.ifBlank { null },
                    transactionDate = txDate,
                    createdAt = now
                )
                refreshKey++
                showNotice("Transaksi berhasil ditambahkan")
                showAddTxDialog = false
            }
        )
    }

    if (showAddBillDialog) {
        AddBillDialog(
            wallets = wallets,
            onDismiss = { showAddBillDialog = false },
            onSave = { name, amount, dueDate, isRecurring, autoDeduct, defaultWalletId, note ->
                core.addBill(
                    name,
                    amount,
                    dueDate,
                    isRecurring,
                    null,
                    defaultWalletId,
                    note.ifBlank { null }
                )
                refreshKey++
                val suffix = if (autoDeduct) " (autodebit)" else ""
                showNotice("Tagihan $name$suffix berhasil ditambahkan")
                showAddBillDialog = false
            }
        )
    }

    if (showAddStorageDialog) {
        AddStorageDialog(
            onDismiss = { showAddStorageDialog = false },
            onConfirm = { type, name ->
                if (wallets.none { it.name.equals(name, ignoreCase = true) }) {
                    core.addWallet(name, 0L)
                    refreshKey++
                    showNotice("$name ($type) berhasil ditambahkan")
                } else {
                    showNotice("Akun $name sudah ada")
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
                        val wName = wallets.find { it.id == walletId }?.name ?: "dompet"
                        showNotice("Saldo $wName tidak cukup untuk bayar ${bill.name}")
                    } else {
                        val now = System.currentTimeMillis() / 1000L
                        val nextDue = if (bill.isRecurring) bill.dueDate + (30L * 86400L) else null
                        core.payBill(bill.id, walletId, now, nextDue)
                        refreshKey++
                        showNotice("Tagihan ${bill.name} berhasil dibayar")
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
                showNotice("Kategori $name berhasil ditambahkan")
                showAddCategoryDialog = false
            }
        )
    }
}

@Composable
fun BillsTab(
    pendingBills: List<Bill>,
    paidBills: List<Bill>,
    onPayClick: (Bill) -> Unit,
    onDeleteClick: (Long) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text("Belum Dibayar", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }

        if (pendingBills.isEmpty()) {
            item {
                Text(
                    "Tidak ada tagihan pending. Tekan + untuk menambah tagihan baru.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(pendingBills, key = { it.id }) { bill ->
                val isAuto = bill.note?.contains(AUTO_DEBIT_TAG) == true
                val isOverdue = bill.dueDate <= (System.currentTimeMillis() / 1000L)

                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(bill.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            Text(
                                "${formatRupiah(bill.amount)} • Jatuh tempo ${formatDate(bill.dueDate)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (bill.isRecurring) {
                                    Text(
                                        "Bulanan",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (isAuto) {
                                    Text(
                                        "Autodebit",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF4CAF50)
                                    )
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Button(onClick = { onPayClick(bill) }, contentPadding = PaddingValues(horizontal = 12.dp)) {
                                Text("Bayar")
                            }
                            TextButton(onClick = { onDeleteClick(bill.id) }) {
                                Text("×", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }

        if (paidBills.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(8.dp))
                Text("Riwayat Lunas", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            items(paidBills, key = { "paid_${it.id}" }) { bill ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(bill.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                formatRupiah(bill.amount),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF4CAF50)
                            )
                        }
                        Text("Lunas", style = MaterialTheme.typography.labelMedium, color = Color(0xFF4CAF50))
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(80.dp)) }
    }
}
