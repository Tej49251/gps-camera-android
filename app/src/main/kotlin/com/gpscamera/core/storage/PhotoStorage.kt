package com.gpscamera.core.storage

import android.Manifest
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.gpscamera.core.metadata.ExifMetadataManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface StorageSaveResult {
    data class Success(val uri: Uri, val displayName: String) : StorageSaveResult
    data object LegacyStoragePermissionRequired : StorageSaveResult
    data class Error(val message: String) : StorageSaveResult
}

object PhotoStorage {
    const val ALBUM_FOLDER_NAME = "GPS Camera"
    private const val SHARE_SUBDIR = "share"
    private const val COPY_BUFFER_BYTES = 16 * 1024

    fun needsLegacyWritePermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return false
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) != PackageManager.PERMISSION_GRANTED
    }

    fun buildPhotoDisplayName(captureTimeMillis: Long, suffix: String = ""): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date(captureTimeMillis))
        return "IMG_${stamp}$suffix.jpg"
    }

    suspend fun saveJpegToMediaStore(
        context: Context,
        sourceJpegFile: File,
        captureTimeMillis: Long,
        filenameSuffix: String = ""
    ): StorageSaveResult = withContext(Dispatchers.IO) {
        if (!sourceJpegFile.exists() || sourceJpegFile.length() == 0L) {
            return@withContext StorageSaveResult.Error("Captured photo file is missing or empty.")
        }

        if (needsLegacyWritePermission(context)) {
            return@withContext StorageSaveResult.LegacyStoragePermissionRequired
        }

        val displayName = buildPhotoDisplayName(captureTimeMillis, filenameSuffix)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveScopedMediaStore(context, sourceJpegFile, displayName, captureTimeMillis)
        } else {
            saveLegacyMediaStore(context, sourceJpegFile, displayName, captureTimeMillis)
        }
    }

    private fun saveScopedMediaStore(
        context: Context,
        sourceJpegFile: File,
        displayName: String,
        captureTimeMillis: Long
    ): StorageSaveResult {
        val resolver = context.contentResolver
        val relativePath = "${Environment.DIRECTORY_PICTURES}/$ALBUM_FOLDER_NAME"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, relativePath)
            put(MediaStore.Images.Media.DATE_TAKEN, captureTimeMillis)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }

        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return StorageSaveResult.Error("Unable to create MediaStore entry.")

        return try {
            val outStream = resolver.openOutputStream(uri)
                ?: throw IOException("Failed to open MediaStore output stream.")
            outStream.use { output ->
                sourceJpegFile.inputStream().use { input ->
                    input.copyTo(output, COPY_BUFFER_BYTES)
                }
            }
            val publishValues = ContentValues().apply {
                put(MediaStore.Images.Media.IS_PENDING, 0)
            }
            resolver.update(uri, publishValues, null, null)
            StorageSaveResult.Success(uri = uri, displayName = displayName)
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            StorageSaveResult.Error("Failed to save photo: ${t.message ?: "Storage error"}")
        }
    }

    @Suppress("DEPRECATION")
    private fun saveLegacyMediaStore(
        context: Context,
        sourceJpegFile: File,
        displayName: String,
        captureTimeMillis: Long
    ): StorageSaveResult {
        val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        val albumDir = File(picturesDir, ALBUM_FOLDER_NAME)
        if (!albumDir.exists() && !albumDir.mkdirs()) {
            return StorageSaveResult.Error("Unable to create $ALBUM_FOLDER_NAME directory.")
        }

        val destFile = File(albumDir, displayName)
        return try {
            destFile.outputStream().use { output ->
                sourceJpegFile.inputStream().use { input ->
                    input.copyTo(output, COPY_BUFFER_BYTES)
                }
            }
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.DATE_TAKEN, captureTimeMillis)
                put(MediaStore.Images.Media.DATA, destFile.absolutePath)
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return StorageSaveResult.Error("Unable to register photo in MediaStore.")
            StorageSaveResult.Success(uri = uri, displayName = displayName)
        } catch (t: Throwable) {
            runCatching { destFile.delete() }
            StorageSaveResult.Error("Failed to save photo: ${t.message ?: "Storage error"}")
        }
    }

    fun buildViewIntent(photoUri: Uri): Intent =
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(photoUri, "image/jpeg")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

    suspend fun prepareShareIntent(
        context: Context,
        photoUri: Uri,
        stripGpsMetadata: Boolean
    ): Intent? = withContext(Dispatchers.IO) {
        val shareUri = if (stripGpsMetadata) {
            createMetadataStrippedShareUri(context, photoUri) ?: return@withContext null
        } else {
            clearShareCache(context)
            photoUri
        }

        Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, shareUri)
            clipData = ClipData.newRawUri("Photo", shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun clearShareCache(context: Context) {
        val shareDir = File(context.cacheDir, SHARE_SUBDIR)
        if (shareDir.exists()) {
            shareDir.listFiles()?.forEach { file -> runCatching { file.delete() } }
        }
    }

    private fun createMetadataStrippedShareUri(context: Context, sourceUri: Uri): Uri? {
        clearShareCache(context)
        val shareDir = File(context.cacheDir, SHARE_SUBDIR).apply { mkdirs() }
        val shareFile = File(shareDir, "share_${System.currentTimeMillis()}.jpg")

        return try {
            val input = context.contentResolver.openInputStream(sourceUri) ?: return null
            input.use { stream ->
                shareFile.outputStream().use { output ->
                    stream.copyTo(output, COPY_BUFFER_BYTES)
                }
            }
            ExifMetadataManager.stripGpsMetadata(shareFile)
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                shareFile
            )
        } catch (_: Throwable) {
            runCatching { shareFile.delete() }
            null
        }
    }
}
