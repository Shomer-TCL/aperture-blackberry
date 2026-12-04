/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.shomer.camera.ui.dialogs

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.KeyEvent
import android.view.Window
import android.widget.Button
import com.shomer.camera.R

class LocationPermissionsDialog(activity: Activity) : Dialog(activity) {
    private val turnOnButton by lazy {
        findViewById<Button>(R.id.locationPermissionsDialogTurnOnButton)
    }
    private val laterButton by lazy {
        findViewById<Button>(R.id.locationPermissionsDialogLaterButton)
    }

    var onResultCallback: (Boolean) -> Unit = {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestWindowFeature(Window.FEATURE_NO_TITLE)
        setContentView(R.layout.location_permissions_dialog)
        window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        setOnCancelListener {
            onResultCallback(false)
        }

        turnOnButton.setOnClickListener {
            dismiss()
            onResultCallback(true)
        }
        laterButton.setOnClickListener {
            dismiss()
            onResultCallback(false)
        }

        // Shomer: the two buttons sit over the soft keys: left soft key = Later,
        // right soft key (or OK) = Turn on.
        setOnKeyListener { _, keyCode, event ->
            val button = when (keyCode) {
                KeyEvent.KEYCODE_SOFT_LEFT -> laterButton
                KeyEvent.KEYCODE_SOFT_RIGHT,
                KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_ENTER -> turnOnButton
                else -> return@setOnKeyListener false
            }
            if (event.action == KeyEvent.ACTION_UP) button.performClick()
            true
        }
    }
}
