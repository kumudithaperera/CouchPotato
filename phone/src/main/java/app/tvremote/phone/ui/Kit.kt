package app.tvremote.phone.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.lerp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.LocalContentColor
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tvremote.phone.R
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A Lucide icon from res/drawable, in the colour of what it sits on unless [tint] says otherwise. */
@Composable
fun Ico(@DrawableRes res: Int, tint: Color = LocalContentColor.current, size: Dp = 22.dp, description: String? = null) {
    Icon(painterResource(res), contentDescription = description, tint = tint, modifier = Modifier.size(size))
}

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
    return semantics {
        role = Role.Button
        contentDescription = description
        if (enabled) onClick { fire(); true }
    }.pointerInput(enabled, repeat) {
        if (!enabled) return@pointerInput
        detectTapGestures(onPress = {
            pressedChange(true)
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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

/** How a key or button is filled: [Shape] for the remote's own keys, [Soft] for quiet ones, [Primary] for the main action. */
enum class Tone { Shape, Soft, Primary }

/**
 * A remote key: round when it is as wide as it is tall, a pill otherwise. See [remoteKeyInput] for how it fires.
 * [content] inherits the colour that reads on the fill.
 */
@Composable
fun PhysicalKey(
    description: String,
    onPress: () -> Unit,
    modifier: Modifier = Modifier,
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
        CompositionLocalProvider(LocalContentColor provides on) { content() }
    }
}

/**
 * Volume up, mute and volume down on one pill, like the rocker on a physical remote.
 * Vertical beside the round keys (up on top), horizontal in the video panel (down on the left).
 */
@Composable
fun VolumeRocker(onKey: (Int) -> Unit, enabled: Boolean, modifier: Modifier = Modifier, vertical: Boolean = true) {
    val down = Triple("−", "Volume down", app.tvremote.phone.atv.Keys.VOLUME_DOWN)
    val mute = Triple("VOL", "Mute", app.tvremote.phone.atv.Keys.MUTE)
    val up = Triple("+", "Volume up", app.tvremote.phone.atv.Keys.VOLUME_UP)

    @Composable
    fun Segment(spec: Triple<String, String, Int>, segment: Modifier) {
        var pressed by remember { mutableStateOf(false) }
        val isMute = spec === mute
        Box(
            segment
                .clip(RoundedCornerShape(Radius.Key))
                .background(if (pressed) lerp(Tok.Shape, Tok.OnShape, 0.18f) else Color.Transparent)
                .remoteKeyInput(spec.second, enabled, repeat = !isMute, onPress = { onKey(spec.third) }) { pressed = it },
            contentAlignment = Alignment.Center,
        ) {
            // The legends are drawn for the eye; [remoteKeyInput] names the key for screen readers.
            Text(
                spec.first,
                fontSize = if (isMute) 11.sp else 28.sp,
                fontWeight = if (isMute) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isMute) Tok.ShapeDim else Tok.OnShape,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }

    val pill = modifier.alpha(if (enabled) 1f else 0.4f).clip(RoundedCornerShape(Radius.Key)).background(Tok.Shape)
    if (vertical) {
        Column(pill, horizontalAlignment = Alignment.CenterHorizontally) {
            Segment(up, Modifier.weight(1f).fillMaxWidth())
            Segment(mute, Modifier.height(44.dp).fillMaxWidth())
            Segment(down, Modifier.weight(1f).fillMaxWidth())
        }
    } else {
        Row(pill, verticalAlignment = Alignment.CenterVertically) {
            Segment(down, Modifier.weight(1f).fillMaxHeight())
            Segment(mute, Modifier.weight(1f).fillMaxHeight())
            Segment(up, Modifier.weight(1f).fillMaxHeight())
        }
    }
}

/** Icon-only key, the most common case. */
@Composable
fun IconKey(
    @DrawableRes icon: Int,
    description: String,
    onPress: () -> Unit,
    modifier: Modifier = Modifier,
    repeat: Boolean = false,
    enabled: Boolean = true,
    iconSize: Dp = 26.dp,
    tone: Tone = Tone.Shape,
) = PhysicalKey(description, onPress, modifier, repeat, enabled, tone) { Ico(icon, size = iconSize) }

/** A round icon button that acts on release: the display light, a copies stepper. */
@Composable
fun CircleButton(
    @DrawableRes icon: Int,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    size: Dp = 48.dp,
) {
    Box(
        modifier.size(size).alpha(if (enabled) 1f else 0.4f).clip(CircleShape)
            .background(if (primary) Tok.Primary else quietFill())
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Ico(icon, tint = if (primary) Tok.OnPrimary else Tok.Bone) }
}

/** A pill button that acts on release (dialog and form actions, not remote keys). */
@Composable
fun PillButton(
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
        if (busy) {
            CircularProgressIndicator(Modifier.size(20.dp), color = fg, strokeWidth = 2.dp)
        } else {
            Text(text, style = MaterialTheme.typography.labelLarge, color = fg, textAlign = TextAlign.Center)
        }
    }
}

/** Plain text action, for Cancel and similar. */
@Composable
fun TextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Tok.Dim) {
    Box(
        modifier
            .height(56.dp)
            .clip(RoundedCornerShape(Radius.Key))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.labelLarge, color = color) }
}

/**
 * Screen header: back, title and bare actions, with an optional status line centred underneath.
 * [fault] turns the status red.
 */
@Composable
fun Header(
    title: String,
    status: String? = null,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    fault: Boolean = false,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = if (onBack != null) 12.dp else 28.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) HeaderButton(R.drawable.ic_chevron_left, "Back", onBack)
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                color = Tok.Bone,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = if (onBack != null) 4.dp else 0.dp),
            )
            trailing()
        }
        if (status != null) {
            Text(
                status,
                style = MaterialTheme.typography.bodyLarge,
                color = if (fault) Tok.Fault else Tok.Dim,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp).padding(bottom = 8.dp),
            )
        }
    }
}

/** A 48dp icon button for header actions. */
@Composable
fun HeaderButton(@DrawableRes icon: Int, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = description, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Ico(icon, size = 24.dp) }
}

/**
 * One row of a list: a label, an optional second line, a value on the right and a chevron when it leads somewhere.
 * A hairline separates it from the next row unless [divider] is false.
 */
@Composable
fun ListRow(
    label: String,
    modifier: Modifier = Modifier,
    sub: String? = null,
    value: String? = null,
    chevron: Boolean = true,
    danger: Boolean = false,
    enabled: Boolean = true,
    divider: Boolean = true,
    role: Role = Role.Button,
    onClick: (() -> Unit)? = null,
) {
    Column(
        modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(enabled = enabled, role = role, onClick = onClick) else Modifier),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 8.dp).alpha(if (enabled) 1f else 0.4f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.titleMedium, color = if (danger) Tok.Fault else Tok.Bone)
                if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = Tok.Dim)
            }
            if (value != null) {
                Spacer(Modifier.width(12.dp))
                Text(value, style = MaterialTheme.typography.bodyLarge, color = Tok.Dim)
            }
            if (chevron) {
                Spacer(Modifier.width(10.dp))
                Ico(R.drawable.ic_chevron_right, tint = Tok.Dim, size = 18.dp)
            }
        }
        if (divider) Hairline()
    }
}

@Composable
fun Hairline(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(Tok.Seam))

/**
 * A menu row. [value] shows the setting's state on the right; [keepOpen] leaves the menu up so the new state can be
 * seen; [chevron] marks a row that opens something.
 */
data class MenuItem(
    val label: String,
    val danger: Boolean = false,
    val selected: Boolean = false,
    val value: String? = null,
    val enabled: Boolean = true,
    val keepOpen: Boolean = false,
    val chevron: Boolean = false,
    val onClick: () -> Unit,
)

private val LocalOnSheet = compositionLocalOf { false }

/** The fill of quiet buttons and fields. A shade up on a sheet, which is itself [Tok.Panel]. */
@Composable
fun quietFill(): Color = if (LocalOnSheet.current) Tok.Seam else Tok.Panel

/** A sheet from the bottom, for menus and short forms. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Tok.Panel,
        contentColor = Tok.Bone,
        scrimColor = Tok.Ground.copy(alpha = 0.6f),
    ) {
        CompositionLocalProvider(LocalOnSheet provides true) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().navigationBarsPadding()
                    .padding(horizontal = 28.dp).padding(bottom = 16.dp),
                content = content,
            )
        }
    }
}

/** A menu: a sheet with plain rows; destructive rows in the fault colour. */
@Composable
fun PanelMenu(expanded: Boolean, onDismiss: () -> Unit, items: List<MenuItem>, title: String? = null) {
    if (!expanded) return
    Sheet(onDismiss) {
        if (title != null) Text(title, style = MaterialTheme.typography.headlineSmall, color = Tok.Bone, modifier = Modifier.padding(bottom = 8.dp))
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
 * A single-choice row (Arrows / Swipe, Mode, Colour). Each option is its own pill, or a circle when the row is as
 * tall as a cell is wide; the selected one is filled. At large text sizes the options wrap into two columns.
 */
@Composable
fun Segmented(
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
                        Text(
                            label,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (on) Tok.OnPrimary else Tok.Bone,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 4.dp),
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

/** The tab bar: plain words, the selected one in full ink. */
@Composable
fun BottomNav(tabs: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().background(Tok.Ground).navigationBarsPadding().padding(horizontal = 20.dp)) {
        tabs.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier.weight(1f).heightIn(min = 64.dp).selectable(selected = on, role = Role.Tab, onClick = { onSelect(i) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal),
                    color = if (on) Tok.Bone else Tok.Dim,
                )
            }
        }
    }
}

/** A problem that blocks the screen: what happened in red, what to do, and the actions side by side. */
@Composable
fun Problem(title: String, body: String, modifier: Modifier = Modifier, actions: (@Composable RowScope.() -> Unit)? = null) {
    Column(modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.headlineSmall, color = Tok.Fault, textAlign = TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        Text(body, style = MaterialTheme.typography.bodyLarge, color = Tok.Dim, textAlign = TextAlign.Center)
        if (actions != null) {
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), content = actions)
        }
    }
}

/** A quiet card for something that happened and needs no action here. */
@Composable
fun Notice(title: String, body: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.Medium)).background(Tok.Panel).padding(20.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = Tok.Bone)
        Spacer(Modifier.height(6.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = Tok.Dim)
    }
}

/** A small label above a group. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = Tok.Dim, modifier = modifier)
}

/**
 * A touch surface that leaves a dotted trail behind the finger.
 * It only watches; the gesture handling goes in [gestures].
 */
@Composable
fun TrailPad(
    hint: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    gestures: Modifier = Modifier,
    fill: Color = Tok.Panel,
) {
    val trail = remember { mutableStateListOf<Offset>() }
    var lifted by remember { mutableIntStateOf(0) }
    LaunchedEffect(lifted) {
        if (lifted > 0) {
            delay(450)
            trail.clear()
        }
    }
    Box(
        modifier
            .clip(RoundedCornerShape(Radius.Large))
            .background(fill)
            .alpha(if (enabled) 1f else 0.5f)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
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
                    style = Stroke(
                        width = 3.dp.toPx(), cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(1.dp.toPx(), 11.dp.toPx())),
                    ),
                )
            }
            trail.lastOrNull()?.let { drawCircle(Tok.Primary, radius = 20.dp.toPx(), center = it) }
        }
        Text(
            hint,
            style = MaterialTheme.typography.bodySmall,
            color = Tok.Dim,
            textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp, start = 16.dp, end = 16.dp),
        )
    }
}

/**
 * Fixed-length code entry with its own keypad (the "Pair: enter code" design).
 * [rows] are the keypad rows; a blank string leaves a gap.
 */
@Composable
fun CodeEntry(
    title: String,
    subtitle: String,
    rows: List<List<String>>,
    actionLabel: String,
    onSubmit: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    length: Int = 6,
    error: String? = null,
    busy: Boolean = false,
    waiting: Boolean = false,
    keySize: Dp = 68.dp,
) {
    var code by remember { mutableStateOf("") }
    var shownError by remember { mutableStateOf(error) }
    LaunchedEffect(error) { shownError = error }
    val haptic = LocalHapticFeedback.current
    val ready = code.length == length && !busy && !waiting

    Column(modifier.fillMaxSize().padding(horizontal = 28.dp)) {
        Spacer(Modifier.height(28.dp))
        Text(title, style = MaterialTheme.typography.displaySmall, color = Tok.Bone)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (waiting) {
                CircularProgressIndicator(Modifier.size(14.dp), color = Tok.Primary, strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
            }
            Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = Tok.Dim)
        }
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (i in 0 until length) {
                val ch = code.getOrNull(i)?.toString().orEmpty()
                val border = when {
                    shownError != null -> Tok.Fault
                    i == code.length && !waiting -> Tok.Dim
                    else -> Color.Transparent
                }
                Box(
                    Modifier.weight(1f).height(64.dp).clip(RoundedCornerShape(Radius.Key)).background(Tok.Panel)
                        .border(1.5.dp, border, RoundedCornerShape(Radius.Key)),
                    contentAlignment = Alignment.Center,
                ) { Text(ch, fontFamily = Mono, fontSize = 26.sp, color = Tok.Bone) }
            }
        }
        if (shownError != null) {
            Spacer(Modifier.height(12.dp))
            Text(shownError!!, style = MaterialTheme.typography.bodyMedium, color = Tok.Fault)
        }
        Spacer(Modifier.weight(1f))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { k ->
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            if (k.isNotBlank()) {
                                PhysicalKey(
                                    k, onPress = {
                                        if (code.length < length && !waiting && !busy) {
                                            code += k
                                            shownError = null
                                        }
                                    },
                                    modifier = Modifier.size(keySize), tone = Tone.Soft,
                                ) { Text(k, fontFamily = Mono, fontSize = 20.sp) }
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
                    }, modifier = Modifier.size(keySize), repeat = true, tone = Tone.Soft) { Ico(R.drawable.ic_delete) }
                }
                PillButton(
                    actionLabel,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSubmit(code)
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
        Spacer(Modifier.navigationBarsPadding())
    }
}

/** A text field: a filled pill, outlined while focused. */
@Composable
fun Modifier.fieldBox(focused: Boolean, error: Boolean = false): Modifier =
    clip(RoundedCornerShape(Radius.Key)).background(quietFill())
        .border(1.5.dp, if (error) Tok.Fault else if (focused) Tok.Dim else Color.Transparent, RoundedCornerShape(Radius.Key))
