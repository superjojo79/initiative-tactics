package io.github.superjojo79.initiative.engine.rules

import io.github.superjojo79.initiative.engine.model.Barrier
import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.engine.model.Console
import io.github.superjojo79.initiative.engine.model.Explosive
import io.github.superjojo79.initiative.engine.model.Feature
import io.github.superjojo79.initiative.engine.model.Generator
import io.github.superjojo79.initiative.engine.model.Hex
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.model.TerrainType
import io.github.superjojo79.initiative.engine.model.Tile

/**
 * Règles de visibilité, de couvert et d'élévation.
 *
 * Choix d'interprétation : la caractéristique `sight` d'une unité ne restreint pas les attaques ;
 * seules la portée de l'arme et la ligne de vue (bloqueurs) déterminent la validité d'un tir.
 */
internal object Visibility {

    /** Élévation de l'hexagone (0 si hors carte). */
    fun elevation(state: BattleState, hex: Hex): Int = state.battlefield.tile(hex)?.elevation ?: 0

    /** Couvert procuré par le terrain d'un hexagone (DEBRIS et SPORES uniquement). */
    fun terrainCover(terrain: TerrainType): Int = when (terrain) {
        TerrainType.DEBRIS, TerrainType.SPORES -> 1
        else -> 0
    }

    /** Couvert procuré par l'élément présent sur un hexagone (EXPLOSIVE, CONSOLE, BARRIER). */
    fun featureCover(feature: Feature?): Int = when (feature) {
        is Explosive, is Console, is Barrier -> 1
        else -> 0
    }

    /** Valeur de couvert d'une case : maximum entre terrain et élément (pas de cumul sur une même case). */
    fun tileCover(tile: Tile?): Int {
        if (tile == null) return 0
        return maxOf(terrainCover(tile.terrain), featureCover(tile.feature))
    }

    /** Vrai si la case bloque la ligne de vue (CRYSTAL, BLOCK, barrière, générateur). */
    fun blocksSight(tile: Tile?): Boolean {
        if (tile == null) return false
        if (tile.terrain == TerrainType.CRYSTAL || tile.terrain == TerrainType.BLOCK) return true
        return when (tile.feature) {
            is Barrier, is Generator -> true
            else -> false
        }
    }

    /**
     * Ligne de vue entre deux hexagones : les cases intermédiaires traversées par le segment ne doivent
     * pas bloquer la vue. Les bornes (tireur et cible) ne sont jamais considérées comme bloquantes.
     */
    fun hasLineOfSight(state: BattleState, from: Hex, to: Hex): Boolean {
        if (from == to) return true
        val line = from.lineTo(to)
        for (i in 1 until line.size - 1) {
            val h = line[i]
            if (h == from || h == to) continue
            if (blocksSight(state.battlefield.tile(h))) return false
        }
        return true
    }

    /** Vrai si un générateur actif du camp [side] couvre [hex] (rayon propre au générateur). */
    fun hasGeneratorSupport(state: BattleState, side: Side, hex: Hex): Boolean {
        for ((generatorHex, tile) in state.battlefield.tiles) {
            val feature = tile.feature
            if (feature is Generator && feature.active && feature.side == side) {
                if (generatorHex.distanceTo(hex) <= feature.radius) return true
            }
        }
        return false
    }

    /** Couvert directionnel d'une structure (sans élévation ni générateur). */
    fun structuralCover(state: BattleState, attackerPos: Hex, defenderPos: Hex): Int {
        val defenderDist = attackerPos.distanceTo(defenderPos)
        var best = 0
        for (n in defenderPos.neighbors()) {
            if (n == attackerPos) continue
            if (n.distanceTo(attackerPos) < defenderDist) {
                best = maxOf(best, tileCover(state.battlefield.tile(n)))
            }
        }
        return best
    }

    /**
     * Couvert directionnel du défenseur (valeur 0..3) contre une attaque venant de [attackerPos].
     *
     * On relève le couvert des voisins du défenseur plus proches de l'attaquant que ne l'est le
     * défenseur (la case de l'attaquant lui-même est exclue), +1 si le défenseur est en hauteur,
     * +1 si un générateur actif de son camp est à portée. Un tir ARC ignore le couvert (0).
     */
    fun cover(state: BattleState, attackerPos: Hex, defenderPos: Hex, defenderSide: Side, arc: Boolean): Int {
        if (arc) return 0
        val defenderDist = attackerPos.distanceTo(defenderPos)
        var best = 0
        for (n in defenderPos.neighbors()) {
            if (n == attackerPos) continue
            if (n.distanceTo(attackerPos) < defenderDist) {
                best = maxOf(best, tileCover(state.battlefield.tile(n)))
            }
        }
        var total = best
        if (elevation(state, defenderPos) > elevation(state, attackerPos)) total += 1
        if (hasGeneratorSupport(state, defenderSide, defenderPos)) total += 1
        return total.coerceAtMost(3)
    }
}
