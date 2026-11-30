import pathlib, hashlib, re
root = pathlib.Path(r'D:\OneDrive\桌面\RAG项目\知识库源文档')
files = [p for d in ['高血压', '糖尿病', '冠心病', '通用'] for p in (root / d).glob('*.txt')]
print('total', len(files))
print('unique names', len(set(p.name for p in files)))
hashes = {}
dups = []
for p in files:
    h = hashlib.md5(p.read_bytes()).hexdigest()
    if h in hashes:
        dups.append((hashes[h], p.name))
    else:
        hashes[h] = p.name
print('duplicate content groups', len(dups), dups)
print('min chars', min(len(p.read_text(encoding='utf-8')) for p in files), 'max', max(len(p.read_text(encoding='utf-8')) for p in files))
# 检查标题跨库重名
titles = {}
for p in files:
    t = re.sub(r'\.txt$', '', p.name)
    titles.setdefault(t, []).append(p.parent.name)
print('title collisions', {k:v for k,v in titles.items() if len(v) > 1})
