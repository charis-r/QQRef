#!/usr/bin/env python3
"""Quick Qur'an Ref (desktop) — a PyQt6 port of the QQRef Android app.

All data comes from quran.db:
    suratinfo, ayah, word   -> surah list, verses, word-by-word
    dict (+ word.rootletters) -> root words (Kata Dasar)
    bookmark                 -> created on first run, holds user bookmarks

Usage:  python3 qqref.py [path/to/quran.db]
"""
import bisect
import html
import math
import os
import re
import sqlite3
import sys
import urllib.parse

from PyQt6.QtCore import QEvent, QPoint, Qt, QTimer, QUrl
from PyQt6.QtGui import QAction, QFont, QFontDatabase, QFontMetrics, QGuiApplication, QKeySequence, QPalette
from PyQt6.QtWidgets import (
    QAbstractItemView, QApplication, QCheckBox, QComboBox, QDialog, QDialogButtonBox, QHBoxLayout,
    QHeaderView, QInputDialog, QLabel, QLineEdit, QMainWindow, QMenu, QMessageBox, QPushButton,
    QSizePolicy, QSpinBox, QSplitter, QTableWidget, QTableWidgetItem, QTabWidget, QTextBrowser, QTreeWidget,
    QTreeWidgetItem, QVBoxLayout, QWidget,
)

HERE = os.path.dirname(os.path.abspath(__file__))
AR_FAMILY = "LPMQ Isep Misbah"
FONT_FILES = [
    os.path.join(HERE, "lpmq.ttf"),
    os.path.join(HERE, "app/src/main/res/font/lpmq.ttf"),
    os.path.join(HERE, "android/app/src/main/res/font/lpmq.ttf"),
]
AR_PT = 20          # verse text
AR_WORD_PT = 20     # word-by-word
AR_INLINE_PT = 12   # Arabic inside Indonesian text (LPMQ is tall; larger sizes spread the lines)
LATIN_PT = 13       # translations and dictionary text
WTR_PT = 11         # word meaning under each word (per kata)
SMALL_PT = 11       # footnotes, references
BASMALAH = "بِسْمِ اللّٰهِ الرَّحْمٰنِ الرَّحِيْمِ"
BASMALAH_TR = "Dengan nama Allah Yang Maha Pengasih lagi Maha Penyayang."

AR_CHARS = "؀-ۿݐ-ݿࢠ-ࣿﭐ-﷿ﹰ-﻿"
AR_RUN = re.compile(rf"[{AR_CHARS}]+(?:[\s‌‍،؛\-–]+[{AR_CHARS}]+)*")
HAS_AR = re.compile(rf"[{AR_CHARS}]")

# Text is always black (light mode) or white (dark mode); kinds differ only by background.
THEMES = {
    False: dict(text="#000000", quran=("#3c8d5a", "#e3f2e7"), hadith=("#c8952e", "#faefd6"),
                poem=("#8a6cbf", "#ece5f6"), mark="#ffe08a", rootlink="#c00000"),
    True: dict(text="#ffffff", quran=("#4caf75", "#1d3527"), hadith=("#d6a54a", "#3a2f1a"),
               poem=("#a58ad6", "#2c2540"), mark="#7a5c00", rootlink="#ff6b6b"),
}


def theme():
    return THEMES[QApplication.palette().color(QPalette.ColorRole.Base).lightness() < 128]


# ---------------------------------------------------------------- helpers
def esc(s):
    return html.escape(s or "", quote=False)


def ar_num(n):
    return str(n).translate(str.maketrans("0123456789", "٠١٢٣٤٥٦٧٨٩"))


def levenshtein(x, y):
    prev = list(range(len(y) + 1))
    for i, cx in enumerate(x, 1):
        cur = [i]
        for j, cy in enumerate(y, 1):
            cur.append(min(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + (cx != cy)))
        prev = cur
    return prev[-1]


def similarity(x, y):
    m = max(len(x), len(y))
    return 1.0 if m == 0 else (m - levenshtein(x, y)) / m


_MARKS = re.compile("[ً-ِْ-ٰٟۖ-ۭـ]")
_HAMZA = str.maketrans({"أ": "ا", "إ": "ا", "آ": "ا", "ٱ": "ا", "ء": "ا", "ؤ": "ا", "ئ": "ا",
                        "ى": "ي", "ی": "ي", "ک": "ك"})


def arabic_key(text):
    """Letters only: no vowel marks, hamza forms -> ا, shadda -> doubled letter, no spaces."""
    out = []
    for ch in _MARKS.sub("", text).translate(_HAMZA):
        if ch == "ّ":
            if out:
                out.append(out[-1])
        elif "ء" <= ch <= "ي":
            out.append(ch)
    return "".join(out)


def quote_key(text):
    """Looser than arabic_key, for matching dict quotes to verse words: shadda ignored, ة = ه."""
    return "".join(ch for ch in _MARKS.sub("", text).translate(_HAMZA).replace("ة", "ه") if "ء" <= ch <= "ي")


# Prefix "Al-", "An-", ... or "Ali '" (Ali 'Imran), and anything that is not a-z.
# "Ali" is a prefix so that "al-imran" finds Ali 'Imran and not Al-Isra'.
_SURAH_NOISE = re.compile(r"^(?:a[a-z]|ali)[-' ]+|[^a-z]")


# ---------------------------------------------------------------- Latin (Indonesian spelling) -> root
# A word as Indonesians spell it (ramadhan, sholat, dzikir) is split into consonant slots, each with
# the Arabic letters it may stand for (first = most likely).  Every root is then scored by an
# edit-style alignment against the slots; lower is better.
LAT_DIGRAPHS = {"kh": "خ", "gh": "غ", "sy": "ش", "sh": "صش", "ts": "ث", "th": "طث",
                "dz": "ذ", "dh": "ضذ", "zh": "ظ"}
LAT_SINGLE = {"b": "ب", "p": "فب", "t": "تط", "j": "ج", "h": "حهخ", "d": "دض", "r": "ر",
              "z": "زذظ", "s": "سصثش", "g": "غج", "f": "ف", "v": "ف", "q": "ق", "k": "كق",
              "l": "ل", "m": "م", "n": "ن", "w": "و", "y": "ي", "c": "ش", "x": "خ",
              "'": "عا", "`": "ع"}
LAT_VOWELS = set("aiueo")
# Two vowels side by side often hide a letter: tauhid (و), malaikat (ي), doa / kiamat (ع, hamza)
LAT_HIATUS = {"au": "و", "aw": "و", "ai": "ي", "ay": "ي", "ia": "يعا", "io": "يعا", "iu": "يعا",
              "ua": "وعا", "ue": "وعا"}
LAT_AFFIX = set("متنساويل")   # letters that often come from the word pattern, not from the root
LAT_WEAK = set("اوي")


def latin_slots(word):
    """Split a Latin word into slots: list of (arabic options, kind).
    kind: 'c' consonant, 'dbl' doubled consonant, 'fin' final -ah/-at (ta marbuta), 'opt' optional."""
    w, out, i = word, [], 0
    if w[:1] in LAT_VOWELS:
        out.append(("اع", "c"))                       # starts with a vowel: alif/hamza or 'ain
    while i < len(w):
        if w[i] in LAT_VOWELS:
            j = i
            while j < len(w) and w[j] in LAT_VOWELS:
                j += 1
            if i > 0 and j - i >= 2:
                out.append((LAT_HIATUS.get(w[i:i + 2], "عا"), "opt"))
            i = j
            continue
        tok = w[i:i + 2] if w[i:i + 2] in LAT_DIGRAPHS else w[i]
        opts = LAT_DIGRAPHS.get(tok) or LAT_SINGLE.get(tok)
        i += len(tok)
        if not opts:
            continue
        kind = "c"
        if w[i:i + len(tok)] == tok:                  # doubled: jannah, tawakkal
            i += len(tok)
            kind = "dbl"
        elif i >= len(w) and tok in ("h", "t") and w[i - 2:i - 1] == "a":
            kind = "fin"
        if not out and tok == "t":
            opts += "و"                               # taqwa, turats: initial t from root waw
        out.append((opts, kind))
    return out


def latin_variants(text):
    """Normalized forms of the input to try: as typed, and without an Arabic article (al-, ash-, ...)."""
    clean = lambda s: re.sub(r"[^a-z'`]", "", s)
    t = text.lower().strip()
    out = [clean(t)]
    if re.match(r"^[ae][a-z]{1,2}[-\s]", t):          # al-quran, ar-rahman, ash-shalat
        out.append(clean(re.split(r"[-\s]", t, 1)[1]))
    elif re.match(r"^[ae]l[a-z']{3,}", t):            # alquran, alhamdu
        out.append(clean(t[2:]))
    return [w for w in out if w]


def latin_cost(slots, letters):
    """Alignment cost of Latin slots against root letters (list of Arabic letters)."""
    n, m, inf = len(slots), len(letters), 1e9
    D = [[inf] * (m + 1) for _ in range(n + 1)]
    D[0][0] = 0.0
    for i in range(n + 1):
        for j in range(m + 1):
            d = D[i][j]
            if d >= inf:
                continue
            if i < n:                                 # word letter not in the root
                opts, kind = slots[i]
                skip = (0.0 if kind == "opt" else 0.2 if kind == "fin"
                        else 0.6 if any(c in LAT_AFFIX for c in opts) else 1.8)
                D[i + 1][j] = min(D[i + 1][j], d + skip)
            if j < m:                                 # root letter missing from the word
                c = letters[j]
                miss = 0.3 if j and letters[j - 1] == c else 0.4 if c in LAT_WEAK else 3.0
                D[i][j + 1] = min(D[i][j + 1], d + miss)
            if i < n and j < m:
                opts, kind = slots[i]
                c = letters[j]
                if c == opts[0]:
                    sub = 0.3 if kind == "fin" and c == "ح" else 0.0
                else:
                    sub = 0.15 if c in opts else 2.5
                D[i + 1][j + 1] = min(D[i + 1][j + 1], d + sub)
                if kind == "dbl" and j + 1 < m and letters[j + 1] == c and c in opts:
                    D[i + 1][j + 2] = min(D[i + 1][j + 2], d + sub)
    return D[n][m]


def wrap_arabic(escaped_text):
    """Wrap Arabic runs inside (already escaped) Latin text with the Arabic font."""
    return AR_RUN.sub(lambda m: f'<span class="arin">{m.group(0)}</span>', escaped_text)


# ---------------------------------------------------------------- data layer
class QuranDB:
    def __init__(self, path):
        self.con = sqlite3.connect(path)
        self.con.execute("""CREATE TABLE IF NOT EXISTS bookmark (
            surahid INTEGER NOT NULL, ayahnumber INTEGER NOT NULL, description TEXT,
            PRIMARY KEY (surahid, ayahnumber))""")
        self.con.commit()
        # Word text: Kemenag spelling (same as ayah.ayahar) when available, Madinah (wordar) otherwise
        cols = [r[1] for r in self.con.execute("PRAGMA table_info(word)")]
        self.war = "COALESCE(wordar_kemenag, wordar)" if "wordar_kemenag" in cols else "wordar"
        self.surahs = [dict(id=r[0], name=r[1], ar=(r[2] or "").strip(), arti=r[3], count=r[4], juz=r[5])
                       for r in self.con.execute(
                "SELECT id, suratname, surattext, suratterjemahan, countayat, juz FROM suratinfo ORDER BY id")]
        roots = [r[0] for r in self.con.execute("SELECT rootletters FROM quranRoots")]
        roots += [r[0] for r in self.con.execute("SELECT DISTINCT rootletters FROM word WHERE rootletters <> ''")]
        roots += [r[0] for r in self.con.execute("SELECT DISTINCT root FROM dict WHERE root IS NOT NULL")]
        self.root_by_key = {arabic_key(r): r for r in roots}
        self.root_by_headword = {}
        for hw, root in self.con.execute("SELECT headword, root FROM dict WHERE root IS NOT NULL"):
            for part in re.split(r"\s+(?:dan|atau)\s+|\s*/\s*", hw):
                k = arabic_key(part)
                self.root_by_headword.setdefault(k, root)
                if k.startswith("ال") and len(k) > 3:
                    self.root_by_headword.setdefault(k[2:], root)
        # for the Latin search: how often each root occurs, and a short meaning
        self.root_freq = dict(self.con.execute(
            "SELECT rootletters, COUNT(*) FROM word WHERE rootletters <> '' GROUP BY rootletters"))
        for r in roots:
            self.root_freq.setdefault(r, 0)
        self.root_gloss = {}
        for root, tr in self.con.execute("SELECT root, id_trans FROM dict WHERE root IS NOT NULL ORDER BY rowid"):
            if tr:
                self.root_gloss.setdefault(root, tr)
        for root, meaning in self.con.execute("SELECT rootletters, generalmeaningindo FROM quranRoots"):
            if root not in self.root_gloss and meaning:
                text = re.sub(r"\s+", " ", re.sub(r"<[^>]*>", " ", meaning)).strip()
                self.root_gloss[root] = text[:70] + ("…" if len(text) > 70 else "")
        self._root_letters = {r: r.split() for r in self.root_freq}

    # -- surah / ayah
    def surah(self, no):
        return self.surahs[no - 1]

    def most_similar_surah(self, name):
        name = name.lower()
        bare = _SURAH_NOISE.sub("", name)
        best, score = None, 0.0
        for s in self.surahs:
            full = s["name"].lower()
            # same comparison as the Android app, plus one without the "Al-"/"An-" prefix and punctuation
            sim = max(similarity(name, full), similarity(bare, _SURAH_NOISE.sub("", full)))
            if sim > score:
                best, score = s, sim
        return best if score >= 0.6 else None

    def ayahs(self, surah_no, numbers=None, with_words=False):
        if numbers is None:
            rows = self.con.execute("SELECT id, surahid, ayahnumber, ayahar, translateindo FROM ayah "
                                    "WHERE surahid=? ORDER BY ayahnumber", (surah_no,)).fetchall()
        else:
            q = ",".join("?" * len(numbers))
            found = {r[2]: r for r in self.con.execute(
                f"SELECT id, surahid, ayahnumber, ayahar, translateindo FROM ayah "
                f"WHERE surahid=? AND ayahnumber IN ({q})", (surah_no, *numbers))}
            rows = [found[n] for n in numbers]
        ayahs = [dict(id=r[0], surah=r[1], no=r[2], ar=r[3], tr=r[4], words=[]) for r in rows]
        if with_words and ayahs:
            by_id = {a["id"]: a for a in ayahs}
            q = ",".join("?" * len(by_id))
            for wid, aid, pos, war, wtr, root in self.con.execute(
                    f"SELECT id, ayahid, position, {self.war}, translateindo, rootletters FROM word "
                    f"WHERE ayahid IN ({q}) ORDER BY ayahid, position", tuple(by_id)):
                by_id[aid]["words"].append(dict(id=wid, ar=war, tr=wtr, root=root))
        return ayahs

    def run_query(self, query, with_words):
        """Port of Quran.loadAyahsList / processSurat:  'surat:ayat[,ayat|a-b]...;...'"""
        result = []
        for part in query.replace(" ", "").lower().split(";"):
            if not part:
                continue
            if ":" not in part:
                raise ValueError(f"Format salah '{part}'. Gunakan surat:ayat, contoh 2:255 atau baqarah:1-5")
            s_str, a_str = part.split(":", 1)
            if s_str[:1].isalpha():
                s = self.most_similar_surah(s_str)
                if s is None:
                    raise ValueError(f"Nama surat {s_str} tidak ditemukan")
            else:
                if not s_str.isdigit() or not 1 <= int(s_str) <= 114:
                    raise ValueError(f"Nomor surat {s_str}. Nomor surat harus antara 1-114")
                s = self.surah(int(s_str))
            numbers = []
            for a in a_str.split(","):
                rng = a.split("-")
                try:
                    if len(rng) > 1:
                        numbers += list(range(int(rng[0]), int(rng[1]) + 1))
                    else:
                        numbers.append(int(a))
                except ValueError:
                    raise ValueError(f"Nomor ayat '{a}' tidak valid")
            bad = [n for n in numbers if not 1 <= n <= s["count"]]
            if bad:
                raise ValueError(f"Surat {s['name']} hanya {s['count']} ayat (ayat {bad[0]} tidak ada)")
            result += self.ayahs(s["id"], numbers, with_words)
        return result

    # -- words / roots
    def word(self, wid):
        r = self.con.execute(f"SELECT id, surahid, ayahnumber, position, {self.war}, translateindo, rootletters "
                             "FROM word WHERE id=?", (wid,)).fetchone()
        return dict(id=r[0], surah=r[1], ayah=r[2], pos=r[3], ar=r[4], tr=r[5], root=r[6]) if r else None

    def resolve_root(self, text):
        trimmed = (text or "").strip()
        if trimmed.startswith("-"):
            return trimmed
        k = arabic_key(trimmed)
        return self.root_by_key.get(k) or self.root_by_headword.get(k)

    def latin_roots(self, text, limit=10):
        """Candidate roots for a word in Indonesian Latin spelling, best first: [(root, score)]."""
        variants = [latin_slots(v) for v in latin_variants(text)]
        variants = [s for s in variants if s]
        if not variants:
            return []
        scored = []
        for root, letters in self._root_letters.items():
            c = min(latin_cost(s, letters) for s in variants)
            c -= 0.15 * math.log10(1 + self.root_freq[root])     # prefer common roots
            if len(letters) < 3:
                c += 0.3                                         # most roots have 3 letters
            scored.append((c, root))
        scored.sort()
        return [(r, c) for c, r in scored[:limit]]

    def ayah_words(self, s, a):
        """Words of one ayah for linking dict quotes: [(id, {spelling keys}, root)], cached."""
        cache = self.__dict__.setdefault("_ayah_words", {})
        if (s, a) not in cache:
            cache[(s, a)] = [(wid, {quote_key(w1), quote_key(w2 or w1)}, root) for wid, w1, w2, root in
                             self.con.execute(f"SELECT id, wordar, {self.war}, rootletters FROM word "
                                              "WHERE surahid=? AND ayahnumber=? ORDER BY position", (s, a))]
        return cache[(s, a)]

    def root_forms(self, root):
        """quote_key spellings of all Qur'an words with this root (both spellings), cached."""
        cache = self.__dict__.setdefault("_root_forms", {})
        if root not in cache:
            cache[root] = {quote_key(w) for r in self.con.execute(
                f"SELECT wordar, {self.war} FROM word WHERE rootletters=?", (root,)) for w in r if w}
        return cache[root]

    def spelling_roots(self):
        """quote_key spelling -> set of roots, over all Qur'an words (both spellings). Built once."""
        if not hasattr(self, "_spelling_roots"):
            d = {}
            for w1, w2, r in self.con.execute(
                    f"SELECT wordar, {self.war}, rootletters FROM word WHERE rootletters IS NOT NULL"):
                for w in {w1, w2}:
                    if w:
                        d.setdefault(quote_key(w), set()).add(r)
            self._spelling_roots = d
        return self._spelling_roots

    def dict_entries(self, root):
        return self.con.execute("SELECT headword, id_trans, body FROM dict WHERE root=? ORDER BY rowid",
                                (root,)).fetchall()

    def all_dict_entries(self):
        if not hasattr(self, "_all_dict_entries"):
            self._all_dict_entries = self.con.execute(
                "SELECT headword, id_trans, body, COALESCE(root, '') FROM dict ORDER BY rowid"
            ).fetchall()
        return self._all_dict_entries

    def word_morphology(self, surah, ayah, pos):
        try:
            return self.con.execute(
                "SELECT seg, form, pos, features FROM morphology "
                "WHERE surahid=? AND ayahnumber=? AND position=? ORDER BY seg",
                (surah, ayah, pos),
            ).fetchall()
        except sqlite3.OperationalError:
            return []

    def old_meaning(self, root):
        r = self.con.execute("SELECT generalmeaningindo FROM quranRoots WHERE rootletters=? LIMIT 1",
                             (root,)).fetchone()
        return r[0] if r and r[0] and r[0] != "null" else None

    def occurrences(self, root):
        return self.con.execute(f"SELECT id, surahid, ayahnumber, position, {self.war}, translateindo FROM word "
                                "WHERE rootletters=? ORDER BY id", (root,)).fetchall()

    # -- bookmarks
    def bookmarks(self):
        return self.con.execute("SELECT surahid, ayahnumber, description FROM bookmark ORDER BY rowid").fetchall()

    def add_bookmark(self, s, a, desc):
        try:
            self.con.execute("INSERT INTO bookmark VALUES (?,?,?)", (s, a, desc))
            self.con.commit()
            return True
        except sqlite3.IntegrityError:
            return False

    def edit_bookmark(self, s, a, desc):
        self.con.execute("UPDATE bookmark SET description=? WHERE surahid=? AND ayahnumber=?", (desc, s, a))
        self.con.commit()

    def delete_bookmark(self, s, a):
        self.con.execute("DELETE FROM bookmark WHERE surahid=? AND ayahnumber=?", (s, a))
        self.con.commit()

    def clear_bookmarks(self):
        self.con.execute("DELETE FROM bookmark")
        self.con.commit()


# ---------------------------------------------------------------- dict body -> HTML
_QURAN_LINE = re.compile(r"^\{(.*)\}[\s.,;:]*$")
_HADITH_LINE = re.compile(r"^\(\((.*)\)\)[\s.,;:]*$")
_POEM_LINE = re.compile(r"^<(.*)>[\s.,;:]*$")
_FOOTNOTE = re.compile(r"^(\d{1,3})\s+(?=[A-Za-z‘'“\"(])")
_QS_REF = re.compile(r"(\(QS\.[^)]*\)?)")
_FN_REF = re.compile(r"(?<=[”\".,;:)a-z])(\d{1,2})(?=[\s,.;:]|$)")
_INLINE_Q = re.compile(r"\{([^{}]+)\}")
_INLINE_H = re.compile(r"\(\(([^()]+)\)\)")
_INLINE_TR = re.compile(r'(</span>[ \t]*)((?:"[^"\n]+"|\u201c[^\u201d\n]+\u201d))')


def _text_html(line):
    t = esc(line)
    t = _INLINE_Q.sub(lambda m: f'<span class="qin">﴿{m.group(1)}﴾</span>', t)
    t = _INLINE_H.sub(lambda m: f'<span class="hin">(({m.group(1)}))</span>', t)
    t = wrap_arabic(t)
    t = _INLINE_TR.sub(r"\1<i>\2</i>", t)
    t = _QS_REF.sub(r'<span class="ref">\1</span>', t)
    return _FN_REF.sub(r"<sup>\1</sup>", t)


_VERSE_REF = re.compile(r"\[(\d+)\]\s*:\s*(\d+)(?:\s*-\s*(\d+))?")


def link_quote(db, root, ar, tr_text):
    """Escaped Arabic quote with words of `root` turned into red links w:<wordid>.
    The verse comes from the reference(s) [s]:a or [s]:a-b in the translation; quote words are
    matched in order to that verse's words. Words that do not match stay plain text."""
    cand = []
    for m in _VERSE_REF.finditer(tr_text or ""):
        s, a = int(m.group(1)), int(m.group(2))
        for x in range(a, min(int(m.group(3) or a), a + 20) + 1):
            cand += db.ayah_words(s, x)
    if not cand or not root:
        return esc(ar)
    color, out, nxt = theme()["rootlink"], [], 0
    for piece in re.split(r"(\s+)", ar):
        k = quote_key(piece)
        hit = None
        if k:
            for i in list(range(nxt, len(cand))) + list(range(nxt)):
                if k in cand[i][1]:
                    hit = i
                    break
        if hit is None:
            out.append(esc(piece))
            continue
        nxt = hit + 1
        wid, _, wroot = cand[hit]
        if wroot == root:
            out.append(f'<a href="w:{wid}" style="color:{color}; text-decoration:none">{esc(piece)}</a>')
        else:
            out.append(esc(piece))
    return "".join(out)


# Root words in hadith and poems (no word table there, so recognised by their letters).
# Letters that patterns and affixes add to a root (سألتمونيها); ف ب ك only as a prefix.
_AUG = set("سالتمونيه")
_AUG_PRE = _AUG | set("فبك")
_AUG_END = _AUG | set("ك")          # suffixes ـك ـكم ـكما ـكن
_SUFFIXES = ("هما", "كما", "هم", "هن", "كم", "كن", "نا", "ها", "وا", "ون", "ين", "ان", "ات", "ه", "ك", "ي", "ا", "ت")
_WEAK = set("اوي")
# Prefixes: optional و/ف, then optional ال, لل, بال, كال, ب, ل, ك or س (e.g. فَلْيَتَبَوَّأْ = ف + ل + يتبوا)
_PREFIXES = tuple(c + p for c in ("", "و", "ف") for p in ("", "ال", "لل", "بال", "كال", "ب", "ل", "ك", "س"))


def _root_letters_fit(key, letters):
    """Root letters appear in order in key and every other letter is an added letter. Weak root
    letters (ا و ي) may swap with each other or drop out (not the first); a doubled root
    letter may be written once (shadda is not in the key)."""
    n = len(letters)

    def go(i, j):
        if j == n:
            return all(c in _AUG_END for c in key[i:])
        r = letters[j]
        added = _AUG_PRE if j == 0 else _AUG
        if j == 1 and letters[0] in "صضطظ" and r != "ط":
            added = added | {"ط"}           # افتعل: ت -> ط after ص ض ط ظ (اصطفى)
        elif j == 1 and letters[0] in "زدذ" and r != "د":
            added = added | {"د"}           # افتعل: ت -> د after ز د ذ (ازدجر)
        for k in range(i, len(key)):
            c = key[k]
            if c == r or (r in _WEAK and c in _WEAK):
                if go(k + 1, j + 1) or (j + 1 < n and letters[j + 1] == r and go(k + 1, j + 2)):
                    return True
            if c not in added:
                break
        # weak letter dropped: not the first, except و (وعد -> تعد, وهب -> هب)
        return r in _WEAK and (j > 0 or r == "و") and go(i, j + 1)
    return go(0, 0)


def root_word_test(db, root):
    """Predicate on quote_key(word): is the word from `root`? Best effort, for hadith and poems.
    1. The spelling (minus a prefix, or then minus a suffix) occurs in the Qur'an: its known root(s) decide.
       This keeps out بين, من, كان, يزال, كادوا ... for roots made of the same letters.
    2. Unknown spelling: the letter rule (_root_letters_fit), if the root has at least one
       letter outside سألتمونيها; roots made only of such letters (ك ا ن, ا ي ن) are too
       easy to "find" in any word, so they get no letter rule.
    Prefix stripping: a bare ب/ل/ك/س is not trusted to make a word "known" (لحنا is not حنا)."""
    letters = root.split()
    strong = any(c not in _AUG for c in letters)
    forms, known = db.root_forms(root), db.spelling_roots()

    def test(k):
        if len(k) < 2:
            return False
        stems = [(p, k[len(p):]) for p in _PREFIXES if k.startswith(p) and len(k) - len(p) >= 2]
        if any(s in forms for _, s in stems):
            return True
        if any(s in known for p, s in stems if p not in ("ب", "ل", "ك", "س")):
            return False
        if any(s[:-len(x)] in forms for _, s in stems for x in _SUFFIXES
               if s.endswith(x) and len(s) - len(x) >= 3):
            return True                                  # كاهنا = كاهن + ا
        return strong and _root_letters_fit(k, letters)
    return test


def mark_root_words(ar, test):
    """Escaped Arabic line with the words that pass `test` coloured (not links)."""
    color = theme()["rootlink"]
    return "".join(f'<span style="color:{color}">{esc(p)}</span>' if test(quote_key(p)) else esc(p)
                   for p in re.split(r"(\s+)", ar))


def _box(kind, ar_lines, tr_lines, linker=None):
    bar, bg = theme()[kind]
    label = {"quran": "Al-Qur'an", "hadith": "Hadits", "poem": "Syair"}[kind]
    align = "center" if kind == "poem" else "right"
    inner = f'<p class="boxlabel">{label}</p>'
    tr_text = " ".join(tr_lines)
    for a in ar_lines:
        ar = linker(kind, a, tr_text) if linker else esc(a)
        inner += f'<p dir="rtl" align="{align}" class="ar{kind}">{ar}</p>'
    for t in tr_lines:
        cls = "trpoem" if kind == "poem" else "trbox"
        inner += f'<p class="{cls}" align="{"center" if kind == "poem" else "left"}">{_text_html(t)}</p>'
    return (f'<table width="100%" cellspacing="0" cellpadding="0" style="margin-top:2px; margin-bottom:2px">'
            f'<tr><td width="4" bgcolor="{bar}"></td>'
            f'<td bgcolor="{bg}" style="padding:6px 10px">{inner}</td></tr></table>')


def body_to_html(body, linker=None):
    lines = [l.strip() for l in (body or "").split("\n")]
    out, box, i = [], None, 0

    def flush():
        nonlocal box
        if box:
            out.append(_box(*box, linker))
            box = None

    while i < len(lines):
        s = lines[i]
        i += 1
        if not s:
            continue
        if s == "{":                                   # verse split over several lines
            buf = []
            while i < len(lines) and not lines[i].endswith("}"):
                buf.append(lines[i]); i += 1
            if i < len(lines):
                buf.append(lines[i].rstrip("}")); i += 1
            s = "{" + " ".join(buf) + "}"
        for kind, pat in (("quran", _QURAN_LINE), ("hadith", _HADITH_LINE), ("poem", _POEM_LINE)):
            m = pat.match(s)
            if m:
                if box and box[0] == kind and not box[2]:
                    box[1].append(m.group(1))         # consecutive Arabic lines of the same quote
                else:
                    flush()
                    box = [kind, [m.group(1)], []]
                break
        else:
            if box and box[0] in ("quran", "hadith") and s[:1] in "“\"":
                box[2].append(s)                        # translation of the verse / hadith
                continue
            if box and box[0] == "poem":
                if not box[2] and (s == "*" or not re.sub(rf"[{AR_CHARS}\s*.,]", "", s)):
                    if s != "*":
                        box[1].append(s)                # poem continues without <> markers
                    continue
                if not box[2] and not HAS_AR.search(s) and len(s) < 400:
                    box[2].append(s)                    # poem translation
                    continue
            flush()
            m = _FOOTNOTE.match(s)
            if m:
                out.append(f'<p class="fn" dir="ltr" align="left"><sup>{m.group(1)}</sup> {_text_html(s[m.end():])}</p>')
            else:
                out.append(f'<p class="txt" dir="ltr" align="left">{_text_html(s)}</p>')
    flush()
    return "\n".join(out)


PARTICLE_CATEGORIES = {
    "-1": {
        "code": "-1",
        "label": "Seruan:",
        "arabic": "أَيُّهَا / أَيَّتُهَا",
        "headword": "Wahai / Hai (Seruan)",
        "grammar_type": "Kata Panggil / Seruan (Nida': أَيُّهَا / أَيَّتُهَا)",
        "explanation": "Partikel tata bahasa seruan untuk memanggil atau menyeru seseorang / kelompok (contoh: أَيُّهَا = wahai, أَيَّتُهَا = wahai).",
    },
    "-2": {
        "code": "-2",
        "label": "Kata Ganti:",
        "arabic": "إِيَّاكَ / إِيَّاهُ",
        "headword": "Hanya Kepada (Dia / Kamu / Kami)",
        "grammar_type": "Kata Ganti Objek Mandiri (Dhamir Munfasil: إِيَّاكَ / إِيَّاهُ)",
        "explanation": "Kata ganti penegas objek khusus (contoh: إِيَّاكَ = hanya kepada-Mu, إِيَّاهُ = hanya kepada-Nya, إِيَّاكُمْ = hanya kepada kamu).",
    },
    "-3": {
        "code": "-3",
        "label": "Kata Tanya:",
        "arabic": "أَىُّ / بِأَىِّ",
        "headword": "Manakah / Yang Mana / Apakah",
        "grammar_type": "Kata Tanya (Isim Istifham: أَىُّ / بِأَىِّ)",
        "explanation": "Kata tanya atau kata penjelas pilihan (contoh: أَىُّ = yang manakah / siapakah, بِأَىِّ = dengan yang manakah).",
    },
    "-6": {
        "code": "-6",
        "label": "Pembuka Surah:",
        "arabic": "الٓمٓ",
        "headword": "Alif Lam Mim (Huruf Pembuka Surah)",
        "grammar_type": "Huruf Terpotong / Pembuka Surah (Fawatih as-Suwar: الٓمٓ)",
        "explanation": "Huruf-huruf terpotong di awal sebagian surah Al-Qur'an (Mutashabihat) yang rahasia maknanya diserahkan kepada Allah SWT.",
    },
    "-7": {
        "code": "-7",
        "label": "Seruan:",
        "arabic": "يَٰٓأَيُّهَا",
        "headword": "Wahai / Hai Orang-Orang Yang...",
        "grammar_type": "Kata Seruan Kombinasi (Harf Nida' Ya + Ayyuha: يَٰٓأَيُّهَا)",
        "explanation": "Kombinasi partikel seruan Ya + Ayyuha untuk panggilan kehormatan/perhatian (contoh: يَٰٓأَيُّهَا = Wahai orang-orang yang...).",
    },
}


def get_particle_category(code):
    return PARTICLE_CATEGORIES.get((code or "").strip())


def particle_html(cat):
    return (
        f'<p class="headword" dir="ltr" align="left">{esc(cat["headword"])}</p>'
        f'<p class="idtrans">{esc(cat["grammar_type"])}</p>'
        f'<p class="txt">{esc(cat["explanation"])}</p>'
    )


_MORPH_POS = {"N": "Isim", "V": "Fi'il", "P": "Harf"}
_MORPH_WAZAN = {
    "1": "Wazan I (فَعَلَ)", "2": "Wazan II (فَعَّلَ)", "3": "Wazan III (فَاعَلَ)",
    "4": "Wazan IV (أَفْعَلَ)", "5": "Wazan V (تَفَعَّلَ)", "6": "Wazan VI (تَفَاعَلَ)",
    "7": "Wazan VII (انْفَعَلَ)", "8": "Wazan VIII (افْتَعَلَ)", "9": "Wazan IX (افْعَلَّ)",
    "10": "Wazan X (اسْتَفْعَلَ)", "11": "Wazan XI", "12": "Wazan XII",
}
_MORPH_TAGS = {
    "PREF": "Awalan", "SUFF": "Akhiran",
    "PERF": "Fi'il Madhi", "IMPF": "Fi'il Mudhari'", "IMPV": "Fi'il Amr",
    "PASS": "Majhul (Pasif)", "ACT_PCPL": "Isim Fa'il", "PASS_PCPL": "Isim Maf'ul",
    "NOM": "Marfu'", "ACC": "Manshub", "GEN": "Majrur", "INDEF": "Nakirah",
    "PN": "Isim 'Alam (Nama)", "PRON": "Dhamir", "REL": "Isim Maushul",
    "DEM": "Isim Isyarah", "ADJ": "Sifat", "DET": "Al-Ta'rif (ال)",
    "CONJ": "Huruf 'Athaf", "NEG": "Nafi", "INTG": "Istifham",
    "COND": "Syarth", "EMPH": "Taukid", "VOC": "Nida'", "REM": "Isti'naf",
    "RES": "Hashr", "CERT": "Tahqiq", "FUT": "Istiqbal", "PRO": "Nahi",
    "T": "Zharaf Zaman", "LOC": "Zharaf Makan", "P": "Harf Jar",
    "M": "Muzakkar", "F": "Muannats", "MS": "Mufrad Muzakkar", "FS": "Mufrad Muannats",
    "MD": "Mutsanna Muzakkar", "FD": "Mutsanna Muannats", "MP": "Jama' Muzakkar", "FP": "Jama' Muannats",
    "1S": "Orang ke-1 Tunggal", "1P": "Orang ke-1 Jamak",
    "2MS": "Orang ke-2 Tunggal Muzakkar", "2FS": "Orang ke-2 Tunggal Muannats",
    "2D": "Orang ke-2 Mutsanna", "2MP": "Orang ke-2 Jamak Muzakkar", "2FP": "Orang ke-2 Jamak Muannats",
    "3MS": "Orang ke-3 Tunggal Muzakkar", "3FS": "Orang ke-3 Tunggal Muannats",
    "3MD": "Orang ke-3 Mutsanna Muzakkar", "3FD": "Orang ke-3 Mutsanna Muannats", "3D": "Orang ke-3 Mutsanna",
    "3MP": "Orang ke-3 Jamak Muzakkar", "3FP": "Orang ke-3 Jamak Muannats",
}
_MORPH_MOOD = {"IND": "Marfu'", "SUBJ": "Manshub", "JUS": "Majzum"}


def _describe_morph_features(pos, features):
    labels = []
    lemma = None
    for tok in (features or "").split("|"):
        if not tok or tok.startswith("ROOT:") or tok.startswith("FAM"):
            continue
        if tok.startswith("LEM:"):
            lemma = tok[4:]
        elif tok.startswith("VF:"):
            labels.append(_MORPH_WAZAN.get(tok[3:], f"Wazan {tok[3:]}"))
        elif tok.startswith("MOOD:"):
            m = _MORPH_MOOD.get(tok[5:])
            if m:
                labels.append(m)
        elif tok in _MORPH_TAGS:
            if tok == "P" and pos != "P":
                continue
            labels.append(_MORPH_TAGS[tok])
    if lemma:
        labels.append(f'Lema: <span class="arin">{esc(lemma)}</span>')
    return " · ".join(labels)


def morphology_html(segments):
    """Compact Sharaf & Nahwu breakdown box for a single word."""
    if not segments:
        return ""
    t = theme()
    pos_colors = {"N": t["quran"][0], "V": t["hadith"][0], "P": t["poem"][0]}
    bar, bg = t["quran"]
    rows = []
    for _seg, form, pos, feats in segments:
        pos_label = _MORPH_POS.get(pos, pos)
        color = pos_colors.get(pos, bar)
        desc = _describe_morph_features(pos, feats)
        rows.append(
            f'<tr>'
            f'<td style="padding:2px 6px 2px 0; white-space:nowrap;" align="right" dir="rtl">'
            f'<span style="font-family:\'{AR_FAMILY}\'; font-size:{AR_INLINE_PT + 3}pt; color:{color};">{esc(form)}</span></td>'
            f'<td style="padding:2px 6px; white-space:nowrap;">'
            f'<span style="background-color:{color}; color:#ffffff; font-family:sans-serif; font-size:{SMALL_PT - 1}pt; font-weight:bold;">&nbsp;{esc(pos_label)}&nbsp;</span></td>'
            f'<td style="padding:2px 0;" dir="ltr" align="left"><span style="font-size:{SMALL_PT}pt;">{desc}</span></td>'
            f'</tr>'
        )
    return (
        f'<table width="100%" cellspacing="0" cellpadding="0" style="margin-bottom:8px;">'
        f'<tr><td width="4" style="background-color:{bar};"></td>'
        f'<td style="background-color:{bg}; padding:5px 8px;">'
        f'<p class="boxlabel" dir="ltr" align="left">Analisis Kata (Sharaf &amp; Nahwu)</p>'
        f'<table cellspacing="0" cellpadding="0">{"".join(rows)}</table>'
        f'</td></tr></table>'
    )


def entries_html(entries, root=None, db=None, with_glosses=False):
    cat = get_particle_category(root)
    if cat:
        return particle_html(cat)
    if not entries:
        if db and root:
            old = db.old_meaning(root)
            if old:
                src = (f'<p class="src">Belum ada entri kamus untuk akar <b>{esc(root)}</b>. '
                       f'Arti umum (data lama):</p>') if not with_glosses else ""
                return f'{src}<div class="txt">{old}</div>'
        msg = f"Belum ada entri kamus untuk akar <b>{esc(root)}</b>." if root else "Belum ada entri kamus."
        return f'<p class="txt"><i>{msg}</i></p>'
    parts, linker = [], None
    if db and root:
        test = root_word_test(db, root)
        linker = lambda kind, ar, tr: link_quote(db, root, ar, tr) if kind == "quran" else mark_root_words(ar, test)
    if with_glosses and len(entries) > 1:
        glosses = " · ".join(esc(trans) for _, trans, _ in entries if trans)
        if glosses:
            parts.append(f'<p class="idtrans">{glosses}</p><hr/>')
    for n, (hw, trans, body) in enumerate(entries):
        if n:
            parts.append("<hr/>")
        parts.append(f'<p dir="rtl" align="right"><span class="headword">{esc(hw)}</span></p>'
                     f'<p class="idtrans">{esc(trans)}</p>')
        parts.append(body_to_html(body, linker))
    return "\n".join(parts)


def full_dict_html(entries):
    """Full continuous HTML page for ALL dictionary entries in Reading Mode."""
    parts = []
    last_root = ""
    for n, (hw, trans, body, root) in enumerate(entries):
        if root and root != last_root:
            if n:
                parts.append("<hr/>")
            parts.append(f'<p class="rootheader" align="center"><span class="rootbadge">&nbsp;Akar: {esc(root)}&nbsp;</span></p>')
            last_root = root
        elif n:
            parts.append("<hr/>")
        parts.append(f'<a name="entry-{n}"></a>')
        parts.append(f'<p dir="rtl" align="right"><span class="headword">{esc(hw)}</span></p>'
                     f'<p class="idtrans">{esc(trans)}</p>')
        parts.append(body_to_html(body, None))
    return "\n".join(parts)


def dict_css():
    t = theme()
    return f"""
p, td, span, a, sup {{ color:{t['text']}; font-family:Georgia, 'Times New Roman', serif; }}
p.rootheader {{ margin-top:12px; margin-bottom:4px; }}
span.rootbadge {{ background-color:{t['quran'][0]}; color:#ffffff; font-family:sans-serif; font-weight:bold; font-size:{SMALL_PT}pt; }}
p.txt {{ font-size:{LATIN_PT}pt; margin-top:0px; margin-bottom:0px; line-height:16px; }}
p.src {{ font-size:{SMALL_PT}pt; font-style:italic; opacity:0.7; margin-bottom:6px; }}
p.fn {{ font-size:{SMALL_PT}pt; margin-top:2px; margin-bottom:2px; line-height:20px; }}
p.boxlabel {{ font-size:{SMALL_PT - 1}pt; font-family:sans-serif; font-weight:bold; margin:0px; }}
p.arquran, p.arhadith, p.arpoem {{ font-family:'{AR_FAMILY}'; font-size:{AR_PT - 2}pt; margin-top:2px; margin-bottom:2px; }}
p.trbox {{ font-size:{LATIN_PT}pt; font-style:italic; margin-top:4px; margin-bottom:2px; line-height:22px; }}
p.trpoem {{ font-size:{LATIN_PT}pt; font-style:italic; margin-top:4px; margin-bottom:2px; line-height:22px; }}
span.ref {{ font-size:{SMALL_PT}pt; font-weight:bold; }}
span.arin {{ font-family:'{AR_FAMILY}'; font-size:{AR_INLINE_PT}pt; }}
span.qin {{ font-family:'{AR_FAMILY}'; font-size:{AR_INLINE_PT}pt; background-color:{t['quran'][1]}; }}
span.hin {{ font-family:'{AR_FAMILY}'; font-size:{AR_INLINE_PT}pt; background-color:{t['hadith'][1]}; }}
span.headword {{ font-family:'{AR_FAMILY}'; font-size:{AR_PT + 4}pt; }}
p.idtrans {{ font-weight:bold; font-size:{LATIN_PT + 2}pt; margin-top:0px; margin-bottom:8px; }}
"""


def verse_css():
    t = theme()
    return f"""
p, td, span , a {{ color:{t['text']}; }}
a {{ text-decoration:none; }}
a.label {{ font-weight:bold; font-size:{SMALL_PT}pt; }}
p.ar {{ font-family:'{AR_FAMILY}'; font-size:{AR_PT}pt; margin-top:4px; margin-bottom:4px; }}
p.tr {{ font-size:{LATIN_PT}pt; margin-top:2px; margin-bottom:14px; }}
span.war {{ font-family:'{AR_FAMILY}'; font-size:{AR_WORD_PT}pt; }}
span.wtr {{ font-size:{WTR_PT}pt; }}
"""

def body_css():
    t = theme()
    return f"""
   QTextBrowser {{ background-color: rgba(00, 60, 0, 40);}}
    """

def table_css():
    t = theme()
    return f"""
   QTableWidget {{
                    background-color: rgba(0, 50, 0, 40);
                    alternate-background-color: rgba(0, 60, 0, 40);
                }}
    """


# ---------------------------------------------------------------- verse view
class VerseView(QTextBrowser):
    """Shows a list of ayahs (whole or word-by-word). Links: ayah:s:a, w:<wordid>."""

    def __init__(self, main, show_labels=True):
        super().__init__()
        self.main = main
        self.show_labels = show_labels
        self.setStyleSheet(body_css())
        self.setOpenLinks(False)
        self.anchorClicked.connect(self._on_link)
        self.ayah_list, self.by_word, self.highlight = [], False, None
        self._anchor_pos, self._anchor_ayah = [], []
        self._last_width = 0
        self._resize_timer = QTimer(self, singleShot=True, interval=250, timeout=self._rewrap)
        self.f_ar = QFontMetrics(QFont(AR_FAMILY, AR_WORD_PT))
        self.f_tr = QFontMetrics(QFont(self.font().family(), WTR_PT))

    def show_ayahs(self, ayahs, by_word, highlight=None, scroll_to=None):
        self.ayah_list, self.by_word, self.highlight = ayahs, by_word, highlight
        self._render()
        if scroll_to is not None:
            self.scroll_to(*scroll_to)

    def _label(self, a):
        if a["surah"] == 0:
            return f'<a name="a0_0"> </a>'
        name = self.main.db.surah(a["surah"])["name"]
        return (f'<a class="label" name="a{a["surah"]}_{a["no"]}" href="ayah:{a["surah"]}:{a["no"]}">'
                f'{esc(name)}({a["surah"]}):{a["no"]}</a>')

    def _word_rows(self, words, num_suffix):
        avail = max(200, self.viewport().width() - 40)
        cells, row, used = [], [], 0
        for n, w in enumerate(words):
            ar = w["ar"] + (num_suffix if n == len(words) - 1 else "")
            width = max(self.f_ar.horizontalAdvance(ar), min(self.f_tr.horizontalAdvance(w["tr"] or ""), 180)) + 18
            if row and used + width > avail:
                cells.append(row); row, used = [], 0
            row.append((w, ar, width)); used += width
        if row:
            cells.append(row)
        html_rows = []
        for row in cells:
            tds = []
            for w, ar, width in reversed(row):         # right-to-left
                mark = f' bgcolor="{theme()["mark"]}"' if w["id"] == self.highlight else ""
                href = f'w:{w["id"]}' if w["id"] else "#"
                tds.append(f'<td align="center" valign="top" width="{width}"{mark}><a href="{href}">'
                           f'<span class="war">{esc(ar)}</span><br/>'
                           f'<span class="wtr">{esc(w["tr"])}</span></a></td>')
            html_rows.append(f'<table align="right" cellspacing="0" cellpadding="3"><tr>{"".join(tds)}</tr></table>')
        return "".join(html_rows)

    def _render(self):
        parts = []
        for a in self.ayah_list:
            num = f'({ar_num(a["no"])})' if a["no"] > 0 else ""
            if self.show_labels or a["surah"]:
                parts.append(f"<p>{self._label(a)}</p>")
            if self.by_word and a["words"]:
                parts.append(self._word_rows(a["words"], num))
                parts.append('<p style="margin:0px"> </p>')
            else:
                parts.append(f'<p class="ar" dir="rtl" align="right">{esc(a["ar"])}{num}</p>')
            parts.append(f'<p class="tr">{esc(a["tr"])}</p>')
        self._last_width = self.viewport().width()
        self.document().setDefaultStyleSheet(verse_css())
        self.setHtml("".join(parts))
        self._index_anchors()

    def _index_anchors(self):
        self._anchor_pos, self._anchor_ayah = [], []
        block = self.document().begin()
        while block.isValid():
            it = block.begin()
            while not it.atEnd():
                frag = it.fragment()
                for name in frag.charFormat().anchorNames():
                    m = re.match(r"a(\d+)_(\d+)$", name)
                    if m:
                        self._anchor_pos.append(frag.position())
                        self._anchor_ayah.append((int(m.group(1)), int(m.group(2))))
                it += 1
            block = block.next()

    def ayah_at(self, viewport_pos):
        pos = self.cursorForPosition(viewport_pos).position()
        i = bisect.bisect_right(self._anchor_pos, pos) - 1
        return self._anchor_ayah[i] if i >= 0 else None

    def top_ayah(self):
        return self.ayah_at(QPoint(10, 10))

    def scroll_to(self, s, a):
        self.scrollToAnchor(f"a{s}_{a}")

    def resizeEvent(self, e):
        super().resizeEvent(e)
        if self.by_word and abs(self.viewport().width() - self._last_width) > 30:
            self._resize_timer.start()

    def restyle(self):
        if self.ayah_list:
            self._rewrap()

    def _rewrap(self):
        top = self.top_ayah()
        self._render()
        if top:
            self.scroll_to(*top)

    def _on_link(self, url: QUrl):
        link = url.toString()
        if link.startswith("w:"):
            self.main.show_root_dialog(int(link[2:]))
        elif link.startswith("ayah:") and self.show_labels:
            _, s, a = link.split(":")
            self.main.open_surah(int(s), int(a))

    def contextMenuEvent(self, e):
        menu = self.createStandardContextMenu(e.pos())
        found = self.ayah_at(e.pos())
        if found and found[0] > 0:
            s, a = found
            menu.insertSeparator(menu.actions()[0] if menu.actions() else None)
            act_bm = QAction(f"Tambah bookmark {s}:{a}", menu)
            act_bm.triggered.connect(lambda: self.main.add_bookmark_dialog(s, a))
            act_cp = QAction(f"Salin ayat {s}:{a}", menu)
            act_cp.triggered.connect(lambda: self.main.copy_ayah(s, a))
            first = menu.actions()[0]
            menu.insertAction(first, act_cp)
            menu.insertAction(first, act_bm)
        menu.exec(e.globalPos())


class DictBrowser(QTextBrowser):
    """Dictionary view; keeps a content builder so it can re-render when the theme changes."""

    def __init__(self):
        super().__init__()
        self.setOpenLinks(False)
        self._build = None
        self.on_word = None                 # callback(word_id) for the red root-word links
        self.anchorClicked.connect(self._on_link)

    def _on_link(self, url: QUrl):
        link = url.toString()
        if link.startswith("w:") and self.on_word:
            self.on_word(int(link[2:]))

    def set_content(self, build):
        self._build = build
        self.restyle()

    def restyle(self):
        if self._build:
            pos = self.verticalScrollBar().value()
            self.document().setDefaultStyleSheet(dict_css())
            self.setHtml(self._build())
            self.verticalScrollBar().setValue(pos)


def dict_browser():
    return DictBrowser()


# ---------------------------------------------------------------- tabs
class SurahListTab(QWidget):
    def __init__(self, main):
        super().__init__()
        self.main = main
        lay = QVBoxLayout(self)
        top = QHBoxLayout()
        self.ed_no = QLineEdit(placeholderText="No. surat")
        self.ed_no.setMaximumWidth(90)
        self.ed_name = QLineEdit(placeholderText="Nama surat (boleh tidak persis)")
        btn = QPushButton("Buka")
        for w in (QLabel("Nomor:"), self.ed_no, QLabel("Nama:"), self.ed_name, btn):
            top.addWidget(w)
        lay.addLayout(top)
        self.table = QTableWidget(len(main.db.surahs), 5)
        self.table.setAlternatingRowColors(True)
        self.table.setStyleSheet(table_css())
        self.table.setHorizontalHeaderLabels(["No", "Nama", "Arti", "Ayat", "Juz"])
        self.table.verticalHeader().hide()
        self.table.setEditTriggers(QAbstractItemView.EditTrigger.NoEditTriggers)
        self.table.setSelectionBehavior(QAbstractItemView.SelectionBehavior.SelectRows)
        self.table.setSelectionMode(QAbstractItemView.SelectionMode.SingleSelection)
        for r, s in enumerate(main.db.surahs):
            for c, v in enumerate([s["id"], f'{s["name"]}   {s["ar"]}', s["arti"], s["count"], s["juz"]]):
                it = QTableWidgetItem(str(v))
                if c == 1:
                    it.setFont(QFont(AR_FAMILY, 13))
                self.table.setItem(r, c, it)
        self.table.horizontalHeader().setSectionResizeMode(1, QHeaderView.ResizeMode.Stretch)
        self.table.horizontalHeader().setSectionResizeMode(2, QHeaderView.ResizeMode.Stretch)
        self.table.resizeRowsToContents()
        lay.addWidget(self.table)
        self.table.cellDoubleClicked.connect(lambda r, _: main.open_surah(r + 1, 1))
        self.table.cellClicked.connect(lambda r, _: self._sync(r + 1))
        self.ed_no.returnPressed.connect(self.by_number)
        self.ed_name.returnPressed.connect(self.by_name)
        btn.clicked.connect(lambda: self.by_name() if self.ed_name.hasFocus() or
                            (self.ed_name.text() and not self.ed_no.text()) else self.by_number())

    def _sync(self, no):
        s = self.main.db.surah(no)
        self.ed_no.setText(str(no))
        self.ed_name.setText(s["name"])
        self.table.selectRow(no - 1)

    def by_number(self):
        t = self.ed_no.text().strip()
        if not t.isdigit() or not 1 <= int(t) <= 114:
            self.main.error(f"Nomor surat {t}. Nomor surat harus antara 1-114")
            return
        self._sync(int(t))
        self.main.open_surah(int(t), 1)

    def by_name(self):
        s = self.main.db.most_similar_surah(self.ed_name.text().strip())
        if not s:
            self.main.error(f"Nama surat {self.ed_name.text()} tidak ditemukan")
            return
        self._sync(s["id"])
        self.main.open_surah(s["id"], 1)


class SurahTab(QWidget):
    def __init__(self, main):
        super().__init__()
        self.main = main
        self.surah_no = 1
        lay = QVBoxLayout(self)
        top = QHBoxLayout()
        self.cb = QComboBox()
        for s in main.db.surahs:
            self.cb.addItem(f'{s["id"]}. {s["name"]} ({s["arti"]})')
        self.spin = QSpinBox(minimum=1, maximum=7)
        btn = QPushButton("Ke ayat")
        self.chk = QCheckBox("Per kata")
        for w in (QLabel("Surat:"), self.cb, QLabel("Ayat:"), self.spin, btn, self.chk):
            top.addWidget(w)
        top.addStretch()
        lay.addLayout(top)
        self.view = VerseView(main, show_labels=False)
        lay.addWidget(self.view)
        self.cb.activated.connect(lambda i: self.show_surah(i + 1, 1))
        btn.clicked.connect(lambda: self.view.scroll_to(self.surah_no, self.spin.value()))
        self.spin.editingFinished.connect(lambda: self.view.scroll_to(self.surah_no, self.spin.value()))
        self.chk.toggled.connect(self._toggle)

    def show_surah(self, no, ayah=1, highlight=None):
        self.surah_no = no
        s = self.main.db.surah(no)
        self.cb.setCurrentIndex(no - 1)
        self.spin.setMaximum(s["count"])
        self.spin.setValue(max(1, ayah))
        ayahs = self.main.db.ayahs(no, with_words=self.chk.isChecked())
        if no not in (1, 9):
            ayahs.insert(0, dict(id=0, surah=0, no=0, ar=BASMALAH, tr=BASMALAH_TR,
                                 words=[dict(id=0, ar=BASMALAH, tr="", root="")]))
        self.view.show_ayahs(ayahs, self.chk.isChecked(), highlight,
                             scroll_to=(no, ayah) if ayah > 1 else None)

    def _toggle(self):
        top = self.view.top_ayah()
        ayah = top[1] if top and top[0] == self.surah_no else 1
        self.show_surah(self.surah_no, ayah, self.view.highlight)


class QueryTab(QWidget):
    def __init__(self, main):
        super().__init__()
        self.main = main
        lay = QVBoxLayout(self)
        top = QHBoxLayout()
        self.ed = QLineEdit(placeholderText="contoh: 2:255;3:1-5,7;yasin:1-12")
        btn = QPushButton("Tampilkan")
        self.chk = QCheckBox("Per kata")
        for w in (QLabel("Ayat:"), self.ed, btn, self.chk):
            top.addWidget(w)
        lay.addLayout(top)
        self.view = VerseView(main, show_labels=True)
        lay.addWidget(self.view)
        lay.addWidget(QLabel("Klik label ayat untuk membuka suratnya. Klik kanan untuk salin/bookmark."))
        self.ed.returnPressed.connect(self.run)
        btn.clicked.connect(self.run)
        self.chk.toggled.connect(self._toggle)

    def run(self, keep=None):
        try:
            ayahs = self.main.db.run_query(self.ed.text(), self.chk.isChecked())
        except ValueError as ex:
            self.main.error(f"Query Error. {ex}")
            return
        self.view.show_ayahs(ayahs, self.chk.isChecked(), scroll_to=keep)

    def _toggle(self):
        if self.ed.text().strip():
            self.run(keep=self.view.top_ayah())


class BookmarkTab(QWidget):
    def __init__(self, main):
        super().__init__()
        self.main = main
        lay = QVBoxLayout(self)
        self.tree = QTreeWidget()
        self.tree.setHeaderHidden(True)
        self.tree.setWordWrap(True)
        self.tree.setContextMenuPolicy(Qt.ContextMenuPolicy.CustomContextMenu)
        lay.addWidget(self.tree)
        bottom = QHBoxLayout()
        bottom.addWidget(QLabel("Klik dua kali untuk membuka. Klik kanan untuk ubah/hapus."))
        bottom.addStretch()
        btn_clear = QPushButton("Hapus semua")
        bottom.addWidget(btn_clear)
        lay.addLayout(bottom)
        btn_clear.clicked.connect(self.clear_all)
        self.tree.itemDoubleClicked.connect(self._open)
        self.tree.customContextMenuRequested.connect(self._menu)
        self.refresh()

    def refresh(self):
        self.tree.clear()
        db = self.main.db
        for s, a, desc in db.bookmarks():
            ayah = db.ayahs(s, [a])[0]
            top = QTreeWidgetItem([f'{desc} → {db.surah(s)["name"]}({s}):{a}'])
            top.setData(0, Qt.ItemDataRole.UserRole, (s, a))
            f = top.font(0); f.setBold(True); top.setFont(0, f)
            ar = QTreeWidgetItem([f'{ayah["ar"]}({ar_num(a)})'])
            ar.setFont(0, QFont(AR_FAMILY, 18))
            ar.setTextAlignment(0, Qt.AlignmentFlag.AlignRight)
            tr = QTreeWidgetItem([ayah["tr"]])
            tr.setFont(0, QFont(self.font().family(), LATIN_PT))
            for child in (ar, tr):
                child.setData(0, Qt.ItemDataRole.UserRole, (s, a))
                top.addChild(child)
            self.tree.addTopLevelItem(top)

    def _open(self, item):
        s, a = item.data(0, Qt.ItemDataRole.UserRole)
        self.main.open_surah(s, a)

    def _menu(self, pos):
        item = self.tree.itemAt(pos)
        if not item:
            return
        s, a = item.data(0, Qt.ItemDataRole.UserRole)
        menu = QMenu(self)
        act_open = menu.addAction("Buka")
        act_edit = menu.addAction("Ubah keterangan")
        act_del = menu.addAction("Hapus bookmark")
        act = menu.exec(self.tree.viewport().mapToGlobal(pos))
        if act == act_open:
            self.main.open_surah(s, a)
        elif act == act_edit:
            old = next((d for bs, ba, d in self.main.db.bookmarks() if (bs, ba) == (s, a)), "")
            desc, ok = QInputDialog.getText(self, "Ubah bookmark", f"Keterangan untuk {s}:{a}", text=old)
            if ok:
                self.main.db.edit_bookmark(s, a, desc)
                self.refresh()
                self.main.status("Bookmark diubah")
        elif act == act_del:
            self.main.db.delete_bookmark(s, a)
            self.refresh()
            self.main.status(f"Bookmark {s}:{a} dihapus")

    def clear_all(self):
        if QMessageBox.question(self, "Hapus bookmark", "Anda yakin hapus semua bookmarks?") \
                == QMessageBox.StandardButton.Yes:
            self.main.db.clear_bookmarks()
            self.refresh()
            self.main.status("Bookmarks dihapus")


class RootTab(QWidget):
    def __init__(self, main):
        super().__init__()
        self.main = main
        lay = QVBoxLayout(self)
        top = QHBoxLayout()
        self.ed = QLineEdit("ا د م")
        self.ed.setFont(QFont(AR_FAMILY, 16))
        self.ed.setPlaceholderText("akar kata (mis. ر ح م), kata kamus (mis. أَبَى), atau kata Latin (mis. ramadhan)")
        btn = QPushButton("Cari")
        self.btn_read_mode = QPushButton("Mode Baca")
        self.btn_read_mode.setCheckable(True)
        for w in (QLabel("Kata dasar:"), self.ed, btn, self.btn_read_mode):
            top.addWidget(w)
        lay.addLayout(top)
        lay.setSpacing(2)
        self.header = QLabel()
        self.header.setFont(QFont(AR_FAMILY, 14))
        self.header.setContentsMargins(4, 0, 0, 0)
        self.header.setSizePolicy(QSizePolicy.Policy.Preferred, QSizePolicy.Policy.Fixed)
        lay.addWidget(self.header)
        # candidate roots for a Latin word (hidden for Arabic input)
        self.cand = QWidget()
        cl = QVBoxLayout(self.cand)
        cl.setContentsMargins(0, 0, 0, 0)
        self.cand_label = QLabel()
        cl.addWidget(self.cand_label)
        self.cand_table = QTableWidget(0, 3)
        self.cand_table.setHorizontalHeaderLabels(["Akar", "Arti", "Jumlah"])
        self.cand_table.verticalHeader().hide()
        self.cand_table.setEditTriggers(QAbstractItemView.EditTrigger.NoEditTriggers)
        self.cand_table.setSelectionBehavior(QAbstractItemView.SelectionBehavior.SelectRows)
        self.cand_table.setSelectionMode(QAbstractItemView.SelectionMode.SingleSelection)
        self.cand_table.horizontalHeader().setSectionResizeMode(1, QHeaderView.ResizeMode.Stretch)
        cl.addWidget(self.cand_table)
        self.cand.hide()
        self.cand_table.itemSelectionChanged.connect(self._pick_candidate)
        outer = QSplitter(Qt.Orientation.Horizontal)
        outer.addWidget(self.cand)
        split = QSplitter(Qt.Orientation.Vertical)
        self.browser = dict_browser()
        self.browser.on_word = main.open_word
        split.addWidget(self.browser)
        occ = QWidget()
        self.occ = occ
        ol = QVBoxLayout(occ)
        ol.setContentsMargins(0, 0, 0, 0)
        self.count = QLabel()
        ol.addWidget(self.count)
        self.table = QTableWidget(0, 3)
        self.table.setHorizontalHeaderLabels(["Lokasi", "Kata", "Arti"])
        self.table.verticalHeader().hide()
        self.table.setEditTriggers(QAbstractItemView.EditTrigger.NoEditTriggers)
        self.table.setSelectionBehavior(QAbstractItemView.SelectionBehavior.SelectRows)
        self.table.horizontalHeader().setSectionResizeMode(2, QHeaderView.ResizeMode.Stretch)
        ol.addWidget(self.table)
        ol.addWidget(QLabel("Klik dua kali untuk membuka ayat (kata yang dicari disorot)."))
        split.addWidget(occ)
        split.setSizes([500, 300])
        outer.addWidget(split)
        outer.setStretchFactor(1, 1)
        outer.setSizes([320, 680])
        lay.addWidget(outer)
        self.ed.returnPressed.connect(self.search)
        btn.clicked.connect(self.search)
        self.btn_read_mode.toggled.connect(self._toggle_reading_mode)
        self.table.cellDoubleClicked.connect(self._open)
        self._rows = []
        self._cands = []
        self._is_reading_mode = False
        self._full_html = None

    def _find_entry_index(self, entries, query):
        q = query.strip()
        if not q:
            return None
        low = q.lower()
        for i, (hw, trans, _body, root) in enumerate(entries):
            if low in hw.lower() or low in trans.lower() or low in root.lower():
                return i
        resolved = self.main.db.resolve_root(q)
        if resolved:
            for i, (_hw, _trans, _body, root) in enumerate(entries):
                if root == resolved:
                    return i
        return None

    def _toggle_reading_mode(self, checked):
        self._is_reading_mode = checked
        if checked:
            self.cand.hide()
            self.occ.hide()
            self.header.show()
            entries = self.main.db.all_dict_entries()
            if self._full_html is None:
                self._full_html = full_dict_html(entries)
            self.browser.set_content(lambda: self._full_html)
            q = self.ed.text().strip()
            if q:
                idx = self._find_entry_index(entries, q)
                if idx is not None:
                    hw, _trans, _body, root = entries[idx]
                    self.header.setText(root or hw)
                    self.browser.scrollToAnchor(f"entry-{idx}")
        else:
            self.occ.show()
            self.search()

    def search(self, text=None):
        text = text if isinstance(text, str) else self.ed.text()
        self.ed.setText("-" if text.strip().startswith("-") else text)
        if self._is_reading_mode:
            entries = self.main.db.all_dict_entries()
            idx = self._find_entry_index(entries, text)
            if idx is not None:
                hw, _trans, _body, root = entries[idx]
                self.header.setText(root or hw)
                self.browser.scrollToAnchor(f"entry-{idx}")
            return
        if text.strip() and not text.strip().startswith("-") and not HAS_AR.search(text):
            self._latin_search(text)
            return
        self.cand.hide()
        self._show_root(text)

    def _latin_search(self, text):
        """Latin word: list candidate roots; the user picks one."""
        db = self.main.db
        self._cands = [r for r, _ in db.latin_roots(text, limit=10)]
        self.cand_label.setText(f'Kemungkinan akar kata untuk "{text.strip()}":')
        t = self.cand_table
        t.blockSignals(True)
        t.clearSelection()
        t.setRowCount(len(self._cands))
        ar_font = QFont(AR_FAMILY, 16)
        for r, root in enumerate(self._cands):
            it = QTableWidgetItem(root)
            it.setFont(ar_font)
            it.setTextAlignment(Qt.AlignmentFlag.AlignRight | Qt.AlignmentFlag.AlignVCenter)
            t.setItem(r, 0, it)
            it = QTableWidgetItem(db.root_gloss.get(root, ""))
            it.setToolTip(db.root_gloss.get(root, ""))
            t.setItem(r, 1, it)
            it = QTableWidgetItem(str(db.root_freq.get(root, 0)))
            it.setTextAlignment(Qt.AlignmentFlag.AlignRight | Qt.AlignmentFlag.AlignVCenter)
            t.setItem(r, 2, it)
        t.resizeColumnToContents(0)
        t.resizeColumnToContents(2)
        t.resizeRowsToContents()
        t.blockSignals(False)
        self.cand.show()
        self.header.hide()
        if self._cands:
            msg = "Pilih akar kata di daftar sebelah kiri."
        else:
            msg = f'Tidak ada akar kata yang cocok untuk "{esc(text)}".'
        self.browser.set_content(lambda: f'<p class="txt"><i>{msg}</i></p>')
        self.table.setRowCount(0)
        self.count.setText("")

    def _pick_candidate(self):
        rows = self.cand_table.selectionModel().selectedRows()
        if rows:
            self._show_root(self._cands[rows[0].row()])

    def _show_root(self, text):
        self.header.show()
        root = self.main.db.resolve_root(text)
        if not root:
            self.header.setText(text)
            self.browser.set_content(lambda: f'<p class="txt"><i>Akar kata "{esc(text)}" tidak ditemukan.</i></p>')
            self.table.setRowCount(0)
            self.count.setText("Ditemukan: 0")
            return
        cat = get_particle_category(root)
        self.header.setText(cat["headword"].split()[0] if cat else ("-" if root.startswith("-") else root))
        entries = self.main.db.dict_entries(root)
        self.browser.set_content(lambda: entries_html(entries, root, self.main.db))
        self._rows = self.main.db.occurrences(root)
        self.count.setText(f"Ditemukan: {len(self._rows)}")
        self.table.setRowCount(len(self._rows))
        ar_font = QFont(AR_FAMILY, 16)
        for r, (wid, s, a, p, war, wtr) in enumerate(self._rows):
            self.table.setItem(r, 0, QTableWidgetItem(f"{s}:{a}:{p}"))
            it = QTableWidgetItem(war)
            it.setFont(ar_font)
            it.setTextAlignment(Qt.AlignmentFlag.AlignRight | Qt.AlignmentFlag.AlignVCenter)
            self.table.setItem(r, 1, it)
            it = QTableWidgetItem(wtr)
            it.setFont(QFont(self.font().family(), LATIN_PT))
            self.table.setItem(r, 2, it)
        self.table.resizeColumnToContents(0)
        self.table.setColumnWidth(1, 200)

    def _open(self, row, _col):
        wid, s, a = self._rows[row][:3]
        self.main.open_surah(s, a, by_word=True, highlight=wid)


class RootDialog(QDialog):
    def __init__(self, main, word):
        super().__init__(main)
        self.setWindowTitle("Kata dasar")
        self.resize(640, 560)
        lay = QVBoxLayout(self)
        root = word["root"]
        cat = get_particle_category(root)
        if cat:
            key_label, key_val = cat["label"], cat["arabic"]
        else:
            key_label = "Akar kata:"
            key_val = "-" if (root and root.startswith("-")) else (root or "(tidak ada)")
        head = QLabel(f'Kata {word["surah"]}:{word["ayah"]}:{word["pos"]} &nbsp; '
                      f'<span style="font-family:\'{AR_FAMILY}\'; font-size:24pt">{esc(word["ar"])}</span>'
                      f' &nbsp; <b>{esc(word["tr"])}</b><br/>{esc(key_label)} '
                      f'<span style="font-family:\'{AR_FAMILY}\'; font-size:18pt">{esc(key_val)}</span>')
        head.setLayoutDirection(Qt.LayoutDirection.LeftToRight)
        lay.addWidget(head)
        b = dict_browser()
        b.on_word = lambda wid: (self.accept(), main.open_word(wid))
        morph = main.db.word_morphology(word["surah"], word["ayah"], word["pos"])
        if root:
            entries = main.db.dict_entries(root)
            b.set_content(lambda: morphology_html(morph) + entries_html(entries, root, main.db, with_glosses=True))
        else:
            b.set_content(lambda: morphology_html(morph) + '<p class="txt" dir="ltr" align="left"><i>Kata ini tidak memiliki akar kata.</i></p>')
        lay.addWidget(b)
        btns = QDialogButtonBox(QDialogButtonBox.StandardButton.Close)
        btns.button(QDialogButtonBox.StandardButton.Close).setText("Tutup")
        if root:
            go = btns.addButton("Buka di Kata Dasar", QDialogButtonBox.ButtonRole.ActionRole)
            go.clicked.connect(lambda: (self.accept(), main.open_root(root)))
        btns.rejected.connect(self.reject)
        lay.addWidget(btns)


# ---------------------------------------------------------------- main window
class MainWindow(QMainWindow):
    def __init__(self, db):
        super().__init__()
        self.db = db
        self.setWindowTitle("Quick Qur'an Ref")
        self.resize(1000, 760)
        self.tabs = QTabWidget()
        self.setCentralWidget(self.tabs)
        self.t_list = SurahListTab(self)
        self.t_surah = SurahTab(self)
        self.t_query = QueryTab(self)
        self.t_bm = BookmarkTab(self)
        self.t_root = RootTab(self)
        for w, name in ((self.t_list, "Daftar Surat"), (self.t_surah, "Surat"), (self.t_query, "Pilih Ayat"),
                        (self.t_bm, "Bookmarks"), (self.t_root, "Kata Dasar")):
            self.tabs.addTab(w, name)
        about = QAction("Tentang", self, triggered=self.about)
        self.menuBar().addAction(about)
        for i in range(5):
            act = QAction(self)
            act.setShortcut(QKeySequence(f"Alt+{i + 1}"))
            act.triggered.connect(lambda _=False, i=i: self.tabs.setCurrentIndex(i))
            self.addAction(act)
        self.t_surah.show_surah(1)
        self.t_root.search()

    # -- theme: re-render HTML views when the system switches light/dark
    def changeEvent(self, e):
        if e.type() in (QEvent.Type.ApplicationPaletteChange, QEvent.Type.PaletteChange):
            if not hasattr(self, "_restyle_timer"):
                self._restyle_timer = QTimer(self, singleShot=True, interval=100, timeout=self.restyle)
            self._restyle_timer.start()
        super().changeEvent(e)

    def restyle(self):
        for v in self.findChildren(VerseView) + self.findChildren(DictBrowser):
            v.restyle()

    # -- navigation
    def open_surah(self, s, a=1, by_word=None, highlight=None):
        if by_word is not None and self.t_surah.chk.isChecked() != by_word:
            self.t_surah.chk.blockSignals(True)
            self.t_surah.chk.setChecked(by_word)
            self.t_surah.chk.blockSignals(False)
        self.tabs.setCurrentWidget(self.t_surah)
        self.t_surah.show_surah(s, a, highlight)

    def open_word(self, wid):
        """Open the ayah of a word in per-kata mode with that word marked."""
        w = self.db.word(wid)
        if w:
            self.open_surah(w["surah"], w["ayah"], by_word=True, highlight=wid)

    def open_root(self, root):
        self.tabs.setCurrentWidget(self.t_root)
        self.t_root.search(root)

    def show_root_dialog(self, word_id):
        w = self.db.word(word_id)
        if w:
            RootDialog(self, w).exec()

    # -- ayah actions
    def copy_ayah(self, s, a):
        ayah = self.db.ayahs(s, [a])[0]
        txt = f'{ayah["ar"]}({ar_num(a)})\r\n{ayah["tr"]}\r\n({self.db.surah(s)["name"]} {s}:{a})'
        QGuiApplication.clipboard().setText(txt)
        self.status("Teks disalin ke clipboard")

    def add_bookmark_dialog(self, s, a):
        desc, ok = QInputDialog.getText(self, "Tambah bookmark", f"Keterangan untuk {s}:{a}")
        if not ok:
            return
        if self.db.add_bookmark(s, a, desc):
            self.status("Bookmark ditambahkan")
        else:
            self.status("Bookmark sudah ada")
        self.t_bm.refresh()
        self.tabs.setCurrentWidget(self.t_bm)

    # -- messages
    def status(self, msg):
        self.statusBar().showMessage(msg, 4000)

    def error(self, msg):
        QMessageBox.warning(self, "Quick Qur'an Ref", msg)

    def about(self):
        QMessageBox.about(self, "Tentang", (
            "<b>Quick Qur'an Ref</b> (desktop)<br/><br/>"
            "<b>Format Pilih Ayat</b>: <code>surat:ayat</code>, dipisah <code>;</code><br/>"
            "contoh: <code>2:255</code> &nbsp; <code>3:1-5,7</code> &nbsp; <code>yasin:1-12;2:1-5</code><br/>"
            "Nama surat boleh tidak persis (mis. <code>baqoroh</code>).<br/><br/>"
            "Klik kata (mode per kata) untuk melihat kata dasarnya.<br/>"
            "Di Kata Dasar boleh mengetik kata Latin (mis. <code>ramadhan</code>, <code>sholat</code>); "
            "pilih akar kata dari daftar kemungkinan.<br/>"
            "Alt+1…5 untuk berpindah tab."))


def parse_cli_args(args, db_default):
    db_path = db_default
    query = None
    for arg in args[1:]:
        if arg.startswith("qqref://"):
            query = urllib.parse.unquote(arg.replace("qqref://", "").strip("/"))
        elif os.path.exists(arg) and arg.endswith(".db"):
            db_path = arg
        else:
            query = arg
    return db_path, query


def main():
    db_candidates = [
        os.path.join(HERE, "quran.db"),
        os.path.join(HERE, "app/src/main/assets/quran.db"),
        os.path.join(HERE, "../quran.db")
    ]
    default_db = next((d for d in db_candidates if os.path.exists(d)), db_candidates[0])
    db_path, initial_query = parse_cli_args(sys.argv, default_db)
    if not os.path.exists(db_path):
        sys.exit(f"Database tidak ditemukan: {db_path}")
    app = QApplication(sys.argv)
    for f in FONT_FILES:
        if os.path.exists(f):
            QFontDatabase.addApplicationFont(f)
    if AR_FAMILY not in QFontDatabase.families():
        QMessageBox.warning(None, "Font", f"Font '{AR_FAMILY}' tidak ditemukan; teks Arab memakai font lain.")
    qdb = QuranDB(db_path)
    win = MainWindow(qdb)

    if initial_query:
        reserved_keywords = {"ayat", "ayah", "ay", "surat", "surah", "qs"}
        word_pattern = re.compile(
            r'(?i)(?:QS\.?|Surah?|Surat)?\s*([a-zA-Z\'\u2019\u2018\u02BE\u02BF`\s-]{2,30}|\d{1,3})\s*(?:[([{\u06FD\u00AB]\s*\d{1,3}\s*[])}\u06FE\u00BB])?\s*[,.:/\-·•|\s~–—]*\b(?:Ayat|Ayah|Ay)\b\s*[:/,-·•|\s~–—]*\s*(\d{1,3})(?:\s*[:/]\s*(\d{1,6}))?\b'
        )
        ref_pattern = re.compile(r'(?i)\b([a-zA-Z\'\u2019\u2018\u02BE\u02BF`\s-]{2,30}|\d{1,3})\s*[:/]\s*(\d{1,3})(?:\s*[:/]\s*(\d{1,6}))?\b')
        m = word_pattern.search(initial_query) or ref_pattern.search(initial_query)
        if m:
            surah_str, ayah_str, word_str = m.group(1).strip(), m.group(2), m.group(3)
            surah_str = re.sub(r'(?i)^(?:QS\.?|Surah?|Surat)\s+', '', surah_str).strip()
            if surah_str.lower() not in reserved_keywords:
                surah_id = int(surah_str) if surah_str.isdigit() else (qdb.most_similar_surah(surah_str) or {}).get('id')
                if surah_id and 1 <= surah_id <= 114:
                    ayah_num = int(ayah_str)
                    word_id = int(word_str) if word_str else None
                    by_word = True if word_id else None
                    win.open_surah(surah_id, ayah_num, by_word=by_word, highlight=word_id)
        else:
            win.tabs.setCurrentWidget(win.t_query)
            win.t_query.ed.setText(initial_query)
            win.t_query.run()

    win.show()
    sys.exit(app.exec())


if __name__ == "__main__":
    main()
