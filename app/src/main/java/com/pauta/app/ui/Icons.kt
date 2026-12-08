package com.pauta.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.net.Uri
import android.util.Base64
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.caverock.androidsvg.SVG
import java.io.ByteArrayOutputStream

/** Ícones Lucide (os mesmos do app de PC), lidos dos SVGs em assets/lucide. */
object Lucide {
    private val ALIASES = mapOf(
        "indent-increase" to listOf("list-indent-increase", "indent"),
        "indent-decrease" to listOf("list-indent-decrease", "outdent"),
        "square-check" to listOf("check-square", "square-check-big"),
        "house" to listOf("home"), "ellipsis" to listOf("more-horizontal"),
        "radical" to listOf("square-radical", "sigma"), "grip-vertical" to listOf("grip"),
        "check-circle" to listOf("circle-check"), "chart-line" to listOf("line-chart"),
    )
    private var allNames: List<String>? = null
    private val textCache = HashMap<String, String?>()
    private val bmpCache = LruCache<String, ImageBitmap>(400)

    fun names(ctx: Context): List<String> {
        allNames?.let { return it }
        val list = runCatching { ctx.assets.list("lucide")?.filter { it.endsWith(".svg") }?.map { it.removeSuffix(".svg") }?.sorted() }
            .getOrNull() ?: emptyList()
        allNames = list
        return list
    }

    private fun svgText(ctx: Context, name: String): String? {
        if (textCache.containsKey(name)) return textCache[name]
        var txt: String? = null
        for (n in listOf(name) + (ALIASES[name] ?: emptyList())) {
            txt = runCatching { ctx.assets.open("lucide/$n.svg").bufferedReader().use { it.readText() } }.getOrNull()
            if (txt != null) break
        }
        textCache[name] = txt
        return txt
    }

    fun bitmap(ctx: Context, name: String, px: Int, color: Int): ImageBitmap? {
        val key = "$name|$px|$color"
        bmpCache.get(key)?.let { return it }
        val txt = svgText(ctx, name) ?: return null
        val hex = String.format("#%06X", 0xFFFFFF and color)
        val svg = SVG.getFromString(txt.replace("currentColor", hex))
        svg.setDocumentWidth(px.toFloat())
        svg.setDocumentHeight(px.toFloat())
        val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        svg.renderToCanvas(Canvas(b))
        val img = b.asImageBitmap()
        bmpCache.put(key, img)
        return img
    }
}

@Composable
fun LucideIcon(name: String, size: Dp, tint: Color, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val px = with(LocalDensity.current) { size.roundToPx() }.coerceAtLeast(1)
    val argb = tint.toArgb()
    val bmp = remember(name, px, argb) { runCatching { Lucide.bitmap(ctx, name, px, argb) }.getOrNull() }
    if (bmp != null) Image(bmp, contentDescription = null, modifier = modifier.size(size)) else Box(modifier.size(size))
}

/** Imagens enviadas da galeria ficam dentro da página como data URL (igual ao PC). */
object Images {
    private val cache = LruCache<String, ImageBitmap>(40)

    fun fromDataUrl(url: String): ImageBitmap? {
        val key = url.length.toString() + ":" + url.hashCode()
        cache.get(key)?.let { return it }
        val b64 = url.substringAfter("base64,", "")
        if (b64.isEmpty()) return null
        return runCatching {
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()?.also { cache.put(key, it) }
    }

    /** Lê uma imagem da galeria, reduz e devolve "data:image/...;base64,…". */
    fun toDataUrl(ctx: Context, uri: Uri, maxW: Int, maxH: Int, square: Boolean): String? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxW && bounds.outHeight / (sample * 2) >= maxH) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val src = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        val out: Bitmap = if (square) {
            val s = minOf(src.width, src.height)
            val crop = Bitmap.createBitmap(src, (src.width - s) / 2, (src.height - s) / 2, s, s)
            Bitmap.createScaledBitmap(crop, minOf(s, maxW), minOf(s, maxW), true)
        } else {
            val k = minOf(1f, maxW.toFloat() / src.width, maxH.toFloat() / src.height)
            Bitmap.createScaledBitmap(src, (src.width * k).toInt().coerceAtLeast(1), (src.height * k).toInt().coerceAtLeast(1), true)
        }
        val bos = ByteArrayOutputStream()
        var quality = 82
        out.compress(Bitmap.CompressFormat.JPEG, quality, bos)
        while (bos.size() > 450_000 && quality > 40) {
            bos.reset(); quality -= 10
            out.compress(Bitmap.CompressFormat.JPEG, quality, bos)
        }
        "data:image/jpeg;base64," + Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
    }.getOrNull()
}

/**
 * Mostra um ícone salvo pelo app: "i:nome|#cor" (Lucide), link https, imagem enviada (data:)
 * ou emoji antigo.
 */
@Composable
fun IconView(icon: String?, size: Dp, fallback: String = "file-text", fallbackTint: Color? = null) {
    val v = icon.orEmpty()
    val cs = MaterialTheme.colorScheme
    when {
        v.startsWith("i:") -> {
            val parts = v.removePrefix("i:").split("|")
            LucideIcon(parts[0], size, parseHex(parts.getOrNull(1)) ?: cs.onBackground)
        }
        v.startsWith("http") -> AsyncImage(
            model = v, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).clip(RoundedCornerShape(size / 6)),
        )
        v.startsWith("data:") -> {
            val bmp = remember(v) { Images.fromDataUrl(v) }
            if (bmp != null) Image(bmp, null, Modifier.size(size).clip(RoundedCornerShape(size / 6)), contentScale = ContentScale.Crop)
            else LucideIcon(fallback, size, fallbackTint ?: cs.onSurfaceVariant)
        }
        v.isNotEmpty() -> Text(v, fontSize = (size.value * 0.85f).sp)
        fallback.isNotEmpty() -> LucideIcon(fallback, size, fallbackTint ?: cs.onSurfaceVariant)
        else -> Box(Modifier.size(size))
    }
}

/** Ícones sugeridos (iguais ao seletor do PC). */
val ICON_SET = listOf(
    "file-text", "file", "notebook", "notebook-pen", "book", "book-open", "bookmark", "library", "graduation-cap", "pencil",
    "pen-line", "highlighter", "clipboard-list", "list-checks", "list-todo", "square-check", "calendar", "calendar-days", "clock",
    "alarm-clock", "timer", "target", "flag", "star", "heart", "flame", "zap", "lightbulb", "brain", "rocket", "trophy", "medal",
    "briefcase", "building-2", "store", "shopping-cart", "wallet", "banknote", "coins", "receipt", "chart-line", "chart-bar",
    "calculator", "sigma", "pi", "percent", "wrench", "hammer", "drill", "cog", "settings", "plug", "cpu", "monitor", "smartphone",
    "code", "terminal", "database", "cloud", "house", "car", "shield", "shield-check", "siren", "scale", "gavel", "landmark", "map",
    "map-pin", "globe", "compass", "plane", "music", "headphones", "gamepad-2", "film", "camera", "image", "palette", "brush",
    "coffee", "utensils", "dumbbell", "activity", "leaf", "sun", "moon", "users", "user", "message-circle", "mail", "phone", "bell",
    "key", "lock", "folder", "archive", "inbox", "tag", "gift", "package", "truck", "hand", "smile", "sparkles", "info",
)
