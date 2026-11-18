using System.Text;

namespace QQRef;

// ------------------------------------------------------------------ Daftar Surat
sealed class SurahListTab : UserControl
{
    readonly MainForm main;
    readonly TextBox edNo = new() { PlaceholderText = "No. surat", Width = 90 };
    readonly TextBox edName = new() { PlaceholderText = "Nama surat (boleh tidak persis)", Width = 280 };
    readonly DataGridView table = Ui.Grid();

    public SurahListTab(MainForm main)
    {
        this.main = main;
        var btn = new Button { Text = "Buka", AutoSize = true };
        var arFont = Fonts.Ar(13);
        table.Columns.AddRange(
            Ui.Col("No", 50), Ui.Col("Nama", font: arFont, fill: true), Ui.Col("Arti", fill: true),
            Ui.Col("Ayat", 60), Ui.Col("Juz", 70));
        table.RowTemplate.Height = Ui.RowHeight(arFont);
        foreach (var s in main.Db.Surahs)
            table.Rows.Add(s.Id, $"{s.Name}   {s.Ar}", s.Arti, s.Count, s.Juz);

        Controls.Add(Ui.Stack(1, Ui.Row(Ui.Lbl("Nomor:"), edNo, Ui.Lbl("Nama:"), edName, btn), table));

        table.CellDoubleClick += (_, e) => { if (e.RowIndex >= 0) main.OpenSurah(e.RowIndex + 1, 1); };
        table.CellClick += (_, e) => { if (e.RowIndex >= 0) Sync(e.RowIndex + 1); };
        Ui.OnEnter(edNo, ByNumber);
        Ui.OnEnter(edName, ByName);
        btn.Click += (_, _) =>
        {
            if (edName.Text.Length > 0 && edNo.Text.Length == 0) ByName(); else ByNumber();
        };
    }

    void Sync(int no)
    {
        edNo.Text = no.ToString();
        edName.Text = main.Db.Surah(no).Name;
        table.ClearSelection();
        table.Rows[no - 1].Selected = true;
        table.CurrentCell = table.Rows[no - 1].Cells[0];
    }

    void ByNumber()
    {
        var t = edNo.Text.Trim();
        if (!int.TryParse(t, out var no) || no < 1 || no > 114)
        {
            main.Error($"Nomor surat {t}. Nomor surat harus antara 1-114");
            return;
        }
        Sync(no);
        main.OpenSurah(no, 1);
    }

    void ByName()
    {
        var s = main.Db.MostSimilarSurah(edName.Text.Trim());
        if (s == null)
        {
            main.Error($"Nama surat {edName.Text} tidak ditemukan");
            return;
        }
        Sync(s.Id);
        main.OpenSurah(s.Id, 1);
    }
}

// ------------------------------------------------------------------ Surat
sealed class SurahTab : UserControl
{
    readonly MainForm main;
    readonly ComboBox cb = new() { DropDownStyle = ComboBoxStyle.DropDownList, Width = 320, MaxDropDownItems = 25 };
    readonly NumericUpDown spin = new() { Minimum = 1, Maximum = 7, Width = 70 };
    public readonly CheckBox Chk = new() { Text = "Per kata", AutoSize = true, Margin = new Padding(12, 6, 3, 0) };
    public readonly VerseView View;
    public int SurahNo { get; private set; } = 1;
    bool suppress;

    public SurahTab(MainForm main)
    {
        this.main = main;
        View = new VerseView(main, showLabels: false);
        foreach (var s in main.Db.Surahs) cb.Items.Add($"{s.Id}. {s.Name} ({s.Arti})");
        var btn = new Button { Text = "Ke ayat", AutoSize = true };
        Controls.Add(Ui.Stack(1, Ui.Row(Ui.Lbl("Surat:"), cb, Ui.Lbl("Ayat:"), spin, btn, Chk), View));

        cb.SelectionChangeCommitted += (_, _) => ShowSurah(cb.SelectedIndex + 1, 1);
        btn.Click += (_, _) => View.ScrollTo(SurahNo, (int)spin.Value);
        Ui.OnEnter(spin, () => View.ScrollTo(SurahNo, (int)spin.Value));
        Chk.CheckedChanged += (_, _) =>
        {
            if (suppress) return;
            var top = View.TopKey();
            var ayah = top is var (s, a) && s == SurahNo ? a : 1;
            ShowSurah(SurahNo, ayah, View.Highlight);
        };
    }

    public void SetByWord(bool on)
    {
        suppress = true;
        Chk.Checked = on;
        suppress = false;
    }

    public void ShowSurah(int no, int ayah = 1, long? highlight = null, bool focusWord = false)
    {
        SurahNo = no;
        var s = main.Db.Surah(no);
        cb.SelectedIndex = no - 1;
        spin.Maximum = s.Count;
        spin.Value = Math.Clamp(ayah, 1, s.Count);
        var ayahs = main.Db.Ayahs(no, withWords: Chk.Checked);
        if (no != 1 && no != 9)
            ayahs.Insert(0, new Ayah
            {
                Surah = 0, No = 0, Ar = Txt.Basmalah, Tr = Txt.BasmalahTr,
                Words = { new Word(0, Txt.Basmalah, "", "") },
            });
        View.ShowAyahs(ayahs, Chk.Checked, highlight, ayah > 1 ? (no, ayah) : null, focusWord);
    }
}

// ------------------------------------------------------------------ Pilih Ayat
sealed class QueryTab : UserControl
{
    readonly MainForm main;
    readonly TextBox ed = new() { PlaceholderText = "contoh: 2:255;3:1-5,7;yasin:1-12", Width = 420 };
    readonly CheckBox chk = new() { Text = "Per kata", AutoSize = true, Margin = new Padding(12, 6, 3, 0) };
    readonly VerseView view;

    public QueryTab(MainForm main)
    {
        this.main = main;
        view = new VerseView(main, showLabels: true);
        var btn = new Button { Text = "Tampilkan", AutoSize = true };
        Controls.Add(Ui.Stack(1, Ui.Row(Ui.Lbl("Ayat:"), ed, btn, chk), view,
            new Label { Text = "Klik label ayat untuk membuka suratnya. Klik kanan untuk salin/bookmark.", AutoSize = true }));
        Ui.OnEnter(ed, () => Run());
        btn.Click += (_, _) => Run();
        chk.CheckedChanged += (_, _) =>
        {
            if (ed.Text.Trim().Length > 0) Run(view.TopKey());
        };
    }

    void Run((int S, int A)? keep = null)
    {
        List<Ayah> ayahs;
        try
        {
            ayahs = main.Db.RunQuery(ed.Text, chk.Checked);
        }
        catch (QueryException ex)
        {
            main.Error($"Query Error. {ex.Message}");
            return;
        }
        view.ShowAyahs(ayahs, chk.Checked, scrollTo: keep);
    }
}

// ------------------------------------------------------------------ Bookmarks
sealed class BookmarkTab : UserControl
{
    readonly MainForm main;
    readonly HtmlView view = new();

    public BookmarkTab(MainForm main)
    {
        this.main = main;
        var btnClear = new Button { Text = "Hapus semua", AutoSize = true, Anchor = AnchorStyles.Right };
        var bottom = new TableLayoutPanel { AutoSize = true, ColumnCount = 2 };
        bottom.ColumnStyles.Add(new ColumnStyle(SizeType.Percent, 100));
        bottom.ColumnStyles.Add(new ColumnStyle(SizeType.AutoSize));
        bottom.Controls.Add(Ui.Lbl("Klik dua kali untuk membuka. Klik kanan untuk ubah/hapus."), 0, 0);
        bottom.Controls.Add(btnClear, 1, 0);
        Controls.Add(Ui.Stack(0, view, bottom));

        btnClear.Click += (_, _) => ClearAll();
        view.Message += OnAction;
        view.ContextItems = key => HtmlView.ParseKey(key) is var (s, a)
            ? new()
            {
                ("Buka", () => main.OpenSurah(s, a)),
                ("Ubah keterangan", () => Edit(s, a)),
                ("Hapus bookmark", () => Delete(s, a)),
                ($"Salin ayat {s}:{a}", () => main.CopyAyah(s, a)),
            }
            : new();
        Reload();
    }

    public void Reload()
    {
        var db = main.Db;
        var sb = new StringBuilder();
        var list = db.Bookmarks();
        if (list.Count == 0) sb.Append("<p class=\"empty\">Belum ada bookmark. Klik kanan pada ayat untuk menambahkan.</p>");
        foreach (var b in list)
        {
            var ayah = db.Ayahs(b.Surah, new[] { b.Ayah }).FirstOrDefault();
            if (ayah == null) continue;
            var key = $"{b.Surah}:{b.Ayah}";
            sb.Append($"<div class=\"bm\" data-ctx=\"{key}\" data-dbl=\"bm-open:{key}\">")
              .Append($"<p class=\"bmh\">{Txt.Esc(b.Desc)} → {Txt.Esc(db.Surah(b.Surah).Name)}({b.Surah}):{b.Ayah}")
              .Append($"<span class=\"acts\"><span data-href=\"bm-open:{key}\">Buka</span> · <span data-href=\"bm-edit:{key}\">Ubah</span> · " +
                      $"<span data-href=\"bm-del:{key}\">Hapus</span></span></p>")
              .Append($"<p class=\"ar\" dir=\"rtl\">{Txt.Esc(ayah.Ar)}({Txt.ArNum(b.Ayah)})</p>")
              .Append($"<p class=\"tr\">{Txt.Esc(ayah.Tr)}</p></div>");
        }
        view.SetPage(Css.Verse, sb.ToString());
    }

    void OnAction(string msg)
    {
        var i = msg.IndexOf(':');
        if (i < 0 || HtmlView.ParseKey(msg[(i + 1)..]) is not var (s, a)) return;
        switch (msg[..i])
        {
            case "bm-open": main.OpenSurah(s, a); break;
            case "bm-edit": Edit(s, a); break;
            case "bm-del": Delete(s, a); break;
        }
    }

    void Edit(int s, int a)
    {
        var old = main.Db.Bookmarks().FirstOrDefault(b => b.Surah == s && b.Ayah == a)?.Desc ?? "";
        var desc = InputBox.Show(main, "Ubah bookmark", $"Keterangan untuk {s}:{a}", old);
        if (desc == null) return;
        main.Db.EditBookmark(s, a, desc);
        Reload();
        main.Status("Bookmark diubah");
    }

    void Delete(int s, int a)
    {
        main.Db.DeleteBookmark(s, a);
        Reload();
        main.Status($"Bookmark {s}:{a} dihapus");
    }

    void ClearAll()
    {
        if (MessageBox.Show(main, "Anda yakin hapus semua bookmarks?", "Hapus bookmark",
                MessageBoxButtons.YesNo, MessageBoxIcon.Question) != DialogResult.Yes) return;
        main.Db.ClearBookmarks();
        Reload();
        main.Status("Bookmarks dihapus");
    }
}

// ------------------------------------------------------------------ Kata Dasar
sealed class RootTab : UserControl
{
    readonly MainForm main;
    readonly TextBox ed = new()
    {
        Text = "ا د م", Width = 320, RightToLeft = RightToLeft.Yes,
        PlaceholderText = "akar kata (mis. ر ح م) atau kata kamus (mis. أَبَى)",
    };
    readonly Label header = new() { AutoSize = true };
    readonly HtmlView browser = new();
    readonly Label count = new() { AutoSize = true };
    readonly DataGridView table = Ui.Grid();
    List<Occurrence> rows = new();

    public RootTab(MainForm main)
    {
        this.main = main;
        ed.Font = Fonts.Ar(16);
        header.Font = Fonts.Ar(20);
        var btn = new Button { Text = "Cari", AutoSize = true, Margin = new Padding(3, 8, 3, 3) };
        var arFont = Fonts.Ar(16);
        table.Columns.AddRange(Ui.Col("Lokasi", 90), Ui.Col("Kata", 200, arFont, right: true),
            Ui.Col("Arti", fill: true, font: new Font(Font.FontFamily, 11f)));
        table.RowTemplate.Height = Ui.RowHeight(arFont);

        var split = new SplitContainer { Orientation = Orientation.Horizontal, Dock = DockStyle.Fill };
        split.Panel1.Controls.Add(browser);
        browser.Dock = DockStyle.Fill;
        split.Panel2.Controls.Add(Ui.Stack(1, count, table,
            new Label { Text = "Klik dua kali untuk membuka ayat (kata yang dicari disorot).", AutoSize = true }));
        Controls.Add(Ui.Stack(2, Ui.Row(Ui.Lbl("Kata dasar:"), ed, btn), header, split));
        Load += (_, _) => split.SplitterDistance = Math.Max(100, split.Height * 5 / 8);

        Ui.OnEnter(ed, () => Search());
        btn.Click += (_, _) => Search();
        table.CellDoubleClick += (_, e) =>
        {
            if (e.RowIndex < 0) return;
            var o = rows[e.RowIndex];
            main.OpenSurah(o.Surah, o.Ayah, byWord: true, highlight: o.Id);
        };
    }

    public void Search(string? text = null)
    {
        text ??= ed.Text;
        ed.Text = text;
        var root = main.Db.ResolveRoot(text);
        table.Rows.Clear();
        if (root == null)
        {
            header.Text = text;
            browser.SetPage(Css.Dict, $"<p class=\"txt\"><i>Akar kata \"{Txt.Esc(text)}\" tidak ditemukan.</i></p>");
            rows = new();
            count.Text = "Ditemukan: 0";
            return;
        }
        header.Text = root;
        browser.SetPage(Css.Dict, DictHtml.Entries(main.Db.DictEntries(root), root));
        rows = main.Db.Occurrences(root);
        count.Text = $"Ditemukan: {rows.Count}";
        table.SuspendLayout();
        var dgvRows = rows.Select(o =>
        {
            var r = new DataGridViewRow();
            r.CreateCells(table, $"{o.Surah}:{o.Ayah}:{o.Pos}", o.Ar, o.Tr);
            return r;
        }).ToArray();
        table.Rows.AddRange(dgvRows);
        table.ResumeLayout();
    }
}
