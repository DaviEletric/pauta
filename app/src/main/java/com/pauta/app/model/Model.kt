package com.pauta.app.model

import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()

enum class BlockType(val label: String, val hint: String) {
    TEXT("Texto", "Escreva algo ou digite / para comandos"),
    H1("Título 1", "Título 1"),
    H2("Título 2", "Título 2"),
    H3("Título 3", "Título 3"),
    BULLET("Lista com marcadores", "Lista"),
    NUMBERED("Lista numerada", "Lista"),
    TODO("Lista de tarefas", "Tarefa"),
    TOGGLE("Lista alternante", "Alternar"),
    QUOTE("Citação", "Citação"),
    CALLOUT("Destaque", "Escreva um destaque"),
    CODE("Código", "Código"),
    MATH("Equação", "Equação"),
    TABLE("Tabela", ""),
    IMAGE("Imagem", ""),
    VIDEO("Vídeo", ""),
    DIVIDER("Divisor", ""),
    PAGE("Página", "");

    val hasText: Boolean get() = this != DIVIDER && this != PAGE && this != MATH && this != TABLE && this != IMAGE && this != VIDEO
    val keepsTypeOnEnter: Boolean
        get() = this == BULLET || this == NUMBERED || this == TODO || this == TOGGLE
}

enum class MarkType { BOLD, ITALIC, UNDERLINE, STRIKE, CODE, HIGHLIGHT, COLOR, MATH }

/** Ícone salvo pelo PC (ícone da biblioteca ou imagem): no celular mostra um ícone padrão. */
fun displayIcon(icon: String, fallback: String = "📄"): String =
    if (icon.startsWith("i:") || icon.startsWith("http") || icon.startsWith("data:")) fallback else icon

/** Formatação aplicada ao trecho [start, end) do texto de um bloco. */
data class Mark(
    val type: MarkType,
    val start: Int,
    val end: Int,
    val color: Int = 0,
    val hex: String? = null,   // cor personalizada da paleta (#RRGGBB)
    val value: String? = null, // fórmula LaTeX das equações na linha
)

data class Block(
    val id: String = newId(),
    val type: BlockType = BlockType.TEXT,
    val text: String = "",
    val marks: List<Mark> = emptyList(),
    val checked: Boolean = false,
    val collapsed: Boolean = false,
    val indent: Int = 0,
    val pageId: String? = null,
    val emoji: String = "💡",
    val bg: String? = null,    // cor de fundo do bloco (nome ou #RRGGBB)
    val color: String? = null, // cor do texto do bloco (nome ou #RRGGBB)
    val rows: List<List<String>> = emptyList(), // células da tabela
    val header: Boolean = true,                 // primeira linha da tabela como cabeçalho
)

const val OBJ = '\uFFFC' // caractere que representa uma equação na linha

fun emptyRows(r: Int = 3, c: Int = 3): List<List<String>> = List(r) { List(c) { "" } }
fun isHex(s: String?): Boolean = s != null && Regex("^#[0-9a-fA-F]{6}$").matches(s)

data class Page(
    val id: String = newId(),
    val parentId: String? = null,
    val title: String = "",
    val icon: String = "",
    val cover: Int = -1,
    val coverUrl: String? = null,
    val coverY: Int = 50,
    val font: Int = 0,
    val favorite: Boolean = false,
    val trashed: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val blocks: List<Block> = listOf(Block()),
)

/** Operações sobre as marcações (negrito, marca-texto etc.). */
object Marks {

    /** Reposiciona as marcações depois que o texto mudou de [old] para [new]. */
    fun adjust(old: String, new: String, marks: List<Mark>): List<Mark> {
        if (marks.isEmpty() || old == new) return marks
        val min = minOf(old.length, new.length)
        var p = 0
        while (p < min && old[p] == new[p]) p++
        var so = old.length
        var sn = new.length
        while (so > p && sn > p && old[so - 1] == new[sn - 1]) {
            so--; sn--
        }
        val delta = sn - so
        fun map(x: Int, isStart: Boolean): Int = when {
            x < p -> x
            x > so -> x + delta
            p == so -> if (isStart) x + delta else x
            x == so -> x + delta
            x == p -> x
            else -> if (isStart) sn else p
        }
        return marks.mapNotNull { m ->
            val s = map(m.start, true)
            val e = map(m.end, false)
            if (e > s && (m.type != MarkType.MATH || (e == s + 1 && s < new.length && new[s] == OBJ))) m.copy(start = s, end = e) else null
        }
    }

    fun clamp(marks: List<Mark>, length: Int): List<Mark> = marks.mapNotNull { m ->
        val s = m.start.coerceIn(0, length)
        val e = m.end.coerceIn(0, length)
        if (e > s) m.copy(start = s, end = e) else null
    }

    fun normalize(marks: List<Mark>): List<Mark> {
        val out = ArrayList<Mark>()
        marks.filter { it.end > it.start }
            .groupBy { if (it.type == MarkType.MATH) "MATH" + System.identityHashCode(it) else it.type.name + ":" + it.color + ":" + (it.hex ?: "") }
            .values
            .forEach { list ->
                val sorted = list.sortedBy { it.start }
                var cur = sorted.first()
                for (m in sorted.drop(1)) {
                    cur = if (m.start <= cur.end) {
                        cur.copy(end = maxOf(cur.end, m.end))
                    } else {
                        out.add(cur); m
                    }
                }
                out.add(cur)
            }
        return out
    }

    fun remove(marks: List<Mark>, s: Int, e: Int, match: (Mark) -> Boolean): List<Mark> {
        val out = ArrayList<Mark>()
        for (m in marks) {
            if (!match(m) || m.end <= s || m.start >= e) {
                out.add(m); continue
            }
            if (m.start < s) out.add(m.copy(end = s))
            if (m.end > e) out.add(m.copy(start = e))
        }
        return out
    }

    fun covers(marks: List<Mark>, type: MarkType, s: Int, e: Int): Boolean {
        var pos = s
        for (m in marks.filter { it.type == type }.sortedBy { it.start }) {
            if (m.start > pos) break
            if (m.end > pos) pos = m.end
            if (pos >= e) return true
        }
        return pos >= e
    }

    fun toggle(marks: List<Mark>, type: MarkType, s: Int, e: Int): List<Mark> {
        if (e <= s) return marks
        val without = remove(marks, s, e) { it.type == type }
        return if (covers(marks, type, s, e)) without
        else normalize(without + Mark(type, s, e))
    }

    /** Pinta [s, e) com a cor do marca-texto. color = null apaga. */
    fun highlight(marks: List<Mark>, s: Int, e: Int, color: Int?): List<Mark> {
        if (e <= s) return marks
        val base = remove(marks, s, e) { it.type == MarkType.HIGHLIGHT }
        return if (color == null) base else normalize(base + Mark(MarkType.HIGHLIGHT, s, e, color))
    }

    /** Aplica cor de texto. color = null volta ao padrão. */
    fun textColor(marks: List<Mark>, s: Int, e: Int, color: Int?): List<Mark> {
        if (e <= s) return marks
        val base = remove(marks, s, e) { it.type == MarkType.COLOR }
        return if (color == null) base else normalize(base + Mark(MarkType.COLOR, s, e, color))
    }

    /** Marcações do trecho [s, e), deslocadas para começar em 0. */
    fun slice(marks: List<Mark>, s: Int, e: Int): List<Mark> = marks.mapNotNull { m ->
        val ns = maxOf(m.start, s)
        val ne = minOf(m.end, e)
        if (ne > ns) m.copy(start = ns - s, end = ne - s) else null
    }

    /** Pinta [s, e) com uma cor (índice ou #hex). Sem cor = apaga. */
    fun paint(marks: List<Mark>, type: MarkType, s: Int, e: Int, color: Int?, hex: String?): List<Mark> {
        if (e <= s) return marks
        val base = remove(marks, s, e) { it.type == type }
        return if (color == null && hex == null) base else normalize(base + Mark(type, s, e, color ?: 0, hex))
    }

    fun shift(marks: List<Mark>, by: Int): List<Mark> =
        marks.map { it.copy(start = it.start + by, end = it.end + by) }
}
