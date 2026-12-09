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
import android.media.MediaScannerConnection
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
 * inside the "Pictures/LibreCam" folder without requiring broad storage permissions on Android 10+.
 */
class PhotoStorageManager(private val context: Context) {

  companion object {
    const val ALBUM_FOLDER = "LibreCam"
    // Photos taken before the rename live here; keep showing them in the quick gallery.
    private const val LEGACY_ALBUM_FOLDER = "CameraMinimal"
    private const val FILE_PREFIX = "LC_"
    private const val MIME_JPEG = "image/jpeg"
    private const val MIME_DNG = "image/x-adobe-dng"
    const val INSTAGRAM_FOLDER = "Instagram"
    private const val IG_WIDTH = 1080
    private const val IG_MAX_RATIO_TALL = 1.25f // 4:5 portrait
    private const val IG_MAX_RATIO_WIDE = 1.91f // 1.91:1 landscape
    private const val IG_JPEG_QUALITY = 92
  }

  private fun createTimestampName(): String =
    FILE_PREFIX + SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())

  /**
   * Builds OutputFileOptions targeting MediaStore Pictures/LibreCam on API 29+,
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

  /** Android 9 and below save plain files: ask the media scanner so the photo shows in the system gallery. */
  private fun scanLegacyFile(uri: Uri) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return
    val path = uri.takeIf { it.scheme == "file" }?.path ?: return
    runCatching { MediaScannerConnection.scanFile(context, arrayOf(path), null, null) }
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
              scanLegacyFile(savedUri)
              // takePicture(raw, jpeg) reports each file separately: wait for the JPEG one.
              val isDng =
                context.contentResolver.getType(savedUri)?.contains("dng", ignoreCase = true) == true ||
                  savedUri.toString().endsWith(".dng", ignoreCase = true)
              if (isDng) return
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
              scanLegacyFile(savedUri)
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
   * framing clamped to Instagram's 4:5 .. 1.91:1 limits, JPEG quality 92.
   * Uploading at exactly 1080 px avoids Instagram's own resize, the main cause of soft photos.
   * Returns null when the copy could not be made (the original is never touched).
   */
  suspend fun createInstagramCopy(source: Uri, baseName: String? = null): Uri? =
    withContext(Dispatchers.IO) {
      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@withContext null
      val resolver = context.contentResolver
      var bitmap: Bitmap? = null
      var target: Uri? = null
      var success = false

      fun swap(next: Bitmap) {
        val old = bitmap
        bitmap = next
        if (old != null && old !== next && !old.isRecycled) old.recycle()
      }

      try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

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
        val decoded =
          resolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
            ?: return@withContext null
        bitmap = decoded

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
          ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.setRotate(90f)
            matrix.postScale(-1f, 1f)
          }
          ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.setRotate(-90f)
            matrix.postScale(-1f, 1f)
          }
        }
        if (!matrix.isIdentity) {
          val b = bitmap!!
          swap(Bitmap.createBitmap(b, 0, 0, b.width, b.height, matrix, true))
        }

        // Clamp the aspect ratio to what Instagram accepts without its own cropping.
        run {
          val b = bitmap!!
          val ratio = b.height.toFloat() / b.width.toFloat()
          if (ratio > IG_MAX_RATIO_TALL) {
            val newH = (b.width * IG_MAX_RATIO_TALL).toInt()
            swap(Bitmap.createBitmap(b, 0, (b.height - newH) / 2, b.width, newH))
          } else if (1f / ratio > IG_MAX_RATIO_WIDE) {
            val newW = (b.height * IG_MAX_RATIO_WIDE).toInt()
            swap(Bitmap.createBitmap(b, (b.width - newW) / 2, 0, newW, b.height))
          }
        }

        // Downscale in halving steps, then to exactly 1080 px: avoids aliasing on 12-50 MP photos.
        while (bitmap!!.width / 2 >= IG_WIDTH) {
          val b = bitmap!!
          swap(Bitmap.createScaledBitmap(b, b.width / 2, b.height / 2, true))
        }
        if (bitmap!!.width > IG_WIDTH) {
          val b = bitmap!!
          swap(
            Bitmap.createScaledBitmap(b, IG_WIDTH, (b.height * IG_WIDTH.toFloat() / b.width).toInt(), true)
          )
        }

        val name = (baseName ?: createTimestampName()) + "_IG.jpg"
        val values =
          ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, MIME_JPEG)
            put(
              MediaStore.MediaColumns.RELATIVE_PATH,
              "${Environment.DIRECTORY_PICTURES}/$ALBUM_FOLDER/$INSTAGRAM_FOLDER",
            )
            put(MediaStore.Images.Media.DATE_TAKEN, System.currentTimeMillis())
            put(MediaStore.MediaColumns.IS_PENDING, 1)
          }
        target =
          resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return@withContext null
        val ok =
          resolver.openOutputStream(target!!)?.use {
            bitmap!!.compress(Bitmap.CompressFormat.JPEG, IG_JPEG_QUALITY, it)
          } == true
        if (!ok) return@withContext null
        resolver.update(
          target!!,
          ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
          null,
          null,
        )
        success = true
        target
      } catch (e: Throwable) {
        // Includes OutOfMemoryError: report as failure instead of crashing the capture flow.
        android.util.Log.w("PhotoStorage", "Instagram copy failed", e)
        null
      } finally {
        if (!success) target?.let { runCatching { resolver.delete(it, null, null) } }
        bitmap?.let { if (!it.isRecycled) it.recycle() }
      }
    }

  /**
   * Queries recent photos created by LibreCam in Pictures/LibreCam.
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
      val path = MediaStore.Images.Media.RELATIVE_PATH
      val selection =
        "($path LIKE ? OR $path LIKE ?) AND $path NOT LIKE ? AND $path NOT LIKE ?"
      val selectionArgs =
        arrayOf(
          "%$ALBUM_FOLDER%",
          "%$LEGACY_ALBUM_FOLDER%",
          "%$ALBUM_FOLDER/$INSTAGRAM_FOLDER%",
          "%$LEGACY_ALBUM_FOLDER/$INSTAGRAM_FOLDER%",
        )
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
