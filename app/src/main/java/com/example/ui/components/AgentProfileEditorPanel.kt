package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AgentApprovalPolicy
import com.example.data.model.AgentMemoryScope
import com.example.data.model.AgentProfile
import com.example.data.model.CustomWebhookTool
import com.example.data.model.McpServerConfig
import com.example.data.model.ModelInfo
import com.example.data.model.PersonaCard
import com.example.data.model.SkillDocument
import kotlin.math.roundToInt

/**
 * Full-screen editor for creating or customizing a reusable Autonomous Agent Profile.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AgentProfileEditorPanel(
    initialProfile: AgentProfile?,
    allModels: List<ModelInfo>,
    skills: List<SkillDocument>,
    personas: List<PersonaCard>,
    mcpServers: List<McpServerConfig>,
    webhooks: List<CustomWebhookTool>,
    hasGitHubPat: Boolean,
    onSave: (profile: AgentProfile, activateNow: Boolean) -> Unit,
    onCancel: () -> Unit,
) {
    BackHandler(onBack = onCancel)

    var name by remember(initialProfile?.id) { mutableStateOf(initialProfile?.name.orEmpty()) }
    var tagline by remember(initialProfile?.id) { mutableStateOf(initialProfile?.tagline.orEmpty()) }
    var directive by remember(initialProfile?.id) { mutableStateOf(initialProfile?.systemDirective.orEmpty()) }
    var preferredModelId by remember(initialProfile?.id) { mutableStateOf(initialProfile?.preferredModelId.orEmpty()) }
    var linkedSkillIds by remember(initialProfile?.id) { mutableStateOf(initialProfile?.linkedSkillIds.orEmpty().toSet()) }
    var linkedPersonaId by remember(initialProfile?.id) { mutableStateOf(initialProfile?.linkedPersonaId) }
    var enablePlanner by remember(initialProfile?.id) { mutableStateOf(initialProfile?.enablePlannerTool ?: true) }
    var enableMemory by remember(initialProfile?.id) { mutableStateOf(initialProfile?.enableMemoryTools ?: true) }
    var enableGitHub by remember(initialProfile?.id) { mutableStateOf(initialProfile?.enableGitHubTools ?: false) }
    var enableVaultSearch by remember(initialProfile?.id) { mutableStateOf(initialProfile?.enableVaultSearchTool ?: true) }
    var enableWebSearch by remember(initialProfile?.id) { mutableStateOf(initialProfile?.enableWebSearch ?: true) }
    var selectedMcpIds by remember(initialProfile?.id) { mutableStateOf(initialProfile?.enabledMcpServerIds.orEmpty().toSet()) }
    var selectedWebhookIds by remember(initialProfile?.id) { mutableStateOf(initialProfile?.enabledWebhookIds.orEmpty().toSet()) }
    var maxStepsFloat by remember(initialProfile?.id) { mutableFloatStateOf((initialProfile?.maxAutonomousSteps ?: 12).toFloat()) }
    var approvalPolicy by remember(initialProfile?.id) {
        mutableStateOf(initialProfile?.approvalPolicy ?: AgentApprovalPolicy.AUTO_READ_CONFIRM_WRITE)
    }
    var memoryScope by remember(initialProfile?.id) {
        mutableStateOf(initialProfile?.memoryScope ?: AgentMemoryScope.GLOBAL_AND_AGENT)
    }
    var modelMenuExpanded by remember { mutableStateOf(false) }

    fun buildProfile(): AgentProfile = AgentProfile(
        id = initialProfile?.id ?: java.util.UUID.randomUUID().toString(),
        name = name.trim(),
        tagline = tagline.trim(),
        systemDirective = directive.trim(),
        preferredModelId = preferredModelId.trim(),
        linkedSkillIds = linkedSkillIds.toList(),
        linkedPersonaId = linkedPersonaId,
        enablePlannerTool = enablePlanner,
        enableMemoryTools = enableMemory,
        enableGitHubTools = enableGitHub,
        enableVaultSearchTool = enableVaultSearch,
        enableWebSearch = enableWebSearch,
        enabledMcpServerIds = selectedMcpIds.toList(),
        enabledWebhookIds = selectedWebhookIds.toList(),
        maxAutonomousSteps = maxStepsFloat.roundToInt().coerceIn(3, 25),
        approvalPolicy = approvalPolicy,
        memoryScope = memoryScope,
        updatedAt = System.currentTimeMillis(),
    )

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onCancel) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = if (initialProfile == null) "New Agent Profile" else "Edit Agent Profile",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Agent Name *") },
                    placeholder = { Text("e.g. GitHub Repo Engineer") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("agent_editor_name_input"),
                )
                OutlinedTextField(
                    value = tagline,
                    onValueChange = { tagline = it },
                    label = { Text("Short Tagline") },
                    placeholder = { Text("One-line role summary") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = directive,
                    onValueChange = { directive = it },
                    label = { Text("System Directive") },
                    placeholder = { Text("Mission rules, workflow steps, formatting standards…") },
                    minLines = 4,
                    maxLines = 10,
                    modifier = Modifier.fillMaxWidth().testTag("agent_editor_directive_input"),
                )

                // Preferred model picker
                val selectedModelLabel = allModels.firstOrNull { it.id == preferredModelId }?.name
                    ?: preferredModelId.ifBlank { "Use current chat model" }
                ExposedDropdownMenuBox(
                    expanded = modelMenuExpanded,
                    onExpandedChange = { modelMenuExpanded = !modelMenuExpanded },
                ) {
                    OutlinedTextField(
                        value = selectedModelLabel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Preferred Model") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = modelMenuExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                    )
                    ExposedDropdownMenu(
                        expanded = modelMenuExpanded,
                        onDismissRequest = { modelMenuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("Use current chat model") },
                            onClick = {
                                preferredModelId = ""
                                modelMenuExpanded = false
                            },
                        )
                        allModels.take(30).forEach { model ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "${model.name} (${model.id})",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                onClick = {
                                    preferredModelId = model.id
                                    modelMenuExpanded = false
                                },
                            )
                        }
                    }
                }

                // Autonomous step budget slider
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Max Autonomous Steps",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "${maxStepsFloat.roundToInt()} steps",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Slider(
                            value = maxStepsFloat,
                            onValueChange = { maxStepsFloat = it },
                            valueRange = 3f..25f,
                            steps = 21,
                            modifier = Modifier.fillMaxWidth().testTag("agent_editor_steps_slider"),
                        )
                        Text(
                            text = "Limits how many sequential tool rounds the agent can take before returning control.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // Approval Policy cards
                Text(
                    text = "Action Approval Policy",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AgentApprovalPolicy.entries.forEach { policy ->
                        val selected = approvalPolicy == policy
                        Surface(
                            onClick = { approvalPolicy = policy },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = policy.displayName,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = policy.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Selected policy",
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }

                // Built-in capabilities toggles
                Text(
                    text = "Built-In Agent Capabilities",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
                        AgentToggleRow(
                            title = "Visual Step Planner",
                            subtitle = "Publishes live checklist via agent_set_plan & agent_update_step",
                            checked = enablePlanner,
                            onCheckedChange = { enablePlanner = it },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        AgentToggleRow(
                            title = "Encrypted Long-Term Memory",
                            subtitle = "Save, recall, and delete persistent notes across chats",
                            checked = enableMemory,
                            onCheckedChange = { enableMemory = it },
                        )
                        if (enableMemory) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AgentMemoryScope.entries.forEach { scope ->
                                    FilterChip(
                                        selected = memoryScope == scope,
                                        onClick = { memoryScope = scope },
                                        label = { Text(scope.displayName) },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        AgentToggleRow(
                            title = "GitHub Repo Read & Commit",
                            subtitle = if (hasGitHubPat) {
                                "List repos/files, read code, and push approval-gated commits"
                            } else {
                                "Add your GitHub PAT in Settings to activate GitHub tools"
                            },
                            checked = enableGitHub,
                            onCheckedChange = { enableGitHub = it },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        AgentToggleRow(
                            title = "Encrypted Vault Chat Search",
                            subtitle = "Search past local conversations when context is needed",
                            checked = enableVaultSearch,
                            onCheckedChange = { enableVaultSearch = it },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        AgentToggleRow(
                            title = "Live Web Search & Fetch",
                            subtitle = "Enable live web grounding when this agent activates",
                            checked = enableWebSearch,
                            onCheckedChange = { enableWebSearch = it },
                        )
                    }
                }

                // Linked SKILL.md modules
                if (skills.isNotEmpty()) {
                    Text(
                        text = "Linked Skills (${linkedSkillIds.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        skills.forEach { skill ->
                            val selected = skill.id in linkedSkillIds
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    linkedSkillIds = if (selected) linkedSkillIds - skill.id else linkedSkillIds + skill.id
                                },
                                label = { Text("/${skill.slug}") },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }
                }

                // Linked Custom REST Webhooks
                if (webhooks.isNotEmpty()) {
                    Text(
                        text = "Custom REST Webhooks (${selectedWebhookIds.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        webhooks.forEach { wh ->
                            val selected = wh.id in selectedWebhookIds
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedWebhookIds = if (selected) selectedWebhookIds - wh.id else selectedWebhookIds + wh.id
                                },
                                label = { Text("${wh.normalizedMethod()} ${wh.name}") },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }
                }

                // Linked MCP Servers
                if (mcpServers.isNotEmpty()) {
                    Text(
                        text = "Linked MCP Tool Servers (${selectedMcpIds.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        mcpServers.forEach { srv ->
                            val selected = srv.id in selectedMcpIds
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedMcpIds = if (selected) selectedMcpIds - srv.id else selectedMcpIds + srv.id
                                },
                                label = { Text(srv.name) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }
                }

                // Linked Persona (optional)
                if (personas.isNotEmpty()) {
                    Text(
                        text = "Linked Persona (Optional)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = linkedPersonaId == null,
                            onClick = { linkedPersonaId = null },
                            label = { Text("None") },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                        personas.forEach { persona ->
                            FilterChip(
                                selected = linkedPersonaId == persona.id,
                                onClick = { linkedPersonaId = persona.id },
                                label = { Text(persona.name) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }

            // Sticky bottom action bar
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = { onSave(buildProfile(), false) },
                    enabled = name.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("agent_editor_save_button"),
                ) {
                    Text("Save Profile")
                }
                Button(
                    onClick = { onSave(buildProfile(), true) },
                    enabled = name.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("agent_editor_save_and_run_button"),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Save & Activate")
                }
            }
        }
    }
}

@Composable
private fun AgentToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}
