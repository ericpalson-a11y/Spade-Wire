package com.example.game

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.FactionCrimson
import com.example.ui.theme.FactionForest
import com.example.ui.theme.FactionHorizon
import com.example.ui.theme.FactionOchre

enum class TerrainType(
    val displayName: String,
    val coverModifier: Int,
    val baseMoveCost: Int,
    val isImpassable: Boolean = false,
    val exitPenalty: Int = 0,
    val summary: String
) {
    OPEN_GROUND("Open Ground", 0, 1, false, 0, "Standard ground. 1 MP to enter. Artillery creates Shell Hole."),
    TRENCH("Trench", 4, 1, false, 1, "+4 cover. 1 MP along; +1 MP to exit onto surface. Bends completely block artillery blast."),
    MG_NEST("Machine Gun Nest", 4, 1, false, 0, "+4 cover. Dead-end spur off a trench (no pass-through or trench chaining; stops trench blasts). 2d6/str fire. Neutral."),
    RUINS("Ruins", 3, 1, false, 0, "+3 cover. Day: Forward Observer (roll Windage before aiming within 6 hexes, -1 drift). Night: Listening Post (3 hexes)."),
    GREEN_THICKET("Green Thicket", 2, 1, false, 0, "+2 cover. Conceals squad until firing. Flips to Blasted Woods on shell hit."),
    BLASTED_WOODS("Blasted Woods", 1, 1, false, 0, "+1 cover. Degraded woods; no concealment. Shell hit creates Shell Hole."),
    SHELL_HOLE("Shell Hole", 2, 1, false, 1, "+2 cover. +1 MP to exit onto surface. Permanent artillery crater."),
    BRIDGE("Bridge", 1, 1, false, 0, "+1 cover. Spans Deep Water. Destroyed by artillery or sappers."),
    SHALLOW_WATER("Shallow Water", 0, 2, false, 0, "+1 MP to enter (2 total). Bank provides +1 cover. Shell turns to Deep."),
    DEEP_WATER("Deep Water", 0, 99, true, 0, "Impassable except via Bridge."),
    MINEFIELD("Minefield", 0, 99, true, 0, "Impassable. Disarm in Construction Phase (4 labor pts).");

    fun isExcavated(): Boolean = this == TRENCH || this == MG_NEST
    fun isDepressedForGas(): Boolean = this == TRENCH || this == SHELL_HOLE || this == MG_NEST
}

enum class ConstructionKind(val label: String) {
    BARBED_WIRE("Barbed Wire"),
    CLEAR_WIRE("Clear Wire"),
    MG_NEST("Machine Gun Nest"),
    DISARM_MINE("Disarm Minefield"),
    DEMOLISH_BRIDGE("Demolish Bridge")
}

data class ConstructionProgress(
    val kind: ConstructionKind,
    val laborAccumulated: Int,
    val startedByTeamId: Int
)

data class HexTile(
    val coord: HexCoord,
    val terrain: TerrainType = TerrainType.OPEN_GROUND,
    val hasBarbedWire: Boolean = false,
    val barbedWireOwnerTeamId: Int? = null,
    val construction: ConstructionProgress? = null,
    val isCentralStrategic: Boolean = false,
    val excavatedByTeamId: Int? = null,
    val isFloodedShallow: Boolean = false,
    val isFloodedDeep: Boolean = false,
    val sectorHqPlayerId: Int? = null,
    val sectorHqCapturedOrDestroyed: Boolean = false,
    val artillerySmokeCycle: Int? = null
)

enum class GameMode(val title: String, val subtitle: String, val is2v2: Boolean) {
    SOLO_VS_AI("1v1 vs Tactical AI", "Command 9 squads + Sniper against the AI Commander", false),
    PASS_AND_PLAY_1V1("1v1 Pass & Play", "Two commanders alternating on one device", false),
    TEAM_2V2_COOP("2v2 Team Battle", "4 commanders (5 squads each), shared team artillery & linked trenches", true)
}

enum class ScenarioType(val title: String, val badge: String, val summary: String) {
    STANDARD_ATTRITION(
        "War of Attrition",
        "Standard",
        "1 VP per remaining squad strength on board + 3 VP per central Ruin or Bridge occupied at Day 3 end."
    ),
    DOWNED_AIRMAN(
        "The Downed Airman",
        "Scenario 1",
        "Hold center Wreckage for 1 full Occupation Phase (+6 VP). Escort squad back to continuous trench (+4 VP)."
    ),
    RETRIEVING_WOUNDED(
        "Retrieving the Wounded",
        "Scenario 2",
        "At Day 3 Dawn, place opponent's Wounded Soldier in No Man's Land. Rescue & escort to trench (+6 VP)."
    ),
    ENDLESS_RAIN(
        "Endless Rain",
        "Scenario 3",
        "Day 2 floods Trenches & Shell Holes to Shallow Water (+1 MP). Day 3 turns Shell Holes to impassable Deep Water."
    ),
    SPANISH_FLU(
        "The Spanish Flu (1918)",
        "Scenario 4",
        "First hex each squad moves per phase costs +1 MP. At 00:00 Midnight, every squad loses 1 Str (Snipers roll 1d6; 1 dies)."
    ),
    SECTOR_HQ(
        "Sector HQ",
        "Scenario 5",
        "Place a free Sector HQ dugout by Day 1 Dusk (2+ hexes in). Capturing or shelling enemy HQ scores +6 VP & 8h Confusion."
    ),
    GAS_WARFARE(
        "Gas Warfare",
        "Scenario 6",
        "Once per Day, fire a Gas Shell (7-hex cloud drifting 1 hex/cycle with Prevailing Wind for 2 cycles). Gassed depressed hexes immobilize & add +1 to hit."
    )
}

enum class StagingAlignment(val label: String, val description: String) {
    OPPOSITE("Opposite Edges", "Full No Man's Land buildup across opposing fronts"),
    ANGLED("Angled Flanks", "Asymmetric flanking positions"),
    ADJACENT("Adjacent Edges", "Immediate close-quarters trench contact"),
    CROSSFIRE_2V2("Crossfire (2v2)", "Teammates take alternating edges around the sector")
}

enum class CycleSlot(
    val index: Int,
    val timeLabel: String,
    val nameLabel: String,
    val isDarkness: Boolean
) {
    DAWN_0800(0, "08:00", "Dawn", false),
    NOON_1200(1, "12:00", "Noon", false),
    DUSK_1600(2, "16:00", "Dusk", false),
    EVENING_2000(3, "20:00", "Evening", true),
    MIDNIGHT_0000(4, "00:00", "Midnight", true),
    PREDAWN_0400(5, "04:00", "Pre-dawn", true);

    val fullLabel: String get() = "$timeLabel $nameLabel"
}

enum class TurnPhase(val index: Int, val title: String, val shortTitle: String, val subtitle: String) {
    OCCUPATION(0, "Phase 1: Occupation", "Occupation", "Excavate trenches with sappers & move forces"),
    CONSTRUCTION(1, "Phase 2: Construction", "Construction", "Build MG Nests, string or clear Wire, disarm Mines"),
    ACTION(2, "Phase 3: Action", "Action", "Flares -> Artillery -> Small Arms & Snipers"),
    REDEPLOYMENT(3, "Phase 4: Redeployment", "Redeploy", "Exhausted movement & merge depleted squads")
}

/**
 * Official Rulebook Phase 3 Action resolution order: Flares -> Artillery -> Small Arms & Snipers.
 * Advancing to a later stage within a player's Action turn locks earlier stages for that turn.
 */
enum class ActionStage(val order: Int, val label: String) {
    FLARES(0, "Flares"),
    ARTILLERY(1, "Artillery"),
    SMALL_ARMS(2, "Small Arms & Snipers")
}

enum class ActionSubMode(val label: String) {
    INSPECT("Inspect"),
    EXCAVATE("Dig Trench"),
    FILL_TRENCH("Fill Trench"),
    MOVE("Move"),
    DEPLOY("Deploy"),
    CONSTRUCT_WIRE("Build Wire"),
    CLEAR_WIRE("Clear Wire"),
    CONSTRUCT_MG_NEST("Build MG Nest"),
    DISARM_MINE("Disarm Mine"),
    DEMOLISH_BRIDGE("Blow Bridge"),
    LAUNCH_FLARE("Launch Flare"),
    TARGET_ARTILLERY("Target Artillery"),
    TARGET_GAS_SHELL("Gas Shell"),
    FIRE_WEAPON("Open Fire"),
    MERGE_SQUAD("Merge Squads"),
    PLACE_WOUNDED("Place Wounded"),
    PLACE_SECTOR_HQ("Place Sector HQ")
}

data class PlayerConfig(
    val id: Int,
    val teamId: Int, // 0 = Team A, 1 = Team B
    val name: String,
    val factionTitle: String,
    val color: Color,
    val isAi: Boolean,
    val stagingEdge: BoardEdge,
    val rolledCornerPip: Int
)

data class UnitPiece(
    val id: String,
    val playerId: Int,
    val teamId: Int,
    val label: String,
    val isSniper: Boolean,
    val strength: Int, // 1..6 for squad, 1 for sniper
    val position: HexCoord? = null, // null = staged on perimeter edge
    val hasFiredThisCycle: Boolean = false,
    val hasConstructedThisCycle: Boolean = false,
    val isRevealed: Boolean = false, // Snipers & Green Thicket units stay hidden until firing / open-day move
    val carryingAirmanIntel: Boolean = false,
    val wreckageEnteredCycle: Int? = null,
    val escortingWoundedTeamId: Int? = null
)

data class FlareToken(
    val id: String,
    val teamId: Int,
    val position: HexCoord,
    val driftDirection: Int // 1..6 matching Prevailing Wind direction
)

data class GasCloudToken(
    val id: String,
    val teamId: Int,
    val center: HexCoord,
    val cyclesRemaining: Int = 2 // Drifts 1 hex/cycle in Prevailing Wind & dissipates after 2 Cycles
) {
    fun coveredHexes(): Set<HexCoord> =
        (listOf(center) + center.neighbors()).filter { it.isOnBoard() }.toSet()
}

data class WoundedToken(
    val teamId: Int,
    val position: HexCoord,
    val rescued: Boolean = false,
    val escortedByUnitId: String? = null
)

data class TeamResourcePool(
    val teamId: Int,
    val artilleryMarkers: Int = 1,
    val flaresRemaining: Int = 0,
    val bonusVp: Int = 0,
    val airmanRecovered: Boolean = false,
    val airmanEscorted: Boolean = false,
    val woundedRescued: Boolean = false
)

data class CombatLogEntry(
    val id: Int,
    val timestamp: String,
    val message: String,
    val isAlert: Boolean = false
)

sealed class DiceRollReport {
    abstract val title: String
    abstract val summary: String

    data class InitiativeRoll(
        override val title: String,
        override val summary: String,
        val rolls: List<Pair<String, Int>>
    ) : DiceRollReport()

    data class WindageDriftRoll(
        override val title: String,
        override val summary: String,
        val whiteDie: Int,
        val redDie1: Int,
        val redDie2: Int,
        val observerReduction: Int,
        val finalDrift: Int,
        val isFlare: Boolean
    ) : DiceRollReport()

    data class SmallArmsRoll(
        override val title: String,
        override val summary: String,
        val dice: List<Int>,
        val targetNumber: Int,
        val hits: Int,
        val isMgNest: Boolean
    ) : DiceRollReport()

    data class SniperRoll(
        override val title: String,
        override val summary: String,
        val die1: Int,
        val die2: Int,
        val targetNumber: Int,
        val hit: Boolean
    ) : DiceRollReport()
}

data class ScoreBreakdown(
    val teamId: Int,
    val teamName: String,
    val remainingStrengthVp: Int,
    val strategicGroundVp: Int,
    val scenarioBonusVp: Int
) {
    val totalVp: Int get() = remainingStrengthVp + strategicGroundVp + scenarioBonusVp
}

data class GameState(
    val mode: GameMode,
    val scenario: ScenarioType,
    val activeScenarios: Set<ScenarioType> = if (scenario == ScenarioType.STANDARD_ATTRITION) emptySet() else setOf(scenario),
    val players: List<PlayerConfig>,
    val tiles: Map<HexCoord, HexTile>,
    val units: List<UnitPiece>,
    val flares: List<FlareToken> = emptyList(),
    val gasClouds: List<GasCloudToken> = emptyList(),
    val prevailingWindDirection: Int = 1, // 1..6 rolled at 08:00 Dawn and 20:00 Evening
    val observerWindageDie: Int? = null, // Forward Observer pre-aim Windage die (1..6) for current Action turn
    val gasShellUsedDayByPlayer: Map<Int, Int> = emptyMap(), // Scenario 6: 1 Gas Shell per 24h Day per player
    val pendingSmallArmsDamage: Map<String, Int> = emptyMap(), // Simultaneous Small Arms / MG / Sniper hits queued until Action Phase ends
    val teamPools: Map<Int, TeamResourcePool>,
    val day: Int = 1, // 1..3
    val cycleIndex: Int = 0, // 0..17 (18 Cycles total)
    val phase: TurnPhase = TurnPhase.OCCUPATION,
    val turnOrderIndices: List<Int> = listOf(0, 1),
    val activeOrderSlot: Int = 0, // index into turnOrderIndices
    val remainingMp: Int = 12,
    val remainingExcavations: Int = 3,
    val excavationsUsedThisTurn: Int = 0,
    val selectedHex: HexCoord? = null,
    val selectedUnitId: String? = null,
    val subMode: ActionSubMode = ActionSubMode.INSPECT,
    val actionStage: ActionStage = ActionStage.FLARES,
    val pendingArtilleryTargets: List<HexCoord> = emptyList(),
    val artilleryFiredByTeamThisCycle: Set<Int> = emptySet(),
    val wreckageHex: HexCoord? = null,
    val wreckageRecovered: Boolean = false,
    val woundedTokens: Map<Int, WoundedToken> = emptyMap(), // key = teamId of wounded soldier
    val pendingWoundedPlacementTeams: List<Int> = emptyList(), // teams whose opponent still needs to place them
    val movedUnitIdsThisPhase: Set<String> = emptySet(), // Scenario 4: Spanish Flu first-hex fatigue tracking
    val confusedUntilCycleByPlayer: Map<Int, Int> = emptyMap(), // Scenario 5: Sector HQ 8-hour Confusion
    val truceActive: Boolean = false,
    val isGameOver: Boolean = false,
    val gameOverReason: String = "",
    val winnerTeamIdOverride: Int? = null,
    val lastDiceRoll: DiceRollReport? = null,
    val lastBlastHexes: Set<HexCoord> = emptySet(),
    val combatLog: List<CombatLogEntry> = emptyList(),
    val nextLogId: Int = 1
) {
    val currentCycleSlot: CycleSlot get() = CycleSlot.entries[cycleIndex % 6]
    val isDarkness: Boolean get() = currentCycleSlot.isDarkness
    val activePlayerIndex: Int get() = turnOrderIndices[activeOrderSlot.coerceIn(turnOrderIndices.indices)]
    val activePlayer: PlayerConfig get() = players[activePlayerIndex]
    val activeTeamPool: TeamResourcePool get() = teamPools.getValue(activePlayer.teamId)
    val maxExcavationsPerTurn: Int get() = if (mode.is2v2) 3 else 6
    val currentExcavationAllowance: Int get() = RulesEngine.excavationAllowanceForPlayer(this, activePlayer.id)
    val maxOccupationMp: Int get() = if (mode.is2v2) 6 else 12
    val maxRedeployMp: Int get() = if (mode.is2v2) 3 else 6

    fun hasScenario(type: ScenarioType): Boolean =
        type == scenario || type in activeScenarios

    fun activeScenarioSummary(): String {
        val variants = (activeScenarios + scenario).filter { it != ScenarioType.STANDARD_ATTRITION }.sortedBy { it.ordinal }
        return if (variants.isEmpty()) ScenarioType.STANDARD_ATTRITION.title else variants.joinToString(" + ") { it.title }
    }

    fun canUseGasShellToday(playerId: Int): Boolean =
        hasScenario(ScenarioType.GAS_WARFARE) && (gasShellUsedDayByPlayer[playerId] ?: 0) < day

    fun isPlayerConfused(playerId: Int): Boolean =
        (confusedUntilCycleByPlayer[playerId] ?: -1) > cycleIndex

    fun playerHasSectorHq(playerId: Int): Boolean =
        tiles.values.any { it.sectorHqPlayerId == playerId }

    fun unitAt(coord: HexCoord): UnitPiece? = units.firstOrNull { it.position == coord }

    fun stagedUnitsFor(playerId: Int): List<UnitPiece> =
        units.filter { it.playerId == playerId && it.position == null }

    fun selectedUnit(): UnitPiece? =
        selectedUnitId?.let { id -> units.firstOrNull { it.id == id } }

    fun teamName(teamId: Int): String = if (mode.is2v2) {
        if (teamId == 0) "Allied Corps (Team A)" else "Central Corps (Team B)"
    } else {
        players.firstOrNull { it.teamId == teamId }?.name ?: "Force ${teamId + 1}"
    }

    fun factionColors(): List<Color> = listOf(FactionOchre, FactionHorizon, FactionCrimson, FactionForest)
}

/**
 * Staged battlefield order waiting for explicit player confirmation via the Confirm button,
 * preventing accidental movement, excavation, construction, or firing taps.
 */
sealed class PendingBattleAction {
    abstract val targetHex: HexCoord
    abstract val sourceHex: HexCoord?
    abstract val title: String
    abstract val detail: String
    abstract val isCombatOrHazardous: Boolean

    data class Excavate(
        override val targetHex: HexCoord,
        val remainingAfter: Int
    ) : PendingBattleAction() {
        override val sourceHex: HexCoord? = null
        override val title: String = "EXCAVATE TRENCH"
        override val detail: String = "Dig at ${targetHex.toShortLabel()} · $remainingAfter dig${if (remainingAfter == 1) "" else "s"} left after"
        override val isCombatOrHazardous: Boolean = false
    }

    data class Deploy(
        val unitId: String,
        val unitLabel: String,
        override val targetHex: HexCoord,
        val mpCost: Int
    ) : PendingBattleAction() {
        override val sourceHex: HexCoord? = null
        override val title: String = "DEPLOY $unitLabel"
        override val detail: String = "Enter sector at ${targetHex.toShortLabel()} (-$mpCost MP)"
        override val isCombatOrHazardous: Boolean = false
    }

    data class Move(
        val unitId: String,
        val unitLabel: String,
        override val sourceHex: HexCoord,
        override val targetHex: HexCoord,
        val mpCost: Int,
        val terrainName: String
    ) : PendingBattleAction() {
        override val title: String = "MOVE $unitLabel"
        override val detail: String = "${sourceHex.toShortLabel()} → ${targetHex.toShortLabel()} ($terrainName, -$mpCost MP)"
        override val isCombatOrHazardous: Boolean = false
    }

    data class Construct(
        val unitId: String,
        val unitLabel: String,
        override val sourceHex: HexCoord,
        override val targetHex: HexCoord,
        val kind: ConstructionKind,
        val laborNote: String
    ) : PendingBattleAction() {
        override val title: String = kind.label.uppercase()
        override val detail: String = "$unitLabel at ${targetHex.toShortLabel()} · $laborNote"
        override val isCombatOrHazardous: Boolean = kind == ConstructionKind.DEMOLISH_BRIDGE
    }

    data class LaunchFlare(
        override val targetHex: HexCoord,
        val flaresLeftAfter: Int
    ) : PendingBattleAction() {
        override val sourceHex: HexCoord? = null
        override val title: String = "LAUNCH FLARE"
        override val detail: String = "Target ${targetHex.toShortLabel()} (13-hex star + drift) · $flaresLeftAfter left after"
        override val isCombatOrHazardous: Boolean = true
    }

    data class FireWeapon(
        val attackerId: String,
        val attackerLabel: String,
        override val sourceHex: HexCoord,
        override val targetHex: HexCoord,
        val targetLabel: String,
        val threshold: Int,
        val diceSummary: String
    ) : PendingBattleAction() {
        override val title: String = "OPEN FIRE · $attackerLabel"
        override val detail: String = "$diceSummary vs $targetLabel (${targetHex.toShortLabel()}) · Need $threshold+"
        override val isCombatOrHazardous: Boolean = true
    }

    data class Merge(
        val sourceId: String,
        val sourceLabel: String,
        override val sourceHex: HexCoord,
        override val targetHex: HexCoord,
        val targetLabel: String,
        val resultStrength: Int
    ) : PendingBattleAction() {
        override val title: String = "MERGE SQUADS"
        override val detail: String = "Combine $sourceLabel into $targetLabel → Str $resultStrength/6"
        override val isCombatOrHazardous: Boolean = false
    }

    data class FillTrench(
        override val targetHex: HexCoord,
        val remainingAfter: Int
    ) : PendingBattleAction() {
        override val sourceHex: HexCoord? = null
        override val title: String = "FILL IN TRENCH"
        override val detail: String = "Replace trench at ${targetHex.toShortLabel()} with open ground · $remainingAfter dig${if (remainingAfter == 1) "" else "s"} left after"
        override val isCombatOrHazardous: Boolean = false
    }

    data class PlaceWounded(
        override val targetHex: HexCoord,
        val teamName: String
    ) : PendingBattleAction() {
        override val sourceHex: HexCoord? = null
        override val title: String = "PLACE WOUNDED SOLDIER"
        override val detail: String = "Place $teamName wounded token at ${targetHex.toShortLabel()}"
        override val isCombatOrHazardous: Boolean = false
    }

    data class PlaceSectorHq(
        override val targetHex: HexCoord,
        val playerName: String
    ) : PendingBattleAction() {
        override val sourceHex: HexCoord? = null
        override val title: String = "CONSTRUCT SECTOR HQ"
        override val detail: String = "Free dugout for $playerName at ${targetHex.toShortLabel()} (Ruin marker)"
        override val isCombatOrHazardous: Boolean = false
    }
}
