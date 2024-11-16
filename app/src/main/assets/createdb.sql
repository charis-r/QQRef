CREATE TABLE "suratinfo" (
	"id"	INTEGER NOT NULL,
	"suratname"	TEXT NOT NULL UNIQUE,
	"surattext"	TEXT,
	"suratterjemahan"	TEXT,
	"countayat"	INTEGER,
	"juz"	TEXT,
	PRIMARY KEY("id" AUTOINCREMENT)
);
CREATE INDEX "suratinfo_id_idx" ON "suratinfo" ("id");
CREATE INDEX "suratinfo_suratname_idx" ON "suratinfo" ("suratname");
CREATE TABLE "quranRoots" (
	"id"	INTEGER NOT NULL,
	"rootletters"	TEXT NOT NULL,
	"generalmeaningen"	TEXT,
	"generalmeaningindo"	TEXT,
	PRIMARY KEY("id" AUTOINCREMENT)
);
CREATE UNIQUE INDEX "quranRoots_id_idx" ON "quranRoots" ("id");
CREATE INDEX "quranRoots_root_letters_idx" ON "quranRoots" ("rootletters" ASC);
CREATE TABLE "word" (
	"id"	INTEGER NOT NULL,
	"surahid"	INTEGER NOT NULL,
	"ayahid"	INTEGER NOT NULL,
	"position"	INTEGER NOT NULL,
	"rootlettersid"	INTEGER,
	"wordar"	TEXT NOT NULL,
	"translateindo"	TEXT,
    "rootletters"	TEXT,
	PRIMARY KEY("id" AUTOINCREMENT)
);
CREATE INDEX "word_id_idx" ON "word" ("id");
CREATE INDEX "word_surah_id_idx" ON "word" ("surahid");
CREATE INDEX "word_rootletters_id_idx" ON "word" ("rootlettersid"	ASC);
CREATE INDEX "word_ayah_id_idx" ON "word" ("ayahid");
CREATE TABLE "ayah" (
	"id"	INTEGER NOT NULL,
	"surahid"	INTEGER NOT NULL,
	"ayahnumber"	INTEGER NOT NULL,
	"ayahar"	TEXT NOT NULL,
	"translateindo"	TEXT,
	"juzid"	INTEGER,
	PRIMARY KEY("id" AUTOINCREMENT)
);
CREATE INDEX "ayah_id_idx" ON "ayah" ("id");
CREATE INDEX "ayah_surah_id_idx" ON "ayah" ("surahid");
CREATE INDEX "ayah_surah_id_ayah_number_idx" ON "ayah" ("surahid","ayahnumber");