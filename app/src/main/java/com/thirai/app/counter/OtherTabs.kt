package com.thirai.app.counter

import com.thirai.app.auth.Issuer
import com.thirai.app.data.Account
import androidx.compose.runtime.produceState
import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thirai.app.alarm.Refill
import com.thirai.app.data.Dose
import com.thirai.app.data.DoseLog
import com.thirai.app.data.Issue
import com.thirai.app.data.LogStatus
import com.thirai.app.data.Patient
import com.thirai.app.imaging.Totem
import com.thirai.app.thirai
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

// ---- Attention ---------------------------------------------------------------------------------------------------

@Composable
fun AttentionTab(vm: CounterViewModel) {
    val open by vm.attention.collectAsStateWithLifecycle(emptyList())
    val patients by vm.patients.collectAsStateWithLifecycle(emptyList())
    val doses by vm.doses.collectAsStateWithLifecycle(emptyList())
    val logs by vm.logs.collectAsStateWithLifecycle(emptyList())
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(16.dp)) {
        Text(tr("Needs attention", "கவனம் தேவை"), style = MaterialTheme.typography.headlineMedium)
        if (open.isEmpty()) Card { Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.Check, null, tint = Ink.Green); Text(tr("Nobody needs a call today.", "இன்று யாரையும் அழைக்கத் தேவையில்லை."), style = MaterialTheme.typography.titleMedium) } }
        open.firstOrNull { it.issue == Issue.MISSED_TWICE }?.let { a ->
            val phone = patients.firstOrNull { it.id == a.patientId }?.familyPhone.orEmpty()
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ink.Red).padding(16.dp), Arrangement.spacedBy(10.dp)) {
                Text(tr("Family nudge: ${a.patientName} has missed ${a.detail} twice in a row", "குடும்பத்துக்கு நினைவூட்டல்: ${a.patientName}, ${a.detail} இரண்டு முறை தவறியது"), color = Color.White, style = MaterialTheme.typography.titleMedium)
                if (phone.isNotBlank()) Secondary2(tr("Call the family", "குடும்பத்தை அழை")) { runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))) } }
                else Text(tr("No family number saved for this patient.", "குடும்ப எண் சேமிக்கப்படவில்லை."), color = Color.White, style = MaterialTheme.typography.bodyMedium)
            }
        }
        open.forEach { a ->
            Card(edge = if (a.issue == Issue.SOS || a.issue == Issue.MISSED_TWICE) Ink.Red else Ink.Amber) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text(a.patientName, style = MaterialTheme.typography.titleMedium)
                    Tag(when (a.issue) { Issue.MISSED_TWICE -> tr("2 missed", "2 தவறியது"); Issue.SOS -> tr("Asked for help", "உதவி கேட்டார்"); Issue.TEACH_BACK -> tr("Not understood", "புரியவில்லை"); Issue.REFILL_GUARD -> tr("New look", "புதிய தோற்றம்"); Issue.ATE_FIRST -> tr("Ate before a before-food tablet", "சாப்பாட்டுக்கு முன் மாத்திரைக்கு முன்பே சாப்பிட்டார்"); Issue.REFILL_DUE -> tr("Refill due", "மருந்து தீரப்போகிறது"); Issue.FEELING_UNWELL -> tr("Not feeling well", "உடல்நலம் சரியில்லை") },
                        if (a.issue == Issue.SOS || a.issue == Issue.MISSED_TWICE) Tone.RED else Tone.AMBER)
                }
                Text("${a.detail} · ${stamp(a.createdAt)}" + if (a.simulated) " · " + tr("simulated", "மாதிரி") else "", color = Ink.Muted, style = MaterialTheme.typography.bodyMedium)
                if (a.issue == Issue.REFILL_DUE && !a.simulated) doses.firstOrNull { it.patientId == a.patientId && it.drugName == a.detail }?.let { d ->
                    val left = Refill.daysLeft(d.startAt, d.durationDays, System.currentTimeMillis(), ZoneId.systemDefault())
                    Text(if (left <= 0) tr("Runs out today", "இன்று தீர்ந்துவிடும்") else tr("Refill in $left days", "$left நாளில் தீரும்"), color = Ink.AmberDeep, style = MaterialTheme.typography.titleSmall)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (a.issue != Issue.SOS && a.patientId != 0L) Secondary(tr("Open plan", "திட்டத்தைத் திற"), Modifier.weight(1f)) { vm.openRefill(a.patientId) }
                    Secondary(tr("Mark handled", "முடிந்தது"), Modifier.weight(1f)) { vm.resolve(a.id) }
                }
            }
        }
        val active = patients.filter { p -> doses.any { it.patientId == p.id } }
        if (active.isNotEmpty()) Text(tr("Last 7 days", "கடந்த 7 நாட்கள்"), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.headlineSmall)
        active.forEach { p -> Week(p, doses.filter { it.patientId == p.id }, logs) { vm.openRefill(p.id) } }
    }
}

@Composable
private fun Secondary2(text: String, onClick: () -> Unit) = Row(Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    Icon(Icons.Default.Call, null, Modifier.size(18.dp), Ink.RedDeep); Text(text, color = Ink.RedDeep, style = MaterialTheme.typography.labelLarge)
}

private fun stamp(t: Long) = DateTimeFormatter.ofPattern("d MMM, HH:mm").format(Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()))

@Composable
internal fun Week(p: Patient, doses: List<Dose>, logs: List<DoseLog>, onRefill: (() -> Unit)? = null) = Card {
    val zone = ZoneId.systemDefault(); val today = LocalDate.now(zone)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        TotemIcon(Totem.of(p.totem), 36.dp); Text(p.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        if (onRefill != null) Secondary(tr("Refill visit", "மறு வாங்கல்")) { onRefill() }
    }
    // Which pharmacy sent this plan, so a patient who visits several can be told apart.
    val issuedBy = doses.firstOrNull { it.issuedBy != 0L }?.issuedBy
    val db = LocalContext.current.thirai.repo.db
    val issuer by produceState<Account?>(null, issuedBy) { value = issuedBy?.let { db.accounts().get(it) } }
    issuer?.let { a -> Text(tr("Plan from ${Issuer.label(a.name, a.pharmacy, a.area)}", "திட்டம் வழங்கியவர்: ${Issuer.label(a.name, a.pharmacy, a.area)}"), color = Ink.Muted, style = MaterialTheme.typography.bodyMedium) }
    val days = (6L downTo 0L).map { today.minusDays(it) }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(5.dp)) {
        Box(Modifier.width(30.dp))
        days.forEach { d -> Text(dayName(d.dayOfWeek.value).take(if (LocalLang.current == "en") 1 else 2), Modifier.weight(1f), Ink.Muted, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall) }
    }
    doses.sortedBy { it.slot }.forEach { d ->
        val mine = logs.filter { it.doseId == d.id }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
            BadgeIcon(d.badge, 30.dp)
            days.forEach { day ->
                val l = mine.filter { Instant.ofEpochMilli(it.scheduledAt).atZone(zone).toLocalDate() == day }.minByOrNull { it.status.ordinal.let { o -> if (o == LogStatus.MISSED.ordinal) -1 else o } }
                Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(7.dp)).background(when (l?.status) { LogStatus.TAKEN -> Ink.Green; LogStatus.MISSED -> Ink.Red; LogStatus.PENDING -> Ink.Amber; null -> Color(0xFFEDE8DE) }), Alignment.Center) {
                    when (l?.status) { LogStatus.TAKEN -> Icon(Icons.Default.Check, tr("Taken", "எடுத்தது"), Modifier.size(16.dp), Color.White); LogStatus.MISSED -> Icon(Icons.Default.Close, tr("Missed", "தவறியது"), Modifier.size(16.dp), Color.White); else -> Unit }
                }
            }
        }
    }
    if (logs.any { l -> l.simulated && doses.any { it.id == l.doseId } }) Text(tr("Includes simulated doses from the stage controls.", "மாதிரி வேளைகளும் உள்ளன."), color = Ink.Muted, style = MaterialTheme.typography.bodySmall)
}

// ---- Audit -------------------------------------------------------------------------------------------------------

@Composable
fun AuditTab(vm: CounterViewModel) {
    val rows by vm.audit.collectAsStateWithLifecycle(emptyList())
    var openId by remember { mutableStateOf<Long?>(null) }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Audit log", "தணிக்கைப் பதிவு"), Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
                Secondary(tr("Export JSON", "JSON ஏற்றுமதி"), icon = rememberVectorPainter(Icons.Default.Share), enabled = rows.isNotEmpty()) { vm.exportAudit() }
            }
        }
        if (rows.isEmpty()) item { Text(tr("Every AI and pharmacist action will be listed here.", "AI மற்றும் மருந்தாளர் செயல்கள் இங்கே பட்டியலிடப்படும்."), color = Ink.Muted) }
        items(rows, key = { it.id }) { r ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { openId = if (openId == r.id) null else r.id }.background(if (openId == r.id) Ink.Paper else Color.Transparent).padding(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(DateTimeFormatter.ofPattern("HH:mm:ss").format(Instant.ofEpochMilli(r.at).atZone(ZoneId.systemDefault())), color = Ink.Muted, style = MaterialTheme.typography.labelMedium)
                    Text(r.action.replace('_', ' ').lowercase().replaceFirstChar(Char::uppercase), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    Text(if (r.actor == com.thirai.app.data.Actor.AI) "AI" else r.actor.name.lowercase().replaceFirstChar(Char::uppercase), color = Ink.Muted, style = MaterialTheme.typography.labelMedium)
                }
                if (openId == r.id) Text(JSONObject(r.json).toString(2), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

// ---- Setup -------------------------------------------------------------------------------------------------------

private data class Need(val en: String, val ta: String, val why: String, val whyTa: String, val ok: Boolean, val fix: () -> Unit)

@SuppressLint("InlinedApi")
@Composable
fun SetupTab(vm: CounterViewModel, top: @Composable () -> Unit = {}) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(16.dp)) {
        Text(tr("Set up this phone", "இந்த போனை அமைக்கவும்"), style = MaterialTheme.typography.headlineMedium)
        top()
        PhoneChecklist()
        SetupRest(vm, context)
    }
}

/** The permissions the dose card needs. Shared with the guardian, who often gets the phone ready at home. */
@SuppressLint("InlinedApi")
@Composable
fun PhoneChecklist() {
    val context = LocalContext.current
    var pass by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { pass++ }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { pass++ }
    fun granted(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
    fun open(action: String, pkg: Boolean = true) {
        runCatching { context.startActivity(Intent(action).apply { if (pkg) data = Uri.parse("package:${context.packageName}") }) }
            .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))) } }
    }
    val needs = remember(pass) {
        buildList {
            val nm = context.getSystemService(NotificationManager::class.java)
            add(Need("Notifications", "அறிவிப்புகள்", "Carries the dose card to the locked screen", "பூட்டிய திரையில் அட்டையைக் காட்ட", nm.areNotificationsEnabled()) {
                if (Build.VERSION.SDK_INT >= 33) ask.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                else context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            })
            if (Build.VERSION.SDK_INT >= 34) add(Need("Full-screen dose card", "முழுத் திரை அட்டை", "Lets the card open over the lock", "பூட்டின் மேல் அட்டை திறக்க", nm.canUseFullScreenIntent()) { open(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT) })
            if (Build.VERSION.SDK_INT >= 31) add(Need("Exact alarms", "துல்லிய அலாரம்", "Rings at the dose time, not around it", "சரியான நேரத்தில் ஒலிக்க", context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()) { open(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM) })
            add(Need("No battery limits", "பேட்டரி கட்டுப்பாடு இல்லை", "Choose All apps, THIRAI, Don't optimise", "எல்லா செயலிகள், THIRAI, கட்டுப்பாடு வேண்டாம்", context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)) { open(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS, false) })
            add(Need("Camera", "கேமரா", "Prescription, tablets and bag", "சீட்டு, மாத்திரை, பை", granted(Manifest.permission.CAMERA)) { ask.launch(arrayOf(Manifest.permission.CAMERA)) })
            add(Need("Microphone", "மைக்", "Teach-back answers", "நோயாளியின் பதில்", granted(Manifest.permission.RECORD_AUDIO)) { ask.launch(arrayOf(Manifest.permission.RECORD_AUDIO)) })
            add(Need("Phone calls", "தொலைபேசி அழைப்பு", "The red button calls you directly", "சிவப்பு பட்டன் நேரடியாக உங்களை அழைக்க", granted(Manifest.permission.CALL_PHONE)) { ask.launch(arrayOf(Manifest.permission.CALL_PHONE)) })
            add(Need("Text the guardian", "பாதுகாவலருக்குக் குறுஞ்செய்தி", "An SMS reaches the guardian's number even on a basic phone", "சாதாரண போனிலும் பாதுகாவலருக்குக் குறுஞ்செய்தி வரும்", granted(Manifest.permission.SEND_SMS)) { ask.launch(arrayOf(Manifest.permission.SEND_SMS)) })
        }
    }
    Card {
            val missing = needs.count { !it.ok }
            Section(if (missing == 0) tr("This phone is ready", "போன் தயார்") else tr("$missing still needed", "இன்னும் $missing தேவை"))
            needs.forEach { n ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(tr(n.en, n.ta), style = MaterialTheme.typography.titleSmall); Text(tr(n.why, n.whyTa), color = Ink.Muted, style = MaterialTheme.typography.bodySmall) }
                    if (n.ok) Icon(Icons.Default.Check, tr("Allowed", "அனுமதி உள்ளது"), tint = Ink.Green) else Secondary(tr("Allow", "அனுமதி")) { n.fix() }
                }
            }
        }
}

@Composable
private fun SetupRest(vm: CounterViewModel, context: android.content.Context) {
        Card {
            Section(tr("Small lock-screen clock", "சிறிய பூட்டுத் திரைக் கடிகாரம்"))
            Text(tr("The big clock covers the dose picture. On Pixel: Display, Lock screen, turn off Dynamic clock.", "பெரிய கடிகாரம் படத்தை மறைக்கும். Pixel: Display, Lock screen, Dynamic clock-ஐ அணைக்கவும்."), color = Ink.Muted, style = MaterialTheme.typography.bodyMedium)
            Secondary(tr("Open display settings", "திரை அமைப்புகளைத் திற"), Modifier.fillMaxWidth()) {
                runCatching { context.startActivity(Intent("android.settings.LOCK_SCREEN_SETTINGS")) }.onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS)) } }
            }
        }
        Card {
            Section(tr("Help button", "உதவி பட்டன்"))
            var phone by remember { mutableStateOf(context.thirai.prefs.pharmacistPhone) }
            OutlinedTextField(phone, { phone = it; context.thirai.prefs.pharmacistPhone = it }, Modifier.fillMaxWidth(), label = { Text(tr("Pharmacist's phone number", "மருந்தாளர் தொலைபேசி எண்")) }, singleLine = true, shape = RoundedCornerShape(14.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
            if (phone.isBlank()) Text(tr("Without a number, the red button only adds the patient to Attention.", "எண் இல்லாவிட்டால், சிவப்பு பட்டன் கவனப் பட்டியலில் மட்டும் சேர்க்கும்."), color = Ink.AmberDeep, style = MaterialTheme.typography.bodySmall)
        }
        Card {
            val doses by vm.doses.collectAsStateWithLifecycle(emptyList())
            var sure by remember { mutableStateOf(false) }
            Section(tr("Doses on this phone", "இந்த போனில் உள்ள மருந்துகள்"))
            if (doses.isEmpty()) Text(tr("No dose alarms are set.", "மருந்து அலாரம் எதுவும் இல்லை."), color = Ink.Muted, style = MaterialTheme.typography.bodySmall)
            else {
                val people = doses.distinctBy { it.patientId }.size
                Text(tr("Medicines: ${doses.size}. Patients: $people.", "மருந்துகள்: ${doses.size}. நோயாளிகள்: $people."), style = MaterialTheme.typography.bodyMedium)
                if (!sure) Secondary(tr("Stop all doses", "எல்லா மருந்து நேரங்களையும் நிறுத்து"), Modifier.fillMaxWidth()) { sure = true }
                else {
                    Text(tr("This stops every patient's alarms on this phone and cannot be undone. To start again, send the plan again. The audit log is kept.", "இந்த போனில் எல்லா நோயாளிகளின் அலாரமும் நிற்கும். இதைத் திரும்பப் பெற முடியாது. மீண்டும் தொடங்க, திட்டத்தை மீண்டும் அனுப்பவும். பதிவுகள் அப்படியே இருக்கும்."), color = Ink.RedDeep, style = MaterialTheme.typography.bodySmall)
                    Primary(tr("Yes, stop all", "ஆம், எல்லாம் நிறுத்து"), Modifier.fillMaxWidth(), colour = Ink.RedDeep) { sure = false; vm.stopAllDoses() }
                    Secondary(tr("Keep them", "வேண்டாம்"), Modifier.fillMaxWidth()) { sure = false }
                }
            }
        }
        Card {
            Section(tr("Photos and voice", "படங்கள் மற்றும் குரல்"))
            Text(if (vm.hasGemini) tr("Prescription, bag and scene photos are sent to Google's Gemini to be read.", "சீட்டு, பை, காட்சிப் படங்கள் படிப்பதற்காக Google Gemini-க்கு அனுப்பப்படும்.")
                else tr("Photos stay on this phone. Medicines are entered by hand.", "படங்கள் இந்த போனிலேயே இருக்கும். மருந்துகளைக் கையால் சேர்க்கவும்."), color = Ink.Muted, style = MaterialTheme.typography.bodySmall)
            Secondary(tr("Download the phone's Tamil and Hindi voices", "போனின் தமிழ், இந்திக் குரல்களைப் பதிவிறக்கு"), Modifier.fillMaxWidth()) { runCatching { context.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)) } }
        }
        Text(tr("THIRAI is a prototype. The drug list must be reviewed by a registered pharmacist before real use. While a dose is due it replaces this phone's lock-screen wallpaper.", "THIRAI ஒரு முன்மாதிரி. உண்மையான பயன்பாட்டுக்கு முன் மருந்துப் பட்டியலைப் பதிவுபெற்ற மருந்தாளர் சரிபார்க்க வேண்டும்."), color = Ink.Muted, style = MaterialTheme.typography.bodySmall)
}
