package com.example.ui.components

import android.graphics.ColorMatrix as AndroidColorMatrix
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.data.model.ImageEditTransform
import com.example.data.model.MediaCreation
import kotlin.math.roundToInt

/**
 * Native on-device Quick Visual Image Editor for Media Creations Studio.
 * Performs live GPU preview (rotate, flip, aspect crop frame, brightness, contrast, saturation, warmth)
 * matching InlineMediaManager.applyVisualEditAndSave 1:1, and saves a lossless PNG edited copy.
 */
@Composable
fun QuickVisualEditorOverlay(
    creation: MediaCreation,
    isSaving: Boolean,
    imageLoader: ImageLoader,
    onClose: () -> Unit,
    onSaveEditedCopy: (MediaCreation, ImageEditTransform, Boolean) -> Unit,
) {
    val context = LocalContext.current
    var transform by remember(creation.id) { mutableStateOf(ImageEditTransform()) }
    var alsoSaveToGallery by remember(creation.id) { mutableStateOf(false) }

    BackHandler(enabled = !isSaving, onBack = onClose)

    val composeColorFilter = remember(
        transform.brightness,
        transform.contrast,
        transform.saturation,
        transform.warmth,
    ) {
        ColorFilter.colorMatrix(buildPreviewColorMatrix(transform))
    }

    val cropAspectRatio: Float? = remember(transform.aspectRatioPreset) {
        when (transform.aspectRatioPreset) {
            "1:1" -> 1f
            "4:5" -> 4f / 5f
            "16:9" -> 16f / 9f
            "9:16" -> 9f / 16f
            else -> null
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxSize()
            .testTag("quick_visual_editor_overlay"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IconButton(
                    onClick = onClose,
                    enabled = !isSaving,
                    modifier = Modifier.testTag("visual_editor_close_button"),
                ) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Cancel editing")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Quick Visual Editor",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = creation.title,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Button(
                    enabled = !isSaving,
                    onClick = { onSaveEditedCopy(creation, transform, alsoSaveToGallery) },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("visual_editor_save_button"),
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                    } else {
                        Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isSaving) "Saving…" else "Save Copy")
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Live GPU Preview Canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Color(0xFF0A0D14))
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                val frameModifier = if (cropAspectRatio != null) {
                    Modifier
                        .heightIn(max = 360.dp)
                        .aspectRatio(cropAspectRatio)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.85f), RoundedCornerShape(12.dp))
                } else {
                    Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(12.dp))
                }

                Box(
                    modifier = frameModifier,
                    contentAlignment = Alignment.Center,
                ) {
                    SubcomposeAsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(creation.displayModelSource())
                            .build(),
                        imageLoader = imageLoader,
                        contentDescription = "Live edit preview of ${creation.title}",
                        contentScale = if (cropAspectRatio != null) ContentScale.Crop else ContentScale.Fit,
                        colorFilter = composeColorFilter,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                rotationZ = transform.rotationDegrees.toFloat()
                                scaleX = if (transform.flipHorizontal) -1f else 1f
                                scaleY = if (transform.flipVertical) -1f else 1f
                            },
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Controls Panel
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 350.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Transform Buttons Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            transform = transform.copy(rotationDegrees = (transform.rotationDegrees + 90) % 360)
                        },
                        colors = aetherSlateButtonColors(),
                        border = aetherCardBorder(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("visual_editor_rotate_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.RotateRight, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Rotate 90°")
                    }
                    OutlinedButton(
                        onClick = { transform = transform.copy(flipHorizontal = !transform.flipHorizontal) },
                        colors = aetherSlateButtonColors(),
                        border = aetherCardBorder(selected = transform.flipHorizontal),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("visual_editor_flip_h_button"),
                    ) {
                        Icon(Icons.Outlined.Flip, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Flip H")
                    }
                    OutlinedButton(
                        onClick = { transform = transform.copy(flipVertical = !transform.flipVertical) },
                        colors = aetherSlateButtonColors(),
                        border = aetherCardBorder(selected = transform.flipVertical),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("visual_editor_flip_v_button"),
                    ) {
                        Icon(Icons.Outlined.Flip, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Flip V")
                    }
                    OutlinedButton(
                        enabled = !transform.isDefault,
                        onClick = { transform = ImageEditTransform() },
                        colors = aetherSlateButtonColors(),
                        border = aetherCardBorder(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("visual_editor_reset_button"),
                    ) {
                        Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reset")
                    }
                }

                // Crop Aspect Ratio Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf("free" to "Free", "1:1" to "1:1", "4:5" to "4:5", "16:9" to "16:9", "9:16" to "9:16")
                        .forEach { (key, label) ->
                            val selected = transform.aspectRatioPreset == key
                            FilterChip(
                                selected = selected,
                                onClick = { transform = transform.copy(aspectRatioPreset = key) },
                                colors = aetherFilterChipColors(),
                                border = aetherFilterChipBorder(selected = selected),
                                label = { Text(label) },
                            )
                        }
                }

                EditorSliderRow(
                    label = "Brightness",
                    valueText = transform.brightness.roundToInt().toString(),
                    value = transform.brightness,
                    valueRange = -100f..100f,
                    onValueChange = { transform = transform.copy(brightness = it) },
                )
                EditorSliderRow(
                    label = "Contrast",
                    valueText = "${(transform.contrast * 100).roundToInt()}%",
                    value = transform.contrast,
                    valueRange = 0.5f..1.8f,
                    onValueChange = { transform = transform.copy(contrast = it) },
                )
                EditorSliderRow(
                    label = "Saturation",
                    valueText = "${(transform.saturation * 100).roundToInt()}%",
                    value = transform.saturation,
                    valueRange = 0f..2f,
                    onValueChange = { transform = transform.copy(saturation = it) },
                )
                EditorSliderRow(
                    label = "Warmth",
                    valueText = "${(transform.warmth * 100).roundToInt()}",
                    value = transform.warmth,
                    valueRange = -1f..1f,
                    onValueChange = { transform = transform.copy(warmth = it) },
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Also export copy to device Photos",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Switch(
                        checked = alsoSaveToGallery,
                        onCheckedChange = { alsoSaveToGallery = it },
                        modifier = Modifier.testTag("visual_editor_export_photos_switch"),
                    )
                }
            }
        }
    }
}

@Composable
private fun EditorSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun buildPreviewColorMatrix(transform: ImageEditTransform): ColorMatrix {
    val result = AndroidColorMatrix()
    if (transform.saturation != 1f) {
        val sat = AndroidColorMatrix().apply { setSaturation(transform.saturation.coerceIn(0f, 2f)) }
        result.postConcat(sat)
    }
    val c = transform.contrast.coerceIn(0.5f, 1.8f)
    val b = transform.brightness.coerceIn(-100f, 100f)
    val translate = (-0.5f * c + 0.5f) * 255f + b
    val cb = AndroidColorMatrix(
        floatArrayOf(
            c, 0f, 0f, 0f, translate,
            0f, c, 0f, 0f, translate,
            0f, 0f, c, 0f, translate,
            0f, 0f, 0f, 1f, 0f,
        ),
    )
    result.postConcat(cb)

    val w = transform.warmth.coerceIn(-1f, 1f)
    if (w != 0f) {
        val warmMatrix = AndroidColorMatrix(
            floatArrayOf(
                1f + (w * 0.16f), 0f, 0f, 0f, w * 12f,
                0f, 1f + (w * 0.03f), 0f, 0f, 0f,
                0f, 0f, 1f - (w * 0.16f), 0f, -w * 12f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        result.postConcat(warmMatrix)
    }
    return ColorMatrix(result.array)
}
