
package com.exit7studio

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.View
import android.widget.FrameLayout
import kotlin.math.sin

class EditorTools(
    context: Context,
    private val preview: FrameLayout
) {

    val effectNames = listOf(
        "VHS",
        "Glitch",
        "RGB Flash",
        "Film Grain",
        "Scan Lines",
        "Light Leak",
        "Flash",
        "Strobe",
        "Neon Glow",
        "Retro Film",
        "Digital Noise",
        "Cyberpunk",
        "Dream Light",
        "Color Pulse"
    )

    private val effectView = EffectOverlay(context)

    init {
        effectView.visibility = View.GONE

        preview.addView(
            effectView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
    }

    fun applyEffect(name: String) {
        effectView.effectName = name
        effectView.visibility = View.VISIBLE
        effectView.invalidate()
    }

    fun clearEffect() {
        effectView.visibility = View.GONE
        effectView.effectName = ""
        effectView.invalidate()
    }

    private class EffectOverlay(context: Context) : View(context) {

        var effectName = ""

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        private val density =
            resources.displayMetrics.density

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)

            if (width <= 0 || height <= 0) return

            val time = SystemClock.uptimeMillis()

            val pulse =
                (sin(time / 90.0).toFloat() + 1f) / 2f

            val safeWidth = width.toLong().coerceAtLeast(1L)
            val safeHeight = height.toLong().coerceAtLeast(1L)

            when (effectName) {

                "VHS" -> {
                    paint.color = Color.argb(35, 255, 255, 255)
                    canvas.drawColor(paint.color)

                    paint.color = Color.argb(65, 255, 0, 0)
                    canvas.drawRect(
                        0f,
                        height * 0.35f,
                        width.toFloat(),
                        height * 0.37f,
                        paint
                    )

                    paint.color = Color.argb(55, 0, 180, 255)
                    canvas.drawRect(
                        0f,
                        height * 0.62f,
                        width.toFloat(),
                        height * 0.64f,
                        paint
                    )

                    drawScanLines(canvas, 55)
                }

                "Glitch" -> {
                    for (i in 0..7) {

                        val y = (
                            (i * 97L + time / 8) % safeHeight
                        ).toFloat()

                        val offset =
                            sin(time / 35.0 + i).toFloat() *
                                18f * density

                        paint.color = when (i % 3) {
                            0 -> Color.argb(100, 255, 0, 60)
                            1 -> Color.argb(100, 0, 220, 255)
                            else -> Color.argb(65, 255, 255, 255)
                        }

                        canvas.drawRect(
                            offset,
                            y,
                            width * 0.75f + offset,
                            y + 5f * density,
                            paint
                        )
                    }
                }

                "RGB Flash" -> {
                    paint.color = Color.argb(
                        (45 + pulse * 65).toInt(),
                        255,
                        0,
                        65
                    )

                    canvas.drawRect(
                        0f,
                        0f,
                        width.toFloat(),
                        height.toFloat(),
                        paint
                    )
                }

                "Film Grain" -> {
                    paint.color = Color.argb(30, 255, 255, 255)
                    canvas.drawColor(paint.color)

                    for (i in 0..180) {

                        val x = (
                            (i * 73L + time / 12) % safeWidth
                        ).toFloat()

                        val y = (
                            (i * 137L + time / 9) % safeHeight
                        ).toFloat()

                        paint.color = Color.argb(
                            75,
                            255,
                            255,
                            255
                        )

                        canvas.drawCircle(
                            x,
                            y,
                            1.2f * density,
                            paint
                        )
                    }
                }

                "Scan Lines" -> {
                    drawScanLines(canvas, 75)
                }

                "Light Leak" -> {
                    paint.color = Color.argb(
                        (45 + pulse * 65).toInt(),
                        255,
                        100,
                        20
                    )

                    canvas.drawOval(
                        RectF(
                            -width * 0.3f,
                            -height * 0.2f,
                            width * 0.65f,
                            height * 0.9f
                        ),
                        paint
                    )
                }

                "Flash" -> {
                    paint.color = Color.argb(
                        (pulse * 130).toInt(),
                        255,
                        255,
                        255
                    )

                    canvas.drawColor(paint.color)
                }

                "Strobe" -> {
                    val alpha =
                        if (time / 130 % 2L == 0L) 95 else 0

                    paint.color = Color.argb(
                        alpha,
                        255,
                        255,
                        255
                    )

                    canvas.drawColor(paint.color)
                }

                "Neon Glow" -> {
                    paint.color = Color.argb(
                        (35 + pulse * 35).toInt(),
                        170,
                        0,
                        255
                    )

                    canvas.drawColor(paint.color)

                    paint.color = Color.argb(65, 0, 220, 255)

                    canvas.drawRect(
                        0f,
                        0f,
                        width.toFloat(),
                        4f * density,
                        paint
                    )
                }

                "Retro Film" -> {
                    paint.color = Color.argb(45, 180, 105, 45)
                    canvas.drawColor(paint.color)

                    drawScanLines(canvas, 35)
                }

                "Digital Noise" -> {
                    for (i in 0..45) {

                        val x = (
                            (i * 83L + time / 5) % safeWidth
                        ).toFloat()

                        val y = (
                            (i * 47L + time / 7) % safeHeight
                        ).toFloat()

                        paint.color = when (i % 3) {
                            0 -> Color.argb(120, 255, 0, 0)
                            1 -> Color.argb(120, 0, 255, 255)
                            else -> Color.argb(100, 255, 255, 255)
                        }

                        canvas.drawRect(
                            x,
                            y,
                            x + 12f * density,
                            y + 3f * density,
                            paint
                        )
                    }
                }

                "Cyberpunk" -> {
                    paint.color = Color.argb(55, 180, 0, 255)
                    canvas.drawColor(paint.color)

                    paint.color = Color.argb(55, 0, 220, 255)

                    canvas.drawRect(
                        0f,
                        0f,
                        width.toFloat(),
                        4f * density,
                        paint
                    )
                }

                "Dream Light" -> {
                    paint.color = Color.argb(
                        (25 + pulse * 45).toInt(),
                        255,
                        180,
                        220
                    )

                    canvas.drawColor(paint.color)
                }

                "Color Pulse" -> {
                    paint.color = Color.argb(
                        (25 + pulse * 75).toInt(),
                        255,
                        30,
                        90
                    )

                    canvas.drawColor(paint.color)
                }
            }

            if (effectName in listOf(
                    "VHS",
                    "Glitch",
                    "RGB Flash",
                    "Film Grain",
                    "Light Leak",
                    "Flash",
                    "Strobe",
                    "Neon Glow",
                    "Digital Noise",
                    "Dream Light",
                    "Color Pulse"
                )
            ) {
                postInvalidateOnAnimation()
            }
        }

        private fun drawScanLines(
            canvas: Canvas,
            alpha: Int
        ) {
            paint.color = Color.argb(alpha, 0, 0, 0)

            var y = 0f

            while (y < height) {
                canvas.drawRect(
                    0f,
                    y,
                    width.toFloat(),
                    y + density,
                    paint
                )

                y += 4f * density
            }
        }
    }
}
