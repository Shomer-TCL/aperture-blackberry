/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.shomer.camera.ui.views

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.AttributeSet
import android.util.Log
import android.view.KeyEvent
import android.widget.ImageButton
import android.widget.ImageView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.isVisible
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.shomer.camera.R
import com.shomer.camera.ext.smoothRotate
import com.shomer.camera.models.MediaType
import com.shomer.camera.models.Rotation
import com.shomer.camera.utils.ExifUtils
import java.io.IOException
import java.io.InputStream

/**
 * Image/video preview fragment
 */
class CapturePreviewLayout(context: Context, attrs: AttributeSet?) : ConstraintLayout(
    context, attrs
) {
    private var uri: Uri? = null
    private var photoInputStream: InputStream? = null
    private lateinit var mediaType: MediaType

    private var exoPlayer: ExoPlayer? = null
    private var readyVideoPlayer: ExoPlayer? = null
    private var resumePlayer: ExoPlayer? = null
    private var previewPaused = true

    private val cancelButton by lazy { findViewById<ImageButton>(R.id.cancelButton) }
    private val confirmButton by lazy { findViewById<ImageButton>(R.id.confirmButton) }
    private val imageView by lazy { findViewById<ImageView>(R.id.imageView) }
    private val videoView by lazy { findViewById<PlayerView>(R.id.videoView) }

    /**
     * input is null == canceled
     * input is not null == confirmed
     */
    internal var onChoiceCallback: (input: Any?) -> Unit = {}
    internal var onPreviewFailure: () -> Unit = {}

    private var screenRotation = Rotation.ROTATION_0

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)

        setOnClickListener {
            // Prevent clicks behind the view
        }

        cancelButton.setOnClickListener {
            clearPreview()
            onChoiceCallback(null)
        }
        confirmButton.setOnClickListener {
            val input = uri ?: photoInputStream ?: return@setOnClickListener
            if (mediaType == MediaType.VIDEO) {
                val player = exoPlayer ?: return@setOnClickListener
                if (readyVideoPlayer !== player || player.playerError != null) return@setOnClickListener
            }
            photoInputStream = null // ownership moves to the callback
            clearPreview()
            onChoiceCallback(input)
        }
        // ImageButton makes itself focusable in its constructor, over the XML;
        // the soft keys drive these, so they must never be D-pad stops.
        cancelButton.isFocusable = false
        confirmButton.isFocusable = false
    }

    /**
     * Shomer: nothing on this screen takes focus; the soft-key bar drives it. Kept so the
     * caller does not change.
     */
    internal fun focusConfirm() {
        requestFocus()
    }

    // Shomer: the key-down that started an action, so its key-up is not taken twice.
    private var shomerDown: KeyEvent? = null

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (!hasWindowFocus) shomerDown = null
    }

    override fun onDetachedFromWindow() {
        clearPreview()
        super.onDetachedFromWindow()
    }

    /**
     * Shomer: left soft key = Retake, OK (or the right soft key) = Use. Fires on key-up so the
     * camera screen behind never sees a stray key-up. Back is left to the activity (leave).
     */
    internal fun handleShomerKey(event: KeyEvent): Boolean {
        // A different physical key pressed during a preview gesture cancels that gesture.
        // Directional keys are still consumed and Back still goes to the Activity.
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            shomerDown = null
        }
        val action = when (event.keyCode) {
            KeyEvent.KEYCODE_SOFT_LEFT -> cancelButton
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_SOFT_RIGHT -> confirmButton
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT -> return true
            else -> return false
        }
        when (event.action) {
            KeyEvent.ACTION_DOWN -> if (event.repeatCount == 0 && !event.isCanceled) {
                shomerDown = KeyEvent(event)
            }
            KeyEvent.ACTION_UP -> {
                val down = shomerDown
                if (down != null && down.keyCode == event.keyCode &&
                    down.deviceId == event.deviceId && down.source == event.source &&
                    down.downTime == event.downTime
                ) {
                    shomerDown = null
                    if (!event.isCanceled) action.performClick()
                }
            }
        }
        return true
    }

    internal fun updateSource(uri: Uri, mediaType: MediaType): Boolean {
        clearPreview()
        this.uri = uri
        this.mediaType = mediaType

        imageView.isVisible = mediaType == MediaType.PHOTO
        videoView.isVisible = mediaType == MediaType.VIDEO

        return tryStartPreview()
    }

    internal fun updateSource(photoInputStream: InputStream): Boolean {
        clearPreview()
        this.photoInputStream = photoInputStream
        this.mediaType = MediaType.PHOTO

        imageView.isVisible = true
        videoView.isVisible = false

        return tryStartPreview()
    }

    private fun tryStartPreview(): Boolean {
        try {
            startPreview()
            return true
        } catch (_: IOException) {
            Log.w(LOG_TAG, "Could not decode capture preview")
        } catch (_: RuntimeException) {
            Log.w(LOG_TAG, "Could not initialize capture preview")
        }
        clearPreview()
        return false
    }

    fun setScreenRotation(screenRotation: Rotation) {
        this.screenRotation = screenRotation

        val compensationValue = screenRotation.compensationValue.toFloat()

        cancelButton.smoothRotate(compensationValue)
        confirmButton.smoothRotate(compensationValue)
    }

    private fun startPreview() {
        assert((uri == null) != (photoInputStream == null)) {
            "Expected uri or photoInputStream, not both."
        }
        when (mediaType) {
            MediaType.PHOTO -> {
                if (uri != null) {
                    imageView.rotation = 0f
                    imageView.scaleX = 1f
                    val sourceUri = checkNotNull(uri)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        val source = ImageDecoder.createSource(context.contentResolver, sourceUri)
                        imageView.setImageDrawable(ImageDecoder.decodeDrawable(source) { decoder, info, _ ->
                            decoder.setTargetSampleSize(previewSample(info.size.width, info.size.height))
                        })
                    } else {
                        imageView.setImageURI(sourceUri)
                        if (imageView.drawable == null) throw IOException("No capture preview drawable")
                    }
                } else {
                    val inputStream = photoInputStream!!
                    val transform = ExifUtils.getTransform(inputStream)
                    // Decode only display-sized pixels; Use still receives the original stream.
                    inputStream.mark(Int.MAX_VALUE)
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeStream(inputStream, null, bounds)
                    inputStream.reset()
                    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                        throw IOException("No capture preview dimensions")
                    }
                    val sample = previewSample(bounds.outWidth, bounds.outHeight)
                    val bitmap = BitmapFactory.decodeStream(
                        inputStream, null, BitmapFactory.Options().apply { inSampleSize = sample }
                    ) ?: throw IOException("No capture preview bitmap")
                    try {
                        inputStream.reset()
                    } catch (e: IOException) {
                        bitmap.recycle()
                        throw e
                    }
                    Log.d(LOG_TAG, "Preview transform=$transform screenRotation=$screenRotation")
                    imageView.rotation =
                        transform.rotation.offset.toFloat() - screenRotation.offset
                    imageView.scaleX = if (transform.mirror) {
                        -1f
                    } else {
                        1f
                    }
                    imageView.setImageBitmap(bitmap)
                }
            }

            MediaType.VIDEO -> {
                val player = ExoPlayer.Builder(context).build()
                exoPlayer = player
                player.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (exoPlayer === player && playbackState == Player.STATE_READY) {
                            readyVideoPlayer = player
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        // Let the player finish dispatching the error before releasing it.
                        post {
                            if (exoPlayer !== player) return@post
                            clearPreview()
                            onPreviewFailure()
                        }
                    }
                })
                videoView.player = player
                player.setMediaItem(MediaItem.fromUri(uri!!))
                player.playWhenReady = !previewPaused
                if (previewPaused) resumePlayer = player
                player.seekTo(0)
                player.prepare()
            }
        }
    }

    private fun previewSample(width: Int, height: Int): Int {
        var sample = 1
        val largestSide = maxOf(width, height)
        while (largestSide / sample > MAX_PREVIEW_SIDE) sample *= 2
        return sample
    }

    internal fun pausePreview() {
        previewPaused = true
        shomerDown = null
        exoPlayer?.let { player ->
            if (player.playWhenReady) resumePlayer = player
            player.pause()
        }
    }

    internal fun resumePreview() {
        previewPaused = false
        val player = resumePlayer
        resumePlayer = null
        if (player != null && player === exoPlayer) player.play()
    }

    private fun clearPreview() {
        shomerDown = null
        resumePlayer = null
        uri = null
        val oldStream = photoInputStream
        photoInputStream = null
        oldStream?.let { runCatching { it.close() } }
        imageView.setImageResource(R.drawable.ic_broken_image)
        val player = exoPlayer
        exoPlayer = null
        readyVideoPlayer = null
        if (player != null) {
            videoView.player = null
            runCatching { player.release() }
        }
    }

    companion object {
        private const val LOG_TAG = "Aperture"
        private const val MAX_PREVIEW_SIDE = 1024
    }
}
