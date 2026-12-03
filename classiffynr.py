import sqlite3
import unicodedata

DB_PATH = "quran.db"  # Ganti dengan path file SQLite Anda

CATEGORIES = {
    "-1": "Huruf & Partikel (Huruf al-Ma'ani: preposisi, sambung, nafi, taukid)",
    "-2": "Kata Ganti (Dhamir)",
    "-3": "Kata Tunjuk & Hubung (Isyarah & Maushul)",
    "-4": "Nama Diri / Asing ('Alam A'jami: nabi, malaikat, tempat, kaum)",
    "-5": "Kata Kerja Kaku (Fi'il Jamid)",
    "-6": "Huruf Pembuka Surah (Muqaththa'ah)",
    "-7": "Kata Seru / Huruf Nida' (Interjeksi Panggilan)",
}

# Daftar lema/kata dasar untuk pencocokan persis (setelah normalisasi)
KNOWN_MAPS = {
    "-7": {
        "يا", "أيها", "أيتها", "ياأيها", "ياأيتها", "أيا", "هيا",
        "ياعباد", "ياعبادي", "ياقوم", "يابني", "ياأبت", "ياويلتى", "ياحسرتى", "ياأسفى","أيه",
    },
    "-6": {
        "الم", "الر", "المص", "المر", "كهيعص", "طه", "طسم", "طس", "يس", "ص", "حم", "عسق", "ق", "ن",
    },
    "-5": {"ليس", "عسى", "بئس", "نعم", "تبارك", "تعالى"},
    "-4": {
        "إبراهيم", "إسماعيل", "إسحاق", "يعقوب", "يوسف", "موسى", "هارون",
        "عيسى", "آدم", "نوح", "لوط", "هود", "صالح", "شعيب", "داود", "سليمان",
        "أيوب", "يونس", "يحيى", "زكريا", "إلياس", "اليسع", "ذو الكفل", "محمد",
        "أحمد", "مريم", "فرعون", "هامان", "قارون", "جالوت", "طالوت", "عزير",
        "لقمان", "آزر", "سامري", "جبريل", "ميكال", "هاروت", "ماروت", "إبليس",
        "مكة", "بكة", "يثرب", "بدر", "حنين", "عرفات", "صفا", "مروة",
        "مصر", "بابل", "مدين", "سيناء", "طور", "جهنم", "سقر", "لظى", "حطمة", "هاوية",
        "إرم", "ثمود", "عاد", "سبأ", "تبع", "يأجوج", "مأجوج", "رمضان",
    },
    "-3": {
        "هذا", "هذه", "ذلك", "تلك", "أولئك", "هؤلاء", "ذا", "تي", "هنا", "هنالك",
        "الذي", "التي", "الذين", "اللاتي", "اللائي", "اللواتي", "ما", "من", "أي",
    },
    "-2": {
        "هو", "هي", "هم", "هن", "هما", "أنت", "أنتم", "أنتن", "أنتما",
        "أنا", "نحن", "إياك", "إياكم", "إياكن", "إياكما", "إياه", "إياها",
        "إياهم", "إياهن", "إياهما", "إياي", "إيانا",
    },
    "-1": {
        "في", "من", "إلى", "على", "عن", "حتى", "مع", "لدى", "لدن", "عند",
        "و", "ف", "ثم", "أو", "أم", "بل", "لكن", "لا", "لم", "لما", "لن",
        "إن", "أن", "إذ", "إذا", "لو", "لولا", "قد", "سوف",
        "بلى", "نعم", "كلا", "هل", "أ",
    },
}

# Tanda baca / simbol mushaf non-diakritik (selain kategori Unicode Mn)
EXTRA_STRIP_CHARS = "ـٕۣٓٔۖۗۘۙۚۛۜ۟۠ۡۢۤۥۦۧۨ۩۪ۭ۫۬"


def strip_diacritics(text: str | None) -> str:
    if not text:
        return ""
    normalized = unicodedata.normalize("NFC", text)
    return "".join(ch for ch in normalized if unicodedata.category(ch) != "Mn")


def normalize_ar(text: str | None) -> str:
    if not text:
        return ""
    base = strip_diacritics(text)
    for ch in EXTRA_STRIP_CHARS:
        base = base.replace(ch, "")
    base = (
        base.replace("أ", "ا")
        .replace("إ", "ا")
        .replace("آ", "ا")
        .replace("ٱ", "ا")
        .replace("ى", "ي")
    )
    return base.strip()


# Pre-build lookup table kata normal -> kode kategori
NORM_LOOKUP: dict[str, str] = {}
for code, words in KNOWN_MAPS.items():
    for w in words:
        nw = normalize_ar(w)
        if nw and nw not in NORM_LOOKUP:
            NORM_LOOKUP[nw] = code


def has_nida_ya(word_ar: str) -> bool:
    """Deteksi يَا / يٰ / يَٰ di awal kata (atau setelah awalan و/ف/ب/ك/ل)."""
    clean = unicodedata.normalize("NFC", word_ar or "")
    for ch in EXTRA_STRIP_CHARS:
        clean = clean.replace(ch, "")
    clean = clean.strip()

    if not clean:
        return False

    candidates = [clean]
    for prefix in ("و", "ف", "ب", "ك", "ل"):
        if clean.startswith(prefix) and len(clean) > 1:
            candidates.append(clean[1:])

    for cand in candidates:
        # Pola 1: ي + (opsional harakat) + alif khanjariyah (ٰ, U+0670)
        if cand.startswith(("يٰ", "يَٰ")):
            return True
        # Pola 2: setelah normalisasi diawali "يا" dan panjang > 3 (menghindari salah tangkap kata pendek)
        norm_cand = normalize_ar(cand)
        if norm_cand.startswith("يا") and len(norm_cand) > 3:
            return True

    return False


def suggest_category(word_ar: str) -> str | None:
    nw = normalize_ar(word_ar)
    if not nw:
        return None

    # 1. Kecocokan langsung di kamus
    if nw in NORM_LOOKUP:
        return NORM_LOOKUP[nw]

    # 2. Deteksi otomatis Huruf Nida' (termasuk يٰٓاَيُّهَا)
    if has_nida_ya(word_ar):
        return "-7"

    # 3. Cek awalan tunggal (و، ف، ب، ك، ل) + kata dasar yang dikenal
    for prefix in ("و", "ف", "ب", "ك", "ل"):
        if len(nw) > 2 and nw.startswith(prefix):
            rest = nw[1:]
            if rest in NORM_LOOKUP and NORM_LOOKUP[rest] in {"-2", "-3", "-4", "-7"}:
                return NORM_LOOKUP[rest]

    return None


def main() -> None:
    conn = sqlite3.connect(DB_PATH)
    conn.row_factory = sqlite3.Row
    cur = conn.cursor()

    rows = cur.execute(
        """
        SELECT id, surahid, ayahid, position, wordar_kemenag, translateindo, rootletters
        FROM word
        WHERE rootletters IS NULL OR TRIM(rootletters) = ''
        ORDER BY id ASC
        """
    ).fetchall()

    print(f"Ditemukan {len(rows)} baris dengan rootletters kosong.\n")
    print("Panduan kode:")
    for k, desc in CATEGORIES.items():
        print(f"  {k} : {desc}")
    print("  s : lewati | q : keluar\n")

    updated = 0
    for row in rows:
        word_text = (row["wordar_kemenag"] or "").strip()
        saran = suggest_category(word_text)
        saran_label = (
            f"{saran} ({CATEGORIES[saran].split(' (')[0]})"
            if saran
            else "Tidak ada saran"
        )

        print("-" * 60)
        print(f"ID: {row['id']} | QS {row['surahid']}:{row['ayahid']} pos {row['position']}")
        print(f"Kata (wordar_kemenag): {word_text}")
        print(f"Terjemahan           : {row['translateindo'] or '-'}")
        print(f"Saran otomatis       : {saran_label}")

        prompt = (
            f"Masukkan kode {list(CATEGORIES.keys())}"
            + (f" [Enter = {saran}]" if saran else " [Enter = lewati]")
            + ", 's' lewati, 'q' keluar: "
        )
        choice = input(prompt).strip().lower()

        if choice == "q":
            break
        if choice == "s":
            continue
        if choice == "":
            if not saran:
                continue
            chosen_code = saran
        elif choice in CATEGORIES:
            chosen_code = choice
        else:
            print("Input tidak dikenali, baris dilewati.")
            continue

        cur.execute(
            "UPDATE word SET rootletters = ? WHERE id = ?",
            (chosen_code, row["id"]),
        )
        conn.commit()
        updated += 1

    conn.close()
    print(f"\nSelesai. Total baris terupdate: {updated}")


if __name__ == "__main__":
    main()
