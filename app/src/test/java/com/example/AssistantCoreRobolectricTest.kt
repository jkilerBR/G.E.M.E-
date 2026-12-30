package com.example

import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.example.cloud.CloudSyncRepository
import com.example.model.PersonaArchetype
import com.example.model.PersonaSettings
import com.example.model.SarcasmLevel
import com.example.overlay.OverlayUtils
import com.example.voice.VoiceController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AssistantCoreRobolectricTest {

    @Test
    fun `sanitizeForSpeech strips markdown symbols and preserves readable Portuguese text`() {
        val raw = "**Saudações**, _mortal_! Veja [o abismo](https://example.com)   #agora `já`."
        val cleaned = VoiceController.sanitizeForSpeech(raw)
        assertEquals("Saudações, mortal! Veja o abismo agora já.", cleaned)
    }

    @Test
    fun `deterministicCommandId is stable and satisfies Firestore id rules`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = CloudSyncRepository(context)
        val idA = repo.deterministicCommandId(1767060000000L, "Que horas são?")
        val idB = repo.deterministicCommandId(1767060000000L, "  Que horas são?  ")
        val idC = repo.deterministicCommandId(1767060000000L, "Ligar lanterna")

        assertEquals(idA, idB)
        assertTrue(idA != idC)
        assertTrue(idA.matches(Regex("^[a-zA-Z0-9_-]{1,64}$")))
    }

    @Test
    fun `overlay permission intent targets this application package`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val intent = OverlayUtils.buildOverlayPermissionIntent(context)
        assertEquals(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, intent.action)
        assertEquals("package:${context.packageName}", intent.dataString)
    }

    @Test
    fun `default persona settings speak aloud automatically with expected archetype`() {
        val defaults = PersonaSettings()
        assertTrue(defaults.autoSpeak)
        assertEquals(PersonaArchetype.GOTHIC, defaults.archetype)
        assertEquals(SarcasmLevel.SHARP, defaults.sarcasmLevel)
        assertFalse(defaults.voicePitch < 0.55f || defaults.voicePitch > 1.35f)
        assertFalse(defaults.voiceRate < 0.65f || defaults.voiceRate > 1.45f)
    }

    @Test
    fun `app identity and new overlay and widget strings are present`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("IA das Trevas", context.getString(R.string.app_name))
        assertEquals("G.E.M.E", context.getString(R.string.brand_company))
        assertTrue(context.getString(R.string.widget_prompt).isNotBlank())
        assertTrue(context.getString(R.string.account_link_button).isNotBlank())
        assertTrue(context.getString(R.string.overlay_open_sheet_button).isNotBlank())
    }
}
