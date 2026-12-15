package app.tvremote.phone.ui

import android.content.Context
import android.net.ConnectivityManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.tvremote.lan.AcController
import app.tvremote.lan.PrinterController
import app.tvremote.phone.R
import app.tvremote.phone.data.BrowserLink
import app.tvremote.phone.data.Connection
import app.tvremote.phone.data.PairingStage
import app.tvremote.phone.data.Prefs
import app.tvremote.phone.data.PrintInbox
import app.tvremote.phone.data.Tv
import app.tvremote.phone.data.TvController
import app.tvremote.phone.data.TvDiscovery
import app.tvremote.phone.data.WatchNotes
import java.net.Inet4Address

val HEX_KEYS = listOf(
    listOf("1", "2", "3", "A"),
    listOf("4", "5", "6", "B"),
    listOf("7", "8", "9", "C"),
    listOf("0", "D", "E", "F"),
)

@Composable
fun AppRoot(appearance: Appearance, onAppearance: (Appearance) -> Unit, controller: TvController, ac: AcController, printer: PrinterController, printInbox: PrintInbox, discovery: TvDiscovery, browser: BrowserLink, prefs: Prefs, notes: WatchNotes, onVoice: () -> Unit) {
    val ui by controller.state.collectAsState()
    val waitingDocument by printInbox.pending.collectAsState()
    val rejectedFile by printInbox.rejected.collectAsState()
    // The app always opens on All devices; null means that screen is showing.
    var device by rememberSaveable { mutableStateOf<Device?>(null) }
    var picking by rememberSaveable { mutableStateOf(false) }
    // A file shared to the app goes straight to printing it.
    LaunchedEffect(waitingDocument) { if (waitingDocument != null) device = Device.PRINTER }
    val pairing = ui.connection as? Connection.Pairing
    val toDevices = {
        picking = false
        device = null
    }

    Box(Modifier.fillMaxSize().background(Tok.Ground)) {
        when {
            device == null -> DeviceHome(
                ui, ac, printer, printInbox, controller::key, appearance, onAppearance,
                onOpenTv = { device = Device.TV },
                onOpenAc = { device = Device.AC },
                onOpenPrinter = { device = Device.PRINTER },
            )
            device == Device.AC -> AcFlow(ac, onBack = toDevices)
            device == Device.PRINTER -> PrinterFlow(printer, printInbox, onBack = toDevices)
            ui.tv == null || picking -> TvPickerScreen(
                discovery = discovery,
                current = ui.tv,
                isPaired = prefs::hasConnected,
                onPick = {
                    picking = false
                    controller.choose(it)
                },
                // With no TV yet, Back leaves the TV for All devices.
                onBack = if (ui.tv != null) ({ picking = false }) else toDevices,
            )
            pairing != null -> PairScreen(
                state = pairing,
                tvName = ui.tv?.name ?: "your TV",
                onSubmit = controller::submitCode,
                onCancel = controller::cancelPairing,
            )
            else -> RemoteScreen(
                ui = ui,
                controller = controller,
                onDevices = toDevices,
                onSwitchTv = { picking = true },
                onVoice = onVoice,
                browser = { onBack ->
                    BrowserScreen(
                        tv = ui.tv!!,
                        link = browser,
                        prefs = prefs,
                        notes = notes,
                        onOpenBrowserOnTv = { controller.launch("tvbrowser://home") },
                        tvKeysEnabled = ui.connection is Connection.Connected,
                        onBack = onBack,
                    )
                },
                notes = { NotesScreen(notes) },
            )
        }
        rejectedFile?.let { name ->
            AlertDialog(
                onDismissRequest = printInbox::dismissRejected,
                containerColor = Tok.Panel,
                title = { Text("Can't print that file", style = MaterialTheme.typography.headlineSmall, color = Tok.Bone) },
                text = { Text("“$name” isn't a PDF or picture this app can open.", style = MaterialTheme.typography.bodyMedium, color = Tok.Dim) },
                confirmButton = { PillButton("OK", printInbox::dismissRejected, primary = true, height = 48.dp) },
            )
        }
    }
}

/** "Pair: enter code" / "Pair: wrong code": a full screen with a hex keypad, no system keyboard. */
@Composable
private fun PairScreen(state: Connection.Pairing, tvName: String, onSubmit: (String) -> Unit, onCancel: () -> Unit) {
    BackHandler(onBack = onCancel)
    Box(Modifier.fillMaxSize().statusBarsPadding()) {
        CodeEntry(
            title = "Pair with\n$tvName",
            subtitle = if (state.stage == PairingStage.Starting) "Asking the TV for a code…" else "Type the 6-character code shown on your TV.",
            rows = HEX_KEYS,
            actionLabel = "Pair",
            onSubmit = onSubmit,
            onCancel = onCancel,
            error = state.error,
            busy = state.stage == PairingStage.Verifying,
            waiting = state.stage == PairingStage.Starting,
        )
    }
}

/** "Choose your TV". */
@Composable
fun TvPickerScreen(discovery: TvDiscovery, current: Tv?, isPaired: (String) -> Boolean, onPick: (Tv) -> Unit, onBack: (() -> Unit)?) {
    // Search only while this screen is visible and the app is in the foreground.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> discovery.start()
                Lifecycle.Event.ON_STOP -> discovery.stop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            discovery.stop()
        }
    }
    if (onBack != null) BackHandler(onBack = onBack)
    val found by discovery.found.collectAsState()
    val searching by discovery.searching.collectAsState()
    val context = LocalContext.current
    // Start from this phone's own network ("192.168.1."), so usually only the TV's last number is left to type.
    var ip by rememberSaveable { mutableStateOf(localPrefix(context)) }
    val canConnect = looksLikeHost(ip)

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        if (onBack != null) {
            Box(Modifier.padding(start = 12.dp, top = 8.dp)) { HeaderButton(R.drawable.ic_chevron_left, "Back", onBack) }
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = if (onBack != null) 4.dp else 28.dp),
        ) {
            item {
                Text("Choose your TV", style = MaterialTheme.typography.displaySmall, color = Tok.Bone)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Your phone and the Chromecast must be on the same Wi-Fi network.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Tok.Dim,
                )
                Spacer(Modifier.height(28.dp))
                Searching(
                    when {
                        found.isEmpty() -> "Looking for TVs…"
                        searching -> "Looking for TVs, ${found.size} found"
                        else -> "${found.size} found"
                    },
                    busy = searching,
                )
            }
            items(found, key = { it.host }) { tv ->
                ListRow(
                    tv.name,
                    sub = if (tv.host == current?.host) "${tv.host}, current TV" else tv.host,
                    value = if (isPaired(tv.host)) "Paired" else "New",
                ) { onPick(tv) }
            }
            item {
                NotInList(
                    "TV not in the list?",
                    listOf(
                        "Wake the TV with its own remote. A sleeping Chromecast may not answer.",
                        "Check both are on the same Wi-Fi. Guest networks often hide devices from each other.",
                        "Still missing? Type its address below.",
                    ),
                )
            }
        }
        AddressEntry(
            label = "TV's IP address",
            hint = "On the TV: Settings › Network & Internet › your Wi-Fi",
            value = ip,
            onChange = { ip = it.trim() },
            placeholder = "192.168.1.20",
            canConnect = canConnect,
            onConnect = { onPick(Tv(ip, ip)) },
        )
    }
}

private fun looksLikeHost(s: String) =
    s.isNotBlank() && s.length <= 253 && !s.endsWith('.') && s.all { it.isLetterOrDigit() || it in ".-:" }

/** "192.168.1." from this phone's IPv4 address on the active network, or "" when there isn't one. */
private fun localPrefix(context: Context): String {
    val cm = context.getSystemService(ConnectivityManager::class.java) ?: return ""
    val props = runCatching { cm.getLinkProperties(cm.activeNetwork) }.getOrNull() ?: return ""
    val v4 = props.linkAddresses.map { it.address }.firstOrNull { it is Inet4Address && !it.isLoopbackAddress } ?: return ""
    return v4.hostAddress?.substringBeforeLast('.', "")?.takeIf { it.isNotEmpty() }?.plus(".") ?: ""
}
