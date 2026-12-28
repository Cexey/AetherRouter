package com.example.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.core.content.FileProvider
import com.example.data.model.AgentApprovalPolicy
import com.example.data.model.AgentMemoryCategory
import com.example.data.model.AgentMemoryEntry
import com.example.data.model.AgentMemoryScope
import com.example.data.model.AgentProfile
import com.example.data.model.AttachmentKind
import com.example.data.model.ChatAttachment
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.CustomWebhookTool
import com.example.data.model.ExportFormat
import com.example.data.model.Folder
import com.example.data.model.InlineMediaAsset
import com.example.data.model.MediaAssetKind
import com.example.data.model.MessageSwipe
import com.example.data.model.ReasoningEffort
import com.example.data.model.SkillDocument
import com.example.data.model.SkillReferenceDoc
import com.example.data.model.ToolExecutionMeta
import com.example.data.model.UrlCitation
import com.example.data.model.WebSearchEngine
import com.example.data.model.WebSearchMode
import com.example.data.model.WebhookHeaderSpec
import com.example.data.model.WebhookParamSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

enum class BackupImportErrorCode {
    PASSPHRASE_REQUIRED,
    INVALID_PASSPHRASE,
    DEVICE_KEY_UNAVAILABLE,
    UNREADABLE_URI,
    EMPTY_FILE,
    UNSUPPORTED_FORMAT,
    CORRUPT_PAYLOAD,
}

class BackupImportException(
    val code: BackupImportErrorCode,
    override val message: String,
    override val cause: Throwable? = null,
) : Exception(message, cause)

data class ImportedVaultBundle(
    val folders: List<Folder>,
    val conversations: List<Conversation>,
    val messages: List<ChatMessage>,
    val skills: List<SkillDocument> = emptyList(),
    val agentProfiles: List<AgentProfile> = emptyList(),
    val agentMemories: List<AgentMemoryEntry> = emptyList(),
    val customWebhooks: List<CustomWebhookTool> = emptyList(),
    val sourceFormatLabel: String = "",
    val sourceFileName: String = "",
)

/**
 * Handles SAF exports (Google Drive / OneDrive / local storage), FileProvider Share Sheet
 * exports (.md, .txt, .json), and AES-256-GCM encrypted .orvault full backup & restore.
 */
class ExportManager(
    private val context: Context,
    private val cryptoManager: CryptoManager,
) {
    companion object {
        private const val VAULT_MAGIC = "AETHER_ORVAULT_V1"
        private const val VAULT_PAYLOAD_VERSION = 4
        private const val PBKDF2_ITERATIONS = 120_000
        private const val DEFAULT_IMPORT_MODEL = "anthropic/claude-sonnet-4"

        private val MD_ROLE_HEADING_REGEX = Regex(
            pattern = """^#{2,3}\s+(User|Assistant)(?:\s*\(([^)]+)\))?(?:\s*[—–-]\s*(.+))?$""",
            option = RegexOption.IGNORE_CASE,
        )
        private val MD_BOLD_ROLE_REGEX = Regex(
            pattern = """^\*\*(User|Assistant)(?:\s*\(([^)]+)\))?\s*:\*\*\s*(.*)$""",
            option = RegexOption.IGNORE_CASE,
        )
        private val MD_MODEL_META_REGEX = Regex(
            pattern = """^-\s+\*\*Model:\*\*\s*`?([^`\n]+)`?\s*$""",
            option = RegexOption.IGNORE_CASE,
        )
        private val MD_DETAILS_THINKING_REGEX = Regex(
            pattern = """<details>\s*<summary>Model Thinking</summary>\s*([\s\S]*?)\s*</details>""",
            option = RegexOption.IGNORE_CASE,
        )
        private val MD_CITATION_LINE_REGEX = Regex(
            pattern = """^-\s+\[([^\]]+)\]\((https?://[^)\s]+)\)\s*$""",
        )
        private val TXT_ROLE_HEADER_REGEX = Regex(
            pattern = """^\[(USER|ASSISTANT)(?:\s*[•·|-]\s*(.+))?\]\s*$""",
            option = RegexOption.IGNORE_CASE,
        )
    }

    fun formatConversationAsMarkdown(
        conversation: Conversation,
        messages: List<ChatMessage>,
        use24HourClock: Boolean,
    ): String = buildString {
        append("# ${conversation.title}\n\n")
        append("- **Model:** `${conversation.modelId}`\n")
        append("- **Exported:** ${LiveClockProvider.formatMessagePromptStamp(System.currentTimeMillis(), use24HourClock)}\n\n")
        append("---\n\n")
        for (msg in messages) {
            if (msg.role == "tool") continue
            val roleHeading = if (msg.role == "user") "User" else "Assistant (${msg.modelUsed.ifBlank { conversation.modelId }})"
            val stamp = LiveClockProvider.formatMessagePromptStamp(msg.createdAt, use24HourClock)
            append("### $roleHeading — $stamp\n\n")
            if (msg.reasoningContent.isNotBlank()) {
                append("<details>\n<summary>Model Thinking</summary>\n\n")
                append(msg.reasoningContent.trim())
                append("\n\n</details>\n\n")
            }
            if (msg.attachments.isNotEmpty()) {
                append("_Attachments: ${msg.attachments.joinToString(", ") { it.displayName }}_\n\n")
            }
            append(msg.content.trim())
            append("\n\n")
            if (msg.citations.isNotEmpty()) {
                append("**Sources:**\n")
                msg.citations.forEach { c ->
                    append("- [${c.title}](${c.url})\n")
                }
                append("\n")
            }
        }
    }

    fun formatConversationAsPlainText(
        conversation: Conversation,
        messages: List<ChatMessage>,
        use24HourClock: Boolean,
    ): String = buildString {
        append("${conversation.title}\n")
        append("Model: ${conversation.modelId}\n")
        append("=".repeat(44)).append("\n\n")
        for (msg in messages) {
            if (msg.role == "tool") continue
            val who = if (msg.role == "user") "USER" else "ASSISTANT"
            val stamp = LiveClockProvider.formatMessagePromptStamp(msg.createdAt, use24HourClock)
            append("[$who • $stamp]\n")
            append(msg.content.trim()).append("\n\n")
        }
    }

    fun formatConversationAsJson(
        conversation: Conversation,
        messages: List<ChatMessage>,
    ): String {
        val root = JSONObject().apply {
            put("format", "aetherrouter_chat_v1")
            put("schemaVersion", VAULT_PAYLOAD_VERSION)
            put("exportedAt", System.currentTimeMillis())
            put("conversation", conversationToJson(conversation))
            put("messages", JSONArray().apply { messages.forEach { put(messageToJson(it)) } })
        }
        return root.toString(2)
    }

    fun buildEncryptedVaultPayload(
        folders: List<Folder>,
        conversations: List<Conversation>,
        messages: List<ChatMessage>,
        passphrase: String = "",
        skills: List<SkillDocument> = emptyList(),
        agentProfiles: List<AgentProfile> = emptyList(),
        agentMemories: List<AgentMemoryEntry> = emptyList(),
        customWebhooks: List<CustomWebhookTool> = emptyList(),
    ): String {
        val innerJson = JSONObject().apply {
            put("version", VAULT_PAYLOAD_VERSION)
            put("exportedAt", System.currentTimeMillis())
            put("folders", JSONArray().apply { folders.forEach { put(folderToJson(it)) } })
            put("conversations", JSONArray().apply { conversations.forEach { put(conversationToJson(it)) } })
            put("messages", JSONArray().apply { messages.forEach { put(messageToJson(it)) } })
            put("skills", JSONArray().apply { skills.forEach { put(skillToJson(it)) } })
            put("agentProfiles", JSONArray().apply { agentProfiles.forEach { put(agentProfileToJson(it)) } })
            put("agentMemories", JSONArray().apply { agentMemories.forEach { put(agentMemoryToJson(it)) } })
            put("customWebhooks", JSONArray().apply { customWebhooks.forEach { put(customWebhookToJson(it)) } })
        }.toString()

        val envelope = JSONObject().apply {
            put("magic", VAULT_MAGIC)
            if (passphrase.isNotBlank()) {
                val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
                val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
                val key = deriveAesKey(passphrase, salt, PBKDF2_ITERATIONS)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
                val cipherBytes = cipher.doFinal(innerJson.toByteArray(Charsets.UTF_8))
                put("mode", "passphrase_aes256_gcm")
                put("kdf", "PBKDF2WithHmacSHA256")
                put("iterations", PBKDF2_ITERATIONS)
                put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
                put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
                put("ciphertext", Base64.encodeToString(cipherBytes, Base64.NO_WRAP))
            } else {
                put("mode", "device_keystore_aes256_gcm")
                put("ciphertext", cryptoManager.encrypt(innerJson))
            }
        }
        return envelope.toString(2)
    }

    suspend fun writeTextToSafUri(uri: Uri, content: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: throw IllegalStateException("Cannot write to selected destination")
        }
    }

    suspend fun createShareIntentForFile(
        fileName: String,
        mimeType: String,
        content: String,
    ): Result<Intent> = withContext(Dispatchers.IO) {
        runCatching {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(64)
            val file = File(exportDir, safeName)
            file.writeText(content, Charsets.UTF_8)
            val authority = "${context.packageName}.fileprovider"
            val contentUri = FileProvider.getUriForFile(context, authority, file)
            val share = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, contentUri)
                putExtra(Intent.EXTRA_SUBJECT, safeName)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            Intent.createChooser(share, "Share $safeName")
        }
    }

    fun resolveDisplayName(uri: Uri): String {
        val queried = runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        }.getOrNull()
        if (!queried.isNullOrBlank()) return queried.trim()

        val segment = uri.lastPathSegment
            ?.substringAfterLast('/')
            ?.substringAfterLast(':')
            ?.trim()
        return segment.orEmpty()
    }

    /**
     * Reads raw bytes, display filename, and MIME type from a SAF content URI on [Dispatchers.IO].
     */
    suspend fun readRawFileFromSafUri(uri: Uri): Result<Triple<String, String?, ByteArray>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val fileName = resolveDisplayName(uri)
                val mimeType = runCatching { context.contentResolver.getType(uri) }.getOrNull()
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IllegalStateException("Unable to read ${fileName.ifBlank { "selected file" }}.")
                Triple(fileName, mimeType, bytes)
            }
        }

    suspend fun readAndParseImportUri(
        uri: Uri,
        passphrase: String = "",
    ): Result<ImportedVaultBundle> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = resolveDisplayName(uri)
            val mimeType = runCatching { context.contentResolver.getType(uri) }.getOrNull()
            val rawBytes = try {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            } catch (e: SecurityException) {
                throw BackupImportException(
                    code = BackupImportErrorCode.UNREADABLE_URI,
                    message = "Android denied read permission for ${fileName.ifBlank { "the selected file" }}. Please pick the file again from your device storage or Google Drive.",
                    cause = e,
                )
            } catch (e: Exception) {
                throw BackupImportException(
                    code = BackupImportErrorCode.UNREADABLE_URI,
                    message = "Failed to open ${fileName.ifBlank { "selected backup file" }}: ${e.message ?: "I/O error"}",
                    cause = e,
                )
            } ?: throw BackupImportException(
                code = BackupImportErrorCode.UNREADABLE_URI,
                message = "Unable to open input stream for ${fileName.ifBlank { "the selected file" }}. If the file is in Google Drive or cloud storage, ensure it is downloaded and try again.",
            )

            if (rawBytes.isEmpty()) {
                throw BackupImportException(
                    code = BackupImportErrorCode.EMPTY_FILE,
                    message = "${fileName.ifBlank { "Selected file" }} is empty (0 bytes) and contains no backup data.",
                )
            }

            if (rawBytes.any { it == 0.toByte() }) {
                throw BackupImportException(
                    code = BackupImportErrorCode.UNSUPPORTED_FORMAT,
                    message = "${fileName.ifBlank { "Selected file" }} appears to be a binary file, not a valid AetherRouter .orvault, .json, .md, or .txt backup.",
                )
            }

            val rawText = rawBytes.toString(Charsets.UTF_8)
            parseBackupContent(
                rawText = rawText,
                fileName = fileName,
                mimeType = mimeType,
                passphrase = passphrase,
            ).getOrThrow()
        }
    }

    /**
     * Parses raw UTF-8 backup text using filename extension, MIME type, and content header sniffing.
     * Supports:
     * - `.orvault` (both portable PBKDF2/AES-256-GCM passphrase backups and same-install Android Keystore backups)
     * - `.json` (`aetherrouter_chat_v1`, full unencrypted vault JSON, or bare message arrays)
     * - `.md` / `.txt` (AetherRouter Markdown/plain-text chat exports and generic Markdown transcripts)
     */
    fun parseBackupContent(
        rawText: String,
        fileName: String = "",
        mimeType: String? = null,
        passphrase: String = "",
    ): Result<ImportedVaultBundle> = runCatching {
        val cleaned = rawText.removePrefix("\uFEFF").trim()
        if (cleaned.isEmpty()) {
            throw BackupImportException(
                code = BackupImportErrorCode.EMPTY_FILE,
                message = "${fileName.ifBlank { "Backup file" }} is empty and contains no restorable data.",
            )
        }

        val extension = fileName.substringAfterLast('.', missingDelimiterValue = "").lowercase(Locale.US)
        val normalizedMime = mimeType?.lowercase(Locale.US).orEmpty()

        // Sniff JSON / .orvault content first (handles SAF returning application/octet-stream or missing extensions)
        if (cleaned.startsWith("{")) {
            val jsonObj = try {
                JSONObject(cleaned)
            } catch (e: JSONException) {
                if (extension in setOf("md", "markdown", "txt") || normalizedMime.startsWith("text/")) {
                    return@runCatching parseTextOrMarkdownBackup(cleaned, fileName, extension, normalizedMime)
                }
                throw BackupImportException(
                    code = BackupImportErrorCode.CORRUPT_PAYLOAD,
                    message = "Could not parse ${fileName.ifBlank { "backup file" }} as valid JSON: ${e.message ?: "malformed syntax"}.",
                    cause = e,
                )
            }
            return@runCatching parseJsonObjectBackup(
                root = jsonObj,
                fileName = fileName,
                passphrase = passphrase.trim(),
            )
        }

        if (cleaned.startsWith("[")) {
            val arr = try {
                JSONArray(cleaned)
            } catch (e: JSONException) {
                if (extension in setOf("md", "markdown", "txt") || normalizedMime.startsWith("text/")) {
                    return@runCatching parseTextOrMarkdownBackup(cleaned, fileName, extension, normalizedMime)
                }
                throw BackupImportException(
                    code = BackupImportErrorCode.CORRUPT_PAYLOAD,
                    message = "Could not parse ${fileName.ifBlank { "backup file" }} as a JSON array: ${e.message ?: "malformed syntax"}.",
                    cause = e,
                )
            }
            return@runCatching parseBareMessagesArrayBackup(arr, fileName)
        }

        // Non-JSON: check Markdown / Plain Text export via extension, MIME type, or header sniffing
        val looksLikeTextBackup =
            extension in setOf("md", "markdown", "txt") ||
                normalizedMime.contains("markdown") ||
                normalizedMime.startsWith("text/") ||
                looksLikeMarkdownOrTextExport(cleaned)

        if (looksLikeTextBackup) {
            return@runCatching parseTextOrMarkdownBackup(cleaned, fileName, extension, normalizedMime)
        }

        throw BackupImportException(
            code = BackupImportErrorCode.UNSUPPORTED_FORMAT,
            message = "Unrecognized backup format${if (fileName.isNotBlank()) " for \"$fileName\"" else ""}. Please select an AetherRouter .orvault, .json, .md, or .txt backup file.",
        )
    }

    private fun parseJsonObjectBackup(
        root: JSONObject,
        fileName: String,
        passphrase: String,
    ): ImportedVaultBundle {
        val formatLabel: String
        val payloadJson: JSONObject = when {
            root.optString("magic") == VAULT_MAGIC -> {
                when (val mode = root.optString("mode")) {
                    "passphrase_aes256_gcm" -> {
                        if (passphrase.isBlank()) {
                            throw BackupImportException(
                                code = BackupImportErrorCode.PASSPHRASE_REQUIRED,
                                message = "This .orvault backup is passphrase-protected. Enter the backup passphrase to decrypt and restore it.",
                            )
                        }
                        val saltB64 = root.optString("salt")
                        val ivB64 = root.optString("iv")
                        val cipherB64 = root.optString("ciphertext")
                        if (saltB64.isBlank() || ivB64.isBlank() || cipherB64.isBlank()) {
                            throw BackupImportException(
                                code = BackupImportErrorCode.CORRUPT_PAYLOAD,
                                message = "This .orvault backup is missing required encryption fields (salt/iv/ciphertext) and may be truncated.",
                            )
                        }
                        val iterations = root.optInt("iterations", PBKDF2_ITERATIONS).coerceIn(10_000, 1_000_000)
                        val decryptedText = try {
                            val salt = Base64.decode(saltB64, Base64.DEFAULT)
                            val iv = Base64.decode(ivB64, Base64.DEFAULT)
                            val cipherBytes = Base64.decode(cipherB64, Base64.DEFAULT)
                            val key = deriveAesKey(passphrase, salt, iterations)
                            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
                            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
                        } catch (e: GeneralSecurityException) {
                            throw BackupImportException(
                                code = BackupImportErrorCode.INVALID_PASSPHRASE,
                                message = "Decryption failed — the passphrase is incorrect or this .orvault file was corrupted.",
                                cause = e,
                            )
                        } catch (e: IllegalArgumentException) {
                            throw BackupImportException(
                                code = BackupImportErrorCode.CORRUPT_PAYLOAD,
                                message = "Invalid Base64 encoding inside .orvault backup.",
                                cause = e,
                            )
                        }
                        formatLabel = "Encrypted Vault (.orvault)"
                        parseInnerJsonObject(decryptedText)
                    }
                    "device_keystore_aes256_gcm" -> {
                        val ciphertext = root.optString("ciphertext")
                        if (ciphertext.isBlank()) {
                            throw BackupImportException(
                                code = BackupImportErrorCode.CORRUPT_PAYLOAD,
                                message = "This .orvault backup has an empty ciphertext payload.",
                            )
                        }
                        val decryptedResult = cryptoManager.decryptStrict(ciphertext)
                        val decrypted = decryptedResult.getOrNull().orEmpty()
                        if (decryptedResult.isFailure || decrypted.isBlank()) {
                            throw BackupImportException(
                                code = BackupImportErrorCode.DEVICE_KEY_UNAVAILABLE,
                                message = "This .orvault backup was encrypted with a previous installation's hardware Android Keystore key, which Android permanently wipes on uninstall/reinstall (or on a different device). Export with a passphrase before uninstalling for portable backups, or import a .json / .md backup instead.",
                                cause = decryptedResult.exceptionOrNull(),
                            )
                        }
                        formatLabel = "Device Vault (.orvault)"
                        parseInnerJsonObject(decrypted)
                    }
                    else -> throw BackupImportException(
                        code = BackupImportErrorCode.UNSUPPORTED_FORMAT,
                        message = "Unsupported .orvault encryption mode: \"${mode.ifBlank { "unknown" }}\".",
                    )
                }
            }
            root.optString("format") == "aetherrouter_chat_v1" || root.has("conversation") -> {
                val convObj = root.optJSONObject("conversation")
                    ?: throw BackupImportException(
                        code = BackupImportErrorCode.CORRUPT_PAYLOAD,
                        message = "Chat JSON backup is missing its \"conversation\" object.",
                    )
                val msgArr = root.optJSONArray("messages") ?: JSONArray()
                formatLabel = "Chat JSON (.json)"
                JSONObject().apply {
                    put("folders", root.optJSONArray("folders") ?: JSONArray())
                    put("conversations", JSONArray().put(convObj))
                    put("messages", msgArr)
                }
            }
            root.has("conversations") || root.has("messages") || root.has("folders") || root.has("skills") || root.has("agentProfiles") || root.has("agentMemories") || root.has("customWebhooks") -> {
                formatLabel = "Vault JSON (.json)"
                root
            }
            else -> throw BackupImportException(
                code = BackupImportErrorCode.UNSUPPORTED_FORMAT,
                message = "Unrecognized JSON backup structure${if (fileName.isNotBlank()) " in \"$fileName\"" else ""}. Expected an AetherRouter .orvault or .json chat/vault export.",
            )
        }

        val folders = mutableListOf<Folder>()
        val foldersArr = payloadJson.optJSONArray("folders")
        if (foldersArr != null) {
            for (i in 0 until foldersArr.length()) {
                val obj = foldersArr.optJSONObject(i) ?: continue
                folders.add(jsonToFolder(obj))
            }
        }

        val convs = mutableListOf<Conversation>()
        val convArr = payloadJson.optJSONArray("conversations")
        if (convArr != null) {
            for (i in 0 until convArr.length()) {
                val obj = convArr.optJSONObject(i) ?: continue
                convs.add(jsonToConversation(obj))
            }
        }

        val defaultConvId = convs.firstOrNull()?.id
        val msgs = mutableListOf<ChatMessage>()
        val msgArr = payloadJson.optJSONArray("messages")
        if (msgArr != null) {
            for (i in 0 until msgArr.length()) {
                val obj = msgArr.optJSONObject(i) ?: continue
                msgs.add(jsonToMessage(obj, fallbackConversationId = defaultConvId))
            }
        }

        val skills = mutableListOf<SkillDocument>()
        val skillsArr = payloadJson.optJSONArray("skills")
        if (skillsArr != null) {
            for (i in 0 until skillsArr.length()) {
                val obj = skillsArr.optJSONObject(i) ?: continue
                skills.add(jsonToSkill(obj))
            }
        }

        val agentProfiles = mutableListOf<AgentProfile>()
        val agentsArr = payloadJson.optJSONArray("agentProfiles")
        if (agentsArr != null) {
            for (i in 0 until agentsArr.length()) {
                val obj = agentsArr.optJSONObject(i) ?: continue
                agentProfiles.add(jsonToAgentProfile(obj))
            }
        }

        val agentMemories = mutableListOf<AgentMemoryEntry>()
        val memoriesArr = payloadJson.optJSONArray("agentMemories")
        if (memoriesArr != null) {
            for (i in 0 until memoriesArr.length()) {
                val obj = memoriesArr.optJSONObject(i) ?: continue
                agentMemories.add(jsonToAgentMemory(obj))
            }
        }

        val customWebhooks = mutableListOf<CustomWebhookTool>()
        val webhooksArr = payloadJson.optJSONArray("customWebhooks")
        if (webhooksArr != null) {
            for (i in 0 until webhooksArr.length()) {
                val obj = webhooksArr.optJSONObject(i) ?: continue
                customWebhooks.add(jsonToCustomWebhook(obj))
            }
        }

        // If messages exist without a parent conversation object, synthesize one so FK constraints hold
        if (convs.isEmpty() && msgs.isNotEmpty()) {
            val synthesizedConvId = msgs.first().conversationId
            convs.add(
                Conversation(
                    id = synthesizedConvId,
                    title = titleFromFileName(fileName),
                    modelId = msgs.firstOrNull { it.modelUsed.isNotBlank() }?.modelUsed ?: DEFAULT_IMPORT_MODEL,
                    createdAt = msgs.minOfOrNull { it.createdAt } ?: System.currentTimeMillis(),
                    updatedAt = msgs.maxOfOrNull { it.createdAt } ?: System.currentTimeMillis(),
                ),
            )
        }

        if (folders.isEmpty() && convs.isEmpty() && msgs.isEmpty() && skills.isEmpty() && agentProfiles.isEmpty() && agentMemories.isEmpty() && customWebhooks.isEmpty()) {
            throw BackupImportException(
                code = BackupImportErrorCode.EMPTY_FILE,
                message = "Backup decoded successfully, but contained 0 conversations, messages, folders, skills, or agents.",
            )
        }

        return ImportedVaultBundle(
            folders = folders,
            conversations = convs,
            messages = msgs,
            skills = skills,
            agentProfiles = agentProfiles,
            agentMemories = agentMemories,
            customWebhooks = customWebhooks,
            sourceFormatLabel = formatLabel,
            sourceFileName = fileName,
        )
    }

    private fun parseInnerJsonObject(decryptedText: String): JSONObject {
        return try {
            JSONObject(decryptedText.removePrefix("\uFEFF").trim())
        } catch (e: JSONException) {
            throw BackupImportException(
                code = BackupImportErrorCode.CORRUPT_PAYLOAD,
                message = "Decrypted .orvault data was not valid JSON.",
                cause = e,
            )
        }
    }

    private fun parseBareMessagesArrayBackup(arr: JSONArray, fileName: String): ImportedVaultBundle {
        val now = System.currentTimeMillis()
        val convId = UUID.randomUUID().toString()
        val msgs = mutableListOf<ChatMessage>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val role = obj.optString("role").trim().lowercase(Locale.US)
            val content = obj.optString("content")
            if (role.isNotBlank() || content.isNotBlank()) {
                msgs.add(
                    jsonToMessage(
                        o = obj,
                        fallbackConversationId = convId,
                        fallbackTimestamp = now + i * 1000L,
                    ),
                )
            }
        }
        if (msgs.isEmpty()) {
            throw BackupImportException(
                code = BackupImportErrorCode.UNSUPPORTED_FORMAT,
                message = "JSON array did not contain any recognizable chat messages.",
            )
        }
        val conv = Conversation(
            id = convId,
            title = titleFromFileName(fileName),
            modelId = msgs.firstOrNull { it.modelUsed.isNotBlank() }?.modelUsed ?: DEFAULT_IMPORT_MODEL,
            createdAt = msgs.minOfOrNull { it.createdAt } ?: now,
            updatedAt = msgs.maxOfOrNull { it.createdAt } ?: now,
        )
        return ImportedVaultBundle(
            folders = emptyList(),
            conversations = listOf(conv),
            messages = msgs,
            sourceFormatLabel = "Messages JSON (.json)",
            sourceFileName = fileName,
        )
    }

    private fun looksLikeMarkdownOrTextExport(cleaned: String): Boolean {
        val sampleLines = cleaned.lineSequence().take(40).toList()
        return sampleLines.any { line ->
            val t = line.trim()
            t.startsWith("# ") ||
                MD_ROLE_HEADING_REGEX.matches(t) ||
                MD_BOLD_ROLE_REGEX.matches(t) ||
                TXT_ROLE_HEADER_REGEX.matches(t) ||
                MD_MODEL_META_REGEX.matches(t)
        }
    }

    private fun parseTextOrMarkdownBackup(
        cleaned: String,
        fileName: String,
        extension: String,
        normalizedMime: String,
    ): ImportedVaultBundle {
        val hasPlainTextHeaders = cleaned.lineSequence().any { TXT_ROLE_HEADER_REGEX.matches(it.trim()) }
        val hasMarkdownHeaders = cleaned.lineSequence().any { line ->
            val t = line.trim()
            MD_ROLE_HEADING_REGEX.matches(t) || MD_BOLD_ROLE_REGEX.matches(t)
        }
        return if (hasPlainTextHeaders && !hasMarkdownHeaders) {
            parsePlainTextBackup(cleaned, fileName)
        } else if (extension == "txt" && !hasMarkdownHeaders && !normalizedMime.contains("markdown")) {
            parsePlainTextBackup(cleaned, fileName)
        } else {
            parseMarkdownBackup(cleaned, fileName)
        }
    }

    private fun parseMarkdownBackup(cleaned: String, fileName: String): ImportedVaultBundle {
        val now = System.currentTimeMillis()
        val convId = UUID.randomUUID().toString()
        val lines = cleaned.lines()

        var title = ""
        var modelId = DEFAULT_IMPORT_MODEL
        val parsedBlocks = mutableListOf<Triple<String, String, StringBuilder>>() // role, modelUsed, body

        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            if (parsedBlocks.isEmpty()) {
                if (title.isEmpty() && trimmed.startsWith("# ") && !trimmed.startsWith("##")) {
                    title = trimmed.removePrefix("# ").trim()
                    continue
                }
                val modelMatch = MD_MODEL_META_REGEX.matchEntire(trimmed)
                if (modelMatch != null) {
                    modelId = modelMatch.groupValues[1].trim().ifBlank { DEFAULT_IMPORT_MODEL }
                    continue
                }
            }

            val headingMatch = MD_ROLE_HEADING_REGEX.matchEntire(trimmed)
            if (headingMatch != null) {
                val role = headingMatch.groupValues[1].lowercase(Locale.US)
                val msgModel = headingMatch.groupValues[2].trim()
                parsedBlocks.add(Triple(role, msgModel, StringBuilder()))
                continue
            }

            val boldMatch = MD_BOLD_ROLE_REGEX.matchEntire(trimmed)
            if (boldMatch != null) {
                val role = boldMatch.groupValues[1].lowercase(Locale.US)
                val msgModel = boldMatch.groupValues[2].trim()
                val remainder = boldMatch.groupValues[3]
                val sb = StringBuilder()
                if (remainder.isNotBlank()) sb.append(remainder).append('\n')
                parsedBlocks.add(Triple(role, msgModel, sb))
                continue
            }

            if (parsedBlocks.isNotEmpty()) {
                parsedBlocks.last().third.append(rawLine).append('\n')
            }
        }

        val resolvedTitle = title.ifBlank { titleFromFileName(fileName) }
        val messages = mutableListOf<ChatMessage>()

        if (parsedBlocks.isNotEmpty()) {
            parsedBlocks.forEachIndexed { index, (role, msgModel, bodyBuilder) ->
                var body = bodyBuilder.toString().trim()
                var reasoning = ""

                val thinkingMatch = MD_DETAILS_THINKING_REGEX.find(body)
                if (thinkingMatch != null) {
                    reasoning = thinkingMatch.groupValues[1].trim()
                    body = body.removeRange(thinkingMatch.range).trim()
                }

                val citations = mutableListOf<UrlCitation>()
                val sourcesIdx = if (body.startsWith("**Sources:**")) 0 else body.indexOf("\n**Sources:**")
                if (sourcesIdx >= 0) {
                    val sourcesSection = body.substring(sourcesIdx)
                    body = body.substring(0, sourcesIdx).trim()
                    sourcesSection.lineSequence().forEach { sLine ->
                        val cMatch = MD_CITATION_LINE_REGEX.matchEntire(sLine.trim())
                        if (cMatch != null) {
                            citations.add(
                                UrlCitation(
                                    title = cMatch.groupValues[1].trim(),
                                    url = cMatch.groupValues[2].trim(),
                                ),
                            )
                        }
                    }
                }

                // Strip optional exported _Attachments: ..._ header line while leaving body clean
                if (body.startsWith("_Attachments:")) {
                    body = body.substringAfter('\n', missingDelimiterValue = "").trim()
                }

                if (body.isNotBlank() || reasoning.isNotBlank()) {
                    messages.add(
                        ChatMessage(
                            id = UUID.randomUUID().toString(),
                            conversationId = convId,
                            role = if (role == "user") "user" else "assistant",
                            content = body,
                            reasoningContent = reasoning,
                            citations = citations,
                            modelUsed = if (role == "assistant") msgModel.ifBlank { modelId } else "",
                            createdAt = now + index * 1000L,
                        ),
                    )
                }
            }
        }

        // Generic Markdown document fallback (valid .md file without ### User / ### Assistant markers)
        if (messages.isEmpty()) {
            messages.add(
                ChatMessage(
                    id = UUID.randomUUID().toString(),
                    conversationId = convId,
                    role = "user",
                    content = cleaned,
                    createdAt = now,
                ),
            )
        }

        val conv = Conversation(
            id = convId,
            title = resolvedTitle,
            modelId = modelId,
            createdAt = now,
            updatedAt = now + messages.size * 1000L,
        )
        return ImportedVaultBundle(
            folders = emptyList(),
            conversations = listOf(conv),
            messages = messages,
            sourceFormatLabel = "Markdown (.md)",
            sourceFileName = fileName,
        )
    }

    private fun parsePlainTextBackup(cleaned: String, fileName: String): ImportedVaultBundle {
        val now = System.currentTimeMillis()
        val convId = UUID.randomUUID().toString()
        val lines = cleaned.lines()

        var title = ""
        var modelId = DEFAULT_IMPORT_MODEL
        val parsedBlocks = mutableListOf<Pair<String, StringBuilder>>()

        for ((idx, rawLine) in lines.withIndex()) {
            val trimmed = rawLine.trim()
            val headerMatch = TXT_ROLE_HEADER_REGEX.matchEntire(trimmed)
            if (headerMatch != null) {
                val role = headerMatch.groupValues[1].lowercase(Locale.US)
                parsedBlocks.add(role to StringBuilder())
                continue
            }

            if (parsedBlocks.isEmpty()) {
                if (idx == 0 && trimmed.isNotBlank() && !trimmed.startsWith("Model:", ignoreCase = true)) {
                    title = trimmed
                } else if (trimmed.startsWith("Model:", ignoreCase = true)) {
                    modelId = trimmed.substringAfter(':').trim().ifBlank { DEFAULT_IMPORT_MODEL }
                }
            } else {
                parsedBlocks.last().second.append(rawLine).append('\n')
            }
        }

        val messages = mutableListOf<ChatMessage>()
        parsedBlocks.forEachIndexed { index, (role, bodyBuilder) ->
            val content = bodyBuilder.toString().trim()
            if (content.isNotBlank()) {
                messages.add(
                    ChatMessage(
                        id = UUID.randomUUID().toString(),
                        conversationId = convId,
                        role = if (role == "user") "user" else "assistant",
                        content = content,
                        modelUsed = if (role == "assistant") modelId else "",
                        createdAt = now + index * 1000L,
                    ),
                )
            }
        }

        if (messages.isEmpty()) {
            messages.add(
                ChatMessage(
                    id = UUID.randomUUID().toString(),
                    conversationId = convId,
                    role = "user",
                    content = cleaned,
                    createdAt = now,
                ),
            )
        }

        val conv = Conversation(
            id = convId,
            title = title.ifBlank { titleFromFileName(fileName) },
            modelId = modelId,
            createdAt = now,
            updatedAt = now + messages.size * 1000L,
        )
        return ImportedVaultBundle(
            folders = emptyList(),
            conversations = listOf(conv),
            messages = messages,
            sourceFormatLabel = "Plain Text (.txt)",
            sourceFileName = fileName,
        )
    }

    private fun titleFromFileName(fileName: String): String {
        val base = fileName.substringBeforeLast('.').replace('_', ' ').trim()
        return base.ifBlank { "Imported Chat" }.take(80)
    }

    fun suggestedFilename(baseTitle: String, format: ExportFormat): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val slug = baseTitle.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(28)
            .ifBlank { "aetherrouter_export" }
        return "${slug}_${stamp}.${format.extension}"
    }

    private fun deriveAesKey(
        passphrase: String,
        salt: ByteArray,
        iterations: Int = PBKDF2_ITERATIONS,
    ): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val bytes = factory.generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    }

    private fun folderToJson(f: Folder) = JSONObject().apply {
        put("id", f.id)
        put("name", f.name)
        put("colorHex", f.colorHex)
        put("defaultModelId", f.defaultModelId)
        put("projectInstructions", f.projectInstructions)
        put("updatedAt", f.updatedAt)
    }

    private fun jsonToFolder(o: JSONObject) = Folder(
        id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
        name = o.optString("name", "Imported Folder").ifBlank { "Imported Folder" },
        colorHex = o.optString("colorHex", "#5B7CFA").ifBlank { "#5B7CFA" },
        defaultModelId = o.optString("defaultModelId", ""),
        projectInstructions = o.optString("projectInstructions", ""),
        updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
    )

    private fun conversationToJson(c: Conversation) = JSONObject().apply {
        put("id", c.id)
        put("folderId", c.folderId ?: JSONObject.NULL)
        put("personaId", c.personaId ?: JSONObject.NULL)
        put("activeAgentId", c.activeAgentId ?: JSONObject.NULL)
        put("providerId", c.providerId)
        put("mcpToolsEnabled", c.mcpToolsEnabled)
        put("enabledMcpServerIds", JSONArray().apply { c.enabledMcpServerIds.forEach { put(it) } })
        put("fallbackModelIds", JSONArray().apply { c.fallbackModelIds.forEach { put(it) } })
        put("enabledLorebookIds", JSONArray().apply { c.enabledLorebookIds.forEach { put(it) } })
        put("enabledSkillIds", JSONArray().apply { c.enabledSkillIds.forEach { put(it) } })
        put("disabledGlobalSkillIds", JSONArray().apply { c.disabledGlobalSkillIds.forEach { put(it) } })
        put("contextSummary", c.contextSummary)
        put("summarizedUpToTimestamp", c.summarizedUpToTimestamp)
        put("title", c.title)
        put("modelId", c.modelId)
        put("systemPromptOverride", c.systemPromptOverride)
        put("temperature", c.temperature.toDouble())
        put("topP", c.topP.toDouble())
        put("maxTokens", c.maxTokens)
        put("contextWindowLimit", c.contextWindowLimit)
        put("reasoningEffort", c.reasoningEffort.wireValue)
        put("webSearchEnabled", c.webSearchEnabled)
        put("webSearchMode", c.webSearchMode.name)
        put("webSearchEngine", c.webSearchEngine.wireValue)
        put("webMaxResults", c.webMaxResults)
        put("webMaxTotalResults", c.webMaxTotalResults)
        put("isPinned", c.isPinned)
        put("createdAt", c.createdAt)
        put("updatedAt", c.updatedAt)
    }

    private fun jsonToConversation(o: JSONObject) = Conversation(
        id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
        folderId = o.optNullableString("folderId"),
        personaId = o.optNullableString("personaId"),
        activeAgentId = o.optNullableString("activeAgentId"),
        providerId = o.optString("providerId", "openrouter").ifBlank { "openrouter" },
        mcpToolsEnabled = o.optBoolean("mcpToolsEnabled", false),
        enabledMcpServerIds = o.optStringList("enabledMcpServerIds"),
        fallbackModelIds = o.optStringList("fallbackModelIds"),
        enabledLorebookIds = o.optStringList("enabledLorebookIds"),
        enabledSkillIds = o.optStringList("enabledSkillIds"),
        disabledGlobalSkillIds = o.optStringList("disabledGlobalSkillIds"),
        contextSummary = o.optString("contextSummary", ""),
        summarizedUpToTimestamp = o.optLong("summarizedUpToTimestamp", 0L),
        title = o.optString("title", "Imported Chat").ifBlank { "Imported Chat" },
        modelId = o.optString("modelId", DEFAULT_IMPORT_MODEL).ifBlank { DEFAULT_IMPORT_MODEL },
        systemPromptOverride = o.optString("systemPromptOverride", ""),
        temperature = o.optDouble("temperature", 0.7).toFloat(),
        topP = o.optDouble("topP", 1.0).toFloat(),
        maxTokens = o.optInt("maxTokens", 4096),
        contextWindowLimit = o.optInt("contextWindowLimit", 128_000),
        reasoningEffort = ReasoningEffort.fromWire(o.optString("reasoningEffort")),
        webSearchEnabled = o.optBoolean("webSearchEnabled", true),
        webSearchMode = WebSearchMode.fromString(o.optString("webSearchMode")),
        webSearchEngine = WebSearchEngine.fromWire(o.optString("webSearchEngine")),
        webMaxResults = o.optInt("webMaxResults", 5),
        webMaxTotalResults = o.optInt("webMaxTotalResults", 15),
        isPinned = o.optBoolean("isPinned", false),
        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
        updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
    )

    private fun skillToJson(s: SkillDocument) = JSONObject().apply {
        put("id", s.id)
        put("name", s.name)
        put("slug", s.slug)
        put("description", s.description)
        put("instructionsMarkdown", s.instructionsMarkdown)
        put("tags", JSONArray().apply { s.tags.forEach { put(it) } })
        put("extraFrontmatterYaml", s.extraFrontmatterYaml)
        put(
            "bundledReferences",
            JSONArray().apply {
                s.bundledReferences.forEach { ref ->
                    put(
                        JSONObject().apply {
                            put("path", ref.path)
                            put("content", ref.content)
                        },
                    )
                }
            },
        )
        put("isGlobalDefault", s.isGlobalDefault)
        put("sourceFileName", s.sourceFileName)
        put("updatedAt", s.updatedAt)
    }

    private fun jsonToSkill(o: JSONObject): SkillDocument {
        val refs = buildList {
            val arr = o.optJSONArray("bundledReferences")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val r = arr.optJSONObject(i) ?: continue
                    val path = r.optString("path").trim()
                    val content = r.optString("content")
                    if (path.isNotBlank() && content.isNotBlank()) {
                        add(SkillReferenceDoc(path = path, content = content))
                    }
                }
            }
        }
        val name = o.optString("name", "Imported Skill").ifBlank { "Imported Skill" }
        val rawSlug = o.optString("slug").ifBlank { name }
        return SkillDocument(
            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
            name = name,
            slug = SkillMarkdownCodec.slugify(rawSlug),
            description = o.optString("description", ""),
            instructionsMarkdown = o.optString("instructionsMarkdown", ""),
            tags = o.optStringList("tags"),
            extraFrontmatterYaml = o.optString("extraFrontmatterYaml", ""),
            bundledReferences = refs,
            isGlobalDefault = o.optBoolean("isGlobalDefault", false),
            sourceFileName = o.optString("sourceFileName", ""),
            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
        )
    }

    private fun agentProfileToJson(a: AgentProfile) = JSONObject().apply {
        put("id", a.id)
        put("name", a.name)
        put("tagline", a.tagline)
        put("systemDirective", a.systemDirective)
        put("preferredModelId", a.preferredModelId)
        put("linkedSkillIds", JSONArray().apply { a.linkedSkillIds.forEach { put(it) } })
        put("linkedPersonaId", a.linkedPersonaId ?: JSONObject.NULL)
        put("enablePlannerTool", a.enablePlannerTool)
        put("enableMemoryTools", a.enableMemoryTools)
        put("enableGitHubTools", a.enableGitHubTools)
        put("enableVaultSearchTool", a.enableVaultSearchTool)
        put("enableWebSearch", a.enableWebSearch)
        put("enabledMcpServerIds", JSONArray().apply { a.enabledMcpServerIds.forEach { put(it) } })
        put("enabledWebhookIds", JSONArray().apply { a.enabledWebhookIds.forEach { put(it) } })
        put("maxAutonomousSteps", a.maxAutonomousSteps)
        put("approvalPolicy", a.approvalPolicy.name)
        put("memoryScope", a.memoryScope.name)
        put("updatedAt", a.updatedAt)
    }

    private fun jsonToAgentProfile(o: JSONObject) = AgentProfile(
        id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
        name = o.optString("name", "Imported Agent").ifBlank { "Imported Agent" },
        tagline = o.optString("tagline", ""),
        systemDirective = o.optString("systemDirective", ""),
        preferredModelId = o.optString("preferredModelId", ""),
        linkedSkillIds = o.optStringList("linkedSkillIds"),
        linkedPersonaId = o.optNullableString("linkedPersonaId"),
        enablePlannerTool = o.optBoolean("enablePlannerTool", true),
        enableMemoryTools = o.optBoolean("enableMemoryTools", true),
        enableGitHubTools = o.optBoolean("enableGitHubTools", false),
        enableVaultSearchTool = o.optBoolean("enableVaultSearchTool", true),
        enableWebSearch = o.optBoolean("enableWebSearch", true),
        enabledMcpServerIds = o.optStringList("enabledMcpServerIds"),
        enabledWebhookIds = o.optStringList("enabledWebhookIds"),
        maxAutonomousSteps = o.optInt("maxAutonomousSteps", 12).coerceIn(3, 25),
        approvalPolicy = AgentApprovalPolicy.fromStored(o.optString("approvalPolicy")),
        memoryScope = AgentMemoryScope.fromStored(o.optString("memoryScope")),
        updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
    )

    private fun agentMemoryToJson(m: AgentMemoryEntry) = JSONObject().apply {
        put("id", m.id)
        put("agentId", m.agentId ?: JSONObject.NULL)
        put("category", m.category.name)
        put("key", m.key)
        put("content", m.content)
        put("tags", JSONArray().apply { m.tags.forEach { put(it) } })
        put("createdAt", m.createdAt)
        put("updatedAt", m.updatedAt)
    }

    private fun jsonToAgentMemory(o: JSONObject) = AgentMemoryEntry(
        id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
        agentId = o.optNullableString("agentId"),
        category = AgentMemoryCategory.fromStored(o.optString("category")),
        key = o.optString("key", "note").ifBlank { "note" },
        content = o.optString("content", ""),
        tags = o.optStringList("tags"),
        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
        updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
    )

    private fun customWebhookToJson(w: CustomWebhookTool) = JSONObject().apply {
        put("id", w.id)
        put("name", w.name)
        put("slug", w.slug)
        put("description", w.description)
        put("httpMethod", w.httpMethod)
        put("urlTemplate", w.urlTemplate)
        put(
            "headers",
            JSONArray().apply {
                w.headers.forEach { h ->
                    put(
                        JSONObject().apply {
                            put("name", h.name)
                            put("value", h.value)
                            put("vaultKeyId", h.vaultKeyId ?: JSONObject.NULL)
                            put("useBearerPrefix", h.useBearerPrefix)
                        },
                    )
                }
            },
        )
        put("bodyTemplate", w.bodyTemplate)
        put(
            "parameters",
            JSONArray().apply {
                w.parameters.forEach { p ->
                    put(
                        JSONObject().apply {
                            put("name", p.name)
                            put("type", p.type)
                            put("description", p.description)
                            put("required", p.required)
                        },
                    )
                }
            },
        )
        put("isWriteAction", w.isWriteAction)
        put("isEnabled", w.isEnabled)
        put("updatedAt", w.updatedAt)
    }

    private fun jsonToCustomWebhook(o: JSONObject): CustomWebhookTool {
        val headers = buildList {
            val arr = o.optJSONArray("headers")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val h = arr.optJSONObject(i) ?: continue
                    val name = h.optString("name").trim()
                    if (name.isNotBlank()) {
                        add(
                            WebhookHeaderSpec(
                                name = name,
                                value = h.optString("value", ""),
                                vaultKeyId = h.optNullableString("vaultKeyId"),
                                useBearerPrefix = h.optBoolean("useBearerPrefix", true),
                            ),
                        )
                    }
                }
            }
        }
        val params = buildList {
            val arr = o.optJSONArray("parameters")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val p = arr.optJSONObject(i) ?: continue
                    val name = p.optString("name").trim()
                    if (name.isNotBlank()) {
                        add(
                            WebhookParamSpec(
                                name = name,
                                type = p.optString("type", "string").ifBlank { "string" },
                                description = p.optString("description", ""),
                                required = p.optBoolean("required", true),
                            ),
                        )
                    }
                }
            }
        }
        val name = o.optString("name", "Imported Webhook").ifBlank { "Imported Webhook" }
        val slug = SkillMarkdownCodec.slugify(o.optString("slug").ifBlank { name }, fallback = "webhook")
        return CustomWebhookTool(
            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
            name = name,
            slug = slug,
            description = o.optString("description", ""),
            httpMethod = o.optString("httpMethod", "POST").ifBlank { "POST" },
            urlTemplate = o.optString("urlTemplate", ""),
            headers = headers,
            bodyTemplate = o.optString("bodyTemplate", ""),
            parameters = params,
            isWriteAction = o.optBoolean("isWriteAction", true),
            isEnabled = o.optBoolean("isEnabled", true),
            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
        )
    }

    private fun messageToJson(m: ChatMessage) = JSONObject().apply {
        put("id", m.id)
        put("conversationId", m.conversationId)
        put("role", m.role)
        put("content", m.content)
        put("reasoningContent", m.reasoningContent)
        put("reasoningDetailsJson", m.reasoningDetailsJson)
        put("thinkingDurationMs", m.thinkingDurationMs)
        put("citations", citationsToJsonArray(m.citations))
        put("attachments", attachmentsToJsonArray(m.attachments))
        put("mediaAssets", mediaAssetsToJsonArray(m.mediaAssets))
        put("reactions", reactionsToJsonObject(m.reactions))
        put("modelUsed", m.modelUsed)
        put("promptTokens", m.promptTokens)
        put("completionTokens", m.completionTokens)
        put("toolCallsJson", m.toolCallsJson)
        put("toolCallId", m.toolCallId)
        m.toolMeta?.let { meta ->
            put(
                "toolMeta",
                JSONObject().apply {
                    put("toolName", meta.toolName)
                    put("serverName", meta.serverName)
                    put("serverId", meta.serverId)
                    put("sourceKind", meta.sourceKind)
                    put("argumentsJson", meta.argumentsJson)
                    put("durationMs", meta.durationMs)
                    put("isError", meta.isError)
                },
            )
        }
        put("swipes", swipesToJsonArray(m.swipes))
        put("activeSwipeIndex", m.activeSwipeIndex)
        put("createdAt", m.createdAt)
    }

    private fun jsonToMessage(
        o: JSONObject,
        fallbackConversationId: String? = null,
        fallbackTimestamp: Long = System.currentTimeMillis(),
    ): ChatMessage {
        val convId = o.optString("conversationId").ifBlank {
            fallbackConversationId ?: UUID.randomUUID().toString()
        }
        val role = o.optString("role", "user").ifBlank { "user" }
        return ChatMessage(
            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
            conversationId = convId,
            role = role,
            content = o.optString("content", ""),
            reasoningContent = o.optString("reasoningContent", ""),
            reasoningDetailsJson = o.optString("reasoningDetailsJson", ""),
            thinkingDurationMs = o.optLong("thinkingDurationMs", 0L),
            citations = parseCitations(o.optJSONArray("citations")),
            attachments = parseAttachments(o.optJSONArray("attachments")),
            mediaAssets = parseMediaAssets(o.optJSONArray("mediaAssets")),
            reactions = parseReactions(o.optJSONObject("reactions")),
            modelUsed = o.optString("modelUsed", ""),
            promptTokens = o.optInt("promptTokens", 0),
            completionTokens = o.optInt("completionTokens", 0),
            toolCallsJson = o.optString("toolCallsJson", ""),
            toolCallId = o.optString("toolCallId", ""),
            toolMeta = parseToolMeta(o.optJSONObject("toolMeta")),
            swipes = parseSwipes(o.optJSONArray("swipes")),
            activeSwipeIndex = o.optInt("activeSwipeIndex", 0),
            createdAt = o.optLong("createdAt", fallbackTimestamp),
        )
    }

    private fun citationsToJsonArray(citations: List<UrlCitation>) = JSONArray().apply {
        citations.forEach { c ->
            put(
                JSONObject().apply {
                    put("url", c.url)
                    put("title", c.title)
                    put("snippet", c.snippet)
                },
            )
        }
    }

    private fun parseCitations(arr: JSONArray?): List<UrlCitation> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val url = o.optString("url")
                if (url.isNotBlank()) {
                    add(
                        UrlCitation(
                            url = url,
                            title = o.optString("title", url),
                            snippet = o.optString("snippet", ""),
                        ),
                    )
                }
            }
        }
    }

    private fun attachmentsToJsonArray(attachments: List<ChatAttachment>) = JSONArray().apply {
        attachments.forEach { a ->
            put(
                JSONObject().apply {
                    put("id", a.id)
                    put("displayName", a.displayName)
                    put("mimeType", a.mimeType)
                    put("kind", a.kind.name)
                    put("localFilePath", a.localFilePath)
                    put("previewImagePath", a.previewImagePath)
                    put("extractedText", a.extractedText)
                    put("sizeBytes", a.sizeBytes)
                },
            )
        }
    }

    private fun parseAttachments(arr: JSONArray?): List<ChatAttachment> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    ChatAttachment(
                        id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                        displayName = o.optString("displayName", "Attachment"),
                        mimeType = o.optString("mimeType", "application/octet-stream"),
                        kind = AttachmentKind.fromString(o.optString("kind")),
                        localFilePath = o.optString("localFilePath", ""),
                        previewImagePath = o.optString("previewImagePath", ""),
                        extractedText = o.optString("extractedText", ""),
                        sizeBytes = o.optLong("sizeBytes", 0L),
                    ),
                )
            }
        }
    }

    private fun mediaAssetsToJsonArray(assets: List<InlineMediaAsset>) = JSONArray().apply {
        assets.forEach { m ->
            put(
                JSONObject().apply {
                    put("id", m.id)
                    put("url", m.url)
                    put("kind", m.kind.name)
                    put("mimeType", m.mimeType)
                    put("title", m.title)
                    put("sourceToolName", m.sourceToolName)
                    put("localFilePath", m.localFilePath)
                },
            )
        }
    }

    private fun parseMediaAssets(arr: JSONArray?): List<InlineMediaAsset> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val url = o.optString("url")
                val localPath = o.optString("localFilePath", "")
                if (url.isNotBlank() || localPath.isNotBlank()) {
                    add(
                        InlineMediaAsset(
                            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                            url = url,
                            kind = MediaAssetKind.fromString(o.optString("kind")),
                            mimeType = o.optString("mimeType", ""),
                            title = o.optString("title", ""),
                            sourceToolName = o.optString("sourceToolName", ""),
                            localFilePath = localPath,
                        ),
                    )
                }
            }
        }
    }

    private fun reactionsToJsonObject(reactions: Map<String, Int>) = JSONObject().apply {
        reactions.forEach { (emoji, count) ->
            if (count > 0) put(emoji, count)
        }
    }

    private fun parseReactions(obj: JSONObject?): Map<String, Int> {
        if (obj == null) return emptyMap()
        val result = LinkedHashMap<String, Int>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = obj.optInt(k, 0)
            if (v > 0) result[k] = v
        }
        return result
    }

    private fun parseToolMeta(o: JSONObject?): ToolExecutionMeta? {
        if (o == null) return null
        val toolName = o.optString("toolName")
        if (toolName.isBlank()) return null
        return ToolExecutionMeta(
            toolName = toolName,
            serverName = o.optString("serverName", ""),
            serverId = o.optString("serverId", ""),
            sourceKind = o.optString("sourceKind", "mcp"),
            argumentsJson = o.optString("argumentsJson", "{}"),
            durationMs = o.optLong("durationMs", 0L),
            isError = o.optBoolean("isError", false),
        )
    }

    private fun swipesToJsonArray(swipes: List<MessageSwipe>) = JSONArray().apply {
        swipes.forEach { s ->
            put(
                JSONObject().apply {
                    put("content", s.content)
                    put("reasoningContent", s.reasoningContent)
                    put("reasoningDetailsJson", s.reasoningDetailsJson)
                    put("thinkingDurationMs", s.thinkingDurationMs)
                    put("citations", citationsToJsonArray(s.citations))
                    put("modelUsed", s.modelUsed)
                    put("promptTokens", s.promptTokens)
                    put("completionTokens", s.completionTokens)
                    put("createdAt", s.createdAt)
                },
            )
        }
    }

    private fun parseSwipes(arr: JSONArray?): List<MessageSwipe> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    MessageSwipe(
                        content = o.optString("content", ""),
                        reasoningContent = o.optString("reasoningContent", ""),
                        reasoningDetailsJson = o.optString("reasoningDetailsJson", ""),
                        thinkingDurationMs = o.optLong("thinkingDurationMs", 0L),
                        citations = parseCitations(o.optJSONArray("citations")),
                        modelUsed = o.optString("modelUsed", ""),
                        promptTokens = o.optInt("promptTokens", 0),
                        completionTokens = o.optInt("completionTokens", 0),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                    ),
                )
            }
        }
    }

    private fun JSONObject.optNullableString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key).takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
    }

    private fun JSONObject.optStringList(key: String): List<String> {
        val arr = optJSONArray(key) ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim()
                if (item.isNotEmpty()) add(item)
            }
        }
    }
}
