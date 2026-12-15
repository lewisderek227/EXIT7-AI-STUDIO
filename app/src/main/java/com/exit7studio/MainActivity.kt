
package com.exit7studio

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.net.Uri
import android.database.Cursor
import android.provider.OpenableColumns
import android.graphics.Color
import android.media.MediaPlayer
import android.view.Gravity
import android.widget.*

class MainActivity : Activity() {

    private val bgColor = Color.rgb(12, 12, 12)
    private val panel = Color.rgb(28, 28, 28)
    private val red = Color.rgb(235, 25, 35)
    private val white = Color.WHITE
    private val gray = Color.LTGRAY

    private lateinit var preview: FrameLayout
    private lateinit var videoTrack: LinearLayout
    private lateinit var audioTrack: LinearLayout
    private lateinit var clipInfo: TextView

    private val PICK_MEDIA_REQUEST = 100
    private val PICK_AUDIO_REQUEST = 101

    private data class Clip(
        val name: String,
        val uri: Uri,
        val part: String = ""
    )

    private val clips = mutableListOf<Clip>()
    private var selectedClip = -1

    private var mediaPlayer: MediaPlayer? = null
    private var audioButton: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bgColor
        window.navigationBarColor = bgColor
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

    private fun addMedia() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(
                Intent.EXTRA_MIME_TYPES,
                arrayOf("image/*", "video/*")
            )
        }
        startActivityForResult(intent, PICK_MEDIA_REQUEST)
    }

    private fun addMusic() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "audio/*"
        }
        startActivityForResult(intent, PICK_AUDIO_REQUEST)
    }

    @Deprecated("Deprecated in Android, but supported")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {
        super.onActivityResult(requestCode, resultCode, data)

        if (resultCode != RESULT_OK) return

        val uri = data?.data ?: return

        when (requestCode) {
            PICK_MEDIA_REQUEST -> showMedia(uri)
            PICK_AUDIO_REQUEST -> showMusic(uri)
        }
    }

    private fun getMediaName(uri: Uri): String {
        var name = "Media clip"

        val cursor: Cursor? = contentResolver.query(
            uri, null, null, null, null
        )

        cursor?.use {
            if (it.moveToFirst()) {
                val index = it.getColumnIndex(
                    OpenableColumns.DISPLAY_NAME
                )
                if (index >= 0) {
                    name = it.getString(index) ?: name
                }
            }
        }

        return name
    }

    private fun showMedia(uri: Uri) {
        val mimeType = contentResolver.getType(uri)
        val mediaName = getMediaName(uri)

        preview.removeAllViews()

        if (mimeType?.startsWith("video/") == true) {
            val video = VideoView(this)
            video.setVideoURI(uri)

            val controller = MediaController(this)
            controller.setAnchorView(video)
            video.setMediaController(controller)

            preview.addView(
                video,
                FrameLayout.LayoutParams(-1, -1)
            )
            video.start()

        } else if (mimeType?.startsWith("image/") == true) {
            val image = ImageView(this)
            image.setImageURI(uri)
            image.scaleType = ImageView.ScaleType.FIT_CENTER

            preview.addView(
                image,
                FrameLayout.LayoutParams(-1, -1)
            )
        } else {
            Toast.makeText(
                this,
                "Unsupported media type",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        clips.add(Clip(mediaName, uri))
        selectedClip = clips.lastIndex
        renderVideoTrack()

        Toast.makeText(
            this,
            "Clip added!",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun renderVideoTrack() {
        videoTrack.removeAllViews()

        for (i in clips.indices) {
            val clip = clips[i]

            val label = if (clip.part.isEmpty()) {
                clip.name
            } else {
                "${clip.name} ${clip.part}"
            }

            val tile = makeText(
                "▶  $label",
                12f,
                white,
                true
            )

            tile.setBackgroundColor(
                if (i == selectedClip) red else panel
            )

            val params = LinearLayout.LayoutParams(
                -2,
                -2
            )
            params.setMargins(5, 5, 5, 5)

            tile.setOnClickListener {
                selectedClip = i
                renderVideoTrack()
                clipInfo.text = "Selected: $label"
            }

            videoTrack.addView(tile, params)
        }

        if (clips.isEmpty()) {
            clipInfo.text = "No clip selected"
        }
    }

    private fun splitClip() {
        if (selectedClip < 0 || selectedClip >= clips.size) {
            Toast.makeText(
                this,
                "Select a clip first",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val original = clips[selectedClip]

        if (original.part.isNotEmpty()) {
            Toast.makeText(
                this,
                "This clip is already split",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        clips.removeAt(selectedClip)

        clips.add(
            selectedClip,
            Clip(original.name, original.uri, "(Part 2)")
        )

        clips.add(
            selectedClip,
            Clip(original.name, original.uri, "(Part 1)")
        )

        clipInfo.text = "Clip split into two timeline segments"

        renderVideoTrack()
        selectedClip = selectedClip + 1
        renderVideoTrack()

        Toast.makeText(
            this,
            "Timeline clip split!",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun deleteClip() {
        if (selectedClip < 0 || selectedClip >= clips.size) {
            Toast.makeText(
                this,
                "Select a clip first",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        clips.removeAt(selectedClip)
        selectedClip = -1

        clipInfo.text = "Clip removed"
        renderVideoTrack()

        Toast.makeText(
            this,
            "Timeline clip removed",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun showMusic(uri: Uri) {
        val musicName = getMediaName(uri)

        try {
            mediaPlayer?.release()
            mediaPlayer = null
            audioTrack.removeAllViews()

            val musicClip = makeText(
                "♫  $musicName",
                12f,
                white,
                true
            )
            musicClip.setBackgroundColor(red)

            audioTrack.addView(musicClip)

            audioButton = makeText(
                "▶  PLAY MUSIC",
                14f,
                white,
                true
            )

            audioButton?.setBackgroundColor(panel)
            audioButton?.setOnClickListener {
                toggleMusic()
            }

            audioTrack.addView(audioButton)

            mediaPlayer = MediaPlayer().apply {
                setDataSource(this@MainActivity, uri)

                setOnPreparedListener {
                    it.start()
                    audioButton?.text = "Ⅱ  PAUSE MUSIC"
                }

                setOnCompletionListener {
                    audioButton?.text = "▶  PLAY MUSIC"
                }

                prepareAsync()
            }

            Toast.makeText(
                this,
                "Music added!",
                Toast.LENGTH_SHORT
            ).show()

        } catch (e: Exception) {
            Toast.makeText(
                this,
                "Unable to load music",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun toggleMusic() {
        val player = mediaPlayer ?: return

        try {
            if (player.isPlaying) {
                player.pause()
                audioButton?.text = "▶  PLAY MUSIC"
            } else {
                player.start()
                audioButton?.text = "Ⅱ  PAUSE MUSIC"
            }
        } catch (e: Exception) {
            Toast.makeText(
                this,
                "Music is not ready",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun showEditor() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bgColor)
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

        root.addView(
            makeText("MY MUSIC VIDEO PROJECT", 13f, gray, true)
        )

        preview = FrameLayout(this).apply {
            setBackgroundColor(Color.rgb(35, 20, 20))
        }

        val placeholder = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }

        placeholder.addView(makeText("▶", 48f, white))
        placeholder.addView(
            makeText("VIDEO PREVIEW", 16f, white, true)
        )
        placeholder.addView(
            makeText("Your video will appear here", 12f, gray)
        )

        preview.addView(
            placeholder,
            FrameLayout.LayoutParams(-1, -1)
        )

        root.addView(
            preview,
            LinearLayout.LayoutParams(-1, 0, 2f).apply {
                setMargins(0, 8, 0, 8)
            }
        )

        root.addView(
            makeText("TIMELINE", 14f, white, true)
        )

        val timeline = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(panel)
            setPadding(5, 8, 5, 8)
        }

        timeline.addView(makeText("VIDEO TRACK", 11f, gray))

        videoTrack = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        val videoScroll = HorizontalScrollView(this)
        videoScroll.addView(videoTrack)
        timeline.addView(videoScroll)

        clipInfo = makeText(
            "No clip selected",
            11f,
            gray
        )
        timeline.addView(clipInfo)

        val addVideo = makeText(
            "＋ ADD VIDEO OR PHOTO",
            14f,
            white,
            true
        )
        addVideo.setOnClickListener {
            addMedia()
        }
        timeline.addView(addVideo)

        val editButtons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        val splitButton = makeText(
            "✂ SPLIT CLIP",
            13f,
            white,
            true
        )
        splitButton.setBackgroundColor(red)
        splitButton.setOnClickListener {
            splitClip()
        }

        val deleteButton = makeText(
            "DELETE CLIP",
            13f,
            white,
            true
        )
        deleteButton.setBackgroundColor(panel)
        deleteButton.setOnClickListener {
            deleteClip()
        }

        editButtons.addView(
            splitButton,
            LinearLayout.LayoutParams(0, -2, 1f)
        )

        editButtons.addView(
            deleteButton,
            LinearLayout.LayoutParams(0, -2, 1f)
        )

        timeline.addView(editButtons)

        timeline.addView(makeText("AUDIO TRACK", 11f, gray))

        audioTrack = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        timeline.addView(audioTrack)

        val addAudio = makeText(
            "＋ ADD MUSIC OR SOUND",
            14f,
            red,
            true
        )
        addAudio.setOnClickListener {
            addMusic()
        }
        timeline.addView(addAudio)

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

            val params = LinearLayout.LayoutParams(-2, -2)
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

    override fun onDestroy() {
        mediaPlayer?.release()
        mediaPlayer = null
        super.onDestroy()
    }
}
