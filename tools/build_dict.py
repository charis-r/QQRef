import os, re, sqlite3, sys, collections, unicodedata

TXT, DB = sys.argv[1], sys.argv[2]
DRY = len(sys.argv) > 3 and sys.argv[3] == '--dry'

A = '؀-ۿݐ-ݿࢠ-ࣿﭐ-﷿ﹰ-﻿'
PAGE = re.compile(r'^\s*-+\s*Page\s+\d+\s*-+\s*$')
HEAD = re.compile(rf'^\s*([{A}][^()a-zA-Z]*?(?:\s+(?:dan|atau)\s+[^()a-zA-Z]+?)*)\s*\((.+)\)\s*:\s*$')
ARONLY = re.compile(rf'^\s*[{A}][{A}\s/]*$')
PARENCOLON = re.compile(r'^\s*\((.+)\)\s*:\s*$')

# ---- 1. parse entries ----
lines = [l for l in open(TXT, encoding='utf-8').read().split('\n') if not PAGE.match(l)]
entries, cur = [], None
i = 0
while i < len(lines):
    l = lines[i]
    m = HEAD.match(l)
    head = trans = None
    if m:
        head, trans = m.group(1).strip(), m.group(2).strip()
    elif ARONLY.match(l) and i + 1 < len(lines) and PARENCOLON.match(lines[i + 1]):
        # headword split from its "(...):" line (e.g. across a page break)
        head, trans = l.strip(), PARENCOLON.match(lines[i + 1]).group(1).strip()
        i += 1
    if head:
        cur = {'headword': head, 'id_trans': trans, 'body': []}
        entries.append(cur)
    elif cur:
        cur['body'].append(l)
    i += 1
for e in entries:
    e['body'] = '\n'.join(e['body']).strip()

# ---- 2. root resolution ----
con = sqlite3.connect(DB)
ROOTS = set(r[0] for r in con.execute("select rootletters from quranRoots") if r[0])
HAMZA = str.maketrans({'أ': 'ا', 'إ': 'ا', 'آ': 'ا', 'ٱ': 'ا', 'ء': 'ا', 'ؤ': 'ا', 'ئ': 'ا', 'ى': 'ي', 'ی': 'ي', 'ک': 'ك'})
MARKS = re.compile('[ً-ِْ-ٰٟۖ-ۭـ]')

def letters(word):
    w = MARKS.sub('', word).translate(HAMZA)
    out = []
    for ch in w:
        if ch == 'ّ':          # shadda -> double previous letter
            if out: out.append(out[-1])
        elif 'ء' <= ch <= 'ي':
            out.append(ch)
    return out

def key(word):  # normalized word form for word-table lookup
    s = letters(word)
    if len(s) > 3 and s[:2] == ['ا', 'ل']:
        s = s[2:]
    if s and s[-1] == 'ة':
        s = s[:-1]
    return ''.join(s)

# word-table index: normalized form -> most common root
idx = collections.defaultdict(collections.Counter)
for w, r in con.execute("select wordar, rootletters from word where rootletters is not null and rootletters!=''"):
    idx[key(w)][r] += 1

def variants(s):
    if s and s[-1] == 'ة': s = s[:-1]
    if len(s) > 3 and s[:2] == ['ا', 'ل']: s = s[2:]
    yield s
    W = ['و', 'ي', 'ا']
    if len(s) == 2:
        yield s + [s[-1]]                 # doubled root
        for x in W: yield s + [x]; yield [s[0], x, s[1]]; yield [x] + s
    if len(s) == 3:
        for p in range(3):
            if s[p] in W:
                for x in W:
                    if x != s[p]: yield s[:p] + [x] + s[p + 1:]
    if len(s) >= 4:
        for p in range(1, len(s)):        # collapse doubled letter (form II, shadda)
            if s[p] == s[p - 1]:
                t = s[:p] + s[p + 1:]
                yield t
                yield from variants(t) if len(t) < len(s) and len(t) >= 3 else ()
        for group in ('اوي', 'اويتمنسه'):  # drop long vowels first, then other augments
            for p in range(len(s)):
                if s[p] in group:
                    t = s[:p] + s[p + 1:]
                    yield t
                    if len(t) == 4:
                        for q in range(4):
                            if t[q] in group: yield t[:q] + t[q + 1:]

WEAK, AUG = set('اوي'), set('اويتمنسهلة')

def consistent(skel, root):
    """root from word table must fit the headword's consonants"""
    if len(root) < 3 and len(skel) > 2: return False
    if len(skel) > 3 and skel[:2] == ['ا', 'ل']: skel = skel[2:]
    strong_root = [c for c in root if c not in WEAK]
    if not all(c in skel for c in strong_root): return False
    return all(c in root for c in skel if c not in AUG)

def find_root(head):
    parts = [p for p in re.split(r'\s+(?:dan|atau)\s+|\s*/\s*', head) if p.strip()]
    for part in parts:
        s = letters(part.split()[0] if len(part.split()) > 1 else part)
        r = ' '.join(s)
        if r in ROOTS: return r, 'exact'
    for part in parts:
        k = key(part.split()[0])
        for r, _ in idx.get(k, collections.Counter()).most_common():
            if consistent(letters(part.split()[0]), r.split()):
                return r, 'wordtable'
    for part in parts:
        for v in variants(letters(part.split()[0])):
            r = ' '.join(v)
            if r in ROOTS: return r, 'variant'
    return None, 'none'

# Fixed roots (tools/dict_root_overrides.txt): "headword = root", checked by the owner.
# Compared in NFC so the order of harakat (e.g. shadda + fatha) does not matter.
nfc = lambda t: unicodedata.normalize('NFC', t.strip())
OVERRIDES = {}
ov_path = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'dict_root_overrides.txt')
print(ov_path)
if os.path.exists(ov_path):
    for line in open(ov_path, encoding='utf-8'):
        line = line.split('#', 1)[0].strip()
        if '=' in line:
            hw, root = line.split('=', 1)
            root = ' '.join(root.split()).translate(HAMZA)
            # "headword = -": no root on purpose (letters, particles); stored as NULL
            OVERRIDES[nfc(hw)] = None if root == '-' else root
used = collections.Counter()

stats = collections.Counter()
for e in entries:
    hwk = nfc(e['headword'])
    if hwk in OVERRIDES:
        ov = OVERRIDES[hwk]
        e['root'], how = ov, 'override' if ov else 'no root (override)'
        used[hwk] += 1
    else:
        e['root'], how = find_root(e['headword'])
    e['how'] = how
    stats[how] += 1

print('entries:', len(entries), dict(stats))
for hw in OVERRIDES:
    if not used[hw]:
        print('WARNING: override headword not found:', hw)
print('empty bodies:', sum(1 for e in entries if not e['body']))
print('unresolved:', [e['headword'] for e in entries if not e['root'] and e['how'] == 'none'])
for e in entries[:3] + entries[-2:]:
    print(e['headword'], '|', e['root'], '|', e['id_trans'], '|', e['body'][:80].replace('\n', ' '))
if DRY:
    for how in ('wordtable', 'variant'):
        print(f'== {how} samples')
        for e in [e for e in entries if e['how'] == how][:200]:
            print(' ', e['headword'], '->', e['root'], f"({e['id_trans']})")
    sys.exit()

# ---- 3. write table ----
con.execute('DROP TABLE IF EXISTS dict')
con.execute('CREATE TABLE dict (headword TEXT NOT NULL, root TEXT, id_trans TEXT, body TEXT)')
con.executemany('INSERT INTO dict (headword, root, id_trans, body) VALUES (?,?,?,?)',
                [(e['headword'], e['root'], e['id_trans'], e['body']) for e in entries])
con.execute('CREATE INDEX dict_headword_idx ON dict(headword)')
con.execute('CREATE INDEX dict_root_idx ON dict(root)')
con.commit()
print('written', con.execute('select count(*) from dict').fetchone()[0])
