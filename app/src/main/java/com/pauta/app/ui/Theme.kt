package com.pauta.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.pauta.app.R

val LocalDark = staticCompositionLocalOf { false }
val LocalAppFont = staticCompositionLocalOf<FontFamily> { FontFamily.Default }

@OptIn(ExperimentalTextApi::class)
private fun variableFamily(res: Int): FontFamily = FontFamily(
    listOf(400, 500, 600, 700).map { w ->
        Font(res, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
    },
)

/** Fontes do app (iguais às do PC). A Lexend é a padrão, mais larga. */
val APP_FONTS: List<Pair<String, FontFamily>> by lazy {
    listOf(
        "Lexend" to variableFamily(R.font.lexend),
        "Plus Jakarta Sans" to variableFamily(R.font.plusjakartasans),
        "Montserrat" to variableFamily(R.font.montserrat),
        "Sistema" to FontFamily.Default,
    )
}

private fun Typography.withFont(f: FontFamily) = Typography(
    displayLarge = displayLarge.copy(fontFamily = f), displayMedium = displayMedium.copy(fontFamily = f),
    displaySmall = displaySmall.copy(fontFamily = f), headlineLarge = headlineLarge.copy(fontFamily = f),
    headlineMedium = headlineMedium.copy(fontFamily = f), headlineSmall = headlineSmall.copy(fontFamily = f),
    titleLarge = titleLarge.copy(fontFamily = f), titleMedium = titleMedium.copy(fontFamily = f),
    titleSmall = titleSmall.copy(fontFamily = f), bodyLarge = bodyLarge.copy(fontFamily = f),
    bodyMedium = bodyMedium.copy(fontFamily = f), bodySmall = bodySmall.copy(fontFamily = f),
    labelLarge = labelLarge.copy(fontFamily = f), labelMedium = labelMedium.copy(fontFamily = f),
    labelSmall = labelSmall.copy(fontFamily = f),
)

/** Cores do marca-texto: nome, cor no tema claro. */
val HIGHLIGHTS = listOf(
    "Amarelo" to Color(0xFFFFE45C),
    "Verde" to Color(0xFF9BE7A0),
    "Azul" to Color(0xFF8FD3FF),
    "Rosa" to Color(0xFFFFA3D1),
    "Laranja" to Color(0xFFFFC078),
    "Roxo" to Color(0xFFD0B3FF),
    "Vermelho" to Color(0xFFFF9C9C),
    "Cinza" to Color(0xFFD9D9D6),
)

fun highlightColor(index: Int, dark: Boolean): Color {
    val c = HIGHLIGHTS.getOrNull(index)?.second ?: HIGHLIGHTS[0].second
    return if (dark) c.copy(alpha = 0.42f) else c
}

/** Cores de texto no estilo do Notion. */
val TEXT_COLORS = listOf(
    "Cinza" to Color(0xFF9B9A97),
    "Marrom" to Color(0xFF8C6A5A),
    "Laranja" to Color(0xFFD9730D),
    "Amarelo" to Color(0xFFCB9B00),
    "Verde" to Color(0xFF0F7B6C),
    "Azul" to Color(0xFF2E7BD6),
    "Roxo" to Color(0xFF8A5BD1),
    "Rosa" to Color(0xFFC4317F),
    "Vermelho" to Color(0xFFE03E3E),
)

fun textColor(index: Int): Color = TEXT_COLORS.getOrNull(index)?.second ?: Color.Unspecified

/** Converte "#RRGGBB" (cores da paleta criada no PC). */
fun parseHex(h: String?): Color? {
    if (h == null || h.length != 7 || !h.startsWith("#")) return null
    return try { Color(android.graphics.Color.parseColor(h)) } catch (e: Exception) { null }
}

// mesmas cores nomeadas do PC: texto, fundo claro, fundo escuro
private val NAMED_COLORS = mapOf(
    "gray" to Triple(Color(0xFF9B9A97), Color(0xFFF1F1EF), Color(0xFF2F2F2F)),
    "brown" to Triple(Color(0xFF8C6A5A), Color(0xFFF4EEEE), Color(0xFF4A3228)),
    "orange" to Triple(Color(0xFFD9730D), Color(0xFFFBECDD), Color(0xFF5C3B23)),
    "yellow" to Triple(Color(0xFFCB9B00), Color(0xFFFBF3DB), Color(0xFF564328)),
    "green" to Triple(Color(0xFF0F7B6C), Color(0xFFEDF3EC), Color(0xFF243D30)),
    "blue" to Triple(Color(0xFF2E7BD6), Color(0xFFE7F3F8), Color(0xFF143A4E)),
    "purple" to Triple(Color(0xFF8A5BD1), Color(0xFFF6F3F9), Color(0xFF3C2D49)),
    "pink" to Triple(Color(0xFFC4317F), Color(0xFFFAF1F5), Color(0xFF4E2C3C)),
    "red" to Triple(Color(0xFFE03E3E), Color(0xFFFDEBEC), Color(0xFF522E2A)),
)

fun blockBgColor(v: String?, dark: Boolean): Color? {
    if (v.isNullOrEmpty()) return null
    parseHex(v)?.let { return if (dark) it.copy(alpha = 0.33f) else it }
    val n = NAMED_COLORS[v] ?: return null
    return if (dark) n.third else n.second
}

fun blockTextColor(v: String?): Color? {
    if (v.isNullOrEmpty()) return null
    return parseHex(v) ?: NAMED_COLORS[v]?.first
}

val COVERS: List<Brush> = listOf(
    Brush.linearGradient(listOf(Color(0xFFFFD86F), Color(0xFFFC6262))),
    Brush.linearGradient(listOf(Color(0xFF7F7FD5), Color(0xFF86A8E7), Color(0xFF91EAE4))),
    Brush.linearGradient(listOf(Color(0xFF11998E), Color(0xFF38EF7D))),
    Brush.linearGradient(listOf(Color(0xFFFC5C7D), Color(0xFF6A82FB))),
    Brush.linearGradient(listOf(Color(0xFF232526), Color(0xFF414345))),
    Brush.linearGradient(listOf(Color(0xFFF7F3E9), Color(0xFFE2D1C3))),
    Brush.linearGradient(listOf(Color(0xFF1E3C72), Color(0xFF2A5298))),
    Brush.linearGradient(listOf(Color(0xFFFFB75E), Color(0xFFED8F03))),
    Brush.linearGradient(listOf(Color(0xFFDA4453), Color(0xFF89216B))),
    Brush.linearGradient(listOf(Color(0xFFA8E063), Color(0xFF56AB2F))),
)

val PAGE_FONTS = listOf("Padrão" to FontFamily.Default, "Serifa" to FontFamily.Serif, "Mono" to FontFamily.Monospace)

val EMOJIS = listOf(
    "📄", "📝", "📚", "📖", "📒", "📓", "📔", "🗂️", "📁", "📌", "📍", "📎", "✏️", "🖍️", "🖊️", "📐",
    "✅", "☑️", "⭐", "🌟", "🔥", "💡", "🎯", "🚀", "🏆", "🎓", "🧠", "💪", "⚡", "🔔", "⏰", "📅",
    "💰", "💵", "🧾", "📊", "📈", "🛒", "🏪", "🔧", "🔨", "🪛", "⚙️", "🧰", "🏠", "🚓", "🚒", "👮",
    "⚖️", "📜", "🗒️", "🔍", "💬", "❤️", "💚", "💙", "💜", "🧡", "💛", "🖤", "🤍", "😀", "😎", "🤓",
    "🙂", "🤔", "👋", "👍", "🙏", "🎵", "🎮", "🎬", "📷", "🍕", "☕", "🌱", "🌎", "☀️", "🌙", "🌈",
)

private val LightScheme = lightColorScheme(
    primary = Color(0xFF2383E2),
    onPrimary = Color.White,
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF37352F),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF37352F),
    surfaceVariant = Color(0xFFF7F7F5),
    onSurfaceVariant = Color(0xFF787774),
    surfaceContainer = Color(0xFFF7F7F5),
    surfaceContainerHigh = Color(0xFFF1F1EF),
    surfaceContainerLow = Color(0xFFFBFBFA),
    outline = Color(0xFFE3E2E0),
    outlineVariant = Color(0xFFEDECE9),
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF529CCA),
    onPrimary = Color.White,
    background = Color(0xFF191919),
    onBackground = Color(0xFFE6E6E4),
    surface = Color(0xFF191919),
    onSurface = Color(0xFFE6E6E4),
    surfaceVariant = Color(0xFF252525),
    onSurfaceVariant = Color(0xFF9B9A97),
    surfaceContainer = Color(0xFF202020),
    surfaceContainerHigh = Color(0xFF2C2C2C),
    surfaceContainerLow = Color(0xFF1E1E1E),
    outline = Color(0xFF373737),
    outlineVariant = Color(0xFF2F2F2F),
)

@Composable
fun PautaTheme(mode: Int, fontIndex: Int = 0, content: @Composable () -> Unit) {
    val dark = when (mode) {
        1 -> false
        2 -> true
        else -> isSystemInDarkTheme()
    }
    val font = APP_FONTS.getOrNull(fontIndex)?.second ?: APP_FONTS[0].second
    androidx.compose.runtime.CompositionLocalProvider(LocalDark provides dark, LocalAppFont provides font) {
        MaterialTheme(
            colorScheme = if (dark) DarkScheme else LightScheme,
            typography = Typography().withFont(font),
            content = content,
        )
    }
}
