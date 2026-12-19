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
 * Live 30 FPS vector-rendered futuristic desktop robot (EVE / Astro Bot style)
 * with zero background halos and expressive LED visor animations.
 */
class RobotAvatarView(context: Context) : View(context) {

    var skin: RobotSkin = RobotSkins.ALL.first()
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

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val t = (System.currentTimeMillis() - startMs) / 1000.0
        val size = min(w, h)
        val cx = w / 2f
        val cy = h / 2f

        val bobAmp = when (state) {
            "walk" -> 0.045f
            "idle", "listen" -> 0.03f
            else -> 0.022f
        }
        val bobSpeed = if (state == "walk") 6.0 else if (state == "idle") 2.8 else 4.2
        val bobY = (sin(t * bobSpeed) * size * bobAmp).toFloat()

        val tilt = when (state) {
            "walk" -> (if (facingLeft) -7f else 7f) + (sin(t * 6.0) * 3.0).toFloat()
            "think" -> -6f + (sin(t * 2.2) * 2.0).toFloat()
            "drag" -> (sin(t * 10.0) * 6.0).toFloat()
            "talk" -> (sin(t * 5.0) * 2.5).toFloat()
            else -> 0f
        }

        // Hover shadow
        val shadowW = size * 0.44f
        val shadowH = size * 0.085f
        val shadowY = h - size * 0.10f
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
                val rad = size * (0.30f + phase * 0.20f)
                strokePaint.color = withAlpha(skin.accent, ((1f - phase) * 165f).toInt())
                canvas.drawCircle(cx, cy - size * 0.04f, rad, strokePaint)
            }
        }

        canvas.save()
        canvas.translate(cx, cy + bobY - size * 0.04f)
        canvas.rotate(tilt)
        if (facingLeft && (state == "walk" || state == "idle")) {
            canvas.scale(-1f, 1f)
        }

        // Ambient glow halo
        val glowR = size * 0.42f
        paint.shader = RadialGradient(
            0f, -size * 0.02f, glowR,
            intArrayOf(withAlpha(skin.accent, if (state == "idle") 45 else 82), Color.TRANSPARENT),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawCircle(0f, -size * 0.02f, glowR, paint)
        paint.shader = null

        // Antenna
        val antBaseY = -size * 0.27f
        val antTipY = -size * 0.375f
        val antSway = (sin(t * 3.6) * size * 0.02).toFloat()
        strokePaint.color = skin.earOuter
        strokePaint.strokeWidth = (size * 0.026f).coerceAtLeast(2f)
        canvas.drawLine(0f, antBaseY, antSway, antTipY, strokePaint)

        val orbR = size * (0.042f + if (state != "idle") (0.007 * sin(t * 8.0)).toFloat() else 0f)
        paint.shader = RadialGradient(
            antSway - orbR * 0.3f, antTipY - orbR * 0.3f, orbR * 1.4f,
            intArrayOf(Color.WHITE, skin.accentGlow, skin.accent),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawCircle(antSway, antTipY, orbR, paint)
        paint.shader = null

        // Thruster glow
        val thrY = size * 0.285f
        val thrW = size * (0.14f + (0.025 * sin(t * 14.0)).toFloat())
        val thrH = size * if (state == "walk") 0.075f else 0.05f
        paint.shader = RadialGradient(
            0f, thrY, thrW * 0.85f,
            intArrayOf(withAlpha(skin.accentGlow, if (state == "walk") 210 else 140), Color.TRANSPARENT),
            null, Shader.TileMode.CLAMP
        )
        rect.set(-thrW / 2f, thrY - thrH / 2f, thrW / 2f, thrY + thrH / 2f)
        canvas.drawOval(rect, paint)
        paint.shader = null

        // Lower body
        rect.set(-size * 0.165f, size * 0.085f, size * 0.165f, size * 0.29f)
        paint.shader = RadialGradient(
            -size * 0.05f, size * 0.12f, size * 0.24f,
            intArrayOf(skin.bodyTop, skin.bodyMid, skin.bodyBot),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(rect, size * 0.10f, size * 0.10f, paint)
        paint.shader = null

        // Chest pill core
        val coreW = size * 0.09f
        val coreH = size * 0.030f
        paint.color = withAlpha(skin.accent, if (state != "idle") 225 else 165)
        rect.set(-coreW / 2f, size * 0.175f, coreW / 2f, size * 0.175f + coreH)
        canvas.drawRoundRect(rect, coreH / 2f, coreH / 2f, paint)

        // Floating hand nubs
        val armWave = (if (state == "talk") sin(t * 7.0) * size * 0.035 else sin(t * 3.0) * size * 0.012).toFloat()
        for (side in intArrayOf(-1, 1)) {
            val ax = side * size * 0.225f
            val ay = size * 0.155f + (if (side == 1) armWave - (if (state == "talk") size * 0.04f else 0f) else -armWave * 0.5f)
            paint.shader = RadialGradient(
                ax - size * 0.01f, ay - size * 0.015f, size * 0.07f,
                intArrayOf(skin.bodyTop, skin.bodyBot),
                null, Shader.TileMode.CLAMP
            )
            rect.set(ax - size * 0.042f, ay - size * 0.056f, ax + size * 0.042f, ay + size * 0.056f)
            canvas.drawOval(rect, paint)
            paint.shader = null
        }

        // Side ear pods
        val headCy = -size * 0.06f
        for (side in intArrayOf(-1, 1)) {
            val ex = side * size * 0.295f
            paint.color = skin.earOuter
            rect.set(ex - size * 0.038f, headCy - size * 0.075f, ex + size * 0.038f, headCy + size * 0.075f)
            canvas.drawRoundRect(rect, size * 0.035f, size * 0.035f, paint)
            paint.color = if (state != "idle") skin.accent else skin.accentGlow
            rect.set(ex - size * 0.014f, headCy - size * 0.04f, ex + size * 0.014f, headCy + size * 0.04f)
            canvas.drawRoundRect(rect, size * 0.014f, size * 0.014f, paint)
        }

        // Main rounded head shell
        rect.set(-size * 0.29f, -size * 0.275f, size * 0.29f, size * 0.15f)
        paint.shader = RadialGradient(
            -size * 0.10f, -size * 0.18f, size * 0.48f,
            intArrayOf(skin.bodyTop, skin.bodyMid, skin.bodyBot),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(rect, size * 0.18f, size * 0.18f, paint)
        paint.shader = null

        // Curved dark LED visor screen
        rect.set(-size * 0.225f, -size * 0.205f, size * 0.225f, size * 0.08f)
        paint.shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom,
            skin.visorTop, skin.visorBot, Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(rect, size * 0.115f, size * 0.115f, paint)
        paint.shader = null

        strokePaint.color = withAlpha(skin.accent, if (state != "idle") 165 else 90)
        strokePaint.strokeWidth = (size * 0.012f).coerceAtLeast(1.5f)
        canvas.drawRoundRect(rect, size * 0.115f, size * 0.115f, strokePaint)

        // Visor gloss highlight arc
        path.reset()
        path.moveTo(rect.left + size * 0.06f, rect.top + size * 0.045f)
        path.quadTo(
            rect.centerX() - size * 0.03f, rect.top + size * 0.015f,
            rect.right - size * 0.08f, rect.top + size * 0.055f
        )
        strokePaint.color = Color.argb(58, 255, 255, 255)
        strokePaint.strokeWidth = (size * 0.022f).coerceAtLeast(1.5f)
        canvas.drawPath(path, strokePaint)

        // Cheeks
        paint.color = withAlpha(skin.cheek, if (state == "talk" || state == "idle") 125 else 80)
        rect.set(-size * 0.175f, -size * 0.023f, -size * 0.115f, size * 0.013f)
        canvas.drawOval(rect, paint)
        rect.set(size * 0.115f, -size * 0.023f, size * 0.175f, size * 0.013f)
        canvas.drawOval(rect, paint)

        // Eyes
        val eyeY = -size * 0.085f
        val eyeDx = size * 0.092f
        val isBlinking = (state == "idle" || state == "walk") && ((t % 3.8) > 3.64)

        if (state == "drag") {
            strokePaint.color = skin.accentGlow
            strokePaint.strokeWidth = (size * 0.026f).coerceAtLeast(2.5f)
            for (side in intArrayOf(-1, 1)) {
                val ex = side * eyeDx
                path.reset()
                path.moveTo(ex - size * 0.038f, eyeY + size * 0.018f)
                path.quadTo(ex, eyeY - size * 0.045f, ex + size * 0.038f, eyeY + size * 0.018f)
                canvas.drawPath(path, strokePaint)
            }
            paint.color = skin.accentGlow
            rect.set(-size * 0.022f, -size * 0.028f, size * 0.022f, size * 0.024f)
            canvas.drawOval(rect, paint)
        } else if (isBlinking) {
            strokePaint.color = skin.accentGlow
            strokePaint.strokeWidth = (size * 0.022f).coerceAtLeast(2.5f)
            for (side in intArrayOf(-1, 1)) {
                val ex = side * eyeDx
                canvas.drawLine(ex - size * 0.038f, eyeY, ex + size * 0.038f, eyeY, strokePaint)
            }
        } else {
            val eyeW = size * 0.068f
            val eyeH = size * if (state == "listen") 0.095f else 0.082f
            val lookX = if (state == "think") (sin(t * 2.5) * size * 0.018).toFloat() else if (state == "walk") size * 0.015f else 0f
            val lookY = if (state == "think") -size * 0.02f else 0f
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
                canvas.drawCircle(ex - eyeW * 0.16f, ey - eyeH * 0.22f, size * 0.014f, paint)
            }
        }

        // Animated mouth / state indicator
        val mouthY = size * 0.018f
        when (state) {
            "talk" -> {
                val barW = size * 0.018f
                val gap = size * 0.016f
                val startX = -(5 * barW + 4 * gap) / 2f
                paint.color = skin.accentGlow
                for (i in 0 until 5) {
                    val wave = abs(sin(t * 14.0 + i * 0.9)).toFloat()
                    val bh = size * (0.018f + wave * 0.044f)
                    val bx = startX + i * (barW + gap)
                    rect.set(bx, mouthY - bh / 2f, bx + barW, mouthY + bh / 2f)
                    canvas.drawRoundRect(rect, barW / 2f, barW / 2f, paint)
                }
            }

            "think" -> {
                for (i in 0 until 3) {
                    val dx = (i - 1) * size * 0.046f
                    val pulse = (0.55 + 0.45 * sin(t * 7.0 - i * 1.1)).toFloat()
                    paint.color = withAlpha(skin.accentGlow, (110 + 145 * pulse).toInt())
                    canvas.drawCircle(dx, mouthY, size * (0.012f + 0.008f * pulse), paint)
                }
            }

            "listen" -> {
                val amp = (audioLevel * 2.2f + 0.25f).coerceIn(0.2f, 1.0f)
                val barW = size * 0.016f
                val gap = size * 0.014f
                val startX = -(5 * barW + 4 * gap) / 2f
                paint.color = skin.accent
                for (i in 0 until 5) {
                    val cw = 1f - abs(i - 2) * 0.22f
                    val wave = 0.4f + 0.6f * abs(sin(t * 9.0 + i * 0.7)).toFloat()
                    val bh = size * (0.016f + amp * wave * cw * 0.042f)
                    val bx = startX + i * (barW + gap)
                    rect.set(bx, mouthY - bh / 2f, bx + barW, mouthY + bh / 2f)
                    canvas.drawRoundRect(rect, barW / 2f, barW / 2f, paint)
                }
            }

            "drag" -> {}

            else -> {
                strokePaint.color = skin.accentGlow
                strokePaint.strokeWidth = (size * 0.018f).coerceAtLeast(2f)
                path.reset()
                path.moveTo(-size * 0.042f, mouthY - size * 0.010f)
                path.quadTo(0f, mouthY + size * 0.028f, size * 0.042f, mouthY - size * 0.010f)
                canvas.drawPath(path, strokePaint)
            }
        }

        canvas.restore()

        // Drive smooth ~30 FPS live animation
        postInvalidateDelayed(33L)
    }
}
