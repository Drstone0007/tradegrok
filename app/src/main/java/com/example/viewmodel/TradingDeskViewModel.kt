package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.model.AgentRole
import com.example.model.CandidatePipelineItem
import com.example.model.CandidateStatus
import com.example.model.CandlePoint
import com.example.model.DeskSummary
import com.example.model.DeskTab
import com.example.model.FeedItem
import com.example.model.HereticMode
import com.example.model.LlmEngineState
import com.example.model.LlmRoutingMode
import com.example.model.LocalLlmEndpoint
import com.example.model.TraceSpan
import com.example.model.TradeTicket
import com.example.model.TradingDeskUiState
import com.example.model.WorkspaceEntry
import com.example.model.WorkspaceFolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

class TradingDeskViewModel : ViewModel() {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(2, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .build()

    private val probeClient = OkHttpClient.Builder()
        .connectTimeout(600, TimeUnit.MILLISECONDS)
        .readTimeout(750, TimeUnit.MILLISECONDS)
        .build()

    private val _uiState = MutableStateFlow(createInitialPreviewState())
    val uiState: StateFlow<TradingDeskUiState> = _uiState.asStateFlow()

    init {
        startClockLoop()
    }

    private fun startClockLoop() {
        viewModelScope.launch {
            val fmt = SimpleDateFormat("HH:mm:ss 'UTC'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            while (true) {
                _uiState.update { it.copy(utcClockText = fmt.format(Date())) }
                delay(1000L)
            }
        }
    }

    fun selectTab(tab: DeskTab) {
        _uiState.update { it.copy(selectedTab = tab, actionBanner = null) }
    }

    fun stepInsideFromRotunda(moduleId: String, tabName: String) {
        val targetTab = when (tabName.uppercase(Locale.US)) {
            "PIPELINE", "TRIAGE" -> DeskTab.PIPELINE
            "WORKSPACE", "LEDGER" -> DeskTab.WORKSPACE
            "AGENTS", "WORKSTATION" -> DeskTab.AGENTS
            else -> DeskTab.TERMINAL
        }
        val targetAgent = AgentRole.entries.firstOrNull { it.name == moduleId.uppercase(Locale.US) }
        val targetFolder = when (moduleId.uppercase(Locale.US)) {
            "WORKSPACE_INBOX" -> WorkspaceFolder.INBOX
            "WORKSPACE_RESEARCH" -> WorkspaceFolder.RESEARCH
            "WORKSPACE_TICKETS" -> WorkspaceFolder.TICKETS
            "WORKSPACE_REJECTED" -> WorkspaceFolder.REJECTED
            "WORKSPACE_POSITIONS" -> WorkspaceFolder.POSITIONS
            "WORKSPACE_AUDIT", "LOGGER" -> WorkspaceFolder.AUDIT_LOG
            "WORKSPACE_REPORTS" -> WorkspaceFolder.DAILY_REPORTS
            else -> null
        }

        _uiState.update { state ->
            val nextFolder = targetFolder ?: state.selectedFolder
            val firstEntry = state.workspaceEntries.firstOrNull { it.folder == nextFolder }?.id
            state.copy(
                selectedTab = targetTab,
                selectedAgent = targetAgent ?: state.selectedAgent,
                selectedFolder = nextFolder,
                selectedWorkspaceEntryId = firstEntry ?: state.selectedWorkspaceEntryId,
                actionBanner = "STONEWEBINFOMIX → Entered $moduleId",
            )
        }

        if (moduleId.equals("LOCAL_LLM", ignoreCase = true)) {
            scanLocalLlms()
        }
    }

    fun toggleSidebar() {
        _uiState.update { it.copy(isSidebarExpanded = !it.isSidebarExpanded) }
    }

    fun toggleFullScreen() {
        _uiState.update { it.copy(isFullScreen = !it.isFullScreen) }
    }

    fun selectAgent(agent: AgentRole) {
        _uiState.update { it.copy(selectedAgent = agent) }
    }

    fun selectFolder(folder: WorkspaceFolder) {
        _uiState.update { state ->
            val firstEntry = state.workspaceEntries.firstOrNull { it.folder == folder }?.id
            state.copy(
                selectedFolder = folder,
                selectedWorkspaceEntryId = firstEntry,
            )
        }
    }

    fun selectWorkspaceEntry(entry: WorkspaceEntry) {
        _uiState.update { it.copy(selectedWorkspaceEntryId = entry.id) }
    }

    fun selectPipelineFilter(filter: CandidateStatus?) {
        _uiState.update { it.copy(selectedPipelineFilter = filter) }
    }

    fun selectCandidate(candidate: CandidatePipelineItem) {
        _uiState.update { state ->
            val symbolCandles = state.candlesBySymbol[candidate.symbol] ?: state.candles
            state.copy(
                selectedCandidateSymbol = candidate.symbol,
                selectedChartSymbol = candidate.symbol,
                candles = symbolCandles,
                selectedAgent = candidate.stage,
            )
        }
    }

    fun selectChartSymbol(symbol: String) {
        _uiState.update { state ->
            val symbolCandles = state.candlesBySymbol[symbol] ?: state.candles
            state.copy(
                selectedChartSymbol = symbol,
                candles = symbolCandles,
            )
        }
    }

    fun triageCandidate(symbol: String, targetStatus: CandidateStatus) {
        _uiState.update { state ->
            val item = state.candidates.firstOrNull { it.symbol == symbol } ?: return@update state
            if (item.status == targetStatus) return@update state

            val nextStage = when (targetStatus) {
                CandidateStatus.AWAITING_APPROVAL -> AgentRole.EXECUTOR
                CandidateStatus.CHALLENGED -> AgentRole.SKEPTIC
                CandidateStatus.REJECTED -> AgentRole.RISK
                CandidateStatus.CLEARED -> AgentRole.RISK
                CandidateStatus.INBOX -> AgentRole.SCOUT
                CandidateStatus.EXECUTED -> AgentRole.LOGGER
            }

            val updatedSummaryNote = when (targetStatus) {
                CandidateStatus.AWAITING_APPROVAL -> "Triaged by Desktop Operator -> Queued for Station 05 Gate"
                CandidateStatus.CHALLENGED -> "Desktop Triage: Held for Skeptic & spread verification"
                CandidateStatus.REJECTED -> "Desktop Triage: Rejected & archived to REJECTED/"
                else -> item.summary
            }

            val updatedCandidates = state.candidates.map {
                if (it.symbol == symbol) {
                    it.copy(
                        status = targetStatus,
                        stage = nextStage,
                        summary = updatedSummaryNote,
                        timestamp = state.utcClockText.take(5),
                    )
                } else {
                    it
                }
            }

            val latestCandle = state.candlesBySymbol[symbol]?.lastOrNull()
            val entryPrice = latestCandle?.close?.toDouble() ?: 1.0850
            val isBuy = item.direction.equals("BUY", ignoreCase = true)
            val stopDist = if (symbol == "XAUUSD") 7.5 else if (symbol == "USDJPY") 0.45 else if (symbol == "NAS100") 65.0 else 0.0030
            val tpDist = stopDist * 2.0

            val nextTicket = if (targetStatus == CandidateStatus.AWAITING_APPROVAL) {
                TradeTicket(
                    id = "TKT-${symbol}-${System.currentTimeMillis() % 1000}",
                    asset = item.symbol,
                    direction = item.direction,
                    positionSize = 0.02,
                    entry = kotlin.math.round(entryPrice * 10000.0) / 10000.0,
                    entryCondition = "15m structure holds above key intraday VWAP",
                    stop = kotlin.math.round((if (isBuy) entryPrice - stopDist else entryPrice + stopDist) * 10000.0) / 10000.0,
                    takeProfit = kotlin.math.round((if (isBuy) entryPrice + tpDist else entryPrice - tpDist) * 10000.0) / 10000.0,
                    exitPlan = "Hard TP/SL or H1 invalidation",
                    maxLossUsd = 15.0,
                    confidenceScore = "${item.score}%",
                    riskRewardRatio = 2.0,
                    rationale = "Desktop triage escalated ${item.symbol} ${item.direction} (${item.rrRatio} R:R, ${item.spreadPts} pts spread).",
                    approvalStatus = "AWAITING_OPERATOR",
                    clearedBy = listOf(AgentRole.SCOUT, AgentRole.ANALYST, AgentRole.SKEPTIC, AgentRole.RISK),
                    conflictingNote = "Operator escalated from Desktop Triage Workbench.",
                )
            } else if (state.pendingTicket?.asset == symbol && targetStatus == CandidateStatus.REJECTED) {
                null
            } else {
                state.pendingTicket
            }

            val folder = when (targetStatus) {
                CandidateStatus.AWAITING_APPROVAL -> WorkspaceFolder.TICKETS
                CandidateStatus.CHALLENGED -> WorkspaceFolder.RESEARCH
                CandidateStatus.REJECTED -> WorkspaceFolder.REJECTED
                else -> WorkspaceFolder.AUDIT_LOG
            }

            val ledgerEntry = WorkspaceEntry(
                id = "TRG-${System.currentTimeMillis()}",
                folder = folder,
                filename = "triage_${symbol}_${targetStatus.name.lowercase()}.json",
                symbol = symbol,
                agent = nextStage,
                verdict = targetStatus.name,
                detail = updatedSummaryNote,
                timestampUtc = state.utcClockText,
            )

            val feedTag = when (targetStatus) {
                CandidateStatus.AWAITING_APPROVAL -> "ESCALATED"
                CandidateStatus.CHALLENGED -> "CHALLENGED"
                CandidateStatus.REJECTED -> "VETO"
                else -> "TRIAGE"
            }

            val awaitingCount = updatedCandidates.count { it.status == CandidateStatus.AWAITING_APPROVAL }
            val challengedCount = updatedCandidates.count { it.status == CandidateStatus.CHALLENGED }
            val rejectedCount = state.summary.rejected + if (targetStatus == CandidateStatus.REJECTED) 1 else 0

            state.copy(
                selectedCandidateSymbol = symbol,
                selectedAgent = nextStage,
                candidates = updatedCandidates,
                pendingTicket = nextTicket,
                summary = state.summary.copy(
                    awaitingApproval = awaitingCount,
                    challenged = challengedCount,
                    rejected = rejectedCount,
                    systemStatus = if (nextTicket != null) "AWAITING_APPROVAL" else "WATCHING",
                ),
                workspaceEntries = listOf(ledgerEntry) + state.workspaceEntries,
                feedItems = listOf(
                    FeedItem(
                        id = "F-${System.currentTimeMillis()}",
                        tag = feedTag,
                        message = "$symbol ${item.direction} -> ${targetStatus.name} via Desktop Triage",
                        status = targetStatus,
                        timestamp = state.utcClockText,
                    )
                ) + state.feedItems,
                actionBanner = "Desktop Triage: $symbol moved to ${targetStatus.name} (${folder.folderName}/).",
            )
        }
    }

    fun updateBridgeUrl(url: String) {
        _uiState.update { it.copy(bridgeUrl = url.trim()) }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(actionBanner = null) }
    }

    fun scanLocalLlms() {
        val current = _uiState.value
        if (current.llmEngine.isScanning) return

        _uiState.update {
            it.copy(
                llmEngine = it.llmEngine.copy(
                    isScanning = true,
                    lastScanLabel = "Scanning local ports...",
                ),
            )
        }

        viewModelScope.launch {
            if (current.isBridgeConnected) {
                val baseUrl = current.bridgeUrl.trimEnd('/')
                try {
                    val raw = withContext(Dispatchers.IO) {
                        val req = Request.Builder()
                            .url("$baseUrl/api/llm/scan")
                            .post("{}".toRequestBody("application/json".toMediaType()))
                            .build()
                        httpClient.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
                            resp.body?.string() ?: "{}"
                        }
                    }
                    val root = JSONObject(raw)
                    val llmCfg = root.optJSONObject("llm_config")
                    val models = parseDiscoveredModels(root.optJSONArray("models"))
                    _uiState.update { state ->
                        val updatedEngine = applyLlmConfigJson(state.llmEngine, llmCfg).copy(
                            discoveredLocalLlms = models,
                            isScanning = false,
                            lastScanLabel = "Host scan: ${models.size} model(s) found",
                        )
                        state.copy(
                            llmEngine = updatedEngine,
                            actionBanner = root.optString("result", "Local LLM scan finished."),
                        )
                    }
                    return@launch
                } catch (_: Exception) {
                    // Fall through to direct device/emulator-host port probe
                }
            }

            // Direct real HTTP probes across local / emulator-host LLM runtimes
            val discovered = withContext(Dispatchers.IO) {
                val hosts = listOf("10.0.2.2", "127.0.0.1")
                val specs = buildList {
                    for (host in hosts) {
                        add(Triple("ollama", "ollama", "http://$host:11434"))
                        add(Triple("lmstudio", "openai_compat", "http://$host:1234"))
                        add(Triple("llamacpp", "openai_compat", "http://$host:8080"))
                        add(Triple("vllm", "openai_compat", "http://$host:8000"))
                        add(Triple("jan", "openai_compat", "http://$host:1337"))
                        add(Triple("localai", "openai_compat", "http://$host:8081"))
                    }
                }
                specs.map { (provider, protocol, endpoint) ->
                    async { probeLocalEndpoint(provider, protocol, endpoint) }
                }.awaitAll().flatten()
                    .distinctBy { "${it.endpoint}|${it.model}" }
                    .sortedWith(compareBy<LocalLlmEndpoint> { !it.isHeretic }.thenBy { it.latencyMs })
            }

            val hereticHit = discovered.firstOrNull { it.isHeretic }
            _uiState.update { state ->
                val msg = if (discovered.isEmpty()) {
                    "0 local LLMs detected on Ollama/LM Studio/llama.cpp/vLLM ports."
                } else {
                    "Discovered ${discovered.size} local LLM(s)" +
                        if (hereticHit != null) " (Heretic detected: ${hereticHit.model})" else ""
                }
                state.copy(
                    llmEngine = state.llmEngine.copy(
                        discoveredLocalLlms = discovered,
                        hereticModel = hereticHit?.model ?: state.llmEngine.hereticModel,
                        isScanning = false,
                        lastScanLabel = msg,
                    ),
                    actionBanner = msg,
                )
            }
        }
    }

    private fun probeLocalEndpoint(
        provider: String,
        protocol: String,
        endpoint: String,
    ): List<LocalLlmEndpoint> {
        val url = if (protocol == "ollama") "$endpoint/api/tags" else "$endpoint/v1/models"
        val startNs = System.nanoTime()
        return try {
            val req = Request.Builder().url(url).get().build()
            probeClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val latencyMs = ((System.nanoTime() - startNs) / 1_000_000.0)
                val body = resp.body?.string().orEmpty()
                val json = JSONObject(body)
                val out = mutableListOf<LocalLlmEndpoint>()
                if (protocol == "ollama") {
                    val arr = json.optJSONArray("models") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val name = item.optString("name", "").trim()
                        if (name.isEmpty()) continue
                        val details = item.optJSONObject("details")
                        out.add(
                            LocalLlmEndpoint(
                                provider = provider,
                                protocol = protocol,
                                endpoint = endpoint,
                                model = name,
                                latencyMs = kotlin.math.round(latencyMs * 10.0) / 10.0,
                                isHeretic = isHereticName(name),
                                parameterSize = details?.optString("parameter_size", "") ?: "",
                            )
                        )
                    }
                } else {
                    val arr = json.optJSONArray("data") ?: json.optJSONArray("models") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i)
                        val name = (item?.optString("id") ?: item?.optString("name") ?: arr.optString(i)).trim()
                        if (name.isEmpty()) continue
                        out.add(
                            LocalLlmEndpoint(
                                provider = provider,
                                protocol = protocol,
                                endpoint = endpoint,
                                model = name,
                                latencyMs = kotlin.math.round(latencyMs * 10.0) / 10.0,
                                isHeretic = isHereticName(name),
                            )
                        )
                    }
                }
                out
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun isHereticName(name: String): Boolean {
        val lower = name.lowercase(Locale.US)
        return listOf("heretic", "abliterated", "uncensored", "lorablated", "obliteratus", "dolphin", "contrarian")
            .any { lower.contains(it) }
    }

    fun selectRoutingMode(mode: LlmRoutingMode) {
        _uiState.update { state ->
            val nextEngine = if (mode == LlmRoutingMode.GROQ) {
                state.llmEngine.copy(
                    routingMode = mode,
                    activeProvider = "groq",
                    activeModel = "GPT-OSS-20B",
                    activeEndpoint = "https://api.groq.com/openai/v1",
                )
            } else {
                state.llmEngine.copy(routingMode = mode)
            }
            state.copy(
                llmEngine = nextEngine,
                actionBanner = "LLM routing switched to ${mode.label}.",
            )
        }
        pushLlmSelectionToBridge(JSONObject().put("routing_mode", mode.apiValue))
    }

    fun selectHereticMode(mode: HereticMode) {
        _uiState.update { state ->
            state.copy(
                llmEngine = state.llmEngine.copy(hereticMode = mode),
                actionBanner = "Heretic LLM profile set to ${mode.label}.",
            )
        }
        pushLlmSelectionToBridge(JSONObject().put("heretic_mode", mode.apiValue))
    }

    fun selectLocalModel(endpoint: LocalLlmEndpoint) {
        val nextRouting = if (endpoint.isHeretic) LlmRoutingMode.HERETIC else LlmRoutingMode.LOCAL_FIRST
        _uiState.update { state ->
            state.copy(
                llmEngine = state.llmEngine.copy(
                    routingMode = nextRouting,
                    activeProvider = endpoint.provider,
                    activeModel = endpoint.model,
                    activeEndpoint = endpoint.endpoint,
                    hereticModel = if (endpoint.isHeretic) endpoint.model else state.llmEngine.hereticModel,
                ),
                actionBanner = "Active model set to ${endpoint.provider}:${endpoint.model}.",
            )
        }
        pushLlmSelectionToBridge(
            JSONObject()
                .put("routing_mode", nextRouting.apiValue)
                .put("provider", endpoint.provider)
                .put("endpoint", endpoint.endpoint)
                .put("model", endpoint.model),
        )
    }

    private fun pushLlmSelectionToBridge(payload: JSONObject) {
        val current = _uiState.value
        if (!current.isBridgeConnected) return
        val baseUrl = current.bridgeUrl.trimEnd('/')
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val req = Request.Builder()
                        .url("$baseUrl/api/llm/select")
                        .post(payload.toString().toRequestBody("application/json".toMediaType()))
                        .build()
                    httpClient.newCall(req).execute().close()
                }
            } catch (_: Exception) {
            }
        }
    }

    fun syncWithPythonBot() {
        val baseUrl = _uiState.value.bridgeUrl.trimEnd('/')
        if (baseUrl.isBlank()) return

        viewModelScope.launch {
            try {
                val jsonText = withContext(Dispatchers.IO) {
                    val request = Request.Builder().url("$baseUrl/api/desk").get().build()
                    httpClient.newCall(request).execute().use { resp ->
                        if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
                        resp.body?.string() ?: "{}"
                    }
                }
                applyBridgeJson(jsonText)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBridgeConnected = false,
                        bridgeStatusMessage = "Bridge offline (${e.message ?: "unreachable"}) • Showing Preview Mode",
                    )
                }
            }
        }
    }

    private fun applyBridgeJson(raw: String) {
        val root = JSONObject(raw)
        val summaryObj = root.optJSONObject("summary") ?: return

        val updatedSummary = _uiState.value.summary.copy(
            activeCandidates = summaryObj.optInt("active_candidates", 0),
            challenged = summaryObj.optInt("challenged", 0),
            rejected = summaryObj.optInt("rejected", 0),
            awaitingApproval = summaryObj.optInt("awaiting_approval", 0),
            openPositions = summaryObj.optInt("open_positions", 0),
            dailyPnlUsd = summaryObj.optDouble("daily_pnl", 0.0),
            remainingRiskUsd = summaryObj.optDouble("remaining_risk", 250.0),
            dailyLossLimitUsd = summaryObj.optDouble("daily_loss_limit_usd", 250.0),
            systemStatus = summaryObj.optString("system_status", "WATCHING"),
            deskLocked = summaryObj.optBoolean("desk_locked", false),
            lockReason = summaryObj.optString("lock_reason", ""),
        )

        val updatedEngine = applyLlmConfigJson(
            _uiState.value.llmEngine,
            summaryObj.optJSONObject("llm_config"),
        )

        val pendingObj = root.optJSONObject("pending_trade")
        val ticket = if (pendingObj != null) {
            val inner = pendingObj.optJSONObject("ticket") ?: pendingObj
            TradeTicket(
                id = "LIVE-${inner.optString("asset", "MT5")}",
                asset = inner.optString("asset", pendingObj.optString("symbol", "XAUUSD")),
                direction = inner.optString("direction", pendingObj.optString("action", "BUY")),
                positionSize = inner.optDouble("position_size", pendingObj.optDouble("lot_size", 0.01)),
                entry = inner.optDouble("entry", pendingObj.optDouble("entry", 0.0)),
                entryCondition = inner.optString("entry_condition", "Market execution"),
                stop = inner.optDouble("stop", pendingObj.optDouble("sl", 0.0)),
                takeProfit = inner.optDouble("take_profit", pendingObj.optDouble("tp", 0.0)),
                exitPlan = inner.optString("exit_plan", "Hard TP/SL"),
                maxLossUsd = inner.optDouble("max_loss", 25.0),
                confidenceScore = inner.optString("confidence_score", "88%"),
                riskRewardRatio = 2.0,
                rationale = inner.optString("rationale", "Cleared by 6-agent Chief-of-Staff pipeline."),
                approvalStatus = inner.optString("approval_status", "AWAITING_OPERATOR"),
                clearedBy = listOf(AgentRole.SCOUT, AgentRole.ANALYST, AgentRole.SKEPTIC, AgentRole.RISK),
                conflictingNote = "Monitor upcoming high-impact macro prints.",
            )
        } else {
            null
        }

        _uiState.update {
            it.copy(
                isBridgeConnected = true,
                bridgeStatusMessage = "Connected to Python MT5 & Mobile Sync Bridge",
                lastMobileSyncUtc = it.utcClockText,
                summary = updatedSummary,
                llmEngine = updatedEngine,
                pendingTicket = ticket,
                actionBanner = "Synced live state from Python Trading Desk (Mobile companion in sync).",
            )
        }
    }

    private fun applyLlmConfigJson(current: LlmEngineState, llmObj: JSONObject?): LlmEngineState {
        if (llmObj == null) return current
        val routing = LlmRoutingMode.entries.firstOrNull {
            it.apiValue == llmObj.optString("routing_mode", "auto")
        } ?: current.routingMode
        val heretic = HereticMode.entries.firstOrNull {
            it.apiValue == llmObj.optString("heretic_mode", "skeptic_only")
        } ?: current.hereticMode
        val models = parseDiscoveredModels(llmObj.optJSONArray("discovered_local_llms"))
        return current.copy(
            routingMode = routing,
            activeProvider = llmObj.optString("provider", current.activeProvider),
            activeModel = llmObj.optString("model", current.activeModel),
            activeEndpoint = llmObj.optString("endpoint", current.activeEndpoint),
            hereticMode = heretic,
            hereticModel = llmObj.optString("heretic_model", "").ifBlank { null },
            discoveredLocalLlms = if (models.isNotEmpty()) models else current.discoveredLocalLlms,
            lastScanLabel = llmObj.optString("last_llm_scan_utc", "").ifBlank { current.lastScanLabel },
        )
    }

    private fun parseDiscoveredModels(arr: JSONArray?): List<LocalLlmEndpoint> {
        if (arr == null) return emptyList()
        val out = mutableListOf<LocalLlmEndpoint>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            out.add(
                LocalLlmEndpoint(
                    provider = obj.optString("provider", "local"),
                    protocol = obj.optString("protocol", "openai_compat"),
                    endpoint = obj.optString("endpoint", ""),
                    model = obj.optString("model", ""),
                    latencyMs = obj.optDouble("latency_ms", 0.0),
                    isHeretic = obj.optBoolean("is_heretic", false),
                    parameterSize = obj.optString("parameter_size", ""),
                )
            )
        }
        return out
    }

    fun approvePendingTicket() {
        val current = _uiState.value
        val ticket = current.pendingTicket ?: return
        if (current.summary.deskLocked) {
            _uiState.update {
                it.copy(actionBanner = "Execution blocked: Desk is LOCKED by RISK.")
            }
            return
        }

        if (current.isBridgeConnected) {
            viewModelScope.launch {
                val message = postBridgeCommand("/api/approve")
                _uiState.update { it.copy(actionBanner = message) }
                syncWithPythonBot()
            }
            return
        }

        val auditItem = WorkspaceEntry(
            id = "AUD-${System.currentTimeMillis()}",
            folder = WorkspaceFolder.AUDIT_LOG,
            filename = "audit_operator_approved_${ticket.asset}.json",
            symbol = ticket.asset,
            agent = AgentRole.EXECUTOR,
            verdict = "FILLED",
            detail = "Operator approved ${ticket.direction} ${ticket.positionSize} lot @ ${ticket.entry}",
            timestampUtc = current.utcClockText,
        )
        val posItem = auditItem.copy(
            id = "POS-${System.currentTimeMillis()}",
            folder = WorkspaceFolder.POSITIONS,
            filename = "pos_${ticket.asset}.json",
            agent = AgentRole.LOGGER,
            verdict = "OPEN",
        )

        _uiState.update { state ->
            state.copy(
                pendingTicket = null,
                selectedAgent = AgentRole.LOGGER,
                summary = state.summary.copy(
                    awaitingApproval = 0,
                    openPositions = state.summary.openPositions + 1,
                    systemStatus = "POSITION_OPEN",
                    activeCycleCount = "6 / 6",
                ),
                workspaceEntries = listOf(posItem, auditItem) + state.workspaceEntries,
                feedItems = listOf(
                    FeedItem(
                        id = "F-${System.currentTimeMillis()}",
                        tag = "EXECUTED",
                        message = "${ticket.asset} ${ticket.direction} ${ticket.positionSize}L APPROVED & LOGGED",
                        status = CandidateStatus.EXECUTED,
                        timestamp = state.utcClockText,
                    )
                ) + state.feedItems,
                actionBanner = "Operator approved ticket for ${ticket.asset}. Routed through EXECUTOR -> LOGGER.",
            )
        }
    }

    fun rejectPendingTicket() {
        val current = _uiState.value
        val ticket = current.pendingTicket ?: return

        if (current.isBridgeConnected) {
            viewModelScope.launch {
                val message = postBridgeCommand("/api/reject")
                _uiState.update { it.copy(actionBanner = message) }
                syncWithPythonBot()
            }
            return
        }

        val rejItem = WorkspaceEntry(
            id = "REJ-${System.currentTimeMillis()}",
            folder = WorkspaceFolder.REJECTED,
            filename = "rejected_operator_${ticket.asset}.json",
            symbol = ticket.asset,
            agent = AgentRole.LOGGER,
            verdict = "CANCELLED",
            detail = "Operator rejected ${ticket.direction} setup; archived immutably.",
            timestampUtc = current.utcClockText,
        )

        _uiState.update { state ->
            state.copy(
                pendingTicket = null,
                summary = state.summary.copy(
                    awaitingApproval = 0,
                    rejected = state.summary.rejected + 1,
                    systemStatus = "WATCHING",
                ),
                workspaceEntries = listOf(rejItem) + state.workspaceEntries,
                actionBanner = "Trade Cancelled and archived to REJECTED/.",
            )
        }
    }

    fun toggleDeskLock() {
        val current = _uiState.value
        val nextLocked = !current.summary.deskLocked

        if (current.isBridgeConnected && !nextLocked) {
            viewModelScope.launch {
                val msg = postBridgeCommand("/api/unlock")
                _uiState.update { it.copy(actionBanner = msg) }
                syncWithPythonBot()
            }
            return
        }

        _uiState.update { state ->
            state.copy(
                summary = state.summary.copy(
                    deskLocked = nextLocked,
                    lockReason = if (nextLocked) "Operator/RISK emergency desk lock active" else "",
                    systemStatus = if (nextLocked) "LOCKED" else "WATCHING",
                ),
                actionBanner = if (nextLocked) {
                    "RISK DESK LOCKED: All execution halted until operator unlock."
                } else {
                    "Desk unlocked by operator. 6-Agent watch resumed."
                },
            )
        }
    }

    private suspend fun postBridgeCommand(path: String): String {
        val baseUrl = _uiState.value.bridgeUrl.trimEnd('/')
        return try {
            withContext(Dispatchers.IO) {
                val req = Request.Builder()
                    .url("$baseUrl$path")
                    .post("{}".toRequestBody("application/json".toMediaType()))
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string() ?: "{}"
                    JSONObject(raw).optString("result", "Command sent")
                }
            }
        } catch (e: Exception) {
            "Bridge command failed: ${e.message}"
        }
    }

    private fun createInitialPreviewState(): TradingDeskUiState {
        val sampleTicket = TradeTicket(
            id = "TKT-2026-041",
            asset = "XAUUSD",
            direction = "BUY",
            positionSize = 0.02,
            entry = 2405.50,
            entryCondition = "15m close holds above 2403.80 VWAP/SMA20",
            stop = 2398.00,
            takeProfit = 2421.00,
            exitPlan = "Full TP at 2421.00 or invalidate on H1 break < 2398.00",
            maxLossUsd = 15.00,
            confidenceScore = "92%",
            riskRewardRatio = 2.07,
            rationale = "1H & 15m bullish alignment with 1.4x tick-volume expansion after pullback; no USD high-impact print within 90m.",
            approvalStatus = "AWAITING_OPERATOR",
            clearedBy = listOf(AgentRole.SCOUT, AgentRole.ANALYST, AgentRole.SKEPTIC, AgentRole.RISK),
            conflictingNote = "DXY approaching minor intraday resistance near 104.35.",
        )

        val feeds = listOf(
            FeedItem("1", "CLEARED", "XAUUSD BUY • 92% • R:R 2.07x • AWAITING YES/NO", CandidateStatus.AWAITING_APPROVAL, "20:10:12"),
            FeedItem("2", "CHALLENGED", "EURUSD SELL • HERETIC SKEPTIC flagged spread spike (24 pts)", CandidateStatus.CHALLENGED, "20:08:40"),
            FeedItem("3", "VETO", "USDJPY BUY • RISK rejected (correlated USD cap)", CandidateStatus.REJECTED, "20:05:19"),
            FeedItem("4", "SCOUT", "GBPUSD • 15m volume +38% above 20-bar mean", CandidateStatus.INBOX, "20:02:05"),
        )

        val traces = listOf(
            TraceSpan(AgentRole.SCOUT, "M15/H1 Scan & Volume Filter", 0.02f, 0.14f, 24, "SURFACED"),
            TraceSpan(AgentRole.ANALYST, "Agnostic LLM Multi-TF Thesis", 0.17f, 0.34f, 112, "THESIS_READY"),
            TraceSpan(AgentRole.SKEPTIC, "9-Point + Heretic Contrarian Audit", 0.52f, 0.18f, 31, "CLEARED"),
            TraceSpan(AgentRole.RISK, "Sizing & Daily Exposure Gate", 0.71f, 0.12f, 11, "CLEARED"),
            TraceSpan(AgentRole.EXECUTOR, "8-Field Ticket Verification", 0.84f, 0.09f, 4, "AWAITING_OP"),
            TraceSpan(AgentRole.LOGGER, "Append-Only JSONL Commit", 0.94f, 0.05f, 2, "LOGGED"),
        )

        val candidates = listOf(
            CandidatePipelineItem("XAUUSD", "BUY", AgentRole.EXECUTOR, CandidateStatus.AWAITING_APPROVAL, 92, 14, "2.07x", "All 4 upstream agents cleared • Awaiting operator YES", "20:10"),
            CandidatePipelineItem("EURUSD", "SELL", AgentRole.SKEPTIC, CandidateStatus.CHALLENGED, 68, 24, "1.65x", "Challenged: spread elevation + Heretic trap watch", "20:08"),
            CandidatePipelineItem("GBPUSD", "BUY", AgentRole.ANALYST, CandidateStatus.INBOX, 74, 16, "1.80x", "Investigating 15m breakout above 1.2740", "20:05"),
            CandidatePipelineItem("USDJPY", "BUY", AgentRole.RISK, CandidateStatus.REJECTED, 61, 18, "1.22x", "Rejected: R:R 1.22 below 1.30 desk minimum", "19:55"),
            CandidatePipelineItem("NAS100", "SELL", AgentRole.SKEPTIC, CandidateStatus.REJECTED, 54, 42, "1.10x", "Rejected: Stale liquidity + wide spread > 35% ATR", "19:40"),
        )

        val xauCandles = listOf(
            CandlePoint(2392f, 2395f, 2390f, 2394f, 2393.0f),
            CandlePoint(2394f, 2397f, 2393f, 2396f, 2394.2f),
            CandlePoint(2396f, 2398f, 2394f, 2395f, 2394.8f),
            CandlePoint(2395f, 2399f, 2394f, 2398.5f, 2395.9f),
            CandlePoint(2398.5f, 2401f, 2397f, 2400f, 2397.1f),
            CandlePoint(2400f, 2402f, 2398.5f, 2399.5f, 2398.0f),
            CandlePoint(2399.5f, 2403f, 2399f, 2402.5f, 2399.4f),
            CandlePoint(2402.5f, 2404.8f, 2401.2f, 2404.0f, 2400.9f),
            CandlePoint(2404.0f, 2406.5f, 2402.8f, 2405.5f, 2402.4f),
            CandlePoint(2405.5f, 2407.2f, 2404.1f, 2406.3f, 2403.7f),
        )
        val eurCandles = listOf(
            CandlePoint(1.0882f, 1.0890f, 1.0875f, 1.0878f, 1.0881f),
            CandlePoint(1.0878f, 1.0884f, 1.0869f, 1.0871f, 1.0877f),
            CandlePoint(1.0871f, 1.0875f, 1.0860f, 1.0863f, 1.0872f),
            CandlePoint(1.0863f, 1.0872f, 1.0858f, 1.0869f, 1.0870f),
            CandlePoint(1.0869f, 1.0871f, 1.0852f, 1.0855f, 1.0865f),
            CandlePoint(1.0855f, 1.0860f, 1.0846f, 1.0849f, 1.0859f),
            CandlePoint(1.0849f, 1.0854f, 1.0840f, 1.0844f, 1.0853f),
            CandlePoint(1.0844f, 1.0851f, 1.0837f, 1.0840f, 1.0848f),
        )
        val gbpCandles = listOf(
            CandlePoint(1.2712f, 1.2725f, 1.2708f, 1.2720f, 1.2714f),
            CandlePoint(1.2720f, 1.2731f, 1.2716f, 1.2728f, 1.2719f),
            CandlePoint(1.2728f, 1.2735f, 1.2722f, 1.2725f, 1.2722f),
            CandlePoint(1.2725f, 1.2742f, 1.2724f, 1.2738f, 1.2728f),
            CandlePoint(1.2738f, 1.2748f, 1.2733f, 1.2745f, 1.2734f),
            CandlePoint(1.2745f, 1.2755f, 1.2739f, 1.2751f, 1.2740f),
            CandlePoint(1.2751f, 1.2759f, 1.2746f, 1.2754f, 1.2745f),
            CandlePoint(1.2754f, 1.2764f, 1.2749f, 1.2761f, 1.2751f),
        )
        val jpyCandles = listOf(
            CandlePoint(154.20f, 154.45f, 154.05f, 154.35f, 154.22f),
            CandlePoint(154.35f, 154.52f, 154.18f, 154.28f, 154.26f),
            CandlePoint(154.28f, 154.40f, 154.02f, 154.10f, 154.20f),
            CandlePoint(154.10f, 154.22f, 153.88f, 153.95f, 154.11f),
            CandlePoint(153.95f, 154.12f, 153.82f, 154.06f, 154.07f),
            CandlePoint(154.06f, 154.18f, 153.92f, 153.98f, 154.04f),
            CandlePoint(153.98f, 154.15f, 153.85f, 153.90f, 1.5399f * 100f),
            CandlePoint(153.90f, 154.04f, 153.78f, 153.84f, 153.94f),
        )
        val candlesMap = mapOf(
            "XAUUSD" to xauCandles,
            "EURUSD" to eurCandles,
            "GBPUSD" to gbpCandles,
            "USDJPY" to jpyCandles,
        )

        val workspace = listOf(
            WorkspaceEntry("w1", WorkspaceFolder.TICKETS, "20261210T201012Z_XAUUSD.json", "XAUUSD", AgentRole.RISK, "AWAITING_OPERATOR", "0.02 lot BUY @ 2405.50 | SL 2398.00 | TP 2421.00 | Max Loss $15", "20:10:12 UTC"),
            WorkspaceEntry("w2", WorkspaceFolder.AUDIT_LOG, "audit_2026-12-10.jsonl", "XAUUSD", AgentRole.SKEPTIC, "CLEARED", "9/9 checks + Heretic contrarian audit passed (spread 14 pts)", "20:10:09 UTC"),
            WorkspaceEntry("w3", WorkspaceFolder.RESEARCH, "20261210T200955Z_XAUUSD.json", "XAUUSD", AgentRole.ANALYST, "THESIS_READY", "Agnostic LLM: H1+M15 bullish pullback thesis; invalidation < 2398.00", "20:09:55 UTC"),
            WorkspaceEntry("w4", WorkspaceFolder.INBOX, "20261210T200920Z_XAUUSD.json", "XAUUSD", AgentRole.SCOUT, "SURFACED", "15m volume +42% & ATR expansion near London/NY overlap", "20:09:20 UTC"),
            WorkspaceEntry("w5", WorkspaceFolder.REJECTED, "20261210T195501Z_USDJPY.json", "USDJPY", AgentRole.RISK, "REJECTED", "R:R 1.22 below 1.30 floor; archived immutably", "19:55:01 UTC"),
            WorkspaceEntry("w6", WorkspaceFolder.POSITIONS, "20261210T173000Z_EURUSD.json", "EURUSD", AgentRole.EXECUTOR, "FILLED", "BUY 0.02 lot @ 1.08420 | Deal #8492014 | Open P&L +$48.20", "17:30:00 UTC"),
            WorkspaceEntry("w7", WorkspaceFolder.DAILY_REPORTS, "20261210T180000Z_SUMMARY.json", "DESK", AgentRole.LOGGER, "SNAPSHOT", "2 open positions | 7 rejected | 3 challenged | Daily P&L +$142.80", "18:00:00 UTC"),
        )

        return TradingDeskUiState(
            summary = DeskSummary(),
            llmEngine = LlmEngineState(),
            pendingTicket = sampleTicket,
            feedItems = feeds,
            traceSpans = traces,
            candidates = candidates,
            candles = xauCandles,
            candlesBySymbol = candlesMap,
            workspaceEntries = workspace,
            selectedWorkspaceEntryId = "w2",
        )
    }
}
