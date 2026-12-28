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
import androidx.annotation.RequiresApi
import androidx.core.os.bundleOf
import com.shomer.camera.ext.queryFirstMappedRowFlow
import com.shomer.camera.query.Query
import com.shomer.camera.query.and
import com.shomer.camera.query.eq
import com.shomer.camera.query.`in`
import com.shomer.camera.query.join
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

class CapturedMediaFlow(private val context: Context) {

    // Older MediaStore versions do not expose ownership. Do not scan unowned rows.
    fun flowData(): Flow<List<Uri>> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ownedMediaFlow() else emptyFlow()

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun ownedMediaFlow() = context.contentResolver.queryFirstMappedRowFlow(
        MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL),
        arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.MEDIA_TYPE,
            MediaStore.MediaColumns.VOLUME_NAME,
        ),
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
                    "${MediaStore.MediaColumns.DATE_TAKEN} DESC, ${MediaStore.Files.FileColumns._ID} DESC",
        )
    ) { it, indexCache ->
        var i = 0

        val idColumn = indexCache[i++]
        if (it.isNull(idColumn)) return@queryFirstMappedRowFlow null
        val id = it.getLong(idColumn)
        if (id <= 0) return@queryFirstMappedRowFlow null

        val mediaType = it.getInt(indexCache[i++])
        // A missing volume cannot identify an exact item in the merged collection.
        val volume = it.getString(indexCache[i])?.takeIf { volume ->
            volume.isNotBlank() && volume != MediaStore.VOLUME_EXTERNAL
        } ?: return@queryFirstMappedRowFlow null
        val externalContentUri = when (mediaType) {
            MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE ->
                MediaStore.Images.Media.getContentUri(volume)

            MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO ->
                MediaStore.Video.Media.getContentUri(volume)

            else -> return@queryFirstMappedRowFlow null
        }

        ContentUris.withAppendedId(externalContentUri, id)
    }
}
