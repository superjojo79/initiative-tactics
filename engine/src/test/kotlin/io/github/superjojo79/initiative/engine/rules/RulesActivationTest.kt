package io.github.superjojo79.initiative.engine.rules

import io.github.superjojo79.initiative.engine.model.Action
import io.github.superjojo79.initiative.engine.model.BattleOutcome
import io.github.superjojo79.initiative.engine.model.GameEvent
import io.github.superjojo79.initiative.engine.model.ReactionType
import io.github.superjojo79.initiative.engine.model.RuleError
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.model.StatusType
import io.github.superjojo79.initiative.engine.model.TerrainType
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class RulesActivationTest {

    private val catalog = Fx.catalog()
    private val melee = Fx.weapon(minRange = 1, maxRange = 1)

    private fun basicState(): io.github.superjojo79.initiative.engine.model.BattleState =
        Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), move = 3),
            Fx.unit(2, Side.ENEMY, Fx.row(5), weapon = melee),
        )

    @Test
    fun `partie terminee rejette toutes les actions`() {
        val state = basicState().copy(outcome = BattleOutcome.VICTORY)
        assertThat(Rules.apply(state, Action.EndActivation(1), catalog).error).isEqualTo(RuleError.GAME_OVER)
        assertThat(Rules.apply(state, Action.Move(1, Fx.row(1)), catalog).error).isEqualTo(RuleError.GAME_OVER)
        assertThat(Rules.apply(state, Action.React(2, ReactionType.DODGE), catalog).error)
            .isEqualTo(RuleError.GAME_OVER)
        assertThat(Rules.apply(state, Action.DeclineReaction, catalog).error).isEqualTo(RuleError.GAME_OVER)
    }

    @Test
    fun `react et decline sans fenetre en attente`() {
        val state = basicState()
        assertThat(Rules.apply(state, Action.React(2, ReactionType.DODGE), catalog).error)
            .isEqualTo(RuleError.NO_PENDING_REACTION)
        assertThat(Rules.apply(state, Action.DeclineReaction, catalog).error).isEqualTo(RuleError.NO_PENDING_REACTION)
    }

    @Test
    fun `activation automatique au premier deplacement`() {
        val state = basicState()
        val result = Rules.apply(state, Action.Move(1, Fx.row(1)), catalog)
        assertThat(result.ok).isTrue()
        val after = result.state!!
        assertThat(after.activeUnitId).isEqualTo(1)
        assertThat(after.activeSide).isEqualTo(Side.PLAYER)
        assertThat(after.unit(1)!!.activated).isTrue()
        assertThat(after.unit(1)!!.pa).isEqualTo(1)
        assertThat(after.unit(1)!!.pos).isEqualTo(Fx.row(1))
        // L'état d'origine n'est jamais muté.
        assertThat(state.unit(1)!!.pos).isEqualTo(Fx.row(0))
        assertThat(state.unit(1)!!.pa).isEqualTo(0)
        assertThat(result.events.first()).isEqualTo(GameEvent.ActivationStarted(1))
        val moved = result.events.filterIsInstance<GameEvent.UnitMoved>().single()
        assertThat(moved.unitId).isEqualTo(1)
        assertThat(moved.from).isEqualTo(Fx.row(0))
        assertThat(moved.to).isEqualTo(Fx.row(1))
        assertThat(moved.path).containsExactly(Fx.row(0), Fx.row(1))
    }

    @Test
    fun `fin d activation automatique quand les PA sont epuises`() {
        val state = basicState()
        val first = Rules.apply(state, Action.Move(1, Fx.row(1)), catalog)
        assertThat(first.state!!.activeUnitId).isEqualTo(1)
        val second = Rules.apply(first.state, Action.Move(1, Fx.row(2)), catalog)
        val after = second.state!!
        assertThat(after.activeUnitId).isNull()
        assertThat(after.activeSide).isEqualTo(Side.ENEMY)
        assertThat(after.unit(1)!!.pa).isEqualTo(0)
        assertThat(after.unit(1)!!.activated).isTrue()
        assertThat(second.events).contains(GameEvent.ActivationEnded(1))
    }

    @Test
    fun `unite supprimee commence avec un PA en moins`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), statuses = mapOf(StatusType.SUPPRESSED to 1)),
            Fx.unit(2, Side.ENEMY, Fx.row(5), weapon = melee),
        )
        assertThat(Rules.paAvailable(state, 1)).isEqualTo(1)
        val result = Rules.apply(state, Action.Move(1, Fx.row(1)), catalog)
        assertThat(result.ok).isTrue()
        val after = result.state!!
        assertThat(after.unit(1)!!.pa).isEqualTo(0)
        // Plus de PA : l'activation se termine immédiatement.
        assertThat(after.activeUnitId).isNull()
        assertThat(after.activeSide).isEqualTo(Side.ENEMY)
    }

    @Test
    fun `unite etourdie consomme son activation et rejette l action avec l etat post saut`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), statuses = mapOf(StatusType.STUNNED to 1)),
            Fx.unit(2, Side.ENEMY, Fx.row(5), weapon = melee),
        )
        val result = Rules.apply(state, Action.Move(1, Fx.row(2)), catalog)
        assertThat(result.ok).isFalse()
        assertThat(result.error).isEqualTo(RuleError.NOT_ENOUGH_PA)
        val after = result.state!!
        val unit = after.unit(1)!!
        assertThat(unit.status(StatusType.STUNNED)).isEqualTo(0)
        assertThat(unit.activated).isTrue()
        assertThat(unit.pa).isEqualTo(0)
        assertThat(unit.pos).isEqualTo(Fx.row(0))
        assertThat(after.activeUnitId).isNull()
        assertThat(after.activeSide).isEqualTo(Side.ENEMY)
        assertThat(result.events).containsExactly(GameEvent.ActivationStarted(1), GameEvent.ActivationEnded(1))
    }

    @Test
    fun `end activation sur unite etourdie reussit`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), statuses = mapOf(StatusType.STUNNED to 1)),
            Fx.unit(2, Side.ENEMY, Fx.row(5), weapon = melee),
        )
        val result = Rules.apply(state, Action.EndActivation(1), catalog)
        assertThat(result.ok).isTrue()
        val after = result.state!!
        assertThat(after.unit(1)!!.status(StatusType.STUNNED)).isEqualTo(0)
        assertThat(after.unit(1)!!.activated).isTrue()
        assertThat(after.activeSide).isEqualTo(Side.ENEMY)
        assertThat(Rules.paAvailable(state, 1)).isEqualTo(0)
    }

    @Test
    fun `activation deja en cours d une autre unite`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), activated = true, pa = 2),
            Fx.unit(2, Side.PLAYER, Fx.row(2)),
            Fx.unit(3, Side.ENEMY, Fx.row(5), weapon = melee),
            activeUnitId = 1,
        )
        assertThat(Rules.apply(state, Action.Move(2, Fx.row(3)), catalog).error).isEqualTo(RuleError.NOT_YOUR_ACTIVATION)
        assertThat(Rules.apply(state, Action.EndActivation(2), catalog).error).isEqualTo(RuleError.NOT_YOUR_ACTIVATION)
    }

    @Test
    fun `unite ennemie refusee pendant le tour du joueur`() {
        val state = basicState()
        assertThat(Rules.apply(state, Action.Move(2, Fx.row(4)), catalog).error).isEqualTo(RuleError.NOT_YOUR_ACTIVATION)
        assertThat(Rules.apply(state, Action.EndActivation(2), catalog).error).isEqualTo(RuleError.NOT_YOUR_ACTIVATION)
    }

    @Test
    fun `unite deja activee refusee et unite inconnue`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), activated = true),
            Fx.unit(2, Side.ENEMY, Fx.row(5), weapon = melee),
        )
        assertThat(Rules.apply(state, Action.Move(1, Fx.row(1)), catalog).error).isEqualTo(RuleError.ALREADY_ACTIVATED)
        assertThat(Rules.apply(state, Action.EndActivation(1), catalog).error).isEqualTo(RuleError.ALREADY_ACTIVATED)
        assertThat(Rules.apply(state, Action.Move(99, Fx.row(1)), catalog).error).isEqualTo(RuleError.UNKNOWN_UNIT)
        assertThat(Rules.apply(state, Action.EndActivation(99), catalog).error).isEqualTo(RuleError.UNKNOWN_UNIT)
        assertThat(Rules.apply(state, Action.Attack(99, Fx.row(5)), catalog).error).isEqualTo(RuleError.UNKNOWN_UNIT)
    }

    @Test
    fun `pas assez de PA apres suppression totale`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), maxPa = 1, statuses = mapOf(StatusType.SUPPRESSED to 1)),
            Fx.unit(2, Side.ENEMY, Fx.row(5), weapon = melee),
        )
        assertThat(Rules.paAvailable(state, 1)).isEqualTo(0)
        val result = Rules.apply(state, Action.Move(1, Fx.row(1)), catalog)
        assertThat(result.ok).isFalse()
        assertThat(result.error).isEqualTo(RuleError.NOT_ENOUGH_PA)
    }

    @Test
    fun `end activation sur unite non activee demarre puis termine l activation`() {
        val state = basicState()
        val result = Rules.apply(state, Action.EndActivation(1), catalog)
        assertThat(result.ok).isTrue()
        assertThat(result.state!!.activeUnitId).isNull()
        assertThat(result.state.activeSide).isEqualTo(Side.ENEMY)
        assertThat(result.state.unit(1)!!.activated).isTrue()
        assertThat(result.state.unit(1)!!.pa).isEqualTo(0)
        assertThat(result.events).containsExactly(GameEvent.ActivationStarted(1), GameEvent.ActivationEnded(1))
    }

    @Test
    fun `end activation sur unite activee terminee immediatement`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), activated = true, pa = 2),
            Fx.unit(2, Side.ENEMY, Fx.row(5), weapon = melee),
            activeUnitId = 1,
        )
        val result = Rules.apply(state, Action.EndActivation(1), catalog)
        assertThat(result.ok).isTrue()
        assertThat(result.events).containsExactly(GameEvent.ActivationEnded(1))
        assertThat(result.state!!.activeUnitId).isNull()
        assertThat(result.state.activeSide).isEqualTo(Side.ENEMY)
    }

    @Test
    fun `unites activables et PA disponibles`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), activated = true),
            Fx.unit(2, Side.PLAYER, Fx.row(1)),
            Fx.unit(3, Side.ENEMY, Fx.row(5), weapon = melee),
            Fx.unit(4, Side.ENEMY, Fx.row(6), weapon = melee, activated = true),
        )
        assertThat(Rules.activatableUnits(state, Side.PLAYER)).containsExactly(2)
        assertThat(Rules.activatableUnits(state, Side.ENEMY)).containsExactly(3)
        val withActive = state.copy(activeUnitId = 2, units = state.units + (2 to state.unit(2)!!.copy(pa = 1, activated = true)))
        assertThat(Rules.activatableUnits(withActive, Side.PLAYER)).isEmpty()
        assertThat(Rules.paAvailable(withActive, 2)).isEqualTo(1)
        assertThat(Rules.paAvailable(state, 1)).isEqualTo(0)
        assertThat(Rules.paAvailable(state, 2)).isEqualTo(2)
        assertThat(Rules.paAvailable(state, 99)).isEqualTo(0)
    }

    @Test
    fun `quota et etat pour reagir`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0)),
            Fx.unit(2, Side.PLAYER, Fx.row(1), statuses = mapOf(StatusType.STUNNED to 1)),
            Fx.unit(3, Side.PLAYER, Fx.row(2), reactionsUsed = 1, reactionMax = 1),
            Fx.unit(4, Side.ENEMY, Fx.row(9)),
        )
        assertThat(Rules.canReact(state, 1)).isTrue()
        assertThat(Rules.canReact(state, 2)).isFalse()
        assertThat(Rules.canReact(state, 3)).isFalse()
        assertThat(Rules.canReact(state, 99)).isFalse()
        assertThat(Rules.canReact(state.copy(units = state.units - 4), 4)).isFalse()
    }

    @Test
    fun `cibles d interaction et de deplacement`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0)),
            Fx.unit(2, Side.ENEMY, Fx.row(5)),
            battlefield = Fx.field(
                Fx.row(1) to Fx.tile(TerrainType.CRYSTAL),
                Fx.row(0).copy(q = 0, r = 1) to Fx.tile(TerrainType.PLAIN),
            ),
        )
        assertThat(Rules.attackTargets(state, 99)).isEmpty()
        assertThat(Rules.movementRange(state, 99)).isEmpty()
        assertThat(Rules.pathTo(state, 99, Fx.row(1))).isNull()
        assertThat(Rules.interactTargets(state, 99)).isEmpty()
        assertThat(Rules.abilityTargets(state, 99, "x", catalog)).isEmpty()
        assertThat(Rules.movementRange(state, 1)).doesNotContainKey(Fx.row(1))
        assertThat(Rules.pathTo(state, 1, Fx.row(2))).isNotNull()
        assertThat(Rules.pathTo(state, 1, Fx.row(1))).isNull()
    }
}
