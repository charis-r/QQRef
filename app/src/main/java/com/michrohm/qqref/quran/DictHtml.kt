package com.michrohm.qqref.quran

import android.content.Context
import android.content.Intent
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient

/** One word of an ayah, for linking dictionary quotes: spelling keys (Madinah + Kemenag) and root. */
data class AyahWord(val id: Int, val keys: Set<String>, val root: String?)

/** One row of the `dict` table (built from KamusAlQuran.txt by tools/build_dict.py). */
data class DictEntry(val headword: String, val idTrans: String, val body: String, val root: String = "")

/**
 * Turns `dict` entries into an HTML page for a WebView.
 *
 * Port of `body_to_html` / `entries_html` / `dict_css` in qqref.py, so the Android app shows
 * the dictionary the same way as the desktop app. Markup in `dict.body`:
 *   {…}     Qur'an verse        ((…))  hadith        <…>  poem (syair)
 *   "…"     translation line right after a verse / hadith
 *   12 text footnote line        (QS. …) reference
 */
object DictHtml {
    // Regex escapes (not literal chars): U+FEFF would otherwise be an invisible byte-order mark.
    private const val AR_CHARS =
        "\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF\\uFB50-\\uFDFF\\uFE70-\\uFEFF"
    private val AR_RUN = Regex("[$AR_CHARS]+(?:[\\s\\u200C\\u200D،؛\\-–]+[$AR_CHARS]+)*")
    private val HAS_AR = Regex("[$AR_CHARS]")
    private val ONLY_AR_PUNCT = Regex("[$AR_CHARS\\s*.,]")

    private val QURAN_LINE = Regex("^\\{(.*)\\}[\\s.,;:]*$")
    private val HADITH_LINE = Regex("^\\(\\((.*)\\)\\)[\\s.,;:]*$")
    private val POEM_LINE = Regex("^<(.*)>[\\s.,;:]*$")
    private val FOOTNOTE = Regex("^(\\d{1,3})\\s+(?=[A-Za-z‘'“\"(])")
    private val QS_REF = Regex("(\\(QS\\.[^)]*\\)?)")
    private val FN_REF = Regex("(?<=[”\".,;:)a-z])(\\d{1,2})(?=[\\s,.;:]|$)")
    private val INLINE_Q = Regex("\\{([^{}]+)\\}")
    private val INLINE_H = Regex("\\(\\(([^()]+)\\)\\)")

    private val VERSE_REF = Regex("\\[(\\d+)\\]\\s*:\\s*(\\d+)(?:\\s*-\\s*(\\d+))?")
    private val SPACES = Regex("(?<=\\s)(?=\\S)|(?<=\\S)(?=\\s)")
    // Same as qqref.py _MARKS / _HAMZA
    private val MARKS = Regex("[\\u064B-\\u0650\\u0652-\\u0670\\u06D6-\\u06ED\\u0640]")
    private val HAMZA = mapOf('أ' to 'ا', 'إ' to 'ا', 'آ' to 'ا', 'ٱ' to 'ا', 'ء' to 'ا', 'ؤ' to 'ا',
        'ئ' to 'ا', 'ى' to 'ي', 'ی' to 'ي', 'ک' to 'ك', 'ة' to 'ه')

    /** Link scheme for the red root words: qqref://w/<surah>/<ayah>/<wordId>. */
    private const val WORD_LINK = "qqref://w/"

    private val KINDS = listOf("quran" to QURAN_LINE, "hadith" to HADITH_LINE, "poem" to POEM_LINE)

    private fun esc(s: String?) =
        (s ?: "").replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun textHtml(line: String): String {
        var t = esc(line)
        t = INLINE_Q.replace(t) { "<span class=\"qin\">﴿${it.groupValues[1]}﴾</span>" }
        t = INLINE_H.replace(t) { "<span class=\"hin\">((${it.groupValues[1]}))</span>" }
        t = AR_RUN.replace(t) { "<span class=\"arin\">${it.value}</span>" }
        t = QS_REF.replace(t) { "<span class=\"ref\">${it.value}</span>" }
        return FN_REF.replace(t) { "<sup>${it.value}</sup>" }
    }

    /**
     * Letters only, for matching dict quotes to verse words: no vowel marks, hamza forms -> ا,
     * shadda ignored, ة = ه. Port of qqref.py `quote_key`; **change both together**.
     */
    fun quoteKey(text: String): String {
        val sb = StringBuilder()
        for (ch0 in MARKS.replace(text, "")) {
            val ch = HAMZA[ch0] ?: ch0
            if (ch in 'ء'..'ي') sb.append(ch)
        }
        return sb.toString()
    }

    /**
     * Escaped Arabic quote with the words of [root] turned into red links. The verse comes from
     * the reference(s) [s]:a or [s]:a-b in [trText]; quote words are matched in order to that
     * verse's words. Port of qqref.py `link_quote`; **change both together**.
     */
    private fun linkQuote(ar: String, trText: String, root: String,
                          words: (Int, Int) -> List<AyahWord>): String {
        val cand = ArrayList<Pair<Int, AyahWord>>()              // (surah, word); ayah is per word below
        val cAyah = ArrayList<Int>()
        for (m in VERSE_REF.findAll(trText)) {
            val s = m.groupValues[1].toInt()
            val a = m.groupValues[2].toInt()
            val a2 = minOf(m.groupValues[3].toIntOrNull() ?: a, a + 20)
            for (x in a..a2) for (w in words(s, x)) { cand.add(s to w); cAyah.add(x) }
        }
        if (cand.isEmpty()) return esc(ar)
        val sb = StringBuilder()
        var nxt = 0
        for (piece in ar.split(SPACES)) {
            val k = quoteKey(piece)
            var hit = -1
            if (k.isNotEmpty()) {
                for (i in (nxt until cand.size) + (0 until nxt)) {
                    if (k in cand[i].second.keys) { hit = i; break }
                }
            }
            if (hit < 0) { sb.append(esc(piece)); continue }
            nxt = hit + 1
            val (s, w) = cand[hit]
            if (w.root == root) {
                sb.append("<a class=\"rw\" href=\"$WORD_LINK$s/${cAyah[hit]}/${w.id}\">${esc(piece)}</a>")
            } else {
                sb.append(esc(piece))
            }
        }
        return sb.toString()
    }

    /**
     * Makes taps on the red root words open the ayah in per-kata mode with the word marked
     * (QuranActivity, extra qry = "s:a:wordId", the same path as the Kata Dasar word list).
     * Without a WebViewClient a WebView hands every tapped link to the system browser.
     * [beforeOpen] runs first, e.g. to close the word dialog.
     */
    fun handleWordLinks(wv: WebView, context: Context, beforeOpen: () -> Unit = {}) {
        wv.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                if (!url.startsWith(WORD_LINK)) return true      // nothing else in the page is a link
                val p = url.removePrefix(WORD_LINK).split("/")
                if (p.size == 3) {
                    beforeOpen()
                    context.startActivity(Intent(context, com.michrohm.qqref.quran.QuranActivity::class.java)
                        .putExtra("qry", "${p[0]}:${p[1]}:${p[2]}"))
                }
                return true
            }
        }
    }

    /** A quote being collected: Arabic lines, then their translation lines. */
    private class Box(val kind: String) {
        val ar = ArrayList<String>()
        val tr = ArrayList<String>()
    }

    /** Escaped Arabic line with the words that pass [test] coloured (not links). */
    private fun markRootWords(ar: String, test: (String) -> Boolean): String =
        ar.split(SPACES).joinToString("") {
            if (test(quoteKey(it))) "<span class=\"rm\">${esc(it)}</span>" else esc(it)
        }

    /** Arabic line of a quote -> HTML: (kind, Arabic, translation text). */
    private fun interface Linker { fun html(kind: String, ar: String, tr: String): String }

    private fun boxHtml(b: Box, linker: Linker?): String {
        val label = when (b.kind) { "quran" -> "Al-Qur'an"; "hadith" -> "Hadits"; else -> "Syair" }
        val poem = b.kind == "poem"
        val sb = StringBuilder("<div class=\"box ${b.kind}\"><p class=\"boxlabel\">$label</p>")
        val trText = b.tr.joinToString(" ")
        for (a in b.ar) {
            val ar = linker?.html(b.kind, a, trText) ?: esc(a)
            sb.append("<p dir=\"rtl\" class=\"ar${b.kind}\">$ar</p>")
        }
        for (t in b.tr) sb.append("<p class=\"${if (poem) "trpoem" else "trbox"}\">${textHtml(t)}</p>")
        return sb.append("</div>").toString()
    }

    private fun bodyToHtml(body: String?, linker: Linker?): String {
        val lines = (body ?: "").split("\n").map { it.trim() }
        val out = ArrayList<String>()
        var box: Box? = null
        fun flush() {
            box?.let { out.add(boxHtml(it, linker)) }
            box = null
        }

        var i = 0
        while (i < lines.size) {
            var s = lines[i++]
            if (s.isEmpty()) continue
            if (s == "{") {                                   // verse split over several lines
                val buf = ArrayList<String>()
                while (i < lines.size && !lines[i].endsWith("}")) buf.add(lines[i++])
                if (i < lines.size) buf.add(lines[i++].trimEnd('}'))
                s = "{" + buf.joinToString(" ") + "}"
            }

            val hit = KINDS.firstNotNullOfOrNull { (kind, pat) ->
                pat.find(s)?.let { kind to it.groupValues[1] }
            }
            if (hit != null) {
                val (kind, text) = hit
                val b = box
                if (b != null && b.kind == kind && b.tr.isEmpty()) {
                    b.ar.add(text)                            // consecutive Arabic lines of one quote
                } else {
                    flush()
                    box = Box(kind).also { it.ar.add(text) }
                }
                continue
            }

            val b = box
            if (b != null && (b.kind == "quran" || b.kind == "hadith") && s[0] in "“\"") {
                b.tr.add(s)                                   // translation of the verse / hadith
                continue
            }
            if (b != null && b.kind == "poem" && b.tr.isEmpty()) {
                if (s == "*" || ONLY_AR_PUNCT.replace(s, "").isEmpty()) {
                    if (s != "*") b.ar.add(s)                 // poem continues without <> markers
                    continue
                }
                if (!HAS_AR.containsMatchIn(s) && s.length < 400) {
                    b.tr.add(s)                               // poem translation
                    continue
                }
            }
            flush()
            val m = FOOTNOTE.find(s)
            if (m != null) {
                out.add("<p class=\"fn\"><sup>${m.groupValues[1]}</sup> ${textHtml(s.substring(m.range.last + 1))}</p>")
            } else {
                out.add("<p class=\"txt\">${textHtml(s)}</p>")
            }
        }
        flush()
        return out.joinToString("\n")
    }

    /**
     * Full HTML page for the entries of [root]. [withGlosses]: one-line summary on top (word dialog).
     * [words]: lookup of an ayah's words; when given, words of [root] in Qur'an quotes become links.
     * [rootTest]: RootWords.test for [root]; when given, its words in hadith and poems turn red.
     */
    fun page(entries: List<DictEntry>, root: String?, withGlosses: Boolean = false,
             words: ((Int, Int) -> List<AyahWord>)? = null, rootTest: ((String) -> Boolean)? = null): String {
        val linker: Linker? = if (root.isNullOrBlank()) null else Linker { kind, ar, tr ->
            when {
                kind == "quran" && words != null -> linkQuote(ar, tr, root, words)
                kind != "quran" && rootTest != null -> markRootWords(ar, rootTest)
                else -> esc(ar)
            }
        }
        val sb = StringBuilder()
        if (entries.isEmpty()) {
            val msg = if (!root.isNullOrBlank()) "Belum ada entri kamus untuk akar <b>${esc(root)}</b>."
            else "Belum ada entri kamus."
            sb.append("<p class=\"txt\"><i>$msg</i></p>")
        } else {
            if (withGlosses && entries.size > 1) {
                sb.append("<p class=\"idtrans\">")
                    .append(entries.joinToString(" · ") { esc(it.idTrans) })
                    .append("</p><hr/>")
            }
            entries.forEachIndexed { n, e ->
                if (n > 0) sb.append("<hr/>")
                sb.append("<div id=\"headword-$n\" class=\"entry-section\">")
                sb.append("<p dir=\"rtl\" class=\"headword\">${esc(e.headword)}</p>")
                sb.append("<p class=\"idtrans\">${esc(e.idTrans)}</p>")
                sb.append(bodyToHtml(e.body, linker))
                sb.append("</div>")
            }
        }
        return wrap(sb.toString())
    }

    /** Full continuous HTML page for ALL dictionary entries in reading mode. */
    fun fullPage(entries: List<DictEntry>): String {
        val sb = StringBuilder()
        var lastRoot = ""
        entries.forEachIndexed { n, e ->
            val displayRoot = if (e.root.startsWith("-")) "-" else e.root
            if (displayRoot.isNotBlank() && displayRoot != lastRoot) {
                if (n > 0) sb.append("<hr class=\"root-hr\"/>")
                val rootLabel = if (e.root.startsWith("-")) "Tata Bahasa" else "Akar: ${esc(displayRoot)}"
                sb.append("<div class=\"root-header\"><span class=\"root-badge\">$rootLabel</span></div>")
                lastRoot = displayRoot
            } else if (n > 0) {
                sb.append("<hr/>")
            }
            sb.append("<div id=\"entry-$n\" class=\"entry-section\">")
            sb.append("<p dir=\"rtl\" class=\"headword\">${esc(e.headword)}</p>")
            sb.append("<p class=\"idtrans\">${esc(e.idTrans)}</p>")
            sb.append(bodyToHtml(e.body, null))
            sb.append("</div>")
        }
        return wrap(sb.toString())
    }

    data class ParticleCategory(
        val code: String,
        val headword: String,
        val grammarType: String,
        val explanation: String
    )

    fun getParticleCategory(code: String): ParticleCategory? = when (code.trim()) {
        "-1" -> ParticleCategory(
            code = "-1",
            headword = "Wahai / Hai (Seruan)",
            grammarType = "Kata Panggil / Seruan (Nida': أَيُّهَا / أَيَّتُهَا)",
            explanation = "Partikel tata bahasa seruan untuk memanggil atau menyeru seseorang / kelompok (contoh: أَيُّهَا = wahai, أَيَّتُهَا = wahai)."
        )
        "-2" -> ParticleCategory(
            code = "-2",
            headword = "Hanya Kepada (Dia / Kamu / Kami)",
            grammarType = "Kata Ganti Objek Mandiri (Dhamir Munfasil: إِيَّاكَ / إِيَّاهُ)",
            explanation = "Kata ganti penegas objek khusus (contoh: إِيَّاكَ = hanya kepada-Mu, إِيَّاهُ = hanya kepada-Nya, إِيَّاكُمْ = hanya kepada kamu)."
        )
        "-3" -> ParticleCategory(
            code = "-3",
            headword = "Manakah / Yang Mana / Apakah",
            grammarType = "Kata Tanya (Isim Istifham: أَىُّ / بِأَىِّ)",
            explanation = "Kata tanya atau kata penjelas pilihan (contoh: أَىُّ = yang manakah / siapakah, بِأَىِّ = dengan yang manakah)."
        )
        "-6" -> ParticleCategory(
            code = "-6",
            headword = "Alif Lam Mim (Huruf Pembuka Surah)",
            grammarType = "Huruf Terpotong / Pembuka Surah (Fawatih as-Suwar: الٓمٓ)",
            explanation = "Huruf-huruf terpotong di awal sebagian surah Al-Qur'an (Mutashabihat) yang rahasia maknanya diserahkan kepada Allah SWT."
        )
        "-7" -> ParticleCategory(
            code = "-7",
            headword = "Wahai / Hai Orang-Orang Yang...",
            grammarType = "Kata Seruan Kombinasi (Harf Nida' Ya + Ayyuha: يَٰٓأَيُّهَا)",
            explanation = "Kombinasi partikel seruan Ya + Ayyuha untuk panggilan kehormatan/perhatian (contoh: يَٰٓأَيُّهَا = Wahai orang-orang yang...)."
        )
        else -> null
    }

    fun particlePage(cat: ParticleCategory): String {
        val sb = StringBuilder()
        sb.append("<div class=\"entry-section\">")
        sb.append("<p class=\"headword\">${esc(cat.headword)}</p>")
        sb.append("<p class=\"idtrans\">${esc(cat.grammarType)}</p>")
        sb.append("<p class=\"txt\">${esc(cat.explanation)}</p>")
        sb.append("</div>")
        return wrap(sb.toString())
    }

    private val MORPH_POS = mapOf("N" to "Isim", "V" to "Fi'il", "P" to "Harf")
    private val MORPH_WAZAN = mapOf(
        "1" to "Wazan I (فَعَلَ)", "2" to "Wazan II (فَعَّلَ)", "3" to "Wazan III (فَاعَلَ)",
        "4" to "Wazan IV (أَفْعَلَ)", "5" to "Wazan V (تَفَعَّلَ)", "6" to "Wazan VI (تَفَاعَلَ)",
        "7" to "Wazan VII (انْفَعَلَ)", "8" to "Wazan VIII (افْتَعَلَ)", "9" to "Wazan IX (افْعَلَّ)",
        "10" to "Wazan X (اسْتَفْعَلَ)", "11" to "Wazan XI", "12" to "Wazan XII"
    )
    private val MORPH_TAGS = mapOf(
        "PREF" to "Awalan", "SUFF" to "Akhiran",
        "PERF" to "Fi'il Madhi", "IMPF" to "Fi'il Mudhari'", "IMPV" to "Fi'il Amr",
        "PASS" to "Majhul (Pasif)", "ACT_PCPL" to "Isim Fa'il", "PASS_PCPL" to "Isim Maf'ul",
        "NOM" to "Marfu'", "ACC" to "Manshub", "GEN" to "Majrur", "INDEF" to "Nakirah",
        "PN" to "Isim 'Alam (Nama)", "PRON" to "Dhamir", "REL" to "Isim Maushul",
        "DEM" to "Isim Isyarah", "ADJ" to "Sifat", "DET" to "Al-Ta'rif (ال)",
        "CONJ" to "Huruf 'Athaf", "NEG" to "Nafi", "INTG" to "Istifham",
        "COND" to "Syarth", "EMPH" to "Taukid", "VOC" to "Nida'", "REM" to "Isti'naf",
        "RES" to "Hashr", "CERT" to "Tahqiq", "FUT" to "Istiqbal", "PRO" to "Nahi",
        "T" to "Zharaf Zaman", "LOC" to "Zharaf Makan", "P" to "Harf Jar",
        "M" to "Muzakkar", "F" to "Muannats", "MS" to "Mufrad Muzakkar", "FS" to "Mufrad Muannats",
        "MD" to "Mutsanna Muzakkar", "FD" to "Mutsanna Muannats", "MP" to "Jama' Muzakkar", "FP" to "Jama' Muannats",
        "1S" to "Orang ke-1 Tunggal", "1P" to "Orang ke-1 Jamak",
        "2MS" to "Orang ke-2 Tunggal Muzakkar", "2FS" to "Orang ke-2 Tunggal Muannats",
        "2D" to "Orang ke-2 Mutsanna", "2MP" to "Orang ke-2 Jamak Muzakkar", "2FP" to "Orang ke-2 Jamak Muannats",
        "3MS" to "Orang ke-3 Tunggal Muzakkar", "3FS" to "Orang ke-3 Tunggal Muannats",
        "3MD" to "Orang ke-3 Mutsanna Muzakkar", "3FD" to "Orang ke-3 Mutsanna Muannats", "3D" to "Orang ke-3 Mutsanna",
        "3MP" to "Orang ke-3 Jamak Muzakkar", "3FP" to "Orang ke-3 Jamak Muannats"
    )
    private val MORPH_MOOD = mapOf("IND" to "Marfu'", "SUBJ" to "Manshub", "JUS" to "Majzum")

    private fun describeMorphFeatures(pos: String, features: String): String {
        val labels = ArrayList<String>()
        var lemma: String? = null
        for (tok in features.split("|")) {
            if (tok.isEmpty() || tok.startsWith("ROOT:") || tok.startsWith("FAM")) continue
            when {
                tok.startsWith("LEM:") -> lemma = tok.substring(4)
                tok.startsWith("VF:") -> {
                    val v = tok.substring(3)
                    labels.add(MORPH_WAZAN[v] ?: "Wazan $v")
                }
                tok.startsWith("MOOD:") -> MORPH_MOOD[tok.substring(5)]?.let { labels.add(it) }
                MORPH_TAGS.containsKey(tok) -> {
                    if (tok == "P" && pos != "P") continue
                    labels.add(MORPH_TAGS[tok]!!)
                }
            }
        }
        if (!lemma.isNullOrEmpty()) {
            labels.add("Lema: <span class=\"arin\">${esc(lemma)}</span>")
        }
        return labels.joinToString(" · ")
    }

    fun morphologyBoxHtml(segments: List<MorphSegment>): String {
        if (segments.isEmpty()) return ""
        val posColors = mapOf("N" to "#3c8d5a", "V" to "#c8952e", "P" to "#8a6cbf")
        val sb = StringBuilder()
        sb.append("<div class=\"box quran\"><p class=\"boxlabel\">Analisis Kata (Sharaf &amp; Nahwu)</p>")
        sb.append("<table style=\"width:100%; border-collapse:collapse;\">")
        for (s in segments) {
            val posLabel = MORPH_POS[s.pos] ?: s.pos
            val color = posColors[s.pos] ?: "#3c8d5a"
            val desc = describeMorphFeatures(s.pos, s.features)
            sb.append("<tr>")
            sb.append("<td dir=\"rtl\" style=\"text-align:right; white-space:nowrap; padding:2px 6px 2px 0; font-family:'LPMQ',serif; font-size:20px; color:$color !important;\">${esc(s.form)}</td>")
            sb.append("<td style=\"white-space:nowrap; padding:2px 6px;\"><span style=\"background:$color; color:#ffffff !important; padding:1px 6px; border-radius:4px; font-size:11px; font-weight:bold;\">${esc(posLabel)}</span></td>")
            sb.append("<td style=\"padding:2px 0; font-size:13px;\">$desc</td>")
            sb.append("</tr>")
        }
        sb.append("</table></div>")
        return sb.toString()
    }

    fun prependMorphology(html: String, segments: List<MorphSegment>): String {
        val box = morphologyBoxHtml(segments)
        if (box.isEmpty()) return html
        if (html.isBlank()) return wrap(box)
        val marker = "<body>"
        val idx = html.indexOf(marker)
        return if (idx != -1) {
            html.substring(0, idx + marker.length) + box + html.substring(idx + marker.length)
        } else {
            wrap(box + html)
        }
    }

    /**
     * Fallback page: no `dict` entry, so show the old quranRoots general meaning.
     * [oldHtml] is inserted as HTML on purpose: the old app loaded it the same way.
     */
    fun oldMeaningPage(root: String, oldHtml: String, withGlosses: Boolean = false): String {
        val sb = StringBuilder()
        if (!withGlosses) {
            sb.append("<p class=\"src\">Belum ada entri kamus untuk akar <b>${esc(root)}</b>. ")
                .append("Arti umum (data lama):</p>")
        }
        sb.append("<div class=\"txt\">$oldHtml</div>")
        return wrap(sb.toString())
    }

    /** Page shown when the typed text matches no root and no dictionary headword. */
    fun notFoundPage(text: String): String =
        wrap("<p class=\"txt\"><i>Akar kata \"${esc(text)}\" tidak ditemukan.</i></p>")

    private fun wrap(body: String): String {
        return "<!DOCTYPE html><html><head><meta charset=\"utf-8\">" +
            "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">" +
            "<meta name=\"color-scheme\" content=\"light dark\">" +
            "<style>$CSS</style></head><body>$body</body></html>"
    }

    /**
     * Base URL for WebView.loadDataWithBaseURL, so `url(font/lpmq.ttf)` below resolves to the
     * app's res/font/lpmq.ttf. If the font cannot be loaded the WebView falls back to serif.
     */
    const val BASE_URL = "file:///android_res/"

    // Colours as in qqref.py THEMES. The `color-scheme` meta + media query lets the WebView use
    // these dark colours itself instead of guessing them with algorithmic darkening.
    private val CSS = """
        @font-face { font-family: 'LPMQ'; src: url('font/lpmq.ttf'); }
        :root { --text:#000; --bg:#fff; --qbar:#3c8d5a; --qbg:#e3f2e7; --hbar:#c8952e; --hbg:#faefd6;
                --pbar:#8a6cbf; --pbg:#ece5f6; --rlink:#c00000; }
        @media (prefers-color-scheme: dark) {
          :root { --text:#fff; --bg:#121212; --qbar:#4caf75; --qbg:#1d3527; --hbar:#d6a54a; --hbg:#3a2f1a;
                  --pbar:#a58ad6; --pbg:#2c2540; --rlink:#ff6b6b; }
        }
        html { scroll-behavior: smooth; }
        .entry-section { scroll-margin-top: 8px; }
        div.root-header { margin: 12px 0 6px 0; text-align: center; }
        span.root-badge { background: var(--qbar); color: #fff; padding: 3px 10px; border-radius: 12px; font-weight: bold; font-size: 13px; }
        hr.root-hr { border: 0; border-top: 2px solid var(--qbar); margin: 16px 0; }
        body { color:var(--text); background:var(--bg); font-family:sans-serif; font-size:15px;
               margin:4px; line-height:1.4; }
        hr { border:0; border-top:1px solid #8884; }
        p { margin:3px 0; }
        p.fn { font-size:13px; }
        p.src { font-size:13px; font-style:italic; opacity:0.7; }
        p.headword { font-family:'LPMQ', serif; font-size:30px; text-align:right; margin:0; }
        p.idtrans { font-weight:bold; font-size:17px; margin-top:0; }
        div.box { margin:6px 0; padding:6px 10px; border-left:4px solid; }
        div.quran { border-color:var(--qbar); background:var(--qbg); }
        div.hadith { border-color:var(--hbar); background:var(--hbg); }
        div.poem { border-color:var(--pbar); background:var(--pbg); text-align:center; }
        p.boxlabel { font-size:12px; font-weight:bold; margin:0; }
        p.arquran, p.arhadith, p.arpoem { font-family:'LPMQ', serif; font-size:22px; text-align:right;
               line-height:1.9; }
        div.poem p.arpoem { text-align:center; }
        p.trbox, p.trpoem { font-style:italic; }
        span.ref { font-size:13px; font-weight:bold; }
        span.arin, span.qin, span.hin { font-family:'LPMQ', serif; font-size:19px; }
        span.qin { background:var(--qbg); }
        a.rw { color:var(--rlink); text-decoration:none; }
        span.rm { color:var(--rlink); }
        span.hin { background:var(--hbg); }
    """.trimIndent()
}
