package com.exit7studio

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.widget.*
import android.media.MediaPlayer
import android.media.MediaMetadataRetriever

class MainActivity : Activity() {

    private val bgColor = Color.rgb(15, 15, 15)
    private val redColor = Color.rgb(210, 25, 35)
    private val whiteColor = Color.WHITE

    private lateinit var previewFrame: FrameLayout
    private lateinit var previewMessage: TextView
    private lateinit var imageView: ImageView
    private lateinit var videoView: VideoView

    private lateinit var videoTrack: LinearLayout
    private lateinit var audioTrack: LinearLayout
    private lateinit var clipInfo: TextView

    private lateinit var videoPlayButton: Button
    private lateinit var musicPlayButton: Button
    private lateinit var playbackBar: SeekBar
    private lateinit var positionLabel: TextView

    private var mediaPlayer: MediaPlayer? = null
    private var musicPrepared = false

    private val clips = mutableListOf<Clip>()
    private var selectedClipIndex = -1

    private val handler = Handler(Looper.getMainLooper())

    data class Clip(
        val name: String,
        val uri: Uri,
        val isVideo: Boolean,
        val durationMs: Long,
        var trimStartMs: Long = 0L,
        var trimEndMs: Long = durationMs,
        var partLabel: String = ""
    )

    private val playbackUpdater = object : Runnable {
        override fun run() {
            if (selectedClipIndex in clips.indices) {
                val clip = clips[selectedClipIndex]

                if (clip.isVideo && videoView.isPlaying) {
                    val position = videoView.currentPosition.toLong()

                    if (position >= clip.trimEndMs) {
                        videoView.pause()
                        videoView.seekTo(clip.trimEndMs.toInt())
                        videoPlayButton.text = "PLAY VIDEO"
                    }

                    val range = (clip.trimEndMs -
                        clip.trimStartMs).coerceAtLeast(1L)

                    val progress =
                        ((position - clip.trimStartMs) * 1000L / range)
                            .coerceIn(0L, 1000L)

                    playbackBar.progress = progress.toInt()

                    positionLabel.text =
                        "${position / 1000}s / ${clip.trimEndMs / 1000}s"
                }
            }

            handler.postDelayed(this, 250)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildInterface()
        handler.post(playbackUpdater)
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    private fun buildInterface() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bgColor)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }

        val scroll = ScrollView(this)
        scroll.addView(root)

        val title = TextView(this).apply {
            text = "EXIT 7 AI STUDIO"
            textSize = 25f
            setTextColor(redColor)
            gravity = Gravity.CENTER
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(0, dp(12), 0, dp(16))
        }
        root.addView(title)

        previewFrame = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
        }

        previewMessage = TextView(this).apply {
            text = "YOUR VIDEO PREVIEW"
            textSize = 18f
            setTextColor(whiteColor)
            gravity = Gravity.CENTER
        }

        imageView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            visibility = View.GONE
        }

        videoView = VideoView(this).apply {
            visibility = View.GONE
        }

        previewFrame.addView(
            previewMessage,
            FrameLayout.LayoutParams(-1, -1)
        )

        previewFrame.addView(
            videoView,
            FrameLayout.LayoutParams(-1, -1)
        )

        previewFrame.addView(
            imageView,
            FrameLayout.LayoutParams(-1, -1)
        )

        root.addView(
            previewFrame,
            LinearLayout.LayoutParams(-1, dp(230))
        )

        root.addView(sectionTitle("IMPORT MEDIA"))

        addButtonRow(
            root,
            "ADD PHOTO / VIDEO",
            "ADD MUSIC",
            { pickMedia() },
            { pickMusic() }
        )

        root.addView(sectionTitle("VISUAL VIDEO TIMELINE"))

        videoTrack = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(4), dp(8), dp(4), dp(8))
            setBackgroundColor(Color.rgb(35, 35, 35))
        }

        val videoScroll = HorizontalScrollView(this)
        videoScroll.addView(videoTrack)
        root.addView(
            videoScroll,
            LinearLayout.LayoutParams(-1, dp(125))
        )

        clipInfo = TextView(this).apply {
            text = "No clip selected"
            textSize = 14f
            setTextColor(whiteColor)
            setPadding(dp(6), dp(8), dp(6), dp(8))
        }
        root.addView(clipInfo)

        root.addView(sectionTitle("CLIP EDITING"))

        addButtonRow(
            root,
            "SPLIT CLIP",
            "DELETE CLIP",
            { splitClip() },
            { deleteClip() }
        )

        addButtonRow(
            root,
            "START -1 SEC",
            "START +1 SEC",
            { adjustTrim(-1000L, 0L) },
            { adjustTrim(1000L, 0L) }
        )

        addButtonRow(
            root,
            "END -1 SEC",
            "END +1 SEC",
            { adjustTrim(0L, -1000L) },
            { adjustTrim(0L, 1000L) }
        )

        root.addView(sectionTitle("VIDEO PLAYBACK"))

        videoPlayButton = makeButton("PLAY VIDEO")
        videoPlayButton.setOnClickListener {
            toggleVideo()
        }

        root.addView(
            videoPlayButton,
            LinearLayout.LayoutParams(-1, dp(48))
        )

        playbackBar = SeekBar(this).apply {
            max = 1000
            progress = 0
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
                    if (selectedClipIndex in clips.indices) {
                        val clip = clips[selectedClipIndex]

                        if (clip.isVideo) {
                            val range =
                                clip.trimEndMs - clip.trimStartMs

                            val newPosition =
                                clip.trimStartMs +
                                range * playbackBar.progress / 1000

                            videoView.seekTo(newPosition.toInt())
                        }
                    }
                }
            }
        )

        root.addView(playbackBar)

        positionLabel = TextView(this).apply {
            text = "0s / 0s"
            setTextColor(whiteColor)
            gravity = Gravity.CENTER
        }
        root.addView(positionLabel)

        root.addView(sectionTitle("AUDIO TIMELINE"))

        audioTrack = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(6), dp(10), dp(6), dp(10))
            setBackgroundColor(Color.rgb(35, 35, 35))
        }

        root.addView(audioTrack)

        musicPlayButton = makeButton("PLAY MUSIC")
        musicPlayButton.setOnClickListener {
            toggleMusic()
        }

        root.addView(
            musicPlayButton,
            LinearLayout.LayoutParams(-1, dp(48))
        )

        setContentView(scroll)
    }

    private fun sectionTitle(text: String): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = 16f
            setTextColor(redColor)
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(0, dp(16), 0, dp(8))
        }
    }

    private fun makeButton(text: String): Button {
        return Button(this).apply {
            this.text = text
            textSize = 12f
            setTextColor(whiteColor)
            setBackgroundColor(redColor)
        }
    }

    private fun addButtonRow(
        parent: LinearLayout,
        firstText: String,
        secondText: String,
        firstAction: () -> Unit,
        secondAction: () -> Unit
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        val first = makeButton(firstText)
        val second = makeButton(secondText)

        first.setOnClickListener { firstAction() }
        second.setOnClickListener { secondAction() }

        row.addView(
            first,
            LinearLayout.LayoutParams(0, dp(48), 1f)
        )

        row.addView(
            second,
            LinearLayout.LayoutParams(0, dp(48), 1f)
        )

        parent.addView(row)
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

        val cursor = contentResolver.query(
            uri,
            null,
            null,
            null,
            null
        )

        cursor?.use {
            if (it.moveToFirst()) {
                val index =
                    it.getColumnIndex(OpenableColumns.DISPLAY_NAME)

                if (index >= 0) {
                    name = it.getString(index) ?: name
                }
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
                val stream = contentResolver.openInputStream(clip.uri)
                val bitmap = stream?.use {
                    android.graphics.BitmapFactory.decodeStream(it)
                }
                bitmap
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun addClip(uri: Uri) {
        val mime = contentResolver.getType(uri) ?: ""
        val isVideo = mime.startsWith("video")

        val duration = if (isVideo) {
            getVideoDuration(uri)
        } else {
            5000L
        }

        val clip = Clip(
            name = getMediaName(uri),
            uri = uri,
            isVideo = isVideo,
            durationMs = duration
        )

        clips.add(clip)
        selectedClipIndex = clips.lastIndex

        renderVideoTrack()
        displaySelectedClip()
    }

    private fun renderVideoTrack() {
        videoTrack.removeAllViews()

        clips.forEachIndexed { index, clip ->

            val tile = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(4), dp(4), dp(4), dp(4))

                setBackgroundColor(
                    if (index == selectedClipIndex) {
                        redColor
                    } else {
                        Color.rgb(55, 55, 55)
                    }
                )

                setOnClickListener {
                    selectedClipIndex = index
                    renderVideoTrack()
                    displaySelectedClip()
                }
            }

            val thumbnail = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setBackgroundColor(Color.BLACK)

                val bitmap = getThumbnail(clip)

                if (bitmap != null) {
                    setImageBitmap(bitmap)
                }
            }

            tile.addView(
                thumbnail,
                LinearLayout.LayoutParams(dp(130), dp(75))
            )

            val clipName = TextView(this).apply {
                text = if (clip.partLabel.isNotEmpty()) {
                    clip.partLabel
                } else {
                    clip.name
                }

                textSize = 10f
                setTextColor(whiteColor)
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            }

            tile.addView(
                clipName,
                LinearLayout.LayoutParams(dp(130), dp(25))
            )

            videoTrack.addView(
                tile,
                LinearLayout.LayoutParams(dp(140), dp(110))
            )
        }
    }

    private fun displaySelectedClip() {
        videoView.stopPlayback()
        imageView.setImageURI(null)

        if (selectedClipIndex !in clips.indices) {
            imageView.visibility = View.GONE
            videoView.visibility = View.GONE
            previewMessage.visibility = View.VISIBLE

            clipInfo.text = "No clip selected"
            videoPlayButton.text = "PLAY VIDEO"
            playbackBar.progress = 0
            positionLabel.text = "0s / 0s"

            return
        }

        val clip = clips[selectedClipIndex]

        clipInfo.text =
            "${clip.name} | Start: ${clip.trimStartMs / 1000}s | End: ${clip.trimEndMs / 1000}s"

        previewMessage.visibility = View.GONE
        playbackBar.progress = 0

        if (clip.isVideo) {
            imageView.visibility = View.GONE
            videoView.visibility = View.VISIBLE

            videoView.setVideoURI(clip.uri)

            videoView.setOnPreparedListener {
                videoView.seekTo(clip.trimStartMs.toInt())

                videoPlayButton.text = "PLAY VIDEO"

                positionLabel.text =
                    "${clip.trimStartMs / 1000}s / ${clip.trimEndMs / 1000}s"
            }

        } else {
            videoView.visibility = View.GONE
            imageView.visibility = View.VISIBLE

            imageView.setImageURI(clip.uri)

            videoPlayButton.text = "PHOTOS DON'T PLAY"
            positionLabel.text = "Photo clip"
        }
    }

    private fun splitClip() {
        if (selectedClipIndex !in clips.indices) {
            toast("Select a clip first")
            return
        }

        val original = clips[selectedClipIndex]
        val length = original.trimEndMs - original.trimStartMs

        if (length < 2000L) {
            toast("Clip must be at least 2 seconds long")
            return
        }

        val middle =
            original.trimStartMs + length / 2L

        val first = original.copy(
            trimEndMs = middle,
            partLabel = "Part 1"
        )

        val second = original.copy(
            trimStartMs = middle,
            partLabel = "Part 2"
        )

        clips.removeAt(selectedClipIndex)
        clips.add(selectedClipIndex, second)
        clips.add(selectedClipIndex, first)

        selectedClipIndex++

        renderVideoTrack()
        displaySelectedClip()

        toast("Clip split into two parts")
    }

    private fun deleteClip() {
        if (selectedClipIndex !in clips.indices) {
            toast("Select a clip first")
            return
        }

        clips.removeAt(selectedClipIndex)

        selectedClipIndex =
            if (clips.isEmpty()) -1
            else selectedClipIndex.coerceAtMost(clips.lastIndex)

        renderVideoTrack()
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

        val clip = clips[selectedClipIndex]

        val newStart = (clip.trimStartMs + startChange)
            .coerceIn(0L, clip.trimEndMs - 1000L)

        val newEnd = (clip.trimEndMs + endChange)
            .coerceIn(newStart + 1000L, clip.durationMs)

        clip.trimStartMs = newStart
        clip.trimEndMs = newEnd

        renderVideoTrack()
        displaySelectedClip()
    }

    private fun toggleVideo() {
        if (selectedClipIndex !in clips.indices) {
            toast("Select a video first")
            return
        }

        val clip = clips[selectedClipIndex]

        if (!clip.isVideo) {
            toast("Select a video clip")
            return
        }

        if (videoView.isPlaying) {
            videoView.pause()
            videoPlayButton.text = "PLAY VIDEO"
        } else {
            if (videoView.currentPosition < clip.trimStartMs ||
                videoView.currentPosition >= clip.trimEndMs
            ) {
                videoView.seekTo(clip.trimStartMs.toInt())
            }

            videoView.start()
            videoPlayButton.text = "PAUSE VIDEO"
        }
    }

    private fun showMusic(uri: Uri) {
        try {
            mediaPlayer?.release()
            mediaPlayer = null
            musicPrepared = false

            audioTrack.removeAllViews()
            
            val musicTile = TextView(this).apply {
                text = getMediaName(uri)
                textSize = 14f
                setTextColor(whiteColor)
                setPadding(dp(8), dp(8), dp(8), dp(8))
            }

            audioTrack.addView(
                musicTile,
                LinearLayout.LayoutParams(dp(200), dp(55))
            )

            mediaPlayer = MediaPlayer().apply {
                setDataSource(this@MainActivity, uri)

                setOnPreparedListener { player ->
                    musicPrepared = true
                    player.start()
                    musicPlayButton.text = "PAUSE MUSIC"
                }

                setOnCompletionListener {
                    musicPlayButton.text = "PLAY MUSIC"
                }

                setOnErrorListener { _, _, _ ->
                    musicPrepared = false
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

    private fun toggleMusic() {
        val player = mediaPlayer ?: return

        if (!musicPrepared) {
            toast("Music is still loading")
            return
        }

        if (player.isPlaying) {
            player.pause()
            musicPlayButton.text = "PLAY MUSIC"
        } else {
            player.start()
            musicPlayButton.text = "PAUSE MUSIC"
        }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    override fun onDestroy() {
        handler.removeCallbacks(playbackUpdater)

        try {
            videoView.stopPlayback()
            mediaPlayer?.release()
            mediaPlayer = null
        } catch (_: Exception) {
        }

        super.onDestroy()
    }
}
