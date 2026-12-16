#!/usr/bin/env python3
"""Check that qqref_web/core.js gives the same results as qqref.py.

Usage:  python3 tools/web_parity.py [quran.db]
Needs node and PyQt6. Read-only on quran.db (QuranDB only creates the bookmark table if missing).

Compared: run_query (verse query syntax, incl. error messages), most_similar_surah, resolve_root,
latin_roots, word(), occurrences, _text_html on every dict body line, the block structure of
body_to_html for every dict body, and the red root words (link_quote / mark_root_words) in every
quote of every dict entry.
"""
import json
import random
import re
import subprocess
import sys
import tempfile
from pathlib import Path

HERE = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(HERE))
import qqref2html  # noqa: E402
import qqref  # noqa: E402

qqref.theme = lambda: qqref.THEMES[False]          # no QApplication here

NODE = r"""
const fs = require("fs");
const {makeQQCore} = require(process.argv[1]);
const D = JSON.parse(fs.readFileSync(process.argv[2], "utf8"));
const T = JSON.parse(fs.readFileSync(process.argv[3], "utf8"));
const C = makeQQCore(D);
const out = {};
out.query = T.query.map(([q, w]) => { try { return C.runQuery(q, w).map(a => [a.surah, a.no, a.id, a.ar, a.tr,
  a.words.map(x => [x.id, x.ar, x.tr, x.root])]); } catch (e) { return "ERR " + e.message; } });
out.surah = T.surah.map(n => { const s = C.mostSimilarSurah(n); return s ? s.id : null; });
out.resolve = T.resolve.map(t => C.resolveRoot(t));
out.latin = T.latin.map(w => C.latinRoots(w, 10).map(R => R.root));
out.word = T.word.map(i => C.word(i));
out.occ = T.occ.map(r => C.occurrences(r).map(w => w.id));
out.text = T.text.map(t => C.textHtml(t));
out.blocks = T.bodies.map(b => C.parseBody(b));
out.link = T.link.map(([root, kind, ar, tr]) => C.rootLinker(root)(kind, ar, tr));
out.entries = T.entries.map(r => C.dictEntries(r));
process.stdout.write(JSON.stringify(out));
"""


# Known qqref.py bug, not copied to the web page: with the same ayah twice in a query (2:1,1) in
# word-by-word mode, QuranDB.ayahs() gives the words only to the last copy (by_id keeps one dict per id).
KNOWN_QUERY_DIFF = [["2:1,1", True]]


def norm_py(h):
    h = re.sub(r'<a href="w:(\d+)" style="[^"]*">(.*?)</a>', r"[L\1]\2[/]", h)
    return re.sub(r'<span style="color:[^"]*">(.*?)</span>', r"[R]\1[/]", h)


def norm_js(h):
    h = re.sub(r'<a class="rl" href="#" data-w="(\d+)">(.*?)</a>', r"[L\1]\2[/]", h)
    return re.sub(r'<span class="rw">(.*?)</span>', r"[R]\1[/]", h)


def py_blocks(body):
    """Block structure of qqref.body_to_html, by patching its two output helpers."""
    saved = qqref._box, qqref._text_html
    qqref._box = lambda kind, ar, tr, linker=None: "\x02" + json.dumps({"box": kind, "ar": ar, "tr": tr}) + "\x02"
    qqref._text_html = lambda s: "\x01" + json.dumps(s) + "\x01"
    try:
        html = qqref.body_to_html(body)
    finally:
        qqref._box, qqref._text_html = saved
    out = []
    for part in re.findall(r"\x02(.*?)\x02|<p class=\"fn\"[^>]*><sup>(.*?)</sup> \x01(.*?)\x01</p>|"
                           r"<p class=\"txt\"[^>]*>\x01(.*?)\x01</p>", html, re.S):
        if part[0]:
            out.append(json.loads(part[0]))
        elif part[2]:
            out.append({"fn": part[1], "text": json.loads(part[2])})
        else:
            out.append({"txt": json.loads(part[3])})
    return out


def main(argv):
    db_path = Path(argv[1]) if len(argv) > 1 else HERE / "quran.db"
    data = qqref2html.build_data(db_path)
    db = qqref.QuranDB(str(db_path))
    rnd = random.Random(7)

    # ---- inputs
    names = [s["name"] for s in db.surahs]
    surah_in = names + [n.lower() for n in names] + [re.sub(r"^A[a-z]-", "", n) for n in names]
    surah_in += ["baqoroh", "baqarah", "yasin", "yaasiin", "al-imran", "ali imran", "imran", "kahfi", "alkahfi",
                 "rahman", "arrahman", "mulk", "nas", "an-nas", "falaq", "ikhlas", "fatihah", "fatiha", "xyz",
                 "taubat", "tobat", "an nisa", "nisa", "maidah", "maryam", "mariam", "isra", "al isra", "", "q", "zz"]
    for n in names[:40]:                                    # random typos
        k = rnd.randrange(len(n))
        surah_in.append(n[:k] + "x" + n[k + 1:])
    queries = ["2:255", "2:255;3:1-5", "3:1-5,7", "yasin:1-12;2:1-5", "baqoroh:1", "1:1-7", "114:1-6",
               "2:286", "2:287", "115:1", "0:1", "2:0", "2:", ":5", "2", "abc", "2:1-", "2:a", "2:5-3",
               "2:1,1", "2 : 255 ; 3 : 1", "Al-Baqarah:1-3", "AL-KAHFI:10", "ali imran:190-191",
               ";;2:1;;", "", "xyzxyz:1", "2:1-2-3", "٢:٢٥٥", "2:٢٥٥", "2:+5", "9:1", "2:1-300", "36:1-83"]
    query_in = [[q, w] for q in queries for w in (False, True)]
    resolve_in = [r[0] for r in db.con.execute("SELECT headword FROM dict")]
    resolve_in += [r[0] for r in db.con.execute(
        f"SELECT {db.war} FROM word ORDER BY random() LIMIT 3000")]
    resolve_in += data["rootList"] + ["اذن", "ا ذ ن", "أَذِنَ", "", "  ", "رحم", "ر ح م", "abc"]
    latin_in = ("ramadhan sholat shalat dzikir zikir taqwa takwa tauhid malaikat doa kiamat jannah tawakkal "
                "rahman ar-rahman alquran al-quran quran hamdu alhamdu sabar syukur ikhlas iman islam ihsan nabi "
                "rasul kitab zakat puasa haji umrah masjid kafir munafik syirik dosa pahala surga neraka akhirat "
                "dunia ilmu amal hikmah adil zalim rezeki rizki nikmat berkah barakah salam wudhu tafsir hadits "
                "sunnah bid'ah fitnah jihad hijrah ummah khalifah musyawarah akhlak adab taubat istighfar maghrib "
                "subuh isya ashar dzuhur jumat khutbah imam qiblat kiblat xyzq").split()
    word_in = [rnd.randrange(1, len(data["w"]["ar"]) + 1) for _ in range(500)] + [1, len(data["w"]["ar"])]
    occ_in = rnd.sample(data["rootList"], 60) + ["ص ل ي", "ص ل و", "nope"]
    dict_rows = db.con.execute("SELECT headword, root, id_trans, body FROM dict ORDER BY rowid").fetchall()
    bodies = [r[3] for r in dict_rows]
    py_bl = [py_blocks(b) for b in bodies]
    text_in = sorted({t for bl in py_bl for b in bl for t in
                      ([b["txt"]] if "txt" in b else [b["text"]] if "fn" in b else b["tr"])})
    link_in = []
    for (hw, root, _, _), bl in zip(dict_rows, py_bl):
        if root:
            for b in bl:
                if "box" in b:
                    tr = " ".join(b["tr"])
                    link_in += [[root, b["box"], a, tr] for a in b["ar"]]
    entries_in = sorted({r[1] for r in dict_rows if r[1]})[:300]

    tests = dict(query=query_in, surah=surah_in, resolve=resolve_in, latin=latin_in, word=word_in, occ=occ_in,
                 text=text_in, bodies=bodies, link=link_in, entries=entries_in)
    with tempfile.TemporaryDirectory() as tmp:
        dp, tp = Path(tmp, "d.json"), Path(tmp, "t.json")
        dp.write_text(json.dumps(data, ensure_ascii=False), encoding="utf-8")
        tp.write_text(json.dumps(tests, ensure_ascii=False), encoding="utf-8")
        r = subprocess.run(["node", "-e", NODE, str(HERE / "qqref_web/core.js"), str(dp), str(tp)],
                           capture_output=True, text=True)
    if r.returncode:
        print(r.stderr)
        return 1
    js = json.loads(r.stdout)

    # ---- expected (Python)
    def py_query(q, w):
        try:
            return [[a["surah"], a["no"], a["id"], a["ar"], a["tr"], [[x["id"], x["ar"], x["tr"], x["root"]]
                     for x in a["words"]]] for a in db.run_query(q, w)]
        except ValueError as ex:
            return f"ERR {ex}"
    tests_root = {}

    def linker(root, kind, ar, tr):
        if kind == "quran":
            return qqref.link_quote(db, root, ar, tr)
        if root not in tests_root:
            tests_root[root] = qqref.root_word_test(db, root)
        return qqref.mark_root_words(ar, tests_root[root])

    def py_word(i):
        w = db.word(i)
        return dict(w, root=w["root"] or "") if w else None

    py = dict(
        query=[py_query(q, w) for q, w in query_in],
        surah=[(s or {}).get("id") for s in map(db.most_similar_surah, surah_in)],
        resolve=[db.resolve_root(t) for t in resolve_in],
        latin=[[x for x, _ in db.latin_roots(w, 10)] for w in latin_in],
        word=[py_word(i) for i in word_in],
        occ=[[r[0] for r in db.occurrences(x)] for x in occ_in],
        text=[qqref._text_html(t) for t in text_in],
        blocks=py_bl,
        link=[norm_py(linker(*x)) for x in link_in],
        entries=[[list(e) for e in db.dict_entries(x)] for x in entries_in],
    )
    js["link"] = [norm_js(h) for h in js["link"]]
    js["word"] = [dict(w, ayah=w["ayah"], root=w["root"] or "") if w else None for w in js["word"]]

    fails = 0
    for key, inputs in [("query", query_in), ("surah", surah_in), ("resolve", resolve_in), ("latin", latin_in),
                        ("word", word_in), ("occ", occ_in), ("text", text_in), ("blocks", bodies),
                        ("link", link_in), ("entries", entries_in)]:
        bad = [i for i, (a, b) in enumerate(zip(py[key], js[key])) if a != b
               and not (key == "query" and inputs[i] in KNOWN_QUERY_DIFF)]
        if len(py[key]) != len(js[key]):
            bad.append(-1)
        fails += len(bad)
        print(f"{key:8} {len(inputs):6} checked, {len(bad)} different")
        for i in bad[:3]:
            show = lambda v: json.dumps(v, ensure_ascii=False)[:300]
            print("   input:", show(inputs[i]) if i >= 0 else "(length)")
            print("   py:   ", show(py[key][i]) if i >= 0 else len(py[key]))
            print("   js:   ", show(js[key][i]) if i >= 0 else len(js[key]))
    marked = sum(h.count("[L") + h.count("[R]") for h in py["link"])
    print(f"root words marked in dict quotes: {marked}")
    print("OK: JavaScript matches Python" if not fails else f"FAILED: {fails} differences")
    return 1 if fails else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
