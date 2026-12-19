use crate::bills;
use crate::categories;
use crate::db::init_db;
use crate::models::{Bill, Category, Transaction, Wallet};
use crate::transactions;
use crate::wallets;
use rusqlite::Connection;
use std::sync::Mutex;

#[derive(Debug, thiserror::Error, uniffi::Error)]
pub enum AppError {
    #[error("Database error: {msg}")]
    Database { msg: String },
}

impl From<rusqlite::Error> for AppError {
    fn from(err: rusqlite::Error) -> Self {
        AppError::Database {
            msg: err.to_string(),
        }
    }
}

#[derive(uniffi::Object)]
pub struct TabunganApp {
    conn: Mutex<Connection>,
}

#[uniffi::export]
impl TabunganApp {
    #[uniffi::constructor]
    pub fn new(db_path: String) -> Result<Self, AppError> {
        let conn = init_db(&db_path)?;
        Ok(Self {
            conn: Mutex::new(conn),
        })
    }

    // --- Wallets ---
    pub fn add_wallet(
        &self,
        name: String,
        wallet_type: String,
        initial_balance: i64,
    ) -> Result<i64, AppError> {
        let conn = self.conn.lock().unwrap();
        Ok(wallets::add_wallet(&conn, &name, &wallet_type, initial_balance)?)
    }

    pub fn update_wallet(
        &self,
        id: i64,
        name: String,
        wallet_type: String,
        initial_balance: i64,
    ) -> Result<(), AppError> {
        let conn = self.conn.lock().unwrap();
        wallets::update_wallet(&conn, id, &name, &wallet_type, initial_balance)?;
        Ok(())
    }

    pub fn get_wallets(&self, include_archived: bool) -> Result<Vec<Wallet>, AppError> {
        let conn = self.conn.lock().unwrap();
        Ok(wallets::get_wallets(&conn, include_archived)?)
    }

    pub fn archive_wallet(&self, id: i64) -> Result<(), AppError> {
        let conn = self.conn.lock().unwrap();
        wallets::archive_wallet(&conn, id)?;
        Ok(())
    }

    pub fn get_wallet_balance(&self, wallet_id: i64) -> Result<i64, AppError> {
        let conn = self.conn.lock().unwrap();
        Ok(transactions::get_wallet_balance(&conn, wallet_id)?)
    }

    // --- Categories ---
    pub fn add_category(&self, name: String, kind: String) -> Result<i64, AppError> {
        let conn = self.conn.lock().unwrap();
        Ok(categories::add_category(&conn, &name, &kind)?)
    }

    pub fn get_categories(&self, kind: String, include_archived: bool) -> Result<Vec<Category>, AppError> {
        let conn = self.conn.lock().unwrap();
        Ok(categories::get_categories(&conn, &kind, include_archived)?)
    }

    pub fn update_category_name(&self, id: i64, name: String) -> Result<(), AppError> {
        let conn = self.conn.lock().unwrap();
        categories::update_category_name(&conn, id, &name)?;
        Ok(())
    }

    pub fn archive_category(&self, id: i64) -> Result<(), AppError> {
        let conn = self.conn.lock().unwrap();
        categories::archive_category(&conn, id)?;
        Ok(())
    }

    // --- Transactions ---
    pub fn add_transaction(
        &self,
        kind: String,
        amount: i64,
        admin_fee: i64,
        wallet_id: i64,
        to_wallet_id: Option<i64>,
        category_id: Option<i64>,
        note: Option<String>,
        transaction_date: i64,
        created_at: i64,
    ) -> Result<i64, AppError> {
        let conn = self.conn.lock().unwrap();
        Ok(transactions::add_transaction(
            &conn,
            &kind,
            amount,
            admin_fee,
            wallet_id,
            to_wallet_id,
            category_id,
            note.as_deref(),
            transaction_date,
            created_at,
        )?)
    }

    pub fn get_transactions(&self, limit: i64) -> Result<Vec<Transaction>, AppError> {
        let conn = self.conn.lock().unwrap();
        Ok(transactions::get_transactions(&conn, limit)?)
    }

    pub fn delete_transaction(&self, id: i64) -> Result<(), AppError> {
        let conn = self.conn.lock().unwrap();
        transactions::delete_transaction(&conn, id)?;
        Ok(())
    }

    // --- Bills ---
    pub fn add_bill(
        &self,
        name: String,
        amount: i64,
        due_date: i64,
        is_recurring: bool,
        category_id: Option<i64>,
        default_wallet_id: Option<i64>,
        note: Option<String>,
    ) -> Result<i64, AppError> {
        let conn = self.conn.lock().unwrap();
        Ok(bills::add_bill(
            &conn,
            &name,
            amount,
            due_date,
            is_recurring,
            category_id,
            default_wallet_id,
            note.as_deref(),
        )?)
    }

    pub fn get_bills(&self, status: String) -> Result<Vec<Bill>, AppError> {
        let conn = self.conn.lock().unwrap();
        Ok(bills::get_bills(&conn, &status)?)
    }

    pub fn pay_bill(
        &self,
        bill_id: i64,
        wallet_id: i64,
        paid_at: i64,
        next_due_date: Option<i64>,
    ) -> Result<Option<i64>, AppError> {
        let mut conn = self.conn.lock().unwrap();
        let (_tx_id, next_bill_id) =
            bills::pay_bill(&mut conn, bill_id, wallet_id, paid_at, next_due_date)?;
        Ok(next_bill_id)
    }

    pub fn delete_bill(&self, id: i64) -> Result<(), AppError> {
        let conn = self.conn.lock().unwrap();
        bills::delete_bill(&conn, id)?;
        Ok(())
    }

    pub fn update_transaction(
        &self,
        id: i64,
        kind: String,
        amount: i64,
        admin_fee: i64,
        wallet_id: i64,
        to_wallet_id: Option<i64>,
        category_id: Option<i64>,
        note: Option<String>,
        transaction_date: i64,
    ) -> Result<(), AppError> {
        let conn = self.conn.lock().unwrap();
        transactions::update_transaction(
            &conn,
            id,
            &kind,
            amount,
            admin_fee,
            wallet_id,
            to_wallet_id,
            category_id,
            note.as_deref(),
            transaction_date,
        )?;
        Ok(())
    }

    pub fn update_bill(
        &self,
        id: i64,
        name: String,
        amount: i64,
        due_date: i64,
        is_recurring: bool,
        default_wallet_id: Option<i64>,
        note: Option<String>,
    ) -> Result<(), AppError> {
        let conn = self.conn.lock().unwrap();
        bills::update_bill(
            &conn,
            id,
            &name,
            amount,
            due_date,
            is_recurring,
            default_wallet_id,
            note.as_deref(),
        )?;
        Ok(())
    }

    pub fn unarchive_wallet(&self, id: i64) -> Result<(), AppError> {
        let conn = self.conn.lock().unwrap();
        wallets::unarchive_wallet(&conn, id)?;
        Ok(())
    }

    pub fn unarchive_category(&self, id: i64) -> Result<(), AppError> {
        let conn = self.conn.lock().unwrap();
        categories::unarchive_category(&conn, id)?;
        Ok(())
    }

    pub fn delete_wallet(&self, id: i64) -> Result<(), AppError> {
        let conn = self.conn.lock().unwrap();
        wallets::delete_wallet(&conn, id)?;
        Ok(())
    }

    pub fn delete_category(&self, id: i64) -> Result<(), AppError> {
        let conn = self.conn.lock().map_err(|_| AppError::Database {
            msg: "Lock failed".into(),
        })?;
        crate::categories::delete_category(&conn, id).map_err(|e| AppError::Database {
            msg: e.to_string(),
        })
    }
}
