package com.example.voice

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Active Listening Engine (ALE) finite state machine.
 *
 * Strictly manages the voice assistant lifecycle:
 * DISABLED -> WAITING_FOR_WAKE_WORD -> WAKE_WORD_DETECTED -> LISTENING_COMMAND
 *          -> PROCESSING -> RESPONDING -> RETURNING_TO_STANDBY -> WAITING_FOR_WAKE_WORD
 *
 * Separates state transition logic from Android framework APIs so every transition
 * (false-positive rejection, inline command extraction, permission revocation, TTS echo
 * cooldown, consecutive commands, interruption) is deterministically testable.
 */
class ActiveListeningEngine(
    private val actions: ListeningActions,
    private val nowMs: () -> Long = { System.currentTimeMillis() }
) {
    interface ListeningActions {
        fun hasMicPermission(): Boolean
        fun isOnDeviceAvailable(): Boolean
        fun startWakeWordCapture(preferOffline: Boolean): SpeechStartResult
        fun startCommandCapture(preferOffline: Boolean): SpeechStartResult
        fun stopCapture()
        fun playActivationChime()
        fun stopSpeaking()
        fun onCommandReady(commandText: String)
        fun onStatusMessage(message: String)
        fun scheduleDelayed(delayMs: Long, task: () -> Unit)
        fun cancelScheduled()
    }

    private var settings: VoiceAssistantSettings = VoiceAssistantSettings()
    private var appInForeground: Boolean = true
    private var cooldownUntilMs: Long = 0L
    private var lastWakeTokenAtMs: Long = 0L
    private var consecutiveErrorCount: Int = 0

    private val _telemetry = MutableStateFlow(VoiceAssistantTelemetry())
    val telemetry: StateFlow<VoiceAssistantTelemetry> = _telemetry.asStateFlow()

    val currentState: ActiveListeningState
        get() = _telemetry.value.state

    fun updateSettings(newSettings: VoiceAssistantSettings) {
        val wasEnabled = settings.activeListeningEnabled
        settings = newSettings
        if (!newSettings.activeListeningEnabled && wasEnabled) {
            disable()
        } else if (newSettings.activeListeningEnabled && !wasEnabled) {
            enable()
        }
    }

    fun updateCapabilityReport(report: WakeWordCapabilityReport) {
        _telemetry.update { it.copy(capabilityReport = report) }
    }

    fun setForegroundServiceRunning(running: Boolean) {
        _telemetry.update { it.copy(isForegroundServiceRunning = running) }
    }

    fun enable(): Boolean {
        actions.cancelScheduled()
        if (!actions.hasMicPermission()) {
            transitionToError("Permissão de microfone necessária para ativar a escuta.")
            return false
        }
        if (settings.preferOfflineRecognition && !actions.isOnDeviceAvailable()) {
            val msg = "Reconhecimento offline (on-device) indisponível neste aparelho. Para proteger sua privacidade, a escuta contínua não envia áudio ambiente à nuvem."
            transitionToError(msg)
            actions.onStatusMessage(msg)
            return false
        }
        consecutiveErrorCount = 0
        enterWakeWordStandby()
        return true
    }

    fun disable() {
        actions.cancelScheduled()
        actions.stopCapture()
        _telemetry.update {
            it.copy(
                state = ActiveListeningState.DISABLED,
                isMicActive = false,
                usingOfflineEngine = false,
                lastErrorMessage = null
            )
        }
    }

    fun onPermissionRevoked() {
        actions.cancelScheduled()
        actions.stopCapture()
        actions.stopSpeaking()
        settings = settings.copy(activeListeningEnabled = false)
        _telemetry.update {
            it.copy(
                state = ActiveListeningState.DISABLED,
                isMicActive = false,
                isForegroundServiceRunning = false,
                usingOfflineEngine = false,
                lastErrorMessage = "Escuta encerrada imediatamente: permissão de microfone revogada."
            )
        }
        actions.onStatusMessage("Escuta encerrada imediatamente: permissão de microfone revogada.")
    }

    fun triggerManualListen() {
        actions.cancelScheduled()
        actions.stopSpeaking()
        if (!actions.hasMicPermission()) {
            onPermissionRevoked()
            return
        }
        val res = actions.startCommandCapture(settings.preferOfflineRecognition)
        if (res.started) {
            _telemetry.update {
                it.copy(
                    state = ActiveListeningState.LISTENING_COMMAND,
                    isMicActive = true,
                    usingOfflineEngine = res.usingOnDevice,
                    lastErrorMessage = null
                )
            }
        } else {
            transitionToError(res.blockedReason ?: "Não foi possível iniciar o microfone.")
        }
    }

    fun onPartialWakeHypotheses(hypotheses: List<String>) {
        if (currentState != ActiveListeningState.WAITING_FOR_WAKE_WORD) return
        if (nowMs() < cooldownUntilMs) return
        // Debounce duplicate partial triggers within 1.5s
        if (nowMs() - lastWakeTokenAtMs < 1_500L) return

        val result = WakeWordDetectionEngine.evaluateHypotheses(hypotheses, settings.sensitivity)
        if (result is WakeWordMatchResult.Detected && result.extractedCommand == null) {
            // Only act on exact standalone wake in partial stream so inline commands can finish naturally.
            if (result.isExactMatch) {
                lastWakeTokenAtMs = nowMs()
                handleWakeDetected(result)
            }
        }
    }

    fun onFinalWakeHypotheses(hypotheses: List<String>) {
        if (currentState != ActiveListeningState.WAITING_FOR_WAKE_WORD) return
        if (nowMs() < cooldownUntilMs) {
            scheduleStandbyRestart(RESTART_COOLDOWN_MS)
            return
        }

        val result = WakeWordDetectionEngine.evaluateHypotheses(hypotheses, settings.sensitivity)
        when (result) {
            is WakeWordMatchResult.Detected -> {
                lastWakeTokenAtMs = nowMs()
                handleWakeDetected(result)
            }
            is WakeWordMatchResult.Rejected -> {
                val isLookalikeOrCasual = result.reason == "lookalike_rejected" ||
                    result.reason == "casual_conversation_phrase" ||
                    result.reason == "mid_sentence_chatter"
                _telemetry.update {
                    it.copy(
                        falseRejectionCount = it.falseRejectionCount + if (isLookalikeOrCasual) 1 else 0,
                        isMicActive = false
                    )
                }
                if (settings.activeListeningEnabled && canListenNow()) {
                    scheduleStandbyRestart(WAKE_RESTART_DELAY_MS)
                }
            }
        }
    }

    private fun handleWakeDetected(match: WakeWordMatchResult.Detected) {
        actions.cancelScheduled()
        actions.stopCapture()
        actions.stopSpeaking()
        consecutiveErrorCount = 0

        _telemetry.update {
            it.copy(
                state = ActiveListeningState.WAKE_WORD_DETECTED,
                isMicActive = false,
                lastDetectedPhrase = match.extractedCommand ?: "ASSISTENTE",
                wakeDetectionCount = it.wakeDetectionCount + 1,
                lastErrorMessage = null
            )
        }

        if (settings.activationSoundEnabled) {
            actions.playActivationChime()
        }

        val inlineCommand = match.extractedCommand?.takeIf { it.isNotBlank() }
        if (inlineCommand != null) {
            // Single-breath utterance: "Assistente, que horas são?"
            _telemetry.update { it.copy(state = ActiveListeningState.PROCESSING) }
            actions.onCommandReady(inlineCommand)
        } else {
            // Standalone "Assistente": brief transition before opening command capture
            actions.scheduleDelayed(WAKE_TO_COMMAND_DELAY_MS) {
                if (currentState == ActiveListeningState.WAKE_WORD_DETECTED) {
                    val res = actions.startCommandCapture(settings.preferOfflineRecognition)
                    if (res.started) {
                        _telemetry.update {
                            it.copy(
                                state = ActiveListeningState.LISTENING_COMMAND,
                                isMicActive = true,
                                usingOfflineEngine = res.usingOnDevice
                            )
                        }
                    } else {
                        transitionToError(res.blockedReason ?: "Não foi possível capturar o comando.")
                    }
                }
            }
        }
    }

    fun onCommandTranscript(rawTranscript: String) {
        actions.cancelScheduled()
        val cleaned = rawTranscript.trim()
        if (cleaned.isEmpty()) {
            returnToStandbyOrDisable()
            return
        }
        // Strip leading wake word if the user repeated it during command capture.
        val maybeWake = WakeWordDetectionEngine.evaluate(cleaned, settings.sensitivity)
        val effectiveCommand = if (maybeWake is WakeWordMatchResult.Detected && !maybeWake.extractedCommand.isNullOrBlank()) {
            maybeWake.extractedCommand
        } else {
            cleaned
        }

        _telemetry.update {
            it.copy(
                state = ActiveListeningState.PROCESSING,
                isMicActive = false,
                lastDetectedPhrase = effectiveCommand
            )
        }
        actions.onCommandReady(effectiveCommand)
    }

    fun onProcessingStarted() {
        if (currentState != ActiveListeningState.DISABLED) {
            _telemetry.update { it.copy(state = ActiveListeningState.PROCESSING, isMicActive = false) }
        }
    }

    fun onResponseStarted() {
        actions.cancelScheduled()
        actions.stopCapture()
        _telemetry.update { it.copy(state = ActiveListeningState.RESPONDING, isMicActive = false) }
    }

    fun onResponseCompleted() {
        returnToStandbyOrDisable()
    }

    fun onInterruptResponse() {
        actions.cancelScheduled()
        actions.stopSpeaking()
        actions.stopCapture()
        returnToStandbyOrDisable()
    }

    fun onSpeechError(mode: SpeechSessionMode, message: String, isRecoverable: Boolean) {
        if (mode == SpeechSessionMode.WAKE_WORD) {
            _telemetry.update { it.copy(isMicActive = false) }
            if (!settings.activeListeningEnabled || !canListenNow()) return
            if (isRecoverable) {
                consecutiveErrorCount = 0
                scheduleStandbyRestart(WAKE_RESTART_DELAY_MS)
            } else {
                consecutiveErrorCount++
                if (consecutiveErrorCount >= MAX_CONSECUTIVE_HARD_ERRORS) {
                    transitionToError(message.ifBlank { "Escuta pausada após falhas repetidas no reconhecedor." })
                } else {
                    scheduleStandbyRestart(BACKOFF_ERROR_DELAY_MS)
                }
            }
        } else {
            if (message.isNotBlank() && !isRecoverable) {
                actions.onStatusMessage(message)
            }
            returnToStandbyOrDisable()
        }
    }

    fun onAppForegrounded() {
        appInForeground = true
        if (settings.activeListeningEnabled && currentState == ActiveListeningState.DISABLED) {
            enable()
        }
    }

    fun onAppBackgrounded() {
        appInForeground = false
        if (!settings.activeListeningEnabled || !settings.backgroundListeningAllowed) {
            actions.cancelScheduled()
            actions.stopCapture()
            if (currentState != ActiveListeningState.PROCESSING && currentState != ActiveListeningState.RESPONDING) {
                _telemetry.update {
                    it.copy(
                        state = if (settings.activeListeningEnabled) ActiveListeningState.DISABLED else it.state,
                        isMicActive = false
                    )
                }
            }
        }
    }

    private fun canListenNow(): Boolean =
        appInForeground || (settings.backgroundListeningAllowed && _telemetry.value.isForegroundServiceRunning)

    private fun enterWakeWordStandby() {
        if (!actions.hasMicPermission()) {
            onPermissionRevoked()
            return
        }
        val res = actions.startWakeWordCapture(settings.preferOfflineRecognition)
        if (res.started) {
            _telemetry.update {
                it.copy(
                    state = ActiveListeningState.WAITING_FOR_WAKE_WORD,
                    isMicActive = true,
                    usingOfflineEngine = res.usingOnDevice,
                    lastErrorMessage = null
                )
            }
        } else {
            transitionToError(res.blockedReason ?: "Reconhecimento de ativação indisponível.")
        }
    }

    private fun returnToStandbyOrDisable() {
        actions.cancelScheduled()
        if (!settings.activeListeningEnabled || !canListenNow()) {
            _telemetry.update {
                it.copy(
                    state = ActiveListeningState.DISABLED,
                    isMicActive = false,
                    usingOfflineEngine = false
                )
            }
            return
        }
        // Cooldown prevents capturing tail end of the assistant's own TTS audio.
        cooldownUntilMs = nowMs() + POST_SPEECH_COOLDOWN_MS
        _telemetry.update {
            it.copy(
                state = ActiveListeningState.RETURNING_TO_STANDBY,
                isMicActive = false
            )
        }
        scheduleStandbyRestart(POST_SPEECH_COOLDOWN_MS)
    }

    private fun scheduleStandbyRestart(delayMs: Long) {
        actions.cancelScheduled()
        actions.scheduleDelayed(delayMs) {
            if (settings.activeListeningEnabled && canListenNow()) {
                enterWakeWordStandby()
            }
        }
    }

    private fun transitionToError(message: String) {
        actions.cancelScheduled()
        actions.stopCapture()
        _telemetry.update {
            it.copy(
                state = ActiveListeningState.ERROR,
                isMicActive = false,
                lastErrorMessage = message
            )
        }
    }

    companion object {
        const val WAKE_TO_COMMAND_DELAY_MS = 280L
        const val POST_SPEECH_COOLDOWN_MS = 550L
        const val WAKE_RESTART_DELAY_MS = 380L
        const val RESTART_COOLDOWN_MS = 350L
        const val BACKOFF_ERROR_DELAY_MS = 2_000L
        const val MAX_CONSECUTIVE_HARD_ERRORS = 3
    }
}
