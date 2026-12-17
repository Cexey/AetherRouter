package com.example.ui.components

import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.MovieCreation
import androidx.compose.material.icons.outlined.OfflinePin
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.model.ActiveMediaGenerationJob
import com.example.data.model.CustomLlmProvider
import com.example.data.model.MediaAssetKind
import com.example.data.model.MediaCreation
import com.example.data.model.ModelInfo
import com.example.data.model.RestMediaConnector
import kotlinx.coroutines.delay
import java.io.File

private enum class MediaStudioFilter(val label: String) {
    ALL("All"),
    IMAGES("Images"),
    VIDEOS("Videos"),
    FAVORITES("Favorites"),
}

/**
 * Full-screen Media Creations Studio.
 * Stores persistent local auto-cached image & video creations independently of chat history,
 * supports zero-permission Photo Picker import, universal generation (Async REST Media Connectors,
 * OpenAI-compatible image endpoints, OpenRouter native image models), search/filtering/tags,
 * MediaStore save, FileProvider share, native Quick Visual Editor, and AI Edit / Animate handoff.
 */
@Composable
fun MediaCreationsStudioOverlay(
    creations: List<MediaCreation>,
    restMediaConnectors: List<RestMediaConnector>,
    customLlmProviders: List<CustomLlmProvider>,
    allModels: List<ModelInfo>,
    hasOpenRouterApiKey: Boolean,
    activeGenJob: ActiveMediaGenerationJob?,
    savingMediaIds: Set<String>,
    imageLoader: ImageLoader,
    onClose: () -> Unit,
    onImportLocalMedia: () -> Unit,
    onOpenConnectorsSettings: () -> Unit,
    onGenerateMedia: (
        sourceMode: String,
        targetId: String,
        modelId: String,
        prompt: String,
        negativePrompt: String,
        width: Int,
        height: Int,
        imageUrl: String,
        durationSeconds: Int,
    ) -> Unit,
    onCancelGeneration: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    onUpdateMetadata: (creationId: String, title: String, prompt: String, notes: String, collectionTag: String) -> Unit,
    onDeleteCreation: (MediaCreation) -> Unit,
    onSaveToGallery: (MediaCreation) -> Unit,
    onShareCreation: (MediaCreation) -> Unit,
    onOpenVisualEditor: (MediaCreation) -> Unit,
    onRunAiEditViaProvider: (creation: MediaCreation, providerId: String, modelId: String, editPrompt: String) -> Unit,
    onHandoffToChat: (creation: MediaCreation, animateToVideo: Boolean) -> Unit,
) {
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(MediaStudioFilter.ALL) }
    var selectedTag by remember { mutableStateOf<String?>(null) }
    var selectedCreationId by remember { mutableStateOf<String?>(null) }
    var showGenerateDialog by remember { mutableStateOf(false) }

    val selectedCreation = remember(creations, selectedCreationId) {
        selectedCreationId?.let { id -> creations.firstOrNull { it.id == id } }
    }

    BackHandler {
        when {
            selectedCreation != null -> selectedCreationId = null
            showGenerateDialog -> showGenerateDialog = false
            else -> onClose()
        }
    }

    val collectionTags = remember(creations) {
        creations.map { it.collectionTag.trim().ifBlank { "Uncategorized" } }
            .distinct()
            .sorted()
    }

    val filteredCreations = remember(creations, searchQuery, activeFilter, selectedTag) {
        val q = searchQuery.trim().lowercase()
        creations.filter { item ->
            val kindOk = when (activeFilter) {
                MediaStudioFilter.ALL -> true
                MediaStudioFilter.IMAGES -> item.kind == MediaAssetKind.IMAGE
                MediaStudioFilter.VIDEOS -> item.kind == MediaAssetKind.VIDEO
                MediaStudioFilter.FAVORITES -> item.isFavorite
            }
            val tagOk = selectedTag == null || item.collectionTag.equals(selectedTag, ignoreCase = true)
            val searchOk = q.isEmpty() ||
                item.title.lowercase().contains(q) ||
                item.prompt.lowercase().contains(q) ||
                item.notes.lowercase().contains(q) ||
                item.sourceLabel.lowercase().contains(q) ||
                item.collectionTag.lowercase().contains(q)
            kindOk && tagOk && searchOk
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxSize()
            .testTag("media_creations_studio_overlay"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
        ) {
            // Top Header
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
            ) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.testTag("media_studio_close_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Close Media Studio")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Media Creations Studio",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${creations.size} saved • Auto-cached locally",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }
                        IconButton(
                            onClick = onImportLocalMedia,
                            modifier = Modifier.testTag("media_studio_import_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AddPhotoAlternate,
                                contentDescription = "Import local photo or video",
                                tint = MaterialTheme.colorScheme.tertiary,
                            )
                        }
                        IconButton(
                            onClick = onOpenConnectorsSettings,
                            modifier = Modifier.testTag("media_studio_connectors_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = "Configure REST Media Connectors & Providers",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Button(
                            onClick = { showGenerateDialog = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("media_studio_generate_button"),
                        ) {
                            Icon(Icons.Outlined.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Generate")
                        }
                    }

                    // Search + Filter Chips
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search titles, prompts, notes, tags…") },
                            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = aetherTextFieldColors(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("media_studio_search_input"),
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            MediaStudioFilter.entries.forEach { filter ->
                                val selected = activeFilter == filter
                                FilterChip(
                                    selected = selected,
                                    onClick = { activeFilter = filter },
                                    colors = aetherFilterChipColors(),
                                    border = aetherFilterChipBorder(selected = selected),
                                    label = { Text(filter.label) },
                                    modifier = Modifier.testTag("media_filter_${filter.name.lowercase()}"),
                                )
                            }
                            if (collectionTags.size > 1) {
                                collectionTags.forEach { tag ->
                                    val isTagSelected = selectedTag == tag
                                    FilterChip(
                                        selected = isTagSelected,
                                        onClick = { selectedTag = if (isTagSelected) null else tag },
                                        colors = aetherFilterChipColors(),
                                        border = aetherFilterChipBorder(selected = isTagSelected),
                                        label = { Text("#$tag") },
                                    )
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }

            // Live Generation Job Progress Banner
            if (activeGenJob != null) {
                ActiveMediaGenerationBanner(
                    job = activeGenJob,
                    onCancel = onCancelGeneration,
                )
            }

            // Gallery Content
            if (filteredCreations.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PermMedia,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(48.dp),
                        )
                        Text(
                            text = if (creations.isEmpty()) {
                                "Your Creations Studio is ready"
                            } else {
                                "No creations match this filter"
                            },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            text = "Generate images or videos via any Async REST Media Connector, OpenAI-compatible image endpoint, OpenRouter image model, or MCP media tool — or import local media to edit and remix.",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { showGenerateDialog = true },
                                modifier = Modifier.testTag("media_studio_empty_generate_button"),
                            ) {
                                Icon(Icons.Outlined.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Generate Media")
                            }
                            OutlinedButton(
                                onClick = onImportLocalMedia,
                                colors = aetherSlateButtonColors(),
                                border = aetherCardBorder(),
                                modifier = Modifier.testTag("media_studio_empty_import_button"),
                            ) {
                                Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Import")
                            }
                        }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 156.dp),
                    contentPadding = PaddingValues(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    items(items = filteredCreations, key = { it.id }) { item ->
                        MediaCreationGridCard(
                            creation = item,
                            imageLoader = imageLoader,
                            onClick = { selectedCreationId = item.id },
                            onToggleFavorite = { onToggleFavorite(item.id) },
                        )
                    }
                }
            }
        }
    }

    if (selectedCreation != null) {
        MediaCreationDetailDialog(
            creation = selectedCreation,
            customLlmProviders = customLlmProviders,
            isSavingToGallery = selectedCreation.id in savingMediaIds,
            imageLoader = imageLoader,
            onDismiss = { selectedCreationId = null },
            onToggleFavorite = { onToggleFavorite(selectedCreation.id) },
            onUpdateMetadata = { title, prompt, notes, tag ->
                onUpdateMetadata(selectedCreation.id, title, prompt, notes, tag)
            },
            onSaveToGallery = { onSaveToGallery(selectedCreation) },
            onShare = { onShareCreation(selectedCreation) },
            onDelete = {
                selectedCreationId = null
                onDeleteCreation(selectedCreation)
            },
            onOpenVisualEditor = {
                selectedCreationId = null
                onOpenVisualEditor(selectedCreation)
            },
            onRunAiEditViaProvider = { providerId, modelId, editPrompt ->
                selectedCreationId = null
                onRunAiEditViaProvider(selectedCreation, providerId, modelId, editPrompt)
            },
            onHandoffToChat = { animateToVideo ->
                selectedCreationId = null
                onHandoffToChat(selectedCreation, animateToVideo)
            },
        )
    }

    if (showGenerateDialog) {
        GenerateMediaStudioDialog(
            restMediaConnectors = restMediaConnectors,
            customLlmProviders = customLlmProviders,
            allModels = allModels,
            hasOpenRouterApiKey = hasOpenRouterApiKey,
            onDismiss = { showGenerateDialog = false },
            onOpenConnectorsSettings = {
                showGenerateDialog = false
                onOpenConnectorsSettings()
            },
            onGenerate = { sourceMode, targetId, modelId, prompt, negPrompt, w, h, refUrl, dur ->
                showGenerateDialog = false
                onGenerateMedia(sourceMode, targetId, modelId, prompt, negPrompt, w, h, refUrl, dur)
            },
        )
    }
}

@Composable
private fun ActiveMediaGenerationBanner(
    job: ActiveMediaGenerationJob,
    onCancel: () -> Unit,
) {
    var elapsedSec by remember(job.id) { mutableIntStateOf(0) }
    LaunchedEffect(job.id) {
        while (true) {
            elapsedSec = ((System.currentTimeMillis() - job.startedAtMillis) / 1000L).toInt().coerceAtLeast(0)
            delay(500L)
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("media_studio_active_job_banner"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CircularProgressIndicator(
                strokeWidth = 2.5.dp,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(18.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${job.connectorName} • ${elapsedSec}s",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
                Text(
                    text = job.statusText,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f),
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            OutlinedButton(
                onClick = onCancel,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.45f)),
                modifier = Modifier.testTag("media_studio_cancel_job_button"),
            ) {
                Icon(
                    Icons.Outlined.Stop,
                    contentDescription = "Cancel media generation",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Cancel", color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
    }
}

@Composable
private fun MediaCreationGridCard(
    creation: MediaCreation,
    imageLoader: ImageLoader,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val context = LocalContext.current
    val modelData = remember(creation.localFilePath, creation.remoteUrl) { creation.displayModelSource() }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = aetherCardBorder(),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("media_creation_card_${creation.id}"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                contentAlignment = Alignment.Center,
            ) {
                if (creation.kind == MediaAssetKind.VIDEO) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF10131C)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                                modifier = Modifier.size(44.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Outlined.PlayArrow,
                                        contentDescription = "Play video creation",
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(26.dp),
                                    )
                                }
                            }
                            Text(
                                text = "VIDEO",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                        }
                    }
                } else {
                    SubcomposeAsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(modelData)
                            .crossfade(true)
                            .build(),
                        imageLoader = imageLoader,
                        contentDescription = creation.title,
                        contentScale = ContentScale.Crop,
                        loading = {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                            }
                        },
                        error = {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "Preview unavailable",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                )
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // Top-left local cache / video badges
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (creation.hasLocalCache) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.58f),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.OfflinePin,
                                contentDescription = "Cached locally",
                                tint = Color(0xFF4ADE80),
                                modifier = Modifier
                                    .padding(4.dp)
                                    .size(14.dp),
                            )
                        }
                    }
                    if (creation.kind == MediaAssetKind.VIDEO) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.Black.copy(alpha = 0.65f),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Videocam,
                                contentDescription = "Video",
                                tint = Color.White,
                                modifier = Modifier
                                    .padding(4.dp)
                                    .size(14.dp),
                            )
                        }
                    }
                }

                // Top-right favorite toggle
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(2.dp)
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f)),
                ) {
                    Icon(
                        imageVector = if (creation.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = if (creation.isFavorite) "Remove favorite" else "Mark favorite",
                        tint = if (creation.isFavorite) Color(0xFFFF4D6D) else Color.White,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = creation.title,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = buildString {
                        append(creation.sourceLabel.ifBlank { creation.collectionTag })
                        if (creation.width > 0 && creation.height > 0) {
                            append(" • ${creation.width}×${creation.height}")
                        }
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun MediaCreationDetailDialog(
    creation: MediaCreation,
    customLlmProviders: List<CustomLlmProvider>,
    isSavingToGallery: Boolean,
    imageLoader: ImageLoader,
    onDismiss: () -> Unit,
    onToggleFavorite: () -> Unit,
    onUpdateMetadata: (title: String, prompt: String, notes: String, collectionTag: String) -> Unit,
    onSaveToGallery: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onOpenVisualEditor: () -> Unit,
    onRunAiEditViaProvider: (providerId: String, modelId: String, editPrompt: String) -> Unit,
    onHandoffToChat: (animateToVideo: Boolean) -> Unit,
) {
    val context = LocalContext.current
    var titleDraft by remember(creation.id, creation.title) { mutableStateOf(creation.title) }
    var tagDraft by remember(creation.id, creation.collectionTag) { mutableStateOf(creation.collectionTag) }
    var promptDraft by remember(creation.id, creation.prompt) { mutableStateOf(creation.prompt) }
    var notesDraft by remember(creation.id, creation.notes) { mutableStateOf(creation.notes) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showAiEditSheet by remember { mutableStateOf(false) }
    var isMuted by remember(creation.id) { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier
                .fillMaxSize()
                .testTag("media_creation_detail_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Close detail")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = creation.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = buildString {
                                append(creation.sourceLabel.ifBlank { "Studio Creation" })
                                if (creation.hasLocalCache) append(" • Cached Offline")
                                if (creation.width > 0 && creation.height > 0) append(" • ${creation.width}×${creation.height}")
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            imageVector = if (creation.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (creation.isFavorite) Color(0xFFFF4D6D) else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { showDeleteConfirm = true }) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete creation",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .imePadding()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Media Preview Surface
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.Black,
                        border = aetherCardBorder(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 220.dp, max = 380.dp),
                    ) {
                        if (creation.kind == MediaAssetKind.VIDEO) {
                            Box(modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
                                StudioExoPlayerSurface(
                                    creation = creation,
                                    isMuted = isMuted,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                IconButton(
                                    onClick = { isMuted = !isMuted },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(8.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.55f)),
                                ) {
                                    Icon(
                                        imageVector = if (isMuted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
                                        contentDescription = if (isMuted) "Unmute" else "Mute",
                                        tint = Color.White,
                                    )
                                }
                            }
                        } else {
                            SubcomposeAsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(creation.displayModelSource())
                                    .crossfade(true)
                                    .build(),
                                imageLoader = imageLoader,
                                contentDescription = creation.title,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 220.dp, max = 380.dp),
                            )
                        }
                    }

                    // Primary Creative Action Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (creation.kind == MediaAssetKind.IMAGE) {
                            Button(
                                onClick = onOpenVisualEditor,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("detail_visual_edit_button"),
                            ) {
                                Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Visual Edit")
                            }
                            OutlinedButton(
                                onClick = { showAiEditSheet = true },
                                colors = aetherSlateButtonColors(),
                                border = aetherCardBorder(),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("detail_ai_edit_button"),
                            ) {
                                Icon(Icons.Outlined.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("AI Edit")
                            }
                            OutlinedButton(
                                onClick = { onHandoffToChat(true) },
                                colors = aetherSlateButtonColors(),
                                border = aetherCardBorder(),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("detail_animate_button"),
                            ) {
                                Icon(Icons.Outlined.MovieCreation, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Animate")
                            }
                        }
                        OutlinedButton(
                            onClick = onSaveToGallery,
                            enabled = !isSavingToGallery,
                            colors = aetherSlateButtonColors(),
                            border = aetherCardBorder(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("detail_save_gallery_button"),
                        ) {
                            if (isSavingToGallery) {
                                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                            } else {
                                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isSavingToGallery) "Saving…" else "Save")
                        }
                        OutlinedButton(
                            onClick = onShare,
                            colors = aetherSlateButtonColors(),
                            border = aetherCardBorder(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("detail_share_button"),
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Share")
                        }
                    }

                    // Editable Metadata Card
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = aetherCardBorder(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Details & Organization",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            )
                            OutlinedTextField(
                                value = titleDraft,
                                onValueChange = { titleDraft = it },
                                label = { Text("Title") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = aetherTextFieldColors(),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = tagDraft,
                                onValueChange = { tagDraft = it },
                                label = { Text("Collection / Tag") },
                                placeholder = { Text("e.g. Characters, Concept Art, Videos") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = aetherTextFieldColors(),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = promptDraft,
                                onValueChange = { promptDraft = it },
                                label = { Text("Prompt") },
                                minLines = 2,
                                maxLines = 6,
                                shape = RoundedCornerShape(12.dp),
                                colors = aetherTextFieldColors(),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = notesDraft,
                                onValueChange = { notesDraft = it },
                                label = { Text("Notes / Seed / Settings") },
                                minLines = 2,
                                maxLines = 5,
                                shape = RoundedCornerShape(12.dp),
                                colors = aetherTextFieldColors(),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Button(
                                onClick = {
                                    onUpdateMetadata(titleDraft, promptDraft, notesDraft, tagDraft)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("detail_save_metadata_button"),
                            ) {
                                Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Save Details")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("Delete Creation?") },
            text = { Text("Remove '${creation.title}' and its cached local file from Media Creations Studio?") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            },
        )
    }

    if (showAiEditSheet) {
        val enabledProviders = remember(customLlmProviders) { customLlmProviders.filter { it.isEnabled } }
        var selectedProviderId by remember(enabledProviders) {
            mutableStateOf(enabledProviders.firstOrNull()?.id.orEmpty())
        }
        var modelOverride by remember { mutableStateOf("") }
        var editPrompt by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAiEditSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("AI Edit & Remix") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .imePadding(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Send straight to Chat with your MCP / Media Tools enabled, or run a direct OpenAI-compatible /images/edits request.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                    Button(
                        onClick = {
                            showAiEditSheet = false
                            onHandoffToChat(false)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_edit_handoff_chat_button"),
                    ) {
                        Icon(Icons.Outlined.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Edit & Remix in Chat (Recommended)")
                    }

                    if (enabledProviders.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = "Or Direct OpenAI-Compatible Image Edit",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            enabledProviders.forEach { p ->
                                FilterChip(
                                    selected = selectedProviderId == p.id,
                                    onClick = { selectedProviderId = p.id },
                                    label = { Text(p.name) },
                                )
                            }
                        }
                        OutlinedTextField(
                            value = modelOverride,
                            onValueChange = { modelOverride = it },
                            label = { Text("Image Edit Model ID (optional)") },
                            placeholder = { Text("e.g. gpt-image-1") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = aetherTextFieldColors(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = editPrompt,
                            onValueChange = { editPrompt = it },
                            label = { Text("Edit Instructions") },
                            placeholder = { Text("Describe the changes to apply…") },
                            minLines = 2,
                            maxLines = 4,
                            shape = RoundedCornerShape(12.dp),
                            colors = aetherTextFieldColors(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            },
            confirmButton = {
                if (enabledProviders.isNotEmpty()) {
                    Button(
                        enabled = selectedProviderId.isNotBlank() && editPrompt.isNotBlank(),
                        onClick = {
                            showAiEditSheet = false
                            onRunAiEditViaProvider(selectedProviderId, modelOverride, editPrompt)
                        },
                    ) {
                        Text("Run Direct Edit")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showAiEditSheet = false }) { Text("Close") }
            },
        )
    }
}

@Composable
private fun StudioExoPlayerSurface(
    creation: MediaCreation,
    isMuted: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mediaUri = remember(creation.localFilePath, creation.remoteUrl) {
        val local = creation.localFilePath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }
        if (local != null) Uri.fromFile(local) else Uri.parse(creation.remoteUrl)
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
private fun GenerateMediaStudioDialog(
    restMediaConnectors: List<RestMediaConnector>,
    customLlmProviders: List<CustomLlmProvider>,
    allModels: List<ModelInfo>,
    hasOpenRouterApiKey: Boolean,
    onDismiss: () -> Unit,
    onOpenConnectorsSettings: () -> Unit,
    onGenerate: (
        sourceMode: String,
        targetId: String,
        modelId: String,
        prompt: String,
        negativePrompt: String,
        width: Int,
        height: Int,
        imageUrl: String,
        durationSeconds: Int,
    ) -> Unit,
) {
    val enabledConnectors = remember(restMediaConnectors) { restMediaConnectors.filter { it.isEnabled } }
    val enabledProviders = remember(customLlmProviders) { customLlmProviders.filter { it.isEnabled } }
    val openRouterImageModels = remember(allModels) {
        allModels.filter { it.providerId == "openrouter" && it.supportsImageOutput }
    }

    var sourceMode by remember {
        mutableStateOf(
            when {
                enabledConnectors.isNotEmpty() -> "rest_connector"
                enabledProviders.isNotEmpty() -> "openai_compat"
                else -> "openrouter_image"
            },
        )
    }
    var selectedConnectorId by remember(enabledConnectors) {
        mutableStateOf(enabledConnectors.firstOrNull()?.id.orEmpty())
    }
    var selectedProviderId by remember(enabledProviders) {
        mutableStateOf(enabledProviders.firstOrNull()?.id.orEmpty())
    }
    var modelId by remember(openRouterImageModels) {
        mutableStateOf(openRouterImageModels.firstOrNull()?.id ?: "google/gemini-2.5-flash-image-preview")
    }
    var prompt by remember { mutableStateOf("") }
    var negativePrompt by remember { mutableStateOf("") }
    var refImageUrl by remember { mutableStateOf("") }
    var durationSeconds by remember { mutableStateOf("5") }
    val sizePresets = remember {
        listOf(
            "1024×1024" to (1024 to 1024),
            "1024×1536" to (1024 to 1536),
            "1536×1024" to (1536 to 1024),
            "1280×720" to (1280 to 720),
            "720×1280" to (720 to 1280),
        )
    }
    var selectedSizeIndex by remember { mutableIntStateOf(0) }

    val canSubmit = prompt.isNotBlank() && when (sourceMode) {
        "rest_connector" -> selectedConnectorId.isNotBlank()
        "openai_compat" -> selectedProviderId.isNotBlank()
        else -> hasOpenRouterApiKey
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text("Generate Media") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Engine selector chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = sourceMode == "rest_connector",
                        onClick = { sourceMode = "rest_connector" },
                        label = { Text("REST Connector (${enabledConnectors.size})") },
                    )
                    FilterChip(
                        selected = sourceMode == "openai_compat",
                        onClick = { sourceMode = "openai_compat" },
                        label = { Text("OpenAI Image API (${enabledProviders.size})") },
                    )
                    FilterChip(
                        selected = sourceMode == "openrouter_image",
                        onClick = { sourceMode = "openrouter_image" },
                        label = { Text("OpenRouter Image") },
                    )
                }

                when (sourceMode) {
                    "rest_connector" -> {
                        if (enabledConnectors.isEmpty()) {
                            Text(
                                text = "No Async REST Media Connectors configured yet. Add any image/video platform endpoint in Vault & Connectors.",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                            OutlinedButton(
                                onClick = onOpenConnectorsSettings,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Configure REST Media Connector")
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                enabledConnectors.forEach { c ->
                                    FilterChip(
                                        selected = selectedConnectorId == c.id,
                                        onClick = {
                                            selectedConnectorId = c.id
                                            if (c.defaultModel.isNotBlank()) modelId = c.defaultModel
                                        },
                                        label = { Text("${c.name} (${c.mediaKind.label})") },
                                    )
                                }
                            }
                        }
                    }
                    "openai_compat" -> {
                        if (enabledProviders.isEmpty()) {
                            Text(
                                text = "No OpenAI-compatible custom providers enabled yet. Add one in Vault & Settings.",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                            OutlinedButton(
                                onClick = onOpenConnectorsSettings,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Configure Custom Provider")
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                enabledProviders.forEach { p ->
                                    FilterChip(
                                        selected = selectedProviderId == p.id,
                                        onClick = { selectedProviderId = p.id },
                                        label = { Text(p.name) },
                                    )
                                }
                            }
                        }
                    }
                    else -> {
                        if (!hasOpenRouterApiKey) {
                            Text(
                                text = "Configure your OpenRouter API key in Vault & Settings to use OpenRouter native image models.",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                            OutlinedButton(
                                onClick = onOpenConnectorsSettings,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Configure OpenRouter Key")
                            }
                        } else if (openRouterImageModels.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                openRouterImageModels.take(8).forEach { m ->
                                    FilterChip(
                                        selected = modelId == m.id,
                                        onClick = { modelId = m.id },
                                        label = { Text(m.name.take(26)) },
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text("Prompt") },
                    placeholder = { Text("Describe the image or video to generate…") },
                    minLines = 3,
                    maxLines = 6,
                    shape = RoundedCornerShape(12.dp),
                    colors = aetherTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("generate_media_prompt_input"),
                )

                OutlinedTextField(
                    value = modelId,
                    onValueChange = { modelId = it },
                    label = { Text("Model ID / Checkpoint / URN (optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = aetherTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )

                // Resolution Presets
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    sizePresets.forEachIndexed { idx, (label, _) ->
                        FilterChip(
                            selected = selectedSizeIndex == idx,
                            onClick = { selectedSizeIndex = idx },
                            label = { Text(label) },
                        )
                    }
                }

                if (sourceMode == "rest_connector") {
                    OutlinedTextField(
                        value = negativePrompt,
                        onValueChange = { negativePrompt = it },
                        label = { Text("Negative Prompt (optional)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = aetherTextFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = refImageUrl,
                        onValueChange = { refImageUrl = it },
                        label = { Text("Reference Image URL for img2img / img2vid (optional)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = aetherTextFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = durationSeconds,
                        onValueChange = { durationSeconds = it.filter(Char::isDigit).take(2) },
                        label = { Text("Duration seconds (video connectors)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = aetherTextFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = canSubmit,
                onClick = {
                    val (w, h) = sizePresets[selectedSizeIndex].second
                    val targetId = when (sourceMode) {
                        "rest_connector" -> selectedConnectorId
                        "openai_compat" -> selectedProviderId
                        else -> "openrouter"
                    }
                    onGenerate(
                        sourceMode,
                        targetId,
                        modelId,
                        prompt,
                        negativePrompt,
                        w,
                        h,
                        refImageUrl,
                        durationSeconds.toIntOrNull()?.coerceIn(1, 30) ?: 5,
                    )
                },
                modifier = Modifier.testTag("generate_media_submit_button"),
            ) {
                Text("Generate")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
