namespace QQRef;

/// <summary>Word details + its root's dictionary entries (opened by clicking a word).</summary>
sealed class RootDialog : Form
{
    public RootDialog(MainForm main, WordInfo word)
    {
        Text = "Kata dasar";
        StartPosition = FormStartPosition.CenterParent;
        Size = new Size(680, 600);
        MinimizeBox = false;
        ShowInTaskbar = false;
        var root = word.Root;

        var view = new HtmlView { Dock = DockStyle.Fill };
        var head = $"<p class=\"head\">Kata {word.Surah}:{word.Ayah}:{word.Pos} &nbsp; <span class=\"arw\">{Txt.Esc(word.Ar)}</span>" +
                   $" &nbsp; <b>{Txt.Esc(word.Tr)}</b><br/>Akar kata: " +
                   $"<span class=\"arr\">{(root.Length > 0 ? Txt.Esc(root) : "(tidak ada)")}</span></p><hr/>";
        string body;
        if (root.Length > 0)
        {
            var entries = main.Db.DictEntries(root);
            var glosses = string.Join(" · ", entries.Select(e => Txt.Esc(e.Trans)));
            body = (glosses.Length > 0 ? $"<p class=\"idtrans\">{glosses}</p><hr/>" : "") + DictHtml.Entries(entries, root);
        }
        else
            body = "<p class=\"txt\"><i>Kata ini tidak memiliki akar kata.</i></p>";
        view.SetPage(Css.Dict, head + body);

        var btnClose = new Button { Text = "Tutup", AutoSize = true, DialogResult = DialogResult.Cancel };
        var buttons = new FlowLayoutPanel { FlowDirection = FlowDirection.RightToLeft, AutoSize = true, Dock = DockStyle.Fill };
        buttons.Controls.Add(btnClose);
        if (root.Length > 0)
        {
            var go = new Button { Text = "Buka di Kata Dasar", AutoSize = true };
            go.Click += (_, _) => { Close(); main.OpenRoot(root); };
            buttons.Controls.Add(go);
        }
        CancelButton = btnClose;
        Controls.Add(Ui.Stack(0, view, buttons));
    }
}

/// <summary>Minimal replacement for QInputDialog.getText. Returns null when cancelled.</summary>
static class InputBox
{
    public static string? Show(IWin32Window owner, string title, string prompt, string text = "")
    {
        using var f = new Form
        {
            Text = title,
            FormBorderStyle = FormBorderStyle.FixedDialog,
            StartPosition = FormStartPosition.CenterParent,
            MinimizeBox = false,
            MaximizeBox = false,
            ShowInTaskbar = false,
            AutoSize = true,
            AutoSizeMode = AutoSizeMode.GrowAndShrink,
            Padding = new Padding(10),
        };
        var ed = new TextBox { Text = text, Width = 360 };
        var ok = new Button { Text = "OK", DialogResult = DialogResult.OK, AutoSize = true };
        var cancel = new Button { Text = "Batal", DialogResult = DialogResult.Cancel, AutoSize = true };
        var buttons = new FlowLayoutPanel { FlowDirection = FlowDirection.RightToLeft, AutoSize = true, Dock = DockStyle.Fill };
        buttons.Controls.AddRange(new Control[] { cancel, ok });
        var t = new TableLayoutPanel { AutoSize = true, ColumnCount = 1, Dock = DockStyle.Fill };
        t.Controls.Add(new Label { Text = prompt, AutoSize = true });
        t.Controls.Add(ed);
        t.Controls.Add(buttons);
        f.Controls.Add(t);
        f.AcceptButton = ok;
        f.CancelButton = cancel;
        return f.ShowDialog(owner) == DialogResult.OK ? ed.Text : null;
    }
}
