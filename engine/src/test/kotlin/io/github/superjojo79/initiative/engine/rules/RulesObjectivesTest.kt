package io.github.superjojo79.initiative.engine.rules

import io.github.superjojo79.initiative.engine.model.Action
import io.github.superjojo79.initiative.engine.model.BattleOutcome
import io.github.superjojo79.initiative.engine.model.Beacon
import io.github.superjojo79.initiative.engine.model.Console
import io.github.superjojo79.initiative.engine.model.ConsoleEffect
import io.github.superjojo79.initiative.engine.model.Explosive
import io.github.superjojo79.initiative.engine.model.FeatureType
import io.github.superjojo79.initiative.engine.model.GameEvent
import io.github.superjojo79.initiative.engine.model.Generator
import io.github.superjojo79.initiative.engine.model.ObjectiveDef
import io.github.superjojo79.initiative.engine.model.RuleError
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.model.TerrainType
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class RulesObjectivesTest {

    private val catalog = Fx.catalog()
    private val melee = Fx.weapon(minRange = 1, maxRange = 1)

    // ---------------------------------------------------------------------------------------------
    // Avancement (Rules.objectives)
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `avancement EliminateAll`() {
        val objective = ObjectiveDef.EliminateAll()
        val withEnemy = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0)),
            Fx.unit(2, Side.ENEMY, Fx.row(9)),
            objectives = listOf(objective),
        )
        val progress = Rules.objectives(withEnemy).single()
        assertThat(progress.id).isEqualTo("eliminate_all")
        assertThat(progress.label).isEqualTo(objective.label)
        assertThat(progress.current).isEqualTo(1)
        assertThat(progress.target).isEqualTo(0)
        assertThat(progress.done).isFalse()

        val cleared = Fx.state(Fx.unit(1, Side.PLAYER, Fx.row(0)), objectives = listOf(objective))
        val done = Rules.objectives(cleared).single()
        assertThat(done.current).isEqualTo(0)
        assertThat(done.done).isTrue()
    }

    @Test
    fun `avancement Survive et reprise depuis les objectifs completes`() {
        val objective = ObjectiveDef.Survive(2)
        val early = Fx.state(Fx.unit(1, Side.PLAYER, Fx.row(0)), round = 1, objectives = listOf(objective))
        // Manche 1 en cours : aucune manche terminée, le compteur part de 0.
        val first = Rules.objectives(early).single()
        assertThat(first.current).isEqualTo(0)
        assertThat(first.target).isEqualTo(2)
        assertThat(first.done).isFalse()

        // Manche 2 en cours : une seule manche terminée.
        val mid = Rules.objectives(early.copy(round = 2)).single()
        assertThat(mid.current).isEqualTo(1)
        assertThat(mid.done).isFalse()

        val late = early.copy(round = 3)
        val second = Rules.objectives(late).single()
        assertThat(second.current).isEqualTo(2)
        assertThat(second.done).isTrue()

        // Déjà marqué accompli : `done` reste vrai et le compteur affiche le maximum.
        val flagged = early.copy(completedObjectives = setOf("survive"))
        val flaggedProgress = Rules.objectives(flagged).single()
        assertThat(flaggedProgress.done).isTrue()
        assertThat(flaggedProgress.current).isEqualTo(2)
    }

    @Test
    fun `avancement ReachZone avec et sans tag d unite`() {
        val objective = ObjectiveDef.ReachZone(listOf(Fx.row(3)), Fx.loc("Atteindre la zone"))
        val away = Fx.state(Fx.unit(1, Side.PLAYER, Fx.row(0)), objectives = listOf(objective))
        assertThat(Rules.objectives(away).single().let { it.current to it.done }).isEqualTo(0 to false)

        val arrived = Fx.state(Fx.unit(1, Side.PLAYER, Fx.row(3)), objectives = listOf(objective))
        assertThat(Rules.objectives(arrived).single().let { it.current to it.done }).isEqualTo(1 to true)

        val tagged = ObjectiveDef.ReachZone(listOf(Fx.row(3)), Fx.loc("Zone"), unitTag = "porteur")
        val untaggedUnit = Fx.state(Fx.unit(1, Side.PLAYER, Fx.row(3)), objectives = listOf(tagged))
        assertThat(Rules.objectives(untaggedUnit).single().done).isFalse()
        val carrier = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(3), tags = setOf("porteur")),
            objectives = listOf(tagged),
        )
        assertThat(Rules.objectives(carrier).single().done).isTrue()
    }

    @Test
    fun `avancement DestroyFeature`() {
        val objective = ObjectiveDef.DestroyFeature("cible", Fx.loc("Détruire la cible"))
        val present = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0)),
            battlefield = Fx.field(Fx.row(4) to Fx.tile(feature = Explosive(1, tag = "cible"))),
            objectives = listOf(objective),
        )
        assertThat(Rules.objectives(present).single().let { it.current to it.done }).isEqualTo(0 to false)
        val absent = Fx.state(Fx.unit(1, Side.PLAYER, Fx.row(0)), objectives = listOf(objective))
        assertThat(Rules.objectives(absent).single().let { it.current to it.done }).isEqualTo(1 to true)
    }

    @Test
    fun `avancement HackConsole`() {
        val objective = ObjectiveDef.HackConsole("console", Fx.loc("Pirater la console"))
        val unused = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0)),
            battlefield = Fx.field(
                Fx.row(4) to Fx.tile(feature = Console(1, tag = "console", effect = ConsoleEffect.TOGGLE_BRIDGE)),
            ),
            objectives = listOf(objective),
        )
        assertThat(Rules.objectives(unused).single().let { it.current to it.done }).isEqualTo(0 to false)
        val used = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0)),
            battlefield = Fx.field(
                Fx.row(4) to Fx.tile(
                    feature = Console(1, tag = "console", effect = ConsoleEffect.TOGGLE_BRIDGE, used = true),
                ),
            ),
            objectives = listOf(objective),
        )
        assertThat(Rules.objectives(used).single().let { it.current to it.done }).isEqualTo(1 to true)
        // Console utilisée mais avec un autre tag : non comptabilisée.
        val wrongTag = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0)),
            battlefield = Fx.field(
                Fx.row(4) to Fx.tile(
                    feature = Console(1, tag = "autre", effect = ConsoleEffect.TOGGLE_BRIDGE, used = true),
                ),
            ),
            objectives = listOf(objective),
        )
        assertThat(Rules.objectives(wrongTag).single().done).isFalse()
    }

    @Test
    fun `avancement ProtectFeature`() {
        val objective = ObjectiveDef.ProtectFeature("balise", 2, Fx.loc("Protéger la balise"))
        val beaconField = Fx.field(Fx.row(4) to Fx.tile(feature = Beacon(50, tag = "balise")))
        val early = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0)),
            battlefield = beaconField,
            round = 1,
            objectives = listOf(objective),
        )
        // Manche 1 en cours : aucune manche terminée, le compteur part de 0.
        assertThat(Rules.objectives(early).single().let { it.current to it.done }).isEqualTo(0 to false)
        // Manche 2 en cours : une seule manche terminée.
        assertThat(Rules.objectives(early.copy(round = 2)).single().let { it.current to it.done })
            .isEqualTo(1 to false)
        val late = early.copy(round = 3)
        assertThat(Rules.objectives(late).single().let { it.current to it.done }).isEqualTo(2 to true)
        val destroyed = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0)),
            round = 3,
            objectives = listOf(objective),
        )
        assertThat(Rules.objectives(destroyed).single().let { it.current to it.done }).isEqualTo(0 to false)
    }

    @Test
    fun `avancement ProtectFeature sur six manches - 0 sur 6 au depart puis 6 sur 6`() {
        val objective = ObjectiveDef.ProtectFeature("relais", 6, Fx.loc("Protéger le générateur-relais 6 manches"))
        val battlefield = Fx.field(
            Fx.row(4) to Fx.tile(feature = Generator(1, tag = "relais", side = Side.PLAYER)),
        )
        val start = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0)),
            battlefield = battlefield,
            round = 1,
            objectives = listOf(objective),
        )
        assertThat(Rules.objectives(start).single().let { Triple(it.current, it.target, it.done) })
            .isEqualTo(Triple(0, 6, false))
        // Manche 4 en cours : trois manches terminées.
        assertThat(Rules.objectives(start.copy(round = 4)).single().let { Triple(it.current, it.target, it.done) })
            .isEqualTo(Triple(3, 6, false))
        // Six manches terminées : `round == 7`, objectif marqué accompli.
        val won = start.copy(round = 7, completedObjectives = setOf("protect"))
        assertThat(Rules.objectives(won).single().let { Triple(it.current, it.target, it.done) })
            .isEqualTo(Triple(6, 6, true))
    }

    @Test
    fun `avancement KillArchetype`() {
        val objective = ObjectiveDef.KillArchetype("xylar", 2, Fx.loc("Éliminer 2 Xylar"))
        val surviving = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0)),
            Fx.unit(2, Side.ENEMY, Fx.row(9), tags = setOf("arch:xylar")),
            completedObjectives = setOf("killarch:xylar:4"),
            objectives = listOf(objective),
        )
        assertThat(Rules.objectives(surviving).single().let { it.current to it.done }).isEqualTo(1 to false)
        val oneKill = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0)),
            Fx.unit(3, Side.ENEMY, Fx.row(8)),
            completedObjectives = setOf("killarch:xylar:4"),
            objectives = listOf(objective),
        )
        assertThat(Rules.objectives(oneKill).single().let { it.current to it.done }).isEqualTo(1 to false)
        val twoKills = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0)),
            completedObjectives = setOf("killarch:xylar:2", "killarch:xylar:4"),
            objectives = listOf(objective),
        )
        assertThat(Rules.objectives(twoKills).single().let { it.current to it.done }).isEqualTo(2 to true)
    }

    // ---------------------------------------------------------------------------------------------
    // Évaluation et fin de partie
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `victoire par elimination et ordre des evenements`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0)),
            Fx.unit(2, Side.ENEMY, Fx.row(1), hp = 1, weapon = melee),
            objectives = listOf(ObjectiveDef.EliminateAll()),
            reactionPoints = 0,
        )
        val result = Rules.apply(state, Action.Attack(1, Fx.row(1)), catalog)
        assertThat(result.ok).isTrue()
        val after = result.state!!
        assertThat(after.outcome).isEqualTo(BattleOutcome.VICTORY)
        assertThat(after.activeUnitId).isNull()
        assertThat(after.pending).isNull()
        assertThat(after.completedObjectives).contains("eliminate_all", "killed:2")
        assertThat(result.events).contains(GameEvent.ObjectiveCompleted("eliminate_all"))
        assertThat(result.events).contains(GameEvent.GameEnded(BattleOutcome.VICTORY))
        val destroyed = result.events.indexOfFirst { it is GameEvent.UnitDestroyed && it.unitId == 2 }
        val completed = result.events.indexOf(GameEvent.ObjectiveCompleted("eliminate_all"))
        val ended = result.events.indexOf(GameEvent.GameEnded(BattleOutcome.VICTORY))
        assertThat(destroyed).isGreaterThanOrEqualTo(0)
        assertThat(completed).isGreaterThan(destroyed)
        assertThat(ended).isGreaterThan(completed)
        assertThat(Rules.objectives(after).single().done).isTrue()
        // Partie terminée : les actions suivantes sont refusées.
        assertThat(Rules.apply(after, Action.EndActivation(1), catalog).error)
            .isEqualTo(RuleError.GAME_OVER)
    }

    @Test
    fun `victoire par piratage de console`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0)),
            Fx.unit(2, Side.ENEMY, Fx.row(9), weapon = melee),
            battlefield = Fx.field(
                Fx.row(1) to Fx.tile(
                    feature = Console(20, tag = "console", effect = ConsoleEffect.TOGGLE_BRIDGE),
                ),
            ),
            objectives = listOf(ObjectiveDef.HackConsole("console", Fx.loc("Pirater la console"))),
        )
        val result = Rules.apply(state, Action.Interact(1, Fx.row(1)), catalog)
        assertThat(result.ok).isTrue()
        val after = result.state!!
        assertThat(after.outcome).isEqualTo(BattleOutcome.VICTORY)
        assertThat(after.activeUnitId).isNull()
        assertThat(after.completedObjectives).contains("hack")
        assertThat(result.events).contains(
            GameEvent.ConsoleUsed(Fx.row(1), 20),
            GameEvent.ObjectiveCompleted("hack"),
            GameEvent.GameEnded(BattleOutcome.VICTORY),
        )
    }

    @Test
    fun `victoire par destruction de l element cible`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0)),
            Fx.unit(2, Side.ENEMY, Fx.row(9), weapon = melee),
            battlefield = Fx.field(Fx.row(1) to Fx.tile(feature = Explosive(60, tag = "cible", hp = 4))),
            objectives = listOf(ObjectiveDef.DestroyFeature("cible", Fx.loc("Détruire la cible"))),
        )
        val result = Rules.apply(state, Action.Attack(1, Fx.row(1)), catalog)
        assertThat(result.ok).isTrue()
        val after = result.state!!
        assertThat(after.featureAt(Fx.row(1))).isNull()
        assertThat(after.battlefield.tile(Fx.row(1))!!.terrain).isEqualTo(TerrainType.DEBRIS)
        // L'explosion touche aussi le tireur (à 1 hex du centre), sans attribution de dégâts.
        assertThat(after.unit(1)!!.hp).isEqualTo(6)
        assertThat(after.outcome).isEqualTo(BattleOutcome.VICTORY)
        assertThat(after.completedObjectives).contains("destroy")
        assertThat(result.events).contains(
            GameEvent.FeatureDestroyed(Fx.row(1), 60, FeatureType.EXPLOSIVE),
            GameEvent.Explosion(Fx.row(1), 1),
            GameEvent.ObjectiveCompleted("destroy"),
            GameEvent.GameEnded(BattleOutcome.VICTORY),
        )
    }

    @Test
    fun `victoire en atteignant la zone avec le porteur du tag`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), tags = setOf("porteur")),
            Fx.unit(2, Side.ENEMY, Fx.row(9), weapon = melee),
            objectives = listOf(
                ObjectiveDef.ReachZone(listOf(Fx.row(1)), Fx.loc("Zone"), unitTag = "porteur"),
            ),
        )
        val result = Rules.apply(state, Action.Move(1, Fx.row(1)), catalog)
        assertThat(result.ok).isTrue()
        val after = result.state!!
        assertThat(after.unit(1)!!.pos).isEqualTo(Fx.row(1))
        assertThat(after.outcome).isEqualTo(BattleOutcome.VICTORY)
        assertThat(after.activeUnitId).isNull()
        assertThat(after.completedObjectives).contains("reach")
        assertThat(result.events).contains(
            GameEvent.ObjectiveCompleted("reach"),
            GameEvent.GameEnded(BattleOutcome.VICTORY),
        )
    }

    @Test
    fun `defaite si le porteur exige par une zone a atteindre n existe plus`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0)),
            Fx.unit(2, Side.ENEMY, Fx.row(9), weapon = melee),
            objectives = listOf(
                ObjectiveDef.ReachZone(listOf(Fx.row(3)), Fx.loc("Zone"), unitTag = "porteur"),
            ),
        )
        val result = Rules.apply(state, Action.Move(1, Fx.row(1)), catalog)
        assertThat(result.ok).isTrue()
        val after = result.state!!
        assertThat(after.outcome).isEqualTo(BattleOutcome.DEFEAT)
        assertThat(after.activeUnitId).isNull()
        assertThat(after.pending).isNull()
        assertThat(result.events).contains(GameEvent.GameEnded(BattleOutcome.DEFEAT))
        assertThat(result.events).noneMatch { it is GameEvent.GameEnded && it.outcome == BattleOutcome.VICTORY }
    }

    @Test
    fun `defaite a la mort du dernier combattant sur du plasma`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), hp = 2),
            Fx.unit(2, Side.ENEMY, Fx.row(9), weapon = melee),
            battlefield = Fx.field(Fx.row(1) to Fx.tile(TerrainType.PLASMA)),
        )
        val result = Rules.apply(state, Action.Move(1, Fx.row(1)), catalog)
        assertThat(result.ok).isTrue()
        val after = result.state!!
        assertThat(after.unit(1)).isNull()
        assertThat(after.outcome).isEqualTo(BattleOutcome.DEFEAT)
        assertThat(after.activeUnitId).isNull()
        // L'activation mortelle passe la main au camp adverse avant l'évaluation.
        assertThat(after.activeSide).isEqualTo(Side.ENEMY)
        assertThat(result.events).contains(
            GameEvent.HazardDamage(1, Fx.row(1), 2),
            GameEvent.UnitDestroyed(1, Fx.row(1), "test"),
            GameEvent.ActivationEnded(1),
            GameEvent.GameEnded(BattleOutcome.DEFEAT),
        )
    }

    @Test
    fun `defaite prioritaire sur une victoire simultanee`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), hp = 2),
            battlefield = Fx.field(Fx.row(1) to Fx.tile(TerrainType.PLASMA)),
            objectives = listOf(ObjectiveDef.EliminateAll()),
        )
        val result = Rules.apply(state, Action.Move(1, Fx.row(1)), catalog)
        assertThat(result.ok).isTrue()
        val after = result.state!!
        assertThat(after.outcome).isEqualTo(BattleOutcome.DEFEAT)
        assertThat(after.round).isEqualTo(2)
        assertThat(after.completedObjectives).contains("eliminate_all")
        assertThat(result.events).contains(GameEvent.ObjectiveCompleted("eliminate_all"))
        assertThat(result.events).contains(GameEvent.GameEnded(BattleOutcome.DEFEAT))
        assertThat(result.events).noneMatch { it is GameEvent.GameEnded && it.outcome == BattleOutcome.VICTORY }
    }

    @Test
    fun `aucune evaluation si la partie est deja terminee`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0)),
            round = 5,
            objectives = listOf(ObjectiveDef.Survive(1)),
            outcome = BattleOutcome.VICTORY,
        )
        val ctx = RuleContext(catalog, state)
        Objectives.evaluate(ctx)
        assertThat(ctx.state.completedObjectives).isEmpty()
        assertThat(ctx.events).isEmpty()
    }

    @Test
    fun `evaluation sans objectif ni condition de victoire`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0)),
            Fx.unit(2, Side.ENEMY, Fx.row(9)),
        )
        val ctx = RuleContext(catalog, state)
        Objectives.evaluate(ctx)
        assertThat(ctx.state.outcome).isNull()
        assertThat(ctx.events).isEmpty()
    }
}
