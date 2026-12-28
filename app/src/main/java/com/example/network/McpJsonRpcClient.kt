package com.example.network

import com.example.BuildConfig
import com.example.core.InlineMediaManager
import com.example.data.model.InlineMediaAsset
import com.example.data.model.McpPromptArgument
import com.example.data.model.McpPromptDef
import com.example.data.model.McpServerConfig
import com.example.data.model.McpServerHealthResult
import com.example.data.model.McpToolDef
import com.example.data.model.MediaAssetKind
import com.example.data.model.PendingMcpToolConfirmation
import com.example.data.model.VaultApiKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.InetAddress
import java.net.URI
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class McpToolCallResult(
    val textOutput: String,
    val mediaAssets: List<InlineMediaAsset> = emptyList(),
    val isError: Boolean = false,
)

/**
 * Universal Streamable HTTP (MCP 2025-03-26) JSON-RPC 2.0 client over OkHttp.
 *
 * Works with any standards-compliant remote or local MCP server:
 * - `initialize` + `notifications/initialized` handshake with `Mcp-Session-Id` caching
 * - `tools/list` discovery (including cursor pagination & tool annotations)
 * - `tools/call` execution with cooperative OkHttp cancellation and SSE/JSON dual parsing
 * - Universal image/video URL and base64/resource media extraction
 */
class McpJsonRpcClient(
    private val okHttpClient: OkHttpClient,
    private val mediaManager: InlineMediaManager,
) {
    companion object {
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
        private const val PROTOCOL_VERSION = "2025-03-26"
        private const val MAX_RESPONSE_BYTES = 2_000_000
        private const val MAX_PAGINATION_PAGES = 10

        private val PAID_OR_MEDIA_KEYWORDS = listOf(
            "generate", "image", "video", "render", "animate", "upscale",
            "txt2img", "img2img", "txt2vid", "img2vid", "inpaint", "outpaint",
            "diffusion", "workflow", "predict", "synthesize", "audio", "speech",
            "music", "voice", "deploy", "gpu", "run_model", "create_video",
            "create_image", "edit_image", "media", "charge", "purchase", "billing",
            "credit", "cost", "pay", "publish",
        )

        private val COST_REGEX = Regex(
            """(\$\s*\d+(?:\.\d{1,4})?|\d+(?:\.\d{1,4})?\s*(?:usd|credits?|cents?))""",
            RegexOption.IGNORE_CASE,
        )
    }

    private val requestId = AtomicInteger(1)
    private val sessionCache = ConcurrentHashMap<String, String>()

    fun clearSessions() {
        sessionCache.clear()
    }

    fun clearSessionForServer(serverId: String) {
        sessionCache.remove(serverId)
    }

    fun validateEndpointUrl(rawUrl: String): Result<String> = runCatching {
        val clean = rawUrl.trim()
        val uri = URI(clean)
        val scheme = uri.scheme?.lowercase(Locale.US) ?: throw IllegalArgumentException("Missing URL scheme")
        val host = uri.host?.lowercase(Locale.US) ?: throw IllegalArgumentException("Missing host")

        val isLoopback = host == "localhost" || host == "127.0.0.1" || host == "::1"
        if (scheme != "https" && !(scheme == "http" && isLoopback)) {
            throw IllegalArgumentException("MCP endpoints must use HTTPS (or local http://localhost)")
        }
        if (!isLoopback) {
            val addresses = runCatching { InetAddress.getAllByName(host) }.getOrNull()
            if (addresses != null && addresses.any { it.isLinkLocalAddress || it.isMulticastAddress || it.isAnyLocalAddress }) {
                throw IllegalArgumentException("Blocked restricted link-local or metadata host")
            }
        }
        clean
    }

    suspend fun initializeSession(
        server: McpServerConfig,
        vaultKeys: List<VaultApiKey>,
    ): Result<String?> = withContext(Dispatchers.IO) {
        runCatching {
            val endpoint = validateEndpointUrl(server.endpointUrl).getOrThrow()
            val authHeader = server.resolveAuthHeader(vaultKeys)
            val initId = requestId.getAndIncrement()
            val initBody = JSONObject().apply {
                put("jsonrpc", "2.0")
                put("id", initId)
                put("method", "initialize")
                put(
                    "params",
                    JSONObject().apply {
                        put("protocolVersion", PROTOCOL_VERSION)
                        put("capabilities", JSONObject())
                        put(
                            "clientInfo",
                            JSONObject().apply {
                                put("name", "AetherRouter")
                                put("version", BuildConfig.VERSION_NAME)
                            },
                        )
                    },
                )
            }
            val (_, newSessionId) = executeRpc(
                endpoint = endpoint,
                serverName = server.name,
                authHeader = authHeader,
                payload = initBody,
                expectedRequestId = initId,
                sessionId = null,
                onProgress = null,
            )
            if (!newSessionId.isNullOrBlank()) {
                sessionCache[server.id] = newSessionId
            }

            // Send best-effort notifications/initialized per Streamable HTTP spec
            val notifBody = JSONObject().apply {
                put("jsonrpc", "2.0")
                put("method", "notifications/initialized")
            }
            runCatching {
                executeNotification(endpoint, authHeader, notifBody, newSessionId)
            }
            newSessionId
        }
    }

    suspend fun discoverTools(
        server: McpServerConfig,
        vaultKeys: List<VaultApiKey> = emptyList(),
    ): Result<List<McpToolDef>> = withContext(Dispatchers.IO) {
        runCatching {
            val endpoint = validateEndpointUrl(server.endpointUrl).getOrThrow()
            val authHeader = server.resolveAuthHeader(vaultKeys)
            val sessionId = initializeSession(server, vaultKeys).getOrNull() ?: sessionCache[server.id]

            val discovered = mutableListOf<McpToolDef>()
            var cursor: String? = null
            var page = 0
            while (page < MAX_PAGINATION_PAGES) {
                page++
                val listId = requestId.getAndIncrement()
                val params = JSONObject().apply {
                    if (!cursor.isNullOrBlank()) put("cursor", cursor)
                }
                val listBody = JSONObject().apply {
                    put("jsonrpc", "2.0")
                    put("id", listId)
                    put("method", "tools/list")
                    put("params", params)
                }
                val (rpcResult, updatedSession) = executeRpc(
                    endpoint = endpoint,
                    serverName = server.name,
                    authHeader = authHeader,
                    payload = listBody,
                    expectedRequestId = listId,
                    sessionId = sessionId,
                    onProgress = null,
                )
                if (!updatedSession.isNullOrBlank()) {
                    sessionCache[server.id] = updatedSession
                }
                val resultObj = rpcResult.optJSONObject("result")
                    ?: throw IllegalStateException(
                        rpcResult.optJSONObject("error")?.optString("message")
                            ?: "MCP server returned no tools result",
                    )

                val toolsArr = resultObj.optJSONArray("tools") ?: JSONArray()
                for (i in 0 until toolsArr.length()) {
                    val t = toolsArr.optJSONObject(i) ?: continue
                    val name = t.optString("name").trim()
                    if (name.isEmpty()) continue
                    val desc = t.optString("description", "").trim()
                    val schema = t.optJSONObject("inputSchema")?.toString()
                        ?: """{"type":"object","properties":{}}"""
                    val annotations = t.optJSONObject("annotations")?.toString().orEmpty()
                    discovered.add(
                        McpToolDef(
                            name = name,
                            description = desc,
                            inputSchemaJson = schema,
                            annotationsJson = annotations,
                        ),
                    )
                }
                val next = resultObj.optString("nextCursor", "").trim()
                if (next.isEmpty() || next == cursor) break
                cursor = next
            }
            discovered
        }
    }

    suspend fun discoverPrompts(
        server: McpServerConfig,
        vaultKeys: List<VaultApiKey> = emptyList(),
    ): Result<List<McpPromptDef>> = withContext(Dispatchers.IO) {
        runCatching {
            val endpoint = validateEndpointUrl(server.endpointUrl).getOrThrow()
            val authHeader = server.resolveAuthHeader(vaultKeys)
            val sessionId = sessionCache[server.id] ?: initializeSession(server, vaultKeys).getOrNull()

            val discovered = mutableListOf<McpPromptDef>()
            var cursor: String? = null
            var page = 0
            while (page < MAX_PAGINATION_PAGES) {
                page++
                val listId = requestId.getAndIncrement()
                val params = JSONObject().apply {
                    if (!cursor.isNullOrBlank()) put("cursor", cursor)
                }
                val body = JSONObject().apply {
                    put("jsonrpc", "2.0")
                    put("id", listId)
                    put("method", "prompts/list")
                    put("params", params)
                }
                val (rpcResult, updatedSession) = executeRpc(
                    endpoint = endpoint,
                    serverName = server.name,
                    authHeader = authHeader,
                    payload = body,
                    expectedRequestId = listId,
                    sessionId = sessionId,
                    onProgress = null,
                )
                if (!updatedSession.isNullOrBlank()) {
                    sessionCache[server.id] = updatedSession
                }
                val resultObj = rpcResult.optJSONObject("result") ?: break
                val promptsArr = resultObj.optJSONArray("prompts") ?: JSONArray()
                for (i in 0 until promptsArr.length()) {
                    val p = promptsArr.optJSONObject(i) ?: continue
                    val pName = p.optString("name").trim()
                    if (pName.isEmpty()) continue
                    val argsArr = p.optJSONArray("arguments")
                    val args = buildList {
                        if (argsArr != null) {
                            for (j in 0 until argsArr.length()) {
                                val a = argsArr.optJSONObject(j) ?: continue
                                val aName = a.optString("name").trim()
                                if (aName.isNotEmpty()) {
                                    add(
                                        McpPromptArgument(
                                            name = aName,
                                            description = a.optString("description", "").trim(),
                                            required = a.optBoolean("required", false),
                                        ),
                                    )
                                }
                            }
                        }
                    }
                    discovered.add(
                        McpPromptDef(
                            name = pName,
                            description = p.optString("description", "").trim(),
                            arguments = args,
                        ),
                    )
                }
                val next = resultObj.optString("nextCursor", "").trim()
                if (next.isEmpty() || next == cursor) break
                cursor = next
            }
            discovered
        }
    }

    suspend fun getPromptText(
        server: McpServerConfig,
        promptName: String,
        arguments: Map<String, String>,
        vaultKeys: List<VaultApiKey> = emptyList(),
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val endpoint = validateEndpointUrl(server.endpointUrl).getOrThrow()
            val authHeader = server.resolveAuthHeader(vaultKeys)
            val sessionId = sessionCache[server.id] ?: initializeSession(server, vaultKeys).getOrNull()
            val reqId = requestId.getAndIncrement()
            val argsObj = JSONObject().apply {
                arguments.forEach { (k, v) -> if (v.isNotBlank()) put(k, v) }
            }
            val body = JSONObject().apply {
                put("jsonrpc", "2.0")
                put("id", reqId)
                put("method", "prompts/get")
                put(
                    "params",
                    JSONObject().apply {
                        put("name", promptName)
                        if (argsObj.length() > 0) put("arguments", argsObj)
                    },
                )
            }
            val (rpcResult, _) = executeRpc(
                endpoint = endpoint,
                serverName = server.name,
                authHeader = authHeader,
                payload = body,
                expectedRequestId = reqId,
                sessionId = sessionId,
                onProgress = null,
            )
            val errObj = rpcResult.optJSONObject("error")
            if (errObj != null) {
                throw IllegalStateException("MCP prompt error: ${errObj.optString("message")}")
            }
            val resultObj = rpcResult.optJSONObject("result")
                ?: throw IllegalStateException("Empty prompt result from ${server.name}")
            val messagesArr = resultObj.optJSONArray("messages")
            val parts = mutableListOf<String>()
            if (messagesArr != null) {
                for (i in 0 until messagesArr.length()) {
                    val m = messagesArr.optJSONObject(i) ?: continue
                    val content = m.opt("content")
                    when (content) {
                        is JSONObject -> {
                            val txt = content.optString("text").trim()
                            if (txt.isNotEmpty()) parts.add(txt)
                        }
                        is String -> if (content.isNotBlank()) parts.add(content.trim())
                    }
                }
            }
            parts.joinToString("\n\n").ifBlank { resultObj.optString("description", "").trim() }
        }
    }

    /**
     * Runs a live end-to-end health & latency test (`initialize` + `tools/list` + best-effort `prompts/list`).
     */
    suspend fun testAndSyncServer(
        server: McpServerConfig,
        vaultKeys: List<VaultApiKey> = emptyList(),
    ): Triple<McpServerHealthResult, List<McpToolDef>, List<McpPromptDef>> = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        clearSessionForServer(server.id)
        val toolsResult = discoverTools(server, vaultKeys)
        val latency = (System.currentTimeMillis() - started).coerceAtLeast(1L)
        if (toolsResult.isFailure) {
            val err = toolsResult.exceptionOrNull()?.message ?: "Connection failed"
            return@withContext Triple(
                McpServerHealthResult(
                    ok = false,
                    latencyMs = latency,
                    toolCount = server.tools.size,
                    promptCount = server.prompts.size,
                    message = err,
                ),
                server.tools,
                server.prompts,
            )
        }
        val tools = toolsResult.getOrDefault(emptyList())
        val prompts = discoverPrompts(server, vaultKeys).getOrDefault(emptyList())
        Triple(
            McpServerHealthResult(
                ok = true,
                latencyMs = latency,
                toolCount = tools.size,
                promptCount = prompts.size,
                message = "Connected • ${latency}ms • ${tools.size} tools" +
                    if (prompts.isNotEmpty()) " • ${prompts.size} prompts" else "",
            ),
            tools,
            prompts,
        )
    }

    /**
     * Exports servers in standard `mcp.json` format with ALL raw tokens & Vault keys strictly redacted.
     */
    fun exportServersToMcpJson(servers: List<McpServerConfig>): String {
        val serversMap = JSONObject()
        servers.forEach { server ->
            val key = server.name.trim().ifBlank { server.id.take(8) }
            val entry = JSONObject().apply {
                put("url", server.endpointUrl)
                put("transport", "streamable-http")
                put("enabled", server.isEnabled)
                val hasAuth = !server.vaultKeyId.isNullOrBlank() || server.authHeaderValue.isNotBlank()
                if (hasAuth) {
                    val hName = server.authHeaderName.ifBlank { "Authorization" }
                    put(
                        "headers",
                        JSONObject().apply {
                            put(
                                hName,
                                if (hName.equals("Authorization", ignoreCase = true)) {
                                    "Bearer YOUR_TOKEN_HERE"
                                } else {
                                    "YOUR_TOKEN_HERE"
                                },
                            )
                        },
                    )
                }
                if (server.disabledToolNames.isNotEmpty()) {
                    put("disabledTools", JSONArray().apply { server.disabledToolNames.forEach { put(it) } })
                }
            }
            serversMap.put(key, entry)
        }
        return JSONObject().apply {
            put("mcpServers", serversMap)
        }.toString(2)
    }

    /**
     * Parses standard `mcp.json` (`{"mcpServers": { "name": { "url": "https://...", "headers": {...} } }}`)
     * validating all URLs against HTTPS & link-local SSRF rules.
     */
    fun importServersFromMcpJson(rawJson: String): Result<List<McpServerConfig>> = runCatching {
        val root = JSONObject(rawJson.trim())
        val mapObj = root.optJSONObject("mcpServers")
            ?: root.optJSONObject("servers")
            ?: root
        val imported = mutableListOf<McpServerConfig>()
        val keys = mapObj.keys()
        while (keys.hasNext()) {
            val serverKey = keys.next()
            val entry = mapObj.optJSONObject(serverKey) ?: continue
            val url = entry.optString("url").ifBlank { entry.optString("endpointUrl") }.trim()
            if (url.isBlank()) continue
            val validUrl = validateEndpointUrl(url).getOrThrow()
            var authName = "Authorization"
            var authVal = ""
            entry.optJSONObject("headers")?.let { headers ->
                val hKeys = headers.keys()
                if (hKeys.hasNext()) {
                    val firstKey = hKeys.next()
                    val firstVal = headers.optString(firstKey).trim()
                    authName = firstKey
                    if (!firstVal.contains("YOUR_TOKEN_HERE", ignoreCase = true) &&
                        !firstVal.startsWith("\${")
                    ) {
                        authVal = firstVal
                    }
                }
            }
            val disabled = buildSet {
                val arr = entry.optJSONArray("disabledTools")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        arr.optString(i).trim().takeIf { it.isNotEmpty() }?.let { add(it) }
                    }
                }
            }
            imported.add(
                McpServerConfig(
                    id = UUID.randomUUID().toString(),
                    name = entry.optString("name").ifBlank { serverKey }.trim(),
                    endpointUrl = validUrl,
                    authHeaderName = authName,
                    authHeaderValue = authVal,
                    isEnabled = entry.optBoolean("enabled", true),
                    disabledToolNames = disabled,
                ),
            )
        }
        if (imported.isEmpty()) {
            throw IllegalArgumentException("No valid HTTPS MCP server entries found in JSON")
        }
        imported
    }

    suspend fun callTool(
        server: McpServerConfig,
        toolName: String,
        argumentsJson: String,
        vaultKeys: List<VaultApiKey> = emptyList(),
        onStatusUpdate: ((String) -> Unit)? = null,
    ): Result<McpToolCallResult> = withContext(Dispatchers.IO) {
        runCatching {
            val endpoint = validateEndpointUrl(server.endpointUrl).getOrThrow()
            val authHeader = server.resolveAuthHeader(vaultKeys)
            val argsObj = runCatching { JSONObject(argumentsJson.ifBlank { "{}" }) }.getOrDefault(JSONObject())

            // Ensure session is initialized (stateless servers tolerate or ignore session headers)
            var sessionId = sessionCache[server.id]
            if (sessionId == null) {
                onStatusUpdate?.invoke("Connecting to ${server.name}…")
                sessionId = initializeSession(server, vaultKeys).getOrNull()
            }

            onStatusUpdate?.invoke("Running $toolName on ${server.name}…")
            val (rpcResult, _) = try {
                sendToolCall(endpoint, server, authHeader, toolName, argsObj, sessionId, onStatusUpdate)
            } catch (e: SessionExpiredException) {
                // Transparently re-initialize once if server invalidated Mcp-Session-Id
                sessionCache.remove(server.id)
                val freshSession = initializeSession(server, vaultKeys).getOrNull()
                sendToolCall(endpoint, server, authHeader, toolName, argsObj, freshSession, onStatusUpdate)
            }

            val errorObj = rpcResult.optJSONObject("error")
            if (errorObj != null) {
                throw IllegalStateException("MCP error (${errorObj.optInt("code")}): ${errorObj.optString("message")}")
            }

            val resultObj = rpcResult.optJSONObject("result")
            if (resultObj == null) {
                val fallbackText = rpcResult.toString(2).take(14_000)
                val assets = InlineMediaManager.extractMediaUrlsFromText(fallbackText, toolName)
                return@runCatching McpToolCallResult(textOutput = fallbackText, mediaAssets = assets)
            }

            val isToolError = resultObj.optBoolean("isError", false)
            val extractedMedia = mutableListOf<InlineMediaAsset>()
            val seenUrls = LinkedHashSet<String>()

            val textParts = mutableListOf<String>()
            val contentArr = resultObj.optJSONArray("content")
            if (contentArr != null && contentArr.length() > 0) {
                for (i in 0 until contentArr.length()) {
                    val item = contentArr.optJSONObject(i) ?: continue
                    when (item.optString("type").lowercase(Locale.US)) {
                        "text" -> {
                            val txt = item.optString("text")
                            if (txt.isNotBlank()) {
                                textParts.add(txt)
                                InlineMediaManager.extractMediaUrlsFromText(txt, toolName).forEach { asset ->
                                    if (seenUrls.add(asset.url)) extractedMedia.add(asset)
                                }
                            }
                        }
                        "image" -> {
                            val mime = item.optString("mimeType", "image/png")
                            val data = item.optString("data")
                            val uri = item.optString("uri").ifBlank { item.optString("url") }
                            if (uri.isNotBlank() && InlineMediaManager.isSafeHttpUrl(uri) && seenUrls.add(uri)) {
                                extractedMedia.add(
                                    InlineMediaAsset(
                                        id = UUID.randomUUID().toString(),
                                        url = uri,
                                        kind = MediaAssetKind.IMAGE,
                                        mimeType = mime,
                                        title = InlineMediaManager.inferFileName(uri, MediaAssetKind.IMAGE),
                                        sourceToolName = toolName,
                                    ),
                                )
                                textParts.add("Returned image: $uri")
                            } else if (data.isNotBlank()) {
                                mediaManager.cacheBase64Media(data, mime, toolName)?.let { cached ->
                                    extractedMedia.add(cached)
                                    textParts.add("Returned inline image (${cached.title})")
                                }
                            }
                        }
                        "resource", "resource_link" -> {
                            val resObj = item.optJSONObject("resource") ?: item
                            val uri = resObj.optString("uri").ifBlank { resObj.optString("url") }
                            val mime = resObj.optString("mimeType", "")
                            val text = resObj.optString("text", "")
                            val blob = resObj.optString("blob", "")
                            if (uri.isNotBlank() && InlineMediaManager.isSafeHttpUrl(uri)) {
                                val kind = InlineMediaManager.classifyUrlKind(uri, mime)
                                if (kind != null && seenUrls.add(uri)) {
                                    extractedMedia.add(
                                        InlineMediaAsset(
                                            id = UUID.randomUUID().toString(),
                                            url = uri,
                                            kind = kind,
                                            mimeType = mime.ifBlank { InlineMediaManager.inferMimeType(uri, kind) },
                                            title = resObj.optString("name").ifBlank { InlineMediaManager.inferFileName(uri, kind) },
                                            sourceToolName = toolName,
                                        ),
                                    )
                                }
                                textParts.add("Resource: $uri")
                            } else if (blob.isNotBlank() && (mime.startsWith("image/") || mime.startsWith("video/"))) {
                                mediaManager.cacheBase64Media(blob, mime, toolName)?.let { cached ->
                                    extractedMedia.add(cached)
                                    textParts.add("Returned inline media (${cached.title})")
                                }
                            }
                            if (text.isNotBlank()) {
                                textParts.add(text)
                                InlineMediaManager.extractMediaUrlsFromText(text, toolName).forEach { asset ->
                                    if (seenUrls.add(asset.url)) extractedMedia.add(asset)
                                }
                            }
                        }
                        else -> {
                            val rawItem = item.toString()
                            textParts.add(rawItem)
                            InlineMediaManager.extractMediaUrlsFromText(rawItem, toolName).forEach { asset ->
                                if (seenUrls.add(asset.url)) extractedMedia.add(asset)
                            }
                        }
                    }
                }
            }

            // Also scan structuredContent or raw result JSON for any media URLs
            val structured = resultObj.optJSONObject("structuredContent")
            if (structured != null) {
                val structuredStr = structured.toString(2)
                if (textParts.isEmpty()) textParts.add(structuredStr)
                InlineMediaManager.extractMediaUrlsFromText(structuredStr, toolName).forEach { asset ->
                    if (seenUrls.add(asset.url)) extractedMedia.add(asset)
                }
            } else if (textParts.isEmpty()) {
                val fallback = resultObj.toString(2)
                textParts.add(fallback)
                InlineMediaManager.extractMediaUrlsFromText(fallback, toolName).forEach { asset ->
                    if (seenUrls.add(asset.url)) extractedMedia.add(asset)
                }
            }

            val finalText = textParts.joinToString("\n").take(16_000)
            McpToolCallResult(
                textOutput = finalText,
                mediaAssets = extractedMedia,
                isError = isToolError,
            )
        }
    }

    /**
     * Universal, provider-agnostic paid/media tool confirmation detector.
     * Returns a [PendingMcpToolConfirmation] when a tool is flagged as destructive,
     * mentions cost/billing/credits, or performs media generation / heavy remote execution.
     */
    fun evaluateToolCostGate(
        callId: String,
        server: McpServerConfig,
        tool: McpToolDef,
        argumentsJson: String,
    ): PendingMcpToolConfirmation? {
        val lowerName = tool.name.lowercase(Locale.US)
        val lowerDesc = tool.description.lowercase(Locale.US)
        val annotationsObj = runCatching {
            if (tool.annotationsJson.isNotBlank()) JSONObject(tool.annotationsJson) else null
        }.getOrNull()

        val readOnlyHint = annotationsObj?.optBoolean("readOnlyHint", false) == true
        val destructiveHint = annotationsObj?.optBoolean("destructiveHint", false) == true

        // Skip read-only status/listing/query tools unless explicitly marked costly
        val looksReadOnlyName = lowerName.startsWith("list_") ||
            lowerName.startsWith("get_") ||
            lowerName.startsWith("search_") ||
            lowerName.startsWith("fetch_") ||
            lowerName.startsWith("read_") ||
            lowerName.startsWith("status") ||
            lowerName.startsWith("check_")

        val matchedKeyword = PAID_OR_MEDIA_KEYWORDS.firstOrNull { kw ->
            lowerName.contains(kw) || lowerDesc.contains(kw)
        }

        val costHintFromMeta = extractCostHint(tool.annotationsJson)
            ?: extractCostHint(tool.description)
            ?: extractCostHint(argumentsJson)

        val shouldConfirm = when {
            destructiveHint -> true
            costHintFromMeta != null && !readOnlyHint -> true
            readOnlyHint || looksReadOnlyName -> false
            matchedKeyword != null -> true
            else -> false
        }

        if (!shouldConfirm) return null

        val reason = when {
            destructiveHint -> "Tool reports a side-effecting or destructive operation."
            costHintFromMeta != null -> "Tool metadata or parameters indicate a billable operation."
            else -> "Media generation or billable external tool call detected."
        }

        return PendingMcpToolConfirmation(
            callId = callId,
            serverId = server.id,
            serverName = server.name,
            toolName = tool.name,
            sourceKind = "mcp",
            argumentsSummary = summarizeArguments(argumentsJson),
            rawArgumentsJson = argumentsJson,
            estimatedCostHint = costHintFromMeta,
            reason = reason,
        )
    }

    private fun extractCostHint(raw: String): String? {
        if (raw.isBlank()) return null
        return COST_REGEX.find(raw)?.value?.trim()
    }

    private fun summarizeArguments(argumentsJson: String): String {
        val obj = runCatching { JSONObject(argumentsJson.ifBlank { "{}" }) }.getOrNull()
            ?: return argumentsJson.take(240)
        val keys = obj.keys()
        val lines = mutableListOf<String>()
        while (keys.hasNext() && lines.size < 6) {
            val k = keys.next()
            val rawVal = obj.opt(k)?.toString().orEmpty().replace('\n', ' ').trim()
            if (rawVal.isNotEmpty()) {
                lines.add("$k: ${rawVal.take(110)}")
            }
        }
        return if (lines.isEmpty()) "No parameters" else lines.joinToString("\n")
    }

    private suspend fun sendToolCall(
        endpoint: String,
        server: McpServerConfig,
        authHeader: Pair<String, String>?,
        toolName: String,
        argsObj: JSONObject,
        sessionId: String?,
        onStatusUpdate: ((String) -> Unit)?,
    ): Pair<JSONObject, String?> {
        val callReqId = requestId.getAndIncrement()
        val rpcBody = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("id", callReqId)
            put("method", "tools/call")
            put(
                "params",
                JSONObject().apply {
                    put("name", toolName)
                    put("arguments", argsObj)
                },
            )
        }
        return executeRpc(
            endpoint = endpoint,
            serverName = server.name,
            authHeader = authHeader,
            payload = rpcBody,
            expectedRequestId = callReqId,
            sessionId = sessionId,
            onProgress = onStatusUpdate,
        )
    }

    private suspend fun executeNotification(
        endpoint: String,
        authHeader: Pair<String, String>?,
        payload: JSONObject,
        sessionId: String?,
    ) {
        val builder = Request.Builder()
            .url(endpoint)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json, text/event-stream")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
        if (authHeader != null) {
            builder.header(authHeader.first, authHeader.second)
        }
        if (!sessionId.isNullOrBlank()) {
            builder.header("Mcp-Session-Id", sessionId)
        }
        val call = okHttpClient.newCall(builder.build())
        awaitResponse(call).use { /* 202 Accepted or 200 OK */ }
    }

    private suspend fun executeRpc(
        endpoint: String,
        serverName: String,
        authHeader: Pair<String, String>?,
        payload: JSONObject,
        expectedRequestId: Int,
        sessionId: String?,
        onProgress: ((String) -> Unit)?,
    ): Pair<JSONObject, String?> {
        val builder = Request.Builder()
            .url(endpoint)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json, text/event-stream")
            .post(payload.toString().toRequestBody(JSON_MEDIA))

        if (authHeader != null) {
            builder.header(authHeader.first, authHeader.second)
        }
        if (!sessionId.isNullOrBlank()) {
            builder.header("Mcp-Session-Id", sessionId)
        }

        val call = okHttpClient.newCall(builder.build())
        awaitResponse(call).use { res ->
            if (!res.isSuccessful) {
                val errBody = res.body?.string().orEmpty().take(280)
                if ((res.code == 404 || res.code == 400) && !sessionId.isNullOrBlank() && errBody.contains("session", ignoreCase = true)) {
                    throw SessionExpiredException("MCP session expired")
                }
                throw IllegalStateException("HTTP ${res.code} from $serverName: $errBody")
            }

            val newSessionId = res.header("Mcp-Session-Id") ?: sessionId
            val contentType = res.header("Content-Type").orEmpty().lowercase(Locale.US)

            if (contentType.contains("text/event-stream")) {
                val source = res.body?.charStream()?.buffered()
                    ?: throw IllegalStateException("Empty SSE stream from $serverName")
                var matchedJson: JSONObject? = null
                var lastJson: JSONObject? = null
                val dataBuffer = StringBuilder()

                fun flushEvent() {
                    if (dataBuffer.isEmpty()) return
                    val eventPayload = dataBuffer.toString().trim()
                    dataBuffer.setLength(0)
                    if (!eventPayload.startsWith("{")) return
                    val obj = runCatching { JSONObject(eventPayload) }.getOrNull() ?: return
                    val method = obj.optString("method")
                    if (method == "notifications/progress" || method == "notifications/message") {
                        val params = obj.optJSONObject("params")
                        val msg = params?.optString("message").orEmpty()
                            .ifBlank { params?.optString("data").orEmpty() }
                        val progress = params?.optDouble("progress", Double.NaN) ?: Double.NaN
                        val total = params?.optDouble("total", Double.NaN) ?: Double.NaN
                        val status = when {
                            msg.isNotBlank() -> msg.take(80)
                            !progress.isNaN() && !total.isNaN() && total > 0 ->
                                "Progress: ${((progress / total) * 100).toInt().coerceIn(0, 100)}%"
                            !progress.isNaN() -> "Progress: ${progress.toInt()}"
                            else -> null
                        }
                        if (status != null) onProgress?.invoke(status)
                    } else {
                        lastJson = obj
                        if (obj.optInt("id", -1) == expectedRequestId && (obj.has("result") || obj.has("error"))) {
                            matchedJson = obj
                        }
                    }
                }

                var totalRead = 0
                while (true) {
                    val line = source.readLine() ?: break
                    totalRead += line.length + 1
                    if (totalRead > MAX_RESPONSE_BYTES) break
                    if (line.isBlank()) {
                        flushEvent()
                    } else if (line.startsWith("data:")) {
                        if (dataBuffer.isNotEmpty()) dataBuffer.append('\n')
                        dataBuffer.append(line.removePrefix("data:").trim())
                    }
                }
                flushEvent()

                val finalObj = matchedJson ?: lastJson
                    ?: throw IllegalStateException("Empty SSE response from $serverName")
                return finalObj to newSessionId
            } else {
                val raw = res.body?.string().orEmpty().take(MAX_RESPONSE_BYTES)
                if (raw.trimStart().startsWith("data:")) {
                    val dataLines = raw.lines()
                        .filter { it.startsWith("data:") }
                        .map { it.removePrefix("data:").trim() }
                        .filter { it.startsWith("{") }
                    val candidate = dataLines.lastOrNull()
                        ?: throw IllegalStateException("Empty SSE payload from $serverName")
                    return JSONObject(candidate) to newSessionId
                }
                return JSONObject(raw.ifBlank { "{}" }) to newSessionId
            }
        }
    }

    private suspend fun awaitResponse(call: Call): Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation {
            runCatching { call.cancel() }
        }
        call.enqueue(
            object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) {
                        cont.resumeWithException(e)
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    if (cont.isActive) {
                        cont.resume(response)
                    } else {
                        response.close()
                    }
                }
            },
        )
    }

    fun makeWireToolName(serverId: String, toolName: String): String {
        val safeServer = serverId.replace(Regex("[^a-zA-Z0-9]"), "").take(8)
        val safeTool = toolName.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(42)
        return "mcp__${safeServer}__${safeTool}"
    }

    private class SessionExpiredException(message: String) : IllegalStateException(message)
}
