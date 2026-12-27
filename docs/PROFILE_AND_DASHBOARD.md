# FINOVA — Profile and Dashboard (Phase 4)

## Profile endpoints (`/api/v1/users/me`, login required)
| Method | Path | Purpose |
|---|---|---|
| GET | `/` | My profile |
| PATCH | `/` | Change full name, timezone, currency (email cannot be changed) |
| POST | `/password` | Change password (needs current password). Ends ALL sessions |
| POST | `/deactivate` | Deactivate account (needs password). Data is kept, login stops |
| POST | `/delete` | Permanently delete account and its data (needs password) |
| GET | `/login-activity?page=0&size=10` | Recent login attempts, newest first |

The user id always comes from the access token, never from the URL or body, so nobody can touch another user's profile.
A wrong password answers **422 WRONG_PASSWORD** (not 401), so the app does not mistake it for an expired session.
The three password-checking endpoints are rate limited (10 per minute per IP).
Profile changes, password changes, deactivation and deletion are written to `audit_logs` (no secrets stored).

**Deleting an account** removes the user's wallets, transactions, budgets, goals, etc. (database cascades). If the user is part of group/shared-expense records, deletion is refused (`ACCOUNT_HAS_SHARED_DATA`) because other people's records must not vanish. Deactivating is always possible.
**Deactivated accounts** cannot log in or refresh. Re-activation by an administrator arrives with the admin area (Phase 15).

## Dashboard (`GET /api/v1/dashboard`)
Every number is calculated from the database rows of the logged-in user:

| Value | Rule |
|---|---|
| Total balance | Sum of non-archived wallets |
| Income / Expenses | This month, **transfers excluded**, deleted transactions excluded |
| Net savings | Income − Expenses |
| Savings rate | Net ÷ Income × 100 (1 decimal). Empty when income is 0 |
| Monthly trend | Last 6 months, grouped by the **user's timezone** |
| Top categories | Top 5 expense categories this month, with % of total expenses |
| Recent transactions | Latest 5 (all types) |
| Goals | Up to 5 active goals; progress = current ÷ target, capped at 100% |
| Upcoming payments | Active subscriptions due within 30 days + borrowed-debt installments (pending or overdue) |

Months start and end in the user's timezone: a payment at 00:30 IST on 1 December belongs to December although it is still 30 November in UTC (covered by a unit test and a real-MySQL check).
Not in Phase 4 (need later modules): budget usage (Phase 7), financial health score (Phase 8).
A new account has no wallets or transactions yet, so the dashboard honestly shows zeros and empty states until Phase 5/6 add them.

## Known limitations
- All amounts are treated as one currency (the user's); multi-currency conversion is not supported.
- The 6-month trend is summed in Java from raw rows; fine for personal use, to be pre-aggregated if data grows very large.
- Deactivation takes full effect for the API after the current access token (max 15 minutes) expires; refresh stops immediately.
