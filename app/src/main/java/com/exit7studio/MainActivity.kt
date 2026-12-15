
package com.exit7studio

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.HorizontalScrollView
import android.widget.ScrollView

class MainActivity : Activity() {

    private val background = Color.rgb(12, 12, 12)
    private val panel = Color.rgb(28, 28, 28)
    private val red = Color.rgb(235, 25, 35)
    private val white = Color.WHITE
    private val gray = Color.LTGRAY

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = background
        window.navigationBarColor = background
        showEditor()
    }

    private fun makeText(
        value: String,
        size: Float,
        color: Int,
        bold: Boolean = false
    ): TextView {
        return TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            gravity = Gravity.CENTER
            if (bold) setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(10, 12, 10, 12)
        }
    }

    private fun showEditor() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(background)
            setPadding(12, 8, 12, 8)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        header.addView(
            makeText("EXIT 7", 23f, red, true),
            LinearLayout.LayoutParams(0, -2, 1f)
        )

        header.addView(makeText("AI STUDIO", 17f, white, true))
        header.addView(makeText("⚙", 24f, white))

        root.addView(header)

        val projectTitle = makeText(
            "MY MUSIC VIDEO PROJECT",
            13f,
            gray,
            true
        )
        root.addView(projectTitle)

        val preview = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.rgb(35, 20, 20))
        }

        preview.addView(makeText("▶", 48f, white))
        preview.addView(
            makeText("VIDEO PREVIEW", 16f, white, true)
        )
        preview.addView(
            makeText("Your video will appear here", 12f, gray)
        )

        root.addView(
            preview,
            LinearLayout.LayoutParams(
                -1, 0, 2f
            ).apply {
                setMargins(0, 8, 0, 8)
            }
        )

        val timelineTitle = makeText(
            "TIMELINE     00:00 / 00:30",
            14f,
            white,
            true
        )
        root.addView(timelineTitle)

        val timeline = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(panel)
            setPadding(5, 8, 5, 8)
        }

        timeline.addView(makeText("VIDEO TRACK", 11f, gray))
        timeline.addView(
            makeText("＋  ADD VIDEO OR PHOTO", 14f, white, true)
        )
        timeline.addView(makeText("AUDIO TRACK", 11f, gray))
        timeline.addView(
            makeText("＋  ADD MUSIC OR SOUND", 14f, red, true)
        )

        root.addView(
            timeline,
            LinearLayout.LayoutParams(-1, 0, 1f)
        )

        root.addView(
            makeText("EDITING TOOLS", 13f, gray, true)
        )

        val toolsScroll = HorizontalScrollView(this)
        val toolsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        val toolNames = listOf(
            "Add Media",
            "AI Video",
            "Audio",
            "Text",
            "Effects",
            "Filters",
            "Transitions",
            "Captions",
            "Export"
        )

        for (name in toolNames) {
            val tool = makeText(name, 12f, white, true)
            tool.setBackgroundColor(panel)
            val params = LinearLayout.LayoutParams(
                -2, -2
            )
            params.setMargins(4, 4, 4, 4)
            toolsRow.addView(tool, params)
        }

        toolsScroll.addView(toolsRow)
        root.addView(toolsScroll)

        root.addView(
            makeText(
                "CREATE  •  EDIT  •  MAKE YOUR VIDEO",
                11f,
                red,
                true
            )
        )

        setContentView(root)
    }
}
