package app.minwise.kit

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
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

/** The tokens of DESIGN.md, from res/values/colors.xml. Warm is time, cool is focus, red is only closed or held. */
@Immutable
data class Tokens(
    val ground: Color,
    val raised: Color,
    val glass: Color,
    val press: Color,
    val line: Color,
    val edge: Color,
    val text: Color,
    val muted: Color,
    val fill: Color,
    val onFill: Color,
    val warm: Color,
    val cool: Color,
    val stop: Color,
    val stopGround: Color,
)

@Composable
private fun tokens() = Tokens(
    ground = colorResource(R.color.ground), raised = colorResource(R.color.raised), glass = colorResource(R.color.glass),
    press = colorResource(R.color.press), line = colorResource(R.color.line), edge = colorResource(R.color.edge),
    text = colorResource(R.color.text), muted = colorResource(R.color.muted), fill = colorResource(R.color.fill),
    onFill = colorResource(R.color.on_fill), warm = colorResource(R.color.warm), cool = colorResource(R.color.cool),
    stop = colorResource(R.color.stop), stopGround = colorResource(R.color.stop_ground),
)

private val LocalTokens = staticCompositionLocalOf<Tokens> { error("No MinwiseTheme around this") }

@OptIn(ExperimentalTextApi::class)
private fun hanken(weight: Int) = Font(
    R.font.hanken, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

private val Sans = FontFamily(hanken(200), hanken(300), hanken(400), hanken(500), hanken(550), hanken(600))
private val Serif = FontFamily(Font(R.font.serif, FontWeight.Light))

/** The sizes of DESIGN.md. */
object Type {
    private fun style(family: FontFamily, weight: Int, size: Int, line: Int, tracking: Float = 0f) = TextStyle(
        fontFamily = family, fontWeight = FontWeight(weight), fontSize = size.sp, lineHeight = line.sp, letterSpacing = tracking.em,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )

    val tiny = style(Sans, 500, 13, 17)
    val small = style(Sans, 400, 14, 20)
    val body = style(Sans, 400, 16, 24)
    val row = style(Sans, 500, 16, 22)
    val label = style(Sans, 550, 15, 20)
    val button = style(Sans, 600, 15, 20)
    val title = style(Sans, 550, 17, 24)

    /** Page titles, and what the Gatekeeper says. */
    val head = style(Serif, 300, 30, 36)
    val wideHead = style(Serif, 300, 38, 44)
    val speech = style(Serif, 300, 23, 30)
    val greeting = style(Serif, 300, 27, 35)

    /** Numbers that are not large enough to be drawn by [Num]. */
    val figure = style(Sans, 300, 28, 34, -.02f)

    /** A large number, [size] sp high. */
    fun number(size: Float) = TextStyle(
        fontFamily = Sans, fontWeight = FontWeight(200), fontSize = size.sp, lineHeight = size.sp,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )

    const val LARGE = 92f
    const val COUNTING = 74f
}

object Mw {
    val colors: Tokens @Composable get() = LocalTokens.current

    /** For what you press or type in. */
    val control = RoundedCornerShape(14.dp)

    /** For the main button. */
    val main = RoundedCornerShape(18.dp)

    /** For boxes. */
    val box = RoundedCornerShape(24.dp)

    val ease = CubicBezierEasing(.2f, .8f, .2f, 1f)

    fun <T> quick(): TweenSpec<T> = tween(180, easing = ease)
}

@Composable
fun MinwiseTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val t = tokens()
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = t.fill, onPrimary = t.onFill, primaryContainer = t.fill, onPrimaryContainer = t.onFill,
        secondary = t.text, onSecondary = t.ground, secondaryContainer = t.raised, onSecondaryContainer = t.text,
        tertiary = t.text, onTertiary = t.ground, tertiaryContainer = t.raised, onTertiaryContainer = t.text,
        background = t.ground, onBackground = t.text, surface = t.ground, onSurface = t.text,
        surfaceVariant = t.raised, onSurfaceVariant = t.muted, surfaceTint = Color.Transparent,
        surfaceContainerLowest = t.raised, surfaceContainerLow = t.raised, surfaceContainer = t.raised,
        surfaceContainerHigh = t.raised, surfaceContainerHighest = t.raised,
        inverseSurface = t.text, inverseOnSurface = t.ground, inversePrimary = t.fill,
        error = t.stop, onError = t.ground, errorContainer = t.stopGround, onErrorContainer = t.text,
        outline = t.edge, outlineVariant = t.line,
    )
    CompositionLocalProvider(
        LocalTokens provides t,
        // Icons and text that name no colour take this one. Without it they are black in the dark theme too.
        LocalContentColor provides t.text,
        LocalTextSelectionColors provides TextSelectionColors(handleColor = t.text, backgroundColor = t.cool.copy(alpha = 0.35f)),
    ) {
        MaterialTheme(
            colorScheme = scheme,
            shapes = Shapes(extraSmall = Mw.control, small = Mw.control, medium = Mw.box, large = Mw.box, extraLarge = Mw.box),
            typography = Typography(
                headlineLarge = Type.wideHead, headlineMedium = Type.head, headlineSmall = Type.speech,
                titleLarge = Type.title, titleMedium = Type.row, titleSmall = Type.label,
                bodyLarge = Type.body, bodyMedium = Type.small, bodySmall = Type.tiny,
                labelLarge = Type.label, labelMedium = Type.tiny, labelSmall = Type.tiny,
            ),
            content = content,
        )
    }
}
