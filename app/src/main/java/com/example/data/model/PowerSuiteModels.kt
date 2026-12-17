package com.example.data.model

enum class McpTrustScope {
    ONCE,
    SESSION,
    ALWAYS,
}

data class McpPromptArgument(
    val name: String,
    val description: String = "",
    val required: Boolean = false,
)

data class McpPromptDef(
    val name: String,
    val description: String = "",
    val arguments: List<McpPromptArgument> = emptyList(),
)

data class McpServerHealthResult(
    val ok: Boolean,
    val latencyMs: Long,
    val toolCount: Int,
    val promptCount: Int,
    val message: String,
    val checkedAt: Long = System.currentTimeMillis(),
)

data class ToolExecutionMeta(
    val toolName: String,
    val serverName: String,
    val serverId: String = "",
    val sourceKind: String = "mcp", // "mcp" | "rest_media" | "local"
    val argumentsJson: String = "{}",
    val durationMs: Long = 0L,
    val isError: Boolean = false,
)

/**
 * Universal OpenAI-compatible HTTPS LLM / Image provider stored alongside OpenRouter.
 */
data class CustomLlmProvider(
    val id: String,
    val name: String,
    val baseUrl: String, // e.g. https://api.example.com/v1
    val vaultKeyId: String? = null,
    val directApiKey: String = "",
    val isEnabled: Boolean = true,
    val models: List<ModelInfo> = emptyList(),
    val lastSyncedAt: Long = 0L,
) {
    fun normalizedBaseUrl(): String = baseUrl.trim().trimEnd('/')

    fun resolveApiKey(vaultKeys: List<VaultApiKey>): String {
        val linked = vaultKeyId?.let { vid -> vaultKeys.firstOrNull { it.id == vid } }
        if (linked != null && linked.secretValue.isNotBlank()) {
            return linked.secretValue.trim()
        }
        return directApiKey.trim()
    }
}

enum class RestMediaKind(val label: String) {
    IMAGE("Image"),
    VIDEO("Video"),
    BOTH("Image & Video");

    companion object {
        fun fromString(raw: String?): RestMediaKind =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: IMAGE
    }
}

/**
 * Universal, provider-agnostic Async REST Job / Workflow Media Connector.
 * Works with any HTTPS image or video platform (sync or submit -> poll -> extract).
 */
data class RestMediaConnector(
    val id: String,
    val name: String,
    val mediaKind: RestMediaKind = RestMediaKind.IMAGE,
    val submitUrl: String,
    val authHeaderName: String = "Authorization",
    val authHeaderValue: String = "",
    val vaultKeyId: String? = null,
    val requestBodyTemplate: String = DEFAULT_REQUEST_TEMPLATE,
    val defaultModel: String = "",
    val asyncPollingEnabled: Boolean = true,
    val pollUrlTemplate: String = "", // e.g. https://host/v2/jobs/{{job_id}} or blank to use pollUrlJsonPath
    val pollUrlJsonPath: String = "urls.get", // e.g. urls.get or status_url
    val jobIdJsonPath: String = "id",
    val statusJsonPath: String = "status",
    val doneStatusValues: String = "succeeded,completed,done,ready,success",
    val failedStatusValues: String = "failed,error,canceled,cancelled,expired",
    val outputMediaJsonPath: String = "", // optional dot-path; blank auto-scans recursively for media URLs/base64
    val pollIntervalMs: Long = 2500L,
    val maxPollTimeoutMs: Long = 180_000L,
    val isEnabled: Boolean = true,
    val exposeAsChatTool: Boolean = true,
    val alwaysAllowInChat: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
) {
    companion object {
        const val DEFAULT_REQUEST_TEMPLATE = """{
  "prompt": "{{prompt}}",
  "model": "{{model}}",
  "width": {{width}},
  "height": {{height}}
}"""
    }

    fun wireToolName(): String {
        val cleanId = id.replace(Regex("[^a-zA-Z0-9_]"), "_").take(10)
        val cleanName = name.lowercase().replace(Regex("[^a-z0-9_]"), "_").trim('_').take(28).ifBlank { "media" }
        return "restmedia_${cleanId}_$cleanName".take(64)
    }

    fun resolveAuthHeader(vaultKeys: List<VaultApiKey>): Pair<String, String>? {
        val linked = vaultKeyId?.let { vid -> vaultKeys.firstOrNull { it.id == vid } }
        if (linked != null && linked.secretValue.isNotBlank()) {
            val hName = linked.headerName.ifBlank { "Authorization" }.trim()
            val hVal = linked.formattedHeaderValue()
            if (hVal.isNotBlank()) return hName to hVal
        }
        val rawVal = authHeaderValue.trim()
        if (rawVal.isEmpty()) return null
        val hName = authHeaderName.ifBlank { "Authorization" }.trim()
        val formattedVal = if (
            hName.equals("Authorization", ignoreCase = true) &&
            !rawVal.startsWith("Bearer ", ignoreCase = true) &&
            !rawVal.startsWith("Basic ", ignoreCase = true) &&
            !rawVal.startsWith("Token ", ignoreCase = true) &&
            !rawVal.startsWith("Key ", ignoreCase = true) &&
            !rawVal.contains(' ')
        ) {
            "Bearer $rawVal"
        } else {
            rawVal
        }
        return hName to formattedVal
    }
}

/**
 * Persistent Media Creation item stored independently of chat history so creations
 * survive chat deletion, hold local auto-cached files (protecting expiring signed URLs),
 * and support visual editing, organization, sharing, and AI remixing.
 */
data class MediaCreation(
    val id: String,
    val kind: MediaAssetKind,
    val title: String,
    val prompt: String = "",
    val notes: String = "",
    val collectionTag: String = "Uncategorized",
    val isFavorite: Boolean = false,
    val localFilePath: String = "",
    val remoteUrl: String = "",
    val mimeType: String = "",
    val sourceLabel: String = "",
    val sourceConversationId: String? = null,
    val width: Int = 0,
    val height: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val hasLocalCache: Boolean
        get() = localFilePath.isNotBlank() && java.io.File(localFilePath).exists()

    fun displayModelSource(): Any = if (hasLocalCache) java.io.File(localFilePath) else remoteUrl
}

data class ImageEditTransform(
    val rotationDegrees: Int = 0, // 0, 90, 180, 270
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val aspectRatioPreset: String = "free", // "free", "1:1", "4:5", "16:9", "9:16"
    val brightness: Float = 0f, // -100f..100f
    val contrast: Float = 1f, // 0.5f..1.8f
    val saturation: Float = 1f, // 0f..2f
    val warmth: Float = 0f, // -1f..1f
) {
    val isDefault: Boolean
        get() = rotationDegrees == 0 &&
            !flipHorizontal &&
            !flipVertical &&
            aspectRatioPreset == "free" &&
            brightness == 0f &&
            contrast == 1f &&
            saturation == 1f &&
            warmth == 0f
}

data class ActiveMediaGenerationJob(
    val id: String,
    val connectorName: String,
    val statusText: String,
    val startedAtMillis: Long = System.currentTimeMillis(),
)
