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
        assertEquals("ASSISTENTE", context.getString(R.string.app_name))
        assertEquals("ASSISTENTE", context.getString(R.string.brand_company))
        assertTrue(context.getString(R.string.history_empty_subtitle).contains("ASSISTENTE"))
        assertTrue(context.getString(R.string.persona_about_title).contains("ASSISTENTE"))
        assertTrue(context.getString(R.string.persona_about_body).contains("híbrido"))
        assertTrue(context.getString(R.string.widget_subtitle).contains("ASSISTENTE"))
        assertTrue(context.getString(R.string.widget_prompt).isNotBlank())
        assertTrue(context.getString(R.string.account_link_button).isNotBlank())
        assertTrue(context.getString(R.string.overlay_open_sheet_button).isNotBlank())
        assertTrue(context.getString(R.string.image_studio_generate_cta).isNotBlank())
    }

    @Test
    fun `sanitizeForSpeech and stripInternalCodes remove SK- prefixes cleanly`() {
        val sampleWithCodes = "[SKILL GEME EXECUTADA: SK-TORCH] SK-TORCH • Lanterna ligada, mortal."
        val cleanedAi = com.example.ai.DarkAiRepository.stripInternalCodes(sampleWithCodes)
        val cleanedSpeech = VoiceController.sanitizeForSpeech(sampleWithCodes)

        assertFalse("AI text must not contain SK- code: $cleanedAi", cleanedAi.contains("SK-"))
        assertFalse("Speech text must not contain SK- code: $cleanedSpeech", cleanedSpeech.contains("SK-"))
        assertTrue(cleanedAi.contains("Lanterna ligada"))
        assertTrue(cleanedSpeech.contains("Lanterna ligada"))
    }

    @Test
    fun `skills catalog exposes zero SK- codes and includes image generation`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = com.example.skills.GemeSkillsEngine(context)
        assertTrue(engine.catalog.all { !it.code.contains("SK-") && it.code.isBlank() })
        assertTrue(engine.catalog.any { it.id == "generate_image" })
    }

    @Test
    fun `system instruction and enriched prompts use GEME and never leak SK- codes`() {
        val repo = com.example.ai.DarkAiRepository()
        val settings = PersonaSettings()
        val telemetry = com.example.model.DeviceTelemetry(
            batteryPercent = 82,
            isCharging = false,
            formattedTime = "14:30",
            formattedDate = "Quarta-feira, 30 de dezembro",
            torchEnabled = true,
            torchAvailable = true
        )
        val skillResult = com.example.model.SkillExecutionResult(
            skillCode = "SK-TORCH",
            title = "Lanterna Ligada",
            detail = "Luz ativada.",
            succeeded = true
        )
        val systemPrompt = repo.buildSystemInstructionText(settings)
        val enrichedPrompt = repo.buildEnrichedPrompt("Ligar lanterna", telemetry, skillResult)

        assertTrue(systemPrompt.contains("ASSISTENTE"))
        assertFalse(systemPrompt.contains("G.E.M.E"))
        assertFalse(enrichedPrompt.contains("G.E.M.E"))
        assertFalse(enrichedPrompt.contains("SK-TORCH"))
        assertTrue(enrichedPrompt.contains("Lanterna Ligada"))
    }

    @Test
    fun `extractImagePrompt detects natural Portuguese image requests`() {
        assertEquals(
            "um castelo gótico roxo",
            com.example.skills.GemeSkillsEngine.extractImagePrompt("Gerar imagem de um castelo gótico roxo")
        )
        assertEquals(
            "um dragão de obsidiana",
            com.example.skills.GemeSkillsEngine.extractImagePrompt("desenhe um dragão de obsidiana")
        )
        assertEquals(
            null,
            com.example.skills.GemeSkillsEngine.extractImagePrompt("Que horas são agora?")
        )
    }

    @Test
    fun `question suite local routing latency and model config validation`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = com.example.skills.GemeSkillsEngine(context)
        val repo = com.example.ai.DarkAiRepository()
        val telemetry = engine.readTelemetry()
        val settings = PersonaSettings()

        val questions = listOf(
            "Quem é você e quem te criou?",
            "Que horas são agora?",
            "Qual o status da bateria?",
            "Me dê uma frase sombria e sarcástica",
            "Crie um plano sombrio para estudar",
            "Qual a capital do Brasil?",
            "Me explique buracos negros em 2 frases",
            "Gerar imagem de um gato gótico"
        )

        val timings = mutableListOf<String>()
        questions.forEach { q ->
            val startNs = System.nanoTime()
            val imgPrompt = com.example.skills.GemeSkillsEngine.extractImagePrompt(q)
            val skill = if (imgPrompt == null) engine.maybeExecuteCommandSkill(q) else null
            val prompt = repo.buildEnrichedPrompt(q, telemetry, skill)
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
            assertFalse(prompt.contains("G.E.M.E"))
            assertFalse(prompt.contains("SK-POWER"))
            assertFalse(prompt.contains("SK-CLOCK"))
            assertFalse(prompt.contains("SK-ID"))
            assertFalse(prompt.contains("SK-ROAST"))
            assertFalse(prompt.contains("SK-PLAN"))
            timings.add("\"$q\" -> ${String.format(java.util.Locale.US, "%.2f", elapsedMs)}ms (img=${imgPrompt != null}, skill=${skill?.title ?: "nenhuma"})")
        }

        // Verify latency-optimized model routing constants
        assertEquals("gemini-3.5-flash-lite", com.example.ai.PRIMARY_MODEL)
        assertEquals("gemini-4-hydrogen", com.example.ai.FALLBACK_MODEL)
        assertEquals("pollinations-free", com.example.ai.FREE_IMAGE_MODEL_ID)
        assertEquals("aihorde-free", com.example.ai.FREE_IMAGE_FALLBACK_MODEL_ID)
        assertTrue(com.example.ai.PRIMARY_TIMEOUT_MS <= 15_000L)
        assertEquals("480ms", com.example.ai.DarkAiRepository.formatLatency(480L))
        assertEquals("2,4s", com.example.ai.DarkAiRepository.formatLatency(2_420L))

        println("GEME_LOCAL_BENCHMARK:\n" + timings.joinToString("\n"))
    }

    @Test
    fun `github update checker compares versions and validates safe repo urls`() {
        assertTrue(com.example.cloud.GitHubUpdateChecker.isVersionNewer("v1.1", "1.0"))
        assertTrue(com.example.cloud.GitHubUpdateChecker.isVersionNewer("2.0.1", "1.9.9"))
        assertFalse(com.example.cloud.GitHubUpdateChecker.isVersionNewer("v1.0", "1.0"))
        assertFalse(com.example.cloud.GitHubUpdateChecker.isVersionNewer("0.9.5", "1.0"))

        assertTrue(com.example.cloud.GitHubUpdateChecker.isSafeGitHubUrl("https://github.com/jkilerBR/G.E.M.E-/releases/tag/v1.1"))
        assertFalse(com.example.cloud.GitHubUpdateChecker.isSafeGitHubUrl("http://github.com/jkilerBR/G.E.M.E-/releases"))
        assertFalse(com.example.cloud.GitHubUpdateChecker.isSafeGitHubUrl("https://evil.example.com/app.apk"))
        assertFalse(com.example.cloud.GitHubUpdateChecker.isSafeGitHubUrl("https://github.com/otheruser/otherrepo"))
    }

    @Test
    fun `github update checker parses releases and latest commits correctly`() {
        val releaseJson = """
            {
              "tag_name": "v1.2.0",
              "name": "GEME v1.2",
              "body": "Melhorias de velocidade e Nano Banana.",
              "published_at": "2026-12-30T00:00:00Z",
              "html_url": "https://github.com/jkilerBR/G.E.M.E-/releases/tag/v1.2.0",
              "assets": [
                {
                  "name": "ia-das-trevas.apk",
                  "browser_download_url": "https://github.com/jkilerBR/G.E.M.E-/releases/download/v1.2.0/ia-das-trevas.apk"
                }
              ]
            }
        """.trimIndent()
        val parsed = com.example.cloud.GitHubUpdateChecker.parseLatestRelease(releaseJson, "1.0")
        assertTrue(parsed is com.example.cloud.AppUpdateUiState.UpdateAvailable)
        val avail = parsed as com.example.cloud.AppUpdateUiState.UpdateAvailable
        assertEquals("v1.2.0", avail.latestVersion)
        assertTrue(avail.isRelease)
        assertTrue(avail.downloadOrPageUrl.endsWith(".apk"))

        val commitJson = """
            [
              {
                "sha": "abcdef1234567890",
                "html_url": "https://github.com/jkilerBR/G.E.M.E-/commit/abcdef1234567890",
                "commit": {
                  "message": "feat: atualiza prompts da GEME",
                  "committer": { "date": "2026-12-30T01:00:00Z" }
                }
              }
            ]
        """.trimIndent()
        val newCommit = com.example.cloud.GitHubUpdateChecker.parseLatestCommit(commitJson, "1.0", "111111111111")
        assertTrue(newCommit.uiState is com.example.cloud.AppUpdateUiState.UpdateAvailable)
        assertEquals("abcdef1234567890", newCommit.latestCommitSha)

        val sameCommit = com.example.cloud.GitHubUpdateChecker.parseLatestCommit(commitJson, "1.0", "abcdef1234567890")
        assertTrue(sameCommit.uiState is com.example.cloud.AppUpdateUiState.UpToDate)
    }

    @Test
    fun `free image repository builds safe encoded pollinations urls for all aspects`() {
        val square = com.example.ai.FreeImageRepository.buildPollinationsUrl(
            prompt = "castelo gótico roxo",
            aspect = com.example.model.ImageAspectOption.SQUARE,
            seed = 42
        )
        assertTrue(square.startsWith("https://image.pollinations.ai/prompt/"))
        assertTrue(square.contains("castelo%20g%C3%B3tico%20roxo"))
        assertTrue(square.contains("width=768&height=768"))
        assertTrue(square.contains("seed=42"))
        assertTrue(square.contains("nologo=true"))

        assertEquals(768 to 432, com.example.ai.FreeImageRepository.dimensionsFor(com.example.model.ImageAspectOption.LANDSCAPE))
        assertEquals(432 to 768, com.example.ai.FreeImageRepository.dimensionsFor(com.example.model.ImageAspectOption.PORTRAIT))

        val (hw, hh) = com.example.ai.FreeImageRepository.hordeDimensionsFor(com.example.model.ImageAspectOption.LANDSCAPE)
        assertTrue(hw % 64 == 0 && hh % 64 == 0)
        val hordeBody = com.example.ai.FreeImageRepository.buildAiHordeRequestBody("foto de banana", com.example.model.ImageAspectOption.SQUARE)
        assertEquals("foto de banana", hordeBody.getString("prompt"))
        assertEquals(512, hordeBody.getJSONObject("params").getInt("width"))
        assertEquals(512, hordeBody.getJSONObject("params").getInt("height"))

        val statusJson = org.json.JSONObject("""{"done":true,"generations":[{"img":"https://r2.stablehorde.net/sample.webp"}]}""")
        assertEquals(
            "https://r2.stablehorde.net/sample.webp",
            com.example.ai.FreeImageRepository.extractAiHordeImageRef(statusJson)
        )
    }
}
