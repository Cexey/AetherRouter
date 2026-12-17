package com.example.ui.components

import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.ImageLoader
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.data.model.InlineMediaAsset
import com.example.data.model.MediaAssetKind
import java.io.File

/**
 * Renders returned image and video URLs (or cached MCP media blocks) inline inside chat bubbles
 * with embedded Jetpack Media3 ExoPlayer video playback, tap-to-zoom image preview,
 * and zero-permission MediaStore Save buttons.
 */
@Composable
fun InlineMediaAssetsGallery(
    assets: List<InlineMediaAsset>,
    imageLoader: ImageLoader,
    savingMediaIds: Set<String>,
    onSaveAsset: (InlineMediaAsset) -> Unit,
    onOpenLink: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var previewImageAsset by remember { mutableStateOf<InlineMediaAsset?>(null) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        assets.forEach { asset ->
            val isSaving = asset.id in savingMediaIds
            when (asset.kind) {
                MediaAssetKind.IMAGE -> InlineImageAssetCard(
                    asset = asset,
                    imageLoader = imageLoader,
                    isSaving = isSaving,
                    onClickPreview = { previewImageAsset = asset },
                    onSave = { onSaveAsset(asset) },
                    onOpenLink = onOpenLink,
                )
                MediaAssetKind.VIDEO -> InlineVideoPlayerCard(
                    asset = asset,
                    isSaving = isSaving,
                    onSave = { onSaveAsset(asset) },
                    onOpenLink = onOpenLink,
                )
            }
        }
    }

    val lightbox = previewImageAsset
    if (lightbox != null) {
        InlineImageLightboxDialog(
            asset = lightbox,
            imageLoader = imageLoader,
            isSaving = lightbox.id in savingMediaIds,
            onSave = { onSaveAsset(lightbox) },
            onDismiss = { previewImageAsset = null },
        )
    }
}

@Composable
private fun InlineImageAssetCard(
    asset: InlineMediaAsset,
    imageLoader: ImageLoader,
    isSaving: Boolean,
    onClickPreview: () -> Unit,
    onSave: () -> Unit,
    onOpenLink: (String) -> Unit,
) {
    val context = LocalContext.current
    val modelData: Any = remember(asset.localFilePath, asset.url) {
        val f = asset.localFilePath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }
        f ?: asset.url
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = aetherCardBorder(),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("inline_image_card_${asset.id}"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 160.dp, max = 340.dp)
                    .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .clickable(onClick = onClickPreview),
                contentAlignment = Alignment.Center,
            ) {
                SubcomposeAsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(modelData)
                        .crossfade(true)
                        .build(),
                    imageLoader = imageLoader,
                    contentDescription = asset.title.ifBlank { "Returned image" },
                    contentScale = ContentScale.Crop,
                    loading = {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 10f),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                        }
                    },
                    error = {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Preview unavailable — tap Save or Open Link",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 160.dp, max = 340.dp),
                )
            }

            InlineMediaActionFooter(
                title = asset.title.ifBlank { "Generated Image" },
                badgeText = asset.sourceToolName.ifBlank { "Image" },
                url = asset.url,
                isSaving = isSaving,
                onSave = onSave,
                onOpenLink = onOpenLink,
                saveTestTag = "save_media_button_${asset.id}",
            )
        }
    }
}

@Composable
private fun InlineVideoPlayerCard(
    asset: InlineMediaAsset,
    isSaving: Boolean,
    onSave: () -> Unit,
    onOpenLink: (String) -> Unit,
) {
    var playerActivated by remember(asset.id) { mutableStateOf(false) }
    var isMuted by remember(asset.id) { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = aetherCardBorder(),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("inline_video_card_${asset.id}"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                    .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                if (!playerActivated) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable { playerActivated = true }
                            .padding(16.dp)
                            .testTag("play_inline_video_${asset.id}"),
                    ) {
                        Spacer(modifier = Modifier.weight(1f))
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
                            modifier = Modifier.size(56.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.PlayArrow,
                                    contentDescription = "Play embedded video",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(32.dp),
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Videocam,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "Tap to play inline video",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    }
                } else {
                    EmbeddedExoPlayerSurface(
                        asset = asset,
                        isMuted = isMuted,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            InlineMediaActionFooter(
                title = asset.title.ifBlank { "Generated Video" },
                badgeText = asset.sourceToolName.ifBlank { "Video" },
                url = asset.url,
                isSaving = isSaving,
                onSave = onSave,
                onOpenLink = onOpenLink,
                saveTestTag = "save_media_button_${asset.id}",
                extraLeadingAction = if (playerActivated) {
                    {
                        IconButton(
                            onClick = { isMuted = !isMuted },
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("mute_video_button_${asset.id}"),
                        ) {
                            Icon(
                                imageVector = if (isMuted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
                                contentDescription = if (isMuted) "Unmute video" else "Mute video",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                } else null,
            )
        }
    }
}

@Composable
private fun EmbeddedExoPlayerSurface(
    asset: InlineMediaAsset,
    isMuted: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mediaUri = remember(asset.localFilePath, asset.url) {
        val local = asset.localFilePath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }
        if (local != null) Uri.fromFile(local) else Uri.parse(asset.url)
    }

    val exoPlayer = remember(mediaUri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(mediaUri))
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(exoPlayer, isMuted) {
        exoPlayer.volume = if (isMuted) 0f else 1f
        onDispose {}
    }

    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                exoPlayer.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            exoPlayer.release()
        }
    }

    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                player = exoPlayer
                useController = true
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
            }
        },
        update = { view ->
            if (view.player !== exoPlayer) {
                view.player = exoPlayer
            }
        },
        modifier = modifier,
    )
}

@Composable
private fun InlineMediaActionFooter(
    title: String,
    badgeText: String,
    url: String,
    isSaving: Boolean,
    onSave: () -> Unit,
    onOpenLink: (String) -> Unit,
    saveTestTag: String,
    extraLeadingAction: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        extraLeadingAction?.invoke()
        if (url.isNotBlank()) {
            IconButton(
                onClick = { onOpenLink(url) },
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.OpenInNew,
                    contentDescription = "Open media URL",
                    modifier = Modifier.size(17.dp),
                )
            }
        }
        OutlinedButton(
            onClick = onSave,
            enabled = !isSaving,
            colors = aetherSlateButtonColors(),
            border = aetherCardBorder(),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            modifier = Modifier.testTag(saveTestTag),
        ) {
            if (isSaving) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
            } else {
                Icon(
                    imageVector = Icons.Outlined.Download,
                    contentDescription = "Save to device",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp),
                )
            }
            Spacer(modifier = Modifier.width(5.dp))
            Text(if (isSaving) "Saving…" else "Save", style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun InlineImageLightboxDialog(
    asset: InlineMediaAsset,
    imageLoader: ImageLoader,
    isSaving: Boolean,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val modelData: Any = remember(asset.localFilePath, asset.url) {
        val f = asset.localFilePath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }
        f ?: asset.url
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = Color.Black.copy(alpha = 0.94f),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                SubcomposeAsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(modelData)
                        .crossfade(true)
                        .build(),
                    imageLoader = imageLoader,
                    contentDescription = asset.title.ifBlank { "Fullscreen media preview" },
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 12.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f)),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close preview",
                            tint = Color.White,
                        )
                    }
                    OutlinedButton(
                        onClick = onSave,
                        enabled = !isSaving,
                        modifier = Modifier.border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(999.dp)),
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Color.White)
                        } else {
                            Icon(Icons.Outlined.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isSaving) "Saving…" else "Save", color = Color.White)
                    }
                }
            }
        }
    }
}
