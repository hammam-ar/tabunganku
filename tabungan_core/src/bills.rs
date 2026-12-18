use crate::models::Bill;
use rusqlite::{params, Connection, Result};

/// Menambah jadwal tagihan baru (status default 'pending')
pub fn add_bill(
    conn: &Connection,
    name: &str,
    amount: i64,
    due_date: i64,
    is_recurring: bool,
    category_id: Option<i64>,
    default_wallet_id: Option<i64>,
    note: Option<&str>,
) -> Result<i64> {
    conn.execute(
        "INSERT INTO bills (
            name, amount, due_date, is_recurring, category_id, default_wallet_id, status, transaction_id, note
        ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, 'pending', NULL, ?7)",
        params![
            name,
            amount,
            due_date,
            if is_recurring { 1 } else { 0 },
            category_id,
            default_wallet_id,
            note
        ],
    )?;
    Ok(conn.last_insert_rowid())
}

/// Mengambil daftar tagihan berdasarkan status ('pending' atau 'paid'), urut jatuh tempo terdekat
pub fn get_bills(conn: &Connection, status: &str) -> Result<Vec<Bill>> {
    let mut stmt = conn.prepare(
        "SELECT id, name, amount, due_date, is_recurring, category_id, default_wallet_id, status, transaction_id, note
         FROM bills
         WHERE status = ?1
         ORDER BY due_date ASC, id ASC",
    )?;

    let rows = stmt.query_map(params![status], |row| {
        Ok(Bill {
            id: row.get(0)?,
            name: row.get(1)?,
            amount: row.get(2)?,
            due_date: row.get(3)?,
            is_recurring: row.get::<_, i64>(4)? == 1,
            category_id: row.get(5)?,
            default_wallet_id: row.get(6)?,
            status: row.get(7)?,
            transaction_id: row.get(8)?,
            note: row.get(9)?,
        })
    })?;

    let mut items = Vec::new();
    for item in rows {
        items.push(item?);
    }
    Ok(items)
}

/// Membayar tagihan secara atomik:
/// 1. Catat sebagai pengeluaran di tabel `transactions`
/// 2. Ubah status tagihan menjadi 'paid' & simpan `transaction_id`
/// 3. Jika `is_recurring`, buat baris tagihan baru untuk bulan berikutnya (`next_due_date`)
/// Mengembalikan `(transaction_id, Option<next_bill_id>)`
pub fn pay_bill(
    conn: &mut Connection,
    bill_id: i64,
    wallet_id: i64,
    paid_at: i64,
    next_due_date: Option<i64>,
) -> Result<(i64, Option<i64>)> {
    let tx = conn.transaction()?;

    // Ambil data tagihan
    let (name, amount, is_recurring, category_id, default_wallet_id, note): (
        String,
        i64,
        i64,
        Option<i64>,
        Option<i64>,
        Option<String>,
    ) = tx.query_row(
        "SELECT name, amount, is_recurring, category_id, default_wallet_id, note
         FROM bills WHERE id = ?1 AND status = 'pending'",
        params![bill_id],
        |row| {
            Ok((
                row.get(0)?,
                row.get(1)?,
                row.get(2)?,
                row.get(3)?,
                row.get(4)?,
                row.get(5)?,
            ))
        },
    )?;

    // 1. Insert ke transactions sebagai pengeluaran
    let tx_note = format!("Bayar tagihan: {}", name);
    tx.execute(
        "INSERT INTO transactions (
            type, amount, wallet_id, to_wallet_id, category_id, note, transaction_date, created_at
        ) VALUES ('expense', ?1, ?2, NULL, ?3, ?4, ?5, ?6)",
        params![amount, wallet_id, category_id, tx_note, paid_at, paid_at],
    )?;
    let transaction_id = tx.last_insert_rowid();

    // 2. Tandai tagihan lama sebagai paid
    tx.execute(
        "UPDATE bills SET status = 'paid', transaction_id = ?1 WHERE id = ?2",
        params![transaction_id, bill_id],
    )?;

    // 3. Kalau berulang dan tanggal jatuh tempo berikutnya diberikan, buat jadwal baru
    let mut next_bill_id = None;
    if is_recurring == 1 {
        if let Some(next_due) = next_due_date {
            tx.execute(
                "INSERT INTO bills (
                    name, amount, due_date, is_recurring, category_id, default_wallet_id, status, transaction_id, note
                ) VALUES (?1, ?2, ?3, 1, ?4, ?5, 'pending', NULL, ?6)",
                params![name, amount, next_due, category_id, default_wallet_id, note],
            )?;
            next_bill_id = Some(tx.last_insert_rowid());
        }
    }

    tx.commit()?;
    Ok((transaction_id, next_bill_id))
}

pub fn update_bill(
    conn: &Connection,
    id: i64,
    name: &str,
    amount: i64,
    due_date: i64,
    is_recurring: bool,
    default_wallet_id: Option<i64>,
    note: Option<&str>,
) -> Result<()> {
    conn.execute(
        "UPDATE bills
         SET name = ?1,
             amount = ?2,
             due_date = ?3,
             is_recurring = ?4,
             default_wallet_id = ?5,
             note = ?6
         WHERE id = ?7",
        params![
            name,
            amount,
            due_date,
            if is_recurring { 1 } else { 0 },
            default_wallet_id,
            note,
            id
        ],
    )?;
    Ok(())
}

/// Menghapus jadwal tagihan berdasarkan ID
pub fn delete_bill(conn: &Connection, id: i64) -> Result<usize> {
    conn.execute("DELETE FROM bills WHERE id = ?1", params![id])
}
