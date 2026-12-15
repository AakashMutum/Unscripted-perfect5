package com.thirai.app.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thirai.app.R
import com.thirai.app.counter.Card
import com.thirai.app.counter.Ink
import com.thirai.app.counter.Notice
import com.thirai.app.counter.Primary
import com.thirai.app.counter.Secondary
import com.thirai.app.counter.Tone
import com.thirai.app.counter.tr
import com.thirai.app.data.Account
import com.thirai.app.data.Role
import com.thirai.app.lang.Languages
import kotlinx.coroutines.delay

/** Green bar with the name and the language switch, shared by the login screen and the guardian home. */
@Composable
fun Header(title: String, lang: String, setLanguage: (String) -> Unit, trailing: @Composable RowScope.() -> Unit = {}) =
    Row(Modifier.fillMaxWidth().background(Ink.Leaf).statusBarsPadding().padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), Color.White, style = MaterialTheme.typography.headlineMedium)
        LanguageSwitch(lang, setLanguage)
        trailing()
    }

/** EN, then one button per file in assets/lang. A new language file adds its button here by itself. */
@Composable
fun LanguageSwitch(lang: String, setLanguage: (String) -> Unit) = Row(Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.14f))) {
    for ((code, label) in listOf("en" to "EN") + Languages.all().map { it.code to it.label }) Text(label, Modifier.clip(RoundedCornerShape(12.dp)).background(if (lang == code) Ink.Ivory else Color.Transparent)
        .clickable { setLanguage(code) }.padding(horizontal = 12.dp, vertical = 9.dp), if (lang == code) Ink.Leaf else Color.White, style = MaterialTheme.typography.labelLarge)
}

@Composable
fun LoginScreen(auth: AuthViewModel, lang: String, setLanguage: (String) -> Unit) = Column(Modifier.fillMaxSize().background(Ink.Ivory)) {
    val all by auth.accounts.collectAsStateWithLifecycle(null)
    var role by remember { mutableStateOf<Role?>(null) }
    var who by remember { mutableStateOf<Account?>(null) }
    Header(tr("THIRAI", "திரை"), lang, setLanguage)
    val list = all ?: return@Column
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
        val chosen = who
        val mine = list.filter { it.role == role }
        // First launch: no pharmacist yet. The phone still asks who is using it before any setup.
        val firstTime = list.none { it.role == Role.PHARMACIST }
        when {
            firstTime && role == Role.PHARMACIST -> { Back { role = null }; FirstPharmacist(auth) }
            firstTime && role == Role.GUARDIAN -> {
                Back { role = null }
                Text(tr("Guardian", "பாதுகாவலர்"), style = MaterialTheme.typography.headlineSmall)
                Card(Modifier.widthIn(max = 520.dp)) {
                    Text(tr("The pharmacist sets you up. When they send the patient's plan, they hand you the phone to choose your own PIN.", "மருந்தாளர் உங்களைச் சேர்ப்பார். நோயாளியின் திட்டத்தை அனுப்பும்போது, உங்கள் PIN-ஐத் தேர்ந்தெடுக்க போனை உங்களிடம் தருவார்."), style = MaterialTheme.typography.bodyLarge)
                }
            }
            chosen != null -> PinEntry(auth, chosen) { who = null; if (mine.size <= 1) role = null }
            role != null -> {
                Back { role = null }
                Text(tr("Who is signing in?", "யார் உள்நுழைகிறார்?"), style = MaterialTheme.typography.headlineSmall)
                mine.forEach { a -> Choice(a.name, guardianOf(a), rememberVectorPainter(Icons.Default.Person)) { who = a } }
                if (mine.size == 1) LaunchedEffect(Unit) { who = mine.single() }
            }
            else -> {
                if (firstTime) Text(tr("Welcome. THIRAI turns a prescription into pictures and voice the patient can follow.", "வணக்கம். THIRAI மருந்துச் சீட்டை நோயாளி பின்பற்றக்கூடிய படங்களாகவும் குரலாகவும் மாற்றுகிறது."),
                    textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
                Text(tr("Who is using the phone?", "போனை யார் பயன்படுத்துகிறார்?"), style = MaterialTheme.typography.headlineSmall)
                Choice(tr("Pharmacist", "மருந்தாளர்"), if (firstTime) tr("First time here: set up the pharmacist account", "முதல் முறை: மருந்தாளர் கணக்கை அமைக்கவும்")
                    else tr("Prescriptions, checks and sending the plan", "சீட்டு, சரிபார்ப்பு, திட்டம் அனுப்புதல்"), painterResource(R.drawable.ic_dose)) { role = Role.PHARMACIST }
                val guardians = list.any { it.role == Role.GUARDIAN }
                Choice(tr("Guardian", "பாதுகாவலர்"), if (guardians) tr("See the plan, the week and any alerts", "திட்டம், வாரம், எச்சரிக்கைகளைப் பார்க்க")
                    else tr("No guardian yet. The pharmacist adds one when sending a plan.", "இன்னும் பாதுகாவலர் இல்லை. திட்டம் அனுப்பும்போது மருந்தாளர் சேர்ப்பார்."),
                    rememberVectorPainter(Icons.Default.Person), enabled = guardians || firstTime) { role = Role.GUARDIAN }
                Text(tr("The patient never signs in. The dose picture opens by itself at each dose.", "நோயாளி உள்நுழைய வேண்டாம். ஒவ்வொரு வேளையிலும் படம் தானாகத் திறக்கும்."),
                    color = Ink.Muted, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun guardianOf(a: Account) = if (a.role == Role.GUARDIAN) tr("Guardian", "பாதுகாவலர்") else tr("Pharmacist", "மருந்தாளர்")

@Composable
private fun Back(onClick: () -> Unit) = Row(Modifier.fillMaxWidth()) {
    IconButton(onClick) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Back", "பின்"), tint = Ink.Leaf) }
}

@Composable
private fun Choice(title: String, detail: String, icon: Painter, enabled: Boolean = true, onClick: () -> Unit) =
    Card(Modifier.widthIn(max = 520.dp).clip(RoundedCornerShape(18.dp)).clickable(enabled = enabled, onClick = onClick), edge = if (enabled) Ink.Leaf.copy(alpha = 0.45f) else Ink.Line) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(64.dp).clip(CircleShape).background(if (enabled) Ink.LeafSoft else Color(0xFFF1EDE5)), Alignment.Center) { Icon(icon, null, Modifier.size(34.dp), if (enabled) Ink.Leaf else Ink.Muted) }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.headlineSmall, color = if (enabled) Ink.Text else Ink.Muted)
                Text(detail, color = Ink.Muted, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }

@Composable
private fun FirstPharmacist(auth: AuthViewModel) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var pinStep by remember { mutableStateOf(false) }
    Text(tr("Set up the first pharmacist", "முதல் மருந்தாளரை அமைக்கவும்"), style = MaterialTheme.typography.headlineSmall)
    if (!pinStep) Card(Modifier.widthIn(max = 520.dp)) {
        Text(tr("This phone has no accounts yet. The pharmacist's PIN protects the counter, the audit log and the stage controls.", "இந்த போனில் கணக்குகள் இல்லை. மருந்தாளரின் PIN கவுண்டர், பதிவு, டெமோ கட்டுப்பாடுகளைப் பாதுகாக்கும்."), color = Ink.Muted, style = MaterialTheme.typography.bodyMedium)
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text(tr("Your name", "உங்கள் பெயர்")) }, singleLine = true, shape = RoundedCornerShape(14.dp))
        OutlinedTextField(phone, { phone = it }, Modifier.fillMaxWidth(), label = { Text(tr("Phone (optional)", "தொலைபேசி (விருப்பம்)")) }, singleLine = true, shape = RoundedCornerShape(14.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
        Primary(tr("Next: choose a PIN", "அடுத்து: PIN தேர்வு"), Modifier.fillMaxWidth(), enabled = name.isNotBlank()) { pinStep = true }
    } else {
        Back { pinStep = false }
        NewPin(tr("Choose a PIN for ${name.trim()}", "${name.trim()}: PIN தேர்ந்தெடுக்கவும்"), auth.working) { auth.createFirstPharmacist(name, phone, it) }
    }
}

@Composable
private fun PinEntry(auth: AuthViewModel, who: Account, back: () -> Unit) {
    var error by remember { mutableStateOf<String?>(null) }
    var wrongLeft by remember { mutableStateOf<Int?>(null) }
    var lockedUntil by remember { mutableLongStateOf(System.currentTimeMillis() + auth.lockWaitMs()) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lockedUntil) { while (System.currentTimeMillis() < lockedUntil) { now = System.currentTimeMillis(); delay(250) }; now = System.currentTimeMillis() }
    val wait = ((lockedUntil - now + 999) / 1000).coerceAtLeast(0)
    Back(back)
    Text(who.name, style = MaterialTheme.typography.headlineSmall)
    if (wait > 0) Notice(tr("Too many wrong PINs. Try again in $wait s.", "தவறான PIN பல முறை. $wait வினாடியில் மீண்டும் முயலவும்."), Tone.RED)
    else wrongLeft?.let { Notice(tr("Wrong PIN. $it tries left before a 30 second wait.", "தவறான PIN. 30 வினாடி காத்திருப்புக்கு முன் $it முயற்சி."), Tone.AMBER) }
    error?.let { Notice(it, Tone.RED) }
    PinPad(tr("Enter your PIN", "உங்கள் PIN"), enabled = wait == 0L && !auth.working) { pin ->
        auth.signIn(who, pin) { r ->
            when (r) {
                is SignIn.Ok -> Unit
                is SignIn.Wrong -> wrongLeft = r.triesLeft
                is SignIn.Locked -> { wrongLeft = null; lockedUntil = System.currentTimeMillis() + r.waitMs }
            }
        }
    }
}

/** Enter a new PIN twice. Used for the first pharmacist and for the guardian at Send. */
@Composable
fun NewPin(title: String, busy: Boolean = false, onPin: (String) -> Unit) {
    var first by remember { mutableStateOf<String?>(null) }
    var mismatch by remember { mutableStateOf(false) }
    Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
    if (mismatch) Notice(tr("The two PINs were different. Start again.", "இரண்டு PIN-உம் வேறு. மீண்டும் தொடங்கவும்."), Tone.AMBER)
    androidx.compose.runtime.key(first) {
        PinPad(if (first == null) tr("${Pin.MIN} to ${Pin.MAX} digits", "${Pin.MIN} முதல் ${Pin.MAX} இலக்கம்") else tr("Enter it again", "மீண்டும் உள்ளிடவும்"), enabled = !busy) { pin ->
            val f = first
            when {
                f == null -> { first = pin; mismatch = false }
                f == pin -> onPin(pin)
                else -> { first = null; mismatch = true }
            }
        }
    }
}

/** Large keys and dots, no keyboard. The digits are never shown. */
@Composable
fun PinPad(hint: String, enabled: Boolean = true, onDone: (String) -> Unit) = Column(Modifier.widthIn(max = 360.dp).fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
    var pin by remember { mutableStateOf("") }
    Text(hint, color = Ink.Muted, style = MaterialTheme.typography.bodyMedium)
    val label = tr("${pin.length} digits entered", "${pin.length} இலக்கம் உள்ளிடப்பட்டது")
    Row(Modifier.semantics { contentDescription = label }, Arrangement.spacedBy(12.dp)) {
        repeat(Pin.MAX) { i -> Box(Modifier.size(16.dp).clip(CircleShape).background(if (i < pin.length) Ink.Leaf else Ink.Line)) }
    }
    val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "<", "0", "OK")
    keys.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            row.forEach { k ->
                val ok = k == "OK"
                val on = enabled && when (k) { "<" -> pin.isNotEmpty(); "OK" -> pin.length >= Pin.MIN; else -> pin.length < Pin.MAX }
                Box(Modifier.weight(1f).aspectRatio(1.6f).clip(RoundedCornerShape(16.dp)).background(if (ok && on) Ink.Leaf else if (ok) Ink.Line else Ink.Paper)
                    .clickable(enabled = on) {
                        when (k) { "<" -> pin = pin.dropLast(1); "OK" -> { val p = pin; pin = ""; onDone(p) }; else -> pin += k }
                    }, Alignment.Center) {
                    when (k) {
                        "<" -> Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Delete", "அழி"), tint = if (on) Ink.Text else Ink.Muted)
                        "OK" -> Text(tr("OK", "சரி"), color = Color.White, style = MaterialTheme.typography.titleLarge)
                        else -> Text(k, color = if (on) Ink.Text else Ink.Muted, style = MaterialTheme.typography.headlineMedium)
                    }
                }
            }
        }
    }
}

@Composable
fun SignOutButton(auth: AuthViewModel, modifier: Modifier = Modifier) = Secondary(tr("Sign out", "வெளியேறு"), modifier) { auth.signOut() }
