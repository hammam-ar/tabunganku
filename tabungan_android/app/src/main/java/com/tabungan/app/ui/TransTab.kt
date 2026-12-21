package com.tabungan.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import uniffi.tabungan_core.Category
import uniffi.tabungan_core.Transaction
import uniffi.tabungan_core.Wallet
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class TransViewMode { DAILY, MONTHLY }

private const val INITIAL_PAGE = 5000

@Composable
fun TransTab(
    transactions: List<Transaction>,
    wallets: List<Wallet>,
    categories: List<Category>,
    notificationAction: @Composable () -> Unit = {},
    onEditTx: (Transaction) -> Unit,
    onDeleteTx: (Long) -> Unit
) {
    var viewMode by remember { mutableStateOf(TransViewMode.DAILY) }
    var selectedTx by remember { mutableStateOf<Transaction?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var isSearchExpanded by remember { mutableStateOf(false) }
    var filterKind by remember { mutableStateOf("all") } // all, expense, income, transfer
    var showFilterMenu by remember { mutableStateOf(false) }

    val searchFocusRequester = remember { FocusRequester() }
    val pagerState = rememberPagerState(initialPage = INITIAL_PAGE) { INITIAL_PAGE * 2 }
    val coroutineScope = rememberCoroutineScope()

    val walletMap = remember(wallets) { wallets.associateBy { it.id } }
    val categoryMap = remember(categories) { categories.associateBy { it.id } }

    val baseCal = remember {
        Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    LaunchedEffect(viewMode) {
        pagerState.scrollToPage(INITIAL_PAGE)
        if (viewMode == TransViewMode.MONTHLY) {
            isSearchExpanded = false
            showFilterMenu = false
        }
    }

    LaunchedEffect(isSearchExpanded) {
        if (isSearchExpanded) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    val searchedTransactions = remember(transactions, searchQuery, filterKind, walletMap, categoryMap) {
        val q = searchQuery.trim().lowercase(Locale.getDefault())
        transactions.filter { tx ->
            val matchKind = filterKind == "all" || tx.kind == filterKind
            if (!matchKind) return@filter false
            if (q.isEmpty()) return@filter true

            val note = tx.note?.lowercase(Locale.getDefault()).orEmpty()
            val wName = walletMap[tx.walletId]?.name?.lowercase(Locale.getDefault()).orEmpty()
            val toWName = tx.toWalletId?.let { walletMap[it]?.name?.lowercase(Locale.getDefault()) }.orEmpty()
            val cName = tx.categoryId?.let { categoryMap[it]?.name?.lowercase(Locale.getDefault()) }.orEmpty()
            val amountStr = tx.amount.toString()

            note.contains(q) || wName.contains(q) || toWName.contains(q) || cName.contains(q) || amountStr.contains(q)
        }
    }

    val filterOptions = remember {
        listOf(
            "all" to "Semua",
            "expense" to "Keluar",
            "income" to "Masuk",
            "transfer" to "Transfer"
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = viewMode == TransViewMode.DAILY,
                onClick = { viewMode = TransViewMode.DAILY },
                label = { Text("Harian".localized()) },
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = viewMode == TransViewMode.MONTHLY,
                onClick = { viewMode = TransViewMode.MONTHLY },
                label = { Text("Bulanan".localized()) },
                modifier = Modifier.weight(1f)
            )
            if (viewMode == TransViewMode.DAILY) {
                Box {
                    IconButton(onClick = { showFilterMenu = true }) {
                        Icon(
                            imageVector = Icons.Outlined.FilterList,
                            contentDescription = "Filter transaksi".localized(),
                            tint = if (filterKind != "all") {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    DropdownMenu(
                        expanded = showFilterMenu,
                        onDismissRequest = { showFilterMenu = false }
                    ) {
                        filterOptions.forEach { (key, label) ->
                            DropdownMenuItem(
                                text = { Text(label.localized()) },
                                trailingIcon = if (filterKind == key) {
                                    {
                                        Icon(
                                            imageVector = Icons.Outlined.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                } else null,
                                onClick = {
                                    filterKind = key
                                    showFilterMenu = false
                                }
                            )
                        }
                    }
                }

                IconButton(
                    onClick = {
                        if (isSearchExpanded) {
                            searchQuery = ""
                            isSearchExpanded = false
                        } else {
                            isSearchExpanded = true
                        }
                    }
                ) {
                    Icon(
                        imageVector = if (isSearchExpanded) Icons.Outlined.Close else Icons.Outlined.Search,
                        contentDescription = if (isSearchExpanded) "Tutup pencarian".localized() else "Cari transaksi".localized(),
                        tint = if (searchQuery.isNotEmpty() || isSearchExpanded) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
            notificationAction()
        }

        AnimatedVisibility(visible = viewMode == TransViewMode.DAILY && isSearchExpanded) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Cari catatan, dompet, kategori...".localized()) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Hapus teks pencarian".localized())
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp)
                    .focusRequester(searchFocusRequester)
            )
        }

        val currentOffset = pagerState.currentPage - INITIAL_PAGE
        val headerLabel = remember(viewMode, currentOffset, AppLanguageState.current) {
            val cal = baseCal.clone() as Calendar
            if (viewMode == TransViewMode.DAILY) {
                cal.add(Calendar.MONTH, currentOffset)
                SimpleDateFormat("MMMM yyyy", currentAppLocale()).format(cal.time)
            } else {
                cal.add(Calendar.YEAR, currentOffset)
                cal.get(Calendar.YEAR).toString()
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = {
                coroutineScope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
            }) { Text("‹".localized(), style = MaterialTheme.typography.headlineSmall) }

            Text(
                text = headerLabel,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            TextButton(onClick = {
                coroutineScope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
            }) { Text("›".localized(), style = MaterialTheme.typography.headlineSmall) }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val offset = page - INITIAL_PAGE
            val cal = baseCal.clone() as Calendar

            if (viewMode == TransViewMode.DAILY) {
                cal.add(Calendar.MONTH, offset)
                val targetYear = cal.get(Calendar.YEAR)
                val targetMonth = cal.get(Calendar.MONTH)

                val filtered = searchedTransactions.filter { tx ->
                    val tc = Calendar.getInstance().apply { timeInMillis = tx.transactionDate * 1000L }
                    tc.get(Calendar.YEAR) == targetYear && tc.get(Calendar.MONTH) == targetMonth
                }.sortedByDescending { it.transactionDate }

                DailyTransList(
                    transactions = filtered,
                    wallets = wallets,
                    categories = categories,
                    isFiltering = searchQuery.isNotBlank() || filterKind != "all",
                    onTxClick = { tx -> selectedTx = tx }
                )
            } else {
                cal.add(Calendar.YEAR, offset)
                val targetYear = cal.get(Calendar.YEAR)

                val filtered = transactions.filter { tx ->
                    val tc = Calendar.getInstance().apply { timeInMillis = tx.transactionDate * 1000L }
                    tc.get(Calendar.YEAR) == targetYear
                }

                MonthlySummaryList(transactions = filtered)
            }
        }
    }

    selectedTx?.let { tx ->
        TransactionDetailDialog(
            tx = tx,
            wallets = wallets,
            categories = categories,
            onDismiss = { selectedTx = null },
            onEdit = {
                selectedTx = null
                onEditTx(tx)
            },
            onDelete = {
                onDeleteTx(tx.id)
                selectedTx = null
            }
        )
    }
}

@Composable
private fun DailyTransList(
    transactions: List<Transaction>,
    wallets: List<Wallet>,
    categories: List<Category>,
    isFiltering: Boolean,
    onTxClick: (Transaction) -> Unit
) {
    if (transactions.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                if (isFiltering) "Transaksi tidak ditemukan di bulan ini."
                else "Belum ada transaksi di bulan ini.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    val grouped = transactions.groupBy { formatDate(it.transactionDate) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(bottom = 88.dp)
    ) {
        grouped.forEach { (dateLabel, itemsInDay) ->
            item(key = "hdr_$dateLabel") {
                val dayIncome = itemsInDay.filter { it.kind == "income" }.sumOf { it.amount }
                val dayExpense = itemsInDay.filter { it.kind == "expense" }.sumOf { it.amount }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 1.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = dateLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (dayIncome > 0L) {
                            Text(
                                "+${formatRupiah(dayIncome)}".localized(),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF4CAF50)
                            )
                        }
                        if (dayExpense > 0L) {
                            Text(
                                "-${formatRupiah(dayExpense)}".localized(),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFEF5350)
                            )
                        }
                    }
                }
            }

            items(itemsInDay, key = { it.id }) { tx ->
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

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onTxClick(tx) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Text(
                                tx.note?.takeIf { it.isNotBlank() } ?: tx.kind.replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            "$sign${formatRupiah(tx.amount)}".localized(),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = color,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TransactionDetailDialog(
    tx: Transaction,
    wallets: List<Wallet>,
    categories: List<Category>,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val kindLabel = when (tx.kind) {
        "income" -> "Pemasukan"
        "expense" -> "Pengeluaran"
        else -> "Transfer"
    }
    val kindColor = when (tx.kind) {
        "income" -> Color(0xFF4CAF50)
        "expense" -> Color(0xFFEF5350)
        else -> Color(0xFF64B5F6)
    }
    val sign = when (tx.kind) {
        "income" -> "+"
        "expense" -> "-"
        else -> "⇄ "
    }
    val walletName = wallets.find { it.id == tx.walletId }?.name ?: "Dompet #${tx.walletId}"
    val toWalletName = tx.toWalletId?.let { id -> wallets.find { it.id == id }?.name ?: "Dompet #$id" }
    val catName = tx.categoryId?.let { id -> categories.find { it.id == id }?.name } ?: "Tanpa Kategori"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Detail Transaksi".localized()) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "$sign${formatRupiah(tx.amount)}".localized(),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = kindColor
                )
                HorizontalDivider()
                DetailRow("Jenis".localized(), kindLabel.localized())
                DetailRow("Tanggal".localized(), formatDate(tx.transactionDate))
                DetailRow(if (tx.kind == "transfer") "Dari Dompet".localized() else "Dompet".localized(), walletName)
                if (toWalletName != null) {
                    DetailRow("Ke Dompet".localized(), toWalletName)
                    if (tx.kind == "transfer" && tx.adminFee > 0L) {
                        DetailRow("Biaya Admin".localized(), formatRupiah(tx.adminFee))
                    }
                } else {
                    DetailRow("Kategori".localized(), catName)
                }
                DetailRow("Catatan".localized(), tx.note?.takeIf { it.isNotBlank() } ?: "-")
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onEdit) {
                    Text("Edit".localized())
                }
                TextButton(onClick = onDismiss) {
                    Text("Tutup".localized())
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDelete) {
                Text("Hapus".localized(), color = MaterialTheme.colorScheme.error)
            }
        }
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label.localized(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun MonthlySummaryList(transactions: List<Transaction>) {
    val monthFormat = remember(AppLanguageState.current) {
        SimpleDateFormat("MMMM", currentAppLocale())
    }

    val summaries = remember(transactions) {
        (0..11).mapNotNull { monthIndex ->
            val inMonth = transactions.filter { tx ->
                val tc = Calendar.getInstance().apply { timeInMillis = tx.transactionDate * 1000L }
                tc.get(Calendar.MONTH) == monthIndex
            }
            if (inMonth.isEmpty()) {
                null
            } else {
                val income = inMonth.filter { it.kind == "income" }.sumOf { it.amount }
                val expense = inMonth.filter { it.kind == "expense" }.sumOf { it.amount }
                Triple(monthIndex, income, expense)
            }
        }.reversed()
    }

    if (summaries.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                "Belum ada transaksi di tahun ini.".localized(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(bottom = 88.dp)
    ) {
        items(summaries, key = { it.first }) { (monthIndex, income, expense) ->
            val cal = Calendar.getInstance().apply { set(Calendar.MONTH, monthIndex) }
            val monthName = monthFormat.format(Date(cal.timeInMillis))
            val net = income - expense

            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(monthName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Column(horizontalAlignment = Alignment.End) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "+${formatRupiah(income)}".localized(),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF4CAF50)
                            )
                            Text(
                                "-${formatRupiah(expense)}".localized(),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFEF5350)
                            )
                        }
                        Text(
                            formatRupiah(net),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
