package com.sh1vvy.tarang

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.sh1vvy.tarang.radio.Host
import com.sh1vvy.tarang.radio.Hosts

/** One screen: what's on air, what the host is saying, and a line to call in on. */
@Composable
fun StationScreen(
  air: Air,
  onCall: () -> Unit,
  onHangUp: () -> Unit,
  onAsk: (String) -> Unit,
  onToggle: () -> Unit,
  onNext: () -> Unit,
  onLanguage: (Host) -> Unit,
) {
  val light by animateColorAsState(rememberLight(air.track?.artwork), tween(450), label = "light")
  Box(Modifier.fillMaxSize().background(Night)) {
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(light, light.copy(alpha = .45f), Color.Transparent))))
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp)) {
      Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Tarang", color = Ink, fontFamily = Bricolage, fontWeight = FontWeight.SemiBold, fontSize = 20.sp)
        Spacer(Modifier.weight(1f))
        Text(air.station, color = Muted, fontFamily = Figtree, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
      Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) { Words(air) }
      air.track?.let { NowPlaying(it.title, it.artist, air.playing, onToggle, onNext) }
      air.problem?.let { Text(it, color = Amber, fontFamily = Figtree, fontSize = 14.sp, modifier = Modifier.padding(top = 16.dp)) }
      Languages(air.host, onLanguage)
      AskBar(onAsk)
      CallButton(air.phase, onCall, onHangUp, Modifier.align(Alignment.CenterHorizontally).padding(top = 20.dp, bottom = 24.dp))
    }
  }
}

/** The host's words while they talk; otherwise what this moment is. */
@Composable
private fun Words(air: Air) {
  val words = when {
    air.phase == Phase.LISTENING -> "Go ahead, you're on the line"
    air.saying != null -> air.saying
    air.phase == Phase.THINKING -> air.asked?.let { "“$it”" } ?: "One second…"
    air.phase == Phase.OFF -> "What do you feel like hearing?"
    else -> null
  }
  AnimatedContent(words, transitionSpec = { fadeIn(tween(300, 100)) togetherWith fadeOut(tween(150)) }, label = "words") { text ->
    if (text != null) {
      val size = if (text.length > 120) 25.sp else 32.sp
      Text(text, color = Ink, fontFamily = Bricolage, fontWeight = FontWeight.Medium, fontSize = size, lineHeight = size * 1.3f)
    } else if (air.track?.artwork != null) {
      BoxWithConstraints(Modifier.fillMaxSize().padding(vertical = 20.dp), Alignment.Center) {
        // With the keyboard up there's no room for a cover worth seeing.
        if (maxHeight > 120.dp) AsyncImage(air.track.artwork, null, contentScale = ContentScale.Crop,
          modifier = Modifier.aspectRatio(1f).clip(RoundedCornerShape(22.dp)))
      }
    }
  }
}

@Composable
private fun NowPlaying(title: String, artist: String, playing: Boolean, onToggle: () -> Unit, onNext: () -> Unit) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f).padding(end = 14.dp)) {
      Text(title, color = Ink, fontFamily = Figtree, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(artist, color = Muted, fontFamily = Figtree, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Tap(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Pause" else "Play", onToggle)
    Tap(Icons.Rounded.SkipNext, "Next song", onNext)
  }
}

@Composable
private fun Tap(icon: ImageVector, label: String, onClick: () -> Unit) {
  val touch = remember { MutableInteractionSource() }
  val pressed by touch.collectIsPressedAsState()
  val scale = pressScale(pressed)
  Box(Modifier.size(48.dp).graphicsLayer { scaleX = scale; scaleY = scale }.clickable(touch, null, onClick = onClick), Alignment.Center) {
    Icon(icon, label, tint = Ink, modifier = Modifier.size(30.dp))
  }
}

@Composable
private fun Languages(host: Host, onLanguage: (Host) -> Unit) {
  Row(Modifier.fillMaxWidth().padding(top = 16.dp).horizontalScroll(rememberScrollState())) {
    Hosts.all.forEach {
      val chosen = it == host
      Box(Modifier.height(48.dp).clip(CircleShape).clickable(remember { MutableInteractionSource() }, null) { onLanguage(it) }
        .padding(end = 20.dp), Alignment.Center) {
        Text(it.language, color = if (chosen) Amber else Muted, fontFamily = Figtree, fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal, fontSize = 15.sp)
      }
    }
  }
}

@Composable
private fun AskBar(onAsk: (String) -> Unit) {
  var text by remember { mutableStateOf("") }
  val focus = LocalFocusManager.current
  Field(text, { text = it }, "Or type it: rainy evening, old Kishore…", ImeAction.Send) { onAsk(text); text = ""; focus.clearFocus() }
}

@Composable
private fun Field(text: String, onText: (String) -> Unit, hint: String, action: ImeAction, secret: Boolean = false, onDone: () -> Unit) {
  BasicTextField(text, onText, singleLine = true,
    textStyle = TextStyle(color = Ink, fontFamily = Figtree, fontSize = 16.sp),
    cursorBrush = SolidColor(Amber),
    keyboardOptions = KeyboardOptions(imeAction = action),
    keyboardActions = KeyboardActions(onAny = { onDone() }),
    visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
    modifier = Modifier.fillMaxWidth().height(52.dp).clip(CircleShape).background(Ink.copy(alpha = .09f)).padding(horizontal = 20.dp),
    decorationBox = { field ->
      Box(contentAlignment = Alignment.CenterStart) {
        if (text.isEmpty()) Text(hint, color = Muted, fontFamily = Figtree, fontSize = 16.sp, maxLines = 1)
        field()
      }
    })
}

/** Held to talk, like a call to the studio. */
@Composable
private fun CallButton(phase: Phase, onCall: () -> Unit, onHangUp: () -> Unit, modifier: Modifier = Modifier) {
  val haptic = LocalHapticFeedback.current
  val start by rememberUpdatedState(onCall)
  val end by rememberUpdatedState(onHangUp)
  val listening = phase == Phase.LISTENING
  val scale by animateFloatAsState(if (listening) 1.14f else 1f, spring(.7f, 400f), label = "call")
  Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    Box(Modifier.size(84.dp).graphicsLayer { scaleX = scale; scaleY = scale }.clip(CircleShape).background(Amber)
      .semantics {
        contentDescription = if (listening) "Stop talking" else "Call the station"
        onClick { if (listening) end() else start(); true }
      }
      .pointerInput(Unit) {
        awaitEachGesture {
          awaitFirstDown()
          haptic.performHapticFeedback(HapticFeedbackType.LongPress)
          start()
          try { waitForUpOrCancellation() } finally { end() }
        }
      }, Alignment.Center) {
      Icon(Icons.Rounded.Mic, null, tint = Night, modifier = Modifier.size(34.dp))
    }
    Text(when (phase) { Phase.LISTENING -> "Let go when you're done"; Phase.THINKING -> "Finding your songs"; else -> "Hold to call in" },
      color = Muted, fontFamily = Figtree, fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp))
  }
}

@Composable
fun KeyScreen(onKey: (String) -> Unit) {
  var key by remember { mutableStateOf("") }
  Column(Modifier.fillMaxSize().background(Night).safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.Center) {
    Text("Tarang", color = Ink, fontFamily = Bricolage, fontWeight = FontWeight.SemiBold, fontSize = 40.sp)
    Text("A radio station that listens back. It runs on your own Sarvam API key, kept on this phone.",
      color = Muted, fontFamily = Figtree, fontSize = 17.sp, lineHeight = 25.sp, modifier = Modifier.padding(top = 8.dp, bottom = 28.dp))
    Field(key, { key = it }, "Sarvam API key", ImeAction.Done, secret = true) { if (key.isNotBlank()) onKey(key) }
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val scale = pressScale(pressed)
    Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(52.dp).graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (key.isBlank()) .4f else 1f }
      .clip(CircleShape).background(Amber).clickable(touch, null, enabled = key.isNotBlank()) { onKey(key) }, Alignment.Center) {
      Text("Start listening", color = Night, fontFamily = Figtree, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
    }
  }
}
