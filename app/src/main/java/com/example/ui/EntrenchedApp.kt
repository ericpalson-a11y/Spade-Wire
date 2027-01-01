package com.example.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.game.AppScreen
import com.example.game.EntrenchedViewModel
import com.example.ui.screens.BattleScreen
import com.example.ui.screens.CampaignScreen
import com.example.ui.screens.SetupScreen
import com.example.ui.screens.TerrainEditorScreen
import com.example.ui.screens.TitleScreen

@Composable
fun EntrenchedApp(
    viewModel: EntrenchedViewModel,
    isPlaytestMode: Boolean,
    commanderName: String,
    onCheckForUpdates: () -> Unit,
    onSignOutOrSignIn: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val savedGamesState by viewModel.savedGamesState.collectAsStateWithLifecycle()

    when (uiState.screen) {
        AppScreen.TITLE -> {
            TitleScreen(
                hasActiveBattle = uiState.game != null && uiState.game?.isGameOver == false,
                showFieldManual = uiState.showFieldManual,
                showLoadGamesDialog = uiState.showLoadGamesDialog,
                savedGamesState = savedGamesState,
                isLoadingBattle = uiState.isSavingOrLoading,
                isPlaytestMode = isPlaytestMode,
                statusBannerMessage = uiState.statusBannerMessage,
                commanderName = commanderName,
                onNewOperation = viewModel::openSetup,
                onOpenCampaign = viewModel::openCampaign,
                onResumeBattle = viewModel::resumeExistingBattle,
                onOpenLoadGames = viewModel::openLoadGamesDialog,
                onCloseLoadGames = viewModel::closeLoadGamesDialog,
                onLoadSlot = viewModel::loadSavedGame,
                onDeleteSlot = viewModel::deleteSavedGame,
                onDismissStatusBanner = viewModel::dismissStatusBanner,
                onOpenManual = { viewModel.setShowFieldManual(true) },
                onCloseManual = { viewModel.setShowFieldManual(false) },
                onCheckForUpdates = onCheckForUpdates,
                onSignOutOrSignIn = onSignOutOrSignIn
            )
        }

        AppScreen.SETUP -> {
            SetupScreen(
                setup = uiState.setup,
                onBack = viewModel::returnToTitle,
                onSelectMode = viewModel::setMode,
                onSelectScenario = viewModel::toggleScenario,
                onRollRandomScenario = viewModel::rollRandomScenario,
                onSelectPreset = viewModel::setMapPreset,
                onSelectAlignment = viewModel::setAlignment,
                onToggle2v2AiSeat = viewModel::toggle2v2AiSeat,
                onOpenTerrainEditor = viewModel::openTerrainEditor,
                onDeployBattle = viewModel::startNewBattle
            )
        }

        AppScreen.TERRAIN_EDITOR -> {
            TerrainEditorScreen(
                setup = uiState.setup,
                onBack = viewModel::returnToSetup,
                onSelectBrush = viewModel::setEditorBrush,
                onPaintHex = viewModel::paintTerrainHex,
                onDeployBattle = viewModel::startNewBattle
            )
        }

        AppScreen.CAMPAIGN -> {
            CampaignScreen(
                campaign = uiState.campaign,
                onBack = viewModel::returnToTitle,
                onSelectSector = viewModel::selectCampaignSector,
                onLaunchBattle = viewModel::launchCampaignBattle,
                onStartNewCampaign = viewModel::startNewCampaign
            )
        }

        AppScreen.BATTLE -> {
            BattleScreen(
                uiState = uiState,
                isPlaytestMode = isPlaytestMode,
                onBack = viewModel::returnToTitle,
                onHexTapped = viewModel::onHexTapped,
                onHexInspected = viewModel::onHexInspected,
                onDismissInspector = viewModel::dismissInspector,
                onConfirmPendingAction = viewModel::confirmPendingAction,
                onCancelPendingAction = viewModel::cancelPendingAction,
                onSelectSubMode = viewModel::selectSubMode,
                onSelectStagedUnit = viewModel::selectStagedUnit,
                onCycleNextUnit = viewModel::cycleNextReadyUnit,
                onFireArtillery = viewModel::firePendingArtillery,
                onClearArtillery = viewModel::clearPendingArtillery,
                onEndTurn = viewModel::endTurn,
                onOpenManual = { viewModel.setShowFieldManual(true) },
                onCloseManual = { viewModel.setShowFieldManual(false) },
                onOpenLog = { viewModel.setShowCombatLog(true) },
                onCloseLog = { viewModel.setShowCombatLog(false) },
                onOpenArmistice = { viewModel.setShowArmisticeDialog(true) },
                onCloseArmistice = { viewModel.setShowArmisticeDialog(false) },
                onToggleTruce = viewModel::toggleTruce,
                onSignArmistice = viewModel::confirmArmistice,
                onDismissDiceReport = viewModel::dismissDiceReport,
                onDismissPassOverlay = viewModel::dismissPassDeviceOverlay,
                onOpenSaveGame = viewModel::openSaveGameDialog,
                onCloseSaveGame = viewModel::closeSaveGameDialog,
                onSaveGame = viewModel::saveCurrentGame,
                onDismissStatusBanner = viewModel::dismissStatusBanner,
                onNewOperation = viewModel::openSetup,
                onReturnToCampaign = viewModel::completeCampaignBattle,
                onOpenQuitDialog = { viewModel.setShowQuitDialog(true) },
                onCloseQuitDialog = { viewModel.setShowQuitDialog(false) },
                onQuitBattle = viewModel::quitActiveBattle
            )
        }
    }
}
