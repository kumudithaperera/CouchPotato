package app.tvremote.phone.data

import android.content.Context
import app.tvremote.protocol.WatchNote
import app.tvremote.protocol.addNote
import app.tvremote.protocol.updateNote
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** What has been watched and what was thought of it, newest first, kept in app-private storage on the phone. */
class WatchNotes(context: Context, private val clock: () -> Long = System::currentTimeMillis) {
    private val sp = context.getSharedPreferences("watch_notes", Context.MODE_PRIVATE)
    private val _notes = MutableStateFlow(read())

    val notes: StateFlow<List<WatchNote>> = _notes

    /** Adds a note. Returns null when there is no show name to file it under. */
    fun add(show: String, episode: String, text: String, url: String, position: Int): WatchNote? {
        val list = addNote(_notes.value, show, episode, text, url, position, clock()) ?: return null
        commit(list)
        return list.first()
    }

    /** Changes what was typed. When it was logged, its page and its place in the list stay. */
    fun update(id: Long, show: String, episode: String, text: String, position: Int) {
        val list = updateNote(_notes.value, id, show, episode, text, position)
        if (list != _notes.value) commit(list)
    }

    fun remove(id: Long) {
        val list = _notes.value
        if (list.any { it.id == id }) commit(list.filterNot { it.id == id })
    }

    private fun commit(list: List<WatchNote>) {
        _notes.value = list
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject().put("id", it.id).put("show", it.show).put("ep", it.episode).put("text", it.text)
                    .put("url", it.url).put("pos", it.position).put("at", it.at),
            )
        }
        sp.edit().putString(KEY, arr.toString()).apply()
    }

    private fun read(): List<WatchNote> = runCatching {
        val arr = JSONArray(sp.getString(KEY, "[]"))
        List(arr.length()) { i ->
            arr.getJSONObject(i).let {
                WatchNote(
                    id = it.getLong("id"),
                    show = it.getString("show"),
                    episode = it.optString("ep"),
                    text = it.optString("text"),
                    url = it.optString("url"),
                    position = it.optInt("pos", -1),
                    at = it.optLong("at"),
                )
            }
        }
    }.getOrDefault(emptyList())

    private companion object {
        const val KEY = "notes"
    }
}
