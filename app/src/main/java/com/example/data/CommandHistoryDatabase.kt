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

@Database(entities = [CommandRecordEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun commandRecordDao(): CommandRecordDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "geme_dark_ai.db"
                ).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
