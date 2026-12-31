package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "command_records")
data class CommandRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val userText: String,
    val aiText: String,
    val timestampMs: Long,
    val modality: String,
    val skillCode: String? = null,
    val skillLabel: String? = null
)

@Entity(tableName = "memory_entries")
data class MemoryEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val type: String,
    val title: String,
    val content: String,
    val source: String,
    val createdAtMs: Long,
    val updatedAtMs: Long
)

@Entity(tableName = "skill_evolutions")
data class SkillEvolutionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val skillId: String,
    val version: String,
    val title: String,
    val summary: String,
    val justification: String,
    val safetyCheckPassed: Boolean,
    val testStatus: String,
    val approvalStatus: String,
    val riskLevel: String,
    val createdAtMs: Long
)

@Dao
interface CommandRecordDao {
    @Query("SELECT * FROM command_records ORDER BY timestampMs DESC LIMIT 200")
    fun observeAll(): Flow<List<CommandRecordEntity>>

    @Query("SELECT * FROM command_records ORDER BY timestampMs DESC LIMIT 200")
    suspend fun getAllOnce(): List<CommandRecordEntity>

    @Query("SELECT * FROM command_records WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): CommandRecordEntity?

    @Query("SELECT COUNT(*) FROM command_records WHERE timestampMs = :timestampMs AND userText = :userText")
    suspend fun countByTimestampAndUserText(timestampMs: Long, userText: String): Int

    @Insert
    suspend fun insert(record: CommandRecordEntity): Long

    @Query("DELETE FROM command_records WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM command_records")
    suspend fun clearAll()
}

@Dao
interface MemoryEntryDao {
    @Query("SELECT * FROM memory_entries ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<MemoryEntryEntity>>

    @Query("SELECT * FROM memory_entries ORDER BY updatedAtMs DESC LIMIT 12")
    suspend fun getRecentForContext(): List<MemoryEntryEntity>

    @Query("SELECT COUNT(*) FROM memory_entries")
    suspend fun count(): Int

    @Insert
    suspend fun insert(entry: MemoryEntryEntity): Long

    @Update
    suspend fun update(entry: MemoryEntryEntity)

    @Query("DELETE FROM memory_entries WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM memory_entries")
    suspend fun clearAll()
}

@Dao
interface SkillEvolutionDao {
    @Query("SELECT * FROM skill_evolutions ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<SkillEvolutionEntity>>

    @Query("SELECT COUNT(*) FROM skill_evolutions")
    suspend fun count(): Int

    @Query("SELECT * FROM skill_evolutions WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): SkillEvolutionEntity?

    @Insert
    suspend fun insert(entity: SkillEvolutionEntity): Long

    @Query("UPDATE skill_evolutions SET testStatus = :testStatus, safetyCheckPassed = :safetyPassed WHERE id = :id")
    suspend fun updateTestResult(id: Long, testStatus: String, safetyPassed: Boolean)

    @Query("UPDATE skill_evolutions SET approvalStatus = :status WHERE id = :id")
    suspend fun updateApprovalStatus(id: Long, status: String)

    @Query("DELETE FROM skill_evolutions WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Database(
    entities = [
        CommandRecordEntity::class,
        MemoryEntryEntity::class,
        SkillEvolutionEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun commandRecordDao(): CommandRecordDao
    abstract fun memoryEntryDao(): MemoryEntryDao
    abstract fun skillEvolutionDao(): SkillEvolutionDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS memory_entries (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        type TEXT NOT NULL,
                        title TEXT NOT NULL,
                        content TEXT NOT NULL,
                        source TEXT NOT NULL,
                        createdAtMs INTEGER NOT NULL,
                        updatedAtMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS skill_evolutions (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        skillId TEXT NOT NULL,
                        version TEXT NOT NULL,
                        title TEXT NOT NULL,
                        summary TEXT NOT NULL,
                        justification TEXT NOT NULL,
                        safetyCheckPassed INTEGER NOT NULL,
                        testStatus TEXT NOT NULL,
                        approvalStatus TEXT NOT NULL,
                        riskLevel TEXT NOT NULL,
                        createdAtMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "geme_dark_ai.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
