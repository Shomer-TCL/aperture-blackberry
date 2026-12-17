/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.shomer.camera.models

import android.graphics.ColorMatrix
import android.util.Size
import androidx.camera.core.AspectRatio
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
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
    ) {
        val required: Boolean
            get() = square || cropThreeByTwo || aspectRatio == AspectRatio.RATIO_16_9 ||
                targetResolution != null || filter != null
    }

    sealed interface PhotoCaptureStatus : Event {
        data object CaptureStarted : PhotoCaptureStatus

        data class ImageSaved(
            val output: ImageCapture.OutputFileResults,
            val photoOutputStream: ByteArrayOutputStream?,
            val imageOutputFormat: Int,
            val processing: PhotoProcessing,
        ) : PhotoCaptureStatus

        data class Error(
            val exception: ImageCaptureException,
        ) : PhotoCaptureStatus
    }
}
