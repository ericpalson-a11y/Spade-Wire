package com.example.game

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Axial coordinates (q, r) for the 271-hex Entrenched board (Radius = 9).
 * Individual hexes are pointy-top, producing a flat-top hexagonal macro-board
 * with 6 corner die-pips (1–6) and 6 staging edges of 9 border hexes each.
 */
data class HexCoord(val q: Int, val r: Int) {
    val s: Int get() = -q - r

    operator fun plus(other: HexCoord) = HexCoord(q + other.q, r + other.r)
    operator fun minus(other: HexCoord) = HexCoord(q - other.q, r - other.r)
    operator fun times(scale: Int) = HexCoord(q * scale, r * scale)

    fun distanceTo(other: HexCoord): Int {
        val dq = abs(q - other.q)
        val dr = abs(r - other.r)
        val ds = abs(s - other.s)
        return max(dq, max(dr, ds))
    }

    fun isOnBoard(): Boolean =
        abs(q) <= HexMath.BOARD_RADIUS &&
            abs(r) <= HexMath.BOARD_RADIUS &&
            abs(s) <= HexMath.BOARD_RADIUS

    fun neighbors(): List<HexCoord> =
        HexMath.DIRECTIONS.map { this + it }.filter { it.isOnBoard() }

    fun toShortLabel(): String {
        val col = ('A' + (q + HexMath.BOARD_RADIUS)).coerceIn('A', 'S')
        val row = r + HexMath.BOARD_RADIUS + 1
        return "$col$row"
    }
}

enum class BoardEdge(
    val index: Int,
    val label: String,
    val adjacentCorners: Pair<Int, Int>
) {
    NORTH(0, "North Sector", 6 to 1),
    NORTH_EAST(1, "North-East Sector", 1 to 2),
    SOUTH_EAST(2, "South-East Sector", 2 to 3),
    SOUTH(3, "South Sector", 3 to 4),
    SOUTH_WEST(4, "South-West Sector", 4 to 5),
    NORTH_WEST(5, "North-West Sector", 5 to 6);

    fun opposite(): BoardEdge = entries[(index + 3) % 6]
    fun nextClockwise(): BoardEdge = entries[(index + 1) % 6]
    fun prevCounterClockwise(): BoardEdge = entries[(index + 5) % 6]
}

object HexMath {
    const val BOARD_RADIUS = 9
    private val SQRT3 = sqrt(3f)

    /**
     * Exact 6 straight hex axes mapped 1:1 to Corner Pips 1..6 (index 0 = pip 1).
     * Corner 1 = Top-Right, Corner 2 = Right, Corner 3 = Bottom-Right,
     * Corner 4 = Bottom-Left, Corner 5 = Left, Corner 6 = Top-Left.
     */
    val DIRECTIONS: List<HexCoord> = listOf(
        HexCoord(1, -1),  // Pip 1: Top-Right
        HexCoord(1, 0),   // Pip 2: Right
        HexCoord(0, 1),   // Pip 3: Bottom-Right
        HexCoord(-1, 1),  // Pip 4: Bottom-Left
        HexCoord(-1, 0),  // Pip 5: Left
        HexCoord(0, -1)   // Pip 6: Top-Left
    )

    fun directionForPip(pip: Int): HexCoord {
        val idx = (pip - 1).coerceIn(0, 5)
        return DIRECTIONS[idx]
    }

    fun directionNameForPip(pip: Int): String = when (pip) {
        1 -> "Top-Right (1)"
        2 -> "Right (2)"
        3 -> "Bottom-Right (3)"
        4 -> "Bottom-Left (4)"
        5 -> "Left (5)"
        6 -> "Top-Left (6)"
        else -> "Center"
    }

    val CORNER_HEXES: Map<Int, HexCoord> = mapOf(
        1 to HexCoord(9, -9),
        2 to HexCoord(9, 0),
        3 to HexCoord(0, 9),
        4 to HexCoord(-9, 9),
        5 to HexCoord(-9, 0),
        6 to HexCoord(0, -9)
    )

    /** All 271 hexes of the radius-9 hexagonal board. */
    val ALL_BOARD_HEXES: List<HexCoord> = buildList(271) {
        for (q in -BOARD_RADIUS..BOARD_RADIUS) {
            val rMin = max(-BOARD_RADIUS, -q - BOARD_RADIUS)
            val rMax = kotlin.math.min(BOARD_RADIUS, -q + BOARD_RADIUS)
            for (r in rMin..rMax) {
                add(HexCoord(q, r))
            }
        }
    }

    /**
     * Partitions the 54 outer perimeter hexes into 6 disjoint staging edges of
     * exactly 9 border hexes each, matching the rulebook's 9 fixed border hexes per edge.
     */
    val EDGE_HEXES: Map<BoardEdge, List<HexCoord>> = mapOf(
        BoardEdge.NORTH to (0..8).map { q -> HexCoord(q, -9) },
        BoardEdge.NORTH_EAST to (-9..-1).map { r -> HexCoord(9, r) },
        BoardEdge.SOUTH_EAST to (0..8).map { i -> HexCoord(9 - i, i) },
        BoardEdge.SOUTH to (0..8).map { i -> HexCoord(-i, 9) },
        BoardEdge.SOUTH_WEST to (1..9).map { r -> HexCoord(-9, r) },
        BoardEdge.NORTH_WEST to (0..8).map { i -> HexCoord(-9 + i, -i) }
    )

    fun edgeHexSet(edge: BoardEdge): Set<HexCoord> =
        EDGE_HEXES[edge]?.toSet().orEmpty()

    fun edgesAdjacentToCorner(cornerPip: Int): List<BoardEdge> =
        BoardEdge.entries.filter {
            it.adjacentCorners.first == cornerPip || it.adjacentCorners.second == cornerPip
        }

    /**
     * Rulebook Diagram 1: A flare illuminates 13 hexes — its current hex plus
     * 2 hexes outward along each of the 6 straight hex axes.
     */
    fun flareIlluminatedHexes(center: HexCoord): Set<HexCoord> = buildSet {
        if (center.isOnBoard()) add(center)
        for (dir in DIRECTIONS) {
            val step1 = center + dir
            if (step1.isOnBoard()) add(step1)
            val step2 = center + (dir * 2)
            if (step2.isOnBoard()) add(step2)
        }
    }

    /** Pointy-top hex center in board-local pixel units (hexSize = circumradius). */
    fun hexToPixel(coord: HexCoord, hexSize: Float): Pair<Float, Float> {
        val x = hexSize * (SQRT3 * coord.q + SQRT3 / 2f * coord.r)
        val y = hexSize * (1.5f * coord.r)
        return x to y
    }

    /** Convert board-local pixel coordinate back to nearest axial HexCoord. */
    fun pixelToHex(x: Float, y: Float, hexSize: Float): HexCoord {
        val qFrac = (SQRT3 / 3f * x - 1f / 3f * y) / hexSize
        val rFrac = (2f / 3f * y) / hexSize
        return axialRound(qFrac, rFrac)
    }

    private fun axialRound(qFrac: Float, rFrac: Float): HexCoord {
        val sFrac = -qFrac - rFrac
        var q = qFrac.roundToInt()
        var r = rFrac.roundToInt()
        val s = sFrac.roundToInt()

        val qDiff = abs(q - qFrac)
        val rDiff = abs(r - rFrac)
        val sDiff = abs(s - sFrac)

        if (qDiff > rDiff && qDiff > sDiff) {
            q = -r - s
        } else if (rDiff > sDiff) {
            r = -q - s
        }
        return HexCoord(q, r)
    }
}
