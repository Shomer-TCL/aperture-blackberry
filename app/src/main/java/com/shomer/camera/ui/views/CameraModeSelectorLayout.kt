/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.shomer.camera.ui.views

import android.animation.AnimatorSet
import android.animation.ValueAnimator
import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.view.doOnLayout
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import com.google.android.material.button.MaterialButton
import com.shomer.camera.R
import com.shomer.camera.ext.px
import com.shomer.camera.models.CameraMode
import com.shomer.camera.models.CameraState
import com.shomer.camera.utils.TimeUtils
import kotlin.reflect.cast

class CameraModeSelectorLayout @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {
    // Views
    private val cameraModeButtonsLinearLayout by lazy { findViewById<LinearLayout>(R.id.cameraModeButtonsLinearLayout) }
    private val cameraModeHighlightButton by lazy { findViewById<MaterialButton>(R.id.cameraModeHighlightButton) }
    private val videoDurationButton by lazy { findViewById<MaterialButton>(R.id.videoDurationButton) }

    // System services
    private val layoutInflater by lazy { context.getSystemService(LayoutInflater::class.java) }

    private val cameraToButton = mutableMapOf<CameraMode, MaterialButton>()

    private var inSingleCaptureMode = false
    private var cameraState = CameraState.IDLE
    private var selectedMode: CameraMode? = null
    private var highlightOwner: Any? = null
    private var highlightAnimator: AnimatorSet? = null

    var onModeSelectedCallback: (cameraMode: CameraMode) -> Unit = {}

    init {
        inflate(context, R.layout.camera_mode_selector_layout, this)

        for (cameraMode in CameraMode.entries) {
            cameraToButton[cameraMode] = MaterialButton::class.cast(
                layoutInflater.inflate(
                    R.layout.camera_mode_button, this, false
                )
            ).apply {
                setText(
                    when (cameraMode) {
                        CameraMode.PHOTO -> R.string.camera_mode_photo
                        CameraMode.VIDEO -> R.string.camera_mode_video
                        CameraMode.QR -> R.string.camera_mode_qr
                    }
                )
                setOnClickListener { onModeSelectedCallback(cameraMode) }
            }.also {
                cameraModeButtonsLinearLayout.addView(it)
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        selectedMode?.let(::setCurrentCameraMode)
    }

    override fun onDetachedFromWindow() {
        highlightOwner = null
        highlightAnimator?.cancel()
        highlightAnimator = null
        super.onDetachedFromWindow()
    }

    fun setCurrentCameraMode(cameraMode: CameraMode) {
        val currentCameraModeButton = cameraToButton.getValue(cameraMode)
        selectedMode = cameraMode
        updateButtons()

        val owner = Any()
        highlightOwner = owner
        highlightAnimator?.cancel()
        highlightAnimator = null
        doOnLayout {
            if (highlightOwner !== owner) return@doOnLayout

            val position = ValueAnimator.ofFloat(
                cameraModeHighlightButton.x, currentCameraModeButton.x + 16.px
            ).apply {
                addUpdateListener {
                    cameraModeHighlightButton.x = it.animatedValue as Float
                }
            }
            val width = ValueAnimator.ofInt(
                cameraModeHighlightButton.width, currentCameraModeButton.width
            ).apply {
                addUpdateListener {
                    cameraModeHighlightButton.width = it.animatedValue as Int
                }
            }
            highlightAnimator = AnimatorSet().apply {
                playTogether(position, width)
                start()
            }
        }
    }

    fun setInSingleCaptureMode(inSingleCaptureMode: Boolean) {
        this.inSingleCaptureMode = inSingleCaptureMode

        updateButtons()
    }

    fun setCameraState(cameraState: CameraState) {
        this.cameraState = cameraState

        // Update video duration button
        videoDurationButton.isVisible = cameraState.isRecordingVideo

        updateButtons()
    }

    fun setVideoRecordingDuration(duration: Long) {
        videoDurationButton.text = TimeUtils.convertNanosToString(duration)
    }

    private fun updateButtons() {
        cameraModeHighlightButton.isInvisible = cameraState.isRecordingVideo || inSingleCaptureMode
        cameraToButton.forEach { (mode, button) ->
            button.isInvisible = cameraState.isRecordingVideo || inSingleCaptureMode
            button.isEnabled = selectedMode != null && mode != selectedMode &&
                cameraState == CameraState.IDLE && !inSingleCaptureMode
        }
    }
}
