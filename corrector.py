#!/usr/bin/env python3
"""
Qur'an Quote Corrector (GUI)
============================
Corrects OCR-garbled Arabic Qur'an quotes in a .txt file using quran.db (SQLite).

How it works
------------
1. A quote starts with '{' and ends with '}' of the reference, e.g.
       ﴿ ...arabic... ﴾
       “<i>translation</i>” (QS. An-Naml[27]: 61)
2. Surah / ayah numbers are read from the "[27]: 61" part of the reference
   (ranges like "183-184" and lists like "5, 6" are supported).
3. The ayah text is read from table `ayah` (surahid, ayahnumber -> ayahar).
4. Only the SEGMENT of the ayah that matches the OCR quote (by word length and
   skeleton similarity) is used as replacement - so partial quotes stay partial.
5. Result is written to  <original name>_corrected.txt

Usage:  python quran_corrector.py            (GUI)
        python quran_corrector.py in.txt quran.db   (command line, no GUI)
Requires only the Python standard library (tkinter for the GUI).
"""
import os
import re
import sys
import sqlite3
import unicodedata
from difflib import SequenceMatcher

OPEN_Q = "{"    # {
CLOSE_Q = "}"   # }

# ---------------------------------------------------------------- Arabic utils
_NORMALIZE = {
    "أ": "ا", "إ": "ا", "آ": "ا", "ٱ": "ا", "ٰ": "ا",   # alef forms + small alef
    "ى": "ي", "ئ": "ي", "ی": "ي", "ې": "ي",
    "ؤ": "و", "ة": "ه", "ک": "ك", "ھ": "ه",
}
_WAQF_CHARS = set(chr(c) for c in range(0x06D6, 0x06DD)) | {"\u06DD", "\u06DE", "\u06E9"}


def skeleton(text: str) -> str:
    """Letters only: no harakat, no Qur'anic marks, normalised letter forms."""
    out = []
    for ch in text:
        ch = _NORMALIZE.get(ch, ch)
        if ch in _WAQF_CHARS or ch in ("\u06E5", "\u06E6"):
            continue
        cat = unicodedata.category(ch)
        if cat.startswith("L") and "\u0600" <= ch <= "\u06FF":
            out.append(ch)
    return "".join(out)


def strip_waqf_edges(text: str) -> str:
    text = text.strip()
    while text and (text[-1] in _WAQF_CHARS or text[-1].isspace()):
        text = text[:-1]
    while text and (text[0] in _WAQF_CHARS or text[0].isspace()):
        text = text[1:]
    return text


def ayah_words(ayah_text: str):
    """Split ayah into [(display, skeleton)], attaching mark-only tokens to previous word."""
    words = []
    for tok in ayah_text.split():
        sk = skeleton(tok)
        if not sk and words:
            words[-1][0] += " " + tok
        elif sk:
            words.append([tok, sk])
    return [(d, s) for d, s in words]


def best_segment(query_tokens, words, min_score=0.0):
    """Find the window of ayah words that best matches the OCR tokens."""
    n = len(query_tokens)
    q = "".join(skeleton(t) for t in query_tokens)
    best = (-1.0, 0, 0)
    if not q or not words:
        return best
    for i in range(len(words)):
        cand = ""
        for j in range(i, min(len(words), i + n + 3)):
            cand += words[j][1]
            length = j - i + 1
            if length < max(1, n - 2):
                continue
            score = SequenceMatcher(None, q, cand, autojunk=False).ratio()
            score -= 0.01 * abs(length - n)          # prefer same word count
            if score > best[0]:
                best = (score, i, j + 1)
    return best


# ------------------------------------------------------------------- reference
REF_RE = re.compile(
    r"\(\s*QS\.?[^()\[\]]*?\[\s*(?P<s>\d+)\s*\]\s*:?\s*(?P<a>[\d\s,\-–—]+?)\s*\)",
    re.IGNORECASE,
)


def parse_ayahs(spec: str):
    out = []
    for part in re.split(r"[,\s]+", spec.strip()):
        if not part:
            continue
        m = re.fullmatch(r"(\d+)\s*[-–—]\s*(\d+)", part)
        if m:
            a, b = int(m.group(1)), int(m.group(2))
            if a <= b <= a + 300:
                out.extend(range(a, b + 1))
        elif part.isdigit():
            out.append(int(part))
    return out


def get_ayah(conn, surah, ayah):
    row = conn.execute(
        "SELECT ayahar FROM ayah WHERE surahid=? AND ayahnumber=?", (surah, ayah)
    ).fetchone()
    return row[0] if row else None


# ------------------------------------------------------------------ main logic
def analyze(md_text: str, conn, min_score: float = 0.90, only_low: bool = True):
    """Return list of dicts describing every quote found."""
    results = []
    prev_end = 0
    for m in REF_RE.finditer(md_text):
        seg_start, ref_start = prev_end, m.start()
        prev_end = m.end()
        region = md_text[seg_start:ref_start]

        # choose the first '﴿' that is at most 2 paragraphs away from the reference
        start = None
        for om in re.finditer(OPEN_Q, region):
            if region[om.start():].count("</p>") <= 2:
                start = seg_start + om.start()
                break
        if start is None:
            continue

        # end of the Arabic part
        tail = md_text[start + 1:ref_start]
        stops = [tail.find(x) for x in ("</p>", "\n", "“", '"', "<i>", "<br")]
        stops = [p for p in stops if p >= 0]
        ar_end = start + 1 + (min(stops) if stops else len(tail))
        arabic_slice = md_text[start:ar_end]
        close = arabic_slice.find(CLOSE_Q)
        if close >= 0:
            ar_end = start + close + 1
            arabic_slice = md_text[start:ar_end]

        surah = int(m.group("s"))
        ayahs = parse_ayahs(m.group("a"))
        ref_txt = f"{surah}:{m.group('a').strip()}"
        rec = dict(start=start, end=ar_end, old=arabic_slice, new=None, ref=ref_txt,
                   score=0.0, status="", apply=False)

        tokens = [t for t in re.split(r"\s+", arabic_slice.strip(OPEN_Q + CLOSE_Q + " "))
                  if skeleton(t)]
        if not ayahs or not tokens:
            rec["status"] = "no ayah/arabic"
            results.append(rec)
            continue

        words = []
        missing = False
        for a in ayahs:
            txt = get_ayah(conn, surah, a)
            if txt is None:
                missing = True
                break
            words.extend(ayah_words(txt))
        if missing:
            rec["status"] = "ayah not in DB"
            results.append(rec)
            continue

        score, i, j = best_segment(tokens, words)
        seg = " ".join(d for d, _ in words[i:j])
        seg = strip_waqf_edges(seg)
        rec["score"] = score
        rec["new"] = f"{OPEN_Q}{seg}{CLOSE_Q}"
        if rec["new"] == rec["old"]:
            rec["status"] = "already correct"
        elif only_low:
            # replace ONLY quotes whose score is below the threshold
            if score < min_score:
                rec["status"] = "LOW -> replace"
                rec["apply"] = True
            else:
                rec["status"] = "HIGH -> keep"
        elif score >= min_score:
            rec["status"] = "OK"
            rec["apply"] = True
        else:
            rec["status"] = "LOW score"
        results.append(rec)
    return results


def apply_results(md_text: str, results):
    for r in sorted(results, key=lambda r: r["start"], reverse=True):
        if r["apply"] and r["new"]:
            md_text = md_text[:r["start"]] + r["new"] + md_text[r["end"]:]
    return md_text


def corrected_path(path: str) -> str:
    base, ext = os.path.splitext(path)
    return f"{base}_corrected{ext or '.txt'}"


def read_text(path):
    with open(path, "r", encoding="utf-8") as f:
        return f.read()


def write_text(path, text):
    with open(path, "w", encoding="utf-8", newline="") as f:
        f.write(text)


# ------------------------------------------------------------------------- GUI
def run_gui():
    import tkinter as tk
    from tkinter import ttk, filedialog, messagebox

    root = tk.Tk()
    root.title("Qur'an Quote Corrector")
    root.geometry("1100x620")

    md_var = tk.StringVar()
    db_var = tk.StringVar()
    out_var = tk.StringVar()
    thr_var = tk.DoubleVar(value=0.90)
    low_var = tk.BooleanVar(value=True)
    state = {"text": "", "results": []}

    def pick_md():
        p = filedialog.askopenfilename(filetypes=[("Text", "*.txt"), ("All", "*.*")])
        if p:
            md_var.set(p)
            out_var.set(corrected_path(p))

    def pick_db():
        p = filedialog.askopenfilename(filetypes=[("SQLite", "*.db *.sqlite *.sqlite3"), ("All", "*.*")])
        if p:
            db_var.set(p)

    def pick_out():
        p = filedialog.asksaveasfilename(defaultextension=".txt", initialfile=os.path.basename(out_var.get()))
        if p:
            out_var.set(p)

    def refresh_row(iid):
        r = state["results"][int(iid)]
        tree.item(iid, values=("✓" if r["apply"] else "✗", r["ref"], f"{r['score']:.2f}",
                               r["status"], r["old"].replace("\n", " "),
                               (r["new"] or "").replace("\n", " ")))

    def process():
        if not md_var.get() or not db_var.get():
            messagebox.showwarning("Missing", "Choose the .txt file and quran.db first.")
            return
        try:
            state["text"] = read_text(md_var.get())
            conn = sqlite3.connect(db_var.get())
            state["results"] = analyze(state["text"], conn, thr_var.get(), low_var.get())
            conn.close()
        except Exception as e:
            messagebox.showerror("Error", str(e))
            return
        tree.delete(*tree.get_children())
        for k in range(len(state["results"])):
            tree.insert("", "end", iid=str(k))
            refresh_row(str(k))
        n_ok = sum(r["apply"] for r in state["results"])
        status.set(f"{len(state['results'])} quotes found, {n_ok} will be corrected. "
                   "Double-click a row to toggle ✓/✗, then Save.")

    def toggle(_e):
        iid = tree.focus()
        if iid:
            r = state["results"][int(iid)]
            if r["new"]:
                r["apply"] = not r["apply"]
                refresh_row(iid)

    def show_detail(_e=None):
        iid = tree.focus()
        if iid:
            r = state["results"][int(iid)]
            detail.config(state="normal")
            detail.delete("1.0", "end")
            detail.insert("end", f"OLD: {r['old']}\nNEW: {r['new']}")
            detail.config(state="disabled")

    def save():
        if not state["results"]:
            messagebox.showinfo("Nothing", "Press 'Analyze' first.")
            return
        out = out_var.get() or corrected_path(md_var.get())
        write_text(out, apply_results(state["text"], state["results"]))
        n = sum(r["apply"] for r in state["results"])
        messagebox.showinfo("Saved", f"{n} quotes corrected.\n{out}")

    f = ttk.Frame(root, padding=8)
    f.pack(fill="x")
    for r, (lbl, var, cmd) in enumerate([("Markdown file", md_var, pick_md),
                                         ("quran.db", db_var, pick_db),
                                         ("Output file", out_var, pick_out)]):
        ttk.Label(f, text=lbl, width=14).grid(row=r, column=0, sticky="w")
        ttk.Entry(f, textvariable=var).grid(row=r, column=1, sticky="ew", padx=4, pady=2)
        ttk.Button(f, text="Browse…", command=cmd).grid(row=r, column=2)
    f.columnconfigure(1, weight=1)
    ttk.Label(f, text="Score threshold").grid(row=3, column=0, sticky="w")
    ttk.Spinbox(f, from_=0.0, to=1.0, increment=0.05, textvariable=thr_var, width=6).grid(row=3, column=1, sticky="w", padx=4)
    ttk.Checkbutton(f, text="Replace ONLY low scores (below this value)", variable=low_var).grid(row=4, column=1, sticky="w", padx=4)
    ttk.Button(f, text="1. Analyze", command=process).grid(row=3, column=2)
    ttk.Button(f, text="2. Save corrected .md", command=save).grid(row=4, column=2, pady=4)

    cols = ("apply", "ref", "score", "status", "old", "new")
    tree = ttk.Treeview(root, columns=cols, show="headings", height=14)
    for c, w in zip(cols, (50, 80, 60, 110, 420, 420)):
        tree.heading(c, text=c.upper())
        tree.column(c, width=w, anchor="w" if c in ("old", "new") else "center")
    tree.pack(fill="both", expand=True, padx=8)
    tree.bind("<Double-1>", toggle)
    tree.bind("<<TreeviewSelect>>", show_detail)

    detail = tk.Text(root, height=5, wrap="word", state="disabled", font=("Liberation Mono", 14))
    detail.pack(fill="x", padx=8, pady=4)
    status = tk.StringVar(value="Ready.")
    ttk.Label(root, textvariable=status).pack(anchor="w", padx=8, pady=(0, 6))
    root.mainloop()


def run_cli(md_path, db_path):
    conn = sqlite3.connect(db_path)
    text = read_text(md_path)
    res = analyze(text, conn)  # default: only scores < 0.90 are replaced
    for r in res:
        print(f"[{r['ref']:>8}] {r['score']:.2f} {r['status']:<16} {r['old']}  ->  {r['new']}")
    out = corrected_path(md_path)
    write_text(out, apply_results(text, res))
    print("written:", out)


if __name__ == "__main__":
    if len(sys.argv) == 3:
        run_cli(sys.argv[1], sys.argv[2])
    else:
        run_gui()
