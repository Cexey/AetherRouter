package com.example.data.model

import java.util.Locale
import java.util.UUID

enum class AgentApprovalPolicy(val displayName: String, val subtitle: String) {
    AUTO_READ_CONFIRM_WRITE(
        displayName = "Auto-run reads, approve writes & spend",
        subtitle = "Research, memory recall, and GET calls run automatically; commits, mutating webhooks, and paid tools ask first.",
    ),
    CONFIRM_ALL(
        displayName = "Approve every tool call",
        subtitle = "Pause and ask for confirmation before executing any external or local agent tool.",
    ),
    AUTO_WITH_CAP(
        displayName = "Autonomous within step cap",
        subtitle = "Run all enabled tools automatically up to the profile's max autonomous step budget.",
    ),
    ;

    companion object {
        fun fromStored(raw: String): AgentApprovalPolicy =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }
                ?: AUTO_READ_CONFIRM_WRITE
    }
}

enum class AgentMemoryScope(val displayName: String) {
    GLOBAL_AND_AGENT("Global + Agent Memory"),
    AGENT_ONLY("This Agent Only"),
    ;

    companion object {
        fun fromStored(raw: String): AgentMemoryScope =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }
                ?: GLOBAL_AND_AGENT
    }
}

enum class AgentMemoryCategory(val label: String) {
    FACT("Fact"),
    PREFERENCE("Preference"),
    PROJECT("Project"),
    TASK("Task"),
    ;

    companion object {
        fun fromStored(raw: String): AgentMemoryCategory =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) || it.label.equals(raw.trim(), ignoreCase = true) }
                ?: FACT
    }
}

enum class AgentToolRiskLevel(val badgeLabel: String) {
    READ("Read-Only"),
    WRITE("Write Action"),
    SPEND("Paid Tool"),
}

enum class AgentRunStatus(val label: String) {
    IDLE("Ready"),
    PLANNING("Planning"),
    RUNNING("Running"),
    PAUSED("Paused"),
    AWAITING_APPROVAL("Approval Needed"),
    COMPLETED("Completed"),
    STOPPED("Stopped"),
    FAILED("Failed"),
}

enum class AgentPlanStepStatus(val wireValue: String) {
    PENDING("pending"),
    IN_PROGRESS("in_progress"),
    DONE("done"),
    FAILED("failed"),
    ;

    companion object {
        fun fromWire(raw: String): AgentPlanStepStatus = when (raw.trim().lowercase(Locale.US)) {
            "in_progress", "running", "active" -> IN_PROGRESS
            "done", "completed", "complete" -> DONE
            "failed", "error", "skipped" -> FAILED
            else -> PENDING
        }
    }
}

data class AgentPlanStep(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val status: AgentPlanStepStatus = AgentPlanStepStatus.PENDING,
    val detail: String = "",
)

data class AgentProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val tagline: String = "",
    val systemDirective: String = "",
    val preferredModelId: String = "",
    val linkedSkillIds: List<String> = emptyList(),
    val linkedPersonaId: String? = null,
    val enablePlannerTool: Boolean = true,
    val enableMemoryTools: Boolean = true,
    val enableGitHubTools: Boolean = false,
    val enableVaultSearchTool: Boolean = true,
    val enableWebSearch: Boolean = true,
    val enabledMcpServerIds: List<String> = emptyList(),
    val enabledWebhookIds: List<String> = emptyList(),
    val maxAutonomousSteps: Int = 12,
    val approvalPolicy: AgentApprovalPolicy = AgentApprovalPolicy.AUTO_READ_CONFIRM_WRITE,
    val memoryScope: AgentMemoryScope = AgentMemoryScope.GLOBAL_AND_AGENT,
    val updatedAt: Long = System.currentTimeMillis(),
) {
    fun enabledToolSummary(): String {
        val parts = mutableListOf<String>()
        if (enablePlannerTool) parts.add("Planner")
        if (enableMemoryTools) parts.add("Memory")
        if (enableGitHubTools) parts.add("GitHub")
        if (enableVaultSearchTool) parts.add("Vault")
        if (enableWebSearch) parts.add("Web")
        if (enabledWebhookIds.isNotEmpty()) parts.add("${enabledWebhookIds.size} Webhook${if (enabledWebhookIds.size == 1) "" else "s"}")
        if (enabledMcpServerIds.isNotEmpty()) parts.add("${enabledMcpServerIds.size} MCP")
        return parts.joinToString(" • ").ifBlank { "Chat Only" }
    }
}

data class AgentMemoryEntry(
    val id: String = UUID.randomUUID().toString(),
    val agentId: String? = null, // null = Global memory shared across all agents
    val category: AgentMemoryCategory = AgentMemoryCategory.FACT,
    val key: String,
    val content: String,
    val tags: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

data class WebhookParamSpec(
    val name: String,
    val type: String = "string", // "string" | "number" | "boolean"
    val description: String = "",
    val required: Boolean = true,
)

data class WebhookHeaderSpec(
    val name: String,
    val value: String = "",
    val vaultKeyId: String? = null,
    val useBearerPrefix: Boolean = true,
)

data class CustomWebhookTool(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val slug: String,
    val description: String = "",
    val httpMethod: String = "POST", // GET, POST, PUT, PATCH, DELETE
    val urlTemplate: String,
    val headers: List<WebhookHeaderSpec> = emptyList(),
    val bodyTemplate: String = "",
    val parameters: List<WebhookParamSpec> = emptyList(),
    val isWriteAction: Boolean = true,
    val isEnabled: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis(),
) {
    fun normalizedMethod(): String = httpMethod.trim().uppercase(Locale.US).ifBlank { "POST" }

    fun effectiveRiskLevel(): AgentToolRiskLevel {
        val method = normalizedMethod()
        return if (isWriteAction || method != "GET") AgentToolRiskLevel.WRITE else AgentToolRiskLevel.READ
    }

    fun wireToolName(): String {
        val clean = slug.trim().lowercase(Locale.US)
            .replace(Regex("[^a-z0-9_]+"), "_")
            .trim('_')
            .ifBlank { "webhook" }
            .take(36)
        val suffix = id.filter { it.isLetterOrDigit() }.take(6).lowercase(Locale.US)
        return "webhook_${clean}_$suffix"
    }
}

data class PendingAgentApproval(
    val id: String = UUID.randomUUID().toString(),
    val toolName: String,
    val displayTitle: String,
    val sourceLabel: String,
    val riskLevel: AgentToolRiskLevel,
    val summary: String,
    val targetDetail: String = "",
    val payloadPreview: String = "",
    val sessionApprovalKey: String,
    val onApproveOnce: () -> Unit,
    val onApproveForRun: () -> Unit,
    val onDeny: (reason: String) -> Unit,
)

data class AgentRunState(
    val runId: String = "",
    val agentId: String? = null,
    val agentName: String = "",
    val goalSummary: String = "",
    val status: AgentRunStatus = AgentRunStatus.IDLE,
    val currentStep: Int = 0,
    val maxSteps: Int = 12,
    val planSteps: List<AgentPlanStep> = emptyList(),
    val activeActionLabel: String = "",
    val lastError: String = "",
    val startedAtMs: Long = 0L,
    val queuedSteeringNote: String = "",
) {
    val isActiveRun: Boolean
        get() = status == AgentRunStatus.PLANNING ||
            status == AgentRunStatus.RUNNING ||
            status == AgentRunStatus.PAUSED ||
            status == AgentRunStatus.AWAITING_APPROVAL
}

data class AgentStarterTemplate(
    val id: String,
    val name: String,
    val tagline: String,
    val badge: String,
    val profile: AgentProfile,
)

val AGENT_STARTER_TEMPLATES: List<AgentStarterTemplate> = listOf(
    AgentStarterTemplate(
        id = "starter_research_analyst",
        name = "Deep Research Analyst",
        tagline = "Plans multi-source web dives, cross-checks claims, and remembers key findings.",
        badge = "Web + Memory",
        profile = AgentProfile(
            name = "Deep Research Analyst",
            tagline = "Autonomous web researcher with structured plans and persistent notes",
            systemDirective = """
                You are an autonomous research analyst operating inside AetherRouter.
                1. Start complex questions by calling `agent_set_plan` with 3-5 clear verification steps.
                2. Use Live Web Search / Fetch to verify primary sources and cross-check dates, numbers, and claims.
                3. Save durable discoveries or user research interests with `memory_save` so future sessions build on prior work.
                4. Update step progress via `agent_update_step` as you advance, then deliver a crisp cited executive brief.
            """.trimIndent(),
            enablePlannerTool = true,
            enableMemoryTools = true,
            enableGitHubTools = false,
            enableVaultSearchTool = true,
            enableWebSearch = true,
            maxAutonomousSteps = 12,
            approvalPolicy = AgentApprovalPolicy.AUTO_READ_CONFIRM_WRITE,
        ),
    ),
    AgentStarterTemplate(
        id = "starter_github_engineer",
        name = "GitHub Repo Engineer",
        tagline = "Inspects repo files, audits architecture, and proposes clean approval-gated commits.",
        badge = "GitHub + Plan",
        profile = AgentProfile(
            name = "GitHub Repo Engineer",
            tagline = "Reads codebases directly from GitHub and drafts clean, reviewed commits",
            systemDirective = """
                You are a senior software engineering agent connected directly to the user's GitHub repositories.
                1. Create a concise plan with `agent_set_plan` before exploring multi-file changes.
                2. Read repository structure and source files using `github_list_repos`, `github_list_files`, and `github_read_file` before proposing edits.
                3. Never guess file contents—inspect the exact file first, verify edge cases, and keep diffs surgical.
                4. When committing via `github_commit_file`, write clear commit messages and complete, compilable file content (user approval is required before push).
            """.trimIndent(),
            enablePlannerTool = true,
            enableMemoryTools = true,
            enableGitHubTools = true,
            enableVaultSearchTool = true,
            enableWebSearch = true,
            maxAutonomousSteps = 16,
            approvalPolicy = AgentApprovalPolicy.AUTO_READ_CONFIRM_WRITE,
        ),
    ),
    AgentStarterTemplate(
        id = "starter_webhook_ops",
        name = "Webhook Ops Automator",
        tagline = "Orchestrates custom REST webhooks, n8n/Zapier flows, and MCP actions safely.",
        badge = "Webhooks + MCP",
        profile = AgentProfile(
            name = "Webhook Ops Automator",
            tagline = "Triggers HTTPS APIs, automation webhooks, and MCP tools with write guardrails",
            systemDirective = """
                You are an operations automation agent inside AetherRouter.
                1. Outline your workflow via `agent_set_plan` and check existing notes with `memory_recall`.
                2. Gather required inputs via read-only GET webhooks or web tools before invoking mutating POST/PUT/DELETE webhooks.
                3. Clearly explain the exact payload and side effects before invoking any write action so the user can review the approval sheet quickly.
                4. Summarize HTTP statuses, IDs returned, and any follow-up checks once complete.
            """.trimIndent(),
            enablePlannerTool = true,
            enableMemoryTools = true,
            enableGitHubTools = false,
            enableVaultSearchTool = true,
            enableWebSearch = true,
            maxAutonomousSteps = 12,
            approvalPolicy = AgentApprovalPolicy.AUTO_READ_CONFIRM_WRITE,
        ),
    ),
    AgentStarterTemplate(
        id = "starter_chief_of_staff",
        name = "Executive Chief of Staff",
        tagline = "Searches encrypted vault history, tracks ongoing projects, and keeps long-term memory sharp.",
        badge = "Vault + Memory",
        profile = AgentProfile(
            name = "Executive Chief of Staff",
            tagline = "Cross-chat memory keeper, project organizer, and daily strategic partner",
            systemDirective = """
                You are the user's high-velocity executive chief of staff inside AetherRouter.
                1. Recall relevant user preferences, active projects, and deadlines via `memory_recall` and `vault_search_chats`.
                2. Capture new commitments, preferences, and project milestones with `memory_save` using clean descriptive keys.
                3. Break complex multi-step objectives into an actionable plan via `agent_set_plan`, execute methodically, and close with concrete next actions.
            """.trimIndent(),
            enablePlannerTool = true,
            enableMemoryTools = true,
            enableGitHubTools = false,
            enableVaultSearchTool = true,
            enableWebSearch = true,
            maxAutonomousSteps = 10,
            approvalPolicy = AgentApprovalPolicy.AUTO_READ_CONFIRM_WRITE,
        ),
    ),
)
