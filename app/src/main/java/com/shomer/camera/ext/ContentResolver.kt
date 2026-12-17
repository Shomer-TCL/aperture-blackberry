/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.shomer.camera.ext

import android.content.ContentResolver
import android.database.ContentObserver
import android.database.Cursor
import android.database.SQLException
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch

fun <T> ContentResolver.queryFlow(
    uri: Uri,
    projection: Array<String>,
    queryArgs: Bundle? = Bundle(),
    mapRow: (Cursor, Array<Int>) -> T,
) = callbackFlow {
    val lock = Any()
    var active: CancellationSignal? = null
    var closed = false

    fun refresh() {
        val signal = synchronized(lock) {
            if (closed) return
            active?.cancel()
            CancellationSignal().also { active = it }
        }
        launch(Dispatchers.IO) {
            try {
                // Send only mapped data; the cursor is closed even on a stale or dropped result.
                val value = query(uri, projection, queryArgs, signal).mapEachRow(projection, mapRow)
                synchronized(lock) {
                    if (!closed && active === signal) trySend(value)
                }
            } catch (_: android.os.OperationCanceledException) {
                // A newer query or collector shutdown superseded this request.
            } catch (_: SecurityException) {
                // Access may have changed; wait for another provider notification.
            } catch (_: IllegalArgumentException) {
                // The provider may no longer support the requested collection or projection.
            } catch (_: SQLException) {
                // A transient provider/database failure must not kill the observer.
            } catch (_: IllegalStateException) {
                // A provider cursor may have become unusable during the read.
            }
        }
    }

    val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = refresh()
    }
    val registered = try {
        registerContentObserver(uri, true, observer)
        true
    } catch (_: SecurityException) {
        false
    } catch (_: IllegalArgumentException) {
        false
    }
    // A provider can support reading without allowing change notifications.
    refresh()

    awaitClose {
        synchronized(lock) {
            closed = true
            active?.cancel()
            active = null
        }
        if (registered) unregisterContentObserver(observer)
    }
}.conflate()
