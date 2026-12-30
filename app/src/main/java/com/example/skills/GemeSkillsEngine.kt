package com.example.skills

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.Settings
import android.util.Log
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
            title = "Controle da Lanterna",
            description = "Liga ou desliga o flash traseiro para espantar a própria escuridão.",
            exampleCommand = "Ligar lanterna",
            category = SkillCategory.DEVICE,
            code = "SK-TORCH"
        ),
        SkillDefinition(
            id = "battery_status",
            title = "Diagnóstico de Energia",
            description = "Consulta o nível real da bateria e o estado de carregamento.",
            exampleCommand = "Qual o status da bateria?",
            category = SkillCategory.DEVICE,
            code = "SK-POWER"
        ),
        SkillDefinition(
            id = "time_readout",
            title = "Cronômetro do Abismo",
            description = "Informa a hora exata e a data atual com comentário ácido.",
            exampleCommand = "Que horas são agora?",
            category = SkillCategory.DEVICE,
            code = "SK-CLOCK"
        ),
        SkillDefinition(
            id = "set_alarm",
            title = "Despertador Somente-Quando-Necessário",
            description = "Cria alarmes ou abre o relógio do Android via comando de voz.",
            exampleCommand = "Criar alarme às 07:30",
            category = SkillCategory.DEVICE,
            code = "SK-ALARM"
        ),
        SkillDefinition(
            id = "set_timer",
            title = "Contagem Regressiva",
            description = "Inicia um timer no sistema Android com duração falada.",
            exampleCommand = "Iniciar timer de 5 minutos",
            category = SkillCategory.DEVICE,
            code = "SK-TIMER"
        ),
        SkillDefinition(
            id = "open_settings",
            title = "Configurações do Sistema",
            description = "Abre diretamente o painel de configurações do Android.",
            exampleCommand = "Abrir configurações",
            category = SkillCategory.DEVICE,
            code = "SK-SYS"
        ),
        SkillDefinition(
            id = "google_assistant",
            title = "Ponte Google Assistente",
            description = "Aciona o assistente de voz nativo do Google quando solicitado.",
            exampleCommand = "Abrir Google Assistente",
            category = SkillCategory.GOOGLE,
            code = "SK-GAST"
        ),
        SkillDefinition(
            id = "web_search",
            title = "Pesquisa Web / Google",
            description = "Dispara uma busca no Google usando o termo ditado.",
            exampleCommand = "Pesquisar no Google sobre eclipse solar",
            category = SkillCategory.GOOGLE,
            code = "SK-WEB"
        ),
        SkillDefinition(
            id = "open_maps",
            title = "Radar de Mapas",
            description = "Abre o aplicativo de mapas pesquisando um local específico.",
            exampleCommand = "Abrir mapa de São Paulo",
            category = SkillCategory.GOOGLE,
            code = "SK-MAPS"
        ),
        SkillDefinition(
            id = "identity_intro",
            title = "Apresentação G.E.M.E",
            description = "Invoca a apresentação oficial sombria e sarcástica da IA das Trevas.",
            exampleCommand = "Quem é você e quem te criou?",
            category = SkillCategory.PERSONA,
            code = "SK-ID"
        ),
        SkillDefinition(
            id = "dark_roast",
            title = "Dose de Sarcasmo",
            description = "Receba uma alfinetada elegante e teatral sobre o seu dia.",
            exampleCommand = "Me dê uma frase sombria e sarcástica",
            category = SkillCategory.PERSONA,
            code = "SK-ROAST"
        ),
        SkillDefinition(
            id = "evil_plan",
            title = "Plano Absurdo de Produtividade",
            description = "Transforma uma tarefa chata em um plano épico digno da G.E.M.E.",
            exampleCommand = "Crie um plano sombrio para eu estudar hoje",
            category = SkillCategory.PERSONA,
            code = "SK-PLAN"
        )
    )

    fun readTelemetry(): DeviceTelemetry {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val now = Date()
        val timeFmt = SimpleDateFormat("HH:mm", Locale("pt", "BR"))
        val dateFmt = SimpleDateFormat("EEEE, d 'de' MMMM", Locale("pt", "BR"))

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
                detail = if (target) "Luz ativada contra a vontade da escuridão." else "As trevas foram restauradas.",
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
                    putExtra(AlarmClock.EXTRA_MESSAGE, "Timer G.E.M.E")
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val formatted = if (seconds >= 60) "${seconds / 60} min" else "$seconds seg"
                launchIntentSafe(
                    intent = intent,
                    fallbackIntent = Intent(AlarmClock.ACTION_SHOW_TIMERS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    },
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
                        putExtra(AlarmClock.EXTRA_MESSAGE, "Alarme IA das Trevas")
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

            normalized.startsWith("pesquis") || normalized.startsWith("buscar") ||
                normalized.startsWith("procurar") || normalized.contains("no google") -> {
                val query = extractQuery(rawInput)
                if (query.isNotBlank()) {
                    val webIntent = Intent(Intent.ACTION_WEB_SEARCH).apply {
                        putExtra(SearchManager.QUERY, query)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    val browserFallback = Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://www.google.com/search?q=${Uri.encode(query)}")
                    ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

                    launchIntentSafe(
                        intent = webIntent,
                        fallbackIntent = browserFallback,
                        skillCode = "SK-WEB",
                        title = "Busca: ${query.take(22)}",
                        okDetail = "Pesquisa Google aberta para \"$query\".",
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
                    Uri.parse("geo:0,0?q=${Uri.encode(locationQuery)}")
                } else {
                    Uri.parse("geo:0,0?q=Brasil")
                }
                val mapIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                launchIntentSafe(
                    intent = mapIntent,
                    fallbackIntent = Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://www.google.com/maps/search/?api=1&query=${Uri.encode(locationQuery.ifBlank { "Brasil" })}")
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
                    title = "Identidade G.E.M.E",
                    detail = "Protocolo de apresentação oficial ativado.",
                    succeeded = true
                )
            }

            normalized.contains("sarcast") || normalized.contains("humilh") || normalized.contains("ofens") -> {
                SkillExecutionResult(
                    skillCode = "SK-ROAST",
                    title = "Modo Sarcasmo",
                    detail = "Lâmina retórica calibrada.",
                    succeeded = true
                )
            }

            normalized.contains("plano sombrio") || normalized.contains("plano epico") -> {
                SkillExecutionResult(
                    skillCode = "SK-PLAN",
                    title = "Estratégia Sombria",
                    detail = "Diretrizes da G.E.M.E em geração.",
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
            .replace(Regex("(?i)(pesquisar|pesquise|buscar|busque|procurar|procure)\\s*(no google|por|sobre)?"), "")
            .replace(Regex("(?i)no google"), "")
            .trim()
    }

    private fun normalize(input: String): String {
        val stripped = Normalizer.normalize(input, Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        return stripped.lowercase(Locale.ROOT).trim()
    }
}
