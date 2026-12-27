# FINOVA — Wallets, Transactions and the Ledger (Phases 5 + 6)

## Endpoints (all need login; the user id always comes from the token)
| Method | Path | Purpose |
|---|---|---|
| GET | `/api/v1/wallets?includeArchived=` | My wallets |
| POST | `/api/v1/wallets` | Create a wallet (optionally with money already in it) |
| PATCH | `/api/v1/wallets/{id}` | Rename / change credit-card limit |
| POST | `/api/v1/wallets/{id}/archive` · `/unarchive` | Archive (only when empty) / restore |
| GET | `/api/v1/categories?kind=` | Default categories (custom ones come in Phase 7) |
| GET | `/api/v1/transactions` | Search, filter, sort, page |
| POST / PUT / DELETE | `/api/v1/transactions[/{id}]` | Add / edit / delete income, expense or transfer |

List filters: `type, walletId, categoryId, from, to` (dates in the user's timezone, `to` inclusive), `minAmount, maxAmount, q` (searches description, merchant, notes; `%` and `_` are searched literally), `page, size (max 100), sort` = `occurredAt|amount|createdAt` + `,asc|desc`.

## How money moves (the ledger)
`CREDIT` = money into a wallet, `DEBIT` = money out.
- **Income** = 1 credit · **Expense** = 1 debit
- **Transfer** = 1 debit on the source + 1 credit of the **same amount** on the target. It nets to exactly zero, so a transfer can never create or destroy money.
- **Opening balance**: a wallet created with money in it records an `OPENING` transaction (V8 migration). It is **not** income or expense, and cannot be edited or deleted.
- **Edit** = undo the old entries, apply the new ones. **Delete** = undo the entries and mark the row `deleted_at` (soft delete). Ledger lines are never changed or removed, only added.
- `wallets.balance` is a cached total changed **only** by `LedgerService`, always together with ledger lines.

## How double-spending and corruption are prevented
1. **Row locks**: before any balance change the wallets are locked with `SELECT … FOR UPDATE`, **ordered by id**. Two transfers between the same wallets lock them in the same order, so they wait instead of deadlocking.
2. **One database transaction** per request: lock → undo/apply ledger → check balances. Any failure rolls everything back.
3. **Balance rules** (`BalanceRules`): normal wallets can never go below zero; a credit card may go negative (= money owed) but not beyond its credit limit. The database also enforces "no negative balance" (`ck_wallet_balance`) as a last safety net.
4. **Optimistic locking** (`wallets.version`) as a second guard.
5. **Ownership**: every query is limited to the logged-in user. A wallet of someone else answers "not found", never "forbidden", so nothing leaks.
6. **Deleting/editing** is refused if it would leave a wallet with a not-allowed balance (for example deleting an income whose money was already spent).

## Other rules
Amount: > 0, at most 2 decimals, stored as `DECIMAL(19,4)` and handled as `BigDecimal` (never floating point). Date: not more than 1 day in the future, not before year 2000. Type cannot change after creating. Transfers need two different, non-archived wallets of the same currency; a transfer has no category. A category must match the type (income/expense). Wallet names are unique per user (case-insensitive). A wallet must be empty to be archived.

## What was verified, and how
| Check | Result |
|---|---|
| Ledger/balance/date/search rules (`MoneyRulesTest`, plain Java, `scripts/run-pure-tests.sh`) | 11/11 pass |
| Migration V8 + all constraints on MySQL 8.0 (`scripts/verify-migrations.sh`) | 29/29 pass |
| Concurrent transfers on real MySQL (`scripts/verify-concurrency.py`): 40 threads, 400 transfers in opposite directions | 0 deadlocks, total money unchanged, ledger = balances. A naive "lock source first" version had 609 deadlocks |
| Frontend (Vitest) | 61/61 pass |
| Java services/controllers with Spring + JPA, ~35 Mockito/MockMvc tests | Written, **not run** (no Maven here) |

## Known limitations
- Custom categories, budgets and category analytics: Phase 7. Receipts/attachments: Phase 13.
- One currency per account in practice (transfers between wallets of different currencies are refused).
- The concurrency proof covers the locking SQL pattern on MySQL, not the Java code path. A Testcontainers integration test for the real service is planned for Phase 16.
