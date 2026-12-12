package com.yourai.app.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity
data class ConversationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val updatedAt: Long,
    val summary: String? = null,
)

@Entity(
    foreignKeys = [ForeignKey(
        entity = ConversationEntity::class, parentColumns = ["id"],
        childColumns = ["convId"], onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("convId")]
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val convId: Long,
    val role: String,
    val text: String,
    val steps: String? = null,
    val ts: Long,
)

@Entity
data class MemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val ts: Long,
)

@Dao
interface ChatDao {
    @Query("SELECT * FROM ConversationEntity ORDER BY updatedAt DESC")
    fun conversations(): Flow<List<ConversationEntity>>
    @Query("SELECT * FROM ConversationEntity ORDER BY updatedAt ASC")
    suspend fun conversationsOldestFirst(): List<ConversationEntity>
    @Query("SELECT * FROM ConversationEntity WHERE summary IS NOT NULL ORDER BY updatedAt DESC LIMIT 3")
    suspend fun recentSummaries(): List<ConversationEntity>
    @Insert suspend fun insertConversation(c: ConversationEntity): Long
    @Update suspend fun updateConversation(c: ConversationEntity)
    @Query("SELECT * FROM ConversationEntity WHERE id = :id") suspend fun conversation(id: Long): ConversationEntity?
    @Query("DELETE FROM ConversationEntity WHERE id = :id") suspend fun deleteConversation(id: Long)
    @Query("DELETE FROM ConversationEntity") suspend fun deleteAllConversations()

    @Insert suspend fun insertMessage(m: MessageEntity): Long
    @Query("SELECT * FROM MessageEntity WHERE convId = :id ORDER BY id") suspend fun messages(id: Long): List<MessageEntity>

    @Query("SELECT * FROM MemoryEntity ORDER BY ts DESC") fun memoriesFlow(): Flow<List<MemoryEntity>>
    @Query("SELECT * FROM MemoryEntity ORDER BY ts DESC") suspend fun memories(): List<MemoryEntity>
    @Query("SELECT COUNT(*) FROM MemoryEntity") suspend fun memoryCount(): Int
    @Insert suspend fun insertMemory(m: MemoryEntity): Long
    @Query("DELETE FROM MemoryEntity WHERE id = :id") suspend fun deleteMemory(id: Long)
    @Query("DELETE FROM MemoryEntity") suspend fun deleteAllMemories()
}

@Database(
    entities = [ConversationEntity::class, MessageEntity::class, MemoryEntity::class],
    version = 1, exportSchema = false
)
abstract class AppDb : RoomDatabase() { abstract fun dao(): ChatDao }
