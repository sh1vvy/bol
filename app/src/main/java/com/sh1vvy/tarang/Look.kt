package com.sh1vvy.tarang

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val Amber = Color(0xFFFFB45B)
val Night = Color(0xFF140F12)
val Ink = Color(0xFFF4EFEA)
val Muted = Color(0xFFBDB2AE)

@OptIn(ExperimentalTextApi::class)
private fun family(font: Int, vararg weights: Int) = FontFamily(weights.map {
  Font(font, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
})

val Figtree = family(R.font.figtree, 400, 500, 600)
val Bricolage = family(R.font.bricolage_grotesque, 500, 600)

/** The cover's strongest colour, darkened until light text reads on it. */
@Composable
fun rememberLight(artwork: String?): Color {
  val context = LocalContext.current
  var light by remember { mutableStateOf(Color(0xFF3A2320)) }
  LaunchedEffect(artwork) {
    if (artwork == null) return@LaunchedEffect
    val image = SingletonImageLoader.get(context).execute(ImageRequest.Builder(context).data(artwork).size(32).allowHardware(false).build()).image
      ?: return@LaunchedEffect
    light = withContext(Dispatchers.Default) {
      val bitmap = image.toBitmap()
      val hues = FloatArray(12)
      val hsv = FloatArray(3)
      val sums = Array(12) { FloatArray(3) }
      for (x in 0 until bitmap.width) for (y in 0 until bitmap.height) {
        val pixel = bitmap.getPixel(x, y)
        android.graphics.Color.colorToHSV(pixel, hsv)
        val weight = hsv[1] * hsv[2]
        val bin = (hsv[0] / 30).toInt().coerceIn(0, 11)
        hues[bin] += weight
        sums[bin][0] += hsv[0] * weight; sums[bin][1] += hsv[1] * weight
      }
      val best = hues.indices.maxBy { hues[it] }
      if (hues[best] < 1f) Color(0xFF2B2628)
      else Color.hsv(sums[best][0] / hues[best], (sums[best][1] / hues[best]).coerceIn(.35f, .8f), .36f)
    }
  }
  return light
}

@Composable
fun pressScale(pressed: Boolean): Float =
  animateFloatAsState(if (pressed) .94f else 1f, spring(dampingRatio = .7f, stiffness = 400f), label = "press").value
