package io.github.superjojo79.initiative.ui

import io.github.superjojo79.initiative.engine.model.Hex
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Point 2D en coordonnées écran (pixels), indépendant d'Android pour rester testable. */
data class Pt(val x: Float, val y: Float)

/**
 * Disposition d'une grille hexagonale « pointe en haut » (coordonnées axiales) dans une zone rectangulaire.
 *
 * Centre d'un hexagone axial (q, r) :
 *   x = originX + taille × √3 × (q + r / 2)
 *   y = originY + taille × 1,5 × r
 * qui correspond exactement à la grille offset « odd-r » du moteur (`Hex.fromOffset`).
 */
data class HexLayout(
    val hexSize: Float,
    val originX: Float,
    val originY: Float,
) {
    /** Centre en pixels de l'hexagone [hex]. */
    fun center(hex: Hex): Pt = Pt(
        x = originX + SQRT3 * hexSize * (hex.q + hex.r * 0.5f),
        y = originY + 1.5f * hexSize * hex.r,
    )

    /** Les six sommets de l'hexagone [hex], dans l'ordre horaire à partir du sommet haut. */
    fun corners(hex: Hex): List<Pt> {
        val c = center(hex)
        return List(6) { i ->
            val angle = Math.toRadians(60.0 * i - 30.0)
            Pt(
                x = c.x + hexSize * cos(angle).toFloat(),
                y = c.y + hexSize * sin(angle).toFloat(),
            )
        }
    }

    /**
     * Hexagone sous le point ([x], [y]) en pixels, ou null si la disposition n'est pas initialisée.
     * Utilise l'arrondi cubique standard pour rester exact sur les bords.
     */
    fun hexAt(x: Float, y: Float): Hex? {
        if (hexSize <= 0f) return null
        val px = x - originX
        val py = y - originY
        val qf = (SQRT3 / 3f * px - py / 3f) / hexSize
        val rf = (2f / 3f * py) / hexSize
        return axialRound(qf, rf)
    }

    companion object {
        const val SQRT3: Float = 1.7320508f

        /**
         * Ajuste une grille [width] × [height] (cellules offset odd-r) dans un rectangle [canvasWidth] ×
         * [canvasHeight] en conservant [padding] pixels de marge, puis centre la grille dans la zone
         * disponible (les marges gauche/droite et haut/bas sont ainsi équilibrées, y compris sur écran haut).
         * Renvoie une disposition de taille nulle si les dimensions sont invalides.
         */
        fun fit(width: Int, height: Int, canvasWidth: Float, canvasHeight: Float, padding: Float): HexLayout {
            if (width <= 0 || height <= 0 || canvasWidth <= 0f || canvasHeight <= 0f) {
                return HexLayout(0f, 0f, 0f)
            }
            val availableW = (canvasWidth - 2f * padding).coerceAtLeast(1f)
            val availableH = (canvasHeight - 2f * padding).coerceAtLeast(1f)
            val sizeByWidth = availableW / (SQRT3 * (width + 0.5f))
            val sizeByHeight = availableH / (1.5f * height + 0.5f)
            val size = min(sizeByWidth, sizeByHeight).coerceAtLeast(1f)
            // Emprise totale de la grille : largeur avec demi-hexagones latéraux, hauteur avec pointes.
            val gridWidth = SQRT3 * size * (width + 0.5f)
            val gridHeight = size * (1.5f * height + 0.5f)
            // Centrage : l'espace restant est réparti également de chaque côté.
            val extraX = ((availableW - gridWidth) * 0.5f).coerceAtLeast(0f)
            val extraY = ((availableH - gridHeight) * 0.5f).coerceAtLeast(0f)
            // Origine = centre de la première cellule : marge + centrage + demi-largeur / demi-hauteur.
            val originX = padding + extraX + SQRT3 * size * 0.5f
            val originY = padding + extraY + size
            return HexLayout(size, originX, originY)
        }

        /** Arrondi d'une coordonnée axiale fractionnaire (q, r) vers l'hexagone le plus proche. */
        fun axialRound(qf: Float, rf: Float): Hex {
            val xf = qf
            val zf = rf
            val yf = -xf - zf
            var rx = xf.roundToInt()
            var ry = yf.roundToInt()
            var rz = zf.roundToInt()
            val dx = abs(rx - xf)
            val dy = abs(ry - yf)
            val dz = abs(rz - zf)
            if (dx > dy && dx > dz) {
                rx = -ry - rz
            } else if (dy > dz) {
                ry = -rx - rz
            } else {
                rz = -rx - ry
            }
            return Hex(rx, rz)
        }
    }
}
