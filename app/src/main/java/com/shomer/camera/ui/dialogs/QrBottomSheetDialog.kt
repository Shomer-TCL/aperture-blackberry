/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.shomer.camera.ui.dialogs

import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.text.method.LinkMovementMethod
import android.view.KeyEvent
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.cardview.widget.CardView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.shomer.camera.R
import com.shomer.camera.ext.getThemeColor
import com.shomer.camera.ext.px
import com.shomer.camera.ext.sendWithBalAllowed
import com.shomer.camera.models.QrResult
import com.shomer.camera.ui.recyclerview.SimpleListAdapter
import com.shomer.camera.ui.recyclerview.UniqueItemDiffCallback

// "context" inside is the dialog's own, which has the colours of the theme choice.
class QrBottomSheetDialog(activityContext: Context) : BottomSheetDialog(activityContext) {
    // System services
    private val clipboardManager = context.getSystemService(ClipboardManager::class.java)
    private val keyguardManager = context.getSystemService(KeyguardManager::class.java)

    // Views
    private val actionsRecyclerView by lazy {
        findViewById<RecyclerView>(R.id.actionsRecyclerView)!!
    }
    private val cardView by lazy {
        findViewById<CardView>(R.id.cardView)!!
    }
    private val copyImageButton by lazy {
        findViewById<ImageButton>(R.id.copyImageButton)!!
    }
    private val dataTextView by lazy {
        findViewById<TextView>(R.id.dataTextView)!!
    }
    private val iconImageView by lazy {
        findViewById<ImageView>(R.id.iconImageView)!!
    }
    private val shareImageButton by lazy {
        findViewById<ImageButton>(R.id.shareImageButton)!!
    }
    private val titleTextView by lazy {
        findViewById<TextView>(R.id.titleTextView)!!
    }

    private val textAction by lazy {
        QrResult.Action(context) {
            setTitle(R.string.qr_text)
            setContentDescription(R.string.qr_text)
            setIcon(R.drawable.ic_text_snippet)
        }
    }

    // RecyclerView
    private val actionsAdapter by lazy {
        object : SimpleListAdapter<QrResult.Action, MaterialButton>(
            UniqueItemDiffCallback(),
            R.layout.qr_bottom_sheet_action_button,
        ) {
            override fun ViewHolder.onBindView(item: QrResult.Action) {
                view.text = item.title
                view.contentDescription = item.contentDescription
                view.setOnClickListener {
                    try {
                        item.pendingIntent?.sendWithBalAllowed()
                    } catch (_: PendingIntent.CanceledException) {
                        Toast.makeText(
                            context,
                            R.string.qr_no_app_available_for_action,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
                if (item.canTintIcon) {
                    item.icon?.setTint(
                        context.getThemeColor(com.google.android.material.R.attr.colorOnBackground)
                    )
                }
                item.icon?.loadDrawable(context)?.also { drawable ->
                    drawable.setBounds(0, 0, 15.px, 15.px)

                    view.setCompoundDrawables(
                        drawable, null, null, null
                    )
                } ?: view.setCompoundDrawables(null, null, null, null)
            }
        }
    }

    var qrResult: QrResult? = null
        private set
    private var softKeyDown: KeyEvent? = null

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) softKeyDown = null
    }

    override fun onStop() {
        softKeyDown = null
        super.onStop()
    }

    private fun copyQrText() {
        val currentResult = qrResult ?: return
        val clipboard = clipboardManager ?: return
        try {
            clipboard.setPrimaryClip(ClipData.newPlainText("", currentResult.text))
        } catch (_: RuntimeException) {
            return // The platform can refuse clipboard access in this window state.
        }
        Toast.makeText(context, R.string.shomer_qr_copied, Toast.LENGTH_SHORT).show()
    }

    init {
        setContentView(R.layout.qr_bottom_sheet_dialog)

        cardView.setOnClickListener {
            qrResult?.actions?.firstOrNull()?.let { action ->
                try {
                    action.pendingIntent?.sendWithBalAllowed()
                } catch (_: PendingIntent.CanceledException) {
                    Toast.makeText(
                        context,
                        R.string.qr_no_app_available_for_action,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }

        copyImageButton.setOnClickListener { copyQrText() }

        shareImageButton.setOnClickListener {
            qrResult?.text?.let {
                context.startActivity(
                    Intent.createChooser(
                        Intent(Intent.ACTION_SEND).apply {
                            type = ClipDescription.MIMETYPE_TEXT_PLAIN
                            putExtra(Intent.EXTRA_TEXT, it)
                        },
                        context.getString(R.string.qr_share_with_action),
                    )
                )
            }
        }

        actionsRecyclerView.adapter = actionsAdapter

        // Shomer: open full height (no half-shown sheet on 240x320) and drive it by keys:
        // left soft key closes, right soft key copies, OK acts on the focused item.
        behavior.skipCollapsed = true
        behavior.state = BottomSheetBehavior.STATE_EXPANDED
        setOnKeyListener { _, keyCode, event ->
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) softKeyDown = null
            if (keyCode != KeyEvent.KEYCODE_SOFT_LEFT && keyCode != KeyEvent.KEYCODE_SOFT_RIGHT) {
                return@setOnKeyListener false
            }
            when (event.action) {
                KeyEvent.ACTION_DOWN -> if (event.repeatCount == 0 && !event.isCanceled) softKeyDown = KeyEvent(event)
                KeyEvent.ACTION_UP -> {
                    val down = softKeyDown
                    if (down != null && down.keyCode == keyCode && down.deviceId == event.deviceId &&
                        down.source == event.source && down.downTime == event.downTime
                    ) {
                        softKeyDown = null
                        if (!event.isCanceled) {
                            if (keyCode == KeyEvent.KEYCODE_SOFT_LEFT) dismiss()
                            else copyQrText()
                        }
                    }
                }
            }
            true
        }
    }

    fun setQrResult(qrResult: QrResult) {
        if (isShowing) {
            return
        }

        this.qrResult = qrResult

        dataTextView.text = qrResult.text

        val firstAction = qrResult.actions.firstOrNull() ?: textAction
        cardView.contentDescription = firstAction.contentDescription
        titleTextView.text = firstAction.title
        if (firstAction.canTintIcon) {
            firstAction.icon?.setTint(
                context.getThemeColor(com.google.android.material.R.attr.colorOnBackground)
            )
        }
        iconImageView.isVisible = firstAction.icon != null
        iconImageView.setImageIcon(firstAction.icon)

        // Make links clickable if not on locked keyguard
        dataTextView.movementMethod = when (keyguardManager.isKeyguardLocked) {
            true -> null
            false -> LinkMovementMethod.getInstance()
        }

        actionsAdapter.submitList(qrResult.actions.drop(1))

        // Shomer: links open from the card, so the text itself is not a D-pad stop
        dataTextView.isFocusable = false

        // Show the dialog
        show()
        cardView.requestFocus()
    }
}
