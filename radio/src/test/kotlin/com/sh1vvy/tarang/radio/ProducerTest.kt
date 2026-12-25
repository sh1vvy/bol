package com.sh1vvy.tarang.radio

import com.sh1vvy.tarang.youtube.Track
import kotlin.test.*
import kotlinx.serialization.json.*

class ProducerTest {
  private fun track(id: String, title: String, artist: String) = Track(id, title, artist, null, 0)
  private val kun = track("1", "Kun Faya Kun (From \"Rockstar\")", "A.R. Rahman, Javed Ali")
  private val sham = track("2", "Yeh Shaam Mastani", "Kishore Kumar")

  @Test fun shelfHoldsEachSongOnceAndNothingPlayed() {
    val again = track("3", "Kun Faya Kun", "A.R. Rahman")
    assertEquals(listOf(kun, sham), Producer.shelf(listOf(listOf(kun, sham), listOf(again)), emptyList()))
    assertEquals(listOf(sham), Producer.shelf(listOf(listOf(kun, sham)), played = listOf(again)))
  }

  @Test fun shelfTakesFromEachSearchInTurn() {
    val other = track("5", "O Mere Dil Ke Chain", "Kishore Kumar")
    assertEquals(listOf(kun, other, sham), Producer.shelf(listOf(listOf(kun, sham), listOf(other)), emptyList()))
  }

  @Test fun shelfSkipsLongMixes() {
    val mix = Track("4", "Non-Stop Remix", "Various", null, 24 * 60_000L)
    assertEquals(listOf(sham), Producer.shelf(listOf(listOf(mix, sham)), emptyList()))
  }

  @Test fun shelfTellsHindiTitlesApart() {
    val songs = listOf(track("1", "तुम ही हो", "अरिजीत"), track("2", "तुम हो", "अरिजीत"))
    assertEquals(songs, Producer.shelf(listOf(songs), emptyList()))
  }

  @Test fun onlyRealSongsAreChosen() {
    val answer = Json.parseToJsonElement("""{"songs":[{"number":2,"say":""},{"number":9,"say":"x"},{"number":0,"say":"x"},{"number":1,"say":"सुनिए"},{"number":2,"say":"y"}]}""").jsonObject
    assertEquals(listOf(Segment(sham, null), Segment(kun, "सुनिए")), Producer.choose(listOf(kun, sham), answer))
  }

  @Test fun hostsHaveOneVoicePerLanguage() {
    assertEquals(11, Hosts.all.map { it.code }.distinct().size)
    assertNull(Hosts.of("ur-IN"))
  }
}
