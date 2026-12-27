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
import android.view.View
import android.view.Window
import android.widget.Button
import android.widget.TextView
import com.shomer.camera.R

class LocationPermissionsDialog(activity: Activity) : Dialog(activity) {
    private val turnOnButton by lazy {
        findViewById<Button>(R.id.locationPermissionsDialogTurnOnButton)
    }
    private val laterButton by lazy {
        findViewById<Button>(R.id.locationPermissionsDialogLaterButton)
    }

    var onResultCallback: (Boolean) -> Unit = {}
    private var actionDown: KeyEvent? = null
    private var resultSent = false

    override fun onStart() {
        super.onStart()
        actionDown = null
        resultSent = false
    }

    override fun onStop() {
        actionDown = null
        super.onStop()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) actionDown = null
    }

    private fun finishChoice(enabled: Boolean) {
        if (resultSent) return
        resultSent = true
        actionDown = null
        dismiss()
        onResultCallback(enabled)
    }

    /** Take the colours of the look shown now. */
    fun recolor() {
        val title = findViewById<TextView>(R.id.locationPermissionsDialogTitle) ?: return
        val bar = laterButton.parent as View
        (title.parent as View).setBackgroundColor(context.getColor(R.color.look_card))
        title.setTextColor(context.getColor(R.color.look_ink))
        findViewById<TextView>(R.id.locationPermissionsDialogDescription)
            .setTextColor(context.getColor(R.color.look_sub))
        bar.setBackgroundColor(context.getColor(R.color.look_bar))
        laterButton.setTextColor(context.getColor(R.color.look_ink))
        turnOnButton.setTextColor(context.getColor(R.color.look_accent))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestWindowFeature(Window.FEATURE_NO_TITLE)
        setContentView(R.layout.location_permissions_dialog)
        window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        setOnCancelListener { finishChoice(false) }
        turnOnButton.setOnClickListener { finishChoice(true) }
        laterButton.setOnClickListener { finishChoice(false) }

        // Shomer: the two buttons sit over the soft keys: left soft key = Later,
        // right soft key (or OK) = Turn on.
        setOnKeyListener { _, keyCode, event ->
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) actionDown = null
            val button = when (keyCode) {
                KeyEvent.KEYCODE_SOFT_LEFT -> laterButton
                KeyEvent.KEYCODE_SOFT_RIGHT,
                KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_NUMPAD_ENTER -> turnOnButton
                else -> return@setOnKeyListener false
            }
            when (event.action) {
                KeyEvent.ACTION_DOWN -> if (event.repeatCount == 0 && !event.isCanceled) actionDown = KeyEvent(event)
                KeyEvent.ACTION_UP -> {
                    val down = actionDown
                    if (down != null && down.keyCode == keyCode && down.deviceId == event.deviceId &&
                        down.source == event.source && down.downTime == event.downTime
                    ) {
                        actionDown = null
                        if (!event.isCanceled) button.performClick()
                    }
                }
            }
            true
        }
    }
}
