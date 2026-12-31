package com.example

import androidx.compose.ui.graphics.Color
import com.example.game.ActionStage
import com.example.game.BoardEdge
import com.example.game.CampaignEngine
import com.example.game.GameMode
import com.example.game.HexCoord
import com.example.game.HexMath
import com.example.game.HexTile
import com.example.game.MapPreset
import com.example.game.MapPresets
import com.example.game.RulesEngine
import com.example.game.ScenarioType
import com.example.game.SectorId
import com.example.game.SectorOwner
import com.example.game.StagingAlignment
import com.example.game.TerrainType
import com.example.game.TurnPhase
import com.example.ui.components.computeTileRenderedColor
import com.example.ui.components.perceivedLuminance
import com.example.ui.components.raindropColorForBackgroundLuminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ExampleUnitTest {

    @Test
    fun boardHasExactly271HexesAndSixDisjointNineHexEdges() {
        assertEquals(271, HexMath.ALL_BOARD_HEXES.size)
        val allEdgeHexes = BoardEdge.entries.flatMap { HexMath.EDGE_HEXES.getValue(it) }
        BoardEdge.entries.forEach { edge ->
            assertEquals(9, HexMath.EDGE_HEXES.getValue(edge).size)
        }
        assertEquals(54, allEdgeHexes.toSet().size)
    }

    @Test
    fun flareIlluminatesExactly13HexesOnCenter() {
        val lit = HexMath.flareIlluminatedHexes(HexCoord(0, 0))
        assertEquals(13, lit.size)
        assertTrue(HexCoord(0, 0) in lit)
        // Off-axis distance 2 hex (1, 1) must stay in shadow
        assertFalse(HexCoord(1, 1) in lit)
        // Straight axis distance 2 hex (2, 0) must be lit
        assertTrue(HexCoord(2, 0) in lit)
    }

    @Test
    fun trenchBendBlocksArtilleryLineOfSightBlast() {
        val tiles = MapPresets.buildTiles(MapPreset.BLANK_BOARD).toMutableMap()
        // Build straight trench along (0,0) -> (1,0) -> (2,0) then bend to (2,1)
        val trenchHexes = listOf(HexCoord(0, 0), HexCoord(1, 0), HexCoord(2, 0), HexCoord(2, 1))
        trenchHexes.forEach { c -> tiles[c] = tiles.getValue(c).copy(terrain = TerrainType.TRENCH) }

        var state = RulesEngine.createNewGame(
            mode = GameMode.PASS_AND_PLAY_1V1,
            scenario = ScenarioType.STANDARD_ATTRITION,
            alignment = StagingAlignment.OPPOSITE,
            customTiles = tiles,
            rng = Random(42)
        )
        // Place enemy squads along straight leg (1,0), (2,0) and around blind corner (2,1)
        val enemyUnits = state.units.filter { it.teamId == 1 && !it.isSniper }
        val positioned = state.units.map { u ->
            when (u.id) {
                enemyUnits[0].id -> u.copy(position = HexCoord(1, 0), strength = 6)
                enemyUnits[1].id -> u.copy(position = HexCoord(2, 0), strength = 6)
                enemyUnits[2].id -> u.copy(position = HexCoord(2, 1), strength = 6)
                else -> u
            }
        }
        state = state.copy(
            units = positioned,
            phase = TurnPhase.ACTION,
            turnOrderIndices = listOf(0, 1),
            activeOrderSlot = 0,
            pendingArtilleryTargets = listOf(HexCoord(0, 0))
        )

        // Find a seeded Random that produces doubles (0 drift -> Direct Hit at (0,0))
        val zeroDriftRng = object : Random() {
            private val seq = intArrayOf(1, 3, 3) // white=1, red1=3, red2=3 -> drift 0
            private var i = 0
            override fun nextBits(bitCount: Int): Int = 0
            override fun nextInt(from: Int, until: Int): Int = seq[(i++) % seq.size]
        }

        val after = RulesEngine.fireArtillery(state, zeroDriftRng)
        val uDist1 = after.unitAt(HexCoord(1, 0))
        val uDist2 = after.unitAt(HexCoord(2, 0))
        val uBlindCorner = after.unitAt(HexCoord(2, 1))

        assertEquals(1, uDist1?.strength) // 6 - (6 - 1) = 1
        assertEquals(2, uDist2?.strength) // 6 - (6 - 2) = 2
        assertEquals(6, uBlindCorner?.strength) // Completely blocked by bend!
    }

    @Test
    fun team2v2ScalesForcesAndAllowances() {
        val state = RulesEngine.createNewGame(
            mode = GameMode.TEAM_2V2_COOP,
            scenario = ScenarioType.STANDARD_ATTRITION,
            alignment = StagingAlignment.CROSSFIRE_2V2,
            customTiles = MapPresets.buildTiles(MapPreset.SOMME_SECTOR),
            rng = Random(7)
        )
        assertEquals(4, state.players.size)
        assertEquals(2, state.currentExcavationAllowance)
        assertEquals(6, state.maxOccupationMp)
        assertEquals(3, state.maxRedeployMp)
        // Each player has 5 squads + 1 sniper = 6 units -> 24 total
        assertEquals(24, state.units.size)
    }

    @Test
    fun eliminatingFinalEnemyUnitWithSmallArmsEndsGameImmediately() {
        val tiles = MapPresets.buildTiles(MapPreset.BLANK_BOARD)
        val base = RulesEngine.createNewGame(
            mode = GameMode.PASS_AND_PLAY_1V1,
            scenario = ScenarioType.STANDARD_ATTRITION,
            alignment = StagingAlignment.OPPOSITE,
            customTiles = tiles,
            rng = Random(11)
        )
        val attacker = base.units.first { it.teamId == 0 && !it.isSniper }
            .copy(position = HexCoord(0, 0), strength = 6)
        val lastEnemy = base.units.first { it.teamId == 1 && !it.isSniper }
            .copy(position = HexCoord(1, 0), strength = 1, isRevealed = true)

        val state = base.copy(
            units = listOf(attacker, lastEnemy),
            phase = TurnPhase.ACTION,
            turnOrderIndices = listOf(0, 1),
            activeOrderSlot = 0
        )

        val alwaysSixRng = object : Random() {
            override fun nextBits(bitCount: Int): Int = 0
            override fun nextInt(from: Int, until: Int): Int = until - 1
        }

        val afterFire = RulesEngine.fireWeapon(state, attacker.id, HexCoord(1, 0), alwaysSixRng)
        // Official Rulebook p.5: Small Arms resolve simultaneously at the end of Action Phase
        assertFalse("Small arms casualties queue until end of Action Phase", afterFire.isGameOver)
        assertTrue((afterFire.pendingSmallArmsDamage[lastEnemy.id] ?: 0) >= 1)

        val afterP0End = RulesEngine.endPlayerTurn(afterFire, alwaysSixRng)
        val afterActionEnd = RulesEngine.endPlayerTurn(afterP0End, alwaysSixRng)
        assertTrue(afterActionEnd.isGameOver)
        assertTrue(afterActionEnd.gameOverReason.contains("eliminated", ignoreCase = true))
        assertTrue(afterActionEnd.gameOverReason.contains("Decisive Victory", ignoreCase = true))
    }

    @Test
    fun artilleryMutualAnnihilationEndsGameImmediately() {
        val tiles = MapPresets.buildTiles(MapPreset.BLANK_BOARD)
        val base = RulesEngine.createNewGame(
            mode = GameMode.PASS_AND_PLAY_1V1,
            scenario = ScenarioType.STANDARD_ATTRITION,
            alignment = StagingAlignment.OPPOSITE,
            customTiles = tiles,
            rng = Random(19)
        )
        val lastA = base.units.first { it.teamId == 0 && !it.isSniper }
            .copy(position = HexCoord(1, 0), strength = 1)
        val lastB = base.units.first { it.teamId == 1 && !it.isSniper }
            .copy(position = HexCoord(0, 0), strength = 1)

        val state = base.copy(
            units = listOf(lastA, lastB),
            phase = TurnPhase.ACTION,
            turnOrderIndices = listOf(0, 1),
            activeOrderSlot = 0,
            pendingArtilleryTargets = listOf(HexCoord(0, 0))
        )

        val zeroDriftRng = object : Random() {
            private val seq = intArrayOf(1, 4, 4) // doubles -> direct hit at (0,0), splash 2 dmg at (1,0)
            private var i = 0
            override fun nextBits(bitCount: Int): Int = 0
            override fun nextInt(from: Int, until: Int): Int = seq[(i++) % seq.size]
        }

        val after = RulesEngine.fireArtillery(state, zeroDriftRng)
        assertTrue(after.isGameOver)
        assertTrue(after.gameOverReason.contains("Mutual Annihilation", ignoreCase = true))
    }

    @Test
    fun excavationFollowsSpadeAndWireLimitsNoCarpetingEnemyTrenchAndFillIn() {
        val state1v1 = RulesEngine.createNewGame(
            mode = GameMode.PASS_AND_PLAY_1V1,
            scenario = ScenarioType.STANDARD_ATTRITION,
            alignment = StagingAlignment.OPPOSITE,
            customTiles = MapPresets.buildTiles(MapPreset.BLANK_BOARD),
            rng = Random(23)
        )
        // Spade & Wire Rulebook Pages 3 & 11: Cycle 1 initial allotment is 3 (1v1) / 2 (2v2)
        assertEquals(3, state1v1.currentExcavationAllowance)
        assertEquals(3, state1v1.remainingExcavations)
        assertEquals(0, TerrainType.MG_NEST.exitPenalty)

        val state2v2 = RulesEngine.createNewGame(
            mode = GameMode.TEAM_2V2_COOP,
            scenario = ScenarioType.STANDARD_ATTRITION,
            alignment = StagingAlignment.CROSSFIRE_2V2,
            customTiles = MapPresets.buildTiles(MapPreset.BLANK_BOARD),
            rng = Random(29)
        )
        assertEquals(2, state2v2.currentExcavationAllowance)
        assertEquals(2, state2v2.remainingExcavations)

        // Cycle 2+: Total Fielded Squad Strength ÷ 10 (rounded down, min 1 if ≥1 squad fielded)
        val p0 = state1v1.players[0]
        val p1 = state1v1.players[1]
        val cycle2NoSquads = state1v1.copy(cycleIndex = 1)
        assertEquals(0, RulesEngine.excavationAllowanceForPlayer(cycle2NoSquads, p0.id))

        val p0Squads = state1v1.units.filter { it.playerId == p0.id && !it.isSniper }
        val units1WeakSquad = state1v1.units.map { u ->
            if (u.id == p0Squads[0].id) u.copy(position = HexCoord(0, 8), strength = 4) else u
        }
        assertEquals(1, RulesEngine.excavationAllowanceForPlayer(cycle2NoSquads.copy(units = units1WeakSquad), p0.id))

        val units25Strength = state1v1.units.map { u ->
            when (u.id) {
                p0Squads[0].id -> u.copy(position = HexCoord(0, 8), strength = 6)
                p0Squads[1].id -> u.copy(position = HexCoord(1, 7), strength = 6)
                p0Squads[2].id -> u.copy(position = HexCoord(2, 6), strength = 6)
                p0Squads[3].id -> u.copy(position = HexCoord(3, 5), strength = 6)
                p0Squads[4].id -> u.copy(position = HexCoord(4, 4), strength = 1)
                else -> u
            }
        }
        // 25 / 10 = 2
        assertEquals(2, RulesEngine.excavationAllowanceForPlayer(cycle2NoSquads.copy(units = units25Strength), p0.id))

        // Build friendly chain from p0 staging edge to distance 2 from (0,0)
        val p0StartEdge = HexMath.EDGE_HEXES.getValue(p0.stagingEdge).first()
        val p0Chain = mutableListOf(p0StartEdge)
        var cursor = p0StartEdge
        while (cursor.distanceTo(HexCoord(0, 0)) > 2) {
            cursor = cursor.neighbors().minBy { it.distanceTo(HexCoord(0, 0)) }
            p0Chain.add(cursor)
        }
        val dist1Hex = cursor.neighbors().first { it.distanceTo(HexCoord(0, 0)) == 1 }
        val friendlyUnderHex = cursor.neighbors().first { it != dist1Hex && it !in p0Chain && it.distanceTo(HexCoord(0, 0)) > 1 }

        val updatedTiles = state1v1.tiles.toMutableMap()
        p0Chain.forEach { c ->
            updatedTiles[c] = updatedTiles.getValue(c).copy(
                terrain = TerrainType.TRENCH,
                excavatedByTeamId = p0.teamId
            )
        }
        // Place enemy trench at (0,0) -> Spade & Wire forbids digging under or adjacent to an enemy trench
        updatedTiles[HexCoord(0, 0)] = updatedTiles.getValue(HexCoord(0, 0)).copy(
            terrain = TerrainType.TRENCH,
            excavatedByTeamId = p1.teamId
        )

        val friendlySquad = p0Squads[0]
        val unitsFriendlyOnly = state1v1.units.map { u ->
            if (u.id == friendlySquad.id) u.copy(position = friendlyUnderHex) else u
        }
        val testState = state1v1.copy(
            tiles = updatedTiles,
            units = unitsFriendlyOnly,
            turnOrderIndices = listOf(0, 1),
            activeOrderSlot = 0,
            remainingExcavations = 3
        )
        val valid = RulesEngine.validExcavationHexes(testState, p0)
        assertTrue("Digging under a friendly squad must be allowed", friendlyUnderHex in valid)
        assertFalse("Cannot excavate adjacent to an enemy trench", dist1Hex in valid)
        assertFalse("Cannot excavate under an enemy trench", HexCoord(0, 0) in valid)

        // Trench Geometry (No Carpeting): a trench hub already touching 3 trenches cannot accept a 4th
        val hub = HexCoord(0, 5)
        val hubNeighbors = hub.neighbors()
        val carpetTiles = state1v1.tiles.toMutableMap()
        carpetTiles[hub] = carpetTiles.getValue(hub).copy(terrain = TerrainType.TRENCH, excavatedByTeamId = p0.teamId)
        hubNeighbors.take(3).forEach { n ->
            carpetTiles[n] = carpetTiles.getValue(n).copy(terrain = TerrainType.TRENCH, excavatedByTeamId = p0.teamId)
        }
        val fourthNeighbor = hubNeighbors[3]
        assertTrue(
            "Adding a 4th trench neighbor to an existing trench must violate No Carpeting",
            RulesEngine.violatesTrenchGeometry(testState.copy(tiles = carpetTiles), fourthNeighbor)
        )

        // Filling In Trenches: spending 1 excavation fills a connected friendly trench back to Open Ground
        val fillCandidates = RulesEngine.validFillTrenchHexes(testState, p0)
        assertTrue("Connected friendly trench must be fillable", cursor in fillCandidates)
        val afterFill = RulesEngine.fillTrenchHex(testState, cursor)
        assertEquals(TerrainType.OPEN_GROUND, afterFill.tiles.getValue(cursor).terrain)
        assertEquals(2, afterFill.remainingExcavations)
    }

    @Test
    fun actionPhaseEnforcesFlaresArtillerySmallArmsOrderAndMandatoryBarrage() {
        val base = RulesEngine.createNewGame(
            mode = GameMode.PASS_AND_PLAY_1V1,
            scenario = ScenarioType.STANDARD_ATTRITION,
            alignment = StagingAlignment.OPPOSITE,
            customTiles = MapPresets.buildTiles(MapPreset.BLANK_BOARD),
            rng = Random(31)
        )
        val attacker = base.units.first { it.teamId == 0 && !it.isSniper }
            .copy(position = HexCoord(0, 0), strength = 6)
        val enemy = base.units.first { it.teamId == 1 && !it.isSniper }
            .copy(position = HexCoord(2, 0), strength = 6)
        val poolsWith3Shells = base.teamPools.toMutableMap().apply {
            this[0] = getValue(0).copy(artilleryMarkers = 3, flaresRemaining = 2)
        }

        // At 3 Artillery Markers in daylight, Creeping Barrage is mandatory
        val actionState = base.copy(
            cycleIndex = 0, // Daylight
            phase = TurnPhase.ACTION,
            actionStage = ActionStage.FLARES,
            turnOrderIndices = listOf(0, 1),
            activeOrderSlot = 0,
            units = listOf(attacker, enemy),
            teamPools = poolsWith3Shells
        )
        assertTrue("Holding 3 Artillery Markers in daylight requires a Creeping Barrage", RulesEngine.mustFireCreepingBarrageNow(actionState))

        // Firing all 3 shells advances actionStage to ARTILLERY and clears mandatory barrage
        val targeted = actionState.copy(
            pendingArtilleryTargets = listOf(HexCoord(3, 0), HexCoord(4, 0), HexCoord(5, 0))
        )
        val zeroDriftRng = object : Random() {
            override fun nextBits(bitCount: Int): Int = 0
            override fun nextInt(from: Int, until: Int): Int = 1
        }
        val afterBarrage = RulesEngine.fireArtillery(targeted, zeroDriftRng)
        assertEquals(ActionStage.ARTILLERY, afterBarrage.actionStage)
        assertFalse("Creeping Barrage requirement clears after firing", RulesEngine.mustFireCreepingBarrageNow(afterBarrage))

        // Once Artillery has been resolved, Flares can no longer be launched this turn
        val nightAfterArtillery = afterBarrage.copy(cycleIndex = 3) // Darkness
        val flareAttempt = RulesEngine.launchFlare(nightAfterArtillery, HexCoord(1, 0), zeroDriftRng)
        assertEquals("Flares must remain locked after Artillery stage", nightAfterArtillery.flares.size, flareAttempt.flares.size)

        // Firing Small Arms advances actionStage to SMALL_ARMS and locks Artillery targeting
        val afterSmallArms = RulesEngine.fireWeapon(afterBarrage, attacker.id, enemy.position!!, zeroDriftRng)
        assertEquals(ActionStage.SMALL_ARMS, afterSmallArms.actionStage)
        val poolsRefilled = afterSmallArms.teamPools.toMutableMap().apply {
            this[0] = getValue(0).copy(artilleryMarkers = 1)
        }
        val artilleryAttemptAfterSmallArms = RulesEngine.toggleArtilleryTarget(
            afterSmallArms.copy(teamPools = poolsRefilled, artilleryFiredByTeamThisCycle = emptySet()),
            HexCoord(2, 0)
        )
        assertTrue("Artillery targeting must be locked after Small Arms stage", artilleryAttemptAfterSmallArms.pendingArtilleryTargets.isEmpty())
    }

    @Test
    fun hiddenSniperIsUntargetableAtRangeOneAndOnBoardScoringExcludesStaged() {
        val base = RulesEngine.createNewGame(
            mode = GameMode.PASS_AND_PLAY_1V1,
            scenario = ScenarioType.STANDARD_ATTRITION,
            alignment = StagingAlignment.OPPOSITE,
            customTiles = MapPresets.buildTiles(MapPreset.BLANK_BOARD),
            rng = Random(37)
        )
        val attacker = base.units.first { it.teamId == 0 && !it.isSniper }
            .copy(position = HexCoord(0, 0), strength = 5)
        val stagedAlly = base.units.filter { it.teamId == 0 && !it.isSniper }[1]
            .copy(position = null, strength = 6)
        val friendlySniper = base.units.first { it.teamId == 0 && it.isSniper }
            .copy(position = HexCoord(-1, 0), strength = 1, isRevealed = false)
        val hiddenEnemySniper = base.units.first { it.teamId == 1 && it.isSniper }
            .copy(position = HexCoord(1, 0), strength = 1, isRevealed = false)

        val state = base.copy(
            cycleIndex = 0,
            phase = TurnPhase.ACTION,
            units = listOf(attacker, stagedAlly, friendlySniper, hiddenEnemySniper)
        )
        // Official Rulebook Section 3.3 & 4: Hidden Sniper cannot be targeted at ANY range until revealed
        assertNull("Hidden sniper must be untargetable even at range 1", RulesEngine.calculateHitThreshold(state, attacker, hiddenEnemySniper))

        // Once revealed, sniper at range 1 in open ground becomes targetable (range 1 + cover 0 = 1)
        val revealedSniper = hiddenEnemySniper.copy(isRevealed = true)
        assertEquals(1, RulesEngine.calculateHitThreshold(state, attacker, revealedSniper))

        // Official Rulebook Section 5: 1 VP per remaining squad strength ON THE BOARD (staged units & snipers excluded)
        val scores = RulesEngine.calculateScores(state)
        assertEquals(5, scores.first { it.teamId == 0 }.remainingStrengthVp)
        assertEquals(0, scores.first { it.teamId == 1 }.remainingStrengthVp)
    }

    @Test
    fun scenarioOneRequiresFullOccupationPhaseAndScenarioTwoPlacesOpponentWounded() {
        // Scenario 1: Downed Airman — must hold Wreckage for ONE FULL Occupation Phase (enteredCycle < cycleIndex)
        val sc1 = RulesEngine.createNewGame(
            mode = GameMode.PASS_AND_PLAY_1V1,
            scenario = ScenarioType.DOWNED_AIRMAN,
            alignment = StagingAlignment.OPPOSITE,
            customTiles = MapPresets.buildTiles(MapPreset.BLANK_BOARD),
            rng = Random(41)
        )
        val wreckHex = sc1.wreckageHex!!
        val squadSameCycle = sc1.units.first { it.teamId == 0 && !it.isSniper }
            .copy(position = wreckHex, wreckageEnteredCycle = 0)
        val enemyDeployed = sc1.units.first { it.teamId == 1 && !it.isSniper }
            .copy(position = HexCoord(4, 0))

        // End of Occupation Phase on Cycle 0 (same cycle squad entered): must NOT recover yet
        val endOccSameCycle = RulesEngine.endPlayerTurn(
            sc1.copy(
                cycleIndex = 0,
                phase = TurnPhase.OCCUPATION,
                turnOrderIndices = listOf(0, 1),
                activeOrderSlot = 1,
                units = listOf(squadSameCycle, enemyDeployed)
            ),
            Random(41)
        )
        assertFalse("Wreckage must not be recovered on the same cycle entered", endOccSameCycle.wreckageRecovered)

        // End of Occupation Phase on Cycle 1 (held full Occupation Phase since Cycle 0): MUST recover (+6 VP)
        val endOccNextCycle = RulesEngine.endPlayerTurn(
            sc1.copy(
                cycleIndex = 1,
                phase = TurnPhase.OCCUPATION,
                turnOrderIndices = listOf(0, 1),
                activeOrderSlot = 1,
                units = listOf(squadSameCycle, enemyDeployed)
            ),
            Random(41)
        )
        assertTrue("Wreckage must be recovered after holding a full Occupation Phase", endOccNextCycle.wreckageRecovered)
        assertEquals(6, endOccNextCycle.teamPools.getValue(0).bonusVp)

        // Scenario 2: Retrieving the Wounded — triggers at 08:00 Dawn of Day 3 (nextCycle == 12)
        // First team in Day 3 initiative places their OPPONENT's wounded soldier first.
        val sc2 = RulesEngine.createNewGame(
            mode = GameMode.PASS_AND_PLAY_1V1,
            scenario = ScenarioType.RETRIEVING_WOUNDED,
            alignment = StagingAlignment.OPPOSITE,
            customTiles = MapPresets.buildTiles(MapPreset.BLANK_BOARD),
            rng = Random(43)
        )
        val endDay2FinalPhase = RulesEngine.endPlayerTurn(
            sc2.copy(
                day = 2,
                cycleIndex = 11, // Last cycle of Day 2
                phase = TurnPhase.REDEPLOYMENT,
                turnOrderIndices = listOf(0, 1),
                activeOrderSlot = 1
            ),
            Random(43)
        )
        assertEquals(3, endDay2FinalPhase.day)
        assertEquals(12, endDay2FinalPhase.cycleIndex)
        val day3FirstTeam = endDay2FinalPhase.players[endDay2FinalPhase.turnOrderIndices.first()].teamId
        assertEquals(
            "Day 3 initiative winner must place their OPPONENT's wounded soldier first",
            listOf(1 - day3FirstTeam, day3FirstTeam),
            endDay2FinalPhase.pendingWoundedPlacementTeams
        )
    }

    @Test
    fun effectiveCombatRangeAccountsForCoverAndNight() {
        val tiles = MapPresets.buildTiles(MapPreset.BLANK_BOARD).toMutableMap()
        // Put a Trench at (3, 0) (cover +4 -> at dist 3 needs 7, unreachable on d6!)
        // and a Trench at (2, 0) (cover +4 -> at dist 2 needs 6, reachable by day, unreachable in dark night!)
        tiles[HexCoord(2, 0)] = tiles.getValue(HexCoord(2, 0)).copy(terrain = TerrainType.TRENCH)
        tiles[HexCoord(3, 0)] = tiles.getValue(HexCoord(3, 0)).copy(terrain = TerrainType.TRENCH)

        val base = RulesEngine.createNewGame(
            mode = GameMode.PASS_AND_PLAY_1V1,
            scenario = ScenarioType.STANDARD_ATTRITION,
            alignment = StagingAlignment.OPPOSITE,
            customTiles = tiles,
            rng = Random(43)
        )
        val squad = base.units.first { it.teamId == 0 && !it.isSniper }
            .copy(position = HexCoord(0, 0), strength = 6)
        val dayState = base.copy(units = listOf(squad), cycleIndex = 0)

        val dayRange = RulesEngine.effectiveCombatRange(dayState, squad)
        // Open ground at distance 6 needs 6+ -> reachable
        assertEquals(6, dayRange[HexCoord(-6, 0)])
        // Trench at distance 2 needs 2 + 4 = 6+ -> reachable by day
        assertEquals(6, dayRange[HexCoord(2, 0)])
        // Trench at distance 3 needs 3 + 4 = 7+ -> NOT in effective combat range
        assertFalse(HexCoord(3, 0) in dayRange)

        // Darkness (cycleIndex = 3 -> 20:00) adds +1 penalty unless flare-lit
        val nightState = dayState.copy(cycleIndex = 3)
        val nightRange = RulesEngine.effectiveCombatRange(nightState, squad)
        // Open ground at distance 6 now needs 7+ -> excluded; distance 5 needs 6+ -> included
        assertFalse(HexCoord(-6, 0) in nightRange)
        assertEquals(6, nightRange[HexCoord(-5, 0)])
        // Trench at distance 2 needs 7+ in dark -> excluded
        assertFalse(HexCoord(2, 0) in nightRange)
    }

    @Test
    fun artilleryTrenchDegradationCollapsesDirectAndAdjacentHits() {
        val tiles = MapPresets.buildTiles(MapPreset.BLANK_BOARD).toMutableMap()
        tiles[HexCoord(0, 0)] = tiles.getValue(HexCoord(0, 0)).copy(terrain = TerrainType.TRENCH, excavatedByTeamId = 1)
        tiles[HexCoord(2, 0)] = tiles.getValue(HexCoord(2, 0)).copy(terrain = TerrainType.TRENCH, excavatedByTeamId = 1)

        val base = RulesEngine.createNewGame(
            mode = GameMode.PASS_AND_PLAY_1V1,
            scenario = ScenarioType.STANDARD_ATTRITION,
            alignment = StagingAlignment.OPPOSITE,
            customTiles = tiles,
            rng = Random(51)
        )
        val ally = base.units.first { it.teamId == 0 && !it.isSniper }.copy(position = HexCoord(-5, 0), strength = 6)
        val enemyInAdjTrench = base.units.first { it.teamId == 1 && !it.isSniper }.copy(position = HexCoord(2, 0), strength = 6)

        // 1) Direct hit on trench (0,0) collapses it to OPEN_GROUND
        val directState = base.copy(
            units = listOf(ally, enemyInAdjTrench),
            phase = TurnPhase.ACTION,
            turnOrderIndices = listOf(0, 1),
            activeOrderSlot = 0,
            pendingArtilleryTargets = listOf(HexCoord(0, 0))
        )
        val zeroDriftRollSix = object : Random() {
            private val seq = intArrayOf(1, 2, 2, 6) // white=1, red=2,2 (direct hit), next roll=6
            private var i = 0
            override fun nextBits(bitCount: Int): Int = 0
            override fun nextInt(from: Int, until: Int): Int = seq[(i++) % seq.size]
        }
        val afterDirect = RulesEngine.fireArtillery(directState, zeroDriftRollSix)
        assertEquals(TerrainType.OPEN_GROUND, afterDirect.tiles.getValue(HexCoord(0, 0)).terrain)

        // 2) Shell landing adjacent to trench (2,0) at (1,0) rolls 1d6 -> on 5 or 6, trench collapses & survivor stays on Open Ground
        val adjState = base.copy(
            units = listOf(ally, enemyInAdjTrench),
            phase = TurnPhase.ACTION,
            turnOrderIndices = listOf(0, 1),
            activeOrderSlot = 0,
            pendingArtilleryTargets = listOf(HexCoord(1, 0))
        )
        val adjHitRollFive = object : Random() {
            private val seq = intArrayOf(1, 3, 3, 5) // white=1, red=3,3 (lands on 1,0), collapse roll=5
            private var i = 0
            override fun nextBits(bitCount: Int): Int = 0
            override fun nextInt(from: Int, until: Int): Int = seq[(i++) % seq.size]
        }
        val afterAdj = RulesEngine.fireArtillery(adjState, adjHitRollFive)
        assertEquals(TerrainType.SHELL_HOLE, afterAdj.tiles.getValue(HexCoord(1, 0)).terrain)
        assertEquals(TerrainType.OPEN_GROUND, afterAdj.tiles.getValue(HexCoord(2, 0)).terrain)
        val survivor = afterAdj.unitAt(HexCoord(2, 0))
        assertEquals(4, survivor?.strength) // took 2 open ground splash, remains on Open Ground
    }

    @Test
    fun scenarioThreeEndlessRainFloodsDayTwoShallowAndDayThreeDeepShellHoles() {
        val tiles = MapPresets.buildTiles(MapPreset.BLANK_BOARD).toMutableMap()
        tiles[HexCoord(0, 0)] = tiles.getValue(HexCoord(0, 0)).copy(terrain = TerrainType.TRENCH, excavatedByTeamId = 0)
        tiles[HexCoord(1, 0)] = tiles.getValue(HexCoord(1, 0)).copy(terrain = TerrainType.TRENCH, excavatedByTeamId = 0)
        tiles[HexCoord(0, 1)] = tiles.getValue(HexCoord(0, 1)).copy(terrain = TerrainType.SHELL_HOLE)

        val base = RulesEngine.createNewGame(
            mode = GameMode.PASS_AND_PLAY_1V1,
            scenario = ScenarioType.ENDLESS_RAIN,
            alignment = StagingAlignment.OPPOSITE,
            customTiles = tiles,
            rng = Random(61)
        )
        val allyInHole = base.units.first { it.teamId == 0 && !it.isSniper }.copy(position = HexCoord(0, 1), strength = 6)
        val enemy = base.units.first { it.teamId == 1 && !it.isSniper }.copy(position = HexCoord(0, -5), strength = 6)

        // Advance from end of Day 1 (cycleIndex = 5) -> Day 2 08:00 Dawn (cycleIndex = 6)
        val day2Start = RulesEngine.endPlayerTurn(
            base.copy(
                day = 1,
                cycleIndex = 5,
                phase = TurnPhase.REDEPLOYMENT,
                turnOrderIndices = listOf(0, 1),
                activeOrderSlot = 1,
                units = listOf(allyInHole, enemy)
            ),
            Random(61)
        )
        assertEquals(2, day2Start.day)
        assertTrue("Trench must be Shallow Water on Day 2", day2Start.tiles.getValue(HexCoord(0, 0)).isFloodedShallow)
        assertTrue("Shell Hole must be Shallow Water on Day 2", day2Start.tiles.getValue(HexCoord(0, 1)).isFloodedShallow)
        // Entering/moving along a flooded trench now costs 2 MP instead of 1 MP
        assertEquals(2, RulesEngine.stepMoveCost(day2Start, allyInHole, HexCoord(0, 0), HexCoord(1, 0)))

        // Advance from end of Day 2 (cycleIndex = 11) -> Day 3 08:00 Dawn (cycleIndex = 12)
        val day3Start = RulesEngine.endPlayerTurn(
            day2Start.copy(
                day = 2,
                cycleIndex = 11,
                phase = TurnPhase.REDEPLOYMENT,
                turnOrderIndices = listOf(0, 1),
                activeOrderSlot = 1
            ),
            Random(61)
        )
        assertEquals(3, day3Start.day)
        assertTrue("Shell Hole must turn Deep Water on Day 3 Dawn", day3Start.tiles.getValue(HexCoord(0, 1)).isFloodedDeep)
        assertFalse("Trench stays Shallow Water on Day 3", day3Start.tiles.getValue(HexCoord(0, 0)).isFloodedDeep)
        assertTrue("Trench stays Shallow Water on Day 3", day3Start.tiles.getValue(HexCoord(0, 0)).isFloodedShallow)
        // Squad occupying the Shell Hole must have stepped out to an adjacent passable hex
        val movedAlly = day3Start.units.first { it.id == allyInHole.id }
        assertTrue("Squad must step out of Deep Water Shell Hole", movedAlly.position != HexCoord(0, 1))
        assertEquals(1, movedAlly.position!!.distanceTo(HexCoord(0, 1)))
    }

    @Test
    fun scenarioFourSpanishFluAppliesFirstHexTaxAndMidnightAttrition() {
        val base = RulesEngine.createNewGame(
            mode = GameMode.PASS_AND_PLAY_1V1,
            scenario = ScenarioType.SPANISH_FLU,
            alignment = StagingAlignment.OPPOSITE,
            customTiles = MapPresets.buildTiles(MapPreset.BLANK_BOARD),
            rng = Random(71)
        )
        val p0Squads = base.units.filter { it.teamId == 0 && !it.isSniper }
        val deployedSquad = p0Squads[0].copy(position = HexCoord(0, 0), strength = 6)
        val stagedSquad = p0Squads[1].copy(position = null, strength = 6)
        val sniper = base.units.first { it.teamId == 0 && it.isSniper }.copy(position = HexCoord(-2, 0), strength = 1)
        val enemy = base.units.first { it.teamId == 1 && !it.isSniper }.copy(position = HexCoord(0, -5), strength = 6)

        val occState = base.copy(
            units = listOf(deployedSquad, stagedSquad, sniper, enemy),
            phase = TurnPhase.OCCUPATION,
            turnOrderIndices = listOf(0, 1),
            activeOrderSlot = 0,
            remainingMp = 3
        )
        // First hex costs +1 MP (2 MP for 1 hex, 3 MP for 2 hexes)
        val reachable = RulesEngine.reachableHexes(occState, deployedSquad)
        assertEquals(2, reachable[HexCoord(1, 0)])
        assertEquals(3, reachable[HexCoord(2, 0)])
        assertNull(reachable[HexCoord(3, 0)])

        // Midnight Attrition (transition from Cycle 3 -> Cycle 4 = 00:00 Midnight)
        val rollOneRng = object : Random() {
            override fun nextBits(bitCount: Int): Int = 0
            override fun nextInt(from: Int, until: Int): Int = from // always 1 on 1d6
        }
        val midnight = RulesEngine.endPlayerTurn(
            occState.copy(
                cycleIndex = 3,
                phase = TurnPhase.REDEPLOYMENT,
                activeOrderSlot = 1
            ),
            rollOneRng
        )
        assertEquals(4, midnight.cycleIndex)
        assertEquals(5, midnight.units.first { it.id == deployedSquad.id }.strength)
        assertEquals(5, midnight.units.first { it.id == stagedSquad.id }.strength)
        assertNull("Sniper rolling 1 at Midnight must succumb to influenza", midnight.units.firstOrNull { it.id == sniper.id })
    }

    @Test
    fun scenarioFiveSectorHqPlacementCaptureAwardsSixVpAndConfusion() {
        val tiles = MapPresets.buildTiles(MapPreset.BLANK_BOARD).toMutableMap()
        // Build continuous Allied trench from SOUTH staging edge (0,9) inward to (0,6)
        listOf(HexCoord(0, 9), HexCoord(0, 8), HexCoord(0, 7), HexCoord(0, 6)).forEach { c ->
            tiles[c] = tiles.getValue(c).copy(terrain = TerrainType.TRENCH, excavatedByTeamId = 0)
        }
        val trenchHex = HexCoord(0, 6)
        val hqHex = HexCoord(0, 5)
        val enemyTrench = HexCoord(0, 4)
        tiles[enemyTrench] = tiles.getValue(enemyTrench).copy(terrain = TerrainType.TRENCH, excavatedByTeamId = 1)

        val base = RulesEngine.createNewGame(
            mode = GameMode.PASS_AND_PLAY_1V1,
            scenario = ScenarioType.SECTOR_HQ,
            alignment = StagingAlignment.OPPOSITE,
            customTiles = tiles,
            forcedPlayer1Edge = BoardEdge.SOUTH,
            forcedPlayer2Edge = BoardEdge.NORTH,
            rng = Random(81)
        )
        val p0 = base.players[0]
        val validHq = RulesEngine.validSectorHqHexes(base, p0)
        assertTrue("Hex adjacent to friendly trench >= 2 hexes from edge must allow Sector HQ", hqHex in validHq)

        val afterPlace = RulesEngine.placeSectorHq(
            base.copy(turnOrderIndices = listOf(0, 1), activeOrderSlot = 0),
            hqHex
        )
        assertEquals(TerrainType.RUINS, afterPlace.tiles.getValue(hqHex).terrain)
        assertEquals(p0.id, afterPlace.tiles.getValue(hqHex).sectorHqPlayerId)

        // Enemy squad assaults Sector HQ from adjacent trench -> captures HQ (+6 VP & 2-Cycle Confusion!)
        val enemyAssaulter = afterPlace.units.first { it.teamId == 1 && !it.isSniper }.copy(position = enemyTrench, strength = 6)
        val allySquad = afterPlace.units.first { it.teamId == 0 && !it.isSniper }.copy(position = trenchHex, strength = 6)
        val assaultState = afterPlace.copy(
            units = listOf(allySquad, enemyAssaulter),
            phase = TurnPhase.OCCUPATION,
            turnOrderIndices = listOf(0, 1),
            activeOrderSlot = 1,
            remainingMp = 12
        )
        val afterCapture = RulesEngine.moveUnit(assaultState, enemyAssaulter.id, hqHex)
        assertTrue(afterCapture.tiles.getValue(hqHex).sectorHqCapturedOrDestroyed)
        assertEquals(6, afterCapture.teamPools.getValue(1).bonusVp)
        assertTrue("Losing Sector HQ must inflict 2-Cycle Confusion", afterCapture.isPlayerConfused(p0.id))
        assertTrue(
            "Confused squads may not move",
            RulesEngine.reachableHexes(afterCapture.copy(activeOrderSlot = 0), allySquad).isEmpty()
        )
    }

    @Test
    fun sevenSectorCampaignAppliesIsolationRuleAndFourSectorVictory() {
        var campaign = CampaignEngine.createCampaign(
            mode = GameMode.PASS_AND_PLAY_1V1,
            scenario = ScenarioType.STANDARD_ATTRITION,
            alignment = StagingAlignment.OPPOSITE
        )
        // Battle 1 starts in CENTER; Team A home = SOUTH, Team B home = NORTH
        assertEquals(SectorId.CENTER, campaign.selectedBattleSector)
        assertEquals(SectorOwner.TEAM_A, campaign.sectors[SectorId.SOUTH])
        assertEquals(SectorOwner.TEAM_B, campaign.sectors[SectorId.NORTH])

        // Team A wins Battle 1 (CENTER)
        campaign = CampaignEngine.recordBattleResult(campaign, winnerTeamId = 0)
        assertEquals(SectorOwner.TEAM_A, campaign.sectors[SectorId.CENTER])
        assertEquals(2, campaign.teamASecureCount)
        assertFalse(campaign.isCampaignOver)

        // Team A attacks NORTH_WEST and wins -> SOUTH_WEST is cut off from Central Powers (home = NORTH)
        // Isolation Rule immediately flips SOUTH_WEST to Team A -> 4 of 7 sectors -> CAMPAIGN VICTORY!
        campaign = CampaignEngine.selectNextSector(campaign, SectorId.NORTH_WEST)
        assertEquals(SectorId.NORTH_WEST, campaign.selectedBattleSector)
        val (edgeA, edgeB) = CampaignEngine.stagingEdgesForSector(campaign, SectorId.NORTH_WEST, attackerTeamId = 0)
        assertEquals(BoardEdge.SOUTH_EAST, edgeA)
        assertEquals(BoardEdge.NORTH_EAST, edgeB)

        campaign = CampaignEngine.recordBattleResult(campaign, winnerTeamId = 0)
        assertEquals("Isolation Rule must flip cut-off SOUTH_WEST sector to Team A", SectorOwner.TEAM_A, campaign.sectors[SectorId.SOUTH_WEST])
        assertEquals(4, campaign.teamASecureCount)
        assertTrue("Securing 4 of 7 sectors must win the campaign", campaign.isCampaignOver)
        assertEquals(0, campaign.winnerTeamId)
    }

    @Test
    fun artilleryImpactSmokePersistsForOneFullCycleAndExpires() {
        val base = RulesEngine.createNewGame(
            mode = GameMode.PASS_AND_PLAY_1V1,
            scenario = ScenarioType.STANDARD_ATTRITION,
            alignment = StagingAlignment.OPPOSITE,
            customTiles = MapPresets.buildTiles(MapPreset.BLANK_BOARD),
            rng = Random(91)
        )
        val ally = base.units.first { it.teamId == 0 && !it.isSniper }.copy(position = HexCoord(-5, 0), strength = 6)
        val enemy = base.units.first { it.teamId == 1 && !it.isSniper }.copy(position = HexCoord(5, 0), strength = 6)

        val actionCycle0 = base.copy(
            cycleIndex = 0,
            phase = TurnPhase.ACTION,
            turnOrderIndices = listOf(0, 1),
            activeOrderSlot = 0,
            units = listOf(ally, enemy),
            pendingArtilleryTargets = listOf(HexCoord(0, 0))
        )
        val directHitRng = object : Random() {
            override fun nextBits(bitCount: Int): Int = 0
            override fun nextInt(from: Int, until: Int): Int = 2 // white=2, red=2,2 -> direct hit on (0,0)
        }
        val afterHit = RulesEngine.fireArtillery(actionCycle0, directHitRng)
        assertEquals(0, afterHit.tiles.getValue(HexCoord(0, 0)).artillerySmokeCycle)

        // Advance through Cycle 0 Action -> Cycle 0 Redeployment -> Cycle 1 Occupation -> Cycle 1 Construction
        var curr = RulesEngine.endPlayerTurn(afterHit, Random(91)) // P1 Action
        curr = RulesEngine.endPlayerTurn(curr, Random(91)) // Cycle 0 Redeployment P0
        assertEquals(TurnPhase.REDEPLOYMENT, curr.phase)
        assertEquals(0, curr.tiles.getValue(HexCoord(0, 0)).artillerySmokeCycle)

        curr = RulesEngine.endPlayerTurn(curr, Random(91)) // Cycle 0 Redeployment P1
        curr = RulesEngine.endPlayerTurn(curr, Random(91)) // Cycle 1 Occupation P0
        assertEquals(1, curr.cycleIndex)
        assertEquals(TurnPhase.OCCUPATION, curr.phase)
        assertEquals("Smoke must persist into next cycle's Occupation phase", 0, curr.tiles.getValue(HexCoord(0, 0)).artillerySmokeCycle)

        curr = RulesEngine.endPlayerTurn(curr, Random(91)) // Cycle 1 Occupation P1
        curr = RulesEngine.endPlayerTurn(curr, Random(91)) // Cycle 1 Construction P0
        assertEquals(TurnPhase.CONSTRUCTION, curr.phase)
        assertEquals("Smoke must persist into next cycle's Construction phase", 0, curr.tiles.getValue(HexCoord(0, 0)).artillerySmokeCycle)

        // Advancing into Cycle 1 Action (1 full cycle later) expires Cycle 0 smoke cleanly
        curr = RulesEngine.endPlayerTurn(curr, Random(91)) // Cycle 1 Construction P1
        curr = RulesEngine.endPlayerTurn(curr, Random(91)) // Cycle 1 Action P0
        assertEquals(TurnPhase.ACTION, curr.phase)
        assertNull("Smoke must expire after one full cycle", curr.tiles.getValue(HexCoord(0, 0)).artillerySmokeCycle)
    }

    @Test
    fun endlessRainInvertsDropColorAtThirtyPercentThreshold() {
        // Values under 30% become white; 30% and above render black
        assertEquals(Color.White, raindropColorForBackgroundLuminance(0.0f))
        assertEquals(Color.White, raindropColorForBackgroundLuminance(0.299f))
        assertEquals(Color.Black, raindropColorForBackgroundLuminance(0.30f))
        assertEquals(Color.Black, raindropColorForBackgroundLuminance(0.75f))

        // Day Open Ground is light (>= 30%) -> black raindrops; Day Trench is dark (< 30%) -> white raindrops
        val openDay = computeTileRenderedColor(HexTile(HexCoord(0, 0), TerrainType.OPEN_GROUND), isNightCycle = false, isFlareLit = false, isListeningPost = false)
        assertEquals(Color.Black, raindropColorForBackgroundLuminance(openDay.perceivedLuminance()))

        val trenchDay = computeTileRenderedColor(HexTile(HexCoord(0, 0), TerrainType.TRENCH), isNightCycle = false, isFlareLit = false, isListeningPost = false)
        assertEquals(Color.White, raindropColorForBackgroundLuminance(trenchDay.perceivedLuminance()))

        // Night unilluminated Open Ground dims under 30% -> white raindrops; Flare-lit Open Ground stays >= 30% -> black raindrops
        val openNightDark = computeTileRenderedColor(HexTile(HexCoord(0, 0), TerrainType.OPEN_GROUND), isNightCycle = true, isFlareLit = false, isListeningPost = false)
        assertEquals(Color.White, raindropColorForBackgroundLuminance(openNightDark.perceivedLuminance()))

        val openNightFlare = computeTileRenderedColor(HexTile(HexCoord(0, 0), TerrainType.OPEN_GROUND), isNightCycle = true, isFlareLit = true, isListeningPost = false)
        assertEquals(Color.Black, raindropColorForBackgroundLuminance(openNightFlare.perceivedLuminance()))
    }

    @Test
    fun mgNestIsDeadEndSpurExcludedFromTrenchContinuityAndStopsTrenchBlast() {
        val tiles = MapPresets.buildTiles(MapPreset.BLANK_BOARD).toMutableMap()
        // Staging edge SOUTH includes (0,9); dig continuous trench (0,9) -> (0,8), then MG Nest at (0,7), then open trench at (0,6)
        tiles[HexCoord(0, 9)] = tiles.getValue(HexCoord(0, 9)).copy(terrain = TerrainType.TRENCH, excavatedByTeamId = 0)
        tiles[HexCoord(0, 8)] = tiles.getValue(HexCoord(0, 8)).copy(terrain = TerrainType.TRENCH, excavatedByTeamId = 0)
        tiles[HexCoord(0, 7)] = tiles.getValue(HexCoord(0, 7)).copy(terrain = TerrainType.MG_NEST, excavatedByTeamId = 0)
        tiles[HexCoord(0, 6)] = tiles.getValue(HexCoord(0, 6)).copy(terrain = TerrainType.TRENCH, excavatedByTeamId = 0)

        val base = RulesEngine.createNewGame(
            mode = GameMode.PASS_AND_PLAY_1V1,
            scenario = ScenarioType.STANDARD_ATTRITION,
            alignment = StagingAlignment.OPPOSITE,
            customTiles = tiles,
            forcedPlayer1Edge = BoardEdge.SOUTH,
            forcedPlayer2Edge = BoardEdge.NORTH,
            rng = Random(101)
        )
        // 1) MG Nest is excluded from continuous friendly trenches and breaks chain to (0,6)
        val continuous = RulesEngine.continuousFriendlyTrenches(base, teamId = 0)
        assertTrue(HexCoord(0, 8) in continuous)
        assertFalse("MG Nest must not count as trench continuity", HexCoord(0, 7) in continuous)
        assertFalse("Trench beyond an MG Nest must not be continuous", HexCoord(0, 6) in continuous)

        // 2) Dead-end spur: squad at (0,8) can enter MG Nest (0,7), but cannot move THROUGH (0,7) to (0,6)
        val squad = base.units.first { it.teamId == 0 && !it.isSniper }.copy(position = HexCoord(0, 8), strength = 6)
        val enemy = base.units.first { it.teamId == 1 && !it.isSniper }.copy(position = HexCoord(0, 6), strength = 6)
        val moveState = base.copy(
            units = listOf(squad),
            phase = TurnPhase.OCCUPATION,
            turnOrderIndices = listOf(0, 1),
            activeOrderSlot = 0,
            remainingMp = 2
        )
        val reachable = RulesEngine.reachableHexes(moveState, squad)
        assertEquals("Entering MG Nest directly costs 1 MP", 1, reachable[HexCoord(0, 7)])
        assertNull("Cannot pass through MG Nest to reach (0,6) in 2 MP", reachable[HexCoord(0, 6)])

        // 3) MG Nest stops trench line-of-sight artillery blast along (0,8) -> (0,7 MG) -> (0,6)
        val blastState = base.copy(
            units = listOf(squad.copy(position = HexCoord(-5, 0)), enemy),
            phase = TurnPhase.ACTION,
            turnOrderIndices = listOf(0, 1),
            activeOrderSlot = 0,
            pendingArtilleryTargets = listOf(HexCoord(0, 8))
        )
        val zeroDriftRng = object : Random() {
            private val seq = intArrayOf(1, 3, 3, 1, 1, 1) // direct hit at (0,8), no adjacent collapse
            private var i = 0
            override fun nextBits(bitCount: Int): Int = 0
            override fun nextInt(from: Int, until: Int): Int = seq[(i++) % seq.size]
        }
        val afterBlast = RulesEngine.fireArtillery(blastState, zeroDriftRng)
        assertEquals("MG Nest must stop trench LOS blast from reaching (0,6)", 6, afterBlast.unitAt(HexCoord(0, 6))?.strength)
    }

    @Test
    fun prevailingWindDriftsFlaresAndResetsAtDawnAndEvening() {
        val base = RulesEngine.createNewGame(
            mode = GameMode.PASS_AND_PLAY_1V1,
            scenario = ScenarioType.GAS_WARFARE,
            alignment = StagingAlignment.OPPOSITE,
            customTiles = MapPresets.buildTiles(MapPreset.BLANK_BOARD),
            rng = Random(107)
        )
        val nightState = base.copy(
            cycleIndex = 3, // 20:00 Evening
            phase = TurnPhase.ACTION,
            turnOrderIndices = listOf(0, 1),
            activeOrderSlot = 0,
            prevailingWindDirection = 3, // Corner Pip 3 = East (+1, 0)
            teamPools = base.teamPools.toMutableMap().apply {
                this[0] = getValue(0).copy(flaresRemaining = 2)
            }
        )
        // Launch flare with scatter die=1 (different from prevailing wind 3) and doubles (0 scatter) -> lands on (0,0)
        val scatterOneZeroDrift = object : Random() {
            private val seq = intArrayOf(1, 2, 2)
            private var i = 0
            override fun nextBits(bitCount: Int): Int = 0
            override fun nextInt(from: Int, until: Int): Int = seq[(i++) % seq.size]
        }
        val withFlare = RulesEngine.launchFlare(nightState, HexCoord(0, 0), scatterOneZeroDrift)
        assertEquals(1, withFlare.flares.size)
        assertEquals(HexCoord(0, 0), withFlare.flares.first().position)

        // End Action Phase -> Flare must drift 1 hex in Prevailing Wind direction (Pip 3), NOT scatter die (Pip 1)
        val afterP0 = RulesEngine.endPlayerTurn(withFlare, Random(107))
        val afterAction = RulesEngine.endPlayerTurn(afterP0, Random(107))
        val expectedDrift = HexCoord(0, 0) + HexMath.directionForPip(3)
        assertEquals(expectedDrift, afterAction.flares.first().position)

        // Transitioning into 08:00 Dawn (cycleIndex 5 -> 6) with Gas Warfare rolls a fresh Prevailing Wind die
        val fixedWindFiveRng = object : Random() {
            private val seq = intArrayOf(5, 6, 1) // wind=5, Day 2 initiative: 6 vs 1
            private var i = 0
            override fun nextBits(bitCount: Int): Int = 0
            override fun nextInt(from: Int, until: Int): Int = seq[(i++) % seq.size]
        }
        val atDawn = RulesEngine.endPlayerTurn(
            afterAction.copy(
                cycleIndex = 5,
                phase = TurnPhase.REDEPLOYMENT,
                activeOrderSlot = 1
            ),
            fixedWindFiveRng
        )
        assertEquals(6, atDawn.cycleIndex)
        assertEquals(5, atDawn.prevailingWindDirection)
    }

    @Test
    fun offBoardArtilleryImpactSplashesOnBoardHexesAndRollsTrenchCollapse() {
        val tiles = MapPresets.buildTiles(MapPreset.BLANK_BOARD).toMutableMap()
        // East border hex is (9, 0); neighbor 1 hex inward is (8, 0). Pip 2 steps East (+1, 0).
        tiles[HexCoord(9, 0)] = tiles.getValue(HexCoord(9, 0)).copy(terrain = TerrainType.TRENCH, excavatedByTeamId = 1)
        val base = RulesEngine.createNewGame(
            mode = GameMode.PASS_AND_PLAY_1V1,
            scenario = ScenarioType.STANDARD_ATTRITION,
            alignment = StagingAlignment.OPPOSITE,
            customTiles = tiles,
            rng = Random(113)
        )
        val ally = base.units.first { it.teamId == 0 && !it.isSniper }.copy(position = HexCoord(-5, 0), strength = 6)
        val enemyDist1 = base.units.filter { it.teamId == 1 && !it.isSniper }[0].copy(position = HexCoord(9, 0), strength = 6)
        val enemyDist2 = base.units.filter { it.teamId == 1 && !it.isSniper }[1].copy(position = HexCoord(8, 0), strength = 6)

        // Target (9,0); windage=2 (East +1,0), red=4,3 -> drift 1 -> off-board impact at (10,0)!
        // Collapse roll for adjacent trench (9,0) = 6 -> trench collapses!
        val offBoardOneRng = object : Random() {
            private val seq = intArrayOf(2, 4, 3, 6)
            private var i = 0
            override fun nextBits(bitCount: Int): Int = 0
            override fun nextInt(from: Int, until: Int): Int = seq[(i++) % seq.size]
        }
        val state = base.copy(
            units = listOf(ally, enemyDist1, enemyDist2),
            phase = TurnPhase.ACTION,
            turnOrderIndices = listOf(0, 1),
            activeOrderSlot = 0,
            pendingArtilleryTargets = listOf(HexCoord(9, 0))
        )
        val after = RulesEngine.fireArtillery(state, offBoardOneRng)
        assertEquals("Hex 1 away from off-board impact takes 2 damage", 4, after.unitAt(HexCoord(9, 0))?.strength)
        assertEquals("Hex 2 away from off-board impact takes 1 damage", 5, after.unitAt(HexCoord(8, 0))?.strength)
        assertEquals("Trench 1 hex from off-board impact collapses on 5-6", TerrainType.OPEN_GROUND, after.tiles.getValue(HexCoord(9, 0)).terrain)
        assertFalse("No Shell Hole or tile may be placed off-board", HexCoord(10, 0) in after.tiles)

        // Shell landing 3 hexes off-board at (12,0) has NO effect
        val offBoardThreeRng = object : Random() {
            private val seq = intArrayOf(2, 6, 3) // drift = 3 -> (12, 0)
            private var i = 0
            override fun nextBits(bitCount: Int): Int = 0
            override fun nextInt(from: Int, until: Int): Int = seq[(i++) % seq.size]
        }
        val afterFarOffBoard = RulesEngine.fireArtillery(state, offBoardThreeRng)
        assertEquals(6, afterFarOffBoard.unitAt(HexCoord(9, 0))?.strength)
        assertEquals(6, afterFarOffBoard.unitAt(HexCoord(8, 0))?.strength)
        assertEquals(TerrainType.TRENCH, afterFarOffBoard.tiles.getValue(HexCoord(9, 0)).terrain)
    }

    @Test
    fun forwardObserverPreRollsWindageAndReducesDriftWhenAllTargetsWithinSixHexes() {
        val tiles = MapPresets.buildTiles(MapPreset.BLANK_BOARD).toMutableMap()
        tiles[HexCoord(0, 0)] = tiles.getValue(HexCoord(0, 0)).copy(terrain = TerrainType.RUINS)
        val base = RulesEngine.createNewGame(
            mode = GameMode.PASS_AND_PLAY_1V1,
            scenario = ScenarioType.STANDARD_ATTRITION,
            alignment = StagingAlignment.OPPOSITE,
            customTiles = tiles,
            rng = Random(127)
        )
        val observer = base.units.first { it.teamId == 0 && !it.isSniper }.copy(position = HexCoord(0, 0), strength = 6)
        val enemy = base.units.first { it.teamId == 1 && !it.isSniper }.copy(position = HexCoord(5, 0), strength = 6)
        val actionState = base.copy(
            cycleIndex = 0, // Daylight
            phase = TurnPhase.ACTION,
            turnOrderIndices = listOf(0, 1),
            activeOrderSlot = 0,
            units = listOf(observer, enemy)
        )
        assertTrue(RulesEngine.hasDaytimeForwardObserver(actionState, teamId = 0))

        // Roll windage BEFORE placing Target token(s) -> Pip 2 (East +1, 0)
        val windTwoRng = object : Random() {
            override fun nextBits(bitCount: Int): Int = 0
            override fun nextInt(from: Int, until: Int): Int = 2
        }
        val withPreAimWind = RulesEngine.rollObserverWindage(actionState, windTwoRng)
        assertEquals(2, withPreAimWind.observerWindageDie)

        // Aim at (4,0) (within 6 hexes of Ruins at 0,0) -> uses pre-rolled wind 2 and reduces drift by 1!
        // Red dice: 5 and 3 -> raw drift 2 -> FO -1 -> final drift 1 East from (4,0) -> direct hit at (5,0)!
        val driftTwoRng = object : Random() {
            private val seq = intArrayOf(5, 3)
            private var i = 0
            override fun nextBits(bitCount: Int): Int = 0
            override fun nextInt(from: Int, until: Int): Int = seq[(i++) % seq.size]
        }
        val fired = RulesEngine.fireArtillery(
            withPreAimWind.copy(pendingArtilleryTargets = listOf(HexCoord(4, 0))),
            driftTwoRng
        )
        assertNull("Pre-rolled FO windage die clears after firing", fired.observerWindageDie)
        assertEquals("Shell drifted 1 East to (5,0) and cratered it", TerrainType.SHELL_HOLE, fired.tiles.getValue(HexCoord(5, 0)).terrain)
        assertNull("Enemy squad on (5,0) eliminated by direct hit", fired.unitAt(HexCoord(5, 0)))
    }

    @Test
    fun simultaneousSmallArmsAllowsBothSidesToRollAtStartingStrengthBeforeCasualtiesApply() {
        val base = RulesEngine.createNewGame(
            mode = GameMode.PASS_AND_PLAY_1V1,
            scenario = ScenarioType.STANDARD_ATTRITION,
            alignment = StagingAlignment.OPPOSITE,
            customTiles = MapPresets.buildTiles(MapPreset.BLANK_BOARD),
            rng = Random(131)
        )
        val squadA = base.units.first { it.teamId == 0 && !it.isSniper }.copy(position = HexCoord(0, 0), strength = 6)
        val squadB = base.units.first { it.teamId == 1 && !it.isSniper }.copy(position = HexCoord(1, 0), strength = 6)
        val extraA = base.units.filter { it.teamId == 0 && !it.isSniper }[1].copy(position = HexCoord(-5, 0), strength = 6)
        val extraB = base.units.filter { it.teamId == 1 && !it.isSniper }[1].copy(position = HexCoord(5, 0), strength = 6)

        val state = base.copy(
            units = listOf(squadA, squadB, extraA, extraB),
            phase = TurnPhase.ACTION,
            turnOrderIndices = listOf(0, 1),
            activeOrderSlot = 0
        )
        val alwaysSixRng = object : Random() {
            override fun nextBits(bitCount: Int): Int = 0
            override fun nextInt(from: Int, until: Int): Int = until - 1
        }
        // Player A deals 6 lethal hits to Squad B — queued, so Squad B still has Strength 6 when its turn arrives!
        val afterAFire = RulesEngine.fireWeapon(state, squadA.id, HexCoord(1, 0), alwaysSixRng)
        assertEquals(6, afterAFire.pendingSmallArmsDamage[squadB.id])
        assertEquals(6, afterAFire.unitAt(HexCoord(1, 0))?.strength)

        // Advance to Player B's turn in Phase 3 -> Squad B returns fire with its FULL starting strength of 6!
        val bTurn = RulesEngine.endPlayerTurn(afterAFire, alwaysSixRng)
        val afterBFire = RulesEngine.fireWeapon(bTurn, squadB.id, HexCoord(0, 0), alwaysSixRng)
        assertEquals(6, afterBFire.pendingSmallArmsDamage[squadA.id])

        // End Action Phase -> Both Squad A and Squad B are eliminated simultaneously!
        val afterPhase3 = RulesEngine.endPlayerTurn(afterBFire, alwaysSixRng)
        assertEquals(TurnPhase.REDEPLOYMENT, afterPhase3.phase)
        assertTrue(afterPhase3.pendingSmallArmsDamage.isEmpty())
        assertNull("Squad A eliminated when simultaneous casualties apply", afterPhase3.unitAt(HexCoord(0, 0)))
        assertNull("Squad B eliminated when simultaneous casualties apply", afterPhase3.unitAt(HexCoord(1, 0)))
    }

    @Test
    fun highCommandTieBreakerBreaksTiedVpWithWinnerOverride() {
        val base = RulesEngine.createNewGame(
            mode = GameMode.PASS_AND_PLAY_1V1,
            scenario = ScenarioType.STANDARD_ATTRITION,
            alignment = StagingAlignment.OPPOSITE,
            customTiles = MapPresets.buildTiles(MapPreset.BLANK_BOARD),
            rng = Random(137)
        )
        // Both sides have identical 6 VP on the board
        val squadA = base.units.first { it.teamId == 0 && !it.isSniper }.copy(position = HexCoord(-3, 0), strength = 6)
        val squadB = base.units.first { it.teamId == 1 && !it.isSniper }.copy(position = HexCoord(3, 0), strength = 6)
        val tiedState = base.copy(units = listOf(squadA, squadB))

        // First roll ties (3 vs 3), re-roll gives Team A = 5 vs Team B = 2 -> Team A wins tie-breaker!
        val tieThenAWinsRng = object : Random() {
            private val seq = intArrayOf(3, 3, 5, 2)
            private var i = 0
            override fun nextBits(bitCount: Int): Int = 0
            override fun nextInt(from: Int, until: Int): Int = seq[(i++) % seq.size]
        }
        val concluded = RulesEngine.concludeGame(tiedState, "End of Day 3 (Cycle 18).", tieThenAWinsRng)
        assertTrue(concluded.isGameOver)
        assertEquals("Tie-breaker must set winnerTeamIdOverride to roll winner", 0, concluded.winnerTeamIdOverride)
        assertTrue(concluded.gameOverReason.contains("High Command", ignoreCase = true))
    }

    @Test
    fun gasWarfareAndCombinedScenariosEnforceAllotmentCloudDriftAndRespiratorPenalties() {
        val tiles = MapPresets.buildTiles(MapPreset.BLANK_BOARD).toMutableMap()
        tiles[HexCoord(0, 0)] = tiles.getValue(HexCoord(0, 0)).copy(terrain = TerrainType.TRENCH, excavatedByTeamId = 1)
        tiles[HexCoord(1, 0)] = tiles.getValue(HexCoord(1, 0)).copy(terrain = TerrainType.MG_NEST, excavatedByTeamId = 1)
        tiles[HexCoord(0, 1)] = tiles.getValue(HexCoord(0, 1)).copy(terrain = TerrainType.OPEN_GROUND)

        // Combine Scenario 3 (Endless Rain) + Scenario 6 (Gas Warfare)
        val base = RulesEngine.createNewGame(
            mode = GameMode.PASS_AND_PLAY_1V1,
            scenario = ScenarioType.ENDLESS_RAIN,
            activeScenarios = setOf(ScenarioType.ENDLESS_RAIN, ScenarioType.GAS_WARFARE),
            alignment = StagingAlignment.OPPOSITE,
            customTiles = tiles,
            rng = Random(149)
        )
        assertTrue(base.hasScenario(ScenarioType.ENDLESS_RAIN))
        assertTrue(base.hasScenario(ScenarioType.GAS_WARFARE))

        val attackerA = base.units.first { it.teamId == 0 && !it.isSniper }.copy(position = HexCoord(-2, 0), strength = 6)
        val defenderInTrench = base.units.filter { it.teamId == 1 && !it.isSniper }[0].copy(position = HexCoord(0, 0), strength = 6)
        val defenderInOpen = base.units.filter { it.teamId == 1 && !it.isSniper }[1].copy(position = HexCoord(0, 1), strength = 6)

        val actionState = base.copy(
            day = 1,
            cycleIndex = 0,
            phase = TurnPhase.ACTION,
            turnOrderIndices = listOf(0, 1),
            activeOrderSlot = 0,
            prevailingWindDirection = 2, // Pip 2 = East (+1, 0)
            units = listOf(attackerA, defenderInTrench, defenderInOpen)
        )
        // Gas Shell blocked when holding 3 markers (mandatory 3-shell Creeping Barrage)
        val hoarded3 = actionState.copy(
            teamPools = actionState.teamPools.toMutableMap().apply { this[0] = getValue(0).copy(artilleryMarkers = 3) }
        )
        assertFalse("Gas Shell cannot be fired as part of a 3-shell Creeping Barrage", RulesEngine.canFireGasShell(hoarded3))

        // With 1 marker, fire Gas Shell directly onto (0,0) -> 7-hex cloud, NO cratering or trench collapse!
        val zeroDriftRng = object : Random() {
            private val seq = intArrayOf(3, 2, 2)
            private var i = 0
            override fun nextBits(bitCount: Int): Int = 0
            override fun nextInt(from: Int, until: Int): Int = seq[(i++) % seq.size]
        }
        val targeted = RulesEngine.toggleGasShellTarget(actionState, HexCoord(0, 0))
        val afterGas = RulesEngine.fireGasShell(targeted, zeroDriftRng)
        assertEquals(1, afterGas.gasClouds.size)
        assertEquals(HexCoord(0, 0), afterGas.gasClouds.first().center)
        assertEquals(2, afterGas.gasClouds.first().cyclesRemaining)
        assertEquals("Gas Shell must NOT collapse trench", TerrainType.TRENCH, afterGas.tiles.getValue(HexCoord(0, 0)).terrain)
        assertFalse("Player 0 already used their 1/Day Gas Shell", afterGas.canUseGasShellToday(0))

        // Depressed hexes (Trench & MG Nest) inside the 7-hex cloud are gassed; Open Ground is NOT
        val gassedHexes = RulesEngine.gassedDepressedHexes(afterGas)
        assertTrue(HexCoord(0, 0) in gassedHexes)
        assertTrue(HexCoord(1, 0) in gassedHexes)
        assertFalse(HexCoord(0, 1) in gassedHexes)

        // Gassed squad in Trench is immobilized (0 reachable hexes) and suffers +1 to hit when firing
        val bOcc = afterGas.copy(phase = TurnPhase.OCCUPATION, activeOrderSlot = 1, remainingMp = 12)
        assertTrue("Gassed squad in trench must be immobilized", RulesEngine.reachableHexes(bOcc, defenderInTrench).isEmpty())
        assertTrue("Open ground squad inside cloud is NOT immobilized", RulesEngine.reachableHexes(bOcc, defenderInOpen).isNotEmpty())
        // Range from (0,0) to (-2,0) is 2, target on Open Ground (+0 cover), +1 Respirator penalty = 3
        assertEquals(3, RulesEngine.calculateHitThreshold(afterGas, defenderInTrench, attackerA))

        // Advance 1 full Cycle -> Gas Cloud drifts 1 hex East (+1,0) and cyclesRemaining drops 2 -> 1
        val nextCycle = RulesEngine.endPlayerTurn(
            afterGas.copy(phase = TurnPhase.REDEPLOYMENT, activeOrderSlot = 1),
            Random(149)
        )
        assertEquals(1, nextCycle.gasClouds.size)
        assertEquals(HexCoord(1, 0), nextCycle.gasClouds.first().center)
        assertEquals(1, nextCycle.gasClouds.first().cyclesRemaining)

        // Advance 1 more Cycle -> Gas Cloud dissipates after 2 Cycles!
        val dissipated = RulesEngine.endPlayerTurn(
            nextCycle.copy(phase = TurnPhase.REDEPLOYMENT, activeOrderSlot = 1),
            Random(149)
        )
        assertTrue("Gas cloud must dissipate after 2 cycles", dissipated.gasClouds.isEmpty())
    }
}
