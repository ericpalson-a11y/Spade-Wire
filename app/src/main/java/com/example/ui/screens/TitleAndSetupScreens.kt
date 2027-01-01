package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.SavedGameSlot
import com.example.game.EditorBrush
import com.example.game.GameMode
import com.example.game.HexCoord
import com.example.game.MapPreset
import com.example.game.SavedGamesUiState
import com.example.game.ScenarioType
import com.example.game.SetupConfig
import com.example.game.StagingAlignment
import com.example.game.TerrainType
import com.example.platform.AppPlatform
import com.example.platform.BackHandler
import com.example.platform.stringResource
import com.example.ui.components.BoardCameraState
import com.example.ui.components.DieFaceIcon
import com.example.ui.components.FieldManualDialog
import com.example.ui.components.HexBoardCanvas
import com.example.ui.components.LoadSavedGamesDialog
import com.example.ui.components.TerrainSymbolPreview
import com.example.ui.theme.BrassBright
import com.example.ui.theme.BrassContainer
import com.example.ui.theme.BrassGold
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.FactionCrimson
import com.example.ui.theme.FactionForest
import com.example.ui.theme.FactionHorizon
import com.example.ui.theme.FactionOchre
import com.example.ui.theme.ParchmentLight
import com.example.ui.theme.ParchmentMid
import com.example.ui.theme.ParchmentMuted
import com.example.ui.theme.SepiaInk
import com.example.ui.theme.WalnutBorder
import com.example.ui.theme.WalnutDeep
import com.example.ui.theme.WalnutElevated
import com.example.ui.theme.WalnutSurface
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun TitleScreen(
    hasActiveBattle: Boolean,
    showFieldManual: Boolean,
    showLoadGamesDialog: Boolean,
    savedGamesState: SavedGamesUiState,
    isLoadingBattle: Boolean,
    isPlaytestMode: Boolean,
    statusBannerMessage: String?,
    commanderName: String,
    onNewOperation: () -> Unit,
    onOpenCampaign: () -> Unit,
    onResumeBattle: () -> Unit,
    onOpenLoadGames: () -> Unit,
    onCloseLoadGames: () -> Unit,
    onLoadSlot: (SavedGameSlot) -> Unit,
    onDeleteSlot: (SavedGameSlot) -> Unit,
    onDismissStatusBanner: () -> Unit,
    onOpenManual: () -> Unit,
    onCloseManual: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onSignOutOrSignIn: () -> Unit
) {
    val savedCount = (savedGamesState as? SavedGamesUiState.Success)?.saves?.size ?: 0

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF282018), WalnutDeep, Color(0xFF120F0C))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top commander identity & Sign In / Sign Out bar
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isPlaytestMode) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = BrassContainer,
                    border = BorderStroke(1.dp, BrassGold.copy(alpha = 0.7f))
                ) {
                    Text(
                        text = "TEST MODE",
                        style = MaterialTheme.typography.labelSmall,
                        color = BrassBright,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                OutlinedButton(
                    onClick = onSignOutOrSignIn,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, WalnutBorder),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("open_sign_in_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Login,
                        contentDescription = null,
                        tint = BrassBright,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "GOOGLE SIGN-IN",
                        style = MaterialTheme.typography.labelSmall,
                        color = ParchmentLight
                    )
                }
            } else {
                if (commanderName.isNotBlank()) {
                    Text(
                        text = commanderName,
                        style = MaterialTheme.typography.labelSmall,
                        color = ParchmentMuted
                    )
                }
                if (AppPlatform.supportsAccounts) {
                    IconButton(
                        onClick = onSignOutOrSignIn,
                        modifier = Modifier.testTag("sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = stringResource(R.string.sign_out_desc),
                            tint = ParchmentMid
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Ornamental War Office Crest
            WarOfficeEmblem(modifier = Modifier.size(124.dp))

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "DEPARTMENT OF TACTICAL OPERATIONS · 1916–1918",
                style = MaterialTheme.typography.labelSmall,
                color = BrassGold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "SPADE & WIRE",
                style = MaterialTheme.typography.displayLarge,
                color = ParchmentLight,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "A Tactical Game of Western Front Trench Warfare",
                style = MaterialTheme.typography.bodyLarge,
                color = ParchmentMid,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(22.dp))

            // Spec placard matching Official Rulebook cover
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = WalnutSurface.copy(alpha = 0.92f),
                border = BorderStroke(1.2.dp, WalnutBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "271-HEX SECTOR OF NO MAN'S LAND",
                        style = MaterialTheme.typography.titleMedium,
                        color = BrassBright
                    )
                    Text(
                        text = "Excavate zigzagging earthworks to block artillery line-of-sight blasts, construct Machine Gun Nests and Barbed Wire, illuminate night trenches with drifting Flares, and outlast the enemy across 3 Days (18 Cycles).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ParchmentMid
                    )
                    HorizontalDivider(color = WalnutBorder)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        SpecStat("271", "HEXES")
                        SpecStat("1v1 / 2v2", "MODES")
                        SpecStat("6", "VARIANTS")
                        SpecStat("7-HEX", "CAMPAIGN")
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            if (hasActiveBattle) {
                Button(
                    onClick = onResumeBattle,
                    colors = ButtonDefaults.buttonColors(containerColor = BrassGold, contentColor = SepiaInk),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(vertical = 15.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("resume_battle_button")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("RESUME ACTIVE OPERATION", style = MaterialTheme.typography.labelLarge)
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            Button(
                onClick = onNewOperation,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (hasActiveBattle) WalnutElevated else BrassGold,
                    contentColor = if (hasActiveBattle) BrassBright else SepiaInk
                ),
                border = if (hasActiveBattle) BorderStroke(1.dp, BrassGold) else null,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(vertical = 15.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("new_operation_button")
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("NEW OPERATION", style = MaterialTheme.typography.labelLarge)
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedButton(
                onClick = onOpenCampaign,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.3.dp, BrassGold),
                contentPadding = PaddingValues(vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_campaign_button")
            ) {
                Icon(Icons.Default.Map, contentDescription = null, tint = BrassBright)
                Spacer(modifier = Modifier.width(8.dp))
                Text("7-SECTOR CAMPAIGN", style = MaterialTheme.typography.labelLarge, color = BrassBright)
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (statusBannerMessage != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = BrassContainer.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, BrassBright),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                        .clickable { onDismissStatusBanner() }
                        .testTag("title_status_banner")
                ) {
                    Text(
                        text = statusBannerMessage,
                        style = MaterialTheme.typography.labelMedium,
                        color = ParchmentLight,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            OutlinedButton(
                onClick = onOpenLoadGames,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.2.dp, BrassGold.copy(alpha = 0.85f)),
                contentPadding = PaddingValues(vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("load_saved_games_button")
            ) {
                Icon(Icons.Default.FolderOpen, contentDescription = null, tint = BrassBright)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (savedCount > 0) "SAVED OPERATIONS ($savedCount)" else "SAVED OPERATIONS",
                    style = MaterialTheme.typography.labelLarge,
                    color = BrassBright
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedButton(
                onClick = onOpenManual,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, WalnutBorder),
                contentPadding = PaddingValues(vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("title_field_manual_button")
            ) {
                Icon(Icons.Default.MenuBook, contentDescription = null, tint = BrassGold)
                Spacer(modifier = Modifier.width(8.dp))
                Text("OFFICIAL FIELD MANUAL", style = MaterialTheme.typography.labelLarge, color = ParchmentLight)
            }

            if (AppPlatform.supportsAppUpdates) {
                Spacer(modifier = Modifier.height(10.dp))

                OutlinedButton(
                    onClick = onCheckForUpdates,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, WalnutBorder),
                    contentPadding = PaddingValues(vertical = 14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("title_check_updates_button")
                ) {
                    Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = BrassBright)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "CHECK FOR UPDATES (v${AppPlatform.versionName})",
                        style = MaterialTheme.typography.labelLarge,
                        color = ParchmentMid
                    )
                }
            }
        }
    }

    if (showFieldManual) {
        FieldManualDialog(onDismiss = onCloseManual)
    }

    if (showLoadGamesDialog) {
        LoadSavedGamesDialog(
            savedGamesState = savedGamesState,
            isLoadingBattle = isLoadingBattle,
            isPlaytestMode = isPlaytestMode,
            onDismiss = onCloseLoadGames,
            onLoadSlot = onLoadSlot,
            onDeleteSlot = onDeleteSlot
        )
    }
}

@Composable
private fun SpecStat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, color = BrassBright)
        Text(label, style = MaterialTheme.typography.labelSmall, color = ParchmentMuted)
    }
}

@Composable
private fun WarOfficeEmblem(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val rOuter = size.minDimension * 0.46f
        val rInner = size.minDimension * 0.37f

        fun hex(radius: Float): Path = Path().apply {
            for (i in 0 until 6) {
                val a = (60.0 * i - 30.0) * PI / 180.0
                val x = c.x + radius * cos(a).toFloat()
                val y = c.y + radius * sin(a).toFloat()
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }

        drawPath(hex(rOuter), color = WalnutSurface)
        drawPath(hex(rOuter), color = BrassGold, style = Stroke(width = 4f))
        drawPath(hex(rInner), color = BrassGold.copy(alpha = 0.45f), style = Stroke(width = 1.8f))

        // Zigzag trench motif
        val w = rInner * 0.65f
        val trenchPath = Path().apply {
            moveTo(c.x - w, c.y + 8f)
            lineTo(c.x - w * 0.45f, c.y + 8f)
            lineTo(c.x - w * 0.45f, c.y - 12f)
            lineTo(c.x + w * 0.05f, c.y - 12f)
            lineTo(c.x + w * 0.05f, c.y + 14f)
            lineTo(c.x + w * 0.52f, c.y + 14f)
            lineTo(c.x + w * 0.52f, c.y - 6f)
            lineTo(c.x + w, c.y - 6f)
        }
        drawPath(trenchPath, color = ParchmentLight, style = Stroke(width = 6f))
        drawCircle(CrimsonAlert, radius = 5.5f, center = Offset(c.x, c.y - rInner * 0.55f))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SetupScreen(
    setup: SetupConfig,
    onBack: () -> Unit,
    onSelectMode: (GameMode) -> Unit,
    onSelectScenario: (ScenarioType) -> Unit,
    onRollRandomScenario: () -> Unit,
    onSelectPreset: (MapPreset) -> Unit,
    onSelectAlignment: (StagingAlignment) -> Unit,
    onToggle2v2AiSeat: (Int) -> Unit,
    onOpenTerrainEditor: () -> Unit,
    onDeployBattle: () -> Unit
) {
    BackHandler { onBack() }

    Scaffold(
        containerColor = WalnutDeep,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Surface(color = WalnutSurface, border = BorderStroke(1.dp, WalnutBorder)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("setup_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = ParchmentLight)
                    }
                    Text(
                        text = "OPERATION BRIEFING",
                        style = MaterialTheme.typography.titleLarge,
                        color = BrassBright
                    )
                }
            }
        },
        bottomBar = {
            Surface(color = WalnutSurface, border = BorderStroke(1.dp, WalnutBorder)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenTerrainEditor,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, BrassGold),
                        contentPadding = PaddingValues(vertical = 13.dp, horizontal = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_terrain_editor_button")
                    ) {
                        Icon(Icons.Default.Terrain, contentDescription = null, tint = BrassGold, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("EDIT TERRAIN", style = MaterialTheme.typography.labelLarge, color = ParchmentLight)
                    }
                    Button(
                        onClick = onDeployBattle,
                        colors = ButtonDefaults.buttonColors(containerColor = BrassGold, contentColor = SepiaInk),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(vertical = 13.dp, horizontal = 14.dp),
                        modifier = Modifier
                            .weight(1.25f)
                            .testTag("deploy_to_sector_button")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("DEPLOY TO SECTOR", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .wrapContentWidth()
                .widthIn(max = 720.dp)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // 1. Command Mode
            SetupSectionHeader("1. COMMAND MODE")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GameMode.entries.forEach { mode ->
                    SelectableOptionCard(
                        title = mode.title,
                        subtitle = mode.subtitle,
                        selected = setup.mode == mode,
                        tag = "mode_${mode.name.lowercase()}",
                        onClick = { onSelectMode(mode) }
                    )
                }
            }

            if (setup.mode.is2v2) {
                SetupSectionHeader("2V2 COMMANDER SEATS (TAP TO TOGGLE HUMAN / AI)")
                val seats = listOf(
                    Triple(0, "Allied Alpha (You)", FactionOchre),
                    Triple(1, "Central Alpha", FactionHorizon),
                    Triple(2, "Allied Bravo", FactionCrimson),
                    Triple(3, "Central Bravo", FactionForest)
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    seats.forEach { (id, label, color) ->
                        val isAi = id in setup.team2v2AiSeats
                        FilterChip(
                            selected = !isAi,
                            enabled = id != 0,
                            onClick = { onToggle2v2AiSeat(id) },
                            label = {
                                Text(
                                    text = "$label · ${if (isAi) "AI" else "Human"}",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = WalnutElevated,
                                labelColor = ParchmentMuted,
                                selectedContainerColor = color.copy(alpha = 0.25f),
                                selectedLabelColor = ParchmentLight
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = !isAi,
                                borderColor = WalnutBorder,
                                selectedBorderColor = color
                            ),
                            modifier = Modifier.testTag("seat_toggle_$id")
                        )
                    }
                }
            }

            // 2. Scenario Variants (combinable or 1d6 random roll per Official Rulebook p.10)
            SetupSectionHeader("2. SCENARIO VARIANTS (COMBINE ANY OR ROLL 1d6)")
            OutlinedButton(
                onClick = onRollRandomScenario,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.2.dp, BrassGold),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("roll_random_scenario_button")
            ) {
                if (setup.lastRandomScenarioRoll != null) {
                    DieFaceIcon(
                        value = setup.lastRandomScenarioRoll,
                        bodyColor = ParchmentLight,
                        pipColor = SepiaInk,
                        borderColor = BrassGold,
                        size = 22.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Casino,
                        contentDescription = null,
                        tint = BrassBright,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (setup.lastRandomScenarioRoll != null) {
                        "ROLLED ${setup.lastRandomScenarioRoll}: ${setup.scenario.title.uppercase()} (RE-ROLL 1d6)"
                    } else {
                        "ROLL 1d6 RANDOM SCENARIO (1–6)"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = BrassBright
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ScenarioType.entries.forEach { sc ->
                    val isSelected = if (sc == ScenarioType.STANDARD_ATTRITION) {
                        setup.activeScenarios.isEmpty()
                    } else {
                        sc in setup.activeScenarios
                    }
                    SelectableOptionCard(
                        title = "${sc.badge}: ${sc.title}",
                        subtitle = sc.summary,
                        selected = isSelected,
                        tag = "scenario_${sc.name.lowercase()}",
                        onClick = { onSelectScenario(sc) }
                    )
                }
            }

            // 3. Sector Map Preset
            SetupSectionHeader("3. SECTOR TERRAIN (COOPERATIVE MAP)")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MapPreset.entries.forEach { preset ->
                    SelectableOptionCard(
                        title = preset.title,
                        subtitle = preset.subtitle,
                        selected = setup.preset == preset,
                        tag = "preset_${preset.name.lowercase()}",
                        onClick = { onSelectPreset(preset) }
                    )
                }
            }

            // 4. Starting Staging Alignment
            SetupSectionHeader("4. STAGING EDGE ALIGNMENT")
            val validAlignments = if (setup.mode.is2v2) {
                listOf(StagingAlignment.OPPOSITE, StagingAlignment.CROSSFIRE_2V2)
            } else {
                listOf(StagingAlignment.OPPOSITE, StagingAlignment.ANGLED, StagingAlignment.ADJACENT)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                validAlignments.forEach { align ->
                    val label = if (setup.mode.is2v2 && align == StagingAlignment.OPPOSITE) {
                        "Continuous Front (2v2)"
                    } else align.label
                    val desc = if (setup.mode.is2v2 && align == StagingAlignment.OPPOSITE) {
                        "Teammates take adjacent staging edges facing the opposing team's front"
                    } else align.description
                    SelectableOptionCard(
                        title = label,
                        subtitle = desc,
                        selected = setup.alignment == align,
                        tag = "align_${align.name.lowercase()}",
                        onClick = { onSelectAlignment(align) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SetupSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = BrassBright
    )
}

@Composable
private fun SelectableOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) BrassContainer.copy(alpha = 0.55f) else WalnutSurface,
        border = BorderStroke(if (selected) 1.6.dp else 1.dp, if (selected) BrassGold else WalnutBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (selected) BrassBright else ParchmentLight
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = ParchmentMid
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Selected",
                    tint = BrassBright,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun TerrainEditorScreen(
    setup: SetupConfig,
    onBack: () -> Unit,
    onSelectBrush: (EditorBrush) -> Unit,
    onPaintHex: (HexCoord) -> Unit,
    onDeployBattle: () -> Unit
) {
    BackHandler { onBack() }
    val camera = remember { BoardCameraState() }

    Scaffold(
        containerColor = WalnutDeep,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Surface(color = WalnutSurface, border = BorderStroke(1.dp, WalnutBorder)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("editor_back_button")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = ParchmentLight)
                        }
                        Column {
                            Text("MUTUAL TERRAIN PLACEMENT", style = MaterialTheme.typography.titleMedium, color = BrassBright)
                            Text("Tap any hex to place features before rolling edges", style = MaterialTheme.typography.labelSmall, color = ParchmentMuted)
                        }
                    }
                    Button(
                        onClick = onDeployBattle,
                        colors = ButtonDefaults.buttonColors(containerColor = BrassGold, contentColor = SepiaInk),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("editor_deploy_button")
                    ) {
                        Text("DEPLOY", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        },
        bottomBar = {
            Surface(color = WalnutSurface, border = BorderStroke(1.dp, WalnutBorder)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EditorBrush.entries.forEach { brush ->
                        val selected = setup.editorBrush == brush
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectBrush(brush) },
                            label = { Text(brush.label, style = MaterialTheme.typography.labelMedium) },
                            leadingIcon = {
                                TerrainSymbolPreview(
                                    terrain = brush.terrain ?: TerrainType.OPEN_GROUND,
                                    hasBarbedWire = brush.isWire,
                                    isStrategic = brush.terrain == TerrainType.RUINS || brush.terrain == TerrainType.BRIDGE,
                                    modifier = Modifier.size(22.dp)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = WalnutElevated,
                                labelColor = ParchmentMid,
                                selectedContainerColor = BrassContainer,
                                selectedLabelColor = BrassBright
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = WalnutBorder,
                                selectedBorderColor = BrassGold
                            ),
                            modifier = Modifier.testTag("brush_${brush.name.lowercase()}")
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            HexBoardCanvas(
                tiles = setup.customTiles,
                gameState = null,
                camera = camera,
                onHexTapped = onPaintHex,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
