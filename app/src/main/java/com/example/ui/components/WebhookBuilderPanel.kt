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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.CustomWebhookTool
import com.example.data.model.VaultApiKey
import com.example.data.model.WebhookHeaderSpec
import com.example.data.model.WebhookParamSpec
import com.example.network.WebhookCallResult
import java.util.UUID

private val HTTP_METHODS = listOf("GET", "POST", "PUT", "PATCH", "DELETE")
private val PARAM_TYPES = listOf("string", "number", "boolean")

/**
 * Full-screen visual builder for Custom REST Webhook agent tools with encrypted Vault API key
 * header binding, `{{param}}` templates, approval gating, and live Test Ping.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WebhookBuilderPanel(
    initialWebhook: CustomWebhookTool?,
    vaultApiKeys: List<VaultApiKey>,
    isTesting: Boolean,
    lastTestResult: WebhookCallResult?,
    onTestWebhook: (webhook: CustomWebhookTool, sampleArgs: Map<String, String>) -> Unit,
    onSave: (CustomWebhookTool) -> Unit,
    onCancel: () -> Unit,
) {
    BackHandler(onBack = onCancel)

    val stableId = remember(initialWebhook?.id) { initialWebhook?.id ?: UUID.randomUUID().toString() }
    var name by remember(stableId) { mutableStateOf(initialWebhook?.name.orEmpty()) }
    var slug by remember(stableId) { mutableStateOf(initialWebhook?.slug.orEmpty()) }
    var description by remember(stableId) { mutableStateOf(initialWebhook?.description.orEmpty()) }
    var httpMethod by remember(stableId) { mutableStateOf(initialWebhook?.normalizedMethod() ?: "POST") }
    var urlTemplate by remember(stableId) { mutableStateOf(initialWebhook?.urlTemplate.orEmpty()) }
    var bodyTemplate by remember(stableId) { mutableStateOf(initialWebhook?.bodyTemplate.orEmpty()) }
    var isWriteAction by remember(stableId) { mutableStateOf(initialWebhook?.isWriteAction ?: true) }
    var isEnabled by remember(stableId) { mutableStateOf(initialWebhook?.isEnabled ?: true) }
    var headers by remember(stableId) { mutableStateOf(initialWebhook?.headers.orEmpty()) }
    var parameters by remember(stableId) { mutableStateOf(initialWebhook?.parameters.orEmpty()) }
    val sampleArgValues = remember(stableId) { mutableStateMapOf<String, String>() }

    fun buildWebhook(): CustomWebhookTool = CustomWebhookTool(
        id = stableId,
        name = name.trim(),
        slug = slug.trim().ifBlank { name.trim().lowercase().replace(Regex("[^a-z0-9_]+"), "_").trim('_') },
        description = description.trim(),
        httpMethod = httpMethod,
        urlTemplate = urlTemplate.trim(),
        headers = headers.filter { it.name.isNotBlank() },
        bodyTemplate = bodyTemplate,
        parameters = parameters.filter { it.name.isNotBlank() },
        isWriteAction = isWriteAction,
        isEnabled = isEnabled,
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
                    text = if (initialWebhook == null) "New REST Webhook Tool" else "Edit REST Webhook",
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
                    label = { Text("Tool Name *") },
                    placeholder = { Text("e.g. Trigger n8n Workflow") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("webhook_name_input"),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description for the Agent") },
                    placeholder = { Text("Explain when and how the agent should invoke this endpoint") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = "HTTP Method",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    HTTP_METHODS.forEach { method ->
                        FilterChip(
                            selected = httpMethod == method,
                            onClick = {
                                httpMethod = method
                                if (method != "GET") isWriteAction = true
                            },
                            label = { Text(method, fontWeight = FontWeight.SemiBold) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }

                OutlinedTextField(
                    value = urlTemplate,
                    onValueChange = { urlTemplate = it },
                    label = { Text("HTTPS URL Template *") },
                    placeholder = { Text("https://hooks.example.com/trigger/{{event}}") },
                    supportingText = { Text("Use {{param}} placeholders. Remote calls require HTTPS (HTTP allowed for LAN/localhost).") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("webhook_url_input"),
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Write Action (Require Approval)",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "When enabled (or for non-GET methods), the agent pauses for your approval before calling.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = isWriteAction || httpMethod != "GET",
                            onCheckedChange = { isWriteAction = it },
                        )
                    }
                }

                // Headers section
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Headers & Vault Secrets (${headers.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    TextButton(
                        onClick = {
                            headers = headers + WebhookHeaderSpec(name = "Authorization", value = "", vaultKeyId = null, useBearerPrefix = true)
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Header")
                    }
                }
                headers.forEachIndexed { idx, header ->
                    WebhookHeaderEditorRow(
                        header = header,
                        vaultApiKeys = vaultApiKeys,
                        onUpdate = { updated ->
                            headers = headers.toMutableList().also { it[idx] = updated }
                        },
                        onDelete = {
                            headers = headers.toMutableList().also { it.removeAt(idx) }
                        },
                    )
                }

                // Body template for mutating methods
                if (httpMethod != "GET") {
                    OutlinedTextField(
                        value = bodyTemplate,
                        onValueChange = { bodyTemplate = it },
                        label = { Text("JSON Body Template (Optional)") },
                        placeholder = { Text("{\"message\": \"{{text}}\", \"priority\": \"{{priority}}\"}") },
                        supportingText = { Text("Leave blank to send parameters automatically as a JSON object.") },
                        minLines = 3,
                        maxLines = 8,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                // Parameters section
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Tool Parameters (${parameters.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    TextButton(
                        onClick = {
                            parameters = parameters + WebhookParamSpec(name = "", type = "string", description = "", required = true)
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Parameter")
                    }
                }
                parameters.forEachIndexed { idx, param ->
                    WebhookParamEditorRow(
                        param = param,
                        onUpdate = { updated ->
                            parameters = parameters.toMutableList().also { it[idx] = updated }
                        },
                        onDelete = {
                            parameters = parameters.toMutableList().also { it.removeAt(idx) }
                        },
                    )
                }

                // Live Test Ping card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Live Test Ping",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        parameters.filter { it.name.isNotBlank() }.forEach { param ->
                            OutlinedTextField(
                                value = sampleArgValues[param.name].orEmpty(),
                                onValueChange = { sampleArgValues[param.name] = it },
                                label = { Text("Sample '${param.name}'") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        FilledTonalButton(
                            onClick = { onTestWebhook(buildWebhook(), sampleArgValues.toMap()) },
                            enabled = !isTesting && urlTemplate.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("webhook_test_ping_button"),
                        ) {
                            if (isTesting) {
                                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Pinging endpoint…")
                            } else {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Run Test Ping")
                            }
                        }
                        if (lastTestResult != null) {
                            val badgeColor = if (lastTestResult.isSuccess) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                            Text(
                                text = if (lastTestResult.isSuccess) {
                                    "HTTP ${lastTestResult.statusCode} OK • ${lastTestResult.durationMs}ms"
                                } else {
                                    "Failed: ${lastTestResult.errorMessage.ifBlank { "HTTP ${lastTestResult.statusCode}" }} • ${lastTestResult.durationMs}ms"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = badgeColor,
                            )
                            if (lastTestResult.bodyPreview.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    modifier = Modifier.fillMaxWidth().heightIn(max = 160.dp),
                                ) {
                                    Text(
                                        text = lastTestResult.bodyPreview.take(1200),
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                        modifier = Modifier.padding(10.dp).verticalScroll(rememberScrollState()),
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = { onSave(buildWebhook()) },
                    enabled = name.isNotBlank() && urlTemplate.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("webhook_save_button"),
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save Webhook Tool")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WebhookHeaderEditorRow(
    header: WebhookHeaderSpec,
    vaultApiKeys: List<VaultApiKey>,
    onUpdate: (WebhookHeaderSpec) -> Unit,
    onDelete: () -> Unit,
) {
    var keyMenuOpen by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = header.name,
                    onValueChange = { onUpdate(header.copy(name = it)) },
                    label = { Text("Header Name") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove header", tint = MaterialTheme.colorScheme.error)
                }
            }
            if (vaultApiKeys.isNotEmpty()) {
                val chosenKeyLabel = vaultApiKeys.firstOrNull { it.id == header.vaultKeyId }?.label ?: "Manual header value"
                ExposedDropdownMenuBox(
                    expanded = keyMenuOpen,
                    onExpandedChange = { keyMenuOpen = !keyMenuOpen },
                ) {
                    OutlinedTextField(
                        value = chosenKeyLabel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Secret Source") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = keyMenuOpen) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                    )
                    ExposedDropdownMenu(
                        expanded = keyMenuOpen,
                        onDismissRequest = { keyMenuOpen = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("Manual header value") },
                            onClick = {
                                onUpdate(header.copy(vaultKeyId = null))
                                keyMenuOpen = false
                            },
                        )
                        vaultApiKeys.forEach { key ->
                            DropdownMenuItem(
                                text = { Text("Vault Key: ${key.label}") },
                                onClick = {
                                    onUpdate(header.copy(vaultKeyId = key.id, value = ""))
                                    keyMenuOpen = false
                                },
                            )
                        }
                    }
                }
            }
            if (header.vaultKeyId != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = header.useBearerPrefix,
                        onCheckedChange = { onUpdate(header.copy(useBearerPrefix = it)) },
                    )
                    Text("Prefix with 'Bearer '", style = MaterialTheme.typography.bodySmall)
                }
            } else {
                OutlinedTextField(
                    value = header.value,
                    onValueChange = { onUpdate(header.copy(value = it)) },
                    label = { Text("Header Value") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun WebhookParamEditorRow(
    param: WebhookParamSpec,
    onUpdate: (WebhookParamSpec) -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = param.name,
                    onValueChange = { onUpdate(param.copy(name = it.replace(" ", "_"))) },
                    label = { Text("Param Name") },
                    placeholder = { Text("e.g. text") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove parameter", tint = MaterialTheme.colorScheme.error)
                }
            }
            OutlinedTextField(
                value = param.description,
                onValueChange = { onUpdate(param.copy(description = it)) },
                label = { Text("Description") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PARAM_TYPES.forEach { t ->
                    FilterChip(
                        selected = param.type == t,
                        onClick = { onUpdate(param.copy(type = t)) },
                        label = { Text(t) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Checkbox(
                    checked = param.required,
                    onCheckedChange = { onUpdate(param.copy(required = it)) },
                )
                Text("Req", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
