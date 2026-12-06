package com.blurify.clockwall

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.HandlerThread

/**
 * A short petal clip stored as numbered WebP frames in assets/[dir]: the lock-screen loop, or the unlock sweep.
 *
 * Frames are decoded one step ahead on a background thread into three reused bitmaps, so the UI thread only ever
 * draws a finished frame and nothing is allocated while it plays. [frame] never blocks: it returns the newest
 * finished frame and asks for the next one.
 */
internal class PetalVideo(private val assets: AssetManager, private val dir: String, private val fps: Float = 24f) {
    private val names: List<String> = try {
        assets.list(dir)?.filter { it.endsWith(".webp") }?.sorted() ?: emptyList()
    } catch (e: Exception) {
        emptyList()
    }
    val count get() = names.size

    private var thread: HandlerThread? = null
    private var worker: Handler? = null
    private val pool = arrayOfNulls<Bitmap>(3)

    @Volatile private var shown: Bitmap? = null   // the frame the UI is drawing
    @Volatile private var ready: Bitmap? = null   // the newest finished frame
    @Volatile private var readyIndex = -1
    @Volatile private var pending = -1            // the frame being decoded
    @Volatile var broken = false
        private set

    /** The first frame, decoded right away, so the wallpaper has petals from its very first draw. */
    fun prime() {
        if (count == 0 || ready != null) return
        decode(0)?.let { ready = it; readyIndex = 0 }
    }

    fun start() {
        if (thread != null || count == 0) return
        thread = HandlerThread("petal video").also { it.start(); worker = Handler(it.looper) }
    }

    /** Stops decoding (screen off, home screen). The newest frame is kept for the next start. */
    fun stop() {
        thread?.quitSafely()
        thread = null
        worker = null
        pending = -1
    }

    fun release() {
        stop()
        shown = null
        ready = null
        for (i in pool.indices) { pool[i]?.recycle(); pool[i] = null }
    }

    /** The frame for [seconds] of playback (looping); also asks for it if it is not decoded yet. */
    fun frame(seconds: Float): Bitmap? {
        if (count == 0) return null
        return frameAt(((seconds * fps).toLong() % count).toInt().let { if (it < 0) it + count else it })
    }

    /** Frame [index] (clamped, for clips that play once); the newest decoded frame until it is ready. */
    fun frameAt(index: Int): Bitmap? {
        if (count == 0 || broken) return null
        val want = index.coerceIn(0, count - 1)
        if (want != readyIndex && pending < 0) request(want)
        shown = ready
        return shown
    }

    private fun request(index: Int) {
        val h = worker ?: return
        pending = index
        h.post {
            val bmp = decode(index)
            if (bmp != null) {
                ready = bmp
                readyIndex = index
            }
            pending = -1
        }
    }

    /** Decodes into a pooled bitmap that is neither on screen nor the newest frame. */
    private fun decode(index: Int): Bitmap? = try {
        val slot = pool.indices.firstOrNull { pool[it] == null || (pool[it] !== shown && pool[it] !== ready) } ?: 0
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inMutable = true
            pool[slot]?.let { inBitmap = it }
        }
        val bmp = assets.open("$dir/${names[index]}").use { BitmapFactory.decodeStream(it, null, opts) }
        if (bmp != null) pool[slot] = bmp
        bmp
    } catch (e: Throwable) {
        broken = true
        null
    }
}
