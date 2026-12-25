package com.sh1vvy.tarang

import android.content.Context
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.sh1vvy.tarang.radio.Host
import com.sh1vvy.tarang.radio.Hosts
import com.sh1vvy.tarang.radio.Producer
import com.sh1vvy.tarang.radio.Segment
import com.sh1vvy.tarang.sarvam.Sarvam
import com.sh1vvy.tarang.youtube.Track
import com.sh1vvy.tarang.youtube.YouTubeMusic
import java.io.File
import java.security.MessageDigest
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class Phase { OFF, LISTENING, THINKING, ON }

data class Air(
  val phase: Phase = Phase.OFF,
  val station: String = "",
  val track: Track? = null,
  val playing: Boolean = false,
  /** What the host is saying, only while they're heard. */
  val saying: String? = null,
  /** What the listener last asked for. */
  val asked: String? = null,
  val host: Host = Hosts.all.first(),
  val problem: String? = null,
)

/** The station: songs on one player, the host on another, the music dipping while they talk. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class OnAir(private val context: Context, private val sarvam: Sarvam, private val catalogue: YouTubeMusic, private val producer: Producer) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private val _state = MutableStateFlow(Air())
  val state = _state.asStateFlow()

  val music: ExoPlayer = ExoPlayer.Builder(context)
    .setMediaSourceFactory(DefaultMediaSourceFactory(DataSource.Factory {
      SongSource(DefaultHttpDataSource.Factory().setUserAgent(YouTubeMusic.AGENT).createDataSource(), catalogue, (context as TarangApp)::note)
    }))
    .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
    .setHandleAudioBecomingNoisy(true)
    .setWakeMode(C.WAKE_MODE_NETWORK)
    .build()

  // No audio focus of its own: taking it would pause the music it talks over.
  private val voice = ExoPlayer.Builder(context).build().apply {
    setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(), false)
  }

  private val segments = mutableListOf<Segment>()
  private val played = mutableListOf<Track>()
  private var request = ""
  private var tuning: Job? = null
  private var more: Job? = null
  private var link: Job? = null
  @Volatile private var lineOpen = false
  /** Moving past a song that won't play, which shouldn't cut the host off as a listener's skip does. */
  private var passing = false

  init {
    music.addListener(object : Player.Listener {
      override fun onIsPlayingChanged(isPlaying: Boolean) {
        _state.update { it.copy(playing = isPlaying) }
        if (!isPlaying && !music.playWhenReady) voice.pause() else if (isPlaying) voice.play()
      }

      override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
        val now = segments.getOrNull(music.currentMediaItemIndex)?.takeIf { item != null } ?: return
        played += now.track
        _state.update { it.copy(track = now.track) }
        // A skip calls off whatever was about to be said about the song skipped to.
        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK && !passing) hush()
        if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) introduceNext()
        if (music.mediaItemCount - music.currentMediaItemIndex <= 2) extend()
      }

      override fun onPlayerError(error: PlaybackException) {
        music.currentMediaItem?.mediaId?.let(catalogue::forget)
        (context as TarangApp).note("gave up on ${music.currentMediaItem?.mediaMetadata?.title}: ${error.cause?.message}")
        if (music.hasNextMediaItem()) {
          passing = true
          music.seekToNextMediaItem()
          passing = false
          music.prepare()
        }
        else _state.update { it.copy(problem = "This song wouldn't play") }
      }
    })
  }

  fun speakIn(host: Host) = _state.update { it.copy(host = host) }

  /** The listener picks up the phone. The music drops so the call is heard clearly. */
  fun call() {
    if (lineOpen) return
    lineOpen = true
    tuning?.cancel()
    hush()
    val before = if (music.mediaItemCount > 0) Phase.ON else Phase.OFF
    tuning = scope.launch {
      _state.update { it.copy(phase = Phase.LISTENING, problem = null) }
      attempt(before) {
        music.volume = 0f
        val call = try { Mic.record { lineOpen } } finally { lineOpen = false; music.volume = 1f }
        if (call.seconds < .6) { _state.update { it.copy(phase = before) }; return@attempt }
        if (BuildConfig.DEBUG) withContext(Dispatchers.IO) { lastCall.writeBytes(call.wav) }
        answer(call)
      }
    }
  }

  private suspend fun answer(call: Recording) {
    _state.update { it.copy(phase = Phase.THINKING, asked = null) }
    val heard = sarvam.listen(call.wav, call.seconds)
    (context as TarangApp).note("call: %.1fs, peak %.3f, heard %s: %s".format(call.seconds, call.peak, heard.language, heard.text))
    if (heard.text.isBlank()) throw java.io.IOException("Didn't catch that. Hold the button and speak.")
    Hosts.of(heard.language)?.let(::speakIn)
    produce(heard.text)
  }

  /** Debug builds keep the latest call here, so one that went wrong can be sent again. */
  private val lastCall get() = File(context.cacheDir, "call.wav")

  fun replayCall() {
    val wav = lastCall.readBytes()
    tuning?.cancel()
    tuning = scope.launch { attempt(Phase.OFF) { answer(Recording(wav, (wav.size - 44) / 32_000.0)) } }
  }

  fun hangUp() { lineOpen = false }

  fun ask(text: String) {
    if (text.isBlank()) return
    tuning?.cancel()
    val before = if (music.mediaItemCount > 0) Phase.ON else Phase.OFF
    tuning = scope.launch { attempt(before) { produce(text.trim()) } }
  }

  fun toggle() { if (music.isPlaying) music.pause() else { music.prepare(); music.play() } }

  /** Debug builds only: jumps near the song's end, to check the host without waiting for it. */
  fun skipToEnd() { if (left() != Long.MAX_VALUE) music.seekTo(music.duration - 30_000) }

  fun next() { if (music.hasNextMediaItem()) music.seekToNextMediaItem() }

  private suspend fun attempt(before: Phase, work: suspend () -> Unit) {
    try {
      work()
    } catch (cancelled: CancellationException) {
      throw cancelled
    } catch (error: Exception) {
      _state.update { it.copy(phase = before, problem = error.message ?: "Something went wrong") }
    }
  }

  /** The host answers as soon as they can, over whatever's playing; the songs follow when they're found. */
  private suspend fun produce(text: String) {
    _state.update { it.copy(phase = Phase.THINKING, asked = text, problem = null) }
    val host = state.value.host
    val playing = state.value.track
    more?.cancel()
    hush()
    val reply = producer.reply(text, host, clock(), playing)
    link = scope.launch { clip(reply.opener, host)?.let { say(reply.opener, it) } }
    val songs = producer.songs(text, reply, host, clock(), playing, played)
    request = text
    segments.clear()
    segments += songs
    music.setMediaItems(songs.map { item(it.track) })
    music.prepare()
    music.play()
    _state.update { it.copy(phase = Phase.ON, station = reply.station) }
    introduceNext()
  }

  /** Keeps the station going in the same spirit once it's down to its last songs. */
  private fun extend() {
    if (more?.isActive == true) return
    more = scope.launch {
      try {
        val host = state.value.host
        val text = "Keep going: $request"
        val playing = state.value.track
        val songs = producer.songs(text, producer.reply(text, host, clock(), playing), host, clock(), playing, played + segments.map { it.track })
        segments += songs
        music.addMediaItems(songs.map { item(it.track) })
        if (link?.isActive != true) introduceNext()
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (error: Exception) {
        (context as TarangApp).note("couldn't extend: $error")
      }
    }
  }

  private fun introduceNext() {
    val speaking = link
    link = scope.launch { speaking?.join(); introduce() }
  }

  /** Voices the next song's line while this one plays, then says it over the change between them. */
  private suspend fun introduce() {
    val from = music.currentMediaItemIndex
    val next = segments.getOrNull(from + 1) ?: return
    val line = next.say ?: return
    // Only once this song is well under way, so skipping through songs costs no voice.
    waitUntil { music.currentPosition > 20_000 || left() < 25_000 }
    if (music.currentMediaItemIndex != from) return
    val clip = clip(line, state.value.host) ?: return
    val length = load(clip) ?: return
    waitUntil { music.currentMediaItemIndex != from || left() < length - OVER_INTRO_MS }
    if (music.currentMediaItemIndex != from) return
    say(line, clip)
  }

  private suspend fun waitUntil(done: () -> Boolean) { while (!done()) delay(100) }

  private fun left(): Long = if (music.duration == C.TIME_UNSET) Long.MAX_VALUE else music.duration - music.currentPosition

  private suspend fun load(clip: File): Long? {
    voice.setMediaItem(MediaItem.fromUri(Uri.fromFile(clip)))
    voice.playWhenReady = false
    voice.prepare()
    withTimeoutOrNull(5_000) { while (voice.playbackState != Player.STATE_READY) delay(20) } ?: return null
    return voice.duration.takeIf { it > 0 }
  }

  private suspend fun say(line: String, clip: File) {
    if (load(clip) == null) return
    (context as TarangApp).note("host at ${music.currentPosition / 1000}s, ${left() / 1000}s left: $line")
    try {
      _state.update { it.copy(saying = line) }
      fade(DUCKED)
      voice.play()
      while (voice.playbackState != Player.STATE_ENDED && voice.playerError == null) delay(50)
      _state.update { it.copy(saying = null) }
      fade(1f)
    } finally {
      _state.update { it.copy(saying = null) }
    }
  }

  private suspend fun fade(to: Float) {
    val from = music.volume
    for (step in 1..12) { music.volume = from + (to - from) * step / 12; delay(25) }
  }

  private fun hush() {
    link?.cancel()
    link = null
    voice.stop()
    music.volume = 1f
    _state.update { it.copy(saying = null) }
  }

  /** The line as audio, voiced once and kept. The music carries on without the host if Bulbul can't. */
  private suspend fun clip(line: String, host: Host): File? {
    if (line.isBlank()) return null
    val name = MessageDigest.getInstance("SHA-256").digest("${host.voice}|$line".toByteArray()).joinToString("") { "%02x".format(it) }
    val file = File(context.cacheDir, "voice/$name.mp3")
    if (file.length() > 0) return file
    return try {
      val audio = sarvam.speak(line, host.voice)
      withContext(Dispatchers.IO) {
        file.parentFile?.mkdirs()
        val part = File(file.path + ".part")
        part.writeBytes(audio)
        part.renameTo(file)
      }
      file
    } catch (cancelled: CancellationException) {
      throw cancelled
    } catch (error: Exception) {
      _state.update { it.copy(problem = error.message) }
      null
    }
  }

  private fun item(track: Track) = MediaItem.Builder().setMediaId(track.id).setUri(Uri.fromParts(SongSource.SCHEME, track.id, null))
    .setMediaMetadata(MediaMetadata.Builder().setTitle(track.title).setArtist(track.artist).setArtworkUri(track.artwork?.let(Uri::parse)).build())
    .build()

  private fun clock() = LocalDateTime.now().format(DateTimeFormatter.ofPattern("EEEE, h:mm a", Locale.ENGLISH))

  private companion object {
    const val DUCKED = .22f
    /** How much of a line runs on over the next song's opening. */
    const val OVER_INTRO_MS = 2_500L
  }
}
