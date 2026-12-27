/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.shomer.camera

import android.animation.ValueAnimator
import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.ActivityInfo
import com.shomer.camera.ext.sendWithBalAllowed
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.AnimatedVectorDrawable
import android.graphics.drawable.ColorDrawable
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.icu.text.DecimalFormat
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.provider.MediaStore
import android.util.Log
import android.view.GestureDetector
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.view.Gravity
import java.util.Locale
import android.util.Size
import com.shomer.camera.models.QrResult
import com.google.android.material.card.MaterialCardView
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.AspectRatio
import androidx.camera.core.CameraControl
import androidx.camera.core.ExperimentalZeroShutterLag
import androidx.camera.core.ImageCapture
import androidx.camera.core.MirrorMode
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.extensions.ExtensionMode
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.CameraController
import androidx.camera.view.PreviewView
import androidx.camera.viewfinder.core.ZoomGestureDetector
import androidx.cardview.widget.CardView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.children
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.preference.PreferenceManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import coil3.load
import coil3.request.crossfade
import coil3.request.error
import coil3.request.fallback
import coil3.size.Scale
import coil3.video.VideoFrameDecoder
import com.google.android.material.snackbar.Snackbar
import com.google.common.util.concurrent.Futures
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.shomer.camera.ext.camera2CameraControl
import com.shomer.camera.ext.flashMode
import com.shomer.camera.ext.mapToRange
import com.shomer.camera.ext.px
import com.shomer.camera.ext.scale
import com.shomer.camera.ext.setColorCorrectionAberrationMode
import com.shomer.camera.ext.setDistortionCorrectionMode
import com.shomer.camera.ext.setEdgeMode
import com.shomer.camera.ext.setFrameRate
import com.shomer.camera.ext.setHotPixelMode
import com.shomer.camera.ext.setNoiseReductionMode
import com.shomer.camera.ext.setPadding
import com.shomer.camera.ext.setShadingMode
import com.shomer.camera.ext.setVideoStabilizationMode
import com.shomer.camera.ext.slide
import com.shomer.camera.ext.slideDown
import com.shomer.camera.ext.smoothRotate
import com.shomer.camera.ext.transform
import com.shomer.camera.ext.updateBarsVisibility
import com.shomer.camera.models.AssistantIntent
import com.shomer.camera.models.CameraConfiguration
import com.shomer.camera.models.CameraFacing
import com.shomer.camera.models.CameraMode
import com.shomer.camera.models.CameraState
import com.shomer.camera.models.Event
import com.shomer.camera.models.GestureAction
import com.shomer.camera.models.GridMode
import com.shomer.camera.models.HardwareKey
import com.shomer.camera.models.MediaType
import com.shomer.camera.models.Permission
import com.shomer.camera.models.PermissionState
import com.shomer.camera.models.PhotoOutputFormat
import com.shomer.camera.models.Rotation
import com.shomer.camera.models.ThermalStatus
import com.shomer.camera.models.TimerMode
import com.shomer.camera.models.VideoDynamicRange
import com.shomer.camera.models.VideoStabilizationMode
import com.shomer.camera.ui.dialogs.LocationPermissionsDialog
import com.shomer.camera.ui.dialogs.QrBottomSheetDialog
import com.shomer.camera.ui.dialogs.ShomerListDialog
import com.shomer.camera.ui.views.CameraModeSelectorLayout
import com.shomer.camera.ui.views.CapturePreviewLayout
import com.shomer.camera.ui.views.CountDownView
import com.shomer.camera.ui.views.GridView
import com.shomer.camera.ui.views.HorizontalSlider
import com.shomer.camera.ui.views.IslandView
import com.shomer.camera.ui.views.LensSelectorLayout
import com.shomer.camera.ui.views.LevelerView
import com.shomer.camera.ui.views.PreviewBlurView
import com.shomer.camera.ui.views.VerticalSlider
import com.shomer.camera.utils.ExifUtils
import com.shomer.camera.utils.PermissionsManager
import com.shomer.camera.utils.ShortcutsUtils
import com.shomer.camera.utils.TimeUtils
import com.shomer.camera.viewmodels.CameraViewModel
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import kotlin.math.abs
import kotlin.reflect.safeCast
import androidx.camera.core.CameraState as CameraXCameraState

@androidx.annotation.OptIn(ExperimentalCamera2Interop::class, ExperimentalZeroShutterLag::class)
open class CameraActivity : AppCompatActivity(R.layout.activity_camera) {
    // View models
    private val viewModel by viewModels<CameraViewModel>()

    // Views
    private val aspectRatioButton by lazy { findViewById<Button>(R.id.aspectRatioButton) }
    private val cameraModeSelectorLayout by lazy { findViewById<CameraModeSelectorLayout>(R.id.cameraModeSelectorLayout) }
    private val capturePreviewLayout by lazy { findViewById<CapturePreviewLayout>(R.id.capturePreviewLayout) }
    private val countDownView by lazy { findViewById<CountDownView>(R.id.countDownView) }
    private val effectButton by lazy { findViewById<Button>(R.id.effectButton) }
    private val exposureLevel by lazy { findViewById<VerticalSlider>(R.id.exposureLevel) }
    private val galleryButtonCardView by lazy { findViewById<CardView>(R.id.galleryButtonCardView) }
    private val galleryButtonIconImageView by lazy { findViewById<ImageView>(R.id.galleryButtonIconImageView) }
    private val galleryButtonPreviewImageView by lazy { findViewById<ImageView>(R.id.galleryButtonPreviewImageView) }
    private val gridButton by lazy { findViewById<Button>(R.id.gridButton) }
    private val gridView by lazy { findViewById<GridView>(R.id.gridView) }
    private val islandView by lazy { findViewById<IslandView>(R.id.islandView) }
    private val lensSelectorLayout by lazy { findViewById<LensSelectorLayout>(R.id.lensSelectorLayout) }
    private val levelerView by lazy { findViewById<LevelerView>(R.id.levelerView) }
    private val mainLayout by lazy { findViewById<ConstraintLayout>(R.id.mainLayout) }
    private val micButton by lazy { findViewById<Button>(R.id.micButton) }
    private val previewBlurView by lazy { findViewById<PreviewBlurView>(R.id.previewBlurView) }
    private val secondaryBottomBarLayout by lazy { findViewById<ConstraintLayout>(R.id.secondaryBottomBarLayout) }
    private val secondaryTopBarLayout by lazy { findViewById<HorizontalScrollView>(R.id.secondaryTopBarLayout) }
    private val settingsButton by lazy { findViewById<Button>(R.id.settingsButton) }
    private val shutterButton by lazy { findViewById<ImageButton>(R.id.shutterButton) }
    private val timerButton by lazy { findViewById<Button>(R.id.timerButton) }
    private val videoFrameRateButton by lazy { findViewById<Button>(R.id.videoFrameRateButton) }
    private val videoQualityButton by lazy { findViewById<Button>(R.id.videoQualityButton) }
    private val videoRecordingStateButton by lazy { findViewById<ImageButton>(R.id.videoRecordingStateButton) }
    private val videoDynamicRangeButton by lazy { findViewById<Button>(R.id.videoDynamicRangeButton) }
    private val viewFinder by lazy { findViewById<PreviewView>(R.id.viewFinder) }
    private val viewFinderFocus by lazy { findViewById<ImageView>(R.id.viewFinderFocus) }
    private val zoomLevel by lazy { findViewById<VerticalSlider>(R.id.zoomLevel) }

    // BlackBerry UI Views
    private val bbTopBarContainer by lazy { findViewById<LinearLayout>(R.id.bbTopBarLayout) }
    private val btnBbTimer by lazy { findViewById<ImageButton>(R.id.btnBbTimer) }
    private val btnBbAspectRatio by lazy { findViewById<ImageButton>(R.id.btnBbAspectRatio) }
    private val btnBbHdr by lazy { findViewById<ImageButton>(R.id.btnBbHdr) }
    private val btnBbGrid by lazy { findViewById<ImageButton>(R.id.btnBbGrid) }
    private val btnBbSettings by lazy { findViewById<ImageButton>(R.id.btnBbSettings) }
    private val llBbSubmenu by lazy { findViewById<LinearLayout>(R.id.llBbSubmenu) }

    private val bbFilterRibbonContainer by lazy { findViewById<HorizontalScrollView>(R.id.bbFilterRibbonLayout) }
    private val bbFilterItemList by lazy { findViewById<LinearLayout>(R.id.bbFilterItemList) }
    private val bbBottomDeck by lazy { findViewById<View>(R.id.bbBottomDeckLayout) }

    private var isSquareMode: Boolean = false
    private var isHdrEnabled: Boolean = false
    private var is3_2Mode: Boolean = false
    private var currentSelectedRatio: Int = AspectRatio.RATIO_4_3

    data class ResolutionOption(
        val label: String,
        val size: Size,
        val mp: String,
        val captureSize: Size = size
    )

    private fun getAvailableResolutions(
        ratio: Int,
        isSquare: Boolean,
        is3_2: Boolean,
        allSizes: List<Size> = viewModel.currentCamera?.supportedPhotoResolutions.orEmpty(),
    ): List<ResolutionOption> {

        // Find all native 4:3 sensor resolutions (full sensor area)
        val sizes4_3 = allSizes.filter {
            val w = maxOf(it.width, it.height).toFloat()
            val h = minOf(it.width, it.height).toFloat()
            abs((w / h) - (4f / 3f)) < 0.05f
        }

        return when {
            isSquare -> {
                sizes4_3.take(4).map { capSize ->
                    val dim = minOf(capSize.width, capSize.height)
                    val sqSize = Size(dim, dim)
                    val mp = (dim.toLong() * dim.toLong()).toFloat() / 1_000_000f
                    val label = if (mp >= 10f) String.format(Locale.US, "%.0f MP", mp) else String.format(Locale.US, "%.1f MP", mp)
                    ResolutionOption(label, sqSize, "${dim}×${dim}", capSize)
                }
            }
            ratio == AspectRatio.RATIO_16_9 && !isSquare && !is3_2 -> {
                sizes4_3.take(4).map { capSize ->
                    val w = maxOf(capSize.width, capSize.height)
                    val h = (w * 9) / 16
                    val rSize = Size(w, h)
                    val mp = (w.toLong() * h.toLong()).toFloat() / 1_000_000f
                    val label = if (mp >= 10f) String.format(Locale.US, "%.0f MP", mp) else String.format(Locale.US, "%.1f MP", mp)
                    ResolutionOption(label, rSize, "${w}×${h}", capSize)
                }
            }
            is3_2 -> {
                sizes4_3.take(4).map { capSize ->
                    val w = maxOf(capSize.width, capSize.height)
                    val h = (w * 2) / 3
                    val rSize = Size(w, h)
                    val mp = (w.toLong() * h.toLong()).toFloat() / 1_000_000f
                    val label = if (mp >= 10f) String.format(Locale.US, "%.0f MP", mp) else String.format(Locale.US, "%.1f MP", mp)
                    ResolutionOption(label, rSize, "${w}×${h}", capSize)
                }
            }
            else -> {
                sizes4_3.take(4).map { capSize ->
                    val w = capSize.width
                    val h = capSize.height
                    val mp = (w.toLong() * h.toLong()).toFloat() / 1_000_000f
                    val label = if (mp >= 10f) String.format(Locale.US, "%.0f MP", mp) else String.format(Locale.US, "%.1f MP", mp)
                    ResolutionOption(label, capSize, "${w}×${h}", capSize)
                }
            }
        }
    }

    private var currentTargetResolution: Size? = null
    private var currentResolutionLabel: String? = null

    private val prefs by lazy { PreferenceManager.getDefaultSharedPreferences(this) }

    private fun rememberEnabled(key: String): Boolean = try {
        prefs.getBoolean(key, true)
    } catch (_: ClassCastException) {
        true
    }

    private fun restoreRememberedState() {
        val stored = prefs.all
        val rememberAll = stored["remember_settings"] as? Boolean ?: true
        val rememberFormat = stored["remember_format_resolution_capture_mode"] as? Boolean ?: true
        val rememberHdr = stored["remember_hdr"] as? Boolean ?: true

        if (rememberFormat) {
            isSquareMode = stored["last_square_mode"] as? Boolean ?: false
            is3_2Mode = !isSquareMode && (stored["last_3_2_mode"] as? Boolean ?: false)

            val resW = stored["last_photo_resolution_width"] as? Int ?: 0
            val resH = stored["last_photo_resolution_height"] as? Int ?: 0
            if (resW > 0 && resH > 0) {
                currentTargetResolution = Size(resW, resH)
                val mp = (resW.toLong() * resH.toLong()).toFloat() / 1_000_000f
                currentResolutionLabel = String.format(Locale.US, if (mp >= 10f) "%.0f MP" else "%.1f MP", mp)
            }
        }

        if (rememberHdr) {
            isHdrEnabled = stored["last_hdr_enabled"] as? Boolean ?: false
            val hdrMode = stored["last_hdr_mode"] as? String
            if (hdrMode != null) {
                btnBbHdr.tag = hdrMode
                btnBbHdr.setImageResource(
                    when (hdrMode) {
                        "HDR ON" -> R.drawable.ic_hdr_on_white_24dp
                        "HDR AUTO" -> R.drawable.ic_hdr_auto_white_24dp
                        else -> R.drawable.ic_hdr_off_white_24dp
                    }
                )
            }
        }

        if (rememberAll) {
            val filterName = stored["last_bb_filter"] as? String
            if (filterName != null) {
                runCatching { BbFilter.valueOf(filterName) }.getOrNull()?.let {
                    currentBbFilter = it
                    // Apply filter visual
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val effect = it.colorMatrix?.let { cm ->
                            RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(cm))
                        }
                        viewFinder.setRenderEffect(effect)
                    }
                }
            }
        }

        // Update aspect ratio button icon
        btnBbAspectRatio.setImageResource(
            when {
                isSquareMode -> R.drawable.ic_ratio_square_white_24dp
                is3_2Mode -> R.drawable.ic_ratio_3_2_white_24dp
                else -> if (currentSelectedRatio == AspectRatio.RATIO_16_9)
                    R.drawable.ic_ratio_16_9_white_24dp
                else
                    R.drawable.ic_ratio_4_3_white_24dp
            }
        )
    }

    private fun saveAspectRatioState() {
        if (rememberEnabled("remember_format_resolution_capture_mode")) {
            prefs.edit {
                putBoolean("last_square_mode", isSquareMode)
                putBoolean("last_3_2_mode", is3_2Mode)
            }
        }
    }

    private fun saveResolutionState() {
        if (rememberEnabled("remember_format_resolution_capture_mode")) {
            val size = currentTargetResolution
            prefs.edit {
                if (size == null) {
                    remove("last_photo_resolution_width")
                    remove("last_photo_resolution_height")
                } else {
                    putInt("last_photo_resolution_width", size.width)
                    putInt("last_photo_resolution_height", size.height)
                }
            }
        }
    }

    private fun saveHdrState() {
        if (rememberEnabled("remember_hdr")) {
            prefs.edit {
                putBoolean("last_hdr_enabled", isHdrEnabled)
                putString("last_hdr_mode", btnBbHdr.tag as? String)
            }
        }
    }

    private fun saveFilterState() {
        if (rememberEnabled("remember_settings")) {
            prefs.edit {
                putString("last_bb_filter", currentBbFilter.name)
            }
        }
    }


    enum class BbFilter(
        val titleRes: Int,
        val colorMatrix: ColorMatrix?,
        val drawableRes: Int,
    ) {
        NONE(R.string.bb_filter_none, null, R.drawable.lighthouse2_normal),
        SATURATE(R.string.bb_filter_saturate, ColorMatrix().apply { setSaturation(1.6f) }, R.drawable.lighthouse2_saturate),
        FRESHEN(R.string.bb_filter_freshen, ColorMatrix(floatArrayOf(
            1.15f, 0f, 0f, 0f, 15f,
            0f, 1.05f, 0f, 0f, 5f,
            0f, 0f, 0.85f, 0f, -20f,
            0f, 0f, 0f, 1f, 0f
        )), R.drawable.lighthouse2_freshen),
        FREEZE(R.string.bb_filter_freeze, ColorMatrix(floatArrayOf(
            0.85f, 0f, 0f, 0f, -10f,
            0f, 1.05f, 0f, 0f, 5f,
            0f, 0f, 1.30f, 0f, 25f,
            0f, 0f, 0f, 1f, 0f
        )), R.drawable.lighthouse2_freeze),
        SEPIA(R.string.bb_filter_sepia, ColorMatrix(floatArrayOf(
            0.393f, 0.769f, 0.189f, 0f, 0f,
            0.349f, 0.686f, 0.168f, 0f, 0f,
            0.272f, 0.534f, 0.131f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )), R.drawable.lighthouse2_sepia),
        STARK(R.string.bb_filter_stark, ColorMatrix(floatArrayOf(
            1.5f * 0.299f, 1.5f * 0.587f, 1.5f * 0.114f, 0f, -40f,
            1.5f * 0.299f, 1.5f * 0.587f, 1.5f * 0.114f, 0f, -40f,
            1.5f * 0.299f, 1.5f * 0.587f, 1.5f * 0.114f, 0f, -40f,
            0f, 0f, 0f, 1f, 0f
        )), R.drawable.lighthouse2_stark),
        AGAPANTHA(R.string.bb_filter_agapantha, ColorMatrix(floatArrayOf(
            1.1f, 0f, 0.2f, 0f, 10f,
            0f, 0.9f, 0.1f, 0f, -10f,
            0.2f, 0f, 1.3f, 0f, 25f,
            0f, 0f, 0f, 1f, 0f
        )), R.drawable.lighthouse2_agapantha),
        CLIFTON(R.string.bb_filter_clifton, ColorMatrix(floatArrayOf(
            0.9f, 0f, 0f, 0f, 20f,
            0f, 1.05f, 0f, 0f, 15f,
            0f, 0f, 1.15f, 0f, 30f,
            0f, 0f, 0f, 1f, 0f
        )), R.drawable.lighthouse2_clifton),
        BW093(R.string.bb_filter_bw093, ColorMatrix(floatArrayOf(
            0.33f, 0.33f, 0.33f, 0f, 30f,
            0.33f, 0.33f, 0.33f, 0f, 30f,
            0.33f, 0.33f, 0.33f, 0f, 30f,
            0f, 0f, 0f, 1f, 0f
        )), R.drawable.lighthouse2_bw093),
        ILFORD(R.string.bb_filter_ilford, ColorMatrix().apply { setSaturation(0f) }, R.drawable.lighthouse2_ilford),
        PORTRA160(R.string.bb_filter_portra160, ColorMatrix(floatArrayOf(
            1.2f, 0f, 0f, 0f, 10f,
            0f, 1.1f, 0f, 0f, 5f,
            0f, 0f, 0.95f, 0f, -10f,
            0f, 0f, 0f, 1f, 0f
        )), R.drawable.lighthouse2_portra160),
        ROUGE(R.string.bb_filter_rouge, ColorMatrix(floatArrayOf(
            1.35f, 0f, 0f, 0f, 20f,
            0f, 0.95f, 0f, 0f, -5f,
            0f, 0f, 0.95f, 0f, -5f,
            0f, 0f, 0f, 1f, 0f
        )), R.drawable.lighthouse2_rouge),
        VIGNETTE(R.string.bb_filter_vignette, ColorMatrix(floatArrayOf(
            0.9f, 0f, 0f, 0f, -15f,
            0f, 0.9f, 0f, 0f, -15f,
            0f, 0f, 0.9f, 0f, -15f,
            0f, 0f, 0f, 1f, 0f
        )), R.drawable.lighthouse2_vignette),
        PX70(R.string.bb_filter_px70, ColorMatrix(floatArrayOf(
            1.05f, 0f, 0.1f, 0f, 15f,
            0f, 1.1f, 0f, 0f, 10f,
            0.1f, 0f, 0.85f, 0f, -10f,
            0f, 0f, 0f, 1f, 0f
        )), R.drawable.lighthouse2_px70),
        NEGATIVE(R.string.bb_filter_negative, ColorMatrix(floatArrayOf(
            -1f, 0f, 0f, 0f, 255f,
            0f, -1f, 0f, 0f, 255f,
            0f, 0f, -1f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f
        )), R.drawable.lighthouse2_negative),
        DESATURATE(R.string.bb_filter_desaturate, ColorMatrix().apply { setSaturation(0.35f) }, R.drawable.lighthouse2_desaturate),
        GILD(R.string.bb_filter_gild, ColorMatrix(floatArrayOf(
            1.25f, 0f, 0f, 0f, 25f,
            0f, 1.15f, 0f, 0f, 15f,
            0f, 0f, 0.8f, 0f, -30f,
            0f, 0f, 0f, 1f, 0f
        )), R.drawable.lighthouse2_gild),
        INFRARED(R.string.bb_filter_infrared, ColorMatrix(floatArrayOf(
            0.2f, 0.7f, 0.1f, 0f, 20f,
            0.9f, 0.1f, 0f, 0f, -20f,
            0.9f, 0.1f, 0f, 0f, 40f,
            0f, 0f, 0f, 1f, 0f
        )), R.drawable.lighthouse2_infrared),
        PROTEA(R.string.bb_filter_protea, ColorMatrix(floatArrayOf(
            1.25f, 0f, 0.15f, 0f, 15f,
            0f, 0.95f, 0.05f, 0f, 0f,
            0.15f, 0f, 1.15f, 0f, 10f,
            0f, 0f, 0f, 1f, 0f
        )), R.drawable.lighthouse2_protea)
    }

    private var currentBbFilter: BbFilter = BbFilter.NONE

    // System services
    private val keyguardManager by lazy { getSystemService(KeyguardManager::class.java) }

    /**
     * The currently shown URI.
     */
    private var galleryButtonUri: Uri? = null
    private var galleryOpenJob: Job? = null

    /**
     * Medias captured from secure activity will be stored here
     * NOTE: Order is important, the first element is the newest one.
     */
    private val secureMediaUris = ArrayDeque<Uri>()

    // QR
    private var qrSheet: QrBottomSheetDialog? = null
    private val qrBottomSheetDialog
        get() = qrSheet ?: QrBottomSheetDialog(this).apply {
            setOnDismissListener {
                viewModel.onQrDialogDismissed()
            }
        }.also { qrSheet = it }
    private val liveQrChipContainer by lazy {
        findViewById<View>(R.id.bbLiveQrChipContainer)
    }
    private val cardQrChip by lazy { findViewById<View>(R.id.cardQrChip) }
    private val tvQrChipTitle by lazy { findViewById<TextView>(R.id.tvQrChipTitle) }
    private val tvQrChipSubtitle by lazy { findViewById<TextView>(R.id.tvQrChipSubtitle) }
    private val ivQrChipIcon by lazy { findViewById<ImageView>(R.id.ivQrChipIcon) }
    private val ivQrChipClose by lazy { findViewById<View>(R.id.ivQrChipClose) }
    private var currentLiveQrResult: QrResult? = null

    private fun actionableLiveQrResult() =
        currentLiveQrResult?.takeIf { it === viewModel.liveQrResult.value }

    private fun updateLiveQrChip(qrResult: QrResult?) {
        val chipView = liveQrChipContainer ?: run {
            Log.w(LOG_TAG, "updateLiveQrChip: liveQrChipContainer is null!")
            return
        }
        val previousQrResult = currentLiveQrResult
        currentLiveQrResult = qrResult
        updateShomerSoftKeys()
        if (previousQrResult == null && qrResult != null) chipView.animate().cancel()

        if (qrResult == null) {
            if (chipView.isVisible) {
                chipView.animate()
                    .alpha(0f)
                    .translationY(20f)
                    .setDuration(200)
                    .withEndAction { chipView.isVisible = false }
                    .start()
            }
            return
        }

        // Don't show QR chip in video mode
        if (viewModel.cameraMode.value == CameraMode.VIDEO) {
            chipView.isVisible = false
            return
        }

        val firstAction = qrResult.actions.firstOrNull()
        val rawText = qrResult.text.orEmpty().trim()

        val isUrl = rawText.startsWith("http://", ignoreCase = true) || rawText.startsWith("https://", ignoreCase = true)
        if (isUrl) {
            val displayUrl = try {
                val uri = Uri.parse(rawText)
                val host = uri.host
                if (!host.isNullOrEmpty()) {
                    val path = uri.path
                    if (!path.isNullOrEmpty() && path != "/") {
                        "$host${path.take(20)}"
                    } else {
                        host
                    }
                } else {
                    rawText
                }
            } catch (_: Exception) {
                rawText
            }
            tvQrChipTitle.text = displayUrl
            tvQrChipSubtitle.text = firstAction?.title ?: getString(R.string.qr_uri_title)
            tvQrChipSubtitle.isVisible = true
        } else {
            tvQrChipTitle.text = firstAction?.title ?: rawText
            if (!firstAction?.title.isNullOrEmpty() && rawText != firstAction?.title) {
                tvQrChipSubtitle.text = rawText
                tvQrChipSubtitle.isVisible = true
            } else {
                tvQrChipSubtitle.isVisible = false
            }
        }

        if (viewModel.cameraMode.value == CameraMode.QR) {
            tvQrChipTitle.text = rawText.ifEmpty { firstAction?.title.orEmpty() }
            tvQrChipSubtitle.text = when {
                qrResult.copyText != null || firstAction?.pendingIntent == null ->
                    getString(R.string.shomer_qr_ok_copy)

                else -> getString(R.string.shomer_qr_ok_action, firstAction.title.orEmpty())
            }
            tvQrChipSubtitle.isVisible = true
        }

        val iconDrawable = firstAction?.icon?.loadDrawable(this)
        if (iconDrawable != null) {
            ivQrChipIcon.setImageDrawable(iconDrawable)
        } else {
            ivQrChipIcon.setImageResource(R.drawable.ic_shortcut_qr)
        }

        cardQrChip.setOnClickListener {
            if (actionableLiveQrResult() !== qrResult) return@setOnClickListener
            if (firstAction?.pendingIntent != null) {
                try {
                    firstAction.pendingIntent.sendWithBalAllowed()
                } catch (_: PendingIntent.CanceledException) {
                    qrBottomSheetDialog.setQrResult(qrResult)
                }
            } else {
                qrBottomSheetDialog.setQrResult(qrResult)
            }
        }

        cardQrChip.setOnLongClickListener {
            if (actionableLiveQrResult() !== qrResult) return@setOnLongClickListener false
            qrBottomSheetDialog.setQrResult(qrResult)
            true
        }

        ivQrChipClose.setOnClickListener {
            if (actionableLiveQrResult() !== qrResult) return@setOnClickListener
            viewModel.onQrDialogDismissed()
            updateLiveQrChip(null)
        }

        if (!chipView.isVisible || previousQrResult == null) {
            if (!chipView.isVisible) {
                chipView.alpha = 0f
                chipView.translationY = 20f
            }
            chipView.isVisible = true
            chipView.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(250)
                .start()
        }
    }

    private var hasBoundCameraOnce = false
    private var cameraBindingOwner: Any? = null
    private var readyCameraConfiguration: CameraConfiguration? = null
    private var cameraOptionsObserver: Job? = null

    private var adjustedViewFinderInGesture = false
    private val gestureDetector by lazy {
        GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onScroll(
                e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float
            ): Boolean {
                if (zoomGestureDetectorIsInProgress) {
                    return false
                }
                // Vertical scroll: left half = zoom, right half = exposure (if enabled)
                if (abs(distanceY) > abs(distanceX) * 1.1f && abs(distanceY) > 2f) {
                    adjustedViewFinderInGesture = true
                    val splitEnabled = try {
                        prefs.getBoolean("split_touch_scroll", true)
                    } catch (_: ClassCastException) {
                        true // Older restored settings may have used a different storage type.
                    }
                    val halfWidth = viewFinder.width / 2f
                    val touchX = e1?.x ?: e2.x
                    val isLeftSide = !splitEnabled || touchX < halfWidth
                    val viewFinderH = viewFinder.height.toFloat().coerceAtLeast(300f)
                    val delta = distanceY / (viewFinderH * 0.7f)

                    if (isLeftSide) {
                        // Left side (or all): drag UP zooms in, drag DOWN zooms out
                        val currentLinear = viewModel.zoomState.value?.linearZoom ?: 0f
                        val newLinear = (currentLinear + delta).coerceIn(0f, 1f)
                        viewModel.cameraController.setLinearZoom(newLinear)
                        zoomLevel.progress = newLinear
                        zoomLevel.isVisible = true
                        handler.removeMessages(MSG_HIDE_ZOOM_SLIDER)
                        handler.sendMessageDelayed(handler.obtainMessage(MSG_HIDE_ZOOM_SLIDER), 2500)
                    } else {
                        // Right side: drag UP = brighter, drag DOWN = darker
                        // Match zoom sensitivity: same finger travel = same proportional change
                        val exposureRange = viewModel.currentCamera?.exposureCompensationRange
                        val totalSteps = ((exposureRange?.endInclusive ?: 12) -
                                (exposureRange?.start ?: -12)).toFloat().coerceAtLeast(8f)
                        adjustExposureByStep(delta * totalSteps)
                    }
                    return true
                }
                return false
            }

            override fun onFling(
                e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float
            ): Boolean {
                val start = e1 ?: return false
                val dx = e2.x - start.x
                val dy = e2.y - start.y
                if (adjustedViewFinderInGesture || zoomGestureDetectorIsInProgress ||
                    handler.hasMessages(MSG_ON_PINCH_TO_ZOOM) ||
                    abs(dx) <= abs(dy) || abs(velocityX) <= abs(velocityY) ||
                    abs(dx) <= 75 * resources.displayMetrics.density
                ) return false

                stepCameraMode(if (dx > 0f) -1 else 1)
                return true
            }
        })
    }
    private val zoomGestureDetector by lazy {
        ZoomGestureDetector(this) {
            when (it) {
                is ZoomGestureDetector.ZoomEvent.Begin -> {
                    adjustedViewFinderInGesture = true
                    zoomGestureDetectorIsInProgress = true
                }

                is ZoomGestureDetector.ZoomEvent.Move -> {
                    viewModel.cameraController.onPinchToZoom(it.incrementalScaleFactor)
                    zoomLevel.isVisible = true
                    handler.removeMessages(MSG_HIDE_ZOOM_SLIDER)
                    handler.sendMessageDelayed(handler.obtainMessage(MSG_HIDE_ZOOM_SLIDER), 2500)
                    handler.removeMessages(MSG_ON_PINCH_TO_ZOOM)
                    handler.sendMessageDelayed(handler.obtainMessage(MSG_ON_PINCH_TO_ZOOM), 500)
                }

                is ZoomGestureDetector.ZoomEvent.End -> {
                    zoomGestureDetectorIsInProgress = false
                }
            }
            true
        }
    }
    private var zoomGestureDetectorIsInProgress = false

    private val handler = object : Handler(Looper.getMainLooper()) {
        override fun handleMessage(msg: Message) {
            super.handleMessage(msg)
            when (msg.what) {
                MSG_HIDE_ZOOM_SLIDER -> {
                    zoomLevel.isVisible = false
                }

                MSG_HIDE_FOCUS_RING -> {
                    viewFinderFocus.isVisible = false
                }

                MSG_HIDE_EXPOSURE_SLIDER -> {
                    exposureLevel.isVisible = false
                }
            }
        }
    }

    // Permissions
    private val permissionsManager = PermissionsManager(this)

    private var locationDialog: LocationPermissionsDialog? = null
    private val locationPermissionsDialog
        get() = locationDialog ?: LocationPermissionsDialog(this).also {
            locationDialog = it
            it.onResultCallback = { result ->
                if (result) {
                    lifecycleScope.launch {
                        val permissionState = permissionsManager.requestPermission(
                            Permission.LOCATION
                        )
                        viewModel.setSaveLocation(permissionState == PermissionState.GRANTED)
                    }
                } else {
                    viewModel.setSaveLocation(false)
                }
            }
        }

    enum class ShutterAnimation(val resourceId: Int) {
        InitPhoto(R.drawable.avd_photo_capture),
        InitVideo(R.drawable.avd_mode_video_photo),

        PhotoCapture(R.drawable.avd_photo_capture),
        PhotoToVideo(R.drawable.avd_mode_photo_video),

        VideoToPhoto(R.drawable.avd_mode_video_photo),
        VideoStart(R.drawable.avd_video_start),
        VideoEnd(R.drawable.avd_video_end),
    }

    enum class VideoRecordingStateAnimation(val resourceId: Int) {
        Init(R.drawable.avd_video_recording_pause),
        ResumeToPause(R.drawable.avd_video_recording_pause),
        PauseToResume(R.drawable.avd_video_recording_resume),
    }

    private val intentActions = mapOf(
        // Intents
        MediaStore.ACTION_IMAGE_CAPTURE to {
            viewModel.initialCameraMode = CameraMode.PHOTO
            viewModel.inSingleCaptureMode.value = true
        },
        MediaStore.ACTION_IMAGE_CAPTURE_SECURE to {
            viewModel.initialCameraMode = CameraMode.PHOTO
            viewModel.inSingleCaptureMode.value = true
        },
        MediaStore.ACTION_VIDEO_CAPTURE to {
            viewModel.initialCameraMode = CameraMode.VIDEO
            viewModel.inSingleCaptureMode.value = true
        },
        MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA to {
            viewModel.initialCameraMode = CameraMode.PHOTO
        },
        MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE to {
            viewModel.initialCameraMode = CameraMode.PHOTO
        },
        MediaStore.INTENT_ACTION_VIDEO_CAMERA to {
            viewModel.initialCameraMode = CameraMode.VIDEO
        },

        // Shortcuts
        ShortcutsUtils.SHORTCUT_ID_VIDEO to {
            viewModel.initialCameraMode = CameraMode.VIDEO
            viewModel.initialCameraFacing = CameraFacing.BACK
        },
        ShortcutsUtils.SHORTCUT_ID_QR to {
            viewModel.initialCameraMode = CameraMode.QR
        },
    )
    private val assistantIntent
        get() = AssistantIntent.fromIntent(intent)
    private val launchedViaVoiceIntent
        get() = isVoiceInteractionRoot && intent.hasCategory(Intent.CATEGORY_VOICE)

    @Suppress("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Enable edge-to-edge
        enableEdgeToEdge()

        // Hide status bars for true fullscreen
        hideSystemBars()

        // Force dark navigation bar
        WindowCompat.getInsetsController(window, window.decorView)
            .isAppearanceLightNavigationBars = false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1
            && keyguardManager.isKeyguardLocked
        ) {
            setShowWhenLocked(true)

            @Suppress("SourceLockedOrientationActivity")
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }

        // Register shortcuts
        lifecycleScope.launch(Dispatchers.IO) {
            ShortcutsUtils.registerShortcuts(this@CameraActivity)
        }

        // Initialize initial camera mode
        overrideInitialCameraMode()?.let {
            viewModel.initialCameraMode = it
        }

        // Handle intent
        intent.action?.let {
            intentActions[it]?.invoke()
        }

        // Shomer: the front camera is removed; assistant "use front camera" is ignored
        viewModel.initialCameraFacing = CameraFacing.BACK

        // Setup window insets
        ViewCompat.setOnApplyWindowInsetsListener(mainLayout) { _, windowInsets ->
            val insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())

            findViewById<LinearLayout>(R.id.bbTopBar).setPadding(
                8.px,
                4.px,
                8.px,
                4.px
            )

            bbBottomDeck.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = insets.bottom
                leftMargin = insets.left
                rightMargin = insets.right
            }

            cameraModeSelectorLayout.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = insets.bottom
                leftMargin = insets.left
                rightMargin = insets.right
            }

            capturePreviewLayout.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = insets.bottom
                leftMargin = insets.left
                rightMargin = insets.right
            }

            windowInsets
        }

        restoreRememberedState()

        updateViewFinderFraming()

        // Set secondary top bar button callbacks
        aspectRatioButton.setOnClickListener { viewModel.cyclePhotoAspectRatio() }
        videoQualityButton.setOnClickListener { viewModel.cycleVideoQuality() }
        videoFrameRateButton.setOnClickListener { viewModel.cycleVideoFrameRate() }
        videoDynamicRangeButton.setOnClickListener { viewModel.cycleVideoDynamicRange() }
        effectButton.setOnClickListener { viewModel.cycleExtensionMode() }
        gridButton.setOnClickListener { viewModel.cycleGridMode() }
        timerButton.setOnClickListener { viewModel.toggleTimerMode() }
        micButton.setOnClickListener { viewModel.toggleVideoMicrophoneEnabled() }
        settingsButton.setOnClickListener { openSettings() }

        // Observe manual focus
        viewFinder.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                adjustedViewFinderInGesture = false
                zoomGestureDetectorIsInProgress = false
            }
            if (zoomGestureDetector.onTouchEvent(event) && zoomGestureDetectorIsInProgress) {
                return@setOnTouchListener true
            }
            return@setOnTouchListener gestureDetector.onTouchEvent(event)
        }
        viewFinder.setOnClickListener {
            // Reset exposure level to 0 EV
            viewModel.setExposureCompensationLevel(0.5f)

            exposureLevel.isVisible = true
            handler.removeMessages(MSG_HIDE_EXPOSURE_SLIDER)
            handler.sendMessageDelayed(handler.obtainMessage(MSG_HIDE_EXPOSURE_SLIDER), 2000)

            secondaryTopBarLayout.slideDown()
        }

        // Observe preview stream state
        viewFinder.previewStreamState.observe(this) {
            when (it) {
                PreviewView.StreamState.STREAMING -> {
                    // Show grid
                    gridView.alpha = 1f
                    gridView.previewView = viewFinder

                    // Hide preview blur
                    previewBlurView.isVisible = false
                    previewBlurView.clearSnapshot()

                    // Ensure flash/torch state is applied now that capture session is active
                    viewModel.cameraController.flashMode = viewModel.flashMode.value

                    // Re-apply the complete option set when the live session is available.
                    updateManualControls()

                    // Issue capture if requested via assistant
                    if ((launchedViaVoiceIntent || assistantIntent?.cameraOpenOnly != null)
                        && assistantIntent?.cameraOpenOnly != true
                    ) {
                        shutterButton.performClick()
                    }
                }

                else -> {}
            }
        }

        zoomLevel.topLabel = "T"
        zoomLevel.bottomLabel = "W"
        zoomLevel.showTickers = true
        zoomLevel.onProgressChangedByUser = {
            viewModel.cameraController.setLinearZoom(it)
            handler.removeMessages(MSG_HIDE_ZOOM_SLIDER)
            handler.sendMessageDelayed(handler.obtainMessage(MSG_HIDE_ZOOM_SLIDER), 2500)
        }
        zoomLevel.textFormatter = {
            val ratio = viewModel.zoomState.value?.zoomRatio ?: 1f
            "%.1f×".format(ratio)
        }

        // Set expose level callback & text formatter
        exposureLevel.topLabel = "+"
        exposureLevel.bottomLabel = "−"
        exposureLevel.showTickers = true
        exposureLevel.onProgressChangedByUser = {
            viewModel.setExposureCompensationLevel(it)

            handler.removeMessages(MSG_HIDE_EXPOSURE_SLIDER)
            handler.sendMessageDelayed(handler.obtainMessage(MSG_HIDE_EXPOSURE_SLIDER), 3000)
        }

        // Set primary bar button callbacks
        videoRecordingStateButton.setOnClickListener {
            viewModel.onVideoRecordingStateButtonPress()
        }

        shutterButton.setOnClickListener {
            // Shutter animation
            when (viewModel.cameraMode.value) {
                CameraMode.PHOTO, CameraMode.QR -> startShutterAnimation(ShutterAnimation.PhotoCapture)
                CameraMode.VIDEO -> {
                    if (countDownView.cancelCountDown()) {
                        viewModel.cameraState.value = CameraState.IDLE
                        startShutterAnimation(ShutterAnimation.VideoEnd)
                        return@setOnClickListener
                    }
                    if (viewModel.cameraState.value == CameraState.IDLE) {
                        startShutterAnimation(ShutterAnimation.VideoStart)
                    }
                }
            }

            startTimerAndRun {
                when (viewModel.cameraMode.value) {
                    CameraMode.PHOTO, CameraMode.QR -> viewModel.takePhoto(
                        Event.PhotoProcessing(
                            square = isSquareMode,
                            cropThreeByTwo = is3_2Mode,
                            aspectRatio = currentSelectedRatio,
                            targetResolution = currentTargetResolution,
                            filter = currentBbFilter.colorMatrix?.let { ColorMatrix(it) },
                        )
                    )
                    CameraMode.VIDEO -> viewModel.captureVideo()
                }
            }
        }

        galleryButtonCardView.setOnClickListener { openGallery() }

        // Set lens switching callback
        lensSelectorLayout.onCameraChangeCallback = {
            viewModel.selectCamera(it)
        }
        lensSelectorLayout.onZoomRatioChangeCallback = {
            viewModel.smoothZoom(it)
            zoomLevel.isVisible = true
            handler.removeMessages(MSG_HIDE_ZOOM_SLIDER)
            handler.sendMessageDelayed(handler.obtainMessage(MSG_HIDE_ZOOM_SLIDER), 2500)
        }
        lensSelectorLayout.onResetZoomRatioCallback = {
            viewModel.resetZoom()
            zoomLevel.isVisible = true
            handler.removeMessages(MSG_HIDE_ZOOM_SLIDER)
            handler.sendMessageDelayed(handler.obtainMessage(MSG_HIDE_ZOOM_SLIDER), 2500)
        }
        lensSelectorLayout.setOnClickListener {
            zoomLevel.isVisible = !zoomLevel.isVisible
            if (zoomLevel.isVisible) {
                handler.removeMessages(MSG_HIDE_ZOOM_SLIDER)
                handler.sendMessageDelayed(handler.obtainMessage(MSG_HIDE_ZOOM_SLIDER), 2500)
            }
        }

        // Set capture preview callbacks
        capturePreviewLayout.onPreviewFailure = {
            if (!isFinishing && !isDestroyed) applyCapturePreviewResult(false)
        }
        capturePreviewLayout.onChoiceCallback = { input ->
            when (input) {
                null -> {
                    capturePreviewLayout.isVisible = false
                }

                is InputStream,
                is Uri -> sendIntentResultAndExit(input)

                else -> throw Exception("Invalid input")
            }
        }

        // Set mode selector callback
        cameraModeSelectorLayout.onModeSelectedCallback = {
            viewModel.setCameraMode(it)
        }

        // Bind viewfinder and preview blur view
        previewBlurView.previewView = viewFinder

        // Initialize BlackBerry Camera UI
        setupBbUi()

        lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                permissionsManager.withPermissionGranted(Permission.CAMERA) {
                    loadData()
                }
            }
        }

        // Also collect location
        lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                permissionsManager.withPermissionGranted(Permission.LOCATION) {
                    viewModel.location.collect()
                }
            }
        }

        // Check for permissions
        lifecycleScope.launch {
            permissionsManager.permissionStateFlow(
                Permission.CAMERA
            ).collectLatest { permissionState ->
                if (permissionState != PermissionState.GRANTED) {
                    when (permissionsManager.requestPermission(Permission.CAMERA)) {
                        PermissionState.GRANTED -> {
                            // This is a good time to ask the user for location permissions
                            if (viewModel.saveLocation.value == null) {
                                locationPermissionsDialog.show()
                            }
                        }

                        else -> {
                            Toast.makeText(
                                this@CameraActivity,
                                R.string.app_permissions_toast,
                                Toast.LENGTH_LONG,
                            ).show()
                            finish()
                        }
                    }
                }
            }
        }

        // Initialize stuff after camera permissions are granted
        lifecycleScope.launch {
            queueSetupWithCameraPermissions()
        }
    }

    override fun onDestroy() {
        shomerMenu?.dismiss()
        shomerMenu = null

        // Detach CameraController from PreviewView
        viewFinder.controller = null

        super.onDestroy()
    }

    override fun onPause() {
        // Do not deliver a previous foreground session's pending Gallery request after resume.
        galleryOpenJob?.cancel()
        shomerShutterPress = null
        shomerSoftKeyDown = null
        cancelShomerCountdown(showToast = false)
        if (viewModel.cancelPendingVideoStart()) {
            startShutterAnimation(ShutterAnimation.VideoEnd)
        }
        capturePreviewLayout.pausePreview()
        // Explicit format/HDR/filter actions already save their own changes. Do not
        // write retained UI values back after Settings has cleared remembered choices.
        super.onPause()
    }

    override fun onStop() {
        cameraBindingOwner = null
        readyCameraConfiguration = null
        cameraOptionsObserver?.cancel()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        capturePreviewLayout.resumePreview()
        hideSystemBars()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemBars()
        } else {
            shomerShutterPress = null
            shomerSoftKeyDown = null
        }
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.statusBars())
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?) = when (capturePreviewLayout.isVisible) {
        true -> super.onKeyDown(keyCode, event)
        false -> handleHardwareKeyDown(keyCode, event) ?: super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?) = when (capturePreviewLayout.isVisible) {
        true -> super.onKeyUp(keyCode, event)
        false -> handleHardwareKeyUp(keyCode, event) ?: super.onKeyUp(keyCode, event)
    }

    /**
     * This is a method that can be overridden to set the initial camera mode and facing.
     * It's gonna have priority over shared preferences and intents.
     */
    protected open fun overrideInitialCameraMode(): CameraMode? = null

    private fun CoroutineScope.loadData() {
        launch {
            viewModel.event.collect { event ->
                when (event) {
                    is Event.NoCamera -> noCamera()

                    is Event.PhotoCaptureStatus -> when (event) {
                        is Event.PhotoCaptureStatus.CaptureStarted -> {
                            viewFinder.foreground = ColorDrawable(Color.BLACK)
                            ValueAnimator.ofInt(0, 255, 0).apply {
                                addUpdateListener { anim ->
                                    viewFinder.foreground.alpha = anim.animatedValue as Int
                                }
                            }.start()
                        }

                        is Event.PhotoCaptureStatus.ImageSaved -> {
                            val savedUri = event.output.savedUri
                            // The post-processor encodes plain JPEG; preserve RAW and Ultra HDR.
                            val canProcessAsJpeg = event.imageOutputFormat == ImageCapture.OUTPUT_FORMAT_JPEG ||
                                event.imageOutputFormat == ImageCapture.OUTPUT_FORMAT_RAW_JPEG
                            if (savedUri != null && canProcessAsJpeg && event.processing.required) {
                                processSavedPhoto(savedUri, event.processing)
                            }
                            if (!viewModel.inSingleCaptureMode.value) {
                                onCapturedMedia(savedUri)
                            } else {
                                savedUri?.let {
                                    openCapturePreview(it, MediaType.PHOTO)
                                }
                                event.photoOutputStream?.use {
                                    openCapturePreview(
                                        ByteArrayInputStream(
                                            event.photoOutputStream.toByteArray()
                                        )
                                    )
                                }
                            }
                        }

                        Event.PhotoCaptureStatus.Error -> {
                            if (!isFinishing && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                                Toast.makeText(this@CameraActivity, R.string.photo_capture_failed,
                                    Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
            }
        }

        launch {
            viewModel.cameraConfiguration.collectLatest { cameraConfiguration ->
                // STARTED collection can replay during an in-flight capture or recording.
                // Keep the current binding until it is safe to apply the latest configuration.
                viewModel.cameraState.first { it == CameraState.IDLE }
                bindCameraUseCases(cameraConfiguration)
            }
        }

        launch {
            viewModel.cameraMode.collectLatest { cameraMode ->
                // Hide secondary top bar
                secondaryTopBarLayout.isVisible = false

                // Update secondary top bar buttons
                aspectRatioButton.isVisible = cameraMode != CameraMode.VIDEO
                videoQualityButton.isVisible = cameraMode == CameraMode.VIDEO
                videoFrameRateButton.isVisible = cameraMode == CameraMode.VIDEO
                videoDynamicRangeButton.isVisible = cameraMode == CameraMode.VIDEO
                micButton.isVisible = cameraMode == CameraMode.VIDEO

                // Shomer: no shutter in QR mode, OK acts on the code instead
                shutterButton.isInvisible = cameraMode == CameraMode.QR
                updateShomerSoftKeys()

                // Update camera mode selector
                cameraModeSelectorLayout.setCurrentCameraMode(cameraMode)

                // Update BlackBerry UI
                btnBbHdr.isVisible = cameraMode == CameraMode.PHOTO
                updateLiveQrChip(viewModel.liveQrResult.value)
            }
        }

        launch {
            viewModel.cameraModeTransition.collectLatest { (oldCameraMode, newCameraMode) ->
                when (oldCameraMode) {
                    CameraMode.PHOTO -> when (newCameraMode) {
                        CameraMode.VIDEO -> startShutterAnimation(ShutterAnimation.PhotoToVideo)
                        else -> startShutterAnimation(ShutterAnimation.InitPhoto)
                    }

                    CameraMode.VIDEO -> when (newCameraMode) {
                        CameraMode.PHOTO -> startShutterAnimation(ShutterAnimation.VideoToPhoto)
                        else -> startShutterAnimation(ShutterAnimation.InitVideo)
                    }

                    CameraMode.QR, null -> when (newCameraMode) {
                        CameraMode.PHOTO -> startShutterAnimation(ShutterAnimation.InitPhoto)

                        CameraMode.VIDEO -> startShutterAnimation(ShutterAnimation.InitVideo)

                        CameraMode.QR -> {}
                    }
                }
            }
        }

        launch {
            viewModel.lenses.collectLatest { (activeCamera, availableCameras) ->
                // Update lens selector
                activeCamera?.let {
                    lensSelectorLayout.setCamera(
                        it,
                        availableCameras,
                    )
                    updateOverlaysVisibility()
                }
            }
        }

        launch {
            viewModel.cameraXCameraState.collect { cameraXCameraState ->
                cameraXCameraState.error?.let {
                    // Log the error
                    Log.e(
                        LOG_TAG,
                        "Error: code: ${it.code}, type: ${it.type}",
                        it.cause
                    )

                    val showToast = { stringId: Int ->
                        Toast.makeText(
                            this@CameraActivity,
                            stringId,
                            Toast.LENGTH_SHORT
                        ).show()
                    }

                    when (it.code) {
                        CameraXCameraState.ERROR_MAX_CAMERAS_IN_USE -> {
                            // No way to fix it without user action, bail out
                            showToast(R.string.error_max_cameras_in_use)
                            finish()
                        }

                        CameraXCameraState.ERROR_CAMERA_IN_USE -> {
                            // No way to fix it without user action, bail out
                            showToast(R.string.error_camera_in_use)
                            finish()
                        }

                        CameraXCameraState.ERROR_OTHER_RECOVERABLE_ERROR -> {
                            // Warn the user and don't do anything
                            showToast(R.string.error_other_recoverable_error)
                        }

                        CameraXCameraState.ERROR_STREAM_CONFIG -> {
                            // CameraX use case misconfiguration, no way to recover
                            showToast(R.string.error_stream_config)
                            finish()
                        }

                        CameraXCameraState.ERROR_CAMERA_DISABLED -> {
                            // No way to fix it without user action, bail out
                            showToast(R.string.error_camera_disabled)
                            finish()
                        }

                        CameraXCameraState.ERROR_CAMERA_FATAL_ERROR -> {
                            // No way to fix it without user action, bail out
                            showToast(R.string.error_camera_fatal_error)
                            finish()
                        }

                        CameraXCameraState.ERROR_DO_NOT_DISTURB_MODE_ENABLED -> {
                            // No way to fix it without user action, bail out
                            showToast(R.string.error_do_not_disturb_mode_enabled)
                            finish()
                        }

                        else -> {
                            // We know anything about it, just check if it's recoverable or
                            // critical
                            when (it.type) {
                                CameraXCameraState.ErrorType.RECOVERABLE -> {
                                    showToast(R.string.error_unknown_recoverable)
                                }

                                CameraXCameraState.ErrorType.CRITICAL -> {
                                    showToast(R.string.error_unknown_critical)
                                    finish()
                                }

                                null -> {
                                    // Do nothing
                                }
                            }
                        }
                    }
                }
            }
        }

        launch {
            viewModel.inSingleCaptureMode.collectLatest { inSingleCaptureMode ->
                // Update primary bar buttons
                // Shomer: gallery thumbnail stays hidden (touch only)

                // Update camera mode selector
                cameraModeSelectorLayout.setInSingleCaptureMode(inSingleCaptureMode)
                updateShomerSoftKeys()
            }
        }

        launch {
            viewModel.cameraState.collectLatest { cameraState ->
                // Update secondary bar buttons
                timerButton.isEnabled = cameraState == CameraState.IDLE
                aspectRatioButton.isEnabled = cameraState == CameraState.IDLE
                effectButton.isEnabled = cameraState == CameraState.IDLE
                settingsButton.isEnabled = cameraState == CameraState.IDLE

                lensSelectorLayout.setCameraState(cameraState)
                updateOverlaysVisibility()

                // Update primary bar buttons
                galleryButtonCardView.isEnabled = cameraState == CameraState.IDLE
                // Shutter button must stay enabled
                // Shomer: pause/resume button stays hidden (touch only)
                shomerRecordingTime.isVisible = cameraState.isRecordingVideo
                updateShomerSoftKeys()

                // Update camera mode selector
                cameraModeSelectorLayout.setCameraState(cameraState)
            }
        }

        launch {
            viewModel.screenRotation.collectLatest { screenRotation ->
                val compensationValue = screenRotation.compensationValue.toFloat()

                // Rotate sliders
                exposureLevel.screenRotation = screenRotation
                zoomLevel.screenRotation = screenRotation

                // Rotate info chip
                islandView.setScreenRotation(screenRotation)

                // Rotate secondary top bar buttons
                ConstraintLayout::class.safeCast(
                    secondaryTopBarLayout.getChildAt(0)
                )?.let { layout ->
                    for (child in layout.children) {
                        Button::class.safeCast(child)?.let {
                            it.smoothRotate(compensationValue)
                            ValueAnimator.ofFloat(
                                (it.layoutParams as ConstraintLayout.LayoutParams).verticalBias,
                                when (screenRotation) {
                                    Rotation.ROTATION_0 -> 0.0f
                                    Rotation.ROTATION_180 -> 1.0f
                                    Rotation.ROTATION_90,
                                    Rotation.ROTATION_270 -> 0.5f
                                }
                            ).apply {
                                addUpdateListener { anim ->
                                    it.updateLayoutParams<ConstraintLayout.LayoutParams> {
                                        verticalBias = anim.animatedValue as Float
                                    }
                                }
                            }.start()
                        }
                    }
                }

                // Rotate secondary bottom bar buttons
                lensSelectorLayout.setScreenRotation(screenRotation)

                // Rotate primary bar buttons
                galleryButtonCardView.smoothRotate(compensationValue)
                shutterButton.smoothRotate(compensationValue)

                // Rotate capture preview
                capturePreviewLayout.setScreenRotation(screenRotation)

                // Rotate count down view
                countDownView.setScreenRotation(screenRotation)
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            launch {
                viewModel.capturedMedia.collectLatest { capturedMedia ->
                    updateGalleryButton(capturedMedia.firstOrNull(), false)
                }
            }
        }

        launch {
            viewModel.gridMode.collectLatest { gridMode ->
                gridView.mode = gridMode

                btnBbGrid.setImageResource(
                    when (gridMode) {
                        GridMode.OFF -> R.drawable.ic_grid_3x3_off
                        GridMode.ON_3 -> R.drawable.ic_grid_3x3
                        GridMode.ON_4 -> R.drawable.ic_grid_4x4
                        GridMode.ON_GOLDEN_RATIO -> R.drawable.ic_grid_goldenratio
                    }
                )

                // Update secondary bar buttons
                gridButton.setCompoundDrawablesWithIntrinsicBounds(
                    0,
                    when (gridMode) {
                        GridMode.OFF -> R.drawable.ic_grid_3x3_off
                        GridMode.ON_3 -> R.drawable.ic_grid_3x3
                        GridMode.ON_4 -> R.drawable.ic_grid_4x4
                        GridMode.ON_GOLDEN_RATIO -> R.drawable.ic_grid_goldenratio
                    },
                    0,
                    0
                )
                gridButton.setText(
                    when (gridMode) {
                        GridMode.OFF -> R.string.grid_off
                        GridMode.ON_3 -> R.string.grid_on_3
                        GridMode.ON_4 -> R.string.grid_on_4
                        GridMode.ON_GOLDEN_RATIO -> R.string.grid_on_goldenratio
                    }
                )
            }
        }

        launch {
            viewModel.timerMode.collectLatest { timerMode ->
                // Update secondary bar buttons
                timerButton.setCompoundDrawablesWithIntrinsicBounds(
                    0,
                    when (timerMode) {
                        TimerMode.OFF -> R.drawable.ic_timer_off
                        TimerMode.ON_3S -> R.drawable.ic_timer_3_alt_1
                        TimerMode.ON_10S -> R.drawable.ic_timer_10_alt_1
                    },
                    0,
                    0
                )
                timerButton.setText(
                    when (timerMode) {
                        TimerMode.OFF -> R.string.timer_off
                        TimerMode.ON_3S -> R.string.timer_3
                        TimerMode.ON_10S -> R.string.timer_10
                    }
                )

                // Update BlackBerry Top Bar Timer button
                btnBbTimer.setImageResource(
                    when (timerMode) {
                        TimerMode.OFF -> R.drawable.ic_timer_off_white_24dp
                        TimerMode.ON_3S -> R.drawable.ic_timer_3_white_24dp
                        TimerMode.ON_10S -> R.drawable.ic_timer_10_white_24dp
                    }
                )
            }
        }

        launch {
            viewModel.levelerEnabled.collectLatest { levelerEnabled ->
                levelerView.isVisible = levelerEnabled
            }
        }

        launch {
            viewModel.fullScreenBrightness.collectLatest { fullScreenBrightness ->
                window.attributes = window.attributes.apply {
                    screenBrightness = when (fullScreenBrightness) {
                        true -> WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL
                        false -> WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                    }
                }
            }
        }

        launch {
            viewModel.thermalStatus.collectLatest { thermalStatus ->
                val showSnackBar = { stringId: Int ->
                    Snackbar.make(
                        secondaryBottomBarLayout,
                        stringId,
                        Snackbar.LENGTH_LONG
                    )
                        .setAnchorView(secondaryBottomBarLayout)
                        .show()
                }

                when (thermalStatus) {
                    ThermalStatus.NONE,
                    ThermalStatus.LIGHT -> Unit

                    ThermalStatus.MODERATE -> {
                        showSnackBar(R.string.thermal_status_moderate)
                    }

                    ThermalStatus.SEVERE -> {
                        showSnackBar(R.string.thermal_status_severe)
                    }

                    ThermalStatus.CRITICAL -> {
                        showSnackBar(R.string.thermal_status_critical)
                    }

                    ThermalStatus.EMERGENCY -> {
                        showSnackBar(R.string.thermal_status_emergency)
                        finish()
                    }

                    ThermalStatus.SHUTDOWN -> {
                        showSnackBar(R.string.thermal_status_shutdown)
                        finish()
                    }
                }
            }
        }

        launch {
            viewModel.zoomState.collectLatest { zoomState ->
                zoomState?.takeIf { it.minZoomRatio != it.maxZoomRatio }?.let {
                    zoomLevel.progress = it.linearZoom
                    if (zoomLevel.isVisible) {
                        handler.removeMessages(MSG_HIDE_ZOOM_SLIDER)
                        handler.sendMessageDelayed(handler.obtainMessage(MSG_HIDE_ZOOM_SLIDER), 2500)
                    }
                    lensSelectorLayout.onZoomRatioChanged(it.zoomRatio)
                }
            }
        }

        launch {
            viewModel.tapToFocusInfoState.collectLatest { tapToFocusInfoState ->
                when (tapToFocusInfoState.focusState) {
                    CameraController.TAP_TO_FOCUS_STARTED -> {
                        viewFinderFocus.x =
                            tapToFocusInfoState.tapPoint!!.x - (viewFinderFocus.width / 2)
                        viewFinderFocus.y =
                            tapToFocusInfoState.tapPoint!!.y - (viewFinderFocus.height / 2)
                        viewFinderFocus.isVisible = true
                        handler.removeMessages(MSG_HIDE_FOCUS_RING)
                        ValueAnimator.ofInt(0.px, 8.px).apply {
                            addUpdateListener { anim ->
                                viewFinderFocus.setPadding(anim.animatedValue as Int)
                            }
                        }.start()
                    }

                    else -> {
                        handler.removeMessages(MSG_HIDE_FOCUS_RING)
                        ValueAnimator.ofInt(8.px, 0.px).apply {
                            addUpdateListener { anim ->
                                viewFinderFocus.setPadding(anim.animatedValue as Int)
                            }
                        }.start()

                        handler.sendMessageDelayed(handler.obtainMessage(MSG_HIDE_FOCUS_RING), 500)
                    }
                }
            }
        }

        launch {
            viewModel.exposureCompensationRangeToLevel.collectLatest { (range, level) ->
                exposureLevel.steps = range.endInclusive - range.start
                exposureLevel.progress = level
                exposureLevel.textFormatter = {
                    val ev = Int.mapToRange(range, it)
                    when (ev == 0) {
                        true -> "0"
                        false -> EXPOSURE_LEVEL_FORMATTER.format(ev).toString()
                    }
                }
            }
        }

        launch {
            viewModel.isShutterButtonEnabled.collectLatest { isShutterButtonEnabled ->
                shutterButton.isEnabled = isShutterButtonEnabled
            }
        }

        launch {
            viewModel.photoAspectRatio.collectLatest { photoAspectRatio ->
                // Update secondary bar buttons
                aspectRatioButton.setText(
                    when (photoAspectRatio) {
                        AspectRatio.RATIO_4_3 -> R.string.aspect_ratio_4_3
                        AspectRatio.RATIO_16_9 -> R.string.aspect_ratio_16_9
                        else -> throw Exception("Unknown aspect ratio $photoAspectRatio")
                    }
                )

                if (!isSquareMode && !is3_2Mode) {
                    currentSelectedRatio = photoAspectRatio
                    updateViewFinderFraming()
                }

                // Update BlackBerry Top Bar Aspect Ratio button
                btnBbAspectRatio.setImageResource(
                    when {
                        isSquareMode -> R.drawable.ic_ratio_square_white_24dp
                        is3_2Mode -> R.drawable.ic_ratio_3_2_white_24dp
                        photoAspectRatio == AspectRatio.RATIO_16_9 -> R.drawable.ic_ratio_16_9_white_24dp
                        else -> R.drawable.ic_ratio_4_3_white_24dp
                    }
                )
            }
        }

        launch {
            viewModel.photoEffect.collectLatest { photoEffect ->
                // Update secondary bar buttons
                effectButton.setCompoundDrawablesWithIntrinsicBounds(
                    0,
                    when (photoEffect) {
                        ExtensionMode.NONE -> R.drawable.ic_blur_off
                        ExtensionMode.BOKEH -> R.drawable.ic_effect_bokeh
                        ExtensionMode.HDR -> R.drawable.ic_hdr_on
                        ExtensionMode.NIGHT -> R.drawable.ic_clear_night
                        ExtensionMode.FACE_RETOUCH -> R.drawable.ic_face_retouching_natural
                        ExtensionMode.AUTO -> R.drawable.ic_hdr_auto
                        else -> R.drawable.ic_blur_off
                    },
                    0,
                    0
                )
                effectButton.setText(
                    when (photoEffect) {
                        ExtensionMode.NONE -> R.string.effect_none
                        ExtensionMode.BOKEH -> R.string.effect_bokeh
                        ExtensionMode.HDR -> R.string.effect_hdr
                        ExtensionMode.NIGHT -> R.string.effect_night
                        ExtensionMode.FACE_RETOUCH -> R.string.effect_face_retouch
                        ExtensionMode.AUTO -> R.string.effect_auto
                        else -> R.string.effect_none
                    }
                )

                updateHdrIndicator(viewModel.currentCameraConfiguration as? CameraConfiguration.Photo)
            }
        }

        launch {
            viewModel.isPhotoEffectButtonVisible.collectLatest { isPhotoEffectButtonVisible ->
                effectButton.isVisible = isPhotoEffectButtonVisible
            }
        }

        launch {
            viewModel.videoQuality.collectLatest { videoQuality ->
                // Update secondary bar buttons
                videoQualityButton.setCompoundDrawablesWithIntrinsicBounds(
                    0,
                    when (videoQuality) {
                        Quality.SD -> R.drawable.ic_sd
                        Quality.HD -> R.drawable.ic_hd
                        Quality.FHD -> R.drawable.ic_full_hd
                        Quality.UHD -> R.drawable.ic_4k
                        else -> throw Exception("Unknown video quality $videoQuality")
                    },
                    0,
                    0
                )
                videoQualityButton.setText(
                    when (videoQuality) {
                        Quality.SD -> R.string.video_quality_sd
                        Quality.HD -> R.string.video_quality_hd
                        Quality.FHD -> R.string.video_quality_fhd
                        Quality.UHD -> R.string.video_quality_uhd
                        else -> throw Exception("Unknown video quality $videoQuality")
                    }
                )
            }
        }

        launch {
            viewModel.isVideoQualityButtonEnabled.collectLatest { isVideoQualityButtonEnabled ->
                videoQualityButton.isEnabled = isVideoQualityButtonEnabled
            }
        }

        launch {
            viewModel.videoFrameRate.collectLatest { videoFrameRate ->
                // Update secondary bar buttons
                videoFrameRateButton.text = videoFrameRate?.let {
                    resources.getString(R.string.video_framerate_value, it.value)
                } ?: resources.getString(R.string.video_framerate_auto)
            }
        }

        launch {
            viewModel.isVideoFrameRateButtonEnabled.collectLatest { isVideoFrameRateButtonEnabled ->
                videoFrameRateButton.isEnabled = isVideoFrameRateButtonEnabled
            }
        }

        launch {
            viewModel.videoDynamicRange.collectLatest { videoDynamicRange ->
                // Update secondary bar buttons
                videoDynamicRangeButton.setCompoundDrawablesWithIntrinsicBounds(
                    0,
                    when (videoDynamicRange) {
                        VideoDynamicRange.SDR -> R.drawable.ic_hdr_off
                        VideoDynamicRange.HLG_10_BIT -> R.drawable.ic_hdr_on
                        VideoDynamicRange.HDR10_10_BIT -> R.drawable.ic_hdr_on
                        VideoDynamicRange.HDR10_PLUS_10_BIT -> R.drawable.ic_hdr_on
                        VideoDynamicRange.DOLBY_VISION_10_BIT -> R.drawable.ic_dolby
                        VideoDynamicRange.DOLBY_VISION_8_BIT -> R.drawable.ic_dolby
                    },
                    0,
                    0,
                )
                videoDynamicRangeButton.setText(
                    when (videoDynamicRange) {
                        VideoDynamicRange.SDR -> R.string.video_dynamic_range_sdr
                        VideoDynamicRange.HLG_10_BIT -> R.string.video_dynamic_range_hlg_10_bit
                        VideoDynamicRange.HDR10_10_BIT -> R.string.video_dynamic_range_hdr10_10_bit
                        VideoDynamicRange.HDR10_PLUS_10_BIT -> R.string.video_dynamic_range_hdr10_plus_10_bit
                        VideoDynamicRange.DOLBY_VISION_10_BIT -> R.string.video_dynamic_range_dolby_vision_10_bit
                        VideoDynamicRange.DOLBY_VISION_8_BIT -> R.string.video_dynamic_range_dolby_vision_8_bit
                    }
                )
            }
        }

        launch {
            viewModel.isVideoDynamicRangeButtonEnabled.collectLatest { isVideoDynamicRangeButtonEnabled ->
                videoDynamicRangeButton.isEnabled = isVideoDynamicRangeButtonEnabled
            }
        }

        launch {
            viewModel.videoMicMode.collectLatest { videoMicMode ->
                micButton.setCompoundDrawablesWithIntrinsicBounds(
                    0,
                    when (videoMicMode) {
                        true -> R.drawable.ic_mic_on
                        false -> R.drawable.ic_mic_off
                    },
                    0,
                    0
                )
                micButton.setText(
                    when (videoMicMode) {
                        true -> R.string.mic_on
                        false -> R.string.mic_off
                    }
                )
            }
        }

        launch {
            viewModel.isVideoMicButtonEnabled.collectLatest { isVideoMicButtonEnabled ->
                micButton.isEnabled = isVideoMicButtonEnabled
            }
        }

        launch {
            viewModel.videoRecordingDuration.collectLatest { videoRecordingDuration ->
                cameraModeSelectorLayout.setVideoRecordingDuration(videoRecordingDuration)
                shomerRecordingTime.text =
                    "\u25CF ${TimeUtils.convertNanosToString(videoRecordingDuration)}"
            }
        }

        launch {
            viewModel.videoRecordEvent.collect { videoRecordEvent ->
                when (videoRecordEvent) {
                    is VideoRecordEvent.Start -> runOnUiThread {
                        startVideoRecordingStateAnimation(
                            VideoRecordingStateAnimation.Init
                        )
                    }

                    is VideoRecordEvent.Pause -> runOnUiThread {
                        startVideoRecordingStateAnimation(
                            VideoRecordingStateAnimation.ResumeToPause
                        )
                    }

                    is VideoRecordEvent.Resume -> runOnUiThread {
                        startVideoRecordingStateAnimation(
                            VideoRecordingStateAnimation.PauseToResume
                        )
                    }

                    is VideoRecordEvent.Status -> {
                        // Do nothing
                    }

                    is VideoRecordEvent.Finalize -> {
                        runOnUiThread {
                            startShutterAnimation(ShutterAnimation.VideoEnd)
                        }
                        if (videoRecordEvent.outputResults.outputUri != Uri.EMPTY &&
                            videoRecordEvent.error != VideoRecordEvent.Finalize.ERROR_NO_VALID_DATA
                        ) {
                            if (!viewModel.inSingleCaptureMode.value) {
                                onCapturedMedia(videoRecordEvent.outputResults.outputUri)
                            } else {
                                openCapturePreview(
                                    videoRecordEvent.outputResults.outputUri,
                                    MediaType.VIDEO,
                                )
                            }
                        }
                    }
                }
            }
        }

        launch {
            viewModel.liveQrResult.collectLatest { qrResult ->
                // Shomer: no pop-up sheet in QR mode (it would take the keys);
                // the chip shows the code and OK acts on it
                updateLiveQrChip(qrResult)
            }
        }

        launch {
            viewModel.islandItems.collectLatest { islandItems ->
                islandView.setItems(islandItems)
            }
        }
    }

    private fun updateOverlaysVisibility() {
        val isAnyPopupOpen = bbFilterRibbonContainer.isVisible ||
                llBbSubmenu.isVisible
        val isCountdown = viewModel.cameraState.value == CameraState.COUNTDOWN
        // Shomer: lens/zoom pills stay hidden (touch only); D-pad up/down zooms
        if (isAnyPopupOpen || isCountdown) {
            liveQrChipContainer?.isVisible = false
        }
    }

    private fun setupBbUi() {
        // Shomer: the touch submenus are replaced by the soft-key menu (openShomerMenu)
    }

    @androidx.camera.camera2.interop.ExperimentalCamera2Interop
    private fun updateManualControls() {
        val cameraConfiguration = readyCameraConfiguration ?: return
        val camera2Control = viewModel.cameraController.camera2CameraControl ?: return
        val camera2Options = cameraConfiguration.camera2Options
        val builder = CaptureRequestOptions.Builder()
            .setFrameRate(
                when (cameraConfiguration) {
                    is CameraConfiguration.Video -> cameraConfiguration.videoFrameRate
                    else -> null
                }
            )
            .setVideoStabilizationMode(
                when (cameraConfiguration) {
                    is CameraConfiguration.Video -> when (
                        cameraConfiguration.enableVideoStabilization
                    ) {
                        true -> VideoStabilizationMode.getMode(cameraConfiguration.camera)
                        false -> null
                    }

                    else -> null
                }.let { requested ->
                    (requested ?: VideoStabilizationMode.OFF).takeIf {
                        cameraConfiguration.camera.supportedVideoStabilizationModes.contains(it)
                    }
                }
            )
            .setEdgeMode(camera2Options.edgeMode)
            .setNoiseReductionMode(camera2Options.noiseReductionMode)
            .setShadingMode(camera2Options.shadingMode)
            .setColorCorrectionAberrationMode(camera2Options.colorCorrectionAberrationMode)
            .setDistortionCorrectionMode(camera2Options.distortionCorrectionMode)
            .setHotPixelMode(camera2Options.hotPixelMode)

        if (cameraConfiguration is CameraConfiguration.Photo) {
            // Do not pin AF_MODE here when focus is automatic: Camera2 interop options override
            // CameraX, so forcing CONTINUOUS_PICTURE turned every tap-to-focus trigger into a
            // "lock current CAF state" (afState NOT_FOCUSED_LOCKED in ~200 ms, no new scan).
            // CameraX already uses CONTINUOUS_PICTURE by default and switches to AUTO on tap.
            builder.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_AUTO)
            if (cameraConfiguration.camera.supportsManualHdr) {
                if (isHdrEnabled) {
                    builder.setCaptureRequestOption(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_USE_SCENE_MODE)
                    builder.setCaptureRequestOption(CaptureRequest.CONTROL_SCENE_MODE, CameraMetadata.CONTROL_SCENE_MODE_HDR)
                } else {
                    builder.setCaptureRequestOption(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO)
                    builder.setCaptureRequestOption(CaptureRequest.CONTROL_SCENE_MODE, CameraMetadata.CONTROL_SCENE_MODE_DISABLED)
                }
            }
        }
        updateHdrIndicator(cameraConfiguration as? CameraConfiguration.Photo)
        // Camera2 replaces the entire interop option set, so send the bound mode
        // options and photo-only user controls together.
        cameraOptionsObserver?.cancel()
        val bindingOwner = cameraBindingOwner
        val update = try {
            camera2Control.setCaptureRequestOptions(builder.build())
        } catch (e: RuntimeException) {
            Log.w(LOG_TAG, "Could not submit Camera2 options", e)
            return
        }
        cameraOptionsObserver = lifecycleScope.launch {
            try {
                // Superseding this observer must not change the lens's pending request.
                Futures.nonCancellationPropagating(update).await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: CameraControl.OperationCanceledException) {
                // CameraX can replace a pending request or close the session.
            } catch (e: Exception) {
                if (cameraBindingOwner === bindingOwner &&
                    readyCameraConfiguration === cameraConfiguration &&
                    lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                ) {
                    Log.w(LOG_TAG, "Camera2 rejected the current options", e)
                }
            }
        }
    }

    private fun updateHdrIndicator(configuration: CameraConfiguration.Photo?) {
        val manualHdr = configuration?.camera?.supportsManualHdr == true && isHdrEnabled
        btnBbHdr.setImageResource(
            when {
                manualHdr || configuration?.extensionMode == ExtensionMode.HDR -> R.drawable.ic_hdr_on_white_24dp
                configuration?.extensionMode == ExtensionMode.AUTO -> R.drawable.ic_hdr_auto_white_24dp
                else -> R.drawable.ic_hdr_off_white_24dp
            }
        )
    }

    private fun applyFilter(filter: BbFilter) {
        currentBbFilter = filter
        saveFilterState()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val effect = filter.colorMatrix?.let {
                RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(it))
            }
            viewFinder.setRenderEffect(effect)
        }
    }

    private fun processSavedPhoto(uri: Uri, processing: Event.PhotoProcessing) {
        var stagedJpeg: java.io.File? = null
        var ownedBitmap: Bitmap? = null
        fun own(bitmap: Bitmap): Bitmap {
            val previous = ownedBitmap
            ownedBitmap = bitmap
            if (previous !== bitmap) previous?.recycle()
            return bitmap
        }
        try {
            val transform = contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                ExifUtils.getTransform(pfd.fileDescriptor)
            } ?: com.shomer.camera.models.Transform.DEFAULT

            val rawBitmap = contentResolver.openInputStream(uri)?.use { inputStream ->
                BitmapFactory.decodeStream(inputStream)
            } ?: return

            // Ensure upright orientation from EXIF so faces and documents align correctly
            own(rawBitmap)
            var outputBitmap = own(rawBitmap.transform(transform))

            // CameraX prefers 4:3 but may return a different native aspect ratio.
            val cropRatio = when {
                processing.square -> 1 to 1
                processing.cropThreeByTwo -> 3 to 2
                processing.aspectRatio == AspectRatio.RATIO_16_9 -> 16 to 9
                else -> null
            }
            cropRatio?.let { (ratioLong, ratioShort) ->
                val width = outputBitmap.width
                val height = outputBitmap.height
                val sourceLong = maxOf(width, height)
                val sourceShort = minOf(width, height)
                val targetLong = minOf(sourceLong.toLong(), sourceShort.toLong() * ratioLong / ratioShort)
                    .toInt().coerceAtLeast(1)
                val targetShort = minOf(sourceShort.toLong(), sourceLong.toLong() * ratioShort / ratioLong)
                    .toInt().coerceAtLeast(1)
                val targetW = if (width >= height) targetLong else targetShort
                val targetH = if (width >= height) targetShort else targetLong
                if (targetW != width || targetH != height) {
                    val x = (width - targetW) / 2
                    val y = (height - targetH) / 2
                    outputBitmap = own(Bitmap.createBitmap(outputBitmap, x, y, targetW, targetH))
                }
            }

            // 2. Scale to requested resolution if specified
            val targetRes = processing.targetResolution
            if (targetRes != null) {
                val maxTarget = maxOf(targetRes.width, targetRes.height)
                val maxCurr = maxOf(outputBitmap.width, outputBitmap.height)
                if (maxCurr > maxTarget) {
                    val scale = maxTarget.toFloat() / maxCurr.toFloat()
                    val targetW = (outputBitmap.width * scale).toInt().coerceAtLeast(1)
                    val targetH = (outputBitmap.height * scale).toInt().coerceAtLeast(1)
                    val scaled = Bitmap.createScaledBitmap(outputBitmap, targetW, targetH, true)
                    outputBitmap = own(scaled)
                }
            }

            // 3. Apply color filter if not NONE
            val filterMatrix = processing.filter
            if (filterMatrix != null) {
                val filtered = Bitmap.createBitmap(
                    outputBitmap.width,
                    outputBitmap.height,
                    outputBitmap.config ?: Bitmap.Config.ARGB_8888
                )
                var drawn = false
                try {
                    val canvas = Canvas(filtered)
                    val paint = Paint().apply {
                        colorFilter = ColorMatrixColorFilter(filterMatrix)
                    }
                    canvas.drawBitmap(outputBitmap, 0f, 0f, paint)
                    drawn = true
                } finally {
                    if (!drawn) filtered.recycle()
                }
                outputBitmap = own(filtered)
            }

            // Encode completely before opening the original URI in truncate mode.
            val temp = java.io.File.createTempFile("processed-photo-", ".jpg", cacheDir)
            stagedJpeg = temp
            temp.outputStream().use { outputStream ->
                if (!outputBitmap.compress(Bitmap.CompressFormat.JPEG, 95, outputStream)) {
                    throw IOException("Could not encode processed photo")
                }
            }
            if (temp.length() == 0L) throw IOException("Processed photo is empty")
            temp.inputStream().use { inputStream ->
                val output = contentResolver.openOutputStream(uri, "wt")
                    ?: throw IOException("No output stream for processed photo")
                output.use { outputStream -> inputStream.copyTo(outputStream) }
            }
            try {
                contentResolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                    val exif = androidx.exifinterface.media.ExifInterface(pfd.fileDescriptor)
                    exif.setAttribute(
                        androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION,
                        androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL.toString()
                    )
                    exif.saveAttributes()
                }
            } catch (e: Exception) {
                Log.w(LOG_TAG, "Failed to update EXIF orientation attribute", e)
            }
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Failed to post-process photo", e)
        } finally {
            ownedBitmap?.recycle()
            stagedJpeg?.delete()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Framing the picture again binds the camera again, and that ends a recording: a change
        // of light and dark alone must not do it.
        if (framedFor != screenShape()) updateViewFinderFraming()
        val dark = Look.isDark(this)
        if (dark != shownDark) {
            shownDark = dark
            onLookChanged()
        }
    }

    // Shomer: the picture, and a recording, go on; only what is open over them is coloured anew.
    private var shownDark: Boolean? = null

    private fun onLookChanged() {
        shomerMenu?.recolor()
        locationDialog?.recolor()
        qrSheet?.let { old ->
            qrSheet = null
            if (!old.isShowing) return@let
            val result = old.qrResult
            old.setOnDismissListener(null)
            old.dismiss()
            result?.let { qrBottomSheetDialog.setQrResult(it) }
        }
    }

    private var framedFor: Triple<Int, Int, Int>? = null

    private fun screenShape() = resources.configuration.let {
        Triple(it.orientation, it.screenWidthDp, it.screenHeightDp)
    }

    private fun updateViewFinderFraming() {
        framedFor = screenShape()
        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val ratioStr = when {
            isSquareMode -> "1:1"
            is3_2Mode -> if (isLandscape) "3:2" else "2:3"
            currentSelectedRatio == AspectRatio.RATIO_16_9 -> if (isLandscape) "16:9" else "9:16"
            else -> if (isLandscape) "4:3" else "3:4"
        }
        val params = viewFinder.layoutParams as? ConstraintLayout.LayoutParams ?: return
        params.constrainedWidth = true
        params.constrainedHeight = true
        params.dimensionRatio = ratioStr
        viewFinder.layoutParams = params
        viewFinder.scaleType = PreviewView.ScaleType.FILL_CENTER
    }

    private suspend fun queueSetupWithCameraPermissions() {
        var initialized = false

        permissionsManager.permissionStateFlow(Permission.CAMERA).collect { permissionState ->
            if (permissionState == PermissionState.GRANTED && !initialized) {
                // Attach CameraController to PreviewView
                viewFinder.controller = viewModel.cameraController

                if (viewModel.initialCameraMode == CameraMode.VIDEO && !viewModel.isVideoRecordingAvailable()) {
                    // If an app asked for a video we have to bail out
                    if (viewModel.inSingleCaptureMode.value) {
                        Toast.makeText(
                            this@CameraActivity,
                            R.string.camcorder_unsupported_toast,
                            Toast.LENGTH_LONG,
                        ).show()
                        finish()
                        return@collect
                    }
                    // Fallback to photo mode
                    viewModel.initialCameraMode = CameraMode.PHOTO
                }

                if (!viewModel.initializeCameraConfiguration()) {
                    noCamera()
                }

                initialized = true
            }
        }
    }

    private fun startShutterAnimation(shutterAnimation: ShutterAnimation) {
        val drawable = ContextCompat.getDrawable(
            this, shutterAnimation.resourceId
        ) as AnimatedVectorDrawable

        shutterButton.setImageDrawable(drawable)

        when (shutterAnimation) {
            ShutterAnimation.InitPhoto,
            ShutterAnimation.InitVideo -> drawable.reset()
            else -> drawable.start()
        }
    }

    private fun startVideoRecordingStateAnimation(animation: VideoRecordingStateAnimation) {
        // Get appropriate drawable
        val drawable = ContextCompat.getDrawable(
            this, animation.resourceId
        ) as AnimatedVectorDrawable

        // Update current drawable
        videoRecordingStateButton.setImageDrawable(drawable)

        // Start or reset animation
        when (animation) {
            VideoRecordingStateAnimation.Init -> drawable.reset()
            else -> drawable.start()
        }
    }

    /**
     * Rebind cameraProvider use cases
     */
    private fun bindCameraUseCases(cameraConfiguration: CameraConfiguration) {
        require(viewModel.cameraState.value == CameraState.IDLE) {
            "Trying to rebind camera while camera is not in IDLE state"
        }

        val bindingOwner = Any()
        cameraBindingOwner = bindingOwner
        readyCameraConfiguration = null
        cameraOptionsObserver?.cancel()

        if (hasBoundCameraOnce) {
            // Show blurred preview
            previewBlurView.freeze()
            previewBlurView.isVisible = true

            // Unbind previous use cases
            viewModel.cameraController.unbind()
        } else {
            hasBoundCameraOnce = true
            previewBlurView.isVisible = false
        }

        // Hide grid until preview is ready
        gridView.alpha = 0f

        // If the current camera doesn't support the selected camera mode, give up
        require(cameraConfiguration.camera.supportsCameraMode(cameraConfiguration.cameraMode)) {
            "Selected camera mode (${
                cameraConfiguration.cameraMode
            }) not supported by camera ${cameraConfiguration.camera.cameraId}"
        }

        // Make sure the extension mode is supported
        require(
            cameraConfiguration.camera.supportsExtensionMode(
                cameraConfiguration.extensionMode
            )
        ) {
            "Selected extension mode (${
                cameraConfiguration.extensionMode
            }) not supported by camera ${cameraConfiguration.camera.cameraId}"
        }

        // Initialize the use case we want and set its properties
        val cameraUseCases = when (cameraConfiguration) {
            is CameraConfiguration.Photo -> {
                require(
                    cameraConfiguration.photoCaptureMode != ImageCapture.CAPTURE_MODE_ZERO_SHUTTER_LAG
                            || cameraConfiguration.camera.supportsZsl
                ) {
                    "Requested ZSL capture mode when the camera doesn't support it"
                }

                require(
                    cameraConfiguration.camera.supportedPhotoOutputFormats.contains(
                        cameraConfiguration.photoOutputFormat
                    )
                ) {
                    "Selected photo output format (${
                        cameraConfiguration.photoOutputFormat
                    } not supported by camera ${cameraConfiguration.camera.cameraId})"
                }

                viewModel.cameraController.imageCaptureMode = cameraConfiguration.photoCaptureMode

                viewModel.cameraController.imageOutputFormat = when (
                    cameraConfiguration.photoOutputFormat
                ) {
                    PhotoOutputFormat.JPEG -> ImageCapture.OUTPUT_FORMAT_JPEG
                    PhotoOutputFormat.JPEG_ULTRA_HDR -> ImageCapture.OUTPUT_FORMAT_JPEG_ULTRA_HDR
                    PhotoOutputFormat.RAW -> ImageCapture.OUTPUT_FORMAT_RAW
                    PhotoOutputFormat.RAW_JPEG -> ImageCapture.OUTPUT_FORMAT_RAW_JPEG
                }

                // Always use native 4:3 for CameraX pipeline to leverage full sensor area
                val previewResSelector = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(
                        AspectRatioStrategy(
                            AspectRatio.RATIO_4_3,
                            AspectRatioStrategy.FALLBACK_RULE_AUTO,
                        )
                    )
                    .build()
                viewModel.cameraController.previewResolutionSelector = previewResSelector

                val resBuilder = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(
                        AspectRatioStrategy(
                            AspectRatio.RATIO_4_3,
                            AspectRatioStrategy.FALLBACK_RULE_AUTO,
                        )
                    )

                // The remembered size is the cropped output, not necessarily a sensor mode.
                val targetRes = currentTargetResolution?.let { outputSize ->
                    getAvailableResolutions(
                        cameraConfiguration.photoAspectRatio,
                        isSquareMode,
                        is3_2Mode,
                        cameraConfiguration.camera.supportedPhotoResolutions,
                    ).find { it.size == outputSize }?.captureSize
                }
                if (targetRes != null) {
                    resBuilder.setResolutionStrategy(
                        ResolutionStrategy(
                            targetRes,
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                } else {
                    resBuilder.setAllowedResolutionMode(
                        if (cameraConfiguration.enableHighResolution) {
                            ResolutionSelector.PREFER_HIGHER_RESOLUTION_OVER_CAPTURE_RATE
                        } else {
                            ResolutionSelector.PREFER_CAPTURE_RATE_OVER_HIGHER_RESOLUTION
                        }
                    )
                }

                val builtResSelector = resBuilder.build()
                viewModel.cameraController.imageCaptureResolutionSelector = builtResSelector

                viewModel.qrImageAnalyzer.setDedicatedQrMode(false)
                viewModel.cameraController.setImageAnalysisAnalyzer(
                    viewModel.cameraExecutor, viewModel.qrImageAnalyzer
                )

                CameraController.IMAGE_CAPTURE or CameraController.IMAGE_ANALYSIS
            }

            is CameraConfiguration.Video -> {
                viewModel.cameraController.clearImageAnalysisAnalyzer()

                // Check whether or not the video quality is supported
                val videoQualityInfo = cameraConfiguration.camera.supportedVideoQualities[
                    cameraConfiguration.videoQuality
                ] ?: error("Video quality not supported by the camera")

                require(
                    videoQualityInfo.supportedFrameRates.contains(
                        cameraConfiguration.videoFrameRate
                    )
                ) {
                    "Video frame rate not supported with the requested video quality"
                }

                require(
                    videoQualityInfo.supportedDynamicRanges.contains(
                        cameraConfiguration.videoDynamicRange
                    )
                ) {
                    "Video dynamic range not supported with the requested video quality"
                }

                // Set the quality
                viewModel.cameraController.videoCaptureQualitySelector =
                    QualitySelector.from(cameraConfiguration.videoQuality)

                // Set the dynamic range
                viewModel.cameraController.videoCaptureDynamicRange =
                    cameraConfiguration.videoDynamicRange.dynamicRange

                // Set video mirror mode
                viewModel.cameraController.videoCaptureMirrorMode =
                    MirrorMode.MIRROR_MODE_OFF // Shomer: back camera only, never mirror

                CameraController.VIDEO_CAPTURE
            }

            is CameraConfiguration.Qr -> {
                viewModel.qrImageAnalyzer.setDedicatedQrMode(true)
                viewModel.cameraController.setImageAnalysisAnalyzer(
                    viewModel.cameraExecutor, viewModel.qrImageAnalyzer
                )

                CameraController.IMAGE_ANALYSIS or CameraController.IMAGE_CAPTURE
            }
        }

        // Get the camera selector
        val cameraSelector = viewModel.getExtensionEnabledCameraSelector(
            cameraConfiguration.camera, cameraConfiguration.extensionMode
        )

        // Bind use cases to camera
        viewModel.cameraController.cameraSelector = cameraSelector
        viewModel.cameraController.setEnabledUseCases(cameraUseCases)

        // Bind camera controller to lifecycle
        viewModel.cameraController.bindToLifecycle(this)

        // Wait for camera to be ready
        lifecycleScope.launch {
            try {
                viewModel.cameraController.initializationFuture.await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (cameraBindingOwner === bindingOwner &&
                    lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                ) {
                    Log.w(LOG_TAG, "Camera initialization failed", e)
                    noCamera(R.string.error_camera_initialization)
                }
                return@launch
            }
            // A newer binding or onStop may have invalidated this initialization wait.
            if (cameraBindingOwner !== bindingOwner ||
                !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            ) {
                return@launch
            }

            readyCameraConfiguration = cameraConfiguration
            updateManualControls()

            viewModel.cameraController.flashMode = viewModel.flashMode.value
        }

        // Restore settings that can be set on the fly
        viewModel.setVideoMicrophoneEnabled(viewModel.videoMicMode.value)

        // Reset exposure level
        viewModel.setExposureCompensationLevel(0.5f)
    }

    private fun updateGalleryButton(uri: Uri?, fromCapture: Boolean) {
        runOnUiThread {
            val keyguardLocked = keyguardManager.isKeyguardLocked

            galleryButtonIconImageView.setImageResource(
                when (keyguardLocked) {
                    true -> R.drawable.ic_lock
                    false -> R.drawable.ic_image
                }
            )

            if (keyguardLocked && !fromCapture) {
                return@runOnUiThread
            }

            galleryButtonUri = uri

            // When keyguard is unlocked, we want media from MediaStore, else we only trust the
            // ones coming from the capture
            uri?.also {
                galleryButtonPreviewImageView.load(uri) {
                    decoderFactory(VideoFrameDecoder.Factory())
                    crossfade(true)
                    scale(Scale.FILL)
                    size(75.px)
                    error(R.drawable.ic_image)
                    fallback(R.drawable.ic_image)
                    listener(
                        onCancel = {
                            galleryButtonPreviewImageView.isVisible = false
                            galleryButtonIconImageView.isVisible = true
                        },
                        onError = { _, _ ->
                            galleryButtonPreviewImageView.isVisible = false
                            galleryButtonIconImageView.isVisible = true
                        },
                        onSuccess = { _, _ ->
                            galleryButtonPreviewImageView.isVisible = true
                            galleryButtonIconImageView.isVisible = false
                        }
                    )
                }
            } ?: run {
                galleryButtonIconImageView.isVisible = true
                galleryButtonPreviewImageView.isVisible = false
            }
        }
    }

    private fun dismissKeyguardAndRun(runnable: () -> Unit) {
        if (!keyguardManager.isKeyguardLocked) {
            runnable()
            return
        }

        keyguardManager.requestDismissKeyguard(
            this,
            object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() {
                    super.onDismissSucceeded()
                    runnable()
                }
            }
        )
    }

    private fun openGallery() {
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        if (galleryOpenJob?.isCompleted == false) return

        galleryOpenJob = lifecycleScope.launch {
            // Capture callbacks and gallery state stay on the main thread. Only query an
            // immutable snapshot in the background; new captures need their own check.
            val snapshot = if (keyguardManager.isKeyguardLocked) {
                secureMediaUris.toList()
            } else {
                secureMediaUris.clear()
                emptyList()
            }
            val available = if (snapshot.isEmpty()) {
                emptyList()
            } else {
                withContext(Dispatchers.IO) {
                    val checked = mutableListOf<Uri>()
                    for (uri in snapshot) {
                        currentCoroutineContext().ensureActive()
                        when (viewModel.fileExists(uri)) {
                            true -> checked.add(uri)
                            false -> Unit
                            null -> return@withContext null
                        }
                    }
                    checked
                }
            }

            if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@launch

            if (keyguardManager.isKeyguardLocked) {
                if (available == null) {
                    // A failed provider read is not deletion; keep the allowlist for retry.
                    Toast.makeText(this@CameraActivity, R.string.shomer_gallery_check_unavailable,
                        Toast.LENGTH_SHORT).show()
                    return@launch
                }
                val unavailable = snapshot.toSet() - available.toSet()
                secureMediaUris.removeAll(unavailable)
                val reviewed = available.filter { it in secureMediaUris }
                // Only exact, still-tracked items checked for this launch can be shared.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && reviewed.isNotEmpty()) {
                    val intent = try {
                        Intent(MediaStore.ACTION_REVIEW_SECURE, reviewed.first()).apply {
                            flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                            if (reviewed.size > 1) {
                                clipData = ClipData.newUri(
                                    contentResolver, null, reviewed[1]
                                ).apply {
                                    for (i in 2 until reviewed.size) {
                                        addItem(contentResolver, ClipData.Item(reviewed[i]))
                                    }
                                }
                            }
                        }
                    } catch (_: RuntimeException) {
                        // ClipData consults the provider again for MIME metadata.
                        Toast.makeText(this@CameraActivity, R.string.shomer_gallery_check_unavailable,
                            Toast.LENGTH_SHORT).show()
                        return@launch
                    }
                    runCatching {
                        startActivity(intent)
                        return@launch
                    }
                }
            } else {
                secureMediaUris.clear()
            }

            galleryButtonUri?.also { uri ->
                // Try to open the Uri in the non secure gallery
                dismissKeyguardAndRun {
                    mutableListOf<String>().apply {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            add(MediaStore.ACTION_REVIEW)
                        }
                        add(Intent.ACTION_VIEW)
                    }.forEach {
                        val intent = Intent(it, uri).apply {
                            flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                        }
                        runCatching {
                            startActivity(intent)
                            return@dismissKeyguardAndRun
                        }
                    }
                }
            } ?: run {
                // If the Uri is null, attempt to launch non secure-gallery
                dismissKeyguardAndRun {
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        type = "image/*"
                    }
                    runCatching {
                        startActivity(intent)
                    }
                }
            }
        }
    }

    private fun openCapturePreview(uri: Uri, mediaType: MediaType) {
        runOnUiThread {
            if (isFinishing || isDestroyed) return@runOnUiThread
            shomerShutterPress = null
            shomerSoftKeyDown = null
            applyCapturePreviewResult(capturePreviewLayout.updateSource(uri, mediaType))
        }
    }

    private fun openCapturePreview(photoInputStream: InputStream) {
        runOnUiThread {
            if (isFinishing || isDestroyed) {
                runCatching { photoInputStream.close() }
                return@runOnUiThread
            }
            shomerShutterPress = null
            shomerSoftKeyDown = null
            applyCapturePreviewResult(capturePreviewLayout.updateSource(photoInputStream))
        }
    }

    private fun applyCapturePreviewResult(ready: Boolean) {
        capturePreviewLayout.isVisible = ready
        if (ready) {
            capturePreviewLayout.focusConfirm()
        } else {
            Toast.makeText(this, R.string.capture_preview_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * When the user took a photo or a video and confirmed it, its URI gets sent back to the
     * app that sent the intent and closes the camera.
     */
    private fun sendIntentResultAndExit(input: Any) {
        // The user confirmed the choice
        val outputUri = try {
            val extras = intent.extras
            if (extras?.containsKey(MediaStore.EXTRA_OUTPUT) == true) {
                val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    extras.getParcelable(MediaStore.EXTRA_OUTPUT, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    (extras.get(MediaStore.EXTRA_OUTPUT) as? Uri)
                }
                if (uri == null || uri == Uri.EMPTY) {
                    throw IllegalArgumentException("Invalid capture output URI")
                }
                uri
            } else {
                null
            }
        } catch (_: RuntimeException) {
            if (input is InputStream) runCatching { input.close() }
            setResult(RESULT_CANCELED)
            finish()
            return
        }

        if (outputUri != null) {
            fun writeCapture(source: InputStream) {
                val target = contentResolver.openOutputStream(outputUri, "wt")
                    ?: throw IOException("No output stream")
                target.use { source.copyTo(it) }
            }

            try {
                when (input) {
                    is InputStream -> writeCapture(input)

                    is Uri -> {
                        // Acquire the saved video before truncating the caller's destination.
                        val source = contentResolver.openInputStream(input)
                            ?: throw IOException("No input stream")
                        source.use {
                            // If the caller points to the saved item itself, it is already there.
                            if (input != outputUri) writeCapture(it)
                        }
                    }

                    else -> throw IllegalStateException("Input is not Uri or InputStream")
                }
                setResult(RESULT_OK)
            } catch (_: IOException) {
                Log.e(LOG_TAG, "Failed to copy capture output")
                setResult(RESULT_CANCELED)
            } catch (_: RuntimeException) {
                Log.e(LOG_TAG, "Capture output provider failed")
                setResult(RESULT_CANCELED)
            } finally {
                if (input is InputStream) runCatching { input.close() }
            }
        } else {
            try {
                val result = Intent().apply {
                    when (input) {
                        is InputStream -> {
                            // No output URI provided; return a downscaled photo inline.
                            action = "inline-data"
                            val scaledAndRotatedBitmap = input.use {
                                val transform = ExifUtils.getTransform(it)
                                // The preview supplies a rewindable stream. Sample from bounds
                                // before decoding so an inline result never needs full-size pixels.
                                it.mark(Int.MAX_VALUE)
                                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                                BitmapFactory.decodeStream(it, null, bounds)
                                it.reset()
                                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                                    throw IOException("No inline capture dimensions")
                                }
                                val sample = Integer.highestOneBit(
                                    (maxOf(bounds.outWidth, bounds.outHeight) /
                                        SINGLE_CAPTURE_INLINE_MAX_SIDE_LEN_PIXELS).coerceAtLeast(1)
                                )
                                val decoded = BitmapFactory.decodeStream(
                                    it, null, BitmapFactory.Options().apply { inSampleSize = sample }
                                ) ?: throw IOException("No inline capture bitmap")
                                var scaled = decoded
                                var result: Bitmap? = null
                                try {
                                    scaled = decoded.scale(SINGLE_CAPTURE_INLINE_MAX_SIDE_LEN_PIXELS)
                                    scaled.transform(transform).also { result = it }
                                } finally {
                                    if (decoded !== scaled && decoded !== result) decoded.recycle()
                                    if (scaled !== result) scaled.recycle()
                                }
                            }
                            putExtra("data", scaledAndRotatedBitmap)
                        }

                        is Uri -> {
                            data = input
                            flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                            putExtra(MediaStore.EXTRA_OUTPUT, input)
                        }

                        else -> throw IllegalStateException("Input is not Uri or InputStream")
                    }
                }
                setResult(RESULT_OK, result)
            } catch (_: IOException) {
                Log.e(LOG_TAG, "Failed to decode inline capture result")
                setResult(RESULT_CANCELED)
            } catch (_: RuntimeException) {
                Log.e(LOG_TAG, "Failed to prepare inline capture result")
                setResult(RESULT_CANCELED)
            }
        }

        finish()
    }

    private fun openSettings() {
        val intent = Intent(this, SettingsActivity::class.java)
        startActivity(intent)
    }

    private fun startTimerAndRun(runnable: () -> Unit) {
        // Allow forcing timer if requested by the assistant
        val timerModeSeconds =
            assistantIntent?.timerDurationSeconds ?: viewModel.timerMode.value.seconds

        if (timerModeSeconds <= 0 || !viewModel.canRestartCamera()) {
            runnable()
            return
        }

        val previousCameraState = viewModel.cameraState.value
        val countdownMode = viewModel.cameraMode.value
        viewModel.cameraState.value = CameraState.COUNTDOWN

        countDownView.onPreviewAreaChanged(Rect().apply {
            viewFinder.getGlobalVisibleRect(this)
        })
        countDownView.startCountDown(timerModeSeconds) {
            if (viewModel.cameraState.value == CameraState.COUNTDOWN) {
                viewModel.cameraState.value = previousCameraState
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                    !isFinishing && viewModel.cameraMode.value == countdownMode
                ) {
                    runnable()
                } else if (countdownMode == CameraMode.VIDEO) {
                    startShutterAnimation(ShutterAnimation.VideoEnd)
                }
            }
        }
    }

    /**
     * Show a toast warning the user that no camera is available and close the activity.
     */
    private fun noCamera(message: Int = R.string.error_no_cameras_available) {
        Toast.makeText(
            this, message, Toast.LENGTH_LONG
        ).show()
        finish()
    }

    /**
     * Method called when a new media have been successfully captured and saved.
     * Keep track of media items captured while in a secure lockscreen state so that they
     * can be passed to the gallery for viewing without unlocking the device. However, if the
     * keyguard is no longer locked, clear any existing URIs, and do not add this one.
     */
    private fun onCapturedMedia(item: Uri?) {
        updateGalleryButton(item, true)

        if (!keyguardManager.isKeyguardLocked) {
            secureMediaUris.clear()
        } else {
            item?.let {
                secureMediaUris.addFirst(it)
            }
        }
    }

    private fun adjustZoomByStep(step: Float) {
        val currentLinear = viewModel.zoomState.value?.linearZoom ?: 0f
        val newLinear = (currentLinear + step).coerceIn(0f, 1f)
        viewModel.cameraController.setLinearZoom(newLinear)
        zoomLevel.progress = newLinear
        zoomLevel.isVisible = true
        handler.removeMessages(MSG_HIDE_ZOOM_SLIDER)
        handler.sendMessageDelayed(handler.obtainMessage(MSG_HIDE_ZOOM_SLIDER), 2500)
    }

    private fun adjustExposureByStep(step: Float) {
        viewModel.adjustExposureCompensationStep(step)
        exposureLevel.progress = viewModel.currentExposureLevel
        exposureLevel.isVisible = true
        handler.removeMessages(MSG_HIDE_EXPOSURE_SLIDER)
        handler.sendMessageDelayed(handler.obtainMessage(MSG_HIDE_EXPOSURE_SLIDER), 2500)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_SCROLL) {
            val vScroll = event.getAxisValue(MotionEvent.AXIS_VSCROLL)
            if (abs(vScroll) > 0.001f) {
                val halfWidth = (window.decorView.width.takeIf { it > 0 } ?: 1080) / 2f
                val isLeftSide = event.x < halfWidth
                // Inverted vertical scroll: scroll UP (+step) = Zoom IN / Brighter, scroll DOWN (-step) = Zoom OUT / Darker
                val step = -vScroll * 0.05f
                Log.d(LOG_TAG, "dispatchGenericMotionEvent: x=${event.x}, vScroll=$vScroll, left=$isLeftSide")
                if (isLeftSide) {
                    adjustZoomByStep(step)
                } else {
                    adjustExposureByStep(-vScroll * 1.5f)
                }
                return true
            }
        }
        return super.dispatchGenericMotionEvent(event)
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        val vScroll = event.getAxisValue(MotionEvent.AXIS_VSCROLL)
        if (abs(vScroll) > 0.001f) {
            val halfWidth = (window.decorView.width.takeIf { it > 0 } ?: 1080) / 2f
            val isLeftSide = event.x < halfWidth
            // Inverted vertical scroll: scroll UP (+step) = Zoom IN / Brighter, scroll DOWN (-step) = Zoom OUT / Darker
            val step = -vScroll * 0.05f
            Log.d(LOG_TAG, "onGenericMotionEvent: x=${event.x}, vScroll=$vScroll, left=$isLeftSide")
            if (isLeftSide) {
                adjustZoomByStep(step)
            } else {
                adjustExposureByStep(-vScroll * 1.5f)
            }
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    override fun onTrackballEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_MOVE) {
            val deltaY = event.y // Inverted direction
            if (abs(deltaY) > 0.001f) {
                val halfWidth = (window.decorView.width.takeIf { it > 0 } ?: 1080) / 2f
                val isLeftSide = event.x < halfWidth
                val step = deltaY * 0.05f
                Log.d(LOG_TAG, "onTrackballEvent: x=${event.x}, y=${event.y}, left=$isLeftSide")
                if (isLeftSide) {
                    adjustZoomByStep(step)
                } else {
                    adjustExposureByStep(deltaY * 1.5f)
                }
                return true
            }
        }
        return super.onTrackballEvent(event)
    }

    /**
     * Shomer: on the camera screen the D-pad and OK keys must reach [onKeyDown]/[onKeyUp]
     * instead of moving a focus highlight between on-screen views.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            if (shomerShutterPress?.down?.keyCode != event.keyCode) shomerShutterPress = null
            if (shomerSoftKeyDown?.keyCode != event.keyCode) shomerSoftKeyDown = null
        }
        // Shomer: the "use this shot?" screen (other apps asking for a photo) is driven by
        // the soft keys and OK, not by moving focus between its two buttons.
        if (capturePreviewLayout.isVisible && capturePreviewLayout.handleShomerKey(event)) {
            return true
        }
        if (!capturePreviewLayout.isVisible && event.keyCode in SHOMER_CAMERA_KEYS) {
            return when (event.action) {
                KeyEvent.ACTION_DOWN -> onKeyDown(event.keyCode, event)
                KeyEvent.ACTION_UP -> onKeyUp(event.keyCode, event)
                else -> true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    /**
     * Shomer: step through QR | Photo | Video. Stops at both ends (no wrap).
     */
    private fun stepCameraMode(direction: Int) {
        if (viewModel.inSingleCaptureMode.value) return
        if (viewModel.cameraState.value != CameraState.IDLE) return
        val index = SHOMER_MODE_ORDER.indexOf(viewModel.cameraMode.value)
        if (index < 0) return
        val target = SHOMER_MODE_ORDER.getOrNull(index + direction) ?: return
        shomerShutterPress = null
        viewModel.setCameraMode(target)
    }

    private val shomerRecordingTime by lazy { findViewById<TextView>(R.id.shomerRecordingTime) }
    private val shomerModeStrip by lazy { findViewById<View>(R.id.shomerModeStrip) }
    private val shomerModeQr by lazy { findViewById<TextView>(R.id.shomerModeQr) }
    private val shomerModePhoto by lazy { findViewById<TextView>(R.id.shomerModePhoto) }
    private val shomerModeVideo by lazy { findViewById<TextView>(R.id.shomerModeVideo) }
    private val shomerSoftLeft by lazy { findViewById<TextView>(R.id.shomerSoftLeft) }
    private val shomerSoftCenter by lazy { findViewById<TextView>(R.id.shomerSoftCenter) }
    private val shomerSoftRight by lazy { findViewById<TextView>(R.id.shomerSoftRight) }

    // Shomer: the soft-key menu, when open
    private var shomerMenu: ShomerListDialog? = null

    private data class ShomerShutterPress(
        val down: KeyEvent,
        val mode: CameraMode,
        val qrResult: QrResult?,
    )

    private fun KeyEvent.matchesShomerRelease(up: KeyEvent) = keyCode == up.keyCode &&
        deviceId == up.deviceId && source == up.source && downTime == up.downTime

    private var shomerShutterPress: ShomerShutterPress? = null
    private var shomerSoftKeyDown: KeyEvent? = null

    /**
     * Shomer: refresh the mode strip and the soft-key hints at the bottom of the screen.
     */
    private fun updateShomerSoftKeys() {
        val cameraMode = viewModel.cameraMode.value
        val cameraState = viewModel.cameraState.value
        val singleCapture = viewModel.inSingleCaptureMode.value

        listOf(
            CameraMode.QR to shomerModeQr,
            CameraMode.PHOTO to shomerModePhoto,
            CameraMode.VIDEO to shomerModeVideo,
        ).forEach { (mode, view) ->
            val isCurrent = mode == cameraMode
            view.isVisible = isCurrent || !singleCapture
            view.setTextColor(
                when {
                    isCurrent -> Color.WHITE
                    cameraState != CameraState.IDLE -> Color.parseColor("#44FFFFFF")
                    else -> Color.parseColor("#99FFFFFF")
                }
            )
            view.setBackgroundColor(
                if (isCurrent) getColor(R.color.shomer_accent) else Color.TRANSPARENT
            )
        }

        shomerSoftLeft.setText(R.string.shomer_soft_menu)
        shomerSoftLeft.alpha = if (cameraState == CameraState.IDLE) 1f else 0.4f

        shomerSoftCenter.text = when (cameraMode) {
            CameraMode.PHOTO -> when (cameraState) {
                CameraState.COUNTDOWN -> getString(R.string.shomer_soft_cancel)
                CameraState.TAKING_PHOTO -> getString(R.string.shomer_soft_wait)
                else -> getString(R.string.shomer_soft_capture)
            }

            CameraMode.VIDEO -> when (cameraState) {
                CameraState.COUNTDOWN -> getString(R.string.shomer_soft_cancel)
                CameraState.PRE_RECORDING_VIDEO -> getString(R.string.shomer_soft_wait)
                CameraState.RECORDING_VIDEO,
                CameraState.RECORDING_VIDEO_PAUSED -> getString(R.string.shomer_soft_stop)

                else -> getString(R.string.shomer_soft_record)
            }

            CameraMode.QR -> currentLiveQrResult?.let { qrResult ->
                val hasAction = qrResult.actions.any { it.pendingIntent != null }
                if (qrResult.copyText != null || !hasAction) {
                    getString(R.string.shomer_soft_copy)
                } else {
                    getString(R.string.shomer_soft_open)
                }
            }.orEmpty()
        }

        shomerSoftRight.text = when {
            cameraMode != CameraMode.VIDEO -> ""
            cameraState == CameraState.RECORDING_VIDEO -> getString(R.string.shomer_soft_pause)
            cameraState == CameraState.RECORDING_VIDEO_PAUSED -> getString(R.string.shomer_soft_resume)
            else -> ""
        }
    }

    /**
     * Shomer: cancel a running timer countdown (Photo or Video).
     */
    private fun cancelShomerCountdown(showToast: Boolean = true): Boolean {
        if (viewModel.cameraState.value != CameraState.COUNTDOWN) return false
        countDownView.cancelCountDown()
        viewModel.cameraState.value = CameraState.IDLE
        if (viewModel.cameraMode.value == CameraMode.VIDEO) {
            startShutterAnimation(ShutterAnimation.VideoEnd)
        }
        if (showToast) {
            Toast.makeText(this, R.string.shomer_countdown_cancelled, Toast.LENGTH_SHORT).show()
        }
        return true
    }

    /**
     * Shomer: OK (or a hardware shutter key) went down.
     * Countdown: cancel it. Video: start/stop on key-down. Photo/QR act on key-up.
     */
    private fun onShomerShutterDown(event: KeyEvent?) {
        if (event == null || event.repeatCount != 0) return
        shomerShutterPress = null
        if (event.isCanceled || cancelShomerCountdown()) return

        val mode = viewModel.cameraMode.value
        if (mode == CameraMode.VIDEO) {
            if (viewModel.isShutterButtonEnabled.value) {
                shutterButton.performClick()
            }
            return
        }
        shomerShutterPress = ShomerShutterPress(
            KeyEvent(event), mode, if (mode == CameraMode.QR) actionableLiveQrResult() else null
        )
    }

    private fun onShomerShutterUp(event: KeyEvent?) {
        val press = shomerShutterPress ?: return
        if (event == null || !press.down.matchesShomerRelease(event)) return
        shomerShutterPress = null
        if (event.isCanceled || press.mode != viewModel.cameraMode.value) return
        when (viewModel.cameraMode.value) {
            CameraMode.QR -> handleQrOk(press.qrResult)
            CameraMode.PHOTO -> if (viewModel.isShutterButtonEnabled.value) {
                shutterButton.performClick()
            }

            CameraMode.VIDEO -> {}
        }
    }

    /**
     * Shomer: right soft key. Video while recording: pause / resume. Otherwise nothing.
     */
    private fun onShomerSoftRight() {
        if (viewModel.cameraMode.value != CameraMode.VIDEO) return
        when (viewModel.cameraState.value) {
            CameraState.RECORDING_VIDEO,
            CameraState.RECORDING_VIDEO_PAUSED -> viewModel.onVideoRecordingStateButtonPress()

            else -> {}
        }
    }

    private fun onOff(value: Boolean) = getString(
        if (value) R.string.shomer_value_on else R.string.shomer_value_off
    )

    private fun timerLabel(timerMode: TimerMode) = getString(
        when (timerMode) {
            TimerMode.OFF -> R.string.shomer_value_off
            TimerMode.ON_3S -> R.string.shomer_value_timer_3
            TimerMode.ON_10S -> R.string.shomer_value_timer_10
        }
    )

    private fun gridLabel(gridMode: GridMode) = getString(
        when (gridMode) {
            GridMode.OFF -> R.string.shomer_value_off
            GridMode.ON_3 -> R.string.shomer_value_grid_3
            GridMode.ON_4 -> R.string.shomer_value_grid_4
            GridMode.ON_GOLDEN_RATIO -> R.string.shomer_value_grid_golden
        }
    )

    private fun aspectRatioLabel() = when {
        isSquareMode -> "1:1"
        is3_2Mode -> "3:2"
        currentSelectedRatio == AspectRatio.RATIO_16_9 -> "16:9"
        else -> "4:3"
    }

    private fun captureModeLabel() = getString(
        when {
            viewModel.getPhotoCaptureModePreference() ==
                    ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY -> R.string.shomer_value_best

            viewModel.getEnableZslPreference() -> R.string.shomer_value_fast_zsl
            else -> R.string.shomer_value_fast
        }
    )

    private fun videoQualityLabel(quality: Quality) = getString(
        when (quality) {
            Quality.SD -> R.string.video_quality_sd
            Quality.HD -> R.string.video_quality_hd
            Quality.FHD -> R.string.video_quality_fhd
            Quality.UHD -> R.string.video_quality_uhd
            else -> R.string.shomer_value_auto
        }
    )

    private fun videoDynamicRangeLabel(videoDynamicRange: VideoDynamicRange) = getString(
        when (videoDynamicRange) {
            VideoDynamicRange.SDR -> R.string.video_dynamic_range_sdr
            VideoDynamicRange.HLG_10_BIT -> R.string.video_dynamic_range_hlg_10_bit
            VideoDynamicRange.HDR10_10_BIT -> R.string.video_dynamic_range_hdr10_10_bit
            VideoDynamicRange.HDR10_PLUS_10_BIT -> R.string.video_dynamic_range_hdr10_plus_10_bit
            VideoDynamicRange.DOLBY_VISION_10_BIT -> R.string.video_dynamic_range_dolby_vision_10_bit
            VideoDynamicRange.DOLBY_VISION_8_BIT -> R.string.video_dynamic_range_dolby_vision_8_bit
        }
    )

    /**
     * Shomer: left soft key / Menu key. One plain list with everything the touch
     * buttons used to give; it depends on the current mode.
     */
    private fun openShomerMenu() {
        if (shomerMenu?.isShowing == true) return
        if (viewModel.cameraState.value != CameraState.IDLE) {
            Toast.makeText(this, R.string.shomer_menu_busy, Toast.LENGTH_SHORT).show()
            return
        }
        val dialog = ShomerListDialog(
            this,
            "${getString(R.string.shomer_menu_title)} · ${shomerModeName(viewModel.cameraMode.value)}",
        ) { buildShomerMenuItems() }
        dialog.setOnDismissListener {
            shomerMenu = null
            updateShomerSoftKeys()
        }
        shomerMenu = dialog
        dialog.show()
    }

    private fun buildShomerMenuItems(): List<ShomerListDialog.Item> {
        val items = mutableListOf<ShomerListDialog.Item>()
        val cameraMode = viewModel.cameraMode.value

        if (cameraMode == CameraMode.PHOTO || cameraMode == CameraMode.VIDEO) {
            items += ShomerListDialog.Item(
                getString(R.string.shomer_menu_timer), timerLabel(viewModel.timerMode.value)
            ) { dialog ->
                val next = when (viewModel.timerMode.value) {
                    TimerMode.OFF -> TimerMode.ON_3S
                    TimerMode.ON_3S -> TimerMode.ON_10S
                    TimerMode.ON_10S -> TimerMode.OFF
                }
                viewModel.setTimerMode(next)
                refreshShomerMenuSoon(dialog)
            }
        }

        if (cameraMode == CameraMode.PHOTO) {
            items += ShomerListDialog.Item(
                getString(R.string.shomer_menu_aspect_ratio), aspectRatioLabel()
            ) { dialog ->
                dialog.push(getString(R.string.shomer_menu_aspect_ratio)) { aspectRatioItems() }
            }
            items += ShomerListDialog.Item(
                getString(R.string.shomer_menu_resolution),
                currentResolutionLabel ?: getString(R.string.shomer_value_auto),
            ) { dialog ->
                dialog.push(getString(R.string.shomer_menu_resolution)) { resolutionItems() }
            }
            items += ShomerListDialog.Item(
                getString(R.string.shomer_menu_capture_mode), captureModeLabel()
            ) { dialog ->
                dialog.push(getString(R.string.shomer_menu_capture_mode)) { captureModeItems() }
            }
            val hdrCamera = (viewModel.currentCameraConfiguration as? CameraConfiguration.Photo)?.camera
            if (hdrCamera?.supportsManualHdr == true) {
                items += ShomerListDialog.Item(
                    getString(R.string.shomer_menu_hdr), onOff(isHdrEnabled)
                ) { dialog ->
                    val current = viewModel.currentCameraConfiguration as? CameraConfiguration.Photo
                    if (current?.camera === hdrCamera) {
                        isHdrEnabled = !isHdrEnabled
                        btnBbHdr.tag = if (isHdrEnabled) "HDR ON" else "HDR OFF"
                        saveHdrState()
                        updateHdrIndicator(current)
                        updateManualControls()
                    }
                    refreshShomerMenuSoon(dialog)
                }
            }
            items += ShomerListDialog.Item(
                getString(R.string.shomer_menu_filter), getString(currentBbFilter.titleRes)
            ) { dialog ->
                dialog.push(getString(R.string.shomer_menu_filter)) { filterItems() }
            }
        }

        if (cameraMode == CameraMode.VIDEO) {
            val videoConfiguration =
                viewModel.currentCameraConfiguration as? CameraConfiguration.Video
            val qualityInfo = videoConfiguration?.let {
                it.camera.supportedVideoQualities[it.videoQuality]
            }

            videoConfiguration?.let { configuration ->
                items += ShomerListDialog.Item(
                    getString(R.string.shomer_menu_video_quality),
                    videoQualityLabel(configuration.videoQuality),
                ) { dialog ->
                    if (configuration.camera.supportedVideoQualities.size > 1) {
                        viewModel.cycleVideoQuality()
                    }
                    refreshShomerMenuSoon(dialog)
                }

                items += ShomerListDialog.Item(
                    getString(R.string.shomer_menu_frame_rate),
                    configuration.videoFrameRate?.let {
                        getString(R.string.video_framerate_value, it.value)
                    } ?: getString(R.string.video_framerate_auto),
                ) { dialog ->
                    if ((qualityInfo?.supportedFrameRates?.size ?: 0) > 1) {
                        viewModel.cycleVideoFrameRate()
                    }
                    refreshShomerMenuSoon(dialog)
                }

                if ((qualityInfo?.supportedDynamicRanges?.size ?: 0) > 1) {
                    items += ShomerListDialog.Item(
                        getString(R.string.shomer_menu_dynamic_range),
                        videoDynamicRangeLabel(configuration.videoDynamicRange),
                    ) { dialog ->
                        viewModel.cycleVideoDynamicRange()
                        refreshShomerMenuSoon(dialog)
                    }
                }
            }

            items += ShomerListDialog.Item(
                getString(R.string.shomer_menu_microphone), onOff(viewModel.videoMicMode.value)
            ) { dialog ->
                viewModel.toggleVideoMicrophoneEnabled()
                refreshShomerMenuSoon(dialog)
            }

            val stabilizationSupported =
                (viewModel.currentCamera?.supportedVideoStabilizationModes?.size ?: 0) > 1
            if (stabilizationSupported) {
                items += ShomerListDialog.Item(
                    getString(R.string.shomer_menu_stabilization),
                    onOff(viewModel.isVideoStabilizationEnabled()),
                ) { dialog ->
                    viewModel.setVideoStabilizationEnabled(!viewModel.isVideoStabilizationEnabled())
                    refreshShomerMenuSoon(dialog)
                }
            }
        }

        if (cameraMode == CameraMode.PHOTO || cameraMode == CameraMode.VIDEO) {
            items += ShomerListDialog.Item(
                getString(R.string.shomer_menu_grid), gridLabel(viewModel.gridMode.value)
            ) { dialog ->
                val next = when (viewModel.gridMode.value) {
                    GridMode.OFF -> GridMode.ON_3
                    GridMode.ON_3 -> GridMode.ON_4
                    GridMode.ON_4 -> GridMode.ON_GOLDEN_RATIO
                    GridMode.ON_GOLDEN_RATIO -> GridMode.OFF
                }
                viewModel.setGridMode(next)
                refreshShomerMenuSoon(dialog)
            }
            items += ShomerListDialog.Item(
                getString(R.string.shomer_menu_level), onOff(viewModel.levelerEnabled.value)
            ) { dialog ->
                viewModel.setLevelerEnabled(!viewModel.levelerEnabled.value)
                refreshShomerMenuSoon(dialog)
            }
        }

        if (!viewModel.inSingleCaptureMode.value) {
            items += ShomerListDialog.Item(getString(R.string.shomer_menu_gallery)) { dialog ->
                dialog.dismiss()
                openGallery()
            }
        }
        items += ShomerListDialog.Item(getString(R.string.shomer_menu_settings)) { dialog ->
            dialog.dismiss()
            openSettings()
        }

        return items
    }

    /**
     * Shomer: some values (timer, grid, leveler) reach the view model's flows a moment
     * later, so redraw now and once more shortly after.
     */
    private fun refreshShomerMenuSoon(dialog: ShomerListDialog) {
        dialog.refresh()
        handler.postDelayed({ if (dialog.isShowing) dialog.refresh() }, 200)
    }

    private fun aspectRatioItems(): List<ShomerListDialog.Item> {
        // label, ratio, square, 3:2
        val options = listOf(
            Triple("4:3", AspectRatio.RATIO_4_3, false to false),
            Triple("16:9", AspectRatio.RATIO_16_9, false to false),
            Triple("1:1", AspectRatio.RATIO_4_3, true to false),
            Triple("3:2", AspectRatio.RATIO_4_3, false to true),
        )
        return options.map { (label, ratio, flags) ->
            val (square, threeTwo) = flags
            ShomerListDialog.Item(label, marked = label == aspectRatioLabel()) { dialog ->
                currentSelectedRatio = ratio
                isSquareMode = square
                is3_2Mode = threeTwo
                updateViewFinderFraming()
                btnBbAspectRatio.setImageResource(
                    when {
                        square -> R.drawable.ic_ratio_square_white_24dp
                        threeTwo -> R.drawable.ic_ratio_3_2_white_24dp
                        ratio == AspectRatio.RATIO_16_9 -> R.drawable.ic_ratio_16_9_white_24dp
                        else -> R.drawable.ic_ratio_4_3_white_24dp
                    }
                )
                saveAspectRatioState()

                if (currentTargetResolution != null) {
                    val resList = getAvailableResolutions(ratio, square, threeTwo)
                    val option = resList.find { it.size == currentTargetResolution } ?: resList.firstOrNull()
                    currentTargetResolution = option?.size
                    currentResolutionLabel = option?.label
                    saveResolutionState()
                }

                viewModel.setPhotoAspectRatio(if (square || threeTwo) AspectRatio.RATIO_4_3 else ratio)
                dialog.pop()
            }
        }
    }

    private fun resolutionItems(): List<ShomerListDialog.Item> {
        val resList = getAvailableResolutions(currentSelectedRatio, isSquareMode, is3_2Mode)
        val selected = resList.find { it.size == currentTargetResolution }
        val automatic = ShomerListDialog.Item(
            getString(R.string.shomer_value_auto), marked = currentTargetResolution == null,
        ) { dialog ->
            if (currentTargetResolution != null) {
                currentTargetResolution = null
                currentResolutionLabel = null
                saveResolutionState()
                viewModel.rebindPhotoResolution()
            }
            dialog.pop()
        }
        return listOf(automatic) + resList.map { option ->
            ShomerListDialog.Item(option.label, option.mp, marked = option == selected) { dialog ->
                currentTargetResolution = option.size
                currentResolutionLabel = option.label
                saveResolutionState()
                viewModel.rebindPhotoResolution()
                dialog.pop()
            }
        }
    }

    private fun captureModeItems(): List<ShomerListDialog.Item> {
        val current = captureModeLabel()
        val options = buildList {
            add(R.string.shomer_value_fast to (ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY to false))
            if (viewModel.currentCamera?.supportsZsl == true || viewModel.getEnableZslPreference()) {
                add(R.string.shomer_value_fast_zsl to (ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY to true))
            }
            add(R.string.shomer_value_best to (ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY to false))
        }
        return options.map { (labelRes, setting) ->
            val label = getString(labelRes)
            ShomerListDialog.Item(label, marked = label == current) { dialog ->
                // The view model rebinds the camera when this preference changes
                viewModel.setCaptureModePreference(setting.first, setting.second)
                dialog.pop()
            }
        }
    }

    private fun filterItems() = BbFilter.entries.map { filter ->
        ShomerListDialog.Item(getString(filter.titleRes), marked = filter == currentBbFilter) { dialog ->
            applyFilter(filter)
            dialog.pop()
        }
    }

    private fun shomerModeName(cameraMode: CameraMode) = getString(
        when (cameraMode) {
            CameraMode.QR -> R.string.shomer_mode_qr
            CameraMode.PHOTO -> R.string.shomer_mode_photo
            CameraMode.VIDEO -> R.string.shomer_mode_video
        }
    )

    /**
     * Shomer: OK in QR mode acts on the code in view.
     */
    private fun handleQrOk(qrResult: QrResult?) {
        // OK belongs to the code shown when the press began, not its replacement.
        if (qrResult !== actionableLiveQrResult()) return
        if (qrResult == null) {
            Toast.makeText(this, R.string.shomer_qr_no_code, Toast.LENGTH_SHORT).show()
            return
        }

        val firstAction = qrResult.actions.firstOrNull()
        val copyText = qrResult.copyText
            ?: qrResult.text.takeIf { firstAction?.pendingIntent == null }

        if (copyText != null) {
            val clipboardManager = getSystemService(ClipboardManager::class.java) ?: return
            try {
                clipboardManager.setPrimaryClip(ClipData.newPlainText("QR", copyText))
            } catch (_: RuntimeException) {
                // A denied clipboard write is not a successful copy.
                return
            }
            Toast.makeText(this, R.string.shomer_qr_copied, Toast.LENGTH_SHORT).show()
            return
        }

        if (firstAction?.pendingIntent == null) {
            Toast.makeText(this, R.string.shomer_qr_no_code, Toast.LENGTH_SHORT).show()
            return
        }

        try {
            firstAction.pendingIntent.sendWithBalAllowed()
        } catch (_: PendingIntent.CanceledException) {
            Toast.makeText(this, R.string.shomer_qr_no_app, Toast.LENGTH_SHORT).show()
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.shomer_qr_no_app, Toast.LENGTH_SHORT).show()
        }
    }

    private fun handleHardwareKeyDown(
        keyCode: Int, event: KeyEvent?
    ): Boolean? {
        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
            if (event?.repeatCount == 0) {
                stepCameraMode(if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) 1 else -1)
            }
            return true
        }

        if (keyCode == KeyEvent.KEYCODE_SOFT_LEFT || keyCode == KeyEvent.KEYCODE_MENU ||
            keyCode == KeyEvent.KEYCODE_SOFT_RIGHT
        ) {
            // Require an initial press on this screen before acting on key-up.
            if (event != null && event.repeatCount == 0) {
                shomerSoftKeyDown = if (event.isCanceled) null else KeyEvent(event)
            }
            return true
        }

        if (keyCode == KeyEvent.KEYCODE_SPACE || keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER || keyCode == KeyEvent.KEYCODE_DPAD_CENTER) {
            onShomerShutterDown(event)
            return true
        }

        if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
            adjustZoomByStep(0.05f)
            return true
        }

        if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
            adjustZoomByStep(-0.05f)
            return true
        }

        return HardwareKey.match(keyCode)?.let { (hardwareKey, tempIncrease) ->
            val increase = when (viewModel.getHardwareKeyInvert(hardwareKey)) {
                true -> !tempIncrease
                false -> tempIncrease
            }

            val gestureAction = viewModel.getHardwareKeyAction(hardwareKey)

            if (gestureAction.isTwoWayAction && !hardwareKey.isTwoWayKey) {
                Log.wtf(
                    LOG_TAG,
                    "${gestureAction.name} requires two-way key but ${hardwareKey.name} is not"
                )
                return@let true
            }

            when (gestureAction) {
                GestureAction.SHUTTER -> {
                    onShomerShutterDown(event)
                    true
                }

                GestureAction.FOCUS -> {
                    if (event?.repeatCount == 0) {
                        viewFinder.performClick()
                    }
                    true
                }

                GestureAction.MIC_MUTE -> {
                    if (viewModel.cameraMode.value == CameraMode.VIDEO && micButton.isEnabled &&
                        event?.repeatCount == 0
                    ) {
                        viewModel.toggleVideoMicrophoneEnabled()
                    }
                    true
                }

                GestureAction.ZOOM -> {
                    when (increase) {
                        true -> viewModel.zoomIn()
                        false -> viewModel.zoomOut()
                    }
                    true
                }

                GestureAction.DEFAULT -> {
                    if (hardwareKey.supportsDefault) {
                        super.onKeyDown(keyCode, event)
                    } else {
                        Log.wtf(
                            LOG_TAG,
                            "Got GestureAction.DEFAULT for ${hardwareKey.name} which doesn't support it"
                        )
                        true
                    }
                }

                GestureAction.NOTHING -> {
                    // Do nothing
                    true
                }
            }
        }
    }

    private fun handleHardwareKeyUp(
        keyCode: Int, event: KeyEvent?
    ): Boolean? {
        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
            return true
        }

        if (keyCode == KeyEvent.KEYCODE_SOFT_LEFT || keyCode == KeyEvent.KEYCODE_MENU ||
            keyCode == KeyEvent.KEYCODE_SOFT_RIGHT
        ) {
            val down = shomerSoftKeyDown
            if (event != null && down?.matchesShomerRelease(event) == true) {
                shomerSoftKeyDown = null
                if (!event.isCanceled) {
                    if (keyCode == KeyEvent.KEYCODE_SOFT_RIGHT) onShomerSoftRight()
                    else openShomerMenu()
                }
            }
            return true
        }

        if (keyCode == KeyEvent.KEYCODE_SPACE || keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER || keyCode == KeyEvent.KEYCODE_DPAD_CENTER) {
            onShomerShutterUp(event)
            return true
        }

        return HardwareKey.match(keyCode)?.let { (hardwareKey, _) ->
            val gestureAction = viewModel.getHardwareKeyAction(hardwareKey)

            if (gestureAction.isTwoWayAction && !hardwareKey.isTwoWayKey) {
                Log.wtf(
                    LOG_TAG,
                    "${gestureAction.name} requires two-way key but ${hardwareKey.name} is not"
                )
                return@let true
            }

            when (gestureAction) {
                GestureAction.SHUTTER -> {
                    onShomerShutterUp(event)
                    true
                }

                GestureAction.FOCUS -> {
                    true
                }

                GestureAction.MIC_MUTE -> {
                    true
                }

                GestureAction.ZOOM -> {
                    true
                }

                GestureAction.DEFAULT -> {
                    if (hardwareKey.supportsDefault) {
                        super.onKeyUp(keyCode, event)
                    } else {
                        Log.wtf(
                            LOG_TAG,
                            "Got GestureAction.DEFAULT for ${hardwareKey.name} which doesn't support it"
                        )
                        true
                    }
                }

                GestureAction.NOTHING -> {
                    // Do nothing
                    true
                }
            }
        }
    }

    companion object {
        private val LOG_TAG = CameraActivity::class.simpleName!!

        private const val MSG_HIDE_ZOOM_SLIDER = 0
        private const val MSG_HIDE_FOCUS_RING = 1
        private const val MSG_HIDE_EXPOSURE_SLIDER = 2
        private const val MSG_ON_PINCH_TO_ZOOM = 3

        // We need to return something small enough so as not to overwhelm Binder. 1MB is the
        // per-process limit across all transactions. Camera2 sets a max pixel count of 51200.
        // We set a max side length of 256, for a max pixel count of 65536. Even at 4 bytes per
        // pixel, this is only 256K, well within the limits. (Note: It's not clear if any modern
        // app expects a photo to be returned inline, rather than providing an output URI.)
        // https://developer.android.com/guide/components/activities/parcelables-and-bundles#sdbp
        private const val SINGLE_CAPTURE_INLINE_MAX_SIDE_LEN_PIXELS = 256

        private val EXPOSURE_LEVEL_FORMATTER = DecimalFormat("+#;-#")

        // Shomer: D-pad LEFT/RIGHT order of the modes
        private val SHOMER_MODE_ORDER = listOf(CameraMode.QR, CameraMode.PHOTO, CameraMode.VIDEO)

        private val SHOMER_CAMERA_KEYS = setOf(
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_SOFT_LEFT,
            KeyEvent.KEYCODE_SOFT_RIGHT,
            KeyEvent.KEYCODE_MENU,
        )
    }
}
