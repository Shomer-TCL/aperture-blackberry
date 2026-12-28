package com.shomer.camera

import com.shomer.camera.models.CameraState
import com.shomer.camera.models.PhotoQueueAdmission
import org.junit.Assert.*
import org.junit.Test

class PhotoQueueAdmissionTest {
    @Test fun quickShotsBoundedUntilDiskCompletion() {
        assertTrue(PhotoQueueAdmission.allowed(CameraState.IDLE, 0, false, false))
        assertTrue(PhotoQueueAdmission.allowed(CameraState.TAKING_PHOTO, 1, false, false))
        assertTrue(PhotoQueueAdmission.allowed(CameraState.TAKING_PHOTO, 2, false, false))
        assertFalse(PhotoQueueAdmission.allowed(CameraState.TAKING_PHOTO, 3, false, false))
        assertFalse(PhotoQueueAdmission.allowed(CameraState.IDLE, 3, false, false))
        assertTrue(PhotoQueueAdmission.allowed(CameraState.IDLE, 2, false, false))
    }
    @Test fun countdownSingleAndVideoCannotQueue() {
        assertFalse(PhotoQueueAdmission.allowed(CameraState.TAKING_PHOTO, 1, true, false))
        assertFalse(PhotoQueueAdmission.allowed(CameraState.TAKING_PHOTO, 1, false, true))
        assertFalse(PhotoQueueAdmission.allowed(CameraState.COUNTDOWN, 0, false, false))
        assertFalse(PhotoQueueAdmission.allowed(CameraState.RECORDING_VIDEO, 0, false, false))
    }
}
