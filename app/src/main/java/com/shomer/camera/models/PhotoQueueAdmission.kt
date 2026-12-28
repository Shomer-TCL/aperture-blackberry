package com.shomer.camera.models

/** Bounds outstanding capture requests, including pending disk processing. */
object PhotoQueueAdmission {
    const val CAPACITY = 3

    fun allowed(state: CameraState, pending: Int, single: Boolean, timed: Boolean): Boolean =
        pending in 0 until CAPACITY &&
            (state == CameraState.IDLE || (state == CameraState.TAKING_PHOTO && !single && !timed))
}
