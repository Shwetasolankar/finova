# FINOVA — Database Design (Phase 2)

MySQL 8, schema owned by Flyway (`backend/src/main/resources/db/migration`). Hibernate only *validates*.
Conventions: `BIGINT` ids · `DATETIME(6)` in **UTC** (users have an IANA `timezone` for display) · money is `DECIMAL(19,4)` (never float).

## Migrations
| File | Tables |
|---|---|
| V1 | users, roles, user_roles, refresh_tokens, password_reset_tokens, email_verification_tokens, login_activity |
| V2 | wallets, categories, transactions, ledger_entries |
| V3 | budgets, budget_thresholds, budget_alert_log, savings_goals, savings_contributions |
| V4 | finance_groups, group_members, group_invitations, shared_expenses, expense_splits, settlements |
| V5 | debts, debt_installments, debt_payments, subscriptions, subscription_history |
| V6 | notifications, notification_preferences, receipts, audit_logs |
| V7 | seed: 24 default categories |

All 22 tables from the specification exist; 9 extra tables are justified: token tables (hashed single-use tokens), `login_activity` (login history), `budget_thresholds` + `budget_alert_log` (configurable 50/75/90/100% alerts without repeats), `group_invitations`, `debt_installments` (EMI schedule), `subscription_history`, `notification_preferences`.

## Ledger (how money moves)
`CREDIT` = money into a wallet, `DEBIT` = money out.
- INCOME → 1 CREDIT · EXPENSE → 1 DEBIT
- TRANSFER → 1 DEBIT (source) + 1 CREDIT (target) of the **same amount**, written in one DB transaction.

`wallets.balance` is a cached total and must equal `SUM(credits) − SUM(debits)`. `ledger_entries.balance_after` records the wallet balance after each entry for auditing. Transfers lock both wallet rows (`PESSIMISTIC_WRITE`, lowest id first) and `wallets.version` gives optimistic locking as a second guard (Phase 6).

## Rules enforced by the database (verified on MySQL 8.0)
Amounts > 0 · non-credit-card wallets can never go negative · TRANSFER needs a different target wallet, other types must not have one · unique email, wallet name per user, category name per user, default category names · valid enums · settlement cannot pay yourself · CUSTOM subscriptions need an interval, others must not have one · split percentage 0–100 · debt balance ≥ 0.

## Rules enforced by the service layer (tested in later phases)
- Sum of `expense_splits.amount` equals `shared_expenses.amount`.
- `categories.user_id IS NULL` ⇔ `is_default` (MySQL cannot CHECK columns with cascading FKs).
- Wallet balance changes only through the ledger service.
- Users only read rows where `user_id` is theirs (or groups they belong to).

## Deleting data
- Deleting a **user** cascades to their own data (wallets, transactions, ledger, budgets, goals…).
- Wallets are **archived, never deleted** (their FKs do not cascade).
- A user who owns a group or appears in shared expenses/settlements **cannot be hard-deleted** (FKs restrict): other members' records must not vanish. They can deactivate instead, or the service removes/transfers group data first.

## Interest calculation (implemented in Phase 10)
- `REDUCING_BALANCE`: EMI = P·r·(1+r)ⁿ / ((1+r)ⁿ − 1), r = annual rate / 12 / 100; each month interest = outstanding × r, principal part = EMI − interest. Last installment absorbs rounding.
- `SIMPLE`: interest = P × annual rate × years / 100.
All with `BigDecimal`, scale 4 internally, rounded `HALF_EVEN` to 2 dp for display.
