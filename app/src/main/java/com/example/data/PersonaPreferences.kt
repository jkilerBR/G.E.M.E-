package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.PersonaArchetype
import com.example.model.PersonaSettings
import com.example.model.SarcasmLevel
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
        val LAST_SEEN_COMMIT_SHA = stringPreferencesKey("last_seen_commit_sha")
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
            voicePitch = (prefs[Keys.VOICE_PITCH] ?: 0.80f).coerceIn(0.55f, 1.35f),
            voiceRate = (prefs[Keys.VOICE_RATE] ?: 0.98f).coerceIn(0.65f, 1.45f)
        )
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

    suspend fun applySettings(settings: PersonaSettings) {
        context.personaDataStore.edit { prefs ->
            prefs[Keys.SARCASM] = settings.sarcasmLevel.name
            prefs[Keys.ARCHETYPE] = settings.archetype.name
            prefs[Keys.AUTO_SPEAK] = settings.autoSpeak
            prefs[Keys.VOICE_PITCH] = settings.voicePitch.coerceIn(0.55f, 1.35f)
            prefs[Keys.VOICE_RATE] = settings.voiceRate.coerceIn(0.65f, 1.45f)
        }
    }

    val lastSeenCommitShaFlow: Flow<String?> = context.personaDataStore.data.map { prefs ->
        prefs[Keys.LAST_SEEN_COMMIT_SHA]?.takeIf { it.isNotBlank() }
    }

    suspend fun setLastSeenCommitSha(sha: String) {
        context.personaDataStore.edit { it[Keys.LAST_SEEN_COMMIT_SHA] = sha.trim() }
    }
}
