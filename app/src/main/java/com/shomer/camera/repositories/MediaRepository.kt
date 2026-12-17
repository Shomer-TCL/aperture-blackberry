/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.shomer.camera.repositories

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import com.shomer.camera.flow.CapturedMediaFlow

class MediaRepository(
    private val context: Context,
) {
    fun capturedMedia() = CapturedMediaFlow(context).flowData()

    fun fileExists(uri: Uri): Boolean = try {
        // Check this exact item, not an ID in a different media collection or volume.
        context.contentResolver.query(
            uri, arrayOf(MediaStore.MediaColumns._ID), null, null, null
        )?.use { it.moveToFirst() } == true
    } catch (_: SecurityException) {
        false
    } catch (_: IllegalArgumentException) {
        false
    }

    fun broadcastNewPicture(uri: Uri) = context.sendBroadcast(Intent(ACTION_NEW_PICTURE, uri))

    fun broadcastNewVideo(uri: Uri) = context.sendBroadcast(Intent(ACTION_NEW_VIDEO, uri))

    companion object {
        private const val ACTION_NEW_PICTURE = "android.hardware.action.NEW_PICTURE"
        private const val ACTION_NEW_VIDEO = "android.hardware.action.NEW_VIDEO"
    }
}
