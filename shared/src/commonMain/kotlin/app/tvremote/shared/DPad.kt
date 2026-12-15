package app.tvremote.shared

// Copied from the Android phone app (ui/Controls.kt, ui/Kit.kt, ui/Theme.kt). Keep the look in step.

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tvremote.atv.Keys
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Which palette the app uses. System follows the phone's light or dark setting. */
internal enum class Appearance {
    System, Light, Dark;

    companion object {
        fun from(text: String?): Appearance = entries.firstOrNull { it.name == text } ?: System
    }
}

/** True when [appearance] means the dark palette right now. */
@Composable
internal fun isDark(appearance: Appearance): Boolean = when (appearance) {
    Appearance.System -> isSystemInDarkTheme()
    Appearance.Light -> false
    Appearance.Dark -> true
}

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
    ground = Color(0xFF000000), panel = Color(0xFF1F1F1F), seam = Color(0xFF363636), bone = Color(0xFFEEEEEC),
    dim = Color(0xFF9A9A96), primary = Color(0xFFEEEEEC), onPrimary = Color(0xFF000000), fault = Color(0xFFF0705A),
    shape = Color(0xFF2A2A2A), onShape = Color(0xFFEEEEEC), shapeDim = Color(0xFF9A9A96), shapeSeam = Color(0xFF4A4A4A),
)

private val LightPalette = Palette(
    ground = Color(0xFFD6D6D2), panel = Color(0xFFE6E6E2), seam = Color(0xFFB4B4AE), bone = Color(0xFF111111),
    dim = Color(0xFF4F4F49), primary = Color(0xFF111111), onPrimary = Color(0xFFF2F2EF), fault = Color(0xFFA8341F),
    shape = Color(0xFF111111), onShape = Color(0xFFF2F2EF), shapeDim = Color(0xFF9A9A95), shapeSeam = Color(0xFF3A3A38),
)

/**
 * The colours every screen uses. They read from the current palette, so a screen redraws when
 * [use] switches between light and dark.
 */
internal object Tok {
    private var palette by mutableStateOf(DarkPalette)

    fun use(dark: Boolean) {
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
internal object Radius {
    val Small = 8.dp
    val Medium = 20.dp
    val Large = 36.dp
    /** Pill-shaped keys, chips and buttons. */
    val Key = 50
}

/** The colour of text and icons on the surface they sit on; keys and buttons set it for their content. */
internal val LocalContent = compositionLocalOf { Color.Unspecified }

/** How a key is filled: [Shape] for the remote's own keys, [Soft] for quiet ones, [Primary] for the main action. */
internal enum class Tone { Shape, Soft, Primary }

/**
 * The D-pad: one circle with a dot for each direction and an unlabelled OK ring in the middle, proportioned like
 * the design's 320dp circle at any [diameter]. [outline] draws it with no fill, for when there is no TV to drive.
 * [onKey] gets the TV key code.
 */
@Composable
internal fun DPad(onKey: (Int) -> Unit, enabled: Boolean, diameter: Dp = 320.dp, outline: Boolean = false) {
    val unit = diameter / 320f
    Box(
        Modifier.size(diameter).clip(CircleShape)
            .background(if (outline) Color.Transparent else Tok.Shape)
            .alpha(if (enabled || outline) 1f else 0.5f),
    ) {
        val dot = if (outline) Tok.Seam else Tok.ShapeDim
        // Each arrow is a zone much larger than its dot: from the rim to the OK ring.
        val across = unit * 148f
        val deep = unit * 86f
        val inset = unit * 30f
        // Absolute alignment: Left and Right must not flip in right-to-left languages.
        ArrowZone("Up", enabled, dot, Modifier.align(Alignment.TopCenter).size(across, deep), Alignment.TopCenter, inset) { onKey(Keys.DPAD_UP) }
        ArrowZone("Down", enabled, dot, Modifier.align(Alignment.BottomCenter).size(across, deep), Alignment.BottomCenter, inset) { onKey(Keys.DPAD_DOWN) }
        ArrowZone("Left", enabled, dot, Modifier.align(AbsoluteAlignment.CenterLeft).size(deep, across), AbsoluteAlignment.CenterLeft, inset) { onKey(Keys.DPAD_LEFT) }
        ArrowZone("Right", enabled, dot, Modifier.align(AbsoluteAlignment.CenterRight).size(deep, across), AbsoluteAlignment.CenterRight, inset) { onKey(Keys.DPAD_RIGHT) }

        var pressed by remember { mutableStateOf(false) }
        Box(
            Modifier.align(Alignment.Center).size(unit * 148f).clip(CircleShape)
                .background(if (pressed) lerp(Tok.Shape, Tok.OnShape, 0.18f) else Color.Transparent)
                .border(1.5.dp, if (outline) Tok.Seam else Tok.ShapeSeam, CircleShape)
                .remoteKeyInput("OK", enabled, repeat = false, onPress = { onKey(Keys.DPAD_CENTER) }) { pressed = it },
        )
    }
}

/** One side of the circle: a held key that shows itself by its dot growing. */
@Composable
private fun ArrowZone(
    description: String,
    enabled: Boolean,
    dot: Color,
    modifier: Modifier,
    edge: Alignment,
    inset: Dp,
    onPress: () -> Unit,
) {
    var pressed by remember { mutableStateOf(false) }
    Box(modifier.remoteKeyInput(description, enabled, repeat = true, onPress = onPress) { pressed = it }, contentAlignment = edge) {
        // The dot's centre sits [inset] from the rim whether it is resting or pressed.
        val size = if (pressed) 14.dp else 6.dp
        Box(Modifier.padding(inset - size / 2).size(size).background(if (pressed) Tok.OnShape else dot, CircleShape))
    }
}

/**
 * A remote key: round when it is as wide as it is tall, a pill otherwise. See [remoteKeyInput] for how it fires.
 * [content] inherits the colour that reads on the fill. A disabled key is dimmed and inert.
 */
@Composable
internal fun PhysicalKey(
    description: String,
    onPress: () -> Unit,
    modifier: Modifier,
    repeat: Boolean = false,
    enabled: Boolean = true,
    tone: Tone = Tone.Shape,
    content: @Composable BoxScope.() -> Unit,
) {
    var pressed by remember { mutableStateOf(false) }
    val (fill, on) = when (tone) {
        Tone.Shape -> Tok.Shape to Tok.OnShape
        Tone.Soft -> Tok.Panel to Tok.Bone
        Tone.Primary -> Tok.Primary to Tok.OnPrimary
    }
    Box(
        modifier
            .alpha(if (enabled) 1f else 0.4f)
            .clip(RoundedCornerShape(Radius.Key))
            .background(if (pressed) lerp(fill, on, 0.18f) else fill)
            .remoteKeyInput(description, enabled, repeat, onPress) { pressed = it },
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContent provides on) { content() }
    }
}

/** Icon-only key, the most common case. */
@Composable
internal fun IconKey(
    icon: Icon,
    description: String,
    onPress: () -> Unit,
    modifier: Modifier,
    repeat: Boolean = false,
    enabled: Boolean = true,
    iconSize: Dp = 26.dp,
    tone: Tone = Tone.Shape,
) = PhysicalKey(description, onPress, modifier, repeat, enabled, tone) { Ico(icon, size = iconSize) }

/**
 * Remote-key input: fires on touch-down, which feels quicker than on release, and with [repeat]
 * keeps firing while held, like a real remote. [onPressedChange] drives the pressed look.
 */
@Composable
internal fun Modifier.remoteKeyInput(
    description: String,
    enabled: Boolean,
    repeat: Boolean,
    onPress: () -> Unit,
    onPressedChange: (Boolean) -> Unit,
): Modifier {
    val haptic = LocalHapticFeedback.current
    val fire by rememberUpdatedState(onPress)
    val pressedChange by rememberUpdatedState(onPressedChange)
    // One node per key, so VoiceOver does not also read the "OK" legend inside it.
    return clearAndSetSemantics {
        role = Role.Button
        contentDescription = description
        if (enabled) onClick { fire(); true } else disabled()
    }.pointerInput(repeat, enabled) {
        if (!enabled) return@pointerInput
        detectTapGestures(onPress = {
            pressedChange(true)
            // VirtualKey, not Android's TextHandleMove: that one is silent on iOS.
            haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
            fire()
            coroutineScope {
                val repeater = if (repeat) launch {
                    delay(400)
                    while (true) {
                        fire()
                        delay(90)
                    }
                } else null
                tryAwaitRelease()
                repeater?.cancel()
            }
            pressedChange(false)
        })
    }
}
