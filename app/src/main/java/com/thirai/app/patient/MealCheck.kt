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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.thirai.app.lang.Language
import com.thirai.app.imaging.Totem
import com.thirai.app.thirai
import kotlinx.coroutines.delay

/**
 * Asked before the dose card: "have you eaten?" Two plates and a voice, no words on screen.
 * A full plate means yes, an empty plate means not yet.
 */
@Composable
fun MealCheck(totem: Totem, lang: Language, onAnswer: (MealAnswer) -> Unit) {
    val app = LocalContext.current.thirai
    var answered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        app.voice.play(app.voice.chime(totem), alarm = true)
        val q = app.voice.ateQuestionClip(lang).path
        while (!answered) { app.voice.play(q, alarm = true); delay(6000) }
    }
    fun answer(a: MealAnswer) { if (!answered) { answered = true; app.voice.stop(); onAnswer(a) } }
    val spoken = if (lang.code == "hi") "खा लिया" to "अभी नहीं" else "சாப்பிட்டேன்" to "இன்னும் இல்லை"
    Column(Modifier.fillMaxSize().background(Color.Black), Arrangement.spacedBy(48.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        RoundButton(Color(0xFF15803D), 200, spoken.first, Modifier, { answer(MealAnswer.ATE) }) { Canvas(Modifier.size(150.dp)) { plate(full = true) } }
        RoundButton(Color(0xFF5A665E), 200, spoken.second, Modifier, { answer(MealAnswer.NOT_YET) }) { Canvas(Modifier.size(150.dp)) { plate(full = false) } }
    }
}

/** A plate seen from above: rim, well, and when full a mound of rice with two small curry bowls. */
private fun DrawScope.plate(full: Boolean) {
    val r = size.minDimension / 2
    drawCircle(Color.White, r)
    drawCircle(Color(0xFFD8D2C6), r * 0.78f, style = Stroke(r * 0.04f))
    if (!full) return
    drawOval(Color(0xFFFFFBF0), Offset(center.x - r * 0.42f, center.y - r * 0.10f), Size(r * 0.84f, r * 0.56f))
    drawOval(Color(0xFFE9E1CF), Offset(center.x - r * 0.42f, center.y - r * 0.10f), Size(r * 0.84f, r * 0.56f), style = Stroke(r * 0.03f))
    for ((dx, colour) in listOf(-0.30f to Color(0xFFE08A1E), 0.30f to Color(0xFFB5401F))) {
        val c = Offset(center.x + r * dx, center.y - r * 0.34f)
        drawCircle(Color(0xFF8A8F94), r * 0.21f, c)
        drawCircle(colour, r * 0.17f, c)
    }
}
