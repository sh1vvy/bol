package com.sh1vvy.tarang.radio

import com.sh1vvy.tarang.sarvam.Voice

/** The host in one language. Ten Indian languages and English, the ones Bulbul speaks. */
data class Host(val code: String, val language: String, val voice: Voice)

object Hosts {
  private fun flash(code: String, language: String, speaker: String) = Host(code, language, Voice("bulbul:v4-flash", speaker, code))
  private fun v3(code: String, language: String) = Host(code, language, Voice("bulbul:v3", "shubh", code))

  // v4 Flash voices are made for one language; the rest use v3's, which speak all eleven.
  val all = listOf(
    flash("hi-IN", "Hindi", "ratan_hi_latenight"),
    flash("en-IN", "English", "sunny_en_social"),
    v3("bn-IN", "Bengali"), v3("gu-IN", "Gujarati"), v3("kn-IN", "Kannada"), v3("ml-IN", "Malayalam"),
    v3("mr-IN", "Marathi"), v3("od-IN", "Odia"), v3("pa-IN", "Punjabi"), v3("ta-IN", "Tamil"), v3("te-IN", "Telugu"),
  )

  /** The host for a language Saaras heard; null when Bulbul can't speak it. */
  fun of(code: String?): Host? = all.firstOrNull { it.code == code }
}
