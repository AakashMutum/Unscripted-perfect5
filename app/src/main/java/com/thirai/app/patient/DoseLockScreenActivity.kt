package com.thirai.app.patient

import android.Manifest
import android.app.KeyguardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.thirai.app.auth.HelpCall
import com.thirai.app.alarm.Escalation
import com.thirai.app.lang.Languages
import com.thirai.app.R
import com.thirai.app.alarm.DueDose
import com.thirai.app.data.Actor
import com.thirai.app.data.Issue
import com.thirai.app.data.Meal
import com.thirai.app.data.TeachBack
import com.thirai.app.imaging.ImageCompositor
import com.thirai.app.imaging.Layout
import com.thirai.app.imaging.Totem
import com.thirai.app.thirai
import com.thirai.app.voice.VoiceLines
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max

/**
 * The only thing the patient ever sees. It opens over the locked screen and carries no letter and no numeral:
 * the picture, the glow, the voice, the buzz and three buttons say everything.
 */
class DoseLockScreenActivity : ComponentActivity() {
    private var queue by mutableStateOf<List<DueDose>>(emptyList())
    private var opened by mutableIntStateOf(0)
    /** Doses whose "have you eaten?" has been answered. Only these show the dose card. */
    private var confirmed by mutableStateOf<Set<Long>>(emptySet())
    private var startVolume: Int? = null
    /** The last dose ticked, while its "how are you feeling?" is on screen. */
    private var feelingAfter by mutableStateOf<DueDose?>(null)
    private var feelingAsked = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            // Only the status bar, which shows numerals. Hiding the navigation bar too makes Android cover the card with its own written tip.
            hide(WindowInsetsCompat.Type.statusBars())
        }
        startVolume = runCatching { getSystemService(AudioManager::class.java).getStreamVolume(AudioManager.STREAM_ALARM) }.getOrNull()
        escalate(0)
        setContent {
            val first = queue.firstOrNull()
            val after = feelingAfter
            if (after != null) FeelingCheck(Languages.get(after.patient.language)) { feeling(after, it) }
            else if (first != null && first.log.id !in confirmed) androidx.compose.runtime.key(first.log.id) { MealCheck(Totem.of(first.patient.totem), Languages.get(first.patient.language)) { meal(first, it) } }
            else if (first != null) DoseCard(first, queue, opened, onRound = ::escalate, onTaken = { taken(first) }, onSos = { sos(first) })
            else Box(Modifier.fillMaxSize().background(Color.Black))
        }
        reload()
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); thirai.scheduler.dismissBanner(); opened++; reload() }

    /** Once the card itself is up, the banner that carried it would only cover the picture. */
    override fun onResume() { super.onResume(); thirai.scheduler.dismissBanner() }

    override fun onStop() { super.onStop(); thirai.voice.stop() }

    /** The card leaves the alarm volume as it found it. */
    override fun onDestroy() {
        startVolume?.let { v -> runCatching { getSystemService(AudioManager::class.java).setStreamVolume(AudioManager.STREAM_ALARM, v, 0) } }
        super.onDestroy()
    }

    private fun updateQueue(q: List<DueDose>) { queue = q; confirmed = confirmed intersect q.map { it.log.id }.toSet() }

    private fun reload() = lifecycleScope.launch {
        updateQueue(thirai.scheduler.due())
        if (queue.isEmpty() && feelingAfter == null) finishAndRemoveTask()
    }

    private fun taken(d: DueDose) {
        buzz(longArrayOf(0, 60, 70, 180), intArrayOf(0, 160, 0, 255))
        lifecycleScope.launch {
            withContext(Dispatchers.Default) { thirai.scheduler.taken(d) }
            delay(1100)
            updateQueue(thirai.scheduler.due())
            // Once everything due is taken, ask how they feel, once per card.
            if (queue.isEmpty() && !feelingAsked) { feelingAsked = true; feelingAfter = d }
            else if (queue.isEmpty()) finishAndRemoveTask()
        }
    }

    private fun feeling(d: DueDose, answer: Feeling?) {
        thirai.scope.launch {
            thirai.repo.audit(Actor.PATIENT, "FEELING", "patient" to d.patient.id, "dose" to d.dose.drugName, "answer" to (answer?.name ?: "NO_ANSWER"), "simulated" to d.log.simulated)
            if (FeelingGate.tellsGuardian(answer)) thirai.repo.raise(d.patient, Issue.FEELING_UNWELL, d.dose.drugName, d.log.simulated)
        }
        feelingAfter = null
        if (queue.isEmpty()) finishAndRemoveTask()
    }

    /** The answer to "have you eaten?" opens the card, waits for the meal, or opens the card and tells the guardian. */
    private fun meal(d: DueDose, answer: MealAnswer) {
        val outcome = MealGate.outcome(d.dose.meal, answer)
        if (outcome == MealOutcome.SNOOZE) {
            thirai.scope.launch { thirai.repo.audit(Actor.PATIENT, "MEAL_NOT_YET", "patient" to d.patient.id, "dose" to d.dose.drugName, "simulated" to d.log.simulated) }
            // The 15-minute repeat brings the card back; the 2-hour missed window still applies.
            thirai.scheduler.dismissBanner()
            finishAndRemoveTask()
            return
        }
        confirmed = confirmed + queue.filter { it.dose.meal == d.dose.meal }.map { it.log.id }
        thirai.scope.launch {
            thirai.repo.audit(Actor.PATIENT, "MEAL_CONFIRMED", "patient" to d.patient.id, "dose" to d.dose.drugName, "answer" to answer.name, "simulated" to d.log.simulated)
            if (outcome == MealOutcome.SHOW_CARD_AND_FLAG) thirai.repo.raise(d.patient, Issue.ATE_FIRST, d.dose.drugName, d.log.simulated)
        }
    }

    private fun sos(d: DueDose) {
        buzz(longArrayOf(0, 250, 120, 250), intArrayOf(0, 255, 0, 255))
        thirai.scope.launch { thirai.repo.raise(d.patient, Issue.SOS, d.dose.drugName, d.log.simulated) }
        // The pharmacist who issued this plan first, then the number saved at the counter.
        lifecycleScope.launch {
            val issuer = d.dose.issuedBy.takeIf { it != 0L }?.let { thirai.repo.db.accounts().get(it) }
            HelpCall.number(issuer?.phone, thirai.prefs.pharmacistPhone)?.let(::call)
        }
    }

    private fun call(phone: String) {
        val direct = ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        val call = Intent(if (direct) Intent.ACTION_CALL else Intent.ACTION_DIAL, Uri.parse("tel:$phone"))
        runCatching {
            startActivity(call)
            if (!direct) getSystemService(KeyguardManager::class.java).requestDismissKeyguard(this, null)
        }
    }

    private fun buzz(timings: LongArray, strength: IntArray) {
        val v = if (Build.VERSION.SDK_INT >= 31) getSystemService(VibratorManager::class.java).defaultVibrator
        else @Suppress("DEPRECATION") (getSystemService(VIBRATOR_SERVICE) as Vibrator)
        v.vibrate(VibrationEffect.createWaveform(timings, strength, -1))
    }

    /** A dose nobody hears is a missed dose: each unanswered round lifts the alarm stream a step and buzzes longer. */
    private fun escalate(round: Int) {
        val level = Escalation.level(round)
        runCatching {
            val am = getSystemService(AudioManager::class.java)
            val top = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            am.setStreamVolume(AudioManager.STREAM_ALARM, Escalation.volumeIndex(level, am.getStreamVolume(AudioManager.STREAM_ALARM), top), 0)
        }
        if (round > 0) runCatching { buzz(longArrayOf(0, level.vibrateMs), intArrayOf(0, 255)) }
    }
}

@Composable
private fun DoseCard(d: DueDose, queue: List<DueDose>, opened: Int, onRound: (Int) -> Unit, onTaken: () -> Unit, onSos: () -> Unit) {
    val app = androidx.compose.ui.platform.LocalContext.current.thirai
    val scope = rememberCoroutineScope()
    var strip by remember(d.dose.strip) { mutableStateOf<Bitmap?>(null) }
    var part by remember(d.log.id) { mutableStateOf<VoiceLines.Part?>(null) }
    var flipped by remember { mutableStateOf(false) }
    var ticked by remember(d.log.id) { mutableStateOf(false) }
    var talking by remember(d.log.id) { mutableStateOf(false) }
    val totem = Totem.of(d.patient.totem)

    suspend fun speak() {
        talking = true
        app.voice.play(d.dose.voiceClip, alarm = true) { part = VoiceLines.partAt(d.dose.meal, it) }
        part = null
        // The pharmacist's own words, when they recorded any, come after the fixed sentence.
        if (d.dose.voiceNote.isNotBlank() && java.io.File(d.dose.voiceNote).exists()) app.voice.play(d.dose.voiceNote, alarm = true)
        talking = false
    }
    LaunchedEffect(d.dose.strip) { strip = withContext(Dispatchers.IO) { app.repo.loadBitmap(d.dose.strip) } }
    LaunchedEffect(d.log.id, opened) {
        app.voice.play(app.voice.chime(totem), alarm = true)
        speak()
        // Unanswered, the card rings again every round, louder each time. A patient who struggled at the counter
        // also hears the line again and again in between, until the tick.
        var round = 0
        var lastRing = System.currentTimeMillis()
        var lastLine = lastRing
        while (!ticked) {
            delay(1000)
            if (ticked || talking) continue
            val now = System.currentTimeMillis()
            if (now - lastRing >= Escalation.ROUND_MS) {
                round++; onRound(round)
                app.voice.play(app.voice.chime(totem), alarm = true)
                if (!ticked) speak()
                lastRing = System.currentTimeMillis(); lastLine = lastRing
            } else if (d.dose.teachBack == TeachBack.VOICE_LED && now - lastLine >= 5000) {
                speak(); lastLine = System.currentTimeMillis()
            }
        }
    }

    val turn by animateFloatAsState(if (flipped) 180f else 0f, tween(520), label = "flip")
    Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) {
        // Hidden judge view: three fingers down at once.
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var most = 1
            do {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                most = max(most, e.changes.count { it.pressed })
                if (most >= 3) e.changes.forEach { it.consume() }
            } while (e.changes.any { it.pressed })
            if (most >= 3) flipped = !flipped
        }
    }.graphicsLayer { rotationY = turn; cameraDistance = 14 * density }) {
        if (turn < 90f) Front(strip, d, queue, totem, part, talking, ticked,
            onSpeak = { if (!talking) scope.launch { speak() } },
            onTaken = { if (!ticked) { ticked = true; app.voice.stop(); onTaken() } }, onSos = onSos)
        else XRay(d, Modifier.graphicsLayer { rotationY = 180f })
    }
}

@Composable
private fun Front(
    strip: Bitmap?, d: DueDose, queue: List<DueDose>, totem: Totem, part: VoiceLines.Part?, talking: Boolean, ticked: Boolean,
    onSpeak: () -> Unit, onTaken: () -> Unit, onSos: () -> Unit
) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val pulse = rememberInfiniteTransition(label = "pulse")
    val beat by pulse.animateFloat(0f, 1f, infiniteRepeatable(tween(850), RepeatMode.Reverse), label = "beat")
    val density = androidx.compose.ui.platform.LocalDensity.current
    val w = with(density) { maxWidth.toPx() }; val h = with(density) { maxHeight.toPx() }
    // One mapping from strip space to screen space, so the glow always lands on the panel it names.
    val k = max(w / Layout.W, h / Layout.H)
    val ox = (w - Layout.W * k) / 2; val oy = (h - Layout.H * k) / 2
    val image = remember(strip) { strip?.asImageBitmap() }
    Canvas(Modifier.fillMaxSize().semantics { contentDescription = VoiceLines.dose(d.dose.meal, d.dose.doseCount, Languages.get(d.patient.language)) }) {
        if (image != null) drawImage(image, dstOffset = IntOffset(ox.toInt(), oy.toInt()), dstSize = IntSize((Layout.W * k).toInt(), (Layout.H * k).toInt()))
        val pill = Layout.pillPanel(d.dose.meal); val meal = Layout.mealPanel(d.dose.meal)
        if (part != null) {
            val lit = when (part) { VoiceLines.Part.PILL -> pill; VoiceLines.Part.ARROW -> Layout.ARROW; VoiceLines.Part.MEAL -> meal }
            for (r in listOf(pill, meal)) if (r !== lit)
                drawRoundRect(Color.Black.copy(alpha = 0.42f), Offset(ox + r.left * k, oy + r.top * k), Size(r.width() * k, r.height() * k), CornerRadius(46f * k))
            for (i in 5 downTo 0) {
                val g = (8f + i * 9f + beat * 8f) * k
                drawRoundRect(Color(0xFFFFD34D).copy(alpha = if (i == 0) 1f else 0.10f + 0.03f * (5 - i)), Offset(ox + lit.left * k - g / 2, oy + lit.top * k - g / 2),
                    Size(lit.width() * k + g, lit.height() * k + g), CornerRadius(52f * k), style = Stroke(if (i == 0) 12f * k else g))
            }
        }
    }
    // How many tablets are waiting, told with their stickers. The one on screen is full size.
    if (queue.size > 1) Row(Modifier.align(Alignment.TopCenter).padding(top = maxHeight * 0.195f), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        queue.forEachIndexed { i, q ->
            Canvas(Modifier.size(if (i == 0) 52.dp else 34.dp)) {
                drawIntoCanvas { ImageCompositor.badge(it.nativeCanvas, q.dose.badge, size.width / 2, size.height / 2, size.width * 0.44f) }
            }
        }
    }
    Column(Modifier.align(Alignment.BottomCenter).padding(bottom = maxHeight * 0.075f), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(26.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Color(0xFFF36A21), 122, "கேளுங்க", Modifier.scale(1f + 0.07f * (if (talking) beat else beat * 0.45f)), onSpeak) {
                Icon(painterResource(R.drawable.ic_speaker), null, Modifier.size(70.dp), Color.White)
            }
            val pop = remember(d.log.id) { Animatable(1f) }
            LaunchedEffect(ticked) { if (ticked) { pop.animateTo(1.28f, tween(140)); pop.animateTo(1f, spring(0.4f)) } }
            RoundButton(Color(0xFF15803D), 148, "எடுத்துட்டேன்", Modifier.scale(pop.value), onTaken) { Check(Modifier.size(84.dp)) }
        }
        Spacer(Modifier.height(22.dp))
        RoundButton(Color(0xFFC81E1E), 78, "உதவி", Modifier, onSos) {
            Canvas(Modifier.size(40.dp)) { phone() }
        }
    }
    val veil by animateFloatAsState(if (ticked) 1f else 0f, tween(260), label = "veil")
    if (veil > 0f) Box(Modifier.fillMaxSize().background(Color(0xFF15803D).copy(alpha = 0.93f * veil)), Alignment.Center) {
        Check(Modifier.size(260.dp).scale(0.6f + 0.4f * veil))
    }
}

@Composable
internal fun RoundButton(colour: Color, size: Int, spoken: String, modifier: Modifier, onClick: () -> Unit, content: @Composable () -> Unit) =
    Box(modifier.size(size.dp).shadow(16.dp, CircleShape).clip(CircleShape).background(Color.White).padding(5.dp).clip(CircleShape).background(colour)
        .clickable(remember { MutableInteractionSource() }, androidx.compose.material3.ripple(color = Color.White), onClick = onClick)
        .semantics { contentDescription = spoken }, Alignment.Center) { content() }

@Composable
private fun Check(modifier: Modifier) = Canvas(modifier) {
    val p = Path().apply { moveTo(size.width * 0.14f, size.height * 0.54f); lineTo(size.width * 0.40f, size.height * 0.78f); lineTo(size.width * 0.86f, size.height * 0.24f) }
    drawPath(p, Color.White, style = Stroke(size.width * 0.15f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.phone() {
    val s = size.width / 24f
    val p = androidx.compose.ui.graphics.vector.PathParser()
        .parsePathString("M6.62,10.79c1.44,2.83 3.76,5.14 6.59,6.59l2.2,-2.2c0.27,-0.27 0.67,-0.36 1.02,-0.24 1.12,0.37 2.33,0.57 3.57,0.57 0.55,0 1,0.45 1,1L21,20c0,0.55 -0.45,1 -1,1 -9.39,0 -17,-7.61 -17,-17 0,-0.55 0.45,-1 1,-1h3.5c0.55,0 1,0.45 1,1 0,1.25 0.2,2.45 0.57,3.57 0.11,0.35 0.03,0.74 -0.25,1.02l-2.2,2.2z").toPath()
    p.transform(androidx.compose.ui.graphics.Matrix().apply { scale(s, s) })
    drawPath(p, Color.White)
}

/** The back of the card, for judges and the pharmacist. The only text on the patient side, reached by a hidden gesture. */
@Composable
private fun XRay(d: DueDose, modifier: Modifier) {
    val lag = remember(d.log.id) { System.currentTimeMillis() - d.log.scheduledAt }
    Column(modifier.fillMaxSize().background(Color(0xFF0D2419)).verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 56.dp), Arrangement.spacedBy(18.dp)) {
        Text("X-Ray", color = Color(0xFFFFD34D), fontSize = 34.sp, fontWeight = FontWeight.Bold)
        Fact("Medicine", "${d.dose.drugName}\nSalt: ${d.dose.genericSalt}\nWritten as: ${d.dose.rxText.ifBlank { "added by hand" }}")
        Fact("Signed plan", "${d.dose.doseCount} tablet · ${d.dose.slot} · ${d.dose.meal} · ${d.dose.freq} · ${d.dose.durationDays} days\nSticker: ${d.dose.badge.en}")
        Fact("Blind Mirror Check", (if (d.dose.mirrorReport.isBlank()) "Match on every field" else d.dose.mirrorReport) + "\nReader: ${d.dose.mirrorEngine}")
        Fact("Teach-back", if (d.dose.teachBack == TeachBack.VOICE_LED) "Not passed. The voice repeats until the tick." else "Passed at the counter")
        Fact("Voice line", VoiceLines.dose(d.dose.meal, d.dose.doseCount, Languages.get(d.patient.language)) + "\n${Languages.get(d.patient.language).englishName}. Fixed sentence, not written by a model" + if (d.dose.voiceNote.isNotBlank()) "\nThen the pharmacist's own recorded note" else "")
        Fact("Alarm", "Card opened ${lag} ms after the dose time" + if (d.log.simulated) "\nStage trigger" else "")
        Text("Tap with three fingers to turn back", color = Color(0xFFB9D2C3), fontSize = 15.sp)
    }
}

@Composable
private fun Fact(label: String, value: String) = Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF16382A)).padding(18.dp)) {
    Text(label, color = Color(0xFF9CC7AE), fontSize = 14.sp)
    Text(value, color = Color.White, fontSize = 18.sp, lineHeight = 26.sp, fontFamily = FontFamily.Default)
}
