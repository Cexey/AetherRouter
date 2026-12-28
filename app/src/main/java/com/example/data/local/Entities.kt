package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey val id: String,
    val name: String, // Encrypted via CryptoManager
    val colorHex: String = "#5B7CFA",
    val defaultModelId: String = "",
    val projectInstructions: String = "", // Encrypted via CryptoManager
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "conversations",
    indices = [Index(value = ["folderId"]), Index(value = ["updatedAt"])],
)
data class ConversationEntity(
    @PrimaryKey val id: String,
    val folderId: String? = null,
    val personaId: String? = null,
    val activeAgentId: String? = null,
    val providerId: String = "openrouter",
    val mcpToolsEnabled: Boolean = false,
    val enabledMcpServerIdsJson: String = "",
    val fallbackModelIdsJson: String = "",
    val enabledLorebookIdsJson: String = "",
    val enabledSkillIdsJson: String = "",
    val disabledGlobalSkillIdsJson: String = "",
    val contextSummary: String = "", // Encrypted rolling memory summary
    val summarizedUpToTimestamp: Long = 0L,
    val title: String, // Encrypted via CryptoManager
    val modelId: String,
    val systemPromptOverride: String = "", // Encrypted via CryptoManager
    val temperature: Float = 0.7f,
    val topP: Float = 1.0f,
    val maxTokens: Int = 4096,
    val contextWindowLimit: Int = 128_000,
    val reasoningEffort: String = "medium",
    val webSearchEnabled: Boolean = true,
    val webSearchMode: String = "AGENTIC_TOOL",
    val webSearchEngine: String = "auto",
    val webMaxResults: Int = 5,
    val webMaxTotalResults: Int = 15,
    val isPinned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["conversationId", "createdAt"])],
)
data class MessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val role: String, // "user" | "assistant" | "tool"
    val content: String, // Encrypted via CryptoManager
    val reasoningContent: String = "", // Encrypted human-readable reasoning text
    val reasoningDetailsJson: String = "", // Encrypted raw OpenRouter reasoning_details array for lossless replay
    val thinkingDurationMs: Long = 0L,
    val citationsJson: String = "", // Encrypted JSON array of UrlCitation
    val attachmentsJson: String = "", // Encrypted attachments metadata (Phase 2)
    val mediaAssetsJson: String = "", // Encrypted inline image/video URLs & metadata
    val reactionsJson: String = "", // Emoji reactions (Phase 2)
    val modelUsed: String = "",
    val promptTokens: Int = 0,
    val completionTokens: Int = 0,
    val toolCallsJson: String = "", // Encrypted tool calls payload
    val toolCallId: String = "",
    val toolMetaJson: String = "", // Encrypted structured ToolExecutionMeta
    val swipesJson: String = "", // Encrypted JSON array of MessageSwipe variants
    val activeSwipeIndex: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "cached_models",
    indices = [Index(value = ["company"]), Index(value = ["createdEpochSeconds"])],
)
data class CachedModelEntity(
    @PrimaryKey val id: String,
    val name: String,
    val company: String,
    val description: String = "",
    val createdEpochSeconds: Long = 0L,
    val contextLength: Int = 128_000,
    val promptPricingPerMillion: Double = 0.0,
    val completionPricingPerMillion: Double = 0.0,
    val supportsVision: Boolean = false,
    val supportsPdfFile: Boolean = false,
    val supportsReasoning: Boolean = false,
    val supportsTools: Boolean = true,
    val isFree: Boolean = false,
    val isFavorite: Boolean = false,
    val fetchedAt: Long = 0L,
)

@Entity(tableName = "custom_stickers")
data class CustomStickerEntity(
    @PrimaryKey val id: String,
    val label: String,
    val localFilePath: String,
    val mimeType: String,
    val packName: String = "My Stickers",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "persona_cards")
data class PersonaCardEntity(
    @PrimaryKey val id: String,
    val name: String, // Encrypted via CryptoManager
    val payloadJson: String, // Encrypted JSON containing full V1/V2 card & lorebook
    val avatarPath: String = "",
    val cardFormat: String = "custom",
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "mcp_servers")
data class McpServerEntity(
    @PrimaryKey val id: String,
    val name: String, // Encrypted via CryptoManager
    val endpointUrl: String, // Encrypted via CryptoManager
    val authHeaderName: String = "Authorization",
    val authHeaderValue: String = "", // Encrypted via CryptoManager
    val vaultKeyId: String? = null, // Optional linked VaultApiKeyEntity.id
    val isEnabled: Boolean = true,
    val toolsJson: String = "", // JSON array of discovered McpToolDef
    val disabledToolsJson: String = "", // JSON array of disabled tool names
    val alwaysAllowedToolsJson: String = "", // JSON array of permanently trusted tool names
    val promptsJson: String = "", // JSON array of discovered McpPromptDef
    val lastLatencyMs: Long = 0L,
    val lastSyncedAt: Long = 0L,
)

@Entity(tableName = "vault_api_keys")
data class VaultApiKeyEntity(
    @PrimaryKey val id: String,
    val label: String, // Encrypted via CryptoManager
    val providerHint: String = "", // Encrypted via CryptoManager
    val secretValue: String, // Encrypted via CryptoManager
    val headerName: String = "Authorization",
    val useBearerPrefix: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "global_lorebooks")
data class GlobalLorebookEntity(
    @PrimaryKey val id: String,
    val name: String, // Encrypted via CryptoManager
    val description: String = "", // Encrypted via CryptoManager
    val entriesJson: String = "", // Encrypted JSON array of LorebookEntry
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "sampler_presets")
data class SamplerPresetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val temperature: Float = 0.7f,
    val topP: Float = 1.0f,
    val maxTokens: Int = 4096,
    val reasoningEffort: String = "medium",
    val systemPromptSnippet: String = "", // Encrypted via CryptoManager
    val isBuiltIn: Boolean = false,
)

@Entity(tableName = "slash_prompt_templates")
data class SlashPromptTemplateEntity(
    @PrimaryKey val id: String,
    val command: String,
    val title: String,
    val promptBody: String, // Encrypted via CryptoManager
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "custom_llm_providers")
data class CustomLlmProviderEntity(
    @PrimaryKey val id: String,
    val name: String, // Encrypted via CryptoManager
    val baseUrl: String, // Encrypted via CryptoManager
    val vaultKeyId: String? = null,
    val directApiKey: String = "", // Encrypted via CryptoManager
    val isEnabled: Boolean = true,
    val modelsJson: String = "", // JSON array of provider models
    val lastSyncedAt: Long = 0L,
)

@Entity(tableName = "rest_media_connectors")
data class RestMediaConnectorEntity(
    @PrimaryKey val id: String,
    val name: String, // Encrypted via CryptoManager
    val mediaKind: String = "IMAGE",
    val submitUrl: String, // Encrypted via CryptoManager
    val authHeaderName: String = "Authorization",
    val authHeaderValue: String = "", // Encrypted via CryptoManager
    val vaultKeyId: String? = null,
    val requestBodyTemplate: String = "", // Encrypted via CryptoManager
    val defaultModel: String = "",
    val asyncPollingEnabled: Boolean = true,
    val pollUrlTemplate: String = "", // Encrypted via CryptoManager
    val pollUrlJsonPath: String = "urls.get",
    val jobIdJsonPath: String = "id",
    val statusJsonPath: String = "status",
    val doneStatusValues: String = "succeeded,completed,done,ready,success",
    val failedStatusValues: String = "failed,error,canceled,cancelled,expired",
    val outputMediaJsonPath: String = "",
    val pollIntervalMs: Long = 2500L,
    val maxPollTimeoutMs: Long = 180_000L,
    val isEnabled: Boolean = true,
    val exposeAsChatTool: Boolean = true,
    val alwaysAllowInChat: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "media_creations",
    indices = [Index(value = ["createdAt"]), Index(value = ["kind"])],
)
data class MediaCreationEntity(
    @PrimaryKey val id: String,
    val kind: String = "IMAGE",
    val title: String, // Encrypted via CryptoManager
    val prompt: String = "", // Encrypted via CryptoManager
    val notes: String = "", // Encrypted via CryptoManager
    val collectionTag: String = "Uncategorized", // Encrypted via CryptoManager
    val isFavorite: Boolean = false,
    val localFilePath: String = "",
    val remoteUrl: String = "", // Encrypted via CryptoManager
    val mimeType: String = "",
    val sourceLabel: String = "", // Encrypted via CryptoManager
    val sourceConversationId: String? = null,
    val width: Int = 0,
    val height: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "skills",
    indices = [Index(value = ["slug"]), Index(value = ["updatedAt"])],
)
data class SkillEntity(
    @PrimaryKey val id: String,
    val name: String, // Encrypted via CryptoManager
    val slug: String, // Normalized lowercase /slug trigger
    val description: String = "", // Encrypted via CryptoManager
    val instructionsMarkdown: String = "", // Encrypted via CryptoManager
    val tagsJson: String = "", // Encrypted JSON array of strings
    val extraFrontmatterYaml: String = "", // Encrypted preserved unknown YAML lines
    val referencesJson: String = "", // Encrypted JSON array of SkillReferenceDoc
    val isGlobalDefault: Boolean = false,
    val sourceFileName: String = "", // Encrypted via CryptoManager
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "agent_profiles",
    indices = [Index(value = ["updatedAt"])],
)
data class AgentProfileEntity(
    @PrimaryKey val id: String,
    val name: String, // Encrypted via CryptoManager
    val tagline: String = "", // Encrypted via CryptoManager
    val systemDirective: String = "", // Encrypted via CryptoManager
    val preferredModelId: String = "",
    val linkedSkillIdsJson: String = "",
    val linkedPersonaId: String? = null,
    val enablePlannerTool: Boolean = true,
    val enableMemoryTools: Boolean = true,
    val enableGitHubTools: Boolean = false,
    val enableVaultSearchTool: Boolean = true,
    val enableWebSearch: Boolean = true,
    val enabledMcpServerIdsJson: String = "",
    val enabledWebhookIdsJson: String = "",
    val maxAutonomousSteps: Int = 12,
    val approvalPolicy: String = "AUTO_READ_CONFIRM_WRITE",
    val memoryScope: String = "GLOBAL_AND_AGENT",
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "agent_memories",
    indices = [Index(value = ["agentId"]), Index(value = ["updatedAt"])],
)
data class AgentMemoryEntity(
    @PrimaryKey val id: String,
    val agentId: String? = null, // null = Global memory
    val category: String = "FACT",
    val key: String, // Encrypted via CryptoManager
    val content: String, // Encrypted via CryptoManager
    val tagsJson: String = "", // Encrypted JSON array of tags
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "agent_webhooks",
    indices = [Index(value = ["slug"]), Index(value = ["updatedAt"])],
)
data class CustomWebhookEntity(
    @PrimaryKey val id: String,
    val name: String, // Encrypted via CryptoManager
    val slug: String,
    val description: String = "", // Encrypted via CryptoManager
    val httpMethod: String = "POST",
    val urlTemplate: String, // Encrypted via CryptoManager
    val headersJson: String = "", // Encrypted JSON array of WebhookHeaderSpec
    val bodyTemplate: String = "", // Encrypted via CryptoManager
    val parametersJson: String = "", // Encrypted JSON array of WebhookParamSpec
    val isWriteAction: Boolean = true,
    val isEnabled: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis(),
)
