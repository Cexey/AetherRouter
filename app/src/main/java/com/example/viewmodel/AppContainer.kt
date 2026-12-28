package com.example.viewmodel

import android.content.Context
import com.example.core.CryptoManager
import com.example.core.DocumentExtractor
import com.example.core.ExportManager
import com.example.core.LiveClockProvider
import com.example.core.PersonaCardEngine
import com.example.core.VoiceEngineManager
import com.example.data.local.AetherDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.repository.UsageRepository
import com.example.data.repository.VaultRepository
import com.example.network.GitHubRepository
import com.example.network.LiveWebFetcher
import com.example.network.McpJsonRpcClient
import com.example.network.OpenRouterNetworkFactory
import com.example.network.OpenRouterStreamClient

/**
 * Simple Constructor-Injection application container created once from applicationContext.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val cryptoManager: CryptoManager = CryptoManager()
    val liveClockProvider: LiveClockProvider = LiveClockProvider(appContext)
    val documentExtractor: DocumentExtractor = DocumentExtractor(appContext)
    val exportManager: ExportManager = ExportManager(appContext, cryptoManager)
    val personaCardEngine: PersonaCardEngine = PersonaCardEngine(appContext)
    val voiceEngineManager: VoiceEngineManager = VoiceEngineManager(appContext)
    val database: AetherDatabase = AetherDatabase.getInstance(appContext)
    val preferencesRepository: PreferencesRepository = PreferencesRepository(appContext, cryptoManager)

    val okHttpClient = OpenRouterNetworkFactory.createOkHttpClient()
    val inlineMediaManager = com.example.core.InlineMediaManager(appContext, okHttpClient)
    val openRouterApi = OpenRouterNetworkFactory.createApiService(okHttpClient)
    val streamClient = OpenRouterStreamClient(okHttpClient, documentExtractor, inlineMediaManager)
    val liveWebFetcher = LiveWebFetcher(okHttpClient)
    val mcpClient = McpJsonRpcClient(okHttpClient, inlineMediaManager)
    val restMediaClient = com.example.network.RestMediaConnectorClient(okHttpClient, inlineMediaManager)
    val customWebhookClient = com.example.network.CustomWebhookClient(okHttpClient)
    val usageRepository = UsageRepository(okHttpClient)
    val gitHubRepository = GitHubRepository(okHttpClient)

    val vaultRepository: VaultRepository = VaultRepository(
        database = database,
        cryptoManager = cryptoManager,
        apiService = openRouterApi,
    )

    /**
     * Wipes all volatile sensitive caches (decrypted search index, usage/activity snapshots,
     * active MCP session tokens, and GitHub repo/account listings) from memory when Biometric Vault Lock engages.
     */
    fun clearSensitiveMemoryCaches() {
        vaultRepository.searchIndex.clearMemoryCache()
        usageRepository.clearMemoryCache()
        gitHubRepository.clearMemoryCache()
        mcpClient.clearSessions()
    }
}
