package com.jarvis.assistant.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "conversation_sessions")
data class ConversationSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val language: String = "AUTO",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val messageCount: Int = 0
)

@Entity(
    tableName = "conversation_messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationSession::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class ConversationMessage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val role: String, // USER, JARVIS, SYSTEM
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val verifiedNote: String = ""
)

@Entity(tableName = "memory_items")
data class MemoryItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val value: String,
    val category: String = "PREFERENCE", // PREFERENCE, FACT, WORKFLOW
    val approvedByUser: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "code_projects")
data class CodeProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val language: String,
    val linuxMode: Boolean = false,
    val promptSummary: String,
    val filesJson: String,
    val verificationStatus: String = "GENERATED", // GENERATED, NOT_EXECUTED, TESTED_BY_USER, VERIFIED
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "prompt_artifacts")
data class PromptArtifactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val category: String,
    val language: String,
    val rawRequest: String,
    val structuredPrompt: String,
    val negativePrompt: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "phone_action_logs")
data class PhoneActionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val command: String,
    val toolName: String,
    val targetPackage: String = "",
    val status: String, // VERIFIED, BLOCKED, DECLINED, FAILED, PENDING_CONFIRM
    val details: String = "",
    val timestamp: Long = System.currentTimeMillis()
)
