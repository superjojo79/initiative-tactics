package io.github.superjojo79.initiative.engine.rules

import io.github.superjojo79.initiative.engine.model.Action
import io.github.superjojo79.initiative.engine.model.Bridge
import io.github.superjojo79.initiative.engine.model.Console
import io.github.superjojo79.initiative.engine.model.ConsoleEffect
import io.github.superjojo79.initiative.engine.model.Explosive
import io.github.superjojo79.initiative.engine.model.GameEvent
import io.github.superjojo79.initiative.engine.model.Generator
import io.github.superjojo79.initiative.engine.model.RuleError
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.model.TerrainType
import io.github.superjojo79.initiative.engine.model.Turret
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class RulesInteractionsTest {

    private val catalog = Fx.catalog()
    private val melee = Fx.weapon(minRange = 1, maxRange = 1)

    private fun base(
        vararg tiles: Pair<io.github.superjojo79.initiative.engine.model.Hex, io.github.superjojo79.initiative.engine.model.Tile>,
    ) = Fx.state(
        Fx.unit(1, Side.PLAYER, Fx.row(0)),
        Fx.unit(2, Side.ENEMY, Fx.row(9), weapon = melee),
        battlefield = Fx.field(*tiles),
    )

    @Test
    fun `console bascule les ponts de son groupe`() {
        val console = Console(20, effect = ConsoleEffect.TOGGLE_BRIDGE, group = 1, reusable = false)
        val state = base(
            Fx.row(1) to Fx.tile(feature = console),
            Fx.row(3) to Fx.tile(TerrainType.VOID, feature = Bridge(21, group = 1, active = false)),
            Fx.row(4) to Fx.tile(TerrainType.VOID, feature = Bridge(22, group = 1, active = false)),
            Fx.row(5) to Fx.tile(TerrainType.VOID, feature = Bridge(23, group = 2, active = false)),
        )
        val result = Rules.apply(state, Action.Interact(1, Fx.row(1)), catalog)
        assertThat(result.ok).isTrue()
        val after = result.state!!
        assertThat((after.featureAt(Fx.row(3)) as Bridge).active).isTrue()
        assertThat((after.featureAt(Fx.row(4)) as Bridge).active).isTrue()
        assertThat((after.featureAt(Fx.row(5)) as Bridge).active).isFalse()
        assertThat((after.featureAt(Fx.row(1)) as Console).used).isTrue()
        assertThat(after.unit(1)!!.pa).isEqualTo(1)
        assertThat(after.activeUnitId).isEqualTo(1)
        assertThat(result.events).contains(GameEvent.BridgeToggled(1, true))
        assertThat(result.events).contains(GameEvent.ConsoleUsed(Fx.row(1), 20))

        // Console non réutilisable : deuxième interaction refusée.
        assertThat(Rules.apply(after, Action.Interact(1, Fx.row(1)), catalog).error)
            .isEqualTo(RuleError.INTERACTION_UNAVAILABLE)
    }

    @Test
    fun `console reutilisable rebascule les ponts et termine l activation`() {
        val console = Console(20, effect = ConsoleEffect.TOGGLE_BRIDGE, group = 1, reusable = true)
        val state = base(
            Fx.row(1) to Fx.tile(feature = console),
            Fx.row(3) to Fx.tile(TerrainType.VOID, feature = Bridge(21, group = 1, active = true)),
        )
        val first = Rules.apply(state, Action.Interact(1, Fx.row(1)), catalog)
        assertThat((first.state!!.featureAt(Fx.row(3)) as Bridge).active).isFalse()
        assertThat(first.events).contains(GameEvent.BridgeToggled(1, false))
        // Réutiliser la console avec 1 PA restant : bascule à nouveau puis fin d'activation.
        val second = Rules.apply(first.state, Action.Interact(1, Fx.row(1)), catalog)
        assertThat(second.ok).isTrue()
        val after = second.state!!
        assertThat((after.featureAt(Fx.row(3)) as Bridge).active).isTrue()
        assertThat(after.unit(1)!!.pa).isEqualTo(0)
        assertThat(after.activeUnitId).isNull()
        assertThat(after.activeSide).isEqualTo(Side.ENEMY)
        assertThat(second.events).contains(GameEvent.ActivationEnded(1))
    }

    @Test
    fun `console sans pont dans son groupe reste utilisable sans evenement de pont`() {
        val console = Console(20, effect = ConsoleEffect.TOGGLE_BRIDGE, group = 7)
        val state = base(Fx.row(1) to Fx.tile(feature = console))
        val result = Rules.apply(state, Action.Interact(1, Fx.row(1)), catalog)
        assertThat(result.ok).isTrue()
        assertThat(result.events).noneMatch { it is GameEvent.BridgeToggled }
        assertThat(result.events).contains(GameEvent.ConsoleUsed(Fx.row(1), 20))
        assertThat((result.state!!.featureAt(Fx.row(1)) as Console).used).isTrue()
    }

    @Test
    fun `console capture la tourelle ciblee`() {
        val console = Console(20, effect = ConsoleEffect.CAPTURE_TURRET, targetFeatureId = 30)
        val state = base(
            Fx.row(1) to Fx.tile(feature = console),
            Fx.row(5) to Fx.tile(feature = Turret(30, side = Side.ENEMY)),
        )
        val result = Rules.apply(state, Action.Interact(1, Fx.row(1)), catalog)
        assertThat(result.ok).isTrue()
        assertThat((result.state!!.featureAt(Fx.row(5)) as Turret).side).isEqualTo(Side.PLAYER)
        assertThat(result.events).contains(GameEvent.TurretCaptured(Fx.row(5), 30, Side.PLAYER))
        assertThat(result.events).contains(GameEvent.ConsoleUsed(Fx.row(1), 20))
        // Cible absente ou mauvaise : pas de capture mais console consommée.
        val missing = Console(20, effect = ConsoleEffect.CAPTURE_TURRET, targetFeatureId = 99)
        val missingState = base(Fx.row(1) to Fx.tile(feature = missing))
        val missingResult = Rules.apply(missingState, Action.Interact(1, Fx.row(1)), catalog)
        assertThat(missingResult.ok).isTrue()
        assertThat(missingResult.events).noneMatch { it is GameEvent.TurretCaptured }
        val wrongTarget = Console(20, effect = ConsoleEffect.CAPTURE_TURRET, targetFeatureId = 40)
        val wrongState = base(
            Fx.row(1) to Fx.tile(feature = wrongTarget),
            Fx.row(5) to Fx.tile(feature = Generator(40)),
        )
        val wrongResult = Rules.apply(wrongState, Action.Interact(1, Fx.row(1)), catalog)
        assertThat(wrongResult.events).noneMatch { it is GameEvent.TurretCaptured }
        assertThat((wrongResult.state!!.featureAt(Fx.row(5)) as Generator).side).isEqualTo(Side.ENEMY)
    }

    @Test
    fun `console desactive le generateur cible`() {
        val console = Console(20, effect = ConsoleEffect.DISABLE_GENERATOR, targetFeatureId = 40)
        val state = base(
            Fx.row(1) to Fx.tile(feature = console),
            Fx.row(5) to Fx.tile(feature = Generator(40, side = Side.ENEMY, active = true)),
        )
        val result = Rules.apply(state, Action.Interact(1, Fx.row(1)), catalog)
        assertThat(result.ok).isTrue()
        assertThat((result.state!!.featureAt(Fx.row(5)) as Generator).active).isFalse()
        assertThat(result.events).contains(GameEvent.GeneratorDisabled(Fx.row(5), 40))
        assertThat(result.events).contains(GameEvent.ConsoleUsed(Fx.row(1), 20))
        // Cible absente : aucun événement de générateur.
        val missing = Console(20, effect = ConsoleEffect.DISABLE_GENERATOR, targetFeatureId = 99)
        val missingResult = Rules.apply(base(Fx.row(1) to Fx.tile(feature = missing)), Action.Interact(1, Fx.row(1)), catalog)
        assertThat(missingResult.ok).isTrue()
        assertThat(missingResult.events).noneMatch { it is GameEvent.GeneratorDisabled }
    }

    @Test
    fun `capture directe d une tourelle ennemie adjacente`() {
        val state = base(Fx.row(1) to Fx.tile(feature = Turret(30, side = Side.ENEMY, hp = 5)))
        val result = Rules.apply(state, Action.Interact(1, Fx.row(1)), catalog)
        assertThat(result.ok).isTrue()
        val turret = result.state!!.featureAt(Fx.row(1)) as Turret
        assertThat(turret.side).isEqualTo(Side.PLAYER)
        assertThat(turret.hp).isEqualTo(5)
        assertThat(result.events).contains(GameEvent.TurretCaptured(Fx.row(1), 30, Side.PLAYER))
        assertThat(result.state.unit(1)!!.pa).isEqualTo(1)
        // Une tourelle alliée ne se capture pas.
        val own = base(Fx.row(1) to Fx.tile(feature = Turret(30, side = Side.PLAYER)))
        assertThat(Rules.apply(own, Action.Interact(1, Fx.row(1)), catalog).error)
            .isEqualTo(RuleError.INTERACTION_UNAVAILABLE)
        // Une tourelle détruite (0 PV) n'est plus capturable.
        val wrecked = base(Fx.row(1) to Fx.tile(feature = Turret(30, side = Side.ENEMY, hp = 0)))
        assertThat(Rules.apply(wrecked, Action.Interact(1, Fx.row(1)), catalog).error)
            .isEqualTo(RuleError.INTERACTION_UNAVAILABLE)
    }

    @Test
    fun `erreurs d interaction`() {
        val state = base(
            Fx.row(1) to Fx.tile(TerrainType.PLAIN),
            Fx.row(2) to Fx.tile(feature = Console(21, effect = ConsoleEffect.TOGGLE_BRIDGE)),
        )
        assertThat(Rules.apply(state, Action.Interact(1, Fx.row(1)), catalog).error).isEqualTo(RuleError.NO_FEATURE)
        assertThat(Rules.apply(state, Action.Interact(1, Fx.row(99)), catalog).error).isEqualTo(RuleError.NO_FEATURE)
        // Console à 2 hexes : trop loin.
        assertThat(Rules.apply(state, Action.Interact(1, Fx.row(2)), catalog).error)
            .isEqualTo(RuleError.INTERACTION_UNAVAILABLE)
        // Élément non interactif adjacent.
        val explosive = base(Fx.row(1) to Fx.tile(feature = Explosive(22)))
        assertThat(Rules.apply(explosive, Action.Interact(1, Fx.row(1)), catalog).error)
            .isEqualTo(RuleError.INTERACTION_UNAVAILABLE)
        // Plus de PA.
        val noPa = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), maxPa = 0),
            Fx.unit(2, Side.ENEMY, Fx.row(9), weapon = melee),
            battlefield = Fx.field(Fx.row(1) to Fx.tile(feature = Console(23, effect = ConsoleEffect.TOGGLE_BRIDGE))),
        )
        assertThat(Rules.apply(noPa, Action.Interact(1, Fx.row(1)), catalog).error).isEqualTo(RuleError.NOT_ENOUGH_PA)
    }

    @Test
    fun `cibles d interaction adjacentes triees`() {
        val state = base(
            Fx.row(1) to Fx.tile(feature = Console(20, effect = ConsoleEffect.TOGGLE_BRIDGE, reusable = true)),
            Fx.hex(0, 1) to Fx.tile(feature = Turret(30, side = Side.ENEMY)),
            Fx.row(2) to Fx.tile(feature = Console(21, effect = ConsoleEffect.TOGGLE_BRIDGE)),
        )
        val targets = Rules.interactTargets(state, 1)
        assertThat(targets).containsExactly(Fx.row(1), Fx.hex(0, 1))
        // Console déjà utilisée non réutilisable : exclue.
        val used = state.copy(
            battlefield = state.battlefield.withTile(
                Fx.row(2),
                Fx.tile(feature = Console(21, effect = ConsoleEffect.TOGGLE_BRIDGE, used = true)),
            ).withTile(
                Fx.hex(0, 1),
                Fx.tile(feature = Turret(30, side = Side.PLAYER)),
            ),
        )
        assertThat(Rules.interactTargets(used, 1)).containsExactly(Fx.row(1))
    }
}
