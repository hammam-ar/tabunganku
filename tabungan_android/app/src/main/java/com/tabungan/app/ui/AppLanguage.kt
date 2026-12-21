package com.tabungan.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

enum class AppLanguage(val label: String) {
    INDONESIAN("Bahasa Indonesia"),
    ENGLISH("English")
}

object AppLanguageState {
    var current by mutableStateOf(AppLanguage.INDONESIAN)
}

private val englishTranslations = mapOf(
    "Sistem" to "System",
    "Gelap" to "Dark",
    "Terang" to "Light",
    "Mode Tampilan" to "Appearance",
    "Tipe Penyimpanan" to "Account types",
    "Kategori" to "Categories",
    "Arsip" to "Archive",
    "Keamanan" to "Security",
    "Kunci Aplikasi (PIN)" to "App lock (PIN)",
    "Aktif" to "On",
    "Nonaktif" to "Off",
    "Ubah PIN" to "Change PIN",
    "Gunakan Biometrik" to "Use biometrics",
    "Sidik jari untuk membuka" to "Use your fingerprint to unlock",
    "Cadangkan & Pulihkan Data" to "Back up and restore data",
    "Simpan berkas basis data tabungan.db ke penyimpanan lokal atau Google Drive, atau ekspor transaksi ke Excel (.xlsx)." to
        "Save the tabungan.db file to local storage or Google Drive, or export transactions to Excel (.xlsx).",
    "Cadangkan" to "Back up",
    "Pulihkan Data" to "Restore",
    "Ekspor transaksi ke Excel (.xlsx)" to "Export transactions to Excel (.xlsx)",
    "Bahasa" to "Language",
    "Pilih bahasa aplikasi" to "Choose the app language",
    "Pengingat Tagihan" to "Bill reminders",
    "Notifikasi jatuh tempo tagihan dan status autodebit" to "Bill due date and auto debit status notifications",
    "Tambah" to "Add",
    "Belum ada akun penyimpanan." to "No accounts yet.",
    "Edit" to "Edit",
    "Pengeluaran" to "Expenses",
    "Pemasukan" to "Income",
    "Belum ada kategori." to "No categories yet.",
    "Data Diarsipkan" to "Archived data",
    "Penyimpanan" to "Accounts",
    "Pulihkan" to "Restore",
    "Hapus" to "Delete",
    "Tidak ada penyimpanan yang diarsipkan." to "No archived accounts.",
    "Tidak ada kategori yang diarsipkan." to "No archived categories.",
    "Tambah Tipe Penyimpanan" to "Add account",
    "Nama Akun" to "Account name",
    "Misal: BRI, Jago, GoPay, Bibit, Cash" to "For example: BRI, Jago, GoPay, Bibit, Cash",
    "Simpan" to "Save",
    "Batal" to "Cancel",
    "Edit Penyimpanan" to "Edit account",
    "Saldo Awal (Rp)" to "Opening balance (Rp)",
    "Perbarui" to "Update",
    "Tambah Dompet" to "Add account",
    "Nama Dompet" to "Account name",
    "Misal: BCA, Jago, GoPay, Cash" to "For example: BCA, Jago, GoPay, Cash",
    "Keluar" to "Expense",
    "Masuk" to "Income",
    "Transfer" to "Transfer",
    "Biaya Admin (opsional, Rp)" to "Admin fee (optional, Rp)",
    "Nominal (Rp)" to "Amount (Rp)",
    "Ke Dompet" to "To account",
    "Tanpa Kategori" to "Uncategorized",
    "Catatan (opsional)" to "Note (optional)",
    "Nama Tagihan" to "Bill name",
    "Misal: Biaya Admin BRI, Listrik" to "For example: Bank fee, Electricity",
    "Dompet Pembayaran" to "Payment account",
    "Berulang bulanan" to "Repeat monthly",
    "Otomatis potong saldo" to "Automatically deduct balance",
    "Pilih dompet pembayaran:" to "Choose a payment account:",
    "Bayar Sekarang" to "Pay now",
    "Tambah Kategori" to "Add category",
    "Tambah Tagihan" to "Add bill",
    "Nama Kategori" to "Category name",
    "Catat Transaksi" to "Add transaction",
    "Edit Transaksi" to "Edit transaction",
    "Pilih Dompet" to "Choose an account",
    "Dari Dompet" to "From account",
    "Jatuh Tempo" to "Due date",
    "Tenggat Terdekat" to "Upcoming bills",
    "Lihat semua" to "See all",
    "Riwayat Lunas" to "Payment history",
    "Belum ada riwayat pembayaran." to "No payment history yet.",
    "Semua Tagihan Belum Dibayar" to "All unpaid bills",
    "Semua Riwayat Lunas" to "All paid bills",
    "Bulanan" to "Monthly",
    "Autodebit" to "Auto debit",
    "Otomatis" to "Automatic",
    "Bayar" to "Pay",
    "Lunas" to "Paid",
    "Detail Tagihan" to "Bill details",
    "Tutup" to "Close",
    "Status" to "Status",
    "Jenis" to "Type",
    "Tanggal" to "Date",
    "Semua" to "All",
    "Sekali" to "Once",
    "Ya" to "Yes",
    "Tidak" to "No",
    "Catatan" to "Note",
    "Total Saldo (Kas & Bank)" to "Total balance (cash & bank)",
    "Saldo Investasi" to "Investment balance",
    "Total Keseluruhan" to "Grand total",
    "Kas, Bank & E-Wallet" to "Cash, bank & e-wallet",
    "Investasi" to "Investments",
    "Harian" to "Daily",
    "Belum ada transaksi di periode ini." to "No transactions in this period.",
    "Mingguan" to "Weekly",
    "Tahunan" to "Yearly",
    "Belum ada pengeluaran di periode ini." to "No expenses in this period.",
    "Belum ada pemasukan di periode ini." to "No income in this period.",
    "Aplikasi Terkunci" to "App locked",
    "Masukkan PIN 6 digit untuk melanjutkan" to "Enter your 6-digit PIN to continue",
    "PIN (6 digit)" to "PIN (6 digits)",
    "Gunakan PIN" to "Use PIN",
    "Atur PIN (6 Digit)" to "Set PIN (6 digits)",
    "PIN Baru" to "New PIN",
    "Ulangi PIN" to "Confirm PIN",
    "Simpan PIN" to "Save PIN",
    "Detail Transaksi" to "Transaction details",
    "Filter transaksi" to "Filter transactions",
    "Hapus teks pencarian" to "Clear search",
    "Cari catatan, dompet, kategori..." to "Search notes, accounts, categories...",
    "Notifikasi" to "Notifications",
    "Hapus semua" to "Clear all",
    "Hapus notifikasi" to "Dismiss notification",
    "Belum ada notifikasi tagihan saat ini." to "No bill notifications right now.",
    "Akun aktif" to "active accounts",
    "Arsipkan Akun?" to "Archive account?",
    "Arsipkan Penyimpanan?" to "Archive account?",
    "Pulihkan Penyimpanan?" to "Restore account?",
    "Hapus Permanen?" to "Delete permanently?",
    "Arsipkan Kategori?" to "Archive category?",
    "Pulihkan Kategori?" to "Restore category?",
    "Hapus Transaksi?" to "Delete transaction?",
    "Hapus Tagihan?" to "Delete bill?",
    "Transaksi yang dihapus tidak dapat dikembalikan." to "Deleted transactions cannot be recovered.",
    "Tagihan ini akan dihapus permanen." to "This bill will be permanently deleted.",
    "Masukkan PIN Baru" to "Enter a new PIN",
    "Konfirmasi PIN tidak cocok" to "PIN confirmation does not match",
    "PIN harus 6 digit" to "PIN must be 6 digits",
    "PIN salah, coba lagi" to "Incorrect PIN. Try again.",
    "Buka Kunci Tabungan" to "Unlock Tabungan",
    "Gunakan sidik jari untuk masuk" to "Use your fingerprint to sign in",
    "Belum ada tagihan yang belum dibayar. Tekan + untuk menambah." to "No unpaid bills. Tap + to add one.",
    "Periode" to "Period",
    "OK" to "OK",
    "Kembali" to "Back",
    "Statistik" to "Statistics",
    "Transaksi" to "Transactions",
    "Tagihan" to "Bills",
    "Aset" to "Assets",
    "Lainnya" to "Others",
    "Cash" to "Cash",
    "Bank" to "Bank",
    "E-Wallet" to "E-wallet",
    "Digital Bank" to "Digital bank",
    "Total" to "Total",
    "Akumulasi" to "Cumulative",
    "Dompet" to "Account",
    "Belum Dibayar" to "Unpaid",
    "Berulang" to "Recurring"
)

fun String.localized(): String = localized(this, AppLanguageState.current)

fun localized(text: String, language: AppLanguage): String {
    if (language != AppLanguage.ENGLISH) {
        return when (text) {
            "Transaction" -> "Transaksi"
            "Statistic" -> "Statistik"
            "Bills" -> "Tagihan"
            "Asset" -> "Aset"
            "Other" -> "Lainnya"
            "Monthly" -> "Bulanan"
            "Weekly" -> "Mingguan"
            "Yearly" -> "Tahunan"
            "Cash" -> "Tunai"
            "E-Wallet" -> "Dompet Digital"
            "Digital Bank" -> "Bank Digital"
            else -> text
        }
    }

    englishTranslations[text]?.let { return it }

    Regex("""(\d+) akun aktif""").matchEntire(text)?.let {
        return "${it.groupValues[1]} active accounts"
    }
    Regex("""(\d+) pengeluaran • (\d+) pemasukan""").matchEntire(text)?.let {
        return "${it.groupValues[1]} expenses • ${it.groupValues[2]} income"
    }
    Regex("""(\d+) penyimpanan • (\d+) kategori""").matchEntire(text)?.let {
        return "${it.groupValues[1]} accounts • ${it.groupValues[2]} categories"
    }

    return with(text) { when {
        this == "Tekan atau swipe kembali lagi untuk keluar" -> "Press back again to exit"
        this == "Transaksi berhasil dihapus" -> "Transaction deleted successfully"
        this == "Tagihan berhasil dihapus" -> "Bill deleted successfully"
        this == "Transaksi yang dihapus tidak dapat dikembalikan." -> "Deleted transactions cannot be recovered."
        this == "Tagihan ini akan dihapus permanen." -> "This bill will be permanently deleted."
        this == "Belum ada notifikasi tagihan saat ini." -> "No bill notifications right now."
        this == "Kunci aplikasi dinonaktifkan" -> "App lock disabled"
        this == "Biometrik tidak tersedia di perangkat ini" -> "Biometrics are unavailable on this device"
        this == "Biometrik diaktifkan" -> "Biometrics enabled"
        this == "Biometrik dinonaktifkan" -> "Biometrics disabled"
        this == "PIN kunci aplikasi berhasil disimpan" -> "App lock PIN saved successfully"
        this == "Cadangan berhasil disimpan" -> "Backup saved successfully"
        this == "Ekspor Excel berhasil disimpan" -> "Excel export saved successfully"
        this == "Pemulihan berhasil, memuat ulang data..." -> "Restore successful. Reloading data..."
        this == "Tidak dapat membuka file tujuan" -> "Could not open destination file"
        this == "Tidak dapat membaca file backup" -> "Could not read the backup file"
        this == "Autodebit Berhasil" -> "Auto debit successful"
        this == "Saldo Tidak Cukup" -> "Insufficient balance"
        this == "Tagihan Jatuh Tempo" -> "Bill due"
        this == "Belum ada tagihan yang belum dibayar. Tekan + untuk menambah." ->
            "No unpaid bills. Tap + to add one."
        this == "Belum ada transaksi di tahun ini." -> "No transactions this year."
        startsWith("Tenggat Terdekat (") ->
            replace("Tenggat Terdekat", "Upcoming bills")
        startsWith("Riwayat Lunas (") ->
            replace("Riwayat Lunas", "Payment history")
        startsWith("Menampilkan 5 dari ") ->
            replace("Menampilkan 5 dari", "Showing 5 of").replace(" notifikasi terbaru", " latest notifications")
        startsWith("Notifikasi (") -> replace("Notifikasi", "Notifications")
        startsWith("Tema diubah ke ") ->
            replace("Tema diubah ke ", "Theme changed to ")
                .replace("Sistem", "System")
                .replace("Gelap", "Dark")
                .replace("Terang", "Light")
        startsWith("Akun ") && contains(" akan dipindahkan ke Arsip di tab Other.") ->
            replace("Akun ", "Account ").replace(" akan dipindahkan ke Arsip di tab Other.", " will be moved to the Archive tab.")
        startsWith("Akun ") && contains(" akan dipindahkan ke Arsip.") ->
            replace("Akun ", "Account ").replace(" akan dipindahkan ke Arsip.", " will be moved to the Archive.")
        startsWith("Akun ") && contains(" akan ditampilkan kembali di Asset.") ->
            replace("Akun ", "Account ").replace(" akan ditampilkan kembali di Asset.", " will be shown again in Assets.")
        startsWith("Akun ") && contains(" akan dihapus permanen. Pastikan tidak ada transaksi atau tagihan yang masih terhubung.") ->
            replace("Akun ", "Account ").replace(" akan dihapus permanen. Pastikan tidak ada transaksi atau tagihan yang masih terhubung.", " will be permanently deleted. Make sure no transactions or bills are linked to it.")
        startsWith("Akun ") && contains(" akan dihapus permanen.") ->
            replace("Akun ", "Account ").replace(" akan dihapus permanen.", " will be permanently deleted.")
        startsWith("Kategori ") && contains(" akan dipindahkan ke Arsip.") ->
            replace("Kategori ", "Category ").replace(" akan dipindahkan ke Arsip.", " will be moved to the Archive.")
        startsWith("Kategori ") && contains(" akan aktif kembali.") ->
            replace("Kategori ", "Category ").replace(" akan aktif kembali.", " will be active again.")
        startsWith("Kategori ") && contains(" akan dihapus permanen. Pastikan tidak ada transaksi yang masih menggunakannya.") ->
            replace("Kategori ", "Category ").replace(" akan dihapus permanen. Pastikan tidak ada transaksi yang masih menggunakannya.", " will be permanently deleted. Make sure no transactions still use it.")
        startsWith("Kategori ") && contains(" akan dihapus permanen.") ->
            replace("Kategori ", "Category ").replace(" akan dihapus permanen.", " will be permanently deleted.")
        startsWith("Penyimpanan ") && endsWith(" berhasil ditambahkan") ->
            replace("Penyimpanan ", "Account ").replace(" berhasil ditambahkan", " added successfully")
        startsWith("Transaksi berhasil") ->
            replace("Transaksi", "Transaction").replace("ditambahkan", "added").replace("diperbarui", "updated").replace("dihapus", "deleted")
        startsWith("Tagihan berhasil") ->
            replace("Tagihan", "Bill").replace("ditambahkan", "added").replace("diperbarui", "updated").replace("dihapus", "deleted")
        startsWith("Akun ") && endsWith(" berhasil diarsipkan") ->
            replace("Akun ", "Account ").replace(" berhasil diarsipkan", " archived successfully")
        startsWith("Akun ") && endsWith(" berhasil dipulihkan") ->
            replace("Akun ", "Account ").replace(" berhasil dipulihkan", " restored successfully")
        startsWith("Akun ") && endsWith(" berhasil dihapus") ->
            replace("Akun ", "Account ").replace(" berhasil dihapus", " deleted successfully")
        startsWith("Akun ") && endsWith(" berhasil ditambahkan") ->
            replace("Akun ", "Account ").replace(" berhasil ditambahkan", " added successfully")
        startsWith("Akun ") && endsWith(" sudah ada") ->
            replace("Akun ", "Account ").replace(" sudah ada", " already exists")
        contains(" (") && endsWith(") berhasil ditambahkan") ->
            replace(") berhasil ditambahkan", ") added successfully")
        startsWith("Penyimpanan ") && endsWith(" berhasil diperbarui") ->
            replace("Penyimpanan ", "Account ").replace(" berhasil diperbarui", " updated successfully")
        startsWith("Penyimpanan ") && endsWith(" berhasil diarsipkan") ->
            replace("Penyimpanan ", "Account ").replace(" berhasil diarsipkan", " archived successfully")
        startsWith("Penyimpanan ") && endsWith(" berhasil dipulihkan") ->
            replace("Penyimpanan ", "Account ").replace(" berhasil dipulihkan", " restored successfully")
        startsWith("Penyimpanan ") && endsWith(" berhasil dihapus") ->
            replace("Penyimpanan ", "Account ").replace(" berhasil dihapus", " deleted successfully")
        startsWith("Kategori ") && endsWith(" berhasil ditambahkan") ->
            replace("Kategori ", "Category ").replace(" berhasil ditambahkan", " added successfully")
        startsWith("Kategori ") && endsWith(" berhasil diarsipkan") ->
            replace("Kategori ", "Category ").replace(" berhasil diarsipkan", " archived successfully")
        startsWith("Kategori ") && endsWith(" berhasil dipulihkan") ->
            replace("Kategori ", "Category ").replace(" berhasil dipulihkan", " restored successfully")
        startsWith("Kategori ") && endsWith(" berhasil dihapus") ->
            replace("Kategori ", "Category ").replace(" berhasil dihapus", " deleted successfully")
        startsWith("Tagihan ") && endsWith(" berhasil dibayar") ->
            replace("Tagihan ", "Bill ").replace(" berhasil dibayar", " paid successfully")
        startsWith("Tagihan ") && endsWith(" berhasil ditambahkan") ->
            replace("Tagihan ", "Bill ").replace(" berhasil ditambahkan", " added successfully")
        startsWith("Tagihan ") && endsWith(" berhasil diperbarui") ->
            replace("Tagihan ", "Bill ").replace(" berhasil diperbarui", " updated successfully")
        startsWith("Tagihan ") && endsWith(" berhasil dihapus") ->
            replace("Tagihan ", "Bill ").replace(" berhasil dihapus", " deleted successfully")
        endsWith(" sudah otomatis dibayar.") ->
            replace(" sudah otomatis dibayar.", " was paid automatically.")
        startsWith("Saatnya bayar ") ->
            replace("Saatnya bayar ", "Time to pay ").replace(" sebesar ", " for ")
        startsWith("Saldo ") && contains(" kurang untuk autodebit ") ->
            replace("Saldo ", "The balance of ").replace(" kurang untuk autodebit ", " is too low for auto debit ")
        startsWith("Saldo ") && contains(" tidak cukup untuk bayar ") ->
            replace("Saldo ", "The balance of ").replace(" tidak cukup untuk bayar ", " is insufficient to pay ")
        startsWith("Gagal menghapus ") ->
            replace("Gagal menghapus ", "Could not delete ").replace(" (masih terhubung ke transaksi/tagihan)", " (still linked to transactions or bills)").replace(" (masih terhubung ke transaksi)", " (still linked to transactions)")
        startsWith("Gagal membuka pemilih file: ") -> replace("Gagal membuka pemilih file:", "Could not open file picker:")
        startsWith("Gagal membuka file picker: ") -> replace("Gagal membuka file picker:", "Could not open file picker:")
        startsWith("Gagal mengekspor Excel: ") -> replace("Gagal mengekspor Excel:", "Excel export failed:")
        startsWith("Gagal mencadangkan: ") -> replace("Gagal mencadangkan:", "Backup failed:")
        startsWith("Pemulihan gagal: ") -> replace("Pemulihan gagal:", "Restore failed:")
        this == "Tidak dapat membuka file tujuan" -> "Could not open destination file"
        this == "Tidak dapat membaca file backup" -> "Could not read the backup file"
        startsWith("Semua tagihan") ->
            replace("Semua tagihan", "All bills")
        startsWith("Penyimpanan (") ->
            replace("Penyimpanan", "Accounts")
        startsWith("Kategori (") ->
            replace("Kategori", "Categories")
        startsWith("Tanggal: ") -> replace("Tanggal:", "Date:")
        startsWith("Jatuh Tempo: ") -> replace("Jatuh Tempo:", "Due date:")
        startsWith("Jatuh Tempo ") -> replace("Jatuh Tempo ", "Due date ")
        this == "Jatuh Tempo" -> "Due date"
        this == "Biaya Admin" -> "Admin fee"
        startsWith("Nominal: ") -> replace("Nominal:", "Amount:")
        startsWith("Transfer dari ") -> replace("Transfer dari ", "Transfer from ")
        startsWith("Transfer ke ") -> replace("Transfer ke ", "Transfer to ")
        startsWith("Tagihan ") && contains(" sebesar ") ->
            replace("Tagihan ", "Bill ").replace(" sebesar ", " for ")
        startsWith("Bayar ") -> replaceFirst("Bayar ", "Pay ")
        else -> this
    } }
}

fun currentAppLocale(): Locale = appLocale(AppLanguageState.current)

fun appLocale(language: AppLanguage): Locale = when (language) {
    AppLanguage.INDONESIAN -> Locale("id", "ID")
    AppLanguage.ENGLISH -> Locale("en", "ID")
}
