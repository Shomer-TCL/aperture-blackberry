/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.shomer.camera.repositories

import android.content.Context
import androidx.camera.video.Quality
import com.shomer.camera.R
import com.shomer.camera.ext.getOrCreate
import com.shomer.camera.models.FrameRate
import kotlin.math.absoluteValue

/**
 * Overlays repository.
 */
class OverlaysRepository(private val context: Context) {
    private inner class RROResources(private val packageName: String) {
        private val resources = context.packageManager.getResourcesForApplication(packageName)

        fun getBoolean(id: Int): Boolean = resources.getBoolean(getIdentifier(id))

        fun getStringArray(id: Int): Array<String> = resources.getStringArray(getIdentifier(id))

        @Suppress("DiscouragedApi")
        private fun getIdentifier(id: Int) = resources.getIdentifier(
            context.resources.getResourceEntryName(id),
            context.resources.getResourceTypeName(id),
            packageName,
        )
    }

    private val rroResources = listOf(
        "com.shomer.camera.auto_generated_rro_product__",
        "com.shomer.camera.auto_generated_rro_vendor__",
    ).mapNotNull {
        runCatching { RROResources(it) }.getOrNull()
    }

    /**
     * @see R.bool.config_enableAuxCameras
     */
    val enableAuxCameras = getBoolean(R.bool.config_enableAuxCameras)

    /**
     * @see R.array.config_ignoredAuxCameraIds
     */
    val ignoredAuxCameraIds = getStringArray(R.array.config_ignoredAuxCameraIds)

    /**
     * @see R.bool.config_ignoreLogicalAuxCameras
     */
    val ignoreLogicalAuxCameras = getBoolean(R.bool.config_ignoreLogicalAuxCameras)

    /**
     * @see R.array.config_backwardCompatibleCameraIds
     */
    val backwardCompatibleCameraIds = getStringArray(R.array.config_backwardCompatibleCameraIds)

    /**
     * @see R.array.config_additionalVideoConfigurations
     */
    val additionalVideoConfigurations =
        buildMap<String, MutableMap<Quality, MutableMap<FrameRate, Boolean>>> {
            getStringArray(R.array.config_additionalVideoConfigurations)
                .let {
                    if (it.size % 3 != 0) {
                        // Invalid configuration
                        return@buildMap
                    }

                    for (i in it.indices step 3) {
                        val cameraId = it[i]
                        val frameRates = it[i + 2].split("|").mapNotNull { frameRate ->
                            val signedRate = frameRate.trim().toIntOrNull() ?: return@mapNotNull null
                            FrameRate.fromValue(signedRate.absoluteValue)?.let { value ->
                                value to (signedRate < 0)
                            }
                        }.toMap()

                        it[i + 1].split("|").mapNotNull { quality ->
                            when (quality) {
                                "sd" -> Quality.SD
                                "hd" -> Quality.HD
                                "fhd" -> Quality.FHD
                                "uhd" -> Quality.UHD
                                else -> null
                            }
                        }.distinct().forEach { quality ->
                            getOrCreate(cameraId).apply {
                                getOrCreate(quality).apply {
                                    putAll(frameRates)
                                }
                            }
                        }
                    }
                }
        }.map { a ->
            a.key to a.value.map { b ->
                b.key to b.value.toMap()
            }.toMap()
        }.toMap()

    /**
     * @see R.array.config_logicalZoomRatios
     */
    val logicalZoomRatios = buildMap<String, MutableMap<Float, Float>> {
        getStringArray(R.array.config_logicalZoomRatios).let {
            if (it.size % 3 != 0) {
                // Invalid configuration
                return@buildMap
            }

            for (i in it.indices step 3) {
                val cameraId = it[i]
                val approximateZoomRatio = it[i + 1].toFloatOrNull() ?: continue
                val exactZoomRatio = it[i + 2].toFloatOrNull() ?: continue
                if (!approximateZoomRatio.isFinite() || approximateZoomRatio <= 0f ||
                    !exactZoomRatio.isFinite() || exactZoomRatio <= 0f
                ) continue

                getOrCreate(cameraId).apply {
                    this[approximateZoomRatio] = exactZoomRatio
                }
            }
        }
    }.map { a ->
        a.key to a.value.toMap()
    }.toMap()

    /**
     * @see R.bool.config_enableHighResolution
     */
    val enableHighResolution = getBoolean(R.bool.config_enableHighResolution)

    private fun getBoolean(id: Int) = rroResources.firstNotNullOfOrNull {
        runCatching {
            it.getBoolean(id)
        }.getOrNull()
    } ?: context.resources.getBoolean(id)

    private fun getStringArray(id: Int) = rroResources.firstNotNullOfOrNull {
        runCatching {
            it.getStringArray(id)
        }.getOrNull()
    } ?: context.resources.getStringArray(id)
}
