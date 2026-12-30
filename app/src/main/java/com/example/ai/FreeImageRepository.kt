package com.example.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.example.model.ImageAspectOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.random.Random

private const val TAG = "FreeImageRepository"
internal const val FREE_IMAGE_MODEL_ID = "pollinations-free"
internal const val FREE_IMAGE_TIMEOUT_MS = 65_000L
private const val FREE_IMAGE_CONNECT_TIMEOUT_MS = 15_000
private const val FREE_IMAGE_READ_TIMEOUT_MS = 60_000
private const val MAX_PROMPT_LENGTH = 500
private const val MAX_IMAGE_BYTES = 10 * 1024 * 1024 // 10 MB safety cap

class FreeImageRateLimitException(message: String) : Exception(message)

class FreeImageRepository {

    suspend fun generateImage(
        prompt: String,
        aspect: ImageAspectOption,
        seed: Int = Random.nextInt(1, Int.MAX_VALUE)
    ): ImageGenerationResult = withTimeout(FREE_IMAGE_TIMEOUT_MS) {
        withContext(Dispatchers.IO) {
            val sanitizedPrompt = prompt.trim().take(MAX_PROMPT_LENGTH)
            if (sanitizedPrompt.isEmpty()) {
                throw IllegalArgumentException("Descreva a imagem antes de gerar.")
            }

            val urlString = buildPollinationsUrl(sanitizedPrompt, aspect, seed)
            val startedNs = System.nanoTime()
            var connection: HttpURLConnection? = null

            try {
                connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = FREE_IMAGE_CONNECT_TIMEOUT_MS
                    readTimeout = FREE_IMAGE_READ_TIMEOUT_MS
                    instanceFollowRedirects = true
                    setRequestProperty("Accept", "image/*")
                    setRequestProperty("User-Agent", "IADasTrevas-GEME/1.0")
                }

                val code = connection.responseCode
                if (code == 429) {
                    throw FreeImageRateLimitException(
                        "Limite gratuito temporário atingido (cerca de 1 imagem a cada 45s por rede). Aguarde um instante e tente novamente."
                    )
                }
                if (code != HttpURLConnection.HTTP_OK) {
                    throw IllegalStateException(
                        "O gerador gratuito retornou erro HTTP $code. Tente novamente em instantes."
                    )
                }

                val contentType = connection.contentType.orEmpty().lowercase()
                if (contentType.isNotBlank() && !contentType.startsWith("image/")) {
                    throw IllegalStateException(
                        "O serviço gratuito não retornou uma imagem válida agora. Tente novamente."
                    )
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
                            throw IllegalStateException("A imagem retornada excedeu o limite permitido.")
                        }
                        output.write(buffer, 0, read)
                    }
                    output.toByteArray()
                }

                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?: throw IllegalStateException("Não foi possível decodificar a imagem recebida.")

                val elapsedMs = (System.nanoTime() - startedNs) / 1_000_000L
                Log.d(TAG, "Free image generated elapsedMs=$elapsedMs bytes=${bytes.size} aspect=${aspect.label}")

                ImageGenerationResult(
                    bitmap = bitmap,
                    elapsedMs = elapsedMs,
                    modelUsed = FREE_IMAGE_MODEL_ID
                )
            } finally {
                connection?.disconnect()
            }
        }
    }

    companion object {
        internal fun dimensionsFor(aspect: ImageAspectOption): Pair<Int, Int> = when (aspect) {
            ImageAspectOption.SQUARE -> 768 to 768
            ImageAspectOption.LANDSCAPE -> 768 to 432
            ImageAspectOption.PORTRAIT -> 432 to 768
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
    }
}
