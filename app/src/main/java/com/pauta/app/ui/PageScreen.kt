package com.pauta.app.ui

import android.content.Intent
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.pauta.app.AppViewModel
import com.pauta.app.FocusTarget
import com.pauta.app.SLASH_OPTIONS
import com.pauta.app.SlashOption
import com.pauta.app.model.Block
import com.pauta.app.model.BlockType
import com.pauta.app.model.MarkType
import com.pauta.app.model.OBJ
import com.pauta.app.model.Page
import com.pauta.app.normalizeSearch
import kotlinx.coroutines.launch

private sealed interface Sheet {
    data class Insert(val afterId: String?) : Sheet
    data class Transform(val ids: List<String>) : Sheet
    data object Colors : Sheet
    data class BlockActions(val blockId: String) : Sheet
    data class BlockColors(val ids: List<String>) : Sheet
    data class Icon(val calloutBlockId: String?) : Sheet
    data object Cover : Sheet
    data object Highlights : Sheet
}

private data class Hit(val blockId: String, val offset: Int)

private class DragState {
    var anchor: Hit? = null
    var pos: Offset? = null
    var moved = false
    var container: LayoutCoordinates? = null
}

fun iconFor(type: BlockType): ImageVector = when (type) {
    BlockType.TEXT -> Icons.Filled.Notes
    BlockType.H1, BlockType.H2, BlockType.H3 -> Icons.Filled.Title
    BlockType.BULLET -> Icons.Filled.FormatListBulleted
    BlockType.NUMBERED -> Icons.Filled.FormatListNumbered
    BlockType.TODO -> Icons.Filled.CheckBox
    BlockType.TOGGLE -> Icons.Filled.KeyboardArrowRight
    BlockType.QUOTE -> Icons.Filled.FormatQuote
    BlockType.CALLOUT -> Icons.Filled.Lightbulb
    BlockType.CODE -> Icons.Filled.Code
    BlockType.MATH -> Icons.Filled.Functions
    BlockType.TABLE -> Icons.Filled.TableChart
    BlockType.IMAGE -> Icons.Filled.Image
    BlockType.VIDEO -> Icons.Filled.SmartDisplay
    BlockType.DIVIDER -> Icons.Filled.HorizontalRule
    BlockType.PAGE -> Icons.Filled.Description
}

private fun computeVisible(blocks: List<Block>): List<Block> {
    val out = ArrayList<Block>()
    var hideDeeperThan: Int? = null
    for (b in blocks) {
        val h = hideDeeperThan
        if (h != null) {
            if (b.indent > h) continue else hideDeeperThan = null
        }
        out.add(b)
        if (b.type == BlockType.TOGGLE && b.collapsed) hideDeeperThan = b.indent
    }
    return out
}

private fun computeNumbers(visible: List<Block>): Map<String, Int> {
    val numbers = HashMap<String, Int>()
    val counters = IntArray(10)
    for (b in visible) {
        val i = b.indent.coerceIn(0, 9)
        for (j in i + 1..9) counters[j] = 0
        if (b.type == BlockType.NUMBERED) {
            counters[i]++
            numbers[b.id] = counters[i]
        } else counters[i] = 0
    }
    return numbers
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PageScreen(vm: AppViewModel, pageId: String) {
    val page = vm.pages[pageId]
    if (page == null || page.trashed) {
        LaunchedEffect(pageId) { vm.back() }
        return
    }
    val context = LocalContext.current
    val dark = LocalDark.current
    val cs = MaterialTheme.colorScheme
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var menuOpen by remember { mutableStateOf(false) }

    val appFont = LocalAppFont.current
    val font = if (page.font == 0) appFont else (PAGE_FONTS.getOrNull(page.font)?.second ?: appFont)
    val visible = remember(page.blocks) { computeVisible(page.blocks) }
    val numbers = remember(visible) { computeNumbers(visible) }
    val highlightable = remember(visible) { visible.filter { it.type.hasText } }
    val highlightableRef = rememberUpdatedState(highlightable)

    // ---------- arrastar blocos pela alça ----------
    var dragIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var dragDy by remember { mutableStateOf(0f) }

    fun endBlockDrag() {
        val ids = dragIds
        if (ids.isEmpty()) return
        val info = listState.layoutInfo.visibleItemsInfo
        val lead = info.firstOrNull { it.key == ids.first() }
        if (lead != null) {
            val center = lead.offset + lead.size / 2f + dragDy
            val target = info.filter { val k = it.key as? String; k != null && k != "header" && k != "footer" && k !in ids }
                .firstOrNull { it.offset + it.size / 2f > center }?.key as? String
            vm.moveGroup(pageId, ids, target)
        }
        dragIds = emptyList(); dragDy = 0f
    }

    // ---------- marca-texto de arrastar ----------
    val geoms = remember(pageId) { HashMap<String, BlockGeom>() }
    val drag = remember { DragState() }
    var preview by remember { mutableStateOf<Map<String, IntRange>>(emptyMap()) }
    val markerCss = parseHex(vm.markerHex.ifEmpty { null }) ?: HIGHLIGHTS.getOrNull(vm.markerColor)?.second ?: HIGHLIGHTS[0].second
    val previewColor = if (vm.eraser) cs.background else if (dark) markerCss.copy(alpha = 0.42f) else markerCss

    fun hitTest(pos: Offset): Hit? {
        val container = drag.container ?: return null
        if (!container.isAttached) return null
        var best: Hit? = null
        var bestDist = Float.MAX_VALUE
        for (b in highlightableRef.value) {
            val g = geoms[b.id] ?: continue
            val c = g.coords ?: continue
            val l = g.layout ?: continue
            if (!c.isAttached) continue
            val local = c.localPositionOf(container, pos)
            val h = c.size.height.toFloat()
            val dist = when {
                local.y < 0f -> -local.y
                local.y > h -> local.y - h
                else -> 0f
            }
            if (dist < bestDist) {
                bestDist = dist
                val clamped = Offset(local.x.coerceIn(0f, c.size.width.toFloat()), local.y.coerceIn(0f, maxOf(0f, h - 1f)))
                best = Hit(b.id, l.getOffsetForPosition(clamped).coerceIn(0, b.text.length))
            }
        }
        return best
    }

    fun updatePreview() {
        val a = drag.anchor ?: return
        val pos = drag.pos ?: return
        val f = hitTest(pos) ?: return
        val list = highlightableRef.value
        val ia = list.indexOfFirst { it.id == a.blockId }
        val ib = list.indexOfFirst { it.id == f.blockId }
        if (ia < 0 || ib < 0) return
        val forward = ia < ib || (ia == ib && a.offset <= f.offset)
        val (si, so) = if (forward) ia to a.offset else ib to f.offset
        val (ei, eo) = if (forward) ib to f.offset else ia to a.offset
        val map = HashMap<String, IntRange>()
        for (k in si..ei) {
            val b = list[k]
            val st = if (k == si) so else 0
            val en = if (k == ei) eo else b.text.length
            if (en > st) map[b.id] = st until en
        }
        preview = map
    }

    LaunchedEffect(vm.markerMode) {
        if (!vm.markerMode) return@LaunchedEffect
        while (true) {
            withFrameNanos { }
            val pos = drag.pos ?: continue
            val c = drag.container ?: continue
            if (!drag.moved) continue
            val h = c.size.height.toFloat()
            val zone = 80f * density
            val dy = when {
                pos.y < zone -> -(zone - pos.y) / zone * 24f
                pos.y > h - zone -> (pos.y - (h - zone)) / zone * 24f
                else -> 0f
            }
            if (dy != 0f) { listState.scrollBy(dy); updatePreview() }
        }
    }

    val markerInput = if (vm.markerMode) Modifier.pointerInput(pageId) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val anchor = hitTest(down.position) ?: return@awaitEachGesture
            down.consume()
            drag.anchor = anchor; drag.pos = down.position; drag.moved = false
            val slop = viewConfiguration.touchSlop * 0.5f
            while (true) {
                val ev = awaitPointerEvent(PointerEventPass.Initial)
                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                if (!ch.pressed) { ch.consume(); break }
                ch.consume()
                drag.pos = ch.position
                if (!drag.moved && (ch.position - down.position).getDistance() > slop) drag.moved = true
                if (drag.moved) updatePreview()
            }
            val moved = drag.moved
            val ranges = preview
            drag.anchor = null; drag.pos = null; drag.moved = false
            if (moved) vm.applyHighlightRanges(pageId, ranges) else vm.removeHighlightAt(pageId, anchor.blockId, anchor.offset)
            preview = emptyMap()
        }
    } else Modifier

    val imeVisible = WindowInsets.isImeVisible
    val editingHere = vm.editing?.takeIf { it.pageId == pageId }
    val selection = vm.selected.toList()

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar") } },
                title = {
                    val crumbs = vm.breadcrumb(pageId)
                    Column {
                        if (crumbs.size > 1) Text(
                            crumbs.dropLast(1).joinToString(" / ") { pageTitle(it) },
                            fontSize = 12.sp, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(pageTitle(page), fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                actions = {
                    IconButton(onClick = { vm.undo(pageId) }, enabled = vm.canUndo(pageId)) { Icon(Icons.AutoMirrored.Filled.Undo, "Desfazer") }
                    IconButton(onClick = { vm.redo(pageId) }, enabled = vm.canRedo(pageId)) { Icon(Icons.AutoMirrored.Filled.Redo, "Refazer") }
                    IconButton(onClick = {
                        if (!vm.markerMode) { focusManager.clearFocus(); keyboard?.hide(); vm.slash = null; vm.clearSelection() }
                        vm.markerMode = !vm.markerMode
                    }) { Icon(Icons.Filled.BorderColor, "Marca-texto", tint = if (vm.markerMode) markerCss else cs.onBackground) }
                    Box {
                        IconButton(onClick = { menuOpen = true }) { Icon(Icons.Filled.MoreVert, "Mais") }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(if (page.favorite) "Remover dos favoritos" else "Adicionar aos favoritos") },
                                leadingIcon = { Icon(if (page.favorite) Icons.Filled.Star else Icons.Filled.StarBorder, null) },
                                onClick = { menuOpen = false; vm.toggleFavorite(pageId) },
                            )
                            DropdownMenuItem(text = { Text("Ver marcações") }, leadingIcon = { Icon(Icons.Filled.Highlight, null) },
                                onClick = { menuOpen = false; sheet = Sheet.Highlights })
                            DropdownMenuItem(
                                text = { Text("Fonte da página: " + if (page.font == 0) "Padrão" else PAGE_FONTS[page.font.coerceIn(0, PAGE_FONTS.lastIndex)].first) },
                                leadingIcon = { Icon(Icons.Filled.FontDownload, null) },
                                onClick = { vm.updatePage(pageId) { it.copy(font = (it.font + 1) % PAGE_FONTS.size) } },
                            )
                            DropdownMenuItem(text = { Text("Capa") }, leadingIcon = { Icon(Icons.Filled.Image, null) },
                                onClick = { menuOpen = false; sheet = Sheet.Cover })
                            DropdownMenuItem(text = { Text("Ícone") }, leadingIcon = { Icon(Icons.Filled.EmojiEmotions, null) },
                                onClick = { menuOpen = false; sheet = Sheet.Icon(null) })
                            DropdownMenuItem(text = { Text("Duplicar página") }, leadingIcon = { Icon(Icons.Filled.ContentCopy, null) },
                                onClick = { menuOpen = false; vm.duplicatePage(pageId)?.let { vm.openPage(it) } })
                            DropdownMenuItem(
                                text = { Text("Compartilhar como Markdown") }, leadingIcon = { Icon(Icons.Filled.Share, null) },
                                onClick = {
                                    menuOpen = false
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, pageTitle(page))
                                        putExtra(Intent.EXTRA_TEXT, vm.toMarkdown(pageId))
                                    }
                                    context.startActivity(Intent.createChooser(send, "Compartilhar página"))
                                },
                            )
                            DropdownMenuItem(text = { Text("Mover para a lixeira") }, leadingIcon = { Icon(Icons.Filled.Delete, null) },
                                onClick = { menuOpen = false; vm.trashPage(pageId) })
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = cs.background),
            )
        },
        bottomBar = {
            Column(Modifier.windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))) {
                when {
                    selection.isNotEmpty() -> SelectionBar(
                        vm, pageId, selection,
                        onColors = { sheet = Sheet.BlockColors(selection) },
                        onTransform = { sheet = Sheet.Transform(selection) },
                    )
                    vm.markerMode -> MarkerBar(vm)
                    editingHere != null && imeVisible -> {
                        val sl = vm.slash
                        if (sl != null && vm.block(pageId, sl.blockId) != null) SlashMenu(sl.query) { opt -> vm.applySlash(pageId, opt) }
                        EditorToolbar(
                            vm = vm, pageId = pageId,
                            onInsert = { sheet = Sheet.Insert(editingHere.blockId) },
                            onTransform = { sheet = Sheet.Transform(listOf(editingHere.blockId)) },
                            onColors = { sheet = Sheet.Colors },
                            onMore = { sheet = Sheet.BlockActions(editingHere.blockId) },
                            onHideKeyboard = { focusManager.clearFocus(); keyboard?.hide() },
                        )
                    }
                }
            }
        },
    ) { pad ->
        Box(
            Modifier.padding(pad).fillMaxSize().onGloballyPositioned { drag.container = it }.then(markerInput),
        ) {
            LazyColumn(state = listState, userScrollEnabled = !vm.markerMode && dragIds.isEmpty(), modifier = Modifier.fillMaxSize()) {
                item(key = "header") {
                    PageHeader(
                        vm = vm, page = page, marker = vm.markerMode, font = font,
                        onIcon = { sheet = Sheet.Icon(null) },
                        onCover = { sheet = Sheet.Cover },
                        onTitleEnter = {
                            val first = page.blocks.firstOrNull { it.type.hasText }
                            if (first != null) vm.focus = FocusTarget(first.id, 0) else vm.insertAfter(pageId, null, Block())
                        },
                    )
                }
                items(visible, key = { it.id }) { b ->
                    BlockRow(
                        vm = vm, pageId = pageId, block = b, number = numbers[b.id] ?: 1, font = font,
                        marker = vm.markerMode, preview = preview[b.id], previewColor = previewColor, geoms = geoms,
                        selected = b.id in vm.selected,
                        dragDy = if (b.id in dragIds) dragDy else null,
                        onHandleTap = { id -> focusManager.clearFocus(); vm.toggleSelect(id) },
                        onDragStart = { id ->
                            focusManager.clearFocus()
                            dragIds = if (id in vm.selected) vm.selected.toList().flatMap { vm.withChildren(pageId, it) }.distinct()
                            else vm.withChildren(pageId, id)
                            dragDy = 0f
                        },
                        onDrag = { dy -> dragDy += dy },
                        onDragEnd = { endBlockDrag() },
                        onBlockMenu = { sheet = Sheet.BlockActions(it) },
                        onCalloutIcon = { sheet = Sheet.Icon(it) },
                    )
                }
                item(key = "footer") {
                    Box(
                        Modifier.fillMaxWidth().height(220.dp).clickable(
                            interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = !vm.markerMode,
                        ) { vm.clearSelection(); vm.addBlockAtEnd(pageId) },
                    )
                }
            }
        }
    }

    // ---------- editor de equação ----------
    val me = vm.mathEdit
    if (me != null) {
        val (bid, pos) = me
        val b = vm.block(pageId, bid)
        if (b == null) vm.mathEdit = null
        else if (pos < 0) {
            MathDialog(b.text, block = true,
                onDone = { v -> vm.setMathBlock(pageId, bid, v); vm.mathEdit = null },
                onRemove = { vm.deleteBlock(pageId, bid); vm.mathEdit = null })
        } else {
            val cur = b.marks.firstOrNull { it.type == MarkType.MATH && it.start == pos }?.value.orEmpty()
            MathDialog(cur, block = false,
                onDone = { v -> vm.setInlineMath(pageId, bid, pos, v); vm.mathEdit = null },
                onRemove = { vm.setInlineMath(pageId, bid, pos, ""); vm.mathEdit = null })
        }
    }

    // ---------- link de imagem / vídeo ----------
    val mediaId = vm.mediaEdit
    if (mediaId != null) {
        val mb = vm.block(pageId, mediaId)
        if (mb == null || (mb.type != BlockType.IMAGE && mb.type != BlockType.VIDEO)) vm.mediaEdit = null
        else key(mediaId) { MediaLinkDialog(vm, pageId, mb) { vm.mediaEdit = null } }
    }

    // ---------- folhas inferiores ----------
    val current = sheet
    if (current != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = { sheet = null }, sheetState = sheetState) {
            when (current) {
                is Sheet.Insert -> BlockTypeList("Inserir bloco") { opt -> sheet = null; vm.insertTypeAfter(pageId, current.afterId, opt.type) }
                is Sheet.Transform -> BlockTypeList("Transformar em") { opt ->
                    sheet = null; current.ids.forEach { vm.convert(pageId, it, opt.type) }; vm.clearSelection()
                }
                Sheet.Colors -> TextColorSheet(vm) { sheet = null }
                is Sheet.BlockActions -> BlockActionsSheet(vm, pageId, current.blockId,
                    onTransform = { sheet = Sheet.Transform(listOf(current.blockId)) },
                    onColors = { sheet = Sheet.BlockColors(listOf(current.blockId)) },
                    onDone = { sheet = null })
                is Sheet.BlockColors -> BlockColorSheet(vm) { field, value ->
                    vm.setBlocksColor(pageId, current.ids, field, value); sheet = null
                }
                is Sheet.Icon -> IconPickerSheet(
                    vm = vm, allowRemove = current.calloutBlockId == null,
                    onPick = { v ->
                        val cid = current.calloutBlockId
                        if (cid == null) vm.updatePage(pageId) { it.copy(icon = v) }
                        else vm.setBlock(pageId, cid) { it.copy(emoji = v.ifEmpty { "i:lightbulb" }) }
                        sheet = null
                    },
                )
                Sheet.Cover -> CoverPickerSheet(vm, page) { cover, url ->
                    vm.updatePage(pageId) { it.copy(cover = cover, coverUrl = url, coverY = 50) }
                    sheet = null
                }
                Sheet.Highlights -> HighlightsSheet(vm, pageId,
                    onGo = { blockId ->
                        sheet = null
                        val idx = visible.indexOfFirst { it.id == blockId }
                        if (idx >= 0) scope.launch { listState.animateScrollToItem(idx + 1) }
                    },
                    onClearAll = { vm.clearAllHighlights(pageId); sheet = null })
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

// =====================================================================

@Composable
private fun PageHeader(
    vm: AppViewModel,
    page: Page,
    marker: Boolean,
    font: androidx.compose.ui.text.font.FontFamily,
    onIcon: () -> Unit,
    onCover: () -> Unit,
    onTitleEnter: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val hasCover = page.cover >= 0 || !page.coverUrl.isNullOrEmpty()
    Column(Modifier.fillMaxWidth()) {
        if (hasCover) {
            val url = page.coverUrl.orEmpty()
            val solid = parseHex(url.ifEmpty { null })
            val align = BiasAlignment(0f, (page.coverY.coerceIn(0, 100) - 50) / 50f)
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .clickable(enabled = !marker, onClick = onCover)
                    .then(
                        if (solid != null) Modifier.background(solid)
                        else if (url.isEmpty()) Modifier.background(COVERS[maxOf(page.cover, 0) % COVERS.size])
                        else Modifier.background(cs.surfaceContainer),
                    ),
            ) {
                if (url.startsWith("http")) {
                    AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, alignment = align, modifier = Modifier.fillMaxSize())
                } else if (url.startsWith("data:")) {
                    val bmp = remember(url) { Images.fromDataUrl(url) }
                    if (bmp != null) Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = align)
                }
            }
        }
        Column(Modifier.padding(horizontal = 18.dp)) {
            if (page.icon.isNotEmpty()) {
                Box(
                    Modifier
                        .offset(y = if (hasCover) (-30).dp else 12.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (hasCover) cs.background else Color.Transparent)
                        .clickable(enabled = !marker, onClick = onIcon)
                        .padding(4.dp),
                ) { IconView(page.icon, 60.dp) }
            } else Spacer(Modifier.height(16.dp))
            if (!marker && (page.icon.isEmpty() || !hasCover)) {
                Row {
                    if (page.icon.isEmpty()) TextButton(onClick = onIcon) {
                        Icon(Icons.Filled.AddReaction, null, Modifier.size(18.dp), tint = cs.onSurfaceVariant)
                        Spacer(Modifier.width(6.dp)); Text("Ícone", color = cs.onSurfaceVariant)
                    }
                    if (!hasCover) TextButton(onClick = onCover) {
                        Icon(Icons.Filled.Image, null, Modifier.size(18.dp), tint = cs.onSurfaceVariant)
                        Spacer(Modifier.width(6.dp)); Text("Capa", color = cs.onSurfaceVariant)
                    }
                }
            }
            val titleStyle = TextStyle(fontSize = 32.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, color = cs.onBackground, fontFamily = font)
            val titleMod = Modifier.fillMaxWidth().padding(top = if (page.icon.isNotEmpty() && hasCover) 0.dp else 8.dp, bottom = 10.dp)
            if (marker) {
                Text(pageTitle(page), style = titleStyle, modifier = titleMod)
            } else {
                BasicTextField(
                    value = page.title,
                    onValueChange = { v ->
                        if (v.contains('\n')) { vm.updatePage(page.id) { it.copy(title = v.replace("\n", "")) }; onTitleEnter() }
                        else vm.updatePage(page.id) { it.copy(title = v) }
                    },
                    textStyle = titleStyle,
                    cursorBrush = SolidColor(cs.primary),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = titleMod,
                    decorationBox = { inner ->
                        Box {
                            if (page.title.isEmpty()) Text("Sem título", style = titleStyle.copy(color = cs.onSurfaceVariant.copy(alpha = 0.5f)))
                            inner()
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun MarkerBar(vm: AppViewModel) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().background(cs.surfaceContainer).padding(horizontal = 12.dp, vertical = 8.dp)) {
        Text(
            if (vm.eraser) "Borracha: passe o dedo sobre o que quer desmarcar"
            else "Passe o dedo sobre o texto para marcar • toque numa marcação para apagar",
            fontSize = 12.sp, color = cs.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                HIGHLIGHTS.forEachIndexed { i, (name, color) ->
                    Swatch(color, selected = !vm.eraser && vm.markerHex.isEmpty() && vm.markerColor == i, desc = name) { vm.chooseMarker(i) }
                }
                vm.palette.forEach { hex ->
                    val c = parseHex(hex) ?: return@forEach
                    Swatch(c, selected = !vm.eraser && vm.markerHex == hex, desc = hex) { vm.chooseMarkerHex(hex) }
                }
                FilterChip(
                    selected = vm.eraser, onClick = { vm.eraser = !vm.eraser },
                    label = { Text("Borracha") }, leadingIcon = { Icon(Icons.Filled.CleaningServices, null, Modifier.size(18.dp)) },
                )
            }
            Spacer(Modifier.width(8.dp))
            Button(onClick = { vm.markerMode = false }) { Text("Pronto") }
        }
    }
}

@Composable
fun Swatch(color: Color, selected: Boolean, desc: String, size: Int = 34, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(color)
            .border(if (selected) 3.dp else 1.dp, if (selected) cs.onBackground else cs.outline, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { if (selected) Icon(Icons.Filled.Check, desc, tint = Color(0xFF37352F), modifier = Modifier.size(18.dp)) }
}

@Composable
private fun SelectionBar(vm: AppViewModel, pageId: String, ids: List<String>, onColors: () -> Unit, onTransform: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().background(cs.surfaceContainer)) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${ids.size} bloco(s) selecionado(s)", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            TextButton(onClick = { vm.clearSelection() }) { Text("Fechar") }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp, vertical = 2.dp)) {
            TB(Icons.Filled.Delete, "Excluir") { vm.deleteBlocks(pageId, ids) }
            TB(Icons.Filled.ContentCopy, "Duplicar") { vm.duplicateBlocks(pageId, ids) }
            TB(Icons.Filled.Palette, "Cor e fundo", onClick = onColors)
            TB(Icons.Filled.TextFields, "Transformar em", onClick = onTransform)
            TB(Icons.Filled.FormatIndentIncrease, "Recuar") { vm.indentBlocks(pageId, ids, 1) }
            TB(Icons.Filled.FormatIndentDecrease, "Avançar") { vm.indentBlocks(pageId, ids, -1) }
            TB(Icons.Filled.ArrowUpward, "Mover para cima") { vm.moveSelected(pageId, -1) }
            TB(Icons.Filled.ArrowDownward, "Mover para baixo") { vm.moveSelected(pageId, 1) }
            TB(Icons.Filled.SelectAll, "Selecionar todos") {
                vm.clearSelection(); vm.pages[pageId]?.blocks?.forEach { vm.selected.add(it.id) }
            }
        }
    }
}

@Composable
private fun SlashMenu(query: String, onPick: (SlashOption) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val q = normalizeSearch(query)
    val opts = SLASH_OPTIONS.filter { q.isEmpty() || normalizeSearch(it.label).contains(q) || it.keywords.split(' ').any { k -> k.startsWith(q) } }
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        shape = RoundedCornerShape(12.dp), color = cs.surfaceContainerLow, shadowElevation = 6.dp, border = BorderStroke(1.dp, cs.outline),
    ) {
        Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState()).padding(vertical = 6.dp)) {
            Text("Blocos", fontSize = 12.sp, color = cs.onSurfaceVariant, modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp))
            if (opts.isEmpty()) Text("Nenhum resultado", Modifier.padding(14.dp), color = cs.onSurfaceVariant)
            opts.forEach { opt ->
                Row(
                    Modifier.fillMaxWidth().clickable { onPick(opt) }.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(36.dp).clip(RoundedCornerShape(6.dp)).border(1.dp, cs.outline, RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) {
                        Icon(iconFor(opt.type), null, Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(opt.label, fontSize = 15.sp)
                }
            }
        }
    }
}

@Composable
private fun EditorToolbar(
    vm: AppViewModel,
    pageId: String,
    onInsert: () -> Unit,
    onTransform: () -> Unit,
    onColors: () -> Unit,
    onMore: () -> Unit,
    onHideKeyboard: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val e = vm.editing ?: return
    val markerCss = parseHex(vm.markerHex.ifEmpty { null }) ?: highlightColor(vm.markerColor, false)
    Row(
        Modifier.fillMaxWidth().background(cs.surfaceContainer).horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TB(Icons.Filled.Add, "Inserir", onClick = onInsert)
        TB(Icons.AutoMirrored.Filled.Undo, "Desfazer", enabled = vm.canUndo(pageId)) { vm.undo(pageId) }
        TB(Icons.AutoMirrored.Filled.Redo, "Refazer", enabled = vm.canRedo(pageId)) { vm.redo(pageId) }
        TB(Icons.Filled.TextFields, "Transformar em", onClick = onTransform)
        TB(Icons.Filled.FormatBold, "Negrito") { vm.toggleMark(MarkType.BOLD) }
        TB(Icons.Filled.FormatItalic, "Itálico") { vm.toggleMark(MarkType.ITALIC) }
        TB(Icons.Filled.FormatUnderlined, "Sublinhado") { vm.toggleMark(MarkType.UNDERLINE) }
        TB(Icons.Filled.FormatStrikethrough, "Tachado") { vm.toggleMark(MarkType.STRIKE) }
        TB(Icons.Filled.Code, "Código") { vm.toggleMark(MarkType.CODE) }
        TB(Icons.Filled.Functions, "Equação") { vm.mathAtSelection() }
        TB(Icons.Filled.BorderColor, "Marcar seleção", tint = markerCss) {
            vm.paintSelection(MarkType.HIGHLIGHT, vm.markerColor, vm.markerHex.ifEmpty { null })
        }
        TB(Icons.Filled.Palette, "Cores", onClick = onColors)
        TB(Icons.Filled.TableChart, "Tabela") { vm.insertTypeAfter(pageId, e.blockId, BlockType.TABLE) }
        TB(Icons.Filled.Image, "Imagem") { vm.insertTypeAfter(pageId, e.blockId, BlockType.IMAGE) }
        TB(Icons.Filled.SmartDisplay, "Vídeo do YouTube") { vm.insertTypeAfter(pageId, e.blockId, BlockType.VIDEO) }
        TB(Icons.Filled.FormatIndentIncrease, "Recuar") { vm.indent(e.pageId, e.blockId, 1) }
        TB(Icons.Filled.FormatIndentDecrease, "Avançar") { vm.indent(e.pageId, e.blockId, -1) }
        TB(Icons.Filled.ArrowUpward, "Mover para cima") { vm.moveBlock(e.pageId, e.blockId, -1) }
        TB(Icons.Filled.ArrowDownward, "Mover para baixo") { vm.moveBlock(e.pageId, e.blockId, 1) }
        TB(Icons.Filled.MoreHoriz, "Mais", onClick = onMore)
        TB(Icons.Filled.KeyboardHide, "Fechar teclado", onClick = onHideKeyboard)
    }
}

@Composable
private fun TB(icon: ImageVector, desc: String, tint: Color = Color.Unspecified, enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled) {
        val c = if (tint == Color.Unspecified) MaterialTheme.colorScheme.onBackground else tint
        Icon(icon, desc, tint = if (enabled) c else c.copy(alpha = 0.3f))
    }
}

@Composable
private fun BlockTypeList(title: String, onPick: (SlashOption) -> Unit) {
    Text(title, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
    Column(Modifier.verticalScroll(rememberScrollState())) {
        SLASH_OPTIONS.forEach { opt ->
            Row(Modifier.fillMaxWidth().clickable { onPick(opt) }.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(iconFor(opt.type), null)
                Spacer(Modifier.width(16.dp))
                Text(opt.label, fontSize = 16.sp)
            }
        }
    }
}

@Composable
private fun BlockActionsSheet(
    vm: AppViewModel, pageId: String, blockId: String,
    onTransform: () -> Unit, onColors: () -> Unit, onDone: () -> Unit,
) {
    val b = vm.block(pageId, blockId)
    if (b == null) { Text("Bloco não encontrado", Modifier.padding(20.dp)); return }
    Column(Modifier.padding(horizontal = 12.dp)) {
        Text(b.type.label, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, modifier = Modifier.padding(8.dp))
        if (b.type != BlockType.PAGE && b.type != BlockType.DIVIDER) SheetLine(Icons.Filled.TextFields, "Transformar em") { onTransform() }
        SheetLine(Icons.Filled.Palette, "Cor e fundo") { onColors() }
        if (b.type == BlockType.PAGE && b.pageId != null) SheetLine(Icons.Filled.Description, "Abrir página") { onDone(); vm.openPage(b.pageId) }
        if (b.type == BlockType.MATH) SheetLine(Icons.Filled.Functions, "Editar equação") { onDone(); vm.mathEdit = blockId to -1 }
        SheetLine(Icons.Filled.CheckCircle, "Selecionar") { vm.toggleSelect(blockId); onDone() }
        if (b.type != BlockType.PAGE) SheetLine(Icons.Filled.ContentCopy, "Duplicar") { vm.duplicateBlock(pageId, blockId); onDone() }
        SheetLine(Icons.Filled.ArrowUpward, "Mover para cima") { vm.moveBlock(pageId, blockId, -1); onDone() }
        SheetLine(Icons.Filled.ArrowDownward, "Mover para baixo") { vm.moveBlock(pageId, blockId, 1); onDone() }
        SheetLine(Icons.Filled.FormatIndentIncrease, "Recuar") { vm.indent(pageId, blockId, 1); onDone() }
        SheetLine(Icons.Filled.FormatIndentDecrease, "Avançar") { vm.indent(pageId, blockId, -1); onDone() }
        if (b.type.hasText) SheetLine(Icons.Filled.Highlight, "Remover marcações do bloco") {
            vm.setBlock(pageId, blockId) { it.copy(marks = it.marks.filter { m -> m.type != MarkType.HIGHLIGHT }) }; onDone()
        }
        SheetLine(Icons.Filled.Delete, if (b.type == BlockType.PAGE) "Excluir (manda a página para a lixeira)" else "Excluir") {
            vm.deleteBlock(pageId, blockId); onDone()
        }
    }
}

@Composable
fun SheetLine(icon: ImageVector, text: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null)
        Spacer(Modifier.width(16.dp))
        Text(text, fontSize = 16.sp)
    }
}

@Composable
private fun HighlightsSheet(vm: AppViewModel, pageId: String, onGo: (String) -> Unit, onClearAll: () -> Unit) {
    val page = vm.pages[pageId] ?: return
    val dark = LocalDark.current
    val cs = MaterialTheme.colorScheme
    val items = page.blocks.flatMap { b ->
        b.marks.filter { it.type == MarkType.HIGHLIGHT }.sortedBy { it.start }.map { m ->
            val c = parseHex(m.hex)?.let { if (dark) it.copy(alpha = 0.42f) else it } ?: highlightColor(m.color, dark)
            Triple(b.id, c, b.text.substring(m.start.coerceIn(0, b.text.length), m.end.coerceIn(0, b.text.length)).replace(OBJ.toString(), "∑"))
        }
    }
    Column(Modifier.padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Marcações (${items.size})", fontWeight = FontWeight.SemiBold, fontSize = 18.sp, modifier = Modifier.weight(1f))
            if (items.isNotEmpty()) TextButton(onClick = onClearAll) { Text("Limpar todas") }
        }
        if (items.isEmpty()) Text(
            "Nenhuma marcação nesta página. Toque no marca-texto no topo e passe o dedo sobre o texto.",
            color = cs.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp),
        )
        Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
            items.forEach { (blockId, color, snippet) ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(8.dp)).clickable { onGo(blockId) }.padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(5.dp).height(36.dp).clip(RoundedCornerShape(3.dp)).background(color))
                    Spacer(Modifier.width(10.dp))
                    Text(snippet, maxLines = 3, overflow = TextOverflow.Ellipsis, fontSize = 15.sp)
                }
            }
        }
    }
}
