# AGENTS.md — QQRef (Quick Qur'an Ref)

A personal Qur'an reference suite built around one shared SQLite database (`quran.db`).

## Maintained Apps
- **`qqref.py`** — Desktop app (PyQt6, used on Linux and Windows). Reads `quran.db` directly.
- **`qqref_web/` + `qqref2html.py`** — Single-file offline web port (`qqref.html`, ~4 MB with data + font embedded).
- **`qqref-compose/`** — Android app (Kotlin + Jetpack Compose + Material 3, `applicationId "com.michrohm.qqref.compose"`). Also has subdirectory instructions in `qqref-compose/AGENTS.md`.
- **Legacy / frozen:** `android/` (older View/XML Android app) is legacy/frozen; `QQRefWin/` and `qqref_tk.py` were removed. Port new features and fixes to the three maintained apps above.

## Non-Negotiable Priority
**The verse query syntax is the most important feature** (e.g. `2:255;3:1-5`, `yasin:1-12`, `11:4,6`, fuzzy surah names without `Al-`). Protect it in every change. Root words and the dictionary are secondary.

## Owner & Working Style
- Veteran programmer (from the assembly era), newer to Android. Explain the *why* behind Android, Compose, or platform conventions when proposing changes.
- Work in small steps. **Explore and propose first, then change.** The owner likes to think things over before committing.
- The owner reads Arabic and can verify roots and spelling. **Ask instead of guessing on Arabic data.**
- UI and translation language is **Indonesian** (Kemenag translation, LPMQ Isep Misbah Arabic font).
- Bookmark UX: confirming/reading the ayah before destructive actions (like Delete) is intentional—keep it.

## Cross-App Parity (Change Together)
Keep core behavior identical across Desktop, Web, and Compose Android:
- **Verse query, root lookup, Latin root search, dictionary HTML, quote root highlighting:**
  - `qqref.py` ↔ `qqref_web/core.js` (check with `/usr/bin/python3 tools/web_parity.py`)
  - `qqref.py` ↔ `qqref-compose/app/src/main/java/com/michrohm/qqref/` (`Quran.kt`, `RootIndex.kt`, `LatinRoots.kt`, `DictHtml.kt`, `RootWords.kt`)
- Qur'an quotes in dictionary entries link root words in red when `word.rootletters == dict.root` (strict); hadith/poem quotes highlight root words in red (no link) via `root_word_test` / `RootWords.kt`.
- Roots without a `dict` entry fall back to `quranRoots.generalmeaningindo`.

## Repository Layout
| Path | Purpose |
|---|---|
| `qqref.py` | Desktop PyQt6 app (reads `quran.db` directly) |
| `qqref-compose/` | Active Jetpack Compose Android app; Gradle task `copyQuranDb` bundles `../quran.db` |
| `qqref_web/` | Web app logic (`core.js`, `app.js`, `app.css`, `app.html`); `core.js` is shared with `txt2html.py` |
| `qqref2html.py` | Builds self-contained offline `qqref.html` (rerun after `quran.db` or `qqref_web/` changes) |
| `txt2html.py` | Builds `KamusAlQuran.html` from `KamusAlQuran.txt` (uses `qqref_web/core.js`; `--no-roots` without PyQt6/db) |
| `android/` | Legacy XML/View Android app (also currently holds `app/src/main/res/font/lpmq.ttf` used by `qqref.py`/`qqref2html.py`) |
| `quran.db` | Shared SQLite database (tracked in git) |
| `KamusAlQuran.txt` | Source of truth for `dict` table (Indonesian Qur'an dictionary) |
| `KamusAlQuranAll_Optimized.pdf` | Scanned source book for `KamusAlQuran.txt` |
| `tools/build_dict.py` | Rebuilds `dict` from `KamusAlQuran.txt` (`--dry` to preview) |
| `tools/dict_root_overrides.txt` | Hand-verified root overrides applied by `build_dict.py` |
| `tools/build_kemenag.py` | Populates `word.wordar_kemenag` (`--write` to apply) |
| `tools/web_parity.py` | Verifies `qqref_web/core.js` against `qqref.py` using Node.js |
| `tools/toc_pages.py` | Checks `TOC-All.csv` against headings in `KamusAlQuran.txt` (read-only) |
| `notes.txt` | Data-prep exception lists, open Arabic checks, and judgment calls |

## Database (`quran.db`)
- `suratinfo` (114): surah names, Indonesian translation, ayah count, juz
- `ayah` (6,236): `ayahar` (Kemenag Arabic text), `translateindo`
- `word` (77,431): word-by-word data. `wordar` = Madinah spelling, `wordar_kemenag` = Kemenag spelling. Apps display `COALESCE(wordar_kemenag, wordar)`. Includes `rootletters`.
- `quranRoots` (1,796): root letters with general meaning (EN/ID, including `generalmeaningindo`)
- `dict` (1,632; 20 NULL roots): `headword, root, id_trans, body`, built from `KamusAlQuran.txt`
- `bookmark`: desktop bookmarks (Compose Android stores user bookmarks separately in device `userdata.db`)

## Hard Rules
1. **Back up `quran.db` before any write** to the next free `quran.db.bakN` name (matches `.gitignore` `*.bak[0-9]*`).
2. **Data changes via repeatable scripts** in `tools/` with a dry-run mode.
3. **Record exceptions and judgment calls in `notes.txt`**, not only in chat.
4. **Commit only when asked** (`quran.db` is tracked in git).
5. **Never edit `dict` in `quran.db` directly.** `KamusAlQuran.txt` is the source of truth; `build_dict.py` drops and rebuilds the whole `dict` table.
6. **Guard `KamusAlQuran.txt` encoding and tail:** after any edit outside VS Code (e.g. Word/LibreOffice), verify it is still **UTF-8** and ends with the `يَاءٌ` entry before rebuilding `dict`.
7. **Manual root overrides** go in `tools/dict_root_overrides.txt` (`headword = root` in DB spelling with hamza as `ا`; `headword = -` explicitly stores `NULL`).

## Dictionary Rebuild Workflow
1. Verify `KamusAlQuran.txt` is UTF-8 and ends with `يَاءٌ`.
2. Back up `quran.db` to the next `quran.db.bakN`.
3. Test on a scratch copy first: `python3 tools/build_dict.py KamusAlQuran.txt <scratch_copy.db>` and diff `dict` entry-by-entry against `quran.db`; show the owner which entries changed.
4. On approval, apply to `quran.db`: `python3 tools/build_dict.py KamusAlQuran.txt quran.db` (pass `--dry` as 3rd arg to preview only).
5. Regenerate web artifacts (`/usr/bin/python3 qqref2html.py`, `/usr/bin/python3 txt2html.py`) and run `/usr/bin/python3 tools/web_parity.py`.
6. Rebuild the `qqref-compose/` APK so `copyQuranDb` bundles the updated `quran.db`.

## Build & Environment Notes
- **PyQt6 tools (`qqref.py`, `qqref2html.py`, `txt2html.py`, `tools/web_parity.py`):** invoke with `/usr/bin/python3` (`python3` on PATH may resolve to `venv-linux`, which does not have PyQt6).
- **Android / Gradle:** system JDK 25 is too new for Gradle. Use Android Studio's JDK 21:
  ```bash
  cd qqref-compose && JAVA_HOME=~/.jdks/jbr-21.0.11 ./gradlew assembleDebug
  ```
  (Use `installDebug` to deploy to a connected device/emulator.)
- **Test devices:** emulator AVD `Medium_Phone_API_37.0` and a dedicated USB Samsung tablet (`SM-T720`; installing and clearing app data on it is fine). When both are connected, check `adb devices` and pass `adb -s <serial>`.

## Current Status (Snapshot: 2026-12-13)
- `KamusAlQuran.txt` was proofread across pages 1–2500+ and `dict` rebuilt on 2026-12-11 (1,632 entries, 0 empty bodies, 20 NULL roots); `qqref.html` regenerated.
- `quranRoots.generalmeaningindo` fallback is implemented in `qqref.py`, `qqref2html.py`, and Android.
- `qqref-compose/` is active with Surah/Pilih Ayat/Per Kata, Kata Dasar, Asmaul Husna, Bookmarks, share/process-text intents (`ACTION_SEND`, `ACTION_PROCESS_TEXT`), and pre-warmed indices / pre-computed word-detail HTML.
- Detailed open data/Arabic items live in `notes.txt`; historical pre-Dec session notes remain in `CLAUDE.md`.
