using System.Globalization;
using System.Text.RegularExpressions;
using Microsoft.Data.Sqlite;

namespace QQRef;

record Surah(int Id, string Name, string Ar, string Arti, int Count, string Juz);
record Word(long Id, string Ar, string Tr, string Root);
record WordInfo(long Id, int Surah, int Ayah, int Pos, string Ar, string Tr, string Root);
record DictEntry(string Headword, string Trans, string Body);
record Occurrence(long Id, int Surah, int Ayah, int Pos, string Ar, string Tr);
record Bookmark(int Surah, int Ayah, string Desc);

sealed class Ayah
{
    public long Id;
    public int Surah, No;
    public string Ar = "", Tr = "";
    public List<Word> Words = new();
}

sealed class QueryException(string msg) : Exception(msg);

/// <summary>All data comes from quran.db (suratinfo, ayah, word, dict, bookmark).</summary>
sealed class QuranDb : IDisposable
{
    readonly SqliteConnection con;
    readonly string war;
    readonly Dictionary<string, string> rootByKey = new();
    readonly Dictionary<string, string> rootByHeadword = new();
    public readonly List<Surah> Surahs;

    static readonly Regex HeadwordSplit = new(@"\s+(?:dan|atau)\s+|\s*/\s*");
    static readonly Regex Bare = new("^a[a-z]-|[^a-z]");

    public QuranDb(string path)
    {
        con = new SqliteConnection($"Data Source={path}");
        con.Open();
        Exec(@"CREATE TABLE IF NOT EXISTS bookmark (
            surahid INTEGER NOT NULL, ayahnumber INTEGER NOT NULL, description TEXT,
            PRIMARY KEY (surahid, ayahnumber))");

        // Word text: Kemenag spelling (same as ayah.ayahar) when available, Madinah (wordar) otherwise
        var cols = Rows("PRAGMA table_info(word)").Select(r => S(r[1])).ToList();
        war = cols.Contains("wordar_kemenag") ? "COALESCE(wordar_kemenag, wordar)" : "wordar";

        Surahs = Rows("SELECT id, suratname, surattext, suratterjemahan, countayat, juz FROM suratinfo ORDER BY id")
            .Select(r => new Surah(I(r[0]), S(r[1]), S(r[2]).Trim(), S(r[3]), I(r[4]), S(r[5]))).ToList();

        var roots = Rows("SELECT DISTINCT rootletters FROM word WHERE rootletters <> ''").Select(r => S(r[0]))
            .Concat(Rows("SELECT DISTINCT root FROM dict WHERE root IS NOT NULL").Select(r => S(r[0])));
        foreach (var r in roots) rootByKey[Txt.ArabicKey(r)] = r;

        foreach (var row in Rows("SELECT headword, root FROM dict WHERE root IS NOT NULL"))
        {
            string hw = S(row[0]), root = S(row[1]);
            foreach (var part in HeadwordSplit.Split(hw))
            {
                var k = Txt.ArabicKey(part);
                rootByHeadword.TryAdd(k, root);
                if (k.StartsWith("ال") && k.Length > 3) rootByHeadword.TryAdd(k[2..], root);
            }
        }
    }

    public void Dispose() => con.Dispose();

    // ------------------------------------------------------------ sql helpers
    static string S(object? o) => o is null or DBNull ? "" : Convert.ToString(o, CultureInfo.InvariantCulture) ?? "";
    static int I(object? o) => o is null or DBNull ? 0 : Convert.ToInt32(o, CultureInfo.InvariantCulture);
    static long L(object? o) => o is null or DBNull ? 0 : Convert.ToInt64(o, CultureInfo.InvariantCulture);

    SqliteCommand Cmd(string sql, object[] args)
    {
        var cmd = con.CreateCommand();
        cmd.CommandText = sql;
        for (int i = 0; i < args.Length; i++) cmd.Parameters.AddWithValue("$p" + i, args[i]);
        return cmd;
    }

    int Exec(string sql, params object[] args)
    {
        using var cmd = Cmd(sql, args);
        return cmd.ExecuteNonQuery();
    }

    List<object?[]> Rows(string sql, params object[] args)
    {
        using var cmd = Cmd(sql, args);
        using var r = cmd.ExecuteReader();
        var list = new List<object?[]>();
        while (r.Read())
        {
            var row = new object[r.FieldCount];
            r.GetValues(row);
            list.Add(row);
        }
        return list;
    }

    static string Placeholders(int count, int start) =>
        string.Join(",", Enumerable.Range(start, count).Select(i => "$p" + i));

    // ------------------------------------------------------------ surah / ayah
    public Surah Surah(int no) => Surahs[no - 1];

    public Surah? MostSimilarSurah(string name)
    {
        name = name.ToLowerInvariant();
        var bare = Bare.Replace(name, "");
        Surah? best = null;
        double score = 0;
        foreach (var s in Surahs)
        {
            var full = s.Name.ToLowerInvariant();
            // same comparison as the Android app, plus one without the "Al-"/"An-" prefix and punctuation
            var sim = Math.Max(Txt.Similarity(name, full), Txt.Similarity(bare, Bare.Replace(full, "")));
            if (sim > score) { best = s; score = sim; }
        }
        return score >= 0.6 ? best : null;
    }

    public List<Ayah> Ayahs(int surahNo, IList<int>? numbers = null, bool withWords = false)
    {
        const string sel = "SELECT id, surahid, ayahnumber, ayahar, translateindo FROM ayah ";
        List<object?[]> rows;
        if (numbers == null)
            rows = Rows(sel + "WHERE surahid=$p0 ORDER BY ayahnumber", surahNo);
        else
        {
            var distinct = numbers.Distinct().ToList();
            if (distinct.Count == 0) return new();
            var args = new List<object> { surahNo };
            args.AddRange(distinct.Cast<object>());
            var found = Rows(sel + $"WHERE surahid=$p0 AND ayahnumber IN ({Placeholders(distinct.Count, 1)})", args.ToArray())
                .ToDictionary(r => I(r[2]));
            rows = numbers.Select(n => found[n]).ToList();
        }
        var ayahs = rows.Select(r => new Ayah { Id = L(r[0]), Surah = I(r[1]), No = I(r[2]), Ar = S(r[3]), Tr = S(r[4]) }).ToList();

        if (withWords && ayahs.Count > 0)
        {
            var byId = ayahs.ToLookup(a => a.Id);
            var ids = byId.Select(g => (object)g.Key).ToArray();
            foreach (var r in Rows($"SELECT id, ayahid, position, {war}, translateindo, rootletters FROM word " +
                                   $"WHERE ayahid IN ({Placeholders(ids.Length, 0)}) ORDER BY ayahid, position", ids))
            {
                var w = new Word(L(r[0]), S(r[3]), S(r[4]), S(r[5]));
                foreach (var a in byId[L(r[1])]) a.Words.Add(w);
            }
        }
        return ayahs;
    }

    /// <summary>Port of Quran.loadAyahsList / processSurat:  'surat:ayat[,ayat|a-b]...;...'</summary>
    public List<Ayah> RunQuery(string query, bool withWords)
    {
        var result = new List<Ayah>();
        foreach (var part in query.Replace(" ", "").ToLowerInvariant().Split(';'))
        {
            if (part.Length == 0) continue;
            if (!part.Contains(':'))
                throw new QueryException($"Format salah '{part}'. Gunakan surat:ayat, contoh 2:255 atau baqarah:1-5");
            var bits = part.Split(':', 2);
            string sStr = bits[0], aStr = bits[1];
            Surah s;
            if (sStr.Length > 0 && char.IsLetter(sStr[0]))
                s = MostSimilarSurah(sStr) ?? throw new QueryException($"Nama surat {sStr} tidak ditemukan");
            else
            {
                if (!int.TryParse(sStr, NumberStyles.None, CultureInfo.InvariantCulture, out var no) || no < 1 || no > 114)
                    throw new QueryException($"Nomor surat {sStr}. Nomor surat harus antara 1-114");
                s = Surah(no);
            }
            var numbers = new List<int>();
            foreach (var a in aStr.Split(','))
            {
                var rng = a.Split('-');
                if (rng.Length > 1)
                {
                    if (!TryInt(rng[0], out var from) || !TryInt(rng[1], out var to))
                        throw new QueryException($"Nomor ayat '{a}' tidak valid");
                    for (int n = from; n <= to; n++) numbers.Add(n);
                }
                else
                {
                    if (!TryInt(a, out var n)) throw new QueryException($"Nomor ayat '{a}' tidak valid");
                    numbers.Add(n);
                }
            }
            var bad = numbers.Where(n => n < 1 || n > s.Count).ToList();
            if (bad.Count > 0)
                throw new QueryException($"Surat {s.Name} hanya {s.Count} ayat (ayat {bad[0]} tidak ada)");
            result.AddRange(Ayahs(s.Id, numbers, withWords));
        }
        return result;
    }

    static bool TryInt(string s, out int n) =>
        int.TryParse(s, NumberStyles.AllowLeadingSign, CultureInfo.InvariantCulture, out n);

    // ------------------------------------------------------------ words / roots
    public WordInfo? Word(long id)
    {
        var r = Rows($"SELECT id, surahid, ayahnumber, position, {war}, translateindo, rootletters FROM word WHERE id=$p0", id)
            .FirstOrDefault();
        return r == null ? null : new WordInfo(L(r[0]), I(r[1]), I(r[2]), I(r[3]), S(r[4]), S(r[5]), S(r[6]));
    }

    public string? ResolveRoot(string text)
    {
        var k = Txt.ArabicKey(text);
        return rootByKey.TryGetValue(k, out var r) ? r : rootByHeadword.TryGetValue(k, out r) ? r : null;
    }

    public List<DictEntry> DictEntries(string root) =>
        Rows("SELECT headword, id_trans, body FROM dict WHERE root=$p0 ORDER BY rowid", root)
            .Select(r => new DictEntry(S(r[0]), S(r[1]), S(r[2]))).ToList();

    public List<Occurrence> Occurrences(string root) =>
        Rows($"SELECT id, surahid, ayahnumber, position, {war}, translateindo FROM word WHERE rootletters=$p0 ORDER BY id", root)
            .Select(r => new Occurrence(L(r[0]), I(r[1]), I(r[2]), I(r[3]), S(r[4]), S(r[5]))).ToList();

    // ------------------------------------------------------------ bookmarks
    public List<Bookmark> Bookmarks() =>
        Rows("SELECT surahid, ayahnumber, description FROM bookmark ORDER BY rowid")
            .Select(r => new Bookmark(I(r[0]), I(r[1]), S(r[2]))).ToList();

    public bool AddBookmark(int s, int a, string desc)
    {
        try
        {
            Exec("INSERT INTO bookmark VALUES ($p0,$p1,$p2)", s, a, desc);
            return true;
        }
        catch (SqliteException ex) when (ex.SqliteErrorCode == 19) // SQLITE_CONSTRAINT
        {
            return false;
        }
    }

    public void EditBookmark(int s, int a, string desc) =>
        Exec("UPDATE bookmark SET description=$p0 WHERE surahid=$p1 AND ayahnumber=$p2", desc, s, a);

    public void DeleteBookmark(int s, int a) => Exec("DELETE FROM bookmark WHERE surahid=$p0 AND ayahnumber=$p1", s, a);

    public void ClearBookmarks() => Exec("DELETE FROM bookmark");
}
