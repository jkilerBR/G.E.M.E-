package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.DarkAiRepository
import com.example.ai.LiveWebSearchClient
import com.example.model.PersonaSettings
import com.example.model.WebSourceLink
import com.example.skills.GemeSkillsEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WebSearchGroundingRobolectricTest {

    @Test
    fun `WebSourceLink validates only safe http and https URLs`() {
        assertTrue(WebSourceLink.isSafeWebUrl("https://loterias.caixa.gov.br/"))
        assertTrue(WebSourceLink.isSafeWebUrl("http://example.com/news"))
        assertFalse(WebSourceLink.isSafeWebUrl("javascript:alert(1)"))
        assertFalse(WebSourceLink.isSafeWebUrl("file:///etc/passwd"))
        assertFalse(WebSourceLink.isSafeWebUrl("intent://scan/#Intent;end"))
        assertFalse(WebSourceLink.isSafeWebUrl("https://"))
        assertFalse(WebSourceLink.isSafeWebUrl("   "))
        assertFalse(WebSourceLink.isSafeWebUrl(null))

        val link = WebSourceLink(title = "Caixa", uri = "https://www.loterias.caixa.gov.br/Paginas/Mega-Sena.aspx")
        assertEquals("loterias.caixa.gov.br", link.displayHost())
    }

    @Test
    fun `GemeSkillsEngine keeps general search queries inside GEME instead of launching external browser`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = GemeSkillsEngine(context)

        assertNull(engine.maybeExecuteCommandSkill("busque online o resultado da mega da virada"))
        assertNull(engine.maybeExecuteCommandSkill("pesquise as noticias de hoje"))
        assertNull(engine.maybeExecuteCommandSkill("buscar cotacao do dolar agora"))
        assertNull(engine.maybeExecuteCommandSkill("procurar previsao do tempo em Sao Paulo"))
    }

    @Test
    fun `DarkAiRepository system instruction enables autonomous online search and forbids fabrication`() {
        val repo = DarkAiRepository()
        val instruction = repo.buildSystemInstructionText(PersonaSettings())

        assertTrue(instruction.contains("POSSUI acesso real à internet"))
        assertTrue(instruction.contains("AUTOMATICAMENTE"))
        assertTrue(instruction.contains("Nunca invente"))
        assertTrue(instruction.contains("Mega da Virada"))
        assertFalse(instruction.contains("G.E.M.E"))
        assertEquals(4, DarkAiRepository.buildLiveWebFunctionDeclarations().size)
    }

    @Test
    fun `likelyNeedsLiveWebSearch detects real-time domains accurately`() {
        assertTrue(DarkAiRepository.likelyNeedsLiveWebSearch("busque online o resultado da mega da virada"))
        assertTrue(DarkAiRepository.likelyNeedsLiveWebSearch("Qual a previsão do tempo em Curitiba hoje?"))
        assertTrue(DarkAiRepository.likelyNeedsLiveWebSearch("Quanto está o dólar e o bitcoin agora?"))
        assertTrue(DarkAiRepository.likelyNeedsLiveWebSearch("Últimas notícias de tecnologia em 2026"))
        assertFalse(DarkAiRepository.likelyNeedsLiveWebSearch("Conte uma piada curta"))
        assertFalse(DarkAiRepository.likelyNeedsLiveWebSearch("Obrigado pela ajuda"))
    }

    @Test
    fun `isGroundingToolUnavailable never swallows App Check errors`() {
        val repo = DarkAiRepository()
        assertFalse(repo.isGroundingToolUnavailable(IllegalStateException("HTTP 403 App Check token invalid")))
        assertFalse(repo.isGroundingToolUnavailable(IllegalStateException("network timeout")))
        assertTrue(repo.isGroundingToolUnavailable(IllegalStateException("HTTP 400: google_search tool is not supported")))
        assertTrue(repo.isGroundingToolUnavailable(IllegalStateException("Grounding with Google Search requires billing")))
    }

    @Test
    fun `deduplicateSources removes duplicates and filters unsafe URLs`() {
        val sources = listOf(
            WebSourceLink(
                title = "Loterias Caixa",
                uri = "https://loterias.caixa.gov.br/",
                domain = "loterias.caixa.gov.br"
            ),
            WebSourceLink(
                title = "Duplicata",
                uri = "HTTPS://loterias.caixa.gov.br/",
                domain = "loterias.caixa.gov.br"
            ),
            WebSourceLink(
                title = "Evil",
                uri = "javascript:alert(1)",
                domain = "evil"
            )
        )
        val deduped = LiveWebSearchClient.deduplicateSources(sources)

        assertEquals(1, deduped.size)
        assertEquals("https://loterias.caixa.gov.br/", deduped.first().uri)
        assertEquals("Loterias Caixa", deduped.first().title)
    }

    @Test
    fun `LiveWebSearchClient parses RSS, Wikipedia, Open-Meteo, AwesomeAPI and Caixa payloads`() {
        val sampleRss = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0"><channel>
              <item>
                <title>Mega da Virada sorteia prêmio histórico</title>
                <link>https://news.google.com/rss/articles/sample1</link>
                <pubDate>Thu, 31 Dec 2026 23:00:00 GMT</pubDate>
                <source url="https://g1.globo.com">G1</source>
              </item>
            </channel></rss>
        """.trimIndent()
        val rssItems = LiveWebSearchClient.parseGoogleNewsRss(sampleRss, maxItems = 5)
        assertEquals(1, rssItems.size)
        assertEquals("G1", rssItems[0].sourceName)
        assertTrue(rssItems[0].publishedAt.contains("31/12/2026"))

        val wikiJson = """
            {"query":{"search":[{"title":"Mega-Sena","snippet":"A <span>Mega-Sena</span> é a maior loteria do Brasil."}]}}
        """.trimIndent()
        val wikiItems = LiveWebSearchClient.parseWikipediaSearch(wikiJson)
        assertEquals(1, wikiItems.size)
        assertEquals("A Mega-Sena é a maior loteria do Brasil.", wikiItems[0].snippet)
        assertTrue(wikiItems[0].url.startsWith("https://pt.wikipedia.org/wiki/"))

        val geoJson = """
            {"results":[{"name":"São Paulo","admin1":"São Paulo","country":"Brasil","latitude":-23.55,"longitude":-46.63}]}
        """.trimIndent()
        val geo = LiveWebSearchClient.parseOpenMeteoGeocoding(geoJson)
        assertNotNull(geo)
        assertEquals("São Paulo, Brasil", geo?.displayName)

        val forecastJson = """
            {
              "current":{"time":"2026-12-31T18:00","temperature_2m":24.5,"apparent_temperature":25.0,"relative_humidity_2m":68,"wind_speed_10m":12.3,"precipitation":0.0,"weather_code":2},
              "daily":{"temperature_2m_max":[27.0],"temperature_2m_min":[18.5],"precipitation_probability_max":[20]}
            }
        """.trimIndent()
        val forecast = LiveWebSearchClient.parseOpenMeteoForecast(forecastJson, "São Paulo, Brasil", "31/12/2026 às 18:00")
        assertTrue(forecast.getBoolean("sucesso"))
        assertEquals("Parcialmente nublado", forecast.getString("condicao"))
        assertEquals(24.5, forecast.getDouble("temperatura_c"), 0.01)

        val fxJson = """
            {"USDBRL":{"code":"USD","codein":"BRL","name":"Dólar Americano/Real Brasileiro","bid":"5.42","ask":"5.43","pctChange":"0.15","create_date":"2026-12-31 18:00:00"}}
        """.trimIndent()
        val fx = LiveWebSearchClient.parseAwesomeApiRates(fxJson, "31/12/2026 às 18:00")
        assertTrue(fx.getBoolean("sucesso"))
        assertEquals("USD/BRL", fx.getJSONArray("cotacoes").getJSONObject(0).getString("par"))

        val caixaJson = """
            {
              "tipoJogo":"MEGA_SENA",
              "numero":2955,
              "dataApuracao":"31/12/2026",
              "listaDezenas":["04","12","23","35","48","59"],
              "acumulado":false,
              "valorEstimadoProximoConcurso":0.0,
              "listaRateioPremio":[{"numeroDeGanhadores":3,"valorPremio":200000000.0}]
            }
        """.trimIndent()
        val caixa = LiveWebSearchClient.parseCaixaLotteryJson(caixaJson, "megasena", "31/12/2026 às 21:00")
        assertTrue(caixa.getBoolean("sucesso"))
        assertEquals(2955, caixa.getInt("concurso"))
        assertEquals(6, caixa.getJSONArray("dezenas").length())

        val frankfurter = LiveWebSearchClient.parseFrankfurterRates(
            """{"amount":1.0,"base":"USD","date":"2026-12-31","rates":{"BRL":5.72,"EUR":0.94}}""",
            "USD"
        )
        assertEquals("2026-12-31", frankfurter.getString("data_referencia"))
        assertEquals(2, frankfurter.getJSONArray("cotacoes").length())

        val btc = LiveWebSearchClient.parseCoinGeckoBtc(
            """{"bitcoin":{"brl":281139,"usd":49219}}""",
            "31/12/2026 às 18:00"
        )
        assertEquals(2, btc.getJSONArray("cotacoes").length())
    }
}
