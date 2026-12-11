#!/usr/bin/env python3
"""Build qqref.html: Quick Qur'an Ref (qqref.py) as one offline web page.

Usage:
    python3 qqref2html.py [quran.db] [qqref.html]

The page needs no install, no server and no internet: open the file in any modern browser
(Chrome, Firefox, Edge, Safari; also on phones). Everything is inside the one file:
  - the data from quran.db (surahs, ayahs, word by word, dict, root tables), gzip + base64;
    the browser unpacks it on load (DecompressionStream)
  - the LPMQ Arabic font
  - qqref_web/core.js (the logic of qqref.py, ported) and qqref_web/app.js (the screens)
Bookmarks are kept in the browser (localStorage) and can be exported / imported as a file.

Needs PyQt6 (QuranDB and the Latin tables are imported from qqref.py, so the root tables are
built by the same code as the desktop app). Rerun after every change to quran.db or qqref_web/.
Check the JavaScript against Python with tools/web_parity.py.
"""
import base64
import datetime
import gzip
import json
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
WEB = HERE / "qqref_web"
FONT = HERE / "android/app/src/main/res/font/lpmq.ttf"


def build_data(db_path):
    """Everything the page needs, as one JSON-able dict (see qqref_web/core.js for its use)."""
    sys.path.insert(0, str(HERE))
    import qqref
    db = qqref.QuranDB(str(db_path))
    con = db.con

    ayah = con.execute("SELECT id, ayahar, translateindo FROM ayah ORDER BY id").fetchall()
    if [r[0] for r in ayah] != list(range(1, len(ayah) + 1)):
        sys.exit("ayah.id is not 1..n in Qur'an order")
    words = con.execute(f"SELECT id, ayahid, wordar, {db.war}, translateindo, rootletters "
                        "FROM word ORDER BY id").fetchall()
    if [r[0] for r in words] != list(range(1, len(words) + 1)):
        sys.exit("word.id is not 1..n in Qur'an order")
    w_count = [0] * len(ayah)
    last = 0
    for _, aid, *_ in words:
        if aid < last:
            sys.exit("word.ayahid is not in ayah order")
        w_count[aid - 1] += 1
        last = aid
    root_list = sorted({r[5] for r in words if r[5]})
    root_ix = {r: i for i, r in enumerate(root_list)}

    return {
        "built": datetime.date.today().isoformat(),
        "surahs": [[s["id"], s["name"], s["ar"], s["arti"], s["count"], s["juz"]] for s in db.surahs],
        "ar": [r[1] for r in ayah],
        "tr": [r[2] or "" for r in ayah],
        "wCount": w_count,
        "w": {
            "ar": [r[3] for r in words],                                  # COALESCE(wordar_kemenag, wordar)
            "mad": [r[2] if r[2] != r[3] else "" for r in words],         # wordar when it differs
            "tr": [r[4] or "" for r in words],
            "root": [root_ix[r[5]] if r[5] else -1 for r in words],
        },
        "rootList": root_list,
        "dict": [list(r) for r in con.execute("SELECT headword, root, id_trans, body FROM dict ORDER BY rowid")],
        "old": dict(con.execute("SELECT rootletters, generalmeaningindo FROM quranRoots "
                                "WHERE generalmeaningindo IS NOT NULL AND generalmeaningindo <> '' "
                                "AND generalmeaningindo <> 'null'").fetchall()),
        "byKey": db.root_by_key,
        "byHead": db.root_by_headword,
        "roots": [[r, db.root_freq.get(r, 0), db.root_gloss.get(r, "")] for r in db._root_letters],
        "lat": {"dig": qqref.LAT_DIGRAPHS, "single": qqref.LAT_SINGLE,
                "vowels": "".join(sorted(qqref.LAT_VOWELS)), "hiatus": qqref.LAT_HIATUS,
                "affix": "".join(sorted(qqref.LAT_AFFIX)), "weak": "".join(sorted(qqref.LAT_WEAK))},
        "basmalah": [qqref.BASMALAH, qqref.BASMALAH_TR],
    }


def build_html(data):
    packed = base64.b64encode(gzip.compress(
        json.dumps(data, ensure_ascii=False, separators=(",", ":")).encode("utf-8"), 9)).decode("ascii")
    font = base64.b64encode(FONT.read_bytes()).decode("ascii")
    page = (WEB / "app.html").read_text(encoding="utf-8")
    parts = {
        "/*CSS*/": (WEB / "app.css").read_text(encoding="utf-8"),
        "/*FONT*/": font,
        "/*DATA*/": packed,
        "/*CORE*/": (WEB / "core.js").read_text(encoding="utf-8"),
        "/*APP*/": (WEB / "app.js").read_text(encoding="utf-8"),
    }
    for k, v in parts.items():
        if page.count(k) != 1:
            sys.exit(f"app.html: placeholder {k} missing or repeated")
        page = page.replace(k, v.replace("</script", "<\\/script"))
    return page


def main(argv):
    db_path = Path(argv[1]) if len(argv) > 1 else HERE / "quran.db"
    out = Path(argv[2]) if len(argv) > 2 else HERE / "qqref.html"
    if not db_path.exists():
        sys.exit(f"Database not found: {db_path}")
    data = build_data(db_path)
    out.write_text(build_html(data), encoding="utf-8")
    print(f"Wrote {out}  ({out.stat().st_size / 1e6:.1f} MB): {len(data['surahs'])} surahs, "
          f"{len(data['ar'])} ayahs, {len(data['w']['ar'])} words, {len(data['dict'])} dict entries")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
