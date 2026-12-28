package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        FolderEntity::class,
        ConversationEntity::class,
        MessageEntity::class,
        CachedModelEntity::class,
        CustomStickerEntity::class,
        PersonaCardEntity::class,
        McpServerEntity::class,
        VaultApiKeyEntity::class,
        GlobalLorebookEntity::class,
        SamplerPresetEntity::class,
        SlashPromptTemplateEntity::class,
        CustomLlmProviderEntity::class,
        RestMediaConnectorEntity::class,
        MediaCreationEntity::class,
        SkillEntity::class,
        AgentProfileEntity::class,
        AgentMemoryEntity::class,
        CustomWebhookEntity::class,
    ],
    version = 8,
    exportSchema = false,
)
abstract class AetherDatabase : RoomDatabase() {
    abstract fun folderDao(): FolderDao
    abstract fun conversationDao(): ConversationDao
    abstract fun messageDao(): MessageDao
    abstract fun cachedModelDao(): CachedModelDao
    abstract fun customStickerDao(): CustomStickerDao
    abstract fun personaCardDao(): PersonaCardDao
    abstract fun mcpServerDao(): McpServerDao
    abstract fun vaultApiKeyDao(): VaultApiKeyDao
    abstract fun globalLorebookDao(): GlobalLorebookDao
    abstract fun samplerPresetDao(): SamplerPresetDao
    abstract fun slashPromptTemplateDao(): SlashPromptTemplateDao
    abstract fun customLlmProviderDao(): CustomLlmProviderDao
    abstract fun restMediaConnectorDao(): RestMediaConnectorDao
    abstract fun mediaCreationDao(): MediaCreationDao
    abstract fun skillDao(): SkillDao
    abstract fun agentProfileDao(): AgentProfileDao
    abstract fun agentMemoryDao(): AgentMemoryDao
    abstract fun customWebhookDao(): CustomWebhookDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `custom_stickers` (
                        `id` TEXT NOT NULL,
                        `label` TEXT NOT NULL,
                        `localFilePath` TEXT NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `packName` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `conversations` ADD COLUMN `personaId` TEXT")
                db.execSQL("ALTER TABLE `conversations` ADD COLUMN `enabledMcpServerIdsJson` TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `persona_cards` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `payloadJson` TEXT NOT NULL,
                        `avatarPath` TEXT NOT NULL,
                        `cardFormat` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `mcp_servers` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `endpointUrl` TEXT NOT NULL,
                        `authHeaderName` TEXT NOT NULL,
                        `authHeaderValue` TEXT NOT NULL,
                        `isEnabled` INTEGER NOT NULL,
                        `toolsJson` TEXT NOT NULL,
                        `lastSyncedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `conversations` ADD COLUMN `fallbackModelIdsJson` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `conversations` ADD COLUMN `enabledLorebookIdsJson` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `conversations` ADD COLUMN `contextSummary` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `conversations` ADD COLUMN `summarizedUpToTimestamp` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `messages` ADD COLUMN `swipesJson` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `messages` ADD COLUMN `activeSwipeIndex` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `global_lorebooks` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `entriesJson` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sampler_presets` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `temperature` REAL NOT NULL,
                        `topP` REAL NOT NULL,
                        `maxTokens` INTEGER NOT NULL,
                        `reasoningEffort` TEXT NOT NULL,
                        `systemPromptSnippet` TEXT NOT NULL,
                        `isBuiltIn` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `slash_prompt_templates` (
                        `id` TEXT NOT NULL,
                        `command` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `promptBody` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `conversations` ADD COLUMN `mcpToolsEnabled` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `messages` ADD COLUMN `mediaAssetsJson` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `mcp_servers` ADD COLUMN `vaultKeyId` TEXT")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `vault_api_keys` (
                        `id` TEXT NOT NULL,
                        `label` TEXT NOT NULL,
                        `providerHint` TEXT NOT NULL,
                        `secretValue` TEXT NOT NULL,
                        `headerName` TEXT NOT NULL,
                        `useBearerPrefix` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `conversations` ADD COLUMN `providerId` TEXT NOT NULL DEFAULT 'openrouter'")
                db.execSQL("ALTER TABLE `messages` ADD COLUMN `toolMetaJson` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `mcp_servers` ADD COLUMN `disabledToolsJson` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `mcp_servers` ADD COLUMN `alwaysAllowedToolsJson` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `mcp_servers` ADD COLUMN `promptsJson` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `mcp_servers` ADD COLUMN `lastLatencyMs` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `custom_llm_providers` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `baseUrl` TEXT NOT NULL,
                        `vaultKeyId` TEXT,
                        `directApiKey` TEXT NOT NULL,
                        `isEnabled` INTEGER NOT NULL,
                        `modelsJson` TEXT NOT NULL,
                        `lastSyncedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `rest_media_connectors` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `mediaKind` TEXT NOT NULL,
                        `submitUrl` TEXT NOT NULL,
                        `authHeaderName` TEXT NOT NULL,
                        `authHeaderValue` TEXT NOT NULL,
                        `vaultKeyId` TEXT,
                        `requestBodyTemplate` TEXT NOT NULL,
                        `defaultModel` TEXT NOT NULL,
                        `asyncPollingEnabled` INTEGER NOT NULL,
                        `pollUrlTemplate` TEXT NOT NULL,
                        `pollUrlJsonPath` TEXT NOT NULL,
                        `jobIdJsonPath` TEXT NOT NULL,
                        `statusJsonPath` TEXT NOT NULL,
                        `doneStatusValues` TEXT NOT NULL,
                        `failedStatusValues` TEXT NOT NULL,
                        `outputMediaJsonPath` TEXT NOT NULL,
                        `pollIntervalMs` INTEGER NOT NULL,
                        `maxPollTimeoutMs` INTEGER NOT NULL,
                        `isEnabled` INTEGER NOT NULL,
                        `exposeAsChatTool` INTEGER NOT NULL,
                        `alwaysAllowInChat` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `media_creations` (
                        `id` TEXT NOT NULL,
                        `kind` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `prompt` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `collectionTag` TEXT NOT NULL,
                        `isFavorite` INTEGER NOT NULL,
                        `localFilePath` TEXT NOT NULL,
                        `remoteUrl` TEXT NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `sourceLabel` TEXT NOT NULL,
                        `sourceConversationId` TEXT,
                        `width` INTEGER NOT NULL,
                        `height` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_media_creations_createdAt` ON `media_creations` (`createdAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_media_creations_kind` ON `media_creations` (`kind`)")
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `conversations` ADD COLUMN `enabledSkillIdsJson` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `conversations` ADD COLUMN `disabledGlobalSkillIdsJson` TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `skills` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `slug` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `instructionsMarkdown` TEXT NOT NULL,
                        `tagsJson` TEXT NOT NULL,
                        `extraFrontmatterYaml` TEXT NOT NULL,
                        `referencesJson` TEXT NOT NULL,
                        `isGlobalDefault` INTEGER NOT NULL,
                        `sourceFileName` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_skills_slug` ON `skills` (`slug`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_skills_updatedAt` ON `skills` (`updatedAt`)")
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `conversations` ADD COLUMN `activeAgentId` TEXT")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `agent_profiles` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `tagline` TEXT NOT NULL,
                        `systemDirective` TEXT NOT NULL,
                        `preferredModelId` TEXT NOT NULL,
                        `linkedSkillIdsJson` TEXT NOT NULL,
                        `linkedPersonaId` TEXT,
                        `enablePlannerTool` INTEGER NOT NULL,
                        `enableMemoryTools` INTEGER NOT NULL,
                        `enableGitHubTools` INTEGER NOT NULL,
                        `enableVaultSearchTool` INTEGER NOT NULL,
                        `enableWebSearch` INTEGER NOT NULL,
                        `enabledMcpServerIdsJson` TEXT NOT NULL,
                        `enabledWebhookIdsJson` TEXT NOT NULL,
                        `maxAutonomousSteps` INTEGER NOT NULL,
                        `approvalPolicy` TEXT NOT NULL,
                        `memoryScope` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_agent_profiles_updatedAt` ON `agent_profiles` (`updatedAt`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `agent_memories` (
                        `id` TEXT NOT NULL,
                        `agentId` TEXT,
                        `category` TEXT NOT NULL,
                        `key` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `tagsJson` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_agent_memories_agentId` ON `agent_memories` (`agentId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_agent_memories_updatedAt` ON `agent_memories` (`updatedAt`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `agent_webhooks` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `slug` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `httpMethod` TEXT NOT NULL,
                        `urlTemplate` TEXT NOT NULL,
                        `headersJson` TEXT NOT NULL,
                        `bodyTemplate` TEXT NOT NULL,
                        `parametersJson` TEXT NOT NULL,
                        `isWriteAction` INTEGER NOT NULL,
                        `isEnabled` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_agent_webhooks_slug` ON `agent_webhooks` (`slug`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_agent_webhooks_updatedAt` ON `agent_webhooks` (`updatedAt`)")
            }
        }

        @Volatile
        private var INSTANCE: AetherDatabase? = null

        fun getInstance(context: Context): AetherDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AetherDatabase::class.java,
                    "aetherrouter_vault.db",
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                    )
                    .fallbackToDestructiveMigration(dropAllTables = false)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
