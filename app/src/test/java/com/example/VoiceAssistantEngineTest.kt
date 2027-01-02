package com.example

import com.example.voice.ActiveListeningEngine
import com.example.voice.ActiveListeningState
import com.example.voice.SpeechSessionMode
import com.example.voice.SpeechStartResult
import com.example.voice.VoiceAssistantSettings
import com.example.voice.VoiceCommandRouter
import com.example.voice.VoiceIntent
import com.example.voice.VoiceSensitivity
import com.example.voice.WakeWordDetectionEngine
import com.example.voice.WakeWordMatchResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VoiceAssistantEngineTest {

    private class FakeListeningActions(
        var micGranted: Boolean = true,
        var onDeviceReady: Boolean = true,
        var wakeStartResult: SpeechStartResult = SpeechStartResult(started = true, usingOnDevice = true),
        var commandStartResult: SpeechStartResult = SpeechStartResult(started = true, usingOnDevice = true)
    ) : ActiveListeningEngine.ListeningActions {
        var wakeCaptureStarts = 0
        var commandCaptureStarts = 0
        var stopCaptureCalls = 0
        var chimeCalls = 0
        var stopSpeakingCalls = 0
        val commandsDelivered = mutableListOf<String>()
        val statusMessages = mutableListOf<String>()
        private val pendingTasks = mutableListOf<Pair<Long, () -> Unit>>()

        override fun hasMicPermission(): Boolean = micGranted
        override fun isOnDeviceAvailable(): Boolean = onDeviceReady

        override fun startWakeWordCapture(preferOffline: Boolean): SpeechStartResult {
            wakeCaptureStarts++
            return wakeStartResult
        }

        override fun startCommandCapture(preferOffline: Boolean): SpeechStartResult {
            commandCaptureStarts++
            return commandStartResult
        }

        override fun stopCapture() {
            stopCaptureCalls++
        }

        override fun playActivationChime() {
            chimeCalls++
        }

        override fun stopSpeaking() {
            stopSpeakingCalls++
        }

        override fun onCommandReady(commandText: String) {
            commandsDelivered.add(commandText)
        }

        override fun onStatusMessage(message: String) {
            statusMessages.add(message)
        }

        override fun scheduleDelayed(delayMs: Long, task: () -> Unit) {
            pendingTasks.add(delayMs to task)
        }

        override fun cancelScheduled() {
            pendingTasks.clear()
        }

        fun runNextScheduled() {
            if (pendingTasks.isNotEmpty()) {
                val (_, task) = pendingTasks.removeAt(0)
                task()
            }
        }
    }

    @Test
    fun `1 exact wake word assistente and oi assistente detected`() {
        val exact = WakeWordDetectionEngine.evaluate("Assistente", VoiceSensitivity.BALANCED)
        assertTrue(exact is WakeWordMatchResult.Detected)
        exact as WakeWordMatchResult.Detected
        assertTrue(exact.isExactMatch)
        assertNull(exact.extractedCommand)

        val greeting = WakeWordDetectionEngine.evaluate("Oi assistente", VoiceSensitivity.BALANCED)
        assertTrue(greeting is WakeWordMatchResult.Detected)
        assertEquals("assistente", (greeting as WakeWordMatchResult.Detected).matchedToken)
    }

    @Test
    fun `2 lookalikes casual phrases and noise rejected`() {
        val rejectedSamples = listOf(
            "assistência técnica",
            "quero assistir o jogo",
            "o presidente falou ontem",
            "material muito resistente",
            "sistema operacional",
            "assistente administrativo",
            "hm uh ah",
            ""
        )
        for (phrase in rejectedSamples) {
            val res = WakeWordDetectionEngine.evaluate(phrase, VoiceSensitivity.BALANCED)
            assertTrue("Should reject '$phrase' but got $res", res is WakeWordMatchResult.Rejected)
        }
    }

    @Test
    fun `3 inline command extracted and routed to query time`() {
        val res = WakeWordDetectionEngine.evaluate("Assistente, que horas são?", VoiceSensitivity.BALANCED)
        assertTrue(res is WakeWordMatchResult.Detected)
        val cmd = (res as WakeWordMatchResult.Detected).extractedCommand
        assertNotNull(cmd)
        assertEquals("que horas são", cmd)
        assertEquals(VoiceIntent.QueryTime, VoiceCommandRouter.route(cmd!!))
    }

    @Test
    fun `4 offline guard blocks continuous online wake streaming when on device unavailable`() {
        val actions = FakeListeningActions(micGranted = true, onDeviceReady = false)
        val ale = ActiveListeningEngine(actions)
        ale.updateSettings(
            VoiceAssistantSettings(
                activeListeningEnabled = true,
                preferOfflineRecognition = true
            )
        )
        assertEquals(ActiveListeningState.ERROR, ale.currentState)
        assertEquals(0, actions.wakeCaptureStarts)
        assertTrue(ale.telemetry.value.lastErrorMessage?.contains("offline", ignoreCase = true) == true)
    }

    @Test
    fun `5 background gating stops capture when background listening disallowed or service inactive`() {
        val actions = FakeListeningActions()
        val ale = ActiveListeningEngine(actions)
        ale.updateSettings(
            VoiceAssistantSettings(
                activeListeningEnabled = true,
                backgroundListeningAllowed = false
            )
        )
        assertEquals(ActiveListeningState.WAITING_FOR_WAKE_WORD, ale.currentState)

        ale.onAppBackgrounded()
        assertEquals(ActiveListeningState.DISABLED, ale.currentState)
        assertFalse(ale.telemetry.value.isMicActive)
        assertTrue(actions.stopCaptureCalls >= 1)
    }

    @Test
    fun `6 permission revoked immediately stops capture disables listening and clears state`() {
        val actions = FakeListeningActions()
        val ale = ActiveListeningEngine(actions)
        ale.updateSettings(VoiceAssistantSettings(activeListeningEnabled = true))
        assertEquals(ActiveListeningState.WAITING_FOR_WAKE_WORD, ale.currentState)

        actions.micGranted = false
        ale.onPermissionRevoked()
        assertEquals(ActiveListeningState.DISABLED, ale.currentState)
        assertFalse(ale.telemetry.value.isMicActive)
        assertFalse(ale.telemetry.value.isForegroundServiceRunning)
        assertTrue(actions.stopCaptureCalls >= 1)
        assertTrue(actions.stopSpeakingCalls >= 1)
    }

    @Test
    fun `7 consecutive command cycle and post speech tts echo cooldown enforced`() {
        var clock = 1_000L
        val actions = FakeListeningActions()
        val ale = ActiveListeningEngine(actions, nowMs = { clock })
        ale.updateSettings(
            VoiceAssistantSettings(
                activeListeningEnabled = true,
                activationSoundEnabled = true
            )
        )

        // First wake word standalone -> opens command capture
        ale.onFinalWakeHypotheses(listOf("Assistente"))
        assertEquals(ActiveListeningState.WAKE_WORD_DETECTED, ale.currentState)
        assertEquals(1, actions.chimeCalls)
        actions.runNextScheduled()
        assertEquals(ActiveListeningState.LISTENING_COMMAND, ale.currentState)

        // Command received -> processing -> responding -> completed -> cooldown
        ale.onCommandTranscript("abrir projetos")
        assertEquals(ActiveListeningState.PROCESSING, ale.currentState)
        assertEquals(listOf("abrir projetos"), actions.commandsDelivered)

        ale.onResponseStarted()
        assertEquals(ActiveListeningState.RESPONDING, ale.currentState)

        ale.onResponseCompleted()
        assertEquals(ActiveListeningState.RETURNING_TO_STANDBY, ale.currentState)
        actions.runNextScheduled()
        assertEquals(ActiveListeningState.WAITING_FOR_WAKE_WORD, ale.currentState)

        // Within 550ms cooldown, TTS echo must be ignored
        clock += 200L
        ale.onFinalWakeHypotheses(listOf("Assistente"))
        assertEquals(ActiveListeningState.WAITING_FOR_WAKE_WORD, ale.currentState)
        assertEquals(1, ale.telemetry.value.wakeDetectionCount)

        // After cooldown expires, second consecutive command works normally
        clock += 450L
        ale.onFinalWakeHypotheses(listOf("Assistente, abrir sistema"))
        assertEquals(2, ale.telemetry.value.wakeDetectionCount)
        assertEquals(listOf("abrir projetos", "abrir sistema"), actions.commandsDelivered)
    }

    @Test
    fun `8 interrupt response stops speaking and returns to standby cleanly`() {
        val actions = FakeListeningActions()
        val ale = ActiveListeningEngine(actions)
        ale.updateSettings(VoiceAssistantSettings(activeListeningEnabled = true))
        ale.onFinalWakeHypotheses(listOf("Assistente, que horas são?"))
        ale.onResponseStarted()
        assertEquals(ActiveListeningState.RESPONDING, ale.currentState)

        ale.onInterruptResponse()
        assertTrue(actions.stopSpeakingCalls >= 1)
        assertEquals(ActiveListeningState.RETURNING_TO_STANDBY, ale.currentState)
        actions.runNextScheduled()
        assertEquals(ActiveListeningState.WAITING_FOR_WAKE_WORD, ale.currentState)
    }

    @Test
    fun `9 default privacy settings keep active and background listening off and serialize round trip`() {
        val defaults = VoiceAssistantSettings()
        assertFalse(defaults.activeListeningEnabled)
        assertFalse(defaults.backgroundListeningAllowed)
        assertTrue(defaults.preferOfflineRecognition)

        val custom = VoiceAssistantSettings(
            activeListeningEnabled = true,
            preferOfflineRecognition = false,
            backgroundListeningAllowed = true,
            sensitivity = VoiceSensitivity.LOW,
            activationSoundEnabled = false,
            selectedVoiceName = "pt-br-x-ptd-local"
        )
        val restored = VoiceAssistantSettings.fromJsonString(custom.toJsonString())
        assertEquals(custom, restored)
    }

    @Test
    fun `10 voice command router maps local intents and forwards complex queries`() {
        assertEquals(VoiceIntent.QueryTime, VoiceCommandRouter.route("Que horas são?"))
        assertEquals(VoiceIntent.QueryLastConversation, VoiceCommandRouter.route("qual foi nossa última conversa"))
        assertEquals(VoiceIntent.OpenProjects, VoiceCommandRouter.route("abrir projetos"))
        assertEquals(VoiceIntent.OpenSettings, VoiceCommandRouter.route("mostrar configurações"))
        assertEquals(VoiceIntent.OpenMemory, VoiceCommandRouter.route("abrir memória"))
        assertEquals(VoiceIntent.OpenHistory, VoiceCommandRouter.route("abrir histórico"))
        assertEquals(VoiceIntent.StopSpeakingOrListening, VoiceCommandRouter.route("pare"))
        assertEquals(
            VoiceIntent.ForwardToOrchestrator("analise o código do projeto alfa"),
            VoiceCommandRouter.route("analise o código do projeto alfa")
        )
    }

    @Test
    fun `hard error backoff pauses wake listening after repeated recognizer failures`() {
        val actions = FakeListeningActions()
        val ale = ActiveListeningEngine(actions)
        ale.updateSettings(VoiceAssistantSettings(activeListeningEnabled = true))
        repeat(ActiveListeningEngine.MAX_CONSECUTIVE_HARD_ERRORS) {
            ale.onSpeechError(SpeechSessionMode.WAKE_WORD, "Falha de áudio", isRecoverable = false)
        }
        assertEquals(ActiveListeningState.ERROR, ale.currentState)
        assertFalse(ale.telemetry.value.isMicActive)
    }
}
