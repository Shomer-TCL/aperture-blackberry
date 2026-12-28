package com.shomer.camera.utils

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.ColorMatrixColorFilter
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.exifinterface.media.ExifInterface
import android.provider.MediaStore
import androidx.camera.core.AspectRatio
import com.shomer.camera.ext.transform
import com.shomer.camera.models.Event
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.Executors

/** Application-owned, serial processing. A completed source is retained until its final row exists. */
class PhotoSavePipeline(private val context: Context) {
    private val directory = File(context.filesDir, "photo-staging")
    private val worker = Executors.newSingleThreadExecutor()
    @Synchronized fun newCapture(timestamp: Long): File {
        if (!directory.exists() && !directory.mkdirs()) throw IOException("Cannot prepare photo")
        if ((directory.list()?.size ?: 0) >= 24) throw IOException("Photo recovery storage full")
        return File(directory, "$timestamp-${UUID.randomUUID()}.capture").also {
            if (!it.createNewFile()) throw IOException("Cannot reserve photo")
        }
    }

    fun submit(capture: File, processing: Event.PhotoProcessing, complete: (Uri?, Boolean) -> Unit) {
        worker.execute {
            val ready = File(directory, capture.name.removeSuffix(".capture") + ".ready")
            var result: Uri? = null
            var fallback = false
            try {
                if (capture.length() <= 0 || !capture.renameTo(ready)) throw IOException("Capture staging failed")
                val transformed = File(directory, ready.name + ".processed")
                val source = try {
                    process(ready, processing, transformed)
                    transformed
                } catch (_: Exception) { fallback = true; ready }
                  catch (_: OutOfMemoryError) { fallback = true; ready }
                try {
                    result = publish(ready, source)
                    if (result != null) ready.delete()
                } finally { transformed.delete() }
            } catch (_: Exception) {
                // Keep the source for recovery. Do not replace a published original.
            } finally { complete(result, fallback) }
        }
    }

    init {
        // Snapshot before accepting new shots: never mistake active CameraX output for recovery.
        val abandoned = directory.listFiles().orEmpty()
        worker.execute {
            abandoned.filter { it.name.endsWith(".capture") && completeJpeg(it) }.forEach {
                it.renameTo(File(directory, it.name.removeSuffix(".capture") + ".ready"))
            }
            abandoned.filter { it.name.endsWith(".capture") && it.length() == 0L }.forEach { it.delete() }
            recoverReady()
        }
    }

    fun retryDeferred() { worker.execute { recoverReady() } }

    private fun recoverReady() {
        directory.listFiles()?.filter { it.name.endsWith(".ready") }?.forEach { ready ->
            try { if (publish(ready, ready) != null) ready.delete() } catch (_: Exception) {}
            File(directory, ready.name + ".processed").delete()
        }
    }

    private fun completeJpeg(file: File): Boolean = try {
        java.io.RandomAccessFile(file, "r").use {
            if (it.length() < 4 || it.readUnsignedShort() != 0xffd8) false
            else { it.seek(it.length() - 2); it.readUnsignedShort() == 0xffd9 }
        }
    } catch (_: Exception) { false }

    private fun publish(ready: File, source: File): Uri? {
        val resolver = context.contentResolver
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val name = "IMG_${ready.name.removeSuffix(".ready")}.jpg"
        @Suppress("DEPRECATION")
        val lookup = if (Build.VERSION.SDK_INT >= 29) MediaStore.setIncludePending(collection) else collection
        val existing = resolver.query(lookup,
            arrayOf(MediaStore.Images.Media._ID,
                if (Build.VERSION.SDK_INT >= 29) MediaStore.Images.Media.IS_PENDING else MediaStore.Images.Media.SIZE),
            if (Build.VERSION.SDK_INT >= 29) "${MediaStore.Images.Media.DISPLAY_NAME}=? AND ${MediaStore.Images.Media.OWNER_PACKAGE_NAME}=?" else "${MediaStore.Images.Media.DISPLAY_NAME}=?",
            if (Build.VERSION.SDK_INT >= 29) arrayOf(name, context.packageName) else arrayOf(name), null
        ) ?: throw IOException("Photo lookup failed")
        var pending: Uri? = null
        existing.use {
            if (it.moveToFirst()) {
                val uri = ContentUris.withAppendedId(collection, it.getLong(0))
                val published = if (Build.VERSION.SDK_INT >= 29) it.getInt(1) == 0 else
                    it.getLong(1) == source.length() || it.getLong(1) == ready.length() ||
                        it.getLong(1) == File(directory, ready.name + ".processed").length() && it.getLong(1) > 0
                if (it.moveToNext()) throw IOException("Ambiguous photo row")
                if (published) return uri
                pending = uri
            }
        }
        val uri = pending ?: resolver.insert(collection, ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.DATE_TAKEN, ready.name.substringBefore("-").toLongOrNull() ?: System.currentTimeMillis())
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/Camera")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }) ?: throw IOException("Cannot create photo")
        try {
            resolver.openFileDescriptor(uri, "rwt")?.let { descriptor ->
                ParcelFileDescriptor.AutoCloseOutputStream(descriptor).use { output ->
                    source.inputStream().use { it.copyTo(output) }
                    output.fd.sync()
                }
            } ?: throw IOException("Photo output unavailable")
            if (Build.VERSION.SDK_INT >= 29 && resolver.update(uri, ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }, null, null) != 1) throw IOException("Photo publication failed")
            return uri
        } catch (e: Exception) {
            // On Q+ keep the hidden pending row for exact retry; older providers have no pending state.
            if (Build.VERSION.SDK_INT < 29) runCatching { resolver.delete(uri, null, null) }
            throw e
        }
    }

    private fun process(source: File, processing: Event.PhotoProcessing, target: File) {
        var ownedBitmap: Bitmap? = null
        fun own(bitmap: Bitmap): Bitmap {
            val previous = ownedBitmap
            ownedBitmap = bitmap
            if (previous !== bitmap) previous?.recycle()
            return bitmap
        }
        try {
            val transform = source.inputStream().use { ExifUtils.getTransform(it) }
            val rawBitmap = BitmapFactory.decodeFile(source.absolutePath)
                ?: throw IOException("Invalid captured JPEG")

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

            target.outputStream().use { output ->
                if (!outputBitmap.compress(Bitmap.CompressFormat.JPEG, 95, output)) {
                    throw IOException("Could not encode processed photo")
                }
                output.fd.sync()
            }
            // Keep capture date, camera metadata and requested geotag, never stale orientation.
            val originalExif = ExifInterface(source.absolutePath)
            val finalExif = ExifInterface(target.absolutePath)
            for (tag in arrayOf(ExifInterface.TAG_DATETIME, ExifInterface.TAG_DATETIME_ORIGINAL,
                ExifInterface.TAG_DATETIME_DIGITIZED, ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL,
                ExifInterface.TAG_F_NUMBER, ExifInterface.TAG_EXPOSURE_TIME,
                ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, ExifInterface.TAG_FOCAL_LENGTH)) {
                originalExif.getAttribute(tag)?.let { finalExif.setAttribute(tag, it) }
            }
            originalExif.latLong?.let { finalExif.setLatLong(it[0], it[1]) }
            finalExif.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
            finalExif.saveAttributes()
        } finally {
            ownedBitmap?.recycle()
        }
    }

}
