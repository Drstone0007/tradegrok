package com.example

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.DeskTab
import com.example.ui.components.DeskTopHeader
import com.example.ui.screens.AgentsAndRiskScreen
import com.example.ui.screens.DesktopTerminalScreen
import com.example.ui.screens.PipelineAnalyticsScreen
import com.example.ui.screens.RotundaKernelBootScreen
import com.example.ui.screens.WorkspaceExplorerScreen
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalCard
import com.example.ui.theme.TerminalElevated
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TradingDeskTheme
import com.example.viewmodel.TradingDeskViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TradingDeskTheme {
                TradingDeskApp()
            }
        }
    }
}

private fun DeskTab.icon(): ImageVector = when (this) {
    DeskTab.TERMINAL -> Icons.Rounded.Dashboard
    DeskTab.PIPELINE -> Icons.Rounded.Analytics
    DeskTab.WORKSPACE -> Icons.Rounded.FolderCopy
    DeskTab.AGENTS -> Icons.Rounded.Hub
    DeskTab.ROTUNDA -> Icons.Rounded.ViewInAr
}

@Composable
fun TradingDeskApp(
    viewModel: TradingDeskViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val view = LocalView.current

    LaunchedEffect(state.isFullScreen, view) {
        val activity = view.context as? Activity ?: return@LaunchedEffect
        val window = activity.window ?: return@LaunchedEffect
        runCatching {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (state.isFullScreen) {
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    when (event.key) {
                        Key.One -> {
                            viewModel.selectTab(DeskTab.TERMINAL); true
                        }
                        Key.Two -> {
                            viewModel.selectTab(DeskTab.PIPELINE); true
                        }
                        Key.Three -> {
                            viewModel.selectTab(DeskTab.WORKSPACE); true
                        }
                        Key.Four -> {
                            viewModel.selectTab(DeskTab.AGENTS); true
                        }
                        Key.Five -> {
                            viewModel.selectTab(DeskTab.ROTUNDA); true
                        }
                        Key.F11 -> {
                            viewModel.toggleFullScreen(); true
                        }
                        else -> false
                    }
                } else {
                    false
                }
            },
    ) {
        val allowExpandedSidebar = maxWidth >= 840.dp
        val sidebarExpanded = allowExpandedSidebar && state.isSidebarExpanded

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBg,
            contentWindowInsets = if (state.isFullScreen) WindowInsets(0, 0, 0, 0) else WindowInsets.safeDrawing,
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                DesktopSidebarRail(
                    selectedTab = state.selectedTab,
                    expanded = sidebarExpanded,
                    canExpand = allowExpandedSidebar,
                    isBridgeConnected = state.isBridgeConnected,
                    onSelectTab = viewModel::selectTab,
                    onToggleExpand = viewModel::toggleSidebar,
                )

                Column(modifier = Modifier.fillMaxSize()) {
                    AnimatedVisibility(visible = state.selectedTab != DeskTab.ROTUNDA) {
                        DeskTopHeader(
                            summary = state.summary,
                            llmEngine = state.llmEngine,
                            utcClock = state.utcClockText,
                            isBridgeConnected = state.isBridgeConnected,
                            lastMobileSyncUtc = state.lastMobileSyncUtc,
                            isFullScreen = state.isFullScreen,
                            feedItems = state.feedItems,
                            onSyncBridge = viewModel::syncWithPythonBot,
                            onScanLlms = viewModel::scanLocalLlms,
                            onToggleDeskLock = viewModel::toggleDeskLock,
                            onToggleFullScreen = viewModel::toggleFullScreen,
                        )
                    }

                    AnimatedVisibility(visible = state.actionBanner != null) {
                        state.actionBanner?.let { banner ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 4.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(TerminalElevated)
                                    .border(1.dp, NeonCyan.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable { viewModel.dismissBanner() }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = banner,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextPrimary,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "DISMISS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NeonCyan,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }

                    AnimatedContent(
                        targetState = state.selectedTab,
                        modifier = Modifier.weight(1f),
                        transitionSpec = {
                            fadeIn(animationSpec = tween(220))
                                .togetherWith(fadeOut(animationSpec = tween(160)))
                        },
                        label = "desktop_workstation_transition",
                    ) { tab ->
                        when (tab) {
                            DeskTab.TERMINAL -> DesktopTerminalScreen(
                                state = state,
                                onSelectAgent = viewModel::selectAgent,
                                onSelectCandidate = viewModel::selectCandidate,
                                onSelectFilter = viewModel::selectPipelineFilter,
                                onTriageCandidate = viewModel::triageCandidate,
                                onSelectChartSymbol = viewModel::selectChartSymbol,
                                onApproveTicket = viewModel::approvePendingTicket,
                                onRejectTicket = viewModel::rejectPendingTicket,
                            )

                            DeskTab.PIPELINE -> PipelineAnalyticsScreen(
                                state = state,
                                onSelectFilter = viewModel::selectPipelineFilter,
                                onSelectCandidate = viewModel::selectCandidate,
                                onTriageCandidate = viewModel::triageCandidate,
                                onSelectChartSymbol = viewModel::selectChartSymbol,
                            )

                            DeskTab.WORKSPACE -> WorkspaceExplorerScreen(
                                state = state,
                                onSelectFolder = viewModel::selectFolder,
                                onSelectEntry = viewModel::selectWorkspaceEntry,
                            )

                            DeskTab.AGENTS -> AgentsAndRiskScreen(
                                state = state,
                                onBridgeUrlChange = viewModel::updateBridgeUrl,
                                onSyncBridge = viewModel::syncWithPythonBot,
                                onToggleDeskLock = viewModel::toggleDeskLock,
                                onScanLocalLlms = viewModel::scanLocalLlms,
                                onSelectRoutingMode = viewModel::selectRoutingMode,
                                onSelectHereticMode = viewModel::selectHereticMode,
                                onSelectLocalModel = viewModel::selectLocalModel,
                            )

                            DeskTab.ROTUNDA -> RotundaKernelBootScreen(
                                onStepInside = viewModel::stepInsideFromRotunda,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopSidebarRail(
    selectedTab: DeskTab,
    expanded: Boolean,
    canExpand: Boolean,
    isBridgeConnected: Boolean,
    onSelectTab: (DeskTab) -> Unit,
    onToggleExpand: () -> Unit,
) {
    val railWidth = if (expanded) 190.dp else 66.dp

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .width(railWidth)
            .animateContentSize()
            .background(TerminalSurface)
            .border(width = 1.dp, color = TerminalBorder.copy(alpha = 0.7f))
            .windowInsetsPadding(WindowInsets(0, 0, 0, 0))
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // Brand Pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(TerminalCard)
                    .border(1.dp, NeonCyan.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                    .padding(horizontal = if (expanded) 10.dp else 6.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (expanded) Arrangement.Start else Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (isBridgeConnected) EmeraldMint else NeonCyan),
                )
                if (expanded) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "MT5 DESKTOP",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "WORKSTATION",
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonCyan,
                            fontSize = 9.sp,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            DeskTab.entries.forEach { tab ->
                val selected = tab == selectedTab
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selected) NeonCyan.copy(alpha = 0.16f) else TerminalSurface)
                        .border(
                            1.dp,
                            if (selected) NeonCyan.copy(alpha = 0.65f) else TerminalSurface,
                            RoundedCornerShape(9.dp),
                        )
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable { onSelectTab(tab) }
                        .testTag("nav_rail_${tab.name.lowercase()}")
                        .padding(horizontal = if (expanded) 10.dp else 0.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (expanded) Arrangement.SpaceBetween else Arrangement.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = tab.icon(),
                            contentDescription = tab.label,
                            tint = if (selected) NeonCyan else TextMuted,
                            modifier = Modifier.size(20.dp),
                        )
                        if (expanded) {
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) NeonCyan else TextSecondary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (expanded) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(TerminalElevated)
                                .border(1.dp, TerminalBorder, RoundedCornerShape(4.dp))
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        ) {
                            Text(
                                text = tab.shortcut,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted,
                                fontSize = 9.sp,
                            )
                        }
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (expanded) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(TerminalCard)
                        .border(1.dp, TerminalBorder, RoundedCornerShape(8.dp))
                        .padding(8.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "MODE: WIDESCREEN",
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonCyan,
                            fontSize = 9.sp,
                        )
                        Text(
                            text = "Keys 1-5 switch • F11 Full",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                            fontSize = 9.sp,
                        )
                    }
                }
            }

            if (canExpand) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(TerminalElevated)
                        .border(1.dp, TerminalBorder, RoundedCornerShape(8.dp))
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable { onToggleExpand() }
                        .testTag("sidebar_collapse_button")
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (expanded) Arrangement.SpaceBetween else Arrangement.Center,
                ) {
                    if (expanded) {
                        Text(
                            text = "COLLAPSE",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
                    }
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ChevronLeft else Icons.Rounded.ChevronRight,
                        contentDescription = if (expanded) "Collapse sidebar" else "Expand sidebar",
                        tint = NeonCyan,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
