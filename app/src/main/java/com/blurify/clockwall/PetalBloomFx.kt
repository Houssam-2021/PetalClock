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
 * The fingerprint "bud of light", Petal Clock's own design.
 *
 * On the lock screen five thin glowing petal outlines sit around the fingerprint icon, leaning into a swirl, turning
 * slowly and breathing. When the phone unlocks the bud blooms: the petals straighten, open out across the screen and
 * fade, with a soft light wash inside them and a brief glow at the heart, while the wallpaper blurs into the home
 * screen behind them.
 *
 * Plain canvas paths plus one blur for the glow, so it runs on every supported Android version.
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
             px: Float, glow: (Float) -> RenderEffect?) {
        if (!visible(alpha, unlockT)) return
        val unlocking = unlockT >= 0f
        val open = if (unlocking) easeOut(unlockT / 0.42f) else 0f
        val lineA = if (unlocking) alpha * (1f - smooth(unlockT / 0.40f)) else alpha
        val washA = alpha * if (unlocking) 0.10f + 0.16f * sin(PI.toFloat() * min(unlockT / 0.48f, 1f)) else 0.10f
        val breathe = 1f + 0.035f * sin(time * 2f * PI.toFloat() / 3.2f)
        val len = r * breathe * (1f + 7.5f * open)
        val wr = 0.30f + 0.12f * open
        val spin = time * 360f / 40f + 34f * open
        val lean = 12.6f * (1f - open)   // degrees: the petals lean into a swirl while closed

        stroke.strokeWidth = (1.3f + 1.2f * open) * px
        stroke.alpha = (0.85f * lineA * 255f).toInt().coerceIn(0, 255)
        wash.alpha = (washA * 255f).toInt().coerceIn(0, 255)
        shaderM.setScale(len, len)
        shaderM.postTranslate(cx, cy)
        washShader.setLocalMatrix(shaderM)

        for (node in arrayOf(glowNode, sharpNode)) {
            val rc = node.beginRecording(w, h)
            for (i in 0 until PETALS) {
                m.setScale(len, len * wr)
                m.postRotate(spin + i * 360f / PETALS - 90f + lean)
                m.postTranslate(cx, cy)
                unit.transform(m, petal)
                if (wash.alpha > 0) rc.drawPath(petal, wash)
                if (stroke.alpha > 0) rc.drawPath(petal, stroke)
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

    private fun smooth(v: Float): Float {
        val x = v.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    private fun easeOut(v: Float) = 1f - (1f - v.coerceIn(0f, 1f)).pow(3)

    companion object {
        const val PETALS = 5
        /** The unlock bloom is over by then (seconds). */
        const val END = 0.56f
    }
}
