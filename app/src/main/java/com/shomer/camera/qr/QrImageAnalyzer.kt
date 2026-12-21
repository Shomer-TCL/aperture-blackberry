/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.shomer.camera.qr

import android.content.Context
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import com.shomer.camera.models.QrResult
import zxingcpp.BarcodeReader

class QrImageAnalyzer(
    private val context: Context,
    private val coroutineScope: CoroutineScope,
) : ImageAnalysis.Analyzer {
    // QR
    private val reader by lazy {
        BarcodeReader().apply {
            options.tryInvert = true
            options.tryRotate = true
            options.tryDownscale = true
        }
    }

    // Photo mode only shows a passive QR chip: skip the costly inverted/rotated passes there.
    private val liveReader by lazy {
        BarcodeReader().apply {
            options.tryInvert = false
            options.tryRotate = false
            options.tryDownscale = true
        }
    }

    private val qrTextClassifier by lazy { QrTextClassifier(context) }

    private val _qrResult = MutableStateFlow<QrResult?>(null)
    val qrResult = _qrResult.filterNotNull()
    val rawQrResult = _qrResult.asStateFlow()

    // Binding is configured on the activity thread; frames are analyzed on the camera executor.
    @Volatile private var minimumDecodeIntervalMs = 120L
    @Volatile private var dedicatedQrMode = true

    fun setDedicatedQrMode(dedicated: Boolean) {
        // Keep the existing Photo preview QR chip, but spend less decoder time on it.
        minimumDecodeIntervalMs = if (dedicated) 120L else 320L
        dedicatedQrMode = dedicated
    }

    private var lastAnalyzedTimestamp = 0L
    private var lastSeenTimestamp = 0L
    private var lastRawText: String? = null
    private var isDismissed = false
    private val resultLock = Any()
    private var classificationGeneration = 0L
    private var classificationPending = false

    override fun analyze(image: ImageProxy) {
        image.use {
            val now = SystemClock.uptimeMillis()
            if (now - lastAnalyzedTimestamp < minimumDecodeIntervalMs) {
                return
            }
            lastAnalyzedTimestamp = now

            val results = try {
                (if (dedicatedQrMode) reader else liveReader).read(image)
            } catch (_: Exception) {
                android.util.Log.e("QrImageAnalyzer", "Error reading barcode image")
                emptyList()
            }

            val firstResult = results.firstOrNull()
            val generation = synchronized(resultLock) {
                if (firstResult == null) {
                    // If the code left the viewfinder, invalidate pending work as well as the chip.
                    if (now - lastSeenTimestamp > 1500L && lastRawText != null) {
                        classificationGeneration++
                        classificationPending = false
                        isDismissed = false
                        lastRawText = null
                        _qrResult.value = null
                    }
                    return
                }

                lastSeenTimestamp = now
                val rawText = firstResult.text
                if (rawText != lastRawText) {
                    lastRawText = rawText
                    isDismissed = false
                    _qrResult.value = null
                } else if (isDismissed || classificationPending || _qrResult.value != null) {
                    return
                }
                classificationPending = true
                ++classificationGeneration
            }

            coroutineScope.launch(Dispatchers.IO) {
                try {
                    val classified = qrTextClassifier.classify(firstResult ?: return@launch)
                    synchronized(resultLock) {
                        if (classificationGeneration == generation) _qrResult.value = classified
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // A classifier exception may contain the scanned text.
                    android.util.Log.e("QrImageAnalyzer", "Error classifying QR result")
                } finally {
                    synchronized(resultLock) {
                        if (classificationGeneration == generation) classificationPending = false
                    }
                }
            }
        }
    }

    fun dismissResult() {
        synchronized(resultLock) {
            classificationGeneration++
            classificationPending = false
            isDismissed = true
            _qrResult.value = null
        }
    }
}
