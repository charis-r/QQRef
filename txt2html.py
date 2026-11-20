#!/usr/bin/env python3
"""Convert the Kamus Al-Qur'an plain-text file into a single valid HTML file.

Usage:
    python txt_to_html.py INPUT.txt [OUTPUT.html]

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
"""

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


def render_wrapped(text: str, regex: re.Pattern, css: str, open_s: str, close_s: str) -> str:
    m = regex.match(text.strip())
    opener, inner, closer = m.group(1), m.group(2), m.group(3) or ""
    return (
        f'<p class="ar-block {css}" lang="ar" dir="rtl">'
        f'<span class="wrap">{esc(opener)}</span>{esc(inner)}'
        f'<span class="wrap">{esc(closer)}</span></p>'
    )


# --------------------------------------------------------------------------- #
# Conversion
# --------------------------------------------------------------------------- #
def convert(lines):
    paras = []
    i, n = 0, len(lines)

    while i < n:
        line = lines[i].strip()
        i += 1
        if not line:
            continue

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
            paras.append(render_wrapped(line, BRACE_RE, "ar-brace", "{", "}"))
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
            paras.append(render_wrapped(line, PAREN_RE, "ar-paren", "((", "))"))
            continue

        # Poetry: literal <...> (angle brackets removed)
        m = ANGLE_POETRY_RE.match(line)
        if m:
            paras.append(
                f'<p class="ar-block ar-poetry" lang="ar" dir="rtl">{esc(m.group(1).strip())}</p>'
            )
            continue

        # Dictionary entry: detected headword line
        if is_entry(line):
            paras.append(f'<p class="entry">{render_inline(line)}</p>')
            continue

        # Unwrapped Arabic block (standalone Arabic lines)
        if arabic_ratio(line) >= PLAIN_AR_RATIO:
            paras.append(f'<p class="ar-block ar-plain" lang="ar" dir="rtl">{esc(line)}</p>')
            continue

        # Normal paragraph with inline Arabic
        paras.append(f"<p>{render_inline(line)}</p>")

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

/* Arabic blocks (shared) */
.ar-block {
  font-family: var(--ar-font);
  text-align: right;
  padding: .55em 1em;
  margin: .9em 0;
  border-radius: 4px;
  line-height: 1.5;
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
  :root { --bg: #fff; --fg: #000; }
  .ar-brace, .ar-paren { background: none; }
  .entry { break-after: avoid; }
}
""".strip()


def build_html(paras, title):
    body = "\n".join(paras)
    return (
        "<!DOCTYPE html>\n"
        '<html lang="id">\n<head>\n'
        '<meta charset="utf-8">\n'
        '<meta name="viewport" content="width=device-width, initial-scale=1">\n'
        f"<title>{esc(title)}</title>\n"
        f"<style>\n{CSS}\n</style>\n"
        "</head>\n<body>\n<main>\n"
        f"{body}\n"
        "</main>\n</body>\n</html>\n"
    )


def main(argv):
    if len(argv) < 2:
        print(__doc__)
        return 1
    src = Path(argv[1])
    dst = Path(argv[2]) if len(argv) > 2 else src.with_suffix(".html")

    text = src.read_text(encoding="utf-8-sig")           # strips the BOM
    paras = convert(text.splitlines())
    dst.write_text(build_html(paras, "Kamus Al-Qur'an"), encoding="utf-8")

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
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))