# FINOVA — Feature Status

Legend: ⬜ Not started · 🟩 Implemented, not yet verified · ✅ Implemented & verified

| # | Feature | Status | Verified by |
|---|---|---|---|
| 0 | Workspace inspection & plan | ✅ | PROJECT_PLAN.md |
| 1a | Frontend skeleton (Vite, TS, Tailwind, router, theme, base UI, app shell) | ✅ | `npm run build` OK, 9 Vitest tests pass |
| 1b | Backend skeleton (Spring Boot, security baseline, API envelope, exception handler, OpenAPI, health endpoint) | 🟩 | **Not compiled**: Maven/Maven Central unavailable in authoring sandbox. Run `mvn test` locally. |
| 2 | Flyway schema (7 migrations, 31 tables, 24 default categories) | ✅ | Applied on real MySQL 8.0.46 with the `mysql` client; 26 constraint/integrity checks pass (`scripts/verify-migrations.sh`). Flyway itself and the JPA entities not run yet. |
| 3a | Auth frontend (login, register, forgot/reset password, verify email, protected routes, token refresh) | ✅ | `npm run build` OK, 21 Vitest tests pass |
| 3b | Auth backend (register, login, JWT, refresh rotation + reuse detection, logout, forgot/reset, verify email, rate limit, login history, ADMIN role rule) | ✅ (partly) | Verified by hand on the owner's laptop (Eclipse + MySQL 8.0.46): server starts, 7 migrations applied, register, login, page reload keeps login, logout/login, health. **Not verified:** forgot/reset password, verify email (no real email yet), refresh-reuse detection, rate limit, and the 25 JUnit tests were never executed. |
| 4a | Profile: edit, change password, deactivate, delete, login history (frontend) | ✅ | 34 Vitest tests pass (all frontend), `npm run build` OK |
| 4b | Dashboard UI with real-data widgets, empty/loading/error states, toasts, confirm dialogs | ✅ | same 34 Vitest tests (mocked API data) |
| 4c | Dashboard backend: SQL queries | ✅ | 9 checks pass on real MySQL 8.0 with sample data (`scripts/verify-dashboard-sql.py`): transfers/deleted/other-user rows excluded, IST month boundary |
| 4d | Profile + dashboard backend Java (services, controllers) | 🟩 | **Not compiled or run**: parses with javac (only libraries unresolved); 20 new JUnit tests written, not executed. Run `mvn test` locally. |
| 5a | Transactions UI: add/edit/delete, search, filter, sort, pagination, delete confirmation | ✅ | 61 Vitest tests (mocked API) + build |
| 5b | Transactions backend (CRUD, filters, soft delete, ledger entries, audit) | 🟩 | Rules verified for real (see 6); Spring/JPA code **not compiled or run**; Mockito tests written, not executed. SQL filter code (JPA Specifications) has never run. |
| 6a | Wallets UI: create, edit, archive, transfer with review step | ✅ | 61 Vitest tests + build |
| 6b | Ledger + balance rules (pure Java) | ✅ | 11 tests run for real (`scripts/run-pure-tests.sh`): transfers net to zero, reversal restores balance, credit-card limit, no negative cash |
| 6c | Migration V8 (opening balance type) | ✅ | 29 constraint checks on MySQL 8.0 |
| 6d | Atomic transfers under concurrency (row locks ordered by id) | ✅ (pattern) | `scripts/verify-concurrency.py` on real MySQL: 400 concurrent opposite transfers, 0 deadlocks, ledger = balances. Java code path not yet tested end to end (Phase 16, Testcontainers) |
| 6e | Wallet/transaction Spring services + controllers | 🟩 | **Not compiled or run** here; parse/cross-reference check only. Run `mvn test` locally |
| 7 | Categories & budgets (add custom expense category; add/list/delete budgets) | 🟩 | Java not compiled or run; no new tests. Missing: edit, custom thresholds, rollover, alert log |
| 8 | Goals, analytics, health score (from savings rate, budgets, emergency money) | 🟩 | Java not compiled or run; no new tests. Goals do not move wallet money |
| 9 | Shared expenses (groups, equal split, balances, mark paid) | 🟩 | Java not compiled or run; no new tests. Members added by email without invitation; no edit/delete or unequal split |
| 10 | Loans with EMI schedule, subscriptions | 🟩 | Java not compiled or run; no new tests. Wallet balances not changed; no edit; no custom cycle |
| 11 | Rule-based insights | 🟩 | Java not compiled or run; no new tests |
| 12 | AI assistant (optional) | ⬜ | — |
| 13 | Receipts & OCR | ⬜ | — |
| 14 | Notifications & reports | ⬜ | — |
| 15 | Admin dashboard | ⬜ | — |
| 16 | Testing & security review | ⬜ | — |
| 17 | Docker, CI, deploy docs | ⬜ | — |

## Known limitations
- Phases 5-6: custom categories come in Phase 7; no attachments yet (Phase 13); transfers across currencies are refused.
- Phases 5-6: `ledgerBalance` (ledger vs. balance reconciliation query) exists but no screen or job calls it yet.
- Phase 3: JPA entity mapping vs. schema is unchecked by Hibernate (`validate` is off by default; enable with `HIBERNATE_DDL_AUTO=validate`). It works in practice: registration and login ran against MySQL.
- Phase 4: dashboard shows zeros / empty states until transactions and wallets can be created (Phases 5-6). Budget usage and health score are not on the dashboard yet.
- Phase 4: no way to re-activate a deactivated account until the admin area (Phase 15).
- Phase 3: no real email sending; no end-to-end test (browser → API → MySQL) yet.
- Phase 2: migrations were verified by applying the same SQL files with the MySQL client, not through Flyway/Spring Boot (Maven unavailable here). JPA entities come with each module's phase.
- Phase 2: balance-equals-ledger and split-sum rules are service-layer rules, not DB constraints (see docs/DATABASE.md).

### Phase 1
- Backend code was written but not compiled or tested here (no Maven, no Docker, no MySQL).
- Dashboard shows only API connection status; financial widgets need Phases 4+.
- Sidebar screens other than Dashboard are honest "not built yet" pages.
- Toast notifications and confirmation dialogs are not built yet (added with the first forms).
