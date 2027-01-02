package com.example.ai

import android.util.Log
import com.example.data.NetworkUsageCategory
import com.example.data.NetworkUsageTracker
import com.example.model.WebSourceLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private const val TAG = "LiveWebSearchClient"
private const val CONNECT_TIMEOUT_MS = 7_000
private const val READ_TIMEOUT_MS = 9_000
private const val MAX_RESPONSE_BYTES = 256 * 1024
private const val USER_AGENT = "ASSISTENTE-Android/2.0 (IA Pessoal Híbrida)"

data class ToolExecutionOutcome(
    val jsonPayload: JSONObject,
    val sources: List<WebSourceLink>,
    val engineLabel: String,
    val queryLabel: String? = null
)

/**
 * Keyless, real-time public web data client used as a Gemini Function Calling tool backend
 * whenever native Google Search grounding is unavailable on the active backend tier.
 * Never fabricates results on failure and accepts only validated https:// / http:// source URLs.
 */
class LiveWebSearchClient(
    private val networkTracker: NetworkUsageTracker? = null
) {

    suspend fun executeToolCall(
        name: String,
        args: Map<String, String>
    ): ToolExecutionOutcome = withContext(Dispatchers.IO) {
        when (name) {
            TOOL_SEARCH_WEB_NEWS -> {
                val query = args["consulta"].orEmpty().trim()
                if (query.isBlank()) {
                    errorOutcome("Consulta vazia.", "Pesquisa Web")
                } else {
                    searchWebAndNews(query)
                }
            }
            TOOL_WEATHER -> {
                val city = args["cidade"].orEmpty().trim()
                if (city.isBlank()) {
                    errorOutcome("Nome da cidade não informado.", "Previsão do Tempo")
                } else {
                    fetchWeather(city)
                }
            }
            TOOL_CURRENCY -> {
                val pair = args["par_moeda"].orEmpty().trim().ifBlank { "USD-BRL,EUR-BRL,BTC-BRL" }
                fetchCurrencyRates(pair)
            }
            TOOL_LOTTERY -> {
                val game = args["modalidade"].orEmpty().trim().lowercase(Locale.ROOT).ifBlank { "megasena" }
                fetchLotteryResult(game)
            }
            else -> errorOutcome("Ferramenta desconhecida: $name", "Ferramenta Web")
        }
    }

    fun searchWebAndNews(query: String): ToolExecutionOutcome {
        val sources = mutableListOf<WebSourceLink>()
        val itemsArray = JSONArray()
        val nowLabel = formatCurrentTimestampPtBr()
        val errors = mutableListOf<String>()

        // 1. Live Google News RSS (pt-BR)
        try {
            val rssUrl = buildGoogleNewsRssUrl(query)
            val rssXml = httpGetString(rssUrl)
            val parsedNews = parseGoogleNewsRss(rssXml, maxItems = 5)
            for (item in parsedNews) {
                itemsArray.put(
                    JSONObject()
                        .put("titulo", item.title)
                        .put("fonte", item.sourceName)
                        .put("data", item.publishedAt)
                        .put("url", item.url)
                        .put("tipo", "noticia")
                )
                if (WebSourceLink.isSafeWebUrl(item.url)) {
                    sources.add(
                        WebSourceLink(
                            title = item.title,
                            uri = item.url,
                            domain = item.sourceName.ifBlank { WebSourceLink.extractHost(item.url) },
                            publishedAt = item.publishedAt.ifBlank { null }
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Google News RSS search failed for '$query'", e)
            errors.add("Google News indisponível: ${e.localizedMessage ?: "erro de rede"}")
        }

        // 2. Supplement with Wikipedia PT if news returned fewer than 2 items
        if (itemsArray.length() < 2) {
            try {
                val wikiUrl = buildWikipediaSearchUrl(query)
                val wikiRaw = httpGetString(wikiUrl)
                val parsedWiki = parseWikipediaSearch(wikiRaw, maxItems = 3)
                for (entry in parsedWiki) {
                    itemsArray.put(
                        JSONObject()
                            .put("titulo", entry.title)
                            .put("resumo", entry.snippet)
                            .put("fonte", "Wikipedia (pt)")
                            .put("url", entry.url)
                            .put("tipo", "referencia")
                    )
                    if (WebSourceLink.isSafeWebUrl(entry.url)) {
                        sources.add(
                            WebSourceLink(
                                title = entry.title,
                                uri = entry.url,
                                domain = "pt.wikipedia.org"
                            )
                        )
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Wikipedia search failed for '$query'", e)
                errors.add("Wikipedia indisponível: ${e.localizedMessage ?: "erro de rede"}")
            }
        }

        val ok = itemsArray.length() > 0
        val payload = JSONObject()
            .put("sucesso", ok)
            .put("consulta", query)
            .put("consultado_em", nowLabel)
            .put("total_resultados", itemsArray.length())
            .put("resultados", itemsArray)
        if (!ok) {
            payload.put(
                "erro",
                errors.joinToString(" | ").ifBlank { "Nenhum resultado encontrado nas fontes públicas online." }
            )
        }
        return ToolExecutionOutcome(
            jsonPayload = payload,
            sources = deduplicateSources(sources),
            engineLabel = "Pesquisa Web • Notícias",
            queryLabel = query
        )
    }

    fun fetchWeather(city: String): ToolExecutionOutcome {
        val nowLabel = formatCurrentTimestampPtBr()
        return try {
            val encoded = URLEncoder.encode(city, "UTF-8")
            val geoRaw = httpGetString(
                "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=pt&format=json"
            )
            val geo = parseOpenMeteoGeocoding(geoRaw)
                ?: return errorOutcome("Cidade '$city' não encontrada no Open-Meteo.", "Open-Meteo")

            val forecastUrl = "https://api.open-meteo.com/v1/forecast" +
                "?latitude=${geo.latitude}&longitude=${geo.longitude}" +
                "&current=temperature_2m,relative_humidity_2m,apparent_temperature,precipitation,weather_code,wind_speed_10m" +
                "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
                "&timezone=auto&forecast_days=3"
            val forecastRaw = httpGetString(forecastUrl)
            val parsed = parseOpenMeteoForecast(forecastRaw, geo.displayName, nowLabel)
            val portalUrl = "https://open-meteo.com/en/docs"
            ToolExecutionOutcome(
                jsonPayload = parsed,
                sources = listOf(
                    WebSourceLink(
                        title = "Open-Meteo • Previsão para ${geo.displayName}",
                        uri = portalUrl,
                        domain = "open-meteo.com",
                        publishedAt = parsed.optString("atualizado_em").ifBlank { nowLabel }
                    )
                ),
                engineLabel = "Open-Meteo • Tempo Real",
                queryLabel = "clima $city"
            )
        } catch (e: Exception) {
            Log.e(TAG, "Weather lookup failed for '$city'", e)
            errorOutcome("Falha ao consultar previsão do tempo: ${e.localizedMessage ?: "erro de rede"}", "Open-Meteo")
        }
    }

    fun fetchCurrencyRates(pairInput: String): ToolExecutionOutcome {
        val nowLabel = formatCurrentTimestampPtBr()
        val sanitizedPairs = pairInput
            .uppercase(Locale.ROOT)
            .replace(" ", "")
            .split(",")
            .filter { it.matches(Regex("^[A-Z]{2,5}-[A-Z]{2,5}$")) }
            .ifEmpty { listOf("USD-BRL", "EUR-BRL", "BTC-BRL") }
            .joinToString(",")
        try {
            val url = "https://economia.awesomeapi.com.br/last/$sanitizedPairs"
            val raw = httpGetString(url)
            val parsed = parseAwesomeApiRates(raw, nowLabel)
            val ok = parsed.optJSONArray("cotacoes")?.length() ?: 0 > 0
            if (ok) {
                return ToolExecutionOutcome(
                    jsonPayload = parsed,
                    sources = listOf(
                        WebSourceLink(
                            title = "AwesomeAPI • Cotações em tempo real ($sanitizedPairs)",
                            uri = "https://economia.awesomeapi.com.br/last/$sanitizedPairs",
                            domain = "economia.awesomeapi.com.br",
                            publishedAt = nowLabel
                        )
                    ),
                    engineLabel = "AwesomeAPI • Finanças",
                    queryLabel = sanitizedPairs
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "AwesomeAPI unavailable for '$sanitizedPairs', switching to Frankfurter + CoinGecko", e)
        }

        // Keyless live fallback: Frankfurter (fiat FX) + CoinGecko (Bitcoin)
        val combinedQuotes = JSONArray()
        val sources = mutableListOf<WebSourceLink>()
        val errors = mutableListOf<String>()
        try {
            val fxRaw = httpGetString("https://api.frankfurter.dev/v1/latest?base=USD&symbols=BRL,EUR")
            val fxParsed = parseFrankfurterRates(fxRaw, "USD")
            val arr = fxParsed.optJSONArray("cotacoes")
            if (arr != null) {
                for (i in 0 until arr.length()) combinedQuotes.put(arr.getJSONObject(i))
            }
            val fxDate = fxParsed.optString("data_referencia").ifBlank { nowLabel }
            sources.add(
                WebSourceLink(
                    title = "Frankfurter • Câmbio USD/BRL e USD/EUR",
                    uri = "https://api.frankfurter.dev/v1/latest?base=USD&symbols=BRL,EUR",
                    domain = "api.frankfurter.dev",
                    publishedAt = fxDate
                )
            )
        } catch (e: Exception) {
            errors.add("Frankfurter: ${e.localizedMessage ?: "erro"}")
        }

        if (sanitizedPairs.contains("BTC")) {
            try {
                val btcRaw = httpGetString("https://api.coingecko.com/api/v3/simple/price?ids=bitcoin&vs_currencies=brl,usd")
                val btcParsed = parseCoinGeckoBtc(btcRaw, nowLabel)
                val arr = btcParsed.optJSONArray("cotacoes")
                if (arr != null) {
                    for (i in 0 until arr.length()) combinedQuotes.put(arr.getJSONObject(i))
                }
                sources.add(
                    WebSourceLink(
                        title = "CoinGecko • Bitcoin (BTC/BRL e BTC/USD)",
                        uri = "https://www.coingecko.com/pt-br/moedas/bitcoin",
                        domain = "coingecko.com",
                        publishedAt = nowLabel
                    )
                )
            } catch (e: Exception) {
                errors.add("CoinGecko: ${e.localizedMessage ?: "erro"}")
            }
        }

        if (combinedQuotes.length() == 0) {
            return errorOutcome(
                "Falha ao consultar cotações: ${errors.joinToString(" | ").ifBlank { "sem resposta" }}",
                "Finanças Online"
            )
        }
        return ToolExecutionOutcome(
            jsonPayload = JSONObject()
                .put("sucesso", true)
                .put("consultado_em", nowLabel)
                .put("cotacoes", combinedQuotes),
            sources = deduplicateSources(sources),
            engineLabel = "Frankfurter / CoinGecko • Finanças",
            queryLabel = sanitizedPairs
        )
    }

    fun fetchLotteryResult(gameRaw: String): ToolExecutionOutcome {
        val slug = normalizeLotterySlug(gameRaw)
        val nowLabel = formatCurrentTimestampPtBr()
        val officialUrl = "https://servicebus2.caixa.gov.br/portaldeloterias/api/$slug"
        try {
            val raw = httpGetString(officialUrl)
            val parsed = parseCaixaLotteryJson(raw, slug, nowLabel)
            return ToolExecutionOutcome(
                jsonPayload = parsed,
                sources = listOf(
                    WebSourceLink(
                        title = "Loterias Caixa • Resultado oficial (${parsed.optString("modalidade", slug)} concurso ${parsed.optString("concurso")})",
                        uri = "https://loterias.caixa.gov.br/",
                        domain = "loterias.caixa.gov.br",
                        publishedAt = parsed.optString("data_apuracao").ifBlank { nowLabel }
                    )
                ),
                engineLabel = "Loterias Caixa • Oficial",
                queryLabel = "resultado $slug"
            )
        } catch (e: Exception) {
            Log.w(TAG, "Official Caixa API unavailable for '$slug', falling back to live Google News RSS", e)
            val query = when (slug) {
                "megasena" -> if (gameRaw.contains("virada")) "resultado mega da virada numeros sorteados" else "resultado mega sena ultimo concurso"
                else -> "resultado $gameRaw loterias caixa ultimo concurso"
            }
            return searchWebAndNews(query)
        }
    }

    private fun errorOutcome(reason: String, engine: String): ToolExecutionOutcome =
        ToolExecutionOutcome(
            jsonPayload = JSONObject()
                .put("sucesso", false)
                .put("erro", reason)
                .put("consultado_em", formatCurrentTimestampPtBr()),
            sources = emptyList(),
            engineLabel = engine
        )

    private fun httpGetString(urlString: String): String {
        val startedNs = System.nanoTime()
        val sentBytes = NetworkUsageTracker.urlRequestBytes(urlString, method = "GET")
        var receivedBytes = 0L
        var succeeded = false
        val hostLabel = runCatching { URL(urlString).host.removePrefix("www.") }.getOrDefault("web")
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/json, application/rss+xml, application/xml, text/xml;q=0.9")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code")
            }
            val body = conn.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(4096)
                var total = 0
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_RESPONSE_BYTES) break
                    out.write(buf, 0, read)
                }
                receivedBytes = out.size().toLong()
                out.toString(Charsets.UTF_8.name())
            }
            succeeded = true
            body
        } finally {
            conn.disconnect()
            val elapsedMs = (System.nanoTime() - startedNs) / 1_000_000L
            networkTracker?.record(
                category = NetworkUsageCategory.WEB_SEARCH,
                label = "Consulta $hostLabel",
                bytesSent = sentBytes,
                bytesReceived = receivedBytes,
                durationMs = elapsedMs,
                succeeded = succeeded,
                isEstimatedPayload = false
            )
        }
    }

    data class NewsRssItem(
        val title: String,
        val sourceName: String,
        val publishedAt: String,
        val url: String
    )

    data class WikiSearchItem(
        val title: String,
        val snippet: String,
        val url: String
    )

    data class GeoLocation(
        val displayName: String,
        val latitude: Double,
        val longitude: Double
    )

    companion object {
        const val TOOL_SEARCH_WEB_NEWS = "buscar_noticias_web"
        const val TOOL_WEATHER = "consultar_previsao_tempo"
        const val TOOL_CURRENCY = "consultar_cotacao_moeda"
        const val TOOL_LOTTERY = "consultar_loteria_caixa"

        fun formatCurrentTimestampPtBr(nowMs: Long = System.currentTimeMillis()): String {
            val fmt = SimpleDateFormat("dd/MM/yyyy 'às' HH:mm", Locale.forLanguageTag("pt-BR")).apply {
                timeZone = TimeZone.getDefault()
            }
            return fmt.format(Date(nowMs))
        }

        fun deduplicateSources(items: List<WebSourceLink>, maxCount: Int = 6): List<WebSourceLink> {
            val seen = LinkedHashMap<String, WebSourceLink>()
            for (item in items) {
                val cleanUri = item.uri.trim()
                if (!WebSourceLink.isSafeWebUrl(cleanUri)) continue
                val key = cleanUri.lowercase(Locale.ROOT)
                if (!seen.containsKey(key)) {
                    seen[key] = item.copy(
                        title = item.title.trim().ifBlank { item.displayHost() }.take(140),
                        uri = cleanUri
                    )
                }
                if (seen.size >= maxCount) break
            }
            return seen.values.toList()
        }

        internal fun buildGoogleNewsRssUrl(query: String): String {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            return "https://news.google.com/rss/search?q=$encoded&hl=pt-BR&gl=BR&ceid=BR:pt-419"
        }

        internal fun buildWikipediaSearchUrl(query: String): String {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            return "https://pt.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&srlimit=3&utf8=&format=json"
        }

        internal fun normalizeLotterySlug(input: String): String {
            val clean = input.lowercase(Locale.ROOT)
                .replace("-", "")
                .replace(" ", "")
            return when {
                clean.contains("mega") -> "megasena"
                clean.contains("lotofacil") || clean.contains("loto") -> "lotofacil"
                clean.contains("quina") -> "quina"
                clean.contains("lotomania") -> "lotomania"
                clean.contains("timemania") -> "timemania"
                clean.contains("dupla") -> "duplasena"
                clean.contains("diadesorte") -> "diadesorte"
                clean.contains("maismilionaria") -> "maismilionaria"
                clean.contains("federal") -> "federal"
                else -> "megasena"
            }
        }

        internal fun parseGoogleNewsRss(xml: String, maxItems: Int = 5): List<NewsRssItem> {
            val items = mutableListOf<NewsRssItem>()
            val factory = XmlPullParserFactory.newInstance().apply {
                isNamespaceAware = false
            }
            val parser = factory.newPullParser()
            parser.setInput(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)), "UTF-8")

            var inItem = false
            var currentTag = ""
            var title = ""
            var link = ""
            var pubDate = ""
            var source = ""

            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT && items.size < maxItems) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        val tag = parser.name.orEmpty().lowercase(Locale.ROOT)
                        if (tag == "item") {
                            inItem = true
                            title = ""
                            link = ""
                            pubDate = ""
                            source = ""
                        } else if (inItem) {
                            currentTag = tag
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (inItem && !parser.isWhitespace) {
                            val text = parser.text.orEmpty()
                            when (currentTag) {
                                "title" -> title += text
                                "link" -> link += text
                                "pubdate" -> pubDate += text
                                "source" -> source += text
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val tag = parser.name.orEmpty().lowercase(Locale.ROOT)
                        if (tag == "item" && inItem) {
                            val cleanTitle = title.trim()
                            val cleanLink = link.trim()
                            if (cleanTitle.isNotBlank() && WebSourceLink.isSafeWebUrl(cleanLink)) {
                                items.add(
                                    NewsRssItem(
                                        title = cleanTitle,
                                        sourceName = source.trim().ifBlank { WebSourceLink.extractHost(cleanLink).orEmpty() },
                                        publishedAt = formatRssDatePtBr(pubDate.trim()),
                                        url = cleanLink
                                    )
                                )
                            }
                            inItem = false
                        }
                        currentTag = ""
                    }
                }
                eventType = parser.next()
            }
            return items
        }

        internal fun formatRssDatePtBr(raw: String): String {
            if (raw.isBlank()) return ""
            return try {
                val input = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.ENGLISH)
                val parsed = input.parse(raw) ?: return raw.take(32)
                val output = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.forLanguageTag("pt-BR"))
                output.format(parsed)
            } catch (_: Exception) {
                raw.take(32)
            }
        }

        internal fun parseWikipediaSearch(jsonRaw: String, maxItems: Int = 3): List<WikiSearchItem> {
            val root = JSONObject(jsonRaw)
            val arr = root.optJSONObject("query")?.optJSONArray("search") ?: return emptyList()
            val results = mutableListOf<WikiSearchItem>()
            for (i in 0 until minOf(arr.length(), maxItems)) {
                val obj = arr.optJSONObject(i) ?: continue
                val title = obj.optString("title").trim()
                if (title.isBlank()) continue
                val rawSnippet = obj.optString("snippet")
                val cleanSnippet = rawSnippet.replace(Regex("<[^>]*>"), "").trim()
                val encodedTitle = URLEncoder.encode(title.replace(" ", "_"), "UTF-8")
                results.add(
                    WikiSearchItem(
                        title = title,
                        snippet = cleanSnippet,
                        url = "https://pt.wikipedia.org/wiki/$encodedTitle"
                    )
                )
            }
            return results
        }

        internal fun parseOpenMeteoGeocoding(jsonRaw: String): GeoLocation? {
            val results = JSONObject(jsonRaw).optJSONArray("results") ?: return null
            val first = results.optJSONObject(0) ?: return null
            val name = first.optString("name").trim()
            if (name.isBlank()) return null
            val admin = first.optString("admin1").trim()
            val country = first.optString("country").trim()
            val label = listOf(name, admin, country).filter { it.isNotBlank() }.distinct().joinToString(", ")
            return GeoLocation(
                displayName = label,
                latitude = first.optDouble("latitude"),
                longitude = first.optDouble("longitude")
            )
        }

        internal fun parseOpenMeteoForecast(
            jsonRaw: String,
            locationName: String,
            consultedAt: String
        ): JSONObject {
            val root = JSONObject(jsonRaw)
            val current = root.optJSONObject("current")
            val daily = root.optJSONObject("daily")
            val weatherCode = current?.optInt("weather_code", -1) ?: -1
            return JSONObject()
                .put("sucesso", true)
                .put("local", locationName)
                .put("consultado_em", consultedAt)
                .put("atualizado_em", current?.optString("time").orEmpty())
                .put("temperatura_c", current?.optDouble("temperature_2m"))
                .put("sensacao_c", current?.optDouble("apparent_temperature"))
                .put("umidade_pct", current?.optInt("relative_humidity_2m"))
                .put("vento_kmh", current?.optDouble("wind_speed_10m"))
                .put("precipitacao_mm", current?.optDouble("precipitation"))
                .put("condicao", describeWmoCodePtBr(weatherCode))
                .put(
                    "max_hoje_c",
                    daily?.optJSONArray("temperature_2m_max")?.optDouble(0)
                )
                .put(
                    "min_hoje_c",
                    daily?.optJSONArray("temperature_2m_min")?.optDouble(0)
                )
                .put(
                    "prob_chuva_hoje_pct",
                    daily?.optJSONArray("precipitation_probability_max")?.optInt(0)
                )
        }

        internal fun describeWmoCodePtBr(code: Int): String = when (code) {
            0 -> "Céu limpo"
            1, 2 -> "Parcialmente nublado"
            3 -> "Nublado"
            45, 48 -> "Neblina"
            51, 53, 55 -> "Garoa"
            61, 63, 65 -> "Chuva"
            66, 67 -> "Chuva congelante"
            71, 73, 75, 77 -> "Neve"
            80, 81, 82 -> "Pancadas de chuva"
            95, 96, 99 -> "Tempestade"
            else -> "Condição meteorológica variável"
        }

        internal fun parseAwesomeApiRates(jsonRaw: String, consultedAt: String): JSONObject {
            val root = JSONObject(jsonRaw)
            val list = JSONArray()
            val keys = root.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val obj = root.optJSONObject(key) ?: continue
                list.put(
                    JSONObject()
                        .put("par", "${obj.optString("code")}/${obj.optString("codein")}")
                        .put("nome", obj.optString("name"))
                        .put("compra", obj.optString("bid"))
                        .put("venda", obj.optString("ask"))
                        .put("variacao_pct", obj.optString("pctChange"))
                        .put("data_atualizacao", obj.optString("create_date"))
                )
            }
            return JSONObject()
                .put("sucesso", list.length() > 0)
                .put("consultado_em", consultedAt)
                .put("cotacoes", list)
        }

        internal fun parseFrankfurterRates(jsonRaw: String, base: String): JSONObject {
            val root = JSONObject(jsonRaw)
            val date = root.optString("date")
            val rates = root.optJSONObject("rates") ?: JSONObject()
            val list = JSONArray()
            val keys = rates.keys()
            while (keys.hasNext()) {
                val sym = keys.next()
                list.put(
                    JSONObject()
                        .put("par", "$base/$sym")
                        .put("valor", rates.optDouble(sym))
                        .put("data_atualizacao", date)
                )
            }
            return JSONObject()
                .put("data_referencia", date)
                .put("cotacoes", list)
        }

        internal fun parseCoinGeckoBtc(jsonRaw: String, consultedAt: String): JSONObject {
            val btc = JSONObject(jsonRaw).optJSONObject("bitcoin") ?: JSONObject()
            val list = JSONArray()
            if (btc.has("brl")) {
                list.put(
                    JSONObject()
                        .put("par", "BTC/BRL")
                        .put("valor", btc.optDouble("brl"))
                        .put("data_atualizacao", consultedAt)
                )
            }
            if (btc.has("usd")) {
                list.put(
                    JSONObject()
                        .put("par", "BTC/USD")
                        .put("valor", btc.optDouble("usd"))
                        .put("data_atualizacao", consultedAt)
                )
            }
            return JSONObject().put("cotacoes", list)
        }

        internal fun parseCaixaLotteryJson(
            jsonRaw: String,
            slug: String,
            consultedAt: String
        ): JSONObject {
            val root = JSONObject(jsonRaw)
            val dezenas = root.optJSONArray("listaDezenas") ?: JSONArray()
            val rateio = root.optJSONArray("listaRateioPremio")
            val mainPrize = rateio?.optJSONObject(0)
            return JSONObject()
                .put("sucesso", dezenas.length() > 0)
                .put("modalidade", root.optString("tipoJogo", slug.uppercase(Locale.ROOT)))
                .put("concurso", root.optInt("numero", 0))
                .put("data_apuracao", root.optString("dataApuracao"))
                .put("consultado_em", consultedAt)
                .put("dezenas", dezenas)
                .put("acumulado", root.optBoolean("acumulado", false))
                .put("valor_estimado_proximo", root.optDouble("valorEstimadoProximoConcurso", 0.0))
                .put("ganhadores_faixa_principal", mainPrize?.optInt("numeroDeGanhadores", 0) ?: 0)
                .put("premio_faixa_principal", mainPrize?.optDouble("valorPremio", 0.0) ?: 0.0)
                .put("fonte", "Loterias Caixa (oficial)")
        }
    }
}
