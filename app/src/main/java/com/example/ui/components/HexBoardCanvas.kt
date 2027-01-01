package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.example.game.ActionSubMode
import com.example.game.ConstructionKind
import com.example.game.GameState
import com.example.game.HexCoord
import com.example.game.HexMath
import com.example.game.HexTile
import com.example.game.PendingBattleAction
import com.example.game.RulesEngine
import com.example.game.ScenarioType
import com.example.game.TerrainType
import com.example.game.UnitPiece
import com.example.platform.CanvasTextFont
import com.example.platform.CanvasTextPaint
import com.example.platform.drawCenteredText
import com.example.ui.theme.BrassBright
import com.example.ui.theme.BrassGold
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.FlareAmber
import com.example.ui.theme.ParchmentLight
import com.example.ui.theme.SepiaInk
import com.example.ui.theme.TerrainBlastedWoods
import com.example.ui.theme.TerrainBridge
import com.example.ui.theme.TerrainDeepWater
import com.example.ui.theme.TerrainGreenThicket
import com.example.ui.theme.TerrainMgNest
import com.example.ui.theme.TerrainMinefield
import com.example.ui.theme.TerrainOpenGround
import com.example.ui.theme.TerrainOpenGroundEdge
import com.example.ui.theme.TerrainRuins
import com.example.ui.theme.TerrainShallowWater
import com.example.ui.theme.TerrainShellHole
import com.example.ui.theme.TerrainTrench
import com.example.ui.theme.TerrainTrenchParapet
import com.example.ui.theme.WalnutDeep
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

class BoardCameraState {
    var scale by mutableFloatStateOf(1.0f)
    var pan by mutableStateOf(Offset.Zero)

    fun zoomIn() {
        scale = (scale * 1.28f).coerceIn(0.85f, 3.8f)
    }

    fun zoomOut() {
        scale = (scale / 1.28f).coerceIn(0.85f, 3.8f)
        if (scale <= 0.95f) pan = Offset.Zero
    }

    fun reset() {
        scale = 1.0f
        pan = Offset.Zero
    }

    /** Zooms while keeping the point at [fromCenter] (relative to the canvas centre) in place. */
    fun zoomAround(fromCenter: Offset, factor: Float, canvasSize: IntSize) {
        val newScale = (scale * factor).coerceIn(0.85f, 3.8f)
        val maxPan = min(canvasSize.width, canvasSize.height) * 0.55f * newScale
        val nextPan = fromCenter - (fromCenter - pan) * (newScale / scale)
        scale = newScale
        pan = Offset(nextPan.x.coerceIn(-maxPan, maxPan), nextPan.y.coerceIn(-maxPan, maxPan))
    }
}

/**
 * Reusable hex tile symbol preview for Field Manual and Terrain Editor brush chips,
 * rendering the exact same vector graphics & granular soil artwork as the 271-hex game board.
 */
@Composable
fun TerrainSymbolPreview(
    terrain: TerrainType,
    hasBarbedWire: Boolean = false,
    isStrategic: Boolean = false,
    modifier: Modifier = Modifier
) {
    val painters = rememberBoardSymbolPainters()
    val groundTextures = remember { UndisturbedSoilTextureCache.getOrCreate() }

    Canvas(modifier = modifier) {
        val hexSize = size.minDimension * 0.48f
        val center = Offset(size.width / 2f, size.height / 2f)
        val previewCoord = HexCoord(0, 0)
        val tile = HexTile(
            coord = previewCoord,
            terrain = terrain,
            hasBarbedWire = hasBarbedWire,
            isCentralStrategic = isStrategic
        )
        val neighborMap = if (terrain == TerrainType.TRENCH) {
            mapOf(
                previewCoord to tile,
                HexCoord(1, 0) to HexTile(HexCoord(1, 0), TerrainType.TRENCH),
                HexCoord(-1, 0) to HexTile(HexCoord(-1, 0), TerrainType.TRENCH)
            )
        } else {
            mapOf(previewCoord to tile)
        }
        if (terrain == TerrainType.OPEN_GROUND) {
            val clip = hexPath(center, hexSize * 0.965f)
            clipPath(clip) {
                drawImage(
                    image = groundTextures.undisturbedSoil,
                    srcOffset = IntOffset(140, 140),
                    srcSize = IntSize(210, 210),
                    dstOffset = IntOffset(0, 0),
                    dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1)),
                    filterQuality = FilterQuality.Medium
                )
            }
            drawOpenGroundBevel(center, hexSize)
            if (hasBarbedWire) {
                drawCenteredVector(painters.barbedWire, center, hexSize * 1.48f)
            }
        } else {
            drawNonOpenHexTile(center, hexSize, tile, neighborMap, painters)
        }
    }
}

@Composable
fun HexBoardCanvas(
    tiles: Map<HexCoord, HexTile>,
    gameState: GameState?,
    camera: BoardCameraState,
    onHexTapped: (HexCoord) -> Unit,
    modifier: Modifier = Modifier,
    inspectedHex: HexCoord? = null,
    pendingAction: PendingBattleAction? = null,
    onHexInspected: ((HexCoord) -> Unit)? = null
) {
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val painters = rememberBoardSymbolPainters()
    val groundTextures = remember { UndisturbedSoilTextureCache.getOrCreate() }

    val activePlayer = gameState?.activePlayer
    val selectedUnit = gameState?.selectedUnit()
    val isNightCycle = gameState?.isDarkness == true
    val isEndlessRain = gameState?.hasScenario(ScenarioType.ENDLESS_RAIN) == true
    val hasGasClouds = gameState?.gasClouds?.isNotEmpty() == true

    val smokingCraterHexes = remember(tiles) {
        tiles.values.filter { it.artillerySmokeCycle != null }.map { it.coord }
    }

    val gassedDepressedHexes = remember(gameState?.gasClouds, tiles) {
        if (gameState != null && gameState.gasClouds.isNotEmpty()) {
            RulesEngine.gassedDepressedHexes(gameState)
        } else emptySet()
    }

    val smokePhase: Float = if (smokingCraterHexes.isNotEmpty()) {
        val transition = rememberInfiniteTransition(label = "crater_smoke")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "smoke_phase"
        ).value
    } else 0f

    val gasPhase: Float = if (hasGasClouds) {
        val transition = rememberInfiniteTransition(label = "gas_clouds")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 5200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "gas_phase"
        ).value
    } else 0f

    val rainPhase: Float = if (isEndlessRain) {
        val transition = rememberInfiniteTransition(label = "endless_rain")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1050, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "rain_phase"
        ).value
    } else 0f

    val mistPhase: Float = if (isEndlessRain) {
        val transition = rememberInfiniteTransition(label = "endless_rain_mist")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 7200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "mist_phase"
        ).value
    } else 0f

    val validExcavations = remember(gameState) {
        if (gameState != null && gameState.subMode == ActionSubMode.EXCAVATE && activePlayer != null && !activePlayer.isAi) {
            RulesEngine.validExcavationHexes(gameState, activePlayer)
        } else emptySet()
    }

    val validFillTrenches = remember(gameState) {
        if (gameState != null && gameState.subMode == ActionSubMode.FILL_TRENCH && activePlayer != null && !activePlayer.isAi) {
            RulesEngine.validFillTrenchHexes(gameState, activePlayer)
        } else emptySet()
    }

    val validSectorHqHexes = remember(gameState) {
        if (gameState != null && gameState.subMode == ActionSubMode.PLACE_SECTOR_HQ && activePlayer != null && !activePlayer.isAi) {
            RulesEngine.validSectorHqHexes(gameState, activePlayer)
        } else emptySet()
    }

    val validDeploys = remember(gameState) {
        if (gameState != null && gameState.subMode == ActionSubMode.DEPLOY && activePlayer != null && !activePlayer.isAi) {
            RulesEngine.validDeployHexes(gameState, activePlayer)
        } else emptyMap()
    }

    val reachableMap = remember(gameState) {
        if (gameState != null && gameState.subMode == ActionSubMode.MOVE && selectedUnit != null && activePlayer != null && !activePlayer.isAi) {
            RulesEngine.reachableHexes(gameState, selectedUnit)
        } else emptyMap()
    }

    val constructTargets = remember(gameState) {
        if (gameState != null && selectedUnit != null && activePlayer != null && !activePlayer.isAi) {
            val kind = when (gameState.subMode) {
                ActionSubMode.CONSTRUCT_WIRE -> ConstructionKind.BARBED_WIRE
                ActionSubMode.CLEAR_WIRE -> ConstructionKind.CLEAR_WIRE
                ActionSubMode.CONSTRUCT_MG_NEST -> ConstructionKind.MG_NEST
                ActionSubMode.DISARM_MINE -> ConstructionKind.DISARM_MINE
                ActionSubMode.DEMOLISH_BRIDGE -> ConstructionKind.DEMOLISH_BRIDGE
                else -> null
            }
            if (kind != null) RulesEngine.validConstructionTargets(gameState, selectedUnit, kind) else emptySet()
        } else emptySet()
    }

    val fireTargets = remember(gameState) {
        if (gameState != null && gameState.subMode == ActionSubMode.FIRE_WEAPON && selectedUnit != null && activePlayer != null && !activePlayer.isAi) {
            RulesEngine.validFireTargets(gameState, selectedUnit)
        } else emptyMap()
    }

    val mergeTargets = remember(gameState) {
        if (gameState != null && gameState.subMode == ActionSubMode.MERGE_SQUAD && selectedUnit != null && activePlayer != null && !activePlayer.isAi) {
            RulesEngine.validMergeTargets(gameState, selectedUnit)
        } else emptySet()
    }

    val woundedPlaceHexes = remember(gameState) {
        if (gameState != null && gameState.pendingWoundedPlacementTeams.isNotEmpty()) {
            RulesEngine.validWoundedPlacementHexes(gameState)
        } else emptySet()
    }

    val flareLitHexes = remember(gameState) {
        if (gameState != null && gameState.isDarkness) RulesEngine.flareIlluminatedSet(gameState) else emptySet()
    }

    val listeningLitHexes = remember(gameState) {
        if (gameState != null && gameState.isDarkness && activePlayer != null) {
            RulesEngine.listeningPostHexes(gameState, activePlayer.teamId)
        } else emptySet()
    }

    val hexBackgroundLuminance = remember(isEndlessRain, tiles, isNightCycle, flareLitHexes, listeningLitHexes) {
        if (!isEndlessRain) {
            emptyMap()
        } else {
            buildMap(HexMath.ALL_BOARD_HEXES.size) {
                for (coord in HexMath.ALL_BOARD_HEXES) {
                    val tile = tiles[coord] ?: HexTile(coord)
                    val color = computeTileRenderedColor(
                        tile = tile,
                        isNightCycle = isNightCycle,
                        isFlareLit = coord in flareLitHexes,
                        isListeningPost = coord in listeningLitHexes
                    )
                    put(coord, color.perceivedLuminance())
                }
            }
        }
    }

    val unitRenderedLuminance = remember(isEndlessRain, gameState?.units, gameState?.players, isNightCycle, flareLitHexes, listeningLitHexes) {
        if (!isEndlessRain || gameState == null) {
            emptyMap()
        } else {
            val playerColors = gameState.players.associate { it.id to it.color }
            buildMap {
                for (unit in gameState.units) {
                    val pos = unit.position ?: continue
                    val baseColor = playerColors[unit.playerId] ?: continue
                    val shaded = applyNightShading(
                        baseColor = baseColor,
                        isNightCycle = isNightCycle,
                        isFlareLit = pos in flareLitHexes,
                        isListeningPost = pos in listeningLitHexes
                    )
                    put(pos, shaded.perceivedLuminance())
                }
            }
        }
    }

    // Effective Combat Range preview:
    // 1) Preview from pending Move/Deploy destination hex so player sees new firing arc before Confirm!
    // 2) Preview for any inspected unit (friendly or enemy) on Info Touch
    // 3) Preview for active selected friendly unit
    val rangePreview = remember(gameState, inspectedHex, pendingAction) {
        if (gameState == null) {
            null
        } else {
            val (unit, originOverride) = when {
                pendingAction is PendingBattleAction.Move -> {
                    val u = gameState.units.firstOrNull { it.id == pendingAction.unitId }
                    u to pendingAction.targetHex
                }
                pendingAction is PendingBattleAction.Deploy -> {
                    val u = gameState.units.firstOrNull { it.id == pendingAction.unitId }
                    u to pendingAction.targetHex
                }
                inspectedHex != null -> {
                    val u = gameState.unitAt(inspectedHex)
                    if (u != null) u to null else (gameState.selectedUnit() to null)
                }
                else -> gameState.selectedUnit() to null
            }
            if (unit != null && (originOverride != null || unit.position != null)) {
                val rangeMap = RulesEngine.effectiveCombatRange(gameState, unit, originOverride)
                Triple(unit, originOverride ?: unit.position!!, rangeMap)
            } else {
                null
            }
        }
    }

    val labelPaint = remember {
        CanvasTextPaint(CanvasTextFont.MONOSPACE_BOLD)
    }

    val backdropBrush = remember(isNightCycle) {
        if (isNightCycle) {
            Brush.radialGradient(colors = listOf(Color(0xFF0E1522), Color(0xFF060A11)))
        } else {
            Brush.radialGradient(colors = listOf(Color(0xFF2B231B), WalnutDeep))
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backdropBrush)
            .onSizeChanged { canvasSize = it }
            .pointerInput(Unit) {
                detectTransformGestures { _, panChange, zoomChange, _ ->
                    val newScale = (camera.scale * zoomChange).coerceIn(0.85f, 3.8f)
                    val maxPan = min(canvasSize.width, canvasSize.height) * 0.55f * newScale
                    val nextPan = camera.pan + panChange
                    camera.scale = newScale
                    camera.pan = Offset(
                        nextPan.x.coerceIn(-maxPan, maxPan),
                        nextPan.y.coerceIn(-maxPan, maxPan)
                    )
                }
            }
            .pointerInput(Unit) {
                // Mouse wheel and trackpad zoom
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type != PointerEventType.Scroll) continue
                        val change = event.changes.first()
                        val factor = 1f - change.scrollDelta.y.coerceIn(-1f, 1f) * 0.12f
                        val center = Offset(canvasSize.width / 2f, canvasSize.height / 2f)
                        camera.zoomAround(change.position - center, factor, canvasSize)
                        change.consume()
                    }
                }
            }
            .pointerInput(canvasSize, onHexTapped, onHexInspected) {
                detectTapGestures(
                    onTap = { tapOffset ->
                        if (canvasSize.width == 0 || canvasSize.height == 0) return@detectTapGestures
                        val baseHexSize = computeBaseHexSize(canvasSize.width.toFloat(), canvasSize.height.toFloat())
                        val hexSize = baseHexSize * camera.scale
                        val originX = canvasSize.width / 2f + camera.pan.x
                        val originY = canvasSize.height / 2f + camera.pan.y
                        val tapped = HexMath.pixelToHex(tapOffset.x - originX, tapOffset.y - originY, hexSize)
                        if (tapped.isOnBoard()) {
                            onHexTapped(tapped)
                        }
                    },
                    onLongPress = { pressOffset ->
                        if (onHexInspected == null || canvasSize.width == 0 || canvasSize.height == 0) return@detectTapGestures
                        val baseHexSize = computeBaseHexSize(canvasSize.width.toFloat(), canvasSize.height.toFloat())
                        val hexSize = baseHexSize * camera.scale
                        val originX = canvasSize.width / 2f + camera.pan.x
                        val originY = canvasSize.height / 2f + camera.pan.y
                        val pressed = HexMath.pixelToHex(pressOffset.x - originX, pressOffset.y - originY, hexSize)
                        if (pressed.isOnBoard()) {
                            onHexInspected(pressed)
                        }
                    }
                )
            }
            .testTag("hex_board_canvas")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val baseHexSize = computeBaseHexSize(size.width, size.height)
            val hexSize = baseHexSize * camera.scale
            val origin = Offset(size.width / 2f + camera.pan.x, size.height / 2f + camera.pan.y)

            // 1. Dark magnetic hexagonal board base & beveled wooden perimeter frame
            drawBoardFrame(origin, hexSize, isNightCycle)

            // 2A. Whole-map continuous random granular & dark-speckled soil texture clipped to undisturbed OPEN_GROUND hexes
            val openGroundTiles = ArrayList<Pair<HexTile, Offset>>(220)
            val nonOpenTiles = ArrayList<Pair<HexTile, Offset>>(80)
            val undisturbedSoilClipPath = Path()
            val earthyGroundSpeckleMask = Path()
            val boardHexClipPath = if (isEndlessRain) Path() else null
            var hasEarthyNonOpen = false
            val tileRadius = hexSize * 0.968f

            for (coord in HexMath.ALL_BOARD_HEXES) {
                val tile = tiles[coord] ?: HexTile(coord)
                val (px, py) = HexMath.hexToPixel(coord, hexSize)
                val center = Offset(origin.x + px, origin.y + py)
                if (boardHexClipPath != null) {
                    appendHexToPath(boardHexClipPath, center, tileRadius)
                }
                if (tile.terrain == TerrainType.OPEN_GROUND) {
                    openGroundTiles.add(tile to center)
                    appendHexToPath(undisturbedSoilClipPath, center, tileRadius)
                } else {
                    nonOpenTiles.add(tile to center)
                    if (tile.terrain.isEarthyGround()) {
                        hasEarthyNonOpen = true
                        appendHexToPath(earthyGroundSpeckleMask, center, tileRadius)
                    }
                }
            }

            if (openGroundTiles.isNotEmpty()) {
                drawWholeMapTexture(
                    texture = groundTextures.undisturbedSoil,
                    clipMask = undisturbedSoilClipPath,
                    origin = origin,
                    hexSize = hexSize,
                    alpha = 1f
                )
                for ((tile, center) in openGroundTiles) {
                    drawOpenGroundBevel(center, hexSize)
                    if (tile.hasBarbedWire) {
                        drawCenteredVector(painters.barbedWire, center, hexSize * 1.48f)
                    }
                    if (tile.construction != null) {
                        drawConstructionBadge(center, hexSize)
                    }
                }
            }

            // 2B. All specialized terrain, fortifications & obstacle hexes with crisp vector graphics
            for ((tile, center) in nonOpenTiles) {
                drawNonOpenHexTile(center, hexSize, tile, tiles, painters)
            }

            // 2C. Subtle continuous dark-speckle earth grit over non-water ground hexes so overall ground feels cohesive
            if (hasEarthyNonOpen) {
                drawWholeMapTexture(
                    texture = groundTextures.darkSpeckleOverlay,
                    clipMask = earthyGroundSpeckleMask,
                    origin = origin,
                    hexSize = hexSize,
                    alpha = 0.28f
                )
            }

            // 3. Staging edge perimeter color bars for each player
            if (gameState != null) {
                for (player in gameState.players) {
                    val edgeHexes = HexMath.EDGE_HEXES[player.stagingEdge].orEmpty()
                    for (coord in edgeHexes) {
                        val (px, py) = HexMath.hexToPixel(coord, hexSize)
                        val center = Offset(origin.x + px, origin.y + py)
                        drawHexOutline(
                            center = center,
                            radius = hexSize * 0.94f,
                            color = player.color.copy(alpha = 0.78f),
                            strokeWidth = (hexSize * 0.14f).coerceAtLeast(1.8f)
                        )
                    }
                }
            }

            // 4. Scenario Tokens (Downed Airman Wreckage, Wounded Soldiers & Scenario 5 Sector HQs)
            if (gameState != null) {
                if (gameState.wreckageHex != null && !gameState.wreckageRecovered) {
                    val (px, py) = HexMath.hexToPixel(gameState.wreckageHex, hexSize)
                    drawCenteredVector(painters.wreckage, Offset(origin.x + px, origin.y + py), hexSize * 1.56f)
                }
                for ((teamId, token) in gameState.woundedTokens) {
                    if (token.rescued) continue
                    val (px, py) = HexMath.hexToPixel(token.position, hexSize)
                    val teamColor = gameState.players.firstOrNull { it.teamId == teamId }?.color ?: ParchmentLight
                    drawWoundedToken(Offset(origin.x + px, origin.y + py), hexSize, teamColor, painters)
                }
                for (tile in tiles.values) {
                    val hqPid = tile.sectorHqPlayerId ?: continue
                    val (px, py) = HexMath.hexToPixel(tile.coord, hexSize)
                    val center = Offset(origin.x + px, origin.y + py)
                    val ownerColor = gameState.players.firstOrNull { it.id == hqPid }?.color ?: BrassBright
                    val badgeRadius = (hexSize * 0.44f).coerceAtLeast(8f)
                    val badgeCenter = Offset(center.x, center.y - hexSize * 0.34f)
                    drawCircle(
                        color = if (tile.sectorHqCapturedOrDestroyed) CrimsonAlert.copy(alpha = 0.85f) else ownerColor,
                        radius = badgeRadius,
                        center = badgeCenter
                    )
                    drawCircle(
                        color = WalnutDeep,
                        radius = badgeRadius,
                        center = badgeCenter,
                        style = Stroke(width = 1.6f)
                    )
                    drawBadgeText(
                        center = badgeCenter,
                        text = if (tile.sectorHqCapturedOrDestroyed) "X" else "HQ",
                        textSizePx = (hexSize * 0.36f).coerceIn(8f, 18f),
                        color = if (tile.sectorHqCapturedOrDestroyed) ParchmentLight else SepiaInk,
                        paint = labelPaint
                    )
                }
            }

            // 5. Deployed Infantry Squad Dice (1–6 pips) & Vector Sniper Tokens
            // Drawn BEFORE the night darkness veil so unilluminated units dim into night shadow
            // while units inside Flare star zones remain brightly illuminated!
            if (gameState != null) {
                for (unit in gameState.units) {
                    val pos = unit.position ?: continue
                    val player = gameState.players.firstOrNull { it.id == unit.playerId } ?: continue
                    val (px, py) = HexMath.hexToPixel(pos, hexSize)
                    val pendingDmg = gameState.pendingSmallArmsDamage[unit.id] ?: 0
                    val isGassed = pos in gassedDepressedHexes
                    drawUnitToken(
                        center = Offset(origin.x + px, origin.y + py),
                        hexSize = hexSize,
                        unit = unit,
                        factionColor = player.color,
                        painters = painters,
                        pendingDamage = pendingDmg,
                        isGassed = isGassed,
                        labelPaint = labelPaint
                    )
                }
            }

            // 6. Nighttime Board Dimming for the 3 Darkness Cycles (20:00, 00:00, 04:00)
            // Every unilluminated hex & unit dims under a deep night shadow, EXCEPT 13-hex Flare illumination!
            if (gameState != null && isNightCycle) {
                val nightDimColor = Color(0xFF050A14)
                for (coord in HexMath.ALL_BOARD_HEXES) {
                    val (px, py) = HexMath.hexToPixel(coord, hexSize)
                    val center = Offset(origin.x + px, origin.y + py)
                    if (coord in flareLitHexes) {
                        drawHexFill(center, hexSize * 0.98f, FlareAmber.copy(alpha = 0.14f))
                        drawHexOutline(
                            center = center,
                            radius = hexSize * 0.94f,
                            color = Color(0xFFFFD875).copy(alpha = 0.72f),
                            strokeWidth = (hexSize * 0.08f).coerceAtLeast(1.2f)
                        )
                    } else {
                        val dimAlpha = if (coord in listeningLitHexes) 0.56f else 0.72f
                        drawHexFill(center, hexSize * 1.01f, nightDimColor.copy(alpha = dimAlpha))
                        if (coord in listeningLitHexes) {
                            drawHexOutline(
                                center = center,
                                radius = hexSize * 0.91f,
                                color = Color(0xFF7CA7C9).copy(alpha = 0.45f),
                                strokeWidth = (hexSize * 0.07f).coerceAtLeast(1.0f)
                            )
                        }
                    }
                }

                for (flare in gameState.flares) {
                    val (px, py) = HexMath.hexToPixel(flare.position, hexSize)
                    val flareCenter = Offset(origin.x + px, origin.y + py)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFFFF4C8).copy(alpha = 0.34f),
                                FlareAmber.copy(alpha = 0.16f),
                                Color.Transparent
                            ),
                            center = flareCenter,
                            radius = hexSize * 3.8f
                        ),
                        radius = hexSize * 3.8f,
                        center = flareCenter
                    )
                }
            }

            // 7. Active Flare Tokens with vector starburst & Prevailing Wind drift arrow
            if (gameState != null) {
                for (flare in gameState.flares) {
                    val (px, py) = HexMath.hexToPixel(flare.position, hexSize)
                    drawFlareToken(
                        center = Offset(origin.x + px, origin.y + py),
                        hexSize = hexSize,
                        driftDirection = gameState.prevailingWindDirection,
                        painters = painters
                    )
                }
            }

            // 7B. Subtle rising smoke on recent artillery impact hexes (persists for one full cycle)
            if (smokingCraterHexes.isNotEmpty()) {
                for (coord in smokingCraterHexes) {
                    val (px, py) = HexMath.hexToPixel(coord, hexSize)
                    drawRisingCraterSmoke(
                        center = Offset(origin.x + px, origin.y + py),
                        hexSize = hexSize,
                        coord = coord,
                        phase = smokePhase,
                        isNightCycle = isNightCycle
                    )
                }
            }

            // 7C. Scenario 6: 7-Hex Gas Clouds (pools in depressed Trenches, Shell Holes & MG Nests)
            if (gameState != null && gameState.gasClouds.isNotEmpty()) {
                for (cloud in gameState.gasClouds) {
                    val covered = cloud.coveredHexes()
                    for (hex in covered) {
                        val (px, py) = HexMath.hexToPixel(hex, hexSize)
                        val c = Offset(origin.x + px, origin.y + py)
                        val depressed = tiles[hex]?.terrain?.isDepressedForGas() == true
                        val pulse = 0.85f + 0.15f * sin((gasPhase * 2.0 * PI + hex.q * 0.7 + hex.r * 0.5)).toFloat()
                        val fillAlpha = (if (depressed) 0.44f else 0.24f) * pulse
                        drawHexFill(c, hexSize * 0.96f, Color(0xFF9EB538).copy(alpha = fillAlpha))
                        drawHexOutline(
                            center = c,
                            radius = hexSize * 0.92f,
                            color = if (depressed) Color(0xFFD6EA59).copy(alpha = 0.92f) else Color(0xFF9EB538).copy(alpha = 0.58f),
                            strokeWidth = (hexSize * if (depressed) 0.14f else 0.08f).coerceAtLeast(1.4f)
                        )
                        // Subtle swirling toxic vapor puff
                        val driftX = cos((gasPhase * 2.0 * PI + hex.q)).toFloat() * hexSize * 0.16f
                        val driftY = sin((gasPhase * 2.0 * PI + hex.r)).toFloat() * hexSize * 0.16f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFFC4DB4B).copy(alpha = if (depressed) 0.36f else 0.20f),
                                    Color.Transparent
                                ),
                                center = Offset(c.x + driftX, c.y + driftY),
                                radius = hexSize * 0.72f
                            ),
                            radius = hexSize * 0.72f,
                            center = Offset(c.x + driftX, c.y + driftY)
                        )
                    }
                    // Center badge showing remaining cycles ("GAS 2c")
                    val badgeHex = if (cloud.center.isOnBoard()) cloud.center else covered.firstOrNull()
                    if (badgeHex != null) {
                        val (bx, by) = HexMath.hexToPixel(badgeHex, hexSize)
                        val bc = Offset(origin.x + bx, origin.y + by - hexSize * 0.55f)
                        drawRoundRect(
                            color = Color(0xFF232B10).copy(alpha = 0.90f),
                            topLeft = Offset(bc.x - hexSize * 0.74f, bc.y - hexSize * 0.30f),
                            size = Size(hexSize * 1.48f, hexSize * 0.58f),
                            cornerRadius = CornerRadius(6f, 6f)
                        )
                        drawRoundRect(
                            color = Color(0xFFD6EA59),
                            topLeft = Offset(bc.x - hexSize * 0.74f, bc.y - hexSize * 0.30f),
                            size = Size(hexSize * 1.48f, hexSize * 0.58f),
                            cornerRadius = CornerRadius(6f, 6f),
                            style = Stroke(width = 1.2f)
                        )
                        drawBadgeText(
                            center = bc,
                            text = "GAS ${cloud.cyclesRemaining}c",
                            textSizePx = (hexSize * 0.36f).coerceIn(9f, 16f),
                            color = Color(0xFFE6F57A),
                            paint = labelPaint
                        )
                    }
                }
            }

            // 8A. Effective Combat Range Preview (shows actual cover/night-adjusted firing envelope)
            if (gameState != null && rangePreview != null) {
                val (previewUnit, previewOrigin, effectiveHexes) = rangePreview
                val isEnemyPreview = activePlayer != null && previewUnit.teamId != activePlayer.teamId
                val closeCutoff = if (previewUnit.isSniper) 7 else 4
                val closeFill = if (isEnemyPreview) Color(0xFFE0527A).copy(alpha = 0.22f) else Color(0xFFE8603C).copy(alpha = 0.20f)
                val farFill = if (isEnemyPreview) Color(0xFFB566D6).copy(alpha = 0.13f) else Color(0xFFF2B644).copy(alpha = 0.12f)
                val borderTint = if (isEnemyPreview) Color(0xFFFF7AA2).copy(alpha = 0.78f) else Color(0xFFFFA84C).copy(alpha = 0.78f)

                val rangeKeys = effectiveHexes.keys
                for ((hex, threshold) in effectiveHexes) {
                    val (px, py) = HexMath.hexToPixel(hex, hexSize)
                    val c = Offset(origin.x + px, origin.y + py)
                    drawHexFill(c, hexSize * 0.94f, if (threshold <= closeCutoff) closeFill else farFill)
                    // Draw clean outer range envelope contour only on edges bordering non-effective hexes
                    val verts = hexVertices(c, hexSize * 0.94f)
                    for (dirIdx in 0 until 6) {
                        val neighbor = hex + HexMath.DIRECTIONS[dirIdx]
                        if (neighbor !in rangeKeys && neighbor != previewOrigin) {
                            // Pointy-top hex edge shared with DIRECTIONS[dirIdx]:
                            // dir 0 (E) -> edge 0-1? Let's match exact vertex pairs for pointy-top hexes:
                            // verts[i] is at angle 60*i - 30 deg:
                            // 0: -30° (NE-E), 1: 30° (SE-E), 2: 90° (S), 3: 150° (SW-W), 4: 210° (NW-W), 5: 270° (N)
                            // DIRECTIONS: 0=(+1,0) E -> verts 0..1; 1=(+1,-1) NE -> verts 5..0;
                            // 2=(0,-1) NW -> verts 4..5; 3=(-1,0) W -> verts 3..4;
                            // 4=(-1,+1) SW -> verts 2..3; 5=(0,+1) SE -> verts 1..2
                            val (vA, vB) = when (dirIdx) {
                                0 -> 0 to 1
                                1 -> 5 to 0
                                2 -> 4 to 5
                                3 -> 3 to 4
                                4 -> 2 to 3
                                else -> 1 to 2
                            }
                            drawLine(
                                color = borderTint,
                                start = verts[vA],
                                end = verts[vB],
                                strokeWidth = (hexSize * 0.11f).coerceAtLeast(1.6f),
                                cap = StrokeCap.Round
                            )
                        }
                    }
                }
            }

            // 8B. Interactive tactical highlights (drawn crisp above night dim layer)
            for (coord in validExcavations) {
                val (px, py) = HexMath.hexToPixel(coord, hexSize)
                val c = Offset(origin.x + px, origin.y + py)
                drawHexFill(c, hexSize * 0.92f, BrassGold.copy(alpha = 0.28f))
                drawHexOutline(c, hexSize * 0.90f, BrassBright, (hexSize * 0.12f).coerceAtLeast(1.6f))
            }

            for ((coord, cost) in validDeploys) {
                val (px, py) = HexMath.hexToPixel(coord, hexSize)
                val c = Offset(origin.x + px, origin.y + py)
                drawHexFill(c, hexSize * 0.92f, Color(0xFF4FB37B).copy(alpha = 0.32f))
                drawHexOutline(c, hexSize * 0.90f, Color(0xFF7CE8A9), (hexSize * 0.12f).coerceAtLeast(1.6f))
                drawBadgeText(c, "$cost", hexSize * 0.56f, ParchmentLight, labelPaint)
            }

            for ((coord, cost) in reachableMap) {
                val (px, py) = HexMath.hexToPixel(coord, hexSize)
                val c = Offset(origin.x + px, origin.y + py)
                drawHexFill(c, hexSize * 0.92f, Color(0xFF3FA89C).copy(alpha = 0.32f))
                drawHexOutline(c, hexSize * 0.90f, Color(0xFF7BE3D5), (hexSize * 0.11f).coerceAtLeast(1.5f))
                if (hexSize >= 12f) {
                    drawBadgeText(c, "$cost", hexSize * 0.54f, ParchmentLight, labelPaint)
                }
            }

            for (coord in constructTargets) {
                val (px, py) = HexMath.hexToPixel(coord, hexSize)
                val c = Offset(origin.x + px, origin.y + py)
                drawHexFill(c, hexSize * 0.92f, BrassGold.copy(alpha = 0.36f))
                drawHexOutline(c, hexSize * 0.90f, BrassBright, (hexSize * 0.14f).coerceAtLeast(2f))
            }

            for (coord in mergeTargets) {
                val (px, py) = HexMath.hexToPixel(coord, hexSize)
                val c = Offset(origin.x + px, origin.y + py)
                drawHexFill(c, hexSize * 0.92f, Color(0xFF66CC77).copy(alpha = 0.36f))
                drawHexOutline(c, hexSize * 0.90f, Color(0xFF9DF5A9), (hexSize * 0.14f).coerceAtLeast(2f))
            }

            for (coord in validFillTrenches) {
                val (px, py) = HexMath.hexToPixel(coord, hexSize)
                val c = Offset(origin.x + px, origin.y + py)
                drawHexFill(c, hexSize * 0.92f, Color(0xFFD49A52).copy(alpha = 0.36f))
                drawHexOutline(c, hexSize * 0.90f, Color(0xFFF3C884), (hexSize * 0.14f).coerceAtLeast(2f))
            }

            for (coord in validSectorHqHexes) {
                val (px, py) = HexMath.hexToPixel(coord, hexSize)
                val c = Offset(origin.x + px, origin.y + py)
                drawHexFill(c, hexSize * 0.92f, BrassBright.copy(alpha = 0.38f))
                drawHexOutline(c, hexSize * 0.90f, ParchmentLight, (hexSize * 0.15f).coerceAtLeast(2.2f))
            }

            for (coord in woundedPlaceHexes) {
                val (px, py) = HexMath.hexToPixel(coord, hexSize)
                val c = Offset(origin.x + px, origin.y + py)
                drawHexFill(c, hexSize * 0.92f, CrimsonAlert.copy(alpha = 0.32f))
                drawHexOutline(c, hexSize * 0.90f, ParchmentLight, (hexSize * 0.12f).coerceAtLeast(1.6f))
            }

            if (gameState != null) {
                for (coord in gameState.lastBlastHexes) {
                    val (px, py) = HexMath.hexToPixel(coord, hexSize)
                    val c = Offset(origin.x + px, origin.y + py)
                    drawHexOutline(c, hexSize * 0.88f, CrimsonAlert.copy(alpha = 0.88f), (hexSize * 0.12f).coerceAtLeast(1.8f))
                }

                // Activation Touch ring: bold Brass Gold selection halo on activated friendly unit
                selectedUnit?.position?.let { selPos ->
                    val (px, py) = HexMath.hexToPixel(selPos, hexSize)
                    val c = Offset(origin.x + px, origin.y + py)
                    drawCircle(BrassBright.copy(alpha = 0.28f), hexSize * 0.94f, c)
                    drawCircle(
                        color = BrassBright,
                        radius = hexSize * 0.90f,
                        center = c,
                        style = Stroke(width = (hexSize * 0.15f).coerceAtLeast(2.4f))
                    )
                }

                for ((targetPos, threshold) in fireTargets) {
                    val (px, py) = HexMath.hexToPixel(targetPos, hexSize)
                    drawFireReticle(Offset(origin.x + px, origin.y + py), hexSize, threshold, labelPaint)
                }

                val isGasTargeting = gameState.subMode == ActionSubMode.TARGET_GAS_SHELL
                for ((idx, target) in gameState.pendingArtilleryTargets.withIndex()) {
                    val (px, py) = HexMath.hexToPixel(target, hexSize)
                    if (isGasTargeting) {
                        for (footprintHex in (listOf(target) + target.neighbors()).filter { it.isOnBoard() }) {
                            val (fx, fy) = HexMath.hexToPixel(footprintHex, hexSize)
                            val fc = Offset(origin.x + fx, origin.y + fy)
                            drawHexFill(fc, hexSize * 0.92f, Color(0xFFB5CC42).copy(alpha = 0.22f))
                            drawHexOutline(fc, hexSize * 0.90f, Color(0xFFD6EA59).copy(alpha = 0.85f), (hexSize * 0.11f).coerceAtLeast(1.5f))
                        }
                    }
                    drawArtilleryCrosshair(
                        center = Offset(origin.x + px, origin.y + py),
                        hexSize = hexSize,
                        shellNum = idx + 1,
                        paint = labelPaint,
                        painters = painters,
                        badgeLabel = if (isGasTargeting) "GAS" else null
                    )
                }

                // Staged Pending Action Preview (trajectory arrow + bold confirmation ring)
                if (pendingAction != null) {
                    val accent = when {
                        pendingAction.isCombatOrHazardous -> CrimsonAlert
                        pendingAction is PendingBattleAction.Move || pendingAction is PendingBattleAction.Deploy || pendingAction is PendingBattleAction.Merge -> Color(0xFF66E0A3)
                        else -> BrassBright
                    }
                    val (tx, ty) = HexMath.hexToPixel(pendingAction.targetHex, hexSize)
                    val targetCenter = Offset(origin.x + tx, origin.y + ty)

                    pendingAction.sourceHex?.let { src ->
                        val (sx, sy) = HexMath.hexToPixel(src, hexSize)
                        val srcCenter = Offset(origin.x + sx, origin.y + sy)
                        drawLine(
                            color = accent,
                            start = srcCenter,
                            end = targetCenter,
                            strokeWidth = (hexSize * 0.16f).coerceAtLeast(2.6f),
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                        )
                        val angle = atan2((targetCenter.y - srcCenter.y).toDouble(), (targetCenter.x - srcCenter.x).toDouble())
                        val headLen = (hexSize * 0.42f).coerceAtLeast(6f)
                        for (delta in listOf(2.55, -2.55)) {
                            val hx = targetCenter.x + headLen * cos(angle + delta).toFloat()
                            val hy = targetCenter.y + headLen * sin(angle + delta).toFloat()
                            drawLine(accent, targetCenter, Offset(hx, hy), (hexSize * 0.16f).coerceAtLeast(2.6f), StrokeCap.Round)
                        }
                    }

                    drawHexFill(targetCenter, hexSize * 0.96f, accent.copy(alpha = 0.28f))
                    drawHexOutline(targetCenter, hexSize * 0.98f, ParchmentLight, (hexSize * 0.18f).coerceAtLeast(2.8f))
                    drawHexOutline(targetCenter, hexSize * 0.86f, accent, (hexSize * 0.14f).coerceAtLeast(2.2f))
                }

                // Info Touch highlight: unmistakable sky-cyan double ring (distinct from Activation Gold!)
                if (inspectedHex != null) {
                    val (px, py) = HexMath.hexToPixel(inspectedHex, hexSize)
                    val c = Offset(origin.x + px, origin.y + py)
                    val infoCyan = Color(0xFF5AC8E8)
                    drawHexFill(c, hexSize * 0.95f, infoCyan.copy(alpha = 0.16f))
                    drawHexOutline(c, hexSize * 0.99f, infoCyan, (hexSize * 0.16f).coerceAtLeast(2.4f))
                    drawHexOutline(c, hexSize * 0.84f, ParchmentLight.copy(alpha = 0.85f), (hexSize * 0.08f).coerceAtLeast(1.2f))
                } else if (pendingAction == null) {
                    gameState.selectedHex?.let { sel ->
                        val (px, py) = HexMath.hexToPixel(sel, hexSize)
                        drawHexOutline(
                            center = Offset(origin.x + px, origin.y + py),
                            radius = hexSize * 0.97f,
                            color = ParchmentLight.copy(alpha = 0.82f),
                            strokeWidth = (hexSize * 0.12f).coerceAtLeast(1.8f)
                        )
                    }
                }
            }

            // 9. Scenario 3: Endless Rain — clipped strictly to the 271-hex game board (no rain off-board!)
            if (isEndlessRain && boardHexClipPath != null) {
                clipPath(boardHexClipPath) {
                    drawEndlessRainDrizzleOverlay(
                        rainPhase = rainPhase,
                        mistPhase = mistPhase,
                        isNightCycle = isNightCycle,
                        origin = origin,
                        hexSize = hexSize,
                        hexBackgroundLuminance = hexBackgroundLuminance,
                        unitRenderedLuminance = unitRenderedLuminance
                    )
                }
            }

            // 10. Six Corner Die-Pip Markers (1–6) on the board frame corners
            drawCornerPipMarkers(origin, hexSize, isNightCycle)
        }
    }
}

private fun TerrainType.isEarthyGround(): Boolean = when (this) {
    TerrainType.TRENCH,
    TerrainType.MG_NEST,
    TerrainType.RUINS,
    TerrainType.BLASTED_WOODS,
    TerrainType.SHELL_HOLE,
    TerrainType.MINEFIELD -> true
    else -> false
}

private fun DrawScope.drawWholeMapTexture(
    texture: ImageBitmap,
    clipMask: Path,
    origin: Offset,
    hexSize: Float,
    alpha: Float
) {
    // Anchor the single whole-map texture rigidly to board world coordinates (pans & zooms seamlessly)
    val spanX = hexSize * 10.2f * sqrt(3f)
    val spanY = hexSize * 15.8f
    val dstOffset = IntOffset(
        x = (origin.x - spanX).roundToInt(),
        y = (origin.y - spanY).roundToInt()
    )
    val dstSize = IntSize(
        width = (spanX * 2f).roundToInt().coerceAtLeast(1),
        height = (spanY * 2f).roundToInt().coerceAtLeast(1)
    )
    clipPath(clipMask) {
        drawImage(
            image = texture,
            dstOffset = dstOffset,
            dstSize = dstSize,
            alpha = alpha,
            filterQuality = FilterQuality.Medium
        )
    }
}

private fun computeBaseHexSize(width: Float, height: Float): Float {
    val maxByWidth = width / (19.6f * sqrt(3f))
    val maxByHeight = height / 33.4f // leaves room for the corner dice
    return min(maxByWidth, maxByHeight).coerceAtLeast(6f)
}

private fun hexVertices(center: Offset, radius: Float): List<Offset> =
    List(6) { i ->
        val angleRad = (60.0 * i - 30.0) * PI / 180.0
        Offset(
            center.x + radius * cos(angleRad).toFloat(),
            center.y + radius * sin(angleRad).toFloat()
        )
    }

private fun appendHexToPath(path: Path, center: Offset, radius: Float) {
    for (i in 0 until 6) {
        val angleRad = (60.0 * i - 30.0) * PI / 180.0
        val vx = center.x + radius * cos(angleRad).toFloat()
        val vy = center.y + radius * sin(angleRad).toFloat()
        if (i == 0) path.moveTo(vx, vy) else path.lineTo(vx, vy)
    }
    path.close()
}

private fun hexPath(center: Offset, radius: Float): Path = Path().apply {
    appendHexToPath(this, center, radius)
}

private fun DrawScope.drawHexFill(center: Offset, radius: Float, color: Color) {
    drawPath(hexPath(center, radius), color = color)
}

private fun DrawScope.drawHexOutline(center: Offset, radius: Float, color: Color, strokeWidth: Float) {
    drawPath(hexPath(center, radius), color = color, style = Stroke(width = strokeWidth))
}

private fun DrawScope.drawBoardFrame(origin: Offset, hexSize: Float, isNightCycle: Boolean) {
    val cornerOffsets = (1..6).map { pip ->
        val c = HexMath.CORNER_HEXES.getValue(pip)
        val (px, py) = HexMath.hexToPixel(c, hexSize)
        val dir = HexMath.directionForPip(pip)
        val (dx, dy) = HexMath.hexToPixel(dir, hexSize * 0.85f)
        Offset(origin.x + px + dx, origin.y + py + dy)
    }
    val framePath = Path().apply {
        cornerOffsets.forEachIndexed { idx, pt ->
            if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
        }
        close()
    }
    val baseFill = if (isNightCycle) Color(0xFF0A0F18) else Color(0xFF1F1914)
    val rimWood = if (isNightCycle) Color(0xFF212B3A) else Color(0xFF5D4B37)
    val rimBrass = if (isNightCycle) Color(0xFF4C5E78).copy(alpha = 0.5f) else BrassGold.copy(alpha = 0.55f)
    drawPath(framePath, color = baseFill)
    drawPath(framePath, color = rimWood, style = Stroke(width = (hexSize * 0.38f).coerceAtLeast(3.2f), join = StrokeJoin.Round))
    drawPath(framePath, color = rimBrass, style = Stroke(width = 1.6f, join = StrokeJoin.Round))
}

private fun DrawScope.drawCornerPipMarkers(origin: Offset, hexSize: Float, isNightCycle: Boolean) {
    val badgeRadius = (hexSize * 0.72f).coerceIn(8f, 22f)
    val plaqueFill = if (isNightCycle) Color(0xFF0D131F) else Color(0xFF16120E)
    val rimColor = if (isNightCycle) Color(0xFF6B7B94) else BrassGold
    val pipColor = if (isNightCycle) Color(0xFFAAB8CC) else ParchmentLight
    for (pip in 1..6) {
        val corner = HexMath.CORNER_HEXES.getValue(pip)
        val (px, py) = HexMath.hexToPixel(corner, hexSize)
        val dir = HexMath.directionForPip(pip)
        val (dx, dy) = HexMath.hexToPixel(dir, hexSize * 1.15f)
        val pos = Offset(origin.x + px + dx, origin.y + py + dy)

        drawRoundRect(
            color = plaqueFill,
            topLeft = Offset(pos.x - badgeRadius, pos.y - badgeRadius),
            size = Size(badgeRadius * 2, badgeRadius * 2),
            cornerRadius = CornerRadius(badgeRadius * 0.35f, badgeRadius * 0.35f)
        )
        drawRoundRect(
            color = rimColor,
            topLeft = Offset(pos.x - badgeRadius, pos.y - badgeRadius),
            size = Size(badgeRadius * 2, badgeRadius * 2),
            cornerRadius = CornerRadius(badgeRadius * 0.35f, badgeRadius * 0.35f),
            style = Stroke(width = 1.6f)
        )
        drawDiePips(pos, badgeRadius * 1.55f, pip, pipColor)
    }
}

private fun DrawScope.drawOpenGroundBevel(center: Offset, hexSize: Float) {
    val verts = hexVertices(center, hexSize * 0.945f)
    drawLine(Color(0xFFE0D0B8).copy(alpha = 0.28f), verts[3], verts[4], (hexSize * 0.06f).coerceAtLeast(0.8f))
    drawLine(Color(0xFFE0D0B8).copy(alpha = 0.28f), verts[4], verts[5], (hexSize * 0.06f).coerceAtLeast(0.8f))
    drawLine(Color(0xFF6B5944).copy(alpha = 0.42f), verts[0], verts[1], (hexSize * 0.06f).coerceAtLeast(0.8f))
    drawLine(Color(0xFF6B5944).copy(alpha = 0.42f), verts[1], verts[2], (hexSize * 0.06f).coerceAtLeast(0.8f))
    drawHexOutline(center, hexSize * 0.96f, TerrainOpenGroundEdge.copy(alpha = 0.72f), 0.9f)
}

private fun DrawScope.drawNonOpenHexTile(
    center: Offset,
    hexSize: Float,
    tile: HexTile,
    allTiles: Map<HexCoord, HexTile>,
    painters: BoardSymbolPainters
) {
    val baseFill = when (tile.terrain) {
        TerrainType.OPEN_GROUND -> Color.Transparent
        TerrainType.TRENCH -> TerrainTrench
        TerrainType.MG_NEST -> TerrainMgNest
        TerrainType.RUINS -> TerrainRuins
        TerrainType.GREEN_THICKET -> TerrainGreenThicket
        TerrainType.BLASTED_WOODS -> TerrainBlastedWoods
        TerrainType.SHELL_HOLE -> TerrainShellHole
        TerrainType.BRIDGE -> TerrainDeepWater
        TerrainType.SHALLOW_WATER -> TerrainShallowWater
        TerrainType.DEEP_WATER -> TerrainDeepWater
        TerrainType.MINEFIELD -> TerrainMinefield
    }

    val tileRadius = hexSize * 0.968f
    drawHexFill(center, tileRadius, baseFill)

    val symSize = hexSize * 1.52f
    when (tile.terrain) {
        TerrainType.OPEN_GROUND -> Unit

        TerrainType.TRENCH -> {
            drawTrenchDetail(center, hexSize, tile, allTiles)
            if (tile.isFloodedShallow) {
                drawHexFill(center, hexSize * 0.86f, TerrainShallowWater.copy(alpha = 0.44f))
                drawHexOutline(center, hexSize * 0.86f, Color(0xFF79C6D8).copy(alpha = 0.65f), 1.2f)
            }
        }

        TerrainType.MG_NEST -> {
            drawHexOutline(center, hexSize * 0.92f, BrassGold.copy(alpha = 0.78f), (hexSize * 0.10f).coerceAtLeast(1.3f))
            drawCenteredVector(painters.mgNest, center, symSize)
        }

        TerrainType.RUINS -> {
            drawHexOutline(center, hexSize * 0.94f, Color(0xFF564F47), 1.1f)
            drawCenteredVector(painters.ruins, center, symSize)
            if (tile.isCentralStrategic) {
                drawCenteredVector(
                    painter = painters.strategicStar,
                    center = Offset(center.x + hexSize * 0.34f, center.y - hexSize * 0.30f),
                    boxSize = hexSize * 0.56f
                )
            }
        }

        TerrainType.GREEN_THICKET -> {
            // Dense, edge-to-edge leafy woodland foliage clipped cleanly to hex with per-hex organic rotation & mirroring
            val seed = (tile.coord.q * 73 + tile.coord.r * 137)
            val rotStep = ((seed % 6) + 6) % 6
            val mirror = ((seed / 6) and 1) != 0
            clipPath(hexPath(center, tileRadius)) {
                drawCenteredTransformedVector(
                    painter = painters.greenThicket,
                    center = center,
                    boxSize = hexSize * 2.04f,
                    rotationDegrees = rotStep * 60f,
                    mirrorX = mirror
                )
            }
            drawHexOutline(center, hexSize * 0.955f, Color(0xFF1A3014).copy(alpha = 0.72f), 1.0f)
        }

        TerrainType.BLASTED_WOODS -> {
            // High-contrast bleached ash hex with dark charred rim & stark vector deadwood
            drawHexOutline(center, hexSize * 0.94f, Color(0xFF2D251E), (hexSize * 0.10f).coerceAtLeast(1.3f))
            drawCenteredVector(painters.blastedWoods, center, hexSize * 1.58f)
        }

        TerrainType.SHELL_HOLE -> {
            drawHexOutline(center, hexSize * 0.94f, Color(0xFF705E4C), 1.0f)
            drawCenteredVector(painters.shellHole, center, symSize)
            if (tile.isFloodedDeep) {
                drawHexFill(center, hexSize * 0.88f, TerrainDeepWater.copy(alpha = 0.82f))
                drawCenteredVector(painters.waterDeep, center, hexSize * 1.24f)
            } else if (tile.isFloodedShallow) {
                drawHexFill(center, hexSize * 0.84f, TerrainShallowWater.copy(alpha = 0.52f))
                drawHexOutline(center, hexSize * 0.84f, Color(0xFF79C6D8).copy(alpha = 0.65f), 1.1f)
            }
        }

        TerrainType.SHALLOW_WATER -> {
            drawHexOutline(center, hexSize * 0.91f, Color(0xFFA8BAAB).copy(alpha = 0.55f), (hexSize * 0.10f).coerceAtLeast(1.2f))
            drawHexOutline(center, hexSize * 0.955f, Color(0xFF132A36), 1.0f)
            drawCenteredVector(painters.waterShallow, center, symSize)
        }

        TerrainType.DEEP_WATER -> {
            drawHexOutline(center, hexSize * 0.955f, Color(0xFF102530), 1.0f)
            drawCenteredVector(painters.waterDeep, center, symSize)
        }

        TerrainType.BRIDGE -> {
            drawHexOutline(center, hexSize * 0.955f, Color(0xFF102530), 1.0f)
            drawCenteredVector(painters.waterDeep, center, symSize)
            drawCenteredVector(painters.bridge, center, hexSize * 1.56f)
            if (tile.isCentralStrategic) {
                drawCenteredVector(painters.strategicStar, center, hexSize * 0.54f)
            }
        }

        TerrainType.MINEFIELD -> {
            drawHexOutline(center, hexSize * 0.92f, CrimsonAlert.copy(alpha = 0.90f), (hexSize * 0.12f).coerceAtLeast(1.5f))
            drawCenteredVector(painters.minefield, center, symSize)
        }
    }

    if (tile.hasBarbedWire) {
        drawCenteredVector(painters.barbedWire, center, hexSize * 1.48f)
    }

    if (tile.construction != null) {
        drawConstructionBadge(center, hexSize)
    }
}

private fun DrawScope.drawConstructionBadge(center: Offset, hexSize: Float) {
    val badgeCenter = Offset(center.x, center.y - hexSize * 0.56f)
    drawCircle(SepiaInk, radius = hexSize * 0.26f, center = badgeCenter)
    drawCircle(BrassBright, radius = hexSize * 0.21f, center = badgeCenter)
    drawCircle(SepiaInk, radius = hexSize * 0.08f, center = badgeCenter)
}

private fun DrawScope.drawTrenchDetail(
    center: Offset,
    hexSize: Float,
    tile: HexTile,
    allTiles: Map<HexCoord, HexTile>
) {
    // Dynamic multi-direction connected earthwork trench + duckboard slats
    drawHexOutline(center, hexSize * 0.91f, TerrainTrenchParapet, (hexSize * 0.15f).coerceAtLeast(1.6f))
    drawCircle(Color(0xFF2A1E15), hexSize * 0.42f, center)

    var hasNeighbor = false
    for (dir in HexMath.DIRECTIONS) {
        val neighbor = tile.coord + dir
        if (allTiles[neighbor]?.terrain?.isExcavated() == true) {
            hasNeighbor = true
            val (dx, dy) = HexMath.hexToPixel(dir, hexSize * 0.52f)
            val endPt = Offset(center.x + dx, center.y + dy)
            drawLine(
                color = Color(0xFF1A120C),
                start = center,
                end = endPt,
                strokeWidth = (hexSize * 0.48f).coerceAtLeast(3.4f),
                cap = StrokeCap.Round
            )
            drawLine(
                color = Color(0xFF3E2D1F),
                start = center,
                end = endPt,
                strokeWidth = (hexSize * 0.30f).coerceAtLeast(2.2f),
                cap = StrokeCap.Round
            )
            val len = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
            val nx = -dy / len
            val ny = dx / len
            val slatHalf = hexSize * 0.14f
            for (t in listOf(0.35f, 0.72f)) {
                val sx = center.x + dx * t
                val sy = center.y + dy * t
                drawLine(
                    color = Color(0xFF70573E),
                    start = Offset(sx - nx * slatHalf, sy - ny * slatHalf),
                    end = Offset(sx + nx * slatHalf, sy + ny * slatHalf),
                    strokeWidth = (hexSize * 0.08f).coerceAtLeast(1f)
                )
            }
        }
    }

    val plankW = hexSize * 0.24f
    val plankSw = (hexSize * 0.085f).coerceAtLeast(1f)
    if (!hasNeighbor) {
        drawCircle(Color(0xFF1A120C), hexSize * 0.34f, center)
    }
    drawLine(Color(0xFF7D6247), Offset(center.x - plankW, center.y - hexSize * 0.11f), Offset(center.x + plankW, center.y - hexSize * 0.11f), plankSw)
    drawLine(Color(0xFF7D6247), Offset(center.x - plankW, center.y + hexSize * 0.11f), Offset(center.x + plankW, center.y + hexSize * 0.11f), plankSw)
}

private fun DrawScope.drawUnitToken(
    center: Offset,
    hexSize: Float,
    unit: UnitPiece,
    factionColor: Color,
    painters: BoardSymbolPainters,
    pendingDamage: Int = 0,
    isGassed: Boolean = false,
    labelPaint: CanvasTextPaint? = null
) {
    if (unit.isSniper) {
        val r = hexSize * 0.68f
        val shadow = Path().apply {
            moveTo(center.x + 1.5f, center.y - r + 2f)
            lineTo(center.x + r + 1.5f, center.y + 2f)
            lineTo(center.x + 1.5f, center.y + r + 2f)
            lineTo(center.x - r + 1.5f, center.y + 2f)
            close()
        }
        drawPath(shadow, color = Color.Black.copy(alpha = 0.48f))

        val diamond = Path().apply {
            moveTo(center.x, center.y - r)
            lineTo(center.x + r, center.y)
            lineTo(center.x, center.y + r)
            lineTo(center.x - r, center.y)
            close()
        }
        drawPath(diamond, color = factionColor.copy(alpha = if (unit.isRevealed) 1f else 0.82f))
        drawPath(
            diamond,
            color = if (isGassed) Color(0xFFD6EA59) else if (unit.isRevealed) CrimsonAlert else ParchmentLight,
            style = Stroke(width = (hexSize * 0.12f).coerceAtLeast(1.6f))
        )
        drawCenteredVector(painters.sniper, center, r * 1.48f)
    } else {
        val dieSize = hexSize * 1.14f
        val half = dieSize / 2f
        val corner = CornerRadius(dieSize * 0.22f, dieSize * 0.22f)
        val topLeft = Offset(center.x - half, center.y - half)

        drawRoundRect(
            color = Color.Black.copy(alpha = 0.52f),
            topLeft = Offset(topLeft.x + 1.8f, topLeft.y + 2.4f),
            size = Size(dieSize, dieSize),
            cornerRadius = corner
        )
        drawRoundRect(
            color = factionColor,
            topLeft = topLeft,
            size = Size(dieSize, dieSize),
            cornerRadius = corner
        )
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(Color.White.copy(alpha = 0.30f), Color.Transparent),
                start = topLeft,
                end = center
            ),
            topLeft = topLeft,
            size = Size(dieSize, dieSize),
            cornerRadius = corner
        )
        drawRoundRect(
            color = when {
                isGassed -> Color(0xFFD6EA59)
                unit.hasFiredThisCycle -> Color.Black.copy(alpha = 0.55f)
                else -> ParchmentLight.copy(alpha = 0.90f)
            },
            topLeft = topLeft,
            size = Size(dieSize, dieSize),
            cornerRadius = corner,
            style = Stroke(width = (hexSize * if (isGassed) 0.14f else 0.10f).coerceAtLeast(1.4f))
        )

        drawDiePips(Offset(center.x + 0.6f, center.y + 0.6f), dieSize * 0.80f, unit.strength, Color.White.copy(alpha = 0.25f))
        drawDiePips(center, dieSize * 0.80f, unit.strength, Color(0xFF15120E))

        if (unit.carryingAirmanIntel || unit.escortingWoundedTeamId != null) {
            drawCenteredVector(
                painter = painters.strategicStar,
                center = Offset(center.x + half * 0.80f, center.y - half * 0.80f),
                boxSize = hexSize * 0.64f
            )
        }
    }

    // Simultaneous Small Arms casualty badge (applied together at end of Phase 3)
    if (pendingDamage > 0 && labelPaint != null) {
        val badgeCenter = Offset(center.x + hexSize * 0.52f, center.y + hexSize * 0.44f)
        val badgeRadius = (hexSize * 0.36f).coerceAtLeast(7.5f)
        drawCircle(color = CrimsonAlert, radius = badgeRadius, center = badgeCenter)
        drawCircle(color = ParchmentLight, radius = badgeRadius, center = badgeCenter, style = Stroke(width = 1.2f))
        drawBadgeText(
            center = badgeCenter,
            text = "-$pendingDamage",
            textSizePx = (hexSize * 0.36f).coerceIn(8f, 15f),
            color = ParchmentLight,
            paint = labelPaint
        )
    }
}

private fun DrawScope.drawDiePips(center: Offset, areaSize: Float, value: Int, pipColor: Color) {
    val step = areaSize * 0.29f
    val pipRadius = (areaSize * 0.115f).coerceAtLeast(1.3f)

    val positions: List<Pair<Float, Float>> = when (value.coerceIn(1, 6)) {
        1 -> listOf(0f to 0f)
        2 -> listOf(-step to -step, step to step)
        3 -> listOf(-step to -step, 0f to 0f, step to step)
        4 -> listOf(-step to -step, step to -step, -step to step, step to step)
        5 -> listOf(-step to -step, step to -step, 0f to 0f, -step to step, step to step)
        else -> listOf(-step to -step, step to -step, -step to 0f, step to 0f, -step to step, step to step)
    }

    for ((dx, dy) in positions) {
        drawCircle(color = pipColor, radius = pipRadius, center = Offset(center.x + dx, center.y + dy))
    }
}

private fun DrawScope.drawFlareToken(
    center: Offset,
    hexSize: Float,
    driftDirection: Int,
    painters: BoardSymbolPainters
) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFFFCE0), FlareAmber.copy(alpha = 0.65f), Color.Transparent),
            center = center,
            radius = hexSize * 1.1f
        ),
        radius = hexSize * 1.1f,
        center = center
    )
    drawCenteredVector(painters.flare, center, hexSize * 1.48f)

    // Wind-drift directional arrowhead
    val dir = HexMath.directionForPip(driftDirection)
    val (dx, dy) = HexMath.hexToPixel(dir, hexSize * 0.88f)
    val tip = Offset(center.x + dx, center.y + dy)
    val shaftSw = (hexSize * 0.12f).coerceAtLeast(1.6f)
    drawLine(Color(0xFFFFE590), center, tip, shaftSw, StrokeCap.Round)

    val angle = atan2(dy.toDouble(), dx.toDouble())
    val headLen = hexSize * 0.30f
    for (delta in listOf(2.55, -2.55)) {
        val hx = tip.x + headLen * cos(angle + delta).toFloat()
        val hy = tip.y + headLen * sin(angle + delta).toFloat()
        drawLine(Color(0xFFFFE590), tip, Offset(hx, hy), shaftSw, StrokeCap.Round)
    }
}

private fun DrawScope.drawWoundedToken(
    center: Offset,
    hexSize: Float,
    teamColor: Color,
    painters: BoardSymbolPainters
) {
    val r = hexSize * 0.62f
    drawCircle(Color.Black.copy(alpha = 0.45f), r, Offset(center.x + 1.5f, center.y + 1.5f))
    drawCenteredVector(painters.wounded, center, hexSize * 1.38f)
    drawCircle(teamColor, r * 0.86f, center, style = Stroke(width = (hexSize * 0.13f).coerceAtLeast(1.8f)))
}

private fun DrawScope.drawArtilleryCrosshair(
    center: Offset,
    hexSize: Float,
    shellNum: Int,
    paint: CanvasTextPaint,
    painters: BoardSymbolPainters,
    badgeLabel: String? = null
) {
    drawCenteredVector(painters.artilleryTarget, center, hexSize * 1.78f)
    drawBadgeText(
        center = Offset(center.x, center.y - hexSize * 0.72f),
        text = badgeLabel ?: "#$shellNum",
        textSizePx = hexSize * 0.50f,
        color = if (badgeLabel != null) Color(0xFFD6EA59) else BrassBright,
        paint = paint
    )
}

private fun DrawScope.drawFireReticle(center: Offset, hexSize: Float, threshold: Int, paint: CanvasTextPaint) {
    drawHexOutline(center, hexSize * 0.92f, CrimsonAlert, (hexSize * 0.16f).coerceAtLeast(2.2f))
    val pillY = center.y - hexSize * 0.78f
    drawRoundRect(
        color = CrimsonAlert,
        topLeft = Offset(center.x - hexSize * 0.58f, pillY - hexSize * 0.34f),
        size = Size(hexSize * 1.16f, hexSize * 0.64f),
        cornerRadius = CornerRadius(6f, 6f)
    )
    drawBadgeText(Offset(center.x, pillY), "$threshold+", hexSize * 0.48f, ParchmentLight, paint)
}

private fun DrawScope.drawBadgeText(center: Offset, text: String, textSizePx: Float, color: Color, paint: CanvasTextPaint) {
    paint.textSize = textSizePx.coerceIn(11f, 30f)
    paint.color = color.toArgb()
    val yOffset = (paint.descent + paint.ascent) / 2f
    drawCenteredText(text, center.x, center.y - yOffset, paint)
}

/**
 * Subtle animated smoke column rising from a recent artillery shell impact crater
 * (flagged for one full cycle so commanders can easily perceive the last shell impact).
 */
private fun DrawScope.drawRisingCraterSmoke(
    center: Offset,
    hexSize: Float,
    coord: HexCoord,
    phase: Float,
    isNightCycle: Boolean
) {
    val seedHash = ((coord.q * 37 + coord.r * 91) and 0xFF) / 255f
    val emberPulse = 0.72f + 0.28f * sin(((phase + seedHash) * 2.0 * PI)).toFloat()

    // Soft scorch ring & faint glowing ember core inside the crater
    val coreRadius = (hexSize * 0.44f).coerceAtLeast(6f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFFE07A38).copy(alpha = (if (isNightCycle) 0.34f else 0.24f) * emberPulse),
                Color(0xFF2B241E).copy(alpha = 0.22f),
                Color.Transparent
            ),
            center = center,
            radius = coreRadius
        ),
        radius = coreRadius,
        center = center
    )

    // 4 staggered rising wisps of soft translucent smoke curling upward
    val smokeInner = if (isNightCycle) Color(0xFFB5C2CF) else Color(0xFFE2DDD3)
    val smokeOuter = if (isNightCycle) Color(0xFF6A7786) else Color(0xFF969087)
    val baseMaxAlpha = if (isNightCycle) 0.42f else 0.48f

    for (i in 0 until 4) {
        val t = (phase + seedHash + i * 0.25f) % 1f
        val fadeIn = (t / 0.18f).coerceIn(0f, 1f)
        val fadeOut = (1f - t) * (1f - t * 0.35f)
        val alpha = (fadeIn * fadeOut * baseMaxAlpha).coerceIn(0f, 0.55f)
        if (alpha <= 0.01f) continue

        val rise = hexSize * (0.12f + t * 1.48f)
        val windDrift = hexSize * (t * 0.34f + sin((t * 2.0 * PI + i * 1.3 + seedHash * 6.0)).toFloat() * 0.16f)
        val puffCenter = Offset(center.x + windDrift, center.y - rise)
        val puffRadius = (hexSize * (0.19f + t * 0.34f)).coerceAtLeast(4f)

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    smokeInner.copy(alpha = alpha),
                    smokeOuter.copy(alpha = alpha * 0.55f),
                    Color.Transparent
                ),
                center = puffCenter,
                radius = puffRadius
            ),
            radius = puffRadius,
            center = puffCenter
        )
    }
}

internal const val RAIN_DARK_BACKGROUND_THRESHOLD = 0.30f

internal fun Color.perceivedLuminance(): Float =
    (0.299f * red + 0.587f * green + 0.114f * blue).coerceIn(0f, 1f)

internal fun blendOver(foreground: Color, foregroundAlpha: Float, background: Color): Color {
    val a = foregroundAlpha.coerceIn(0f, 1f)
    val inv = 1f - a
    return Color(
        red = foreground.red * a + background.red * inv,
        green = foreground.green * a + background.green * inv,
        blue = foreground.blue * a + background.blue * inv,
        alpha = 1f
    )
}

internal fun applyNightShading(
    baseColor: Color,
    isNightCycle: Boolean,
    isFlareLit: Boolean,
    isListeningPost: Boolean
): Color {
    if (!isNightCycle) return baseColor
    return if (isFlareLit) {
        blendOver(FlareAmber, 0.14f, baseColor)
    } else {
        val dimAlpha = if (isListeningPost) 0.56f else 0.72f
        blendOver(Color(0xFF050A14), dimAlpha, baseColor)
    }
}

internal fun computeTileRenderedColor(
    tile: HexTile,
    isNightCycle: Boolean,
    isFlareLit: Boolean,
    isListeningPost: Boolean
): Color {
    val baseColor = when (tile.terrain) {
        TerrainType.OPEN_GROUND -> TerrainOpenGround
        TerrainType.TRENCH -> if (tile.isFloodedShallow) {
            blendOver(TerrainShallowWater, 0.44f, TerrainTrench)
        } else {
            TerrainTrench
        }
        TerrainType.MG_NEST -> TerrainMgNest
        TerrainType.RUINS -> TerrainRuins
        TerrainType.GREEN_THICKET -> TerrainGreenThicket
        TerrainType.BLASTED_WOODS -> TerrainBlastedWoods
        TerrainType.SHELL_HOLE -> when {
            tile.isFloodedDeep -> blendOver(TerrainDeepWater, 0.82f, TerrainShellHole)
            tile.isFloodedShallow -> blendOver(TerrainShallowWater, 0.52f, TerrainShellHole)
            else -> TerrainShellHole
        }
        TerrainType.BRIDGE -> blendOver(TerrainBridge, 0.72f, TerrainDeepWater)
        TerrainType.SHALLOW_WATER -> TerrainShallowWater
        TerrainType.DEEP_WATER -> TerrainDeepWater
        TerrainType.MINEFIELD -> TerrainMinefield
    }
    return applyNightShading(
        baseColor = baseColor,
        isNightCycle = isNightCycle,
        isFlareLit = isFlareLit,
        isListeningPost = isListeningPost
    )
}

/**
 * Inverts raindrop tone against the underlying background value:
 * backgrounds darker than 30% luminance receive crisp white raindrops;
 * backgrounds at or above 30% luminance receive crisp black raindrops.
 */
internal fun raindropColorForBackgroundLuminance(luminance: Float): Color =
    if (luminance < RAIN_DARK_BACKGROUND_THRESHOLD) Color.White else Color.Black

/**
 * Scenario 3: Endless Rain — full-map animated drizzle texture with background-inverted
 * high-contrast raindrops (white over <30% dark regions, black over >=30% lighter regions)
 * active across both Daylight and Darkness cycles.
 */
private fun DrawScope.drawEndlessRainDrizzleOverlay(
    rainPhase: Float,
    mistPhase: Float,
    isNightCycle: Boolean,
    origin: Offset,
    hexSize: Float,
    hexBackgroundLuminance: Map<HexCoord, Float>,
    unitRenderedLuminance: Map<HexCoord, Float>
) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return

    val offBoardLuminance = if (isNightCycle) 0.06f else 0.11f
    val unitHitRadiusSq = (hexSize * 0.58f) * (hexSize * 0.58f)

    fun sampleLuminance(px: Float, py: Float): Float {
        val coord = HexMath.pixelToHex(px - origin.x, py - origin.y, hexSize)
        if (!coord.isOnBoard()) return offBoardLuminance
        val unitLum = unitRenderedLuminance[coord]
        if (unitLum != null) {
            val (hx, hy) = HexMath.hexToPixel(coord, hexSize)
            val dx = px - (origin.x + hx)
            val dy = py - (origin.y + hy)
            if (dx * dx + dy * dy <= unitHitRadiusSq) {
                return unitLum
            }
        }
        return hexBackgroundLuminance[coord] ?: offBoardLuminance
    }

    fun drawInvertedStreak(
        start: Offset,
        end: Offset,
        strokeWidth: Float,
        whiteAlpha: Float,
        blackAlpha: Float
    ) {
        val startColor = raindropColorForBackgroundLuminance(sampleLuminance(start.x, start.y))
        val endColor = raindropColorForBackgroundLuminance(sampleLuminance(end.x, end.y))
        if (startColor == endColor) {
            val alpha = if (startColor == Color.White) whiteAlpha else blackAlpha
            drawLine(
                color = startColor.copy(alpha = alpha),
                start = start,
                end = end,
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
        } else {
            val mid = Offset((start.x + end.x) * 0.5f, (start.y + end.y) * 0.5f)
            val startAlpha = if (startColor == Color.White) whiteAlpha else blackAlpha
            val endAlpha = if (endColor == Color.White) whiteAlpha else blackAlpha
            drawLine(
                color = startColor.copy(alpha = startAlpha),
                start = start,
                end = mid,
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
            drawLine(
                color = endColor.copy(alpha = endAlpha),
                start = mid,
                end = end,
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
        }
    }

    // 1. Subtle transparent overcast gray wash (day & night)
    val washColor = if (isNightCycle) Color(0xFF708090) else Color(0xFF8C969E)
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                washColor.copy(alpha = if (isNightCycle) 0.10f else 0.12f),
                washColor.copy(alpha = if (isNightCycle) 0.07f else 0.08f),
                washColor.copy(alpha = if (isNightCycle) 0.10f else 0.12f)
            )
        ),
        size = size
    )

    // 2. Soft drifting translucent gray mist veils for subtle atmospheric depth
    val mistColor = if (isNightCycle) Color(0xFF8E9EAE) else Color(0xFFC2CBD2)
    for (m in 0 until 3) {
        val mx = ((mistPhase + m * 0.34f) % 1f) * (w + 360f) - 180f
        val my = h * (0.22f + m * 0.28f)
        val mr = min(w, h) * 0.42f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    mistColor.copy(alpha = if (isNightCycle) 0.045f else 0.055f),
                    Color.Transparent
                ),
                center = Offset(mx, my),
                radius = mr
            ),
            radius = mr,
            center = Offset(mx, my)
        )
    }

    // 3. Two parallax layers of background-inverted wind-slanted raindrops
    val pad = 48f
    val spanW = w + pad * 2f
    val spanH = h + pad * 2f

    // Background fine drizzle (96 streaks)
    for (i in 0 until 96) {
        val hx = ((i * 7919 + 104729) % 1000) / 1000f
        val hy = ((i * 6271 + 49999) % 1000) / 1000f
        val speed = 0.85f + ((i * 37) % 10) * 0.03f
        val progress = (hy + rainPhase * speed) % 1f
        val xPos = ((hx * spanW - rainPhase * speed * spanH * 0.19f) % spanW + spanW) % spanW - pad
        val yPos = progress * spanH - pad
        val len = 15f + (i % 5) * 3.5f
        val dx = -len * 0.21f
        val whiteAlpha = 0.44f + (i % 4) * 0.04f
        val blackAlpha = 0.42f + (i % 4) * 0.04f
        drawInvertedStreak(
            start = Offset(xPos, yPos),
            end = Offset(xPos + dx, yPos + len),
            strokeWidth = 1.25f,
            whiteAlpha = whiteAlpha,
            blackAlpha = blackAlpha
        )
    }

    // Foreground sharper raindrops (56 streaks)
    for (i in 0 until 56) {
        val hx = ((i * 4993 + 22111) % 1000) / 1000f
        val hy = ((i * 8191 + 7731) % 1000) / 1000f
        val speed = 1.25f + ((i * 53) % 8) * 0.04f
        val progress = (hy + rainPhase * speed) % 1f
        val xPos = ((hx * spanW - rainPhase * speed * spanH * 0.22f) % spanW + spanW) % spanW - pad
        val yPos = progress * spanH - pad
        val len = 22f + (i % 4) * 4.5f
        val dx = -len * 0.22f
        val whiteAlpha = 0.64f + (i % 3) * 0.07f
        val blackAlpha = 0.60f + (i % 3) * 0.07f
        drawInvertedStreak(
            start = Offset(xPos, yPos),
            end = Offset(xPos + dx, yPos + len),
            strokeWidth = 1.75f,
            whiteAlpha = whiteAlpha,
            blackAlpha = blackAlpha
        )
    }

    // 4. Crisp background-inverted raindrop ripple rings across the damp ground
    for (r in 0 until 16) {
        val rx = (((r * 3571 + 1193) % 920) / 1000f + 0.04f) * w
        val ry = (((r * 5417 + 2837) % 920) / 1000f + 0.04f) * h
        val rt = (rainPhase + r * 0.0625f) % 1f
        val rippleColor = raindropColorForBackgroundLuminance(sampleLuminance(rx, ry))
        val rippleAlpha = (1f - rt) * (if (rippleColor == Color.White) 0.58f else 0.52f)
        if (rippleAlpha > 0.03f) {
            drawCircle(
                color = rippleColor.copy(alpha = rippleAlpha),
                radius = 2f + rt * 10.5f,
                center = Offset(rx, ry),
                style = Stroke(width = 1.25f)
            )
        }
    }
}


