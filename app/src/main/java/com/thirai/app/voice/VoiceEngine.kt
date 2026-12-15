package com.thirai.app.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.thirai.app.BuildConfig
import com.thirai.app.R
import com.thirai.app.data.Meal
import com.thirai.app.data.Prefs
import com.thirai.app.imaging.Totem
import com.thirai.app.lang.Language
import com.thirai.app.lang.Languages
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/**
 * Every line is turned into a sound file at the counter and only played back at home, so a dose never waits for a network.
 * Order of preference: ElevenLabs, the phone's own voice for the patient's language, the Tamil clip shipped in the app,
 * synthesised notes. Every cached file name carries the language code, so two patients in two languages never share a clip.
 */
class VoiceEngine(context: Context) {
    private val app = context.applicationContext
    private val prefs = Prefs(app)
    private val dir = File(app.filesDir, "voice").apply { mkdirs() }
    private var player: MediaPlayer? = null

    data class Clip(val path: String, val source: String)

    suspend fun doseClip(meal: Meal, count: Float, lang: Language = Languages.tamil): Clip {
        val raw = if (lang.code != Languages.TAMIL) null else when (meal to count) {
            (Meal.BEFORE_FOOD to 1f) -> R.raw.ta_before_1
            (Meal.AFTER_FOOD to 1f) -> R.raw.ta_after_1
            (Meal.BEFORE_FOOD to 0.5f) -> R.raw.ta_before_half
            (Meal.AFTER_FOOD to 0.5f) -> R.raw.ta_after_half
            (Meal.BEFORE_FOOD to 2f) -> R.raw.ta_before_2
            (Meal.AFTER_FOOD to 2f) -> R.raw.ta_after_2
            else -> null
        }
        return clip(lang, "${meal.name.lowercase()}_${(count * 10).toInt()}", VoiceLines.dose(meal, count, lang), raw, meal == Meal.BEFORE_FOOD)
    }

    suspend fun questionClip(lang: Language = Languages.tamil): Clip =
        clip(lang, "question", lang.question, if (lang.code == Languages.TAMIL) R.raw.ta_question else null, true)
    suspend fun ateQuestionClip(lang: Language = Languages.tamil): Clip = clip(lang, "ate_question", lang.ateQuestion, null, false)
    suspend fun feelingClip(lang: Language = Languages.tamil): Clip = clip(lang, "feeling_question", lang.feelingQuestion, null, false)

    private suspend fun clip(lang: Language, key: String, text: String, raw: Int?, before: Boolean): Clip = withContext(Dispatchers.IO) {
        val name = "${lang.code}-$key"
        val key = prefs.elevenKey
        val eleven = File(dir, "$name-eleven.mp3")
        if (eleven.length() > 2000) return@withContext Clip(eleven.path, "ElevenLabs")
        if (key.isNotBlank() && elevenLabs(text, key, eleven)) return@withContext Clip(eleven.path, "ElevenLabs")
        val tts = File(dir, "$name-tts.wav")
        if (tts.length() > 8000 || deviceVoice(text, lang.ttsLocale, tts)) return@withContext Clip(tts.path, "Phone ${lang.englishName} voice")
        if (raw != null) {
            val f = File(dir, "$name-clip.m4a")
            if (f.length() == 0L) app.resources.openRawResource(raw).use { i -> f.outputStream().use { i.copyTo(it) } }
            return@withContext Clip(f.path, "Built-in clip")
        }
        Clip(AudioSynth.speechSubstitute(File(dir, "$name-tone.wav"), before).path, "Tones only")
    }

    private fun elevenLabs(text: String, key: String, out: File): Boolean = try {
        val body = JSONObject().put("text", text).put("model_id", "eleven_multilingual_v2")
            .put("voice_settings", JSONObject().put("stability", 0.6).put("similarity_boost", 0.8))
        val req = Request.Builder().url("https://api.elevenlabs.io/v1/text-to-speech/${BuildConfig.ELEVENLABS_VOICE_ID}?output_format=mp3_44100_128")
            .header("xi-api-key", key).post(body.toString().toRequestBody("application/json".toMediaType())).build()
        http.newCall(req).execute().use { r ->
            val bytes = if (r.isSuccessful) r.body?.bytes() else null
            if (bytes != null && bytes.size > 2000) { out.writeBytes(bytes); true } else { Log.w(TAG, "ElevenLabs HTTP ${r.code}"); false }
        }
    } catch (e: Exception) { Log.w(TAG, "ElevenLabs unavailable: ${e.javaClass.simpleName}"); false }

    private suspend fun deviceVoice(text: String, locale: Locale, out: File): Boolean {
        val ready = CompletableDeferred<Boolean>()
        val tts = withContext(Dispatchers.Main) { TextToSpeech(app) { ready.complete(it == TextToSpeech.SUCCESS) } }
        try {
            if (withTimeoutOrNull(4000) { ready.await() } != true) return false
            if (tts.setLanguage(locale) < TextToSpeech.LANG_AVAILABLE) return false
            tts.setSpeechRate(0.85f)
            val tmp = File(out.path + ".tmp")
            val ok = withTimeoutOrNull(8000) {
                suspendCancellableCoroutine { k ->
                    tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(id: String?) = Unit
                        override fun onDone(id: String?) { if (k.isActive) k.resume(true) }
                        @Deprecated("Deprecated in Java") override fun onError(id: String?) { if (k.isActive) k.resume(false) }
                        override fun onError(id: String?, code: Int) { if (k.isActive) k.resume(false) }
                    })
                    if (tts.synthesizeToFile(text, Bundle(), tmp, "thirai") != TextToSpeech.SUCCESS && k.isActive) k.resume(false)
                }
            } == true && tmp.length() > 8000
            if (ok) tmp.renameTo(out) else tmp.delete()
            return ok
        } finally { tts.shutdown() }
    }

    fun chime(totem: Totem): String {
        val f = File(dir, "chime-${totem.name.lowercase()}.wav")
        if (f.length() == 0L) AudioSynth.twoNote(f, totem.lowHz, totem.highHz)
        return f.path
    }

    /** Plays a file to the end. [onProgress] runs 0..1 and drives the karaoke glow. Alarm stream is heard even when the phone is on silent. */
    suspend fun play(path: String, alarm: Boolean, onProgress: (Float) -> Unit = {}) = withContext(Dispatchers.Main) {
        stop()
        val mp = MediaPlayer()
        player = mp
        try {
            mp.setAudioAttributes(AudioAttributes.Builder()
                .setUsage(if (alarm) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            mp.setDataSource(path)
            mp.prepare()
            val total = mp.duration.coerceAtLeast(1)
            var done = false
            mp.setOnCompletionListener { done = true }
            mp.start()
            var waited = 0
            while (!done && player === mp && waited < total + 1500) {
                onProgress((mp.currentPosition.toFloat() / total).coerceIn(0f, 1f))
                delay(40); waited += 40
            }
        } catch (e: Exception) {
            Log.w(TAG, "Playback failed: ${e.javaClass.simpleName}")
        } finally {
            if (player === mp) player = null
            mp.release()
        }
    }

    fun stop() { player = null }

    companion object {
        private const val TAG = "ThiraiVoice"
        private val http = OkHttpClient.Builder().connectTimeout(6, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build()
    }
}
