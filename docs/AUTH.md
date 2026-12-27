# FINOVA — Authentication design (Phase 3)

## Endpoints (`/api/v1/auth`)
| Method | Path | Purpose |
|---|---|---|
| POST | /register | Create an account (password stored as BCrypt hash, strength 12) |
| POST | /login | Returns `accessToken` (15 min) + `refreshToken` (7 days) |
| POST | /refresh | New access token; the refresh token is **rotated** (single use) |
| POST | /logout | Ends the login chain of this refresh token |
| POST | /forgot-password | Always answers OK (does not reveal which emails exist) |
| POST | /reset-password | New password via emailed token; logs the user out everywhere |
| POST | /verify-email | Confirms email via emailed token |
| GET | /me | Current user (needs `Authorization: Bearer <accessToken>`) |

Responses use `{success, data, error, timestamp}`. Swagger: `/swagger-ui`.

## Tokens
- **Access token**: JWT (HMAC), claims: user id, email, roles. Verified on every request without a database lookup. A deactivated user keeps access for at most 15 minutes (until the token expires); their refresh is refused immediately.
- **Refresh token**: random 256-bit value. Only its SHA-256 hash is stored. Each use revokes the old token and issues a new one in the same *family*. If an **already used** token is presented again (possible theft), the whole family is revoked.
- Email-verification and password-reset tokens: random, hashed, single use, expiring (24 h / 30 min).

## Security measures
- Same message for wrong password and unknown email; BCrypt is also run for unknown emails (equal timing).
- Account status (deactivated / unverified) is only revealed after the password is correct.
- Login attempts (success and failure, IP, browser) saved in `login_activity`.
- Rate limit on `/auth/**`: 10 requests per minute per IP and path (in memory, single server). 429 + `Retry-After`.
- Passwords: 8–72 characters, one letter, one number. (BCrypt reads only 72 bytes, longer passwords are rejected, not cut.)
- Roles: `USER`, `ADMIN`. `/api/v1/admin/**` requires ADMIN.
- Tokens and passwords are never written to logs.

## Settings (environment variables)
| Variable | Meaning | Default |
|---|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | MySQL connection | localhost / finova / empty |
| `JWT_SECRET` | ≥ 32 random characters. If empty, a temporary random one is used (everyone is logged out on restart) | empty |
| `REQUIRE_EMAIL_VERIFICATION` | `true` = users must verify email before login | false |
| `MAIL_DEV_LOG_LINKS` | **Dev only**: print verification/reset links in the console | false |
| `FRONTEND_URL`, `CORS_ALLOWED_ORIGINS` | Where the React app runs | http://localhost:5173 |

## Known limitations
- No real email yet (Phase 14): `LoggingEmailSender` only logs. For local testing set `MAIL_DEV_LOG_LINKS=true` and copy the link from the console.
- Refresh token is kept in browser localStorage (see `frontend/src/lib/session.ts` for the trade-off).
- Rate limiter is per server instance; use a shared store if the app is scaled to several servers.
- Profile editing, change password, account deactivation/deletion and login-history screens arrive in Phase 4.
