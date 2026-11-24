package com.martin.workout

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "sessions")
data class Session(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workout: String,
    val startedAt: Long,
    val finishedAt: Long? = null,
)

@Entity(
    tableName = "set_logs",
    foreignKeys = [ForeignKey(
        entity = Session::class,
        parentColumns = ["id"],
        childColumns = ["sessionId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("sessionId"), Index("exercise")],
)
data class SetLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val slot: String,
    val exercise: String,
    val setIndex: Int,
    val weightKg: Double,
    val reps: Int,
)

data class WeightPoint(val date: Long, val weight: Double)

data class SessionSummary(
    val id: Long,
    val workout: String,
    val startedAt: Long,
    val finishedAt: Long?,
    val setCount: Int,
)

@Dao
interface WorkoutDao {
    @Insert
    suspend fun insertSession(session: Session): Long

    @Query("SELECT * FROM sessions WHERE finishedAt IS NULL ORDER BY startedAt DESC LIMIT 1")
    fun openSession(): Flow<Session?>

    @Query("SELECT * FROM sessions WHERE finishedAt IS NOT NULL ORDER BY startedAt DESC LIMIT 1")
    fun lastFinished(): Flow<Session?>

    @Query("SELECT * FROM sessions WHERE id = :id")
    fun session(id: Long): Flow<Session?>

    @Query("UPDATE sessions SET finishedAt = :at WHERE id = :id")
    suspend fun finish(id: Long, at: Long)

    @Query("DELETE FROM set_logs WHERE sessionId = :id")
    suspend fun deleteSetsOf(id: Long)

    @Query("DELETE FROM sessions WHERE id = :id")
    suspend fun deleteSessionRow(id: Long)

    @Transaction
    suspend fun deleteSession(id: Long) {
        deleteSetsOf(id)
        deleteSessionRow(id)
    }

    @Query(
        """SELECT s.id, s.workout, s.startedAt, s.finishedAt, COUNT(l.id) AS setCount
           FROM sessions s LEFT JOIN set_logs l ON l.sessionId = s.id
           WHERE s.finishedAt IS NOT NULL GROUP BY s.id ORDER BY s.startedAt DESC"""
    )
    fun history(): Flow<List<SessionSummary>>

    @Query("SELECT * FROM set_logs WHERE sessionId = :sessionId ORDER BY slot, setIndex")
    fun setsFor(sessionId: Long): Flow<List<SetLog>>

    /** Sets of [exercise] from the most recent other session that logged it. */
    @Query(
        """SELECT * FROM set_logs WHERE exercise = :exercise AND sessionId = (
             SELECT l.sessionId FROM set_logs l JOIN sessions s ON s.id = l.sessionId
             WHERE l.exercise = :exercise AND l.sessionId != :excludeSessionId
             ORDER BY s.startedAt DESC LIMIT 1)
           ORDER BY setIndex"""
    )
    suspend fun previousSets(exercise: String, excludeSessionId: Long): List<SetLog>

    @Insert
    suspend fun insertSet(set: SetLog): Long

    @Query("DELETE FROM set_logs WHERE id = :id")
    suspend fun deleteSet(id: Long)

    @Query("SELECT DISTINCT exercise FROM set_logs ORDER BY exercise")
    fun loggedExercises(): Flow<List<String>>

    @Query(
        """SELECT s.startedAt AS date, MAX(l.weightKg) AS weight
           FROM set_logs l JOIN sessions s ON s.id = l.sessionId
           WHERE l.exercise = :exercise GROUP BY s.id ORDER BY s.startedAt"""
    )
    fun weightHistory(exercise: String): Flow<List<WeightPoint>>

    @Query("SELECT * FROM plan_workouts ORDER BY position")
    fun planWorkouts(): Flow<List<PlanWorkout>>

    @Query("SELECT * FROM plan_exercises ORDER BY workoutId, position")
    fun planExercises(): Flow<List<PlanExercise>>

    @Query("SELECT * FROM plan_exercises WHERE `key` = :key")
    fun planExercise(key: String): Flow<PlanExercise?>

    @Insert
    suspend fun insertWorkout(workout: PlanWorkout): Long

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM plan_workouts")
    suspend fun nextWorkoutPosition(): Int

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM plan_exercises WHERE workoutId = :workoutId")
    suspend fun nextExercisePosition(workoutId: Long): Int

    @Query("UPDATE plan_workouts SET name = :name WHERE id = :id")
    suspend fun setWorkoutName(id: Long, name: String)

    @Query("UPDATE sessions SET workout = :newName WHERE workout = :oldName")
    suspend fun renameSessions(oldName: String, newName: String)

    /** Renames the workout and its past sessions together, so history and "next up" keep following it. */
    @Transaction
    suspend fun renameWorkout(workout: PlanWorkout, name: String) {
        setWorkoutName(workout.id, name)
        renameSessions(workout.name, name)
    }

    @Query("DELETE FROM plan_workouts WHERE id = :id")
    suspend fun deleteWorkout(id: Long)

    @Upsert
    suspend fun upsertExercise(exercise: PlanExercise)

    @Upsert
    suspend fun upsertExercises(exercises: List<PlanExercise>)

    @Query("DELETE FROM plan_exercises WHERE `key` = :key")
    suspend fun deleteExercise(key: String)

    @Query("SELECT * FROM sessions")
    suspend fun allSessions(): List<Session>

    @Query("SELECT * FROM set_logs")
    suspend fun allSets(): List<SetLog>

    @Query("SELECT * FROM plan_workouts")
    suspend fun allPlanWorkouts(): List<PlanWorkout>

    @Query("SELECT * FROM plan_exercises")
    suspend fun allPlanExercises(): List<PlanExercise>

    @Query("DELETE FROM set_logs")
    suspend fun clearSets()

    @Query("DELETE FROM sessions")
    suspend fun clearSessions()

    @Query("DELETE FROM plan_exercises")
    suspend fun clearPlanExercises()

    @Query("DELETE FROM plan_workouts")
    suspend fun clearPlanWorkouts()

    @Insert
    suspend fun insertSessions(sessions: List<Session>)

    @Insert
    suspend fun insertSets(sets: List<SetLog>)

    @Insert
    suspend fun insertPlanWorkouts(workouts: List<PlanWorkout>)

    @Insert
    suspend fun insertPlanExercises(exercises: List<PlanExercise>)

    /** Replaces everything with [backup] in one transaction, so a failed import leaves the old data intact. */
    @Transaction
    suspend fun replaceAll(backup: Backup) {
        clearSets()
        clearSessions()
        clearPlanExercises()
        clearPlanWorkouts()
        insertSessions(backup.sessions)
        insertSets(backup.sets)
        insertPlanWorkouts(backup.plan.workouts)
        insertPlanExercises(backup.plan.exercises)
    }
}

@Database(entities = [Session::class, SetLog::class, PlanWorkout::class, PlanExercise::class], version = 2)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): WorkoutDao

    companion object {
        @Volatile
        private var instance: AppDb? = null

        fun get(context: Context): AppDb = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDb::class.java, "workout.db")
                .addMigrations(MIGRATION_1_2)
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) = insertPlan(db, defaultPlan())
                })
                .build().also { instance = it }
        }
    }
}

private fun insertPlan(db: SupportSQLiteDatabase, plan: Plan) {
    plan.workouts.forEach { w ->
        db.insert("plan_workouts", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
            put("id", w.id); put("name", w.name); put("position", w.position)
        })
    }
    plan.exercises.forEach { e ->
        db.insert("plan_exercises", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
            put("key", e.key); put("workoutId", e.workoutId); put("position", e.position); put("exercise", e.exercise)
            put("libraryId", e.libraryId); put("sets", e.sets); put("repMin", e.repMin); put("repMax", e.repMax)
            put("supersetWithNext", if (e.supersetWithNext) 1 else 0); put("tips", e.tips)
        })
    }
}

/** Version 1 had a fixed program plus per-slot overrides; version 2 stores the whole plan, seeded from both. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        CREATE_PLAN_SQL.forEach { db.execSQL(it) }
        val overrides = db.query("SELECT slot, exercise, sets, repMin, repMax FROM slot_overrides").use { c ->
            generateSequence { if (c.moveToNext()) SlotOverride(c.getString(0), c.getString(1), c.getInt(2), c.getInt(3), c.getInt(4)) else null }.toList()
        }
        insertPlan(db, defaultPlan(overrides))
        db.execSQL("DROP TABLE slot_overrides")
    }
}

// Copied from schemas/com.martin.workout.AppDb/2.json; Room checks the result against it on open.
private val CREATE_PLAN_SQL = listOf(
    "CREATE TABLE IF NOT EXISTS `plan_workouts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `position` INTEGER NOT NULL)",
    "CREATE UNIQUE INDEX IF NOT EXISTS `index_plan_workouts_name` ON `plan_workouts` (`name`)",
    "CREATE TABLE IF NOT EXISTS `plan_exercises` (`key` TEXT NOT NULL, `workoutId` INTEGER NOT NULL, `position` INTEGER NOT NULL, `exercise` TEXT NOT NULL, `libraryId` TEXT, `sets` INTEGER NOT NULL, `repMin` INTEGER NOT NULL, `repMax` INTEGER NOT NULL, `supersetWithNext` INTEGER NOT NULL, `tips` TEXT NOT NULL, PRIMARY KEY(`key`), FOREIGN KEY(`workoutId`) REFERENCES `plan_workouts`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
    "CREATE INDEX IF NOT EXISTS `index_plan_exercises_workoutId` ON `plan_exercises` (`workoutId`)",
)
