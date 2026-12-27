#!/usr/bin/env bash
# Applies all Flyway SQL migrations to a throw-away MySQL 8 (needs mysqld installed, Linux) and checks constraints.
# Usage: bash scripts/verify-migrations.sh
M="$(cd "$(dirname "$0")/../backend/src/main/resources/db/migration" && pwd)"
rm -rf /tmp/mysqldata /tmp/my.sock; mkdir -p /tmp/mysqldata /var/run/mysqld; chown -R mysql:mysql /tmp/mysqldata /var/run/mysqld 2>/dev/null
mysqld --initialize-insecure --user=mysql --datadir=/tmp/mysqldata >/tmp/init.log 2>&1
mysqld --user=mysql --datadir=/tmp/mysqldata --socket=/tmp/my.sock --skip-networking --mysqlx=OFF >/tmp/mysqld.log 2>&1 &
for i in $(seq 1 30); do mysqladmin --socket=/tmp/my.sock -uroot ping >/dev/null 2>&1 && break; sleep 1; done
Q="mysql --socket=/tmp/my.sock -uroot"
$Q -e "CREATE DATABASE finova CHARACTER SET utf8mb4;"
echo "=== APPLY MIGRATIONS"; ok=1
for f in $(ls $M/V*.sql | sort -V); do if out=$($Q finova < $f 2>&1); then echo "OK   $(basename $f)"; else echo "FAIL $(basename $f): $out"; ok=0; fi; done
[ $ok = 1 ] || { mysqladmin --socket=/tmp/my.sock -uroot shutdown; exit 1; }
echo "=== TABLES: $($Q -N finova -e "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='finova' AND table_name<>'flyway_schema_history'") | default categories: $($Q -N finova -e 'SELECT COUNT(*) FROM categories') | roles: $($Q -N finova -e "SELECT GROUP_CONCAT(name) FROM roles")"
$Q finova -e "INSERT INTO users (email,password_hash,full_name) VALUES ('a@x.com','h','A'),('b@x.com','h','B');
INSERT INTO wallets (user_id,name,type,balance) VALUES (1,'Cash','CASH',100),(1,'Bank','BANK',500),(1,'Card','CREDIT_CARD',0);
INSERT INTO finance_groups (name,created_by) VALUES ('G',1);"
pass=0; fail=0
# must be rejected by a CONSTRAINT (3819 check, 1062 duplicate, 1452/1451 foreign key), not by a typo
rej(){ out=$($Q finova -e "$2" 2>&1); if echo "$out" | grep -Eq "ERROR (3819|1062|1452|1451)"; then pass=$((pass+1)); echo "PASS rejected: $1"; else fail=$((fail+1)); echo "FAIL not rejected by constraint: $1 -> $out"; fi; }
acc(){ out=$($Q finova -e "$2" 2>&1); if echo "$out" | grep -q ERROR; then fail=$((fail+1)); echo "FAIL should be accepted: $1 -> $out"; else pass=$((pass+1)); echo "PASS accepted: $1"; fi; }
TX="INSERT INTO transactions (user_id,type,wallet_id,to_wallet_id,amount,occurred_at)"
rej "negative balance on CASH wallet" "UPDATE wallets SET balance=-1 WHERE id=1"
acc "negative balance on CREDIT_CARD wallet" "UPDATE wallets SET balance=-50 WHERE id=3"
rej "zero amount transaction" "$TX VALUES (1,'EXPENSE',1,NULL,0,NOW())"
rej "negative amount transaction" "$TX VALUES (1,'EXPENSE',1,NULL,-5,NOW())"
rej "transfer to the same wallet" "$TX VALUES (1,'TRANSFER',1,1,5,NOW())"
rej "transfer without target wallet" "$TX VALUES (1,'TRANSFER',1,NULL,5,NOW())"
rej "expense carrying a target wallet" "$TX VALUES (1,'EXPENSE',1,2,5,NOW())"
rej "unknown transaction type" "$TX VALUES (1,'GIFT',1,NULL,5,NOW())"
acc "OPENING balance transaction (V8)" "$TX VALUES (1,'OPENING',1,NULL,100,NOW())"
rej "OPENING with a target wallet" "$TX VALUES (1,'OPENING',1,2,100,NOW())"
rej "OPENING with zero amount" "$TX VALUES (1,'OPENING',1,NULL,0,NOW())"
rej "transaction on a non-existent wallet" "$TX VALUES (1,'EXPENSE',999,NULL,5,NOW())"
rej "duplicate user email" "INSERT INTO users (email,password_hash,full_name) VALUES ('a@x.com','h','Dup')"
rej "duplicate wallet name for same user" "INSERT INTO wallets (user_id,name,type) VALUES (1,'Cash','CASH')"
rej "duplicate DEFAULT category" "INSERT INTO categories (user_id,name,kind,is_default) VALUES (NULL,'Salary','INCOME',TRUE)"
rej "duplicate custom category for same user" "INSERT INTO categories (user_id,name,kind) VALUES (1,'Pets','EXPENSE'),(1,'Pets','EXPENSE')"
acc "same custom category name for different users" "INSERT INTO categories (user_id,name,kind) VALUES (2,'Pets','EXPENSE')"
rej "invalid category color" "INSERT INTO categories (user_id,name,kind,color) VALUES (1,'X','EXPENSE','red')"
rej "settlement paying yourself" "INSERT INTO settlements (group_id,from_user_id,to_user_id,amount,settled_on) VALUES (1,1,1,10,CURDATE())"
rej "settlement with zero amount" "INSERT INTO settlements (group_id,from_user_id,to_user_id,amount,settled_on) VALUES (1,1,2,0,CURDATE())"
rej "CUSTOM subscription without interval" "INSERT INTO subscriptions (user_id,name,amount,billing_cycle,next_renewal_date) VALUES (1,'S',10,'CUSTOM',CURDATE())"
rej "MONTHLY subscription with an interval" "INSERT INTO subscriptions (user_id,name,amount,billing_cycle,custom_interval_days,next_renewal_date) VALUES (1,'S',10,'MONTHLY',5,CURDATE())"
rej "budget with zero amount" "INSERT INTO budgets (user_id,period,amount,start_date) VALUES (1,'MONTHLY',0,CURDATE())"
rej "goal with zero target" "INSERT INTO savings_goals (user_id,name,target_amount) VALUES (1,'G',0)"
rej "debt with negative outstanding balance" "INSERT INTO debts (user_id,direction,counterparty_name,principal,start_date,outstanding_balance) VALUES (1,'LENT','Raj',100,CURDATE(),-1)"
rej "split percentage above 100" "INSERT INTO shared_expenses (group_id,paid_by,amount,description,split_type,expense_date,created_by) VALUES (1,1,100,'d','PERCENTAGE',CURDATE(),1); INSERT INTO expense_splits (shared_expense_id,user_id,amount,percentage) VALUES (1,1,50,150)"
acc "valid transfer" "$TX VALUES (1,'TRANSFER',1,2,10.1234,UTC_TIMESTAMP(6))"
TID=$($Q -N finova -e "SELECT MAX(id) FROM transactions")
acc "balanced ledger entries" "INSERT INTO ledger_entries (transaction_id,wallet_id,entry_type,amount,balance_after) VALUES ($TID,1,'DEBIT',10.1234,89.8766),($TID,2,'CREDIT',10.1234,510.1234)"
rej "ledger entry with zero amount" "INSERT INTO ledger_entries (transaction_id,wallet_id,entry_type,amount,balance_after) VALUES (1,1,'DEBIT',0,0)"
echo "ledger net for transfer (must be 0): $($Q -N finova -e "SELECT SUM(CASE entry_type WHEN 'CREDIT' THEN amount ELSE -amount END) FROM ledger_entries WHERE transaction_id=$TID")"
echo "money precision (DECIMAL keeps 4dp): $($Q -N finova -e "SELECT amount FROM transactions WHERE id=$TID")"
echo "=== DELETE USER 2 (no history) / USER 1 (wallets, transactions, ledger, group)"
$Q finova -e "DELETE FROM users WHERE id=2" 2>&1 | head -1; echo "user 2 delete done"
out=$($Q finova -e "DELETE FROM users WHERE id=1" 2>&1); echo "user 1 delete while owning a group (must be BLOCKED): $(echo $out | cut -c1-60)"
$Q finova -e "DELETE FROM finance_groups WHERE created_by=1"
out=$($Q finova -e "DELETE FROM users WHERE id=1" 2>&1); echo "user 1 delete after group removed (must CASCADE): ${out:-OK}"
echo "remaining: users=$($Q -N finova -e 'SELECT COUNT(*) FROM users') wallets=$($Q -N finova -e 'SELECT COUNT(*) FROM wallets') tx=$($Q -N finova -e 'SELECT COUNT(*) FROM transactions') ledger=$($Q -N finova -e 'SELECT COUNT(*) FROM ledger_entries')"
echo "=== RESULT: $pass passed, $fail failed"
mysqladmin --socket=/tmp/my.sock -uroot shutdown; sleep 2
