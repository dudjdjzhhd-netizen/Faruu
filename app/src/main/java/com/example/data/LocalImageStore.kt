package com.example.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Stores generated AI images locally in app storage (keeping Firestore documents tiny)
 * and saves/shares via scoped MediaStore + FileProvider with zero broad storage permissions.
 */
class LocalImageStore(private val context: Context) {

    private val imagesDir: File
        get() = File(context.filesDir, "faru_images").apply { if (!exists()) mkdirs() }

    private val shareCacheDir: File
        get() = File(context.cacheDir, "images").apply { if (!exists()) mkdirs() }

    suspend fun saveBitmapLocally(bitmap: Bitmap): String = withContext(Dispatchers.IO) {
        val fileName = "faru_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.png"
        val outFile = File(imagesDir, fileName)
        FileOutputStream(outFile).use { stream ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, stream)
        }
        fileName
    }

    suspend fun loadBitmap(fileName: String): Bitmap? = withContext(Dispatchers.IO) {
        val safeName = File(fileName).name
        val file = File(imagesDir, safeName)
        if (!file.exists()) return@withContext null
        BitmapFactory.decodeFile(file.absolutePath)
    }

    fun getLocalFile(fileName: String): File {
        val safeName = File(fileName).name
        return File(imagesDir, safeName)
    }

    fun deleteLocalFile(fileName: String) {
        val file = getLocalFile(fileName)
        if (file.exists()) {
            file.delete()
        }
    }

    suspend fun saveToGallery(bitmap: Bitmap, displayNamePrefix: String = "FaruAI"): Result<Uri> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val fileName = "${displayNamePrefix}_${System.currentTimeMillis()}.png"
                val contentValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/FaruAI")
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }
                }
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
                    ?: error("Could not create gallery entry.")
                resolver.openOutputStream(uri)?.use { stream ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                        error("Failed to encode PNG.")
                    }
                } ?: error("Could not open gallery output stream.")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    contentValues.clear()
                    contentValues.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(uri, contentValues, null, null)
                }
                uri
            }
        }

    suspend fun shareBitmap(bitmap: Bitmap, caption: String = "Created with FARU AI"): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val tempFile = File(shareCacheDir, "faru_share_${System.currentTimeMillis()}.png")
                FileOutputStream(tempFile).use { stream ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 95, stream)
                }
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    tempFile
                )
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TEXT, caption)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val chooser = Intent.createChooser(shareIntent, "Share with").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
            }
        }
}
