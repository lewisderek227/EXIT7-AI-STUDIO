package com.exit7studio

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.content.Intent
import android.net.Uri
import android.graphics.Color
import android.view.Gravity
import android.widget.*
import android.media.MediaPlayer
import android.media.MediaMetadataRetriever
import android.provider.OpenableColumns

class MainActivity : Activity() {

    private data class Clip(
        val name: String,
        val uri: Uri,
        val durationMs: Long,
        val trimStartMs: Long = 0L,
        val trimEndMs: Long = durationMs,
        val partLabel: String = ""
    )

    private val clips = mutableListOf<Clip>()
    private var selectedClip = -1
    private var mediaPlayer: MediaPlayer? = null
    private var musicPlaying = false

    private lateinit var preview: FrameLayout
    private lateinit var videoTrack: LinearLayout
    private lateinit var audioTrack: LinearLayout
    private lateinit var clipInfo: TextView
    private lateinit var musicInfo: TextView
    private lateinit var playButton: Button
    private lateinit var videoPlayButton: Button
    private lateinit var seekBar: SeekBar
    private lateinit var positionLabel: TextView

    private var videoView: VideoView? = null
    private var videoPrepared = false
    private var updatingSeekBar = false

    private val handler = Handler(Looper.getMainLooper())

    private val playbackUpdater = object : Runnable {
        override fun run() {
            val video = videoView
            val clip = currentClip()

            if (video != null && videoPrepared && clip != null) {
                val position = video.currentPosition.toLong()

                if (position >= clip.trimEndMs) {
                    video.pause()
                    video.seekTo(clip.trimStartMs.toInt())
                    videoPlayButton.text = "PLAY VIDEO"
                    updatePosition(clip.trimStartMs)
                } else {
                    updatePosition(position)
                }

                if (video.isPlaying) {
                    handler.postDelayed(this, 200)
                }
            }
        }
    }

    private val bgColor = Color.rgb(15, 15, 15)
    private val redColor = Color.rgb(220, 20, 40)

    companion object {
        private const val PICK_MEDIA_REQUEST = 100
        private const val PICK_AUDIO_REQUEST = 101
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bgColor)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }

        val title = TextView(this).apply {
            text = "EXIT 7 AI STUDIO"
            textSize = 25f
            setTextColor(redColor)
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(12))
        }
        root.addView(title)

        preview = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
        }

        val previewLabel = TextView(this).apply {
            text = "VIDEO PREVIEW"
            textSize = 18f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        preview.addView(previewLabel)

        root.addView(
            preview,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(210)
            )
        )

        root.addView(makeButton("ADD PHOTO / VIDEO") {
            pickMedia()
        })

        root.addView(makeButton("ADD MUSIC") {
            pickAudio()
        })

        root.addView(makeLabel("VIDEO TRACK"))

        val videoScroll = HorizontalScrollView(this)
        videoTrack = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        videoScroll.addView(videoTrack)
        root.addView(videoScroll)

        clipInfo = makeLabel("Select a clip to edit")
        root.addView(clipInfo)

        root.addView(makeButton("PLAY / PAUSE VIDEO") {
            toggleVideo()
        }.also {
            videoPlayButton = it
        })

        root.addView(makeLabel("PLAYBACK POSITION"))

        seekBar = SeekBar(this)
        root.addView(seekBar)

        positionLabel = makeLabel("0:00 / 0:00")
        root.addView(positionLabel)

        seekBar.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(
                    bar: SeekBar?,
                    progress: Int,
                    fromUser: Boolean
                ) {
                    if (fromUser && videoPrepared) {
                        val clip = currentClip() ?: return
                        val target = clip.trimStartMs + progress
                        videoView?.seekTo(target.toInt())
                        updatePosition(target)
                    }
                }

                override fun onStartTrackingTouch(bar: SeekBar?) {}

                override fun onStopTrackingTouch(bar: SeekBar?) {}
            }
        )

        root.addView(makeButton("SPLIT CLIP") {
            splitClip()
        })

        root.addView(makeButton("DELETE CLIP") {
            deleteClip()
        })

        root.addView(makeLabel("TRIM CONTROLS"))

        root.addView(makeButton("MOVE START EARLIER 1 SEC") {
            trimStartEarlier()
        })

        root.addView(makeButton("MOVE START LATER 1 SEC") {
            trimStartLater()
        })

        root.addView(makeButton("MOVE END EARLIER 1 SEC") {
            trimEndEarlier()
        })

        root.addView(makeButton("MOVE END LATER 1 SEC") {
            trimEndLater()
        })

        root.addView(makeLabel("AUDIO TRACK"))

        audioTrack = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        root.addView(audioTrack)

        musicInfo = makeLabel("No music selected")
        root.addView(musicInfo)

        playButton = makeButton("PLAY MUSIC") {
            toggleMusic()
        }
        root.addView(playButton)

        val scrollView = ScrollView(this)
        scrollView.addView(root)
        setContentView(scrollView)
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    private fun makeLabel(textValue: String): TextView {
        return TextView(this).apply {
            text = textValue
            textSize = 15f
            setTextColor(Color.WHITE)
            setPadding(0, dp(10), 0, dp(8))
        }
    }

    private fun makeButton(
        textValue: String,
        action: () -> Unit
    ): Button {
        return Button(this).apply {
            text = textValue
            setTextColor(Color.WHITE)
            setBackgroundColor(redColor)
            setOnClickListener { action() }

            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(48)
            )
            params.setMargins(0, dp(4), 0, dp(4))
            layoutParams = params
        }
    }

    private fun pickMedia() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(
                Intent.EXTRA_MIME_TYPES,
                arrayOf("image/*", "video/*")
            )
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            )
        }
        startActivityForResult(intent, PICK_MEDIA_REQUEST)
    }

    private fun pickAudio() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "audio/*"
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            )
        }
        startActivityForResult(intent, PICK_AUDIO_REQUEST)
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
            PICK_MEDIA_REQUEST -> showMedia(uri)
            PICK_AUDIO_REQUEST -> showMusic(uri)
        }
    }

    private fun getMediaName(uri: Uri): String {
        var name = "Media Clip"

        val cursor = contentResolver.query(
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

    private fun getMediaDuration(uri: Uri): Long {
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

    private fun currentClip(): Clip? {
        return if (selectedClip in clips.indices) {
            clips[selectedClip]
        } else {
            null
        }
    }

    private fun showMedia(uri: Uri) {
        val mimeType = contentResolver.getType(uri) ?: ""

        val duration = if (mimeType.startsWith("video/")) {
            getMediaDuration(uri)
        } else {
            5000L
        }

        clips.add(
            Clip(
                name = getMediaName(uri),
                uri = uri,
                durationMs = duration
            )
        )

        selectedClip = clips.lastIndex
        renderVideoTrack()
        displaySelectedClip()
    }

    private fun displaySelectedClip() {
        handler.removeCallbacks(playbackUpdater)
        videoView?.stopPlayback()
        videoView = null
        videoPrepared = false
        videoPlayButton.text = "PLAY VIDEO"

        preview.removeAllViews()

        val clip = currentClip()

        if (clip == null) {
            clipInfo.text = "Select a clip to edit"
            seekBar.max = 0
            seekBar.progress = 0
            positionLabel.text = "0:00 / 0:00"
            return
        }

        val mimeType = contentResolver.getType(clip.uri) ?: ""

        if (mimeType.startsWith("video/")) {
            val video = VideoView(this)
            videoView = video

            preview.addView(
                video,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )

            video.setVideoURI(clip.uri)

            video.setOnPreparedListener {
                videoPrepared = true
                video.seekTo(clip.trimStartMs.toInt())
                updateSeekBarRange(clip)
                updatePosition(clip.trimStartMs)
            }

            video.setOnCompletionListener {
                videoPlayButton.text = "PLAY VIDEO"
                updatePosition(clip.trimStartMs)
            }
        } else {
            val image = ImageView(this)
            image.setImageURI(clip.uri)
            image.scaleType = ImageView.ScaleType.FIT_CENTER

            preview.addView(
                image,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )

            updateSeekBarRange(clip)
            updatePosition(clip.trimStartMs)
        }

        updateClipInfo()
    }

    private fun updateSeekBarRange(clip: Clip) {
        val length = (clip.trimEndMs - clip.trimStartMs)
            .coerceAtLeast(0L)

        seekBar.max = length.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        seekBar.progress = 0
    }

    private fun updatePosition(position: Long) {
        val clip = currentClip() ?: return

        val relative = (position - clip.trimStartMs)
            .coerceIn(0L, clip.trimEndMs - clip.trimStartMs)

        updatingSeekBar = true
        seekBar.progress = relative.toInt()
        updatingSeekBar = false

        positionLabel.text =
            "${formatTime(position)} / ${formatTime(clip.trimEndMs)}"
    }

    private fun toggleVideo() {
        val clip = currentClip()

        if (clip == null) {
            Toast.makeText(this, "Select a clip first", Toast.LENGTH_SHORT).show()
            return
        }

        val mimeType = contentResolver.getType(clip.uri) ?: ""

        if (!mimeType.startsWith("video/")) {
            Toast.makeText(this, "Select a video clip to play", Toast.LENGTH_SHORT).show()
            return
        }

        val video = videoView

        if (video == null || !videoPrepared) {
            Toast.makeText(this, "Video is still loading", Toast.LENGTH_SHORT).show()
            return
        }

        if (video.isPlaying) {
            video.pause()
            handler.removeCallbacks(playbackUpdater)
            videoPlayButton.text = "PLAY VIDEO"
        } else {
            val position = video.currentPosition.toLong()

            if (position < clip.trimStartMs ||
                position >= clip.trimEndMs
            ) {
                video.seekTo(clip.trimStartMs.toInt())
            }

            video.start()
            videoPlayButton.text = "PAUSE VIDEO"
            handler.post(playbackUpdater)
        }
    }

    private fun renderVideoTrack() {
        videoTrack.removeAllViews()

        clips.forEachIndexed { index, clip ->
            val tile = TextView(this).apply {
                text = clip.name + clip.partLabel +
                    "\n" + formatTime(clip.trimEndMs - clip.trimStartMs)

                textSize = 12f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setPadding(dp(12), dp(10), dp(12), dp(10))

                setBackgroundColor(
                    if (index == selectedClip) redColor
                    else Color.DKGRAY
                )

                setOnClickListener {
                    selectedClip = index
                    renderVideoTrack()
                    displaySelectedClip()
                }
            }

            val params = LinearLayout.LayoutParams(
                dp(130), dp(65)
            )
            params.setMargins(0, 0, dp(6), 0)
            videoTrack.addView(tile, params)
        }
    }

    private fun updateClipInfo() {
        val clip = currentClip()

        if (clip == null) {
            clipInfo.text = "Select a clip to edit"
            return
        }

        clipInfo.text =
            "SELECTED: ${clip.name}${clip.partLabel}\n" +
            "START: ${formatTime(clip.trimStartMs)}   " +
            "END: ${formatTime(clip.trimEndMs)}\n" +
            "LENGTH: ${formatTime(clip.trimEndMs - clip.trimStartMs)}"
    }

    private fun formatTime(ms: Long): String {
        val seconds = ms / 1000
        return "${seconds / 60}:${String.format("%02d", seconds % 60)}"
    }

    private fun updateSelectedClip(updated: Clip) {
        if (selectedClip !in clips.indices) return

        clips[selectedClip] = updated
        renderVideoTrack()
        displaySelectedClip()
    }

    private fun trimStartEarlier() {
        val clip = currentClip() ?: return

        if (clip.trimStartMs > 0L) {
            updateSelectedClip(
                clip.copy(
                    trimStartMs = (clip.trimStartMs - 1000L).coerceAtLeast(0L)
                )
            )
        }
    }

    private fun trimStartLater() {
        val clip = currentClip() ?: return

        if (clip.trimStartMs + 1000L < clip.trimEndMs) {
            updateSelectedClip(
                clip.copy(trimStartMs = clip.trimStartMs + 1000L)
            )
        }
    }

    private fun trimEndEarlier() {
        val clip = currentClip() ?: return

        if (clip.trimEndMs - 1000L > clip.trimStartMs) {
            updateSelectedClip(
                clip.copy(trimEndMs = clip.trimEndMs - 1000L)
            )
        }
    }

    private fun trimEndLater() {
        val clip = currentClip() ?: return

        if (clip.trimEndMs < clip.durationMs) {
            updateSelectedClip(
                clip.copy(
                    trimEndMs = (clip.trimEndMs + 1000L)
                        .coerceAtMost(clip.durationMs)
                )
            )
        }
    }

    private fun splitClip() {
        val original = currentClip()

        if (original == null) {
            Toast.makeText(this, "Select a clip first", Toast.LENGTH_SHORT).show()
            return
        }

        val midpoint = original.trimStartMs +
            (original.trimEndMs - original.trimStartMs) / 2

        if (midpoint <= original.trimStartMs ||
            midpoint >= original.trimEndMs
        ) {
            Toast.makeText(this, "Clip is too short to split", Toast.LENGTH_SHORT).show()
            return
        }

        val firstPart = original.copy(
            trimEndMs = midpoint,
            partLabel = " (Part 1)"
        )

        val secondPart = original.copy(
            trimStartMs = midpoint,
            partLabel = " (Part 2)"
        )

        clips.removeAt(selectedClip)
        clips.add(selectedClip, secondPart)
        clips.add(selectedClip, firstPart)

        selectedClip += 1

        renderVideoTrack()
        displaySelectedClip()

        Toast.makeText(this, "Clip split!", Toast.LENGTH_SHORT).show()
    }

    private fun deleteClip() {
        if (selectedClip !in clips.indices) {
            Toast.makeText(this, "Select a clip first", Toast.LENGTH_SHORT).show()
            return
        }

        clips.removeAt(selectedClip)

        selectedClip = if (clips.isEmpty()) {
            -1
        } else {
            (selectedClip - 1).coerceAtMost(clips.lastIndex)
        }

        renderVideoTrack()
        displaySelectedClip()
    }

    private fun showMusic(uri: Uri) {
        try {
            mediaPlayer?.release()
            mediaPlayer = MediaPlayer()

            mediaPlayer?.setDataSource(this, uri)
            mediaInfoUpdate(uri)

            mediaPlayer?.setOnPreparedListener { player ->
                player.start()
                musicPlaying = true
                playButton.text = "PAUSE MUSIC"
            }

            mediaPlayer?.setOnCompletionListener {
                musicPlaying = false
                playButton.text = "PLAY MUSIC"
            }

            mediaPlayer?.prepareAsync()

        } catch (_: Exception) {
            Toast.makeText(this, "Could not load music", Toast.LENGTH_SHORT).show()
        }
    }

    private fun mediaInfoUpdate(uri: Uri) {
        val name = getMediaName(uri)

        musicInfo.text = "AUDIO: $name"
        audioTrack.removeAllViews()

        val musicTile = TextView(this).apply {
            text = name
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setBackgroundColor(Color.DKGRAY)
        }

        audioTrack.addView(
            musicTile,
            LinearLayout.LayoutParams(dp(200), dp(55))
        )
    }
private fun toggleMusic() {
    val player = mediaPlayer ?: return

    if (player.isPlaying) {
        player.pause()
        musicPlayButton.text = "PLAY MUSIC"
    } else {
        player.start()
        musicPlayButton.text = "PAUSE MUSIC"
    }
}
    
