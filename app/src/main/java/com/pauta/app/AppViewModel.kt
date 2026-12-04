package com.pauta.app

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pauta.app.data.Store
import com.pauta.app.model.Block
import com.pauta.app.model.BlockType
import com.pauta.app.model.Mark
import com.pauta.app.model.MarkType
import com.pauta.app.model.Marks
import com.pauta.app.model.Page
import com.pauta.app.model.newId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.Normalizer

sealed interface Screen {
    data object Home : Screen
    data object Search : Screen
    data object Trash : Screen
    data object Settings : Screen
    data class Editor(val pageId: String) : Screen
}

data class FocusTarget(val blockId: String, val cursor: Int, val nonce: Long = System.nanoTime())
data class SlashState(val blockId: String, val slashIndex: Int, val query: String)
data class EditingSel(val pageId: String, val blockId: String, val selection: TextRange)

data class SlashOption(val type: BlockType, val label: String, val keywords: String)

val SLASH_OPTIONS = listOf(
    SlashOption(BlockType.TEXT, "Texto", "texto paragrafo text"),
    SlashOption(BlockType.H1, "Título 1", "titulo 1 h1 cabecalho grande"),
    SlashOption(BlockType.H2, "Título 2", "titulo 2 h2 cabecalho medio"),
    SlashOption(BlockType.H3, "Título 3", "titulo 3 h3 cabecalho pequeno"),
    SlashOption(BlockType.TODO, "Lista de tarefas", "tarefa todo checkbox caixa lista"),
    SlashOption(BlockType.BULLET, "Lista com marcadores", "lista marcadores bullet topicos"),
    SlashOption(BlockType.NUMBERED, "Lista numerada", "lista numerada numeros"),
    SlashOption(BlockType.TOGGLE, "Lista alternante", "alternar toggle seta esconder"),
    SlashOption(BlockType.PAGE, "Página", "pagina subpagina page"),
    SlashOption(BlockType.QUOTE, "Citação", "citacao quote"),
    SlashOption(BlockType.CALLOUT, "Destaque", "destaque callout aviso caixa"),
    SlashOption(BlockType.CODE, "Código", "codigo code"),
    SlashOption(BlockType.DIVIDER, "Divisor", "divisor linha separador divider"),
)

fun normalizeSearch(s: String): String =
    Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val store = Store(File(app.filesDir, "pauta.json"))
    private val prefs = app.getSharedPreferences("pauta", 0)

    val pages = mutableStateMapOf<String, Page>()

    var screen by mutableStateOf<Screen>(Screen.Home)
        private set
    private val backStack = mutableStateListOf<Screen>()

    var themeMode by mutableIntStateOf(prefs.getInt("theme", 0))
        private set
    var workspaceName by mutableStateOf(prefs.getString("ws", "Meu espaço") ?: "Meu espaço")
        private set
    val recents = mutableStateListOf<String>()

    // ---------- estado do editor ----------
    var focus by mutableStateOf<FocusTarget?>(null)
    var slash by mutableStateOf<SlashState?>(null)
    var editing by mutableStateOf<EditingSel?>(null)
    var markerMode by mutableStateOf(false)
    var markerColor by mutableIntStateOf(prefs.getInt("markerColor", 0))
        private set
    var eraser by mutableStateOf(false)

    private var saveJob: Job? = null

    init {
        store.load().forEach { pages[it.id] = it }
        prefs.getString("recents", "")!!.split(',').filter { it.isNotBlank() }.forEach { recents.add(it) }
        if (pages.isEmpty()) createWelcome()
    }

    // ================= navegação =================

    fun open(s: Screen) {
        backStack.add(screen)
        screen = s
        if (s is Screen.Editor) touchRecent(s.pageId)
        resetEditor()
    }

    fun openPage(id: String) = open(Screen.Editor(id))

    fun tab(s: Screen) {
        backStack.clear()
        screen = s
        resetEditor()
    }

    fun back(): Boolean {
        if (markerMode) {
            markerMode = false; return true
        }
        if (backStack.isEmpty()) return false
        screen = backStack.removeAt(backStack.lastIndex)
        resetEditor()
        return true
    }

    private fun resetEditor() {
        slash = null
        editing = null
        markerMode = false
        focus = null
    }

    private fun touchRecent(id: String) {
        recents.remove(id)
        recents.add(0, id)
        while (recents.size > 12) recents.removeAt(recents.lastIndex)
        prefs.edit().putString("recents", recents.joinToString(",")).apply()
    }

    // ================= preferências =================

    fun setTheme(mode: Int) {
        themeMode = mode
        prefs.edit().putInt("theme", mode).apply()
    }

    fun setWorkspace(name: String) {
        workspaceName = name
        prefs.edit().putString("ws", name).apply()
    }

    fun chooseMarker(color: Int) {
        eraser = false
        markerColor = color
        prefs.edit().putInt("markerColor", color).apply()
    }

    // ================= persistência =================

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(400)
            val snapshot = pages.values.toList()
            withContext(Dispatchers.IO) { store.save(snapshot) }
        }
    }

    fun saveNow() {
        saveJob?.cancel()
        val snapshot = pages.values.toList()
        runCatching { store.save(snapshot) }
    }

    fun exportAllJson(): String = store.exportJson(pages.values.toList())

    // ================= páginas =================

    fun page(id: String?): Page? = id?.let { pages[it] }

    fun children(parentId: String?): List<Page> =
        pages.values.filter { it.parentId == parentId && !it.trashed }.sortedBy { it.createdAt }

    fun favorites(): List<Page> =
        pages.values.filter { it.favorite && !it.trashed }.sortedBy { it.title.lowercase() }

    fun trashed(): List<Page> {
        // mostra só as "raízes" do que foi para a lixeira
        return pages.values.filter { p -> p.trashed && pages[p.parentId]?.trashed != true }
            .sortedByDescending { it.updatedAt }
    }

    fun breadcrumb(id: String): List<Page> {
        val out = ArrayList<Page>()
        var cur = pages[id]
        var guard = 0
        while (cur != null && guard < 50) {
            out.add(0, cur); cur = pages[cur.parentId]; guard++
        }
        return out
    }

    fun updatePage(id: String, f: (Page) -> Page) {
        val p = pages[id] ?: return
        pages[id] = f(p).copy(updatedAt = System.currentTimeMillis())
        scheduleSave()
    }

    fun createPage(parentId: String?, openIt: Boolean = true, linkInParent: Boolean = true): String {
        val p = Page(parentId = parentId)
        pages[p.id] = p
        if (parentId != null && linkInParent) {
            updatePage(parentId) { parent ->
                val blocks = parent.blocks.toMutableList()
                val last = blocks.lastOrNull()
                val link = Block(type = BlockType.PAGE, pageId = p.id)
                if (last != null && last.type == BlockType.TEXT && last.text.isEmpty()) {
                    blocks.add(blocks.size - 1, link)
                } else blocks.add(link)
                parent.copy(blocks = blocks)
            }
        }
        scheduleSave()
        if (openIt) {
            openPage(p.id)
        }
        return p.id
    }

    private fun subtree(id: String): List<String> {
        val out = ArrayList<String>()
        val queue = ArrayDeque<String>()
        queue.add(id)
        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            if (cur in out) continue
            out.add(cur)
            pages.values.filter { it.parentId == cur }.forEach { queue.add(it.id) }
        }
        return out
    }

    fun trashPage(id: String) {
        subtree(id).forEach { pid -> updatePage(pid) { it.copy(trashed = true, favorite = false) } }
        val s = screen
        if (s is Screen.Editor && s.pageId in subtree(id)) back()
    }

    fun restorePage(id: String) {
        val p = pages[id] ?: return
        val parentGone = p.parentId != null && (pages[p.parentId] == null || pages[p.parentId]?.trashed == true)
        subtree(id).forEach { pid -> updatePage(pid) { it.copy(trashed = false) } }
        if (parentGone) updatePage(id) { it.copy(parentId = null) }
    }

    fun deleteForever(id: String) {
        val ids = subtree(id).toSet()
        ids.forEach { pages.remove(it) }
        // remove links que apontavam para as páginas apagadas
        pages.values.toList().forEach { p ->
            if (p.blocks.any { it.type == BlockType.PAGE && it.pageId in ids }) {
                updatePage(p.id) { pg ->
                    pg.copy(blocks = pg.blocks.filterNot { it.type == BlockType.PAGE && it.pageId in ids }
                        .ifEmpty { listOf(Block()) })
                }
            }
        }
        recents.removeAll { it in ids }
        scheduleSave()
    }

    fun emptyTrash() {
        trashed().forEach { deleteForever(it.id) }
    }

    fun toggleFavorite(id: String) = updatePage(id) { it.copy(favorite = !it.favorite) }

    fun duplicatePage(id: String): String? {
        val p = pages[id] ?: return null
        val copy = p.copy(
            id = newId(),
            title = if (p.title.isBlank()) "Cópia" else p.title + " (cópia)",
            favorite = false,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            blocks = p.blocks.filter { it.type != BlockType.PAGE }.map { it.copy(id = newId()) }
                .ifEmpty { listOf(Block()) },
        )
        pages[copy.id] = copy
        scheduleSave()
        return copy.id
    }

    fun searchPages(query: String): List<Pair<Page, String>> {
        val q = normalizeSearch(query.trim())
        if (q.isEmpty()) return emptyList()
        return pages.values.filter { !it.trashed }.mapNotNull { p ->
            if (normalizeSearch(p.title).contains(q)) return@mapNotNull p to (p.blocks.firstOrNull { it.text.isNotBlank() }?.text ?: "")
            val hit = p.blocks.firstOrNull { normalizeSearch(it.text).contains(q) }
            hit?.let { p to it.text }
        }.sortedByDescending { it.first.updatedAt }
    }

    // ================= blocos =================

    private fun updateBlocks(pageId: String, f: (MutableList<Block>) -> Unit) {
        updatePage(pageId) { p ->
            val list = p.blocks.toMutableList()
            f(list)
            if (list.isEmpty()) list.add(Block())
            p.copy(blocks = list)
        }
    }

    fun block(pageId: String, blockId: String): Block? = pages[pageId]?.blocks?.firstOrNull { it.id == blockId }

    fun setBlock(pageId: String, blockId: String, f: (Block) -> Block) {
        updateBlocks(pageId) { list ->
            val i = list.indexOfFirst { it.id == blockId }
            if (i >= 0) list[i] = f(list[i])
        }
    }

    fun updateText(pageId: String, blockId: String, newText: String) {
        setBlock(pageId, blockId) { b ->
            if (b.text == newText) b
            else b.copy(text = newText, marks = Marks.clamp(Marks.adjust(b.text, newText, b.marks), newText.length))
        }
    }

    fun insertAfter(pageId: String, afterId: String?, block: Block, focusIt: Boolean = true) {
        updateBlocks(pageId) { list ->
            val i = if (afterId == null) list.lastIndex else list.indexOfFirst { it.id == afterId }
            list.add(if (i < 0) list.size else i + 1, block)
        }
        if (focusIt && block.type.hasText) focus = FocusTarget(block.id, 0)
    }

    fun addBlockAtEnd(pageId: String) {
        val p = pages[pageId] ?: return
        val last = p.blocks.lastOrNull()
        if (last != null && last.type == BlockType.TEXT && last.text.isEmpty()) {
            focus = FocusTarget(last.id, 0)
        } else insertAfter(pageId, last?.id, Block())
    }

    /** Enter: divide o bloco na posição [at]. O texto já vem sem a quebra de linha. */
    fun splitBlock(pageId: String, blockId: String, before: String, after: String, beforeMarks: List<Mark>, afterMarks: List<Mark>) {
        val b = block(pageId, blockId) ?: return
        if (b.type.keepsTypeOnEnter && before.isEmpty() && after.isEmpty()) {
            // Enter numa lista vazia: sai da lista
            setBlock(pageId, blockId) {
                if (it.indent > 0) it.copy(indent = it.indent - 1) else it.copy(type = BlockType.TEXT)
            }
            focus = FocusTarget(blockId, 0)
            return
        }
        val newType = if (b.type.keepsTypeOnEnter) b.type else BlockType.TEXT
        val childIndent = if (b.type == BlockType.TOGGLE && !b.collapsed && after.isEmpty()) b.indent + 1 else b.indent
        val nb = Block(
            type = if (childIndent > b.indent) BlockType.TEXT else newType,
            text = after,
            marks = afterMarks,
            indent = childIndent,
        )
        setBlock(pageId, blockId) { it.copy(text = before, marks = beforeMarks) }
        insertAfter(pageId, blockId, nb)
    }

    /** Backspace com o cursor no início do bloco. */
    fun backspaceAtStart(pageId: String, blockId: String) {
        val p = pages[pageId] ?: return
        val i = p.blocks.indexOfFirst { it.id == blockId }
        if (i < 0) return
        val b = p.blocks[i]
        if (b.type != BlockType.TEXT) {
            setBlock(pageId, blockId) { it.copy(type = BlockType.TEXT) }
            focus = FocusTarget(blockId, 0)
            return
        }
        if (b.indent > 0) {
            setBlock(pageId, blockId) { it.copy(indent = it.indent - 1) }
            focus = FocusTarget(blockId, 0)
            return
        }
        if (i == 0) return
        val prev = p.blocks[i - 1]
        if (!prev.type.hasText) {
            updateBlocks(pageId) { list -> list.removeAt(i - 1) }
            focus = FocusTarget(blockId, 0)
            return
        }
        val joinAt = prev.text.length
        setBlock(pageId, prev.id) {
            it.copy(text = it.text + b.text, marks = Marks.normalize(it.marks + Marks.shift(b.marks, joinAt)))
        }
        updateBlocks(pageId) { list -> list.removeAll { it.id == blockId } }
        focus = FocusTarget(prev.id, joinAt)
    }

    fun deleteBlock(pageId: String, blockId: String) {
        val p = pages[pageId] ?: return
        val i = p.blocks.indexOfFirst { it.id == blockId }
        if (i < 0) return
        val b = p.blocks[i]
        if (b.type == BlockType.PAGE && b.pageId != null) trashPage(b.pageId)
        updateBlocks(pageId) { list -> list.removeAt(i) }
        val after = pages[pageId]?.blocks ?: return
        val target = after.getOrNull(i - 1) ?: after.firstOrNull()
        if (target != null && target.type.hasText) focus = FocusTarget(target.id, target.text.length)
        if (editing?.blockId == blockId) editing = null
    }

    fun duplicateBlock(pageId: String, blockId: String) {
        val b = block(pageId, blockId) ?: return
        if (b.type == BlockType.PAGE) return
        insertAfter(pageId, blockId, b.copy(id = newId()), focusIt = false)
    }

    fun moveBlock(pageId: String, blockId: String, dir: Int) {
        updateBlocks(pageId) { list ->
            val i = list.indexOfFirst { it.id == blockId }
            val j = i + dir
            if (i >= 0 && j in list.indices) {
                val tmp = list[i]; list[i] = list[j]; list[j] = tmp
            }
        }
    }

    fun indent(pageId: String, blockId: String, delta: Int) {
        val p = pages[pageId] ?: return
        val i = p.blocks.indexOfFirst { it.id == blockId }
        if (i < 0) return
        val max = if (i == 0) 0 else p.blocks[i - 1].indent + 1
        setBlock(pageId, blockId) { it.copy(indent = (it.indent + delta).coerceIn(0, minOf(max, 6))) }
    }

    fun convert(pageId: String, blockId: String, type: BlockType) {
        val b = block(pageId, blockId) ?: return
        when (type) {
            BlockType.DIVIDER -> {
                setBlock(pageId, blockId) { it.copy(type = BlockType.DIVIDER, text = "", marks = emptyList()) }
                insertAfter(pageId, blockId, Block())
            }
            BlockType.PAGE -> {
                val childId = createPage(pageId, openIt = false, linkInParent = false)
                if (b.text.isNotBlank()) updatePage(childId) { it.copy(title = b.text) }
                setBlock(pageId, blockId) { it.copy(type = BlockType.PAGE, pageId = childId, text = "", marks = emptyList()) }
                editing = null
                openPage(childId)
            }
            else -> {
                setBlock(pageId, blockId) { it.copy(type = type) }
                focus = FocusTarget(blockId, b.text.length)
            }
        }
    }

    /** Insere um bloco novo do tipo escolhido logo abaixo. */
    fun insertTypeAfter(pageId: String, afterId: String?, type: BlockType) {
        val nb = Block(type = if (type == BlockType.PAGE || type == BlockType.DIVIDER) BlockType.TEXT else type,
            indent = afterId?.let { block(pageId, it)?.indent } ?: 0)
        insertAfter(pageId, afterId, nb, focusIt = type != BlockType.PAGE && type != BlockType.DIVIDER)
        if (type == BlockType.PAGE || type == BlockType.DIVIDER) convert(pageId, nb.id, type)
    }

    fun applySlash(pageId: String, option: SlashOption) {
        val st = slash ?: return
        val b = block(pageId, st.blockId) ?: return
        val end = (st.slashIndex + 1 + st.query.length).coerceAtMost(b.text.length)
        val start = st.slashIndex.coerceIn(0, end)
        val newText = b.text.removeRange(start, end)
        updateText(pageId, b.id, newText)
        slash = null
        if (newText.isEmpty()) {
            convert(pageId, b.id, option.type)
        } else {
            insertTypeAfter(pageId, b.id, option.type)
        }
    }

    /** Atalhos de Markdown digitados no começo de um bloco de texto. */
    fun tryMarkdownShortcut(pageId: String, b: Block, newText: String): Boolean {
        if (b.type != BlockType.TEXT) return false
        val rules = listOf(
            "# " to BlockType.H1, "## " to BlockType.H2, "### " to BlockType.H3,
            "- " to BlockType.BULLET, "* " to BlockType.BULLET, "• " to BlockType.BULLET,
            "1. " to BlockType.NUMBERED, "[] " to BlockType.TODO, "[ ] " to BlockType.TODO,
            "> " to BlockType.TOGGLE, "\" " to BlockType.QUOTE, "| " to BlockType.QUOTE,
            "``` " to BlockType.CODE,
        )
        for ((prefix, type) in rules) {
            if (newText.startsWith(prefix) && !b.text.startsWith(prefix)) {
                val rest = newText.removePrefix(prefix)
                setBlock(pageId, b.id) {
                    it.copy(type = type, text = rest,
                        marks = Marks.clamp(Marks.adjust(newText, rest, Marks.adjust(it.text, newText, it.marks)), rest.length))
                }
                focus = FocusTarget(b.id, 0)
                return true
            }
        }
        if (newText == "---" && b.text == "--") {
            setBlock(pageId, b.id) { it.copy(type = BlockType.DIVIDER, text = "", marks = emptyList()) }
            insertAfter(pageId, b.id, Block())
            return true
        }
        return false
    }

    // ================= formatação =================

    private fun selectionRange(): Triple<String, String, IntRange>? {
        val e = editing ?: return null
        val b = block(e.pageId, e.blockId) ?: return null
        val s = e.selection.min.coerceIn(0, b.text.length)
        val en = e.selection.max.coerceIn(0, b.text.length)
        return Triple(e.pageId, e.blockId, s until en)
    }

    /** Aplica/remove negrito, itálico etc. na seleção. Sem seleção, vale para o bloco todo. */
    fun toggleMark(type: MarkType) {
        val (pageId, blockId, r) = selectionRange() ?: return
        setBlock(pageId, blockId) { b ->
            val s = if (r.isEmpty()) 0 else r.first
            val e = if (r.isEmpty()) b.text.length else r.last + 1
            b.copy(marks = Marks.toggle(b.marks, type, s, e))
        }
    }

    fun highlightSelection(color: Int?) {
        val (pageId, blockId, r) = selectionRange() ?: return
        setBlock(pageId, blockId) { b ->
            val s = if (r.isEmpty()) 0 else r.first
            val e = if (r.isEmpty()) b.text.length else r.last + 1
            b.copy(marks = Marks.highlight(b.marks, s, e, color))
        }
    }

    fun colorSelection(color: Int?) {
        val (pageId, blockId, r) = selectionRange() ?: return
        setBlock(pageId, blockId) { b ->
            val s = if (r.isEmpty()) 0 else r.first
            val e = if (r.isEmpty()) b.text.length else r.last + 1
            b.copy(marks = Marks.textColor(b.marks, s, e, color))
        }
    }

    // ================= marca-texto de arrastar =================

    /** Aplica o marca-texto (ou a borracha) em vários blocos de uma vez. */
    fun applyHighlightRanges(pageId: String, ranges: Map<String, IntRange>) {
        if (ranges.isEmpty()) return
        val color: Int? = if (eraser) null else markerColor
        updateBlocks(pageId) { list ->
            for (i in list.indices) {
                val r = ranges[list[i].id] ?: continue
                if (r.isEmpty()) continue
                val b = list[i]
                val s = r.first.coerceIn(0, b.text.length)
                val e = (r.last + 1).coerceIn(0, b.text.length)
                list[i] = b.copy(marks = Marks.highlight(b.marks, s, e, color))
            }
        }
    }

    /** Toque simples numa marcação: apaga aquela marcação inteira. */
    fun removeHighlightAt(pageId: String, blockId: String, offset: Int) {
        val b = block(pageId, blockId) ?: return
        val hl = b.marks.filter { it.type == MarkType.HIGHLIGHT }
        val target = hl.firstOrNull { offset >= it.start && offset < it.end }
            ?: hl.firstOrNull { offset - 1 >= it.start && offset - 1 < it.end }
            ?: return
        setBlock(pageId, blockId) { it.copy(marks = it.marks - target) }
    }

    /** Colar várias linhas: a primeira fica no bloco atual, as outras viram blocos novos. */
    fun pasteLines(pageId: String, blockId: String, lines: List<String>, firstMarks: List<Mark>) {
        val b = block(pageId, blockId) ?: return
        if (lines.isEmpty()) return
        setBlock(pageId, blockId) { it.copy(text = lines.first(), marks = Marks.clamp(firstMarks, lines.first().length)) }
        var after = blockId
        val type = if (b.type.keepsTypeOnEnter) b.type else BlockType.TEXT
        for (line in lines.drop(1)) {
            val nb = Block(type = type, text = line, indent = b.indent)
            updateBlocks(pageId) { list ->
                val i = list.indexOfFirst { it.id == after }
                list.add(if (i < 0) list.size else i + 1, nb)
            }
            after = nb.id
        }
        val last = block(pageId, after)
        if (last != null) focus = FocusTarget(last.id, last.text.length)
    }

    fun clearAllHighlights(pageId: String) {
        updateBlocks(pageId) { list ->
            for (i in list.indices) list[i] = list[i].copy(marks = list[i].marks.filter { it.type != MarkType.HIGHLIGHT })
        }
    }

    // ================= exportação =================

    fun toMarkdown(pageId: String): String {
        val p = pages[pageId] ?: return ""
        val sb = StringBuilder()
        sb.append("# ").append(p.icon.let { if (it.isNotEmpty()) "$it " else "" }).append(p.title.ifBlank { "Sem título" }).append("\n\n")
        var n = 0
        for (b in p.blocks) {
            val pad = "  ".repeat(b.indent)
            if (b.type == BlockType.NUMBERED) n++ else n = 0
            val line = when (b.type) {
                BlockType.TEXT -> b.text
                BlockType.H1 -> "# ${b.text}"
                BlockType.H2 -> "## ${b.text}"
                BlockType.H3 -> "### ${b.text}"
                BlockType.BULLET -> "- ${b.text}"
                BlockType.NUMBERED -> "$n. ${b.text}"
                BlockType.TODO -> (if (b.checked) "- [x] " else "- [ ] ") + b.text
                BlockType.TOGGLE -> "- ${b.text}"
                BlockType.QUOTE -> "> ${b.text}"
                BlockType.CALLOUT -> "> ${b.emoji} ${b.text}"
                BlockType.CODE -> "```\n${b.text}\n```"
                BlockType.DIVIDER -> "---"
                BlockType.PAGE -> "📄 " + (pages[b.pageId]?.title?.ifBlank { "Sem título" } ?: "Página")
            }
            sb.append(pad).append(line).append("\n")
        }
        return sb.toString()
    }

    // ================= página inicial =================

    private fun createWelcome() {
        val marked = "Experimente: ative o marca-texto e passe o dedo sobre esta frase."
        val hs = marked.indexOf("passe o dedo")
        val toggleId = newId()
        val welcome = Page(
            title = "Bem-vindo ao Pauta",
            icon = "👋",
            cover = 0,
            blocks = listOf(
                Block(text = "Tudo aqui é feito de blocos. Toque em qualquer linha para escrever."),
                Block(type = BlockType.H2, text = "Primeiros passos"),
                Block(type = BlockType.TODO, text = "Digite / para ver todos os tipos de bloco"),
                Block(type = BlockType.TODO, text = "Use #, -, [] e > no começo da linha como atalhos"),
                Block(type = BlockType.TODO, text = "Selecione um trecho e use a barra acima do teclado para formatar"),
                Block(type = BlockType.TODO, text = "Crie subpáginas com /página", checked = true),
                Block(type = BlockType.H2, text = "Marca-texto"),
                Block(
                    type = BlockType.CALLOUT, emoji = "🖍️",
                    text = "Toque no ícone de marca-texto no topo, escolha a cor e arraste o dedo (ou o mouse) sobre as palavras. Dá para continuar arrastando para o parágrafo seguinte. Toque numa marcação para apagá-la.",
                ),
                Block(text = marked, marks = listOf(Mark(MarkType.HIGHLIGHT, hs, hs + "passe o dedo".length, 0))),
                Block(id = toggleId, type = BlockType.TOGGLE, text = "Toque na seta para abrir"),
                Block(text = "Este conteúdo fica escondido dentro da lista alternante.", indent = 1),
                Block(type = BlockType.QUOTE, text = "Organize estudos, a loja e as ideias num lugar só."),
                Block(),
            ),
        )
        pages[welcome.id] = welcome
        scheduleSave()
    }
}
