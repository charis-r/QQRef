#!/usr/bin/env python3
"""Convert the Kamus Al-Qur'an plain-text file into a single valid HTML file.

Usage:
    python3 txt2html.py [--db quran.db | --no-roots] INPUT.txt [OUTPUT.html]

Only the Python standard library is used.

Line classification (each source line becomes one <p>; blank lines are skipped):

    --- Page N ---          -> <p class="page">
    { ... }  (verse)        -> <p class="ar-block ar-brace">   (the "{" may sit alone on the previous line)
    (( ... )) (hadith)      -> <p class="ar-block ar-paren">
    < ... >  (poetry)       -> <p class="ar-block ar-poetry">  (angle brackets removed)
    mostly-Arabic line      -> <p class="ar-block ar-plain">   (no wrapper: quotes, ...)
    dictionary entry        -> <p class="entry">               (Arabic spans inside are larger)
    anything else           -> <p>                             (Arabic runs wrapped in <span class="ar">)

Dictionary entries are headword lines such as "أَبَا (Bapak):".  Lines wrapped in
literal < and > are treated as poetry (the angle brackets are removed).

Root words: inside every quote block (verse, hadith, poetry, plain Arabic) the words from
the current headword's root are wrapped in <span class="rw">. The root comes from the
`dict` table in quran.db (next to this script, or --db PATH). The matching is the one
qqref.py uses, imported from it (so PyQt6 must be installed):
  verses        strict: quote words matched in order to the words of the ayah from the
                [s]:a reference in the translation line(s) below; red when
                word.rootletters == dict.root (same as qqref.link_quote)
  other quotes  best effort: qqref.root_word_test
Use --no-roots to skip this (no database needed).

Search box (only with roots): the same search as the Kata Dasar tab in qqref.py. Input with
Arabic letters is a root or a dictionary word (qqref.QuranDB.resolve_root: harakat and hamza
forms ignored); the page jumps to the entries of that root, with ▲/▼ to step through them.
Latin input (ramadhan, sholat) gives a list of candidate roots (qqref.QuranDB.latin_roots,
ported to JavaScript below; the letter tables are copied in from qqref.py when the page is
built). **Change qqref.py latin_slots / latin_variants / latin_cost and SEARCH_JS together.**
"""
import json

import html
import re
import sys
from pathlib import Path

# --------------------------------------------------------------------------- #
# Patterns
# --------------------------------------------------------------------------- #
AR = "\u0600-\u06FF\u0750-\u077F\u08A0-\u08FF\uFB50-\uFDFF\uFE70-\uFEFF"

# A run of Arabic letters/diacritics, optionally continued across plain spaces.
AR_RUN = re.compile(rf"[{AR}]+(?:[ \u00a0]+[{AR}]+)*")
AR_CHAR = re.compile(rf"[{AR}]")
LATIN_CHAR = re.compile(r"[A-Za-z\u00C0-\u024F]")
LATIN_WORD = re.compile(r"[A-Za-z\u00C0-\u024F][\w'’`-]*")
AR_START = re.compile(rf"^[{AR}]")

PAGE_RE = re.compile(r"^---\s*Page\s+(\d+)\s*---$")
ANGLE_POETRY_RE = re.compile(r"^<(.+)>$")

BRACE_RE = re.compile(r"^(\{)(.*?)(\})?$", re.S)
PAREN_RE = re.compile(r"^(\(\()(.*?)(\)\))?$", re.S)

# Headword line, the same as tools/build_dict.py (it decides which dict row a line starts)
HEAD_RE = re.compile(rf"^\s*([{AR}][^()a-zA-Z]*?(?:\s+(?:dan|atau)\s+[^()a-zA-Z]+?)*)\s*\((.+)\)\s*:\s*$")
ARONLY_RE = re.compile(rf"^\s*[{AR}][{AR}\s/]*$")
PARENCOLON_RE = re.compile(r"^\s*\((.+)\)\s*:\s*$")

PLAIN_AR_RATIO = 0.70      # share of Arabic letters needed for an unwrapped Arabic block
MAX_PAREN_LOOKAHEAD = 3    # how far to look for a missing "))"


# --------------------------------------------------------------------------- #
# Helpers
# --------------------------------------------------------------------------- #
def esc(text: str) -> str:
    return html.escape(text, quote=False)


def render_inline(text: str) -> str:
    """Escape text and wrap every Arabic run in <span class="ar">."""
    out, pos = [], 0
    for m in AR_RUN.finditer(text):
        out.append(esc(text[pos:m.start()]))
        out.append(f'<span class="ar" lang="ar" dir="rtl">{esc(m.group())}</span>')
        pos = m.end()
    out.append(esc(text[pos:]))
    return "".join(out)


def arabic_ratio(text: str) -> float:
    ar = len(AR_CHAR.findall(text))
    lat = len(LATIN_CHAR.findall(text))
    return ar / (ar + lat) if ar else 0.0


def is_entry(line: str) -> bool:
    """Headword line: starts with Arabic, ends with ':', short, no sentence text."""
    s = line.strip()
    if not s.endswith(":") or not AR_START.match(s) or len(s) > 120:
        return False
    body = s[:-1]
    if any(ch in body for ch in ".[“”\"«»"):
        return False
    outside = AR_RUN.sub(" ", body)
    outside = re.sub(r"\([^)]*\)?", " ", outside)          # drop "(gloss)" parts
    if len(LATIN_WORD.findall(outside)) > 2:                # e.g. "atau", "Kata"
        return False
    ar_words = len(re.findall(rf"[{AR}]+", body))
    if ar_words > 6:
        return False
    if "(" not in body and not LATIN_CHAR.search(body) and ar_words > 4:
        return False                                        # long pure-Arabic sentence
    return True


def render_wrapped(text: str, regex: re.Pattern, css: str, open_s: str, close_s: str, mark=esc) -> str:
    m = regex.match(text.strip())
    #opener, inner, closer = "m.group(1)", m.group(2), m.group(3) or ""
    opener, inner, closer = "", m.group(2), "" or ""
    return (
        f'<p class="ar-block {css}" lang="ar" dir="rtl">'
        f'<span class="wrap">{esc(opener)}</span>{mark(inner)}'
        f'<span class="wrap">{esc(closer)}</span></p>'
    )


# --------------------------------------------------------------------------- #
# Root words (logic from qqref.py)
# --------------------------------------------------------------------------- #
class RootMarker:
    """Knows the root of the current headword and marks its words in quotes."""

    def __init__(self, db_path):
        import qqref                      # PyQt6 import, but no window is opened
        self.q = qqref
        self.db = qqref.QuranDB(str(db_path))
        self.rows = self.db.con.execute("SELECT headword, root FROM dict ORDER BY rowid").fetchall()
        self.pos = 0                      # next dict row to look at
        self.root = None
        self.test = None
        self.tests = {}
        self.missed = []                  # headwords not found in dict
        self.marked = 0
        self.entries = []                 # [(headword, root)] in text order; index = anchor "e<n>"

    def headword(self, hw):
        """A new entry starts: find its dict row (in order, so duplicates go right)."""
        hw = hw.strip()
        for k in range(self.pos, len(self.rows)):
            if self.rows[k][0] == hw:
                self.pos = k + 1
                self.root = self.rows[k][1]
                break
        else:
            self.missed.append(hw)
            self.root = None
        self.entries.append((hw, self.root))
        if self.root and self.root not in self.tests:
            self.tests[self.root] = self.q.root_word_test(self.db, self.root)
        self.test = self.tests.get(self.root)

    def search_data(self):
        """Everything the search box needs, as JSON for the page."""
        q, db = self.q, self.db
        return {
            "byKey": db.root_by_key, "byHead": db.root_by_headword,
            "roots": [[r, db.root_freq.get(r, 0), db.root_gloss.get(r, "")] for r in db._root_letters],
            "entries": [[hw, r] for hw, r in self.entries],
            "lat": {"dig": q.LAT_DIGRAPHS, "single": q.LAT_SINGLE, "vowels": "".join(sorted(q.LAT_VOWELS)),
                    "hiatus": q.LAT_HIATUS, "affix": "".join(sorted(q.LAT_AFFIX)),
                    "weak": "".join(sorted(q.LAT_WEAK))},
        }

    def _span(self, piece):
        self.marked += 1
        return f'<span class="rw">{esc(piece)}</span>'

    def mark(self, ar):
        """Hadith, poetry, plain Arabic: best-effort letter test."""
        if not self.test:
            return esc(ar)
        qk = self.q.quote_key
        return "".join(self._span(p) if self.test(qk(p)) else esc(p) for p in re.split(r"(\s+)", ar))

    def mark_verse(self, ar, tr_text):
        """Verse: same matching as qqref.link_quote (words matched in order to the ayah words)."""
        cand = []
        for m in self.q._VERSE_REF.finditer(tr_text or ""):
            s_, a = int(m.group(1)), int(m.group(2))
            for x in range(a, min(int(m.group(3) or a), a + 20) + 1):
                cand += self.db.ayah_words(s_, x)
        if not cand or not self.root:
            return esc(ar)
        out, nxt = [], 0
        for piece in re.split(r"(\s+)", ar):
            k = self.q.quote_key(piece)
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
            out.append(self._span(piece) if cand[hit][2] == self.root else esc(piece))
        return "".join(out)


def verse_translation(lines, i):
    """Translation text after a verse block that ends before line i: skip further verse lines
    (consecutive verses share one translation, as in qqref.body_to_html) and page markers."""
    for j in range(i, min(i + 8, len(lines))):
        s = lines[j].strip()
        if not s or PAGE_RE.match(s) or s.startswith("{") or s.endswith("}"):
            continue
        return s if s[:1] in "“\"" else ""
    return ""


# --------------------------------------------------------------------------- #
# Conversion
# --------------------------------------------------------------------------- #
def convert(lines, roots=None):
    paras = []
    i, n = 0, len(lines)
    mark = roots.mark if roots else esc
    anchors = {}                          # paragraph index -> entry number

    while i < n:
        line = lines[i].strip()
        i += 1
        if not line:
            continue

        # Track the current headword (same rule as tools/build_dict.py)
        if roots:
            before = len(roots.entries)
            m = HEAD_RE.match(line)
            if m:
                roots.headword(m.group(1))
            elif ARONLY_RE.match(line):
                j = i
                while j < n and (not lines[j].strip() or PAGE_RE.match(lines[j].strip())):
                    j += 1
                if j < n and PARENCOLON_RE.match(lines[j]):
                    roots.headword(line)
            if len(roots.entries) > before:   # this line starts an entry: anchor its paragraph
                anchors[len(paras)] = before

        # Page marker
        m = PAGE_RE.match(line)
        if m:
            paras.append(f'<p class="page">Page {m.group(1)}</p>')
            continue

        # Verse block { ... }, opener possibly alone on its own line
        if line.startswith("{"):
            if line == "{":
                j = i
                while j < n and not lines[j].strip():
                    j += 1
                if j < n:
                    line = "{" + lines[j].strip()
                    i = j + 1
            vmark = esc
            if roots:
                tr = verse_translation(lines, i)
                vmark = lambda ar: roots.mark_verse(ar, tr)
            paras.append(render_wrapped(line, BRACE_RE, "ar-brace", "{", "}", vmark))
            continue

        # Hadith / quote block (( ... )), closer possibly a few lines later
        if line.startswith("(("):
            if not line.endswith("))"):
                parts, j = [line], i
                while j < n and j - i < MAX_PAREN_LOOKAHEAD:
                    nxt = lines[j].strip()
                    j += 1
                    if nxt:
                        parts.append(nxt)
                        if nxt.endswith("))"):
                            line, i = " ".join(parts), j
                            break
            paras.append(render_wrapped(line, PAREN_RE, "ar-paren", "((", "))", mark))
            continue

        # Poetry: literal <...> (angle brackets removed)
        m = ANGLE_POETRY_RE.match(line)
        if m:
            paras.append(
                f'<p class="ar-block ar-poetry" lang="ar" dir="rtl">{mark(m.group(1).strip())}</p>'
            )
            continue

        # Dictionary entry: detected headword line
        if is_entry(line):
            paras.append(f'<p class="entry">{render_inline(line)}</p>')
            continue

        # Unwrapped Arabic block (standalone Arabic lines)
        if arabic_ratio(line) >= PLAIN_AR_RATIO:
            paras.append(f'<p class="ar-block ar-plain" lang="ar" dir="rtl">{mark(line)}</p>')
            continue

        # Normal paragraph with inline Arabic
        paras.append(f"<p>{render_inline(line)}</p>")

    for k, e in anchors.items():           # <p class="..."> -> <p class="..." id="e5">
        paras[k] = paras[k].replace(">", f' id="e{e}">', 1)
    return paras


CSS = """
@font-face {
    font-family: 'LPMQ Isep Misbah';
    src: url('lpmq.ttf') format('truetype');
  }
:root {
  --bg: #fdfcf8;
  --fg: #222;
  --muted: #8a8577;
  --rule: #d9d4c5;
  --verse-bg: #eef6ee;
  --verse-edge: #2f7d4f;
  --hadith-bg: #fbf3e4;
  --hadith-edge: #b9782a;
  --plain-edge: #a9a28d;
  --entry-fg: #12472c;
  --root-fg: #c00000;
  --ar-font: "LPMQ Isep Misbah","Amiri", "Scheherazade New", "Noto Naskh Arabic", "Traditional Arabic",
             "Geeza Pro", "Arabic Typesetting", "Times New Roman", serif;
  --text-font: Georgia, "Times New Roman", serif;
}
@media (prefers-color-scheme: dark) {
  :root {
    --bg: #17181a;
    --fg: #e6e3da;
    --muted: #8f8b7f;
    --rule: #38393c;
    --verse-bg: #1b2a21;
    --verse-edge: #4fb37b;
    --hadith-bg: #2a2418;
    --hadith-edge: #d39a50;
    --plain-edge: #6d6958;
    --entry-fg: #8fd6ae;
    --root-fg: #ff6b6b;
  }
}
* { box-sizing: border-box; }
html { -webkit-text-size-adjust: 100%; }
body {
  margin: 0;
  background: var(--bg);
  color: var(--fg);
  font-family: var(--text-font);
  font-size: 1.05rem;
  line-height: 1.5;
}
main { max-width: 52rem; margin: 0 auto; padding: 1.5rem 1rem 4rem; }
p { margin: 0 0 .7em; overflow-wrap: break-word; }

/* Inline Arabic */
.ar {
  font-family: var(--ar-font);
  font-size: 1.0em;
  line-height: 1.5;
  unicode-bidi: isolate;
}

 .ar-block {
   font-family: var(--ar-font);
   padding: .55em 1em;
   margin: .9em 0;
   border-radius: 4px;
   line-height: 1.5;
   /* Keeps the box normal width and right-aligned */
   direction: rtl;
   text-align: right;
   overflow-x: hidden;
   /* Prevents long stretched lines from spilling out of the box */
 }
 /* Stretch ONLY the Arabic text inside a block */
 .ar-block .ar,
 .ar-block>* {
   display: inline-block;
   transform: scaleX(1.25);
   transform-origin: right center;
   /* Anchors the right edge to your border-right */
   max-width: 80%;
   /* Optional: keeps multi-line text from overflowing the left edge (100% / 1.25 = 80%) */
 }
/* { ... } : Qur'anic verse */
.ar-brace {
  font-size: 1.3rem;
  background: var(--verse-bg);
  border-right: 2px solid var(--verse-edge);
}
/* (( ... )) : hadith / quoted narration */
.ar-paren {
  font-size: 1.0rem;
  background: var(--hadith-bg);
  border-right: 2px double var(--hadith-edge);
}
/* no wrapper : standalone Arabic lines */
.ar-plain {
  font-size: 1.0rem;
  padding: .2em 1em;
  margin: .4em 0;
  border-right: 2px solid var(--plain-edge);
}
/* < ... > : poetry */
.ar-poetry {
  font-size: 1.0em;
  padding: .2em 1em;
  margin: .4em 0;
  border-right: 2px solid var(--plain-edge);
}
/* words from the headword's root, inside quotes */
.rw { color: var(--root-fg); }
.wrap { color: var(--muted); font-weight: normal; }

/* Dictionary entry headwords: Arabic slightly larger than normal inline Arabic */
.entry {
  margin-top: 2.2rem;
  padding-top: .7rem;
  border-top: 1px solid var(--rule);
  color: var(--entry-fg);
  font-weight: 600;
}
.entry .ar { font-size: 1.55em; font-weight: 700; }

.page {
  margin: 1.6rem 0 .6rem;
  text-align: center;
  font-size: .78rem;
  letter-spacing: .12em;
  text-transform: uppercase;
  color: var(--muted);
}

@media print {
  :root { --bg: #fff; --fg: #000; --root-fg: #c00000; }
  .ar-brace, .ar-paren { background: none; }
  .entry { break-after: avoid; }
}
""".strip()


# --------------------------------------------------------------------------- #
# Search box (Kata Dasar search of qqref.py)
# --------------------------------------------------------------------------- #
SEARCH_CSS = """
:root { --bar-bg: #f3efe3; --hit-bg: #fff1b8; --link: #12472c; }
@media (prefers-color-scheme: dark) {
  :root { --bar-bg: #222326; --hit-bg: #4a3f12; --link: #8fd6ae; }
}
#sbar {
  position: sticky; top: 0; z-index: 10;
  background: var(--bar-bg); border-bottom: 1px solid var(--rule);
  padding: .45rem 1rem;
}
#sbar .row { max-width: 52rem; margin: 0 auto; display: flex; gap: .4rem; align-items: center; }
#sq {
  flex: 1; min-width: 0; font-family: var(--ar-font); font-size: 1.15rem;
  padding: .2rem .5rem; border: 1px solid var(--rule); border-radius: 4px;
  background: var(--bg); color: var(--fg);
}
#sbar button {
  font: inherit; padding: .2rem .6rem; border: 1px solid var(--rule); border-radius: 4px;
  background: var(--bg); color: var(--fg); cursor: pointer;
}
#sbar button:disabled { opacity: .4; cursor: default; }
#snav { display: flex; gap: .3rem; align-items: center; white-space: nowrap; }
#scount { color: var(--muted); font-size: .9rem; min-width: 3.5em; text-align: center; }
#sres { max-width: 52rem; margin: .35rem auto 0; max-height: 40vh; overflow-y: auto; font-size: .95rem; }
#sres:empty { display: none; }
#sres .root { font-family: var(--ar-font); font-size: 1.35rem; color: var(--entry-fg); font-weight: 700; }
#sres a { color: var(--link); cursor: pointer; text-decoration: none; }
#sres a.cur { background: var(--hit-bg); }
#sres .hw { font-family: var(--ar-font); font-size: 1.15rem; margin: 0 .35rem; }
#sres table { border-collapse: collapse; width: 100%; }
#sres td { padding: .1rem .5rem; border-bottom: 1px solid var(--rule); vertical-align: middle; }
#sres td.ar { font-family: var(--ar-font); font-size: 1.2rem; white-space: nowrap; text-align: right; }
#sres td.num { text-align: right; color: var(--muted); }
#sres tr.cand { cursor: pointer; }
#sres summary { cursor: pointer; }
#sres summary .root { font-size: 1.15rem; margin-right: .2rem; }
#sres tr.cand:hover, #sres tr.cand.cur { background: var(--hit-bg); }
p.hit { background: var(--hit-bg); }
@media print { #sbar { display: none; } }
""".strip()

SEARCH_HTML = """
<div id="sbar">
  <div class="row">
    <input id="sq" type="search" dir="auto" autocomplete="off"
      placeholder="akar kata (mis. ر ح م), kata kamus (mis. أَبَى), atau kata Latin (mis. ramadhan)">
    <button id="sgo">Cari</button>
    <span id="snav"><button id="sprev" title="Entri sebelumnya">&#9650;</button><span id="scount"></span><button id="snext" title="Entri berikutnya">&#9660;</button></span>
  </div>
  <div id="sres"></div>
</div>
""".strip()

# Port of qqref.py: arabic_key, QuranDB.resolve_root, latin_slots, latin_variants, latin_cost,
# QuranDB.latin_roots. **Change together with qqref.py.** The tables come from D.lat (qqref.py).
SEARCH_JS = r"""
(function () {
  "use strict";
  const D = JSON.parse(document.getElementById("qq-data").textContent);
  const own = (o, k) => Object.prototype.hasOwnProperty.call(o, k) ? o[k] : undefined;

  // ---- arabic_key
  const MARKS = /[ً-ِْ-ٰٟۖ-ۭـ]/g;
  const HAMZA = {"أ": "ا", "إ": "ا", "آ": "ا", "ٱ": "ا", "ء": "ا", "ؤ": "ا", "ئ": "ا",
                 "ى": "ي", "ی": "ي", "ک": "ك"};
  const HAS_AR = /[؀-ۿݐ-ݿࢠ-ࣿﭐ-﷿ﹰ-﻿]/;
  function arabicKey(text) {
    const out = [];
    for (const c0 of text.replace(MARKS, "")) {
      const ch = own(HAMZA, c0) || c0;
      if (ch === "ّ") { if (out.length) out.push(out[out.length - 1]); }
      else if (ch >= "ء" && ch <= "ي") out.push(ch);
    }
    return out.join("");
  }
  function resolveRoot(text) {
    const k = arabicKey(text);
    return own(D.byKey, k) || own(D.byHead, k) || null;
  }

  // ---- Latin (Indonesian spelling) -> root
  const L = D.lat, VOW = new Set(L.vowels), AFFIX = new Set(L.affix), WEAK = new Set(L.weak);
  function latinSlots(w) {
    const out = [];
    let i = 0;
    if (VOW.has(w.slice(0, 1))) out.push(["اع", "c"]);
    while (i < w.length) {
      if (VOW.has(w[i])) {
        let j = i;
        while (j < w.length && VOW.has(w[j])) j++;
        if (i > 0 && j - i >= 2) out.push([own(L.hiatus, w.slice(i, i + 2)) || "عا", "opt"]);
        i = j;
        continue;
      }
      const tok = own(L.dig, w.slice(i, i + 2)) ? w.slice(i, i + 2) : w[i];
      let opts = own(L.dig, tok) || own(L.single, tok);
      i += tok.length;
      if (!opts) continue;
      let kind = "c";
      if (w.slice(i, i + tok.length) === tok) { i += tok.length; kind = "dbl"; }
      else if (i >= w.length && (tok === "h" || tok === "t") && w.slice(Math.max(i - 2, 0), i - 1) === "a") kind = "fin";
      if (!out.length && tok === "t") opts += "و";
      out.push([opts, kind]);
    }
    return out;
  }
  function latinVariants(text) {
    const clean = s => s.replace(/[^a-z'`]/g, "");
    const t = text.toLowerCase().trim();
    const out = [clean(t)];
    if (/^[ae][a-z]{1,2}[-\s]/.test(t)) out.push(clean(t.slice(t.search(/[-\s]/) + 1)));
    else if (/^[ae]l[a-z']{3,}/.test(t)) out.push(clean(t.slice(2)));
    return out.filter(w => w);
  }
  function latinCost(slots, letters) {
    const n = slots.length, m = letters.length, inf = 1e9;
    const Dm = [];
    for (let i = 0; i <= n; i++) Dm.push(new Array(m + 1).fill(inf));
    Dm[0][0] = 0.0;
    for (let i = 0; i <= n; i++) {
      for (let j = 0; j <= m; j++) {
        const d = Dm[i][j];
        if (d >= inf) continue;
        if (i < n) {
          const [opts, kind] = slots[i];
          const skip = kind === "opt" ? 0.0 : kind === "fin" ? 0.2
                     : [...opts].some(c => AFFIX.has(c)) ? 0.6 : 1.8;
          Dm[i + 1][j] = Math.min(Dm[i + 1][j], d + skip);
        }
        if (j < m) {
          const c = letters[j];
          const miss = j && letters[j - 1] === c ? 0.3 : WEAK.has(c) ? 0.4 : 3.0;
          Dm[i][j + 1] = Math.min(Dm[i][j + 1], d + miss);
        }
        if (i < n && j < m) {
          const [opts, kind] = slots[i];
          const c = letters[j];
          let sub;
          if (c === opts[0]) sub = kind === "fin" && c === "ح" ? 0.3 : 0.0;
          else sub = opts.includes(c) ? 0.15 : 2.5;
          Dm[i + 1][j + 1] = Math.min(Dm[i + 1][j + 1], d + sub);
          if (kind === "dbl" && j + 1 < m && letters[j + 1] === c && opts.includes(c))
            Dm[i + 1][j + 2] = Math.min(Dm[i + 1][j + 2], d + sub);
        }
      }
    }
    return Dm[n][m];
  }
  const ROOTS = D.roots.map(([r, f, g]) => ({root: r, freq: f, gloss: g, letters: r.split(/\s+/).filter(x => x)}));
  function latinRoots(text, limit) {
    const variants = latinVariants(text).map(latinSlots).filter(s => s.length);
    if (!variants.length) return [];
    const scored = ROOTS.map(R => {
      let c = Math.min(...variants.map(s => latinCost(s, R.letters)));
      c -= 0.15 * Math.log10(1 + R.freq);
      if (R.letters.length < 3) c += 0.3;
      return [c, R];
    });
    scored.sort((a, b) => a[0] - b[0] || (a[1].root < b[1].root ? -1 : a[1].root > b[1].root ? 1 : 0));
    return scored.slice(0, limit || 10).map(x => x[1]);
  }
  window.qqSearch = {arabicKey, resolveRoot, latinRoots};      // for testing in the console

  // ---- UI
  const $ = id => document.getElementById(id);
  const q = $("sq"), res = $("sres"), cnt = $("scount"), prev = $("sprev"), next = $("snext");
  const esc = s => String(s).replace(/[&<>"]/g, c => ({"&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;"})[c]);
  let hits = [], cur = -1, cands = [];

  function setNav() {
    if (!hits.length) document.querySelectorAll("p.hit").forEach(p => p.classList.remove("hit"));
    cnt.textContent = hits.length ? (cur + 1) + " / " + hits.length : "";
    prev.disabled = next.disabled = hits.length < 2;
    res.querySelectorAll("a[data-e]").forEach(a => a.classList.toggle("cur", +a.dataset.e === hits[cur]));
  }
  function go(k) {
    if (!hits.length) return;
    cur = (k + hits.length) % hits.length;
    document.querySelectorAll("p.hit").forEach(p => p.classList.remove("hit"));
    const el = $("e" + hits[cur]);
    if (el) {
      el.classList.add("hit");
      const bar = $("sbar").getBoundingClientRect().height;
      window.scrollTo({top: el.getBoundingClientRect().top + window.scrollY - bar - 8});
    }
    setNav();
  }
  function rootHtml(root) {
    hits = [];
    D.entries.forEach((e, k) => { if (e[1] === root) hits.push(k); });
    if (!hits.length)
      return '<i>Belum ada entri kamus untuk akar <span class="root">' + esc(root) + "</span>.</i>";
    return '<span class="root">' + esc(root) + "</span> &nbsp;" + hits.length + " entri:" +
      hits.map(k => '<a class="hw" data-e="' + k + '">' + esc(D.entries[k][0]) + "</a>").join("");
  }
  function showRoot(text, picked) {      // picked: index of the chosen Latin candidate, or -1
    const root = resolveRoot(text);
    let h;
    if (!root) { hits = []; h = '<i>Akar kata "' + esc(text) + '" tidak ditemukan.</i>'; }
    else h = rootHtml(root);
    res.innerHTML = (picked >= 0 ? candHtml(picked) : "") + '<div id="sroot">' + h + "</div>";
    cur = -1;
    if (hits.length) go(0); else setNav();
  }
  // Candidate list in a <details>: open while choosing, rolled up to one line once a root is
  // picked (click the line to open it again).
  function candHtml(picked) {
    if (!cands.length) return "";
    const word = '"' + esc(q.value.trim()) + '"';
    const head = picked >= 0
      ? "Kemungkinan akar kata untuk " + word + " (" + cands.length + "), dipilih: " +
        '<span class="root">' + esc(cands[picked].root) + "</span>"
      : "Kemungkinan akar kata untuk " + word + ":";
    return '<details id="scand"' + (picked >= 0 ? "" : " open") + "><summary>" + head + "</summary><table>" +
      cands.map((R, k) => '<tr class="cand' + (k === picked ? " cur" : "") + '" data-c="' + k + '"><td class="ar">' +
        esc(R.root) + "</td><td>" + esc(R.gloss) + '</td><td class="num">' + R.freq + "</td></tr>").join("") +
      "</table></details>";
  }
  function search() {
    const text = q.value;
    if (text.trim() && !HAS_AR.test(text)) {        // Latin word: list candidate roots
      cands = latinRoots(text, 10);
      hits = []; cur = -1;
      res.innerHTML = cands.length ? candHtml(-1) + "<div><i>Pilih akar kata di daftar.</i></div>"
        : '<i>Tidak ada akar kata yang cocok untuk "' + esc(text) + '".</i>';
      setNav();
      return;
    }
    cands = [];
    showRoot(text, -1);
  }
  res.addEventListener("click", ev => {
    const a = ev.target.closest("a[data-e]");
    if (a) { go(hits.indexOf(+a.dataset.e)); return; }
    const tr = ev.target.closest("tr.cand");
    if (tr) {
      showRoot(cands[+tr.dataset.c].root, +tr.dataset.c);
    }
  });
  $("sgo").addEventListener("click", search);
  q.addEventListener("keydown", ev => {
    if (ev.key === "Enter") { ev.preventDefault(); if (ev.shiftKey) go(cur - 1); else if (hits.length && cur >= 0 && q.dataset.last === q.value) go(cur + 1); else { q.dataset.last = q.value; search(); } }
    else if (ev.key === "Escape") { q.value = ""; res.innerHTML = ""; hits = []; cur = -1; setNav(); }
  });
  prev.addEventListener("click", () => go(cur - 1));
  next.addEventListener("click", () => go(cur + 1));
  setNav();
})();
""".strip()


def build_html(paras, title, search_data=None):
    body = "\n".join(paras)
    css, top, tail = CSS, "", ""
    if search_data is not None:
        data = json.dumps(search_data, ensure_ascii=False, separators=(",", ":")).replace("</", "<\\/")
        css += "\n" + SEARCH_CSS
        top = SEARCH_HTML + "\n"
        tail = (f'<script type="application/json" id="qq-data">{data}</script>\n'
                f"<script>\n{SEARCH_JS}\n</script>\n")
    return (
        "<!DOCTYPE html>\n"
        '<html lang="id">\n<head>\n'
        '<meta charset="utf-8">\n'
        '<meta name="viewport" content="width=device-width, initial-scale=1">\n'
        f"<title>{esc(title)}</title>\n"
        f"<style>\n{css}\n</style>\n"
        "</head>\n<body>\n"
        f"{top}<main>\n"
        f"{body}\n"
        "</main>\n"
        f"{tail}</body>\n</html>\n"
    )


def main(argv):
    args = list(argv[1:])
    no_roots = "--no-roots" in args
    if no_roots:
        args.remove("--no-roots")
    db_path = Path(__file__).resolve().parent / "quran.db"
    if "--db" in args:
        k = args.index("--db")
        db_path = Path(args[k + 1])
        del args[k:k + 2]
    if not args:
        print(__doc__)
        return 1
    src = Path(args[0])
    dst = Path(args[1]) if len(args) > 1 else src.with_suffix(".html")

    roots = None
    if not no_roots:
        sys.path.insert(0, str(Path(__file__).resolve().parent))
        roots = RootMarker(db_path)

    text = src.read_text(encoding="utf-8-sig")           # strips the BOM
    paras = convert(text.splitlines(), roots)
    dst.write_text(build_html(paras, "Kamus Al-Qur'an", roots.search_data() if roots else None),
                   encoding="utf-8")

    stats = {
        "entries": sum(p.startswith('<p class="entry"') for p in paras),
        "verse blocks": sum("ar-brace" in p[:40] for p in paras),
        "hadith blocks": sum("ar-paren" in p[:40] for p in paras),
        "poetry blocks": sum("ar-poetry" in p[:40] for p in paras),
        "plain Arabic blocks": sum("ar-plain" in p[:40] for p in paras),
        "paragraphs": len(paras),
    }
    print(f"Wrote {dst}  ({dst.stat().st_size / 1e6:.1f} MB)")
    for k, v in stats.items():
        print(f"  {k}: {v}")
    if roots:
        print(f"  root words marked: {roots.marked}")
        if roots.missed:
            print(f"  headwords not found in dict ({len(roots.missed)}): {' '.join(roots.missed[:20])}")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))