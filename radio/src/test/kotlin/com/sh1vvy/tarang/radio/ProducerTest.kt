package com.sh1vvy.tarang.radio

import com.sh1vvy.tarang.youtube.Track
import kotlin.test.*

class ProducerTest {
  private fun track(title: String, artist: String) = Track("abcdefghijk", title, artist, null, 0)
  private fun pick(title: String, artist: String) = Pick(title, artist, "")

  @Test fun acceptsTheSongThroughSpellingAndSubtitles() {
    assertTrue(Producer.matches(pick("Kun Faya Kun", "A.R. Rahman"), track("Kun Faya Kun (From \"Rockstar\")", "A.R. Rahman, Javed Ali, Mohit Chauhan")))
    assertTrue(Producer.matches(pick("Déjà Vu", "Beyoncé"), track("Deja Vu", "Beyonce")))
    assertTrue(Producer.matches(pick("तुम ही हो", "Arijit Singh"), track("तुम ही हो", "Arijit Singh")))
  }

  @Test fun refusesAnotherSongOrSinger() {
    assertFalse(Producer.matches(pick("Tum Hi Ho", "Arijit Singh"), track("Tum Se Hi", "Mohit Chauhan")))
    assertFalse(Producer.matches(pick("Tum Hi Ho", "Arijit Singh"), track("Tum Hi Ho", "Karaoke Hits")))
  }

  @Test fun hostsHaveOneVoicePerLanguage() {
    assertEquals(11, Hosts.all.map { it.code }.distinct().size)
    assertNull(Hosts.of("ur-IN"))
  }
}
