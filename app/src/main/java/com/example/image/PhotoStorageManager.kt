package com.example.image

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorSpace
import android.graphics.Matrix
import android.media.ExifInterface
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
    const val INSTAGRAM_FOLDER = "Instagram"
    private const val IG_WIDTH = 1080
    private const val IG_MAX_RATIO_TALL = 1.25f // 4:5 portrait
    private const val IG_MAX_RATIO_WIDE = 1.91f // 1.91:1 landscape
    private const val IG_JPEG_QUALITY = 90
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
   * Saves an Instagram-ready copy of [source]: upright (EXIF applied), sRGB, 1080 px wide,
   * framing clamped to Instagram's 4:5 .. 1.91:1 limits, JPEG quality 90.
   * Uploading at exactly 1080 px avoids Instagram's own resize, the main cause of soft photos.
   * Returns null on Android 9 and below (no scoped storage) or on failure; the original is untouched.
   */
  suspend fun createInstagramCopy(source: Uri): Uri? =
    withContext(Dispatchers.IO) {
      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@withContext null
      runCatching {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

        var sample = 1
        while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= IG_WIDTH) sample *= 2
        val decodeOpts =
          BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
              inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
            }
          }
        var bitmap =
          resolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
            ?: return@runCatching null

        val orientation =
          resolver.openInputStream(source)?.use {
            ExifInterface(it)
              .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
          } ?: ExifInterface.ORIENTATION_NORMAL
        val matrix = Matrix()
        when (orientation) {
          ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
          ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
          ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
          ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
          ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        }
        if (!matrix.isIdentity) {
          bitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }

        // Clamp the aspect ratio to what Instagram accepts without its own cropping.
        val ratio = bitmap.height.toFloat() / bitmap.width.toFloat()
        if (ratio > IG_MAX_RATIO_TALL) {
          val newH = (bitmap.width * IG_MAX_RATIO_TALL).toInt()
          bitmap = Bitmap.createBitmap(bitmap, 0, (bitmap.height - newH) / 2, bitmap.width, newH)
        } else if (1f / ratio > IG_MAX_RATIO_WIDE) {
          val newW = (bitmap.height * IG_MAX_RATIO_WIDE).toInt()
          bitmap = Bitmap.createBitmap(bitmap, (bitmap.width - newW) / 2, 0, newW, bitmap.height)
        }
        if (bitmap.width > IG_WIDTH) {
          val newH = (bitmap.height * IG_WIDTH.toFloat() / bitmap.width).toInt()
          bitmap = Bitmap.createScaledBitmap(bitmap, IG_WIDTH, newH, true)
        }

        val name = createTimestampName() + "_IG.jpg"
        val values =
          ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, MIME_JPEG)
            put(
              MediaStore.MediaColumns.RELATIVE_PATH,
              "${Environment.DIRECTORY_PICTURES}/$ALBUM_FOLDER/$INSTAGRAM_FOLDER",
            )
            put(MediaStore.MediaColumns.IS_PENDING, 1)
          }
        val target =
          resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return@runCatching null
        val ok =
          resolver.openOutputStream(target)?.use {
            bitmap.compress(Bitmap.CompressFormat.JPEG, IG_JPEG_QUALITY, it)
          } == true
        if (!ok) {
          resolver.delete(target, null, null)
          return@runCatching null
        }
        resolver.update(
          target,
          ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
          null,
          null,
        )
        target
      }.getOrNull()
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
      val selection =
        "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ? AND " +
          "${MediaStore.Images.Media.RELATIVE_PATH} NOT LIKE ?"
      val selectionArgs = arrayOf("%$ALBUM_FOLDER%", "%$ALBUM_FOLDER/$INSTAGRAM_FOLDER%")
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
