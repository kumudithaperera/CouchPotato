package app.tvremote.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tvremote.atv.parseIpv4
import app.tvremote.lan.AcChoices
import app.tvremote.lan.AcController
import app.tvremote.lan.AcInfo
import app.tvremote.lan.AcState
import app.tvremote.lan.AcStatus
import app.tvremote.lan.SetupResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The air conditioner: setup (find it, paste its key) until one is saved, then its controls. */
@Composable
internal fun AcFlow(ac: AcController, onBack: () -> Unit) {
    DisposableEffect(ac) {
        ac.setVisible(true)
        onDispose { ac.setVisible(false) }
    }
    val ui by ac.ui.collectAsState()
    // The AC whose key is being pasted: a newly found one, or the saved one after it refused its key.
    var pasting by remember { mutableStateOf<AcInfo?>(null) }
    val target = pasting
    when {
        target != null -> AcKeyScreen(ac, target, onBack = { pasting = null }, onSaved = { pasting = null })
        ui.host == null -> AcFindScreen(ac, onBack = onBack, onPick = { pasting = it })
        else -> AcControls(ac, onBack = onBack, onNewKey = { pasting = ac.savedAc() })
    }
}

/** "Add the air conditioner": ACs answering on the Wi-Fi, tips, and a typed address. */
@Composable
private fun AcFindScreen(ac: AcController, onBack: () -> Unit, onPick: (AcInfo) -> Unit) {
    var found by remember { mutableStateOf<List<AcInfo>>(emptyList()) }
    // Search again every few seconds while this screen shows.
    LaunchedEffect(ac) {
        while (true) {
            found = runCatching { ac.scan() }.getOrDefault(found)
            delay(3_000)
        }
    }
    val scope = rememberCoroutineScope()
    val ipState = rememberTextFieldState("")
    val address = parseIpv4(ipState.text.toString())
    var asking by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val connect = {
        if (address != null && !asking) {
            asking = true
            problem = null
            scope.launch {
                val answer = runCatching { ac.scan(address) }.getOrDefault(emptyList()).firstOrNull()
                asking = false
                if (answer != null) onPick(answer) else problem = "No AC answered at $address."
            }
        }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Header("Add the air conditioner", onBack = onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 28.dp)) {
            Spacer(Modifier.height(16.dp))
            Txt("Works with Midea ACs you control in the MSmartHome app. The AC must be on this Wi-Fi.", Type.Body)
            Spacer(Modifier.height(28.dp))
            Searching(if (found.isEmpty()) "Searching your Wi-Fi…" else "Searching your Wi-Fi, ${found.size} found")
            found.forEach { info ->
                ListRow(
                    "Air conditioner",
                    modifier = Modifier.clearAndSetSemantics {
                        contentDescription = "Air conditioner at ${info.host}"
                        onClick { onPick(info); true }
                    },
                    sub = "${info.host}, tap to connect",
                ) { onPick(info) }
            }
            NotInList(
                "AC not in the list?",
                listOf(
                    "Check it still works in the MSmartHome app. If it doesn't, fix that first.",
                    "Guest networks often hide devices from each other. Use the main Wi-Fi.",
                    "Still missing? Type its address below.",
                ),
            )
        }
        AddressEntry(
            label = "AC's IP address",
            hint = problem ?: "Your router's device list shows it",
            error = problem != null,
            state = ipState,
            placeholder = "192.168.0.",
            canConnect = address != null,
            busy = asking,
            onConnect = connect,
        )
    }
}

/** "Paste its key": how to get the token and key, and the two fields. */
@Composable
private fun AcKeyScreen(ac: AcController, info: AcInfo, onBack: () -> Unit, onSaved: () -> Unit) {
    val scope = rememberCoroutineScope()
    val tokenState = rememberTextFieldState("")
    val keyState = rememberTextFieldState("")
    val token = tokenState.text.toString().trim()
    val key = keyState.text.toString().trim()
    val tokenProblem = AcChoices.credentialProblem(token, AcController.TOKEN_BYTES)
    val keyProblem = AcChoices.credentialProblem(key, AcController.KEY_BYTES)
    val ready = token.isNotEmpty() && key.isNotEmpty() && tokenProblem == null && keyProblem == null
    var busy by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().imePadding()) {
        Header("Air conditioner", onBack = onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 28.dp)) {
            Spacer(Modifier.height(16.dp))
            Txt("This AC locks Wi-Fi control with a key. Get it once from a computer, then paste it here. It stays on this phone.", Type.Body)
            Spacer(Modifier.height(16.dp))
            Tips(
                listOf(
                    "Add the AC in Midea's MSmartHome app, signed in with an email and password.",
                    "On a computer, get its token and key with a free tool such as midea-local, using that login.",
                    "Paste the token and key into the boxes below.",
                ),
            )
            Txt("AC id ${info.id} · ${info.host}", Type.Small)
            Spacer(Modifier.height(24.dp))
            Txt("Token", Type.Strong)
            Spacer(Modifier.height(8.dp))
            Field(tokenState, "Token", "128 characters", tokenProblem != null, SECRET_KEYBOARD, TrimTo(200))
            Spacer(Modifier.height(6.dp))
            Txt(tokenProblem ?: "128 characters", Type.Small.copy(color = if (tokenProblem != null) Tok.Fault else Tok.Dim))
            Spacer(Modifier.height(18.dp))
            Txt("Key", Type.Strong)
            Spacer(Modifier.height(8.dp))
            Field(keyState, "Key", "64 characters", keyProblem != null, SECRET_KEYBOARD, TrimTo(100))
            Spacer(Modifier.height(6.dp))
            Txt(keyProblem ?: "64 characters", Type.Small.copy(color = if (keyProblem != null) Tok.Fault else Tok.Dim))
            failure?.let {
                Spacer(Modifier.height(18.dp))
                Problem(if (it == KEY_REFUSED) "The AC refused this key" else "Can't reach the AC", it)
            }
            Spacer(Modifier.height(20.dp))
        }
        PillButton(
            "Connect",
            onClick = {
                busy = true
                failure = null
                scope.launch {
                    when (ac.connect(info, token, key)) {
                        SetupResult.Saved -> onSaved()
                        SetupResult.KeyRejected -> failure = KEY_REFUSED
                        SetupResult.Unreachable -> failure = "Nothing answered at ${info.host}. Check the AC is on, then try again."
                    }
                    busy = false
                }
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 20.dp),
            primary = true,
            enabled = ready,
            busy = busy,
            height = 64.dp,
        )
    }
}

private const val KEY_REFUSED = "Check you copied the token and key for this AC, from the same run of the tool."

/** No autocorrect for pasted credentials. */
private val SECRET_KEYBOARD = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false)

private enum class Picking { Fan, Swing }

/** The AC's controls, or what's wrong when it can't be reached. */
@Composable
private fun AcControls(ac: AcController, onBack: () -> Unit, onNewKey: () -> Unit) {
    val ui by ac.ui.collectAsState()
    val scope = rememberCoroutineScope()
    var menuOpen by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf<Picking?>(null) }
    var forgetting by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var notFound by remember { mutableStateOf(false) }
    val online = ui.status == AcStatus.Online
    val lost = ui.status == AcStatus.Unreachable || ui.status == AcStatus.KeyRejected
    val state = ui.state
    val change: ((AcState) -> AcState) -> Unit = { ac.change(it) }
    val findAgain: () -> Unit = {
        searching = true
        notFound = false
        scope.launch {
            notFound = !ac.findAgain()
            searching = false
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            val room = state?.indoor?.takeIf { online }?.let { " · room ${AcChoices.degrees(it)}°" }.orEmpty()
            Header("Air conditioner", AcChoices.status(ui) + room, onBack = onBack, fault = lost) {
                if (state != null && !lost) {
                    CircleButton(
                        Icon.Lightbulb,
                        "Display light, ${if (state.displayOn) "on" else "off"}",
                        { ac.toggleDisplay() },
                        primary = state.displayOn,
                        enabled = online,
                    )
                }
                HeaderButton(Icon.More, "More options") { menuOpen = true }
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(8.dp))
                when {
                    ui.status == AcStatus.Unreachable -> {
                        Problem(
                            "Can't reach the AC",
                            if (notFound) {
                                "It didn't answer a search of the Wi-Fi either. Check it's switched on, and that Local Network is on for this app in Settings."
                            } else {
                                "It may be switched off at the wall, or your router gave it a new address. Last seen at ${ui.host}."
                            },
                        ) {
                            PillButton("Try again", ac::retry, Modifier.weight(1f), primary = true, height = 52.dp)
                            PillButton("Find it again", findAgain, Modifier.weight(1f), busy = searching, height = 52.dp)
                        }
                        if (state != null) {
                            Spacer(Modifier.height(32.dp))
                            TargetCircle(state, enabled = false, caption = "Last setting", change = change)
                        }
                    }
                    ui.status == AcStatus.KeyRejected -> Problem("The AC refused its key", "Its key may have changed, for example after it was set up again in the app. Paste a new one.") {
                        PillButton("Paste a new key", onNewKey, Modifier.weight(1f), primary = true, height = 52.dp)
                    }
                    state == null -> {
                        Spacer(Modifier.height(40.dp))
                        Searching("Connecting to the AC…")
                    }
                    else -> Column(Modifier.alpha(if (online) 1f else 0.4f), horizontalAlignment = Alignment.CenterHorizontally) {
                        val usesTarget = AcChoices.usesTarget(state.mode)
                        TargetCircle(state, enabled = online && usesTarget, caption = if (usesTarget) "Set to" else "Not used in this mode", change = change)
                        Spacer(Modifier.height(24.dp))
                        Segmented(
                            AcChoices.modes.map { it.first },
                            AcChoices.modeIndex(state.mode),
                            { i -> if (online) change { it.copy(mode = AcChoices.modes[i].second) } },
                            height = 62.dp,
                        )
                        Spacer(Modifier.height(16.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val fan = AcChoices.fans.getOrNull(AcChoices.fanIndex(state.fan))?.first ?: "–"
                            val swing = AcChoices.swings.getOrNull(AcChoices.swingIndex(state.swing))?.first ?: "–"
                            PillButton("Fan: $fan", { picking = Picking.Fan }, Modifier.weight(1f), enabled = online)
                            PillButton("Swing: $swing", { picking = Picking.Swing }, Modifier.weight(1f), enabled = online)
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
            if (state != null && !lost) {
                PillButton(
                    if (state.power) "Turn off" else "Turn on",
                    onClick = { change { it.copy(power = !it.power) } },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 20.dp, top = 8.dp),
                    primary = true,
                    enabled = online,
                    height = 64.dp,
                )
            }
        }

        if (menuOpen) {
            fun toggle(label: String, on: Boolean, enabled: Boolean, flip: (AcState) -> AcState) =
                MenuItem(label, value = if (on) "On" else "Off", enabled = enabled, keepOpen = true) { change(flip) }
            Menu(
                onDismiss = { menuOpen = false },
                items = listOfNotNull(
                    state?.let { s -> toggle("Eco", s.eco, online && AcChoices.ecoAvailable(s.mode)) { it.copy(eco = !it.eco) } },
                    state?.let { s -> toggle("Turbo", s.turbo, online && AcChoices.turboAvailable(s.mode)) { it.copy(turbo = !it.turbo) } },
                    state?.let { s -> toggle("Sleep", s.sleep, online) { it.copy(sleep = !it.sleep) } },
                    MenuItem("Find it again", chevron = true, onClick = findAgain),
                    MenuItem("Paste a new key", chevron = true, onClick = onNewKey),
                    MenuItem("Forget this AC", danger = true) { forgetting = true },
                ),
            )
        }
        val choice = picking
        if (choice != null && state != null) {
            Menu(
                onDismiss = { picking = null },
                title = if (choice == Picking.Fan) "Fan speed" else "Swing",
                items = if (choice == Picking.Fan) {
                    AcChoices.fans.mapIndexed { i, (name, value) ->
                        MenuItem(name, selected = i == AcChoices.fanIndex(state.fan)) { change { it.copy(fan = value) } }
                    }
                } else {
                    AcChoices.swings.mapIndexed { i, (name, value) ->
                        MenuItem(name, selected = i == AcChoices.swingIndex(state.swing)) { change { it.copy(swing = value) } }
                    }
                },
            )
        }
        if (forgetting) {
            Confirm(
                title = "Forget the air conditioner?",
                body = "Its key is deleted from this phone. You'll need to paste it again to use the AC here.",
                action = "Forget",
                onConfirm = {
                    forgetting = false
                    ac.forget()
                },
                onDismiss = { forgetting = false },
            )
        }
    }
}

/** The set temperature in the big circle, with a plain minus and plus either side. */
@Composable
private fun TargetCircle(state: AcState, enabled: Boolean, caption: String, change: ((AcState) -> AcState) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val diameter = minOf(320.dp, maxWidth)
        Box(Modifier.size(diameter).clip(CircleShape).background(Tok.Shape), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Txt(
                    "${AcChoices.degrees(state.target)}°",
                    Type.Display.copy(
                        color = if (enabled) Tok.OnShape else Tok.ShapeDim,
                        fontSize = 88.sp, lineHeight = 100.sp, fontWeight = FontWeight.Medium, letterSpacing = (-3).sp,
                    ),
                    Modifier.semantics { contentDescription = "Set to ${AcChoices.degrees(state.target)} degrees" },
                )
                Txt(caption, Type.Small.copy(color = Tok.ShapeDim))
            }
            Step("−", "Lower temperature", enabled && state.target > AcChoices.MIN_TARGET, Modifier.align(Alignment.CenterStart)) {
                change { it.copy(target = AcChoices.step(it.target, -1)) }
            }
            Step("+", "Raise temperature", enabled && state.target < AcChoices.MAX_TARGET, Modifier.align(Alignment.CenterEnd)) {
                change { it.copy(target = AcChoices.step(it.target, 1)) }
            }
        }
    }
}

@Composable
private fun Step(sign: String, description: String, enabled: Boolean, modifier: Modifier, onStep: () -> Unit) {
    Box(
        modifier.padding(horizontal = 4.dp).size(64.dp).clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onStep)
            .clearAndSetSemantics {
                contentDescription = description
                if (enabled) onClick { onStep(); true } else disabled()
            },
        contentAlignment = Alignment.Center,
    ) { Txt(sign, Type.Display.copy(color = if (enabled) Tok.OnShape else Tok.ShapeDim, fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Normal)) }
}
