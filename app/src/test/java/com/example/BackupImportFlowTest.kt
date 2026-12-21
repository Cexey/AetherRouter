package com.example

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.BackupImportErrorCode
import com.example.core.BackupImportException
import com.example.core.CryptoManager
import com.example.core.ExportManager
import com.example.core.ImportedVaultBundle
import com.example.data.local.AetherDatabase
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.Folder
import com.example.data.model.InlineMediaAsset
import com.example.data.model.MediaAssetKind
import com.example.data.model.ToolExecutionMeta
import com.example.data.model.UrlCitation
import com.example.data.repository.VaultRepository
import com.example.network.OpenRouterApiService
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Retrofit
import java.io.File
import java.security.SecureRandom
import javax.crypto.spec.SecretKeySpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupImportFlowTest {

    private lateinit var context: Context
    private lateinit var db: AetherDatabase
    private lateinit var cryptoInstallA: CryptoManager
    private lateinit var cryptoInstallB: CryptoManager
    private lateinit var dummyApi: OpenRouterApiService

    private fun randomAesKey(): SecretKeySpec {
        val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        return SecretKeySpec(bytes, "AES")
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AetherDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        cryptoInstallA = CryptoManager(secretKeyOverride = randomAesKey())
        cryptoInstallB = CryptoManager(secretKeyOverride = randomAesKey())
        dummyApi = Retrofit.Builder()
            .baseUrl("https://openrouter.ai/api/v1/")
            .build()
            .create(OpenRouterApiService::class.java)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `portable passphrase orvault backup survives uninstall and reinstall with different keystore key`() = runTest {
        val exportOldInstall = ExportManager(context, cryptoInstallA)
        val importNewInstall = ExportManager(context, cryptoInstallB)
        val repoNewInstall = VaultRepository(db, cryptoInstallB, dummyApi)

        val folder = Folder(id = "folder-1", name = "Research", colorHex = "#8A2BE2")
        val conv = Conversation(
            id = "conv-v2",
            folderId = folder.id,
            providerId = "custom-openai",
            mcpToolsEnabled = true,
            fallbackModelIds = listOf("openai/gpt-4.1"),
            title = "Quantum Notes",
            modelId = "anthropic/claude-sonnet-4",
            createdAt = 1_700_000_000_000L,
            updatedAt = 1_700_000_050_000L,
        )
        val msgUser = ChatMessage(
            id = "m-1",
            conversationId = conv.id,
            role = "user",
            content = "Summarize entanglement with inline diagram",
            createdAt = 1_700_000_010_000L,
        )
        val msgAssistant = ChatMessage(
            id = "m-2",
            conversationId = conv.id,
            role = "assistant",
            content = "Here is the summary and generated diagram.",
            reasoningContent = "Step 1: explain Bell states.",
            citations = listOf(UrlCitation(url = "https://example.org/bell", title = "Bell States")),
            mediaAssets = listOf(
                InlineMediaAsset(
                    id = "asset-1",
                    url = "https://cdn.example.org/diagram.png",
                    kind = MediaAssetKind.IMAGE,
                    mimeType = "image/png",
                    title = "Entanglement Diagram",
                ),
            ),
            toolMeta = ToolExecutionMeta(
                toolName = "generate_image",
                serverName = "Flux Studio",
                sourceKind = "rest_media",
                durationMs = 1420L,
            ),
            modelUsed = "anthropic/claude-sonnet-4",
            createdAt = 1_700_000_020_000L,
        )

        val payload = exportOldInstall.buildEncryptedVaultPayload(
            folders = listOf(folder),
            conversations = listOf(conv),
            messages = listOf(msgUser, msgAssistant),
            passphrase = "my-strong-reinstall-passphrase",
        )

        // Simulate SAF returning application/octet-stream on a fresh install with a brand-new Keystore key
        val parsed = importNewInstall.parseBackupContent(
            rawText = payload,
            fileName = "aetherrouter_vault_20261221.orvault",
            mimeType = "application/octet-stream",
            passphrase = "my-strong-reinstall-passphrase",
        ).getOrThrow()

        assertEquals(1, parsed.folders.size)
        assertEquals(1, parsed.conversations.size)
        assertEquals(2, parsed.messages.size)
        assertEquals("custom-openai", parsed.conversations[0].providerId)
        assertTrue(parsed.conversations[0].mcpToolsEnabled)
        assertEquals(1, parsed.messages[1].mediaAssets.size)
        assertEquals("generate_image", parsed.messages[1].toolMeta?.toolName)

        val summary = repoNewInstall.importVaultBundleWithSummary(parsed)
        assertEquals(1, summary.foldersImported)
        assertEquals(1, summary.conversationsImported)
        assertEquals(2, summary.messagesImported)
        assertEquals("conv-v2", summary.firstConversationId)

        // Verify EncryptedSearchIndex was rebuilt immediately after import
        val searchHits = repoNewInstall.searchIndex.matchingConversationIds("entanglement")
        assertTrue(searchHits.contains("conv-v2"))
    }

    @Test
    fun `device keystore orvault works on same install and surfaces explicit error after reinstall`() = runTest {
        val exportOldInstall = ExportManager(context, cryptoInstallA)
        val importSameInstall = ExportManager(context, cryptoInstallA)
        val importReinstalled = ExportManager(context, cryptoInstallB)

        val conv = Conversation(id = "conv-local", title = "Local Vault Chat", modelId = "openai/gpt-4.1")
        val msg = ChatMessage(id = "m-local", conversationId = conv.id, role = "user", content = "Secret note")

        val payload = exportOldInstall.buildEncryptedVaultPayload(
            folders = emptyList(),
            conversations = listOf(conv),
            messages = listOf(msg),
            passphrase = "",
        )

        // Backward compatibility: same-install key decrypts cleanly
        val sameResult = importSameInstall.parseBackupContent(payload, fileName = "vault.orvault")
        assertTrue(sameResult.isSuccess)
        assertEquals("Local Vault Chat", sameResult.getOrThrow().conversations.first().title)

        // After uninstall/reinstall: new Keystore key fails with explicit DEVICE_KEY_UNAVAILABLE
        val reinstallResult = importReinstalled.parseBackupContent(payload, fileName = "vault.orvault")
        assertTrue(reinstallResult.isFailure)
        val err = reinstallResult.exceptionOrNull() as? BackupImportException
        assertNotNull(err)
        assertEquals(BackupImportErrorCode.DEVICE_KEY_UNAVAILABLE, err?.code)
        assertTrue(err!!.message.contains("Keystore", ignoreCase = true))
    }

    @Test
    fun `passphrase orvault surfaces PASSPHRASE_REQUIRED and INVALID_PASSPHRASE explicitly`() {
        val manager = ExportManager(context, cryptoInstallA)
        val conv = Conversation(id = "c1", title = "Locked Chat", modelId = "openai/gpt-4.1")
        val payload = manager.buildEncryptedVaultPayload(
            folders = emptyList(),
            conversations = listOf(conv),
            messages = emptyList(),
            passphrase = "correct-horse-battery-staple",
        )

        val missingPass = manager.parseBackupContent(payload, fileName = "backup.orvault", passphrase = "")
        assertTrue(missingPass.isFailure)
        assertEquals(
            BackupImportErrorCode.PASSPHRASE_REQUIRED,
            (missingPass.exceptionOrNull() as? BackupImportException)?.code,
        )

        val wrongPass = manager.parseBackupContent(payload, fileName = "backup.orvault", passphrase = "wrong-password")
        assertTrue(wrongPass.isFailure)
        assertEquals(
            BackupImportErrorCode.INVALID_PASSPHRASE,
            (wrongPass.exceptionOrNull() as? BackupImportException)?.code,
        )
    }

    @Test
    fun `legacy v1 json backup with BOM and unknown keys imports cleanly with v2 defaults`() = runTest {
        val manager = ExportManager(context, cryptoInstallB)
        val repo = VaultRepository(db, cryptoInstallB, dummyApi)

        val legacyV1Json = "\uFEFF" + """
            {
              "format": "aetherrouter_chat_v1",
              "exportedAt": 1700000000000,
              "unknownFutureKey": true,
              "conversation": {
                "id": "legacy-conv-1",
                "folderId": "missing-folder-id",
                "title": "Legacy v1 Chat",
                "modelId": "openai/gpt-4.1",
                "temperature": 0.6,
                "legacyExtraField": "ignored"
              },
              "messages": [
                {
                  "id": "legacy-msg-1",
                  "conversationId": "legacy-conv-1",
                  "role": "user",
                  "content": "Hello from version 1.0!",
                  "unknownMsgField": 42
                }
              ]
            }
        """.trimIndent()

        val parsed = manager.parseBackupContent(
            rawText = legacyV1Json,
            fileName = "legacy_export.json",
            mimeType = "application/octet-stream",
        ).getOrThrow()

        assertEquals(1, parsed.conversations.size)
        assertEquals("openrouter", parsed.conversations[0].providerId)
        assertEquals(false, parsed.conversations[0].mcpToolsEnabled)
        assertTrue(parsed.messages[0].mediaAssets.isEmpty())

        val summary = repo.importVaultBundleWithSummary(parsed)
        assertEquals(1, summary.conversationsImported)
        assertEquals(1, summary.messagesImported)

        val restoredConv = repo.getConversation("legacy-conv-1")
        assertNotNull(restoredConv)
        // Non-existent folderId should be safely cleared rather than stranding the chat
        assertEquals(null, restoredConv?.folderId)
        assertTrue(repo.searchIndex.matchingConversationIds("version 1.0").contains("legacy-conv-1"))
    }

    @Test
    fun `markdown backup round-trip imports via SAF file URI even with octet-stream mime`() = runTest {
        val manager = ExportManager(context, cryptoInstallB)
        val repo = VaultRepository(db, cryptoInstallB, dummyApi)

        val conv = Conversation(
            id = "md-orig",
            title = "Cyber Noir Plotting",
            modelId = "anthropic/claude-sonnet-4",
        )
        val messages = listOf(
            ChatMessage(
                id = "md-m1",
                conversationId = conv.id,
                role = "user",
                content = "Give me an opening line for chapter one.",
                createdAt = 1_700_000_000_000L,
            ),
            ChatMessage(
                id = "md-m2",
                conversationId = conv.id,
                role = "assistant",
                content = "Neon rain hissed against the rooftop glass.",
                reasoningContent = "Establish atmosphere immediately.",
                citations = listOf(UrlCitation(url = "https://example.com/noir", title = "Noir Tropes")),
                modelUsed = "anthropic/claude-sonnet-4",
                createdAt = 1_700_000_010_000L,
            ),
        )

        val markdown = manager.formatConversationAsMarkdown(conv, messages, use24HourClock = false)
        val tempFile = File(context.cacheDir, "cyber_noir_20261221.md").apply {
            writeText(markdown, Charsets.UTF_8)
        }

        val parsed = manager.readAndParseImportUri(Uri.fromFile(tempFile)).getOrThrow()
        assertEquals("Markdown (.md)", parsed.sourceFormatLabel)
        assertEquals(1, parsed.conversations.size)
        assertEquals("Cyber Noir Plotting", parsed.conversations[0].title)
        assertEquals("anthropic/claude-sonnet-4", parsed.conversations[0].modelId)
        assertEquals(2, parsed.messages.size)
        assertEquals("user", parsed.messages[0].role)
        assertEquals("assistant", parsed.messages[1].role)
        assertEquals("Establish atmosphere immediately.", parsed.messages[1].reasoningContent)
        assertEquals(1, parsed.messages[1].citations.size)
        assertEquals("https://example.com/noir", parsed.messages[1].citations[0].url)

        val summary = repo.importVaultBundleWithSummary(parsed)
        assertEquals(1, summary.conversationsImported)
        assertEquals(2, summary.messagesImported)
        assertTrue(repo.searchIndex.matchingConversationIds("rooftop glass").contains(parsed.conversations[0].id))
    }

    @Test
    fun `malformed, empty, and unrecognized files return explicit BackupImportException codes`() {
        val manager = ExportManager(context, cryptoInstallA)

        val emptyRes = manager.parseBackupContent("   ", fileName = "empty.json")
        assertEquals(
            BackupImportErrorCode.EMPTY_FILE,
            (emptyRes.exceptionOrNull() as? BackupImportException)?.code,
        )

        val corruptJsonRes = manager.parseBackupContent("{not valid json", fileName = "broken.json")
        assertEquals(
            BackupImportErrorCode.CORRUPT_PAYLOAD,
            (corruptJsonRes.exceptionOrNull() as? BackupImportException)?.code,
        )

        val unknownJsonRes = manager.parseBackupContent("""{"foo":"bar"}""", fileName = "random.json")
        assertEquals(
            BackupImportErrorCode.UNSUPPORTED_FORMAT,
            (unknownJsonRes.exceptionOrNull() as? BackupImportException)?.code,
        )
    }

    @Test
    fun `importVaultBundleWithSummary protects foreign keys when orphan messages exist`() = runTest {
        val repo = VaultRepository(db, cryptoInstallB, dummyApi)
        val orphanBundle = ImportedVaultBundle(
            folders = emptyList(),
            conversations = emptyList(),
            messages = listOf(
                ChatMessage(
                    id = "orphan-msg-1",
                    conversationId = "missing-conv-id",
                    role = "user",
                    content = "Orphaned message still safely restored",
                ),
            ),
        )

        val summary = repo.importVaultBundleWithSummary(orphanBundle)
        assertEquals(1, summary.conversationsImported)
        assertEquals(1, summary.messagesImported)
        assertEquals("missing-conv-id", summary.firstConversationId)
        assertTrue(repo.searchIndex.matchingConversationIds("Orphaned message").contains("missing-conv-id"))
    }
}
