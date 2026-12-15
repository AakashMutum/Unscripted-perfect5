package com.thirai.app.alarm

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.util.Log

/** Puts the dose scene on the system lock screen and takes it down again. Phones that forbid this still get the dose card. */
class LockWallpaper(private val context: Context) {
    private val sp = context.getSharedPreferences("wallpaper", Context.MODE_PRIVATE)

    fun show(path: String) {
        if (sp.getString("current", null) == path) return
        runCatching {
            val wm = WallpaperManager.getInstance(context)
            if (!wm.isSetWallpaperAllowed) return
            val bmp = BitmapFactory.decodeFile(path) ?: return
            wm.setBitmap(padded(bmp), null, true, WallpaperManager.FLAG_LOCK)
            sp.edit().putString("current", path).apply()
        }.onFailure { Log.w("ThiraiWallpaper", "Lock wallpaper not changed", it) }
    }

    /** Pixel phones enlarge a still wallpaper by about a tenth and crop the edges, so leave that much room around the scene. */
    private fun padded(scene: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(scene.width, scene.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(scene.getPixel(4, scene.height / 2))
        c.scale(0.91f, 0.91f, scene.width / 2f, scene.height / 2f)
        c.drawBitmap(scene, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }

    /** Removing our lock image lets Android fall back to the phone's normal wallpaper. */
    fun clear() {
        if (sp.getString("current", null) == null) return
        runCatching { WallpaperManager.getInstance(context).clear(WallpaperManager.FLAG_LOCK) }
            .onFailure { Log.w("ThiraiWallpaper", "Lock wallpaper not cleared", it) }
        sp.edit().remove("current").apply()
    }
}
