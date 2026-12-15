package app.tvremote.phone.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tvremote.phone.R
import app.tvremote.phone.atv.Keys
import app.tvremote.phone.data.Connection
import app.tvremote.phone.data.Shortcut
import app.tvremote.phone.data.TvController
import app.tvremote.phone.data.UiState

private enum class Tab(val label: String) {
    REMOTE("Remote"),
    BROWSER("Browser"),
    NOTES("Notes"),
}

/**
 * The phone remote: the Remote tab, the TV browser's trackpad and the watch notes, with the apps page behind the
 * Remote tab's "All apps" button. The last two tabs bring their own header; [browser] gets a way back to Remote.
 */
@Composable
fun RemoteScreen(
    ui: UiState,
    controller: TvController,
    onDevices: () -> Unit,
    onSwitchTv: () -> Unit,
    onVoice: () -> Unit,
    browser: @Composable (onBack: () -> Unit) -> Unit,
    notes: @Composable () -> Unit,
) {
    var tabName by rememberSaveable { mutableStateOf(Tab.REMOTE.name) }
    val tab = Tab.entries.firstOrNull { it.name == tabName } ?: Tab.REMOTE
    var apps by rememberSaveable { mutableStateOf(false) }
    fun go(t: Tab) {
        tabName = t.name
        apps = false
    }
    var menuOpen by remember { mutableStateOf(false) }
    var forgetting by remember { mutableStateOf(false) }
    var editingApps by rememberSaveable { mutableStateOf(false) }
    val tvName = ui.tv?.name ?: "TV"
    val connected = ui.connection is Connection.Connected
    // The tab bar steps aside for the keyboard, so a tab's content gets the whole space above it.
    val keyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    LaunchedEffect(apps) { if (!apps) editingApps = false }
    // Back steps out one level at a time: editing, the apps page, another tab, then to All devices.
    BackHandler {
        when {
            editingApps -> editingApps = false
            apps -> apps = false
            tab != Tab.REMOTE -> go(Tab.REMOTE)
            else -> onDevices()
        }
    }

    Column(Modifier.fillMaxSize().background(Tok.Ground).statusBarsPadding()) {
        when {
            apps -> Header("Apps", if (connected) "Opens on $tvName" else statusLine(ui), onBack = { apps = false }) {
                TextAction(if (editingApps) "Done" else "Edit", { editingApps = !editingApps }, color = Tok.Bone)
            }
            tab == Tab.REMOTE -> RemoteHeader(
                tvName = tvName,
                status = statusLine(ui),
                fault = ui.connection is Connection.Failed || ui.connection == Connection.Idle,
                connected = connected,
                onDevices = onDevices,
                onSwitchTv = onSwitchTv,
                onPower = { controller.key(Keys.POWER) },
                onMenu = { menuOpen = true },
            )
        }
        // The tab bar already keeps clear of the system navigation bar; content must not leave room for it again.
        val content = if (keyboardOpen) Modifier else Modifier.consumeWindowInsets(WindowInsets.navigationBars)
        Box(Modifier.weight(1f).fillMaxWidth().then(content)) {
            when {
                apps -> AppsTab(ui, controller, editing = editingApps)
                tab == Tab.REMOTE -> RemoteTab(ui, controller, onVoice = onVoice, onSwitchTv = onSwitchTv, onAllApps = { apps = true })
                tab == Tab.BROWSER -> browser { go(Tab.REMOTE) }
                else -> notes()
            }
        }
        if (!keyboardOpen) BottomNav(Tab.entries.map { it.label }, tab.ordinal) { go(Tab.entries[it]) }
    }

    PanelMenu(
        expanded = menuOpen,
        onDismiss = { menuOpen = false },
        items = listOfNotNull(
            if (connected) MenuItem("TV settings", chevron = true) { controller.key(Keys.SETTINGS) } else null,
            MenuItem("Switch TV", value = tvName, chevron = true, onClick = onSwitchTv),
            MenuItem("Pair again", chevron = true, onClick = controller::repair),
            MenuItem("Forget this TV", danger = true) { forgetting = true },
        ),
    )

    if (forgetting) {
        AlertDialog(
            onDismissRequest = { forgetting = false },
            containerColor = Tok.Panel,
            title = { Text("Forget $tvName?", style = MaterialTheme.typography.headlineSmall, color = Tok.Bone) },
            text = { Text("You'll need the pairing code from the TV to use it again. Your apps and notes stay.", style = MaterialTheme.typography.bodyMedium, color = Tok.Dim) },
            confirmButton = { PillButton("Forget", { forgetting = false; controller.forgetTv() }, primary = true, height = 48.dp) },
            dismissButton = { TextAction("Cancel", { forgetting = false }) },
        )
    }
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
        HeaderButton(R.drawable.ic_chevron_left, "All devices", onDevices)
        Column(
            Modifier.weight(1f).clip(RoundedCornerShape(Radius.Medium))
                .clickable(role = Role.Button, onClickLabel = "Switch TV", onClick = onSwitchTv)
                .padding(horizontal = 4.dp, vertical = 4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tvName, style = MaterialTheme.typography.titleLarge, color = Tok.Bone, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Spacer(Modifier.width(6.dp))
                Ico(R.drawable.ic_chevron_down, tint = Tok.Dim, size = 16.dp)
            }
            Text(status, style = MaterialTheme.typography.bodySmall, color = if (fault) Tok.Fault else Tok.Dim, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        HeaderButton(R.drawable.ic_ellipsis_vertical, "More options", onMenu)
        if (connected) HeaderButton(R.drawable.ic_power, "Power", onPower)
    }
}

// ---- Remote tab ----

private val KEY_GAP = 16.dp

@Composable
private fun RemoteTab(ui: UiState, controller: TvController, onVoice: () -> Unit, onSwitchTv: () -> Unit, onAllApps: () -> Unit) {
    val connected = ui.connection is Connection.Connected
    val offline = ui.connection is Connection.Failed || ui.connection == Connection.Idle
    var touchpad by rememberSaveable { mutableStateOf(controller.useTouchpad) }
    var typing by rememberSaveable { mutableStateOf(false) }
    val key: (Int) -> Unit = controller::key

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth - 40.dp
        val pad = minOf(320.dp, width)
        // Three round keys, the rocker and their gaps; narrower phones shrink the keys.
        val round = minOf(72.dp, (width - KEY_GAP * 3) / 3.92f)
        // imePadding: the type box sits near the top, and the keyboard must not cover what's below it either.
        Column(
            Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 4.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (offline) {
                OfflineCard(ui, controller, onSwitchTv)
                Spacer(Modifier.height(32.dp))
                DPad(key, enabled = false, diameter = pad, outline = true)
                return@Column
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                HeaderButton(R.drawable.ic_layout_grid, "All apps", onAllApps)
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Segmented(
                        listOf("Arrows", "Swipe"),
                        selected = if (touchpad) 1 else 0,
                        onSelect = {
                            touchpad = it == 1
                            controller.useTouchpad = touchpad
                        },
                        height = 40.dp,
                        modifier = Modifier.widthIn(max = 220.dp),
                    )
                }
                HeaderButton(R.drawable.ic_keyboard, if (typing) "Close typing" else "Type on TV") { typing = !typing }
            }
            if (typing) {
                Spacer(Modifier.height(8.dp))
                TypeBox(controller, enabled = connected)
            }
            Spacer(Modifier.height(16.dp))

            if (touchpad) {
                Touchpad(key, enabled = connected, modifier = Modifier.fillMaxWidth().height(pad))
            } else {
                DPad(key, enabled = connected, diameter = pad)
            }
            Spacer(Modifier.height(24.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(KEY_GAP)) {
                val size = Modifier.size(round)
                Column(verticalArrangement = Arrangement.spacedBy(KEY_GAP)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(KEY_GAP)) {
                        IconKey(R.drawable.ic_arrow_left, "Back", { key(Keys.BACK) }, size, enabled = connected)
                        IconKey(R.drawable.ic_house, "Home", { key(Keys.HOME) }, size, enabled = connected)
                        IconKey(R.drawable.ic_mic, "Voice type on the TV", onVoice, size, enabled = connected)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(KEY_GAP)) {
                        IconKey(R.drawable.ic_rewind, "Rewind", { key(Keys.MEDIA_REWIND) }, size, repeat = true, enabled = connected)
                        IconKey(R.drawable.ic_play, "Play or pause", { key(Keys.MEDIA_PLAY_PAUSE) }, size, enabled = connected, tone = Tone.Primary)
                        IconKey(R.drawable.ic_fast_forward, "Fast forward", { key(Keys.MEDIA_FAST_FORWARD) }, size, repeat = true, enabled = connected)
                    }
                }
                VolumeRocker(key, enabled = connected, modifier = Modifier.width(round * 0.92f).height(round * 2 + KEY_GAP))
            }
            if (connected && ui.volumeControl == false) VolumeNote()
        }
    }
}

/**
 * Type on the TV from the Remote tab: tapping the box opens the phone's keyboard, and the TV's selected
 * text box mirrors it as you type. Enter on the keyboard submits (searches) on the TV. Recent searches
 * show as chips only while typing.
 */
@Composable
private fun TypeBox(controller: TvController, enabled: Boolean) {
    var text by rememberSaveable { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }
    val recent by controller.recentTexts.collectAsState()
    val focusManager = LocalFocusManager.current

    // The TV's text box mirrors this field. The protocol can't send empty text, so clearing deletes key by key.
    fun update(new: String) {
        val old = text
        text = new
        if (new.isEmpty()) repeat(old.length.coerceAtMost(64)) { controller.key(Keys.DEL) } else controller.text(new)
    }

    fun submit() {
        controller.key(Keys.ENTER)
        if (text.isNotBlank()) controller.rememberText(text)
        focusManager.clearFocus()
    }

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().height(52.dp).alpha(if (enabled) 1f else 0.5f)
                .fieldBox(focused).padding(start = 20.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = text,
                onValueChange = ::update,
                enabled = enabled,
                singleLine = true,
                textStyle = TextStyle(fontFamily = Inter, fontSize = 16.sp, color = Tok.Bone),
                cursorBrush = SolidColor(Tok.Primary),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submit() }),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (text.isEmpty()) Text("Type on TV", fontFamily = Inter, fontSize = 16.sp, color = Tok.Dim)
                        inner()
                    }
                },
                modifier = Modifier.weight(1f).onFocusChanged { focused = it.isFocused }
                    .semantics { contentDescription = "Type on the TV" },
            )
            if (text.isNotEmpty()) HeaderButton(R.drawable.ic_x, "Clear") { update("") }
        }
        if (focused) {
            Spacer(Modifier.height(6.dp))
            Text(
                "Select a search box on the TV first. Letters appear there as you type.",
                style = MaterialTheme.typography.bodySmall,
                color = Tok.Dim,
            )
            if (recent.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    recent.forEach { t ->
                        Row(
                            Modifier.height(36.dp).clip(RoundedCornerShape(Radius.Key)).background(Tok.Panel)
                                .clickable(enabled = enabled, role = Role.Button, onClickLabel = "Type $t on the TV") { update(t) }
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(t, style = MaterialTheme.typography.bodyMedium, color = Tok.Bone, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

/** Shown when the Chromecast says it won't pass volume on to the TV, so dead volume keys aren't a mystery. */
@Composable
private fun VolumeNote() {
    Text(
        "Volume isn't reaching your TV: HDMI-CEC volume control is switched off on this Chromecast.",
        style = MaterialTheme.typography.bodySmall,
        color = Tok.Dim,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
    )
}

/** "Remote: not connected": what went wrong, the one action that fixes it, and a way to pick another TV. */
@Composable
private fun OfflineCard(ui: UiState, controller: TvController, onSwitchTv: () -> Unit) {
    val name = ui.tv?.name ?: "the TV"
    when (val c = ui.connection) {
        is Connection.Failed -> Problem(if (c.needsRepair) "Pair with $name again" else "Can't reach $name", c.message) {
            if (c.needsRepair) {
                PillButton("Pair again", controller::repair, Modifier.weight(1f), primary = true, height = 52.dp)
            } else {
                PillButton("Retry now", controller::connect, Modifier.weight(1f), primary = true, height = 52.dp)
            }
            PillButton("Choose a TV", onSwitchTv, Modifier.weight(1f), height = 52.dp)
        }
        Connection.Idle -> Problem("Not connected", "The remote isn't connected to $name.") {
            PillButton("Connect", controller::connect, Modifier.weight(1f), primary = true, height = 52.dp)
            PillButton("Choose a TV", onSwitchTv, Modifier.weight(1f), height = 52.dp)
        }
        else -> Unit
    }
}

/** A shortcut's real logo when it's a known service, otherwise a generic app icon. */
@Composable
private fun AppLogo(s: Shortcut, size: Dp) {
    val logo = (brandOf(s.link) ?: brandOf(s.name))?.let(LOGOS::get)
    if (logo != null) {
        Image(painterResource(logo), contentDescription = null, modifier = Modifier.size(size).clip(RoundedCornerShape(6.dp)))
    } else {
        Box(Modifier.size(size).background(Tok.Seam, CircleShape), contentAlignment = Alignment.Center) {
            Ico(R.drawable.ic_app_window, size = size * 0.6f)
        }
    }
}

// ---- Apps tab ----

internal val LOGOS = mapOf(
    "youtube" to R.drawable.logo_youtube,
    "netflix" to R.drawable.logo_netflix,
    "prime" to R.drawable.logo_prime_video,
    "disney" to R.drawable.logo_disney_plus,
    "plex" to R.drawable.logo_plex,
    "twitch" to R.drawable.logo_twitch,
    "tubi" to R.drawable.logo_tubi,
    "pluto" to R.drawable.logo_pluto_tv,
    "jellyfin" to R.drawable.logo_jellyfin,
    "moonlight" to R.drawable.logo_moonlight,
)

/** Which known service a link, name or package name belongs to. */
internal fun brandOf(text: String?): String? {
    val t = text?.lowercase() ?: return null
    return when {
        "youtube" in t || "youtu.be" in t -> "youtube"
        "netflix" in t -> "netflix"
        "primevideo" in t || "prime video" in t || "amazonvideo" in t -> "prime"
        "disney" in t -> "disney"
        "plex" in t -> "plex"
        "twitch" in t -> "twitch"
        "tubi" in t -> "tubi"
        "pluto" in t -> "pluto"
        "jellyfin" in t -> "jellyfin"
        "moonlight" in t || "limelight" in t -> "moonlight"
        else -> null
    }
}

/**
 * "Apps": the app on the TV now as a card, then the shortcuts three across.
 * Edit (in the header) shows a remove badge on each tile; long-press still removes too.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppsTab(ui: UiState, controller: TvController, editing: Boolean) {
    val shortcuts by controller.shortcuts.collectAsState()
    val enabled = ui.connection is Connection.Connected
    val onTv = brandOf(ui.currentApp)
    // Any app on the TV except its home screen gets the card, known service or not.
    val liveApp = ui.currentApp?.takeIf { enabled && !editing && it != HOME_PACKAGE }
    var adding by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<Shortcut?>(null) }
    val shown = shortcuts.filter { s -> liveApp == null || onTv == null || (brandOf(s.link) ?: brandOf(s.name)) != onTv }

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (liveApp != null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    SectionLabel("On TV now")
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.Medium)).background(Tok.Panel)
                            .padding(start = 16.dp, end = 14.dp, top = 14.dp, bottom = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val logo = onTv?.let(LOGOS::get)
                        if (logo != null) {
                            Image(painterResource(logo), contentDescription = null, modifier = Modifier.size(36.dp).clip(RoundedCornerShape(6.dp)))
                        } else {
                            Box(Modifier.size(36.dp).background(Tok.Seam, CircleShape), contentAlignment = Alignment.Center) { Ico(R.drawable.ic_tv, size = 20.dp) }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(appLabel(liveApp), style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp), color = Tok.Bone, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            SectionLabel(if (editing) "Tap an app to remove it" else "Your apps")
        }
        items(shown, key = { it.name + it.link }) { s ->
            Column(
                Modifier
                    .height(104.dp)
                    .clip(RoundedCornerShape(Radius.Medium))
                    .background(Tok.Panel)
                    .alpha(if (enabled || editing) 1f else 0.55f)
                    .combinedClickable(
                        role = Role.Button,
                        onClickLabel = if (editing) "Remove ${s.name}" else "Open ${s.name} on TV",
                        onClick = { if (editing) removing = s else if (enabled) controller.launch(s.link) },
                        onLongClickLabel = "Remove",
                        onLongClick = { removing = s },
                    )
                    .padding(14.dp),
            ) {
                Row(verticalAlignment = Alignment.Top) {
                    AppLogo(s, 32.dp)
                    Spacer(Modifier.weight(1f))
                    if (editing) {
                        Box(Modifier.size(24.dp).background(Tok.Seam, CircleShape), contentAlignment = Alignment.Center) {
                            Ico(R.drawable.ic_x, size = 14.dp)
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                Text(s.name, style = MaterialTheme.typography.titleSmall, color = Tok.Bone, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (!editing) {
            item {
                Column(
                    Modifier
                        .height(104.dp)
                        .clip(RoundedCornerShape(Radius.Medium))
                        .border(1.dp, Tok.Seam, RoundedCornerShape(Radius.Medium))
                        .clickable(role = Role.Button) { adding = true }
                        .padding(14.dp),
                ) {
                    Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) { Ico(R.drawable.ic_plus, size = 24.dp) }
                    Spacer(Modifier.weight(1f))
                    Text("Add an app", style = MaterialTheme.typography.titleSmall, color = Tok.Bone, maxLines = 1)
                }
            }
        }
    }

    if (adding) AddAppSheet(onAdd = { controller.addShortcut(it); adding = false }, onDismiss = { adding = false })
    removing?.let { s ->
        AlertDialog(
            onDismissRequest = { removing = null },
            containerColor = Tok.Panel,
            title = { Text("Remove ${s.name}?", style = MaterialTheme.typography.headlineSmall, color = Tok.Bone) },
            text = { Text(s.link, fontFamily = Mono, fontSize = 14.sp, color = Tok.Dim) },
            confirmButton = { PillButton("Remove", { controller.removeShortcut(s); removing = null }, primary = true, height = 48.dp) },
            dismissButton = { TextAction("Cancel", { removing = null }) },
        )
    }
}

@Composable
private fun AddAppSheet(onAdd: (Shortcut) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var link by rememberSaveable { mutableStateOf("") }
    val target = normalizeLink(link)
    Sheet(onDismiss) {
        Text("Add an app", style = MaterialTheme.typography.headlineSmall, color = Tok.Bone)
        Spacer(Modifier.height(22.dp))
        Text("Name", style = MaterialTheme.typography.titleSmall, color = Tok.Bone)
        Spacer(Modifier.height(8.dp))
        SheetField(name, { name = it }, mono = false, keyboard = KeyboardType.Text)
        Spacer(Modifier.height(18.dp))
        Text("Link or package name", style = MaterialTheme.typography.titleSmall, color = Tok.Bone)
        Spacer(Modifier.height(8.dp))
        SheetField(link, { link = it.trim() }, mono = true, keyboard = KeyboardType.Uri)
        Spacer(Modifier.height(14.dp))
        Text(
            buildAnnotatedString {
                append("Use a deep link such as ")
                withStyle(SpanStyle(fontFamily = Mono, color = Tok.Bone)) { append("plex://") }
                append(" or ")
                withStyle(SpanStyle(fontFamily = Mono, color = Tok.Bone)) { append("https://www.youtube.com") }
                append(". A package name also works for some apps.")
            },
            style = MaterialTheme.typography.bodySmall,
            color = Tok.Dim,
        )
        Spacer(Modifier.height(24.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextAction("Cancel", onDismiss, Modifier.weight(1f))
            PillButton(
                "Add",
                { target?.let { onAdd(Shortcut(name.trim().ifEmpty { link }, it)) } },
                Modifier.weight(1.8f),
                primary = true,
                enabled = target != null,
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SheetField(value: String, onChange: (String) -> Unit, mono: Boolean, keyboard: KeyboardType) {
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = TextStyle(fontFamily = if (mono) Mono else Inter, fontSize = 15.sp, color = Tok.Bone),
        cursorBrush = SolidColor(Tok.Primary),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxWidth().height(52.dp).fieldBox(focused).padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterStart,
            ) { inner() }
        },
        modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
    )
}

/** Deep links pass through; a bare package name becomes a market://launch link. */
private fun normalizeLink(input: String): String? = when {
    input.isBlank() -> null
    "://" in input -> input
    Regex("""[a-zA-Z][\w]*(\.[a-zA-Z][\w]*)+""").matches(input) -> "market://launch?id=$input"
    else -> null
}

// ---- status text ----

internal fun statusLine(ui: UiState): String = when (ui.connection) {
    // No volume here: a Chromecast never reports a level, so any number would be made up.
    Connection.Connected -> buildList {
        add("Connected")
        when {
            ui.poweredOn == false -> add("screen off")
            ui.currentApp == HOME_PACKAGE -> add("Home screen")
            ui.currentApp != null -> add("${appLabel(ui.currentApp)} on screen")
        }
    }.joinToString(" · ")
    Connection.Connecting -> "Connecting…"
    is Connection.Pairing -> "Pairing…"
    is Connection.Failed -> "Not connected"
    Connection.Idle -> "Not connected"
}

private const val HOME_PACKAGE = "com.google.android.apps.tv.launcherx"

private val KNOWN_APPS = mapOf(
    HOME_PACKAGE to "Home screen",
    "com.google.android.youtube.tv" to "YouTube",
    "com.netflix.ninja" to "Netflix",
    "com.amazon.amazonvideo.livingroom" to "Prime Video",
    "com.disney.disneyplus" to "Disney+",
    "com.plexapp.android" to "Plex",
    "org.jellyfin.androidtv" to "Jellyfin",
    "tv.twitch.android.app" to "Twitch",
    "com.spotify.tv.android" to "Spotify",
    "app.tvremote.tv" to "CouchPotato TV",
)

internal fun appLabel(pkg: String) = KNOWN_APPS[pkg] ?: pkg
