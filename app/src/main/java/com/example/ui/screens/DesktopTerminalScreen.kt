package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AgentRole
import com.example.model.CandidatePipelineItem
import com.example.model.CandidateStatus
import com.example.model.FeedItem
import com.example.model.TradeTicket
import com.example.model.TradingDeskUiState
import com.example.ui.components.AgentRingCanvas
import com.example.ui.components.ExecutionCycleBar
import com.example.ui.components.QuantMetricsChart
import com.example.ui.components.TerminalPanelCard
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CoralCrimson
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RoyalViolet
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun DesktopTerminalScreen(
    state: TradingDeskUiState,
    onSelectAgent: (AgentRole) -> Unit,
    onSelectCandidate: (CandidatePipelineItem) -> Unit,
    onSelectFilter: (CandidateStatus?) -> Unit,
    onTriageCandidate: (String, CandidateStatus) -> Unit,
    onSelectChartSymbol: (String) -> Unit,
    onApproveTicket: () -> Unit,
    onRejectTicket: () -> Unit,
) {
    val filteredCandidates = if (state.selectedPipelineFilter == null) {
        state.candidates
    } else {
        state.candidates.filter { it.status == state.selectedPipelineFilter }
    }
    val selectedCandidate = state.candidates.firstOrNull { it.symbol == state.selectedCandidateSymbol }
        ?: filteredCandidates.firstOrNull()
        ?: state.candidates.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ExecutionCycleBar(
            selectedAgent = state.selectedAgent,
            awaitingApproval = state.pendingTicket != null,
            onSelectAgent = onSelectAgent,
        )

        BoxWithConstraints(modifier = Modifier.weight(1f)) {
            val isWideDesktop = maxWidth >= 740.dp
            if (isWideDesktop) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Left Pane: Triage Queue & Candidate Workbench
                    Column(
                        modifier = Modifier
                            .weight(0.34f)
                            .fillMaxHeight(),
                    ) {
                        TriageWorkbenchPane(
                            candidates = filteredCandidates,
                            selectedSymbol = selectedCandidate?.symbol,
                            selectedCandidate = selectedCandidate,
                            selectedFilter = state.selectedPipelineFilter,
                            onSelectFilter = onSelectFilter,
                            onSelectCandidate = onSelectCandidate,
                            onTriageCandidate = onTriageCandidate,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    // Center Pane: Market Chart + Station 05 Operator Approval Gate
                    Column(
                        modifier = Modifier
                            .weight(0.39f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        QuantMetricsChart(
                            candles = state.candles,
                            selectedSymbol = state.selectedChartSymbol,
                            availableSymbols = state.candlesBySymbol.keys.toList().ifEmpty { listOf("XAUUSD") },
                            onSelectSymbol = onSelectChartSymbol,
                        )
                        OperatorGateSection(
                            ticket = state.pendingTicket,
                            deskLocked = state.summary.deskLocked,
                            onApprove = onApproveTicket,
                            onReject = onRejectTicket,
                        )
                    }

                    // Right Pane: Agent Bus Ring + Live Audit Feed
                    Column(
                        modifier = Modifier
                            .weight(0.27f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AgentRingCanvas(
                            selectedAgent = state.selectedAgent,
                            onSelectAgent = onSelectAgent,
                            compact = true,
                        )
                        LiveFeedPanel(feedItems = state.feedItems)
                    }
                }
            } else {
                // Narrow fallback if window is resized down
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item {
                        OperatorGateSection(
                            ticket = state.pendingTicket,
                            deskLocked = state.summary.deskLocked,
                            onApprove = onApproveTicket,
                            onReject = onRejectTicket,
                        )
                    }
                    item {
                        QuantMetricsChart(
                            candles = state.candles,
                            selectedSymbol = state.selectedChartSymbol,
                            availableSymbols = state.candlesBySymbol.keys.toList().ifEmpty { listOf("XAUUSD") },
                            onSelectSymbol = onSelectChartSymbol,
                        )
                    }
                    item {
                        TriageWorkbenchPane(
                            candidates = filteredCandidates,
                            selectedSymbol = selectedCandidate?.symbol,
                            selectedCandidate = selectedCandidate,
                            selectedFilter = state.selectedPipelineFilter,
                            onSelectFilter = onSelectFilter,
                            onSelectCandidate = onSelectCandidate,
                            onTriageCandidate = onTriageCandidate,
                        )
                    }
                    item {
                        AgentRingCanvas(
                            selectedAgent = state.selectedAgent,
                            onSelectAgent = onSelectAgent,
                            compact = true,
                        )
                    }
                    item {
                        LiveFeedPanel(feedItems = state.feedItems)
                    }
                }
            }
        }
    }
}

@Composable
private fun TriageWorkbenchPane(
    candidates: List<CandidatePipelineItem>,
    selectedSymbol: String?,
    selectedCandidate: CandidatePipelineItem?,
    selectedFilter: CandidateStatus?,
    onSelectFilter: (CandidateStatus?) -> Unit,
    onSelectCandidate: (CandidatePipelineItem) -> Unit,
    onTriageCandidate: (String, CandidateStatus) -> Unit,
    modifier: Modifier = Modifier,
) {
    TerminalPanelCard(
        title = "TRIAGE WORKBENCH",
        subtitle = "QUEUE • AUDIT • ESCALATION",
        badgeText = "${candidates.size} SETUPS",
        badgeColor = RoyalViolet,
        modifier = modifier,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                TriageFilterChip("ALL", selectedFilter == null) { onSelectFilter(null) }
                TriageFilterChip("AWAITING", selectedFilter == CandidateStatus.AWAITING_APPROVAL) {
                    onSelectFilter(CandidateStatus.AWAITING_APPROVAL)
                }
                TriageFilterChip("CHALLENGED", selectedFilter == CandidateStatus.CHALLENGED) {
                    onSelectFilter(CandidateStatus.CHALLENGED)
                }
                TriageFilterChip("INBOX", selectedFilter == CandidateStatus.INBOX) {
                    onSelectFilter(CandidateStatus.INBOX)
                }
                TriageFilterChip("REJECTED", selectedFilter == CandidateStatus.REJECTED) {
                    onSelectFilter(CandidateStatus.REJECTED)
                }
            }

            if (selectedCandidate != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(TerminalElevated)
                        .border(1.dp, NeonCyan.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "SELECTED: ${selectedCandidate.symbol} ${selectedCandidate.direction}",
                            style = MaterialTheme.typography.labelMedium,
                            color = NeonCyan,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "SCORE ${selectedCandidate.score} • R:R ${selectedCandidate.rrRatio}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
                    }
                    Text(
                        text = selectedCandidate.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        TriageActionPill(
                            label = "ESCALATE",
                            icon = Icons.Rounded.ArrowUpward,
                            accent = EmeraldMint,
                            testTag = "triage_escalate_button",
                            modifier = Modifier.weight(1f),
                            onClick = { onTriageCandidate(selectedCandidate.symbol, CandidateStatus.AWAITING_APPROVAL) },
                        )
                        TriageActionPill(
                            label = "CHALLENGE",
                            icon = Icons.Rounded.WarningAmber,
                            accent = AmberGold,
                            testTag = "triage_challenge_button",
                            modifier = Modifier.weight(1f),
                            onClick = { onTriageCandidate(selectedCandidate.symbol, CandidateStatus.CHALLENGED) },
                        )
                        TriageActionPill(
                            label = "REJECT",
                            icon = Icons.Rounded.Gavel,
                            accent = CoralCrimson,
                            testTag = "triage_reject_button",
                            modifier = Modifier.weight(1f),
                            onClick = { onTriageCandidate(selectedCandidate.symbol, CandidateStatus.REJECTED) },
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                candidates.forEach { item ->
                    val isSelected = item.symbol == selectedSymbol
                    val badgeColor = candidateStatusColor(item.status)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) badgeColor.copy(alpha = 0.12f) else TerminalElevated)
                            .border(
                                1.dp,
                                if (isSelected) badgeColor else TerminalBorder,
                                RoundedCornerShape(8.dp),
                            )
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { onSelectCandidate(item) }
                            .testTag("triage_row_${item.symbol}")
                            .padding(9.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "${item.score}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = badgeColor,
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${item.symbol} ${item.direction}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                )
                            }
                            Text(
                                text = "${item.stage.code} • ${item.status.name}",
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeColor,
                                fontSize = 9.sp,
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { (item.score / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = badgeColor,
                            trackColor = ObsidianBg,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = item.summary,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TriageFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) NeonCyan.copy(alpha = 0.2f) else TerminalElevated)
            .border(1.dp, if (selected) NeonCyan else TerminalBorder, RoundedCornerShape(6.dp))
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .testTag("terminal_filter_$label")
            .padding(horizontal = 8.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) NeonCyan else TextSecondary,
            fontSize = 9.sp,
        )
    }
}

@Composable
private fun TriageActionPill(
    label: String,
    icon: ImageVector,
    accent: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(accent.copy(alpha = 0.14f))
            .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .testTag(testTag)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = accent,
            modifier = Modifier.size(13.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            fontWeight = FontWeight.Bold,
            fontSize = 9.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun OperatorGateSection(
    ticket: TradeTicket?,
    deskLocked: Boolean,
    onApprove: () -> Unit,
    onReject: () -> Unit,
) {
    if (ticket != null) {
        OperatorTicketCard(
            ticket = ticket,
            deskLocked = deskLocked,
            onApprove = onApprove,
            onReject = onReject,
        )
    } else {
        TerminalPanelCard(
            title = "OPERATOR APPROVAL GATE",
            subtitle = "STATION 05 • EXECUTOR",
            badgeText = "CLEAR",
            badgeColor = NeonCyan,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = "No pending tickets",
                    tint = NeonCyan,
                    modifier = Modifier.size(28.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Doing Nothing Is a Valid Result",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                    Text(
                        text = "No trade ticket is awaiting approval. Escalate a candidate from the Triage Workbench or wait for the next 15m cycle.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                }
            }
        }
    }
}

@Composable
fun OperatorTicketCard(
    ticket: TradeTicket,
    deskLocked: Boolean,
    onApprove: () -> Unit,
    onReject: () -> Unit,
) {
    val dirColor = if (ticket.direction == "BUY") EmeraldMint else CoralCrimson
    TerminalPanelCard(
        title = "AWAITING OPERATOR APPROVAL",
        subtitle = "${ticket.id} • 8-FIELD VERIFIED TICKET",
        badgeText = ticket.confidenceScore,
        badgeColor = AmberGold,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = ticket.asset,
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(dirColor.copy(alpha = 0.16f))
                            .border(1.dp, dirColor, RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = "${ticket.direction} • ${ticket.positionSize} LOT",
                            style = MaterialTheme.typography.labelMedium,
                            color = dirColor,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Text(
                    text = "R:R ${ticket.riskRewardRatio}x",
                    style = MaterialTheme.typography.titleSmall,
                    color = NeonCyan,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PriceFieldBox("ENTRY", "${ticket.entry}", TextPrimary, Modifier.weight(1f))
                PriceFieldBox("STOP LOSS", "${ticket.stop}", CoralCrimson, Modifier.weight(1f))
                PriceFieldBox("TAKE PROFIT", "${ticket.takeProfit}", EmeraldMint, Modifier.weight(1f))
                PriceFieldBox("MAX LOSS", "$${ticket.maxLossUsd}", AmberGold, Modifier.weight(1f))
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ticket.clearedBy.forEach { role ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(role.accent.copy(alpha = 0.14f))
                            .border(1.dp, role.accent.copy(alpha = 0.4f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "✓ ${role.title}",
                            style = MaterialTheme.typography.labelSmall,
                            color = role.accent,
                        )
                    }
                }
            }

            Text(
                text = ticket.rationale,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )

            Text(
                text = "Conflict Watch: ${ticket.conflictingNote}",
                style = MaterialTheme.typography.labelSmall,
                color = AmberGold,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onReject,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .testTag("reject_trade_button"),
                    border = BorderStroke(1.dp, CoralCrimson),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralCrimson),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Reject trade", modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("REJECT (NO)")
                }

                Button(
                    onClick = onApprove,
                    enabled = !deskLocked,
                    modifier = Modifier
                        .weight(1.3f)
                        .heightIn(min = 48.dp)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .testTag("approve_trade_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldMint,
                        contentColor = ObsidianBg,
                    ),
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = "Approve trade", modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("APPROVE (YES)", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun PriceFieldBox(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(TerminalElevated)
            .border(1.dp, TerminalBorder, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        Text(text = value, style = MaterialTheme.typography.titleSmall, color = color)
    }
}

@Composable
private fun LiveFeedPanel(feedItems: List<FeedItem>) {
    TerminalPanelCard(
        title = "LIVE AUDIT STREAM",
        subtitle = "APPEND-ONLY FEED",
        badgeText = "${feedItems.size} EVENTS",
        badgeColor = NeonCyan,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            feedItems.take(6).forEach { item ->
                val tagColor = candidateStatusColor(item.status)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(TerminalElevated)
                        .border(1.dp, TerminalBorder, RoundedCornerShape(6.dp))
                        .padding(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "[${item.tag}]",
                            style = MaterialTheme.typography.labelSmall,
                            color = tagColor,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = item.timestamp,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                            fontSize = 9.sp,
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = item.message,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                }
            }
        }
    }
}

fun candidateStatusColor(status: CandidateStatus): Color = when (status) {
    CandidateStatus.AWAITING_APPROVAL, CandidateStatus.CLEARED, CandidateStatus.EXECUTED -> EmeraldMint
    CandidateStatus.CHALLENGED -> AmberGold
    CandidateStatus.REJECTED -> CoralCrimson
    CandidateStatus.INBOX -> NeonCyan
}
