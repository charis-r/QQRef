"""Add word.wordar_kemenag: each word in Indonesian Kemenag spelling, cut from ayah.ayahar.
Usage: python3 build_kemenag.py quran.db [--write]"""
import collections, re, sqlite3, sys

DB, WRITE = sys.argv[1], '--write' in sys.argv
DROP = re.compile('[ؐ-ًؚ-ٰٟۖ-ۭـ࣓-ࣿە]')
NORM = str.maketrans({'ٱ': 'ا', 'أ': 'ا', 'إ': 'ا', 'آ': 'ا', 'ى': 'ي', 'ی': 'ي', 'ک': 'ك', 'ة': 'ت',
                      'ئ': 'ي', 'ؤ': 'و'})
# letters ignored when matching; tried strictest first, per ayah
DROP_SETS = ['اء', 'اءي', 'اءو', 'اءوي']
VOWEL_LETTERS = set(DROP_SETS[0])


def is_cons(ch):
    """consonant that counts in the skeleton"""
    n = ch.translate(NORM)
    return 'ء' <= n <= 'ي' and n not in VOWEL_LETTERS and not DROP.match(ch)


def is_base(ch):
    """any letter (consonant or vowel letter), i.e. not a mark"""
    return ('ء' <= ch <= 'ي' or 'ٱ' <= ch <= 'ۓ') and ch != 'ە'


def skel(s):
    return ''.join(ch.translate(NORM) for ch in s if is_cons(ch))


def trailing_vowel_letters(word):
    """number of vowel letters after the last consonant (e.g. لَّآ -> 1)"""
    n = 0
    for ch in reversed(word):
        if is_cons(ch):
            break
        if is_base(ch):
            n += 1
    return n


def cut_ayah(text, words):
    """Split Kemenag ayah text into len(words) pieces using the Madinah words' consonant counts."""
    text = text.strip()
    cons_pos = [i for i, ch in enumerate(text) if is_cons(ch)]
    cuts, b = [], 0
    for w in words[:-1]:
        b += len(skel(w))
        last, nxt = cons_pos[b - 1], cons_pos[b]
        space = text.rfind(' ', last, nxt)
        if space != -1:
            # a space lies between the two words: cut at the LAST space, so pause marks stay with the previous word
            cuts.append(space)
        else:
            # word boundary inside a token (e.g. لَآاِلٰهَ): skip the vowel letters the Madinah word ends with
            i, need = last + 1, trailing_vowel_letters(w)
            while i < nxt:
                if is_base(text[i]):
                    if need == 0:
                        break
                    need -= 1
                i += 1
            cuts.append(i)
    pieces, start = [], 0
    for c in cuts + [len(text)]:
        pieces.append(text[start:c].strip())
        start = c
    return pieces


def join_split(piece):
    """Glue Kemenag tokens that Madinah writes as one word (e.g. 'وَ اللّٰهُ', 'صَلٰو تِهِمْ'); pause marks keep their space."""
    out = []
    for p in piece.split(' '):
        if out and skel(p) and skel(out[-1]):
            out[-1] += p
        else:
            out.append(p)
    return ' '.join(out)


con = sqlite3.connect(DB)
words = collections.defaultdict(list)
for wid, aid, w in con.execute('SELECT id, ayahid, wordar FROM word ORDER BY ayahid, position'):
    words[aid].append((wid, w))

result, report = {}, collections.defaultdict(list)
for aid, s, n, ar in con.execute('SELECT id, surahid, ayahnumber, ayahar FROM ayah ORDER BY id'):
    ws = words[aid]
    mad = [w for _, w in ws]
    for ds in DROP_SETS:
        VOWEL_LETTERS = set(ds)
        if all(skel(w) for w in mad) and skel(ar) == ''.join(skel(w) for w in mad):
            if ds != DROP_SETS[0]:
                report['loose'].append(f'{s}:{n} matched ignoring {ds}')
            break
    else:
        VOWEL_LETTERS = set(DROP_SETS[0])
    if (s, n) == (72, 16):
        # Kemenag وَّاَنْ لَّوِ (two words) = Madinah وَأَلَّوِ (one word)
        toks = ar.split()
        pieces = [' '.join(toks[:2])] + cut_ayah(' '.join(toks[2:]), mad[1:])
        report['manual'].append(f'{s}:{n} word 1 (وَأَلَّوِ): Kemenag writes وَّاَنْ لَّوِ as two words -> stored with the space')
        for (wid, m), p in zip(ws, pieces):
            result[wid] = p
        continue
    if (s, n) == (41, 40):
        VOWEL_LETTERS = set(DROP_SETS[0])
        # Kemenag اَمَّنْ = Madinah أَم | مَّن : cut around them, leave those two words NULL
        toks = ar.split()
        k = next(i for i, t in enumerate(toks) if i and skel(toks[i - 1]) == 'خير')   # the token after خَيْرٌ
        toks[k] = 'اَمْ مَّنْ'
        pieces = cut_ayah(' '.join(toks), mad)
        pieces[13] = pieces[14] = None
        report['manual'].append(f'{s}:{n} words 14-15 (أَم | مَّن): Kemenag writes اَمَّنْ as one word -> left NULL')
    elif skel(ar) != ''.join(skel(w) for w in mad):
        report['unmatched'].append(f'{s}:{n}  K: {ar.strip()}\n         W: {" | ".join(mad)}')
        for wid, _ in ws:
            result[wid] = None
        continue
    else:
        pieces = cut_ayah(ar, mad)
    for (wid, m), p in zip(ws, pieces):
        if p is None:
            result[wid] = None
            continue
        joined = join_split(p)
        tokens = len([t for t in p.split(' ') if skel(t)])
        if tokens > 1:
            report['joined'].append(f'{s}:{n}  {m}  <-  "{p}"  =>  {joined}')
        if any(t not in ar.split() for t in p.split(' ') if skel(t)):
            report['split'].append(f'{s}:{n}  {m}  =>  {p}')
        result[wid] = joined
        if skel(joined) != skel(m):
            raise SystemExit(f'skeleton check failed {s}:{n} {m} {joined}')

print('words:', len(result), ' NULL:', sum(v is None for v in result.values()))
for k in ('unmatched', 'manual', 'loose', 'joined', 'split'):
    print(f'== {k}: {len(report[k])}')
    for line in report[k][:80]:
        print('  ', line)

if WRITE:
    cols = [r[1] for r in con.execute('PRAGMA table_info(word)')]
    if 'wordar_kemenag' not in cols:
        con.execute('ALTER TABLE word ADD COLUMN wordar_kemenag TEXT')
    con.executemany('UPDATE word SET wordar_kemenag=? WHERE id=?', [(v, k) for k, v in result.items()])
    con.commit()
    print('written')
