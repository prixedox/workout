package com.martin.workout

import org.json.JSONArray
import org.json.JSONObject

data class Backup(val sessions: List<Session>, val sets: List<SetLog>, val plan: Plan)

private const val BACKUP_APP = "workout"
private const val BACKUP_VERSION = 2

fun Backup.toJson(): String = JSONObject()
    .put("app", BACKUP_APP)
    .put("version", BACKUP_VERSION)
    .put("sessions", JSONArray(sessions.map {
        JSONObject().put("id", it.id).put("workout", it.workout).put("startedAt", it.startedAt)
            .put("finishedAt", it.finishedAt ?: JSONObject.NULL)
    }))
    .put("sets", JSONArray(sets.map {
        JSONObject().put("id", it.id).put("sessionId", it.sessionId).put("slot", it.slot)
            .put("exercise", it.exercise).put("setIndex", it.setIndex)
            .put("weightKg", it.weightKg).put("reps", it.reps)
    }))
    .put("workouts", JSONArray(plan.workouts.map {
        JSONObject().put("id", it.id).put("name", it.name).put("position", it.position)
    }))
    .put("exercises", JSONArray(plan.exercises.map {
        JSONObject().put("key", it.key).put("workoutId", it.workoutId).put("position", it.position)
            .put("exercise", it.exercise).put("libraryId", it.libraryId ?: JSONObject.NULL).put("sets", it.sets)
            .put("repMin", it.repMin).put("repMax", it.repMax).put("supersetWithNext", it.supersetWithNext).put("tips", it.tips)
    }))
    .toString(2)

private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }

/** Throws with a readable message if [json] is not a valid backup of this app. */
fun parseBackup(json: String): Backup {
    val root = JSONObject(json)
    require(root.optString("app") == BACKUP_APP) { "Not a Workout backup file (missing \"app\": \"$BACKUP_APP\")." }
    val version = root.getInt("version")
    require(version <= BACKUP_VERSION) { "Backup version $version is newer than this app supports ($BACKUP_VERSION). Update the app." }

    val sessions = root.getJSONArray("sessions").objects().map {
        Session(
            id = it.getLong("id"),
            workout = it.getString("workout"),
            startedAt = it.getLong("startedAt"),
            finishedAt = if (it.isNull("finishedAt")) null else it.getLong("finishedAt"),
        )
    }
    val sessionIds = sessions.map { it.id }.toSet()
    val sets = root.getJSONArray("sets").objects().map {
        SetLog(
            id = it.getLong("id"),
            sessionId = it.getLong("sessionId"),
            slot = it.getString("slot"),
            exercise = it.getString("exercise"),
            setIndex = it.getInt("setIndex"),
            weightKg = it.getDouble("weightKg"),
            reps = it.getInt("reps"),
        ).also { set -> require(set.sessionId in sessionIds) { "Set ${set.id} points to missing session ${set.sessionId}." } }
    }
    return Backup(sessions, sets, if (version == 1) defaultPlan(parseOverrides(root)) else parsePlan(root))
}

private fun parseOverrides(root: JSONObject): List<SlotOverride> = root.getJSONArray("overrides").objects().map {
    SlotOverride(
        slot = it.getString("slot"),
        exercise = it.getString("exercise"),
        sets = it.getInt("sets"),
        repMin = it.getInt("repMin"),
        repMax = it.getInt("repMax"),
    )
}

private fun parsePlan(root: JSONObject): Plan {
    val workouts = root.getJSONArray("workouts").objects().map {
        PlanWorkout(id = it.getLong("id"), name = it.getString("name"), position = it.getInt("position"))
    }
    val workoutIds = workouts.map { it.id }.toSet()
    val exercises = root.getJSONArray("exercises").objects().map {
        PlanExercise(
            key = it.getString("key"),
            workoutId = it.getLong("workoutId"),
            position = it.getInt("position"),
            exercise = it.getString("exercise"),
            libraryId = if (it.isNull("libraryId")) null else it.getString("libraryId"),
            sets = it.getInt("sets"),
            repMin = it.getInt("repMin"),
            repMax = it.getInt("repMax"),
            supersetWithNext = it.getBoolean("supersetWithNext"),
            tips = it.getString("tips"),
        ).also { e -> require(e.workoutId in workoutIds) { "Exercise '${e.exercise}' points to missing workout ${e.workoutId}." } }
    }
    return Plan(workouts, exercises)
}
