use rusqlite::{Connection, Result};

/// Membuka koneksi SQLite, mengaktifkan foreign keys, dan membuat tabel jika belum ada.
pub fn init_db(db_path: &str) -> Result<Connection> {
    let conn = Connection::open(db_path)?;

    // Wajib diaktifkan di SQLite setiap kali membuka koneksi
    // agar relasi Foreign Key benar-benar dijaga.
    conn.execute_batch("PRAGMA foreign_keys = ON;")?;

    create_tables(&conn)?;
    migrate_tables(&conn)?;

    Ok(conn)
}

fn create_tables(conn: &Connection) -> Result<()> {
    conn.execute_batch(
        "
        -- 1. Tabel Wallets (Dompet)
        CREATE TABLE IF NOT EXISTS wallets (
            id              INTEGER PRIMARY KEY AUTOINCREMENT,
            name            TEXT NOT NULL,
            type            TEXT NOT NULL DEFAULT 'Bank',
            initial_balance INTEGER NOT NULL DEFAULT 0,
            is_archived     INTEGER NOT NULL DEFAULT 0 CHECK (is_archived IN (0, 1))
        );

        -- 2. Tabel Categories (Kategori Pemasukan & Pengeluaran)
        CREATE TABLE IF NOT EXISTS categories (
            id          INTEGER PRIMARY KEY AUTOINCREMENT,
            name        TEXT NOT NULL,
            type        TEXT NOT NULL CHECK (type IN ('income', 'expense')),
            is_archived INTEGER NOT NULL DEFAULT 0 CHECK (is_archived IN (0, 1))
        );

        -- 3. Tabel Transactions (Transaksi)
        CREATE TABLE IF NOT EXISTS transactions (
            id               INTEGER PRIMARY KEY AUTOINCREMENT,
            type             TEXT NOT NULL CHECK (type IN ('income', 'expense', 'transfer')),
            amount           INTEGER NOT NULL CHECK (amount > 0),
            admin_fee        INTEGER NOT NULL DEFAULT 0 CHECK (admin_fee >= 0),
            wallet_id        INTEGER NOT NULL,
            to_wallet_id     INTEGER,
            category_id      INTEGER,
            note             TEXT,
            transaction_date INTEGER NOT NULL,
            created_at       INTEGER NOT NULL,
            FOREIGN KEY (wallet_id) REFERENCES wallets(id),
            FOREIGN KEY (to_wallet_id) REFERENCES wallets(id),
            FOREIGN KEY (category_id) REFERENCES categories(id)
        );

        -- 4. Tabel Bills (Tagihan & Jadwal)
        CREATE TABLE IF NOT EXISTS bills (
            id                INTEGER PRIMARY KEY AUTOINCREMENT,
            name              TEXT NOT NULL,
            amount            INTEGER NOT NULL CHECK (amount > 0),
            due_date          INTEGER NOT NULL,
            is_recurring      INTEGER NOT NULL DEFAULT 0 CHECK (is_recurring IN (0, 1)),
            category_id       INTEGER,
            default_wallet_id INTEGER,
            status            TEXT NOT NULL CHECK (status IN ('pending', 'paid')),
            transaction_id    INTEGER,
            note              TEXT,
            FOREIGN KEY (category_id) REFERENCES categories(id),
            FOREIGN KEY (default_wallet_id) REFERENCES wallets(id),
            FOREIGN KEY (transaction_id) REFERENCES transactions(id)
        );

        -- Index untuk mempercepat filter berdasarkan tanggal & dompet
        CREATE INDEX IF NOT EXISTS idx_transactions_date ON transactions(transaction_date);
        CREATE INDEX IF NOT EXISTS idx_transactions_wallet ON transactions(wallet_id);
        CREATE INDEX IF NOT EXISTS idx_bills_due_date ON bills(due_date);
        ",
    )?;

    Ok(())
}

/// Migrasi aman untuk database lama agar tidak kehilangan data
fn migrate_tables(conn: &Connection) -> Result<()> {
    let has_wallet_type: bool = conn
        .prepare("PRAGMA table_info(wallets)")?
        .query_map([], |row| row.get::<_, String>(1))?
        .filter_map(Result::ok)
        .any(|col| col == "type");

    if !has_wallet_type {
        conn.execute(
            "ALTER TABLE wallets ADD COLUMN type TEXT NOT NULL DEFAULT 'Bank'",
            [],
        )?;
        conn.execute(
            "UPDATE wallets SET type = 'Investasi' WHERE lower(name) LIKE '%bibit%' OR lower(name) LIKE '%invest%'",
            [],
        )?;
    }

    let has_admin_fee: bool = conn
        .prepare("PRAGMA table_info(transactions)")?
        .query_map([], |row| row.get::<_, String>(1))?
        .filter_map(Result::ok)
        .any(|col| col == "admin_fee");

    if !has_admin_fee {
        conn.execute(
            "ALTER TABLE transactions ADD COLUMN admin_fee INTEGER NOT NULL DEFAULT 0",
            [],
        )?;
    }

    Ok(())
}
