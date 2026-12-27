# FINOVA — Smart Finance. Smarter Decisions.

Smart personal finance platform: wallets, transactions, budgets, goals, shared expenses, debts/EMI, subscriptions, analytics, rule-based insights and an optional AI assistant.

**Status:** Phases 5-6 written (wallets, transactions, transfers, ledger). Money rules and locking verified for real; frontend 61 tests; Spring Java code for these phases not yet compiled. See `FEATURE_STATUS.md`. Designs in `docs/` (DATABASE, AUTH, PROFILE_AND_DASHBOARD, WALLETS_AND_TRANSACTIONS).

## Prerequisites
JDK 21, Maven 3.9+, Node 20+ (22 recommended), Git. MySQL 8 or Docker is needed from Phase 2.

## Run the frontend
```bash
cd frontend
npm install
npm run dev        # http://localhost:5173
npm test           # Vitest
npm run build
```

## Run the backend tests (no database needed in Phase 1)
```bash
cd backend
mvn test
```

## Run the backend in Eclipse
1. Install MySQL 8, then create the database: `CREATE DATABASE finova CHARACTER SET utf8mb4;` and a user for it.
2. Eclipse: **File → Import → Maven → Existing Maven Projects** → choose the `backend` folder (wait while Maven downloads libraries).
3. Right-click `FinovaApplication` → **Run As → Run Configurations… → Environment** tab → add `DB_USERNAME`, `DB_PASSWORD` (and optionally `MAIL_DEV_LOG_LINKS=true`).
4. Run. Flyway creates all tables automatically. Open http://localhost:8080/swagger-ui and run the frontend (`npm run dev`).

## Run the backend (command line)
```bash
cp .env.example .env     # fill DB_PASSWORD locally; never commit .env
# create database: CREATE DATABASE finova CHARACTER SET utf8mb4;
cd backend && mvn spring-boot:run
```
API docs: http://localhost:8080/swagger-ui · Health: http://localhost:8080/api/v1/health

## Verification scripts (Linux; MySQL 8 and JDK installed)
```bash
bash scripts/verify-migrations.sh          # all migrations + 29 constraint checks
python3 scripts/verify-dashboard-sql.py    # dashboard queries with sample data
python3 scripts/verify-concurrency.py      # concurrent transfers (needs: pip install pymysql)
bash scripts/run-pure-tests.sh             # money rules, plain Java
```

## Structure
```
backend/   Spring Boot 3 modular monolith (com.finova.*)
frontend/  React + TypeScript + Vite + Tailwind
docs/      design notes (added per phase)
```

## Secrets
Never commit secrets. Use environment variables (see `.env.example`).
