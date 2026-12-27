# FINOVA — Project Plan & Architecture (Phase 0)

**Smart Finance. Smarter Decisions.** — Smart Personal Finance Management Platform

## 1. Environment inspection (Phase 0 result)

| Item | Status |
|---|---|
| Workspace | Empty (greenfield) |
| Java | OpenJDK 21 available |
| Node / npm | Node 22 available; npm registry reachable |
| Git | Available |
| Maven | **Not installed**; Maven Central not reachable from sandbox |
| Docker | **Not installed** |
| MySQL 8 | **Not installed** |

**Honest consequences**
- Frontend (React/Vite/TS) can be built and tested (Vitest) here.
- Backend source, Flyway migrations, Dockerfiles, Compose and CI can be *written* here, but **cannot be compiled, run against MySQL, or verified with Testcontainers** in this sandbox. Those items stay "Not verified" in FEATURE_STATUS.md until run on a machine with Maven + Docker.
- Nothing is marked complete without verification.

## 2. Architecture

Modular monolith (Spring Boot 3.x, Java 21) + SPA frontend + MySQL 8 (Flyway).

```
Browser (React SPA) --HTTPS/JSON--> Spring Boot API --JPA--> MySQL 8
                                       |-- Scheduler (reminders)
                                       |-- AI provider interface (optional)
                                       |-- OCR provider interface (optional)
                                       `-- File storage (local, validated)
```

### Backend packages (`com.finova`)
`config, security, common, exception, user, auth, wallet, transaction, category, budget, goal, group, debt, subscription, analytics, intelligence, receipt, notification, report, admin`
Each business module: `controller / service / repository / entity / dto / mapper / validation`.

### Key design decisions
1. **Money**: `BigDecimal` in Java, `DECIMAL(19,4)` in MySQL; rounding `HALF_EVEN` at 2 dp for display. No floats.
2. **Ledger**: every financial movement writes `ledger_entries` (double-entry style). A transfer = one DEBIT + one CREDIT of equal amount in one DB transaction; wallet balance changes only via the ledger service.
3. **Concurrency**: transfers lock both wallet rows with `PESSIMISTIC_WRITE`, ordered by wallet id (prevents deadlocks); `@Version` on wallets as a second guard.
4. **Time**: store UTC (`TIMESTAMP`/`Instant`); user has `timezone` (IANA); conversion at the API/UI edge. Budget periods computed in the user's timezone.
5. **Auth**: short-lived JWT access token (15 min) + rotating refresh token (stored hashed, reuse detection revokes the family). BCrypt (strength 12). Login rate limiting (Bucket4j or filter-based).
6. **Data isolation**: every query is scoped by `userId` from the security context; group data scoped by membership. Admin sees aggregates/user status only — **not** private transactions.
7. **API**: `/api/v1/**`, uniform envelope `{success, data, error, timestamp}`, paginated responses, OpenAPI at `/swagger-ui`. Entities never exposed.
8. **Intelligence**: (A) rule engine is independent and always available, every insight carries `reason` + `evidence`; (B) `AiProvider` interface, enabled only if `FINOVA_AI_API_KEY` set; responses validated; AI is read-only; output labelled *facts* vs *AI estimate*; falls back to rules.
9. **OCR**: `OcrProvider` interface; results are a *draft* requiring user confirmation before creating a transaction.
10. **Financial health score (documented, 0–100)**: savings rate 30 + budget adherence 25 + emergency-fund progress 20 + debt-to-income 15 + subscription share 10. Formula documented in `docs/HEALTH_SCORE.md` (Phase 8).

### Frontend structure
`src/{api,components/ui,features/<module>,hooks,layouts,pages,routes,lib,styles,test}` — React Router, TanStack Query, Axios (refresh interceptor), RHF + Zod, Recharts, Tailwind with navy/purple/teal tokens and light/dark themes.

### Repository layout
```
finova/
  backend/   (Maven, src/main/java/com/finova/..., src/main/resources/db/migration)
  frontend/  (Vite + React + TS)
  docs/
  docker-compose.yml, .env.example, .github/workflows/ci.yml
  PROJECT_PLAN.md  FEATURE_STATUS.md  README.md
```

## 3. Phases & exit criteria

| Phase | Scope | Exit criteria |
|---|---|---|
| 0 | Inspect, plan | This document |
| 1 | Project setup | Backend skeleton + frontend skeleton; frontend builds |
| 2 | Flyway schema (all 21+ tables) | Migrations written; applied *when MySQL available* |
| 3 | Register/login/JWT/refresh/reset | Auth tests |
| 4 | Dashboard + profile | Real-data endpoints |
| 5 | Transactions | CRUD, filter/sort/page |
| 6 | Wallets + transfers | Atomic + concurrency tests |
| 7 | Categories + budgets | Threshold alerts |
| 8 | Goals + analytics | Health score doc |
| 9 | Groups + settlements | Split validation |
| 10 | Debt/EMI + subscriptions | Documented interest method |
| 11 | Rule engine | Reasoned insights |
| 12 | AI assistant | Fallback tests |
| 13 | Receipts/OCR | Upload validation |
| 14 | Notifications + reports | Scheduler, CSV/Excel/PDF |
| 15 | Admin | Privacy-restricted |
| 16 | Test/security review | Critical tests pass |
| 17 | Docker/CI/docs | Compose + CI + deploy guide |

Per-phase report: implemented, files, APIs, DB changes, tests, build status, limitations, next phase.

## 4. Risks
- Backend can't be compiled in this sandbox (no Maven/Central) → code risk until verified locally.
- Scope is very large; delivered incrementally, one phase per iteration.
- Testcontainers needs Docker → run locally/CI.
