package app.tvremote.shared

// Copied from the Android phone app (ui/Kit.kt, ui/AcScreens.kt), foundation only. Keep the look in step.

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tvremote.atv.Keys
import kotlinx.coroutines.delay

/** The app's typeface, loaded from the app bundle. */
internal expect val Inter: FontFamily

private fun style(color: Color, size: Int, weight: FontWeight = FontWeight.Normal, line: Float = 1.4f, tracking: Float = 0f) =
    TextStyle(color = color, fontFamily = Inter, fontSize = size.sp, fontWeight = weight, lineHeight = (size * line).sp, letterSpacing = tracking.sp)

/** The Android app's type scale. */
internal object Type {
    val Display get() = style(Tok.Bone, 30, FontWeight.SemiBold, 1.15f, -0.6f)
    val Headline get() = style(Tok.Bone, 22, FontWeight.SemiBold, 1.25f, -0.2f)
    val Title get() = style(Tok.Bone, 17, FontWeight.SemiBold, 1.3f)
    val Subtitle get() = style(Tok.Bone, 16, FontWeight.SemiBold, 1.3f)
    val Strong get() = style(Tok.Bone, 14, FontWeight.SemiBold)
    val Body get() = style(Tok.Dim, 15)
    val Small get() = style(Tok.Dim, 13)
    val Label get() = style(Tok.Bone, 15, FontWeight.SemiBold)
    /** For pairing codes and pasted keys only, where each character has to be told apart. */
    val Mono get() = TextStyle(color = Tok.Bone, fontSize = 15.sp, fontFamily = FontFamily.Monospace)
}

@Composable
internal fun Txt(text: String, style: TextStyle, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) =
    BasicText(text, modifier, style, overflow = TextOverflow.Ellipsis, maxLines = maxLines)

private val LocalOnSheet = compositionLocalOf { false }

/** The fill of quiet buttons and fields. A shade up on a sheet, which is itself [Tok.Panel]. */
@Composable
internal fun quietFill(): Color = if (LocalOnSheet.current) Tok.Seam else Tok.Panel

/** A pill button that acts on release (dialog and form actions, not remote keys). */
@Composable
internal fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    busy: Boolean = false,
    height: Dp = 56.dp,
) {
    val on = primary && enabled
    val fg = when {
        on -> Tok.OnPrimary
        enabled -> Tok.Bone
        else -> Tok.Dim
    }
    Box(
        modifier
            .heightIn(min = height)
            .clip(RoundedCornerShape(Radius.Key))
            .background(if (on) Tok.Primary else quietFill())
            .clickable(enabled = enabled && !busy, role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (busy) Spinner(color = fg, size = 20.dp) else Txt(text, Type.Label.copy(color = fg, textAlign = TextAlign.Center))
    }
}

/** A round icon button that acts on release: the display light, a copies stepper. */
@Composable
internal fun CircleButton(
    icon: Icon,
    description: String,
    onClick: () -> Unit,
    primary: Boolean = false,
    enabled: Boolean = true,
) {
    Box(
        Modifier.size(48.dp).alpha(if (enabled) 1f else 0.4f).clip(CircleShape)
            .background(if (primary) Tok.Primary else quietFill())
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Ico(icon, tint = if (primary) Tok.OnPrimary else Tok.Bone) }
}

/** Plain text action, for Cancel and similar. */
@Composable
internal fun TextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Tok.Dim) {
    Box(
        modifier.height(56.dp).clip(RoundedCornerShape(Radius.Key)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Txt(text, Type.Label.copy(color = color)) }
}

/** A 48dp icon button for header actions. */
@Composable
internal fun HeaderButton(icon: Icon, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Ico(icon, size = 24.dp) }
}

/**
 * Screen header: back, title and bare actions, with an optional status line centred underneath.
 * [fault] turns the status red.
 */
@Composable
internal fun Header(
    title: String,
    status: String? = null,
    onBack: (() -> Unit)? = null,
    fault: Boolean = false,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = if (onBack != null) 12.dp else 28.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) HeaderButton(Icon.ChevronLeft, "Back", onBack)
            Txt(title, Type.Title, Modifier.weight(1f).padding(start = if (onBack != null) 4.dp else 0.dp), maxLines = 1)
            trailing()
        }
        if (status != null) {
            Txt(
                status,
                Type.Body.copy(color = if (fault) Tok.Fault else Tok.Dim, textAlign = TextAlign.Center),
                Modifier.fillMaxWidth().padding(horizontal = 28.dp).padding(bottom = 8.dp),
            )
        }
    }
}

/**
 * One row of a list: a label, an optional second line, a value on the right and a chevron when it leads somewhere.
 * A hairline separates it from the next row unless [divider] is false.
 */
@Composable
internal fun ListRow(
    label: String,
    modifier: Modifier = Modifier,
    sub: String? = null,
    value: String? = null,
    chevron: Boolean = true,
    danger: Boolean = false,
    enabled: Boolean = true,
    divider: Boolean = true,
    onClick: () -> Unit,
) {
    Column(modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Button, onClick = onClick)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 8.dp).alpha(if (enabled) 1f else 0.4f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Txt(label, Type.Subtitle.copy(color = if (danger) Tok.Fault else Tok.Bone))
                if (sub != null) Txt(sub, Type.Small)
            }
            if (value != null) {
                Spacer(Modifier.width(12.dp))
                Txt(value, Type.Body)
            }
            if (chevron) {
                Spacer(Modifier.width(10.dp))
                Ico(Icon.ChevronRight, tint = Tok.Dim, size = 18.dp)
            }
        }
        if (divider) Hairline()
    }
}

@Composable
internal fun Hairline() = Box(Modifier.fillMaxWidth().height(1.dp).background(Tok.Seam))

/** A sheet from the bottom, for menus and short forms. Put it last in a screen's outer [Box]. */
@Composable
internal fun Sheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Overlay(onDismiss, Alignment.BottomCenter) {
        CompositionLocalProvider(LocalOnSheet provides true) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.Large)).background(Tok.Panel)
                    .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 20.dp),
                content = content,
            )
        }
    }
}

/**
 * A menu row. [value] shows the setting's state on the right; [keepOpen] leaves the menu up so the new state can be
 * seen; [chevron] marks a row that opens something.
 */
internal class MenuItem(
    val label: String,
    val danger: Boolean = false,
    val selected: Boolean = false,
    val value: String? = null,
    val enabled: Boolean = true,
    val keepOpen: Boolean = false,
    val chevron: Boolean = false,
    val onClick: () -> Unit,
)

/** A menu: a sheet with plain rows; destructive rows in the fault colour. */
@Composable
internal fun Menu(onDismiss: () -> Unit, items: List<MenuItem>, title: String? = null) {
    Sheet(onDismiss) {
        if (title != null) Txt(title, Type.Headline, Modifier.padding(bottom = 8.dp))
        items.forEachIndexed { i, item ->
            ListRow(
                item.label,
                value = item.value ?: if (item.selected) "✓" else null,
                chevron = item.chevron,
                danger = item.danger,
                enabled = item.enabled,
                divider = i < items.lastIndex,
            ) {
                if (!item.keepOpen) onDismiss()
                item.onClick()
            }
        }
    }
}

/**
 * A single-choice row (Mode, Colour). Each option is its own pill, or a circle when the row is as tall as a cell
 * is wide; the selected one is filled. At large text sizes the options wrap into two columns.
 */
@Composable
internal fun Segmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 48.dp,
) {
    val grid = LocalDensity.current.fontScale >= LARGE_TEXT
    val rows = if (grid) options.withIndex().chunked(2) else listOf(options.withIndex().toList())
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (i, label) ->
                    val on = i == selected
                    Box(
                        Modifier.weight(1f).heightIn(min = height).clip(RoundedCornerShape(Radius.Key))
                            .background(if (on) Tok.Primary else quietFill())
                            .selectable(selected = on, role = Role.Tab, onClick = { onSelect(i) }),
                        contentAlignment = Alignment.Center,
                    ) {
                        Txt(
                            label,
                            Type.Strong.copy(color = if (on) Tok.OnPrimary else Tok.Bone, textAlign = TextAlign.Center),
                            Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }
                // An odd last row keeps its cells the same width as the rows above.
                if (row.size == 1 && grid) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** From this system font scale up, single-choice rows wrap instead of squeezing every label into one line. */
private const val LARGE_TEXT = 1.3f

/** A problem that blocks the screen: what happened in red, what to do, and the actions side by side. */
@Composable
internal fun Problem(title: String, body: String, modifier: Modifier = Modifier, actions: (@Composable RowScope.() -> Unit)? = null) {
    Column(modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Txt(title, Type.Headline.copy(color = Tok.Fault, textAlign = TextAlign.Center))
        Spacer(Modifier.height(10.dp))
        Txt(body, Type.Body.copy(textAlign = TextAlign.Center))
        if (actions != null) {
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), content = actions)
        }
    }
}

/** A quiet card for something that happened and needs no action here. */
@Composable
internal fun Notice(title: String, body: String) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.Medium)).background(Tok.Panel).padding(20.dp)) {
        Txt(title, Type.Subtitle)
        Spacer(Modifier.height(6.dp))
        Txt(body, Type.Small)
    }
}

/** iOS keeps the app off the home network until Local Network access is switched on in Settings. */
@Composable
internal fun LocalNetworkCard(openSettings: () -> Unit) {
    Problem(
        "Local Network is off",
        "CouchPotato needs Local Network access to find and control your TV. Switch it on in Settings, then come back.",
    ) {
        PillButton("Open Settings", openSettings, Modifier.weight(1f), primary = true, height = 52.dp)
    }
}

/**
 * Volume up, mute and volume down on one pill, like the rocker on a physical remote.
 * Vertical beside the round keys (up on top), horizontal in the video panel (down on the left).
 */
@Composable
internal fun VolumeRocker(onKey: (Int) -> Unit, enabled: Boolean, modifier: Modifier = Modifier, vertical: Boolean = true) {
    @Composable
    fun Segment(legend: String, description: String, code: Int, mute: Boolean, segment: Modifier) {
        var pressed by remember { mutableStateOf(false) }
        Box(
            segment.clip(RoundedCornerShape(Radius.Key))
                .background(if (pressed) lerp(Tok.Shape, Tok.OnShape, 0.18f) else Color.Transparent)
                .remoteKeyInput(description, enabled, repeat = !mute, onPress = { onKey(code) }) { pressed = it },
            contentAlignment = Alignment.Center,
        ) {
            // The legends are drawn for the eye; [remoteKeyInput] names the key for screen readers.
            Txt(
                legend,
                style(
                    if (mute) Tok.ShapeDim else Tok.OnShape,
                    if (mute) 11 else 28,
                    if (mute) FontWeight.SemiBold else FontWeight.Normal,
                    1.2f,
                ),
                Modifier.clearAndSetSemantics {},
            )
        }
    }

    val pill = modifier.alpha(if (enabled) 1f else 0.4f).clip(RoundedCornerShape(Radius.Key)).background(Tok.Shape)
    if (vertical) {
        Column(pill, horizontalAlignment = Alignment.CenterHorizontally) {
            Segment("+", "Volume up", Keys.VOLUME_UP, false, Modifier.weight(1f).fillMaxWidth())
            Segment("VOL", "Mute", Keys.MUTE, true, Modifier.height(44.dp).fillMaxWidth())
            Segment("−", "Volume down", Keys.VOLUME_DOWN, false, Modifier.weight(1f).fillMaxWidth())
        }
    } else {
        Row(pill, verticalAlignment = Alignment.CenterVertically) {
            Segment("−", "Volume down", Keys.VOLUME_DOWN, false, Modifier.weight(1f).fillMaxHeight())
            Segment("VOL", "Mute", Keys.MUTE, true, Modifier.weight(1f).fillMaxHeight())
            Segment("+", "Volume up", Keys.VOLUME_UP, false, Modifier.weight(1f).fillMaxHeight())
        }
    }
}

/**
 * A flat track with a round knob. [onChange] while dragging or on a tap, [onDone] when the finger lifts.
 * [description] is spoken with the value from [valueText].
 */
@Composable
internal fun Slider(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onDone: () -> Unit = {},
    description: String = "",
    valueText: (Float) -> String = { it.toString() },
    thumb: Dp = 22.dp,
) {
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    val span = (range.endInclusive - range.start).takeIf { it > 0f } ?: 1f
    val fraction = ((value - range.start) / span).coerceIn(0f, 1f)
    BoxWithConstraints(
        modifier.fillMaxWidth().height(44.dp)
            .semantics {
                contentDescription = description
                stateDescription = valueText(value)
                setProgress { change(it.coerceIn(range)); done(); true }
            }
            .pointerInput(range) {
                fun at(x: Float) = range.start + (x / size.width).coerceIn(0f, 1f) * span
                awaitEachGesture {
                    val down = awaitFirstDown()
                    change(at(down.position.x))
                    do {
                        val e = awaitPointerEvent()
                        e.changes.firstOrNull()?.let { if (it.pressed) { change(at(it.position.x)); it.consume() } }
                    } while (e.changes.any { it.pressed })
                    done()
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val w = maxWidth
        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Tok.Seam))
        Box(Modifier.width(w * fraction).height(6.dp).clip(CircleShape).background(Tok.Primary))
        Box(Modifier.offset(x = (w - thumb) * fraction).size(thumb).background(Tok.Primary, CircleShape))
    }
}

/** A small turning arc, for "working on it". */
@Composable
internal fun Spinner(color: Color = Tok.Dim, size: Dp = 16.dp) {
    val turn by rememberInfiniteTransition().animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)))
    Canvas(Modifier.size(size).graphicsLayer { rotationZ = turn }) {
        drawArc(color, 0f, 270f, false, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
    }
}

/** A text field: a filled pill, outlined while focused. */
@Composable
internal fun Modifier.fieldBox(focused: Boolean, error: Boolean = false): Modifier =
    clip(RoundedCornerShape(Radius.Key)).background(quietFill())
        .border(1.5.dp, if (error) Tok.Fault else if (focused) Tok.Dim else Color.Transparent, RoundedCornerShape(Radius.Key))

/** A single-line field in a pill. [mono] for pasted keys, where each character has to be told apart. */
@Composable
internal fun Field(
    state: TextFieldState,
    label: String,
    placeholder: String,
    error: Boolean,
    keyboard: KeyboardOptions,
    transform: InputTransformation,
    modifier: Modifier = Modifier,
    mono: Boolean = true,
    onGo: () -> Unit = {},
) {
    var focused by remember { mutableStateOf(false) }
    val text = if (mono) Type.Mono else Type.Body.copy(color = Tok.Bone)
    BasicTextField(
        state = state,
        inputTransformation = transform,
        lineLimits = TextFieldLineLimits.SingleLine,
        textStyle = text,
        cursorBrush = SolidColor(Tok.Bone),
        keyboardOptions = keyboard,
        onKeyboardAction = { onGo() },
        decorator = TextFieldDecorator { inner ->
            Box(
                Modifier.fillMaxWidth().height(56.dp).fieldBox(focused, error).padding(horizontal = 22.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (state.text.isEmpty()) Txt(placeholder, text.copy(color = Tok.Dim), maxLines = 1)
                inner()
            }
        },
        modifier = modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.semantics { contentDescription = label },
    )
}

/** No spaces or line breaks, at most [max] characters. */
internal class TrimTo(private val max: Int) : InputTransformation {
    override fun TextFieldBuffer.transformInput() {
        val text = asCharSequence().toString()
        val trimmed = text.filterNot { it.isWhitespace() }.take(max)
        if (trimmed != text) replace(0, length, trimmed)
    }
}

/** A spinner and what it's waiting for. */
@Composable
internal fun Searching(text: String, busy: Boolean = true) {
    Row(Modifier.padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (busy) {
            Spinner(size = 14.dp)
            Spacer(Modifier.width(10.dp))
        }
        Txt(text, Type.Small)
    }
}

/** What to try when the search doesn't turn the device up. */
@Composable
internal fun NotInList(title: String, tips: List<String>) {
    Spacer(Modifier.height(32.dp))
    Txt(title, Type.Subtitle)
    Spacer(Modifier.height(10.dp))
    Tips(tips)
}

/** Numbered help steps. */
@Composable
internal fun Tips(tips: List<String>) {
    tips.forEachIndexed { i, tip ->
        Row(Modifier.padding(bottom = 12.dp), verticalAlignment = Alignment.Top) {
            Txt("${i + 1}.", Type.Small, Modifier.width(20.dp))
            Txt(tip, Type.Small)
        }
    }
}

/** The bottom of every "find it" screen: type the device's address when the search can't see it. */
@Composable
internal fun AddressEntry(
    label: String,
    hint: String,
    state: TextFieldState,
    placeholder: String,
    canConnect: Boolean,
    onConnect: () -> Unit,
    error: Boolean = false,
    busy: Boolean = false,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 12.dp, bottom = 24.dp)) {
        Txt(label, Type.Strong, Modifier.padding(start = 4.dp))
        Spacer(Modifier.height(2.dp))
        Txt(hint, Type.Small.copy(color = if (error) Tok.Fault else Tok.Dim), Modifier.padding(start = 4.dp))
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(
                state = state,
                label = label,
                placeholder = placeholder,
                error = error,
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Go),
                transform = TrimTo(15),
                mono = false,
                onGo = { if (canConnect) onConnect() },
                modifier = Modifier.weight(1f),
            )
            PillButton("Connect", onConnect, primary = true, enabled = canConnect, busy = busy)
        }
    }
}

/**
 * A touch surface that leaves a dotted trail behind the finger. It only watches;
 * the gesture handling goes in [gestures]. Only the trail redraws while a finger moves.
 */
@Composable
internal fun TrailPad(hint: String, modifier: Modifier = Modifier, gestures: Modifier = Modifier, fill: Color = Tok.Panel) {
    val trail = remember { mutableStateListOf<Offset>() }
    var lifted by remember { mutableIntStateOf(0) }
    LaunchedEffect(lifted) {
        if (lifted > 0) {
            delay(450)
            trail.clear()
        }
    }
    Box(
        modifier.clip(RoundedCornerShape(Radius.Large)).background(fill.takeOrElse { Tok.Panel })
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    trail.clear()
                    trail.add(down.position)
                    do {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        e.changes.firstOrNull { it.pressed }?.let {
                            trail.add(it.position)
                            if (trail.size > 48) trail.removeAt(0)
                        }
                    } while (e.changes.any { it.pressed })
                    lifted++
                }
            }
            .then(gestures),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            if (trail.size > 1) {
                val p = Path().apply {
                    moveTo(trail[0].x, trail[0].y)
                    for (i in 1 until trail.size) lineTo(trail[i].x, trail[i].y)
                }
                drawPath(
                    p, Tok.Dim,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(1.dp.toPx(), 11.dp.toPx()))),
                )
            }
            trail.lastOrNull()?.let { drawCircle(Tok.Primary, radius = 20.dp.toPx(), center = it) }
        }
        Txt(
            hint,
            Type.Small.copy(textAlign = TextAlign.Center),
            Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp, start = 16.dp, end = 16.dp),
        )
    }
}

/**
 * Fixed-length code entry with its own keypad, no system keyboard ("Pair: enter code").
 * [rows] are the keypad rows; a blank string leaves a gap. The code lives only in this state and is
 * cleared once submitted.
 */
@Composable
internal fun CodeEntry(
    title: String,
    subtitle: String,
    rows: List<List<String>>,
    actionLabel: String,
    onSubmit: (String) -> Unit,
    onCancel: () -> Unit,
    length: Int = 6,
    error: String? = null,
    busy: Boolean = false,
    waiting: Boolean = false,
    keySize: Dp = 68.dp,
) {
    var code by remember { mutableStateOf("") }
    var shownError by remember { mutableStateOf(error) }
    LaunchedEffect(error) { shownError = error }
    val ready = code.length == length && !busy && !waiting

    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp)) {
        Spacer(Modifier.height(28.dp))
        Txt(title, Type.Display)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (waiting) {
                Spinner(size = 14.dp)
                Spacer(Modifier.width(8.dp))
            }
            Txt(subtitle, Type.Body)
        }
        Spacer(Modifier.height(24.dp))
        Row(
            Modifier.fillMaxWidth().semantics { contentDescription = "Code: ${code.toList().joinToString(" ")}" },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (i in 0 until length) {
                val border = when {
                    shownError != null -> Tok.Fault
                    i == code.length && !waiting -> Tok.Dim
                    else -> Color.Transparent
                }
                Box(
                    Modifier.weight(1f).height(64.dp).clip(RoundedCornerShape(Radius.Key)).background(Tok.Panel)
                        .border(1.5.dp, border, RoundedCornerShape(Radius.Key)),
                    contentAlignment = Alignment.Center,
                ) { Txt(code.getOrNull(i)?.toString().orEmpty(), Type.Mono.copy(fontSize = 26.sp)) }
            }
        }
        shownError?.let { e ->
            Spacer(Modifier.height(12.dp))
            Txt(e, Type.Body.copy(color = Tok.Fault))
        }
        Spacer(Modifier.weight(1f))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { k ->
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            if (k.isNotBlank()) {
                                PhysicalKey(
                                    k,
                                    onPress = {
                                        if (code.length < length && !waiting && !busy) {
                                            code += k
                                            shownError = null
                                        }
                                    },
                                    modifier = Modifier.size(keySize),
                                    tone = Tone.Soft,
                                ) { Txt(k, Type.Mono.copy(fontSize = 20.sp)) }
                            }
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                TextAction("Cancel", onCancel, Modifier.weight(1f))
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    PhysicalKey("Delete", onPress = {
                        code = code.dropLast(1)
                        shownError = null
                    }, modifier = Modifier.size(keySize), repeat = true, tone = Tone.Soft) { Ico(Icon.Delete) }
                }
                PillButton(
                    actionLabel,
                    onClick = {
                        onSubmit(code)
                        code = ""
                    },
                    modifier = Modifier.weight(2f),
                    primary = true,
                    enabled = ready,
                    busy = busy,
                    height = keySize,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
