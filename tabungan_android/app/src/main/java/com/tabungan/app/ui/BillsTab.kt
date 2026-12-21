package com.tabungan.app.ui

import androidx.compose.ui.res.stringResource
import com.tabungan.app.R

import androidx.compose.foundation.clickable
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
import uniffi.tabungan_core.Bill
import uniffi.tabungan_core.Wallet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillsTab(
    pendingBills: List<Bill>,
    paidBills: List<Bill>,
    wallets: List<Wallet>,
    onPayClick: (Bill) -> Unit,
    onEditClick: (Bill) -> Unit,
    onDeleteClick: (Long) -> Unit,
    notificationAction: @Composable () -> Unit = {}
) {
    var selectedBill by remember { mutableStateOf<Bill?>(null) }
    var showAllPendingSheet by remember { mutableStateOf(false) }
    var showAllPaidSheet by remember { mutableStateOf(false) }

    val sortedPending = remember(pendingBills) {
        pendingBills.sortedBy { it.dueDate }
    }
    val topPending = remember(sortedPending) { sortedPending.take(3) }

    val sortedPaid = remember(paidBills) {
        paidBills.sortedByDescending { it.id }
    }
    val topPaid = remember(sortedPaid) { sortedPaid.take(5) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .padding(bottom = 84.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.label_upcoming_bill_count, sortedPending.size),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (sortedPending.size > 3) {
                    TextButton(
                        onClick = { showAllPendingSheet = true },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                    ) {
                        Text(stringResource(R.string.label_lihat_semua))
                    }
                }
                notificationAction()
            }
        }

        if (topPending.isEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.label_belum_ada_tagihan_yang_belum_dibayar_tekan_untuk_menambah),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp)
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                topPending.forEach { bill ->
                    PendingBillRow(
                        bill = bill,
                        onClick = { selectedBill = bill },
                        onPayClick = { onPayClick(bill) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.label_paid_history_count, sortedPaid.size),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            if (sortedPaid.size > 5) {
                TextButton(
                    onClick = { showAllPaidSheet = true },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                ) {
                    Text(stringResource(R.string.label_lihat_semua))
                }
            }
        }

        if (topPaid.isEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.label_belum_ada_riwayat_pembayaran),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp)
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                topPaid.forEach { bill ->
                    PaidBillRow(
                        bill = bill,
                        onClick = { selectedBill = bill }
                    )
                }
            }
        }
    }

    selectedBill?.let { bill ->
        BillDetailDialog(
            bill = bill,
            wallets = wallets,
            onDismiss = { selectedBill = null },
            onEdit = {
                selectedBill = null
                onEditClick(bill)
            },
            onDelete = {
                onDeleteClick(bill.id)
                selectedBill = null
            }
        )
    }

    if (showAllPendingSheet) {
        ModalBottomSheet(onDismissRequest = { showAllPendingSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text(
                    text = stringResource(R.string.label_semua_tagihan_belum_dibayar),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(sortedPending, key = { it.id }) { bill ->
                        PendingBillRow(
                            bill = bill,
                            onClick = {
                                showAllPendingSheet = false
                                selectedBill = bill
                            },
                            onPayClick = {
                                showAllPendingSheet = false
                                onPayClick(bill)
                            }
                        )
                    }
                }
            }
        }
    }

    if (showAllPaidSheet) {
        ModalBottomSheet(onDismissRequest = { showAllPaidSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text(
                    text = stringResource(R.string.label_semua_riwayat_lunas),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(sortedPaid, key = { "paid_${it.id}" }) { bill ->
                        PaidBillRow(
                            bill = bill,
                            onClick = {
                                showAllPaidSheet = false
                                selectedBill = bill
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PendingBillRow(
    bill: Bill,
    onClick: () -> Unit,
    onPayClick: () -> Unit
) {
    val isAuto = bill.note?.contains(AUTO_DEBIT_TAG) == true
    val isDue = bill.dueDate <= (System.currentTimeMillis() / 1000L)

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = bill.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                Text(
                    text = stringResource(R.string.label_bill_amount_and_due_date, formatRupiah(bill.amount), formatDate(bill.dueDate)),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isDue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (bill.isRecurring || isAuto) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (bill.isRecurring) {
                            Text(
                                stringResource(R.string.label_bulanan),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (isAuto) {
                            Text(
                                stringResource(R.string.label_autodebit),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF4CAF50)
                            )
                        }
                    }
                }
            }

            if (isAuto) {
                Text(
                    text = stringResource(R.string.label_otomatis),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF4CAF50),
                    fontWeight = FontWeight.SemiBold
                )
            } else {
                Button(
                    onClick = onPayClick,
                    enabled = isDue,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.label_bayar),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}

@Composable
private fun PaidBillRow(
    bill: Bill,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = bill.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
                Text(
                    text = formatRupiah(bill.amount),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF4CAF50)
                )
            }
            Text(
                text = stringResource(R.string.label_lunas),
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF4CAF50)
            )
        }
    }
}

@Composable
private fun BillDetailDialog(
    bill: Bill,
    wallets: List<Wallet>,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isAuto = bill.note?.contains(AUTO_DEBIT_TAG) == true
    val cleanNote = bill.note?.replace(AUTO_DEBIT_TAG, "")?.trim().orEmpty()
    val walletName = bill.defaultWalletId?.let { id -> wallets.find { it.id == id }?.name } ?: "-"
    val isPaid = bill.status == "paid"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.label_detail_tagihan)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = bill.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = formatRupiah(bill.amount),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (isPaid) Color(0xFF4CAF50) else MaterialTheme.colorScheme.primary
                )
                HorizontalDivider()
                BillDetailRow(
                    stringResource(R.string.label_status),
                    if (isPaid) stringResource(R.string.label_lunas) else stringResource(R.string.label_belum_dibayar)
                )
                BillDetailRow(stringResource(R.string.label_jatuh_tempo), formatDate(bill.dueDate))
                BillDetailRow(stringResource(R.string.label_dompet), walletName)
                BillDetailRow(stringResource(R.string.label_berulang), if (bill.isRecurring) stringResource(R.string.label_bulanan) else stringResource(R.string.label_sekali))
                BillDetailRow(stringResource(R.string.label_autodebit), if (isAuto) stringResource(R.string.label_ya) else stringResource(R.string.label_tidak))
                BillDetailRow(stringResource(R.string.label_catatan), cleanNote.ifEmpty { "-" })
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!isPaid) {
                    TextButton(onClick = onEdit) {
                        Text(stringResource(R.string.label_edit))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.label_tutup))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDelete) {
                Text(stringResource(R.string.label_hapus), color = MaterialTheme.colorScheme.error)
            }
        }
    )
}

@Composable
private fun BillDetailRow(label: String, value: String) {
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
