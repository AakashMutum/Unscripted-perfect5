package com.thirai.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.thirai.app.thirai
import kotlinx.coroutines.launch

class DoseAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = runTick(context, reshow = false)
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // The receiver is exported for the system; ignore anything that is not one of the expected broadcasts.
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> runTick(context, reshow = true)
            Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> runTick(context, reshow = false)
        }
    }
}

private fun BroadcastReceiver.runTick(context: Context, reshow: Boolean) {
    val pending = goAsync()
    val app = context.thirai
    app.scope.launch {
        try { app.scheduler.tick(reshow) } finally { pending.finish() }
    }
}
