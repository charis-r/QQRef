using System.Text;

namespace QQRef;

/// <summary>Shows a list of ayahs (whole or word-by-word). Links: ayah:s:a, w:&lt;wordid&gt;.</summary>
sealed class VerseView : HtmlView
{
    readonly MainForm main;
    readonly bool showLabels;
    public List<Ayah> AyahList { get; private set; } = new();
    public bool ByWord { get; private set; }
    public long? Highlight { get; private set; }

    public VerseView(MainForm main, bool showLabels)
    {
        this.main = main;
        this.showLabels = showLabels;
        Message += OnLink;
        ContextItems = main.AyahMenu;
    }

    /// <summary>Render ayahs; scroll to <paramref name="scrollTo"/>, or centre the highlighted word if <paramref name="focusWord"/>.</summary>
    public void ShowAyahs(List<Ayah> ayahs, bool byWord, long? highlight = null, (int S, int A)? scrollTo = null,
                          bool focusWord = false)
    {
        AyahList = ayahs;
        ByWord = byWord;
        Highlight = highlight;
        Action? after = null;
        if (focusWord && byWord && highlight != null) after = () => GoTo($"w{highlight}", center: true);
        else if (scrollTo is var (s, a)) after = () => GoTo($"a{s}_{a}");
        SetPage(Css.Verse, Render(), after);
    }

    public void ScrollTo(int s, int a) => GoTo($"a{s}_{a}");

    string Render()
    {
        var sb = new StringBuilder();
        foreach (var a in AyahList)
        {
            var num = a.No > 0 ? $"({Txt.ArNum(a.No)})" : "";
            if (a.Surah == 0)
                sb.Append("<div class=\"ayah\" id=\"a0_0\">");
            else
            {
                sb.Append($"<div class=\"ayah\" id=\"a{a.Surah}_{a.No}\" data-ctx=\"{a.Surah}:{a.No}\">");
                var label = $"{Txt.Esc(main.Db.Surah(a.Surah).Name)}({a.Surah}):{a.No}";
                sb.Append(showLabels
                    ? $"<p class=\"label\"><span class=\"label\" data-href=\"ayah:{a.Surah}:{a.No}\">{label}</span></p>"
                    : $"<p class=\"label\">{label}</p>");
            }
            if (ByWord && a.Words.Count > 0)
            {
                sb.Append("<div class=\"words\" dir=\"rtl\">");
                for (int n = 0; n < a.Words.Count; n++)
                {
                    var w = a.Words[n];
                    var ar = w.Ar + (n == a.Words.Count - 1 ? num : "");
                    var mark = w.Id != 0 && w.Id == Highlight ? " mark" : "";
                    var href = w.Id != 0 ? $" id=\"w{w.Id}\" data-href=\"w:{w.Id}\"" : "";
                    sb.Append($"<span class=\"w{mark}\"{href}><span class=\"war\">{Txt.Esc(ar)}</span>" +
                              $"<span class=\"wtr\">{Txt.Esc(w.Tr)}</span></span>");
                }
                sb.Append("</div>");
            }
            else
                sb.Append($"<p class=\"ar\" dir=\"rtl\">{Txt.Esc(a.Ar)}{num}</p>");
            sb.Append($"<p class=\"tr\">{Txt.Esc(a.Tr)}</p></div>");
        }
        return sb.ToString();
    }

    void OnLink(string link)
    {
        if (link.StartsWith("w:") && long.TryParse(link[2..], out var id))
            main.ShowRootDialog(id);
        else if (link.StartsWith("ayah:") && showLabels && ParseKey(link[5..]) is var (s, a))
            main.OpenSurah(s, a);
    }
}

/// <summary>Small UI helpers.</summary>
static class Ui
{
    public static Label Lbl(string text) => new() { Text = text, AutoSize = true, Margin = new Padding(3, 8, 3, 0) };

    public static FlowLayoutPanel Row(params Control[] controls)
    {
        var p = new FlowLayoutPanel { AutoSize = true, Dock = DockStyle.Fill, WrapContents = true, Margin = new Padding(0) };
        p.Controls.AddRange(controls);
        return p;
    }

    /// <summary>Vertical stack: auto-sized rows except the one at <paramref name="fillIndex"/>, which takes the rest.</summary>
    public static TableLayoutPanel Stack(int fillIndex, params Control[] controls)
    {
        var t = new TableLayoutPanel { Dock = DockStyle.Fill, ColumnCount = 1, RowCount = controls.Length, Padding = new Padding(4) };
        t.ColumnStyles.Add(new ColumnStyle(SizeType.Percent, 100));
        for (int i = 0; i < controls.Length; i++)
        {
            t.RowStyles.Add(i == fillIndex ? new RowStyle(SizeType.Percent, 100) : new RowStyle(SizeType.AutoSize));
            controls[i].Dock = DockStyle.Fill;
            t.Controls.Add(controls[i], 0, i);
        }
        return t;
    }

    public static DataGridView Grid()
    {
        var g = new DataGridView
        {
            ReadOnly = true,
            AllowUserToAddRows = false,
            AllowUserToDeleteRows = false,
            AllowUserToResizeRows = false,
            RowHeadersVisible = false,
            SelectionMode = DataGridViewSelectionMode.FullRowSelect,
            MultiSelect = false,
            AutoGenerateColumns = false,
            BackgroundColor = SystemColors.Window,
            BorderStyle = BorderStyle.FixedSingle,
            ColumnHeadersHeightSizeMode = DataGridViewColumnHeadersHeightSizeMode.AutoSize,
        };
        g.DefaultCellStyle.WrapMode = DataGridViewTriState.False;
        return g;
    }

    public static DataGridViewTextBoxColumn Col(string header, int width = 0, Font? font = null, bool fill = false,
                                                bool right = false)
    {
        var c = new DataGridViewTextBoxColumn { HeaderText = header, SortMode = DataGridViewColumnSortMode.NotSortable };
        if (fill) c.AutoSizeMode = DataGridViewAutoSizeColumnMode.Fill;
        else if (width > 0) c.Width = width;
        if (font != null) c.DefaultCellStyle.Font = font;
        if (right) c.DefaultCellStyle.Alignment = DataGridViewContentAlignment.MiddleRight;
        return c;
    }

    /// <summary>Row height that fits the (tall) Arabic font.</summary>
    public static int RowHeight(Font f) => TextRenderer.MeasureText("بِسْمِ اللّٰهِ", f).Height + 8;

    public static void OnEnter(Control c, Action act) => c.KeyDown += (_, e) =>
    {
        if (e.KeyCode == Keys.Enter) { e.SuppressKeyPress = true; act(); }
    };
}
