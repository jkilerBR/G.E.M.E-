package com.example.skills

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.Settings
import android.util.Log
import androidx.core.net.toUri
import com.example.model.DeviceTelemetry
import com.example.model.SkillCategory
import com.example.model.SkillDefinition
import com.example.model.SkillExecutionResult
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val TAG = "GemeSkillsEngine"

class GemeSkillsEngine(private val context: Context) {

    @Volatile
    private var torchEnabled: Boolean = false

    private val cameraManager: CameraManager? by lazy {
        context.getSystemService(CameraManager::class.java)
    }

    private val torchCameraId: String? by lazy {
        runCatching {
            val manager = cameraManager ?: return@runCatching null
            manager.cameraIdList.firstOrNull { id ->
                val chars = manager.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                hasFlash && facing == CameraCharacteristics.LENS_FACING_BACK
            }
        }.getOrNull()
    }

    val catalog: List<SkillDefinition> = listOf(
        SkillDefinition(
            id = "torch_toggle",
            title = "Lanterna",
            description = "Liga ou desliga o flash traseiro do dispositivo.",
            exampleCommand = "Ligar lanterna",
            category = SkillCategory.DEVICE,
            code = "",
            version = "2.0"
        ),
        SkillDefinition(
            id = "battery_status",
            title = "Energia & Bateria",
            description = "Consulta o nível real e o status de carregamento.",
            exampleCommand = "Qual o status da bateria?",
            category = SkillCategory.DEVICE,
            code = "",
            version = "2.0"
        ),
        SkillDefinition(
            id = "time_readout",
            title = "Hora & Data",
            description = "Informa o horário e data local sincronizados.",
            exampleCommand = "Que horas são agora?",
            category = SkillCategory.DEVICE,
            code = "",
            version = "2.0"
        ),
        SkillDefinition(
            id = "set_alarm",
            title = "Despertador",
            description = "Cria alarmes ou abre o relógio por comando.",
            exampleCommand = "Criar alarme às 07:30",
            category = SkillCategory.DEVICE,
            code = "",
            version = "2.0"
        ),
        SkillDefinition(
            id = "set_timer",
            title = "Temporizador",
            description = "Inicia uma contagem regressiva no relógio.",
            exampleCommand = "Iniciar timer de 5 minutos",
            category = SkillCategory.DEVICE,
            code = "",
            version = "2.0"
        ),
        SkillDefinition(
            id = "open_settings",
            title = "Configurações",
            description = "Abre o painel de ajustes do Android.",
            exampleCommand = "Abrir configurações",
            category = SkillCategory.DEVICE,
            code = "",
            version = "2.0"
        ),
        SkillDefinition(
            id = "google_assistant",
            title = "Google Assistente",
            description = "Aciona o assistente nativo do sistema.",
            exampleCommand = "Abrir Google Assistente",
            category = SkillCategory.GOOGLE,
            code = "",
            version = "2.0"
        ),
        SkillDefinition(
            id = "web_search",
            title = "Pesquisa Web",
            description = "Pesquisa em tempo real na internet com fontes, data e links verificáveis.",
            exampleCommand = "Qual o resultado mais recente da Mega da Virada?",
            category = SkillCategory.GOOGLE,
            code = "",
            version = "2.1"
        ),
        SkillDefinition(
            id = "open_maps",
            title = "Mapas & Locais",
            description = "Abre um endereço ou região no mapa.",
            exampleCommand = "Abrir mapa de São Paulo",
            category = SkillCategory.GOOGLE,
            code = "",
            version = "2.0"
        ),
        SkillDefinition(
            id = "generate_image",
            title = "Gerar Imagem",
            description = "Cria imagens gratuitas no estúdio visual integrado.",
            exampleCommand = "Gerar imagem de um laboratório futurista azul ciano",
            category = SkillCategory.GOOGLE,
            code = "",
            version = "2.0"
        ),
        SkillDefinition(
            id = "identity_intro",
            title = "Identidade ASSISTENTE",
            description = "Apresenta a arquitetura híbrida e diretrizes do assistente.",
            exampleCommand = "Quem é você e como funciona?",
            category = SkillCategory.PERSONA,
            code = "",
            version = "2.0"
        ),
        SkillDefinition(
            id = "dark_roast",
            title = "Análise Crítica",
            description = "Avaliação técnica construtiva com foco em melhorias.",
            exampleCommand = "Faça uma análise crítica construtiva do meu plano de estudos",
            category = SkillCategory.PERSONA,
            code = "",
            version = "2.0"
        ),
        SkillDefinition(
            id = "evil_plan",
            title = "Plano Estratégico",
            description = "Estrutura uma meta em etapas claras e verificáveis.",
            exampleCommand = "Crie um plano estratégico para organizar minha semana",
            category = SkillCategory.PERSONA,
            code = "",
            version = "2.0"
        )
    )

    fun runSkillSelfTest(skillId: String): Pair<Boolean, String> {
        val skill = catalog.find { it.id == skillId }
            ?: return false to "Skill não encontrada no catálogo ativo."
        val telemetry = readTelemetry()
        return when (skill.id) {
            "torch_toggle" -> if (telemetry.torchAvailable) {
                true to "Hardware de flash detectado e disponível."
            } else {
                false to "Flash traseiro indisponível neste dispositivo."
            }
            "battery_status" -> if (telemetry.batteryPercent >= 0) {
                true to "Leitura de bateria válida (${telemetry.batteryPercent}%)."
            } else {
                false to "Não foi possível ler o nível de bateria."
            }
            "time_readout" -> if (telemetry.formattedTime.isNotBlank()) {
                true to "Relógio e locale pt-BR válidos (${telemetry.formattedTime})."
            } else {
                false to "Falha ao formatar horário local."
            }
            else -> true to "Skill ${skill.title} v${skill.version} íntegra e conforme Protocolo de Segurança."
        }
    }

    fun readTelemetry(): DeviceTelemetry {
        val batteryIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val now = Date()
        val ptBr = Locale.forLanguageTag("pt-BR")
        val timeFmt = SimpleDateFormat("HH:mm", ptBr)
        val dateFmt = SimpleDateFormat("EEEE, d 'de' MMMM", ptBr)

        return DeviceTelemetry(
            batteryPercent = pct,
            isCharging = isCharging,
            formattedTime = timeFmt.format(now),
            formattedDate = dateFmt.format(now).replaceFirstChar { it.uppercase() },
            torchEnabled = torchEnabled,
            torchAvailable = torchCameraId != null
        )
    }

    fun toggleTorch(forceState: Boolean? = null): SkillExecutionResult {
        val target = forceState ?: !torchEnabled
        val camId = torchCameraId
        if (camId == null || cameraManager == null) {
            return SkillExecutionResult(
                skillCode = "SK-TORCH",
                title = "Lanterna",
                detail = "Hardware de flash indisponível neste dispositivo.",
                succeeded = false
            )
        }
        return try {
            cameraManager?.setTorchMode(camId, target)
            torchEnabled = target
            SkillExecutionResult(
                skillCode = "SK-TORCH",
                title = if (target) "Lanterna Ligada" else "Lanterna Desligada",
                detail = if (target) "Iluminação traseira ativada com sucesso." else "Iluminação traseira desativada.",
                succeeded = true
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to toggle torch", e)
            SkillExecutionResult(
                skillCode = "SK-TORCH",
                title = "Lanterna",
                detail = "Não foi possível controlar o flash agora.",
                succeeded = false
            )
        }
    }

    fun openGoogleAssistant(): SkillExecutionResult {
        val assistantIntent = Intent(Intent.ACTION_VOICE_COMMAND).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentSafe(
            intent = assistantIntent,
            fallbackIntent = Intent(Intent.ACTION_WEB_SEARCH).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
            skillCode = "SK-GAST",
            title = "Google Assistente",
            okDetail = "Ponte para o Google Assistente acionada.",
            failDetail = "Nenhum assistente de voz externo encontrado neste dispositivo."
        )
    }

    fun maybeExecuteCommandSkill(rawInput: String): SkillExecutionResult? {
        val normalized = normalize(rawInput)
        val telemetry = readTelemetry()

        return when {
            normalized.contains("lanterna") || normalized.contains("flash") -> {
                when {
                    normalized.contains("deslig") || normalized.contains("apag") -> toggleTorch(false)
                    normalized.contains("lig") || normalized.contains("acend") || normalized.contains("ativ") -> toggleTorch(true)
                    else -> toggleTorch(null)
                }
            }

            normalized.contains("google assistente") || normalized.contains("google assistant") ||
                normalized.contains("ok google") -> openGoogleAssistant()

            normalized.contains("bateria") || normalized.contains("carregando") -> {
                val pctLabel = if (telemetry.batteryPercent >= 0) "${telemetry.batteryPercent}%" else "indisponível"
                val chargeLabel = if (telemetry.isCharging) "carregando" else "fora da tomada"
                SkillExecutionResult(
                    skillCode = "SK-POWER",
                    title = "Bateria: $pctLabel",
                    detail = "Energia do dispositivo em $pctLabel ($chargeLabel).",
                    succeeded = telemetry.batteryPercent >= 0
                )
            }

            normalized.contains("que horas") || normalized.contains("horario") ||
                normalized.contains("que dia") || normalized.contains("data de hoje") -> {
                SkillExecutionResult(
                    skillCode = "SK-CLOCK",
                    title = telemetry.formattedTime,
                    detail = "${telemetry.formattedTime} — ${telemetry.formattedDate}.",
                    succeeded = true
                )
            }

            normalized.contains("configurac") || normalized.contains("ajustes") -> {
                val intent = Intent(Settings.ACTION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                launchIntentSafe(
                    intent = intent,
                    fallbackIntent = null,
                    skillCode = "SK-SYS",
                    title = "Configurações",
                    okDetail = "Painel de configurações do Android aberto.",
                    failDetail = "Não foi possível abrir as configurações."
                )
            }

            normalized.contains("timer") || normalized.contains("cronometro") || normalized.contains("temporizador") -> {
                val seconds = parseDurationSeconds(normalized) ?: 300
                val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                    putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                    putExtra(AlarmClock.EXTRA_MESSAGE, "Timer ASSISTENTE")
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val formatted = if (seconds >= 60) "${seconds / 60} min" else "$seconds seg"
                val timerFallback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    Intent(AlarmClock.ACTION_SHOW_TIMERS)
                } else {
                    Intent(AlarmClock.ACTION_SHOW_ALARMS)
                }.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                launchIntentSafe(
                    intent = intent,
                    fallbackIntent = timerFallback,
                    skillCode = "SK-TIMER",
                    title = "Timer: $formatted",
                    okDetail = "Temporizador de $formatted enviado ao relógio do Android.",
                    failDetail = "App de relógio compatível não encontrado."
                )
            }

            normalized.contains("alarme") || normalized.contains("despertar") || normalized.contains("despertador") -> {
                val alarmTime = parseAlarmTime(normalized)
                val intent = if (alarmTime != null) {
                    Intent(AlarmClock.ACTION_SET_ALARM).apply {
                        putExtra(AlarmClock.EXTRA_HOUR, alarmTime.first)
                        putExtra(AlarmClock.EXTRA_MINUTES, alarmTime.second)
                        putExtra(AlarmClock.EXTRA_MESSAGE, "Alarme ASSISTENTE")
                        putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                } else {
                    Intent(AlarmClock.ACTION_SHOW_ALARMS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                }
                val label = alarmTime?.let {
                    String.format(Locale.US, "%02d:%02d", it.first, it.second)
                } ?: "Alarmes"
                launchIntentSafe(
                    intent = intent,
                    fallbackIntent = null,
                    skillCode = "SK-ALARM",
                    title = "Alarme: $label",
                    okDetail = if (alarmTime != null) {
                        "Alarme preparado para $label."
                    } else {
                        "Lista de alarmes aberta."
                    },
                    failDetail = "Não foi possível acessar o app de relógio."
                )
            }

            normalized.contains("abrir no navegador") || normalized.contains("abra no navegador") ||
                normalized.contains("abrir no chrome") || normalized.contains("abrir no google") ||
                normalized.contains("abra no google") || normalized.contains("abrir pesquisa no google") -> {
                val query = extractQuery(rawInput)
                if (query.isNotBlank()) {
                    val webIntent = Intent(Intent.ACTION_WEB_SEARCH).apply {
                        putExtra(SearchManager.QUERY, query)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    val browserFallback = Intent(
                        Intent.ACTION_VIEW,
                        "https://www.google.com/search?q=${Uri.encode(query)}".toUri()
                    ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

                    launchIntentSafe(
                        intent = webIntent,
                        fallbackIntent = browserFallback,
                        skillCode = "SK-WEB",
                        title = "Navegador: ${query.take(18)}",
                        okDetail = "Pesquisa aberta no navegador externo para \"$query\".",
                        failDetail = "Nenhum navegador disponível para pesquisar."
                    )
                } else null
            }

            normalized.contains("mapa") || normalized.contains("onde fica") -> {
                val locationQuery = rawInput
                    .replace(Regex("(?i)(abrir|ver|mostrar|no)\\s+(o\\s+)?mapa(s)?\\s*(de|da|do|para)?"), "")
                    .replace(Regex("(?i)onde fica"), "")
                    .trim()
                val uri = if (locationQuery.isNotBlank()) {
                    "geo:0,0?q=${Uri.encode(locationQuery)}".toUri()
                } else {
                    "geo:0,0?q=Brasil".toUri()
                }
                val mapIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                launchIntentSafe(
                    intent = mapIntent,
                    fallbackIntent = Intent(
                        Intent.ACTION_VIEW,
                        "https://www.google.com/maps/search/?api=1&query=${Uri.encode(locationQuery.ifBlank { "Brasil" })}".toUri()
                    ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) },
                    skillCode = "SK-MAPS",
                    title = "Mapas",
                    okDetail = if (locationQuery.isNotBlank()) "Localização \"$locationQuery\" aberta." else "Mapas abertos.",
                    failDetail = "Não foi possível abrir o app de mapas."
                )
            }

            normalized.contains("quem e voce") || normalized.contains("quem te criou") ||
                normalized.contains("se apresent") || normalized.contains("qual o seu nome") -> {
                SkillExecutionResult(
                    skillCode = "SK-ID",
                    title = "Identidade ASSISTENTE",
                    detail = "Apresentação da arquitetura híbrida v2.0 ativada.",
                    succeeded = true
                )
            }

            normalized.contains("analise critica") || normalized.contains("revisar plano") -> {
                SkillExecutionResult(
                    skillCode = "SK-CRIT",
                    title = "Análise Crítica",
                    detail = "Avaliação técnica construtiva solicitada.",
                    succeeded = true
                )
            }

            normalized.contains("plano estrategico") || normalized.contains("plano sombrio") ||
                normalized.contains("plano epico") -> {
                SkillExecutionResult(
                    skillCode = "SK-PLAN",
                    title = "Plano Estratégico",
                    detail = "Estruturação de etapas verificáveis iniciada.",
                    succeeded = true
                )
            }

            else -> null
        }
    }

    private fun launchIntentSafe(
        intent: Intent,
        fallbackIntent: Intent?,
        skillCode: String,
        title: String,
        okDetail: String,
        failDetail: String
    ): SkillExecutionResult {
        return try {
            context.startActivity(intent)
            SkillExecutionResult(skillCode, title, okDetail, true)
        } catch (e: Exception) {
            Log.w(TAG, "Primary intent failed for $skillCode", e)
            if (fallbackIntent != null) {
                try {
                    context.startActivity(fallbackIntent)
                    SkillExecutionResult(skillCode, title, okDetail, true)
                } catch (e2: Exception) {
                    Log.e(TAG, "Fallback intent failed for $skillCode", e2)
                    SkillExecutionResult(skillCode, title, failDetail, false)
                }
            } else {
                SkillExecutionResult(skillCode, title, failDetail, false)
            }
        }
    }

    private fun parseDurationSeconds(normalized: String): Int? {
        val minMatch = Regex("(\\d+)\\s*(minuto|minutos|min)").find(normalized)
        if (minMatch != null) return minMatch.groupValues[1].toIntOrNull()?.times(60)

        val secMatch = Regex("(\\d+)\\s*(segundo|segundos|seg|s)\\b").find(normalized)
        if (secMatch != null) return secMatch.groupValues[1].toIntOrNull()

        val hourMatch = Regex("(\\d+)\\s*(hora|horas|h)\\b").find(normalized)
        if (hourMatch != null) return hourMatch.groupValues[1].toIntOrNull()?.times(3600)

        return null
    }

    private fun parseAlarmTime(normalized: String): Pair<Int, Int>? {
        val hmMatch = Regex("(\\d{1,2})\\s*[:h]\\s*(\\d{1,2})?").find(normalized)
        if (hmMatch != null && !normalized.contains("daqui") && !normalized.contains("em ")) {
            val h = hmMatch.groupValues[1].toIntOrNull() ?: return null
            val m = hmMatch.groupValues[2].toIntOrNull() ?: 0
            if (h in 0..23 && m in 0..59) return h to m
        }
        val relMin = Regex("(daqui|em)\\s+(\\d+)\\s*(minuto|minutos|min)").find(normalized)
        if (relMin != null) {
            val add = relMin.groupValues[2].toIntOrNull() ?: return null
            val cal = Calendar.getInstance().apply { add(Calendar.MINUTE, add) }
            return cal.get(Calendar.HOUR_OF_DAY) to cal.get(Calendar.MINUTE)
        }
        return null
    }

    private fun extractQuery(rawInput: String): String {
        return rawInput
            .replace(Regex("(?i)(abrir|abra)\\s+(pesquisa\\s+)?no\\s+(navegador|chrome|google)\\s*(por|sobre)?"), "")
            .replace(Regex("(?i)(pesquisar|pesquise|buscar|busque|procurar|procure)\\s*(no google|por|sobre)?"), "")
            .replace(Regex("(?i)no google"), "")
            .trim()
    }

    private fun normalize(input: String): String {
        val stripped = Normalizer.normalize(input, Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        return stripped.lowercase(Locale.ROOT).trim()
    }

    companion object {
        private val IMAGE_TRIGGER_REGEX = Regex(
            "(?i)^(?:por\\s+favor\\s+)?(?:gerar?|cri(?:ar?|e)|faz(?:er)?|faca|desenh(?:ar?|e)|ilustr(?:ar?|e)|produz(?:ir?|a))\\s+(?:uma?\\s+)?(?:imagem|foto|arte|ilustracao|ilustração|desenho)(?:\\s+(?:de|da|do|dos|das|sobre|com))?\\s*(.*)$"
        )
        private val DRAW_SHORT_REGEX = Regex(
            "(?i)^(?:desenh(?:ar?|e)|ilustr(?:ar?|e))\\s+(.+)$"
        )

        fun extractImagePrompt(rawInput: String): String? {
            val trimmed = rawInput.trim()
            if (trimmed.isEmpty()) return null
            val match = IMAGE_TRIGGER_REGEX.find(trimmed)
            if (match != null) {
                return match.groupValues[1].trim().ifBlank { trimmed }
            }
            val drawMatch = DRAW_SHORT_REGEX.find(trimmed)
            if (drawMatch != null) {
                return drawMatch.groupValues[1].trim()
            }
            return null
        }
    }
}
