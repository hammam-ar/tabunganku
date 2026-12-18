use crate::models::Wallet;
use rusqlite::{params, Connection, Result};

pub fn add_wallet(
    conn: &Connection,
    name: &str,
    wallet_type: &str,
    initial_balance: i64,
) -> Result<i64> {
    conn.execute(
        "INSERT INTO wallets (name, type, initial_balance, is_archived) VALUES (?1, ?2, ?3, 0)",
        params![name, wallet_type, initial_balance],
    )?;
    Ok(conn.last_insert_rowid())
}

pub fn get_wallets(conn: &Connection, include_archived: bool) -> Result<Vec<Wallet>> {
    let sql = if include_archived {
        "SELECT id, name, type, initial_balance, is_archived FROM wallets ORDER BY id ASC"
    } else {
        "SELECT id, name, type, initial_balance, is_archived FROM wallets WHERE is_archived = 0 ORDER BY id ASC"
    };

    let mut stmt = conn.prepare(sql)?;
    let rows = stmt.query_map([], |row| {
        Ok(Wallet {
            id: row.get(0)?,
            name: row.get(1)?,
            wallet_type: row.get(2)?,
            initial_balance: row.get(3)?,
            is_archived: row.get::<_, i64>(4)? != 0,
        })
    })?;

    rows.collect()
}

pub fn update_wallet(
    conn: &Connection,
    id: i64,
    name: &str,
    wallet_type: &str,
    initial_balance: i64,
) -> Result<()> {
    conn.execute(
        "UPDATE wallets SET name = ?1, type = ?2, initial_balance = ?3 WHERE id = ?4",
        params![name, wallet_type, initial_balance, id],
    )?;
    Ok(())
}

pub fn archive_wallet(conn: &Connection, id: i64) -> Result<()> {
    conn.execute("UPDATE wallets SET is_archived = 1 WHERE id = ?1", params![id])?;
    Ok(())
}

pub fn unarchive_wallet(conn: &Connection, id: i64) -> Result<()> {
    conn.execute("UPDATE wallets SET is_archived = 0 WHERE id = ?1", params![id])?;
    Ok(())
}

pub fn delete_wallet(conn: &Connection, id: i64) -> Result<()> {
    conn.execute("DELETE FROM wallets WHERE id = ?1", params![id])?;
    Ok(())
}
