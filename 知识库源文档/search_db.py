import sqlite3, os
p = os.path.join(os.environ['APPDATA'], 'anythingllm-desktop', 'storage', 'anythingllm.db')
con = sqlite3.connect('file:' + p + '?mode=ro', uri=True)
cur = con.cursor()
tables = [r[0] for r in cur.execute("select name from sqlite_master where type='table'")]
for t in tables:
    try:
        cols = [r[1] for r in cur.execute(f"PRAGMA table_info({t})")]
        for c in cols:
            q = f"select rowid, substr({c},1,300) from {t} where cast({c} as text) like '%nomic%' or cast({c} as text) like '%EMBEDDING_MODEL%' limit 5"
            rows = list(cur.execute(q))
            if rows:
                print("TABLE", t, "COL", c)
                for row in rows:
                    print(" ", row)
    except Exception as e:
        pass
