package com.tabungan.app.ui

import androidx.compose.ui.res.stringResource
import com.tabungan.app.R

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

fun formatRupiah(
    amount: Long,
    locale: Locale = currentAppLocale(),
    currencySymbol: String = CurrencySymbolState.current
): String {
    val formatter = NumberFormat.getNumberInstance(locale)
    formatter.maximumFractionDigits = 0
    return "$currencySymbol ${formatter.format(amount)}"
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
        title = { Text(stringResource(R.string.label_tambah_dompet)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.label_nama_dompet)) },
                    placeholder = { Text(stringResource(R.string.label_misal_bca_jago_gopay_cash)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = balanceText,
                    onValueChange = { balanceText = it.filter { c -> c.isDigit() } },
                    label = { Text(stringResource(R.string.label_saldo_awal_rp)) },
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
                Text(stringResource(R.string.label_simpan))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.label_batal)) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTransactionDialog(
    wallets: List<Wallet>,
    categories: List<Category>,
    appLanguageTag: String,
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

    val availableSourceWallets = remember(kind, wallets, appLanguageTag) {
        if (kind == "transfer") {
            wallets.sortedAlphabetically(appLanguageTag) { it.name }
        } else {
            wallets
                .filter { !it.walletType.equals("Investasi", ignoreCase = true) }
                .sortedAlphabetically(appLanguageTag) { it.name }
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

    LaunchedEffect(kind, availableSourceWallets) {
        if (selectedWallet == null || availableSourceWallets.none { it.id == selectedWallet?.id }) {
            selectedWallet = availableSourceWallets.firstOrNull()
        }
    }

    val filteredCategories = remember(kind, categories, appLanguageTag) {
        categories
            .filter { it.kind == kind }
            .sortedAlphabetically(appLanguageTag) { it.name }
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
                text = if (initialTx == null) stringResource(R.string.label_catat_transaksi) else stringResource(R.string.label_edit_transaksi),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = kind == "expense",
                    onClick = { kind = "expense" },
                    label = { Text(stringResource(R.string.label_keluar)) }
                )
                FilterChip(
                    selected = kind == "income",
                    onClick = { kind = "income" },
                    label = { Text(stringResource(R.string.label_masuk)) }
                )
                FilterChip(
                    selected = kind == "transfer",
                    onClick = { kind = "transfer" },
                    label = { Text(stringResource(R.string.label_transfer)) }
                )
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it.filter { c -> c.isDigit() } },
                label = { Text(stringResource(R.string.label_nominal_rp)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            ExposedDropdownMenuBox(
                expanded = walletExpanded,
                onExpandedChange = { walletExpanded = !walletExpanded }
            ) {
                OutlinedTextField(
                    value = selectedWallet?.name ?: stringResource(R.string.label_pilih_dompet),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(if (kind == "transfer") stringResource(R.string.label_dari_dompet) else stringResource(R.string.label_dompet)) },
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
                val targetWallets = remember(wallets, selectedWallet, appLanguageTag) {
                    wallets
                        .filter { it.id != selectedWallet?.id }
                        .sortedAlphabetically(appLanguageTag) { it.name }
                }
                ExposedDropdownMenuBox(
                    expanded = toWalletExpanded,
                    onExpandedChange = { toWalletExpanded = !toWalletExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedToWallet?.name ?: stringResource(R.string.label_pilih_tujuan),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.label_ke_dompet)) },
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
                    label = { Text(stringResource(R.string.label_biaya_admin_opsional_rp)) },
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
                        value = selectedCategory?.name ?: stringResource(R.string.label_tanpa_kategori),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.label_kategori)) },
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
                            text = { Text(stringResource(R.string.label_tanpa_kategori)) },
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
                Text(stringResource(R.string.label_tanggal_formatdate_txdatemillis_1000l, formatDate(txDateMillis / 1000L)))
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text(stringResource(R.string.label_catatan_opsional)) },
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
                    Text(stringResource(R.string.label_batal))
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
                    Text(if (initialTx == null) stringResource(R.string.label_simpan) else stringResource(R.string.label_perbarui))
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
                ) { Text(stringResource(R.string.label_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.label_batal)) }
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
                text = if (initialBill == null) stringResource(R.string.label_tambah_tagihan) else stringResource(R.string.label_edit_tagihan),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.label_nama_tagihan)) },
                placeholder = { Text(stringResource(R.string.label_misal_biaya_admin_bri_listrik)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it.filter { c -> c.isDigit() } },
                label = { Text(stringResource(R.string.label_nominal_rp)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            ExposedDropdownMenuBox(
                expanded = walletExpanded,
                onExpandedChange = { walletExpanded = !walletExpanded }
            ) {
                OutlinedTextField(
                    value = selectedWallet?.name ?: stringResource(R.string.label_pilih_dompet),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.label_dompet_pembayaran)) },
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
                Text(stringResource(R.string.label_jatuh_tempo_formatdate_duedatemillis_1000l, formatDate(dueDateMillis / 1000L)))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.label_berulang_bulanan), style = MaterialTheme.typography.bodyMedium)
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
                    Text(stringResource(R.string.label_otomatis_potong_saldo), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        stringResource(R.string.label_langsung_terpotong_saat_jatuh_tempo),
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
                label = { Text(stringResource(R.string.label_catatan_opsional)) },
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
                    Text(stringResource(R.string.label_batal))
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
                    Text(if (initialBill == null) stringResource(R.string.label_simpan) else stringResource(R.string.label_perbarui))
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
                ) { Text(stringResource(R.string.label_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.label_batal)) }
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
        title = { Text(stringResource(R.string.label_bayar_bill_name, bill.name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.label_bill_amount, formatRupiah(bill.amount)), fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.label_pilih_dompet_pembayaran), style = MaterialTheme.typography.bodySmall)
                if (payableWallets.isEmpty()) {
                    Text(
                        stringResource(R.string.label_tidak_ada_dompet_non_investasi_yang_tersedia),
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
                                    stringResource(R.string.label_balance_amount, formatRupiah(saldo)),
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
                Text(stringResource(R.string.label_bayar_sekarang))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.label_batal)) }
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
        title = { Text(stringResource(R.string.label_tambah_kategori)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = kind == "expense",
                        onClick = { kind = "expense" },
                        label = { Text(stringResource(R.string.label_pengeluaran)) }
                    )
                    FilterChip(
                        selected = kind == "income",
                        onClick = { kind = "income" },
                        label = { Text(stringResource(R.string.label_pemasukan)) }
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.label_nama_kategori)) },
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
                Text(stringResource(R.string.label_simpan))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.label_batal)) }
        }
    )
}

data class NavTabItem(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

val appNavItems = listOf(
    NavTabItem(
        labelRes = R.string.label_transaksi,
        selectedIcon = Icons.AutoMirrored.Rounded.ReceiptLong,
        unselectedIcon = Icons.AutoMirrored.Outlined.ReceiptLong
    ),
    NavTabItem(
        labelRes = R.string.label_statistik,
        selectedIcon = Icons.Rounded.Analytics,
        unselectedIcon = Icons.Outlined.Analytics
    ),
    NavTabItem(
        labelRes = R.string.label_tagihan,
        selectedIcon = Icons.Rounded.EventNote,
        unselectedIcon = Icons.Outlined.EventNote
    ),
    NavTabItem(
        labelRes = R.string.label_aset,
        selectedIcon = Icons.Rounded.AccountBalanceWallet,
        unselectedIcon = Icons.Outlined.AccountBalanceWallet
    ),
    NavTabItem(
        labelRes = R.string.label_lainnya,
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
                        contentDescription = stringResource(item.labelRes),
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
                                text = stringResource(item.labelRes),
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
