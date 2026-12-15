package com.thirai.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PatientDao {
    @Insert suspend fun insert(p: Patient): Long
    @Update suspend fun update(p: Patient)
    @Query("SELECT * FROM patient ORDER BY createdAt DESC") fun watch(): Flow<List<Patient>>
    @Query("SELECT * FROM patient ORDER BY createdAt DESC") suspend fun all(): List<Patient>
    @Query("SELECT * FROM patient WHERE id = :id") suspend fun get(id: Long): Patient?
    @Query("SELECT * FROM patient WHERE id = :id") fun watchOne(id: Long): Flow<Patient?>
}

@Dao
interface DoseDao {
    @Insert suspend fun insert(d: Dose): Long
    @Query("SELECT * FROM dose WHERE active = 1") fun watchActive(): Flow<List<Dose>>
    @Query("SELECT * FROM dose WHERE active = 1") suspend fun active(): List<Dose>
    @Query("SELECT * FROM dose WHERE patientId = :pid AND active = 1") suspend fun activeFor(pid: Long): List<Dose>
    @Query("SELECT * FROM dose WHERE patientId = :pid AND active = 1") fun watchActiveFor(pid: Long): Flow<List<Dose>>
    @Query("SELECT * FROM dose WHERE id = :id") suspend fun get(id: Long): Dose?
    @Query("UPDATE dose SET active = 0 WHERE patientId = :pid") suspend fun retire(pid: Long)
    @Query("UPDATE dose SET active = 0 WHERE active = 1") suspend fun retireAll(): Int
}

@Dao
interface DoseLogDao {
    /** IGNORE keeps the first record of an occurrence, so a dose can never be logged twice. */
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(l: DoseLog): Long
    @Query("SELECT * FROM dose_log WHERE scheduledAt >= :since ORDER BY scheduledAt") fun watchSince(since: Long): Flow<List<DoseLog>>
    @Query("SELECT * FROM dose_log WHERE status = 'PENDING' ORDER BY scheduledAt, patientId, id") suspend fun pending(): List<DoseLog>
    @Query("SELECT * FROM dose_log WHERE doseId = :doseId ORDER BY scheduledAt DESC LIMIT :n") suspend fun lastFor(doseId: Long, n: Int): List<DoseLog>
    @Query("SELECT scheduledAt FROM dose_log WHERE doseId = :doseId AND scheduledAt >= :since") suspend fun times(doseId: Long, since: Long): List<Long>
    @Query("UPDATE dose_log SET status = :status, updatedAt = :at WHERE id = :id AND status = 'PENDING'")
    suspend fun close(id: Long, status: LogStatus, at: Long): Int
    @Query("DELETE FROM dose_log WHERE simulated = 1 AND status = 'PENDING'") suspend fun clearSimulatedPending()
    @Query("DELETE FROM dose_log WHERE status = 'PENDING' AND patientId = :pid") suspend fun clearPending(pid: Long)
    @Query("DELETE FROM dose_log WHERE status = 'PENDING'") suspend fun clearAllPending()
}

@Dao
interface AttentionDao {
    @Insert suspend fun insert(a: Attention): Long
    @Query("SELECT * FROM attention WHERE resolvedAt IS NULL ORDER BY createdAt DESC") fun watchOpen(): Flow<List<Attention>>
    @Query("SELECT * FROM attention WHERE resolvedAt IS NULL AND patientId = :pid ORDER BY createdAt DESC") fun watchOpenFor(pid: Long): Flow<List<Attention>>
    @Query("SELECT * FROM attention WHERE id = :id") suspend fun get(id: Long): Attention?
    @Query("SELECT COUNT(*) FROM attention WHERE resolvedAt IS NULL AND patientId = :pid AND issue = :issue AND detail = :detail")
    suspend fun openCount(pid: Long, issue: Issue, detail: String): Int
    @Query("UPDATE attention SET resolvedAt = :at WHERE id = :id") suspend fun resolve(id: Long, at: Long)
    @Query("UPDATE attention SET resolvedAt = :at WHERE patientId = :pid AND issue = :issue AND resolvedAt IS NULL")
    suspend fun resolveAll(pid: Long, issue: Issue, at: Long)
}

@Dao
interface AuditDao {
    @Insert suspend fun insert(a: Audit): Long
    @Query("SELECT * FROM audit ORDER BY id DESC LIMIT 500") fun watch(): Flow<List<Audit>>
    @Query("SELECT * FROM audit ORDER BY id") suspend fun all(): List<Audit>
}

@Dao
interface AccountDao {
    @Insert suspend fun insert(a: Account): Long
    @Update suspend fun update(a: Account)
    @Query("SELECT * FROM account WHERE id = :id") suspend fun get(id: Long): Account?
    @Query("SELECT * FROM account ORDER BY role, name") fun watch(): Flow<List<Account>>
    @Query("SELECT COUNT(*) FROM account WHERE role = :role") suspend fun count(role: Role): Int
    @Query("SELECT * FROM account WHERE role = 'GUARDIAN' AND patientId = :pid LIMIT 1") suspend fun guardianFor(pid: Long): Account?
    @Query("SELECT * FROM account WHERE username = :username LIMIT 1") suspend fun byUsername(username: String): Account?
}

@Database(entities = [Patient::class, Dose::class, DoseLog::class, Attention::class, Audit::class, Account::class], version = 4, exportSchema = true)
abstract class ThiraiDb : RoomDatabase() {
    abstract fun patients(): PatientDao
    abstract fun doses(): DoseDao
    abstract fun logs(): DoseLogDao
    abstract fun attention(): AttentionDao
    abstract fun audit(): AuditDao
    abstract fun accounts(): AccountDao

    companion object {
        @Volatile private var instance: ThiraiDb? = null
        fun get(context: Context): ThiraiDb = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, ThiraiDb::class.java, "thirai.db").addMigrations(*Migrations.ALL).build().also { instance = it }
        }
    }
}
