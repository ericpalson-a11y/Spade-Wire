package com.example.game

import kotlin.random.Random

/**
 * Tactical Western Front AI Commander that obeys every rule of RulesEngine:
 * digs zigzagging earthworks, establishes Forward Observers & Listening Posts,
 * builds MG Nests & Barbed Wire, illuminates night sectors with Flares, fires
 * artillery/barrages with friendly-fire awareness, and merges depleted squads.
 */
object AiCommander {

    fun executeNextStep(state: GameState, rng: Random = Random.Default): GameState {
        if (state.isGameOver) return state

        // Scenario 2: If Wounded Soldier placement is pending, place it strategically
        if (state.pendingWoundedPlacementTeams.isNotEmpty()) {
            val valid = RulesEngine.validWoundedPlacementHexes(state)
            if (valid.isNotEmpty()) {
                val targetTeam = state.pendingWoundedPlacementTeams.first()
                val enemyEdge = RulesEngine.teamStagingEdgeHexes(state, targetTeam)
                // Place farther from opponent's staging edge & closer to center
                val best = valid.maxByOrNull { c ->
                    val distToEnemyEdge = enemyEdge.minOfOrNull { it.distanceTo(c) } ?: 5
                    distToEnemyEdge * 2 - c.distanceTo(HexCoord(0, 0))
                } ?: valid.first()
                return RulesEngine.placeOpponentWounded(state, best)
            }
        }

        val player = state.activePlayer
        if (!player.isAi) return state

        return when (state.phase) {
            TurnPhase.OCCUPATION -> executeOccupationTurn(state, rng)
            TurnPhase.CONSTRUCTION -> executeConstructionTurn(state)
            TurnPhase.ACTION -> executeActionTurn(state, rng)
            TurnPhase.REDEPLOYMENT -> executeRedeploymentTurn(state)
        }
    }

    private fun executeOccupationTurn(initial: GameState, rng: Random): GameState {
        var state = initial
        val player = state.activePlayer
        val objective = primaryObjectiveHex(state, player)

        // 1. Excavate zigzagging trenches advancing toward objective (Official Rulebook Phase 1 order)
        var safety = 0
        while (state.remainingExcavations > 0 && safety < 8) {
            safety++
            val valid = RulesEngine.validExcavationHexes(state, player)
            if (valid.isEmpty()) break

            val best = valid.maxByOrNull { coord ->
                val distObj = coord.distanceTo(objective)
                val straightPairs = (0..2).count { dirIdx ->
                    val a = coord + HexMath.DIRECTIONS[dirIdx]
                    val b = coord + HexMath.DIRECTIONS[dirIdx + 3]
                    (state.tiles[a]?.terrain == TerrainType.TRENCH) &&
                        (state.tiles[b]?.terrain == TerrainType.TRENCH)
                }
                val adjacentFriendlyTrench = coord.neighbors().count {
                    state.tiles[it]?.terrain == TerrainType.TRENCH
                }
                val bonusUnderFriendly = if (state.unitAt(coord)?.teamId == player.teamId) 10 else 0
                val distScore = (20 - distObj) * 5
                val zigzagPenalty = straightPairs * 4
                val branchBonus = if (adjacentFriendlyTrench in 1..2) 3 else 0
                distScore + bonusUnderFriendly + branchBonus - zigzagPenalty + rng.nextInt(0, 3)
            } ?: break

            state = RulesEngine.excavateHex(state, best)
        }

        // Scenario 5: Construct free Sector HQ dugout by Day 1 Dusk (Cycle 3) once a trench reaches 2+ hexes in
        if (state.hasScenario(ScenarioType.SECTOR_HQ) && state.cycleIndex <= 2 && !state.playerHasSectorHq(player.id)) {
            val hqCandidates = RulesEngine.validSectorHqHexes(state, player)
            if (hqCandidates.isNotEmpty()) {
                val bestHq = hqCandidates.maxByOrNull { coord ->
                    // Pick a well-protected spot slightly closer to our rear trenches
                    val enemyAvg = enemyAverageHex(state, player.teamId)
                    coord.distanceTo(enemyAvg) * 2 - coord.distanceTo(HexCoord(0, 0))
                } ?: hqCandidates.first()
                state = RulesEngine.placeSectorHq(state, bestHq)
            }
        }

        // 2. Deploy staged units onto favorable border trench/open hexes
        val maxToDeployThisTurn = if (state.cycleIndex == 0) 4 else 2
        var deployed = 0
        while (state.remainingMp > 0 && deployed < maxToDeployThisTurn) {
            val staged = state.stagedUnitsFor(player.id)
            if (staged.isEmpty()) break
            val deployHexes = RulesEngine.validDeployHexes(state, player)
            if (deployHexes.isEmpty()) break

            val nextUnit = staged.firstOrNull { !it.isSniper }
                ?: staged.firstOrNull { it.isSniper && state.cycleIndex >= 1 }
                ?: staged.first()

            val bestHex = deployHexes.keys.maxByOrNull { c ->
                val t = state.tiles[c]?.terrain
                val trenchBonus = if (t?.isExcavated() == true) 15 else 0
                val distBonus = (18 - c.distanceTo(objective)) * 2
                trenchBonus + distBonus
            } ?: break

            state = RulesEngine.deployStagedUnit(state, nextUnit.id, bestHex)
            deployed++
        }

        // 3. Move deployed units toward trenches, MG nests, Ruins, or scenario objectives
        val myUnits = state.units
            .filter { it.playerId == player.id && it.position != null }
            .sortedByDescending { if (it.carryingAirmanIntel || it.escortingWoundedTeamId != null) 100 else it.strength }

        for (u in myUnits) {
            if (state.remainingMp <= 0) break
            val latest = state.units.firstOrNull { it.id == u.id } ?: continue
            val currPos = latest.position ?: continue
            val reachable = RulesEngine.reachableHexes(state, latest)
            if (reachable.isEmpty()) continue

            val targetGoal = unitGoalHex(state, latest, objective)
            val currScore = scorePosition(state, latest, currPos, targetGoal)
            val bestDest = reachable.entries
                .map { (coord, cost) -> coord to (scorePosition(state, latest, coord, targetGoal) - cost * 0.5f) }
                .maxByOrNull { it.second }

            if (bestDest != null && bestDest.second > currScore + 1.5f) {
                state = RulesEngine.moveUnit(state, latest.id, bestDest.first)
            }
        }

        return RulesEngine.endPlayerTurn(state, rng)
    }

    private fun executeConstructionTurn(initial: GameState): GameState {
        var state = initial
        val player = state.activePlayer
        val enemyCenter = enemyAverageHex(state, player.teamId)

        val builders = state.units.filter {
            it.playerId == player.id && !it.isSniper && it.strength >= 2 && it.position != null && !it.hasConstructedThisCycle
        }

        for (builder in builders) {
            val latest = state.units.firstOrNull { it.id == builder.id } ?: continue

            // Priority 1: Build MG Nest on forward trench hex facing enemy
            val mgTargets = RulesEngine.validConstructionTargets(state, latest, ConstructionKind.MG_NEST)
            val existingMgCount = state.tiles.values.count { it.terrain == TerrainType.MG_NEST }
            if (mgTargets.isNotEmpty() && existingMgCount < 6) {
                val bestMg = mgTargets.minByOrNull { it.distanceTo(enemyCenter) }
                if (bestMg != null) {
                    state = RulesEngine.performConstruction(state, latest.id, bestMg, ConstructionKind.MG_NEST)
                    continue
                }
            }

            // Priority 2: Disarm blocking minefield near center
            val mineTargets = RulesEngine.validConstructionTargets(state, latest, ConstructionKind.DISARM_MINE)
            if (mineTargets.isNotEmpty()) {
                state = RulesEngine.performConstruction(state, latest.id, mineTargets.first(), ConstructionKind.DISARM_MINE)
                continue
            }

            // Priority 3: Place Barbed Wire on open hexes between our trench and enemy
            val wireTargets = RulesEngine.validConstructionTargets(state, latest, ConstructionKind.BARBED_WIRE)
            val forwardWire = wireTargets.filter { c ->
                val t = state.tiles[c]?.terrain
                t == TerrainType.OPEN_GROUND && c.distanceTo(enemyCenter) < (latest.position?.distanceTo(enemyCenter) ?: 99)
            }
            if (forwardWire.isNotEmpty() && latest.strength >= 4) {
                state = RulesEngine.performConstruction(state, latest.id, forwardWire.first(), ConstructionKind.BARBED_WIRE)
            }
        }

        return RulesEngine.endPlayerTurn(state)
    }

    private fun executeActionTurn(initial: GameState, rng: Random): GameState {
        var state = initial
        val player = state.activePlayer
        val teamId = player.teamId
        val enemies = state.units.filter { it.teamId != teamId && it.position != null }

        // 1. Flares (Darkness Only): illuminate clusters of unlit enemies
        if (state.isDarkness && state.activeTeamPool.flaresRemaining > 0 && enemies.isNotEmpty()) {
            val unlitEnemies = enemies.filter { e ->
                e.position != null && !RulesEngine.isHexObservedForArtillery(state, e.position, teamId)
            }
            if (unlitEnemies.isNotEmpty()) {
                val flareTarget = unlitEnemies.maxByOrNull { e ->
                    val p = e.position!!
                    enemies.count { other -> other.position != null && other.position.distanceTo(p) <= 2 }
                }?.position
                if (flareTarget != null) {
                    state = RulesEngine.launchFlare(state, flareTarget, rng)
                }
            }
        }

        // 2. Artillery & Gas Shells: Roll Forward Observer windage first if occupying Ruins by Day
        val pool = state.activeTeamPool
        if (teamId !in state.artilleryFiredByTeamThisCycle && pool.artilleryMarkers > 0) {
            if (RulesEngine.hasDaytimeForwardObserver(state, teamId) && state.observerWindageDie == null) {
                state = RulesEngine.rollObserverWindage(state, rng)
            }
            val observedEnemies = state.units
                .filter { it.teamId != teamId && it.position != null && RulesEngine.isHexObservedForArtillery(state, it.position, teamId) }
                .filter { e ->
                    // Avoid shelling right next to our own troops
                    val pos = e.position!!
                    state.units.none { f -> f.teamId == teamId && f.position != null && f.position.distanceTo(pos) <= 1 }
                }
            val mustFireBarrage = pool.artilleryMarkers >= 3
            val shouldFireSingle = observedEnemies.isNotEmpty() && (pool.artilleryMarkers == 1 && rng.nextFloat() < 0.65f || pool.artilleryMarkers == 2 && rng.nextFloat() < 0.5f)

            // Scenario 6: Consider firing a Gas Shell (1/Day) onto enemy depressed terrain (Trench/MG Nest/Shell Hole)
            val depressedEnemies = observedEnemies.filter { e ->
                val p = e.position!!
                state.tiles[p]?.terrain?.isDepressedForGas() == true &&
                    state.units.none { f -> f.teamId == teamId && f.position != null && f.position.distanceTo(p) <= 2 }
            }
            val firedGas = if (!mustFireBarrage && RulesEngine.canFireGasShell(state) && depressedEnemies.isNotEmpty() && rng.nextFloat() < 0.55f) {
                val gasTarget = depressedEnemies.maxByOrNull { e ->
                    val p = e.position!!
                    val cluster = observedEnemies.count { o -> o.position != null && o.position.distanceTo(p) <= 1 && state.tiles[o.position]?.terrain?.isDepressedForGas() == true }
                    cluster * 4 + e.strength
                }?.position
                if (gasTarget != null) {
                    val prepared = RulesEngine.toggleGasShellTarget(state.copy(pendingArtilleryTargets = emptyList()), gasTarget)
                    state = RulesEngine.fireGasShell(prepared, rng)
                    true
                } else false
            } else false

            if (!firedGas && mustFireBarrage) {
                val candidates = observedEnemies.mapNotNull { it.position }.ifEmpty {
                    HexMath.ALL_BOARD_HEXES.filter { c ->
                        RulesEngine.isHexObservedForArtillery(state, c, teamId) &&
                            state.units.none { f -> f.teamId == teamId && f.position != null && f.position.distanceTo(c) <= 2 }
                    }.sortedBy { it.distanceTo(HexCoord(0, 0)) }.take(5)
                }
                if (candidates.size >= 3) {
                    var targetState = state.copy(pendingArtilleryTargets = emptyList())
                    for (c in candidates.take(3)) {
                        targetState = RulesEngine.toggleArtilleryTarget(targetState, c)
                    }
                    state = RulesEngine.fireArtillery(targetState, rng)
                } else if (candidates.isNotEmpty()) {
                    val picks = buildList {
                        add(candidates.first())
                        val extras = candidates.first().neighbors().filter {
                            RulesEngine.isHexObservedForArtillery(state, it, teamId)
                        }
                        addAll(extras.take(3 - size))
                    }.distinct()
                    if (picks.size == 3) {
                        var targetState = state.copy(pendingArtilleryTargets = emptyList())
                        picks.forEach { targetState = RulesEngine.toggleArtilleryTarget(targetState, it) }
                        state = RulesEngine.fireArtillery(targetState, rng)
                    }
                }
            } else if (!firedGas && shouldFireSingle && observedEnemies.isNotEmpty()) {
                val enemyHqTarget = state.tiles.values.firstOrNull { tile ->
                    val ownerId = tile.sectorHqPlayerId
                    ownerId != null && !tile.sectorHqCapturedOrDestroyed &&
                        state.players.firstOrNull { it.id == ownerId }?.teamId != teamId &&
                        RulesEngine.isHexObservedForArtillery(state, tile.coord, teamId) &&
                        state.units.none { f -> f.teamId == teamId && f.position != null && f.position.distanceTo(tile.coord) <= 1 }
                }?.coord
                val bestTarget = enemyHqTarget ?: observedEnemies.maxByOrNull { e ->
                    val p = e.position!!
                    val terrainVal = if (state.tiles[p]?.terrain == TerrainType.MG_NEST) 6 else 0
                    e.strength * 2 + terrainVal
                }?.position
                if (bestTarget != null) {
                    val prepared = RulesEngine.toggleArtilleryTarget(state.copy(pendingArtilleryTargets = emptyList()), bestTarget)
                    state = RulesEngine.fireArtillery(prepared, rng)
                }
            }
        }

        // 3. Small Arms, Machine Gun Nests & Snipers (Simultaneous resolution — avoid overkilling already-doomed targets)
        val shooters = state.units.filter { it.playerId == player.id && it.position != null && !it.hasFiredThisCycle }
        for (shooter in shooters) {
            val latest = state.units.firstOrNull { it.id == shooter.id } ?: continue
            val targets = RulesEngine.validFireTargets(state, latest)
            if (targets.isEmpty()) continue

            val bestEntry = targets.entries.maxByOrNull { (coord, threshold) ->
                val enemy = state.unitAt(coord)
                val queuedDmg = enemy?.let { state.pendingSmallArmsDamage[it.id] ?: 0 } ?: 0
                val alreadyDoomedPenalty = if (enemy != null && queuedDmg >= enemy.strength) -20 else 0
                val mgBonus = if (state.tiles[coord]?.terrain == TerrainType.MG_NEST) 4 else 0
                val intelBonus = if (enemy?.carryingAirmanIntel == true) 10 else 0
                val hitEase = (if (latest.isSniper) 13 else 7) - threshold
                hitEase * 4 + mgBonus + intelBonus + alreadyDoomedPenalty
            } ?: continue

            state = RulesEngine.fireWeapon(state, latest.id, bestEntry.key, rng)
        }

        return RulesEngine.endPlayerTurn(state, rng)
    }

    private fun executeRedeploymentTurn(initial: GameState): GameState {
        var state = initial
        val player = state.activePlayer

        // 1. Merge adjacent depleted squads (Strength <= 3) of same player
        var mergedAny = true
        var guard = 0
        while (mergedAny && guard < 4) {
            mergedAny = false
            guard++
            val depleted = state.units.filter {
                it.playerId == player.id && !it.isSniper && it.strength <= 3 && it.position != null
            }
            for (u in depleted) {
                val targets = RulesEngine.validMergeTargets(state, u)
                val goodPartner = targets.firstOrNull { c ->
                    val other = state.unitAt(c)
                    other != null && other.strength + u.strength <= 6
                }
                if (goodPartner != null) {
                    state = RulesEngine.mergeSquads(state, u.id, goodPartner)
                    mergedAny = true
                    break
                }
            }
        }

        // 2. Rotate strong squads into vacant MG Nests or move exposed squads into cover
        val myUnits = state.units.filter { it.playerId == player.id && it.position != null }
        val objective = primaryObjectiveHex(state, player)
        for (u in myUnits) {
            if (state.remainingMp <= 0) break
            val latest = state.units.firstOrNull { it.id == u.id } ?: continue
            val currPos = latest.position ?: continue
            val currTile = state.tiles[currPos] ?: continue
            // If already in MG Nest or Ruins or Trench, stay unless carrying intel back
            if (!latest.carryingAirmanIntel && latest.escortingWoundedTeamId == null &&
                (currTile.terrain == TerrainType.MG_NEST || currTile.terrain == TerrainType.RUINS)
            ) continue

            val reachable = RulesEngine.reachableHexes(state, latest)
            val goal = unitGoalHex(state, latest, objective)
            val currScore = scorePosition(state, latest, currPos, goal)
            val best = reachable.entries
                .map { (c, cost) -> c to (scorePosition(state, latest, c, goal) - cost * 0.6f) }
                .maxByOrNull { it.second }

            if (best != null && best.second > currScore + 3f) {
                state = RulesEngine.moveUnit(state, latest.id, best.first)
            }
        }

        return RulesEngine.endPlayerTurn(state)
    }

    private fun primaryObjectiveHex(state: GameState, player: PlayerConfig): HexCoord {
        if (state.hasScenario(ScenarioType.DOWNED_AIRMAN) && !state.wreckageRecovered && state.wreckageHex != null) {
            return state.wreckageHex
        }
        if (state.hasScenario(ScenarioType.RETRIEVING_WOUNDED)) {
            val wt = state.woundedTokens[player.teamId]
            if (wt != null && !wt.rescued && wt.escortedByUnitId == null) {
                return wt.position
            }
        }
        val strategic = state.tiles.values
            .filter { it.isCentralStrategic && (it.terrain == TerrainType.RUINS || it.terrain == TerrainType.BRIDGE) }
            .minByOrNull { c ->
                val edge = HexMath.edgeHexSet(player.stagingEdge)
                edge.minOfOrNull { it.distanceTo(c.coord) } ?: 9
            }
        return strategic?.coord ?: HexCoord(0, 0)
    }

    private fun unitGoalHex(state: GameState, unit: UnitPiece, defaultObj: HexCoord): HexCoord {
        if (unit.carryingAirmanIntel || unit.escortingWoundedTeamId != null) {
            val trenches = RulesEngine.continuousFriendlyTrenches(state, unit.teamId)
            val pos = unit.position ?: return defaultObj
            return trenches.minByOrNull { it.distanceTo(pos) }
                ?: HexMath.EDGE_HEXES[state.players.first { it.id == unit.playerId }.stagingEdge]?.get(4)
                ?: defaultObj
        }
        return defaultObj
    }

    private fun scorePosition(state: GameState, unit: UnitPiece, coord: HexCoord, goal: HexCoord): Float {
        val tile = state.tiles[coord] ?: return -100f
        var score = (20 - coord.distanceTo(goal)) * 2.5f
        score += tile.terrain.coverModifier * 3.0f
        if (!unit.isSniper && tile.terrain == TerrainType.MG_NEST) score += 16f
        if (tile.terrain == TerrainType.RUINS) score += if (tile.isCentralStrategic) 14f else 9f
        if (tile.terrain == TerrainType.BRIDGE && tile.isCentralStrategic) score += 10f
        if (unit.isSniper && tile.terrain == TerrainType.GREEN_THICKET) score += 12f
        if (unit.isSniper && tile.terrain == TerrainType.OPEN_GROUND && !state.isDarkness) score -= 14f
        if (coord == state.wreckageHex && !state.wreckageRecovered && !unit.isSniper) score += 25f
        val hqOwnerId = tile.sectorHqPlayerId
        if (!unit.isSniper && hqOwnerId != null && !tile.sectorHqCapturedOrDestroyed) {
            val hqOwnerTeam = state.players.firstOrNull { it.id == hqOwnerId }?.teamId
            if (hqOwnerTeam != null && hqOwnerTeam != unit.teamId) score += 32f
        }
        if (tile.hasBarbedWire) score -= 4f
        return score
    }

    private fun enemyAverageHex(state: GameState, myTeamId: Int): HexCoord {
        val enemies = state.units.filter { it.teamId != myTeamId && it.position != null }
        if (enemies.isEmpty()) return HexCoord(0, 0)
        val avgQ = enemies.map { it.position!!.q }.average().toInt()
        val avgR = enemies.map { it.position!!.r }.average().toInt()
        val candidate = HexCoord(avgQ, avgR)
        return if (candidate.isOnBoard()) candidate else HexCoord(0, 0)
    }
}
