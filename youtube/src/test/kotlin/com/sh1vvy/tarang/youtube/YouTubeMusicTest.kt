package com.sh1vvy.tarang.youtube

import kotlin.test.*
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue

class YouTubeMusicTest {
  @Test fun readsLinks() {
    assertEquals("abcdefghijk", YouTubeMusic.videoId("https://music.youtube.com/watch?v=abcdefghijk&x=1"))
    assertEquals("https://a/b=w1080-h1080-l90-rj", YouTubeMusic.large("https://a/b=w120-h120-l90-rj"))
    assertEquals(5_000, YouTubeMusic.expiry("https://a/b?x=1&expire=5"))
  }

  /** Talks to YouTube: LIVE=1 ./gradlew :youtube:test */
  @Test fun findsAndStreamsASong() {
    assumeTrue(System.getenv("LIVE") == "1")
    val music = YouTubeMusic()
    val song = runBlocking { music.songs("Kun Faya Kun A.R. Rahman") }.first()
    println("$song")
    assertTrue(song.title.contains("Kun Faya Kun", ignoreCase = true))
    assertTrue(music.stream(song.id).expiresAtMs > System.currentTimeMillis())
  }
}
