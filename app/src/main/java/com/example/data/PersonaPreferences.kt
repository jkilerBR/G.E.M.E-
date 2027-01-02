package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AdaptivePersonalityProfile
import com.example.model.AdaptiveUiConfig
import com.example.model.PersonaArchetype
import com.example.model.PersonaSettings
import com.example.model.SarcasmLevel
import com.example.voice.VoiceAssistantSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.personaDataStore by preferencesDataStore(name = "geme_persona_prefs")

class PersonaPreferences(private val context: Context) {

    private object Keys {
        val SARCASM = stringPreferencesKey("sarcasm_level")
        val ARCHETYPE = stringPreferencesKey("persona_archetype")
        val AUTO_SPEAK = booleanPreferencesKey("auto_speak")
        val VOICE_PITCH = floatPreferencesKey("voice_pitch")
        val VOICE_RATE = floatPreferencesKey("voice_rate")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        val LAST_SEEN_COMMIT_SHA = stringPreferencesKey("last_seen_commit_sha")
        val UI_CONFIG_JSON = stringPreferencesKey("adaptive_ui_config_json")
        val UI_CONFIG_PREVIOUS_JSON = stringPreferencesKey("adaptive_ui_config_prev_json")
        val PERSONALITY_PROFILE_JSON = stringPreferencesKey("adaptive_personality_profile_json")
        val DISABLED_SKILLS_CSV = stringPreferencesKey("disabled_skills_csv")
        val VOICE_ASSISTANT_SETTINGS_JSON = stringPreferencesKey("voice_assistant_settings_json")
    }

    val settingsFlow: Flow<PersonaSettings> = context.personaDataStore.data.map { prefs ->
        val sarcasm = prefs[Keys.SARCASM]?.let { name ->
            SarcasmLevel.entries.find { it.name == name }
        } ?: SarcasmLevel.SHARP
        val archetype = prefs[Keys.ARCHETYPE]?.let { name ->
            PersonaArchetype.entries.find { it.name == name }
        } ?: PersonaArchetype.GOTHIC
        PersonaSettings(
            sarcasmLevel = sarcasm,
            archetype = archetype,
            autoSpeak = prefs[Keys.AUTO_SPEAK] ?: true,
            voicePitch = (prefs[Keys.VOICE_PITCH] ?: 0.96f).coerceIn(0.55f, 1.35f),
            voiceRate = (prefs[Keys.VOICE_RATE] ?: 1.00f).coerceIn(0.65f, 1.45f),
            reducedMotion = prefs[Keys.REDUCED_MOTION] ?: false
        )
    }

    val uiConfigFlow: Flow<AdaptiveUiConfig> = context.personaDataStore.data.map { prefs ->
        AdaptiveUiConfig.fromJsonString(prefs[Keys.UI_CONFIG_JSON]) ?: AdaptiveUiConfig()
    }

    val previousUiConfigFlow: Flow<AdaptiveUiConfig?> = context.personaDataStore.data.map { prefs ->
        AdaptiveUiConfig.fromJsonString(prefs[Keys.UI_CONFIG_PREVIOUS_JSON])
    }

    val isUiConfigCorruptFlow: Flow<Boolean> = context.personaDataStore.data.map { prefs ->
        val raw = prefs[Keys.UI_CONFIG_JSON]
        !raw.isNullOrBlank() && AdaptiveUiConfig.fromJsonString(raw) == null
    }

    suspend fun saveUiConfig(newConfig: AdaptiveUiConfig, storePrevious: Boolean = true) {
        context.personaDataStore.edit { prefs ->
            if (storePrevious) {
                val currentRaw = prefs[Keys.UI_CONFIG_JSON] ?: AdaptiveUiConfig().toJsonString()
                prefs[Keys.UI_CONFIG_PREVIOUS_JSON] = currentRaw
            }
            prefs[Keys.UI_CONFIG_JSON] = newConfig.toJsonString()
        }
    }

    suspend fun rollbackUiConfig(): AdaptiveUiConfig? {
        var restored: AdaptiveUiConfig? = null
        context.personaDataStore.edit { prefs ->
            val prev = AdaptiveUiConfig.fromJsonString(prefs[Keys.UI_CONFIG_PREVIOUS_JSON])
            if (prev != null) {
                restored = prev.copy(
                    lastAdjustedBy = "Reversão do usuário",
                    lastAdjustmentReason = "Configuração anterior restaurada",
                    lastAdjustedAtMs = System.currentTimeMillis()
                )
                prefs[Keys.UI_CONFIG_JSON] = restored!!.toJsonString()
                prefs.remove(Keys.UI_CONFIG_PREVIOUS_JSON)
            }
        }
        return restored
    }

    suspend fun resetUiConfig(keepAutoApply: Boolean = true): AdaptiveUiConfig {
        val defaults = AdaptiveUiConfig(
            autoApplyUiAdjustments = keepAutoApply,
            lastAdjustedBy = "Restauração",
            lastAdjustmentReason = "Padrão de fábrica restaurado",
            lastAdjustedAtMs = System.currentTimeMillis()
        )
        saveUiConfig(defaults, storePrevious = true)
        return defaults
    }

    suspend fun setSarcasmLevel(level: SarcasmLevel) {
        context.personaDataStore.edit { it[Keys.SARCASM] = level.name }
    }

    suspend fun setArchetype(archetype: PersonaArchetype) {
        context.personaDataStore.edit { it[Keys.ARCHETYPE] = archetype.name }
    }

    suspend fun setAutoSpeak(enabled: Boolean) {
        context.personaDataStore.edit { it[Keys.AUTO_SPEAK] = enabled }
    }

    suspend fun setVoicePitch(pitch: Float) {
        context.personaDataStore.edit { it[Keys.VOICE_PITCH] = pitch.coerceIn(0.55f, 1.35f) }
    }

    suspend fun setVoiceRate(rate: Float) {
        context.personaDataStore.edit { it[Keys.VOICE_RATE] = rate.coerceIn(0.65f, 1.45f) }
    }

    suspend fun setReducedMotion(enabled: Boolean) {
        context.personaDataStore.edit { it[Keys.REDUCED_MOTION] = enabled }
    }

    suspend fun applySettings(settings: PersonaSettings) {
        context.personaDataStore.edit { prefs ->
            prefs[Keys.SARCASM] = settings.sarcasmLevel.name
            prefs[Keys.ARCHETYPE] = settings.archetype.name
            prefs[Keys.AUTO_SPEAK] = settings.autoSpeak
            prefs[Keys.VOICE_PITCH] = settings.voicePitch.coerceIn(0.55f, 1.35f)
            prefs[Keys.VOICE_RATE] = settings.voiceRate.coerceIn(0.65f, 1.45f)
            // Keep local reduced-motion preference untouched by remote persona sync
        }
    }

    val lastSeenCommitShaFlow: Flow<String?> = context.personaDataStore.data.map { prefs ->
        prefs[Keys.LAST_SEEN_COMMIT_SHA]?.takeIf { it.isNotBlank() }
    }

    suspend fun setLastSeenCommitSha(sha: String) {
        context.personaDataStore.edit { it[Keys.LAST_SEEN_COMMIT_SHA] = sha.trim() }
    }

    val personalityProfileFlow: Flow<AdaptivePersonalityProfile> = context.personaDataStore.data.map { prefs ->
        AdaptivePersonalityProfile.fromJsonString(prefs[Keys.PERSONALITY_PROFILE_JSON])
            ?: AdaptivePersonalityProfile()
    }

    suspend fun savePersonalityProfile(profile: AdaptivePersonalityProfile) {
        context.personaDataStore.edit { prefs ->
            prefs[Keys.PERSONALITY_PROFILE_JSON] = profile.toJsonString()
        }
    }

    suspend fun resetPersonalityProfile(): AdaptivePersonalityProfile {
        val defaults = AdaptivePersonalityProfile(
            lastEvolutionNote = "Perfil redefinido pelo usuário.",
            lastEvolvedAtMs = System.currentTimeMillis()
        )
        savePersonalityProfile(defaults)
        return defaults
    }

    val disabledSkillsFlow: Flow<Set<String>> = context.personaDataStore.data.map { prefs ->
        prefs[Keys.DISABLED_SKILLS_CSV]
            .orEmpty()
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()
    }

    suspend fun setSkillEnabled(skillId: String, enabled: Boolean) {
        context.personaDataStore.edit { prefs ->
            val current = prefs[Keys.DISABLED_SKILLS_CSV]
                .orEmpty()
                .split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toMutableSet()
            if (enabled) current.remove(skillId) else current.add(skillId)
            prefs[Keys.DISABLED_SKILLS_CSV] = current.joinToString(",")
        }
    }

    val voiceAssistantSettingsFlow: Flow<VoiceAssistantSettings> = context.personaDataStore.data.map { prefs ->
        VoiceAssistantSettings.fromJsonString(prefs[Keys.VOICE_ASSISTANT_SETTINGS_JSON])
            ?: VoiceAssistantSettings()
    }

    suspend fun saveVoiceAssistantSettings(settings: VoiceAssistantSettings) {
        context.personaDataStore.edit { prefs ->
            prefs[Keys.VOICE_ASSISTANT_SETTINGS_JSON] = settings.toJsonString()
        }
    }
}
