package io.github.superjojo79.initiative.engine.rules

import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.engine.model.Bridge
import io.github.superjojo79.initiative.engine.model.Feature
import io.github.superjojo79.initiative.engine.model.Hex
import io.github.superjojo79.initiative.engine.model.StatusType
import io.github.superjojo79.initiative.engine.model.TerrainType
import io.github.superjojo79.initiative.engine.model.Tile
import io.github.superjojo79.initiative.engine.model.UnitState
import io.github.superjojo79.initiative.engine.model.UnitTrait
import java.util.PriorityQueue

/**
 * Règles de déplacement : coûts de terrain, obstacles, ponts et calcul de chemin le moins coûteux.
 *
 * Choix d'interprétation :
 * - tous les éléments posés sur une case sont infranchissables, à l'exception des ponts (traversables
 *   seulement s'ils sont actifs, sur du vide) et des balises (décor traversable) ;
 * - une case occupée par une unité vivante est infranchissable (y compris ennemie) ;
 * - le trait CLIMBER ignore le surcoût de terrain (DEBRIS) et les dégâts de plasma ; le surcoût de
 *   dénivelé reste dû (GDD §3.4 : « Élévation ... +1 mouvement », sans exception).
 */
internal object Movement {

    /** Vrai si l'élément posé sur la case empêche d'y pénétrer. */
    fun featureBlocks(feature: Feature?): Boolean = when (feature) {
        null -> false
        is Bridge -> !feature.active
        is io.github.superjojo79.initiative.engine.model.Beacon -> false
        else -> true
    }

    /** Vrai si la case peut être occupée (terrain franchissable, élément compatible, pas d'unité). */
    fun isPassable(state: BattleState, tile: Tile?, feature: Feature?, occupied: Boolean): Boolean {
        if (tile == null || occupied) return false
        return when (tile.terrain) {
            TerrainType.CRYSTAL, TerrainType.BLOCK -> false
            TerrainType.VOID -> feature is Bridge && feature.active
            else -> !featureBlocks(feature)
        }
    }

    /** Coût d'entrée sur une case de terrain (hors surcoût de dénivelé et de spores). */
    fun terrainCost(terrain: TerrainType): Int = when (terrain) {
        TerrainType.DEBRIS -> 2
        else -> 1
    }

    /** Coût pour pénétrer sur [to] depuis [from] (1 minimum). */
    fun stepCost(unit: UnitState, from: Tile?, to: Tile): Int {
        val base = if (unit.hasTrait(UnitTrait.CLIMBER)) 1 else terrainCost(to.terrain)
        val climb = if (to.elevation > (from?.elevation ?: 0)) 1 else 0
        return (base + climb).coerceAtLeast(1)
    }

    /** Budget de déplacement de l'unité pour un pas d'activation (1 PA), modifié par SLOWED. */
    fun moveBudget(unit: UnitState): Int =
        (unit.move - if (unit.status(StatusType.SLOWED) > 0) 1 else 0).coerceAtLeast(0)

    /** Vrai si la case est occupée par une unité vivante. */
    private fun occupied(state: BattleState, hex: Hex): Boolean = state.unitAt(hex) != null

    /** Vrai si l'unité peut pénétrer sur [hex]. */
    fun canEnter(state: BattleState, unit: UnitState, hex: Hex): Boolean {
        val tile = state.battlefield.tile(hex) ?: return false
        return isPassable(state, tile, tile.feature, occupied(state, hex))
    }

    /** Hexagones atteignables avec un budget [budget], avec leur coût minimal. */
    fun reachable(state: BattleState, unit: UnitState, budget: Int, start: Hex = unit.pos): Map<Hex, Int> {
        val result = LinkedHashMap<Hex, Int>()
        if (budget <= 0) return result
        val best = HashMap<Hex, Int>()
        val queue = PriorityQueue<Pair<Hex, Int>>(compareBy { it.second })
        queue.add(start to 0)
        best[start] = 0
        while (queue.isNotEmpty()) {
            val (current, costHere) = queue.poll() ?: break
            if (costHere > (best[current] ?: Int.MAX_VALUE)) continue
            if (current != start) result[current] = costHere
            val fromTile = state.battlefield.tile(current)
            for (n in current.neighbors()) {
                val tile = state.battlefield.tile(n) ?: continue
                if (!isPassable(state, tile, tile.feature, occupied(state, n))) continue
                val next = costHere + stepCost(unit, fromTile, tile)
                if (next > budget) continue
                if (next < (best[n] ?: Int.MAX_VALUE)) {
                    best[n] = next
                    queue.add(n to next)
                }
            }
        }
        return result
    }

    /** Hexagones atteignables en 1 PA. */
    fun movementRange(state: BattleState, unit: UnitState): Map<Hex, Int> =
        reachable(state, unit, moveBudget(unit))

    /** Chemin le moins coûteux vers [destination] (bornes incluses, budget = mouvement), ou null. */
    fun pathTo(state: BattleState, unit: UnitState, destination: Hex, maxCost: Int = moveBudget(unit)): List<Hex>? {
        if (destination == unit.pos) return listOf(unit.pos)
        if (maxCost <= 0) return null
        val targetTile = state.battlefield.tile(destination) ?: return null
        if (!isPassable(state, targetTile, targetTile.feature, occupied(state, destination))) return null
        val best = HashMap<Hex, Int>()
        val previous = HashMap<Hex, Hex>()
        val queue = PriorityQueue<Pair<Hex, Int>>(compareBy { it.second })
        best[unit.pos] = 0
        queue.add(unit.pos to 0)
        while (queue.isNotEmpty()) {
            val (current, costHere) = queue.poll() ?: break
            if (costHere > (best[current] ?: Int.MAX_VALUE)) continue
            if (current == destination) {
                val path = ArrayList<Hex>()
                var c: Hex? = destination
                while (c != null) {
                    path.add(c)
                    c = previous[c]
                }
                path.reverse()
                return path
            }
            val fromTile = state.battlefield.tile(current)
            for (n in current.neighbors()) {
                val tile = state.battlefield.tile(n) ?: continue
                if (!isPassable(state, tile, tile.feature, occupied(state, n))) continue
                val next = costHere + stepCost(unit, fromTile, tile)
                if (next > maxCost) continue
                if (next < (best[n] ?: Int.MAX_VALUE)) {
                    best[n] = next
                    previous[n] = current
                    queue.add(n to next)
                }
            }
        }
        return null
    }

    /** Coût du chemin vers [destination] (null si inaccessible dans le budget). */
    fun pathCost(state: BattleState, unit: UnitState, destination: Hex, maxCost: Int = moveBudget(unit)): Int? {
        val path = pathTo(state, unit, destination, maxCost) ?: return null
        var total = 0
        for (i in 1 until path.size) {
            val fromTile = state.battlefield.tile(path[i - 1])
            val toTile = state.battlefield.tile(path[i]) ?: continue
            total += stepCost(unit, fromTile, toTile)
        }
        return total
    }
}
