package com.example.data

import android.content.Context
import androidx.annotation.Keep
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.example.R
import com.example.game.BoardEdge
import com.example.game.ConstructionKind
import com.example.game.ConstructionProgress
import com.example.game.FlareToken
import com.example.game.GameMode
import com.example.game.GameState
import com.example.game.GasCloudToken
import com.example.game.HexCoord
import com.example.game.HexMath
import com.example.game.HexTile
import com.example.game.PlayerConfig
import com.example.game.RulesEngine
import com.example.game.ScenarioType
import com.example.game.TeamResourcePool
import com.example.game.TerrainType
import com.example.game.TurnPhase
import com.example.game.UnitPiece
import com.example.game.WoundedToken
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

@Keep
@IgnoreExtraProperties
data class SavedGameSlot(
    @DocumentId val id: String = "",
    val title: String = "",
    val summaryLine: String = "",
    val mode: String = GameMode.SOLO_VS_AI.name,
    val scenario: String = ScenarioType.STANDARD_ATTRITION.name,
    val day: Long = 1L,
    val cycleIndex: Long = 0L,
    val phase: String = TurnPhase.OCCUPATION.name,
    val gameOver: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

class SavedGameRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Commander must sign in with Google before accessing cloud saves.")
        check(uid == expectedUserId) { "Signed-in commander changed; refusing cross-user access." }
        return uid
    }

    fun observeSavedGames(userId: String): Flow<List<SavedGameSlot>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/savedGames"
        emitAll(
            db.collection("users").document(uid).collection("savedGames")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SavedGameSlot::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveGame(
        userId: String,
        state: GameState,
        rawTitle: String,
        existingSaveId: String? = null
    ): Result<String> {
        var docPath = "users/$userId/savedGames"
        return try {
            val uid = requireUserId(userId)
            val cleanTitle = rawTitle.trim().take(80).ifEmpty {
                "Day ${state.day} · ${state.currentCycleSlot.fullLabel}"
            }
            val collection = db.collection("users").document(uid).collection("savedGames")
            val docRef = if (!existingSaveId.isNullOrBlank()) {
                collection.document(existingSaveId)
            } else {
                collection.document()
            }
            docPath = docRef.path

            val baseFields = buildMutableFields(state, cleanTitle)

            if (!existingSaveId.isNullOrBlank()) {
                val updatePayload = baseFields + ("updatedAt" to FieldValue.serverTimestamp())
                docRef.update(updatePayload).await()
            } else {
                val createPayload = baseFields + mapOf(
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createPayload).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val op = if (existingSaveId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE
            handleFirestoreError(e, op, docPath)
            Result.failure(e)
        }
    }

    suspend fun loadGame(userId: String, saveId: String): Result<GameState> {
        val docPath = "users/$userId/savedGames/$saveId"
        return try {
            val uid = requireUserId(userId)
            require(saveId.isNotBlank()) { "Save ID must not be blank" }
            val snapshot = db.collection("users").document(uid)
                .collection("savedGames").document(saveId)
                .get()
                .await()
            val data = snapshot.data
                ?: return Result.failure(IllegalStateException("Saved battle no longer exists."))
            Result.success(deserializeGameState(data))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSavedGame(userId: String, saveId: String): Result<Unit> {
        val docPath = "users/$userId/savedGames/$saveId"
        return try {
            val uid = requireUserId(userId)
            require(saveId.isNotBlank()) { "Save ID must not be blank" }
            db.collection("users").document(uid)
                .collection("savedGames").document(saveId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private fun buildMutableFields(state: GameState, cleanTitle: String): Map<String, Any> {
        val scores = RulesEngine.calculateScores(state)
        val vpA = scores.getOrNull(0)?.totalVp ?: 0
        val vpB = scores.getOrNull(1)?.totalVp ?: 0
        val summary = "Day ${state.day} · ${state.currentCycleSlot.fullLabel} · ${state.phase.shortTitle} · A $vpA VP vs B $vpB VP"
            .take(160)

        val playersList = state.players.map { p ->
            val pMap = mutableMapOf<String, Any>(
                "id" to p.id,
                "teamId" to p.teamId,
                "name" to p.name.take(40),
                "factionTitle" to p.factionTitle.take(40),
                "colorArgb" to p.color.toArgb().toLong(),
                "aiControlled" to p.isAi,
                "stagingEdge" to p.stagingEdge.name,
                "rolledCornerPip" to p.rolledCornerPip
            )
            state.confusedUntilCycleByPlayer[p.id]?.let { until ->
                pMap["confusedUntilCycle"] = until
            }
            state.gasShellUsedDayByPlayer[p.id]?.let { usedDay ->
                pMap["gasShellUsedDay"] = usedDay
            }
            pMap
        }

        // Store only non-default tiles so every board fits cleanly & compactly
        val modifiedTilesList = state.tiles.values
            .filter { tile ->
                tile.terrain != TerrainType.OPEN_GROUND ||
                    tile.hasBarbedWire ||
                    tile.construction != null ||
                    tile.isCentralStrategic ||
                    tile.isFloodedShallow ||
                    tile.isFloodedDeep ||
                    tile.sectorHqPlayerId != null ||
                    tile.artillerySmokeCycle != null
            }
            .map { tile ->
                val map = mutableMapOf<String, Any>(
                    "q" to tile.coord.q,
                    "r" to tile.coord.r,
                    "terrain" to tile.terrain.name,
                    "hasBarbedWire" to tile.hasBarbedWire,
                    "isCentralStrategic" to tile.isCentralStrategic
                )
                tile.construction?.let { cp ->
                    map["constructionKind"] = cp.kind.name
                    map["constructionLabor"] = cp.laborAccumulated
                    map["constructionTeamId"] = cp.startedByTeamId
                }
                tile.excavatedByTeamId?.let { tid ->
                    map["excavatedByTeamId"] = tid
                }
                tile.barbedWireOwnerTeamId?.let { tid ->
                    map["barbedWireOwnerTeamId"] = tid
                }
                if (tile.isFloodedShallow) map["isFloodedShallow"] = true
                if (tile.isFloodedDeep) map["isFloodedDeep"] = true
                tile.sectorHqPlayerId?.let { pid ->
                    map["sectorHqPlayerId"] = pid
                    map["sectorHqCapturedOrDestroyed"] = tile.sectorHqCapturedOrDestroyed
                }
                tile.artillerySmokeCycle?.let { sc ->
                    map["artillerySmokeCycle"] = sc
                }
                map
            }

        val unitsList = state.units.map { u ->
            val map = mutableMapOf<String, Any>(
                "id" to u.id,
                "playerId" to u.playerId,
                "teamId" to u.teamId,
                "label" to u.label,
                "sniper" to u.isSniper,
                "strength" to u.strength,
                "hasPos" to (u.position != null),
                "firedThisCycle" to u.hasFiredThisCycle,
                "constructedThisCycle" to u.hasConstructedThisCycle,
                "revealed" to u.isRevealed,
                "carryingAirmanIntel" to u.carryingAirmanIntel
            )
            u.position?.let { pos ->
                map["posQ"] = pos.q
                map["posR"] = pos.r
            }
            u.wreckageEnteredCycle?.let { c -> map["wreckageEnteredCycle"] = c }
            u.escortingWoundedTeamId?.let { t -> map["escortingWoundedTeamId"] = t }
            state.pendingSmallArmsDamage[u.id]?.let { dmg ->
                if (dmg > 0) map["pendingSmallArmsDamage"] = dmg
            }
            map
        }

        val flaresList = state.flares.take(12).map { f ->
            mapOf(
                "id" to f.id,
                "teamId" to f.teamId,
                "q" to f.position.q,
                "r" to f.position.r,
                "driftDirection" to f.driftDirection
            )
        }

        val poolsList = listOf(0, 1).map { teamId ->
            val p = state.teamPools[teamId] ?: TeamResourcePool(teamId = teamId)
            mapOf(
                "teamId" to p.teamId,
                "artilleryMarkers" to p.artilleryMarkers,
                "flaresRemaining" to p.flaresRemaining,
                "bonusVp" to p.bonusVp,
                "airmanRecovered" to p.airmanRecovered,
                "airmanEscorted" to p.airmanEscorted,
                "woundedRescued" to p.woundedRescued
            )
        }

        val woundedList = state.woundedTokens.values.take(2).map { wt ->
            val map = mutableMapOf<String, Any>(
                "teamId" to wt.teamId,
                "q" to wt.position.q,
                "r" to wt.position.r,
                "rescued" to wt.rescued
            )
            wt.escortedByUnitId?.let { id -> map["escortedByUnitId"] = id }
            map
        }

        val gasCloudsList = state.gasClouds.take(12).map { g ->
            mapOf(
                "id" to g.id,
                "teamId" to g.teamId,
                "q" to g.center.q,
                "r" to g.center.r,
                "cyclesRemaining" to g.cyclesRemaining
            )
        }
        val activeScenarioNames = state.activeScenarios
            .filter { it != ScenarioType.STANDARD_ATTRITION }
            .map { it.name }
            .take(6)

        val mutable = mutableMapOf<String, Any>(
            "title" to cleanTitle,
            "summaryLine" to summary,
            "mode" to state.mode.name,
            "scenario" to state.scenario.name,
            "activeScenarios" to activeScenarioNames,
            "prevailingWindDirection" to state.prevailingWindDirection.coerceIn(1, 6),
            "gasClouds" to gasCloudsList,
            "day" to state.day.coerceIn(1, 3),
            "cycleIndex" to state.cycleIndex.coerceIn(0, 17),
            "phase" to state.phase.name,
            "activeOrderSlot" to state.activeOrderSlot.coerceIn(0, 3),
            "remainingMp" to state.remainingMp.coerceIn(0, 12),
            "remainingExcavations" to state.remainingExcavations.coerceIn(0, 6),
            "turnOrderIndices" to state.turnOrderIndices,
            "players" to playersList,
            "modifiedTiles" to modifiedTilesList,
            "units" to unitsList,
            "flares" to flaresList,
            "teamPools" to poolsList,
            "artilleryFiredTeams" to state.artilleryFiredByTeamThisCycle.toList().take(2),
            "wreckageRecovered" to state.wreckageRecovered,
            "hasWreckageHex" to (state.wreckageHex != null),
            "woundedTokens" to woundedList,
            "pendingWoundedPlacementTeams" to state.pendingWoundedPlacementTeams.take(2),
            "truceActive" to state.truceActive,
            "gameOver" to state.isGameOver,
            "gameOverReason" to state.gameOverReason.take(200)
        )
        state.wreckageHex?.let { wh ->
            mutable["wreckageQ"] = wh.q
            mutable["wreckageR"] = wh.r
        }
        return mutable
    }

    @Suppress("UNCHECKED_CAST")
    private fun deserializeGameState(data: Map<String, Any>): GameState {
        val mode = GameMode.entries.firstOrNull { it.name == data["mode"] as? String } ?: GameMode.SOLO_VS_AI
        val scenario = ScenarioType.entries.firstOrNull { it.name == data["scenario"] as? String }
            ?: ScenarioType.STANDARD_ATTRITION
        val phase = TurnPhase.entries.firstOrNull { it.name == data["phase"] as? String } ?: TurnPhase.OCCUPATION
        val day = ((data["day"] as? Number)?.toInt() ?: 1).coerceIn(1, 3)
        val cycleIndex = ((data["cycleIndex"] as? Number)?.toInt() ?: 0).coerceIn(0, 17)
        val activeOrderSlot = ((data["activeOrderSlot"] as? Number)?.toInt() ?: 0).coerceIn(0, 3)
        val remainingMp = ((data["remainingMp"] as? Number)?.toInt() ?: 0).coerceIn(0, 12)
        val remainingExcavations = ((data["remainingExcavations"] as? Number)?.toInt() ?: 0).coerceIn(0, 6)

        val turnOrder = (data["turnOrderIndices"] as? List<*>)
            ?.mapNotNull { (it as? Number)?.toInt() }
            ?.ifEmpty { listOf(0, 1) }
            ?: listOf(0, 1)

        val activeScenariosRaw = (data["activeScenarios"] as? List<*>)
            ?.mapNotNull { name -> ScenarioType.entries.firstOrNull { it.name == name as? String } }
            ?.filter { it != ScenarioType.STANDARD_ATTRITION }
            ?.toSet()
        val activeScenarios = activeScenariosRaw
            ?: if (scenario == ScenarioType.STANDARD_ATTRITION) emptySet() else setOf(scenario)
        val prevailingWind = ((data["prevailingWindDirection"] as? Number)?.toInt() ?: 1).coerceIn(1, 6)

        val playersRaw = (data["players"] as? List<*>)?.mapNotNull { it as? Map<String, Any?> }.orEmpty()
        val confusedUntilMap = mutableMapOf<Int, Int>()
        val gasUsedDayMap = mutableMapOf<Int, Int>()
        val players = playersRaw.mapIndexed { idx, m ->
            val edge = BoardEdge.entries.firstOrNull { it.name == m["stagingEdge"] as? String }
                ?: if (idx % 2 == 0) BoardEdge.SOUTH else BoardEdge.NORTH
            val argb = (m["colorArgb"] as? Number)?.toInt() ?: 0xFFD99B26.toInt()
            val pid = (m["id"] as? Number)?.toInt() ?: idx
            (m["confusedUntilCycle"] as? Number)?.toInt()?.let { until ->
                confusedUntilMap[pid] = until
            }
            (m["gasShellUsedDay"] as? Number)?.toInt()?.let { usedDay ->
                gasUsedDayMap[pid] = usedDay
            }
            PlayerConfig(
                id = pid,
                teamId = (m["teamId"] as? Number)?.toInt() ?: (idx % 2),
                name = (m["name"] as? String).orEmpty().ifBlank { "Commander ${idx + 1}" },
                factionTitle = (m["factionTitle"] as? String).orEmpty(),
                color = Color(argb),
                isAi = (m["aiControlled"] as? Boolean) ?: false,
                stagingEdge = edge,
                rolledCornerPip = ((m["rolledCornerPip"] as? Number)?.toInt() ?: 1).coerceIn(1, 6)
            )
        }

        // Reconstruct all 271 hexes starting from Open Ground then overlaying modifiedTiles
        val tiles = HexMath.ALL_BOARD_HEXES.associateWith { HexTile(coord = it) }.toMutableMap()
        val modTilesRaw = (data["modifiedTiles"] as? List<*>)?.mapNotNull { it as? Map<String, Any?> }.orEmpty()
        for (m in modTilesRaw) {
            val q = (m["q"] as? Number)?.toInt() ?: continue
            val r = (m["r"] as? Number)?.toInt() ?: continue
            val coord = HexCoord(q, r)
            if (!coord.isOnBoard()) continue
            val terrain = TerrainType.entries.firstOrNull { it.name == m["terrain"] as? String }
                ?: TerrainType.OPEN_GROUND
            val kindName = m["constructionKind"] as? String
            val construction = kindName?.let { kn ->
                val kind = ConstructionKind.entries.firstOrNull { it.name == kn }
                if (kind != null) {
                    ConstructionProgress(
                        kind = kind,
                        laborAccumulated = (m["constructionLabor"] as? Number)?.toInt() ?: 2,
                        startedByTeamId = (m["constructionTeamId"] as? Number)?.toInt() ?: 0
                    )
                } else null
            }
            tiles[coord] = HexTile(
                coord = coord,
                terrain = terrain,
                hasBarbedWire = (m["hasBarbedWire"] as? Boolean) ?: false,
                barbedWireOwnerTeamId = (m["barbedWireOwnerTeamId"] as? Number)?.toInt(),
                construction = construction,
                isCentralStrategic = (m["isCentralStrategic"] as? Boolean) ?: false,
                excavatedByTeamId = (m["excavatedByTeamId"] as? Number)?.toInt(),
                isFloodedShallow = (m["isFloodedShallow"] as? Boolean) ?: false,
                isFloodedDeep = (m["isFloodedDeep"] as? Boolean) ?: false,
                sectorHqPlayerId = (m["sectorHqPlayerId"] as? Number)?.toInt(),
                sectorHqCapturedOrDestroyed = (m["sectorHqCapturedOrDestroyed"] as? Boolean) ?: false,
                artillerySmokeCycle = (m["artillerySmokeCycle"] as? Number)?.toInt()
            )
        }

        val unitsRaw = (data["units"] as? List<*>)?.mapNotNull { it as? Map<String, Any?> }.orEmpty()
        val pendingSmallArmsMap = mutableMapOf<String, Int>()
        val units = unitsRaw.mapIndexed { idx, m ->
            val hasPos = (m["hasPos"] as? Boolean) ?: false
            val pos = if (hasPos) {
                val q = (m["posQ"] as? Number)?.toInt()
                val r = (m["posR"] as? Number)?.toInt()
                if (q != null && r != null) HexCoord(q, r) else null
            } else null
            val uid = (m["id"] as? String).orEmpty().ifBlank { "u_$idx" }
            (m["pendingSmallArmsDamage"] as? Number)?.toInt()?.let { dmg ->
                if (dmg > 0) pendingSmallArmsMap[uid] = dmg
            }
            UnitPiece(
                id = uid,
                playerId = (m["playerId"] as? Number)?.toInt() ?: 0,
                teamId = (m["teamId"] as? Number)?.toInt() ?: 0,
                label = (m["label"] as? String).orEmpty().ifBlank { "Sq" },
                isSniper = (m["sniper"] as? Boolean) ?: false,
                strength = ((m["strength"] as? Number)?.toInt() ?: 1).coerceIn(1, 6),
                position = pos,
                hasFiredThisCycle = (m["firedThisCycle"] as? Boolean) ?: false,
                hasConstructedThisCycle = (m["constructedThisCycle"] as? Boolean) ?: false,
                isRevealed = (m["revealed"] as? Boolean) ?: false,
                carryingAirmanIntel = (m["carryingAirmanIntel"] as? Boolean) ?: false,
                wreckageEnteredCycle = (m["wreckageEnteredCycle"] as? Number)?.toInt(),
                escortingWoundedTeamId = (m["escortingWoundedTeamId"] as? Number)?.toInt()
            )
        }

        val flaresRaw = (data["flares"] as? List<*>)?.mapNotNull { it as? Map<String, Any?> }.orEmpty()
        val flares = flaresRaw.mapIndexed { idx, m ->
            FlareToken(
                id = (m["id"] as? String).orEmpty().ifBlank { "flare_$idx" },
                teamId = (m["teamId"] as? Number)?.toInt() ?: 0,
                position = HexCoord((m["q"] as? Number)?.toInt() ?: 0, (m["r"] as? Number)?.toInt() ?: 0),
                driftDirection = ((m["driftDirection"] as? Number)?.toInt() ?: 1).coerceIn(1, 6)
            )
        }

        val gasCloudsRaw = (data["gasClouds"] as? List<*>)?.mapNotNull { it as? Map<String, Any?> }.orEmpty()
        val gasClouds = gasCloudsRaw.mapIndexed { idx, m ->
            GasCloudToken(
                id = (m["id"] as? String).orEmpty().ifBlank { "gas_$idx" },
                teamId = (m["teamId"] as? Number)?.toInt() ?: 0,
                center = HexCoord((m["q"] as? Number)?.toInt() ?: 0, (m["r"] as? Number)?.toInt() ?: 0),
                cyclesRemaining = ((m["cyclesRemaining"] as? Number)?.toInt() ?: 1).coerceIn(1, 2)
            )
        }

        val poolsRaw = (data["teamPools"] as? List<*>)?.mapNotNull { it as? Map<String, Any?> }.orEmpty()
        val poolsMap = mutableMapOf(
            0 to TeamResourcePool(teamId = 0),
            1 to TeamResourcePool(teamId = 1)
        )
        for (m in poolsRaw) {
            val tid = (m["teamId"] as? Number)?.toInt() ?: continue
            poolsMap[tid] = TeamResourcePool(
                teamId = tid,
                artilleryMarkers = (m["artilleryMarkers"] as? Number)?.toInt() ?: 0,
                flaresRemaining = (m["flaresRemaining"] as? Number)?.toInt() ?: 0,
                bonusVp = (m["bonusVp"] as? Number)?.toInt() ?: 0,
                airmanRecovered = (m["airmanRecovered"] as? Boolean) ?: false,
                airmanEscorted = (m["airmanEscorted"] as? Boolean) ?: false,
                woundedRescued = (m["woundedRescued"] as? Boolean) ?: false
            )
        }

        val artyFired = (data["artilleryFiredTeams"] as? List<*>)
            ?.mapNotNull { (it as? Number)?.toInt() }
            ?.toSet()
            ?: emptySet()

        val hasWreckage = (data["hasWreckageHex"] as? Boolean) ?: false
        val wreckageHex = if (hasWreckage) {
            HexCoord((data["wreckageQ"] as? Number)?.toInt() ?: 0, (data["wreckageR"] as? Number)?.toInt() ?: 0)
        } else null

        val woundedRaw = (data["woundedTokens"] as? List<*>)?.mapNotNull { it as? Map<String, Any?> }.orEmpty()
        val woundedMap = mutableMapOf<Int, WoundedToken>()
        for (m in woundedRaw) {
            val tid = (m["teamId"] as? Number)?.toInt() ?: continue
            woundedMap[tid] = WoundedToken(
                teamId = tid,
                position = HexCoord((m["q"] as? Number)?.toInt() ?: 0, (m["r"] as? Number)?.toInt() ?: 0),
                rescued = (m["rescued"] as? Boolean) ?: false,
                escortedByUnitId = m["escortedByUnitId"] as? String
            )
        }

        val pendingWounded = (data["pendingWoundedPlacementTeams"] as? List<*>)
            ?.mapNotNull { (it as? Number)?.toInt() }
            ?: emptyList()

        val isDarkness = cycleIndex % 6 >= 3
        val restored = GameState(
            mode = mode,
            scenario = scenario,
            activeScenarios = activeScenarios,
            players = players,
            tiles = tiles,
            units = units,
            flares = flares,
            gasClouds = gasClouds,
            prevailingWindDirection = prevailingWind,
            gasShellUsedDayByPlayer = gasUsedDayMap,
            pendingSmallArmsDamage = pendingSmallArmsMap,
            teamPools = poolsMap,
            day = day,
            cycleIndex = cycleIndex,
            phase = phase,
            turnOrderIndices = turnOrder,
            activeOrderSlot = activeOrderSlot.coerceIn(0, (turnOrder.size - 1).coerceAtLeast(0)),
            remainingMp = remainingMp,
            remainingExcavations = remainingExcavations,
            subMode = RulesEngine.defaultSubModeFor(phase, isDarkness),
            artilleryFiredByTeamThisCycle = artyFired,
            wreckageHex = wreckageHex,
            wreckageRecovered = (data["wreckageRecovered"] as? Boolean) ?: false,
            woundedTokens = woundedMap,
            pendingWoundedPlacementTeams = pendingWounded,
            confusedUntilCycleByPlayer = confusedUntilMap,
            truceActive = (data["truceActive"] as? Boolean) ?: false,
            isGameOver = (data["gameOver"] as? Boolean) ?: false,
            gameOverReason = (data["gameOverReason"] as? String).orEmpty()
        )
        return restored
    }
}
