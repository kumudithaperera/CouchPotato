package app.tvremote.phone.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tvremote.lan.JobState
import app.tvremote.lan.PrintJob
import app.tvremote.lan.PrinterChoices
import app.tvremote.lan.PrinterConn
import app.tvremote.lan.PrinterController
import app.tvremote.lan.PrinterInfo
import app.tvremote.phone.R
import app.tvremote.phone.data.PrintInbox
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// The same screens as the iPhone's shared/.../PrinterScreens.kt, in this app's Material components. Keep them in step.

/** The printer: pick one until it is saved, then its status and print queue. */
@Composable
fun PrinterFlow(printer: PrinterController, inbox: PrintInbox, onBack: () -> Unit) {
    DisposableEffect(printer) {
        printer.setVisible(true)
        onDispose { printer.setVisible(false) }
    }
    val ui by printer.ui.collectAsState()
    val document by inbox.pending.collectAsState()
    val waiting = document
    // Back drops a file that is waiting to print; otherwise it leaves the printer.
    BackHandler { if (waiting != null) inbox.clear() else onBack() }
    Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        when {
            // A file is waiting: choose a printer first if there isn't one yet, then print it.
            ui.host == null -> PrinterFindScreen(printer, waiting?.name, onBack = { inbox.clear(); onBack() })
            waiting != null -> PrintScreen(waiting, printer, onBack = inbox::clear, onSent = inbox::clear)
            else -> PrinterMain(printer, inbox, onBack)
        }
    }
}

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
    var ip by remember { mutableStateOf("") }
    val address = ip.takeIf { looksLikeIpv4(it) }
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
            Text(
                if (printing != null) "Choose your printer to print “$printing”." else "Works with Wi-Fi printers on this network. Nothing is installed on the printer.",
                style = MaterialTheme.typography.bodyLarge,
                color = Tok.Dim,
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
                ListRow(
                    info.model ?: info.name,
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
            value = ip,
            onChange = { ip = it.filterNot(Char::isWhitespace).take(15) },
            placeholder = "192.168.0.",
            canConnect = address != null,
            busy = asking,
            onConnect = connect,
        )
    }
}

/** The system file picker, handing what was chosen to the print inbox. */
@Composable
internal fun rememberFilePicker(inbox: PrintInbox): (Array<String>) -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(inbox::open) }
    return { types -> launcher.launch(types) }
}

internal val PHOTOS = arrayOf("image/*")
internal val PDFS = arrayOf("application/pdf")

@Composable
private fun PrinterMain(printer: PrinterController, inbox: PrintInbox, onBack: () -> Unit) {
    val ui by printer.ui.collectAsState()
    val scope = rememberCoroutineScope()
    var menuOpen by remember { mutableStateOf(false) }
    var forgetting by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var notFound by remember { mutableStateOf(false) }
    val pick = rememberFilePicker(inbox)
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

    Column(Modifier.fillMaxSize()) {
        Header(
            status?.model ?: "Printer",
            // A problem says itself, in red, just below.
            if (lost || problems.isNotEmpty()) null else PrinterChoices.status(ui),
            onBack = onBack,
        ) {
            HeaderButton(R.drawable.ic_ellipsis_vertical, "More options") { menuOpen = true }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 28.dp)) {
            Spacer(Modifier.height(12.dp))
            if (lost) {
                Problem(
                    "Can't reach the printer",
                    if (notFound) {
                        "It didn't answer a search of the Wi-Fi either. Check it's switched on and on the same Wi-Fi as this phone."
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
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally)) {
                PickCircle("Print photo", Modifier.weight(1f, fill = false)) { pick(PHOTOS) }
                PickCircle("Print PDF", Modifier.weight(1f, fill = false)) { pick(PDFS) }
            }
            Spacer(Modifier.height(20.dp))
            Text(
                "Pick a file, then preview it and choose colour, quality and copies. You can also share a file to this app.",
                style = MaterialTheme.typography.bodySmall,
                color = Tok.Dim,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(32.dp))
            if (status != null) {
                QueueSection(ui.jobs, ui.cancelling, ui.conn == PrinterConn.Online, printer)
            } else if (!lost) {
                Searching("Connecting to the printer…")
            }
        }
    }

    PanelMenu(
        expanded = menuOpen,
        onDismiss = { menuOpen = false },
        items = listOf(
            MenuItem("Find it again", chevron = true, onClick = findAgain),
            MenuItem("Forget this printer", danger = true) { forgetting = true },
        ),
    )

    if (forgetting) {
        AlertDialog(
            onDismissRequest = { forgetting = false },
            containerColor = Tok.Panel,
            title = { Text("Forget the printer?", style = MaterialTheme.typography.headlineSmall, color = Tok.Bone) },
            text = { Text("The app stops watching this printer. Nothing on the printer changes.", style = MaterialTheme.typography.bodyMedium, color = Tok.Dim) },
            confirmButton = { PillButton("Forget", { forgetting = false; printer.forget() }, primary = true, height = 48.dp) },
            dismissButton = { TextAction("Cancel", { forgetting = false }) },
        )
    }
}

@Composable
private fun PickCircle(label: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.widthIn(max = 156.dp).aspectRatio(1f).clip(CircleShape).background(Tok.Panel)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = MaterialTheme.typography.labelLarge, color = Tok.Bone, textAlign = TextAlign.Center) }
}

@Composable
private fun QueueSection(jobs: List<PrintJob>, cancelling: Set<Int>, online: Boolean, printer: PrinterController) {
    val scope = rememberCoroutineScope()
    var refused by remember { mutableStateOf(false) }
    Text(
        if (jobs.isEmpty()) "In the queue" else "In the queue, ${jobs.size}",
        style = MaterialTheme.typography.titleMedium,
        color = Tok.Bone,
        modifier = Modifier.padding(bottom = 8.dp),
    )
    if (jobs.isEmpty()) {
        Text("Nothing is waiting to print.", style = MaterialTheme.typography.bodyLarge, color = Tok.Dim)
    } else {
        jobs.forEach { job ->
            val stopping = job.id in cancelling
            Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(job.name, style = MaterialTheme.typography.titleMedium, color = Tok.Bone, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (stopping) "Cancelling…" else listOfNotNull(PrinterChoices.jobState(job.state), job.user).joinToString(", "),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (job.state == JobState.Stopped || job.state == JobState.Aborted) Tok.Fault else Tok.Dim,
                    )
                }
                Spacer(Modifier.width(12.dp))
                if (stopping) {
                    CircularProgressIndicator(Modifier.padding(end = 12.dp).size(16.dp), color = Tok.Dim, strokeWidth = 2.dp)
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
