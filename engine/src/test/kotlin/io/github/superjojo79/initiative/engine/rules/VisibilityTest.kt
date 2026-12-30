package io.github.superjojo79.initiative.engine.rules

import io.github.superjojo79.initiative.engine.model.Barrier
import io.github.superjojo79.initiative.engine.model.Beacon
import io.github.superjojo79.initiative.engine.model.Bridge
import io.github.superjojo79.initiative.engine.model.Console
import io.github.superjojo79.initiative.engine.model.ConsoleEffect
import io.github.superjojo79.initiative.engine.model.Explosive
import io.github.superjojo79.initiative.engine.model.Generator
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.model.TerrainType
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class VisibilityTest {

    @Test
    fun `couvert de terrain`() {
        assertThat(Visibility.terrainCover(TerrainType.DEBRIS)).isEqualTo(1)
        assertThat(Visibility.terrainCover(TerrainType.SPORES)).isEqualTo(1)
        assertThat(Visibility.terrainCover(TerrainType.PLAIN)).isEqualTo(0)
        assertThat(Visibility.terrainCover(TerrainType.PLASMA)).isEqualTo(0)
    }

    @Test
    fun `couvert des elements`() {
        assertThat(Visibility.featureCover(Explosive(1))).isEqualTo(1)
        assertThat(Visibility.featureCover(Console(2, effect = ConsoleEffect.TOGGLE_BRIDGE))).isEqualTo(1)
        assertThat(Visibility.featureCover(Barrier(3))).isEqualTo(1)
        assertThat(Visibility.featureCover(Beacon(4))).isEqualTo(0)
        assertThat(Visibility.featureCover(null)).isEqualTo(0)
    }

    @Test
    fun `couvert de case sans cumul`() {
        assertThat(Visibility.tileCover(null)).isEqualTo(0)
        assertThat(Visibility.tileCover(Fx.tile(TerrainType.DEBRIS, feature = Explosive(1)))).isEqualTo(1)
        assertThat(Visibility.tileCover(Fx.tile(TerrainType.PLAIN, feature = Explosive(1)))).isEqualTo(1)
        assertThat(Visibility.tileCover(Fx.tile(TerrainType.SPORES))).isEqualTo(1)
    }

    @Test
    fun `blocage de la vue par terrain et elements`() {
        assertThat(Visibility.blocksSight(null)).isFalse()
        assertThat(Visibility.blocksSight(Fx.tile(TerrainType.PLAIN))).isFalse()
        assertThat(Visibility.blocksSight(Fx.tile(TerrainType.DEBRIS))).isFalse()
        assertThat(Visibility.blocksSight(Fx.tile(TerrainType.CRYSTAL))).isTrue()
        assertThat(Visibility.blocksSight(Fx.tile(TerrainType.BLOCK))).isTrue()
        assertThat(Visibility.blocksSight(Fx.tile(feature = Barrier(1)))).isTrue()
        assertThat(Visibility.blocksSight(Fx.tile(feature = Generator(1)))).isTrue()
        assertThat(Visibility.blocksSight(Fx.tile(feature = Explosive(1)))).isFalse()
        assertThat(Visibility.blocksSight(Fx.tile(feature = Bridge(1)))).isFalse()
    }

    @Test
    fun `ligne de vue degagee et bloquee`() {
        val state = Fx.state(battlefield = Fx.field(Fx.row(2) to Fx.tile(TerrainType.CRYSTAL)))
        assertThat(Visibility.hasLineOfSight(state, Fx.row(0), Fx.row(0))).isTrue()
        assertThat(Visibility.hasLineOfSight(state, Fx.row(0), Fx.row(4))).isFalse()
        assertThat(Visibility.hasLineOfSight(state, Fx.row(3), Fx.row(6))).isTrue()
    }

    @Test
    fun `les bornes ne bloquent pas la vue`() {
        val state = Fx.state(
            battlefield = Fx.field(
                Fx.row(0) to Fx.tile(TerrainType.CRYSTAL),
                Fx.row(3) to Fx.tile(TerrainType.BLOCK),
            ),
        )
        assertThat(Visibility.hasLineOfSight(state, Fx.row(0), Fx.row(3))).isTrue()
    }

    @Test
    fun `elevation hors carte`() {
        val state = Fx.state(battlefield = Fx.field(Fx.row(1) to Fx.tile(elevation = 1)))
        assertThat(Visibility.elevation(state, Fx.row(1))).isEqualTo(1)
        assertThat(Visibility.elevation(state, Fx.row(2))).isEqualTo(0)
        assertThat(Visibility.elevation(state, Fx.row(99))).isEqualTo(0)
    }

    @Test
    fun `support de generateur actif dans le rayon`() {
        val state = Fx.state(
            battlefield = Fx.field(
                Fx.row(2) to Fx.tile(feature = Generator(1, side = Side.PLAYER, active = true, radius = 2)),
                Fx.row(6) to Fx.tile(feature = Generator(2, side = Side.PLAYER, active = false, radius = 2)),
                Fx.row(8) to Fx.tile(feature = Generator(3, side = Side.ENEMY, active = true, radius = 2)),
            ),
        )
        assertThat(Visibility.hasGeneratorSupport(state, Side.PLAYER, Fx.row(3))).isTrue()
        // Rayon 2 : la limite inclut la distance exactement égale au rayon.
        assertThat(Visibility.hasGeneratorSupport(state, Side.PLAYER, Fx.row(0))).isTrue()
        // Hors rayon du générateur joueur actif (distance 4) et du générateur inactif en 6.
        assertThat(Visibility.hasGeneratorSupport(state, Side.PLAYER, Fx.row(7))).isFalse()
        assertThat(Visibility.hasGeneratorSupport(state, Side.PLAYER, Fx.row(6))).isFalse()
        assertThat(Visibility.hasGeneratorSupport(state, Side.PLAYER, Fx.row(9))).isFalse()
        assertThat(Visibility.hasGeneratorSupport(state, Side.ENEMY, Fx.row(9))).isTrue()
    }

    @Test
    fun `couvert directionnel donne par un debris voisin`() {
        val state = Fx.state(
            battlefield = Fx.field(
                Fx.row(2) to Fx.tile(TerrainType.DEBRIS),
                Fx.row(5) to Fx.tile(TerrainType.DEBRIS),
            ),
        )
        // Attaquant en 4, défenseur en 1 : seul le voisin 2 est plus proche de l'attaquant.
        assertThat(Visibility.cover(state, Fx.row(4), Fx.row(1), Side.PLAYER, arc = false)).isEqualTo(1)
        // Le débris en 5 est derrière le défenseur : aucun couvert.
        assertThat(Visibility.cover(state, Fx.row(6), Fx.row(3), Side.PLAYER, arc = false)).isEqualTo(0)
        // Un tir en cloche ignore le couvert.
        assertThat(Visibility.cover(state, Fx.row(4), Fx.row(1), Side.PLAYER, arc = true)).isEqualTo(0)
        // Couvert structurel (sans élévation ni générateur).
        assertThat(Visibility.structuralCover(state, Fx.row(4), Fx.row(1))).isEqualTo(1)
        assertThat(Visibility.structuralCover(state, Fx.row(4), Fx.row(3))).isEqualTo(0)
    }

    @Test
    fun `bonus de hauteur et de generateur plafonnes a 3`() {
        val state = Fx.state(
            battlefield = Fx.field(
                Fx.row(1) to Fx.tile(elevation = 1),
                Fx.row(2) to Fx.tile(TerrainType.DEBRIS),
                Fx.row(0) to Fx.tile(feature = Generator(1, side = Side.PLAYER, active = true, radius = 2)),
            ),
        )
        // 1 (débris) + 1 (hauteur) + 1 (générateur) = 3.
        assertThat(Visibility.cover(state, Fx.row(4), Fx.row(1), Side.PLAYER, arc = false)).isEqualTo(3)
        // Générateur ennemi : pas de bonus pour le joueur.
        assertThat(Visibility.cover(state, Fx.row(4), Fx.row(1), Side.ENEMY, arc = false)).isEqualTo(2)
    }

    @Test
    fun `defenseur plus bas que l attaquant ne gagne pas de couvert de hauteur`() {
        val state = Fx.state(
            battlefield = Fx.field(
                Fx.row(4) to Fx.tile(elevation = 1),
            ),
        )
        assertThat(Visibility.cover(state, Fx.row(4), Fx.row(1), Side.PLAYER, arc = false)).isEqualTo(0)
    }
}
