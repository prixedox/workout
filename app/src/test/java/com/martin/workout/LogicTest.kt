package com.martin.workout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicTest {
    @Test
    fun rotationFollowsPlanOrderAndWraps() {
        val plan = listOf(PlanWorkout(1, "A", 0), PlanWorkout(2, "B", 1), PlanWorkout(3, "Legs", 2))
        assertEquals("A", nextWorkoutName(plan, null))
        assertEquals("B", nextWorkoutName(plan, "A"))
        assertEquals("Legs", nextWorkoutName(plan, "B"))
        assertEquals("A", nextWorkoutName(plan, "Legs"))
        assertEquals("A", nextWorkoutName(plan, "deleted workout"))
        assertNull(nextWorkoutName(emptyList(), "A"))
    }

    @Test
    fun moveSwapsNeighboursAndRenumbers() {
        val list = listOf("x", "y", "z").mapIndexed { i, n -> PlanExercise(key = n, workoutId = 1, position = i, exercise = n, libraryId = null) }
        val down = moved(list, 0, 1)
        assertEquals(listOf("y", "x", "z"), down.map { it.key })
        assertEquals(listOf(0, 1, 2), down.map { it.position })
        assertTrue(runCatching { moved(list, 2, 1) }.isFailure)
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
        val plan = defaultPlan(listOf(SlotOverride("C3", "Dumbbell Step-Up", 3, 8, 12)))
        val swapped = plan.exercises.first { it.key == "C3" }
        assertEquals("Dumbbell Step-Up", swapped.exercise)
        assertEquals(8, swapped.repMin)
        assertNull("swapped exercise must not show the hip-thrust picture", swapped.libraryId)
        assertTrue(swapped.tipList.isNotEmpty())
        val c4 = plan.exercises.first { it.key == "C4" }
        assertEquals("Leg Extension", c4.exercise)
        assertEquals("Leg_Extensions", c4.libraryId)
        assertEquals(listOf("C1", "C2", "C3", "C4", "C5", "C6", "C7"), plan.exercisesOf(3).map { it.key })
    }

    @Test
    fun programMatchesVideoPlanCard() {
        assertEquals(listOf("A", "B", "C"), PROGRAM.map { it.key })
        assertEquals(listOf(6, 6, 7), PROGRAM.map { it.slots.size })
        assertEquals(PROGRAM.flatMap { it.slots }.size, PROGRAM.flatMap { it.slots }.map { it.id }.toSet().size)
    }

    @Test
    fun libraryParsesAndCoversEveryProgramExercise() {
        val lib = parseLibrary(java.io.File("src/main/assets/exercises.json").readText())
        assertTrue(lib.exercises.size > 800)
        PROGRAM.flatMap { it.slots }.forEach { slot ->
            val entry = lib[slot.libraryId]
            assertTrue("${slot.exercise} -> ${slot.libraryId} missing from library", entry != null && entry.images.isNotEmpty())
        }
        assertTrue(lib.search("dumbbell press", "chest").any { it.id == "Incline_Dumbbell_Press" })
        assertTrue(lib.search("dumbbell press", "quadriceps").none { it.id == "Incline_Dumbbell_Press" })
        assertTrue(lib.imageUrl("A/0.jpg").endsWith("/${lib.commit}/exercises/A/0.jpg"))
    }

    @Test
    fun backupRoundTripsAndRejectsOrphanSets() {
        val backup = Backup(
            sessions = listOf(Session(1, "A", 1000, 2000), Session(2, "B", 3000, null)),
            sets = listOf(SetLog(5, 1, "A1", "Incline Dumbbell Press", 0, 22.5, 10)),
            plan = defaultPlan(listOf(SlotOverride("C3", "Dumbbell Step-Up", 3, 8, 12))),
        )
        assertEquals(backup, parseBackup(backup.toJson()))

        val orphan = backup.copy(sets = listOf(SetLog(6, 99, "A1", "X", 0, 1.0, 1)))
        val error = runCatching { parseBackup(orphan.toJson()) }.exceptionOrNull()
        assertTrue(error?.message.orEmpty().contains("missing session 99"))
    }

    @Test
    fun versionOneBackupBecomesDefaultPlanWithOverrides() {
        val v1 = """{"app":"workout","version":1,"sessions":[],"sets":[],
            "overrides":[{"slot":"A2","exercise":"Hack Squat","sets":4,"repMin":6,"repMax":10}]}"""
        val plan = parseBackup(v1).plan
        assertEquals(listOf("A", "B", "C"), plan.workouts.map { it.name })
        assertEquals("Hack Squat", plan.exercises.first { it.key == "A2" }.exercise)
        assertEquals(4, plan.exercises.first { it.key == "A2" }.sets)
    }

    @Test
    fun volumeAndWeekCount() {
        assertEquals(22.5 * 10 + 20 * 8, volumeKg(listOf(SetLog(1, 1, "A1", "X", 0, 22.5, 10), SetLog(2, 1, "A1", "X", 1, 20.0, 8))), 1e-9)
        val zone = java.time.ZoneId.systemDefault()
        fun at(d: String) = java.time.LocalDate.parse(d).atTime(18, 0).atZone(zone).toInstant().toEpochMilli()
        // Week of Mon 2026-11-23 .. Sun 2026-11-29
        assertEquals(2, sessionsThisWeek(listOf(at("2026-11-22"), at("2026-11-23"), at("2026-11-29"), at("2026-11-30")), java.time.LocalDate.parse("2026-11-25")))
        assertEquals("1 h 5 min", formatDuration(65 * 60_000L))
        assertEquals("12 450 kg", formatVolume(12449.6))
        assertEquals("950 kg", formatVolume(950.0))
    }
}
