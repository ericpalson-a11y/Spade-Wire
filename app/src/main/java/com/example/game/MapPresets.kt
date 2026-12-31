package com.example.game

enum class MapPreset(val title: String, val subtitle: String) {
    SOMME_SECTOR("Somme Sector", "Central ruined village, green thickets, craters & minefields"),
    YPRES_CANAL("Ypres Waterway", "Winding canal with 3 strategic bridges, shallows & flanking woods"),
    PASSCHENDAELE("Passchendaele Ridge", "Shattered ruins, shell holes & heavy mine belts"),
    BLANK_BOARD("Open No Man's Land", "Clean 271-hex birch sector ready for mutual terrain placement")
}

object MapPresets {
    fun buildTiles(preset: MapPreset): Map<HexCoord, HexTile> {
        val base = HexMath.ALL_BOARD_HEXES.associateWith { HexTile(coord = it) }.toMutableMap()

        fun set(q: Int, r: Int, terrain: TerrainType, wire: Boolean = false, strategic: Boolean = false) {
            val c = HexCoord(q, r)
            if (c.isOnBoard()) {
                base[c] = HexTile(
                    coord = c,
                    terrain = terrain,
                    hasBarbedWire = wire,
                    isCentralStrategic = strategic
                )
            }
        }

        when (preset) {
            MapPreset.SOMME_SECTOR -> {
                // Central Ruins (Strategic Ground +3 VP)
                set(-1, 0, TerrainType.RUINS, strategic = true)
                set(1, 0, TerrainType.RUINS, strategic = true)
                set(0, 1, TerrainType.RUINS, strategic = true)
                // Green Thickets on flanks
                listOf(
                    -4 to 1, -4 to 2, -3 to 2, -5 to 2,
                    4 to -1, 4 to -2, 3 to -2, 5 to -2,
                    -2 to -3, -1 to -3, 2 to 3, 1 to 3
                ).forEach { (q, r) -> set(q, r, TerrainType.GREEN_THICKET) }
                // Pre-existing Shell Holes in No Man's Land
                listOf(
                    -2 to 1, 2 to -1, 0 to -2, 0 to 2, -3 to -1, 3 to 1, -1 to 3, 1 to -3
                ).forEach { (q, r) -> set(q, r, TerrainType.SHELL_HOLE) }
                // Minefields guarding approaches
                listOf(
                    -3 to 0, 3 to 0, -2 to -2, 2 to 2
                ).forEach { (q, r) -> set(q, r, TerrainType.MINEFIELD) }
            }

            MapPreset.YPRES_CANAL -> {
                // Winding canal across the central axis with 3 bridges
                val canal = listOf(
                    -7 to 3, -6 to 3, -5 to 2, -4 to 2, -3 to 1, -2 to 1,
                    -1 to 0, 0 to 0, 1 to 0, 2 to -1, 3 to -1, 4 to -2, 5 to -2, 6 to -3, 7 to -3
                )
                canal.forEachIndexed { idx, (q, r) ->
                    val terrain = when (idx) {
                        3, 7, 11 -> TerrainType.BRIDGE
                        1, 5, 9, 13 -> TerrainType.SHALLOW_WATER
                        else -> TerrainType.DEEP_WATER
                    }
                    set(q, r, terrain, strategic = terrain == TerrainType.BRIDGE)
                }
                // Ruins near bridges
                set(-4, 1, TerrainType.RUINS, strategic = true)
                set(4, -1, TerrainType.RUINS, strategic = true)
                // Woods along banks
                listOf(
                    -2 to -2, -1 to -2, 2 to 2, 1 to 2, -5 to -1, 5 to 1
                ).forEach { (q, r) -> set(q, r, TerrainType.GREEN_THICKET) }
                // Shell holes
                listOf(0 to -3, 0 to 3, -3 to 3, 3 to -3).forEach { (q, r) ->
                    set(q, r, TerrainType.SHELL_HOLE)
                }
            }

            MapPreset.PASSCHENDAELE -> {
                // Ruined ridge in the middle
                listOf(0 to -1, 0 to 1, -2 to 1, 2 to -1).forEach { (q, r) ->
                    set(q, r, TerrainType.RUINS, strategic = true)
                }
                // Heavy cratering
                listOf(
                    -1 to -1, 1 to 1, -1 to 2, 1 to -2, -3 to 2, 3 to -2,
                    -4 to 0, 4 to 0, 0 to -3, 0 to 3, -2 to -1, 2 to 1
                ).forEach { (q, r) -> set(q, r, TerrainType.SHELL_HOLE) }
                // Blasted Woods & Thickets
                listOf(-3 to -1, 3 to 1, -3 to 3, 3 to -3).forEach { (q, r) ->
                    set(q, r, TerrainType.BLASTED_WOODS)
                }
                listOf(-5 to 2, 5 to -2, -1 to -4, 1 to 4).forEach { (q, r) ->
                    set(q, r, TerrainType.GREEN_THICKET)
                }
                // Mine belt
                listOf(-2 to 0, 2 to 0, -1 to -2, 1 to 2, -4 to 3, 4 to -3).forEach { (q, r) ->
                    set(q, r, TerrainType.MINEFIELD)
                }
            }

            MapPreset.BLANK_BOARD -> Unit
        }
        return base
    }
}
