package com.thirai.app.counter

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.thirai.app.R
import com.thirai.app.safety.PlanLine
import com.thirai.app.thirai
import com.thirai.app.voice.VoiceNote
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Record, play or remove the pharmacist's own short note for one medicine. */
@Composable
internal fun VoiceNoteRow(vm: CounterViewModel, l: PlanLine) {
    val context = LocalContext.current
    val voice = context.thirai.voice
    val scope = rememberCoroutineScope()
    val note = remember { VoiceNote(context) }
    var recording by remember { mutableStateOf(false) }
    var seconds by remember { mutableIntStateOf(0) }
    var problem by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { note.stop() } }

    fun finish() { recording = false; note.stop()?.let { (path, s) -> vm.setVoiceNote(l.id, path, s) } }
    fun begin() { voice.stop(); problem = false; seconds = 0; recording = note.start { scope.launch { finish() } }; problem = !recording }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) begin() else problem = true }
    LaunchedEffect(recording) { while (recording) { delay(1000); seconds++ } }

    when {
        recording -> Primary(tr("Stop recording (${VoiceNote.MAX_MS / 1000 - seconds} s left)", "பதிவை நிறுத்து (${VoiceNote.MAX_MS / 1000 - seconds} வி மீதம்)"), Modifier, painterResource(R.drawable.ic_mic), colour = Ink.Red) { finish() }
        l.voiceNote.isBlank() -> Secondary(tr("Record a note in your voice", "உங்கள் குரலில் குறிப்பு பதிவு செய்"), Modifier, painterResource(R.drawable.ic_mic)) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) begin() else mic.launch(Manifest.permission.RECORD_AUDIO)
        }
        else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Secondary(tr("Play your note", "உங்கள் குறிப்பைக் கேள்"), Modifier.weight(1f), painterResource(R.drawable.ic_speaker)) { scope.launch { voice.play(l.voiceNote, alarm = false) } }
            Secondary(tr("Remove", "நீக்கு"), Modifier.weight(1f), rememberVectorPainter(Icons.Default.Delete)) { voice.stop(); vm.setVoiceNote(l.id, "", 0) }
        }
    }
    if (problem) Text(tr("The microphone could not be used.", "மைக்கைப் பயன்படுத்த முடியவில்லை."), color = Ink.AmberDeep, style = MaterialTheme.typography.bodySmall)
    if (l.voiceNote.isNotBlank() && !recording) Text(tr("Plays after the picture's sentence, every time.", "படத்தின் வாக்கியத்துக்குப் பிறகு ஒவ்வொரு முறையும் ஒலிக்கும்."), color = Ink.Muted, style = MaterialTheme.typography.bodySmall)
}
