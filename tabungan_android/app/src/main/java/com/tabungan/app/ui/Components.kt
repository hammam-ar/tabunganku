package com.tabungan.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import uniffi.tabungan_core.Bill
import uniffi.tabungan_core.Category
import uniffi.tabungan_core.Transaction
import uniffi.tabungan_core.Wallet
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val AUTO_DEBIT_TAG = "[AUTO]"

fun formatRupiah(amount: Long, locale: Locale = currentAppLocale()): String {
    val formatter = NumberFormat.getCurrencyInstance(locale)
    formatter.maximumFractionDigits = 0
    return formatter.format(amount)
}

fun formatDate(epochSeconds: Long): String {
    val sdf = SimpleDateFormat("dd MMM yyyy", currentAppLocale())
    return sdf.format(Date(epochSeconds * 1000L))
}

@Composable
fun AddWalletDialog(
    onDismiss: () -> Unit,
    onSave: (name: String, initialBalance: Long) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var balanceText by remember { mutableStateOf("0") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Dompet".localized()) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Dompet".localized()) },
                    placeholder = { Text("Misal: BCA, Jago, GoPay, Cash".localized()) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = balanceText,
                    onValueChange = { balanceText = it.filter { c -> c.isDigit() } },
                    label = { Text("Saldo Awal (Rp)".localized()) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isNotEmpty()) {
                        onSave(trimmed, balanceText.toLongOrNull() ?: 0L)
                    }
                },
                enabled = name.trim().isNotEmpty()
            ) {
                Text("Simpan".localized())
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal".localized()) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTransactionDialog(
    wallets: List<Wallet>,
    categories: List<Category>,
    initialTx: Transaction? = null,
    onDismiss: () -> Unit,
    onSave: (
        kind: String,
        amount: Long,
        walletId: Long,
        toWalletId: Long?,
        categoryId: Long?,
        note: String,
        txDate: Long,
        adminFee: Long
    ) -> Unit
) {
    var kind by remember { mutableStateOf(initialTx?.kind ?: "expense") }
    var amountText by remember { mutableStateOf(initialTx?.amount?.toString() ?: "") }
    var note by remember { mutableStateOf(initialTx?.note ?: "") }
    var adminFeeText by remember {
        mutableStateOf(initialTx?.adminFee?.takeIf { it > 0L }?.toString() ?: "")
    }

    // Filter dompet langsung dari backend: Investasi hanya boleh dipilih di mode Transfer
    val availableSourceWallets = remember(kind, wallets) {
        if (kind == "transfer") {
            wallets
        } else {
            wallets.filter { !it.walletType.equals("Investasi", ignoreCase = true) }
        }
    }

    var selectedWallet by remember {
        mutableStateOf(
            initialTx?.let { tx -> wallets.find { it.id == tx.walletId } }
                ?: availableSourceWallets.firstOrNull()
                ?: wallets.firstOrNull()
        )
    }
    var walletExpanded by remember { mutableStateOf(false) }

    var selectedToWallet by remember {
        mutableStateOf(
            initialTx?.toWalletId?.let { id -> wallets.find { it.id == id } }
                ?: wallets.firstOrNull { it.id != selectedWallet?.id }
        )
    }
    var toWalletExpanded by remember { mutableStateOf(false) }

    // Kalau pindah dari Transfer ke Masuk/Keluar dan dompet yang terpilih ternyata Investasi, alihkan otomatis
    LaunchedEffect(kind, availableSourceWallets) {
        if (selectedWallet == null || availableSourceWallets.none { it.id == selectedWallet?.id }) {
            selectedWallet = availableSourceWallets.firstOrNull()
        }
    }

    val filteredCategories = remember(kind, categories) {
        categories.filter { it.kind == kind }
    }
    var selectedCategory by remember(kind, filteredCategories) {
        mutableStateOf(
            if (initialTx != null && initialTx.kind == kind) {
                filteredCategories.find { it.id == initialTx.categoryId }
            } else {
                filteredCategories.firstOrNull()
            }
        )
    }
    var categoryExpanded by remember { mutableStateOf(false) }

    var txDateMillis by remember {
        mutableStateOf(
            initialTx?.let { it.transactionDate * 1000L } ?: System.currentTimeMillis()
        )
    }
    var showDatePicker by remember { mutableStateOf(false) }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val amount = amountText.toLongOrNull() ?: 0L
    val valid = amount > 0L && selectedWallet != null &&
        (kind != "transfer" || selectedToWallet != null)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (initialTx == null) "Catat Transaksi".localized() else "Edit Transaksi".localized(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = kind == "expense",
                    onClick = { kind = "expense" },
                    label = { Text("Keluar".localized()) }
                )
                FilterChip(
                    selected = kind == "income",
                    onClick = { kind = "income" },
                    label = { Text("Masuk".localized()) }
                )
                FilterChip(
                    selected = kind == "transfer",
                    onClick = { kind = "transfer" },
                    label = { Text("Transfer".localized()) }
                )
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it.filter { c -> c.isDigit() } },
                label = { Text("Nominal (Rp)".localized()) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            ExposedDropdownMenuBox(
                expanded = walletExpanded,
                onExpandedChange = { walletExpanded = !walletExpanded }
            ) {
                OutlinedTextField(
                    value = selectedWallet?.name ?: "Pilih Dompet",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(if (kind == "transfer") "Dari Dompet".localized() else "Dompet".localized()) },
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = walletExpanded)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor()
                )
                ExposedDropdownMenu(
                    expanded = walletExpanded,
                    onDismissRequest = { walletExpanded = false }
                ) {
                    availableSourceWallets.forEach { w ->
                        DropdownMenuItem(
                            text = { Text(w.name) },
                            onClick = {
                                selectedWallet = w
                                if (selectedToWallet?.id == w.id) {
                                    selectedToWallet = wallets.firstOrNull { it.id != w.id }
                                }
                                walletExpanded = false
                            }
                        )
                    }
                }
            }

            if (kind == "transfer") {
                val targetWallets = wallets.filter { it.id != selectedWallet?.id }
                ExposedDropdownMenuBox(
                    expanded = toWalletExpanded,
                    onExpandedChange = { toWalletExpanded = !toWalletExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedToWallet?.name ?: "Pilih Tujuan",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Ke Dompet".localized()) },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = toWalletExpanded)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor()
                    )
                    ExposedDropdownMenu(
                        expanded = toWalletExpanded,
                        onDismissRequest = { toWalletExpanded = false }
                    ) {
                        targetWallets.forEach { w ->
                            DropdownMenuItem(
                                text = { Text(w.name) },
                                onClick = {
                                    selectedToWallet = w
                                    toWalletExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = adminFeeText,
                    onValueChange = { adminFeeText = it.filter { c -> c.isDigit() } },
                    label = { Text("Biaya Admin (opsional, Rp)".localized()) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                ExposedDropdownMenuBox(
                    expanded = categoryExpanded,
                    onExpandedChange = { categoryExpanded = !categoryExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedCategory?.name ?: "Tanpa Kategori",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Kategori".localized()) },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor()
                    )
                    ExposedDropdownMenu(
                        expanded = categoryExpanded,
                        onDismissRequest = { categoryExpanded = false }
                    ) {
                        filteredCategories.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text(cat.name) },
                                onClick = {
                                    selectedCategory = cat
                                    categoryExpanded = false
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Tanpa Kategori".localized()) },
                            onClick = {
                                selectedCategory = null
                                categoryExpanded = false
                            }
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = { showDatePicker = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Tanggal: ${formatDate(txDateMillis / 1000L)}".localized())
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Catatan (opsional)".localized()) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Batal".localized())
                }
                Button(
                    onClick = {
                        val walletId = selectedWallet?.id ?: return@Button
                        val fee = if (kind == "transfer") {
                            adminFeeText.toLongOrNull() ?: 0L
                        } else {
                            0L
                        }
                        onSave(
                            kind,
                            amount,
                            walletId,
                            if (kind == "transfer") selectedToWallet?.id else null,
                            if (kind == "transfer") null else selectedCategory?.id,
                            note.trim(),
                            txDateMillis / 1000L,
                            fee
                        )
                    },
                    enabled = valid,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (initialTx == null) "Simpan".localized() else "Perbarui".localized())
                }
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = txDateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { txDateMillis = it }
                        showDatePicker = false
                    }
                ) { Text("OK".localized()) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Batal".localized()) }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddBillDialog(
    wallets: List<Wallet>,
    initialBill: Bill? = null,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        amount: Long,
        dueDate: Long,
        isRecurring: Boolean,
        autoDeduct: Boolean,
        defaultWalletId: Long?,
        note: String
    ) -> Unit
) {
    val initialIsAuto = initialBill?.note?.contains(AUTO_DEBIT_TAG) == true
    val initialCleanNote = initialBill?.note?.replace(AUTO_DEBIT_TAG, "")?.trim() ?: ""

    // Filter dompet: Investasi tidak boleh dipilih sebagai pembayaran tagihan
    val payableWallets = remember(wallets) {
        wallets.filter { !it.walletType.equals("Investasi", ignoreCase = true) }
    }

    var name by remember { mutableStateOf(initialBill?.name ?: "") }
    var amountText by remember { mutableStateOf(initialBill?.amount?.toString() ?: "") }
    var isRecurring by remember { mutableStateOf(initialBill?.isRecurring ?: true) }
    var autoDeduct by remember { mutableStateOf(initialIsAuto) }
    var note by remember { mutableStateOf(initialCleanNote) }

    var selectedWallet by remember(payableWallets) {
        mutableStateOf(
            initialBill?.defaultWalletId?.let { id -> payableWallets.find { it.id == id } }
                ?: payableWallets.firstOrNull()
        )
    }
    var walletExpanded by remember { mutableStateOf(false) }

    var dueDateMillis by remember {
        mutableStateOf(
            initialBill?.let { it.dueDate * 1000L }
                ?: (System.currentTimeMillis() + 7L * 86400_000L)
        )
    }
    var showDatePicker by remember { mutableStateOf(false) }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val amount = amountText.toLongOrNull() ?: 0L

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (initialBill == null) "Tambah Tagihan".localized() else "Edit Tagihan".localized(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nama Tagihan".localized()) },
                placeholder = { Text("Misal: Biaya Admin BRI, Listrik".localized()) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it.filter { c -> c.isDigit() } },
                label = { Text("Nominal (Rp)".localized()) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            ExposedDropdownMenuBox(
                expanded = walletExpanded,
                onExpandedChange = { walletExpanded = !walletExpanded }
            ) {
                OutlinedTextField(
                    value = selectedWallet?.name ?: "Pilih Dompet",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Dompet Pembayaran".localized()) },
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = walletExpanded)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor()
                )
                ExposedDropdownMenu(
                    expanded = walletExpanded,
                    onDismissRequest = { walletExpanded = false }
                ) {
                    payableWallets.forEach { w ->
                        DropdownMenuItem(
                            text = { Text(w.name) },
                            onClick = {
                                selectedWallet = w
                                walletExpanded = false
                            }
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = { showDatePicker = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Jatuh Tempo: ${formatDate(dueDateMillis / 1000L)}".localized())
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Berulang bulanan".localized(), style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = isRecurring,
                    onCheckedChange = { isRecurring = it }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Otomatis potong saldo".localized(), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Langsung terpotong saat jatuh tempo".localized(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = autoDeduct,
                    onCheckedChange = { autoDeduct = it }
                )
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Catatan (opsional)".localized()) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Batal".localized())
                }
                Button(
                    onClick = {
                        val cleanNote = note.trim()
                        val finalNote = if (autoDeduct) {
                            if (cleanNote.isEmpty()) AUTO_DEBIT_TAG else "$cleanNote $AUTO_DEBIT_TAG"
                        } else {
                            cleanNote
                        }
                        onSave(
                            name.trim(),
                            amount,
                            dueDateMillis / 1000L,
                            isRecurring,
                            autoDeduct,
                            selectedWallet?.id,
                            finalNote
                        )
                    },
                    enabled = name.trim().isNotEmpty() && amount > 0L,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (initialBill == null) "Simpan".localized() else "Perbarui".localized())
                }
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = dueDateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { dueDateMillis = it }
                        showDatePicker = false
                    }
                ) { Text("OK".localized()) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Batal".localized()) }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
fun PayBillDialog(
    bill: Bill,
    wallets: List<Wallet>,
    balances: Map<Long, Long>,
    onDismiss: () -> Unit,
    onConfirm: (walletId: Long) -> Unit
) {
    // Filter dompet: Investasi tidak boleh dipakai bayar tagihan
    val payableWallets = remember(wallets) {
        wallets.filter { !it.walletType.equals("Investasi", ignoreCase = true) }
    }

    var selectedWalletId by remember(payableWallets) {
        mutableStateOf(
            bill.defaultWalletId?.takeIf { id -> payableWallets.any { it.id == id } }
                ?: payableWallets.firstOrNull()?.id
                ?: -1L
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Bayar ${bill.name}".localized()) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Nominal: ${formatRupiah(bill.amount)}".localized(), fontWeight = FontWeight.SemiBold)
                Text("Pilih dompet pembayaran:".localized(), style = MaterialTheme.typography.bodySmall)
                if (payableWallets.isEmpty()) {
                    Text(
                        "Tidak ada dompet non-investasi yang tersedia.".localized(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    payableWallets.forEach { w ->
                        val saldo = balances[w.id] ?: 0L
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedWalletId = w.id }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedWalletId == w.id,
                                onClick = { selectedWalletId = w.id }
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text(w.name, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "Saldo: ${formatRupiah(saldo)}".localized(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (saldo < bill.amount) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedWalletId) },
                enabled = selectedWalletId != -1L
            ) {
                Text("Bayar Sekarang".localized())
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal".localized()) }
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
        title = { Text("Tambah Kategori".localized()) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = kind == "expense",
                        onClick = { kind = "expense" },
                        label = { Text("Pengeluaran".localized()) }
                    )
                    FilterChip(
                        selected = kind == "income",
                        onClick = { kind = "income" },
                        label = { Text("Pemasukan".localized()) }
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Kategori".localized()) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isNotEmpty()) onSave(trimmed, kind)
                },
                enabled = name.trim().isNotEmpty()
            ) {
                Text("Simpan".localized())
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal".localized()) }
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
        label = "Transaction",
        selectedIcon = Icons.AutoMirrored.Rounded.ReceiptLong,
        unselectedIcon = Icons.AutoMirrored.Outlined.ReceiptLong
    ),
    NavTabItem(
        label = "Statistic",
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
                .padding(horizontal = 6.dp, vertical = 10.dp),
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
                        .padding(horizontal = if (isSelected) 12.dp else 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                        contentDescription = item.label.localized(),
                        tint = contentColor,
                        modifier = Modifier.size(22.dp)
                    )
                    AnimatedVisibility(
                        visible = isSelected,
                        enter = expandHorizontally() + fadeIn(),
                        exit = shrinkHorizontally() + fadeOut()
                    ) {
                        Row {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = item.label.localized(),
                                color = contentColor,
                                style = MaterialTheme.typography.labelMedium,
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
