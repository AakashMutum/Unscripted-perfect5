package com.thirai.app.patient

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.thirai.app.lang.Language
import com.thirai.app.thirai
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * After the tick: "how are you feeling?" Three faces and a voice, no words on screen.
 * No answer within [FeelingGate.WAIT_MS] closes the card; that is recorded too.
 */
@Composable
fun FeelingCheck(lang: Language, onAnswer: (Feeling?) -> Unit) {
    val app = LocalContext.current.thirai
    var answered by remember { mutableStateOf(false) }
    fun answer(f: Feeling?) { if (!answered) { answered = true; app.voice.stop(); onAnswer(f) } }
    LaunchedEffect(Unit) {
        withTimeoutOrNull(FeelingGate.WAIT_MS) {
            val q = app.voice.feelingClip(lang).path
            while (!answered) { app.voice.play(q, alarm = true); delay(6000) }
        }
        answer(null)
    }
    val spoken = when (lang.code) {
        "hi" -> listOf("ठीक हूँ", "ठीक-ठाक", "तबीयत ठीक नहीं")
        else -> listOf("நல்லா இருக்கேன்", "பரவாயில்லை", "உடம்பு சரியில்லை")
    }
    Column(Modifier.fillMaxSize().background(Color.Black), Arrangement.spacedBy(28.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        RoundButton(Color(0xFF15803D), 160, spoken[0], Modifier, { answer(Feeling.GOOD) }) { Canvas(Modifier.size(120.dp)) { face(Feeling.GOOD) } }
        RoundButton(Color(0xFFB7791F), 160, spoken[1], Modifier, { answer(Feeling.OKAY) }) { Canvas(Modifier.size(120.dp)) { face(Feeling.OKAY) } }
        RoundButton(Color(0xFFB42318), 160, spoken[2], Modifier, { answer(Feeling.UNWELL) }) { Canvas(Modifier.size(120.dp)) { face(Feeling.UNWELL) } }
    }
}

/** A plain face: two eyes and a mouth that smiles, stays flat, or turns down. */
private fun DrawScope.face(f: Feeling) {
    val r = size.minDimension / 2
    val ink = Color.White
    drawCircle(ink, r * 0.94f, style = Stroke(r * 0.08f))
    drawCircle(ink, r * 0.10f, Offset(center.x - r * 0.34f, center.y - r * 0.22f))
    drawCircle(ink, r * 0.10f, Offset(center.x + r * 0.34f, center.y - r * 0.22f))
    val mouth = Stroke(r * 0.10f, cap = StrokeCap.Round)
    when (f) {
        Feeling.GOOD -> drawArc(ink, 20f, 140f, false, Offset(center.x - r * 0.48f, center.y - r * 0.20f), Size(r * 0.96f, r * 0.70f), style = mouth)
        Feeling.OKAY -> drawLine(ink, Offset(center.x - r * 0.40f, center.y + r * 0.36f), Offset(center.x + r * 0.40f, center.y + r * 0.36f), r * 0.10f, StrokeCap.Round)
        Feeling.UNWELL -> drawArc(ink, 200f, 140f, false, Offset(center.x - r * 0.48f, center.y + r * 0.30f), Size(r * 0.96f, r * 0.70f), style = mouth)
    }
}
