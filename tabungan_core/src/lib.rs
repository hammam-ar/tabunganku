pub mod bills;
pub mod categories;
pub mod db;
pub mod models;
pub mod transactions;
pub mod wallets;
pub mod api;
uniffi::setup_scaffolding!();

#[cfg(test)]
mod tests {
    use super::bills::*;
    use super::categories::*;
    use super::db::init_db;
    use super::transactions::*;
    use super::wallets::*;

    #[test]
    fn test_init_db_creates_tables() {
        let conn = init_db(":memory:").expect("Gagal menginisialisasi database");
        let table_count: i64 = conn
            .query_row(
                "SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%';",
                [],
                |row| row.get(0),
            )
            .expect("Gagal mengecek tabel");
        assert_eq!(table_count, 4, "Harusnya ada tepat 4 tabel utama");
    }

    #[test]
    fn test_wallets_crud() {
        let conn = init_db(":memory:").unwrap();

        let cash_id = add_wallet(&conn, "Cash", "Cash", 50_000).unwrap();
        let digital_id = add_wallet(&conn, "Digital", "E-Wallet", 200_000).unwrap();

        let active = get_wallets(&conn, false).unwrap();
        assert_eq!(active.len(), 2);

        update_wallet(&conn, cash_id, "Dompet Tunai", "Cash", 75_000).unwrap();
        archive_wallet(&conn, digital_id).unwrap();

        let active_after = get_wallets(&conn, false).unwrap();
        assert_eq!(active_after.len(), 1);
        assert_eq!(active_after[0].name, "Dompet Tunai");
        assert_eq!(active_after[0].initial_balance, 75_000);

        let all = get_wallets(&conn, true).unwrap();
        assert_eq!(all.len(), 2);
    }

    #[test]
    fn test_categories_crud() {
        let conn = init_db(":memory:").unwrap();

        let makan_id = add_category(&conn, "Makan", "expense").unwrap();
        let _gaji_id = add_category(&conn, "Gaji", "income").unwrap();

        let expenses = get_categories(&conn, "expense", false).unwrap();
        let incomes = get_categories(&conn, "income", false).unwrap();
        assert_eq!(expenses.len(), 1);
        assert_eq!(incomes.len(), 1);

        update_category_name(&conn, makan_id, "Makan & Minum").unwrap();
        archive_category(&conn, makan_id).unwrap();

        let active_expenses = get_categories(&conn, "expense", false).unwrap();
        assert_eq!(active_expenses.len(), 0);

        let all_expenses = get_categories(&conn, "expense", true).unwrap();
        assert_eq!(all_expenses[0].name, "Makan & Minum");
        assert!(all_expenses[0].is_archived);
    }

    #[test]
    fn test_transactions_and_balance() {
        let conn = init_db(":memory:").unwrap();

        let cash_id = add_wallet(&conn, "Cash", "Cash", 100_000).unwrap();
        let digital_id = add_wallet(&conn, "Digital", "E-Wallet", 500_000).unwrap();
        let gaji_id = add_category(&conn, "Gaji", "income").unwrap();
        let makan_id = add_category(&conn, "Makan", "expense").unwrap();

        add_transaction(&conn, "income", 1_000_000, 0, digital_id, None, Some(gaji_id), Some("Gaji"), 1700000100, 1700000100).unwrap();
        add_transaction(&conn, "expense", 25_000, 0, cash_id, None, Some(makan_id), Some("Nasi goreng"), 1700000200, 1700000200).unwrap();
        add_transaction(&conn, "transfer", 200_000, 0, digital_id, Some(cash_id), None, Some("Tarik tunai"), 1700000300, 1700000300).unwrap();

        assert_eq!(get_wallet_balance(&conn, cash_id).unwrap(), 275_000);
        assert_eq!(get_wallet_balance(&conn, digital_id).unwrap(), 1_300_000);

        let list = get_transactions(&conn, 10).unwrap();
        assert_eq!(list.len(), 3);
        assert_eq!(list[0].kind, "transfer");
    }


    #[test]
    fn test_bills_pay_recurring() {
        let mut conn = init_db(":memory:").unwrap();

        let digital_id = add_wallet(&conn, "Digital", "E-Wallet", 500_000).unwrap();
        let tagihan_cat = add_category(&conn, "Internet & Tagihan", "expense").unwrap();

        // Tambah tagihan berulang (WiFi 300.000)
        let bill_id = add_bill(
            &conn,
            "WiFi Bulanan",
            300_000,
            1700000000,
            true,
            Some(tagihan_cat),
            Some(digital_id),
            Some("No. Pelanggan 12345"),
        )
        .unwrap();

        // Bayar tagihan, sekaligus jadwalkan bulan berikutnya
        let (tx_id, next_bill_id) =
            pay_bill(&mut conn, bill_id, digital_id, 1700000500, Some(1702592000)).unwrap();

        assert!(next_bill_id.is_some());

        // Saldo Digital harus berkurang 300.000 -> tersisa 200.000
        assert_eq!(get_wallet_balance(&conn, digital_id).unwrap(), 200_000);

        // Tagihan lama jadi 'paid' dan terhubung ke transaction_id
        let paid_bills = get_bills(&conn, "paid").unwrap();
        assert_eq!(paid_bills.len(), 1);
        assert_eq!(paid_bills[0].transaction_id, Some(tx_id));

        // Jadwal bulan depan sudah otomatis masuk 'pending'
        let pending_bills = get_bills(&conn, "pending").unwrap();
        assert_eq!(pending_bills.len(), 1);
        assert_eq!(pending_bills[0].due_date, 1702592000);
    }
}
