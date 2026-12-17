/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.shomer.camera.utils

import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.CompletableDeferred
import com.shomer.camera.ext.permissionsGranted

/**
 * A coroutine-based class that checks main app permissions.
 */
class PermissionsChecker(
    private val activity: ComponentActivity,
    private val permissions: Array<String>,
) {
    private var pendingRequest: CompletableDeferred<Boolean>? = null

    private val activityResultLauncher = activity.registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val request = pendingRequest
        pendingRequest = null
        // An empty Android result can mean the request was interrupted. It must still settle.
        request?.complete(activity.permissionsGranted(permissions))
    }

    suspend fun requestPermissions(): Boolean {
        if (activity.permissionsGranted(permissions)) return true
        pendingRequest?.let { return it.await() }

        val request = CompletableDeferred<Boolean>()
        pendingRequest = request
        try {
            activityResultLauncher.launch(permissions)
        } catch (_: IllegalStateException) {
            pendingRequest = null
            request.complete(false)
        }
        return request.await()
    }
}
