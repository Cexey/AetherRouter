package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Http
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AGENT_STARTER_TEMPLATES
import com.example.data.model.AgentMemoryCategory
import com.example.data.model.AgentMemoryEntry
import com.example.data.model.AgentProfile
import com.example.data.model.AgentToolRiskLevel
import com.example.data.model.CustomWebhookTool
import com.example.data.model.McpServerConfig
import com.example.data.model.ModelInfo
import com.example.data.model.PersonaCard
import com.example.data.model.SkillDocument
import com.example.data.model.VaultApiKey
import com.example.network.WebhookCallResult
import java.util.UUID

/**
 * Full-screen Agent Studio overlay combining:
 * 1. Agents (Reusable Profiles + 4 Starter Agent Templates)
 * 2. Memory (Encrypted Long-Term Memory Vault browser & editor)
 * 3. Webhooks (Custom REST Webhook Tool Builder & live Test Ping)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgentStudioOverlay(
    agentProfiles: List<AgentProfile>,
    activeAgent: AgentProfile?,
    agentMemories: List<AgentMemoryEntry>,
    customWebhooks: List<CustomWebhookTool>,
    allModels: List<ModelInfo>,
    skills: List<SkillDocument>,
    personas: List<PersonaCard>,
    mcpServers: List<McpServerConfig>,
    vaultApiKeys: List<VaultApiKey>,
    hasGitHubPat: Boolean,
    testingWebhookId: String?,
    lastWebhookTestResult: Pair<String, WebhookCallResult>?,
    onSaveAgentProfile: (profile: AgentProfile, activateNow: Boolean) -> Unit,
    onDeleteAgentProfile: (String) -> Unit,
    onActivateAgent: (AgentProfile) -> Unit,
    onDetachAgent: () -> Unit,
    onSaveAgentMemory: (AgentMemoryEntry) -> Unit,
    onDeleteAgentMemory: (String) -> Unit,
    onSaveCustomWebhook: (CustomWebhookTool) -> Unit,
    onDeleteCustomWebhook: (String) -> Unit,
    onToggleCustomWebhookEnabled: (String) -> Unit,
    onTestCustomWebhook: (CustomWebhookTool, Map<String, String>) -> Unit,
    onClearWebhookTestResult: () -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var editingAgent by remember { mutableStateOf<AgentProfile?>(null) }
    var creatingNewAgent by remember { mutableStateOf(false) }
    var editingWebhook by remember { mutableStateOf<CustomWebhookTool?>(null) }
    var creatingNewWebhook by remember { mutableStateOf(false) }
    var editingMemory by remember { mutableStateOf<AgentMemoryEntry?>(null) }
    var showAddMemoryDialog by remember { mutableStateOf(false) }

    if (creatingNewAgent || editingAgent != null) {
        AgentProfileEditorPanel(
            initialProfile = editingAgent,
            allModels = allModels,
            skills = skills,
            personas = personas,
            mcpServers = mcpServers,
            webhooks = customWebhooks,
            hasGitHubPat = hasGitHubPat,
            onSave = { profile, activate ->
                onSaveAgentProfile(profile, activate)
                creatingNewAgent = false
                editingAgent = null
                if (activate) onDismiss()
            },
            onCancel = {
                creatingNewAgent = false
                editingAgent = null
            },
        )
        return
    }

    if (creatingNewWebhook || editingWebhook != null) {
        val currentId = editingWebhook?.id
        val matchingResult = lastWebhookTestResult?.takeIf { currentId == null || it.first == currentId }?.second
        WebhookBuilderPanel(
            initialWebhook = editingWebhook,
            vaultApiKeys = vaultApiKeys,
            isTesting = testingWebhookId != null,
            lastTestResult = matchingResult,
            onTestWebhook = onTestCustomWebhook,
            onSave = { wh ->
                onSaveCustomWebhook(wh)
                creatingNewWebhook = false
                editingWebhook = null
                onClearWebhookTestResult()
            },
            onCancel = {
                creatingNewWebhook = false
                editingWebhook = null
                onClearWebhookTestResult()
            },
        )
        return
    }

    BackHandler(onBack = onDismiss)

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .testTag("agent_studio_overlay"),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("agent_studio_back_button"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Close Agent Studio")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Agent Studio",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = activeAgent?.let { "Active: ${it.name}" } ?: "Autonomous profiles, memory & webhooks",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val actionLabel = when (selectedTab) {
                    0 -> "New Agent"
                    1 -> "Add Memory"
                    else -> "New Webhook"
                }
                FilledTonalButton(
                    onClick = {
                        when (selectedTab) {
                            0 -> creatingNewAgent = true
                            1 -> showAddMemoryDialog = true
                            else -> creatingNewWebhook = true
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("agent_studio_primary_add_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(actionLabel)
                }
            }

            PrimaryTabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Agents (${agentProfiles.size})") },
                    modifier = Modifier.testTag("agent_studio_tab_agents"),
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Memory (${agentMemories.size})") },
                    modifier = Modifier.testTag("agent_studio_tab_memory"),
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Webhooks (${customWebhooks.size})") },
                    modifier = Modifier.testTag("agent_studio_tab_webhooks"),
                )
            }

            when (selectedTab) {
                0 -> AgentsTabContent(
                    agentProfiles = agentProfiles,
                    activeAgent = activeAgent,
                    onCreateFromTemplate = { template ->
                        editingAgent = template.profile.copy(id = UUID.randomUUID().toString())
                    },
                    onActivateAgent = { agent ->
                        onActivateAgent(agent)
                        onDismiss()
                    },
                    onDetachAgent = onDetachAgent,
                    onEditAgent = { editingAgent = it },
                    onDuplicateAgent = { agent ->
                        onSaveAgentProfile(
                            agent.copy(
                                id = UUID.randomUUID().toString(),
                                name = "${agent.name} Copy",
                                updatedAt = System.currentTimeMillis(),
                            ),
                            false,
                        )
                    },
                    onDeleteAgent = onDeleteAgentProfile,
                )
                1 -> MemoryVaultTabContent(
                    memories = agentMemories,
                    agentProfiles = agentProfiles,
                    onEditMemory = { editingMemory = it },
                    onDeleteMemory = onDeleteAgentMemory,
                )
                else -> WebhooksTabContent(
                    webhooks = customWebhooks,
                    onToggleEnabled = onToggleCustomWebhookEnabled,
                    onEditWebhook = {
                        onClearWebhookTestResult()
                        editingWebhook = it
                    },
                    onDeleteWebhook = onDeleteCustomWebhook,
                )
            }
        }
    }

    if (showAddMemoryDialog || editingMemory != null) {
        MemoryEntryEditorDialog(
            initialEntry = editingMemory,
            agentProfiles = agentProfiles,
            defaultAgentId = activeAgent?.id,
            onSave = { entry ->
                onSaveAgentMemory(entry)
                showAddMemoryDialog = false
                editingMemory = null
            },
            onDismiss = {
                showAddMemoryDialog = false
                editingMemory = null
            },
        )
    }
}

@Composable
private fun AgentsTabContent(
    agentProfiles: List<AgentProfile>,
    activeAgent: AgentProfile?,
    onCreateFromTemplate: (com.example.data.model.AgentStarterTemplate) -> Unit,
    onActivateAgent: (AgentProfile) -> Unit,
    onDetachAgent: () -> Unit,
    onEditAgent: (AgentProfile) -> Unit,
    onDuplicateAgent: (AgentProfile) -> Unit,
    onDeleteAgent: (String) -> Unit,
) {
    var search by rememberSaveable { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<AgentProfile?>(null) }

    val filtered = remember(agentProfiles, search) {
        val q = search.trim()
        if (q.isBlank()) agentProfiles else agentProfiles.filter {
            it.name.contains(q, ignoreCase = true) ||
                it.tagline.contains(q, ignoreCase = true) ||
                it.systemDirective.contains(q, ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search agent profiles…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = if (search.isNotEmpty()) {
                    {
                        IconButton(onClick = { search = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                } else null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Starter templates carousel
        item {
            Text(
                text = "Starter Agent Templates",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(AGENT_STARTER_TEMPLATES, key = { it.id }) { tpl ->
                    Surface(
                        onClick = { onCreateFromTemplate(tpl) },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.width(235.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    text = tpl.badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                            Text(
                                text = tpl.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = tpl.tagline,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Your Saved Agents (${filtered.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
        }

        if (filtered.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SmartToy,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp),
                        )
                        Text(
                            text = "No agent profiles yet",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Tap any Starter Template above or press New Agent to bundle skills, tools, memory, and safety guardrails.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { agent ->
                val isActive = activeAgent?.id == agent.id
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isActive) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    border = BorderStroke(
                        width = if (isActive) 1.5.dp else 1.dp,
                        color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = agent.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (isActive) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                ) {
                                    Text(
                                        text = "ACTIVE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                        if (agent.tagline.isNotBlank()) {
                            Text(
                                text = agent.tagline,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = "${agent.enabledToolSummary()} • Max ${agent.maxAutonomousSteps} steps",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (isActive) {
                                OutlinedButton(
                                    onClick = onDetachAgent,
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text("Exit Agent")
                                }
                            } else {
                                Button(
                                    onClick = { onActivateAgent(agent) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Activate")
                                }
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            IconButton(onClick = { onEditAgent(agent) }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit agent")
                            }
                            IconButton(onClick = { onDuplicateAgent(agent) }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate agent")
                            }
                            IconButton(onClick = { pendingDelete = agent }) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete agent",
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete '${target.name}'?") },
            text = { Text("Chats using this agent will switch back to standard chat mode. Global memories are preserved.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteAgent(target.id)
                        pendingDelete = null
                    },
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun MemoryVaultTabContent(
    memories: List<AgentMemoryEntry>,
    agentProfiles: List<AgentProfile>,
    onEditMemory: (AgentMemoryEntry) -> Unit,
    onDeleteMemory: (String) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var scopeFilter by rememberSaveable { mutableStateOf("all") } // "all" | "global" | "agent"
    val agentNameById = remember(agentProfiles) { agentProfiles.associate { it.id to it.name } }

    val filtered = remember(memories, query, scopeFilter) {
        val q = query.trim()
        memories.filter { m ->
            val scopeOk = when (scopeFilter) {
                "global" -> m.agentId == null
                "agent" -> m.agentId != null
                else -> true
            }
            val textOk = q.isBlank() ||
                m.key.contains(q, ignoreCase = true) ||
                m.content.contains(q, ignoreCase = true) ||
                m.category.label.contains(q, ignoreCase = true)
            scopeOk && textOk
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search encrypted memories…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = scopeFilter == "all",
                    onClick = { scopeFilter = "all" },
                    label = { Text("All (${memories.size})") },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
                FilterChip(
                    selected = scopeFilter == "global",
                    onClick = { scopeFilter = "global" },
                    label = { Text("Global") },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
                FilterChip(
                    selected = scopeFilter == "agent",
                    onClick = { scopeFilter = "agent" },
                    label = { Text("Agent-Scoped") },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
        if (filtered.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.Psychology, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                        Text("Encrypted Memory Vault is empty", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "Memories saved by your agents (or added manually) stay AES-256-GCM encrypted in Room and sync into .orvault backups.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { mem ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                            ) {
                                Text(
                                    text = mem.category.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                            Text(
                                text = mem.agentId?.let { agentNameById[it] ?: "Agent" } ?: "Global",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            IconButton(onClick = { onEditMemory(mem) }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit memory")
                            }
                            IconButton(onClick = { onDeleteMemory(mem.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete memory", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                        Text(
                            text = mem.key,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = mem.content,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WebhooksTabContent(
    webhooks: List<CustomWebhookTool>,
    onToggleEnabled: (String) -> Unit,
    onEditWebhook: (CustomWebhookTool) -> Unit,
    onDeleteWebhook: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (webhooks.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.Http, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                        Text("No Custom REST Webhooks yet", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "Connect n8n, Make, Zapier, Home Assistant, or any HTTPS JSON API as a callable agent tool with Vault secret headers.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(webhooks, key = { it.id }) { wh ->
                val isWrite = wh.effectiveRiskLevel() == AgentToolRiskLevel.WRITE
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    text = wh.normalizedMethod(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (isWrite) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
                            ) {
                                Text(
                                    text = if (isWrite) "Approval Gated" else "Read-Only",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isWrite) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            Switch(
                                checked = wh.isEnabled,
                                onCheckedChange = { onToggleEnabled(wh.id) },
                            )
                        }
                        Text(
                            text = wh.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = wh.urlTemplate,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (wh.description.isNotBlank()) {
                            Text(
                                text = wh.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(
                                onClick = { onEditWebhook(wh) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Edit & Test")
                            }
                            IconButton(onClick = { onDeleteWebhook(wh.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete webhook", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MemoryEntryEditorDialog(
    initialEntry: AgentMemoryEntry?,
    agentProfiles: List<AgentProfile>,
    defaultAgentId: String?,
    onSave: (AgentMemoryEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    var key by remember(initialEntry?.id) { mutableStateOf(initialEntry?.key.orEmpty()) }
    var content by remember(initialEntry?.id) { mutableStateOf(initialEntry?.content.orEmpty()) }
    var category by remember(initialEntry?.id) { mutableStateOf(initialEntry?.category ?: AgentMemoryCategory.FACT) }
    var isGlobal by remember(initialEntry?.id) { mutableStateOf(initialEntry?.agentId == null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialEntry == null) "Add Encrypted Memory" else "Edit Memory") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    label = { Text("Memory Key *") },
                    placeholder = { Text("e.g. default_branch or writing_style") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("memory_editor_key_input"),
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Content *") },
                    placeholder = { Text("Durable fact, preference, or project detail…") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth().testTag("memory_editor_content_input"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AgentMemoryCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.label) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
                if (defaultAgentId != null || initialEntry?.agentId != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = isGlobal,
                            onClick = { isGlobal = true },
                            label = { Text("Global") },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                        FilterChip(
                            selected = !isGlobal,
                            onClick = { isGlobal = false },
                            label = {
                                val targetId = initialEntry?.agentId ?: defaultAgentId
                                val label = agentProfiles.firstOrNull { it.id == targetId }?.name ?: "Active Agent"
                                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val targetAgentId = if (isGlobal) null else (initialEntry?.agentId ?: defaultAgentId)
                    onSave(
                        AgentMemoryEntry(
                            id = initialEntry?.id ?: UUID.randomUUID().toString(),
                            agentId = targetAgentId,
                            category = category,
                            key = key.trim(),
                            content = content.trim(),
                            createdAt = initialEntry?.createdAt ?: System.currentTimeMillis(),
                            updatedAt = System.currentTimeMillis(),
                        ),
                    )
                },
                enabled = key.isNotBlank() && content.isNotBlank(),
                modifier = Modifier.heightIn(min = 48.dp).testTag("memory_editor_save_button"),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
        },
    )
}
