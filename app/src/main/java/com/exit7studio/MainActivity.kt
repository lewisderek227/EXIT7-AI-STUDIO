package com.exit7studio

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.net.Uri
import android.graphics.Color
import android.view.Gravity
import android.view.View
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

        val timelineTitle = makeLabel("VIDEO TRACK")
        root.addView(timelineTitle)

        val videoScroll = HorizontalScrollView(this)
        videoTrack = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        videoScroll.addView(videoTrack)
        root.addView(videoScroll)

        clipInfo = makeLabel("Select a clip to edit")
        root.addView(clipInfo)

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
            uri,
            null,
            null,
            null,
            null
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

    private fun showMedia(uri: Uri) {
        preview.removeAllViews()

        val mimeType = contentResolver.getType(uri) ?: ""

        if (mimeType.startsWith("video/")) {
            val video = VideoView(this)
            video.setVideoURI(uri)
            preview.addView(
                video,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
            video.setOnPreparedListener {
                it.isLooping = true
                video.start()
            }
        } else {
            val image = ImageView(this)
            image.setImageURI(uri)
            image.scaleType = ImageView.ScaleType.FIT_CENTER

            preview.addView(
                image,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
        }

        val name = getMediaName(uri)
        val duration = if (mimeType.startsWith("image/")) {
            5000L
        } else {
            getMediaDuration(uri)
        }

        clips.add(
            Clip(
                name = name,
                uri = uri,
                durationMs = duration
            )
        )

        selectedClip = clips.lastIndex
        renderVideoTrack()
        updateClipInfo()
    }

    private fun renderVideoTrack() {
        videoTrack.removeAllViews()

        clips.forEachIndexed { index, clip ->
            val tile = TextView(this).apply {
                text = clip.name +
                    clip.partLabel +
                    "\n" +
                    formatTime(clip.trimEndMs - clip.trimStartMs)

                textSize = 12f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setPadding(dp(12), dp(10), dp(12), dp(10))

                setBackgroundColor(
                    if (index == selectedClip) {
                        redColor
                    } else {
                        Color.DKGRAY
                    }
                )

                setOnClickListener {
                    selectedClip = index
                    renderVideoTrack()
                    updateClipInfo()
                }
            }

            val params = LinearLayout.LayoutParams(
                dp(130),
                dp(65)
            )
            params.setMargins(0, 0, dp(6), 0)
            videoTrack.addView(tile, params)
        }
    }

    private fun updateClipInfo() {
        if (selectedClip !in clips.indices) {
            clipInfo.text = "Select a clip to edit"
            return
        }

        val clip = clips[selectedClip]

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
        updateClipInfo()
    }

    private fun trimStartEarlier() {
        if (selectedClip !in clips.indices) return

        val clip = clips[selectedClip]

        if (clip.trimStartMs > 0L) {
            updateSelectedClip(
                clip.copy(
                    trimStartMs = (clip.trimStartMs - 1000L).coerceAtLeast(0L)
                )
            )
        }
    }

    private fun trimStartLater() {
        if (selectedClip !in clips.indices) return

        val clip = clips[selectedClip]

        if (clip.trimStartMs + 1000L < clip.trimEndMs) {
            updateSelectedClip(
                clip.copy(
                    trimStartMs = clip.trimStartMs + 1000L
                )
            )
        }
    }

    private fun trimEndEarlier() {
        if (selectedClip !in clips.indices) return

        val clip = clips[selectedClip]

        if (clip.trimEndMs - 1000L > clip.trimStartMs) {
            updateSelectedClip(
                clip.copy(
                    trimEndMs = clip.trimEndMs - 1000L
                )
            )
        }
    }

    private fun trimEndLater() {
        if (selectedClip !in clips.indices) return

        val clip = clips[selectedClip]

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
        if (selectedClip !in clips.indices) {
            Toast.makeText(this, "Select a clip first", Toast.LENGTH_SHORT).show()
            return
        }

        val original = clips[selectedClip]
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

        selectedClip = selectedClip + 1

        renderVideoTrack()
        updateClipInfo()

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
        updateClipInfo()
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
            LinearLayout.LayoutParams(
                dp(200),
                dp(55)
            )
        )
    }

    private fun toggleMusic() {
        val player = mediaPlayer

        if (player == null) {
            Toast.makeText(this, "Add music first", Toast.LENGTH_SHORT).show()
            return
        }

        if (musicPlaying) {
            player.pause()
            musicPlaying = false
            playButton.text = "PLAY MUSIC"
        } else {
            player.start()
            musicPlaying = true
            playButton.text = "PAUSE MUSIC"
        }
    }

    override fun onDestroy() {
        mediaPlayer?.release()
        mediaPlayer = null
        super.onDestroy()
    }
}
