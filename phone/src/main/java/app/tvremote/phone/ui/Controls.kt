package app.tvremote.phone.ui

import androidx.compose.foundation.background
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tvremote.phone.atv.Keys
import kotlin.math.abs
import kotlin.math.sign

// Left and Right must not flip in right-to-left languages: they map to fixed TV keys.
/**
 * The D-pad: one circle with a dot for each direction and an unlabelled OK ring in the middle, proportioned like
 * the design's 320dp circle at any [diameter]. [outline] draws it with no fill, for when there is no TV to drive.
 */
@Composable
fun DPad(onKey: (Int) -> Unit, enabled: Boolean, modifier: Modifier = Modifier, diameter: Dp = 320.dp, outline: Boolean = false) {
    val unit = diameter / 320f
    Box(
        modifier.size(diameter).clip(CircleShape)
            .background(if (outline) Color.Transparent else Tok.Shape)
            .alpha(if (enabled || outline) 1f else 0.5f),
    ) {
        val dot = if (outline) Tok.Seam else Tok.ShapeDim
        // Each arrow is a zone much larger than its dot: from the rim to the OK ring.
        val across = unit * 148f
        val deep = unit * 86f
        ArrowZone("Up", enabled, dot, Modifier.align(Alignment.TopCenter).size(across, deep), Alignment.TopCenter, unit * 30f) { onKey(Keys.DPAD_UP) }
        ArrowZone("Down", enabled, dot, Modifier.align(Alignment.BottomCenter).size(across, deep), Alignment.BottomCenter, unit * 30f) { onKey(Keys.DPAD_DOWN) }
        ArrowZone("Left", enabled, dot, Modifier.align(AbsoluteAlignment.CenterLeft).size(deep, across), AbsoluteAlignment.CenterLeft, unit * 30f) { onKey(Keys.DPAD_LEFT) }
        ArrowZone("Right", enabled, dot, Modifier.align(AbsoluteAlignment.CenterRight).size(deep, across), AbsoluteAlignment.CenterRight, unit * 30f) { onKey(Keys.DPAD_RIGHT) }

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

/** Swipe to move focus on the TV, tap for OK, long-press for Back. */
@Composable
fun Touchpad(onKey: (Int) -> Unit, enabled: Boolean, modifier: Modifier = Modifier) {
    val haptic = LocalHapticFeedback.current
    val send by rememberUpdatedState(onKey)
    TrailPad(
        hint = "Swipe to move · Tap to select\nHold to go back",
        enabled = enabled,
        modifier = modifier
            .semantics { contentDescription = "Touchpad. Swipe to move, tap to select, long-press to go back." },
        gestures = Modifier
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onTap = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        send(Keys.DPAD_CENTER)
                    },
                    onLongPress = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        send(Keys.BACK)
                    },
                )
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                // One focus move per 40dp of finger travel along the dominant axis.
                val step = 40.dp.toPx()
                var dx = 0f
                var dy = 0f
                detectDragGestures(onDragStart = { dx = 0f; dy = 0f }) { change, drag ->
                    change.consume()
                    dx += drag.x
                    dy += drag.y
                    while (abs(dx) >= step || abs(dy) >= step) {
                        if (abs(dx) >= abs(dy)) {
                            send(if (dx > 0) Keys.DPAD_RIGHT else Keys.DPAD_LEFT)
                            dx -= sign(dx) * step
                            dy = 0f
                        } else {
                            send(if (dy > 0) Keys.DPAD_DOWN else Keys.DPAD_UP)
                            dy -= sign(dy) * step
                            dx = 0f
                        }
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                }
            },
    )
}
