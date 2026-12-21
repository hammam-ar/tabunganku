package com.tabungan.app.ui

import androidx.compose.ui.res.stringResource
import com.tabungan.app.R

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

private enum class AssetDetailMode { DAILY, MONTHLY }

private const val ASSET_INITIAL_PAGE = 5000

@Composable
fun AssetTab(
    wallets: List<Wallet>,
    appLanguageTag: String,
    balances: Map<Long, Long>,
    totalBalance: Long,
    onWalletClick: (Wallet) -> Unit,
    onArchiveWallet: (Long) -> Unit
) {
    val liquidWallets = remember(wallets, appLanguageTag) {
        wallets
            .filter { !it.walletType.equals("Investasi", ignoreCase = true) }
            .sortedAlphabetically(appLanguageTag) { it.name }
    }
    val investmentWallets = remember(wallets, appLanguageTag) {
        wallets
            .filter { it.walletType.equals("Investasi", ignoreCase = true) }
            .sortedAlphabetically(appLanguageTag) { it.name }
    }

    val liquidTotal = remember(liquidWallets, balances) {
        liquidWallets.sumOf { balances[it.id] ?: 0L }
    }
    val investmentTotal = remember(investmentWallets, balances) {
        investmentWallets.sumOf { balances[it.id] ?: 0L }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = 32.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = stringResource(R.string.label_total_saldo_kas_bank),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = formatRupiah(liquidTotal),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 12.dp),
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.2f)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = stringResource(R.string.label_saldo_investasi),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                            Text(
                                text = formatRupiah(investmentTotal),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = stringResource(R.string.label_total_keseluruhan),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                            Text(
                                text = formatRupiah(totalBalance),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }
        }

        if (liquidWallets.isNotEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.label_kas_bank_e_wallet),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            items(liquidWallets, key = { it.id }) { wallet ->
                val saldo = balances[wallet.id] ?: 0L
                WalletRowCard(
                    wallet = wallet,
                    saldo = saldo,
                    canArchive = wallets.size > 1,
                    onClick = { onWalletClick(wallet) },
                    onArchive = { onArchiveWallet(wallet.id) }
                )
            }
        }

        if (investmentWallets.isNotEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.label_investasi),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            items(investmentWallets, key = { it.id }) { wallet ->
                val saldo = balances[wallet.id] ?: 0L
                WalletRowCard(
                    wallet = wallet,
                    saldo = saldo,
                    canArchive = wallets.size > 1,
                    onClick = { onWalletClick(wallet) },
                    onArchive = { onArchiveWallet(wallet.id) }
                )
            }
        }
    }
}

@Composable
private fun WalletRowCard(
    wallet: Wallet,
    saldo: Long,
    canArchive: Boolean,
    onClick: () -> Unit,
    onArchive: () -> Unit
) {
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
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
                    text = wallet.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = formatRupiah(saldo),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (canArchive) {
                TextButton(onClick = onArchive) {
                    Text(stringResource(R.string.label_arsip), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssetDetailScreen(
    wallet: Wallet,
    allWallets: List<Wallet>,
    currentBalance: Long,
    transactions: List<Transaction>,
    categories: List<Category>,
    onBack: () -> Unit
) {
    var mode by remember { mutableStateOf(AssetDetailMode.DAILY) }
    val pagerState = rememberPagerState(initialPage = ASSET_INITIAL_PAGE) { ASSET_INITIAL_PAGE * 2 }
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

    LaunchedEffect(mode) {
        pagerState.scrollToPage(ASSET_INITIAL_PAGE)
    }

    val walletTx = remember(transactions, wallet.id) {
        transactions.filter { it.walletId == wallet.id || it.toWalletId == wallet.id }
    }

    val currentOffset = pagerState.currentPage - ASSET_INITIAL_PAGE
    val headerLabel = remember(mode, currentOffset, currentAppLocale()) {
        val cal = baseCal.clone() as Calendar
        if (mode == AssetDetailMode.DAILY) {
            cal.add(Calendar.MONTH, currentOffset)
            SimpleDateFormat("MMMM yyyy", currentAppLocale()).format(cal.time)
        } else {
            cal.add(Calendar.YEAR, currentOffset)
            cal.get(Calendar.YEAR).toString()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(wallet.name, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.label_kembali)
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = mode == AssetDetailMode.DAILY,
                        onClick = { mode = AssetDetailMode.DAILY },
                        label = { Text(stringResource(R.string.label_harian), style = MaterialTheme.typography.labelMedium) }
                    )
                    FilterChip(
                        selected = mode == AssetDetailMode.MONTHLY,
                        onClick = { mode = AssetDetailMode.MONTHLY },
                        label = { Text(stringResource(R.string.label_bulanan), style = MaterialTheme.typography.labelMedium) }
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = {
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(pagerState.currentPage - 1)
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                    ) { Text(stringResource(R.string.label_text_2), style = MaterialTheme.typography.titleLarge) }
                    Text(
                        text = headerLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(
                        onClick = {
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(pagerState.currentPage + 1)
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                    ) { Text(stringResource(R.string.label_text_3), style = MaterialTheme.typography.titleLarge) }
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) { page ->
                val offset = page - ASSET_INITIAL_PAGE
                val cal = (baseCal.clone() as Calendar).apply {
                    if (mode == AssetDetailMode.DAILY) add(Calendar.MONTH, offset)
                    else add(Calendar.YEAR, offset)
                }
                val targetYear = cal.get(Calendar.YEAR)
                val targetMonth = cal.get(Calendar.MONTH)

                val periodTx = walletTx.filter { tx ->
                    val tc = Calendar.getInstance().apply { timeInMillis = tx.transactionDate * 1000L }
                    if (mode == AssetDetailMode.DAILY) {
                        tc.get(Calendar.YEAR) == targetYear && tc.get(Calendar.MONTH) == targetMonth
                    } else {
                        tc.get(Calendar.YEAR) == targetYear
                    }
                }.sortedByDescending { it.transactionDate }

                var incomeTotal = 0L
                var expenseTotal = 0L
                periodTx.forEach { tx ->
                    when (tx.kind) {
                        "income" -> if (tx.walletId == wallet.id) incomeTotal += tx.amount
                        "expense" -> if (tx.walletId == wallet.id) expenseTotal += tx.amount
                        "transfer" -> {
                            if (tx.toWalletId == wallet.id) incomeTotal += tx.amount
                            else if (tx.walletId == wallet.id) expenseTotal += tx.amount
                        }
                    }
                }
                val periodNet = incomeTotal - expenseTotal

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            SummaryStat(stringResource(R.string.label_masuk), incomeTotal, Color(0xFF4CAF50), Modifier.weight(1f))
                            SummaryStat(stringResource(R.string.label_keluar), expenseTotal, Color(0xFFEF5350), Modifier.weight(1f))
                            SummaryStat(stringResource(R.string.label_total), periodNet, MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
                            SummaryStat(stringResource(R.string.label_akumulasi), currentBalance, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                        }
                    }

                    if (periodTx.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.label_belum_ada_transaksi_di_periode_ini),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else if (mode == AssetDetailMode.DAILY) {
                        val grouped = periodTx.groupBy { formatDate(it.transactionDate) }
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentPadding = PaddingValues(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            grouped.forEach { (dateLabel, itemsInDay) ->
                                item(key = "ahdr_${page}_$dateLabel") {
                                    Text(
                                        text = dateLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                                    )
                                }
                                items(itemsInDay, key = { "atx_${page}_${it.id}" }) { tx ->
                                    val isIncoming = tx.kind == "income" ||
                                        (tx.kind == "transfer" && tx.toWalletId == wallet.id)
                                    val sign = if (isIncoming) "+" else "-"
                                    val amtColor = if (isIncoming) Color(0xFF4CAF50) else Color(0xFFEF5350)

                                    val subtitle = when (tx.kind) {
                                        "transfer" -> {
                                            if (tx.toWalletId == wallet.id) {
                                                val fromName = allWallets.find { it.id == tx.walletId }?.name
                                                    ?: stringResource(R.string.label_dompet)
                                                stringResource(R.string.label_transfer_dari_name, fromName)
                                            } else {
                                                val toName = allWallets.find { it.id == tx.toWalletId }?.name
                                                    ?: stringResource(R.string.label_dompet)
                                                stringResource(R.string.label_transfer_ke_name, toName)
                                            }
                                        }
                                        else -> categories.find { it.id == tx.categoryId }?.name
                                            ?: stringResource(R.string.label_tanpa_kategori)
                                    }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = tx.note?.takeIf { it.isNotBlank() } ?: subtitle,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = subtitle,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = stringResource(R.string.label_signed_amount, sign, formatRupiah(tx.amount)),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = amtColor
                                        )
                                    }
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                    )
                                }
                            }
                        }
                    } else {
                        val monthFormat = remember(currentAppLocale()) {
                            SimpleDateFormat("MMMM", currentAppLocale())
                        }
                        val summaries = remember(periodTx, wallet.id) {
                            (0..11).map { monthIndex ->
                                val inMonth = periodTx.filter { tx ->
                                    val tc = Calendar.getInstance().apply { timeInMillis = tx.transactionDate * 1000L }
                                    tc.get(Calendar.MONTH) == monthIndex
                                }
                                var inc = 0L
                                var exp = 0L
                                inMonth.forEach { tx ->
                                    when (tx.kind) {
                                        "income" -> if (tx.walletId == wallet.id) inc += tx.amount
                                        "expense" -> if (tx.walletId == wallet.id) exp += tx.amount
                                        "transfer" -> {
                                            if (tx.toWalletId == wallet.id) inc += tx.amount
                                            else if (tx.walletId == wallet.id) exp += tx.amount
                                        }
                                    }
                                }
                                Triple(monthIndex, inc, exp)
                            }.reversed()
                        }

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentPadding = PaddingValues(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(summaries, key = { "am_${page}_${it.first}" }) { (monthIndex, inc, exp) ->
                                val mc = Calendar.getInstance().apply { set(Calendar.MONTH, monthIndex) }
                                val monthName = monthFormat.format(Date(mc.timeInMillis))
                                val net = inc - exp

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = monthName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text(
                                            text = stringResource(R.string.label_income_amount_short, formatRupiah(inc)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF4CAF50)
                                        )
                                        Text(
                                            text = stringResource(R.string.label_expense_amount_short, formatRupiah(exp)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFFEF5350)
                                        )
                                        Text(
                                            text = formatRupiah(net),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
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
private fun SummaryStat(
    label: String,
    amount: Long,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Text(
            text = formatRupiah(amount),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
