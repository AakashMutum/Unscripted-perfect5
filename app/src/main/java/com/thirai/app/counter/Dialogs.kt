package com.thirai.app.counter

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.thirai.app.lang.Languages
import com.thirai.app.R
import com.thirai.app.data.Badge
import com.thirai.app.data.Freq
import com.thirai.app.data.Meal
import com.thirai.app.data.Slot
import com.thirai.app.data.TeachBack
import com.thirai.app.safety.DrugStatus
import com.thirai.app.safety.DualRead
import com.thirai.app.safety.Field
import com.thirai.app.safety.Flag
import com.thirai.app.safety.PlanLine
import com.thirai.app.thirai
import com.thirai.app.voice.Grade
import kotlinx.coroutines.launch

/** Every field on one sheet. Saving it confirms them all, so one look clears all flags on a line. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditLineSheet(vm: CounterViewModel, start: PlanLine) {
    var l by remember(start.id) { mutableStateOf(start) }
    var query by remember(start.id) { mutableStateOf(if (start.drug == null) start.rxText else "") }
    var choosing by remember(start.id) { mutableStateOf(start.drug == null) }
    var slots by remember(start.id) { mutableStateOf(setOfNotNull(start.slot)) }
    val taken = vm.otherTimes(l)
    val chosen = slots - taken
    var days by remember(start.id) { mutableStateOf(start.days?.toString().orEmpty()) }

    @Composable fun label(f: Field, text: String) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleSmall)
        start.flags[f]?.let { Tag(tr(it.en, it.ta), if (it.flag == Flag.RED) Tone.RED else Tone.AMBER) }
    }
    @Composable fun <T> choices(values: List<T>, now: T?, name: @Composable (T) -> String, pick: (T) -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        values.forEach { v ->
            val on = v == now
            Text(name(v), Modifier.clip(RoundedCornerShape(12.dp)).background(if (on) Ink.Leaf else Color(0xFFEDE8DE)).clickable { pick(v) }.padding(horizontal = 16.dp, vertical = 12.dp), if (on) Color.White else Ink.Text, style = MaterialTheme.typography.labelLarge)
        }
    }

    ModalBottomSheet({ vm.editing = null }, sheetState = rememberModalBottomSheetState(true), containerColor = Ink.Ivory) {
        Column(Modifier.weight(1f, false).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(l.drug?.name ?: tr("Which medicine?", "எந்த மருந்து?"), style = MaterialTheme.typography.headlineSmall)
                    if (l.rxText.isNotBlank()) Text(tr("Written: ${l.rxText}", "சீட்டில்: ${l.rxText}"), color = Ink.Muted)
                }
                if (!choosing) Secondary(tr("Change", "மாற்று")) { choosing = true }
            }
            if (choosing) {
                label(Field.DRUG, tr("Search the drug list", "மருந்துப் பட்டியலில் தேடு"))
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(14.dp))
                val found = vm.catalog.search(query).take(30)
                Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                    found.forEach { d ->
                        Row(Modifier.fillMaxWidth().clickable { l = l.copy(drug = d, rxText = l.rxText.ifBlank { d.name }, batchChecked = false); choosing = false }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) { Text(d.name, style = MaterialTheme.typography.titleSmall); Text(d.aliases.drop(1).take(4).joinToString(), color = Ink.Muted, style = MaterialTheme.typography.bodySmall) }
                            if (d.status == DrugStatus.BANNED) Tag(tr("Banned", "தடை"), Tone.RED)
                            if (d.status == DrugStatus.NSQ) Tag(tr("Alert", "எச்சரிக்கை"), Tone.AMBER)
                        }
                    }
                }
                if (query.trim().length >= 3 && vm.catalog.match(query)?.exact != true) Secondary(tr("Not listed? Add “${query.trim()}”", "பட்டியலில் இல்லையா? “${query.trim()}” சேர்"), Modifier.fillMaxWidth()) {
                    val d = vm.catalog.unlisted(query); l = l.copy(drug = d, rxText = l.rxText.ifBlank { d.name }, batchChecked = false); choosing = false
                }
            } else start.flags[Field.DRUG]?.let { Tag(tr(it.en, it.ta), if (it.flag == Flag.RED) Tone.RED else Tone.AMBER) }
            label(Field.COUNT, tr("Tablets each time", "ஒரு வேளைக்கு"))
            choices(DualRead.VALID_COUNTS, l.count, { countName(it) }) { l = l.copy(count = it) }
            label(Field.SLOT, tr("Time of day", "வேளை"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (Slot.entries - taken).forEach { s ->
                    val on = s in chosen
                    Text((if (on) "✓ " else "") + slotName(s), Modifier.clip(RoundedCornerShape(12.dp)).background(if (on) Ink.Leaf else Color(0xFFEDE8DE)).toggleable(on, role = Role.Checkbox) { slots = if (on) slots - s else slots + s }.padding(horizontal = 16.dp, vertical = 12.dp), if (on) Color.White else Ink.Text, style = MaterialTheme.typography.labelLarge)
                }
            }
            val already = taken.sorted().map { slotName(it) }.joinToString()
            Text(if (taken.isEmpty()) tr("Choose every time it is taken.", "எடுக்க வேண்டிய எல்லா வேளையையும் தேர்ந்தெடுக்கவும்.") else tr("Already added for: $already", "ஏற்கனவே உள்ளது: $already"), color = Ink.Muted, style = MaterialTheme.typography.bodySmall)
            label(Field.MEAL, tr("Food", "சாப்பாடு"))
            choices(Meal.entries, l.meal, { mealName(it) }) { l = l.copy(meal = it) }
            label(Field.FREQ, tr("How often", "எவ்வளவு அடிக்கடி"))
            choices(Freq.entries, l.freq, { if (it == Freq.DAILY) tr("Daily", "தினமும்") else tr("Once a week", "வாரம் ஒருமுறை") }) { l = l.copy(freq = it) }
            if (l.freq == Freq.WEEKLY) choices((1..7).toList(), l.weekday, { dayName(it) }) { l = l.copy(weekday = it) }
            label(Field.DAYS, tr("For how many days", "எத்தனை நாட்களுக்கு"))
            OutlinedTextField(days, { v -> days = v.filter(Char::isDigit).take(3); l = l.copy(days = days.toIntOrNull()?.takeIf { it in 1..365 }) }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(14.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).navigationBarsPadding(), Arrangement.spacedBy(10.dp)) {
            Secondary(tr("Remove", "நீக்கு"), icon = rememberVectorPainter(Icons.Default.Delete)) { vm.removeLine(l.id) }
            Primary(tr("Confirm this line", "உறுதிசெய்"), Modifier.weight(1f), enabled = l.copy(slot = chosen.minOrNull()).complete) { vm.saveLine(l, chosen) }
        }
    }
}

@Composable
fun StripPreview(path: String, close: () -> Unit) {
    BackHandler(onBack = close)
    val label = tr("Close", "மூடு")
    Box(Modifier.fillMaxSize().background(Color.Black).clickable(onClick = close).semantics { contentDescription = label }) { FileImage(path, Modifier.fillMaxSize()) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TeachBackDialog(vm: CounterViewModel, line: PlanLine) {
    val context = LocalContext.current
    val voice = context.thirai.voice
    val scope = rememberCoroutineScope()
    var tries by remember(line.id) { mutableIntStateOf(0) }
    var heard by remember(line.id) { mutableStateOf("") }
    var grade by remember(line.id) { mutableStateOf<Grade?>(null) }
    var listening by remember(line.id) { mutableStateOf(false) }
    var micProblem by remember(line.id) { mutableStateOf<Message?>(null) }
    var finished by remember(line.id) { mutableStateOf(false) }
    val recogniser = remember { if (SpeechRecognizer.isRecognitionAvailable(context)) SpeechRecognizer.createSpeechRecognizer(context) else null }
    DisposableEffect(Unit) { onDispose { recogniser?.destroy(); voice.stop() } }

    val lang = vm.patientLanguage
    suspend fun ask() = voice.play(voice.questionClip(lang).path, alarm = false)
    fun answer(text: String) {
        if (finished) return
        heard = text; listening = false
        scope.launch {
            val g = vm.grade(line, text)
            grade = g; tries++
            if (g == Grade.CORRECT) { finished = true; vm.teachBackDone(line.sceneType, TeachBack.PASSED) }
            else if (tries >= 2) { finished = true; vm.teachBackDone(line.sceneType, TeachBack.VOICE_LED) }
            else { voice.play(voice.doseClip(line.meal!!, line.count!!, lang).path, alarm = false); ask() }
        }
    }
    fun listen() {
        voice.stop(); micProblem = null; heard = ""
        if (recogniser == null) { micProblem = Message("This phone has no speech recognition. Use an answer below.", "இந்த போனில் பேச்சு அறிதல் இல்லை. கீழே உள்ள பதிலைப் பயன்படுத்தவும்."); return }
        recogniser.setRecognitionListener(object : RecognitionListener {
            override fun onResults(b: Bundle) { val t = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty(); listening = false; if (t.isBlank()) micProblem = Message("Nothing was heard. Try again.", "எதுவும் கேட்கவில்லை. மீண்டும் முயலவும்.") else answer(t) }
            override fun onPartialResults(b: Bundle) { b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { if (it.isNotBlank()) heard = it } }
            override fun onError(code: Int) {
                listening = false
                micProblem = when (code) {
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER -> Message("Speech recognition needs internet here. Use an answer below.", "பேச்சு அறிதலுக்கு இணையம் தேவை. கீழே உள்ள பதிலைப் பயன்படுத்தவும்.")
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> Message("Nothing was heard clearly. This does not count as a try.", "தெளிவாகக் கேட்கவில்லை. இது முயற்சியாகக் கணக்கிடப்படாது.")
                    else -> Message("The microphone could not be used. Try again, or use an answer below.", "மைக்கைப் பயன்படுத்த முடியவில்லை. மீண்டும் முயலவும்.")
                }
            }
            override fun onReadyForSpeech(p: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(v: Float) = Unit
            override fun onBufferReceived(b: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onEvent(t: Int, p: Bundle?) = Unit
        })
        listening = true
        recogniser.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang.speechLocale).putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true))
    }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) listen() else micProblem = Message("The microphone is not allowed. Use an answer below.", "மைக் அனுமதி இல்லை. கீழே உள்ள பதிலைப் பயன்படுத்தவும்.") }

    LaunchedEffect(line.id) { ask() }
    BackHandler { vm.teaching = null }

    Column(Modifier.fillMaxSize().background(Ink.Leaf).clickable(enabled = false) {}.statusBarsPadding().background(Ink.Ivory).navigationBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Show the patient", "நோயாளியிடம் காட்டவும்"), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
            IconButton({ vm.teaching = null }) { Icon(Icons.Default.Close, tr("Close", "மூடு")) }
        }
        Box(Modifier.fillMaxWidth().aspectRatio(1.05f).clip(RoundedCornerShape(20.dp)).background(Color.Black)) { FileImage(line.strip, Modifier.fillMaxSize(), ContentScale.Crop, androidx.compose.ui.BiasAlignment(0f, -0.13f)) }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Secondary(tr("Ask again", "மீண்டும் கேள்"), Modifier.weight(1f), painterResource(R.drawable.ic_speaker), enabled = !finished) { scope.launch { ask() } }
            val label = tr("Listen", "கேட்க")
            Box(Modifier.size(76.dp).clip(CircleShape).background(if (listening) Ink.Red else Ink.Leaf).clickable(enabled = !finished) {
                if (listening) { recogniser?.stopListening(); listening = false }
                else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) listen() else mic.launch(Manifest.permission.RECORD_AUDIO)
            }.semantics { contentDescription = label }, Alignment.Center) { Icon(painterResource(R.drawable.ic_mic), null, Modifier.size(36.dp), Color.White) }
        }
        if (listening || heard.isNotBlank()) Text(if (heard.isBlank()) tr("Listening…", "கேட்கிறது…") else "“$heard”", style = MaterialTheme.typography.titleLarge)
        micProblem?.let { Notice(tr(it.en, it.ta), Tone.AMBER) }
        grade?.let { g ->
            Notice(tr(g.en, g.ta) + when {
                g == Grade.CORRECT -> ""
                tries >= 2 -> tr(". This picture is now voice-led: the line repeats until the tick, and you will see it in Attention.", ". இனி இந்தப் படத்துக்குக் குரல் திரும்பத் திரும்ப ஒலிக்கும்.")
                else -> tr(". Playing the line. One more try.", ". குரல் ஒலிக்கிறது. இன்னொரு முயற்சி.")
            }, if (g == Grade.CORRECT) Tone.OK else if (tries >= 2) Tone.RED else Tone.AMBER)
        }
        if (finished) Primary(if (vm.nextScene() != null) tr("Next picture", "அடுத்த படம்") else tr("Finish", "முடி"), Modifier.fillMaxWidth()) { vm.teaching = vm.nextScene()?.id }
        else {
            Text(tr("Noisy hall? Tap an answer instead", "சத்தமாக உள்ளதா? ஒரு பதிலைத் தொடவும்"), color = Ink.Muted, style = MaterialTheme.typography.bodyMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                sampleAnswers(line, vm.draft.lines.map { it.badge }.toSet(), lang.code).forEach { t ->
                    Text(t, Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xFFEDE8DE)).clickable { answer(t) }.padding(horizontal = 14.dp, vertical = 11.dp), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Box(Modifier.height(8.dp))
    }
}

/**
 * Things patients really say, right and wrong, in the patient's language. They go through the same grader as live speech.
 * A language without its own answers here shows the Tamil ones.
 */
fun sampleAnswers(l: PlanLine, used: Set<Badge>, lang: String = Languages.TAMIL): List<String> {
    val c = l.count ?: 1f; val m = l.meal ?: Meal.AFTER_FOOD
    val other = if (m == Meal.BEFORE_FOOD) Meal.AFTER_FOOD else Meal.BEFORE_FOOD
    val wrongCount = if (c == 1f) 2f else 1f
    val violet = Badge.VIOLET_HEXAGON !in used
    if (lang == "hi") {
        fun hn(c: Float) = when (c) { 0.5f -> "आधी गोली"; 1.5f -> "डेढ़ गोली"; 2f -> "दो गोली"; else -> "एक गोली" }
        fun hsay(c: Float, m: Meal) = if (m == Meal.BEFORE_FOOD) "पहले ${hn(c)} लूंगा, फिर खाना खाऊंगा" else "खाना खाने के बाद ${hn(c)} लूंगा"
        return listOf(hsay(c, m), hsay(c, other), hsay(wrongCount, m), "${if (violet) "बैंगनी" else "दूसरी"} गोली लूंगा", "पता नहीं")
    }
    fun n(c: Float) = when (c) { 0.5f -> "பாதி மாத்திரை"; 1.5f -> "ஒரு மாத்திரையும் பாதியும்"; 2f -> "ரெண்டு மாத்திரை"; else -> "ஒரு மாத்திரை" }
    fun say(c: Float, m: Meal) = if (m == Meal.BEFORE_FOOD) "${n(c)} போட்டுட்டு, அப்புறம் சாப்பிடுவேன்" else "சாப்பிட்டு, அப்புறம் ${n(c)} போடுவேன்"
    val colour = if (violet) "கத்திரிப்பூ கலர்" else "வேற"
    return listOf(say(c, m), say(c, other), say(wrongCount, m), "$colour மாத்திரை போடுவேன்", "தெரியல")
}
