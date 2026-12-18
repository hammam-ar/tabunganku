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
import uniffi.tabungan_core.Transaction
import uniffi.tabungan_core.Wallet

data class AppNotice(
    val id: Int,
    val title: String,
    val message: String,
    val isWarning: Boolean = false
)

data class ConfirmAction(
    val title: String,
    val message: String,
    val confirmLabel: String = "Ya",
    val isDestructive: Boolean = false,
    val onConfirm: () -> Unit
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        NotificationHelper.createChannel(this)

        val dbPath = File(filesDir, "tabungan.db").absolutePath
        val core = TabunganApp(dbPath)

        if (core.getWallets(includeArchived = false).isEmpty()) {
            core.addWallet("Cash", "Cash", 0L)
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
    val allWallets = remember(refreshKey) { core.getWallets(true) }
    val archivedWallets = remember(allWallets) { allWallets.filter { it.isArchived } }

    val balances = remember(refreshKey, wallets) {
        wallets.associate { it.id to core.getWalletBalance(it.id) }
    }
    val totalBalance = remember(balances) { balances.values.sum() }
    val transactions = remember(refreshKey) { core.getTransactions(10000L) }

    val expenseCategories = remember(refreshKey) { core.getCategories("expense", false) }
    val incomeCategories = remember(refreshKey) { core.getCategories("income", false) }
    val allCategories = expenseCategories + incomeCategories
    val archivedCategories = remember(refreshKey) {
        (core.getCategories("expense", true) + core.getCategories("income", true))
            .filter { it.isArchived }
    }

    val pendingBills = remember(refreshKey) { core.getBills("pending") }
    val paidBills = remember(refreshKey) { core.getBills("paid") }

    var showAddWalletDialog by remember { mutableStateOf(false) }
    var walletToEdit by remember { mutableStateOf<Wallet?>(null) }
    var showAddTxDialog by remember { mutableStateOf(false) }
    var txToEdit by remember { mutableStateOf<Transaction?>(null) }
    var showAddBillDialog by remember { mutableStateOf(false) }
    var billToEdit by remember { mutableStateOf<Bill?>(null) }
    var showAddCategoryDialog by remember { mutableStateOf(false) }
    var showAddStorageDialog by remember { mutableStateOf(false) }
    var showNotificationsDialog by remember { mutableStateOf(false) }
    var billToPay by remember { mutableStateOf<Bill?>(null) }
    var pendingConfirm by remember { mutableStateOf<ConfirmAction?>(null) }
    var selectedAssetWallet by remember { mutableStateOf<Wallet?>(null) }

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

    val backupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val dbFile = File(context.filesDir, "tabungan.db")
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    dbFile.inputStream().use { input -> input.copyTo(out) }
                } ?: error("Tidak dapat membuka file tujuan")
            }.onSuccess {
                showNotice("Backup berhasil disimpan")
            }.onFailure { err ->
                showNotice("Backup gagal: ${err.message ?: "error"}")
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
                } ?: error("Tidak dapat membaca file backup")
            }.onSuccess {
                showNotice("Restore berhasil, memuat ulang data...")
                (context as? Activity)?.recreate()
            }.onFailure { err ->
                showNotice("Restore gagal: ${err.message ?: "error"}")
            }
        }
    }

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
                                            Badge { Text(unreadCount.toString()) }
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
                    if (selectedTab == 0 || selectedTab == 2) {
                        FloatingActionButton(
                            onClick = {
                                when (selectedTab) {
                                    0 -> if (wallets.isNotEmpty()) showAddTxDialog = true
                                    2 -> if (wallets.isNotEmpty()) showAddBillDialog = true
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
                            onEditTx = { tx -> txToEdit = tx },
                            onDeleteTx = { id ->
                                pendingConfirm = ConfirmAction(
                                    title = "Hapus Transaksi?",
                                    message = "Transaksi yang dihapus tidak dapat dikembalikan.",
                                    confirmLabel = "Hapus",
                                    isDestructive = true
                                ) {
                                    core.deleteTransaction(id)
                                    refreshKey++
                                    showNotice("Transaksi berhasil dihapus")
                                }
                            }
                        )
                        1 -> StatsTab(
                            transactions = transactions,
                            categories = allCategories
                        )
                        2 -> BillsTab(
                            pendingBills = pendingBills,
                            paidBills = paidBills,
                            wallets = wallets,
                            onPayClick = { bill -> billToPay = bill },
                            onEditClick = { bill -> billToEdit = bill },
                            onDeleteClick = { id ->
                                pendingConfirm = ConfirmAction(
                                    title = "Hapus Tagihan?",
                                    message = "Tagihan ini akan dihapus permanen.",
                                    confirmLabel = "Hapus",
                                    isDestructive = true
                                ) {
                                    core.deleteBill(id)
                                    refreshKey++
                                    showNotice("Tagihan berhasil dihapus")
                                }
                            }
                        )
                        3 -> AssetTab(
                            wallets = wallets,
                            balances = balances,
                            totalBalance = totalBalance,
                            onWalletClick = { wallet -> selectedAssetWallet = wallet },
                            onArchiveWallet = { id ->
                                val name = wallets.find { it.id == id }?.name ?: "akun ini"
                                pendingConfirm = ConfirmAction(
                                    title = "Arsipkan Akun?",
                                    message = "Akun $name akan dipindahkan ke Arsip di tab Other.",
                                    confirmLabel = "Arsip",
                                    isDestructive = true
                                ) {
                                    core.archiveWallet(id)
                                    refreshKey++
                                    showNotice("Akun $name berhasil diarsipkan")
                                }
                            }
                        )
                        4 -> OtherTab(
                            themeMode = themeMode,
                            onThemeModeChange = { mode ->
                                onThemeModeChange(mode)
                                showNotice("Tema diubah ke ${mode.label}")
                            },
                            wallets = wallets,
                            archivedWallets = archivedWallets,
                            onEditWallet = { wallet -> walletToEdit = wallet },
                            onArchiveWallet = { id ->
                                val name = wallets.find { it.id == id }?.name ?: "akun ini"
                                pendingConfirm = ConfirmAction(
                                    title = "Arsipkan Penyimpanan?",
                                    message = "Akun $name akan dipindahkan ke Arsip.",
                                    confirmLabel = "Arsip",
                                    isDestructive = true
                                ) {
                                    core.archiveWallet(id)
                                    refreshKey++
                                    showNotice("Penyimpanan $name berhasil diarsipkan")
                                }
                            },
                            onUnarchiveWallet = { id ->
                                val name = archivedWallets.find { it.id == id }?.name ?: "akun ini"
                                pendingConfirm = ConfirmAction(
                                    title = "Pulihkan Penyimpanan?",
                                    message = "Akun $name akan ditampilkan kembali di Asset.",
                                    confirmLabel = "Pulihkan"
                                ) {
                                    core.unarchiveWallet(id)
                                    refreshKey++
                                    showNotice("Penyimpanan $name berhasil dipulihkan")
                                }
                            },
                            onDeleteWallet = { id ->
                                val name = archivedWallets.find { it.id == id }?.name ?: "akun ini"
                                pendingConfirm = ConfirmAction(
                                    title = "Hapus Permanen?",
                                    message = "Akun $name akan dihapus permanen. Pastikan tidak ada transaksi atau tagihan yang masih terhubung.",
                                    confirmLabel = "Hapus",
                                    isDestructive = true
                                ) {
                                    runCatching {
                                        core.deleteWallet(id)
                                    }.onSuccess {
                                        refreshKey++
                                        showNotice("Penyimpanan $name berhasil dihapus")
                                    }.onFailure {
                                        showNotice("Gagal menghapus $name (masih terhubung ke transaksi/tagihan)")
                                    }
                                }
                            },
                            expenseCategories = expenseCategories,
                            incomeCategories = incomeCategories,
                            archivedCategories = archivedCategories,
                            onAddCategory = { showAddCategoryDialog = true },
                            onArchiveCategory = { id ->
                                val name = allCategories.find { it.id == id }?.name ?: "kategori ini"
                                pendingConfirm = ConfirmAction(
                                    title = "Arsipkan Kategori?",
                                    message = "Kategori $name akan dipindahkan ke Arsip.",
                                    confirmLabel = "Arsip",
                                    isDestructive = true
                                ) {
                                    core.archiveCategory(id)
                                    refreshKey++
                                    showNotice("Kategori $name berhasil diarsipkan")
                                }
                            },
                            onUnarchiveCategory = { id ->
                                val name = archivedCategories.find { it.id == id }?.name ?: "kategori ini"
                                pendingConfirm = ConfirmAction(
                                    title = "Pulihkan Kategori?",
                                    message = "Kategori $name akan aktif kembali.",
                                    confirmLabel = "Pulihkan"
                                ) {
                                    core.unarchiveCategory(id)
                                    refreshKey++
                                    showNotice("Kategori $name berhasil dipulihkan")
                                }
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
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 8.dp, start = 16.dp, end = 16.dp)
        )
    }

    // Pop-up Konfirmasi Universal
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
                    Text(action.confirmLabel)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingConfirm = null }) {
                    Text("Batal")
                }
            }
        )
    }

    // Dialog daftar notifikasi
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
                                    Text(text = notice.message, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNotificationsDialog = false }) { Text("Tutup") }
            }
        )
    }

    if (showAddWalletDialog) {
        AddWalletDialog(
            onDismiss = { showAddWalletDialog = false },
            onSave = { name, initial ->
                pendingConfirm = ConfirmAction(
                    title = "Simpan Akun?",
                    message = "Tambahkan akun $name dengan saldo awal ${formatRupiah(initial)}?",
                    confirmLabel = "Simpan"
                ) {
                    core.addWallet(name, "Bank", initial)
                    refreshKey++
                    showNotice("Akun $name berhasil ditambahkan")
                    showAddWalletDialog = false
                }
            }
        )
    }

    walletToEdit?.let { editingWallet ->
        EditStorageDialog(
            wallet = editingWallet,
            onDismiss = { walletToEdit = null },
            onSave = { name, type, initial ->
                pendingConfirm = ConfirmAction(
                    title = "Simpan Perubahan?",
                    message = "Perbarui $name ($type) dengan saldo awal ${formatRupiah(initial)}?",
                    confirmLabel = "Simpan"
                ) {
                    core.updateWallet(editingWallet.id, name, type, initial)
                    refreshKey++
                    showNotice("Penyimpanan $name berhasil diperbarui")
                    walletToEdit = null
                }
            }
        )
    }

    if ((showAddTxDialog || txToEdit != null) && wallets.isNotEmpty()) {
        val editingTx = txToEdit
        AddTransactionDialog(
            wallets = wallets,
            categories = allCategories,
            initialTx = editingTx,
            onDismiss = {
                showAddTxDialog = false
                txToEdit = null
            },
            onSave = { kind, amount, walletId, toWalletId, categoryId, note, txDate, adminFee ->
                val feeInfo = if (kind == "transfer" && adminFee > 0L) " (+ admin ${formatRupiah(adminFee)})" else ""
                pendingConfirm = ConfirmAction(
                    title = if (editingTx == null) "Simpan Transaksi?" else "Simpan Perubahan?",
                    message = "Nominal ${formatRupiah(amount)}$feeInfo pada ${formatDate(txDate)}.",
                    confirmLabel = "Simpan"
                ) {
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
                        if (editingTx == null) "Transaksi berhasil ditambahkan"
                        else "Transaksi berhasil diperbarui"
                    )
                    showAddTxDialog = false
                    txToEdit = null
                }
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
                pendingConfirm = ConfirmAction(
                    title = if (editingBill == null) "Simpan Tagihan?" else "Simpan Perubahan?",
                    message = "Tagihan $name sebesar ${formatRupiah(amount)}.",
                    confirmLabel = "Simpan"
                ) {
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
                            null,
                            defaultWalletId,
                            note.ifBlank { null }
                        )
                    }
                    refreshKey++
                    val suffix = if (autoDeduct) " (autodebit)" else ""
                    showNotice(
                        if (editingBill == null) "Tagihan $name$suffix berhasil ditambahkan"
                        else "Tagihan $name berhasil diperbarui"
                    )
                    showAddBillDialog = false
                    billToEdit = null
                }
            }
        )
    }

    if (showAddStorageDialog) {
        AddStorageDialog(
            onDismiss = { showAddStorageDialog = false },
            onConfirm = { type, name ->
                pendingConfirm = ConfirmAction(
                    title = "Simpan Penyimpanan?",
                    message = "Tambahkan $name ($type)?",
                    confirmLabel = "Simpan"
                ) {
                    if (wallets.none { it.name.equals(name, ignoreCase = true) }) {
                        core.addWallet(name, type, 0L)
                        refreshKey++
                        showNotice("$name ($type) berhasil ditambahkan")
                    } else {
                        showNotice("Akun $name sudah ada")
                    }
                    showAddStorageDialog = false
                }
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
                pendingConfirm = ConfirmAction(
                    title = "Simpan Kategori?",
                    message = "Tambahkan kategori $name?",
                    confirmLabel = "Simpan"
                ) {
                    core.addCategory(name, kind)
                    refreshKey++
                    showNotice("Kategori $name berhasil ditambahkan")
                    showAddCategoryDialog = false
                }
            }
        )
    }
}
