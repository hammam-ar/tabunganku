#[derive(Debug, Clone, uniffi::Record)]
pub struct Wallet {
    pub id: i64,
    pub name: String,
    pub wallet_type: String,
    pub initial_balance: i64,
    pub is_archived: bool,
}

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct Category {
    pub id: i64,
    pub name: String,
    pub kind: String, // "income" atau "expense"
    pub is_archived: bool,
}

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct Transaction {
    pub id: i64,
    pub kind: String, // "income", "expense", atau "transfer"
    pub amount: i64,
    pub admin_fee: i64,
    pub wallet_id: i64,
    pub to_wallet_id: Option<i64>,
    pub category_id: Option<i64>,
    pub note: Option<String>,
    pub transaction_date: i64,
    pub created_at: i64,
}

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct Bill {
    pub id: i64,
    pub name: String,
    pub amount: i64,
    pub due_date: i64,
    pub is_recurring: bool,
    pub category_id: Option<i64>,
    pub default_wallet_id: Option<i64>,
    pub status: String, // "pending" atau "paid"
    pub transaction_id: Option<i64>,
    pub note: Option<String>,
}
