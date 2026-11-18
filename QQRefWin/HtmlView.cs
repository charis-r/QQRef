using System.Text;

namespace QQRef;

/// <summary>
/// Shows locally generated HTML in the built-in WebBrowser control. Pages are written to a
/// per-process temp folder next to a copy of the Arabic font, so @font-face can load it.
/// Clickable elements carry data-href (no real links, so the browser never navigates);
/// clicking one raises <see cref="Message"/>. data-dbl does the same on double-click and
/// data-ctx names the item a right-click refers to.
/// </summary>
class HtmlView : UserControl
{
    public static string PageDir = "";
    public static event Action<int>? TabShortcut;
    static int seq;

    readonly WebBrowser web = new()
    {
        Dock = DockStyle.Fill,
        IsWebBrowserContextMenuEnabled = false,
        AllowWebBrowserDrop = false,
        ScriptErrorsSuppressed = true,
        WebBrowserShortcutsEnabled = true,
    };
    readonly ContextMenuStrip menu = new();
    string? currentFile, pendingFile;
    Action? onLoad;

    /// <summary>data-href of a clicked element, or data-dbl of a double-clicked one.</summary>
    public event Action<string>? Message;

    /// <summary>Extra context menu items for the element under the mouse (its data-ctx value).</summary>
    public Func<string, List<(string Label, Action Run)>>? ContextItems;

    public HtmlView()
    {
        Controls.Add(web);
        web.Navigating += (_, e) =>
        {
            if (!(e.Url != null && e.Url.IsFile && e.Url.LocalPath.StartsWith(PageDir, StringComparison.OrdinalIgnoreCase))) e.Cancel = true;
        };
        web.NewWindow += (_, e) => e.Cancel = true;
        web.DocumentCompleted += OnLoaded;
        web.PreviewKeyDown += (_, e) =>
        {
            if (e.Modifiers == Keys.Alt && e.KeyCode is >= Keys.D1 and <= Keys.D5)
                TabShortcut?.Invoke(e.KeyCode - Keys.D1);
        };
        web.HandleCreated += (_, _) => BeginInvoke(() =>
        {
            if (pendingFile != null) { var f = pendingFile; pendingFile = null; web.Navigate(f); }
        });
    }

    HtmlDocument? Doc => web.Document;

    void OnLoaded(object? sender, WebBrowserDocumentCompletedEventArgs e)
    {
        var doc = Doc;
        if (doc == null) return;
        doc.Click -= OnDocClick;
        doc.Click += OnDocClick;
        doc.ContextMenuShowing -= OnContextMenu;
        doc.ContextMenuShowing += OnContextMenu;
        var root = RootElement;
        if (root != null) root.DoubleClick += OnDocDoubleClick;
        var act = onLoad;
        onLoad = null;
        act?.Invoke();
    }

    HtmlElement? RootElement
    {
        get
        {
            var list = Doc?.GetElementsByTagName("html");
            return list is { Count: > 0 } ? list[0] : null;
        }
    }

    /// <summary>Value of <paramref name="attr"/> on the element or its nearest ancestor that has it.</summary>
    static string Attr(HtmlElement? el, string attr)
    {
        for (; el != null; el = el.Parent)
        {
            var v = el.GetAttribute(attr);
            if (!string.IsNullOrEmpty(v)) return v;
        }
        return "";
    }

    string AttrAt(Point clientPos, string attr) => Attr(Doc?.GetElementFromPoint(clientPos), attr);

    void OnDocClick(object? sender, HtmlElementEventArgs e)
    {
        var href = AttrAt(e.ClientMousePosition, "data-href");
        if (href.Length > 0) BeginInvoke(() => Message?.Invoke(href));
    }

    void OnDocDoubleClick(object? sender, HtmlElementEventArgs e)
    {
        var key = AttrAt(e.ClientMousePosition, "data-dbl");
        if (key.Length > 0) BeginInvoke(() => Message?.Invoke(key));
    }

    void OnContextMenu(object? sender, HtmlElementEventArgs e)
    {
        e.ReturnValue = false;
        menu.Items.Clear();
        var key = AttrAt(e.ClientMousePosition, "data-ctx");
        var extra = ContextItems?.Invoke(key) ?? new();
        foreach (var (label, run) in extra) menu.Items.Add(label, null, (_, _) => run());
        if (extra.Count > 0) menu.Items.Add(new ToolStripSeparator());
        menu.Items.Add("Salin", null, (_, _) => Doc?.ExecCommand("Copy", false, null!));
        menu.Items.Add("Pilih semua", null, (_, _) => Doc?.ExecCommand("SelectAll", false, null!));
        menu.Show(Cursor.Position);
    }

    /// <summary>Show a page; <paramref name="loaded"/> runs once it has been loaded.</summary>
    public void SetPage(string css, string body, Action? loaded = null)
    {
        var html = new StringBuilder()
            .Append("<!DOCTYPE html><html><head><meta http-equiv=\"X-UA-Compatible\" content=\"IE=edge\">")
            .Append("<meta charset=\"utf-8\"><style>").Append(Css.Base).Append(css)
            .Append("</style></head><body>").Append(body).Append("</body></html>");

        var file = Path.Combine(PageDir, $"p{Interlocked.Increment(ref seq)}.html");
        File.WriteAllText(file, html.ToString(), new UTF8Encoding(true));
        if (currentFile != null)
            try { File.Delete(currentFile); } catch { }
        currentFile = file;
        onLoad = loaded;
        if (web.IsHandleCreated) web.Navigate(file);
        else pendingFile = file;
    }

    /// <summary>Scroll the element with this id to the top (or to the middle) of the view.</summary>
    public void GoTo(string id, bool center = false)
    {
        var el = Doc?.GetElementById(id);
        if (el == null) return;
        el.ScrollIntoView(true);
        var root = RootElement;
        if (root == null) return;
        root.ScrollLeft = 0;
        if (center) root.ScrollTop = Math.Max(0, root.ScrollTop - web.ClientSize.Height / 3);
    }

    /// <summary>The "s:a" data-ctx key of the first item visible at the top.</summary>
    public (int S, int A)? TopKey()
    {
        if (Doc == null) return null;
        for (int y = 6; y < Math.Min(200, web.ClientSize.Height); y += 12)
            if (ParseKey(AttrAt(new Point(40, y), "data-ctx")) is { } k) return k;
        return null;
    }

    public static (int S, int A)? ParseKey(string? key)
    {
        var p = (key ?? "").Split(':');
        return p.Length == 2 && int.TryParse(p[0], out var s) && int.TryParse(p[1], out var a) ? (s, a) : null;
    }
}
