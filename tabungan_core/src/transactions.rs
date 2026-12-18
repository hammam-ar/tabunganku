use crate::models::Transaction;
use rusqlite::{params, Connection, Result};

/// Menambah transaksi baru ('income', 'expense', atau 'transfer') dan mengembalikan ID-nya
pub fn add_transaction(
    conn: &Connection,
    kind: &str,
    amount: i64,
    admin_fee: i64,
    wallet_id: i64,
    to_wallet_id: Option<i64>,
    category_id: Option<i64>,
    note: Option<&str>,
    transaction_date: i64,
    created_at: i64,
) -> Result<i64> {
    let fee = if kind == "transfer" { admin_fee.max(0) } else { 0 };
    conn.execute(
        "INSERT INTO transactions (
            type, amount, admin_fee, wallet_id, to_wallet_id, category_id, note, transaction_date, created_at
        ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9)",
        params![
            kind,
            amount,
            fee,
            wallet_id,
            to_wallet_id,
            category_id,
            note,
            transaction_date,
            created_at
        ],
    )?;
    Ok(conn.last_insert_rowid())
}

/// Mengambil daftar transaksi terbaru (bisa dibatasi jumlahnya dengan `limit`)
pub fn get_transactions(conn: &Connection, limit: i64) -> Result<Vec<Transaction>> {
    let mut stmt = conn.prepare(
        "SELECT id, type, amount, admin_fee, wallet_id, to_wallet_id, category_id, note, transaction_date, created_at
         FROM transactions
         ORDER BY transaction_date DESC, id DESC
         LIMIT ?1",
    )?;

    let rows = stmt.query_map(params![limit], |row| {
        Ok(Transaction {
            id: row.get(0)?,
            kind: row.get(1)?,
            amount: row.get(2)?,
            admin_fee: row.get(3)?,
            wallet_id: row.get(4)?,
            to_wallet_id: row.get(5)?,
            category_id: row.get(6)?,
            note: row.get(7)?,
            transaction_date: row.get(8)?,
            created_at: row.get(9)?,
        })
    })?;

    let mut items = Vec::new();
    for item in rows {
        items.push(item?);
    }
    Ok(items)
}

/// Menghitung saldo real-time satu dompet langsung dari SQLite
pub fn get_wallet_balance(conn: &Connection, wallet_id: i64) -> Result<i64> {
    let initial: i64 = conn.query_row(
        "SELECT initial_balance FROM wallets WHERE id = ?1",
        params![wallet_id],
        |row| row.get(0),
    )?;

    let net_change: i64 = conn.query_row(
        "SELECT COALESCE(SUM(
            CASE
                WHEN type = 'income' AND wallet_id = ?1 THEN amount
                WHEN type = 'expense' AND wallet_id = ?1 THEN -amount
                WHEN type = 'transfer' AND wallet_id = ?1 THEN -(amount + admin_fee)
                WHEN type = 'transfer' AND to_wallet_id = ?1 THEN amount
                ELSE 0
            END
        ), 0)
        FROM transactions
        WHERE wallet_id = ?1 OR to_wallet_id = ?1",
        params![wallet_id],
        |row| row.get(0),
    )?;

    Ok(initial + net_change)
}

pub fn update_transaction(
    conn: &Connection,
    id: i64,
    kind: &str,
    amount: i64,
    admin_fee: i64,
    wallet_id: i64,
    to_wallet_id: Option<i64>,
    category_id: Option<i64>,
    note: Option<&str>,
    transaction_date: i64,
) -> Result<()> {
    let fee = if kind == "transfer" { admin_fee.max(0) } else { 0 };
    conn.execute(
        "UPDATE transactions
         SET type = ?1,
             amount = ?2,
             admin_fee = ?3,
             wallet_id = ?4,
             to_wallet_id = ?5,
             category_id = ?6,
             note = ?7,
             transaction_date = ?8
         WHERE id = ?9",
        params![
            kind,
            amount,
            fee,
            wallet_id,
            to_wallet_id,
            category_id,
            note,
            transaction_date,
            id
        ],
    )?;
    Ok(())
}

/// Menghapus transaksi berdasarkan ID
pub fn delete_transaction(conn: &Connection, id: i64) -> Result<usize> {
    conn.execute("DELETE FROM transactions WHERE id = ?1", params![id])
}
