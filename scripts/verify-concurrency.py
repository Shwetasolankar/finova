"""
Hammers the transfer locking pattern used by TransactionService on a real MySQL 8:
  SELECT ... WHERE id IN (...) ORDER BY id FOR UPDATE   (lock both wallets, lowest id first)
Many threads move money back and forth between the same two wallets at the same time.
Expected: no deadlocks, no lost updates, total money unchanged, ledger agrees with balances.
The 'unordered' mode locks the SOURCE wallet first, to show why the ordering matters.
Needs: pip install pymysql, and mysqld installed (Linux). Run: python3 scripts/verify-concurrency.py
"""
import glob, re, subprocess, sys, threading, time
import pymysql

M = "/home/claude/finova/backend/src/main/resources/db/migration/"
sh = lambda c: subprocess.run(c, shell=True, capture_output=True, text=True)
sh("pkill mysqld; sleep 1; rm -rf /tmp/mysqldata /tmp/my.sock; mkdir -p /tmp/mysqldata /var/run/mysqld; chown -R mysql:mysql /tmp/mysqldata /var/run/mysqld")
sh("mysqld --initialize-insecure --user=mysql --datadir=/tmp/mysqldata >/tmp/init.log 2>&1")
subprocess.Popen("mysqld --user=mysql --datadir=/tmp/mysqldata --socket=/tmp/my.sock --skip-networking --mysqlx=OFF >/tmp/mysqld.log 2>&1", shell=True)
for _ in range(40):
    if sh("mysqladmin --socket=/tmp/my.sock -uroot ping").returncode == 0: break
    time.sleep(1)
sh("mysql --socket=/tmp/my.sock -uroot -e 'CREATE DATABASE finova CHARACTER SET utf8mb4'")
for f in sorted(glob.glob(M + "V*.sql"), key=lambda p: int(re.search(r'V(\d+)__', p).group(1))):
    assert sh(f"mysql --socket=/tmp/my.sock -uroot finova < {f}").returncode == 0, f

def conn():
    return pymysql.connect(unix_socket="/tmp/my.sock", user="root", database="finova", autocommit=False)

def setup():
    c = conn(); cur = c.cursor()
    cur.execute("DELETE FROM users"); cur.execute("INSERT INTO users (id,email,password_hash,full_name) VALUES (1,'a@x.com','h','A')")
    cur.execute("INSERT INTO wallets (id,user_id,name,type,balance) VALUES (1,1,'A','CASH',1000),(2,1,'B','CASH',1000)")
    cur.execute("INSERT INTO transactions (id,user_id,type,wallet_id,amount,occurred_at) VALUES (1,1,'OPENING',1,2000,NOW())")  # anchor row for ledger FK
    c.commit(); c.close()

def transfer(src, dst, amount, ordered, stats):
    for attempt in range(5):
        c = conn(); cur = c.cursor()
        try:
            if ordered:   # what TransactionService does: both wallets in ONE statement, lowest id first
                cur.execute("SELECT id, balance FROM wallets WHERE user_id=1 AND id IN (1,2) ORDER BY id FOR UPDATE")
                bal = {r[0]: r[1] for r in cur.fetchall()}
            else:         # naive version: lock the source wallet, then the target wallet
                bal = {}
                for wid in (src, dst):
                    cur.execute("SELECT id, balance FROM wallets WHERE id=%s FOR UPDATE", (wid,))
                    r = cur.fetchone(); bal[r[0]] = r[1]
                    time.sleep(0.002)   # widen the window, like a real request doing work between the two locks
            if bal[src] < amount: c.rollback(); stats["refused"] += 1; return
            cur.execute("UPDATE wallets SET balance=balance-%s WHERE id=%s", (amount, src))
            cur.execute("UPDATE wallets SET balance=balance+%s WHERE id=%s", (amount, dst))
            cur.execute("INSERT INTO transactions (user_id,type,wallet_id,to_wallet_id,amount,occurred_at) VALUES (1,'TRANSFER',%s,%s,%s,NOW())", (src, dst, amount))
            tid = cur.lastrowid
            cur.execute("INSERT INTO ledger_entries (transaction_id,wallet_id,entry_type,amount,balance_after) VALUES (%s,%s,'DEBIT',%s,0),(%s,%s,'CREDIT',%s,0)", (tid, src, amount, tid, dst, amount))
            c.commit(); stats["ok"] += 1; return
        except pymysql.err.OperationalError as e:
            c.rollback()
            if e.args[0] == 1213: stats["deadlocks"] += 1; continue      # deadlock: MySQL killed us, retry
            raise
        finally:
            c.close()
    stats["gave_up"] += 1

def run(ordered, workers=40, each=10):
    setup(); stats = {"ok": 0, "refused": 0, "deadlocks": 0, "gave_up": 0}
    def work(i):
        for k in range(each):
            src, dst = (1, 2) if (i + k) % 2 == 0 else (2, 1)       # opposite directions at the same time
            transfer(src, dst, 7, ordered, stats)
    ts = [threading.Thread(target=work, args=(i,)) for i in range(workers)]
    t0 = time.time(); [t.start() for t in ts]; [t.join() for t in ts]
    c = conn(); cur = c.cursor()
    cur.execute("SELECT SUM(balance) FROM wallets WHERE user_id=1"); total = cur.fetchone()[0]
    cur.execute("SELECT wallet_id, SUM(CASE entry_type WHEN 'CREDIT' THEN amount ELSE -amount END) FROM ledger_entries GROUP BY wallet_id")
    net = {r[0]: r[1] for r in cur.fetchall()}
    cur.execute("SELECT id, balance FROM wallets ORDER BY id"); bals = dict(cur.fetchall()); c.close()
    return stats, total, net, bals, round(time.time() - t0, 1)

fail = 0
stats, total, net, bals, secs = run(ordered=True)
print(f"ORDERED locks   : {stats}  ({secs}s)")
checks = [
    ("no deadlocks with ordered locking", stats["deadlocks"] == 0 and stats["gave_up"] == 0),
    ("total money unchanged (2000)", total == 2000),
    ("every transfer committed (400)", stats["ok"] + stats["refused"] == 400),
    ("ledger net per wallet == balance change", all(net.get(w, 0) == bals[w] - 1000 for w in (1, 2))),
    ("no wallet negative", all(b >= 0 for b in bals.values())),
]
for label, ok in checks:
    print(("PASS " if ok else "FAIL ") + label); fail += (not ok)
stats2, total2, *_ = run(ordered=False)
print(f"UNORDERED (demo): {stats2}  -> deadlocks here are exactly what ordered locking avoids; total still {total2}")
print(f"=== {len(checks) - fail} passed, {fail} failed")
sh("mysqladmin --socket=/tmp/my.sock -uroot shutdown")
sys.exit(1 if fail else 0)
