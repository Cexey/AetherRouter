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
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Paid
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import com.example.data.model.ActiveMcpToolExecution
import com.example.data.model.McpServerConfig
import com.example.data.model.McpTrustScope
import com.example.data.model.PendingMcpToolConfirmation
import com.example.data.model.VaultApiKey
import com.example.ui.theme.LiveWebActiveColor
import kotlinx.coroutines.delay

/**
 * Universal Multi-Provider Encrypted API Key Vault section displayed inside Vault & Core Settings.
 * Allows storing reusable keys/tokens for any platform or provider without vendor lock-in.
 */
@Composable
fun UniversalProviderKeysCard(
    vaultApiKeys: List<VaultApiKey>,
    onSaveKey: (id: String?, label: String, providerHint: String, secretValue: String, headerName: String, useBearerPrefix: Boolean) -> Unit,
    onDeleteKey: (String) -> Unit,
) {
    var editingKey by remember { mutableStateOf<Pair<Boolean, VaultApiKey?>>(false to null) }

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
                    imageVector = Icons.Outlined.Key,
                    contentDescription = "Multi-provider key vault",
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(18.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Multi-Provider API Key Vault",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Text(
                        text = "Store encrypted keys for any service or MCP provider (AES-256-GCM)",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                }
                OutlinedButton(
                    onClick = { editingKey = true to null },
                    colors = aetherSlateButtonColors(),
                    border = aetherCardBorder(),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("add_vault_key_button"),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Key")
                }
            }

            if (vaultApiKeys.isEmpty()) {
                Text(
                    text = "No custom provider keys saved yet. Add reusable Bearer tokens or API keys here and link them to any MCP server.",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            } else {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    vaultApiKeys.forEach { key ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = aetherCardBorder(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Lock,
                                    contentDescription = "Encrypted key",
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(15.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = key.label,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val sub = buildString {
                                        if (key.providerHint.isNotBlank()) {
                                            append(key.providerHint)
                                            append(" • ")
                                        }
                                        append(key.maskedPreview())
                                        append(" • ")
                                        append(if (key.useBearerPrefix && key.headerName.equals("Authorization", true)) "Bearer" else key.headerName)
                                    }
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(
                                    onClick = { editingKey = true to key },
                                    modifier = Modifier.testTag("edit_vault_key_${key.id}"),
                                ) {
                                    Icon(
                                        Icons.Outlined.Edit,
                                        contentDescription = "Edit ${key.label}",
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteKey(key.id) },
                                    modifier = Modifier.testTag("delete_vault_key_${key.id}"),
                                ) {
                                    Icon(
                                        Icons.Outlined.DeleteOutline,
                                        contentDescription = "Delete ${key.label}",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (editingKey.first) {
        VaultApiKeyFormDialog(
            existing = editingKey.second,
            onDismiss = { editingKey = false to null },
            onSave = { id, label, hint, secret, header, bearer ->
                onSaveKey(id, label, hint, secret, header, bearer)
                editingKey = false to null
            },
        )
    }
}

@Composable
private fun VaultApiKeyFormDialog(
    existing: VaultApiKey?,
    onDismiss: () -> Unit,
    onSave: (id: String?, label: String, providerHint: String, secretValue: String, headerName: String, useBearerPrefix: Boolean) -> Unit,
) {
    var label by remember(existing) { mutableStateOf(existing?.label.orEmpty()) }
    var providerHint by remember(existing) { mutableStateOf(existing?.providerHint.orEmpty()) }
    var secretValue by remember(existing) { mutableStateOf("") }
    var headerName by remember(existing) { mutableStateOf(existing?.headerName?.ifBlank { "Authorization" } ?: "Authorization") }
    var useBearer by remember(existing) { mutableStateOf(existing?.useBearerPrefix ?: true) }
    var showSecret by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text(if (existing == null) "Add Provider Vault Key" else "Edit Vault Key") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Key Label *") },
                    placeholder = { Text("e.g. Media Studio Key, Personal MCP Token") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = aetherTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_key_label_input"),
                )
                OutlinedTextField(
                    value = providerHint,
                    onValueChange = { providerHint = it },
                    label = { Text("Platform / Service Note (optional)") },
                    placeholder = { Text("Any provider or host name") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = aetherTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = secretValue,
                    onValueChange = { secretValue = it },
                    label = {
                        Text(if (existing == null) "API Key / Bearer Token *" else "Replace Secret (leave blank to keep)")
                    },
                    singleLine = true,
                    visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showSecret = !showSecret }) {
                            Icon(
                                imageVector = if (showSecret) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (showSecret) "Hide secret" else "Show secret",
                            )
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = aetherTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_key_secret_input"),
                )
                OutlinedTextField(
                    value = headerName,
                    onValueChange = { headerName = it },
                    label = { Text("HTTP Header Name") },
                    placeholder = { Text("Authorization or X-API-Key") },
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
                        Text("Auto-prefix with Bearer", style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = "Sends Authorization: Bearer <token>",
                            style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                        )
                    }
                    Switch(
                        checked = useBearer,
                        onCheckedChange = { useBearer = it },
                        enabled = headerName.trim().equals("Authorization", ignoreCase = true),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = label.isNotBlank() && (existing != null || secretValue.isNotBlank()),
                onClick = { onSave(existing?.id, label, providerHint, secretValue, headerName, useBearer) },
                modifier = Modifier.testTag("save_vault_key_confirm_button"),
            ) {
                Text("Encrypt & Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

/**
 * Universal Streamable HTTP MCP Servers manager embedded inside Vault & Core Settings.
 */
@Composable
fun UniversalMcpServersSettingsCard(
    servers: List<McpServerConfig>,
    vaultApiKeys: List<VaultApiKey>,
    syncingServerId: String?,
    onSaveServer: (id: String?, name: String, url: String, headerName: String, headerValue: String, vaultKeyId: String?, isEnabled: Boolean) -> Unit,
    onToggleGlobalEnabled: (String) -> Unit,
    onSyncServer: (McpServerConfig) -> Unit,
    onDeleteServer: (String) -> Unit,
    onOpenFullHub: () -> Unit,
) {
    var editingServer by remember { mutableStateOf<Pair<Boolean, McpServerConfig?>>(false to null) }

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
                    imageVector = Icons.Outlined.Extension,
                    contentDescription = "Streamable HTTP MCP servers",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Streamable HTTP MCP Servers",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Text(
                        text = "${servers.count { it.isEnabled }} of ${servers.size} enabled • Works with any MCP provider",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                }
                OutlinedButton(
                    onClick = { editingServer = true to null },
                    colors = aetherSlateButtonColors(),
                    border = aetherCardBorder(),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("settings_add_mcp_button"),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add MCP")
                }
            }

            if (servers.isEmpty()) {
                Text(
                    text = "Connect any standards-compliant Streamable HTTP MCP server using an HTTPS URL and optional Bearer token or linked Vault Key.",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            } else {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    servers.forEach { server ->
                        val isSyncing = syncingServerId == server.id
                        val linkedKey = server.vaultKeyId?.let { id -> vaultApiKeys.firstOrNull { it.id == id } }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = if (server.isEnabled) 1.25.dp else 1.dp,
                                    color = if (server.isEnabled) LiveWebActiveColor.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outlineVariant,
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
                                                text = server.name,
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (linkedKey != null || server.authHeaderValue.isNotBlank()) {
                                                Icon(
                                                    imageVector = if (linkedKey != null) Icons.Outlined.Link else Icons.Outlined.Lock,
                                                    contentDescription = "Authenticated",
                                                    tint = MaterialTheme.colorScheme.tertiary,
                                                    modifier = Modifier.size(13.dp),
                                                )
                                            }
                                        }
                                        Text(
                                            text = server.endpointUrl,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (linkedKey != null) {
                                            Text(
                                                text = "Vault Key: ${linkedKey.label}",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    color = MaterialTheme.colorScheme.tertiary,
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    Switch(
                                        checked = server.isEnabled,
                                        onCheckedChange = { onToggleGlobalEnabled(server.id) },
                                        modifier = Modifier.testTag("settings_mcp_enable_toggle_${server.id}"),
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    OutlinedButton(
                                        onClick = { onSyncServer(server) },
                                        enabled = !isSyncing,
                                        colors = aetherSlateButtonColors(),
                                        border = aetherCardBorder(),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    ) {
                                        if (isSyncing) {
                                            CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 2.dp)
                                        } else {
                                            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                                        }
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (isSyncing) "Syncing…" else "${server.tools.size} tools",
                                            style = MaterialTheme.typography.labelSmall,
                                        )
                                    }
                                    Spacer(modifier = Modifier.weight(1f))
                                    IconButton(
                                        onClick = { editingServer = true to server },
                                        modifier = Modifier.testTag("settings_mcp_edit_${server.id}"),
                                    ) {
                                        Icon(Icons.Outlined.Edit, contentDescription = "Edit ${server.name}", modifier = Modifier.size(17.dp))
                                    }
                                    IconButton(
                                        onClick = { onDeleteServer(server.id) },
                                        modifier = Modifier.testTag("settings_mcp_delete_${server.id}"),
                                    ) {
                                        Icon(
                                            Icons.Outlined.DeleteOutline,
                                            contentDescription = "Delete ${server.name}",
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
                onClick = onOpenFullHub,
                colors = aetherSlateButtonColors(),
                border = aetherCardBorder(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_open_mcp_hub_button"),
            ) {
                Icon(Icons.Outlined.Extension, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Open Full MCP Tools Hub & Inspector")
            }
        }
    }

    if (editingServer.first) {
        UniversalMcpServerFormDialog(
            existing = editingServer.second,
            vaultApiKeys = vaultApiKeys,
            onDismiss = { editingServer = false to null },
            onSave = { id, name, url, hName, hVal, keyId, enabled ->
                onSaveServer(id, name, url, hName, hVal, keyId, enabled)
                editingServer = false to null
            },
        )
    }
}

private enum class McpAuthInputMode(val label: String) {
    BEARER("Bearer Token"),
    VAULT_KEY("Vault Key"),
    CUSTOM_HEADER("Custom Header"),
    NONE("No Auth"),
}

@Composable
fun UniversalMcpServerFormDialog(
    existing: McpServerConfig?,
    vaultApiKeys: List<VaultApiKey>,
    onDismiss: () -> Unit,
    onSave: (id: String?, name: String, url: String, headerName: String, headerValue: String, vaultKeyId: String?, isEnabled: Boolean) -> Unit,
) {
    val initialAuthMode = remember(existing) {
        when {
            existing == null -> McpAuthInputMode.BEARER
            !existing.vaultKeyId.isNullOrBlank() -> McpAuthInputMode.VAULT_KEY
            existing.authHeaderValue.isBlank() -> McpAuthInputMode.NONE
            existing.authHeaderName.equals("Authorization", ignoreCase = true) -> McpAuthInputMode.BEARER
            else -> McpAuthInputMode.CUSTOM_HEADER
        }
    }

    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var endpointUrl by remember(existing) { mutableStateOf(existing?.endpointUrl.orEmpty()) }
    var authMode by remember(existing) { mutableStateOf(initialAuthMode) }
    var bearerToken by remember(existing) {
        mutableStateOf(
            existing?.authHeaderValue.orEmpty().removePrefix("Bearer ").removePrefix("bearer ").trim(),
        )
    }
    var customHeaderName by remember(existing) {
        mutableStateOf(existing?.authHeaderName?.ifBlank { "X-API-Key" } ?: "X-API-Key")
    }
    var customHeaderValue by remember(existing) { mutableStateOf(existing?.authHeaderValue.orEmpty()) }
    var selectedVaultKeyId by remember(existing) { mutableStateOf(existing?.vaultKeyId ?: vaultApiKeys.firstOrNull()?.id) }
    var isEnabled by remember(existing) { mutableStateOf(existing?.isEnabled ?: true) }
    var showSecret by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text(if (existing == null) "Connect Streamable HTTP MCP" else "Edit MCP Server") },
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
                    label = { Text("Server Name *") },
                    placeholder = { Text("e.g. Media Tools, Custom Workflow MCP") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = aetherTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mcp_name_input"),
                )
                OutlinedTextField(
                    value = endpointUrl,
                    onValueChange = { endpointUrl = it },
                    label = { Text("HTTPS Endpoint URL *") },
                    placeholder = { Text("https://mcp.example.com/mcp") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = aetherTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mcp_url_input"),
                )

                Text(
                    text = "Authentication",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    McpAuthInputMode.entries.forEach { mode ->
                        FilterChip(
                            selected = authMode == mode,
                            onClick = { authMode = mode },
                            label = { Text(mode.label) },
                            modifier = Modifier.testTag("mcp_auth_mode_${mode.name.lowercase()}"),
                        )
                    }
                }

                when (authMode) {
                    McpAuthInputMode.BEARER -> {
                        OutlinedTextField(
                            value = bearerToken,
                            onValueChange = { bearerToken = it },
                            label = { Text("Bearer Token (encrypted)") },
                            placeholder = { Text("Paste API token (Bearer added automatically)") },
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("mcp_bearer_input"),
                        )
                    }
                    McpAuthInputMode.VAULT_KEY -> {
                        if (vaultApiKeys.isEmpty()) {
                            Text(
                                text = "No keys in Multi-Provider Vault yet. Add a key in Settings or switch to Bearer Token above.",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                vaultApiKeys.forEach { vk ->
                                    val selected = selectedVaultKeyId == vk.id
                                    FilterChip(
                                        selected = selected,
                                        onClick = { selectedVaultKeyId = vk.id },
                                        label = {
                                            Text("${vk.label} (${vk.maskedPreview()})")
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }
                    McpAuthInputMode.CUSTOM_HEADER -> {
                        OutlinedTextField(
                            value = customHeaderName,
                            onValueChange = { customHeaderName = it },
                            label = { Text("Header Name") },
                            placeholder = { Text("e.g. X-API-Key") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = aetherTextFieldColors(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = customHeaderValue,
                            onValueChange = { customHeaderValue = it },
                            label = { Text("Header Value (encrypted)") },
                            singleLine = true,
                            visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showSecret = !showSecret }) {
                                    Icon(
                                        imageVector = if (showSecret) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                        contentDescription = if (showSecret) "Hide secret" else "Show secret",
                                    )
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = aetherTextFieldColors(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    McpAuthInputMode.NONE -> {
                        Text(
                            text = "No authentication header will be sent with MCP requests.",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Enable Server Globally", style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = "Included whenever MCP Tools is toggled ON in a chat",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                    Switch(
                        checked = isEnabled,
                        onCheckedChange = { isEnabled = it },
                        modifier = Modifier.testTag("mcp_form_enabled_switch"),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && endpointUrl.isNotBlank(),
                onClick = {
                    val (resolvedHeaderName, resolvedHeaderVal, resolvedKeyId) = when (authMode) {
                        McpAuthInputMode.BEARER -> {
                            val clean = bearerToken.trim()
                            Triple(
                                "Authorization",
                                if (clean.isNotEmpty()) "Bearer ${clean.removePrefix("Bearer ").trim()}" else "",
                                null,
                            )
                        }
                        McpAuthInputMode.VAULT_KEY -> Triple("Authorization", "", selectedVaultKeyId)
                        McpAuthInputMode.CUSTOM_HEADER -> Triple(
                            customHeaderName.trim().ifBlank { "X-API-Key" },
                            customHeaderValue.trim(),
                            null,
                        )
                        McpAuthInputMode.NONE -> Triple("Authorization", "", null)
                    }
                    onSave(existing?.id, name, endpointUrl, resolvedHeaderName, resolvedHeaderVal, resolvedKeyId, isEnabled)
                },
                modifier = Modifier.testTag("mcp_save_server_button"),
            ) {
                Text("Save & Sync")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

/**
 * Universal async cost / media-generation confirmation modal shown before running
 * billable or media-producing MCP tools from any provider.
 */
@Composable
fun McpCostConfirmationDialog(
    pending: PendingMcpToolConfirmation,
    onConfirm: (McpTrustScope) -> Unit,
    onCancel: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        icon = {
            Icon(
                imageVector = if (pending.estimatedCostHint != null) Icons.Outlined.Paid else Icons.Outlined.WarningAmber,
                contentDescription = "Confirm billable tool",
                tint = MaterialTheme.colorScheme.tertiary,
            )
        },
        title = {
            Text(
                text = if (pending.sourceKind == "rest_media") "Confirm Media Generation" else "Confirm MCP Tool Action",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = pending.reason,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = aetherCardBorder(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "${pending.serverName} • ${pending.toolName}",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            ),
                        )
                        if (!pending.estimatedCostHint.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                            ) {
                                Text(
                                    text = "Cost signal: ${pending.estimatedCostHint}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    ),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = pending.argumentsSummary,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = { onConfirm(McpTrustScope.ONCE) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mcp_confirm_run_button"),
                    ) {
                        Text("Allow Once")
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onConfirm(McpTrustScope.SESSION) },
                            colors = aetherSlateButtonColors(),
                            border = aetherCardBorder(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mcp_confirm_session_button"),
                        ) {
                            Text("This Session", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { onConfirm(McpTrustScope.ALWAYS) },
                            colors = aetherSlateButtonColors(),
                            border = aetherCardBorder(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mcp_confirm_always_button"),
                        ) {
                            Text("Always Allow", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onCancel,
                modifier = Modifier.testTag("mcp_confirm_cancel_button"),
            ) {
                Text("Cancel")
            }
        },
    )
}

/**
 * Live in-flight MCP tool execution status banner with elapsed timer and instant Cancel action.
 */
@Composable
fun ActiveMcpExecutionBanner(
    execution: ActiveMcpToolExecution,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var elapsedSec by remember(execution.callId) { mutableLongStateOf(0L) }
    LaunchedEffect(execution.callId, execution.startedAtMillis) {
        while (true) {
            elapsedSec = ((System.currentTimeMillis() - execution.startedAtMillis) / 1000L).coerceAtLeast(0L)
            delay(500L)
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = aetherCardBorder(),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${execution.serverName} • ${execution.toolName} (${elapsedSec}s)",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = execution.statusText,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            OutlinedButton(
                onClick = onCancel,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.testTag("mcp_cancel_active_call_button"),
            ) {
                Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Cancel")
            }
        }
    }
}
