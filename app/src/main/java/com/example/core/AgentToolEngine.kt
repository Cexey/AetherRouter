package com.example.core

import com.example.data.model.AgentApprovalPolicy
import com.example.data.model.AgentMemoryCategory
import com.example.data.model.AgentMemoryEntry
import com.example.data.model.AgentPlanStep
import com.example.data.model.AgentPlanStepStatus
import com.example.data.model.AgentProfile
import com.example.data.model.AgentToolRiskLevel
import com.example.data.model.CustomWebhookTool
import com.example.data.model.McpToolDef
import com.example.data.model.VaultApiKey
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class AgentApprovalPreviewSpec(
    val displayTitle: String,
    val sourceLabel: String,
    val riskLevel: AgentToolRiskLevel,
    val summary: String,
    val targetDetail: String,
    val payloadPreview: String,
    val sessionApprovalKey: String,
)

/**
 * Pure Kotlin registry, prompt composer, risk/approval classifier, and schema factory
 * for AetherRouter's built-in Autonomous Agent tools (Planner, Memory, GitHub, Vault Search, Webhooks).
 */
object AgentToolEngine {

    // Built-in wire tool names
    const val TOOL_SET_PLAN = "agent_set_plan"
    const val TOOL_UPDATE_STEP = "agent_update_step"
    const val TOOL_MEMORY_SAVE = "memory_save"
    const val TOOL_MEMORY_RECALL = "memory_recall"
    const val TOOL_MEMORY_DELETE = "memory_delete"
    const val TOOL_VAULT_SEARCH = "vault_search_chats"
    const val TOOL_GH_LIST_REPOS = "github_list_repos"
    const val TOOL_GH_LIST_BRANCHES = "github_list_branches"
    const val TOOL_GH_LIST_FILES = "github_list_files"
    const val TOOL_GH_READ_FILE = "github_read_file"
    const val TOOL_GH_COMMIT_FILE = "github_commit_file"

    fun isBuiltInAgentTool(name: String): Boolean = name in setOf(
        TOOL_SET_PLAN,
        TOOL_UPDATE_STEP,
        TOOL_MEMORY_SAVE,
        TOOL_MEMORY_RECALL,
        TOOL_MEMORY_DELETE,
        TOOL_VAULT_SEARCH,
        TOOL_GH_LIST_REPOS,
        TOOL_GH_LIST_BRANCHES,
        TOOL_GH_LIST_FILES,
        TOOL_GH_READ_FILE,
        TOOL_GH_COMMIT_FILE,
    )

    fun buildAgentRuntimeSystemBlock(
        agent: AgentProfile,
        preloadedMemories: List<AgentMemoryEntry>,
        hasGitHubPat: Boolean,
        enabledWebhooks: List<CustomWebhookTool>,
    ): String = buildString {
        append("<agent_runtime name=\"")
        append(agent.name.replace("\"", "'"))
        append("\" max_steps=\"").append(agent.maxAutonomousSteps).append("\">\n")
        if (agent.systemDirective.isNotBlank()) {
            append(agent.systemDirective.trim()).append("\n\n")
        }
        append("Autonomous Execution Protocol:\n")
        if (agent.enablePlannerTool) {
            append("- For multi-step goals, call `agent_set_plan` first to publish a concise 2-6 step checklist, and call `agent_update_step` as you complete each step.\n")
        }
        if (agent.enableMemoryTools) {
            append("- You have persistent encrypted long-term memory via `memory_recall`, `memory_save`, and `memory_delete`. Recall relevant notes before assuming, and save durable user facts or project decisions cleanly.\n")
        }
        if (agent.enableGitHubTools) {
            if (hasGitHubPat) {
                append("- GitHub repository tools are connected (`github_list_repos`, `github_list_branches`, `github_list_files`, `github_read_file`, `github_commit_file`). Always read a file before committing changes to it. Commits require user approval.\n")
            } else {
                append("- GitHub tools are enabled on this agent, but no GitHub Personal Access Token is configured in Settings yet.\n")
            }
        }
        if (agent.enableVaultSearchTool) {
            append("- Use `vault_search_chats` to search the user's encrypted past conversation history when prior context is needed.\n")
        }
        if (enabledWebhooks.isNotEmpty()) {
            append("- Custom REST webhook tools available: ")
            append(enabledWebhooks.joinToString(", ") { "`${it.wireToolName()}` (${it.normalizedMethod()} ${it.name})" })
            append(".\n")
        }
        append("- Respect the user's approval policy (${agent.approvalPolicy.displayName}). If a user denies a write action with feedback, adapt your plan cleanly.\n")

        if (preloadedMemories.isNotEmpty()) {
            append("\n<recalled_long_term_memory>\n")
            preloadedMemories.take(12).forEach { mem ->
                val scopeTag = if (mem.agentId == null) "global" else "agent"
                append("- [").append(mem.category.label).append(" | ").append(scopeTag).append("] ")
                append(mem.key).append(": ").append(mem.content.trim().take(280)).append('\n')
            }
            append("</recalled_long_term_memory>\n")
        }
        append("</agent_runtime>")
    }

    /**
     * Builds the full OpenAI-compatible wire tool definitions for all enabled built-in agent capabilities
     * and custom REST webhooks attached to [agent].
     */
    fun buildWireToolsForAgent(
        agent: AgentProfile,
        enabledWebhooks: List<CustomWebhookTool>,
        hasGitHubPat: Boolean,
    ): List<Pair<String, McpToolDef>> = buildList {
        if (agent.enablePlannerTool) {
            add(
                TOOL_SET_PLAN to McpToolDef(
                    name = TOOL_SET_PLAN,
                    description = "Publish or replace the visual multi-step execution plan shown to the user.",
                    inputSchemaJson = JSONObject().apply {
                        put("type", "object")
                        put(
                            "properties",
                            JSONObject().apply {
                                put(
                                    "goal",
                                    JSONObject().apply {
                                        put("type", "string")
                                        put("description", "Short summary of the overall goal")
                                    },
                                )
                                put(
                                    "steps",
                                    JSONObject().apply {
                                        put("type", "array")
                                        put("description", "Ordered list of concise step titles (2 to 8 items)")
                                        put("items", JSONObject().put("type", "string"))
                                    },
                                )
                            },
                        )
                        put("required", JSONArray().put("steps"))
                    }.toString(),
                ),
            )
            add(
                TOOL_UPDATE_STEP to McpToolDef(
                    name = TOOL_UPDATE_STEP,
                    description = "Update the status of a step in the active visual plan (1-based step_index).",
                    inputSchemaJson = JSONObject().apply {
                        put("type", "object")
                        put(
                            "properties",
                            JSONObject().apply {
                                put(
                                    "step_index",
                                    JSONObject().apply {
                                        put("type", "integer")
                                        put("description", "1-based index of the step to update")
                                    },
                                )
                                put(
                                    "status",
                                    JSONObject().apply {
                                        put("type", "string")
                                        put("description", "One of: pending, in_progress, done, failed")
                                    },
                                )
                                put(
                                    "detail",
                                    JSONObject().apply {
                                        put("type", "string")
                                        put("description", "Optional brief outcome or status detail")
                                    },
                                )
                            },
                        )
                        put("required", JSONArray().put("step_index").put("status"))
                    }.toString(),
                ),
            )
        }

        if (agent.enableMemoryTools) {
            add(
                TOOL_MEMORY_RECALL to McpToolDef(
                    name = TOOL_MEMORY_RECALL,
                    description = "Search the user's encrypted long-term agent memory vault by keyword or list recent memories.",
                    inputSchemaJson = JSONObject().apply {
                        put("type", "object")
                        put(
                            "properties",
                            JSONObject().apply {
                                put(
                                    "query",
                                    JSONObject().apply {
                                        put("type", "string")
                                        put("description", "Keyword or phrase to search (leave empty for recent memories)")
                                    },
                                )
                                put(
                                    "limit",
                                    JSONObject().apply {
                                        put("type", "integer")
                                        put("description", "Max memories to return (default 10)")
                                    },
                                )
                            },
                        )
                    }.toString(),
                ),
            )
            add(
                TOOL_MEMORY_SAVE to McpToolDef(
                    name = TOOL_MEMORY_SAVE,
                    description = "Save or update a durable note, preference, project fact, or task in encrypted long-term memory.",
                    inputSchemaJson = JSONObject().apply {
                        put("type", "object")
                        put(
                            "properties",
                            JSONObject().apply {
                                put("key", JSONObject().put("type", "string").put("description", "Short unique label/title for this memory"))
                                put("content", JSONObject().put("type", "string").put("description", "Fact, preference, or decision to remember"))
                                put("category", JSONObject().put("type", "string").put("description", "fact | preference | project | task"))
                                put("scope", JSONObject().put("type", "string").put("description", "global (shared across agents) or agent (this agent only)"))
                            },
                        )
                        put("required", JSONArray().put("key").put("content"))
                    }.toString(),
                ),
            )
            add(
                TOOL_MEMORY_DELETE to McpToolDef(
                    name = TOOL_MEMORY_DELETE,
                    description = "Delete an outdated long-term memory entry by its key (requires user approval).",
                    inputSchemaJson = JSONObject().apply {
                        put("type", "object")
                        put(
                            "properties",
                            JSONObject().apply {
                                put("key", JSONObject().put("type", "string").put("description", "Exact key of the memory entry to remove"))
                            },
                        )
                        put("required", JSONArray().put("key"))
                    }.toString(),
                ),
            )
        }

        if (agent.enableVaultSearchTool) {
            add(
                TOOL_VAULT_SEARCH to McpToolDef(
                    name = TOOL_VAULT_SEARCH,
                    description = "Search the user's encrypted local chat history for conversations mentioning a topic.",
                    inputSchemaJson = JSONObject().apply {
                        put("type", "object")
                        put(
                            "properties",
                            JSONObject().apply {
                                put("query", JSONObject().put("type", "string").put("description", "Search term or phrase"))
                            },
                        )
                        put("required", JSONArray().put("query"))
                    }.toString(),
                ),
            )
        }

        if (agent.enableGitHubTools && hasGitHubPat) {
            add(
                TOOL_GH_LIST_REPOS to McpToolDef(
                    name = TOOL_GH_LIST_REPOS,
                    description = "List the user's accessible GitHub repositories (read-only).",
                    inputSchemaJson = JSONObject().apply {
                        put("type", "object")
                        put(
                            "properties",
                            JSONObject().apply {
                                put("filter", JSONObject().put("type", "string").put("description", "Optional substring filter on repo name"))
                            },
                        )
                    }.toString(),
                ),
            )
            add(
                TOOL_GH_LIST_BRANCHES to McpToolDef(
                    name = TOOL_GH_LIST_BRANCHES,
                    description = "List branches in a GitHub repository (read-only).",
                    inputSchemaJson = JSONObject().apply {
                        put("type", "object")
                        put(
                            "properties",
                            JSONObject().apply {
                                put("owner", JSONObject().put("type", "string").put("description", "Repository owner/org"))
                                put("repo", JSONObject().put("type", "string").put("description", "Repository name"))
                            },
                        )
                        put("required", JSONArray().put("owner").put("repo"))
                    }.toString(),
                ),
            )
            add(
                TOOL_GH_LIST_FILES to McpToolDef(
                    name = TOOL_GH_LIST_FILES,
                    description = "List files and folders inside a GitHub repository path (read-only).",
                    inputSchemaJson = JSONObject().apply {
                        put("type", "object")
                        put(
                            "properties",
                            JSONObject().apply {
                                put("owner", JSONObject().put("type", "string").put("description", "Repository owner"))
                                put("repo", JSONObject().put("type", "string").put("description", "Repository name"))
                                put("path", JSONObject().put("type", "string").put("description", "Directory path (empty string for root)"))
                                put("branch", JSONObject().put("type", "string").put("description", "Optional branch name"))
                            },
                        )
                        put("required", JSONArray().put("owner").put("repo"))
                    }.toString(),
                ),
            )
            add(
                TOOL_GH_READ_FILE to McpToolDef(
                    name = TOOL_GH_READ_FILE,
                    description = "Read the UTF-8 source text of a file from a GitHub repository (read-only).",
                    inputSchemaJson = JSONObject().apply {
                        put("type", "object")
                        put(
                            "properties",
                            JSONObject().apply {
                                put("owner", JSONObject().put("type", "string").put("description", "Repository owner"))
                                put("repo", JSONObject().put("type", "string").put("description", "Repository name"))
                                put("path", JSONObject().put("type", "string").put("description", "File path inside the repo"))
                                put("branch", JSONObject().put("type", "string").put("description", "Optional branch name"))
                            },
                        )
                        put("required", JSONArray().put("owner").put("repo").put("path"))
                    }.toString(),
                ),
            )
            add(
                TOOL_GH_COMMIT_FILE to McpToolDef(
                    name = TOOL_GH_COMMIT_FILE,
                    description = "Create or update a file on a GitHub branch via commit. Requires explicit user approval before pushing.",
                    inputSchemaJson = JSONObject().apply {
                        put("type", "object")
                        put(
                            "properties",
                            JSONObject().apply {
                                put("owner", JSONObject().put("type", "string").put("description", "Repository owner"))
                                put("repo", JSONObject().put("type", "string").put("description", "Repository name"))
                                put("branch", JSONObject().put("type", "string").put("description", "Target branch (e.g. main)"))
                                put("path", JSONObject().put("type", "string").put("description", "Relative file path inside repo"))
                                put("commit_message", JSONObject().put("type", "string").put("description", "Concise Git commit message"))
                                put("content", JSONObject().put("type", "string").put("description", "Complete UTF-8 file content to commit"))
                            },
                        )
                        put(
                            "required",
                            JSONArray().put("owner").put("repo").put("branch").put("path").put("commit_message").put("content"),
                        )
                    }.toString(),
                ),
            )
        }

        for (webhook in enabledWebhooks) {
            if (!webhook.isEnabled) continue
            add(webhook.wireToolName() to buildWebhookToolDef(webhook))
        }
    }

    fun buildWebhookToolDef(webhook: CustomWebhookTool): McpToolDef {
        val props = JSONObject()
        val required = JSONArray()
        for (p in webhook.parameters) {
            val paramName = p.name.trim()
            if (paramName.isBlank()) continue
            props.put(
                paramName,
                JSONObject().apply {
                    put("type", p.type.ifBlank { "string" })
                    put("description", p.description.ifBlank { "Parameter $paramName" })
                },
            )
            if (p.required) required.put(paramName)
        }
        val schema = JSONObject().apply {
            put("type", "object")
            put("properties", props)
            if (required.length() > 0) put("required", required)
        }
        val desc = buildString {
            append(webhook.description.ifBlank { "Invoke custom ${webhook.normalizedMethod()} webhook ${webhook.name}" })
            if (webhook.effectiveRiskLevel() == AgentToolRiskLevel.WRITE) {
                append(" [Write action — user approval required]")
            }
        }
        return McpToolDef(
            name = webhook.wireToolName(),
            description = desc,
            inputSchemaJson = schema.toString(),
        )
    }

    /**
     * Classifies any tool call's risk level so the approval policy engine applies consistent guardrails.
     */
    fun classifyToolRisk(
        toolName: String,
        webhook: CustomWebhookTool? = null,
        isMcpPaidOrWrite: Boolean = false,
        isRestMediaTool: Boolean = false,
    ): AgentToolRiskLevel = when {
        toolName == TOOL_SET_PLAN || toolName == TOOL_UPDATE_STEP -> AgentToolRiskLevel.READ
        toolName == TOOL_MEMORY_RECALL || toolName == TOOL_MEMORY_SAVE || toolName == TOOL_VAULT_SEARCH -> AgentToolRiskLevel.READ
        toolName == TOOL_GH_LIST_REPOS || toolName == TOOL_GH_LIST_BRANCHES ||
            toolName == TOOL_GH_LIST_FILES || toolName == TOOL_GH_READ_FILE || toolName == "fetch_webpage" -> AgentToolRiskLevel.READ
        toolName == TOOL_GH_COMMIT_FILE || toolName == TOOL_MEMORY_DELETE -> AgentToolRiskLevel.WRITE
        webhook != null -> webhook.effectiveRiskLevel()
        isRestMediaTool -> AgentToolRiskLevel.SPEND
        isMcpPaidOrWrite -> AgentToolRiskLevel.SPEND
        else -> AgentToolRiskLevel.READ
    }

    /**
     * Evaluates whether a tool call requires pausing for explicit user approval under [policy].
     * Planner tools (`agent_set_plan`, `agent_update_step`) always run without blocking so UI stays responsive.
     */
    fun requiresUserApproval(
        toolName: String,
        riskLevel: AgentToolRiskLevel,
        policy: AgentApprovalPolicy,
        sessionApprovedKeys: Set<String>,
        sessionApprovalKey: String,
    ): Boolean {
        if (toolName == TOOL_SET_PLAN || toolName == TOOL_UPDATE_STEP) return false
        if (sessionApprovalKey in sessionApprovedKeys) return false
        return when (policy) {
            AgentApprovalPolicy.AUTO_READ_CONFIRM_WRITE -> riskLevel != AgentToolRiskLevel.READ
            AgentApprovalPolicy.CONFIRM_ALL -> true
            AgentApprovalPolicy.AUTO_WITH_CAP -> false
        }
    }

    /**
     * Parses `agent_set_plan` JSON arguments into structured [AgentPlanStep] items.
     */
    fun parseSetPlanArgs(argumentsJson: String): Pair<String, List<AgentPlanStep>> {
        val obj = runCatching { JSONObject(argumentsJson) }.getOrElse { JSONObject() }
        val goal = obj.optString("goal").trim()
        val arr = obj.optJSONArray("steps")
        val steps = buildList {
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val title = arr.optString(i).trim()
                    if (title.isNotBlank()) {
                        add(
                            AgentPlanStep(
                                id = "step_${i + 1}",
                                title = title.take(120),
                                status = if (i == 0) AgentPlanStepStatus.IN_PROGRESS else AgentPlanStepStatus.PENDING,
                            ),
                        )
                    }
                }
            }
        }
        return goal to steps.take(10)
    }

    /**
     * Applies `agent_update_step` JSON arguments to an existing list of [AgentPlanStep]s.
     */
    fun applyUpdateStepArgs(
        existingSteps: List<AgentPlanStep>,
        argumentsJson: String,
    ): Pair<List<AgentPlanStep>, String> {
        if (existingSteps.isEmpty()) return existingSteps to "No active plan steps to update."
        val obj = runCatching { JSONObject(argumentsJson) }.getOrElse { JSONObject() }
        val idx1Based = obj.optInt("step_index", 1)
        val idx = (idx1Based - 1).coerceIn(0, existingSteps.lastIndex)
        val newStatus = AgentPlanStepStatus.fromWire(obj.optString("status", "done"))
        val detail = obj.optString("detail", "").trim().take(160)

        val updated = existingSteps.mapIndexed { i, step ->
            if (i == idx) {
                step.copy(status = newStatus, detail = detail.ifBlank { step.detail })
            } else if (newStatus == AgentPlanStepStatus.DONE && i == idx + 1 && step.status == AgentPlanStepStatus.PENDING) {
                step.copy(status = AgentPlanStepStatus.IN_PROGRESS)
            } else {
                step
            }
        }
        val target = updated[idx]
        return updated to "Updated step ${idx + 1} (\"${target.title}\") to ${target.status.wireValue}."
    }

    fun parseArgsToStringMap(argumentsJson: String): Map<String, String> {
        val obj = runCatching { JSONObject(argumentsJson) }.getOrNull() ?: return emptyMap()
        val out = LinkedHashMap<String, String>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = obj.opt(k)
            if (v != null && v != JSONObject.NULL) {
                out[k] = v.toString()
            }
        }
        return out
    }

    fun buildGitHubCommitApprovalSpec(argumentsJson: String): AgentApprovalPreviewSpec {
        val obj = runCatching { JSONObject(argumentsJson) }.getOrElse { JSONObject() }
        val owner = obj.optString("owner").trim()
        val repo = obj.optString("repo").trim()
        val branch = obj.optString("branch", "main").trim().ifBlank { "main" }
        val path = obj.optString("path").trim()
        val msg = obj.optString("commit_message").trim()
        val content = obj.optString("content")
        val lineCount = if (content.isEmpty()) 0 else content.count { it == '\n' } + 1
        val preview = buildString {
            append("Commit message: ").append(msg.ifBlank { "(default)" }).append('\n')
            append("Size: ").append(lineCount).append(" lines (").append(content.length).append(" chars)\n\n")
            append(content.take(900))
            if (content.length > 900) append("\n…[truncated]")
        }
        return AgentApprovalPreviewSpec(
            displayTitle = "Push GitHub Commit",
            sourceLabel = "GitHub • $owner/$repo",
            riskLevel = AgentToolRiskLevel.WRITE,
            summary = "The agent wants to create or update `$path` on branch `$branch`.",
            targetDetail = "$owner/$repo@$branch → $path",
            payloadPreview = preview,
            sessionApprovalKey = "github_commit:$owner/$repo:$branch",
        )
    }

    fun buildMemoryDeleteApprovalSpec(argumentsJson: String): AgentApprovalPreviewSpec {
        val obj = runCatching { JSONObject(argumentsJson) }.getOrElse { JSONObject() }
        val key = obj.optString("key").trim()
        return AgentApprovalPreviewSpec(
            displayTitle = "Delete Encrypted Memory",
            sourceLabel = "Agent Memory Vault",
            riskLevel = AgentToolRiskLevel.WRITE,
            summary = "The agent wants to permanently remove memory key \"$key\".",
            targetDetail = "Key: $key",
            payloadPreview = "",
            sessionApprovalKey = "memory_delete",
        )
    }

    fun buildWebhookApprovalSpec(
        webhook: CustomWebhookTool,
        argumentsJson: String,
        vaultKeys: List<VaultApiKey>,
        webhookClient: com.example.network.CustomWebhookClient,
    ): AgentApprovalPreviewSpec {
        val args = parseArgsToStringMap(argumentsJson)
        val preview = webhookClient.renderRedactedPreview(webhook, args, vaultKeys).getOrNull()
        val method = webhook.normalizedMethod()
        val detail = preview?.let { "${it.method} ${it.renderedUrl}" } ?: "$method ${webhook.urlTemplate}"
        val bodyBlock = buildString {
            if (!preview?.redactedHeadersSummary.isNullOrBlank()) {
                append("Headers:\n").append(preview?.redactedHeadersSummary).append("\n\n")
            }
            if (!preview?.renderedBody.isNullOrBlank()) {
                append("Body:\n").append(preview?.renderedBody)
            } else if (args.isNotEmpty()) {
                append("Arguments:\n").append(argumentsJson.take(900))
            }
        }
        return AgentApprovalPreviewSpec(
            displayTitle = "Trigger Webhook: ${webhook.name}",
            sourceLabel = "REST Webhook • $method",
            riskLevel = webhook.effectiveRiskLevel(),
            summary = webhook.description.ifBlank { "The agent wants to send an HTTP $method request to ${webhook.name}." },
            targetDetail = detail,
            payloadPreview = bodyBlock.trim(),
            sessionApprovalKey = "webhook:${webhook.id}",
        )
    }

    fun parseMemoryCategory(raw: String): AgentMemoryCategory = AgentMemoryCategory.fromStored(raw)
}
