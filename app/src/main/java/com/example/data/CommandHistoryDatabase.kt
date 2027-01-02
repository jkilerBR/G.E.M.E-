package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/**
 * Layer 1 (HCMS): Complete, lossless conversation history.
 * Never auto-pruned when sessions grow long; long records can store lossless GZIP payloads.
 */
@Entity(
    tableName = "command_records",
    indices = [
        Index(value = ["timestampMs"]),
        Index(value = ["dedupHash"])
    ]
)
data class CommandRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val userText: String,
    val aiText: String,
    val timestampMs: Long,
    val modality: String,
    val skillCode: String? = null,
    val skillLabel: String? = null,
    val sessionId: String = "default",
    val connectivityMode: String = "ONLINE",
    val compressedPayload: String? = null,
    val dedupHash: String = ""
)

/**
 * Layer 2 (HCMS): Consolidated structured memory linked back to original conversation IDs.
 * Contradictions are tracked via [supersededById] rather than silently deleting prior records.
 */
@Entity(
    tableName = "memory_entries",
    indices = [
        Index(value = ["type"]),
        Index(value = ["updatedAtMs"]),
        Index(value = ["dedupKey"])
    ]
)
data class MemoryEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val type: String,
    val title: String,
    val content: String,
    val source: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val layer: String = "CONSOLIDATED",
    val confidence: String = "CONFIRMED",
    val importance: Int = 3,
    val sourceRecordIds: String = "",
    val supersededById: Long? = null,
    val dedupKey: String = ""
)

@Entity(
    tableName = "skill_evolutions",
    indices = [Index(value = ["createdAtMs"])]
)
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

/**
 * Web Knowledge Consolidation Engine (WKCE) compact local storage.
 */
@Entity(
    tableName = "web_knowledge_entries",
    indices = [
        Index(value = ["contentHash"], unique = true),
        Index(value = ["consultedAtMs"])
    ]
)
data class WebKnowledgeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val query: String,
    val title: String,
    val summary: String,
    val url: String,
    val domain: String,
    val sourceName: String,
    val consultedAtMs: Long,
    val contentHash: String,
    val isVerified: Boolean = true,
    val expiresAtMs: Long,
    val tags: String = ""
)

/**
 * AI Development Engine (AIDE) project registry.
 */
@Entity(
    tableName = "assistant_projects",
    indices = [Index(value = ["updatedAtMs"])]
)
data class AssistantProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val description: String,
    val primaryLanguage: String,
    val status: String,
    val notes: String,
    val fileNamesJson: String = "[]",
    val createdAtMs: Long,
    val updatedAtMs: Long
)

/**
 * Autonomous Task Execution Engine (ATEE) & Dynamic Skill System (DSS) execution ledger.
 */
@Entity(
    tableName = "execution_logs",
    indices = [
        Index(value = ["skillId"]),
        Index(value = ["timestampMs"])
    ]
)
data class ExecutionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val skillId: String,
    val taskTitle: String,
    val phase: String,
    val stepsJson: String = "[]",
    val permissionRequired: Boolean = false,
    val userAuthorized: Boolean = true,
    val resultSummary: String,
    val errorDetail: String? = null,
    val timestampMs: Long
)

/**
 * Offline Intelligence Mode (OIM) local model metadata registry.
 */
@Entity(
    tableName = "local_model_records",
    indices = [Index(value = ["filePath"], unique = true)]
)
data class LocalModelEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val displayName: String,
    val filePath: String,
    val format: String,
    val quantization: String,
    val sizeBytes: Long,
    val estimatedRamMb: Int,
    val contextLength: Int,
    val isSelected: Boolean = false,
    val isAvailable: Boolean = true,
    val sha256Prefix: String = "",
    val lastCheckedAtMs: Long
)

/**
 * Automatic Connectivity Orchestrator (ACO) offline queue for explicitly authorized sync.
 */
@Entity(
    tableName = "pending_sync_queue",
    indices = [Index(value = ["payloadHash"], unique = true)]
)
data class PendingSyncEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val entityType: String,
    val entityId: Long,
    val payloadHash: String,
    val createdAtMs: Long,
    val authorizedByUser: Boolean = false
)

@Dao
interface CommandRecordDao {
    @Query("SELECT * FROM command_records ORDER BY timestampMs DESC LIMIT 200")
    fun observeAll(): Flow<List<CommandRecordEntity>>

    @Query("SELECT * FROM command_records ORDER BY timestampMs DESC")
    suspend fun getAllForBackup(): List<CommandRecordEntity>

    @Query("SELECT * FROM command_records ORDER BY timestampMs DESC LIMIT 200")
    suspend fun getAllOnce(): List<CommandRecordEntity>

    @Query("SELECT * FROM command_records WHERE userText LIKE '%' || :query || '%' OR aiText LIKE '%' || :query || '%' ORDER BY timestampMs DESC LIMIT :limit")
    suspend fun searchByKeyword(query: String, limit: Int = 12): List<CommandRecordEntity>

    @Query("SELECT * FROM command_records WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): CommandRecordEntity?

    @Query("SELECT COUNT(*) FROM command_records")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM command_records WHERE compressedPayload IS NOT NULL AND compressedPayload != ''")
    suspend fun countCompressed(): Int

    @Query("SELECT COUNT(*) FROM command_records WHERE timestampMs = :timestampMs AND userText = :userText")
    suspend fun countByTimestampAndUserText(timestampMs: Long, userText: String): Int

    @Query("SELECT COUNT(*) FROM command_records WHERE dedupHash != '' AND dedupHash = :hash")
    suspend fun countByDedupHash(hash: String): Int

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

    @Query("SELECT * FROM memory_entries ORDER BY updatedAtMs DESC")
    suspend fun getAllOnce(): List<MemoryEntryEntity>

    @Query("SELECT * FROM memory_entries WHERE supersededById IS NULL ORDER BY importance DESC, updatedAtMs DESC LIMIT 24")
    suspend fun getRecentForContext(): List<MemoryEntryEntity>

    @Query("SELECT * FROM memory_entries WHERE supersededById IS NULL AND (title LIKE '%' || :query || '%' OR content LIKE '%' || :query || '%') ORDER BY importance DESC, updatedAtMs DESC LIMIT :limit")
    suspend fun searchByKeyword(query: String, limit: Int = 12): List<MemoryEntryEntity>

    @Query("SELECT * FROM memory_entries WHERE dedupKey != '' AND dedupKey = :dedupKey LIMIT 1")
    suspend fun findByDedupKey(dedupKey: String): MemoryEntryEntity?

    @Query("SELECT * FROM memory_entries WHERE type = :type AND title LIKE :titlePrefix || '%' AND supersededById IS NULL ORDER BY updatedAtMs DESC LIMIT 1")
    suspend fun findLatestByTypeAndTitle(type: String, titlePrefix: String): MemoryEntryEntity?

    @Query("SELECT COUNT(*) FROM memory_entries")
    suspend fun count(): Int

    @Insert
    suspend fun insert(entry: MemoryEntryEntity): Long

    @Update
    suspend fun update(entry: MemoryEntryEntity)

    @Query("UPDATE memory_entries SET supersededById = :newId, confidence = 'CONTRADICTORY' WHERE id = :oldId")
    suspend fun markSuperseded(oldId: Long, newId: Long)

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

@Dao
interface WebKnowledgeDao {
    @Query("SELECT * FROM web_knowledge_entries ORDER BY consultedAtMs DESC")
    fun observeAll(): Flow<List<WebKnowledgeEntity>>

    @Query("SELECT * FROM web_knowledge_entries ORDER BY consultedAtMs DESC")
    suspend fun getAllOnce(): List<WebKnowledgeEntity>

    @Query("SELECT * FROM web_knowledge_entries WHERE title LIKE '%' || :query || '%' OR summary LIKE '%' || :query || '%' OR `query` LIKE '%' || :query || '%' ORDER BY consultedAtMs DESC LIMIT :limit")
    suspend fun searchByKeyword(query: String, limit: Int = 8): List<WebKnowledgeEntity>

    @Query("SELECT COUNT(*) FROM web_knowledge_entries")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: WebKnowledgeEntity): Long

    @Query("DELETE FROM web_knowledge_entries WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM web_knowledge_entries")
    suspend fun clearAll()
}

@Dao
interface AssistantProjectDao {
    @Query("SELECT * FROM assistant_projects ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<AssistantProjectEntity>>

    @Query("SELECT * FROM assistant_projects ORDER BY updatedAtMs DESC")
    suspend fun getAllOnce(): List<AssistantProjectEntity>

    @Query("SELECT * FROM assistant_projects WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AssistantProjectEntity?

    @Query("SELECT COUNT(*) FROM assistant_projects")
    suspend fun count(): Int

    @Insert
    suspend fun insert(project: AssistantProjectEntity): Long

    @Update
    suspend fun update(project: AssistantProjectEntity)

    @Query("DELETE FROM assistant_projects WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ExecutionLogDao {
    @Query("SELECT * FROM execution_logs ORDER BY timestampMs DESC LIMIT 100")
    fun observeAll(): Flow<List<ExecutionLogEntity>>

    @Query("SELECT COUNT(*) FROM execution_logs")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM execution_logs WHERE skillId = :skillId")
    suspend fun countBySkill(skillId: String): Int

    @Query("SELECT * FROM execution_logs WHERE skillId = :skillId ORDER BY timestampMs DESC LIMIT 100")
    suspend fun getBySkill(skillId: String): List<ExecutionLogEntity>

    @Query("SELECT * FROM execution_logs WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ExecutionLogEntity?

    @Insert
    suspend fun insert(log: ExecutionLogEntity): Long

    @Update
    suspend fun update(log: ExecutionLogEntity)

    @Query("UPDATE execution_logs SET phase = :phase, userAuthorized = :authorized, resultSummary = :summary, errorDetail = :error WHERE id = :id")
    suspend fun updateResult(id: Long, phase: String, authorized: Boolean, summary: String, error: String?)
}

@Dao
interface LocalModelDao {
    @Query("SELECT * FROM local_model_records ORDER BY isSelected DESC, lastCheckedAtMs DESC")
    fun observeAll(): Flow<List<LocalModelEntity>>

    @Query("SELECT * FROM local_model_records")
    suspend fun getAllOnce(): List<LocalModelEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(model: LocalModelEntity): Long

    @Query("UPDATE local_model_records SET isSelected = (id = :modelId)")
    suspend fun selectModel(modelId: Long)

    @Query("UPDATE local_model_records SET isSelected = 0")
    suspend fun clearSelection()

    @Query("DELETE FROM local_model_records WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface PendingSyncDao {
    @Query("SELECT * FROM pending_sync_queue ORDER BY createdAtMs ASC")
    suspend fun getAll(): List<PendingSyncEntity>

    @Query("SELECT COUNT(*) FROM pending_sync_queue")
    fun observeCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM pending_sync_queue")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun enqueue(item: PendingSyncEntity): Long

    @Query("DELETE FROM pending_sync_queue WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM pending_sync_queue")
    suspend fun clearAll()
}

@Database(
    entities = [
        CommandRecordEntity::class,
        MemoryEntryEntity::class,
        SkillEvolutionEntity::class,
        WebKnowledgeEntity::class,
        AssistantProjectEntity::class,
        ExecutionLogEntity::class,
        LocalModelEntity::class,
        PendingSyncEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun commandRecordDao(): CommandRecordDao
    abstract fun memoryEntryDao(): MemoryEntryDao
    abstract fun skillEvolutionDao(): SkillEvolutionDao
    abstract fun webKnowledgeDao(): WebKnowledgeDao
    abstract fun assistantProjectDao(): AssistantProjectDao
    abstract fun executionLogDao(): ExecutionLogDao
    abstract fun localModelDao(): LocalModelDao
    abstract fun pendingSyncDao(): PendingSyncDao

    companion object {
        const val DATABASE_NAME = "geme_dark_ai.db"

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

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Enhance Layer 1: command_records (preserve all existing rows)
                db.execSQL("ALTER TABLE command_records ADD COLUMN sessionId TEXT NOT NULL DEFAULT 'default'")
                db.execSQL("ALTER TABLE command_records ADD COLUMN connectivityMode TEXT NOT NULL DEFAULT 'ONLINE'")
                db.execSQL("ALTER TABLE command_records ADD COLUMN compressedPayload TEXT")
                db.execSQL("ALTER TABLE command_records ADD COLUMN dedupHash TEXT NOT NULL DEFAULT ''")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_command_records_timestampMs ON command_records(timestampMs)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_command_records_dedupHash ON command_records(dedupHash)")

                // Enhance Layer 2: memory_entries (preserve all existing rows)
                db.execSQL("ALTER TABLE memory_entries ADD COLUMN layer TEXT NOT NULL DEFAULT 'CONSOLIDATED'")
                db.execSQL("ALTER TABLE memory_entries ADD COLUMN confidence TEXT NOT NULL DEFAULT 'CONFIRMED'")
                db.execSQL("ALTER TABLE memory_entries ADD COLUMN importance INTEGER NOT NULL DEFAULT 3")
                db.execSQL("ALTER TABLE memory_entries ADD COLUMN sourceRecordIds TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE memory_entries ADD COLUMN supersededById INTEGER")
                db.execSQL("ALTER TABLE memory_entries ADD COLUMN dedupKey TEXT NOT NULL DEFAULT ''")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_memory_entries_type ON memory_entries(type)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_memory_entries_updatedAtMs ON memory_entries(updatedAtMs)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_memory_entries_dedupKey ON memory_entries(dedupKey)")

                db.execSQL("CREATE INDEX IF NOT EXISTS index_skill_evolutions_createdAtMs ON skill_evolutions(createdAtMs)")

                // WKCE table
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS web_knowledge_entries (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `query` TEXT NOT NULL,
                        title TEXT NOT NULL,
                        summary TEXT NOT NULL,
                        url TEXT NOT NULL,
                        domain TEXT NOT NULL,
                        sourceName TEXT NOT NULL,
                        consultedAtMs INTEGER NOT NULL,
                        contentHash TEXT NOT NULL,
                        isVerified INTEGER NOT NULL,
                        expiresAtMs INTEGER NOT NULL,
                        tags TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_web_knowledge_entries_contentHash ON web_knowledge_entries(contentHash)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_web_knowledge_entries_consultedAtMs ON web_knowledge_entries(consultedAtMs)")

                // AIDE projects table
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS assistant_projects (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        description TEXT NOT NULL,
                        primaryLanguage TEXT NOT NULL,
                        status TEXT NOT NULL,
                        notes TEXT NOT NULL,
                        fileNamesJson TEXT NOT NULL,
                        createdAtMs INTEGER NOT NULL,
                        updatedAtMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_assistant_projects_updatedAtMs ON assistant_projects(updatedAtMs)")

                // ATEE / DSS execution logs
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS execution_logs (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        skillId TEXT NOT NULL,
                        taskTitle TEXT NOT NULL,
                        phase TEXT NOT NULL,
                        stepsJson TEXT NOT NULL,
                        permissionRequired INTEGER NOT NULL,
                        userAuthorized INTEGER NOT NULL,
                        resultSummary TEXT NOT NULL,
                        errorDetail TEXT,
                        timestampMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_execution_logs_skillId ON execution_logs(skillId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_execution_logs_timestampMs ON execution_logs(timestampMs)")

                // OIM local models
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS local_model_records (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        displayName TEXT NOT NULL,
                        filePath TEXT NOT NULL,
                        format TEXT NOT NULL,
                        quantization TEXT NOT NULL,
                        sizeBytes INTEGER NOT NULL,
                        estimatedRamMb INTEGER NOT NULL,
                        contextLength INTEGER NOT NULL,
                        isSelected INTEGER NOT NULL,
                        isAvailable INTEGER NOT NULL,
                        sha256Prefix TEXT NOT NULL,
                        lastCheckedAtMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_local_model_records_filePath ON local_model_records(filePath)")

                // ACO pending sync queue
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS pending_sync_queue (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        entityType TEXT NOT NULL,
                        entityId INTEGER NOT NULL,
                        payloadHash TEXT NOT NULL,
                        createdAtMs INTEGER NOT NULL,
                        authorizedByUser INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_pending_sync_queue_payloadHash ON pending_sync_queue(payloadHash)")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
