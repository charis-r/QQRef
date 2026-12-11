# QQRef Compose Walkthrough

`qqref-compose` is a modern Android application built with **Jetpack Compose** and **Kotlin**, designed as a comprehensive Quran Reference and Root Word Dictionary tool.

---

## Architecture Overview

```mermaid
graph TD
    A[MainActivity] --> B[MainScreen - Navigation & Scaffold]
    B --> C[SurahScreen / QuranViewModel]
    B --> D[RootScreen / RootViewModel]
    B --> E[AsmaScreen / AsmaViewModel]
    B --> F[BookmarkScreen / UserDb]

    C --> G[QuranDb / SQLite Assets]
    D --> G
    C --> H[WordDetailSheet]
    E --> I[asmaulhusna.json]
```

---

## Core Features & Components

### 1. Main Navigation & Navigation Hub
- **File:** [MainScreen.kt](file:///media/Data/Dads/OTHER_PRJ/Quran/ClaudeAssisted/qqref-compose/app/src/main/java/com/michrohm/qqref/ui/MainScreen.kt)
- **Description:** Uses Material 3 `Scaffold` and `NavigationBar` to manage 4 main screens:
  - 📖 **Al-Qur'an (Surah)**
  - 🔍 **Kata Dasar (Root Words)**
  - ✨ **Asmaul Husna**
  - 🔖 **Bookmark**

---

### 2. Al-Qur'an View
- **Files:** [SurahScreen.kt](file:///media/Data/Dads/OTHER_PRJ/Quran/ClaudeAssisted/qqref-compose/app/src/main/java/com/michrohm/qqref/ui/SurahScreen.kt), [QuranViewModel.kt](file:///media/Data/Dads/OTHER_PRJ/Quran/ClaudeAssisted/qqref-compose/app/src/main/java/com/michrohm/qqref/ui/QuranViewModel.kt)
- **Features:**
  - Dual view modes: **Per Ayah** (full verse text and Indonesian translation) and **Per Kata** (word-by-word layout with individual translations).
  - Search by Surah name or Ayah index.
  - Interactive word tapping: Tapping any word opens the [WordDetailSheet](file:///media/Data/Dads/OTHER_PRJ/Quran/ClaudeAssisted/qqref-compose/app/src/main/java/com/michrohm/qqref/ui/WordDetailSheet.kt) displaying root word analysis, grammatical info, and dictionary definitions.
  - Quick bookmarking & copy-to-clipboard functionality.

---

### 3. Root Word Dictionary (Kata Dasar)
- **Files:** [RootScreen.kt](file:///media/Data/Dads/OTHER_PRJ/Quran/ClaudeAssisted/qqref-compose/app/src/main/java/com/michrohm/qqref/ui/RootScreen.kt), [RootViewModel.kt](file:///media/Data/Dads/OTHER_PRJ/Quran/ClaudeAssisted/qqref-compose/app/src/main/java/com/michrohm/qqref/ui/RootViewModel.kt), [LatinRoots.kt](file:///media/Data/Dads/OTHER_PRJ/Quran/ClaudeAssisted/qqref-compose/app/src/main/java/com/michrohm/qqref/LatinRoots.kt)
- **Features:**
  - Search Quranic root words using Arabic letters or Latin transliteration.
  - Interactive Arabic root keyboard grid for fast searching.
  - View all occurrences of a root word across the Quran with cross-navigation directly into the specific Surah and Ayah.

---

### 4. Asmaul Husna (99 Names of Allah)
- **Files:** [AsmaScreen.kt](file:///media/Data/Dads/OTHER_PRJ/Quran/ClaudeAssisted/qqref-compose/app/src/main/java/com/michrohm/qqref/ui/AsmaScreen.kt), [AsmaViewModel.kt](file:///media/Data/Dads/OTHER_PRJ/Quran/ClaudeAssisted/qqref-compose/app/src/main/java/com/michrohm/qqref/ui/AsmaViewModel.kt), [asmaulhusna.json](file:///media/Data/Dads/OTHER_PRJ/Quran/ClaudeAssisted/qqref-compose/app/src/main/assets/asmaulhusna.json)
- **Features:**
  - Displays the 99 Names of Allah in Arabic, transliteration, Indonesian translation, and explanation.
  - Search filtering by name or meaning.

---

### 5. Bookmark Management & Descriptions
- **Files:** [BookmarkScreen.kt](file:///media/Data/Dads/OTHER_PRJ/Quran/ClaudeAssisted/qqref-compose/app/src/main/java/com/michrohm/qqref/ui/BookmarkScreen.kt), [BookmarkDialog.kt](file:///media/Data/Dads/OTHER_PRJ/Quran/ClaudeAssisted/qqref-compose/app/src/main/java/com/michrohm/qqref/ui/BookmarkDialog.kt), [QuranDb.kt](file:///media/Data/Dads/OTHER_PRJ/Quran/ClaudeAssisted/qqref-compose/app/src/main/java/com/michrohm/qqref/QuranDb.kt)
- **Features:**
  - **Add Description Dialog**: Interactive popup when bookmarking an Ayah from the Quran screen (`SurahScreen.kt`) allowing users to add custom notes/descriptions.
  - **Edit & Delete Existing Bookmarks**: Edit bookmark descriptions at any time from both `SurahScreen` and `BookmarkScreen`.
  - **Local Persistence**: Stored on device via `UserDb` SQLite database with `description` column.

---

### 6. Data Layer & Assets
- **Files:** [QuranDb.kt](file:///media/Data/Dads/OTHER_PRJ/Quran/ClaudeAssisted/qqref-compose/app/src/main/java/com/michrohm/qqref/QuranDb.kt), [Quran.kt](file:///media/Data/Dads/OTHER_PRJ/Quran/ClaudeAssisted/qqref-compose/app/src/main/java/com/michrohm/qqref/Quran.kt)
- **Mechanism:**
  - `QuranDb` copies the pre-populated `quran.db` from `assets/` to internal storage on APK update.
  - Reads Surah info, Ayah text, word breakdown, root word indices, and dictionary entries efficiently via raw SQL queries.
  - Uses custom `LpmqFontFamily` (`res/font/lpmq.ttf`) for standard Quranic typography.
