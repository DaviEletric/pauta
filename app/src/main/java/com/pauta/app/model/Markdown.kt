package com.pauta.app.model

/** Converte texto em Markdown (colado ou digitado) em blocos formatados — mesma regra do app de PC. */
object Markdown {

    private val inlineRe = Regex(
        "(`[^`\\n]+`)|(\\$\\$[^$\\n]+\\$\\$)|(\\$[^\\s$][^$\\n]*?\\$)|(\\*\\*[^*\\n]+\\*\\*)|(__[^_\\n]+__)|(~~[^~\\n]+~~)|(==[^=\\n]+==)|" +
            "(\\*[^*\\s][^*\\n]*?\\*)|((?<![\\w])_[^_\\s][^_\\n]*?_(?![\\w]))|(\\[[^\\]\\n]+\\]\\([^)\\s]+\\))",
    )

    data class Inline(val text: String, val marks: List<Mark>)

    fun parseInline(src: String): Inline {
        val sb = StringBuilder()
        val marks = ArrayList<Mark>()
        var last = 0
        for (m in inlineRe.findAll(src)) {
            sb.append(src, last, m.range.first)
            last = m.range.last + 1
            val tok = m.value
            val s = sb.length
            fun add(inner: String, t: MarkType) {
                val st = sb.length
                val r = parseInline(inner)
                sb.append(r.text)
                r.marks.forEach { x -> marks.add(x.copy(start = x.start + st, end = x.end + st)) }
                marks.add(Mark(t, st, sb.length))
            }
            val g = m.groups
            when {
                g[1] != null -> { sb.append(tok, 1, tok.length - 1); marks.add(Mark(MarkType.CODE, s, sb.length)) }
                g[2] != null -> { sb.append(OBJ); marks.add(Mark(MarkType.MATH, s, s + 1, value = tok.substring(2, tok.length - 2).trim())) }
                g[3] != null -> { sb.append(OBJ); marks.add(Mark(MarkType.MATH, s, s + 1, value = tok.substring(1, tok.length - 1).trim())) }
                g[4] != null || g[5] != null -> add(tok.substring(2, tok.length - 2), MarkType.BOLD)
                g[6] != null -> add(tok.substring(2, tok.length - 2), MarkType.STRIKE)
                g[7] != null -> add(tok.substring(2, tok.length - 2), MarkType.HIGHLIGHT)
                g[8] != null || g[9] != null -> add(tok.substring(1, tok.length - 1), MarkType.ITALIC)
                g[10] != null -> add(tok.substring(1, tok.indexOf("](")), MarkType.UNDERLINE)
            }
        }
        sb.append(src.substring(last))
        return Inline(sb.toString(), Marks.normalize(marks.filter { it.end > it.start }))
    }

    /** Texto com cara de Markdown (títulos, listas, tabelas, código, negrito…). */
    fun looksLikeMarkdown(t: String): Boolean =
        Regex("(^|\\n)\\s{0,3}(#{1,6}\\s|[-*+]\\s+\\S|\\d+[.)]\\s+\\S|>\\s?\\S|```|\\$\\$|-\\s\\[[ xX]\\]|---\\s*(\\n|$)|\\|.*\\|)").containsMatchIn(t) ||
            Regex("\\*\\*[^*\\n]+\\*\\*").containsMatchIn(t)

    fun parse(src: String): List<Block> {
        val lines = src.replace("\r", "").replace("\t", "    ").split('\n')
        val out = ArrayList<Block>()
        var i = 0
        fun indentOf(s: String) = minOf((s.length - s.trimStart(' ').length) / 2, 8)
        while (i < lines.size) {
            val raw = lines[i]
            val line = raw.trim()
            val ind = indentOf(raw)
            if (line.isEmpty()) { i++; continue }
            if (line.startsWith("```")) {
                val body = ArrayList<String>(); i++
                while (i < lines.size && !lines[i].trim().startsWith("```")) body.add(lines[i++])
                i++
                out.add(Block(type = BlockType.CODE, text = body.joinToString("\n"))); continue
            }
            if (Regex("^\\$\\$[^$]+\\$\\$$").matches(line)) {
                out.add(Block(type = BlockType.MATH, text = line.substring(2, line.length - 2).trim())); i++; continue
            }
            if (line.startsWith("$$")) {
                val body = arrayListOf(line.substring(2)); i++
                while (i < lines.size && !lines[i].contains("$$")) body.add(lines[i++])
                if (i < lines.size) body.add(lines[i].replace("$$", ""))
                i++
                out.add(Block(type = BlockType.MATH, text = body.joinToString("\n").trim())); continue
            }
            if (Regex("^(-{3,}|\\*{3,}|_{3,})$").matches(line)) { out.add(Block(type = BlockType.DIVIDER)); i++; continue }
            if (Regex("^\\|.*\\|$").matches(line)) {
                val tl = ArrayList<String>()
                while (i < lines.size && Regex("^\\s*\\|.*\\|\\s*$").matches(lines[i])) tl.add(lines[i++].trim())
                val isSep = { l: String -> Regex("^\\|[\\s:|-]+\\|$").matches(l) }
                val header = tl.size > 1 && isSep(tl[1])
                val rows = tl.filterNot(isSep).map { l -> l.substring(1, l.length - 1).split('|').map { it.trim().replace("**", "") } }
                val w = rows.maxOfOrNull { it.size } ?: 1
                out.add(Block(type = BlockType.TABLE, rows = rows.map { r -> r + List(w - r.size) { "" } }, header = header))
                continue
            }
            var type = BlockType.TEXT
            var body = line
            var checked = false
            var m: MatchResult? = Regex("^(#{1,6})\\s+(.*)$").find(line)
            if (m != null) {
                val n = m.groupValues[1].length
                type = if (n == 1) BlockType.H1 else if (n == 2) BlockType.H2 else BlockType.H3
                body = m.groupValues[2].replace(Regex("\\s+#+\\s*$"), "")
            } else {
                m = Regex("^[-*+]\\s+\\[([ xX])\\]\\s*(.*)$").find(line) ?: Regex("^\\[([ xX]?)\\]\\s+(.*)$").find(line)
                if (m != null) {
                    type = BlockType.TODO; checked = m.groupValues[1].equals("x", true); body = m.groupValues[2]
                } else {
                    m = Regex("^[-*+•]\\s+(.*)$").find(line)
                    if (m != null) { type = BlockType.BULLET; body = m.groupValues[1] } else {
                        m = Regex("^\\d+[.)]\\s+(.*)$").find(line)
                        if (m != null) { type = BlockType.NUMBERED; body = m.groupValues[1] } else {
                            m = Regex("^>\\s?(.*)$").find(line)
                            if (m != null) {
                                val q = arrayListOf(m.groupValues[1]); i++
                                while (i < lines.size && Regex("^\\s*>").containsMatchIn(lines[i])) q.add(lines[i++].trim().replaceFirst(Regex("^>\\s?"), ""))
                                val r = parseInline(q.joinToString("\n"))
                                out.add(Block(type = BlockType.QUOTE, text = r.text, marks = r.marks))
                                continue
                            }
                        }
                    }
                }
            }
            val r = parseInline(body)
            out.add(Block(type = type, text = r.text, marks = r.marks, checked = checked, indent = if (type == BlockType.TEXT) 0 else ind))
            i++
        }
        return out
    }

    /** Atalhos ao digitar: **negrito**, *itálico*, `código`, ~~tachado~~, ==marca==. */
    val TYPING = listOf(
        Triple(Regex("\\*\\*([^*]+)\\*\\*$"), MarkType.BOLD, 2),
        Triple(Regex("__([^_]+)__$"), MarkType.BOLD, 2),
        Triple(Regex("~~([^~]+)~~$"), MarkType.STRIKE, 2),
        Triple(Regex("==([^=]+)==$"), MarkType.HIGHLIGHT, 2),
        Triple(Regex("(?:^|[^*])\\*([^*\\s][^*]*?)\\*$"), MarkType.ITALIC, 1),
        Triple(Regex("`([^`]+)`$"), MarkType.CODE, 1),
    )

    fun tableToMarkdown(rows: List<List<String>>): String {
        if (rows.isEmpty()) return ""
        fun line(r: List<String>) = "| " + r.joinToString(" | ") { it.replace("|", "\\|") } + " |"
        return (listOf(line(rows[0]), "| " + rows[0].joinToString(" | ") { "---" } + " |") + rows.drop(1).map { line(it) }).joinToString("\n")
    }
}
