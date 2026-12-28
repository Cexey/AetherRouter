package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.ContextAndCostEstimator
import com.example.core.SkillMarkdownCodec
import com.example.data.model.SkillDocument
import com.example.data.model.SkillReferenceDoc
import com.example.data.model.SkillStarterTemplate
import com.example.ui.theme.JetBrainsMonoFontFamily

/**
 * Full-screen Skills Studio overlay for managing portable `SKILL.md` modules,
 * importing `.md` / `SKILL.md` / `.zip` skill packs, authoring with live Markdown preview,
 * exporting/sharing individual `SKILL.md` files, and toggling Global / Per-Chat / Slash activation.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SkillsStudioOverlay(
    skills: List<SkillDocument>,
    activeSkillIdsForChat: Set<String>,
    onClose: () -> Unit,
    onUploadSkillFileClick: () -> Unit,
    onSaveSkill: (
        existingId: String?,
        name: String,
        slug: String,
        description: String,
        instructionsMarkdown: String,
        tags: List<String>,
        extraFrontmatterYaml: String,
        bundledReferences: List<SkillReferenceDoc>,
        isGlobalDefault: Boolean,
        enableInCurrentChat: Boolean,
        sourceFileName: String,
    ) -> Unit,
    onDeleteSkill: (String) -> Unit,
    onToggleSkillForChat: (String) -> Unit,
    onToggleSkillGlobalDefault: (String) -> Unit,
    onStageOneShotAndClose: (String) -> Unit,
    onExportSkillSaf: (SkillDocument) -> Unit,
    onShareSkillFile: (SkillDocument) -> Unit,
    onShowMessage: (String) -> Unit,
) {
    var editorDraft by remember { mutableStateOf<SkillEditorDraft?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var filterTab by remember { mutableIntStateOf(0) } // 0 = All, 1 = Active Here, 2 = Global
    var pendingDeleteSkill by remember { mutableStateOf<SkillDocument?>(null) }

    BackHandler {
        if (editorDraft != null) {
            editorDraft = null
        } else {
            onClose()
        }
    }

    val currentDraft = editorDraft
    if (currentDraft != null) {
        SkillEditorPanel(
            initialDraft = currentDraft,
            onBack = { editorDraft = null },
            onSave = { existingId, name, slug, desc, body, tags, extraYaml, refs, isGlobal, enableInChat, sourceFile ->
                onSaveSkill(
                    existingId,
                    name,
                    slug,
                    desc,
                    body,
                    tags,
                    extraYaml,
                    refs,
                    isGlobal,
                    enableInChat,
                    sourceFile,
                )
                editorDraft = null
            },
            onExportSaf = onExportSkillSaf,
            onShareFile = onShareSkillFile,
            onCopyToast = onShowMessage,
        )
        return
    }

    val filteredSkills = remember(skills, activeSkillIdsForChat, searchQuery, filterTab) {
        val needle = searchQuery.trim().lowercase()
        skills.filter { skill ->
            val matchesFilter = when (filterTab) {
                1 -> skill.id in activeSkillIdsForChat
                2 -> skill.isGlobalDefault
                else -> true
            }
            val matchesQuery = needle.isEmpty() ||
                skill.name.lowercase().contains(needle) ||
                skill.slug.lowercase().contains(needle) ||
                skill.description.lowercase().contains(needle) ||
                skill.tags.any { it.lowercase().contains(needle) }
            matchesFilter && matchesQuery
        }
    }

    val activeCount = activeSkillIdsForChat.size
    val globalCount = remember(skills) { skills.count { it.isGlobalDefault } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(aetherSubtleAuraBrush(alpha = 0.16f))
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Top Studio Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("skills_studio_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Close Skills Studio",
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Skills Studio",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${skills.size} saved • $activeCount active in chat • SKILL.md & ZIP",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Primary Action Row: Upload SKILL.md / ZIP + Create New
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onUploadSkillFileClick,
                    colors = aetherSlateButtonColors(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("skills_upload_file_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FileUpload,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Upload .md / .zip", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    onClick = {
                        editorDraft = SkillEditorDraft(enableInCurrentChat = true)
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("skills_create_new_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("New SKILL.md", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            // Search & Filter Chips
            if (skills.isNotEmpty()) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search skills, /slug, or tags…") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Outlined.Close, contentDescription = "Clear skill search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = aetherTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("skills_search_input"),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = filterTab == 0,
                        onClick = { filterTab = 0 },
                        colors = aetherFilterChipColors(),
                        border = aetherFilterChipBorder(selected = filterTab == 0),
                        label = { Text("All (${skills.size})") },
                        modifier = Modifier.testTag("skills_filter_all"),
                    )
                    FilterChip(
                        selected = filterTab == 1,
                        onClick = { filterTab = 1 },
                        colors = aetherFilterChipColors(),
                        border = aetherFilterChipBorder(selected = filterTab == 1),
                        label = { Text("Active Here ($activeCount)") },
                        modifier = Modifier.testTag("skills_filter_active"),
                    )
                    FilterChip(
                        selected = filterTab == 2,
                        onClick = { filterTab = 2 },
                        colors = aetherFilterChipColors(),
                        border = aetherFilterChipBorder(selected = filterTab == 2),
                        label = { Text("Global ($globalCount)") },
                        modifier = Modifier.testTag("skills_filter_global"),
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                // Starter Templates Strip (always handy for one-tap creation)
                item(key = "starter_templates_section") {
                    StarterSkillTemplatesStrip(
                        templates = SkillMarkdownCodec.STARTER_TEMPLATES,
                        onPickTemplate = { tpl ->
                            editorDraft = SkillEditorDraft(
                                name = tpl.name,
                                slug = tpl.slug,
                                description = tpl.description,
                                instructionsMarkdown = tpl.instructionsMarkdown,
                                tagsText = tpl.tags.joinToString(", "),
                                enableInCurrentChat = true,
                            )
                        },
                    )
                }

                if (skills.isEmpty()) {
                    item(key = "empty_skills_card") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = aetherCardBorder(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("skills_empty_state_card"),
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Bolt,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(34.dp),
                                )
                                Text(
                                    text = "No SKILL.md files saved yet",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                )
                                Text(
                                    text = "Upload any standard SKILL.md, plain .md guide, or .zip skill pack, tap a starter template above, or author your own encrypted skill with live Markdown preview.",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                )
                            }
                        }
                    }
                } else if (filteredSkills.isEmpty()) {
                    item(key = "no_matches_skills") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = aetherCardBorder(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "No skills match your current filter.",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                } else {
                    items(items = filteredSkills, key = { it.id }) { skill ->
                        val isActiveInChat = skill.id in activeSkillIdsForChat
                        SkillLibraryCard(
                            skill = skill,
                            isActiveInChat = isActiveInChat,
                            onToggleActiveInChat = { onToggleSkillForChat(skill.id) },
                            onToggleGlobalDefault = { onToggleSkillGlobalDefault(skill.id) },
                            onStageSlash = { onStageOneShotAndClose(skill.id) },
                            onEdit = {
                                editorDraft = SkillEditorDraft(
                                    existingId = skill.id,
                                    name = skill.name,
                                    slug = skill.slug,
                                    description = skill.description,
                                    instructionsMarkdown = skill.instructionsMarkdown,
                                    tagsText = skill.tags.joinToString(", "),
                                    extraFrontmatterYaml = skill.extraFrontmatterYaml,
                                    bundledReferences = skill.bundledReferences,
                                    isGlobalDefault = skill.isGlobalDefault,
                                    enableInCurrentChat = isActiveInChat,
                                    sourceFileName = skill.sourceFileName,
                                )
                            },
                            onExportSaf = { onExportSkillSaf(skill) },
                            onShare = { onShareSkillFile(skill) },
                            onDelete = { pendingDeleteSkill = skill },
                        )
                    }
                }
            }
        }
    }

    pendingDeleteSkill?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteSkill = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("Delete Skill?") },
            text = {
                Text("Remove \"${target.name}\" (/${target.slug}) from your encrypted vault? You can export its SKILL.md first if you want a backup copy.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteSkill(target.id)
                        pendingDeleteSkill = null
                    },
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteSkill = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun StarterSkillTemplatesStrip(
    templates: List<SkillStarterTemplate>,
    onPickTemplate: (SkillStarterTemplate) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = "Starter SKILL.md Templates",
                style = MaterialTheme.typography.labelLarge.copy(
                    color = MaterialTheme.colorScheme.tertiary,
                    fontWeight = FontWeight.Bold,
                ),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            templates.forEach { tpl ->
                Surface(
                    onClick = { onPickTemplate(tpl) },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = aetherCardBorder(),
                    modifier = Modifier
                        .width(196.dp)
                        .testTag("skill_template_${tpl.slug}"),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = tpl.name,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "/${tpl.slug}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                color = MaterialTheme.colorScheme.secondary,
                            ),
                        )
                        Text(
                            text = tpl.description,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SkillLibraryCard(
    skill: SkillDocument,
    isActiveInChat: Boolean,
    onToggleActiveInChat: () -> Unit,
    onToggleGlobalDefault: () -> Unit,
    onStageSlash: () -> Unit,
    onEdit: () -> Unit,
    onExportSaf: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    val estTokens = remember(skill) { skill.estimatedTokens() }

    Surface(
        onClick = onEdit,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = aetherCardBorder(
            selected = isActiveInChat,
            accent = MaterialTheme.colorScheme.secondary,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("skill_card_${skill.slug}"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = skill.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (skill.isGlobalDefault) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                            ) {
                                Text(
                                    text = "Global",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "/${skill.slug}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                color = MaterialTheme.colorScheme.secondary,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                        Text(
                            text = "~${ContextAndCostEstimator.formatCompactCount(estTokens)} tok",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                        if (skill.bundledReferences.isNotEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Icon(
                                    Icons.Outlined.Description,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = "+${skill.bundledReferences.size} refs",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = MaterialTheme.colorScheme.tertiary,
                                    ),
                                )
                            }
                        }
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Switch(
                        checked = isActiveInChat,
                        onCheckedChange = { onToggleActiveInChat() },
                        modifier = Modifier.testTag("skill_chat_toggle_${skill.slug}"),
                    )
                    Text(
                        text = if (isActiveInChat) "Active" else if (skill.isGlobalDefault) "Muted" else "Off",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (isActiveInChat) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
            }

            if (skill.description.isNotBlank()) {
                Text(
                    text = skill.description,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (skill.tags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    skill.tags.take(6).forEach { tag ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Text(
                                text = "#$tag",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = MaterialTheme.colorScheme.primary,
                                ),
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Action Row (all IconButtons preserve full 48dp Material touch target)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TextButton(
                        onClick = onStageSlash,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("skill_stage_slash_${skill.slug}"),
                    ) {
                        Icon(
                            Icons.Outlined.Bolt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Run 1-Shot", style = MaterialTheme.typography.labelMedium)
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onToggleGlobalDefault,
                        modifier = Modifier.testTag("skill_global_toggle_${skill.slug}"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Public,
                            contentDescription = if (skill.isGlobalDefault) "Remove global default" else "Set as global default",
                            tint = if (skill.isGlobalDefault) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.testTag("skill_edit_${skill.slug}"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Edit ${skill.name}",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    IconButton(
                        onClick = onExportSaf,
                        modifier = Modifier.testTag("skill_export_${skill.slug}"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = "Save ${skill.suggestedFileName()}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    IconButton(
                        onClick = onShare,
                        modifier = Modifier.testTag("skill_share_${skill.slug}"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = "Share ${skill.suggestedFileName()}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("skill_delete_${skill.slug}"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete ${skill.name}",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
        }
    }
}
