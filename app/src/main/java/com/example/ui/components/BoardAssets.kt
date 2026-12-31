package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorPainter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.vectorResource
import com.example.R
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.random.Random

@Immutable
data class BoardSymbolPainters(
    val mgNest: VectorPainter,
    val barbedWire: VectorPainter,
    val minefield: VectorPainter,
    val ruins: VectorPainter,
    val greenThicket: VectorPainter,
    val blastedWoods: VectorPainter,
    val shellHole: VectorPainter,
    val bridge: VectorPainter,
    val waterShallow: VectorPainter,
    val waterDeep: VectorPainter,
    val sniper: VectorPainter,
    val wreckage: VectorPainter,
    val wounded: VectorPainter,
    val flare: VectorPainter,
    val artilleryTarget: VectorPainter,
    val strategicStar: VectorPainter
)

@Composable
fun rememberBoardSymbolPainters(): BoardSymbolPainters = BoardSymbolPainters(
    mgNest = rememberVectorPainter(ImageVector.vectorResource(R.drawable.ic_sym_mg_nest)),
    barbedWire = rememberVectorPainter(ImageVector.vectorResource(R.drawable.ic_sym_barbed_wire)),
    minefield = rememberVectorPainter(ImageVector.vectorResource(R.drawable.ic_sym_minefield)),
    ruins = rememberVectorPainter(ImageVector.vectorResource(R.drawable.ic_sym_ruins)),
    greenThicket = rememberVectorPainter(ImageVector.vectorResource(R.drawable.ic_sym_green_thicket)),
    blastedWoods = rememberVectorPainter(ImageVector.vectorResource(R.drawable.ic_sym_blasted_woods)),
    shellHole = rememberVectorPainter(ImageVector.vectorResource(R.drawable.ic_sym_shell_hole)),
    bridge = rememberVectorPainter(ImageVector.vectorResource(R.drawable.ic_sym_bridge)),
    waterShallow = rememberVectorPainter(ImageVector.vectorResource(R.drawable.ic_sym_water_shallow)),
    waterDeep = rememberVectorPainter(ImageVector.vectorResource(R.drawable.ic_sym_water_deep)),
    sniper = rememberVectorPainter(ImageVector.vectorResource(R.drawable.ic_sym_sniper)),
    wreckage = rememberVectorPainter(ImageVector.vectorResource(R.drawable.ic_sym_wreckage)),
    wounded = rememberVectorPainter(ImageVector.vectorResource(R.drawable.ic_sym_wounded)),
    flare = rememberVectorPainter(ImageVector.vectorResource(R.drawable.ic_sym_flare)),
    artilleryTarget = rememberVectorPainter(ImageVector.vectorResource(R.drawable.ic_sym_artillery_target)),
    strategicStar = rememberVectorPainter(ImageVector.vectorResource(R.drawable.ic_sym_strategic_star))
)

fun DrawScope.drawCenteredVector(
    painter: VectorPainter,
    center: Offset,
    boxSize: Float,
    alpha: Float = 1f
) {
    if (boxSize <= 0.5f) return
    val half = boxSize / 2f
    translate(left = center.x - half, top = center.y - half) {
        with(painter) {
            draw(size = Size(boxSize, boxSize), alpha = alpha)
        }
    }
}

fun DrawScope.drawCenteredTransformedVector(
    painter: VectorPainter,
    center: Offset,
    boxSize: Float,
    rotationDegrees: Float = 0f,
    mirrorX: Boolean = false,
    alpha: Float = 1f
) {
    if (boxSize <= 0.5f) return
    val half = boxSize / 2f
    rotate(degrees = rotationDegrees, pivot = center) {
        scale(scaleX = if (mirrorX) -1f else 1f, scaleY = 1f, pivot = center) {
            translate(left = center.x - half, top = center.y - half) {
                with(painter) {
                    draw(size = Size(boxSize, boxSize), alpha = alpha)
                }
            }
        }
    }
}

@Immutable
data class WholeMapGroundTextures(
    val undisturbedSoil: ImageBitmap,
    val darkSpeckleOverlay: ImageBitmap
)

/**
 * Process-cached whole-map procedural ground textures.
 * Generated once across the entire 271-hex battlefield with:
 * - Multi-scale organic loam mottling & mineral sand grain
 * - Distinct multi-scale dark soil speckles, peat/humus flecks, and tiny scattered dark stones
 * - Companion transparent dark-speckle overlay so earthy terrain across the whole map shares
 *   a cohesive non-repeating speckled ground finish with zero hex-by-hex repetition.
 */
object UndisturbedSoilTextureCache {
    @Volatile
    private var cached: WholeMapGroundTextures? = null

    fun getOrCreate(): WholeMapGroundTextures {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val generated = generateWholeMapTextures(sizePx = 1024)
            cached = generated
            return generated
        }
    }

    private fun generateWholeMapTextures(sizePx: Int): WholeMapGroundTextures {
        val rng = Random(19161918L)

        // Coarse organic loam patches (18x18 lattice) spanning multiple hexes continuously
        val coarseGrid = 18
        val coarse = FloatArray((coarseGrid + 1) * (coarseGrid + 1)) {
            (rng.nextFloat() - 0.5f) * 2f
        }
        // Medium topsoil clod variation (68x68 lattice)
        val medGrid = 68
        val med = FloatArray((medGrid + 1) * (medGrid + 1)) {
            (rng.nextFloat() - 0.5f) * 2f
        }

        fun sampleBilinear(grid: FloatArray, gSize: Int, u: Float, v: Float): Float {
            val gx = u * gSize
            val gy = v * gSize
            val x0 = gx.toInt().coerceIn(0, gSize - 1)
            val y0 = gy.toInt().coerceIn(0, gSize - 1)
            val tx = gx - x0
            val ty = gy - y0
            val sx = tx * tx * (3f - 2f * tx)
            val sy = ty * ty * (3f - 2f * ty)
            val stride = gSize + 1
            val v00 = grid[y0 * stride + x0]
            val v10 = grid[y0 * stride + x0 + 1]
            val v01 = grid[(y0 + 1) * stride + x0]
            val v11 = grid[(y0 + 1) * stride + x0 + 1]
            val top = v00 + (v10 - v00) * sx
            val bot = v01 + (v11 - v01) * sx
            return top + (bot - top) * sy
        }

        // Base undisturbed Western Front earth tone (matches TerrainOpenGround #BCA684)
        val baseR = 186f
        val baseG = 164f
        val baseB = 132f

        val soilPixels = IntArray(sizePx * sizePx)
        val specklePixels = IntArray(sizePx * sizePx)
        val invSize = 1f / sizePx.toFloat()

        for (y in 0 until sizePx) {
            val v = y * invSize
            val rowOffset = y * sizePx
            for (x in 0 until sizePx) {
                val u = x * invSize
                val macroPatch = sampleBilinear(coarse, coarseGrid, u, v) * 16f
                val medClod = sampleBilinear(med, medGrid, u, v) * 9.5f
                // Fine triangular-distribution granular sand noise per pixel
                val fineGrain = ((rng.nextFloat() + rng.nextFloat()) - 1f) * 18f

                // Per-pixel fine mineral grit & dark humus flecks
                val fleckRoll = rng.nextFloat()
                val fleckDelta = when {
                    fleckRoll < 0.022f -> -64f // crisp dark charcoal-loam grain
                    fleckRoll < 0.075f -> -38f // dark soil grit
                    fleckRoll > 0.962f -> 24f  // pale chalk / quartz grain
                    else -> 0f
                }

                val delta = macroPatch + medClod + fineGrain + fleckDelta
                val r = (baseR + delta * 1.04f + macroPatch * 0.18f).toInt().coerceIn(0, 255)
                val g = (baseG + delta * 0.96f).toInt().coerceIn(0, 255)
                val b = (baseB + delta * 0.84f - macroPatch * 0.12f).toInt().coerceIn(0, 255)
                soilPixels[rowOffset + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

                // Fine dark grain on the transparent overall-ground speckle overlay
                if (fleckRoll < 0.032f) {
                    val a = if (fleckRoll < 0.012f) 115 else 70
                    specklePixels[rowOffset + x] = (a shl 24) or (0x24 shl 16) or (0x1B shl 8) or 0x13
                }
            }
        }

        // Helper to stamp organic multi-pixel dark soil/pebble speckles across the whole map
        // so speckles remain distinct and visible at both zoomed-out overview and close-up zoom.
        fun stampDarkSpeckle(cx: Float, cy: Float, radius: Float, darkR: Int, darkG: Int, darkB: Int, strength: Float) {
            val minX = floor(cx - radius - 0.5f).toInt().coerceIn(0, sizePx - 1)
            val maxX = ceil(cx + radius + 0.5f).toInt().coerceIn(0, sizePx - 1)
            val minY = floor(cy - radius - 0.5f).toInt().coerceIn(0, sizePx - 1)
            val maxY = ceil(cy + radius + 0.5f).toInt().coerceIn(0, sizePx - 1)
            val rSq = (radius * radius).coerceAtLeast(0.5f)
            // Slight random aspect ratio per speckle so they look like irregular pebbles/loam clods
            val stretchX = 0.78f + rng.nextFloat() * 0.48f
            val stretchY = 0.78f + rng.nextFloat() * 0.48f

            for (py in minY..maxY) {
                val dy = (py - cy) * stretchY
                val row = py * sizePx
                for (px in minX..maxX) {
                    val dx = (px - cx) * stretchX
                    val distSq = dx * dx + dy * dy
                    if (distSq > rSq) continue
                    val falloff = 1f - (distSq / rSq)
                    val blend = (falloff * strength).coerceIn(0f, 0.92f)
                    val idx = row + px

                    // Blend into undisturbed soil bitmap
                    val cur = soilPixels[idx]
                    val cr = (cur ushr 16) and 0xFF
                    val cg = (cur ushr 8) and 0xFF
                    val cb = cur and 0xFF
                    val nr = (cr + (darkR - cr) * blend).toInt().coerceIn(0, 255)
                    val ng = (cg + (darkG - cg) * blend).toInt().coerceIn(0, 255)
                    val nb = (cb + (darkB - cb) * blend).toInt().coerceIn(0, 255)
                    soilPixels[idx] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb

                    // Also record into the overall-ground transparent dark speckle overlay
                    val ovAlpha = (blend * 190f).toInt().coerceIn(0, 210)
                    val curOv = specklePixels[idx]
                    val curOvA = (curOv ushr 24) and 0xFF
                    if (ovAlpha > curOvA) {
                        specklePixels[idx] = (ovAlpha shl 24) or (darkR shl 16) or (darkG shl 8) or darkB
                    }
                }
            }
        }

        // Layer 1: ~9,000 crisp tiny dark earth / peat speckles (radius 1.0–1.9 px)
        repeat(9000) {
            val cx = rng.nextFloat() * sizePx
            val cy = rng.nextFloat() * sizePx
            val radius = 1.0f + rng.nextFloat() * 0.95f
            val tone = rng.nextInt(3)
            val dr = when (tone) { 0 -> 44; 1 -> 58; else -> 34 }
            val dg = when (tone) { 0 -> 34; 1 -> 45; else -> 26 }
            val db = when (tone) { 0 -> 24; 1 -> 32; else -> 19 }
            val strength = 0.42f + rng.nextFloat() * 0.36f
            stampDarkSpeckle(cx, cy, radius, dr, dg, db, strength)
        }

        // Layer 2: ~2,200 bolder dark humus clods & small dark pebbles (radius 1.9–3.2 px)
        repeat(2200) {
            val cx = rng.nextFloat() * sizePx
            val cy = rng.nextFloat() * sizePx
            val radius = 1.9f + rng.nextFloat() * 1.35f
            val tone = rng.nextInt(2)
            val dr = if (tone == 0) 36 else 52
            val dg = if (tone == 0) 27 else 40
            val db = if (tone == 0) 20 else 28
            val strength = 0.50f + rng.nextFloat() * 0.35f
            stampDarkSpeckle(cx, cy, radius, dr, dg, db, strength)
        }

        // Layer 3: ~1,400 tiny pale dry-gravel specks on undisturbed soil for natural mineral variety
        repeat(1400) {
            val cx = rng.nextFloat() * sizePx
            val cy = rng.nextFloat() * sizePx
            val px = cx.toInt().coerceIn(0, sizePx - 1)
            val py = cy.toInt().coerceIn(0, sizePx - 1)
            val idx = py * sizePx + px
            val cur = soilPixels[idx]
            val nr = (((cur ushr 16) and 0xFF) + 32).coerceAtMost(242)
            val ng = (((cur ushr 8) and 0xFF) + 28).coerceAtMost(232)
            val nb = ((cur and 0xFF) + 22).coerceAtMost(214)
            soilPixels[idx] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
        }

        val soilBitmap = Bitmap.createBitmap(soilPixels, sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val speckleBitmap = Bitmap.createBitmap(specklePixels, sizePx, sizePx, Bitmap.Config.ARGB_8888)
        return WholeMapGroundTextures(
            undisturbedSoil = soilBitmap.asImageBitmap(),
            darkSpeckleOverlay = speckleBitmap.asImageBitmap()
        )
    }
}
