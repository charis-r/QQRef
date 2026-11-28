# QQRef — Quick Qur'an Ref

A personal Qur'an reference app, in use for years. The original is an Android app; desktop ports
are being built on top of one shared SQLite database (`quran.db`).

**Maintained apps: `qqref.py` (PyQt6, also used on Windows) and `android/` only.** Port new
features and fixes to these two; `QQRefWin/` is frozen (the Tkinter port
`qqref_tk.py` was removed on 2026-11-24).

**The most important feature is the verse query syntax** (e.g. `2:255;3:1-5`, fuzzy surah names).
No other Qur'an app has it. Protect it in every change. Root words and the dictionary are secondary.

## Owner and working style
- Veteran programmer (from the assembly era), new to Android. Explain the *why* behind Android or
  platform conventions.
- Work in small steps. Explore and propose first, then change. The owner likes to think things over
  before committing.
- The owner reads Arabic and can check roots and spelling. Ask instead of guessing on Arabic data.
- UI and translation language is Indonesian (Kemenag translation).

## Layout
| Path | What it is |
|---|---|
| `android/` | The Android app (Kotlin, package `com.michrohm.qqref`), Gradle project, reads `quran.db` (`quran/QuranDb.kt`). Build bundles `../quran.db` (task `copyQuranDb`). Query parsing: `quran/Quran.kt` (`loadAyahsList`, `processSurat`) |
| `qqref.py` | Desktop port, PyQt6. Reads everything from `quran.db` |
| `QQRefWin/` | Windows desktop port, C# WinForms (.NET 8). **Frozen** (not maintained since 2026-11-21) |
| `quran.db` | Shared database (see below) |
| `KamusAlQuranAll_Optimized.pdf` | The printed Kamus Al-Qur'an (32 MB): original source of `KamusAlQuran.txt` |
| `KamusAlQuran.txt` | Source text for the `dict` table (Indonesian Qur'an dictionary) |
| `txt2html.py` | KamusAlQuran.txt -> KamusAlQuran.html: root words red in quotes, search box = Kata Dasar search (uses `qqref_web/core.js`). Needs PyQt6 + quran.db (`--no-roots` without) |
| `qqref2html.py` | Builds `qqref.html`: all of qqref.py as one offline web page (~4 MB, data + font inside) for sharing with people who won't install anything. Needs PyQt6. Rerun after quran.db changes |
| `qqref_web/` | The web page: `core.js` (logic of qqref.py ported: verse query, roots, Latin search, dict rendering; **change together with qqref.py**), `app.js` (screens), `app.css`, `app.html` |
| `tools/web_parity.py` | Checks `core.js` against qqref.py with node (query, surah names, roots, Latin, all dict bodies and root links) |
| `tools/build_dict.py` | Builds `dict` from KamusAlQuran.txt (`--dry` to preview); fixed roots from `tools/dict_root_overrides.txt` |
| `tools/build_kemenag.py` | Adds `word.wordar_kemenag` (`--write` to apply) |
| `TOC-All.csv` | The book's table of contents (headword, printed page), 1623 rows, from the owner. `TOC-All-corrected.csv`: same rows with the page from the txt `--- Page N ---` markers (txt page = PDF page) |
| `tools/toc_pages.py` | Matches TOC-All.csv with the KamusAlQuran.txt headings (reads only): corrected TOC + report of entries without a readable heading. Rerun after txt edits (line numbers shift) |
| `notes.txt` | Data-prep exception lists and suggested fixes (sections 0–5, A, B, K, M, T) |
| `android/app/src/main/res/font/lpmq.ttf` | Arabic font (LPMQ Isep Misbah), also used by `qqref.py` and `qqref2html.py` |

## Database (`quran.db`)
- `suratinfo` (114): surah names, translation, ayah count, juz
- `ayah` (6236): `ayahar` (Kemenag Arabic text), `translateindo`
- `word` (77431): word by word. `wordar` = Madinah spelling, `wordar_kemenag` = Kemenag spelling
  cut from `ayah.ayahar`. The apps show `COALESCE(wordar_kemenag, wordar)`. Also has `rootletters`
- `quranRoots` (1796): root letters with general meaning (EN/ID)
- `dict` (1604): `headword, root, id_trans, body`, built from KamusAlQuran.txt
- `bookmark`: created by the desktop apps on first run

## Rules
- **Back up `quran.db` before any change that writes to it** (`quran.db.bakN`, the next free number).
  Backups are git-ignored. Existing ones: `.bak` (original), `.bak2` (before `wordar_kemenag`),
  `.bak3` (before the 2026-11-19 `dict` rebuild), `.bak4` … `.bak10` (before later `dict` rebuilds).
- Do data changes through a script in `tools/` with a dry-run mode, so they can be rerun.
- Record exceptions and judgment calls in `notes.txt`, not just in chat.
- `quran.db` is tracked in git. Commit only when asked.
- **`KamusAlQuran.txt` is the source of truth for `dict`. Never edit `dict` in `quran.db` directly**:
  `build_dict.py` drops and rebuilds the whole table, so direct edits are lost (a direct edit once
  also cut entry `أَتَى` short).
- Roots the owner fixes by hand go in `tools/dict_root_overrides.txt` (`headword = root`, root in
  db spelling with hamza as ا; `headword = -` = no root on purpose, stored as NULL).
  `build_dict.py` applies them before automatic matching.

## Editing the dictionary (workflow)
1. The owner fixes text in `KamusAlQuran.txt` while using the app (git keeps track of the edits).
2. When enough changes have built up, the owner asks for a rebuild. Then:
   - back up `quran.db` to the next `quran.db.bakN`;
   - `python3 tools/build_dict.py KamusAlQuran.txt <scratch copy of quran.db>` and compare the
     scratch `dict` with the real one entry by entry; show the owner which entries changed;
   - on approval, run it on `quran.db` itself:
     `python3 tools/build_dict.py KamusAlQuran.txt quran.db` (`--dry` as 3rd arg = preview only);
   - rebuild the Android APK so it bundles the new `quran.db`.

## Status (update at the end of each session)
_Last updated: 2026-11-25_
- `dict` table built. Root fixes in `notes.txt` section 2 are **confirmed correct but not yet
  applied** (the owner chose to keep this as rough data prep for now). Section 3: headwords
  corrected by the owner (2026-11-21), roots **not yet synced** (21 still NULL). 7 suggested roots are
  missing from `quranRoots`. Still open: add them there, or only to `dict`?
- `word.wordar_kemenag` added. Exceptions are in `notes.txt` section K.
- Desktop ports `qqref.py` and `QQRefWin/` (frozen) exist and are committed (`qqref_tk.py` removed 2026-11-24).
- `android/` created: Android app on `quran.db` (notes.txt section M). Committed. Tested on the
  emulator, not yet on a real device. Open: juz fix for An-Nisa' (M.1), `'null'` translations (M.2).
- `android/` root detail (word dialog + Kata Dasar) now reads `dict` via `quran/DictHtml.kt`
  (port of qqref.py `body_to_html`); panel is half the screen high. Builds; not checked on a device.
  Roots without a `dict` entry (324) fall back to the old `quranRoots` meaning (M.4).
- `android/` now has the desktop's forgiving root lookup (`quran/RootIndex.kt`) and fuzzy surah
  names without "Al-" prefix (`Quran.getMostSimilar`). Tested on the emulator.
- Shell build works with Android Studio's JDK 21 (system JDK 25 is too new for Gradle 8.7):
  `cd android && JAVA_HOME=~/.jdks/jbr-21.0.11 ./gradlew installDebug`. Debug package is
  `com.michrohm.qqref.dbtest`; emulator AVD `Medium_Phone_API_37.0`.
- `quran.db` is now compressed inside the APK (`noCompress` removed from `build.gradle.kts`):
  debug APK 25.6 MB -> 13.6 MB. Still to check: the first-run copy from the compressed asset
  (fresh install on the emulator or the test tablet).
- Test devices: the emulator, and a Samsung tablet (SM-T720) on USB kept for this development.
  Installing and clearing app data on the tablet is fine. When both are connected, pick one with
  `adb -s <serial>` (check `adb devices`).
- `dict` rebuilt 2026-11-19 from the proofread `KamusAlQuran.txt` (1562 entries, was 1563): 775 entries
  changed, 8 headwords renamed and 1 dropped (e.g. `الأَرْضُ`→`أَرْضٌ`). `الإِرَمُ` is not a headword (its text now belongs to
  `أَرِيْكٌ`). `سَبْطٌ`/`سَبْعٌ` swap fixed. Debug APK rebuilt and installed on the tablet. `غَضَّ` still has an empty body.
- `dict` rebuilt again 2026-11-20 (backup `.bak4`): new entry `شَرَى` (split from `شَرَك`), `-----` added in `شَطَا`.
  1563 entries. Debug APK (with the new launcher icons) installed on the tablet; checked OK by the owner.
- 2026-11-20: `qqref.py` Kata Dasar accepts Latin words in Indonesian spelling (`ramadhan`, `sholat`):
  fuzzy match to roots (`latin_slots` / `latin_cost`, `QuranDB.latin_roots`), candidate list to pick from.
  Owner tested it: good. Kata Dasar header shrunk (14pt, fixed height, hidden while candidates show).
- 2026-11-20: Latin root search ported to `android/`: `quran/LatinRoots.kt` (same tables and weights as
  qqref.py; **change both together**). Ranking checked identical to Python for 49 test words.
  In Kata Dasar, input with no Arabic letters shows a candidate list (root, meaning, count) in place of
  the detail view; tap opens the root, Back returns to the list. Installed on the tablet, smoke-tested.
- `dict` rebuilt 2026-11-20 (backup `.bak5`) after the owner added pages 851-900 to KamusAlQuran.txt:
  1608 entries (+45, `رَضِيَ` … `رَيْعٌ`; `رَضَعَ` no longer cut off at page 850). New roots left NULL:
  `رَعُنَ`, `رَفَّ` (notes.txt section 3). Debug APK rebuilt and installed on the tablet; `ر م ض` checked.
- Search box in `android/` Kata Dasar now fills the row between the root label and Go.
- `dict` rebuilt 2026-11-21 (backup `.bak6`): owner corrected the section 3 headwords in
  KamusAlQuran.txt. 8 now get a root automatically; 25 still have root NULL (roots not synced yet,
  notes.txt section 3 lists them with unchecked root suggestions). Debug APK rebuilt with the new
  `quran.db` but **not installed** (tablet not connected): run `installDebug` when it is.
  QQRefWin builds on Linux with `dotnet build -p:EnableWindowsTargeting=true`; it and the Python
  ports read `quran.db` directly, so they need no rebuild for data changes.
- `dict` rebuilt again 2026-11-21 (backup `.bak7`): owner resolved notes.txt 1.2, 1.3, 1.6
  (duplicates, empty غَضَّ, multi-form headings) and set 4 roots (now in
  `tools/dict_root_overrides.txt`). 1604 entries, no empty bodies. notes.txt dict part rewritten:
  resolved items removed, rowids updated, new section 0 lists Arabic text for the owner to check
  (e.g. أَنَّ now a headword twice, verse 2:124 in عَهِدَ retyped with errors). Apps not rebuilt.
- `dict` rebuilt 2026-11-23 (backup `.bak8`) after a large correction round by the owner: 237 bodies
  corrected, `أُدُنٌ`→`أُذُنٌ` (override line removed, root now found directly), `جَمْلُ الْجَمَالَ`→`جَمُلَ`,
  new entry `جَمَحَ` (its text used to sit at the end of `جَلُو`). 1605 entries, 21 roots NULL.
  notes.txt rowids renumbered (+1 after rowid 250). Still open in section 0: `أَنَّ` twice / "dan dan".
  Debug APK rebuilt and installed on the tablet; the db copy from the compressed asset worked there
  (same size as the PC copy). `qqref.py`: Arabic font raised to 18pt (`AR_PT`, `AR_WORD_PT`).
- 2026-11-23: red root-word links in dict Qur'an quotes, in `qqref.py` (`link_quote`, `quote_key`,
  `QuranDB.ayah_words`, `MainWindow.open_word`) and `android/` (`DictHtml.linkQuote` / `quoteKey` /
  `handleWordLinks`, `Quran.getAyahWords`; **change both together**). Quote words are matched in order
  to the ayah from the `[s]:a` ref; a word is red when `word.rootletters == dict.root` (strict).
  7570 links in total; click opens the ayah per kata with the word marked. Tested on the tablet.
- 2026-11-23: both apps also colour root words red (no link) in hadith and poem quotes. Best effort:
  `qqref.py` `root_word_test` / `_root_letters_fit`, `android/` `quran/RootWords.kt` (**change both
  together**; checked identical on 44145 quote words). A spelling known from the Qur'an (minus prefix
  / suffix) is decided by its Qur'an root; otherwise a letter rule (root letters in order, other
  letters from سألتمونيها, weak-letter and افتعل handling) if the root has a letter outside سألتمونيها.
  Marks 633 words in 533 of 734 hadith/poem lines. Installed on the tablet.

- 2026-11-24: `txt2html.py` marks root words in all quotes (verses strict as `link_quote`, others
  `root_word_test`, imported from qqref.py) and adds a sticky search bar with the Kata Dasar search
  (Arabic root/word + Latin candidates). JS checked identical to Python (85 Latin words, 6404 Arabic inputs).
- `dict` rebuilt 2026-11-24 (backup `.bak9`): `صَلَا` split into `صَلَا` (fire, root ص ل ي, matching the
  word table) and new `صَلَّى` (prayer, ص ل و, rowid 825); both in `dict_root_overrides.txt`. Also took in
  the owner's uncommitted text edits (48 entries). 1606 entries, 21 roots NULL. notes.txt rowids +1 after
  824; section 0 lists other entries that may cover two roots (unchecked). KamusAlQuran.html regenerated,
  debug APK installed on the tablet.
- 2026-11-24: `qqref2html.py` + `qqref_web/`: qqref.py as a single offline web page `qqref.html`
  (all 5 tabs, word dialog, bookmarks in localStorage with export/import). `tools/web_parity.py`: core.js
  equals Python on all checks. Known qqref.py bug not copied: `2:1,1` per kata gives words only to the
  last copy (QuranDB.ayahs by_id). txt2html.py now uses core.js (one JS copy). Tested in headless Firefox
  (desktop and 390 px phone width), not yet on a real phone.
- 2026-11-25: `android/` tab communication moved to a shared `quran/QuranViewModel.kt`
  (`openAyah`, `target`, `tabRequests`): fragments set their own list click listeners, SuratFragment
  observes `target`; `jumpToSurat`, the `android:switcher` lookup for Surat and the adapter's
  mailbox fields are gone. Deep link `s:a` without word id no longer crashes. Tested on the tablet
  (all tab jumps, deep link, activity recreate). Bookmarks refresh too (`vm.bookmarksChanged()` /
  `bookmarksVersion`): no fragment lookup by tag is left. Possible next: ViewPager2. Tapping a
  bookmark only expands it, and its context menu (Edit/Hapus) opens only from the expanded part:
  **intended, keep it** (the owner reads the ayah before deleting).
- 2026-11-25: Surat tab keeps its scroll position (row + pixel offset + per kata) when the pager
  rebuilds it or Android recreates the activity (`QuranViewModel.suratScroll`, saved on scroll
  idle; a new `openAyah` clears it). Fixed off-by-one: jumps into Al-Fatihah / At-Taubah (no
  basmalah row) landed one ayah late. `src/` removal fallout fixed: font path in `qqref.py` /
  `qqref2html.py` and icon in `qqref.desktop` now point into `android/`. Tested on the tablet.
- 2026-11-25: **dict rebuild pending.** Owner made `جَزَاءٌ` a headword in KamusAlQuran.txt (was
  glued onto `جُزْءٌ`); trial build OK (1607 entries). Details and rebuild steps: notes.txt section 0.
- 2026-11-25: TOC check (`tools/toc_pages.py`, notes.txt section T): 1590 of 1623 TOC headwords
  match a txt heading; **30 entries are in the txt without a heading build_dict.py can read**
  (`<word :>`, `word ():`, heading at a line end, or no heading at all), so their text is glued
  onto the entry before (like جَزَاءٌ was). 3 not found. Owner to fix headings in KamusAlQuran.txt.
- 2026-11-25 (later): owner and Claude fixed those headings in KamusAlQuran.txt; now all 1623 TOC
  rows match a readable heading. TOC is a fresh OCR (headword spelling and pages unreliable);
  spelling disputes are settled by the roots of the verses an entry quotes. Trial build 1640
  entries, **not rebuilt yet** (with جَزَاءٌ).
- 2026-11-25 (evening): owner typed the start of طَوْقٌ (txt page 1401) and fixed 9 of the 10
  heading spellings of notes.txt T.2 b. Trial build still 1640 entries, 24 roots NULL. Still open
  (notes.txt T.2).
- `dict` rebuilt 2026-11-25 late (backup `.bak10`): جَزَاءٌ, all the TOC heading fixes, the
  owner's later round (سَرَطَ, دَيْنٌ, شَكَرَ, بَظَرَ, new دَرَّ split off دَخَنَ, meanings, bodies) and
  6 new overrides (سَالَ, سَبَخَ, شَعَفَ, رَعُنَ, بَظَرَ, تَتْرَى). 1641 entries, 20 roots NULL.
  notes.txt rowids renumbered (sections 0-3, A, B). KamusAlQuran.html and qqref.html regenerated
  (`web_parity.py` OK); debug APK installed on the tablet, but the tablet dropped off USB before
  the db copy on it could be checked. Run the PyQt6 tools with `/usr/bin/python3`: the
  `python3` on PATH is `venv-linux`, which has no PyQt6.
  Still open (notes.txt T.2): سَرَطَ meaning and root; الْبَاءُ root (ب و ا, wrong); OCR errors in
  the طَوْقٌ text (verse 3:180); small Arabic points (سَاغَ, ثُوْرٌ, تَبَرَ, نعائی); weak-letter
  roots (T.2 d); "Kata Artinya" in سَلَحَ (T.2 e).
- 2026-11-27: KamusAlQuran.txt had been saved from MS Word as UTF-16 and cut off at txt page
  1495. Repaired: surviving part (owner's correction round, 79 entries) + rest of commit 0458a28,
  back in UTF-8 (notes.txt T.5), committed (0fe9daa). A later owner round (139 `-----` footnote
  separators, small fixes) is uncommitted; `dict` not rebuilt since 2026-11-25. notes.txt cleaned
  of done items 2026-11-27 (txt line numbers refreshed). **After any edit outside VS Code,
  check that the txt is still UTF-8 and ends with the يَاءٌ entry** before building `dict`.

### Next steps / ideas
