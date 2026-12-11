package com.example.model

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.AmberGold
import com.example.ui.theme.ElectricIndigo
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.RoyalViolet
import com.example.ui.theme.VividSky

enum class DeskTab(val label: String, val shortcut: String) {
    TERMINAL("Terminal", "1"),
    PIPELINE("Triage", "2"),
    WORKSPACE("Ledger", "3"),
    AGENTS("Workstation", "4"),
    ROTUNDA("Rotunda", "5"),
}

enum class LlmRoutingMode(val apiValue: String, val label: String) {
    AUTO("auto", "AUTO"),
    GROQ("groq", "GROQ"),
    LOCAL_FIRST("local_first", "LOCAL 1ST"),
    LOCAL_ONLY("local_only", "LOCAL ONLY"),
    HERETIC("heretic", "HERETIC"),
}

enum class HereticMode(val apiValue: String, val label: String) {
    OFF("off", "OFF"),
    SKEPTIC_ONLY("skeptic_only", "SKEPTIC ONLY"),
    FULL_CONTRARIAN("full_contrarian", "FULL CONTRARIAN"),
}

data class LocalLlmEndpoint(
    val provider: String,
    val protocol: String,
    val endpoint: String,
    val model: String,
    val latencyMs: Double,
    val isHeretic: Boolean,
    val parameterSize: String = "",
)

data class LlmEngineState(
    val routingMode: LlmRoutingMode = LlmRoutingMode.AUTO,
    val activeProvider: String = "groq",
    val activeModel: String = "GPT-OSS-20B",
    val activeEndpoint: String = "https://api.groq.com/openai/v1",
    val hereticMode: HereticMode = HereticMode.SKEPTIC_ONLY,
    val hereticModel: String? = null,
    val discoveredLocalLlms: List<LocalLlmEndpoint> = emptyList(),
    val isScanning: Boolean = false,
    val lastScanLabel: String = "Not scanned yet",
)

enum class AgentRole(
    val stationIndex: String,
    val code: String,
    val title: String,
    val accent: Color,
    val mandate: String,
    val strictRule: String,
    val outputs: String,
) {
    SCOUT(
        stationIndex = "01",
        code = "SCT",
        title = "SCOUT",
        accent = NeonCyan,
        mandate = "Monitors approved markets for volume spikes, liquidity dislocations, and macro catalysts.",
        strictRule = "May surface setups only. Never analyzes, approves, sizes, or executes.",
        outputs = "Asset, Timestamp, Signal, Source, Why It Matters, TTL",
    ),
    ANALYST(
        stationIndex = "02",
        code = "ANL",
        title = "ANALYST",
        accent = ElectricIndigo,
        mandate = "Evaluates 15m/1H structure via agnostic LLM router (Groq GPT-OSS-20B or active Local LLM).",
        strictRule = "Never hides conflicting evidence or invents data. Returns REJECTED if unsupported.",
        outputs = "Thesis, Supporting & Conflicting Evidence, Invalidation, Entry/SL/TP",
    ),
    SKEPTIC(
        stationIndex = "03",
        code = "SKP",
        title = "SKEPTIC",
        accent = AmberGold,
        mandate = "9-point adversarial microstructure check + Heretic LLM contrarian audit hunting retail traps.",
        strictRule = "Assumes every setup is wrong until evidence survives. Outputs CHALLENGED, REJECTED, or CLEARED.",
        outputs = "Verdict, Fatal Issues, Heretic Trap Audit, 9-Check Matrix",
    ),
    RISK(
        stationIndex = "04",
        code = "RSK",
        title = "RISK",
        accent = EmeraldMint,
        mandate = "Reviews CLEARED setups only. Sizes lots, caps account loss, and enforces daily loss limits.",
        strictRule = "May reduce size or reject. Locks entire desk if daily loss limit is reached.",
        outputs = "Max Position Size, Max Loss, Entry/Stop/Exit Conditions, Exposure",
    ),
    EXECUTOR(
        stationIndex = "05",
        code = "EXC",
        title = "EXECUTOR",
        accent = VividSky,
        mandate = "Verifies all 8 ticket fields and operator approval before dispatching MT5 market order.",
        strictRule = "Zero authority to alter asset, direction, size, stop, or exit plan. Never retries indefinitely.",
        outputs = "MT5 Deal Ticket, Retcode Confirmation, Fill Price",
    ),
    LOGGER(
        stationIndex = "06",
        code = "LOG",
        title = "LOGGER",
        accent = RoyalViolet,
        mandate = "Records every candidate, rejection, approval, attempted order, fill, and failed assumption.",
        strictRule = "Strictly append-only. Losing trades may never be deleted, hidden, or rewritten.",
        outputs = "AUDIT_LOG JSONL, DAILY_REPORTS, Failed Assumption Notes",
    ),
}

enum class CandidateStatus {
    INBOX,
    CLEARED,
    CHALLENGED,
    REJECTED,
    AWAITING_APPROVAL,
    EXECUTED,
}

enum class WorkspaceFolder(val folderName: String, val purpose: String) {
    INBOX("INBOX", "New candidate setups surfaced by SCOUT"),
    RESEARCH("RESEARCH", "ANALYST & SKEPTIC evidence and source snapshots"),
    TICKETS("TICKETS", "Complete 8-field trade proposals cleared by RISK"),
    REJECTED("REJECTED", "Declined, challenged, and expired setups"),
    POSITIONS("POSITIONS", "Operator-approved open MT5 positions"),
    AUDIT_LOG("AUDIT_LOG", "Append-only decision history (immutable)"),
    DAILY_REPORTS("DAILY_REPORTS", "End-of-day and cycle desk summaries"),
}

data class DeskSummary(
    val activeCandidates: Int = 2,
    val challenged: Int = 3,
    val rejected: Int = 7,
    val awaitingApproval: Int = 1,
    val openPositions: Int = 2,
    val dailyPnlUsd: Double = 142.80,
    val remainingRiskUsd: Double = 250.0,
    val dailyLossLimitUsd: Double = 250.0,
    val systemStatus: String = "AWAITING_APPROVAL",
    val deskLocked: Boolean = false,
    val lockReason: String = "",
    val activeCycleCount: String = "5 / 6",
    val avgLatencyMs: Int = 184,
)

data class TradeTicket(
    val id: String,
    val asset: String,
    val direction: String,
    val positionSize: Double,
    val entry: Double,
    val entryCondition: String,
    val stop: Double,
    val takeProfit: Double,
    val exitPlan: String,
    val maxLossUsd: Double,
    val confidenceScore: String,
    val riskRewardRatio: Double,
    val rationale: String,
    val approvalStatus: String,
    val clearedBy: List<AgentRole>,
    val conflictingNote: String,
)

data class FeedItem(
    val id: String,
    val tag: String,
    val message: String,
    val status: CandidateStatus,
    val timestamp: String,
)

data class TraceSpan(
    val agent: AgentRole,
    val label: String,
    val startFraction: Float,
    val widthFraction: Float,
    val durationMs: Int,
    val outcome: String,
)

data class CandidatePipelineItem(
    val symbol: String,
    val direction: String,
    val stage: AgentRole,
    val status: CandidateStatus,
    val score: Int,
    val spreadPts: Int,
    val rrRatio: String,
    val summary: String,
    val timestamp: String,
)

data class CandlePoint(
    val open: Float,
    val high: Float,
    val low: Float,
    val close: Float,
    val ema: Float,
)

data class WorkspaceEntry(
    val id: String,
    val folder: WorkspaceFolder,
    val filename: String,
    val symbol: String,
    val agent: AgentRole,
    val verdict: String,
    val detail: String,
    val timestampUtc: String,
)

data class TradingDeskUiState(
    val selectedTab: DeskTab = DeskTab.TERMINAL,
    val selectedAgent: AgentRole = AgentRole.SCOUT,
    val selectedFolder: WorkspaceFolder = WorkspaceFolder.AUDIT_LOG,
    val selectedPipelineFilter: CandidateStatus? = null,
    val selectedCandidateSymbol: String? = "XAUUSD",
    val selectedChartSymbol: String = "XAUUSD",
    val selectedWorkspaceEntryId: String? = "w1",
    val isSidebarExpanded: Boolean = true,
    val isFullScreen: Boolean = true,
    val summary: DeskSummary = DeskSummary(),
    val llmEngine: LlmEngineState = LlmEngineState(),
    val pendingTicket: TradeTicket? = null,
    val feedItems: List<FeedItem> = emptyList(),
    val traceSpans: List<TraceSpan> = emptyList(),
    val candidates: List<CandidatePipelineItem> = emptyList(),
    val candles: List<CandlePoint> = emptyList(),
    val candlesBySymbol: Map<String, List<CandlePoint>> = emptyMap(),
    val workspaceEntries: List<WorkspaceEntry> = emptyList(),
    val bridgeUrl: String = "http://10.0.2.2:8787",
    val isBridgeConnected: Boolean = false,
    val bridgeStatusMessage: String = "Preview Mode (Connect Python main.py bridge to sync desktop & mobile)",
    val lastMobileSyncUtc: String? = null,
    val actionBanner: String? = null,
    val utcClockText: String = "20:10:44 UTC",
)
