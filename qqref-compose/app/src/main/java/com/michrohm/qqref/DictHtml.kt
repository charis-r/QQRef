package com.michrohm.qqref

import android.content.Context
import android.content.Intent
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient

object DictHtml {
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
    private val INLINE_TR = Regex("""(</span>[ \t]*)((?:"[^"\n]+"|\u201c[^\u201d\n]+\u201d))""")

    private val VERSE_REF = Regex("\\[(\\d+)\\]\\s*:\\s*(\\d+)(?:\\s*-\\s*(\\d+))?")
    private val SPACES = Regex("(?<=\\s)(?=\\S)|(?<=\\S)(?=\\s)")
    private val MARKS = Regex("[\\u064B-\\u0650\\u0652-\\u0670\\u06D6-\\u06ED\\u0640]")
    private val HAMZA = mapOf('أ' to 'ا', 'إ' to 'ا', 'آ' to 'ا', 'ٱ' to 'ا', 'ء' to 'ا', 'ؤ' to 'ا',
        'ئ' to 'ا', 'ى' to 'ي', 'ی' to 'ي', 'ک' to 'ك', 'ة' to 'ه')

    private const val WORD_LINK = "qqref://w/"

    private val KINDS = listOf("quran" to QURAN_LINE, "hadith" to HADITH_LINE, "poem" to POEM_LINE)

    private fun esc(s: String?) =
        (s ?: "").replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun textHtml(line: String): String {
        var t = esc(line)
        t = INLINE_Q.replace(t) { "<span class=\"qin\">﴿${it.groupValues[1]}﴾</span>" }
        t = INLINE_H.replace(t) { "<span class=\"hin\">((${it.groupValues[1]}))</span>" }
        t = AR_RUN.replace(t) { "<span class=\"arin\">${it.value}</span>" }
        t = INLINE_TR.replace(t) { "${it.groupValues[1]}<i>${it.groupValues[2]}</i>" }
        t = QS_REF.replace(t) { "<span class=\"ref\">${it.value}</span>" }
        return FN_REF.replace(t) { "<sup>${it.value}</sup>" }
    }

    fun quoteKey(text: String): String {
        val sb = StringBuilder()
        for (ch0 in MARKS.replace(text, "")) {
            val ch = HAMZA[ch0] ?: ch0
            if (ch in 'ء'..'ي') sb.append(ch)
        }
        return sb.toString()
    }

    private fun linkQuote(ar: String, trText: String, root: String,
                          words: (Int, Int) -> List<AyahWord>): String {
        val cand = ArrayList<Pair<Int, AyahWord>>()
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

    fun handleWordLinks(wv: WebView, onWordClick: (surah: Int, ayah: Int, wordId: Int) -> Unit = { _, _, _ -> }) {
        wv.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                if (!url.startsWith(WORD_LINK)) return true
                val p = url.removePrefix(WORD_LINK).split("/")
                if (p.size == 3) {
                    onWordClick(p[0].toInt(), p[1].toInt(), p[2].toInt())
                }
                return true
            }
        }
    }

    private class Box(val kind: String) {
        val ar = ArrayList<String>()
        val tr = ArrayList<String>()
    }

    private fun markRootWords(ar: String, test: (String) -> Boolean): String =
        ar.split(SPACES).joinToString("") {
            if (test(quoteKey(it))) "<span class=\"rm\">${esc(it)}</span>" else esc(it)
        }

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
            if (s == "{") {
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
                    b.ar.add(text)
                } else {
                    flush()
                    box = Box(kind).also { it.ar.add(text) }
                }
                continue
            }

            val b = box
            if (b != null && (b.kind == "quran" || b.kind == "hadith") && s[0] in "“\"") {
                b.tr.add(s)
                continue
            }
            if (b != null && b.kind == "poem" && b.tr.isEmpty()) {
                if (s == "*" || ONLY_AR_PUNCT.replace(s, "").isEmpty()) {
                    if (s != "*") b.ar.add(s)
                    continue
                }
                if (!HAS_AR.containsMatchIn(s) && s.length < 400) {
                    b.tr.add(s)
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

    fun page(entries: List<DictEntry>, root: String?, withGlosses: Boolean = false,
             words: ((Int, Int) -> List<AyahWord>)? = null, rootTest: ((String) -> Boolean)? = null, isDark: Boolean = false): String {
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
                sb.append("<p dir=\"rtl\" class=\"headword\">${esc(e.headword)}</p>")
                sb.append("<p class=\"idtrans\">${esc(e.idTrans)}</p>")
                sb.append(bodyToHtml(e.body, linker))
            }
        }
        return wrap(sb.toString(), isDark)
    }

    data class ParticleCategory(
        val code: String,
        val label: String,
        val arabic: String,
        val headword: String,
        val grammarType: String,
        val explanation: String
    )

    fun getParticleCategory(code: String): ParticleCategory? = when (code.trim()) {
        "-1" -> ParticleCategory(
            code = "-1",
            label = "Seruan:",
            arabic = "أَيُّهَا / أَيَّتُهَا",
            headword = "Wahai / Hai (Seruan)",
            grammarType = "Kata Panggil / Seruan (Nida': أَيُّهَا / أَيَّتُهَا)",
            explanation = "Partikel tata bahasa seruan untuk memanggil atau menyeru seseorang / kelompok (contoh: أَيُّهَا = wahai, أَيَّتُهَا = wahai)."
        )
        "-2" -> ParticleCategory(
            code = "-2",
            label = "Kata Ganti:",
            arabic = "إِيَّاكَ / إِيَّاهُ",
            headword = "Hanya Kepada (Dia / Kamu / Kami)",
            grammarType = "Kata Ganti Objek Mandiri (Dhamir Munfasil: إِيَّاكَ / إِيَّاهُ)",
            explanation = "Kata ganti penegas objek khusus (contoh: إِيَّاكَ = hanya kepada-Mu, إِيَّاهُ = hanya kepada-Nya, إِيَّاكُمْ = hanya kepada kamu)."
        )
        "-3" -> ParticleCategory(
            code = "-3",
            label = "Kata Tanya:",
            arabic = "أَىُّ / بِأَىِّ",
            headword = "Manakah / Yang Mana / Apakah",
            grammarType = "Kata Tanya (Isim Istifham: أَىُّ / بِأَىِّ)",
            explanation = "Kata tanya atau kata penjelas pilihan (contoh: أَىُّ = yang manakah / siapakah, بِأَىِّ = dengan yang manakah)."
        )
        "-6" -> ParticleCategory(
            code = "-6",
            label = "Pembuka Surah:",
            arabic = "الٓمٓ",
            headword = "Alif Lam Mim (Huruf Pembuka Surah)",
            grammarType = "Huruf Terpotong / Pembuka Surah (Fawatih as-Suwar: الٓمٓ)",
            explanation = "Huruf-huruf terpotong di awal sebagian surah Al-Qur'an (Mutashabihat) yang rahasia maknanya diserahkan kepada Allah SWT."
        )
        "-7" -> ParticleCategory(
            code = "-7",
            label = "Seruan:",
            arabic = "يَٰٓأَيُّهَا",
            headword = "Wahai / Hai Orang-Orang Yang...",
            grammarType = "Kata Seruan Kombinasi (Harf Nida' Ya + Ayyuha: يَٰٓأَيُّهَا)",
            explanation = "Kombinasi partikel seruan Ya + Ayyuha untuk panggilan kehormatan/perhatian (contoh: يَٰٓأَيُّهَا = Wahai orang-orang yang...)."
        )
        else -> null
    }

    /** Full continuous HTML page for ALL dictionary entries in Reading Mode. */
    fun fullPage(entries: List<DictEntry>, isDark: Boolean = false): String {
        val sb = StringBuilder()
        var lastRoot = ""
        entries.forEachIndexed { n, e ->
            if (e.root.isNotBlank() && e.root != lastRoot) {
                if (n > 0) sb.append("<hr class=\"root-hr\"/>")
                sb.append("<div class=\"root-header\"><span class=\"root-badge\">Akar: ${esc(e.root)}</span></div>")
                lastRoot = e.root
            } else if (n > 0) {
                sb.append("<hr/>")
            }
            sb.append("<div id=\"entry-$n\" class=\"entry-section\">")
            sb.append("<p dir=\"rtl\" class=\"headword\">${esc(e.headword)}</p>")
            sb.append("<p class=\"idtrans\">${esc(e.idTrans)}</p>")
            sb.append(bodyToHtml(e.body, null))
            sb.append("</div>")
        }
        return wrap(sb.toString(), isDark)
    }

    fun particlePage(cat: ParticleCategory, isDark: Boolean = false): String {
        val sb = StringBuilder()
        sb.append("<p class=\"headword\" style=\"text-align:left; font-family:sans-serif; font-size:20px;\">${esc(cat.headword)}</p>")
        sb.append("<p class=\"idtrans\">${esc(cat.grammarType)}</p>")
        sb.append("<p class=\"txt\">${esc(cat.explanation)}</p>")
        return wrap(sb.toString(), isDark)
    }

    fun oldMeaningPage(root: String, oldHtml: String, withGlosses: Boolean = false, isDark: Boolean = false): String {
        val sb = StringBuilder()
        if (!withGlosses) {
            sb.append("<p class=\"src\">Belum ada entri kamus untuk akar <b>${esc(root)}</b>. ")
                .append("Arti umum (data lama):</p>")
        }
        sb.append("<div class=\"txt\">$oldHtml</div>")
        return wrap(sb.toString(), isDark)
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

    fun morphologyBoxHtml(segments: List<MorphSegment>, isDark: Boolean): String {
        if (segments.isEmpty()) return ""
        val posColors = if (isDark) {
            mapOf("N" to "#4caf75", "V" to "#d6a54a", "P" to "#a58ad6")
        } else {
            mapOf("N" to "#3c8d5a", "V" to "#c8952e", "P" to "#8a6cbf")
        }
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

    fun prependMorphology(html: String, segments: List<MorphSegment>, isDark: Boolean): String {
        val box = morphologyBoxHtml(segments, isDark)
        if (box.isEmpty()) return html
        if (html.isBlank()) return wrap(box, isDark)
        val marker = "<body>"
        val idx = html.indexOf(marker)
        return if (idx != -1) {
            html.substring(0, idx + marker.length) + box + html.substring(idx + marker.length)
        } else {
            wrap(box + html, isDark)
        }
    }

    fun notFoundPage(text: String, isDark: Boolean = false): String =
        wrap("<p class=\"txt\"><i>Akar kata \"${esc(text)}\" tidak ditemukan.</i></p>", isDark)

    private fun wrap(body: String, isDark: Boolean): String {
        val css = if (isDark) CSS_DARK else CSS_LIGHT
        return "<!DOCTYPE html><html><head><meta charset=\"utf-8\">" +
            "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">" +
            "<style>$css</style></head><body>$body</body></html>"
    }

    const val BASE_URL = "file:///android_res/"

    private val CSS_LIGHT = """
        @font-face { font-family: 'LPMQ'; src: url('font/lpmq.ttf'); }
        html { scroll-behavior: smooth; }
        .entry-section { scroll-margin-top: 8px; }
        div.root-header { margin: 12px 0 6px 0; text-align: center; }
        span.root-badge { background: #3c8d5a; color: #ffffff !important; padding: 3px 10px; border-radius: 12px; font-weight: bold; font-size: 13px; }
        hr.root-hr { border: 0; border-top: 2px solid #3c8d5a; margin: 16px 0; }
        body { color: #193022 !important; background: #ffffff !important; font-family: sans-serif; font-size: 15px; margin: 8px; line-height: 1.5; }
        hr { border: 0; border-top: 1px solid rgba(0, 0, 0, 0.15); }
        p, div, span, body { color: #193022 !important; }
        p { margin: 4px 0; }
        p.fn { font-size: 13px; opacity: 0.9; }
        p.src { font-size: 13px; font-style: italic; opacity: 0.8; }
        p.headword { font-family: 'LPMQ', serif; font-size: 30px; text-align: right; margin: 0; color: #3c8d5a !important; }
        p.idtrans { font-weight: bold; font-size: 17px; margin-top: 0; color: #193022 !important; }
        div.box { margin: 8px 0; padding: 8px 10px; border-left: 4px solid; border-radius: 0 8px 8px 0; }
        div.quran { border-color: #3c8d5a; background: #e3f2e7; }
        div.hadith { border-color: #c8952e; background: #faefd6; }
        div.poem { border-color: #8a6cbf; background: #ece5f6; text-align: center; }
        p.boxlabel { font-size: 12px; font-weight: bold; margin: 0 0 4px 0; opacity: 0.9; color: #193022 !important; }
        p.arquran, p.arhadith, p.arpoem { font-family: 'LPMQ', serif; font-size: 22px; text-align: right; line-height: 1.9; color: #193022 !important; }
        div.poem p.arpoem { text-align: center; }
        p.trbox, p.trpoem { font-style: italic; color: #193022 !important; }
        span.ref { font-size: 13px; font-weight: bold; color: #193022 !important; }
        span.arin, span.qin, span.hin { font-family: 'LPMQ', serif; font-size: 19px; }
        span.qin { background: #e3f2e7; padding: 0 3px; border-radius: 4px; }
        span.hin { background: #faefd6; padding: 0 3px; border-radius: 4px; }
        a.rw { color: #c00000 !important; text-decoration: none; font-weight: bold; }
        span.rm { color: #c00000 !important; font-weight: bold; }
    """.trimIndent()

    private val CSS_DARK = """
        @font-face { font-family: 'LPMQ'; src: url('font/lpmq.ttf'); }
        html { scroll-behavior: smooth; }
        .entry-section { scroll-margin-top: 8px; }
        div.root-header { margin: 12px 0 6px 0; text-align: center; }
        span.root-badge { background: #4caf75; color: #ffffff !important; padding: 3px 10px; border-radius: 12px; font-weight: bold; font-size: 13px; }
        hr.root-hr { border: 0; border-top: 2px solid #4caf75; margin: 16px 0; }
        body { color: #ffffff !important; background: #000000 !important; font-family: sans-serif; font-size: 15px; margin: 8px; line-height: 1.5; }
        hr { border: 0; border-top: 1px solid rgba(255, 255, 255, 0.2); }
        p, div, span, body { color: #ffffff !important; }
        p { margin: 4px 0; }
        p.fn { font-size: 13px; opacity: 0.9; }
        p.src { font-size: 13px; font-style: italic; opacity: 0.8; }
        p.headword { font-family: 'LPMQ', serif; font-size: 30px; text-align: right; margin: 0; color: #4caf75 !important; }
        p.idtrans { font-weight: bold; font-size: 17px; margin-top: 0; color: #ffffff !important; }
        div.box { margin: 8px 0; padding: 8px 10px; border-left: 4px solid; border-radius: 0 8px 8px 0; }
        div.quran { border-color: #4caf75; background: #1d3527; }
        div.hadith { border-color: #d6a54a; background: #3a2f1a; }
        div.poem { border-color: #a58ad6; background: #2c2540; text-align: center; }
        p.boxlabel { font-size: 12px; font-weight: bold; margin: 0 0 4px 0; opacity: 0.9; color: #ffffff !important; }
        p.arquran, p.arhadith, p.arpoem { font-family: 'LPMQ', serif; font-size: 22px; text-align: right; line-height: 1.9; color: #ffffff !important; }
        div.poem p.arpoem { text-align: center; }
        p.trbox, p.trpoem { font-style: italic; color: #ffffff !important; }
        span.ref { font-size: 13px; font-weight: bold; color: #ffffff !important; }
        span.arin, span.qin, span.hin { font-family: 'LPMQ', serif; font-size: 19px; }
        span.qin { background: #1d3527; padding: 0 3px; border-radius: 4px; }
        span.hin { background: #3a2f1a; padding: 0 3px; border-radius: 4px; }
        a.rw { color: #ff6b6b !important; text-decoration: none; font-weight: bold; }
        span.rm { color: #ff6b6b !important; font-weight: bold; }
    """.trimIndent()
}
