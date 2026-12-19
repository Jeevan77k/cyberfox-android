package com.cyberfox.bot

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

data class RobotSkin(
    val key: String,
    val label: String,
    val bodyTop: Int,
    val bodyMid: Int,
    val bodyBot: Int,
    val accent: Int,
    val accentGlow: Int,
    val visorTop: Int,
    val visorBot: Int,
    val earOuter: Int,
    val cheek: Int
)

object RobotDesigns {
    val KEYS = listOf("astro_bot", "hover_orb", "cat_bot")
    val LABELS = listOf(
        "Astro Bot (Classic)",
        "Hovering Orb (Sci-Fi)",
        "Mini Mech Cat-Bot"
    )
    fun labelOf(key: String?): String {
        val idx = KEYS.indexOf(key)
        return if (idx >= 0) LABELS[idx] else LABELS.first()
    }
}

object RobotSkins {
    val ALL = listOf(
        RobotSkin(
            key = "arctic_cyan",
            label = "Arctic Cyan (Classic)",
            bodyTop = Color.parseColor("#FFFFFF"),
            bodyMid = Color.parseColor("#E6EEF7"),
            bodyBot = Color.parseColor("#C3D2E3"),
            accent = Color.parseColor("#38BDF8"),
            accentGlow = Color.parseColor("#7DD3FC"),
            visorTop = Color.parseColor("#0F172A"),
            visorBot = Color.parseColor("#020617"),
            earOuter = Color.parseColor("#CBD5E1"),
            cheek = Color.parseColor("#F472B6")
        ),
        RobotSkin(
            key = "sakura_coral",
            label = "Sakura Coral (Cute Pink)",
            bodyTop = Color.parseColor("#FFF9FA"),
            bodyMid = Color.parseColor("#F8E8EE"),
            bodyBot = Color.parseColor("#E3CBD5"),
            accent = Color.parseColor("#FB7185"),
            accentGlow = Color.parseColor("#FDA4AF"),
            visorTop = Color.parseColor("#1E1320"),
            visorBot = Color.parseColor("#09040C"),
            earOuter = Color.parseColor("#E2C5D0"),
            cheek = Color.parseColor("#F43F5E")
        ),
        RobotSkin(
            key = "midnight_neon",
            label = "Midnight Neon (Dark Mint)",
            bodyTop = Color.parseColor("#334155"),
            bodyMid = Color.parseColor("#1E293B"),
            bodyBot = Color.parseColor("#0F172A"),
            accent = Color.parseColor("#34D399"),
            accentGlow = Color.parseColor("#6EE7B7"),
            visorTop = Color.parseColor("#06131A"),
            visorBot = Color.parseColor("#02060B"),
            earOuter = Color.parseColor("#475569"),
            cheek = Color.parseColor("#22D3EE")
        )
    )

    fun byKey(key: String?): RobotSkin = ALL.find { it.key == key } ?: ALL.first()
}

/**
 * Live 30 FPS vector-rendered futuristic desktop robot with 3 switchable designs
 * (astro_bot, hover_orb, cat_bot) and 3 color skins (9 combinations total).
 */
class RobotAvatarView(context: Context) : View(context) {

    var skin: RobotSkin = RobotSkins.ALL.first()
        set(value) {
            field = value
            invalidate()
        }

    var design: String = "hover_orb"
        set(value) {
            field = value
            invalidate()
        }

    var state: String = "idle"
        set(value) {
            field = value
            invalidate()
        }

    var facingLeft: Boolean = false
    var audioLevel: Float = 0f

    private var startMs = System.currentTimeMillis()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val path = Path()
    private val rect = RectF()

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun drawFace(
        canvas: Canvas,
        size: Float,
        t: Double,
        eyeY: Float,
        eyeDx: Float,
        mouthY: Float,
        catMouth: Boolean = false
    ) {
        paint.color = withAlpha(skin.cheek, if (state == "talk" || state == "idle") 125 else 80)
        rect.set(-eyeDx * 1.48f - size * 0.028f, mouthY - size * 0.032f, -eyeDx * 1.48f + size * 0.028f, mouthY + size * 0.002f)
        canvas.drawOval(rect, paint)
        rect.set(eyeDx * 1.48f - size * 0.028f, mouthY - size * 0.032f, eyeDx * 1.48f + size * 0.028f, mouthY + size * 0.002f)
        canvas.drawOval(rect, paint)

        val isBlinking = (state == "idle" || state == "walk") && ((t % 3.8) > 3.64)
        if (state == "drag") {
            strokePaint.color = skin.accentGlow
            strokePaint.strokeWidth = (size * 0.025f).coerceAtLeast(2.5f)
            for (side in intArrayOf(-1, 1)) {
                val ex = side * eyeDx
                path.reset()
                path.moveTo(ex - size * 0.036f, eyeY + size * 0.016f)
                path.quadTo(ex, eyeY - size * 0.042f, ex + size * 0.036f, eyeY + size * 0.016f)
                canvas.drawPath(path, strokePaint)
            }
            paint.color = skin.accentGlow
            rect.set(-size * 0.020f, mouthY - size * 0.032f, size * 0.020f, mouthY + size * 0.016f)
            canvas.drawOval(rect, paint)
            return
        }

        if (isBlinking) {
            strokePaint.color = skin.accentGlow
            strokePaint.strokeWidth = (size * 0.022f).coerceAtLeast(2.5f)
            for (side in intArrayOf(-1, 1)) {
                val ex = side * eyeDx
                canvas.drawLine(ex - size * 0.036f, eyeY, ex + size * 0.036f, eyeY, strokePaint)
            }
        } else {
            val eyeW = size * 0.066f
            val eyeH = size * if (state == "listen") 0.092f else 0.080f
            val lookX = if (state == "think") (sin(t * 2.5) * size * 0.018).toFloat() else if (state == "walk") size * 0.014f else 0f
            val lookY = if (state == "think") -size * 0.018f else 0f
            for (side in intArrayOf(-1, 1)) {
                val ex = side * eyeDx + lookX
                val ey = eyeY + lookY
                paint.shader = RadialGradient(
                    ex, ey - eyeH * 0.2f, eyeH * 0.8f,
                    intArrayOf(Color.WHITE, skin.accentGlow, skin.accent),
                    null, Shader.TileMode.CLAMP
                )
                rect.set(ex - eyeW / 2f, ey - eyeH / 2f, ex + eyeW / 2f, ey + eyeH / 2f)
                canvas.drawRoundRect(rect, eyeW / 2f, eyeW / 2f, paint)
                paint.shader = null
                paint.color = Color.WHITE
                canvas.drawCircle(ex - eyeW * 0.16f, ey - eyeH * 0.22f, size * 0.013f, paint)
            }
        }

        when (state) {
            "talk" -> {
                val barW = size * 0.017f
                val gap = size * 0.015f
                val startX = -(5 * barW + 4 * gap) / 2f
                paint.color = skin.accentGlow
                for (i in 0 until 5) {
                    val wave = abs(sin(t * 14.0 + i * 0.9)).toFloat()
                    val bh = size * (0.016f + wave * 0.042f)
                    val bx = startX + i * (barW + gap)
                    rect.set(bx, mouthY - bh / 2f, bx + barW, mouthY + bh / 2f)
                    canvas.drawRoundRect(rect, barW / 2f, barW / 2f, paint)
                }
            }
            "think" -> {
                for (i in 0 until 3) {
                    val dx = (i - 1) * size * 0.044f
                    val pulse = (0.55 + 0.45 * sin(t * 7.0 - i * 1.1)).toFloat()
                    paint.color = withAlpha(skin.accentGlow, (110 + 145 * pulse).toInt())
                    canvas.drawCircle(dx, mouthY, size * (0.012f + 0.008f * pulse), paint)
                }
            }
            "listen" -> {
                val amp = (audioLevel * 2.2f + 0.25f).coerceIn(0.2f, 1.0f)
                val barW = size * 0.015f
                val gap = size * 0.013f
                val startX = -(5 * barW + 4 * gap) / 2f
                paint.color = skin.accent
                for (i in 0 until 5) {
                    val cw = 1f - abs(i - 2) * 0.22f
                    val wave = 0.4f + 0.6f * abs(sin(t * 9.0 + i * 0.7)).toFloat()
                    val bh = size * (0.015f + amp * wave * cw * 0.040f)
                    val bx = startX + i * (barW + gap)
                    rect.set(bx, mouthY - bh / 2f, bx + barW, mouthY + bh / 2f)
                    canvas.drawRoundRect(rect, barW / 2f, barW / 2f, paint)
                }
            }
            else -> {
                strokePaint.color = skin.accentGlow
                strokePaint.strokeWidth = (size * if (catMouth) 0.016f else 0.018f).coerceAtLeast(1.8f)
                path.reset()
                if (catMouth) {
                    path.moveTo(-size * 0.036f, mouthY - size * 0.008f)
                    path.quadTo(-size * 0.018f, mouthY + size * 0.020f, 0f, mouthY - size * 0.004f)
                    path.quadTo(size * 0.018f, mouthY + size * 0.020f, size * 0.036f, mouthY - size * 0.008f)
                } else {
                    path.moveTo(-size * 0.040f, mouthY - size * 0.008f)
                    path.quadTo(0f, mouthY + size * 0.026f, size * 0.040f, mouthY - size * 0.008f)
                }
                canvas.drawPath(path, strokePaint)
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val t = (System.currentTimeMillis() - startMs) / 1000.0
        val size = min(w, h)
        val cx = w / 2f
        val cy = h / 2f

        val bobAmp = if (state == "walk") 0.045f else if (state == "idle" || state == "listen") 0.03f else 0.022f
        val bobSpeed = if (state == "walk") 6.0 else if (state == "idle") 2.8 else 4.2
        val bobY = (sin(t * bobSpeed) * size * bobAmp).toFloat()

        val tilt = when (state) {
            "walk" -> (if (facingLeft) -7f else 7f) + (sin(t * 6.0) * 3.0).toFloat()
            "think" -> -6f + (sin(t * 2.2) * 2.0).toFloat()
            "drag" -> (sin(t * 10.0) * 6.0).toFloat()
            "talk" -> (sin(t * 5.0) * 2.5).toFloat()
            else -> 0f
        }

        // Shadow
        val shadowW = size * if (design == "hover_orb") 0.38f else 0.42f
        val shadowH = size * 0.08f
        val shadowY = h - size * 0.095f
        paint.shader = RadialGradient(
            cx, shadowY, shadowW * 0.6f,
            intArrayOf(Color.argb(95, 0, 0, 0), Color.TRANSPARENT),
            null, Shader.TileMode.CLAMP
        )
        rect.set(cx - shadowW / 2f, shadowY - shadowH / 2f, cx + shadowW / 2f, shadowY + shadowH / 2f)
        canvas.drawOval(rect, paint)
        paint.shader = null

        // Listening sonar rings
        if (state == "listen") {
            strokePaint.strokeWidth = (size * 0.018f).coerceAtLeast(2f)
            for (i in 0..1) {
                val phase = ((t * 1.1 + i * 0.5) % 1.0).toFloat()
                val rad = size * (0.31f + phase * 0.20f)
                strokePaint.color = withAlpha(skin.accent, ((1f - phase) * 165f).toInt())
                canvas.drawCircle(cx, cy - size * 0.04f, rad, strokePaint)
            }
        }

        canvas.save()
        canvas.translate(cx, cy + bobY - size * 0.04f)
        canvas.rotate(tilt)
        if (facingLeft && (state == "walk" || state == "idle")) canvas.scale(-1f, 1f)

        // Outer glow
        paint.shader = RadialGradient(
            0f, -size * 0.02f, size * 0.43f,
            intArrayOf(withAlpha(skin.accent, if (state == "idle") 42 else 78), Color.TRANSPARENT),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawCircle(0f, -size * 0.02f, size * 0.43f, paint)
        paint.shader = null

        when (design) {
            "hover_orb" -> {
                canvas.save()
                canvas.rotate(18f + (sin(t * 1.4) * 5.0).toFloat())
                strokePaint.color = skin.accent
                strokePaint.strokeWidth = (size * 0.020f).coerceAtLeast(2.2f)
                rect.set(-size * 0.39f, -size * 0.13f, size * 0.39f, size * 0.13f)
                canvas.drawArc(rect, 180f, 180f, false, strokePaint)
                canvas.restore()

                val sr = size * 0.275f
                paint.shader = RadialGradient(
                    -size * 0.09f, -size * 0.11f, sr * 1.85f,
                    intArrayOf(skin.bodyTop, skin.bodyMid, skin.bodyBot),
                    null, Shader.TileMode.CLAMP
                )
                canvas.drawCircle(0f, -size * 0.02f, sr, paint)
                paint.shader = null

                rect.set(-size * 0.205f, -size * 0.175f, size * 0.205f, size * 0.095f)
                paint.shader = LinearGradient(rect.left, rect.top, rect.right, rect.bottom, skin.visorTop, skin.visorBot, Shader.TileMode.CLAMP)
                canvas.drawRoundRect(rect, size * 0.135f, size * 0.135f, paint)
                paint.shader = null
                strokePaint.color = withAlpha(skin.accent, if (state != "idle") 185 else 110)
                strokePaint.strokeWidth = (size * 0.013f).coerceAtLeast(1.6f)
                canvas.drawRoundRect(rect, size * 0.135f, size * 0.135f, strokePaint)

                drawFace(canvas, size, t, -size * 0.060f, size * 0.082f, size * 0.032f, false)

                canvas.save()
                canvas.rotate(18f + (sin(t * 1.4) * 5.0).toFloat())
                strokePaint.color = skin.accentGlow
                strokePaint.strokeWidth = (size * 0.022f).coerceAtLeast(2.4f)
                rect.set(-size * 0.39f, -size * 0.13f, size * 0.39f, size * 0.13f)
                canvas.drawArc(rect, 0f, 180f, false, strokePaint)
                val ang = t * 2.2
                paint.color = Color.WHITE
                canvas.drawCircle((cos(ang) * size * 0.39).toFloat(), (sin(ang) * size * 0.13).toFloat(), size * 0.026f, paint)
                canvas.restore()
            }

            "cat_bot" -> {
                val wag = (sin(t * if (state == "talk" || state == "walk") 7.0 else 3.2) * size * 0.05).toFloat()
                path.reset()
                path.moveTo(size * 0.12f, size * 0.18f)
                path.cubicTo(size * 0.28f, size * 0.22f, size * 0.32f, size * 0.08f + wag, size * 0.27f, -size * 0.02f + wag)
                strokePaint.color = skin.earOuter
                strokePaint.strokeWidth = (size * 0.032f).coerceAtLeast(3.5f)
                canvas.drawPath(path, strokePaint)
                paint.color = skin.accentGlow
                canvas.drawCircle(size * 0.27f, -size * 0.02f + wag, size * 0.032f, paint)

                // Body
                rect.set(-size * 0.16f, size * 0.095f, size * 0.16f, size * 0.285f)
                paint.shader = RadialGradient(-size * 0.05f, size * 0.13f, size * 0.23f, intArrayOf(skin.bodyTop, skin.bodyMid, skin.bodyBot), null, Shader.TileMode.CLAMP)
                canvas.drawRoundRect(rect, size * 0.10f, size * 0.10f, paint)
                paint.shader = null
                strokePaint.color = skin.accent
                strokePaint.strokeWidth = (size * 0.022f).coerceAtLeast(2f)
                canvas.drawLine(-size * 0.12f, size * 0.12f, size * 0.12f, size * 0.12f, strokePaint)
                paint.color = skin.accentGlow
                canvas.drawCircle(0f, size * 0.145f, size * 0.028f, paint)

                // Paws
                val pw = (if (state == "talk") sin(t * 7.0) * size * 0.032 else sin(t * 3.0) * size * 0.01).toFloat()
                for (side in intArrayOf(-1, 1)) {
                    val px = side * size * 0.215f
                    val py = size * 0.165f + (if (side == 1) pw - (if (state == "talk") size * 0.035f else 0f) else -pw * 0.5f)
                    paint.shader = RadialGradient(px, py - size * 0.01f, size * 0.06f, intArrayOf(skin.bodyTop, skin.bodyBot), null, Shader.TileMode.CLAMP)
                    canvas.drawCircle(px, py, size * 0.044f, paint)
                    paint.shader = null
                }

                // Pointed cat ears
                for (side in intArrayOf(-1, 1)) {
                    path.reset()
                    path.moveTo(side * size * 0.09f, -size * 0.24f)
                    path.lineTo(side * size * 0.26f, -size * 0.375f)
                    path.lineTo(side * size * 0.26f, -size * 0.16f)
                    path.close()
                    paint.color = skin.bodyMid
                    canvas.drawPath(path, paint)
                    path.reset()
                    path.moveTo(side * size * 0.125f, -size * 0.235f)
                    path.lineTo(side * size * 0.228f, -size * 0.330f)
                    path.lineTo(side * size * 0.228f, -size * 0.195f)
                    path.close()
                    paint.color = if (state != "idle") skin.accent else skin.accentGlow
                    canvas.drawPath(path, paint)
                }

                // Head
                rect.set(-size * 0.28f, -size * 0.255f, size * 0.28f, size * 0.145f)
                paint.shader = RadialGradient(-size * 0.10f, -size * 0.17f, size * 0.48f, intArrayOf(skin.bodyTop, skin.bodyMid, skin.bodyBot), null, Shader.TileMode.CLAMP)
                canvas.drawRoundRect(rect, size * 0.19f, size * 0.19f, paint)
                paint.shader = null

                rect.set(-size * 0.215f, -size * 0.185f, size * 0.215f, size * 0.085f)
                paint.shader = LinearGradient(rect.left, rect.top, rect.right, rect.bottom, skin.visorTop, skin.visorBot, Shader.TileMode.CLAMP)
                canvas.drawRoundRect(rect, size * 0.115f, size * 0.115f, paint)
                paint.shader = null
                strokePaint.color = withAlpha(skin.accent, if (state != "idle") 155 else 85)
                strokePaint.strokeWidth = (size * 0.012f).coerceAtLeast(1.5f)
                canvas.drawRoundRect(rect, size * 0.115f, size * 0.115f, strokePaint)

                drawFace(canvas, size, t, -size * 0.075f, size * 0.088f, size * 0.022f, true)
            }

            else -> {
                val antSway = (sin(t * 3.6) * size * 0.02).toFloat()
                strokePaint.color = skin.earOuter
                strokePaint.strokeWidth = (size * 0.026f).coerceAtLeast(2f)
                canvas.drawLine(0f, -size * 0.27f, antSway, -size * 0.375f, strokePaint)
                val orbR = size * 0.042f
                paint.shader = RadialGradient(antSway - orbR * 0.3f, -size * 0.375f - orbR * 0.3f, orbR * 1.4f, intArrayOf(Color.WHITE, skin.accentGlow, skin.accent), null, Shader.TileMode.CLAMP)
                canvas.drawCircle(antSway, -size * 0.375f, orbR, paint)
                paint.shader = null

                rect.set(-size * 0.165f, size * 0.085f, size * 0.165f, size * 0.29f)
                paint.shader = RadialGradient(-size * 0.05f, size * 0.12f, size * 0.24f, intArrayOf(skin.bodyTop, skin.bodyMid, skin.bodyBot), null, Shader.TileMode.CLAMP)
                canvas.drawRoundRect(rect, size * 0.10f, size * 0.10f, paint)
                paint.shader = null
                paint.color = withAlpha(skin.accent, if (state != "idle") 225 else 165)
                rect.set(-size * 0.045f, size * 0.175f, size * 0.045f, size * 0.205f)
                canvas.drawRoundRect(rect, size * 0.015f, size * 0.015f, paint)

                val aw = (if (state == "talk") sin(t * 7.0) * size * 0.035 else sin(t * 3.0) * size * 0.012).toFloat()
                for (side in intArrayOf(-1, 1)) {
                    val ax = side * size * 0.225f
                    val ay = size * 0.155f + (if (side == 1) aw - (if (state == "talk") size * 0.04f else 0f) else -aw * 0.5f)
                    paint.shader = RadialGradient(ax, ay - size * 0.01f, size * 0.07f, intArrayOf(skin.bodyTop, skin.bodyBot), null, Shader.TileMode.CLAMP)
                    rect.set(ax - size * 0.042f, ay - size * 0.056f, ax + size * 0.042f, ay + size * 0.056f)
                    canvas.drawOval(rect, paint)
                    paint.shader = null
                }

                for (side in intArrayOf(-1, 1)) {
                    val ex = side * size * 0.295f
                    paint.color = skin.earOuter
                    rect.set(ex - size * 0.038f, -size * 0.135f, ex + size * 0.038f, size * 0.015f)
                    canvas.drawRoundRect(rect, size * 0.035f, size * 0.035f, paint)
                    paint.color = if (state != "idle") skin.accent else skin.accentGlow
                    rect.set(ex - size * 0.014f, -size * 0.10f, ex + size * 0.014f, -size * 0.02f)
                    canvas.drawRoundRect(rect, size * 0.014f, size * 0.014f, paint)
                }

                rect.set(-size * 0.29f, -size * 0.275f, size * 0.29f, size * 0.15f)
                paint.shader = RadialGradient(-size * 0.10f, -size * 0.18f, size * 0.48f, intArrayOf(skin.bodyTop, skin.bodyMid, skin.bodyBot), null, Shader.TileMode.CLAMP)
                canvas.drawRoundRect(rect, size * 0.18f, size * 0.18f, paint)
                paint.shader = null

                rect.set(-size * 0.225f, -size * 0.205f, size * 0.225f, size * 0.08f)
                paint.shader = LinearGradient(rect.left, rect.top, rect.right, rect.bottom, skin.visorTop, skin.visorBot, Shader.TileMode.CLAMP)
                canvas.drawRoundRect(rect, size * 0.115f, size * 0.115f, paint)
                paint.shader = null
                strokePaint.color = withAlpha(skin.accent, if (state != "idle") 155 else 85)
                strokePaint.strokeWidth = (size * 0.012f).coerceAtLeast(1.5f)
                canvas.drawRoundRect(rect, size * 0.115f, size * 0.115f, strokePaint)

                drawFace(canvas, size, t, -size * 0.085f, size * 0.092f, size * 0.018f, false)
            }
        }

        canvas.restore()
        postInvalidateDelayed(33L)
    }
}
