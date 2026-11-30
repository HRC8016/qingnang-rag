import sqlite3, os
p = os.path.join(os.environ['APPDATA'], 'anythingllm-desktop', 'storage', 'anythingllm.db')
con = sqlite3.connect('file:' + p + '?mode=ro', uri=True)
cur = con.cursor()
print("--- embed_configs columns ---")
for r in cur.execute("PRAGMA table_info(embed_configs)"):
    print(r)
print("--- embed_configs rows ---")
for r in cur.execute("select * from embed_configs"):
    print(r)
print("--- document_vectors columns ---")
for r in cur.execute("PRAGMA table_info(document_vectors)"):
    print(r)
