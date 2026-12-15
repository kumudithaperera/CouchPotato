package app.tvremote.protocol

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WatchNotesStoreTest {
    private fun add(list: List<WatchNote>, show: String, now: Long = 100) =
        addNote(list, show, "s02e04", "Good\tone", "https://a.example/x", 754, now)

    @Test fun addCleansAndPutsTheNewNoteFirst() {
        val first = add(emptyList(), "Dark")!!
        val both = add(first, "  Severance ")!!
        assertEquals(listOf("Severance", "Dark"), both.map { it.show })
        assertEquals("S2 E4", both[0].episode)
        assertEquals("Good one", both[0].text)
        // Two notes in the same millisecond still get their own ids.
        assertEquals(listOf(101L, 100L), both.map { it.id })
    }

    @Test fun addWithoutAShowNameIsRefused() = assertNull(add(emptyList(), "  "))

    @Test fun updateKeepsWhenAndWhere() {
        val list = add(emptyList(), "Dark")!!
        val changed = updateNote(list, 100, "Dark", "E5", "Better", -1).single()
        assertEquals("E5", changed.episode)
        assertEquals("Better", changed.text)
        assertEquals("https://a.example/x", changed.url)
        assertEquals(100L, changed.at)
        assertEquals(list, updateNote(list, 100, " ", "E5", "Better", -1))
    }

    @Test fun notesSurviveEncodingAndBadLinesAreSkipped() {
        val list = add(add(emptyList(), "Dark")!!, "Severance", now = 200)!!
        assertEquals(list, decodeNotes(encodeNotes(list)))
        assertEquals(list, decodeNotes("rubbish\n" + encodeNotes(list)))
        assertEquals(emptyList(), decodeNotes(null))
        assertEquals(emptyList(), decodeNotes(encodeNotes(emptyList())))
    }
}
