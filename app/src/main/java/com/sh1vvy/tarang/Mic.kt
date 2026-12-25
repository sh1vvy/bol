package com.sh1vvy.tarang

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class Recording(val wav: ByteArray, val seconds: Double) {
  /** The loudest moment, 0 to 1. Near nothing means the microphone gave silence. */
  val peak: Double by lazy {
    val samples = ByteBuffer.wrap(wav, 44, wav.size - 44).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
    var top = 0
    while (samples.hasRemaining()) top = maxOf(top, kotlin.math.abs(samples.get().toInt()))
    top / 32768.0
  }
}

/** A listener's call: 16 kHz mono WAV, the shape Saaras hears best, up to its 30-second limit. */
object Mic {
  private const val RATE = 16_000
  private const val LONGEST = RATE * 2 * 28

  /** Records until [open] is false. The caller holds the microphone permission. */
  @SuppressLint("MissingPermission")
  suspend fun record(open: () -> Boolean): Recording = withContext(Dispatchers.IO) {
    val smallest = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
    val mic = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO,
      AudioFormat.ENCODING_PCM_16BIT, maxOf(smallest, RATE / 2))
    val pcm = ByteArrayOutputStream()
    try {
      if (mic.state != AudioRecord.STATE_INITIALIZED) throw IOException("The microphone isn't available")
      mic.startRecording()
      val chunk = ByteArray(3_200)
      while (open() && pcm.size() < LONGEST) {
        val read = mic.read(chunk, 0, chunk.size)
        if (read < 0) throw IOException("The microphone stopped")
        pcm.write(chunk, 0, read)
      }
    } finally {
      mic.release()
    }
    Recording(wav(pcm.toByteArray()), pcm.size() / (RATE * 2.0))
  }

  private fun wav(pcm: ByteArray): ByteArray =
    ByteBuffer.allocate(44 + pcm.size).order(ByteOrder.LITTLE_ENDIAN).apply {
      put("RIFF".toByteArray()); putInt(36 + pcm.size); put("WAVEfmt ".toByteArray())
      putInt(16); putShort(1); putShort(1); putInt(RATE); putInt(RATE * 2); putShort(2); putShort(16)
      put("data".toByteArray()); putInt(pcm.size); put(pcm)
    }.array()
}
