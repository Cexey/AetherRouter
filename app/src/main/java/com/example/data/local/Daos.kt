package com.example.data.local

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

data class ConversationWithMessageCount(
    @Embedded val conversation: ConversationEntity,
    val messageCount: Int,
)

@Dao
interface FolderDao {
    @Query("SELECT * FROM folders ORDER BY updatedAt DESC")
    fun observeAllFolders(): Flow<List<FolderEntity>>

    @Query("SELECT id FROM folders")
    suspend fun getAllFolderIdsOnce(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFolder(folder: FolderEntity)

    @Query("DELETE FROM folders WHERE id = :folderId")
    suspend fun deleteFolderById(folderId: String)
}

@Dao
interface ConversationDao {
    @Query("SELECT * FROM conversations ORDER BY isPinned DESC, updatedAt DESC")
    fun observeAllConversations(): Flow<List<ConversationEntity>>

    @Query(
        """
        SELECT c.*, (SELECT COUNT(*) FROM messages m WHERE m.conversationId = c.id) AS messageCount
        FROM conversations c
        ORDER BY c.isPinned DESC, c.updatedAt DESC
        """,
    )
    fun observeAllConversationsWithCounts(): Flow<List<ConversationWithMessageCount>>

    @Query("SELECT * FROM conversations WHERE id = :id LIMIT 1")
    fun observeConversation(id: String): Flow<ConversationEntity?>

    @Query("SELECT * FROM conversations WHERE id = :id LIMIT 1")
    suspend fun getConversationById(id: String): ConversationEntity?

    @Query("SELECT * FROM conversations ORDER BY isPinned DESC, updatedAt DESC")
    suspend fun getAllConversationsOnce(): List<ConversationEntity>

    /**
     * Uses Room @Upsert (INSERT, falling back to in-place UPDATE on PK conflict) instead of
     * OnConflictStrategy.REPLACE (DELETE + INSERT), so ForeignKey.CASCADE on messages never fires.
     */
    @Upsert
    suspend fun upsertConversation(conversation: ConversationEntity)

    @Update
    suspend fun updateConversation(conversation: ConversationEntity)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteConversationById(id: String)

    @Query(
        """
        DELETE FROM conversations
        WHERE id NOT IN (SELECT DISTINCT conversationId FROM messages)
          AND isPinned = 0
          AND personaId IS NULL
        """,
    )
    suspend fun pruneEmptyUnpinnedConversations(): Int
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt ASC")
    fun observeMessages(conversationId: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt ASC")
    suspend fun getMessagesOnce(conversationId: String): List<MessageEntity>

    @Query("SELECT * FROM messages ORDER BY createdAt DESC")
    suspend fun getAllMessagesOnce(): List<MessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: MessageEntity)

    @Query("DELETE FROM messages WHERE id = :messageId")
    suspend fun deleteMessageById(messageId: String)

    @Query("DELETE FROM messages WHERE conversationId = :conversationId AND createdAt > :afterEpochMillis")
    suspend fun deleteMessagesAfter(conversationId: String, afterEpochMillis: Long)

    @Query("DELETE FROM messages WHERE conversationId = :conversationId")
    suspend fun deleteAllMessagesForConversation(conversationId: String)
}

@Dao
interface CachedModelDao {
    @Query("SELECT * FROM cached_models ORDER BY isFavorite DESC, createdEpochSeconds DESC, name ASC")
    fun observeAllModels(): Flow<List<CachedModelEntity>>

    @Query("SELECT * FROM cached_models WHERE id = :id LIMIT 1")
    suspend fun getModelById(id: String): CachedModelEntity?

    @Query("SELECT id FROM cached_models WHERE isFavorite = 1")
    suspend fun getFavoriteModelIds(): List<String>

    @Query("SELECT COUNT(*) FROM cached_models")
    suspend fun getModelCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertModels(models: List<CachedModelEntity>)

    @Query("UPDATE cached_models SET isFavorite = :isFavorite WHERE id = :modelId")
    suspend fun setFavorite(modelId: String, isFavorite: Boolean)
}

@Dao
interface CustomStickerDao {
    @Query("SELECT * FROM custom_stickers ORDER BY createdAt DESC")
    fun observeStickers(): Flow<List<CustomStickerEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSticker(sticker: CustomStickerEntity)

    @Query("DELETE FROM custom_stickers WHERE id = :id")
    suspend fun deleteStickerById(id: String)
}

@Dao
interface PersonaCardDao {
    @Query("SELECT * FROM persona_cards ORDER BY updatedAt DESC")
    fun observeAllPersonas(): Flow<List<PersonaCardEntity>>

    @Query("SELECT * FROM persona_cards WHERE id = :id LIMIT 1")
    suspend fun getPersonaById(id: String): PersonaCardEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPersona(persona: PersonaCardEntity)

    @Query("DELETE FROM persona_cards WHERE id = :id")
    suspend fun deletePersonaById(id: String)
}

@Dao
interface McpServerDao {
    @Query("SELECT * FROM mcp_servers ORDER BY lastSyncedAt DESC, id ASC")
    fun observeAllServers(): Flow<List<McpServerEntity>>

    @Query("SELECT * FROM mcp_servers")
    suspend fun getAllServersOnce(): List<McpServerEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertServer(server: McpServerEntity)

    @Query("DELETE FROM mcp_servers WHERE id = :id")
    suspend fun deleteServerById(id: String)
}

@Dao
interface VaultApiKeyDao {
    @Query("SELECT * FROM vault_api_keys ORDER BY updatedAt DESC, id ASC")
    fun observeAllKeys(): Flow<List<VaultApiKeyEntity>>

    @Query("SELECT * FROM vault_api_keys ORDER BY updatedAt DESC, id ASC")
    suspend fun getAllKeysOnce(): List<VaultApiKeyEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertKey(key: VaultApiKeyEntity)

    @Query("DELETE FROM vault_api_keys WHERE id = :id")
    suspend fun deleteKeyById(id: String)
}

@Dao
interface GlobalLorebookDao {
    @Query("SELECT * FROM global_lorebooks ORDER BY updatedAt DESC")
    fun observeAllLorebooks(): Flow<List<GlobalLorebookEntity>>

    @Query("SELECT * FROM global_lorebooks")
    suspend fun getAllLorebooksOnce(): List<GlobalLorebookEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLorebook(lorebook: GlobalLorebookEntity)

    @Query("DELETE FROM global_lorebooks WHERE id = :id")
    suspend fun deleteLorebookById(id: String)
}

@Dao
interface SamplerPresetDao {
    @Query("SELECT * FROM sampler_presets ORDER BY isBuiltIn DESC, name ASC")
    fun observeAllPresets(): Flow<List<SamplerPresetEntity>>

    @Query("SELECT COUNT(*) FROM sampler_presets")
    suspend fun getPresetCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPresets(presets: List<SamplerPresetEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPreset(preset: SamplerPresetEntity)

    @Query("DELETE FROM sampler_presets WHERE id = :id")
    suspend fun deletePresetById(id: String)
}

@Dao
interface SlashPromptTemplateDao {
    @Query("SELECT * FROM slash_prompt_templates ORDER BY command ASC")
    fun observeAllTemplates(): Flow<List<SlashPromptTemplateEntity>>

    @Query("SELECT COUNT(*) FROM slash_prompt_templates")
    suspend fun getTemplateCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTemplates(templates: List<SlashPromptTemplateEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTemplate(template: SlashPromptTemplateEntity)

    @Query("DELETE FROM slash_prompt_templates WHERE id = :id")
    suspend fun deleteTemplateById(id: String)
}

@Dao
interface CustomLlmProviderDao {
    @Query("SELECT * FROM custom_llm_providers ORDER BY lastSyncedAt DESC, id ASC")
    fun observeAllProviders(): Flow<List<CustomLlmProviderEntity>>

    @Query("SELECT * FROM custom_llm_providers")
    suspend fun getAllProvidersOnce(): List<CustomLlmProviderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProvider(provider: CustomLlmProviderEntity)

    @Query("DELETE FROM custom_llm_providers WHERE id = :id")
    suspend fun deleteProviderById(id: String)
}

@Dao
interface RestMediaConnectorDao {
    @Query("SELECT * FROM rest_media_connectors ORDER BY updatedAt DESC, id ASC")
    fun observeAllConnectors(): Flow<List<RestMediaConnectorEntity>>

    @Query("SELECT * FROM rest_media_connectors ORDER BY updatedAt DESC, id ASC")
    suspend fun getAllConnectorsOnce(): List<RestMediaConnectorEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConnector(connector: RestMediaConnectorEntity)

    @Query("DELETE FROM rest_media_connectors WHERE id = :id")
    suspend fun deleteConnectorById(id: String)
}

@Dao
interface MediaCreationDao {
    @Query("SELECT * FROM media_creations ORDER BY createdAt DESC")
    fun observeAllCreations(): Flow<List<MediaCreationEntity>>

    @Query("SELECT * FROM media_creations ORDER BY createdAt DESC")
    suspend fun getAllCreationsOnce(): List<MediaCreationEntity>

    @Query("SELECT * FROM media_creations WHERE id = :id LIMIT 1")
    suspend fun getCreationById(id: String): MediaCreationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCreation(creation: MediaCreationEntity)

    @Query("DELETE FROM media_creations WHERE id = :id")
    suspend fun deleteCreationById(id: String)
}

@Dao
interface SkillDao {
    @Query("SELECT * FROM skills ORDER BY isGlobalDefault DESC, updatedAt DESC, slug ASC")
    fun observeAllSkills(): Flow<List<SkillEntity>>

    @Query("SELECT * FROM skills ORDER BY isGlobalDefault DESC, updatedAt DESC, slug ASC")
    suspend fun getAllSkillsOnce(): List<SkillEntity>

    @Query("SELECT * FROM skills WHERE id = :id LIMIT 1")
    suspend fun getSkillById(id: String): SkillEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSkill(skill: SkillEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSkills(skills: List<SkillEntity>)

    @Query("DELETE FROM skills WHERE id = :id")
    suspend fun deleteSkillById(id: String)
}

@Dao
interface AgentProfileDao {
    @Query("SELECT * FROM agent_profiles ORDER BY updatedAt DESC, id ASC")
    fun observeAllAgents(): Flow<List<AgentProfileEntity>>

    @Query("SELECT * FROM agent_profiles ORDER BY updatedAt DESC, id ASC")
    suspend fun getAllAgentsOnce(): List<AgentProfileEntity>

    @Query("SELECT * FROM agent_profiles WHERE id = :id LIMIT 1")
    suspend fun getAgentById(id: String): AgentProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAgent(agent: AgentProfileEntity)

    @Query("DELETE FROM agent_profiles WHERE id = :id")
    suspend fun deleteAgentById(id: String)
}

@Dao
interface AgentMemoryDao {
    @Query("SELECT * FROM agent_memories ORDER BY updatedAt DESC, id ASC")
    fun observeAllMemories(): Flow<List<AgentMemoryEntity>>

    @Query("SELECT * FROM agent_memories ORDER BY updatedAt DESC, id ASC")
    suspend fun getAllMemoriesOnce(): List<AgentMemoryEntity>

    @Query("SELECT * FROM agent_memories WHERE id = :id LIMIT 1")
    suspend fun getMemoryById(id: String): AgentMemoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMemory(memory: AgentMemoryEntity)

    @Query("DELETE FROM agent_memories WHERE id = :id")
    suspend fun deleteMemoryById(id: String)

    @Query("DELETE FROM agent_memories WHERE agentId = :agentId")
    suspend fun deleteMemoriesForAgent(agentId: String)
}

@Dao
interface CustomWebhookDao {
    @Query("SELECT * FROM agent_webhooks ORDER BY updatedAt DESC, slug ASC")
    fun observeAllWebhooks(): Flow<List<CustomWebhookEntity>>

    @Query("SELECT * FROM agent_webhooks ORDER BY updatedAt DESC, slug ASC")
    suspend fun getAllWebhooksOnce(): List<CustomWebhookEntity>

    @Query("SELECT * FROM agent_webhooks WHERE id = :id LIMIT 1")
    suspend fun getWebhookById(id: String): CustomWebhookEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWebhook(webhook: CustomWebhookEntity)

    @Query("DELETE FROM agent_webhooks WHERE id = :id")
    suspend fun deleteWebhookById(id: String)
}
