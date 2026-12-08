package com.pauta.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.pauta.app.AppViewModel
import com.pauta.app.EditingSel
import com.pauta.app.FocusTarget
import com.pauta.app.SlashState
import com.pauta.app.model.Block
import com.pauta.app.model.BlockType
import com.pauta.app.model.Mark
import com.pauta.app.model.MarkType
import com.pauta.app.model.Markdown
import com.pauta.app.model.Marks
import com.pauta.app.model.emptyRows

/** Posição na tela e o layout do texto de cada bloco — usado pelo marca-texto de arrastar. */
class BlockGeom {
    var coords: LayoutCoordinates? = null
    var layout: TextLayoutResult? = null
}

private const val INLINE_TAG = "androidx.compose.foundation.text.inlineContent"

fun buildStyled(
    text: String,
    marks: List<Mark>,
    dark: Boolean,
    preview: IntRange? = null,
    previewColor: Color? = null,
    inlineMath: Boolean = false,
): AnnotatedString {
    val b = AnnotatedString.Builder(text)
    val len = text.length
    for (m in marks.sortedBy { if (it.type == MarkType.HIGHLIGHT) 0 else 1 }) {
        val s = m.start.coerceIn(0, len)
        val e = m.end.coerceIn(0, len)
        if (e <= s) continue
        val style = when (m.type) {
            MarkType.BOLD -> SpanStyle(fontWeight = FontWeight.Bold)
            MarkType.ITALIC -> SpanStyle(fontStyle = FontStyle.Italic)
            MarkType.UNDERLINE -> SpanStyle(textDecoration = TextDecoration.Underline)
            MarkType.STRIKE -> SpanStyle(textDecoration = TextDecoration.LineThrough)
            MarkType.CODE -> SpanStyle(
                fontFamily = FontFamily.Monospace,
                color = Color(0xFFEB5757),
                background = if (dark) Color(0x33FFFFFF) else Color(0x14000000),
            )
            MarkType.HIGHLIGHT -> SpanStyle(
                background = parseHex(m.hex)?.let { if (dark) it.copy(alpha = 0.42f) else it } ?: highlightColor(m.color, dark),
            )
            MarkType.COLOR -> SpanStyle(color = parseHex(m.hex) ?: textColor(m.color))
            // enquanto edita, a equação aparece como um símbolo roxo; fora da edição, desenhada
            MarkType.MATH -> SpanStyle(
                color = Color(0xFF8A5BD1),
                background = if (dark) Color(0x33FFFFFF) else Color(0x148A5BD1),
            )
        }
        b.addStyle(style, s, e)
        if (inlineMath && m.type == MarkType.MATH) b.addStringAnnotation(INLINE_TAG, "m$s", s, e)
    }
    if (preview != null && previewColor != null) {
        val s = preview.first.coerceIn(0, len)
        val e = (preview.last + 1).coerceIn(0, len)
        if (e > s) b.addStyle(SpanStyle(background = previewColor), s, e)
    }
    return b.toAnnotatedString()
}

class MarksTransformation(private val marks: List<Mark>, private val dark: Boolean) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText =
        TransformedText(buildStyled(text.text, marks, dark), OffsetMapping.Identity)

    override fun equals(other: Any?): Boolean = other is MarksTransformation && other.marks == marks && other.dark == dark
    override fun hashCode(): Int = marks.hashCode() * 31 + dark.hashCode()
}

fun styleFor(type: BlockType, font: FontFamily, color: Color): TextStyle {
    val base = TextStyle(fontFamily = font, color = color, fontSize = 16.sp, lineHeight = 24.sp)
    return when (type) {
        BlockType.H1 -> base.copy(fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold)
        BlockType.H2 -> base.copy(fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold)
        BlockType.H3 -> base.copy(fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold)
        BlockType.CODE -> base.copy(fontFamily = FontFamily.Monospace, fontSize = 14.sp, lineHeight = 21.sp)
        BlockType.QUOTE -> base.copy(fontSize = 17.sp, lineHeight = 26.sp)
        else -> base
    }
}

/** Texto com as equações na linha desenhadas (fora da edição e no modo marca-texto). */
@Composable
fun MathRichText(
    block: Block,
    style: TextStyle,
    dark: Boolean,
    modifier: Modifier = Modifier,
    preview: IntRange? = null,
    previewColor: Color? = null,
    onTextLayout: (TextLayoutResult) -> Unit = {},
) {
    val density = LocalDensity.current
    val color = style.color
    val annotated = remember(block.text, block.marks, dark, preview, previewColor) {
        buildStyled(block.text, block.marks, dark, preview, previewColor, inlineMath = true)
    }
    val inline = HashMap<String, InlineTextContent>()
    val fontPx = with(density) { style.fontSize.toPx() }
    for (m in block.marks) {
        if (m.type != MarkType.MATH) continue
        val latex = m.value.orEmpty()
        val bmp = remember(latex, fontPx, color) { Latex.render(latex, fontPx * 1.05f, color.toArgb()) }
        val wSp = with(density) { ((bmp?.width ?: 24) + 8).toSp() }
        val hSp = with(density) { (bmp?.height ?: 24).toSp() }
        inline["m${m.start}"] = InlineTextContent(Placeholder(wSp, hSp, PlaceholderVerticalAlign.TextCenter)) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { MathImage(latex, style.fontSize * 1.05f, color) }
        }
    }
    Text(text = annotated, style = style, inlineContent = inline, modifier = modifier, onTextLayout = onTextLayout)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BlockRow(
    vm: AppViewModel,
    pageId: String,
    block: Block,
    number: Int,
    font: FontFamily,
    marker: Boolean,
    preview: IntRange?,
    previewColor: Color,
    geoms: MutableMap<String, BlockGeom>,
    selected: Boolean,
    dragDy: Float?,
    onHandleTap: (String) -> Unit,
    onDragStart: (String) -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
    onBlockMenu: (String) -> Unit,
    onCalloutIcon: (String) -> Unit,
) {
    val dark = LocalDark.current
    val cs = MaterialTheme.colorScheme
    val textCol = if (block.type == BlockType.TODO && block.checked) cs.onSurfaceVariant
    else blockTextColor(block.color) ?: cs.onBackground
    val blockBg = blockBgColor(block.bg, dark)
    var style = styleFor(block.type, font, textCol)
    if (block.type == BlockType.TODO && block.checked) style = style.copy(textDecoration = TextDecoration.LineThrough)
    val lineDp = with(LocalDensity.current) { style.lineHeight.toDp() }
    val top = when (block.type) {
        BlockType.H1 -> 18.dp
        BlockType.H2 -> 14.dp
        BlockType.H3 -> 10.dp
        BlockType.CALLOUT, BlockType.CODE, BlockType.MATH, BlockType.TABLE, BlockType.IMAGE, BlockType.VIDEO -> 6.dp
        else -> 2.dp
    }

    Row(
        Modifier
            .fillMaxWidth()
            .then(if (dragDy != null) Modifier.zIndex(1f).graphicsLayer { translationY = dragDy; alpha = 0.85f; shadowElevation = 12f } else Modifier)
            .background(if (selected) cs.primary.copy(alpha = 0.14f) else Color.Transparent)
            .padding(top = top),
        verticalAlignment = Alignment.Top,
    ) {
        // alça: toque seleciona, segure e arraste para mudar a ordem
        if (!marker) {
            Box(
                Modifier
                    .width(26.dp)
                    .height(maxOf(lineDp, 28.dp))
                    .pointerInput(block.id) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { onDragStart(block.id) },
                            onDrag = { change, amount -> change.consume(); onDrag(amount.y) },
                            onDragEnd = { onDragEnd() },
                            onDragCancel = { onDragEnd() },
                        )
                    }
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onHandleTap(block.id) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.DragIndicator, "Selecionar ou arrastar",
                    tint = if (selected) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier.size(18.dp),
                )
            }
        } else Spacer(Modifier.width(10.dp))

        Box(Modifier.weight(1f).padding(start = (block.indent * 22).dp, end = 14.dp)) {
            when (block.type) {
                BlockType.DIVIDER -> Box(
                    Modifier.fillMaxWidth().height(24.dp).combinedClickable(onClick = {}, onLongClick = { onBlockMenu(block.id) }),
                    contentAlignment = Alignment.Center,
                ) { Box(Modifier.fillMaxWidth().height(1.dp).background(cs.outline)) }

                BlockType.PAGE -> {
                    val target = vm.pages[block.pageId]
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .combinedClickable(
                                onClick = { if (!marker && target != null && !target.trashed) vm.openPage(target.id) },
                                onLongClick = { onBlockMenu(block.id) },
                            )
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PageIcon(target, 18)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (target == null || target.trashed) pageTitle(target) + " (na lixeira)" else pageTitle(target),
                            style = style.copy(
                                fontWeight = FontWeight.Medium, textDecoration = TextDecoration.Underline,
                                color = if (target == null || target.trashed) cs.onSurfaceVariant else cs.onBackground,
                            ),
                        )
                    }
                }

                BlockType.MATH -> Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(blockBg ?: cs.surfaceContainer)
                        .combinedClickable(onClick = { if (!marker) vm.mathEdit = block.id to -1 }, onLongClick = { onBlockMenu(block.id) })
                        .horizontalScroll(rememberScrollState())
                        .padding(14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (block.text.isBlank()) Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Functions, null, tint = cs.onSurfaceVariant)
                        Spacer(Modifier.width(8.dp))
                        Text("Toque para escrever a equação", color = cs.onSurfaceVariant)
                    } else MathImage(block.text, 20.sp, textCol)
                }

                BlockType.TABLE -> TableView(vm, pageId, block, font, marker, onBlockMenu)

                BlockType.IMAGE, BlockType.VIDEO -> MediaBlock(vm, pageId, block, marker, onBlockMenu)

                else -> TextBlock(vm, pageId, block, style, textCol, blockBg, lineDp, marker, preview, previewColor, geoms, number, onCalloutIcon)
            }
        }
    }
}

@Composable
private fun TextBlock(
    vm: AppViewModel,
    pageId: String,
    block: Block,
    style: TextStyle,
    textCol: Color,
    blockBg: Color?,
    lineDp: androidx.compose.ui.unit.Dp,
    marker: Boolean,
    preview: IntRange?,
    previewColor: Color,
    geoms: MutableMap<String, BlockGeom>,
    number: Int,
    onCalloutIcon: (String) -> Unit,
) {
    val dark = LocalDark.current
    val cs = MaterialTheme.colorScheme
    val boxed = block.type == BlockType.CALLOUT || block.type == BlockType.CODE || blockBg != null
    val barColor = textCol
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = if (boxed) 6.dp else 2.dp)
            .then(
                if (boxed) Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(blockBg ?: if (block.type == BlockType.CODE) cs.surfaceContainerHigh else cs.surfaceContainer)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                else Modifier,
            )
            .then(
                if (block.type == BlockType.QUOTE) Modifier
                    .drawBehind { drawLine(barColor, Offset(1.5.dp.toPx(), 0f), Offset(1.5.dp.toPx(), size.height), 3.dp.toPx()) }
                    .padding(start = 14.dp)
                else Modifier,
            ),
        verticalAlignment = Alignment.Top,
    ) {
        when (block.type) {
            BlockType.BULLET -> Box(Modifier.width(22.dp).height(lineDp), contentAlignment = Alignment.Center) {
                Text(when (block.indent % 3) { 0 -> "•"; 1 -> "◦"; else -> "▪" }, fontSize = 20.sp, color = textCol)
            }
            BlockType.NUMBERED -> Box(Modifier.widthIn(min = 22.dp).height(lineDp).padding(end = 4.dp), contentAlignment = Alignment.CenterStart) {
                Text("$number.", style = style.copy(textDecoration = TextDecoration.None))
            }
            BlockType.TODO -> Box(Modifier.width(28.dp).height(lineDp), contentAlignment = Alignment.CenterStart) {
                Box(
                    Modifier
                        .size(18.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (block.checked) cs.primary else Color.Transparent)
                        .border(1.5.dp, if (block.checked) cs.primary else cs.onSurfaceVariant, RoundedCornerShape(4.dp))
                        .clickable(enabled = !marker) { vm.setBlock(pageId, block.id) { it.copy(checked = !it.checked) } },
                    contentAlignment = Alignment.Center,
                ) { if (block.checked) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(14.dp)) }
            }
            BlockType.TOGGLE -> Box(
                Modifier.width(26.dp).height(lineDp).clip(CircleShape)
                    .clickable(enabled = !marker) { vm.setBlock(pageId, block.id) { it.copy(collapsed = !it.collapsed) } },
                contentAlignment = Alignment.CenterStart,
            ) {
                Icon(Icons.Filled.KeyboardArrowRight, "Abrir/fechar", modifier = Modifier.rotate(if (block.collapsed) 0f else 90f), tint = textCol)
            }
            BlockType.CALLOUT -> Box(
                Modifier.padding(end = 10.dp).height(lineDp).clickable(enabled = !marker) { onCalloutIcon(block.id) },
                contentAlignment = Alignment.Center,
            ) { IconView(block.emoji.ifEmpty { "i:lightbulb" }, 20.dp, fallback = "lightbulb") }
            else -> {}
        }
        val textMod = Modifier.weight(1f)
        if (marker) {
            MathRichText(
                block, style, dark,
                modifier = textMod.onGloballyPositioned { geoms.getOrPut(block.id) { BlockGeom() }.coords = it },
                preview = preview, previewColor = previewColor,
                onTextLayout = { geoms.getOrPut(block.id) { BlockGeom() }.layout = it },
            )
        } else {
            EditableText(vm, pageId, block, style, dark, textMod)
        }
    }
}

@Composable
private fun EditableText(
    vm: AppViewModel,
    pageId: String,
    block: Block,
    style: TextStyle,
    dark: Boolean,
    modifier: Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val hasMath = block.marks.any { it.type == MarkType.MATH }
    var editingHere by remember(block.id) { mutableStateOf(false) }
    // com equação na linha e fora da edição, mostra a fórmula desenhada; tocar volta a editar
    if (hasMath && !editingHere && vm.focus?.blockId != block.id) {
        MathRichText(
            block, style, dark,
            modifier = modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { editingHere = true },
        )
        return
    }

    var tfv by remember(block.id) { mutableStateOf(TextFieldValue(block.text, TextRange(block.text.length))) }
    var focused by remember { mutableStateOf(false) }
    var hadFocus by remember { mutableStateOf(false) }
    val fr = remember { FocusRequester() }
    val value = if (tfv.text == block.text) tfv
    else TextFieldValue(block.text, TextRange(tfv.selection.start.coerceIn(0, block.text.length)))

    val target = vm.focus
    LaunchedEffect(target) {
        if (target != null && target.blockId == block.id) {
            val txt = vm.block(pageId, block.id)?.text ?: ""
            tfv = TextFieldValue(txt, TextRange(target.cursor.coerceIn(0, txt.length)))
            runCatching { fr.requestFocus() }
            vm.focus = null
        }
    }
    LaunchedEffect(editingHere) { if (editingHere) runCatching { fr.requestFocus() } }

    val transformation = remember(block.marks, dark) { MarksTransformation(block.marks, dark) }

    BasicTextField(
        value = value,
        onValueChange = { nv ->
            val b = vm.block(pageId, block.id) ?: return@BasicTextField
            val old = b.text
            val new = nv.text
            // trecho que mudou (para reconhecer colagens)
            var p = 0
            while (p < old.length && p < new.length && old[p] == new[p]) p++
            var so = old.length
            var sn = new.length
            while (so > p && sn > p && old[so - 1] == new[sn - 1]) { so--; sn-- }
            val inserted = new.substring(p, sn)
            if (b.type != BlockType.CODE && inserted.length >= 2 &&
                (inserted.contains('\n') || inserted.contains("$$") || Markdown.looksLikeMarkdown(inserted) ||
                    (inserted.length > 10 && com.pauta.app.model.Media.fromText(inserted) != null))
            ) {
                vm.pasteMarkdown(
                    pageId, b.id, old.substring(0, p), Marks.slice(b.marks, 0, p), inserted,
                    old.substring(so), Marks.slice(b.marks, so, old.length),
                )
                vm.slash = null
                return@BasicTextField
            }
            val oldBreaks = old.count { it == '\n' }
            val newBreaks = new.count { it == '\n' }
            if (b.type != BlockType.CODE && newBreaks > oldBreaks) {
                val newMarks = Marks.adjust(old, new, b.marks)
                val idx = new.indexOf('\n', p).let { if (it < 0) new.indexOf('\n') else it }
                vm.splitBlock(pageId, b.id, new.substring(0, idx), new.substring(idx + 1), Marks.slice(newMarks, 0, idx), Marks.slice(newMarks, idx + 1, new.length))
                vm.slash = null
                return@BasicTextField
            }
            if (vm.tryMarkdownShortcut(pageId, b, new)) {
                vm.slash = null
                return@BasicTextField
            }
            tfv = nv
            vm.updateText(pageId, b.id, new)
            vm.editing = EditingSel(pageId, b.id, nv.selection)
            if (nv.selection.collapsed && new.length > old.length) {
                val nc = vm.tryInlineMarkdown(pageId, b.id, nv.selection.start)
                if (nc >= 0) { vm.focus = FocusTarget(b.id, nc); return@BasicTextField }
            }
            // menu "/"
            val cur = nv.selection.start
            val slashIdx = if (cur > 0 && b.type != BlockType.CODE) new.lastIndexOf('/', cur - 1) else -1
            val q = if (slashIdx >= 0) new.substring(slashIdx + 1, cur) else ""
            if (slashIdx >= 0 && (slashIdx == 0 || new[slashIdx - 1].isWhitespace()) && q.length <= 20 && q.none { it.isWhitespace() }) {
                vm.slash = SlashState(b.id, slashIdx, q)
            } else if (vm.slash?.blockId == b.id) {
                vm.slash = null
            }
        },
        modifier = modifier
            .focusRequester(fr)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) {
                    hadFocus = true
                    vm.editing = EditingSel(pageId, block.id, tfv.selection)
                    if (vm.selected.isNotEmpty()) vm.clearSelection()
                } else if (hadFocus) {
                    hadFocus = false
                    editingHere = false
                    if (vm.slash?.blockId == block.id) vm.slash = null
                }
            }
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.key == Key.Backspace && value.selection.collapsed && value.selection.start == 0) {
                    vm.backspaceAtStart(pageId, block.id); true
                } else false
            },
        textStyle = style,
        cursorBrush = SolidColor(cs.primary),
        visualTransformation = transformation,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        decorationBox = { inner ->
            Box {
                val showHint = block.text.isEmpty() && (focused || block.type != BlockType.TEXT)
                if (showHint) Text(block.type.hint, style = style.copy(color = cs.onSurfaceVariant.copy(alpha = 0.6f)))
                inner()
            }
        },
    )
}

// ===================== Tabela =====================

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TableView(vm: AppViewModel, pageId: String, block: Block, font: FontFamily, marker: Boolean, onBlockMenu: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val rows = block.rows.ifEmpty { emptyRows() }
    val cols = rows.first().size
    var focusedCell by remember(block.id) { mutableStateOf<Pair<Int, Int>?>(null) }
    val cellStyle = TextStyle(fontFamily = font, fontSize = 15.sp, lineHeight = 21.sp, color = cs.onBackground)
    Column(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            Column(Modifier.border(1.dp, cs.outline, RoundedCornerShape(4.dp))) {
                rows.forEachIndexed { r, row ->
                    Row {
                        row.forEachIndexed { c, cell ->
                            val head = block.header && r == 0
                            Box(
                                Modifier
                                    .width(136.dp)
                                    .heightIn(min = 40.dp)
                                    .border(0.5.dp, cs.outline)
                                    .background(if (head) cs.surfaceContainer else Color.Transparent)
                                    .padding(horizontal = 8.dp, vertical = 9.dp),
                            ) {
                                BasicTextField(
                                    value = cell,
                                    onValueChange = { v -> vm.setCell(pageId, block.id, r, c, v) },
                                    readOnly = marker,
                                    textStyle = if (head) cellStyle.copy(fontWeight = FontWeight.SemiBold) else cellStyle,
                                    cursorBrush = SolidColor(cs.primary),
                                    modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) focusedCell = r to c },
                                )
                            }
                        }
                    }
                }
            }
        }
        if (!marker) {
            Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                val fc = focusedCell
                TextButton(onClick = { vm.tableAddRow(pageId, block.id, fc?.let { it.first + 1 }) }) { Text("+ Linha", fontSize = 13.sp) }
                TextButton(onClick = { vm.tableAddCol(pageId, block.id, fc?.let { it.second + 1 }) }) { Text("+ Coluna", fontSize = 13.sp) }
                TextButton(onClick = { vm.tableDelRow(pageId, block.id, fc?.first ?: (rows.size - 1)); focusedCell = null }) { Text("− Linha", fontSize = 13.sp) }
                TextButton(onClick = { vm.tableDelCol(pageId, block.id, fc?.second ?: (cols - 1)); focusedCell = null }) { Text("− Coluna", fontSize = 13.sp) }
                TextButton(onClick = { vm.tableToggleHeader(pageId, block.id) }) { Text(if (block.header) "Sem cabeçalho" else "Cabeçalho", fontSize = 13.sp) }
                TextButton(onClick = { onBlockMenu(block.id) }) { Text("Mais…", fontSize = 13.sp) }
            }
        }
    }
}
