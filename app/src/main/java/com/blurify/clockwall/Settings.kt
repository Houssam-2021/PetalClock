package com.blurify.clockwall

import android.graphics.Color

/** Settings shared by the app screen and the wallpaper. */
internal object Settings {
    /** Clock colours: ints "top" and "bottom" (opaque RGB). */
    const val CLOCK_PREFS = "clock_style"
    /** Fingerprint effect: "enabled", "style" (PetalBloomFx.STYLE_*), "offsetY" (reference px, + is down), "size" (percent). */
    const val FX_PREFS = "fingerprint_fx"

    val defaultTop = Color.rgb(255, 255, 255)
    val defaultBottom = Color.rgb(185, 166, 255)
}
