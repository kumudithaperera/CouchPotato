package app.tvremote.shared

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.dp
import app.tvremote.atv.parseIpv4
import app.tvremote.lan.JobState
import app.tvremote.lan.PrintJob
import app.tvremote.lan.PrinterChoices
import app.tvremote.lan.PrinterConn
import app.tvremote.lan.PrinterController
import app.tvremote.lan.PrinterInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Android has the same screens in phone/.../ui/PrinterScreens.kt. Keep them in step.

/** The printer: pick one until it is saved, then its status and print queue. */
@Composable
internal fun PrinterFlow(printer: PrinterController, inbox: PrintInbox, decode: (ByteArray) -> ImageBitmap?, onBack: () -> Unit) {
    DisposableEffect(printer) {
        printer.setVisible(true)
        onDispose { printer.setVisible(false) }
    }
    val ui by printer.ui.collectAsState()
    val document by inbox.pending.collectAsState()
    val waiting = document
    when {
        // A file is waiting: choose a printer first if there isn't one yet, then print it.
        ui.host == null -> PrinterFindScreen(printer, waiting?.name, onBack = { inbox.clear(); onBack() })
        waiting != null -> PrintScreen(waiting, printer, decode, onBack = inbox::clear, onSent = inbox::clear)
        else -> PrinterMain(printer, onBack)
    }
}

/** "Add the printer": printers answering on the Wi-Fi, tips, and a typed address. */
@Composable
private fun PrinterFindScreen(printer: PrinterController, printing: String?, onBack: () -> Unit) {
    var found by remember { mutableStateOf<List<PrinterInfo>>(emptyList()) }
    var searching by remember { mutableStateOf(true) }
    LaunchedEffect(printer) {
        while (true) {
            searching = true
            found = runCatching { printer.scan() }.getOrDefault(found)
            searching = false
            delay(3_000)
        }
    }
    val scope = rememberCoroutineScope()
    val ipState = rememberTextFieldState("")
    val address = parseIpv4(ipState.text.toString())
    var asking by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val pick: (PrinterInfo) -> Unit = { info ->
        if (!asking) {
            asking = true
            problem = null
            scope.launch {
                if (!printer.connect(info)) problem = "No printer answered at ${info.host}."
                asking = false
            }
        }
    }
    val connect = {
        if (address != null && !asking) {
            asking = true
            problem = null
            scope.launch {
                val answer = runCatching { printer.scan(address) }.getOrDefault(emptyList()).firstOrNull()
                asking = false
                if (answer != null) pick(answer) else problem = "No printer answered at $address."
            }
        }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Header("Add the printer", onBack = onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 28.dp)) {
            Spacer(Modifier.height(16.dp))
            Txt(
                if (printing != null) "Choose your printer to print “$printing”." else "Works with Wi-Fi printers on this network. Nothing is installed on the printer.",
                Type.Body,
            )
            Spacer(Modifier.height(28.dp))
            Searching(
                when {
                    found.isNotEmpty() -> "${found.size} found on your Wi-Fi"
                    searching -> "Searching your Wi-Fi…"
                    else -> "Nothing found yet"
                },
                busy = searching,
            )
            found.forEach { info ->
                val name = info.model ?: info.name
                ListRow(
                    name,
                    modifier = Modifier.clearAndSetSemantics {
                        contentDescription = "Printer ${info.name} at ${info.host}"
                        onClick { pick(info); true }
                    },
                    sub = "${info.host}, tap to connect",
                ) { pick(info) }
            }
            NotInList(
                "Printer not in the list?",
                listOf(
                    "Check it is switched on and shows as connected to Wi-Fi.",
                    "Guest networks often hide devices from each other. Use the main Wi-Fi.",
                    "Still missing? Type its address below.",
                ),
            )
        }
        AddressEntry(
            label = "Printer's IP address",
            hint = problem ?: "Its settings page or your router's device list shows it",
            error = problem != null,
            state = ipState,
            placeholder = "192.168.0.",
            canConnect = address != null,
            busy = asking,
            onConnect = connect,
        )
    }
}

@Composable
private fun PrinterMain(printer: PrinterController, onBack: () -> Unit) {
    val ui by printer.ui.collectAsState()
    val scope = rememberCoroutineScope()
    var menuOpen by remember { mutableStateOf(false) }
    var forgetting by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var notFound by remember { mutableStateOf(false) }
    val status = ui.printer
    val lost = ui.conn == PrinterConn.Unreachable
    val problems = if (ui.conn == PrinterConn.Online && status != null) PrinterChoices.problems(status) else emptyList()
    val findAgain: () -> Unit = {
        searching = true
        notFound = false
        scope.launch {
            notFound = !printer.findAgain()
            searching = false
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Header(
                status?.model ?: "Printer",
                // A problem says itself, in red, just below.
                if (lost || problems.isNotEmpty()) null else PrinterChoices.status(ui),
                onBack = onBack,
            ) {
                HeaderButton(Icon.More, "More options") { menuOpen = true }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 28.dp)) {
                Spacer(Modifier.height(12.dp))
                if (lost) {
                    Problem(
                        "Can't reach the printer",
                        if (notFound) {
                            "It didn't answer a search of the Wi-Fi either. Check it's switched on, and that Local Network is on for this app in Settings."
                        } else {
                            "It may be switched off or asleep, or your router gave it a new address. Last seen at ${ui.host}."
                        },
                    ) {
                        PillButton("Try again", printer::retry, Modifier.weight(1f), primary = true, height = 52.dp)
                        PillButton("Find it again", findAgain, Modifier.weight(1f), busy = searching, height = 52.dp)
                    }
                    Spacer(Modifier.height(20.dp))
                }
                problems.forEach { problem ->
                    Problem(problem, "The printer reported this. Check it before printing.")
                }
                Spacer(Modifier.height(12.dp))
                Notice("To print", "In another app, share a PDF or picture to CouchPotato. You can preview it and choose colour, quality and copies.")
                Spacer(Modifier.height(32.dp))
                if (status != null) {
                    QueueSection(ui.jobs, ui.cancelling, ui.conn == PrinterConn.Online, printer)
                } else if (!lost) {
                    Searching("Connecting to the printer…")
                }
            }
        }
        if (menuOpen) {
            Menu(
                onDismiss = { menuOpen = false },
                items = listOf(
                    MenuItem("Find it again", chevron = true, onClick = findAgain),
                    MenuItem("Forget this printer", danger = true) { forgetting = true },
                ),
            )
        }
        if (forgetting) {
            Confirm(
                title = "Forget the printer?",
                body = "The app stops watching this printer. Nothing on the printer changes.",
                action = "Forget",
                onConfirm = {
                    forgetting = false
                    printer.forget()
                },
                onDismiss = { forgetting = false },
            )
        }
    }
}

@Composable
private fun QueueSection(jobs: List<PrintJob>, cancelling: Set<Int>, online: Boolean, printer: PrinterController) {
    val scope = rememberCoroutineScope()
    var refused by remember { mutableStateOf(false) }
    Txt(if (jobs.isEmpty()) "In the queue" else "In the queue, ${jobs.size}", Type.Subtitle, Modifier.padding(bottom = 8.dp))
    if (jobs.isEmpty()) {
        Txt("Nothing is waiting to print.", Type.Body)
    } else {
        jobs.forEach { job ->
            val stopping = job.id in cancelling
            Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Txt(job.name, Type.Subtitle, maxLines = 1)
                    Txt(
                        if (stopping) "Cancelling…" else PrinterChoices.jobState(job.state),
                        Type.Small.copy(color = if (job.state == JobState.Stopped || job.state == JobState.Aborted) Tok.Fault else Tok.Dim),
                    )
                }
                Spacer(Modifier.width(12.dp))
                if (stopping) {
                    Box(Modifier.padding(end = 12.dp)) { Spinner(size = 16.dp) }
                } else if (PrinterChoices.canCancel(job)) {
                    PillButton(
                        "Cancel",
                        onClick = {
                            refused = false
                            scope.launch { if (!printer.cancel(job.id)) refused = true }
                        },
                        enabled = online,
                        height = 48.dp,
                    )
                }
            }
            Hairline()
        }
        if (refused) {
            Spacer(Modifier.height(16.dp))
            Notice("The printer wouldn't cancel that one", "It may have just finished.")
        }
    }
    Spacer(Modifier.height(24.dp))
}
