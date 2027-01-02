package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.model.AssistantStatus
import com.example.model.HologramReaction
import com.example.ui.components.NeuralCore3D
import com.example.ui.components.NeuralCoreMath
import com.example.ui.components.NeuralCoreQuality
import com.example.ui.components.NeuralCoreState
import com.example.ui.components.Vec3
import com.example.ui.components.computeCoreWaveDisplacement
import com.example.ui.components.resolveNeuralCorePalette
import com.example.ui.components.resolveNeuralCoreQuality
import com.example.ui.components.resolveNeuralCoreState
import com.example.ui.theme.IADasTrevasTheme
import com.example.voice.ActiveListeningState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NeuralCore3DTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `resolveNeuralCoreState maps all 5 operational states accurately`() {
        assertEquals(NeuralCoreState.IDLE, resolveNeuralCoreState(AssistantStatus.IDLE))
        assertEquals(NeuralCoreState.LISTENING, resolveNeuralCoreState(AssistantStatus.LISTENING))
        assertEquals(NeuralCoreState.PROCESSING, resolveNeuralCoreState(AssistantStatus.THINKING))
        assertEquals(NeuralCoreState.PROCESSING, resolveNeuralCoreState(AssistantStatus.EXECUTING))
        assertEquals(NeuralCoreState.SPEAKING, resolveNeuralCoreState(AssistantStatus.SPEAKING))
        assertEquals(NeuralCoreState.ERROR, resolveNeuralCoreState(AssistantStatus.ERROR))

        assertEquals(
            NeuralCoreState.LISTENING,
            resolveNeuralCoreState(AssistantStatus.IDLE, ActiveListeningState.WAKE_WORD_DETECTED)
        )
        assertEquals(
            NeuralCoreState.LISTENING,
            resolveNeuralCoreState(AssistantStatus.IDLE, ActiveListeningState.LISTENING_COMMAND)
        )
        assertEquals(
            NeuralCoreState.PROCESSING,
            resolveNeuralCoreState(AssistantStatus.IDLE, ActiveListeningState.PROCESSING)
        )
        assertEquals(
            NeuralCoreState.SPEAKING,
            resolveNeuralCoreState(AssistantStatus.IDLE, ActiveListeningState.RESPONDING)
        )
        assertEquals(
            NeuralCoreState.ERROR,
            resolveNeuralCoreState(AssistantStatus.IDLE, ActiveListeningState.ERROR)
        )
    }

    @Test
    fun `resolveNeuralCoreQuality auto adjusts across device constraints`() {
        assertEquals(
            NeuralCoreQuality.ECO,
            resolveNeuralCoreQuality(
                isLowRamDevice = true,
                totalRamMb = 8192L,
                isPowerSaveMode = false,
                reducedMotion = false,
                isCompact = false
            )
        )
        assertEquals(
            NeuralCoreQuality.ECO,
            resolveNeuralCoreQuality(
                isLowRamDevice = false,
                totalRamMb = 8192L,
                isPowerSaveMode = true,
                reducedMotion = false,
                isCompact = false
            )
        )
        assertEquals(
            NeuralCoreQuality.ECO,
            resolveNeuralCoreQuality(
                isLowRamDevice = false,
                totalRamMb = 8192L,
                isPowerSaveMode = false,
                reducedMotion = true,
                isCompact = false
            )
        )
        assertEquals(
            NeuralCoreQuality.ECO,
            resolveNeuralCoreQuality(
                isLowRamDevice = false,
                totalRamMb = 2048L,
                isPowerSaveMode = false,
                reducedMotion = false,
                isCompact = false
            )
        )
        assertEquals(
            NeuralCoreQuality.BALANCED,
            resolveNeuralCoreQuality(
                isLowRamDevice = false,
                totalRamMb = 4096L,
                isPowerSaveMode = false,
                reducedMotion = false,
                isCompact = false
            )
        )
        assertEquals(
            NeuralCoreQuality.BALANCED,
            resolveNeuralCoreQuality(
                isLowRamDevice = false,
                totalRamMb = 8192L,
                isPowerSaveMode = false,
                reducedMotion = false,
                isCompact = true
            )
        )
        assertEquals(
            NeuralCoreQuality.HIGH,
            resolveNeuralCoreQuality(
                isLowRamDevice = false,
                totalRamMb = 8192L,
                isPowerSaveMode = false,
                reducedMotion = false,
                isCompact = false
            )
        )
        assertFalse(NeuralCoreQuality.ECO.useAgslShader)
        assertTrue(NeuralCoreQuality.HIGH.particleCount > NeuralCoreQuality.BALANCED.particleCount)
        assertTrue(NeuralCoreQuality.BALANCED.particleCount > NeuralCoreQuality.ECO.particleCount)
    }

    @Test
    fun `3D projection preserves perspective foreshortening and finite values`() {
        val front = NeuralCoreMath.project3D(
            point = Vec3(0.3f, 0.1f, -0.4f),
            rotXRad = 0f,
            rotYRad = 0f,
            fov = 2.6f,
            cx = 200f,
            cy = 200f,
            scale = 400f
        )
        val back = NeuralCoreMath.project3D(
            point = Vec3(0.3f, 0.1f, 0.4f),
            rotXRad = 0f,
            rotYRad = 0f,
            fov = 2.6f,
            cx = 200f,
            cy = 200f,
            scale = 400f
        )
        assertTrue(NeuralCoreMath.isFinitePoint(front))
        assertTrue(NeuralCoreMath.isFinitePoint(back))
        assertTrue("Closer points must have larger perspective", front.perspective > back.perspective)
        assertTrue("Closer point must project farther from center", front.x > back.x)
    }

    @Test
    fun `audio level and wave displacement respond to state and mic RMS`() {
        val idleAudio = NeuralCoreMath.computeAudioLevel(NeuralCoreState.IDLE, 0.9f, 1.0f, false)
        val lowMic = NeuralCoreMath.computeAudioLevel(NeuralCoreState.LISTENING, 0.1f, 1.0f, false)
        val loudMic = NeuralCoreMath.computeAudioLevel(NeuralCoreState.LISTENING, 0.95f, 1.0f, false)
        val rawDbMic = NeuralCoreMath.computeAudioLevel(NeuralCoreState.LISTENING, 10.0f, 1.0f, false)
        val speakingA = NeuralCoreMath.computeAudioLevel(NeuralCoreState.SPEAKING, 0f, 0.4f, false)
        val speakingB = NeuralCoreMath.computeAudioLevel(NeuralCoreState.SPEAKING, 0f, 0.9f, false)

        assertTrue(idleAudio < 0.2f)
        assertTrue(loudMic > lowMic)
        assertTrue(rawDbMic > 0.8f)
        assertTrue("Speaking TTS pulse must vary over time", speakingA != speakingB)

        val idleWave = computeCoreWaveDisplacement(NeuralCoreState.IDLE, idleAudio, 1.0f, 0.8f)
        val listenWave = computeCoreWaveDisplacement(NeuralCoreState.LISTENING, loudMic, 1.0f, 0.8f)
        assertTrue("Listening wave should be stronger than idle", listenWave > idleWave)
    }

    @Test
    fun `palette speeds match operational requirements`() {
        val idle = resolveNeuralCorePalette(NeuralCoreState.IDLE, HologramReaction.NEUTRAL, false, ActiveListeningState.DISABLED)
        val processing = resolveNeuralCorePalette(NeuralCoreState.PROCESSING, HologramReaction.NEUTRAL, false, ActiveListeningState.DISABLED)
        val error = resolveNeuralCorePalette(NeuralCoreState.ERROR, HologramReaction.NEUTRAL, false, ActiveListeningState.DISABLED)

        assertTrue("Processing rings must spin faster than idle", processing.rotationSpeed > idle.rotationSpeed)
        assertTrue("Error glow should remain discreet", error.glowAlpha <= 0.25f)
        assertTrue("Error primary should favor red channel", error.primary.red > error.primary.blue)
        assertTrue("Idle primary should favor blue channel", idle.primary.blue > idle.primary.red)
    }

    @Test
    fun `NeuralCore3D renders across all states, compact mode, quality tiers, and handles clicks`() {
        var status by mutableStateOf(AssistantStatus.IDLE)
        var reducedMotion by mutableStateOf(true)
        var stageHeight by mutableStateOf(276.dp)
        var quality by mutableStateOf(NeuralCoreQuality.HIGH)
        var clickCount = 0

        composeRule.setContent {
            IADasTrevasTheme {
                NeuralCore3D(
                    status = status,
                    rmsDb = 0.65f,
                    reducedMotion = reducedMotion,
                    stageHeight = stageHeight,
                    qualityOverride = quality,
                    onClick = { clickCount++ }
                )
            }
        }

        val orb = composeRule.onNodeWithTag("dark_ai_orb")
        orb.assertIsDisplayed()
        orb.performClick()
        assertEquals(1, clickCount)

        // Transition through all operational states without crashing
        val states = listOf(
            AssistantStatus.LISTENING,
            AssistantStatus.THINKING,
            AssistantStatus.EXECUTING,
            AssistantStatus.SPEAKING,
            AssistantStatus.ERROR,
            AssistantStatus.IDLE
        )
        states.forEach { s ->
            composeRule.runOnIdle { status = s }
            composeRule.waitForIdle()
            orb.assertIsDisplayed()
        }

        // Compact mode (chat open) and ECO tier with live animation loop
        composeRule.mainClock.autoAdvance = false
        composeRule.runOnIdle {
            stageHeight = 128.dp
            quality = NeuralCoreQuality.ECO
            reducedMotion = false
        }
        composeRule.mainClock.advanceTimeBy(100L)
        orb.assertIsDisplayed()
        orb.performClick()
        composeRule.mainClock.advanceTimeBy(64L)
        assertEquals(2, clickCount)
        composeRule.mainClock.autoAdvance = true
    }

    @Test
    fun `NeuralCore3D stays stable when lifecycle pauses in background`() {
        val fakeOwner = object : LifecycleOwner {
            val registry = LifecycleRegistry(this).apply {
                currentState = Lifecycle.State.RESUMED
            }
            override val lifecycle: Lifecycle get() = registry
        }

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides fakeOwner) {
                IADasTrevasTheme {
                    NeuralCore3D(
                        status = AssistantStatus.THINKING,
                        rmsDb = 0.4f,
                        reducedMotion = false,
                        qualityOverride = NeuralCoreQuality.BALANCED,
                        onClick = {}
                    )
                }
            }
        }

        composeRule.mainClock.advanceTimeBy(100L)
        composeRule.onNodeWithTag("dark_ai_orb").assertIsDisplayed()

        // Move lifecycle to CREATED (app backgrounded — frame loop stops)
        composeRule.runOnIdle {
            fakeOwner.registry.currentState = Lifecycle.State.CREATED
        }
        composeRule.mainClock.advanceTimeBy(100L)
        composeRule.onNodeWithTag("dark_ai_orb").assertIsDisplayed()

        // Resume back to foreground
        composeRule.runOnIdle {
            fakeOwner.registry.currentState = Lifecycle.State.RESUMED
        }
        composeRule.mainClock.advanceTimeBy(100L)
        composeRule.onNodeWithTag("dark_ai_orb").assertIsDisplayed()
        composeRule.mainClock.autoAdvance = true
    }
}
