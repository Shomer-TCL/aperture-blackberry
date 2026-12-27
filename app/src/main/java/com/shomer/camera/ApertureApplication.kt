/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.shomer.camera

import android.annotation.SuppressLint
import android.app.Application
import androidx.camera.camera2.internal.CameraCompatibilityFilter
import com.google.android.material.color.DynamicColors
import kotlinx.coroutines.MainScope
import com.shomer.camera.repositories.CameraRepository
import com.shomer.camera.repositories.MediaRepository
import com.shomer.camera.repositories.OverlaysRepository
import com.shomer.camera.repositories.PreferencesRepository

class ApertureApplication : Application() {
    private val coroutineScope = MainScope()

    val cameraRepository by lazy { CameraRepository(this, coroutineScope, overlaysRepository) }
    val mediaRepository by lazy { MediaRepository(this) }
    val overlaysRepository by lazy { OverlaysRepository(this) }
    val preferencesRepository by lazy { PreferencesRepository(this, coroutineScope) }

    @SuppressLint("RestrictedApi")
    override fun onCreate() {
        super.onCreate()

        // TCL's soft-key strip (MenuBar) is kept out of every window: built for that phone only.
        TclMenuBar.install(this)

        Look.apply(this)

        // Observe dynamic colors changes
        DynamicColors.applyToActivitiesIfAvailable(this)

        // Set backward compatible camera ids
        CameraCompatibilityFilter.setBackwardCompatibleCameraIds(
            overlaysRepository.backwardCompatibleCameraIds.asList()
        )

        // Pre-warm CameraX provider in parallel with Activity creation
        try {
            androidx.camera.lifecycle.ProcessCameraProvider.getInstance(this)
        } catch (_: Exception) {
        }
    }
}
