package app.tvremote.phone.ui

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tvremote.phone.R

/** Which palette the app uses. System follows the phone's light or dark setting. */
enum class Appearance { System, Light, Dark }

private class Palette(
    val ground: Color,
    /** Quiet fills: soft buttons, fields, sheets and touch surfaces. */
    val panel: Color,
    val seam: Color,
    /** Text and icons on [ground] and [panel]. */
    val bone: Color,
    val dim: Color,
    /** The fill of the one main action, and of a selected choice. */
    val primary: Color,
    val onPrimary: Color,
    val fault: Color,
    /** The remote's own shapes (direction circle, round keys, rocker): near black in both palettes. */
    val shape: Color,
    val onShape: Color,
    val shapeDim: Color,
    val shapeSeam: Color,
)

/**
 * The "minimal, Inter" palette from the Doop canvas: black, dark grey and off-white. The greys are lighter than the
 * canvas's, which made keys all but vanish into the black on a real screen.
 */
private val DarkPalette = Palette(
    ground = Color(0xFF000000),
    panel = Color(0xFF1F1F1F),
    seam = Color(0xFF363636),
    bone = Color(0xFFEEEEEC),
    dim = Color(0xFF9A9A96),
    primary = Color(0xFFEEEEEC),
    onPrimary = Color(0xFF000000),
    fault = Color(0xFFF0705A),
    shape = Color(0xFF2A2A2A),
    onShape = Color(0xFFEEEEEC),
    shapeDim = Color(0xFF9A9A96),
    shapeSeam = Color(0xFF4A4A4A),
)

private val LightPalette = Palette(
    ground = Color(0xFFD6D6D2),
    panel = Color(0xFFE6E6E2),
    seam = Color(0xFFB4B4AE),
    bone = Color(0xFF111111),
    dim = Color(0xFF4F4F49),
    primary = Color(0xFF111111),
    onPrimary = Color(0xFFF2F2EF),
    fault = Color(0xFFA8341F),
    shape = Color(0xFF111111),
    onShape = Color(0xFFF2F2EF),
    shapeDim = Color(0xFF9A9A95),
    shapeSeam = Color(0xFF3A3A38),
)

/**
 * The colours every screen uses. They read from the current palette, so a screen redraws when
 * [TvRemoteTheme] switches between light and dark.
 */
object Tok {
    private var palette by mutableStateOf(DarkPalette)

    internal fun use(dark: Boolean) {
        val next = if (dark) DarkPalette else LightPalette
        if (palette !== next) palette = next
    }

    val Ground get() = palette.ground
    val Panel get() = palette.panel
    val Seam get() = palette.seam
    val Bone get() = palette.bone
    val Dim get() = palette.dim
    val Primary get() = palette.primary
    val OnPrimary get() = palette.onPrimary
    val Fault get() = palette.fault
    val Shape get() = palette.shape
    val OnShape get() = palette.onShape
    val ShapeDim get() = palette.shapeDim
    val ShapeSeam get() = palette.shapeSeam
}

/** Corner radii. Buttons and fields are pills; these are for cards, sheets and touch surfaces. */
object Radius {
    val Small = 8.dp
    val Medium = 20.dp
    val Large = 36.dp
    /** Pill-shaped keys, chips and buttons. */
    val Key = 50
}

@OptIn(ExperimentalTextApi::class)
private fun inter(weight: FontWeight) =
    Font(R.font.inter, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

val Inter = FontFamily(
    inter(FontWeight.Normal),
    inter(FontWeight.Medium),
    inter(FontWeight.SemiBold),
    inter(FontWeight.Bold),
)

/** For pairing codes and pasted keys only, where each character has to be told apart. */
val Mono = FontFamily(
    Font(R.font.dm_mono_regular, FontWeight.Normal),
    Font(R.font.dm_mono_medium, FontWeight.Medium),
)

private fun style(size: Int, weight: FontWeight = FontWeight.Normal, line: Float = 1.4f, tracking: Float = 0f) =
    TextStyle(fontFamily = Inter, fontSize = size.sp, fontWeight = weight, lineHeight = (size * line).sp, letterSpacing = tracking.sp)

private val Type = Typography(
    displaySmall = style(30, FontWeight.SemiBold, 1.15f, -0.6f),
    headlineSmall = style(22, FontWeight.SemiBold, 1.25f, -0.2f),
    titleLarge = style(17, FontWeight.SemiBold, 1.3f),
    titleMedium = style(16, FontWeight.SemiBold, 1.3f),
    titleSmall = style(14, FontWeight.SemiBold),
    bodyLarge = style(15),
    bodyMedium = style(14),
    bodySmall = style(13),
    labelLarge = style(15, FontWeight.SemiBold),
    labelMedium = style(12, FontWeight.Medium),
    labelSmall = style(11, FontWeight.Medium),
)

/** True when [appearance] means the dark palette right now. */
@Composable
fun isDark(appearance: Appearance): Boolean = when (appearance) {
    Appearance.System -> isSystemInDarkTheme()
    Appearance.Light -> false
    Appearance.Dark -> true
}

@Composable
fun TvRemoteTheme(appearance: Appearance = Appearance.System, content: @Composable () -> Unit) {
    val dark = isDark(appearance)
    Tok.use(dark)
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val colors = base.copy(
        primary = Tok.Primary,
        onPrimary = Tok.OnPrimary,
        secondary = Tok.Bone,
        onSecondary = Tok.Ground,
        secondaryContainer = Tok.Panel,
        onSecondaryContainer = Tok.Bone,
        background = Tok.Ground,
        onBackground = Tok.Bone,
        surface = Tok.Ground,
        onSurface = Tok.Bone,
        surfaceVariant = Tok.Panel,
        onSurfaceVariant = Tok.Dim,
        surfaceContainer = Tok.Panel,
        surfaceContainerHigh = Tok.Panel,
        surfaceContainerHighest = Tok.Panel,
        surfaceContainerLow = Tok.Panel,
        error = Tok.Fault,
        onError = Tok.Ground,
        outline = Tok.Seam,
        outlineVariant = Tok.Seam,
    )
    MaterialTheme(colorScheme = colors, typography = Type) {
        // Icons take the colour of what they sit on; this is the one for the plain screen.
        CompositionLocalProvider(LocalContentColor provides Tok.Bone, content = content)
    }
}
