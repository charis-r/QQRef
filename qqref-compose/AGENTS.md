# AGENTS.md — QQRef Compose Project Context & Guidelines

> Extends the repository root `../AGENTS.md` with Compose-specific details (`applicationId "com.michrohm.qqref.compose"`).

`qqref-compose` is a modern Android application built with **Jetpack Compose** and **Kotlin**. It serves as a comprehensive Quran Reference, Word-by-Word Analyzer, Root Word Dictionary (Kata Dasar), Asmaul Husna, and Bookmark Manager.

---

## 1. Owner Profile & Working Style
- **Owner Background:** Veteran programmer (assembly era background), deep domain knowledge of Quranic Arabic, and reader of Arabic text.
- **Communication & Pace:** Work in small, clear, deliberate steps. Explain architectural decisions or Android platform conventions when proposing changes.
- **Language:** UI text, descriptions, and translations are in **Indonesian** (Kemenag translation standard).

---

## 2. Protected Features & Core Domain Rules
- **Verse Query Parsing Syntax:** Flexible verse query syntax (e.g. `2:255`, `yasin:1-12`, `11:4-5`, `11:4,6`). **This is a core signature feature of QQRef—protect it in all changes.**
- **Indonesian Quranic Standard:** Use Kemenag translation text and LPMQ Quranic font (`res/font/lpmq.ttf`).
- **Interactive Deep Links:** 
  - Tapping Ayah items in search/Pilih Ayat or Bookmark screens navigates directly to the **Surat View** tab and automatically scrolls to the verse in its full Surah context.
  - Tapping individual words in word-by-word mode opens the morphological [WordDetailSheet](file:///media/Data/Dads/OTHER_PRJ/Quran/ClaudeAssisted/qqref-compose/app/src/main/java/com/michrohm/qqref/ui/WordDetailSheet.kt).

---

## 3. Architecture & Key Components

```mermaid
graph TD
    A[MainActivity] --> B[MainScreen - NavHost & NavigationBar]
    B --> C[SurahScreen / QuranViewModel]
    B --> D[RootScreen / RootViewModel]
    B --> E[AsmaScreen / AsmaViewModel]
    
    C --> F[BookmarkScreen / UserDb]
    C --> G[QuranDb - Assets Copy]
    D --> G
    C --> H[WordDetailSheet]
    E --> I[asmaulhusna.json]
```

### Main Navigation ([MainScreen.kt](file:///media/Data/Dads/OTHER_PRJ/Quran/ClaudeAssisted/qqref-compose/app/src/main/java/com/michrohm/qqref/ui/MainScreen.kt))
- Uses Material 3 `Scaffold` and `NavigationBar` managing 3 primary section tabs:
  - 📖 **Al-Qur'an / Surah** (`"surah"`)
  - 🔍 **Kata Dasar / Root Words** (`"root"`)
  - ✨ **Asmaul Husna** (`"asma"`)

### Al-Qur'an Screen ([SurahScreen.kt](file:///media/Data/Dads/OTHER_PRJ/Quran/ClaudeAssisted/qqref-compose/app/src/main/java/com/michrohm/qqref/ui/SurahScreen.kt) & [QuranViewModel.kt](file:///media/Data/Dads/OTHER_PRJ/Quran/ClaudeAssisted/qqref-compose/app/src/main/java/com/michrohm/qqref/ui/QuranViewModel.kt))
- 4 Top Tabs: **Daftar Surat**, **Surat View**, **Pilih Ayat** (Search), and **Bookmark**.
- Supports **Per Ayah** and **Per Kata** (word-by-word) viewing modes.
- Tapping any Ayah card in Pilih Ayat or Bookmark view navigates to Surat View and scrolls directly to that verse in context.

### Root Word Dictionary ([RootScreen.kt](file:///media/Data/Dads/OTHER_PRJ/Quran/ClaudeAssisted/qqref-compose/app/src/main/java/com/michrohm/qqref/ui/RootScreen.kt) & [RootViewModel.kt](file:///media/Data/Dads/OTHER_PRJ/Quran/ClaudeAssisted/qqref-compose/app/src/main/java/com/michrohm/qqref/ui/RootViewModel.kt))
- Search Quranic root words via Arabic letters or Latin transliteration ([LatinRoots.kt](file:///media/Data/Dads/OTHER_PRJ/Quran/ClaudeAssisted/qqref-compose/app/src/main/java/com/michrohm/qqref/LatinRoots.kt)).
- Displays dictionary entries rendered via WebView ([DictHtml.kt](file:///media/Data/Dads/OTHER_PRJ/Quran/ClaudeAssisted/qqref-compose/app/src/main/java/com/michrohm/qqref/DictHtml.kt)) with theme-aware CSS styling.
- Lists all occurrences of the root word across the Quran.

### Asmaul Husna ([AsmaScreen.kt](file:///media/Data/Dads/OTHER_PRJ/Quran/ClaudeAssisted/qqref-compose/app/src/main/java/com/michrohm/qqref/ui/AsmaScreen.kt) & [AsmaViewModel.kt](file:///media/Data/Dads/OTHER_PRJ/Quran/ClaudeAssisted/qqref-compose/app/src/main/java/com/michrohm/qqref/ui/AsmaViewModel.kt))
- Displays 99 Names of Allah loaded from `assets/asmaulhusna.json`.
- Features numbered badges (1–99), expandable cards, and global "Buka Semua" / "Tutup Semua" controls.

### Bookmark Manager ([BookmarkScreen.kt](file:///media/Data/Dads/OTHER_PRJ/Quran/ClaudeAssisted/qqref-compose/app/src/main/java/com/michrohm/qqref/ui/BookmarkScreen.kt) & [BookmarkDialog.kt](file:///media/Data/Dads/OTHER_PRJ/Quran/ClaudeAssisted/qqref-compose/app/src/main/java/com/michrohm/qqref/ui/BookmarkDialog.kt))
- Saves verses with custom descriptions/notes (default: `"last read"`).
- Uses interactive dialog for adding and editing bookmark descriptions.
- Stored locally on device via `UserDb` SQLite database.

---

## 4. Data Layer & SQLite Database (`quran.db`)
- **Shared Database (`quran.db`):**
  - Copied at build time by Gradle task `copyQuranDb` from `../quran.db` into APK `assets/`.
  - Extracted at runtime by [QuranDb.kt](file:///media/Data/Dads/OTHER_PRJ/Quran/ClaudeAssisted/qqref-compose/app/src/main/java/com/michrohm/qqref/QuranDb.kt) into app internal storage.
  - Tables: `suratinfo` (114 surahs), `ayah` (6236 verses), `word` (77431 words), `dict` (1632 dictionary entries), `quranRoots` (1796 root letters).
- **User Database (`userdata.db`):**
  - SQLite table `bookmark` (`surahid`, `ayahnumber`, `description`) managed by `UserDb` class in `QuranDb.kt`.

---

## 5. UI Theming & Styling Guidelines
- **App Theme ([Theme.kt](file:///media/Data/Dads/OTHER_PRJ/Quran/ClaudeAssisted/qqref-compose/app/src/main/java/com/michrohm/qqref/ui/theme/Theme.kt)):**
  - **`dynamicColor = false`** by default to preserve the app's signature Green/Gold palette across Android 12+ devices.
  - **Light Mode:** GreenLight (`#E3F2E7`) surface/background with dark text (`#193022`).
  - **Dark Mode:** GreenDark (`#1D3527`) background / pure black panel cards (`#000000`) with white text (`#FFFFFF` / `#E3F2E7`).
- **Input Fields:** All input/search text fields feature clear (X icon) trailing icons when non-empty.
- **Typography:** Uses LPMQ Isep Misbah (`res/font/lpmq.ttf`) for standard Quranic Arabic text.

---

## 6. Build & Verification
- **Gradle Tasks:**
  - Build Debug APK: `:app:assembleDebug`
  - Shell command (from `qqref-compose/`, using JDK 21): `JAVA_HOME=~/.jdks/jbr-21.0.11 ./gradlew assembleDebug` (or `installDebug`)
- **Verification:** Always verify Gradle builds after making code changes.
