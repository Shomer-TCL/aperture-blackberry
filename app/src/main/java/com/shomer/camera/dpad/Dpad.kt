/*
 * SPDX-FileCopyrightText: 2026 Shomer
 * SPDX-License-Identifier: Apache-2.0
 */

package com.shomer.camera.dpad

import android.view.KeyEvent
import android.view.View
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

/**
 * Shomer: the small D-pad layer for keypad phones (TCL Flip 2: no touch screen, no Menu key).
 *
 * The camera viewfinder keeps its own keys (CameraActivity); this is for the screens with lists.
 */
object Dpad {
    fun isOk(keyCode: Int): Boolean =
        keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER ||
            keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER

    /**
     * Up/Down in a vertical one-column RecyclerView moves exactly one row per press (also while
     * held). A row that is not fully on screen is scrolled in flush with the edge it comes from
     * and then focused, so focus never jumps out of the list. Returns false (platform handles it)
     * at the first/last row, for grids, for views inside a row and for rows that can't take focus.
     *
     * Call from dispatchKeyEvent with the window's current focus.
     */
    fun stepList(focused: View?, event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN || focused == null) {
            return false
        }
        val down = when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_DOWN -> true
            KeyEvent.KEYCODE_DPAD_UP -> false
            else -> return false
        }
        val list = focused.parent as? RecyclerView ?: return false
        val layoutManager = list.layoutManager as? LinearLayoutManager ?: return false
        if (layoutManager.orientation != RecyclerView.VERTICAL) {
            return false
        }
        if (layoutManager is GridLayoutManager && layoutManager.spanCount != 1) {
            return false
        }
        val adapter = list.adapter ?: return false
        val itemCount = adapter.itemCount
        val position = list.getChildAdapterPosition(focused)
        if (position == RecyclerView.NO_POSITION) {
            return false
        }
        if (event.repeatCount != 0) return true
        val sourceHolder = list.getChildViewHolder(focused)
        val target = if (down) position + 1 else position - 1
        if (target < 0 || target >= itemCount) {
            return false
        }
        val next = layoutManager.findViewByPosition(target)
        if (next != null) {
            if (!next.isFocusable) {
                return false
            }
            if (next.top >= list.paddingTop && next.bottom <= list.height - list.paddingBottom) {
                return next.requestFocus()
            }
        }
        val rowHeight = next?.height ?: focused.height
        val room = list.height - list.paddingTop - list.paddingBottom
        layoutManager.scrollToPositionWithOffset(
            target, if (down) (room - rowHeight).coerceAtLeast(0) else 0
        )
        val direction = if (down) View.FOCUS_DOWN else View.FOCUS_UP
        list.post {
            if (!list.isAttachedToWindow || !list.hasWindowFocus() ||
                list.findFocus() !== focused || list.adapter !== adapter ||
                list.layoutManager !== layoutManager || focused.parent !== list ||
                list.getChildViewHolder(focused) !== sourceHolder ||
                list.getChildAdapterPosition(focused) != position || target >= adapter.itemCount
            ) return@post
            val view = layoutManager.findViewByPosition(target)
            if (view != null && view.isFocusable) {
                view.requestFocus()
            } else if (focused.isAttachedToWindow) {
                focused.focusSearch(direction)?.requestFocus(direction)
            }
        }
        return true
    }
}
