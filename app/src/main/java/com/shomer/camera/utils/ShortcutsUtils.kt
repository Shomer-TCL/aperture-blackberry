/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.shomer.camera.utils

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import com.shomer.camera.CameraActivity
import com.shomer.camera.R

object ShortcutsUtils {
    private const val SHORTCUT_ID_SELFIE = "shortcut_selfie"
    const val SHORTCUT_ID_VIDEO = "shortcut_video"
    const val SHORTCUT_ID_QR = "shortcut_qr"

    fun registerShortcuts(context: Context) {
        val shortcutManager = context.getSystemService(ShortcutManager::class.java) ?: return
        // Shomer: no front camera, so no selfie shortcut (also disable an old pinned one)
        runCatching { shortcutManager.disableShortcuts(listOf(SHORTCUT_ID_SELFIE)) }
        val shortcuts = listOf(
            ShortcutInfo.Builder(context, SHORTCUT_ID_VIDEO)
                .setShortLabel(context.getString(R.string.shortcut_video))
                .setLongLabel(context.getString(R.string.shortcut_video))
                .setIcon(Icon.createWithResource(context, R.drawable.ic_shortcut_video))
                .setIntent(
                    Intent(context, CameraActivity::class.java)
                        .setAction(SHORTCUT_ID_VIDEO)
                        .setFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
                )
                .build(),
            ShortcutInfo.Builder(context, SHORTCUT_ID_QR)
                .setShortLabel(context.getString(R.string.shortcut_qr))
                .setLongLabel(context.getString(R.string.shortcut_qr))
                .setIcon(Icon.createWithResource(context, R.drawable.ic_shortcut_qr))
                .setIntent(
                    Intent(context, CameraActivity::class.java)
                        .setAction(SHORTCUT_ID_QR)
                        .setFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
                )
                .build()
        )
        // A locked user or a launcher policy can reject dynamic shortcut changes.
        try {
            shortcutManager.dynamicShortcuts = shortcuts
        } catch (_: IllegalStateException) {
            // Opening the camera does not depend on launcher shortcuts.
        } catch (_: IllegalArgumentException) {
            // The launcher can enforce a smaller shortcut limit.
        } catch (_: SecurityException) {
            // The caller or device policy can disallow publication.
        }
    }
}
