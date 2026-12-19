#!/usr/bin/env python3
"""Build the `morphology` table in quran.db from quran-morphology.txt.

Usage:
    python3 tools/build_morphology.py quran-morphology.txt quran.db [--dry]
"""

import sqlite3
import sys


def parse_morphology(path: str):
    rows = []
    with open(path, encoding="utf-8") as f:
        for line in f:
            line = line.rstrip("\n")
            if not line:
                continue
            parts = line.split("\t")
            if len(parts) < 4:
                continue
            loc, form, pos, feats = parts[0], parts[1], parts[2], parts[3]
            s, a, w, seg = map(int, loc.split(":"))
            rows.append((s, a, w, seg, form, pos, feats))
    return rows


def main():
    if len(sys.argv) < 3:
        print("Usage: python3 tools/build_morphology.py quran-morphology.txt quran.db [--dry]")
        sys.exit(1)
    src = sys.argv[1]
    db_path = sys.argv[2]
    dry = "--dry" in sys.argv[3:]

    rows = parse_morphology(src)
    unique_words = len({(r[0], r[1], r[2]) for r in rows})
    print(f"Parsed {len(rows)} morpheme segments across {unique_words} words from {src}")
    for sample in rows[:5]:
        print(" ", sample)

    if dry:
        print("--dry: no database changes written.")
        return

    con = sqlite3.connect(db_path)
    cur = con.cursor()
    cur.execute("DROP TABLE IF EXISTS morphology")
    cur.execute(
        """
        CREATE TABLE morphology (
            surahid INTEGER NOT NULL,
            ayahnumber INTEGER NOT NULL,
            position INTEGER NOT NULL,
            seg INTEGER NOT NULL,
            form TEXT NOT NULL,
            pos TEXT NOT NULL,
            features TEXT NOT NULL
        )
        """
    )
    cur.executemany(
        "INSERT INTO morphology (surahid, ayahnumber, position, seg, form, pos, features) "
        "VALUES (?, ?, ?, ?, ?, ?, ?)",
        rows,
    )
    cur.execute(
        "CREATE INDEX idx_morph_word ON morphology (surahid, ayahnumber, position, seg)"
    )
    con.commit()
    con.close()
    print(f"Written {len(rows)} rows into {db_path} (table `morphology`).")


if __name__ == "__main__":
    main()
