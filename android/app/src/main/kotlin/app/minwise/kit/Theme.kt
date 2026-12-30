package app.minwise.kit

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.minwise.R

/** The colours of DESIGN.md. Text and controls are the same everywhere, each place has a ground of its own. */
@Immutable
data class Tokens(
    val ground: Color,
    val tile: Color,
    /** The floating bar. */
    val bar: Color,
    val accent: Color,
    /** The light that rises in a tile of this place. */
    val glow: Color,
    val text: Color = Color(0xFFF3F5F4),
    val muted: Color = Color(0xFFB4BFBF),
    val line: Color = Color(0x24FFFFFF),
    val glass: Color = Color(0x17FFFFFF),
    val edge: Color = Color(0x80FFFFFF),
    val well: Color = Color(0x99000000),
    val fill: Color = Color(0xFFF3F5F4),
    val onFill: Color = Color(0xFF15201F),
    val stop: Color = Color(0xFFFFA594),
    val stopGround: Color = Color(0xFF4A2426),
)

object Look {
    val today = Tokens(Color(0xFF16272B), Color(0xFF22353A), Color(0xFF3A4748), Color(0xFF8FE0DC), Color(0xFF2F7F83))
    val rules = Tokens(Color(0xFF1D211B), Color(0xFF2B3029), Color(0xFF454A3F), Color(0xFFC5E58F), Color(0xFF5C7A3A))
    val focus = Tokens(Color(0xFF0C2A35), Color(0xFF17404E), Color(0xFF2B4C58), Color(0xFF9ED3F2), Color(0xFF3D6680))
    val keeper = Tokens(Color(0xFF221B31), Color(0xFF2F2742), Color(0xFF463D59), Color(0xFFB9B0FF), Color(0xFF574A91))
    val gate = Tokens(Color(0xFF1B1C2B), Color(0xFF2F2742), Color(0xFF463D59), Color(0xFFB9B0FF), Color(0xFF4A4391))
}

/** A bright colour for a mark and the glow behind it. Things in a list take them in turn. */
@Immutable
class Hue(val mark: Color, val glow: Color) {
    companion object {
        val pink = Hue(Color(0xFFFF9CC4), Color(0xFF7D3F63))
        val coral = Hue(Color(0xFFFFA38C), Color(0xFF8A4B3C))
        val amber = Hue(Color(0xFFFFC877), Color(0xFF87602C))
        val blue = Hue(Color(0xFF9ED3F2), Color(0xFF3D6680))
        val green = Hue(Color(0xFFC5E58F), Color(0xFF5C7A3A))
        val violet = Hue(Color(0xFFB9B0FF), Color(0xFF574A91))
        val teal = Hue(Color(0xFF8FE0DC), Color(0xFF2F7F83))
        val week = Hue(Color(0xFF9CC4F5), Color(0xFF3B5C86))

        private val apps = listOf(pink, coral, amber, blue, green, violet)
        private val rules = listOf(green, amber, blue, violet, pink, coral)

        fun app(index: Int) = apps[index.mod(apps.size)]
        fun rule(index: Int) = rules[index.mod(rules.size)]
    }
}

private val LocalTokens = staticCompositionLocalOf<Tokens> { error("No MinwiseTheme around this") }

/** The font is drawn for each size, so a small word is wider and more open than a title. */
@OptIn(ExperimentalTextApi::class)
private fun bricolage(weight: Int, size: Int) = FontFamily(
    Font(
        R.font.bricolage, FontWeight(weight),
        variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.Setting("opsz", size.coerceIn(12, 96).toFloat())),
    ),
)

/** The sizes of DESIGN.md. */
object Type {
    private fun style(weight: Int, size: Int, line: Int, tracking: Float = 0f) = TextStyle(
        fontFamily = bricolage(weight, size), fontWeight = FontWeight(weight), fontSize = size.sp, lineHeight = line.sp, letterSpacing = tracking.em,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )

    val tab = style(500, 12, 14)
    val small = style(400, 14, 20)
    val body = style(400, 16, 23)
    val row = style(500, 16, 22)
    val label = style(500, 15, 20)
    val button = style(600, 16, 20)
    val title = style(500, 17, 24)

    /** What a tile says. */
    val word = style(400, 25, 29, -.015f)

    /** The question on the card, and a smaller one for long sentences. */
    val question = style(500, 28, 33, -.015f)
    val sentence = style(500, 21, 28, -.01f)

    /** Page titles. */
    val head = style(500, 38, 42, -.015f)

    /** A large number. Its digits share one width, so a countdown never jumps. */
    fun number(size: Float) = TextStyle(
        fontFamily = numbers, fontWeight = FontWeight(300), fontSize = size.sp, lineHeight = size.sp, letterSpacing = (-.035f).em,
        fontFeatureSettings = "tnum", lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )

    private val numbers = bricolage(300, 96)
}

object Mw {
    val colors: Tokens @Composable get() = LocalTokens.current

    /** For what you press or type in. */
    val control = RoundedCornerShape(15.dp)

    /** For the main button. */
    val main = RoundedCornerShape(28.dp)

    val tile = RoundedCornerShape(16.dp)
    val card = RoundedCornerShape(30.dp)

    val ease = CubicBezierEasing(.2f, .8f, .2f, 1f)

    fun <T> quick(): TweenSpec<T> = tween(180, easing = ease)
}

/** Minwise is dark in both system themes: its photographs and glows are drawn for that. */
@Composable
fun MinwiseTheme(look: Tokens = Look.today, content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = look.fill, onPrimary = look.onFill, background = look.ground, onBackground = look.text,
        surface = look.tile, onSurface = look.text, onSurfaceVariant = look.muted, surfaceTint = Color.Transparent,
        error = look.stop, onError = look.ground, outline = look.edge, outlineVariant = look.line,
    )
    CompositionLocalProvider(
        LocalTokens provides look,
        LocalContentColor provides look.text,
        LocalTextSelectionColors provides TextSelectionColors(handleColor = look.text, backgroundColor = look.accent.copy(alpha = 0.35f)),
    ) {
        MaterialTheme(
            colorScheme = scheme,
            shapes = Shapes(extraSmall = Mw.control, small = Mw.control, medium = Mw.tile, large = Mw.tile, extraLarge = Mw.card),
            typography = Typography(bodyLarge = Type.body, bodyMedium = Type.small, labelLarge = Type.label),
            content = content,
        )
    }
}
