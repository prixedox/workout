package com.martin.workout

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

/** One workout of the user's plan, done in [position] order. Sessions refer to it by [name]. */
@Entity(tableName = "plan_workouts", indices = [Index(value = ["name"], unique = true)])
data class PlanWorkout(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val position: Int,
)

/** An exercise in a workout. [key] is stored on logged sets, so it never changes once created. */
@Entity(
    tableName = "plan_exercises",
    foreignKeys = [ForeignKey(
        entity = PlanWorkout::class,
        parentColumns = ["id"],
        childColumns = ["workoutId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("workoutId")],
)
data class PlanExercise(
    @PrimaryKey val key: String = UUID.randomUUID().toString(),
    val workoutId: Long,
    val position: Int,
    val exercise: String,
    val libraryId: String?,
    val sets: Int = 3,
    val repMin: Int = 8,
    val repMax: Int = 12,
    val supersetWithNext: Boolean = false,
    /** One tip per line. */
    val tips: String = "",
) {
    val tipList: List<String> get() = tips.lines().map { it.trim() }.filter { it.isNotEmpty() }
}

data class Plan(val workouts: List<PlanWorkout>, val exercises: List<PlanExercise>) {
    fun exercisesOf(workoutId: Long): List<PlanExercise> =
        exercises.filter { it.workoutId == workoutId }.sortedBy { it.position }

    fun workoutNamed(name: String): PlanWorkout? = workouts.firstOrNull { it.name == name }
}

/** The workout after [lastName] in plan order, wrapping around; the first one if [lastName] is unknown. */
fun nextWorkoutName(ordered: List<PlanWorkout>, lastName: String?): String? {
    if (ordered.isEmpty()) return null
    val i = ordered.indexOfFirst { it.name == lastName }
    return ordered[(i + 1) % ordered.size].name
}

/** [list] with the item at [index] moved one place by [delta] (-1 up, +1 down), positions renumbered. */
fun moved(list: List<PlanExercise>, index: Int, delta: Int): List<PlanExercise> {
    val target = index + delta
    require(index in list.indices && target in list.indices) { "Cannot move item $index by $delta in a list of ${list.size}." }
    val m = list.toMutableList()
    m[index] = m[target].also { m[target] = m[index] }
    return m.mapIndexed { i, e -> e.copy(position = i) }
}
