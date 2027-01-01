package com.example

import com.example.web.resources.Res
import com.example.web.resources.*

/** Browser stand-in for Android's generated R class, so shared code can keep saying R.string.x. */
object R {
    object drawable {
        val ic_sym_artillery_target = Res.drawable.ic_sym_artillery_target
        val ic_sym_barbed_wire = Res.drawable.ic_sym_barbed_wire
        val ic_sym_blasted_woods = Res.drawable.ic_sym_blasted_woods
        val ic_sym_bridge = Res.drawable.ic_sym_bridge
        val ic_sym_flare = Res.drawable.ic_sym_flare
        val ic_sym_green_thicket = Res.drawable.ic_sym_green_thicket
        val ic_sym_mg_nest = Res.drawable.ic_sym_mg_nest
        val ic_sym_minefield = Res.drawable.ic_sym_minefield
        val ic_sym_ruins = Res.drawable.ic_sym_ruins
        val ic_sym_shell_hole = Res.drawable.ic_sym_shell_hole
        val ic_sym_sniper = Res.drawable.ic_sym_sniper
        val ic_sym_strategic_star = Res.drawable.ic_sym_strategic_star
        val ic_sym_water_deep = Res.drawable.ic_sym_water_deep
        val ic_sym_water_shallow = Res.drawable.ic_sym_water_shallow
        val ic_sym_wounded = Res.drawable.ic_sym_wounded
        val ic_sym_wreckage = Res.drawable.ic_sym_wreckage
    }

    object string {
        val back_desc = Res.string.back_desc
        val combat_log_desc = Res.string.combat_log_desc
        val end_turn = Res.string.end_turn
        val field_manual_desc = Res.string.field_manual_desc
        val fit_board_desc = Res.string.fit_board_desc
        val sign_out_desc = Res.string.sign_out_desc
        val zoom_in_desc = Res.string.zoom_in_desc
        val zoom_out_desc = Res.string.zoom_out_desc
    }

    /** File names; [com.example.platform.loadFonts] reads them before the first screen shows. */
    object font {
        const val jetbrains_mono = "jetbrains_mono"
        const val lora = "lora"
        const val oswald = "oswald"
    }
}
