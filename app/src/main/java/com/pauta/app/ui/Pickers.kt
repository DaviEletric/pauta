package com.pauta.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pauta.app.AppViewModel
import com.pauta.app.model.MarkType
import com.pauta.app.model.Page
import com.pauta.app.model.isHex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Cores nomeadas iguais às do PC: chave, nome, cor do texto. */
val NAMED_KEYS = listOf(
    Triple("gray", "Cinza", Color(0xFF9B9A97)), Triple("brown", "Marrom", Color(0xFF8C6A5A)),
    Triple("orange", "Laranja", Color(0xFFD9730D)), Triple("yellow", "Amarelo", Color(0xFFCB9B00)),
    Triple("green", "Verde", Color(0xFF0F7B6C)), Triple("blue", "Azul", Color(0xFF2E7BD6)),
    Triple("purple", "Roxo", Color(0xFF8A5BD1)), Triple("pink", "Rosa", Color(0xFFC4317F)),
    Triple("red", "Vermelho", Color(0xFFE03E3E)),
)

@Composable
private fun TabRowSimple(tabs: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    TabRow(selectedTabIndex = selected, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        tabs.forEachIndexed { i, t -> Tab(selected = i == selected, onClick = { onSelect(i) }, text = { Text(t) }) }
    }
}

@Composable
private fun SectionLabel(t: String) {
    Text(t.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 6.dp))
}

/** Escolher ícone: biblioteca Lucide (com cor), link de imagem ou foto da galeria. */
@Composable
fun IconPickerSheet(vm: AppViewModel, allowRemove: Boolean, onPick: (String) -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var color by remember { mutableStateOf("") }
    var link by remember { mutableStateOf("") }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            val d = withContext(Dispatchers.IO) { Images.toDataUrl(ctx, uri, 160, 160, square = true) }
            if (d != null) onPick(d)
        }
    }
    Column(Modifier.padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Ícone", fontWeight = FontWeight.SemiBold, fontSize = 18.sp, modifier = Modifier.weight(1f))
            if (allowRemove) TextButton(onClick = { onPick("") }) { Text("Remover") }
        }
        TabRowSimple(listOf("Ícones", "Link", "Galeria"), tab) { tab = it }
        Spacer(Modifier.height(10.dp))
        when (tab) {
            0 -> {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    placeholder = { Text("Buscar (em inglês: star, book, car…)") }, modifier = Modifier.fillMaxWidth(),
                )
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (listOf("") + NAMED_KEYS.map { hexOf(it.third) } + vm.palette).forEach { c ->
                        val col = parseHex(c.ifEmpty { null }) ?: cs.onBackground
                        Swatch(col, selected = c == color, desc = c.ifEmpty { "Padrão" }, size = 26) { color = c }
                    }
                }
                val names = remember(query) {
                    val q = query.trim().lowercase().replace(Regex("\\s+"), "-")
                    if (q.isEmpty()) ICON_SET else Lucide.names(ctx).filter { it.contains(q) }.take(240)
                }
                val tint = parseHex(color.ifEmpty { null }) ?: cs.onBackground
                LazyVerticalGrid(GridCells.Adaptive(46.dp), Modifier.heightIn(max = 340.dp)) {
                    items(names) { n ->
                        Box(
                            Modifier.size(46.dp).clip(RoundedCornerShape(8.dp))
                                .clickable { onPick("i:$n" + if (color.isNotEmpty()) "|$color" else "") },
                            contentAlignment = Alignment.Center,
                        ) { LucideIcon(n, 24.dp, tint) }
                    }
                }
            }
            1 -> {
                OutlinedTextField(value = link, onValueChange = { link = it }, singleLine = true,
                    placeholder = { Text("https://… (PNG, JPG, GIF)") }, modifier = Modifier.fillMaxWidth())
                Button(onClick = { if (link.trim().startsWith("http")) onPick(link.trim()) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Aplicar") }
            }
            else -> {
                OutlinedButton(onClick = { gallery.launch("image/*") }, modifier = Modifier.fillMaxWidth().height(64.dp)) {
                    Icon(Icons.Filled.PhotoLibrary, null); Spacer(Modifier.width(8.dp)); Text("Escolher imagem da galeria")
                }
                Text("A imagem é reduzida e vai junto com a página.", fontSize = 13.sp, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}

fun hexOf(c: Color): String {
    val argb = (c.alpha * 255).toInt() shl 24 or ((c.red * 255).toInt() shl 16) or ((c.green * 255).toInt() shl 8) or (c.blue * 255).toInt()
    return String.format("#%06x", 0xFFFFFF and argb)
}

/** Capa: degradês, cores sólidas (com a paleta), link ou foto da galeria. */
@Composable
fun CoverPickerSheet(vm: AppViewModel, page: Page, onPick: (cover: Int, url: String?) -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var link by remember { mutableStateOf("") }
    val base = maxOf(page.cover, 0)
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            val d = withContext(Dispatchers.IO) { Images.toDataUrl(ctx, uri, 1600, 700, square = false) }
            if (d != null) onPick(base, d)
        }
    }
    Column(Modifier.padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Capa", fontWeight = FontWeight.SemiBold, fontSize = 18.sp, modifier = Modifier.weight(1f))
            if (page.cover >= 0 || !page.coverUrl.isNullOrEmpty()) TextButton(onClick = { onPick(-1, null) }) { Text("Remover") }
        }
        TabRowSimple(listOf("Galeria", "Link", "Foto"), tab) { tab = it }
        Spacer(Modifier.height(8.dp))
        when (tab) {
            0 -> {
                SectionLabel("Degradês")
                CoverGrid(COVERS.mapIndexed { i, b -> b to { onPick(i, null) } })
                SectionLabel("Cores sólidas")
                val solids = listOf("#f1f1ef", "#f4eeee", "#fbecdd", "#fbf3db", "#edf3ec", "#e7f3f8", "#f6f3f9", "#faf1f5", "#fdebec") + vm.palette
                CoverGrid(solids.mapNotNull { h -> parseHex(h)?.let { c -> Brush.linearGradient(listOf(c, c)) to { onPick(base, h) } } })
            }
            1 -> {
                OutlinedTextField(value = link, onValueChange = { link = it }, singleLine = true,
                    placeholder = { Text("https://… (imagem larga)") }, modifier = Modifier.fillMaxWidth())
                Button(onClick = { if (link.trim().startsWith("http")) onPick(base, link.trim()) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Aplicar") }
            }
            else -> {
                OutlinedButton(onClick = { gallery.launch("image/*") }, modifier = Modifier.fillMaxWidth().height(64.dp)) {
                    Icon(Icons.Filled.PhotoLibrary, null); Spacer(Modifier.width(8.dp)); Text("Escolher foto da galeria")
                }
                Text("A foto é comprimida para sincronizar rápido.", fontSize = 13.sp, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}

@Composable
private fun CoverGrid(items: List<Pair<Brush, () -> Unit>>) {
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (brush, click) ->
                    Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(8.dp)).background(brush).border(1.dp, cs.outline, RoundedCornerShape(8.dp)).clickable(onClick = click))
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun ColorSquare(bg: Color?, letter: Color?, desc: String, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier.size(38.dp).clip(RoundedCornerShape(8.dp)).background(bg ?: Color.Transparent)
            .border(1.dp, cs.outline, RoundedCornerShape(8.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (letter != null) Text("A", color = letter, fontWeight = FontWeight.Bold)
        else if (bg == null) Icon(Icons.Filled.Block, desc, tint = cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorRow(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
}

/** Cores do trecho selecionado: cor do texto e marca-texto (com a paleta). */
@Composable
fun TextColorSheet(vm: AppViewModel, onDone: () -> Unit) {
    val dark = LocalDark.current
    val cs = MaterialTheme.colorScheme
    Column(Modifier.padding(horizontal = 16.dp)) {
        Text("Aplica no trecho selecionado (ou no bloco inteiro)", fontSize = 13.sp, color = cs.onSurfaceVariant)
        SectionLabel("Cor do texto")
        ColorRow {
            ColorSquare(null, cs.onBackground, "Padrão") { vm.paintSelection(MarkType.COLOR, null, null); onDone() }
            TEXT_COLORS.forEachIndexed { i, (name, c) -> ColorSquare(null, c, name) { vm.paintSelection(MarkType.COLOR, i, null); onDone() } }
            vm.palette.forEach { h -> parseHex(h)?.let { c -> ColorSquare(null, c, h) { vm.paintSelection(MarkType.COLOR, 0, h); onDone() } } }
        }
        SectionLabel("Marca-texto")
        ColorRow {
            ColorSquare(null, null, "Nenhum") { vm.paintSelection(MarkType.HIGHLIGHT, null, null); onDone() }
            HIGHLIGHTS.forEachIndexed { i, (name, _) -> ColorSquare(highlightColor(i, dark), null, name) { vm.paintSelection(MarkType.HIGHLIGHT, i, null); onDone() } }
            vm.palette.forEach { h -> parseHex(h)?.let { c -> ColorSquare(if (dark) c.copy(alpha = .42f) else c, null, h) { vm.paintSelection(MarkType.HIGHLIGHT, 0, h); onDone() } } }
        }
    }
}

/** Cor do texto e fundo de blocos inteiros (field = "color" ou "bg"). */
@Composable
fun BlockColorSheet(vm: AppViewModel, onPick: (field: String, value: String?) -> Unit) {
    val dark = LocalDark.current
    val cs = MaterialTheme.colorScheme
    Column(Modifier.padding(horizontal = 16.dp)) {
        Text("Cor e fundo do bloco", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
        SectionLabel("Cor do texto")
        ColorRow {
            ColorSquare(null, cs.onBackground, "Padrão") { onPick("color", null) }
            NAMED_KEYS.forEach { (key, name, c) -> ColorSquare(null, c, name) { onPick("color", key) } }
            vm.palette.forEach { h -> parseHex(h)?.let { c -> ColorSquare(null, c, h) { onPick("color", h) } } }
        }
        SectionLabel("Fundo")
        ColorRow {
            ColorSquare(null, null, "Sem fundo") { onPick("bg", null) }
            NAMED_KEYS.forEach { (key, name, _) -> ColorSquare(blockBgColor(key, dark), null, name) { onPick("bg", key) } }
            vm.palette.forEach { h -> ColorSquare(blockBgColor(h, dark), null, h) { onPick("bg", h) } }
        }
        Text("As cores da sua paleta aparecem aqui. Crie a paleta em Ajustes.", fontSize = 12.sp, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp))
    }
}

/** Editor da paleta de cores (sincronizada com o PC). */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun PaletteEditor(vm: AppViewModel) {
    val cs = MaterialTheme.colorScheme
    var hex by remember { mutableStateOf("") }
    val presets = listOf(
        "#ef4444", "#f97316", "#f59e0b", "#eab308", "#84cc16", "#22c55e", "#10b981", "#14b8a6", "#06b6d4", "#0ea5e9",
        "#3b82f6", "#6366f1", "#8b5cf6", "#a855f7", "#d946ef", "#ec4899", "#f43f5e", "#78716c", "#64748b", "#1e293b",
    )
    Column {
        if (vm.palette.isEmpty()) Text("Nenhuma cor ainda.", color = cs.onSurfaceVariant, fontSize = 14.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            vm.palette.forEach { h ->
                Row(
                    Modifier.clip(RoundedCornerShape(8.dp)).border(1.dp, cs.outline, RoundedCornerShape(8.dp)).padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(24.dp).clip(RoundedCornerShape(5.dp)).background(parseHex(h) ?: Color.Gray))
                    Text(h, fontFamily = FontFamily.Monospace, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 6.dp))
                    Icon(Icons.Filled.Close, "Remover", Modifier.size(18.dp).clickable { vm.removePalette(h) }, tint = cs.onSurfaceVariant)
                }
            }
        }
        Text("Toque numa cor para adicionar:", fontSize = 13.sp, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            presets.forEach { h -> Box(Modifier.size(30.dp).clip(CircleShape).background(parseHex(h) ?: Color.Gray).clickable { vm.addPalette(h) }) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
            OutlinedTextField(value = hex, onValueChange = { hex = it }, singleLine = true, placeholder = { Text("#ff8800") }, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            FilledTonalButton(onClick = {
                var v = hex.trim(); if (!v.startsWith("#")) v = "#$v"
                if (isHex(v)) { vm.addPalette(v); hex = "" }
            }) { Icon(Icons.Filled.Add, null); Text("Adicionar") }
        }
    }
}
