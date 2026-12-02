/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.aperture.models

enum class CameraMode(
    val supportedFlashModes: Set<FlashMode>,
) {
    // Shomer: flash removed entirely, every mode is flash OFF only.
    PHOTO(setOf(FlashMode.OFF)),
    VIDEO(setOf(FlashMode.OFF)),
    QR(setOf(FlashMode.OFF)),
}
