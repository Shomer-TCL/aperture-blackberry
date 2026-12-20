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
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch

fun <T : Any> ContentResolver.queryFirstMappedRowFlow(
    uri: Uri,
    projection: Array<String>,
    queryArgs: Bundle? = Bundle(),
    mapRow: (Cursor, Array<Int>) -> T?,
) = callbackFlow {
    val lock = Any()
    val pending = Channel<CancellationSignal>(Channel.CONFLATED)
    var latest: CancellationSignal? = null
    var closed = false

    fun refresh() {
        val obsolete = synchronized(lock) {
            if (closed) return
            val previous = latest
            val next = CancellationSignal()
            latest = next
            pending.trySend(next)
            previous
        }
        obsolete?.cancel()
    }

    // Keep one read in flight even if the provider ignores cancellation.
    launch(Dispatchers.IO) {
        for (signal in pending) {
            val isCurrent = synchronized(lock) { !closed && latest === signal }
            if (!isCurrent) continue
            try {
                // The thumbnail needs only the first usable item in the provider's order.
                val value = query(uri, projection, queryArgs, signal)?.use { cursor ->
                    if (!cursor.moveToFirst()) return@use emptyList<T>()
                    val indices = projection.map(cursor::getColumnIndexOrThrow).toTypedArray()
                    do {
                        signal.throwIfCanceled()
                        mapRow(cursor, indices)?.let { return@use listOf(it) }
                    } while (cursor.moveToNext())
                    emptyList()
                } ?: emptyList()
                synchronized(lock) {
                    if (!closed && latest === signal) trySend(value)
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
        val obsolete = synchronized(lock) {
            closed = true
            pending.close()
            latest.also { latest = null }
        }
        obsolete?.cancel()
        if (registered) unregisterContentObserver(observer)
    }
}.conflate()
