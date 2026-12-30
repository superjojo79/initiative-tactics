package io.github.superjojo79.initiative.engine.rules

import io.github.superjojo79.initiative.engine.model.Beacon
import io.github.superjojo79.initiative.engine.model.Bridge
import io.github.superjojo79.initiative.engine.model.Explosive
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.model.StatusType
import io.github.superjojo79.initiative.engine.model.TerrainType
import io.github.superjojo79.initiative.engine.model.UnitTrait
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class MovementTest {

    private val player = Fx.unit(1, Side.PLAYER, Fx.row(0), move = 3)

    @Test
    fun `couts de terrain`() {
        assertThat(Movement.terrainCost(TerrainType.PLAIN)).isEqualTo(1)
        assertThat(Movement.terrainCost(TerrainType.DEBRIS)).isEqualTo(2)
        assertThat(Movement.terrainCost(TerrainType.SPORES)).isEqualTo(1)
    }

    @Test
    fun `elements bloquants`() {
        assertThat(Movement.featureBlocks(null)).isFalse()
        assertThat(Movement.featureBlocks(Beacon(1))).isFalse()
        assertThat(Movement.featureBlocks(Bridge(1, active = false))).isTrue()
        assertThat(Movement.featureBlocks(Bridge(1, active = true))).isFalse()
        assertThat(Movement.featureBlocks(Explosive(1))).isTrue()
    }

    @Test
    fun `franchissabilite selon terrain element et occupation`() {
        val plain = Fx.tile(TerrainType.PLAIN)
        assertThat(Movement.isPassable(Fx.state(), null, null, false)).isFalse()
        assertThat(Movement.isPassable(Fx.state(), plain, null, false)).isTrue()
        assertThat(Movement.isPassable(Fx.state(), plain, null, true)).isFalse()
        assertThat(Movement.isPassable(Fx.state(), Fx.tile(TerrainType.CRYSTAL), null, false)).isFalse()
        assertThat(Movement.isPassable(Fx.state(), Fx.tile(TerrainType.BLOCK), null, false)).isFalse()
        assertThat(Movement.isPassable(Fx.state(), Fx.tile(TerrainType.VOID), null, false)).isFalse()
        assertThat(Movement.isPassable(Fx.state(), Fx.tile(TerrainType.VOID), Bridge(1, active = false), false)).isFalse()
        assertThat(Movement.isPassable(Fx.state(), Fx.tile(TerrainType.VOID), Bridge(1, active = true), false)).isTrue()
        assertThat(Movement.isPassable(Fx.state(), Fx.tile(TerrainType.PLAIN), Explosive(1), false)).isFalse()
    }

    @Test
    fun `couts de deplacement - debris et denivele`() {
        val from = Fx.tile(TerrainType.PLAIN, elevation = 0)
        assertThat(Movement.stepCost(player, from, Fx.tile(TerrainType.PLAIN))).isEqualTo(1)
        assertThat(Movement.stepCost(player, from, Fx.tile(TerrainType.DEBRIS))).isEqualTo(2)
        assertThat(Movement.stepCost(player, from, Fx.tile(TerrainType.SPORES))).isEqualTo(1)
        assertThat(Movement.stepCost(player, from, Fx.tile(TerrainType.PLAIN, elevation = 1))).isEqualTo(2)
        assertThat(Movement.stepCost(player, Fx.tile(TerrainType.PLAIN, elevation = 1), Fx.tile(TerrainType.PLAIN, elevation = 0))).isEqualTo(1)
        assertThat(Movement.stepCost(player, null, Fx.tile(TerrainType.PLAIN))).isEqualTo(1)
    }

    @Test
    fun `le grimpeur ignore les surcouts`() {
        val climber = player.copy(traits = setOf(UnitTrait.CLIMBER))
        val from = Fx.tile(TerrainType.PLAIN, elevation = 0)
        // Le grimpeur ignore le surcoût de terrain (DEBRIS), mais pas le dénivelé (GDD §3.4).
        assertThat(Movement.stepCost(climber, from, Fx.tile(TerrainType.DEBRIS))).isEqualTo(1)
        assertThat(Movement.stepCost(climber, from, Fx.tile(TerrainType.SPORES))).isEqualTo(1)
        assertThat(Movement.stepCost(climber, from, Fx.tile(TerrainType.PLAIN, elevation = 1))).isEqualTo(2)
    }

    @Test
    fun `budget de deplacement et ralentissement`() {
        assertThat(Movement.moveBudget(player)).isEqualTo(3)
        assertThat(Movement.moveBudget(player.copy(statuses = mapOf(StatusType.SLOWED to 1)))).isEqualTo(2)
        assertThat(Movement.moveBudget(player.copy(move = 1, statuses = mapOf(StatusType.SLOWED to 1)))).isEqualTo(0)
    }

    @Test
    fun `franchissement d une case hors carte ou occupee`() {
        val other = Fx.unit(2, Side.ENEMY, Fx.row(1))
        val state = Fx.state(player, other)
        assertThat(Movement.canEnter(state, player, Fx.row(1))).isFalse()
        assertThat(Movement.canEnter(state, player, Fx.row(99))).isFalse()
        assertThat(Movement.canEnter(state, player, Fx.row(2))).isTrue()
    }

    @Test
    fun `portee de deplacement couteuse et vide`() {
        val state = Fx.state(
            player,
            battlefield = Fx.field(
                Fx.row(1) to Fx.tile(TerrainType.DEBRIS),
                Fx.row(2) to Fx.tile(TerrainType.PLAIN),
                Fx.row(3) to Fx.tile(TerrainType.PLAIN),
            ),
        )
        val reach = Movement.movementRange(state, player)
        assertThat(reach).doesNotContainKey(player.pos)
        assertThat(reach[Fx.row(1)]).isEqualTo(2)
        assertThat(reach[Fx.row(2)]).isEqualTo(3)
        assertThat(reach).doesNotContainKey(Fx.row(4))
        assertThat(Movement.movementRange(state, player.copy(move = 0))).isEmpty()
    }

    @Test
    fun `chemin le moins couteux et cas limites`() {
        val state = Fx.state(
            player,
            battlefield = Fx.field(
                Fx.row(1) to Fx.tile(TerrainType.DEBRIS),
                Fx.row(2) to Fx.tile(TerrainType.PLAIN),
            ),
        )
        assertThat(Movement.pathTo(state, player, player.pos)).containsExactly(player.pos)
        assertThat(Movement.pathTo(state, player, Fx.row(2), maxCost = 0)).isNull()
        assertThat(Movement.pathTo(state, player, Fx.row(99))).isNull()
        val path = Movement.pathTo(state, player, Fx.row(2))
        assertThat(path).containsExactly(Fx.row(0), Fx.row(1), Fx.row(2))
        assertThat(Movement.pathTo(state, player, Fx.row(4))).isNull()
        assertThat(Movement.pathCost(state, player, Fx.row(2))).isEqualTo(3)
        assertThat(Movement.pathCost(state, player, Fx.row(4))).isNull()
        assertThat(Movement.pathCost(state, player, player.pos)).isEqualTo(0)
    }

    @Test
    fun `contournement d un cristal et ponts`() {
        val state = Fx.state(
            player,
            battlefield = Fx.field(
                Fx.row(1) to Fx.tile(TerrainType.CRYSTAL),
                Fx.row(4) to Fx.tile(TerrainType.VOID, feature = Bridge(1, active = true)),
                Fx.row(5) to Fx.tile(TerrainType.VOID, feature = Bridge(2, active = false)),
            ),
        )
        val detour = Movement.pathTo(state, player.copy(move = 3), Fx.row(2))
        assertThat(detour).isNotNull()
        assertThat(detour!!.first()).isEqualTo(Fx.row(0))
        assertThat(detour.last()).isEqualTo(Fx.row(2))
        assertThat(detour).doesNotContain(Fx.row(1))
        // Le contournement du cristal coûte 5 pas : le pont actif en 4 est atteignable avec 5, pas avec 4 ;
        // le pont inactif en 5 reste infranchissable même avec un budget plus large.
        assertThat(Movement.pathTo(state, player.copy(move = 4), Fx.row(4))).isNull()
        assertThat(Movement.pathTo(state, player.copy(move = 5), Fx.row(4))).isNotNull()
        assertThat(Movement.pathTo(state, player.copy(move = 7), Fx.row(5))).isNull()
    }
}
