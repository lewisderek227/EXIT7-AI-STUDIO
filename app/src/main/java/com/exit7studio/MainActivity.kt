
package com.exit7studio

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.audiofx.Visualizer
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.widget.*
import kotlin.math.max

class MainActivity : Activity() {

    private val bgColor = Color.rgb(15, 15, 15)
    private val redColor = Color.rgb(210, 25, 35)
    private val panelColor = Color.rgb(35, 35, 35)
    private val tileColor = Color.rgb(58, 58, 58)
    private val whiteColor = Color.WHITE

    private lateinit var previewFrame: FrameLayout
    private lateinit var previewMessage: TextView
    private lateinit var imageView: ImageView
    private lateinit var videoSurface: SurfaceView

    private lateinit var photoTrack: LinearLayout
    private lateinit var videoTrack: LinearLayout
    private lateinit var audioTrack: LinearLayout
    private lateinit var textTrack: LinearLayout
    private lateinit var effectsTrack: LinearLayout

    private lateinit var clipInfo: TextView
    private lateinit var waveformView: WaveformView

    private lateinit var videoPlayButton: Button
    private lateinit var musicPlayButton: Button
    private lateinit var projectPlayButton: Button
    private lateinit var playbackBar: SeekBar
    private lateinit var positionLabel: TextView
    private lateinit var musicInfo: TextView

    private var videoPlayer: MediaPlayer? = null
    private var musicPlayer: MediaPlayer? = null

    private var musicPrepared = false
    private var videoPrepared = false

    private var musicDurationMs = 0L
    private var musicTrimStartMs = 0L
    private var musicTrimEndMs = 0L

    private var visualizer: Visualizer? = null
    private var pendingVisualizerPlayer: MediaPlayer? = null

    private val clips = mutableListOf<Clip>()
    private var selectedClipIndex = -1

    data class TextClip(
        var text: String,
        var sceneIndex: Int,
        var startMs: Long,
        var durationMs: Long,
        var color: Int,
        var size: Float,
        var bold: Boolean,
        var x: Float = 0.5f,
        var y: Float = 0.75f
    )

    private val textClips = mutableListOf<TextClip>()
    private var selectedTextClipIndex = -1
    private var activeTextClipIndex = -1
    private var textOverlay: TextView? = null

    private val textColors = listOf(
        "White" to Color.WHITE,
        "Red" to Color.RED,
        "Yellow" to Color.YELLOW,
        "Blue" to Color.CYAN,
        "Green" to Color.GREEN,
        "Pink" to Color.rgb(255, 105, 180),
        "Orange" to Color.rgb(255, 165, 0)
    )

    data class EffectClip(
        var name: String,
        var sceneIndex: Int,
        var startMs: Long,
        var durationMs: Long
    )

    private val effectClips = mutableListOf<EffectClip>()
    private var selectedEffectClipIndex = -1
    private var activeEffectClipIndex = -1
    private var effectOverlay: View? = null

    private val effectNames = listOf(
        "Black & White",
        "Sepia",
        "Vintage",
        "Cool",
        "Warm",
        "Red Tint"
    )

    private val handler = Handler(Looper.getMainLooper())

    private var projectPlaybackActive = false
    private var projectPlaybackPaused = false
    private var projectAdvanceInProgress = false

    private var photoClipDeadlineMs = 0L
    private var photoClipRemainingMs = 0L

    private val timelinePixelsPerSecond = 36f

    data class Clip(
        val name: String,
        val uri: Uri,
        val isVideo: Boolean,
        var durationMs: Long,
        var trimStartMs: Long = 0L,
        var trimEndMs: Long = durationMs,
        var partLabel: String = ""
    )

    companion object {
        private const val AUDIO_PERMISSION_REQUEST = 200
    }

    private val photoAdvanceRunnable = Runnable {
        if (projectPlaybackActive &&
            !projectPlaybackPaused &&
            selectedClipIndex in clips.indices &&
            !clips[selectedClipIndex].isVideo
        ) {
            advanceProjectClip()
        }
    }

    private val playbackUpdater = object : Runnable {
        override fun run() {
            enforceMusicTrimEnd()

            if (projectPlaybackActive && !projectPlaybackPaused) {
                if (selectedClipIndex in clips.indices) {
                    val clip = clips[selectedClipIndex]

                    if (clip.isVideo) {
                        val player = videoPlayer
                        if (player != null && videoPrepared) {
                            try {
                                if (player.isPlaying) {
                                    val position =
                                        player.currentPosition.toLong()

                                    updatePlaybackPosition(clip, position)
                                    val sceneTime =
                                        position - clip.trimStartMs

                                    updateTextOverlay(
                                        selectedClipIndex,
                                        sceneTime
                                    )
                                    updateEffectOverlay(
                                        selectedClipIndex,
                                        sceneTime
                                    )

                                    if (position >= clip.trimEndMs) {
                                        advanceProjectClip()
                                    }
                                }
                            } catch (_: Exception) {
                            }
                        }
                    } else {
                        val now = SystemClock.uptimeMillis()
                        val total = (clip.trimEndMs -
                            clip.trimStartMs).coerceAtLeast(1L)

                        val remaining =
                            (photoClipDeadlineMs - now).coerceAtLeast(0L)

                        val elapsed =
                            (total - remaining).coerceIn(0L, total)

                        playbackBar.progress =
                            (elapsed * 1000L / total).toInt()

                        applyPhotoMotion(
                            elapsed.toFloat() / total.toFloat()
                        )

                        updateTextOverlay(selectedClipIndex, elapsed)
                        updateEffectOverlay(selectedClipIndex, elapsed)

                        positionLabel.text =
                            "Photo: ${remaining / 1000L}s remaining"
                    }
                }
            } else if (!projectPlaybackActive) {
                val player = videoPlayer

                if (selectedClipIndex in clips.indices &&
                    player != null && videoPrepared
                ) {
                    val clip = clips[selectedClipIndex]

                    if (clip.isVideo && player.isPlaying) {
                        try {
                            val position =
                                player.currentPosition.toLong()

                            if (position >= clip.trimEndMs) {
                                player.pause()
                                player.seekTo(clip.trimEndMs.toInt())
                                videoPlayButton.text = "PLAY VIDEO"
                            }

                            updatePlaybackPosition(clip, position)
                            val sceneTime = position - clip.trimStartMs

                            updateTextOverlay(
                                selectedClipIndex,
                                sceneTime
                            )
                            updateEffectOverlay(
                                selectedClipIndex,
                                sceneTime
                            )
                        } catch (_: Exception) {
                        }
                    }
                }
            }

            handler.postDelayed(this, 100)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildInterface()
        handler.post(playbackUpdater)
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    // Creates readable numeric fields for the editing dialogs.
    private fun createNumberInput(
        value: String,
        hintText: String
    ): EditText {
        return EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            hint = hintText
            setText(value)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            textSize = 16f
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setBackgroundColor(Color.rgb(45, 45, 45))
            minHeight = dp(50)
            isSingleLine = true
        }
    }

    // ------------------------------------------------------------------
    // Reference-style editor layout (Exit 7 red/black branding).
    // Fixed, non-scrolling screen: top bar / preview / transport /
    // timeline / tool panel / bottom tool bar. All editing actions wire
    // to the same functions as before; only the layout changed.
    // ------------------------------------------------------------------

    private val barColor = Color.rgb(22, 22, 24)
    private val panelBgColor = Color.rgb(27, 27, 29)
    private val tileBgColor = Color.rgb(38, 38, 40)
    private val grayTextColor = Color.rgb(170, 170, 175)

    private fun roundedBg(color: Int, radiusDp: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(color)
        }

    private fun buildInterface() {
        window.statusBarColor = bgColor
        window.navigationBarColor = barColor

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bgColor)
        }

        // ---------------- Top bar ----------------
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(barColor)
            setPadding(dp(6), dp(4), dp(10), dp(4))
        }

        val closeButton = TextView(this).apply {
            text = "✕"
            textSize = 19f
            setTextColor(whiteColor)
            gravity = Gravity.CENTER
            setOnClickListener { confirmCloseEditor() }
        }
        topBar.addView(closeButton, LinearLayout.LayoutParams(dp(42), dp(42)))

        val searchButton = TextView(this).apply {
            text = "⌕"
            textSize = 24f
            setTextColor(whiteColor)
            gravity = Gravity.CENTER
            setOnClickListener { comingSoon("Search") }
        }
        topBar.addView(searchButton, LinearLayout.LayoutParams(dp(42), dp(42)))

        val topSpacer = View(this)
        topBar.addView(topSpacer, LinearLayout.LayoutParams(0, dp(42), 1f))

        val qualityPill = TextView(this).apply {
            text = "HD  ▾"
            textSize = 13f
            setTextColor(whiteColor)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = roundedBg(tileBgColor, 10)
            setOnClickListener {
                toast("Export quality options are coming with Export")
            }
        }
        topBar.addView(
            qualityPill,
            LinearLayout.LayoutParams(dp(76), dp(36)).apply {
                rightMargin = dp(8)
            }
        )

        val exportButton = Button(this).apply {
            text = "Export"
            textSize = 14f
            isAllCaps = false
            setTextColor(whiteColor)
            setTypeface(null, Typeface.BOLD)
            background = roundedBg(redColor, 18)
            minHeight = 0
            minimumHeight = 0
            setPadding(dp(10), 0, dp(10), 0)
            setOnClickListener { showExportComingNext() }
        }
        topBar.addView(exportButton, LinearLayout.LayoutParams(dp(92), dp(36)))

        root.addView(topBar, LinearLayout.LayoutParams(-1, dp(50)))

        // ---------------- Preview ----------------
        previewFrame = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            setOnClickListener {
                if (clips.isEmpty()) pickMedia()
            }
        }

        previewMessage = TextView(this).apply {
            text = "＋\nTap to add photo or video"
            textSize = 16f
            setTextColor(grayTextColor)
            gravity = Gravity.CENTER
            setLineSpacing(dp(6).toFloat(), 1f)
        }

        videoSurface = SurfaceView(this).apply {
            visibility = View.GONE
            setZOrderMediaOverlay(true)
        }

        imageView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            visibility = View.GONE
        }

        videoSurface.holder.addCallback(
            object : SurfaceHolder.Callback {
                override fun surfaceCreated(holder: SurfaceHolder) {
                    videoPlayer?.setDisplay(holder)
                }

                override fun surfaceChanged(
                    holder: SurfaceHolder,
                    format: Int,
                    width: Int,
                    height: Int
                ) {
                    videoPlayer?.setDisplay(holder)
                }

                override fun surfaceDestroyed(holder: SurfaceHolder) {
                    try {
                        videoPlayer?.setDisplay(null)
                    } catch (_: Exception) {
                    }
                }
            }
        )

        previewFrame.addView(
            previewMessage,
            FrameLayout.LayoutParams(-1, -1)
        )
        previewFrame.addView(
            videoSurface,
            FrameLayout.LayoutParams(-1, -1)
        )
        previewFrame.addView(
            imageView,
            FrameLayout.LayoutParams(-1, -1)
        )

        // Preview takes all leftover height (about 40-50% of the screen).
        root.addView(
            previewFrame,
            LinearLayout.LayoutParams(-1, 0, 1f)
        )

        // ---------------- Transport row ----------------
        val transport = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(barColor)
            setPadding(dp(8), dp(2), dp(10), dp(2))
        }

        val expandButton = TextView(this).apply {
            text = "⛶"
            textSize = 19f
            setTextColor(whiteColor)
            gravity = Gravity.CENTER
            setOnClickListener { comingSoon("Fullscreen preview") }
        }
        transport.addView(expandButton, LinearLayout.LayoutParams(dp(42), dp(42)))

        val transportSpacerLeft = View(this)
        transport.addView(
            transportSpacerLeft,
            LinearLayout.LayoutParams(0, dp(42), 1f)
        )

        projectPlayButton = Button(this).apply {
            text = "▶  PLAY PROJECT"
            textSize = 12f
            isAllCaps = false
            setTextColor(Color.BLACK)
            setTypeface(null, Typeface.BOLD)
            background = roundedBg(whiteColor, 20)
            minHeight = 0
            minimumHeight = 0
            setPadding(dp(8), 0, dp(8), 0)
            setOnClickListener { toggleProjectPlayback() }
        }
        transport.addView(
            projectPlayButton,
            LinearLayout.LayoutParams(dp(172), dp(38))
        )

        val transportSpacerRight = View(this)
        transport.addView(
            transportSpacerRight,
            LinearLayout.LayoutParams(0, dp(42), 1f)
        )

        val undoButton = TextView(this).apply {
            text = "↩"
            textSize = 20f
            setTextColor(grayTextColor)
            gravity = Gravity.CENTER
            setOnClickListener { toast("Undo is coming next") }
        }
        transport.addView(undoButton, LinearLayout.LayoutParams(dp(40), dp(42)))

        val redoButton = TextView(this).apply {
            text = "↪"
            textSize = 20f
            setTextColor(grayTextColor)
            gravity = Gravity.CENTER
            setOnClickListener { toast("Redo is coming next") }
        }
        transport.addView(redoButton, LinearLayout.LayoutParams(dp(40), dp(42)))

        root.addView(transport, LinearLayout.LayoutParams(-1, dp(46)))

        // Time readout + timeline ruler, like the reference editor.
        val rulerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(barColor)
            setPadding(dp(12), dp(2), dp(12), dp(2))
        }

        positionLabel = TextView(this).apply {
            text = "00:00 / 00:00"
            textSize = 11f
            setTextColor(whiteColor)
            gravity = Gravity.CENTER_VERTICAL
        }
        rulerRow.addView(positionLabel, LinearLayout.LayoutParams(dp(104), dp(20)))

        val ruler = TextView(this).apply {
            text = "00:00      •      00:01      •      00:02      •      00:03      •      00:04"
            textSize = 10f
            setTextColor(grayTextColor)
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 1
        }
        rulerRow.addView(ruler, LinearLayout.LayoutParams(0, dp(20), 1f))

        root.addView(rulerRow, LinearLayout.LayoutParams(-1, dp(24)))

        playbackBar = SeekBar(this).apply {
            max = 1000
            progress = 0
            setBackgroundColor(barColor)
            setPadding(dp(14), 0, dp(14), 0)
            progressTintList =
                android.content.res.ColorStateList.valueOf(redColor)
            thumbTintList =
                android.content.res.ColorStateList.valueOf(whiteColor)
        }

        playbackBar.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(
                    seekBar: SeekBar?,
                    progress: Int,
                    fromUser: Boolean
                ) {
                    if (fromUser && selectedClipIndex in clips.indices) {
                        val clip = clips[selectedClipIndex]
                        val range = clip.trimEndMs - clip.trimStartMs
                        val newPosition =
                            clip.trimStartMs + range * progress / 1000

                        positionLabel.text =
                            "${newPosition / 1000}s / ${clip.trimEndMs / 1000}s"
                    }
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) {}

                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    val player = videoPlayer ?: return

                    if (videoPrepared &&
                        selectedClipIndex in clips.indices
                    ) {
                        val clip = clips[selectedClipIndex]
                        val range = clip.trimEndMs - clip.trimStartMs
                        val newPosition =
                            clip.trimStartMs +
                                range * playbackBar.progress / 1000

                        try {
                            player.seekTo(newPosition.toInt())
                            val sceneTime =
                                newPosition - clip.trimStartMs

                            updateTextOverlay(
                                selectedClipIndex,
                                sceneTime
                            )
                            updateEffectOverlay(
                                selectedClipIndex,
                                sceneTime
                            )
                        } catch (_: Exception) {
                        }
                    }
                }
            }
        )
        root.addView(playbackBar, LinearLayout.LayoutParams(-1, dp(26)))

        clipInfo = TextView(this).apply {
            text = "Select a clip to edit"
            textSize = 11f
            setTextColor(grayTextColor)
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setBackgroundColor(barColor)
            setPadding(dp(12), dp(2), dp(12), dp(4))
        }
        root.addView(clipInfo, LinearLayout.LayoutParams(-1, dp(22)))

        // Quick tiles beside the timeline, like the reference editor.
        val quickRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.rgb(19, 19, 21))
            setPadding(dp(10), dp(6), dp(10), dp(2))
        }

        fun quickTile(iconText: String, label: String, badge: String?) {
            val tileView = FrameLayout(this).apply {
                background = roundedBg(tileBgColor, 10)
                isClickable = true
                isFocusable = true
                setOnClickListener { comingSoon(label) }
            }
            val inner = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
            }
            val icon = TextView(this).apply {
                text = iconText
                textSize = 17f
                setTextColor(whiteColor)
                gravity = Gravity.CENTER
            }
            inner.addView(icon, LinearLayout.LayoutParams(-1, dp(26)))
            val tileLabel = TextView(this).apply {
                text = label
                textSize = 10f
                setTextColor(whiteColor)
                gravity = Gravity.CENTER
            }
            inner.addView(tileLabel, LinearLayout.LayoutParams(-1, dp(15)))
            tileView.addView(inner, FrameLayout.LayoutParams(-1, -1))
            if (badge != null) {
                val badgeView = TextView(this).apply {
                    text = badge
                    textSize = 9f
                    setTextColor(whiteColor)
                    setTypeface(null, Typeface.BOLD)
                    gravity = Gravity.CENTER
                    background = roundedBg(Color.rgb(240, 130, 20), 8)
                    setPadding(dp(6), dp(1), dp(6), dp(1))
                }
                tileView.addView(
                    badgeView,
                    FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END)
                )
            }
            quickRow.addView(
                tileView,
                LinearLayout.LayoutParams(dp(72), dp(52)).apply {
                    rightMargin = dp(8)
                }
            )
        }

        quickTile("🔇", "Mute clip", null)
        quickTile("✂", "AI clipper", "New")
        quickTile("🖼", "Cover", null)

        root.addView(quickRow, LinearLayout.LayoutParams(-1, dp(60)))

        // ---------------- Timeline ----------------
        val timelineWrap = FrameLayout(this).apply {
            setBackgroundColor(Color.rgb(19, 19, 21))
            setPadding(0, dp(6), 0, dp(2))
        }

        val lanes = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        videoTrack = createTrackLane(lanes, "VIDEO")
        photoTrack = createTrackLane(lanes, "PHOTO")
        textTrack = createTrackLane(lanes, "TEXT")
        effectsTrack = createTrackLane(lanes, "EFFECTS")
        audioTrack = createTrackLane(lanes, "AUDIO")

        timelineWrap.addView(
            lanes,
            FrameLayout.LayoutParams(-1, -2)
        )

        // Playhead: fixed line at the start of the clips, reference-style.
        val playhead = View(this).apply {
            setBackgroundColor(whiteColor)
            isClickable = false
            isFocusable = false
        }
        timelineWrap.addView(
            playhead,
            FrameLayout.LayoutParams(dp(2), -1).apply {
                leftMargin = dp(56)
                topMargin = dp(2)
                bottomMargin = dp(2)
            }
        )

        val playheadHandle = TextView(this).apply {
            text = "▼"
            textSize = 10f
            setTextColor(whiteColor)
            gravity = Gravity.CENTER
            isClickable = false
            isFocusable = false
        }
        timelineWrap.addView(
            playheadHandle,
            FrameLayout.LayoutParams(dp(18), dp(14)).apply {
                leftMargin = dp(48)
            }
        )

        root.addView(timelineWrap, LinearLayout.LayoutParams(-1, -2))

        // ---------------- Tool panel (slides above bottom bar) ----------------
        val toolPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(panelBgColor)
            setPadding(dp(10), dp(4), dp(10), dp(8))
            visibility = View.GONE
        }

        val panelHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val panelTitle = TextView(this).apply {
            text = ""
            textSize = 14f
            setTextColor(whiteColor)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER_VERTICAL
        }

        val panelPages = mutableMapOf<String, LinearLayout>()
        var openPanelName: String? = null
        val toolButtons = mutableMapOf<String, LinearLayout>()

        fun refreshToolSelection() {
            toolButtons.forEach { (name, button) ->
                val selected = name == openPanelName
                val icon = button.getChildAt(0) as TextView
                val label = button.getChildAt(1) as TextView
                icon.setTextColor(if (selected) redColor else whiteColor)
                label.setTextColor(
                    if (selected) redColor else grayTextColor
                )
            }
        }

        fun hideToolPanel() {
            openPanelName = null
            toolPanel.visibility = View.GONE
            refreshToolSelection()
        }

        fun showToolPanel(name: String) {
            if (openPanelName == name) {
                hideToolPanel()
                return
            }
            openPanelName = name
            panelTitle.text = name
            panelPages.forEach { (pageName, page) ->
                page.visibility =
                    if (pageName == name) View.VISIBLE else View.GONE
            }
            toolPanel.visibility = View.VISIBLE
            refreshToolSelection()
        }

        openToolPanel = { name -> showToolPanel(name) }

        val panelBack = TextView(this).apply {
            text = "‹"
            textSize = 26f
            setTextColor(whiteColor)
            gravity = Gravity.CENTER
            setOnClickListener { hideToolPanel() }
        }
        panelHeader.addView(panelBack, LinearLayout.LayoutParams(dp(38), dp(36)))
        panelHeader.addView(panelTitle, LinearLayout.LayoutParams(0, dp(36), 1f))

        val panelClose = TextView(this).apply {
            text = "✕"
            textSize = 15f
            setTextColor(grayTextColor)
            gravity = Gravity.CENTER
            setOnClickListener { hideToolPanel() }
        }
        panelHeader.addView(panelClose, LinearLayout.LayoutParams(dp(38), dp(36)))
        toolPanel.addView(panelHeader, LinearLayout.LayoutParams(-1, dp(36)))

        val panelContent = FrameLayout(this)
        toolPanel.addView(panelContent, LinearLayout.LayoutParams(-1, -2))

        fun panelPage(name: String): LinearLayout {
            val page = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                visibility = View.GONE
            }
            panelPages[name] = page
            panelContent.addView(page, FrameLayout.LayoutParams(-1, -2))
            return page
        }

        // Edit panel
        val editPage = panelPage("Edit")
        videoPlayButton = makeButton("PLAY VIDEO")
        videoPlayButton.setOnClickListener { toggleVideo() }
        addTileRow(editPage, listOf(
            tile("✂  Split") { splitClip() },
            tile("🗑  Delete") { deleteClip() }
        ), videoPlayButton)
        addTileRow(editPage, listOf(
            tile("Start −1s") { adjustTrim(-1000L, 0L) },
            tile("Start +1s") { adjustTrim(1000L, 0L) },
            tile("End −1s") { adjustTrim(0L, -1000L) },
            tile("End +1s") { adjustTrim(0L, 1000L) }
        ))

        // Audio panel
        val audioPage = panelPage("Audio")
        musicInfo = TextView(this).apply {
            text = "No music loaded"
            textSize = 12f
            setTextColor(grayTextColor)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(dp(4), dp(2), dp(4), dp(4))
        }
        audioPage.addView(musicInfo, LinearLayout.LayoutParams(-1, dp(22)))

        waveformView = WaveformView(this)
        audioPage.addView(waveformView, LinearLayout.LayoutParams(-1, dp(44)))

        musicPlayButton = makeButton("PLAY MUSIC")
        musicPlayButton.setOnClickListener { toggleMusic() }
        addTileRow(audioPage, listOf(
            tile("♫  Add music") { pickMusic() }
        ), musicPlayButton)
        addTileRow(audioPage, listOf(
            tile("Music start −1s") { adjustMusicTrim(-1000L, 0L) },
            tile("Music start +1s") { adjustMusicTrim(1000L, 0L) }
        ))
        addTileRow(audioPage, listOf(
            tile("Music end −1s") { adjustMusicTrim(0L, -1000L) },
            tile("Music end +1s") { adjustMusicTrim(0L, 1000L) }
        ))

        // Text panel
        val textPage = panelPage("Text")
        addTileRow(textPage, listOf(
            tile("T  Add text") { showTextEditor(-1) },
            tile("✎  Edit text") { editSelectedText() }
        ))
        addTileRow(textPage, listOf(
            tile("🗑  Delete text") { deleteSelectedText() },
            tile("Clear preview") {
                updateTextOverlay(selectedClipIndex, 0L, true)
            }
        ))

        // Overlay / add-media panel
        val overlayPage = panelPage("Overlay")
        addTileRow(overlayPage, listOf(
            tile("＋  Photo / video") { pickMedia() },
            tile("♫  Music") { pickMusic() }
        ))

        // Effects panel
        val effectsPage = panelPage("Effects")
        addTileRow(effectsPage, listOf(
            tile("✨  Add effect") { showEffectEditor(-1) },
            tile("✎  Edit effect") { editSelectedEffect() }
        ))
        addTileRow(effectsPage, listOf(
            tile("🗑  Delete effect") { deleteSelectedEffect() },
            tile("Clear preview") {
                updateEffectOverlay(selectedClipIndex, 0L, true)
            }
        ))

        // Adjust panel
        val adjustPage = panelPage("Adjust")
        addTileRow(adjustPage, listOf(
            tile("Photo −1s") { adjustPhotoDuration(-1000L) },
            tile("Photo +1s") { adjustPhotoDuration(1000L) }
        ))
        addTileRow(adjustPage, listOf(
            tile("Fit photos to music") { fitPhotosToMusic() },
            tile("Fit music to photos") { fitMusicToPhotos() }
        ))

        // Captions panel (captions are text clips in this editor)
        val captionsPage = panelPage("Captions")
        addTileRow(captionsPage, listOf(
            tile("CC  Add caption") { showTextEditor(-1) },
            tile("✎  Edit caption") { editSelectedText() }
        ))
        addTileRow(captionsPage, listOf(
            tile("🗑  Delete caption") { deleteSelectedText() },
            tile("Clear preview") {
                updateTextOverlay(selectedClipIndex, 0L, true)
            }
        ))

        // Filters panel (color filters live in the effect editor)
        val filtersPage = panelPage("Filters")
        addTileRow(filtersPage, listOf(
            tile("🎨  Add filter") { showEffectEditor(-1) },
            tile("✎  Edit filter") { editSelectedEffect() }
        ))
        addTileRow(filtersPage, listOf(
            tile("🗑  Delete filter") { deleteSelectedEffect() },
            tile("Clear preview") {
                updateEffectOverlay(selectedClipIndex, 0L, true)
            }
        ))

        root.addView(toolPanel, LinearLayout.LayoutParams(-1, -2))

        // ---------------- Bottom tool bar ----------------
        val bottomScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setBackgroundColor(barColor)
        }

        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(4), dp(6), dp(6))
        }

        val tools = listOf(
            "✂" to "Edit",
            "♫" to "Audio",
            "T" to "Text",
            "✨" to "Effects",
            "🖼" to "Overlay",
            "CC" to "Captions",
            "🎨" to "Filters",
            "🎚" to "Adjust",
            "😀" to "Stickers",
            "📝" to "Transcript",
            "▢" to "Aspect ratio",
            "▦" to "Background",
            "🎞" to "Templates"
        )

        tools.forEach { (iconText, name) ->
            val toolButton = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(2), dp(4), dp(2), dp(2))
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    if (panelPages.containsKey(name)) {
                        showToolPanel(name)
                    } else {
                        comingSoon(name)
                    }
                }
            }

            val icon = TextView(this).apply {
                text = iconText
                textSize = 20f
                setTextColor(whiteColor)
                gravity = Gravity.CENTER
            }
            toolButton.addView(icon, LinearLayout.LayoutParams(-1, dp(30)))

            val label = TextView(this).apply {
                text = name
                textSize = 10f
                setTextColor(grayTextColor)
                gravity = Gravity.CENTER
            }
            toolButton.addView(label, LinearLayout.LayoutParams(-1, dp(16)))

            toolButtons[name] = toolButton
            bottomBar.addView(
                toolButton,
                LinearLayout.LayoutParams(dp(62), dp(54))
            )
        }

        bottomScroll.addView(
            bottomBar,
            FrameLayout.LayoutParams(-2, -2)
        )
        root.addView(bottomScroll, LinearLayout.LayoutParams(-1, dp(64)))

        editorRoot = root

        renderTimeline()
        addEmptyTrackLabel(audioTrack, "＋ Add audio")

        // App opens on the home screen; editor is one tap away.
        showHome()
    }

    // ------------------------------------------------------------------
    // Home screen (layout structure matched to Lewis's reference
    // screenshot; Exit 7 red/black branding, no third-party assets).
    // One Activity: home view and editor view swap via setContentView.
    // ------------------------------------------------------------------

    private lateinit var editorRoot: View
    private var editorVisible = false
    private var openToolPanel: ((String) -> Unit)? = null

    private fun showEditor() {
        editorVisible = true
        setContentView(editorRoot)
    }

    private fun showHome() {
        editorVisible = false
        setContentView(buildHomeView())
    }

    override fun onBackPressed() {
        if (editorVisible) {
            showHome()
        } else {
            super.onBackPressed()
        }
    }

    private fun pickPhoto() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
        }
        startActivityForResult(intent, 100)
    }

    private fun comingSoon(feature: String) {
        toast("$feature is coming soon to Exit 7 AI Studio")
    }

    private fun buildHomeView(): View {
        window.statusBarColor = Color.rgb(120, 10, 18)
        window.navigationBarColor = whiteColor

        val homeRoot = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(whiteColor)
        }

        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(whiteColor)
        }
        scroll.addView(content, FrameLayout.LayoutParams(-1, -2))
        homeRoot.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        // ---- Colored header ----
        val header = FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    Color.rgb(190, 18, 30),
                    Color.rgb(90, 8, 16),
                    Color.rgb(12, 12, 14)
                )
            )
        }

        val headerTop = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(6))
        }

        val proPill = TextView(this).apply {
            text = "◆  EXIT 7 • Free AI music videos"
            textSize = 12f
            setTextColor(whiteColor)
            gravity = Gravity.CENTER
            background = roundedBg(Color.argb(70, 0, 0, 0), 18)
            setPadding(dp(14), dp(8), dp(14), dp(8))
        }
        headerTop.addView(proPill, LinearLayout.LayoutParams(-2, dp(36)))

        val headerSpacer = View(this)
        headerTop.addView(headerSpacer, LinearLayout.LayoutParams(0, dp(36), 1f))

        val searchButton = TextView(this).apply {
            text = "⌕"
            textSize = 22f
            setTextColor(whiteColor)
            gravity = Gravity.CENTER
            background = roundedBg(Color.argb(70, 0, 0, 0), 21)
            setOnClickListener { comingSoon("Search") }
        }
        headerTop.addView(searchButton, LinearLayout.LayoutParams(dp(42), dp(42)))

        header.addView(
            headerTop,
            FrameLayout.LayoutParams(-1, -2, Gravity.TOP)
        )

        val headline = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(8), dp(18), dp(64))
        }

        val headlineSmall = TextView(this).apply {
            text = "EXIT 7 AI STUDIO"
            textSize = 13f
            setTextColor(Color.rgb(255, 190, 195))
            setTypeface(null, Typeface.BOLD)
            letterSpacing = 0.1f
        }
        headline.addView(headlineSmall)

        val headlineBig = TextView(this).apply {
            text = "Your music video\nin one tap  ›"
            textSize = 30f
            setTextColor(whiteColor)
            setTypeface(null, Typeface.BOLD)
            setLineSpacing(dp(2).toFloat(), 1f)
            setPadding(0, dp(4), 0, 0)
        }
        headline.addView(headlineBig)

        header.addView(
            headline,
            FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)
        )

        content.addView(header, LinearLayout.LayoutParams(-1, dp(292)))

        // ---- New video / Edit photo cards (overlap the header) ----
        val cardsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(16), 0, dp(16), 0)
        }

        fun homeCard(
            iconText: String,
            label: String,
            badge: String?,
            action: () -> Unit
        ): FrameLayout {
            val card = FrameLayout(this).apply {
                background = roundedBg(Color.rgb(245, 245, 247), 18)
                isClickable = true
                isFocusable = true
                elevation = dp(3).toFloat()
                setOnClickListener { action() }
            }

            val inner = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
            }

            val icon = TextView(this).apply {
                text = iconText
                textSize = 22f
                setTextColor(whiteColor)
                gravity = Gravity.CENTER
                background = roundedBg(Color.rgb(18, 18, 20), 10)
            }
            inner.addView(icon, LinearLayout.LayoutParams(dp(42), dp(42)))

            val cardLabel = TextView(this).apply {
                text = label
                textSize = 16f
                setTextColor(Color.rgb(18, 18, 20))
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(0, dp(10), 0, 0)
            }
            inner.addView(cardLabel)

            card.addView(inner, FrameLayout.LayoutParams(-1, -1))

            if (badge != null) {
                val badgeView = TextView(this).apply {
                    text = badge
                    textSize = 10f
                    setTextColor(Color.rgb(60, 60, 65))
                    setTypeface(null, Typeface.BOLD)
                    gravity = Gravity.CENTER
                    background = roundedBg(whiteColor, 10)
                    setPadding(dp(8), dp(3), dp(8), dp(3))
                }
                card.addView(
                    badgeView,
                    FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END)
                        .apply {
                            topMargin = dp(8)
                            rightMargin = dp(8)
                        }
                )
            }

            return card
        }

        val newVideoCard = homeCard("＋", "New video", null) {
            showEditor()
            pickMedia()
        }
        cardsRow.addView(
            newVideoCard,
            LinearLayout.LayoutParams(0, dp(122), 1.55f).apply {
                rightMargin = dp(10)
            }
        )

        val editPhotoCard = homeCard("🖼", "Edit photo", "Photos") {
            showEditor()
            pickPhoto()
        }
        cardsRow.addView(
            editPhotoCard,
            LinearLayout.LayoutParams(0, dp(122), 1f)
        )

        content.addView(
            cardsRow,
            LinearLayout.LayoutParams(-1, dp(122)).apply {
                topMargin = -dp(52)
            }
        )

        // ---- Recent projects row ----
        val recentsScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(dp(16), dp(16), dp(16), dp(4))
        }
        val recentsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        fun recentTile(
            label: String,
            thumbnail: Bitmap?,
            action: (() -> Unit)?
        ): FrameLayout {
            val tileView = FrameLayout(this).apply {
                background = roundedBg(Color.rgb(28, 28, 30), 14)
                if (action != null) {
                    isClickable = true
                    isFocusable = true
                    setOnClickListener { action() }
                }
            }

            if (thumbnail != null) {
                val image = ImageView(this).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    setImageBitmap(thumbnail)
                }
                tileView.addView(image, FrameLayout.LayoutParams(-1, -1))
            }

            val tileLabel = TextView(this).apply {
                text = label
                textSize = 11f
                setTextColor(whiteColor)
                setTypeface(null, Typeface.BOLD)
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
                setPadding(dp(8), dp(4), dp(8), dp(7))
            }
            tileView.addView(
                tileLabel,
                FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)
            )

            return tileView
        }

        if (clips.isEmpty()) {
            // Honest empty state: no saved projects exist yet.
            val emptyTiles = listOf(
                "✂  No projects yet" to null,
                "＋  New video" to {
                    showEditor()
                    pickMedia()
                },
                "🖼  Edit photo" to {
                    showEditor()
                    pickPhoto()
                }
            )
            emptyTiles.forEach { (label, action) ->
                recentsRow.addView(
                    recentTile(label, null, action),
                    LinearLayout.LayoutParams(dp(104), dp(104)).apply {
                        rightMargin = dp(10)
                    }
                )
            }
        } else {
            clips.take(8).forEachIndexed { index, clip ->
                recentsRow.addView(
                    recentTile(
                        "✂  ${clip.name}",
                        getThumbnail(clip)
                    ) {
                        showEditor()
                        selectScene(index)
                    },
                    LinearLayout.LayoutParams(dp(104), dp(104)).apply {
                        rightMargin = dp(10)
                    }
                )
            }
        }

        recentsScroll.addView(recentsRow, FrameLayout.LayoutParams(-2, -2))
        content.addView(recentsScroll, LinearLayout.LayoutParams(-1, -2))

        // ---- Tools grid (3 columns) ----
        val homeTools: List<Triple<String, String, () -> Unit>> = listOf(
            Triple("🎬", "AutoCut") { comingSoon("AutoCut") },
            Triple("✨", "Retouch") { comingSoon("Retouch") },
            Triple("🖼", "Photo tools") {
                showEditor()
                openToolPanel?.invoke("Overlay")
            },
            Triple("🎥", "Shoot and record") {
                comingSoon("Shoot and record")
            },
            Triple("🪄", "Auto enhance") { comingSoon("Auto enhance") },
            Triple("🖼", "Cover maker") { comingSoon("Cover maker") },
            Triple("CC", "Auto captions") {
                showEditor()
                openToolPanel?.invoke("Text")
            },
            Triple("✂", "AI clipper") { comingSoon("AI clipper") },
            Triple("👤", "Remove background") {
                comingSoon("Remove background")
            },
            Triple("🤖", "AI photo editor") {
                showEditor()
                openToolPanel?.invoke("Effects")
            },
            Triple("☁", "Space") { comingSoon("Space") },
            Triple("⏩", "Adjust speed") { comingSoon("Adjust speed") }
        )

        homeTools.chunked(3).forEach { rowTools ->
            val gridRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(12), dp(10), dp(12), dp(10))
            }

            rowTools.forEach { (iconText, label, action) ->
                val cell = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    isClickable = true
                    isFocusable = true
                    setOnClickListener { action() }
                }

                val cellIcon = TextView(this).apply {
                    text = iconText
                    textSize = 24f
                    setTextColor(Color.rgb(25, 25, 28))
                    gravity = Gravity.CENTER
                }
                cell.addView(cellIcon, LinearLayout.LayoutParams(-1, dp(38)))

                val cellLabel = TextView(this).apply {
                    text = label
                    textSize = 12f
                    setTextColor(Color.rgb(25, 25, 28))
                    gravity = Gravity.CENTER
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                }
                cell.addView(cellLabel, LinearLayout.LayoutParams(-1, dp(18)))

                gridRow.addView(
                    cell,
                    LinearLayout.LayoutParams(0, dp(72), 1f)
                )
            }

            content.addView(gridRow, LinearLayout.LayoutParams(-1, -2))
        }

        val bottomPad = View(this)
        content.addView(bottomPad, LinearLayout.LayoutParams(-1, dp(18)))

        // ---- Bottom tab bar ----
        val tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(whiteColor)
            setPadding(dp(8), dp(4), dp(8), dp(6))
            elevation = dp(6).toFloat()
        }

        val tabs = listOf(
            Triple("✂", "Edit", true),
            Triple("🎞", "Templates", false),
            Triple("📁", "Library", false),
            Triple("👤", "Me", false)
        )

        tabs.forEach { (iconText, label, active) ->
            val tab = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    if (!active) comingSoon(label)
                }
            }

            val tabIcon = TextView(this).apply {
                text = iconText
                textSize = 20f
                setTextColor(
                    if (active) redColor else Color.rgb(150, 150, 155)
                )
                gravity = Gravity.CENTER
            }
            tab.addView(tabIcon, LinearLayout.LayoutParams(-1, dp(28)))

            val tabLabel = TextView(this).apply {
                text = label
                textSize = 11f
                setTextColor(
                    if (active) Color.rgb(18, 18, 20)
                    else Color.rgb(150, 150, 155)
                )
                if (active) setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
            }
            tab.addView(tabLabel, LinearLayout.LayoutParams(-1, dp(16)))

            tabBar.addView(tab, LinearLayout.LayoutParams(0, dp(52), 1f))
        }

        homeRoot.addView(tabBar, LinearLayout.LayoutParams(-1, dp(60)))

        return homeRoot
    }

    private fun confirmCloseEditor() {
        AlertDialog.Builder(this)
            .setTitle("Close editor?")
            .setMessage(
                "Go back to the home screen? " +
                    "Your clips stay loaded in the editor."
            )
            .setNegativeButton("Keep editing", null)
            .setPositiveButton("Close") { _, _ -> showHome() }
            .show()
    }

    private fun showExportComingNext() {
        AlertDialog.Builder(this)
            .setTitle("Export coming next")
            .setMessage(
                "Export is not built yet, so nothing was exported. " +
                    "It is the next feature to add to Exit 7 AI Studio."
            )
            .setPositiveButton("Got it", null)
            .show()
    }

    private fun createTrackLane(
        root: LinearLayout,
        label: String
    ): LinearLayout {
        val laneHeight = if (label == "VIDEO" || label == "PHOTO") {
            dp(62)
        } else {
            dp(44)
        }

        val icon = when (label) {
            "VIDEO" -> "🎬"
            "PHOTO" -> "🖼"
            "TEXT" -> "T"
            "EFFECTS" -> "FX"
            "AUDIO" -> "♫"
            else -> "•"
        }

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(2), dp(6), dp(2))
        }

        val chip = TextView(this).apply {
            text = "$icon\n$label"
            textSize = 8f
            setTextColor(grayTextColor)
            gravity = Gravity.CENTER
            background = roundedBg(Color.rgb(30, 30, 32), 8)
        }
        row.addView(chip, LinearLayout.LayoutParams(dp(44), -1))

        val track = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(3), dp(6), dp(3))
        }

        val horizontalScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            background = roundedBg(Color.rgb(26, 26, 28), 8)
            addView(track, FrameLayout.LayoutParams(-2, -1))
        }

        row.addView(
            horizontalScroll,
            LinearLayout.LayoutParams(0, -1, 1f).apply {
                leftMargin = dp(6)
            }
        )

        root.addView(
            row,
            LinearLayout.LayoutParams(-1, laneHeight)
        )

        return track
    }

    private fun sectionTitle(text: String): TextView =
        TextView(this).apply {
            this.text = text
            textSize = 11f
            setTextColor(grayTextColor)
            setTypeface(null, Typeface.BOLD)
            letterSpacing = 0.06f
            setPadding(dp(2), dp(10), dp(2), dp(4))
        }

    private fun makeButton(text: String): Button =
        Button(this).apply {
            this.text = text
            textSize = 12f
            isAllCaps = false
            setTextColor(whiteColor)
            background = roundedBg(tileBgColor, 10)
            minHeight = 0
            minimumHeight = 0
            setPadding(dp(6), dp(4), dp(6), dp(4))
        }

    private fun tile(
        label: String,
        action: () -> Unit
    ): Button = makeButton(label).apply {
        setOnClickListener { action() }
    }

    // One row of equal-width tool tiles inside a tool panel.
    private fun addTileRow(
        parent: LinearLayout,
        tiles: List<Button>,
        extra: Button? = null
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        val all = if (extra != null) tiles + extra else tiles
        all.forEach { button ->
            row.addView(
                button,
                LinearLayout.LayoutParams(0, dp(46), 1f).apply {
                    setMargins(dp(3), dp(3), dp(3), dp(3))
                }
            )
        }

        parent.addView(row, LinearLayout.LayoutParams(-1, dp(52)))
    }

    private fun addButtonRow(
        parent: LinearLayout,
        firstText: String,
        secondText: String,
        firstAction: () -> Unit,
        secondAction: () -> Unit
    ) {
        addTileRow(parent, listOf(
            tile(firstText, firstAction),
            tile(secondText, secondAction)
        ))
    }

    private fun pickMedia() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(
                Intent.EXTRA_MIME_TYPES,
                arrayOf("image/*", "video/*")
            )
        }
        startActivityForResult(intent, 100)
    }

    private fun pickMusic() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "audio/*"
        }
        startActivityForResult(intent, 101)
    }

    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return

        val uri = data?.data ?: return

        try {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: Exception) {
        }

        when (requestCode) {
            100 -> addClip(uri)
            101 -> showMusic(uri)
        }
    }

    private fun getMediaName(uri: Uri): String {
        var name = "New Clip"
        val cursor = contentResolver.query(uri, null, null, null, null)

        cursor?.use {
            if (it.moveToFirst()) {
                val index =
                    it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) name = it.getString(index) ?: name
            }
        }
        return name
    }

    private fun getVideoDuration(uri: Uri): Long {
        return try {
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(this, uri)
            val duration = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_DURATION
            )?.toLongOrNull() ?: 5000L
            retriever.release()
            duration.coerceAtLeast(1000L)
        } catch (_: Exception) {
            5000L
        }
    }

    private fun getThumbnail(clip: Clip): Bitmap? {
        return try {
            if (clip.isVideo) {
                val retriever = MediaMetadataRetriever()
                retriever.setDataSource(this, clip.uri)
                val bitmap = retriever.getFrameAtTime(
                    clip.trimStartMs * 1000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                )
                retriever.release()
                bitmap
            } else {
                contentResolver.openInputStream(clip.uri)?.use {
                    android.graphics.BitmapFactory.decodeStream(it)
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun addClip(uri: Uri) {
        stopProjectPlayback(true)

        val mime = contentResolver.getType(uri) ?: ""
        val isVideo = mime.startsWith("video")
        val duration = if (isVideo) getVideoDuration(uri) else 5000L

        clips.add(
            Clip(
                name = getMediaName(uri),
                uri = uri,
                isVideo = isVideo,
                durationMs = duration
            )
        )

        selectedClipIndex = clips.lastIndex
        renderTimeline()
        displaySelectedClip()
    }

    private fun renderVideoTrack() {
        renderTimeline()
    }

    private fun renderTimeline() {
        photoTrack.removeAllViews()
        videoTrack.removeAllViews()
        textTrack.removeAllViews()
        effectsTrack.removeAllViews()

        clips.forEachIndexed { index, clip ->
            val targetTrack = if (clip.isVideo) videoTrack else photoTrack
            targetTrack.addView(createTimelineClip(index, clip))
        }

        if (photoTrack.childCount == 0) {
            addEmptyTrackLabel(photoTrack, "＋ Add photo")
        }

        if (videoTrack.childCount == 0) {
            addEmptyTrackLabel(videoTrack, "＋ Add video")
        }

        textClips.forEachIndexed { index, textClip ->
            textTrack.addView(createTextTimelineClip(index, textClip))
        }

        if (textTrack.childCount == 0) {
            addEmptyTrackLabel(textTrack, "＋ Add text")
        }

        effectClips.forEachIndexed { index, effectClip ->
            effectsTrack.addView(
                createEffectTimelineClip(index, effectClip)
            )
        }

        if (effectsTrack.childCount == 0) {
            addEmptyTrackLabel(
                effectsTrack,
                "＋ Add effect"
            )
        }
    }

    private fun addEmptyTrackLabel(
        track: LinearLayout,
        message: String
    ) {
        val label = TextView(this).apply {
            text = message
            textSize = 11f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        track.addView(label)
    }

    private fun createTimelineClip(
        index: Int,
        clip: Clip
    ): View {
        val duration =
            (clip.trimEndMs - clip.trimStartMs).coerceAtLeast(1000L)

        val calculatedWidth =
            (duration / 1000f * timelinePixelsPerSecond).toInt()

        val tileWidth = calculatedWidth.coerceIn(dp(105), dp(360))

        val frame = FrameLayout(this).apply {
            setBackgroundColor(
                if (index == selectedClipIndex) redColor else tileColor
            )
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(13), dp(3), dp(13), dp(3))
            setOnClickListener {
                selectScene(index)
            }
        }

        val thumbnail = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setBackgroundColor(Color.BLACK)
            val bitmap = getThumbnail(clip)
            if (bitmap != null) setImageBitmap(bitmap)
        }

        content.addView(thumbnail, LinearLayout.LayoutParams(-1, dp(30)))

        val type = if (clip.isVideo) "VIDEO" else "PHOTO"
        val name = if (clip.partLabel.isNotEmpty()) {
            clip.partLabel
        } else {
            clip.name
        }

        val label = TextView(this).apply {
            text = "$type • ${duration / 1000L}s\n$name"
            textSize = 9f
            setTextColor(whiteColor)
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
        }

        content.addView(label, LinearLayout.LayoutParams(-1, dp(22)))

        frame.addView(content, FrameLayout.LayoutParams(-1, -1))

        val leftHandle = View(this).apply {
            setBackgroundColor(Color.WHITE)
        }
        val rightHandle = View(this).apply {
            setBackgroundColor(Color.WHITE)
        }

        frame.addView(
            leftHandle,
            FrameLayout.LayoutParams(dp(10), -1, Gravity.START)
        )
        frame.addView(
            rightHandle,
            FrameLayout.LayoutParams(dp(10), -1, Gravity.END)
        )

        installTrimHandle(leftHandle, index, true)
        installTrimHandle(rightHandle, index, false)

        frame.setOnClickListener {
            selectScene(index)
        }

        frame.layoutParams = LinearLayout.LayoutParams(
            tileWidth,
            dp(54)
        ).apply {
            marginEnd = dp(6)
        }

        return frame
    }

    private fun selectScene(index: Int) {
        if (index !in clips.indices) return
        stopProjectPlayback(true)
        selectedClipIndex = index
        renderTimeline()
        displaySelectedClip()
    }

    private fun createTextTimelineClip(
        index: Int,
        textClip: TextClip
    ): View {
        val duration = textClip.durationMs.coerceAtLeast(500L)
        val width = (duration / 1000f * timelinePixelsPerSecond)
            .toInt().coerceIn(dp(105), dp(300))

        val tile = TextView(this).apply {
            text = "T  ${textClip.text}\n${textClip.durationMs / 1000L}s"
            textSize = 11f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(dp(8), dp(5), dp(8), dp(5))
            setBackgroundColor(
                if (index == selectedTextClipIndex) redColor
                else Color.rgb(85, 55, 95)
            )

            setOnClickListener {
                selectedTextClipIndex = index
                selectedClipIndex = textClip.sceneIndex
                renderTimeline()
                displaySelectedClip()
                updateTextOverlay(
                    textClip.sceneIndex,
                    textClip.startMs
                )
                toast("Text selected. Tap EDIT SELECTED TEXT to change it.")
            }

            setOnLongClickListener {
                selectedTextClipIndex = index
                editSelectedText()
                true
            }
        }

        tile.layoutParams = LinearLayout.LayoutParams(
            width,
            dp(36)
        ).apply {
            marginEnd = dp(6)
        }

        return tile
    }

    private fun createEffectTimelineClip(
        index: Int,
        effectClip: EffectClip
    ): View {
        val duration = effectClip.durationMs.coerceAtLeast(500L)
        val width = (duration / 1000f * timelinePixelsPerSecond)
            .toInt().coerceIn(dp(105), dp(300))

        val tile = TextView(this).apply {
            text = "FX  ${effectClip.name}\n${effectClip.durationMs / 1000L}s"
            textSize = 11f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(dp(8), dp(5), dp(8), dp(5))
            setBackgroundColor(
                if (index == selectedEffectClipIndex) redColor
                else Color.rgb(105, 65, 35)
            )

            setOnClickListener {
                selectedEffectClipIndex = index
                selectedClipIndex = effectClip.sceneIndex
                renderTimeline()
                displaySelectedClip()
                updateEffectOverlay(
                    effectClip.sceneIndex,
                    effectClip.startMs,
                    true
                )
                toast("Effect selected. Tap EDIT SELECTED EFFECT to change it.")
            }

            setOnLongClickListener {
                selectedEffectClipIndex = index
                editSelectedEffect()
                true
            }
        }

        tile.layoutParams = LinearLayout.LayoutParams(
            width,
            dp(36)
        ).apply {
            marginEnd = dp(6)
        }

        return tile
    }

    private fun installTrimHandle(
        handle: View,
        clipIndex: Int,
        isLeftHandle: Boolean
    ) {
        var downX = 0f
        var originalStart = 0L
        var originalEnd = 0L
        var changed = false

        handle.setOnTouchListener { view, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    if (clipIndex !in clips.indices) {
                        return@setOnTouchListener false
                    }

                    stopProjectPlayback(true)
                    selectedClipIndex = clipIndex

                    val clip = clips[clipIndex]
                    originalStart = clip.trimStartMs
                    originalEnd = clip.trimEndMs
                    downX = event.rawX
                    changed = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    if (clipIndex !in clips.indices) {
                        return@setOnTouchListener true
                    }

                    val clip = clips[clipIndex]
                    val deltaPixels = event.rawX - downX
                    val density = resources.displayMetrics.density
                    val deltaMs =
                        (deltaPixels / density /
                            timelinePixelsPerSecond * 1000f).toLong()

                    if (isLeftHandle) {
                        clip.trimStartMs =
                            (originalStart + deltaMs)
                                .coerceIn(0L, originalEnd - 1000L)
                    } else {
                        clip.trimEndMs =
                            (originalEnd + deltaMs)
                                .coerceIn(
                                    originalStart + 1000L,
                                    clip.durationMs
                                )
                    }

                    changed = true
                    true
                }

                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL -> {
                    if (clipIndex in clips.indices && changed) {
                        val clip = clips[clipIndex]
                        clipInfo.text =
                            "${clip.name} | Start ${clip.trimStartMs / 1000}s | " +
                                "End ${clip.trimEndMs / 1000}s"

                        renderTimeline()
                        displaySelectedClip()
                    }
                    view.performClick()
                    true
                }

                else -> true
            }
        }
    }

    private fun showTextEditor(editIndex: Int) {
        if (selectedClipIndex !in clips.indices) {
            toast("Select a photo or video first")
            return
        }

        val editing = editIndex in textClips.indices
        val existing = if (editing) textClips[editIndex] else null
        val scene = existing?.sceneIndex ?: selectedClipIndex

        if (scene !in clips.indices) {
            toast("Select a valid scene first")
            return
        }

        val sceneLength =
            (clips[scene].trimEndMs - clips[scene].trimStartMs)
                .coerceAtLeast(1000L)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(4))
        }

        fun editorLabel(value: String): TextView =
            TextView(this).apply {
                text = value
                textSize = 13f
                setTextColor(Color.WHITE)
                setPadding(0, dp(8), 0, dp(4))
            }

        val textInput = EditText(this).apply {
            setText(existing?.text ?: "")
            hint = "Type your text here"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            setSingleLine(false)
            minLines = 2
            setPadding(dp(10), dp(8), dp(10), dp(8))
            setBackgroundColor(Color.rgb(55, 55, 55))
        }

        layout.addView(editorLabel("TEXT / CAPTION"))
        layout.addView(
            textInput,
            LinearLayout.LayoutParams(-1, dp(90))
        )

        val startInput = createNumberInput(
            ((existing?.startMs ?: 0L) / 1000L).toString(),
            "Start time in seconds"
        )

        layout.addView(editorLabel("START TIME (SECONDS)"))
        layout.addView(
            startInput,
            LinearLayout.LayoutParams(-1, dp(50))
        )

        val durationInput = createNumberInput(
            ((existing?.durationMs ?: sceneLength) / 1000L)
                .coerceAtLeast(1L).toString(),
            "Duration in seconds"
        )

        layout.addView(editorLabel("DURATION (SECONDS)"))
        layout.addView(
            durationInput,
            LinearLayout.LayoutParams(-1, dp(50))
        )

        val sizeInput = createNumberInput(
            (existing?.size ?: 28f).toInt().toString(),
            "Text size"
        )

        layout.addView(editorLabel("TEXT SIZE"))
        layout.addView(
            sizeInput,
            LinearLayout.LayoutParams(-1, dp(50))
        )

        val colorSpinner = Spinner(this)
        val colorNames = textColors.map { it.first }
        colorSpinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            colorNames
        )

        val currentColorIndex = textColors.indexOfFirst {
            it.second == (existing?.color ?: Color.WHITE)
        }
        colorSpinner.setSelection(
            if (currentColorIndex >= 0) currentColorIndex else 0
        )

        layout.addView(editorLabel("TEXT COLOR"))
        layout.addView(colorSpinner)

        val boldCheck = CheckBox(this).apply {
            text = "Bold text"
            setTextColor(Color.WHITE)
            isChecked = existing?.bold ?: true
        }
        layout.addView(boldCheck)

        val dialog = AlertDialog.Builder(this)
            .setTitle(if (editing) "EDIT TEXT" else "ADD TEXT")
            .setView(layout)
            .setNegativeButton("CANCEL", null)
            .setPositiveButton(
                if (editing) "SAVE CHANGES" else "ADD TO TIMELINE",
                null
            )
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener {
                    val words = textInput.text.toString().trim()

                    if (words.isEmpty()) {
                        textInput.error = "Enter some text"
                        return@setOnClickListener
                    }

                    val startSeconds =
                        startInput.text.toString().toLongOrNull() ?: 0L

                    val durationSeconds =
                        durationInput.text.toString().toLongOrNull() ?: 1L

                    val size =
                        sizeInput.text.toString().toFloatOrNull() ?: 28f

                    val startMs =
                        (startSeconds.coerceAtLeast(0L) * 1000L)
                            .coerceAtMost(sceneLength - 500L)

                    val durationMs =
                        (durationSeconds.coerceAtLeast(1L) * 1000L)
                            .coerceAtMost(sceneLength - startMs)
                            .coerceAtLeast(500L)

                    val chosenColor =
                        textColors[colorSpinner.selectedItemPosition].second

                    if (editing) {
                        val item = textClips[editIndex]
                        item.text = words
                        item.startMs = startMs
                        item.durationMs = durationMs
                        item.color = chosenColor
                        item.size = size.coerceIn(12f, 90f)
                        item.bold = boldCheck.isChecked
                        selectedTextClipIndex = editIndex
                    } else {
                        textClips.add(
                            TextClip(
                                text = words,
                                sceneIndex = scene,
                                startMs = startMs,
                                durationMs = durationMs,
                                color = chosenColor,
                                size = size.coerceIn(12f, 90f),
                                bold = boldCheck.isChecked
                            )
                        )
                        selectedTextClipIndex = textClips.lastIndex
                    }

                    selectedClipIndex = scene
                    renderTimeline()
                    displaySelectedClip()
                    updateTextOverlay(scene, startMs)
                    toast(if (editing) "Text updated" else "Text added")
                    dialog.dismiss()
                }
        }

        dialog.show()
    }

    private fun editSelectedText() {
        if (selectedTextClipIndex !in textClips.indices) {
            toast("Select a text clip first")
            return
        }
        showTextEditor(selectedTextClipIndex)
    }

    private fun deleteSelectedText() {
        if (selectedTextClipIndex !in textClips.indices) {
            toast("Select a text clip first")
            return
        }

        textClips.removeAt(selectedTextClipIndex)
        selectedTextClipIndex = -1
        removeTextOverlay()
        renderTimeline()
        toast("Text clip deleted")
    }

    private fun removeTextOverlay() {
        textOverlay?.let {
            previewFrame.removeView(it)
        }
        textOverlay = null
        activeTextClipIndex = -1
    }

    private fun updateTextOverlay(
        sceneIndex: Int,
        sceneTimeMs: Long,
        forceRefresh: Boolean = false
    ) {
        if (!::previewFrame.isInitialized) return

        val matchingIndex = textClips.indexOfFirst { item ->
            item.sceneIndex == sceneIndex &&
                sceneTimeMs >= item.startMs &&
                sceneTimeMs < item.startMs + item.durationMs
        }

        if (matchingIndex < 0) {
            removeTextOverlay()
            return
        }

        if (!forceRefresh && activeTextClipIndex == matchingIndex &&
            textOverlay != null
        ) {
            return
        }

        removeTextOverlay()

        val item = textClips[matchingIndex]

        val overlay = TextView(this).apply {
            text = item.text
            textSize = item.size
            setTextColor(item.color)
            typeface = if (item.bold) {
                Typeface.DEFAULT_BOLD
            } else {
                Typeface.DEFAULT
            }
            gravity = Gravity.CENTER
            setShadowLayer(5f, 2f, 2f, Color.BLACK)
            setPadding(dp(8), dp(4), dp(8), dp(4))
            setBackgroundColor(Color.TRANSPARENT)
            isClickable = true
        }

        textOverlay = overlay
        activeTextClipIndex = matchingIndex

        previewFrame.addView(
            overlay,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.START
            )
        )

        overlay.post {
            positionTextOverlay(item, overlay)
        }

        installTextDrag(overlay, item)
    }

    private fun positionTextOverlay(
        item: TextClip,
        overlay: TextView
    ) {
        val frameWidth = previewFrame.width.toFloat()
        val frameHeight = previewFrame.height.toFloat()

        if (frameWidth <= 0f || frameHeight <= 0f) return

        overlay.x = (item.x * frameWidth - overlay.width / 2f)
            .coerceIn(0f, (frameWidth - overlay.width).coerceAtLeast(0f))

        overlay.y = (item.y * frameHeight - overlay.height / 2f)
            .coerceIn(0f, (frameHeight - overlay.height).coerceAtLeast(0f))
    }

    private fun installTextDrag(
        overlay: TextView,
        item: TextClip
    ) {
        var downRawX = 0f
        var downRawY = 0f
        var originalX = 0f
        var originalY = 0f

        overlay.setOnTouchListener { view, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    originalX = view.x
                    originalY = view.y
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val newX = originalX + event.rawX - downRawX
                    val newY = originalY + event.rawY - downRawY

                    view.x = newX.coerceIn(
                        0f,
                        (previewFrame.width - view.width).coerceAtLeast(0).toFloat()
                    )

                    view.y = newY.coerceIn(
                        0f,
                        (previewFrame.height - view.height).coerceAtLeast(0).toFloat()
                    )

                    val frameWidth = previewFrame.width.toFloat()
                    val frameHeight = previewFrame.height.toFloat()

                    if (frameWidth > 0f && frameHeight > 0f) {
                        item.x = (view.x + view.width / 2f) / frameWidth
                        item.y = (view.y + view.height / 2f) / frameHeight
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    toast("Text position updated")
                    true
                }

                else -> true
            }
        }
    }

    private fun showEffectEditor(editIndex: Int) {
        if (selectedClipIndex !in clips.indices) {
            toast("Select a photo or video first")
            return
        }

        val editing = editIndex in effectClips.indices
        val existing = if (editing) effectClips[editIndex] else null
        val scene = existing?.sceneIndex ?: selectedClipIndex

        if (scene !in clips.indices) {
            toast("Select a valid scene first")
            return
        }

        val sceneLength =
            (clips[scene].trimEndMs - clips[scene].trimStartMs)
                .coerceAtLeast(1000L)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(4))
        }

        fun effectLabel(value: String): TextView =
            TextView(this).apply {
                text = value
                textSize = 13f
                setTextColor(Color.WHITE)
                setPadding(0, dp(8), 0, dp(4))
            }

        val effectSpinner = Spinner(this)
        effectSpinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            effectNames
        )

        val selectedEffect = effectNames.indexOf(existing?.name)
        effectSpinner.setSelection(
            if (selectedEffect >= 0) selectedEffect else 0
        )

        layout.addView(effectLabel("CHOOSE EFFECT"))
        layout.addView(effectSpinner)

        val startInput = createNumberInput(
            ((existing?.startMs ?: 0L) / 1000L).toString(),
            "Start time in seconds"
        )

        layout.addView(effectLabel("START TIME (SECONDS)"))
        layout.addView(
            startInput,
            LinearLayout.LayoutParams(-1, dp(50))
        )

        val durationInput = createNumberInput(
            ((existing?.durationMs ?: sceneLength) / 1000L)
                .coerceAtLeast(1L).toString(),
            "Duration in seconds"
        )

        layout.addView(effectLabel("DURATION (SECONDS)"))
        layout.addView(
            durationInput,
            LinearLayout.LayoutParams(-1, dp(50))
        )

        val dialog = AlertDialog.Builder(this)
            .setTitle(if (editing) "EDIT EFFECT" else "ADD EFFECT")
            .setView(layout)
            .setNegativeButton("CANCEL", null)
            .setPositiveButton(
                if (editing) "SAVE CHANGES" else "ADD TO TIMELINE",
                null
            )
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener {
                    val startSeconds =
                        startInput.text.toString().toLongOrNull() ?: 0L

                    val durationSeconds =
                        durationInput.text.toString().toLongOrNull() ?: 1L

                    val startMs =
                        (startSeconds.coerceAtLeast(0L) * 1000L)
                            .coerceAtMost(sceneLength - 500L)

                    val durationMs =
                        (durationSeconds.coerceAtLeast(1L) * 1000L)
                            .coerceAtMost(sceneLength - startMs)
                            .coerceAtLeast(500L)

                    val chosenName =
                        effectNames[effectSpinner.selectedItemPosition]

                    if (editing) {
                        val item = effectClips[editIndex]
                        item.name = chosenName
                        item.startMs = startMs
                        item.durationMs = durationMs
                        selectedEffectClipIndex = editIndex
                    } else {
                        effectClips.add(
                            EffectClip(
                                name = chosenName,
                                sceneIndex = scene,
                                startMs = startMs,
                                durationMs = durationMs
                            )
                        )
                        selectedEffectClipIndex = effectClips.lastIndex
                    }

                    selectedClipIndex = scene
                    renderTimeline()
                    displaySelectedClip()
                    updateEffectOverlay(scene, startMs, true)

                    toast(
                        if (editing) "Effect updated"
                        else "Effect added to timeline"
                    )
                    dialog.dismiss()
                }
        }

        dialog.show()
    }

    private fun editSelectedEffect() {
        if (selectedEffectClipIndex !in effectClips.indices) {
            toast("Select an effect clip first")
            return
        }
        showEffectEditor(selectedEffectClipIndex)
    }

    private fun deleteSelectedEffect() {
        if (selectedEffectClipIndex !in effectClips.indices) {
            toast("Select an effect clip first")
            return
        }

        effectClips.removeAt(selectedEffectClipIndex)
        selectedEffectClipIndex = -1
        removeEffectOverlay()
        renderTimeline()

        if (selectedClipIndex in clips.indices) {
            updateEffectOverlay(selectedClipIndex, 0L, true)
        }

        toast("Effect deleted")
    }

    private fun removeEffectOverlay() {
        effectOverlay?.let {
            previewFrame.removeView(it)
        }
        effectOverlay = null
        activeEffectClipIndex = -1

        if (::imageView.isInitialized) {
            imageView.colorFilter = null
        }
    }

    private fun updateEffectOverlay(
        sceneIndex: Int,
        sceneTimeMs: Long,
        forceRefresh: Boolean = false
    ) {
        if (!::previewFrame.isInitialized) return

        val matchingIndex = effectClips.indexOfFirst { item ->
            item.sceneIndex == sceneIndex &&
                sceneTimeMs >= item.startMs &&
                sceneTimeMs < item.startMs + item.durationMs
        }

        if (matchingIndex < 0) {
            removeEffectOverlay()
            return
        }

        if (!forceRefresh && activeEffectClipIndex == matchingIndex) {
            return
        }

        val item = effectClips[matchingIndex]
        activeEffectClipIndex = matchingIndex

        val matrix = ColorMatrix()
        var tintColor = Color.TRANSPARENT
        var tintAlpha = 0.0f

        when (item.name) {
            "Black & White" -> {
                matrix.setSaturation(0f)
                tintColor = Color.GRAY
                tintAlpha = 0.10f
            }

            "Sepia" -> {
                matrix.set(
                    floatArrayOf(
                        0.393f, 0.769f, 0.189f, 0f, 0f,
                        0.349f, 0.686f, 0.168f, 0f, 0f,
                        0.272f, 0.534f, 0.131f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                tintColor = Color.rgb(145, 85, 35)
                tintAlpha = 0.22f
            }

            "Vintage" -> {
                matrix.set(
                    floatArrayOf(
                        0.90f, 0.25f, 0.08f, 0f, 8f,
                        0.12f, 0.82f, 0.08f, 0f, 5f,
                        0.06f, 0.18f, 0.68f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                tintColor = Color.rgb(160, 105, 55)
                tintAlpha = 0.18f
            }

            "Cool" -> {
                matrix.set(
                    floatArrayOf(
                        0.92f, 0f, 0f, 0f, 0f,
                        0f, 1.00f, 0f, 0f, 0f,
                        0f, 0f, 1.18f, 0f, 8f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                tintColor = Color.rgb(40, 105, 220)
                tintAlpha = 0.16f
            }

            "Warm" -> {
                matrix.set(
                    floatArrayOf(
                        1.15f, 0f, 0f, 0f, 8f,
                        0f, 1.03f, 0f, 0f, 2f,
                        0f, 0f, 0.86f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                tintColor = Color.rgb(255, 145, 45)
                tintAlpha = 0.15f
            }

            "Red Tint" -> {
                matrix.setSaturation(0.85f)
                tintColor = Color.RED
                tintAlpha = 0.28f
            }
        }

        if (::imageView.isInitialized && imageView.visibility == View.VISIBLE) {
            imageView.colorFilter = ColorMatrixColorFilter(matrix)
        } else if (::imageView.isInitialized) {
            imageView.colorFilter = null
        }

        if (effectOverlay == null) {
            effectOverlay = View(this).apply {
                isClickable = false
                isFocusable = false
            }

            previewFrame.addView(
                effectOverlay,
                FrameLayout.LayoutParams(-1, -1)
            )
        }

        effectOverlay?.apply {
            setBackgroundColor(tintColor)
            alpha = tintAlpha
            visibility = if (tintAlpha > 0f) View.VISIBLE else View.GONE
        }
    }

    private fun releaseVideoPlayer() {
        videoPrepared = false
        try {
            videoPlayer?.setOnPreparedListener(null)
            videoPlayer?.setOnCompletionListener(null)
            videoPlayer?.setOnErrorListener(null)
            videoPlayer?.stop()
            videoPlayer?.release()
        } catch (_: Exception) {
        }
        videoPlayer = null
    }

    private fun displaySelectedClip() {
        releaseVisualizer()
        releaseVideoPlayer()
        removeTextOverlay()
        removeEffectOverlay()

        imageView.setImageURI(null)
        imageView.scaleX = 1f
        imageView.scaleY = 1f
        imageView.translationX = 0f
        imageView.translationY = 0f

        if (selectedClipIndex !in clips.indices) {
            imageView.visibility = View.GONE
            videoSurface.visibility = View.GONE
            previewMessage.visibility = View.VISIBLE
            clipInfo.text = "No clip selected"
            videoPlayButton.text = "PLAY VIDEO"
            playbackBar.progress = 0
            positionLabel.text = "0s / 0s"
            waveformView.clearWaveform()
            return
        }

        val clip = clips[selectedClipIndex]

        clipInfo.text =
            "${clip.name} | Start: ${clip.trimStartMs / 1000}s | " +
                "End: ${clip.trimEndMs / 1000}s"

        previewMessage.visibility = View.GONE
        playbackBar.progress = 0
        videoPlayButton.text = "PLAY VIDEO"

        if (!projectPlaybackActive) {
            projectPlayButton.text = "PLAY PROJECT"
        }

        if (clip.isVideo) {
            imageView.visibility = View.GONE
            videoSurface.visibility = View.VISIBLE
            waveformView.clearWaveform()
            videoPlayButton.text = "LOADING VIDEO"

            try {
                val player = MediaPlayer()
                videoPlayer = player

                player.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                        .build()
                )

                player.setDisplay(videoSurface.holder)

                player.setOnPreparedListener { preparedPlayer ->
                    if (videoPlayer !== preparedPlayer) {
                        return@setOnPreparedListener
                    }

                    videoPrepared = true
                    preparedPlayer.seekTo(clip.trimStartMs.toInt())
                    videoPlayButton.text = "PLAY VIDEO"

                    positionLabel.text =
                        "${clip.trimStartMs / 1000}s / ${clip.trimEndMs / 1000}s"

                    requestAudioPermissionAndStartVisualizer(preparedPlayer)

                    if (projectPlaybackActive && !projectPlaybackPaused) {
                        try {
                            preparedPlayer.start()
                            videoPlayButton.text = "PAUSE VIDEO"
                            projectPlayButton.text = "PAUSE PROJECT"
                        } catch (_: Exception) {
                            advanceProjectClip()
                        }
                    } else {
                        updateTextOverlay(selectedClipIndex, 0L)
                        updateEffectOverlay(selectedClipIndex, 0L, true)
                    }
                }

                player.setOnCompletionListener {
                    if (projectPlaybackActive && !projectPlaybackPaused) {
                        advanceProjectClip()
                    } else {
                        videoPlayButton.text = "PLAY VIDEO"
                        waveformView.clearWaveform()
                    }
                }

                player.setOnErrorListener { _, _, _ ->
                    videoPrepared = false
                    releaseVisualizer()

                    if (projectPlaybackActive) {
                        toast("Video error. Moving to next clip.")
                        advanceProjectClip()
                    } else {
                        toast("Unable to play video")
                    }
                    true
                }

                player.setDataSource(this, clip.uri)
                player.prepareAsync()
            } catch (_: Exception) {
                releaseVideoPlayer()
                if (projectPlaybackActive) {
                    toast("Unable to load clip. Skipping it.")
                    advanceProjectClip()
                } else {
                    toast("Unable to load video")
                    videoPlayButton.text = "PLAY VIDEO"
                    projectPlayButton.text = "PLAY PROJECT"
                }
            }
        } else {
            videoSurface.visibility = View.GONE
            imageView.visibility = View.VISIBLE

            try {
                imageView.setImageURI(clip.uri)
            } catch (_: Exception) {
                toast("Unable to display this photo")
            }

            videoPlayButton.text = "PHOTO CLIP"
            positionLabel.text =
                "Photo clip: ${(clip.trimEndMs - clip.trimStartMs) / 1000L} seconds"

            waveformView.clearWaveform()
            updateTextOverlay(selectedClipIndex, 0L)
            updateEffectOverlay(selectedClipIndex, 0L, true)
        }
    }

    private fun updatePlaybackPosition(clip: Clip, position: Long) {
        val range = (clip.trimEndMs - clip.trimStartMs).coerceAtLeast(1L)
        val progress =
            ((position - clip.trimStartMs) * 1000L / range)
                .coerceIn(0L, 1000L)

        playbackBar.progress = progress.toInt()
        positionLabel.text =
            "${position / 1000}s / ${clip.trimEndMs / 1000}s"
    }

    private fun applyPhotoMotion(progress: Float) {
        val p = progress.coerceIn(0f, 1f)

        when (selectedClipIndex % 3) {
            0 -> {
                val scale = 1f + 0.16f * p
                imageView.scaleX = scale
                imageView.scaleY = scale
                imageView.translationX = 0f
                imageView.translationY = 0f
            }

            1 -> {
                val scale = 1.16f - 0.16f * p
                imageView.scaleX = scale
                imageView.scaleY = scale
                imageView.translationX = 0f
                imageView.translationY = 0f
            }

            else -> {
                imageView.scaleX = 1.12f
                imageView.scaleY = 1.12f
                imageView.translationX =
                    (p - 0.5f) * imageView.width * 0.08f
                imageView.translationY =
                    (0.5f - p) * imageView.height * 0.04f
            }
        }
    }

    private fun adjustPhotoDuration(changeMs: Long) {
        if (selectedClipIndex !in clips.indices) {
            toast("Select a photo first")
            return
        }

        val clip = clips[selectedClipIndex]
        if (clip.isVideo) {
            toast("Select a photo to change photo duration")
            return
        }

        stopProjectPlayback(true)

        val currentLength =
            (clip.trimEndMs - clip.trimStartMs).coerceAtLeast(1000L)

        val newLength = (currentLength + changeMs).coerceAtLeast(1000L)

        clip.durationMs = newLength
        clip.trimStartMs = 0L
        clip.trimEndMs = newLength

        renderTimeline()
        displaySelectedClip()
        toast("Photo duration set to ${newLength / 1000L} seconds")
    }

    private fun startProjectPlayback() {
        if (clips.isEmpty()) {
            toast("Add photos or videos first")
            return
        }

        if (musicPlayer != null && !musicPrepared) {
            toast("Music is still loading")
            return
        }

        handler.removeCallbacks(photoAdvanceRunnable)

        projectPlaybackActive = true
        projectPlaybackPaused = false
        projectAdvanceInProgress = false
        selectedClipIndex = 0

        renderTimeline()

        musicPlayer?.let { music ->
            try {
                if (music.isPlaying) music.pause()

                val startAt =
                    musicTrimStartMs.coerceIn(0L, musicTrimEndMs)

                music.seekTo(startAt.toInt())

                if (startAt < musicTrimEndMs) {
                    music.start()
                    musicPlayButton.text = "PAUSE MUSIC"
                    requestAudioPermissionAndStartVisualizer(music)
                } else {
                    musicPlayButton.text = "PLAY MUSIC"
                }
            } catch (_: Exception) {
                toast("Unable to start music")
            }
        }

        projectPlayButton.text = "PAUSE PROJECT"
        playCurrentProjectClip()
    }

    private fun playCurrentProjectClip() {
        if (!projectPlaybackActive || projectPlaybackPaused) return

        if (selectedClipIndex !in clips.indices) {
            finishProjectPlayback()
            return
        }

        projectAdvanceInProgress = false
        handler.removeCallbacks(photoAdvanceRunnable)

        photoClipDeadlineMs = 0L
        photoClipRemainingMs = 0L

        val clip = clips[selectedClipIndex]

        renderTimeline()
        displaySelectedClip()

        if (!clip.isVideo) {
            photoClipRemainingMs =
                (clip.trimEndMs - clip.trimStartMs).coerceAtLeast(1000L)

            photoClipDeadlineMs =
                SystemClock.uptimeMillis() + photoClipRemainingMs

            applyPhotoMotion(0f)
            updateTextOverlay(selectedClipIndex, 0L)
            updateEffectOverlay(selectedClipIndex, 0L, true)

            handler.postDelayed(
                photoAdvanceRunnable,
                photoClipRemainingMs
            )

            projectPlayButton.text = "PAUSE PROJECT"
            videoPlayButton.text = "PHOTO CLIP"

            positionLabel.text =
                "Photo clip: ${photoClipRemainingMs / 1000L}s remaining"
        }
    }

    private fun advanceProjectClip() {
        if (!projectPlaybackActive ||
            projectPlaybackPaused ||
            projectAdvanceInProgress
        ) return

        projectAdvanceInProgress = true
        handler.removeCallbacks(photoAdvanceRunnable)

        photoClipDeadlineMs = 0L
        photoClipRemainingMs = 0L

        val nextIndex = selectedClipIndex + 1

        if (nextIndex >= clips.size) {
            finishProjectPlayback()
            return
        }

        selectedClipIndex = nextIndex
        playCurrentProjectClip()
    }

    private fun finishProjectPlayback() {
        handler.removeCallbacks(photoAdvanceRunnable)

        projectPlaybackActive = false
        projectPlaybackPaused = false
        projectAdvanceInProgress = false

        photoClipDeadlineMs = 0L
        photoClipRemainingMs = 0L

        try {
            videoPlayer?.let {
                if (it.isPlaying) it.pause()
            }
            musicPlayer?.let {
                if (it.isPlaying) it.pause()
            }
        } catch (_: Exception) {
        }

        videoPlayButton.text = "PLAY VIDEO"
        musicPlayButton.text = "PLAY MUSIC"
        projectPlayButton.text = "PLAY PROJECT"

        toast("Project playback finished")
    }

    private fun stopProjectPlayback(stopMusic: Boolean) {
        handler.removeCallbacks(photoAdvanceRunnable)

        projectPlaybackActive = false
        projectPlaybackPaused = false
        projectAdvanceInProgress = false

        photoClipDeadlineMs = 0L
        photoClipRemainingMs = 0L

        try {
            videoPlayer?.let {
                if (it.isPlaying) it.pause()
            }

            if (stopMusic) {
                musicPlayer?.let {
                    if (it.isPlaying) it.pause()
                }
            }
        } catch (_: Exception) {
        }

        if (::videoPlayButton.isInitialized) {
            videoPlayButton.text = "PLAY VIDEO"
        }
        if (::musicPlayButton.isInitialized && stopMusic) {
            musicPlayButton.text = "PLAY MUSIC"
        }
        if (::projectPlayButton.isInitialized) {
            projectPlayButton.text = "PLAY PROJECT"
        }
    }

    private fun toggleProjectPlayback() {
        if (projectPlaybackActive && !projectPlaybackPaused) {
            projectPlaybackPaused = true
            handler.removeCallbacks(photoAdvanceRunnable)

            if (selectedClipIndex in clips.indices) {
                val clip = clips[selectedClipIndex]

                if (clip.isVideo) {
                    try {
                        videoPlayer?.let {
                            if (it.isPlaying) it.pause()
                        }
                    } catch (_: Exception) {
                    }
                } else {
                    photoClipRemainingMs =
                        (photoClipDeadlineMs -
                            SystemClock.uptimeMillis()).coerceAtLeast(0L)
                    photoClipDeadlineMs = 0L
                }
            }

            musicPlayer?.let {
                try {
                    if (it.isPlaying) it.pause()
                } catch (_: Exception) {
                }
            }

            videoPlayButton.text = "PLAY VIDEO"
            musicPlayButton.text = "PLAY MUSIC"
            projectPlayButton.text = "RESUME PROJECT"
            return
        }

        if (projectPlaybackActive && projectPlaybackPaused) {
            projectPlaybackPaused = false

            musicPlayer?.let {
                try {
                    if (musicPrepared &&
                        it.currentPosition.toLong() < musicTrimEndMs &&
                        !it.isPlaying
                    ) {
                        it.start()
                        musicPlayButton.text = "PAUSE MUSIC"
                        requestAudioPermissionAndStartVisualizer(it)
                    } else {
                        musicPlayButton.text = "PLAY MUSIC"
                    }
                } catch (_: Exception) {
                }
            }

            if (selectedClipIndex in clips.indices) {
                val clip = clips[selectedClipIndex]

                if (clip.isVideo) {
                    val player = videoPlayer
                    if (player != null && videoPrepared) {
                        try {
                            player.start()
                            videoPlayButton.text = "PAUSE VIDEO"
                            requestAudioPermissionAndStartVisualizer(player)
                        } catch (_: Exception) {
                            toast("Unable to resume video")
                        }
                    }
                } else {
                    photoClipRemainingMs =
                        photoClipRemainingMs.coerceAtLeast(1L)

                    photoClipDeadlineMs =
                        SystemClock.uptimeMillis() + photoClipRemainingMs

                    handler.removeCallbacks(photoAdvanceRunnable)
                    handler.postDelayed(
                        photoAdvanceRunnable,
                        photoClipRemainingMs
                    )
                }
            }

            projectPlayButton.text = "PAUSE PROJECT"
            return
        }

        startProjectPlayback()
    }

    private fun splitClip() {
        if (selectedClipIndex !in clips.indices) {
            toast("Select a clip first")
            return
        }

        stopProjectPlayback(true)

        val original = clips[selectedClipIndex]
        val length = original.trimEndMs - original.trimStartMs

        if (length < 2000L) {
            toast("Clip must be at least 2 seconds long")
            return
        }

        val originalIndex = selectedClipIndex
        val middle = original.trimStartMs + length / 2L
        val firstLength = middle - original.trimStartMs

        val first = original.copy(
            trimEndMs = middle,
            partLabel = "Part 1"
        )

        val second = original.copy(
            trimStartMs = middle,
            partLabel = "Part 2"
        )

        textClips.forEach { item ->
            if (item.sceneIndex > originalIndex) {
                item.sceneIndex++
            }
        }

        effectClips.forEach { item ->
            if (item.sceneIndex > originalIndex) {
                item.sceneIndex++
            }
        }

        val captionsOnScene = textClips.filter {
            it.sceneIndex == originalIndex
        }.toList()

        captionsOnScene.forEach { item ->
            val captionEnd = item.startMs + item.durationMs

            if (item.startMs >= firstLength) {
                item.sceneIndex = originalIndex + 1
                item.startMs -= firstLength
            } else if (captionEnd > firstLength) {
                val secondPartDuration = captionEnd - firstLength
                val firstPartDuration = firstLength - item.startMs

                item.durationMs = firstPartDuration.coerceAtLeast(500L)

                textClips.add(
                    TextClip(
                        text = item.text,
                        sceneIndex = originalIndex + 1,
                        startMs = 0L,
                        durationMs = secondPartDuration.coerceAtLeast(500L),
                        color = item.color,
                        size = item.size,
                        bold = item.bold,
                        x = item.x,
                        y = item.y
                    )
                )
            }
        }

        val effectsOnScene = effectClips.filter {
            it.sceneIndex == originalIndex
        }.toList()

        effectsOnScene.forEach { item ->
            val effectEnd = item.startMs + item.durationMs

            if (item.startMs >= firstLength) {
                item.sceneIndex = originalIndex + 1
                item.startMs -= firstLength
            } else if (effectEnd > firstLength) {
                val secondPartDuration = effectEnd - firstLength
                val firstPartDuration = firstLength - item.startMs

                item.durationMs = firstPartDuration.coerceAtLeast(500L)

                effectClips.add(
                    EffectClip(
                        name = item.name,
                        sceneIndex = originalIndex + 1,
                        startMs = 0L,
                        durationMs = secondPartDuration.coerceAtLeast(500L)
                    )
                )
            }
        }

        clips.removeAt(originalIndex)
        clips.add(originalIndex, second)
        clips.add(originalIndex, first)

        selectedClipIndex = originalIndex
        selectedTextClipIndex = -1
        selectedEffectClipIndex = -1
        renderTimeline()
        displaySelectedClip()
        toast("Clip split into two parts")
    }

    private fun deleteClip() {
        if (selectedClipIndex !in clips.indices) {
            toast("Select a clip first")
            return
        }

        stopProjectPlayback(true)
        val deletedIndex = selectedClipIndex

        clips.removeAt(deletedIndex)

        textClips.removeAll {
            it.sceneIndex == deletedIndex
        }

        effectClips.removeAll {
            it.sceneIndex == deletedIndex
        }

        textClips.forEach { item ->
            if (item.sceneIndex > deletedIndex) {
                item.sceneIndex--
            }
        }

        effectClips.forEach { item ->
            if (item.sceneIndex > deletedIndex) {
                item.sceneIndex--
            }
        }

        selectedTextClipIndex = -1
        selectedEffectClipIndex = -1
        removeTextOverlay()
        removeEffectOverlay()

        selectedClipIndex =
            if (clips.isEmpty()) -1
            else deletedIndex.coerceAtMost(clips.lastIndex)

        renderTimeline()
        displaySelectedClip()
        toast("Clip deleted")
    }

    private fun adjustTrim(
        startChange: Long,
        endChange: Long
    ) {
        if (selectedClipIndex !in clips.indices) {
            toast("Select a clip first")
            return
        }

        stopProjectPlayback(true)

        val clip = clips[selectedClipIndex]

        val newStart = (clip.trimStartMs + startChange)
            .coerceIn(0L, clip.trimEndMs - 1000L)

        val newEnd = (clip.trimEndMs + endChange)
            .coerceIn(newStart + 1000L, clip.durationMs)

        clip.trimStartMs = newStart
        clip.trimEndMs = newEnd

        renderTimeline()
        displaySelectedClip()
    }

    private fun toggleVideo() {
        if (selectedClipIndex !in clips.indices) {
            toast("Add or select a video clip first")
            return
        }

        val clip = clips[selectedClipIndex]

        if (!clip.isVideo) {
            toast("This is a photo. Use PLAY PROJECT.")
            return
        }

        if (projectPlaybackActive) stopProjectPlayback(true)

        val player = videoPlayer
        if (player == null || !videoPrepared) {
            toast("Video is still loading")
            return
        }

        try {
            if (player.isPlaying) {
                player.pause()
                videoPlayButton.text = "PLAY VIDEO"
            } else {
                if (player.currentPosition < clip.trimStartMs ||
                    player.currentPosition >= clip.trimEndMs
                ) {
                    player.seekTo(clip.trimStartMs.toInt())
                }

                player.start()
                videoPlayButton.text = "PAUSE VIDEO"
                requestAudioPermissionAndStartVisualizer(player)
            }
        } catch (_: Exception) {
            toast("Video playback error")
        }
    }

    private fun showMusic(uri: Uri) {
        try {
            stopProjectPlayback(true)
            releaseVisualizer()

            musicPlayer?.release()
            musicPlayer = null

            musicPrepared = false
            musicDurationMs = 0L
            musicTrimStartMs = 0L
            musicTrimEndMs = 0L

            waveformView.clearWaveform()
            audioTrack.removeAllViews()

            val musicTile = TextView(this).apply {
                text = "♫  ${getMediaName(uri)}"
                textSize = 13f
                setTextColor(whiteColor)
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8), dp(8), dp(8), dp(8))
                setBackgroundColor(Color.rgb(35, 95, 55))
            }

            audioTrack.addView(
                musicTile,
                LinearLayout.LayoutParams(dp(260), dp(36))
            )

            musicInfo.text = "Loading music..."

            musicPlayer = MediaPlayer().apply {
                setDataSource(this@MainActivity, uri)

                setOnPreparedListener { player ->
                    musicPrepared = true
                    musicDurationMs =
                        player.duration.toLong().coerceAtLeast(1000L)

                    musicTrimStartMs = 0L
                    musicTrimEndMs = musicDurationMs

                    updateMusicInfo()

                    try {
                        player.seekTo(musicTrimStartMs.toInt())
                        player.start()
                        musicPlayButton.text = "PAUSE MUSIC"
                        requestAudioPermissionAndStartVisualizer(player)
                    } catch (_: Exception) {
                        toast("Unable to start music")
                        musicPlayButton.text = "PLAY MUSIC"
                    }
                }

                setOnCompletionListener {
                    musicPlayButton.text = "PLAY MUSIC"
                    waveformView.clearWaveform()
                }

                setOnErrorListener { _, _, _ ->
                    musicPrepared = false
                    releaseVisualizer()
                    toast("Unable to play music")
                    musicPlayButton.text = "PLAY MUSIC"
                    true
                }

                prepareAsync()
            }

            toast("Music loaded")
        } catch (_: Exception) {
            toast("Unable to load music")
        }
    }

    private fun updateMusicInfo() {
        if (!::musicInfo.isInitialized) return

        musicInfo.text =
            "Music range: ${musicTrimStartMs / 1000L}s - " +
                "${musicTrimEndMs / 1000L}s " +
                "(Total: ${musicDurationMs / 1000L}s)"
    }

    private fun adjustMusicTrim(
        startChange: Long,
        endChange: Long
    ) {
        if (!musicPrepared || musicDurationMs <= 0L) {
            toast("Load music first")
            return
        }

        stopProjectPlayback(true)

        val minimumRange = 1000L

        if (startChange != 0L) {
            musicTrimStartMs =
                (musicTrimStartMs + startChange)
                    .coerceIn(0L, musicTrimEndMs - minimumRange)
        }

        if (endChange != 0L) {
            musicTrimEndMs =
                (musicTrimEndMs + endChange)
                    .coerceIn(
                        musicTrimStartMs + minimumRange,
                        musicDurationMs
                    )
        }

        try {
            val player = musicPlayer
            if (player != null) {
                val current = player.currentPosition.toLong()
                if (current < musicTrimStartMs ||
                    current >= musicTrimEndMs
                ) {
                    player.seekTo(musicTrimStartMs.toInt())
                }
            }
        } catch (_: Exception) {
        }

        updateMusicInfo()
        musicPlayButton.text = "PLAY MUSIC"
        toast("Music trim updated")
    }

    private fun enforceMusicTrimEnd() {
        val player = musicPlayer ?: return
        if (!musicPrepared) return

        try {
            if (player.isPlaying &&
                player.currentPosition.toLong() >= musicTrimEndMs
            ) {
                player.pause()
                player.seekTo(musicTrimEndMs.toInt())
                musicPlayButton.text = "PLAY MUSIC"
                waveformView.clearWaveform()
            }
        } catch (_: Exception) {
        }
    }

    private fun fitPhotosToMusic() {
        if (!musicPrepared || musicDurationMs <= 0L) {
            toast("Load music first")
            return
        }

        val photoClips = clips.filter { !it.isVideo }
        if (photoClips.isEmpty()) {
            toast("Add at least one photo first")
            return
        }

        stopProjectPlayback(true)

        val videoTime = clips.filter { it.isVideo }.sumOf {
            (it.trimEndMs - it.trimStartMs).coerceAtLeast(0L)
        }

        val availableMusicTime =
            (musicTrimEndMs - musicTrimStartMs).coerceAtLeast(0L)

        val availablePhotoTime = availableMusicTime - videoTime

        if (availablePhotoTime < photoClips.size * 1000L) {
            toast("Not enough music time. Shorten videos or trim music.")
            return
        }

        val eachPhotoTime = availablePhotoTime / photoClips.size
        var remainder = availablePhotoTime % photoClips.size

        photoClips.forEach { clip ->
            val extra = if (remainder > 0L) {
                remainder--
                1L
            } else {
                0L
            }

            val newDuration = eachPhotoTime + extra
            clip.durationMs = newDuration
            clip.trimStartMs = 0L
            clip.trimEndMs = newDuration
        }

        renderTimeline()
        displaySelectedClip()
        toast("Photos fitted to the available music time")
    }

    private fun fitMusicToPhotos() {
        if (!musicPrepared || musicDurationMs <= 0L) {
            toast("Load music first")
            return
        }

        if (clips.isEmpty()) {
            toast("Add photos or videos first")
            return
        }

        stopProjectPlayback(true)

        val projectDuration = clips.sumOf {
            (it.trimEndMs - it.trimStartMs).coerceAtLeast(0L)
        }

        if (projectDuration < 1000L) {
            toast("Project must be at least one second long")
            return
        }

        musicTrimStartMs = 0L
        musicTrimEndMs = minOf(musicDurationMs, projectDuration)

        try {
            musicPlayer?.seekTo(0)
        } catch (_: Exception) {
        }

        updateMusicInfo()
        musicPlayButton.text = "PLAY MUSIC"

        if (projectDuration > musicDurationMs) {
            toast("Music is shorter than the project. It will end first.")
        } else {
            toast("Music fitted to the project duration")
        }
    }

    private fun toggleMusic() {
        val player = musicPlayer ?: return

        if (!musicPrepared) {
            toast("Music is still loading")
            return
        }

        if (projectPlaybackActive) {
            toast("Use the project button to control project music")
            return
        }

        try {
            if (player.isPlaying) {
                player.pause()
                musicPlayButton.text = "PLAY MUSIC"
            } else {
                val current = player.currentPosition.toLong()

                if (current < musicTrimStartMs ||
                    current >= musicTrimEndMs
                ) {
                    player.seekTo(musicTrimStartMs.toInt())
                }

                player.start()
                musicPlayButton.text = "PAUSE MUSIC"
                requestAudioPermissionAndStartVisualizer(player)
            }
        } catch (_: Exception) {
            toast("Music playback error")
        }
    }

    private fun requestAudioPermissionAndStartVisualizer(
        player: MediaPlayer
    ) {
        pendingVisualizerPlayer = player

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(Manifest.permission.RECORD_AUDIO),
                AUDIO_PERMISSION_REQUEST
            )
            return
        }

        createVisualizer(player)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(
            requestCode, permissions, grantResults
        )

        if (requestCode == AUDIO_PERMISSION_REQUEST) {
            if (grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED
            ) {
                pendingVisualizerPlayer?.let {
                    createVisualizer(it)
                }
            } else {
                toast("Microphone permission is needed for the waveform")
            }
        }
    }

    private fun createVisualizer(player: MediaPlayer) {
        releaseVisualizer()

        try {
            val captureSize = Visualizer.getCaptureSizeRange()[1]

            visualizer = Visualizer(player.audioSessionId).apply {
                setCaptureSize(captureSize)

                setDataCaptureListener(
                    object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(
                            visualizer: Visualizer?,
                            waveform: ByteArray?,
                            samplingRate: Int
                        ) {
                            if (waveform != null) {
                                waveformView.updateWaveform(waveform)
                            }
                        }

                        override fun onFftDataCapture(
                            visualizer: Visualizer?,
                            fft: ByteArray?,
                            samplingRate: Int
                        ) {
                        }
                    },
                    Visualizer.getMaxCaptureRate(),
                    true,
                    false
                )

                enabled = true
            }
        } catch (_: Exception) {
            releaseVisualizer()
            toast("Audio waveform is unavailable on this device")
        }
    }

    private fun releaseVisualizer() {
        try {
            visualizer?.enabled = false
            visualizer?.release()
        } catch (_: Exception) {
        }
        visualizer = null
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    override fun onDestroy() {
        handler.removeCallbacks(playbackUpdater)
        handler.removeCallbacks(photoAdvanceRunnable)

        projectPlaybackActive = false
        projectPlaybackPaused = false

        releaseVisualizer()
        releaseVideoPlayer()
        removeTextOverlay()
        removeEffectOverlay()

        try {
            musicPlayer?.release()
            musicPlayer = null
        } catch (_: Exception) {
        }

        super.onDestroy()
    }
}

class WaveformView(context: Context) : View(context) {

    private val waveformPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(230, 35, 45)
        strokeWidth = 3f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(75, 75, 75)
        strokeWidth = 1f
    }

    private var waveformData = ByteArray(0)

    fun updateWaveform(data: ByteArray) {
        waveformData = data.copyOf()
        postInvalidate()
    }

    fun clearWaveform() {
        waveformData = ByteArray(0)
        postInvalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.rgb(30, 30, 30))

        val centerY = height / 2f

        canvas.drawLine(
            0f, centerY, width.toFloat(), centerY, centerPaint
        )

        if (waveformData.isEmpty()) return

        val path = Path()
        val count = waveformData.size
        if (count < 2) return

        val stepX = width.toFloat() / (count - 1)
        val amplitude = height * 0.43f

        for (i in waveformData.indices) {
            val sample = waveformData[i].toInt() and 0xFF
            val normalized = (sample - 128) / 128f
            val y = centerY - normalized * amplitude
            val x = i * stepX

            if (i == 0) path.moveTo(x, y)
            else path.lineTo(x, y)
        }

        canvas.drawPath(path, waveformPaint)
    }
}
