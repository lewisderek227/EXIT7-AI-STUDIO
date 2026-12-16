package com.exit7studio

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.widget.FrameLayout
import kotlin.random.Random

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
    private var currentEffect = ""

    init {
        effectView.layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        )

        effectView.visibility = View.GONE
        preview.addView(effectView)
    }

    fun applyEffect(name: String) {
        currentEffect = name
        effectView.setEffect(name)
        effectView.visibility = View.VISIBLE
    }

    fun clearEffect() {
        currentEffect = ""
        effectView.visibility = View.GONE
        effectView.setEffect("")
    }

    private inner class EffectOverlay(context: Context) :
        View(context) {

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()
        private var effect = ""
        private var frame = 0

        fun setEffect(name: String) {
            effect = name
            frame = 0
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)

            val w = width.toFloat()
            val h = height.toFloat()

            if (w <= 0f || h <= 0f) return

            frame++
            paint.style = Paint.Style.FILL

            when (effect) {

                "VHS" -> {
                    paint.color = Color.argb(35, 255, 0, 0)
                    canvas.drawRect(0f, 0f, w, h, paint)

                    paint.color = Color.argb(35, 0, 180, 255)
                    canvas.drawRect(4f, 0f, w, h, paint)

                    drawScanLines(canvas, w, h, 5f)
                }

                "Glitch" -> {
                    repeat(7) {
                        val y = Random.nextFloat() * h
                        val x = Random.nextFloat() * w

                        paint.color = Color.argb(
                            100,
                            Random.nextInt(100, 256),
                            Random.nextInt(100, 256),
                            255
                        )

                        canvas.drawRect(
                            x,
                            y,
                            (x + Random.nextInt(15, 90)).coerceAtMost(w),
                            (y + Random.nextInt(2, 9)).coerceAtMost(h),
                            paint
                        )
                    }
                }

                "RGB Flash" -> {
                    val colors = listOf(
                        Color.RED,
                        Color.BLUE,
                        Color.GREEN
                    )

                    paint.color = colors[frame % colors.size]
                    paint.alpha = 45
                    canvas.drawRect(0f, 0f, w, h, paint)
                }

                "Film Grain" -> {
                    repeat(250) {
                        val x = Random.nextFloat() * w
                        val y = Random.nextFloat() * h

                        paint.color = if (Random.nextBoolean()) {
                            Color.WHITE
                        } else {
                            Color.BLACK
                        }

                        paint.alpha = Random.nextInt(15, 75)
                        canvas.drawCircle(x, y, 1.2f, paint)
                    }
                }

                "Scan Lines" -> {
                    drawScanLines(canvas, w, h, 3f)
                }

                //                 "Light Leak" -> {
                    paint.color = Color.argb(85, 255, 130, 20)
                    canvas.drawOval(
                        -w * 0.4f,
                        -h * 0.3f,
                        w * 0.7f,
                        h * 1.2f,
                        paint
                    )

                    paint.color = Color.argb(35, 255, 240, 150)
                    canvas.drawRect(0f, 0f, w, h, paint)
                }

                "Flash" -> {
                    paint.color = Color.argb(110, 255, 255, 255)
                    canvas.drawRect(0f, 0f, w, h, paint)
                }

                "Strobe" -> {
                    if (frame % 2 == 0) {
                        paint.color = Color.argb(130, 255, 255, 255)
                        canvas.drawRect(0f, 0f, w, h, paint)
                    }
                }

                "Neon Glow" -> {
                    paint.color = Color.argb(45, 0, 255, 255)
                    canvas.drawRect(0f, 0f, w, h, paint)

                    paint.color = Color.argb(35, 255, 0, 180)
                    canvas.drawRect(5f, 0f, w, h, paint)
                }

                "Retro Film" -> {
                    paint.color = Color.argb(55, 180, 110, 40)
                    canvas.drawRect(0f, 0f, w, h, paint)

                    drawScanLines(canvas, w, h, 7f)

                    repeat(100) {
                        paint.color = Color.argb(
                            Random.nextInt(15, 55),
                            255,
                            255,
                            255
                        )

                        val x = Random.nextFloat() * w
                        val y = Random.nextFloat() * h
                        canvas.drawCircle(x, y, 1.5f, paint)
                    }
                }

                "Digital Noise" -> {
                    repeat(35) {
                        val x = Random.nextFloat() * w
                        val y = Random.nextFloat() * h
                        val blockWidth = Random.nextInt(5, 35).toFloat()
                        val blockHeight = Random.nextInt(2, 12).toFloat()

                        paint.color = Color.argb(
                            Random.nextInt(35, 110),
                            Random.nextInt(256),
                            Random.nextInt(256),
                            Random.nextInt(256)
                        )

                        canvas.drawRect(
                            x,
                            y,
                            (x + blockWidth).coerceAtMost(w),
                            (y + blockHeight).coerceAtMost(h),
                            paint
                        )
                    }
                }

                "Cyberpunk" -> {
                    paint.color = Color.argb(55, 0, 220, 255)
                    canvas.drawRect(0f, 0f, w, h, paint)

                    paint.color = Color.argb(45, 255, 0, 170)
                    canvas.drawRect(0f, 0f, w, h, paint)

                    drawScanLines(canvas, w, h, 9f)
                }

                "Dream Light" -> {
                    paint.color = Color.argb(45, 180, 100, 255)
                    canvas.drawOval(
                        -w * 0.2f,
                        -h * 0.2f,
                        w * 1.2f,
                        h * 1.2f,
                        paint
                    )

                    paint.color = Color.argb(25, 255, 255, 255)
                    canvas.drawRect(0f, 0f, w, h, paint)
                }

                "Color Pulse" -> {
                    val pulse = (frame % 30) / 30f
                    val alpha = (25 + pulse * 65).toInt()

                    paint.color = Color.argb(
                        alpha,
                        255,
                        40,
                        100
                    )

                    canvas.drawRect(0f, 0f, w, h, paint)
                }
            }

            if (effect.isNotEmpty()) {
                postInvalidateDelayed(80)
            }
        }

        private fun drawScanLines(
            canvas: Canvas,
            w: Float,
            h: Float,
            spacing: Float
        ) {
            paint.color = Color.argb(45, 0, 0, 0)

            var y = 0f
            while (y < h) {
                canvas.drawRect(
                    0f,
                    y,
                    w,
                    (y + 1.5f).coerceAtMost(h),
                    paint
                )
                y += spacing
            }
        }
    }
}
