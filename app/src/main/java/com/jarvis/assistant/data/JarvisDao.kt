package com.jarvis.assistant.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface JarvisDao {

    // Conversations
    @Query("SELECT * FROM conversation_sessions ORDER BY updatedAt DESC")
    fun observeSessions(): Flow<List<ConversationSession>>

    @Query("SELECT * FROM conversation_sessions WHERE title LIKE '%' || :query || '%' ORDER BY updatedAt DESC")
    fun searchSessions(query: String): Flow<List<ConversationSession>>

    @Query(
        """
        SELECT DISTINCT s.* FROM conversation_sessions s
        LEFT JOIN conversation_messages m ON m.sessionId = s.id
        WHERE s.title LIKE '%' || :query || '%' OR m.text LIKE '%' || :query || '%'
        ORDER BY s.updatedAt DESC
        """
    )
    fun searchSessionsDeep(query: String): Flow<List<ConversationSession>>

    @Query("SELECT * FROM conversation_messages WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    fun observeMessages(sessionId: Long): Flow<List<ConversationMessage>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: ConversationSession): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ConversationMessage): Long

    @Query("UPDATE conversation_sessions SET updatedAt = :updatedAt, messageCount = messageCount + 1 WHERE id = :sessionId")
    suspend fun touchSession(sessionId: Long, updatedAt: Long)

    @Query("SELECT * FROM conversation_sessions WHERE updatedAt < :cutoffMs ORDER BY updatedAt ASC")
    suspend fun getSessionsOlderThan(cutoffMs: Long): List<ConversationSession>

    @Query("SELECT * FROM conversation_sessions WHERE updatedAt >= :sinceMs ORDER BY updatedAt DESC")
    suspend fun getSessionsSince(sinceMs: Long): List<ConversationSession>

    @Query("DELETE FROM conversation_sessions WHERE id = :sessionId")
    suspend fun deleteSessionById(sessionId: Long): Int

    @Query("DELETE FROM conversation_sessions WHERE id IN (:sessionIds)")
    suspend fun deleteSessionsByIds(sessionIds: List<Long>): Int

    @Query("DELETE FROM conversation_sessions WHERE updatedAt < :cutoffMs")
    suspend fun deleteSessionsOlderThan(cutoffMs: Long): Int

    @Query("DELETE FROM conversation_sessions WHERE updatedAt >= :sinceMs")
    suspend fun deleteSessionsSince(sinceMs: Long): Int

    @Query("DELETE FROM conversation_sessions")
    suspend fun deleteAllSessions(): Int

    @Query("SELECT COUNT(*) FROM conversation_sessions WHERE id IN (:sessionIds)")
    suspend fun countSessionsByIds(sessionIds: List<Long>): Int

    @Query("SELECT COUNT(*) FROM conversation_sessions")
    suspend fun countAllSessions(): Int

    @Query("SELECT COUNT(*) FROM conversation_sessions WHERE updatedAt < :cutoffMs")
    suspend fun countSessionsOlderThan(cutoffMs: Long): Int

    // Memory (Separate from temporary history)
    @Query("SELECT * FROM memory_items ORDER BY updatedAt DESC")
    fun observeMemories(): Flow<List<MemoryItem>>

    @Query("SELECT * FROM memory_items ORDER BY updatedAt DESC")
    suspend fun getMemoriesOnce(): List<MemoryItem>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMemory(item: MemoryItem): Long

    @Update
    suspend fun updateMemory(item: MemoryItem)

    @Query("DELETE FROM memory_items WHERE id = :id")
    suspend fun deleteMemoryById(id: Long): Int

    @Query("DELETE FROM memory_items WHERE LOWER(label) LIKE '%' || LOWER(:query) || '%' OR LOWER(value) LIKE '%' || LOWER(:query) || '%'")
    suspend fun deleteMemoriesMatching(query: String): Int

    @Query("DELETE FROM memory_items")
    suspend fun deleteAllMemories(): Int

    // Coding Projects
    @Query("SELECT * FROM code_projects ORDER BY updatedAt DESC")
    fun observeCodeProjects(): Flow<List<CodeProjectEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCodeProject(project: CodeProjectEntity): Long

    @Update
    suspend fun updateCodeProject(project: CodeProjectEntity)

    @Query("DELETE FROM code_projects WHERE id = :id")
    suspend fun deleteCodeProjectById(id: Long): Int

    // Prompt Artifacts
    @Query("SELECT * FROM prompt_artifacts ORDER BY updatedAt DESC")
    fun observePromptArtifacts(): Flow<List<PromptArtifactEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPromptArtifact(artifact: PromptArtifactEntity): Long

    @Update
    suspend fun updatePromptArtifact(artifact: PromptArtifactEntity)

    @Query("DELETE FROM prompt_artifacts WHERE id = :id")
    suspend fun deletePromptArtifactById(id: Long): Int

    // Phone Control Audit Logs
    @Query("SELECT * FROM phone_action_logs ORDER BY timestamp DESC LIMIT 100")
    fun observePhoneLogs(): Flow<List<PhoneActionLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPhoneLog(log: PhoneActionLogEntity): Long

    @Query("DELETE FROM phone_action_logs")
    suspend fun clearPhoneLogs(): Int
}
