/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.shomer.camera

import android.hardware.input.InputManager
import android.os.Bundle
import android.util.Log
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.annotation.CallSuper
import androidx.annotation.Px
import androidx.annotation.XmlRes
import androidx.appcompat.app.AppCompatActivity
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.core.content.edit
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceGroup
import androidx.preference.PreferenceManager
import androidx.preference.SwitchPreference
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.appbar.MaterialToolbar
import kotlinx.coroutines.launch
import com.shomer.camera.dpad.Dpad
import com.shomer.camera.ext.setOffset
import com.shomer.camera.models.HardwareKey
import com.shomer.camera.models.Permission
import com.shomer.camera.models.PermissionState
import com.shomer.camera.repositories.PreferencesRepository.Companion.preferenceStringToGestureAction
import com.shomer.camera.repositories.PreferencesRepository.Companion.sharedPreferencesKeyPrefix
import com.shomer.camera.repositories.PreferencesRepository.Companion.toPreferenceString
import com.shomer.camera.utils.CameraSoundsUtils
import com.shomer.camera.utils.PermissionsManager

class SettingsActivity : AppCompatActivity(R.layout.activity_settings) {
    // Views
    private val appBarLayout by lazy { findViewById<AppBarLayout>(R.id.appBarLayout) }
    private val coordinatorLayout by lazy { findViewById<CoordinatorLayout>(R.id.coordinatorLayout) }
    private val toolbar by lazy { findViewById<MaterialToolbar>(R.id.toolbar) }

    // Permissions manager
    private val permissionsManager = PermissionsManager(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Enable edge-to-edge
        enableEdgeToEdge()

        if (savedInstanceState == null) {
            supportFragmentManager
                .beginTransaction()
                .replace(R.id.settings, RootSettingsFragment())
                .commit()
        }

        setSupportActionBar(toolbar)
        supportActionBar?.apply {
            // Shomer: no Up arrow; the left soft key (labelled Back) does its job.
            setDisplayHomeAsUpEnabled(false)
            setDisplayShowHomeEnabled(false)
        }
        toolbar.isFocusable = false
        toolbar.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
    }

    /**
     * Shomer: one row per Up/Down in the settings lists (see [Dpad.stepList]); everything else
     * (soft keys, Back, OK) as before.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) softLeftDown = null
        if (event.keyCode == KeyEvent.KEYCODE_SOFT_LEFT || event.keyCode == KeyEvent.KEYCODE_MENU) {
            when (event.action) {
                KeyEvent.ACTION_DOWN -> if (event.repeatCount == 0 && !event.isCanceled) {
                    softLeftDown = KeyEvent(event)
                }
                KeyEvent.ACTION_UP -> {
                    val down = softLeftDown
                    if (down != null && down.deviceId == event.deviceId &&
                        down.source == event.source && down.downTime == event.downTime
                    ) {
                        softLeftDown = null
                        if (!event.isCanceled) onBackPressedDispatcher.onBackPressed()
                    }
                }
            }
            return true
        }
        if (Dpad.stepList(currentFocus, event)) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private var softLeftDown: KeyEvent? = null

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) softLeftDown = null
    }

    override fun onPause() {
        softLeftDown = null
        super.onPause()
    }

    override fun onOptionsItemSelected(item: MenuItem) = when (item.itemId) {
        android.R.id.home -> {
            onBackPressedDispatcher.onBackPressed()
            true
        }

        else -> {
            super.onOptionsItemSelected(item)
        }
    }

    abstract class SettingsFragment(
        @XmlRes private val preferencesResId: Int,
    ) : PreferenceFragmentCompat() {
        private val settingsActivity
            get() = activity as SettingsActivity

        protected val permissionsManager
            get() = settingsActivity.permissionsManager

        @Px
        private var appBarOffset = -1

        private val offsetChangedListener = AppBarLayout.OnOffsetChangedListener { _, i ->
            appBarOffset = -i
        }

        override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
            super.onViewCreated(view, savedInstanceState)

            settingsActivity.appBarLayout.apply {
                if (appBarOffset != -1) {
                    setOffset(appBarOffset, settingsActivity.coordinatorLayout)
                } else {
                    setExpanded(true, false)
                }

                setLiftOnScrollTargetView(listView)

                addOnOffsetChangedListener(offsetChangedListener)
            }
        }

        override fun onDestroyView() {
            settingsActivity.appBarLayout?.apply {
                removeOnOffsetChangedListener(offsetChangedListener)

                setLiftOnScrollTargetView(null)
            }

            super.onDestroyView()
        }

        @CallSuper
        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            setPreferencesFromResource(preferencesResId, rootKey)
            // Shomer: at 240px the icons squeeze titles into 3-4 wrapped lines; drop them.
            preferenceScreen?.let { stripIcons(it) }
        }

        private fun stripIcons(p: androidx.preference.Preference) {
            p.icon = null
            p.isIconSpaceReserved = false
            if (p is androidx.preference.PreferenceGroup) {
                for (i in 0 until p.preferenceCount) stripIcons(p.getPreference(i))
            }
        }

        @CallSuper
        override fun onCreateRecyclerView(
            inflater: LayoutInflater,
            parent: ViewGroup,
            savedInstanceState: Bundle?
        ) = super.onCreateRecyclerView(inflater, parent, savedInstanceState).apply {
            clipToPadding = false
            isVerticalScrollBarEnabled = false
            // Shomer: a changed row is drawn again in place; the fade to a new row lost its focus
            itemAnimator = null
            setBackgroundColor(context.getColor(R.color.look_page))
            val gap = (3 * resources.displayMetrics.density).toInt().coerceAtLeast(1)
            addItemDecoration(object : RecyclerView.ItemDecoration() {
                override fun getItemOffsets(outRect: android.graphics.Rect, view: View,
                    parent: RecyclerView, state: RecyclerView.State) {
                    outRect.set(gap * 2, gap, gap * 2, gap)
                }
            })

            // Shomer: every row shows a fill and a ring when the D-pad is on it
            addOnChildAttachStateChangeListener(object :
                RecyclerView.OnChildAttachStateChangeListener {
                override fun onChildViewAttachedToWindow(view: View) {
                    if (view.isFocusable) {
                        view.background = view.context.getDrawable(R.drawable.look_row)
                        view.minimumHeight = (48 * resources.displayMetrics.density).toInt()
                        view.findViewById<android.widget.TextView>(android.R.id.title)?.apply {
                            textSize = 14f
                            setTypeface(typeface, android.graphics.Typeface.BOLD)
                        }
                        view.findViewById<android.widget.TextView>(android.R.id.summary)?.textSize = 11f
                    }
                }

                override fun onChildViewDetachedFromWindow(view: View) {}
            })

            ViewCompat.setOnApplyWindowInsetsListener(this) { _, windowInsets ->
                val insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())

                updatePadding(
                    bottom = insets.bottom,
                    left = insets.left,
                    right = insets.right,
                )

                windowInsets
            }
        }
    }

    class RootSettingsFragment : SettingsFragment(R.xml.root_preferences) {
        private fun focusRow(key: String) {
            val list = listView ?: return
            val place = (list.adapter as? PreferenceGroup.PreferencePositionCallback)
                ?.getPreferenceAdapterPosition(key) ?: return
            list.layoutManager?.findViewByPosition(place)?.requestFocus()
        }

        private val enableZsl by lazy { findPreference<SwitchPreference>("enable_zsl")!! }
        private val photoCaptureMode by lazy {
            findPreference<ListPreference>("photo_capture_mode")!!
        }
        private val saveLocation by lazy { findPreference<SwitchPreference>("save_location") }
        private val shutterSound by lazy { findPreference<SwitchPreference>("shutter_sound") }

        // Remember switches
        private val rememberSettings by lazy {
            findPreference<SwitchPreference>("remember_settings")!!
        }
        private val rememberFormatResolutionCaptureMode by lazy {
            findPreference<SwitchPreference>("remember_format_resolution_capture_mode")!!
        }
        private val rememberHdr by lazy {
            findPreference<SwitchPreference>("remember_hdr")!!
        }
        private val rememberGridStabilization by lazy {
            findPreference<SwitchPreference>("remember_grid_stabilization")!!
        }

        private val photoCaptureModePreferenceChangeListener =
            Preference.OnPreferenceChangeListener { preference, newValue ->
                val currentPhotoCaptureMode = if (preference == photoCaptureMode) {
                    newValue as String
                } else {
                    photoCaptureMode.value
                }

                val enableZslCanBeEnabled = currentPhotoCaptureMode == "minimize_latency"
                enableZsl.isChecked = enableZsl.isChecked && enableZslCanBeEnabled
                enableZsl.isEnabled = enableZslCanBeEnabled

                true
            }

        @Suppress("UnsafeOptInUsageError")
        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            super.onCreatePreferences(savedInstanceState, rootKey)

            saveLocation?.let {
                // Reset location back to off if permissions aren't granted
                it.isChecked = it.isChecked && permissionsManager.permissionState(
                    Permission.LOCATION
                ) == PermissionState.GRANTED
                it.onPreferenceChangeListener =
                    Preference.OnPreferenceChangeListener { _, newValue ->
                        if (!(newValue as Boolean)) {
                            return@OnPreferenceChangeListener true
                        }

                        // Persist ON only after permission is actually granted.
                        it.isEnabled = false
                        viewLifecycleOwner.lifecycleScope.launch {
                            try {
                                val result = permissionsManager.requestPermission(
                                    Permission.LOCATION
                                )
                                if (result == PermissionState.GRANTED) {
                                    it.isChecked = true
                                } else {
                                    Toast.makeText(
                                        requireContext(),
                                        getString(R.string.save_location_toast),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            } finally {
                                it.isEnabled = true
                            }
                        }
                        false
                    }
            }
            shutterSound?.isVisible = !CameraSoundsUtils.mustPlaySounds

            findPreference<ListPreference>(Look.KEY)?.setOnPreferenceChangeListener { _, value ->
                // After the choice is stored and its pop-up has closed: the screen is made anew.
                view?.post {
                    Look.apply(value as String)
                    // When the look stays the same nothing is made anew, so keep the row chosen.
                    view?.post { focusRow(Look.KEY) }
                } ?: Look.apply(value as String)
                true
            }

            // Photo capture mode
            photoCaptureMode.onPreferenceChangeListener = photoCaptureModePreferenceChangeListener
            enableZsl.isEnabled = photoCaptureMode.value == "minimize_latency"

            // Remember settings listeners
            setupRememberListeners()

            // Version (Shomer: the online update checker was removed)
            findPreference<Preference>("app_version")?.summary = BuildConfig.VERSION_NAME
        }

        private var isUpdatingRemember = false

        private fun setupRememberListeners() {
            val prefs = PreferenceManager.getDefaultSharedPreferences(requireContext())

            // Master switch: toggles all sub-switches
            rememberSettings.onPreferenceChangeListener =
                Preference.OnPreferenceChangeListener { _, newValue ->
                    if (isUpdatingRemember) return@OnPreferenceChangeListener true
                    isUpdatingRemember = true

                    val enabled = newValue as Boolean
                    rememberFormatResolutionCaptureMode.isChecked = enabled
                    rememberHdr.isChecked = enabled
                    rememberGridStabilization.isChecked = enabled

                    if (!enabled) {
                        resetAllRememberedValues(prefs)
                    }

                    isUpdatingRemember = false
                    true
                }

            // Sub-switch: format, resolution, capture mode
            rememberFormatResolutionCaptureMode.onPreferenceChangeListener =
                Preference.OnPreferenceChangeListener { _, newValue ->
                    if (isUpdatingRemember) return@OnPreferenceChangeListener true
                    val enabled = newValue as Boolean
                    if (!enabled) {
                        resetFormatResolutionCaptureMode(prefs)
                    }
                    updateMasterSwitch(rememberFormatResolutionCaptureMode, enabled)
                    true
                }

            // Sub-switch: HDR
            rememberHdr.onPreferenceChangeListener =
                Preference.OnPreferenceChangeListener { _, newValue ->
                    if (isUpdatingRemember) return@OnPreferenceChangeListener true
                    val enabled = newValue as Boolean
                    if (!enabled) {
                        prefs.edit {
                            putBoolean("use_photo_jpeg_ultra_hdr", true)
                            clearRememberedHdr()
                        }
                    }
                    updateMasterSwitch(rememberHdr, enabled)
                    true
                }

            // Sub-switch: grid and stabilization
            rememberGridStabilization.onPreferenceChangeListener =
                Preference.OnPreferenceChangeListener { _, newValue ->
                    if (isUpdatingRemember) return@OnPreferenceChangeListener true
                    val enabled = newValue as Boolean
                    if (!enabled) {
                        prefs.edit {
                            putString("last_grid_mode", "off")
                            putBoolean("video_stabilization", true)
                        }
                    }
                    updateMasterSwitch(rememberGridStabilization, enabled)
                    true
                }
        }

        private fun updateMasterSwitch(changed: SwitchPreference, nextValue: Boolean) {
            if (isUpdatingRemember) return
            isUpdatingRemember = true

            // Preference.OnPreferenceChangeListener is called before the new value is stored.
            val allSubEnabled = listOf(
                rememberFormatResolutionCaptureMode, rememberHdr, rememberGridStabilization,
            ).all { if (it === changed) nextValue else it.isChecked }
            if (rememberSettings.isChecked != allSubEnabled) {
                rememberSettings.isChecked = allSubEnabled
            }

            isUpdatingRemember = false
        }

        private fun resetAllRememberedValues(prefs: android.content.SharedPreferences) {
            prefs.edit {
                putString("last_camera_facing", "back")
                putString("last_camera_mode", "photo")
                putString("last_grid_mode", "off")
                putString("aspect_ratio", "4_3")
                putString("photo_capture_mode", "minimize_latency")
                putBoolean("enable_zsl", false)
                putBoolean("use_photo_jpeg_ultra_hdr", true)
                putBoolean("enable_raw_image_capture", false)
                putBoolean("disable_jpeg_with_raw", false)
                putBoolean("video_stabilization", true)
                clearRememberedPhotoFraming()
                clearRememberedHdr()
                remove("last_bb_filter")
            }
        }

        private fun resetFormatResolutionCaptureMode(prefs: android.content.SharedPreferences) {
            prefs.edit {
                putString("aspect_ratio", "4_3")
                putString("photo_capture_mode", "minimize_latency")
                putBoolean("enable_zsl", false)
                putBoolean("enable_raw_image_capture", false)
                putBoolean("disable_jpeg_with_raw", false)
                clearRememberedPhotoFraming()
            }
        }

        private fun android.content.SharedPreferences.Editor.clearRememberedPhotoFraming() {
            remove("last_square_mode")
            remove("last_3_2_mode")
            remove("last_photo_resolution_width")
            remove("last_photo_resolution_height")
        }

        private fun android.content.SharedPreferences.Editor.clearRememberedHdr() {
            remove("last_hdr_enabled")
            remove("last_hdr_mode")
        }
    }

    class GesturesSettingsFragment : SettingsFragment(R.xml.gestures_preferences) {
        // Preferences
        private val singleButtonsPreferenceCategory by lazy {
            findPreference<PreferenceCategory>("single_buttons")
        }

        // Input device listener
        private val inputDeviceListener = object : InputManager.InputDeviceListener {
            override fun onInputDeviceAdded(deviceId: Int) {
                recheckKeys()
            }

            override fun onInputDeviceRemoved(deviceId: Int) {
                recheckKeys()
            }

            override fun onInputDeviceChanged(deviceId: Int) {
                recheckKeys()
            }
        }

        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            super.onCreatePreferences(savedInstanceState, rootKey)

            val context = requireContext()

            for (hardwareKey in HardwareKey.entries) {
                val actionPreference = ListPreference(context, null).apply {
                    key = hardwareKey.actionSharedPreferenceKey
                    setTitle(hardwareKey.actionPreferenceTitleStringResId)
                    setDialogTitle(hardwareKey.actionPreferenceTitleStringResId)
                    when {
                        hardwareKey.supportsDefault && hardwareKey.isTwoWayKey -> {
                            setEntries(R.array.gesture_actions_entries)
                            setEntryValues(R.array.gesture_actions_values)
                        }

                        hardwareKey.supportsDefault && !hardwareKey.isTwoWayKey -> {
                            setEntries(R.array.gesture_actions_no_two_way_entries)
                            setEntryValues(R.array.gesture_actions_no_two_way_values)
                        }

                        !hardwareKey.supportsDefault && hardwareKey.isTwoWayKey -> {
                            setEntries(R.array.gesture_actions_no_default_entries)
                            setEntryValues(R.array.gesture_actions_no_default_values)
                        }

                        else -> {
                            setEntries(R.array.gesture_actions_no_default_no_two_way_entries)
                            setEntryValues(R.array.gesture_actions_no_default_no_two_way_values)
                        }
                    }
                    setDefaultValue(hardwareKey.defaultAction.toPreferenceString())
                    isIconSpaceReserved = false
                    summaryProvider = ListPreference.SimpleSummaryProvider.getInstance()
                }

                if (!hardwareKey.isTwoWayKey) {
                    singleButtonsPreferenceCategory?.addPreference(actionPreference)
                } else {
                    val invertPreference = SwitchPreference(context, null).apply {
                        key = hardwareKey.invertSharedPreferenceKey
                        setTitle(hardwareKey.invertPreferenceTitleStringResId!!)
                        setSummary(hardwareKey.invertPreferenceSummaryStringResId!!)
                        setDefaultValue(false)
                        isIconSpaceReserved = false
                    }

                    val keyCategory = PreferenceCategory(context, null).apply {
                        key = hardwareKey.sharedPreferencesKeyPrefix
                        setTitle(hardwareKey.preferenceCategoryTitleStringResId!!)
                        isIconSpaceReserved = false
                    }

                    preferenceScreen.addPreference(keyCategory)

                    keyCategory.addPreference(actionPreference)
                    keyCategory.addPreference(invertPreference)

                    actionPreference.setOnPreferenceChangeListener { _, newValue ->
                        val action = preferenceStringToGestureAction(newValue as? String)
                            ?.takeIf(hardwareKey::supportsAction)
                            ?: return@setOnPreferenceChangeListener false
                        invertPreference.isEnabled = action.isTwoWayAction
                        if (!action.isTwoWayAction) invertPreference.isChecked = false
                        true
                    }
                    val restoredAction = preferenceStringToGestureAction(actionPreference.value)
                        ?.takeIf(hardwareKey::supportsAction) ?: hardwareKey.defaultAction
                    invertPreference.isEnabled = restoredAction.isTwoWayAction
                }
            }

            recheckKeys()
        }

        override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
            super.onViewCreated(view, savedInstanceState)

            val inputManager = requireContext().getSystemService(InputManager::class.java)

            recheckKeys()

            inputManager.registerInputDeviceListener(inputDeviceListener, null)
        }

        override fun onDestroyView() {
            val inputManager = requireContext().getSystemService(InputManager::class.java)

            inputManager.unregisterInputDeviceListener(inputDeviceListener)

            super.onDestroyView()
        }

        private fun recheckKeys() {
            var singleKeysPresent = false

            for (hardwareKey in HardwareKey.entries) {
                val present = KeyCharacterMap.deviceHasKeys(
                    mutableListOf(hardwareKey.firstKeycode).apply {
                        hardwareKey.secondKeycode?.let {
                            add(it)
                        }
                    }.toIntArray()
                ).all { it }

                if (hardwareKey.isTwoWayKey) {
                    val keyCategory = findPreference<PreferenceCategory>(
                        hardwareKey.sharedPreferencesKeyPrefix
                    )

                    keyCategory?.isVisible = present
                } else {
                    val actionPreference = findPreference<ListPreference>(
                        hardwareKey.actionSharedPreferenceKey
                    )

                    actionPreference?.isVisible = present

                    singleKeysPresent = singleKeysPresent || present
                }
            }

            singleButtonsPreferenceCategory?.isVisible = singleKeysPresent
        }

        private val HardwareKey.actionSharedPreferenceKey: String
            get() = "${sharedPreferencesKeyPrefix}_action"

        private val HardwareKey.invertSharedPreferenceKey: String
            get() = "${sharedPreferencesKeyPrefix}_invert"
    }

    class ProcessingSettingsFragment : SettingsFragment(R.xml.processing_preferences)

    companion object {
        private val LOG_TAG = SettingsActivity::class.simpleName!!
    }
}
