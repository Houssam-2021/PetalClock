package com.blurify.clockwall

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * The fingerprint effect, Petal Clock's own designs, in four looks ([STYLE_BLOOM] and the others below).
 *
 * Bloom: five thin glowing petal outlines sit around the fingerprint icon, leaning into a swirl, turning slowly and
 * breathing. When the phone unlocks the bud blooms: the petals straighten, open out across the screen and fade, with a
 * soft light wash inside them, while the wallpaper blurs into the home screen behind them.
 * Standard: a plain soft white ring that breathes, and grows out and fades on unlock. Neutral, so it suits any colours.
 * Orbit: a ring of small dots chasing each other around the icon, which spread outward on unlock.
 * Rays: fine rays of light around the icon that twinkle, and shoot outward on unlock.
 * Every look ends with a brief glow at the heart on unlock.
 *
 * Plain canvas drawing plus one blur for the glow, so it runs on every supported Android version.
 */
internal class PetalBloomFx {
    private val unit = Path().apply {
        // one petal: base at the origin, rounded tip at (1, 0), half-width about 1 (scaled by the width ratio)
        moveTo(0f, 0f)
        cubicTo(0.22f, -0.95f, 0.80f, -1.05f, 1f, 0f)
        cubicTo(0.80f, 1.05f, 0.22f, 0.95f, 0f, 0f)
        close()
    }
    private val petal = Path()
    private val m = Matrix()
    private val shaderM = Matrix()

    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        color = Color.rgb(235, 243, 255)
    }
    private val washShader = RadialGradient(
        0f, 0f, 1f, intArrayOf(Color.argb(51, 150, 190, 255), Color.argb(255, 200, 225, 255)), null, Shader.TileMode.CLAMP
    )
    private val wash = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = washShader }
    private val flashShader = RadialGradient(
        0f, 0f, 1f, intArrayOf(Color.argb(255, 225, 238, 255), Color.argb(0, 225, 238, 255)), null, Shader.TileMode.CLAMP
    )
    private val flash = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = flashShader }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(235, 243, 255) }

    private val glowNode = RenderNode("bloom glow")
    private val sharpNode = RenderNode("bloom")

    fun setSize(w: Int, h: Int) {
        glowNode.setPosition(0, 0, w, h)
        sharpNode.setPosition(0, 0, w, h)
    }

    /** Whether [draw] has anything to show for this unlock time ([unlockT] < 0: not unlocking). */
    fun visible(alpha: Float, unlockT: Float) = alpha > 0.003f && unlockT < END

    /**
     * Draws the bud centred on ([cx], [cy]) with petal length [r] px.
     * [alpha]: overall opacity, [unlockT]: seconds since the unlock began (< 0 on the lock screen),
     * [time]: a running clock in seconds for the slow turn, [px]: pixels per reference unit,
     * [glow]: the blur for the glow pass, chosen by the caller for [glowSigma].
     */
    fun draw(c: Canvas, w: Int, h: Int, cx: Float, cy: Float, r: Float, alpha: Float, unlockT: Float, time: Float,
             px: Float, style: Int, glow: (Float) -> RenderEffect?) {
        if (!visible(alpha, unlockT)) return
        val unlocking = unlockT >= 0f
        val open = if (unlocking) easeOut(unlockT / 0.42f) else 0f
        val lineA = if (unlocking) alpha * (1f - smooth(unlockT / 0.40f)) else alpha
        val washA = alpha * if (unlocking) 0.10f + 0.16f * sin(PI.toFloat() * min(unlockT / 0.48f, 1f)) else 0.10f
        val breathe = 1f + 0.035f * sin(time * 2f * PI.toFloat() / 3.2f)

        stroke.strokeWidth = (1.3f + 1.2f * open) * px
        stroke.alpha = (0.85f * lineA * 255f).toInt().coerceIn(0, 255)
        wash.alpha = (washA * 255f).toInt().coerceIn(0, 255)

        for (node in arrayOf(glowNode, sharpNode)) {
            val rc = node.beginRecording(w, h)
            when (style) {
                STYLE_STANDARD -> ring(rc, cx, cy, r, open, lineA, washA, time)
                STYLE_ORBIT -> orbit(rc, cx, cy, r, open, lineA, time, px)
                STYLE_RAYS -> rays(rc, cx, cy, r, open, lineA, time, px)
                else -> petals(rc, cx, cy, r * breathe * (1f + 7.5f * open), open, time)
            }
            node.endRecording()
        }
        glowNode.setRenderEffect(glow(5f + 10f * open))
        c.drawRenderNode(glowNode)
        c.drawRenderNode(sharpNode)

        // a soft flash at the heart as it opens
        if (unlocking) {
            val fa = 0.45f * alpha * (1f - smooth(unlockT / 0.30f))
            if (fa > 0.003f) {
                val fr = r * (1.2f + 3f * open)
                shaderM.setScale(fr, fr)
                shaderM.postTranslate(cx, cy)
                flashShader.setLocalMatrix(shaderM)
                flash.alpha = (fa * 255f).toInt().coerceIn(0, 255)
                c.drawCircle(cx, cy, fr, flash)
            }
        }
    }

    private fun petals(rc: Canvas, cx: Float, cy: Float, len: Float, open: Float, time: Float) {
        val wr = 0.30f + 0.12f * open
        val spin = time * 360f / 40f + 34f * open
        val lean = 12.6f * (1f - open)   // degrees: the petals lean into a swirl while closed
        shaderM.setScale(len, len)
        shaderM.postTranslate(cx, cy)
        washShader.setLocalMatrix(shaderM)
        for (i in 0 until PETALS) {
            m.setScale(len, len * wr)
            m.postRotate(spin + i * 360f / PETALS - 90f + lean)
            m.postTranslate(cx, cy)
            unit.transform(m, petal)
            if (wash.alpha > 0) rc.drawPath(petal, wash)
            if (stroke.alpha > 0) rc.drawPath(petal, stroke)
        }
    }

    /** Standard: one soft ring that breathes, and grows out on unlock. */
    private fun ring(rc: Canvas, cx: Float, cy: Float, r: Float, open: Float, lineA: Float, washA: Float, time: Float) {
        val pulse = 0.5f + 0.5f * sin(time * 2f * PI.toFloat() / 3.2f)
        val rr = r * 0.80f * (1f + 0.03f * pulse) * (1f + 8f * open)
        shaderM.setScale(rr, rr)
        shaderM.postTranslate(cx, cy)
        washShader.setLocalMatrix(shaderM)
        val keep = wash.alpha
        wash.alpha = (keep * 0.6f).toInt()
        if (wash.alpha > 0) rc.drawCircle(cx, cy, rr, wash)
        wash.alpha = keep
        val a = stroke.alpha
        stroke.alpha = (a * (0.80f + 0.20f * pulse)).toInt()
        if (stroke.alpha > 0) rc.drawCircle(cx, cy, rr, stroke)
        stroke.alpha = a
    }

    /** Orbit: small dots chasing each other around the icon; they spread outward on unlock. */
    private fun orbit(rc: Canvas, cx: Float, cy: Float, r: Float, open: Float, lineA: Float, time: Float, px: Float) {
        val rr = r * 0.82f * (1f + 5f * open)
        val turn = time / 6f + 0.15f * open          // one lap in 6 s
        for (i in 0 until DOTS) {
            val f = i.toFloat() / DOTS
            val a = 2f * PI.toFloat() * (f + turn)
            // a bright head and a fading tail as they go round
            val tail = (f + time / 2.4f) % 1f
            dot.alpha = (lineA * (0.25f + 0.75f * tail * tail) * 255f).toInt().coerceIn(0, 255)
            if (dot.alpha == 0) continue
            rc.drawCircle(cx + rr * kotlin.math.cos(a), cy + rr * sin(a), (1.6f + 1.4f * tail + 7f * open) * px, dot)
        }
    }

    /** Rays: fine rays of light that twinkle around the icon and shoot outward on unlock. */
    private fun rays(rc: Canvas, cx: Float, cy: Float, r: Float, open: Float, lineA: Float, time: Float, px: Float) {
        val spin = time * 360f / 60f
        val a0 = stroke.alpha
        val w0 = stroke.strokeWidth
        stroke.strokeCap = Paint.Cap.ROUND
        for (i in 0 until RAYS) {
            val ang = (spin + i * 360f / RAYS) * PI.toFloat() / 180f
            val long = i % 2 == 0
            val tw = 0.5f + 0.5f * sin(time * 2f * PI.toFloat() / 2.2f + i * 1.7f)
            val inner = r * (0.42f + 4f * open)
            val outer = r * ((if (long) 0.95f else 0.72f) + 0.08f * tw) * (1f + 9f * open)
            stroke.alpha = (a0 * (0.55f + 0.45f * tw)).toInt()
            stroke.strokeWidth = w0 * (1f + 1.5f * open) * (if (long) 1f else 0.8f)
            val cs = kotlin.math.cos(ang)
            val sn = sin(ang)
            rc.drawLine(cx + inner * cs, cy + inner * sn, cx + outer * cs, cy + outer * sn, stroke)
        }
        stroke.alpha = a0
        stroke.strokeWidth = w0
        stroke.strokeCap = Paint.Cap.BUTT
    }

    private fun smooth(v: Float): Float {
        val x = v.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    private fun easeOut(v: Float) = 1f - (1f - v.coerceIn(0f, 1f)).pow(3)

    companion object {
        const val PETALS = 5
        const val DOTS = 12
        const val RAYS = 12

        const val STYLE_BLOOM = 0
        const val STYLE_STANDARD = 1
        const val STYLE_ORBIT = 2
        const val STYLE_RAYS = 3
        val STYLE_NAMES = arrayOf("Bloom", "Standard", "Orbit", "Rays")
        /** The unlock bloom is over by then (seconds). */
        const val END = 0.56f
    }
}
