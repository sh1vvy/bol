package com.sh1vvy.tarang

import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import com.sh1vvy.tarang.youtube.YouTubeMusic

/** Opens `song:<id>` as that song's audio. YouTube refuses a link now and then; a fresh one usually plays. */
@androidx.annotation.OptIn(UnstableApi::class)
class SongSource(private val web: DataSource, private val music: YouTubeMusic, private val log: (String) -> Unit) : DataSource by web {
  override fun open(dataSpec: DataSpec): Long {
    if (dataSpec.uri.scheme != SCHEME) return web.open(dataSpec)
    val id = dataSpec.uri.schemeSpecificPart
    return try {
      web.open(dataSpec.withUri(Uri.parse(music.stream(id).url)))
    } catch (refused: HttpDataSource.InvalidResponseCodeException) {
      if (refused.responseCode != 403 && refused.responseCode != 410) throw refused
      log("link refused for $id, asking again")
      web.close()
      music.forget(id)
      web.open(dataSpec.withUri(Uri.parse(music.stream(id).url)))
    }
  }

  // Delegation skips interface defaults, and the player reads content type from these.
  override fun getResponseHeaders(): Map<String, List<String>> = web.responseHeaders

  companion object { const val SCHEME = "song" }
}
