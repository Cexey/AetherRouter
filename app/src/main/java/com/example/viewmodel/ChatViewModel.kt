package com.example.viewmodel

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.AgentApprovalPreviewSpec
import com.example.core.AgentToolEngine
import com.example.core.BackupImportErrorCode
import com.example.core.BackupImportException
import com.example.core.CodeArtifactUtils
import com.example.core.ContextAndCostEstimator
import com.example.core.ContextCostMetrics
import com.example.core.DocumentExtractor
import com.example.core.ExportManager
import com.example.core.InlineMediaManager
import com.example.core.LiveClockProvider
import com.example.core.LiveClockSnapshot
import com.example.core.PersonaCardEngine
import com.example.core.SkillMarkdownCodec
import com.example.core.SmartReplyGenerator
import com.example.core.VoiceEngineManager
import com.example.core.VoiceUiState
import com.example.data.local.PreferencesRepository
import com.example.data.model.ActiveMcpToolExecution
import com.example.data.model.ActiveMediaGenerationJob
import com.example.data.model.AgentApprovalPolicy
import com.example.data.model.AgentMemoryCategory
import com.example.data.model.AgentMemoryEntry
import com.example.data.model.AgentMemoryScope
import com.example.data.model.AgentPlanStepStatus
import com.example.data.model.AgentProfile
import com.example.data.model.AgentRunState
import com.example.data.model.AgentRunStatus
import com.example.data.model.AgentToolRiskLevel
import com.example.data.model.AppPreferences
import com.example.data.model.AppearanceConfig
import com.example.data.model.AttachmentKind
import com.example.data.model.ChatAttachment
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.CreatorProfile
import com.example.data.model.CustomLlmProvider
import com.example.data.model.CustomSticker
import com.example.data.model.CustomWebhookTool
import com.example.data.model.ExportFormat
import com.example.data.model.Folder
import com.example.data.model.GitHubContentEntry
import com.example.data.model.GitHubPendingPush
import com.example.data.model.GitHubRepoSummary
import com.example.data.model.GlobalLorebook
import com.example.data.model.ImageEditTransform
import com.example.data.model.InlineMediaAsset
import com.example.data.model.LinkOpenBehavior
import com.example.data.model.LiveArtifactPreviewRequest
import com.example.data.model.McpPromptDef
import com.example.data.model.McpServerConfig
import com.example.data.model.McpServerHealthResult
import com.example.data.model.McpToolDef
import com.example.data.model.McpTrustScope
import com.example.data.model.MediaAssetKind
import com.example.data.model.MediaCreation
import com.example.data.model.MessageSwipe
import com.example.data.model.ModelInfo
import com.example.data.model.OpenRouterActivityBreakdown
import com.example.data.model.OpenRouterAlertState
import com.example.data.model.OpenRouterCreditBalance
import com.example.data.model.OpenRouterUsageSnapshot
import com.example.data.model.PendingAgentApproval
import com.example.data.model.PendingMcpToolConfirmation
import com.example.data.model.PersonaCard
import com.example.data.model.ReasoningEffort
import com.example.data.model.RestMediaConnector
import com.example.data.model.RestMediaKind
import com.example.data.model.SamplerPreset
import com.example.data.model.SkillDocument
import com.example.data.model.SkillReferenceDoc
import com.example.data.model.SlashPromptTemplate
import com.example.data.model.ThemeMode
import com.example.data.model.ToolExecutionMeta
import com.example.data.model.UrlCitation
import com.example.data.model.VaultApiKey
import com.example.data.model.WebSearchEngine
import com.example.data.model.WebSearchMode
import com.example.data.repository.UsageRepository
import com.example.data.repository.VaultImportSummary
import com.example.data.repository.VaultRepository
import com.example.network.CustomWebhookClient
import com.example.network.GitHubRepository
import com.example.network.LiveWebFetcher
import com.example.network.LlmEndpointTarget
import com.example.network.McpJsonRpcClient
import com.example.network.OpenRouterApiException
import com.example.network.OpenRouterStreamClient
import com.example.network.OpenRouterStreamEvent
import com.example.network.RestMediaConnectorClient
import com.example.network.RestMediaExecutionParams
import com.example.network.ToolCallPayload
import com.example.network.WebhookCallResult
import com.example.ui.components.GitHubStudioUiState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID

data class StreamingUiState(
    val isStreaming: Boolean = false,
    val statusNote: String = "",
    val activeToolName: String = "",
    val content: String = "",
    val reasoningText: String = "",
    val reasoningDetailsJson: String = "",
    val hasEncryptedSignature: Boolean = false,
    val citations: List<UrlCitation> = emptyList(),
    val thinkingStartedAtMs: Long = 0L,
    val thinkingElapsedMs: Long = 0L,
    val modelId: String = "",
)

data class CompareLaneState(
    val modelId: String = "",
    val content: String = "",
    val reasoningText: String = "",
    val reasoningDetailsJson: String = "",
    val citations: List<UrlCitation> = emptyList(),
    val isStreaming: Boolean = false,
    val promptTokens: Int = 0,
    val completionTokens: Int = 0,
    val elapsedMs: Long = 0L,
    val error: String? = null,
)

data class ModelCompareUiState(
    val prompt: String = "",
    val modelBId: String = "",
    val laneA: CompareLaneState = CompareLaneState(),
    val laneB: CompareLaneState = CompareLaneState(),
) {
    val isRunning: Boolean
        get() = laneA.isStreaming || laneB.isStreaming
}

sealed interface BackupImportDialogState {
    data class Importing(val fileName: String) : BackupImportDialogState
    data class NeedsPassphrase(
        val uri: Uri,
        val fileName: String,
        val errorMessage: String? = null,
    ) : BackupImportDialogState
    data class Success(
        val summary: VaultImportSummary,
        val formatLabel: String,
        val fileName: String,
    ) : BackupImportDialogState
    data class Failure(
        val title: String,
        val message: String,
        val fileName: String? = null,
        val isKeystoreMismatch: Boolean = false,
    ) : BackupImportDialogState
}

data class ChatWorkspaceUiState(
    val preferences: AppPreferences = AppPreferences(),
    val clock: LiveClockSnapshot = LiveClockProvider.captureSnapshot(),
    val folders: List<Folder> = emptyList(),
    val selectedFolderFilterId: String? = null,
    val conversations: List<Conversation> = emptyList(),
    val drawerSearchQuery: String = "",
    val activeConversation: Conversation? = null,
    val activeModel: ModelInfo? = null,
    val allModels: List<ModelInfo> = emptyList(),
    val messages: List<ChatMessage> = emptyList(),
    val streaming: StreamingUiState = StreamingUiState(),
    val composerText: String = "",
    val stagedAttachments: List<ChatAttachment> = emptyList(),
    val customStickers: List<CustomSticker> = emptyList(),
    val isProcessingAttachment: Boolean = false,
    val isFetchingWebpage: Boolean = false,
    val snackbarMessage: String? = null,
    val inAppBrowserUrl: String? = null,
    val pendingLinkChoiceUrl: String? = null,
    val personas: List<PersonaCard> = emptyList(),
    val activePersona: PersonaCard? = null,
    val mcpServers: List<McpServerConfig> = emptyList(),
    val vaultApiKeys: List<VaultApiKey> = emptyList(),
    val isSyncingMcpServerId: String? = null,
    val draftMcpToolsEnabled: Boolean = false,
    val pendingMcpConfirmation: PendingMcpToolConfirmation? = null,
    val activeMcpExecution: ActiveMcpToolExecution? = null,
    val savingMediaIds: Set<String> = emptySet(),
    val voiceState: VoiceUiState = VoiceUiState(),
    val smartReplies: List<String> = emptyList(),
    val contextCostMetrics: ContextCostMetrics = ContextCostMetrics(),
    val creditBalance: OpenRouterCreditBalance? = null,
    val isLoadingCredits: Boolean = false,
    val globalLorebooks: List<GlobalLorebook> = emptyList(),
    val samplerPresets: List<SamplerPreset> = emptyList(),
    val slashTemplates: List<SlashPromptTemplate> = emptyList(),
    val isCompressingContext: Boolean = false,
    val compareState: ModelCompareUiState = ModelCompareUiState(),
    val lastMatchedLorebookCount: Int = 0,
    val usageSnapshot: OpenRouterUsageSnapshot? = null,
    val activityBreakdown: OpenRouterActivityBreakdown? = null,
    val isLoadingActivity: Boolean = false,
    val openRouterAlert: OpenRouterAlertState? = null,
    val liveArtifactPreview: LiveArtifactPreviewRequest? = null,
    val gitHubState: GitHubStudioUiState = GitHubStudioUiState(),
    val customLlmProviders: List<CustomLlmProvider> = emptyList(),
    val restMediaConnectors: List<RestMediaConnector> = emptyList(),
    val mediaCreations: List<MediaCreation> = emptyList(),
    val mcpHealthByServerId: Map<String, McpServerHealthResult> = emptyMap(),
    val testingMcpServerId: String? = null,
    val activeMediaGenJob: ActiveMediaGenerationJob? = null,
    val isVisualEditSaving: Boolean = false,
    val backupImportState: BackupImportDialogState? = null,
    val skills: List<SkillDocument> = emptyList(),
    val stagedOneShotSkillIds: List<String> = emptyList(),
    val activeSkillsForChat: List<SkillDocument> = emptyList(),
    val activeSkillIdsForChat: Set<String> = emptySet(),
    val agentProfiles: List<AgentProfile> = emptyList(),
    val activeAgent: AgentProfile? = null,
    val agentMemories: List<AgentMemoryEntry> = emptyList(),
    val customWebhooks: List<CustomWebhookTool> = emptyList(),
    val agentRunState: AgentRunState = AgentRunState(),
    val pendingAgentApproval: PendingAgentApproval? = null,
    val testingWebhookId: String? = null,
    val lastWebhookTestResult: Pair<String, WebhookCallResult>? = null,
) {
    val isMcpToolsActiveForChat: Boolean
        get() = activeConversation?.let { it.mcpToolsEnabled || it.enabledMcpServerIds.isNotEmpty() }
            ?: draftMcpToolsEnabled

    val globallyEnabledMcpServerCount: Int
        get() = mcpServers.count { it.isEnabled }

    val globallyEnabledToolSourceCount: Int
        get() = mcpServers.count { it.isEnabled } + restMediaConnectors.count { it.isEnabled && it.exposeAsChatTool }

    val mcpSlashPrompts: List<Pair<McpServerConfig, McpPromptDef>>
        get() = mcpServers.filter { it.isEnabled }.flatMap { srv ->
            srv.prompts.map { srv to it }
        }

    val stagedOneShotSkills: List<SkillDocument>
        get() = stagedOneShotSkillIds.mapNotNull { id -> skills.firstOrNull { it.id == id } }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(
    private val vaultRepository: VaultRepository,
    private val preferencesRepository: PreferencesRepository,
    private val streamClient: OpenRouterStreamClient,
    private val liveWebFetcher: LiveWebFetcher,
    private val liveClockProvider: LiveClockProvider,
    private val documentExtractor: DocumentExtractor,
    private val exportManager: ExportManager,
    private val personaCardEngine: PersonaCardEngine,
    private val mcpClient: McpJsonRpcClient,
    private val restMediaClient: RestMediaConnectorClient,
    private val inlineMediaManager: InlineMediaManager,
    private val voiceEngineManager: VoiceEngineManager,
    private val usageRepository: UsageRepository,
    private val gitHubRepository: GitHubRepository,
    private val customWebhookClient: CustomWebhookClient,
) : ViewModel() {

    private sealed interface AgentApprovalDecision {
        data object ApproveOnce : AgentApprovalDecision
        data object ApproveForRun : AgentApprovalDecision
        data class Deny(val reason: String) : AgentApprovalDecision
    }

    private data class DraftConversationConfig(
        val modelId: String? = null,
        val providerId: String = "openrouter",
        val folderId: String? = null,
        val mcpToolsEnabled: Boolean = false,
        val systemPromptOverride: String = "",
        val temperature: Float = 0.7f,
        val topP: Float = 1.0f,
        val maxTokens: Int = 4096,
        val contextWindowLimit: Int = 128_000,
        val reasoningEffort: ReasoningEffort = ReasoningEffort.MEDIUM,
        val webSearchEnabled: Boolean? = null,
        val webSearchMode: WebSearchMode? = null,
        val webSearchEngine: WebSearchEngine? = null,
        val webMaxResults: Int? = null,
        val webMaxTotalResults: Int? = null,
        val fallbackModelIds: List<String> = emptyList(),
        val enabledSkillIds: List<String> = emptyList(),
        val disabledGlobalSkillIds: List<String> = emptyList(),
        val activeAgentId: String? = null,
    )

    private val activeConversationId = MutableStateFlow<String?>(null)
    private val draftConfig = MutableStateFlow(DraftConversationConfig())
    private val selectedFolderFilterId = MutableStateFlow<String?>(null)
    private val drawerSearchQuery = MutableStateFlow("")
    private val searchMatchingIds = MutableStateFlow<Set<String>>(emptySet())
    private val streamingState = MutableStateFlow(StreamingUiState())
    private val composerText = MutableStateFlow("")
    private val stagedAttachments = MutableStateFlow<List<ChatAttachment>>(emptyList())
    private val stagedOneShotSkillIds = MutableStateFlow<List<String>>(emptyList())
    private val isProcessingAttachment = MutableStateFlow(false)
    private val isFetchingWebpage = MutableStateFlow(false)
    private val isSyncingMcpServerId = MutableStateFlow<String?>(null)
    private val testingMcpServerId = MutableStateFlow<String?>(null)
    private val mcpHealthByServerId = MutableStateFlow<Map<String, McpServerHealthResult>>(emptyMap())
    private val pendingMcpConfirmation = MutableStateFlow<PendingMcpToolConfirmation?>(null)
    private val activeMcpExecution = MutableStateFlow<ActiveMcpToolExecution?>(null)
    private val activeMediaGenJob = MutableStateFlow<ActiveMediaGenerationJob?>(null)
    private val isVisualEditSaving = MutableStateFlow(false)
    private val backupImportState = MutableStateFlow<BackupImportDialogState?>(null)
    private var pendingBackupPassphrase: String = ""
    private val savingMediaIds = MutableStateFlow<Set<String>>(emptySet())
    private val snackbarMessage = MutableStateFlow<String?>(null)
    private val inAppBrowserUrl = MutableStateFlow<String?>(null)
    private val pendingLinkChoiceUrl = MutableStateFlow<String?>(null)
    private val creditBalance = MutableStateFlow<OpenRouterCreditBalance?>(null)
    private val isLoadingCredits = MutableStateFlow(false)
    private val isLoadingActivity = MutableStateFlow(false)
    private val openRouterAlert = MutableStateFlow<OpenRouterAlertState?>(null)
    private val liveArtifactPreview = MutableStateFlow<LiveArtifactPreviewRequest?>(null)
    private val gitHubState = MutableStateFlow(GitHubStudioUiState())
    private val isCompressingContext = MutableStateFlow(false)
    private val compareState = MutableStateFlow(ModelCompareUiState())
    private val lastMatchedLorebookCount = MutableStateFlow(0)
    private val agentRunState = MutableStateFlow(AgentRunState())
    private val pendingAgentApproval = MutableStateFlow<PendingAgentApproval?>(null)
    private val isAgentPaused = MutableStateFlow(false)
    private val testingWebhookId = MutableStateFlow<String?>(null)
    private val lastWebhookTestResult = MutableStateFlow<Pair<String, WebhookCallResult>?>(null)

    private val sessionApprovedTools = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private val runApprovedAgentKeys = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private var activeStreamJob: Job? = null
    private var activeMcpCallJob: Job? = null
    private var activeStudioMediaJob: Job? = null
    private var pendingMcpDecision: CompletableDeferred<McpTrustScope?>? = null
    private var pendingAgentDecision: CompletableDeferred<AgentApprovalDecision>? = null
    private var agentResumeDeferred: CompletableDeferred<String>? = null
    private var compareJobA: Job? = null
    private var compareJobB: Job? = null
    private var searchJob: Job? = null
    private var autoSpeakNextResponse: Boolean = false

    private val activeConversationFlow = activeConversationId.flatMapLatest { id ->
        if (id == null) flowOf(null) else vaultRepository.observeConversation(id)
    }

    private val activeMessagesFlow = activeConversationId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else vaultRepository.observeMessages(id)
    }

    val preferencesState: StateFlow<AppPreferences> = preferencesRepository.appPreferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppPreferences())

    private val filteredConversationsFlow = combine(
        vaultRepository.observeConversations(),
        selectedFolderFilterId,
        drawerSearchQuery,
        searchMatchingIds,
    ) { allConvs, folderFilter, query, matches ->
        val nonEmpty = allConvs.filter { it.messageCount > 0 || it.isPinned || it.personaId != null || it.activeAgentId != null }
        val byFolder = if (folderFilter == null) nonEmpty else nonEmpty.filter { it.folderId == folderFilter }
        val bySearch = if (query.isBlank()) byFolder else byFolder.filter { it.id in matches }
        bySearch.sortedByDescending { it.isPinned }
    }

    private val baseDataFlow = combine(
        preferencesState,
        liveClockProvider.clockState,
        filteredConversationsFlow,
        activeConversationFlow,
        vaultRepository.observeModels(),
    ) { prefs, clock, convs, activeConv, models ->
        Tuple5(prefs, clock, convs, activeConv, models)
    }

    private val interactionFlow = combine(
        activeMessagesFlow,
        streamingState,
        composerText,
        drawerSearchQuery,
        isFetchingWebpage,
    ) { msgs, stream, text, search, fetching ->
        Tuple5(msgs, stream, text, search, fetching)
    }

    private val mediaAndFolderFlow = combine(
        vaultRepository.observeFolders(),
        selectedFolderFilterId,
        stagedAttachments,
        vaultRepository.observeCustomStickers(),
        isProcessingAttachment,
    ) { folders, folderFilter, staged, stickers, processing ->
        Tuple5(folders, folderFilter, staged, stickers, processing)
    }

    private val overlayFlow = combine(
        snackbarMessage,
        inAppBrowserUrl,
        pendingLinkChoiceUrl,
        isCompressingContext,
        compareState,
    ) { snack, browserUrl, choiceUrl, compressing, compare ->
        Tuple5(snack, browserUrl, choiceUrl, compressing, compare)
    }

    private val extrasFlow = combine(
        vaultRepository.observeGlobalLorebooks(),
        vaultRepository.observeSamplerPresets(),
        vaultRepository.observeSlashTemplates(),
        creditBalance,
        isLoadingCredits,
    ) { lorebooks, presets, templates, credits, loadingCredits ->
        Tuple5(lorebooks, presets, templates, credits, loadingCredits)
    }

    private val phase4UsageFlow = combine(
        usageRepository.usageSnapshot,
        usageRepository.activityBreakdown,
        isLoadingActivity,
        openRouterAlert,
        combine(liveArtifactPreview, gitHubState) { preview, gh -> preview to gh },
    ) { usageSnap, activity, loadingAct, alert, previewAndGh ->
        Tuple5(usageSnap, activity, loadingAct, alert, previewAndGh)
    }

    private val mcpRuntimeFlow = combine(
        vaultRepository.observeVaultApiKeys(),
        draftConfig,
        pendingMcpConfirmation,
        activeMcpExecution,
        savingMediaIds,
    ) { keys, draft, pendingConfirm, activeExec, savingIds ->
        Tuple5(keys, draft.mcpToolsEnabled, pendingConfirm, activeExec, savingIds)
    }

    private val agentVaultFlow = combine(
        vaultRepository.observeAgentProfiles(),
        vaultRepository.observeAgentMemories(),
        vaultRepository.observeCustomWebhooks(),
        agentRunState,
        combine(pendingAgentApproval, testingWebhookId, lastWebhookTestResult) { approval, testingId, testRes ->
            Triple(approval, testingId, testRes)
        },
    ) { agents, memories, webhooks, runState, approvalTriple ->
        Tuple5(agents, memories, webhooks, runState, approvalTriple)
    }

    private val skillsBundleFlow = combine(
        vaultRepository.observeSkills(),
        stagedOneShotSkillIds,
        draftConfig,
        agentVaultFlow,
    ) { allSkills, stagedSkillIds, draft, agentBundle ->
        Tuple4(allSkills, stagedSkillIds, draft, agentBundle)
    }

    private val powerSuiteFlow = combine(
        vaultRepository.observeCustomLlmProviders(),
        vaultRepository.observeRestMediaConnectors(),
        vaultRepository.observeMediaCreations(),
        combine(mcpHealthByServerId, testingMcpServerId, skillsBundleFlow) { health, testing, skillsQuad ->
            Triple(health, testing, skillsQuad)
        },
        combine(activeMediaGenJob, isVisualEditSaving, backupImportState) { job, savingEdit, backupImport ->
            Triple(job, savingEdit, backupImport)
        },
    ) { providers, connectors, creations, healthAndSkills, studioTriple ->
        Tuple5(providers, connectors, creations, healthAndSkills, studioTriple)
    }

    private val powerToolsFlow = combine(
        vaultRepository.observePersonas(),
        vaultRepository.observeMcpServers(),
        combine(isSyncingMcpServerId, mcpRuntimeFlow) { syncingId, mcpRuntime -> syncingId to mcpRuntime },
        combine(voiceEngineManager.state, powerSuiteFlow) { voice, suite -> voice to suite },
        combine(extrasFlow, lastMatchedLorebookCount, phase4UsageFlow) { ext, loreCount, p4 ->
            Triple(ext, loreCount, p4)
        },
    ) { personas, mcpServers, mcpPair, voiceAndSuite, extTriple ->
        Tuple5(personas, mcpServers, mcpPair, voiceAndSuite, extTriple)
    }

    val uiState: StateFlow<ChatWorkspaceUiState> = combine(
        baseDataFlow,
        interactionFlow,
        mediaAndFolderFlow,
        overlayFlow,
        powerToolsFlow,
    ) { base, interaction, mediaFolder, overlay, power ->
        val prefs = base.a
        val activeConv = base.d
        val (voiceState, suite) = power.d
        val customProviders = suite.a
        val restConnectors = suite.b
        val mediaCreations = suite.c
        val (mcpHealthMap, testingServerId, skillsQuad) = suite.d
        val allSkills = skillsQuad.a
        val stagedSkillIds = skillsQuad.b
        val currentDraft = skillsQuad.c
        val agentBundle = skillsQuad.d
        val allAgents = agentBundle.a
        val allAgentMemories = agentBundle.b
        val allWebhooks = agentBundle.c
        val currentRunState = agentBundle.d
        val (currentAgentApproval, currentTestingWebhookId, currentWebhookTestRes) = agentBundle.e
        val (activeMediaJob, visualEditSaving, importDialogState) = suite.e

        val activeAgentId = activeConv?.activeAgentId ?: currentDraft.activeAgentId
        val activeAgent = activeAgentId?.let { aid -> allAgents.firstOrNull { it.id == aid } }

        val allModels = base.e + customProviders.filter { it.isEnabled }.flatMap { it.models }
        val modelId = activeConv?.modelId ?: prefs.defaultModelId
        val activeProviderId = activeConv?.providerId ?: currentDraft.providerId
        val modelById = allModels.associateBy { it.id }
        val activeModel = allModels.firstOrNull { it.id == modelId && it.providerId == activeProviderId }
            ?: modelById[modelId]
        val msgs = interaction.a
        val stream = interaction.b
        val activePersona = activeConv?.personaId?.let { pid -> power.a.firstOrNull { it.id == pid } }
        val (extras, matchedLoreCount, p4) = power.e
        val (syncingMcpId, mcpRuntime) = power.c
        val enabledLorebooks = if (activeConv != null && activeConv.enabledLorebookIds.isNotEmpty()) {
            extras.a.filter { it.id in activeConv.enabledLorebookIds }
        } else {
            emptyList()
        }
        val projectInstructions = activeConv?.folderId?.let { fid ->
            mediaFolder.a.firstOrNull { it.id == fid }?.projectInstructions.orEmpty()
        }.orEmpty()
        val effectiveEnabledSkillIds = ((activeConv?.enabledSkillIds ?: currentDraft.enabledSkillIds) +
            activeAgent?.linkedSkillIds.orEmpty()).distinct()
        val effectiveDisabledGlobalSkillIds = activeConv?.disabledGlobalSkillIds ?: currentDraft.disabledGlobalSkillIds
        val activeSkillsForChat = resolveEffectiveSkills(
            allSkills = allSkills,
            enabledSkillIds = effectiveEnabledSkillIds,
            disabledGlobalSkillIds = effectiveDisabledGlobalSkillIds,
        )
        val activeSkillIdsForChat = activeSkillsForChat.map { it.id }.toSet()
        val validStagedOneShotIds = stagedSkillIds.filter { sid -> allSkills.any { it.id == sid } }
        val metricsSkills = (activeSkillsForChat + validStagedOneShotIds.mapNotNull { sid ->
            allSkills.firstOrNull { it.id == sid }
        }).distinctBy { it.id }
        val metrics = ContextAndCostEstimator.computeConversationMetrics(
            conversation = activeConv,
            messages = msgs,
            stagedAttachments = mediaFolder.c,
            activeModel = activeModel,
            modelById = modelById,
            activePersona = activePersona,
            activeGlobalLorebooks = enabledLorebooks,
            projectInstructions = projectInstructions,
            activeSkills = metricsSkills,
        )
        val smartReplies = if (prefs.smartRepliesEnabled && !stream.isStreaming) {
            SmartReplyGenerator.generateSuggestions(msgs)
        } else {
            emptyList()
        }
        val (artifactPreview, ghUi) = p4.e
        ChatWorkspaceUiState(
            preferences = prefs,
            clock = base.b,
            folders = mediaFolder.a,
            selectedFolderFilterId = mediaFolder.b,
            conversations = base.c,
            drawerSearchQuery = interaction.d,
            activeConversation = activeConv,
            activeModel = activeModel,
            allModels = allModels,
            messages = msgs,
            streaming = stream,
            composerText = interaction.c,
            stagedAttachments = mediaFolder.c,
            customStickers = mediaFolder.d,
            isProcessingAttachment = mediaFolder.e,
            isFetchingWebpage = interaction.e,
            snackbarMessage = overlay.a,
            inAppBrowserUrl = overlay.b,
            pendingLinkChoiceUrl = overlay.c,
            personas = power.a,
            activePersona = activePersona,
            mcpServers = power.b,
            vaultApiKeys = mcpRuntime.a,
            isSyncingMcpServerId = syncingMcpId,
            draftMcpToolsEnabled = mcpRuntime.b,
            pendingMcpConfirmation = mcpRuntime.c,
            activeMcpExecution = mcpRuntime.d,
            savingMediaIds = mcpRuntime.e,
            voiceState = voiceState,
            smartReplies = smartReplies,
            contextCostMetrics = metrics,
            creditBalance = extras.d ?: p4.a?.toLegacyCreditBalance(),
            isLoadingCredits = extras.e,
            globalLorebooks = extras.a,
            samplerPresets = extras.b,
            slashTemplates = extras.c,
            isCompressingContext = overlay.d,
            compareState = overlay.e,
            lastMatchedLorebookCount = matchedLoreCount,
            usageSnapshot = p4.a,
            activityBreakdown = p4.b,
            isLoadingActivity = p4.c,
            openRouterAlert = p4.d,
            liveArtifactPreview = artifactPreview,
            gitHubState = ghUi,
            customLlmProviders = customProviders,
            restMediaConnectors = restConnectors,
            mediaCreations = mediaCreations,
            mcpHealthByServerId = mcpHealthMap,
            testingMcpServerId = testingServerId,
            activeMediaGenJob = activeMediaJob,
            isVisualEditSaving = visualEditSaving,
            backupImportState = importDialogState,
            skills = allSkills,
            stagedOneShotSkillIds = validStagedOneShotIds,
            activeSkillsForChat = activeSkillsForChat,
            activeSkillIdsForChat = activeSkillIdsForChat,
            agentProfiles = allAgents,
            activeAgent = activeAgent,
            agentMemories = allAgentMemories,
            customWebhooks = allWebhooks,
            agentRunState = currentRunState,
            pendingAgentApproval = currentAgentApproval,
            testingWebhookId = currentTestingWebhookId,
            lastWebhookTestResult = currentWebhookTestRes,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ChatWorkspaceUiState(),
    )

    init {
        viewModelScope.launch {
            vaultRepository.ensureStarterModelsSeeded()
            vaultRepository.ensureStarterPresetsSeeded()
            vaultRepository.pruneEmptyDraftConversations()
            backfillExistingChatMediaToCreationsIfEmpty()
            val savedKey = preferencesRepository.getDecryptedApiKey()
            if (savedKey.isNotBlank()) {
                refreshCreditBalance(silent = true)
            }
            val savedMgmt = preferencesRepository.getDecryptedManagementApiKey()
            if (savedMgmt.isNotBlank()) {
                refreshActivityBreakdown(silent = true)
            }
        }
    }

    private suspend fun backfillExistingChatMediaToCreationsIfEmpty() {
        runCatching {
            val existing = vaultRepository.getMediaCreationsOnce()
            if (existing.isNotEmpty()) return
            val convs = vaultRepository.observeConversations().first()
            val seen = LinkedHashSet<String>()
            for (conv in convs.take(25)) {
                val msgs = vaultRepository.getMessagesOnce(conv.id)
                for (msg in msgs) {
                    for (asset in msg.mediaAssets) {
                        val dedupKey = asset.localFilePath.ifBlank { asset.url }
                        if (dedupKey.isBlank() || !seen.add(dedupKey)) continue
                        archiveInlineAssetAsCreation(
                            asset = asset,
                            prompt = "",
                            sourceLabel = asset.sourceToolName.ifBlank { conv.title },
                            conversationId = conv.id,
                            createdAt = msg.createdAt,
                        )
                    }
                }
            }
        }
    }

    fun updateComposerText(text: String) {
        composerText.value = text
    }

    fun updateDrawerSearch(query: String) {
        drawerSearchQuery.value = query
        searchJob?.cancel()
        if (query.isBlank()) {
            searchMatchingIds.value = emptySet()
            return
        }
        searchJob = viewModelScope.launch {
            searchMatchingIds.value = vaultRepository.searchConversations(query)
        }
    }

    fun selectConversation(conversationId: String) {
        if (streamingState.value.isStreaming) stopStreaming()
        activeConversationId.value = conversationId
        openRouterAlert.value = null
        lastMatchedLorebookCount.value = 0
    }

    fun startNewConversation() {
        if (streamingState.value.isStreaming) stopStreaming()
        activeConversationId.value = null
        draftConfig.value = DraftConversationConfig(folderId = selectedFolderFilterId.value)
        composerText.value = ""
        stagedAttachments.value = emptyList()
        openRouterAlert.value = null
        lastMatchedLorebookCount.value = 0
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            vaultRepository.deleteConversation(conversationId)
            if (activeConversationId.value == conversationId) {
                val remaining = vaultRepository.observeConversations().first()
                    .filter { it.messageCount > 0 || it.isPinned || it.personaId != null }
                activeConversationId.value = remaining.firstOrNull()?.id
            }
            showSnackbar("Conversation deleted")
        }
    }

    fun selectModelForActiveConversation(model: ModelInfo) {
        viewModelScope.launch {
            if (model.providerId == "openrouter") {
                preferencesRepository.setDefaultModelId(model.id)
            }
            val current = activeConversationId.value?.let { vaultRepository.getConversation(it) }
            if (current != null) {
                vaultRepository.updateConversation(
                    current.copy(
                        modelId = model.id,
                        providerId = model.providerId.ifBlank { "openrouter" },
                        contextWindowLimit = model.contextLength.coerceAtLeast(8_192),
                    ),
                )
            } else {
                draftConfig.value = draftConfig.value.copy(
                    modelId = model.id,
                    providerId = model.providerId.ifBlank { "openrouter" },
                    contextWindowLimit = model.contextLength.coerceAtLeast(8_192),
                )
            }
            val providerSuffix = if (model.providerId != "openrouter") " (${model.providerName})" else ""
            showSnackbar("Switched model to ${model.name}$providerSuffix")
        }
    }

    fun toggleQuickWebSearch() {
        viewModelScope.launch {
            val current = activeConversationId.value?.let { vaultRepository.getConversation(it) }
            val prefs = preferencesState.value
            if (current != null) {
                val nextEnabled = !current.webSearchEnabled
                vaultRepository.updateConversation(current.copy(webSearchEnabled = nextEnabled))
                preferencesRepository.setDefaultWebConfig(
                    enabled = nextEnabled,
                    mode = current.webSearchMode,
                    engine = current.webSearchEngine,
                    maxResults = current.webMaxResults,
                    maxTotalResults = current.webMaxTotalResults,
                )
                val modeLabel = if (current.webSearchMode == WebSearchMode.AGENTIC_TOOL) "Agentic" else "Always-On"
                showSnackbar(if (nextEnabled) "Live Web enabled ($modeLabel)" else "Live Web paused")
            } else {
                val nextEnabled = !(draftConfig.value.webSearchEnabled ?: prefs.defaultWebSearchEnabled)
                val mode = draftConfig.value.webSearchMode ?: prefs.defaultWebSearchMode
                val engine = draftConfig.value.webSearchEngine ?: prefs.defaultWebSearchEngine
                val maxRes = draftConfig.value.webMaxResults ?: prefs.defaultWebMaxResults
                val maxTotal = draftConfig.value.webMaxTotalResults ?: prefs.defaultWebMaxTotalResults
                draftConfig.value = draftConfig.value.copy(webSearchEnabled = nextEnabled)
                preferencesRepository.setDefaultWebConfig(
                    enabled = nextEnabled,
                    mode = mode,
                    engine = engine,
                    maxResults = maxRes,
                    maxTotalResults = maxTotal,
                )
                val modeLabel = if (mode == WebSearchMode.AGENTIC_TOOL) "Agentic" else "Always-On"
                showSnackbar(if (nextEnabled) "Live Web enabled ($modeLabel)" else "Live Web paused")
            }
        }
    }

    fun updateConversationSettings(
        systemPrompt: String,
        temperature: Float,
        topP: Float,
        maxTokens: Int,
        reasoningEffort: ReasoningEffort,
        webSearchEnabled: Boolean,
        webSearchMode: WebSearchMode,
        webSearchEngine: WebSearchEngine,
        webMaxResults: Int,
        webMaxTotalResults: Int,
        fallbackModelIds: List<String> = emptyList(),
    ) {
        viewModelScope.launch {
            val current = activeConversationId.value?.let { vaultRepository.getConversation(it) }
            val activeModelId = current?.modelId ?: draftConfig.value.modelId ?: preferencesState.value.defaultModelId
            val cleanFallbacks = fallbackModelIds.filter { it.isNotBlank() && it != activeModelId }.distinct().take(4)
            if (current != null) {
                vaultRepository.updateConversation(
                    current.copy(
                        systemPromptOverride = systemPrompt.trim(),
                        temperature = temperature.coerceIn(0f, 2f),
                        topP = topP.coerceIn(0.05f, 1f),
                        maxTokens = maxTokens.coerceIn(256, 65536),
                        reasoningEffort = reasoningEffort,
                        webSearchEnabled = webSearchEnabled,
                        webSearchMode = webSearchMode,
                        webSearchEngine = webSearchEngine,
                        webMaxResults = webMaxResults.coerceIn(1, 10),
                        webMaxTotalResults = webMaxTotalResults.coerceIn(5, 30),
                        fallbackModelIds = cleanFallbacks,
                    ),
                )
            } else {
                draftConfig.value = draftConfig.value.copy(
                    systemPromptOverride = systemPrompt.trim(),
                    temperature = temperature.coerceIn(0f, 2f),
                    topP = topP.coerceIn(0.05f, 1f),
                    maxTokens = maxTokens.coerceIn(256, 65536),
                    reasoningEffort = reasoningEffort,
                    webSearchEnabled = webSearchEnabled,
                    webSearchMode = webSearchMode,
                    webSearchEngine = webSearchEngine,
                    webMaxResults = webMaxResults.coerceIn(1, 10),
                    webMaxTotalResults = webMaxTotalResults.coerceIn(5, 30),
                    fallbackModelIds = cleanFallbacks,
                )
            }
            preferencesRepository.setDefaultWebConfig(
                enabled = webSearchEnabled,
                mode = webSearchMode,
                engine = webSearchEngine,
                maxResults = webMaxResults,
                maxTotalResults = webMaxTotalResults,
            )
            showSnackbar("Chat, Fallback & Web settings saved")
        }
    }

    private suspend fun resolveEndpointForConversation(providerId: String): Result<LlmEndpointTarget> {
        val cleanProvider = providerId.ifBlank { "openrouter" }
        if (cleanProvider == "openrouter") {
            val apiKey = preferencesRepository.getDecryptedApiKey()
            if (apiKey.isBlank()) {
                return Result.failure(IllegalStateException("Add your OpenRouter API key in Settings to send messages"))
            }
            return Result.success(
                LlmEndpointTarget(
                    completionsUrl = "https://openrouter.ai/api/v1/chat/completions",
                    apiKey = apiKey,
                    isOpenRouter = true,
                    providerName = "OpenRouter",
                ),
            )
        }
        val provider = vaultRepository.getCustomLlmProvidersOnce()
            .firstOrNull { it.id == cleanProvider }
            ?: return Result.failure(IllegalStateException("Custom provider not found. Switch models or re-add provider."))
        if (!provider.isEnabled) {
            return Result.failure(IllegalStateException("${provider.name} is disabled in Settings"))
        }
        val base = InlineMediaManager.validateRemoteNetworkUrl(
            provider.normalizedBaseUrl(),
            allowHttpLocalhost = true,
        ).getOrElse { return Result.failure(it) }
        val url = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
        val vaultKeys = vaultRepository.getVaultApiKeysOnce()
        val key = provider.resolveApiKey(vaultKeys)
        return Result.success(
            LlmEndpointTarget(
                completionsUrl = url,
                apiKey = key,
                isOpenRouter = false,
                providerName = provider.name,
            ),
        )
    }

    fun sendMessage(overrideText: String? = null) {
        val rawText = (overrideText ?: composerText.value).trim()
        val attachmentsToSend = if (overrideText == null) stagedAttachments.value else emptyList()
        if ((rawText.isEmpty() && attachmentsToSend.isEmpty()) || streamingState.value.isStreaming) return

        viewModelScope.launch {
            val allSkills = vaultRepository.getSkillsOnce()
            val inlineSkillMatch = SkillMarkdownCodec.resolveInlineSlashSkill(rawText, allSkills)
            val text = if (inlineSkillMatch != null) {
                if (inlineSkillMatch.second.isBlank() && attachmentsToSend.isEmpty()) {
                    stageOneShotSkill(inlineSkillMatch.first.id)
                    if (overrideText == null) {
                        composerText.value = ""
                    }
                    showSnackbar("Skill /${inlineSkillMatch.first.slug} staged — type your message to run it")
                    return@launch
                }
                inlineSkillMatch.second.ifBlank { "Apply the ${inlineSkillMatch.first.name} skill to the attached content." }
            } else {
                rawText
            }

            val oneShotSkillIds = buildList {
                if (overrideText == null) addAll(stagedOneShotSkillIds.value)
                inlineSkillMatch?.first?.id?.let { add(it) }
            }.distinct()

            val existingConv = activeConversationId.value?.let { vaultRepository.getConversation(it) }
            val activeProviderId = existingConv?.providerId ?: draftConfig.value.providerId
            val endpoint = resolveEndpointForConversation(activeProviderId).getOrElse { err ->
                showSnackbar(err.message ?: "Configure an API key in Settings to send messages")
                return@launch
            }

            val seedTitle = text.ifBlank { attachmentsToSend.firstOrNull()?.displayName.orEmpty() }
            val autoTitle = seedTitle.replace('\n', ' ').take(48).trim().ifBlank { "New Conversation" }

            var conv = ensureActiveConversation(initialTitle = autoTitle)
            val existingMessages = vaultRepository.getMessagesOnce(conv.id)
            if (existingMessages.isEmpty() && conv.title == "New Conversation" && autoTitle != "New Conversation") {
                conv = conv.copy(title = autoTitle)
                vaultRepository.updateConversation(conv)
            }

            val now = System.currentTimeMillis()
            val userMsg = ChatMessage(
                id = UUID.randomUUID().toString(),
                conversationId = conv.id,
                role = "user",
                content = text,
                attachments = attachmentsToSend,
                createdAt = now,
            )
            vaultRepository.saveMessage(userMsg)
            if (overrideText == null) {
                composerText.value = ""
                stagedAttachments.value = emptyList()
                stagedOneShotSkillIds.value = emptyList()
            }
            launchCompletionStream(
                endpoint = endpoint,
                conversation = conv,
                oneShotSkillIds = oneShotSkillIds,
            )
        }
    }

    fun regenerateAssistantMessage(message: ChatMessage) {
        if (streamingState.value.isStreaming) return
        viewModelScope.launch {
            val conv = vaultRepository.getConversation(message.conversationId) ?: return@launch
            val endpoint = resolveEndpointForConversation(conv.providerId).getOrElse { err ->
                showSnackbar(err.message ?: "Add your API key first")
                return@launch
            }
            vaultRepository.deleteMessagesAfter(conv.id, message.createdAt)
            launchCompletionStream(
                endpoint = endpoint,
                conversation = conv,
                replaceSwipeTargetMessage = message,
            )
        }
    }

    fun selectMessageSwipe(message: ChatMessage, newIndex: Int) {
        if (message.swipes.isEmpty() || newIndex !in message.swipes.indices) return
        val chosen = message.swipes[newIndex]
        viewModelScope.launch {
            vaultRepository.saveMessage(
                message.copy(
                    content = chosen.content,
                    reasoningContent = chosen.reasoningContent,
                    reasoningDetailsJson = chosen.reasoningDetailsJson,
                    thinkingDurationMs = chosen.thinkingDurationMs,
                    citations = chosen.citations,
                    modelUsed = chosen.modelUsed.ifBlank { message.modelUsed },
                    promptTokens = chosen.promptTokens,
                    completionTokens = chosen.completionTokens,
                    activeSwipeIndex = newIndex,
                ),
            )
        }
    }

    fun forkConversationAtMessage(message: ChatMessage) {
        if (streamingState.value.isStreaming) stopStreaming()
        viewModelScope.launch {
            val conv = vaultRepository.getConversation(message.conversationId) ?: return@launch
            val forked = vaultRepository.forkConversationAtMessage(conv, message)
            activeConversationId.value = forked.id
            showSnackbar("Branched chat: ${forked.title}")
        }
    }

    fun clearActiveConversationMessages() {
        if (streamingState.value.isStreaming) stopStreaming()
        viewModelScope.launch {
            val conv = activeConversationId.value?.let { vaultRepository.getConversation(it) } ?: return@launch
            vaultRepository.clearConversationMessages(conv.id)
            vaultRepository.updateConversation(
                conv.copy(contextSummary = "", summarizedUpToTimestamp = 0L),
            )
            lastMatchedLorebookCount.value = 0
            showSnackbar("Cleared conversation messages")
        }
    }

    fun editMessage(message: ChatMessage, updatedContent: String, reRunIfUser: Boolean = false) {
        val clean = updatedContent.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            vaultRepository.saveMessage(message.copy(content = clean))
            if (reRunIfUser && message.role == "user") {
                val conv = vaultRepository.getConversation(message.conversationId) ?: return@launch
                val endpoint = resolveEndpointForConversation(conv.providerId).getOrElse {
                    showSnackbar("Message updated (add API key to regenerate)")
                    return@launch
                }
                vaultRepository.deleteMessagesAfter(conv.id, message.createdAt)
                launchCompletionStream(endpoint = endpoint, conversation = conv)
            } else {
                showSnackbar("Message updated")
            }
        }
    }

    fun deleteMessage(messageId: String) {
        viewModelScope.launch {
            vaultRepository.deleteMessage(messageId)
            showSnackbar("Message deleted")
        }
    }

    fun stopStreaming() {
        val current = streamingState.value
        pendingMcpDecision?.complete(null)
        pendingMcpDecision = null
        pendingMcpConfirmation.value = null
        pendingAgentDecision?.complete(AgentApprovalDecision.Deny("Run stopped by user"))
        pendingAgentDecision = null
        pendingAgentApproval.value = null
        isAgentPaused.value = false
        agentResumeDeferred?.complete("")
        agentResumeDeferred = null
        if (agentRunState.value.isActiveRun) {
            agentRunState.value = agentRunState.value.copy(
                status = AgentRunStatus.STOPPED,
                activeActionLabel = "Stopped by user",
            )
        }
        activeMcpCallJob?.cancel()
        activeMcpCallJob = null
        activeMcpExecution.value = null
        activeStreamJob?.cancel()
        activeStreamJob = null
        if (current.isStreaming && (current.content.isNotBlank() || current.reasoningText.isNotBlank())) {
            val convId = activeConversationId.value
            if (convId != null) {
                viewModelScope.launch {
                    val partial = ChatMessage(
                        id = UUID.randomUUID().toString(),
                        conversationId = convId,
                        role = "assistant",
                        content = current.content.ifBlank { "(Stopped before final response)" },
                        reasoningContent = current.reasoningText,
                        reasoningDetailsJson = current.reasoningDetailsJson,
                        thinkingDurationMs = current.thinkingElapsedMs,
                        citations = current.citations,
                        modelUsed = current.modelId,
                        createdAt = System.currentTimeMillis(),
                    )
                    vaultRepository.saveMessage(partial)
                }
            }
        }
        streamingState.value = StreamingUiState()
    }

    fun confirmPendingMcpTool(scope: McpTrustScope = McpTrustScope.ONCE) {
        pendingMcpDecision?.complete(scope)
        pendingMcpDecision = null
        pendingMcpConfirmation.value = null
    }

    fun cancelPendingMcpTool() {
        pendingMcpDecision?.complete(null)
        pendingMcpDecision = null
        pendingMcpConfirmation.value = null
        showSnackbar("Tool call cancelled")
    }

    fun cancelActiveMcpExecution() {
        activeMcpCallJob?.cancel()
        activeMcpCallJob = null
        activeMcpExecution.value = null
        showSnackbar("Cancelled running tool")
    }

    /**
     * Re-runs a failed MCP or Async REST Media tool message directly from its collapsible activity card,
     * updates the tool message with fresh output/media, and resumes the assistant turn.
     */
    fun retryFailedToolMessage(message: ChatMessage) {
        if (streamingState.value.isStreaming) return
        val meta = message.toolMeta ?: run {
            showSnackbar("No retry metadata available for this tool call")
            return
        }
        viewModelScope.launch {
            val conv = vaultRepository.getConversation(message.conversationId) ?: return@launch
            val endpoint = resolveEndpointForConversation(conv.providerId).getOrElse { err ->
                showSnackbar(err.message ?: "Configure your API key before retrying")
                return@launch
            }
            val vaultKeys = vaultRepository.getVaultApiKeysOnce()
            val startedAt = System.currentTimeMillis()
            val outcome = when (meta.sourceKind) {
                "rest_media" -> {
                    val connector = vaultRepository.getRestMediaConnectorsOnce()
                        .firstOrNull { it.id == meta.serverId }
                    if (connector == null) {
                        ToolCallOutcome("Connector '${meta.serverName}' no longer exists.", emptyList(), isError = true, durationMs = 1L)
                    } else {
                        executeRestMediaConnectorTool(
                            callId = message.toolCallId.ifBlank { UUID.randomUUID().toString() },
                            connector = connector,
                            argumentsJson = meta.argumentsJson,
                            vaultKeys = vaultKeys,
                            skipConfirmation = true,
                        )
                    }
                }
                "mcp" -> {
                    val server = vaultRepository.getMcpServersOnce().firstOrNull { it.id == meta.serverId }
                    val tool = server?.tools?.firstOrNull { it.name == meta.toolName }
                    if (server == null || tool == null) {
                        ToolCallOutcome("MCP tool '${meta.toolName}' is unavailable on ${meta.serverName}.", emptyList(), isError = true, durationMs = 1L)
                    } else {
                        executeMcpServerTool(
                            callId = message.toolCallId.ifBlank { UUID.randomUUID().toString() },
                            server = server,
                            tool = tool,
                            argumentsJson = meta.argumentsJson,
                            vaultKeys = vaultKeys,
                            skipConfirmation = true,
                        )
                    }
                }
                else -> {
                    val url = runCatching { JSONObject(meta.argumentsJson).optString("url") }.getOrDefault("")
                    if (url.isBlank()) {
                        ToolCallOutcome("Error: Missing url parameter.", emptyList(), isError = true, durationMs = 1L)
                    } else {
                        liveWebFetcher.fetchPage(url).fold(
                            onSuccess = { p ->
                                ToolCallOutcome("Title: ${p.title}\nURL: ${p.url}\n\n${p.readableText}", emptyList(), isError = false, durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L))
                            },
                            onFailure = { e ->
                                ToolCallOutcome("Error fetching webpage: ${e.message}", emptyList(), isError = true, durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L))
                            },
                        )
                    }
                }
            }

            // Auto-cache & archive any newly generated media from retry
            val cachedMedia = outcome.mediaAssets.map { inlineMediaManager.autoCacheAssetLocally(it) }
            cachedMedia.forEach { asset ->
                archiveInlineAssetAsCreation(
                    asset = asset,
                    prompt = extractPromptHintFromArgs(meta.argumentsJson),
                    sourceLabel = "${meta.serverName} • ${meta.toolName}",
                    conversationId = conv.id,
                )
            }

            val updatedToolMsg = message.copy(
                content = "[Tool: ${meta.serverName} • ${meta.toolName}]\n${outcome.output}",
                mediaAssets = cachedMedia,
                toolMeta = meta.copy(durationMs = outcome.durationMs, isError = outcome.isError),
            )
            vaultRepository.saveMessage(updatedToolMsg)
            vaultRepository.deleteMessagesAfter(conv.id, message.createdAt)
            launchCompletionStream(endpoint = endpoint, conversation = conv)
        }
    }

    private data class ToolCallOutcome(
        val output: String,
        val mediaAssets: List<InlineMediaAsset>,
        val isError: Boolean,
        val durationMs: Long,
    )

    private fun launchCompletionStream(
        endpoint: LlmEndpointTarget,
        conversation: Conversation,
        maxToolDepth: Int = 5,
        replaceSwipeTargetMessage: ChatMessage? = null,
        oneShotSkillIds: List<String> = emptyList(),
    ) {
        activeStreamJob?.cancel()
        activeStreamJob = viewModelScope.launch {
            val prefs = preferencesState.value
            val customProviderModels = vaultRepository.getCustomLlmProvidersOnce().flatMap { it.models }
            val modelInfo = customProviderModels.firstOrNull {
                it.id == conversation.modelId && it.providerId == conversation.providerId
            } ?: vaultRepository.getModelById(conversation.modelId)
            val supportsTools = modelInfo?.supportsTools ?: true
            val supportsImageOutput = modelInfo?.supportsImageOutput ?: false
            val clockSnapshot = liveClockProvider.refreshNow()

            val activeAgent = conversation.activeAgentId?.let { vaultRepository.getAgentProfileById(it) }
            val effectiveMaxDepth = activeAgent?.maxAutonomousSteps?.coerceIn(3, 25) ?: maxToolDepth
            val githubPat = preferencesRepository.getDecryptedGitHubPat()
            val hasGitHubPat = githubPat.isNotBlank()

            runApprovedAgentKeys.clear()
            isAgentPaused.value = false
            agentResumeDeferred = null

            val initialStatus = when {
                activeAgent != null -> "${activeAgent.name} planning…"
                !endpoint.isOpenRouter -> "Connecting to ${endpoint.providerName}…"
                !conversation.webSearchEnabled -> "Connecting to OpenRouter…"
                conversation.webSearchMode == WebSearchMode.ALWAYS_ON_PLUGIN || !supportsTools ->
                    "Searching live web & generating…"
                else -> "Thinking (Live Web tools ready)…"
            }

            streamingState.value = StreamingUiState(
                isStreaming = true,
                statusNote = initialStatus,
                modelId = conversation.modelId,
            )

            val folderInstructions = conversation.folderId?.let { fId ->
                vaultRepository.observeFolders().first().firstOrNull { it.id == fId }?.projectInstructions.orEmpty()
            }.orEmpty()

            val allSkills = vaultRepository.getSkillsOnce()
            val mergedEnabledSkillIds = (conversation.enabledSkillIds + activeAgent?.linkedSkillIds.orEmpty()).distinct()
            val effectiveSkills = resolveEffectiveSkills(
                allSkills = allSkills,
                enabledSkillIds = mergedEnabledSkillIds,
                disabledGlobalSkillIds = conversation.disabledGlobalSkillIds,
                oneShotSkillIds = oneShotSkillIds,
            )
            val skillsSystemBlock = SkillMarkdownCodec.buildActiveSkillsSystemBlock(effectiveSkills)

            val preloadedMemories = if (activeAgent != null && activeAgent.enableMemoryTools) {
                vaultRepository.recallMemoriesForAgent(
                    agentId = activeAgent.id,
                    scope = activeAgent.memoryScope,
                    query = "",
                    limit = 12,
                )
            } else {
                emptyList()
            }
            val enabledWebhooks = if (activeAgent != null && activeAgent.enabledWebhookIds.isNotEmpty()) {
                vaultRepository.getCustomWebhooksOnce().filter {
                    it.isEnabled && it.id in activeAgent.enabledWebhookIds
                }
            } else {
                emptyList()
            }
            val agentRuntimeSystemBlock = if (activeAgent != null) {
                AgentToolEngine.buildAgentRuntimeSystemBlock(
                    agent = activeAgent,
                    preloadedMemories = preloadedMemories,
                    hasGitHubPat = hasGitHubPat,
                    enabledWebhooks = enabledWebhooks,
                )
            } else {
                ""
            }

            val effectivePersonaId = conversation.personaId ?: activeAgent?.linkedPersonaId
            val activePersona = effectivePersonaId?.let { vaultRepository.getPersonaById(it) }
            val extraLoreEntries = if (conversation.enabledLorebookIds.isNotEmpty()) {
                vaultRepository.getGlobalLorebooksOnce()
                    .filter { it.id in conversation.enabledLorebookIds }
                    .flatMap { it.entries }
            } else {
                emptyList()
            }
            val vaultKeys = vaultRepository.getVaultApiKeysOnce()
            val allServers = vaultRepository.getMcpServersOnce()
            val agentMcpIds = activeAgent?.enabledMcpServerIds.orEmpty().toSet()
            val toolsActive = conversation.mcpToolsEnabled ||
                conversation.enabledMcpServerIds.isNotEmpty() ||
                agentMcpIds.isNotEmpty()
            val candidateServers = when {
                conversation.mcpToolsEnabled -> allServers.filter { it.isEnabled }
                conversation.enabledMcpServerIds.isNotEmpty() || agentMcpIds.isNotEmpty() -> {
                    val allowedIds = conversation.enabledMcpServerIds.toSet() + agentMcpIds
                    allServers.filter { it.isEnabled && it.id in allowedIds }
                }
                else -> emptyList()
            }
            // Auto-discover tools once if a globally enabled server has never been synced yet
            val resolvedServers = candidateServers.map { srv ->
                if (srv.tools.isNotEmpty()) {
                    srv
                } else {
                    streamingState.value = streamingState.value.copy(
                        statusNote = "Syncing tools from ${srv.name}…",
                    )
                    mcpClient.discoverTools(srv, vaultKeys).fold(
                        onSuccess = { discovered ->
                            val updated = srv.copy(tools = discovered, lastSyncedAt = System.currentTimeMillis())
                            vaultRepository.upsertMcpServer(updated)
                            updated
                        },
                        onFailure = { srv },
                    )
                }
            }.filter { it.enabledTools().isNotEmpty() }

            val mcpToolLookup = LinkedHashMap<String, Pair<McpServerConfig, McpToolDef>>()
            val restMediaLookup = LinkedHashMap<String, RestMediaConnector>()
            val webhookLookup = LinkedHashMap<String, CustomWebhookTool>()
            val mcpWireTools = buildList {
                for (server in resolvedServers) {
                    for (tool in server.enabledTools()) {
                        val wireName = mcpClient.makeWireToolName(server.id, tool.name)
                        mcpToolLookup[wireName] = server to tool
                        add(wireName to tool)
                    }
                }
                // Dual-mode Async REST Media Connectors exposed as callable chat tools!
                if (toolsActive) {
                    val enabledConnectors = vaultRepository.getRestMediaConnectorsOnce()
                        .filter { it.isEnabled && it.exposeAsChatTool }
                    for (connector in enabledConnectors) {
                        val wireName = connector.wireToolName()
                        restMediaLookup[wireName] = connector
                        add(wireName to buildRestConnectorToolDef(connector))
                    }
                }
                // Native Autonomous Agent tools + Custom REST Webhooks
                if (activeAgent != null) {
                    for (webhook in enabledWebhooks) {
                        webhookLookup[webhook.wireToolName()] = webhook
                    }
                    addAll(
                        AgentToolEngine.buildWireToolsForAgent(
                            agent = activeAgent,
                            enabledWebhooks = enabledWebhooks,
                            hasGitHubPat = hasGitHubPat,
                        ),
                    )
                }
            }

            if (activeAgent != null) {
                val seedHistory = vaultRepository.getMessagesOnce(conversation.id)
                val initialGoal = seedHistory.lastOrNull { it.role == "user" }?.content.orEmpty()
                    .replace('\n', ' ')
                    .trim()
                    .take(120)
                agentRunState.value = AgentRunState(
                    runId = UUID.randomUUID().toString(),
                    agentId = activeAgent.id,
                    agentName = activeAgent.name,
                    goalSummary = initialGoal,
                    status = AgentRunStatus.PLANNING,
                    currentStep = 1,
                    maxSteps = effectiveMaxDepth,
                    planSteps = emptyList(),
                    activeActionLabel = "Analyzing goal & building plan…",
                    startedAtMs = System.currentTimeMillis(),
                )
            }

            val accumulatedTurnMedia = mutableListOf<InlineMediaAsset>()
            val seenMediaKeys = LinkedHashSet<String>()

            suspend fun collectAndArchiveMedia(
                assets: List<InlineMediaAsset>,
                promptHint: String,
                sourceLabel: String,
            ): List<InlineMediaAsset> {
                val cachedList = mutableListOf<InlineMediaAsset>()
                for (rawAsset in assets) {
                    val cached = inlineMediaManager.autoCacheAssetLocally(rawAsset)
                    cachedList.add(cached)
                    val key = cached.localFilePath.ifBlank { cached.url }
                    if (key.isNotBlank() && seenMediaKeys.add(key)) {
                        accumulatedTurnMedia.add(cached)
                        archiveInlineAssetAsCreation(
                            asset = cached,
                            prompt = promptHint,
                            sourceLabel = sourceLabel.ifBlank { cached.sourceToolName },
                            conversationId = conversation.id,
                        )
                    }
                }
                return cachedList
            }

            suspend fun awaitAgentPauseIfNeeded() {
                if (activeAgent == null || !isAgentPaused.value) return
                agentRunState.value = agentRunState.value.copy(
                    status = AgentRunStatus.PAUSED,
                    activeActionLabel = "Paused — tap Resume or add guidance",
                )
                streamingState.value = streamingState.value.copy(
                    statusNote = "Agent paused…",
                    activeToolName = "",
                )
                val gate = CompletableDeferred<String>()
                agentResumeDeferred = gate
                val steering = try {
                    gate.await()
                } finally {
                    if (agentResumeDeferred === gate) agentResumeDeferred = null
                }
                if (steering.isNotBlank()) {
                    vaultRepository.saveMessage(
                        ChatMessage(
                            id = UUID.randomUUID().toString(),
                            conversationId = conversation.id,
                            role = "user",
                            content = "[Agent Steering Note]\n$steering",
                            createdAt = System.currentTimeMillis(),
                        ),
                    )
                }
                agentRunState.value = agentRunState.value.copy(
                    status = AgentRunStatus.RUNNING,
                    activeActionLabel = "Resuming run…",
                    queuedSteeringNote = "",
                )
            }

            var runCompletedNormally = false

            try {
                var depth = 0
                while (depth <= effectiveMaxDepth) {
                    awaitAgentPauseIfNeeded()

                    if (activeAgent != null) {
                        val stepNum = (depth + 1).coerceAtMost(effectiveMaxDepth)
                        agentRunState.value = agentRunState.value.copy(
                            currentStep = stepNum,
                            status = if (depth == 0 && agentRunState.value.planSteps.isEmpty()) {
                                AgentRunStatus.PLANNING
                            } else {
                                AgentRunStatus.RUNNING
                            },
                            activeActionLabel = "Step $stepNum/$effectiveMaxDepth • Thinking…",
                        )
                    }

                    val rawHistory = vaultRepository.getMessagesOnce(conversation.id)
                    val history = if (replaceSwipeTargetMessage != null) {
                        rawHistory.filterNot { it.id == replaceSwipeTargetMessage.id }
                    } else {
                        rawHistory
                    }
                    val lastUserPrompt = history.lastOrNull { it.role == "user" }?.content.orEmpty()
                    val resolvedPersona = if (activePersona != null || extraLoreEntries.isNotEmpty()) {
                        personaCardEngine.buildResolvedPrompt(
                            persona = activePersona,
                            history = history,
                            userDisplayName = prefs.creatorProfile.displayName,
                            clockSnapshot = clockSnapshot,
                            use24HourClock = prefs.use24HourClock,
                            extraLorebookEntries = extraLoreEntries,
                        ).also {
                            lastMatchedLorebookCount.value = it.matchedLorebookCount
                        }
                    } else {
                        lastMatchedLorebookCount.value = 0
                        null
                    }
                    var pendingToolCalls: Pair<List<ToolCallPayload>, String>? = null
                    var finalResult: OpenRouterStreamEvent.Completed? = null

                    streamClient.streamChatCompletion(
                        apiKey = endpoint.apiKey,
                        conversation = conversation,
                        history = history,
                        modelSupportsTools = supportsTools,
                        modelSupportsImageOutput = supportsImageOutput,
                        clockSnapshot = clockSnapshot,
                        use24HourClock = prefs.use24HourClock,
                        projectInstructions = folderInstructions,
                        agentRuntimeSystemBlock = agentRuntimeSystemBlock,
                        skillsSystemBlock = skillsSystemBlock,
                        personaSystemBlock = resolvedPersona?.systemBlock.orEmpty(),
                        postHistoryInstructions = resolvedPersona?.postHistoryInstructions.orEmpty(),
                        mcpWireTools = mcpWireTools,
                        includeLocalWebFetchTool = true,
                        endpointOverride = endpoint,
                    ).collect { event ->
                        when (event) {
                            is OpenRouterStreamEvent.ContentDelta -> {
                                val prev = streamingState.value
                                val elapsed = if (prev.thinkingStartedAtMs > 0L && prev.thinkingElapsedMs == 0L) {
                                    (System.currentTimeMillis() - prev.thinkingStartedAtMs).coerceAtLeast(100L)
                                } else {
                                    prev.thinkingElapsedMs
                                }
                                streamingState.value = prev.copy(
                                    statusNote = "",
                                    activeToolName = "",
                                    content = prev.content + event.text,
                                    thinkingElapsedMs = elapsed,
                                )
                            }
                            is OpenRouterStreamEvent.ReasoningDelta -> {
                                val prev = streamingState.value
                                val started = if (prev.thinkingStartedAtMs == 0L) System.currentTimeMillis() else prev.thinkingStartedAtMs
                                streamingState.value = prev.copy(
                                    statusNote = "Reasoning…",
                                    reasoningText = prev.reasoningText + event.text,
                                    thinkingStartedAtMs = started,
                                    thinkingElapsedMs = (System.currentTimeMillis() - started).coerceAtLeast(100L),
                                )
                            }
                            is OpenRouterStreamEvent.ReasoningDetailsUpdated -> {
                                val prev = streamingState.value
                                val started = if (prev.thinkingStartedAtMs == 0L) System.currentTimeMillis() else prev.thinkingStartedAtMs
                                streamingState.value = prev.copy(
                                    reasoningDetailsJson = event.rawJsonArray,
                                    hasEncryptedSignature = prev.hasEncryptedSignature || event.hasEncryptedSignature,
                                    thinkingStartedAtMs = started,
                                )
                            }
                            is OpenRouterStreamEvent.CitationsUpdated -> {
                                streamingState.value = streamingState.value.copy(citations = event.citations)
                            }
                            is OpenRouterStreamEvent.ImagesReceived -> {
                                streamingState.value = streamingState.value.copy(statusNote = "Caching generated image…")
                                collectAndArchiveMedia(
                                    assets = event.assets,
                                    promptHint = lastUserPrompt,
                                    sourceLabel = "${endpoint.providerName} • ${conversation.modelId.substringAfterLast('/')}",
                                )
                            }
                            is OpenRouterStreamEvent.ToolCallsRequested -> {
                                pendingToolCalls = event.calls to event.rawToolCallsJson
                            }
                            is OpenRouterStreamEvent.UsageUpdated -> Unit
                            is OpenRouterStreamEvent.Completed -> {
                                finalResult = event
                            }
                        }
                    }

                    val completed = finalResult
                    val callsPair = pendingToolCalls
                    if (callsPair != null && depth < effectiveMaxDepth) {
                        val (calls, rawJson) = callsPair
                        val assistantToolMsg = ChatMessage(
                            id = UUID.randomUUID().toString(),
                            conversationId = conversation.id,
                            role = "assistant",
                            content = completed?.fullContent.orEmpty(),
                            reasoningContent = completed?.fullReasoning.orEmpty(),
                            reasoningDetailsJson = completed?.reasoningDetailsJson.orEmpty(),
                            thinkingDurationMs = streamingState.value.thinkingElapsedMs,
                            citations = completed?.citations.orEmpty(),
                            modelUsed = conversation.modelId,
                            toolCallsJson = rawJson,
                            createdAt = System.currentTimeMillis(),
                        )
                        vaultRepository.saveMessage(assistantToolMsg)

                        // Execute built-in Agent tools, Custom Webhooks, local web fetch, MCP, or Async REST Media Connectors
                        for (call in calls) {
                            awaitAgentPauseIfNeeded()

                            val mcpEntry = mcpToolLookup[call.name]
                            val restConnector = restMediaLookup[call.name]
                            val webhookEntry = webhookLookup[call.name]
                            val (serverName, serverId, displayToolName, sourceKind) = when {
                                mcpEntry != null -> Tuple4(mcpEntry.first.name, mcpEntry.first.id, mcpEntry.second.name, "mcp")
                                restConnector != null -> Tuple4(restConnector.name, restConnector.id, "generate_${restConnector.mediaKind.name.lowercase()}", "rest_media")
                                webhookEntry != null -> Tuple4(webhookEntry.name, webhookEntry.id, "${webhookEntry.normalizedMethod()} webhook", "webhook")
                                AgentToolEngine.isBuiltInAgentTool(call.name) -> Tuple4("Agent", activeAgent?.id.orEmpty(), call.name, "agent")
                                else -> Tuple4("Local", "", call.name, "local")
                            }
                            val toolLabel = if (serverId.isNotBlank() || sourceKind == "agent") {
                                "$serverName • $displayToolName"
                            } else {
                                displayToolName
                            }
                            streamingState.value = streamingState.value.copy(
                                statusNote = "Running $toolLabel…",
                                activeToolName = toolLabel,
                            )
                            if (activeAgent != null) {
                                agentRunState.value = agentRunState.value.copy(
                                    status = AgentRunStatus.RUNNING,
                                    activeActionLabel = "Step ${depth + 1}/$effectiveMaxDepth • $toolLabel",
                                )
                            }
                            val outcome = executeUnifiedToolCall(
                                call = call,
                                mcpToolLookup = mcpToolLookup,
                                restMediaLookup = restMediaLookup,
                                webhookLookup = webhookLookup,
                                vaultKeys = vaultKeys,
                                activeAgent = activeAgent,
                                githubPat = githubPat,
                            )
                            val cachedToolMedia = collectAndArchiveMedia(
                                assets = outcome.mediaAssets,
                                promptHint = extractPromptHintFromArgs(call.argumentsJson).ifBlank { lastUserPrompt },
                                sourceLabel = toolLabel,
                            )
                            val toolMsg = ChatMessage(
                                id = UUID.randomUUID().toString(),
                                conversationId = conversation.id,
                                role = "tool",
                                content = "[Tool: $toolLabel]\n${outcome.output}",
                                mediaAssets = cachedToolMedia,
                                toolCallId = call.id,
                                toolMeta = ToolExecutionMeta(
                                    toolName = displayToolName,
                                    serverName = serverName,
                                    serverId = serverId,
                                    sourceKind = sourceKind,
                                    argumentsJson = call.argumentsJson,
                                    durationMs = outcome.durationMs,
                                    isError = outcome.isError,
                                ),
                                createdAt = System.currentTimeMillis(),
                            )
                            vaultRepository.saveMessage(toolMsg)
                        }

                        streamingState.value = StreamingUiState(
                            isStreaming = true,
                            statusNote = if (activeAgent != null) {
                                "${activeAgent.name} synthesizing step ${depth + 1}…"
                            } else {
                                "Synthesizing tool results…"
                            },
                            activeToolName = "",
                            modelId = conversation.modelId,
                        )
                        depth++
                        continue
                    }

                    if (completed != null) {
                        val duration = streamingState.value.thinkingElapsedMs.takeIf { it > 0L }
                            ?: if (streamingState.value.thinkingStartedAtMs > 0L) {
                                (System.currentTimeMillis() - streamingState.value.thinkingStartedAtMs).coerceAtLeast(100L)
                            } else 0L

                        if (completed.generatedImages.isNotEmpty()) {
                            collectAndArchiveMedia(
                                assets = completed.generatedImages,
                                promptHint = lastUserPrompt,
                                sourceLabel = "${endpoint.providerName} • ${conversation.modelId.substringAfterLast('/')}",
                            )
                        }

                        val hitStepCapNotice = if (callsPair != null && depth >= effectiveMaxDepth && activeAgent != null) {
                            "\n\n*(Reached autonomous step cap of $effectiveMaxDepth steps — send a follow-up or raise step cap in Agent Studio to continue.)*"
                        } else {
                            ""
                        }

                        val finalContent = (completed.fullContent + hitStepCapNotice).ifBlank {
                            when {
                                accumulatedTurnMedia.isNotEmpty() -> "Generated ${accumulatedTurnMedia.size} media creation(s) and cached locally in Media Studio."
                                completed.fullReasoning.isNotBlank() || completed.reasoningDetailsJson.isNotBlank() ->
                                    "(Model returned reasoning without final text)"
                                else -> "(Empty response)"
                            }
                        }
                        collectAndArchiveMedia(
                            assets = InlineMediaManager.extractMediaUrlsFromText(finalContent),
                            promptHint = lastUserPrompt,
                            sourceLabel = "${endpoint.providerName} • ${conversation.modelId.substringAfterLast('/')}",
                        )
                        val finalMedia = accumulatedTurnMedia.toList()

                        val newSwipe = MessageSwipe(
                            content = finalContent,
                            reasoningContent = completed.fullReasoning,
                            reasoningDetailsJson = completed.reasoningDetailsJson,
                            thinkingDurationMs = duration,
                            citations = completed.citations,
                            modelUsed = conversation.modelId,
                            promptTokens = completed.promptTokens,
                            completionTokens = completed.completionTokens,
                            createdAt = System.currentTimeMillis(),
                        )

                        val savedAssistant = if (replaceSwipeTargetMessage != null) {
                            val existingSwipes = replaceSwipeTargetMessage.swipes.ifEmpty {
                                listOf(
                                    MessageSwipe(
                                        content = replaceSwipeTargetMessage.content,
                                        reasoningContent = replaceSwipeTargetMessage.reasoningContent,
                                        reasoningDetailsJson = replaceSwipeTargetMessage.reasoningDetailsJson,
                                        thinkingDurationMs = replaceSwipeTargetMessage.thinkingDurationMs,
                                        citations = replaceSwipeTargetMessage.citations,
                                        modelUsed = replaceSwipeTargetMessage.modelUsed,
                                        promptTokens = replaceSwipeTargetMessage.promptTokens,
                                        completionTokens = replaceSwipeTargetMessage.completionTokens,
                                        createdAt = replaceSwipeTargetMessage.createdAt,
                                    ),
                                )
                            }
                            val nextSwipes = existingSwipes + newSwipe
                            replaceSwipeTargetMessage.copy(
                                content = newSwipe.content,
                                reasoningContent = newSwipe.reasoningContent,
                                reasoningDetailsJson = newSwipe.reasoningDetailsJson,
                                thinkingDurationMs = newSwipe.thinkingDurationMs,
                                citations = newSwipe.citations,
                                mediaAssets = finalMedia,
                                modelUsed = newSwipe.modelUsed,
                                promptTokens = newSwipe.promptTokens,
                                completionTokens = newSwipe.completionTokens,
                                swipes = nextSwipes,
                                activeSwipeIndex = nextSwipes.lastIndex,
                            )
                        } else {
                            ChatMessage(
                                id = UUID.randomUUID().toString(),
                                conversationId = conversation.id,
                                role = "assistant",
                                content = newSwipe.content,
                                reasoningContent = newSwipe.reasoningContent,
                                reasoningDetailsJson = newSwipe.reasoningDetailsJson,
                                thinkingDurationMs = newSwipe.thinkingDurationMs,
                                citations = newSwipe.citations,
                                mediaAssets = finalMedia,
                                modelUsed = newSwipe.modelUsed,
                                promptTokens = newSwipe.promptTokens,
                                completionTokens = newSwipe.completionTokens,
                                swipes = listOf(newSwipe),
                                activeSwipeIndex = 0,
                                createdAt = System.currentTimeMillis(),
                            )
                        }
                        vaultRepository.saveMessage(savedAssistant)
                        openRouterAlert.value = null
                        runCompletedNormally = true
                        if (endpoint.isOpenRouter) {
                            viewModelScope.launch { refreshCreditBalance(silent = true) }
                        }
                        if (autoSpeakNextResponse) {
                            autoSpeakNextResponse = false
                            voiceEngineManager.speakText(savedAssistant.id, savedAssistant.content)
                        }
                    }
                    break
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                if (activeAgent != null && agentRunState.value.isActiveRun) {
                    agentRunState.value = agentRunState.value.copy(
                        status = AgentRunStatus.STOPPED,
                        activeActionLabel = "Run stopped",
                    )
                }
                throw e
            } catch (e: OpenRouterApiException) {
                autoSpeakNextResponse = false
                if (activeAgent != null) {
                    agentRunState.value = agentRunState.value.copy(
                        status = AgentRunStatus.FAILED,
                        lastError = e.alert?.headline ?: e.message.orEmpty(),
                        activeActionLabel = "Failed",
                    )
                }
                if (e.alert != null) {
                    openRouterAlert.value = e.alert
                    showSnackbar(e.alert.headline)
                } else {
                    showSnackbar(e.message)
                }
            } catch (e: Exception) {
                autoSpeakNextResponse = false
                if (activeAgent != null) {
                    agentRunState.value = agentRunState.value.copy(
                        status = AgentRunStatus.FAILED,
                        lastError = e.message ?: "Request failed",
                        activeActionLabel = "Failed",
                    )
                }
                showSnackbar(e.message ?: "Request failed")
            } finally {
                if (activeAgent != null && runCompletedNormally) {
                    val finalizedSteps = agentRunState.value.planSteps.map { step ->
                        if (step.status == AgentPlanStepStatus.IN_PROGRESS) {
                            step.copy(status = AgentPlanStepStatus.DONE)
                        } else {
                            step
                        }
                    }
                    agentRunState.value = agentRunState.value.copy(
                        status = AgentRunStatus.COMPLETED,
                        planSteps = finalizedSteps,
                        activeActionLabel = "Completed in ${agentRunState.value.currentStep} step(s)",
                    )
                }
                pendingMcpDecision?.complete(null)
                pendingMcpDecision = null
                pendingMcpConfirmation.value = null
                pendingAgentDecision?.complete(AgentApprovalDecision.Deny("Run finished"))
                pendingAgentDecision = null
                pendingAgentApproval.value = null
                isAgentPaused.value = false
                agentResumeDeferred?.complete("")
                agentResumeDeferred = null
                activeMcpCallJob = null
                activeMcpExecution.value = null
                streamingState.value = StreamingUiState()
            }
        }
    }

    private fun buildRestConnectorToolDef(connector: RestMediaConnector): McpToolDef {
        val kindDesc = when (connector.mediaKind) {
            RestMediaKind.IMAGE -> "images"
            RestMediaKind.VIDEO -> "videos"
            RestMediaKind.BOTH -> "images or videos"
        }
        val schema = """{
  "type": "object",
  "properties": {
    "prompt": { "type": "string", "description": "Detailed visual prompt to generate." },
    "negative_prompt": { "type": "string", "description": "Optional elements to avoid." },
    "model": { "type": "string", "description": "Optional model or checkpoint ID override." },
    "width": { "type": "integer", "description": "Output width in pixels (default 1024)." },
    "height": { "type": "integer", "description": "Output height in pixels (default 1024)." },
    "image_url": { "type": "string", "description": "Optional reference/input image URL for img2img or img2vid." },
    "duration": { "type": "integer", "description": "Optional video duration in seconds (default 5)." }
  },
  "required": ["prompt"]
}"""
        return McpToolDef(
            name = connector.wireToolName(),
            description = "Generate $kindDesc using user-configured media connector '${connector.name}'. Automatically polls async jobs and caches outputs locally.",
            inputSchemaJson = schema,
        )
    }

    private fun extractPromptHintFromArgs(argumentsJson: String): String {
        return runCatching {
            val obj = JSONObject(argumentsJson)
            obj.optString("prompt").ifBlank { obj.optString("text") }.ifBlank { obj.optString("input") }.trim()
        }.getOrDefault("")
    }

    private suspend fun requestAgentApprovalIfNeeded(
        toolName: String,
        riskLevel: AgentToolRiskLevel,
        policy: AgentApprovalPolicy,
        specBuilder: () -> AgentApprovalPreviewSpec,
    ): String? {
        val spec = specBuilder()
        val needsApproval = AgentToolEngine.requiresUserApproval(
            toolName = toolName,
            riskLevel = riskLevel,
            policy = policy,
            sessionApprovedKeys = runApprovedAgentKeys,
            sessionApprovalKey = spec.sessionApprovalKey,
        )
        if (!needsApproval) return null

        val previousStatus = agentRunState.value.status
        agentRunState.value = agentRunState.value.copy(
            status = AgentRunStatus.AWAITING_APPROVAL,
            activeActionLabel = "Awaiting approval: ${spec.displayTitle}",
        )
        streamingState.value = streamingState.value.copy(
            statusNote = "Awaiting approval: ${spec.displayTitle}…",
            activeToolName = spec.sourceLabel,
        )

        val deferred = CompletableDeferred<AgentApprovalDecision>()
        pendingAgentDecision = deferred
        pendingAgentApproval.value = PendingAgentApproval(
            toolName = toolName,
            displayTitle = spec.displayTitle,
            sourceLabel = spec.sourceLabel,
            riskLevel = spec.riskLevel,
            summary = spec.summary,
            targetDetail = spec.targetDetail,
            payloadPreview = spec.payloadPreview,
            sessionApprovalKey = spec.sessionApprovalKey,
            onApproveOnce = {
                pendingAgentDecision?.complete(AgentApprovalDecision.ApproveOnce)
            },
            onApproveForRun = {
                pendingAgentDecision?.complete(AgentApprovalDecision.ApproveForRun)
            },
            onDeny = { reason ->
                pendingAgentDecision?.complete(AgentApprovalDecision.Deny(reason.trim()))
            },
        )

        val decision = try {
            deferred.await()
        } finally {
            if (pendingAgentDecision === deferred) pendingAgentDecision = null
            pendingAgentApproval.value = null
            if (agentRunState.value.status == AgentRunStatus.AWAITING_APPROVAL) {
                agentRunState.value = agentRunState.value.copy(
                    status = if (previousStatus == AgentRunStatus.PLANNING) AgentRunStatus.RUNNING else previousStatus,
                )
            }
        }

        return when (decision) {
            AgentApprovalDecision.ApproveOnce -> null
            AgentApprovalDecision.ApproveForRun -> {
                runApprovedAgentKeys.add(spec.sessionApprovalKey)
                null
            }
            is AgentApprovalDecision.Deny -> {
                val why = decision.reason.ifBlank { "No reason given." }
                "User denied action '${spec.displayTitle}': $why. Adjust your plan or ask the user how to proceed."
            }
        }
    }

    private suspend fun executeUnifiedToolCall(
        call: ToolCallPayload,
        mcpToolLookup: Map<String, Pair<McpServerConfig, McpToolDef>>,
        restMediaLookup: Map<String, RestMediaConnector>,
        webhookLookup: Map<String, CustomWebhookTool>,
        vaultKeys: List<VaultApiKey>,
        activeAgent: AgentProfile?,
        githubPat: String,
    ): ToolCallOutcome {
        val policy = activeAgent?.approvalPolicy ?: AgentApprovalPolicy.AUTO_READ_CONFIRM_WRITE
        val skipRemoteConfirm = policy == AgentApprovalPolicy.AUTO_WITH_CAP

        val mcpTarget = mcpToolLookup[call.name]
        if (mcpTarget != null) {
            if (policy == AgentApprovalPolicy.CONFIRM_ALL) {
                val denied = requestAgentApprovalIfNeeded(
                    toolName = call.name,
                    riskLevel = AgentToolRiskLevel.SPEND,
                    policy = policy,
                ) {
                    AgentApprovalPreviewSpec(
                        displayTitle = "Run MCP Tool: ${mcpTarget.second.name}",
                        sourceLabel = "MCP • ${mcpTarget.first.name}",
                        riskLevel = AgentToolRiskLevel.SPEND,
                        summary = mcpTarget.second.description.ifBlank { "Execute remote MCP tool." },
                        targetDetail = "${mcpTarget.first.name} :: ${mcpTarget.second.name}",
                        payloadPreview = call.argumentsJson.take(900),
                        sessionApprovalKey = "mcp:${mcpTarget.first.id}:${mcpTarget.second.name}",
                    )
                }
                if (denied != null) {
                    return ToolCallOutcome(denied, emptyList(), isError = true, durationMs = 1L)
                }
            }
            return executeMcpServerTool(
                callId = call.id,
                server = mcpTarget.first,
                tool = mcpTarget.second,
                argumentsJson = call.argumentsJson,
                vaultKeys = vaultKeys,
                skipConfirmation = skipRemoteConfirm || policy == AgentApprovalPolicy.CONFIRM_ALL,
            )
        }
        val restConnector = restMediaLookup[call.name]
        if (restConnector != null) {
            return executeRestMediaConnectorTool(
                callId = call.id,
                connector = restConnector,
                argumentsJson = call.argumentsJson,
                vaultKeys = vaultKeys,
                skipConfirmation = skipRemoteConfirm,
            )
        }
        val webhook = webhookLookup[call.name]
        if (webhook != null) {
            return executeCustomWebhookTool(
                webhook = webhook,
                argumentsJson = call.argumentsJson,
                vaultKeys = vaultKeys,
                policy = policy,
            )
        }
        if (AgentToolEngine.isBuiltInAgentTool(call.name)) {
            return executeBuiltInAgentTool(
                call = call,
                activeAgent = activeAgent,
                githubPat = githubPat,
                policy = policy,
            )
        }
        val started = System.currentTimeMillis()
        return when (call.name) {
            "fetch_webpage" -> {
                if (policy == AgentApprovalPolicy.CONFIRM_ALL) {
                    val urlPreview = runCatching { JSONObject(call.argumentsJson).optString("url") }.getOrDefault("")
                    val denied = requestAgentApprovalIfNeeded(
                        toolName = call.name,
                        riskLevel = AgentToolRiskLevel.READ,
                        policy = policy,
                    ) {
                        AgentApprovalPreviewSpec(
                            displayTitle = "Fetch Live Webpage",
                            sourceLabel = "Live Web Fetch",
                            riskLevel = AgentToolRiskLevel.READ,
                            summary = "Fetch readable text from a public webpage.",
                            targetDetail = urlPreview,
                            payloadPreview = "",
                            sessionApprovalKey = "fetch_webpage",
                        )
                    }
                    if (denied != null) {
                        return ToolCallOutcome(denied, emptyList(), isError = true, durationMs = 1L)
                    }
                }
                val url = runCatching { JSONObject(call.argumentsJson).optString("url") }.getOrDefault("")
                if (url.isBlank()) {
                    ToolCallOutcome("Error: Missing url parameter.", emptyList(), isError = true, durationMs = 1L)
                } else {
                    liveWebFetcher.fetchPage(url).fold(
                        onSuccess = { page ->
                            ToolCallOutcome(
                                output = "Title: ${page.title}\nURL: ${page.url}\n\n${page.readableText}",
                                mediaAssets = emptyList(),
                                isError = false,
                                durationMs = (System.currentTimeMillis() - started).coerceAtLeast(1L),
                            )
                        },
                        onFailure = { err ->
                            ToolCallOutcome(
                                output = "Error fetching webpage: ${err.message ?: "Unable to connect"}",
                                mediaAssets = emptyList(),
                                isError = true,
                                durationMs = (System.currentTimeMillis() - started).coerceAtLeast(1L),
                            )
                        },
                    )
                }
            }
            else -> ToolCallOutcome(
                output = "Tool '${call.name}' is not registered locally.",
                mediaAssets = emptyList(),
                isError = true,
                durationMs = 1L,
            )
        }
    }

    private suspend fun executeCustomWebhookTool(
        webhook: CustomWebhookTool,
        argumentsJson: String,
        vaultKeys: List<VaultApiKey>,
        policy: AgentApprovalPolicy,
    ): ToolCallOutcome {
        val risk = webhook.effectiveRiskLevel()
        val denied = requestAgentApprovalIfNeeded(
            toolName = webhook.wireToolName(),
            riskLevel = risk,
            policy = policy,
        ) {
            AgentToolEngine.buildWebhookApprovalSpec(
                webhook = webhook,
                argumentsJson = argumentsJson,
                vaultKeys = vaultKeys,
                webhookClient = customWebhookClient,
            )
        }
        if (denied != null) {
            return ToolCallOutcome(denied, emptyList(), isError = true, durationMs = 1L)
        }

        val args = AgentToolEngine.parseArgsToStringMap(argumentsJson)
        val res = customWebhookClient.execute(webhook = webhook, args = args, vaultKeys = vaultKeys)
        val output = if (res.isSuccess) {
            buildString {
                append("HTTP ").append(res.statusCode).append(" OK (").append(res.durationMs).append("ms)\n")
                append("URL: ").append(res.renderedUrl).append("\n\n")
                append(res.bodyPreview.ifBlank { "(Empty response body)" })
            }
        } else {
            buildString {
                append("Webhook failed: ").append(res.errorMessage.ifBlank { "HTTP ${res.statusCode}" }).append('\n')
                append("URL: ").append(res.renderedUrl)
                if (res.bodyPreview.isNotBlank()) {
                    append("\n\nResponse:\n").append(res.bodyPreview.take(4000))
                }
            }
        }
        return ToolCallOutcome(
            output = output,
            mediaAssets = emptyList(),
            isError = !res.isSuccess,
            durationMs = res.durationMs,
        )
    }

    private suspend fun executeBuiltInAgentTool(
        call: ToolCallPayload,
        activeAgent: AgentProfile?,
        githubPat: String,
        policy: AgentApprovalPolicy,
    ): ToolCallOutcome {
        val started = System.currentTimeMillis()
        val argsObj = runCatching { JSONObject(call.argumentsJson) }.getOrElse { JSONObject() }

        return when (call.name) {
            AgentToolEngine.TOOL_SET_PLAN -> {
                val (goal, steps) = AgentToolEngine.parseSetPlanArgs(call.argumentsJson)
                agentRunState.value = agentRunState.value.copy(
                    goalSummary = goal.ifBlank { agentRunState.value.goalSummary },
                    planSteps = steps,
                    status = AgentRunStatus.RUNNING,
                    activeActionLabel = steps.firstOrNull()?.title?.let { "Step 1: $it" } ?: "Executing plan…",
                )
                val summary = if (steps.isEmpty()) {
                    "No valid steps provided."
                } else {
                    "Published ${steps.size}-step plan:\n" + steps.mapIndexed { i, s -> "${i + 1}. ${s.title}" }.joinToString("\n")
                }
                ToolCallOutcome(summary, emptyList(), isError = steps.isEmpty(), durationMs = 1L)
            }

            AgentToolEngine.TOOL_UPDATE_STEP -> {
                val (updated, msg) = AgentToolEngine.applyUpdateStepArgs(
                    existingSteps = agentRunState.value.planSteps,
                    argumentsJson = call.argumentsJson,
                )
                val activeStep = updated.firstOrNull { it.status == AgentPlanStepStatus.IN_PROGRESS }
                agentRunState.value = agentRunState.value.copy(
                    planSteps = updated,
                    activeActionLabel = activeStep?.title ?: agentRunState.value.activeActionLabel,
                )
                ToolCallOutcome(msg, emptyList(), isError = false, durationMs = 1L)
            }

            AgentToolEngine.TOOL_MEMORY_RECALL -> {
                val query = argsObj.optString("query", "").trim()
                val limit = argsObj.optInt("limit", 10).coerceIn(1, 30)
                if (policy == AgentApprovalPolicy.CONFIRM_ALL) {
                    val denied = requestAgentApprovalIfNeeded(call.name, AgentToolRiskLevel.READ, policy) {
                        AgentApprovalPreviewSpec(
                            displayTitle = "Recall Agent Memory",
                            sourceLabel = "Agent Memory Vault",
                            riskLevel = AgentToolRiskLevel.READ,
                            summary = "Search encrypted long-term memories.",
                            targetDetail = "Query: ${query.ifBlank { "(recent)" }}",
                            payloadPreview = "",
                            sessionApprovalKey = "memory_recall",
                        )
                    }
                    if (denied != null) return ToolCallOutcome(denied, emptyList(), isError = true, durationMs = 1L)
                }
                val memories = vaultRepository.recallMemoriesForAgent(
                    agentId = activeAgent?.id,
                    scope = activeAgent?.memoryScope ?: AgentMemoryScope.GLOBAL_AND_AGENT,
                    query = query,
                    limit = limit,
                )
                val text = if (memories.isEmpty()) {
                    "No matching memories found in the encrypted Memory Vault."
                } else {
                    buildString {
                        append("Found ${memories.size} memory entry(ies):\n")
                        memories.forEach { m ->
                            val scope = if (m.agentId == null) "global" else "agent"
                            append("- [${m.category.label} | $scope] ${m.key}: ${m.content}\n")
                        }
                    }.trim()
                }
                ToolCallOutcome(text, emptyList(), isError = false, durationMs = (System.currentTimeMillis() - started).coerceAtLeast(1L))
            }

            AgentToolEngine.TOOL_MEMORY_SAVE -> {
                val key = argsObj.optString("key", "").trim()
                val content = argsObj.optString("content", "").trim()
                if (key.isBlank() || content.isBlank()) {
                    return ToolCallOutcome("Error: Both 'key' and 'content' are required for memory_save.", emptyList(), isError = true, durationMs = 1L)
                }
                val category = AgentToolEngine.parseMemoryCategory(argsObj.optString("category", "fact"))
                val rawScope = argsObj.optString("scope", "").trim().lowercase()
                val targetAgentId = when {
                    rawScope == "global" -> null
                    rawScope == "agent" -> activeAgent?.id
                    activeAgent?.memoryScope == AgentMemoryScope.AGENT_ONLY -> activeAgent.id
                    else -> null
                }
                val existing = vaultRepository.getAgentMemoriesOnce().firstOrNull {
                    it.key.equals(key, ignoreCase = true) && it.agentId == targetAgentId
                }
                val entry = AgentMemoryEntry(
                    id = existing?.id ?: UUID.randomUUID().toString(),
                    agentId = targetAgentId,
                    category = category,
                    key = key.take(120),
                    content = content.take(4000),
                    createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis(),
                )
                vaultRepository.upsertAgentMemory(entry)
                val scopeLabel = if (targetAgentId == null) "global" else "agent-only"
                ToolCallOutcome(
                    output = "Saved encrypted $scopeLabel memory '${entry.key}' [${entry.category.label}].",
                    mediaAssets = emptyList(),
                    isError = false,
                    durationMs = (System.currentTimeMillis() - started).coerceAtLeast(1L),
                )
            }

            AgentToolEngine.TOOL_MEMORY_DELETE -> {
                val key = argsObj.optString("key", "").trim()
                if (key.isBlank()) {
                    return ToolCallOutcome("Error: 'key' is required for memory_delete.", emptyList(), isError = true, durationMs = 1L)
                }
                val denied = requestAgentApprovalIfNeeded(
                    toolName = call.name,
                    riskLevel = AgentToolRiskLevel.WRITE,
                    policy = policy,
                ) {
                    AgentToolEngine.buildMemoryDeleteApprovalSpec(call.argumentsJson)
                }
                if (denied != null) return ToolCallOutcome(denied, emptyList(), isError = true, durationMs = 1L)

                val deleted = vaultRepository.deleteAgentMemoryByKey(key, activeAgent?.id)
                val msg = if (deleted) {
                    "Deleted memory entry matching '$key'."
                } else {
                    "No memory entry found with key '$key'."
                }
                ToolCallOutcome(msg, emptyList(), isError = !deleted, durationMs = (System.currentTimeMillis() - started).coerceAtLeast(1L))
            }

            AgentToolEngine.TOOL_VAULT_SEARCH -> {
                val query = argsObj.optString("query", "").trim()
                if (query.isBlank()) {
                    return ToolCallOutcome("Error: 'query' is required for vault_search_chats.", emptyList(), isError = true, durationMs = 1L)
                }
                val matchingIds = vaultRepository.searchConversations(query)
                if (matchingIds.isEmpty()) {
                    return ToolCallOutcome("No past conversations matched '$query'.", emptyList(), isError = false, durationMs = (System.currentTimeMillis() - started).coerceAtLeast(1L))
                }
                val allConvs = vaultRepository.observeConversations().first()
                val matches = allConvs.filter { it.id in matchingIds }.take(6)
                val formatted = buildString {
                    append("Matched ${matches.size} encrypted conversation(s) for \"$query\":\n")
                    for (conv in matches) {
                        append("\n• Chat: ${conv.title} (${conv.messageCount} msgs)\n")
                        val snippets = vaultRepository.getMessagesOnce(conv.id)
                            .filter { it.content.contains(query, ignoreCase = true) }
                            .take(2)
                        for (m in snippets) {
                            append("  [${m.role}]: ${m.content.replace('\n', ' ').take(220)}\n")
                        }
                    }
                }.trim()
                ToolCallOutcome(formatted, emptyList(), isError = false, durationMs = (System.currentTimeMillis() - started).coerceAtLeast(1L))
            }

            AgentToolEngine.TOOL_GH_LIST_REPOS -> {
                if (githubPat.isBlank()) {
                    return ToolCallOutcome("GitHub PAT is not configured. Ask the user to add their GitHub Personal Access Token in Settings.", emptyList(), isError = true, durationMs = 1L)
                }
                val filter = argsObj.optString("filter", "").trim()
                gitHubRepository.listRepositories(githubPat).fold(
                    onSuccess = { repos ->
                        val filtered = if (filter.isBlank()) repos else repos.filter {
                            it.fullName.contains(filter, ignoreCase = true) ||
                                it.description.contains(filter, ignoreCase = true)
                        }
                        val out = if (filtered.isEmpty()) {
                            "No GitHub repositories matched filter '$filter'."
                        } else {
                            filtered.take(30).joinToString("\n") { r ->
                                val vis = if (r.isPrivate) "private" else "public"
                                "- ${r.fullName} ($vis, default: ${r.defaultBranch})${if (r.description.isNotBlank()) " — ${r.description.take(100)}" else ""}"
                            }
                        }
                        ToolCallOutcome(out, emptyList(), isError = false, durationMs = (System.currentTimeMillis() - started).coerceAtLeast(1L))
                    },
                    onFailure = { err ->
                        ToolCallOutcome("GitHub error: ${err.message}", emptyList(), isError = true, durationMs = (System.currentTimeMillis() - started).coerceAtLeast(1L))
                    },
                )
            }

            AgentToolEngine.TOOL_GH_LIST_BRANCHES -> {
                if (githubPat.isBlank()) {
                    return ToolCallOutcome("GitHub PAT is not configured in Settings.", emptyList(), isError = true, durationMs = 1L)
                }
                val owner = argsObj.optString("owner").trim()
                val repo = argsObj.optString("repo").trim()
                gitHubRepository.listBranches(githubPat, owner, repo).fold(
                    onSuccess = { branches ->
                        val out = branches.joinToString("\n") { b ->
                            "- ${b.name}${if (b.isProtected) " (protected)" else ""}"
                        }.ifBlank { "No branches found." }
                        ToolCallOutcome(out, emptyList(), isError = false, durationMs = (System.currentTimeMillis() - started).coerceAtLeast(1L))
                    },
                    onFailure = { err ->
                        ToolCallOutcome("GitHub error: ${err.message}", emptyList(), isError = true, durationMs = (System.currentTimeMillis() - started).coerceAtLeast(1L))
                    },
                )
            }

            AgentToolEngine.TOOL_GH_LIST_FILES -> {
                if (githubPat.isBlank()) {
                    return ToolCallOutcome("GitHub PAT is not configured in Settings.", emptyList(), isError = true, durationMs = 1L)
                }
                val owner = argsObj.optString("owner").trim()
                val repo = argsObj.optString("repo").trim()
                val path = argsObj.optString("path", "").trim()
                val branch = argsObj.optString("branch", "").trim()
                gitHubRepository.listContents(githubPat, owner, repo, path, branch).fold(
                    onSuccess = { entries ->
                        val out = entries.joinToString("\n") { e ->
                            val kind = if (e.isDirectory) "[DIR]" else "[FILE ${e.sizeBytes}B]"
                            "- $kind ${e.path}"
                        }.ifBlank { "Directory is empty." }
                        ToolCallOutcome(out, emptyList(), isError = false, durationMs = (System.currentTimeMillis() - started).coerceAtLeast(1L))
                    },
                    onFailure = { err ->
                        ToolCallOutcome("GitHub error: ${err.message}", emptyList(), isError = true, durationMs = (System.currentTimeMillis() - started).coerceAtLeast(1L))
                    },
                )
            }

            AgentToolEngine.TOOL_GH_READ_FILE -> {
                if (githubPat.isBlank()) {
                    return ToolCallOutcome("GitHub PAT is not configured in Settings.", emptyList(), isError = true, durationMs = 1L)
                }
                val owner = argsObj.optString("owner").trim()
                val repo = argsObj.optString("repo").trim()
                val path = argsObj.optString("path").trim()
                val branch = argsObj.optString("branch", "").trim()
                gitHubRepository.fetchFileContent(githubPat, owner, repo, path, branch).fold(
                    onSuccess = { file ->
                        val body = if (file.contentText.length > 36_000) {
                            file.contentText.take(36_000) + "\n…[truncated ${file.contentText.length - 36_000} chars]"
                        } else {
                            file.contentText
                        }
                        ToolCallOutcome(
                            output = "File: $owner/$repo/${file.path} (sha: ${file.sha.take(10)}, ${file.sizeBytes} bytes)\n\n$body",
                            mediaAssets = emptyList(),
                            isError = false,
                            durationMs = (System.currentTimeMillis() - started).coerceAtLeast(1L),
                        )
                    },
                    onFailure = { err ->
                        ToolCallOutcome("GitHub error: ${err.message}", emptyList(), isError = true, durationMs = (System.currentTimeMillis() - started).coerceAtLeast(1L))
                    },
                )
            }

            AgentToolEngine.TOOL_GH_COMMIT_FILE -> {
                if (githubPat.isBlank()) {
                    return ToolCallOutcome("GitHub PAT is not configured in Settings.", emptyList(), isError = true, durationMs = 1L)
                }
                val owner = argsObj.optString("owner").trim()
                val repo = argsObj.optString("repo").trim()
                val branch = argsObj.optString("branch", "main").trim().ifBlank { "main" }
                val path = argsObj.optString("path").trim()
                val commitMsg = argsObj.optString("commit_message").trim()
                val content = argsObj.optString("content")

                val denied = requestAgentApprovalIfNeeded(
                    toolName = call.name,
                    riskLevel = AgentToolRiskLevel.WRITE,
                    policy = policy,
                ) {
                    AgentToolEngine.buildGitHubCommitApprovalSpec(call.argumentsJson)
                }
                if (denied != null) {
                    return ToolCallOutcome(denied, emptyList(), isError = true, durationMs = 1L)
                }

                val previewRes = gitHubRepository.prepareCommitPreview(
                    pat = githubPat,
                    owner = owner,
                    repo = repo,
                    branch = branch,
                    rawPath = path,
                    content = content,
                    commitMessage = commitMsg,
                )
                val preview = previewRes.getOrElse { err ->
                    return ToolCallOutcome("GitHub commit preflight failed: ${err.message}", emptyList(), isError = true, durationMs = (System.currentTimeMillis() - started).coerceAtLeast(1L))
                }
                gitHubRepository.commitFile(githubPat, preview).fold(
                    onSuccess = { committed ->
                        val verb = if (committed.isUpdate) "Updated" else "Created"
                        ToolCallOutcome(
                            output = "$verb ${committed.path} on branch '${committed.branch}' (commit ${committed.commitSha}).\nURL: ${committed.htmlUrl}",
                            mediaAssets = emptyList(),
                            isError = false,
                            durationMs = (System.currentTimeMillis() - started).coerceAtLeast(1L),
                        )
                    },
                    onFailure = { err ->
                        ToolCallOutcome("GitHub commit failed: ${err.message}", emptyList(), isError = true, durationMs = (System.currentTimeMillis() - started).coerceAtLeast(1L))
                    },
                )
            }

            else -> ToolCallOutcome("Unknown built-in agent tool: ${call.name}", emptyList(), isError = true, durationMs = 1L)
        }
    }

    private suspend fun executeMcpServerTool(
        callId: String,
        server: McpServerConfig,
        tool: McpToolDef,
        argumentsJson: String,
        vaultKeys: List<VaultApiKey>,
        skipConfirmation: Boolean,
    ): ToolCallOutcome {
        val sessionKey = "mcp::${server.id}::${tool.name}"
        val alreadyTrusted = skipConfirmation ||
            tool.name in server.alwaysAllowedToolNames ||
            sessionKey in sessionApprovedTools

        if (!alreadyTrusted) {
            val confirmation = mcpClient.evaluateToolCostGate(
                callId = callId,
                server = server,
                tool = tool,
                argumentsJson = argumentsJson,
            )
            if (confirmation != null) {
                streamingState.value = streamingState.value.copy(
                    statusNote = "Awaiting confirmation for ${tool.name}…",
                    activeToolName = "${server.name} • ${tool.name}",
                )
                val decision = CompletableDeferred<McpTrustScope?>()
                pendingMcpDecision = decision
                pendingMcpConfirmation.value = confirmation
                val chosenScope = try {
                    decision.await()
                } finally {
                    if (pendingMcpDecision === decision) pendingMcpDecision = null
                    pendingMcpConfirmation.value = null
                }
                if (chosenScope == null) {
                    return ToolCallOutcome(
                        output = "Tool execution cancelled by user before running (${server.name} • ${tool.name}).",
                        mediaAssets = emptyList(),
                        isError = true,
                        durationMs = 1L,
                    )
                }
                when (chosenScope) {
                    McpTrustScope.ONCE -> Unit
                    McpTrustScope.SESSION -> sessionApprovedTools.add(sessionKey)
                    McpTrustScope.ALWAYS -> {
                        sessionApprovedTools.add(sessionKey)
                        val latest = vaultRepository.getMcpServersOnce().firstOrNull { it.id == server.id } ?: server
                        vaultRepository.upsertMcpServer(
                            latest.copy(alwaysAllowedToolNames = latest.alwaysAllowedToolNames + tool.name),
                        )
                    }
                }
            }
        }

        val startedAt = System.currentTimeMillis()
        activeMcpExecution.value = ActiveMcpToolExecution(
            callId = callId,
            serverName = server.name,
            toolName = tool.name,
            startedAtMillis = startedAt,
            statusText = "Running ${tool.name} on ${server.name}…",
        )
        streamingState.value = streamingState.value.copy(
            statusNote = "Running ${server.name} • ${tool.name}…",
            activeToolName = "${server.name} • ${tool.name}",
        )
        return try {
            coroutineScope {
                val deferred = async {
                    mcpClient.callTool(
                        server = server,
                        toolName = tool.name,
                        argumentsJson = argumentsJson,
                        vaultKeys = vaultKeys,
                        onStatusUpdate = { status ->
                            activeMcpExecution.value = activeMcpExecution.value?.copy(statusText = status)
                            streamingState.value = streamingState.value.copy(statusNote = status)
                        },
                    )
                }
                activeMcpCallJob = deferred
                val result = deferred.await()
                val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
                result.fold(
                    onSuccess = { res ->
                        ToolCallOutcome(
                            output = res.textOutput,
                            mediaAssets = res.mediaAssets,
                            isError = res.isError,
                            durationMs = elapsed,
                        )
                    },
                    onFailure = { err ->
                        ToolCallOutcome(
                            output = "MCP tool error: ${err.message ?: "Unable to reach server"}",
                            mediaAssets = emptyList(),
                            isError = true,
                            durationMs = elapsed,
                        )
                    },
                )
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
            if (activeStreamJob?.isActive == true) {
                ToolCallOutcome(
                    output = "Tool execution cancelled by user while running (${server.name} • ${tool.name}).",
                    mediaAssets = emptyList(),
                    isError = true,
                    durationMs = elapsed,
                )
            } else {
                throw e
            }
        } finally {
            activeMcpCallJob = null
            activeMcpExecution.value = null
        }
    }

    private suspend fun executeRestMediaConnectorTool(
        callId: String,
        connector: RestMediaConnector,
        argumentsJson: String,
        vaultKeys: List<VaultApiKey>,
        skipConfirmation: Boolean,
    ): ToolCallOutcome {
        val sessionKey = "rest::${connector.id}"
        val alreadyTrusted = skipConfirmation || connector.alwaysAllowInChat || sessionKey in sessionApprovedTools
        if (!alreadyTrusted) {
            val summary = runCatching {
                val obj = JSONObject(argumentsJson)
                obj.optString("prompt").take(140)
            }.getOrDefault(argumentsJson.take(140))
            val confirmation = PendingMcpToolConfirmation(
                callId = callId,
                serverId = connector.id,
                serverName = connector.name,
                toolName = "Generate ${connector.mediaKind.label}",
                sourceKind = "rest_media",
                argumentsSummary = summary,
                rawArgumentsJson = argumentsJson,
                reason = "Media generation connector (${connector.mediaKind.label}) may consume provider credits.",
                estimatedCostHint = "Remote media job",
            )
            streamingState.value = streamingState.value.copy(
                statusNote = "Awaiting confirmation for ${connector.name}…",
                activeToolName = connector.name,
            )
            val decision = CompletableDeferred<McpTrustScope?>()
            pendingMcpDecision = decision
            pendingMcpConfirmation.value = confirmation
            val chosenScope = try {
                decision.await()
            } finally {
                if (pendingMcpDecision === decision) pendingMcpDecision = null
                pendingMcpConfirmation.value = null
            }
            if (chosenScope == null) {
                return ToolCallOutcome(
                    output = "Media generation cancelled by user before running (${connector.name}).",
                    mediaAssets = emptyList(),
                    isError = true,
                    durationMs = 1L,
                )
            }
            when (chosenScope) {
                McpTrustScope.ONCE -> Unit
                McpTrustScope.SESSION -> sessionApprovedTools.add(sessionKey)
                McpTrustScope.ALWAYS -> {
                    sessionApprovedTools.add(sessionKey)
                    val latest = vaultRepository.getRestMediaConnectorsOnce().firstOrNull { it.id == connector.id } ?: connector
                    vaultRepository.upsertRestMediaConnector(latest.copy(alwaysAllowInChat = true))
                }
            }
        }

        val parsed = runCatching { JSONObject(argumentsJson) }.getOrNull() ?: JSONObject()
        val params = RestMediaExecutionParams(
            prompt = parsed.optString("prompt").trim(),
            negativePrompt = parsed.optString("negative_prompt").trim(),
            modelOverride = parsed.optString("model").trim(),
            width = parsed.optInt("width", 1024).coerceIn(256, 4096),
            height = parsed.optInt("height", 1024).coerceIn(256, 4096),
            imageUrl = parsed.optString("image_url").trim(),
            durationSeconds = parsed.optInt("duration", 5).coerceIn(1, 60),
        )
        if (params.prompt.isBlank()) {
            return ToolCallOutcome("Error: Missing prompt for ${connector.name}.", emptyList(), isError = true, durationMs = 1L)
        }

        val startedAt = System.currentTimeMillis()
        activeMcpExecution.value = ActiveMcpToolExecution(
            callId = callId,
            serverName = connector.name,
            toolName = "Generate ${connector.mediaKind.label}",
            startedAtMillis = startedAt,
            statusText = "Submitting job to ${connector.name}…",
        )
        streamingState.value = streamingState.value.copy(
            statusNote = "Submitting job to ${connector.name}…",
            activeToolName = connector.name,
        )
        return try {
            coroutineScope {
                val deferred = async {
                    restMediaClient.executeConnector(
                        connector = connector,
                        params = params,
                        vaultKeys = vaultKeys,
                        onStatusUpdate = { status ->
                            activeMcpExecution.value = activeMcpExecution.value?.copy(statusText = status)
                            streamingState.value = streamingState.value.copy(statusNote = status)
                        },
                    )
                }
                activeMcpCallJob = deferred
                val result = deferred.await()
                val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
                result.fold(
                    onSuccess = { res ->
                        ToolCallOutcome(
                            output = res.textSummary,
                            mediaAssets = res.mediaAssets,
                            isError = false,
                            durationMs = res.durationMs,
                        )
                    },
                    onFailure = { err ->
                        ToolCallOutcome(
                            output = "${connector.name} error: ${err.message ?: "Request failed"}",
                            mediaAssets = emptyList(),
                            isError = true,
                            durationMs = elapsed,
                        )
                    },
                )
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
            if (activeStreamJob?.isActive == true) {
                ToolCallOutcome(
                    output = "Media job cancelled by user while running (${connector.name}).",
                    mediaAssets = emptyList(),
                    isError = true,
                    durationMs = elapsed,
                )
            } else {
                throw e
            }
        } finally {
            activeMcpCallJob = null
            activeMcpExecution.value = null
        }
    }

    fun attachWebpageToComposer(rawUrl: String) {
        if (isFetchingWebpage.value) return
        viewModelScope.launch {
            isFetchingWebpage.value = true
            liveWebFetcher.fetchPage(rawUrl).fold(
                onSuccess = { page ->
                    val att = ChatAttachment(
                        id = UUID.randomUUID().toString(),
                        displayName = page.title.ifBlank { page.url }.take(64),
                        mimeType = "text/html",
                        kind = AttachmentKind.WEBPAGE,
                        extractedText = "URL: ${page.url}\nTitle: ${page.title}\n\n${page.readableText}",
                        sizeBytes = page.readableText.length.toLong(),
                    )
                    stagedAttachments.value = stagedAttachments.value + att
                    inAppBrowserUrl.value = null
                    pendingLinkChoiceUrl.value = null
                    showSnackbar("Attached live webpage: ${page.title}")
                },
                onFailure = { err ->
                    showSnackbar("Failed to read page: ${err.message ?: "Network error"}")
                },
            )
            isFetchingWebpage.value = false
        }
    }

    // --- Rich Media, Documents, Stickers & Emoji Reactions ---

    fun addAttachmentsFromUris(uris: List<Uri>, forcedKind: AttachmentKind? = null) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            isProcessingAttachment.value = true
            var added = 0
            var lastError: String? = null
            for (uri in uris) {
                documentExtractor.ingestUri(uri, forcedKind).fold(
                    onSuccess = { att ->
                        stagedAttachments.value = stagedAttachments.value + att
                        added++
                    },
                    onFailure = { err ->
                        lastError = err.message
                    },
                )
            }
            isProcessingAttachment.value = false
            when {
                added > 0 && lastError == null ->
                    showSnackbar(if (added == 1) "Attached 1 file" else "Attached $added files")
                added > 0 ->
                    showSnackbar("Attached $added file(s); one skipped: $lastError")
                else ->
                    showSnackbar("Attachment failed: ${lastError ?: "Unsupported file"}")
            }
        }
    }

    fun removeStagedAttachment(id: String) {
        stagedAttachments.value = stagedAttachments.value.filterNot { it.id == id }
    }

    fun attachCustomSticker(sticker: CustomSticker) {
        val kind = if (sticker.mimeType.equals("image/gif", ignoreCase = true)) {
            AttachmentKind.GIF
        } else {
            AttachmentKind.STICKER
        }
        val att = ChatAttachment(
            id = UUID.randomUUID().toString(),
            displayName = sticker.label,
            mimeType = sticker.mimeType,
            kind = kind,
            localFilePath = sticker.localFilePath,
            previewImagePath = sticker.localFilePath,
        )
        stagedAttachments.value = stagedAttachments.value + att
    }

    fun importCustomStickerFromUri(uri: Uri) {
        viewModelScope.launch {
            isProcessingAttachment.value = true
            documentExtractor.ingestUri(uri).fold(
                onSuccess = { att ->
                    val sticker = CustomSticker(
                        id = UUID.randomUUID().toString(),
                        label = att.displayName.substringBeforeLast('.').take(24).ifBlank { "Sticker" },
                        localFilePath = att.localFilePath,
                        mimeType = att.mimeType,
                    )
                    vaultRepository.addCustomSticker(sticker)
                    showSnackbar("Saved sticker: ${sticker.label}")
                },
                onFailure = { err ->
                    showSnackbar("Could not import sticker: ${err.message}")
                },
            )
            isProcessingAttachment.value = false
        }
    }

    fun deleteCustomSticker(stickerId: String) {
        viewModelScope.launch {
            vaultRepository.deleteCustomSticker(stickerId)
            showSnackbar("Sticker removed")
        }
    }

    fun toggleReaction(message: ChatMessage, emoji: String) {
        viewModelScope.launch {
            val next = LinkedHashMap(message.reactions)
            val current = next[emoji] ?: 0
            if (current > 0) {
                next.remove(emoji)
            } else {
                next[emoji] = 1
            }
            vaultRepository.saveMessage(message.copy(reactions = next))
        }
    }

    // --- Projects & Folders ---

    fun selectFolderFilter(folderId: String?) {
        selectedFolderFilterId.value = folderId
    }

    fun saveFolder(
        id: String?,
        name: String,
        colorHex: String,
        defaultModelId: String,
        instructions: String,
    ) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        viewModelScope.launch {
            val folder = Folder(
                id = id ?: UUID.randomUUID().toString(),
                name = cleanName,
                colorHex = colorHex.ifBlank { "#5B7CFA" },
                defaultModelId = defaultModelId.trim(),
                projectInstructions = instructions.trim(),
            )
            vaultRepository.upsertFolder(folder)
            showSnackbar(if (id == null) "Created project: $cleanName" else "Updated project: $cleanName")
        }
    }

    fun deleteFolder(folderId: String) {
        viewModelScope.launch {
            vaultRepository.deleteFolder(folderId)
            if (selectedFolderFilterId.value == folderId) {
                selectedFolderFilterId.value = null
            }
            showSnackbar("Project deleted (chats moved to Unfiled)")
        }
    }

    fun moveConversationToFolder(conversationId: String, folderId: String?) {
        viewModelScope.launch {
            val conv = vaultRepository.getConversation(conversationId) ?: return@launch
            vaultRepository.updateConversation(conv.copy(folderId = folderId))
            showSnackbar(if (folderId == null) "Moved to All Chats" else "Moved to project")
        }
    }

    fun togglePinConversation(conversationId: String) {
        viewModelScope.launch {
            val conv = vaultRepository.getConversation(conversationId) ?: return@launch
            val pinned = !conv.isPinned
            vaultRepository.updateConversation(conv.copy(isPinned = pinned))
            showSnackbar(if (pinned) "Pinned conversation" else "Unpinned conversation")
        }
    }

    // --- Link Handling & In-App Browser ---

    fun handleUrlClick(rawUrl: String, onLaunchExternal: (String) -> Unit) {
        val clean = rawUrl.trim()
        if (!liveWebFetcher.isSafeExternalUrl(clean)) {
            showSnackbar("Blocked unsupported or unsafe URL")
            return
        }
        when (preferencesState.value.linkOpenBehavior) {
            LinkOpenBehavior.IN_APP -> inAppBrowserUrl.value = clean
            LinkOpenBehavior.ASK -> pendingLinkChoiceUrl.value = clean
            LinkOpenBehavior.EXTERNAL -> onLaunchExternal(clean)
        }
    }

    fun openInAppBrowserDirectly(url: String) {
        pendingLinkChoiceUrl.value = null
        if (liveWebFetcher.isSafeExternalUrl(url)) {
            inAppBrowserUrl.value = url
        }
    }

    fun dismissInAppBrowser() {
        inAppBrowserUrl.value = null
    }

    fun dismissLinkChooser() {
        pendingLinkChoiceUrl.value = null
    }

    // --- Settings & API Key Actions ---

    fun saveApiKeyAndSync(rawKey: String) {
        viewModelScope.launch {
            preferencesRepository.saveApiKey(rawKey)
            val trimmed = rawKey.trim()
            if (trimmed.isEmpty()) {
                creditBalance.value = null
                usageRepository.clearMemoryCache()
                showSnackbar("API key cleared from encrypted vault")
                return@launch
            }
            showSnackbar("API key encrypted in Android Keystore. Syncing models…")
            launch { refreshCreditBalance(silent = true) }
            vaultRepository.refreshModelsFromOpenRouter(trimmed).fold(
                onSuccess = { count -> showSnackbar("Connected! Synced $count OpenRouter models") },
                onFailure = { err -> showSnackbar("Key saved; catalog sync failed: ${err.message}") },
            )
        }
    }

    fun refreshCreditBalance(silent: Boolean = false) {
        viewModelScope.launch {
            val apiKey = preferencesRepository.getDecryptedApiKey()
            if (apiKey.isBlank()) {
                creditBalance.value = null
                usageRepository.clearMemoryCache()
                if (!silent) showSnackbar("Add your OpenRouter API key first")
                return@launch
            }
            isLoadingCredits.value = true
            usageRepository.refreshUsage(apiKey).fold(
                onSuccess = { snapshot ->
                    creditBalance.value = snapshot.toLegacyCreditBalance()
                    if (!silent) showSnackbar("Updated OpenRouter spend & credits")
                },
                onFailure = { err ->
                    if (err is OpenRouterApiException && err.alert != null) {
                        openRouterAlert.value = err.alert
                    }
                    if (!silent) showSnackbar(err.message ?: "Could not fetch OpenRouter usage")
                },
            )
            isLoadingCredits.value = false
        }
    }

    fun refreshUsageAndActivity(silent: Boolean = false) {
        refreshCreditBalance(silent = silent)
        viewModelScope.launch {
            val mgmtKey = preferencesRepository.getDecryptedManagementApiKey()
            if (mgmtKey.isNotBlank()) {
                refreshActivityBreakdown(silent = silent)
            }
        }
    }

    fun refreshActivityBreakdown(silent: Boolean = false) {
        viewModelScope.launch {
            val mgmtKey = preferencesRepository.getDecryptedManagementApiKey()
            if (mgmtKey.isBlank()) {
                if (!silent) showSnackbar("Add your OpenRouter Management API key in Settings first")
                return@launch
            }
            isLoadingActivity.value = true
            usageRepository.refreshActivity(mgmtKey).fold(
                onSuccess = { breakdown ->
                    if (!silent) showSnackbar("Loaded ${breakdown.items.size} activity records (30d)")
                },
                onFailure = { err ->
                    if (err is OpenRouterApiException && err.alert != null) {
                        openRouterAlert.value = err.alert
                    }
                    if (!silent) showSnackbar(err.message ?: "Could not load 30-day activity")
                },
            )
            isLoadingActivity.value = false
        }
    }

    fun saveManagementApiKeyAndSync(rawKey: String) {
        viewModelScope.launch {
            preferencesRepository.saveManagementApiKey(rawKey)
            if (rawKey.trim().isEmpty()) {
                usageRepository.clearMemoryCache()
                launch { refreshCreditBalance(silent = true) }
                showSnackbar("Management API key cleared")
                return@launch
            }
            showSnackbar("Management key encrypted in Android Keystore. Loading 30d activity…")
            refreshActivityBreakdown(silent = false)
        }
    }

    fun dismissOpenRouterAlert() {
        openRouterAlert.value = null
    }

    // --- Phase 4: Live HTML/CSS/JS Artifact Preview & Code File Export ---

    fun openLiveArtifactPreview(language: String, code: String) {
        val spec = CodeArtifactUtils.buildCodeExportSpec(language, code, baseName = "artifact")
        liveArtifactPreview.value = LiveArtifactPreviewRequest(
            language = language,
            code = code,
            suggestedFileName = spec.suggestedFileName,
        )
    }

    fun dismissLiveArtifactPreview() {
        liveArtifactPreview.value = null
    }

    // --- Phase 4: GitHub Repo Connector & Commit Studio ---

    fun saveGitHubPatAndConnect(rawToken: String) {
        viewModelScope.launch {
            preferencesRepository.saveGitHubPat(rawToken)
            val trimmed = rawToken.trim()
            if (trimmed.isEmpty()) {
                gitHubRepository.clearMemoryCache()
                gitHubState.value = GitHubStudioUiState()
                showSnackbar("GitHub PAT cleared from encrypted vault")
                return@launch
            }
            gitHubState.value = gitHubState.value.copy(isLoading = true, errorMessage = null)
            gitHubRepository.verifyToken(trimmed).fold(
                onSuccess = { login ->
                    gitHubState.value = gitHubState.value.copy(
                        authenticatedUser = login,
                        isLoading = false,
                        errorMessage = null,
                    )
                    showSnackbar("GitHub connected as @$login")
                    refreshGitHubRepos()
                },
                onFailure = { err ->
                    gitHubState.value = gitHubState.value.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "GitHub token verification failed",
                    )
                    showSnackbar(err.message ?: "GitHub token verification failed")
                },
            )
        }
    }

    fun startGitHubPushForCode(language: String, code: String) {
        val spec = CodeArtifactUtils.buildCodeExportSpec(language, code, baseName = "snippet")
        gitHubState.value = gitHubState.value.copy(
            pendingPush = GitHubPendingPush(
                code = code,
                language = language,
                suggestedFileName = spec.suggestedFileName,
            ),
            commitPreview = null,
            lastCommitResult = null,
            errorMessage = null,
        )
    }

    fun clearGitHubPendingPush() {
        gitHubState.value = gitHubState.value.copy(
            pendingPush = null,
            commitPreview = null,
        )
    }

    fun clearGitHubCommitPreview() {
        gitHubState.value = gitHubState.value.copy(commitPreview = null)
    }

    fun refreshGitHubRepos() {
        viewModelScope.launch {
            val pat = preferencesRepository.getDecryptedGitHubPat()
            if (pat.isBlank()) {
                gitHubState.value = GitHubStudioUiState(errorMessage = "Add a GitHub Personal Access Token in Settings")
                return@launch
            }
            gitHubState.value = gitHubState.value.copy(isLoading = true, errorMessage = null)
            val login = gitHubState.value.authenticatedUser ?: gitHubRepository.verifyToken(pat).getOrNull()
            gitHubRepository.listRepositories(pat).fold(
                onSuccess = { repos ->
                    gitHubState.value = gitHubState.value.copy(
                        isLoading = false,
                        authenticatedUser = login,
                        repos = repos,
                        errorMessage = null,
                    )
                },
                onFailure = { err ->
                    gitHubState.value = gitHubState.value.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "Failed to load repositories",
                    )
                },
            )
        }
    }

    fun selectGitHubRepo(repo: GitHubRepoSummary) {
        viewModelScope.launch {
            val pat = preferencesRepository.getDecryptedGitHubPat()
            if (pat.isBlank()) return@launch
            gitHubState.value = gitHubState.value.copy(
                selectedRepo = repo,
                selectedBranch = repo.defaultBranch,
                currentPath = "",
                contents = emptyList(),
                branches = emptyList(),
                commitPreview = null,
                lastCommitResult = null,
                isLoading = true,
                errorMessage = null,
            )
            val branches = gitHubRepository.listBranches(pat, repo.owner, repo.name).getOrDefault(emptyList())
            val contentsRes = gitHubRepository.listContents(pat, repo.owner, repo.name, "", repo.defaultBranch)
            contentsRes.fold(
                onSuccess = { entries ->
                    gitHubState.value = gitHubState.value.copy(
                        branches = branches,
                        contents = entries,
                        isLoading = false,
                        errorMessage = null,
                    )
                },
                onFailure = { err ->
                    gitHubState.value = gitHubState.value.copy(
                        branches = branches,
                        isLoading = false,
                        errorMessage = err.message ?: "Failed to browse repository",
                    )
                },
            )
        }
    }

    fun backToGitHubRepos() {
        gitHubState.value = gitHubState.value.copy(
            selectedRepo = null,
            branches = emptyList(),
            selectedBranch = "",
            currentPath = "",
            contents = emptyList(),
            commitPreview = null,
            errorMessage = null,
        )
    }

    fun selectGitHubBranch(branch: String) {
        val repo = gitHubState.value.selectedRepo ?: return
        viewModelScope.launch {
            val pat = preferencesRepository.getDecryptedGitHubPat()
            if (pat.isBlank()) return@launch
            gitHubState.value = gitHubState.value.copy(
                selectedBranch = branch,
                commitPreview = null,
                isLoading = true,
                errorMessage = null,
            )
            gitHubRepository.listContents(pat, repo.owner, repo.name, gitHubState.value.currentPath, branch).fold(
                onSuccess = { entries ->
                    gitHubState.value = gitHubState.value.copy(
                        contents = entries,
                        isLoading = false,
                    )
                },
                onFailure = { err ->
                    // If folder doesn't exist on the newly selected branch, fall back to root
                    val rootEntries = gitHubRepository.listContents(pat, repo.owner, repo.name, "", branch)
                        .getOrNull()
                    if (rootEntries != null) {
                        gitHubState.value = gitHubState.value.copy(
                            currentPath = "",
                            contents = rootEntries,
                            isLoading = false,
                        )
                    } else {
                        gitHubState.value = gitHubState.value.copy(
                            isLoading = false,
                            errorMessage = err.message ?: "Failed to load branch contents",
                        )
                    }
                },
            )
        }
    }

    fun navigateGitHubPath(path: String) {
        val repo = gitHubState.value.selectedRepo ?: return
        val branch = gitHubState.value.selectedBranch.ifBlank { repo.defaultBranch }
        viewModelScope.launch {
            val pat = preferencesRepository.getDecryptedGitHubPat()
            if (pat.isBlank()) return@launch
            gitHubState.value = gitHubState.value.copy(isLoading = true, errorMessage = null)
            gitHubRepository.listContents(pat, repo.owner, repo.name, path, branch).fold(
                onSuccess = { entries ->
                    gitHubState.value = gitHubState.value.copy(
                        currentPath = path,
                        contents = entries,
                        isLoading = false,
                    )
                },
                onFailure = { err ->
                    gitHubState.value = gitHubState.value.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "Failed to open folder",
                    )
                },
            )
        }
    }

    fun attachGitHubFileToComposer(entry: GitHubContentEntry, onAttached: () -> Unit = {}) {
        val repo = gitHubState.value.selectedRepo ?: return
        val branch = gitHubState.value.selectedBranch.ifBlank { repo.defaultBranch }
        viewModelScope.launch {
            val pat = preferencesRepository.getDecryptedGitHubPat()
            if (pat.isBlank()) return@launch
            gitHubState.value = gitHubState.value.copy(isAttachingFile = true, errorMessage = null)
            gitHubRepository.fetchFileContent(pat, repo.owner, repo.name, entry.path, branch).fold(
                onSuccess = { file ->
                    val ext = file.name.substringAfterLast('.', "txt")
                    val (_, mime) = CodeArtifactUtils.inferExtensionAndMime(ext)
                    val att = ChatAttachment(
                        id = UUID.randomUUID().toString(),
                        displayName = "${repo.name}/${file.path}",
                        mimeType = mime,
                        kind = AttachmentKind.DOCUMENT,
                        extractedText = buildString {
                            append("GitHub Repository: ${repo.fullName} (branch: $branch)\n")
                            append("File Path: ${file.path}\n")
                            append("SHA: ${file.sha}\n\n")
                            append(file.contentText)
                        },
                        sizeBytes = file.sizeBytes,
                    )
                    stagedAttachments.value = stagedAttachments.value + att
                    gitHubState.value = gitHubState.value.copy(isAttachingFile = false)
                    showSnackbar("Attached ${file.path} from ${repo.name}")
                    onAttached()
                },
                onFailure = { err ->
                    gitHubState.value = gitHubState.value.copy(
                        isAttachingFile = false,
                        errorMessage = err.message ?: "Could not read GitHub file",
                    )
                },
            )
        }
    }

    fun prepareGitHubCommitPreview(branch: String, targetPath: String, commitMessage: String) {
        val repo = gitHubState.value.selectedRepo ?: return
        val pending = gitHubState.value.pendingPush ?: return
        viewModelScope.launch {
            val pat = preferencesRepository.getDecryptedGitHubPat()
            if (pat.isBlank()) return@launch
            gitHubState.value = gitHubState.value.copy(isLoading = true, errorMessage = null)
            gitHubRepository.prepareCommitPreview(
                pat = pat,
                owner = repo.owner,
                repo = repo.name,
                branch = branch,
                rawPath = targetPath,
                content = pending.code,
                commitMessage = commitMessage,
            ).fold(
                onSuccess = { preview ->
                    gitHubState.value = gitHubState.value.copy(
                        isLoading = false,
                        commitPreview = preview,
                        errorMessage = null,
                    )
                },
                onFailure = { err ->
                    gitHubState.value = gitHubState.value.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "Could not prepare commit preview",
                    )
                },
            )
        }
    }

    fun confirmGitHubCommit() {
        val preview = gitHubState.value.commitPreview ?: return
        viewModelScope.launch {
            val pat = preferencesRepository.getDecryptedGitHubPat()
            if (pat.isBlank()) return@launch
            gitHubState.value = gitHubState.value.copy(isCommitting = true, errorMessage = null)
            gitHubRepository.commitFile(pat, preview).fold(
                onSuccess = { result ->
                    gitHubState.value = gitHubState.value.copy(
                        isCommitting = false,
                        commitPreview = null,
                        pendingPush = null,
                        lastCommitResult = result,
                        errorMessage = null,
                    )
                    val verb = if (result.isUpdate) "Updated" else "Created"
                    showSnackbar("$verb ${result.path} on ${result.branch} (${result.commitSha})")
                    // Refresh current folder listing to reflect new/updated file
                    navigateGitHubPath(gitHubState.value.currentPath)
                },
                onFailure = { err ->
                    gitHubState.value = gitHubState.value.copy(
                        isCommitting = false,
                        errorMessage = err.message ?: "Commit failed",
                    )
                },
            )
        }
    }

    /**
     * Wipes all volatile tokens/snapshots/GitHub repo state from ViewModel memory
     * immediately when Biometric Vault Lock engages.
     */
    fun wipeSensitiveMemoryState() {
        usageRepository.clearMemoryCache()
        gitHubRepository.clearMemoryCache()
        sessionApprovedTools.clear()
        runApprovedAgentKeys.clear()
        creditBalance.value = null
        openRouterAlert.value = null
        liveArtifactPreview.value = null
        gitHubState.value = GitHubStudioUiState()
        pendingBackupPassphrase = ""
        backupImportState.value = null
        agentRunState.value = AgentRunState()
        pendingAgentApproval.value = null
        lastWebhookTestResult.value = null
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }

    fun setUseDynamicColor(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setUseDynamicColor(enabled) }
    }

    fun setUse24HourClock(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setUse24HourClock(enabled) }
    }

    fun setShowMessageTimestamps(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setShowMessageTimestamps(enabled) }
    }

    fun setLinkOpenBehavior(behavior: LinkOpenBehavior) {
        viewModelScope.launch { preferencesRepository.setLinkOpenBehavior(behavior) }
    }

    // --- Appearance Studio, Custom Fonts & Creator Profile ---

    fun updateAppearance(transform: (AppearanceConfig) -> AppearanceConfig) {
        viewModelScope.launch { preferencesRepository.updateAppearance(transform) }
    }

    fun resetAppearanceDefaults() {
        viewModelScope.launch {
            preferencesRepository.updateAppearance { AppearanceConfig() }
            showSnackbar("Appearance reset to defaults")
        }
    }

    fun installCustomFontFromUri(uri: Uri) {
        viewModelScope.launch {
            documentExtractor.installCustomFont(uri).fold(
                onSuccess = { (path, displayName) ->
                    preferencesRepository.updateAppearance {
                        it.copy(
                            selectedFontKey = "custom",
                            customFontPath = path,
                            customFontName = displayName,
                        )
                    }
                    showSnackbar("Installed custom font: $displayName")
                },
                onFailure = { err ->
                    showSnackbar(err.message ?: "Could not load font file")
                },
            )
        }
    }

    fun saveCreatorProfile(profile: CreatorProfile) {
        viewModelScope.launch {
            preferencesRepository.saveCreatorProfile(profile)
            showSnackbar("Creator profile saved")
        }
    }

    // --- SAF Export (Google Drive / Local) & Share Sheet ---

    fun prepareChatExport(
        format: ExportFormat,
        onReady: (suggestedName: String, mimeType: String, content: String) -> Unit,
    ) {
        viewModelScope.launch {
            val convId = activeConversationId.value
            val conv = convId?.let { vaultRepository.getConversation(it) }
            if (conv == null) {
                showSnackbar("No active conversation to export")
                return@launch
            }
            val msgs = vaultRepository.getMessagesOnce(conv.id)
            val use24h = preferencesState.value.use24HourClock
            val content = when (format) {
                ExportFormat.MARKDOWN -> exportManager.formatConversationAsMarkdown(conv, msgs, use24h)
                ExportFormat.PLAIN_TEXT -> exportManager.formatConversationAsPlainText(conv, msgs, use24h)
                ExportFormat.JSON -> exportManager.formatConversationAsJson(conv, msgs)
                ExportFormat.ENCRYPTED_VAULT -> {
                    val snapshot = vaultRepository.exportFullVaultSnapshot()
                    exportManager.buildEncryptedVaultPayload(
                        folders = snapshot.folders,
                        conversations = snapshot.conversations,
                        messages = snapshot.messages,
                        skills = snapshot.skills,
                        agentProfiles = snapshot.agentProfiles,
                        agentMemories = snapshot.agentMemories,
                        customWebhooks = snapshot.customWebhooks,
                    )
                }
            }
            val name = exportManager.suggestedFilename(conv.title, format)
            onReady(name, format.mimeType, content)
        }
    }

    fun prepareVaultExport(
        passphrase: String,
        onReady: (suggestedName: String, mimeType: String, content: String) -> Unit,
    ) {
        viewModelScope.launch {
            runCatching {
                val snapshot = vaultRepository.exportFullVaultSnapshot()
                val payload = exportManager.buildEncryptedVaultPayload(
                    folders = snapshot.folders,
                    conversations = snapshot.conversations,
                    messages = snapshot.messages,
                    passphrase = passphrase.trim(),
                    skills = snapshot.skills,
                    agentProfiles = snapshot.agentProfiles,
                    agentMemories = snapshot.agentMemories,
                    customWebhooks = snapshot.customWebhooks,
                )
                val name = exportManager.suggestedFilename("aetherrouter_vault", ExportFormat.ENCRYPTED_VAULT)
                name to payload
            }.fold(
                onSuccess = { (name, payload) ->
                    onReady(name, ExportFormat.ENCRYPTED_VAULT.mimeType, payload)
                },
                onFailure = { err ->
                    showSnackbar("Backup export failed: ${err.message ?: "Unexpected error"}")
                },
            )
        }
    }

    fun writeExportToSaf(uri: Uri, content: String) {
        viewModelScope.launch {
            exportManager.writeTextToSafUri(uri, content).fold(
                onSuccess = { showSnackbar("Saved export to storage / cloud drive") },
                onFailure = { err -> showSnackbar("Export failed: ${err.message}") },
            )
        }
    }

    fun shareActiveChatFile(format: ExportFormat, onIntentReady: (Intent) -> Unit) {
        prepareChatExport(format) { fileName, mimeType, content ->
            viewModelScope.launch {
                exportManager.createShareIntentForFile(fileName, mimeType, content).fold(
                    onSuccess = onIntentReady,
                    onFailure = { err -> showSnackbar("Share failed: ${err.message}") },
                )
            }
        }
    }

    fun shareVaultBackupFile(passphrase: String, onIntentReady: (Intent) -> Unit) {
        prepareVaultExport(passphrase) { fileName, mimeType, content ->
            viewModelScope.launch {
                exportManager.createShareIntentForFile(fileName, mimeType, content).fold(
                    onSuccess = onIntentReady,
                    onFailure = { err -> showSnackbar("Share failed: ${err.message}") },
                )
            }
        }
    }

    fun setPendingBackupPassphrase(passphrase: String) {
        pendingBackupPassphrase = passphrase
    }

    fun dismissBackupImportDialog() {
        backupImportState.value = null
    }

    fun submitBackupImportPassphrase(uri: Uri, passphrase: String) {
        pendingBackupPassphrase = passphrase
        importBackupFromSaf(uri, passphrase)
    }

    fun importBackupFromSaf(uri: Uri, passphrase: String = pendingBackupPassphrase) {
        viewModelScope.launch {
            val resolvedName = runCatching { exportManager.resolveDisplayName(uri) }.getOrDefault("")
            val displayName = resolvedName.ifBlank { "Selected backup" }
            val effectivePassphrase = passphrase.trim()
            backupImportState.value = BackupImportDialogState.Importing(displayName)

            exportManager.readAndParseImportUri(uri, effectivePassphrase).fold(
                onSuccess = { bundle ->
                    runCatching {
                        vaultRepository.importVaultBundleWithSummary(bundle)
                    }.fold(
                        onSuccess = { summary ->
                            // Ensure newly restored conversations are immediately visible in the drawer
                            selectedFolderFilterId.value = null
                            if (drawerSearchQuery.value.isNotBlank()) {
                                drawerSearchQuery.value = ""
                                searchMatchingIds.value = emptySet()
                            }
                            if (activeConversationId.value == null && summary.firstConversationId != null) {
                                activeConversationId.value = summary.firstConversationId
                            }
                            pendingBackupPassphrase = ""
                            val fileName = bundle.sourceFileName.ifBlank { displayName }
                            val formatLabel = bundle.sourceFormatLabel.ifBlank { "Backup" }
                            backupImportState.value = BackupImportDialogState.Success(
                                summary = summary,
                                formatLabel = formatLabel,
                                fileName = fileName,
                            )
                            val folderPart = if (summary.foldersImported > 0) ", ${summary.foldersImported} folder(s)" else ""
                            val skillPart = if (summary.skillsImported > 0) ", ${summary.skillsImported} skill(s)" else ""
                            showSnackbar(
                                "Restored ${summary.conversationsImported} chat(s), ${summary.messagesImported} message(s)$folderPart$skillPart",
                            )
                        },
                        onFailure = { dbErr ->
                            val msg = "Parsed backup successfully, but saving to the encrypted vault failed: ${dbErr.message ?: "Database error"}"
                            backupImportState.value = BackupImportDialogState.Failure(
                                title = "Vault Save Failed",
                                message = msg,
                                fileName = displayName,
                            )
                            showSnackbar(msg)
                        },
                    )
                },
                onFailure = { err ->
                    val importErr = err as? BackupImportException
                    when (importErr?.code) {
                        BackupImportErrorCode.PASSPHRASE_REQUIRED -> {
                            backupImportState.value = BackupImportDialogState.NeedsPassphrase(
                                uri = uri,
                                fileName = displayName,
                                errorMessage = null,
                            )
                        }
                        BackupImportErrorCode.INVALID_PASSPHRASE -> {
                            backupImportState.value = BackupImportDialogState.NeedsPassphrase(
                                uri = uri,
                                fileName = displayName,
                                errorMessage = importErr.message,
                            )
                        }
                        BackupImportErrorCode.DEVICE_KEY_UNAVAILABLE -> {
                            backupImportState.value = BackupImportDialogState.Failure(
                                title = "Device Key Lost on Reinstall",
                                message = importErr.message,
                                fileName = displayName,
                                isKeystoreMismatch = true,
                            )
                            showSnackbar("Cannot decrypt install-bound .orvault after reinstall")
                        }
                        else -> {
                            val message = err.message ?: "Import failed for an unknown reason"
                            backupImportState.value = BackupImportDialogState.Failure(
                                title = "Backup Import Failed",
                                message = message,
                                fileName = displayName,
                            )
                            showSnackbar(message)
                        }
                    }
                },
            )
        }
    }

    // --- Phase 3: Persona & SillyTavern V2 Studio ---

    fun savePersona(persona: PersonaCard) {
        viewModelScope.launch {
            vaultRepository.upsertPersona(persona)
            showSnackbar("Saved persona: ${persona.name}")
        }
    }

    fun deletePersona(personaId: String) {
        viewModelScope.launch {
            vaultRepository.deletePersona(personaId)
            showSnackbar("Persona deleted")
        }
    }

    fun importPersonaFromUri(uri: Uri) {
        viewModelScope.launch {
            personaCardEngine.importFromUri(uri).fold(
                onSuccess = { card ->
                    vaultRepository.upsertPersona(card)
                    val loreInfo = if (card.lorebookEntries.isNotEmpty()) {
                        " (${card.lorebookEntries.size} lorebook entries)"
                    } else {
                        ""
                    }
                    showSnackbar("Imported persona: ${card.name}$loreInfo")
                },
                onFailure = { err ->
                    showSnackbar("Persona import failed: ${err.message ?: "Unsupported format"}")
                },
            )
        }
    }

    fun applyPersonaToActiveChat(persona: PersonaCard, greetingText: String? = null) {
        viewModelScope.launch {
            val conv = ensureActiveConversation()
            val updatedTitle = if (conv.title == "New Conversation") persona.name else conv.title
            vaultRepository.updateConversation(
                conv.copy(
                    personaId = persona.id,
                    title = updatedTitle,
                ),
            )
            if (!greetingText.isNullOrBlank()) {
                val prefs = preferencesState.value
                val clock = liveClockProvider.refreshNow()
                val resolvedGreeting = personaCardEngine.resolveMacros(
                    raw = greetingText,
                    charName = persona.name,
                    userDisplayName = prefs.creatorProfile.displayName,
                    clockSnapshot = clock,
                    use24HourClock = prefs.use24HourClock,
                )
                val greetingMsg = ChatMessage(
                    id = UUID.randomUUID().toString(),
                    conversationId = conv.id,
                    role = "assistant",
                    content = resolvedGreeting,
                    modelUsed = persona.name,
                    createdAt = System.currentTimeMillis(),
                )
                vaultRepository.saveMessage(greetingMsg)
            }
            showSnackbar("Active persona: ${persona.name}")
        }
    }

    fun detachPersonaFromActiveChat() {
        viewModelScope.launch {
            val conv = activeConversationId.value?.let { vaultRepository.getConversation(it) } ?: return@launch
            vaultRepository.updateConversation(conv.copy(personaId = null))
            showSnackbar("Persona detached from chat")
        }
    }

    // --- Universal Multi-Provider Vault Keys & Streamable HTTP MCP Hub ---

    fun saveVaultApiKey(
        id: String?,
        label: String,
        providerHint: String,
        secretValue: String,
        headerName: String = "Authorization",
        useBearerPrefix: Boolean = true,
    ) {
        val cleanLabel = label.trim()
        val cleanSecret = secretValue.trim()
        if (cleanLabel.isEmpty()) {
            showSnackbar("Enter a label for the API key")
            return
        }
        if (cleanSecret.isEmpty() && id == null) {
            showSnackbar("Enter a secret key or Bearer token")
            return
        }
        viewModelScope.launch {
            val existing = id?.let { kid -> vaultRepository.getVaultApiKeysOnce().firstOrNull { it.id == kid } }
            val resolvedSecret = cleanSecret.ifBlank { existing?.secretValue.orEmpty() }
            if (resolvedSecret.isBlank()) {
                showSnackbar("API key cannot be empty")
                return@launch
            }
            val key = VaultApiKey(
                id = id ?: UUID.randomUUID().toString(),
                label = cleanLabel,
                providerHint = providerHint.trim(),
                secretValue = resolvedSecret,
                headerName = headerName.trim().ifBlank { "Authorization" },
                useBearerPrefix = useBearerPrefix,
                updatedAt = System.currentTimeMillis(),
            )
            vaultRepository.upsertVaultApiKey(key)
            showSnackbar("Encrypted & saved vault key: $cleanLabel")
        }
    }

    fun deleteVaultApiKey(keyId: String) {
        viewModelScope.launch {
            vaultRepository.deleteVaultApiKey(keyId)
            showSnackbar("Vault key deleted")
        }
    }

    fun saveMcpServer(
        id: String?,
        name: String,
        endpointUrl: String,
        authHeaderName: String,
        authHeaderValue: String,
        vaultKeyId: String? = null,
        isEnabled: Boolean = true,
    ) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            showSnackbar("Enter a name for the MCP server")
            return
        }
        val validated = mcpClient.validateEndpointUrl(endpointUrl)
        if (validated.isFailure) {
            showSnackbar(validated.exceptionOrNull()?.message ?: "Invalid MCP URL")
            return
        }
        viewModelScope.launch {
            val existing = id?.let { sid -> vaultRepository.getMcpServersOnce().firstOrNull { it.id == sid } }
            val resolvedServerId = id ?: UUID.randomUUID().toString()
            mcpClient.clearSessionForServer(resolvedServerId)
            val server = McpServerConfig(
                id = resolvedServerId,
                name = cleanName,
                endpointUrl = validated.getOrThrow(),
                authHeaderName = authHeaderName.trim().ifBlank { "Authorization" },
                authHeaderValue = authHeaderValue.trim(),
                vaultKeyId = vaultKeyId?.takeIf { it.isNotBlank() },
                isEnabled = isEnabled,
                tools = existing?.tools ?: emptyList(),
                disabledToolNames = existing?.disabledToolNames ?: emptySet(),
                alwaysAllowedToolNames = existing?.alwaysAllowedToolNames ?: emptySet(),
                prompts = existing?.prompts ?: emptyList(),
                lastLatencyMs = existing?.lastLatencyMs ?: -1L,
                lastSyncedAt = existing?.lastSyncedAt ?: 0L,
            )
            vaultRepository.upsertMcpServer(server)
            showSnackbar("Saved MCP server: $cleanName")
            testMcpServerConnection(server)
        }
    }

    fun toggleMcpServerGlobalEnabled(serverId: String) {
        viewModelScope.launch {
            val server = vaultRepository.getMcpServersOnce().firstOrNull { it.id == serverId } ?: return@launch
            val nextEnabled = !server.isEnabled
            vaultRepository.upsertMcpServer(server.copy(isEnabled = nextEnabled))
            showSnackbar(
                if (nextEnabled) "${server.name} enabled globally" else "${server.name} disabled globally",
            )
        }
    }

    fun deleteMcpServer(serverId: String) {
        viewModelScope.launch {
            mcpClient.clearSessionForServer(serverId)
            val conv = activeConversationId.value?.let { vaultRepository.getConversation(it) }
            if (conv != null && serverId in conv.enabledMcpServerIds) {
                vaultRepository.updateConversation(
                    conv.copy(enabledMcpServerIds = conv.enabledMcpServerIds.filterNot { it == serverId }),
                )
            }
            vaultRepository.deleteMcpServer(serverId)
            mcpHealthByServerId.value = mcpHealthByServerId.value - serverId
            showSnackbar("MCP server removed")
        }
    }

    fun syncMcpServerTools(server: McpServerConfig) {
        testMcpServerConnection(server)
    }

    fun testMcpServerConnection(server: McpServerConfig) {
        viewModelScope.launch {
            testingMcpServerId.value = server.id
            isSyncingMcpServerId.value = server.id
            val vaultKeys = vaultRepository.getVaultApiKeysOnce()
            val (health, tools, prompts) = mcpClient.testAndSyncServer(server, vaultKeys)
            mcpHealthByServerId.value = mcpHealthByServerId.value + (server.id to health)
            if (health.ok) {
                val latest = vaultRepository.getMcpServersOnce().firstOrNull { it.id == server.id } ?: server
                vaultRepository.upsertMcpServer(
                    latest.copy(
                        tools = tools,
                        prompts = prompts,
                        lastLatencyMs = health.latencyMs,
                        lastSyncedAt = System.currentTimeMillis(),
                    ),
                )
                showSnackbar("${server.name}: ${health.message}")
            } else {
                showSnackbar("${server.name} test failed: ${health.message}")
            }
            testingMcpServerId.value = null
            isSyncingMcpServerId.value = null
        }
    }

    fun toggleMcpToolEnabled(serverId: String, toolName: String) {
        viewModelScope.launch {
            val server = vaultRepository.getMcpServersOnce().firstOrNull { it.id == serverId } ?: return@launch
            val nextDisabled = if (toolName in server.disabledToolNames) {
                server.disabledToolNames - toolName
            } else {
                server.disabledToolNames + toolName
            }
            vaultRepository.upsertMcpServer(server.copy(disabledToolNames = nextDisabled))
        }
    }

    fun revokeAlwaysAllowedMcpTool(serverId: String, toolName: String) {
        viewModelScope.launch {
            val server = vaultRepository.getMcpServersOnce().firstOrNull { it.id == serverId } ?: return@launch
            sessionApprovedTools.remove("mcp::$serverId::$toolName")
            vaultRepository.upsertMcpServer(
                server.copy(alwaysAllowedToolNames = server.alwaysAllowedToolNames - toolName),
            )
            showSnackbar("Revoked Always-Allow for $toolName")
        }
    }

    fun exportMcpServersJson(): String {
        return mcpClient.exportServersToMcpJson(uiState.value.mcpServers)
    }

    fun importMcpServersJson(rawJson: String) {
        viewModelScope.launch {
            mcpClient.importServersFromMcpJson(rawJson).fold(
                onSuccess = { servers ->
                    if (servers.isEmpty()) {
                        showSnackbar("No valid HTTPS MCP servers found in JSON")
                        return@launch
                    }
                    servers.forEach { vaultRepository.upsertMcpServer(it) }
                    showSnackbar("Imported ${servers.size} MCP server(s) (redacted keys ready to link)")
                },
                onFailure = { err ->
                    showSnackbar("MCP import failed: ${err.message ?: "Invalid JSON"}")
                },
            )
        }
    }

    fun resolveMcpSlashPrompt(
        server: McpServerConfig,
        prompt: McpPromptDef,
        arguments: Map<String, String>,
    ) {
        viewModelScope.launch {
            val vaultKeys = vaultRepository.getVaultApiKeysOnce()
            mcpClient.getPromptText(server, prompt.name, arguments, vaultKeys).fold(
                onSuccess = { text ->
                    if (text.isBlank()) {
                        showSnackbar("MCP prompt '${prompt.name}' returned empty text")
                    } else {
                        composerText.value = text
                        showSnackbar("Inserted MCP prompt /${prompt.name}")
                    }
                },
                onFailure = { err ->
                    showSnackbar("Could not load MCP prompt: ${err.message}")
                },
            )
        }
    }

    /**
     * One-tap per-chat MCP & Media Tools master toggle using all globally enabled servers & connectors.
     */
    fun toggleMcpToolsForActiveChat() {
        viewModelScope.launch {
            val currentId = activeConversationId.value
            val enabledServers = vaultRepository.getMcpServersOnce().filter { it.isEnabled }
            val enabledMediaTools = vaultRepository.getRestMediaConnectorsOnce().filter { it.isEnabled && it.exposeAsChatTool }
            val totalSources = enabledServers.size + enabledMediaTools.size
            if (currentId == null) {
                val next = !draftConfig.value.mcpToolsEnabled
                draftConfig.value = draftConfig.value.copy(mcpToolsEnabled = next)
                showSnackbar(
                    when {
                        next && totalSources == 0 -> "Tools ON — enable an MCP server or Media Connector in Settings"
                        next -> "Tools ON ($totalSources active source(s))"
                        else -> "Tools OFF for this chat"
                    },
                )
                return@launch
            }
            val conv = vaultRepository.getConversation(currentId) ?: return@launch
            val currentlyActive = conv.mcpToolsEnabled || conv.enabledMcpServerIds.isNotEmpty()
            val next = !currentlyActive
            vaultRepository.updateConversation(
                conv.copy(
                    mcpToolsEnabled = next,
                    enabledMcpServerIds = if (next) conv.enabledMcpServerIds else emptyList(),
                ),
            )
            showSnackbar(
                when {
                    next && totalSources == 0 -> "Tools ON — enable an MCP server or Media Connector in Settings"
                    next -> "Tools ON ($totalSources active source(s))"
                    else -> "Tools OFF for this chat"
                },
            )
        }
    }

    fun toggleMcpServerForActiveChat(serverId: String) {
        viewModelScope.launch {
            val conv = ensureActiveConversation()
            val nextIds = if (serverId in conv.enabledMcpServerIds) {
                conv.enabledMcpServerIds.filterNot { it == serverId }
            } else {
                conv.enabledMcpServerIds + serverId
            }
            vaultRepository.updateConversation(conv.copy(enabledMcpServerIds = nextIds))
            val enabledNow = serverId in nextIds
            showSnackbar(if (enabledNow) "MCP tools enabled for this chat" else "MCP tools disabled for this chat")
        }
    }

    fun saveInlineMediaAsset(asset: InlineMediaAsset) {
        if (asset.id in savingMediaIds.value) return
        viewModelScope.launch {
            savingMediaIds.value = savingMediaIds.value + asset.id
            inlineMediaManager.saveToDeviceGallery(asset).fold(
                onSuccess = { msg -> showSnackbar(msg) },
                onFailure = { err -> showSnackbar("Save failed: ${err.message ?: "Unable to download"}") },
            )
            savingMediaIds.value = savingMediaIds.value - asset.id
        }
    }

    // --- Universal Custom OpenAI-Compatible LLM Providers ---

    fun saveCustomLlmProvider(
        id: String?,
        name: String,
        baseUrl: String,
        vaultKeyId: String?,
        directApiKey: String,
        isEnabled: Boolean = true,
    ) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            showSnackbar("Enter a provider name")
            return
        }
        val validated = InlineMediaManager.validateRemoteNetworkUrl(baseUrl, allowHttpLocalhost = true)
        if (validated.isFailure) {
            showSnackbar(validated.exceptionOrNull()?.message ?: "Invalid HTTPS base URL")
            return
        }
        viewModelScope.launch {
            val existing = id?.let { pid -> vaultRepository.getCustomLlmProvidersOnce().firstOrNull { it.id == pid } }
            val resolvedId = id ?: UUID.randomUUID().toString()
            val provider = CustomLlmProvider(
                id = resolvedId,
                name = cleanName,
                baseUrl = validated.getOrThrow().trimEnd('/'),
                vaultKeyId = vaultKeyId?.takeIf { it.isNotBlank() },
                directApiKey = directApiKey.trim().ifBlank { existing?.directApiKey.orEmpty() },
                isEnabled = isEnabled,
                models = existing?.models ?: emptyList(),
                lastSyncedAt = existing?.lastSyncedAt ?: 0L,
            )
            vaultRepository.upsertCustomLlmProvider(provider)
            showSnackbar("Saved provider: $cleanName")
            syncCustomLlmProviderModels(provider)
        }
    }

    fun toggleCustomLlmProviderEnabled(providerId: String) {
        viewModelScope.launch {
            val provider = vaultRepository.getCustomLlmProvidersOnce().firstOrNull { it.id == providerId } ?: return@launch
            val next = !provider.isEnabled
            vaultRepository.upsertCustomLlmProvider(provider.copy(isEnabled = next))
            showSnackbar(if (next) "${provider.name} enabled" else "${provider.name} disabled")
        }
    }

    fun deleteCustomLlmProvider(providerId: String) {
        viewModelScope.launch {
            vaultRepository.deleteCustomLlmProvider(providerId)
            showSnackbar("Custom provider deleted")
        }
    }

    fun syncCustomLlmProviderModels(provider: CustomLlmProvider) {
        viewModelScope.launch {
            val vaultKeys = vaultRepository.getVaultApiKeysOnce()
            restMediaClient.syncCustomProviderModels(provider, vaultKeys).fold(
                onSuccess = { models ->
                    val latest = vaultRepository.getCustomLlmProvidersOnce().firstOrNull { it.id == provider.id } ?: provider
                    // Merge discovered models with any manually added ones
                    val existingManual = latest.models.filter { m -> models.none { it.id == m.id } }
                    vaultRepository.upsertCustomLlmProvider(
                        latest.copy(
                            models = models + existingManual,
                            lastSyncedAt = System.currentTimeMillis(),
                        ),
                    )
                    showSnackbar("Synced ${models.size} model(s) from ${provider.name}")
                },
                onFailure = { err ->
                    showSnackbar("${provider.name} sync failed (you can still add model IDs manually): ${err.message}")
                },
            )
        }
    }

    fun addManualModelToCustomProvider(
        providerId: String,
        modelId: String,
        displayName: String = "",
        supportsImageOutput: Boolean = false,
    ) {
        val cleanId = modelId.trim()
        if (cleanId.isEmpty()) return
        viewModelScope.launch {
            val provider = vaultRepository.getCustomLlmProvidersOnce().firstOrNull { it.id == providerId } ?: return@launch
            val newModel = ModelInfo(
                id = cleanId,
                name = displayName.trim().ifBlank { cleanId.substringAfterLast('/') },
                company = provider.name,
                providerId = provider.id,
                providerName = provider.name,
                contextLength = 128_000,
                supportsVision = true,
                supportsTools = !supportsImageOutput,
                supportsImageOutput = supportsImageOutput,
            )
            val merged = provider.models.filterNot { it.id == cleanId } + newModel
            vaultRepository.upsertCustomLlmProvider(provider.copy(models = merged))
            showSnackbar("Added ${newModel.name} to ${provider.name}")
        }
    }

    // --- Universal Async REST Media Connectors ---

    fun saveRestMediaConnector(connector: RestMediaConnector) {
        val cleanName = connector.name.trim()
        if (cleanName.isEmpty()) {
            showSnackbar("Enter a connector name")
            return
        }
        val validated = InlineMediaManager.validateRemoteNetworkUrl(connector.submitUrl, allowHttpLocalhost = true)
        if (validated.isFailure) {
            showSnackbar(validated.exceptionOrNull()?.message ?: "Invalid Submit HTTPS URL")
            return
        }
        viewModelScope.launch {
            val clean = connector.copy(
                id = connector.id.ifBlank { UUID.randomUUID().toString() },
                name = cleanName,
                submitUrl = validated.getOrThrow(),
                updatedAt = System.currentTimeMillis(),
            )
            vaultRepository.upsertRestMediaConnector(clean)
            showSnackbar("Saved media connector: $cleanName")
        }
    }

    fun toggleRestMediaConnectorEnabled(connectorId: String) {
        viewModelScope.launch {
            val c = vaultRepository.getRestMediaConnectorsOnce().firstOrNull { it.id == connectorId } ?: return@launch
            vaultRepository.upsertRestMediaConnector(c.copy(isEnabled = !c.isEnabled, updatedAt = System.currentTimeMillis()))
        }
    }

    fun toggleRestMediaExposeAsChatTool(connectorId: String) {
        viewModelScope.launch {
            val c = vaultRepository.getRestMediaConnectorsOnce().firstOrNull { it.id == connectorId } ?: return@launch
            val next = !c.exposeAsChatTool
            vaultRepository.upsertRestMediaConnector(c.copy(exposeAsChatTool = next, updatedAt = System.currentTimeMillis()))
            showSnackbar(if (next) "${c.name} exposed as a Chat Tool" else "${c.name} set to Studio-only")
        }
    }

    fun revokeRestConnectorAlwaysAllow(connectorId: String) {
        viewModelScope.launch {
            val c = vaultRepository.getRestMediaConnectorsOnce().firstOrNull { it.id == connectorId } ?: return@launch
            sessionApprovedTools.remove("rest::$connectorId")
            vaultRepository.upsertRestMediaConnector(c.copy(alwaysAllowInChat = false))
            showSnackbar("Reset Always-Allow for ${c.name}")
        }
    }

    fun deleteRestMediaConnector(connectorId: String) {
        viewModelScope.launch {
            vaultRepository.deleteRestMediaConnector(connectorId)
            showSnackbar("Media connector removed")
        }
    }

    // --- Media Creations Studio, Local Caching, Visual Editor & AI Remix ---

    private suspend fun archiveInlineAssetAsCreation(
        asset: InlineMediaAsset,
        prompt: String,
        sourceLabel: String,
        conversationId: String? = null,
        collectionTag: String = "Generated",
        createdAt: Long = System.currentTimeMillis(),
    ): MediaCreation {
        val (w, h) = if (asset.kind == MediaAssetKind.IMAGE && asset.localFilePath.isNotBlank()) {
            inlineMediaManager.probeImageDimensions(asset.localFilePath)
        } else {
            0 to 0
        }
        val cleanTitle = prompt.take(44).trim().ifBlank {
            asset.title.substringBeforeLast('.').ifBlank {
                if (asset.kind == MediaAssetKind.VIDEO) "Generated Video" else "Generated Image"
            }
        }
        val creation = MediaCreation(
            id = UUID.randomUUID().toString(),
            kind = asset.kind,
            title = cleanTitle,
            prompt = prompt.trim(),
            notes = "",
            collectionTag = collectionTag,
            isFavorite = false,
            localFilePath = asset.localFilePath,
            remoteUrl = asset.url,
            mimeType = asset.mimeType,
            sourceLabel = sourceLabel.ifBlank { "AetherRouter" },
            sourceConversationId = conversationId,
            width = w,
            height = h,
            createdAt = createdAt,
            updatedAt = createdAt,
        )
        vaultRepository.upsertMediaCreation(creation)
        return creation
    }

    fun runMediaGenerationFromStudio(
        sourceMode: String, // "rest_connector" | "openai_compat" | "openrouter_image"
        targetId: String,
        modelId: String,
        prompt: String,
        negativePrompt: String = "",
        width: Int = 1024,
        height: Int = 1024,
        imageUrl: String = "",
        durationSeconds: Int = 5,
    ) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) {
            showSnackbar("Enter a prompt to generate media")
            return
        }
        activeStudioMediaJob?.cancel()
        val jobId = UUID.randomUUID().toString()
        activeStudioMediaJob = viewModelScope.launch {
            val vaultKeys = vaultRepository.getVaultApiKeysOnce()
            try {
                when (sourceMode) {
                    "rest_connector" -> {
                        val connector = vaultRepository.getRestMediaConnectorsOnce().firstOrNull { it.id == targetId }
                            ?: throw IllegalStateException("Selected media connector not found")
                        activeMediaGenJob.value = ActiveMediaGenerationJob(
                            id = jobId,
                            connectorName = connector.name,
                            statusText = "Submitting to ${connector.name}…",
                        )
                        val res = restMediaClient.executeConnector(
                            connector = connector,
                            params = RestMediaExecutionParams(
                                prompt = cleanPrompt,
                                negativePrompt = negativePrompt.trim(),
                                modelOverride = modelId.trim(),
                                width = width,
                                height = height,
                                imageUrl = imageUrl.trim(),
                                durationSeconds = durationSeconds,
                            ),
                            vaultKeys = vaultKeys,
                            onStatusUpdate = { status ->
                                activeMediaGenJob.value = activeMediaGenJob.value?.copy(statusText = status)
                            },
                        ).getOrThrow()
                        if (res.mediaAssets.isEmpty()) {
                            showSnackbar("${connector.name} completed, but no media URLs matched output path")
                        } else {
                            res.mediaAssets.forEach { asset ->
                                archiveInlineAssetAsCreation(
                                    asset = asset,
                                    prompt = cleanPrompt,
                                    sourceLabel = connector.name,
                                )
                            }
                            showSnackbar("Saved ${res.mediaAssets.size} cached creation(s) from ${connector.name}")
                        }
                    }
                    "openai_compat" -> {
                        val provider = vaultRepository.getCustomLlmProvidersOnce().firstOrNull { it.id == targetId }
                            ?: throw IllegalStateException("Selected custom provider not found")
                        activeMediaGenJob.value = ActiveMediaGenerationJob(
                            id = jobId,
                            connectorName = provider.name,
                            statusText = "Generating image via ${provider.name}…",
                        )
                        val assets = restMediaClient.generateOpenAiCompatibleImage(
                            provider = provider,
                            modelId = modelId.trim(),
                            prompt = cleanPrompt,
                            size = "${width}x${height}",
                            vaultKeys = vaultKeys,
                        ).getOrThrow()
                        assets.forEach { asset ->
                            archiveInlineAssetAsCreation(
                                asset = asset,
                                prompt = cleanPrompt,
                                sourceLabel = "${provider.name} • ${modelId.ifBlank { "Image" }}",
                            )
                        }
                        showSnackbar("Generated & cached ${assets.size} image(s) from ${provider.name}")
                    }
                    else -> {
                        // OpenRouter native image output model
                        val apiKey = preferencesRepository.getDecryptedApiKey()
                        if (apiKey.isBlank()) throw IllegalStateException("Add your OpenRouter API key in Settings")
                        val chosenModel = modelId.trim().ifBlank { "google/gemini-2.5-flash-image-preview" }
                        activeMediaGenJob.value = ActiveMediaGenerationJob(
                            id = jobId,
                            connectorName = "OpenRouter",
                            statusText = "Generating via ${chosenModel.substringAfterLast('/')}…",
                        )
                        val tempConv = Conversation(
                            id = "studio_$jobId",
                            title = "Studio Generation",
                            modelId = chosenModel,
                            webSearchEnabled = false,
                        )
                        val tempHistory = listOf(
                            ChatMessage(
                                id = UUID.randomUUID().toString(),
                                conversationId = tempConv.id,
                                role = "user",
                                content = cleanPrompt,
                            ),
                        )
                        val collected = mutableListOf<InlineMediaAsset>()
                        streamClient.streamChatCompletion(
                            apiKey = apiKey,
                            conversation = tempConv,
                            history = tempHistory,
                            modelSupportsTools = false,
                            modelSupportsImageOutput = true,
                            clockSnapshot = liveClockProvider.refreshNow(),
                            use24HourClock = preferencesState.value.use24HourClock,
                            includeLocalWebFetchTool = false,
                        ).collect { event ->
                            when (event) {
                                is OpenRouterStreamEvent.ImagesReceived -> collected.addAll(event.assets)
                                is OpenRouterStreamEvent.Completed -> {
                                    collected.addAll(event.generatedImages)
                                    collected.addAll(InlineMediaManager.extractMediaUrlsFromText(event.fullContent))
                                }
                                else -> Unit
                            }
                        }
                        val deduped = collected.distinctBy { it.localFilePath.ifBlank { it.url } }
                        if (deduped.isEmpty()) {
                            showSnackbar("Model responded without returning an image")
                        } else {
                            deduped.forEach { raw ->
                                val cached = inlineMediaManager.autoCacheAssetLocally(raw)
                                archiveInlineAssetAsCreation(
                                    asset = cached,
                                    prompt = cleanPrompt,
                                    sourceLabel = "OpenRouter • ${chosenModel.substringAfterLast('/')}",
                                )
                            }
                            showSnackbar("Generated & cached ${deduped.size} image(s) in Media Studio")
                        }
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                showSnackbar("Media generation cancelled")
                throw e
            } catch (e: Exception) {
                showSnackbar("Generation failed: ${e.message ?: "Request error"}")
            } finally {
                activeMediaGenJob.value = null
                activeStudioMediaJob = null
            }
        }
    }

    fun cancelActiveMediaGeneration() {
        activeStudioMediaJob?.cancel()
        activeStudioMediaJob = null
        activeMediaGenJob.value = null
    }

    fun importLocalCreationUri(uri: Uri) {
        viewModelScope.launch {
            inlineMediaManager.importLocalMediaUri(uri).fold(
                onSuccess = { creation ->
                    vaultRepository.upsertMediaCreation(creation)
                    showSnackbar("Imported '${creation.title}' into Creations Studio")
                },
                onFailure = { err ->
                    showSnackbar("Import failed: ${err.message ?: "Unsupported media"}")
                },
            )
        }
    }

    fun updateMediaCreationMetadata(
        creationId: String,
        title: String,
        prompt: String,
        notes: String,
        collectionTag: String,
    ) {
        viewModelScope.launch {
            val current = vaultRepository.getMediaCreationById(creationId) ?: return@launch
            vaultRepository.upsertMediaCreation(
                current.copy(
                    title = title.trim().ifBlank { current.title },
                    prompt = prompt.trim(),
                    notes = notes.trim(),
                    collectionTag = collectionTag.trim().ifBlank { "Uncategorized" },
                    updatedAt = System.currentTimeMillis(),
                ),
            )
            showSnackbar("Updated creation details")
        }
    }

    fun toggleMediaCreationFavorite(creationId: String) {
        viewModelScope.launch {
            val current = vaultRepository.getMediaCreationById(creationId) ?: return@launch
            vaultRepository.upsertMediaCreation(
                current.copy(isFavorite = !current.isFavorite, updatedAt = System.currentTimeMillis()),
            )
        }
    }

    fun deleteMediaCreation(creation: MediaCreation) {
        viewModelScope.launch {
            vaultRepository.deleteMediaCreation(creation.id)
            if (creation.localFilePath.isNotBlank()) {
                runCatching { java.io.File(creation.localFilePath).delete() }
            }
            showSnackbar("Deleted '${creation.title}'")
        }
    }

    fun saveMediaCreationToGallery(creation: MediaCreation) {
        saveInlineMediaAsset(
            InlineMediaAsset(
                id = creation.id,
                url = creation.remoteUrl,
                kind = creation.kind,
                mimeType = creation.mimeType,
                title = creation.title,
                sourceToolName = creation.sourceLabel,
                localFilePath = creation.localFilePath,
            ),
        )
    }

    fun shareMediaCreation(creation: MediaCreation, onReady: (Uri, String) -> Unit) {
        viewModelScope.launch {
            inlineMediaManager.prepareShareUri(creation).fold(
                onSuccess = { (uri, mime) -> onReady(uri, mime) },
                onFailure = { err -> showSnackbar("Share failed: ${err.message}") },
            )
        }
    }

    fun applyVisualEditToCreation(
        creation: MediaCreation,
        transform: ImageEditTransform,
        alsoSaveToGallery: Boolean = false,
        onComplete: (MediaCreation) -> Unit = {},
    ) {
        if (isVisualEditSaving.value) return
        viewModelScope.launch {
            isVisualEditSaving.value = true
            inlineMediaManager.applyVisualEditAndSave(creation, transform).fold(
                onSuccess = { edited ->
                    vaultRepository.upsertMediaCreation(edited)
                    if (alsoSaveToGallery) {
                        saveMediaCreationToGallery(edited)
                    } else {
                        showSnackbar("Saved edited copy '${edited.title}'")
                    }
                    onComplete(edited)
                },
                onFailure = { err ->
                    showSnackbar("Visual edit failed: ${err.message ?: "Unable to render"}")
                },
            )
            isVisualEditSaving.value = false
        }
    }

    fun runAiEditViaProvider(
        creation: MediaCreation,
        providerId: String,
        modelId: String,
        editPrompt: String,
    ) {
        val cleanPrompt = editPrompt.trim()
        if (cleanPrompt.isEmpty()) {
            showSnackbar("Describe the AI edit you want to apply")
            return
        }
        activeStudioMediaJob?.cancel()
        val jobId = UUID.randomUUID().toString()
        activeStudioMediaJob = viewModelScope.launch {
            try {
                val provider = vaultRepository.getCustomLlmProvidersOnce().firstOrNull { it.id == providerId }
                    ?: throw IllegalStateException("Select an OpenAI-compatible provider for direct AI image edits")
                val sourceFile = if (creation.hasLocalCache) {
                    java.io.File(creation.localFilePath)
                } else {
                    val cached = inlineMediaManager.autoCacheAssetLocally(
                        InlineMediaAsset(
                            id = creation.id,
                            url = creation.remoteUrl,
                            kind = MediaAssetKind.IMAGE,
                            mimeType = creation.mimeType,
                            title = creation.title,
                        ),
                    )
                    java.io.File(cached.localFilePath).takeIf { it.exists() }
                        ?: throw IllegalStateException("Could not cache image locally before AI edit")
                }
                activeMediaGenJob.value = ActiveMediaGenerationJob(
                    id = jobId,
                    connectorName = provider.name,
                    statusText = "AI editing '${creation.title}' via ${provider.name}…",
                )
                val vaultKeys = vaultRepository.getVaultApiKeysOnce()
                val assets = restMediaClient.editOpenAiCompatibleImage(
                    provider = provider,
                    modelId = modelId.trim(),
                    sourceImageFile = sourceFile,
                    prompt = cleanPrompt,
                    vaultKeys = vaultKeys,
                ).getOrThrow()
                assets.forEach { asset ->
                    archiveInlineAssetAsCreation(
                        asset = asset,
                        prompt = cleanPrompt,
                        sourceLabel = "AI Edit • ${provider.name}",
                        collectionTag = creation.collectionTag,
                    )
                }
                showSnackbar("Created ${assets.size} AI-edited copy in Media Studio")
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                showSnackbar("AI Edit failed: ${e.message ?: "Endpoint error"}")
            } finally {
                activeMediaGenJob.value = null
                activeStudioMediaJob = null
            }
        }
    }

    /**
     * One-tap handoff from Media Creations Studio to Chat for AI Edit or Animate to Video:
     * stages the cached local image into the composer, enables Chat Tools (MCP + Media Connectors),
     * and pre-fills an edit or animation prompt stub.
     */
    fun handoffCreationToChat(
        creation: MediaCreation,
        animateToVideo: Boolean,
        onDone: () -> Unit = {},
    ) {
        viewModelScope.launch {
            val localPath = if (creation.hasLocalCache) {
                creation.localFilePath
            } else {
                inlineMediaManager.autoCacheAssetLocally(
                    InlineMediaAsset(
                        id = creation.id,
                        url = creation.remoteUrl,
                        kind = creation.kind,
                        mimeType = creation.mimeType,
                        title = creation.title,
                    ),
                ).localFilePath
            }
            if (localPath.isNotBlank() && creation.kind == MediaAssetKind.IMAGE) {
                val att = ChatAttachment(
                    id = UUID.randomUUID().toString(),
                    displayName = creation.title.take(40).ifBlank { "creation.png" },
                    mimeType = creation.mimeType.ifBlank { "image/png" },
                    kind = AttachmentKind.IMAGE,
                    localFilePath = localPath,
                    previewImagePath = localPath,
                )
                stagedAttachments.value = stagedAttachments.value + att
            }
            // Ensure MCP / Media Tools are enabled in the active chat so image/video tools are ready
            val currentId = activeConversationId.value
            if (currentId != null) {
                vaultRepository.getConversation(currentId)?.let { conv ->
                    if (!conv.mcpToolsEnabled) {
                        vaultRepository.updateConversation(conv.copy(mcpToolsEnabled = true))
                    }
                }
            } else {
                draftConfig.value = draftConfig.value.copy(mcpToolsEnabled = true)
            }
            val refUrlHint = creation.remoteUrl.takeIf { it.isNotBlank() }?.let { " (reference URL: $it)" }.orEmpty()
            composerText.value = if (animateToVideo) {
                "Animate this image into a smooth cinematic video$refUrlHint. Motion direction: "
            } else {
                "Edit and remix this image$refUrlHint: "
            }
            showSnackbar(
                if (animateToVideo) "Staged for Animate to Video (Tools ON)" else "Staged for AI Edit in Chat (Tools ON)",
            )
            onDone()
        }
    }

    // --- Phase 3: On-Device Voice Mode & TTS ---

    fun startVoiceListening(autoSend: Boolean, autoSpeakReply: Boolean) {
        voiceEngineManager.startListening { finalTranscript ->
            if (finalTranscript.isBlank()) return@startListening
            if (autoSend) {
                autoSpeakNextResponse = autoSpeakReply
                sendMessage(overrideText = finalTranscript)
            } else {
                composerText.value = if (composerText.value.isBlank()) {
                    finalTranscript
                } else {
                    "${composerText.value.trimEnd()} $finalTranscript"
                }
            }
        }
    }

    fun stopVoiceListening() {
        voiceEngineManager.stopListening()
    }

    fun clearVoiceTranscript() {
        voiceEngineManager.clearTranscript()
    }

    fun sendVoiceTranscriptNow(transcript: String, autoSpeakReply: Boolean) {
        val clean = transcript.trim()
        if (clean.isEmpty()) return
        autoSpeakNextResponse = autoSpeakReply
        voiceEngineManager.clearTranscript()
        sendMessage(overrideText = clean)
    }

    fun toggleSpeakMessage(message: ChatMessage) {
        val current = voiceEngineManager.state.value
        if (current.isSpeaking && current.speakingMessageId == message.id) {
            voiceEngineManager.stopSpeaking()
        } else {
            voiceEngineManager.speakText(message.id, message.content)
        }
    }

    fun stopSpeaking() {
        voiceEngineManager.stopSpeaking()
    }

    // --- Phase 3: Biometric Vault Lock & Smart Replies ---

    fun setBiometricLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setBiometricLockEnabled(enabled)
            showSnackbar(if (enabled) "Vault biometric lock enabled" else "Vault biometric lock disabled")
        }
    }

    fun setSmartRepliesEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setSmartRepliesEnabled(enabled)
        }
    }

    // --- Power Additions: Persona V2 Export, Global Lorebooks, Sampler Presets, Slash Templates, Context Compression & Compare ---

    fun preparePersonaV2Export(
        persona: PersonaCard,
        onReady: (suggestedName: String, mimeType: String, content: String) -> Unit,
    ) {
        val json = personaCardEngine.exportAsSillyTavernV2Json(persona)
        val safeName = persona.name
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .trim('_')
            .ifBlank { "persona" }
        onReady("${safeName}_v2.json", "application/json", json)
    }

    fun sharePersonaV2Json(persona: PersonaCard, onIntentReady: (Intent) -> Unit) {
        preparePersonaV2Export(persona) { fileName, mimeType, content ->
            viewModelScope.launch {
                exportManager.createShareIntentForFile(fileName, mimeType, content).fold(
                    onSuccess = onIntentReady,
                    onFailure = { err -> showSnackbar("Share failed: ${err.message}") },
                )
            }
        }
    }

    fun saveGlobalLorebook(book: GlobalLorebook) {
        if (book.name.isBlank()) return
        viewModelScope.launch {
            vaultRepository.upsertGlobalLorebook(book)
            showSnackbar("Saved shared lorebook: ${book.name}")
        }
    }

    fun deleteGlobalLorebook(bookId: String) {
        viewModelScope.launch {
            val conv = activeConversationId.value?.let { vaultRepository.getConversation(it) }
            if (conv != null && bookId in conv.enabledLorebookIds) {
                vaultRepository.updateConversation(
                    conv.copy(enabledLorebookIds = conv.enabledLorebookIds.filterNot { it == bookId }),
                )
            }
            vaultRepository.deleteGlobalLorebook(bookId)
            showSnackbar("Shared lorebook deleted")
        }
    }

    fun toggleGlobalLorebookForActiveChat(bookId: String) {
        viewModelScope.launch {
            val conv = ensureActiveConversation()
            val next = if (bookId in conv.enabledLorebookIds) {
                conv.enabledLorebookIds.filterNot { it == bookId }
            } else {
                conv.enabledLorebookIds + bookId
            }
            vaultRepository.updateConversation(conv.copy(enabledLorebookIds = next))
            showSnackbar(if (bookId in next) "Lorebook active in this chat" else "Lorebook detached from chat")
        }
    }

    fun saveSamplerPreset(
        name: String,
        temperature: Float,
        topP: Float,
        maxTokens: Int,
        reasoningEffort: ReasoningEffort,
        systemPromptSnippet: String,
    ) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            vaultRepository.upsertSamplerPreset(
                SamplerPreset(
                    id = UUID.randomUUID().toString(),
                    name = clean,
                    temperature = temperature.coerceIn(0f, 2f),
                    topP = topP.coerceIn(0.05f, 1f),
                    maxTokens = maxTokens.coerceIn(256, 65536),
                    reasoningEffort = reasoningEffort,
                    systemPromptSnippet = systemPromptSnippet.trim(),
                    isBuiltIn = false,
                ),
            )
            showSnackbar("Saved sampler preset: $clean")
        }
    }

    fun deleteSamplerPreset(presetId: String) {
        viewModelScope.launch {
            vaultRepository.deleteSamplerPreset(presetId)
            showSnackbar("Preset deleted")
        }
    }

    fun saveSlashTemplate(command: String, title: String, body: String) {
        val cleanCmd = command.trim().lowercase().removePrefix("/")
        val cleanBody = body.trim()
        if (cleanCmd.isEmpty() || cleanBody.isEmpty()) return
        viewModelScope.launch {
            vaultRepository.upsertSlashTemplate(
                SlashPromptTemplate(
                    id = UUID.randomUUID().toString(),
                    command = cleanCmd,
                    title = title.trim().ifBlank { cleanCmd },
                    promptBody = cleanBody,
                ),
            )
            showSnackbar("Saved /$cleanCmd template")
        }
    }

    fun deleteSlashTemplate(templateId: String) {
        viewModelScope.launch {
            vaultRepository.deleteSlashTemplate(templateId)
            showSnackbar("Slash template deleted")
        }
    }

    fun compressActiveConversationContext() {
        if (isCompressingContext.value || streamingState.value.isStreaming) return
        viewModelScope.launch {
            val apiKey = preferencesRepository.getDecryptedApiKey()
            if (apiKey.isBlank()) {
                showSnackbar("Add your OpenRouter API key to compress context")
                return@launch
            }
            val conv = activeConversationId.value?.let { vaultRepository.getConversation(it) }
            if (conv == null) {
                showSnackbar("No active conversation to compress")
                return@launch
            }
            val allMsgs = vaultRepository.getMessagesOnce(conv.id)
            val uncompressed = allMsgs.filter { it.createdAt > conv.summarizedUpToTimestamp }
            val keepRecentCount = 4
            if (uncompressed.size <= keepRecentCount + 1) {
                showSnackbar("Need at least ${keepRecentCount + 2} recent turns to compress")
                return@launch
            }
            val toSummarize = uncompressed.dropLast(keepRecentCount)
            val newCutoff = toSummarize.last().createdAt

            isCompressingContext.value = true
            streamClient.summarizeForContextCompression(
                apiKey = apiKey,
                modelId = conv.modelId,
                existingSummary = conv.contextSummary,
                messagesToSummarize = toSummarize,
            ).fold(
                onSuccess = { summary ->
                    vaultRepository.updateConversation(
                        conv.copy(
                            contextSummary = summary,
                            summarizedUpToTimestamp = newCutoff,
                        ),
                    )
                    showSnackbar("Compressed ${toSummarize.size} older turns into rolling memory")
                },
                onFailure = { err ->
                    if (err is OpenRouterApiException && err.alert != null) {
                        openRouterAlert.value = err.alert
                    }
                    showSnackbar(err.message ?: "Context compression failed")
                },
            )
            isCompressingContext.value = false
        }
    }

    fun clearContextSummary() {
        viewModelScope.launch {
            val conv = activeConversationId.value?.let { vaultRepository.getConversation(it) } ?: return@launch
            vaultRepository.updateConversation(
                conv.copy(contextSummary = "", summarizedUpToTimestamp = 0L),
            )
            showSnackbar("Restored full message history to model context")
        }
    }

    fun setCompareModelB(modelId: String) {
        compareState.value = compareState.value.copy(modelBId = modelId)
    }

    fun stopSideBySideCompare() {
        compareJobA?.cancel()
        compareJobB?.cancel()
        compareJobA = null
        compareJobB = null
        val cur = compareState.value
        compareState.value = cur.copy(
            laneA = cur.laneA.copy(isStreaming = false),
            laneB = cur.laneB.copy(isStreaming = false),
        )
    }

    fun runSideBySideCompare(prompt: String) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) return
        stopSideBySideCompare()
        viewModelScope.launch {
            val apiKey = preferencesRepository.getDecryptedApiKey()
            if (apiKey.isBlank()) {
                showSnackbar("Add your OpenRouter API key in Settings first")
                return@launch
            }
            val conv = ensureActiveConversation()
            val prefs = preferencesState.value
            val allModels = vaultRepository.observeModels().first()
            val modelAId = conv.modelId
            val modelBId = compareState.value.modelBId.ifBlank {
                allModels.firstOrNull { it.id != modelAId }?.id ?: "openai/gpt-4.1"
            }

            val baseHistory = vaultRepository.getMessagesOnce(conv.id)
            val tempUserMsg = ChatMessage(
                id = UUID.randomUUID().toString(),
                conversationId = conv.id,
                role = "user",
                content = cleanPrompt,
                createdAt = System.currentTimeMillis(),
            )
            val combinedHistory = baseHistory + tempUserMsg

            val clockSnapshot = liveClockProvider.refreshNow()
            val folderInstructions = conv.folderId?.let { fId ->
                vaultRepository.observeFolders().first().firstOrNull { it.id == fId }?.projectInstructions.orEmpty()
            }.orEmpty()
            val compareSkillsBlock = SkillMarkdownCodec.buildActiveSkillsSystemBlock(
                resolveEffectiveSkills(
                    allSkills = vaultRepository.getSkillsOnce(),
                    enabledSkillIds = conv.enabledSkillIds,
                    disabledGlobalSkillIds = conv.disabledGlobalSkillIds,
                ),
            )
            val activePersona = conv.personaId?.let { vaultRepository.getPersonaById(it) }
            val extraLore = if (conv.enabledLorebookIds.isNotEmpty()) {
                vaultRepository.getGlobalLorebooksOnce()
                    .filter { it.id in conv.enabledLorebookIds }
                    .flatMap { it.entries }
            } else emptyList()
            val resolvedPersona = if (activePersona != null || extraLore.isNotEmpty()) {
                personaCardEngine.buildResolvedPrompt(
                    persona = activePersona,
                    history = combinedHistory,
                    userDisplayName = prefs.creatorProfile.displayName,
                    clockSnapshot = clockSnapshot,
                    use24HourClock = prefs.use24HourClock,
                    extraLorebookEntries = extraLore,
                )
            } else null

            compareState.value = ModelCompareUiState(
                prompt = cleanPrompt,
                modelBId = modelBId,
                laneA = CompareLaneState(modelId = modelAId, isStreaming = true),
                laneB = CompareLaneState(modelId = modelBId, isStreaming = true),
            )

            fun launchLane(isLaneA: Boolean, targetModelId: String): Job = viewModelScope.launch {
                val startedAt = System.currentTimeMillis()
                val laneConv = conv.copy(modelId = targetModelId, fallbackModelIds = emptyList())
                val supportsTools = allModels.firstOrNull { it.id == targetModelId }?.supportsTools ?: true
                try {
                    streamClient.streamChatCompletion(
                        apiKey = apiKey,
                        conversation = laneConv,
                        history = combinedHistory,
                        modelSupportsTools = supportsTools,
                        clockSnapshot = clockSnapshot,
                        use24HourClock = prefs.use24HourClock,
                        projectInstructions = folderInstructions,
                        skillsSystemBlock = compareSkillsBlock,
                        personaSystemBlock = resolvedPersona?.systemBlock.orEmpty(),
                        postHistoryInstructions = resolvedPersona?.postHistoryInstructions.orEmpty(),
                        includeLocalWebFetchTool = false,
                    ).collect { event ->
                        val elapsed = System.currentTimeMillis() - startedAt
                        val cur = compareState.value
                        val lane = if (isLaneA) cur.laneA else cur.laneB
                        val updatedLane = when (event) {
                            is OpenRouterStreamEvent.ContentDelta ->
                                lane.copy(content = lane.content + event.text, elapsedMs = elapsed)
                            is OpenRouterStreamEvent.ReasoningDelta ->
                                lane.copy(reasoningText = lane.reasoningText + event.text, elapsedMs = elapsed)
                            is OpenRouterStreamEvent.ReasoningDetailsUpdated ->
                                lane.copy(reasoningDetailsJson = event.rawJsonArray, elapsedMs = elapsed)
                            is OpenRouterStreamEvent.CitationsUpdated ->
                                lane.copy(citations = event.citations, elapsedMs = elapsed)
                            is OpenRouterStreamEvent.UsageUpdated ->
                                lane.copy(promptTokens = event.promptTokens, completionTokens = event.completionTokens, elapsedMs = elapsed)
                            is OpenRouterStreamEvent.Completed ->
                                lane.copy(
                                    content = event.fullContent.ifBlank { lane.content },
                                    reasoningText = event.fullReasoning.ifBlank { lane.reasoningText },
                                    reasoningDetailsJson = event.reasoningDetailsJson.ifBlank { lane.reasoningDetailsJson },
                                    citations = event.citations.ifEmpty { lane.citations },
                                    promptTokens = event.promptTokens,
                                    completionTokens = event.completionTokens,
                                    isStreaming = false,
                                    elapsedMs = elapsed,
                                )
                            is OpenRouterStreamEvent.ToolCallsRequested,
                            is OpenRouterStreamEvent.ImagesReceived -> lane
                        }
                        compareState.value = if (isLaneA) cur.copy(laneA = updatedLane) else cur.copy(laneB = updatedLane)
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val cur = compareState.value
                    val lane = (if (isLaneA) cur.laneA else cur.laneB).copy(
                        isStreaming = false,
                        error = e.message ?: "Request failed",
                    )
                    compareState.value = if (isLaneA) cur.copy(laneA = lane) else cur.copy(laneB = lane)
                } finally {
                    val cur = compareState.value
                    val lane = if (isLaneA) cur.laneA else cur.laneB
                    if (lane.isStreaming) {
                        val done = lane.copy(isStreaming = false)
                        compareState.value = if (isLaneA) cur.copy(laneA = done) else cur.copy(laneB = done)
                    }
                }
            }

            compareJobA = launchLane(isLaneA = true, targetModelId = modelAId)
            compareJobB = launchLane(isLaneA = false, targetModelId = modelBId)
        }
    }

    fun commitCompareWinner(chooseModelA: Boolean) {
        val state = compareState.value
        val winner = if (chooseModelA) state.laneA else state.laneB
        val runnerUp = if (chooseModelA) state.laneB else state.laneA
        if (state.prompt.isBlank() || winner.content.isBlank()) return
        stopSideBySideCompare()

        viewModelScope.launch {
            var conv = ensureActiveConversation()
            val existing = vaultRepository.getMessagesOnce(conv.id)
            if (existing.isEmpty() && conv.title == "New Conversation") {
                conv = conv.copy(title = state.prompt.replace('\n', ' ').take(48).trim().ifBlank { "New Conversation" })
                vaultRepository.updateConversation(conv)
            }
            val now = System.currentTimeMillis()
            vaultRepository.saveMessage(
                ChatMessage(
                    id = UUID.randomUUID().toString(),
                    conversationId = conv.id,
                    role = "user",
                    content = state.prompt,
                    createdAt = now,
                ),
            )
            val winnerSwipe = MessageSwipe(
                content = winner.content,
                reasoningContent = winner.reasoningText,
                reasoningDetailsJson = winner.reasoningDetailsJson,
                citations = winner.citations,
                modelUsed = winner.modelId,
                promptTokens = winner.promptTokens,
                completionTokens = winner.completionTokens,
                createdAt = now + 1L,
            )
            val swipes = buildList {
                add(winnerSwipe)
                if (runnerUp.content.isNotBlank()) {
                    add(
                        MessageSwipe(
                            content = runnerUp.content,
                            reasoningContent = runnerUp.reasoningText,
                            reasoningDetailsJson = runnerUp.reasoningDetailsJson,
                            citations = runnerUp.citations,
                            modelUsed = runnerUp.modelId,
                            promptTokens = runnerUp.promptTokens,
                            completionTokens = runnerUp.completionTokens,
                            createdAt = now + 2L,
                        ),
                    )
                }
            }
            vaultRepository.saveMessage(
                ChatMessage(
                    id = UUID.randomUUID().toString(),
                    conversationId = conv.id,
                    role = "assistant",
                    content = winnerSwipe.content,
                    reasoningContent = winnerSwipe.reasoningContent,
                    reasoningDetailsJson = winnerSwipe.reasoningDetailsJson,
                    citations = winnerSwipe.citations,
                    modelUsed = winnerSwipe.modelUsed,
                    promptTokens = winnerSwipe.promptTokens,
                    completionTokens = winnerSwipe.completionTokens,
                    swipes = swipes,
                    activeSwipeIndex = 0,
                    createdAt = now + 1L,
                ),
            )
            compareState.value = ModelCompareUiState(modelBId = state.modelBId)
            showSnackbar("Committed ${winner.modelId.substringAfter('/')} (runner-up saved as swipe #2)")
        }
    }

    fun showSnackbar(message: String) {
        snackbarMessage.value = message
    }

    fun clearSnackbar() {
        snackbarMessage.value = null
    }

    // --- Skills Studio (SKILL.md Create, Edit, Upload, Export, Global/Per-Chat/Slash Activation) ---

    private fun resolveEffectiveSkills(
        allSkills: List<SkillDocument>,
        enabledSkillIds: List<String>,
        disabledGlobalSkillIds: List<String>,
        oneShotSkillIds: List<String> = emptyList(),
    ): List<SkillDocument> {
        val enabledSet = enabledSkillIds.toSet()
        val disabledSet = disabledGlobalSkillIds.toSet()
        val oneShotSet = oneShotSkillIds.toSet()
        return allSkills.filter { skill ->
            skill.id in oneShotSet ||
                skill.id in enabledSet ||
                (skill.isGlobalDefault && skill.id !in disabledSet)
        }
    }

    fun saveSkill(
        existingId: String? = null,
        name: String,
        slug: String,
        description: String,
        instructionsMarkdown: String,
        tags: List<String>,
        extraFrontmatterYaml: String = "",
        bundledReferences: List<SkillReferenceDoc> = emptyList(),
        isGlobalDefault: Boolean = false,
        enableInCurrentChat: Boolean? = null,
        sourceFileName: String = "",
        onSaved: ((SkillDocument) -> Unit)? = null,
    ) {
        val cleanName = name.trim()
        val cleanBody = instructionsMarkdown.trim()
        if (cleanName.isBlank() || cleanBody.isBlank()) {
            showSnackbar("Skill name and Markdown instructions are required")
            return
        }
        viewModelScope.launch {
            val existingAll = vaultRepository.getSkillsOnce()
            val skillId = existingId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
            val uniqueSlug = SkillMarkdownCodec.ensureUniqueSlug(
                desiredSlug = slug.ifBlank { cleanName },
                existingSkills = existingAll,
                excludeSkillId = skillId,
            )
            val saved = SkillDocument(
                id = skillId,
                name = cleanName.take(80),
                slug = uniqueSlug,
                description = description.trim().take(320),
                instructionsMarkdown = cleanBody,
                tags = tags.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(12),
                extraFrontmatterYaml = extraFrontmatterYaml.trim(),
                bundledReferences = bundledReferences,
                isGlobalDefault = isGlobalDefault,
                sourceFileName = sourceFileName.trim(),
                updatedAt = System.currentTimeMillis(),
            )
            vaultRepository.upsertSkill(saved)
            if (enableInCurrentChat != null) {
                setSkillActiveInCurrentChatInternal(saved, enableInCurrentChat)
            }
            onSaved?.invoke(saved)
            showSnackbar("Saved skill /${saved.slug}")
        }
    }

    fun deleteSkill(skillId: String) {
        viewModelScope.launch {
            vaultRepository.deleteSkill(skillId)
            stagedOneShotSkillIds.value = stagedOneShotSkillIds.value.filterNot { it == skillId }
            draftConfig.value = draftConfig.value.copy(
                enabledSkillIds = draftConfig.value.enabledSkillIds.filterNot { it == skillId },
                disabledGlobalSkillIds = draftConfig.value.disabledGlobalSkillIds.filterNot { it == skillId },
            )
            showSnackbar("Skill deleted")
        }
    }

    fun toggleSkillGlobalDefault(skillId: String) {
        viewModelScope.launch {
            val skill = vaultRepository.getSkillById(skillId) ?: return@launch
            val nextGlobal = !skill.isGlobalDefault
            vaultRepository.upsertSkill(skill.copy(isGlobalDefault = nextGlobal))
            showSnackbar(
                if (nextGlobal) "/${skill.slug} set as Global Default" else "/${skill.slug} removed from Global Defaults",
            )
        }
    }

    fun toggleSkillForActiveChat(skillId: String) {
        viewModelScope.launch {
            val skill = vaultRepository.getSkillById(skillId) ?: return@launch
            val conv = activeConversationId.value?.let { vaultRepository.getConversation(it) }
            val currentlyActive = if (conv != null) {
                (skill.isGlobalDefault && skill.id !in conv.disabledGlobalSkillIds) || skill.id in conv.enabledSkillIds
            } else {
                val draft = draftConfig.value
                (skill.isGlobalDefault && skill.id !in draft.disabledGlobalSkillIds) || skill.id in draft.enabledSkillIds
            }
            setSkillActiveInCurrentChatInternal(skill, !currentlyActive)
        }
    }

    private suspend fun setSkillActiveInCurrentChatInternal(skill: SkillDocument, active: Boolean) {
        val conv = activeConversationId.value?.let { vaultRepository.getConversation(it) }
        if (conv != null) {
            val nextEnabled = conv.enabledSkillIds.toMutableList()
            val nextDisabledGlobal = conv.disabledGlobalSkillIds.toMutableList()
            if (active) {
                nextDisabledGlobal.remove(skill.id)
                if (!skill.isGlobalDefault && skill.id !in nextEnabled) {
                    nextEnabled.add(skill.id)
                }
            } else {
                nextEnabled.remove(skill.id)
                if (skill.isGlobalDefault && skill.id !in nextDisabledGlobal) {
                    nextDisabledGlobal.add(skill.id)
                }
            }
            vaultRepository.updateConversation(
                conv.copy(
                    enabledSkillIds = nextEnabled,
                    disabledGlobalSkillIds = nextDisabledGlobal,
                ),
            )
        } else {
            val draft = draftConfig.value
            val nextEnabled = draft.enabledSkillIds.toMutableList()
            val nextDisabledGlobal = draft.disabledGlobalSkillIds.toMutableList()
            if (active) {
                nextDisabledGlobal.remove(skill.id)
                if (!skill.isGlobalDefault && skill.id !in nextEnabled) {
                    nextEnabled.add(skill.id)
                }
            } else {
                nextEnabled.remove(skill.id)
                if (skill.isGlobalDefault && skill.id !in nextDisabledGlobal) {
                    nextDisabledGlobal.add(skill.id)
                }
            }
            draftConfig.value = draft.copy(
                enabledSkillIds = nextEnabled,
                disabledGlobalSkillIds = nextDisabledGlobal,
            )
        }
    }

    fun stageOneShotSkill(skillId: String) {
        val current = stagedOneShotSkillIds.value
        if (skillId !in current) {
            stagedOneShotSkillIds.value = current + skillId
        }
    }

    fun removeStagedOneShotSkill(skillId: String) {
        stagedOneShotSkillIds.value = stagedOneShotSkillIds.value.filterNot { it == skillId }
    }

    fun importSkillsFromSafUri(uri: Uri) {
        viewModelScope.launch {
            exportManager.readRawFileFromSafUri(uri).fold(
                onSuccess = { (fileName, mimeType, bytes) ->
                    SkillMarkdownCodec.importFromBytes(
                        bytes = bytes,
                        fileName = fileName,
                        mimeType = mimeType,
                    ).fold(
                        onSuccess = { result ->
                            val existing = vaultRepository.getSkillsOnce().toMutableList()
                            val uniqueToSave = mutableListOf<SkillDocument>()
                            for (rawSkill in result.importedSkills) {
                                val uniqueSlug = SkillMarkdownCodec.ensureUniqueSlug(
                                    desiredSlug = rawSkill.slug,
                                    existingSkills = existing,
                                )
                                val finalized = rawSkill.copy(slug = uniqueSlug)
                                existing.add(finalized)
                                uniqueToSave.add(finalized)
                            }
                            vaultRepository.upsertSkills(uniqueToSave)
                            val count = uniqueToSave.size
                            val warningSuffix = if (result.warnings.isNotEmpty()) {
                                " (${result.warnings.size} skipped)"
                            } else {
                                ""
                            }
                            val message = if (count == 1) {
                                val only = uniqueToSave.first()
                                val refSuffix = if (only.bundledReferences.isNotEmpty()) {
                                    " + ${only.bundledReferences.size} ref(s)"
                                } else {
                                    ""
                                }
                                "Imported skill /${only.slug}$refSuffix$warningSuffix"
                            } else {
                                "Imported $count skills from ${result.sourceLabel}$warningSuffix"
                            }
                            showSnackbar(message)
                        },
                        onFailure = { err ->
                            showSnackbar(err.message ?: "Could not parse SKILL.md or ZIP skill pack")
                        },
                    )
                },
                onFailure = { err ->
                    showSnackbar("Failed to read skill file: ${err.message ?: "Access error"}")
                },
            )
        }
    }

    fun prepareSkillExport(
        skill: SkillDocument,
        onReady: (suggestedName: String, mimeType: String, content: String) -> Unit,
    ) {
        val markdown = SkillMarkdownCodec.toSkillMarkdown(skill)
        onReady(skill.suggestedFileName(), "text/markdown", markdown)
    }

    fun shareSkillMarkdownFile(
        skill: SkillDocument,
        onIntentReady: (Intent) -> Unit,
    ) {
        viewModelScope.launch {
            val markdown = SkillMarkdownCodec.toSkillMarkdown(skill)
            exportManager.createShareIntentForFile(
                fileName = skill.suggestedFileName(),
                mimeType = "text/markdown",
                content = markdown,
            ).fold(
                onSuccess = onIntentReady,
                onFailure = { err -> showSnackbar("Share failed: ${err.message}") },
            )
        }
    }

    // --- Autonomous Agent Studio, Long-Term Memory Vault & Custom REST Webhooks ---

    fun saveAgentProfile(
        profile: AgentProfile,
        activateInCurrentChat: Boolean = false,
        onSaved: ((AgentProfile) -> Unit)? = null,
    ) {
        val cleanName = profile.name.trim()
        if (cleanName.isBlank()) {
            showSnackbar("Agent name is required")
            return
        }
        viewModelScope.launch {
            val saved = profile.copy(
                name = cleanName.take(80),
                tagline = profile.tagline.trim().take(180),
                systemDirective = profile.systemDirective.trim(),
                maxAutonomousSteps = profile.maxAutonomousSteps.coerceIn(3, 25),
                updatedAt = System.currentTimeMillis(),
            )
            vaultRepository.upsertAgentProfile(saved)
            if (activateInCurrentChat) {
                attachAgentToCurrentChatInternal(saved)
            }
            onSaved?.invoke(saved)
            showSnackbar("Saved agent '${saved.name}'")
        }
    }

    fun deleteAgentProfile(agentId: String) {
        viewModelScope.launch {
            vaultRepository.deleteAgentProfile(agentId)
            if (draftConfig.value.activeAgentId == agentId) {
                draftConfig.value = draftConfig.value.copy(activeAgentId = null)
            }
            if (agentRunState.value.agentId == agentId) {
                agentRunState.value = AgentRunState()
            }
            showSnackbar("Agent profile deleted")
        }
    }

    fun activateAgentInCurrentChat(agent: AgentProfile) {
        viewModelScope.launch {
            attachAgentToCurrentChatInternal(agent)
            showSnackbar("Agent Mode active: ${agent.name}")
        }
    }

    private suspend fun attachAgentToCurrentChatInternal(agent: AgentProfile) {
        val allModels = vaultRepository.observeModels().first() +
            vaultRepository.getCustomLlmProvidersOnce().filter { it.isEnabled }.flatMap { it.models }
        val matchedModel = agent.preferredModelId.takeIf { it.isNotBlank() }?.let { targetId ->
            allModels.firstOrNull { it.id == targetId }
        }
        val conv = activeConversationId.value?.let { vaultRepository.getConversation(it) }
        if (conv != null) {
            vaultRepository.updateConversation(
                conv.copy(
                    activeAgentId = agent.id,
                    modelId = matchedModel?.id ?: conv.modelId,
                    providerId = matchedModel?.providerId?.ifBlank { "openrouter" } ?: conv.providerId,
                    contextWindowLimit = matchedModel?.contextLength?.coerceAtLeast(8_192) ?: conv.contextWindowLimit,
                    webSearchEnabled = agent.enableWebSearch,
                    personaId = agent.linkedPersonaId ?: conv.personaId,
                ),
            )
        } else {
            draftConfig.value = draftConfig.value.copy(
                activeAgentId = agent.id,
                modelId = matchedModel?.id ?: draftConfig.value.modelId,
                providerId = matchedModel?.providerId?.ifBlank { "openrouter" } ?: draftConfig.value.providerId,
                contextWindowLimit = matchedModel?.contextLength?.coerceAtLeast(8_192) ?: draftConfig.value.contextWindowLimit,
                webSearchEnabled = agent.enableWebSearch,
            )
        }
        if (!streamingState.value.isStreaming) {
            agentRunState.value = AgentRunState()
        }
    }

    fun detachAgentFromCurrentChat() {
        viewModelScope.launch {
            val conv = activeConversationId.value?.let { vaultRepository.getConversation(it) }
            if (conv != null) {
                vaultRepository.updateConversation(conv.copy(activeAgentId = null))
            } else {
                draftConfig.value = draftConfig.value.copy(activeAgentId = null)
            }
            if (!streamingState.value.isStreaming) {
                agentRunState.value = AgentRunState()
            }
            showSnackbar("Switched back to standard chat")
        }
    }

    fun pauseActiveAgentRun() {
        if (!agentRunState.value.isActiveRun) return
        isAgentPaused.value = true
        agentRunState.value = agentRunState.value.copy(
            status = AgentRunStatus.PAUSED,
            activeActionLabel = "Pausing after current action…",
        )
    }

    fun resumeActiveAgentRun(steeringNote: String = "") {
        val clean = steeringNote.trim()
        isAgentPaused.value = false
        agentRunState.value = agentRunState.value.copy(
            status = AgentRunStatus.RUNNING,
            queuedSteeringNote = clean,
            activeActionLabel = if (clean.isNotBlank()) "Applying guidance & resuming…" else "Resuming run…",
        )
        agentResumeDeferred?.complete(clean)
        agentResumeDeferred = null
    }

    fun stopActiveAgentRun() {
        stopStreaming()
    }

    fun dismissAgentRunBanner() {
        if (!agentRunState.value.isActiveRun) {
            agentRunState.value = AgentRunState()
        }
    }

    fun saveAgentMemory(entry: AgentMemoryEntry) {
        val cleanKey = entry.key.trim()
        val cleanContent = entry.content.trim()
        if (cleanKey.isBlank() || cleanContent.isBlank()) {
            showSnackbar("Memory key and content are required")
            return
        }
        viewModelScope.launch {
            val saved = entry.copy(
                key = cleanKey.take(120),
                content = cleanContent.take(4000),
                updatedAt = System.currentTimeMillis(),
            )
            vaultRepository.upsertAgentMemory(saved)
            showSnackbar("Saved encrypted memory '${saved.key}'")
        }
    }

    fun deleteAgentMemory(memoryId: String) {
        viewModelScope.launch {
            vaultRepository.deleteAgentMemory(memoryId)
            showSnackbar("Memory deleted")
        }
    }

    fun saveCustomWebhook(
        webhook: CustomWebhookTool,
        onSaved: ((CustomWebhookTool) -> Unit)? = null,
    ) {
        val cleanName = webhook.name.trim()
        val cleanUrl = webhook.urlTemplate.trim()
        if (cleanName.isBlank() || cleanUrl.isBlank()) {
            showSnackbar("Webhook name and URL template are required")
            return
        }
        viewModelScope.launch {
            val cleanSlug = webhook.slug.ifBlank { cleanName }
                .lowercase()
                .replace(Regex("[^a-z0-9_]+"), "_")
                .trim('_')
                .ifBlank { "webhook" }
            val saved = webhook.copy(
                name = cleanName.take(80),
                slug = cleanSlug.take(40),
                description = webhook.description.trim().take(320),
                httpMethod = webhook.normalizedMethod(),
                urlTemplate = cleanUrl,
                updatedAt = System.currentTimeMillis(),
            )
            vaultRepository.upsertCustomWebhook(saved)
            onSaved?.invoke(saved)
            showSnackbar("Saved webhook '${saved.name}'")
        }
    }

    fun deleteCustomWebhook(webhookId: String) {
        viewModelScope.launch {
            vaultRepository.deleteCustomWebhook(webhookId)
            if (lastWebhookTestResult.value?.first == webhookId) {
                lastWebhookTestResult.value = null
            }
            showSnackbar("Webhook deleted")
        }
    }

    fun toggleCustomWebhookEnabled(webhookId: String) {
        viewModelScope.launch {
            val target = vaultRepository.getCustomWebhooksOnce().firstOrNull { it.id == webhookId } ?: return@launch
            vaultRepository.upsertCustomWebhook(
                target.copy(isEnabled = !target.isEnabled, updatedAt = System.currentTimeMillis()),
            )
        }
    }

    fun testCustomWebhook(webhook: CustomWebhookTool, sampleArgs: Map<String, String>) {
        if (testingWebhookId.value != null) return
        viewModelScope.launch {
            testingWebhookId.value = webhook.id
            val vaultKeys = vaultRepository.getVaultApiKeysOnce()
            val result = customWebhookClient.execute(
                webhook = webhook,
                args = sampleArgs,
                vaultKeys = vaultKeys,
            )
            lastWebhookTestResult.value = webhook.id to result
            testingWebhookId.value = null
            showSnackbar(
                if (result.isSuccess) {
                    "Webhook OK (HTTP ${result.statusCode} • ${result.durationMs}ms)"
                } else {
                    "Webhook failed: ${result.errorMessage.ifBlank { "HTTP ${result.statusCode}" }}"
                },
            )
        }
    }

    fun clearWebhookTestResult() {
        lastWebhookTestResult.value = null
    }

    private suspend fun ensureActiveConversation(initialTitle: String = "New Conversation"): Conversation {
        val currentId = activeConversationId.value
        if (currentId != null) {
            vaultRepository.getConversation(currentId)?.let { return it }
        }
        val prefs = preferencesState.value
        val draft = draftConfig.value
        val folderId = draft.folderId ?: selectedFolderFilterId.value
        val folder = folderId?.let { id ->
            vaultRepository.observeFolders().first().firstOrNull { it.id == id }
        }
        val chosenModelId = draft.modelId
            ?: folder?.defaultModelId?.takeIf { it.isNotBlank() }
            ?: prefs.defaultModelId
        val created = vaultRepository.createConversation(
            modelId = chosenModelId,
            providerId = draft.providerId.ifBlank { "openrouter" },
            title = initialTitle.ifBlank { "New Conversation" },
            folderId = folderId,
            mcpToolsEnabled = draft.mcpToolsEnabled,
            fallbackModelIds = draft.fallbackModelIds,
            enabledSkillIds = draft.enabledSkillIds,
            disabledGlobalSkillIds = draft.disabledGlobalSkillIds,
            activeAgentId = draft.activeAgentId,
            systemPromptOverride = draft.systemPromptOverride,
            temperature = draft.temperature,
            topP = draft.topP,
            maxTokens = draft.maxTokens,
            contextWindowLimit = draft.contextWindowLimit,
            reasoningEffort = draft.reasoningEffort,
            webSearchEnabled = draft.webSearchEnabled ?: prefs.defaultWebSearchEnabled,
            webSearchMode = draft.webSearchMode ?: prefs.defaultWebSearchMode,
            webSearchEngine = draft.webSearchEngine ?: prefs.defaultWebSearchEngine,
            webMaxResults = draft.webMaxResults ?: prefs.defaultWebMaxResults,
            webMaxTotalResults = draft.webMaxTotalResults ?: prefs.defaultWebMaxTotalResults,
        )
        draftConfig.value = DraftConversationConfig()
        activeConversationId.value = created.id
        return created
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ChatViewModel(
                vaultRepository = container.vaultRepository,
                preferencesRepository = container.preferencesRepository,
                streamClient = container.streamClient,
                liveWebFetcher = container.liveWebFetcher,
                liveClockProvider = container.liveClockProvider,
                documentExtractor = container.documentExtractor,
                exportManager = container.exportManager,
                personaCardEngine = container.personaCardEngine,
                mcpClient = container.mcpClient,
                restMediaClient = container.restMediaClient,
                inlineMediaManager = container.inlineMediaManager,
                voiceEngineManager = container.voiceEngineManager,
                usageRepository = container.usageRepository,
                gitHubRepository = container.gitHubRepository,
                customWebhookClient = container.customWebhookClient,
            ) as T
        }
    }
}

private data class Tuple4<A, B, C, D>(
    val a: A,
    val b: B,
    val c: C,
    val d: D,
)

private data class Tuple5<A, B, C, D, E>(
    val a: A,
    val b: B,
    val c: C,
    val d: D,
    val e: E,
)
