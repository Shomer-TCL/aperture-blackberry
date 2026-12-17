/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.shomer.camera.flow

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.os.bundleOf
import com.shomer.camera.ext.queryFlow
import com.shomer.camera.query.Query
import com.shomer.camera.query.and
import com.shomer.camera.query.eq
import com.shomer.camera.query.`in`
import com.shomer.camera.query.join
import kotlinx.coroutines.flow.map

class CapturedMediaFlow(private val context: Context) {
    private val columns = arrayOf(
        MediaStore.Files.FileColumns._ID,
        MediaStore.Files.FileColumns.MEDIA_TYPE,
    ) + if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        arrayOf(MediaStore.MediaColumns.VOLUME_NAME)
    } else {
        emptyArray()
    }

    fun flowData() = context.contentResolver.queryFlow(
        MediaStore.Files.getContentUri(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.VOLUME_EXTERNAL
            } else {
                // ¯\_(ツ)_/¯
                "external"
            }
        ),
        columns,
        bundleOf(
            ContentResolver.QUERY_ARG_SQL_SELECTION to listOfNotNull(
                MediaStore.Files.FileColumns.MEDIA_TYPE `in` listOf(
                    MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE,
                    MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO,
                ),
                MediaStore.Files.FileColumns.OWNER_PACKAGE_NAME eq Query.ARG,
            ).join(Query::and)?.build(),
            ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS to arrayOf(
                context.packageName,
            ),
            ContentResolver.QUERY_ARG_SQL_SORT_ORDER to
                    "${MediaStore.Files.FileColumns.DATE_ADDED} DESC",
        )
    ) { it, indexCache ->
        var i = 0

        val idColumn = indexCache[i++]
        if (it.isNull(idColumn)) return@queryFlow null
        val id = it.getLong(idColumn)
        if (id <= 0) return@queryFlow null

        val mediaType = it.getInt(indexCache[i++])
        val volume = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // The queried external collection merges volumes. A missing volume cannot
            // identify an exact item, and must not be substituted with the merged name.
            it.getString(indexCache[i])?.takeIf { volume ->
                volume.isNotBlank() && volume != MediaStore.VOLUME_EXTERNAL
            } ?: return@queryFlow null
        } else {
            "external"
        }
        val externalContentUri = when (mediaType) {
            MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE ->
                MediaStore.Images.Media.getContentUri(volume)

            MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO ->
                MediaStore.Video.Media.getContentUri(volume)

            else -> return@queryFlow null
        }

        ContentUris.withAppendedId(externalContentUri, id)
    }.map { it.filterNotNull() }
}
