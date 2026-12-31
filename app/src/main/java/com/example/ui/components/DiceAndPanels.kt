package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.game.CombatLogEntry
import com.example.game.DiceRollReport
import com.example.game.GameState
import com.example.game.HexMath
import com.example.game.RulesEngine
import com.example.game.TerrainType
import com.example.ui.theme.BrassBright
import com.example.ui.theme.BrassContainer
import com.example.ui.theme.BrassGold
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.FlareAmber
import com.example.ui.theme.OliveDrab
import com.example.ui.theme.ParchmentLight
import com.example.ui.theme.ParchmentMid
import com.example.ui.theme.ParchmentMuted
import com.example.ui.theme.SepiaInk
import com.example.ui.theme.WalnutBorder
import com.example.ui.theme.WalnutDeep
import com.example.ui.theme.WalnutElevated
import com.example.ui.theme.WalnutSurface

@Composable
fun DieFaceIcon(
    value: Int,
    bodyColor: Color,
    pipColor: Color,
    borderColor: Color = ParchmentLight.copy(alpha = 0.5f),
    size: Dp = 28.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val s = this.size.minDimension
        val r = CornerRadius(s * 0.2f, s * 0.2f)
        drawRoundRect(color = bodyColor, size = Size(s, s), cornerRadius = r)
        drawRoundRect(color = borderColor, size = Size(s, s), cornerRadius = r, style = Stroke(width = 1.6f))
        val c = Offset(s / 2f, s / 2f)
        val step = s * 0.25f
        val pr = s * 0.095f
        val pts = when (value.coerceIn(1, 6)) {
            1 -> listOf(0f to 0f)
            2 -> listOf(-step to -step, step to step)
            3 -> listOf(-step to -step, 0f to 0f, step to step)
            4 -> listOf(-step to -step, step to -step, -step to step, step to step)
            5 -> listOf(-step to -step, step to -step, 0f to 0f, -step to step, step to step)
            else -> listOf(-step to -step, step to -step, -step to 0f, step to 0f, -step to step, step to step)
        }
        pts.forEach { (dx, dy) ->
            drawCircle(pipColor, pr, Offset(c.x + dx, c.y + dy))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiceRollBanner(
    report: DiceRollReport,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("dice_roll_banner"),
        shape = RoundedCornerShape(12.dp),
        color = WalnutElevated.copy(alpha = 0.96f),
        border = BorderStroke(1.2.dp, BrassGold.copy(alpha = 0.8f)),
        tonalElevation = 6.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = report.title.uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                    color = BrassBright
                )
                Spacer(modifier = Modifier.height(4.dp))
                when (report) {
                    is DiceRollReport.WindageDriftRoll -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DieFaceIcon(report.whiteDie, ParchmentLight, SepiaInk, BrassGold, size = 26.dp)
                            Text(
                                text = HexMath.directionNameForPip(report.whiteDie),
                                style = MaterialTheme.typography.labelMedium,
                                color = ParchmentLight
                            )
                            DieFaceIcon(report.redDie1, CrimsonAlert, ParchmentLight, size = 26.dp)
                            DieFaceIcon(report.redDie2, CrimsonAlert, ParchmentLight, size = 26.dp)
                            Text(
                                text = "Drift ${report.finalDrift}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (report.finalDrift == 0) BrassBright else ParchmentMid
                            )
                        }
                    }

                    is DiceRollReport.SmallArmsRoll -> {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            report.dice.forEach { d ->
                                val isHit = d >= report.targetNumber
                                DieFaceIcon(
                                    value = d,
                                    bodyColor = if (isHit) BrassGold else WalnutSurface,
                                    pipColor = if (isHit) SepiaInk else ParchmentMuted,
                                    borderColor = if (isHit) BrassBright else WalnutBorder,
                                    size = 24.dp
                                )
                            }
                        }
                    }

                    is DiceRollReport.SniperRoll -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            DieFaceIcon(report.die1, if (report.hit) BrassGold else WalnutSurface, if (report.hit) SepiaInk else ParchmentLight, size = 26.dp)
                            Text("+", style = MaterialTheme.typography.labelLarge, color = ParchmentLight)
                            DieFaceIcon(report.die2, if (report.hit) BrassGold else WalnutSurface, if (report.hit) SepiaInk else ParchmentLight, size = 26.dp)
                            Text(
                                text = "= ${report.die1 + report.die2} (Need ${report.targetNumber}+)",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (report.hit) BrassBright else ParchmentMuted
                            )
                        }
                    }

                    is DiceRollReport.InitiativeRoll -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            report.rolls.forEach { (label, roll) ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(label, style = MaterialTheme.typography.labelMedium, color = ParchmentMuted)
                                    DieFaceIcon(roll, ParchmentLight, SepiaInk, BrassGold, size = 24.dp)
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = report.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = ParchmentMid
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("dismiss_dice_banner")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Dismiss dice report",
                    tint = ParchmentMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun CombatLogDialog(
    entries: List<CombatLogEntry>,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 520.dp),
            shape = RoundedCornerShape(16.dp),
            color = WalnutSurface,
            border = BorderStroke(1.5.dp, BrassGold.copy(alpha = 0.7f))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "WAR OFFICE DISPATCH LOG",
                        style = MaterialTheme.typography.titleLarge,
                        color = BrassBright
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_log_button")) {
                        Icon(Icons.Default.Close, contentDescription = "Close log", tint = ParchmentLight)
                    }
                }
                HorizontalDivider(color = WalnutBorder)
                Spacer(modifier = Modifier.height(8.dp))
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    items(entries, key = { it.id }) { entry ->
                        Surface(
                            color = if (entry.isAlert) BrassContainer.copy(alpha = 0.5f) else WalnutElevated,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, if (entry.isAlert) BrassGold.copy(alpha = 0.4f) else WalnutBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = entry.timestamp,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BrassBright
                                )
                                Text(
                                    text = entry.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ParchmentLight,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FieldManualDialog(onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 640.dp),
            shape = RoundedCornerShape(16.dp),
            color = WalnutSurface,
            border = BorderStroke(1.5.dp, BrassGold)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.MenuBook, contentDescription = null, tint = BrassGold)
                        Text(
                            text = "SPADE & WIRE · FIELD MANUAL",
                            style = MaterialTheme.typography.titleLarge,
                            color = BrassBright
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_manual_button")) {
                        Icon(Icons.Default.Close, contentDescription = "Close manual", tint = ParchmentLight)
                    }
                }
                HorizontalDivider(color = WalnutBorder)
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ManualSection(
                        title = "TURN STRUCTURE (3 DAYS · 18 CYCLES)",
                        body = "Each 24-hour Day has 3 Daylight cycles (08:00, 12:00, 16:00) and 3 Darkness cycles (20:00, 00:00, 04:00). Roll a die at the start of each Day for initiative.\n" +
                            "1. Occupation: On Cycle 1, receive 3 initial excavations (2 per player in 2v2). On Cycle 2+, excavation allowance equals Total Fielded Squad Strength ÷ 10 (rounded down, minimum 1 if ≥1 squad fielded). Newly excavated trenches must trace an unbroken chain of unoccupied or friendly-occupied trenches back to your staging edge, cannot be dug under or adjacent to an enemy squad OR enemy trench, and obey Trench Geometry (No Carpeting): no trench hex may touch more than 3 other trench hexes. Spend 1 excavation to Fill In an unwanted friendly trench. Spend 12 MP (6 in 2v2) to deploy & move; Sniper enters free.\n" +
                            "2. Construction: Adjacent squads (4 strength-points of labor: Str 4–6 finish in 1 Cycle; Str 2–3 in 2 Cycles; Str 1 too weak) build Barbed Wire or Machine Gun Nests (placed in an excavated hex adjacent to a trench; dead-end spur — no pass-through movement or trench chaining, stops trench blasts), disarm Mines, or blow Bridges.\n" +
                            "3. Action: Resolve strictly in order: Flares → Artillery (sequential) → Small Arms, MG Nests & Snipers (simultaneous — both sides roll using starting strength for the sub-phase, then apply all casualties together). Once 3 Artillery Markers are hoarded, all 3 must be fired together as a Creeping Barrage.\n" +
                            "4. Redeployment: 6 MP (3 in 2v2) to shift forces, rotate into MG Nests, or merge depleted adjacent squads of your own color (max Strength 6; excess is lost).\n" +
                            "Victory & Tie-Breaker: 1 VP per remaining squad strength on the board (Snipers excluded) + 3 VP per central Ruin or Bridge occupied at Day 3 end (or Armistice after Day 1). On a tie, both sides roll 1d6 (Orders from High Command): the loser is ordered over the top and forfeits the sector."
                    )
                    ManualSection(
                        title = "CONTROLS · INFO TOUCH VS ACTIVATION",
                        body = "• Info Touch (Cyan Ring): Choose the Inspect chip or long-press any hex in any mode to inspect terrain cover, trench ownership, flooding, gas pooling, HQ status, and preview a unit's Effective Combat Range without issuing an order.\n" +
                            "• Activation Touch & Confirm (Gold Ring): Choose a phase action chip (Dig, Fill Trench, Deploy, Move, Fire Arms, etc.), select your unit and target hex to stage a preview, then press CONFIRM to execute or CANCEL to back out safely."
                    )
                    ManualSection(
                        title = "PREVAILING WIND, ARTILLERY & SIMULTANEOUS FIRE",
                        body = "• Prevailing Wind & Flares: Roll 1 White die at 08:00 Dawn (with Gas Warfare) and at 20:00 Evening for Prevailing Wind. Players receive 2 Flares at 20:00 Evening (unused expire at Dawn). Flares illuminate a 13-hex star (center + 2 hexes along 6 straight axes) and drift 1 hex per phase in the Prevailing Wind direction.\n" +
                            "• Artillery, Forward Observers & Off-Board Splash: +1 marker/Cycle (hoard up to 3 for mandatory 3-shell Creeping Barrage). Occupied daylight Ruins provide a Forward Observer: when all target hexes are within 6 hexes, roll the Windage die BEFORE placing target tokens so you can aim with known wind direction, and reduce Drift by 1 (min 0). Direct hit = 6 dmg and collapses Trenches. Adjacent hits roll 1d6 per adjacent trench (5–6 collapses it). Off-board impacts still splash on-board hexes 1 hex away (2 dmg + trench collapse check) and 2 hexes away (1 dmg); 3+ off-board has no effect and places no Shell Hole. Trench Line-of-Sight blast deals 6 - distance down straight trench legs (bends and dead-end MG Nests completely block the blast).\n" +
                            "• Simultaneous Small Arms, MG Nests & Snipers: Both sides roll using their starting strength for the sub-phase, and all casualties apply together when Action Phase ends. Small Arms (Range 1–6) roll 1d6/Strength (2d6/Strength in MG Nest) needing Range + Cover + Night(+1). Snipers (Range 1–12) stay hidden until moving in open ground by day or firing, rolling 2d6 summed for 1 dmg."
                    )
                    ManualSection(
                        title = "SCENARIO VARIANTS (1–6) & 7-SECTOR CAMPAIGN",
                        body = "Combine multiple Scenario Variants at setup or roll 1d6 to pick one randomly:\n" +
                            "• Variant 1 — The Downed Airman: Hold center Wreckage for 1 full Occupation Phase (+6 VP), then escort the squad into a continuous friendly trench line (+4 VP).\n" +
                            "• Variant 2 — Retrieving the Wounded: At Day 3 Dawn, place opponent's Wounded Soldier in No Man's Land; escorting back incurs +1 MP/hex and awards +6 VP.\n" +
                            "• Variant 3 — Endless Rain: Day 2 Dawn floods Trenches & Shell Holes to Shallow Water (+1 MP to enter/move along, cover retained). Day 3 Dawn converts Shell Holes to impassable Deep Water (occupants step out or are eliminated); new Day 3 Shell Holes flood Shallow then turn Deep at 20:00 Evening.\n" +
                            "• Variant 4 — The Spanish Flu (1918): First hex any squad moves per phase costs +1 MP. At 00:00 Midnight (Cycles 5, 11, 17), every infantry squad (deployed or staged) loses 1 Strength; each Sniper rolls 1d6 (eliminated on 1).\n" +
                            "• Variant 5 — Sector HQ: By 16:00 Dusk of Day 1 (Cycle 3), build a free Sector HQ adjacent to a friendly trench at least 2 hexes in from your staging edge. Immune to small arms; captured by enemy trench assault or destroyed by direct artillery hit for +6 VP and 8 hours (2 Cycles) of Confusion (affected squads cannot Move or Construct; self-defense Fire & Artillery unaffected).\n" +
                            "• Variant 6 — Gas Warfare: Once per 24-hour Day, declare 1 Artillery Marker as a Gas Shell (cannot be hoarded into/fired in a 3-shell Creeping Barrage). Normal windage/drift (no cratering or trench collapse); places a 7-hex Gas Cloud drifting 1 hex/Cycle in Prevailing Wind and dissipating after 2 Cycles. Gas pools in depressed terrain (Trenches, Shell Holes, MG Nests), immobilizing occupants (no Move or Construct) and imposing +1 to hit when firing.\n" +
                            "• 7-Sector Campaign: Opens in Center Sector with adjoining Secure home sectors. Victor secures the sector and picks the next adjoining Contested sector. Cutting off a Contested sector from the opponent's home sector immediately flips it via the Isolation Rule. First to 4 of 7 sectors wins."
                    )
                    Text(
                        text = "TERRAIN & COVER REFERENCE",
                        style = MaterialTheme.typography.titleMedium,
                        color = BrassBright
                    )
                    TerrainType.entries.forEach { t ->
                        Surface(
                            color = WalnutElevated,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, WalnutBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                TerrainSymbolPreview(
                                    terrain = t,
                                    isStrategic = t == TerrainType.RUINS || t == TerrainType.BRIDGE,
                                    modifier = Modifier.size(44.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(t.displayName, style = MaterialTheme.typography.labelLarge, color = ParchmentLight)
                                        Text(
                                            text = if (t.isImpassable) "IMPASSABLE" else "Cover +${t.coverModifier} · ${t.baseMoveCost} MP",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (t.isImpassable) CrimsonAlert else BrassGold
                                        )
                                    }
                                    Text(t.summary, style = MaterialTheme.typography.bodySmall, color = ParchmentMuted)
                                }
                            }
                        }
                    }
                    Surface(
                        color = WalnutElevated,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, WalnutBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TerrainSymbolPreview(
                                terrain = TerrainType.OPEN_GROUND,
                                hasBarbedWire = true,
                                modifier = Modifier.size(44.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Barbed Wire (Token)", style = MaterialTheme.typography.labelLarge, color = ParchmentLight)
                                    Text(
                                        text = "Cover +0 · +2 MP",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = BrassGold
                                    )
                                }
                                Text(
                                    text = "Obstacle impeding friend and foe (+2 MP to enter or cross). Placed or cleared in Construction.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ParchmentMuted
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ManualSection(title: String, body: String) {
    Surface(
        color = WalnutElevated,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, WalnutBorder)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = BrassBright)
            Spacer(modifier = Modifier.height(4.dp))
            Text(body, style = MaterialTheme.typography.bodySmall, color = ParchmentMid)
        }
    }
}

@Composable
fun VictorySummaryDialog(
    state: GameState,
    isCampaignBattle: Boolean = false,
    onReturnToCampaign: () -> Unit = {},
    onNewOperation: () -> Unit,
    onReturnTitle: () -> Unit
) {
    val scores = RulesEngine.calculateScores(state)
    Dialog(onDismissRequest = {}) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = WalnutSurface,
            border = BorderStroke(2.dp, BrassGold)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.EmojiEvents,
                    contentDescription = null,
                    tint = BrassBright,
                    modifier = Modifier.size(44.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
                val headlineText = when {
                    state.gameOverReason.contains("Mutual Annihilation", ignoreCase = true) -> "MUTUAL ANNIHILATION"
                    state.gameOverReason.contains("eliminated", ignoreCase = true) -> "DECISIVE VICTORY"
                    else -> "BATTLE CONCLUDED"
                }
                Text(
                    text = headlineText,
                    style = MaterialTheme.typography.headlineMedium,
                    color = BrassBright
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = state.gameOverReason,
                    style = MaterialTheme.typography.bodyMedium,
                    color = ParchmentLight
                )
                Spacer(modifier = Modifier.height(14.dp))

                scores.forEach { score ->
                    val teamColor = state.players.firstOrNull { it.teamId == score.teamId }?.color ?: BrassGold
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        shape = RoundedCornerShape(10.dp),
                        color = WalnutElevated,
                        border = BorderStroke(1.2.dp, teamColor.copy(alpha = 0.8f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(score.teamName, style = MaterialTheme.typography.titleMedium, color = teamColor)
                                Text(
                                    text = "${score.totalVp} VP",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = BrassBright,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Squad Strength: ${score.remainingStrengthVp}  ·  Strategic Ground: +${score.strategicGroundVp}  ·  Scenario: +${score.scenarioBonusVp}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ParchmentMuted
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                if (isCampaignBattle) {
                    Button(
                        onClick = onReturnToCampaign,
                        colors = ButtonDefaults.buttonColors(containerColor = BrassGold, contentColor = SepiaInk),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("victory_campaign_report_button")
                    ) {
                        Text("REPORT TO 7-SECTOR CAMPAIGN MAP")
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onReturnTitle,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("victory_title_button")
                    ) {
                        Text("HEADQUARTERS")
                    }
                    Button(
                        onClick = onNewOperation,
                        colors = ButtonDefaults.buttonColors(containerColor = if (isCampaignBattle) WalnutElevated else BrassGold, contentColor = if (isCampaignBattle) BrassBright else SepiaInk),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("victory_new_game_button")
                    ) {
                        Text("NEW BATTLE")
                    }
                }
            }
        }
    }
}

@Composable
fun ArmisticeConfirmDialog(
    state: GameState,
    onDismiss: () -> Unit,
    onToggleTruce: () -> Unit,
    onSignArmistice: () -> Unit
) {
    val canArmistice = state.cycleIndex >= 6
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = WalnutSurface,
        titleContentColor = BrassBright,
        textContentColor = ParchmentLight,
        title = { Text("TRUCE & ARMISTICE") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "A Truce cycles through phases without combat until lifted. An Armistice ends the battle immediately and tallies Victory Points (available after Day 1 completes).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ParchmentMid
                )
                if (!canArmistice) {
                    Text(
                        text = "Armistice unlocks at Day 2 · 08:00 Dawn (currently Day ${state.day} ${state.currentCycleSlot.timeLabel}).",
                        style = MaterialTheme.typography.labelMedium,
                        color = FlareAmber
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onSignArmistice,
                enabled = canArmistice,
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert, contentColor = ParchmentLight),
                modifier = Modifier.testTag("confirm_armistice_button")
            ) {
                Text("SIGN ARMISTICE")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = {
                        onToggleTruce()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("toggle_truce_button")
                ) {
                    Text(if (state.truceActive) "END TRUCE" else "TRUCE")
                }
                OutlinedButton(onClick = onDismiss) {
                    Text("CANCEL")
                }
            }
        }
    )
}

@Composable
fun QuitBattleConfirmDialog(
    isPlaytestMode: Boolean,
    onSaveFirst: () -> Unit,
    onConfirmQuit: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = WalnutSurface,
        titleContentColor = BrassBright,
        textContentColor = ParchmentLight,
        title = { Text("QUIT OPERATION?") },
        text = {
            Text(
                text = if (isPlaytestMode) {
                    "Leaving now will end this active battle. You can save locally first or return to Headquarters."
                } else {
                    "Leaving now will end this active battle. Any unsaved turns will be lost unless you save to War Office Archives first."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = ParchmentMid
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmQuit,
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert, contentColor = ParchmentLight),
                modifier = Modifier.testTag("confirm_quit_battle_button")
            ) {
                Text("QUIT")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = onSaveFirst,
                    border = BorderStroke(1.dp, BrassGold),
                    modifier = Modifier.testTag("quit_dialog_save_button")
                ) {
                    Text("SAVE", color = BrassBright)
                }
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("quit_dialog_cancel_button")
                ) {
                    Text("CANCEL")
                }
            }
        }
    )
}

@Composable
fun PassDeviceOverlay(
    playerName: String,
    playerColor: Color,
    phaseLabel: String,
    onReady: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(WalnutDeep.copy(alpha = 0.96f))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = WalnutSurface,
            border = BorderStroke(2.dp, playerColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("PASS COMMAND DEVICE", style = MaterialTheme.typography.labelLarge, color = ParchmentMuted)
                Text(playerName.uppercase(), style = MaterialTheme.typography.headlineLarge, color = playerColor)
                Text(phaseLabel, style = MaterialTheme.typography.bodyMedium, color = ParchmentMid)
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onReady,
                    colors = ButtonDefaults.buttonColors(containerColor = BrassGold, contentColor = SepiaInk),
                    modifier = Modifier.testTag("pass_device_ready_button")
                ) {
                    Text("ASSUME COMMAND")
                }
            }
        }
    }
}
