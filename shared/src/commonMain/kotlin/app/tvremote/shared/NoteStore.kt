package app.tvremote.shared

import app.tvremote.atv.KeyValueStore
import app.tvremote.protocol.WatchNote
import app.tvremote.protocol.addNote
import app.tvremote.protocol.decodeNotes
import app.tvremote.protocol.encodeNotes
import app.tvremote.protocol.updateNote
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private const val KEY = "watch.notes"

/** What has been watched and what was thought of it, newest first, kept in the app's own settings on the phone. */
internal class NoteStore(private val prefs: KeyValueStore) {
    private val _notes = MutableStateFlow(decodeNotes(prefs.get(KEY)))

    val notes: StateFlow<List<WatchNote>> = _notes

    fun add(show: String, episode: String, text: String, url: String, position: Int) {
        addNote(_notes.value, show, episode, text, url, position, nowMillis())?.let(::commit)
    }

    fun update(id: Long, show: String, episode: String, text: String, position: Int) =
        commit(updateNote(_notes.value, id, show, episode, text, position))

    fun remove(id: Long) = commit(_notes.value.filterNot { it.id == id })

    private fun commit(list: List<WatchNote>) {
        _notes.value = list
        prefs.set(KEY, encodeNotes(list))
    }
}
