package com.example.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import com.example.data.NetworkUsageCategory
import com.example.data.NetworkUsageTracker
import com.example.model.ImageAspectOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.random.Random

private const val TAG = "FreeImageRepository"
internal const val FREE_IMAGE_MODEL_ID = "pollinations-free"
internal const val FREE_IMAGE_FALLBACK_MODEL_ID = "aihorde-free"

private const val POLLINATIONS_CONNECT_TIMEOUT_MS = 12_000
private const val POLLINATIONS_READ_TIMEOUT_MS = 35_000
private const val POLLINATIONS_TIMEOUT_MS = 40_000L

private const val HORDE_BASE_URL = "https://stablehorde.net/api/v2"
private const val HORDE_ANONYMOUS_KEY = "0000000000"
private const val HORDE_CLIENT_AGENT = "IA-das-Trevas-GEME:1.0:https://github.com/jkilerBR/G.E.M.E-"
private const val HORDE_CONNECT_TIMEOUT_MS = 12_000
private const val HORDE_READ_TIMEOUT_MS = 20_000
private const val HORDE_POLL_INTERVAL_MS = 3_500L
private const val HORDE_MAX_WAIT_MS = 100_000L

private const val MAX_PROMPT_LENGTH = 500
private const val MAX_IMAGE_BYTES = 10 * 1024 * 1024 // 10 MB safety cap

data class ImageGenerationResult(
    val bitmap: Bitmap,
    val elapsedMs: Long,
    val modelUsed: String
)

class FreeImageRateLimitException(message: String) : Exception(message)

class FreeImageRepository(
    private val networkTracker: NetworkUsageTracker? = null
) {

    suspend fun generateImage(
        prompt: String,
        aspect: ImageAspectOption,
        seed: Int = Random.nextInt(1, Int.MAX_VALUE)
    ): ImageGenerationResult {
        val sanitizedPrompt = prompt.trim().take(MAX_PROMPT_LENGTH)
        if (sanitizedPrompt.isEmpty()) {
            throw IllegalArgumentException("Descreva a imagem antes de gerar.")
        }

        val startedNs = System.nanoTime()

        // 1. Try Pollinations.ai first (fastest when healthy)
        val pollinationsError = try {
            val result = withTimeout(POLLINATIONS_TIMEOUT_MS) {
                withContext(Dispatchers.IO) {
                    generateViaPollinations(sanitizedPrompt, aspect, seed, startedNs)
                }
            }
            return result
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Pollinations failed; falling back to AI Horde", e)
            e
        }

        // 2. Automatic fallback to AI Horde decentralized free cluster (anonymous mode)
        return try {
            withTimeout(HORDE_MAX_WAIT_MS) {
                generateViaAiHorde(sanitizedPrompt, aspect, startedNs)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (hordeError: Exception) {
            Log.e(TAG, "AI Horde fallback also failed", hordeError)
            val pMsg = pollinationsError.localizedMessage?.take(90) ?: "indisponível"
            val hMsg = hordeError.localizedMessage?.take(120) ?: "indisponível"
            throw IllegalStateException(
                "Os dois servidores gratuitos falharam agora.\n• Pollinations: $pMsg\n• AI Horde: $hMsg"
            )
        }
    }

    private fun generateViaPollinations(
        prompt: String,
        aspect: ImageAspectOption,
        seed: Int,
        startedNs: Long
    ): ImageGenerationResult {
        val urlString = buildPollinationsUrl(prompt, aspect, seed)
        val bytes = downloadImageBytes(
            urlString = urlString,
            connectTimeoutMs = POLLINATIONS_CONNECT_TIMEOUT_MS,
            readTimeoutMs = POLLINATIONS_READ_TIMEOUT_MS,
            providerLabel = "Pollinations"
        )
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: throw IllegalStateException("Imagem recebida inválida.")
        val elapsedMs = (System.nanoTime() - startedNs) / 1_000_000L
        Log.d(TAG, "Pollinations image generated elapsedMs=$elapsedMs bytes=${bytes.size}")
        return ImageGenerationResult(
            bitmap = bitmap,
            elapsedMs = elapsedMs,
            modelUsed = FREE_IMAGE_MODEL_ID
        )
    }

    private suspend fun generateViaAiHorde(
        prompt: String,
        aspect: ImageAspectOption,
        startedNs: Long
    ): ImageGenerationResult {
        val jobId = withContext(Dispatchers.IO) {
            val payload = buildAiHordeRequestBody(prompt, aspect)
            val submitJson = postJson(
                urlString = "$HORDE_BASE_URL/generate/async",
                jsonBody = payload
            )
            submitJson.optString("id").takeIf { it.isNotBlank() }
                ?: throw IllegalStateException(
                    submitJson.optString("message").ifBlank { "AI Horde não retornou ID de tarefa." }
                )
        }

        Log.d(TAG, "AI Horde job submitted id=$jobId")

        while (true) {
            delay(HORDE_POLL_INTERVAL_MS)
            val checkJson = withContext(Dispatchers.IO) {
                getJson("$HORDE_BASE_URL/generate/check/$jobId")
            }
            if (checkJson.optBoolean("faulted", false)) {
                throw IllegalStateException("AI Horde falhou ao processar este prompt.")
            }
            if (!checkJson.optBoolean("is_possible", true)) {
                throw IllegalStateException("Sem workers gratuitos disponíveis no AI Horde agora.")
            }
            if (checkJson.optBoolean("done", false)) {
                break
            }
        }

        val bitmap = withContext(Dispatchers.IO) {
            val statusJson = getJson("$HORDE_BASE_URL/generate/status/$jobId")
            val imageRef = extractAiHordeImageRef(statusJson)
                ?: throw IllegalStateException("AI Horde finalizou sem retornar imagem.")
            if (imageRef.startsWith("https://", ignoreCase = true)) {
                val bytes = downloadImageBytes(
                    urlString = imageRef,
                    connectTimeoutMs = HORDE_CONNECT_TIMEOUT_MS,
                    readTimeoutMs = POLLINATIONS_READ_TIMEOUT_MS,
                    providerLabel = "AI Horde CDN"
                )
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?: throw IllegalStateException("Não foi possível decodificar a imagem do AI Horde.")
            } else {
                val rawBase64 = imageRef.substringAfter(",", missingDelimiterValue = imageRef)
                val decoded = Base64.decode(rawBase64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(decoded, 0, decoded.size)
                    ?: throw IllegalStateException("Não foi possível decodificar a imagem em base64.")
            }
        }

        val elapsedMs = (System.nanoTime() - startedNs) / 1_000_000L
        Log.d(TAG, "AI Horde image generated elapsedMs=$elapsedMs")
        return ImageGenerationResult(
            bitmap = bitmap,
            elapsedMs = elapsedMs,
            modelUsed = FREE_IMAGE_FALLBACK_MODEL_ID
        )
    }

    private fun downloadImageBytes(
        urlString: String,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        providerLabel: String
    ): ByteArray {
        val startedNs = System.nanoTime()
        val sentBytes = NetworkUsageTracker.urlRequestBytes(urlString, method = "GET")
        var receivedBytes = 0L
        var succeeded = false
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = true
                setRequestProperty("Accept", "image/*")
                setRequestProperty("User-Agent", HORDE_CLIENT_AGENT)
            }

            val code = connection.responseCode
            if (code == 429) {
                throw FreeImageRateLimitException("$providerLabel atingiu limite temporário (HTTP 429).")
            }
            if (code != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("HTTP $code")
            }

            val contentType = connection.contentType.orEmpty().lowercase()
            if (contentType.isNotBlank() && !contentType.startsWith("image/")) {
                throw IllegalStateException("Resposta não é imagem ($contentType).")
            }

            val bytes = connection.inputStream.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8 * 1024)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_IMAGE_BYTES) {
                        throw IllegalStateException("Imagem acima do limite de 10 MB.")
                    }
                    output.write(buffer, 0, read)
                }
                output.toByteArray()
            }
            receivedBytes = bytes.size.toLong()
            succeeded = true
            return bytes
        } finally {
            connection?.disconnect()
            val elapsedMs = (System.nanoTime() - startedNs) / 1_000_000L
            networkTracker?.record(
                category = NetworkUsageCategory.IMAGE_GEN,
                label = "Imagem ($providerLabel)",
                bytesSent = sentBytes,
                bytesReceived = receivedBytes,
                durationMs = elapsedMs,
                succeeded = succeeded,
                isEstimatedPayload = false
            )
        }
    }

    private fun postJson(urlString: String, jsonBody: JSONObject): JSONObject {
        val startedNs = System.nanoTime()
        val bodyBytes = jsonBody.toString().toByteArray(Charsets.UTF_8)
        val sentBytes = NetworkUsageTracker.urlRequestBytes(urlString, method = "POST", bodyBytes = bodyBytes.size.toLong())
        var receivedBytes = 0L
        var succeeded = false
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = HORDE_CONNECT_TIMEOUT_MS
                readTimeout = HORDE_READ_TIMEOUT_MS
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("apikey", HORDE_ANONYMOUS_KEY)
                setRequestProperty("Client-Agent", HORDE_CLIENT_AGENT)
            }
            connection.outputStream.use { out ->
                out.write(bodyBytes)
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            receivedBytes = NetworkUsageTracker.utf8Size(body)
            if (code !in 200..299) {
                val msg = runCatching { JSONObject(body).optString("message") }.getOrNull()
                    ?.takeIf { it.isNotBlank() } ?: "HTTP $code"
                throw IllegalStateException(msg)
            }
            succeeded = true
            return JSONObject(body)
        } finally {
            connection?.disconnect()
            val elapsedMs = (System.nanoTime() - startedNs) / 1_000_000L
            networkTracker?.record(
                category = NetworkUsageCategory.IMAGE_GEN,
                label = "AI Horde (envio)",
                bytesSent = sentBytes,
                bytesReceived = receivedBytes,
                durationMs = elapsedMs,
                succeeded = succeeded,
                isEstimatedPayload = false
            )
        }
    }

    private fun getJson(urlString: String): JSONObject {
        val startedNs = System.nanoTime()
        val sentBytes = NetworkUsageTracker.urlRequestBytes(urlString, method = "GET")
        var receivedBytes = 0L
        var succeeded = false
        val stepLabel = if (urlString.contains("/status/")) "AI Horde (status)" else "AI Horde (fila)"
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = HORDE_CONNECT_TIMEOUT_MS
                readTimeout = HORDE_READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Client-Agent", HORDE_CLIENT_AGENT)
            }
            val code = connection.responseCode
            val body = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            receivedBytes = NetworkUsageTracker.utf8Size(body)
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code")
            }
            succeeded = true
            return JSONObject(body)
        } finally {
            connection?.disconnect()
            val elapsedMs = (System.nanoTime() - startedNs) / 1_000_000L
            networkTracker?.record(
                category = NetworkUsageCategory.IMAGE_GEN,
                label = stepLabel,
                bytesSent = sentBytes,
                bytesReceived = receivedBytes,
                durationMs = elapsedMs,
                succeeded = succeeded,
                isEstimatedPayload = false
            )
        }
    }

    companion object {
        internal fun dimensionsFor(aspect: ImageAspectOption): Pair<Int, Int> = when (aspect) {
            ImageAspectOption.SQUARE -> 768 to 768
            ImageAspectOption.LANDSCAPE -> 768 to 432
            ImageAspectOption.PORTRAIT -> 432 to 768
        }

        // Multiples of 64 within anonymous AI Horde kudos-free limits.
        internal fun hordeDimensionsFor(aspect: ImageAspectOption): Pair<Int, Int> = when (aspect) {
            ImageAspectOption.SQUARE -> 512 to 512
            ImageAspectOption.LANDSCAPE -> 576 to 320
            ImageAspectOption.PORTRAIT -> 320 to 576
        }

        internal fun buildPollinationsUrl(
            prompt: String,
            aspect: ImageAspectOption,
            seed: Int
        ): String {
            val (width, height) = dimensionsFor(aspect)
            val encodedPrompt = URLEncoder.encode(prompt.trim().take(MAX_PROMPT_LENGTH), "UTF-8")
                .replace("+", "%20")
            val safeSeed = seed.coerceAtLeast(1)
            return "https://image.pollinations.ai/prompt/$encodedPrompt?width=$width&height=$height&seed=$safeSeed&nologo=true"
        }

        internal fun buildAiHordeRequestBody(prompt: String, aspect: ImageAspectOption): JSONObject {
            val (width, height) = hordeDimensionsFor(aspect)
            val params = JSONObject().apply {
                put("width", width)
                put("height", height)
                put("steps", 20)
                put("cfg_scale", 7.0)
                put("sampler_name", "k_euler")
                put("n", 1)
            }
            return JSONObject().apply {
                put("prompt", prompt.trim().take(MAX_PROMPT_LENGTH))
                put("params", params)
                put("nsfw", false)
                put("censor_nsfw", true)
                put("r2", true)
            }
        }

        internal fun extractAiHordeImageRef(statusJson: JSONObject): String? {
            val arr = statusJson.optJSONArray("generations") ?: return null
            if (arr.length() == 0) return null
            val first = arr.optJSONObject(0) ?: return null
            return first.optString("img").takeIf { it.isNotBlank() }
        }
    }
}
