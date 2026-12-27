/*
 * SPDX-FileCopyrightText: 2026 Shomer
 * SPDX-License-Identifier: Apache-2.0
 */

package com.shomer.camera.ui.dialogs

import android.app.Dialog
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.shomer.camera.R

/**
 * Shomer: a full-screen, key-driven list for the TCL Flip 2 (240x320).
 *
 * - D-pad up/down moves the highlight (wraps at both ends), the list scrolls with it.
 * - OK picks the highlighted row (cycle a value, open a sub-list or run an action).
 * - Left soft key / Back / Menu: go back from a sub-list, or close the list.
 *
 * All keys are handled here, so nothing reaches the camera while the list is open.
 */
class ShomerListDialog(
    context: Context,
    rootTitle: String,
    rootItems: () -> List<Item>,
) : Dialog(context, android.R.style.Theme_Black_NoTitleBar_Fullscreen) {

    data class Item(
        val label: String,
        val value: String? = null,
        val marked: Boolean = false,
        val onPick: (ShomerListDialog) -> Unit,
    )

    private class Page(
        val title: String,
        val items: () -> List<Item>,
        var cursor: Int = 0,
    )

    private val pages = ArrayDeque<Page>().apply { addLast(Page(rootTitle, rootItems)) }
    private var currentItems: List<Item> = listOf()
    private val rows = mutableListOf<LinearLayout>()
    private val separators = mutableListOf<View>()

    private val titleView: TextView
    private val scrollView: ScrollView
    private val listLayout: LinearLayout
    private val softLeftView: TextView
    private val rootView: LinearLayout
    private val softBarView: LinearLayout
    private val softKeyViews = mutableListOf<TextView>()

    // Only act on a key-up whose key-down was also seen here
    private var actionKeyDown: KeyEvent? = null

    private fun takeActionKeyUp(event: KeyEvent): Boolean {
        val down = actionKeyDown ?: return false
        if (down.keyCode != event.keyCode || down.deviceId != event.deviceId ||
            down.source != event.source || down.downTime != event.downTime
        ) return false
        actionKeyDown = null
        return !event.isCanceled
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) actionKeyDown = null
    }

    init {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        titleView = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), 0, dp(8), 0)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        root.addView(titleView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(28)))

        listLayout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        scrollView = ScrollView(context).apply {
            isFocusable = false
            isVerticalScrollBarEnabled = true
            isFillViewport = true
            addView(
                listLayout,
                ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
        }
        root.addView(scrollView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val softBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(6), 0, dp(6), 0)
        }
        softLeftView = softKeyText(Gravity.START or Gravity.CENTER_VERTICAL)
        val softCenter = softKeyText(Gravity.CENTER).apply {
            setText(R.string.shomer_soft_select)
        }
        val softRight = softKeyText(Gravity.END or Gravity.CENTER_VERTICAL)
        softBar.addView(softLeftView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        softBar.addView(softCenter, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        softBar.addView(softRight, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        root.addView(softBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(26)))

        rootView = root
        softBarView = softBar
        recolor()

        setContentView(root)
        window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setCancelable(true)
        setCanceledOnTouchOutside(false)

        setOnKeyListener { _, keyCode, event -> handleKey(keyCode, event) }

        render()
    }

    /**
     * Take the colours of the look shown now (also while the list is open and the look changes).
     */
    fun recolor() {
        rootView.setBackgroundColor(context.getColor(R.color.look_page))
        titleView.setBackgroundColor(context.getColor(R.color.look_bar))
        titleView.setTextColor(context.getColor(R.color.look_ink))
        softBarView.setBackgroundColor(context.getColor(R.color.look_bar))
        softKeyViews.forEach { it.setTextColor(context.getColor(R.color.look_ink)) }
        separators.forEach { it.setBackgroundColor(context.getColor(R.color.look_line)) }
        updateHighlight()
    }

    /**
     * Open a sub-list on top of the current one.
     */
    fun push(title: String, items: () -> List<Item>) {
        val initial = items().indexOfFirst { it.marked }.coerceAtLeast(0)
        pages.addLast(Page(title, items, initial))
        render()
    }

    /**
     * Go back one level, or close when already at the top.
     */
    fun pop() {
        if (pages.size > 1) {
            pages.removeLast()
            render()
        } else {
            dismiss()
        }
    }

    /**
     * Rebuild the current list (values may have changed), keeping the highlight.
     */
    fun refresh() = render()

    private fun render() {
        actionKeyDown = null // The rows and their actions are about to be replaced.
        val page = pages.last()
        titleView.text = page.title
        softLeftView.setText(
            if (pages.size > 1) R.string.shomer_soft_back else R.string.shomer_soft_close
        )

        currentItems = runCatching { page.items() }.getOrElse {
            Log.e(LOG_TAG, "Failed to build list", it)
            listOf()
        }
        page.cursor = page.cursor.coerceIn(0, (currentItems.size - 1).coerceAtLeast(0))

        listLayout.removeAllViews()
        rows.clear()
        separators.clear()
        currentItems.forEach { item ->
            val row = buildRow(item)
            rows.add(row)
            listLayout.addView(row)
            listLayout.addView(View(context).apply {
                setBackgroundColor(context.getColor(R.color.look_line))
                separators.add(this)
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1))
        }
        updateHighlight()
    }

    private fun buildRow(item: Item) = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(34)
        setPadding(dp(8), dp(4), dp(8), dp(4))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )

        addView(TextView(context).apply {
            text = if (item.marked) "● ${item.label}" else item.label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        item.value?.let { value ->
            addView(TextView(context).apply {
                text = value
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                maxLines = 1
                maxWidth = dp(104)
                ellipsize = TextUtils.TruncateAt.END
                setPadding(dp(6), 0, 0, 0)
            }, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ))
        }
    }

    private fun updateHighlight() {
        val cursor = pages.last().cursor
        rows.forEachIndexed { index, row ->
            // Shomer modern-1: the current row gets the focus fill and an accent ring
            val current = index == cursor
            row.background = if (current) focusRing() else null
            for (i in 0 until row.childCount) {
                (row.getChildAt(i) as TextView).setTextColor(
                    context.getColor(
                        when {
                            current -> R.color.look_focus_text
                            i == 0 -> R.color.look_ink
                            else -> R.color.look_sub
                        }
                    )
                )
            }
        }
        val row = rows.getOrNull(cursor) ?: return
        scrollView.post {
            if (pages.last().cursor != cursor || rows.getOrNull(cursor) !== row) return@post
            val top = row.top
            val bottom = row.bottom
            val height = scrollView.height
            when {
                cursor == 0 -> scrollView.scrollTo(0, 0)
                top < scrollView.scrollY -> scrollView.scrollTo(0, top)
                bottom > scrollView.scrollY + height -> scrollView.scrollTo(0, bottom - height + 1)
            }
        }
    }

    private fun focusRing() = GradientDrawable().apply {
        setColor(context.getColor(R.color.look_focus_fill))
        setStroke(dp(2), context.getColor(R.color.look_accent))
        cornerRadius = dp(4).toFloat()
    }

    private fun moveCursor(delta: Int) {
        if (currentItems.isEmpty()) return
        val page = pages.last()
        page.cursor = (page.cursor + delta + currentItems.size) % currentItems.size
        updateHighlight()
    }

    private fun handleKey(keyCode: Int, event: KeyEvent): Boolean {
        val isDown = event.action == KeyEvent.ACTION_DOWN
        val isUp = event.action == KeyEvent.ACTION_UP
        if (isDown && event.repeatCount == 0) actionKeyDown = null

        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (isDown) {
                    actionKeyDown = null
                    moveCursor(if (keyCode == KeyEvent.KEYCODE_DPAD_UP) -1 else 1)
                }
                return true
            }

            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_SPACE -> {
                if (isDown && event.repeatCount == 0 && !event.isCanceled) {
                    actionKeyDown = KeyEvent(event)
                } else if (isUp && takeActionKeyUp(event)) {
                    currentItems.getOrNull(pages.last().cursor)?.let { item ->
                        runCatching { item.onPick(this) }.onFailure {
                            Log.e(LOG_TAG, "Menu action failed", it)
                        }
                    }
                }
                return true
            }

            KeyEvent.KEYCODE_SOFT_LEFT, KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_BACK -> {
                if (isDown && event.repeatCount == 0 && !event.isCanceled) {
                    actionKeyDown = KeyEvent(event)
                } else if (isUp && takeActionKeyUp(event)) {
                    pop()
                }
                return true
            }

            KeyEvent.KEYCODE_SOFT_RIGHT,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_CAMERA, KeyEvent.KEYCODE_FOCUS -> {
                // Swallowed: never reach the camera while the list is open
                return true
            }
        }
        return false
    }

    private fun softKeyText(textGravity: Int) = TextView(context).apply {
        softKeyViews.add(this)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        typeface = Typeface.DEFAULT_BOLD
        gravity = textGravity
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }

    private fun dp(value: Int) = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), context.resources.displayMetrics
    ).toInt()

    companion object {
        private const val LOG_TAG = "ShomerListDialog"
    }
}
