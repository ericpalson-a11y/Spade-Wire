package com.example.game

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 7-Sector Regional Over-Map from Spade & Wire Official Rulebook Section 7 (Pages 11–12).
 * One Center Sector surrounded by 6 outer sectors matching the 6 perimeter BoardEdges.
 */
enum class SectorId(
    val title: String,
    val shortCode: String,
    val ringIndex: Int? // null for CENTER, 0..5 clockwise starting at NORTH
) {
    CENTER("Center Sector", "CTR", null),
    NORTH("North Sector", "N", 0),
    NORTH_EAST("North-East Sector", "NE", 1),
    SOUTH_EAST("South-East Sector", "SE", 2),
    SOUTH("South Sector", "S", 3),
    SOUTH_WEST("South-West Sector", "SW", 4),
    NORTH_WEST("North-West Sector", "NW", 5);

    fun toBoardEdge(): BoardEdge? = when (this) {
        CENTER -> null
        NORTH -> BoardEdge.NORTH
        NORTH_EAST -> BoardEdge.NORTH_EAST
        SOUTH_EAST -> BoardEdge.SOUTH_EAST
        SOUTH -> BoardEdge.SOUTH
        SOUTH_WEST -> BoardEdge.SOUTH_WEST
        NORTH_WEST -> BoardEdge.NORTH_WEST
    }

    /** Normalized layout offset (in units of hex-center spacing) matching Page 12 diagram. */
    fun layoutUnitOffset(): Pair<Float, Float> {
        val idx = ringIndex ?: return 0f to 0f
        // Flat-top ring: NORTH is straight up (-90°), proceeding clockwise every 60°.
        val angleRad = (-90.0 + idx * 60.0) * PI / 180.0
        return cos(angleRad).toFloat() to sin(angleRad).toFloat()
    }

    companion object {
        fun fromBoardEdge(edge: BoardEdge): SectorId = when (edge) {
            BoardEdge.NORTH -> NORTH
            BoardEdge.NORTH_EAST -> NORTH_EAST
            BoardEdge.SOUTH_EAST -> SOUTH_EAST
            BoardEdge.SOUTH -> SOUTH
            BoardEdge.SOUTH_WEST -> SOUTH_WEST
            BoardEdge.NORTH_WEST -> NORTH_WEST
        }

        val OUTER_SECTORS: List<SectorId> = listOf(
            NORTH, NORTH_EAST, SOUTH_EAST, SOUTH, SOUTH_WEST, NORTH_WEST
        )
    }
}

enum class SectorOwner {
    CONTESTED,
    TEAM_A,
    TEAM_B;

    companion object {
        fun forTeam(teamId: Int): SectorOwner = if (teamId == 0) TEAM_A else TEAM_B
    }
}

data class CampaignState(
    val mode: GameMode = GameMode.SOLO_VS_AI,
    val scenario: ScenarioType = ScenarioType.STANDARD_ATTRITION,
    val initialAlignment: StagingAlignment = StagingAlignment.OPPOSITE,
    val sectors: Map<SectorId, SectorOwner>,
    val homeSectorByTeam: Map<Int, SectorId>,
    val selectedBattleSector: SectorId? = SectorId.CENTER,
    val selectorTeamId: Int = 0,
    val battleNumber: Int = 1,
    val winnerTeamId: Int? = null,
    val lastDispatch: String = "Battle 1 opens in the Center Sector. First commander to secure 4 of 7 sectors wins the campaign.",
    val history: List<String> = emptyList()
) {
    val teamASecureCount: Int get() = sectors.values.count { it == SectorOwner.TEAM_A }
    val teamBSecureCount: Int get() = sectors.values.count { it == SectorOwner.TEAM_B }
    val isCampaignOver: Boolean get() = winnerTeamId != null
}

object CampaignEngine {

    const val VICTORY_SECTORS_REQUIRED = 4

    /** Exact adjacency list of the 7-sector hexagonal cluster. */
    fun neighborsOf(sector: SectorId): List<SectorId> {
        val idx = sector.ringIndex ?: return SectorId.OUTER_SECTORS
        val cw = SectorId.OUTER_SECTORS[(idx + 1) % 6]
        val ccw = SectorId.OUTER_SECTORS[(idx + 5) % 6]
        return listOf(SectorId.CENTER, cw, ccw)
    }

    /**
     * Returns the perimeter BoardEdge of [from] that borders [to], or null if not adjacent.
     */
    fun edgeFacing(from: SectorId, to: SectorId): BoardEdge? {
        if (from == to) return null
        if (from == SectorId.CENTER) return to.toBoardEdge()
        if (to == SectorId.CENTER) return from.toBoardEdge()?.opposite()
        val fromIdx = from.ringIndex ?: return null
        val toIdx = to.ringIndex ?: return null
        return when {
            (fromIdx + 1) % 6 == toIdx -> BoardEdge.entries[(fromIdx + 2) % 6]
            (fromIdx + 5) % 6 == toIdx -> BoardEdge.entries[(fromIdx + 4) % 6]
            else -> null
        }
    }

    fun createCampaign(
        mode: GameMode = GameMode.SOLO_VS_AI,
        scenario: ScenarioType = ScenarioType.STANDARD_ATTRITION,
        alignment: StagingAlignment = StagingAlignment.OPPOSITE
    ): CampaignState {
        val safeMode = if (mode.is2v2) GameMode.SOLO_VS_AI else mode
        val safeAlignment = if (alignment == StagingAlignment.CROSSFIRE_2V2) StagingAlignment.OPPOSITE else alignment

        val teamAEdge = BoardEdge.SOUTH
        val teamBEdge = when (safeAlignment) {
            StagingAlignment.OPPOSITE -> BoardEdge.NORTH
            StagingAlignment.ANGLED -> BoardEdge.NORTH_EAST
            StagingAlignment.ADJACENT -> BoardEdge.SOUTH_EAST
            StagingAlignment.CROSSFIRE_2V2 -> BoardEdge.NORTH
        }

        val teamAHome = SectorId.fromBoardEdge(teamAEdge)
        val teamBHome = SectorId.fromBoardEdge(teamBEdge)

        val initialSectors = SectorId.entries.associateWith { sector ->
            when (sector) {
                teamAHome -> SectorOwner.TEAM_A
                teamBHome -> SectorOwner.TEAM_B
                else -> SectorOwner.CONTESTED
            }
        }

        return CampaignState(
            mode = safeMode,
            scenario = scenario,
            initialAlignment = safeAlignment,
            sectors = initialSectors,
            homeSectorByTeam = mapOf(0 to teamAHome, 1 to teamBHome),
            selectedBattleSector = SectorId.CENTER,
            selectorTeamId = 0,
            battleNumber = 1,
            winnerTeamId = null,
            lastDispatch = "Battle 1 opens in the Center Sector (${teamAHome.shortCode} Allied Secure · ${teamBHome.shortCode} Central Secure). Secure 4 of 7 sectors to win.",
            history = listOf("Campaign initiated: ${safeAlignment.label} start · ${scenario.title}.")
        )
    }

    /**
     * Contested sectors adjoining at least one Secure sector belonging to [teamId].
     */
    fun selectableNextSectors(campaign: CampaignState, teamId: Int = campaign.selectorTeamId): Set<SectorId> {
        if (campaign.isCampaignOver) return emptySet()
        if (campaign.battleNumber == 1 && campaign.sectors[SectorId.CENTER] == SectorOwner.CONTESTED) {
            return setOf(SectorId.CENTER)
        }
        val owner = SectorOwner.forTeam(teamId)
        val ownedSectors = campaign.sectors.filterValues { it == owner }.keys
        val adjacentContested = ownedSectors
            .flatMap { neighborsOf(it) }
            .filter { campaign.sectors[it] == SectorOwner.CONTESTED }
            .toSet()
        if (adjacentContested.isNotEmpty()) return adjacentContested
        return campaign.sectors.filterValues { it == SectorOwner.CONTESTED }.keys
    }

    fun selectNextSector(campaign: CampaignState, sector: SectorId): CampaignState {
        if (campaign.isCampaignOver) return campaign
        if (sector !in selectableNextSectors(campaign)) return campaign
        return campaign.copy(
            selectedBattleSector = sector,
            lastDispatch = "${teamTitle(campaign.selectorTeamId)} selected ${sector.title} for Battle ${campaign.battleNumber}."
        )
    }

    /**
     * Rulebook Section 7:
     * - Battle 1: uses initial staging alignment edges (facing each team's starting Secure sector).
     * - Battle 2+: each player stages along the perimeter edge bordering their own Secure sector(s).
     *   If a defender does not border any of their Secure sectors, they stage on the edge opposite the attacker.
     */
    fun stagingEdgesForSector(
        campaign: CampaignState,
        sector: SectorId,
        attackerTeamId: Int = campaign.selectorTeamId
    ): Pair<BoardEdge, BoardEdge> {
        if (campaign.battleNumber == 1 && sector == SectorId.CENTER) {
            val edgeA = campaign.homeSectorByTeam[0]?.toBoardEdge() ?: BoardEdge.SOUTH
            val edgeB = campaign.homeSectorByTeam[1]?.toBoardEdge() ?: BoardEdge.NORTH
            return edgeA to edgeB
        }

        val edgesForA = neighborsOf(sector)
            .filter { campaign.sectors[it] == SectorOwner.TEAM_A }
            .mapNotNull { edgeFacing(sector, it) }
        val edgesForB = neighborsOf(sector)
            .filter { campaign.sectors[it] == SectorOwner.TEAM_B }
            .mapNotNull { edgeFacing(sector, it) }

        val attackerEdges = if (attackerTeamId == 0) edgesForA else edgesForB
        val defenderEdges = if (attackerTeamId == 0) edgesForB else edgesForA

        val chosenAttackerEdge = attackerEdges.firstOrNull()
            ?: if (attackerTeamId == 0) BoardEdge.SOUTH else BoardEdge.NORTH
        val chosenDefenderEdge = defenderEdges.firstOrNull { it != chosenAttackerEdge }
            ?: chosenAttackerEdge.opposite()

        return if (attackerTeamId == 0) {
            chosenAttackerEdge to chosenDefenderEdge
        } else {
            chosenDefenderEdge to chosenAttackerEdge
        }
    }

    /**
     * Records a completed sector battle, applies the Isolation Rule (Page 11–12), checks for
     * Campaign Victory (4 of 7 sectors), and prepares the next sector selection.
     */
    fun recordBattleResult(
        campaign: CampaignState,
        winnerTeamId: Int
    ): CampaignState {
        if (campaign.isCampaignOver) return campaign
        val battledSector = campaign.selectedBattleSector ?: return campaign
        val winnerOwner = SectorOwner.forTeam(winnerTeamId)

        val updatedSectors = campaign.sectors.toMutableMap()
        updatedSectors[battledSector] = winnerOwner

        // Rulebook Isolation Rule:
        // If a player's Secure sectors completely cut off a Contested sector so the opponent
        // has no contiguous path of Secure or Contested sectors back to their home sector,
        // that isolated sector immediately flips to the cutting-off player's tally.
        val isolatedFlips = mutableListOf<Pair<SectorId, SectorOwner>>()
        var changed = true
        while (changed) {
            changed = false
            for (cuttingTeam in listOf(0, 1)) {
                val opponentTeam = 1 - cuttingTeam
                val cuttingOwner = SectorOwner.forTeam(cuttingTeam)
                val opponentHome = campaign.homeSectorByTeam[opponentTeam] ?: continue

                val reachableByOpponent = computeReachableWithoutEnemy(
                    sectors = updatedSectors,
                    start = opponentHome,
                    blockedOwner = cuttingOwner
                )
                val cutOff = updatedSectors.entries
                    .filter { (sec, owner) -> owner == SectorOwner.CONTESTED && sec !in reachableByOpponent }
                    .map { it.key }
                if (cutOff.isNotEmpty()) {
                    cutOff.forEach { sec ->
                        updatedSectors[sec] = cuttingOwner
                        isolatedFlips += sec to cuttingOwner
                    }
                    changed = true
                }
            }
        }

        val countA = updatedSectors.values.count { it == SectorOwner.TEAM_A }
        val countB = updatedSectors.values.count { it == SectorOwner.TEAM_B }
        val campaignWinner = when {
            countA >= VICTORY_SECTORS_REQUIRED -> 0
            countB >= VICTORY_SECTORS_REQUIRED -> 1
            else -> null
        }

        val winnerName = teamTitle(winnerTeamId)
        val isolationNote = if (isolatedFlips.isNotEmpty()) {
            val names = isolatedFlips.joinToString(", ") { (sec, own) ->
                "${sec.title} -> ${if (own == SectorOwner.TEAM_A) "Allied" else "Central"}"
            }
            " Isolation Rule triggered: $names!"
        } else ""

        val nextBattleNum = campaign.battleNumber + 1
        var nextState = campaign.copy(
            sectors = updatedSectors,
            selectorTeamId = winnerTeamId,
            battleNumber = nextBattleNum,
            winnerTeamId = campaignWinner,
            selectedBattleSector = null,
            history = listOf(
                "Battle ${campaign.battleNumber} (${battledSector.title}): $winnerName secured sector.$isolationNote"
            ) + campaign.history
        )

        val dispatch = if (campaignWinner != null) {
            "${teamTitle(campaignWinner)} secured ${if (campaignWinner == 0) countA else countB} of 7 sectors — CAMPAIGN VICTORY!$isolationNote"
        } else {
            val choices = selectableNextSectors(nextState, winnerTeamId)
            val autoSelected = if (nextState.mode == GameMode.SOLO_VS_AI && winnerTeamId == 1) {
                chooseAiNextSector(nextState, choices)
            } else {
                choices.firstOrNull()
            }
            nextState = nextState.copy(selectedBattleSector = autoSelected)
            if (nextState.mode == GameMode.SOLO_VS_AI && winnerTeamId == 1 && autoSelected != null) {
                "$winnerName secured ${battledSector.title}!$isolationNote Central HQ launches Battle $nextBattleNum into ${autoSelected.title}."
            } else {
                "$winnerName secured ${battledSector.title}!$isolationNote Select an adjoining Contested sector for Battle $nextBattleNum."
            }
        }

        return nextState.copy(lastDispatch = dispatch)
    }

    /** Picks a map preset with distinct tactical terrain flavor per sector in the 7-sector region. */
    fun mapPresetForSector(sector: SectorId): MapPreset = when (sector) {
        SectorId.CENTER -> MapPreset.SOMME_SECTOR
        SectorId.NORTH, SectorId.SOUTH -> MapPreset.PASSCHENDAELE
        SectorId.NORTH_EAST, SectorId.SOUTH_WEST -> MapPreset.YPRES_CANAL
        SectorId.SOUTH_EAST, SectorId.NORTH_WEST -> MapPreset.SOMME_SECTOR
    }

    private fun computeReachableWithoutEnemy(
        sectors: Map<SectorId, SectorOwner>,
        start: SectorId,
        blockedOwner: SectorOwner
    ): Set<SectorId> {
        if (sectors[start] == blockedOwner) return emptySet()
        val visited = mutableSetOf(start)
        val queue = ArrayDeque<SectorId>()
        queue.add(start)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            for (n in neighborsOf(current)) {
                if (n !in visited && sectors[n] != blockedOwner) {
                    visited.add(n)
                    queue.add(n)
                }
            }
        }
        return visited
    }

    private fun chooseAiNextSector(campaign: CampaignState, choices: Set<SectorId>): SectorId? {
        if (choices.isEmpty()) return null
        // Prefer any sector whose capture triggers an immediate Isolation flip or borders the most contested sectors
        return choices.maxByOrNull { candidate ->
            val simulated = recordBattleResult(campaign.copy(selectedBattleSector = candidate), winnerTeamId = 1)
            val gain = simulated.teamBSecureCount - campaign.teamBSecureCount
            val adjContested = neighborsOf(candidate).count { campaign.sectors[it] == SectorOwner.CONTESTED }
            gain * 10 + adjContested
        }
    }

    private fun teamTitle(teamId: Int): String = if (teamId == 0) "Allied Forces" else "Central Powers"
}
