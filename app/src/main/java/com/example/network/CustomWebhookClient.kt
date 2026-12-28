package com.example.network

import com.example.data.model.CustomWebhookTool
import com.example.data.model.VaultApiKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder
import java.util.Locale

data class WebhookPreview(
    val method: String,
    val renderedUrl: String,
    val redactedHeadersSummary: String,
    val renderedBody: String,
    val isCleartextLocal: Boolean,
)

data class WebhookCallResult(
    val statusCode: Int,
    val isSuccess: Boolean,
    val bodyPreview: String,
    val durationMs: Long,
    val renderedUrl: String,
    val errorMessage: String = "",
)

/**
 * Secret-safe HTTP execution engine for user-defined Custom REST Webhook agent tools.
 * Enforces HTTPS for remote hosts (allowing cleartext HTTP only for explicit local/LAN targets),
 * resolves encrypted Vault API keys strictly at dispatch time, and scrubs secrets from previews/logs.
 */
class CustomWebhookClient(
    private val okHttpClient: OkHttpClient,
) {
    companion object {
        private const val MAX_RESPONSE_CHARS = 32_768
        private val PLACEHOLDER_REGEX = Regex("""\{\{\s*([a-zA-Z0-9_.-]+)\s*\}\}""")
        private val SECRET_TOKEN_REGEX = Regex("""\{\{\s*secret:([a-zA-Z0-9_.-]+)\s*\}\}""")
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }

    fun renderRedactedPreview(
        webhook: CustomWebhookTool,
        args: Map<String, String>,
        vaultKeys: List<VaultApiKey>,
    ): Result<WebhookPreview> = runCatching {
        val method = webhook.normalizedMethod()
        val renderedUrl = interpolateUrl(webhook.urlTemplate, args)
        val uri = validateWebhookUrl(renderedUrl)
        val isLocalHttp = uri.scheme.equals("http", ignoreCase = true)

        val keyLookup = vaultKeys.associateBy { it.id }
        val headerLines = webhook.headers
            .filter { it.name.isNotBlank() }
            .map { h ->
                if (!h.vaultKeyId.isNullOrBlank()) {
                    val label = keyLookup[h.vaultKeyId]?.label ?: "Vault Key"
                    val prefix = if (h.useBearerPrefix) "Bearer " else ""
                    "${h.name}: ${prefix}••• ($label)"
                } else {
                    val safeVal = redactSecrets(interpolatePlain(h.value, args))
                    "${h.name}: $safeVal"
                }
            }
        val renderedBody = if (method == "GET" || method == "HEAD" || webhook.bodyTemplate.isBlank()) {
            ""
        } else {
            redactSecrets(interpolateBody(webhook.bodyTemplate, args))
        }

        WebhookPreview(
            method = method,
            renderedUrl = redactSecrets(renderedUrl),
            redactedHeadersSummary = headerLines.joinToString("\n"),
            renderedBody = renderedBody.take(1500),
            isCleartextLocal = isLocalHttp,
        )
    }

    suspend fun execute(
        webhook: CustomWebhookTool,
        args: Map<String, String>,
        vaultKeys: List<VaultApiKey>,
    ): WebhookCallResult = withContext(Dispatchers.IO) {
        val startedAt = System.currentTimeMillis()
        val method = webhook.normalizedMethod()

        val renderedUrl = try {
            interpolateUrl(webhook.urlTemplate, args)
        } catch (e: Exception) {
            return@withContext WebhookCallResult(
                statusCode = 0,
                isSuccess = false,
                bodyPreview = "",
                durationMs = System.currentTimeMillis() - startedAt,
                renderedUrl = webhook.urlTemplate,
                errorMessage = "Invalid URL template: ${e.message}",
            )
        }

        try {
            validateWebhookUrl(renderedUrl)
        } catch (e: Exception) {
            return@withContext WebhookCallResult(
                statusCode = 0,
                isSuccess = false,
                bodyPreview = "",
                durationMs = System.currentTimeMillis() - startedAt,
                renderedUrl = redactSecrets(renderedUrl),
                errorMessage = e.message ?: "URL validation failed",
            )
        }

        val keyLookup = vaultKeys.associateBy { it.id }
        val secretValues = mutableListOf<String>()

        fun resolveSecretTokens(raw: String): String {
            return SECRET_TOKEN_REGEX.replace(raw) { match ->
                val id = match.groupValues[1]
                val secret = keyLookup[id]?.secretValue.orEmpty()
                if (secret.isNotBlank()) secretValues.add(secret)
                secret
            }
        }

        val finalUrl = resolveSecretTokens(renderedUrl)
        val reqBuilder = Request.Builder()
            .url(finalUrl)
            .header("Accept", "application/json, text/plain, */*")

        for (header in webhook.headers) {
            val headerName = header.name.trim()
            if (headerName.isBlank()) continue
            val headerVal = if (!header.vaultKeyId.isNullOrBlank()) {
                val key = keyLookup[header.vaultKeyId]
                val secret = key?.secretValue.orEmpty()
                if (secret.isBlank()) continue
                secretValues.add(secret)
                if (header.useBearerPrefix) "Bearer $secret" else secret
            } else {
                resolveSecretTokens(interpolatePlain(header.value, args))
            }
            reqBuilder.header(headerName, headerVal)
        }

        val hasBody = method != "GET" && method != "HEAD"
        if (hasBody) {
            val bodyStr = if (webhook.bodyTemplate.isNotBlank()) {
                resolveSecretTokens(interpolateBody(webhook.bodyTemplate, args))
            } else if (args.isNotEmpty()) {
                JSONObject().apply {
                    args.forEach { (k, v) -> put(k, v) }
                }.toString()
            } else {
                "{}"
            }
            reqBuilder.method(method, bodyStr.toRequestBody(JSON_MEDIA_TYPE))
        } else {
            reqBuilder.method(method, null)
        }

        try {
            okHttpClient.newCall(reqBuilder.build()).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                val scrubbedBody = scrubSecretValues(rawBody, secretValues)
                val truncated = if (scrubbedBody.length > MAX_RESPONSE_CHARS) {
                    scrubbedBody.take(MAX_RESPONSE_CHARS) + "\n…[truncated ${scrubbedBody.length - MAX_RESPONSE_CHARS} chars]"
                } else {
                    scrubbedBody
                }
                WebhookCallResult(
                    statusCode = response.code,
                    isSuccess = response.isSuccessful,
                    bodyPreview = truncated,
                    durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L),
                    renderedUrl = scrubSecretValues(redactSecrets(renderedUrl), secretValues),
                    errorMessage = if (response.isSuccessful) "" else "HTTP ${response.code} ${response.message}",
                )
            }
        } catch (e: Exception) {
            WebhookCallResult(
                statusCode = 0,
                isSuccess = false,
                bodyPreview = "",
                durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L),
                renderedUrl = scrubSecretValues(redactSecrets(renderedUrl), secretValues),
                errorMessage = scrubSecretValues(e.message ?: "Webhook request failed", secretValues),
            )
        }
    }

    fun validateWebhookUrl(rawUrl: String): URI {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) {
            throw IllegalArgumentException("Webhook URL is empty")
        }
        val uriSafeForValidation = SECRET_TOKEN_REGEX.replace(trimmed, "REDACTED_SECRET")
        val uri = try {
            URI(uriSafeForValidation)
        } catch (e: Exception) {
            throw IllegalArgumentException("Malformed webhook URL: ${e.message}")
        }
        val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
        val host = uri.host?.lowercase(Locale.US).orEmpty()
        if (host.isBlank()) {
            throw IllegalArgumentException("Webhook URL must include a valid host")
        }
        if (scheme == "https") {
            return uri
        }
        if (scheme == "http" && isLocalNetworkHost(host)) {
            return uri
        }
        throw IllegalArgumentException("Remote webhooks must use HTTPS (HTTP is only allowed for local LAN / localhost addresses)")
    }

    fun isLocalNetworkHost(host: String): Boolean {
        val h = host.trim().lowercase(Locale.US)
        if (h == "localhost" || h == "127.0.0.1" || h == "::1" || h == "10.0.2.2" || h.endsWith(".local")) {
            return true
        }
        if (h.startsWith("10.") || h.startsWith("192.168.")) return true
        if (h.startsWith("172.")) {
            val secondOctet = h.removePrefix("172.").substringBefore('.').toIntOrNull()
            if (secondOctet != null && secondOctet in 16..31) return true
        }
        return false
    }

    fun interpolateUrl(template: String, args: Map<String, String>): String {
        return PLACEHOLDER_REGEX.replace(template.trim()) { match ->
            val key = match.groupValues[1]
            if (key.startsWith("secret:", ignoreCase = true)) {
                match.value // Preserve secret token for dispatch-time resolution
            } else {
                val rawVal = args[key] ?: ""
                URLEncoder.encode(rawVal, "UTF-8").replace("+", "%20")
            }
        }
    }

    fun interpolateBody(template: String, args: Map<String, String>): String {
        return PLACEHOLDER_REGEX.replace(template) { match ->
            val key = match.groupValues[1]
            if (key.startsWith("secret:", ignoreCase = true)) {
                match.value
            } else {
                val rawVal = args[key] ?: ""
                escapeForJsonString(rawVal)
            }
        }
    }

    private fun interpolatePlain(template: String, args: Map<String, String>): String {
        return PLACEHOLDER_REGEX.replace(template) { match ->
            val key = match.groupValues[1]
            if (key.startsWith("secret:", ignoreCase = true)) match.value else args[key] ?: ""
        }
    }

    private fun escapeForJsonString(raw: String): String = buildString(raw.length + 8) {
        for (ch in raw) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }

    fun redactSecrets(text: String): String =
        SECRET_TOKEN_REGEX.replace(text, "[REDACTED_VAULT_SECRET]")

    private fun scrubSecretValues(text: String, secrets: List<String>): String {
        var out = text
        for (secret in secrets) {
            if (secret.length >= 4) {
                out = out.replace(secret, "[REDACTED]")
            }
        }
        return out
    }
}
