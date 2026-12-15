package com.thirai.app.counter

import android.app.Application
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.thirai.app.lang.Language
import com.thirai.app.lang.Languages
import com.thirai.app.ai.GeminiException
import com.thirai.app.data.Actor
import com.thirai.app.data.Freq
import com.thirai.app.data.Issue
import com.thirai.app.data.Meal
import com.thirai.app.data.Patient
import com.thirai.app.data.Slot
import com.thirai.app.data.TeachBack
import com.thirai.app.demo.OfflineDemoSeeder
import com.thirai.app.imaging.ImageCompositor
import com.thirai.app.imaging.PillRenderer
import com.thirai.app.imaging.QualityGate
import com.thirai.app.imaging.Totem
import com.thirai.app.safety.DualRead
import com.thirai.app.safety.Flag
import com.thirai.app.safety.DrugStatus
import com.thirai.app.safety.PlanLine
import com.thirai.app.safety.Times
import com.thirai.app.safety.SafetyEngine
import com.thirai.app.safety.SheetReader
import com.thirai.app.safety.Severity
import com.thirai.app.thirai
import com.thirai.app.voice.Grade
import com.thirai.app.voice.TeachBackGrader
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class Tab { COUNTER, ATTENTION, AUDIT, SETUP }
enum class Step { CAPTURE, CHECK, PROVE }
enum class RxSource { NONE, GEMINI, DEMO, HAND, SHEET }
data class GuardianSetup(val patientId: Long, val name: String, val phone: String, val problem: com.thirai.app.auth.Usernames.Problem? = null)

data class Draft(
    val patientId: Long = 0, val name: String = "", val totem: Int = 0, val familyPhone: String = "", val isDemo: Boolean = false,
    val guardianName: String = "",
    val rx: Bitmap? = null, val source: RxSource = RxSource.NONE, val lines: List<PlanLine> = emptyList(), val bag: Bitmap? = null,
    val startedAt: Long? = null,
    val language: String = Languages.TAMIL
)

enum class Act { SHOW, RX, EDIT, PHOTO, TEACH }
data class Blocker(val step: Step, val en: String, val ta: String, val act: Act = Act.SHOW, val lineId: String? = null)
data class Message(val en: String, val ta: String, val bad: Boolean = false)
data class Sent(val name: String, val seconds: Int, val voiceLed: Int)

sealed interface Capture {
    data object Rx : Capture
    data object Bag : Capture
    data class Pill(val lineId: String) : Capture
}

class CounterViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application.thirai
    private val repo = app.repo
    private val seeder = OfflineDemoSeeder(application)

    val patients = repo.db.patients().watch()
    val doses = repo.db.doses().watchActive()
    val logs = repo.db.logs().watchSince(System.currentTimeMillis() - 8 * 86_400_000L)
    val attention = repo.db.attention().watchOpen()
    val audit = repo.db.audit().watch()

    var lang by mutableStateOf(app.prefs.uiLanguage); private set
    var tab by mutableStateOf(Tab.COUNTER)
    var step by mutableStateOf(Step.CAPTURE)
    var draft by mutableStateOf(Draft()); private set
    var busy by mutableStateOf<Message?>(null); private set
    var message by mutableStateOf<Message?>(null)
    var capture by mutableStateOf<Capture?>(null)
    var editing by mutableStateOf<String?>(null)
    var preview by mutableStateOf<String?>(null)
    var teaching by mutableStateOf<String?>(null)
    var focus by mutableStateOf<String?>(null)
    var planted by mutableStateOf<Message?>(null); private set
    var sent by mutableStateOf<Sent?>(null)
    var fireCountdown by mutableStateOf<Long?>(null)
    var guardianSetup by mutableStateOf<GuardianSetup?>(null)
    private var mirrorJob: Job? = null

    fun setLanguage(code: String) { lang = code; app.prefs.uiLanguage = code }
    fun line(id: String?) = draft.lines.firstOrNull { it.id == id }
    val hasGemini get() = app.gemini.available
    val catalog get() = app.catalog

    private fun touch() { if (draft.startedAt == null) draft = draft.copy(startedAt = System.currentTimeMillis()) }
    private fun setLines(f: (List<PlanLine>) -> List<PlanLine>) { draft = draft.copy(lines = f(draft.lines)) }
    /** Photo, bag count and look belong to the tablet, so they are written to every time of day it is taken. */
    private fun putTablet(l: PlanLine, f: (PlanLine) -> PlanLine) = setLines { all -> all.map { if (Times.sameTablet(it, l)) f(it) else it } }
    fun bagNeed(l: PlanLine) = Times.bagNeed(l, draft.lines)
    /** Times already held by another card of the same medicine. */
    fun otherTimes(l: PlanLine): Set<Slot> = draft.lines.filter { it.id != l.id && Times.sameTablet(it, l) }.mapNotNull { it.slot }.toSet()
    private fun put(l: PlanLine) = setLines { all -> all.map { if (it.id == l.id) l else it } }

    private fun work(en: String, ta: String, block: suspend () -> Unit) = viewModelScope.launch {
        busy = Message(en, ta)
        try { block() } catch (e: GeminiException) { message = Message(e.en, e.ta, true) } finally { busy = null }
    }

    // ---- Patient and prescription ------------------------------------------------------------------------------

    fun setPatient(name: String = draft.name, totem: Int = draft.totem, phone: String = draft.familyPhone, guardian: String = draft.guardianName, language: String = draft.language) {
        touch()
        val redraw = totem != draft.totem
        val respeak = language != draft.language
        draft = draft.copy(name = name, totem = totem, familyPhone = phone, guardianName = guardian, language = language)
        if (redraw) { setLines { it.map { l -> l.copy(strip = "", mirrorOk = null) } }; refresh() }
        // A new language is a new sentence: the picture is checked against it again and the teach-back is asked again.
        else if (respeak) { setLines { it.map { l -> l.copy(mirrorOk = null, teachBack = TeachBack.NOT_DONE) } }; refresh() }
    }

    val patientLanguage: Language get() = Languages.get(draft.language)

    fun reset() { mirrorJob?.cancel(); draft = Draft(); step = Step.CAPTURE; planted = null; sent = null; teaching = null; editing = null }

    fun rxPhoto(b: Bitmap) {
        touch()
        draft = draft.copy(rx = b)
        if (hasGemini) readRx() else message = Message("Photo kept. Now add each medicine by hand.", "புகைப்படம் சேமிக்கப்பட்டது. மருந்துகளைக் கையால் சேர்க்கவும்.")
    }

    fun readRx() {
        val rx = draft.rx ?: return
        work("Reading the prescription twice", "மருந்துச் சீட்டை இரண்டு முறை படிக்கிறது") {
            val (a, b) = app.gemini.dualRead(rx)
            val lines = DualRead.merge(a, b, app.catalog)
            repo.audit(Actor.AI, "RX_DUAL_READ", "model" to app.gemini.model, "readA" to a.toString(), "readB" to b.toString(),
                "flagged" to lines.sumOf { it.flags.size })
            if (lines.isEmpty()) message = Message("No medicines were found in this photo. Take it again, closer and flat.", "புகைப்படத்தில் மருந்துகள் இல்லை. அருகில் நேராக மீண்டும் எடுக்கவும்.", true)
            else { draft = draft.copy(lines = lines, source = RxSource.GEMINI); step = Step.CHECK }
        }
    }

    /** "Upload a file": a picture goes the photo way; a spreadsheet becomes reads that go through the same merge and flags. */
    fun upload(uri: android.net.Uri) = viewModelScope.launch {
        touch()
        val cr = app.contentResolver
        val name = cr.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }.orEmpty()
        val type = cr.getType(uri).orEmpty()
        if (type.startsWith("image/")) { loadUri(app, uri)?.let { rxPhoto(it) } ?: run { message = Message("This picture could not be opened.", "இந்தப் படத்தைத் திறக்க முடியவில்லை.", true) }; return@launch }
        val sheetName = if (name.lowercase().endsWith(".csv") || type.contains("csv")) name.ifBlank { "upload.csv" }.let { if (it.lowercase().endsWith(".csv")) it else "$it.csv" } else name.ifBlank { "upload.xlsx" }
        val rows = runCatching {
            val bytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { cr.openInputStream(uri)!!.use { it.readBytes() } }
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { SheetReader.read(sheetName, bytes) }
        }.getOrNull()
        if (rows.isNullOrEmpty()) { message = Message("No medicines found. Use the template: a Medicine column and one row per medicine.", "மருந்துகள் இல்லை. மாதிரிக் கோப்பைப் பயன்படுத்தவும்.", true); return@launch }
        draft = draft.copy(lines = DualRead.merge(rows, rows, app.catalog), source = RxSource.SHEET, rx = null)
        repo.audit(Actor.PHARMACIST, "RX_SHEET_READ", "file" to name, "rows" to rows.size)
        step = Step.CHECK
        refresh()
    }

    fun shareTemplate(csv: Boolean) {
        val file = if (csv) "prescription_template.csv" else "prescription_template.xlsx"
        share("thirai-$file", if (csv) "text/csv" else "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet") { f -> app.assets.open(file).use { i -> f.outputStream().use { i.copyTo(it) } } }
    }

    fun addByHand() {
        touch()
        val l = PlanLine()
        setLines { DualRead.assignBadges(it + l) }
        if (draft.source == RxSource.NONE) draft = draft.copy(source = RxSource.HAND)
        step = Step.CHECK; editing = l.id
    }

    fun removeLine(id: String) {
        val l = line(id) ?: return
        setLines { it.filter { x -> x.id != id } }
        putTablet(l) { it.copy(bagCount = null) }
        if (editing == id) editing = null
        viewModelScope.launch { repo.audit(Actor.PHARMACIST, "LINE_REMOVED", "drug" to (l.drug?.name ?: l.rxText)) }
    }

    /** Saving the sheet is the pharmacist vouching for every field on it, so all flags clear. */
    fun saveLine(l: PlanLine, slots: Set<Slot>) {
        val old = line(l.id)
        val sameTablet = old?.drug?.id == l.drug?.id
        val sameScene = sameTablet && old?.sceneType == l.sceneType
        val twin = draft.lines.firstOrNull { it.id != l.id && Times.sameTablet(it, l) && it.pillPhoto.isNotBlank() }
        val saved = l.copy(flags = emptyMap(), signed = false, strip = "", mirrorOk = null, bagCount = null,
            pillPhoto = if (sameTablet) l.pillPhoto else twin?.pillPhoto.orEmpty(), look = if (sameTablet) l.look else twin?.look.orEmpty(),
            photoIsDrawing = if (sameTablet) l.photoIsDrawing else twin?.photoIsDrawing ?: false, photoRough = if (sameTablet) l.photoRough else twin?.photoRough ?: false,
            teachBack = if (sameScene) l.teachBack else TeachBack.NOT_DONE)
        setLines { all -> all.flatMap { if (it.id == l.id) Times.expand(saved, slots) else listOf(it) } }
        if (old != null) putTablet(old) { it.copy(bagCount = null) }
        putTablet(saved) { it.copy(bagCount = null) }
        setLines { DualRead.assignBadges(it) }
        editing = null
        refresh()
        viewModelScope.launch { repo.audit(Actor.PHARMACIST, "LINE_CONFIRMED", "drug" to l.drug?.name, "count" to l.count, "slot" to slots.sorted().joinToString("+"), "meal" to l.meal?.name, "freq" to l.freq?.name, "days" to l.days) }
    }

    fun sign(id: String, on: Boolean) {
        val l = line(id) ?: return
        if (on && (!l.complete || l.flags.isNotEmpty())) { editing = id; return }
        put(l.copy(signed = on))
        viewModelScope.launch { repo.audit(Actor.PHARMACIST, if (on) "LINE_SIGNED" else "LINE_UNSIGNED", "drug" to l.drug?.name) }
    }

    /** Attaches a recorded note to one line, or removes it with an empty [path]. */
    fun setVoiceNote(id: String, path: String, seconds: Int) {
        val l = line(id) ?: return
        touch()
        put(l.copy(voiceNote = path))
        viewModelScope.launch {
            if (path.isBlank()) repo.audit(Actor.PHARMACIST, "VOICE_NOTE_REMOVED", "drug" to l.drug?.name)
            else repo.audit(Actor.PHARMACIST, "VOICE_NOTE_RECORDED", "drug" to l.drug?.name, "seconds" to seconds)
        }
    }

    fun batchChecked(id: String, on: Boolean) {
        val l = line(id) ?: return
        putTablet(l) { it.copy(batchChecked = on) }
        viewModelScope.launch { repo.audit(Actor.PHARMACIST, if (l.drug?.status == DrugStatus.UNLISTED) "UNLISTED_DRUG_CHECK" else "NSQ_BATCH_CHECK", "drug" to l.drug?.name, "cleared" to on) }
    }

    // ---- Tablet photos and strips ------------------------------------------------------------------------------

    /** Returns the reason a photo was refused, or null when it was accepted. */
    fun pillPhoto(id: String, photo: Bitmap): QualityGate.Result {
        val l = line(id) ?: return QualityGate.Result(QualityGate.Verdict.OK, 0.0, 0.0)
        val crop = QualityGate.reticleCrop(photo)
        val q = QualityGate.check(crop)
        viewModelScope.launch { repo.audit(Actor.SYSTEM, "PILL_PHOTO", "drug" to l.drug?.name, "verdict" to q.verdict.name, "sharpness" to q.sharpness, "glare" to q.glare, "attempt" to l.photoAttempts + 1) }
        if (q.verdict != QualityGate.Verdict.OK) put(l.copy(photoAttempts = l.photoAttempts + 1))
        else { capture = null; accept(l, crop, false) }
        return q
    }

    private fun accept(l: PlanLine, crop: Bitmap, drawing: Boolean) = viewModelScope.launch {
        val was = l.refillAlert
        val n = app.ops.attachPhoto(l, crop, drawing).copy(photoAttempts = 0)
        sharePhoto(n)
        if (n.refillAlert && !was) raiseRefill(n)
        refresh()
    }

    /** One photo serves every time of day the same tablet is taken. */
    private fun sharePhoto(n: PlanLine) = putTablet(n) {
        it.copy(pillPhoto = n.pillPhoto, look = n.look, photoIsDrawing = n.photoIsDrawing, photoRough = n.photoRough, photoAttempts = 0,
            refillAlert = n.refillAlert, strip = "", mirrorOk = null, mirrorReport = "", teachBack = if (n.refillAlert && n.teachBack == TeachBack.NOT_DONE) TeachBack.NOT_DONE else it.teachBack)
    }

    /** Third failed photo, or the demo: use the drawn look from the drug list. */
    fun useDrawing(id: String) {
        val l = line(id) ?: return
        capture = null
        viewModelScope.launch {
            sharePhoto(seeder.photograph(l, changedLook = l.refillAlert && draft.isDemo))
            repo.audit(Actor.PHARMACIST, "PILL_DRAWING_USED", "drug" to l.drug?.name)
            refresh()
        }
    }

    /** Draws every strip that can be drawn and sends each new one through Mirror Check. */
    fun refresh() {
        mirrorJob?.cancel()
        mirrorJob = viewModelScope.launch {
            for (id in draft.lines.map { it.id }) {
                var l = line(id) ?: continue
                if (!l.complete || l.pillPhoto.isBlank()) continue
                if (l.strip.isBlank()) { l = app.ops.renderStrip(l, Totem.of(draft.totem)); merge(id) { it.copy(strip = l.strip, mirrorOk = null) } }
                if (line(id)?.mirrorOk == null) { val m = app.ops.mirror(l, lang = patientLanguage); merge(id) { it.copy(mirrorOk = m.mirrorOk, mirrorEngine = m.mirrorEngine, mirrorReport = m.mirrorReport) } }
            }
        }
    }

    /** Applies a background result to the newest version of a line, so edits made meanwhile are kept. */
    private fun merge(id: String, f: (PlanLine) -> PlanLine) { line(id)?.let { put(f(it)) } }

    fun rerunMirror() { planted = null; setLines { it.map { l -> l.copy(mirrorOk = null) } }; refresh() }

    /** Paints one scene wrongly on purpose and shows that Mirror Check refuses it. The real plan is untouched. */
    fun plantError() {
        val l = draft.lines.firstOrNull { it.freq == Freq.WEEKLY && it.strip.isNotBlank() } ?: draft.lines.firstOrNull { it.strip.isNotBlank() } ?: return
        work("Checking a deliberately wrong picture", "வேண்டுமென்றே தவறான படத்தைச் சோதிக்கிறது") {
            val wrong = if (l.freq == Freq.WEEKLY) l.copy(freq = Freq.DAILY) else l.copy(meal = if (l.meal == Meal.BEFORE_FOOD) Meal.AFTER_FOOD else Meal.BEFORE_FOOD)
            val bad = app.ops.renderStrip(wrong, Totem.of(draft.totem)).strip
            val r = app.ops.mirror(l, bad, lang = patientLanguage)
            File(bad).delete()
            planted = if (r.mirrorOk == false) Message("Caught. ${l.drug?.name}: ${r.mirrorReport}", "பிடிபட்டது. ${l.drug?.name}: ${r.mirrorReport}")
            else Message("Not caught. Do not rely on Mirror Check for this strip.", "பிடிபடவில்லை. இந்தப் படத்துக்கு Mirror Check-ஐ நம்ப வேண்டாம்.", true)
        }
    }

    fun exportSticker(id: String) {
        val l = line(id) ?: return
        viewModelScope.launch {
            val pill = repo.loadBitmap(l.pillPhoto) ?: return@launch
            val bmp = ImageCompositor.sticker(app.ops.spec(l, Totem.of(draft.totem), pill))
            val name = "thirai-sticker-${System.currentTimeMillis()}.png"
            if (Build.VERSION.SDK_INT >= 29) runCatching {
                val uri = app.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name); put(MediaStore.Images.Media.MIME_TYPE, "image/png"); put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/THIRAI")
                })
                if (uri != null) app.contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                message = Message("Sticker saved to Pictures/THIRAI", "ஸ்டிக்கர் Pictures/THIRAI-இல் சேமிக்கப்பட்டது")
            }
            share(name, "image/png") { f -> f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
            repo.audit(Actor.PHARMACIST, "STICKER_EXPORTED", "drug" to l.drug?.name)
        }
    }

    fun exportAudit() = viewModelScope.launch {
        val arr = JSONArray()
        repo.db.audit().all().forEach { arr.put(JSONObject().put("id", it.id).put("at", java.time.Instant.ofEpochMilli(it.at).toString()).put("actor", it.actor.name).put("action", it.action).put("data", JSONObject(it.json))) }
        share("thirai-audit.json", "application/json") { it.writeText(arr.toString(2)) }
    }

    private fun share(name: String, type: String, write: (File) -> Unit) {
        val f = File(app.cacheDir, "shared").apply { mkdirs() }.resolve(name).also(write)
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.files", f)
        app.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    // ---- Bag and refill ----------------------------------------------------------------------------------------

    fun bagPhoto(b: Bitmap) {
        draft = draft.copy(bag = b)
        if (!hasGemini) { message = Message("Photo kept. Count the tablets by hand.", "புகைப்படம் சேமிக்கப்பட்டது. மாத்திரைகளைக் கையால் எண்ணவும்."); return }
        work("Counting the bag", "பையை எண்ணுகிறது") {
            val lines = draft.lines.filter { it.complete }.distinctBy { it.drug!!.id }
            val refs = lines.mapNotNull { l -> repo.loadBitmap(l.pillPhoto)?.let { l.drug!!.name to flat(it) } }
            if (refs.size != lines.size) { message = Message("Photograph every tablet first.", "முதலில் எல்லா மாத்திரையையும் படமெடுக்கவும்.", true); return@work }
            val out = app.gemini.countBag(b, refs)
            repo.audit(Actor.AI, "BAG_COUNT", "model" to app.gemini.model, "result" to out.toString())
            out.forEach { r -> lines.getOrNull(r.index)?.let { l ->
                putTablet(l) { it.copy(bagCount = r.count, bagLookOk = r.looksSame) }
                if (r.looksSame == false && !l.photoIsDrawing) flagRefill(l.id)
            } }
            if (out.any { it.count == null }) message = Message("Some tablets could not be counted. Count those by hand.", "சில மாத்திரைகளை எண்ண முடியவில்லை. கையால் எண்ணவும்.", true)
        }
    }

    private fun flat(b: Bitmap): Bitmap = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888).also {
        val c = android.graphics.Canvas(it); c.drawColor(android.graphics.Color.rgb(90, 100, 106)); c.drawBitmap(b, 0f, 0f, null)
    }

    fun setBagCount(id: String, n: Int) { line(id)?.let { l -> putTablet(l) { it.copy(bagCount = n.coerceAtLeast(0)) } } }

    fun countedByHand() {
        setLines { it.map { l -> l.copy(bagCount = if (l.complete) bagNeed(l) else null) } }
        viewModelScope.launch { repo.audit(Actor.PHARMACIST, "BAG_COUNTED_BY_HAND", "counts" to draft.lines.distinctBy { it.drug?.id ?: it.id }.joinToString { "${it.drug?.name}: ${it.bagCount}" }) }
    }

    /** A new maker's tablet looks different: old picture and old teach-back no longer count. */
    private fun flagRefill(id: String) {
        val l = line(id) ?: return
        putTablet(l) { it.copy(previousLook = it.look.ifBlank { it.previousLook }, refillAlert = true, pillPhoto = "", strip = "", mirrorOk = null, teachBack = TeachBack.NOT_DONE) }
        setLines { all -> all.map { if (it.sceneType == l.sceneType) it.copy(teachBack = TeachBack.NOT_DONE) else it } }
        viewModelScope.launch { raiseRefill(l) }
    }

    private suspend fun raiseRefill(l: PlanLine) = repo.raise(Patient(id = draft.patientId, name = draft.name.ifBlank { "Patient" }, totem = draft.totem), Issue.REFILL_GUARD, l.drug?.name.orEmpty(), draft.isDemo)

    fun simulateRefill() = viewModelScope.launch {
        if (draft.lines.none { it.pillPhoto.isNotBlank() }) { val p = seeder.ensureActive(); openRefill(p.id, keepPhotos = true).join() }
        val l = draft.lines.firstOrNull { it.pillPhoto.isNotBlank() } ?: return@launch
        flagRefill(l.id); tab = Tab.COUNTER; step = Step.CHECK
    }

    /** Reopens a patient's plan for a refill. Every tablet is photographed again and compared with last time. */
    fun openRefill(pid: Long, keepPhotos: Boolean = false) = viewModelScope.launch {
        val p = repo.db.patients().get(pid) ?: return@launch
        val lines = repo.db.doses().activeFor(pid).map { d ->
            PlanLine(rxText = d.rxText, drug = app.catalog.get(d.drugId), count = d.doseCount, slot = d.slot, meal = d.meal, freq = d.freq, weekday = d.weekday, days = d.durationDays,
                badge = d.badge, previousLook = d.lookSignature, look = if (keepPhotos) d.lookSignature else "", pillPhoto = if (keepPhotos) d.pillPhoto else "", strip = if (keepPhotos) d.strip else "", teachBack = d.teachBack.takeIf { it == TeachBack.PASSED } ?: TeachBack.NOT_DONE, voiceNote = d.voiceNote)
        }
        sent = null; planted = null
        val guardian = repo.db.accounts().guardianFor(p.id)?.name.orEmpty()
        draft = Draft(p.id, p.name, p.totem, p.familyPhone, p.isDemo, guardian, null, if (p.isDemo) RxSource.DEMO else RxSource.HAND, lines, null, System.currentTimeMillis(), p.language)
        tab = Tab.COUNTER; step = Step.CHECK
        refresh()
    }

    // ---- Teach-back --------------------------------------------------------------------------------------------

    /** One representative line per kind of picture. */
    fun scenes(): List<PlanLine> = draft.lines.filter { it.complete }.distinctBy { it.sceneType }
    fun nextScene(): PlanLine? = scenes().firstOrNull { it.teachBack == TeachBack.NOT_DONE }

    suspend fun grade(l: PlanLine, answer: String): Grade {
        val badges = draft.lines.filter { it.sceneType == l.sceneType }.map { it.badge }.toSet()
        var g = TeachBackGrader.grade(answer, l.meal!!, l.count!!, badges, badgeNear(l.look))
        var by = "rules"
        if (g == Grade.DONT_KNOW && answer.isNotBlank() && hasGemini) try { g = app.gemini.gradeAnswer(answer, l.meal, l.count, patientLanguage.englishName); by = app.gemini.model } catch (_: GeminiException) { }
        repo.audit(Actor.AI, "TEACH_BACK", "scene" to l.sceneType, "language" to draft.language, "answer" to answer, "grade" to g.name, "by" to by)
        return g
    }

    private fun badgeNear(look: String): com.thirai.app.data.Badge? {
        val (r, g, b) = look.split(",").mapNotNull { it.toDoubleOrNull()?.toInt() }.takeIf { it.size >= 3 } ?: return null
        val hsv = FloatArray(3).also { android.graphics.Color.RGBToHSV(r, g, b, it) }
        if (hsv[1] < 0.25f) return null
        return when (hsv[0]) {
            in 35f..70f -> com.thirai.app.data.Badge.YELLOW_TRIANGLE; in 70f..170f -> com.thirai.app.data.Badge.EMERALD_DIAMOND
            in 170f..255f -> com.thirai.app.data.Badge.BLUE_CIRCLE; in 255f..320f -> com.thirai.app.data.Badge.VIOLET_HEXAGON; else -> com.thirai.app.data.Badge.RED_SQUARE
        }
    }

    fun teachBackDone(sceneType: String, result: TeachBack) = setLines { all -> all.map { if (it.sceneType == sceneType) it.copy(teachBack = result) else it } }

    // ---- Gates and Send ----------------------------------------------------------------------------------------

    /** The bottom bar is a guide, not a dead button: it opens the next unfinished thing. */
    fun go(b: Blocker) {
        step = b.step
        when (b.act) {
            Act.SHOW -> focus = b.lineId
            Act.RX -> capture = Capture.Rx
            Act.EDIT -> editing = b.lineId
            Act.PHOTO -> b.lineId?.let { capture = Capture.Pill(it) }
            Act.TEACH -> teaching = nextScene()?.id
        }
    }

    fun alerts() = SafetyEngine.check(draft.lines)

    /** Everything still standing between this plan and the patient, in the order the pharmacist should do it. */
    fun blockers(): List<Blocker> = buildList {
        val d = draft
        if (d.name.isBlank()) add(Blocker(Step.CAPTURE, "Enter the patient's name", "நோயாளியின் பெயரை எழுதவும்"))
        if (d.guardianName.isBlank()) add(Blocker(Step.CAPTURE, "Enter the guardian's name", "பாதுகாவலர் பெயரை எழுதவும்"))
        if (d.lines.isEmpty()) add(Blocker(Step.CAPTURE, "Photograph the prescription", "மருந்துச் சீட்டைப் படமெடுக்கவும்", Act.RX))
        alerts().forEach { add(Blocker(Step.CHECK, if (it.severity == Severity.RED) "Fix the red safety alert" else "Tick the amber warning", if (it.severity == Severity.RED) "சிவப்பு எச்சரிக்கையைச் சரிசெய்யவும்" else "தொகுதி எண்ணைச் சரிபார்க்கவும்")) }
        for (l in d.lines) {
            val n = l.drug?.name ?: l.rxText.ifBlank { "New medicine" }
            if (!l.complete || l.flags.values.any { it.flag == Flag.RED }) add(Blocker(Step.CHECK, "Complete $n", "$n: விவரங்களை நிரப்பவும்", Act.EDIT, l.id))
            else if (l.flags.isNotEmpty()) add(Blocker(Step.CHECK, "Confirm $n", "$n: உறுதிசெய்யவும்", Act.EDIT, l.id))
            else if (l.pillPhoto.isBlank()) add(Blocker(Step.CHECK, "Photograph $n", "$n: மாத்திரையைப் படமெடுக்கவும்", Act.PHOTO, l.id))
            else if (!l.signed) add(Blocker(Step.CHECK, "Tick $n", "$n: சரி என்று குறிக்கவும்", Act.SHOW, l.id))
        }
        for (l in d.lines.filter { it.complete }) {
            if (l.bagCount == null) add(Blocker(Step.PROVE, "Count the bag", "பையை எண்ணவும்"))
            else if (l.bagCount != bagNeed(l)) add(Blocker(Step.PROVE, "Bag count is wrong for ${l.drug!!.name}", "${l.drug.name}: எண்ணிக்கை தவறு"))
        }
        if (d.lines.any { it.complete && it.pillPhoto.isNotBlank() && it.mirrorOk != true })
            add(if (d.lines.any { it.mirrorOk == false }) Blocker(Step.PROVE, "Mirror Check found a difference", "Mirror Check வேறுபாடு கண்டது") else Blocker(Step.PROVE, "Mirror Check is running", "Mirror Check நடக்கிறது"))
        if (d.lines.isNotEmpty() && nextScene() != null) add(Blocker(Step.PROVE, "Do the teach-back", "திருப்பிச் சொல்லும் சோதனை", Act.TEACH))
    }.distinct()

    fun send() {
        if (blockers().isNotEmpty()) return
        val d = draft
        val seconds = ((System.currentTimeMillis() - (d.startedAt ?: System.currentTimeMillis())) / 1000).toInt()
        work("Saving pictures, voice and alarms", "படங்கள், குரல், அலாரம் சேமிக்கிறது") {
            val pid = app.ops.send(Patient(id = d.patientId, name = d.name.trim(), totem = d.totem, familyPhone = d.familyPhone, isDemo = d.isDemo, language = d.language), d.lines, seconds)
            repo.db.attention().resolveAll(0, Issue.REFILL_GUARD, System.currentTimeMillis())
            val g = repo.db.accounts().guardianFor(pid)
            if (g == null) guardianSetup = GuardianSetup(pid, d.guardianName.trim(), d.familyPhone.trim())
            else repo.db.accounts().update(g.copy(name = d.guardianName.trim(), phone = d.familyPhone.trim()))
            val done = Sent(d.name, seconds, d.lines.count { it.teachBack == TeachBack.VOICE_LED })
            reset(); sent = done
        }
    }

    /** The guardian chose a PIN on the pharmacist's screen. The pharmacist stays signed in. */
    fun createGuardian(username: String, pin: String) {
        val g = guardianSetup ?: return
        work("Saving the guardian", "பாதுகாவலரைச் சேமிக்கிறது") {
            when (val c = app.accounts.create(com.thirai.app.data.Role.GUARDIAN, g.name, username, g.phone, pin, g.patientId)) {
                is com.thirai.app.auth.Created.Ok -> guardianSetup = null
                // Back to the username, with the reason on screen.
                is com.thirai.app.auth.Created.Refused -> guardianSetup = g.copy(problem = c.problem)
            }
        }
    }

    fun skipGuardian() {
        val g = guardianSetup ?: return
        guardianSetup = null
        viewModelScope.launch { repo.audit(Actor.PHARMACIST, "GUARDIAN_PIN_SKIPPED", "patient" to g.patientId) }
    }

    // ---- Stage controls ----------------------------------------------------------------------------------------

    fun loadDemo() = work("Loading the demo plan", "டெமோ திட்டம் ஏற்றப்படுகிறது") {
        reset(); tab = Tab.COUNTER
        val p = seeder.patient()
        val existing = repo.db.patients().all().firstOrNull { it.isDemo }
        draft = Draft(existing?.id ?: 0, p.name, p.totem, "", true, seeder.guardianName(), seeder.prescription(), RxSource.DEMO, emptyList(), null, System.currentTimeMillis())
        val lines = seeder.mergedPlan().map { seeder.photograph(it) }
        draft = draft.copy(lines = lines)
        step = Step.CHECK
        repo.audit(Actor.SYSTEM, "DEMO_LOADED", "lines" to lines.size)
        refresh()
    }

    val canShowCard get() = app.scheduler.canShowCard()

    fun stopAllDoses() = work("Stopping all doses", "எல்லா மருந்து நேரங்களையும் நிறுத்துகிறது") {
        app.scheduler.stopAll()
        message = Message("All doses stopped. This phone will not ring until you send a new plan or use a stage control.", "எல்லாம் நிறுத்தப்பட்டது. புதிய திட்டம் அனுப்பும் வரை இந்த போன் ஒலிக்காது.")
    }

    fun fire(slot: Slot) {
        if (canShowCard) fireNow(slot)
        else { tab = Tab.SETUP; message = Message("The dose card cannot open yet. Allow Notifications and Full-screen dose card here first.", "அட்டை இன்னும் திறக்காது. முதலில் அறிவிப்புகள், முழுத் திரை அட்டை இரண்டையும் அனுமதிக்கவும்.", true) }
    }

    private fun fireNow(slot: Slot) = work("Getting the dose ready", "மருந்து வேளை தயாராகிறது") {
        if (!app.scheduler.fireSoon(slot, 5000)) { seeder.ensureActive(); app.scheduler.fireSoon(slot, 5000) }
        fireCountdown = System.currentTimeMillis() + 5000
    }

    /** Raises a refill alert on the demo plan now, instead of waiting for the last three days of a 30-day course. */
    fun simulateRefillDue() = work("Raising a refill alert", "மருந்து தீரும் எச்சரிக்கை") {
        val p = seeder.ensureActive()
        val d = repo.db.doses().activeFor(p.id).first()
        repo.raise(repo.db.patients().get(p.id) ?: p, Issue.REFILL_DUE, d.drugName, simulated = true)
        tab = Tab.ATTENTION
    }

    fun simulateMisses() = work("Adding a week of sample doses", "மாதிரி வாரம் சேர்க்கப்படுகிறது") { seeder.simulateTwoMisses(); tab = Tab.ATTENTION }

    /** Adds a second brand of a drug already in the plan, to show the duplicate-salt block. */
    fun addDuplicate() {
        val l = draft.lines.firstOrNull { it.drug != null } ?: return
        val alias = l.drug!!.aliases.lastOrNull { !l.rxText.contains(it, true) } ?: return
        setLines { DualRead.assignBadges(it + PlanLine(rxText = "T. ${alias.replaceFirstChar(Char::uppercase)} ${l.drug.strength.toInt()}", drug = l.drug, count = l.count ?: 1f, slot = l.slot ?: Slot.MORNING, meal = l.meal ?: Meal.AFTER_FOOD, freq = l.freq ?: Freq.DAILY, days = l.days ?: 30, weekday = l.weekday)) }
        tab = Tab.COUNTER; step = Step.CHECK
    }

    fun resolve(id: Long) = viewModelScope.launch { repo.db.attention().resolve(id, System.currentTimeMillis()); repo.audit(Actor.PHARMACIST, "ATTENTION_RESOLVED", "id" to id) }
}
