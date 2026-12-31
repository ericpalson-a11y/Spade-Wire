package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.game.CampaignEngine
import com.example.game.CampaignState
import com.example.game.GameMode
import com.example.game.ScenarioType
import com.example.game.SectorId
import com.example.game.SectorOwner
import com.example.game.StagingAlignment
import com.example.ui.theme.BrassBright
import com.example.ui.theme.BrassContainer
import com.example.ui.theme.BrassGold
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
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CampaignScreen(
    campaign: CampaignState,
    onBack: () -> Unit,
    onSelectSector: (SectorId) -> Unit,
    onLaunchBattle: () -> Unit,
    onStartNewCampaign: (GameMode, ScenarioType, StagingAlignment) -> Unit
) {
    BackHandler { onBack() }

    val selectable = remember(campaign) { CampaignEngine.selectableNextSectors(campaign) }
    val selectedSector = campaign.selectedBattleSector
    val isAiPicking = campaign.mode == GameMode.SOLO_VS_AI && campaign.selectorTeamId == 1 && !campaign.isCampaignOver

    var newMode by remember(campaign.mode) { mutableStateOf(campaign.mode) }
    var newScenario by remember(campaign.scenario) { mutableStateOf(campaign.scenario) }
    var newAlignment by remember(campaign.initialAlignment) { mutableStateOf(campaign.initialAlignment) }
    var showConfigPanel by remember { mutableStateOf(false) }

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
                        IconButton(onClick = onBack, modifier = Modifier.testTag("campaign_back_button")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = ParchmentLight)
                        }
                        Column {
                            Text(
                                text = "7-SECTOR REGIONAL CAMPAIGN",
                                style = MaterialTheme.typography.titleMedium,
                                color = BrassBright
                            )
                            Text(
                                text = "Battle ${campaign.battleNumber} · ${campaign.scenario.title} · First to 4/7 Sectors",
                                style = MaterialTheme.typography.labelSmall,
                                color = ParchmentMuted
                            )
                        }
                    }
                    IconButton(
                        onClick = { showConfigPanel = !showConfigPanel },
                        modifier = Modifier.testTag("campaign_reset_toggle_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Configure new campaign", tint = BrassGold)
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
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (campaign.isCampaignOver) {
                        Button(
                            onClick = { onStartNewCampaign(newMode, newScenario, newAlignment) },
                            colors = ButtonDefaults.buttonColors(containerColor = BrassGold, contentColor = SepiaInk),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(vertical = 14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("campaign_restart_button")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("START NEW 7-SECTOR CAMPAIGN", style = MaterialTheme.typography.labelLarge)
                        }
                    } else {
                        Button(
                            onClick = onLaunchBattle,
                            enabled = selectedSector != null,
                            colors = ButtonDefaults.buttonColors(containerColor = BrassGold, contentColor = SepiaInk),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(vertical = 14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("launch_campaign_battle_button")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            val label = if (selectedSector != null) {
                                "DEPLOY TO ${selectedSector.title.uppercase()} (BATTLE ${campaign.battleNumber})"
                            } else {
                                "SELECT CONTESTED SECTOR"
                            }
                            Text(label, style = MaterialTheme.typography.labelLarge)
                        }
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
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Campaign score header
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = WalnutSurface,
                border = BorderStroke(1.2.dp, WalnutBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("ALLIED FORCES", style = MaterialTheme.typography.labelSmall, color = FactionOchre)
                            Text(
                                text = "${campaign.teamASecureCount} / ${CampaignEngine.VICTORY_SECTORS_REQUIRED} SECTORS",
                                style = MaterialTheme.typography.titleLarge,
                                color = ParchmentLight,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (campaign.isCampaignOver) {
                            Icon(
                                imageVector = Icons.Default.EmojiEvents,
                                contentDescription = "Campaign Victor",
                                tint = BrassBright,
                                modifier = Modifier.size(32.dp)
                            )
                        } else {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = BrassContainer,
                                border = BorderStroke(1.dp, BrassGold.copy(alpha = 0.7f))
                            ) {
                                Text(
                                    text = "BATTLE ${campaign.battleNumber}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = BrassBright,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("CENTRAL POWERS", style = MaterialTheme.typography.labelSmall, color = FactionHorizon)
                            Text(
                                text = "${campaign.teamBSecureCount} / ${CampaignEngine.VICTORY_SECTORS_REQUIRED} SECTORS",
                                style = MaterialTheme.typography.titleLarge,
                                color = ParchmentLight,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    HorizontalDivider(color = WalnutBorder)
                    Text(
                        text = campaign.lastDispatch,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (campaign.isCampaignOver) BrassBright else ParchmentMid
                    )
                }
            }

            // Optional New Campaign Setup drawer
            if (showConfigPanel) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = WalnutElevated,
                    border = BorderStroke(1.2.dp, BrassGold.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 560.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("CONFIGURE NEW CAMPAIGN", style = MaterialTheme.typography.titleMedium, color = BrassBright)
                        Text("Mode", style = MaterialTheme.typography.labelSmall, color = ParchmentMuted)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(GameMode.SOLO_VS_AI, GameMode.PASS_AND_PLAY_1V1).forEach { m ->
                                FilterChip(
                                    selected = newMode == m,
                                    onClick = { newMode = m },
                                    label = { Text(m.title, style = MaterialTheme.typography.labelMedium) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = WalnutSurface,
                                        labelColor = ParchmentMid,
                                        selectedContainerColor = BrassContainer,
                                        selectedLabelColor = BrassBright
                                    )
                                )
                            }
                        }
                        Text("Battle 1 Staging Alignment", style = MaterialTheme.typography.labelSmall, color = ParchmentMuted)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(StagingAlignment.OPPOSITE, StagingAlignment.ANGLED, StagingAlignment.ADJACENT).forEach { al ->
                                FilterChip(
                                    selected = newAlignment == al,
                                    onClick = { newAlignment = al },
                                    label = { Text(al.label, style = MaterialTheme.typography.labelMedium) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = WalnutSurface,
                                        labelColor = ParchmentMid,
                                        selectedContainerColor = BrassContainer,
                                        selectedLabelColor = BrassBright
                                    )
                                )
                            }
                        }
                        Text("Sector Ruleset / Scenario", style = MaterialTheme.typography.labelSmall, color = ParchmentMuted)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ScenarioType.entries.forEach { sc ->
                                FilterChip(
                                    selected = newScenario == sc,
                                    onClick = { newScenario = sc },
                                    label = { Text(sc.title, style = MaterialTheme.typography.labelMedium) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = WalnutSurface,
                                        labelColor = ParchmentMid,
                                        selectedContainerColor = BrassContainer,
                                        selectedLabelColor = BrassBright
                                    )
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showConfigPanel = false },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("CANCEL")
                            }
                            Button(
                                onClick = {
                                    onStartNewCampaign(newMode, newScenario, newAlignment)
                                    showConfigPanel = false
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = BrassGold, contentColor = SepiaInk),
                                modifier = Modifier
                                    .weight(1.2f)
                                    .testTag("confirm_new_campaign_button")
                            ) {
                                Text("RESET CAMPAIGN")
                            }
                        }
                    }
                }
            }

            // Interactive 7-Sector Regional Over-Map (Page 12 Diagram)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF231C15),
                border = BorderStroke(1.5.dp, BrassGold.copy(alpha = 0.7f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "REGIONAL OVER-MAP · TAP A HIGHLIGHTED CONTESTED SECTOR",
                        style = MaterialTheme.typography.labelSmall,
                        color = BrassGold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    SevenSectorOverMap(
                        campaign = campaign,
                        selectableSectors = if (isAiPicking) emptySet() else selectable,
                        onSectorTapped = { sec ->
                            if (!isAiPicking && sec in selectable) {
                                onSelectSector(sec)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1.06f)
                            .testTag("seven_sector_map")
                    )

                    if (selectedSector != null && !campaign.isCampaignOver) {
                        val (edgeA, edgeB) = CampaignEngine.stagingEdgesForSector(campaign, selectedSector)
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = WalnutSurface,
                            border = BorderStroke(1.dp, BrassGold.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = "NEXT BATTLE: ${selectedSector.title.uppercase()}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = BrassBright
                                )
                                Text(
                                    text = "Allied Staging Edge: ${edgeA.label} · Central Staging Edge: ${edgeB.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ParchmentMid
                                )
                            }
                        }
                    }
                }
            }

            // Section 7 Quick Rules & History
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = WalnutSurface,
                border = BorderStroke(1.dp, WalnutBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("CAMPAIGN RULES & DISPATCHES", style = MaterialTheme.typography.titleMedium, color = BrassBright)
                    Text(
                        text = "• Victor secures the contested sector and picks the next adjoining Contested sector (counterattacks allowed).\n" +
                            "• Isolation Rule: Cutting off a Contested sector so the opponent has no contiguous path of Secure/Contested sectors back to their Home sector immediately flips it to your tally.\n" +
                            "• Campaign Victory: First commander to secure 4 of 7 sectors wins.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ParchmentMid
                    )
                    if (campaign.history.isNotEmpty()) {
                        HorizontalDivider(color = WalnutBorder, modifier = Modifier.padding(vertical = 4.dp))
                        campaign.history.take(5).forEach { entry ->
                            Text(
                                text = "• $entry",
                                style = MaterialTheme.typography.labelSmall,
                                color = ParchmentLight
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SevenSectorOverMap(
    campaign: CampaignState,
    selectableSectors: Set<SectorId>,
    onSectorTapped: (SectorId) -> Unit,
    modifier: Modifier = Modifier
) {
    val labelPaint = remember {
        android.graphics.Paint().apply {
            isAntiAlias = true
            textAlign = android.graphics.Paint.Align.CENTER
            isFakeBoldText = true
        }
    }
    val subPaint = remember {
        android.graphics.Paint().apply {
            isAntiAlias = true
            textAlign = android.graphics.Paint.Align.CENTER
        }
    }

    Box(
        modifier = modifier.pointerInput(campaign, selectableSectors) {
            detectTapGestures { tap ->
                val cx = size.width / 2f
                val cy = size.height / 2f
                val minDim = minOf(size.width, size.height).toFloat()
                val hexR = minDim * 0.168f
                val spacing = hexR * sqrt(3f) * 1.06f

                val hit = SectorId.entries.minByOrNull { sec ->
                    val (ux, uy) = sec.layoutUnitOffset()
                    val sx = cx + ux * spacing
                    val sy = cy + uy * spacing
                    hypot(tap.x - sx, tap.y - sy)
                }
                if (hit != null) {
                    val (ux, uy) = hit.layoutUnitOffset()
                    val sx = cx + ux * spacing
                    val sy = cy + uy * spacing
                    if (hypot(tap.x - sx, tap.y - sy) <= hexR * 0.96f) {
                        onSectorTapped(hit)
                    }
                }
            }
        }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val minDim = minOf(size.width, size.height)
            val hexR = minDim * 0.168f
            val spacing = hexR * sqrt(3f) * 1.06f

            fun flatTopHexPath(center: Offset, radius: Float): Path = Path().apply {
                for (i in 0 until 6) {
                    val angle = (60.0 * i) * PI / 180.0
                    val x = center.x + radius * cos(angle).toFloat()
                    val y = center.y + radius * sin(angle).toFloat()
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
                close()
            }

            SectorId.entries.forEach { sec ->
                val (ux, uy) = sec.layoutUnitOffset()
                val center = Offset(cx + ux * spacing, cy + uy * spacing)
                val owner = campaign.sectors[sec] ?: SectorOwner.CONTESTED
                val isSelected = campaign.selectedBattleSector == sec
                val isSelectable = sec in selectableSectors
                val isHomeA = campaign.homeSectorByTeam[0] == sec
                val isHomeB = campaign.homeSectorByTeam[1] == sec

                val fillColor = when (owner) {
                    SectorOwner.TEAM_A -> FactionOchre.copy(alpha = 0.78f)
                    SectorOwner.TEAM_B -> FactionHorizon.copy(alpha = 0.78f)
                    SectorOwner.CONTESTED -> if (isSelected) Color(0xFF4A3D2B) else Color(0xFF3A3126)
                }
                val path = flatTopHexPath(center, hexR)
                drawPath(path, color = fillColor)
                drawPath(
                    flatTopHexPath(center, hexR * 0.87f),
                    color = Color.White.copy(alpha = 0.12f),
                    style = Stroke(width = 1.5f)
                )

                val borderColor = when {
                    isSelected -> BrassBright
                    isSelectable -> BrassGold.copy(alpha = 0.85f)
                    owner == SectorOwner.TEAM_A -> FactionOchre
                    owner == SectorOwner.TEAM_B -> FactionHorizon
                    else -> WalnutBorder
                }
                val borderWidth = when {
                    isSelected -> 5.5f
                    isSelectable -> 3.2f
                    else -> 2.2f
                }
                drawPath(path, color = borderColor, style = Stroke(width = borderWidth))

                val titleText = when {
                    sec == SectorId.CENTER -> "CENTER"
                    else -> sec.shortCode
                }
                val statusText = when {
                    isSelected && !campaign.isCampaignOver -> "BATTLE ${campaign.battleNumber}"
                    owner == SectorOwner.TEAM_A && isHomeA -> "ALLIED HOME"
                    owner == SectorOwner.TEAM_B && isHomeB -> "CENTRAL HOME"
                    owner == SectorOwner.TEAM_A -> "ALLIED SECURE"
                    owner == SectorOwner.TEAM_B -> "CENTRAL SECURE"
                    isSelectable -> "TAP TO ATTACK"
                    else -> "CONTESTED"
                }

                labelPaint.textSize = hexR * 0.30f
                labelPaint.color = if (owner == SectorOwner.CONTESTED) 0xFFF3E9D2.toInt() else 0xFF1A140F.toInt()
                subPaint.textSize = hexR * 0.19f
                subPaint.color = when {
                    isSelected -> 0xFFF0D58B.toInt()
                    owner == SectorOwner.CONTESTED -> 0xFFBFB097.toInt()
                    else -> 0xFF231A12.toInt()
                }

                drawContext.canvas.nativeCanvas.drawText(
                    titleText,
                    center.x,
                    center.y - hexR * 0.04f,
                    labelPaint
                )
                drawContext.canvas.nativeCanvas.drawText(
                    statusText,
                    center.x,
                    center.y + hexR * 0.24f,
                    subPaint
                )
            }
        }
    }
}
