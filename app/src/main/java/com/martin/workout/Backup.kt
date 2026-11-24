package com.martin.workout

import org.json.JSONArray
import org.json.JSONObject

data class Backup(val sessions: List<Session>, val sets: List<SetLog>, val overrides: List<SlotOverride>)

private const val BACKUP_APP = "workout"
private const val BACKUP_VERSION = 1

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
    .put("overrides", JSONArray(overrides.map {
        JSONObject().put("slot", it.slot).put("exercise", it.exercise).put("sets", it.sets)
            .put("repMin", it.repMin).put("repMax", it.repMax)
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
    val overrides = root.getJSONArray("overrides").objects().map {
        SlotOverride(
            slot = it.getString("slot"),
            exercise = it.getString("exercise"),
            sets = it.getInt("sets"),
            repMin = it.getInt("repMin"),
            repMax = it.getInt("repMax"),
        )
    }
    return Backup(sessions, sets, overrides)
}
