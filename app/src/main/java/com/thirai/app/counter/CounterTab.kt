package com.thirai.app.counter

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.thirai.app.lang.Languages
import com.thirai.app.R
import com.thirai.app.data.Freq
import com.thirai.app.data.Meal
import com.thirai.app.data.Slot
import com.thirai.app.data.TeachBack
import com.thirai.app.imaging.Totem
import com.thirai.app.safety.DrugStatus
import com.thirai.app.safety.Field
import com.thirai.app.safety.Flag
import com.thirai.app.safety.PlanLine
import com.thirai.app.safety.Severity

@Composable fun slotName(s: Slot) = when (s) { Slot.MORNING -> tr("Morning", "காலை"); Slot.AFTERNOON -> tr("Afternoon", "மதியம்"); Slot.NIGHT -> tr("Night", "இரவு") }
@Composable fun mealName(m: Meal) = if (m == Meal.BEFORE_FOOD) tr("Before food", "சாப்பாட்டுக்கு முன்") else tr("After food", "சாப்பாட்டுக்குப் பின்")
@Composable fun dayName(d: Int) = listOf(tr("Monday", "திங்கள்"), tr("Tuesday", "செவ்வாய்"), tr("Wednesday", "புதன்"), tr("Thursday", "வியாழன்"), tr("Friday", "வெள்ளி"), tr("Saturday", "சனி"), tr("Sunday", "ஞாயிறு"))[(d - 1).coerceIn(0, 6)]
@Composable fun countName(c: Float) = when (c) { 0.5f -> tr("Half tablet", "பாதி மாத்திரை"); 1f -> tr("1 tablet", "1 மாத்திரை"); 1.5f -> tr("1½ tablets", "1½ மாத்திரை"); else -> tr("${c.toInt()} tablets", "${c.toInt()} மாத்திரை") }

@Composable
fun CounterTab(vm: CounterViewModel) = Column(Modifier.fillMaxSize()) {
    val sent = vm.sent
    if (sent != null) { SentScreen(vm, sent); return@Column }
    val blockers = vm.blockers()
    Row(Modifier.fillMaxWidth().background(Ink.Paper).padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(6.dp)) {
        Step.entries.forEach { s ->
            val on = vm.step == s
            val done = vm.draft.lines.isNotEmpty() && blockers.none { it.step == s }
            Row(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) Ink.Leaf else Color.Transparent).clickable { vm.step = s }.padding(vertical = 10.dp), Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                if (done) Icon(Icons.Default.Check, null, Modifier.size(18.dp), if (on) Color.White else Ink.Green)
                Text(when (s) { Step.CAPTURE -> tr("Capture", "படமெடு"); Step.CHECK -> tr("Check", "சரிபார்"); Step.PROVE -> tr("Prove", "நிரூபி") }, color = if (on) Color.White else Ink.Muted, style = MaterialTheme.typography.titleSmall)
            }
        }
    }
    // Each step is its own scrolling page, so it opens at the top and never shares layout with the step before it.
    androidx.compose.runtime.key(vm.step) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(16.dp)) {
            when (vm.step) { Step.CAPTURE -> CaptureStep(vm); Step.CHECK -> CheckStep(vm); Step.PROVE -> ProveStep(vm) }
        }
    }
    if (vm.draft.startedAt != null) Box(Modifier.fillMaxWidth().background(Ink.Paper).padding(horizontal = 16.dp, vertical = 10.dp)) {
        val b = blockers.firstOrNull()
        if (b == null) Primary(tr("Send to the lock screen", "பூட்டுத் திரைக்கு அனுப்பு"), Modifier.fillMaxWidth(), colour = Ink.Green) { vm.send() }
        else Primary("${tr(b.en, b.ta)}  (${blockers.size})", Modifier.fillMaxWidth()) {
            vm.go(b)
        }
    }
}

// ---- 1. Capture --------------------------------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CaptureStep(vm: CounterViewModel) {
    val d = vm.draft
    Card {
        Section(tr("Patient", "நோயாளி"))
        OutlinedTextField(d.name, { vm.setPatient(name = it) }, Modifier.fillMaxWidth(), label = { Text(tr("Name", "பெயர்")) }, singleLine = true, shape = RoundedCornerShape(14.dp))
        Text(tr("Kutumbam totem: this person's own border and chime on the shared phone", "குடும்பச் சின்னம்: பகிர்ந்த போனில் இவருக்கான எல்லையும் ஒலியும்"), color = Ink.Muted, style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Totem.entries.forEachIndexed { i, t ->
                Box(Modifier.clip(CircleShape).clickable(onClickLabel = t.en) { vm.setPatient(totem = i) }.then(if (d.totem == i) Modifier.border(3.dp, Ink.Text, CircleShape) else Modifier).padding(5.dp)) { TotemIcon(t, 42.dp) }
            }
        }
        Text(tr("Language the patient hears", "நோயாளி கேட்கும் மொழி"), color = Ink.Muted, style = MaterialTheme.typography.bodyMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Languages.all().forEach { l ->
                FilterChip(d.language == l.code, { vm.setPatient(language = l.code) }, { Text("${l.nativeName} · ${l.englishName}") })
            }
        }
    }
    Card {
        Section(tr("Guardian", "பாதுகாவலர்"))
        Text(tr("The guardian gets their own PIN at Send and sees the plan, the week and alerts. The patient does nothing but take the dose.", "அனுப்பும்போது பாதுகாவலர் தனக்கான PIN அமைப்பார்; திட்டம், வாரம், எச்சரிக்கைகளைப் பார்ப்பார்."), color = Ink.Muted, style = MaterialTheme.typography.bodyMedium)
        OutlinedTextField(d.guardianName, { vm.setPatient(guardian = it) }, Modifier.fillMaxWidth(), label = { Text(tr("Guardian's name", "பாதுகாவலர் பெயர்")) }, singleLine = true, shape = RoundedCornerShape(14.dp))
        OutlinedTextField(d.familyPhone, { vm.setPatient(phone = it) }, Modifier.fillMaxWidth(), label = { Text(tr("Guardian's phone (optional)", "பாதுகாவலர் தொலைபேசி (விருப்பம்)")) }, singleLine = true, shape = RoundedCornerShape(14.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
    }
    Card {
        Section(tr("Prescription", "மருந்துச் சீட்டு"))
        if (d.rx != null) Image(BitmapPainter(d.rx.asImageBitmap()), null, Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFF1EDE5)), contentScale = ContentScale.Fit)
        Primary(if (d.rx == null) tr("Photograph prescription", "சீட்டைப் படமெடு") else tr("Take it again", "மீண்டும் எடு"), Modifier.fillMaxWidth(), painterResource(R.drawable.ic_camera)) { vm.capture = Capture.Rx }
        val upload = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.upload(uri) }
        Secondary(tr("Upload a file (photo, .xlsx, .csv)", "கோப்பைப் பதிவேற்று (படம், .xlsx, .csv)"), Modifier.fillMaxWidth(), painterResource(R.drawable.ic_image)) {
            upload.launch(arrayOf("image/*", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "text/csv", "text/comma-separated-values", "application/csv", "text/plain"))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Secondary(tr("Share template .xlsx", "மாதிரி .xlsx"), Modifier.weight(1f), rememberVectorPainter(Icons.Default.Share)) { vm.shareTemplate(csv = false) }
            Secondary(tr("Share template .csv", "மாதிரி .csv"), Modifier.weight(1f), rememberVectorPainter(Icons.Default.Share)) { vm.shareTemplate(csv = true) }
        }
        if (d.rx != null && vm.hasGemini) Secondary(tr("Read this photo with Gemini", "Gemini மூலம் படி"), Modifier.fillMaxWidth()) { vm.readRx() }
        Secondary(tr("Add a medicine by hand", "கையால் மருந்து சேர்"), Modifier.fillMaxWidth(), rememberVectorPainter(Icons.Default.Add)) { vm.addByHand() }
        if (!vm.hasGemini) Text(tr("Keep the photo for reference, then add each medicine by hand.", "படத்தை வைத்துக்கொண்டு, ஒவ்வொரு மருந்தையும் கையால் சேர்க்கவும்."), color = Ink.Muted, style = MaterialTheme.typography.bodySmall)
    }
    if (d.startedAt == null) Secondary(tr("Load the offline demo plan", "ஆஃப்லைன் டெமோ திட்டம்"), Modifier.fillMaxWidth(), painterResource(R.drawable.ic_bolt)) { vm.loadDemo() }
    else Secondary(tr("Clear and start over", "அழித்து புதிதாகத் தொடங்கு"), Modifier.fillMaxWidth()) { vm.reset() }
}

// ---- 2. Check ----------------------------------------------------------------------------------------------------

@Composable
private fun CheckStep(vm: CounterViewModel) {
    val d = vm.draft
    if (d.lines.isEmpty()) {
        Card {
            Section(tr("No medicines yet", "மருந்துகள் இல்லை"))
            Text(tr("Photograph the prescription, or add the first medicine by hand.", "சீட்டைப் படமெடுக்கவும், அல்லது முதல் மருந்தைக் கையால் சேர்க்கவும்."), color = Ink.Muted)
            Primary(tr("Add a medicine", "மருந்து சேர்"), Modifier.fillMaxWidth(), rememberVectorPainter(Icons.Default.Add)) { vm.addByHand() }
        }
        return
    }
    Text(when (d.source) {
        RxSource.GEMINI -> tr("Read twice by Gemini. Anything unsure is marked.", "Gemini இரண்டு முறை படித்தது. உறுதியில்லாதவை குறிக்கப்பட்டுள்ளன.")
        RxSource.SHEET -> tr("Read from the uploaded spreadsheet. Blank cells are amber, unreadable cells are red. Check every line.", "பதிவேற்றிய அட்டவணையில் இருந்து படித்தது. காலி கட்டம் மஞ்சள், படிக்க முடியாதது சிவப்பு. ஒவ்வொரு வரியையும் சரிபார்க்கவும்.")
        RxSource.DEMO -> tr("Demo plan: recorded reads, drawn tablets. The checks are live.", "டெமோ திட்டம்: பதிவு செய்த வாசிப்பு, வரைந்த மாத்திரைகள். சோதனைகள் நேரடி.")
        else -> tr("Entered by hand.", "கையால் எழுதப்பட்டது.")
    }, color = Ink.Muted, style = MaterialTheme.typography.bodyMedium)
    val alerts = vm.alerts()
    alerts.filter { it.severity == Severity.RED }.forEach { Notice(tr(it.en, it.ta), Tone.RED) }
    d.lines.forEach { LineCard(vm, it, alerts.any { a -> a.severity == Severity.RED && it.id in a.lineIds }) }
    Secondary(tr("Add a medicine", "மருந்து சேர்"), Modifier.fillMaxWidth(), rememberVectorPainter(Icons.Default.Add)) { vm.addByHand() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LineCard(vm: CounterViewModel, l: PlanLine, red: Boolean) {
    val edge = when { red || l.flags.values.any { it.flag == Flag.RED } -> Ink.Red; l.flags.isNotEmpty() -> Ink.Amber; l.signed -> Ink.Green; else -> Ink.Line }
    val view = remember { BringIntoViewRequester() }
    LaunchedEffect(vm.focus) { if (vm.focus == l.id) { view.bringIntoView(); vm.focus = null } }
    Card(Modifier.bringIntoViewRequester(view), edge = edge) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Box(Modifier.size(72.dp).clip(RoundedCornerShape(14.dp)).background(if (l.pillPhoto.isBlank()) Color(0xFFF1EDE5) else Color(0xFF3B8A45)).clickable { vm.capture = Capture.Pill(l.id) }, Alignment.Center) {
                if (l.pillPhoto.isBlank()) Icon(painterResource(R.drawable.ic_camera), tr("Photograph tablet", "மாத்திரையைப் படமெடு"), Modifier.size(28.dp), Ink.Leaf)
                else FileImage(l.pillPhoto, Modifier.size(50.dp))
                BadgeIcon(l.badge, 26.dp, Modifier.align(Alignment.BottomEnd))
            }
            Column(Modifier.weight(1f).clickable { vm.editing = l.id }) {
                Text(l.drug?.name ?: tr("Choose the medicine", "மருந்தைத் தேர்ந்தெடு"), style = MaterialTheme.typography.titleMedium, color = if (l.drug == null) Ink.RedDeep else Ink.Text)
                if (l.rxText.isNotBlank()) Text("“${l.rxText}”", color = Ink.Muted, style = MaterialTheme.typography.bodyMedium)
            }
            Checkbox(l.signed, { vm.sign(l.id, it) }, colors = CheckboxDefaults.colors(checkedColor = Ink.Green, uncheckedColor = Ink.Muted))
        }
        @Composable fun chip(f: Field, text: String?, missing: String) {
            val flag = l.flags[f]
            val tone = when { flag?.flag == Flag.RED || (text == null && flag == null) -> Tone.RED; flag != null -> Tone.AMBER; else -> Tone.PLAIN }
            Tag(text ?: missing, tone) { vm.editing = l.id }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (l.flags[Field.DRUG] != null) chip(Field.DRUG, null, tr("Medicine?", "மருந்து?"))
            chip(Field.COUNT, l.count?.let { countName(it) }, tr("How many?", "எத்தனை?"))
            chip(Field.SLOT, l.slot?.let { slotName(it) }, tr("When?", "எப்போது?"))
            chip(Field.MEAL, l.meal?.let { mealName(it) }, tr("Before or after food?", "சாப்பாட்டுக்கு முன்/பின்?"))
            chip(Field.FREQ, l.freq?.let { if (it == Freq.DAILY) tr("Daily", "தினமும்") else tr("Weekly, ", "வாரம் ஒருமுறை, ") + dayName(l.weekday) }, tr("How often?", "எவ்வளவு அடிக்கடி?"))
            chip(Field.DAYS, l.days?.let { tr("$it days", "$it நாள்") }, tr("How many days?", "எத்தனை நாள்?"))
        }
        l.flags.values.distinctBy { it.en }.forEach { Text(tr(it.en, it.ta), color = if (it.flag == Flag.RED) Ink.RedDeep else Ink.AmberDeep, style = MaterialTheme.typography.bodySmall) }
        if (l.drug?.status == DrugStatus.NSQ) Notice(tr("Quality alert. ${l.drug.note} Batches: ${l.drug.nsqBatches.joinToString()}", "தர எச்சரிக்கை. தொகுதிகள்: ${l.drug.nsqBatches.joinToString()}"), Tone.AMBER) {
            Row(Modifier.clickable { vm.batchChecked(l.id, !l.batchChecked) }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(l.batchChecked, { vm.batchChecked(l.id, it) }); Text(tr("I checked the strip. It is not one of these.", "அட்டையைச் சரிபார்த்தேன். இவற்றில் இல்லை."), color = Ink.AmberDeep)
            }
        }
        if (l.drug?.status == DrugStatus.UNLISTED) Notice(tr("Not in the drug list. The app cannot check it for bans or quality alerts, and may miss a duplicate.", "பட்டியலில் இல்லை. தடை, தரம், இரட்டிப்பு ஆகியவற்றைச் செயலியால் சரிபார்க்க முடியாது."), Tone.AMBER) {
            Row(Modifier.clickable { vm.batchChecked(l.id, !l.batchChecked) }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(l.batchChecked, { vm.batchChecked(l.id, it) }); Text(tr("I checked this medicine myself.", "இந்த மருந்தை நானே சரிபார்த்தேன்."), color = Ink.AmberDeep)
            }
        }
        if (l.refillAlert) Notice(tr("Refill Guard: this tablet looks different from last time. Photograph the new one and repeat the teach-back.", "Refill Guard: மாத்திரையின் தோற்றம் மாறியுள்ளது. புதியதைப் படமெடுத்து, மீண்டும் சோதிக்கவும்."), Tone.AMBER)
        if (l.photoRough && l.pillPhoto.isNotBlank()) Notice(tr("No clear tablet shape in this photo. Take it again: one loose tablet, plain darker surface.", "படத்தில் மாத்திரை தெளிவாக இல்லை. ஒரு மாத்திரையை வெறுமையான, கருமையான இடத்தில் வைத்து மீண்டும் எடுக்கவும்."), Tone.AMBER) {
            Secondary(tr("Photograph again", "மீண்டும் படமெடு"), icon = painterResource(R.drawable.ic_camera)) { vm.capture = Capture.Pill(l.id) }
        }
        if (l.photoIsDrawing && !vm.draft.isDemo) Text(tr("Drawn picture, not the patient's own tablet. Photograph it if you can.", "இது வரைந்த படம். முடிந்தால் உண்மையான மாத்திரையைப் படமெடுக்கவும்."), color = Ink.AmberDeep, style = MaterialTheme.typography.bodySmall)
        if (l.complete) VoiceNoteRow(vm, l)
        if (l.strip.isNotBlank()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Secondary(tr("See the picture", "படத்தைப் பார்"), Modifier.weight(1f), painterResource(R.drawable.ic_image)) { vm.preview = l.strip }
            Secondary(tr("Foil sticker", "அட்டை ஸ்டிக்கர்"), Modifier.weight(1f), rememberVectorPainter(Icons.Default.Share)) { vm.exportSticker(l.id) }
        }
    }
}

// ---- 3. Prove ----------------------------------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProveStep(vm: CounterViewModel) {
    val d = vm.draft
    val ready = d.lines.filter { it.complete }
    LaunchedEffect(Unit) { if (ready.any { it.mirrorOk == null && it.pillPhoto.isNotBlank() }) vm.refresh() }
    if (ready.isEmpty()) { Notice(tr("Finish the Check step first.", "முதலில் சரிபார்க்கும் படியை முடிக்கவும்."), Tone.AMBER); return }

    Card {
        Section(tr("Bag count", "பை எண்ணிக்கை")) { if (ready.all { it.bagCount != null && it.bagCount == vm.bagNeed(it) }) Tag(tr("Matches", "சரி"), Tone.OK) }
        ready.distinctBy { it.drug!!.id }.forEach { l ->
            val need = vm.bagNeed(l); val got = l.bagCount
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                BadgeIcon(l.badge, 30.dp)
                Column(Modifier.weight(1f)) {
                    Text(l.drug!!.name, style = MaterialTheme.typography.titleSmall)
                    Text(if (got == null) tr("Needs $need", "தேவை $need") else tr("Bag $got, needs $need", "பையில் $got, தேவை $need"), color = if (got != null && got != need) Ink.RedDeep else Ink.Muted, style = MaterialTheme.typography.bodyMedium)
                }
                if (got != null) {
                    if (got == need) Icon(Icons.Default.Check, null, Modifier.size(22.dp), Ink.Green)
                    IconButton({ vm.setBagCount(l.id, got - 1) }) { Text("−", style = MaterialTheme.typography.headlineSmall) }
                    IconButton({ vm.setBagCount(l.id, got + 1) }) { Text("+", style = MaterialTheme.typography.headlineSmall) }
                }
            }
        }
        d.bag?.let { Image(BitmapPainter(it.asImageBitmap()), null, Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Secondary(tr("Photograph bag", "பையைப் படமெடு"), Modifier.weight(1f), painterResource(R.drawable.ic_camera)) { vm.capture = Capture.Bag }
            Secondary(tr("I counted: all correct", "எண்ணினேன்: சரி"), Modifier.weight(1f)) { vm.countedByHand() }
        }
        Secondary(tr("Simulate refill look-change", "மாத்திரை தோற்ற மாற்றம்"), Modifier.fillMaxWidth(), painterResource(R.drawable.ic_bolt)) { vm.simulateRefill() }
    }

    Card {
        Section(tr("Mirror Check", "Mirror Check")) {
            if (ready.all { it.mirrorOk == true }) Tag(tr("Match", "பொருந்தியது"), Tone.OK) else if (ready.any { it.mirrorOk == false }) Tag(tr("Differs", "வேறுபாடு"), Tone.RED)
        }
        Text(tr("A second reader sees only the finished picture and the spoken line, and must rebuild the same plan.", "இரண்டாவது வாசிப்பாளர் படத்தையும் குரலையும் மட்டும் கொண்டு அதே திட்டத்தைச் சொல்ல வேண்டும்."), color = Ink.Muted, style = MaterialTheme.typography.bodyMedium)
        ready.chunked(4).forEach { row -> Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            row.forEach { l ->
                Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                    val tone = when (l.mirrorOk) { true -> Ink.Green; false -> Ink.Red; null -> Ink.Line }
                    Box(Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(12.dp)).border(2.dp, tone, RoundedCornerShape(12.dp)).background(Color(0xFFF1EDE5)).clickable(enabled = l.strip.isNotBlank()) { vm.preview = l.strip }) {
                        if (l.strip.isNotBlank()) FileImage(l.strip, Modifier.fillMaxSize(), ContentScale.Crop)
                    }
                    BadgeIcon(l.badge, 22.dp)
                }
            }
            if (ready.size > 4) repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
        } }
        ready.filter { it.mirrorOk == false }.forEach { Notice("${it.drug!!.name}\n${it.mirrorReport}", Tone.RED) }
        ready.firstOrNull { it.mirrorEngine.isNotBlank() }?.let { Text(tr("Reader: ${it.mirrorEngine}", "வாசிப்பாளர்: ${it.mirrorEngine}"), color = Ink.Muted, style = MaterialTheme.typography.bodySmall) }
        vm.planted?.let { Notice(tr(it.en, it.ta), if (it.bad) Tone.RED else Tone.OK) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Secondary(tr("Run again", "மீண்டும்"), Modifier.weight(1f)) { vm.rerunMirror() }
            Secondary(tr("Plant an error", "தவறு ஒன்றை வை"), Modifier.weight(1f), painterResource(R.drawable.ic_bolt)) { vm.plantError() }
        }
    }

    Card {
        val scenes = vm.scenes()
        Section(tr("Teach-back", "திருப்பிச் சொல்லுதல்")) { if (scenes.all { it.teachBack != TeachBack.NOT_DONE }) Tag(tr("Done", "முடிந்தது"), Tone.OK) }
        Text(tr("One question for each kind of picture.", "ஒவ்வொரு வகைப் படத்துக்கும் ஒரு கேள்வி."), color = Ink.Muted, style = MaterialTheme.typography.bodyMedium)
        scenes.forEach { l ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { vm.teaching = l.id }.padding(vertical = 4.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                BadgeIcon(l.badge, 30.dp)
                Text("${countName(l.count!!)} · ${mealName(l.meal!!)}" + if (l.freq == Freq.WEEKLY) " · " + tr("weekly", "வாரம் ஒருமுறை") else "", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                when (l.teachBack) { TeachBack.PASSED -> Tag(tr("Understood", "புரிந்தது"), Tone.OK); TeachBack.VOICE_LED -> Tag(tr("Voice-led", "குரல் வழி"), Tone.AMBER); TeachBack.NOT_DONE -> Tag(tr("Ask", "கேள்"), Tone.PLAIN) }
            }
        }
        if (vm.nextScene() != null) Primary(tr("Start teach-back", "சோதனையைத் தொடங்கு"), Modifier.fillMaxWidth(), painterResource(R.drawable.ic_mic)) { vm.teaching = vm.nextScene()?.id }
    }
}

@Composable
private fun SentScreen(vm: CounterViewModel, s: Sent) = Column(Modifier.fillMaxSize().padding(28.dp), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
    Box(Modifier.size(120.dp).clip(CircleShape).background(Ink.Green), Alignment.Center) { Icon(Icons.Default.Check, null, Modifier.size(72.dp), Color.White) }
    Text(tr("${s.name} is ready", "${s.name} தயார்"), style = MaterialTheme.typography.headlineMedium)
    Text(tr("Checked and sent in ${s.seconds / 60} min ${s.seconds % 60} s. The lock screen will change at each dose.", "${s.seconds / 60} நிமிடம் ${s.seconds % 60} வினாடியில் முடிந்தது. ஒவ்வொரு வேளையிலும் பூட்டுத் திரை மாறும்."), color = Ink.Muted, style = MaterialTheme.typography.bodyLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    if (s.voiceLed > 0) Notice(tr("Teach-back was not passed for ${s.voiceLed} medicine(s). The voice will repeat until the tick, and it is on your Attention list.", "${s.voiceLed} மருந்துக்குப் புரிதல் உறுதியாகவில்லை. குரல் திரும்பத் திரும்ப ஒலிக்கும்."), Tone.AMBER)
    if (!vm.canShowCard) Notice(tr("This phone will not show the dose card yet. Finish Setup before handing it over.", "இந்த போனில் அட்டை இன்னும் தோன்றாது. கொடுப்பதற்கு முன் அமைப்பை முடிக்கவும்."), Tone.RED) { Secondary(tr("Open Setup", "அமைப்பைத் திற")) { vm.tab = Tab.SETUP } }
    Primary(tr("Next patient", "அடுத்த நோயாளி"), Modifier.width(240.dp)) { vm.reset() }
}
