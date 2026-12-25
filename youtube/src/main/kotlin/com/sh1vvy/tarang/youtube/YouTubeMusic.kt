package com.sh1vvy.tarang.youtube

import java.io.IOException
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.StreamInfoItem

data class Track(val id: String, val title: String, val artist: String, val artwork: String?, val durationMs: Long)

data class Stream(val url: String, val expiresAtMs: Long)

/** YouTube Music's song catalogue and its public audio streams, signed out. */
class YouTubeMusic {
  private val streams = ConcurrentHashMap<String, Stream>()

  init { start() }

  suspend fun songs(query: String): List<Track> = runInterruptible(Dispatchers.IO) {
    val search = ServiceList.YouTube.getSearchExtractor(query, listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS), "")
    search.fetchPage()
    search.initialPage.items.filterIsInstance<StreamInfoItem>().mapNotNull { item ->
      val id = videoId(item.url) ?: return@mapNotNull null
      Track(id, item.name, item.uploaderName.orEmpty(), item.thumbnails.maxByOrNull { it.width }?.url?.let(::large),
        item.duration.coerceAtLeast(0) * 1000)
    }
  }

  /** The audio to play for a song now. Blocking: the player calls it from its loading thread. */
  fun stream(id: String): Stream {
    val now = System.currentTimeMillis()
    streams[id]?.takeIf { it.expiresAtMs > now + 60_000 }?.let { return it }
    val page = ServiceList.YouTube.getStreamExtractor("https://www.youtube.com/watch?v=$id")
    page.fetchPage()
    val audio = page.audioStreams.filter { it.isUrl && it.content.startsWith("https://") }
      .maxWithOrNull(compareBy({ it.format == MediaFormat.WEBMA_OPUS }, { it.averageBitrate }))
      ?: throw IOException("No audio for this song")
    return Stream(audio.content, expiry(audio.content) ?: (now + 600_000)).also { streams[id] = it }
  }

  fun forget(id: String) { streams.remove(id) }

  companion object {
    private const val AGENT = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36"
    private var started = false

    internal fun videoId(url: String): String? =
      URI(url).rawQuery?.split('&')?.firstOrNull { it.startsWith("v=") }?.drop(2)?.takeIf { Regex("[A-Za-z0-9_-]{11}").matches(it) }

    internal fun large(url: String) = url.replace(Regex("=w\\d+-h\\d+"), "=w1080-h1080")

    internal fun expiry(url: String): Long? =
      URI(url).rawQuery?.split('&')?.firstOrNull { it.startsWith("expire=") }?.drop(7)?.toLongOrNull()?.times(1000)

    @Synchronized private fun start() {
      if (started) return
      val client = OkHttpClient.Builder().callTimeout(30, TimeUnit.SECONDS).build()
      NewPipe.init(object : Downloader() {
        override fun execute(request: Request): Response {
          val call = okhttp3.Request.Builder().url(request.url()).header("User-Agent", AGENT)
          request.headers().forEach { (name, values) -> call.removeHeader(name); values.forEach { call.addHeader(name, it) } }
          call.method(request.httpMethod(), request.dataToSend()?.toRequestBody())
          return client.newCall(call.build()).execute().use {
            Response(it.code, it.message, it.headers.toMultimap(), it.body?.string().orEmpty(), it.request.url.toString())
          }
        }
      }, Localization("en", "IN"), ContentCountry("IN"))
      started = true
    }
  }
}
