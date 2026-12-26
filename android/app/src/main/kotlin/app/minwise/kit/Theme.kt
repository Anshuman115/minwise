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

/** The tokens of DESIGN.md, from res/values/colors.xml. Yellow is only time or the one primary action, red is only closed or held. */
@Immutable
data class Tokens(
    val ground: Color,
    val surface: Color,
    val sunken: Color,
    val line: Color,
    val text: Color,
    val muted: Color,
    val stop: Color,
    val stopGround: Color,
    val control: Color,
    val tape: Color,
    val tapeEdge: Color,
    val onTape: Color,
    val case: Color,
    val caseRaised: Color,
    val faceInk: Color,
    val faceMuted: Color,
)

@Composable
private fun tokens() = Tokens(
    ground = colorResource(R.color.ground), surface = colorResource(R.color.surface), sunken = colorResource(R.color.sunken),
    line = colorResource(R.color.line), text = colorResource(R.color.text), muted = colorResource(R.color.muted),
    stop = colorResource(R.color.stop), stopGround = colorResource(R.color.stop_ground), control = colorResource(R.color.control),
    tape = colorResource(R.color.tape), tapeEdge = colorResource(R.color.tape_edge), onTape = colorResource(R.color.on_tape),
    case = colorResource(R.color.case_face), caseRaised = colorResource(R.color.case_raised),
    faceInk = colorResource(R.color.face_ink), faceMuted = colorResource(R.color.face_muted),
)

private val LocalTokens = staticCompositionLocalOf<Tokens> { error("No MinwiseTheme around this") }

@OptIn(ExperimentalTextApi::class)
private fun archivo(weight: Int, width: Float) = Font(
    R.font.archivo, FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(width)),
)

private val Words = FontFamily(archivo(425, 100f), archivo(550, 100f), archivo(620, 100f))
private val Numbers = FontFamily(archivo(850, 70f))
private val Head = FontFamily(archivo(825, 79f))
private val Title = FontFamily(archivo(730, 90f))
private val Print = FontFamily(archivo(800, 74f))

/** The seven sizes of DESIGN.md, for words and for numbers that measure time. */
object Type {
    private fun words(size: Int, line: Int, weight: Int, tracking: Float = 0f) = TextStyle(
        fontFamily = Words, fontWeight = FontWeight(weight), fontSize = size.sp, lineHeight = line.sp, letterSpacing = tracking.em,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )

    private fun numbers(size: Int) = TextStyle(
        fontFamily = Numbers, fontWeight = FontWeight(850), fontSize = size.sp, lineHeight = size.sp,
        fontFeatureSettings = "tnum", letterSpacing = (-.035f).em,
    )

    val tiny = words(13, 17, 550)
    val small = words(14, 20, 550)
    val label = words(14, 18, 620)
    val body = words(16, 24, 425)
    val strong = words(16, 22, 620)
    val title = words(22, 25, 730, -0.02f).copy(fontFamily = Title)
    val head = words(38, 39, 825, -0.035f).copy(fontFamily = Head)
    val print = numbers(11).copy(fontFamily = Print, fontWeight = FontWeight(800), letterSpacing = 0.em)

    val n14 = numbers(14)
    val n16 = numbers(16)
    val n20 = numbers(20)
    val n28 = numbers(28)
    val n44 = numbers(44)
    val n56 = numbers(56)
    val n72 = numbers(72)
}

object Mw {
    val colors: Tokens @Composable get() = LocalTokens.current
    val panel = RoundedCornerShape(6.dp)
    val control = RoundedCornerShape(4.dp)
    val tape = RoundedCornerShape(2.dp)

    val ease = CubicBezierEasing(.2f, .8f, .2f, 1f)

    fun <T> quick(): TweenSpec<T> = tween(160, easing = ease)

    fun <T> pull(): TweenSpec<T> = tween(320, easing = CubicBezierEasing(.3f, 0f, .65f, 1f))

    fun <T> settle(): TweenSpec<T> = tween(180, easing = CubicBezierEasing(.2f, .85f, .3f, 1.16f))
}

@Composable
fun MinwiseTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val t = tokens()
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = t.tape, onPrimary = t.onTape, primaryContainer = t.tape, onPrimaryContainer = t.onTape,
        // Selected things that are neither time nor the primary action are ink, not yellow.
        secondary = t.text, onSecondary = t.ground, secondaryContainer = t.sunken, onSecondaryContainer = t.text,
        tertiary = t.text, onTertiary = t.ground, tertiaryContainer = t.sunken, onTertiaryContainer = t.text,
        background = t.ground, onBackground = t.text, surface = t.ground, onSurface = t.text,
        surfaceVariant = t.sunken, onSurfaceVariant = t.muted, surfaceTint = Color.Transparent,
        surfaceContainerLowest = t.surface, surfaceContainerLow = t.surface, surfaceContainer = t.surface,
        surfaceContainerHigh = t.surface, surfaceContainerHighest = t.sunken,
        inverseSurface = t.text, inverseOnSurface = t.ground, inversePrimary = t.tape,
        error = t.stop, onError = t.ground, errorContainer = t.stopGround, onErrorContainer = t.text,
        outline = t.muted, outlineVariant = t.line,
    )
    CompositionLocalProvider(
        LocalTokens provides t,
        // Icons and text that name no colour take this one. Without it they are black in the dark theme too.
        LocalContentColor provides t.text,
        LocalTextSelectionColors provides TextSelectionColors(handleColor = t.text, backgroundColor = t.tape.copy(alpha = 0.4f)),
    ) {
        MaterialTheme(
            colorScheme = scheme,
            shapes = Shapes(
                extraSmall = Mw.control, small = Mw.control, medium = Mw.panel, large = Mw.panel, extraLarge = Mw.panel,
            ),
            typography = Typography(
                displayLarge = Type.n72, displayMedium = Type.n44, displaySmall = Type.n44,
                headlineLarge = Type.head, headlineMedium = Type.head, headlineSmall = Type.title,
                titleLarge = Type.title, titleMedium = Type.strong, titleSmall = Type.label,
                bodyLarge = Type.body, bodyMedium = Type.small, bodySmall = Type.tiny,
                labelLarge = Type.label, labelMedium = Type.tiny, labelSmall = Type.tiny,
            ),
            content = content,
        )
    }
}
