package io.github.superjojo79.initiative.engine.catalog

import io.github.superjojo79.initiative.engine.model.Battlefield
import io.github.superjojo79.initiative.engine.model.Hex
import io.github.superjojo79.initiative.engine.model.TerrainType
import io.github.superjojo79.initiative.engine.model.Tile
import kotlin.math.abs

/**
 * Générateur procédural de champs de bataille.
 *
 * Le résultat ne dépend que de `(seed, width, height, theme)` : aucune source d'aléa externe n'est utilisée.
 * La carte produite ne contient aucun élément interactif (tous les `Tile.feature` sont nuls) ; les missions et
 * les escarmouches en ajoutent ensuite. Quelques colonnes à gauche sont toujours dégagées (zones de
 * déploiement), les obstacles restent clairsemés pour garantir une carte jouable.
 */
object MapGenerator {

    /**
     * Génère un champ de bataille reproductible de [width] × [height] cases (grille offset « odd-r »),
     * thème [theme], avec une élévation de 0 ou 1. Mêmes entrées → même carte.
     */
    fun generate(seed: Long, width: Int, height: Int, theme: MapTheme): Battlefield {
        require(width >= MIN_SIZE && height >= MIN_SIZE) { "Dimensions de carte insuffisantes : ${width}x$height" }
        val profile = profileOf(theme)
        // Le thème est mélangé à la graine pour que deux thèmes diffèrent même à graine égale.
        val rng = SplitMix64(seed xor (theme.ordinal.toLong() * MIX_CONSTANT))
        val clearCols = (width * profile.clearPercent / 100).coerceIn(1, width - 1)

        val cells = ArrayList<Offset>(width * height)
        for (row in 0 until height) {
            for (col in 0 until width) {
                cells.add(Offset(col, row))
            }
        }

        // 1. Terrain de base, pondéré par thème ; les bords et la zone de déploiement sont plus dégagés.
        val terrain = HashMap<Hex, TerrainType>(width * height)
        for (cell in cells) {
            val hex = cell.toHex()
            var chosen = TerrainType.PLAIN
            if (cell.col >= clearCols) {
                val roll = rng.nextDouble() * edgeDensityFactor(cell.row, height)
                var cumulative = 0.0
                for ((type, probability) in profile.terrain) {
                    cumulative += probability
                    if (roll < cumulative) {
                        chosen = type
                        break
                    }
                }
            }
            terrain[hex] = chosen
        }

        // 2. Relief : quelques plaques d'élévation 1 sur terrain traversable, par marche aléatoire.
        val hillBudget = cells.size * profile.hillPercent / 100
        val hills = HashMap<Hex, Int>(hillBudget)
        var planted = 0
        var attempts = 0
        while (planted < hillBudget && attempts < hillBudget * 8 + 8) {
            attempts++
            val start = cells[rng.nextInt(cells.size)]
            if (start.col < clearCols) continue
            var hex = start.toHex()
            val length = 1 + rng.nextInt(3)
            for (step in 0 until length) {
                if (planted >= hillBudget) break
                val type = terrain[hex] ?: break
                if (type == TerrainType.CRYSTAL || type == TerrainType.BLOCK || type == TerrainType.PLASMA) break
                if (hex !in hills) {
                    hills[hex] = 1
                    planted++
                }
                val next = hex.neighbor(rng.nextInt(6))
                val nextOffset = next.toOffset()
                if (nextOffset.col !in 0 until width || nextOffset.row !in 0 until height) break
                if (nextOffset.col < clearCols) break
                hex = next
            }
        }

        // 2 bis. Connectivité : les poches ouvertes isolées sont reliées par un couloir dégagé.
        ensureConnectivity(terrain, hills, width, height)

        // 3. Assemblage des tuiles (aucun élément, ordre stable ligne par ligne).
        val tiles = LinkedHashMap<Hex, Tile>(width * height)
        for (cell in cells) {
            val hex = cell.toHex()
            val type = terrain.getValue(hex)
            val elevation = if (isElevatable(type)) hills[hex] ?: 0 else 0
            tiles[hex] = Tile(terrain = type, elevation = elevation, feature = null)
        }
        return Battlefield(width = width, height = height, tiles = tiles)
    }

    /** Taille minimale acceptée pour une carte générée. */
    private const val MIN_SIZE: Int = 4

    /** Constante de mélange (nombre d'or 64 bits) pour décorréler thème et graine. */
    private const val MIX_CONSTANT: Long = -0x61c8864680b583ebL

    /** Coordonnée offset interne. */
    private data class Offset(val col: Int, val row: Int) {
        fun toHex(): Hex = Hex.fromOffset(col, row)
    }

    /** Réglages d'un thème de carte : colonnes dégagées, densité de relief et probabilités de terrain. */
    private class ThemeProfile(
        val clearPercent: Int,
        val hillPercent: Int,
        val terrain: List<Pair<TerrainType, Double>>,
    )

    /** Profils des cinq thèmes ; chaque ensemble de probabilités est très inférieur à 1 (carte ouverte). */
    private fun profileOf(theme: MapTheme): ThemeProfile = when (theme) {
        MapTheme.ASTEROID -> ThemeProfile(
            clearPercent = 26,
            hillPercent = 14,
            terrain = listOf(
                TerrainType.CRYSTAL to 0.05,
                TerrainType.BLOCK to 0.03,
                TerrainType.DEBRIS to 0.07,
                TerrainType.PLASMA to 0.015,
            ),
        )
        MapTheme.RUINS -> ThemeProfile(
            clearPercent = 28,
            hillPercent = 10,
            terrain = listOf(
                TerrainType.CRYSTAL to 0.03,
                TerrainType.BLOCK to 0.08,
                TerrainType.DEBRIS to 0.10,
            ),
        )
        MapTheme.HIVE -> ThemeProfile(
            clearPercent = 26,
            hillPercent = 12,
            terrain = listOf(
                TerrainType.BLOCK to 0.015,
                TerrainType.DEBRIS to 0.02,
                TerrainType.SPORES to 0.12,
                TerrainType.PLASMA to 0.02,
            ),
        )
        MapTheme.REACTOR -> ThemeProfile(
            clearPercent = 30,
            hillPercent = 8,
            terrain = listOf(
                TerrainType.CRYSTAL to 0.02,
                TerrainType.BLOCK to 0.05,
                TerrainType.DEBRIS to 0.06,
                TerrainType.PLASMA to 0.06,
            ),
        )
        MapTheme.NEBULA -> ThemeProfile(
            clearPercent = 28,
            hillPercent = 7,
            terrain = listOf(
                TerrainType.CRYSTAL to 0.07,
                TerrainType.BLOCK to 0.02,
                TerrainType.DEBRIS to 0.05,
                TerrainType.SPORES to 0.04,
                TerrainType.PLASMA to 0.02,
            ),
        )
    }

    /**
     * Garantit que toutes les cases franchissables de la carte sont joignables depuis la case (0, 0),
     * toujours dégagée. Chaque poche isolée est reliée à la zone atteignable par le plus court chemin
     * à travers la grille (terrains bloquants compris), dont les cases bloquantes deviennent PLAIN.
     * Parcours en largeur et ordre des voisins fixes : le résultat reste déterministe.
     */
    private fun ensureConnectivity(
        terrain: MutableMap<Hex, TerrainType>,
        hills: MutableMap<Hex, Int>,
        width: Int,
        height: Int,
    ) {
        val ordered = ArrayList<Hex>(width * height)
        for (row in 0 until height) {
            for (col in 0 until width) {
                ordered.add(Hex.fromOffset(col, row))
            }
        }
        val origin = Hex.fromOffset(0, 0)
        while (true) {
            val reachable = floodOpen(terrain, origin, width, height)
            val orphan = ordered.firstOrNull { isWalkable(terrain.getValue(it)) && it !in reachable } ?: return
            // Plus court chemin (en pas) de la poche vers n'importe quelle case atteignable, à travers tout.
            val previous = HashMap<Hex, Hex>()
            val queue = ArrayDeque<Hex>()
            previous[orphan] = orphan
            queue.add(orphan)
            var target: Hex? = null
            while (queue.isNotEmpty() && target == null) {
                val current = queue.removeFirst()
                for (neighbor in current.neighbors()) {
                    val offset = neighbor.toOffset()
                    if (offset.col !in 0 until width || offset.row !in 0 until height) continue
                    if (neighbor in previous) continue
                    previous[neighbor] = current
                    if (neighbor in reachable) {
                        target = neighbor
                        break
                    }
                    queue.add(neighbor)
                }
            }
            var cursor = target ?: return
            while (cursor != orphan) {
                if (!isWalkable(terrain.getValue(cursor))) {
                    terrain[cursor] = TerrainType.PLAIN
                    hills.remove(cursor)
                }
                cursor = previous.getValue(cursor)
            }
        }
    }

    /** Ensemble des cases franchissables joignables depuis [origin] (parcours en largeur). */
    private fun floodOpen(
        terrain: Map<Hex, TerrainType>,
        origin: Hex,
        width: Int,
        height: Int,
    ): Set<Hex> {
        val visited = HashSet<Hex>()
        if (!isWalkable(terrain.getValue(origin))) return visited
        val queue = ArrayDeque<Hex>()
        visited.add(origin)
        queue.add(origin)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            for (neighbor in current.neighbors()) {
                val offset = neighbor.toOffset()
                if (offset.col !in 0 until width || offset.row !in 0 until height) continue
                if (neighbor !in visited && isWalkable(terrain.getValue(neighbor))) {
                    visited.add(neighbor)
                    queue.add(neighbor)
                }
            }
        }
        return visited
    }

    /** Terrain franchissable : tout sauf les cristaux, les blocs et le vide (le plasma est un danger traversable). */
    private fun isWalkable(type: TerrainType): Boolean =
        type != TerrainType.CRYSTAL && type != TerrainType.BLOCK && type != TerrainType.VOID

    /** Seuls le régolithe, les débris et les spores portent une élévation. */
    private fun isElevatable(type: TerrainType): Boolean =
        type == TerrainType.PLAIN || type == TerrainType.DEBRIS || type == TerrainType.SPORES

    /** Densité relative d'obstacles selon la rangée : 1 au centre, environ 0,55 sur les bords. */
    private fun edgeDensityFactor(row: Int, height: Int): Double {
        if (height <= 1) return 1.0
        val center = (height - 1) / 2.0
        val normalized = abs(row - center) / center
        return 1.0 - 0.45 * normalized
    }

    /** Générateur pseudo-aléatoire SplitMix64 déterministe (implémentation autonome, sans dépendance JDK). */
    private class SplitMix64(private var state: Long) {

        fun nextLong(): Long {
            state += -0x61c8864680b583ebL
            var z = state
            z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
            z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
            return z xor (z ushr 31)
        }

        /** Entier non signé dans `[0, bound)`. */
        fun nextInt(bound: Int): Int {
            require(bound > 0) { "Borne invalide : $bound" }
            return ((nextLong() ushr 1) % bound).toInt()
        }

        /** Flottant dans `[0, 1)`. */
        fun nextDouble(): Double = (nextLong() ushr 11) * (1.0 / (1L shl 53))
    }
}
