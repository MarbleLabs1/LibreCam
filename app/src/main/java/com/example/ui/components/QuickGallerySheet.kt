package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.image.SavedPhoto
import com.example.ui.theme.CameraBlack
import com.example.ui.theme.CameraSurfaceElevated
import com.example.ui.theme.FocusAmber
import com.example.ui.theme.PillScrim
import com.example.ui.theme.TextSecondary

/**
 * Full-screen minimalist gallery overlay for reviewing photos saved in CameraMinimal
 * and opening the system Gallery / Photo Picker without needing broad storage permissions.
 */
@Composable
fun QuickGallerySheet(
  photos: List<SavedPhoto>,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current

  val photoPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickVisualMedia(),
      onResult = { selectedUri ->
        if (selectedUri != null) {
          openUriInSystemViewer(context, selectedUri)
        }
      },
    )

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
  ) {
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(CameraBlack)
          .statusBarsPadding()
          .navigationBarsPadding()
    ) {
      if (photos.isEmpty()) {
        Column(
          modifier = Modifier.align(Alignment.Center).padding(24.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.PhotoLibrary,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(48.dp),
          )
          Text(
            text = stringResource(R.string.gallery_empty),
            style = MaterialTheme.typography.titleMedium,
          )
          Button(
            onClick = {
              photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
              )
            },
            colors = ButtonDefaults.buttonColors(containerColor = FocusAmber),
          ) {
            Text(text = stringResource(R.string.gallery_open_system))
          }
        }
      } else {
        val pagerState = rememberPagerState(pageCount = { photos.size })
        HorizontalPager(
          state = pagerState,
          modifier = Modifier.fillMaxSize(),
          key = { index -> photos.getOrNull(index)?.uri?.toString() ?: index },
        ) { page ->
          val item = photos[page]
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            AsyncImage(
              model = item.uri,
              contentDescription = item.displayName,
              contentScale = ContentScale.Fit,
              modifier = Modifier.fillMaxSize(),
            )
          }
        }

        val currentPhoto = photos.getOrNull(pagerState.currentPage)
        // Bottom metadata + Open in System Gallery action
        Row(
          modifier =
            Modifier.align(Alignment.BottomCenter)
              .fillMaxWidth()
              .padding(horizontal = 20.dp, vertical = 20.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(color = PillScrim, shape = RoundedCornerShape(12.dp)) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
              Text(
                text = currentPhoto?.displayName ?: stringResource(R.string.gallery_photo_title),
                style = MaterialTheme.typography.labelMedium,
              )
              Text(
                text =
                  if (currentPhoto?.isRawPaired == true) "Pictures/CameraMinimal • DNG + JPEG"
                  else "Pictures/CameraMinimal • JPEG",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
              )
            }
          }

          Button(
            onClick = {
              val uri = currentPhoto?.uri
              if (uri != null && uri != Uri.EMPTY) {
                openUriInSystemViewer(context, uri)
              } else {
                photoPickerLauncher.launch(
                  PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
              }
            },
            colors =
              ButtonDefaults.buttonColors(
                containerColor = CameraSurfaceElevated,
                contentColor = MaterialTheme.colorScheme.onSurface,
              ),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.size(6.dp))
            Text(text = stringResource(R.string.gallery_open_system))
          }
        }
      }

      // Close button top-left
      IconButton(
        onClick = onDismiss,
        modifier =
          Modifier.align(Alignment.TopStart)
            .padding(16.dp)
            .size(48.dp)
            .clip(CircleShape)
            .background(PillScrim)
            .testTag("close_gallery_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Close,
          contentDescription = stringResource(R.string.cd_close_panel),
          tint = MaterialTheme.colorScheme.onSurface,
        )
      }
    }
  }
}

private fun openUriInSystemViewer(context: android.content.Context, uri: Uri) {
  val viewIntent =
    Intent(Intent.ACTION_VIEW).apply {
      setDataAndType(uri, "image/*")
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
  runCatching { context.startActivity(viewIntent) }
    .onFailure {
      val fallback =
        Intent(Intent.ACTION_VIEW).apply {
          data = android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
      runCatching { context.startActivity(fallback) }
    }
}
