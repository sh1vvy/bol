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

/** The host's reply to a listener, and where to look for the music. */
data class Reply(val station: String, val opener: String, val searches: List<String>)

/**
 * Turns what a listener asks for into a stretch of radio, in two steps: Sarvam-105B answers the listener and says what
 * to search for, then programmes the show from songs YouTube Music really has. Asked for songs from memory it invents
 * some, or credits them to the wrong singer.
 */
class Producer(private val sarvam: Sarvam, private val music: YouTubeMusic, private val log: (String) -> Unit = {}) {
  /** [playing] is on air while the listener calls in. */
  suspend fun reply(request: String, host: Host, clock: String, playing: Track?): Reply {
    val answer = sarvam.ask(replyRules(host), moment(request, clock, playing), "reply", REPLY)
    return Reply(answer.text("station"), answer.text("opener"),
      answer["searches"]?.jsonArray.orEmpty().mapNotNull { it.jsonPrimitive.contentOrNull }.filter(String::isNotBlank).take(6))
      .also { log("searching ${it.searches}") }
  }

  /** The songs for [reply], none of them [played] already. */
  suspend fun songs(request: String, reply: Reply, host: Host, clock: String, playing: Track?, played: List<Track>): List<Segment> {
    val found = coroutineScope { reply.searches.map { async { search(it) } }.awaitAll() }
    val shelf = shelf(found, played)
    log("shelf: ${shelf.map { "${it.title} by ${it.artist}" }}")
    if (shelf.isEmpty()) throw IOException("Couldn't find songs for that. Try asking another way.")
    // Music matters more than talk: if the programming fails, the songs still play, without the host.
    val segments = try {
      val answer = sarvam.ask(showRules(host), "${moment(request, clock, playing)}\n\nSongs you have:\n${list(shelf)}", "show", SHOW)
      log("plan: ${answer.text("plan")}")
      choose(shelf, answer)
    } catch (cancelled: CancellationException) {
      throw cancelled
    } catch (error: Exception) {
      log("programming failed: $error")
      emptyList()
    }
    log("chose ${segments.map { "${it.track.title} by ${it.track.artist}" }} from ${shelf.size}")
    return segments.ifEmpty { shelf.take(SONGS).map { Segment(it, null) } }
  }

  private suspend fun search(query: String): List<Track> = try {
    music.songs(query)
  } catch (cancelled: CancellationException) {
    throw cancelled
  } catch (error: Exception) {
    log("search failed: $query: $error")
    emptyList()
  }

  companion object {
    const val SONGS = 8
    private const val PER_SEARCH = 6

    /** The best of every search, each song once, whichever of its uploads came up. */
    internal fun shelf(found: List<List<Track>>, played: List<Track>): List<Track> {
      val heard = played.map(::song).toSet()
      val lists = found.map { it.filter(::fits).take(PER_SEARCH) }
      // One from each search in turn, so the top of the shelf isn't all one search.
      return (0 until PER_SEARCH).flatMap { i -> lists.mapNotNull { it.getOrNull(i) } }.distinctBy(::song).filterNot { song(it) in heard }
    }

    /** A song, not a jukebox mix or a snippet. */
    private fun fits(track: Track) = track.durationMs == 0L || track.durationMs in 60_000..600_000

    private fun song(track: Track) =
      (track.title.substringBefore('(').substringBefore(" - ") + "|" + track.artist.substringBefore(','))
        .lowercase().filter { it.isLetterOrDigit() || it == '|' || Character.getType(it) == Character.NON_SPACING_MARK.toInt() ||
          Character.getType(it) == Character.COMBINING_SPACING_MARK.toInt() }

    internal fun list(shelf: List<Track>) = shelf.mapIndexed { i, it -> "${i + 1}. ${it.title} by ${it.artist}" }.joinToString("\n")

    internal fun choose(shelf: List<Track>, answer: JsonObject): List<Segment> =
      answer["songs"]?.jsonArray.orEmpty().map { it.jsonObject }.mapNotNull { pick ->
        shelf.getOrNull((pick["number"]?.jsonPrimitive?.intOrNull ?: 0) - 1)?.let { Segment(it, pick.text("say").ifBlank { null }) }
      }.distinctBy { it.track.id }.take(SONGS)

    private fun moment(request: String, clock: String, playing: Track?) = buildString {
      appendLine("It is $clock.")
      playing?.let { appendLine("On air right now: ${it.title} by ${it.artist}.") }
      append("The listener says: \"$request\"")
    }

    private fun manner(host: Host) = """
      You host a live radio station for one listener in India. Speak ${host.language}, the relaxed way people really talk
      on air, mixing in English words where they come naturally. Write ${host.language} in its own script and only
      genuinely English words in Latin script. Never romanise ${host.language}; people's names go in its script too.
      Everything is read aloud: no emoji, no hashtags, no stage directions.
    """.trimIndent()

    private fun replyRules(host: Host) = manner(host) + "\n" + """
      opener: one or two short sentences that show you heard what they asked for, picking up their mood or the artist
      they named, as you go to find the music. Warm and respectful, like a favourite late-night host. Name no song.
      Under 200 characters.
      station: two or three words naming this stretch of radio.
      searches: 5 or 6 YouTube Music song searches, in Latin letters, that together find about thirty songs fitting the
      mood, language, era or artist asked for. When an artist is named, the first search is their full name alone and
      the others are their full name with a mood, theme or era ("Kishore Kumar romantic 70s"). Otherwise name artists who
      suit the request, not just moods.
    """.trimIndent()

    private fun showRules(host: Host) = manner(host) + "\n" + """
      Programme the next 6 to $SONGS songs from the numbered list, only from it, in an order that flows. When the listener
      named an artist or language, choose songs by that artist or in that language first; singers credited on a composer's
      song count. Then fit the mood. Prefer original recordings to covers,
      remixes and karaoke.
      plan: think first, in English, under 60 words. What does this moment need: tempo, energy, feeling? Then the numbers
      of the songs that truly suit it, and which popular ones on the list don't. The list is in no order; don't just take
      it from the top.
      say: what you say going into that song, under 160 characters: a full spoken sentence, never
      just the title. Leave it empty for the first song and for about half
      the others; good radio lets music breathe.
      Never state chart positions, dates, films, awards or stories about a song. Say how it feels and why it's next.
    """.trimIndent()

    private val REPLY = Json.parseToJsonElement("""
      {"type":"object","additionalProperties":false,"required":["station","opener","searches"],"properties":{
        "station":{"type":"string"},"opener":{"type":"string"},"searches":{"type":"array","maxItems":6,"items":{"type":"string"}}}}
    """).jsonObject

    private val SHOW = Json.parseToJsonElement("""
      {"type":"object","additionalProperties":false,"required":["plan","songs"],"properties":{
        "plan":{"type":"string","maxLength":500},
        "songs":{"type":"array","minItems":6,"maxItems":8,"items":{"type":"object","additionalProperties":false,"required":["number","say"],
          "properties":{"number":{"type":"integer"},"say":{"type":"string","maxLength":200}}}}}}
    """).jsonObject

    private fun JsonObject.text(name: String) = this[name]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
  }
}
