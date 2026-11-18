using System.Drawing.Text;
using System.Runtime.InteropServices;

namespace QQRef;

/// <summary>
/// Quick Qur'an Ref (desktop) — WinForms port of qqref.py.
/// Usage:  QQRef.exe [path\to\quran.db]
/// Without an argument quran.db is looked for next to the exe and in its parent folders.
/// </summary>
static class Program
{
    [STAThread]
    static void Main(string[] args)
    {
        ApplicationConfiguration.Initialize();

        var dbPath = args.Length > 0 ? Path.GetFullPath(args[0]) : FindUp("quran.db");
        if (dbPath == null || !File.Exists(dbPath))
        {
            MessageBox.Show($"Database tidak ditemukan: {dbPath ?? "quran.db"}", "Quick Qur'an Ref",
                MessageBoxButtons.OK, MessageBoxIcon.Error);
            return;
        }

        var fontPath = FindUp("lpmq.ttf") ?? FindUp(Path.Combine("src", "main", "res", "font", "lpmq.ttf"));
        if (!Fonts.Load(fontPath))
            MessageBox.Show($"Font '{Fonts.Family}' tidak ditemukan; teks Arab memakai font lain.", "Font",
                MessageBoxButtons.OK, MessageBoxIcon.Warning);

        // Make the WebBrowser control use IE11 standards mode for this exe (per-user setting)
        try
        {
            using var key = Microsoft.Win32.Registry.CurrentUser.CreateSubKey(
                @"Software\Microsoft\Internet Explorer\Main\FeatureControl\FEATURE_BROWSER_EMULATION");
            key.SetValue(Path.GetFileName(Environment.ProcessPath ?? "QQRef.exe"), 11001, Microsoft.Win32.RegistryValueKind.DWord);
        }
        catch { /* the X-UA-Compatible meta tag still applies */ }

        // Folder for the WebBrowser pages: generated HTML + the Arabic font
        HtmlView.PageDir = Path.Combine(Path.GetTempPath(), $"QQRef-{Environment.ProcessId}");
        Directory.CreateDirectory(HtmlView.PageDir);
        if (fontPath != null) File.Copy(fontPath, Path.Combine(HtmlView.PageDir, "lpmq.ttf"), true);

        try
        {
            using var db = new QuranDb(dbPath);
            Application.Run(new MainForm(db));
        }
        finally
        {
            try { Directory.Delete(HtmlView.PageDir, true); } catch { }
        }
    }

    /// <summary>Look for a file next to the exe, then in each parent folder.</summary>
    static string? FindUp(string relative)
    {
        for (var dir = new DirectoryInfo(AppContext.BaseDirectory); dir != null; dir = dir.Parent)
        {
            var p = Path.Combine(dir.FullName, relative);
            if (File.Exists(p)) return p;
        }
        return null;
    }
}

/// <summary>LPMQ font for WinForms controls (registered privately for both GDI+ and GDI).</summary>
static class Fonts
{
    public const string Family = "LPMQ Isep Misbah";
    static readonly PrivateFontCollection pfc = new();
    static FontFamily? family;

    [DllImport("gdi32.dll", CharSet = CharSet.Unicode)]
    static extern int AddFontResourceEx(string name, uint fl, IntPtr res);
    const uint FR_PRIVATE = 0x10;

    public static bool Load(string? path)
    {
        if (path == null || !File.Exists(path)) return false;
        AddFontResourceEx(path, FR_PRIVATE, IntPtr.Zero);   // so GDI (TextRenderer, TextBox) can find it by name
        pfc.AddFontFile(path);
        family = pfc.Families.FirstOrDefault();
        return family != null;
    }

    public static Font Ar(float pt) => family != null ? new Font(family, pt) : new Font("Traditional Arabic", pt);
}
