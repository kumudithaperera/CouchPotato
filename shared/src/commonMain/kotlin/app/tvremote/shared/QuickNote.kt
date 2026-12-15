package app.tvremote.shared

// Copied from the Android phone app (ui/QuickNote.kt), foundation only. Keep the two in step.

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.tvremote.protocol.BrowserState
import app.tvremote.protocol.MAX_EPISODE
import app.tvremote.protocol.MAX_NOTE_TEXT
import app.tvremote.protocol.MAX_SHOW
import app.tvremote.protocol.VideoState
import app.tvremote.protocol.formatClock
import app.tvremote.protocol.guessEpisode
import app.tvremote.protocol.normalizeEpisode

/** What the sheet hands back. [position] is seconds into the video, or -1 for none. */
internal data class NoteDraft(val show: String, val episode: String, val text: String, val position: Int)

/**
 * "Quick note": log what is on in the TV browser tab. The show and episode are guessed from the page
 * title and can be edited; the video time is the moment the sheet was opened, not when Save is pressed,
 * because the video keeps playing while the note is typed. Saving with no text just marks it watched.
 */
@Composable
internal fun QuickNoteSheet(page: BrowserState, video: VideoState?, onSave: (NoteDraft) -> Unit, onDismiss: () -> Unit) {
    val host = remember(page.url) { siteOf(page.url) }
    // Fixed when the sheet opens.
    val position = remember { video?.takeIf { it.position >= 0f && it.duration > 0f }?.position?.toInt() }
    val guess = remember { guessEpisode(page.title.ifBlank { host }) }
    NoteSheet(
        title = "Quick note",
        subtitle = "Saved to Notes on this phone" + if (host.isNotEmpty()) " with a link to $host." else ".",
        initial = NoteDraft(guess.show.ifBlank { host }, guess.episode, "", position ?: -1),
        videoTime = position,
        onSave = onSave,
        onDismiss = onDismiss,
    )
}

/**
 * The form behind both a new note and an edit. [videoTime] is the video time the note can carry, shown as
 * a switch; null when there is none. [onDelete] is given only for a note that already exists.
 */
@Composable
internal fun NoteSheet(
    title: String,
    subtitle: String?,
    initial: NoteDraft,
    videoTime: Int?,
    onSave: (NoteDraft) -> Unit,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    val show = rememberTextFieldState(initial.show)
    val episode = rememberTextFieldState(initial.episode)
    val text = rememberTextFieldState(initial.text)
    var withTime by remember { mutableStateOf(initial.position >= 0) }
    var confirmDelete by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val next: () -> Unit = { focus.moveFocus(FocusDirection.Next) }

    fun save() {
        val name = show.text.toString().trim()
        if (name.isEmpty()) return
        val time = if (withTime && videoTime != null) videoTime else -1
        onSave(NoteDraft(name, normalizeEpisode(episode.text.toString()), text.text.toString().trim(), time))
    }

    Sheet(onDismiss) {
        Txt(title, Type.Headline)
        if (subtitle != null) {
            Spacer(Modifier.height(6.dp))
            Txt(subtitle, Type.Small)
        }
        Spacer(Modifier.height(20.dp))

        Txt("Show or film", Type.Strong)
        Spacer(Modifier.height(8.dp))
        Field(
            show, "Show or film", "Name", error = false, keyboard = KeyboardOptions(imeAction = ImeAction.Next),
            transform = InputTransformation.maxLength(MAX_SHOW), mono = false, onGo = next,
        )
        Spacer(Modifier.height(16.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Txt("Episode", Type.Strong)
                Spacer(Modifier.height(8.dp))
                Field(
                    episode, "Episode", "S2 E4", error = false, keyboard = KeyboardOptions(imeAction = ImeAction.Next),
                    transform = InputTransformation.maxLength(MAX_EPISODE), onGo = next,
                )
            }
            if (videoTime != null) {
                TimeChip(formatClock(videoTime.toFloat()), withTime) { withTime = !withTime }
            }
        }
        Spacer(Modifier.height(16.dp))

        Txt("Note", Type.Strong)
        Spacer(Modifier.height(8.dp))
        Field(
            text, "Note", "Optional", error = false, keyboard = KeyboardOptions(imeAction = ImeAction.Done),
            transform = InputTransformation.maxLength(MAX_NOTE_TEXT), mono = false, onGo = ::save,
        )
        Spacer(Modifier.height(8.dp))
        Txt("Leave empty to just mark it watched.", Type.Small)
        Spacer(Modifier.height(24.dp))

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextAction("Cancel", onDismiss, Modifier.weight(1f))
            PillButton("Save note", ::save, Modifier.weight(1.8f), primary = true, enabled = show.text.isNotBlank())
        }
        if (onDelete != null) {
            Spacer(Modifier.height(4.dp))
            TextAction(
                if (confirmDelete) "Tap again to delete this note" else "Delete note",
                { if (confirmDelete) onDelete() else confirmDelete = true },
                Modifier.fillMaxWidth(),
                color = Tok.Fault,
            )
        }
    }
}

/** "At 23:10": whether to stamp the note with the video time. */
@Composable
private fun TimeChip(time: String, on: Boolean, onToggle: () -> Unit) {
    Box(
        Modifier
            .height(56.dp)
            .clip(RoundedCornerShape(Radius.Key))
            .background(if (on) Tok.Primary else quietFill())
            .clickable(role = Role.Switch, onClick = onToggle)
            .semantics { stateDescription = if (on) "On" else "Off"; contentDescription = "Add video time $time to the note" }
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Txt("At $time", Type.Strong.copy(color = if (on) Tok.OnPrimary else Tok.Bone), maxLines = 1)
    }
}
