package com.example.utils

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

object ImageStorageManager {


    fun saveBitmapToInternal(context: Context, bitmap: Bitmap): String? = try {
        val directory = File(context.filesDir, "assets_3d").apply { mkdirs() }
        val file = File(directory, "asset_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        file.absolutePath
    } catch (_: Exception) { null }


    fun uriToBitmap(context: Context, uri: Uri, maxDimension: Int = 1024): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (maxOf(bounds.outWidth / (sample * 2), bounds.outHeight / (sample * 2)) >= maxDimension) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null
            val ratio = minOf(1f, maxDimension.toFloat() / maxOf(decoded.width, decoded.height))
            if (ratio >= 1f) decoded else Bitmap.createScaledBitmap(decoded, (decoded.width * ratio).toInt().coerceAtLeast(1), (decoded.height * ratio).toInt().coerceAtLeast(1), true).also { decoded.recycle() }
        } catch (_: Exception) { null }
    }

    fun deleteLocalAsset(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching { File(path).takeIf { it.isFile }?.delete() }
    }

    /**
     * Saves an image internal file to the device's public Gallery/Pictures directory.
     * Returns the Uri of the saved file if successful.
     */
    fun saveImageToGallery(context: Context, filePath: String): Uri? {
        val file = File(filePath)
        if (!file.exists()) return null

        val resolver = context.contentResolver
        val filename = "3D_Asset_${System.currentTimeMillis()}.png"
        
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/3DAssetGenerator")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }

        val imageUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues) ?: return null

        return try {
            resolver.openOutputStream(imageUri).use { outStream: OutputStream? ->
                if (outStream == null) return null
                file.inputStream().use { inputStream ->
                    inputStream.copyTo(outStream)
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                contentValues.clear()
                contentValues.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(imageUri, contentValues, null, null)
            }
            imageUri
        } catch (e: Exception) {
            e.printStackTrace()
            // Cleanup on error
            resolver.delete(imageUri, null, null)
            null
        }
    }
}
