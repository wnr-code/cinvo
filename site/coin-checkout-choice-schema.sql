-- Additive draft. Does not modify payment state or revoke any provider QR.
CREATE TABLE IF NOT EXISTS cinvo_coin_checkout_choices (
  order_key TEXT PRIMARY KEY NOT NULL REFERENCES cinvo_coin_orders(order_key),
  account_key TEXT NOT NULL REFERENCES cinvo_accounts(account_key),
  left_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS cinvo_coin_checkout_choices_account ON cinvo_coin_checkout_choices(account_key,left_at);
