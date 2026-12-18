package com.tabungan.app

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tabungan.app.ui.*
import java.io.File
import kotlinx.coroutines.launch
import uniffi.tabungan_core.Bill
import uniffi.tabungan_core.Category
import uniffi.tabungan_core.TabunganApp
import uniffi.tabungan_core.Transaction
import uniffi.tabungan_core.Wallet

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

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
    var billToPay by remember { mutableStateOf<Bill?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    fun showNotice(message: String) {
        coroutineScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    val tabTitles = listOf("Transaction", "Statistic", "Bills", "Asset", "Other")

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(tabTitles[selectedTab], fontWeight = FontWeight.Bold) }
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
                                2 -> showAddBillDialog = true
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
                        onAddStorageClick = { showAddStorageDialog = true }
                    )
                }
            }
        }

        // Notifikasi muncul di ATAS layar
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 8.dp, start = 16.dp, end = 16.dp)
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
            onSave = { name, amount, dueDate, isRecurring, defaultWalletId, note ->
                core.addBill(name, amount, dueDate, isRecurring, null, defaultWalletId, note.ifBlank { null })
                refreshKey++
                showNotice("Tagihan $name berhasil ditambahkan")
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
                onDismiss = { billToPay = null },
                onConfirm = { walletId ->
                    val now = System.currentTimeMillis() / 1000L
                    val nextDue = if (bill.isRecurring) bill.dueDate + (30L * 86400L) else null
                    core.payBill(bill.id, walletId, now, nextDue)
                    refreshKey++
                    showNotice("Tagihan ${bill.name} berhasil dibayar")
                    billToPay = null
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
fun HomeTab(
    wallets: List<Wallet>,
    balances: Map<Long, Long>,
    totalBalance: Long,
    transactions: List<Transaction>,
    categories: List<Category>,
    onAddWallet: () -> Unit,
    onArchiveWallet: (Long) -> Unit,
    onDeleteTx: (Long) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        "Total Saldo",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        formatRupiah(totalBalance),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Dompet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = onAddWallet) { Text("+ Tambah Dompet") }
            }
        }

        items(wallets, key = { it.id }) { wallet ->
            val saldo = balances[wallet.id] ?: 0L
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(wallet.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(formatRupiah(saldo), style = MaterialTheme.typography.bodyMedium)
                    }
                    if (wallets.size > 1) {
                        TextButton(onClick = { onArchiveWallet(wallet.id) }) {
                            Text("Arsip", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(8.dp))
            Text("Transaksi Terbaru", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }

        if (transactions.isEmpty()) {
            item {
                Text(
                    "Belum ada transaksi. Tekan + untuk mencatat pemasukan, pengeluaran, atau transfer.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(transactions, key = { it.id }) { tx ->
                val sign = when (tx.kind) {
                    "income" -> "+"
                    "expense" -> "-"
                    else -> "⇄ "
                }
                val color = when (tx.kind) {
                    "income" -> Color(0xFF4CAF50)
                    "expense" -> Color(0xFFEF5350)
                    else -> Color(0xFF64B5F6)
                }
                val walletName = wallets.find { it.id == tx.walletId }?.name ?: "Dompet #${tx.walletId}"
                val toWalletName = tx.toWalletId?.let { id -> wallets.find { it.id == id }?.name }
                val catName = tx.categoryId?.let { id -> categories.find { it.id == id }?.name }
                val subtitle = buildString {
                    append(walletName)
                    if (toWalletName != null) append(" → $toWalletName")
                    if (catName != null) append(" • $catName")
                }

                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                tx.note?.takeIf { it.isNotBlank() } ?: tx.kind.replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                "$sign${formatRupiah(tx.amount)}",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = color
                            )
                            TextButton(
                                onClick = { onDeleteTx(tx.id) },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                            ) {
                                Text("Hapus", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(80.dp)) }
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
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (bill.isRecurring) {
                                Text("Berulang bulanan", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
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

@Composable
fun CategoriesTab(
    expenseCategories: List<Category>,
    incomeCategories: List<Category>,
    onArchiveCategory: (Long) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text("Kategori Pengeluaran", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        items(expenseCategories, key = { "exp_${it.id}" }) { cat ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(cat.name, style = MaterialTheme.typography.bodyLarge)
                    TextButton(onClick = { onArchiveCategory(cat.id) }) {
                        Text("Arsip", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(8.dp))
            Text("Kategori Pemasukan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        items(incomeCategories, key = { "inc_${it.id}" }) { cat ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(cat.name, style = MaterialTheme.typography.bodyLarge)
                    TextButton(onClick = { onArchiveCategory(cat.id) }) {
                        Text("Arsip", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(80.dp)) }
    }
}
