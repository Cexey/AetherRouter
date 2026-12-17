package com.example.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MovieCreation
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CustomLlmProvider
import com.example.data.model.McpPromptDef
import com.example.data.model.McpServerConfig
import com.example.data.model.RestMediaConnector
import com.example.data.model.RestMediaKind
import com.example.data.model.VaultApiKey
import com.example.ui.theme.LiveWebActiveColor

/**
 * Universal Custom OpenAI-Compatible LLM & Image Providers settings card.
 * Works with any HTTPS OpenAI-compatible platform without vendor lock-in.
 */
@Composable
fun CustomLlmProvidersSettingsCard(
    providers: List<CustomLlmProvider>,
    vaultApiKeys: List<VaultApiKey>,
    onSaveProvider: (id: String?, name: String, baseUrl: String, vaultKeyId: String?, directApiKey: String, isEnabled: Boolean) -> Unit,
    onToggleEnabled: (String) -> Unit,
    onSyncModels: (CustomLlmProvider) -> Unit,
    onAddManualModel: (providerId: String, modelId: String, displayName: String, supportsImageOutput: Boolean) -> Unit,
    onDeleteProvider: (String) -> Unit,
) {
    var editingProvider by remember { mutableStateOf<Pair<Boolean, CustomLlmProvider?>>(false to null) }
    var addingModelForProvider by remember { mutableStateOf<CustomLlmProvider?>(null) }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.CloudQueue,
                    contentDescription = "Custom OpenAI-compatible providers",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Custom OpenAI-Compatible Providers",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Text(
                        text = "${providers.count { it.isEnabled }} of ${providers.size} enabled • Chat & /images/generations",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                }
                OutlinedButton(
                    onClick = { editingProvider = true to null },
                    colors = aetherSlateButtonColors(),
                    border = aetherCardBorder(),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("add_custom_provider_button"),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add")
                }
            }

            if (providers.isEmpty()) {
                Text(
                    text = "Connect any OpenAI-compatible LLM or image endpoint (HTTPS base URL + optional Vault Key). Discovered models appear as filter tabs inside the Model Picker.",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            } else {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    providers.forEach { provider ->
                        val linkedKey = provider.vaultKeyId?.let { kid -> vaultApiKeys.firstOrNull { it.id == kid } }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = if (provider.isEnabled) 1.25.dp else 1.dp,
                                    color = if (provider.isEnabled) LiveWebActiveColor.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(12.dp),
                                ),
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Text(
                                                text = provider.name,
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (linkedKey != null || provider.directApiKey.isNotBlank()) {
                                                Icon(
                                                    imageVector = if (linkedKey != null) Icons.Outlined.Link else Icons.Outlined.Lock,
                                                    contentDescription = "Authenticated",
                                                    tint = MaterialTheme.colorScheme.tertiary,
                                                    modifier = Modifier.size(13.dp),
                                                )
                                            }
                                        }
                                        Text(
                                            text = provider.baseUrl,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Switch(
                                        checked = provider.isEnabled,
                                        onCheckedChange = { onToggleEnabled(provider.id) },
                                        modifier = Modifier.testTag("toggle_provider_${provider.id}"),
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    OutlinedButton(
                                        onClick = { onSyncModels(provider) },
                                        colors = aetherSlateButtonColors(),
                                        border = aetherCardBorder(),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    ) {
                                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Sync (${provider.models.size})", style = MaterialTheme.typography.labelSmall)
                                    }
                                    OutlinedButton(
                                        onClick = { addingModelForProvider = provider },
                                        colors = aetherSlateButtonColors(),
                                        border = aetherCardBorder(),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    ) {
                                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text("Model ID", style = MaterialTheme.typography.labelSmall)
                                    }
                                    Spacer(modifier = Modifier.weight(1f))
                                    IconButton(onClick = { editingProvider = true to provider }) {
                                        Icon(Icons.Outlined.Edit, contentDescription = "Edit ${provider.name}", modifier = Modifier.size(17.dp))
                                    }
                                    IconButton(onClick = { onDeleteProvider(provider.id) }) {
                                        Icon(
                                            Icons.Outlined.DeleteOutline,
                                            contentDescription = "Delete ${provider.name}",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(17.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (editingProvider.first) {
        CustomLlmProviderFormDialog(
            existing = editingProvider.second,
            vaultApiKeys = vaultApiKeys,
            onDismiss = { editingProvider = false to null },
            onSave = { id, name, url, keyId, directKey, enabled ->
                onSaveProvider(id, name, url, keyId, directKey, enabled)
                editingProvider = false to null
            },
        )
    }

    addingModelForProvider?.let { target ->
        ManualModelAddDialog(
            providerName = target.name,
            onDismiss = { addingModelForProvider = null },
            onAdd = { modelId, displayName, isImage ->
                onAddManualModel(target.id, modelId, displayName, isImage)
                addingModelForProvider = null
            },
        )
    }
}

@Composable
private fun CustomLlmProviderFormDialog(
    existing: CustomLlmProvider?,
    vaultApiKeys: List<VaultApiKey>,
    onDismiss: () -> Unit,
    onSave: (id: String?, name: String, baseUrl: String, vaultKeyId: String?, directApiKey: String, isEnabled: Boolean) -> Unit,
) {
    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var baseUrl by remember(existing) { mutableStateOf(existing?.baseUrl.orEmpty()) }
    var useVaultKey by remember(existing) { mutableStateOf(!existing?.vaultKeyId.isNullOrBlank()) }
    var selectedVaultKeyId by remember(existing) { mutableStateOf(existing?.vaultKeyId ?: vaultApiKeys.firstOrNull()?.id) }
    var directApiKey by remember(existing) { mutableStateOf(existing?.directApiKey.orEmpty()) }
    var isEnabled by remember(existing) { mutableStateOf(existing?.isEnabled ?: true) }
    var showSecret by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text(if (existing == null) "Add OpenAI-Compatible Provider" else "Edit Provider") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Provider Name *") },
                    placeholder = { Text("e.g. Personal Gateway, Local vLLM") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = aetherTextFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("custom_provider_name_input"),
                )
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("HTTPS Base URL *") },
                    placeholder = { Text("https://api.example.com/v1") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = aetherTextFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("custom_provider_url_input"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !useVaultKey,
                        onClick = { useVaultKey = false },
                        label = { Text("Direct API Key") },
                    )
                    FilterChip(
                        selected = useVaultKey,
                        onClick = { useVaultKey = true },
                        label = { Text("Linked Vault Key") },
                    )
                }
                if (useVaultKey) {
                    if (vaultApiKeys.isEmpty()) {
                        Text(
                            text = "No keys in Vault yet. Add one in Multi-Provider Vault or switch to Direct API Key.",
                            style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            vaultApiKeys.forEach { key ->
                                FilterChip(
                                    selected = selectedVaultKeyId == key.id,
                                    onClick = { selectedVaultKeyId = key.id },
                                    label = { Text("${key.label} (${key.maskedPreview()})") },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = directApiKey,
                        onValueChange = { directApiKey = it },
                        label = { Text("API Key (AES-256 encrypted, optional for local)") },
                        singleLine = true,
                        visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showSecret = !showSecret }) {
                                Icon(
                                    imageVector = if (showSecret) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = if (showSecret) "Hide key" else "Show key",
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = aetherTextFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Enabled in Model Picker", style = MaterialTheme.typography.labelLarge)
                    Switch(checked = isEnabled, onCheckedChange = { isEnabled = it })
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && baseUrl.isNotBlank(),
                onClick = {
                    onSave(
                        existing?.id,
                        name,
                        baseUrl,
                        if (useVaultKey) selectedVaultKeyId else null,
                        if (useVaultKey) "" else directApiKey,
                        isEnabled,
                    )
                },
                modifier = Modifier.testTag("save_custom_provider_button"),
            ) {
                Text("Save & Sync")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun ManualModelAddDialog(
    providerName: String,
    onDismiss: () -> Unit,
    onAdd: (modelId: String, displayName: String, supportsImageOutput: Boolean) -> Unit,
) {
    var modelId by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var supportsImageOutput by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text("Add Model to $providerName") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = modelId,
                    onValueChange = { modelId = it },
                    label = { Text("Model ID *") },
                    placeholder = { Text("e.g. llama-3.3-70b-instruct") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = aetherTextFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("manual_model_id_input"),
                )
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Display Name (optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = aetherTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Image Generation Model", style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = "Enables image output mode & Media Studio targeting",
                            style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                        )
                    }
                    Switch(checked = supportsImageOutput, onCheckedChange = { supportsImageOutput = it })
                }
            }
        },
        confirmButton = {
            Button(
                enabled = modelId.isNotBlank(),
                onClick = { onAdd(modelId, displayName, supportsImageOutput) },
                modifier = Modifier.testTag("confirm_add_manual_model_button"),
            ) {
                Text("Add Model")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

/**
 * Universal Async REST Media Connectors manager (provider-agnostic: supports any sync or
 * submit -> poll -> extract image/video HTTPS API, usable in both Media Studio and Chat Tools).
 */
@Composable
fun RestMediaConnectorsSettingsCard(
    connectors: List<RestMediaConnector>,
    vaultApiKeys: List<VaultApiKey>,
    onSaveConnector: (RestMediaConnector) -> Unit,
    onToggleEnabled: (String) -> Unit,
    onToggleExposeInChat: (String) -> Unit,
    onRevokeAlwaysAllow: (String) -> Unit,
    onDeleteConnector: (String) -> Unit,
    onOpenMediaStudio: () -> Unit,
) {
    var editingConnector by remember { mutableStateOf<Pair<Boolean, RestMediaConnector?>>(false to null) }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.MovieCreation,
                    contentDescription = "Async REST Media Connectors",
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(18.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Async REST Media Connectors",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Text(
                        text = "${connectors.count { it.isEnabled }} enabled • Studio + Chat Tools • Auto-cached",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                }
                OutlinedButton(
                    onClick = { editingConnector = true to null },
                    colors = aetherSlateButtonColors(),
                    border = aetherCardBorder(),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("add_rest_media_connector_button"),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add")
                }
            }

            if (connectors.isEmpty()) {
                Text(
                    text = "Connect any HTTPS image or video generation platform (sync or async submit → poll → extract). Returned signed URLs are auto-cached locally immediately so they never expire.",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            } else {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    connectors.forEach { c ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = if (c.isEnabled) 1.25.dp else 1.dp,
                                    color = if (c.isEnabled) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(12.dp),
                                ),
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${c.name} • ${c.mediaKind.label}",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = c.submitUrl,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Switch(
                                        checked = c.isEnabled,
                                        onCheckedChange = { onToggleEnabled(c.id) },
                                        modifier = Modifier.testTag("toggle_rest_connector_${c.id}"),
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                ) {
                                    FilterChip(
                                        selected = c.exposeAsChatTool,
                                        onClick = { onToggleExposeInChat(c.id) },
                                        label = { Text(if (c.exposeAsChatTool) "Chat Tool ON" else "Studio Only") },
                                    )
                                    if (c.alwaysAllowInChat) {
                                        AssistChip(
                                            onClick = { onRevokeAlwaysAllow(c.id) },
                                            leadingIcon = { Icon(Icons.Outlined.Shield, contentDescription = null, modifier = Modifier.size(14.dp)) },
                                            label = { Text("Always Allowed (Revoke)") },
                                        )
                                    }
                                    IconButton(onClick = { editingConnector = true to c }) {
                                        Icon(Icons.Outlined.Edit, contentDescription = "Edit ${c.name}", modifier = Modifier.size(17.dp))
                                    }
                                    IconButton(onClick = { onDeleteConnector(c.id) }) {
                                        Icon(
                                            Icons.Outlined.DeleteOutline,
                                            contentDescription = "Delete ${c.name}",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(17.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onOpenMediaStudio,
                colors = aetherSlateButtonColors(),
                border = aetherCardBorder(),
                modifier = Modifier.fillMaxWidth().testTag("settings_open_media_studio_button"),
            ) {
                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Open Media Creations Studio")
            }
        }
    }

    if (editingConnector.first) {
        RestMediaConnectorFormDialog(
            existing = editingConnector.second,
            vaultApiKeys = vaultApiKeys,
            onDismiss = { editingConnector = false to null },
            onSave = { connector ->
                onSaveConnector(connector)
                editingConnector = false to null
            },
        )
    }
}

@Composable
fun RestMediaConnectorFormDialog(
    existing: RestMediaConnector?,
    vaultApiKeys: List<VaultApiKey>,
    onDismiss: () -> Unit,
    onSave: (RestMediaConnector) -> Unit,
) {
    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var mediaKind by remember(existing) { mutableStateOf(existing?.mediaKind ?: RestMediaKind.IMAGE) }
    var submitUrl by remember(existing) { mutableStateOf(existing?.submitUrl.orEmpty()) }
    var useVaultKey by remember(existing) { mutableStateOf(!existing?.vaultKeyId.isNullOrBlank()) }
    var selectedVaultKeyId by remember(existing) { mutableStateOf(existing?.vaultKeyId ?: vaultApiKeys.firstOrNull()?.id) }
    var authHeaderName by remember(existing) { mutableStateOf(existing?.authHeaderName?.ifBlank { "Authorization" } ?: "Authorization") }
    var authHeaderValue by remember(existing) { mutableStateOf(existing?.authHeaderValue.orEmpty()) }
    var defaultModel by remember(existing) { mutableStateOf(existing?.defaultModel.orEmpty()) }
    var requestTemplate by remember(existing) {
        mutableStateOf(existing?.requestBodyTemplate?.ifBlank { RestMediaConnector.DEFAULT_REQUEST_TEMPLATE } ?: RestMediaConnector.DEFAULT_REQUEST_TEMPLATE)
    }
    var asyncPolling by remember(existing) { mutableStateOf(existing?.asyncPollingEnabled ?: true) }
    var pollUrlTemplate by remember(existing) { mutableStateOf(existing?.pollUrlTemplate.orEmpty()) }
    var pollUrlJsonPath by remember(existing) { mutableStateOf(existing?.pollUrlJsonPath ?: "urls.get") }
    var jobIdJsonPath by remember(existing) { mutableStateOf(existing?.jobIdJsonPath ?: "id") }
    var statusJsonPath by remember(existing) { mutableStateOf(existing?.statusJsonPath ?: "status") }
    var outputMediaJsonPath by remember(existing) { mutableStateOf(existing?.outputMediaJsonPath.orEmpty()) }
    var exposeAsChatTool by remember(existing) { mutableStateOf(existing?.exposeAsChatTool ?: true) }
    var showSecret by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text(if (existing == null) "Add Async REST Media Connector" else "Edit Media Connector") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Connector Name *") },
                    placeholder = { Text("e.g. Image Generator, Video Queue") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = aetherTextFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("rest_connector_name_input"),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
                    RestMediaKind.entries.forEach { k ->
                        FilterChip(
                            selected = mediaKind == k,
                            onClick = { mediaKind = k },
                            label = { Text(k.label) },
                        )
                    }
                }
                OutlinedTextField(
                    value = submitUrl,
                    onValueChange = { submitUrl = it },
                    label = { Text("Submit HTTPS POST URL *") },
                    placeholder = { Text("https://api.example.com/v1/jobs") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = aetherTextFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("rest_connector_submit_url_input"),
                )
                OutlinedTextField(
                    value = defaultModel,
                    onValueChange = { defaultModel = it },
                    label = { Text("Default Model / Checkpoint ID (optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = aetherTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !useVaultKey, onClick = { useVaultKey = false }, label = { Text("Header / Token") })
                    FilterChip(selected = useVaultKey, onClick = { useVaultKey = true }, label = { Text("Vault Key") })
                }
                if (useVaultKey) {
                    if (vaultApiKeys.isEmpty()) {
                        Text(
                            text = "Add a key in Multi-Provider Vault first, or use Header / Token.",
                            style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            vaultApiKeys.forEach { vk ->
                                FilterChip(
                                    selected = selectedVaultKeyId == vk.id,
                                    onClick = { selectedVaultKeyId = vk.id },
                                    label = { Text("${vk.label} (${vk.maskedPreview()})") },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = authHeaderName,
                        onValueChange = { authHeaderName = it },
                        label = { Text("Auth Header Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = aetherTextFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = authHeaderValue,
                        onValueChange = { authHeaderValue = it },
                        label = { Text("API Token / Header Value (encrypted)") },
                        singleLine = true,
                        visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showSecret = !showSecret }) {
                                Icon(
                                    imageVector = if (showSecret) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = if (showSecret) "Hide token" else "Show token",
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = aetherTextFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Text(
                    text = "JSON Body Template (tap chips to insert variables)",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
                    listOf("{{prompt}}", "{{negative_prompt}}", "{{model}}", "{{width}}", "{{height}}", "{{image_url}}", "{{duration}}").forEach { token ->
                        AssistChip(
                            onClick = { requestTemplate += token },
                            label = { Text(token, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
                OutlinedTextField(
                    value = requestTemplate,
                    onValueChange = { requestTemplate = it },
                    label = { Text("POST JSON Payload Template") },
                    minLines = 4,
                    maxLines = 8,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    shape = RoundedCornerShape(12.dp),
                    colors = aetherTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Async Job Polling", style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = "Polls until job status finishes & extracts media URLs",
                            style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                        )
                    }
                    Switch(checked = asyncPolling, onCheckedChange = { asyncPolling = it })
                }

                if (asyncPolling) {
                    OutlinedTextField(
                        value = pollUrlTemplate,
                        onValueChange = { pollUrlTemplate = it },
                        label = { Text("Poll URL Template (optional, uses {{job_id}})") },
                        placeholder = { Text("https://api.example.com/v1/jobs/{{job_id}}") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = aetherTextFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = pollUrlJsonPath,
                        onValueChange = { pollUrlJsonPath = it },
                        label = { Text("Or Poll URL JSON Path") },
                        placeholder = { Text("urls.get") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = aetherTextFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = jobIdJsonPath,
                            onValueChange = { jobIdJsonPath = it },
                            label = { Text("Job ID Path") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = aetherTextFieldColors(),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = statusJsonPath,
                            onValueChange = { statusJsonPath = it },
                            label = { Text("Status Path") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = aetherTextFieldColors(),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                OutlinedTextField(
                    value = outputMediaJsonPath,
                    onValueChange = { outputMediaJsonPath = it },
                    label = { Text("Output Media JSON Path (blank = auto-scan)") },
                    placeholder = { Text("e.g. output[] or steps[].output.blobs[].url") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = aetherTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Expose as Chat Tool", style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = "Allow AI models to call this connector when Tools are ON",
                            style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                        )
                    }
                    Switch(checked = exposeAsChatTool, onCheckedChange = { exposeAsChatTool = it })
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && submitUrl.isNotBlank(),
                onClick = {
                    onSave(
                        RestMediaConnector(
                            id = existing?.id.orEmpty(),
                            name = name.trim(),
                            mediaKind = mediaKind,
                            submitUrl = submitUrl.trim(),
                            authHeaderName = authHeaderName.trim().ifBlank { "Authorization" },
                            authHeaderValue = if (useVaultKey) "" else authHeaderValue.trim(),
                            vaultKeyId = if (useVaultKey) selectedVaultKeyId else null,
                            requestBodyTemplate = requestTemplate.ifBlank { RestMediaConnector.DEFAULT_REQUEST_TEMPLATE },
                            defaultModel = defaultModel.trim(),
                            asyncPollingEnabled = asyncPolling,
                            pollUrlTemplate = pollUrlTemplate.trim(),
                            pollUrlJsonPath = pollUrlJsonPath.trim(),
                            jobIdJsonPath = jobIdJsonPath.trim().ifBlank { "id" },
                            statusJsonPath = statusJsonPath.trim().ifBlank { "status" },
                            outputMediaJsonPath = outputMediaJsonPath.trim(),
                            isEnabled = existing?.isEnabled ?: true,
                            exposeAsChatTool = exposeAsChatTool,
                            alwaysAllowInChat = existing?.alwaysAllowInChat ?: false,
                        ),
                    )
                },
                modifier = Modifier.testTag("save_rest_connector_button"),
            ) {
                Text("Save Connector")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

/**
 * Secret-safe `mcp.json` Import & Export dialog.
 * Export strictly redacts all raw tokens and Vault keys to `YOUR_TOKEN_HERE`.
 */
@Composable
fun McpJsonImportExportDialog(
    exportedJson: String,
    onDismiss: () -> Unit,
    onCopyExport: (String) -> Unit,
    onSaveExportSaf: (String) -> Unit,
    onPickImportFileSaf: () -> Unit,
    onImportRawJson: (String) -> Unit,
) {
    var modeImport by remember { mutableStateOf(false) }
    var importInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text("Import / Export mcp.json") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !modeImport,
                        onClick = { modeImport = false },
                        leadingIcon = { Icon(Icons.Outlined.Upload, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Export (Redacted)") },
                    )
                    FilterChip(
                        selected = modeImport,
                        onClick = { modeImport = true },
                        leadingIcon = { Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Import JSON") },
                    )
                }

                if (!modeImport) {
                    Text(
                        text = "All Vault keys and Bearer tokens are automatically redacted to YOUR_TOKEN_HERE for safe sharing.",
                        style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = aetherCardBorder(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = exportedJson,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onCopyExport(exportedJson) },
                            modifier = Modifier.weight(1f).testTag("mcp_export_copy_button"),
                        ) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Copy")
                        }
                        Button(
                            onClick = { onSaveExportSaf(exportedJson) },
                            modifier = Modifier.weight(1f).testTag("mcp_export_saf_button"),
                        ) {
                            Text("Save .json")
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onPickImportFileSaf()
                        },
                        modifier = Modifier.fillMaxWidth().testTag("mcp_import_pick_file_button"),
                    ) {
                        Icon(Icons.Outlined.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pick mcp.json from Storage / Drive")
                    }
                    OutlinedTextField(
                        value = importInput,
                        onValueChange = { importInput = it },
                        label = { Text("Or paste standard mcp.json here") },
                        placeholder = { Text("""{"mcpServers": {"my-server": {"url": "https://..."}}}""") },
                        minLines = 5,
                        maxLines = 10,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        shape = RoundedCornerShape(12.dp),
                        colors = aetherTextFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("mcp_import_json_input"),
                    )
                }
            }
        },
        confirmButton = {
            if (modeImport) {
                Button(
                    enabled = importInput.isNotBlank(),
                    onClick = {
                        onImportRawJson(importInput)
                        onDismiss()
                    },
                    modifier = Modifier.testTag("mcp_import_confirm_button"),
                ) {
                    Text("Import Servers")
                }
            } else {
                TextButton(onClick = onDismiss) { Text("Done") }
            }
        },
        dismissButton = {
            if (modeImport) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

/**
 * Inline arguments dialog shown when selecting an MCP server slash prompt that accepts parameters.
 */
@Composable
fun McpPromptArgumentsDialog(
    server: McpServerConfig,
    prompt: McpPromptDef,
    onDismiss: () -> Unit,
    onSubmit: (Map<String, String>) -> Unit,
) {
    var values by remember(prompt) {
        mutableStateOf(prompt.arguments.associate { it.name to "" })
    }
    val allRequiredFilled = prompt.arguments.filter { it.required }.all { !values[it.name].isNullOrBlank() }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text("/${prompt.name} (${server.name})") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (prompt.description.isNotBlank()) {
                    Text(
                        text = prompt.description,
                        style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                    )
                }
                prompt.arguments.forEach { arg ->
                    OutlinedTextField(
                        value = values[arg.name].orEmpty(),
                        onValueChange = { updated -> values = values + (arg.name to updated) },
                        label = { Text(if (arg.required) "${arg.name} *" else arg.name) },
                        placeholder = { if (arg.description.isNotBlank()) Text(arg.description) },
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
                enabled = allRequiredFilled,
                onClick = { onSubmit(values) },
                modifier = Modifier.testTag("mcp_prompt_args_submit_button"),
            ) {
                Text("Insert Prompt")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
