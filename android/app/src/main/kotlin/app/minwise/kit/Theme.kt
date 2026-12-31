package app.minwise.kit

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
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

/*
 * The design of the Android app: every colour, distance, corner, size and letter, once.
 * No other file holds a raw dp, sp or colour; `bun run check` in extension/ fails when one does.
 * The extension and the site have the same scales in extension/src/tokens.ts.
 */

/** Distances. Things that belong together stand at sm, groups at lg, sections at x2 and up. */
object Space {
    val none = 0.dp
    val xxs = 2.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val x2 = 32.dp
    val x3 = 48.dp
    val x4 = 64.dp
    val x5 = 96.dp
}

/** Icons and the logos of apps. */
object IconSize {
    val sm = 16.dp
    val md = 20.dp
    val lg = 24.dp
}

object LogoSize {
    val sm = 24.dp
    val md = 28.dp
    val lg = 44.dp
}

/** Sizes of controls and drawn parts, by what they are. Distances are in [Space]. */
object Dim {
    /** Edges and dividers. */
    val hairline = 1.dp

    /** Focus rings, ticks, curves and the spinner. */
    val line = 2.dp

    /** The line of a slider, of the hours and of a limit. */
    val track = 4.dp

    /** The thick bars: a session, a week, the strictness. */
    val bar = 8.dp

    /** A mark on a line. */
    val dot = 12.dp

    /** The closest the ticks of the arc of the day stand. */
    val pitch = 3.3.dp

    /** The knob of a slider and the height of a switch. */
    val knob = 24.dp

    /** The smallest thing to press. */
    val tap = 44.dp

    /** A field, a quick reply, a quiet or glass button. */
    val control = 52.dp

    /** The main button and a row of a list. */
    val main = 56.dp

    /** A step of the strictness, and a place in the rail. */
    val level = 64.dp

    /** The least height of a tile of Today. */
    val tile = 172.dp

    /** The curve of the day, and the bars of the week. */
    val chart = 72.dp
    val spark = 52.dp

    /** The round dial, and the larger one of the Focus page. */
    val dial = 244.dp
    val dialLarge = 272.dp

    /** The most of a chat that shows at once. */
    val chat = 320.dp

    /** The least width of the button laid over another app. */
    val button = 192.dp

    /** The widest the floating bar, a side column, a card and a column of rows get. */
    val nav = 276.dp
    val narrow = 300.dp
    val card = 420.dp
    val form = 640.dp

    /** Screens lower than [low] or [short], or as wide as [wide], are laid out differently. */
    val low = 480.dp
    val short = 560.dp
    val wide = 600.dp

    /** The height a cover needs to show its thought, when the app opens again and what is closed. */
    val coverThought = 350.dp
    val coverUntil = 190.dp
    val coverLine = 132.dp
}

/** Text and controls are the same everywhere, each place has a ground of its own. */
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
    /** Second line of text on a glow, where muted is too dark. */
    val dim: Color = Color(0xD1F3F5F4),
    val line: Color = Color(0x24FFFFFF),
    val glass: Color = Color(0x17FFFFFF),
    val press: Color = Color(0x26FFFFFF),
    val edge: Color = Color(0x80FFFFFF),
    val well: Color = Color(0x99000000),
    val fill: Color = Color(0xFFF3F5F4),
    val onFill: Color = Color(0xFF15201F),
    val onFillMark: Color = Color(0xFF574A91),
    val stop: Color = Color(0xFFFFA594),
    val stopGround: Color = Color(0xFF4A2426),
) {
    /** The bar where it floats over a page. */
    val floating = bar.copy(alpha = .95f)
}

/** What instruments are drawn with, from lit to unlit, and the plate of the dial. */
object Ink {
    val lit = Color.White
    val soft = Color(0xBFFFFFFF)
    val track = Color(0x4DFFFFFF)
    val plate = Color(0x8C0D0E1A)

    /** What fills the hold button of the Gate. */
    val holdFill = Color(0xFF7164D6)

    /** Over the closed app behind the Gate. Without the blur it must not be readable. */
    val veil = Color(0x8C0E1216)
    val veilSolid = Color(0xED0E1216)

    /** A panel on the water: darker than a tile, so its words stay readable. */
    val focusGlass = Color(0xB30C2A35)

    /** How strong the band of hours on a timeline and the dot of a day without minutes are. */
    const val BAND = .28f
    const val FAINT = .5f
}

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

object Type {
    private fun style(weight: Int, size: Int, line: Int, tracking: Float = 0f) = TextStyle(
        fontFamily = bricolage(weight, size), fontWeight = FontWeight(weight), fontSize = size.sp, lineHeight = line.sp, letterSpacing = tracking.em,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )

    val tiny = style(500, 12, 16)
    val small = style(400, 14, 20)
    val label = style(500, 15, 20)
    val body = style(400, 16, 24)
    val row = style(500, 16, 24)
    val button = style(600, 16, 24)
    val title = style(500, 17, 24)

    /** What a tile says. */
    val word = style(400, 24, 28, -.015f)

    /** The question on the card, and a smaller one for long sentences. */
    val question = style(500, 28, 32, -.015f)
    val sentence = style(500, 21, 28, -.01f)

    /** Page titles. */
    val head = style(500, 38, 44, -.015f)

    /** A large number. Its digits share one width, so a countdown never jumps. */
    fun number(size: Float) = TextStyle(
        fontFamily = numbers, fontWeight = FontWeight(300), fontSize = size.sp, lineHeight = size.sp, letterSpacing = (-.035f).em,
        fontFeatureSettings = "tnum", lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )

    private val numbers = bricolage(300, 96)

    /** Sizes of [number]: a time that is left, the minutes of today, the clock of a session. */
    const val TIMER = 64f
    const val TOTAL = 88f
    const val SESSION = 104f

    /** Makes a number smaller where [size] would not fit. */
    fun fit(size: Float) = TextAutoSize.StepBased(28.sp, size.sp, 2.sp)
}

object Mw {
    val colors: Tokens @Composable get() = LocalTokens.current

    /** For a thing inside a control. */
    val inner = RoundedCornerShape(12.dp)

    /** For what you press, type in or read in a page. */
    val control = RoundedCornerShape(16.dp)

    /** For a card that floats. */
    val cardCorner = 28.dp
    val card = RoundedCornerShape(cardCorner)

    /** For a check box, which [inner] would make round. */
    val box = RoundedCornerShape(8.dp)

    /** How much of a control that cannot be used shows. */
    const val OFF = .38f

    /** For buttons and bars, with round ends. */
    val pill = RoundedCornerShape(50)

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
            shapes = Shapes(extraSmall = Mw.control, small = Mw.control, medium = Mw.control, large = Mw.control, extraLarge = Mw.card),
            typography = Typography(bodyLarge = Type.body, bodyMedium = Type.small, labelLarge = Type.label),
            content = content,
        )
    }
}
