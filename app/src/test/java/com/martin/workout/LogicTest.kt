package com.martin.workout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicTest {
    @Test
    fun rotationGoesABCAndStartsAtA() {
        assertEquals("A", nextWorkoutKey(null))
        assertEquals("B", nextWorkoutKey("A"))
        assertEquals("C", nextWorkoutKey("B"))
        assertEquals("A", nextWorkoutKey("C"))
    }

    @Test
    fun addWeightOnlyWhenEverySetHitTopOfRange() {
        assertTrue(shouldAddWeight(listOf(12, 12, 13), sets = 3, repMax = 12))
        assertFalse(shouldAddWeight(listOf(12, 12, 11), sets = 3, repMax = 12))
        assertFalse(shouldAddWeight(listOf(12, 12), sets = 3, repMax = 12))
        assertFalse(shouldAddWeight(emptyList(), sets = 3, repMax = 12))
    }

    @Test
    fun parsesCzechDecimalCommaAndRejectsGarbage() {
        assertEquals(62.5, parseWeight("62,5")!!, 0.0)
        assertEquals(0.0, parseWeight("0")!!, 0.0)
        assertNull(parseWeight("-5"))
        assertNull(parseWeight("abc"))
        assertNull(parseReps("0"))
        assertEquals(8, parseReps(" 8 "))
    }

    @Test
    fun overridesReplaceSlotButKeepTips() {
        val slots = effectiveSlots("C", listOf(SlotOverride("C3", "Dumbbell Step-Up", 3, 8, 12)))
        val swapped = slots.first { it.id == "C3" }
        assertEquals("Dumbbell Step-Up", swapped.exercise)
        assertEquals(8, swapped.repMin)
        assertTrue(swapped.tips.isNotEmpty())
        assertEquals("Leg Extension", slots.first { it.id == "C4" }.exercise)
    }

    @Test
    fun programMatchesVideoPlanCard() {
        assertEquals(listOf("A", "B", "C"), PROGRAM.map { it.key })
        assertEquals(listOf(6, 6, 7), PROGRAM.map { it.slots.size })
        assertEquals(PROGRAM.flatMap { it.slots }.size, PROGRAM.flatMap { it.slots }.map { it.id }.toSet().size)
    }

    @Test
    fun backupRoundTripsAndRejectsOrphanSets() {
        val backup = Backup(
            sessions = listOf(Session(1, "A", 1000, 2000), Session(2, "B", 3000, null)),
            sets = listOf(SetLog(5, 1, "A1", "Incline Dumbbell Press", 0, 22.5, 10)),
            overrides = listOf(SlotOverride("C3", "Dumbbell Step-Up", 3, 8, 12)),
        )
        assertEquals(backup, parseBackup(backup.toJson()))

        val orphan = backup.copy(sets = listOf(SetLog(6, 99, "A1", "X", 0, 1.0, 1)))
        val error = runCatching { parseBackup(orphan.toJson()) }.exceptionOrNull()
        assertTrue(error?.message.orEmpty().contains("missing session 99"))
    }

    @Test
    fun volumeAndWeekCount() {
        assertEquals(22.5 * 10 + 20 * 8, volumeKg(listOf(SetLog(1, 1, "A1", "X", 0, 22.5, 10), SetLog(2, 1, "A1", "X", 1, 20.0, 8))), 1e-9)
        val zone = java.time.ZoneId.systemDefault()
        fun at(d: String) = java.time.LocalDate.parse(d).atTime(18, 0).atZone(zone).toInstant().toEpochMilli()
        // Week of Mon 2026-11-23 .. Sun 2026-11-29
        assertEquals(2, sessionsThisWeek(listOf(at("2026-11-22"), at("2026-11-23"), at("2026-11-29"), at("2026-11-30")), java.time.LocalDate.parse("2026-11-25")))
        assertEquals("1 h 5 min", formatDuration(65 * 60_000L))
    }
}
