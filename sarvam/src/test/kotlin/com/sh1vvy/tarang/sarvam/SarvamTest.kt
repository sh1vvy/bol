package com.sh1vvy.tarang.sarvam

import java.util.Base64
import kotlin.test.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer

class SarvamTest {
  private val server = MockWebServer().apply { start() }
  private val ledger = Ledger(limit = 1.0)
  private val sarvam = Sarvam({ "test" }, ledger, server.url("/").toString().trimEnd('/'))

  @AfterTest fun stop() = server.shutdown()

  @Test fun speaksAndCountsCharacters() = runBlocking {
    server.enqueue(MockResponse().setBody("""{"audios":["${Base64.getEncoder().encodeToString("mp3".toByteArray())}"]}"""))
    val clip = sarvam.speak("x".repeat(100), Voice("bulbul:v4-flash", "sunny_en_social", "en-IN"))
    assertEquals("mp3", String(clip))
    assertEquals(0.2, ledger.spent, 1e-9)
    val sent = server.takeRequest()
    assertEquals("test", sent.getHeader("api-subscription-key"))
    assertEquals("sunny_en_social", Json.parseToJsonElement(sent.body.readUtf8()).jsonObject["speaker"]!!.jsonPrimitive.content)
  }

  @Test fun refusesPastTheBudgetWithoutCalling() = runBlocking<Unit> {
    assertFailsWith<BudgetSpent> { sarvam.speak("x".repeat(600), Voice("bulbul:v4-flash", "a", "en-IN")) }
    assertEquals(0, server.requestCount)
  }

  @Test fun readsStructuredAnswers() = runBlocking {
    server.enqueue(MockResponse().setBody("""{"choices":[{"finish_reason":"stop","message":{"content":"{\"a\":1}"}}],"usage":{"prompt_tokens":1000,"completion_tokens":1000}}"""))
    assertEquals(1, sarvam.ask("s", "u", "n", buildJsonObject {})["a"]!!.jsonPrimitive.int)
    assertEquals(0.035, ledger.spent, 1e-9)
  }

  @Test fun failedCallsCostNothing() = runBlocking {
    server.enqueue(MockResponse().setResponseCode(402).setBody("{}"))
    assertEquals(402, assertFailsWith<SarvamError> { sarvam.listen(ByteArray(4), 5.0) }.status)
    assertEquals(0.0, ledger.spent)
  }
}
