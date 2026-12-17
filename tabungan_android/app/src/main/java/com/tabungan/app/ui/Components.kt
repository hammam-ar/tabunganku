package com.tabungan.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import uniffi.tabungan_core.Bill
import uniffi.tabungan_core.Category
import uniffi.tabungan_core.Wallet
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material.icons.rounded.EventNote

fun formatRupiah(amount: Long): String {
    val localeID = Locale("in", "ID")
    val formatter = NumberFormat.getCurrencyInstance(localeID)
    formatter.maximumFractionDigits = 0
    return formatter.format(amount)
}

fun formatDate(epochSeconds: Long): String {
    val sdf = SimpleDateFormat("dd MMM yyyy", Locale("in", "ID"))
    return sdf.format(Date(epochSeconds * 1000L))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickerField(
    label: String,
    dateEpochSeconds: Long,
    onDateSelected: (Long) -> Unit
) {
    var showPicker by remember { mutableStateOf(false) }

    OutlinedButton(
        onClick = { showPicker = true },
        modifier = Modifier.fillMaxWidth()
    ) {
        Text("$label: ${formatDate(dateEpochSeconds)}")
    }

    if (showPicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = dateEpochSeconds * 1000L
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            onDateSelected(millis / 1000L)
                        }
                        showPicker = false
                    }
                ) { Text("Pilih") }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text("Batal") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
fun AddWalletDialog(
    onDismiss: () -> Unit,
    onSave: (String, Long) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var balanceText by remember { mutableStateOf("0") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Dompet") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Dompet") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = balanceText,
                    onValueChange = { balanceText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Saldo Awal (Rp)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                if (name.isNotBlank()) onSave(name.trim(), balanceText.toLongOrNull() ?: 0L)
            }) { Text("Simpan") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
fun AddTransactionDialog(
    wallets: List<Wallet>,
    categories: List<Category>,
    onDismiss: () -> Unit,
    onSave: (
        kind: String,
        amount: Long,
        walletId: Long,
        toWalletId: Long?,
        categoryId: Long?,
        note: String,
        transactionDate: Long
    ) -> Unit
) {
    var kind by remember { mutableStateOf("expense") }
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var selectedWalletId by remember { mutableLongStateOf(wallets.first().id) }
    var selectedToWalletId by remember {
        mutableLongStateOf(if (wallets.size > 1) wallets[1].id else wallets.first().id)
    }
    var selectedCategoryId by remember { mutableStateOf<Long?>(null) }
    var selectedDate by remember { mutableLongStateOf(System.currentTimeMillis() / 1000L) }

    val filteredCategories = categories.filter { it.kind == kind }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Catat Transaksi") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Pilihan Tipe: Pengeluaran / Pemasukan / Transfer
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = kind == "expense",
                        onClick = { kind = "expense"; selectedCategoryId = null },
                        label = { Text("Keluar") }
                    )
                    FilterChip(
                        selected = kind == "income",
                        onClick = { kind = "income"; selectedCategoryId = null },
                        label = { Text("Masuk") }
                    )
                    if (wallets.size > 1) {
                        FilterChip(
                            selected = kind == "transfer",
                            onClick = { kind = "transfer"; selectedCategoryId = null },
                            label = { Text("Transfer") }
                        )
                    }
                }

                // Pilih Dompet Asal
                if (wallets.size > 1) {
                    Text(
                        if (kind == "transfer") "Dari Dompet:" else "Dompet:",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        wallets.forEach { w ->
                            FilterChip(
                                selected = selectedWalletId == w.id,
                                onClick = { selectedWalletId = w.id },
                                label = { Text(w.name) }
                            )
                        }
                    }
                }

                // Pilih Dompet Tujuan (Khusus Transfer)
                if (kind == "transfer") {
                    Text("Ke Dompet:", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        wallets.filter { it.id != selectedWalletId }.forEach { w ->
                            FilterChip(
                                selected = selectedToWalletId == w.id,
                                onClick = { selectedToWalletId = w.id },
                                label = { Text(w.name) }
                            )
                        }
                    }
                }

                // Pilih Kategori (jika bukan transfer)
                if (kind != "transfer" && filteredCategories.isNotEmpty()) {
                    Text("Kategori:", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        filteredCategories.forEach { c ->
                            FilterChip(
                                selected = selectedCategoryId == c.id,
                                onClick = { selectedCategoryId = if (selectedCategoryId == c.id) null else c.id },
                                label = { Text(c.name) }
                            )
                        }
                    }
                }

                // Pemilih Tanggal Transaksi
                DatePickerField(
                    label = "Tanggal",
                    dateEpochSeconds = selectedDate,
                    onDateSelected = { selectedDate = it }
                )

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Nominal (Rp)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Catatan (opsional)") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val amount = amountText.toLongOrNull() ?: 0L
                val toWallet = if (kind == "transfer") selectedToWalletId else null
                if (amount > 0L && (kind != "transfer" || toWallet != selectedWalletId)) {
                    onSave(kind, amount, selectedWalletId, toWallet, selectedCategoryId, note.trim(), selectedDate)
                }
            }) { Text("Simpan") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
fun AddBillDialog(
    wallets: List<Wallet>,
    onDismiss: () -> Unit,
    onSave: (name: String, amount: Long, dueDate: Long, isRecurring: Boolean, defaultWalletId: Long?, note: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var isRecurring by remember { mutableStateOf(true) }
    var selectedWalletId by remember { mutableStateOf(wallets.firstOrNull()?.id) }
    var selectedDueDate by remember {
        mutableLongStateOf((System.currentTimeMillis() / 1000L) + (30L * 86400L))
    }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Tagihan") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Tagihan (misal: Listrik, Wi-Fi)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Nominal (Rp)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )

                // Pemilih Tanggal Jatuh Tempo
                DatePickerField(
                    label = "Jatuh Tempo",
                    dateEpochSeconds = selectedDueDate,
                    onDateSelected = { selectedDueDate = it }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Berulang tiap bulan?", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = isRecurring, onCheckedChange = { isRecurring = it })
                }
                if (wallets.isNotEmpty()) {
                    Text("Dompet Default:", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        wallets.forEach { w ->
                            FilterChip(
                                selected = selectedWalletId == w.id,
                                onClick = { selectedWalletId = w.id },
                                label = { Text(w.name) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Catatan (opsional)") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val amount = amountText.toLongOrNull() ?: 0L
                if (name.isNotBlank() && amount > 0L) {
                    onSave(name.trim(), amount, selectedDueDate, isRecurring, selectedWalletId, note.trim())
                }
            }) { Text("Simpan") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
fun PayBillDialog(
    bill: Bill,
    wallets: List<Wallet>,
    onDismiss: () -> Unit,
    onConfirm: (walletId: Long) -> Unit
) {
    var selectedWalletId by remember {
        mutableLongStateOf(bill.defaultWalletId ?: wallets.first().id)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Bayar Tagihan") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${bill.name} — ${formatRupiah(bill.amount)}", style = MaterialTheme.typography.bodyLarge)
                Text("Pilih dompet pembayaran:", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    wallets.forEach { w ->
                        FilterChip(
                            selected = selectedWalletId == w.id,
                            onClick = { selectedWalletId = w.id },
                            label = { Text(w.name) }
                        )
                    }
                }
                if (bill.isRecurring) {
                    Text(
                        "Tagihan berulang: setelah dibayar, jadwal bulan depan akan otomatis dibuat.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(selectedWalletId) }) { Text("Bayar Sekarang") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
fun AddCategoryDialog(
    onDismiss: () -> Unit,
    onSave: (name: String, kind: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("expense") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Kategori") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = kind == "expense",
                        onClick = { kind = "expense" },
                        label = { Text("Pengeluaran") }
                    )
                    FilterChip(
                        selected = kind == "income",
                        onClick = { kind = "income" },
                        label = { Text("Pemasukan") }
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Kategori") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                if (name.isNotBlank()) onSave(name.trim(), kind)
            }) { Text("Simpan") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

data class NavTabItem(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

val appNavItems = listOf(
    NavTabItem(
        label = "Trans.",
        selectedIcon = Icons.AutoMirrored.Rounded.ReceiptLong,
        unselectedIcon = Icons.AutoMirrored.Outlined.ReceiptLong
    ),
    NavTabItem(
        label = "Stats.",
        selectedIcon = Icons.Rounded.Analytics,
        unselectedIcon = Icons.Outlined.Analytics
    ),
    NavTabItem(
        label = "Bills",
        selectedIcon = Icons.Rounded.EventNote,
        unselectedIcon = Icons.Outlined.EventNote
    ),
    NavTabItem(
        label = "Asset",
        selectedIcon = Icons.Rounded.AccountBalanceWallet,
        unselectedIcon = Icons.Outlined.AccountBalanceWallet
    ),
    NavTabItem(
        label = "Other",
        selectedIcon = Icons.Rounded.MoreHoriz,
        unselectedIcon = Icons.Outlined.MoreHoriz
    )
)

@Composable
fun ExpandingBottomBar(
    items: List<NavTabItem>,
    selectedIndex: Int,
    onItemSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 3.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEachIndexed { index, item ->
                val isSelected = selectedIndex == index
                val bgColor = if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                }
                val contentColor = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(bgColor)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onItemSelected(index) }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                        contentDescription = item.label,
                        tint = contentColor,
                        modifier = Modifier.size(22.dp)
                    )
                    AnimatedVisibility(
                        visible = isSelected,
                        enter = expandHorizontally() + fadeIn(),
                        exit = shrinkHorizontally() + fadeOut()
                    ) {
                        Row {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = item.label,
                                color = contentColor,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
