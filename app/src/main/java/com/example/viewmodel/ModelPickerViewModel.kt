package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.PreferencesRepository
import com.example.data.model.CustomLlmProvider
import com.example.data.model.ModelInfo
import com.example.data.model.ModelPickerMemory
import com.example.data.model.ModelSortMode
import com.example.data.repository.VaultRepository
import com.example.network.RestMediaConnectorClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ModelProviderTab(
    val id: String, // "all" | "openrouter" | customProvider.id
    val label: String,
    val modelCount: Int,
    val isCustom: Boolean = false,
)

sealed interface ModelPickerRow {
    val key: String

    data class CompanyHeader(
        val company: String,
        val count: Int,
    ) : ModelPickerRow {
        override val key: String = "header_$company"
    }

    data class ModelCard(
        val model: ModelInfo,
    ) : ModelPickerRow {
        override val key: String = "model_${model.providerId}_${model.id}"
    }
}

data class ModelPickerUiState(
    val memory: ModelPickerMemory = ModelPickerMemory(),
    val isMemoryHydrated: Boolean = false,
    val providerTabs: List<ModelProviderTab> = emptyList(),
    val selectedProviderId: String = "openrouter",
    val customProviders: List<CustomLlmProvider> = emptyList(),
    val rows: List<ModelPickerRow> = emptyList(),
    val companies: List<String> = emptyList(),
    val totalModels: Int = 0,
    val filteredModels: Int = 0,
    val isRefreshing: Boolean = false,
    val statusMessage: String? = null,
)

class ModelPickerViewModel(
    private val vaultRepository: VaultRepository,
    private val preferencesRepository: PreferencesRepository,
    private val restMediaClient: RestMediaConnectorClient,
) : ViewModel() {

    private val isRefreshing = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)
    private val isHydrated = MutableStateFlow(false)
    private val selectedProviderId = MutableStateFlow("openrouter")

    init {
        viewModelScope.launch {
            vaultRepository.ensureStarterModelsSeeded()
        }
        viewModelScope.launch {
            preferencesRepository.modelPickerMemory.collect {
                if (!isHydrated.value) {
                    isHydrated.value = true
                }
            }
        }
    }

    private data class PickerExtras(
        val hydrated: Boolean,
        val refreshing: Boolean,
        val message: String?,
        val selectedProvider: String,
    )

    val uiState: StateFlow<ModelPickerUiState> = combine(
        vaultRepository.observeModels(),
        vaultRepository.observeCustomLlmProviders(),
        preferencesRepository.modelPickerMemory,
        combine(isHydrated, isRefreshing, statusMessage, selectedProviderId) { h, r, m, p ->
            PickerExtras(h, r, m, p)
        },
    ) { openRouterModels, customProviders, memory, extras ->
        val enabledCustom = customProviders.filter { it.isEnabled }
        val customModels = enabledCustom.flatMap { it.models }
        val allModels = openRouterModels + customModels

        val validTabIds = setOf("all", "openrouter") + enabledCustom.map { it.id }.toSet()
        val effectiveProviderId = if (extras.selectedProvider in validTabIds) extras.selectedProvider else "openrouter"

        val providerTabs = buildList {
            if (enabledCustom.isNotEmpty()) {
                add(ModelProviderTab(id = "all", label = "All", modelCount = allModels.size, isCustom = false))
            }
            add(ModelProviderTab(id = "openrouter", label = "OpenRouter", modelCount = openRouterModels.size, isCustom = false))
            enabledCustom.forEach { p ->
                add(ModelProviderTab(id = p.id, label = p.name, modelCount = p.models.size, isCustom = true))
            }
        }

        val scopedModels = when (effectiveProviderId) {
            "all" -> allModels
            "openrouter" -> openRouterModels
            else -> enabledCustom.firstOrNull { it.id == effectiveProviderId }?.models.orEmpty()
        }

        val companies = scopedModels.map { it.company }.distinct().sorted()
        val query = memory.searchQuery.trim().lowercase()

        val filtered = scopedModels.filter { m ->
            val matchesQuery = query.isEmpty() ||
                m.name.lowercase().contains(query) ||
                m.id.lowercase().contains(query) ||
                m.company.lowercase().contains(query) ||
                m.providerName.lowercase().contains(query) ||
                m.description.lowercase().contains(query)

            val matchesCompany = memory.selectedCompany.isEmpty() ||
                m.company.equals(memory.selectedCompany, ignoreCase = true)
            val matchesFav = !memory.filterFavorites || m.isFavorite
            val matchesVision = !memory.filterVision || m.supportsVision
            val matchesReasoning = !memory.filterReasoning || m.supportsReasoning
            val matchesFree = !memory.filterFree || m.isFree
            val matchesTools = !memory.filterTools || m.supportsTools

            matchesQuery && matchesCompany && matchesFav && matchesVision &&
                matchesReasoning && matchesFree && matchesTools
        }

        val sorted: List<ModelInfo> = when (memory.sortMode) {
            ModelSortMode.A_Z -> {
                if (memory.sortAscending) {
                    filtered.sortedBy { it.name.lowercase() }
                } else {
                    filtered.sortedByDescending { it.name.lowercase() }
                }
            }
            ModelSortMode.COMPANY -> {
                if (memory.sortAscending) {
                    filtered.sortedWith(
                        compareBy<ModelInfo> { it.company.lowercase() }
                            .thenByDescending { it.createdEpochSeconds }
                            .thenBy { it.name.lowercase() },
                    )
                } else {
                    filtered.sortedWith(
                        compareByDescending<ModelInfo> { it.company.lowercase() }
                            .thenByDescending { it.createdEpochSeconds }
                            .thenBy { it.name.lowercase() },
                    )
                }
            }
            ModelSortMode.RELEASE_DATE -> {
                if (memory.sortAscending) {
                    filtered.sortedWith(
                        compareBy<ModelInfo> { if (it.createdEpochSeconds <= 0L) Long.MAX_VALUE else it.createdEpochSeconds }
                            .thenBy { it.name.lowercase() },
                    )
                } else {
                    filtered.sortedWith(
                        compareByDescending<ModelInfo> { it.createdEpochSeconds }
                            .thenBy { it.name.lowercase() },
                    )
                }
            }
        }

        val rows = buildList {
            if (memory.sortMode == ModelSortMode.COMPANY) {
                val grouped = sorted.groupBy { it.company }
                for ((company, list) in grouped) {
                    add(ModelPickerRow.CompanyHeader(company = company, count = list.size))
                    list.forEach { add(ModelPickerRow.ModelCard(it)) }
                }
            } else {
                sorted.forEach { add(ModelPickerRow.ModelCard(it)) }
            }
        }

        ModelPickerUiState(
            memory = memory,
            isMemoryHydrated = extras.hydrated,
            providerTabs = providerTabs,
            selectedProviderId = effectiveProviderId,
            customProviders = enabledCustom,
            rows = rows,
            companies = companies,
            totalModels = scopedModels.size,
            filteredModels = sorted.size,
            isRefreshing = extras.refreshing,
            statusMessage = extras.message,
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ModelPickerUiState(),
        )

    fun selectProviderTab(providerId: String) {
        selectedProviderId.value = providerId
    }

    fun updateSearchQuery(query: String) {
        viewModelScope.launch {
            preferencesRepository.updateModelPickerMemory {
                it.copy(searchQuery = query, scrollIndex = 0, scrollOffset = 0)
            }
        }
    }

    fun selectSortMode(mode: ModelSortMode) {
        viewModelScope.launch {
            preferencesRepository.updateModelPickerMemory { current ->
                if (current.sortMode == mode) {
                    current.copy(sortAscending = !current.sortAscending)
                } else {
                    val defaultAsc = mode != ModelSortMode.RELEASE_DATE
                    current.copy(
                        sortMode = mode,
                        sortAscending = defaultAsc,
                        scrollIndex = 0,
                        scrollOffset = 0,
                    )
                }
            }
        }
    }

    fun toggleSortDirection() {
        viewModelScope.launch {
            preferencesRepository.updateModelPickerMemory {
                it.copy(sortAscending = !it.sortAscending)
            }
        }
    }

    fun selectCompanyFilter(company: String) {
        viewModelScope.launch {
            preferencesRepository.updateModelPickerMemory { current ->
                val next = if (current.selectedCompany == company) "" else company
                current.copy(selectedCompany = next, scrollIndex = 0, scrollOffset = 0)
            }
        }
    }

    fun toggleFilterFavorites() = updateFilter { it.copy(filterFavorites = !it.filterFavorites) }
    fun toggleFilterVision() = updateFilter { it.copy(filterVision = !it.filterVision) }
    fun toggleFilterReasoning() = updateFilter { it.copy(filterReasoning = !it.filterReasoning) }
    fun toggleFilterFree() = updateFilter { it.copy(filterFree = !it.filterFree) }
    fun toggleFilterTools() = updateFilter { it.copy(filterTools = !it.filterTools) }

    private fun updateFilter(block: (ModelPickerMemory) -> ModelPickerMemory) {
        viewModelScope.launch {
            preferencesRepository.updateModelPickerMemory { current ->
                block(current).copy(scrollIndex = 0, scrollOffset = 0)
            }
        }
    }

    fun clearFiltersAndSearch() {
        viewModelScope.launch {
            preferencesRepository.updateModelPickerMemory { current ->
                current.copy(
                    searchQuery = "",
                    selectedCompany = "",
                    filterFavorites = false,
                    filterVision = false,
                    filterReasoning = false,
                    filterFree = false,
                    filterTools = false,
                    scrollIndex = 0,
                    scrollOffset = 0,
                )
            }
        }
    }

    fun saveScrollPosition(index: Int, offset: Int) {
        viewModelScope.launch {
            preferencesRepository.saveModelPickerScroll(index, offset)
        }
    }

    fun toggleModelFavorite(modelId: String, currentlyFavorite: Boolean) {
        viewModelScope.launch {
            vaultRepository.toggleModelFavorite(modelId, !currentlyFavorite)
        }
    }

    fun refreshCatalogFromOpenRouter() {
        if (isRefreshing.value) return
        val tabId = selectedProviderId.value
        viewModelScope.launch {
            isRefreshing.value = true
            statusMessage.value = null
            if (tabId == "openrouter" || tabId == "all") {
                val key = preferencesRepository.getDecryptedApiKey()
                val result = vaultRepository.refreshModelsFromOpenRouter(key)
                result.onSuccess { count ->
                    statusMessage.value = "Synced $count live models from OpenRouter"
                }.onFailure { err ->
                    statusMessage.value = "Could not sync catalog: ${err.message ?: "Offline"}"
                }
            } else {
                val provider = vaultRepository.getCustomLlmProvidersOnce().firstOrNull { it.id == tabId }
                if (provider != null) {
                    val keys = vaultRepository.getVaultApiKeysOnce()
                    val res = restMediaClient.syncCustomProviderModels(provider, keys)
                    res.onSuccess { fetched ->
                        val merged = (fetched + provider.models.filter { existing -> fetched.none { it.id == existing.id } })
                        vaultRepository.upsertCustomLlmProvider(
                            provider.copy(models = merged, lastSyncedAt = System.currentTimeMillis()),
                        )
                        statusMessage.value = "Synced ${fetched.size} model(s) from ${provider.name}"
                    }.onFailure { err ->
                        statusMessage.value = "Sync failed for ${provider.name}: ${err.message}"
                    }
                }
            }
            isRefreshing.value = false
        }
    }

    fun addManualModelToCustomProvider(
        providerId: String,
        modelId: String,
        displayName: String,
        supportsImageOutput: Boolean = false,
    ) {
        val cleanId = modelId.trim()
        if (cleanId.isEmpty()) return
        viewModelScope.launch {
            val provider = vaultRepository.getCustomLlmProvidersOnce().firstOrNull { it.id == providerId } ?: return@launch
            val newModel = ModelInfo(
                id = cleanId,
                name = displayName.trim().ifBlank { cleanId },
                company = provider.name,
                providerId = provider.id,
                providerName = provider.name,
                supportsVision = true,
                supportsTools = !supportsImageOutput,
                supportsImageOutput = supportsImageOutput,
                fetchedAt = System.currentTimeMillis(),
            )
            val updated = provider.models.filterNot { it.id == cleanId } + newModel
            vaultRepository.upsertCustomLlmProvider(provider.copy(models = updated))
            statusMessage.value = "Added $cleanId to ${provider.name}"
        }
    }

    fun clearStatusMessage() {
        statusMessage.value = null
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ModelPickerViewModel(
                vaultRepository = container.vaultRepository,
                preferencesRepository = container.preferencesRepository,
                restMediaClient = container.restMediaClient,
            ) as T
        }
    }
}
