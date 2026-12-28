/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.shomer.camera.models

import android.graphics.ColorMatrix
import android.util.Size
import androidx.camera.core.AspectRatio
import android.net.Uri
import java.io.ByteArrayOutputStream

/**
 * A generic event, emitted by the VM, handled by the activity.
 * Consider those as one-shot events, so they shouldn't be handled more than once per emission.
 */
sealed interface Event {
    /**
     * No camera is available on the device, the app should close.
     */
    data object NoCamera : Event

    /**
     * Photo capture event.
     */
    data class PhotoProcessing(
        val square: Boolean = false,
        val cropThreeByTwo: Boolean = false,
        val aspectRatio: Int = AspectRatio.RATIO_4_3,
        val targetResolution: Size? = null,
        val filter: ColorMatrix? = null,
        val secureVisit: Long = 0L,
    ) {
        val required: Boolean
            get() = square || cropThreeByTwo || aspectRatio == AspectRatio.RATIO_16_9 ||
                targetResolution != null || filter != null
    }

    sealed interface PhotoCaptureStatus : Event {
        data object CaptureStarted : PhotoCaptureStatus

        data class ImageSaved(
            val savedUri: Uri?,
            val photoOutputStream: ByteArrayOutputStream?,
            val processing: PhotoProcessing,
            val originalFallback: Boolean = false,
        ) : PhotoCaptureStatus

        data object SaveDeferred : PhotoCaptureStatus
        data object Error : PhotoCaptureStatus
    }
}
