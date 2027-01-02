package com.example.agent

import com.example.ai.LiveWebSearchClient
import com.example.data.NetworkUsageCategory
import com.example.data.NetworkUsageTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL

private const val MAX_PAGE_BYTES = 256 * 1024
private const val PAGE_CONNECT_TIMEOUT_MS = 7_000
private const val PAGE_READ_TIMEOUT_MS = 9_000

/**
 * Web Research Agent:
 * - Reads real public HTTPS web pages (with strict SSRF protection blocking private/local IPs)
 * - Strips HTML/scripts/styles cleanly into plain text excerpts
 * - Records real downloaded bytes in NetworkUsageTracker
 * - Compares multiple sources to detect contradicting numeric/version/year claims
 */
class WebResearchEngine(
    private val webSearchClient: LiveWebSearchClient,
    private val networkTracker: NetworkUsageTracker? = null
) {

    suspend fun readWebpage(rawUrl: String): Result<WebPageExtract> = withContext(Dispatchers.IO) {
        val startedNs = System.nanoTime()
        var receivedBytes = 0L
        var sentBytes = 0L
        var succeeded = false
        val safeUrl = rawUrl.trim()

        try {
            val parsed = URL(safeUrl)
            require(parsed.protocol.equals("https", ignoreCase = true)) {
                "Apenas URLs públicas HTTPS são permitidas."
            }
            val host = parsed.host.orEmpty()
            require(host.isNotBlank()) { "Domínio inválido." }
            require(!isBlockedLocalHost(host)) {
                "Acesso bloqueado a endereço interno/privado ($host)."
            }

            sentBytes = NetworkUsageTracker.urlRequestBytes(safeUrl, method = "GET")
            val conn = (parsed.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = PAGE_CONNECT_TIMEOUT_MS
                readTimeout = PAGE_READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "ASSISTENTE-Android/3.0")
                setRequestProperty("Accept", "text/html, text/plain, application/json;q=0.9")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    throw IllegalStateException("HTTP $code ao acessar $host")
                }
                val finalHost = conn.url?.host.orEmpty()
                if (finalHost.isNotBlank() && isBlockedLocalHost(finalHost)) {
                    throw SecurityException("Redirecionamento bloqueado para endereço interno.")
                }
                val rawBytes = conn.inputStream.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(4096)
                    var total = 0
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_PAGE_BYTES) break
                        out.write(buf, 0, read)
                    }
                    out.toByteArray()
                }
                receivedBytes = rawBytes.size.toLong()
                val rawBody = String(rawBytes, Charsets.UTF_8)
                val title = extractHtmlTitle(rawBody).ifBlank { host.removePrefix("www.") }
                val text = stripHtmlToText(rawBody).take(3_500)
                succeeded = true
                Result.success(
                    WebPageExtract(
                        url = safeUrl,
                        domain = host.removePrefix("www."),
                        title = title,
                        textExcerpt = text,
                        bytesDownloaded = receivedBytes,
                        consultedAtLabel = LiveWebSearchClient.formatCurrentTimestampPtBr()
                    )
                )
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            val elapsedMs = (System.nanoTime() - startedNs) / 1_000_000L
            if (sentBytes > 0L) {
                networkTracker?.record(
                    category = NetworkUsageCategory.WEB_SEARCH,
                    label = "Leitura página (${runCatching { URL(safeUrl).host.removePrefix("www.") }.getOrDefault("web")})",
                    bytesSent = sentBytes,
                    bytesReceived = receivedBytes,
                    durationMs = elapsedMs,
                    succeeded = succeeded,
                    isEstimatedPayload = false
                )
            }
        }
    }

    suspend fun researchTopic(query: String, readTopPage: Boolean = false): WebResearchReport {
        val nowLabel = LiveWebSearchClient.formatCurrentTimestampPtBr()
        val outcome = webSearchClient.executeToolCall(
            LiveWebSearchClient.TOOL_SEARCH_WEB_NEWS,
            mapOf("consulta" to query)
        )
        val extracts = mutableListOf<WebPageExtract>()
        val payloadResults = outcome.jsonPayload.optJSONArray("resultados")
        if (payloadResults != null) {
            for (i in 0 until payloadResults.length().coerceAtMost(5)) {
                val obj = payloadResults.optJSONObject(i) ?: continue
                val url = obj.optString("url").orEmpty()
                val title = obj.optString("titulo").orEmpty()
                val snippet = obj.optString("resumo").ifBlank { obj.optString("fonte") }
                extracts.add(
                    WebPageExtract(
                        url = url,
                        domain = obj.optString("fonte").ifBlank { "web" },
                        title = title,
                        textExcerpt = snippet,
                        bytesDownloaded = NetworkUsageTracker.utf8Size(snippet),
                        consultedAtLabel = nowLabel
                    )
                )
            }
        }

        if (readTopPage) {
            val firstHttps = extracts.firstOrNull { it.url.startsWith("https://") }
            if (firstHttps != null) {
                readWebpage(firstHttps.url).onSuccess { full ->
                    extracts[0] = full
                }
            }
        }

        val contradictions = detectNumericContradictions(extracts)
        val summary = buildString {
            append("${extracts.size} fonte(s) consultada(s) em $nowLabel.")
            if (contradictions.isNotEmpty()) {
                append(" Atenção: ${contradictions.size} possível(is) divergência(s) numérica(s) entre fontes.")
            }
        }
        return WebResearchReport(
            query = query,
            sources = extracts,
            contradictions = contradictions,
            summary = summary,
            consultedAtLabel = nowLabel
        )
    }

    companion object {
        private val NUMBER_UNIT_REGEX = Regex("(?i)\\b(\\d+(?:[.,]\\d+)?)\\s*(%|r\\$|(?:por\\s+cento|reais|usd|dolares|milhoes|bilhoes|anos|versao|v\\d)\\b)")

        internal fun isBlockedLocalHost(host: String): Boolean {
            val h = host.lowercase().trim()
            if (h == "localhost" || h.endsWith(".local") || h.endsWith(".internal")) return true
            return runCatching {
                val addr = InetAddress.getByName(h)
                addr.isLoopbackAddress ||
                    addr.isSiteLocalAddress ||
                    addr.isLinkLocalAddress ||
                    addr.isAnyLocalAddress ||
                    addr.isMulticastAddress
            }.getOrDefault(false)
        }

        internal fun extractHtmlTitle(html: String): String {
            val match = Regex("(?is)<title[^>]*>(.*?)</title>").find(html) ?: return ""
            return match.groupValues[1].replace(Regex("\\s+"), " ").trim()
        }

        internal fun stripHtmlToText(html: String): String {
            return html
                .replace(Regex("(?is)<script[^>]*>.*?</script>"), " ")
                .replace(Regex("(?is)<style[^>]*>.*?</style>"), " ")
                .replace(Regex("(?is)<noscript[^>]*>.*?</noscript>"), " ")
                .replace(Regex("(?s)<[^>]+>"), " ")
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        internal fun detectNumericContradictions(sources: List<WebPageExtract>): List<WebContradiction> {
            val found = mutableListOf<WebContradiction>()
            val claimsByUnit = mutableMapOf<String, MutableList<Pair<String, String>>>()

            for (src in sources) {
                val matches = NUMBER_UNIT_REGEX.findAll(src.textExcerpt)
                for (m in matches) {
                    val number = m.groupValues[1].replace(',', '.')
                    val unit = m.groupValues[2].lowercase().trim()
                    claimsByUnit.getOrPut(unit) { mutableListOf() }.add(src.domain to number)
                }
            }

            for ((unit, claims) in claimsByUnit) {
                val distinctValues = claims.map { it.second }.distinct()
                if (distinctValues.size >= 2) {
                    val first = claims.first()
                    val diff = claims.firstOrNull { it.second != first.second } ?: continue
                    found.add(
                        WebContradiction(
                            topicKey = unit,
                            sourceA = first.first,
                            claimA = "${first.second} $unit",
                            sourceB = diff.first,
                            claimB = "${diff.second} $unit"
                        )
                    )
                }
            }
            return found
        }
    }
}
