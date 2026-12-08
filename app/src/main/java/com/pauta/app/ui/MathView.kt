package com.pauta.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.noties.jlatexmath.JLatexMathDrawable

/** Desenha fórmulas LaTeX (o PC usa KaTeX; aqui é o JLatexMath). */
object Latex {
    private val cache = LruCache<String, ImageBitmap>(120)

    fun render(latex: String, textPx: Float, color: Int): ImageBitmap? {
        val src = latex.ifBlank { "\\square" }
        val key = "$src|$textPx|$color"
        cache.get(key)?.let { return it }
        return try {
            val d = JLatexMathDrawable.builder(src)
                .textSize(textPx)
                .color(color)
                .padding(0)
                .build()
            val w = d.intrinsicWidth.coerceAtLeast(1)
            val h = d.intrinsicHeight.coerceAtLeast(1)
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            d.setBounds(0, 0, w, h)
            d.draw(Canvas(b))
            b.asImageBitmap().also { cache.put(key, it) }
        } catch (e: Throwable) {
            null
        }
    }
}

@Composable
fun MathImage(latex: String, fontSize: TextUnit, color: Color, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val px = with(density) { fontSize.toPx() }
    val argb = color.toArgb()
    val bmp = remember(latex, px, argb) { Latex.render(latex, px, argb) }
    if (bmp != null) {
        val w = with(density) { bmp.width.toDp() }
        val h = with(density) { bmp.height.toDp() }
        Image(bmp, contentDescription = latex, modifier = modifier.size(w, h))
    } else {
        Text(latex, modifier = modifier, color = Color(0xFFE03E3E), fontFamily = FontFamily.Monospace, fontSize = fontSize)
    }
}

private val SNIPPETS = listOf(
    "x^2", "x_i", "\\frac{a}{b}", "\\sqrt{x}", "\\pi", "\\alpha", "\\beta", "\\Delta", "\\sum_{i=1}^{n}", "\\int_a^b",
    "\\le", "\\ge", "\\ne", "\\pm", "\\times", "\\cdot", "\\infty", "\\rightarrow",
)

@Composable
fun MathDialog(initial: String, block: Boolean, onDone: (String) -> Unit, onRemove: (() -> Unit)?) {
    var v by remember { mutableStateOf(initial) }
    val cs = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = { onDone(v) },
        title = { Text(if (block) "Equação em bloco" else "Equação na linha") },
        text = {
            Column {
                OutlinedTextField(
                    value = v, onValueChange = { v = it },
                    label = { Text("Fórmula (LaTeX)") },
                    textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 15.sp),
                    minLines = if (block) 2 else 1,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(cs.surfaceContainer)
                        .horizontalScroll(rememberScrollState())
                        .padding(10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (v.isBlank()) Text("A prévia aparece aqui", color = cs.onSurfaceVariant, fontSize = 13.sp)
                    else MathImage(v, 22.sp, cs.onBackground)
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SNIPPETS.forEach { sn ->
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(cs.surfaceContainerHigh)
                                .clickable { v = if (v.isEmpty() || v.endsWith(" ")) v + sn else "$v $sn" }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        ) { MathImage(sn, 14.sp, cs.onBackground) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onDone(v) }) { Text("Concluído") } },
        dismissButton = if (onRemove != null) {
            { TextButton(onClick = onRemove) { Text("Remover", color = cs.error) } }
        } else null,
    )
}
