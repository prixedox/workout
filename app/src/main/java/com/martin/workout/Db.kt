package com.martin.workout

import android.content.Context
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

/** User edits to a program slot (swapped exercise or changed sets/reps). */
@Entity(tableName = "slot_overrides")
data class SlotOverride(
    @PrimaryKey val slot: String,
    val exercise: String,
    val sets: Int,
    val repMin: Int,
    val repMax: Int,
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

    @Query("SELECT * FROM slot_overrides")
    fun overrides(): Flow<List<SlotOverride>>

    @Upsert
    suspend fun upsertOverride(override: SlotOverride)

    @Query("DELETE FROM slot_overrides WHERE slot = :slot")
    suspend fun deleteOverride(slot: String)

    @Query("SELECT * FROM sessions")
    suspend fun allSessions(): List<Session>

    @Query("SELECT * FROM set_logs")
    suspend fun allSets(): List<SetLog>

    @Query("SELECT * FROM slot_overrides")
    suspend fun allOverrides(): List<SlotOverride>

    @Query("DELETE FROM set_logs")
    suspend fun clearSets()

    @Query("DELETE FROM sessions")
    suspend fun clearSessions()

    @Query("DELETE FROM slot_overrides")
    suspend fun clearOverrides()

    @Insert
    suspend fun insertSessions(sessions: List<Session>)

    @Insert
    suspend fun insertSets(sets: List<SetLog>)

    @Insert
    suspend fun insertOverrides(overrides: List<SlotOverride>)

    /** Replaces everything with [backup] in one transaction, so a failed import leaves the old data intact. */
    @Transaction
    suspend fun replaceAll(backup: Backup) {
        clearSets()
        clearSessions()
        clearOverrides()
        insertSessions(backup.sessions)
        insertSets(backup.sets)
        insertOverrides(backup.overrides)
    }
}

@Database(entities = [Session::class, SetLog::class, SlotOverride::class], version = 1)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): WorkoutDao

    companion object {
        @Volatile
        private var instance: AppDb? = null

        fun get(context: Context): AppDb = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDb::class.java, "workout.db")
                .build().also { instance = it }
        }
    }
}
