using System.Text;
using System.Text.RegularExpressions;

namespace QQRef;

/// <summary>Text helpers shared by the data layer and the HTML builders.</summary>
static class Txt
{
    public const string Basmalah = "بِسْمِ اللّٰهِ الرَّحْمٰنِ الرَّحِيْمِ";
    public const string BasmalahTr = "Dengan nama Allah Yang Maha Pengasih lagi Maha Penyayang.";

    public const string ArChars = "؀-ۿݐ-ݿࢠ-ࣿﭐ-﷿ﹰ-﻿";
    public static readonly Regex ArRun = new($"[{ArChars}]+(?:[\\s‌‍،؛\\-–]+[{ArChars}]+)*");
    public static readonly Regex HasAr = new($"[{ArChars}]");

    static readonly Regex Marks = new("[ً-ِْ-ٰٟۖ-ۭـ]");
    static readonly Dictionary<char, char> Hamza = new()
    {
        ['أ'] = 'ا', ['إ'] = 'ا', ['آ'] = 'ا', ['ٱ'] = 'ا',
        ['ء'] = 'ا', ['ؤ'] = 'ا', ['ئ'] = 'ا',
        ['ى'] = 'ي', ['ی'] = 'ي', ['ک'] = 'ك',
    };

    /// <summary>HTML-escape &amp; &lt; &gt; only (like Python html.escape(quote=False)).</summary>
    public static string Esc(string? s) =>
        (s ?? "").Replace("&", "&amp;").Replace("<", "&lt;").Replace(">", "&gt;");

    public static string EscAttr(string? s) => Esc(s).Replace("\"", "&quot;");

    public static string ArNum(int n)
    {
        var sb = new StringBuilder();
        foreach (var c in n.ToString()) sb.Append((char)('٠' + (c - '0')));
        return sb.ToString();
    }

    public static int Levenshtein(string x, string y)
    {
        var prev = new int[y.Length + 1];
        for (int j = 0; j <= y.Length; j++) prev[j] = j;
        for (int i = 1; i <= x.Length; i++)
        {
            var cur = new int[y.Length + 1];
            cur[0] = i;
            for (int j = 1; j <= y.Length; j++)
                cur[j] = Math.Min(Math.Min(prev[j] + 1, cur[j - 1] + 1), prev[j - 1] + (x[i - 1] != y[j - 1] ? 1 : 0));
            prev = cur;
        }
        return prev[y.Length];
    }

    public static double Similarity(string x, string y)
    {
        int m = Math.Max(x.Length, y.Length);
        return m == 0 ? 1.0 : (m - Levenshtein(x, y)) / (double)m;
    }

    /// <summary>Letters only: no vowel marks, hamza forms -> ا, shadda -> doubled letter, no spaces.</summary>
    public static string ArabicKey(string? text)
    {
        var sb = new StringBuilder();
        foreach (var c0 in Marks.Replace(text ?? "", ""))
        {
            var c = Hamza.TryGetValue(c0, out var r) ? r : c0;
            if (c == 'ّ')
            {
                if (sb.Length > 0) sb.Append(sb[^1]);
            }
            else if (c >= 'ء' && c <= 'ي')
                sb.Append(c);
        }
        return sb.ToString();
    }

    /// <summary>Wrap Arabic runs inside (already escaped) Latin text with the Arabic font.</summary>
    public static string WrapArabic(string escaped) =>
        ArRun.Replace(escaped, m => $"<span class=\"arin\">{m.Value}</span>");
}
