package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.ImportExport
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.McpServerConfig
import com.example.data.model.McpServerHealthResult
import com.example.data.model.VaultApiKey
import com.example.ui.theme.LiveWebActiveColor

/**
 * Full-screen Universal MCP (Model Context Protocol) Tools Hub.
 * Supports Streamable HTTP (2025-03-26), live latency connection tester, per-tool switches,
 * revocable Always-Allow permissions, synced MCP slash prompts, and secret-safe mcp.json import/export.
 */
@Composable
fun McpToolsHubOverlay(
    servers: List<McpServerConfig>,
    vaultApiKeys: List<VaultApiKey>,
    isMcpToolsActiveForChat: Boolean,
    syncingServerId: String?,
    healthByServerId: Map<String, McpServerHealthResult> = emptyMap(),
    onClose: () -> Unit,
    onSaveServer: (id: String?, name: String, url: String, headerName: String, headerValue: String, vaultKeyId: String?, isEnabled: Boolean) -> Unit,
    onDeleteServer: (String) -> Unit,
    onTestAndSyncServer: (McpServerConfig) -> Unit,
    onToggleGlobalEnabled: (String) -> Unit,
    onToggleToolEnabled: (serverId: String, toolName: String) -> Unit = { _, _ -> },
    onRevokeAlwaysAllow: (serverId: String, toolName: String) -> Unit = { _, _ -> },
    onOpenImportExport: () -> Unit = {},
    onToggleChatMcpMaster: () -> Unit,
) {
    var editingServer by remember { mutableStateOf<Pair<Boolean, McpServerConfig?>>(false to null) }

    BackHandler(onBack = onClose)

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
            ) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.testTag("mcp_hub_back_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Close MCP Tools Hub")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Universal MCP Hub",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            )
                            Text(
                                text = "${servers.count { it.isEnabled }} enabled • Streamable HTTP (2025-03-26)",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }
                        IconButton(
                            onClick = onOpenImportExport,
                            modifier = Modifier.testTag("mcp_hub_import_export_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ImportExport,
                                contentDescription = "Import or export mcp.json",
                                tint = MaterialTheme.colorScheme.tertiary,
                            )
                        }
                        Button(
                            onClick = { editingServer = true to null },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("mcp_add_server_button"),
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add")
                        }
                    }

                    // One-tap current-chat MCP Tools toggle bar
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .border(
                                width = if (isMcpToolsActiveForChat) 1.5.dp else 1.dp,
                                color = if (isMcpToolsActiveForChat) LiveWebActiveColor else MaterialTheme.colorScheme.outlineVariant,
                                shape = RoundedCornerShape(14.dp),
                            ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "MCP & Media Tools in Current Chat",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                )
                                Text(
                                    text = if (isMcpToolsActiveForChat) {
                                        "Active — enabled tools & REST media connectors exposed to chat"
                                    } else {
                                        "Off — turn on to expose enabled MCP & Media tools to this chat"
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                )
                            }
                            Switch(
                                checked = isMcpToolsActiveForChat,
                                onCheckedChange = { onToggleChatMcpMaster() },
                                modifier = Modifier.testTag("mcp_hub_chat_master_toggle"),
                            )
                        }
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }

            if (servers.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Extension,
                            contentDescription = null,
                            modifier = Modifier.size(44.dp),
                            tint = MaterialTheme.colorScheme.tertiary,
                        )
                        Text(
                            text = "No MCP servers connected",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            text = "Add any Streamable HTTP MCP endpoint or import a standard mcp.json file to discover tools, slash prompts, and live latency.",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                        OutlinedButton(onClick = onOpenImportExport) {
                            Icon(Icons.Outlined.ImportExport, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Import mcp.json")
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(items = servers, key = { it.id }) { server ->
                        val isSyncing = syncingServerId == server.id
                        val linkedKey = server.vaultKeyId?.let { kid -> vaultApiKeys.firstOrNull { it.id == kid } }
                        McpServerCard(
                            server = server,
                            linkedKeyLabel = linkedKey?.label,
                            isSyncing = isSyncing,
                            health = healthByServerId[server.id],
                            onToggleGlobalEnabled = { onToggleGlobalEnabled(server.id) },
                            onTestAndSync = { onTestAndSyncServer(server) },
                            onToggleToolEnabled = { toolName -> onToggleToolEnabled(server.id, toolName) },
                            onRevokeAlwaysAllow = { toolName -> onRevokeAlwaysAllow(server.id, toolName) },
                            onEdit = { editingServer = true to server },
                            onDelete = { onDeleteServer(server.id) },
                        )
                    }
                }
            }
        }
    }

    if (editingServer.first) {
        UniversalMcpServerFormDialog(
            existing = editingServer.second,
            vaultApiKeys = vaultApiKeys,
            onDismiss = { editingServer = false to null },
            onSave = { id, name, url, headerName, headerVal, keyId, enabled ->
                onSaveServer(id, name, url, headerName, headerVal, keyId, enabled)
                editingServer = false to null
            },
        )
    }
}

@Composable
private fun McpServerCard(
    server: McpServerConfig,
    linkedKeyLabel: String?,
    isSyncing: Boolean,
    health: McpServerHealthResult?,
    onToggleGlobalEnabled: () -> Unit,
    onTestAndSync: () -> Unit,
    onToggleToolEnabled: (String) -> Unit,
    onRevokeAlwaysAllow: (String) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var expandedTools by remember { mutableStateOf(false) }
    val enabledCount = server.enabledTools().size

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (server.isEnabled) 1.5.dp else 1.dp,
                color = if (server.isEnabled) LiveWebActiveColor else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(16.dp),
            ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = server.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (linkedKeyLabel != null) {
                            Icon(
                                imageVector = Icons.Outlined.Link,
                                contentDescription = "Linked to vault key $linkedKeyLabel",
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(14.dp),
                            )
                        } else if (server.authHeaderValue.isNotBlank()) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = "Encrypted auth token configured",
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                    Text(
                        text = server.endpointUrl,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (linkedKeyLabel != null) {
                        Text(
                            text = "Auth: Vault Key ($linkedKeyLabel)",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = MaterialTheme.colorScheme.tertiary,
                            ),
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (server.isEnabled) "Enabled" else "Paused",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (server.isEnabled) LiveWebActiveColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                    Switch(
                        checked = server.isEnabled,
                        onCheckedChange = { onToggleGlobalEnabled() },
                        modifier = Modifier.testTag("mcp_global_toggle_${server.id}"),
                    )
                }
            }

            // Live health & latency badge row
            val displayLatency = health?.latencyMs ?: server.lastLatencyMs
            if (health != null || displayLatency > 0L || server.prompts.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (health != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (health.ok) LiveWebActiveColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.errorContainer,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                Icon(
                                    imageVector = if (health.ok) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (health.ok) LiveWebActiveColor else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = health.message,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (health.ok) LiveWebActiveColor else MaterialTheme.colorScheme.onErrorContainer,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    } else if (displayLatency > 0L) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = LiveWebActiveColor.copy(alpha = 0.14f),
                        ) {
                            Text(
                                text = "Last ping ${displayLatency}ms",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = LiveWebActiveColor,
                                    fontWeight = FontWeight.Medium,
                                ),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                    if (server.prompts.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                        ) {
                            Text(
                                text = "${server.prompts.size} /prompt(s)",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    fontWeight = FontWeight.Medium,
                                ),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }

            // Revocable Always-Allowed Trust Chips
            if (server.alwaysAllowedToolNames.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    server.alwaysAllowedToolNames.forEach { allowedTool ->
                        AssistChip(
                            onClick = { onRevokeAlwaysAllow(allowedTool) },
                            leadingIcon = {
                                Icon(Icons.Outlined.Shield, contentDescription = null, modifier = Modifier.size(14.dp))
                            },
                            label = { Text("Trusted: $allowedTool (Revoke)", style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onTestAndSync,
                    enabled = !isSyncing,
                    colors = aetherSlateButtonColors(),
                    border = aetherCardBorder(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("mcp_test_sync_button_${server.id}"),
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.NetworkCheck,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isSyncing) "Testing…" else "Test & Sync")
                }
                if (server.tools.isNotEmpty()) {
                    TextButton(
                        onClick = { expandedTools = !expandedTools },
                        modifier = Modifier.testTag("mcp_inspect_tools_${server.id}"),
                    ) {
                        Text(if (expandedTools) "Hide ($enabledCount/${server.tools.size})" else "Tools ($enabledCount/${server.tools.size})")
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = onEdit, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Outlined.Edit, contentDescription = "Edit ${server.name}", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                    Icon(
                        Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete ${server.name}",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            if (expandedTools && server.tools.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    server.tools.forEach { tool ->
                        val toolEnabled = tool.name !in server.disabledToolNames
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Build,
                                contentDescription = null,
                                tint = if (toolEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tool.name,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (toolEnabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                )
                                if (tool.description.isNotBlank()) {
                                    Text(
                                        text = tool.description,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        ),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Switch(
                                checked = toolEnabled,
                                onCheckedChange = { onToggleToolEnabled(tool.name) },
                                modifier = Modifier.testTag("mcp_tool_switch_${server.id}_${tool.name}"),
                            )
                        }
                    }
                }
            }
        }
    }
}
