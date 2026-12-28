package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.CreatorProfile
import com.example.data.model.ExportFormat
import com.example.viewmodel.BackupImportDialogState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreatorProfileCard(
    profile: CreatorProfile,
    onSaveProfile: (CreatorProfile) -> Unit,
    onLinkClick: (String) -> Unit,
    onEmailClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isEditing by remember { mutableStateOf(false) }
    var displayName by remember(profile, isEditing) { mutableStateOf(profile.displayName) }
    var email by remember(profile, isEditing) { mutableStateOf(profile.email) }
    var githubRepoUrl by remember(profile, isEditing) { mutableStateOf(profile.githubRepoUrl) }
    var websiteUrl by remember(profile, isEditing) { mutableStateOf(profile.websiteUrl) }
    var customLinkLabel by remember(profile, isEditing) { mutableStateOf(profile.customLinkLabel) }
    var customLinkUrl by remember(profile, isEditing) { mutableStateOf(profile.customLinkUrl) }
    var bioNotes by remember(profile, isEditing) { mutableStateOf(profile.bioNotes) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = aetherCardBorder(),
        modifier = modifier
            .fillMaxWidth()
            .testTag("creator_profile_card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "Creator Profile & Project Links",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    )
                }
                if (!isEditing) {
                    TextButton(
                        onClick = { isEditing = true },
                        modifier = Modifier.testTag("edit_creator_profile_button"),
                    ) {
                        Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (profile.hasAnyInfo) "Edit" else "Fill In")
                    }
                }
            }

            if (!isEditing) {
                if (!profile.hasAnyInfo) {
                    Text(
                        text = "Dedicated space for your name, email, GitHub repository, website, and project links. Tap \"Fill In\" whenever you're ready to customize it.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                } else {
                    if (profile.displayName.isNotBlank()) {
                        Text(
                            text = profile.displayName,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        )
                    }
                    if (profile.bioNotes.isNotBlank()) {
                        Text(
                            text = profile.bioNotes,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (profile.githubRepoUrl.isNotBlank()) {
                            AssistChip(
                                onClick = { onLinkClick(normalizeUrl(profile.githubRepoUrl)) },
                                label = { Text("GitHub Repo") },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                modifier = Modifier.testTag("creator_github_chip"),
                            )
                        }
                        if (profile.email.isNotBlank()) {
                            AssistChip(
                                onClick = { onEmailClick(profile.email) },
                                label = { Text(profile.email) },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                modifier = Modifier.testTag("creator_email_chip"),
                            )
                        }
                        if (profile.websiteUrl.isNotBlank()) {
                            AssistChip(
                                onClick = { onLinkClick(normalizeUrl(profile.websiteUrl)) },
                                label = { Text("Website") },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                modifier = Modifier.testTag("creator_website_chip"),
                            )
                        }
                        if (profile.customLinkUrl.isNotBlank()) {
                            AssistChip(
                                onClick = { onLinkClick(normalizeUrl(profile.customLinkUrl)) },
                                label = { Text(profile.customLinkLabel.ifBlank { "Project Link" }) },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                modifier = Modifier.testTag("creator_custom_link_chip"),
                            )
                        }
                    }
                }
            } else {
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Display Name / Handle") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("creator_name_input"),
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email Address") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("creator_email_input"),
                )
                OutlinedTextField(
                    value = githubRepoUrl,
                    onValueChange = { githubRepoUrl = it },
                    label = { Text("GitHub Repo URL") },
                    placeholder = { Text("https://github.com/username/repo") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("creator_github_input"),
                )
                OutlinedTextField(
                    value = websiteUrl,
                    onValueChange = { websiteUrl = it },
                    label = { Text("Website / Portfolio URL") },
                    placeholder = { Text("https://...") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = customLinkLabel,
                        onValueChange = { customLinkLabel = it },
                        label = { Text("Extra Link Label") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(0.42f),
                    )
                    OutlinedTextField(
                        value = customLinkUrl,
                        onValueChange = { customLinkUrl = it },
                        label = { Text("Extra Link URL") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(0.58f),
                    )
                }
                OutlinedTextField(
                    value = bioNotes,
                    onValueChange = { bioNotes = it },
                    label = { Text("Bio / About Notes") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { isEditing = false },
                        colors = aetherSlateButtonColors(),
                        border = aetherCardBorder(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            onSaveProfile(
                                CreatorProfile(
                                    displayName = displayName,
                                    email = email,
                                    githubRepoUrl = githubRepoUrl,
                                    websiteUrl = websiteUrl,
                                    customLinkLabel = customLinkLabel,
                                    customLinkUrl = customLinkUrl,
                                    bioNotes = bioNotes,
                                ),
                            )
                            isEditing = false
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_creator_profile_button"),
                    ) {
                        Text("Save Profile")
                    }
                }
            }
        }
    }
}

@Composable
fun ExportAndBackupCard(
    hasActiveConversation: Boolean,
    onExportChatSaf: (ExportFormat) -> Unit,
    onShareChatFile: (ExportFormat) -> Unit,
    onExportVaultSaf: (passphrase: String) -> Unit,
    onShareVaultFile: (passphrase: String) -> Unit,
    onImportBackupSaf: (passphrase: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var vaultPassphrase by rememberSaveable { mutableStateOf("") }
    var showPassphrase by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = aetherCardBorder(),
        modifier = modifier
            .fillMaxWidth()
            .testTag("export_backup_card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.CloudUpload,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "Export, Google Drive & Vault Backup",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                )
            }

            Text(
                text = "Save directly to Google Drive, OneDrive, or device storage via Android Storage Picker, or share via Android Share Sheet.",
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )

            // Active Chat Export Row
            Text(
                text = "Active Conversation",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            )
            listOf(
                ExportFormat.MARKDOWN,
                ExportFormat.PLAIN_TEXT,
                ExportFormat.JSON,
            ).forEach { format ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = format.label,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(
                        onClick = { onExportChatSaf(format) },
                        enabled = hasActiveConversation,
                        colors = aetherSlateButtonColors(),
                        border = aetherCardBorder(),
                        modifier = Modifier.testTag("export_saf_${format.extension}"),
                    ) {
                        Text("Save")
                    }
                    OutlinedButton(
                        onClick = { onShareChatFile(format) },
                        enabled = hasActiveConversation,
                        colors = aetherSlateButtonColors(),
                        border = aetherCardBorder(),
                        modifier = Modifier.testTag("share_file_${format.extension}"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = "Share",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            // Encrypted Full Vault Backup & Restore
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Encrypted Full Vault (.orvault)",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                )
            }

            OutlinedTextField(
                value = vaultPassphrase,
                onValueChange = { vaultPassphrase = it },
                label = { Text("Backup Passphrase (Recommended for reinstalls)") },
                supportingText = {
                    Text(
                        text = if (vaultPassphrase.isBlank()) {
                            "Blank = device Keystore key (same install only — wiped on uninstall). Set a passphrase for portable AES-256-GCM backups."
                        } else {
                            "Portable PBKDF2 + AES-256-GCM encryption enabled — survives uninstall/reinstall and phone switches."
                        },
                    )
                },
                singleLine = true,
                visualTransformation = if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showPassphrase = !showPassphrase }) {
                        Icon(
                            imageVector = if (showPassphrase) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = if (showPassphrase) "Hide passphrase" else "Show passphrase",
                        )
                    }
                },
                shape = RoundedCornerShape(12.dp),
                colors = aetherTextFieldColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vault_passphrase_input"),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { onExportVaultSaf(vaultPassphrase) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("export_vault_saf_button"),
                ) {
                    Text("Backup Vault")
                }
                OutlinedButton(
                    onClick = { onShareVaultFile(vaultPassphrase) },
                    colors = aetherSlateButtonColors(),
                    border = aetherCardBorder(),
                    modifier = Modifier.testTag("share_vault_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = "Share vault backup",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            OutlinedButton(
                onClick = { onImportBackupSaf(vaultPassphrase) },
                colors = aetherSlateButtonColors(),
                border = aetherCardBorder(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("import_vault_saf_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.FileDownload,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Import .orvault, .json, or .md Backup")
            }
        }
    }
}

@Composable
fun BackupImportStatusDialog(
    state: BackupImportDialogState,
    onSubmitPassphrase: (Uri, String) -> Unit,
    onOpenImportedChat: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    when (state) {
        is BackupImportDialogState.Importing -> {
            AlertDialog(
                onDismissRequest = {},
                icon = {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 3.dp,
                    )
                },
                title = { Text("Restoring Backup") },
                text = {
                    Text(
                        text = "Decrypting and importing \"${state.fileName}\" into your encrypted vault…",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                confirmButton = {},
            )
        }

        is BackupImportDialogState.NeedsPassphrase -> {
            var passphraseInput by remember(state.uri, state.errorMessage) { mutableStateOf("") }
            var showPass by remember { mutableStateOf(false) }

            AlertDialog(
                onDismissRequest = onDismiss,
                icon = {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                    )
                },
                title = { Text("Enter Backup Passphrase") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "\"${state.fileName}\" is encrypted with a portable passphrase. Enter it below to decrypt and restore your vault.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        if (!state.errorMessage.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = state.errorMessage,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        }
                        OutlinedTextField(
                            value = passphraseInput,
                            onValueChange = { passphraseInput = it },
                            label = { Text("Vault Passphrase") },
                            singleLine = true,
                            visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showPass = !showPass }) {
                                    Icon(
                                        imageVector = if (showPass) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                        contentDescription = if (showPass) "Hide passphrase" else "Show passphrase",
                                    )
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = aetherTextFieldColors(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("import_passphrase_dialog_input"),
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { onSubmitPassphrase(state.uri, passphraseInput) },
                        enabled = passphraseInput.isNotBlank(),
                        modifier = Modifier.testTag("import_passphrase_dialog_confirm"),
                    ) {
                        Text("Decrypt & Restore")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                },
            )
        }

        is BackupImportDialogState.Success -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                icon = {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                },
                title = { Text("Backup Restored") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Imported \"${state.fileName}\" (${state.formatLabel}) into your encrypted local vault.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = aetherCardBorder(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "• Conversations: ${state.summary.conversationsImported}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                )
                                Text(
                                    text = "• Messages: ${state.summary.messagesImported}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                )
                                if (state.summary.foldersImported > 0) {
                                    Text(
                                        text = "• Folders: ${state.summary.foldersImported}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    )
                                }
                                if (state.summary.skillsImported > 0) {
                                    Text(
                                        text = "• Skills (SKILL.md): ${state.summary.skillsImported}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    )
                                }
                                if (state.summary.agentsImported > 0) {
                                    Text(
                                        text = "• Agent Profiles: ${state.summary.agentsImported}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    )
                                }
                                if (state.summary.memoriesImported > 0) {
                                    Text(
                                        text = "• Agent Memories: ${state.summary.memoriesImported}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    )
                                }
                                if (state.summary.webhooksImported > 0) {
                                    Text(
                                        text = "• Custom Webhooks: ${state.summary.webhooksImported}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    )
                                }
                                Text(
                                    text = "• Encrypted search index rebuilt",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    val firstId = state.summary.firstConversationId
                    if (firstId != null) {
                        Button(onClick = { onOpenImportedChat(firstId) }) {
                            Text("Open Imported Chat")
                        }
                    } else {
                        Button(onClick = onDismiss) {
                            Text("Done")
                        }
                    }
                },
                dismissButton = {
                    if (state.summary.firstConversationId != null) {
                        TextButton(onClick = onDismiss) {
                            Text("Done")
                        }
                    }
                },
            )
        }

        is BackupImportDialogState.Failure -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                icon = {
                    Icon(
                        imageVector = Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                    )
                },
                title = { Text(state.title) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (!state.fileName.isNullOrBlank()) {
                            Text(
                                text = "File: ${state.fileName}",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (state.isKeystoreMismatch) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "Tip: Before uninstalling or switching phones, enter a passphrase in the Backup Passphrase box before tapping \"Backup Vault\". Passphrase-protected .orvault files decrypt on any reinstall or device.",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = onDismiss) {
                        Text("OK")
                    }
                },
            )
        }
    }
}

private fun normalizeUrl(raw: String): String {
    val trimmed = raw.trim()
    return if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
        trimmed
    } else {
        "https://$trimmed"
    }
}
