// QQRef core logic for the browser: a port of qqref.py (no DOM here).
//
// **Change together with qqref.py** (and android/ where the same logic lives there):
//   arabicKey / quoteKey          qqref.arabic_key / quote_key
//   resolveRoot                   QuranDB.resolve_root
//   latin*                        latin_slots / latin_variants / latin_cost / QuranDB.latin_roots
//   mostSimilarSurah / runQuery   QuranDB.most_similar_surah / run_query   (the verse query syntax)
//   rootWordTest / linkQuote ...  root_word_test / _root_letters_fit / link_quote / mark_root_words
//   bodyToHtml / textHtml         body_to_html / _text_html
// Parity with Python is checked by tools/web_parity.py (run it after changing either side).
//
// makeQQCore(D) takes the data object written by qqref2html.py (or the smaller one of txt2html.py,
// which only has the root search tables) and returns the functions.
"use strict";

function makeQQCore(D) {
  const own = (o, k) => (o && Object.prototype.hasOwnProperty.call(o, k)) ? o[k] : undefined;

  // ------------------------------------------------------------ helpers
  const AR = "؀-ۿݐ-ݿࢠ-ࣿﭐ-﷿ﹰ-﻿";
  const HAS_AR = new RegExp("[" + AR + "]");
  const AR_RUN = new RegExp("[" + AR + "]+(?:[\\s‌‍،؛\\-–]+[" + AR + "]+)*", "g");
  const esc = s => String(s == null ? "" : s).replace(/[&<>]/g, c => ({"&": "&amp;", "<": "&lt;", ">": "&gt;"})[c]);
  const escAttr = s => esc(s).replace(/"/g, "&quot;");
  const arNum = n => String(n).replace(/[0-9]/g, d => "٠١٢٣٤٥٦٧٨٩"[d]);

  // Python int() on a digit string (ASCII and Arabic-Indic digits); NaN when it is not one.
  function toInt(s) {
    const t = String(s).trim().replace(/[٠-٩]/g, d => d.charCodeAt(0) - 0x660)
                                .replace(/[۰-۹]/g, d => d.charCodeAt(0) - 0x6F0);
    return /^[+-]?[0-9]+$/.test(t) ? parseInt(t, 10) : NaN;
  }
  const isDigits = s => s.length > 0 && /^[0-9٠-٩۰-۹]+$/.test(s);

  // ------------------------------------------------------------ Arabic keys
  const MARKS = /[ً-ِْ-ٰٟۖ-ۭـ]/g;
  const HAMZA = {"أ": "ا", "إ": "ا", "آ": "ا", "ٱ": "ا", "ء": "ا", "ؤ": "ا", "ئ": "ا",
                 "ى": "ي", "ی": "ي", "ک": "ك"};
  const isLetter = ch => ch >= "ء" && ch <= "ي";

  /** Letters only: no vowel marks, hamza forms -> ا, shadda -> doubled letter, no spaces. */
  function arabicKey(text) {
    const out = [];
    for (const c0 of String(text).replace(MARKS, "")) {
      const ch = own(HAMZA, c0) || c0;
      if (ch === "ّ") { if (out.length) out.push(out[out.length - 1]); }
      else if (isLetter(ch)) out.push(ch);
    }
    return out.join("");
  }
  /** Looser, for matching dict quotes to verse words: shadda ignored, ة = ه. */
  function quoteKey(text) {
    let out = "";
    for (const c0 of String(text).replace(MARKS, "")) {
      let ch = own(HAMZA, c0) || c0;
      if (ch === "ة") ch = "ه";
      if (isLetter(ch)) out += ch;
    }
    return out;
  }
  function resolveRoot(text) {
    const trimmed = String(text || "").trim();
    if (trimmed.startsWith("-")) return trimmed;
    const k = arabicKey(trimmed);
    return own(D.byKey, k) || own(D.byHead, k) || null;
  }

  // ------------------------------------------------------------ Latin (Indonesian spelling) -> root
  const L = D.lat, VOW = new Set(L.vowels), AFFIX = new Set(L.affix), WEAK_L = new Set(L.weak);
  function latinSlots(w) {
    const out = [];
    let i = 0;
    if (VOW.has(w.slice(0, 1))) out.push(["اع", "c"]);
    while (i < w.length) {
      if (VOW.has(w[i])) {
        let j = i;
        while (j < w.length && VOW.has(w[j])) j++;
        if (i > 0 && j - i >= 2) out.push([own(L.hiatus, w.slice(i, i + 2)) || "عا", "opt"]);
        i = j;
        continue;
      }
      const tok = own(L.dig, w.slice(i, i + 2)) ? w.slice(i, i + 2) : w[i];
      let opts = own(L.dig, tok) || own(L.single, tok);
      i += tok.length;
      if (!opts) continue;
      let kind = "c";
      if (w.slice(i, i + tok.length) === tok) { i += tok.length; kind = "dbl"; }
      else if (i >= w.length && (tok === "h" || tok === "t") && w.slice(Math.max(i - 2, 0), i - 1) === "a") kind = "fin";
      if (!out.length && tok === "t") opts += "و";
      out.push([opts, kind]);
    }
    return out;
  }
  function latinVariants(text) {
    const clean = s => s.replace(/[^a-z'`]/g, "");
    const t = text.toLowerCase().trim();
    const out = [clean(t)];
    if (/^[ae][a-z]{1,2}[-\s]/.test(t)) out.push(clean(t.slice(t.search(/[-\s]/) + 1)));
    else if (/^[ae]l[a-z']{3,}/.test(t)) out.push(clean(t.slice(2)));
    return out.filter(w => w);
  }
  function latinCost(slots, letters) {
    const n = slots.length, m = letters.length, inf = 1e9;
    const T = [];
    for (let i = 0; i <= n; i++) T.push(new Array(m + 1).fill(inf));
    T[0][0] = 0.0;
    for (let i = 0; i <= n; i++) {
      for (let j = 0; j <= m; j++) {
        const d = T[i][j];
        if (d >= inf) continue;
        if (i < n) {
          const [opts, kind] = slots[i];
          const skip = kind === "opt" ? 0.0 : kind === "fin" ? 0.2
                     : [...opts].some(c => AFFIX.has(c)) ? 0.6 : 1.8;
          T[i + 1][j] = Math.min(T[i + 1][j], d + skip);
        }
        if (j < m) {
          const c = letters[j];
          const miss = j && letters[j - 1] === c ? 0.3 : WEAK_L.has(c) ? 0.4 : 3.0;
          T[i][j + 1] = Math.min(T[i][j + 1], d + miss);
        }
        if (i < n && j < m) {
          const [opts, kind] = slots[i];
          const c = letters[j];
          let sub;
          if (c === opts[0]) sub = kind === "fin" && c === "ح" ? 0.3 : 0.0;
          else sub = opts.includes(c) ? 0.15 : 2.5;
          T[i + 1][j + 1] = Math.min(T[i + 1][j + 1], d + sub);
          if (kind === "dbl" && j + 1 < m && letters[j + 1] === c && opts.includes(c))
            T[i + 1][j + 2] = Math.min(T[i + 1][j + 2], d + sub);
        }
      }
    }
    return T[n][m];
  }
  const ROOTS = D.roots.map(([r, f, g]) => ({root: r, freq: f, gloss: g, letters: r.split(/\s+/).filter(x => x)}));
  const rootInfo = new Map(ROOTS.map(R => [R.root, R]));
  /** Candidate roots for a Latin word, best first: [{root, freq, gloss}]. */
  function latinRoots(text, limit) {
    const variants = latinVariants(text).map(latinSlots).filter(s => s.length);
    if (!variants.length) return [];
    const scored = ROOTS.map(R => {
      let c = Math.min(...variants.map(s => latinCost(s, R.letters)));
      c -= 0.15 * Math.log10(1 + R.freq);
      if (R.letters.length < 3) c += 0.3;
      return [c, R];
    });
    scored.sort((a, b) => a[0] - b[0] || (a[1].root < b[1].root ? -1 : a[1].root > b[1].root ? 1 : 0));
    return scored.slice(0, limit || 10).map(x => x[1]);
  }
  const rootGloss = r => (rootInfo.get(r) || {}).gloss || "";
  const rootFreq = r => (rootInfo.get(r) || {}).freq || 0;

  const core = {D, own, esc, escAttr, arNum, HAS_AR, arabicKey, quoteKey, resolveRoot,
                latinSlots, latinVariants, latinCost, latinRoots, rootGloss, rootFreq};
  if (!D.surahs) return core;            // txt2html.py: root search only

  // ------------------------------------------------------------ Qur'an data
  const surahs = D.surahs.map(([id, name, ar, arti, count, juz]) => ({id, name, ar, arti, count, juz}));
  const ayahStart = [0];                 // ayahStart[s] = index of ayah s:1
  { let acc = 0; for (const s of surahs) { ayahStart[s.id] = acc; acc += s.count; } }
  const nAyah = D.ar.length, nWord = D.w.ar.length;
  const wStart = new Int32Array(nAyah + 1);
  for (let i = 0; i < nAyah; i++) wStart[i + 1] = wStart[i] + D.wCount[i];
  const ayahSurah = new Uint8Array(nAyah), ayahNo = new Uint16Array(nAyah);
  for (const s of surahs) for (let a = 1; a <= s.count; a++) {
    ayahSurah[ayahStart[s.id] + a - 1] = s.id; ayahNo[ayahStart[s.id] + a - 1] = a;
  }
  let wordAyah = null;                   // word index -> ayah index, built on first use
  const wRoot = i => D.w.root[i] < 0 ? "" : D.rootList[D.w.root[i]];
  const wAr = i => D.w.ar[i];            // shown spelling: COALESCE(wordar_kemenag, wordar)
  const wMad = i => D.w.mad[i] || D.w.ar[i];   // word.wordar (Madinah)

  function levenshtein(x, y) {
    x = Array.from(x); y = Array.from(y);
    let prev = Array.from({length: y.length + 1}, (_, j) => j);
    for (let i = 1; i <= x.length; i++) {
      const cur = [i];
      for (let j = 1; j <= y.length; j++)
        cur.push(Math.min(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + (x[i - 1] !== y[j - 1] ? 1 : 0)));
      prev = cur;
    }
    return prev[prev.length - 1];
  }
  function similarity(x, y) {
    const m = Math.max(Array.from(x).length, Array.from(y).length);
    return m === 0 ? 1.0 : (m - levenshtein(x, y)) / m;
  }
  // Prefix "Al-", "An-", ... or "Ali '" (Ali 'Imran), and anything that is not a-z.
  const SURAH_NOISE = /^(?:a[a-z]|ali)[-' ]+|[^a-z]/g;
  function mostSimilarSurah(name) {
    name = name.toLowerCase();
    const bare = name.replace(SURAH_NOISE, "");
    let best = null, score = 0.0;
    for (const s of surahs) {
      const full = s.name.toLowerCase();
      const sim = Math.max(similarity(name, full), similarity(bare, full.replace(SURAH_NOISE, "")));
      if (sim > score) { best = s; score = sim; }
    }
    return score >= 0.6 ? best : null;
  }
  const surah = no => surahs[no - 1];

  function ayahObj(idx, withWords) {
    const a = {id: idx + 1, surah: ayahSurah[idx], no: ayahNo[idx], ar: D.ar[idx], tr: D.tr[idx], words: []};
    if (withWords)
      for (let i = wStart[idx]; i < wStart[idx + 1]; i++)
        a.words.push({id: i + 1, ar: wAr(i), tr: D.w.tr[i], root: wRoot(i)});
    return a;
  }
  function ayahs(surahNo, numbers, withWords) {
    const s = surah(surahNo);
    if (!numbers) numbers = Array.from({length: s.count}, (_, k) => k + 1);
    return numbers.map(n => ayahObj(ayahStart[surahNo] + n - 1, withWords));
  }

  /** Port of QuranDB.run_query: 'surat:ayat[,ayat|a-b]...;...'. Throws Error(message). */
  function runQuery(query, withWords) {
    const result = [];
    for (const part of query.replace(/ /g, "").toLowerCase().split(";")) {
      if (!part) continue;
      if (!part.includes(":"))
        throw new Error(`Format salah '${part}'. Gunakan surat:ayat, contoh 2:255 atau baqarah:1-5`);
      const k = part.indexOf(":");
      const sStr = part.slice(0, k), aStr = part.slice(k + 1);
      let s;
      if (/^\p{L}/u.test(sStr)) {
        s = mostSimilarSurah(sStr);
        if (!s) throw new Error(`Nama surat ${sStr} tidak ditemukan`);
      } else {
        if (!isDigits(sStr) || !(toInt(sStr) >= 1 && toInt(sStr) <= 114))
          throw new Error(`Nomor surat ${sStr}. Nomor surat harus antara 1-114`);
        s = surah(toInt(sStr));
      }
      let numbers = [];
      for (const a of aStr.split(",")) {
        const rng = a.split("-");
        if (rng.length > 1) {
          const x = toInt(rng[0]), y = toInt(rng[1]);
          if (isNaN(x) || isNaN(y)) throw new Error(`Nomor ayat '${a}' tidak valid`);
          for (let n = x; n <= y; n++) numbers.push(n);
        } else {
          const x = toInt(a);
          if (isNaN(x)) throw new Error(`Nomor ayat '${a}' tidak valid`);
          numbers.push(x);
        }
      }
      const bad = numbers.filter(n => !(n >= 1 && n <= s.count));
      if (bad.length) throw new Error(`Surat ${s.name} hanya ${s.count} ayat (ayat ${bad[0]} tidak ada)`);
      result.push(...ayahs(s.id, numbers, withWords));
    }
    return result;
  }

  // ------------------------------------------------------------ words / roots
  function word(wid) {
    const i = wid - 1;
    if (!(i >= 0 && i < nWord)) return null;
    if (!wordAyah) {
      wordAyah = new Uint16Array(nWord);
      for (let a = 0; a < nAyah; a++) for (let j = wStart[a]; j < wStart[a + 1]; j++) wordAyah[j] = a;
    }
    const a = wordAyah[i];
    return {id: wid, surah: ayahSurah[a], ayah: ayahNo[a], pos: i - wStart[a] + 1,
            ar: wAr(i), tr: D.w.tr[i], root: wRoot(i)};
  }
  const ayahWordsCache = new Map();
  /** Words of one ayah for linking dict quotes: [[id, Set(spelling keys), root]]. */
  function ayahWords(s, a) {
    const key = s * 1000 + a;
    if (!ayahWordsCache.has(key)) {
      const out = [];
      if (s >= 1 && s <= 114 && a >= 1 && a <= surah(s).count) {
        const idx = ayahStart[s] + a - 1;
        for (let i = wStart[idx]; i < wStart[idx + 1]; i++)
          out.push([i + 1, new Set([quoteKey(wMad(i)), quoteKey(wAr(i))]), wRoot(i)]);
      }
      ayahWordsCache.set(key, out);
    }
    return ayahWordsCache.get(key);
  }
  let byRoot = null;                     // root -> [word index]
  function rootWordIdx(root) {
    if (!byRoot) {
      byRoot = new Map();
      for (let i = 0; i < nWord; i++) {
        const r = wRoot(i);
        if (!byRoot.has(r)) byRoot.set(r, []);
        byRoot.get(r).push(i);
      }
    }
    return byRoot.get(root) || [];
  }
  const rootFormsCache = new Map();
  /** quoteKey spellings of all Qur'an words with this root (both spellings). */
  function rootForms(root) {
    if (!rootFormsCache.has(root)) {
      const set = new Set();
      for (const i of rootWordIdx(root)) for (const w of [wMad(i), wAr(i)]) if (w) set.add(quoteKey(w));
      rootFormsCache.set(root, set);
    }
    return rootFormsCache.get(root);
  }
  let spellingRootsMap = null;
  /** quoteKey spelling -> Set of roots, over all Qur'an words (both spellings). */
  function spellingRoots() {
    if (!spellingRootsMap) {
      const d = new Map();
      for (let i = 0; i < nWord; i++) {
        const r = wRoot(i);
        for (const w of new Set([wMad(i), wAr(i)])) {
          if (!w) continue;
          const k = quoteKey(w);
          if (!d.has(k)) d.set(k, new Set());
          d.get(k).add(r);
        }
      }
      spellingRootsMap = d;
    }
    return spellingRootsMap;
  }
  function dictEntries(root) {
    return D.dict.filter(e => e[1] === root).map(e => [e[0], e[2], e[3]]);
  }
  function oldMeaning(root) {
    return (D.old && D.old[root]) || null;
  }
  /** Qur'an words with this root: [{id, surah, ayah, pos, ar, tr}] in Qur'an order. */
  function occurrences(root) {
    return rootWordIdx(root).map(i => word(i + 1));
  }

  // ------------------------------------------------------------ root words in quotes
  const VERSE_REF = /\[(\p{Nd}+)\]\s*:\s*(\p{Nd}+)(?:\s*-\s*(\p{Nd}+))?/gu;
  /** Escaped Arabic quote with the words of `root` as red links (data-w = word id).
   *  Same matching as qqref.link_quote. */
  function linkQuote(root, ar, trText) {
    const cand = [];
    for (const m of (trText || "").matchAll(VERSE_REF)) {
      const s = toInt(m[1]), a = toInt(m[2]);
      const last = Math.min(m[3] !== undefined ? toInt(m[3]) : a, a + 20);
      for (let x = a; x <= last; x++) cand.push(...ayahWords(s, x));
    }
    if (!cand.length || !root) return esc(ar);
    const out = [];
    let nxt = 0;
    for (const piece of ar.split(/(\s+)/)) {
      const k = quoteKey(piece);
      let hit = null;
      if (k) {
        for (let n = 0; n < cand.length; n++) {
          const i = (nxt + n) % cand.length;          // nxt .. end, then 0 .. nxt-1
          if (cand[i][1].has(k)) { hit = i; break; }
        }
      }
      if (hit === null) { out.push(esc(piece)); continue; }
      nxt = hit + 1;
      const [wid, , wroot] = cand[hit];
      out.push(wroot === root ? `<a class="rl" href="#" data-w="${wid}">${esc(piece)}</a>` : esc(piece));
    }
    return out.join("");
  }

  const AUG = new Set("سالتمونيه");
  const AUG_PRE = new Set([...AUG, ..."فبك"]);
  const AUG_END = new Set([...AUG, "ك"]);
  const SUFFIXES = ["هما", "كما", "هم", "هن", "كم", "كن", "نا", "ها", "وا", "ون", "ين", "ان", "ات", "ه", "ك", "ي", "ا", "ت"];
  const WEAK = new Set("اوي");
  const PREFIXES = [];
  for (const c of ["", "و", "ف"]) for (const p of ["", "ال", "لل", "بال", "كال", "ب", "ل", "ك", "س"]) PREFIXES.push(c + p);
  const BARE = new Set(["ب", "ل", "ك", "س"]);

  function rootLettersFit(key, letters) {
    const n = letters.length;
    function go(i, j) {
      if (j === n) {
        for (let k = i; k < key.length; k++) if (!AUG_END.has(key[k])) return false;
        return true;
      }
      const r = letters[j];
      let added = j === 0 ? AUG_PRE : AUG;
      if (j === 1 && "صضطظ".includes(letters[0]) && r !== "ط") added = new Set([...added, "ط"]);
      else if (j === 1 && "زدذ".includes(letters[0]) && r !== "د") added = new Set([...added, "د"]);
      for (let k = i; k < key.length; k++) {
        const c = key[k];
        if (c === r || (WEAK.has(r) && WEAK.has(c))) {
          if (go(k + 1, j + 1) || (j + 1 < n && letters[j + 1] === r && go(k + 1, j + 2))) return true;
        }
        if (!added.has(c)) break;
      }
      return WEAK.has(r) && (j > 0 || r === "و") && go(i, j + 1);
    }
    return go(0, 0);
  }
  /** Predicate on quoteKey(word): is the word from `root`? (qqref.root_word_test) */
  function rootWordTest(root) {
    const letters = root.split(/\s+/).filter(x => x);
    const strong = letters.some(c => !AUG.has(c));
    const forms = rootForms(root), known = spellingRoots();
    return function (k) {
      if (k.length < 2) return false;
      const stems = PREFIXES.filter(p => k.startsWith(p) && k.length - p.length >= 2).map(p => [p, k.slice(p.length)]);
      if (stems.some(([, s]) => forms.has(s))) return true;
      if (stems.some(([p, s]) => !BARE.has(p) && known.has(s))) return false;
      for (const [, s] of stems)
        for (const x of SUFFIXES)
          if (s.endsWith(x) && s.length - x.length >= 3 && forms.has(s.slice(0, -x.length))) return true;
      return strong && rootLettersFit(k, letters);
    };
  }
  function markRootWords(ar, test) {
    return ar.split(/(\s+)/).map(p => test(quoteKey(p)) ? `<span class="rw">${esc(p)}</span>` : esc(p)).join("");
  }

  // ------------------------------------------------------------ dict body -> HTML
  const QURAN_LINE = /^\{(.*)\}[\s.,;:]*$/, HADITH_LINE = /^\(\((.*)\)\)[\s.,;:]*$/, POEM_LINE = /^<(.*)>[\s.,;:]*$/;
  const FOOTNOTE = /^(\p{Nd}{1,3})\s+(?=[A-Za-z‘'“"(])/u;
  const QS_REF = /(\(QS\.[^)]*\)?)/g;
  const FN_REF = /(?<=[”".,;:)a-z])(\p{Nd}{1,2})(?=[\s,.;:]|$)/gu;
  const INLINE_Q = /\{([^{}]+)\}/g, INLINE_H = /\(\(([^()]+)\)\)/g;
  const INLINE_TR = /(<\/span>[ \t]*)((?:"[^"\n]+"|\u201c[^\u201d\n]+\u201d))/g;
  const POEM_ONLY_AR = new RegExp("[" + AR + "\\s*.,]", "g");

  function textHtml(line) {
    let t = esc(line);
    t = t.replace(INLINE_Q, (_, x) => `<span class="qin">﴿${x}﴾</span>`);
    t = t.replace(INLINE_H, (_, x) => `<span class="hin">((${x}))</span>`);
    t = t.replace(AR_RUN, m => `<span class="arin">${m}</span>`);
    t = t.replace(INLINE_TR, "$1<i>$2</i>");
    t = t.replace(QS_REF, '<span class="ref">$1</span>');
    return t.replace(FN_REF, "<sup>$1</sup>");
  }
  /** Lines of a dict body as blocks: {box: kind, ar: [...], tr: [...]} | {fn, text} | {txt}.
   *  Same grouping as qqref.body_to_html. */
  function parseBody(body) {
    const lines = String(body || "").split("\n").map(l => l.trim());
    const out = [];
    let box = null, i = 0;
    const flush = () => { if (box) { out.push(box); box = null; } };
    while (i < lines.length) {
      let s = lines[i++];
      if (!s) continue;
      if (s === "{") {                                    // verse split over several lines
        const buf = [];
        while (i < lines.length && !lines[i].endsWith("}")) buf.push(lines[i++]);
        if (i < lines.length) buf.push(lines[i++].replace(/\}+$/, ""));
        s = "{" + buf.join(" ") + "}";
      }
      let matched = false;
      for (const [kind, pat] of [["quran", QURAN_LINE], ["hadith", HADITH_LINE], ["poem", POEM_LINE]]) {
        const m = pat.exec(s);
        if (m) {
          if (box && box.box === kind && !box.tr.length) box.ar.push(m[1]);   // consecutive Arabic lines
          else { flush(); box = {box: kind, ar: [m[1]], tr: []}; }
          matched = true;
          break;
        }
      }
      if (matched) continue;
      if (box && (box.box === "quran" || box.box === "hadith") && "“\"".includes(s.slice(0, 1))) {
        box.tr.push(s);                                  // translation of the verse / hadith
        continue;
      }
      if (box && box.box === "poem") {
        if (!box.tr.length && (s === "*" || !s.replace(POEM_ONLY_AR, ""))) {
          if (s !== "*") box.ar.push(s);                 // poem continues without <> markers
          continue;
        }
        if (!box.tr.length && !HAS_AR.test(s) && Array.from(s).length < 400) {
          box.tr.push(s);                                // poem translation
          continue;
        }
      }
      flush();
      const m = FOOTNOTE.exec(s);
      if (m) out.push({fn: m[1], text: s.slice(m[0].length)});
      else out.push({txt: s});
    }
    flush();
    return out;
  }
  const BOX_LABEL = {quran: "Al-Qur'an", hadith: "Hadits", poem: "Syair"};
  function bodyToHtml(body, linker) {
    return parseBody(body).map(b => {
      if (b.box) {
        const trText = b.tr.join(" ");
        let h = `<div class="box ${b.box}"><p class="boxlabel">${BOX_LABEL[b.box]}</p>`;
        for (const a of b.ar) h += `<p dir="rtl" class="ar${b.box}">${linker ? linker(b.box, a, trText) : esc(a)}</p>`;
        for (const t of b.tr) h += `<p class="${b.box === "poem" ? "trpoem" : "trbox"}">${textHtml(t)}</p>`;
        return h + "</div>";
      }
      if (b.fn !== undefined) return `<p class="fn"><sup>${b.fn}</sup> ${textHtml(b.text)}</p>`;
      return `<p class="txt">${textHtml(b.txt)}</p>`;
    }).join("\n");
  }
  /** The linker of qqref.entries_html: verses strict (linkQuote), other quotes by rootWordTest. */
  function rootLinker(root) {
    let test = null;
    return (kind, ar, tr) => {
      if (kind === "quran") return linkQuote(root, ar, tr);
      if (!test) test = rootWordTest(root);
      return markRootWords(ar, test);
    };
  }
  const PARTICLE_CATEGORIES = {
    "-1": {
      code: "-1",
      label: "Seruan:",
      arabic: "أَيُّهَا / أَيَّتُهَا",
      headword: "Wahai / Hai (Seruan)",
      grammarType: "Kata Panggil / Seruan (Nida': أَيُّهَا / أَيَّتُهَا)",
      explanation: "Partikel tata bahasa seruan untuk memanggil atau menyeru seseorang / kelompok (contoh: أَيُّهَا = wahai, أَيَّتُهَا = wahai).",
    },
    "-2": {
      code: "-2",
      label: "Kata Ganti:",
      arabic: "إِيَّاكَ / إِيَّاهُ",
      headword: "Hanya Kepada (Dia / Kamu / Kami)",
      grammarType: "Kata Ganti Objek Mandiri (Dhamir Munfasil: إِيَّاكَ / إِيَّاهُ)",
      explanation: "Kata ganti penegas objek khusus (contoh: إِيَّاكَ = hanya kepada-Mu, إِيَّاهُ = hanya kepada-Nya, إِيَّاكُمْ = hanya kepada kamu).",
    },
    "-3": {
      code: "-3",
      label: "Kata Tanya:",
      arabic: "أَىُّ / بِأَىِّ",
      headword: "Manakah / Yang Mana / Apakah",
      grammarType: "Kata Tanya (Isim Istifham: أَىُّ / بِأَىِّ)",
      explanation: "Kata tanya atau kata penjelas pilihan (contoh: أَىُّ = yang manakah / siapakah, بِأَىِّ = dengan yang manakah).",
    },
    "-6": {
      code: "-6",
      label: "Pembuka Surah:",
      arabic: "الٓمٓ",
      headword: "Alif Lam Mim (Huruf Pembuka Surah)",
      grammarType: "Huruf Terpotong / Pembuka Surah (Fawatih as-Suwar: الٓمٓ)",
      explanation: "Huruf-huruf terpotong di awal sebagian surah Al-Qur'an (Mutashabihat) yang rahasia maknanya diserahkan kepada Allah SWT.",
    },
    "-7": {
      code: "-7",
      label: "Seruan:",
      arabic: "يَٰٓأَيُّهَا",
      headword: "Wahai / Hai Orang-Orang Yang...",
      grammarType: "Kata Seruan Kombinasi (Harf Nida' Ya + Ayyuha: يَٰٓأَيُّهَا)",
      explanation: "Kombinasi partikel seruan Ya + Ayyuha untuk panggilan kehormatan/perhatian (contoh: يَٰٓأَيُّهَا = Wahai orang-orang yang...).",
    },
  };
  function getParticleCategory(code) {
    return own(PARTICLE_CATEGORIES, String(code || "").trim()) || null;
  }
  function particleHtml(cat) {
    return `<p class="headword" dir="ltr" style="text-align:left">${esc(cat.headword)}</p>` +
      `<p class="idtrans">${esc(cat.grammarType)}</p>` +
      `<p class="txt">${esc(cat.explanation)}</p>`;
  }
  function entriesHtml(entries, root, withGlosses = false) {
    const cat = getParticleCategory(root);
    if (cat) return particleHtml(cat);
    if (!entries.length) {
      if (root) {
        const old = oldMeaning(root);
        if (old) {
          const src = !withGlosses ? `<p class="src">Belum ada entri kamus untuk akar <b>${esc(root)}</b>. Arti umum (data lama):</p>` : "";
          return `${src}<div class="txt">${old}</div>`;
        }
      }
      const msg = root ? `Belum ada entri kamus untuk akar <b>${esc(root)}</b>.` : "Belum ada entri kamus.";
      return `<p class="txt"><i>${msg}</i></p>`;
    }
    const parts = [];
    if (withGlosses && entries.length > 1) {
      const glosses = entries.map(e => esc(e[1])).filter(Boolean).join(" · ");
      if (glosses) parts.push(`<p class="idtrans">${glosses}</p><hr/>`);
    }
    const linker = root ? rootLinker(root) : null;
    return parts.concat(entries.map(([hw, trans, body], n) =>
      (n ? "<hr/>" : "") +
      `<p dir="rtl" class="hwline"><span class="headword">${esc(hw)}</span></p>` +
      `<p class="idtrans">${esc(trans)}</p>` + bodyToHtml(body, linker))).join("\n");
  }

  return Object.assign(core, {
    surahs, surah, mostSimilarSurah, similarity, ayahs, runQuery, word, ayahWords, rootForms,
    spellingRoots, dictEntries, oldMeaning, occurrences, linkQuote, rootWordTest, rootLettersFit, markRootWords,
    textHtml, parseBody, bodyToHtml, rootLinker, entriesHtml, getParticleCategory, particleHtml, toInt,
  });
}
if (typeof module !== "undefined") module.exports = {makeQQCore};
