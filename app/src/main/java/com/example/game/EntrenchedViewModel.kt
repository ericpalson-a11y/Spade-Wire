package com.example.game

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SavedGameRepository
import com.example.data.SavedGameSlot
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppScreen {
    TITLE,
    SETUP,
    TERRAIN_EDITOR,
    CAMPAIGN,
    BATTLE
}

enum class EditorBrush(val label: String, val terrain: TerrainType?, val isWire: Boolean = false) {
    OPEN_GROUND("Clear Ground", TerrainType.OPEN_GROUND),
    RUINS("Ruins (+3)", TerrainType.RUINS),
    GREEN_THICKET("Thicket (+2)", TerrainType.GREEN_THICKET),
    SHELL_HOLE("Shell Hole (+2)", TerrainType.SHELL_HOLE),
    SHALLOW_WATER("Shallow Water", TerrainType.SHALLOW_WATER),
    DEEP_WATER("Deep Water", TerrainType.DEEP_WATER),
    BRIDGE("Bridge (+1)", TerrainType.BRIDGE),
    MINEFIELD("Minefield", TerrainType.MINEFIELD),
    BARBED_WIRE("Barbed Wire", null, isWire = true)
}

data class SetupConfig(
    val mode: GameMode = GameMode.SOLO_VS_AI,
    val scenario: ScenarioType = ScenarioType.STANDARD_ATTRITION,
    val activeScenarios: Set<ScenarioType> = emptySet(),
    val lastRandomScenarioRoll: Int? = null,
    val preset: MapPreset = MapPreset.SOMME_SECTOR,
    val alignment: StagingAlignment = StagingAlignment.OPPOSITE,
    val customTiles: Map<HexCoord, HexTile> = MapPresets.buildTiles(MapPreset.SOMME_SECTOR),
    val editorBrush: EditorBrush = EditorBrush.RUINS,
    val team2v2AiSeats: Set<Int> = setOf(1, 2, 3)
)

sealed interface SavedGamesUiState {
    data object Loading : SavedGamesUiState
    data class Success(val saves: List<SavedGameSlot>) : SavedGamesUiState
    data class Error(val message: String) : SavedGamesUiState
}

data class AppUiState(
    val screen: AppScreen = AppScreen.TITLE,
    val setup: SetupConfig = SetupConfig(),
    val game: GameState? = null,
    val activeSaveId: String? = null,
    val activeSaveTitle: String = "",
    val isAiThinking: Boolean = false,
    val isSavingOrLoading: Boolean = false,
    val statusBannerMessage: String? = null,
    val showFieldManual: Boolean = false,
    val showCombatLog: Boolean = false,
    val showArmisticeDialog: Boolean = false,
    val showSaveGameDialog: Boolean = false,
    val showLoadGamesDialog: Boolean = false,
    val showQuitDialog: Boolean = false,
    val showPassDeviceOverlay: Boolean = false,
    val passDevicePlayerName: String = "",
    val selectedStagedUnitId: String? = null,
    val inspectedHex: HexCoord? = null,
    val pendingAction: PendingBattleAction? = null,
    val campaign: CampaignState = CampaignEngine.createCampaign(),
    val isCampaignBattle: Boolean = false
)

private data class LocalPlaytestSave(
    val slot: SavedGameSlot,
    val state: GameState
)

class EntrenchedViewModel(
    private val savedGameRepository: SavedGameRepository?,
    private val currentUserId: String?
) : ViewModel() {

    val isPlaytestMode: Boolean get() = savedGameRepository == null || currentUserId == null

    private val _uiState = MutableStateFlow(AppUiState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    private val localPlaytestSaves = MutableStateFlow<List<LocalPlaytestSave>>(emptyList())
    private var nextLocalSaveSeq = 1

    val savedGamesState: StateFlow<SavedGamesUiState> = if (savedGameRepository != null && currentUserId != null) {
        savedGameRepository
            .observeSavedGames(currentUserId)
            .map<List<SavedGameSlot>, SavedGamesUiState> { SavedGamesUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing saved games", rootError)
                emit(SavedGamesUiState.Error(rootError.message ?: "Unable to load saved operations."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = SavedGamesUiState.Loading
            )
    } else {
        localPlaytestSaves
            .map<List<LocalPlaytestSave>, SavedGamesUiState> { list ->
                SavedGamesUiState.Success(list.map { it.slot })
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = SavedGamesUiState.Success(emptyList())
            )
    }

    private var aiJob: Job? = null
    private var bannerJob: Job? = null

    // -------------------------------------------------------------------------
    // CLOUD SAVE / LOAD / DELETE OPERATIONS
    // -------------------------------------------------------------------------

    fun openSaveGameDialog() {
        val game = _uiState.value.game ?: return
        val defaultName = _uiState.value.activeSaveTitle.ifBlank {
            "${game.activeScenarioSummary()} · Day ${game.day} ${game.currentCycleSlot.nameLabel}"
        }
        _uiState.update {
            it.copy(
                showSaveGameDialog = true,
                activeSaveTitle = defaultName
            )
        }
    }

    fun closeSaveGameDialog() {
        _uiState.update { it.copy(showSaveGameDialog = false) }
    }

    fun openLoadGamesDialog() {
        _uiState.update { it.copy(showLoadGamesDialog = true) }
    }

    fun closeLoadGamesDialog() {
        _uiState.update { it.copy(showLoadGamesDialog = false) }
    }

    fun saveCurrentGame(title: String, overwriteCurrentSlot: Boolean) {
        val game = _uiState.value.game ?: return
        val targetId = if (overwriteCurrentSlot) _uiState.value.activeSaveId else null
        val repo = savedGameRepository
        val uid = currentUserId

        if (repo == null || uid == null) {
            val cleanTitle = title.trim().take(80).ifEmpty {
                "Day ${game.day} · ${game.currentCycleSlot.fullLabel}"
            }
            val scores = RulesEngine.calculateScores(game)
            val vpA = scores.getOrNull(0)?.totalVp ?: 0
            val vpB = scores.getOrNull(1)?.totalVp ?: 0
            val summary = "Day ${game.day} · ${game.currentCycleSlot.fullLabel} · ${game.phase.shortTitle} · A $vpA VP vs B $vpB VP"
            val now = Timestamp(Date())
            val slotId = targetId ?: "local_${nextLocalSaveSeq++}"
            val existingCreatedAt = localPlaytestSaves.value.firstOrNull { it.slot.id == slotId }?.slot?.createdAt ?: now
            val newSlot = SavedGameSlot(
                id = slotId,
                title = cleanTitle,
                summaryLine = summary,
                mode = game.mode.name,
                scenario = game.scenario.name,
                day = game.day.toLong(),
                cycleIndex = game.cycleIndex.toLong(),
                phase = game.phase.name,
                gameOver = game.isGameOver,
                createdAt = existingCreatedAt,
                updatedAt = now
            )
            localPlaytestSaves.update { current ->
                listOf(LocalPlaytestSave(newSlot, game)) + current.filterNot { it.slot.id == slotId }
            }
            _uiState.update {
                it.copy(
                    isSavingOrLoading = false,
                    showSaveGameDialog = false,
                    activeSaveId = slotId,
                    activeSaveTitle = cleanTitle
                )
            }
            showStatusBanner("Saved locally (Playtest Mode).")
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSavingOrLoading = true) }
            val result = repo.saveGame(
                userId = uid,
                state = game,
                rawTitle = title,
                existingSaveId = targetId
            )
            result.fold(
                onSuccess = { savedId ->
                    _uiState.update {
                        it.copy(
                            isSavingOrLoading = false,
                            showSaveGameDialog = false,
                            activeSaveId = savedId,
                            activeSaveTitle = title.trim().take(80)
                        )
                    }
                    showStatusBanner("Operation saved to War Office Archives.")
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isSavingOrLoading = false) }
                    showStatusBanner("Save failed: ${err.localizedMessage ?: "Check connection"}")
                }
            )
        }
    }

    fun loadSavedGame(slot: SavedGameSlot) {
        aiJob?.cancel()
        val repo = savedGameRepository
        val uid = currentUserId

        if (repo == null || uid == null) {
            val local = localPlaytestSaves.value.firstOrNull { it.slot.id == slot.id }
            if (local == null) {
                showStatusBanner("Local playtest save not found.")
                return
            }
            val restored = local.state
            _uiState.update {
                it.copy(
                    screen = AppScreen.BATTLE,
                    game = restored,
                    activeSaveId = slot.id,
                    activeSaveTitle = slot.title,
                    isAiThinking = false,
                    isSavingOrLoading = false,
                    showLoadGamesDialog = false,
                    showPassDeviceOverlay = false,
                    selectedStagedUnitId = restored.stagedUnitsFor(restored.activePlayer.id).firstOrNull()?.id,
                    inspectedHex = null,
                    pendingAction = null,
                    isCampaignBattle = false
                )
            }
            showStatusBanner("Loaded local save \"${slot.title}\"")
            scheduleAiIfNeeded()
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSavingOrLoading = true) }
            val result = repo.loadGame(uid, slot.id)
            result.fold(
                onSuccess = { restored ->
                    _uiState.update {
                        it.copy(
                            screen = AppScreen.BATTLE,
                            game = restored,
                            activeSaveId = slot.id,
                            activeSaveTitle = slot.title,
                            isAiThinking = false,
                            isSavingOrLoading = false,
                            showLoadGamesDialog = false,
                            showPassDeviceOverlay = false,
                            selectedStagedUnitId = restored.stagedUnitsFor(restored.activePlayer.id).firstOrNull()?.id,
                            inspectedHex = null,
                            pendingAction = null,
                            isCampaignBattle = false
                        )
                    }
                    showStatusBanner("Loaded \"${slot.title}\"")
                    scheduleAiIfNeeded()
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isSavingOrLoading = false) }
                    showStatusBanner("Load failed: ${err.localizedMessage ?: "Unable to restore"}")
                }
            )
        }
    }

    fun deleteSavedGame(slot: SavedGameSlot) {
        val repo = savedGameRepository
        val uid = currentUserId

        if (repo == null || uid == null) {
            localPlaytestSaves.update { list -> list.filterNot { it.slot.id == slot.id } }
            _uiState.update { s ->
                if (s.activeSaveId == slot.id) s.copy(activeSaveId = null, activeSaveTitle = "") else s
            }
            showStatusBanner("Deleted local save \"${slot.title}\".")
            return
        }

        viewModelScope.launch {
            val result = repo.deleteSavedGame(uid, slot.id)
            result.fold(
                onSuccess = {
                    _uiState.update { s ->
                        if (s.activeSaveId == slot.id) s.copy(activeSaveId = null, activeSaveTitle = "") else s
                    }
                    showStatusBanner("Deleted saved operation \"${slot.title}\".")
                },
                onFailure = { err ->
                    showStatusBanner("Delete failed: ${err.localizedMessage ?: "Error"}")
                }
            )
        }
    }

    fun dismissStatusBanner() {
        bannerJob?.cancel()
        _uiState.update { it.copy(statusBannerMessage = null) }
    }

    private fun showStatusBanner(message: String) {
        bannerJob?.cancel()
        _uiState.update { it.copy(statusBannerMessage = message) }
        bannerJob = viewModelScope.launch {
            delay(3200)
            _uiState.update { it.copy(statusBannerMessage = null) }
        }
    }

    // -------------------------------------------------------------------------
    // NAVIGATION & SETUP FLOW
    // -------------------------------------------------------------------------

    fun openSetup() {
        _uiState.update { it.copy(screen = AppScreen.SETUP) }
    }

    fun openTerrainEditor() {
        _uiState.update { it.copy(screen = AppScreen.TERRAIN_EDITOR) }
    }

    fun returnToTitle() {
        aiJob?.cancel()
        _uiState.update { it.copy(screen = AppScreen.TITLE, isAiThinking = false) }
    }

    fun returnToSetup() {
        _uiState.update { it.copy(screen = AppScreen.SETUP) }
    }

    fun openCampaign() {
        _uiState.update { it.copy(screen = AppScreen.CAMPAIGN) }
    }

    fun startNewCampaign(
        mode: GameMode,
        scenario: ScenarioType,
        alignment: StagingAlignment
    ) {
        aiJob?.cancel()
        val fresh = CampaignEngine.createCampaign(mode = mode, scenario = scenario, alignment = alignment)
        _uiState.update {
            it.copy(
                campaign = fresh,
                isCampaignBattle = false,
                screen = AppScreen.CAMPAIGN
            )
        }
    }

    fun selectCampaignSector(sector: SectorId) {
        _uiState.update { s ->
            s.copy(campaign = CampaignEngine.selectNextSector(s.campaign, sector))
        }
    }

    fun launchCampaignBattle() {
        aiJob?.cancel()
        val campaign = _uiState.value.campaign
        val targetSector = campaign.selectedBattleSector ?: return
        if (campaign.isCampaignOver) return

        val (edgeA, edgeB) = CampaignEngine.stagingEdgesForSector(campaign, targetSector)
        val preset = CampaignEngine.mapPresetForSector(targetSector)
        val tiles = MapPresets.buildTiles(preset)
        val newGame = RulesEngine.createNewGame(
            mode = campaign.mode,
            scenario = campaign.scenario,
            alignment = campaign.initialAlignment,
            customTiles = tiles,
            forcedPlayer1Edge = edgeA,
            forcedPlayer2Edge = edgeB
        )
        _uiState.update {
            it.copy(
                screen = AppScreen.BATTLE,
                game = newGame,
                isCampaignBattle = true,
                activeSaveId = null,
                activeSaveTitle = "Campaign B${campaign.battleNumber} · ${targetSector.title}",
                isAiThinking = false,
                showArmisticeDialog = false,
                showPassDeviceOverlay = false,
                selectedStagedUnitId = newGame.stagedUnitsFor(newGame.activePlayer.id).firstOrNull()?.id,
                inspectedHex = null,
                pendingAction = null
            )
        }
        scheduleAiIfNeeded()
    }

    fun completeCampaignBattle() {
        aiJob?.cancel()
        val ui = _uiState.value
        val game = ui.game
        if (!ui.isCampaignBattle || game == null || !game.isGameOver) {
            _uiState.update { it.copy(screen = AppScreen.CAMPAIGN, isAiThinking = false) }
            return
        }
        val scores = RulesEngine.calculateScores(game)
        val vpA = scores.firstOrNull { it.teamId == 0 }?.totalVp ?: 0
        val vpB = scores.firstOrNull { it.teamId == 1 }?.totalVp ?: 0
        val winnerTeamId = game.winnerTeamIdOverride ?: when {
            vpA > vpB -> 0
            vpB > vpA -> 1
            else -> ui.campaign.selectorTeamId
        }
        val updatedCampaign = CampaignEngine.recordBattleResult(ui.campaign, winnerTeamId)
        _uiState.update {
            it.copy(
                campaign = updatedCampaign,
                isCampaignBattle = false,
                game = null,
                screen = AppScreen.CAMPAIGN,
                isAiThinking = false
            )
        }
    }

    fun resumeExistingBattle() {
        if (_uiState.value.game != null) {
            _uiState.update { it.copy(screen = AppScreen.BATTLE) }
            scheduleAiIfNeeded()
        }
    }

    fun setMode(mode: GameMode) {
        _uiState.update { s ->
            val aligned = if (mode.is2v2 && s.setup.alignment != StagingAlignment.CROSSFIRE_2V2) {
                StagingAlignment.OPPOSITE
            } else if (!mode.is2v2 && s.setup.alignment == StagingAlignment.CROSSFIRE_2V2) {
                StagingAlignment.OPPOSITE
            } else {
                s.setup.alignment
            }
            s.copy(setup = s.setup.copy(mode = mode, alignment = aligned))
        }
    }

    fun setScenario(scenario: ScenarioType) {
        val nextSet = if (scenario == ScenarioType.STANDARD_ATTRITION) emptySet() else setOf(scenario)
        _uiState.update {
            it.copy(
                setup = it.setup.copy(
                    scenario = scenario,
                    activeScenarios = nextSet,
                    lastRandomScenarioRoll = null
                )
            )
        }
    }

    /**
     * Official Rulebook p.10: Players may apply multiple Scenario Variants (1-6) simultaneously.
     * Selecting Standard Attrition clears all optional variants.
     */
    fun toggleScenario(scenario: ScenarioType) {
        _uiState.update { s ->
            if (scenario == ScenarioType.STANDARD_ATTRITION) {
                s.copy(
                    setup = s.setup.copy(
                        scenario = ScenarioType.STANDARD_ATTRITION,
                        activeScenarios = emptySet(),
                        lastRandomScenarioRoll = null
                    )
                )
            } else {
                val updated = s.setup.activeScenarios.toMutableSet()
                if (scenario in updated) updated.remove(scenario) else updated.add(scenario)
                val primary = updated.minByOrNull { it.ordinal } ?: ScenarioType.STANDARD_ATTRITION
                s.copy(
                    setup = s.setup.copy(
                        scenario = primary,
                        activeScenarios = updated,
                        lastRandomScenarioRoll = null
                    )
                )
            }
        }
    }

    /**
     * Official Rulebook p.10: Roll 1d6 at the outset to randomly determine the active scenario (1-6).
     */
    fun rollRandomScenario() {
        val roll = kotlin.random.Random.nextInt(1, 7)
        val variants = listOf(
            ScenarioType.DOWNED_AIRMAN,
            ScenarioType.RETRIEVING_WOUNDED,
            ScenarioType.ENDLESS_RAIN,
            ScenarioType.SPANISH_FLU,
            ScenarioType.SECTOR_HQ,
            ScenarioType.GAS_WARFARE
        )
        val chosen = variants[roll - 1]
        _uiState.update { s ->
            s.copy(
                setup = s.setup.copy(
                    scenario = chosen,
                    activeScenarios = setOf(chosen),
                    lastRandomScenarioRoll = roll
                )
            )
        }
    }

    fun setAlignment(alignment: StagingAlignment) {
        _uiState.update { it.copy(setup = it.setup.copy(alignment = alignment)) }
    }

    fun setMapPreset(preset: MapPreset) {
        _uiState.update {
            it.copy(
                setup = it.setup.copy(
                    preset = preset,
                    customTiles = MapPresets.buildTiles(preset)
                )
            )
        }
    }

    fun setEditorBrush(brush: EditorBrush) {
        _uiState.update { it.copy(setup = it.setup.copy(editorBrush = brush)) }
    }

    fun toggle2v2AiSeat(seatId: Int) {
        if (seatId == 0) return
        _uiState.update { s ->
            val current = s.setup.team2v2AiSeats.toMutableSet()
            if (seatId in current) current.remove(seatId) else current.add(seatId)
            s.copy(setup = s.setup.copy(team2v2AiSeats = current))
        }
    }

    fun paintTerrainHex(coord: HexCoord) {
        if (!coord.isOnBoard()) return
        _uiState.update { s ->
            val brush = s.setup.editorBrush
            val tiles = s.setup.customTiles.toMutableMap()
            val old = tiles[coord] ?: HexTile(coord)
            val updated = if (brush.isWire) {
                old.copy(hasBarbedWire = !old.hasBarbedWire)
            } else {
                val t = brush.terrain ?: TerrainType.OPEN_GROUND
                val isCentral = (t == TerrainType.RUINS || t == TerrainType.BRIDGE) && coord.distanceTo(HexCoord(0, 0)) <= 4
                old.copy(
                    terrain = t,
                    hasBarbedWire = if (t.isImpassable || t == TerrainType.SHALLOW_WATER) false else old.hasBarbedWire,
                    isCentralStrategic = isCentral
                )
            }
            tiles[coord] = updated
            s.copy(setup = s.setup.copy(customTiles = tiles))
        }
    }

    fun startNewBattle() {
        aiJob?.cancel()
        val setup = _uiState.value.setup
        val newGame = RulesEngine.createNewGame(
            mode = setup.mode,
            scenario = setup.scenario,
            alignment = setup.alignment,
            customTiles = setup.customTiles,
            team2v2AiSeats = setup.team2v2AiSeats,
            activeScenarios = setup.activeScenarios
        )
        _uiState.update {
            it.copy(
                screen = AppScreen.BATTLE,
                game = newGame,
                activeSaveId = null,
                activeSaveTitle = "${setup.preset.title} · ${newGame.activeScenarioSummary()}",
                isAiThinking = false,
                showArmisticeDialog = false,
                showPassDeviceOverlay = false,
                selectedStagedUnitId = newGame.stagedUnitsFor(newGame.activePlayer.id).firstOrNull()?.id,
                inspectedHex = null,
                pendingAction = null,
                isCampaignBattle = false
            )
        }
        scheduleAiIfNeeded()
    }

    // -------------------------------------------------------------------------
    // DIALOGS & OVERLAYS
    // -------------------------------------------------------------------------

    fun setShowFieldManual(show: Boolean) {
        _uiState.update { it.copy(showFieldManual = show) }
    }

    fun setShowCombatLog(show: Boolean) {
        _uiState.update { it.copy(showCombatLog = show) }
    }

    fun setShowArmisticeDialog(show: Boolean) {
        _uiState.update { it.copy(showArmisticeDialog = show) }
    }

    fun setShowQuitDialog(show: Boolean) {
        _uiState.update { it.copy(showQuitDialog = show) }
    }

    fun quitActiveBattle() {
        aiJob?.cancel()
        _uiState.update {
            it.copy(
                screen = AppScreen.TITLE,
                game = null,
                activeSaveId = null,
                activeSaveTitle = "",
                isCampaignBattle = false,
                isAiThinking = false,
                showQuitDialog = false,
                showArmisticeDialog = false,
                showSaveGameDialog = false,
                showPassDeviceOverlay = false,
                pendingAction = null,
                inspectedHex = null,
                selectedStagedUnitId = null
            )
        }
    }

    fun dismissPassDeviceOverlay() {
        _uiState.update { it.copy(showPassDeviceOverlay = false) }
    }

    fun dismissDiceReport() {
        updateGame { it.copy(lastDiceRoll = null) }
    }

    // -------------------------------------------------------------------------
    // BATTLE ACTIONS
    // -------------------------------------------------------------------------

    fun selectSubMode(subMode: ActionSubMode) {
        val currentGame = _uiState.value.game ?: return
        if (currentGame.phase == TurnPhase.ACTION) {
            if (subMode == ActionSubMode.LAUNCH_FLARE && currentGame.actionStage.order > ActionStage.FLARES.order) {
                showStatusBanner("Rulebook order: Flares must be launched before Artillery or Small Arms.")
                return
            }
            if ((subMode == ActionSubMode.TARGET_ARTILLERY || subMode == ActionSubMode.TARGET_GAS_SHELL) &&
                currentGame.actionStage.order > ActionStage.ARTILLERY.order
            ) {
                showStatusBanner("Rulebook order: Artillery must be fired before Small Arms & Snipers.")
                return
            }
            if (subMode == ActionSubMode.TARGET_GAS_SHELL && !RulesEngine.canFireGasShell(currentGame)) {
                showStatusBanner("Gas Shell unavailable (1 per Day, cannot be part of a 3-shell Creeping Barrage).")
                return
            }
            if (subMode == ActionSubMode.FIRE_WEAPON && RulesEngine.mustFireCreepingBarrageNow(currentGame)) {
                showStatusBanner("Rulebook: 3 Artillery Markers accumulated — fire your Creeping Barrage before Small Arms.")
                _uiState.update { s ->
                    val g = s.game ?: return@update s
                    val withFo = if (RulesEngine.hasDaytimeForwardObserver(g, g.activePlayer.teamId) && g.observerWindageDie == null) {
                        RulesEngine.rollObserverWindage(g)
                    } else g
                    s.copy(
                        game = withFo.copy(subMode = ActionSubMode.TARGET_ARTILLERY),
                        pendingAction = null,
                        inspectedHex = null
                    )
                }
                return
            }
        }
        _uiState.update { s ->
            var game = s.game ?: return@update s
            val enteringArtillery = subMode == ActionSubMode.TARGET_ARTILLERY || subMode == ActionSubMode.TARGET_GAS_SHELL
            if (enteringArtillery &&
                RulesEngine.hasDaytimeForwardObserver(game, game.activePlayer.teamId) &&
                game.observerWindageDie == null
            ) {
                game = RulesEngine.rollObserverWindage(game)
            }
            val defaultStaged = if (subMode == ActionSubMode.DEPLOY) {
                s.selectedStagedUnitId?.takeIf { id -> game.stagedUnitsFor(game.activePlayer.id).any { it.id == id } }
                    ?: game.stagedUnitsFor(game.activePlayer.id).firstOrNull()?.id
            } else s.selectedStagedUnitId

            s.copy(
                game = game.copy(
                    subMode = subMode,
                    pendingArtilleryTargets = if (subMode == game.subMode && enteringArtillery) game.pendingArtilleryTargets else emptyList()
                ),
                selectedStagedUnitId = defaultStaged,
                pendingAction = null,
                inspectedHex = if (subMode == ActionSubMode.INSPECT) s.inspectedHex else null
            )
        }
    }

    fun selectStagedUnit(unitId: String) {
        _uiState.update { s ->
            val game = s.game ?: return@update s
            s.copy(
                selectedStagedUnitId = unitId,
                pendingAction = null,
                inspectedHex = null,
                game = game.copy(subMode = ActionSubMode.DEPLOY, selectedUnitId = null)
            )
        }
    }

    fun cycleNextReadyUnit() {
        val game = _uiState.value.game ?: return
        val player = game.activePlayer
        val deployed = game.units.filter { it.playerId == player.id && it.position != null }
        val candidates = when (game.phase) {
            TurnPhase.CONSTRUCTION -> deployed.filter { !it.isSniper && it.strength >= 2 && !it.hasConstructedThisCycle }
            TurnPhase.ACTION -> deployed.filter { !it.hasFiredThisCycle && RulesEngine.validFireTargets(game, it).isNotEmpty() }
            else -> deployed
        }
        if (candidates.isEmpty()) return
        val currIdx = candidates.indexOfFirst { it.id == game.selectedUnitId }
        val next = candidates[(currIdx + 1) % candidates.size]
        val nextMode = when (game.phase) {
            TurnPhase.OCCUPATION, TurnPhase.REDEPLOYMENT -> ActionSubMode.MOVE
            TurnPhase.ACTION -> ActionSubMode.FIRE_WEAPON
            TurnPhase.CONSTRUCTION -> if (game.subMode == ActionSubMode.INSPECT) ActionSubMode.CONSTRUCT_MG_NEST else game.subMode
        }
        _uiState.update { s ->
            s.copy(
                game = s.game?.copy(
                    selectedUnitId = next.id,
                    selectedHex = next.position,
                    subMode = nextMode
                ),
                pendingAction = null,
                inspectedHex = null
            )
        }
    }

    /**
     * Explicit Info Touch (triggered by Long-Press in any mode or Tap while in Inspect mode).
     * Never mutates game state, never clears active unit selection, and shows hex details
     * plus effective combat range for any friendly or enemy unit on the hex.
     */
    fun onHexInspected(coord: HexCoord) {
        val game = _uiState.value.game ?: return
        if (!coord.isOnBoard()) return
        _uiState.update { s ->
            s.copy(
                inspectedHex = coord,
                pendingAction = null,
                game = game.copy(selectedHex = coord)
            )
        }
    }

    fun dismissInspector() {
        _uiState.update { s ->
            s.copy(
                inspectedHex = null,
                game = s.game?.copy(selectedHex = null)
            )
        }
    }

    fun cancelPendingAction() {
        _uiState.update { it.copy(pendingAction = null) }
    }

    fun confirmPendingAction() {
        val ui = _uiState.value
        val game = ui.game ?: return
        val action = ui.pendingAction ?: return
        if (game.isGameOver || ui.isAiThinking || game.activePlayer.isAi) return

        val activePlayer = game.activePlayer
        when (action) {
            is PendingBattleAction.Excavate -> {
                val after = RulesEngine.excavateHex(game, action.targetHex)
                _uiState.update { it.copy(game = after, pendingAction = null, inspectedHex = null) }
            }

            is PendingBattleAction.FillTrench -> {
                val after = RulesEngine.fillTrenchHex(game, action.targetHex)
                _uiState.update { it.copy(game = after, pendingAction = null, inspectedHex = null) }
            }

            is PendingBattleAction.Deploy -> {
                val after = RulesEngine.deployStagedUnit(game, action.unitId, action.targetHex)
                val nextStaged = after.stagedUnitsFor(activePlayer.id).firstOrNull()?.id
                _uiState.update {
                    it.copy(
                        game = after,
                        selectedStagedUnitId = nextStaged,
                        pendingAction = null,
                        inspectedHex = null
                    )
                }
            }

            is PendingBattleAction.Move -> {
                val after = RulesEngine.moveUnit(game, action.unitId, action.targetHex)
                _uiState.update { it.copy(game = after, pendingAction = null, inspectedHex = null) }
            }

            is PendingBattleAction.Construct -> {
                val after = RulesEngine.performConstruction(game, action.unitId, action.targetHex, action.kind)
                _uiState.update { it.copy(game = after, pendingAction = null, inspectedHex = null) }
            }

            is PendingBattleAction.LaunchFlare -> {
                val after = RulesEngine.launchFlare(game, action.targetHex)
                _uiState.update { it.copy(game = after, pendingAction = null, inspectedHex = null) }
            }

            is PendingBattleAction.FireWeapon -> {
                val after = RulesEngine.fireWeapon(game, action.attackerId, action.targetHex)
                _uiState.update { it.copy(game = after, pendingAction = null, inspectedHex = null) }
            }

            is PendingBattleAction.Merge -> {
                val after = RulesEngine.mergeSquads(game, action.sourceId, action.targetHex)
                _uiState.update { it.copy(game = after, pendingAction = null, inspectedHex = null) }
            }

            is PendingBattleAction.PlaceWounded -> {
                val after = RulesEngine.placeOpponentWounded(game, action.targetHex)
                _uiState.update { it.copy(game = after, pendingAction = null, inspectedHex = null) }
            }

            is PendingBattleAction.PlaceSectorHq -> {
                val after = RulesEngine.placeSectorHq(game, action.targetHex)
                _uiState.update { it.copy(game = after, pendingAction = null, inspectedHex = null) }
            }
        }
    }

    /**
     * Standard Tap handler differentiating Info Touch (Inspect mode or tapping non-actionable/enemy hexes)
     * from Activation Touch (activating a friendly unit or staging a PendingBattleAction for confirmation).
     */
    fun onHexTapped(coord: HexCoord) {
        val ui = _uiState.value
        val game = ui.game ?: return
        if (!coord.isOnBoard()) return

        // While AI is thinking or game is over, taps act strictly as Info Touch
        if (game.isGameOver || ui.isAiThinking || game.activePlayer.isAi) {
            onHexInspected(coord)
            return
        }

        // Scenario 2 Wounded Placement -> stage confirmation
        if (game.pendingWoundedPlacementTeams.isNotEmpty()) {
            if (coord in RulesEngine.validWoundedPlacementHexes(game)) {
                val targetTeam = game.pendingWoundedPlacementTeams.first()
                _uiState.update {
                    it.copy(
                        pendingAction = PendingBattleAction.PlaceWounded(coord, game.teamName(targetTeam)),
                        inspectedHex = null,
                        game = game.copy(selectedHex = coord)
                    )
                }
            } else {
                onHexInspected(coord)
            }
            return
        }

        val tappedUnit = game.unitAt(coord)
        val activePlayer = game.activePlayer

        when (game.subMode) {
            // Pure Info Touch mode: read-only inspection of any hex or unit + effective range preview
            ActionSubMode.INSPECT -> {
                onHexInspected(coord)
            }

            ActionSubMode.EXCAVATE -> {
                if (coord in RulesEngine.validExcavationHexes(game, activePlayer)) {
                    val remainingAfter = (game.remainingExcavations - 1).coerceAtLeast(0)
                    _uiState.update {
                        it.copy(
                            pendingAction = PendingBattleAction.Excavate(coord, remainingAfter),
                            inspectedHex = null,
                            game = game.copy(selectedHex = coord)
                        )
                    }
                } else {
                    val enemyPositions = game.units
                        .filter { it.teamId != activePlayer.teamId && it.position != null }
                        .mapNotNull { it.position }
                        .toSet()
                    val enemyTrenches = game.tiles.values
                        .filter { it.terrain == TerrainType.TRENCH && it.excavatedByTeamId != null && it.excavatedByTeamId != activePlayer.teamId }
                        .map { it.coord }
                        .toSet()
                    when {
                        coord in enemyPositions || coord.neighbors().any { it in enemyPositions } ->
                            showStatusBanner("Rulebook: Sappers cannot dig under or adjacent to an enemy squad.")
                        coord in enemyTrenches || coord.neighbors().any { it in enemyTrenches } ->
                            showStatusBanner("Rulebook: Sappers cannot dig under or adjacent to an enemy trench.")
                        RulesEngine.violatesTrenchGeometry(game, coord) ->
                            showStatusBanner("No Carpeting: No trench hex may touch more than 3 other trench hexes.")
                    }
                    onHexInspected(coord)
                }
            }

            ActionSubMode.FILL_TRENCH -> {
                if (coord in RulesEngine.validFillTrenchHexes(game, activePlayer)) {
                    val remainingAfter = (game.remainingExcavations - 1).coerceAtLeast(0)
                    _uiState.update {
                        it.copy(
                            pendingAction = PendingBattleAction.FillTrench(coord, remainingAfter),
                            inspectedHex = null,
                            game = game.copy(selectedHex = coord)
                        )
                    }
                } else {
                    onHexInspected(coord)
                }
            }

            ActionSubMode.PLACE_SECTOR_HQ -> {
                if (coord in RulesEngine.validSectorHqHexes(game, activePlayer)) {
                    _uiState.update {
                        it.copy(
                            pendingAction = PendingBattleAction.PlaceSectorHq(coord, activePlayer.name),
                            inspectedHex = null,
                            game = game.copy(selectedHex = coord)
                        )
                    }
                } else {
                    showStatusBanner("Sector HQ must be adjacent to a friendly trench and at least 2 hexes in from your staging edge.")
                    onHexInspected(coord)
                }
            }

            ActionSubMode.DEPLOY -> {
                val stagedUnits = game.stagedUnitsFor(activePlayer.id)
                val stagedUnit = stagedUnits.firstOrNull { it.id == ui.selectedStagedUnitId }
                    ?: stagedUnits.firstOrNull()
                val validDeploys = RulesEngine.validDeployHexes(game, activePlayer)
                val cost = validDeploys[coord]
                if (stagedUnit != null && cost != null) {
                    _uiState.update {
                        it.copy(
                            pendingAction = PendingBattleAction.Deploy(
                                unitId = stagedUnit.id,
                                unitLabel = stagedUnit.label,
                                targetHex = coord,
                                mpCost = cost
                            ),
                            inspectedHex = null,
                            game = game.copy(selectedHex = coord)
                        )
                    }
                } else if (tappedUnit != null && tappedUnit.playerId == activePlayer.id) {
                    activateFriendlyUnit(tappedUnit, coord, ActionSubMode.MOVE)
                } else {
                    onHexInspected(coord)
                }
            }

            ActionSubMode.MOVE -> {
                val selected = game.selectedUnit()
                val reachable = if (selected != null && selected.playerId == activePlayer.id) {
                    RulesEngine.reachableHexes(game, selected)
                } else emptyMap()
                val moveCost = reachable[coord]
                if (selected != null && selected.position != null && moveCost != null) {
                    val terrainName = game.tiles[coord]?.terrain?.displayName ?: "Ground"
                    _uiState.update {
                        it.copy(
                            pendingAction = PendingBattleAction.Move(
                                unitId = selected.id,
                                unitLabel = selected.label,
                                sourceHex = selected.position,
                                targetHex = coord,
                                mpCost = moveCost,
                                terrainName = terrainName
                            ),
                            inspectedHex = null,
                            game = game.copy(selectedHex = coord)
                        )
                    }
                } else if (tappedUnit != null && tappedUnit.playerId == activePlayer.id) {
                    activateFriendlyUnit(tappedUnit, coord, ActionSubMode.MOVE)
                } else {
                    onHexInspected(coord)
                }
            }

            ActionSubMode.CONSTRUCT_WIRE,
            ActionSubMode.CLEAR_WIRE,
            ActionSubMode.CONSTRUCT_MG_NEST,
            ActionSubMode.DISARM_MINE,
            ActionSubMode.DEMOLISH_BRIDGE -> {
                val kind = when (game.subMode) {
                    ActionSubMode.CONSTRUCT_WIRE -> ConstructionKind.BARBED_WIRE
                    ActionSubMode.CLEAR_WIRE -> ConstructionKind.CLEAR_WIRE
                    ActionSubMode.CONSTRUCT_MG_NEST -> ConstructionKind.MG_NEST
                    ActionSubMode.DISARM_MINE -> ConstructionKind.DISARM_MINE
                    else -> ConstructionKind.DEMOLISH_BRIDGE
                }
                val selected = game.selectedUnit()
                if (selected != null && selected.position != null && coord in RulesEngine.validConstructionTargets(game, selected, kind)) {
                    val laborAdded = selected.strength.coerceAtMost(4)
                    val existingLabor = if (game.tiles[coord]?.construction?.kind == kind) {
                        game.tiles[coord]?.construction?.laborAccumulated ?: 0
                    } else 0
                    val total = (existingLabor + laborAdded).coerceAtMost(4)
                    val laborNote = if (total >= 4) "Completes immediately (4/4 labor)" else "Progress $total/4 labor (2 cycles)"
                    _uiState.update {
                        it.copy(
                            pendingAction = PendingBattleAction.Construct(
                                unitId = selected.id,
                                unitLabel = selected.label,
                                sourceHex = selected.position,
                                targetHex = coord,
                                kind = kind,
                                laborNote = laborNote
                            ),
                            inspectedHex = null,
                            game = game.copy(selectedHex = coord)
                        )
                    }
                } else if (tappedUnit != null && tappedUnit.playerId == activePlayer.id) {
                    activateFriendlyUnit(tappedUnit, coord, game.subMode)
                } else {
                    onHexInspected(coord)
                }
            }

            ActionSubMode.LAUNCH_FLARE -> {
                if (game.actionStage.order > ActionStage.FLARES.order) {
                    showStatusBanner("Rulebook order: Flares must be launched before Artillery or Small Arms.")
                    onHexInspected(coord)
                } else if (game.isDarkness && game.activeTeamPool.flaresRemaining > 0) {
                    val leftAfter = (game.activeTeamPool.flaresRemaining - 1).coerceAtLeast(0)
                    _uiState.update {
                        it.copy(
                            pendingAction = PendingBattleAction.LaunchFlare(coord, leftAfter),
                            inspectedHex = null,
                            game = game.copy(selectedHex = coord)
                        )
                    }
                } else {
                    onHexInspected(coord)
                }
            }

            ActionSubMode.TARGET_ARTILLERY -> {
                if (game.actionStage.order > ActionStage.ARTILLERY.order) {
                    showStatusBanner("Rulebook order: Artillery must be fired before Small Arms & Snipers.")
                    onHexInspected(coord)
                } else if (RulesEngine.isHexObservedForArtillery(game, coord, activePlayer.teamId)) {
                    _uiState.update { s ->
                        var g = s.game ?: return@update s
                        if (RulesEngine.hasDaytimeForwardObserver(g, activePlayer.teamId) && g.observerWindageDie == null) {
                            g = RulesEngine.rollObserverWindage(g)
                        }
                        s.copy(
                            game = RulesEngine.toggleArtilleryTarget(g, coord),
                            pendingAction = null,
                            inspectedHex = null
                        )
                    }
                } else {
                    showStatusBanner("Unobserved night hex — requires Flare or Listening Post for artillery.")
                    onHexInspected(coord)
                }
            }

            ActionSubMode.TARGET_GAS_SHELL -> {
                if (!RulesEngine.canFireGasShell(game)) {
                    showStatusBanner("Gas Shell unavailable this turn.")
                    onHexInspected(coord)
                } else if (RulesEngine.isHexObservedForArtillery(game, coord, activePlayer.teamId)) {
                    _uiState.update { s ->
                        var g = s.game ?: return@update s
                        if (RulesEngine.hasDaytimeForwardObserver(g, activePlayer.teamId) && g.observerWindageDie == null) {
                            g = RulesEngine.rollObserverWindage(g)
                        }
                        s.copy(
                            game = RulesEngine.toggleGasShellTarget(g, coord),
                            pendingAction = null,
                            inspectedHex = null
                        )
                    }
                } else {
                    showStatusBanner("Unobserved night hex — requires Flare or Listening Post for Gas Shell.")
                    onHexInspected(coord)
                }
            }

            ActionSubMode.FIRE_WEAPON -> {
                if (RulesEngine.mustFireCreepingBarrageNow(game)) {
                    showStatusBanner("Rulebook: 3 Artillery Markers accumulated — fire your Creeping Barrage before Small Arms.")
                    _uiState.update { s ->
                        s.copy(
                            game = s.game?.copy(subMode = ActionSubMode.TARGET_ARTILLERY),
                            pendingAction = null
                        )
                    }
                    return
                }
                val selected = game.selectedUnit()
                val validTargets = if (selected != null && selected.playerId == activePlayer.id) {
                    RulesEngine.validFireTargets(game, selected)
                } else emptyMap()
                val threshold = validTargets[coord]
                if (selected != null && selected.position != null && threshold != null && tappedUnit != null) {
                    val inMg = !selected.isSniper && game.tiles[selected.position]?.terrain == TerrainType.MG_NEST
                    val diceSummary = when {
                        selected.isSniper -> "Sniper 2d6"
                        inMg -> "MG Nest ${selected.strength * 2}d6"
                        else -> "Small Arms ${selected.strength}d6"
                    }
                    _uiState.update {
                        it.copy(
                            pendingAction = PendingBattleAction.FireWeapon(
                                attackerId = selected.id,
                                attackerLabel = selected.label,
                                sourceHex = selected.position,
                                targetHex = coord,
                                targetLabel = tappedUnit.label,
                                threshold = threshold,
                                diceSummary = diceSummary
                            ),
                            inspectedHex = null,
                            game = game.copy(selectedHex = coord)
                        )
                    }
                } else if (tappedUnit != null && tappedUnit.playerId == activePlayer.id) {
                    activateFriendlyUnit(tappedUnit, coord, ActionSubMode.FIRE_WEAPON)
                } else {
                    onHexInspected(coord)
                }
            }

            ActionSubMode.MERGE_SQUAD -> {
                val selected = game.selectedUnit()
                if (selected != null && selected.position != null && coord in RulesEngine.validMergeTargets(game, selected) && tappedUnit != null) {
                    val resultStrength = (selected.strength + tappedUnit.strength).coerceAtMost(6)
                    _uiState.update {
                        it.copy(
                            pendingAction = PendingBattleAction.Merge(
                                sourceId = selected.id,
                                sourceLabel = selected.label,
                                sourceHex = selected.position,
                                targetHex = coord,
                                targetLabel = tappedUnit.label,
                                resultStrength = resultStrength
                            ),
                            inspectedHex = null,
                            game = game.copy(selectedHex = coord)
                        )
                    }
                } else if (tappedUnit != null && tappedUnit.playerId == activePlayer.id) {
                    activateFriendlyUnit(tappedUnit, coord, ActionSubMode.MERGE_SQUAD)
                } else {
                    onHexInspected(coord)
                }
            }

            ActionSubMode.PLACE_WOUNDED -> {
                onHexInspected(coord)
            }
        }
    }

    private fun activateFriendlyUnit(unit: UnitPiece, coord: HexCoord, mode: ActionSubMode) {
        _uiState.update { s ->
            s.copy(
                game = s.game?.copy(
                    selectedUnitId = unit.id,
                    selectedHex = coord,
                    subMode = mode
                ),
                pendingAction = null,
                inspectedHex = null
            )
        }
    }

    fun firePendingArtillery() {
        _uiState.update { s ->
            val g = s.game ?: return@update s
            val resolved = if (g.subMode == ActionSubMode.TARGET_GAS_SHELL) {
                RulesEngine.fireGasShell(g)
            } else {
                RulesEngine.fireArtillery(g)
            }
            s.copy(game = resolved, pendingAction = null, inspectedHex = null)
        }
    }

    fun clearPendingArtillery() {
        updateGame { it.copy(pendingArtilleryTargets = emptyList()) }
    }

    fun endTurn() {
        val current = _uiState.value.game ?: return
        if (current.isGameOver || _uiState.value.isAiThinking) return
        if (RulesEngine.mustFireCreepingBarrageNow(current)) {
            showStatusBanner("Rulebook: 3 Artillery Markers accumulated — fire your 3-shell Creeping Barrage before ending Action Phase!")
            _uiState.update { s ->
                s.copy(
                    game = s.game?.copy(subMode = ActionSubMode.TARGET_ARTILLERY),
                    pendingAction = null
                )
            }
            return
        }
        val prevPlayerId = current.activePlayer.id
        val next = RulesEngine.endPlayerTurn(current)

        val needPassOverlay = !next.isGameOver &&
            !next.activePlayer.isAi &&
            next.activePlayer.id != prevPlayerId &&
            next.players.count { !it.isAi } > 1

        _uiState.update {
            it.copy(
                game = next,
                selectedStagedUnitId = next.stagedUnitsFor(next.activePlayer.id).firstOrNull()?.id,
                showPassDeviceOverlay = needPassOverlay,
                passDevicePlayerName = next.activePlayer.name,
                pendingAction = null,
                inspectedHex = null
            )
        }
        scheduleAiIfNeeded()
    }

    fun toggleTruce() {
        updateGame { RulesEngine.toggleTruce(it) }
    }

    fun confirmArmistice() {
        _uiState.update { s ->
            val g = s.game ?: return@update s
            s.copy(
                game = RulesEngine.declareArmistice(g),
                showArmisticeDialog = false
            )
        }
    }

    private fun scheduleAiIfNeeded() {
        val current = _uiState.value.game ?: return
        if (current.isGameOver) return
        val shouldAiAct = current.activePlayer.isAi ||
            (current.pendingWoundedPlacementTeams.isNotEmpty() && current.players.any { it.isAi && it.teamId != current.pendingWoundedPlacementTeams.first() })

        if (!shouldAiAct) return

        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            _uiState.update { it.copy(isAiThinking = true) }
            delay(480)
            var state = _uiState.value.game ?: return@launch
            var steps = 0
            while (!state.isGameOver && steps < 6) {
                val aiOwnsTurn = state.activePlayer.isAi ||
                    (state.pendingWoundedPlacementTeams.isNotEmpty() && state.players.any { it.isAi && it.teamId != state.pendingWoundedPlacementTeams.first() })
                if (!aiOwnsTurn) break
                state = AiCommander.executeNextStep(state)
                _uiState.update { it.copy(game = state) }
                steps++
                if (!state.isGameOver && state.activePlayer.isAi) {
                    delay(450)
                }
            }
            val finalState = _uiState.value.game
            _uiState.update {
                it.copy(
                    isAiThinking = false,
                    selectedStagedUnitId = finalState?.let { g -> g.stagedUnitsFor(g.activePlayer.id).firstOrNull()?.id }
                )
            }
        }
    }

    private inline fun updateGame(transform: (GameState) -> GameState) {
        _uiState.update { s ->
            val g = s.game ?: return@update s
            s.copy(game = transform(g))
        }
    }

    private companion object {
        const val TAG = "EntrenchedVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
