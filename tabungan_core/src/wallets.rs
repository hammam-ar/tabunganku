use crate::models::Wallet;
use rusqlite::{params, Connection, Result};

/// Menambah dompet baru dan mengembalikan ID-nya
pub fn add_wallet(conn: &Connection, name: &str, initial_balance: i64) -> Result<i64> {
    conn.execute(
        "INSERT INTO wallets (name, initial_balance, is_archived) VALUES (?1, ?2, 0)",
        params![name, initial_balance],
    )?;
    Ok(conn.last_insert_rowid())
}

/// Mengambil semua dompet (bisa pilih tampilkan yang sudah diarsipkan atau tidak)
pub fn get_wallets(conn: &Connection, include_archived: bool) -> Result<Vec<Wallet>> {
    let sql = if include_archived {
        "SELECT id, name, initial_balance, is_archived FROM wallets ORDER BY id ASC"
    } else {
        "SELECT id, name, initial_balance, is_archived FROM wallets WHERE is_archived = 0 ORDER BY id ASC"
    };

    let mut stmt = conn.prepare(sql)?;
    let rows = stmt.query_map([], |row| {
        Ok(Wallet {
            id: row.get(0)?,
            name: row.get(1)?,
            initial_balance: row.get(2)?,
            is_archived: row.get::<_, i64>(3)? == 1,
        })
    })?;

    let mut wallets = Vec::new();
    for wallet in rows {
        wallets.push(wallet?);
    }
    Ok(wallets)
}

/// Mengubah nama atau saldo awal dompet
pub fn update_wallet(
    conn: &Connection,
    id: i64,
    name: &str,
    initial_balance: i64,
) -> Result<usize> {
    conn.execute(
        "UPDATE wallets SET name = ?1, initial_balance = ?2 WHERE id = ?3",
        params![name, initial_balance, id],
    )
}

/// Mengarsipkan dompet (soft delete agar transaksi lama tetap aman)
pub fn archive_wallet(conn: &Connection, id: i64) -> Result<usize> {
    conn.execute("UPDATE wallets SET is_archived = 1 WHERE id = ?1", params![id])
}
