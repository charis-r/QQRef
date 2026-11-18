namespace QQRef;

sealed class MainForm : Form
{
    public readonly QuranDb Db;
    readonly TabControl tabs = new() { Dock = DockStyle.Fill };
    readonly SurahListTab tList;
    readonly SurahTab tSurah;
    readonly QueryTab tQuery;
    readonly BookmarkTab tBm;
    readonly RootTab tRoot;
    readonly ToolStripStatusLabel statusLabel = new() { Spring = true, TextAlign = ContentAlignment.MiddleLeft };
    readonly System.Windows.Forms.Timer statusTimer = new() { Interval = 4000 };

    public MainForm(QuranDb db)
    {
        Db = db;
        Text = "Quick Qur'an Ref";
        Size = new Size(1000, 760);
        StartPosition = FormStartPosition.CenterScreen;
        Font = new Font("Segoe UI", 10f);

        tList = new SurahListTab(this);
        tSurah = new SurahTab(this);
        tQuery = new QueryTab(this);
        tBm = new BookmarkTab(this);
        tRoot = new RootTab(this);
        foreach (var (ctl, name) in new (Control, string)[]
                 { (tList, "Daftar Surat"), (tSurah, "Surat"), (tQuery, "Pilih Ayat"), (tBm, "Bookmarks"), (tRoot, "Kata Dasar") })
        {
            var page = new TabPage(name);
            ctl.Dock = DockStyle.Fill;
            page.Controls.Add(ctl);
            tabs.TabPages.Add(page);
        }

        var menu = new MenuStrip();
        menu.Items.Add("Tentang", null, (_, _) => About());
        var status = new StatusStrip();
        status.Items.Add(statusLabel);
        statusTimer.Tick += (_, _) => { statusLabel.Text = ""; statusTimer.Stop(); };

        Controls.Add(tabs);
        Controls.Add(menu);
        Controls.Add(status);
        MainMenuStrip = menu;

        HtmlView.TabShortcut += i => BeginInvoke(() => SelectTab(i));
        tSurah.ShowSurah(1);
        tRoot.Search();
    }

    void SelectTab(int i)
    {
        if (i >= 0 && i < tabs.TabCount) tabs.SelectedIndex = i;
    }

    void SelectTab(Control tab) => tabs.SelectedTab = (TabPage)tab.Parent!;

    protected override bool ProcessCmdKey(ref Message msg, Keys keyData)
    {
        if ((keyData & Keys.Modifiers) == Keys.Alt && (keyData & Keys.KeyCode) is >= Keys.D1 and <= Keys.D5)
        {
            SelectTab((int)(keyData & Keys.KeyCode) - (int)Keys.D1);
            return true;
        }
        return base.ProcessCmdKey(ref msg, keyData);
    }

    // ------------------------------------------------------------ navigation
    public void OpenSurah(int s, int a = 1, bool? byWord = null, long? highlight = null)
    {
        if (byWord is bool bw && tSurah.Chk.Checked != bw) tSurah.SetByWord(bw);
        SelectTab(tSurah);
        tSurah.ShowSurah(s, a, highlight, focusWord: highlight != null);
    }

    public void OpenRoot(string root)
    {
        SelectTab(tRoot);
        tRoot.Search(root);
    }

    public void ShowRootDialog(long wordId)
    {
        var w = Db.Word(wordId);
        if (w == null) return;
        using var dlg = new RootDialog(this, w);
        dlg.ShowDialog(this);
    }

    // ------------------------------------------------------------ ayah actions
    /// <summary>Context menu items for an ayah in a verse view ("s:a" key).</summary>
    public List<(string, Action)> AyahMenu(string key)
    {
        if (HtmlView.ParseKey(key) is not var (s, a) || s <= 0) return new();
        return new()
        {
            ($"Salin ayat {s}:{a}", () => CopyAyah(s, a)),
            ($"Tambah bookmark {s}:{a}", () => AddBookmarkDialog(s, a)),
        };
    }

    public void CopyAyah(int s, int a)
    {
        var ayah = Db.Ayahs(s, new[] { a })[0];
        Clipboard.SetText($"{ayah.Ar}({Txt.ArNum(a)})\r\n{ayah.Tr}\r\n({Db.Surah(s).Name} {s}:{a})");
        Status("Teks disalin ke clipboard");
    }

    public void AddBookmarkDialog(int s, int a)
    {
        var desc = InputBox.Show(this, "Tambah bookmark", $"Keterangan untuk {s}:{a}");
        if (desc == null) return;
        Status(Db.AddBookmark(s, a, desc) ? "Bookmark ditambahkan" : "Bookmark sudah ada");
        tBm.Reload();
        SelectTab(tBm);
    }

    // ------------------------------------------------------------ messages
    public void Status(string msg)
    {
        statusLabel.Text = msg;
        statusTimer.Stop();
        statusTimer.Start();
    }

    public void Error(string msg) =>
        MessageBox.Show(this, msg, "Quick Qur'an Ref", MessageBoxButtons.OK, MessageBoxIcon.Warning);

    void About() => MessageBox.Show(this,
        "Quick Qur'an Ref (desktop)\n\n" +
        "Format Pilih Ayat: surat:ayat, dipisah ;\n" +
        "contoh:  2:255    3:1-5,7    yasin:1-12;2:1-5\n" +
        "Nama surat boleh tidak persis (mis. baqoroh).\n\n" +
        "Klik kata (mode per kata) untuk melihat kata dasarnya.\n" +
        "Alt+1…5 untuk berpindah tab.",
        "Tentang", MessageBoxButtons.OK, MessageBoxIcon.Information);
}
