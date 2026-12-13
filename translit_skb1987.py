#!/usr/bin/env python3
"""
GUI Transliterasi Arab <-> Latin sesuai SKB 2 Menteri:
  - Keputusan Bersama Menteri Agama RI Nomor 158 Tahun 1987
  - Menteri Pendidikan dan Kebudayaan RI Nomor 0543b/U/1987
  (Pedoman Transliterasi Arab-Latin)

Jalankan dengan PyQt6 sistem:
  /usr/bin/python3 translit_skb1987.py
"""

import os
import re
import sys

from PyQt6.QtCore import Qt, QTimer
from PyQt6.QtGui import QFont, QFontDatabase, QGuiApplication, QKeySequence, QShortcut
from PyQt6.QtWidgets import (
    QApplication,
    QCheckBox,
    QDialog,
    QFrame,
    QHBoxLayout,
    QHeaderView,
    QLabel,
    QMainWindow,
    QPlainTextEdit,
    QPushButton,
    QSplitter,
    QStatusBar,
    QTableWidget,
    QTableWidgetItem,
    QTabWidget,
    QVBoxLayout,
    QWidget,
)

HERE = os.path.dirname(os.path.abspath(__file__))
AR_FAMILY = "LPMQ Isep Misbah"
FONT_FILES = [
    os.path.join(HERE, "lpmq.ttf"),
    os.path.join(HERE, "qqref-compose/app/src/main/res/font/lpmq.ttf"),
    os.path.join(HERE, "android/app/src/main/res/font/lpmq.ttf"),
]

# ---------------------------------------------------------------------------
# Tabel & Konstanta SKB 158/1987 dan 0543b/U/1987
# ---------------------------------------------------------------------------

AIN_CHAR = "\u2018"     # ‘ koma terbalik di atas (ع)
HAMZAH_CHAR = "\u2019"  # ’ apostrof (ء)

# Harakat & tanda baca Arab (termasuk tanda mushaf Kemenag / LPMQ)
FATHAH = "\u064e"
DAMMAH = "\u064f"
KASRAH = "\u0650"
FATHATAN = "\u064b"
DAMMATAN = "\u064c"
KASRATAN = "\u064d"
SHADDAH = "\u0651"
SUKUN = "\u0652"
SUKUN_QURAN = "\u06e1"      # ۡ sukun mushaf Utsmani/Kemenag
MADDAH_ABOVE = "\u0653"     # ٓ
DAGGER_ALIF = "\u0670"      # ٰ alif khanjariyah
SUBSCRIPT_ALIF = "\u0656"   # ٖ kasrah panjang (Kemenag)
INVERTED_DAMMA = "\u0657"   # ٗ dammah panjang (Kemenag)
SMALL_WAW = "\u06e5"        # ۥ
SMALL_YEH = "\u06e6"        # ۦ
ROUNDED_ZERO = "\u06df"     # ۟ alif/huruf zaa'idah (diam)
TATWEEL = "\u0640"          # ـ

AR_CONSONANTS = {
    "ب": "b",
    "ت": "t",
    "ث": "ṡ",
    "ج": "j",
    "ح": "ḥ",
    "خ": "kh",
    "د": "d",
    "ذ": "ż",
    "ر": "r",
    "ز": "z",
    "س": "s",
    "ش": "sy",
    "ص": "ṣ",
    "ض": "ḍ",
    "ط": "ṭ",
    "ظ": "ẓ",
    "ع": AIN_CHAR,
    "غ": "g",
    "ف": "f",
    "ق": "q",
    "ك": "k",
    "ل": "l",
    "م": "m",
    "ن": "n",
    "و": "w",
    "ه": "h",
    "ي": "y",
    "ی": "y",  # variasi yeh
}

SYAMSIYAH = set("تثدذرزسشصضطظلن")
QAMARIYAH = set("أإءاٱآؤئبجحخعغفقكموهيی")

DIACRITICS_SET = {
    FATHAH, DAMMAH, KASRAH, FATHATAN, DAMMATAN, KASRATAN,
    SHADDAH, SUKUN, SUKUN_QURAN, MADDAH_ABOVE, DAGGER_ALIF,
    SUBSCRIPT_ALIF, INVERTED_DAMMA, SMALL_WAW, SMALL_YEH, ROUNDED_ZERO,
    "\u0654", "\u0655", "\u06e0", "\u06e2", "\u06e3", "\u06e4",
    "\u06e7", "\u06e8", "\u06ea", "\u06eb", "\u06ec", "\u06ed",
}

AR_PUNCT_MAP = str.maketrans({
    "،": ",",
    "؛": ";",
    "؟": "?",
    "٠": "0", "١": "1", "٢": "2", "٣": "3", "٤": "4",
    "٥": "5", "٦": "6", "٧": "7", "٨": "8", "٩": "9",
})

# Tanda waqaf / anotasi mushaf Al-Qur'an (Kemenag/Utsmani) yang tidak ditransliterasikan
QURAN_WAQF_RE = re.compile(r"[\u06d6-\u06de\u06e9\u08d3-\u08e1]+|(?<=\s)\u06d5(?=[\s\u06d6-\u06de]|$)")

# Peta token Arab: huruf dasar + kumpulan diakritik yang menempel
AR_WORD_RE = re.compile(r"[\u0621-\u065f\u0670-\u0671\u06cc\u06df-\u06ed]+")


def _parse_ar_units(word: str) -> list[tuple[str, str]]:
    """Pecah kata Arab menjadi daftar (huruf_dasar, string_diakritik)."""
    word = word.replace(TATWEEL, "")
    units: list[tuple[str, str]] = []
    for ch in word:
        if ch in DIACRITICS_SET:
            if units:
                base, marks = units[-1]
                units[-1] = (base, marks + ch)
        else:
            units.append((ch, ""))
    return units


def _strip_marks(word: str) -> str:
    return "".join(ch for ch in word if ch not in DIACRITICS_SET and ch != TATWEEL)


def _has_sukun(marks: str) -> bool:
    return SUKUN in marks or SUKUN_QURAN in marks


def _has_short_vowel(marks: str) -> bool:
    return any(m in marks for m in (FATHAH, KASRAH, DAMMAH, FATHATAN, KASRATAN, DAMMATAN,
                                    DAGGER_ALIF, SUBSCRIPT_ALIF, INVERTED_DAMMA))


def _vowel_from_marks(marks: str) -> str:
    """Ambil bunyi vokal dari rangkaian harakat pada satu huruf."""
    if DAGGER_ALIF in marks:
        return "ā"
    if SUBSCRIPT_ALIF in marks:
        return "ī"
    if INVERTED_DAMMA in marks:
        return "ū"
    if FATHATAN in marks:
        return "an"
    if KASRATAN in marks:
        return "in"
    if DAMMATAN in marks:
        return "un"
    if FATHAH in marks:
        return "a"
    if KASRAH in marks:
        return "i"
    if DAMMAH in marks:
        return "u"
    return ""


def _double_consonant(lat: str) -> str:
    """Penggandaan konsonan untuk syaddah/tasydid sesuai SKB 1987."""
    if not lat:
        return ""
    return lat + lat


def _translit_allah_word(word: str, units: list[tuple[str, str]]) -> str | None:
    """Tangani lafzul jalalah الله beserta awalan umum (بِـ، وَـ، لِـ، فَـ، تَـ)."""
    plain = _strip_marks(word).replace("ٱ", "ا")
    # Hanya cocok jika berakhiran الله atau لله
    final_v = _vowel_from_marks(units[-1][1]) if units else ""
    if plain == "الله":
        return "Allāh" + final_v
    if plain == "لله":
        return "lillāh" + final_v
    if plain == "بالله":
        return "billāh" + final_v
    if plain == "والله":
        return "wallāh" + final_v
    if plain == "فالله":
        return "fallāh" + final_v
    if plain == "تالله":
        return "tallāh" + final_v
    if plain == "أبالله":
        return "abillāh" + final_v
    if plain == "ولله":
        return "walillāh" + final_v
    return None


def _translit_ar_word(word: str, ta_marbutah_waqaf: bool = True) -> str:
    """Transliterasikan satu kata Arab berharakat ke Latin SKB 1987."""
    units = _parse_ar_units(word)
    if not units:
        return word

    # Khusus lafzul jalalah
    allah_res = _translit_allah_word(word, units)
    if allah_res is not None:
        return allah_res

    out: list[str] = []
    i = 0
    n = len(units)
    stem_start = 0

    # --- Deteksi kata sandang ال (termasuk awalan وَالـ / فَالـ / بِالـ / كَالـ / لِلـ) ---
    # Kasus 1: الـ di awal kata (ا atau ٱ diikuti ل lalu huruf ke-3)
    if n >= 3 and units[0][0] in ("ا", "ٱ") and units[1][0] == "ل":
        l_marks = units[1][1]
        next_ch, next_marks = units[2]
        if SHADDAH in l_marks:
            # الَّذِي / الَّتِي / الَّذِينَ (alif wasal diikuti lam bertasydid)
            out.append("a")
            i = 1
            stem_start = 1
        elif not _has_short_vowel(l_marks):
            # Pastikan bukan kata biasa seperti إِلَى / أَلَمْ (yang pakai أ/إ), dan ل tidak berharakat hidup
            if next_ch in SYAMSIYAH and (SHADDAH in next_marks or _has_sukun(l_marks) or not l_marks):
                lat_c = AR_CONSONANTS.get(next_ch, "")
                out.append(f"a{lat_c}-")
                # Hapus shaddah pada huruf syamsiyah pertama agar tidak jadi ganda 3x
                units[2] = (next_ch, next_marks.replace(SHADDAH, ""))
                i = 2
                stem_start = 2
            elif next_ch in QAMARIYAH:
                out.append("al-")
                i = 2
                stem_start = 2

    # Kasus 2: awalan tunggal وَ/فَ/بِ/كَ + الـ
    elif n >= 4 and units[0][0] in ("و", "ف", "ب", "ك") and units[1][0] in ("ا", "ٱ") and units[2][0] == "ل":
        p_ch, p_marks = units[0]
        a_marks = units[1][1]
        l_marks = units[2][1]
        next_ch, next_marks = units[3]
        p_v = _vowel_from_marks(p_marks) or ("i" if p_ch == "ب" else "a")
        if (not _has_short_vowel(a_marks)
                and not _has_short_vowel(l_marks)
                and SHADDAH not in l_marks):
            p_lat = AR_CONSONANTS[p_ch]
            if next_ch in SYAMSIYAH and (SHADDAH in next_marks or _has_sukun(l_marks) or not l_marks):
                lat_c = AR_CONSONANTS.get(next_ch, "")
                out.append(f"{p_lat}{p_v}{lat_c}-")
                units[3] = (next_ch, next_marks.replace(SHADDAH, ""))
                i = 3
                stem_start = 3
            elif next_ch in QAMARIYAH:
                out.append(f"{p_lat}{p_v}l-")
                i = 3
                stem_start = 3

    # Kasus 3: awalan لِلـ (لِ + لْ / ل + syamsiyah bersyaddah)
    elif n >= 4 and units[0][0] == "ل" and KASRAH in units[0][1] and units[1][0] == "ل":
        l_marks = units[1][1]
        next_ch, next_marks = units[2]
        if not _has_short_vowel(l_marks) and SHADDAH not in l_marks:
            if next_ch in SYAMSIYAH and SHADDAH in next_marks:
                lat_c = AR_CONSONANTS.get(next_ch, "")
                out.append(f"li{lat_c}-")
                units[2] = (next_ch, next_marks.replace(SHADDAH, ""))
                i = 2
                stem_start = 2
            elif next_ch in QAMARIYAH and _has_sukun(l_marks):
                out.append("lil-")
                i = 2
                stem_start = 2

    # --- Loop utama karakter demi karakter ---
    while i < n:
        ch, marks = units[i]
        is_start = (i == stem_start)
        is_last = (i == n - 1)
        has_shaddah = SHADDAH in marks
        v = _vowel_from_marks(marks)

        # Abaikan huruf yang bertanda bulatan nol (alif za'idah seperti قَالُوا۟)
        if ROUNDED_ZERO in marks and ch in ("ا", "و", "ي"):
            i += 1
            continue

        # 1. Alif maddah (آ)
        if ch == "آ":
            out.append("ā" if is_start else HAMZAH_CHAR + "ā")
            i += 1
            continue

        # 2. Alif biasa / Alif waslah (ا / ٱ)
        if ch in ("ا", "ٱ"):
            if is_start:
                # Di awal kata/pangkal: tidak dilambangkan (hanya bawa harakat jika ada)
                if v:
                    out.append(v)
            else:
                # Alif diam setelah fathatan (mis. كِتَابًا atau كِتَاباً)
                prev_ch, prev_marks = units[i - 1]
                if FATHATAN in marks:
                    # Varian encoding: fathatan ditaruh di atas alif (اً)
                    if out and out[-1].endswith("a"):
                        out[-1] = out[-1][:-1] + "an"
                    else:
                        out.append("an")
                elif FATHATAN in prev_marks:
                    pass  # alif penopang fathatan, diam
                elif prev_ch == "و" and is_last and not v:
                    pass  # alif fariqah setelah waw jamak (قَالُوا)
                elif not v and not _has_sukun(marks):
                    # Alif mad memanjangkan fathah sebelumnya
                    if out and out[-1].endswith("a"):
                        out[-1] = out[-1][:-1] + "ā"
                    elif out and out[-1].endswith("ā"):
                        pass
                    else:
                        out.append("ā")
                else:
                    if v:
                        out.append(v)
            i += 1
            continue

        # 3. Alif maqsurah (ى)
        if ch == "ى":
            prev_marks = units[i - 1][1] if i > 0 else ""
            if FATHATAN in marks:
                if out and out[-1].endswith("a"):
                    out[-1] = out[-1][:-1] + "an"
                else:
                    out.append("an")
            elif FATHATAN in prev_marks:
                pass  # penopang fathatan (هُدًى)
            elif DAGGER_ALIF in marks:
                if out and out[-1].endswith("a"):
                    out[-1] = out[-1][:-1] + "ā"
                elif not (out and out[-1].endswith("ā")):
                    out.append("ā")
            elif out and out[-1].endswith("a"):
                out[-1] = out[-1][:-1] + "ā"
            elif out and out[-1].endswith("ā"):
                pass
            elif out and out[-1].endswith("i") and not v:
                # Kadang ى dipakai di akhir kata menggantikan ي
                out[-1] = out[-1][:-1] + "ī"
            else:
                out.append("ā")
            i += 1
            continue

        # 4. Hamzah (أ إ ؤ ئ ء)
        if ch in ("أ", "إ", "ؤ", "ئ", "ء"):
            # Di awal kata/pangkal (setelah al- juga dianggap awal pangkal): tidak dilambangkan
            if is_start:
                if v:
                    out.append(v)
                elif ch == "إ":
                    out.append("i")
            else:
                out.append(HAMZAH_CHAR)
                if v:
                    out.append(v)
            i += 1
            continue

        # 5. Ta marbutah (ة)
        if ch == "ة":
            if is_last:
                if ta_marbutah_waqaf or not v or _has_sukun(marks):
                    out.append("h")
                else:
                    out.append("t" + v)
            else:
                out.append("t" + v)
            i += 1
            continue

        # 6. Waw (و): bisa vokal panjang ū, diftong au, atau konsonan w
        if ch == "و":
            prev_out = out[-1] if out else ""
            if not is_start and not has_shaddah and not v:
                if prev_out.endswith("u") and (not _has_sukun(marks) or _has_sukun(marks)):
                    # Mad waw: ـُو / ـُوْ -> ū (kecuali jika diikuti vokal—sudah dicek not v)
                    out[-1] = prev_out[:-1] + "ū"
                    i += 1
                    continue
                if prev_out.endswith("a") and _has_sukun(marks):
                    # Diftong au: ـَوْ -> au
                    out[-1] = prev_out[:-1] + "au"
                    i += 1
                    continue
            cons = "ww" if has_shaddah else "w"
            out.append(cons + v)
            i += 1
            continue

        # 7. Ya (ي / ی): bisa vokal panjang ī, diftong ai, atau konsonan y
        if ch in ("ي", "ی"):
            prev_out = out[-1] if out else ""
            if not is_start and not has_shaddah and not v:
                if prev_out.endswith("i"):
                    # Mad ya: ـِي / ـِيْ -> ī
                    out[-1] = prev_out[:-1] + "ī"
                    i += 1
                    continue
                if prev_out.endswith("a") and _has_sukun(marks):
                    # Diftong ai: ـَيْ -> ai
                    out[-1] = prev_out[:-1] + "ai"
                    i += 1
                    continue
            cons = "yy" if has_shaddah else "y"
            out.append(cons + v)
            i += 1
            continue

        # 8. Konsonan reguler
        lat = AR_CONSONANTS.get(ch)
        if lat is not None:
            cons = _double_consonant(lat) if has_shaddah else lat
            # Tambahan small waw / small yeh setelah ه (mis. لَهٗ / بِهٖ / لَهُۥ)
            extra = ""
            if SMALL_WAW in marks and v == "u":
                v = "ū"
            elif SMALL_YEH in marks and v == "i":
                v = "ī"
            out.append(cons + v + extra)
            i += 1
            continue

        # Fallback: karakter tak dikenal dipertahankan
        out.append(ch)
        i += 1

    return "".join(out)


def arab_to_latin(text: str, ta_marbutah_waqaf: bool = True) -> str:
    """Transliterasi teks Arab -> Latin sesuai SKB 2 Menteri 1987."""
    # Bersihkan tanda waqaf/anotasi mushaf sebelum transliterasi
    cleaned = QURAN_WAQF_RE.sub("", text)
    cleaned = re.sub(r"[ \t]{2,}", " ", cleaned)
    cleaned = re.sub(r"[ \t]+$", "", cleaned, flags=re.MULTILINE)

    # Ganti setiap kata Arab; pertahankan spasi, baris baru, dan teks Latin lainnya
    def repl(match: re.Match) -> str:
        return _translit_ar_word(match.group(0), ta_marbutah_waqaf=ta_marbutah_waqaf)

    result = AR_WORD_RE.sub(repl, cleaned)
    return result.translate(AR_PUNCT_MAP)


# ---------------------------------------------------------------------------
# Arah Balik: Latin (SKB 1987) -> Arab
# ---------------------------------------------------------------------------

LATIN_TO_AR_CONS = {
    "kh": "خ",
    "sy": "ش",
    "b": "ب",
    "t": "ت",
    "ṡ": "ث",
    "j": "ج",
    "ḥ": "ح",
    "d": "د",
    "ż": "ذ",
    "r": "ر",
    "z": "ز",
    "s": "س",
    "ṣ": "ص",
    "ḍ": "ض",
    "ṭ": "ط",
    "ẓ": "ظ",
    AIN_CHAR: "ع",
    "`": "ع",
    "g": "غ",
    "f": "ف",
    "q": "ق",
    "k": "ك",
    "l": "ل",
    "m": "م",
    "n": "ن",
    "w": "و",
    "h": "ه",
    "y": "ي",
}

SYAMSIYAH_LATIN = {
    "t", "ṡ", "d", "ż", "r", "z", "s", "sy", "ṣ", "ḍ", "ṭ", "ẓ", "l", "n"
}

LATIN_VOWEL_TOKENS = ("ai", "au", "ā", "ī", "ū", "a", "i", "u")
LATIN_CONS_TOKENS = sorted(LATIN_TO_AR_CONS.keys(), key=len, reverse=True)

# Kata pendek/partikel yang akhiran -an/-in/-un-nya bukan tanwin
NON_TANWIN_WORDS = {
    "an", "in", "un", "min", "‘an", "man", "bin", "ibn", "lan", "kun", "kan",
    "fa’in", "wa’in", "wa’an", "bi’an", "li’an", "‘an", "faman", "waman",
    "miman", "mimman", "‘amman", "kān", "yāsin", "yāsīn", "qur’ān",
}

LATIN_SPECIAL_ALLAH = {
    "allāh": "اللّٰه",
    "allāhu": "اللّٰهُ",
    "allāhi": "اللّٰهِ",
    "allāha": "اللّٰهَ",
    "lillāh": "لِلّٰه",
    "lillāhi": "لِلّٰهِ",
    "billāh": "بِاللّٰه",
    "billāhi": "بِاللّٰهِ",
    "wallāh": "وَاللّٰه",
    "wallāhi": "وَاللّٰهِ",
    "fallāh": "فَاللّٰه",
    "fallāhu": "فَاللّٰهُ",
    "tallāh": "تَاللّٰه",
    "tallāhi": "تَاللّٰهِ",
}

LATIN_WORD_RE = re.compile(
    r"[A-Za-zāīūĀĪŪṡṠḥḤżŻṣṢḍḌṭṬẓẒ\u2018\u2019'`]+(?:-[A-Za-zāīūĀĪŪṡṠḥḤżŻṣṢḍḌṭṬẓẒ\u2018\u2019'`]+)*"
)


def _tokenize_latin_skb(s: str) -> list[tuple[str, str]]:
    """
    Tokenisasi string Latin SKB (lowercase) menjadi daftar (jenis, nilai):
      jenis in {'V', 'C', 'H'}  (V=vokal/diftong, C=konsonan, H=hamzah)
    """
    tokens: list[tuple[str, str]] = []
    i = 0
    n = len(s)
    while i < n:
        ch = s[i]
        # Hamzah (apostrof kanan atau ASCII ')
        if ch in (HAMZAH_CHAR, "'"):
            tokens.append(("H", ch))
            i += 1
            continue
        # Cek vokal/diftong (terpanjang dulu: ai, au, ā, ī, ū, a, i, u)
        matched = False
        for v in LATIN_VOWEL_TOKENS:
            if s.startswith(v, i):
                tokens.append(("V", v))
                i += len(v)
                matched = True
                break
        if matched:
            continue
        # Cek konsonan (terpanjang dulu: kh, sy, lalu 1 huruf)
        for c in LATIN_CONS_TOKENS:
            if s.startswith(c, i):
                tokens.append(("C", c))
                i += len(c)
                matched = True
                break
        if matched:
            continue
        # Karakter tak dikenal dilewati apa adanya
        tokens.append(("X", ch))
        i += 1
    return tokens


def _hamzah_seat(prev_tok: tuple[str, str] | None, next_tok: tuple[str, str] | None, is_last: bool) -> str:
    """Pilih kursi hamzah (ئ / ؤ / أ / ء) berdasarkan vokal di sekitarnya."""
    pv = prev_tok[1] if prev_tok and prev_tok[0] == "V" else ""
    nv = next_tok[1] if next_tok and next_tok[0] == "V" else ""
    if is_last:
        if pv in ("i",):
            return "ئ"
        if pv in ("u",):
            return "ؤ"
        if pv in ("a",):
            return "أ"
        return "ء"
    if nv in ("i", "ī") or pv in ("i", "ī"):
        return "ئ"
    if nv in ("u", "ū") or pv in ("u", "ū"):
        return "ؤ"
    if pv in ("ā", "ai", "au") and nv in ("a", "ā", ""):
        return "ء"
    return "أ"


def _emit_vowel_marks(v: str) -> str:
    """Konversi token vokal/diftong Latin SKB ke harakat/huruf mad Arab."""
    if v == "a":
        return FATHAH
    if v == "i":
        return KASRAH
    if v == "u":
        return DAMMAH
    if v == "ā":
        return FATHAH + "ا"
    if v == "ī":
        return KASRAH + "ي"
    if v == "ū":
        return DAMMAH + "و"
    if v == "ai":
        return FATHAH + "ي" + SUKUN
    if v == "au":
        return FATHAH + "و" + SUKUN
    return ""


def _emit_initial_vowel(v: str) -> str:
    """Konversi vokal di awal kata/pangkal menjadi alif berhamzah + harakat."""
    if v == "a":
        return "أ" + FATHAH
    if v == "i":
        return "إ" + KASRAH
    if v == "u":
        return "أ" + DAMMAH
    if v == "ā":
        return "آ"
    if v == "ī":
        return "إ" + KASRAH + "ي"
    if v == "ū":
        return "أ" + DAMMAH + "و"
    if v == "ai":
        return "أ" + FATHAH + "ي" + SUKUN
    if v == "au":
        return "أ" + FATHAH + "و" + SUKUN
    return ""


def _translit_latin_word(word: str, ah_to_ta_marbutah: bool = True, auto_tanwin: bool = True) -> str:
    """Transliterasi satu kata Latin SKB 1987 -> Arab berharakat."""
    low = word.lower()

    # Khusus lafzul jalalah
    if low in LATIN_SPECIAL_ALLAH:
        return LATIN_SPECIAL_ALLAH[low]

    ar_prefix = ""
    stem = low
    shaddah_first = False

    # --- Deteksi kata sandang berstrip (al-, asy-, ar-, wal-, bil-, lil-, dll.) ---
    if "-" in low:
        pre, rest = low.split("-", 1)
        if rest:
            # Cek pola awalan + kata sandang
            article_match = re.fullmatch(r"(w|f|b|k|l)?([ai])(l|sy|kh|[tṡdżrzsṣḍṭẓn])", pre)
            if article_match:
                p_cons, p_vow, art_c = article_match.groups()
                rest_toks = _tokenize_latin_skb(rest)
                first_c = rest_toks[0][1] if rest_toks and rest_toks[0][0] == "C" else ""
                is_qam = (art_c == "l")
                is_syam = (art_c in SYAMSIYAH_LATIN and first_c == art_c)
                if is_qam or is_syam:
                    if p_cons == "l" and p_vow == "i":
                        ar_prefix = "ل" + KASRAH + ("ل" if is_syam else "ل" + SUKUN)
                    else:
                        if p_cons:
                            ar_prefix += LATIN_TO_AR_CONS[p_cons] + (KASRAH if p_vow == "i" else FATHAH)
                        ar_prefix += "ا" + ("ل" if is_syam else "ل" + SUKUN)
                    stem = rest
                    shaddah_first = is_syam

    # Cek lafzul jalalah setelah awalan jika ada
    if not ar_prefix and stem in LATIN_SPECIAL_ALLAH:
        return LATIN_SPECIAL_ALLAH[stem]

    toks = _tokenize_latin_skb(stem)
    if not toks:
        return word

    # Deteksi tanwin akhir kata (-an / -in / -un)
    tanwin_mark = ""
    if (auto_tanwin
            and stem not in NON_TANWIN_WORDS
            and len(toks) >= 4
            and toks[-1] == ("C", "n")
            and toks[-2][0] == "V"
            and toks[-2][1] in ("a", "i", "u")):
        v_end = toks[-2][1]
        if v_end == "a":
            tanwin_mark = FATHATAN
        elif v_end == "i":
            tanwin_mark = KASRATAN
        elif v_end == "u":
            tanwin_mark = DAMMATAN
        toks = toks[:-2]

    # Deteksi akhiran -ah -> ة (ta marbutah waqaf) jika diaktifkan
    use_final_ta_marbutah = False
    if (ah_to_ta_marbutah
            and not tanwin_mark
            and len(toks) >= 4
            and toks[-1] == ("C", "h")
            and toks[-2] == ("V", "a")):
        use_final_ta_marbutah = True

    out: list[str] = [ar_prefix] if ar_prefix else []
    i = 0
    n = len(toks)

    while i < n:
        kind, val = toks[i]
        is_first = (i == 0)
        is_last = (i == n - 1)

        # Vokal di awal pangkal kata
        if kind == "V":
            if is_first:
                out.append(_emit_initial_vowel(val))
            else:
                out.append(_emit_vowel_marks(val))
            i += 1
            continue

        # Hamzah (’ atau ')
        if kind == "H":
            prev_t = toks[i - 1] if i > 0 else None
            next_t = toks[i + 1] if i + 1 < n else None
            seat = _hamzah_seat(prev_t, next_t, is_last and not tanwin_mark)
            piece = seat
            if next_t and next_t[0] == "V":
                piece += _emit_vowel_marks(next_t[1])
                i += 2
            else:
                if not is_last:
                    piece += SUKUN
                i += 1
            out.append(piece)
            continue

        # Konsonan
        if kind == "C":
            ar_c = "ة" if (is_last and use_final_ta_marbutah) else LATIN_TO_AR_CONS.get(val, val)
            doubled = False
            if is_first and shaddah_first:
                doubled = True
            # Cek konsonan rangkap (syaddah), mis. bb, zz, sy+sy, kh+kh
            if i + 1 < n and toks[i + 1] == ("C", val):
                doubled = True
                i += 1

            piece = ar_c + (SHADDAH if doubled else "")

            # Lihat token berikutnya: apakah vokal?
            if i + 1 < n and toks[i + 1][0] == "V":
                piece += _emit_vowel_marks(toks[i + 1][1])
                i += 2
            else:
                # Tidak diikuti vokal: beri sukun jika di tengah kata (bukan huruf terakhir)
                if i < n - 1:
                    piece += SUKUN
                i += 1
            out.append(piece)
            continue

        # Karakter lain
        out.append(val)
        i += 1

    # Tempel tanwin jika ada
    if tanwin_mark:
        if tanwin_mark == FATHATAN:
            last_piece = out[-1] if out else ""
            # Tidak menambah alif penopang setelah ة atau ء
            if last_piece.endswith(("ة", "ء", "أ")):
                out.append(FATHATAN)
            else:
                out.append(FATHATAN + "ا")
        else:
            out.append(tanwin_mark)

    return "".join(out)


def latin_to_arab(text: str, ah_to_ta_marbutah: bool = True, auto_tanwin: bool = True) -> str:
    """Transliterasi teks Latin SKB 1987 -> Arab berharakat."""
    def repl(match: re.Match) -> str:
        return _translit_latin_word(
            match.group(0),
            ah_to_ta_marbutah=ah_to_ta_marbutah,
            auto_tanwin=auto_tanwin,
        )

    return LATIN_WORD_RE.sub(repl, text)


# ---------------------------------------------------------------------------
# Data Tabel Referensi SKB 1987 untuk Dialog Bantuan
# ---------------------------------------------------------------------------

SKB_CONSONANTS_TABLE = [
    ("ا", "Alif", "tidak dilambangkan", "Tidak dilambangkan"),
    ("ب", "Bā’", "b", "Be"),
    ("ت", "Tā’", "t", "Te"),
    ("ث", "Ṡā’", "ṡ", "Es dengan titik di atas (U+1E61)"),
    ("ج", "Jīm", "j", "Je"),
    ("ح", "Ḥā’", "ḥ", "Ha dengan titik di bawah (U+1E25)"),
    ("خ", "Khā’", "kh", "Ka dan ha"),
    ("د", "Dāl", "d", "De"),
    ("ذ", "Żāl", "ż", "Zet dengan titik di atas (U+017C)"),
    ("ر", "Rā’", "r", "Er"),
    ("ز", "Zāi", "z", "Zet"),
    ("س", "Sīn", "s", "Es"),
    ("ش", "Syīn", "sy", "Es dan ye"),
    ("ص", "Ṣād", "ṣ", "Es dengan titik di bawah (U+1E63)"),
    ("ض", "Ḍād", "ḍ", "De dengan titik di bawah (U+1E0D)"),
    ("ط", "Ṭā’", "ṭ", "Te dengan titik di bawah (U+1E6D)"),
    ("ظ", "Ẓā’", "ẓ", "Zet dengan titik di bawah (U+1E93)"),
    ("ع", "‘Ain", "‘", "Koma terbalik di atas (U+2018)"),
    ("غ", "Gain", "g", "Ge"),
    ("ف", "Fā’", "f", "Ef"),
    ("ق", "Qāf", "q", "Qi"),
    ("ك", "Kāf", "k", "Ka"),
    ("ل", "Lām", "l", "El"),
    ("م", "Mīm", "m", "Em"),
    ("ن", "Nūn", "n", "En"),
    ("و", "Wāw", "w", "We"),
    ("ه", "Hā’", "h", "Ha"),
    ("ء", "Hamzah", "’", "Apostrof (U+2019); di awal kata tidak dilambangkan"),
    ("ي", "Yā’", "y", "Ye"),
]

SKB_RULES_TABLE = [
    ("Vokal Pendek", "َ / ِ / ُ", "a / i / u", "كَتَبَ → kataba; سُئِلَ → su’ila; يَذْهَبُ → yażhabu"),
    ("Vokal Panjang", "ـَا / ـِي / ـُو / ـٰ / ى", "ā / ī / ū", "قَالَ → qāla; قِيلَ → qīla; يَقُولُ → yaqūlu"),
    ("Diftong", "ـَيْ / ـَوْ", "ai / au", "كَيْفَ → kaifa; حَوْلَ → ḥaula"),
    ("Tanwīn", "ـً / ـٍ / ـٌ", "an / in / un", "كِتَابًا → kitāban; شَيْءٌ → syai’un"),
    ("Syaddah (Tasydīd)", "ـّ", "konsonan ganda", "رَبَّنَا → rabbanā; نَزَّلَ → nazzala"),
    ("Alif-Lām Qamariyah", "الْـ + qamariyah", "al-", "الْقَمَرُ → al-qamaru; الْأَرْضُ → al-arḍu"),
    ("Alif-Lām Syamsiyah", "الـ + syamsiyah", "asimilasi (asy-, ar-, ...)", "الشَّمْسُ → asy-syamsu; الرَّحْمٰنُ → ar-raḥmānu"),
    ("Tā’ Marbūṭah", "ة", "h (waqaf) / t (wasal)", "رَوْضَةُ الْأَطْفَالِ → rauḍah al-aṭfāl / rauḍatu"),
    ("Hamzah", "أ إ ؤ ئ ء", "awal: - ; tengah/akhir: ’", "إِنَّ → inna; تَأْخُذُ → ta’khużu; شَيْءٌ → syai’un"),
]

SAMPLE_ARABIC = (
    "بِسْمِ اللّٰهِ الرَّحْمٰنِ الرَّحِيْمِ\n"
    "الْحَمْدُ لِلّٰهِ رَبِّ الْعَالَمِيْنَ\n"
    "كَتَبَ — سُئِلَ — يَذْهَبُ — قَالَ — قِيلَ — يَقُولُ\n"
    "كَيْفَ — حَوْلَ — تَأْخُذُ — شَيْءٌ — رَوْضَةُ الْأَطْفَالِ\n"
    "الشَّمْسُ وَالْقَمَرُ بِحُسْبَانٍ"
)

SAMPLE_LATIN = (
    "bismi Allāhi ar-raḥmāni ar-raḥīmi\n"
    "al-ḥamdu lillāhi rabbi al-‘ālamīna\n"
    "kataba — su’ila — yażhabu — qāla — qīla — yaqūlu\n"
    "kaifa — ḥaula — ta’khużu — syai’un — rauḍah al-aṭfāl\n"
    "asy-syamsu wal-qamaru biḥusbānin"
)

DIACRITIC_BUTTONS = [
    ("ā", "Vokal panjang a (U+0101)"),
    ("ī", "Vokal panjang i (U+012B)"),
    ("ū", "Vokal panjang u (U+016B)"),
    ("ṡ", "Ṡā’ / ث (U+1E61)"),
    ("ḥ", "Ḥā’ / ح (U+1E25)"),
    ("ż", "Żāl / ذ (U+017C)"),
    ("ṣ", "Ṣād / ص (U+1E63)"),
    ("ḍ", "Ḍād / ض (U+1E0D)"),
    ("ṭ", "Ṭā’ / ط (U+1E6D)"),
    ("ẓ", "Ẓā’ / ظ (U+1E93)"),
    (AIN_CHAR, "‘Ain / ع — koma terbalik di atas (U+2018)"),
    (HAMZAH_CHAR, "Hamzah / ء — apostrof (U+2019)"),
    ("Ā", "Kapital Ā (U+0100)"),
    ("Ī", "Kapital Ī (U+012A)"),
    ("Ū", "Kapital Ū (U+016A)"),
]


# ---------------------------------------------------------------------------
# Dialog Tabel Referensi SKB 1987
# ---------------------------------------------------------------------------

class ReferenceDialog(QDialog):
    def __init__(self, ar_font: QFont, parent=None):
        super().__init__(parent)
        self.setWindowTitle("Pedoman Transliterasi Arab–Latin (SKB 158/1987 & 0543b/U/1987)")
        self.resize(740, 560)

        lay = QVBoxLayout(self)
        tabs = QTabWidget()

        # Tab 1: Konsonan
        tbl_c = QTableWidget(len(SKB_CONSONANTS_TABLE), 4)
        tbl_c.setHorizontalHeaderLabels(["Huruf Arab", "Nama", "Huruf Latin", "Keterangan"])
        tbl_c.setEditTriggers(QTableWidget.EditTrigger.NoEditTriggers)
        tbl_c.verticalHeader().setVisible(False)
        for row, (ar, name, lat, desc) in enumerate(SKB_CONSONANTS_TABLE):
            it_ar = QTableWidgetItem(ar)
            it_ar.setFont(ar_font)
            it_ar.setTextAlignment(Qt.AlignmentFlag.AlignCenter)
            it_lat = QTableWidgetItem(lat)
            it_lat.setTextAlignment(Qt.AlignmentFlag.AlignCenter)
            tbl_c.setItem(row, 0, it_ar)
            tbl_c.setItem(row, 1, QTableWidgetItem(name))
            tbl_c.setItem(row, 2, it_lat)
            tbl_c.setItem(row, 3, QTableWidgetItem(desc))
        tbl_c.horizontalHeader().setSectionResizeMode(0, QHeaderView.ResizeMode.ResizeToContents)
        tbl_c.horizontalHeader().setSectionResizeMode(1, QHeaderView.ResizeMode.ResizeToContents)
        tbl_c.horizontalHeader().setSectionResizeMode(2, QHeaderView.ResizeMode.ResizeToContents)
        tbl_c.horizontalHeader().setSectionResizeMode(3, QHeaderView.ResizeMode.Stretch)
        tbl_c.resizeRowsToContents()
        tabs.addTab(tbl_c, "Tabel Konsonan")

        # Tab 2: Vokal & Aturan Khusus
        tbl_r = QTableWidget(len(SKB_RULES_TABLE), 4)
        tbl_r.setHorizontalHeaderLabels(["Unsur", "Bentuk Arab", "Transliterasi", "Contoh"])
        tbl_r.setEditTriggers(QTableWidget.EditTrigger.NoEditTriggers)
        tbl_r.verticalHeader().setVisible(False)
        for row, (item, ar, lat, ex) in enumerate(SKB_RULES_TABLE):
            tbl_r.setItem(row, 0, QTableWidgetItem(item))
            it_ar = QTableWidgetItem(ar)
            it_ar.setFont(ar_font)
            it_ar.setTextAlignment(Qt.AlignmentFlag.AlignCenter)
            tbl_r.setItem(row, 1, it_ar)
            tbl_r.setItem(row, 2, QTableWidgetItem(lat))
            tbl_r.setItem(row, 3, QTableWidgetItem(ex))
        tbl_r.horizontalHeader().setSectionResizeMode(0, QHeaderView.ResizeMode.ResizeToContents)
        tbl_r.horizontalHeader().setSectionResizeMode(1, QHeaderView.ResizeMode.ResizeToContents)
        tbl_r.horizontalHeader().setSectionResizeMode(2, QHeaderView.ResizeMode.ResizeToContents)
        tbl_r.horizontalHeader().setSectionResizeMode(3, QHeaderView.ResizeMode.Stretch)
        tbl_r.resizeRowsToContents()
        tabs.addTab(tbl_r, "Vokal & Aturan Khusus")

        lay.addWidget(tabs)

        btn_close = QPushButton("Tutup")
        btn_close.clicked.connect(self.accept)
        h = QHBoxLayout()
        h.addStretch()
        h.addWidget(btn_close)
        lay.addLayout(h)


# ---------------------------------------------------------------------------
# Jendela Utama PyQt6
# ---------------------------------------------------------------------------

class TranslitWindow(QMainWindow):
    def __init__(self, ar_family: str):
        super().__init__()
        self.ar_family = ar_family
        self.mode = "ar2lat"  # "ar2lat" atau "lat2ar"
        self._updating = False

        self.setWindowTitle("Transliterasi Arab ↔ Latin (SKB 2 Menteri 1987)")
        self.resize(1040, 680)

        self.ar_font = QFont(self.ar_family, 20)
        self.ar_table_font = QFont(self.ar_family, 16)
        self.lat_font = QFont("Noto Serif", 13)
        self.lat_font.setStyleHint(QFont.StyleHint.Serif)

        self._build_ui()
        self._apply_mode_ui()
        self._bind_shortcuts()

    def _build_ui(self):
        central = QWidget()
        self.setCentralWidget(central)
        root = QVBoxLayout(central)
        root.setSpacing(8)

        # --- Baris kontrol atas ---
        top = QHBoxLayout()
        self.lbl_mode = QLabel()
        mode_font = QFont()
        mode_font.setPointSize(11)
        mode_font.setBold(True)
        self.lbl_mode.setFont(mode_font)

        self.btn_swap = QPushButton("⇄ Tukar Arah")
        self.btn_swap.setToolTip("Tukar arah Arab → Latin / Latin → Arab (Ctrl+Shift+S)")
        self.btn_swap.clicked.connect(lambda: self.toggle_mode(carry_output=False))

        self.btn_swap_carry = QPushButton("⇄ Tukar + Pindah Hasil")
        self.btn_swap_carry.setToolTip("Pindahkan teks hasil ke kolom input dan balik arah transliterasi")
        self.btn_swap_carry.clicked.connect(lambda: self.toggle_mode(carry_output=True))

        self.btn_sample = QPushButton("Muat Contoh")
        self.btn_sample.setToolTip("Isi contoh kata & kalimat sesuai pedoman SKB 1987")
        self.btn_sample.clicked.connect(self.load_sample)

        self.btn_ref = QPushButton("Tabel SKB 1987")
        self.btn_ref.setToolTip("Buka tabel rujukan resmi SKB 158/1987 & 0543b/U/1987")
        self.btn_ref.clicked.connect(self.show_reference)

        top.addWidget(self.lbl_mode)
        top.addSpacing(12)
        top.addWidget(self.btn_swap)
        top.addWidget(self.btn_swap_carry)
        top.addStretch()
        top.addWidget(self.btn_sample)
        top.addWidget(self.btn_ref)
        root.addLayout(top)

        # --- Baris opsi kontekstual ---
        opts = QHBoxLayout()
        self.chk_ta_waqaf = QCheckBox("Tā’ marbūṭah di akhir kata = h (waqaf; hilangkan centang untuk wasal t)")
        self.chk_ta_waqaf.setChecked(True)
        self.chk_ta_waqaf.toggled.connect(self.run_translit)

        self.chk_ah_ta = QCheckBox("Akhiran -ah → ة (Tā’ marbūṭah)")
        self.chk_ah_ta.setChecked(True)
        self.chk_ah_ta.toggled.connect(self.run_translit)

        self.chk_tanwin = QCheckBox("Akhiran -an/-in/-un → Tanwīn")
        self.chk_tanwin.setChecked(True)
        self.chk_tanwin.toggled.connect(self.run_translit)

        opts.addWidget(self.chk_ta_waqaf)
        opts.addWidget(self.chk_ah_ta)
        opts.addWidget(self.chk_tanwin)
        opts.addStretch()
        root.addLayout(opts)

        # --- Bilah tombol cepat karakter diakritik SKB 1987 ---
        bar_frame = QFrame()
        bar_frame.setFrameShape(QFrame.Shape.StyledPanel)
        bar_lay = QHBoxLayout(bar_frame)
        bar_lay.setContentsMargins(6, 4, 6, 4)
        bar_lay.setSpacing(4)
        bar_lay.addWidget(QLabel("Diakritik SKB:"))
        btn_font = QFont(self.lat_font)
        btn_font.setPointSize(12)
        for ch, tip in DIACRITIC_BUTTONS:
            b = QPushButton(ch)
            b.setFont(btn_font)
            b.setToolTip(tip)
            b.setFixedWidth(34)
            b.setFocusPolicy(Qt.FocusPolicy.NoFocus)
            b.clicked.connect(lambda _checked, c=ch: self.insert_diacritic(c))
            bar_lay.addWidget(b)
        bar_lay.addStretch()
        root.addWidget(bar_frame)

        # --- Panel Input & Output berdampingan ---
        splitter = QSplitter(Qt.Orientation.Horizontal)

        in_box = QWidget()
        in_lay = QVBoxLayout(in_box)
        in_lay.setContentsMargins(0, 0, 0, 0)
        self.lbl_in = QLabel()
        self.ed_in = QPlainTextEdit()
        self.ed_in.textChanged.connect(self.run_translit)
        in_lay.addWidget(self.lbl_in)
        in_lay.addWidget(self.ed_in)

        out_box = QWidget()
        out_lay = QVBoxLayout(out_box)
        out_lay.setContentsMargins(0, 0, 0, 0)
        self.lbl_out = QLabel()
        self.ed_out = QPlainTextEdit()
        out_lay.addWidget(self.lbl_out)
        out_lay.addWidget(self.ed_out)

        splitter.addWidget(in_box)
        splitter.addWidget(out_box)
        splitter.setSizes([500, 500])
        root.addWidget(splitter, 1)

        # --- Baris tombol bawah ---
        bot = QHBoxLayout()
        self.btn_copy = QPushButton("Salin Hasil (Ctrl+Shift+C)")
        self.btn_copy.clicked.connect(self.copy_output)
        self.btn_paste = QPushButton("Tempel ke Input")
        self.btn_paste.clicked.connect(self.paste_input)
        self.btn_clear = QPushButton("Bersihkan")
        self.btn_clear.clicked.connect(self.clear_all)
        bot.addWidget(self.btn_paste)
        bot.addWidget(self.btn_clear)
        bot.addStretch()
        bot.addWidget(self.btn_copy)
        root.addLayout(bot)

        self.setStatusBar(QStatusBar())
        self.statusBar().showMessage("Siap — SKB Menteri Agama No. 158/1987 & Mendikbud No. 0543b/U/1987")

    def _bind_shortcuts(self):
        QShortcut(QKeySequence("Ctrl+Shift+C"), self, activated=self.copy_output)
        QShortcut(QKeySequence("Ctrl+Shift+S"), self, activated=lambda: self.toggle_mode(False))

    def _apply_mode_ui(self):
        is_ar2lat = (self.mode == "ar2lat")
        if is_ar2lat:
            self.lbl_mode.setText("Mode: Arab → Latin (SKB 1987)")
            self.lbl_in.setText("Input Teks Arab (berharakat):")
            self.lbl_out.setText("Hasil Transliterasi Latin (SKB 1987):")
            self.ed_in.setFont(self.ar_font)
            self.ed_in.setLayoutDirection(Qt.LayoutDirection.RightToLeft)
            self.ed_in.setPlaceholderText("Ketik atau tempel teks Arab berharakat di sini...")
            self.ed_out.setFont(self.lat_font)
            self.ed_out.setLayoutDirection(Qt.LayoutDirection.LeftToRight)
            self.ed_out.setPlaceholderText("Hasil transliterasi Latin SKB 1987 tampil otomatis di sini...")
        else:
            self.lbl_mode.setText("Mode: Latin (SKB 1987) → Arab")
            self.lbl_in.setText("Input Teks Latin (SKB 1987):")
            self.lbl_out.setText("Hasil Transliterasi Arab:")
            self.ed_in.setFont(self.lat_font)
            self.ed_in.setLayoutDirection(Qt.LayoutDirection.LeftToRight)
            self.ed_in.setPlaceholderText("Ketik teks Latin SKB 1987 di sini (gunakan tombol diakritik di atas)...")
            self.ed_out.setFont(self.ar_font)
            self.ed_out.setLayoutDirection(Qt.LayoutDirection.RightToLeft)
            self.ed_out.setPlaceholderText("Hasil teks Arab tampil otomatis di sini...")

        self.chk_ta_waqaf.setVisible(is_ar2lat)
        self.chk_ah_ta.setVisible(not is_ar2lat)
        self.chk_tanwin.setVisible(not is_ar2lat)
        self.run_translit()

    def toggle_mode(self, carry_output: bool = False):
        carried = self.ed_out.toPlainText() if carry_output else None
        self.mode = "lat2ar" if self.mode == "ar2lat" else "ar2lat"
        self._apply_mode_ui()
        if carried is not None:
            self.ed_in.setPlainText(carried)

    def insert_diacritic(self, ch: str):
        # Sisipkan ke editor Latin yang aktif (input saat lat2ar, atau output saat ar2lat)
        target = self.ed_in if self.mode == "lat2ar" else self.ed_out
        if self.ed_in.hasFocus():
            target = self.ed_in
        elif self.ed_out.hasFocus():
            target = self.ed_out
        target.insertPlainText(ch)
        target.setFocus()

    def run_translit(self):
        if self._updating:
            return
        self._updating = True
        try:
            src = self.ed_in.toPlainText()
            if self.mode == "ar2lat":
                res = arab_to_latin(src, ta_marbutah_waqaf=self.chk_ta_waqaf.isChecked())
            else:
                res = latin_to_arab(
                    src,
                    ah_to_ta_marbutah=self.chk_ah_ta.isChecked(),
                    auto_tanwin=self.chk_tanwin.isChecked(),
                )
            self.ed_out.setPlainText(res)
            words = len(src.split())
            self.statusBar().showMessage(f"{words} kata  |  {len(src)} → {len(res)} karakter")
        finally:
            self._updating = False

    def load_sample(self):
        self.ed_in.setPlainText(SAMPLE_ARABIC if self.mode == "ar2lat" else SAMPLE_LATIN)

    def copy_output(self):
        txt = self.ed_out.toPlainText()
        if not txt:
            return
        QGuiApplication.clipboard().setText(txt)
        self.statusBar().showMessage("Hasil transliterasi disalin ke clipboard.", 3000)

    def paste_input(self):
        txt = QGuiApplication.clipboard().text()
        if txt:
            self.ed_in.setPlainText(txt)

    def clear_all(self):
        self.ed_in.clear()
        self.ed_out.clear()

    def show_reference(self):
        dlg = ReferenceDialog(self.ar_table_font, self)
        dlg.exec()


def main():
    app = QApplication(sys.argv)
    ar_family = AR_FAMILY
    for f in FONT_FILES:
        if os.path.exists(f):
            QFontDatabase.addApplicationFont(f)
    if AR_FAMILY not in QFontDatabase.families():
        ar_family = "Amiri" if "Amiri" in QFontDatabase.families() else QFont().family()

    win = TranslitWindow(ar_family)
    win.show()
    # Fokus langsung ke kotak input
    QTimer.singleShot(0, win.ed_in.setFocus)
    sys.exit(app.exec())


if __name__ == "__main__":
    main()
