import re, subprocess, sys, time, os, glob
M="/home/claude/finova/backend/src/main/resources/db/migration/"
SRC=open("/home/claude/finova/backend/src/main/java/com/finova/analytics/repository/DashboardRepository.java").read()
sqls=dict(re.findall(r'static final String SQL_(\w+) = """\n(.*?)"""', SRC, re.S))
sh=lambda c: subprocess.run(c,shell=True,capture_output=True,text=True)
sh("pkill mysqld; sleep 1; rm -rf /tmp/mysqldata /tmp/my.sock; mkdir -p /tmp/mysqldata /var/run/mysqld; chown -R mysql:mysql /tmp/mysqldata /var/run/mysqld")
sh("mysqld --initialize-insecure --user=mysql --datadir=/tmp/mysqldata >/tmp/init.log 2>&1")
subprocess.Popen("mysqld --user=mysql --datadir=/tmp/mysqldata --socket=/tmp/my.sock --skip-networking --mysqlx=OFF >/tmp/mysqld.log 2>&1",shell=True)
for _ in range(40):
    if sh("mysqladmin --socket=/tmp/my.sock -uroot ping").returncode==0: break
    time.sleep(1)
Q="mysql --socket=/tmp/my.sock -uroot -N -B finova -e"
sh("mysql --socket=/tmp/my.sock -uroot -e 'CREATE DATABASE finova CHARACTER SET utf8mb4'")
for f in sorted(glob.glob(M+"V*.sql"), key=lambda p:int(re.search(r'V(\d+)__',p).group(1))):
    r=sh(f"mysql --socket=/tmp/my.sock -uroot finova < {f}"); assert r.returncode==0, r.stderr
# ---- sample data (all times UTC). User 1 is in Asia/Kolkata (UTC+5:30); "today" is 2026-12-15
data="""
INSERT INTO users (id,email,password_hash,full_name,timezone) VALUES (1,'a@x.com','h','A','Asia/Kolkata'),(2,'b@x.com','h','B','Asia/Kolkata');
INSERT INTO wallets (id,user_id,name,type,balance,archived) VALUES (1,1,'Cash','CASH',1000,0),(2,1,'Bank','BANK',5000.50,0),(3,1,'Old','BANK',999,1),(4,2,'Other','CASH',777,0);
-- income at 2026-12-01 00:30 IST = 2026-11-30 19:00 UTC  -> belongs to DECEMBER for this user
INSERT INTO transactions (id,user_id,type,wallet_id,to_wallet_id,category_id,amount,description,occurred_at,deleted_at) VALUES
 (1,1,'INCOME',2,NULL,(SELECT id FROM categories WHERE name='Salary'),50000,'Salary','2026-11-30 19:00:00',NULL),
 (2,1,'EXPENSE',1,NULL,(SELECT id FROM categories WHERE name='Food & Dining'),1200.25,'Lunch','2026-12-10 07:00:00',NULL),
 (3,1,'EXPENSE',1,NULL,(SELECT id FROM categories WHERE name='Transport'),300,'Bus','2026-12-11 07:00:00',NULL),
 (4,1,'TRANSFER',2,1,NULL,500,'Move to cash','2026-12-12 07:00:00',NULL),
 (5,1,'EXPENSE',1,NULL,NULL,9999,'Deleted','2026-12-12 08:00:00','2026-12-13 00:00:00'),
 (6,2,'EXPENSE',4,NULL,NULL,4444,'Other user','2026-12-12 09:00:00',NULL),
 (7,1,'EXPENSE',1,NULL,(SELECT id FROM categories WHERE name='Food & Dining'),800,'Nov lunch','2026-11-20 07:00:00',NULL),
 (8,1,'EXPENSE',1,NULL,NULL,50,'No category','2026-12-14 07:00:00',NULL);
INSERT INTO savings_goals (id,user_id,name,target_amount,current_amount,target_date,status) VALUES
 (1,1,'Emergency',100000,25000,'2027-06-01','ACTIVE'),(2,1,'Done',100,100,NULL,'COMPLETED'),(3,2,'Other',10,1,NULL,'ACTIVE');
INSERT INTO subscriptions (id,user_id,name,amount,billing_cycle,next_renewal_date,status) VALUES
 (1,1,'Netflix',649,'MONTHLY','2026-12-20','ACTIVE'),(2,1,'Far',100,'MONTHLY','2027-03-01','ACTIVE'),(3,1,'Cancelled',50,'MONTHLY','2026-12-18','CANCELLED');
INSERT INTO debts (id,user_id,direction,counterparty_name,principal,start_date,outstanding_balance,status) VALUES
 (1,1,'BORROWED','Bank loan',100000,'2026-01-01',90000,'ACTIVE'),(2,1,'LENT','Raj',500,'2026-01-01',500,'ACTIVE');
INSERT INTO debt_installments (debt_id,installment_no,due_date,principal_component,interest_component,total_amount,status) VALUES
 (1,1,'2026-12-10',8000,1000,9000,'OVERDUE'),(1,2,'2027-01-10',8000,1000,9000,'PENDING'),(2,1,'2026-12-16',500,0,500,'PENDING');
"""
r=sh(f"mysql --socket=/tmp/my.sock -uroot finova <<'EOF'\n{data}\nEOF"); assert r.returncode==0, r.stderr
def run(name, params):
    s=sqls[name]
    parts=s.split("?"); assert len(parts)==len(params)+1,(name,len(parts)-1)
    out=parts[0]
    for p,t in zip(params,parts[1:]): out+=(str(p) if isinstance(p,int) else f"'{p}'")+t
    r=sh(f"{Q} \"{out.replace(chr(34),chr(39)).strip()}\"" if False else "true")
    open("/tmp/q.sql","w").write(out)
    r=sh("mysql --socket=/tmp/my.sock -uroot -N -B finova < /tmp/q.sql"); assert r.returncode==0,(name,r.stderr)
    return [l.split("\t") for l in r.stdout.strip().splitlines() if l]
TS,ME,MS="2026-06-30 18:30:00","2026-12-31 18:30:00","2026-11-30 18:30:00"
ok=fail=0
def check(label,cond,got):
    global ok,fail
    if cond: ok+=1; print("PASS",label)
    else: fail+=1; print("FAIL",label,"->",got)
g=run("BALANCE",[1]);            check("balance = non-archived wallets only (6000.50)", [float(r[0]) for r in g]==[6000.5],g)
g=run("BALANCE",[99]);           check("balance for user without wallets = 0", [float(r[0]) for r in g]==[0.0],g)
g=run("FLOWS",[1,TS,ME]);        types=sorted(r[0] for r in g)
check("flows: no TRANSFER, no deleted, no other user (income 1 + expenses 4)", types==["EXPENSE"]*4+["INCOME"],g)
inc=[r for r in g if r[0]=="INCOME"][0]; check("IST-midnight income returned with UTC time 2026-11-30 19:00", inc[2].startswith("2026-11-30 19:00"),inc)
g=run("RECENT",[1]);             check("recent: newest first, excludes deleted/other user/ includes transfer", [r[0] for r in g]==["8","4","3","2","1"],g)
g=run("TOP_CATEGORIES",[1,MS,ME])
check("top categories: Food 1200.25, Transport 300, Uncategorized 50 (Nov lunch excluded)", [(r[0],float(r[2])) for r in g]==[("Food & Dining",1200.25),("Transport",300.0),("Uncategorized",50.0)],g)
g=run("GOALS",[1]);              check("goals: only ACTIVE goals of this user", [r[1] for r in g]==["Emergency"],g)
g=run("DUE_SUBSCRIPTIONS",[1,"2027-01-14"]); check("subscriptions: only active and within 30 days", [r[0] for r in g]==["Netflix"],g)
g=run("DUE_INSTALLMENTS",[1,"2027-01-14"]);  check("installments: borrowed only; overdue included; lent excluded", [(r[0],r[2]) for r in g]==[("Bank loan","2026-12-10"),("Bank loan","2027-01-10")],g)
print(f"=== {ok} passed, {fail} failed"); sh("mysqladmin --socket=/tmp/my.sock -uroot shutdown")
sys.exit(1 if fail else 0)
