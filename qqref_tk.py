#!/usr/bin/env python3
"""Quick Qur'an Ref (desktop) — a Tkinter port of the QQRef Android/PyQt6 app.

All data comes from quran.db:
    suratinfo, ayah, word      -> surah list, verses, word-by-word
    dict (+ word.rootletters)  -> root words (Kata Dasar)
    bookmark                   -> created on first run, holds user bookmarks

Usage:  python3 qqref_tk.py [path/to/quran.db]
"""
import bisect
import ctypes
import os
import re
import sqlite3
import sys
import tkinter as tk
from tkinter import font as tkfont
from tkinter import messagebox, simpledialog, ttk

HERE = os.path.dirname(os.path.abspath(__file__))
AR_FAMILY = "LPMQ Isep Misbah"
FONT_FILES = [os.path.join(HERE, "lpmq.ttf"), os.path.join(HERE, "src/main/res/font/lpmq.ttf")]

AR_PT = 22          # verse text
AR_WORD_PT = 20     # word-by-word
AR_INLINE_PT = 16   # Arabic inside Indonesian text
LATIN_PT = 12       # translations and dictionary text
WTR_PT = 10         # word meaning under each word (per kata)
SMALL_PT = 10       # footnotes, references

BASMALAH = "بِسْمِ اللّٰهِ الرَّحْمٰنِ الرَّحِيْمِ"
BASMALAH_TR = "Dengan nama Allah Yang Maha Pengasih lagi Maha Penyayang."

AR_CHARS = "؀-ۿݐ-ݿࢠ-ࣿﭐ-﷿ﹰ-﻿"
AR_RUN = re.compile(rf"[{AR_CHARS}]+(?:[\s‌‍،؛\-–]+[{AR_CHARS}]+)*")
HAS_AR = re.compile(rf"[{AR_CHARS}]")

THEMES = {
    False: dict(
        bg="#ffffff", fg="#000000", subbg="#f3f3f3", border="#cccccc",
        quran=("#3c8d5a", "#e3f2e7"),
        hadith=("#c8952e", "#faefd6"),
        poem=("#8a6cbf", "#ece5f6"),
        mark="#ffe08a", link="#1a5fb4"
    ),
    True: dict(
        bg="#1e1e1e", fg="#ffffff", subbg="#2b2b2b", border="#444444",
        quran=("#4caf75", "#1d3527"),
        hadith=("#d6a54a", "#3a2f1a"),
        poem=("#a58ad6", "#2c2540"),
        mark="#7a5c00", link="#62a0ea"
    ),
}


# ---------------------------------------------------------------- helpers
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


def load_custom_font(font_path):
    """Best-effort cross-platform private font loader for Windows/Linux."""
    if not os.path.exists(font_path):
        return
    if sys.platform == "win32":
        FR_PRIVATE = 0x10
        ctypes.windll.gdi32.AddFontResourceExW(font_path, FR_PRIVATE, 0)
    elif sys.platform.startswith("linux"):
        try:
            ctypes.CDLL("libfontconfig.so.1").FcConfigAppFontAddFile(None, font_path.encode("utf-8"))
        except Exception:
            pass


# ---------------------------------------------------------------- data layer
class QuranDB:
    def __init__(self, path):
        self.con = sqlite3.connect(path)
        self.con.execute("""CREATE TABLE IF NOT EXISTS bookmark (
            surahid INTEGER NOT NULL, ayahnumber INTEGER NOT NULL, description TEXT,
            PRIMARY KEY (surahid, ayahnumber))""")
        self.con.commit()
        cols = [r[1] for r in self.con.execute("PRAGMA table_info(word)")]
        self.war = "COALESCE(wordar_kemenag, wordar)" if "wordar_kemenag" in cols else "wordar"
        self.surahs = [dict(id=r[0], name=r[1], ar=(r[2] or "").strip(), arti=r[3], count=r[4], juz=r[5])
                       for r in self.con.execute(
                "SELECT id, suratname, surattext, suratterjemahan, countayat, juz FROM suratinfo ORDER BY id")]
        roots = [r[0] for r in self.con.execute("SELECT DISTINCT rootletters FROM word WHERE rootletters <> ''")]
        roots += [r[0] for r in self.con.execute("SELECT DISTINCT root FROM dict WHERE root IS NOT NULL")]
        self.root_by_key = {arabic_key(r): r for r in roots}
        self.root_by_headword = {}
        for hw, root in self.con.execute("SELECT headword, root FROM dict WHERE root IS NOT NULL"):
            for part in re.split(r"\s+(?:dan|atau)\s+|\s*/\s*", hw):
                k = arabic_key(part)
                self.root_by_headword.setdefault(k, root)
                if k.startswith("ال") and len(k) > 3:
                    self.root_by_headword.setdefault(k[2:], root)

    def surah(self, no):
        return self.surahs[no - 1]

    def most_similar_surah(self, name):
        name = name.lower()
        bare = re.sub(r"^(?:a[a-z]|ali)[-' ]+|[^a-z]", "", name)
        best, score = None, 0.0
        for s in self.surahs:
            full = s["name"].lower()
            sim = max(similarity(name, full), similarity(bare, re.sub(r"^(?:a[a-z]|ali)[-' ]+|[^a-z]", "", full)))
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

    def word(self, wid):
        r = self.con.execute(f"SELECT id, surahid, ayahnumber, position, {self.war}, translateindo, rootletters "
                             "FROM word WHERE id=?", (wid,)).fetchone()
        return dict(id=r[0], surah=r[1], ayah=r[2], pos=r[3], ar=r[4], tr=r[5], root=r[6]) if r else None

    def resolve_root(self, text):
        k = arabic_key(text)
        return self.root_by_key.get(k) or self.root_by_headword.get(k)

    def dict_entries(self, root):
        return self.con.execute("SELECT headword, id_trans, body FROM dict WHERE root=? ORDER BY rowid",
                                (root,)).fetchall()

    def occurrences(self, root):
        return self.con.execute(f"SELECT id, surahid, ayahnumber, position, {self.war}, translateindo FROM word "
                                "WHERE rootletters=? ORDER BY id", (root,)).fetchall()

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


# ---------------------------------------------------------------- scrollable helper
class ScrolledText(ttk.Frame):
    """Read-only tk.Text bundled with a vertical scrollbar and smooth mouse-wheel support."""

    def __init__(self, parent, **kwargs):
        super().__init__(parent)
        self.text = tk.Text(self, wrap="word", relief="flat", borderwidth=0, highlightthickness=0, **kwargs)
        self.vsb = ttk.Scrollbar(self, orient="vertical", command=self.text.yview)
        self.text.configure(yscrollcommand=self.vsb.set)
        self.text.pack(side="left", fill="both", expand=True)
        self.vsb.pack(side="right", fill="y")
        self.text.configure(state="disabled")
        self._bind_wheel(self.text)

    def _bind_wheel(self, widget):
        widget.bind("<MouseWheel>", self._on_mousewheel, add="+")
        widget.bind("<Button-4>", lambda e: self.text.yview_scroll(-3, "units"), add="+")
        widget.bind("<Button-5>", lambda e: self.text.yview_scroll(3, "units"), add="+")

    def _on_mousewheel(self, event):
        delta = -1 * int(event.delta / 120) if abs(event.delta) >= 120 else (-1 if event.delta > 0 else 1)
        self.text.yview_scroll(delta, "units")
        return "break"


# ---------------------------------------------------------------- verse view
class VerseView(ScrolledText):
    """Shows a list of ayahs (whole or word-by-word) using a tk.Text widget."""

    def __init__(self, parent, main, show_labels=True):
        super().__init__(parent, padx=14, pady=10, cursor="arrow")
        self.main = main
        self.show_labels = show_labels
        self.ayah_list = []
        self.by_word = False
        self.highlight = None
        self._anchor_lines = []
        self._anchor_ayah = []
        self._last_width = 0
        self._resize_after = None

        self.f_ar = tkfont.Font(family=main.ar_family, size=AR_PT)
        self.f_war = tkfont.Font(family=main.ar_family, size=AR_WORD_PT)
        self.f_wtr = tkfont.Font(family=main.latin_family, size=WTR_PT)
        self.f_tr = tkfont.Font(family=main.latin_family, size=LATIN_PT)
        self.f_lbl = tkfont.Font(family=main.latin_family, size=SMALL_PT, weight="bold")

        self._setup_tags()
        self.text.bind("<Configure>", self._on_configure)
        self.text.bind("<Button-3>", self._on_right_click)
        if sys.platform == "darwin":
            self.text.bind("<Button-2>", self._on_right_click)

    def _setup_tags(self):
        t = self.main.theme
        self.text.configure(bg=t["bg"], fg=t["fg"], selectbackground="#3584e4", selectforeground="#ffffff")
        self.text.tag_configure("ar", font=self.f_ar, justify="right", spacing1=4, spacing3=4, foreground=t["fg"])
        self.text.tag_configure("tr", font=self.f_tr, justify="left", spacing1=2, spacing3=14, foreground=t["fg"])
        self.text.tag_configure("label", font=self.f_lbl, foreground=t["link"], spacing1=6, spacing3=2)
        self.text.tag_configure("word_line", justify="right", spacing1=2, spacing3=2)

    def show_ayahs(self, ayahs, by_word, highlight=None, scroll_to=None):
        self.ayah_list, self.by_word, self.highlight = ayahs, by_word, highlight
        self._render()
        if scroll_to is not None:
            self.scroll_to(*scroll_to)

    def _insert_word_cards(self, words, num_suffix):
        avail = max(240, self.text.winfo_width() - 48)
        rows, row, used = [], [], 0
        for n, w in enumerate(words):
            ar = w["ar"] + (num_suffix if n == len(words) - 1 else "")
            tr_txt = w["tr"] or ""
            width = max(self.f_war.measure(ar), min(self.f_wtr.measure(tr_txt), 180)) + 20
            if row and used + width > avail:
                rows.append(row)
                row, used = [], 0
            row.append((w, ar, width))
            used += width
        if row:
            rows.append(row)

        t = self.main.theme
        for r in rows:
            row_frame = tk.Frame(self.text, bg=t["bg"])
            # Pack right-to-left
            for w, ar, width in r:
                is_hl = (w["id"] == self.highlight and w["id"] != 0)
                card_bg = t["mark"] if is_hl else t["bg"]
                card = tk.Frame(row_frame, bg=card_bg, padx=6, pady=3)
                card.pack(side="right", anchor="n")

                lbl_ar = tk.Label(card, text=ar, font=self.f_war, bg=card_bg, fg=t["fg"], justify="center")
                lbl_ar.pack(anchor="center")

                lbl_tr = tk.Label(card, text=w["tr"] or "", font=self.f_wtr, bg=card_bg, fg=t["fg"],
                                  wraplength=175, justify="center")
                lbl_tr.pack(anchor="center")

                if w["id"]:
                    for widget in (card, lbl_ar, lbl_tr):
                        widget.configure(cursor="hand2")
                        widget.bind("<Button-1>", lambda e, wid=w["id"]: self.main.show_root_dialog(wid))
                for widget in (card, lbl_ar, lbl_tr):
                    self._bind_wheel(widget)

            self.text.window_create("end", window=row_frame)
            self.text.insert("end", "\n", "word_line")

    def _render(self):
        self._setup_tags()
        # Destroy previous embedded word frames cleanly
        for child in list(self.text.winfo_children()):
            child.destroy()

        self.text.configure(state="normal")
        self.text.delete("1.0", "end")
        self._anchor_lines, self._anchor_ayah = [], []

        for idx, a in enumerate(self.ayah_list):
            line_no = int(self.text.index("end-1c").split(".")[0])
            self._anchor_lines.append(line_no)
            self._anchor_ayah.append((a["surah"], a["no"]))

            num = f'({ar_num(a["no"])})' if a["no"] > 0 else ""
            if self.show_labels and a["surah"] > 0:
                name = self.main.db.surah(a["surah"])["name"]
                tag_name = f"lbl_{idx}"
                self.text.insert("end", f'{name}({a["surah"]}):{a["no"]}\n', ("label", tag_name))
                self.text.tag_bind(tag_name, "<Button-1>",
                                   lambda e, s=a["surah"], no=a["no"]: self.main.open_surah(s, no))
                self.text.tag_bind(tag_name, "<Enter>", lambda e: self.text.configure(cursor="hand2"))
                self.text.tag_bind(tag_name, "<Leave>", lambda e: self.text.configure(cursor="arrow"))

            if self.by_word and a["words"]:
                self._insert_word_cards(a["words"], num)
            else:
                self.text.insert("end", f'{a["ar"]}{num}\n', "ar")

            self.text.insert("end", f'{a["tr"]}\n', "tr")

        self.text.configure(state="disabled")
        self._last_width = self.text.winfo_width()

    def ayah_at_index(self, index_str):
        if not self._anchor_lines:
            return None
        line = int(self.text.index(index_str).split(".")[0])
        i = bisect.bisect_right(self._anchor_lines, line) - 1
        return self._anchor_ayah[i] if i >= 0 else None

    def top_ayah(self):
        return self.ayah_at_index("@10,10")

    def scroll_to(self, s, a):
        for (as_, aa), line in zip(self._anchor_ayah, self._anchor_lines):
            if (as_, aa) == (s, a):
                self.text.see(f"{line}.0")
                # Align to top of viewport
                self.text.yview(f"{line}.0")
                break

    def _on_configure(self, event):
        if self.by_word and abs(event.width - self._last_width) > 30:
            if self._resize_after:
                self.after_cancel(self._resize_after)
            self._resize_after = self.after(220, self._rewrap)

    def restyle(self):
        if self.ayah_list:
            self._rewrap()
        else:
            self._setup_tags()

    def _rewrap(self):
        top = self.top_ayah()
        self._render()
        if top:
            self.scroll_to(*top)

    def _on_right_click(self, event):
        found = self.ayah_at_index(f"@{event.x},{event.y}")
        menu = tk.Menu(self, tearoff=0)
        try:
            sel = self.text.get("sel.first", "sel.last")
            if sel:
                menu.add_command(label="Salin teks terpilih", command=lambda: self.main.copy_text(sel))
        except tk.TclError:
            pass
        if found and found[0] > 0:
            s, a = found
            if menu.index("end") is not None:
                menu.add_separator()
            menu.add_command(label=f"Tambah bookmark {s}:{a}",
                             command=lambda: self.main.add_bookmark_dialog(s, a))
            menu.add_command(label=f"Salin ayat {s}:{a}",
                             command=lambda: self.main.copy_ayah(s, a))
        if menu.index("end") is not None:
            menu.tk_popup(event.x_root, event.y_root)


# ---------------------------------------------------------------- dictionary browser
_QURAN_LINE = re.compile(r"^\{(.*)\}[\s.,;:]*$")
_HADITH_LINE = re.compile(r"^\(\((.*)\)\)[\s.,;:]*$")
_POEM_LINE = re.compile(r"^<(.*)>[\s.,;:]*$")
_FOOTNOTE = re.compile(r"^(\d{1,3})\s+(?=[A-Za-z‘'“\"(])")
_QS_REF = re.compile(r"(\(QS\.[^)]*\)?)")
_FN_REF = re.compile(r"(?<=[”\".,;:)a-z])(\d{1,2})(?=[\s,.;:]|$)")
_INLINE_Q = re.compile(r"\{([^{}]+)\}")
_INLINE_H = re.compile(r"\(\(([^()]+)\)\)")


class DictBrowser(ScrolledText):
    """Rich-text dictionary viewer in Tkinter Text with quote boxes, inline Arabic, and footnotes."""

    def __init__(self, parent, main):
        super().__init__(parent, padx=14, pady=10, cursor="arrow")
        self.main = main
        self._entries = []
        self._root = None
        self._header_glosses = None
        self._empty_msg = None

        self.f_txt = tkfont.Font(family=main.latin_family, size=LATIN_PT)
        self.f_bold = tkfont.Font(family=main.latin_family, size=LATIN_PT, weight="bold")
        self.f_italic = tkfont.Font(family=main.latin_family, size=LATIN_PT, slant="italic")
        self.f_idtrans = tkfont.Font(family=main.latin_family, size=LATIN_PT + 2, weight="bold")
        self.f_fn = tkfont.Font(family=main.latin_family, size=SMALL_PT)
        self.f_sup = tkfont.Font(family=main.latin_family, size=SMALL_PT - 2)
        self.f_boxlbl = tkfont.Font(family=main.latin_family, size=SMALL_PT - 1, weight="bold")
        self.f_ar_in = tkfont.Font(family=main.ar_family, size=AR_INLINE_PT)
        self.f_ar_box = tkfont.Font(family=main.ar_family, size=AR_PT - 2)
        self.f_hw = tkfont.Font(family=main.ar_family, size=AR_PT + 4)

        self._setup_tags()

    def _setup_tags(self):
        t = self.main.theme
        self.text.configure(bg=t["bg"], fg=t["fg"])
        self.text.tag_configure("txt", font=self.f_txt, spacing1=3, spacing3=3, foreground=t["fg"])
        self.text.tag_configure("italic", font=self.f_italic, foreground=t["fg"])
        self.text.tag_configure("fn", font=self.f_fn, spacing1=2, spacing3=2, foreground=t["fg"])
        self.text.tag_configure("sup", font=self.f_sup, offset=4, foreground=t["fg"])
        self.text.tag_configure("ref", font=self.f_bold, foreground=t["fg"])
        self.text.tag_configure("arin", font=self.f_ar_in, foreground=t["fg"])
        self.text.tag_configure("qin", font=self.f_ar_in, background=t["quran"][1], foreground=t["fg"])
        self.text.tag_configure("hin", font=self.f_ar_in, background=t["hadith"][1], foreground=t["fg"])
        self.text.tag_configure("headword", font=self.f_hw, justify="right", spacing1=4, foreground=t["fg"])
        self.text.tag_configure("idtrans", font=self.f_idtrans, spacing1=2, spacing3=6, foreground=t["fg"])

    def set_entries(self, entries, root=None, header_glosses=None, empty_msg=None):
        self._entries = entries
        self._root = root
        self._header_glosses = header_glosses
        self._empty_msg = empty_msg
        self.render()

    def restyle(self):
        pos = self.text.yview()[0]
        self.render()
        self.text.yview_moveto(pos)

    def _insert_rich_text(self, line, base_tag="txt"):
        """Tokenize inline {quran}, ((hadith)), Arabic runs, (QS. ...), and footnote numbers."""
        # Split by inline {quran} or ((hadith)) first
        token_re = re.compile(r"(\{[^{}]+\}|\(\([^()]+\)\))")
        parts = token_re.split(line)
        for part in parts:
            if not part:
                continue
            if part.startswith("{") and part.endswith("}"):
                self.text.insert("end", f"﴿{part[1:-1]}﴾", (base_tag, "qin"))
            elif part.startswith("((") and part.endswith("))"):
                self.text.insert("end", part, (base_tag, "hin"))
            else:
                # Split by Arabic runs
                pos = 0
                for m in AR_RUN.finditer(part):
                    if m.start() > pos:
                        self._insert_latin_segment(part[pos:m.start()], base_tag)
                    self.text.insert("end", m.group(0), (base_tag, "arin"))
                    pos = m.end()
                if pos < len(part):
                    self._insert_latin_segment(part[pos:], base_tag)

    def _insert_latin_segment(self, seg, base_tag):
        pos = 0
        for m in _QS_REF.finditer(seg):
            if m.start() > pos:
                self._insert_with_footnotes(seg[pos:m.start()], base_tag)
            self.text.insert("end", m.group(0), (base_tag, "ref"))
            pos = m.end()
        if pos < len(seg):
            self._insert_with_footnotes(seg[pos:], base_tag)

    def _insert_with_footnotes(self, seg, base_tag):
        pos = 0
        for m in _FN_REF.finditer(seg):
            if m.start() > pos:
                self.text.insert("end", seg[pos:m.start()], base_tag)
            self.text.insert("end", m.group(1), (base_tag, "sup"))
            pos = m.end()
        if pos < len(seg):
            self.text.insert("end", seg[pos:], base_tag)

    def _insert_box(self, kind, ar_lines, tr_lines):
        t = self.main.theme
        bar, bg = t[kind]
        label = {"quran": "Al-Qur'an", "hadith": "Hadits", "poem": "Syair"}[kind]
        align = "center" if kind == "poem" else "right"
        anchor = "center" if kind == "poem" else "e"

        outer = tk.Frame(self.text, bg=bg)
        stripe = tk.Frame(outer, bg=bar, width=4)
        stripe.pack(side="left", fill="y")
        body = tk.Frame(outer, bg=bg, padx=10, pady=6)
        body.pack(side="left", fill="both", expand=True)

        lbl = tk.Label(body, text=label, font=self.f_boxlbl, bg=bg, fg=t["fg"], anchor="w")
        lbl.pack(fill="x")

        ar_labels = []
        for a in ar_lines:
            al = tk.Label(body, text=a, font=self.f_ar_box, bg=bg, fg=t["fg"],
                          justify=align, anchor=anchor, wraplength=620)
            al.pack(fill="x", pady=(2, 2))
            ar_labels.append(al)

        tr_labels = []
        for tr in tr_lines:
            fnt = self.f_italic if kind == "poem" else self.f_txt
            tl = tk.Label(body, text=tr, font=fnt, bg=bg, fg=t["fg"],
                          justify="center" if kind == "poem" else "left",
                          anchor="center" if kind == "poem" else "w", wraplength=620)
            tl.pack(fill="x", pady=(2, 2))
            tr_labels.append(tl)

        for w in [outer, stripe, body, lbl] + ar_labels + tr_labels:
            self._bind_wheel(w)

        def _sync_width(e, f=outer, arl=ar_labels, trl=tr_labels):
            w = max(260, self.text.winfo_width() - 40)
            f.configure(width=w)
            for item in arl + trl:
                item.configure(wraplength=w - 32)

        self.text.bind("<Configure>", _sync_width, add="+")
        self.text.insert("end", "\n")
        self.text.window_create("end", window=outer)
        self.text.insert("end", "\n")

    def _insert_body(self, body):
        lines = [l.strip() for l in (body or "").split("\n")]
        box, i = None, 0

        def flush():
            nonlocal box
            if box:
                self._insert_box(*box)
                box = None

        while i < len(lines):
            s = lines[i]
            i += 1
            if not s:
                continue
            if s == "{":
                buf = []
                while i < len(lines) and not lines[i].endswith("}"):
                    buf.append(lines[i])
                    i += 1
                if i < len(lines):
                    buf.append(lines[i].rstrip("}"))
                    i += 1
                s = "{" + " ".join(buf) + "}"

            for kind, pat in (("quran", _QURAN_LINE), ("hadith", _HADITH_LINE), ("poem", _POEM_LINE)):
                m = pat.match(s)
                if m:
                    if box and box[0] == kind and not box[2]:
                        box[1].append(m.group(1))
                    else:
                        flush()
                        box = [kind, [m.group(1)], []]
                    break
            else:
                if box and box[0] in ("quran", "hadith") and s[:1] in "“\"":
                    box[2].append(s)
                    continue
                if box and box[0] == "poem":
                    if not box[2] and (s == "*" or not re.sub(rf"[{AR_CHARS}\s*.,]", "", s)):
                        if s != "*":
                            box[1].append(s)
                        continue
                    if not box[2] and not HAS_AR.search(s) and len(s) < 400:
                        box[2].append(s)
                        continue
                flush()
                m = _FOOTNOTE.match(s)
                if m:
                    self.text.insert("end", m.group(1), ("fn", "sup"))
                    self.text.insert("end", " ", "fn")
                    self._insert_rich_text(s[m.end():], "fn")
                    self.text.insert("end", "\n", "fn")
                else:
                    self._insert_rich_text(s, "txt")
                    self.text.insert("end", "\n", "txt")
        flush()

    def render(self):
        self._setup_tags()
        for child in list(self.text.winfo_children()):
            child.destroy()

        self.text.configure(state="normal")
        self.text.delete("1.0", "end")

        if self._header_glosses:
            self.text.insert("end", f"{self._header_glosses}\n", "idtrans")
            sep = ttk.Separator(self.text, orient="horizontal")
            self.text.window_create("end", window=sep)
            self.text.insert("end", "\n")

        if not self._entries:
            msg = self._empty_msg or (
                f'Belum ada entri kamus untuk akar {self._root}.' if self._root else "Belum ada entri kamus."
            )
            self.text.insert("end", msg + "\n", ("txt", "italic"))
            self.text.configure(state="disabled")
            return

        for n, (hw, trans, body) in enumerate(self._entries):
            if n:
                self.text.insert("end", "─" * 48 + "\n", "txt")
            self.text.insert("end", f"{hw}\n", "headword")
            self.text.insert("end", f"{trans}\n", "idtrans")
            self._insert_body(body)

        self.text.configure(state="disabled")


# ---------------------------------------------------------------- tabs
class SurahListTab(ttk.Frame):
    def __init__(self, parent, main):
        super().__init__(parent, padding=8)
        self.main = main

        top = ttk.Frame(self)
        top.pack(fill="x", pady=(0, 6))

        ttk.Label(top, text="Nomor:").pack(side="left")
        self.ed_no = ttk.Entry(top, width=10)
        self.ed_no.pack(side="left", padx=(4, 10))

        ttk.Label(top, text="Nama:").pack(side="left")
        self.ed_name = ttk.Entry(top)
        self.ed_name.pack(side="left", fill="x", expand=True, padx=(4, 8))

        btn = ttk.Button(top, text="Buka", command=self._on_open_btn)
        btn.pack(side="left")

        # Treeview table
        table_frame = ttk.Frame(self)
        table_frame.pack(fill="both", expand=True)

        cols = ("no", "nama", "arti", "ayat", "juz")
        self.tree = ttk.Treeview(table_frame, columns=cols, show="headings", selectmode="browse")
        self.tree.heading("no", text="No")
        self.tree.heading("nama", text="Nama")
        self.tree.heading("arti", text="Arti")
        self.tree.heading("ayat", text="Ayat")
        self.tree.heading("juz", text="Juz")

        self.tree.column("no", width=55, anchor="center", stretch=False)
        self.tree.column("nama", width=260, anchor="w", stretch=True)
        self.tree.column("arti", width=260, anchor="w", stretch=True)
        self.tree.column("ayat", width=65, anchor="center", stretch=False)
        self.tree.column("juz", width=90, anchor="center", stretch=False)

        vsb = ttk.Scrollbar(table_frame, orient="vertical", command=self.tree.yview)
        self.tree.configure(yscrollcommand=vsb.set)
        self.tree.pack(side="left", fill="both", expand=True)
        vsb.pack(side="right", fill="y")

        for s in main.db.surahs:
            self.tree.insert("", "end", iid=str(s["id"]), values=(
                s["id"], f'{s["name"]}   {s["ar"]}', s["arti"], s["count"], s["juz"]
            ))

        self.tree.bind("<<TreeviewSelect>>", self._on_select)
        self.tree.bind("<Double-1>", self._on_double_click)
        self.ed_no.bind("<Return>", lambda e: self.by_number())
        self.ed_name.bind("<Return>", lambda e: self.by_name())

    def _on_select(self, _event):
        sel = self.tree.selection()
        if sel:
            self._sync(int(sel[0]), select_tree=False)

    def _on_double_click(self, _event):
        sel = self.tree.selection()
        if sel:
            self.main.open_surah(int(sel[0]), 1)

    def _on_open_btn(self):
        if self.focus_get() == self.ed_name or (self.ed_name.get().strip() and not self.ed_no.get().strip()):
            self.by_name()
        else:
            self.by_number()

    def _sync(self, no, select_tree=True):
        s = self.main.db.surah(no)
        self.ed_no.delete(0, "end")
        self.ed_no.insert(0, str(no))
        self.ed_name.delete(0, "end")
        self.ed_name.insert(0, s["name"])
        if select_tree:
            iid = str(no)
            self.tree.selection_set(iid)
            self.tree.see(iid)

    def by_number(self):
        t = self.ed_no.get().strip()
        if not t.isdigit() or not 1 <= int(t) <= 114:
            self.main.error(f"Nomor surat {t}. Nomor surat harus antara 1-114")
            return
        self._sync(int(t))
        self.main.open_surah(int(t), 1)

    def by_name(self):
        s = self.main.db.most_similar_surah(self.ed_name.get().strip())
        if not s:
            self.main.error(f"Nama surat {self.ed_name.get()} tidak ditemukan")
            return
        self._sync(s["id"])
        self.main.open_surah(s["id"], 1)


class SurahTab(ttk.Frame):
    def __init__(self, parent, main):
        super().__init__(parent, padding=8)
        self.main = main
        self.surah_no = 1

        top = ttk.Frame(self)
        top.pack(fill="x", pady=(0, 6))

        ttk.Label(top, text="Surat:").pack(side="left")
        self.surah_choices = [f'{s["id"]}. {s["name"]} ({s["arti"]})' for s in main.db.surahs]
        self.cb = ttk.Combobox(top, values=self.surah_choices, state="readonly", width=34)
        self.cb.pack(side="left", padx=(4, 10))

        ttk.Label(top, text="Ayat:").pack(side="left")
        self.spin_var = tk.IntVar(value=1)
        self.spin = ttk.Spinbox(top, from_=1, to=7, textvariable=self.spin_var, width=6)
        self.spin.pack(side="left", padx=(4, 6))

        btn = ttk.Button(top, text="Ke ayat", command=self._jump_ayah)
        btn.pack(side="left", padx=(0, 10))

        self.chk_var = tk.BooleanVar(value=False)
        self.chk = ttk.Checkbutton(top, text="Per kata", variable=self.chk_var, command=self._toggle)
        self.chk.pack(side="left")

        self.view = VerseView(self, main, show_labels=False)
        self.view.pack(fill="both", expand=True)

        self.cb.bind("<<ComboboxSelected>>", lambda e: self.show_surah(self.cb.current() + 1, 1))
        self.spin.bind("<Return>", lambda e: self._jump_ayah())

    def _jump_ayah(self):
        try:
            val = int(self.spin_var.get())
            self.view.scroll_to(self.surah_no, val)
        except (ValueError, tk.TclError):
            pass

    def show_surah(self, no, ayah=1, highlight=None):
        self.surah_no = no
        s = self.main.db.surah(no)
        self.cb.current(no - 1)
        self.spin.configure(to=s["count"])
        self.spin_var.set(max(1, ayah))
        ayahs = self.main.db.ayahs(no, with_words=self.chk_var.get())
        if no not in (1, 9):
            ayahs.insert(0, dict(id=0, surah=0, no=0, ar=BASMALAH, tr=BASMALAH_TR,
                                 words=[dict(id=0, ar=BASMALAH, tr="", root="")]))
        self.view.show_ayahs(ayahs, self.chk_var.get(), highlight,
                             scroll_to=(no, ayah) if ayah > 1 else None)

    def _toggle(self):
        top = self.view.top_ayah()
        ayah = top[1] if top and top[0] == self.surah_no else 1
        self.show_surah(self.surah_no, ayah, self.view.highlight)


class QueryTab(ttk.Frame):
    def __init__(self, parent, main):
        super().__init__(parent, padding=8)
        self.main = main

        top = ttk.Frame(self)
        top.pack(fill="x", pady=(0, 6))

        ttk.Label(top, text="Ayat:").pack(side="left")
        self.ed = ttk.Entry(top)
        self.ed.pack(side="left", fill="x", expand=True, padx=(4, 8))

        btn = ttk.Button(top, text="Tampilkan", command=self.run)
        btn.pack(side="left", padx=(0, 8))

        self.chk_var = tk.BooleanVar(value=False)
        self.chk = ttk.Checkbutton(top, text="Per kata", variable=self.chk_var, command=self._toggle)
        self.chk.pack(side="left")

        self.view = VerseView(self, main, show_labels=True)
        self.view.pack(fill="both", expand=True)

        hint = ttk.Label(self, text="Contoh: 2:255;3:1-5,7;yasin:1-12  |  Klik label ayat untuk membuka suratnya. Klik kanan untuk salin/bookmark.")
        hint.pack(anchor="w", pady=(6, 0))

        self.ed.bind("<Return>", lambda e: self.run())

    def run(self, keep=None):
        try:
            ayahs = self.main.db.run_query(self.ed.get(), self.chk_var.get())
        except ValueError as ex:
            self.main.error(f"Query Error. {ex}")
            return
        self.view.show_ayahs(ayahs, self.chk_var.get(), scroll_to=keep)

    def _toggle(self):
        if self.ed.get().strip():
            self.run(keep=self.view.top_ayah())


class BookmarkTab(ttk.Frame):
    def __init__(self, parent, main):
        super().__init__(parent, padding=8)
        self.main = main
        self._item_data = {}

        tree_frame = ttk.Frame(self)
        tree_frame.pack(fill="both", expand=True)

        self.tree = ttk.Treeview(tree_frame, show="tree", selectmode="browse")
        vsb = ttk.Scrollbar(tree_frame, orient="vertical", command=self.tree.yview)
        self.tree.configure(yscrollcommand=vsb.set)
        self.tree.pack(side="left", fill="both", expand=True)
        vsb.pack(side="right", fill="y")

        self.tree.tag_configure("top", font=tkfont.Font(family=main.latin_family, size=LATIN_PT, weight="bold"))
        self.tree.tag_configure("ar", font=tkfont.Font(family=main.ar_family, size=16))
        self.tree.tag_configure("tr", font=tkfont.Font(family=main.latin_family, size=LATIN_PT))

        bottom = ttk.Frame(self)
        bottom.pack(fill="x", pady=(6, 0))
        ttk.Label(bottom, text="Klik dua kali untuk membuka. Klik kanan untuk ubah/hapus.").pack(side="left")
        ttk.Button(bottom, text="Hapus semua", command=self.clear_all).pack(side="right")

        self.tree.bind("<Double-1>", self._open)
        self.tree.bind("<Button-3>", self._menu)
        if sys.platform == "darwin":
            self.tree.bind("<Button-2>", self._menu)

        self.refresh()

    def refresh(self):
        for item in self.tree.get_children():
            self.tree.delete(item)
        self._item_data.clear()

        db = self.main.db
        for s, a, desc in db.bookmarks():
            ayah = db.ayahs(s, [a])[0]
            top_id = self.tree.insert("", "end", text=f'{desc} → {db.surah(s)["name"]}({s}):{a}',
                                      open=True, tags=("top",))
            ar_id = self.tree.insert(top_id, "end", text=f'{ayah["ar"]}({ar_num(a)})', tags=("ar",))
            tr_id = self.tree.insert(top_id, "end", text=ayah["tr"], tags=("tr",))
            for iid in (top_id, ar_id, tr_id):
                self._item_data[iid] = (s, a)

    def _open(self, _event):
        sel = self.tree.selection()
        if sel and sel[0] in self._item_data:
            s, a = self._item_data[sel[0]]
            self.main.open_surah(s, a)

    def _menu(self, event):
        iid = self.tree.identify_row(event.y)
        if not iid or iid not in self._item_data:
            return
        self.tree.selection_set(iid)
        s, a = self._item_data[iid]

        menu = tk.Menu(self, tearoff=0)
        menu.add_command(label="Buka", command=lambda: self.main.open_surah(s, a))
        menu.add_command(label="Ubah keterangan", command=lambda: self._edit(s, a))
        menu.add_command(label="Hapus bookmark", command=lambda: self._delete(s, a))
        menu.tk_popup(event.x_root, event.y_root)

    def _edit(self, s, a):
        old = next((d for bs, ba, d in self.main.db.bookmarks() if (bs, ba) == (s, a)), "")
        desc = simpledialog.askstring("Ubah bookmark", f"Keterangan untuk {s}:{a}",
                                      initialvalue=old, parent=self)
        if desc is not None:
            self.main.db.edit_bookmark(s, a, desc)
            self.refresh()
            self.main.status("Bookmark diubah")

    def _delete(self, s, a):
        self.main.db.delete_bookmark(s, a)
        self.refresh()
        self.main.status(f"Bookmark {s}:{a} dihapus")

    def clear_all(self):
        if messagebox.askyesno("Hapus bookmark", "Anda yakin hapus semua bookmarks?", parent=self):
            self.main.db.clear_bookmarks()
            self.refresh()
            self.main.status("Bookmarks dihapus")


class RootTab(ttk.Frame):
    def __init__(self, parent, main):
        super().__init__(parent, padding=8)
        self.main = main
        self._rows = []

        top = ttk.Frame(self)
        top.pack(fill="x", pady=(0, 6))

        ttk.Label(top, text="Kata dasar:").pack(side="left")
        self.ed = ttk.Entry(top, font=tkfont.Font(family=main.ar_family, size=15))
        self.ed.insert(0, "ا د م")
        self.ed.pack(side="left", fill="x", expand=True, padx=(6, 8))

        btn = ttk.Button(top, text="Cari", command=self.search)
        btn.pack(side="left")

        self.header = ttk.Label(self, font=tkfont.Font(family=main.ar_family, size=20))
        self.header.pack(anchor="w", pady=(0, 4))

        pane = ttk.Panedwindow(self, orient="vertical")
        pane.pack(fill="both", expand=True)

        self.browser = DictBrowser(pane, main)
        pane.add(self.browser, weight=3)

        occ = ttk.Frame(pane, padding=(0, 6, 0, 0))
        self.count_lbl = ttk.Label(occ, text="Ditemukan: 0")
        self.count_lbl.pack(anchor="w", pady=(0, 4))

        tbl_frame = ttk.Frame(occ)
        tbl_frame.pack(fill="both", expand=True)

        self.tree = ttk.Treeview(tbl_frame, columns=("loc", "kata", "arti"), show="headings", selectmode="browse")
        self.tree.heading("loc", text="Lokasi")
        self.tree.heading("kata", text="Kata")
        self.tree.heading("arti", text="Arti")
        self.tree.column("loc", width=110, anchor="center", stretch=False)
        self.tree.column("kata", width=180, anchor="e", stretch=False)
        self.tree.column("arti", width=400, anchor="w", stretch=True)

        vsb = ttk.Scrollbar(tbl_frame, orient="vertical", command=self.tree.yview)
        self.tree.configure(yscrollcommand=vsb.set)
        self.tree.pack(side="left", fill="both", expand=True)
        vsb.pack(side="right", fill="y")

        ttk.Label(occ, text="Klik dua kali untuk membuka ayat (kata yang dicari disorot).").pack(anchor="w", pady=(4, 0))
        pane.add(occ, weight=2)

        self.ed.bind("<Return>", lambda e: self.search())
        self.tree.bind("<Double-1>", self._open)

    def search(self, text=None):
        text = text if isinstance(text, str) else self.ed.get()
        self.ed.delete(0, "end")
        self.ed.insert(0, text)

        for item in self.tree.get_children():
            self.tree.delete(item)
        self._rows = []

        root = self.main.db.resolve_root(text)
        if not root:
            self.header.configure(text=text)
            self.browser.set_entries([], empty_msg=f'Akar kata "{text}" tidak ditemukan.')
            self.count_lbl.configure(text="Ditemukan: 0")
            return

        self.header.configure(text=root)
        entries = self.main.db.dict_entries(root)
        self.browser.set_entries(entries, root=root)

        self._rows = self.main.db.occurrences(root)
        self.count_lbl.configure(text=f"Ditemukan: {len(self._rows)}")
        for idx, (wid, s, a, p, war, wtr) in enumerate(self._rows):
            self.tree.insert("", "end", iid=str(idx), values=(f"{s}:{a}:{p}", war, wtr))

    def _open(self, _event):
        sel = self.tree.selection()
        if not sel:
            return
        idx = int(sel[0])
        wid, s, a = self._rows[idx][:3]
        self.main.open_surah(s, a, by_word=True, highlight=wid)


class RootDialog(tk.Toplevel):
    def __init__(self, main, word):
        super().__init__(main)
        self.title("Kata dasar")
        self.geometry("660x580")
        self.transient(main)
        self.grab_set()

        root = word["root"]
        top = ttk.Frame(self, padding=10)
        top.pack(fill="x")

        info1 = ttk.Label(top, text=f'Kata {word["surah"]}:{word["ayah"]}:{word["pos"]}  —  {word["tr"]}',
                          font=tkfont.Font(family=main.latin_family, size=LATIN_PT, weight="bold"))
        info1.pack(anchor="w")

        ar_lbl = ttk.Label(top, text=word["ar"], font=tkfont.Font(family=main.ar_family, size=24))
        ar_lbl.pack(anchor="w")

        root_lbl = ttk.Label(top, text=f'Akar kata: {root or "(tidak ada)"}',
                             font=tkfont.Font(family=main.ar_family, size=16))
        root_lbl.pack(anchor="w")

        browser = DictBrowser(self, main)
        browser.pack(fill="both", expand=True, padx=10)
        if root:
            entries = main.db.dict_entries(root)
            glosses = " · ".join(t for _, t, _ in entries)
            browser.set_entries(entries, root=root, header_glosses=glosses or None)
        else:
            browser.set_entries([], empty_msg="Kata ini tidak memiliki akar kata.")

        btns = ttk.Frame(self, padding=10)
        btns.pack(fill="x")
        ttk.Button(btns, text="Tutup", command=self.destroy).pack(side="right")
        if root:
            ttk.Button(btns, text="Buka di Kata Dasar",
                       command=lambda: (self.destroy(), main.open_root(root))).pack(side="right", padx=(0, 8))

        self.bind("<Escape>", lambda e: self.destroy())


# ---------------------------------------------------------------- main window
class MainWindow(tk.Tk):
    def __init__(self, db):
        super().__init__()
        self.db = db
        self.title("Quick Qur'an Ref")
        self.geometry("1000x760")

        self.dark_mode = False
        self.theme = THEMES[self.dark_mode]

        families = set(tkfont.families())
        if AR_FAMILY in families:
            self.ar_family = AR_FAMILY
        else:
            matches = [f for f in families if "lpmq" in f.lower() or "lptq" in f.lower()]
            self.ar_family = matches[0] if matches else "TkDefaultFont"

        self.latin_family = "TkDefaultFont"

        self.style = ttk.Style(self)
        if "clam" in self.style.theme_names():
            self.style.theme_use("clam")

        self._configure_styles()

        # Menu bar
        menubar = tk.Menu(self)
        menubar.add_command(label="Mode Gelap/Terang", command=self.toggle_theme)
        menubar.add_command(label="Tentang", command=self.about)
        self.configure(menu=menubar)

        # Notebook tabs
        self.tabs = ttk.Notebook(self)
        self.tabs.pack(fill="both", expand=True)

        self.t_list = SurahListTab(self.tabs, self)
        self.t_surah = SurahTab(self.tabs, self)
        self.t_query = QueryTab(self.tabs, self)
        self.t_bm = BookmarkTab(self.tabs, self)
        self.t_root = RootTab(self.tabs, self)

        for w, name in ((self.t_list, "Daftar Surat"), (self.t_surah, "Surat"), (self.t_query, "Pilih Ayat"),
                        (self.t_bm, "Bookmarks"), (self.t_root, "Kata Dasar")):
            self.tabs.add(w, text=name)

        # Status bar
        self.status_var = tk.StringVar(value="Siap")
        self.status_bar = ttk.Label(self, textvariable=self.status_var, relief="sunken", anchor="w", padding=(8, 3))
        self.status_bar.pack(fill="x", side="bottom")
        self._status_after = None

        # Keyboard shortcuts Alt+1..5
        for i in range(5):
            self.bind_all(f"<Alt-Key-{i + 1}>", lambda e, idx=i: self.tabs.select(idx))

        self.t_surah.show_surah(1)
        self.t_root.search()

    def _configure_styles(self):
        t = self.theme
        self.configure(bg=t["subbg"])
        self.style.configure(".", background=t["subbg"], foreground=t["fg"])
        self.style.configure("TFrame", background=t["subbg"])
        self.style.configure("TLabel", background=t["subbg"], foreground=t["fg"])
        self.style.configure("TCheckbutton", background=t["subbg"], foreground=t["fg"])
        self.style.configure("Treeview", background=t["bg"], fieldbackground=t["bg"], foreground=t["fg"], rowheight=26)
        self.style.configure("Treeview.Heading", background=t["subbg"], foreground=t["fg"])
        self.style.configure("TNotebook", background=t["subbg"])
        self.style.configure("TNotebook.Tab", padding=(10, 4))

    def toggle_theme(self):
        self.dark_mode = not self.dark_mode
        self.theme = THEMES[self.dark_mode]
        self._configure_styles()
        self.t_surah.view.restyle()
        self.t_query.view.restyle()
        self.t_root.browser.restyle()

    # -- navigation
    def open_surah(self, s, a=1, by_word=None, highlight=None):
        if by_word is not None and self.t_surah.chk_var.get() != by_word:
            self.t_surah.chk_var.set(by_word)
        self.tabs.select(self.t_surah)
        self.t_surah.show_surah(s, a, highlight)

    def open_root(self, root):
        self.tabs.select(self.t_root)
        self.t_root.search(root)

    def show_root_dialog(self, word_id):
        w = self.db.word(word_id)
        if w:
            RootDialog(self, w)

    # -- ayah actions
    def copy_text(self, txt):
        self.clipboard_clear()
        self.clipboard_append(txt)
        self.status("Teks disalin ke clipboard")

    def copy_ayah(self, s, a):
        ayah = self.db.ayahs(s, [a])[0]
        txt = f'{ayah["ar"]}({ar_num(a)})\r\n{ayah["tr"]}\r\n({self.db.surah(s)["name"]} {s}:{a})'
        self.copy_text(txt)

    def add_bookmark_dialog(self, s, a):
        desc = simpledialog.askstring("Tambah bookmark", f"Keterangan untuk {s}:{a}", parent=self)
        if desc is None:
            return
        if self.db.add_bookmark(s, a, desc):
            self.status("Bookmark ditambahkan")
        else:
            self.status("Bookmark sudah ada")
        self.t_bm.refresh()
        self.tabs.select(self.t_bm)

    # -- messages
    def status(self, msg):
        self.status_var.set(msg)
        if self._status_after:
            self.after_cancel(self._status_after)
        self._status_after = self.after(4000, lambda: self.status_var.set(""))

    def error(self, msg):
        messagebox.showwarning("Quick Qur'an Ref", msg, parent=self)

    def about(self):
        messagebox.showinfo("Tentang", (
            "Quick Qur'an Ref (desktop - Tkinter)\n\n"
            "Format Pilih Ayat: surat:ayat, dipisah ;\n"
            "contoh: 2:255   3:1-5,7   yasin:1-12;2:1-5\n"
            "Nama surat boleh tidak persis (mis. baqoroh).\n\n"
            "Klik kata (mode per kata) untuk melihat kata dasarnya.\n"
            "Alt+1…5 untuk berpindah tab."
        ), parent=self)


def main():
    db_path = sys.argv[1] if len(sys.argv) > 1 else os.path.join(HERE, "quran.db")
    if not os.path.exists(db_path):
        sys.exit(f"Database tidak ditemukan: {db_path}")

    for f in FONT_FILES:
        load_custom_font(f)

    app = MainWindow(QuranDB(db_path))
    if app.ar_family != AR_FAMILY:
        messagebox.showwarning("Font", f"Font '{AR_FAMILY}' tidak ditemukan; teks Arab memakai font default.", parent=app)
    app.mainloop()


if __name__ == "__main__":
    main()