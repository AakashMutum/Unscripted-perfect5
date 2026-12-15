package com.thirai.app.counter

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.activity.viewModels
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thirai.app.R
import com.thirai.app.alarm.GuardianAlert
import com.thirai.app.auth.AuthViewModel
import com.thirai.app.auth.LoginScreen
import com.thirai.app.auth.SignOutButton
import com.thirai.app.data.Role
import com.thirai.app.guardian.GuardianHome
import com.thirai.app.data.Slot
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val vm: CounterViewModel by viewModels()
    private val auth: AuthViewModel by viewModels()
    private val ask = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {}
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT))
        if (savedInstanceState == null && android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            ask.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        openAlert(intent)
        setContent { ThiraiTheme(vm.tamil) { Root(vm, auth) } }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); openAlert(intent) }
    override fun onStart() { super.onStart(); auth.resume() }
    override fun onStop() { super.onStop(); auth.pause() }

    /** A guardian alert was tapped. Whoever signs in next lands where the alert is shown. */
    private fun openAlert(i: Intent?) { if ((i?.getLongExtra(GuardianAlert.EXTRA_PATIENT, 0L) ?: 0L) != 0L) vm.tab = Tab.ATTENTION }
}

/** The counter is behind a PIN. The dose card is a separate activity and never passes through here. */
@Composable
private fun Root(vm: CounterViewModel, auth: AuthViewModel) {
    val a = auth.account
    when {
        !auth.ready -> Box(Modifier.fillMaxSize().background(Ink.Ivory))
        a == null -> LoginScreen(auth, vm.tamil, vm::setLanguage)
        a.role == Role.GUARDIAN -> GuardianHome(a, auth, vm.tamil, vm::setLanguage)
        else -> Shell(vm, auth)
    }
}

@Composable
private fun Shell(vm: CounterViewModel, auth: AuthViewModel) {
    val open by vm.attention.collectAsStateWithLifecycle(emptyList())
    var stage by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        Scaffold(
            topBar = { TopBar(vm) { stage = true } },
            bottomBar = {
                NavigationBar(containerColor = Ink.Paper) {
                    @Composable fun item(t: Tab, en: String, ta: String, icon: @Composable () -> Unit) = NavigationBarItem(vm.tab == t, { vm.tab = t }, icon, label = { Text(tr(en, ta), maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = Ink.LeafSoft, selectedIconColor = Ink.Leaf, selectedTextColor = Ink.Leaf))
                    item(Tab.COUNTER, "Counter", "கவுண்டர்") { Icon(Icons.Default.Edit, null) }
                    item(Tab.ATTENTION, "Attention", "கவனம்") { BadgedBox({ if (open.isNotEmpty()) Badge(containerColor = Ink.Red) { Text("${open.size}") } }) { Icon(Icons.Default.Notifications, null) } }
                    item(Tab.AUDIT, "Audit", "பதிவு") { Icon(Icons.AutoMirrored.Filled.List, null) }
                    item(Tab.SETUP, "Setup", "அமைப்பு") { Icon(Icons.Default.Settings, null) }
                }
            }
        ) { pad ->
            Box(Modifier.padding(pad).fillMaxSize().background(Ink.Ivory)) {
                when (vm.tab) {
                    Tab.COUNTER -> CounterTab(vm)
                    Tab.ATTENTION -> AttentionTab(vm)
                    Tab.AUDIT -> AuditTab(vm)
                    Tab.SETUP -> SetupTab(vm) { SignedIn(auth) }
                }
                Column(Modifier.align(Alignment.TopCenter).padding(12.dp), Arrangement.spacedBy(8.dp)) {
                    vm.message?.let { m ->
                        LaunchedEffect(m) { delay(if (m.bad) 7000 else 4000); if (vm.message == m) vm.message = null }
                        Notice(tr(m.en, m.ta), if (m.bad) Tone.RED else Tone.OK, Modifier.clickable { vm.message = null })
                    }
                }
            }
        }
        vm.busy?.let {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)).clickable(enabled = false) {}, Alignment.Center) {
                Row(Modifier.clip(RoundedCornerShape(18.dp)).background(Ink.Paper).padding(22.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(28.dp), Ink.Leaf, 3.dp); Text(tr(it.en, it.ta), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        if (stage) StageSheet(vm) { stage = false }
        vm.editing?.let { id -> vm.line(id)?.let { EditLineSheet(vm, it) } }
        vm.preview?.let { StripPreview(it) { vm.preview = null } }
        vm.teaching?.let { id -> vm.line(id)?.let { TeachBackDialog(vm, it) } }
        vm.capture?.let { CaptureScreen(vm, it) }
        vm.fireCountdown?.let { Countdown(it) { vm.fireCountdown = null } }
        vm.guardianSetup?.let { GuardianPinDialog(vm, it) }
    }
}

@Composable
private fun SignedIn(auth: AuthViewModel) = Card {
    Section(tr("Signed in", "உள்நுழைந்தவர்"))
    Text(tr("${auth.account?.name.orEmpty()}, pharmacist. Signed out after 15 minutes in the background.", "${auth.account?.name.orEmpty()}, மருந்தாளர். பின்னணியில் 15 நிமிடம் இருந்தால் வெளியேறும்."), color = Ink.Muted, style = MaterialTheme.typography.bodyMedium)
    SignOutButton(auth, Modifier.fillMaxWidth())
}

@Composable
private fun TopBar(vm: CounterViewModel, onStage: () -> Unit) = Box(Modifier.fillMaxWidth().background(Ink.Leaf)) {
    // Faint pulli dots, the grid every kolam is drawn around.
    Canvas(Modifier.matchParentSize()) {
        val gap = 15.dp.toPx(); var y = gap / 2; var odd = false
        while (y < size.height) { var x = if (odd) gap else gap / 2; while (x < size.width) { drawCircle(Color.White.copy(alpha = 0.07f), 1.4.dp.toPx(), Offset(x, y)); x += gap }; y += gap; odd = !odd }
    }
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Text(tr("THIRAI", "திரை"), Modifier.weight(1f), Color.White, style = MaterialTheme.typography.headlineMedium)
        Timer(vm.draft.startedAt)
        Row(Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.14f))) {
            for ((ta, label) in listOf(false to "EN", true to "த")) Text(label, Modifier.clip(RoundedCornerShape(12.dp)).background(if (vm.tamil == ta) Ink.Ivory else Color.Transparent)
                .clickable { vm.setLanguage(ta) }.padding(horizontal = 12.dp, vertical = 9.dp), if (vm.tamil == ta) Ink.Leaf else Color.White, style = MaterialTheme.typography.labelLarge)
        }
        IconButton(onStage) { Icon(painterResource(R.drawable.ic_bolt), tr("Stage controls", "டெமோ கட்டுப்பாடுகள்"), tint = Color(0xFFFFD34D)) }
    }
}

/** Counts up against the three-minute promise. */
@Composable
private fun Timer(start: Long?) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(start) { while (start != null) { now = System.currentTimeMillis(); delay(500) } }
    val s = if (start == null) 0 else ((now - start) / 1000).coerceAtLeast(0)
    val colour = when { s >= 180 -> Color(0xFFFF8A75); s >= 120 -> Color(0xFFFFC861); else -> Color.White }
    Text("%d:%02d".format(s / 60, s % 60), Modifier.padding(horizontal = 4.dp), colour, style = TextStyle(fontFamily = Mukta, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "lnum, tnum"))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StageSheet(vm: CounterViewModel, close: () -> Unit) = ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(true), containerColor = Ink.Ivory) {
    Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding(), Arrangement.spacedBy(12.dp)) {
        Text(tr("Stage controls", "டெமோ கட்டுப்பாடுகள்"), style = MaterialTheme.typography.headlineSmall)
        Primary(tr("Load the offline demo plan", "ஆஃப்லைன் டெமோ திட்டம்"), Modifier.fillMaxWidth()) { close(); vm.loadDemo() }
        Card {
            Text(tr("Lock and fire a dose in 5 seconds", "5 வினாடியில் மருந்து வேளை"), style = MaterialTheme.typography.titleMedium)
            Text(tr("Pick a time of day, then press the power button.", "வேளையைத் தேர்ந்தெடுத்து, பவர் பட்டனை அழுத்தவும்."), color = Ink.Muted, style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Secondary(slotName(Slot.MORNING), Modifier.weight(1f)) { close(); vm.fire(Slot.MORNING) }
                Secondary(slotName(Slot.AFTERNOON), Modifier.weight(1f)) { close(); vm.fire(Slot.AFTERNOON) }
                Secondary(slotName(Slot.NIGHT), Modifier.weight(1f)) { close(); vm.fire(Slot.NIGHT) }
            }
        }
        Secondary(tr("Simulate 2 missed doses", "2 தவறிய வேளைகள்"), Modifier.fillMaxWidth()) { close(); vm.simulateMisses() }
        Secondary(tr("Simulate refill look-change", "மாத்திரை தோற்ற மாற்றம்"), Modifier.fillMaxWidth()) { close(); vm.simulateRefill() }
        Secondary(tr("Add a duplicate brand", "அதே மருந்து, வேறு பிராண்ட்"), Modifier.fillMaxWidth(), enabled = vm.draft.lines.any { it.drug != null }) { close(); vm.addDuplicate() }
    }
}

@Composable
private fun Countdown(at: Long, done: () -> Unit) {
    var left by remember(at) { mutableLongStateOf(5) }
    LaunchedEffect(at) { while (System.currentTimeMillis() < at) { left = (at - System.currentTimeMillis()) / 1000 + 1; delay(100) }; delay(1500); done() }
    Column(Modifier.fillMaxSize().background(Ink.Leaf).clickable(onClick = done).padding(36.dp), Arrangement.spacedBy(20.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Text("$left", color = Color(0xFFFFD34D), style = TextStyle(fontFamily = Mukta, fontSize = 140.sp, fontWeight = FontWeight.ExtraBold))
        Text(tr("Press the power button now", "இப்போது பவர் பட்டனை அழுத்தவும்"), color = Color.White, style = MaterialTheme.typography.headlineMedium)
    }
}
