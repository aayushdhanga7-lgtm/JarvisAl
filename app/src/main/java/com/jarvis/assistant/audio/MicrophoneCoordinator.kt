package com.jarvis.assistant.audio

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class MicOwner {
    NONE,
    WAKE_WORD,
    LIVE_SESSION,
    VOICE_PREVIEW
}

/**
 * Guarantees strictly one component holds the Android microphone at any instant.
 */
object MicrophoneCoordinator {
    private val mutex = Mutex()
    private val _owner = MutableStateFlow(MicOwner.NONE)
    val owner: StateFlow<MicOwner> = _owner.asStateFlow()

    private var onPreemptWake: (() -> Unit)? = null
    private var onResumeWakeIfNeeded: (() -> Unit)? = null

    fun registerWakeCallbacks(onPreempt: () -> Unit, onResume: () -> Unit) {
        onPreemptWake = onPreempt
        onResumeWakeIfNeeded = onResume
    }

    suspend fun acquire(requester: MicOwner): Boolean = mutex.withLock {
        val current = _owner.value
        if (current == requester) return true

        // Live session can preempt wake word; wake word cannot preempt live session
        if (requester == MicOwner.LIVE_SESSION && current == MicOwner.WAKE_WORD) {
            onPreemptWake?.invoke()
            _owner.value = MicOwner.LIVE_SESSION
            return true
        }
        if (current == MicOwner.NONE) {
            _owner.value = requester
            return true
        }
        false
    }

    suspend fun release(requester: MicOwner) {
        var shouldResumeWake = false
        mutex.withLock {
            if (_owner.value == requester) {
                _owner.value = MicOwner.NONE
                if (requester == MicOwner.LIVE_SESSION) {
                    shouldResumeWake = true
                }
            }
        }
        if (shouldResumeWake) {
            onResumeWakeIfNeeded?.invoke()
        }
    }

    fun currentOwner(): MicOwner = _owner.value
}
