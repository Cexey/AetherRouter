package com.example.network

import com.example.core.InlineMediaManager
import com.example.data.model.CustomLlmProvider
import com.example.data.model.InlineMediaAsset
import com.example.data.model.MediaAssetKind
import com.example.data.model.ModelInfo
import com.example.data.model.RestMediaConnector
import com.example.data.model.RestMediaKind
import com.example.data.model.VaultApiKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class RestMediaExecutionParams(
    val prompt: String,
    val negativePrompt: String = "",
    val modelOverride: String = "",
    val width: Int = 1024,
    val height: Int = 1024,
    val imageUrl: String = "",
    val durationSeconds: Int = 5,
)

data class RestMediaExecutionResult(
    val textSummary: String,
    val mediaAssets: List<InlineMediaAsset>,
    val rawResponseSnippet: String,
    val durationMs: Long,
)

/**
 * Universal, provider-agnostic network engine powering:
 * 1) Custom Async REST Job / Workflow Media Connectors (Submit -> Optional Poll -> Extract & Auto-Cache)
 * 2) Custom OpenAI-compatible provider `/models` sync
 * 3) Standard OpenAI-compatible `/images/generations` & `/images/edits`
 */
class RestMediaConnectorClient(
    private val okHttpClient: OkHttpClient,
    private val mediaManager: InlineMediaManager,
) {
    companion object {
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
        private const val MAX_JSON_BYTES = 2_000_000
    }

    /**
     * Executes any configured [RestMediaConnector] (sync or async submit + poll) and immediately
     * auto-caches returned media locally so temporary signed URLs never expire.
     */
    suspend fun executeConnector(
        connector: RestMediaConnector,
        params: RestMediaExecutionParams,
        vaultKeys: List<VaultApiKey>,
        onStatusUpdate: ((String) -> Unit)? = null,
    ): Result<RestMediaExecutionResult> = withContext(Dispatchers.IO) {
        runCatching {
            val startedAt = System.currentTimeMillis()
            val submitUrl = InlineMediaManager.validateRemoteNetworkUrl(
                connector.submitUrl,
                allowHttpLocalhost = true,
            ).getOrThrow()
            val authHeader = connector.resolveAuthHeader(vaultKeys)

            val renderedBody = renderJsonTemplate(connector.requestBodyTemplate, connector, params)
            // Verify rendered payload is valid JSON before sending
            val trimmedBody = renderedBody.trim()
            if (trimmedBody.startsWith("{")) {
                JSONObject(trimmedBody)
            } else if (trimmedBody.startsWith("[")) {
                JSONArray(trimmedBody)
            }

            onStatusUpdate?.invoke("Submitting to ${connector.name}…")
            val submitReq = Request.Builder()
                .url(submitUrl)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .apply {
                    if (authHeader != null) header(authHeader.first, authHeader.second)
                }
                .post(trimmedBody.toRequestBody(JSON_MEDIA))
                .build()

            val submitResponseText = awaitResponse(okHttpClient.newCall(submitReq)).use { res ->
                val body = res.body?.string().orEmpty().take(MAX_JSON_BYTES)
                if (!res.isSuccessful) {
                    throw IllegalStateException("HTTP ${res.code} from ${connector.name}: ${body.take(260)}")
                }
                body
            }

            val submitJson = runCatching { JSONObject(submitResponseText) }.getOrNull()
            val immediateAssets = extractAssetsFromPayload(
                rawText = submitResponseText,
                jsonObj = submitJson,
                outputPath = connector.outputMediaJsonPath,
                defaultKind = connector.mediaKind,
                sourceName = connector.name,
            )

            var finalRaw = submitResponseText
            var finalAssets = immediateAssets

            if (finalAssets.isEmpty() && connector.asyncPollingEnabled && submitJson != null) {
                val jobId = extractStringAtPath(submitJson, connector.jobIdJsonPath).orEmpty()
                val dynamicPollUrl = connector.pollUrlJsonPath.takeIf { it.isNotBlank() }
                    ?.let { extractStringAtPath(submitJson, it) }
                    ?.takeIf { it.startsWith("http", ignoreCase = true) }

                val pollUrl = when {
                    !dynamicPollUrl.isNullOrBlank() -> dynamicPollUrl
                    connector.pollUrlTemplate.isNotBlank() -> {
                        if (connector.pollUrlTemplate.contains("{{job_id}}") && jobId.isBlank()) {
                            throw IllegalStateException("Async job ID not found at '${connector.jobIdJsonPath}'")
                        }
                        connector.pollUrlTemplate.replace("{{job_id}}", jobId)
                    }
                    else -> ""
                }

                if (pollUrl.isNotBlank()) {
                    val safePollUrl = InlineMediaManager.validateRemoteNetworkUrl(
                        pollUrl,
                        allowHttpLocalhost = true,
                    ).getOrThrow()
                    val doneTokens = connector.doneStatusValues.split(',').map { it.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() }.toSet()
                    val failTokens = connector.failedStatusValues.split(',').map { it.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() }.toSet()
                    val deadline = startedAt + connector.maxPollTimeoutMs.coerceIn(15_000L, 600_000L)
                    val interval = connector.pollIntervalMs.coerceIn(1200L, 30_000L)

                    while (System.currentTimeMillis() < deadline) {
                        currentCoroutineContext().ensureActive()
                        delay(interval)
                        currentCoroutineContext().ensureActive()

                        val elapsedSec = ((System.currentTimeMillis() - startedAt) / 1000L).coerceAtLeast(1L)
                        val pollReq = Request.Builder()
                            .url(safePollUrl)
                            .header("Accept", "application/json")
                            .apply {
                                if (authHeader != null) header(authHeader.first, authHeader.second)
                            }
                            .get()
                            .build()

                        val pollText = awaitResponse(okHttpClient.newCall(pollReq)).use { res ->
                            val body = res.body?.string().orEmpty().take(MAX_JSON_BYTES)
                            if (!res.isSuccessful && res.code != 202) {
                                throw IllegalStateException("Poll HTTP ${res.code} from ${connector.name}: ${body.take(240)}")
                            }
                            body
                        }

                        finalRaw = pollText
                        val pollJson = runCatching { JSONObject(pollText) }.getOrNull()
                        val statusStr = pollJson?.let { extractStringAtPath(it, connector.statusJsonPath) }
                            ?.lowercase(Locale.US)
                            .orEmpty()

                        if (statusStr.isNotBlank()) {
                            onStatusUpdate?.invoke("Polling ${connector.name} • $statusStr (${elapsedSec}s)…")
                        } else {
                            onStatusUpdate?.invoke("Polling ${connector.name} (${elapsedSec}s)…")
                        }

                        if (statusStr in failTokens) {
                            throw IllegalStateException("${connector.name} job $statusStr: ${pollText.take(240)}")
                        }

                        val polledAssets = extractAssetsFromPayload(
                            rawText = pollText,
                            jsonObj = pollJson,
                            outputPath = connector.outputMediaJsonPath,
                            defaultKind = connector.mediaKind,
                            sourceName = connector.name,
                        )
                        if (polledAssets.isNotEmpty() && (statusStr.isEmpty() || statusStr in doneTokens)) {
                            finalAssets = polledAssets
                            break
                        }
                        if (statusStr in doneTokens) {
                            finalAssets = polledAssets
                            break
                        }
                    }

                    if (finalAssets.isEmpty() && System.currentTimeMillis() >= deadline) {
                        throw IllegalStateException("Timed out waiting for ${connector.name} after ${connector.maxPollTimeoutMs / 1000L}s")
                    }
                }
            }

            // Immediately auto-cache every returned media URL locally so expiring signed links never break
            onStatusUpdate?.invoke("Caching ${finalAssets.size.coerceAtLeast(1)} creation(s) locally…")
            val cachedAssets = finalAssets.map { asset ->
                mediaManager.autoCacheAssetLocally(asset, authHeader)
            }

            val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
            val summary = if (cachedAssets.isNotEmpty()) {
                buildString {
                    append("${connector.name} generated ${cachedAssets.size} media item(s):\n")
                    cachedAssets.forEachIndexed { idx, a ->
                        append("${idx + 1}. [${a.kind.name}] ${a.title}")
                        if (a.url.isNotBlank()) append(" (${a.url})")
                        append("\n")
                    }
                }.trim()
            } else {
                finalRaw.take(4000)
            }

            RestMediaExecutionResult(
                textSummary = summary,
                mediaAssets = cachedAssets,
                rawResponseSnippet = finalRaw.take(6000),
                durationMs = elapsed,
            )
        }
    }

    /**
     * Fetches models from any OpenAI-compatible `GET {baseUrl}/models` endpoint.
     */
    suspend fun syncCustomProviderModels(
        provider: CustomLlmProvider,
        vaultKeys: List<VaultApiKey>,
    ): Result<List<ModelInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            val base = InlineMediaManager.validateRemoteNetworkUrl(
                provider.normalizedBaseUrl(),
                allowHttpLocalhost = true,
            ).getOrThrow()
            val modelsUrl = if (base.endsWith("/models")) base else "$base/models"
            val apiKey = provider.resolveApiKey(vaultKeys)

            val req = Request.Builder()
                .url(modelsUrl)
                .header("Accept", "application/json")
                .apply {
                    if (apiKey.isNotBlank()) header("Authorization", "Bearer $apiKey")
                }
                .get()
                .build()

            awaitResponse(okHttpClient.newCall(req)).use { res ->
                val raw = res.body?.string().orEmpty().take(MAX_JSON_BYTES)
                if (!res.isSuccessful) {
                    throw IllegalStateException("HTTP ${res.code} syncing ${provider.name}: ${raw.take(220)}")
                }
                val root = JSONObject(raw.ifBlank { "{}" })
                val arr = root.optJSONArray("data") ?: root.optJSONArray("models") ?: JSONArray()
                val now = System.currentTimeMillis()
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val id = obj.optString("id").ifBlank { obj.optString("name") }.trim()
                        if (id.isEmpty()) continue
                        val lower = id.lowercase(Locale.US)
                        val isImg = lower.contains("dall-e") || lower.contains("image") ||
                            lower.contains("flux") || lower.contains("sdxl") || lower.contains("imagen")
                        add(
                            ModelInfo(
                                id = id,
                                name = obj.optString("name").ifBlank { id.substringAfterLast('/') },
                                company = obj.optString("owned_by").ifBlank { provider.name },
                                providerId = provider.id,
                                providerName = provider.name,
                                description = obj.optString("description", ""),
                                contextLength = obj.optInt("context_length", obj.optInt("max_model_len", 128_000)),
                                supportsVision = true,
                                supportsReasoning = lower.contains("r1") || lower.contains("o1") || lower.contains("o3") || lower.contains("think"),
                                supportsTools = !isImg,
                                supportsImageOutput = isImg,
                                fetchedAt = now,
                            ),
                        )
                    }
                }
            }
        }
    }

    /**
     * Standard OpenAI-compatible `POST {baseUrl}/images/generations` call.
     */
    suspend fun generateOpenAiCompatibleImage(
        provider: CustomLlmProvider,
        modelId: String,
        prompt: String,
        size: String = "1024x1024",
        vaultKeys: List<VaultApiKey>,
    ): Result<List<InlineMediaAsset>> = withContext(Dispatchers.IO) {
        runCatching {
            val base = InlineMediaManager.validateRemoteNetworkUrl(
                provider.normalizedBaseUrl(),
                allowHttpLocalhost = true,
            ).getOrThrow()
            val url = if (base.endsWith("/images/generations")) base else "$base/images/generations"
            val apiKey = provider.resolveApiKey(vaultKeys)

            val payload = JSONObject().apply {
                if (modelId.isNotBlank()) put("model", modelId)
                put("prompt", prompt)
                put("n", 1)
                put("size", size)
            }

            val req = Request.Builder()
                .url(url)
                .header("Content-Type", "application/json")
                .apply {
                    if (apiKey.isNotBlank()) header("Authorization", "Bearer $apiKey")
                }
                .post(payload.toString().toRequestBody(JSON_MEDIA))
                .build()

            val raw = awaitResponse(okHttpClient.newCall(req)).use { res ->
                val text = res.body?.string().orEmpty().take(MAX_JSON_BYTES * 4)
                if (!res.isSuccessful) {
                    throw IllegalStateException("HTTP ${res.code} from ${provider.name}: ${text.take(260)}")
                }
                text
            }

            val assets = parseOpenAiImageResponse(raw, "${provider.name} • $modelId")
            assets.map { mediaManager.autoCacheAssetLocally(it) }
        }
    }

    /**
     * Standard OpenAI-compatible `POST {baseUrl}/images/edits` multipart image editing call.
     */
    suspend fun editOpenAiCompatibleImage(
        provider: CustomLlmProvider,
        modelId: String,
        sourceImageFile: File,
        prompt: String,
        size: String = "1024x1024",
        vaultKeys: List<VaultApiKey>,
    ): Result<List<InlineMediaAsset>> = withContext(Dispatchers.IO) {
        runCatching {
            val base = InlineMediaManager.validateRemoteNetworkUrl(
                provider.normalizedBaseUrl(),
                allowHttpLocalhost = true,
            ).getOrThrow()
            val url = if (base.endsWith("/images/edits")) base else "$base/images/edits"
            val apiKey = provider.resolveApiKey(vaultKeys)

            val multipart = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "image",
                    sourceImageFile.name,
                    sourceImageFile.asRequestBody("image/png".toMediaType()),
                )
                .addFormDataPart("prompt", prompt)
                .addFormDataPart("size", size)
                .apply {
                    if (modelId.isNotBlank()) addFormDataPart("model", modelId)
                }
                .build()

            val req = Request.Builder()
                .url(url)
                .apply {
                    if (apiKey.isNotBlank()) header("Authorization", "Bearer $apiKey")
                }
                .post(multipart)
                .build()

            val raw = awaitResponse(okHttpClient.newCall(req)).use { res ->
                val text = res.body?.string().orEmpty().take(MAX_JSON_BYTES * 4)
                if (!res.isSuccessful) {
                    throw IllegalStateException("HTTP ${res.code} from ${provider.name}: ${text.take(260)}")
                }
                text
            }

            val assets = parseOpenAiImageResponse(raw, "${provider.name} • Edit")
            assets.map { mediaManager.autoCacheAssetLocally(it) }
        }
    }

    private fun parseOpenAiImageResponse(raw: String, sourceName: String): List<InlineMediaAsset> {
        val root = JSONObject(raw.ifBlank { "{}" })
        val dataArr = root.optJSONArray("data") ?: return emptyList()
        return buildList {
            for (i in 0 until dataArr.length()) {
                val item = dataArr.optJSONObject(i) ?: continue
                val b64 = item.optString("b64_json").trim()
                val url = item.optString("url").trim()
                if (b64.isNotBlank()) {
                    mediaManager.cacheBase64Media(b64, "image/png", sourceName)?.let { add(it) }
                } else if (url.isNotBlank() && InlineMediaManager.isSafeHttpUrl(url)) {
                    add(
                        InlineMediaAsset(
                            id = UUID.randomUUID().toString(),
                            url = url,
                            kind = MediaAssetKind.IMAGE,
                            mimeType = InlineMediaManager.inferMimeType(url, MediaAssetKind.IMAGE),
                            title = InlineMediaManager.inferFileName(url, MediaAssetKind.IMAGE),
                            sourceToolName = sourceName,
                        ),
                    )
                }
            }
        }
    }

    private fun renderJsonTemplate(
        template: String,
        connector: RestMediaConnector,
        params: RestMediaExecutionParams,
    ): String {
        val effectiveModel = params.modelOverride.ifBlank { connector.defaultModel }
        fun esc(v: String): String = JSONObject.quote(v).removeSurrounding("\"")
        return template
            .replace("{{prompt}}", esc(params.prompt))
            .replace("{{negative_prompt}}", esc(params.negativePrompt))
            .replace("{{model}}", esc(effectiveModel))
            .replace("{{width}}", params.width.coerceIn(256, 4096).toString())
            .replace("{{height}}", params.height.coerceIn(256, 4096).toString())
            .replace("{{image_url}}", esc(params.imageUrl))
            .replace("{{duration}}", params.durationSeconds.coerceIn(1, 60).toString())
    }

    private fun extractAssetsFromPayload(
        rawText: String,
        jsonObj: JSONObject?,
        outputPath: String,
        defaultKind: RestMediaKind,
        sourceName: String,
    ): List<InlineMediaAsset> {
        val seen = LinkedHashSet<String>()
        val results = mutableListOf<InlineMediaAsset>()
        val fallbackKind = if (defaultKind == RestMediaKind.VIDEO) MediaAssetKind.VIDEO else MediaAssetKind.IMAGE

        fun addCandidate(value: String) {
            val clean = value.trim()
            if (clean.isEmpty()) return
            if (clean.startsWith("data:image/", ignoreCase = true) || clean.startsWith("data:video/", ignoreCase = true)) {
                val mime = clean.substringAfter("data:").substringBefore(';', "image/png")
                if (seen.add(clean.take(64))) {
                    mediaManager.cacheBase64Media(clean, mime, sourceName)?.let { results.add(it) }
                }
            } else if (InlineMediaManager.isSafeHttpUrl(clean) && seen.add(clean)) {
                val kind = InlineMediaManager.classifyUrlKind(clean) ?: fallbackKind
                results.add(
                    InlineMediaAsset(
                        id = UUID.randomUUID().toString(),
                        url = clean,
                        kind = kind,
                        mimeType = InlineMediaManager.inferMimeType(clean, kind),
                        title = InlineMediaManager.inferFileName(clean, kind),
                        sourceToolName = sourceName,
                    ),
                )
            }
        }

        // 1) Explicit user-specified dot-path (supports wildcards like steps[].output.blobs[].url)
        if (jsonObj != null && outputPath.isNotBlank()) {
            extractValuesAtPath(jsonObj, outputPath).forEach { v ->
                if (v is String) addCandidate(v)
            }
        }

        // 2) Smart recursive scan for media URLs, blob URLs, and base64 image/video fields
        if (results.isEmpty() && jsonObj != null) {
            scanJsonForMedia(jsonObj, ::addCandidate)
        }

        // 3) Fallback regex scan on raw payload
        if (results.isEmpty()) {
            InlineMediaManager.extractMediaUrlsFromText(rawText, sourceName).forEach { asset ->
                if (seen.add(asset.url)) results.add(asset)
            }
        }

        return results
    }

    private fun scanJsonForMedia(node: Any?, onFound: (String) -> Unit) {
        when (node) {
            is JSONObject -> {
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = node.opt(k)
                    val lowerKey = k.lowercase(Locale.US)
                    if (v is String) {
                        val looksMediaKey = lowerKey == "url" || lowerKey == "image_url" ||
                            lowerKey == "video_url" || lowerKey == "output" || lowerKey == "uri" ||
                            lowerKey == "bloburl" || lowerKey == "b64_json" || lowerKey == "image" || lowerKey == "video"
                        if (looksMediaKey && InlineMediaManager.isSafeHttpUrl(v)) {
                            // Ignore obvious polling/status endpoints
                            val lv = v.lowercase(Locale.US)
                            val isStatusEndpoint = (lowerKey.contains("status") || lowerKey.contains("poll") ||
                                lowerKey == "get" || lowerKey == "cancel") ||
                                (lv.contains("/workflows/") && !lv.contains("blob"))
                            if (!isStatusEndpoint) {
                                onFound(v)
                            }
                        } else if (v.startsWith("data:image/", ignoreCase = true) || v.startsWith("data:video/", ignoreCase = true)) {
                            onFound(v)
                        } else if (lowerKey == "b64_json" && v.length > 200) {
                            onFound("data:image/png;base64,$v")
                        }
                    } else {
                        scanJsonForMedia(v, onFound)
                    }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val item = node.opt(i)
                    if (item is String && InlineMediaManager.isSafeHttpUrl(item)) {
                        if (InlineMediaManager.classifyUrlKind(item) != null) {
                            onFound(item)
                        }
                    } else {
                        scanJsonForMedia(item, onFound)
                    }
                }
            }
        }
    }

    private fun extractStringAtPath(root: JSONObject, path: String): String? {
        if (path.isBlank()) return null
        return extractValuesAtPath(root, path)
            .firstOrNull { it != null && it !is JSONObject && it !is JSONArray }
            ?.toString()
            ?.takeIf { it.isNotBlank() && it != "null" }
    }

    private fun extractValuesAtPath(root: Any?, path: String): List<Any> {
        val segments = path.split('.').map { it.trim() }.filter { it.isNotEmpty() }
        var current: List<Any> = listOfNotNull(root)
        for (seg in segments) {
            val next = mutableListOf<Any>()
            val isWildcardArray = seg.endsWith("[]")
            val key = seg.removeSuffix("[]")
            val indexMatch = Regex("""^(.+)\[(\d+)\]$""").find(key)
            for (node in current) {
                when {
                    indexMatch != null && node is JSONObject -> {
                        val arrKey = indexMatch.groupValues[1]
                        val idx = indexMatch.groupValues[2].toIntOrNull() ?: -1
                        val arr = node.optJSONArray(arrKey)
                        if (arr != null && idx in 0 until arr.length()) {
                            arr.opt(idx)?.let { next.add(it) }
                        }
                    }
                    isWildcardArray && node is JSONObject -> {
                        val arr = node.optJSONArray(key)
                        if (arr != null) {
                            for (i in 0 until arr.length()) {
                                arr.opt(i)?.let { next.add(it) }
                            }
                        }
                    }
                    node is JSONObject -> {
                        val child = node.opt(key)
                        if (child != null && child != JSONObject.NULL) {
                            next.add(child)
                        }
                    }
                    node is JSONArray -> {
                        val idx = key.toIntOrNull()
                        if (idx != null && idx in 0 until node.length()) {
                            node.opt(idx)?.let { next.add(it) }
                        } else {
                            for (i in 0 until node.length()) {
                                val item = node.opt(i)
                                if (item is JSONObject) {
                                    val child = item.opt(key)
                                    if (child != null && child != JSONObject.NULL) next.add(child)
                                }
                            }
                        }
                    }
                }
            }
            current = next
            if (current.isEmpty()) break
        }
        return current
    }

    private suspend fun awaitResponse(call: Call): Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { runCatching { call.cancel() } }
        call.enqueue(
            object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    if (cont.isActive) cont.resume(response) else response.close()
                }
            },
        )
    }
}
