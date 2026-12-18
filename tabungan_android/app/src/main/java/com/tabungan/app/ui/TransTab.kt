package com.tabungan.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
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
    onEditTx: (Transaction) -> Unit,
    onDeleteTx: (Long) -> Unit
) {
    var viewMode by remember { mutableStateOf(TransViewMode.DAILY) }
    var selectedTx by remember { mutableStateOf<Transaction?>(null) }

    val pagerState = rememberPagerState(initialPage = INITIAL_PAGE) { INITIAL_PAGE * 2 }
    val coroutineScope = rememberCoroutineScope()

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
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = viewMode == TransViewMode.DAILY,
                onClick = { viewMode = TransViewMode.DAILY },
                label = { Text("Harian") },
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = viewMode == TransViewMode.MONTHLY,
                onClick = { viewMode = TransViewMode.MONTHLY },
                label = { Text("Bulanan") },
                modifier = Modifier.weight(1f)
            )
        }

        val currentOffset = pagerState.currentPage - INITIAL_PAGE
        val headerLabel = remember(viewMode, currentOffset) {
            val cal = baseCal.clone() as Calendar
            if (viewMode == TransViewMode.DAILY) {
                cal.add(Calendar.MONTH, currentOffset)
                SimpleDateFormat("MMMM yyyy", Locale("in", "ID")).format(cal.time)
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
            }) { Text("‹", style = MaterialTheme.typography.headlineSmall) }

            Text(
                text = headerLabel,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            TextButton(onClick = {
                coroutineScope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
            }) { Text("›", style = MaterialTheme.typography.headlineSmall) }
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

                val filtered = transactions.filter { tx ->
                    val tc = Calendar.getInstance().apply { timeInMillis = tx.transactionDate * 1000L }
                    tc.get(Calendar.YEAR) == targetYear && tc.get(Calendar.MONTH) == targetMonth
                }.sortedByDescending { it.transactionDate }

                DailyTransList(
                    transactions = filtered,
                    wallets = wallets,
                    categories = categories,
                    onTxClick = { tx -> selectedTx = tx },
                    onDeleteTx = onDeleteTx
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
    onTxClick: (Transaction) -> Unit,
    onDeleteTx: (Long) -> Unit
) {
    if (transactions.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                "Belum ada transaksi di bulan ini.",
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
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 88.dp)
    ) {
        grouped.forEach { (dateLabel, itemsInDay) ->
            item(key = "hdr_$dateLabel") {
                val dayIncome = itemsInDay.filter { it.kind == "income" }.sumOf { it.amount }
                val dayExpense = itemsInDay.filter { it.kind == "expense" }.sumOf { it.amount }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = dateLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (dayIncome > 0L) {
                            Text(
                                "+${formatRupiah(dayIncome)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFF4CAF50)
                            )
                        }
                        if (dayExpense > 0L) {
                            Text(
                                "-${formatRupiah(dayExpense)}",
                                style = MaterialTheme.typography.labelMedium,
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
                            .padding(14.dp),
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
                                Text(
                                    "Hapus",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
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
        title = { Text("Detail Transaksi") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "$sign${formatRupiah(tx.amount)}",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = kindColor
                )
                HorizontalDivider()
                DetailRow("Jenis", kindLabel)
                DetailRow("Tanggal", formatDate(tx.transactionDate))
                DetailRow(if (tx.kind == "transfer") "Dari Dompet" else "Dompet", walletName)
                if (toWalletName != null) {
                    DetailRow("Ke Dompet", toWalletName)
                } else {
                    DetailRow("Kategori", catName)
                }
                DetailRow("Catatan", tx.note?.takeIf { it.isNotBlank() } ?: "-")
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onEdit) {
                    Text("Edit")
                }
                TextButton(onClick = onDismiss) {
                    Text("Tutup")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDelete) {
                Text("Hapus", color = MaterialTheme.colorScheme.error)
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
            text = label,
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
    val monthFormat = remember { SimpleDateFormat("MMMM", Locale("in", "ID")) }

    val summaries = remember(transactions) {
        (0..11).map { monthIndex ->
            val inMonth = transactions.filter { tx ->
                val tc = Calendar.getInstance().apply { timeInMillis = tx.transactionDate * 1000L }
                tc.get(Calendar.MONTH) == monthIndex
            }
            val income = inMonth.filter { it.kind == "income" }.sumOf { it.amount }
            val expense = inMonth.filter { it.kind == "expense" }.sumOf { it.amount }
            Triple(monthIndex, income, expense)
        }.reversed()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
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
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(monthName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    Column(horizontalAlignment = Alignment.End) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                "+${formatRupiah(income)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF4CAF50)
                            )
                            Text(
                                "-${formatRupiah(expense)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFEF5350)
                            )
                        }
                        Text(
                            formatRupiah(net),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
