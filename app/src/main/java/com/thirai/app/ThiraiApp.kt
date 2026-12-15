package com.thirai.app

import android.app.Application
import com.thirai.app.ai.GeminiService
import com.thirai.app.alarm.AlarmScheduler
import com.thirai.app.counter.PlanOps
import com.thirai.app.data.Prefs
import com.thirai.app.data.Repo
import com.thirai.app.safety.DrugCatalog
import com.thirai.app.voice.TamilVoiceEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ThiraiApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val prefs by lazy { Prefs(this) }
    val repo by lazy { Repo(this) }
    val catalog by lazy { DrugCatalog.fromJson(assets.open("drugs.json").bufferedReader().use { it.readText() }) }
    val voice by lazy { TamilVoiceEngine(this) }
    val gemini by lazy { GeminiService { prefs.geminiKey } }
    val scheduler by lazy { AlarmScheduler(this) }
    val ops by lazy { PlanOps(this) }
    val accounts by lazy { com.thirai.app.auth.Accounts(this) }

    override fun onCreate() {
        super.onCreate()
        com.thirai.app.lang.Languages.init(assets)
        scheduler.createChannel()
        com.thirai.app.alarm.GuardianAlert.createChannel(this)
        scope.launch { scheduler.tick() }
    }
}

val android.content.Context.thirai: ThiraiApp get() = applicationContext as ThiraiApp
