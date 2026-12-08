package com.pauta.app.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image as ImageIcon
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog as ComposeDialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.pauta.app.AppViewModel
import com.pauta.app.model.Block
import com.pauta.app.model.BlockType
import com.pauta.app.model.Media
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

private fun openExternal(ctx: Context, url: String) {
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** Bloco de imagem ou de vídeo. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaBlock(vm: AppViewModel, pageId: String, block: Block, marker: Boolean, onBlockMenu: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val url = block.text.trim()
    val isImage = block.type == BlockType.IMAGE

    if (url.isEmpty()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(cs.surfaceContainer)
                .combinedClickable(onClick = { if (!marker) vm.mediaEdit = block.id }, onLongClick = { onBlockMenu(block.id) })
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(if (isImage) Icons.Filled.ImageIcon else Icons.Filled.SmartDisplay, null, tint = cs.onSurfaceVariant)
            Spacer(Modifier.width(10.dp))
            Text(
                if (isImage) "Toque para adicionar uma imagem" else "Toque para colar o link do YouTube",
                color = cs.onSurfaceVariant,
            )
        }
        return
    }

    if (isImage) {
        var full by remember { mutableStateOf(false) }
        var failed by remember(url) { mutableStateOf(false) }
        val click = Modifier.combinedClickable(onClick = { if (!failed) full = true }, onLongClick = { onBlockMenu(block.id) })
        if (failed) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(cs.surfaceContainer)
                    .combinedClickable(onClick = { if (!marker) vm.mediaEdit = block.id }, onLongClick = { onBlockMenu(block.id) })
                    .padding(14.dp),
            ) {
                Text("Não foi possível carregar a imagem.", color = cs.onSurfaceVariant)
                Text("Toque para trocar o link", color = cs.primary, fontSize = 13.sp)
            }
        } else if (url.startsWith("data:")) {
            val bmp = remember(url) { Images.fromDataUrl(url) }
            if (bmp == null) failed = true
            else Image(bmp, null, Modifier.fillMaxWidth().heightIn(max = 520.dp).clip(RoundedCornerShape(8.dp)).then(click), contentScale = ContentScale.Fit)
        } else {
            AsyncImage(
                model = url, contentDescription = null, contentScale = ContentScale.Fit,
                onError = { failed = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp, max = 520.dp).clip(RoundedCornerShape(8.dp)).then(click),
            )
        }
        if (full) {
            ComposeDialog(onDismissRequest = { full = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
                Box(Modifier.fillMaxSize().background(Color.Black).clickable { full = false }, contentAlignment = Alignment.Center) {
                    if (url.startsWith("data:")) Images.fromDataUrl(url)?.let { Image(it, null, Modifier.fillMaxWidth(), contentScale = ContentScale.Fit) }
                    else AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth())
                }
            }
        }
        return
    }

    // ---------- vídeo ----------
    val ytId = Media.youtubeId(url)
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)).background(Color.Black)) {
            when {
                ytId != null -> VideoWebView(youtubeHtml(ytId, Media.startSeconds(url)), url)
                Media.isVideoFile(url) -> VideoWebView(fileVideoHtml(url), url)
                else -> Text("Esse link não é de um vídeo do YouTube.", color = Color.White, modifier = Modifier.align(Alignment.Center).padding(12.dp))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { if (!marker) vm.mediaEdit = block.id }) {
                Icon(Icons.Filled.Link, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Trocar link", fontSize = 13.sp)
            }
            TextButton(onClick = { openExternal(ctx, if (ytId != null) "https://www.youtube.com/watch?v=$ytId" else url) }) {
                Icon(Icons.Filled.OpenInNew, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Abrir no YouTube", fontSize = 13.sp)
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { onBlockMenu(block.id) }) { Icon(Icons.Filled.MoreHoriz, "Opções do bloco", tint = cs.onSurfaceVariant) }
        }
    }
}

private fun youtubeHtml(id: String, start: Int): String {
    val src = "https://www.youtube-nocookie.com/embed/$id?rel=0&modestbranding=1&playsinline=1" + (if (start > 0) "&start=$start" else "")
    return """<!DOCTYPE html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
<style>html,body{margin:0;height:100%;background:#000;overflow:hidden}iframe{position:absolute;top:0;left:0;width:100%;height:100%;border:0}</style></head>
<body><iframe src="$src" title="YouTube" referrerpolicy="strict-origin-when-cross-origin"
allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share; fullscreen" allowfullscreen></iframe></body></html>"""
}

private fun fileVideoHtml(url: String): String {
    val safe = url.replace("\"", "%22").replace("<", "%3C")
    return """<!DOCTYPE html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
<style>html,body{margin:0;height:100%;background:#000}video{width:100%;height:100%}</style></head>
<body><video src="$safe" controls playsinline preload="metadata"></video></body></html>"""
}

/** Player dentro do app (WebView), com tela cheia. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun VideoWebView(html: String, original: String) {
    val ctx = LocalContext.current
    val activity = remember(ctx) { ctx.findActivity() }
    val webView = remember(html) {
        WebView(ctx).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundColor(android.graphics.Color.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    // cliques que sairiam do player (logo do YouTube, títulos) abrem fora
                    if (request.isForMainFrame) { openExternal(ctx, request.url.toString()); return true }
                    return false
                }
            }
            webChromeClient = object : WebChromeClient() {
                private var dialog: Dialog? = null
                private var oldOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                    dialog?.dismiss()
                    val act = activity ?: run { callback.onCustomViewHidden(); return }
                    oldOrientation = act.requestedOrientation
                    val d = Dialog(act, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
                    (view.parent as? ViewGroup)?.removeView(view)
                    d.setContentView(FrameLayout(act).apply {
                        setBackgroundColor(android.graphics.Color.BLACK)
                        addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                    })
                    d.setOnDismissListener {
                        act.requestedOrientation = oldOrientation
                        runCatching { callback.onCustomViewHidden() }
                        dialog = null
                    }
                    act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    d.show()
                    dialog = d
                }
                override fun onHideCustomView() { dialog?.dismiss() }
            }
            // a página precisa de um endereço https: sem ele o YouTube recusa o vídeo (erro 153)
            loadDataWithBaseURL("https://pauta.app/", html, "text/html", "utf-8", null)
        }
    }
    DisposableEffect(webView) {
        onDispose { runCatching { webView.stopLoading(); webView.loadUrl("about:blank"); webView.destroy() } }
    }
    AndroidView(factory = { webView }, modifier = Modifier.fillMaxSize())
}

/** Janela para colar o link (ou escolher foto) de um bloco de imagem/vídeo. */
@Composable
fun MediaLinkDialog(vm: AppViewModel, pageId: String, block: Block, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme
    val isImage = block.type == BlockType.IMAGE
    var link by remember { mutableStateOf(if (block.text.startsWith("data:")) "" else block.text) }
    var error by remember { mutableStateOf<String?>(null) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            val d = withContext(Dispatchers.IO) { Images.toDataUrl(ctx, uri, 1400, 1400, square = false) }
            if (d != null) { vm.setMedia(pageId, block.id, d); onClose() } else error = "Não foi possível ler a foto"
        }
    }
    fun apply() {
        val v = link.trim()
        when {
            !v.startsWith("http") -> error = "Cole um link começando com https://"
            !isImage && Media.youtubeId(v) == null && !Media.isVideoFile(v) -> error = "Esse link não parece ser de um vídeo do YouTube"
            else -> { vm.setMedia(pageId, block.id, v); onClose() }
        }
    }
    AlertDialog(
        onDismissRequest = {
            if (block.text.isBlank()) vm.deleteBlock(pageId, block.id)
            onClose()
        },
        title = { Text(if (isImage) "Imagem" else "Vídeo do YouTube") },
        text = {
            Column {
                OutlinedTextField(
                    value = link, onValueChange = { link = it; error = null }, singleLine = true,
                    label = { Text(if (isImage) "Link da imagem" else "Link do vídeo") },
                    placeholder = { Text(if (isImage) "https://…/foto.jpg" else "https://youtu.be/…") },
                    isError = error != null,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (error != null) Text(error!!, color = cs.error, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                if (isImage) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = { gallery.launch("image/*") }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.PhotoLibrary, null); Spacer(Modifier.width(8.dp)); Text("Escolher da galeria")
                    }
                    Text("Fotos da galeria são comprimidas e vão junto com a página.", fontSize = 12.sp, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                } else {
                    Text("Funciona com vídeos, Shorts e lives do YouTube, e com links .mp4. O vídeo toca aqui dentro do app.",
                        fontSize = 12.sp, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = { apply() }) { Text("Aplicar") } },
        dismissButton = {
            TextButton(onClick = {
                if (block.text.isBlank()) vm.deleteBlock(pageId, block.id)
                onClose()
            }) { Text("Cancelar") }
        },
    )
}
