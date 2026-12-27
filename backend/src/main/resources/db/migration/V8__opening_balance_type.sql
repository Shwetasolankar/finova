-- FINOVA V8: a wallet that is created with money already in it records that money as an OPENING transaction,
-- so the ledger is complete and wallet.balance always equals SUM(credits) - SUM(debits).
-- OPENING is created by the system only (never by the API caller) and is NOT counted as income or expense.
ALTER TABLE transactions DROP CHECK ck_tx_type;
ALTER TABLE transactions ADD CONSTRAINT ck_tx_type CHECK (type IN ('INCOME','EXPENSE','TRANSFER','OPENING'));
