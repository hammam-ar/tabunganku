package com.tabungan.app.ui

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
        // Header: Tagihan Terdekat (maks 3)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Tenggat Terdekat (${sortedPending.size})".localized(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (sortedPending.size > 3) {
                    TextButton(
                        onClick = { showAllPendingSheet = true },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                    ) {
                        Text("Lihat semua".localized())
                    }
                }
                notificationAction()
            }
        }

        if (topPending.isEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Belum ada tagihan yang belum dibayar. Tekan + untuk menambah.".localized(),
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

        // Header: Riwayat Lunas (maks 5 terakhir)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Riwayat Lunas (${sortedPaid.size})".localized(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            if (sortedPaid.size > 5) {
                TextButton(
                    onClick = { showAllPaidSheet = true },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                ) {
                    Text("Lihat semua".localized())
                }
            }
        }

        if (topPaid.isEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Belum ada riwayat pembayaran.".localized(),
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

    // Pop-up Detail Tagihan (bisa Edit / Hapus)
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

    // Bottom Sheet: Semua Tagihan Pending
    if (showAllPendingSheet) {
        ModalBottomSheet(onDismissRequest = { showAllPendingSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text(
                    text = "Semua Tagihan Belum Dibayar".localized(),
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

    // Bottom Sheet: Semua Riwayat Lunas
    if (showAllPaidSheet) {
        ModalBottomSheet(onDismissRequest = { showAllPaidSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text(
                    text = "Semua Riwayat Lunas".localized(),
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
                    text = "${formatRupiah(bill.amount)} • ${formatDate(bill.dueDate)}".localized(),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isDue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (bill.isRecurring || isAuto) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (bill.isRecurring) {
                            Text(
                                "Bulanan".localized(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (isAuto) {
                            Text(
                                "Autodebit".localized(),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF4CAF50)
                            )
                        }
                    }
                }
            }

            if (isAuto) {
                Text(
                    text = "Otomatis".localized(),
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
                        text = "Bayar".localized(),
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
                text = "Lunas".localized(),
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
        title = { Text("Detail Tagihan".localized()) },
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
                BillDetailRow("Status", if (isPaid) "Lunas".localized() else "Belum Dibayar".localized())
                BillDetailRow("Jatuh Tempo".localized(), formatDate(bill.dueDate))
                BillDetailRow("Dompet".localized(), walletName)
                BillDetailRow("Berulang".localized(), if (bill.isRecurring) "Bulanan".localized() else "Sekali".localized())
                BillDetailRow("Autodebit".localized(), if (isAuto) "Ya".localized() else "Tidak".localized())
                BillDetailRow("Catatan".localized(), cleanNote.ifEmpty { "-" })
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!isPaid) {
                    TextButton(onClick = onEdit) {
                        Text("Edit".localized())
                    }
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
private fun BillDetailRow(label: String, value: String) {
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
