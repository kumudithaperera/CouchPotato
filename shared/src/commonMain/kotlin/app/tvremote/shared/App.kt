package app.tvremote.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tvremote.atv.Connection
import app.tvremote.atv.KeyValueStore
import app.tvremote.atv.Tv
import app.tvremote.atv.TvController
import app.tvremote.atv.browser.BrowserLink
import app.tvremote.lan.AcController
import app.tvremote.lan.PrinterController
import kotlinx.coroutines.flow.StateFlow

/** Finds TVs on the Wi-Fi while [start]ed. */
internal interface Discovery {
    val found: StateFlow<List<Tv>>

    /** True when iOS refused the search because Local Network access is off. */
    val localNetworkDenied: StateFlow<Boolean>
    fun start()
    fun stop()
}

/** All devices first; the TV entry holds the TV flow: choose a TV, pair with it, then the Remote, Browser and Notes tabs. */
@Composable
internal fun App(
    controller: TvController,
    discovery: Discovery,
    browser: BrowserLink,
    prefs: KeyValueStore,
    ac: AcController,
    printer: PrinterController,
    printInbox: PrintInbox,
    decodePreview: (ByteArray) -> ImageBitmap?,
    openSettings: () -> Unit,
    onStyle: (Appearance) -> Unit = {},
) {
    var appearance by remember { mutableStateOf(Appearance.from(prefs.get("appearance"))) }
    val notes = remember { NoteStore(prefs) }
    Tok.use(isDark(appearance))
    // Tells the phone, so the status bar and the keyboard match the chosen look.
    LaunchedEffect(appearance) { onStyle(appearance) }
    val ui by controller.state.collectAsState()
    val waitingDocument by printInbox.pending.collectAsState()
    val rejectedFile by printInbox.rejected.collectAsState()
    // The app always opens on All devices; null means that screen is showing.
    var device by remember { mutableStateOf<Device?>(null) }
    // A file shared to the app goes straight to printing it.
    LaunchedEffect(waitingDocument) { if (waitingDocument != null) device = Device.Printer }
    var picking by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf(Tab.Remote) }
    val pairing = ui.connection as? Connection.Pairing
    // The tab bar steps aside while the keyboard is up, so the field and the pad keep their room.
    // derivedStateOf: recompose when the keyboard opens or closes, not on every frame of its animation.
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    val keyboardOpen by remember(ime, density) { derivedStateOf { ime.getBottom(density) > 0 } }
    val toDevices = {
        picking = false
        device = null
    }

    Column(Modifier.fillMaxSize().background(Tok.Ground).windowInsetsPadding(WindowInsets.safeDrawing)) {
      Box(Modifier.weight(1f).fillMaxWidth()) {
        val tv = ui.tv
        when {
            device == null -> DeviceHome(
                ui, ac, printer,
                onTvKey = controller::key,
                appearance = appearance,
                onAppearance = { appearance = it; prefs.set("appearance", it.name) },
                onOpenTv = { device = Device.Tv },
                onOpenAc = { device = Device.Ac },
                onOpenPrinter = { device = Device.Printer },
            )
            device == Device.Ac -> AcFlow(ac, onBack = toDevices)
            device == Device.Printer -> PrinterFlow(printer, printInbox, decodePreview, onBack = toDevices)
            ui.tv == null || picking -> TvPickerScreen(
                discovery = discovery,
                current = ui.tv,
                isPaired = controller::isPaired,
                onPick = {
                    picking = false
                    controller.choose(it)
                },
                // With no TV yet, Back leaves the TV for All devices.
                onBack = if (ui.tv != null) ({ picking = false }) else toDevices,
                openSettings = openSettings,
            )
            pairing != null -> PairScreen(
                state = pairing,
                tvName = ui.tv?.name ?: "your TV",
                onSubmit = controller::submitCode,
                onCancel = controller::cancelPairing,
            )
            tab == Tab.Browser && tv != null -> BrowserScreen(
                tvName = tv.name,
                host = tv.host,
                link = browser,
                prefs = prefs,
                notes = notes,
                remoteConnected = ui.connection is Connection.Connected,
                onOpenOnTv = {
                    controller.launch(BROWSER_APP_LINK)
                    browser.openedOnTv()
                },
                onBack = { tab = Tab.Remote },
            )
            tab == Tab.Notes -> NotesScreen(notes)
            else -> RemoteScreen(
                ui, controller,
                onDevices = toDevices,
                onSwitchTv = { picking = true },
                onForget = {
                    tv?.let { browser.forget(it.host) }
                    controller.forgetTv()
                },
                openSettings = openSettings,
            )
        }
        rejectedFile?.let { name ->
            Confirm(
                title = "Can't print that file",
                body = "“$name” isn't a PDF or picture this app can open.",
                action = "OK",
                onConfirm = printInbox::dismissRejected,
                onDismiss = printInbox::dismissRejected,
            )
        }
      }
        if (device == Device.Tv && ui.tv != null && !picking && pairing == null && !keyboardOpen) TabBar(tab) { tab = it }
    }
}

/** What the app can control. */
internal enum class Device { Tv, Ac, Printer }

internal enum class Tab(val label: String) { Remote("Remote"), Browser("Browser"), Notes("Notes") }

/** Remote | Browser | Notes as plain words, the selected one in full ink, like the Android app. */
@Composable
private fun TabBar(selected: Tab, onSelect: (Tab) -> Unit) {
    Row(Modifier.fillMaxWidth().background(Tok.Ground).padding(horizontal = 20.dp)) {
        Tab.entries.forEach { t ->
            val on = t == selected
            Box(
                Modifier.weight(1f).heightIn(min = 64.dp).selectable(selected = on, role = Role.Tab, onClick = { onSelect(t) }),
                contentAlignment = Alignment.Center,
            ) {
                Txt(t.label, Type.Body.copy(color = if (on) Tok.Bone else Tok.Dim, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal))
            }
        }
    }
}
