package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PhonelinkSetup
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AgentRole
import com.example.model.CandlePoint
import com.example.model.DeskSummary
import com.example.model.FeedItem
import com.example.model.HereticMode
import com.example.model.LlmEngineState
import com.example.model.TraceSpan
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CoralCrimson
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RoyalViolet
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalCard
import com.example.ui.theme.TerminalElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun TerminalPanelCard(
    title: String,
    subtitle: String,
    badgeText: String = "LIVE",
    badgeColor: Color = EmeraldMint,
    modifier: Modifier = Modifier,
    headerAction: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 10.dp,
                shape = RoundedCornerShape(12.dp),
                ambientColor = Color.Black.copy(alpha = 0.65f),
                spotColor = badgeColor.copy(alpha = 0.22f),
            ),
        color = Color.Transparent,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            1.dp,
            Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.18f),
                    badgeColor.copy(alpha = 0.30f),
                    TerminalBorder,
                ),
            ),
        ),
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF151F33).copy(alpha = 0.84f),
                            TerminalCard.copy(alpha = 0.94f),
                        ),
                    ),
                )
                .padding(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(badgeColor),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (headerAction != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    headerAction()
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(badgeColor.copy(alpha = 0.16f))
                        .border(1.dp, badgeColor.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
fun DeskTopHeader(
    summary: DeskSummary,
    llmEngine: LlmEngineState,
    utcClock: String,
    isBridgeConnected: Boolean,
    lastMobileSyncUtc: String?,
    isFullScreen: Boolean,
    feedItems: List<FeedItem>,
    onSyncBridge: () -> Unit,
    onScanLlms: () -> Unit,
    onToggleDeskLock: () -> Unit,
    onToggleFullScreen: () -> Unit,
) {
    val statusColor = when {
        summary.deskLocked -> CoralCrimson
        summary.awaitingApproval > 0 -> AmberGold
        isBridgeConnected -> EmeraldMint
        else -> NeonCyan
    }
    val modeLabel = when {
        summary.deskLocked -> "DESK LOCKED"
        isBridgeConnected -> "LIVE MT5 BRIDGE"
        else -> "DESKTOP WORKSTATION"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0B1322), ObsidianBg),
                ),
            )
            .border(width = 1.dp, color = TerminalBorder.copy(alpha = 0.5f))
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "GROK BOT AGENTS // DESKTOP TERMINAL",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (isBridgeConnected) EmeraldMint.copy(alpha = 0.14f) else TerminalElevated)
                            .border(
                                1.dp,
                                if (isBridgeConnected) EmeraldMint.copy(alpha = 0.5f) else TerminalBorder,
                                RoundedCornerShape(4.dp),
                            )
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.PhonelinkSetup,
                                contentDescription = "Mobile companion sync status",
                                tint = if (isBridgeConnected) EmeraldMint else TextSecondary,
                                modifier = Modifier.size(12.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isBridgeConnected) {
                                    "MOBILE SYNC: ${lastMobileSyncUtc ?: "LIVE"}"
                                } else {
                                    "MOBILE SYNC READY"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isBridgeConnected) EmeraldMint else TextSecondary,
                                fontSize = 9.sp,
                            )
                        }
                    }
                }
                Text(
                    text = "6-AGENT CHIEF OF STAFF • ${summary.activeCycleCount} STATIONS • WIDESCREEN TRIAGE",
                    style = MaterialTheme.typography.labelSmall,
                    color = NeonCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                DesktopHeaderActionButton(
                    icon = Icons.Rounded.Sync,
                    label = "SYNC BRIDGE",
                    accent = NeonCyan,
                    testTag = "header_sync_button",
                    onClick = onSyncBridge,
                )
                DesktopHeaderActionButton(
                    icon = Icons.Rounded.Radar,
                    label = if (llmEngine.isScanning) "SCANNING..." else "SCAN LLMS",
                    accent = RoyalViolet,
                    testTag = "header_scan_llm_button",
                    onClick = onScanLlms,
                )
                DesktopHeaderActionButton(
                    icon = if (summary.deskLocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                    label = if (summary.deskLocked) "UNLOCK" else "LOCK DESK",
                    accent = if (summary.deskLocked) EmeraldMint else CoralCrimson,
                    testTag = "header_lock_button",
                    onClick = onToggleDeskLock,
                )
                DesktopHeaderActionButton(
                    icon = if (isFullScreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                    label = if (isFullScreen) "WINDOWED" else "FULLSCREEN",
                    accent = TextPrimary,
                    testTag = "header_fullscreen_button",
                    onClick = onToggleFullScreen,
                )

                Column(horizontalAlignment = Alignment.End) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(statusColor.copy(alpha = 0.15f))
                            .border(1.dp, statusColor.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = modeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = utcClock,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Full-width KPI Telemetry Ribbon
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val stretchEvenly = maxWidth >= 820.dp
            Row(
                modifier = if (stretchEvenly) {
                    Modifier.fillMaxWidth()
                } else {
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                },
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val chipMod = if (stretchEvenly) Modifier.weight(1f) else Modifier
                KpiMetricChip("ACTIVE", "${summary.activeCandidates}", NeonCyan, chipMod)
                KpiMetricChip("CHALLENGED", "${summary.challenged}", AmberGold, chipMod)
                KpiMetricChip("REJECTED", "${summary.rejected}", CoralCrimson, chipMod)
                KpiMetricChip("AWAITING", "${summary.awaitingApproval}", AmberGold, chipMod)
                KpiMetricChip("OPEN POS", "${summary.openPositions}", EmeraldMint, chipMod)
                KpiMetricChip(
                    "DAILY P&L",
                    String.format("%+.2f", summary.dailyPnlUsd),
                    if (summary.dailyPnlUsd >= 0) EmeraldMint else CoralCrimson,
                    chipMod,
                )
                KpiMetricChip("REM RISK", "$${summary.remainingRiskUsd.toInt()}", NeonCyan, chipMod)
                KpiMetricChip(
                    "LLM",
                    "${llmEngine.activeProvider.uppercase()}:${llmEngine.activeModel.take(10)}",
                    RoyalViolet,
                    chipMod,
                )
                KpiMetricChip(
                    "HERETIC",
                    llmEngine.hereticMode.label.take(9),
                    if (llmEngine.hereticMode == HereticMode.OFF) TextMuted else AmberGold,
                    chipMod,
                )
                KpiMetricChip("STATUS", summary.systemStatus.take(12), statusColor, chipMod)
            }
        }
    }
}

@Composable
private fun DesktopHeaderActionButton(
    icon: ImageVector,
    label: String,
    accent: Color,
    testTag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(accent.copy(alpha = 0.12f))
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .testTag(testTag)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = accent,
            modifier = Modifier.size(15.dp),
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun KpiMetricChip(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(TerminalCard)
            .border(1.dp, TerminalBorder, RoundedCornerShape(7.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
            fontSize = 9.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            color = accent,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun ExecutionCycleBar(
    selectedAgent: AgentRole,
    awaitingApproval: Boolean,
    onSelectAgent: (AgentRole) -> Unit,
) {
    TerminalPanelCard(
        title = "EXECUTION CYCLE",
        subtitle = "SIX STATIONS • DESKTOP MONITORING PIPELINE",
        badgeText = if (awaitingApproval) "GATE 05" else "WATCHING",
        badgeColor = if (awaitingApproval) AmberGold else EmeraldMint,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val stretchEvenly = maxWidth >= 680.dp
            Row(
                modifier = if (stretchEvenly) {
                    Modifier.fillMaxWidth()
                } else {
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AgentRole.entries.forEach { role ->
                    val isSelected = role == selectedAgent
                    val isGate = awaitingApproval && role == AgentRole.EXECUTOR
                    val borderColor = when {
                        isSelected -> role.accent
                        isGate -> AmberGold
                        else -> TerminalBorder
                    }
                    val itemMod = if (stretchEvenly) Modifier.weight(1f) else Modifier.width(116.dp)
                    Column(
                        modifier = itemMod
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) role.accent.copy(alpha = 0.14f) else TerminalElevated)
                            .border(1.dp, borderColor, RoundedCornerShape(8.dp))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { onSelectAgent(role) }
                            .testTag("station_${role.code.lowercase()}")
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${role.stationIndex} ${role.code}",
                                style = MaterialTheme.typography.labelSmall,
                                color = role.accent,
                                fontWeight = FontWeight.Bold,
                            )
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (isGate) AmberGold else role.accent),
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = role.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (isGate) "AWAITING YES" else "ACTIVE",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isGate) AmberGold else TextMuted,
                            fontSize = 9.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AgentRingCanvas(
    selectedAgent: AgentRole,
    onSelectAgent: (AgentRole) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val transition = rememberInfiniteTransition(label = "agent_ring_pulse")
    val pulseProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulse",
    )

    TerminalPanelCard(
        title = "THE RING // AGENT BUS",
        subtitle = "CHIEF CORE • 6-AGENT BUS",
        badgeText = selectedAgent.title,
        badgeColor = selectedAgent.accent,
        modifier = modifier,
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (compact) 170.dp else 220.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val radius = (minOf(size.width, size.height) * 0.36f)
                    val roles = AgentRole.entries

                    drawCircle(
                        color = TerminalBorder,
                        radius = radius,
                        center = center,
                        style = Stroke(width = 2f),
                    )

                    val nodeOffsets = roles.mapIndexed { idx, _ ->
                        val angle = -PI / 2.0 + (2.0 * PI * idx / roles.size)
                        Offset(
                            x = center.x + (radius * cos(angle)).toFloat(),
                            y = center.y + (radius * sin(angle)).toFloat(),
                        )
                    }

                    for (i in roles.indices) {
                        val next = (i + 1) % roles.size
                        val p1 = nodeOffsets[i]
                        val p2 = nodeOffsets[next]
                        val path = Path().apply {
                            moveTo(p1.x, p1.y)
                            quadraticTo(center.x, center.y, p2.x, p2.y)
                        }
                        drawPath(
                            path = path,
                            color = roles[i].accent.copy(alpha = 0.42f),
                            style = Stroke(width = 3f, cap = StrokeCap.Round),
                        )

                        drawLine(
                            color = roles[i].accent.copy(alpha = if (roles[i] == selectedAgent) 0.85f else 0.28f),
                            start = center,
                            end = p1,
                            strokeWidth = if (roles[i] == selectedAgent) 4f else 2f,
                        )
                    }

                    val segFloat = pulseProgress * roles.size
                    val segIdx = segFloat.toInt() % roles.size
                    val nextIdx = (segIdx + 1) % roles.size
                    val localT = segFloat - segFloat.toInt()
                    val startPt = nodeOffsets[segIdx]
                    val endPt = nodeOffsets[nextIdx]
                    val pulsePt = Offset(
                        x = startPt.x + (endPt.x - startPt.x) * localT,
                        y = startPt.y + (endPt.y - startPt.y) * localT,
                    )
                    drawCircle(
                        color = NeonCyan,
                        radius = 7f,
                        center = pulsePt,
                    )

                    roles.forEachIndexed { idx, role ->
                        val pt = nodeOffsets[idx]
                        val isSel = role == selectedAgent
                        val nodeR = if (compact) {
                            if (isSel) 20f else 16f
                        } else {
                            if (isSel) 26f else 21f
                        }
                        drawCircle(color = ObsidianBg, radius = nodeR, center = pt)
                        drawCircle(
                            color = role.accent.copy(alpha = if (isSel) 0.35f else 0.16f),
                            radius = nodeR,
                            center = pt,
                        )
                        drawCircle(
                            color = role.accent,
                            radius = nodeR,
                            center = pt,
                            style = Stroke(width = if (isSel) 4f else 2.5f),
                        )
                    }

                    val coreR = if (compact) 30f else 38f
                    drawCircle(color = Color(0xFF0F1D32), radius = coreR, center = center)
                    drawCircle(
                        color = selectedAgent.accent,
                        radius = coreR,
                        center = center,
                        style = Stroke(width = 3f),
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "CHIEF",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "OF STAFF",
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonCyan,
                        fontSize = 8.sp,
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AgentRole.entries.forEach { role ->
                    val active = role == selectedAgent
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (active) role.accent.copy(alpha = 0.2f) else TerminalElevated)
                            .border(1.dp, if (active) role.accent else TerminalBorder, RoundedCornerShape(6.dp))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { onSelectAgent(role) }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = "${role.code} • ${role.title}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) role.accent else TextSecondary,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(TerminalElevated)
                    .border(1.dp, selectedAgent.accent.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                    .padding(10.dp),
            ) {
                Column {
                    Text(
                        text = "${selectedAgent.stationIndex} ${selectedAgent.title} MANDATE",
                        style = MaterialTheme.typography.labelMedium,
                        color = selectedAgent.accent,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = selectedAgent.mandate,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "Rule: ${selectedAgent.strictRule}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                }
            }
        }
    }
}

@Composable
fun DecisionTraceFlameChart(spans: List<TraceSpan>, modifier: Modifier = Modifier) {
    TerminalPanelCard(
        title = "DECISION TRACE",
        subtitle = "FLAME GRAPH • SUB-STEPS • PIPELINE LATENCY",
        badgeText = "${spans.sumOf { it.durationMs }}ms",
        badgeColor = NeonCyan,
        modifier = modifier,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            spans.forEach { span ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "${span.agent.code} · ${span.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextPrimary,
                        )
                        Text(
                            text = "${span.outcome} (${span.durationMs}ms)",
                            style = MaterialTheme.typography.labelSmall,
                            color = span.agent.accent,
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(12.dp),
                    ) {
                        drawRoundRect(
                            color = TerminalElevated,
                            cornerRadius = CornerRadius(4f, 4f),
                        )
                        val startX = size.width * span.startFraction
                        val barW = (size.width * span.widthFraction).coerceAtLeast(18f)
                        drawRoundRect(
                            color = span.agent.accent,
                            topLeft = Offset(startX, 0f),
                            size = Size(barW, size.height),
                            cornerRadius = CornerRadius(4f, 4f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun QuantMetricsChart(
    candles: List<CandlePoint>,
    selectedSymbol: String = "XAUUSD",
    availableSymbols: List<String> = listOf("XAUUSD", "EURUSD", "GBPUSD", "USDJPY"),
    onSelectSymbol: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val latest = candles.lastOrNull()
    val decimals = if (selectedSymbol == "XAUUSD" || selectedSymbol == "USDJPY") 2 else 4
    val latestLabel = latest?.let { String.format("%.${decimals}f", it.close) } ?: "--"

    TerminalPanelCard(
        title = "MARKET TERMINAL // $selectedSymbol",
        subtitle = "M15/H1 • EMA20 RIBBON • LAST $latestLabel",
        badgeText = "LIVE TAPE",
        badgeColor = EmeraldMint,
        modifier = modifier,
        headerAction = if (onSelectSymbol != null) {
            {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    availableSymbols.forEach { sym ->
                        val active = sym == selectedSymbol
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (active) NeonCyan.copy(alpha = 0.22f) else TerminalElevated)
                                .border(
                                    1.dp,
                                    if (active) NeonCyan else TerminalBorder,
                                    RoundedCornerShape(4.dp),
                                )
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable { onSelectSymbol(sym) }
                                .testTag("chart_symbol_$sym")
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = sym,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) NeonCyan else TextSecondary,
                                fontSize = 9.sp,
                            )
                        }
                    }
                }
            }
        } else {
            null
        },
    ) {
        if (candles.isEmpty()) {
            Text(
                text = "Waiting for MT5 candle bars...",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )
            return@TerminalPanelCard
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (latest != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "O: ${String.format("%.${decimals}f", latest.open)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                    Text(
                        text = "H: ${String.format("%.${decimals}f", latest.high)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldMint,
                    )
                    Text(
                        text = "L: ${String.format("%.${decimals}f", latest.low)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = CoralCrimson,
                    )
                    Text(
                        text = "C: ${String.format("%.${decimals}f", latest.close)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextPrimary,
                    )
                    Text(
                        text = "EMA: ${String.format("%.${decimals}f", latest.ema)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonCyan,
                    )
                }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(155.dp),
            ) {
                val minPrice = candles.minOf { it.low }
                val maxPrice = candles.maxOf { it.high }
                val priceRange = (maxPrice - minPrice).coerceAtLeast(0.0001f)
                val padY = 12f
                val chartH = size.height - padY * 2f

                fun yFor(price: Float): Float =
                    padY + chartH - ((price - minPrice) / priceRange) * chartH

                for (g in 0..3) {
                    val gy = padY + (chartH / 3f) * g
                    drawLine(
                        color = TerminalBorder.copy(alpha = 0.6f),
                        start = Offset(0f, gy),
                        end = Offset(size.width, gy),
                        strokeWidth = 1f,
                    )
                }

                val stepX = size.width / candles.size
                val bodyW = (stepX * 0.48f).coerceAtLeast(8f)

                val emaPath = Path()
                candles.forEachIndexed { idx, c ->
                    val cx = stepX * idx + stepX / 2f
                    val isBull = c.close >= c.open
                    val candleColor = if (isBull) EmeraldMint else CoralCrimson

                    drawLine(
                        color = candleColor,
                        start = Offset(cx, yFor(c.high)),
                        end = Offset(cx, yFor(c.low)),
                        strokeWidth = 2.5f,
                    )

                    val topY = yFor(maxOf(c.open, c.close))
                    val botY = yFor(minOf(c.open, c.close))
                    drawRoundRect(
                        color = candleColor,
                        topLeft = Offset(cx - bodyW / 2f, topY),
                        size = Size(bodyW, (botY - topY).coerceAtLeast(4f)),
                        cornerRadius = CornerRadius(2f, 2f),
                    )

                    val emaY = yFor(c.ema)
                    if (idx == 0) emaPath.moveTo(cx, emaY) else emaPath.lineTo(cx, emaY)
                }

                drawPath(
                    path = emaPath,
                    color = NeonCyan,
                    style = Stroke(width = 3f, cap = StrokeCap.Round),
                )
            }
        }
    }
}
