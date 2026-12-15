package com.thirai.app

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.thirai.app.data.Slot
import com.thirai.app.demo.OfflineDemoSeeder
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Needs an unlocked screen. Drives the real card through the real scheduler. */
@RunWith(AndroidJUnit4::class)
class DoseCardTest {
    private val ins = InstrumentationRegistry.getInstrumentation()
    private val ui = ins.uiAutomation
    private val app = ins.targetContext.thirai

    private fun nodes(n: AccessibilityNodeInfo?): List<AccessibilityNodeInfo> = if (n == null) emptyList() else listOf(n) + (0 until n.childCount).flatMap { nodes(n.getChild(it)) }
    private fun words(): List<String> { ui.serviceInfo = ui.serviceInfo /* drops the stale node cache */; return nodes(ui.rootInActiveWindow).filter { it.packageName == "com.thirai.app" }.mapNotNull { it.text?.toString() }.filter { it.isNotBlank() } }

    private fun threeFingers() {
        val t = SystemClock.uptimeMillis()
        val p = Array(3) { i -> MotionEvent.PointerProperties().apply { id = i; toolType = MotionEvent.TOOL_TYPE_FINGER } }
        val c = Array(3) { i -> MotionEvent.PointerCoords().apply { x = 250f + i * 280; y = 1000f; pressure = 1f; size = 1f } }
        fun send(action: Int, n: Int) = MotionEvent.obtain(t, SystemClock.uptimeMillis(), action, n, p, c, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0).also { ui.injectInputEvent(it, true) }
        fun at(i: Int) = i shl MotionEvent.ACTION_POINTER_INDEX_SHIFT
        send(MotionEvent.ACTION_DOWN, 1); send(MotionEvent.ACTION_POINTER_DOWN or at(1), 2); send(MotionEvent.ACTION_POINTER_DOWN or at(2), 3)
        send(MotionEvent.ACTION_POINTER_UP or at(2), 3); send(MotionEvent.ACTION_POINTER_UP or at(1), 2); send(MotionEvent.ACTION_UP, 1)
    }

    @Test fun cardHasNoWordsUntilThreeFingersFlipIt() {
        runBlocking { OfflineDemoSeeder(app).ensureActive(); assertTrue(app.scheduler.fireSoon(Slot.MORNING, 1500)) }
        // Started the way the notification does it, because a background test may not open activities by itself.
        SystemClock.sleep(3500)
        ui.executeShellCommand("am start -n com.thirai.app/.counter.MainActivity").close(); SystemClock.sleep(2500)
        runBlocking { app.scheduler.tick(reshow = true) }; SystemClock.sleep(3000)
        assertEquals(emptyList<String>(), words())
        threeFingers(); SystemClock.sleep(1500)
        assertTrue(words().toString(), words().contains("X-Ray"))
        ui.executeShellCommand("screencap -p /sdcard/Download/xray.png").close(); SystemClock.sleep(2000)
        threeFingers(); SystemClock.sleep(1500)
        assertEquals(emptyList<String>(), words())
        runBlocking { app.scheduler.due().forEach { app.scheduler.taken(it) }; assertTrue(app.scheduler.due().isEmpty()) }
    }
}
