package com.pauta.app.ui

import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pauta.app.AppViewModel
import com.pauta.app.Screen
import com.pauta.app.model.Page

@Composable
fun PageIcon(page: Page?, size: Int = 18) {
    Box(Modifier.size((size + 6).dp), contentAlignment = Alignment.Center) {
        IconView(page?.icon, size.dp)
    }
}

fun pageTitle(p: Page?): String = p?.title?.ifBlank { "Sem título" } ?: "Sem título"

@Composable
private fun SectionHeader(text: String, action: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 18.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text, style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f),
        )
        action?.invoke()
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(vm: AppViewModel, outer: PaddingValues) {
    val expanded = remember { mutableStateMapOf<String, Boolean>() }
    var menuFor by remember { mutableStateOf<String?>(null) }

    Scaffold(
        modifier = Modifier.padding(outer),
        topBar = {
            TopAppBar(
                title = { Text(vm.workspaceName, fontWeight = FontWeight.SemiBold) },
                actions = {
                    IconButton(onClick = { vm.open(Screen.Search) }) { Icon(Icons.Filled.Search, "Buscar") }
                    // botão do perfil: leva aos ajustes (conta, paleta, fonte, sair)
                    IconButton(onClick = { vm.tab(Screen.Settings) }) {
                        val letter = (vm.userEmail ?: vm.workspaceName).trim().take(1).uppercase().ifEmpty { "P" }
                        Box(
                            Modifier.size(30.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center,
                        ) { Text(letter, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { vm.createPage(null) },
                containerColor = MaterialTheme.colorScheme.onBackground,
                contentColor = MaterialTheme.colorScheme.background,
            ) { Icon(Icons.Filled.Add, "Nova página") }
        },
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
    ) { pad ->
        val recents = vm.recents.mapNotNull { vm.pages[it] }.filter { !it.trashed }
        val favorites = vm.favorites()
        // árvore de páginas
        val tree = ArrayList<Pair<Page, Int>>()
        fun walk(parent: String?, depth: Int) {
            for (p in vm.children(parent)) {
                tree.add(p to depth)
                if (expanded[p.id] == true) walk(p.id, depth + 1)
            }
        }
        walk(null, 0)

        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(bottom = 96.dp)) {
            if (recents.isNotEmpty()) {
                item { SectionHeader("Visitados recentemente") }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(recents, key = { it.id }) { p ->
                            Column(
                                Modifier
                                    .width(130.dp)
                                    .height(110.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                                    .clickable { vm.openPage(p.id) },
                            ) {
                                Box(
                                    Modifier.fillMaxWidth().height(40.dp).background(
                                        if (p.cover >= 0) COVERS[p.cover % COVERS.size]
                                        else androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.surfaceContainerHigh),
                                    ),
                                )
                                Column(Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
                                    PageIcon(p, 20)
                                    Text(
                                        pageTitle(p), maxLines = 2, overflow = TextOverflow.Ellipsis,
                                        fontWeight = FontWeight.Medium, fontSize = 14.sp,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (favorites.isNotEmpty()) {
                item { SectionHeader("Favoritos") }
                items(favorites, key = { "fav" + it.id }) { p ->
                    TreeRow(vm, p, 0, hasChildren = false, isOpen = false, onArrow = {}, onMenu = { menuFor = p.id })
                }
            }
            item {
                SectionHeader("Particular") {
                    IconButton(onClick = { vm.createPage(null) }) { Icon(Icons.Filled.Add, "Nova página") }
                }
            }
            if (tree.isEmpty()) {
                item {
                    Text(
                        "Nenhuma página ainda. Toque em + para criar.",
                        Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(tree, key = { it.first.id }) { (p, depth) ->
                val hasChildren = vm.children(p.id).isNotEmpty()
                TreeRow(
                    vm, p, depth, hasChildren, isOpen = expanded[p.id] == true,
                    onArrow = { expanded[p.id] = !(expanded[p.id] ?: false) },
                    onMenu = { menuFor = p.id },
                    onAdd = {
                        expanded[p.id] = true
                        vm.createPage(p.id)
                    },
                )
            }
            item { HorizontalDivider(Modifier.padding(vertical = 12.dp, horizontal = 16.dp)) }
            item {
                Row(
                    Modifier.fillMaxWidth().clickable { vm.open(Screen.Trash) }.padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(12.dp))
                    Text("Lixeira", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    val menuPage = menuFor?.let { vm.pages[it] }
    if (menuPage != null) PageActionsDialog(vm, menuPage) { menuFor = null }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TreeRow(
    vm: AppViewModel, p: Page, depth: Int, hasChildren: Boolean, isOpen: Boolean,
    onArrow: () -> Unit, onMenu: () -> Unit, onAdd: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = { vm.openPage(p.id) }, onLongClick = onMenu)
            .padding(start = (8 + depth * 18).dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(32.dp).clip(RoundedCornerShape(6.dp)).clickable(onClick = onArrow), contentAlignment = Alignment.Center) {
            Icon(
                if (isOpen) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowRight, null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (hasChildren || onAdd != null) 1f else 0.3f),
            )
        }
        PageIcon(p)
        Spacer(Modifier.width(8.dp))
        Text(pageTitle(p), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 15.sp)
        IconButton(onClick = onMenu) { Icon(Icons.Filled.MoreHoriz, "Opções", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (onAdd != null) {
            IconButton(onClick = onAdd) { Icon(Icons.Filled.Add, "Subpágina", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable
fun PageActionsDialog(vm: AppViewModel, p: Page, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(pageTitle(p)) },
        text = {
            Column {
                ActionLine(if (p.favorite) "Remover dos favoritos" else "Adicionar aos favoritos") { vm.toggleFavorite(p.id); onDismiss() }
                ActionLine("Adicionar subpágina") { onDismiss(); vm.createPage(p.id) }
                ActionLine("Duplicar") { vm.duplicatePage(p.id); onDismiss() }
                ActionLine("Mover para a lixeira") { vm.trashPage(p.id); onDismiss() }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fechar") } },
    )
}

@Composable
fun ActionLine(text: String, onClick: () -> Unit) {
    Text(
        text,
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(vertical = 12.dp, horizontal = 4.dp),
        fontSize = 16.sp,
    )
}

// ===================== Busca =====================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(vm: AppViewModel, outer: PaddingValues) {
    var q by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(outer).padding(top = 8.dp)) {
        OutlinedTextField(
            value = q, onValueChange = { q = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            placeholder = { Text("Buscar páginas e conteúdo") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
        )
        val results = vm.searchPages(q)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp)) {
            if (q.isNotBlank() && results.isEmpty()) {
                item { Text("Nada encontrado.", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            if (q.isBlank()) {
                item { Text("Digite para buscar em títulos e textos.", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            items(results, key = { it.first.id }) { (p, snippet) ->
                Row(
                    Modifier.fillMaxWidth().clickable { vm.openPage(p.id) }.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PageIcon(p, 20)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(pageTitle(p), fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val crumbs = vm.breadcrumb(p.id).dropLast(1).joinToString(" / ") { pageTitle(it) }
                        val sub = listOf(crumbs, snippet).filter { it.isNotBlank() }.joinToString(" — ")
                        if (sub.isNotBlank()) Text(
                            sub, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}


// ===================== Lixeira =====================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashScreen(vm: AppViewModel) {
    var confirm by remember { mutableStateOf<String?>(null) }
    var confirmAll by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Lixeira") },
                navigationIcon = {
                    IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar") }
                },
                actions = {
                    if (vm.trashed().isNotEmpty()) TextButton(onClick = { confirmAll = true }) { Text("Esvaziar") }
                },
            )
        },
    ) { pad ->
        val list = vm.trashed()
        LazyColumn(Modifier.fillMaxSize().padding(pad)) {
            if (list.isEmpty()) item {
                Text("A lixeira está vazia.", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(list, key = { it.id }) { p ->
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    PageIcon(p)
                    Spacer(Modifier.width(10.dp))
                    Text(pageTitle(p), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    IconButton(onClick = { vm.restorePage(p.id) }) { Icon(Icons.Filled.Restore, "Restaurar") }
                    IconButton(onClick = { confirm = p.id }) { Icon(Icons.Filled.DeleteForever, "Apagar de vez") }
                }
            }
        }
    }
    confirm?.let { id ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Apagar de vez?") },
            text = { Text("\"${pageTitle(vm.pages[id])}\" e as subpáginas serão apagadas. Isso não pode ser desfeito.") },
            confirmButton = { TextButton(onClick = { vm.deleteForever(id); confirm = null }) { Text("Apagar") } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancelar") } },
        )
    }
    if (confirmAll) {
        AlertDialog(
            onDismissRequest = { confirmAll = false },
            title = { Text("Esvaziar a lixeira?") },
            text = { Text("Todas as páginas da lixeira serão apagadas. Isso não pode ser desfeito.") },
            confirmButton = { TextButton(onClick = { vm.emptyTrash(); confirmAll = false }) { Text("Esvaziar") } },
            dismissButton = { TextButton(onClick = { confirmAll = false }) { Text("Cancelar") } },
        )
    }
}

// ===================== Ajustes =====================

@Composable
fun SettingsScreen(vm: AppViewModel, outer: PaddingValues) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(vm.workspaceName) }
    LazyColumn(Modifier.fillMaxSize().padding(outer), contentPadding = PaddingValues(16.dp)) {
        item {
                Text("Ajustes", fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; vm.setWorkspace(it.ifBlank { "Meu espaço" }) },
                label = { Text("Nome do espaço de trabalho") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
            )
            Spacer(Modifier.height(20.dp))
            Text("Conta e nuvem", fontWeight = FontWeight.SemiBold)
            val email = vm.userEmail
            if (email != null) {
                Text("Conectado como $email", fontSize = 14.sp)
                Text(
                    vm.syncStatus.ifBlank { "Sincronizado" },
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row {
                    TextButton(onClick = { vm.syncNow() }) { Text("Sincronizar agora") }
                    TextButton(onClick = { vm.signOut() }) { Text("Sair da conta") }
                }
            } else {
                Text(
                    "As notas estão só neste aparelho. Entre com e-mail e senha para guardar na nuvem e não perder nada.",
                    fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = { vm.openLogin() }) { Text("Entrar ou criar conta") }
            }
            Spacer(Modifier.height(20.dp))
            Text("Fonte do app", fontWeight = FontWeight.SemiBold)
            APP_FONTS.forEachIndexed { i, (label, fam) ->
                Row(
                    Modifier.fillMaxWidth().clickable { vm.setAppFontIndex(i) }.padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = vm.appFont == i, onClick = { vm.setAppFontIndex(i) })
                    Text("Aa  $label", fontFamily = fam, fontSize = 16.sp)
                }
            }
            Spacer(Modifier.height(20.dp))
            Text("Minha paleta de cores", fontWeight = FontWeight.SemiBold)
            Text("Aparece no marca-texto, nas cores e no fundo dos blocos. Sincroniza com o PC.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            PaletteEditor(vm)
            Spacer(Modifier.height(20.dp))
            Text("Aparência", fontWeight = FontWeight.SemiBold)
            listOf("Seguir o sistema", "Claro", "Escuro").forEachIndexed { i, label ->
                Row(
                    Modifier.fillMaxWidth().clickable { vm.setTheme(i) }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = vm.themeMode == i, onClick = { vm.setTheme(i) })
                    Text(label)
                }
            }
            Spacer(Modifier.height(20.dp))
            Text("Cópia de segurança", fontWeight = FontWeight.SemiBold)
            Text(
                "Envia todas as páginas num arquivo de texto (JSON) para o WhatsApp, e-mail ou Drive.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp,
            )
            TextButton(onClick = {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Backup do Pauta")
                    putExtra(Intent.EXTRA_TEXT, vm.exportAllJson())
                }
                context.startActivity(Intent.createChooser(send, "Enviar backup"))
            }) { Text("Exportar backup") }
            Spacer(Modifier.height(20.dp))
            val total = vm.pages.values.count { !it.trashed }
            Text("$total páginas • Pauta", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }
    }
}
