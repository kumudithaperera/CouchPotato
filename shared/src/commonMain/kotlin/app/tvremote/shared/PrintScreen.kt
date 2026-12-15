package app.tvremote.shared

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tvremote.lan.Paper
import app.tvremote.lan.PrintDocument
import app.tvremote.lan.PrintOptions
import app.tvremote.lan.PrintQuality
import app.tvremote.lan.PrintResult
import app.tvremote.lan.PrinterController
import kotlinx.coroutines.launch

/** Print a file that was handed to the app: a preview, the print settings, and Print. */
@Composable
internal fun PrintScreen(
    document: PrintDocument,
    printer: PrinterController,
    decode: (ByteArray) -> ImageBitmap?,
    onBack: () -> Unit,
    onSent: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var options by remember { mutableStateOf(PrintOptions()) }
    var page by remember { mutableStateOf(0) }
    var preview by remember { mutableStateOf<ImageBitmap?>(null) }
    var previewFailed by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf<Int?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    val sending = sent != null
    var choosingPaper by remember { mutableStateOf(false) }

    LaunchedEffect(document, page) {
        previewFailed = false
        preview = runCatching { decode(document.preview(page, 900)) }.getOrNull()
        previewFailed = preview == null
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Header("Print", onBack = { if (!sending) onBack() })
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 28.dp)) {
                Txt(
                    "${document.name}, ${document.pageCount} ${if (document.pageCount == 1) "page" else "pages"}",
                    Type.Small.copy(textAlign = TextAlign.Center),
                    Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(16.dp))
                Box(Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) {
                    val shown = preview
                    if (shown != null) {
                        Image(shown, "Page ${page + 1} of ${document.pageCount}", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    } else if (previewFailed) {
                        Txt("Can't show a preview of this page", Type.Body)
                    } else {
                        Spinner(size = 20.dp)
                    }
                }
                if (document.pageCount > 1) {
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        CircleButton(Icon.ChevronLeft, "Previous page", { page-- }, enabled = page > 0 && !sending)
                        Txt("Page ${page + 1} of ${document.pageCount}", Type.Small, Modifier.padding(horizontal = 16.dp))
                        CircleButton(Icon.ChevronRight, "Next page", { page++ }, enabled = page < document.pageCount - 1 && !sending)
                    }
                }
                Spacer(Modifier.height(20.dp))
                Txt("Colour", Type.Strong)
                Spacer(Modifier.height(8.dp))
                Segmented(listOf("Colour", "Black & white"), if (options.color) 0 else 1, { if (!sending) options = options.copy(color = it == 0) })
                Spacer(Modifier.height(16.dp))
                Txt("Quality", Type.Strong)
                Spacer(Modifier.height(8.dp))
                Segmented(PrintQuality.entries.map { it.label }, options.quality.ordinal, { if (!sending) options = options.copy(quality = PrintQuality.entries[it]) })
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Txt("Copies", Type.Subtitle, Modifier.weight(1f))
                    CircleButton(Icon.Minus, "One copy fewer", { options = options.copy(copies = options.copies - 1) }, enabled = options.copies > PrintOptions.MIN_COPIES && !sending)
                    Txt(
                        "${options.copies}",
                        Type.Headline.copy(textAlign = TextAlign.Center),
                        Modifier.width(52.dp).semantics { contentDescription = "${options.copies} copies" },
                    )
                    CircleButton(Icon.Plus, "One copy more", { options = options.copy(copies = options.copies + 1) }, enabled = options.copies < PrintOptions.MAX_COPIES && !sending)
                }
                Hairline()
                ListRow("Paper", value = options.paper.label, divider = false) { if (!sending) choosingPaper = true }
                problem?.let { Problem("Couldn't print", it) }
                Spacer(Modifier.height(12.dp))
            }
            PillButton(
                sent?.let { "Sending page ${minOf(it + 1, document.pageCount)} of ${document.pageCount}…" }
                    ?: ("Print" + if (document.pageCount == 1) "" else " ${document.pageCount} pages"),
                onClick = {
                    problem = null
                    sent = 0
                    scope.launch {
                        val result = printer.print(document, options) { sent = it }
                        sent = null
                        when (result) {
                            PrintResult.Sent -> onSent()
                            PrintResult.Unreachable -> problem = "The printer didn't answer. Check it is on and on this Wi-Fi, then try again."
                            PrintResult.Refused -> problem = "The printer wouldn't take this. Check it isn't stopped or out of paper, then try again."
                            PrintResult.BadDocument -> problem = "This file couldn't be turned into pages to print."
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 20.dp, top = 8.dp),
                primary = true,
                enabled = !sending,
                height = 64.dp,
            )
        }
        if (choosingPaper) {
            Menu(
                onDismiss = { choosingPaper = false },
                title = "Paper",
                items = Paper.entries.map { paper -> MenuItem(paper.label, selected = paper == options.paper) { options = options.copy(paper = paper) } },
            )
        }
    }
}
