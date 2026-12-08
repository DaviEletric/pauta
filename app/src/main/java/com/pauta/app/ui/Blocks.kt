package com.pauta.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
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
import com.pauta.app.AppViewModel
import com.pauta.app.EditingSel
import com.pauta.app.SlashState
import com.pauta.app.model.Block
import com.pauta.app.model.BlockType
import com.pauta.app.model.Mark
import com.pauta.app.model.MarkType
import com.pauta.app.model.Marks

/** Posição na tela e o layout do texto de cada bloco — usado pelo marca-texto de arrastar. */
class BlockGeom {
    var coords: LayoutCoordinates? = null
    var layout: TextLayoutResult? = null
}

fun buildStyled(
    text: String,
    marks: List<Mark>,
    dark: Boolean,
    preview: IntRange? = null,
    previewColor: Color? = null,
): AnnotatedString {
    val b = AnnotatedString.Builder(text)
    val len = text.length
    // cores de texto e destaques primeiro, depois o resto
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
            // equação na linha criada no PC: aparece como um símbolo destacado
            MarkType.MATH -> SpanStyle(
                fontFamily = FontFamily.Monospace,
                color = Color(0xFF8A5BD1),
                background = if (dark) Color(0x33FFFFFF) else Color(0x148A5BD1),
            )
        }
        b.addStyle(style, s, e)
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

    override fun equals(other: Any?): Boolean =
        other is MarksTransformation && other.marks == marks && other.dark == dark

    override fun hashCode(): Int = marks.hashCode() * 31 + dark.hashCode()
}

fun styleFor(type: BlockType, font: FontFamily, color: Color): TextStyle {
    val base = TextStyle(fontFamily = font, color = color, fontSize = 16.sp, lineHeight = 24.sp)
    return when (type) {
        BlockType.H1 -> base.copy(fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold)
        BlockType.H2 -> base.copy(fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold)
        BlockType.H3 -> base.copy(fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold)
        BlockType.CODE, BlockType.MATH -> base.copy(fontFamily = FontFamily.Monospace, fontSize = 14.sp, lineHeight = 21.sp)
        BlockType.QUOTE -> base.copy(fontSize = 17.sp, lineHeight = 26.sp)
        else -> base
    }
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
    onBlockMenu: (String) -> Unit,
    onCalloutEmoji: (String) -> Unit,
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
        BlockType.CALLOUT, BlockType.CODE, BlockType.MATH -> 6.dp
        else -> 2.dp
    }

    when (block.type) {
        BlockType.DIVIDER -> {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(start = (16 + block.indent * 24).dp, end = 16.dp)
                    .height(24.dp)
                    .combinedClickable(onClick = {}, onLongClick = { onBlockMenu(block.id) }),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(cs.outline))
            }
            return
        }
        BlockType.PAGE -> {
            val target = vm.pages[block.pageId]
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = (12 + block.indent * 24).dp, end = 16.dp, top = 2.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .combinedClickable(
                        onClick = { if (target != null && !target.trashed) vm.openPage(target.id) },
                        onLongClick = { onBlockMenu(block.id) },
                    )
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PageIcon(target, 18)
                Spacer(Modifier.width(6.dp))
                Text(
                    if (target == null || target.trashed) pageTitle(target) + " (na lixeira)" else pageTitle(target),
                    style = style.copy(
                        fontWeight = FontWeight.Medium,
                        textDecoration = TextDecoration.Underline,
                        color = if (target == null || target.trashed) cs.onSurfaceVariant else cs.onBackground,
                    ),
                )
            }
            return
        }
        else -> {}
    }

    val boxed = block.type == BlockType.CALLOUT || block.type == BlockType.CODE || block.type == BlockType.MATH || blockBg != null
    val barColor = cs.onBackground
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = (16 + block.indent * 24).dp, end = 16.dp, top = top, bottom = if (boxed) 6.dp else 2.dp)
            .then(
                if (boxed) Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        blockBg ?: if (block.type == BlockType.CODE || block.type == BlockType.MATH) cs.surfaceContainerHigh else cs.surfaceContainer,
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                else Modifier
            )
            .then(
                if (block.type == BlockType.QUOTE) Modifier
                    .drawBehind {
                        drawLine(barColor, Offset(1.5.dp.toPx(), 0f), Offset(1.5.dp.toPx(), size.height), 3.dp.toPx())
                    }
                    .padding(start = 14.dp)
                else Modifier
            ),
        verticalAlignment = Alignment.Top,
    ) {
        when (block.type) {
            BlockType.BULLET -> Box(Modifier.width(24.dp).height(lineDp), contentAlignment = Alignment.Center) {
                Text(
                    when (block.indent % 3) { 0 -> "•"; 1 -> "◦"; else -> "▪" },
                    fontSize = 20.sp, color = cs.onBackground,
                )
            }
            BlockType.NUMBERED -> Box(Modifier.widthIn(min = 24.dp).height(lineDp).padding(end = 4.dp), contentAlignment = Alignment.CenterStart) {
                Text("$number.", style = style.copy(textDecoration = TextDecoration.None))
            }
            BlockType.TODO -> Box(Modifier.width(28.dp).height(lineDp), contentAlignment = Alignment.CenterStart) {
                Box(
                    Modifier
                        .size(18.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (block.checked) cs.primary else Color.Transparent)
                        .border(1.5.dp, if (block.checked) cs.primary else cs.onSurfaceVariant, RoundedCornerShape(3.dp))
                        .clickable { vm.setBlock(pageId, block.id) { it.copy(checked = !it.checked) } },
                    contentAlignment = Alignment.Center,
                ) {
                    if (block.checked) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(14.dp))
                }
            }
            BlockType.TOGGLE -> Box(
                Modifier
                    .width(26.dp)
                    .height(lineDp)
                    .clip(CircleShape)
                    .clickable { vm.setBlock(pageId, block.id) { it.copy(collapsed = !it.collapsed) } },
                contentAlignment = Alignment.CenterStart,
            ) {
                Icon(
                    Icons.Filled.KeyboardArrowRight, "Abrir/fechar",
                    modifier = Modifier.rotate(if (block.collapsed) 0f else 90f),
                    tint = cs.onBackground,
                )
            }
            BlockType.CALLOUT -> Box(
                Modifier
                    .padding(end = 10.dp)
                    .height(lineDp)
                    .clickable(enabled = !marker) { onCalloutEmoji(block.id) },
                contentAlignment = Alignment.Center,
            ) { Text(com.pauta.app.model.displayIcon(block.emoji, "💡"), fontSize = 18.sp) }
            BlockType.MATH -> Box(Modifier.width(26.dp).height(lineDp), contentAlignment = Alignment.CenterStart) {
                Text("∑", fontSize = 18.sp, color = Color(0xFF8A5BD1))
            }
            else -> {}
        }

        val textMod = Modifier.weight(1f)
        if (marker) {
            MarkerText(block, style, dark, preview, previewColor, geoms, textMod)
        } else {
            EditableText(vm, pageId, block, style, dark, textMod)
        }
    }
}

@Composable
private fun MarkerText(
    block: Block,
    style: TextStyle,
    dark: Boolean,
    preview: IntRange?,
    previewColor: Color,
    geoms: MutableMap<String, BlockGeom>,
    modifier: Modifier,
) {
    val annotated = remember(block.text, block.marks, dark, preview, previewColor) {
        buildStyled(block.text, block.marks, dark, preview, previewColor)
    }
    Text(
        text = annotated,
        style = style,
        modifier = modifier.onGloballyPositioned { geoms.getOrPut(block.id) { BlockGeom() }.coords = it },
        onTextLayout = { geoms.getOrPut(block.id) { BlockGeom() }.layout = it },
    )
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
    var tfv by remember(block.id) { mutableStateOf(TextFieldValue(block.text, TextRange(block.text.length))) }
    var focused by remember { mutableStateOf(false) }
    val fr = remember { FocusRequester() }

    // Mantém o campo igual ao texto salvo (quando muda por fora: Enter, atalhos, desfazer)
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

    val transformation = remember(block.marks, dark) { MarksTransformation(block.marks, dark) }

    BasicTextField(
        value = value,
        onValueChange = { nv ->
            val b = vm.block(pageId, block.id) ?: return@BasicTextField
            val oldBreaks = b.text.count { it == '\n' }
            val newBreaks = nv.text.count { it == '\n' }
            if (b.type != BlockType.CODE && b.type != BlockType.MATH && newBreaks > oldBreaks) {
                val newMarks = Marks.adjust(b.text, nv.text, b.marks)
                var common = 0
                while (common < b.text.length && common < nv.text.length && b.text[common] == nv.text[common]) common++
                val lines = nv.text.split('\n')
                if (newBreaks - oldBreaks == 1 || oldBreaks > 0) {
                    val idx = nv.text.indexOf('\n', common).let { if (it < 0) nv.text.indexOf('\n') else it }
                    val before = nv.text.substring(0, idx)
                    val after = nv.text.substring(idx + 1)
                    vm.splitBlock(
                        pageId, b.id, before, after,
                        Marks.slice(newMarks, 0, idx),
                        Marks.slice(newMarks, idx + 1, nv.text.length),
                    )
                } else {
                    vm.pasteLines(pageId, b.id, lines, Marks.slice(newMarks, 0, lines[0].length))
                }
                vm.slash = null
                return@BasicTextField
            }
            if (vm.tryMarkdownShortcut(pageId, b, nv.text)) {
                vm.slash = null
                return@BasicTextField
            }
            tfv = nv
            vm.updateText(pageId, b.id, nv.text)
            vm.editing = EditingSel(pageId, b.id, nv.selection)

            // menu "/"
            val cur = nv.selection.start
            val slashIdx = if (cur > 0 && b.type != BlockType.CODE) nv.text.lastIndexOf('/', cur - 1) else -1
            val q = if (slashIdx >= 0) nv.text.substring(slashIdx + 1, cur) else ""
            if (slashIdx >= 0 &&
                (slashIdx == 0 || nv.text[slashIdx - 1].isWhitespace()) &&
                q.length <= 20 && q.none { it.isWhitespace() }
            ) {
                vm.slash = SlashState(b.id, slashIdx, q)
            } else if (vm.slash?.blockId == b.id) {
                vm.slash = null
            }
        },
        modifier = modifier
            .focusRequester(fr)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) vm.editing = EditingSel(pageId, block.id, tfv.selection)
                else if (vm.slash?.blockId == block.id) vm.slash = null
            }
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.key == Key.Backspace &&
                    value.selection.collapsed && value.selection.start == 0
                ) {
                    vm.backspaceAtStart(pageId, block.id)
                    true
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
