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
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PhonelinkSetup
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.example.model.HereticMode
import com.example.model.LlmRoutingMode
import com.example.model.LocalLlmEndpoint
import com.example.model.TradingDeskUiState
import com.example.model.WorkspaceEntry
import com.example.model.WorkspaceFolder
import com.example.ui.components.DecisionTraceFlameChart
import com.example.ui.components.QuantMetricsChart
import com.example.ui.components.TerminalPanelCard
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

@Composable
fun PipelineAnalyticsScreen(
    state: TradingDeskUiState,
    onSelectFilter: (CandidateStatus?) -> Unit,
    onSelectCandidate: (CandidatePipelineItem) -> Unit,
    onTriageCandidate: (String, CandidateStatus) -> Unit,
    onSelectChartSymbol: (String) -> Unit,
) {
    val filtered = if (state.selectedPipelineFilter == null) {
        state.candidates
    } else {
        state.candidates.filter { it.status == state.selectedPipelineFilter }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
    ) {
        val isWide = maxWidth >= 700.dp
        if (isWide) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Left Pane: Score Ladder & Interactive Triage
                Column(
                    modifier = Modifier
                        .weight(0.46f)
                        .fillMaxHeight(),
                ) {
                    ScoreLadderPanel(
                        filtered = filtered,
                        selectedFilter = state.selectedPipelineFilter,
                        selectedSymbol = state.selectedCandidateSymbol,
                        onSelectFilter = onSelectFilter,
                        onSelectCandidate = onSelectCandidate,
                        onTriageCandidate = onTriageCandidate,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // Right Pane: Flame Graph + Quant Chart
                Column(
                    modifier = Modifier
                        .weight(0.54f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    DecisionTraceFlameChart(spans = state.traceSpans)
                    QuantMetricsChart(
                        candles = state.candles,
                        selectedSymbol = state.selectedChartSymbol,
                        availableSymbols = state.candlesBySymbol.keys.toList().ifEmpty { listOf("XAUUSD") },
                        onSelectSymbol = onSelectChartSymbol,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { DecisionTraceFlameChart(spans = state.traceSpans) }
                item {
                    QuantMetricsChart(
                        candles = state.candles,
                        selectedSymbol = state.selectedChartSymbol,
                        availableSymbols = state.candlesBySymbol.keys.toList().ifEmpty { listOf("XAUUSD") },
                        onSelectSymbol = onSelectChartSymbol,
                    )
                }
                item {
                    ScoreLadderPanel(
                        filtered = filtered,
                        selectedFilter = state.selectedPipelineFilter,
                        selectedSymbol = state.selectedCandidateSymbol,
                        onSelectFilter = onSelectFilter,
                        onSelectCandidate = onSelectCandidate,
                        onTriageCandidate = onTriageCandidate,
                    )
                }
            }
        }
    }
}

@Composable
private fun ScoreLadderPanel(
    filtered: List<CandidatePipelineItem>,
    selectedFilter: CandidateStatus?,
    selectedSymbol: String?,
    onSelectFilter: (CandidateStatus?) -> Unit,
    onSelectCandidate: (CandidatePipelineItem) -> Unit,
    onTriageCandidate: (String, CandidateStatus) -> Unit,
    modifier: Modifier = Modifier,
) {
    TerminalPanelCard(
        title = "SCORE LADDER & TRIAGE",
        subtitle = "DROPS • DENSITY • DECISIONS",
        badgeText = "${filtered.size} ITEMS",
        badgeColor = RoyalViolet,
        modifier = modifier,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChipPill("ALL", selectedFilter == null) { onSelectFilter(null) }
                FilterChipPill("AWAITING", selectedFilter == CandidateStatus.AWAITING_APPROVAL) {
                    onSelectFilter(CandidateStatus.AWAITING_APPROVAL)
                }
                FilterChipPill("CHALLENGED", selectedFilter == CandidateStatus.CHALLENGED) {
                    onSelectFilter(CandidateStatus.CHALLENGED)
                }
                FilterChipPill("REJECTED", selectedFilter == CandidateStatus.REJECTED) {
                    onSelectFilter(CandidateStatus.REJECTED)
                }
                FilterChipPill("INBOX", selectedFilter == CandidateStatus.INBOX) {
                    onSelectFilter(CandidateStatus.INBOX)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                filtered.forEach { candidate ->
                    CandidateLadderRow(
                        item = candidate,
                        selected = candidate.symbol == selectedSymbol,
                        onSelect = { onSelectCandidate(candidate) },
                        onEscalate = { onTriageCandidate(candidate.symbol, CandidateStatus.AWAITING_APPROVAL) },
                        onChallenge = { onTriageCandidate(candidate.symbol, CandidateStatus.CHALLENGED) },
                        onReject = { onTriageCandidate(candidate.symbol, CandidateStatus.REJECTED) },
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterChipPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) NeonCyan.copy(alpha = 0.2f) else TerminalElevated)
            .border(1.dp, if (selected) NeonCyan else TerminalBorder, RoundedCornerShape(6.dp))
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .testTag("filter_$label")
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) NeonCyan else TextSecondary,
        )
    }
}

@Composable
private fun CandidateLadderRow(
    item: CandidatePipelineItem,
    selected: Boolean,
    onSelect: () -> Unit,
    onEscalate: () -> Unit,
    onChallenge: () -> Unit,
    onReject: () -> Unit,
) {
    val badgeColor = candidateStatusColor(item.status)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) badgeColor.copy(alpha = 0.12f) else TerminalElevated)
            .border(1.dp, if (selected) badgeColor else TerminalBorder, RoundedCornerShape(8.dp))
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onSelect)
            .padding(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${item.score}",
                    style = MaterialTheme.typography.titleMedium,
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
                text = "${item.stage.title} • ${item.status.name}",
                style = MaterialTheme.typography.labelSmall,
                color = badgeColor,
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
        LinearProgressIndicator(
            progress = { (item.score / 100f).coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = badgeColor,
            trackColor = ObsidianBg,
        )
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = "${item.summary}  (Spread ${item.spreadPts} pts • R:R ${item.rrRatio})",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SmallActionChip("ESCALATE", Icons.Rounded.ArrowUpward, EmeraldMint, onEscalate)
            SmallActionChip("CHALLENGE", Icons.Rounded.WarningAmber, AmberGold, onChallenge)
            SmallActionChip("REJECT", Icons.Rounded.Gavel, CoralCrimson, onReject)
        }
    }
}

@Composable
private fun SmallActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(accent.copy(alpha = 0.14f))
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(5.dp))
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(12.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = accent, fontSize = 9.sp)
    }
}

@Composable
fun WorkspaceExplorerScreen(
    state: TradingDeskUiState,
    onSelectFolder: (WorkspaceFolder) -> Unit,
    onSelectEntry: (WorkspaceEntry) -> Unit,
) {
    val entries = state.workspaceEntries.filter { it.folder == state.selectedFolder }
    val selectedEntry = entries.firstOrNull { it.id == state.selectedWorkspaceEntryId } ?: entries.firstOrNull()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
    ) {
        val isWide = maxWidth >= 720.dp
        if (isWide) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Pane 1: Folder Tree
                TerminalPanelCard(
                    title = "GROK_TRADING_DESK",
                    subtitle = "7 FOLDERS",
                    badgeText = "TREE",
                    badgeColor = NeonCyan,
                    modifier = Modifier
                        .weight(0.25f)
                        .fillMaxHeight(),
                ) {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        WorkspaceFolder.entries.forEach { folder ->
                            val active = folder == state.selectedFolder
                            val count = state.workspaceEntries.count { it.folder == folder }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (active) NeonCyan.copy(alpha = 0.16f) else TerminalElevated)
                                    .border(
                                        1.dp,
                                        if (active) NeonCyan else TerminalBorder,
                                        RoundedCornerShape(8.dp),
                                    )
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable { onSelectFolder(folder) }
                                    .testTag("folder_${folder.folderName.lowercase()}")
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Folder,
                                        contentDescription = folder.folderName,
                                        tint = if (active) NeonCyan else TextSecondary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = folder.folderName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) NeonCyan else TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = "$count",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) NeonCyan else TextMuted,
                                )
                            }
                        }
                    }
                }

                // Pane 2: Folder Entries List
                TerminalPanelCard(
                    title = state.selectedFolder.folderName,
                    subtitle = state.selectedFolder.purpose,
                    badgeText = "${entries.size} FILES",
                    badgeColor = RoyalViolet,
                    modifier = Modifier
                        .weight(0.38f)
                        .fillMaxHeight(),
                ) {
                    if (entries.isEmpty()) {
                        Text(
                            text = "No records in ${state.selectedFolder.folderName}/ yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted,
                            modifier = Modifier.padding(12.dp),
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(entries, key = { it.id }) { entry ->
                                val isSel = entry.id == selectedEntry?.id
                                WorkspaceEntryCard(
                                    entry = entry,
                                    selected = isSel,
                                    onClick = { onSelectEntry(entry) },
                                )
                            }
                        }
                    }
                }

                // Pane 3: JSON / Audit Record Inspector
                TerminalPanelCard(
                    title = "LEDGER INSPECTOR",
                    subtitle = "APPEND-ONLY RECORD VIEW",
                    badgeText = selectedEntry?.verdict ?: "EMPTY",
                    badgeColor = selectedEntry?.agent?.accent ?: TextMuted,
                    modifier = Modifier
                        .weight(0.37f)
                        .fillMaxHeight(),
                ) {
                    WorkspaceInspectorPane(entry = selectedEntry)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    TerminalPanelCard(
                        title = "GROK_TRADING_DESK",
                        subtitle = "7 SHARED FOLDERS • APPEND-ONLY LEDGER",
                        badgeText = state.selectedFolder.folderName,
                        badgeColor = NeonCyan,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                WorkspaceFolder.entries.forEach { folder ->
                                    val active = folder == state.selectedFolder
                                    val count = state.workspaceEntries.count { it.folder == folder }
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (active) NeonCyan.copy(alpha = 0.16f) else TerminalElevated)
                                            .border(1.dp, if (active) NeonCyan else TerminalBorder, RoundedCornerShape(8.dp))
                                            .clickable { onSelectFolder(folder) }
                                            .testTag("folder_${folder.folderName.lowercase()}")
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Folder,
                                            contentDescription = folder.folderName,
                                            tint = if (active) NeonCyan else TextSecondary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "${folder.folderName} ($count)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (active) NeonCyan else TextPrimary,
                                        )
                                    }
                                }
                            }
                            Text(
                                text = state.selectedFolder.purpose,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                            )
                        }
                    }
                }
                items(entries, key = { it.id }) { entry ->
                    WorkspaceEntryCard(
                        entry = entry,
                        selected = entry.id == selectedEntry?.id,
                        onClick = { onSelectEntry(entry) },
                    )
                }
            }
        }
    }
}

@Composable
private fun WorkspaceEntryCard(
    entry: WorkspaceEntry,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick),
        color = if (selected) entry.agent.accent.copy(alpha = 0.12f) else TerminalCard,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (selected) entry.agent.accent else TerminalBorder),
    ) {
        Column(modifier = Modifier.padding(11.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = entry.filename,
                    style = MaterialTheme.typography.labelSmall,
                    color = NeonCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = entry.verdict,
                    style = MaterialTheme.typography.labelSmall,
                    color = entry.agent.accent,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${entry.symbol} • ${entry.agent.title}",
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = entry.detail,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = entry.timestampUtc,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
            )
        }
    }
}

@Composable
private fun WorkspaceInspectorPane(entry: WorkspaceEntry?) {
    if (entry == null) {
        Text(
            text = "Select any workspace record on the left to inspect its immutable JSON payload.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextMuted,
        )
        return
    }

    val jsonPreview = """
        {
          "id": "${entry.id}",
          "folder": "GROK_TRADING_DESK/${entry.folder.folderName}",
          "filename": "${entry.filename}",
          "symbol": "${entry.symbol}",
          "station": "${entry.agent.stationIndex}_${entry.agent.title}",
          "verdict": "${entry.verdict}",
          "timestamp_utc": "${entry.timestampUtc}",
          "detail": "${entry.detail}"
        }
    """.trimIndent()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(ObsidianBg)
                .border(1.dp, TerminalBorder, RoundedCornerShape(8.dp))
                .padding(12.dp),
        ) {
            Text(
                text = jsonPreview,
                style = MaterialTheme.typography.bodySmall,
                color = EmeraldMint,
            )
        }
        Text(
            text = "Rule: ${entry.agent.strictRule}",
            style = MaterialTheme.typography.labelSmall,
            color = AmberGold,
        )
    }
}

@Composable
fun AgentsAndRiskScreen(
    state: TradingDeskUiState,
    onBridgeUrlChange: (String) -> Unit,
    onSyncBridge: () -> Unit,
    onToggleDeskLock: () -> Unit,
    onScanLocalLlms: () -> Unit,
    onSelectRoutingMode: (LlmRoutingMode) -> Unit,
    onSelectHereticMode: (HereticMode) -> Unit,
    onSelectLocalModel: (LocalLlmEndpoint) -> Unit,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
    ) {
        val isWide = maxWidth >= 740.dp
        if (isWide) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.52f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    LlmEngineControlCard(
                        state = state,
                        onScanLocalLlms = onScanLocalLlms,
                        onSelectRoutingMode = onSelectRoutingMode,
                        onSelectHereticMode = onSelectHereticMode,
                        onSelectLocalModel = onSelectLocalModel,
                    )
                    PythonBridgeSyncCard(
                        state = state,
                        onBridgeUrlChange = onBridgeUrlChange,
                        onSyncBridge = onSyncBridge,
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(0.48f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    RiskGuardrailCard(state = state, onToggleDeskLock = onToggleDeskLock)
                    AgentRole.entries.forEach { role ->
                        AgentRoleCard(role)
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    LlmEngineControlCard(
                        state = state,
                        onScanLocalLlms = onScanLocalLlms,
                        onSelectRoutingMode = onSelectRoutingMode,
                        onSelectHereticMode = onSelectHereticMode,
                        onSelectLocalModel = onSelectLocalModel,
                    )
                }
                item { RiskGuardrailCard(state = state, onToggleDeskLock = onToggleDeskLock) }
                item {
                    PythonBridgeSyncCard(
                        state = state,
                        onBridgeUrlChange = onBridgeUrlChange,
                        onSyncBridge = onSyncBridge,
                    )
                }
                items(AgentRole.entries) { role ->
                    AgentRoleCard(role)
                }
            }
        }
    }
}

@Composable
private fun LlmEngineControlCard(
    state: TradingDeskUiState,
    onScanLocalLlms: () -> Unit,
    onSelectRoutingMode: (LlmRoutingMode) -> Unit,
    onSelectHereticMode: (HereticMode) -> Unit,
    onSelectLocalModel: (LocalLlmEndpoint) -> Unit,
) {
    val llm = state.llmEngine
    TerminalPanelCard(
        title = "AGNOSTIC LLM & HERETIC ENGINE",
        subtitle = "${llm.activeProvider.uppercase()} • ${llm.activeModel}",
        badgeText = if (llm.hereticMode == HereticMode.OFF) llm.routingMode.label else "HERETIC",
        badgeColor = if (llm.hereticMode == HereticMode.OFF) NeonCyan else RoyalViolet,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Routing Policy",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LlmRoutingMode.entries.forEach { mode ->
                    val selected = mode == llm.routingMode
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (selected) NeonCyan.copy(alpha = 0.2f) else TerminalElevated)
                            .border(1.dp, if (selected) NeonCyan else TerminalBorder, RoundedCornerShape(6.dp))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { onSelectRoutingMode(mode) }
                            .testTag("routing_${mode.apiValue}")
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) NeonCyan else TextSecondary,
                        )
                    }
                }
            }

            Text(
                text = "Heretic Contrarian Profile (Adversarial Audit)",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                HereticMode.entries.forEach { mode ->
                    val selected = mode == llm.hereticMode
                    val color = if (mode == HereticMode.OFF) TextSecondary else RoyalViolet
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (selected) color.copy(alpha = 0.2f) else TerminalElevated)
                            .border(1.dp, if (selected) color else TerminalBorder, RoundedCornerShape(6.dp))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { onSelectHereticMode(mode) }
                            .testTag("heretic_${mode.apiValue}")
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) color else TextSecondary,
                        )
                    }
                }
            }

            Button(
                onClick = onScanLocalLlms,
                enabled = !llm.isScanning,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .testTag("scan_local_llms_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = RoyalViolet,
                    contentColor = TextPrimary,
                ),
            ) {
                if (llm.isScanning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = TextPrimary,
                    )
                } else {
                    Icon(Icons.Rounded.Radar, contentDescription = "Scan local LLMs")
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (llm.isScanning) "SCANNING LOCAL LLM PORTS..." else "SCAN FOR LOCAL LLMS",
                    fontWeight = FontWeight.Bold,
                )
            }

            Text(
                text = llm.lastScanLabel,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
            )

            if (llm.discoveredLocalLlms.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(TerminalElevated)
                        .border(1.dp, TerminalBorder, RoundedCornerShape(8.dp))
                        .padding(10.dp),
                ) {
                    Text(
                        text = "Probes Ollama (:11434), LM Studio (:1234), llama.cpp (:8080), vLLM (:8000), Jan (:1337), LocalAI (:8081). Start a local runtime or sync Python bridge to populate.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    llm.discoveredLocalLlms.forEach { item ->
                        val isCurrent = item.model == llm.activeModel && item.endpoint == llm.activeEndpoint
                        val border = when {
                            isCurrent -> EmeraldMint
                            item.isHeretic -> RoyalViolet
                            else -> TerminalBorder
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isCurrent) EmeraldMint.copy(alpha = 0.12f) else TerminalElevated)
                                .border(1.dp, border, RoundedCornerShape(8.dp))
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable { onSelectLocalModel(item) }
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.Psychology,
                                        contentDescription = item.model,
                                        tint = if (item.isHeretic) RoyalViolet else NeonCyan,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = item.model,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                    )
                                }
                                Text(
                                    text = "${item.provider.uppercase()} • ${item.endpoint} • ${item.latencyMs}ms",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (item.isHeretic) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(RoyalViolet.copy(alpha = 0.2f))
                                            .border(1.dp, RoyalViolet, RoundedCornerShape(4.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    ) {
                                        Text("HERETIC", style = MaterialTheme.typography.labelSmall, color = RoyalViolet)
                                    }
                                }
                                if (isCurrent) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(EmeraldMint.copy(alpha = 0.2f))
                                            .border(1.dp, EmeraldMint, RoundedCornerShape(4.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    ) {
                                        Text("ACTIVE", style = MaterialTheme.typography.labelSmall, color = EmeraldMint)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RiskGuardrailCard(
    state: TradingDeskUiState,
    onToggleDeskLock: () -> Unit,
) {
    TerminalPanelCard(
        title = "RISK DESK & LOCK CONTROL",
        subtitle = "DAILY EXPOSURE GUARDRAIL",
        badgeText = if (state.summary.deskLocked) "LOCKED" else "ARMED",
        badgeColor = if (state.summary.deskLocked) CoralCrimson else EmeraldMint,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val usedPct = (
                (state.summary.dailyLossLimitUsd - state.summary.remainingRiskUsd) /
                    state.summary.dailyLossLimitUsd.coerceAtLeast(1.0)
                ).toFloat().coerceIn(0f, 1f)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Remaining Daily Risk: $${state.summary.remainingRiskUsd}",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                )
                Text(
                    text = "Limit: $${state.summary.dailyLossLimitUsd}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                )
            }
            LinearProgressIndicator(
                progress = { 1f - usedPct },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = if (state.summary.deskLocked) CoralCrimson else EmeraldMint,
                trackColor = ObsidianBg,
            )
            Button(
                onClick = onToggleDeskLock,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .testTag("toggle_desk_lock_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (state.summary.deskLocked) EmeraldMint else CoralCrimson,
                    contentColor = ObsidianBg,
                ),
            ) {
                Icon(
                    imageVector = if (state.summary.deskLocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                    contentDescription = "Toggle desk lock",
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (state.summary.deskLocked) "OPERATOR UNLOCK DESK" else "LOCK DESK (EMERGENCY HALT)",
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun PythonBridgeSyncCard(
    state: TradingDeskUiState,
    onBridgeUrlChange: (String) -> Unit,
    onSyncBridge: () -> Unit,
) {
    TerminalPanelCard(
        title = "PYTHON MT5 & MOBILE SYNC BRIDGE",
        subtitle = "DESKTOP <-> MOBILE COMPANION STATE SYNC",
        badgeText = if (state.isBridgeConnected) "ONLINE" else "OFFLINE",
        badgeColor = if (state.isBridgeConnected) EmeraldMint else AmberGold,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.PhonelinkSetup,
                    contentDescription = "Mobile companion bridge",
                    tint = if (state.isBridgeConnected) EmeraldMint else NeonCyan,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = state.bridgeStatusMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                )
            }
            OutlinedTextField(
                value = state.bridgeUrl,
                onValueChange = onBridgeUrlChange,
                singleLine = true,
                label = { Text("Bot Bridge URL") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bridge_url_input"),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NeonCyan,
                    unfocusedBorderColor = TerminalBorder,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                ),
            )
            Button(
                onClick = onSyncBridge,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .testTag("sync_bridge_button"),
                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = ObsidianBg),
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Sync Python Bot")
                Spacer(modifier = Modifier.width(8.dp))
                Text("SYNC DESKTOP & MOBILE BRIDGE", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun AgentRoleCard(role: AgentRole) {
    TerminalPanelCard(
        title = "${role.stationIndex} ${role.title}",
        subtitle = "STATION ${role.code}",
        badgeText = "ROLE LOCKED",
        badgeColor = role.accent,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(text = role.mandate, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            Text(text = "Constraint: ${role.strictRule}", style = MaterialTheme.typography.labelSmall, color = AmberGold)
            Text(text = "Outputs: ${role.outputs}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
        }
    }
}
