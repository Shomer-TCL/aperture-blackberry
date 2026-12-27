/*
 * SPDX-FileCopyrightText: 2026 Shomer
 * SPDX-License-Identifier: Apache-2.0
 */

package com.shomer.camera

import android.content.Context
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatDelegate
import androidx.preference.PreferenceManager

/**
 * Shomer: the Theme choice (Follow system, Shomer Light, Shomer Dark). It is for settings, the
 * menu and the pop-ups; the live camera screen is always dark.
 */
object Look {
    const val KEY = "look"

    fun apply(context: Context) = apply(
        PreferenceManager.getDefaultSharedPreferences(context).getString(KEY, null)
    )

    fun apply(value: String?) = AppCompatDelegate.setDefaultNightMode(
        when (value) {
            "light" -> AppCompatDelegate.MODE_NIGHT_NO
            "dark" -> AppCompatDelegate.MODE_NIGHT_YES
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
    )

    fun isDark(context: Context) = context.resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
}
