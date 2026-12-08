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
import com.pauta.app.model.displayIcon
import com.pauta.app.model.newId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.SetOptions
import com.pauta.app.model.Markdown
import com.pauta.app.model.Media
import com.pauta.app.model.OBJ
import com.pauta.app.model.emptyRows
import com.pauta.app.model.isHex
import org.json.JSONObject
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
    SlashOption(BlockType.TABLE, "Tabela", "tabela table planilha grade"),
    SlashOption(BlockType.MATH, "Equação em bloco", "equacao formula math latex bloco"),
    SlashOption(BlockType.IMAGE, "Imagem", "imagem foto figura picture link galeria"),
    SlashOption(BlockType.VIDEO, "Vídeo do YouTube", "video youtube filme assistir link"),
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

    // ---------- igual ao PC: fonte, paleta, seleção, equações, desfazer ----------
    var appFont by mutableIntStateOf(prefs.getInt("appFont", 0))
        private set
    val palette = mutableStateListOf<String>()
    var markerHex by mutableStateOf(prefs.getString("markerHex", "") ?: "")
        private set
    val selected = mutableStateListOf<String>()
    /** Editor de equação aberto: bloco, posição da equação na linha (-1 = bloco inteiro). */
    var mathEdit by mutableStateOf<Pair<String, Int>?>(null)
    /** Bloco de imagem/vídeo cujo link está sendo escolhido. */
    var mediaEdit by mutableStateOf<String?>(null)
    var histVersion by mutableIntStateOf(0)
        private set
    private class Hist(val undo: ArrayDeque<Page> = ArrayDeque(), val redo: ArrayDeque<Page> = ArrayDeque(), var lastAt: Long = 0L)
    private val hist = HashMap<String, Hist>()
    private var restoring = false
    private var metaListener: ListenerRegistration? = null

    // ---------- conta e nuvem (Firebase) ----------
    private val firebaseReady: Boolean = runCatching {
        if (FirebaseApp.getApps(app).isEmpty()) {
            FirebaseApp.initializeApp(
                app,
                FirebaseOptions.Builder()
                    .setApiKey("AIzaSyCQm3FvrgLyaBgX2dgUN9MFy2p3x4tLvzc")
                    .setApplicationId("1:301839473324:android:9515e6072dfdc5d2089d09")
                    .setProjectId("pauta-notas-db0d3")
                    .setStorageBucket("pauta-notas-db0d3.firebasestorage.app")
                    .setGcmSenderId("301839473324")
                    .build(),
            )
        }
    }.isSuccess
    private val auth: FirebaseAuth? = if (firebaseReady) runCatching { FirebaseAuth.getInstance() }.getOrNull() else null
    private val db: FirebaseFirestore? = if (firebaseReady) runCatching { FirebaseFirestore.getInstance() }.getOrNull() else null
    var userEmail by mutableStateOf<String?>(null)
        private set
    var showLogin by mutableStateOf(false)
        private set
    var syncStatus by mutableStateOf("")
        private set
    private var listener: ListenerRegistration? = null
    private var firstSnapshotDone = false
    private val pushed = HashMap<String, Long>()
    private val pendingDeletes = HashSet<String>()

    init {
        store.load().forEach { pages[it.id] = it }
        prefs.getString("recents", "")!!.split(',').filter { it.isNotBlank() }.forEach { recents.add(it) }
        if (pages.isEmpty()) createWelcome()
        prefs.getString("pendingDeletes", "")!!.split(',').filter { it.isNotBlank() }.forEach { pendingDeletes.add(it) }
        prefs.getString("palette", "")!!.split(',').filter { isHex(it) }.forEach { palette.add(it) }
        val user = auth?.currentUser
        if (user != null) {
            userEmail = user.email
            startSync(user.uid)
        } else {
            showLogin = auth != null && !prefs.getBoolean("skipLogin", false)
        }
    }

    // ================= conta =================

    private fun authError(e: Exception?): String {
        if (e is FirebaseNetworkException) return "Sem internet. Conecte-se e tente de novo."
        val code = (e as? FirebaseAuthException)?.errorCode ?: ""
        return when (code) {
            "ERROR_INVALID_EMAIL" -> "E-mail inválido."
            "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL", "ERROR_USER_NOT_FOUND" -> "E-mail ou senha incorretos."
            "ERROR_EMAIL_ALREADY_IN_USE" -> "Já existe uma conta com este e-mail. Use \"Entrar\"."
            "ERROR_WEAK_PASSWORD" -> "Senha fraca: use pelo menos 6 caracteres."
            "ERROR_TOO_MANY_REQUESTS" -> "Muitas tentativas. Espere alguns minutos."
            "ERROR_USER_DISABLED" -> "Esta conta foi desativada."
            else -> e?.localizedMessage ?: "Não foi possível concluir."
        }
    }

    fun signIn(email: String, password: String, onResult: (String?) -> Unit) {
        val a = auth ?: return onResult("Firebase indisponível neste aparelho.")
        if (email.isBlank() || password.isBlank()) return onResult("Preencha e-mail e senha.")
        a.signInWithEmailAndPassword(email.trim(), password).addOnCompleteListener { t ->
            if (t.isSuccessful) {
                onLoggedIn(); onResult(null)
            } else onResult(authError(t.exception))
        }
    }

    fun signUp(email: String, password: String, onResult: (String?) -> Unit) {
        val a = auth ?: return onResult("Firebase indisponível neste aparelho.")
        if (email.isBlank() || password.isBlank()) return onResult("Preencha e-mail e senha.")
        a.createUserWithEmailAndPassword(email.trim(), password).addOnCompleteListener { t ->
            if (t.isSuccessful) {
                onLoggedIn(); onResult(null)
            } else onResult(authError(t.exception))
        }
    }

    fun resetPassword(email: String, onResult: (String?) -> Unit) {
        val a = auth ?: return onResult("Firebase indisponível neste aparelho.")
        if (email.isBlank()) return onResult("Digite o seu e-mail primeiro.")
        a.sendPasswordResetEmail(email.trim()).addOnCompleteListener { t ->
            onResult(if (t.isSuccessful) "Enviamos um link para redefinir a senha em ${email.trim()}." else authError(t.exception))
        }
    }

    private fun onLoggedIn() {
        val u = auth?.currentUser ?: return
        userEmail = u.email
        showLogin = false
        prefs.edit().putBoolean("skipLogin", false).apply()
        startSync(u.uid)
    }

    fun skipLogin() {
        showLogin = false
        prefs.edit().putBoolean("skipLogin", true).apply()
    }

    fun openLogin() {
        showLogin = true
    }

    fun signOut() {
        pushChanges()
        listener?.remove()
        listener = null
        metaListener?.remove()
        metaListener = null
        auth?.signOut()
        userEmail = null
        firstSnapshotDone = false
        pushed.clear()
        syncStatus = ""
        showLogin = true
    }

    // ================= sincronização =================

    private fun pagesCol(uid: String) = db!!.collection("users").document(uid).collection("pages")

    private fun startSync(uid: String) {
        if (db == null) return
        listenPalette(uid)
        listener?.remove()
        firstSnapshotDone = false
        syncStatus = "Sincronizando…"
        listener = pagesCol(uid).addSnapshotListener { snap, err ->
            if (err != null) {
                syncStatus = "Erro ao sincronizar: ${err.localizedMessage ?: "desconhecido"}"
                return@addSnapshotListener
            }
            if (snap == null) return@addSnapshotListener
            applyRemote(snap)
            firstSnapshotDone = true
            pushChanges()
            if (!snap.metadata.hasPendingWrites()) {
                syncStatus = if (snap.metadata.isFromCache) "Sem internet — salvo no aparelho" else "Sincronizado"
            }
        }
    }

    private fun applyRemote(snap: QuerySnapshot) {
        var changed = false
        val hadRemote = snap.documents.isNotEmpty()
        for (doc in snap.documents) {
            val upd = doc.getLong("updatedAt") ?: 0L
            val deleted = doc.getBoolean("deleted") == true
            pushed[doc.id] = maxOf(pushed[doc.id] ?: 0L, upd)
            val local = pages[doc.id]
            if (deleted) {
                if (local != null && local.updatedAt <= upd) {
                    pages.remove(doc.id); changed = true
                }
                continue
            }
            if (local == null || upd > local.updatedAt) {
                val json = doc.getString("data") ?: continue
                val p = runCatching { store.pageFrom(JSONObject(json)) }.getOrNull() ?: continue
                pages[p.id] = p
                hist.remove(p.id)
                changed = true
            }
        }
        // primeiro login num aparelho novo: descarta a página de boas-vindas que nunca foi mexida
        if (!firstSnapshotDone && hadRemote) {
            val wid = prefs.getString("welcomeId", null)
            val w = if (wid != null) pages[wid] else null
            if (wid != null && w != null && w.updatedAt == w.createdAt && snap.documents.none { it.id == wid }) {
                pages.remove(wid); changed = true
            }
        }
        if (changed) {
            val snapshot = pages.values.toList()
            viewModelScope.launch(Dispatchers.IO) { runCatching { store.save(snapshot) } }
        }
    }

    /** Envia para a nuvem as páginas alteradas desde o último envio. */
    private fun pushChanges() {
        val uid = auth?.currentUser?.uid ?: return
        val firestore = db ?: return
        if (!firstSnapshotDone) return
        val col = pagesCol(uid)
        var batch = firestore.batch()
        var count = 0
        var total = 0
        fun flush() {
            if (count == 0) return
            syncStatus = "Enviando…"
            batch.commit()
                .addOnSuccessListener { syncStatus = "Sincronizado" }
                .addOnFailureListener { syncStatus = "Sem internet — será enviado depois" }
            batch = firestore.batch()
            count = 0
        }
        for (p in pages.values.toList()) {
            if ((pushed[p.id] ?: -1L) >= p.updatedAt) continue
            batch.set(
                col.document(p.id),
                mapOf("data" to store.pageTo(p).toString(), "updatedAt" to p.updatedAt, "deleted" to false),
            )
            pushed[p.id] = p.updatedAt
            count++; total++
            if (count >= 400) flush()
        }
        for (id in pendingDeletes.toList()) {
            batch.set(col.document(id), mapOf("data" to "", "updatedAt" to System.currentTimeMillis(), "deleted" to true))
            count++; total++
            if (count >= 400) flush()
        }
        pendingDeletes.clear()
        prefs.edit().putString("pendingDeletes", "").apply()
        flush()
    }

    fun syncNow() {
        pushChanges()
        if (auth?.currentUser != null && syncStatus.isBlank()) syncStatus = "Sincronizado"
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
        markerHex = ""
        prefs.edit().putString("markerHex", "").apply()
        markerColor = color
        prefs.edit().putInt("markerColor", color).apply()
    }

    // ================= persistência =================

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(400)
            pushChanges()
            val snapshot = pages.values.toList()
            withContext(Dispatchers.IO) { store.save(snapshot) }
        }
    }

    fun saveNow() {
        saveJob?.cancel()
        pushChanges()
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
        record(p)
        pages[id] = f(p).copy(updatedAt = System.currentTimeMillis())
        scheduleSave()
    }

    // ================= desfazer / refazer =================

    private fun record(old: Page) {
        if (restoring) return
        val h = hist.getOrPut(old.id) { Hist() }
        val t = System.currentTimeMillis()
        if (t - h.lastAt > 700 || h.undo.isEmpty()) {
            h.undo.addLast(old)
            if (h.undo.size > 200) h.undo.removeFirst()
            histVersion++
        }
        h.lastAt = t
        if (h.redo.isNotEmpty()) { h.redo.clear(); histVersion++ }
    }

    fun canUndo(pageId: String): Boolean = histVersion >= 0 && hist[pageId]?.undo?.isNotEmpty() == true
    fun canRedo(pageId: String): Boolean = histVersion >= 0 && hist[pageId]?.redo?.isNotEmpty() == true

    private fun restore(pageId: String, target: Page) {
        restoring = true
        pages[pageId] = target.copy(updatedAt = System.currentTimeMillis())
        restoring = false
        focus = null; slash = null; selected.clear()
        scheduleSave()
        histVersion++
    }

    fun undo(pageId: String) {
        val h = hist[pageId] ?: return
        val prev = h.undo.removeLastOrNull() ?: return
        val cur = pages[pageId] ?: return
        h.redo.addLast(cur); h.lastAt = 0L
        restore(pageId, prev)
    }

    fun redo(pageId: String) {
        val h = hist[pageId] ?: return
        val next = h.redo.removeLastOrNull() ?: return
        val cur = pages[pageId] ?: return
        h.undo.addLast(cur); h.lastAt = 0L
        restore(pageId, next)
    }

    // ================= fonte, paleta e marca-texto =================

    fun setAppFontIndex(i: Int) { appFont = i; prefs.edit().putInt("appFont", i).apply() }

    fun addPalette(hex: String) {
        val h = hex.lowercase()
        if (!isHex(h) || h in palette) return
        palette.add(h); savePalette()
    }

    fun removePalette(hex: String) { palette.remove(hex); savePalette() }

    private fun savePalette() {
        prefs.edit().putString("palette", palette.joinToString(",")).apply()
        pushPalette()
    }

    private fun pushPalette() {
        val uid = auth?.currentUser?.uid ?: return
        val firestore = db ?: return
        firestore.collection("users").document(uid).collection("meta").document("settings")
            .set(mapOf("palette" to palette.toList(), "updatedAt" to System.currentTimeMillis()), SetOptions.merge())
    }

    private fun listenPalette(uid: String) {
        val firestore = db ?: return
        metaListener?.remove()
        metaListener = firestore.collection("users").document(uid).collection("meta").document("settings")
            .addSnapshotListener { d, _ ->
                val remote = (d?.get("palette") as? List<*>)?.filterIsInstance<String>()?.filter { isHex(it) } ?: emptyList()
                val merged = (palette.toList() + remote).distinct()
                if (merged != palette.toList()) {
                    palette.clear(); palette.addAll(merged)
                    prefs.edit().putString("palette", palette.joinToString(",")).apply()
                }
                if (merged.size != remote.size) pushPalette()
            }
    }

    fun chooseMarkerHex(hex: String) {
        eraser = false
        markerHex = hex
        prefs.edit().putString("markerHex", hex).apply()
    }

    // ================= seleção de vários blocos =================

    fun toggleSelect(id: String) { if (id in selected) selected.remove(id) else selected.add(id) }
    fun clearSelection() { selected.clear() }

    private fun ordered(pageId: String, ids: Collection<String>): List<String> {
        val set = ids.toSet()
        return pages[pageId]?.blocks?.filter { it.id in set }?.map { it.id } ?: emptyList()
    }

    fun withChildren(pageId: String, id: String): List<String> {
        val bl = pages[pageId]?.blocks ?: return emptyList()
        val i = bl.indexOfFirst { it.id == id }
        if (i < 0) return emptyList()
        val out = arrayListOf(id)
        var k = i + 1
        while (k < bl.size && bl[k].indent > bl[i].indent) { out.add(bl[k].id); k++ }
        return out
    }

    /** Move um grupo de blocos para antes de beforeId (null = fim). */
    fun moveGroup(pageId: String, ids: List<String>, beforeId: String?) {
        val set = ids.toSet()
        if (beforeId != null && beforeId in set) return
        updateBlocks(pageId) { list ->
            val moving = list.filter { it.id in set }
            if (moving.isEmpty()) return@updateBlocks
            val rest = list.filterNot { it.id in set }.toMutableList()
            var at = if (beforeId == null) rest.size else rest.indexOfFirst { it.id == beforeId }
            if (at < 0) at = rest.size
            val prev = rest.getOrNull(at - 1)
            val maxInd = if (prev == null) 0 else prev.indent + 1
            val d = minOf(moving[0].indent, maxInd) - moving[0].indent
            rest.addAll(at, moving.map { it.copy(indent = maxOf(0, it.indent + d)) })
            list.clear(); list.addAll(rest)
        }
    }

    fun deleteBlocks(pageId: String, ids: Collection<String>) {
        val set = ids.toSet()
        pages[pageId]?.blocks?.filter { it.id in set && it.type == BlockType.PAGE && it.pageId != null }?.forEach { trashPage(it.pageId!!) }
        updateBlocks(pageId) { list -> list.removeAll { it.id in set } }
        selected.clear()
    }

    fun duplicateBlocks(pageId: String, ids: Collection<String>) {
        val ord = ordered(pageId, ids)
        if (ord.isEmpty()) return
        val copies = ord.mapNotNull { block(pageId, it) }.filter { it.type != BlockType.PAGE }.map { it.copy(id = newId()) }
        updateBlocks(pageId) { list ->
            val at = list.indexOfFirst { it.id == ord.last() } + 1
            list.addAll(at, copies)
        }
        selected.clear(); selected.addAll(copies.map { it.id })
    }

    fun indentBlocks(pageId: String, ids: Collection<String>, delta: Int) = ordered(pageId, ids).forEach { indent(pageId, it, delta) }

    fun moveSelected(pageId: String, dir: Int) {
        val ids = ordered(pageId, selected)
        if (ids.isEmpty()) return
        val bl = pages[pageId]?.blocks ?: return
        val first = bl.indexOfFirst { it.id == ids.first() }
        val last = bl.indexOfFirst { it.id == ids.last() }
        if (dir < 0 && first > 0) moveGroup(pageId, ids, bl[first - 1].id)
        if (dir > 0 && last < bl.size - 1) moveGroup(pageId, ids, bl.getOrNull(last + 2)?.id)
    }

    /** field = "bg" ou "color"; value = nome da cor, #hex ou null. */
    fun setBlocksColor(pageId: String, ids: Collection<String>, field: String, value: String?) {
        val set = ids.toSet()
        updateBlocks(pageId) { list ->
            for (i in list.indices) if (list[i].id in set) {
                list[i] = if (field == "bg") list[i].copy(bg = value) else list[i].copy(color = value)
            }
        }
    }

    // ================= tabelas =================

    private fun setRows(pageId: String, blockId: String, f: (List<List<String>>) -> List<List<String>>) =
        setBlock(pageId, blockId) { b -> b.copy(rows = f(b.rows.ifEmpty { emptyRows() })) }

    fun setCell(pageId: String, blockId: String, r: Int, c: Int, v: String) = setRows(pageId, blockId) { rows ->
        rows.mapIndexed { i, row -> if (i == r) row.mapIndexed { j, x -> if (j == c) v.replace('\n', ' ') else x } else row }
    }

    fun tableAddRow(pageId: String, blockId: String, at: Int? = null) = setRows(pageId, blockId) { rows ->
        val w = rows.firstOrNull()?.size ?: 1
        rows.toMutableList().apply { add((at ?: size).coerceIn(0, size), List(w) { "" }) }
    }

    fun tableAddCol(pageId: String, blockId: String, at: Int? = null) = setRows(pageId, blockId) { rows ->
        rows.map { r -> r.toMutableList().apply { add((at ?: size).coerceIn(0, size), "") } }
    }

    fun tableDelRow(pageId: String, blockId: String, r: Int) {
        val b = block(pageId, blockId) ?: return
        if (b.rows.size <= 1) deleteBlock(pageId, blockId) else setRows(pageId, blockId) { rows -> rows.filterIndexed { i, _ -> i != r } }
    }

    fun tableDelCol(pageId: String, blockId: String, c: Int) {
        val b = block(pageId, blockId) ?: return
        if ((b.rows.firstOrNull()?.size ?: 0) <= 1) deleteBlock(pageId, blockId)
        else setRows(pageId, blockId) { rows -> rows.map { r -> r.filterIndexed { j, _ -> j != c } } }
    }

    fun tableToggleHeader(pageId: String, blockId: String) = setBlock(pageId, blockId) { it.copy(header = !it.header) }

    // ================= equações =================

    /** Define o link de um bloco de imagem ou vídeo (troca o tipo se o link for do outro). */
    fun setMedia(pageId: String, blockId: String, url: String) {
        val u = url.trim()
        val m = Media.fromText(u)
        setBlock(pageId, blockId) { it.copy(type = m?.type ?: it.type, text = m?.text ?: u, marks = emptyList()) }
    }

    fun setMathBlock(pageId: String, blockId: String, latex: String) = setBlock(pageId, blockId) { it.copy(text = latex.trim()) }

    /** Troca [s, e) por uma equação na linha e devolve a posição dela. */
    fun insertInlineMath(pageId: String, blockId: String, s: Int, e: Int, latex: String): Int {
        val b = block(pageId, blockId) ?: return -1
        val st = s.coerceIn(0, b.text.length)
        val en = e.coerceIn(st, b.text.length)
        val nt = b.text.substring(0, st) + OBJ + b.text.substring(en)
        setBlock(pageId, blockId) {
            val adj = Marks.clamp(Marks.adjust(it.text, nt, it.marks), nt.length).filterNot { m -> m.type == MarkType.MATH && m.start == st }
            it.copy(text = nt, marks = adj + Mark(MarkType.MATH, st, st + 1, value = latex))
        }
        return st
    }

    fun setInlineMath(pageId: String, blockId: String, pos: Int, latex: String) {
        val b = block(pageId, blockId) ?: return
        if (latex.isBlank()) {
            if (pos in b.text.indices && b.text[pos] == OBJ) updateText(pageId, blockId, b.text.removeRange(pos, pos + 1))
            return
        }
        setBlock(pageId, blockId) { it.copy(marks = it.marks.map { m -> if (m.type == MarkType.MATH && m.start == pos) m.copy(value = latex.trim()) else m }) }
    }

    /** Botão √: transforma a seleção em equação, edita a que está no cursor ou cria uma nova. */
    fun mathAtSelection() {
        val e = editing ?: return
        val b = block(e.pageId, e.blockId) ?: return
        val s = e.selection.min.coerceIn(0, b.text.length)
        val en = e.selection.max.coerceIn(0, b.text.length)
        if (en > s) {
            val src = b.text.substring(s, en).replace(OBJ.toString(), "")
            val pos = insertInlineMath(e.pageId, b.id, s, en, src)
            mathEdit = b.id to pos
            return
        }
        val near = b.marks.firstOrNull { it.type == MarkType.MATH && (it.start == s || it.end == s) }
        if (near != null) { mathEdit = b.id to near.start; return }
        val pos = insertInlineMath(e.pageId, b.id, s, s, "")
        mathEdit = b.id to pos
    }

    // ================= colar e digitar Markdown =================

    /** Cola Markdown no meio de um bloco: a primeira linha fica no bloco, as outras viram blocos novos. */
    fun pasteMarkdown(pageId: String, blockId: String, head: String, headMarks: List<Mark>, inserted: String, tail: String, tailMarks: List<Mark>) {
        val b = block(pageId, blockId) ?: return
        val parsed = Markdown.parse(inserted).toMutableList()
        if (parsed.isEmpty()) { updateText(pageId, blockId, head + tail); return }
        if (parsed.size == 1 && parsed[0].type == BlockType.TEXT) {
            val f = parsed[0]
            setBlock(pageId, blockId) {
                it.copy(text = head + f.text + tail, marks = Marks.normalize(headMarks + Marks.shift(f.marks, head.length) + Marks.shift(tailMarks, head.length + f.text.length)))
            }
            focus = FocusTarget(blockId, head.length + f.text.length)
            return
        }
        var first = b
        val p0 = parsed[0].type
        if (head.isBlank() && tail.isBlank() && (p0 == BlockType.IMAGE || p0 == BlockType.VIDEO)) {
            val f = parsed.removeAt(0)
            val after = if (parsed.isEmpty()) listOf(Block(indent = b.indent)) else parsed.map { it.copy(indent = minOf(it.indent + (if (it.type == BlockType.TEXT) 0 else b.indent), 8)) }
            updateBlocks(pageId) { list ->
                val i = list.indexOfFirst { it.id == blockId }
                if (i >= 0) { list[i] = b.copy(type = f.type, text = f.text, marks = emptyList()); list.addAll(i + 1, after) }
            }
            editing = null
            val last = after.last()
            focus = if (last.type.hasText) FocusTarget(last.id, last.text.length) else null
            return
        }
        if (head.isBlank() && parsed[0].type.hasText) {
            val f = parsed.removeAt(0)
            first = b.copy(type = f.type, text = f.text, marks = f.marks, checked = f.checked, indent = maxOf(b.indent, f.indent))
        } else if (parsed[0].type == BlockType.TEXT) {
            val f = parsed.removeAt(0)
            first = b.copy(text = head + f.text, marks = Marks.normalize(headMarks + Marks.shift(f.marks, head.length)))
        } else {
            first = b.copy(text = head, marks = headMarks)
        }
        val added = parsed.map { it.copy(indent = minOf(it.indent + (if (it.type == BlockType.TEXT) 0 else b.indent), 8)) }.toMutableList()
        var lastId = first.id
        var focusTo: FocusTarget? = null
        if (tail.isNotEmpty()) {
            val last = added.lastOrNull() ?: first
            if (last.type.hasText) {
                val at = last.text.length
                val merged = last.copy(text = last.text + tail, marks = Marks.normalize(last.marks + Marks.shift(tailMarks, at)))
                if (added.isEmpty()) first = merged else added[added.size - 1] = merged
                focusTo = FocusTarget(merged.id, at)
            } else {
                val nb = Block(text = tail, marks = tailMarks)
                added.add(nb); focusTo = FocusTarget(nb.id, 0)
            }
        } else {
            val last = added.lastOrNull() ?: first
            if (last.type.hasText) focusTo = FocusTarget(last.id, last.text.length)
        }
        updateBlocks(pageId) { list ->
            val i = list.indexOfFirst { it.id == blockId }
            if (i >= 0) { list[i] = first; list.addAll(i + 1, added) }
        }
        lastId = added.lastOrNull()?.id ?: lastId
        focus = focusTo
    }

    /** Atalhos ao digitar (**negrito**, `código`, $$fórmula$$…). Devolve a nova posição do cursor ou -1. */
    fun tryInlineMarkdown(pageId: String, blockId: String, caret: Int): Int {
        val b = block(pageId, blockId) ?: return -1
        if (b.type == BlockType.CODE || caret <= 0 || caret > b.text.length) return -1
        val before = b.text.substring(0, caret)
        Regex("\\$\\$([^$]+)\\$\\$$").find(before)?.let { m ->
            val st = caret - m.value.length
            insertInlineMath(pageId, blockId, st, caret, m.groupValues[1].trim())
            return st + 1
        }
        for ((re, type, n) in Markdown.TYPING) {
            val m = re.find(before) ?: continue
            val inner = m.groupValues[1]
            val st = caret - inner.length - n * 2
            if (st < 0) continue
            val nt = b.text.substring(0, st) + inner + b.text.substring(caret)
            setBlock(pageId, blockId) {
                val adj = Marks.clamp(Marks.adjust(it.text, nt, it.marks), nt.length)
                val marks = if (type == MarkType.HIGHLIGHT) Marks.paint(adj, type, st, st + inner.length, markerColor, markerHex.ifEmpty { null })
                else Marks.normalize(Marks.remove(adj, st, st + inner.length) { x -> x.type == type } + Mark(type, st, st + inner.length))
                it.copy(text = nt, marks = marks)
            }
            return st + inner.length
        }
        return -1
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
        pendingDeletes.addAll(ids)
        prefs.edit().putString("pendingDeletes", pendingDeletes.joinToString(",")).apply()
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
        if (prev.type == BlockType.DIVIDER || prev.type == BlockType.PAGE) {
            updateBlocks(pageId) { list -> list.removeAt(i - 1) }
            focus = FocusTarget(blockId, 0)
            return
        }
        if (!prev.type.hasText) return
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
            BlockType.TABLE -> {
                val first = b.text.replace(OBJ.toString(), "")
                setBlock(pageId, blockId) {
                    it.copy(type = BlockType.TABLE, rows = emptyRows().mapIndexed { r, row -> if (r == 0) listOf(first) + row.drop(1) else row },
                        header = true, text = "", marks = emptyList())
                }
            }
            BlockType.IMAGE, BlockType.VIDEO -> {
                val guess = Media.fromText(b.text.replace(OBJ.toString(), ""))
                setBlock(pageId, blockId) { it.copy(type = type, text = guess?.text ?: "", marks = emptyList(), rows = emptyList()) }
                editing = null
                if (guess == null) mediaEdit = blockId
            }
            BlockType.MATH -> {
                val src = b.marks.firstOrNull { it.type == MarkType.MATH }?.value ?: b.text.replace(OBJ.toString(), "")
                setBlock(pageId, blockId) { it.copy(type = BlockType.MATH, text = src, marks = emptyList()) }
                mathEdit = blockId to -1
            }
            else -> {
                if (b.type == BlockType.MATH) {
                    val src = b.text
                    setBlock(pageId, blockId) {
                        it.copy(type = type, text = if (src.isBlank()) "" else OBJ.toString(),
                            marks = if (src.isBlank()) emptyList() else listOf(Mark(MarkType.MATH, 0, 1, value = src)))
                    }
                } else if (b.type == BlockType.IMAGE || b.type == BlockType.VIDEO) {
                    setBlock(pageId, blockId) { it.copy(type = type, text = "", marks = emptyList()) }
                } else if (b.type == BlockType.TABLE) {
                    setBlock(pageId, blockId) { it.copy(type = type, text = it.rows.flatten().joinToString(" ").trim(), rows = emptyList()) }
                } else setBlock(pageId, blockId) { it.copy(type = type) }
                focus = FocusTarget(blockId, block(pageId, blockId)?.text?.length ?: 0)
            }
        }
    }

    /** Insere um bloco novo do tipo escolhido logo abaixo. */
    fun insertTypeAfter(pageId: String, afterId: String?, type: BlockType) {
        if (type == BlockType.IMAGE || type == BlockType.VIDEO) {
            val nb = Block(type = type, indent = afterId?.let { block(pageId, it)?.indent } ?: 0)
            insertAfter(pageId, afterId, nb, focusIt = false)
            editing = null
            mediaEdit = nb.id
            return
        }
        if (type == BlockType.TABLE || type == BlockType.MATH) {
            val nb = Block(type = type, rows = if (type == BlockType.TABLE) emptyRows() else emptyList(),
                indent = afterId?.let { block(pageId, it)?.indent } ?: 0)
            insertAfter(pageId, afterId, nb, focusIt = false)
            if (type == BlockType.MATH) mathEdit = nb.id to -1
            return
        }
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
            "``` " to BlockType.CODE, "#### " to BlockType.H3, "+ " to BlockType.BULLET, "1) " to BlockType.NUMBERED,
            "[x] " to BlockType.TODO, "$$ " to BlockType.MATH,
        ).sortedByDescending { it.first.length }
        for ((prefix, type) in rules) {
            if (newText.startsWith(prefix) && !b.text.startsWith(prefix)) {
                val rest = newText.removePrefix(prefix)
                if (type == BlockType.MATH) {
                    setBlock(pageId, b.id) { it.copy(type = BlockType.MATH, text = rest, marks = emptyList()) }
                    mathEdit = b.id to -1
                    return true
                }
                setBlock(pageId, b.id) {
                    it.copy(type = type, text = rest, checked = prefix == "[x] ",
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

    /** Aplica cor (índice ou #hex) na seleção; sem seleção vale o bloco todo. color e hex nulos = apagar. */
    fun paintSelection(type: MarkType, color: Int?, hex: String?) {
        val (pageId, blockId, r) = selectionRange() ?: return
        setBlock(pageId, blockId) { b ->
            val s = if (r.isEmpty()) 0 else r.first
            val e = if (r.isEmpty()) b.text.length else r.last + 1
            b.copy(marks = Marks.paint(b.marks, type, s, e, color, hex))
        }
    }

    // ================= marca-texto de arrastar =================

    /** Aplica o marca-texto (ou a borracha) em vários blocos de uma vez. */
    fun applyHighlightRanges(pageId: String, ranges: Map<String, IntRange>) {
        if (ranges.isEmpty()) return
        val color: Int? = if (eraser) null else markerColor
        val hex: String? = if (eraser) null else markerHex.ifEmpty { null }
        updateBlocks(pageId) { list ->
            for (i in list.indices) {
                val r = ranges[list[i].id] ?: continue
                if (r.isEmpty()) continue
                val b = list[i]
                val s = r.first.coerceIn(0, b.text.length)
                val e = (r.last + 1).coerceIn(0, b.text.length)
                list[i] = b.copy(marks = Marks.paint(b.marks, MarkType.HIGHLIGHT, s, e, color, hex))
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
        sb.append("# ").append(displayIcon(p.icon, "").let { if (it.isNotEmpty()) "$it " else "" }).append(p.title.ifBlank { "Sem título" }).append("\n\n")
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
                BlockType.MATH -> "$$\n${b.text}\n$$"
                BlockType.TABLE -> Markdown.tableToMarkdown(b.rows)
                BlockType.IMAGE -> if (b.text.startsWith("data:")) "![imagem](imagem enviada)" else "![](${b.text})"
                BlockType.VIDEO -> b.text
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
        prefs.edit().putString("welcomeId", welcome.id).apply()
        scheduleSave()
    }
}
