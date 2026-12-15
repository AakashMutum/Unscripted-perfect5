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
import androidx.compose.material3.TextButton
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
    var creating by remember { mutableStateOf(false) }
    Header(tr("THIRAI", "திரை"), lang, setLanguage)
    val list = all ?: return@Column
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
        // First launch: no pharmacist yet. The phone still asks who is using it before any setup.
        val firstTime = list.none { it.role == Role.PHARMACIST }
        when {
            role == Role.PHARMACIST && (firstTime || creating) -> { Back { if (firstTime) role = null; creating = false }; NewPharmacist(auth, firstTime) }
            firstTime && role == Role.GUARDIAN -> {
                Back { role = null }
                Text(tr("Guardian", "பாதுகாவலர்"), style = MaterialTheme.typography.headlineSmall)
                Card(Modifier.widthIn(max = 520.dp)) {
                    Text(tr("The pharmacist sets you up. When they send the patient's plan, they hand you the phone to choose your own PIN.", "மருந்தாளர் உங்களைச் சேர்ப்பார். நோயாளியின் திட்டத்தை அனுப்பும்போது, உங்கள் PIN-ஐத் தேர்ந்தெடுக்க போனை உங்களிடம் தருவார்."), style = MaterialTheme.typography.bodyLarge)
                }
            }
            role != null -> {
                val r = role!!
                Back { role = null }
                Text(if (r == Role.PHARMACIST) tr("Pharmacist sign in", "மருந்தாளர் உள்நுழைவு") else tr("Guardian sign in", "பாதுகாவலர் உள்நுழைவு"), style = MaterialTheme.typography.headlineSmall)
                UsernamePinEntry(auth, r)
                if (r == Role.PHARMACIST) TextButton({ creating = true }) { Text(tr("New pharmacist on this phone? Create an account", "இந்த போனில் புதிய மருந்தாளரா? கணக்கை உருவாக்கவும்"), color = Ink.Leaf) }
            }
            else -> {
                if (firstTime) Text(tr("Welcome. THIRAI turns a prescription into pictures and voice the patient can follow.", "வணக்கம். THIRAI மருந்துச் சீட்டை நோயாளி பின்பற்றக்கூடிய படங்களாகவும் குரலாகவும் மாற்றுகிறது."),
                    textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
                Text(tr("Who is using the phone?", "போனை யார் பயன்படுத்துகிறார்?"), style = MaterialTheme.typography.headlineSmall)
                Choice(tr("Pharmacist", "மருந்தாளர்"), if (firstTime) tr("First time here: set up the pharmacist account", "முதல் முறை: மருந்தாளர் கணக்கை அமைக்கவும்")
                    else tr("Prescriptions, checks and sending the plan", "சீட்டு, சரிபார்ப்பு, திட்டம் அனுப்புதல்"), painterResource(R.drawable.ic_dose)) { role = Role.PHARMACIST; creating = false }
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

/** The username field with its rule underneath, shared by sign-up here and the guardian at Send. */
@Composable
fun UsernameField(value: String, onChange: (String) -> Unit, problem: Usernames.Problem? = null) {
    OutlinedTextField(value, onChange, Modifier.fillMaxWidth(), label = { Text(tr("Username", "பயனர் பெயர்")) }, singleLine = true, shape = RoundedCornerShape(14.dp),
        isError = problem != null || (value.isNotBlank() && !Usernames.isValid(value)), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii))
    when (problem) {
        Usernames.Problem.TAKEN -> Notice(tr("That username is already used on this phone. Choose another.", "இந்தப் பயனர் பெயர் ஏற்கனவே உள்ளது. வேறொன்றைத் தேர்ந்தெடுக்கவும்."), Tone.RED)
        else -> Text(tr("3 to 20 letters, numbers, dots or underscores", "3 முதல் 20 எழுத்து, எண், புள்ளி அல்லது அடிக்கோடு"), color = if (problem != null) Ink.RedDeep else Ink.Muted, style = MaterialTheme.typography.bodySmall)
    }
}

/** A new pharmacist: the first one on the phone, or one more when a patient visits another pharmacy. */
@Composable
private fun NewPharmacist(auth: AuthViewModel, firstTime: Boolean) {
    var name by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var pharmacy by remember { mutableStateOf("") }
    var area by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<Usernames.Problem?>(null) }
    var pinStep by remember { mutableStateOf(false) }
    Text(if (firstTime) tr("Set up the first pharmacist", "முதல் மருந்தாளரை அமைக்கவும்") else tr("New pharmacist account", "புதிய மருந்தாளர் கணக்கு"), style = MaterialTheme.typography.headlineSmall)
    if (!pinStep) Card(Modifier.widthIn(max = 520.dp)) {
        if (firstTime) Text(tr("This phone has no accounts yet. The pharmacist's PIN protects the counter, the audit log and the stage controls.", "இந்த போனில் கணக்குகள் இல்லை. மருந்தாளரின் PIN கவுண்டர், பதிவு, டெமோ கட்டுப்பாடுகளைப் பாதுகாக்கும்."), color = Ink.Muted, style = MaterialTheme.typography.bodyMedium)
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text(tr("Your name", "உங்கள் பெயர்")) }, singleLine = true, shape = RoundedCornerShape(14.dp))
        UsernameField(username, { username = it; problem = null }, problem)
        OutlinedTextField(phone, { phone = it }, Modifier.fillMaxWidth(), label = { Text(tr("Phone (optional)", "தொலைபேசி (விருப்பம்)")) }, singleLine = true, shape = RoundedCornerShape(14.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
        OutlinedTextField(pharmacy, { pharmacy = it }, Modifier.fillMaxWidth(), label = { Text(tr("Pharmacy name (optional)", "மருந்தகத்தின் பெயர் (விருப்பம்)")) }, singleLine = true, shape = RoundedCornerShape(14.dp))
        OutlinedTextField(area, { area = it }, Modifier.fillMaxWidth(), label = { Text(tr("Area or town (optional)", "பகுதி அல்லது ஊர் (விருப்பம்)")) }, singleLine = true, shape = RoundedCornerShape(14.dp))
        Text(tr("The pharmacy and area are shown to the guardian on every plan you send.", "நீங்கள் அனுப்பும் ஒவ்வொரு திட்டத்திலும் மருந்தகமும் பகுதியும் பாதுகாவலருக்குக் காட்டப்படும்."), color = Ink.Muted, style = MaterialTheme.typography.bodySmall)
        Primary(tr("Next: choose a PIN", "அடுத்து: PIN தேர்வு"), Modifier.fillMaxWidth(), enabled = name.isNotBlank() && Usernames.isValid(username)) { pinStep = true }
    } else {
        Back { pinStep = false }
        NewPin(tr("Choose a PIN for ${name.trim()}", "${name.trim()}: PIN தேர்ந்தெடுக்கவும்"), auth.working) {
            auth.createPharmacist(name, username, phone, pharmacy, area, it) { p -> problem = p; pinStep = false }
        }
    }
}

/** Username and PIN. Nothing on screen lists who has an account on this phone. */
@Composable
private fun UsernamePinEntry(auth: AuthViewModel, role: Role) {
    var username by remember(role) { mutableStateOf("") }
    var wrongLeft by remember { mutableStateOf<Int?>(null) }
    var lockedUntil by remember { mutableLongStateOf(System.currentTimeMillis() + auth.lockWaitMs()) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lockedUntil) { while (System.currentTimeMillis() < lockedUntil) { now = System.currentTimeMillis(); delay(250) }; now = System.currentTimeMillis() }
    val wait = ((lockedUntil - now + 999) / 1000).coerceAtLeast(0)
    Column(Modifier.widthIn(max = 520.dp)) {
        OutlinedTextField(username, { username = it }, Modifier.fillMaxWidth(), label = { Text(tr("Username", "பயனர் பெயர்")) }, singleLine = true, shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii))
    }
    if (wait > 0) Notice(tr("Too many wrong PINs. Try again in $wait s.", "தவறான PIN பல முறை. $wait வினாடியில் மீண்டும் முயலவும்."), Tone.RED)
    else wrongLeft?.let { Notice(tr("Wrong username or PIN. $it tries left before a 30 second wait.", "பயனர் பெயர் அல்லது PIN தவறு. 30 வினாடி காத்திருப்புக்கு முன் $it முயற்சி."), Tone.AMBER) }
    PinPad(tr("Enter your PIN", "உங்கள் PIN"), enabled = wait == 0L && !auth.working && username.isNotBlank()) { pin ->
        auth.signIn(role, username, pin) { r ->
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
