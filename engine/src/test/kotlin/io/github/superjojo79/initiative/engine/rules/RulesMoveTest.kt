package io.github.superjojo79.initiative.engine.rules

import io.github.superjojo79.initiative.engine.model.Action
import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.engine.model.GameEvent
import io.github.superjojo79.initiative.engine.model.PendingDecision
import io.github.superjojo79.initiative.engine.model.ReactionType
import io.github.superjojo79.initiative.engine.model.RuleError
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.model.TerrainType
import io.github.superjojo79.initiative.engine.model.UnitTrait
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class RulesMoveTest {

    private val catalog = Fx.catalog()
    private val melee = Fx.weapon(minRange = 1, maxRange = 1)
    private val rifle = Fx.weapon(power = 4, minRange = 1, maxRange = 4)

    @Test
    fun `destinations invalides et inaccessibles`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), move = 3),
            Fx.unit(2, Side.PLAYER, Fx.row(2), move = 2),
            Fx.unit(3, Side.ENEMY, Fx.row(8), weapon = melee),
            battlefield = Fx.field(Fx.row(1) to Fx.tile(TerrainType.CRYSTAL)),
        )
        assertThat(Rules.apply(state, Action.Move(1, Fx.row(0)), catalog).error).isEqualTo(RuleError.INVALID_DESTINATION)
        assertThat(Rules.apply(state, Action.Move(1, Fx.row(99)), catalog).error).isEqualTo(RuleError.INVALID_DESTINATION)
        assertThat(Rules.apply(state, Action.Move(1, Fx.row(1)), catalog).error).isEqualTo(RuleError.INVALID_DESTINATION)
        assertThat(Rules.apply(state, Action.Move(1, Fx.row(2)), catalog).error).isEqualTo(RuleError.INVALID_DESTINATION)
        assertThat(Rules.apply(state, Action.Move(1, Fx.row(4)), catalog).error).isEqualTo(RuleError.UNREACHABLE)
    }

    @Test
    fun `deplacement sur plasma inflige 2 degats sauf grimpeur`() {
        val plasma = Fx.field(Fx.row(1) to Fx.tile(TerrainType.PLASMA))
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), hp = 10),
            Fx.unit(2, Side.ENEMY, Fx.row(8), weapon = melee),
            battlefield = plasma,
        )
        val result = Rules.apply(state, Action.Move(1, Fx.row(1)), catalog)
        assertThat(result.ok).isTrue()
        assertThat(result.state!!.unit(1)!!.hp).isEqualTo(8)
        assertThat(result.events).contains(GameEvent.HazardDamage(1, Fx.row(1), 2))
        assertThat(result.events).contains(GameEvent.UnitMoved(1, Fx.row(0), Fx.row(1), listOf(Fx.row(0), Fx.row(1))))

        val climberState = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), traits = setOf(UnitTrait.CLIMBER)),
            Fx.unit(2, Side.ENEMY, Fx.row(8), weapon = melee),
            battlefield = plasma,
        )
        val climberResult = Rules.apply(climberState, Action.Move(1, Fx.row(1)), catalog)
        assertThat(climberResult.state!!.unit(1)!!.hp).isEqualTo(10)
        assertThat(climberResult.events).noneMatch { it is GameEvent.HazardDamage }
    }

    @Test
    fun `le plasma peut tuer l unite active et terminer l activation`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), hp = 2),
            Fx.unit(2, Side.ENEMY, Fx.row(8), weapon = melee),
            battlefield = Fx.field(Fx.row(1) to Fx.tile(TerrainType.PLASMA)),
        )
        val result = Rules.apply(state, Action.Move(1, Fx.row(1)), catalog)
        assertThat(result.ok).isTrue()
        val after = result.state!!
        assertThat(after.unit(1)).isNull()
        assertThat(after.activeUnitId).isNull()
        assertThat(after.activeSide).isEqualTo(Side.ENEMY)
        assertThat(result.events).contains(GameEvent.UnitDestroyed(1, Fx.row(1), "test"))
        assertThat(result.events).contains(GameEvent.ActivationEnded(1))
    }

    @Test
    fun `deplacement ouvre une fenetre de garde et la reaction resout le tir`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), move = 3),
            Fx.unit(2, Side.ENEMY, Fx.row(4), weapon = rifle),
        )
        val result = Rules.apply(state, Action.Move(1, Fx.row(1)), catalog)
        assertThat(result.ok).isTrue()
        val pendingState = result.state!!
        val pending = pendingState.pending as PendingDecision.AfterMove
        assertThat(pending.side).isEqualTo(Side.ENEMY)
        assertThat(pending.movedUnitId).isEqualTo(1)
        assertThat(pending.options).hasSize(1)
        val option = pending.options.single()
        assertThat(option.unitId).isEqualTo(2)
        assertThat(option.type).isEqualTo(ReactionType.OVERWATCH)
        assertThat(option.cost).isEqualTo(1)
        assertThat(option.power).isEqualTo(2)
        assertThat(pendingState.unit(1)!!.hp).isEqualTo(10)
        assertThat(pendingState.activeUnitId).isEqualTo(1)

        // Une action d'activation est refusée pendant la fenêtre.
        assertThat(Rules.apply(pendingState, Action.Move(1, Fx.row(2)), catalog).error)
            .isEqualTo(RuleError.REACTION_NOT_AVAILABLE)

        val reacted = Rules.apply(pendingState, Action.React(2, ReactionType.OVERWATCH), catalog)
        assertThat(reacted.ok).isTrue()
        val after = reacted.state!!
        assertThat(after.pending).isNull()
        assertThat(after.unit(1)!!.hp).isEqualTo(8)
        assertThat(after.unit(2)!!.reactionsUsed).isEqualTo(1)
        assertThat(after.reactionPoints(Side.ENEMY)).isEqualTo(2)
        assertThat(after.stats[2]!!.reactionsUsed).isEqualTo(1)
        assertThat(after.stats[2]!!.damageDealt).isEqualTo(2)
        assertThat(reacted.events).contains(GameEvent.ReactionUsed(2, ReactionType.OVERWATCH, 1))
        val attack = reacted.events.filterIsInstance<GameEvent.AttackResolved>().single()
        assertThat(attack.attackerId).isEqualTo(2)
        assertThat(attack.targetUnitId).isEqualTo(1)
        assertThat(attack.power).isEqualTo(2)
        assertThat(attack.isReaction).isTrue()
        assertThat(attack.totalDamage).isEqualTo(2)
        // L'activation du joueur continue (il reste 1 PA).
        assertThat(after.activeUnitId).isEqualTo(1)
        assertThat(after.unit(1)!!.pa).isEqualTo(1)
    }

    @Test
    fun `refuser une fenetre AfterMove ne resout rien`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), move = 3),
            Fx.unit(2, Side.ENEMY, Fx.row(4), weapon = rifle),
        )
        val moved = Rules.apply(state, Action.Move(1, Fx.row(1)), catalog).state!!
        val declined = Rules.apply(moved, Action.DeclineReaction, catalog)
        assertThat(declined.ok).isTrue()
        val after = declined.state!!
        assertThat(after.pending).isNull()
        assertThat(after.unit(1)!!.hp).isEqualTo(10)
        assertThat(after.reactionPoints(Side.ENEMY)).isEqualTo(3)
        assertThat(declined.events).containsExactly(GameEvent.ReactionDeclined(Side.ENEMY))
    }

    @Test
    fun `garde non proposee hors portee, sans vue ou avec arme trop courte`() {
        // Hors portée : ennemi à 6 hexes, arme portée 4.
        val far = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), move = 3),
            Fx.unit(2, Side.ENEMY, Fx.row(9), weapon = rifle),
        )
        val farResult = Rules.apply(far, Action.Move(1, Fx.row(3)), catalog).state!!
        assertThat(farResult.pending).isNull()

        // Ligne de vue bloquée par un cristal entre l'ennemi (4) et la cible (1).
        val blocked = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), move = 3),
            Fx.unit(2, Side.ENEMY, Fx.row(4), weapon = rifle),
            battlefield = Fx.field(Fx.row(2) to Fx.tile(TerrainType.CRYSTAL)),
        )
        assertThat(Rules.apply(blocked, Action.Move(1, Fx.row(1)), catalog).state!!.pending).isNull()

        // Arme de mêlée : maxRange < 2, pas de garde.
        val meleeOnly = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), move = 3),
            Fx.unit(2, Side.ENEMY, Fx.row(3), weapon = melee),
        )
        assertThat(Rules.apply(meleeOnly, Action.Move(1, Fx.row(1)), catalog).state!!.pending).isNull()
    }

    @Test
    fun `garde avec arme ARC ignore les bloqueurs de vue`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), move = 3),
            Fx.unit(2, Side.ENEMY, Fx.row(4), weapon = Fx.weapon(power = 4, maxRange = 4, traits = setOf(io.github.superjojo79.initiative.engine.model.WeaponTrait.ARC))),
            battlefield = Fx.field(Fx.row(2) to Fx.tile(TerrainType.CRYSTAL)),
        )
        val pending = Rules.apply(state, Action.Move(1, Fx.row(1)), catalog).state!!.pending
        assertThat(pending).isInstanceOf(PendingDecision.AfterMove::class.java)
    }

    @Test
    fun `embuscade sur deplacement proche avec arme de melee`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), move = 3),
            Fx.unit(2, Side.ENEMY, Fx.row(3), weapon = Fx.weapon(power = 5, maxRange = 1), traits = setOf(UnitTrait.AMBUSHER)),
        )
        val moved = Rules.apply(state, Action.Move(1, Fx.row(2)), catalog).state!!
        val pending = moved.pending as PendingDecision.AfterMove
        val option = pending.options.single()
        assertThat(option.type).isEqualTo(ReactionType.AMBUSH)
        assertThat(option.cost).isEqualTo(2)
        assertThat(option.power).isEqualTo(2)
        assertThat(option.rangeMax).isEqualTo(2)

        val reacted = Rules.apply(moved, Action.React(2, ReactionType.AMBUSH), catalog)
        assertThat(reacted.ok).isTrue()
        val after = reacted.state!!
        assertThat(after.unit(1)!!.hp).isEqualTo(8)
        assertThat(after.reactionPoints(Side.ENEMY)).isEqualTo(1)
        val attack = reacted.events.filterIsInstance<GameEvent.AttackResolved>().single()
        assertThat(attack.power).isEqualTo(2)
        assertThat(attack.isReaction).isTrue()
    }

    @Test
    fun `embuscade puissance minimale de 1 et portee de 2 hexes`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), move = 3),
            Fx.unit(2, Side.ENEMY, Fx.row(4), weapon = Fx.weapon(power = 1, maxRange = 1), traits = setOf(UnitTrait.AMBUSHER)),
        )
        // Cible à 2 hexes de l'embusqueur (4 -> 2) : autorisée.
        val moved = Rules.apply(state, Action.Move(1, Fx.row(2)), catalog).state!!
        val option = (moved.pending as PendingDecision.AfterMove).options.single()
        assertThat(option.power).isEqualTo(1)
        // Cible à 3 hexes (4 -> 1) : pas d'embuscade.
        val far = Rules.apply(state, Action.Move(1, Fx.row(1)), catalog).state!!
        assertThat(far.pending).isNull()
    }

    @Test
    fun `la garde peut tuer l unite deplacee et cloturer l activation`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), hp = 2, move = 3),
            Fx.unit(2, Side.ENEMY, Fx.row(4), weapon = rifle),
        )
        val moved = Rules.apply(state, Action.Move(1, Fx.row(1)), catalog).state!!
        val reacted = Rules.apply(moved, Action.React(2, ReactionType.OVERWATCH), catalog)
        val after = reacted.state!!
        assertThat(after.unit(1)).isNull()
        assertThat(after.activeUnitId).isNull()
        assertThat(after.activeSide).isEqualTo(Side.ENEMY)
        assertThat(after.stats[2]!!.kills).isEqualTo(1)
        assertThat(after.completedObjectives).contains("killed:1")
        assertThat(reacted.events).contains(GameEvent.UnitDestroyed(1, Fx.row(1), "test"))
        assertThat(reacted.events).contains(GameEvent.ActivationEnded(1))
    }

    @Test
    fun `options AfterMove vides sans unite en etat de reagir`() {
        val state: BattleState = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), move = 3),
            Fx.unit(2, Side.ENEMY, Fx.row(4), weapon = rifle, reactionsUsed = 1, reactionMax = 1),
        )
        val moved = Rules.apply(state, Action.Move(1, Fx.row(1)), catalog).state!!
        assertThat(moved.pending).isNull()
        // Le déplacement s'est bien terminé sans fenêtre.
        assertThat(moved.unit(1)!!.pa).isEqualTo(1)
    }

    @Test
    fun `reaction sur une unite inconnue ou morte`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), move = 3),
            Fx.unit(2, Side.ENEMY, Fx.row(4), weapon = rifle),
        )
        val moved = Rules.apply(state, Action.Move(1, Fx.row(1)), catalog).state!!
        assertThat(Rules.apply(moved, Action.React(99, ReactionType.OVERWATCH), catalog).error).isEqualTo(RuleError.UNKNOWN_UNIT)
        assertThat(Rules.apply(moved, Action.React(1, ReactionType.OVERWATCH), catalog).error).isEqualTo(RuleError.REACTION_NOT_AVAILABLE)
        assertThat(Rules.apply(moved, Action.React(2, ReactionType.DODGE), catalog).error).isEqualTo(RuleError.REACTION_NOT_AVAILABLE)
    }

    @Test
    fun `AfterMove avec cout superieur a la reserve est refuse`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), move = 3),
            Fx.unit(2, Side.ENEMY, Fx.row(4), weapon = rifle),
        )
        val pending = PendingDecision.AfterMove(
            side = Side.ENEMY,
            movedUnitId = 1,
            options = listOf(io.github.superjojo79.initiative.engine.model.ReactionOption(2, ReactionType.OVERWATCH, cost = 2)),
        )
        val lowPool = Rules.apply(state, Action.Move(1, Fx.row(1)), catalog).state!!
            .copy(reactionPoints = mapOf(Side.PLAYER to 3, Side.ENEMY to 1), pending = pending)
        assertThat(Rules.apply(lowPool, Action.React(2, ReactionType.OVERWATCH), catalog).error)
            .isEqualTo(RuleError.REACTION_NOT_AVAILABLE)
    }
}
