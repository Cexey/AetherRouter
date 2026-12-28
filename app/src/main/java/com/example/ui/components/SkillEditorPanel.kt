package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Visibility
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.ContextAndCostEstimator
import com.example.core.SkillMarkdownCodec
import com.example.data.model.SkillDocument
import com.example.data.model.SkillReferenceDoc
import com.example.ui.theme.JetBrainsMonoFontFamily

internal data class SkillEditorDraft(
    val existingId: String? = null,
    val name: String = "",
    val slug: String = "",
    val description: String = "",
    val instructionsMarkdown: String = "",
    val tagsText: String = "",
    val extraFrontmatterYaml: String = "",
    val bundledReferences: List<SkillReferenceDoc> = emptyList(),
    val isGlobalDefault: Boolean = false,
    val enableInCurrentChat: Boolean = true,
    val sourceFileName: String = "",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SkillEditorPanel(
    initialDraft: SkillEditorDraft,
    onBack: () -> Unit,
    onSave: (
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
    onExportSaf: (SkillDocument) -> Unit,
    onShareFile: (SkillDocument) -> Unit,
    onCopyToast: (String) -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Write, 1 = Preview, 2 = Raw SKILL.md
    var name by remember(initialDraft) { mutableStateOf(initialDraft.name) }
    var slug by remember(initialDraft) { mutableStateOf(initialDraft.slug) }
    var slugManuallyEdited by remember(initialDraft) { mutableStateOf(initialDraft.existingId != null || initialDraft.slug.isNotBlank()) }
    var description by remember(initialDraft) { mutableStateOf(initialDraft.description) }
    var instructions by remember(initialDraft) { mutableStateOf(initialDraft.instructionsMarkdown) }
    var tagsText by remember(initialDraft) { mutableStateOf(initialDraft.tagsText) }
    var isGlobalDefault by remember(initialDraft) { mutableStateOf(initialDraft.isGlobalDefault) }
    var enableInCurrentChat by remember(initialDraft) { mutableStateOf(initialDraft.enableInCurrentChat) }
    var references by remember(initialDraft) { mutableStateOf(initialDraft.bundledReferences) }
    var refsExpanded by remember { mutableStateOf(false) }

    val parsedTags = remember(tagsText) {
        tagsText.split(',').map { it.trim() }.filter { it.isNotBlank() }.distinct().take(12)
    }

    val previewSkill = remember(
        initialDraft.existingId,
        name,
        slug,
        description,
        instructions,
        parsedTags,
        initialDraft.extraFrontmatterYaml,
        references,
        isGlobalDefault,
        initialDraft.sourceFileName,
    ) {
        SkillDocument(
            id = initialDraft.existingId ?: "draft_preview",
            name = name.ifBlank { "Untitled Skill" },
            slug = SkillMarkdownCodec.slugify(slug.ifBlank { name }),
            description = description.trim(),
            instructionsMarkdown = instructions,
            tags = parsedTags,
            extraFrontmatterYaml = initialDraft.extraFrontmatterYaml,
            bundledReferences = references,
            isGlobalDefault = isGlobalDefault,
            sourceFileName = initialDraft.sourceFileName,
        )
    }

    val rawSkillMarkdown = remember(previewSkill) {
        SkillMarkdownCodec.toSkillMarkdown(previewSkill)
    }
    val estTokens = remember(previewSkill) { previewSkill.estimatedTokens() }
    val canSave = name.isNotBlank() && instructions.isNotBlank()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Editor Top Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("skill_editor_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back to Skills Library",
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (initialDraft.existingId == null) "Create SKILL.md" else "Edit SKILL.md",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "/${previewSkill.slug} • ~${ContextAndCostEstimator.formatCompactCount(estTokens)} tok",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            color = MaterialTheme.colorScheme.secondary,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Button(
                    enabled = canSave,
                    onClick = {
                        onSave(
                            initialDraft.existingId,
                            name.trim(),
                            SkillMarkdownCodec.slugify(slug.ifBlank { name }),
                            description.trim(),
                            instructions.trim(),
                            parsedTags,
                            initialDraft.extraFrontmatterYaml,
                            references,
                            isGlobalDefault,
                            enableInCurrentChat,
                            initialDraft.sourceFileName,
                        )
                    },
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("skill_editor_save_button"),
                ) {
                    Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save")
                }
            }

            // 3-Mode Tab Bar: Write / Preview / Raw SKILL.md
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    colors = aetherFilterChipColors(),
                    border = aetherFilterChipBorder(selected = selectedTab == 0),
                    leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(15.dp)) },
                    label = { Text("Write") },
                    modifier = Modifier.testTag("skill_editor_tab_write"),
                )
                FilterChip(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    colors = aetherFilterChipColors(),
                    border = aetherFilterChipBorder(selected = selectedTab == 1),
                    leadingIcon = { Icon(Icons.Outlined.Visibility, contentDescription = null, modifier = Modifier.size(15.dp)) },
                    label = { Text("Preview") },
                    modifier = Modifier.testTag("skill_editor_tab_preview"),
                )
                FilterChip(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    colors = aetherFilterChipColors(),
                    border = aetherFilterChipBorder(selected = selectedTab == 2),
                    leadingIcon = { Icon(Icons.Outlined.Code, contentDescription = null, modifier = Modifier.size(15.dp)) },
                    label = { Text("Raw SKILL.md") },
                    modifier = Modifier.testTag("skill_editor_tab_raw"),
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            when (selectedTab) {
                0 -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { next ->
                                name = next
                                if (!slugManuallyEdited) {
                                    slug = SkillMarkdownCodec.slugify(next, fallback = "")
                                }
                            },
                            label = { Text("Skill Name *") },
                            placeholder = { Text("e.g. Kotlin & Compose Architect") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = aetherTextFieldColors(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("skill_editor_name_input"),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = slug,
                                onValueChange = { next ->
                                    slugManuallyEdited = true
                                    slug = next.lowercase().filter { it.isLetterOrDigit() || it == '-' || it == '_' }
                                },
                                label = { Text("Slash Trigger") },
                                prefix = {
                                    Text(
                                        text = "/",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        color = MaterialTheme.colorScheme.secondary,
                                        fontWeight = FontWeight.Bold,
                                    )
                                },
                                placeholder = { Text("kotlin-compose") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = aetherTextFieldColors(),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("skill_editor_slug_input"),
                            )
                            OutlinedTextField(
                                value = tagsText,
                                onValueChange = { tagsText = it },
                                label = { Text("Tags") },
                                placeholder = { Text("kotlin, ui, review") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = aetherTextFieldColors(),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("skill_editor_tags_input"),
                            )
                        }

                        OutlinedTextField(
                            value = description,
                            onValueChange = { description = it },
                            label = { Text("Description (YAML Frontmatter)") },
                            placeholder = { Text("Short summary of when and how the model should apply this skill") },
                            minLines = 2,
                            maxLines = 3,
                            shape = RoundedCornerShape(14.dp),
                            colors = aetherTextFieldColors(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("skill_editor_description_input"),
                        )

                        // Activation Switches Card
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = aetherCardBorder(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Global Default",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        )
                                        Text(
                                            text = "Auto-active in every chat unless muted per chat",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            ),
                                        )
                                    }
                                    Switch(
                                        checked = isGlobalDefault,
                                        onCheckedChange = {
                                            isGlobalDefault = it
                                            if (it) enableInCurrentChat = true
                                        },
                                        modifier = Modifier.testTag("skill_editor_global_switch"),
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Active in Current Chat",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        )
                                        Text(
                                            text = "Inject this skill into the active conversation now",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            ),
                                        )
                                    }
                                    Switch(
                                        checked = enableInCurrentChat,
                                        onCheckedChange = { enableInCurrentChat = it },
                                        modifier = Modifier.testTag("skill_editor_active_chat_switch"),
                                    )
                                }
                            }
                        }

                        if (references.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = aetherCardBorder(selected = refsExpanded, accent = MaterialTheme.colorScheme.tertiary),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { refsExpanded = !refsExpanded }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Description,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.tertiary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Bundled ZIP References (${references.size})",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            modifier = Modifier.weight(1f),
                                        )
                                        Icon(
                                            imageVector = if (refsExpanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                                            contentDescription = "Toggle references",
                                        )
                                    }
                                    if (refsExpanded) {
                                        references.forEachIndexed { index, ref ->
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = ref.path,
                                                        style = MaterialTheme.typography.labelMedium.copy(
                                                            fontFamily = JetBrainsMonoFontFamily,
                                                            color = MaterialTheme.colorScheme.tertiary,
                                                        ),
                                                    )
                                                    Text(
                                                        text = "${ref.content.length} chars • ~${ContextAndCostEstimator.estimateTokens(ref.content)} tok",
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        ),
                                                    )
                                                }
                                                IconButton(
                                                    onClick = {
                                                        references = references.filterIndexed { i, _ -> i != index }
                                                    },
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.DeleteOutline,
                                                        contentDescription = "Remove reference ${ref.path}",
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

                        OutlinedTextField(
                            value = instructions,
                            onValueChange = { instructions = it },
                            label = { Text("Skill Instructions (Markdown) *") },
                            placeholder = { Text("# Instructions\n\nWrite rules, checklists, formatting guides, or domain workflows...") },
                            minLines = 10,
                            maxLines = 22,
                            shape = RoundedCornerShape(14.dp),
                            colors = aetherTextFieldColors(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 220.dp)
                                .testTag("skill_editor_body_input"),
                        )

                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }

                1 -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Styled Frontmatter Summary Card
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = aetherCardBorder(selected = true, accent = MaterialTheme.colorScheme.secondary),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = previewSkill.name,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (isGlobalDefault) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = MaterialTheme.colorScheme.tertiaryContainer,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            ) {
                                                Icon(
                                                    Icons.Outlined.Public,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                                    modifier = Modifier.size(12.dp),
                                                )
                                                Text(
                                                    text = "Global",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                        fontWeight = FontWeight.SemiBold,
                                                    ),
                                                )
                                            }
                                        }
                                    }
                                }
                                Text(
                                    text = "/${previewSkill.slug}",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        color = MaterialTheme.colorScheme.secondary,
                                    ),
                                )
                                if (previewSkill.description.isNotBlank()) {
                                    Text(
                                        text = previewSkill.description,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        ),
                                    )
                                }
                                if (parsedTags.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        parsedTags.forEach { tag ->
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            ) {
                                                Text(
                                                    text = "#$tag",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        color = MaterialTheme.colorScheme.primary,
                                                    ),
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Rendered Markdown Preview
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = aetherCardBorder(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("skill_editor_markdown_preview"),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                if (instructions.isBlank()) {
                                    Text(
                                        text = "Nothing to preview yet. Switch to Write to add Markdown instructions.",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        ),
                                    )
                                } else {
                                    MarkdownContent(
                                        markdown = instructions,
                                        onCopyCode = { onCopyToast("Code copied") },
                                    )
                                }
                                if (references.isNotEmpty()) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Text(
                                        text = "Bundled References (${references.size})",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            color = MaterialTheme.colorScheme.tertiary,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                    )
                                    references.forEach { ref ->
                                        Text(
                                            text = ref.path,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                color = MaterialTheme.colorScheme.secondary,
                                            ),
                                        )
                                        MarkdownContent(
                                            markdown = ref.content,
                                            onCopyCode = { onCopyToast("Code copied") },
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }

                else -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(rawSkillMarkdown))
                                    onCopyToast("Copied raw SKILL.md to clipboard")
                                },
                                colors = aetherSlateButtonColors(),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("skill_raw_copy_button"),
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Copy", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { onExportSaf(previewSkill) },
                                colors = aetherSlateButtonColors(),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("skill_raw_save_file_button"),
                            ) {
                                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Save .md", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { onShareFile(previewSkill) },
                                colors = aetherSlateButtonColors(),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("skill_raw_share_button"),
                            ) {
                                Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Share", maxLines = 1)
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = aetherCardBorder(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("skill_editor_raw_output"),
                        ) {
                            SelectionContainer {
                                Text(
                                    text = rawSkillMarkdown,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    ),
                                    modifier = Modifier.padding(14.dp),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        }
    }
}
