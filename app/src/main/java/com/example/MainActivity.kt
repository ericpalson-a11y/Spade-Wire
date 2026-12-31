package com.example

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.SavedGameRepository
import com.example.data.authStateFlow
import com.example.data.signOutCommander
import com.example.game.AppScreen
import com.example.game.EntrenchedViewModel
import com.example.ui.components.AuthScreen
import com.example.ui.components.LaunchUpdateDialog
import com.example.ui.components.rememberAppUpdateCoordinator
import com.example.ui.screens.BattleScreen
import com.example.ui.screens.CampaignScreen
import com.example.ui.screens.SetupScreen
import com.example.ui.screens.TerrainEditorScreen
import com.example.ui.screens.TitleScreen
import com.example.ui.theme.EntrenchedTheme
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.flowOf

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            EntrenchedTheme {
                EntrenchedRoot()
            }
        }
    }
}

@Composable
fun EntrenchedRoot() {
    val rootContext = LocalContext.current
    val auth = remember(rootContext) {
        if (FirebaseApp.getApps(rootContext).isNotEmpty()) Firebase.auth else null
    }
    val currentUser by remember(auth) {
        auth?.authStateFlow() ?: flowOf(null)
    }.collectAsStateWithLifecycle(initialValue = auth?.currentUser)
    var isPlaytestGuest by rememberSaveable { mutableStateOf(true) }
    val updateCoordinator = rememberAppUpdateCoordinator()

    val user = currentUser
    if (user == null && !isPlaytestGuest) {
        AuthScreen(
            onAuthSuccess = { /* authStateFlow emits the signed-in FirebaseUser */ },
            onContinuePlaytest = { isPlaytestGuest = true }
        )
    } else {
        val sessionKey = user?.uid ?: "playtest_guest"
        key(sessionKey) {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            val credentialManager = remember(context) { CredentialManager.create(context) }

            val vmFactory = remember(sessionKey) {
                viewModelFactory {
                    initializer {
                        if (user != null) {
                            val app = this[APPLICATION_KEY] as Application
                            val dbId = app.getString(R.string.firestore_database_id)
                            val firestore = FirebaseFirestore.getInstance(dbId)
                            EntrenchedViewModel(
                                savedGameRepository = SavedGameRepository(firestore),
                                currentUserId = user.uid
                            )
                        } else {
                            // Offline playtest mode: zero Firestore reads or writes
                            EntrenchedViewModel(
                                savedGameRepository = null,
                                currentUserId = null
                            )
                        }
                    }
                }
            }
            val vm: EntrenchedViewModel = viewModel(key = sessionKey, factory = vmFactory)
            EntrenchedApp(
                viewModel = vm,
                isPlaytestMode = user == null,
                commanderName = user?.displayName ?: user?.email.orEmpty(),
                onCheckForUpdates = updateCoordinator.onOpenPromptAndRecheck,
                onSignOutOrSignIn = {
                    if (user != null) {
                        isPlaytestGuest = false
                        signOutCommander(credentialManager, scope)
                    } else {
                        isPlaytestGuest = false
                    }
                }
            )
        }
    }

    // Launch update prompt (and flexible download ready-to-install prompt)
    LaunchUpdateDialog(coordinator = updateCoordinator)
}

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
