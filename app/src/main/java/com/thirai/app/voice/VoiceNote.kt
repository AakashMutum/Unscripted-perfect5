package com.thirai.app.voice

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import java.io.File
import java.util.UUID

/**
 * The pharmacist's own short note for one medicine, in their own voice, played after the fixed sentence.
 * AAC in an .m4a file under the app's voice folder; at most [MAX_MS] long.
 */
class VoiceNote(context: Context) {
    private val app = context.applicationContext
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var startedAt = 0L

    val recording get() = recorder != null

    /** Starts a new recording; [onLimit] runs when the time limit stops it. False when the microphone cannot be used. */
    fun start(onLimit: () -> Unit): Boolean {
        stop()
        val f = File(File(app.filesDir, "voice").apply { mkdirs() }, "note-${UUID.randomUUID()}.m4a")
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(app) else @Suppress("DEPRECATION") MediaRecorder()
        return try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(64_000)
            r.setAudioSamplingRate(44_100)
            r.setMaxDuration(MAX_MS)
            r.setOutputFile(f.path)
            r.setOnInfoListener { _, what, _ -> if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) onLimit() }
            r.prepare()
            r.start()
            recorder = r; file = f; startedAt = System.currentTimeMillis()
            true
        } catch (e: Exception) {
            Log.w(TAG, "Recording failed: ${e.javaClass.simpleName}")
            r.release(); f.delete()
            false
        }
    }

    /** Stops and returns the file and its length in seconds, or null when nothing usable was recorded. */
    fun stop(): Pair<String, Int>? {
        val r = recorder ?: return null
        val f = file
        val seconds = ((System.currentTimeMillis() - startedAt) / 1000).toInt()
        recorder = null; file = null
        val ok = try { r.stop(); true } catch (e: RuntimeException) { false } finally { r.release() }
        if (!ok || f == null || f.length() == 0L) { f?.delete(); return null }
        return f.path to seconds.coerceAtMost(MAX_MS / 1000)
    }

    companion object {
        const val MAX_MS = 15_000
        private const val TAG = "ThiraiNote"
    }
}
