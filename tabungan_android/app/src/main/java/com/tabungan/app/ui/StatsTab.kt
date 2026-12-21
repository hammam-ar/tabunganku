package com.tabungan.app.ui

import androidx.compose.ui.res.stringResource
import com.tabungan.app.R

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import uniffi.tabungan_core.Category
import uniffi.tabungan_core.Transaction
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

enum class StatsPeriod(val labelRes: Int) {
    WEEKLY(R.string.label_mingguan),
    MONTHLY(R.string.label_bulanan),
    YEARLY(R.string.label_tahunan)
}

private const val STATS_INITIAL_PAGE = 5000

private val chartColors = listOf(
    Color(0xFF4CAF50),
    Color(0xFF2196F3),
    Color(0xFFFF9800),
    Color(0xFFE91E63),
    Color(0xFF9C27B0),
    Color(0xFF00BCD4),
    Color(0xFFFFC107),
    Color(0xFF8BC34A),
    Color(0xFFFF5722),
    Color(0xFF607D8B)
)

data class CategoryStat(
    val name: String,
    val amount: Long,
    val percentage: Float,
    val color: Color
)

@Composable
fun StatsTab(
    transactions: List<Transaction>,
    categories: List<Category>,
    notificationAction: @Composable () -> Unit = {}
) {
    var period by remember { mutableStateOf(StatsPeriod.MONTHLY) }
    var periodMenuExpanded by remember { mutableStateOf(false) }
    var selectedKind by remember { mutableStateOf("expense") }

    val pagerState = rememberPagerState(initialPage = STATS_INITIAL_PAGE) { STATS_INITIAL_PAGE * 2 }
    val coroutineScope = rememberCoroutineScope()

    val baseCal = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    LaunchedEffect(period) {
        pagerState.scrollToPage(STATS_INITIAL_PAGE)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                OutlinedButton(
                    onClick = { periodMenuExpanded = true },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(stringResource(period.labelRes))
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
                DropdownMenu(
                    expanded = periodMenuExpanded,
                    onDismissRequest = { periodMenuExpanded = false }
                ) {
                    StatsPeriod.entries.forEach { item ->
                        DropdownMenuItem(
                            text = { Text(stringResource(item.labelRes)) },
                            onClick = {
                                period = item
                                periodMenuExpanded = false
                            }
                        )
                    }
                }
            }

            notificationAction()
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = selectedKind == "expense",
                onClick = { selectedKind = "expense" },
                label = {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(stringResource(R.string.label_pengeluaran), maxLines = 1)
                    }
                },
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = selectedKind == "income",
                onClick = { selectedKind = "income" },
                label = {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(stringResource(R.string.label_pemasukan), maxLines = 1)
                    }
                },
                modifier = Modifier.weight(1f)
            )
        }

        val currentOffset = pagerState.currentPage - STATS_INITIAL_PAGE
        val headerLabel = remember(period, currentOffset, currentAppLocale()) {
            val cal = baseCal.clone() as Calendar
            when (period) {
                StatsPeriod.WEEKLY -> {
                    cal.add(Calendar.WEEK_OF_YEAR, currentOffset)
                    cal.set(Calendar.DAY_OF_WEEK, cal.firstDayOfWeek)
                    val start = cal.time
                    cal.add(Calendar.DAY_OF_YEAR, 6)
                    val end = cal.time
                    val fmt = SimpleDateFormat("dd MMM", currentAppLocale())
                    val yearFmt = SimpleDateFormat("yyyy", currentAppLocale())
                    "${fmt.format(start)} - ${fmt.format(end)} ${yearFmt.format(end)}"
                }
                StatsPeriod.MONTHLY -> {
                    cal.set(Calendar.DAY_OF_MONTH, 1)
                    cal.add(Calendar.MONTH, currentOffset)
                    SimpleDateFormat("MMMM yyyy", currentAppLocale()).format(cal.time)
                }
                StatsPeriod.YEARLY -> {
                    cal.add(Calendar.YEAR, currentOffset)
                    cal.get(Calendar.YEAR).toString()
                }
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
            }) { Text(stringResource(R.string.label_text_2), style = MaterialTheme.typography.headlineSmall) }

            Text(
                text = headerLabel,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            TextButton(onClick = {
                coroutineScope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
            }) { Text(stringResource(R.string.label_text_3), style = MaterialTheme.typography.headlineSmall) }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val offset = page - STATS_INITIAL_PAGE
            val filtered = remember(transactions, period, offset, selectedKind) {
                val cal = baseCal.clone() as Calendar
                val (startMillis, endMillis) = when (period) {
                    StatsPeriod.WEEKLY -> {
                        cal.add(Calendar.WEEK_OF_YEAR, offset)
                        cal.set(Calendar.DAY_OF_WEEK, cal.firstDayOfWeek)
                        val start = cal.timeInMillis
                        cal.add(Calendar.DAY_OF_YEAR, 7)
                        start to cal.timeInMillis
                    }
                    StatsPeriod.MONTHLY -> {
                        cal.set(Calendar.DAY_OF_MONTH, 1)
                        cal.add(Calendar.MONTH, offset)
                        val start = cal.timeInMillis
                        cal.add(Calendar.MONTH, 1)
                        start to cal.timeInMillis
                    }
                    StatsPeriod.YEARLY -> {
                        cal.set(Calendar.DAY_OF_YEAR, 1)
                        cal.add(Calendar.YEAR, offset)
                        val start = cal.timeInMillis
                        cal.add(Calendar.YEAR, 1)
                        start to cal.timeInMillis
                    }
                }
                transactions.filter { tx ->
                    val millis = tx.transactionDate * 1000L
                    tx.kind == selectedKind && millis >= startMillis && millis < endMillis
                }
            }

            val totalAmount = remember(filtered) { filtered.sumOf { it.amount } }
            val uncategorizedLabel = stringResource(R.string.label_lainnya)
            val stats = remember(filtered, categories, totalAmount) {
                if (totalAmount == 0L) emptyList()
                else {
                    filtered.groupBy { it.categoryId }
                        .map { (catId, txs) ->
                            val name = catId?.let { id -> categories.find { it.id == id }?.name }
                                ?: uncategorizedLabel
                            val amount = txs.sumOf { it.amount }
                            name to amount
                        }
                        .sortedByDescending { it.second }
                        .mapIndexed { index, (name, amount) ->
                            CategoryStat(
                                name = name,
                                amount = amount,
                                percentage = (amount.toFloat() / totalAmount.toFloat()) * 100f,
                                color = chartColors[index % chartColors.size]
                            )
                        }
                }
            }

            if (stats.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (selectedKind == "expense") {
                            stringResource(R.string.label_belum_ada_pengeluaran_di_periode_ini)
                        } else {
                            stringResource(R.string.label_belum_ada_pemasukan_di_periode_ini)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp)
                ) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            PieChart(
                                stats = stats,
                                modifier = Modifier.size(200.dp)
                            )
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = if (selectedKind == "expense") stringResource(R.string.label_pengeluaran) else stringResource(R.string.label_pemasukan),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formatRupiah(totalAmount),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    items(stats, key = { it.name }) { stat ->
                        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(stat.color)
                                )
                                Text(
                                    text = stat.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = String.format(currentAppLocale(), "%.1f%%", stat.percentage),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formatRupiah(stat.amount),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold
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
private fun PieChart(
    stats: List<CategoryStat>,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val strokeWidth = 36.dp.toPx()
        val diameter = size.minDimension - strokeWidth
        val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
        val arcSize = Size(diameter, diameter)

        var startAngle = -90f
        stats.forEach { stat ->
            val sweepAngle = (stat.percentage / 100f) * 360f
            drawArc(
                color = stat.color,
                startAngle = startAngle,
                sweepAngle = sweepAngle,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
            )
            startAngle += sweepAngle
        }
    }
}
