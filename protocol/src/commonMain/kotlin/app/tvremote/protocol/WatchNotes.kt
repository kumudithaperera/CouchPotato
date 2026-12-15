package app.tvremote.protocol

/**
 * One line in the watch notes. [position] is seconds into the video, or -1.
 * [url] is empty when the note was typed by hand instead of taken from the TV browser.
 */
data class WatchNote(
    val id: Long,
    val show: String,
    val episode: String,
    val text: String,
    val url: String,
    val position: Int,
    val at: Long,
)

/** The notes of one show, newest first. */
data class ShowNotes(val show: String, val notes: List<WatchNote>) {
    val latest: WatchNote get() = notes.first()

    /** The episode of the most recent note that has one. */
    val lastEpisode: String get() = notes.firstOrNull { it.episode.isNotEmpty() }?.episode.orEmpty()

    /** The page of the most recent note that has one, to carry on watching from. */
    val resumeUrl: String get() = notes.firstOrNull { it.url.isNotEmpty() }?.url.orEmpty()
}

/** Groups a newest-first list by show name, ignoring case. Shows are ordered by their latest note. */
fun groupByShow(notes: List<WatchNote>): List<ShowNotes> {
    val groups = LinkedHashMap<String, MutableList<WatchNote>>()
    notes.forEach { groups.getOrPut(it.show.trim().lowercase()) { mutableListOf() }.add(it) }
    return groups.values.map { ShowNotes(it.first().show, it) }
}

/** The most notes kept; the oldest drop off. */
private const val MAX_NOTES = 300

private fun cleanEpisode(raw: String) = normalizeEpisode(cleanLine(raw, MAX_EPISODE))

/** [notes] with a new note on top, or null when there is no show name to file it under. */
fun addNote(notes: List<WatchNote>, show: String, episode: String, text: String, url: String, position: Int, now: Long): List<WatchNote>? {
    val name = cleanLine(show, MAX_SHOW)
    if (name.isEmpty()) return null
    val id = maxOf(now, (notes.maxOfOrNull { it.id } ?: 0L) + 1)
    val note = WatchNote(id, name, cleanEpisode(episode), cleanLine(text, MAX_NOTE_TEXT), url, position.coerceAtLeast(-1), now)
    return (listOf(note) + notes).take(MAX_NOTES)
}

/** [notes] with what was typed changed. When the note was logged, its page and its place in the list stay. */
fun updateNote(notes: List<WatchNote>, id: Long, show: String, episode: String, text: String, position: Int): List<WatchNote> {
    val name = cleanLine(show, MAX_SHOW)
    if (name.isEmpty()) return notes
    return notes.map {
        if (it.id != id) it else it.copy(show = name, episode = cleanEpisode(episode), text = cleanLine(text, MAX_NOTE_TEXT), position = position.coerceAtLeast(-1))
    }
}

/** One note per line, fields split by tabs. The cleaned fields hold neither; the address has them removed here. */
fun encodeNotes(notes: List<WatchNote>): String = notes.joinToString("\n") {
    val url = it.url.filterNot { c -> c.isISOControl() }
    listOf(it.id, it.at, it.position, it.show, it.episode, it.text, url).joinToString("\t")
}

/** Reads [encodeNotes]. A line that doesn't parse is skipped, so one bad note doesn't lose the rest. */
fun decodeNotes(raw: String?): List<WatchNote> = raw.orEmpty().split('\n').mapNotNull { line ->
    val f = line.split('\t')
    if (f.size != 7) return@mapNotNull null
    WatchNote(
        id = f[0].toLongOrNull() ?: return@mapNotNull null,
        at = f[1].toLongOrNull() ?: return@mapNotNull null,
        position = f[2].toIntOrNull() ?: return@mapNotNull null,
        show = f[3],
        episode = f[4],
        text = f[5],
        url = f[6],
    )
}
