package com.thirai.app.guardian

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.thirai.app.alarm.Refill
import com.thirai.app.alarm.Schedule
import com.thirai.app.auth.AuthViewModel
import com.thirai.app.auth.Header
import com.thirai.app.auth.SignOutButton
import com.thirai.app.counter.BadgeIcon
import com.thirai.app.counter.Card
import com.thirai.app.counter.FileImage
import com.thirai.app.counter.Ink
import com.thirai.app.counter.PhoneChecklist
import com.thirai.app.counter.Secondary
import com.thirai.app.counter.Section
import com.thirai.app.counter.StripPreview
import com.thirai.app.counter.Tag
import com.thirai.app.counter.Tone
import com.thirai.app.counter.Week
import com.thirai.app.counter.slotName
import com.thirai.app.counter.tr
import com.thirai.app.data.Account
import com.thirai.app.data.Actor
import com.thirai.app.data.Issue
import com.thirai.app.data.LogStatus
import com.thirai.app.thirai
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

/** Read-only view of one patient. Guardians can resolve alerts and ready the phone, but never change medicines. */
class GuardianViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application.thirai
    private val db = app.repo.db
    fun patient(pid: Long) = db.patients().watchOne(pid)
    fun doses(pid: Long) = db.doses().watchActiveFor(pid)
    val logs = db.logs().watchSince(System.currentTimeMillis() - 8 * 86_400_000L)
    fun attention(pid: Long) = db.attention().watchOpenFor(pid)
    fun resolve(id: Long, pid: Long) = viewModelScope.launch {
        // Only this guardian's own patient, even if an id were tampered with.
        if (db.attention().get(id)?.patientId != pid) return@launch
        db.attention().resolve(id, System.currentTimeMillis())
        app.repo.audit(Actor.GUARDIAN, "ATTENTION_RESOLVED", "id" to id, "patient" to pid)
    }
}

@Composable
fun GuardianHome(account: Account, auth: AuthViewModel, lang: String, setLanguage: (String) -> Unit) = Column(Modifier.fillMaxSize().background(Ink.Ivory)) {
    val vm: GuardianViewModel = viewModel()
    val pid = account.patientId ?: 0L
    val patient by remember(pid) { vm.patient(pid) }.collectAsStateWithLifecycle(null)
    val doses by remember(pid) { vm.doses(pid) }.collectAsStateWithLifecycle(emptyList())
    val open by remember(pid) { vm.attention(pid) }.collectAsStateWithLifecycle(emptyList())
    val allLogs by vm.logs.collectAsStateWithLifecycle(emptyList())
    val logs = allLogs.filter { it.patientId == pid }
    var preview by remember { mutableStateOf<String?>(null) }
    Header(tr("THIRAI", "திரை"), lang, setLanguage)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(16.dp)) {
        Text(patient?.name ?: tr("Patient", "நோயாளி"), style = MaterialTheme.typography.headlineMedium)
        Text(tr("Signed in as ${account.name}, guardian. Only the pharmacist can change medicines or doses.", "${account.name}, பாதுகாவலர். மருந்து, அளவை மருந்தாளர் மட்டுமே மாற்ற முடியும்."), color = Ink.Muted, style = MaterialTheme.typography.bodyMedium)

        open.forEach { a ->
            Card(edge = if (a.issue == Issue.SOS || a.issue == Issue.MISSED_TWICE) Ink.Red else Ink.Amber) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text(when (a.issue) { Issue.MISSED_TWICE -> tr("Missed twice in a row", "தொடர்ந்து இரண்டு முறை தவறியது"); Issue.SOS -> tr("Pressed the help button", "உதவி பட்டன் அழுத்தப்பட்டது"); Issue.TEACH_BACK -> tr("Did not understand a picture", "படம் புரியவில்லை"); Issue.REFILL_GUARD -> tr("Tablet looks different", "மாத்திரை தோற்றம் மாறியது"); Issue.ATE_FIRST -> tr("Ate before a before-food tablet", "சாப்பாட்டுக்கு முன் மாத்திரைக்கு முன்பே சாப்பிட்டார்"); Issue.REFILL_DUE -> tr("Medicine running out", "மருந்து தீரப்போகிறது"); Issue.FEELING_UNWELL -> tr("Said they are not feeling well", "உடல்நலம் சரியில்லை என்றார்") }, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Tag(a.detail, if (a.issue == Issue.SOS || a.issue == Issue.MISSED_TWICE) Tone.RED else Tone.AMBER)
                }
                Secondary(tr("I have checked on them", "நான் பார்த்துக்கொண்டேன்"), Modifier.fillMaxWidth()) { vm.resolve(a.id, pid) }
            }
        }

        Card {
            Section(tr("Today", "இன்று"))
            val zone = ZoneId.systemDefault(); val today = LocalDate.now(zone); val now = System.currentTimeMillis()
            val start = today.atStartOfDay(zone).toInstant().toEpochMilli(); val end = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            if (doses.isEmpty()) Text(tr("No active plan.", "செயலில் உள்ள திட்டம் இல்லை."), color = Ink.Muted)
            doses.sortedBy { it.slot }.forEach { d ->
                Schedule.occurrences(d.slot, d.freq, d.weekday, d.startAt, d.durationDays, start, end - 1, zone).forEach { t ->
                    val l = logs.firstOrNull { it.doseId == d.id && it.scheduledAt == t }
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                        BadgeIcon(d.badge, 28.dp)
                        Text("${slotName(d.slot)} · ${d.drugName}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        when {
                            l?.status == LogStatus.TAKEN -> Tag(tr("Taken", "எடுத்தது"), Tone.OK)
                            l?.status == LogStatus.MISSED -> Tag(tr("Missed", "தவறியது"), Tone.RED)
                            t <= now -> Tag(tr("Due now", "இப்போது"), Tone.AMBER)
                            else -> Tag(tr("Later", "பின்னர்"), Tone.PLAIN)
                        }
                    }
                }
            }
        }

        if (doses.isNotEmpty()) Card {
            Section(tr("Tablets left", "மீதமுள்ள மாத்திரை"))
            val zone = ZoneId.systemDefault(); val now = System.currentTimeMillis()
            doses.sortedBy { Refill.daysLeft(it.startAt, it.durationDays, now, zone) }.forEach { d ->
                val left = Refill.daysLeft(d.startAt, d.durationDays, now, zone)
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    BadgeIcon(d.badge, 28.dp)
                    Text(d.drugName, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Tag(if (left <= 0) tr("Runs out today", "இன்று தீர்ந்துவிடும்") else tr("$left days left", "$left நாள் மீதம்"),
                        if (Refill.dueSoon(d.startAt, d.durationDays, now, zone)) Tone.AMBER else Tone.PLAIN)
                }
            }
        }

        patient?.let { p -> if (doses.isNotEmpty()) Week(p, doses, logs) }

        if (doses.isNotEmpty()) Card {
            Section(tr("What the patient sees", "நோயாளி பார்ப்பது"))
            Text(tr("The same pictures appear on the lock screen at each dose. Tap one to see it large.", "ஒவ்வொரு வேளையிலும் இதே படங்கள் பூட்டுத் திரையில் தோன்றும்."), color = Ink.Muted, style = MaterialTheme.typography.bodyMedium)
            doses.sortedBy { it.slot }.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                    row.forEach { d ->
                        Box(Modifier.weight(1f).height(200.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFF1EDE5)).clickable(enabled = d.strip.isNotBlank()) { preview = d.strip }) {
                            if (d.strip.isNotBlank()) FileImage(d.strip, Modifier.fillMaxSize(), ContentScale.Crop)
                        }
                    }
                    if (row.size == 1) Box(Modifier.weight(1f))
                }
            }
        }

        PhoneChecklist()
        SignOutButton(auth, Modifier.fillMaxWidth())
    }
    preview?.let { StripPreview(it) { preview = null } }
}
