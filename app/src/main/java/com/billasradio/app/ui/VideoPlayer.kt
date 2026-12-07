package com.billasradio.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.billasradio.app.R

@UnstableApi
@Composable
fun VideoPlayerSurface(
    player: Player?,
    modifier: Modifier = Modifier,
    useController: Boolean = true,
    showBuffering: Boolean = true,
    carUxRestricted: Boolean = false,
    resizeMode: Int = AspectRatioFrameLayout.RESIZE_MODE_FIT
) {
    Box(
        modifier = modifier.background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        if (carUxRestricted) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.DirectionsCar,
                    contentDescription = stringResource(R.string.video_paused_driving),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.video_paused_driving),
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.video_paused_driving_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center
                )
            }
        } else {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        keepScreenOn = true
                        this.useController = useController
                        this.resizeMode = resizeMode
                        setShowBuffering(
                            if (showBuffering) PlayerView.SHOW_BUFFERING_WHEN_PLAYING
                            else PlayerView.SHOW_BUFFERING_NEVER
                        )
                        this.player = player
                    }
                },
                update = { view ->
                    if (view.player !== player) {
                        view.player = player
                    }
                    if (view.useController != useController) {
                        view.useController = useController
                    }
                    if (view.resizeMode != resizeMode) {
                        view.resizeMode = resizeMode
                    }
                },
                onRelease = { view ->
                    view.player = null
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

fun resolvePickedFileDisplayName(context: Context, uri: Uri): String? {
    return try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
    } catch (_: Exception) {
        null
    }?.substringBeforeLast(".")?.takeIf { it.isNotBlank() }
        ?: uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')?.takeIf { it.isNotBlank() }
}

@Composable
fun AddVideoOrStreamDialog(
    onDismiss: () -> Unit,
    onAdd: (name: String, url: String, artworkUrl: String, isLiveTv: Boolean, playImmediately: Boolean) -> Unit,
    onPickerError: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val pickerErrorMsg = stringResource(R.string.error_open_video_picker)
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var artworkUrl by remember { mutableStateOf("") }
    var isLiveTv by remember { mutableStateOf(true) }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
            url = uri.toString()
            if (name.isBlank()) {
                name = resolvePickedFileDisplayName(context, uri) ?: "Video"
            }
            isLiveTv = false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.LiveTv, contentDescription = null) },
        title = { Text(stringResource(R.string.add_video_dialog_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.add_video_name_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_media_name_input")
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { newUrl ->
                        url = newUrl
                        if (newUrl.isNotBlank()) {
                            isLiveTv = MediaUtils.isLikelyLiveStream(newUrl)
                        }
                    },
                    label = { Text(stringResource(R.string.add_video_url_label)) },
                    placeholder = { Text(stringResource(R.string.add_video_url_hint)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_media_url_input")
                )
                FilledTonalButton(
                    onClick = {
                        try {
                            videoPickerLauncher.launch(arrayOf("video/*"))
                        } catch (_: Exception) {
                            onPickerError(pickerErrorMsg)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pick_video_file_button")
                ) {
                    Icon(Icons.Default.VideoFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.add_video_pick_file))
                }
                OutlinedTextField(
                    value = artworkUrl,
                    onValueChange = { artworkUrl = it },
                    label = { Text(stringResource(R.string.add_video_artwork_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_media_artwork_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.add_video_is_live_tv),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Switch(
                        checked = isLiveTv,
                        onCheckedChange = { isLiveTv = it },
                        modifier = Modifier.testTag("add_media_live_tv_switch")
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = { onAdd(name, url, artworkUrl, isLiveTv, false) },
                    enabled = name.isNotBlank() && url.isNotBlank(),
                    modifier = Modifier.testTag("add_media_save_button")
                ) {
                    Text(stringResource(R.string.add_video_save_only))
                }
                Button(
                    onClick = { onAdd(name, url, artworkUrl, isLiveTv, true) },
                    enabled = name.isNotBlank() && url.isNotBlank(),
                    modifier = Modifier.testTag("add_media_confirm_button")
                ) {
                    Text(stringResource(R.string.add_video_add_and_play))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
