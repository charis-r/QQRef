// Quick Qur'an Ref web page: the screens of qqref.py (tabs, verse views, bookmarks, Kata Dasar,
// word dialog). The logic is in core.js; this file only builds HTML and handles clicks.
"use strict";

(async function () {
  const $ = id => document.getElementById(id);

  // ------------------------------------------------------------ load the packed data
  let C;
  try {
    const b64 = $("qq-data").textContent.trim();
    const bin = Uint8Array.from(atob(b64), c => c.charCodeAt(0));
    const stream = new Blob([bin]).stream().pipeThrough(new DecompressionStream("gzip"));
    C = makeQQCore(JSON.parse(await new Response(stream).text()));
  } catch (e) {
    $("loading").textContent = "Data tidak bisa dibuka (" + e.message + "). Gunakan browser yang lebih baru " +
      "(Chrome, Edge, Firefox atau Safari versi 2023 ke atas).";
    return;
  }
  const {esc, escAttr, arNum, D} = C;
  const [BASMALAH, BASMALAH_TR] = D.basmalah;

  // ------------------------------------------------------------ small helpers
  let toastTimer = null;
  function status(msg) {
    const t = $("toast");
    t.textContent = msg;
    t.classList.add("show");
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => t.classList.remove("show"), 3000);
  }
  const store = {
    get(k, dflt) { try { const v = localStorage.getItem(k); return v === null ? dflt : JSON.parse(v); } catch (e) { return dflt; } },
    set(k, v) { try { localStorage.setItem(k, JSON.stringify(v)); return true; } catch (e) { return false; } },
  };

  // ---- modal dialog (message, prompt, confirm, root dialog)
  const modal = $("modal");
  let modalClose = null;
  function openModal({title = "", head = "", body = "", bodyClass = "", buttons = [], input = null, onClose = null}) {
    modal.querySelector(".dlg-title").textContent = title;
    modal.querySelector(".dlg-head").innerHTML = head;
    const b = modal.querySelector(".dlg-body");
    b.className = "dlg-body scroll dict " + bodyClass;
    b.innerHTML = body;
    b.scrollTop = 0;
    const btns = modal.querySelector(".dlg-btns");
    btns.innerHTML = "";
    let inp = null;
    if (input !== null) {
      inp = document.createElement("input");
      inp.value = input;
      btns.appendChild(inp);
    }
    for (const [label, fn] of buttons) {
      const el = document.createElement("button");
      el.textContent = label;
      el.addEventListener("click", () => { closeModal(); if (fn) fn(inp ? inp.value : undefined); });
      btns.appendChild(el);
    }
    modalClose = onClose;
    modal.hidden = false;
    (inp || btns.lastElementChild).focus();
    if (inp) {
      inp.select();
      inp.addEventListener("keydown", e => { if (e.key === "Enter") btns.querySelector("button").click(); });
    }
  }
  function closeModal() {
    modal.hidden = true;
    const f = modalClose;
    modalClose = null;
    if (f) f();
  }
  modal.addEventListener("click", e => { if (e.target === modal) closeModal(); });
  const message = (title, text) => openModal({title, body: `<p>${esc(text)}</p>`, bodyClass: "msg", buttons: [["OK"]]});
  const ask = (title, label, value, ok) =>
    openModal({title, body: `<p>${esc(label)}</p>`, bodyClass: "msg", input: value,
               buttons: [["OK", v => ok(v)], ["Batal"]]});
  const confirmBox = (title, text, ok) =>
    openModal({title, body: `<p>${esc(text)}</p>`, bodyClass: "msg", buttons: [["Ya", ok], ["Tidak"]]});

  // ------------------------------------------------------------ tabs
  const TABS = ["list", "surah", "query", "bm", "root"];
  function showTab(name) {
    for (const t of TABS) $("p-" + t).classList.toggle("active", t === name);
    document.querySelectorAll("#tabs button[data-tab]").forEach(b => b.classList.toggle("active", b.dataset.tab === name));
  }
  document.querySelectorAll("#tabs button[data-tab]").forEach(b => b.addEventListener("click", () => showTab(b.dataset.tab)));
  document.addEventListener("keydown", e => {
    if (e.key === "Escape" && !modal.hidden) { closeModal(); return; }
    if (e.altKey && !e.ctrlKey && !e.metaKey && /^[1-5]$/.test(e.key)) { e.preventDefault(); showTab(TABS[+e.key - 1]); }
  });

  // ------------------------------------------------------------ verse view (VerseView)
  class VerseView {
    constructor(el, showLabels) {
      this.el = el;
      this.showLabels = showLabels;
      this.list = [];
      this.byWord = false;
      this.highlight = null;
      el.classList.toggle("links", showLabels);
      el.addEventListener("click", e => this.onClick(e));
    }
    show(ayahs, byWord, highlight, scrollTo) {
      this.list = ayahs;
      this.byWord = byWord;
      this.highlight = highlight || null;
      this.render();
      if (scrollTo) this.scrollTo(scrollTo[0], scrollTo[1]);
      else this.el.scrollTop = 0;
    }
    label(a) {
      if (a.surah === 0) return "";
      const name = C.surah(a.surah).name;
      return `<div class="alabel"><a class="lbl" data-s="${a.surah}" data-a="${a.no}">${esc(name)}(${a.surah}):${a.no}</a>` +
        `<button class="act" data-act="copy" title="Salin ayat ${a.surah}:${a.no}">&#x29C9;</button>` +
        `<button class="act" data-act="bm" title="Tambah bookmark ${a.surah}:${a.no}">&#x1F516;</button></div>`;
    }
    wordCells(words, num) {
      return `<div class="words" dir="rtl">` + words.map((w, n) => {
        const ar = w.ar + (n === words.length - 1 ? num : "");
        const cls = "word" + (w.id && w.id === this.highlight ? " mark" : "") + (w.id ? "" : " nolink");
        return `<div class="${cls}" data-w="${w.id}"><span class="war">${esc(ar)}</span>` +
               `<span class="wtr">${esc(w.tr)}</span></div>`;
      }).join("") + `</div>`;
    }
    render() {
      const parts = [];
      for (const a of this.list) {
        const num = a.no > 0 ? `(${arNum(a.no)})` : "";
        parts.push(`<div class="ayah" id="${this.el.id}-${a.surah}_${a.no}" data-s="${a.surah}" data-a="${a.no}">`);
        if (this.showLabels || a.surah) parts.push(this.label(a));
        if (this.byWord && a.words.length) parts.push(this.wordCells(a.words, num));
        else parts.push(`<p class="var" dir="rtl">${esc(a.ar)}${num}</p>`);
        parts.push(`<p class="vtr">${esc(a.tr)}</p></div>`);
      }
      this.el.innerHTML = parts.join("");
    }
    scrollTo(s, a) {
      const el = document.getElementById(`${this.el.id}-${s}_${a}`);
      if (el) this.el.scrollTop = el.offsetTop;            // .verses is position: relative
    }
    /** [surah, ayah] of the first ayah visible at the top, or null. */
    topAyah() {
      const top = this.el.scrollTop;
      for (const el of this.el.children)
        if (el.offsetTop + el.offsetHeight > top + 4) return [+el.dataset.s, +el.dataset.a];
      return null;
    }
    onClick(e) {
      const w = e.target.closest(".word");
      if (w && +w.dataset.w) { showRootDialog(+w.dataset.w); return; }
      const act = e.target.closest("button.act");
      const ay = e.target.closest(".ayah");
      if (act && ay) {
        const s = +ay.dataset.s, a = +ay.dataset.a;
        if (act.dataset.act === "copy") copyAyah(s, a); else addBookmarkDialog(s, a);
        return;
      }
      const lbl = e.target.closest("a.lbl");
      if (lbl && this.showLabels) openSurah(+lbl.dataset.s, +lbl.dataset.a);
    }
  }

  // ------------------------------------------------------------ Daftar Surat
  const lNo = $("l-no"), lName = $("l-name"), lBody = $("l-table").tBodies[0];
  lBody.innerHTML = C.surahs.map(s =>
    `<tr data-s="${s.id}"><td class="n">${s.id}</td><td class="name">${esc(s.name)}<span class="ar">${esc(s.ar)}</span></td>` +
    `<td>${esc(s.arti)}</td><td class="n">${s.count}</td><td class="n">${esc(s.juz)}</td></tr>`).join("");
  function syncList(no) {
    lNo.value = no;
    lName.value = C.surah(no).name;
    lBody.querySelectorAll("tr.sel").forEach(r => r.classList.remove("sel"));
    const row = lBody.rows[no - 1];
    row.classList.add("sel");
  }
  lBody.addEventListener("click", e => { const r = e.target.closest("tr"); if (r) syncList(+r.dataset.s); });
  lBody.addEventListener("dblclick", e => { const r = e.target.closest("tr"); if (r) openSurah(+r.dataset.s, 1); });
  function listByNumber() {
    const t = lNo.value.trim();
    if (!/^[0-9]+$/.test(t) || !(+t >= 1 && +t <= 114)) { message("Quick Qur'an Ref", `Nomor surat ${t}. Nomor surat harus antara 1-114`); return; }
    syncList(+t);
    openSurah(+t, 1);
  }
  function listByName() {
    const s = C.mostSimilarSurah(lName.value.trim());
    if (!s) { message("Quick Qur'an Ref", `Nama surat ${lName.value} tidak ditemukan`); return; }
    syncList(s.id);
    openSurah(s.id, 1);
  }
  let lastListField = lNo;
  lNo.addEventListener("focus", () => { lastListField = lNo; });
  lName.addEventListener("focus", () => { lastListField = lName; });
  lNo.addEventListener("keydown", e => { if (e.key === "Enter") listByNumber(); });
  lName.addEventListener("keydown", e => { if (e.key === "Enter") listByName(); });
  $("l-go").addEventListener("click", () =>
    (lastListField === lName || (lName.value && !lNo.value)) ? listByName() : listByNumber());

  // ------------------------------------------------------------ Surat
  const sSel = $("s-sel"), sAyah = $("s-ayah"), sWord = $("s-word");
  const surahView = new VerseView($("s-view"), false);
  let surahNo = 1;
  sSel.innerHTML = C.surahs.map(s => `<option value="${s.id}">${s.id}. ${esc(s.name)} (${esc(s.arti)})</option>`).join("");
  function showSurah(no, ayah = 1, highlight = null) {
    surahNo = no;
    const s = C.surah(no);
    sSel.value = no;
    sAyah.max = s.count;
    sAyah.value = Math.max(1, ayah);
    const list = C.ayahs(no, null, sWord.checked);
    if (no !== 1 && no !== 9)
      list.unshift({id: 0, surah: 0, no: 0, ar: BASMALAH, tr: BASMALAH_TR, words: [{id: 0, ar: BASMALAH, tr: "", root: ""}]});
    surahView.show(list, sWord.checked, highlight, ayah > 1 ? [no, ayah] : null);
  }
  sSel.addEventListener("change", () => showSurah(+sSel.value, 1));
  const goAyah = () => {
    const n = Math.min(Math.max(1, parseInt(sAyah.value, 10) || 1), C.surah(surahNo).count);
    sAyah.value = n;
    surahView.scrollTo(surahNo, n);
  };
  $("s-go").addEventListener("click", goAyah);
  sAyah.addEventListener("keydown", e => { if (e.key === "Enter") goAyah(); });
  sWord.addEventListener("change", () => {
    const top = surahView.topAyah();
    const ayah = top && top[0] === surahNo ? top[1] : 1;
    showSurah(surahNo, ayah, surahView.highlight);
  });

  // ------------------------------------------------------------ Pilih Ayat
  const qIn = $("q-in"), qWord = $("q-word");
  const queryView = new VerseView($("q-view"), true);
  function runQuery(keep) {
    let list;
    try {
      list = C.runQuery(qIn.value, qWord.checked);
    } catch (e) {
      message("Quick Qur'an Ref", `Query Error. ${e.message}`);
      return;
    }
    queryView.show(list, qWord.checked, null, keep);
  }
  $("q-go").addEventListener("click", () => runQuery(null));
  qIn.addEventListener("keydown", e => { if (e.key === "Enter") runQuery(null); });
  qWord.addEventListener("change", () => { if (qIn.value.trim()) runQuery(queryView.topAyah()); });

  // ------------------------------------------------------------ Bookmarks (localStorage)
  const BM_KEY = "qqref.bookmarks";
  const bookmarks = () => store.get(BM_KEY, []);
  const saveBookmarks = list => {
    if (!store.set(BM_KEY, list)) message("Bookmarks", "Bookmark tidak bisa disimpan di browser ini.");
  };
  function refreshBookmarks() {
    const list = bookmarks();
    $("bm-list").innerHTML = list.length ? list.map(([s, a, desc], i) => {
      const ay = C.ayahs(s, [a], false)[0];
      return `<div class="bm" data-i="${i}"><div class="bm-head"><a data-act="open">${esc(desc)} → ${esc(C.surah(s).name)}(${s}):${a}</a>` +
        `<button data-act="open">Buka</button><button data-act="edit">Ubah keterangan</button>` +
        `<button data-act="del">Hapus</button></div>` +
        `<p class="var" dir="rtl">${esc(ay.ar)}(${arNum(a)})</p><p class="vtr">${esc(ay.tr)}</p></div>`;
    }).join("") : `<p class="hint">Belum ada bookmark. Tambahkan dengan tombol &#x1F516; di samping label ayat.</p>`;
  }
  $("bm-list").addEventListener("click", e => {
    const act = e.target.closest("[data-act]"), item = e.target.closest(".bm");
    if (!act || !item) return;
    const list = bookmarks(), i = +item.dataset.i, [s, a, desc] = list[i];
    if (act.dataset.act === "open") openSurah(s, a);
    else if (act.dataset.act === "edit")
      ask("Ubah bookmark", `Keterangan untuk ${s}:${a}`, desc, v => {
        list[i][2] = v;
        saveBookmarks(list);
        refreshBookmarks();
        status("Bookmark diubah");
      });
    else if (act.dataset.act === "del") {
      list.splice(i, 1);
      saveBookmarks(list);
      refreshBookmarks();
      status(`Bookmark ${s}:${a} dihapus`);
    }
  });
  $("bm-clear").addEventListener("click", () =>
    confirmBox("Hapus bookmark", "Anda yakin hapus semua bookmarks?", () => {
      saveBookmarks([]);
      refreshBookmarks();
      status("Bookmarks dihapus");
    }));
  $("bm-export").addEventListener("click", () => {
    const blob = new Blob([JSON.stringify({app: "qqref", bookmarks: bookmarks()}, null, 1)], {type: "application/json"});
    const a = document.createElement("a");
    a.href = URL.createObjectURL(blob);
    a.download = "qqref-bookmarks.json";
    document.body.appendChild(a);
    a.click();
    setTimeout(() => { URL.revokeObjectURL(a.href); a.remove(); }, 1000);
  });
  $("bm-import").addEventListener("click", () => $("bm-file").click());
  $("bm-file").addEventListener("change", async e => {
    const f = e.target.files[0];
    e.target.value = "";
    if (!f) return;
    try {
      const data = JSON.parse(await f.text());
      const list = bookmarks(), have = new Set(list.map(([s, a]) => s + ":" + a));
      let added = 0;
      for (const [s, a, desc] of data.bookmarks || []) {
        if (!(s >= 1 && s <= 114 && a >= 1 && a <= C.surah(s).count) || have.has(s + ":" + a)) continue;
        list.push([s, a, String(desc || "")]);
        have.add(s + ":" + a);
        added++;
      }
      saveBookmarks(list);
      refreshBookmarks();
      status(`${added} bookmark diimpor`);
    } catch (err) {
      message("Impor bookmark", "File ini bukan file bookmark QQRef.");
    }
  });
  function addBookmarkDialog(s, a) {
    ask("Tambah bookmark", `Keterangan untuk ${s}:${a}`, "", desc => {
      const list = bookmarks();
      if (list.some(([bs, ba]) => bs === s && ba === a)) status("Bookmark sudah ada");
      else {
        list.push([s, a, desc]);
        saveBookmarks(list);
        status("Bookmark ditambahkan");
      }
      refreshBookmarks();
      showTab("bm");
    });
  }

  // ------------------------------------------------------------ Kata Dasar
  const rIn = $("r-in"), rCand = $("r-cand"), rHead = $("r-head"), rDict = $("r-dict"),
        rCount = $("r-count"), rOcc = $("r-occ").tBodies[0];
  let cands = [], occRows = [];
  function rootSearch(text) {
    const qText = typeof text === "string" ? text : rIn.value;
    rIn.value = qText.trim().startsWith("-") ? "-" : qText;
    if (qText.trim() && !qText.trim().startsWith("-") && !C.HAS_AR.test(qText)) { latinSearch(qText); return; }
    cands = [];
    rCand.innerHTML = "";
    showRoot(qText);
  }
  function candHtml(picked) {
    const word = `"${esc(rIn.value.trim())}"`;
    const head = picked >= 0
      ? `Kemungkinan akar kata untuk ${word} (${cands.length}), dipilih: <span class="ar">${esc(cands[picked].root)}</span>`
      : `Kemungkinan akar kata untuk ${word}:`;
    return `<details${picked >= 0 ? "" : " open"}><summary>${head}</summary><table class="grid">` +
      `<thead><tr><th>Akar</th><th>Arti</th><th>Jumlah</th></tr></thead><tbody>` +
      cands.map((R, k) => `<tr data-c="${k}"${k === picked ? ' class="sel"' : ""}><td class="ar">${esc(R.root)}</td>` +
        `<td>${esc(R.gloss)}</td><td class="n">${R.freq}</td></tr>`).join("") + `</tbody></table></details>`;
  }
  function latinSearch(text) {
    cands = C.latinRoots(text, 10);
    rCand.innerHTML = cands.length ? candHtml(-1) : "";
    rHead.textContent = "";
    rDict.innerHTML = `<p class="txt"><i>${cands.length ? "Pilih akar kata di daftar." :
      `Tidak ada akar kata yang cocok untuk "${esc(text)}".`}</i></p>`;
    rOcc.innerHTML = "";
    rCount.textContent = "";
  }
  rCand.addEventListener("click", e => {
    const tr = e.target.closest("tr[data-c]");
    if (!tr) return;
    const k = +tr.dataset.c;
    rCand.innerHTML = candHtml(k);                       // roll the list up to one line
    showRoot(cands[k].root);
  });
  function showRoot(text) {
    const root = C.resolveRoot(text);
    rDict.scrollTop = 0;
    if (!root) {
      rHead.textContent = text;
      rDict.innerHTML = `<p class="txt"><i>Akar kata "${esc(text)}" tidak ditemukan.</i></p>`;
      rOcc.innerHTML = "";
      occRows = [];
      rCount.textContent = "Ditemukan: 0";
      return;
    }
    const cat = C.getParticleCategory(root);
    rHead.textContent = cat ? cat.headword.split(" ")[0] : (root.startsWith("-") ? "-" : root);
    rDict.innerHTML = C.entriesHtml(C.dictEntries(root), root);
    occRows = C.occurrences(root);
    rCount.textContent = `Ditemukan: ${occRows.length}`;
    rOcc.innerHTML = occRows.map((w, i) => `<tr data-i="${i}"><td>${w.surah}:${w.ayah}:${w.pos}</td>` +
      `<td class="ar">${esc(w.ar)}</td><td>${esc(w.tr)}</td></tr>`).join("");
    rOcc.parentElement.parentElement.scrollTop = 0;
  }
  rOcc.addEventListener("click", e => {
    const tr = e.target.closest("tr[data-i]");
    if (tr) { const w = occRows[+tr.dataset.i]; openSurah(w.surah, w.ayah, true, w.id); }
  });
  rDict.addEventListener("click", e => {
    const a = e.target.closest("a.rl");
    if (a) { e.preventDefault(); openWord(+a.dataset.w); }
  });
  $("r-go").addEventListener("click", () => rootSearch());
  rIn.addEventListener("keydown", e => { if (e.key === "Enter") rootSearch(); });

  // ------------------------------------------------------------ word dialog (RootDialog)
  function showRootDialog(wid) {
    const w = C.word(wid);
    if (!w) return;
    const root = w.root;
    const cat = C.getParticleCategory(root);
    const keyLabel = cat ? cat.label : "Akar kata:";
    const keyVal = cat ? cat.arabic : (root && root.startsWith("-") ? "-" : (root || "(tidak ada)"));
    const head = `Kata ${w.surah}:${w.ayah}:${w.pos} &nbsp; <span class="ar" style="font-size:24pt">${esc(w.ar)}</span>` +
      ` &nbsp; <b>${esc(w.tr)}</b><br/>${esc(keyLabel)} <span class="ar" style="font-size:18pt">${esc(keyVal)}</span>`;
    let body;
    if (root) {
      const entries = C.dictEntries(root);
      body = C.entriesHtml(entries, root, true);
    } else body = `<p class="txt"><i>Kata ini tidak memiliki akar kata.</i></p>`;
    const buttons = [];
    if (root) buttons.push(["Buka di Kata Dasar", () => openRoot(root)]);
    buttons.push(["Tutup"]);
    openModal({title: "Kata dasar", head, body, buttons});
  }
  modal.querySelector(".dlg-body").addEventListener("click", e => {
    const a = e.target.closest("a.rl");
    if (a) { e.preventDefault(); closeModal(); openWord(+a.dataset.w); }
  });

  // ------------------------------------------------------------ navigation and actions
  function openSurah(s, a = 1, byWord = null, highlight = null) {
    if (byWord !== null) sWord.checked = byWord;
    showTab("surah");
    showSurah(s, a, highlight);
  }
  function openWord(wid) {
    const w = C.word(wid);
    if (w) openSurah(w.surah, w.ayah, true, wid);
  }
  function openRoot(root) {
    showTab("root");
    rootSearch(root);
  }
  async function copyAyah(s, a) {
    const ay = C.ayahs(s, [a], false)[0];
    const txt = `${ay.ar}(${arNum(a)})\r\n${ay.tr}\r\n(${C.surah(s).name} ${s}:${a})`;
    try {
      await navigator.clipboard.writeText(txt);
    } catch (e) {                                        // older browsers / blocked clipboard API
      const ta = document.createElement("textarea");
      ta.value = txt;
      document.body.appendChild(ta);
      ta.select();
      document.execCommand("copy");
      ta.remove();
    }
    status("Teks disalin ke clipboard");
  }
  $("about-btn").addEventListener("click", () => openModal({
    title: "Tentang", bodyClass: "msg", buttons: [["Tutup"]],
    body: "<p><b>Quick Qur'an Ref</b> (web)</p>" +
      "<p><b>Format Pilih Ayat</b>: <code>surat:ayat</code>, dipisah <code>;</code><br/>" +
      "contoh: <code>2:255</code> &nbsp; <code>3:1-5,7</code> &nbsp; <code>yasin:1-12;2:1-5</code><br/>" +
      "Nama surat boleh tidak persis (mis. <code>baqoroh</code>).</p>" +
      "<p>Klik kata (mode per kata) untuk melihat kata dasarnya.<br/>" +
      "Di Kata Dasar boleh mengetik kata Latin (mis. <code>ramadhan</code>, <code>sholat</code>); " +
      "pilih akar kata dari daftar kemungkinan.<br/>Alt+1…5 untuk berpindah tab.</p>" +
      "<p>Bookmark disimpan di browser ini saja; pakai Ekspor/Impor untuk memindahkannya.</p>" +
      `<p class="hint">Teks Arab dan terjemahan: Kemenag. Kamus: Kamus Al-Qur'an. Data: ${esc(D.built)}.</p>`,
  }));

  // ------------------------------------------------------------ start
  refreshBookmarks();
  showSurah(1);
  rootSearch();
  showTab("list");
  $("loading").hidden = true;
})();
