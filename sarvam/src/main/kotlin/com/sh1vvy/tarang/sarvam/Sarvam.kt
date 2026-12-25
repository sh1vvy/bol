package com.sh1vvy.tarang.sarvam

import java.io.IOException
import java.util.Base64
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody

/** A Bulbul voice: which model speaks, who, and in what language. */
data class Voice(val model: String, val speaker: String, val language: String)

data class Heard(val text: String, val language: String?)

class SarvamError(val status: Int, message: String) : IOException(message)

/** The Sarvam APIs Tarang uses. Every call is priced into [ledger] and refused past its limit. */
class Sarvam(
  private val key: () -> String,
  private val ledger: Ledger,
  private val base: String = "https://api.sarvam.ai",
  private val log: (String) -> Unit = {},
) {
  private val client =
    OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()

  /** Sarvam-105B answering in the shape of [schema]. */
  suspend fun ask(system: String, user: String, name: String, schema: JsonObject): JsonObject {
    ledger.check()
    val answer = post("/v2/chat/completions", json(buildJsonObject {
      put("model", "sarvam-105b")
      put("reasoning_effort", "low")
      put("temperature", 0.6)
      put("max_tokens", 4096)
      putJsonArray("messages") {
        addJsonObject { put("role", "system"); put("content", system) }
        addJsonObject { put("role", "user"); put("content", user) }
      }
      putJsonObject("response_format") {
        put("type", "json_schema")
        putJsonObject("json_schema") { put("name", name); put("strict", true); put("schema", schema) }
      }
    }))
    val usage = answer["usage"] as? JsonObject
    ledger.add(usage.count("prompt_tokens") * Prices.CHAT_IN + usage.count("completion_tokens") * Prices.CHAT_OUT)
    val thought = (usage?.get("completion_tokens_details") as? JsonObject).count("reasoning_tokens")
    log("$name: ${usage.count("prompt_tokens")} in, ${usage.count("completion_tokens")} out, $thought of them reasoning")
    val choice = (answer["choices"] as? JsonArray)?.firstOrNull()?.jsonObject
    if (choice?.get("finish_reason")?.jsonPrimitive?.contentOrNull == "length") throw IOException("Sarvam's answer was cut off")
    val content = (choice?.get("message") as? JsonObject)?.get("content")?.jsonPrimitive?.contentOrNull
      ?: throw IOException("Sarvam sent no answer")
    return runCatching { Json.parseToJsonElement(content).jsonObject }
      .getOrElse { throw IOException("Sarvam's answer wasn't readable", it) }
  }

  /** [text] spoken by [voice], as MP3. */
  suspend fun speak(text: String, voice: Voice): ByteArray {
    require(text.length <= 2_500)
    val cost = text.length * Prices.voice(voice.model)
    ledger.check(cost)
    val answer = post("/text-to-speech", json(buildJsonObject {
      put("text", text)
      put("language_code", voice.language)
      put("speaker", voice.speaker)
      put("model", voice.model)
      put("speech_sample_rate", 24_000)
      put("output_audio_codec", "mp3")
    }))
    ledger.add(cost)
    val audio = (answer["audios"] as? JsonArray)?.firstOrNull()?.jsonPrimitive?.contentOrNull
      ?: throw IOException("Bulbul sent no audio")
    return Base64.getDecoder().decode(audio)
  }

  /** What was said in [wav] (up to 30 s), in any language Saaras knows, English words left in English. */
  suspend fun listen(wav: ByteArray, seconds: Double): Heard {
    require(seconds <= 30)
    val cost = seconds * Prices.STT_SECOND
    ledger.check(cost)
    val answer = post("/speech-to-text", MultipartBody.Builder().setType(MultipartBody.FORM)
      .addFormDataPart("model", "saaras:v4")
      .addFormDataPart("mode", "codemix")
      .addFormDataPart("language_code", "unknown")
      .addFormDataPart("file", "call.wav", wav.toRequestBody("audio/wav".toMediaType()))
      .build())
    ledger.add(cost)
    return Heard(
      answer["transcript"]?.jsonPrimitive?.contentOrNull.orEmpty().trim(),
      answer["language_code"]?.jsonPrimitive?.contentOrNull,
    )
  }

  private fun json(body: JsonObject): RequestBody = body.toString().toRequestBody("application/json".toMediaType())

  private suspend fun post(path: String, body: RequestBody): JsonObject = runInterruptible(Dispatchers.IO) {
    val request = Request.Builder().url(base + path).header("api-subscription-key", key()).post(body).build()
    client.newCall(request).execute().use { response ->
      val text = response.body?.string().orEmpty()
      if (!response.isSuccessful) throw SarvamError(response.code, when (response.code) {
        401, 403 -> "Sarvam didn't accept the API key"
        402 -> "Your Sarvam credits have run out"
        429 -> "Sarvam is busy, try again in a moment"
        else -> "Sarvam error ${response.code}: ${text.take(300)}"
      })
      Json.parseToJsonElement(text).jsonObject
    }
  }

  private fun JsonObject?.count(name: String) = this?.get(name)?.jsonPrimitive?.intOrNull ?: 0
}
