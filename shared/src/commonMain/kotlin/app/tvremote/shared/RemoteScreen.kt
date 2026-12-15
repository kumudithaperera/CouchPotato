package app.tvremote.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tvremote.atv.Connection
import app.tvremote.atv.Keys
import app.tvremote.atv.TvController
import app.tvremote.atv.UiState

private val KEY_GAP = 16.dp

/** The Remote tab, with the keys this iPhone version supports. */
@Composable
internal fun RemoteScreen(
    ui: UiState,
    controller: TvController,
    onDevices: () -> Unit,
    onSwitchTv: () -> Unit,
    onForget: () -> Unit,
    openSettings: () -> Unit,
) {
    val connected = ui.connection is Connection.Connected
    val offline = ui.connection is Connection.Failed || ui.connection == Connection.Idle
    val tvName = ui.tv?.name ?: "TV"
    var menuOpen by remember { mutableStateOf(false) }
    var forgetting by remember { mutableStateOf(false) }
    val key: (Int) -> Unit = controller::key

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            RemoteHeader(tvName, statusLine(ui), offline, connected, onDevices, onSwitchTv, onPower = { key(Keys.POWER) }) { menuOpen = true }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val width = maxWidth - 40.dp
                val pad = minOf(320.dp, width)
                // Three round keys, the rocker and their gaps; narrower phones shrink the keys.
                val round = minOf(72.dp, (width - KEY_GAP * 3) / 3.92f)
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (offline) {
                        OfflineCard(ui, controller, onSwitchTv, openSettings)
                        Spacer(Modifier.height(32.dp))
                        DPad(key, enabled = false, diameter = pad, outline = true)
                        return@Column
                    }
                    DPad(key, enabled = connected, diameter = pad)
                    Spacer(Modifier.height(24.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(KEY_GAP)) {
                        val size = Modifier.size(round)
                        Column(verticalArrangement = Arrangement.spacedBy(KEY_GAP)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(KEY_GAP)) {
                                IconKey(Icon.ArrowLeft, "Back", { key(Keys.BACK) }, Modifier.width(round * 2 + KEY_GAP).height(round), enabled = connected)
                                IconKey(Icon.House, "Home", { key(Keys.HOME) }, size, enabled = connected)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(KEY_GAP)) {
                                IconKey(Icon.Rewind, "Rewind", { key(Keys.MEDIA_REWIND) }, size, repeat = true, enabled = connected)
                                IconKey(Icon.Play, "Play or pause", { key(Keys.MEDIA_PLAY_PAUSE) }, size, enabled = connected, tone = Tone.Primary)
                                IconKey(Icon.FastForward, "Fast forward", { key(Keys.MEDIA_FAST_FORWARD) }, size, repeat = true, enabled = connected)
                            }
                        }
                        VolumeRocker(key, enabled = connected, modifier = Modifier.width(round * 0.92f).height(round * 2 + KEY_GAP))
                    }
                    if (connected && ui.volumeControl == false) VolumeNote()
                }
            }
        }
        if (menuOpen) {
            Menu(
                onDismiss = { menuOpen = false },
                items = listOf(
                    MenuItem("Switch TV", value = tvName, chevron = true, onClick = onSwitchTv),
                    MenuItem("Pair again", chevron = true, onClick = controller::repair),
                    MenuItem("Forget this TV", danger = true) { forgetting = true },
                ),
            )
        }
        if (forgetting) {
            Confirm(
                title = "Forget $tvName?",
                body = "You'll need the pairing code from the TV to use it again.",
                action = "Forget",
                onConfirm = {
                    forgetting = false
                    onForget()
                },
                onDismiss = { forgetting = false },
            )
        }
    }
}

internal fun statusLine(ui: UiState): String = when (ui.connection) {
    Connection.Connected -> when {
        ui.poweredOn == false -> "Connected · TV is off"
        else -> ui.model?.let { "Connected · $it" } ?: "Connected"
    }
    Connection.Connecting -> "Connecting…"
    is Connection.Pairing -> "Pairing…"
    else -> "Not connected"
}

/** The Remote tab's header: back to All devices, the TV name opens the TV list, then the menu and Power. */
@Composable
private fun RemoteHeader(
    tvName: String,
    status: String,
    fault: Boolean,
    connected: Boolean,
    onDevices: () -> Unit,
    onSwitchTv: () -> Unit,
    onPower: () -> Unit,
    onMenu: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        HeaderButton(Icon.ChevronLeft, "All devices", onDevices)
        Column(
            Modifier.weight(1f).clip(RoundedCornerShape(Radius.Medium))
                .clickable(role = Role.Button, onClickLabel = "Switch TV", onClick = onSwitchTv)
                .semantics(mergeDescendants = true) { contentDescription = "$tvName, $status. Switch TV" }
                .padding(horizontal = 4.dp, vertical = 4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt(tvName, Type.Title, Modifier.weight(1f, fill = false), maxLines = 1)
                Spacer(Modifier.width(6.dp))
                Ico(Icon.ChevronDown, tint = Tok.Dim, size = 16.dp)
            }
            Txt(status, Type.Small.copy(color = if (fault) Tok.Fault else Tok.Dim), maxLines = 2)
        }
        HeaderButton(Icon.More, "More options", onMenu)
        if (connected) HeaderButton(Icon.Power, "Power", onPower)
    }
}

/** What went wrong, the one action that fixes it, and a way to pick another TV. Nothing while it's fine. */
@Composable
private fun OfflineCard(ui: UiState, controller: TvController, onSwitchTv: () -> Unit, openSettings: () -> Unit) {
    val name = ui.tv?.name ?: "the TV"
    when (val c = ui.connection) {
        is Connection.Failed -> if (c.localNetworkDenied) {
            LocalNetworkCard(openSettings)
        } else {
            Problem(if (c.needsRepair) "Pair with $name again" else "Can't reach $name", c.message) {
                if (c.needsRepair) {
                    PillButton("Pair again", controller::repair, Modifier.weight(1f), primary = true, height = 52.dp)
                } else {
                    PillButton("Retry now", controller::connect, Modifier.weight(1f), primary = true, height = 52.dp)
                }
                PillButton("Choose a TV", onSwitchTv, Modifier.weight(1f), height = 52.dp)
            }
        }
        Connection.Idle -> Problem("Not connected", "The remote isn't connected to $name.") {
            PillButton("Connect", controller::connect, Modifier.weight(1f), primary = true, height = 52.dp)
            PillButton("Choose a TV", onSwitchTv, Modifier.weight(1f), height = 52.dp)
        }
        else -> Unit
    }
}

/** Shown when the Chromecast says it won't pass volume on to the TV, so dead volume keys aren't a mystery. */
@Composable
private fun VolumeNote() {
    Txt(
        "Volume isn't reaching your TV: HDMI-CEC volume control is switched off on this Chromecast.",
        Type.Small.copy(textAlign = TextAlign.Center),
        Modifier.fillMaxWidth().padding(top = 16.dp),
    )
}

/** A scrim that closes on tap, with [content] on top. */
@Composable
internal fun Overlay(onDismiss: () -> Unit, alignment: Alignment, content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f))
            .clickable(onClickLabel = "Close", onClick = onDismiss)
            .padding(16.dp),
        contentAlignment = alignment,
    ) {
        // Taps inside the panel must not reach the scrim.
        Box(Modifier.pointerInput(Unit) { detectTapGestures {} }) { content() }
    }
}

@Composable
internal fun Confirm(title: String, body: String, action: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    Overlay(onDismiss, Alignment.Center) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.Large)).background(Tok.Panel).padding(24.dp)) {
            Txt(title, Type.Headline)
            Spacer(Modifier.height(8.dp))
            Txt(body, Type.Body)
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                TextAction("Cancel", onDismiss)
                PillButton(action, onConfirm, primary = true, height = 48.dp)
            }
        }
    }
}
