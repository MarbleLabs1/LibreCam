package com.example.image

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executor
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class SavedPhoto(
  val uri: Uri,
  val displayName: String,
  val isRawPaired: Boolean = false,
  val timestampMillis: Long = System.currentTimeMillis(),
)

/**
 * Handles saving high-quality JPEG and optional DNG (RAW) captures to MediaStore
 * inside the "Pictures/CameraMinimal" folder without requiring broad storage permissions on Android 10+.
 */
class PhotoStorageManager(private val context: Context) {

  companion object {
    const val ALBUM_FOLDER = "CameraMinimal"
    private const val FILE_PREFIX = "CM_"
    private const val MIME_JPEG = "image/jpeg"
    private const val MIME_DNG = "image/x-adobe-dng"
  }

  private fun createTimestampName(): String =
    FILE_PREFIX + SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())

  /**
   * Builds OutputFileOptions targeting MediaStore Pictures/CameraMinimal on API 29+,
   * or app/public Pictures directory on API 24-28.
   */
  fun createJpegOutputOptions(
    name: String = createTimestampName(),
    hasLegacyWritePermission: Boolean,
  ): Pair<ImageCapture.OutputFileOptions, Uri?> {
    val fileName = "$name.jpg"
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val values =
        ContentValues().apply {
          put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
          put(MediaStore.MediaColumns.MIME_TYPE, MIME_JPEG)
          put(
            MediaStore.MediaColumns.RELATIVE_PATH,
            "${Environment.DIRECTORY_PICTURES}/$ALBUM_FOLDER",
          )
        }
      val options =
        ImageCapture.OutputFileOptions.Builder(
          context.contentResolver,
          MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
          values,
        )
          .build()
      options to null
    } else {
      val dir = resolveLegacyDirectory(hasLegacyWritePermission)
      val file = File(dir, fileName)
      val options = ImageCapture.OutputFileOptions.Builder(file).build()
      options to Uri.fromFile(file)
    }
  }

  fun createRawOutputOptions(
    name: String = createTimestampName(),
    hasLegacyWritePermission: Boolean,
  ): ImageCapture.OutputFileOptions {
    val fileName = "$name.dng"
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val values =
        ContentValues().apply {
          put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
          put(MediaStore.MediaColumns.MIME_TYPE, MIME_DNG)
          put(
            MediaStore.MediaColumns.RELATIVE_PATH,
            "${Environment.DIRECTORY_PICTURES}/$ALBUM_FOLDER",
          )
        }
      ImageCapture.OutputFileOptions.Builder(
        context.contentResolver,
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
        values,
      )
        .build()
    } else {
      val dir = resolveLegacyDirectory(hasLegacyWritePermission)
      ImageCapture.OutputFileOptions.Builder(File(dir, fileName)).build()
    }
  }

  @Suppress("DEPRECATION")
  private fun resolveLegacyDirectory(hasLegacyWritePermission: Boolean): File {
    val baseDir =
      if (hasLegacyWritePermission) {
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
      } else {
        context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir
      }
    val albumDir = File(baseDir, ALBUM_FOLDER)
    if (!albumDir.exists()) {
      albumDir.mkdirs()
    }
    return albumDir
  }

  /**
   * Captures a high-quality JPEG (and optional DNG when rawSupportedAndEnabled is true).
   */
  suspend fun capturePhoto(
    imageCapture: ImageCapture,
    executor: Executor,
    rawSupportedAndEnabled: Boolean,
    hasLegacyWritePermission: Boolean,
  ): SavedPhoto {
    val baseName = createTimestampName()
    val (jpegOptions, fallbackUri) =
      createJpegOutputOptions(name = baseName, hasLegacyWritePermission = hasLegacyWritePermission)

    if (rawSupportedAndEnabled) {
      val rawOptions =
        createRawOutputOptions(name = baseName, hasLegacyWritePermission = hasLegacyWritePermission)
      return suspendCancellableCoroutine { continuation ->
        imageCapture.takePicture(
          rawOptions,
          jpegOptions,
          executor,
          object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
              val savedUri = outputFileResults.savedUri ?: fallbackUri ?: Uri.EMPTY
              if (continuation.isActive) {
                continuation.resume(
                  SavedPhoto(uri = savedUri, displayName = "$baseName.jpg", isRawPaired = true)
                )
              }
            }

            override fun onError(exception: ImageCaptureException) {
              if (continuation.isActive) {
                continuation.resumeWithException(exception)
              }
            }
          },
        )
      }
    }

    return suspendCancellableCoroutine { continuation ->
      imageCapture.takePicture(
        jpegOptions,
        executor,
        object : ImageCapture.OnImageSavedCallback {
          override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
            val savedUri = outputFileResults.savedUri ?: fallbackUri ?: Uri.EMPTY
            if (continuation.isActive) {
              continuation.resume(
                SavedPhoto(uri = savedUri, displayName = "$baseName.jpg", isRawPaired = false)
              )
            }
          }

          override fun onError(exception: ImageCaptureException) {
            if (continuation.isActive) {
              continuation.resumeWithException(exception)
            }
          }
        },
      )
    }
  }

  /**
   * Queries recent photos created by Camera Minimal in Pictures/CameraMinimal.
   * On Android 10+, scoped storage grants automatic read access to media owned by this app.
   */
  suspend fun loadOwnedRecentPhotos(limit: Int = 20): List<SavedPhoto> =
    withContext(Dispatchers.IO) {
      val results = mutableListOf<SavedPhoto>()
      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        return@withContext results
      }
      val resolver: ContentResolver = context.contentResolver
      val projection =
        arrayOf(
          MediaStore.Images.Media._ID,
          MediaStore.Images.Media.DISPLAY_NAME,
          MediaStore.Images.Media.DATE_ADDED,
          MediaStore.Images.Media.MIME_TYPE,
        )
      val selection = "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?"
      val selectionArgs = arrayOf("%$ALBUM_FOLDER%")
      val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"

      runCatching {
        resolver
          .query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            sortOrder,
          )
          ?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
            while (cursor.moveToNext() && results.size < limit) {
              val id = cursor.getLong(idCol)
              val name = cursor.getString(nameCol) ?: "Foto"
              val mime = cursor.getString(mimeCol) ?: ""
              if (mime.equals(MIME_DNG, ignoreCase = true)) continue
              val dateSec = cursor.getLong(dateCol)
              val uri =
                ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
              results.add(
                SavedPhoto(
                  uri = uri,
                  displayName = name,
                  isRawPaired = false,
                  timestampMillis = dateSec * 1000L,
                )
              )
            }
          }
      }
      results
    }
}
