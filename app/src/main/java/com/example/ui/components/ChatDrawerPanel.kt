package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.LiveClockProvider
import com.example.data.model.Conversation
import com.example.data.model.Folder
import com.example.data.model.OpenRouterUsageSnapshot
import com.example.ui.theme.parseHexColorOrNull

@Composable
fun ChatDrawerBody(
    folders: List<Folder>,
    selectedFolderFilterId: String?,
    conversations: List<Conversation>,
    activeConversationId: String?,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onSelectFolderFilter: (String?) -> Unit,
    onCreateFolderClick: () -> Unit,
    onEditFolderClick: (Folder) -> Unit,
    onNewChat: () -> Unit,
    onSelectConversation: (String) -> Unit,
    onTogglePinConversation: (String) -> Unit,
    onMoveConversationClick: (Conversation) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onOpenPersonaStudio: () -> Unit,
    onOpenSkillsStudio: () -> Unit = {},
    skillsCount: Int = 0,
    activeSkillsCount: Int = 0,
    onOpenAgentStudio: () -> Unit = {},
    agentsCount: Int = 0,
    activeAgentName: String? = null,
    onOpenMcpHub: () -> Unit,
    onOpenModelCompare: () -> Unit = {},
    onOpenWebSampler: () -> Unit = {},
    onOpenAppearanceStudio: () -> Unit,
    onOpenSettings: () -> Unit,
    usageSnapshot: OpenRouterUsageSnapshot? = null,
    hasApiKey: Boolean = false,
    isLoadingUsage: Boolean = false,
    onOpenUsageStudio: () -> Unit = {},
    onOpenGitHubStudio: () -> Unit = {},
    onOpenMediaStudio: () -> Unit = {},
    mediaCreationsCount: Int = 0,
    use24HourClock: Boolean = false,
    nowEpochMillis: Long = System.currentTimeMillis(),
    modifier: Modifier = Modifier,
) {
    val folderById = remember(folders) { folders.associateBy { it.id } }

    val cobaltAccent = MaterialTheme.colorScheme.primary
    val goldAccent = MaterialTheme.colorScheme.tertiary

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(aetherSubtleAuraBrush(alpha = 0.14f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AetherCrystalEmblem(
                    size = 34.dp,
                    cornerRadius = 10.dp,
                    showHalo = false,
                    contentDescription = "AetherRouter",
                    modifier = Modifier.testTag("drawer_header_logo"),
                )
                Text(
                    text = "AetherRouter",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    onClick = onCreateFolderClick,
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = aetherCardBorder(),
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("drawer_new_project_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.CreateNewFolder,
                            contentDescription = "New project folder",
                            tint = goldAccent,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
                Surface(
                    onClick = onNewChat,
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = aetherCardBorder(),
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("drawer_new_chat_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = "Start new conversation",
                            tint = cobaltAccent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        // Compact Tappable Live OpenRouter Spend / Remaining Credits Pill
        CompactSpendCreditsPill(
            usageSnapshot = usageSnapshot,
            hasApiKey = hasApiKey,
            isLoading = isLoadingUsage,
            onClick = onOpenUsageStudio,
            testTagName = "drawer_credits_pill",
        )

        // Encrypted Full-Text Search
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("Search encrypted chats…") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = cobaltAccent,
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = aetherTextFieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("drawer_encrypted_search_input"),
        )

        // Projects / Folders Horizontal Filter Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val allSelected = selectedFolderFilterId == null
            FilterChip(
                selected = allSelected,
                onClick = { onSelectFolderFilter(null) },
                colors = aetherFilterChipColors(),
                border = aetherFilterChipBorder(selected = allSelected),
                label = { Text("All Chats") },
                modifier = Modifier.testTag("folder_filter_all"),
            )
            folders.forEach { folder ->
                val isSelected = selectedFolderFilterId == folder.id
                val dotColor = parseHexColorOrNull(folder.colorHex) ?: MaterialTheme.colorScheme.primary
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectFolderFilter(folder.id) },
                    colors = aetherFilterChipColors(),
                    border = aetherFilterChipBorder(selected = isSelected),
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                    },
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Edit project ${folder.name}",
                            modifier = Modifier
                                .size(14.dp)
                                .clickable { onEditFolderClick(folder) },
                        )
                    },
                    label = {
                        Text(
                            text = folder.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        if (conversations.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (searchQuery.isNotBlank()) {
                        "No encrypted chats match \"$searchQuery\"."
                    } else if (selectedFolderFilterId != null) {
                        "No chats in this project yet. Tap + to start one."
                    } else {
                        "No conversations yet."
                    },
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(items = conversations, key = { it.id }) { conv ->
                    val selected = conv.id == activeConversationId
                    val folder = conv.folderId?.let { folderById[it] }
                    var menuOpen by remember { mutableStateOf(false) }

                    val lastActiveLabel = LiveClockProvider.formatHistoryTimestamp(
                        epochMillis = conv.updatedAt,
                        nowMillis = nowEpochMillis,
                        use24Hour = use24HourClock,
                    )
                    val msgCountLabel = if (conv.messageCount == 1) {
                        "1 msg"
                    } else {
                        "${conv.messageCount} msgs"
                    }

                    Surface(
                        onClick = { onSelectConversation(conv.id) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = aetherCardBorder(selected = selected),
                        tonalElevation = 0.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 58.dp)
                            .testTag("drawer_conversation_item_${conv.id}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (conv.isPinned) {
                                        Icon(
                                            imageVector = Icons.Outlined.PushPin,
                                            contentDescription = "Pinned",
                                            tint = goldAccent,
                                            modifier = Modifier.size(13.dp),
                                        )
                                    }
                                    if (folder != null) {
                                        val dotColor = parseHexColorOrNull(folder.colorHex)
                                            ?: MaterialTheme.colorScheme.secondary
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(dotColor),
                                        )
                                    }
                                    Text(
                                        text = conv.title,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                        ),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (lastActiveLabel.isNotEmpty()) {
                                        Text(
                                            text = lastActiveLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = if (selected) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                            ),
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                                Text(
                                    text = buildString {
                                        append(conv.modelId.substringAfter('/'))
                                        append(" • ")
                                        append(msgCountLabel)
                                        if (folder != null) append(" • ${folder.name}")
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            Box {
                                IconButton(
                                    onClick = { menuOpen = true },
                                    modifier = Modifier.size(40.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.MoreVert,
                                        contentDescription = "Conversation actions",
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                DropdownMenu(
                                    expanded = menuOpen,
                                    onDismissRequest = { menuOpen = false },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(if (conv.isPinned) "Unpin chat" else "Pin chat") },
                                        leadingIcon = {
                                            Icon(Icons.Outlined.PushPin, contentDescription = null, modifier = Modifier.size(18.dp))
                                        },
                                        onClick = {
                                            menuOpen = false
                                            onTogglePinConversation(conv.id)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Move to project") },
                                        leadingIcon = {
                                            Icon(Icons.Outlined.DriveFileMove, contentDescription = null, modifier = Modifier.size(18.dp))
                                        },
                                        onClick = {
                                            menuOpen = false
                                            onMoveConversationClick(conv)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Outlined.DeleteOutline,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        },
                                        onClick = {
                                            menuOpen = false
                                            onDeleteConversation(conv.id)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val drawerPillPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
            val pillColors = aetherSlateButtonColors()
            val pillBorder = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            val tealAccent = MaterialTheme.colorScheme.secondary

            OutlinedButton(
                onClick = onOpenAgentStudio,
                colors = pillColors,
                border = if (!activeAgentName.isNullOrBlank()) {
                    BorderStroke(1.2.dp, cobaltAccent.copy(alpha = 0.75f))
                } else {
                    pillBorder
                },
                contentPadding = drawerPillPadding,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("drawer_agent_studio_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.SmartToy,
                    contentDescription = null,
                    tint = cobaltAccent,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = when {
                        !activeAgentName.isNullOrBlank() -> "Agent: $activeAgentName"
                        agentsCount > 0 -> "Agent Studio ($agentsCount)"
                        else -> "Agent Studio (Autonomous)"
                    },
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            OutlinedButton(
                onClick = onOpenSkillsStudio,
                colors = pillColors,
                border = if (activeSkillsCount > 0) {
                    BorderStroke(1.dp, tealAccent.copy(alpha = 0.65f))
                } else {
                    pillBorder
                },
                contentPadding = drawerPillPadding,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("drawer_skills_studio_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Bolt,
                    contentDescription = null,
                    tint = tealAccent,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = when {
                        skillsCount == 0 -> "Skills Studio (SKILL.md)"
                        activeSkillsCount > 0 -> "Skills Studio • $activeSkillsCount active ($skillsCount)"
                        else -> "Skills Studio ($skillsCount)"
                    },
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onOpenPersonaStudio,
                    colors = pillColors,
                    border = pillBorder,
                    contentPadding = drawerPillPadding,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .testTag("drawer_personas_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Face,
                        contentDescription = null,
                        tint = goldAccent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Personas",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(
                    onClick = onOpenMcpHub,
                    colors = pillColors,
                    border = pillBorder,
                    contentPadding = drawerPillPadding,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .testTag("drawer_mcp_hub_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Extension,
                        contentDescription = null,
                        tint = cobaltAccent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "MCP Tools",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onOpenModelCompare,
                    colors = pillColors,
                    border = pillBorder,
                    contentPadding = drawerPillPadding,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .testTag("drawer_compare_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CompareArrows,
                        contentDescription = null,
                        tint = cobaltAccent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Compare",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(
                    onClick = onOpenWebSampler,
                    colors = pillColors,
                    border = pillBorder,
                    contentPadding = drawerPillPadding,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .testTag("drawer_web_studio_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = null,
                        tint = goldAccent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Web Studio",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onOpenAppearanceStudio,
                    colors = pillColors,
                    border = pillBorder,
                    contentPadding = drawerPillPadding,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .testTag("drawer_appearance_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Palette,
                        contentDescription = null,
                        tint = goldAccent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Theme",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(
                    onClick = onOpenSettings,
                    colors = pillColors,
                    border = pillBorder,
                    contentPadding = drawerPillPadding,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .testTag("drawer_settings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Key,
                        contentDescription = null,
                        tint = cobaltAccent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Settings",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onOpenMediaStudio,
                    colors = pillColors,
                    border = pillBorder,
                    contentPadding = drawerPillPadding,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .testTag("drawer_media_studio_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PermMedia,
                        contentDescription = null,
                        tint = goldAccent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (mediaCreationsCount > 0) "Media ($mediaCreationsCount)" else "Media Studio",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(
                    onClick = onOpenGitHubStudio,
                    colors = pillColors,
                    border = pillBorder,
                    contentPadding = drawerPillPadding,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .testTag("drawer_github_studio_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Code,
                        contentDescription = null,
                        tint = cobaltAccent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "GitHub",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
