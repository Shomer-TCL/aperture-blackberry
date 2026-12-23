package com.shomer.camera

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.preference.SwitchPreference
import com.shomer.camera.models.Preference.Companion.enumPreference
import com.shomer.camera.models.Preference.Companion.primitivePreference
import com.shomer.camera.models.CameraMode
import com.shomer.camera.ui.dialogs.LocationPermissionsDialog
import com.shomer.camera.ui.dialogs.ShomerListDialog
import com.shomer.camera.ui.views.CapturePreviewLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowLooper
import java.io.File

/**
 * Flip-phone checks for the TCL Flip 2 (240x320, D-pad + two soft keys, Android 11).
 * Also writes 240x320 pictures to SHOTS_DIR (system property shots.dir) when set.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w240dp-h320dp-mdpi")
class FlipUiTest {

    private fun activity(): Activity =
        Robolectric.buildActivity(Activity::class.java).setup().get().apply {
            setTheme(R.style.Theme_Aperture)
        }

    private fun shot(view: View, name: String) {
        val dir = System.getProperty("shots.dir") ?: return
        val w = 240
        val h = 320
        view.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        File(dir).mkdirs()
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun key(code: Int, action: Int, downTime: Long = 1L) = KeyEvent(
        downTime, downTime + if (action == KeyEvent.ACTION_UP) 1L else 0L, action, code, 0,
    )

    @Test
    fun listDialogMovesAndPicksWithDpadAndSoftKeys() {
        val a = activity()
        var picked = ""
        val dialog = ShomerListDialog(a, "Settings") {
            listOf("Timer", "Grid", "Flash", "Resolution").map { label ->
                ShomerListDialog.Item(label, value = "Off") { picked = label }
            }
        }
        dialog.show()
        ShadowLooper.idleMainLooper()
        val decor = dialog.window!!.decorView
        // Down twice, then OK: the third item is picked
        for (k in listOf(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN)) {
            decor.dispatchKeyEvent(key(k, KeyEvent.ACTION_DOWN))
            decor.dispatchKeyEvent(key(k, KeyEvent.ACTION_UP))
        }
        shot(decor, "list-dialog")
        decor.dispatchKeyEvent(key(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_DOWN))
        decor.dispatchKeyEvent(key(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_UP))
        assertEquals("Flash", picked)
        // Left soft key closes the root list
        decor.dispatchKeyEvent(key(KeyEvent.KEYCODE_SOFT_LEFT, KeyEvent.ACTION_DOWN))
        decor.dispatchKeyEvent(key(KeyEvent.KEYCODE_SOFT_LEFT, KeyEvent.ACTION_UP))
        ShadowLooper.idleMainLooper()
        assertFalse(dialog.isShowing)
    }

    @Test
    fun restoredPreferencesWithAnOldStorageTypeUseTypedDefaults() {
        val prefs = activity().getSharedPreferences("restored-camera-prefs", Context.MODE_PRIVATE)
        val remember = primitivePreference("remember", true)
        val mode = enumPreference<CameraMode, String>(
            "mode", CameraMode.PHOTO,
            mapOf(CameraMode.PHOTO to "photo", CameraMode.VIDEO to "video", CameraMode.QR to "qr"),
        )
        prefs.edit().putString("remember", "old-format").putInt("mode", 1).commit()

        assertTrue(remember.getValue(prefs))
        assertEquals(CameraMode.PHOTO, mode.getValue(prefs))
        // Reading defaults does not rewrite restored preferences.
        assertEquals("old-format", prefs.getString("remember", null))
        assertEquals(1, prefs.getInt("mode", -1))

        val editor = prefs.edit()
        remember.setValue(editor, false)
        mode.setValue(editor, CameraMode.VIDEO)
        editor.commit()
        assertFalse(remember.getValue(prefs))
        assertEquals(CameraMode.VIDEO, mode.getValue(prefs))
    }

    @Test
    fun bottomDeckShowsSoftKeyBar() {
        val a = activity()
        val root = FrameLayout(a)
        val deck = LayoutInflater.from(a).inflate(R.layout.bb_bottom_deck, root, false)
        root.addView(deck, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT, android.view.Gravity.BOTTOM))
        a.setContentView(root)
        shot(root, "bottom-deck")
        assertTrue(deck.findViewById<View>(R.id.shomerSoftLeft).isShown)
        assertTrue(deck.findViewById<View>(R.id.shomerSoftRight).isShown)
    }

    @Test
    fun capturePreviewHasSoftBarAndNoFocusStops() {
        val a = activity()
        val v = LayoutInflater.from(a).inflate(R.layout.capture_preview_layout, null) as CapturePreviewLayout
        a.setContentView(v)
        shot(v, "capture-preview")
        assertEquals(a.getString(R.string.shomer_soft_retake),
            v.findViewById<TextView>(R.id.previewSoftLeft).text.toString())
        assertEquals(a.getString(R.string.shomer_soft_use),
            v.findViewById<TextView>(R.id.previewSoftCenter).text.toString())
        // The right soft key also means Use (see CapturePreviewLayout.handleShomerKey)
        assertEquals(a.getString(R.string.shomer_soft_use),
            v.findViewById<TextView>(R.id.previewSoftRight).text.toString())
        assertFalse(v.findViewById<View>(R.id.cancelButton).isFocusable)
        assertFalse(v.findViewById<View>(R.id.confirmButton).isFocusable)
        // D-pad moves are swallowed (nothing to wander to); other keys pass through
        assertTrue(v.handleShomerKey(key(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.ACTION_DOWN)))
        assertFalse(v.handleShomerKey(key(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.ACTION_DOWN)))
    }

    @Test
    fun locationDialogFitsAndTakesSoftKeys() {
        val a = activity()
        val d = LocationPermissionsDialog(a)
        d.show()
        ShadowLooper.idleMainLooper()
        val decor = d.window!!.decorView
        shot(decor, "location-dialog")
        decor.dispatchKeyEvent(key(KeyEvent.KEYCODE_SOFT_LEFT, KeyEvent.ACTION_DOWN))
        decor.dispatchKeyEvent(key(KeyEvent.KEYCODE_SOFT_LEFT, KeyEvent.ACTION_UP))
        ShadowLooper.idleMainLooper()
        assertFalse(ShadowDialog.getLatestDialog().isShowing)
    }

    @Test
    fun rememberEverythingUsesPendingSubSwitchValue() {
        val controller = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        val activity = controller.get()
        ShadowLooper.idleMainLooper()
        val fragment = activity.supportFragmentManager.findFragmentById(R.id.settings)
            as SettingsActivity.RootSettingsFragment
        val master = fragment.findPreference<SwitchPreference>("remember_settings")!!
        val hdr = fragment.findPreference<SwitchPreference>("remember_hdr")!!
        val format = fragment.findPreference<SwitchPreference>("remember_format_resolution_capture_mode")!!
        val stabilization = fragment.findPreference<SwitchPreference>("remember_grid_stabilization")!!
        format.isChecked = true
        stabilization.isChecked = true
        hdr.isChecked = true
        master.isChecked = true

        assertTrue(hdr.callChangeListener(false))
        assertFalse(master.isChecked)
        assertTrue(format.isChecked)
        hdr.isChecked = false // Preference commits this only after the listener returns.
        assertTrue(hdr.callChangeListener(true))
        assertTrue(master.isChecked)
        controller.pause().stop().destroy()
    }

    @Test
    fun disablingRememberClearsOnlyTheExplicitlyResetSelections() {
        val controller = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        val activity = controller.get()
        ShadowLooper.idleMainLooper()
        val fragment = activity.supportFragmentManager.findFragmentById(R.id.settings)
            as SettingsActivity.RootSettingsFragment
        val prefs = androidx.preference.PreferenceManager.getDefaultSharedPreferences(activity)
        val format = fragment.findPreference<SwitchPreference>("remember_format_resolution_capture_mode")!!
        val hdr = fragment.findPreference<SwitchPreference>("remember_hdr")!!
        val master = fragment.findPreference<SwitchPreference>("remember_settings")!!
        format.isChecked = true
        hdr.isChecked = true
        master.isChecked = true
        prefs.edit()
            .putBoolean("last_square_mode", true)
            .putInt("last_photo_resolution_width", 1920)
            .putInt("last_photo_resolution_height", 1920)
            .putBoolean("last_hdr_enabled", true)
            .putString("last_hdr_mode", "HDR ON")
            .putString("last_bb_filter", "SATURATE")
            .commit()

        assertTrue(format.callChangeListener(false))
        format.isChecked = false
        assertTrue(format.callChangeListener(true))
        format.isChecked = true
        assertFalse(prefs.contains("last_square_mode"))
        assertFalse(prefs.contains("last_photo_resolution_width"))
        assertFalse(prefs.contains("last_photo_resolution_height"))
        assertTrue(prefs.contains("last_hdr_enabled"))
        assertTrue(prefs.contains("last_bb_filter"))

        assertTrue(hdr.callChangeListener(false))
        assertFalse(prefs.contains("last_hdr_enabled"))
        assertFalse(prefs.contains("last_hdr_mode"))
        assertTrue(prefs.contains("last_bb_filter")) // An aggregate change isn't Master Off.

        hdr.isChecked = false
        assertTrue(hdr.callChangeListener(true))
        hdr.isChecked = true
        assertTrue(master.isChecked)
        assertTrue(master.callChangeListener(false))
        assertFalse(prefs.contains("last_bb_filter"))
        controller.pause().stop().destroy()
    }

    @Test
    fun settingsScreenHasSoftBarAndBackOnLeftSoftKey() {
        val c = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        val a = c.get()
        ShadowLooper.idleMainLooper()
        val bar = a.findViewById<View>(R.id.settingsSoftBar)
        assertTrue(bar.isShown)
        shot(a.window.decorView, "settings")
        a.dispatchKeyEvent(key(KeyEvent.KEYCODE_SOFT_LEFT, KeyEvent.ACTION_UP))
        assertFalse(a.isFinishing)
        a.dispatchKeyEvent(key(KeyEvent.KEYCODE_SOFT_LEFT, KeyEvent.ACTION_DOWN, 10L))
        a.dispatchKeyEvent(key(KeyEvent.KEYCODE_SOFT_LEFT, KeyEvent.ACTION_UP, 20L))
        assertFalse(a.isFinishing)
        a.dispatchKeyEvent(key(KeyEvent.KEYCODE_SOFT_LEFT, KeyEvent.ACTION_UP, 10L))
        assertTrue(a.isFinishing)
    }
}
