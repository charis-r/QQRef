using System.Text;
using System.Text.RegularExpressions;

namespace QQRef;

/// <summary>Stylesheets for the WebView2 pages (sizes match the Python app).</summary>
static class Css
{
    const int ArPt = 22, ArWordPt = 20, ArInlinePt = 16, LatinPt = 13, WtrPt = 11, SmallPt = 11;

    public const string Base = """
        @font-face { font-family: 'LPMQ'; src: url('lpmq.ttf') format('truetype'); }
        html, body { background:#ffffff; color:#000000; }
        html { overflow-x:hidden; }
        body { font-family: 'Segoe UI', Tahoma, sans-serif; margin: 8px 14px; }
        [data-href] { cursor: pointer; }
        hr { border: none; border-top: 1px solid #ccc; margin: 14px 0; }
        """;

    public static readonly string Verse = $$"""
        .label { font-weight:bold; font-size:{{SmallPt}}pt; margin:10px 0 2px 0; }
        span.label:hover { text-decoration:underline; }
        p.ar { font-family:'LPMQ', 'Traditional Arabic', serif; font-size:{{ArPt}}pt; direction:rtl; text-align:right; margin:4px 0; }
        p.tr { font-size:{{LatinPt}}pt; margin:2px 0 14px 0; }
        .words { direction:rtl; text-align:right; margin:4px 0; }
        .w { display:inline-block; vertical-align:top; text-align:center; padding:3px 7px; }
        .w:hover { background:#e8eef8; }
        .w.mark, .w.mark:hover { background:#ffe08a; }
        .war { font-family:'LPMQ', 'Traditional Arabic', serif; font-size:{{ArWordPt}}pt; white-space:nowrap; display:block; }
        .wtr { font-size:{{WtrPt}}pt; direction:ltr; display:block; max-width:180px; margin:0 auto; }
        .bm { border-bottom:1px solid #ddd; padding:4px 0; cursor:default; }
        .bmh { font-weight:bold; font-size:{{LatinPt}}pt; margin:6px 0 0 0; }
        .acts { font-weight:normal; font-size:{{SmallPt}}pt; margin-left:12px; }
        .acts span { color:#1a5fb4; }
        .acts span:hover { text-decoration:underline; }
        .empty { font-style:italic; color:#555; }
        """;

    public static readonly string Dict = $$"""
        p.txt { font-size:{{LatinPt}}pt; margin:3px 0; line-height:140%; }
        p.fn { font-size:{{SmallPt}}pt; margin:1px 0; }
        .box { border-left:4px solid; padding:6px 10px; margin:6px 0; }
        .box.quran { border-color:#3c8d5a; background:#e3f2e7; }
        .box.hadith { border-color:#c8952e; background:#faefd6; }
        .box.poem { border-color:#8a6cbf; background:#ece5f6; }
        p.boxlabel { font-size:{{SmallPt - 1}}pt; font-weight:bold; margin:0; }
        p.arbox { font-family:'LPMQ', 'Traditional Arabic', serif; font-size:{{ArPt - 2}}pt; direction:rtl; text-align:right; margin:2px 0; }
        .poem p.arbox { text-align:center; }
        p.trbox { font-size:{{LatinPt}}pt; margin:2px 0; }
        p.trpoem { font-size:{{LatinPt}}pt; font-style:italic; text-align:center; margin:2px 0; }
        span.ref { font-size:{{SmallPt}}pt; font-weight:bold; }
        span.arin, span.qin, span.hin { font-family:'LPMQ', 'Traditional Arabic', serif; font-size:{{ArInlinePt}}pt; }
        span.qin { background:#e3f2e7; }
        span.hin { background:#faefd6; }
        p.hw { font-family:'LPMQ', 'Traditional Arabic', serif; font-size:{{ArPt + 4}}pt; direction:rtl; text-align:right; margin:4px 0 0 0; }
        p.idtrans { font-weight:bold; font-size:{{LatinPt + 2}}pt; margin:0 0 6px 0; }
        p.head { font-size:{{LatinPt}}pt; margin:0 0 6px 0; line-height:170%; }
        span.arw { font-family:'LPMQ', 'Traditional Arabic', serif; font-size:24pt; }
        span.arr { font-family:'LPMQ', 'Traditional Arabic', serif; font-size:18pt; }
        """;
}

/// <summary>Dictionary body (KamusAlQuran markup) -> HTML. Port of body_to_html.</summary>
static class DictHtml
{
    static readonly Regex QuranLine = new(@"^\{(.*)\}[\s.,;:]*$");
    static readonly Regex HadithLine = new(@"^\(\((.*)\)\)[\s.,;:]*$");
    static readonly Regex PoemLine = new(@"^<(.*)>[\s.,;:]*$");
    static readonly Regex Footnote = new("^(\\d{1,3})\\s+(?=[A-Za-z‘'“\"(])");
    static readonly Regex QsRef = new(@"(\(QS\.[^)]*\)?)");
    static readonly Regex FnRef = new("(?<=[”\".,;:)a-z])(\\d{1,2})(?=[\\s,.;:]|$)");
    static readonly Regex InlineQ = new(@"\{([^{}]+)\}");
    static readonly Regex InlineH = new(@"\(\(([^()]+)\)\)");
    static readonly Regex PoemOnly = new($"[{Txt.ArChars}\\s*.,]");

    static readonly (string Kind, Regex Pat)[] Kinds = { ("quran", QuranLine), ("hadith", HadithLine), ("poem", PoemLine) };

    static string TextHtml(string line)
    {
        var t = Txt.Esc(line);
        t = InlineQ.Replace(t, m => $"<span class=\"qin\">﴿{m.Groups[1].Value}﴾</span>");
        t = InlineH.Replace(t, m => $"<span class=\"hin\">(({m.Groups[1].Value}))</span>");
        t = Txt.WrapArabic(t);
        t = QsRef.Replace(t, "<span class=\"ref\">$1</span>");
        return FnRef.Replace(t, "<sup>$1</sup>");
    }

    sealed class Box(string kind)
    {
        public readonly string Kind = kind;
        public readonly List<string> Ar = new(), Tr = new();
    }

    static string BoxHtml(Box b)
    {
        var label = b.Kind switch { "quran" => "Al-Qur'an", "hadith" => "Hadits", _ => "Syair" };
        var sb = new StringBuilder($"<div class=\"box {b.Kind}\"><p class=\"boxlabel\">{label}</p>");
        foreach (var a in b.Ar) sb.Append($"<p class=\"arbox\" dir=\"rtl\">{Txt.Esc(a)}</p>");
        foreach (var t in b.Tr) sb.Append($"<p class=\"{(b.Kind == "poem" ? "trpoem" : "trbox")}\">{TextHtml(t)}</p>");
        return sb.Append("</div>").ToString();
    }

    public static string BodyToHtml(string? body)
    {
        var lines = (body ?? "").Split('\n').Select(l => l.Trim()).ToList();
        var output = new List<string>();
        Box? box = null;
        void Flush()
        {
            if (box != null) { output.Add(BoxHtml(box)); box = null; }
        }

        int i = 0;
        while (i < lines.Count)
        {
            var s = lines[i++];
            if (s.Length == 0) continue;
            if (s == "{")                                  // verse split over several lines
            {
                var buf = new List<string>();
                while (i < lines.Count && !lines[i].EndsWith('}')) buf.Add(lines[i++]);
                if (i < lines.Count) buf.Add(lines[i++].TrimEnd('}'));
                s = "{" + string.Join(" ", buf) + "}";
            }

            bool matched = false;
            foreach (var (kind, pat) in Kinds)
            {
                var m = pat.Match(s);
                if (!m.Success) continue;
                if (box != null && box.Kind == kind && box.Tr.Count == 0)
                    box.Ar.Add(m.Groups[1].Value);           // consecutive Arabic lines of the same quote
                else
                {
                    Flush();
                    box = new Box(kind);
                    box.Ar.Add(m.Groups[1].Value);
                }
                matched = true;
                break;
            }
            if (matched) continue;

            if (box != null && box.Kind is "quran" or "hadith" && (s[0] == '“' || s[0] == '"'))
            {
                box.Tr.Add(s);                              // translation of the verse / hadith
                continue;
            }
            if (box != null && box.Kind == "poem")
            {
                if (box.Tr.Count == 0 && (s == "*" || PoemOnly.Replace(s, "").Length == 0))
                {
                    if (s != "*") box.Ar.Add(s);            // poem continues without <> markers
                    continue;
                }
                if (box.Tr.Count == 0 && !Txt.HasAr.IsMatch(s) && s.Length < 400)
                {
                    box.Tr.Add(s);                          // poem translation
                    continue;
                }
            }
            Flush();
            var fm = Footnote.Match(s);
            output.Add(fm.Success
                ? $"<p class=\"fn\"><sup>{fm.Groups[1].Value}</sup> {TextHtml(s[(fm.Index + fm.Length)..])}</p>"
                : $"<p class=\"txt\">{TextHtml(s)}</p>");
        }
        Flush();
        return string.Join("\n", output);
    }

    public static string Entries(List<DictEntry> entries, string? root = null)
    {
        if (entries.Count == 0)
        {
            var msg = root != null ? $"Belum ada entri kamus untuk akar <b>{Txt.Esc(root)}</b>." : "Belum ada entri kamus.";
            return $"<p class=\"txt\"><i>{msg}</i></p>";
        }
        var parts = new List<string>();
        for (int n = 0; n < entries.Count; n++)
        {
            var e = entries[n];
            if (n > 0) parts.Add("<hr/>");
            parts.Add($"<p class=\"hw\" dir=\"rtl\">{Txt.Esc(e.Headword)}</p><p class=\"idtrans\">{Txt.Esc(e.Trans)}</p>");
            parts.Add(BodyToHtml(e.Body));
        }
        return string.Join("\n", parts);
    }
}
