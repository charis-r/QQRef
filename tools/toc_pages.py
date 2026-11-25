"""Match TOC-All.csv (headword,page from the printed book) with the headings in KamusAlQuran.txt.

Usage: python3 tools/toc_pages.py TOC-All.csv KamusAlQuran.txt OUT_DIR

Reads only. Writes to OUT_DIR:
  TOC-All-corrected.csv  headword,page   page taken from the txt "--- Page N ---" markers
                                         (estimated for headwords missing in the txt, see below)
  toc_report.txt         matches that are not exact, TOC headwords missing in the txt with a
                         suggested page, txt headings that are not in the TOC

Page of a txt heading = the last "--- Page N ---" line above it (the marker starts page N).
Headings are found with the same rules as tools/build_dict.py.
Both lists are in book order, so they are aligned as sequences (difflib), first on the exact
spelling, then on a loose key (no vowel marks, hamza forms / alif maqsura / ta marbuta unified).
"""
import csv, difflib, os, re, sys, unicodedata

nfc = lambda w: unicodedata.normalize('NFC', w)

TOC, TXT, OUT = sys.argv[1], sys.argv[2], sys.argv[3]

A = '؀-ۿݐ-ݿࢠ-ࣿﭐ-﷿ﹰ-﻿'
PAGE = re.compile(r'^\s*-+\s*Page\s+(\d+)\s*-+\s*$')
HEAD = re.compile(rf'^\s*([{A}][^()a-zA-Z]*?(?:\s+(?:dan|atau)\s+[^()a-zA-Z]+?)*)\s*\((.+)\)\s*:\s*$')
ARONLY = re.compile(rf'^\s*[{A}][{A}\s/]*$')
PARENCOLON = re.compile(r'^\s*\((.+)\)\s*:\s*$')
ARWORD = re.compile(rf'^[{A}]')
MARKS = re.compile('[ً-ٰٟۖ-ۭـ﻿]')
LOOSE = str.maketrans({'أ': 'ا', 'إ': 'ا', 'آ': 'ا', 'ٱ': 'ا', 'ء': '', 'ؤ': 'و', 'ئ': 'ي',
                       'ى': 'ي', 'ی': 'ي', 'ک': 'ك', 'ة': 'ه'})


def skeleton(w):
    """Consonants only: no weak letters or hamza, doubled letters once (خَطَأَ = خَطِئَ, صَمَمَ = صَمَّ)."""
    w = re.sub('[اويء]', '', loose(w.split('/')[0].replace('گ', 'ك')))
    return re.sub(r'(.)\1+', r'\1', w)


def loose(w):
    w = MARKS.sub('', w).translate(LOOSE).replace(' ', '')
    return re.sub(r'^ال', '', w)


# ---- txt headings with page and line (same heading rules as build_dict.py) ----
raw = open(TXT, encoding='utf-8').read().split('\n')
heads, page, i = [], 0, 0
while i < len(raw):
    l = raw[i]
    pm = PAGE.match(l)
    if pm:
        page = int(pm.group(1)); i += 1; continue
    m = HEAD.match(l)
    if m:
        heads.append({'head': m.group(1).strip(), 'page': page, 'line': i + 1})
    elif ARONLY.match(l):
        j = i + 1                                   # heading split over a page break
        while j < len(raw) and PAGE.match(raw[j]):
            j += 1
        if j < len(raw) and PARENCOLON.match(raw[j]):
            heads.append({'head': l.strip(), 'page': page, 'line': i + 1})
            i = j
    i += 1

page_of, pg = [], 0
for l in raw:
    pm = PAGE.match(l)
    pg = int(pm.group(1)) if pm else pg
    page_of.append(pg)

# ---- TOC ----
toc = []
with open(TOC, encoding='utf-8-sig', newline='') as f:
    for row in csv.reader(f):
        row = [c.strip() for c in row]
        if row and row[0].isdigit():         # columns swapped (RTL editing in a spreadsheet)
            print('TOC row %d: columns swapped: %s' % (len(toc) + 1, row))
            row = row[::-1]
        if row and row[0]:
            toc.append({'head': row[0], 'page': int(row[1])})

# ---- align: exact spelling first, then loose key inside the unmatched gaps ----
match = {}                                          # toc index -> (txt index, kind)


def align(ti, xi, keyf, kind):
    a = [keyf(toc[t]['head']) for t in ti]
    b = [keyf(heads[x]['head']) for x in xi]
    sm = difflib.SequenceMatcher(None, a, b, autojunk=False)
    gaps = []
    for tag, i1, i2, j1, j2 in sm.get_opcodes():
        if tag == 'equal':
            for k in range(i2 - i1):
                match[ti[i1 + k]] = (xi[j1 + k], kind)
        else:
            gaps.append((ti[i1:i2], xi[j1:j2]))
    return gaps


for gt, gx in align(list(range(len(toc))), list(range(len(heads))), lambda w: w, 'exact'):
    if not (gt and gx):
        continue
    for gt2, gx2 in align(gt, gx, loose, 'loose'):
        if not (gt2 and gx2):
            continue
        # same consonant skeleton, in order (gaps of any size)
        for gt3, gx3 in align(gt2, gx2, skeleton, 'skeleton'):
            # last resort inside a small gap of equal size: pair up in order
            if gt3 and len(gt3) == len(gx3) and len(gt3) <= 3:
                for t, x in zip(gt3, gx3):
                    match[t] = (x, 'by position')

# hand pairings where the TOC spelling is garbled: (TOC row number, TOC headword, txt heading
# word, or None = the txt heading right after the one matched to the TOC row before)
MANUAL = [(1136, 'فوه / قوم', 'فُوْمٌ'),   # = فُوْمٌ (garlic)
          (1137, 'قوه / فوه', 'فُوْهٌ'),
          (1376, 'مَلَا', 'مَلَأُ'),        # first مَلَا in the TOC = مَلَأُ in the txt
          (1377, 'مَلَا', None),          # second = مَلَا (the txt heading right after it)
          (731, 'سَأَلَ', 'سَآل')]        # txt سَآل (to ask); loose matching gave it to سَالَ

# TOC headwords whose entry IS in the txt but without a heading build_dict.py can read:
# (TOC row, TOC headword, regex for the txt line where the entry starts, what is wrong there).
# Found by text, not line number, so txt edits do not break it. Rows that now match a heading
# are reported as fixed.
NO_HEADING = [
    (635, 'سَبَخَ', r'^<سَبَخَ\s*:>', 'heading written as <سَبَخَ :>'),
    (638, 'سَبَغَ', r'^<سَبَغَ\s*:>', 'heading written as <سَبَغَ :>'),
    (664, 'سَرَدَ', r'^<سَرَدَ\s*:>', 'heading written as <سَرَدَ :>'),
    (680, 'سَفَعَ', r'^<سَفَعَ\s*:>', 'heading written as <سَفَعَ :>'),
    (696, 'سَلَحَ', r'^<سَلَحَ\s*:>', 'heading written as <سَلَحَ :>'),
    (730, 'سَالَ', r'^<سَالَ\s*:>', 'heading written as <سَالَ :>'),
    (819, 'صَعَدَ', r'^<صَعَدَ\s*:>', 'heading written as <صَعَدَ:>'),
    (206, 'ثُمَّ', r'^مُتَ\s*$', 'heading garbled to "مُتَ" (line before "Merupakan huruf athaf ...")'),
    (253, 'جَمَّ', r'حُبًّا جَمًّا', 'no heading; quote {... حُبًّا جَمًّا} (heading belongs on the "Allah berfirman:" line before it)'),
    (753, 'شَرَقَ', r'^Kalimat شَرَقَتِ الشَّمْسُ', 'no heading, text "Kalimat شَرَقَتِ الشَّمْسُ ..."'),
]
by_line = {h['line']: x for x, h in enumerate(heads)}
by_head = {}
for x, h in enumerate(heads):
    by_head.setdefault(nfc(h['head'].split('(')[0].strip()), x)
for row, toc_head, txt_head in MANUAL:
    t = row - 1
    assert nfc(toc[t]['head']) == nfc(toc_head), (row, toc[t]['head'])
    x = by_head[nfc(txt_head)] if txt_head else match.get(t - 1, (None,))[0] + 1
    for k in [k for k, v in match.items() if v[0] == x]:
        del match[k]
    match[t] = (x, 'by hand')

used = {x for x, _ in match.values()}
no_heading, now_fixed = {}, []
for row, toc_head, pat, why in NO_HEADING:
    assert nfc(toc[row - 1]['head']) == nfc(toc_head), (row, toc[row - 1]['head'])
    if row - 1 in match:
        now_fixed.append((row, toc_head))
        continue
    rx = re.compile(pat)
    line = next((i + 1 for i, l in enumerate(raw) if rx.search(nfc(l))), None)
    assert line, (row, toc_head, 'pattern not found')
    no_heading[row - 1] = (line, why)

# ---- pages for the corrected TOC; estimate for unmatched TOC headwords ----
def neighbour(t, step):
    t += step
    while 0 <= t < len(toc) and t not in match:
        t += step
    return t if 0 <= t < len(toc) else None


rows, missing = [], []
for t, e in enumerate(toc):
    if t in match:
        rows.append((e['head'], heads[match[t][0]]['page']))
        continue
    if t in no_heading:
        rows.append((e['head'], page_of[no_heading[t][0] - 1]))
        continue
    p, n = neighbour(t, -1), neighbour(t, +1)
    # keep the TOC's distance from the previous matched headword (its offset to the txt)
    est = e['page'] + (heads[match[p][0]]['page'] - toc[p]['page']) if p is not None else e['page']
    lo = heads[match[p][0]]['page'] if p is not None else 1
    hi = heads[match[n][0]]['page'] if n is not None else est
    est = min(max(est, lo), hi)
    rows.append((e['head'], est))
    missing.append((t, e, est, p, n, lo, hi))

os.makedirs(OUT, exist_ok=True)
with open(os.path.join(OUT, 'TOC-All-corrected.csv'), 'w', encoding='utf-8-sig', newline='') as f:
    csv.writer(f, lineterminator='\n').writerows(rows)

# ---- report ----
off = {}
for t, (x, _) in match.items():
    d = heads[x]['page'] - toc[t]['page']
    off[d] = off.get(d, 0) + 1
extra = [x for x in range(len(heads)) if x not in used]
kinds = {}
for _, k in match.values():
    kinds[k] = kinds.get(k, 0) + 1

with open(os.path.join(OUT, 'toc_report.txt'), 'w', encoding='utf-8') as f:
    w = lambda s='': f.write(s + '\n')
    w(f'TOC headwords: {len(toc)}   txt headings: {len(heads)}')
    w(f'matched: {len(match)} ' + str(kinds))
    w(f'TOC headwords in the txt without a readable heading: {len(no_heading)}')
    w(f'TOC headwords not found in txt: {len(missing)}   txt headings not in TOC: {len(extra)}')
    w('offset txt page - TOC page (count): ' +
      ', '.join(f'{d:+d}:{c}' for d, c in sorted(off.items())))
    w('\n== Offset changes along the book (TOC page -> offset) ==')
    last = None
    for t in sorted(match):
        d = heads[match[t][0]]['page'] - toc[t]['page']
        if d != last:
            w(f'  from TOC #{t + 1} {toc[t]["head"]} (TOC p.{toc[t]["page"]}): offset {d:+d}')
            last = d
    w('\n== Matched, but spelling differs (TOC  ->  txt line) ==')
    for t in sorted(match):
        x, k = match[t]
        if k != 'exact':
            w(f'  #{t + 1:<5} {toc[t]["head"]:<18} -> {heads[x]["head"]:<18} line {heads[x]["line"]:<6} '
              f'p.{heads[x]["page"]}  ({k})')
    w('\n== TOC headwords in the txt WITHOUT a heading build_dict.py can read (page is exact) ==')
    for t in sorted(no_heading):
        line, why = no_heading[t]
        w(f'  #{t + 1:<5} {toc[t]["head"]:<14} TOC p.{toc[t]["page"]:<5} -> p.{page_of[line - 1]:<5} line {line:<6} {why}')
    w('\n== TOC headwords NOT found in txt: suggested page ==')
    w('  (between the txt pages of the matched neighbours; TOC page shifted by the local offset)')
    for t, e, est, p, n, lo, hi in missing:
        pv = f'{toc[p]["head"]} p.{lo}' if p is not None else '-'
        nx = f'{toc[n]["head"]} p.{hi}' if n is not None else '-'
        w(f'  #{t + 1:<5} {e["head"]:<18} TOC p.{e["page"]:<5} -> p.{est:<5} (after {pv}, before {nx})')
    w('\n== Missing TOC headwords: lines in their page range that START with the word (not headings) ==')
    for t, e, est, p, n, lo, hi in missing:
        sk = skeleton(e['head'])
        hits = [(k + 1, l) for k, l in enumerate(raw)
                if lo <= page_of[k] <= hi and l.strip() and not HEAD.match(l)
                and any(skeleton(wd) == sk for wd in l.split()[:3] if ARWORD.match(wd))]
        for ln, l in hits[:3]:
            w(f'  #{t + 1:<5} {e["head"]:<14} line {ln:<6} p.{page_of[ln - 1]:<5} {l.strip()[:80]}')
    w('\n== txt headings not in TOC ==')
    for x in extra:
        w(f'  {heads[x]["head"]:<18} line {heads[x]["line"]:<6} p.{heads[x]["page"]}')
print(open(os.path.join(OUT, 'toc_report.txt'), encoding='utf-8').read()[:1500])
