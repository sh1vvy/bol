package com.sh1vvy.tarang

import android.app.Application
import com.sh1vvy.tarang.radio.Producer
import com.sh1vvy.tarang.sarvam.Ledger
import com.sh1vvy.tarang.sarvam.Sarvam
import com.sh1vvy.tarang.youtube.YouTubeMusic
import java.time.LocalDate

class TarangApp : Application() {
  private val prefs by lazy { getSharedPreferences("tarang", MODE_PRIVATE) }

  var key: String
    get() = prefs.getString("key", null) ?: BuildConfig.SARVAM_API_KEY
    set(value) = prefs.edit().putString("key", value.trim()).apply()

  val air by lazy {
    val music = YouTubeMusic()
    val sarvam = Sarvam({ key }, ledger(), log = ::note)
    OnAir(this, sarvam, music, Producer(sarvam, music, ::note))
  }

  private fun ledger(): Ledger {
    val today = "spent-${LocalDate.now()}"
    return Ledger(prefs.getFloat(today, 0f).toDouble(), DAILY_RUPEES) { prefs.edit().putFloat(today, it.toFloat()).apply() }
  }

  /** What the station is doing, in the debug build's log. */
  fun note(line: String) { if (BuildConfig.DEBUG) android.util.Log.d("Tarang", line) }

  private companion object {
    /** Keeps one runaway day from eating the hackathon's credits. */
    const val DAILY_RUPEES = 100.0
  }
}
