package com.hortusapp.hortuslogbook

import com.hortusapp.hortuslogbook.PeriodTasks.Period
import com.hortusapp.hortuslogbook.PeriodTasks.Sowing
import com.hortusapp.hortuslogbook.PeriodTasks.State
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class PeriodTasksTest {

    private fun d(date: String) = LocalDate.parse(date)
    private fun period(start: String, end: String) = listOf(Period(d("2020-$start"), d("2020-$end")))

    private val marchToJuly = period("03-01", "07-31")

    @Test
    fun `en retard seulement dans les 15 derniers jours`() {
        fun state(date: String) = PeriodTasks.task(marchToJuly, emptyList(), d(date))?.state
        assertNull(state("2026-02-28"))
        assertEquals(State.TODO, state("2026-03-01"))
        assertEquals(State.TODO, state("2026-07-16"))
        assertEquals(State.LATE, state("2026-07-17"))
        assertEquals(State.LATE, state("2026-07-31"))
        assertNull(state("2026-08-01"))
    }

    @Test
    fun `periode courte - pas de retard les 15 premiers jours`() {
        val short = period("04-01", "04-20")
        assertEquals(State.TODO, PeriodTasks.task(short, emptyList(), d("2026-04-10"))?.state)
        assertEquals(State.LATE, PeriodTasks.task(short, emptyList(), d("2026-04-17"))?.state)
    }

    @Test
    fun `fait pour toute la periode, pas pour l'annee suivante`() {
        assertEquals(State.DONE, PeriodTasks.task(marchToJuly, listOf(d("2026-03-05")), d("2026-07-25"))?.state)
        assertEquals("Un peu en avance", State.DONE, PeriodTasks.task(marchToJuly, listOf(d("2026-02-20")), d("2026-03-05"))?.state)
        assertEquals(State.TODO, PeriodTasks.task(marchToJuly, listOf(d("2025-07-20")), d("2026-03-05"))?.state)
        assertEquals("Semis prévu", State.TODO, PeriodTasks.task(marchToJuly, listOf(d("2026-04-20")), d("2026-04-05"))?.state)
    }

    @Test
    fun `periode a cheval sur le nouvel an`() {
        val winter = period("11-15", "02-28")
        assertEquals(Period(d("2025-11-15"), d("2026-02-28")), PeriodTasks.current(winter, d("2026-01-10")))
        assertEquals(Period(d("2026-11-15"), d("2027-02-28")), PeriodTasks.current(winter, d("2026-12-10")))
        assertEquals(State.DONE, PeriodTasks.task(winter, listOf(d("2025-12-01")), d("2026-01-10"))?.state)
        assertNull(PeriodTasks.current(winter, d("2026-06-10")))
    }

    private val planting = period("05-01", "06-30")
    private fun planting(sowings: List<Sowing>, plantings: List<LocalDate>, canBeSown: Boolean = true, on: String = "2026-06-25") =
        PeriodTasks.planting(planting, canBeSown, sowings, plantings, d(on))?.state

    @Test
    fun `plantation seulement pour un semis en attente`() {
        assertNull("Jamais semée", planting(emptyList(), emptyList()))
        assertNull("Semée en place", planting(listOf(Sowing(d("2026-05-02"), onPlot = true)), emptyList()))
        val nursery = Sowing(d("2026-03-10"), onPlot = false)
        assertEquals(State.LATE, planting(listOf(nursery), emptyList()))
        assertEquals(State.TODO, planting(listOf(nursery), emptyList(), on = "2026-05-10"))
        assertEquals(State.DONE, planting(listOf(nursery), listOf(d("2026-05-12"))))
        assertEquals("Plantée l'an dernier", State.TODO, planting(listOf(nursery), listOf(d("2025-05-12")), on = "2026-05-10"))
        assertNull("Semis de l'an dernier", planting(listOf(Sowing(d("2025-03-10"), false)), emptyList()))
    }

    @Test
    fun `une plante qui ne se seme pas est a planter`() {
        assertEquals(State.TODO, planting(emptyList(), emptyList(), canBeSown = false, on = "2026-05-10"))
        assertEquals(State.DONE, planting(emptyList(), listOf(d("2026-05-02")), canBeSown = false, on = "2026-05-10"))
    }

    @Test
    fun `recolte de la culture de la saison`() {
        val parsnip = period("10-01", "03-31")
        assertEquals(State.TODO, PeriodTasks.harvest(parsnip, listOf(d("2026-02-15")), emptyList(), d("2027-01-20"))?.state)
        assertNull("Récolte précédente", PeriodTasks.harvest(parsnip, listOf(d("2025-02-15")), emptyList(), d("2027-01-20")))

        val tomato = period("07-01", "10-15")
        assertNull("Tomates de l'an dernier", PeriodTasks.harvest(tomato, listOf(d("2025-05-10")), emptyList(), d("2026-07-10")))
        assertNull(PeriodTasks.harvest(tomato, emptyList(), emptyList(), d("2026-07-10")))
        assertEquals(State.DONE, PeriodTasks.harvest(tomato, listOf(d("2026-05-10")), listOf(d("2026-07-05")), d("2026-07-10"))?.state)
        assertEquals("Bientôt finie", State.LATE, PeriodTasks.harvest(tomato, listOf(d("2026-05-10")), emptyList(), d("2026-10-05"))?.state)
        assertEquals("Vivace", State.TODO, PeriodTasks.harvest(tomato, null, emptyList(), d("2026-07-10"))?.state)
    }

    @Test
    fun `a venir dans les deux semaines`() {
        fun upcoming(on: String, done: List<LocalDate> = emptyList()) =
            PeriodTasks.withUpcoming(marchToJuly, d(on)) { PeriodTasks.task(marchToJuly, done, it) }
        assertNull(upcoming("2026-02-14"))
        assertEquals(PeriodTasks.Task(State.UPCOMING, Period(d("2026-03-01"), d("2026-07-31"))), upcoming("2026-02-15"))
        assertEquals(State.TODO, upcoming("2026-03-01")?.state)
        assertEquals("Déjà fait en avance", State.DONE, upcoming("2026-02-25", listOf(d("2026-02-24")))?.state)
        // Période de janvier annoncée fin décembre
        val january = period("01-05", "02-10")
        assertEquals(d("2027-01-05"), PeriodTasks.withUpcoming(january, d("2026-12-27")) { PeriodTasks.task(january, emptyList(), it) }?.period?.start)
    }

    @Test
    fun `plantation a venir seulement s'il y a un semis en attente`() {
        fun upcoming(sowings: List<Sowing>) = PeriodTasks.withUpcoming(planting, d("2026-04-25")) {
            PeriodTasks.planting(planting, true, sowings, emptyList(), it)
        }?.state
        assertNull(upcoming(emptyList()))
        assertEquals(State.UPCOMING, upcoming(listOf(Sowing(d("2026-03-10"), onPlot = false))))
    }
}
