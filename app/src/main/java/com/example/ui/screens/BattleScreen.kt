package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.game.ActionStage
import com.example.game.ActionSubMode
import com.example.game.AppUiState
import com.example.game.GameState
import com.example.game.HexCoord
import com.example.game.HexMath
import com.example.game.PendingBattleAction
import com.example.game.RulesEngine
import com.example.game.ScenarioType
import com.example.game.TerrainType
import com.example.game.TurnPhase
import com.example.platform.BackHandler
import com.example.platform.stringResource
import com.example.ui.components.ArmisticeConfirmDialog
import com.example.ui.components.BoardCameraState
import com.example.ui.components.CombatLogDialog
import com.example.ui.components.DiceRollBanner
import com.example.ui.components.DieFaceIcon
import com.example.ui.components.FieldManualDialog
import com.example.ui.components.HexBoardCanvas
import com.example.ui.components.PassDeviceOverlay
import com.example.ui.components.QuitBattleConfirmDialog
import com.example.ui.components.SaveGameDialog
import com.example.ui.components.VictorySummaryDialog
import com.example.ui.theme.BrassBright
import com.example.ui.theme.BrassContainer
import com.example.ui.theme.BrassGold
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.FlareAmber
import com.example.ui.theme.InfoCyan
import com.example.ui.theme.InfoCyanContainer
import com.example.ui.theme.OliveContainer
import com.example.ui.theme.OliveDrab
import com.example.ui.theme.ParchmentLight
import com.example.ui.theme.ParchmentMid
import com.example.ui.theme.ParchmentMuted
import com.example.ui.theme.SepiaInk
import com.example.ui.theme.SlateNight
import com.example.ui.theme.WalnutBorder
import com.example.ui.theme.WalnutDeep
import com.example.ui.theme.WalnutElevated
import com.example.ui.theme.WalnutSurface

@Composable
fun BattleScreen(
    uiState: AppUiState,
    isPlaytestMode: Boolean = false,
    onBack: () -> Unit,
    onHexTapped: (HexCoord) -> Unit,
    onHexInspected: (HexCoord) -> Unit,
    onDismissInspector: () -> Unit,
    onConfirmPendingAction: () -> Unit,
    onCancelPendingAction: () -> Unit,
    onSelectSubMode: (ActionSubMode) -> Unit,
    onSelectStagedUnit: (String) -> Unit,
    onCycleNextUnit: () -> Unit,
    onFireArtillery: () -> Unit,
    onClearArtillery: () -> Unit,
    onEndTurn: () -> Unit,
    onOpenManual: () -> Unit,
    onCloseManual: () -> Unit,
    onOpenLog: () -> Unit,
    onCloseLog: () -> Unit,
    onOpenArmistice: () -> Unit,
    onCloseArmistice: () -> Unit,
    onToggleTruce: () -> Unit,
    onSignArmistice: () -> Unit,
    onDismissDiceReport: () -> Unit,
    onDismissPassOverlay: () -> Unit,
    onOpenSaveGame: () -> Unit,
    onCloseSaveGame: () -> Unit,
    onSaveGame: (title: String, overwriteExisting: Boolean) -> Unit,
    onDismissStatusBanner: () -> Unit,
    onNewOperation: () -> Unit,
    onReturnToCampaign: () -> Unit = {},
    onOpenQuitDialog: () -> Unit = {},
    onCloseQuitDialog: () -> Unit = {},
    onQuitBattle: () -> Unit = onBack
) {
    val game = uiState.game ?: return
    BackHandler {
        if (game.isGameOver) onBack() else onOpenQuitDialog()
    }

    val camera = remember { BoardCameraState() }
    val scores = remember(game.units, game.tiles, game.teamPools) {
        RulesEngine.calculateScores(game)
    }
    val availableExcavationHexes = remember(
        game.tiles,
        game.units,
        game.phase,
        game.activeOrderSlot,
        game.remainingExcavations
    ) {
        if (game.phase == TurnPhase.OCCUPATION) {
            RulesEngine.validExcavationHexes(game, game.activePlayer).size
        } else {
            0
        }
    }

    Scaffold(
        containerColor = WalnutDeep,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            BattleTopBar(
                game = game,
                scores = scores,
                onBack = onBack,
                onOpenSaveGame = onOpenSaveGame,
                onOpenQuit = onOpenQuitDialog,
                onOpenManual = onOpenManual,
                onOpenLog = onOpenLog,
                onOpenArmistice = onOpenArmistice
            )
        },
        bottomBar = {
            BattleCommandDock(
                game = game,
                isAiThinking = uiState.isAiThinking,
                selectedStagedUnitId = uiState.selectedStagedUnitId,
                pendingAction = uiState.pendingAction,
                availableExcavationHexes = availableExcavationHexes,
                onConfirmPendingAction = onConfirmPendingAction,
                onCancelPendingAction = onCancelPendingAction,
                onSelectSubMode = onSelectSubMode,
                onSelectStagedUnit = onSelectStagedUnit,
                onCycleNextUnit = onCycleNextUnit,
                onFireArtillery = onFireArtillery,
                onClearArtillery = onClearArtillery,
                onEndTurn = onEndTurn
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Interactive 271-hex wooden board
            HexBoardCanvas(
                tiles = game.tiles,
                gameState = game,
                camera = camera,
                onHexTapped = onHexTapped,
                inspectedHex = uiState.inspectedHex,
                pendingAction = uiState.pendingAction,
                onHexInspected = onHexInspected,
                modifier = Modifier.fillMaxSize()
            )

            // Top floating tactical status & dice roll banner
            Column(
                modifier = Modifier
                    // On wide windows, stay in the corner so the far staging edge is not covered.
                    .align(Alignment.TopStart)
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ActiveTurnStrip(
                    game = game,
                    isAiThinking = uiState.isAiThinking,
                    availableExcavationHexes = availableExcavationHexes
                )

                AnimatedVisibility(visible = game.lastDiceRoll != null) {
                    game.lastDiceRoll?.let { report ->
                        DiceRollBanner(
                            report = report,
                            onDismiss = onDismissDiceReport
                        )
                    }
                }

                AnimatedVisibility(visible = uiState.statusBannerMessage != null) {
                    uiState.statusBannerMessage?.let { msg ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = BrassContainer.copy(alpha = 0.96f),
                            border = BorderStroke(1.dp, BrassBright),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onDismissStatusBanner() }
                                .testTag("battle_status_banner")
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.labelMedium,
                                color = ParchmentLight,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            // Right-side map camera controls (Zoom In / Out / Fit)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 10.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MapCameraButton(
                    icon = Icons.Default.Add,
                    contentDescription = stringResource(R.string.zoom_in_desc),
                    tag = "zoom_in_button",
                    onClick = { camera.zoomIn() }
                )
                MapCameraButton(
                    icon = Icons.Default.Remove,
                    contentDescription = stringResource(R.string.zoom_out_desc),
                    tag = "zoom_out_button",
                    onClick = { camera.zoomOut() }
                )
                MapCameraButton(
                    icon = Icons.Default.CenterFocusStrong,
                    contentDescription = stringResource(R.string.fit_board_desc),
                    tag = "fit_board_button",
                    onClick = { camera.reset() }
                )
            }

            // Bottom-left floating Hex / Unit Tactical Inspector Card
            val inspectorCoord = uiState.inspectedHex ?: if (uiState.pendingAction == null) game.selectedHex else null
            inspectorCoord?.let { selHex ->
                val tile = game.tiles[selHex]
                val unit = game.unitAt(selHex)
                if (tile != null) {
                    HexInspectorPill(
                        game = game,
                        coord = selHex,
                        tile = tile,
                        unit = unit,
                        isInfoTouch = uiState.inspectedHex != null || game.subMode == ActionSubMode.INSPECT,
                        onDismiss = onDismissInspector,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 10.dp, bottom = 10.dp, end = 66.dp)
                    )
                }
            }

            // Pass-and-Play privacy handoff overlay
            if (uiState.showPassDeviceOverlay) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    PassDeviceOverlay(
                        playerName = uiState.passDevicePlayerName,
                        playerColor = game.activePlayer.color,
                        phaseLabel = "${game.phase.title} · Day ${game.day} ${game.currentCycleSlot.fullLabel}",
                        onReady = onDismissPassOverlay
                    )
                }
            }
        }
    }

    if (uiState.showFieldManual) {
        FieldManualDialog(onDismiss = onCloseManual)
    }
    if (uiState.showCombatLog) {
        CombatLogDialog(entries = game.combatLog, onDismiss = onCloseLog)
    }
    if (uiState.showArmisticeDialog) {
        ArmisticeConfirmDialog(
            state = game,
            onDismiss = onCloseArmistice,
            onToggleTruce = onToggleTruce,
            onSignArmistice = onSignArmistice
        )
    }
    if (uiState.showSaveGameDialog) {
        SaveGameDialog(
            initialTitle = uiState.activeSaveTitle,
            hasExistingSlot = uiState.activeSaveId != null,
            isSaving = uiState.isSavingOrLoading,
            isPlaytestMode = isPlaytestMode,
            onDismiss = onCloseSaveGame,
            onSave = onSaveGame
        )
    }
    if (uiState.showQuitDialog) {
        QuitBattleConfirmDialog(
            isPlaytestMode = isPlaytestMode,
            onSaveFirst = {
                onCloseQuitDialog()
                onOpenSaveGame()
            },
            onConfirmQuit = onQuitBattle,
            onDismiss = onCloseQuitDialog
        )
    }
    if (game.isGameOver) {
        VictorySummaryDialog(
            state = game,
            isCampaignBattle = uiState.isCampaignBattle,
            onReturnToCampaign = onReturnToCampaign,
            onNewOperation = onNewOperation,
            onReturnTitle = onBack
        )
    }
}

@Composable
private fun BattleTopBar(
    game: GameState,
    scores: List<com.example.game.ScoreBreakdown>,
    onBack: () -> Unit,
    onOpenSaveGame: () -> Unit,
    onOpenQuit: () -> Unit,
    onOpenManual: () -> Unit,
    onOpenLog: () -> Unit,
    onOpenArmistice: () -> Unit
) {
    Surface(
        color = WalnutSurface,
        border = BorderStroke(1.dp, WalnutBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 6.dp, vertical = 4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("battle_back_button")) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back_desc),
                        tint = ParchmentLight
                    )
                }

                // Day & 4-hour Cycle Clock
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (game.isDarkness) Icons.Default.NightsStay else Icons.Default.WbSunny,
                            contentDescription = null,
                            tint = if (game.isDarkness) FlareAmber else BrassBright,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "DAY ${game.day}/3 · ${game.currentCycleSlot.fullLabel.uppercase()}",
                            style = MaterialTheme.typography.titleMedium,
                            color = ParchmentLight,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val s0 = scores.getOrNull(0)
                        val s1 = scores.getOrNull(1)
                        val c0 = game.players.firstOrNull { it.teamId == 0 }?.color ?: BrassGold
                        val c1 = game.players.firstOrNull { it.teamId == 1 }?.color ?: ParchmentMid
                        if (s0 != null && s1 != null) {
                            Text(
                                text = "A: ${s0.totalVp} VP",
                                style = MaterialTheme.typography.labelSmall,
                                color = c0,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "B: ${s1.totalVp} VP",
                                style = MaterialTheme.typography.labelSmall,
                                color = c1,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "CYC ${game.cycleIndex + 1}/18",
                            style = MaterialTheme.typography.labelSmall,
                            color = ParchmentMuted
                        )
                    }
                }

                IconButton(onClick = onOpenLog, modifier = Modifier.testTag("open_log_button")) {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = stringResource(R.string.combat_log_desc),
                        tint = ParchmentMid
                    )
                }
                IconButton(onClick = onOpenArmistice, modifier = Modifier.testTag("open_armistice_button")) {
                    Icon(
                        imageVector = Icons.Default.Flag,
                        contentDescription = "Truce or Armistice",
                        tint = if (game.truceActive) FlareAmber else ParchmentMid
                    )
                }
                IconButton(onClick = onOpenManual, modifier = Modifier.testTag("open_manual_button")) {
                    Icon(
                        imageVector = Icons.Default.MenuBook,
                        contentDescription = stringResource(R.string.field_manual_desc),
                        tint = BrassGold
                    )
                }
            }

            // Explicit Save & Quit utility bar (accessible 48.dp touch targets)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = game.activeScenarioSummary().uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = ParchmentMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onOpenSaveGame,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, BrassGold.copy(alpha = 0.85f)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("save_game_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Save,
                            contentDescription = null,
                            tint = BrassBright,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "SAVE",
                            style = MaterialTheme.typography.labelMedium,
                            color = BrassBright,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenQuit,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.8f)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("quit_battle_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                            contentDescription = null,
                            tint = CrimsonAlert,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "QUIT",
                            style = MaterialTheme.typography.labelMedium,
                            color = CrimsonAlert,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveTurnStrip(
    game: GameState,
    isAiThinking: Boolean,
    availableExcavationHexes: Int
) {
    val active = game.activePlayer
    val pool = game.activeTeamPool
    val isInfoMode = game.subMode == ActionSubMode.INSPECT && !isAiThinking && game.pendingWoundedPlacementTeams.isEmpty()

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = when {
            isInfoMode -> InfoCyanContainer.copy(alpha = 0.94f)
            game.isDarkness -> SlateNight.copy(alpha = 0.92f)
            else -> WalnutSurface.copy(alpha = 0.92f)
        },
        border = BorderStroke(
            1.2.dp,
            if (isInfoMode) InfoCyan.copy(alpha = 0.9f) else active.color.copy(alpha = 0.85f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(if (isInfoMode) InfoCyan else active.color)
                )
                Column {
                    Text(
                        text = if (game.pendingWoundedPlacementTeams.isNotEmpty()) {
                            "PLACE OPPONENT'S WOUNDED SOLDIER"
                        } else if (isInfoMode) {
                            "INFO MODE · ${active.name.uppercase()} (${game.phase.shortTitle.uppercase()})"
                        } else {
                            "${active.name.uppercase()} · ${game.phase.shortTitle.uppercase()}"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isInfoMode) InfoCyan else ParchmentLight,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            game.pendingWoundedPlacementTeams.isNotEmpty() ->
                                "Tap any highlighted neutral Shell Hole / No Man's Land hex, then Confirm"
                            isAiThinking -> "Enemy headquarters issuing tactical orders..."
                            game.isPlayerConfused(active.id) ->
                                "CONFUSED (HQ Lost): Squads cannot Move or Construct · Self-defense Fire & Artillery active"
                            isInfoMode ->
                                "Tap any hex/unit for cover & combat range (long-press works in any mode)"
                            game.phase == TurnPhase.OCCUPATION -> {
                                val fluHint = if (game.hasScenario(ScenarioType.SPANISH_FLU)) " · Flu +1 MP 1st hex" else ""
                                val rainHint = if (game.hasScenario(ScenarioType.ENDLESS_RAIN) && game.day >= 2) " · Flooded" else ""
                                "Dig: ${game.remainingExcavations}/${game.currentExcavationAllowance} · $availableExcavationHexes open · ${game.remainingMp}/${game.maxOccupationMp} MP$fluHint$rainHint"
                            }
                            game.phase == TurnPhase.CONSTRUCTION ->
                                "Tap friendly Squad (Str 2+), then target hex & Confirm"
                            game.phase == TurnPhase.ACTION -> {
                                val flareTxt = if (game.isDarkness) "Flares: ${pool.flaresRemaining} · " else ""
                                val artyTxt = if (RulesEngine.mustFireCreepingBarrageNow(game)) {
                                    "BARRAGE REQUIRED (3)"
                                } else if (pool.artilleryMarkers >= 3) {
                                    "BARRAGE READY (3)"
                                } else {
                                    "Shells: ${pool.artilleryMarkers}/3"
                                }
                                val gasTxt = if (RulesEngine.canFireGasShell(game)) " · Gas 1/Day" else ""
                                "$flareTxt$artyTxt$gasTxt · Flares → Artillery → Small Arms (Simul.)"
                            }
                            else -> "Exhausted Move: ${game.remainingMp}/${game.maxRedeployMp} MP · Merge adjacent squads"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (game.isPlayerConfused(active.id)) CrimsonAlert else ParchmentMid,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (game.isDarkness || game.hasScenario(ScenarioType.GAS_WARFARE)) {
                    Surface(
                        color = WalnutElevated,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, BrassGold.copy(alpha = 0.5f)),
                        modifier = Modifier.testTag("prevailing_wind_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            DieFaceIcon(
                                value = game.prevailingWindDirection,
                                bodyColor = ParchmentLight,
                                pipColor = SepiaInk,
                                borderColor = BrassGold,
                                size = 16.dp
                            )
                            Text(
                                text = "WIND ${HexMath.directionNameForPip(game.prevailingWindDirection)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = BrassBright
                            )
                        }
                    }
                }
                if (isAiThinking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = BrassBright,
                        strokeWidth = 2.dp
                    )
                } else if (game.isPlayerConfused(active.id)) {
                    Surface(
                        color = CrimsonContainer,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "CONFUSED",
                            style = MaterialTheme.typography.labelSmall,
                            color = CrimsonAlert,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                } else if (game.truceActive) {
                    Surface(
                        color = BrassContainer,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "TRUCE",
                            style = MaterialTheme.typography.labelSmall,
                            color = BrassBright,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MapCameraButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = WalnutSurface.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, WalnutBorder),
        shadowElevation = 4.dp
    ) {
        IconButton(onClick = onClick, modifier = Modifier.testTag(tag)) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = ParchmentLight,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun HexInspectorPill(
    game: GameState,
    coord: HexCoord,
    tile: com.example.game.HexTile,
    unit: com.example.game.UnitPiece?,
    isInfoTouch: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = if (isInfoTouch) InfoCyan else BrassGold
    val badgeBg = if (isInfoTouch) InfoCyanContainer else BrassContainer
    val effectiveRangeCount = remember(game.tiles, game.flares, game.cycleIndex, game.units, unit) {
        if (unit != null && unit.position != null) {
            RulesEngine.effectiveCombatRange(game, unit).size
        } else {
            0
        }
    }

    Surface(
        modifier = modifier.testTag("hex_inspector_card"),
        shape = RoundedCornerShape(10.dp),
        color = WalnutSurface.copy(alpha = 0.95f),
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.85f)),
        shadowElevation = 5.dp
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, top = 5.dp, bottom = 6.dp, end = 2.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = badgeBg,
                        shape = RoundedCornerShape(4.dp),
                        border = BorderStroke(0.8.dp, accent.copy(alpha = 0.7f))
                    ) {
                        Text(
                            text = if (isInfoTouch) "INFO" else "ACTIVE",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                    Text(
                        text = "${coord.toShortLabel()} · ${tile.terrain.displayName}",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isInfoTouch) ParchmentLight else BrassBright,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            tile.isFloodedDeep -> "Flooded Deep (Impassable)"
                            tile.terrain.isImpassable -> "Impassable"
                            tile.isFloodedShallow -> "+${tile.terrain.coverModifier} Cov · Flooded (+1 MP)"
                            else -> "+${tile.terrain.coverModifier} Cov"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (tile.isFloodedDeep) CrimsonAlert else ParchmentMuted
                    )
                }

                val isGassedDepressed = coord in RulesEngine.gassedDepressedHexes(game)
                val inGasCloud = game.gasClouds.any { coord in it.coveredHexes() }
                if (tile.excavatedByTeamId != null || tile.hasBarbedWire || tile.sectorHqPlayerId != null || tile.artillerySmokeCycle != null || inGasCloud) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (isGassedDepressed) {
                            Text(
                                text = "GASSED · Immobilized · +1 to Hit",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFBBD93E),
                                fontWeight = FontWeight.Bold
                            )
                        } else if (inGasCloud) {
                            Text(
                                text = "Gas Cloud (Clear on open ground)",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFA6BA4A)
                            )
                        }
                        if (tile.artillerySmokeCycle != null) {
                            Text(
                                text = "Recent Shell Impact",
                                style = MaterialTheme.typography.labelSmall,
                                color = FlareAmber
                            )
                        }
                        tile.excavatedByTeamId?.let { teamId ->
                            Text(
                                text = "${game.teamName(teamId)} Trench",
                                style = MaterialTheme.typography.labelSmall,
                                color = ParchmentMid
                            )
                        }
                        tile.sectorHqPlayerId?.let { pid ->
                            val ownerName = game.players.firstOrNull { it.id == pid }?.name ?: "Sector"
                            Text(
                                text = if (tile.sectorHqCapturedOrDestroyed) "$ownerName HQ (Lost)" else "$ownerName Sector HQ",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (tile.sectorHqCapturedOrDestroyed) CrimsonAlert else BrassBright
                            )
                        }
                        if (tile.hasBarbedWire) {
                            Text(
                                text = "WIRE (+2 MP)",
                                style = MaterialTheme.typography.labelSmall,
                                color = CrimsonAlert
                            )
                        }
                    }
                }

                if (unit != null) {
                    val owner = game.players.firstOrNull { it.id == unit.playerId }
                    val queuedDamage = game.pendingSmallArmsDamage[unit.id] ?: 0
                    val roleNote = buildString {
                        append(owner?.name ?: "Unit")
                        append(" · ")
                        append(unit.label)
                        if (unit.isSniper) {
                            append(if (unit.isRevealed) " (Spotted)" else " (Hidden)")
                        } else {
                            append(" Str ${unit.strength}/6")
                        }
                        if (tile.terrain == TerrainType.MG_NEST && !unit.isSniper) {
                            append(" · Dead-End MG 2x")
                        }
                        if (tile.terrain == TerrainType.RUINS) {
                            append(if (game.isDarkness) " · Listening Post" else " · Fwd Observer")
                        }
                        if (unit.carryingAirmanIntel) append(" · INTEL")
                        if (unit.escortingWoundedTeamId != null) append(" · ESCORT")
                    }
                    Text(
                        text = roleNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = owner?.color ?: ParchmentLight
                    )
                    if (queuedDamage > 0) {
                        Text(
                            text = "Simultaneous Fire Casualty Queued: -$queuedDamage Str (resolves end of Action Phase)",
                            style = MaterialTheme.typography.labelSmall,
                            color = CrimsonAlert,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    val weaponDice = when {
                        unit.isSniper -> "2d6 (max 12)"
                        tile.terrain == TerrainType.MG_NEST -> "${unit.strength * 2}d6 MG (max 6)"
                        else -> "${unit.strength}d6 (max 6)"
                    }
                    Text(
                        text = "Effective Range: $effectiveRangeCount hexes · $weaponDice",
                        style = MaterialTheme.typography.labelSmall,
                        color = InfoCyan
                    )
                } else if (tile.construction != null) {
                    Text(
                        text = "In progress: ${tile.construction.kind.label} (${tile.construction.laborAccumulated}/4 labor)",
                        style = MaterialTheme.typography.labelSmall,
                        color = FlareAmber
                    )
                }
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("dismiss_inspector_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Close inspector",
                    tint = ParchmentMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun ConfirmPendingActionBar(
    action: PendingBattleAction,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    val borderColor = if (action.isCombatOrHazardous) CrimsonAlert else BrassBright
    val containerColor = if (action.isCombatOrHazardous) CrimsonContainer.copy(alpha = 0.94f) else BrassContainer.copy(alpha = 0.94f)
    val confirmBg = if (action.isCombatOrHazardous) CrimsonAlert else BrassGold
    val confirmFg = if (action.isCombatOrHazardous) ParchmentLight else SepiaInk

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        border = BorderStroke(1.4.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("confirm_action_bar")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = action.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (action.isCombatOrHazardous) ParchmentLight else BrassBright,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = action.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = ParchmentMid
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    border = BorderStroke(1.dp, ParchmentMuted.copy(alpha = 0.7f)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("cancel_action_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = null,
                        tint = ParchmentLight,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("CANCEL", style = MaterialTheme.typography.labelLarge, color = ParchmentLight)
                }
                Button(
                    onClick = onConfirm,
                    colors = ButtonDefaults.buttonColors(containerColor = confirmBg, contentColor = confirmFg),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1.35f)
                        .heightIn(min = 48.dp)
                        .testTag("confirm_action_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("CONFIRM", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun BattleCommandDock(
    game: GameState,
    isAiThinking: Boolean,
    selectedStagedUnitId: String?,
    pendingAction: PendingBattleAction?,
    availableExcavationHexes: Int,
    onConfirmPendingAction: () -> Unit,
    onCancelPendingAction: () -> Unit,
    onSelectSubMode: (ActionSubMode) -> Unit,
    onSelectStagedUnit: (String) -> Unit,
    onCycleNextUnit: () -> Unit,
    onFireArtillery: () -> Unit,
    onClearArtillery: () -> Unit,
    onEndTurn: () -> Unit
) {
    val active = game.activePlayer
    val pool = game.activeTeamPool
    val stagedUnits = game.stagedUnitsFor(active.id)
    val controlsEnabled = !isAiThinking && !active.isAi && !game.isGameOver && game.pendingWoundedPlacementTeams.isEmpty()
    val canConfirmAction = pendingAction != null && !isAiThinking && !active.isAi && !game.isGameOver

    Surface(
        color = WalnutSurface,
        border = BorderStroke(1.dp, WalnutBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Explicit Confirm / Cancel bar for any staged battlefield action
            if (canConfirmAction && pendingAction != null) {
                ConfirmPendingActionBar(
                    action = pendingAction,
                    onConfirm = onConfirmPendingAction,
                    onCancel = onCancelPendingAction
                )
            }

            // Excavation availability & quota readout when in Dig or Fill mode
            if (controlsEnabled && pendingAction == null && game.phase == TurnPhase.OCCUPATION &&
                (game.subMode == ActionSubMode.EXCAVATE || game.subMode == ActionSubMode.FILL_TRENCH)
            ) {
                val quotaSource = if (game.cycleIndex == 0) {
                    "Cycle 1 initial allotment (${game.currentExcavationAllowance})"
                } else {
                    "Fielded Squad Str ÷ 10 (min 1 if fielded)"
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = WalnutElevated,
                    border = BorderStroke(1.dp, BrassGold.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("excavation_status_strip")
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Text(
                            text = if (game.subMode == ActionSubMode.FILL_TRENCH) {
                                "FILL IN TRENCH: ${game.remainingExcavations}/${game.currentExcavationAllowance} digs left · Tap connected trench to fill"
                            } else {
                                "EXCAVATION: ${game.remainingExcavations}/${game.currentExcavationAllowance} digs left · $availableExcavationHexes hex${if (availableExcavationHexes == 1) "" else "es"} open"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = BrassBright
                        )
                        Text(
                            text = "$quotaSource · Max 3 adjacent trenches (No Carpeting) · Stay clear of enemy squads & trenches",
                            style = MaterialTheme.typography.labelSmall,
                            color = ParchmentMuted
                        )
                    }
                }
            }

            // Optional Staging Reserve Strip when in DEPLOY mode or Occupation/Redeploy with reserves
            if (controlsEnabled && game.subMode == ActionSubMode.DEPLOY && stagedUnits.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "RESERVES (${stagedUnits.size}):",
                        style = MaterialTheme.typography.labelSmall,
                        color = ParchmentMuted
                    )
                    stagedUnits.forEach { u ->
                        val isChosen = u.id == selectedStagedUnitId
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isChosen) BrassContainer else WalnutElevated,
                            border = BorderStroke(1.2.dp, if (isChosen) BrassBright else WalnutBorder),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clickable { onSelectStagedUnit(u.id) }
                                .testTag("staged_unit_${u.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (!u.isSniper) {
                                    DieFaceIcon(u.strength, active.color, SepiaInk, size = 18.dp)
                                } else {
                                    Icon(Icons.Default.GpsFixed, contentDescription = null, tint = active.color, modifier = Modifier.size(16.dp))
                                }
                                Text(
                                    text = u.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isChosen) BrassBright else ParchmentLight
                                )
                            }
                        }
                    }
                }
            }

            // Artillery / Gas Shell confirmation bar & Forward Observer pre-aim windage banner
            val isGasTargeting = game.subMode == ActionSubMode.TARGET_GAS_SHELL
            if (controlsEnabled && game.phase == TurnPhase.ACTION &&
                (game.subMode == ActionSubMode.TARGET_ARTILLERY || isGasTargeting)
            ) {
                game.observerWindageDie?.let { foWind ->
                    val allInRange = game.pendingArtilleryTargets.isNotEmpty() &&
                        RulesEngine.allTargetsWithinForwardObserverRange(game, game.pendingArtilleryTargets, active.teamId)
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = BrassContainer.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, BrassBright),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("forward_observer_wind_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DieFaceIcon(
                                value = foWind,
                                bodyColor = ParchmentLight,
                                pipColor = SepiaInk,
                                borderColor = BrassGold,
                                size = 22.dp
                            )
                            Text(
                                text = if (allInRange) {
                                    "FWD OBSERVER LOCKED: Wind Pip $foWind (${HexMath.directionNameForPip(foWind)}) · Drift -1 active!"
                                } else {
                                    "FWD OBSERVER WIND: Pip $foWind (${HexMath.directionNameForPip(foWind)}) · Aim all targets within 6 hexes of Ruins for -1 drift"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = ParchmentLight
                            )
                        }
                    }
                }
                val needed = if (!isGasTargeting && pool.artilleryMarkers >= 3) 3 else 1
                val ready = game.pendingArtilleryTargets.size >= needed
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when {
                            isGasTargeting ->
                                "GAS SHELL (7-HEX CLOUD): ${game.pendingArtilleryTargets.size}/1 target · 1/Day"
                            needed == 3 ->
                                "CREEPING BARRAGE: ${game.pendingArtilleryTargets.size}/3 crosshairs"
                            else ->
                                "ARTILLERY: ${game.pendingArtilleryTargets.size}/1 target (${pool.artilleryMarkers} held)"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isGasTargeting) Color(0xFFBBD93E) else BrassBright,
                        modifier = Modifier.weight(1f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (game.pendingArtilleryTargets.isNotEmpty()) {
                            Button(
                                onClick = onClearArtillery,
                                colors = ButtonDefaults.buttonColors(containerColor = WalnutElevated, contentColor = ParchmentLight),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("clear_artillery_button")
                            ) {
                                Text("CLEAR", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        Button(
                            onClick = onFireArtillery,
                            enabled = ready,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isGasTargeting) Color(0xFF6B8520) else CrimsonAlert,
                                contentColor = ParchmentLight
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("fire_artillery_button")
                        ) {
                            Text(
                                text = when {
                                    isGasTargeting -> "FIRE GAS SHELL"
                                    needed == 3 -> "CONFIRM BARRAGE"
                                    else -> "CONFIRM FIRE"
                                },
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }

            // Phase-contextual Action Chips (Info Touch chip always first, distinctly styled)
            val canBuildFreeHq = game.hasScenario(ScenarioType.SECTOR_HQ) &&
                game.cycleIndex <= 2 &&
                !game.playerHasSectorHq(active.id)
            val modeButtons: List<Pair<ActionSubMode, String>> = buildList {
                add(ActionSubMode.INSPECT to "Inspect")
                if (canBuildFreeHq) {
                    add(ActionSubMode.PLACE_SECTOR_HQ to "Place HQ (Free)")
                }
                when (game.phase) {
                    TurnPhase.OCCUPATION -> {
                        add(ActionSubMode.EXCAVATE to "Dig (${game.remainingExcavations})")
                        if (game.remainingExcavations > 0) {
                            add(ActionSubMode.FILL_TRENCH to "Fill Trench")
                        }
                        if (stagedUnits.isNotEmpty() && !game.isPlayerConfused(active.id)) {
                            add(ActionSubMode.DEPLOY to "Deploy (${stagedUnits.size})")
                        }
                        if (!game.isPlayerConfused(active.id)) {
                            add(ActionSubMode.MOVE to "Move (${game.remainingMp} MP)")
                        }
                    }

                    TurnPhase.CONSTRUCTION -> {
                        if (!game.isPlayerConfused(active.id)) {
                            add(ActionSubMode.CONSTRUCT_MG_NEST to "MG Nest")
                            add(ActionSubMode.CONSTRUCT_WIRE to "Wire")
                            add(ActionSubMode.CLEAR_WIRE to "Clear Wire")
                            add(ActionSubMode.DISARM_MINE to "Disarm Mine")
                            add(ActionSubMode.DEMOLISH_BRIDGE to "Blow Bridge")
                        }
                    }

                    TurnPhase.ACTION -> {
                        if (game.actionStage.order <= ActionStage.FLARES.order && game.isDarkness && pool.flaresRemaining > 0) {
                            add(ActionSubMode.LAUNCH_FLARE to "Flare (${pool.flaresRemaining})")
                        }
                        if (game.actionStage.order <= ActionStage.ARTILLERY.order && active.teamId !in game.artilleryFiredByTeamThisCycle && pool.artilleryMarkers > 0) {
                            val artyLabel = if (pool.artilleryMarkers >= 3) "Barrage (3)" else "Artillery (${pool.artilleryMarkers})"
                            add(ActionSubMode.TARGET_ARTILLERY to artyLabel)
                        }
                        if (RulesEngine.canFireGasShell(game)) {
                            add(ActionSubMode.TARGET_GAS_SHELL to "Gas Shell (1/Day)")
                        }
                        add(ActionSubMode.FIRE_WEAPON to "Fire Arms")
                    }

                    TurnPhase.REDEPLOYMENT -> {
                        if (!game.isPlayerConfused(active.id)) {
                            add(ActionSubMode.MOVE to "Move (${game.remainingMp} MP)")
                            if (stagedUnits.isNotEmpty()) {
                                add(ActionSubMode.DEPLOY to "Deploy (${stagedUnits.size})")
                            }
                            add(ActionSubMode.MERGE_SQUAD to "Merge")
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    modeButtons.forEach { (mode, label) ->
                        val selected = game.subMode == mode
                        val isInfoChip = mode == ActionSubMode.INSPECT
                        FilterChip(
                            selected = selected,
                            enabled = controlsEnabled,
                            onClick = { onSelectSubMode(mode) },
                            leadingIcon = if (isInfoChip) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Visibility,
                                        contentDescription = null,
                                        tint = if (selected) InfoCyan else ParchmentMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else {
                                null
                            },
                            label = {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = WalnutElevated,
                                labelColor = if (isInfoChip) InfoCyan.copy(alpha = 0.9f) else ParchmentMid,
                                selectedContainerColor = if (isInfoChip) InfoCyanContainer else BrassContainer,
                                selectedLabelColor = if (isInfoChip) InfoCyan else BrassBright
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = controlsEnabled,
                                selected = selected,
                                borderColor = if (isInfoChip) InfoCyan.copy(alpha = 0.45f) else WalnutBorder,
                                selectedBorderColor = if (isInfoChip) InfoCyan else BrassGold
                            ),
                            modifier = Modifier.testTag("mode_chip_${mode.name.lowercase()}")
                        )
                    }

                    // Next ready unit helper chip
                    FilterChip(
                        selected = false,
                        enabled = controlsEnabled,
                        onClick = onCycleNextUnit,
                        label = {
                            Text("Next Unit", style = MaterialTheme.typography.labelMedium)
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = OliveContainer,
                            labelColor = ParchmentLight
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = controlsEnabled,
                            selected = false,
                            borderColor = OliveDrab
                        ),
                        modifier = Modifier.testTag("cycle_unit_button")
                    )
                }

                // End Turn CTA
                Button(
                    onClick = onEndTurn,
                    enabled = controlsEnabled,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrassGold,
                        contentColor = SepiaInk
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    modifier = Modifier.testTag("end_turn_button")
                ) {
                    Text(
                        text = stringResource(R.string.end_turn).uppercase(),
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
