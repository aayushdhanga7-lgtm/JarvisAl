package com.jarvis.assistant.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.util.Calendar

data class VerifiedDeletionResult(
    val deletedCount: Int,
    val verifiedRemaining: Int,
    val success: Boolean,
    val scopeDescription: String
)

class JarvisRepository(
    private val dao: JarvisDao,
    val securePreferences: SecurePreferences
) {
    val settings: StateFlow<JarvisSettings> = securePreferences.settings

    val sessions: Flow<List<ConversationSession>> = dao.observeSessions()
    val memories: Flow<List<MemoryItem>> = dao.observeMemories()
    val codeProjects: Flow<List<CodeProjectEntity>> = dao.observeCodeProjects()
    val promptArtifacts: Flow<List<PromptArtifactEntity>> = dao.observePromptArtifacts()
    val phoneLogs: Flow<List<PhoneActionLogEntity>> = dao.observePhoneLogs()

    fun searchSessions(query: String): Flow<List<ConversationSession>> =
        if (query.isBlank()) dao.observeSessions() else dao.searchSessionsDeep(query.trim())

    fun observeMessages(sessionId: Long): Flow<List<ConversationMessage>> =
        dao.observeMessages(sessionId)

    suspend fun createSession(title: String, language: String = "AUTO"): Long {
        val now = System.currentTimeMillis()
        return dao.insertSession(
            ConversationSession(
                title = title.take(80).ifBlank { "Voice Session" },
                language = language,
                createdAt = now,
                updatedAt = now,
                messageCount = 0
            )
        )
    }

    suspend fun recordMessage(
        sessionId: Long,
        role: String,
        text: String,
        verifiedNote: String = ""
    ): Long {
        if (!securePreferences.settings.value.historySavingEnabled) return -1L
        val now = System.currentTimeMillis()
        val id = dao.insertMessage(
            ConversationMessage(
                sessionId = sessionId,
                role = role,
                text = text,
                timestamp = now,
                verifiedNote = verifiedNote
            )
        )
        dao.touchSession(sessionId, now)
        return id
    }

    suspend fun getOldSessionsPendingCleanup(daysThreshold: Int): List<ConversationSession> {
        if (daysThreshold <= 0) return emptyList()
        val cutoff = System.currentTimeMillis() - daysThreshold * DAY_MS
        return dao.getSessionsOlderThan(cutoff)
    }

    suspend fun deleteSessionVerified(sessionId: Long): VerifiedDeletionResult {
        val deleted = dao.deleteSessionById(sessionId)
        val remaining = dao.countSessionsByIds(listOf(sessionId))
        return VerifiedDeletionResult(
            deletedCount = deleted,
            verifiedRemaining = remaining,
            success = remaining == 0,
            scopeDescription = "1 conversation"
        )
    }

    suspend fun deleteSessionsVerified(ids: List<Long>): VerifiedDeletionResult {
        if (ids.isEmpty()) return VerifiedDeletionResult(0, 0, true, "0 conversations")
        val deleted = dao.deleteSessionsByIds(ids)
        val remaining = dao.countSessionsByIds(ids)
        return VerifiedDeletionResult(
            deletedCount = deleted,
            verifiedRemaining = remaining,
            success = remaining == 0,
            scopeDescription = "${ids.size} selected conversation(s)"
        )
    }

    suspend fun deleteTodaySessionsVerified(): VerifiedDeletionResult {
        val startOfDay = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val deleted = dao.deleteSessionsSince(startOfDay)
        val remaining = dao.getSessionsSince(startOfDay).size
        return VerifiedDeletionResult(
            deletedCount = deleted,
            verifiedRemaining = remaining,
            success = remaining == 0,
            scopeDescription = "today's history"
        )
    }

    suspend fun deleteOlderThanVerified(days: Int): VerifiedDeletionResult {
        val cutoff = System.currentTimeMillis() - days.coerceAtLeast(1) * DAY_MS
        val deleted = dao.deleteSessionsOlderThan(cutoff)
        val remaining = dao.countSessionsOlderThan(cutoff)
        return VerifiedDeletionResult(
            deletedCount = deleted,
            verifiedRemaining = remaining,
            success = remaining == 0,
            scopeDescription = "history older than $days day(s)"
        )
    }

    suspend fun deleteAllSessionsVerified(): VerifiedDeletionResult {
        val deleted = dao.deleteAllSessions()
        val remaining = dao.countAllSessions()
        return VerifiedDeletionResult(
            deletedCount = deleted,
            verifiedRemaining = remaining,
            success = remaining == 0,
            scopeDescription = "all conversation history"
        )
    }

    // Long-term Memories (NEVER wiped when clearing conversation history)
    suspend fun saveMemory(label: String, value: String, category: String = "PREFERENCE"): Long {
        val now = System.currentTimeMillis()
        return dao.insertMemory(
            MemoryItem(
                label = label.trim().take(60),
                value = value.trim(),
                category = category,
                approvedByUser = true,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun getMemoriesOnce(): List<MemoryItem> = dao.getMemoriesOnce()

    suspend fun deleteMemoryVerified(id: Long): Boolean {
        return dao.deleteMemoryById(id) > 0
    }

    suspend fun forgetMatchingMemories(query: String): Int =
        dao.deleteMemoriesMatching(query.trim())

    suspend fun clearAllMemories(): Int = dao.deleteAllMemories()

    // Coding Projects
    suspend fun saveCodeProject(project: CodeProjectEntity): Long = dao.insertCodeProject(project)
    suspend fun updateCodeProject(project: CodeProjectEntity) = dao.updateCodeProject(project)
    suspend fun deleteCodeProject(id: Long) = dao.deleteCodeProjectById(id)

    // Prompt Artifacts
    suspend fun savePromptArtifact(artifact: PromptArtifactEntity): Long = dao.insertPromptArtifact(artifact)
    suspend fun updatePromptArtifact(artifact: PromptArtifactEntity) = dao.updatePromptArtifact(artifact)
    suspend fun deletePromptArtifact(id: Long) = dao.deletePromptArtifactById(id)

    // Phone Audit Logs
    suspend fun logPhoneAction(
        command: String,
        toolName: String,
        status: String,
        targetPackage: String = "",
        details: String = ""
    ) {
        dao.insertPhoneLog(
            PhoneActionLogEntity(
                command = command,
                toolName = toolName,
                targetPackage = targetPackage,
                status = status,
                details = details
            )
        )
    }

    suspend fun clearPhoneLogs() = dao.clearPhoneLogs()

    companion object {
        const val DAY_MS = 24L * 60L * 60L * 1000L
    }
}
