package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.AgentToolEngine
import com.example.core.CryptoManager
import com.example.core.ExportManager
import com.example.data.local.AetherDatabase
import com.example.data.model.AgentApprovalPolicy
import com.example.data.model.AgentMemoryCategory
import com.example.data.model.AgentMemoryEntry
import com.example.data.model.AgentMemoryScope
import com.example.data.model.AgentPlanStepStatus
import com.example.data.model.AgentProfile
import com.example.data.model.AgentToolRiskLevel
import com.example.data.model.Conversation
import com.example.data.model.CustomWebhookTool
import com.example.data.model.VaultApiKey
import com.example.data.model.WebhookHeaderSpec
import com.example.data.model.WebhookParamSpec
import com.example.data.repository.VaultRepository
import com.example.network.CustomWebhookClient
import com.example.network.OpenRouterApiService
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Retrofit
import java.security.SecureRandom
import javax.crypto.spec.SecretKeySpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AgentSystemTest {

    private lateinit var context: Context
    private lateinit var db: AetherDatabase
    private lateinit var cryptoA: CryptoManager
    private lateinit var cryptoB: CryptoManager
    private lateinit var dummyApi: OpenRouterApiService
    private lateinit var webhookClient: CustomWebhookClient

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
        cryptoA = CryptoManager(secretKeyOverride = randomAesKey())
        cryptoB = CryptoManager(secretKeyOverride = randomAesKey())
        dummyApi = Retrofit.Builder()
            .baseUrl("https://openrouter.ai/api/v1/")
            .build()
            .create(OpenRouterApiService::class.java)
        webhookClient = CustomWebhookClient(OkHttpClient())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `approval policy classifies read vs write vs spend and respects session approvals`() {
        val getWebhook = CustomWebhookTool(
            id = "wh-get",
            name = "Status Check",
            slug = "status_check",
            httpMethod = "GET",
            urlTemplate = "https://api.example.com/status",
            isWriteAction = false,
        )
        val postWebhook = CustomWebhookTool(
            id = "wh-post",
            name = "Deploy Hook",
            slug = "deploy_hook",
            httpMethod = "POST",
            urlTemplate = "https://api.example.com/deploy",
            isWriteAction = true,
        )

        assertEquals(AgentToolRiskLevel.READ, AgentToolEngine.classifyToolRisk(AgentToolEngine.TOOL_GH_READ_FILE))
        assertEquals(AgentToolRiskLevel.WRITE, AgentToolEngine.classifyToolRisk(AgentToolEngine.TOOL_GH_COMMIT_FILE))
        assertEquals(AgentToolRiskLevel.WRITE, AgentToolEngine.classifyToolRisk(AgentToolEngine.TOOL_MEMORY_DELETE))
        assertEquals(AgentToolRiskLevel.READ, AgentToolEngine.classifyToolRisk(getWebhook.wireToolName(), webhook = getWebhook))
        assertEquals(AgentToolRiskLevel.WRITE, AgentToolEngine.classifyToolRisk(postWebhook.wireToolName(), webhook = postWebhook))
        assertEquals(AgentToolRiskLevel.SPEND, AgentToolEngine.classifyToolRisk("media_gen", isRestMediaTool = true))

        // AUTO_READ_CONFIRM_WRITE: reads auto-run, writes pause unless session-approved
        assertFalse(
            AgentToolEngine.requiresUserApproval(
                toolName = AgentToolEngine.TOOL_GH_READ_FILE,
                riskLevel = AgentToolRiskLevel.READ,
                policy = AgentApprovalPolicy.AUTO_READ_CONFIRM_WRITE,
                sessionApprovedKeys = emptySet(),
                sessionApprovalKey = "gh_read",
            ),
        )
        assertTrue(
            AgentToolEngine.requiresUserApproval(
                toolName = AgentToolEngine.TOOL_GH_COMMIT_FILE,
                riskLevel = AgentToolRiskLevel.WRITE,
                policy = AgentApprovalPolicy.AUTO_READ_CONFIRM_WRITE,
                sessionApprovedKeys = emptySet(),
                sessionApprovalKey = "github_commit:owner/repo:main",
            ),
        )
        assertFalse(
            AgentToolEngine.requiresUserApproval(
                toolName = AgentToolEngine.TOOL_GH_COMMIT_FILE,
                riskLevel = AgentToolRiskLevel.WRITE,
                policy = AgentApprovalPolicy.AUTO_READ_CONFIRM_WRITE,
                sessionApprovedKeys = setOf("github_commit:owner/repo:main"),
                sessionApprovalKey = "github_commit:owner/repo:main",
            ),
        )

        // CONFIRM_ALL gates reads too, except non-blocking visual planner tools
        assertTrue(
            AgentToolEngine.requiresUserApproval(
                toolName = AgentToolEngine.TOOL_GH_READ_FILE,
                riskLevel = AgentToolRiskLevel.READ,
                policy = AgentApprovalPolicy.CONFIRM_ALL,
                sessionApprovedKeys = emptySet(),
                sessionApprovalKey = "gh_read",
            ),
        )
        assertFalse(
            AgentToolEngine.requiresUserApproval(
                toolName = AgentToolEngine.TOOL_SET_PLAN,
                riskLevel = AgentToolRiskLevel.READ,
                policy = AgentApprovalPolicy.CONFIRM_ALL,
                sessionApprovedKeys = emptySet(),
                sessionApprovalKey = "plan",
            ),
        )

        // AUTO_WITH_CAP never blocks
        assertFalse(
            AgentToolEngine.requiresUserApproval(
                toolName = AgentToolEngine.TOOL_GH_COMMIT_FILE,
                riskLevel = AgentToolRiskLevel.WRITE,
                policy = AgentApprovalPolicy.AUTO_WITH_CAP,
                sessionApprovedKeys = emptySet(),
                sessionApprovalKey = "github_commit:owner/repo:main",
            ),
        )
    }

    @Test
    fun `planner tool parsing advances next step cleanly and builds commit approval preview`() {
        val (goal, steps) = AgentToolEngine.parseSetPlanArgs(
            """{"goal":"Audit release notes","steps":["Inspect README","Check changelog","Commit fix"]}""",
        )
        assertEquals("Audit release notes", goal)
        assertEquals(3, steps.size)
        assertEquals(AgentPlanStepStatus.IN_PROGRESS, steps[0].status)
        assertEquals(AgentPlanStepStatus.PENDING, steps[1].status)

        val (afterStep1, msg) = AgentToolEngine.applyUpdateStepArgs(
            existingSteps = steps,
            argumentsJson = """{"step_index":1,"status":"done","detail":"Read README.md"}""",
        )
        assertTrue(msg.contains("Inspect README"))
        assertEquals(AgentPlanStepStatus.DONE, afterStep1[0].status)
        assertEquals("Read README.md", afterStep1[0].detail)
        assertEquals(AgentPlanStepStatus.IN_PROGRESS, afterStep1[1].status)

        val commitSpec = AgentToolEngine.buildGitHubCommitApprovalSpec(
            """{"owner":"cexey","repo":"AetherRouter","branch":"main","path":"README.md","commit_message":"Docs update","content":"# AetherRouter\nUpdated."}""",
        )
        assertEquals(AgentToolRiskLevel.WRITE, commitSpec.riskLevel)
        assertEquals("cexey/AetherRouter@main → README.md", commitSpec.targetDetail)
        assertTrue(commitSpec.payloadPreview.contains("Docs update"))
        assertTrue(commitSpec.payloadPreview.contains("# AetherRouter"))
    }

    @Test
    fun `custom webhook client enforces HTTPS remotely, allows LAN HTTP, interpolates params, and scrubs Vault secrets`() {
        // Remote HTTP rejected
        val remoteHttp = runCatching { webhookClient.validateWebhookUrl("http://example.com/hook") }
        assertTrue(remoteHttp.isFailure)

        // Remote HTTPS accepted
        assertEquals("https", webhookClient.validateWebhookUrl("https://hooks.example.com/notify").scheme)

        // Localhost / LAN HTTP accepted
        assertEquals("http", webhookClient.validateWebhookUrl("http://192.168.1.42:8123/api/webhook").scheme)
        assertEquals("http", webhookClient.validateWebhookUrl("http://localhost:5678/webhook/test").scheme)

        val vaultKey = VaultApiKey(
            id = "vk_secret_1",
            label = "n8n Prod Token",
            secretValue = "sk_super_secret_token_999",
        )
        val webhook = CustomWebhookTool(
            id = "wh-1",
            name = "Notify Ops",
            slug = "notify_ops",
            httpMethod = "POST",
            urlTemplate = "https://hooks.example.com/events/{{channel}}?token={{secret:vk_secret_1}}",
            headers = listOf(
                WebhookHeaderSpec(name = "Authorization", vaultKeyId = vaultKey.id, useBearerPrefix = true),
            ),
            bodyTemplate = """{"message":"{{msg}}"}""",
            parameters = listOf(
                WebhookParamSpec("channel", "string", "Target channel", true),
                WebhookParamSpec("msg", "string", "Message text", true),
            ),
            isWriteAction = true,
        )

        val preview = webhookClient.renderRedactedPreview(
            webhook = webhook,
            args = mapOf("channel" to "release ops", "msg" to "Line 1\n\"Quoted\""),
            vaultKeys = listOf(vaultKey),
        ).getOrThrow()

        assertTrue(preview.renderedUrl.contains("release%20ops"))
        assertFalse(preview.renderedUrl.contains("sk_super_secret_token_999"))
        assertTrue(preview.renderedUrl.contains("[REDACTED_VAULT_SECRET]"))
        assertTrue(preview.redactedHeadersSummary.contains("n8n Prod Token"))
        assertFalse(preview.redactedHeadersSummary.contains("sk_super_secret_token_999"))
        assertTrue(preview.renderedBody.contains("""Line 1\n\"Quoted\""""))
    }

    @Test
    fun `agent profiles, encrypted memories, and custom webhooks persist in Room and round-trip through v4 orvault backup`() = runTest {
        val repoA = VaultRepository(db, cryptoA, dummyApi)
        val exportA = ExportManager(context, cryptoA)
        val importB = ExportManager(context, cryptoB)

        val webhook = CustomWebhookTool(
            id = "wh-ops-1",
            name = "Trigger CI",
            slug = "trigger_ci",
            description = "Dispatches nightly build webhook",
            httpMethod = "POST",
            urlTemplate = "https://ci.example.com/dispatch/{{branch}}",
            bodyTemplate = """{"branch":"{{branch}}"}""",
            parameters = listOf(WebhookParamSpec("branch", "string", "Git branch", true)),
            isWriteAction = true,
        )
        repoA.upsertCustomWebhook(webhook)

        val agent = AgentProfile(
            id = "agent-gh-1",
            name = "Repo Engineer",
            tagline = "Audits & patches Kotlin repos",
            systemDirective = "Always read files before committing.",
            preferredModelId = "anthropic/claude-sonnet-4",
            enablePlannerTool = true,
            enableMemoryTools = true,
            enableGitHubTools = true,
            enabledWebhookIds = listOf(webhook.id),
            maxAutonomousSteps = 16,
            approvalPolicy = AgentApprovalPolicy.AUTO_READ_CONFIRM_WRITE,
            memoryScope = AgentMemoryScope.GLOBAL_AND_AGENT,
        )
        repoA.upsertAgentProfile(agent)

        val globalMem = AgentMemoryEntry(
            id = "mem-global-1",
            agentId = null,
            category = AgentMemoryCategory.PREFERENCE,
            key = "units",
            content = "Always use US standard measurements (inches, feet, miles).",
        )
        val agentMem = AgentMemoryEntry(
            id = "mem-agent-1",
            agentId = agent.id,
            category = AgentMemoryCategory.PROJECT,
            key = "main_repo",
            content = "Primary Android repo is AetherRouter on branch main.",
        )
        val otherAgentMem = AgentMemoryEntry(
            id = "mem-other-1",
            agentId = "different-agent-id",
            category = AgentMemoryCategory.FACT,
            key = "secret_note",
            content = "Isolated to another agent.",
        )
        repoA.upsertAgentMemory(globalMem)
        repoA.upsertAgentMemory(agentMem)
        repoA.upsertAgentMemory(otherAgentMem)

        // Verify recall scoping
        val recalledBoth = repoA.recallMemoriesForAgent(agent.id, AgentMemoryScope.GLOBAL_AND_AGENT, query = "")
        assertEquals(2, recalledBoth.size)
        assertTrue(recalledBoth.none { it.id == otherAgentMem.id })

        val recalledOnlyAgent = repoA.recallMemoriesForAgent(agent.id, AgentMemoryScope.AGENT_ONLY, query = "AetherRouter")
        assertEquals(1, recalledOnlyAgent.size)
        assertEquals("main_repo", recalledOnlyAgent.first().key)

        val conv = Conversation(
            id = "conv-agent-1",
            title = "Autonomous Release Check",
            modelId = "anthropic/claude-sonnet-4",
            activeAgentId = agent.id,
        )
        repoA.updateConversation(conv)

        val snapshot = repoA.exportFullVaultSnapshot()
        assertEquals(1, snapshot.agentProfiles.size)
        assertEquals(3, snapshot.agentMemories.size)
        assertEquals(1, snapshot.customWebhooks.size)

        val payload = exportA.buildEncryptedVaultPayload(
            folders = snapshot.folders,
            conversations = snapshot.conversations,
            messages = snapshot.messages,
            passphrase = "agent-v4-backup-pass",
            skills = snapshot.skills,
            agentProfiles = snapshot.agentProfiles,
            agentMemories = snapshot.agentMemories,
            customWebhooks = snapshot.customWebhooks,
        )

        val parsedBundle = importB.parseBackupContent(
            rawText = payload,
            fileName = "aether_v4_agents.orvault",
            mimeType = "application/octet-stream",
            passphrase = "agent-v4-backup-pass",
        ).getOrThrow()

        assertEquals(1, parsedBundle.agentProfiles.size)
        assertEquals(3, parsedBundle.agentMemories.size)
        assertEquals(1, parsedBundle.customWebhooks.size)
        assertEquals(agent.id, parsedBundle.conversations.first().activeAgentId)

        val dbB = Room.inMemoryDatabaseBuilder(context, AetherDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repoB = VaultRepository(dbB, cryptoB, dummyApi)
            val summary = repoB.importVaultBundleWithSummary(parsedBundle)
            assertEquals(1, summary.agentsImported)
            assertEquals(3, summary.memoriesImported)
            assertEquals(1, summary.webhooksImported)

            // Deleting webhook removes its reference from AgentProfile
            repoB.deleteCustomWebhook(webhook.id)
            assertTrue(repoB.getCustomWebhooksOnce().isEmpty())
            val cleanedAgent = repoB.getAgentProfileById(agent.id)
            assertNotNull(cleanedAgent)
            assertTrue(cleanedAgent!!.enabledWebhookIds.isEmpty())

            // Deleting agent clears activeAgentId on conversation
            repoB.deleteAgentProfile(agent.id)
            assertNull(repoB.getAgentProfileById(agent.id))
            val updatedConv = repoB.getConversation(conv.id)
            assertNotNull(updatedConv)
            assertNull(updatedConv!!.activeAgentId)
        } finally {
            dbB.close()
        }
    }
}
