package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AgentPlanStep
import com.example.data.model.AgentPlanStepStatus
import com.example.data.model.AgentProfile
import com.example.data.model.AgentRunState
import com.example.data.model.AgentRunStatus
import com.example.data.model.AgentToolRiskLevel
import com.example.data.model.PendingAgentApproval

/**
 * Compact header banner displayed below the chat top bar whenever an Agent Profile is attached.
 */
@Composable
fun ActiveAgentHeaderStrip(
    agent: AgentProfile,
    onOpenAgentStudio: () -> Unit,
    onDetachAgent: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .testTag("active_agent_header_strip"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.SmartToy,
                    contentDescription = "Active Agent",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = agent.name,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    ) {
                        Text(
                            text = "Cap ${agent.maxAutonomousSteps}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                }
                Text(
                    text = agent.enabledToolSummary(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = onOpenAgentStudio,
                modifier = Modifier.testTag("active_agent_configure_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = "Configure agent",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            IconButton(
                onClick = onDetachAgent,
                modifier = Modifier.testTag("active_agent_detach_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Exit agent mode",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Live autonomous execution planner card with collapsible step checklist, Pause/Resume/Stop controls,
 * and mid-run user steering guidance input when paused.
 */
@Composable
fun LiveAgentPlanCard(
    runState: AgentRunState,
    onPause: () -> Unit,
    onResume: (steeringNote: String) -> Unit,
    onStop: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (runState.status == AgentRunStatus.IDLE) return

    var expanded by rememberSaveable(runState.runId) { mutableStateOf(true) }
    var steeringInput by rememberSaveable(runState.runId) { mutableStateOf("") }

    val statusColor = when (runState.status) {
        AgentRunStatus.PLANNING, AgentRunStatus.RUNNING -> MaterialTheme.colorScheme.primary
        AgentRunStatus.PAUSED -> MaterialTheme.colorScheme.tertiary
        AgentRunStatus.AWAITING_APPROVAL -> MaterialTheme.colorScheme.error
        AgentRunStatus.COMPLETED -> MaterialTheme.colorScheme.secondary
        AgentRunStatus.STOPPED, AgentRunStatus.FAILED -> MaterialTheme.colorScheme.error
        AgentRunStatus.IDLE -> MaterialTheme.colorScheme.outline
    }

    val progressFraction = if (runState.planSteps.isNotEmpty()) {
        val doneCount = runState.planSteps.count { it.status == AgentPlanStepStatus.DONE }
        (doneCount.toFloat() / runState.planSteps.size.toFloat()).coerceIn(0f, 1f)
    } else if (runState.maxSteps > 0) {
        (runState.currentStep.toFloat() / runState.maxSteps.toFloat()).coerceIn(0.05f, 1f)
    } else {
        0f
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .testTag("live_agent_plan_card"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.4f)),
        tonalElevation = 2.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = statusColor.copy(alpha = 0.16f),
                ) {
                    Text(
                        text = runState.status.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Text(
                    text = "Step ${runState.currentStep}/${runState.maxSteps}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.weight(1f))
                if (runState.isActiveRun) {
                    if (runState.status == AgentRunStatus.PAUSED) {
                        IconButton(
                            onClick = {
                                val note = steeringInput.trim()
                                steeringInput = ""
                                onResume(note)
                            },
                            modifier = Modifier.testTag("agent_resume_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Resume agent",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    } else if (runState.status != AgentRunStatus.AWAITING_APPROVAL) {
                        IconButton(
                            onClick = onPause,
                            modifier = Modifier.testTag("agent_pause_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Pause,
                                contentDescription = "Pause agent",
                                tint = MaterialTheme.colorScheme.tertiary,
                            )
                        }
                    }
                    IconButton(
                        onClick = onStop,
                        modifier = Modifier.testTag("agent_stop_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = "Stop agent",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                } else {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("agent_dismiss_plan_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss run summary",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.testTag("agent_expand_plan_button"),
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) "Collapse plan" else "Expand plan",
                    )
                }
            }

            if (runState.activeActionLabel.isNotBlank()) {
                Text(
                    text = runState.activeActionLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            if (runState.isActiveRun && runState.planSteps.isEmpty() && runState.status != AgentRunStatus.PAUSED) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = statusColor,
                )
            } else {
                LinearProgressIndicator(
                    progress = { progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = statusColor,
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    if (runState.planSteps.isNotEmpty()) {
                        runState.planSteps.forEachIndexed { index, step ->
                            AgentPlanStepRow(index = index + 1, step = step)
                        }
                    } else if (runState.goalSummary.isNotBlank()) {
                        Text(
                            text = "Goal: ${runState.goalSummary}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (runState.status == AgentRunStatus.PAUSED) {
                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = steeringInput,
                            onValueChange = { steeringInput = it },
                            label = { Text("Guide agent before resuming (optional)") },
                            placeholder = { Text("e.g. Skip editing README and focus on tests") },
                            singleLine = false,
                            maxLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("agent_steering_input"),
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = {
                                    val note = steeringInput.trim()
                                    steeringInput = ""
                                    onResume(note)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("agent_resume_with_guidance_button"),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (steeringInput.isBlank()) "Resume Run" else "Apply & Resume")
                            }
                            OutlinedButton(
                                onClick = onStop,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Stop")
                            }
                        }
                    }

                    if (runState.lastError.isNotBlank() && runState.status == AgentRunStatus.FAILED) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = runState.lastError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AgentPlanStepRow(
    index: Int,
    step: AgentPlanStep,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when (step.status) {
            AgentPlanStepStatus.DONE -> Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = "Step completed",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp).padding(top = 1.dp),
            )
            AgentPlanStepStatus.IN_PROGRESS -> CircularProgressIndicator(
                strokeWidth = 2.dp,
                modifier = Modifier.size(16.dp).padding(top = 2.dp),
            )
            AgentPlanStepStatus.FAILED -> Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = "Step failed",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp).padding(top = 1.dp),
            )
            AgentPlanStepStatus.PENDING -> Icon(
                imageVector = Icons.Rounded.RadioButtonUnchecked,
                contentDescription = "Step pending",
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(18.dp).padding(top = 1.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "$index. ${step.title}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (step.status == AgentPlanStepStatus.IN_PROGRESS) FontWeight.SemiBold else FontWeight.Normal,
                color = if (step.status == AgentPlanStepStatus.DONE) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
            if (step.detail.isNotBlank()) {
                Text(
                    text = step.detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * High-contrast approval dialog shown whenever an autonomous agent requests a write, commit,
 * delete, or paid action under the active approval policy.
 */
@Composable
fun AgentActionApprovalDialog(
    approval: PendingAgentApproval,
) {
    var denyReason by remember(approval.id) { mutableStateOf("") }

    val riskContainerColor = when (approval.riskLevel) {
        AgentToolRiskLevel.WRITE -> MaterialTheme.colorScheme.errorContainer
        AgentToolRiskLevel.SPEND -> MaterialTheme.colorScheme.tertiaryContainer
        AgentToolRiskLevel.READ -> MaterialTheme.colorScheme.secondaryContainer
    }
    val riskContentColor = when (approval.riskLevel) {
        AgentToolRiskLevel.WRITE -> MaterialTheme.colorScheme.onErrorContainer
        AgentToolRiskLevel.SPEND -> MaterialTheme.colorScheme.onTertiaryContainer
        AgentToolRiskLevel.READ -> MaterialTheme.colorScheme.onSecondaryContainer
    }

    AlertDialog(
        onDismissRequest = { approval.onDeny(denyReason.ifBlank { "Dismissed by user" }) },
        icon = {
            Icon(
                imageVector = if (approval.riskLevel == AgentToolRiskLevel.WRITE) Icons.Rounded.Security else Icons.Rounded.Shield,
                contentDescription = "Action approval required",
                tint = riskContentColor,
            )
        },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = riskContainerColor,
                ) {
                    Text(
                        text = "${approval.riskLevel.badgeLabel} • ${approval.sourceLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = riskContentColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = approval.displayTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = approval.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (approval.targetDetail.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = approval.targetDetail,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
                if (approval.payloadPreview.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp),
                    ) {
                        Text(
                            text = approval.payloadPreview,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .padding(10.dp)
                                .verticalScroll(rememberScrollState()),
                        )
                    }
                }
                OutlinedTextField(
                    value = denyReason,
                    onValueChange = { denyReason = it },
                    label = { Text("Optional feedback if denying") },
                    placeholder = { Text("e.g. Commit to a new branch instead") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("agent_approval_deny_reason_input"),
                )
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = approval.onApproveOnce,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("agent_approve_once_button"),
                    ) {
                        Text("Approve Once")
                    }
                    FilledTonalButton(
                        onClick = approval.onApproveForRun,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("agent_approve_run_button"),
                    ) {
                        Text("Approve Run")
                    }
                }
                TextButton(
                    onClick = { approval.onDeny(denyReason) },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("agent_deny_action_button"),
                ) {
                    Text("Deny Action")
                }
            }
        },
    )
}
