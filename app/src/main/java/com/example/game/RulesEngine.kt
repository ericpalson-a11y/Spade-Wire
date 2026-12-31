package com.example.game

import com.example.ui.theme.FactionCrimson
import com.example.ui.theme.FactionForest
import com.example.ui.theme.FactionHorizon
import com.example.ui.theme.FactionOchre
import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

object RulesEngine {

    fun createNewGame(
        mode: GameMode,
        scenario: ScenarioType,
        alignment: StagingAlignment,
        customTiles: Map<HexCoord, HexTile>,
        player1Name: String = "Allied Command",
        player2Name: String = "Central Command",
        team2v2AiSeats: Set<Int> = setOf(1, 2, 3),
        forcedPlayer1Edge: BoardEdge? = null,
        forcedPlayer2Edge: BoardEdge? = null,
        activeScenarios: Set<ScenarioType> = if (scenario == ScenarioType.STANDARD_ATTRITION) emptySet() else setOf(scenario),
        rng: Random = Random.Default
    ): GameState {
        val effectiveScenarios = (activeScenarios + scenario)
            .filter { it != ScenarioType.STANDARD_ATTRITION }
            .toSet()
        val primaryScenario = effectiveScenarios.minByOrNull { it.ordinal } ?: ScenarioType.STANDARD_ATTRITION

        val tiles = customTiles.toMutableMap()
        val center = HexCoord(0, 0)
        if (ScenarioType.DOWNED_AIRMAN in effectiveScenarios) {
            val centerTile = tiles[center]
            if (centerTile == null || centerTile.terrain.isImpassable) {
                tiles[center] = HexTile(coord = center, terrain = TerrainType.SHELL_HOLE)
            }
        }

        // Roll corner pips (1–6) and establish staging edges per Section 2.2, 6 & 7
        val p1Corner = rng.nextInt(1, 7)
        val p2Corner = rng.nextInt(1, 7)

        val players = if (!mode.is2v2) {
            val p1Edge = forcedPlayer1Edge ?: BoardEdge.SOUTH
            val p2Edge = forcedPlayer2Edge ?: when (alignment) {
                StagingAlignment.OPPOSITE, StagingAlignment.CROSSFIRE_2V2 -> p1Edge.opposite()
                StagingAlignment.ANGLED -> p1Edge.nextClockwise().nextClockwise()
                StagingAlignment.ADJACENT -> p1Edge.nextClockwise()
            }
            listOf(
                PlayerConfig(
                    id = 0,
                    teamId = 0,
                    name = player1Name,
                    factionTitle = "1st Company (Ochre)",
                    color = FactionOchre,
                    isAi = false,
                    stagingEdge = p1Edge,
                    rolledCornerPip = p1Corner
                ),
                PlayerConfig(
                    id = 1,
                    teamId = 1,
                    name = if (mode == GameMode.SOLO_VS_AI) "Field Marshal AI" else player2Name,
                    factionTitle = "2nd Company (Horizon)",
                    color = FactionHorizon,
                    isAi = mode == GameMode.SOLO_VS_AI,
                    stagingEdge = p2Edge,
                    rolledCornerPip = p2Corner
                )
            )
        } else {
            val edges = if (alignment == StagingAlignment.CROSSFIRE_2V2) {
                listOf(BoardEdge.SOUTH, BoardEdge.SOUTH_EAST, BoardEdge.NORTH, BoardEdge.NORTH_WEST)
            } else {
                // Continuous Front: Team A takes South + South-West, Team B takes North + North-East
                listOf(BoardEdge.SOUTH, BoardEdge.NORTH, BoardEdge.SOUTH_WEST, BoardEdge.NORTH_EAST)
            }
            listOf(
                PlayerConfig(0, 0, "Allied Alpha", "Team A · Ochre", FactionOchre, 0 in team2v2AiSeats, edges[0], p1Corner),
                PlayerConfig(1, 1, "Central Alpha", "Team B · Horizon", FactionHorizon, 1 in team2v2AiSeats, edges[1], p2Corner),
                PlayerConfig(2, 0, "Allied Bravo", "Team A · Crimson", FactionCrimson, 2 in team2v2AiSeats, edges[2], rng.nextInt(1, 7)),
                PlayerConfig(3, 1, "Central Bravo", "Team B · Forest", FactionForest, 3 in team2v2AiSeats, edges[3], rng.nextInt(1, 7))
            )
        }

        val squadsPerPlayer = if (mode.is2v2) 5 else 9
        val units = buildList {
            for (p in players) {
                for (i in 1..squadsPerPlayer) {
                    add(
                        UnitPiece(
                            id = "p${p.id}_sq$i",
                            playerId = p.id,
                            teamId = p.teamId,
                            label = "Sq-$i",
                            isSniper = false,
                            strength = 6,
                            position = null
                        )
                    )
                }
                add(
                    UnitPiece(
                        id = "p${p.id}_sniper",
                        playerId = p.id,
                        teamId = p.teamId,
                        label = "Sniper",
                        isSniper = true,
                        strength = 1,
                        position = null,
                        isRevealed = false
                    )
                )
            }
        }

        // Day 1 initiative roll
        val (turnOrder, initReport) = rollDayInitiative(players, 1, rng)
        val teamPools = mapOf(
            0 to TeamResourcePool(teamId = 0, artilleryMarkers = 1, flaresRemaining = 0),
            1 to TeamResourcePool(teamId = 1, artilleryMarkers = 1, flaresRemaining = 0)
        )

        // Spade & Wire Rulebook Section 3 & 6: Cycle 1 initial allotment is 3 excavations (2 per player in 2v2)
        val initialDigs = if (mode.is2v2) 2 else 3
        val initialWind = rng.nextInt(1, 7)
        val initialState = GameState(
            mode = mode,
            scenario = primaryScenario,
            activeScenarios = effectiveScenarios,
            players = players,
            tiles = tiles,
            units = units,
            prevailingWindDirection = initialWind,
            teamPools = teamPools,
            day = 1,
            cycleIndex = 0,
            phase = TurnPhase.OCCUPATION,
            turnOrderIndices = turnOrder,
            activeOrderSlot = 0,
            remainingMp = if (mode.is2v2) 6 else 12,
            remainingExcavations = initialDigs,
            excavationsUsedThisTurn = 0,
            subMode = ActionSubMode.EXCAVATE,
            actionStage = ActionStage.FLARES,
            wreckageHex = if (ScenarioType.DOWNED_AIRMAN in effectiveScenarios) center else null,
            lastDiceRoll = initReport
        )

        val scenarioNotes = buildList {
            if (ScenarioType.ENDLESS_RAIN in effectiveScenarios) {
                add("Rain intensifies on Day 2 (Shallow Water) & Day 3 (Deep Shell Holes).")
            }
            if (ScenarioType.SPANISH_FLU in effectiveScenarios) {
                add("Influenza active: +1 MP first-hex fatigue & Midnight attrition.")
            }
            if (ScenarioType.SECTOR_HQ in effectiveScenarios) {
                add("Construct each Sector HQ dugout (free action) by Day 1 Dusk (Cycle 3).")
            }
            if (ScenarioType.GAS_WARFARE in effectiveScenarios) {
                add("Gas Warfare active (1 Gas Shell/Day; Dawn Wind Pip $initialWind ${HexMath.directionNameForPip(initialWind)}).")
            }
        }.joinToString(" ")
        val suffix = if (scenarioNotes.isNotEmpty()) " $scenarioNotes" else ""
        return initialState.appendLog(
            "Operation commenced (${initialState.activeScenarioSummary()}). ${initReport.summary}$suffix",
            isAlert = true
        )
    }

    fun rollDayInitiative(
        players: List<PlayerConfig>,
        day: Int,
        rng: Random = Random.Default
    ): Pair<List<Int>, DiceRollReport.InitiativeRoll> {
        var rollA = rng.nextInt(1, 7)
        var rollB = rng.nextInt(1, 7)
        while (rollA == rollB) {
            rollA = rng.nextInt(1, 7)
            rollB = rng.nextInt(1, 7)
        }
        val teamAFirst = rollA > rollB
        val order = if (players.size == 2) {
            if (teamAFirst) listOf(0, 1) else listOf(1, 0)
        } else {
            // Alternating around the table: Team A P1 -> Team B P1 -> Team A P2 -> Team B P2
            if (teamAFirst) listOf(0, 1, 2, 3) else listOf(1, 0, 3, 2)
        }
        val winnerName = if (teamAFirst) players.first { it.teamId == 0 }.name else players.first { it.teamId == 1 }.name
        val report = DiceRollReport.InitiativeRoll(
            title = "Day $day Initiative Roll",
            summary = "Team A rolled $rollA vs Team B rolled $rollB — $winnerName acts first today.",
            rolls = listOf("Team A" to rollA, "Team B" to rollB)
        )
        return order to report
    }

    // -------------------------------------------------------------------------
    // CONTINUOUS TRENCH NETWORK & EXCAVATION (PHASE 1)
    // -------------------------------------------------------------------------

    /**
     * All staging edge hexes usable by this team (in 2v2, teammates may link networks
     * and trace continuity back to either teammate's staging edge).
     */
    fun teamStagingEdgeHexes(state: GameState, teamId: Int): Set<HexCoord> =
        state.players
            .filter { it.teamId == teamId }
            .flatMap { HexMath.edgeHexSet(it.stagingEdge) }
            .toSet()

    /**
     * BFS of continuous unoccupied or friendly-occupied TRENCH hexes tracing back
     * to any staging edge of [teamId].
     * Official Rulebook p.4: Machine Gun Nests are dead-end spurs and do NOT count
     * as trench hexes for trench continuity or further excavation.
     */
    fun continuousFriendlyTrenches(state: GameState, teamId: Int): Set<HexCoord> {
        val edgeHexes = teamStagingEdgeHexes(state, teamId)
        val visited = mutableSetOf<HexCoord>()
        val queue = ArrayDeque<HexCoord>()

        for (edgeCoord in edgeHexes) {
            val tile = state.tiles[edgeCoord] ?: continue
            val occupant = state.unitAt(edgeCoord)
            if (tile.terrain == TerrainType.TRENCH && (occupant == null || occupant.teamId == teamId)) {
                visited.add(edgeCoord)
                queue.add(edgeCoord)
            }
        }

        while (queue.isNotEmpty()) {
            val curr = queue.removeFirst()
            for (n in curr.neighbors()) {
                if (n in visited) continue
                val tile = state.tiles[n] ?: continue
                val occupant = state.unitAt(n)
                if (tile.terrain == TerrainType.TRENCH && (occupant == null || occupant.teamId == teamId)) {
                    visited.add(n)
                    queue.add(n)
                }
            }
        }
        return visited
    }

    /**
     * Spade & Wire Rulebook Section 3.1 & 6 Excavation Allowance:
     * - Cycle 1: 3 initial excavations (2 per player in 2v2) to break ground and allow deployment.
     * - Cycle 2+: Total Fielded Squad Strength ÷ 10 (rounded down, minimum 1 if at least one squad is fielded).
     */
    fun excavationAllowanceForPlayer(state: GameState, playerId: Int): Int {
        if (state.cycleIndex == 0) {
            return if (state.mode.is2v2) 2 else 3
        }
        val fieldedSquads = state.units.filter { it.playerId == playerId && !it.isSniper && it.position != null }
        if (fieldedSquads.isEmpty()) return 0
        val totalStrength = fieldedSquads.sumOf { it.strength }
        return max(1, totalStrength / 10)
    }

    /**
     * Spade & Wire Section 3.1 Trench Geometry (No Carpeting):
     * No trench hex—neither a newly excavated hex nor any existing trench hex it touches—may ever be
     * adjacent to more than 3 other trench hexes. (MG Nests do not count as trench hexes.)
     */
    fun violatesTrenchGeometry(state: GameState, candidate: HexCoord): Boolean {
        val adjacentTrenches = candidate.neighbors().filter { state.tiles[it]?.terrain == TerrainType.TRENCH }
        if (adjacentTrenches.size > 3) return true
        for (existing in adjacentTrenches) {
            val existingNeighborCount = existing.neighbors().count { state.tiles[it]?.terrain == TerrainType.TRENCH }
            if (existingNeighborCount + 1 > 3) return true
        }
        return false
    }

    /**
     * Spade & Wire Phase 1 Excavation (Sappers):
     * - Must trace a continuous chain of unoccupied or friendly-occupied trench hexes back to your staging edge.
     * - Sappers may dig up to and directly under friendly squads, but CANNOT dig under or adjacent to an
     *   enemy squad or an enemy trench.
     * - Must obey Trench Geometry (No Carpeting): no trench hex may touch > 3 other trench hexes.
     */
    fun validExcavationHexes(state: GameState, player: PlayerConfig): Set<HexCoord> {
        if (state.phase != TurnPhase.OCCUPATION || state.remainingExcavations <= 0) return emptySet()
        val stagingEdges = teamStagingEdgeHexes(state, player.teamId)
        val connectedTrenches = continuousFriendlyTrenches(state, player.teamId)
        val enemyPositions = state.units
            .filter { it.teamId != player.teamId && it.position != null }
            .mapNotNull { it.position }
            .toSet()
        val enemyTrenches = state.tiles.values
            .filter { it.terrain == TerrainType.TRENCH && it.excavatedByTeamId != null && it.excavatedByTeamId != player.teamId }
            .map { it.coord }
            .toSet()

        val candidates = mutableSetOf<HexCoord>()
        candidates.addAll(stagingEdges)
        for (trench in connectedTrenches) {
            candidates.addAll(trench.neighbors())
        }

        return candidates.filter { coord ->
            val tile = state.tiles[coord] ?: return@filter false
            val diggableTerrain = tile.terrain == TerrainType.OPEN_GROUND ||
                tile.terrain == TerrainType.SHELL_HOLE ||
                tile.terrain == TerrainType.BLASTED_WOODS ||
                tile.terrain == TerrainType.GREEN_THICKET
            if (!diggableTerrain) return@filter false
            if (tile.isFloodedDeep) return@filter false
            if (tile.sectorHqPlayerId != null) return@filter false
            if (coord in enemyPositions || coord.neighbors().any { it in enemyPositions }) return@filter false
            if (coord in enemyTrenches || coord.neighbors().any { it in enemyTrenches }) return@filter false
            if (violatesTrenchGeometry(state, coord)) return@filter false
            // Cannot excavate directly under unrecovered Wreckage token
            if (coord == state.wreckageHex && !state.wreckageRecovered) return@filter false
            true
        }.toSet()
    }

    fun excavateHex(state: GameState, coord: HexCoord): GameState {
        val player = state.activePlayer
        if (coord !in validExcavationHexes(state, player)) return state
        val oldTile = state.tiles[coord] ?: return state
        val floodedOnDig = state.hasScenario(ScenarioType.ENDLESS_RAIN) && state.day >= 2
        val updatedTiles = state.tiles.toMutableMap()
        updatedTiles[coord] = oldTile.copy(
            terrain = TerrainType.TRENCH,
            hasBarbedWire = false,
            barbedWireOwnerTeamId = null,
            construction = null,
            excavatedByTeamId = player.teamId,
            isFloodedShallow = floodedOnDig,
            isFloodedDeep = false
        )
        val newUsed = state.excavationsUsedThisTurn + 1
        val remaining = (state.remainingExcavations - 1).coerceAtLeast(0)
        val floodNote = if (floodedOnDig) " (flooded Shallow Water)" else ""
        return state.copy(
            tiles = updatedTiles,
            excavationsUsedThisTurn = newUsed,
            remainingExcavations = remaining,
            selectedHex = coord
        ).appendLog("${player.name} sappers excavated trench at ${coord.toShortLabel()}$floodNote.")
            .checkScenarioEscortCompletions()
    }

    /**
     * Spade & Wire Section 3.1 Filling In Trenches:
     * Spend an excavation opportunity to fill in an unwanted trench hex back to Open Ground,
     * subject to standard sapper restrictions (cannot fill under or adjacent to an enemy squad).
     */
    fun validFillTrenchHexes(state: GameState, player: PlayerConfig): Set<HexCoord> {
        if (state.phase != TurnPhase.OCCUPATION || state.remainingExcavations <= 0) return emptySet()
        val connectedTrenches = continuousFriendlyTrenches(state, player.teamId)
        val enemyPositions = state.units
            .filter { it.teamId != player.teamId && it.position != null }
            .mapNotNull { it.position }
            .toSet()

        return connectedTrenches.filter { coord ->
            val tile = state.tiles[coord] ?: return@filter false
            if (tile.terrain != TerrainType.TRENCH) return@filter false
            if (tile.excavatedByTeamId != null && tile.excavatedByTeamId != player.teamId) return@filter false
            if (coord in enemyPositions || coord.neighbors().any { it in enemyPositions }) return@filter false
            true
        }.toSet()
    }

    fun fillTrenchHex(state: GameState, coord: HexCoord): GameState {
        val player = state.activePlayer
        if (coord !in validFillTrenchHexes(state, player)) return state
        val oldTile = state.tiles[coord] ?: return state
        val updatedTiles = state.tiles.toMutableMap()
        updatedTiles[coord] = oldTile.copy(
            terrain = TerrainType.OPEN_GROUND,
            hasBarbedWire = false,
            barbedWireOwnerTeamId = null,
            construction = null,
            excavatedByTeamId = null,
            isFloodedShallow = false,
            isFloodedDeep = false
        )
        val newUsed = state.excavationsUsedThisTurn + 1
        val remaining = (state.remainingExcavations - 1).coerceAtLeast(0)
        return state.copy(
            tiles = updatedTiles,
            excavationsUsedThisTurn = newUsed,
            remainingExcavations = remaining,
            selectedHex = coord
        ).appendLog("${player.name} sappers filled in trench at ${coord.toShortLabel()}.")
    }

    // -------------------------------------------------------------------------
    // SCENARIO 5: SECTOR HQ PLACEMENT (FREE ACTION BY DAY 1 DUSK / CYCLE 3)
    // -------------------------------------------------------------------------

    fun validSectorHqHexes(state: GameState, player: PlayerConfig): Set<HexCoord> {
        if (!state.hasScenario(ScenarioType.SECTOR_HQ)) return emptySet()
        if (state.cycleIndex > 2) return emptySet() // Must be built by 16:00 Dusk of Day 1 (end of Cycle 3)
        if (state.playerHasSectorHq(player.id)) return emptySet()
        val stagingEdges = HexMath.edgeHexSet(player.stagingEdge)
        val friendlyTrenches = continuousFriendlyTrenches(state, player.teamId)
        if (friendlyTrenches.isEmpty()) return emptySet()

        val candidates = friendlyTrenches.flatMap { it.neighbors() }.toSet()
        return candidates.filter { coord ->
            val tile = state.tiles[coord] ?: return@filter false
            val validTerrain = tile.terrain == TerrainType.OPEN_GROUND ||
                tile.terrain == TerrainType.RUINS ||
                tile.terrain == TerrainType.SHELL_HOLE ||
                tile.terrain == TerrainType.GREEN_THICKET ||
                tile.terrain == TerrainType.BLASTED_WOODS
            if (!validTerrain || tile.isFloodedDeep) return@filter false
            if (tile.sectorHqPlayerId != null) return@filter false
            val occupant = state.unitAt(coord)
            if (occupant != null && occupant.teamId != player.teamId) return@filter false
            val distFromStagingEdge = stagingEdges.minOfOrNull { it.distanceTo(coord) } ?: 0
            distFromStagingEdge >= 2
        }.toSet()
    }

    fun placeSectorHq(state: GameState, coord: HexCoord): GameState {
        val player = state.activePlayer
        if (coord !in validSectorHqHexes(state, player)) return state
        val oldTile = state.tiles[coord] ?: return state
        val updatedTiles = state.tiles.toMutableMap()
        updatedTiles[coord] = oldTile.copy(
            terrain = TerrainType.RUINS,
            hasBarbedWire = false,
            barbedWireOwnerTeamId = null,
            construction = null,
            sectorHqPlayerId = player.id,
            sectorHqCapturedOrDestroyed = false
        )
        return state.copy(
            tiles = updatedTiles,
            selectedHex = coord,
            subMode = defaultSubModeFor(state.phase, state.isDarkness)
        ).appendLog("${player.name} constructed Sector HQ dugout at ${coord.toShortLabel()} (free action).", isAlert = true)
    }

    // -------------------------------------------------------------------------
    // MOVEMENT & DEPLOYMENT (PHASE 1 & PHASE 4)
    // -------------------------------------------------------------------------

    fun stepMoveCost(state: GameState, unit: UnitPiece, from: HexCoord, to: HexCoord): Int? {
        val fromTile = state.tiles[from] ?: return null
        val toTile = state.tiles[to] ?: return null
        if (toTile.terrain.isImpassable || toTile.isFloodedDeep) return null
        if (state.unitAt(to) != null) return null

        // Scenario 5: Active enemy Sector HQ can only be entered/captured by a squad assaulting from an adjacent trench
        val hqOwnerId = toTile.sectorHqPlayerId
        if (hqOwnerId != null && !toTile.sectorHqCapturedOrDestroyed) {
            val hqOwnerTeamId = state.players.firstOrNull { it.id == hqOwnerId }?.teamId
            if (hqOwnerTeamId != null && unit.teamId != hqOwnerTeamId) {
                if (unit.isSniper || fromTile.terrain != TerrainType.TRENCH) return null
            }
        }

        var cost = toTile.terrain.baseMoveCost
        // Scenario 3 (Endless Rain): Entering or moving along flooded Trench or Shell Hole costs +1 MP (2 MP total)
        if (toTile.isFloodedShallow && (toTile.terrain == TerrainType.TRENCH || toTile.terrain == TerrainType.SHELL_HOLE)) {
            cost += 1
        }
        // Climbing out of trench or shell hole onto non-excavated surface ground costs +1 MP
        if (fromTile.terrain.exitPenalty > 0 && !toTile.terrain.isExcavated()) {
            cost += fromTile.terrain.exitPenalty
        }
        // Entering or crossing Barbed Wire costs +2 MP
        if (toTile.hasBarbedWire) {
            cost += 2
        }
        // Scenario 2 Wounded Escort adds +1 MP per hex
        if (unit.escortingWoundedTeamId != null) {
            cost += 1
        }
        return cost
    }

    fun deployCost(state: GameState, target: HexCoord, unit: UnitPiece? = null): Int? {
        val tile = state.tiles[target] ?: return null
        if (tile.terrain.isImpassable || tile.isFloodedDeep) return null
        if (state.unitAt(target) != null) return null
        var cost = tile.terrain.baseMoveCost + if (tile.hasBarbedWire) 2 else 0
        if (tile.isFloodedShallow && (tile.terrain == TerrainType.TRENCH || tile.terrain == TerrainType.SHELL_HOLE)) {
            cost += 1
        }
        if (state.hasScenario(ScenarioType.SPANISH_FLU) && unit != null && !unit.isSniper && unit.id !in state.movedUnitIdsThisPhase) {
            cost += 1
        }
        return cost
    }

    fun validDeployHexes(state: GameState, player: PlayerConfig, unit: UnitPiece? = null): Map<HexCoord, Int> {
        if (state.phase != TurnPhase.OCCUPATION && state.phase != TurnPhase.REDEPLOYMENT) return emptyMap()
        if (state.isPlayerConfused(player.id)) return emptyMap()
        val staged = state.stagedUnitsFor(player.id)
        if (staged.isEmpty()) return emptyMap()
        val effectiveUnit = unit ?: staged.firstOrNull { it.id == state.selectedUnitId } ?: staged.first()
        val result = mutableMapOf<HexCoord, Int>()
        for (coord in HexMath.edgeHexSet(player.stagingEdge)) {
            val cost = deployCost(state, coord, effectiveUnit) ?: continue
            if (cost <= state.remainingMp) {
                result[coord] = cost
            }
        }
        return result
    }

    /**
     * Dijkstra search returning all reachable hexes and their minimal MP cost within [state.remainingMp].
     * Enforces:
     * - Scenario 6 (Gas Warfare): Squads in gassed depressed terrain are immobilized.
     * - Dead-End MG Nests (p.4, p.7): Squads may enter or exit an MG Nest, never pass through it.
     */
    fun reachableHexes(state: GameState, unit: UnitPiece): Map<HexCoord, Int> {
        val start = unit.position ?: return emptyMap()
        if (state.phase != TurnPhase.OCCUPATION && state.phase != TurnPhase.REDEPLOYMENT) return emptyMap()
        if (state.isPlayerConfused(unit.playerId)) return emptyMap()
        if (isUnitGassed(state, unit)) return emptyMap()
        if (state.remainingMp <= 0) return emptyMap()

        val firstHexTax = if (state.hasScenario(ScenarioType.SPANISH_FLU) && !unit.isSniper && unit.id !in state.movedUnitIdsThisPhase) 1 else 0
        val dist = mutableMapOf<HexCoord, Int>()
        val pq = PriorityQueue<Pair<HexCoord, Int>>(compareBy { it.second })
        dist[start] = 0
        pq.add(start to 0)

        while (pq.isNotEmpty()) {
            val (curr, currCost) = pq.poll() ?: break
            if (currCost > (dist[curr] ?: Int.MAX_VALUE)) continue
            // Official Rulebook p.4: Machine Gun Nests are dead-end spurs (cannot move through to another hex)
            if (curr != start && state.tiles[curr]?.terrain == TerrainType.MG_NEST) continue
            for (next in curr.neighbors()) {
                val step = stepMoveCost(state, unit, curr, next) ?: continue
                val tax = if (curr == start) firstHexTax else 0
                val newCost = currCost + step + tax
                if (newCost <= state.remainingMp && newCost < (dist[next] ?: Int.MAX_VALUE)) {
                    dist[next] = newCost
                    pq.add(next to newCost)
                }
            }
        }
        dist.remove(start)
        return dist
    }

    /** Compute step-by-step path for moving (needed so escorted Wounded Soldier trails adjacent hex). */
    private fun findPath(state: GameState, unit: UnitPiece, destination: HexCoord): List<HexCoord>? {
        val start = unit.position ?: return null
        val firstHexTax = if (state.hasScenario(ScenarioType.SPANISH_FLU) && !unit.isSniper && unit.id !in state.movedUnitIdsThisPhase) 1 else 0
        val dist = mutableMapOf(start to 0)
        val prev = mutableMapOf<HexCoord, HexCoord>()
        val pq = PriorityQueue<Pair<HexCoord, Int>>(compareBy { it.second })
        pq.add(start to 0)

        while (pq.isNotEmpty()) {
            val (curr, currCost) = pq.poll() ?: break
            if (curr == destination) break
            if (currCost > (dist[curr] ?: Int.MAX_VALUE)) continue
            if (curr != start && state.tiles[curr]?.terrain == TerrainType.MG_NEST) continue
            for (next in curr.neighbors()) {
                val step = stepMoveCost(state, unit, curr, next) ?: continue
                val tax = if (curr == start) firstHexTax else 0
                val newCost = currCost + step + tax
                if (newCost <= state.remainingMp && newCost < (dist[next] ?: Int.MAX_VALUE)) {
                    dist[next] = newCost
                    prev[next] = curr
                    pq.add(next to newCost)
                }
            }
        }
        if (destination !in dist) return null
        val path = mutableListOf<HexCoord>()
        var node: HexCoord? = destination
        while (node != null && node != start) {
            path.add(node)
            node = prev[node]
        }
        path.reverse()
        return path
    }

    fun deployStagedUnit(state: GameState, unitId: String, target: HexCoord): GameState {
        val player = state.activePlayer
        val unit = state.units.firstOrNull { it.id == unitId && it.playerId == player.id && it.position == null }
            ?: return state
        val valid = validDeployHexes(state, player, unit)
        val cost = valid[target] ?: return state

        val destTile = state.tiles[target] ?: return state
        val revealed = if (unit.isSniper) {
            !state.isDarkness && destTile.terrain == TerrainType.OPEN_GROUND
        } else {
            destTile.terrain != TerrainType.GREEN_THICKET
        }

        val updatedUnit = unit.copy(
            position = target,
            isRevealed = revealed,
            wreckageEnteredCycle = if (target == state.wreckageHex && !state.wreckageRecovered && !unit.isSniper) state.cycleIndex else null
        )
        val newUnits = state.units.map { if (it.id == unit.id) updatedUnit else it }
        val baseAfter = state.copy(
            units = newUnits,
            remainingMp = state.remainingMp - cost,
            movedUnitIdsThisPhase = state.movedUnitIdsThisPhase + unit.id,
            selectedHex = target,
            selectedUnitId = updatedUnit.id
        )
        // On Cycle 2+, deploying squads increases fielded strength and may raise this Occupation turn's allowance
        val refreshedExcavations = if (baseAfter.phase == TurnPhase.OCCUPATION && baseAfter.cycleIndex > 0) {
            max(baseAfter.remainingExcavations, (excavationAllowanceForPlayer(baseAfter, player.id) - baseAfter.excavationsUsedThisTurn).coerceAtLeast(0))
        } else {
            baseAfter.remainingExcavations
        }
        return baseAfter.copy(remainingExcavations = refreshedExcavations)
            .appendLog("${player.name} deployed ${unit.label} to ${target.toShortLabel()} (-$cost MP).")
            .checkWoundedPickup(updatedUnit.id)
            .checkScenarioEscortCompletions()
    }

    fun moveUnit(state: GameState, unitId: String, destination: HexCoord): GameState {
        val unit = state.units.firstOrNull { it.id == unitId && it.playerId == state.activePlayer.id }
            ?: return state
        val start = unit.position ?: return state
        val reachable = reachableHexes(state, unit)
        val cost = reachable[destination] ?: return state
        val path = findPath(state, unit, destination) ?: return state

        // Check Sniper exposure along path during Daylight open ground
        var revealed = unit.isRevealed
        if (unit.isSniper) {
            val crossedOpenDay = !state.isDarkness && path.any { c ->
                state.tiles[c]?.terrain == TerrainType.OPEN_GROUND
            }
            if (crossedOpenDay) revealed = true
        } else {
            val endTerrain = state.tiles[destination]?.terrain
            revealed = endTerrain != TerrainType.GREEN_THICKET
        }

        val enteredWreckageCycle = when {
            destination == state.wreckageHex && !state.wreckageRecovered && !unit.isSniper ->
                unit.wreckageEnteredCycle ?: state.cycleIndex
            else -> null
        }

        val updatedUnit = unit.copy(
            position = destination,
            isRevealed = revealed,
            wreckageEnteredCycle = enteredWreckageCycle
        )

        // Move escorted Wounded Soldier to the hex immediately behind the rescuing squad
        val updatedWounded = state.woundedTokens.toMutableMap()
        if (unit.escortingWoundedTeamId != null) {
            val trailHex = if (path.size >= 2) path[path.size - 2] else start
            val token = updatedWounded[unit.escortingWoundedTeamId]
            if (token != null && !token.rescued) {
                updatedWounded[unit.escortingWoundedTeamId] = token.copy(position = trailHex)
            }
        }

        // Scenario 5: Check if squad assaulted & captured an enemy Sector HQ dugout
        val updatedTiles = state.tiles.toMutableMap()
        val updatedPools = state.teamPools.toMutableMap()
        val updatedConfusion = state.confusedUntilCycleByPlayer.toMutableMap()
        var hqCaptureLog: String? = null
        val destTile = updatedTiles[destination]
        val hqOwnerId = destTile?.sectorHqPlayerId
        if (destTile != null && hqOwnerId != null && !destTile.sectorHqCapturedOrDestroyed && !unit.isSniper) {
            val hqOwner = state.players.firstOrNull { it.id == hqOwnerId }
            if (hqOwner != null && hqOwner.teamId != unit.teamId) {
                updatedTiles[destination] = destTile.copy(sectorHqCapturedOrDestroyed = true)
                val attackerPool = updatedPools.getValue(unit.teamId)
                updatedPools[unit.teamId] = attackerPool.copy(bonusVp = attackerPool.bonusVp + 6)
                updatedConfusion[hqOwner.id] = state.cycleIndex + 3 // 2 full Cycles (8 hours) of Confusion
                hqCaptureLog = "${state.activePlayer.name} ${unit.label} CAPTURED ${hqOwner.name}'s Sector HQ! (+6 VP · 8h Confusion)"
            }
        }

        val newUnits = state.units.map { if (it.id == unit.id) updatedUnit else it }
        val revealNote = if (unit.isSniper && revealed && !unit.isRevealed) " (Sniper spotted!)" else ""
        var nextState = state.copy(
            tiles = updatedTiles,
            units = newUnits,
            woundedTokens = updatedWounded,
            teamPools = updatedPools,
            confusedUntilCycleByPlayer = updatedConfusion,
            remainingMp = state.remainingMp - cost,
            movedUnitIdsThisPhase = state.movedUnitIdsThisPhase + unit.id,
            selectedHex = destination,
            selectedUnitId = updatedUnit.id
        ).appendLog("${state.activePlayer.name} moved ${unit.label} to ${destination.toShortLabel()} (-$cost MP)$revealNote.")
        if (hqCaptureLog != null) {
            nextState = nextState.appendLog(hqCaptureLog, isAlert = true)
        }
        return nextState
            .checkWoundedPickup(updatedUnit.id)
            .checkScenarioEscortCompletions()
    }

    // -------------------------------------------------------------------------
    // PHASE 2: CONSTRUCTION
    // -------------------------------------------------------------------------

    fun validConstructionTargets(
        state: GameState,
        unit: UnitPiece,
        kind: ConstructionKind
    ): Set<HexCoord> {
        if (state.phase != TurnPhase.CONSTRUCTION) return emptySet()
        if (unit.playerId != state.activePlayer.id) return emptySet()
        if (state.isPlayerConfused(unit.playerId)) return emptySet()
        if (isUnitGassed(state, unit)) return emptySet()
        if (unit.isSniper || unit.strength < 2 || unit.hasConstructedThisCycle) return emptySet()
        val pos = unit.position ?: return emptySet()

        return pos.neighbors().filter { target ->
            val tile = state.tiles[target] ?: return@filter false
            val occupied = state.unitAt(target) != null
            when (kind) {
                ConstructionKind.BARBED_WIRE ->
                    !occupied && !tile.hasBarbedWire &&
                        !tile.terrain.isImpassable &&
                        !tile.isFloodedDeep &&
                        tile.terrain != TerrainType.SHALLOW_WATER &&
                        tile.terrain != TerrainType.BRIDGE

                ConstructionKind.CLEAR_WIRE ->
                    !occupied && tile.hasBarbedWire

                ConstructionKind.MG_NEST ->
                    !occupied && tile.terrain == TerrainType.TRENCH &&
                        target.neighbors().any { n -> state.tiles[n]?.terrain == TerrainType.TRENCH }

                ConstructionKind.DISARM_MINE ->
                    tile.terrain == TerrainType.MINEFIELD

                ConstructionKind.DEMOLISH_BRIDGE ->
                    !occupied && tile.terrain == TerrainType.BRIDGE
            }
        }.toSet()
    }

    fun performConstruction(
        state: GameState,
        unitId: String,
        target: HexCoord,
        kind: ConstructionKind
    ): GameState {
        val unit = state.units.firstOrNull { it.id == unitId } ?: return state
        if (target !in validConstructionTargets(state, unit, kind)) return state
        val tile = state.tiles[target] ?: return state

        // Official Rulebook Phase 2: 4 strength-points of labor (Str 4–6 = 1 Cycle, Str 2–3 = 2 Cycles, Str 1 cannot construct)
        val laborAdded = unit.strength.coerceAtMost(4)
        val existingLabor = if (tile.construction?.kind == kind) tile.construction.laborAccumulated else 0
        val totalLabor = existingLabor + laborAdded

        val updatedTiles = state.tiles.toMutableMap()
        val logMsg: String
        if (totalLabor >= 4) {
            updatedTiles[target] = when (kind) {
                ConstructionKind.BARBED_WIRE -> tile.copy(hasBarbedWire = true, barbedWireOwnerTeamId = unit.teamId, construction = null)
                ConstructionKind.CLEAR_WIRE -> tile.copy(hasBarbedWire = false, barbedWireOwnerTeamId = null, construction = null)
                ConstructionKind.MG_NEST -> tile.copy(terrain = TerrainType.MG_NEST, construction = null)
                ConstructionKind.DISARM_MINE -> tile.copy(terrain = TerrainType.OPEN_GROUND, construction = null)
                ConstructionKind.DEMOLISH_BRIDGE -> tile.copy(terrain = TerrainType.DEEP_WATER, construction = null, isCentralStrategic = false)
            }
            logMsg = "${state.activePlayer.name} ${unit.label} completed ${kind.label} at ${target.toShortLabel()}!"
        } else {
            updatedTiles[target] = tile.copy(
                construction = ConstructionProgress(kind, totalLabor, unit.teamId)
            )
            logMsg = "${state.activePlayer.name} ${unit.label} worked on ${kind.label} at ${target.toShortLabel()} ($totalLabor/4 labor)."
        }

        val updatedUnits = state.units.map {
            if (it.id == unit.id) it.copy(hasConstructedThisCycle = true) else it
        }
        return state.copy(
            tiles = updatedTiles,
            units = updatedUnits,
            selectedHex = target
        ).appendLog(logMsg)
    }

    // -------------------------------------------------------------------------
    // ILLUMINATION, OBSERVATION & PHASE 3: ACTION
    // -------------------------------------------------------------------------

    fun flareIlluminatedSet(state: GameState): Set<HexCoord> =
        state.flares.flatMap { HexMath.flareIlluminatedHexes(it.position) }.toSet()

    /**
     * Occupied Ruins during Nighttime act as a Listening Post (within 3 hexes:
     * negates Night penalty & allows Artillery observation).
     */
    fun listeningPostHexes(state: GameState, teamId: Int): Set<HexCoord> {
        if (!state.isDarkness) return emptySet()
        val ruinPositions = state.units
            .filter { it.teamId == teamId && it.position != null }
            .mapNotNull { it.position }
            .filter { state.tiles[it]?.terrain == TerrainType.RUINS }
        if (ruinPositions.isEmpty()) return emptySet()
        return HexMath.ALL_BOARD_HEXES.filter { hex ->
            ruinPositions.any { ruin -> hex.distanceTo(ruin) <= 3 }
        }.toSet()
    }

    fun isHexObservedForArtillery(state: GameState, coord: HexCoord, teamId: Int): Boolean {
        if (!state.isDarkness) return true
        return coord in flareIlluminatedSet(state) || coord in listeningPostHexes(state, teamId)
    }

    fun hasDaytimeForwardObserver(state: GameState, teamId: Int): Boolean {
        if (state.isDarkness) return false
        return state.units.any { u ->
            u.teamId == teamId &&
                u.position != null &&
                state.tiles[u.position]?.terrain == TerrainType.RUINS
        }
    }

    fun hasForwardObserverBonus(state: GameState, target: HexCoord, teamId: Int): Boolean {
        if (state.isDarkness) return false
        return state.units.any { u ->
            u.teamId == teamId &&
                u.position != null &&
                state.tiles[u.position]?.terrain == TerrainType.RUINS &&
                u.position.distanceTo(target) <= 6
        }
    }

    fun allTargetsWithinForwardObserverRange(
        state: GameState,
        targets: List<HexCoord>,
        teamId: Int
    ): Boolean = targets.isNotEmpty() && targets.all { hasForwardObserverBonus(state, it, teamId) }

    /**
     * Official Rulebook p.7 (Forward Observer):
     * When occupying Ruins by Day, roll the Windage die BEFORE placing Target token(s),
     * aim using that known wind direction, and reduce Drift by 1 (min 0) when all targets are within 6 hexes.
     */
    fun rollObserverWindage(state: GameState, rng: Random = Random.Default): GameState {
        val teamId = state.activePlayer.teamId
        if (state.phase != TurnPhase.ACTION || state.isDarkness) return state
        if (state.observerWindageDie != null) return state
        if (!hasDaytimeForwardObserver(state, teamId)) return state
        val die = rng.nextInt(1, 7)
        return state.copy(observerWindageDie = die)
            .appendLog(
                "${state.activePlayer.name} Forward Observer spotted wind: Pip $die (${HexMath.directionNameForPip(die)}). Aim targets within 6 hexes for known windage & -1 drift."
            )
    }

    // -------------------------------------------------------------------------
    // SCENARIO 6: GAS WARFARE HELPERS & RESOLUTION
    // -------------------------------------------------------------------------

    fun gassedDepressedHexes(state: GameState): Set<HexCoord> {
        if (state.gasClouds.isEmpty()) return emptySet()
        val result = mutableSetOf<HexCoord>()
        for (cloud in state.gasClouds) {
            for (hex in cloud.coveredHexes()) {
                val tile = state.tiles[hex]
                if (tile != null && tile.terrain.isDepressedForGas()) {
                    result.add(hex)
                }
            }
        }
        return result
    }

    fun isUnitGassed(state: GameState, unit: UnitPiece): Boolean {
        val pos = unit.position ?: return false
        return pos in gassedDepressedHexes(state)
    }

    fun canFireGasShell(state: GameState): Boolean {
        if (!state.hasScenario(ScenarioType.GAS_WARFARE)) return false
        if (state.phase != TurnPhase.ACTION || state.truceActive || state.isGameOver) return false
        if (state.actionStage.order > ActionStage.ARTILLERY.order) return false
        val player = state.activePlayer
        if (player.teamId in state.artilleryFiredByTeamThisCycle) return false
        // Gas Shells cannot be hoarded into or fired as part of a 3-shell Creeping Barrage
        if (state.activeTeamPool.artilleryMarkers !in 1..2) return false
        return state.canUseGasShellToday(player.id)
    }

    fun toggleGasShellTarget(state: GameState, target: HexCoord): GameState {
        if (!canFireGasShell(state)) return state
        if (!isHexObservedForArtillery(state, target, state.activePlayer.teamId)) return state
        val nextTargets = if (state.pendingArtilleryTargets.singleOrNull() == target) emptyList() else listOf(target)
        return state.copy(pendingArtilleryTargets = nextTargets, selectedHex = target)
    }

    fun fireGasShell(state: GameState, rng: Random = Random.Default): GameState {
        if (!canFireGasShell(state)) return state
        val player = state.activePlayer
        val teamId = player.teamId
        val target = state.pendingArtilleryTargets.singleOrNull() ?: return state
        if (!isHexObservedForArtillery(state, target, teamId)) return state

        val foApplies = allTargetsWithinForwardObserverRange(state, listOf(target), teamId)
        val whiteDie = if (foApplies && state.observerWindageDie != null) state.observerWindageDie else rng.nextInt(1, 7)
        val red1 = rng.nextInt(1, 7)
        val red2 = rng.nextInt(1, 7)
        val rawDrift = abs(red1 - red2)
        val observerReduction = if (foApplies) 1 else 0
        val finalDrift = max(0, rawDrift - observerReduction)
        val impact = target + (HexMath.directionForPip(whiteDie) * finalDrift)

        val newCloud = GasCloudToken(
            id = "gas_${state.cycleIndex}_${state.gasClouds.size}_${rng.nextInt(999)}",
            teamId = teamId,
            center = impact,
            cyclesRemaining = 2
        )
        val covered = newCloud.coveredHexes()
        val updatedClouds = if (covered.isNotEmpty()) state.gasClouds + newCloud else state.gasClouds

        val updatedPools = state.teamPools.toMutableMap()
        val currentPool = updatedPools.getValue(teamId)
        updatedPools[teamId] = currentPool.copy(artilleryMarkers = max(0, currentPool.artilleryMarkers - 1))

        val obsText = if (observerReduction > 0) " [Forward Observer -1]" else ""
        val impactText = if (covered.isNotEmpty()) {
            "7-hex Gas Cloud settled at ${impact.toShortLabel()} (${covered.size} hexes on-board, 2 Cycles)$obsText"
        } else {
            "Gas Shell drifted completely off-sector$obsText"
        }
        val report = DiceRollReport.WindageDriftRoll(
            title = "Gas Shell Windage & Drift",
            summary = impactText,
            whiteDie = whiteDie,
            redDie1 = red1,
            redDie2 = red2,
            observerReduction = observerReduction,
            finalDrift = finalDrift,
            isFlare = false
        )

        return state.copy(
            gasClouds = updatedClouds,
            teamPools = updatedPools,
            gasShellUsedDayByPlayer = state.gasShellUsedDayByPlayer + (player.id to state.day),
            pendingArtilleryTargets = emptyList(),
            observerWindageDie = null,
            artilleryFiredByTeamThisCycle = state.artilleryFiredByTeamThisCycle + teamId,
            actionStage = ActionStage.ARTILLERY,
            lastDiceRoll = report,
            lastBlastHexes = covered,
            subMode = ActionSubMode.FIRE_WEAPON
        ).appendLog("${player.name} fired a Gas Shell! $impactText", isAlert = true)
    }

    fun launchFlare(state: GameState, target: HexCoord, rng: Random = Random.Default): GameState {
        val player = state.activePlayer
        val pool = state.activeTeamPool
        if (state.phase != TurnPhase.ACTION || !state.isDarkness || pool.flaresRemaining <= 0) return state
        // Official Rulebook Phase 3 order: Flares -> Artillery -> Small Arms & Snipers
        if (state.actionStage.order > ActionStage.FLARES.order) return state

        val whiteDie = rng.nextInt(1, 7)
        val red1 = rng.nextInt(1, 7)
        val red2 = rng.nextInt(1, 7)
        val drift = abs(red1 - red2)
        val landed = target + (HexMath.directionForPip(whiteDie) * drift)

        val updatedPools = state.teamPools.toMutableMap()
        updatedPools[player.teamId] = pool.copy(flaresRemaining = pool.flaresRemaining - 1)

        val newFlares = state.flares.toMutableList()
        val msg: String
        if (landed.isOnBoard()) {
            // Official Rulebook p.4: Once placed, all flares drift 1 hex per phase in the Prevailing Wind direction
            newFlares.add(
                FlareToken(
                    id = "flare_${state.cycleIndex}_${newFlares.size}_${rng.nextInt(999)}",
                    teamId = player.teamId,
                    position = landed,
                    driftDirection = state.prevailingWindDirection
                )
            )
            msg = "${player.name} launched a Flare toward ${target.toShortLabel()} — scattered $drift toward ${HexMath.directionNameForPip(whiteDie)} to ${landed.toShortLabel()} (drifts with Wind Pip ${state.prevailingWindDirection} ${HexMath.directionNameForPip(state.prevailingWindDirection)})."
        } else {
            msg = "${player.name}'s Flare drifted $drift off-sector toward ${HexMath.directionNameForPip(whiteDie)}!"
        }

        val report = DiceRollReport.WindageDriftRoll(
            title = "Flare Windage & Drift",
            summary = if (landed.isOnBoard()) "Illuminated 13 hexes around ${landed.toShortLabel()}" else "Drifted off-board",
            whiteDie = whiteDie,
            redDie1 = red1,
            redDie2 = red2,
            observerReduction = 0,
            finalDrift = drift,
            isFlare = true
        )

        return state.copy(
            flares = newFlares,
            teamPools = updatedPools,
            lastDiceRoll = report,
            lastBlastHexes = if (landed.isOnBoard()) HexMath.flareIlluminatedHexes(landed) else emptySet()
        ).appendLog(msg, isAlert = true)
    }

    /**
     * Official Rulebook Phase 3 Artillery: once 3 Artillery Markers are accumulated, all three MUST
     * be fired together at the next opportunity as a simultaneous Creeping Barrage (provided at least
     * one observed target hex exists). In 2v2, enforces on the last teammate acting this phase.
     */
    fun mustFireCreepingBarrageNow(state: GameState): Boolean {
        if (state.phase != TurnPhase.ACTION || state.truceActive || state.isGameOver) return false
        val teamId = state.activePlayer.teamId
        if (teamId in state.artilleryFiredByTeamThisCycle) return false
        if (state.activeTeamPool.artilleryMarkers < 3) return false
        // In 2v2, if a teammate acts later in this same Action Phase, they may still fire the team barrage
        val laterSlots = state.turnOrderIndices.drop(state.activeOrderSlot + 1)
        val teammateActsLater = laterSlots.any { idx -> state.players[idx].teamId == teamId }
        if (teammateActsLater) return false
        // Must have at least 1 observed hex on the board (always true by day; requires Flare/Listening Post at night)
        return !state.isDarkness ||
            flareIlluminatedSet(state).isNotEmpty() ||
            listeningPostHexes(state, teamId).isNotEmpty()
    }

    fun toggleArtilleryTarget(state: GameState, target: HexCoord): GameState {
        val teamId = state.activePlayer.teamId
        if (state.phase != TurnPhase.ACTION) return state
        if (state.actionStage.order > ActionStage.ARTILLERY.order) return state
        if (teamId in state.artilleryFiredByTeamThisCycle) return state
        val pool = state.activeTeamPool
        if (pool.artilleryMarkers <= 0) return state
        if (!isHexObservedForArtillery(state, target, teamId)) return state

        val current = state.pendingArtilleryTargets.toMutableList()
        if (target in current) {
            current.remove(target)
        } else {
            val maxShells = if (pool.artilleryMarkers >= 3) 3 else 1
            if (current.size >= maxShells) {
                current.removeAt(0)
            }
            current.add(target)
        }
        return state.copy(pendingArtilleryTargets = current, selectedHex = target)
    }

    fun fireArtillery(state: GameState, rng: Random = Random.Default): GameState {
        val player = state.activePlayer
        val teamId = player.teamId
        val pool = state.activeTeamPool
        if (state.phase != TurnPhase.ACTION || teamId in state.artilleryFiredByTeamThisCycle) return state
        if (state.actionStage.order > ActionStage.ARTILLERY.order) return state
        val targets = state.pendingArtilleryTargets
        if (targets.isEmpty()) return state
        // Rulebook: once 3 markers are accumulated, all 3 must be fired together as Creeping Barrage
        val requiredShells = if (pool.artilleryMarkers >= 3) 3 else 1
        if (targets.size < requiredShells) return state
        if (targets.any { !isHexObservedForArtillery(state, it, teamId) }) return state

        // Official Rulebook p.7: Forward Observer applies when ALL Target hexes of a barrage are within 6 hexes
        val foApplies = allTargetsWithinForwardObserverRange(state, targets, teamId)
        val whiteDie = if (foApplies && state.observerWindageDie != null) state.observerWindageDie else rng.nextInt(1, 7)
        val red1 = rng.nextInt(1, 7)
        val red2 = rng.nextInt(1, 7)
        val rawDrift = abs(red1 - red2)
        val observerBonus = if (foApplies) 1 else 0
        val finalDrift = max(0, rawDrift - observerBonus)

        val updatedTiles = state.tiles.toMutableMap()
        val updatedPools = state.teamPools.toMutableMap()
        val updatedConfusion = state.confusedUntilCycleByPlayer.toMutableMap()
        val damageMap = mutableMapOf<HexCoord, Int>()
        val blastVisuals = mutableSetOf<HexCoord>()
        val impactLabels = mutableListOf<String>()
        val collapsedTrenches = mutableSetOf<HexCoord>()
        val destroyedHqNotes = mutableListOf<String>()

        for (target in targets) {
            val impact = target + (HexMath.directionForPip(whiteDie) * finalDrift)
            if (!impact.isOnBoard()) {
                // Official Rulebook p.5 (Off-Board Impacts):
                // Continue counting hex distance beyond the border along Windage direction.
                // On-board hexes 1 hex away take 2 damage (+ Trench 1d6 collapse on 5-6);
                // hexes 2 hexes away take 1 damage. 3+ hexes off-board = no effect; no Shell Hole placed off-board.
                var hadOffBoardSplash = false
                for (hex in HexMath.ALL_BOARD_HEXES) {
                    val d = impact.distanceTo(hex)
                    if (d == 1) {
                        hadOffBoardSplash = true
                        blastVisuals.add(hex)
                        damageMap[hex] = (damageMap[hex] ?: 0) + 2
                        val adjTile = updatedTiles[hex]
                        if (adjTile != null && adjTile.terrain == TerrainType.TRENCH) {
                            val collapseRoll = rng.nextInt(1, 7)
                            if (collapseRoll >= 5) {
                                collapsedTrenches.add(hex)
                                updatedTiles[hex] = adjTile.copy(
                                    terrain = TerrainType.OPEN_GROUND,
                                    hasBarbedWire = false,
                                    barbedWireOwnerTeamId = null,
                                    construction = null,
                                    excavatedByTeamId = null,
                                    isFloodedShallow = false,
                                    isFloodedDeep = false
                                )
                            }
                        }
                    } else if (d == 2) {
                        hadOffBoardSplash = true
                        blastVisuals.add(hex)
                        damageMap[hex] = (damageMap[hex] ?: 0) + 1
                    }
                }
                impactLabels.add(if (hadOffBoardSplash) "Off-map (splash)" else "Off-map")
                continue
            }
            impactLabels.add(impact.toShortLabel())
            blastVisuals.add(impact)

            val impactTile = updatedTiles[impact] ?: continue
            // Official Rulebook p.4: Machine Gun Nests are dead-end spurs and stop trench line-of-sight blasts
            val landedInTrench = impactTile.terrain == TerrainType.TRENCH

            // Direct hit: 6 damage
            damageMap[impact] = (damageMap[impact] ?: 0) + 6

            if (landedInTrench) {
                // Rulebook Diagram 3: Trench Line-of-Sight Blast (6 - dist down straight trench legs)
                // MG Nests and bends completely stop the blast.
                for (dir in HexMath.DIRECTIONS) {
                    for (dist in 1..5) {
                        val probe = impact + (dir * dist)
                        val probeTile = updatedTiles[probe]
                        if (probeTile != null && probeTile.terrain == TerrainType.TRENCH) {
                            blastVisuals.add(probe)
                            damageMap[probe] = (damageMap[probe] ?: 0) + (6 - dist)
                        } else {
                            // Trench bend, MG Nest, or end completely absorbs blast!
                            break
                        }
                    }
                }
            } else {
                // Open Ground Splash: dist 1 = 2 dmg, dist 2 = 1 dmg
                for (hex in HexMath.ALL_BOARD_HEXES) {
                    val d = impact.distanceTo(hex)
                    if (d == 1) {
                        blastVisuals.add(hex)
                        damageMap[hex] = (damageMap[hex] ?: 0) + 2
                    } else if (d == 2) {
                        blastVisuals.add(hex)
                        damageMap[hex] = (damageMap[hex] ?: 0) + 1
                    }
                }
            }

            // Scenario 5: Direct hit destroys an active Sector HQ (+6 VP to opposing team & 8h Confusion)
            var hqDestroyedNow = impactTile.sectorHqCapturedOrDestroyed
            val hqOwnerId = impactTile.sectorHqPlayerId
            if (hqOwnerId != null && !impactTile.sectorHqCapturedOrDestroyed) {
                val hqOwner = state.players.firstOrNull { it.id == hqOwnerId }
                if (hqOwner != null) {
                    hqDestroyedNow = true
                    val opposingTeam = 1 - hqOwner.teamId
                    val oppPool = updatedPools.getValue(opposingTeam)
                    updatedPools[opposingTeam] = oppPool.copy(bonusVp = oppPool.bonusVp + 6)
                    updatedConfusion[hqOwner.id] = state.cycleIndex + 3 // 2 full Cycles (8 hours)
                    destroyedHqNotes.add("${hqOwner.name}'s Sector HQ DESTROYED (+6 VP & 8h Confusion)!")
                }
            }

            // Spade & Wire Page 5: Direct hit on Trench collapses it to Open Ground (+0 cover, breaks continuity)
            // Cratering & terrain transformation for other hexes
            val newTerrain = when (impactTile.terrain) {
                TerrainType.OPEN_GROUND -> TerrainType.SHELL_HOLE
                TerrainType.GREEN_THICKET -> TerrainType.BLASTED_WOODS
                TerrainType.BLASTED_WOODS -> TerrainType.SHELL_HOLE
                TerrainType.SHALLOW_WATER -> TerrainType.DEEP_WATER
                TerrainType.BRIDGE -> TerrainType.DEEP_WATER
                TerrainType.TRENCH -> {
                    collapsedTrenches.add(impact)
                    TerrainType.OPEN_GROUND
                }
                else -> impactTile.terrain
            }
            val newlyCrateredShellHole = newTerrain == TerrainType.SHELL_HOLE && impactTile.terrain != TerrainType.SHELL_HOLE
            val floodedShallow = when {
                newTerrain == TerrainType.OPEN_GROUND -> false
                state.hasScenario(ScenarioType.ENDLESS_RAIN) && state.day >= 2 && newlyCrateredShellHole -> true
                else -> impactTile.isFloodedShallow
            }
            val floodedDeep = if (newTerrain == TerrainType.OPEN_GROUND) false else impactTile.isFloodedDeep
            updatedTiles[impact] = impactTile.copy(
                terrain = newTerrain,
                hasBarbedWire = false,
                barbedWireOwnerTeamId = null,
                construction = null,
                excavatedByTeamId = if (newTerrain == TerrainType.OPEN_GROUND) null else impactTile.excavatedByTeamId,
                isFloodedShallow = floodedShallow,
                isFloodedDeep = floodedDeep,
                sectorHqCapturedOrDestroyed = hqDestroyedNow,
                isCentralStrategic = if (impactTile.terrain == TerrainType.BRIDGE) false else impactTile.isCentralStrategic,
                artillerySmokeCycle = state.cycleIndex
            )

            // Spade & Wire Page 5: Trench Degradation — when a shell lands immediately adjacent to Trench hexes,
            // roll 1d6 for each adjacent Trench hex; on a 5 or 6, that trench hex collapses to Open Ground.
            for (adj in impact.neighbors()) {
                val adjTile = updatedTiles[adj] ?: continue
                if (adjTile.terrain == TerrainType.TRENCH) {
                    val collapseRoll = rng.nextInt(1, 7)
                    if (collapseRoll >= 5) {
                        collapsedTrenches.add(adj)
                        updatedTiles[adj] = adjTile.copy(
                            terrain = TerrainType.OPEN_GROUND,
                            hasBarbedWire = false,
                            barbedWireOwnerTeamId = null,
                            construction = null,
                            excavatedByTeamId = null,
                            isFloodedShallow = false,
                            isFloodedDeep = false
                        )
                    }
                }
            }
        }

        // Apply all artillery damage sequentially (including friendly fire!)
        var casualties = 0
        var eliminatedCount = 0
        val newUnits = mutableListOf<UnitPiece>()
        val updatedWounded = state.woundedTokens.toMutableMap()
        val lostWoundedTeams = mutableListOf<Int>()

        for (u in state.units) {
            val pos = u.position
            val dmg = if (pos != null) (damageMap[pos] ?: 0) else 0
            if (dmg <= 0) {
                newUnits.add(u)
            } else {
                val remaining = u.strength - dmg
                casualties += min(u.strength, dmg)
                if (remaining > 0) {
                    newUnits.add(u.copy(strength = remaining))
                } else {
                    eliminatedCount++
                    // If unit was escorting wounded soldier, drop escort link
                    if (u.escortingWoundedTeamId != null) {
                        updatedWounded[u.escortingWoundedTeamId]?.let { wt ->
                            updatedWounded[u.escortingWoundedTeamId] = wt.copy(escortedByUnitId = null)
                        }
                    }
                }
            }
        }

        // Official Rulebook Scenario 2: Wounded Soldier token has Strength 1 (eliminated if hit by blast)
        for ((wTeamId, token) in updatedWounded.toMap()) {
            if (!token.rescued && (damageMap[token.position] ?: 0) >= 1) {
                updatedWounded.remove(wTeamId)
                lostWoundedTeams.add(wTeamId)
            }
        }
        val finalUnits = if (lostWoundedTeams.isEmpty()) {
            newUnits
        } else {
            newUnits.map { u ->
                if (u.escortingWoundedTeamId in lostWoundedTeams) u.copy(escortingWoundedTeamId = null) else u
            }
        }

        val currentPool = updatedPools.getValue(teamId)
        updatedPools[teamId] = currentPool.copy(artilleryMarkers = max(0, currentPool.artilleryMarkers - targets.size))

        val barrageWord = if (targets.size == 3) "Creeping Barrage (3 shells)" else "Artillery shell"
        val obsText = if (observerBonus > 0) " [Forward Observer -1]" else ""
        val collapseNote = if (collapsedTrenches.isNotEmpty()) {
            " · ${collapsedTrenches.size} trench${if (collapsedTrenches.size == 1) "" else "es"} collapsed"
        } else ""
        val woundedNote = if (lostWoundedTeams.isNotEmpty()) " · Wounded Soldier lost!" else ""
        val hqNote = if (destroyedHqNotes.isNotEmpty()) " · ${destroyedHqNotes.joinToString(" ")}" else ""
        val summary = "Impact: ${impactLabels.joinToString(", ")} · $casualties dmg ($eliminatedCount eliminated)$obsText$collapseNote$woundedNote$hqNote"

        val report = DiceRollReport.WindageDriftRoll(
            title = if (targets.size == 3) "Creeping Barrage Windage" else "Artillery Windage & Drift",
            summary = summary,
            whiteDie = whiteDie,
            redDie1 = red1,
            redDie2 = red2,
            observerReduction = observerBonus,
            finalDrift = finalDrift,
            isFlare = false
        )

        return state.copy(
            tiles = updatedTiles,
            units = finalUnits,
            woundedTokens = updatedWounded,
            teamPools = updatedPools,
            confusedUntilCycleByPlayer = updatedConfusion,
            pendingArtilleryTargets = emptyList(),
            observerWindageDie = null,
            artilleryFiredByTeamThisCycle = state.artilleryFiredByTeamThisCycle + teamId,
            actionStage = ActionStage.ARTILLERY,
            lastDiceRoll = report,
            lastBlastHexes = blastVisuals,
            subMode = ActionSubMode.FIRE_WEAPON
        ).appendLog("${player.name} fired $barrageWord! $summary", isAlert = true)
            .checkEliminationVictory()
    }

    // -------------------------------------------------------------------------
    // SMALL ARMS, MACHINE GUN NESTS & SNIPERS
    // -------------------------------------------------------------------------

    fun calculateHitThreshold(state: GameState, attacker: UnitPiece, target: UnitPiece): Int? {
        val aPos = attacker.position ?: return null
        val tPos = target.position ?: return null
        val range = aPos.distanceTo(tPos)
        val maxRange = if (attacker.isSniper) 12 else 6
        if (range < 1 || range > maxRange) return null

        // Official Rulebook Section 3 & 4 Concealment:
        // - Snipers are hidden (untargetable at any range) until moving across open ground by day or firing.
        // - Green Thicket provides concealment until firing.
        val targetTile = state.tiles[tPos] ?: return null
        if (target.isSniper && !target.isRevealed) return null
        if (range > 1 && targetTile.terrain == TerrainType.GREEN_THICKET && !target.isRevealed) return null

        val attackerTile = state.tiles[aPos] ?: return null
        val terrainCover = targetTile.terrain.coverModifier
        // Shallow water bank facing enemy provides +1 cover
        val bankCover = if (targetTile.terrain == TerrainType.SHALLOW_WATER &&
            attackerTile.terrain != TerrainType.SHALLOW_WATER
        ) 1 else 0

        val nightPenalty = if (state.isDarkness &&
            tPos !in flareIlluminatedSet(state) &&
            tPos !in listeningPostHexes(state, attacker.teamId)
        ) 1 else 0

        // Official Rulebook p.12 (Gas Warfare): Gassed depressed terrain imposes +1 penalty to hit when firing
        val gasPenalty = if (isUnitGassed(state, attacker)) 1 else 0

        return range + terrainCover + bankCover + nightPenalty + gasPenalty
    }

    /**
     * Computes every hex within effective combat range for [unit] (optionally previewed from
     * [fromOverride] for Move/Deploy previews), mapped to the exact die roll threshold needed
     * against a target standing on that hex (accounting for terrain cover, shallow-water banks,
     * Gas Warfare respirator penalties, and Darkness/Flare/Listening Post modifiers).
     */
    fun effectiveCombatRange(
        state: GameState,
        unit: UnitPiece,
        fromOverride: HexCoord? = null
    ): Map<HexCoord, Int> {
        val origin = fromOverride ?: unit.position ?: return emptyMap()
        val originTile = state.tiles[origin] ?: return emptyMap()
        val maxRange = if (unit.isSniper) 12 else 6
        val maxRoll = if (unit.isSniper) 12 else 6
        val flareLit = if (state.isDarkness) flareIlluminatedSet(state) else emptySet()
        val listeningLit = if (state.isDarkness) listeningPostHexes(state, unit.teamId) else emptySet()
        val gasPenalty = if (origin in gassedDepressedHexes(state)) 1 else 0

        val result = mutableMapOf<HexCoord, Int>()
        for (hex in HexMath.ALL_BOARD_HEXES) {
            val dist = origin.distanceTo(hex)
            if (dist < 1 || dist > maxRange) continue
            val targetTile = state.tiles[hex] ?: continue
            val bankCover = if (targetTile.terrain == TerrainType.SHALLOW_WATER &&
                originTile.terrain != TerrainType.SHALLOW_WATER
            ) 1 else 0
            val nightPenalty = if (state.isDarkness && hex !in flareLit && hex !in listeningLit) 1 else 0
            val threshold = dist + targetTile.terrain.coverModifier + bankCover + nightPenalty + gasPenalty
            if (threshold <= maxRoll) {
                result[hex] = threshold
            }
        }
        return result
    }

    fun validFireTargets(state: GameState, attacker: UnitPiece): Map<HexCoord, Int> {
        if (state.phase != TurnPhase.ACTION || state.truceActive) return emptyMap()
        if (attacker.playerId != state.activePlayer.id || attacker.hasFiredThisCycle) return emptyMap()
        if (attacker.position == null) return emptyMap()

        val targets = mutableMapOf<HexCoord, Int>()
        for (enemy in state.units) {
            if (enemy.teamId == attacker.teamId || enemy.position == null) continue
            val threshold = calculateHitThreshold(state, attacker, enemy) ?: continue
            // Small Arms roll 1d6 (possible only if threshold <= 6); Snipers roll 2d6 (possible if threshold <= 12)
            val maxPossibleRoll = if (attacker.isSniper) 12 else 6
            if (threshold <= maxPossibleRoll) {
                targets[enemy.position] = threshold
            }
        }
        return targets
    }

    /**
     * Official Rulebook p.5 & p.15: Small Arms, Machine Guns, and Snipers resolve SIMULTANEOUSLY.
     * Both sides roll using their starting strength for this sub-phase; hits are queued in
     * [GameState.pendingSmallArmsDamage] and applied together when Phase 3 (Action) concludes.
     */
    fun fireWeapon(
        state: GameState,
        attackerId: String,
        targetCoord: HexCoord,
        rng: Random = Random.Default
    ): GameState {
        val attacker = state.units.firstOrNull { it.id == attackerId } ?: return state
        val target = state.unitAt(targetCoord) ?: return state
        val valid = validFireTargets(state, attacker)
        val threshold = valid[targetCoord] ?: return state

        val aPos = attacker.position ?: return state
        val inMgNest = !attacker.isSniper && state.tiles[aPos]?.terrain == TerrainType.MG_NEST

        val hits: Int
        val report: DiceRollReport
        val logText: String

        if (attacker.isSniper) {
            val d1 = rng.nextInt(1, 7)
            val d2 = rng.nextInt(1, 7)
            val sum = d1 + d2
            hits = if (sum >= threshold) 1 else 0
            val resultStr = if (hits > 0) "HIT! (-1 STR queued)" else "Miss"
            report = DiceRollReport.SniperRoll(
                title = "${attacker.label} Shot vs ${target.label}",
                summary = "Rolled $d1 + $d2 = $sum (Needed $threshold+) · $resultStr",
                die1 = d1,
                die2 = d2,
                targetNumber = threshold,
                hit = hits > 0
            )
            logText = "${state.activePlayer.name} Sniper fired at ${target.label} (${targetCoord.toShortLabel()}): $d1+$d2=$sum vs $threshold+ -> $resultStr"
        } else {
            val diceCount = attacker.strength * if (inMgNest) 2 else 1
            val rolls = List(diceCount) { rng.nextInt(1, 7) }
            hits = rolls.count { it >= threshold }
            val weaponLabel = if (inMgNest) "MG Nest (${diceCount}d6)" else "Small Arms (${diceCount}d6)"
            val resultStr = if (hits > 0) "$hits hit${if (hits > 1) "s" else ""} queued!" else "No hits"
            report = DiceRollReport.SmallArmsRoll(
                title = "${attacker.label} · $weaponLabel",
                summary = "Needed $threshold+ · $resultStr (simultaneous)",
                dice = rolls,
                targetNumber = threshold,
                hits = hits,
                isMgNest = inMgNest
            )
            logText = "${state.activePlayer.name} ${attacker.label} fired $weaponLabel at ${target.label}: needed $threshold+ -> $resultStr"
        }

        val updatedUnits = state.units.map { u ->
            if (u.id == attacker.id) u.copy(hasFiredThisCycle = true, isRevealed = true) else u
        }
        val updatedPendingDamage = if (hits > 0) {
            state.pendingSmallArmsDamage + (target.id to ((state.pendingSmallArmsDamage[target.id] ?: 0) + hits))
        } else {
            state.pendingSmallArmsDamage
        }

        return state.copy(
            units = updatedUnits,
            pendingSmallArmsDamage = updatedPendingDamage,
            actionStage = ActionStage.SMALL_ARMS,
            lastDiceRoll = report,
            lastBlastHexes = setOf(targetCoord)
        ).appendLog(logText, isAlert = hits > 0)
    }

    /**
     * Applies all queued simultaneous Small Arms, Machine Gun, and Sniper casualties together
     * at the end of Phase 3 (Action).
     */
    fun applySimultaneousSmallArmsCasualties(state: GameState): GameState {
        if (state.pendingSmallArmsDamage.isEmpty()) return state
        val updatedWounded = state.woundedTokens.toMutableMap()
        var totalCasualties = 0
        var eliminatedCount = 0

        val survivingUnits = state.units.mapNotNull { u ->
            val dmg = state.pendingSmallArmsDamage[u.id] ?: 0
            if (dmg <= 0) {
                u
            } else {
                totalCasualties += min(u.strength, dmg)
                val rem = u.strength - dmg
                if (rem > 0) {
                    u.copy(strength = rem)
                } else {
                    eliminatedCount++
                    if (u.escortingWoundedTeamId != null) {
                        updatedWounded[u.escortingWoundedTeamId]?.let { wt ->
                            updatedWounded[u.escortingWoundedTeamId] = wt.copy(escortedByUnitId = null)
                        }
                    }
                    null
                }
            }
        }

        val elimNote = if (eliminatedCount > 0) " ($eliminatedCount unit${if (eliminatedCount == 1) "" else "s"} eliminated)" else ""
        return state.copy(
            units = survivingUnits,
            woundedTokens = updatedWounded,
            pendingSmallArmsDamage = emptyMap()
        ).appendLog(
            "Simultaneous Small Arms & Sniper casualties resolved: $totalCasualties strength lost$elimNote.",
            isAlert = totalCasualties > 0
        ).checkEliminationVictory()
    }

    // -------------------------------------------------------------------------
    // PHASE 4: MERGING DEPLETED SQUADS
    // -------------------------------------------------------------------------

    fun validMergeTargets(state: GameState, source: UnitPiece): Set<HexCoord> {
        if (state.phase != TurnPhase.REDEPLOYMENT) return emptySet()
        if (source.playerId != state.activePlayer.id || source.isSniper) return emptySet()
        if (state.isPlayerConfused(source.playerId)) return emptySet()
        if (isUnitGassed(state, source)) return emptySet()
        val pos = source.position ?: return emptySet()
        return pos.neighbors().filter { n ->
            val other = state.unitAt(n)
            other != null &&
                other.playerId == source.playerId && // Rulebook 2v2: only merge with own color!
                !other.isSniper &&
                other.id != source.id &&
                (source.strength < 6 || other.strength < 6)
        }.toSet()
    }

    fun mergeSquads(state: GameState, sourceId: String, targetCoord: HexCoord): GameState {
        val source = state.units.firstOrNull { it.id == sourceId } ?: return state
        val target = state.unitAt(targetCoord) ?: return state
        if (targetCoord !in validMergeTargets(state, source)) return state

        val combinedStrength = min(6, source.strength + target.strength)
        val merged = target.copy(
            strength = combinedStrength,
            carryingAirmanIntel = target.carryingAirmanIntel || source.carryingAirmanIntel,
            escortingWoundedTeamId = target.escortingWoundedTeamId ?: source.escortingWoundedTeamId
        )

        val updatedWounded = state.woundedTokens.toMutableMap()
        if (source.escortingWoundedTeamId != null) {
            updatedWounded[source.escortingWoundedTeamId]?.let { wt ->
                updatedWounded[source.escortingWoundedTeamId] = wt.copy(escortedByUnitId = merged.id)
            }
        }

        val updatedUnits = state.units.mapNotNull { u ->
            when (u.id) {
                source.id -> null
                target.id -> merged
                else -> u
            }
        }

        return state.copy(
            units = updatedUnits,
            woundedTokens = updatedWounded,
            selectedHex = targetCoord,
            selectedUnitId = merged.id
        ).appendLog("${state.activePlayer.name} merged ${source.label} into ${target.label} (Strength $combinedStrength).")
    }

    // -------------------------------------------------------------------------
    // SCENARIO 1 & 2 TRIGGERS
    // -------------------------------------------------------------------------

    private fun GameState.checkWoundedPickup(unitId: String): GameState {
        if (!hasScenario(ScenarioType.RETRIEVING_WOUNDED)) return this
        val unit = units.firstOrNull { it.id == unitId } ?: return this
        if (unit.isSniper || unit.escortingWoundedTeamId != null) return this
        val pos = unit.position ?: return this
        val token = woundedTokens[unit.teamId] ?: return this
        if (token.rescued || token.escortedByUnitId != null) return this
        if (pos.distanceTo(token.position) > 1) return this

        val updatedWounded = woundedTokens.toMutableMap()
        updatedWounded[unit.teamId] = token.copy(escortedByUnitId = unit.id)
        val updatedUnits = units.map {
            if (it.id == unit.id) it.copy(escortingWoundedTeamId = unit.teamId) else it
        }
        return copy(units = updatedUnits, woundedTokens = updatedWounded)
            .appendLog("${activePlayer.name} ${unit.label} reached the Wounded Soldier! Escort back to friendly trenches (+1 MP/hex).", isAlert = true)
    }

    private fun GameState.checkScenarioEscortCompletions(): GameState {
        var curr = this
        // Scenario 1: Downed Airman escort into continuous friendly trench (+4 VP)
        if (curr.hasScenario(ScenarioType.DOWNED_AIRMAN)) {
            for (u in curr.units) {
                if (u.carryingAirmanIntel && u.position != null) {
                    val pool = curr.teamPools.getValue(u.teamId)
                    if (!pool.airmanEscorted && u.position in continuousFriendlyTrenches(curr, u.teamId)) {
                        val newPools = curr.teamPools.toMutableMap()
                        newPools[u.teamId] = pool.copy(bonusVp = pool.bonusVp + 4, airmanEscorted = true)
                        val newUnits = curr.units.map { if (it.id == u.id) it.copy(carryingAirmanIntel = false) else it }
                        curr = curr.copy(teamPools = newPools, units = newUnits)
                            .appendLog("${curr.teamName(u.teamId)} escorted the Downed Airman intel into friendly trenches! (+4 VP)", isAlert = true)
                    }
                }
            }
        }
        // Scenario 2: Wounded Soldier itself reaches continuous friendly trench (+6 VP)
        if (curr.hasScenario(ScenarioType.RETRIEVING_WOUNDED)) {
            for ((teamId, token) in curr.woundedTokens) {
                if (token.rescued) continue
                val trenches = continuousFriendlyTrenches(curr, teamId)
                if (token.position in trenches) {
                    val pool = curr.teamPools.getValue(teamId)
                    val newPools = curr.teamPools.toMutableMap()
                    newPools[teamId] = pool.copy(bonusVp = pool.bonusVp + 6, woundedRescued = true)
                    val newWounded = curr.woundedTokens.toMutableMap()
                    newWounded[teamId] = token.copy(rescued = true, escortedByUnitId = null)
                    val newUnits = curr.units.map {
                        if (it.escortingWoundedTeamId == teamId) it.copy(escortingWoundedTeamId = null) else it
                    }
                    curr = curr.copy(teamPools = newPools, woundedTokens = newWounded, units = newUnits)
                        .appendLog("${curr.teamName(teamId)} brought their Wounded Soldier safely into friendly trenches! (+6 VP)", isAlert = true)
                }
            }
        }
        return curr
    }

    fun validWoundedPlacementHexes(state: GameState): Set<HexCoord> {
        val teamATrenches = continuousFriendlyTrenches(state, 0)
        val teamBTrenches = continuousFriendlyTrenches(state, 1)
        val allTrenches = teamATrenches + teamBTrenches
        val occupied = state.units.mapNotNull { it.position }.toSet()
        val woundedOwnerTeam = state.pendingWoundedPlacementTeams.firstOrNull()
        val placerTeamId = woundedOwnerTeam?.let { 1 - it }

        fun isNeutral(c: HexCoord): Boolean =
            c !in allTrenches && c !in occupied &&
                c !in teamStagingEdgeHexes(state, 0) &&
                c !in teamStagingEdgeHexes(state, 1)

        // Priority 1: Existing Shell Hole in neutral territory
        val shellHoles = state.tiles.values
            .filter { it.terrain == TerrainType.SHELL_HOLE && isNeutral(it.coord) }
            .map { it.coord }
            .toSet()
        if (shellHoles.isNotEmpty()) return shellHoles

        // Priority 2: Placer's own Barbed Wire in neutral territory (fallback to any neutral wire if pre-placed)
        if (placerTeamId != null) {
            val ownWireHexes = state.tiles.values
                .filter { it.hasBarbedWire && it.barbedWireOwnerTeamId == placerTeamId && !it.terrain.isImpassable && isNeutral(it.coord) }
                .map { it.coord }
                .toSet()
            if (ownWireHexes.isNotEmpty()) return ownWireHexes
        }
        val wireHexes = state.tiles.values
            .filter { it.hasBarbedWire && !it.terrain.isImpassable && isNeutral(it.coord) }
            .map { it.coord }
            .toSet()
        if (wireHexes.isNotEmpty()) return wireHexes

        // Priority 3: Any open hex in No Man's Land
        return state.tiles.values
            .filter { it.terrain == TerrainType.OPEN_GROUND && isNeutral(it.coord) }
            .map { it.coord }
            .toSet()
    }

    fun placeOpponentWounded(state: GameState, target: HexCoord): GameState {
        val teamToPlaceFor = state.pendingWoundedPlacementTeams.firstOrNull() ?: return state
        if (target !in validWoundedPlacementHexes(state)) return state

        val updatedWounded = state.woundedTokens.toMutableMap()
        updatedWounded[teamToPlaceFor] = WoundedToken(teamId = teamToPlaceFor, position = target)
        val remaining = state.pendingWoundedPlacementTeams.drop(1)
        val nextSubMode = if (remaining.isEmpty()) ActionSubMode.EXCAVATE else ActionSubMode.PLACE_WOUNDED

        return state.copy(
            woundedTokens = updatedWounded,
            pendingWoundedPlacementTeams = remaining,
            subMode = nextSubMode,
            selectedHex = target
        ).appendLog("Wounded Soldier (${state.teamName(teamToPlaceFor)}) spotted at ${target.toShortLabel()}!", isAlert = true)
    }

    // -------------------------------------------------------------------------
    // TURN, PHASE, CYCLE & DAY PROGRESSION
    // -------------------------------------------------------------------------

    fun endPlayerTurn(state: GameState, rng: Random = Random.Default): GameState {
        if (state.isGameOver) return state
        val checked = state.checkEliminationVictory()
        if (checked.isGameOver) return checked
        val nextSlot = checked.activeOrderSlot + 1
        if (nextSlot < state.turnOrderIndices.size) {
            val nextPlayerId = state.players[state.turnOrderIndices[nextSlot]].id
            val nextExcavations = if (state.phase == TurnPhase.OCCUPATION) {
                excavationAllowanceForPlayer(state, nextPlayerId)
            } else 0
            return state.copy(
                activeOrderSlot = nextSlot,
                remainingMp = when (state.phase) {
                    TurnPhase.OCCUPATION -> state.maxOccupationMp
                    TurnPhase.REDEPLOYMENT -> state.maxRedeployMp
                    else -> 0
                },
                remainingExcavations = nextExcavations,
                excavationsUsedThisTurn = 0,
                movedUnitIdsThisPhase = emptySet(),
                selectedUnitId = null,
                pendingArtilleryTargets = emptyList(),
                observerWindageDie = null,
                actionStage = ActionStage.FLARES,
                subMode = defaultSubModeFor(state.phase, state.isDarkness)
            )
        }

        // All players completed this phase -> resolve simultaneous Small Arms casualties at end of Phase 3
        var curr = if (state.phase == TurnPhase.ACTION) {
            applySimultaneousSmallArmsCasualties(state)
        } else {
            state
        }
        if (curr.isGameOver) return curr

        // Drift active flares in the Prevailing Wind direction
        curr = curr.driftActiveFlares()

        // Official Rulebook Scenario 1: Downed Airman — must hold Wreckage for ONE FULL Occupation Phase
        if (curr.phase == TurnPhase.OCCUPATION && curr.hasScenario(ScenarioType.DOWNED_AIRMAN) && !curr.wreckageRecovered && curr.wreckageHex != null) {
            val occupant = curr.unitAt(curr.wreckageHex)
            if (occupant != null && !occupant.isSniper && occupant.wreckageEnteredCycle != null && occupant.wreckageEnteredCycle < curr.cycleIndex) {
                val pool = curr.teamPools.getValue(occupant.teamId)
                val newPools = curr.teamPools.toMutableMap()
                newPools[occupant.teamId] = pool.copy(bonusVp = pool.bonusVp + 6, airmanRecovered = true)
                val newUnits = curr.units.map {
                    if (it.id == occupant.id) it.copy(carryingAirmanIntel = true) else it
                }
                curr = curr.copy(
                    teamPools = newPools,
                    units = newUnits,
                    wreckageRecovered = true
                ).appendLog("${curr.teamName(occupant.teamId)} ${occupant.label} recovered the Downed Airman & Intelligence! (+6 VP)", isAlert = true)
                    .checkScenarioEscortCompletions()
            }
        }

        val nextPhaseIndex = curr.phase.index + 1
        if (nextPhaseIndex < TurnPhase.entries.size) {
            var nextPhase = TurnPhase.entries[nextPhaseIndex]
            // Truce skips Action Phase cleanly
            if (nextPhase == TurnPhase.ACTION && curr.truceActive) {
                curr = curr.appendLog("Truce in effect — Action Phase bypassed without combat.")
                nextPhase = TurnPhase.REDEPLOYMENT
            }
            // Expire artillery crater smoke after one full cycle (4 phases) when entering next cycle's Action phase
            val refreshedTiles = if (nextPhase == TurnPhase.ACTION) {
                curr.tiles.mapValues { (_, tile) ->
                    val hitCycle = tile.artillerySmokeCycle
                    if (hitCycle != null && hitCycle < curr.cycleIndex) {
                        tile.copy(artillerySmokeCycle = null)
                    } else {
                        tile
                    }
                }
            } else {
                curr.tiles
            }
            return curr.copy(
                tiles = refreshedTiles,
                phase = nextPhase,
                activeOrderSlot = 0,
                remainingMp = if (nextPhase == TurnPhase.REDEPLOYMENT) curr.maxRedeployMp else 0,
                remainingExcavations = 0,
                excavationsUsedThisTurn = 0,
                movedUnitIdsThisPhase = emptySet(),
                selectedUnitId = null,
                pendingArtilleryTargets = emptyList(),
                observerWindageDie = null,
                lastBlastHexes = emptySet(),
                actionStage = ActionStage.FLARES,
                subMode = defaultSubModeFor(nextPhase, curr.isDarkness)
            )
        }

        // Completed Phase 4 (Redeployment) -> Advance Cycle!
        return advanceToNextCycle(curr, rng)
    }

    private fun GameState.driftActiveFlares(): GameState {
        if (flares.isEmpty()) return this
        val windDir = HexMath.directionForPip(prevailingWindDirection)
        val drifted = flares.mapNotNull { f ->
            val nextPos = f.position + windDir
            if (nextPos.isOnBoard()) f.copy(position = nextPos, driftDirection = prevailingWindDirection) else null
        }
        return copy(flares = drifted)
    }

    private fun advanceToNextCycle(state: GameState, rng: Random): GameState {
        val nextCycle = state.cycleIndex + 1
        // End of Day 3 (Cycle 18) -> Game Over!
        if (nextCycle >= 18) {
            return concludeGame(state, "End of Day 3 (18 Cycles completed).", rng)
        }

        val nextDay = (nextCycle / 6) + 1
        val nextSlot = CycleSlot.entries[nextCycle % 6]
        val isNewDay = nextDay > state.day

        // Official Rulebook p.4 & p.12: Roll Prevailing Wind at 08:00 Dawn and 20:00 Evening
        val windChanged = nextSlot == CycleSlot.DAWN_0800 || nextSlot == CycleSlot.EVENING_2000
        val newPrevailingWind = if (windChanged) rng.nextInt(1, 7) else state.prevailingWindDirection

        // Scenario 6 (Gas Warfare): Drift active 7-hex Gas Clouds 1 hex/Cycle in Prevailing Wind & dissipate after 2 Cycles
        val windStep = HexMath.directionForPip(newPrevailingWind)
        val updatedGasClouds = state.gasClouds.mapNotNull { cloud ->
            val remaining = cloud.cyclesRemaining - 1
            if (remaining <= 0) {
                null
            } else {
                val drifted = cloud.copy(center = cloud.center + windStep, cyclesRemaining = remaining)
                if (drifted.coveredHexes().isNotEmpty()) drifted else null
            }
        }

        // Reset per-cycle flags on units
        var workingUnits = state.units.map { u ->
            val reConceal = if (u.isSniper && nextSlot.isDarkness) false else u.isRevealed
            u.copy(
                hasFiredThisCycle = false,
                hasConstructedThisCycle = false,
                isRevealed = reConceal
            )
        }
        val workingTiles = state.tiles.toMutableMap()
        // Fallback smoke expiry if Truce skipped the Action phase
        for ((coord, tile) in workingTiles.toMap()) {
            val hitCycle = tile.artillerySmokeCycle
            if (hitCycle != null && hitCycle < nextCycle - 1) {
                workingTiles[coord] = tile.copy(artillerySmokeCycle = null)
            }
        }
        val scenarioAlerts = mutableListOf<String>()

        if (windChanged && (nextSlot == CycleSlot.EVENING_2000 || state.hasScenario(ScenarioType.GAS_WARFARE))) {
            scenarioAlerts.add(
                "Prevailing Wind (${nextSlot.fullLabel}): Pip $newPrevailingWind (${HexMath.directionNameForPip(newPrevailingWind)})."
            )
        }
        if (state.gasClouds.isNotEmpty()) {
            val dissipated = state.gasClouds.size - updatedGasClouds.size
            val driftNote = buildString {
                if (updatedGasClouds.isNotEmpty()) {
                    append("${updatedGasClouds.size} Gas Cloud(s) drifted ${HexMath.directionNameForPip(newPrevailingWind)}")
                }
                if (dissipated > 0) {
                    if (isNotEmpty()) append("; ")
                    append("$dissipated dissipated")
                }
            }
            if (driftNote.isNotEmpty()) {
                scenarioAlerts.add("Gas Warfare: $driftNote.")
            }
        }

        // Scenario 3: Endless Rain — Day 2 Shallow Water, Day 3 Deep Water Shell Holes + Evening Deepening
        if (state.hasScenario(ScenarioType.ENDLESS_RAIN)) {
            if (nextCycle == 6) { // Day 2 08:00 Dawn (Cycle 7)
                for ((coord, tile) in workingTiles.toMap()) {
                    if (tile.terrain == TerrainType.TRENCH || tile.terrain == TerrainType.SHELL_HOLE) {
                        workingTiles[coord] = tile.copy(isFloodedShallow = true, isFloodedDeep = false)
                    }
                }
                scenarioAlerts.add("Endless Rain (Day 2): Trenches & Shell Holes flooded to Shallow Water (+1 MP to enter/move).")
            } else if (nextCycle == 12 || nextCycle == 15) {
                // Day 3 08:00 Dawn (Cycle 13): all Shell Holes become Deep Water (impassable);
                // Day 3 20:00 Evening (Cycle 16): any Day 3 Shell Holes currently Shallow become Deep Water.
                val newlyDeepHexes = mutableSetOf<HexCoord>()
                for ((coord, tile) in workingTiles.toMap()) {
                    if (tile.terrain == TerrainType.SHELL_HOLE && !tile.isFloodedDeep) {
                        if (nextCycle == 12 || tile.isFloodedShallow) {
                            workingTiles[coord] = tile.copy(isFloodedShallow = false, isFloodedDeep = true)
                            newlyDeepHexes.add(coord)
                        }
                    }
                }
                if (newlyDeepHexes.isNotEmpty()) {
                    // Units in newly Deep-Water Shell Holes must immediately step out or be eliminated
                    val occupiedNow = workingUnits.mapNotNull { it.position }.toMutableSet()
                    val displacedUnits = mutableListOf<UnitPiece>()
                    var steppedOut = 0
                    var drowned = 0
                    for (u in workingUnits) {
                        val pos = u.position
                        if (pos != null && pos in newlyDeepHexes) {
                            occupiedNow.remove(pos)
                            val escape = pos.neighbors()
                                .filter { n ->
                                    val t = workingTiles[n]
                                    t != null && !t.terrain.isImpassable && !t.isFloodedDeep && n !in occupiedNow
                                }
                                .maxByOrNull { n -> workingTiles[n]?.terrain?.coverModifier ?: 0 }
                            if (escape != null) {
                                occupiedNow.add(escape)
                                displacedUnits.add(u.copy(position = escape))
                                steppedOut++
                            } else {
                                drowned++
                            }
                        } else {
                            displacedUnits.add(u)
                        }
                    }
                    workingUnits = displacedUnits
                    val phaseLabel = if (nextCycle == 12) "Day 3 Dawn" else "Day 3 Evening"
                    val dispNote = buildString {
                        if (steppedOut > 0) append(" ($steppedOut stepped out)")
                        if (drowned > 0) append(" ($drowned eliminated—trapped)")
                    }
                    scenarioAlerts.add("Endless Rain ($phaseLabel): ${newlyDeepHexes.size} Shell Hole(s) filled to impassable Deep Water$dispNote.")
                }
            }
        }

        // Scenario 4: The Spanish Flu (1918) — Midnight Attrition (Cycles 5, 11, 17 -> 0-indexed 4, 10, 16)
        if (state.hasScenario(ScenarioType.SPANISH_FLU) && nextSlot == CycleSlot.MIDNIGHT_0000) {
            var squadLosses = 0
            var squadsEliminated = 0
            var snipersLost = 0
            val survivingUnits = mutableListOf<UnitPiece>()
            for (u in workingUnits) {
                if (u.isSniper) {
                    val roll = rng.nextInt(1, 7)
                    if (roll == 1) {
                        snipersLost++
                    } else {
                        survivingUnits.add(u)
                    }
                } else {
                    val newStr = u.strength - 1
                    squadLosses++
                    if (newStr > 0) {
                        survivingUnits.add(u.copy(strength = newStr))
                    } else {
                        squadsEliminated++
                    }
                }
            }
            workingUnits = survivingUnits
            val sniperNote = if (snipersLost > 0) ", $snipersLost Sniper(s) succumbed (rolled 1)" else ""
            scenarioAlerts.add("Spanish Flu (00:00 Midnight): All squads lost 1 Strength ($squadLosses hit, $squadsEliminated eliminated$sniperNote).")
        }

        // Grant +1 Artillery Marker (hoard up to 3); Flares reset at 08:00 Dawn, granted (2) at 20:00 Evening
        val updatedPools = state.teamPools.mapValues { (_, pool) ->
            val newArtillery = min(3, pool.artilleryMarkers + 1)
            val newFlares = when (nextSlot) {
                CycleSlot.EVENING_2000 -> 2
                CycleSlot.DAWN_0800 -> 0
                else -> pool.flaresRemaining
            }
            pool.copy(artilleryMarkers = newArtillery, flaresRemaining = newFlares)
        }

        val updatedFlares = if (nextSlot == CycleSlot.DAWN_0800) emptyList() else state.flares

        var nextOrder = state.turnOrderIndices
        var initReport: DiceRollReport? = null
        if (isNewDay) {
            val (order, report) = rollDayInitiative(state.players, nextDay, rng)
            nextOrder = order
            initReport = report
        }

        // Scenario 2: Retrieving the Wounded triggers at 08:00 Dawn of Day 3 (Cycle 12, 0-indexed = start of Cycle 13)
        // First team in Day 3 initiative places their OPPONENT's wounded soldier first, then vice-versa.
        val pendingWounded = if (state.hasScenario(ScenarioType.RETRIEVING_WOUNDED) && nextCycle == 12) {
            val firstTeam = state.players[nextOrder.first()].teamId
            listOf(1 - firstTeam, firstTeam)
        } else {
            emptyList()
        }

        val firstPlayerId = state.players[nextOrder.first()].id
        val baseNextState = state.copy(
            day = nextDay,
            cycleIndex = nextCycle,
            phase = TurnPhase.OCCUPATION,
            turnOrderIndices = nextOrder,
            activeOrderSlot = 0,
            tiles = workingTiles,
            units = workingUnits,
            flares = updatedFlares,
            gasClouds = updatedGasClouds,
            prevailingWindDirection = newPrevailingWind,
            observerWindageDie = null,
            pendingSmallArmsDamage = emptyMap(),
            teamPools = updatedPools,
            remainingMp = state.maxOccupationMp,
            excavationsUsedThisTurn = 0,
            movedUnitIdsThisPhase = emptySet(),
            selectedUnitId = null,
            pendingArtilleryTargets = emptyList(),
            artilleryFiredByTeamThisCycle = emptySet(),
            pendingWoundedPlacementTeams = pendingWounded,
            lastDiceRoll = initReport ?: state.lastDiceRoll,
            lastBlastHexes = emptySet(),
            actionStage = ActionStage.FLARES,
            subMode = if (pendingWounded.isNotEmpty()) ActionSubMode.PLACE_WOUNDED else ActionSubMode.EXCAVATE
        )
        var nextState = baseNextState.copy(
            remainingExcavations = excavationAllowanceForPlayer(baseNextState, firstPlayerId)
        )

        val cycleBanner = "Day $nextDay · ${nextSlot.fullLabel} (${if (nextSlot.isDarkness) "Darkness" else "Daylight"})"
        nextState = nextState.appendLog("=== $cycleBanner ===", isAlert = true)
        if (initReport != null) {
            nextState = nextState.appendLog(initReport.summary)
        }
        if (nextSlot == CycleSlot.EVENING_2000) {
            nextState = nextState.appendLog("Night falls: each side receives 2 Flares for the 3 Darkness Cycles.")
        }
        if (pendingWounded.isNotEmpty()) {
            nextState = nextState.appendLog("Scenario 2: Place each opponent's Wounded Soldier token in No Man's Land!", isAlert = true)
        }
        for (alert in scenarioAlerts) {
            nextState = nextState.appendLog(alert, isAlert = true)
        }
        return nextState.checkEliminationVictory()
    }

    fun defaultSubModeFor(phase: TurnPhase, isDarkness: Boolean): ActionSubMode = when (phase) {
        TurnPhase.OCCUPATION -> ActionSubMode.EXCAVATE
        TurnPhase.CONSTRUCTION -> ActionSubMode.CONSTRUCT_MG_NEST
        TurnPhase.ACTION -> if (isDarkness) ActionSubMode.LAUNCH_FLARE else ActionSubMode.FIRE_WEAPON
        TurnPhase.REDEPLOYMENT -> ActionSubMode.MOVE
    }

    // -------------------------------------------------------------------------
    // VICTORY POINTS, TRUCE & ARMISTICE
    // -------------------------------------------------------------------------

    fun calculateScores(state: GameState): List<ScoreBreakdown> {
        return listOf(0, 1).map { teamId ->
            // Official Rulebook Section 5: 1 VP per point of remaining squad strength ON THE BOARD (Snipers excluded)
            val strengthVp = state.units
                .filter { it.teamId == teamId && !it.isSniper && it.position != null }
                .sumOf { it.strength }

            // Strategic Ground: +3 VP for each central Ruin or Bridge occupied
            val strategicVp = state.units
                .filter { it.teamId == teamId && it.position != null }
                .count { u ->
                    val tile = state.tiles[u.position]
                    tile != null && tile.isCentralStrategic &&
                        (tile.terrain == TerrainType.RUINS || tile.terrain == TerrainType.BRIDGE)
                } * 3

            val bonusVp = state.teamPools[teamId]?.bonusVp ?: 0
            ScoreBreakdown(
                teamId = teamId,
                teamName = state.teamName(teamId),
                remainingStrengthVp = strengthVp,
                strategicGroundVp = strategicVp,
                scenarioBonusVp = bonusVp
            )
        }
    }

    fun toggleTruce(state: GameState): GameState {
        val next = !state.truceActive
        return state.copy(truceActive = next)
            .appendLog(
                if (next) "Mutual Truce declared — Action Phases will pass without combat."
                else "Truce ended — hostilities resume!",
                isAlert = true
            )
    }

    fun declareArmistice(state: GameState, rng: Random = Random.Default): GameState {
        // Rulebook: Armistice allowed after at least one full 24-hour Day has passed (cycleIndex >= 6)
        if (state.cycleIndex < 6) return state
        return concludeGame(state, "Mutual Armistice signed on Day ${state.day} (${state.currentCycleSlot.fullLabel}).", rng)
    }

    private fun GameState.checkEliminationVictory(): GameState {
        if (isGameOver) return this
        val team0Alive = units.any { it.teamId == 0 }
        val team1Alive = units.any { it.teamId == 1 }
        if (team0Alive && team1Alive) return this

        val whenLabel = "Day $day (${currentCycleSlot.fullLabel})"
        val reason = when {
            !team0Alive && !team1Alive ->
                "Mutual Annihilation — both forces were completely eliminated on $whenLabel."
            !team0Alive ->
                "${teamName(0)} was completely eliminated on $whenLabel. ${teamName(1)} claims Decisive Victory!"
            else ->
                "${teamName(1)} was completely eliminated on $whenLabel. ${teamName(0)} claims Decisive Victory!"
        }
        return copy(
            isGameOver = true,
            gameOverReason = reason,
            winnerTeamIdOverride = when {
                !team0Alive && team1Alive -> 1
                team0Alive && !team1Alive -> 0
                else -> null
            },
            pendingArtilleryTargets = emptyList(),
            selectedUnitId = null
        ).appendLog("END OF BATTLE: $reason", isAlert = true)
    }

    fun concludeGame(state: GameState, reason: String, rng: Random = Random.Default): GameState {
        val resolved = applySimultaneousSmallArmsCasualties(state)
        if (resolved.isGameOver) return resolved
        val scores = calculateScores(resolved)
        val a = scores[0]
        val b = scores[1]
        if (a.totalVp != b.totalVp) {
            val winnerTeamId = if (a.totalVp > b.totalVp) 0 else 1
            val verdict = if (winnerTeamId == 0) {
                "${a.teamName} prevails (${a.totalVp} VP to ${b.totalVp} VP)."
            } else {
                "${b.teamName} prevails (${b.totalVp} VP to ${a.totalVp} VP)."
            }
            return resolved.copy(
                isGameOver = true,
                gameOverReason = "$reason $verdict",
                winnerTeamIdOverride = winnerTeamId
            ).appendLog("ARMISTICE / END OF BATTLE: $verdict", isAlert = true)
        }

        // Official Rulebook p.10: Tie-Breaker (Orders from High Command)
        var rollA = rng.nextInt(1, 7)
        var rollB = rng.nextInt(1, 7)
        while (rollA == rollB) {
            rollA = rng.nextInt(1, 7)
            rollB = rng.nextInt(1, 7)
        }
        val winnerTeamId = if (rollA > rollB) 0 else 1
        val loserTeamId = 1 - winnerTeamId
        val winnerName = resolved.teamName(winnerTeamId)
        val loserName = resolved.teamName(loserTeamId)
        val verdict = "Tied at ${a.totalVp} VP! Orders from High Command tie-breaker ($rollA vs $rollB): $loserName is ordered over the top — $winnerName prevails."
        val tieReport = DiceRollReport.InitiativeRoll(
            title = "Tie-Breaker: Orders from High Command",
            summary = verdict,
            rolls = listOf(a.teamName to rollA, b.teamName to rollB)
        )
        return resolved.copy(
            isGameOver = true,
            gameOverReason = "$reason $verdict",
            winnerTeamIdOverride = winnerTeamId,
            lastDiceRoll = tieReport
        ).appendLog("HIGH COMMAND TIE-BREAKER: $verdict", isAlert = true)
    }

    private fun GameState.appendLog(message: String, isAlert: Boolean = false): GameState {
        val entry = CombatLogEntry(
            id = nextLogId,
            timestamp = "D$day ${currentCycleSlot.timeLabel}",
            message = message,
            isAlert = isAlert
        )
        return copy(
            combatLog = (listOf(entry) + combatLog).take(60),
            nextLogId = nextLogId + 1
        )
    }
}
