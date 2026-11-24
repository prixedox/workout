package com.martin.workout

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

const val REST_SECONDS = 120

/** Double progression: once every set reached the top of the rep range, it's time for more weight. */
fun shouldAddWeight(lastReps: List<Int>, sets: Int, repMax: Int): Boolean =
    lastReps.size >= sets && lastReps.all { it >= repMax }

/** Accepts both "62.5" and the Czech "62,5". */
fun parseWeight(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it >= 0 }

fun parseReps(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it > 0 }

fun formatWeight(kg: Double): String = if (kg % 1.0 == 0.0) kg.toLong().toString() else kg.toString()

fun formatSets(sets: List<SetLog>): String = sets.joinToString(" · ") { "${formatWeight(it.weightKg)}×${it.reps}" }

private val dateFormat = DateTimeFormatter.ofPattern("EEE d MMM yyyy")

fun formatDate(epochMillis: Long): String =
    Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(dateFormat)

/** Total lifted: sum of weight × reps over all logged sets. */
fun volumeKg(sets: List<SetLog>): Double = sets.sumOf { it.weightKg * it.reps }

fun formatDuration(millis: Long): String {
    val minutes = millis / 60_000
    return if (minutes >= 60) "${minutes / 60} h ${minutes % 60} min" else "$minutes min"
}

/** Sessions started in the same Monday-based week as [today]. */
fun sessionsThisWeek(startTimes: List<Long>, today: java.time.LocalDate): Int {
    val monday = today.with(java.time.DayOfWeek.MONDAY)
    return startTimes.count {
        val day = Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate()
        !day.isBefore(monday) && !day.isAfter(monday.plusDays(6))
    }
}

/** Whole kilograms with Czech thousands spaces: "12 450 kg". */
fun formatVolume(kg: Double): String =
    Math.round(kg).toString().reversed().chunked(3).joinToString(" ").reversed() + " kg"
