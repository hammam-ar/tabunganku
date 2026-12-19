use crate::models::Category;
use rusqlite::{params, Connection, Result};

/// Menambah kategori baru ('income' atau 'expense') dan mengembalikan ID-nya
pub fn add_category(conn: &Connection, name: &str, kind: &str) -> Result<i64> {
    conn.execute(
        "INSERT INTO categories (name, type, is_archived) VALUES (?1, ?2, 0)",
        params![name, kind],
    )?;
    Ok(conn.last_insert_rowid())
}

/// Mengambil daftar kategori berdasarkan tipenya ('income' atau 'expense')
pub fn get_categories(
    conn: &Connection,
    kind: &str,
    include_archived: bool,
) -> Result<Vec<Category>> {
    let sql = if include_archived {
        "SELECT id, name, type, is_archived FROM categories WHERE type = ?1 ORDER BY id ASC"
    } else {
        "SELECT id, name, type, is_archived FROM categories WHERE type = ?1 AND is_archived = 0 ORDER BY id ASC"
    };

    let mut stmt = conn.prepare(sql)?;
    let rows = stmt.query_map(params![kind], |row| {
        Ok(Category {
            id: row.get(0)?,
            name: row.get(1)?,
            kind: row.get(2)?,
            is_archived: row.get::<_, i64>(3)? == 1,
        })
    })?;

    let mut categories = Vec::new();
    for category in rows {
        categories.push(category?);
    }
    Ok(categories)
}

/// Mengubah nama kategori
pub fn update_category_name(conn: &Connection, id: i64, name: &str) -> Result<usize> {
    conn.execute(
        "UPDATE categories SET name = ?1 WHERE id = ?2",
        params![name, id],
    )
}

/// Mengarsipkan kategori (soft delete)
pub fn archive_category(conn: &Connection, id: i64) -> Result<usize> {
    conn.execute(
        "UPDATE categories SET is_archived = 1 WHERE id = ?1",
        params![id],
    )
}

pub fn unarchive_category(conn: &Connection, id: i64) -> Result<()> {
    conn.execute(
        "UPDATE categories SET is_archived = 0 WHERE id = ?1",
        params![id],
    )?;
    Ok(())
}

pub fn delete_category(conn: &Connection, id: i64) -> Result<()> {
    conn.execute("DELETE FROM categories WHERE id = ?1", params![id])?;
    Ok(())
}
