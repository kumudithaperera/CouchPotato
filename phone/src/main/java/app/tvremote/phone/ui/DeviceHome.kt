package app.tvremote.phone.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tvremote.lan.AcChoices
import app.tvremote.lan.AcController
import app.tvremote.lan.AcStatus
import app.tvremote.lan.PrinterChoices
import app.tvremote.lan.PrinterConn
import app.tvremote.lan.PrinterController
import app.tvremote.phone.R
import app.tvremote.phone.atv.Keys
import app.tvremote.phone.data.Connection
import app.tvremote.phone.data.PrintInbox
import app.tvremote.phone.data.UiState

/** What the app can control. */
enum class Device { TV, AC, PRINTER }

/**
 * "All devices": the first screen. Each device that is set up shows its state and the few things worth doing
 * without opening it. With nothing set up it asks what to control.
 */
@Composable
fun DeviceHome(
    ui: UiState,
    ac: AcController,
    printer: PrinterController,
    inbox: PrintInbox,
    onTvKey: (Int) -> Unit,
    appearance: Appearance,
    onAppearance: (Appearance) -> Unit,
    onOpenTv: () -> Unit,
    onOpenAc: () -> Unit,
    onOpenPrinter: () -> Unit,
) {
    // The AC's temperature and the printer's state are only asked for while something shows them.
    DisposableEffect(ac, printer) {
        ac.setVisible(true)
        printer.setVisible(true)
        onDispose {
            ac.setVisible(false)
            printer.setVisible(false)
        }
    }
    val acUi by ac.ui.collectAsState()
    val printerUi by printer.ui.collectAsState()
    val pick = rememberFilePicker(inbox)
    var choosing by rememberSaveable { mutableStateOf(false) }
    if (choosing) AppearanceSheet(appearance, onAppearance) { choosing = false }
    val tv = ui.tv
    val nothing = tv == null && acUi.host == null && printerUi.host == null

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 28.dp).padding(top = 28.dp)) {
            Text(if (nothing) "What do you want to control?" else "All devices", style = MaterialTheme.typography.displaySmall, color = Tok.Bone)
            Spacer(Modifier.height(8.dp))
            Text("Your phone and each device must be on the same Wi-Fi.", style = MaterialTheme.typography.bodyLarge, color = Tok.Dim)
            Spacer(Modifier.height(24.dp))

            if (nothing) {
                ListRow("TV", sub = "Chromecast with Google TV", onClick = onOpenTv)
                ListRow("Air conditioner", sub = "A Midea you use with MSmartHome", onClick = onOpenAc)
                ListRow("Printer", sub = "A Wi-Fi printer", onClick = onOpenPrinter)
            } else {
                val connected = ui.connection is Connection.Connected
                if (tv != null) {
                    Section(tv.name, statusLine(ui), ui.connection is Connection.Failed, onOpenTv) {
                        IconKey(R.drawable.ic_power, "TV power", { onTvKey(Keys.POWER) }, QUICK, enabled = connected, tone = Tone.Soft, iconSize = 22.dp)
                        IconKey(R.drawable.ic_play, "Play or pause the TV", { onTvKey(Keys.MEDIA_PLAY_PAUSE) }, QUICK, enabled = connected, tone = Tone.Soft, iconSize = 22.dp)
                        IconKey(R.drawable.ic_volume_1, "TV volume down", { onTvKey(Keys.VOLUME_DOWN) }, QUICK, repeat = true, enabled = connected, tone = Tone.Soft, iconSize = 22.dp)
                        IconKey(R.drawable.ic_volume_2, "TV volume up", { onTvKey(Keys.VOLUME_UP) }, QUICK, repeat = true, enabled = connected, tone = Tone.Soft, iconSize = 22.dp)
                        PillButton("Remote", onOpenTv, Modifier.weight(1f))
                    }
                } else {
                    Section("TV", "Chromecast with Google TV", false, onOpenTv) { PillButton("Set up", onOpenTv, Modifier.weight(1f)) }
                }

                if (acUi.host != null) {
                    val state = acUi.state
                    val online = acUi.status == AcStatus.Online && state != null
                    val steps = online && AcChoices.usesTarget(state!!.mode)
                    Section(
                        "Air conditioner",
                        AcChoices.status(acUi),
                        acUi.status == AcStatus.Unreachable || acUi.status == AcStatus.KeyRejected,
                        onOpenAc,
                        reading = state?.takeIf { steps }?.let { "${AcChoices.degrees(it.target)}°" },
                    ) {
                        IconKey(R.drawable.ic_power, "AC power", { ac.change { it.copy(power = !it.power) } }, QUICK, enabled = online, tone = Tone.Soft, iconSize = 22.dp)
                        IconKey(R.drawable.ic_minus, "Lower AC temperature", { ac.change { it.copy(target = AcChoices.step(it.target, -1)) } }, QUICK, enabled = steps, tone = Tone.Soft, iconSize = 22.dp)
                        IconKey(R.drawable.ic_plus, "Raise AC temperature", { ac.change { it.copy(target = AcChoices.step(it.target, 1)) } }, QUICK, enabled = steps, tone = Tone.Soft, iconSize = 22.dp)
                        PillButton("Open", onOpenAc, Modifier.weight(1f))
                    }
                } else {
                    Section("Air conditioner", "Midea", false, onOpenAc) { PillButton("Set up", onOpenAc, Modifier.weight(1f)) }
                }

                if (printerUi.host != null) {
                    Section("Printer", PrinterChoices.status(printerUi), printerUi.conn == PrinterConn.Unreachable, onOpenPrinter) {
                        PillButton("Print a file", { pick(PHOTOS + PDFS) }, Modifier.weight(1f), primary = true)
                        PillButton("Open", onOpenPrinter, Modifier.weight(1f))
                    }
                } else {
                    Section("Printer", "Wi-Fi printer", false, onOpenPrinter) { PillButton("Set up", onOpenPrinter, Modifier.weight(1f)) }
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 28.dp).padding(bottom = 20.dp)) {
            ListRow("Appearance", value = appearance.name) { choosing = true }
            Spacer(Modifier.height(16.dp))
            Text("The app talks to each device over this Wi-Fi only.", style = MaterialTheme.typography.bodySmall, color = Tok.Dim)
        }
    }
}

private val QUICK = Modifier.size(56.dp)

/** One device on the home screen: a tappable name and status, an optional big reading, and its quick controls. */
@Composable
private fun Section(
    name: String,
    status: String,
    fault: Boolean,
    onOpen: () -> Unit,
    reading: String? = null,
    controls: @Composable RowScope.() -> Unit,
) {
    Hairline()
    Column(Modifier.padding(top = 20.dp, bottom = 24.dp)) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Open $name", onClick = onOpen),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.headlineSmall.copy(fontSize = 20.sp), color = Tok.Bone, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(status, style = MaterialTheme.typography.bodyLarge, color = if (fault) Tok.Fault else Tok.Dim)
            }
            if (reading != null) {
                Text(reading, style = TextStyle(fontFamily = Inter, fontSize = 48.sp, fontWeight = FontWeight.Medium, letterSpacing = (-2).sp), color = Tok.Bone)
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically, content = controls)
    }
}

/** Pick light, dark, or follow the phone. */
@Composable
private fun AppearanceSheet(current: Appearance, onPick: (Appearance) -> Unit, onDismiss: () -> Unit) {
    Sheet(onDismiss) {
        Text("Appearance", style = MaterialTheme.typography.headlineSmall, color = Tok.Bone)
        Spacer(Modifier.height(6.dp))
        Text("System follows your phone's light or dark setting.", style = MaterialTheme.typography.bodySmall, color = Tok.Dim)
        Spacer(Modifier.height(20.dp))
        val all = Appearance.entries.toList()
        Segmented(all.map { it.name }, all.indexOf(current), { onPick(all[it]) })
        Spacer(Modifier.height(12.dp))
    }
}
