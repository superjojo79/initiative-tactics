package io.github.superjojo79.initiative.engine.catalog

import io.github.superjojo79.initiative.engine.model.Hex
import io.github.superjojo79.initiative.engine.model.TerrainType
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test

/** Tests du générateur procédural de cartes. */
class MapGeneratorTest {

    @Test
    fun `meme graine et memes parametres produisent exactement la meme carte`() {
        MapTheme.entries.forEach { theme ->
            listOf(9 to 7, 12 to 9, 13 to 10).forEach { (width, height) ->
                val first = MapGenerator.generate(seed = 4242L, width = width, height = height, theme = theme)
                val second = MapGenerator.generate(seed = 4242L, width = width, height = height, theme = theme)
                assertThat(second).isEqualTo(first)
                assertThat(second.tiles).isEqualTo(first.tiles)
                // L'ordre d'insertion des tuiles est stable (ligne par ligne).
                assertThat(second.tiles.keys.toList()).isEqualTo(first.tiles.keys.toList())
            }
        }
    }

    @Test
    fun `des graines ou des themes differents changent la carte`() {
        val reference = MapGenerator.generate(seed = 7L, width = 12, height = 9, theme = MapTheme.ASTEROID)
        val otherSeed = MapGenerator.generate(seed = 8L, width = 12, height = 9, theme = MapTheme.ASTEROID)
        assertThat(otherSeed).isNotEqualTo(reference)
        MapTheme.entries.filter { it != MapTheme.ASTEROID }.forEach { theme ->
            val otherTheme = MapGenerator.generate(seed = 7L, width = 12, height = 9, theme = theme)
            assertThat(otherTheme).describedAs("thème $theme").isNotEqualTo(reference)
        }
        // Deux tailles différentes ne produisent pas la même grille.
        val small = MapGenerator.generate(seed = 7L, width = 9, height = 7, theme = MapTheme.ASTEROID)
        assertThat(small.tiles).hasSize(63)
        assertThat(small).isNotEqualTo(reference)
    }

    @Test
    fun `la carte respecte dimensions, bornes et absence d'element`() {
        listOf(9 to 7, 12 to 9, 13 to 10).forEach { (width, height) ->
            listOf(1L, 2L, 99L, -5L, Long.MAX_VALUE, Long.MIN_VALUE).forEach { seed ->
                MapTheme.entries.forEach { theme ->
                    val battlefield = MapGenerator.generate(seed, width, height, theme)
                    assertThat(battlefield.width).isEqualTo(width)
                    assertThat(battlefield.height).isEqualTo(height)
                    assertThat(battlefield.tiles).hasSize(width * height)
                    for (row in 0 until height) {
                        for (col in 0 until width) {
                            val hex = Hex.fromOffset(col, row)
                            val tile = battlefield.tile(hex)
                            assertThat(tile).describedAs("tuile $col,$row").isNotNull()
                            tile!!
                            assertThat(tile.elevation).describedAs("élévation $col,$row").isIn(0, 1)
                            assertThat(tile.feature).describedAs("élément $col,$row").isNull()
                            assertThat(tile.terrain).isNotEqualTo(TerrainType.VOID)
                            if (tile.terrain == TerrainType.CRYSTAL || tile.terrain == TerrainType.BLOCK ||
                                tile.terrain == TerrainType.PLASMA
                            ) {
                                assertThat(tile.elevation).describedAs("relief interdit sur ${tile.terrain}").isZero()
                            }
                        }
                    }
                    // Aucune tuile hors grille.
                    assertThat(battlefield.tiles.keys.all { hex ->
                        val offset = hex.toOffset()
                        offset.col in 0 until width && offset.row in 0 until height
                    }).isTrue()
                    assertThat(battlefield.tiles.keys.map { it.toOffset().col to it.toOffset().row }.toSet())
                        .hasSize(width * height)
                }
            }
        }
    }

    @Test
    fun `la colonne de gauche est toujours degagee pour le deploiement`() {
        listOf(9 to 7, 12 to 9, 13 to 10).forEach { (width, height) ->
            listOf(1L, 17L, 250L).forEach { seed ->
                MapTheme.entries.forEach { theme ->
                    val battlefield = MapGenerator.generate(seed, width, height, theme)
                    for (row in 0 until height) {
                        val tile = battlefield.tile(Hex.fromOffset(0, row))!!
                        assertThat(tile.terrain).describedAs("$theme $seed ligne $row").isEqualTo(TerrainType.PLAIN)
                        assertThat(tile.elevation).isZero()
                        assertThat(tile.feature).isNull()
                    }
                }
            }
        }
    }

    @Test
    fun `chaque theme respecte ses terrains et en exhibe les caracteristiques`() {
        val seeds = (1L..20L).toList()
        // Terrains autorisés par thème (liste blanche) : garantit l'identité visuelle de chaque thème.
        val allowed = mapOf(
            MapTheme.ASTEROID to setOf(TerrainType.PLAIN, TerrainType.CRYSTAL, TerrainType.BLOCK, TerrainType.DEBRIS, TerrainType.PLASMA),
            MapTheme.RUINS to setOf(TerrainType.PLAIN, TerrainType.CRYSTAL, TerrainType.BLOCK, TerrainType.DEBRIS),
            MapTheme.HIVE to setOf(TerrainType.PLAIN, TerrainType.BLOCK, TerrainType.DEBRIS, TerrainType.SPORES, TerrainType.PLASMA),
            MapTheme.REACTOR to setOf(TerrainType.PLAIN, TerrainType.CRYSTAL, TerrainType.BLOCK, TerrainType.DEBRIS, TerrainType.PLASMA),
            MapTheme.NEBULA to setOf(
                TerrainType.PLAIN, TerrainType.CRYSTAL, TerrainType.BLOCK, TerrainType.DEBRIS, TerrainType.SPORES, TerrainType.PLASMA,
            ),
        )
        // Terrains emblématiques devant apparaître au moins une fois sur l'ensemble des graines.
        val signature = mapOf(
            MapTheme.ASTEROID to setOf(TerrainType.DEBRIS),
            MapTheme.RUINS to setOf(TerrainType.DEBRIS, TerrainType.BLOCK),
            MapTheme.HIVE to setOf(TerrainType.SPORES),
            MapTheme.REACTOR to setOf(TerrainType.PLASMA),
            MapTheme.NEBULA to setOf(TerrainType.CRYSTAL, TerrainType.SPORES, TerrainType.DEBRIS),
        )
        MapTheme.entries.forEach { theme ->
            val seen = HashSet<TerrainType>()
            var hills = 0
            var plains = 0
            var total = 0
            seeds.forEach { seed ->
                val battlefield = MapGenerator.generate(seed, 12, 9, theme)
                battlefield.tiles.values.forEach { tile ->
                    assertThat(allowed.getValue(theme)).describedAs("thème $theme : ${tile.terrain}").contains(tile.terrain)
                    seen.add(tile.terrain)
                    if (tile.elevation == 1) hills++
                    if (tile.terrain == TerrainType.PLAIN) plains++
                    total++
                }
            }
            assertThat(seen).describedAs("thème $theme").containsAll(signature.getValue(theme))
            assertThat(seen).contains(TerrainType.PLAIN)
            assertThat(hills).describedAs("relief du thème $theme").isPositive()
            // La carte reste largement ouverte : au moins un quart de cases PLAIN en moyenne.
            assertThat(plains * 2).describedAs("ouverture du thème $theme").isGreaterThanOrEqualTo(total / 2)
        }
        // Thèmes sans certains terrains : identités exclusives.
        seeds.forEach { seed ->
            assertThat(MapGenerator.generate(seed, 12, 9, MapTheme.ASTEROID).tiles.values.map { it.terrain })
                .doesNotContain(TerrainType.SPORES)
            assertThat(MapGenerator.generate(seed, 12, 9, MapTheme.RUINS).tiles.values.map { it.terrain })
                .doesNotContain(TerrainType.SPORES, TerrainType.PLASMA)
            assertThat(MapGenerator.generate(seed, 12, 9, MapTheme.HIVE).tiles.values.map { it.terrain })
                .doesNotContain(TerrainType.CRYSTAL)
            assertThat(MapGenerator.generate(seed, 12, 9, MapTheme.REACTOR).tiles.values.map { it.terrain })
                .doesNotContain(TerrainType.SPORES)
            // Le thème Nébuleuse mêle spores, cristaux et plasma.
            assertThat(MapGenerator.generate(seed, 12, 9, MapTheme.NEBULA).tiles.values.map { it.terrain })
                .doesNotContain(TerrainType.VOID)
        }
    }

    @Test
    fun `les cartes generees restent connectees entre les zones de deploiement`() {
        // Déploiements d'escarmouche (11 × 9) : deux colonnes à gauche pour le joueur, deux à droite pour l'ennemi.
        val deployments = listOf(
            Hex.fromOffset(0, 3), Hex.fromOffset(0, 5), Hex.fromOffset(1, 4), Hex.fromOffset(1, 6),
            Hex.fromOffset(10, 3), Hex.fromOffset(10, 5), Hex.fromOffset(9, 4), Hex.fromOffset(9, 6),
        )
        for (seed in 1L..40L) {
            MapTheme.entries.forEach { theme ->
                val battlefield = MapGenerator.generate(seed, width = 11, height = 9, theme = theme)
                // Comme l'escarmouche : les cases de déploiement sont dégagées avant le combat.
                val terrain = HashMap<Hex, TerrainType>()
                battlefield.tiles.forEach { (hex, tile) -> terrain[hex] = tile.terrain }
                deployments.forEach { terrain[it] = TerrainType.PLAIN }
                val depart = deployments.first()
                assertThat(open(terrain.getValue(depart))).describedAs("départ ouvert").isTrue()
                // Parcours en largeur sur les cases franchissables.
                val visited = HashSet<Hex>()
                val queue = ArrayDeque<Hex>()
                visited.add(depart)
                queue.add(depart)
                while (queue.isNotEmpty()) {
                    val current = queue.removeFirst()
                    for (direction in 0 until 6) {
                        val next = current.neighbor(direction)
                        val type = terrain[next] ?: continue
                        if (next !in visited && open(type)) {
                            visited.add(next)
                            queue.add(next)
                        }
                    }
                }
                deployments.forEach { cell ->
                    assertThat(visited).describedAs("graine $seed thème $theme : case $cell joignable").contains(cell)
                }
                val openCount = terrain.values.count { open(it) }
                assertThat(visited.size).describedAs("graine $seed thème $theme : toutes les cases ouvertes joignables")
                    .isEqualTo(openCount)
            }
        }
    }

    /** Terrain franchissable (tout sauf cristaux et blocs ; le plasma est traversable). */
    private fun open(terrain: TerrainType): Boolean =
        terrain != TerrainType.CRYSTAL && terrain != TerrainType.BLOCK && terrain != TerrainType.VOID

    @Test
    fun `une carte minimale 4x4 est generee`() {
        val battlefield = MapGenerator.generate(seed = 3L, width = 4, height = 4, theme = MapTheme.RUINS)
        assertThat(battlefield.tiles).hasSize(16)
        assertThat(battlefield.tiles.values.all { it.feature == null }).isTrue()
        // Même sur une carte minuscule, la colonne de gauche reste dégagée.
        (0 until 4).forEach { row ->
            assertThat(battlefield.tile(Hex.fromOffset(0, row))!!.terrain).isEqualTo(TerrainType.PLAIN)
        }
    }

    @Test
    fun `des dimensions trop petites sont refusees`() {
        assertThatThrownBy { MapGenerator.generate(1L, 3, 8, MapTheme.ASTEROID) }
            .isInstanceOf(IllegalArgumentException::class.java)
        assertThatThrownBy { MapGenerator.generate(1L, 8, 3, MapTheme.ASTEROID) }
            .isInstanceOf(IllegalArgumentException::class.java)
        assertThatThrownBy { MapGenerator.generate(1L, 0, 0, MapTheme.RUINS) }
            .isInstanceOf(IllegalArgumentException::class.java)
    }
}
