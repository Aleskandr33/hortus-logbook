package com.hortusapp.hortuslogbook

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Note et date d'une activité modifiée. */
class ActivityDescriptionTest {

    private val plants = listOf("Tomate" to "Marmande", "Basilic" to null)

    @Test
    fun `modifier sans rien changer redonne la meme description`() {
        for (note in listOf("", "Sous serre", "Sous serre\n\nArrosé")) {
            val saved = ActivityDescription.join(note, listOf("Tomate (Marmande)", "Basilic"))
            assertEquals(note, ActivityDescription.note(saved, plants))
        }
    }

    @Test
    fun `noms deja en double, dans un autre ordre ou sans variete`() {
        assertEquals("", ActivityDescription.note("Basilic\n\nBasilic", plants))
        assertEquals("Note", ActivityDescription.note("Note\n\nBasilic, Tomate (Marmande)\n\nTomate", plants))
    }

    @Test
    fun `une note qui cite la plante est gardee`() {
        assertEquals("Tomate au soleil", ActivityDescription.note("Tomate au soleil", plants))
        assertEquals("Carotte", ActivityDescription.note("Carotte", plants))
        assertEquals("Tomate", ActivityDescription.note("Tomate", emptyList()))
    }

    @Test
    fun `changer de jour garde l'heure, sauf pour aujourd'hui`() {
        val zone = ZoneId.of("Europe/Paris")
        fun at(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()
        val now = at("2026-12-27T09:00")
        fun move(from: String, to: String) = DateUtils.moveToDay(at(from), LocalDate.parse(to), now, zone)
        assertEquals(at("2026-12-20T18:30"), move("2026-12-26T18:30", "2026-12-20"))
        // Été / hiver : même heure locale
        assertEquals(at("2026-07-01T18:30"), move("2026-12-26T18:30", "2026-07-01"))
        // Aujourd'hui : jamais plus tard que maintenant, sinon l'activité passerait dans « à faire »
        assertEquals(now, move("2026-12-26T18:30", "2026-12-27"))
        // Même jour : rien ne change
        assertEquals(at("2026-12-27T18:30"), move("2026-12-27T18:30", "2026-12-27"))
    }
}
