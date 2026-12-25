package com.sh1vvy.tarang.radio

import com.sh1vvy.tarang.sarvam.Sarvam
import com.sh1vvy.tarang.youtube.Track
import com.sh1vvy.tarang.youtube.YouTubeMusic
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.*

/** One song and what the host says going into it, if anything. */
data class Segment(val track: Track, val say: String?)

data class Show(val name: String, val opener: String, val segments: List<Segment>)

internal data class Pick(val title: String, val artist: String, val say: String)

/** Turns what a listener asks for into a stretch of radio: Sarvam-105B writes it, YouTube Music has the songs. */
class Producer(private val sarvam: Sarvam, private val music: YouTubeMusic) {
  /** [playing] is on air while the listener calls in; [played] are songs not to repeat. */
  suspend fun plan(request: String, host: Host, clock: String, playing: Track?, played: List<Track>): Show {
    val answer = sarvam.ask(system(host), prompt(request, clock, playing, played), "show", SCHEMA)
    val picks = answer["songs"]?.jsonArray.orEmpty().map { it.jsonObject }.map { Pick(it.text("title"), it.text("artist"), it.text("say")) }
    val segments = coroutineScope { picks.take(SONGS).map { async { find(it) } }.awaitAll() }
      .filterNotNull().distinctBy { it.track.id }.filterNot { s -> played.any { it.id == s.track.id } }
    if (segments.isEmpty()) throw IOException("Couldn't find those songs. Try asking another way.")
    return Show(answer.text("station"), answer.text("opener"), segments)
  }

  /** The song a pick names, or nothing: a near miss would make the host introduce the wrong song. */
  private suspend fun find(pick: Pick): Segment? {
    val found = try {
      music.songs("${pick.title} ${pick.artist}")
    } catch (cancelled: CancellationException) {
      throw cancelled
    } catch (_: Exception) {
      return null
    }
    return found.take(5).firstOrNull { matches(pick, it) }?.let { Segment(it, pick.say.ifBlank { null }) }
  }

  companion object {
    const val SONGS = 6

    internal fun matches(pick: Pick, track: Track): Boolean {
      val wanted = words(pick.title)
      val title = words(track.title)
      if (wanted.isEmpty() || !title.containsAll(wanted)) return false
      return words(pick.artist).any { it.length > 2 && it in words(track.artist) }
    }

    private fun words(text: String): Set<String> =
      java.text.Normalizer.normalize(text.substringBefore('('), java.text.Normalizer.Form.NFD)
        .replace(Regex("(?<=[A-Za-z])\\p{Mn}+"), "").lowercase()
        .split(Regex("[^\\p{L}\\p{M}\\p{N}]+")).filter(String::isNotBlank).toSet()

    internal fun prompt(request: String, clock: String, playing: Track?, played: List<Track>) = buildString {
      appendLine("It is $clock.")
      playing?.let { appendLine("On air right now: ${it.title} by ${it.artist}.") }
      if (played.isNotEmpty()) appendLine("Already played, don't repeat: " + played.takeLast(20).joinToString("; ") { "${it.title} by ${it.artist}" })
      append("The listener says: \"$request\"")
    }

    internal fun system(host: Host) = """
      You host and programme a live radio station for one listener in India. Speak ${host.language}, the relaxed way
      people really talk on air, mixing in English words where they come naturally. Write ${host.language} in its own
      script and English words in Latin script.
      Pick $SONGS real, released songs that answer what the listener said: the mood, language, era or artist they asked
      for, or songs close to what they mention. Mix songs they'll know with one or two they may not. Order them so they flow.
      Give each title and main singer in Latin letters, exactly as YouTube Music lists them.
      opener: one or two short sentences answering the listener directly, leading into the first song. Under 200 characters.
      say: what you say going into that song, under 160 characters. Leave it empty for the first song and for about half
      the others; good radio lets music breathe.
      Never state chart positions, dates, awards or stories about a song. Say how it feels and why it's next.
      Everything is read aloud: no emoji, no hashtags, no stage directions.
      station: two or three words naming this stretch of radio.
    """.trimIndent()

    private val SCHEMA = Json.parseToJsonElement("""
      {"type":"object","additionalProperties":false,"required":["station","opener","songs"],"properties":{
        "station":{"type":"string"},"opener":{"type":"string"},
        "songs":{"type":"array","items":{"type":"object","additionalProperties":false,"required":["title","artist","say"],
          "properties":{"title":{"type":"string"},"artist":{"type":"string"},"say":{"type":"string"}}}}}}
    """).jsonObject

    private fun JsonObject.text(name: String) = this[name]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
  }
}
