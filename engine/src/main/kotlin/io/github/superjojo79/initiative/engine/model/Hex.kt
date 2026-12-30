package io.github.superjojo79.initiative.engine.model

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Coordonnées axiales (q, r) sur une grille hexagonale « pointe en haut ».
 *
 * La carte est construite en coordonnées offset « odd-r » (lignes impaires décalées d'une
 * demi-colonne) puis convertie en axial pour tous les calculs de règles.
 */
data class Hex(val q: Int, val r: Int) {

    operator fun plus(other: Hex): Hex = Hex(q + other.q, r + other.r)

    operator fun minus(other: Hex): Hex = Hex(q - other.q, r - other.r)

    /** Les six hexagones adjacents. */
    fun neighbors(): List<Hex> = DIRECTION_NEIGHBORS.map { Hex(q + it.q, r + it.r) }

    /** Voisin dans une direction (0..5, modulo 6). */
    fun neighbor(direction: Int): Hex {
        val d = DIRECTION_NEIGHBORS[Math.floorMod(direction, 6)]
        return Hex(q + d.q, r + d.r)
    }

    /** Distance hexagonale (nombre de pas). */
    fun distanceTo(other: Hex): Int {
        val dq = q - other.q
        val dr = r - other.r
        return (abs(dq) + abs(dq + dr) + abs(dr)) / 2
    }

    /** Hexagones traversés par le segment joignant les deux centres, bornes incluses. */
    fun lineTo(other: Hex): List<Hex> {
        val n = distanceTo(other)
        if (n == 0) return listOf(this)
        val x0 = q.toDouble()
        val y0 = (-q - r).toDouble()
        val z0 = r.toDouble()
        val x1 = other.q.toDouble()
        val y1 = (-other.q - other.r).toDouble()
        val z1 = other.r.toDouble()
        val result = ArrayList<Hex>(n + 1)
        for (i in 0..n) {
            val t = i.toDouble() / n
            var x = x0 + (x1 - x0) * t
            var y = y0 + (y1 - y0) * t
            var z = z0 + (z1 - z0) * t
            var rx = x.roundToInt()
            var ry = y.roundToInt()
            var rz = z.roundToInt()
            val dx = abs(rx - x)
            val dy = abs(ry - y)
            val dz = abs(rz - z)
            if (dx > dy && dx > dz) {
                rx = -ry - rz
            } else if (dy > dz) {
                ry = -rx - rz
            } else {
                rz = -rx - ry
            }
            result.add(Hex(rx, rz))
        }
        return result
    }

    /** Anneau d'hexagones à exactement [radius] pas. */
    fun ring(radius: Int): List<Hex> {
        if (radius <= 0) return listOf(this)
        val result = ArrayList<Hex>(6 * radius)
        var cur = Hex(q + DIRECTION_NEIGHBORS[4].q * radius, r + DIRECTION_NEIGHBORS[4].r * radius)
        for (i in 0 until 6) {
            for (j in 0 until radius) {
                result.add(cur)
                cur += DIRECTION_NEIGHBORS[i]
            }
        }
        return result
    }

    /** Tous les hexagones à au plus [radius] pas (soi-même inclus). */
    fun range(radius: Int): List<Hex> {
        val result = ArrayList<Hex>()
        for (d in 0..radius) {
            if (d == 0) result.add(this) else result.addAll(ring(d))
        }
        return result
    }

    /** Coordonnée offset « odd-r » (colonne, ligne) utilisée pour la construction des cartes. */
    fun toOffset(): Offset = Offset(q + (r - (r and 1)) / 2, r)

    data class Offset(val col: Int, val row: Int)

    companion object {
        /** Directions axiales : est, nord-est, nord-ouest, ouest, sud-ouest, sud-est. */
        val DIRECTION_NEIGHBORS: List<Hex> = listOf(
            Hex(1, 0), Hex(1, -1), Hex(0, -1), Hex(-1, 0), Hex(-1, 1), Hex(0, 1),
        )

        /** Convertit une cellule offset « odd-r » en coordonnées axiales. */
        fun fromOffset(col: Int, row: Int): Hex = Hex(col - (row - (row and 1)) / 2, row)
    }
}
