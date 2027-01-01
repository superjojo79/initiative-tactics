package io.github.superjojo79.initiative.engine.rules

import io.github.superjojo79.initiative.engine.battle.BattleFactory
import io.github.superjojo79.initiative.engine.campaign.RosterUnit
import io.github.superjojo79.initiative.engine.catalog.Catalogue
import io.github.superjojo79.initiative.engine.model.Action
import io.github.superjojo79.initiative.engine.model.ApplyResult
import io.github.superjojo79.initiative.engine.model.BattleOutcome
import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.engine.model.Beacon
import io.github.superjojo79.initiative.engine.model.GameEvent
import io.github.superjojo79.initiative.engine.model.Generator
import io.github.superjojo79.initiative.engine.model.ObjectiveDef
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.model.StatusType
import io.github.superjojo79.initiative.engine.model.TerrainType
import io.github.superjojo79.initiative.engine.model.Turret
import io.github.superjojo79.initiative.engine.model.UnitTrait
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class RulesRoundEndTest {

    private val catalog = Fx.catalog()
    private val melee = Fx.weapon(minRange = 1, maxRange = 1)

    /** Termine la manche en enchaînant les fins d'activation de toutes les unités activables. */
    private fun endRoundViaEndActivations(state: BattleState): ApplyResult {
        var current = state
        val collected = ArrayList<GameEvent>()
        repeat(state.units.size + 2) {
            val side = current.activeSide
            val candidate = current.units.values
                .filter { it.alive && it.side == side && !it.activated && it.id != current.activeUnitId }
                .minByOrNull { it.id }
                ?: error("aucune unité activable pour $side")
            val result = Rules.apply(current, Action.EndActivation(candidate.id), catalog)
            check(result.ok) { "échec inattendu ${result.error}" }
            val next = result.state!!
            collected.addAll(result.events)
            if (next.round > state.round) {
                return ApplyResult.success(next, collected)
            }
            current = next
        }
        error("la manche ne s'est pas terminée")
    }

    @Test
    fun `fin de manche - tour, initiative, reserves et evenements`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), initiative = 5),
            Fx.unit(2, Side.ENEMY, Fx.row(9), initiative = 3, weapon = melee),
            round = 1,
            firstSide = Side.PLAYER,
            activeSide = Side.PLAYER,
            reactionPoints = 0,
            reactionMax = 4,
        )
        val result = endRoundViaEndActivations(state)
        val after = result.state!!
        assertThat(after.round).isEqualTo(2)
        assertThat(after.firstSide).isEqualTo(Side.PLAYER)
        assertThat(after.activeSide).isEqualTo(Side.PLAYER)
        assertThat(after.activeUnitId).isNull()
        assertThat(after.pending).isNull()
        assertThat(after.reactionPoints[Side.PLAYER]).isEqualTo(4)
        assertThat(after.reactionPoints[Side.ENEMY]).isEqualTo(4)
        assertThat(after.unit(1)!!.activated).isFalse()
        assertThat(after.unit(1)!!.pa).isEqualTo(0)
        assertThat(after.unit(2)!!.activated).isFalse()
        assertThat(after.unit(2)!!.pa).isEqualTo(0)

        val ended = result.events.indexOf(GameEvent.RoundEnded(1))
        val started = result.events.indexOf(GameEvent.RoundStarted(2, Side.PLAYER))
        val refillPlayer = result.events.indexOf(GameEvent.ReactionPoolRefilled(Side.PLAYER, 4))
        val refillEnemy = result.events.indexOf(GameEvent.ReactionPoolRefilled(Side.ENEMY, 4))
        assertThat(ended).isGreaterThanOrEqualTo(0)
        assertThat(started).isGreaterThan(ended)
        assertThat(refillPlayer).isGreaterThan(started)
        assertThat(refillEnemy).isGreaterThan(refillPlayer)
    }

    @Test
    fun `initiative ennemie superieure - le camp ennemi ouvre la manche`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), initiative = 2),
            Fx.unit(2, Side.ENEMY, Fx.row(9), initiative = 7, weapon = melee),
            firstSide = Side.PLAYER,
            activeSide = Side.PLAYER,
        )
        val after = endRoundViaEndActivations(state).state!!
        assertThat(after.round).isEqualTo(2)
        assertThat(after.firstSide).isEqualTo(Side.ENEMY)
        assertThat(after.activeSide).isEqualTo(Side.ENEMY)
    }

    @Test
    fun `egalite d initiative - le camp qui ouvrait cede la main`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), initiative = 5),
            Fx.unit(2, Side.ENEMY, Fx.row(9), initiative = 5, weapon = melee),
            firstSide = Side.PLAYER,
            activeSide = Side.PLAYER,
        )
        val result = endRoundViaEndActivations(state)
        assertThat(result.state!!.firstSide).isEqualTo(Side.ENEMY)
        assertThat(result.state.activeSide).isEqualTo(Side.ENEMY)
        assertThat(result.events).contains(GameEvent.RoundStarted(2, Side.ENEMY))

        val enemyFirst = state.copy(firstSide = Side.ENEMY, activeSide = Side.ENEMY)
        val flipped = endRoundViaEndActivations(enemyFirst).state!!
        assertThat(flipped.firstSide).isEqualTo(Side.PLAYER)
        assertThat(flipped.activeSide).isEqualTo(Side.PLAYER)
    }

    @Test
    fun `brulures et plasma en fin de manche`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), statuses = mapOf(StatusType.BURNING to 2)),
            Fx.unit(2, Side.ENEMY, Fx.row(1), weapon = melee),
            Fx.unit(3, Side.PLAYER, Fx.row(2), traits = setOf(UnitTrait.CLIMBER)),
            Fx.unit(4, Side.ENEMY, Fx.row(8), weapon = melee, statuses = mapOf(StatusType.BURNING to 1)),
            battlefield = Fx.field(
                Fx.row(1) to Fx.tile(TerrainType.PLASMA),
                Fx.row(2) to Fx.tile(TerrainType.PLASMA),
            ),
        )
        val result = endRoundViaEndActivations(state)
        val after = result.state!!
        // Brûlure : 2 dégâts puis durée décrémentée.
        assertThat(after.unit(1)!!.hp).isEqualTo(8)
        assertThat(after.unit(1)!!.statuses).containsExactlyEntriesOf(mapOf(StatusType.BURNING to 1))
        assertThat(after.unit(4)!!.hp).isEqualTo(8)
        assertThat(after.unit(4)!!.statuses).isEmpty()
        // Plasma : 2 dégâts, immunité du grimpeur.
        assertThat(after.unit(2)!!.hp).isEqualTo(8)
        assertThat(after.unit(3)!!.hp).isEqualTo(10)

        val burn1 = result.events.indexOf(GameEvent.HazardDamage(1, Fx.row(0), 2))
        val burn4 = result.events.indexOf(GameEvent.HazardDamage(4, Fx.row(8), 2))
        val plasma2 = result.events.indexOf(GameEvent.HazardDamage(2, Fx.row(1), 2))
        assertThat(burn1).isGreaterThanOrEqualTo(0)
        assertThat(burn4).isGreaterThan(burn1)
        assertThat(plasma2).isGreaterThan(burn4)
        assertThat(result.events).noneMatch { it is GameEvent.HazardDamage && it.unitId == 3 }
        assertThat(result.events).anyMatch {
            it is GameEvent.AttackResolved && it.targetUnitId == 1 && it.sourceName == "Brûlure" && it.attackerId == -1
        }
        assertThat(result.events).anyMatch {
            it is GameEvent.AttackResolved && it.targetUnitId == 2 && it.sourceName == "Plasma" && it.attackerId == -1
        }
        assertThat(after.stats[1]?.damageDealt ?: 0).isEqualTo(0)
    }

    @Test
    fun `brulure mortelle en fin de manche - defaite`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), hp = 2, statuses = mapOf(StatusType.BURNING to 1)),
            Fx.unit(2, Side.ENEMY, Fx.row(9), weapon = melee),
        )
        val result = endRoundViaEndActivations(state)
        val after = result.state!!
        assertThat(after.unit(1)).isNull()
        assertThat(after.unit(2)).isNotNull()
        assertThat(after.round).isEqualTo(2)
        assertThat(after.outcome).isEqualTo(BattleOutcome.DEFEAT)
        assertThat(result.events).contains(
            GameEvent.HazardDamage(1, Fx.row(0), 2),
            GameEvent.UnitDestroyed(1, Fx.row(0), "test"),
            GameEvent.GameEnded(BattleOutcome.DEFEAT),
        )
    }

    @Test
    fun `les tourelles tirent sur l ennemi le plus proche`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0)),
            Fx.unit(3, Side.PLAYER, Fx.row(2)),
            Fx.unit(2, Side.ENEMY, Fx.row(9), weapon = melee),
            battlefield = Fx.field(
                Fx.row(3) to Fx.tile(feature = Turret(30, side = Side.ENEMY, power = 3, range = 4, active = true)),
                Fx.row(4) to Fx.tile(feature = Turret(31, side = Side.ENEMY, power = 3, range = 4, active = false)),
                Fx.row(8) to Fx.tile(feature = Turret(32, side = Side.PLAYER, power = 3, range = 4, active = true)),
                Fx.row(6) to Fx.tile(feature = Turret(33, side = Side.ENEMY, hp = 0, power = 3, range = 4)),
            ),
        )
        val result = endRoundViaEndActivations(state)
        val after = result.state!!
        // Tourelle ennemie 30 : l'unité 3 (distance 1) est plus proche que l'unité 1 (distance 3).
        assertThat(after.unit(3)!!.hp).isEqualTo(7)
        assertThat(after.unit(1)!!.hp).isEqualTo(10)
        // Tourelle alliée 32 : touche l'ennemi 2 à distance 1.
        assertThat(after.unit(2)!!.hp).isEqualTo(7)
        // Les tourelles inactives ou détruites (31, 33) n'ont rien touché de plus.
        assertThat(result.events).anyMatch {
            it is GameEvent.AttackResolved && it.attackerId == -1 && it.targetUnitId == 3 &&
                it.sourceId == "turret:30" && it.sourceName == "Tourelle" && it.power == 3 && it.hpLost == 3
        }
        assertThat(result.events).anyMatch {
            it is GameEvent.AttackResolved && it.targetUnitId == 2 && it.sourceId == "turret:32"
        }
        assertThat(result.events).noneMatch { it is GameEvent.AttackResolved && it.targetUnitId == 1 }
        // Aucune statistique attribuée à un tireur inexistant.
        assertThat(after.stats[3]).isNull()
        assertThat(after.stats[2]).isNull()
    }

    @Test
    fun `tourelle ignore les cibles hors de portee ou sans ligne de vue`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0)),
            Fx.unit(2, Side.ENEMY, Fx.row(9), weapon = melee),
            battlefield = Fx.field(
                Fx.row(1) to Fx.tile(TerrainType.CRYSTAL),
                Fx.row(2) to Fx.tile(feature = Turret(30, side = Side.ENEMY, range = 4)),
                Fx.row(6) to Fx.tile(feature = Turret(31, side = Side.ENEMY, range = 2)),
            ),
        )
        val result = endRoundViaEndActivations(state)
        assertThat(result.state!!.unit(1)!!.hp).isEqualTo(10)
        assertThat(result.events).noneMatch { it is GameEvent.AttackResolved && it.sourceId.startsWith("turret:") }
    }

    @Test
    fun `a distance egale la tourelle vise la cible la plus proche du centre`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(7)),
            Fx.unit(3, Side.PLAYER, Fx.cell(3, 1)),
            Fx.unit(2, Side.ENEMY, Fx.row(9), weapon = melee),
            battlefield = Fx.field(Fx.row(5) to Fx.tile(feature = Turret(30, side = Side.ENEMY, power = 3, range = 4))),
        )
        val after = endRoundViaEndActivations(state).state!!
        // Les unités 1 (en 7) et 3 (en (3, 1)) sont à 2 hexes de la tourelle en (5, 0) ; l'unité 3 est plus
        // proche du centre de la carte (Hex(3, 5)) : distance 4 contre 5.
        assertThat(after.unit(3)!!.hp).isEqualTo(7)
        assertThat(after.unit(1)!!.hp).isEqualTo(10)
    }

    @Test
    fun `decrement des statuts et recharges, regeneration des boucliers`() {
        val state = Fx.state(
            Fx.unit(
                1,
                Side.PLAYER,
                Fx.row(0),
                shield = 2,
                maxShield = 5,
                shieldRegen = 2,
                reactionsUsed = 1,
                pa = 1,
                statuses = mapOf(StatusType.MARKED to 2, StatusType.SLOWED to 1),
                cooldowns = mapOf("apt" to 3, "apt2" to 1),
            ),
            Fx.unit(
                2,
                Side.ENEMY,
                Fx.row(9),
                weapon = melee,
                shield = 5,
                maxShield = 5,
                shieldRegen = 2,
                reactionsUsed = 1,
            ),
        )
        val after = endRoundViaEndActivations(state).state!!
        val u1 = after.unit(1)!!
        assertThat(u1.statuses).containsExactlyEntriesOf(mapOf(StatusType.MARKED to 1))
        assertThat(u1.cooldowns).containsExactlyEntriesOf(mapOf("apt" to 2))
        assertThat(u1.shield).isEqualTo(4)
        assertThat(u1.reactionsUsed).isEqualTo(0)
        assertThat(u1.activated).isFalse()
        assertThat(u1.pa).isEqualTo(0)
        val u2 = after.unit(2)!!
        assertThat(u2.shield).isEqualTo(5)
        assertThat(u2.reactionsUsed).isEqualTo(0)
    }

    @Test
    fun `Survive et ProtectFeature sont evalues en fin de manche`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0)),
            Fx.unit(2, Side.ENEMY, Fx.row(9), weapon = melee),
            battlefield = Fx.field(Fx.row(4) to Fx.tile(feature = Beacon(50, tag = "balise"))),
            round = 1,
            objectives = listOf(
                ObjectiveDef.Survive(1),
                ObjectiveDef.ProtectFeature("balise", 1, Fx.loc("Protéger la balise")),
            ),
        )
        val result = endRoundViaEndActivations(state)
        val after = result.state!!
        assertThat(after.round).isEqualTo(2)
        assertThat(after.outcome).isEqualTo(BattleOutcome.VICTORY)
        assertThat(after.activeUnitId).isNull()
        assertThat(after.completedObjectives).contains("survive", "protect")
        val started = result.events.indexOf(GameEvent.RoundStarted(2, Side.PLAYER))
        val survive = result.events.indexOf(GameEvent.ObjectiveCompleted("survive"))
        val protect = result.events.indexOf(GameEvent.ObjectiveCompleted("protect"))
        val ended = result.events.indexOf(GameEvent.GameEnded(BattleOutcome.VICTORY))
        assertThat(survive).isGreaterThan(started)
        assertThat(protect).isGreaterThan(survive)
        assertThat(ended).isGreaterThan(protect)
    }

    @Test
    fun `ProtectFeature detruit - defaite prioritaire sur la survie accomplie`() {
        // Fin de manche 1 (round == 2) : la balise protégée a disparu avant l'accomplissement.
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0)),
            Fx.unit(2, Side.ENEMY, Fx.row(9), weapon = melee),
            round = 2,
            objectives = listOf(
                ObjectiveDef.Survive(1),
                ObjectiveDef.ProtectFeature("balise", 1, Fx.loc("Protéger la balise")),
            ),
        )
        val ctx = RuleContext(catalog, state)
        Objectives.evaluate(ctx)
        val after = ctx.state
        // La perte de l'élément protégé avant l'accomplissement de l'objectif scelle la défaite,
        // même si la survie est accomplie et que l'unité joueur est toujours en vie.
        assertThat(after.units.values.any { it.alive && it.side == Side.PLAYER }).isTrue()
        assertThat(after.outcome).isEqualTo(BattleOutcome.DEFEAT)
        assertThat(after.completedObjectives).contains("survive")
        assertThat(after.completedObjectives).doesNotContain("protect")
        assertThat(ctx.events).contains(GameEvent.ObjectiveCompleted("survive"))
        assertThat(ctx.events).contains(GameEvent.GameEnded(BattleOutcome.DEFEAT))
        assertThat(ctx.events).noneMatch { it is GameEvent.ObjectiveCompleted && it.objectiveId == "protect" }
        assertThat(ctx.events).noneMatch { it is GameEvent.GameEnded && it.outcome == BattleOutcome.VICTORY }
    }

    // ---------------------------------------------------------------------------------------------
    // Mission 6 — générateur-relais protégé six manches
    // ---------------------------------------------------------------------------------------------

    /** Objectif réel de la mission 6 (`ProtectFeature("relais", 6)`). */
    private fun mission6Objectives(): List<ObjectiveDef> {
        val mission = Catalogue.jeu.mission("m06_balise") ?: error("mission 6 absente du catalogue")
        assertThat(mission.objectives).containsExactly(
            ObjectiveDef.ProtectFeature(
                featureTag = "relais",
                rounds = 6,
                label = mission.objectives.single().label,
            ),
        )
        return mission.objectives
    }

    /** État contrôlé portant l'objectif réel de la mission 6 et un générateur-relais côté joueur. */
    private fun mission6State(
        round: Int = 1,
        relayHp: Int = 8,
    ): BattleState = Fx.state(
        Fx.unit(1, Side.PLAYER, Fx.row(0)),
        Fx.unit(2, Side.ENEMY, Fx.row(9), weapon = melee),
        battlefield = Fx.field(
            Fx.row(4) to Fx.tile(feature = Generator(1, tag = "relais", side = Side.PLAYER, hp = relayHp, maxHp = 8)),
        ),
        round = round,
        objectives = mission6Objectives(),
    )

    @Test
    fun `mission 6 - compteur initial 0 sur 6 sur l etat de mission reel`() {
        val mission = Catalogue.jeu.mission("m06_balise") ?: error("mission 6 absente du catalogue")
        val roster = listOf("legionnaire", "sapeur", "eclaireur", "briseur").mapIndexed { index, archetypeId ->
            RosterUnit(id = index, archetypeId = archetypeId)
        }
        val battle = BattleFactory.mission(Catalogue.jeu, roster, mission)
        assertThat(battle.round).isEqualTo(1)
        assertThat(battle.hexOfFeatureTag("relais")).isNotNull()
        val progress = Rules.objectives(battle).single()
        assertThat(progress.id).isEqualTo("protect")
        assertThat(progress.current).isEqualTo(0)
        assertThat(progress.target).isEqualTo(6)
        assertThat(progress.done).isFalse()
    }

    @Test
    fun `mission 6 - relais detruit avant la fin - defaite malgre des unites survivantes`() {
        val state = mission6State().copy(activeSide = Side.ENEMY)
        // L'ennemi se place au contact du relais et frappe assez fort pour le detruire en un tir.
        val attacker = state.unit(2)!!.copy(
            pos = Fx.row(5),
            weapon = Fx.weapon(power = 8, minRange = 1, maxRange = 1),
            activated = false,
            pa = 0,
        )
        val ready = state.copy(
            units = state.units + (attacker.id to attacker),
            reactionPoints = emptyMap(),
        )
        val result = Rules.apply(ready, Action.Attack(attacker.id, Fx.row(4)), Catalogue.jeu)
        assertThat(result.ok).isTrue()
        val after = result.state!!
        assertThat(after.hexOfFeatureTag("relais")).isNull()
        assertThat(after.units.values.any { it.alive && it.side == Side.PLAYER }).isTrue()
        assertThat(after.outcome).isEqualTo(BattleOutcome.DEFEAT)
        assertThat(after.activeUnitId).isNull()
        assertThat(after.completedObjectives).doesNotContain("protect")
        assertThat(result.events).anyMatch { it is GameEvent.FeatureDestroyed && it.hex == Fx.row(4) }
        assertThat(result.events).contains(GameEvent.GameEnded(BattleOutcome.DEFEAT))
        assertThat(result.events).noneMatch { it is GameEvent.GameEnded && it.outcome == BattleOutcome.VICTORY }
        val progress = Rules.objectives(after).single()
        assertThat(progress.current).isEqualTo(0)
        assertThat(progress.target).isEqualTo(6)
        assertThat(progress.done).isFalse()
    }

    @Test
    fun `mission 6 - relais detruit pendant la sixieme manche - defaite et non victoire`() {
        val state = mission6State(round = 6).copy(activeSide = Side.ENEMY)
        val attacker = state.unit(2)!!.copy(
            pos = Fx.row(5),
            weapon = Fx.weapon(power = 8, minRange = 1, maxRange = 1),
            activated = false,
            pa = 0,
        )
        val ready = state.copy(
            units = state.units + (attacker.id to attacker),
            reactionPoints = emptyMap(),
        )
        val result = Rules.apply(ready, Action.Attack(attacker.id, Fx.row(4)), Catalogue.jeu)
        assertThat(result.ok).isTrue()
        val after = result.state!!
        assertThat(after.hexOfFeatureTag("relais")).isNull()
        // Le relais tombe alors qu'il reste des unités joueur : la destruction prime sur la manche 6.
        assertThat(after.units.values.any { it.alive && it.side == Side.PLAYER }).isTrue()
        assertThat(after.outcome).isEqualTo(BattleOutcome.DEFEAT)
        assertThat(result.events).contains(GameEvent.GameEnded(BattleOutcome.DEFEAT))
        assertThat(result.events).noneMatch { it is GameEvent.GameEnded && it.outcome == BattleOutcome.VICTORY }
    }

    @Test
    fun `mission 6 - victoire a la fin de la sixieme manche relais intact et compteur 6 sur 6`() {
        var current = mission6State()
        val events = ArrayList<GameEvent>()
        assertThat(Rules.objectives(current).single().let { Triple(it.current, it.target, it.done) })
            .isEqualTo(Triple(0, 6, false))

        for (completed in 1..6) {
            val result = endRoundViaEndActivations(current)
            events.addAll(result.events)
            current = result.state!!
            assertThat(current.round).isEqualTo(completed + 1)
            val progress = Rules.objectives(current).single()
            if (completed < 6) {
                assertThat(current.outcome).isNull()
                assertThat(progress.current).isEqualTo(completed)
                assertThat(progress.target).isEqualTo(6)
                assertThat(progress.done).isFalse()
            }
        }

        val after = current
        assertThat(after.hexOfFeatureTag("relais")).isNotNull()
        assertThat(after.round).isEqualTo(7)
        assertThat(after.outcome).isEqualTo(BattleOutcome.VICTORY)
        assertThat(after.completedObjectives).contains("protect")
        val progress = Rules.objectives(after).single()
        assertThat(progress.current).isEqualTo(6)
        assertThat(progress.target).isEqualTo(6)
        assertThat(progress.done).isTrue()
        assertThat(events).contains(
            GameEvent.ObjectiveCompleted("protect"),
            GameEvent.GameEnded(BattleOutcome.VICTORY),
        )
        val objectiveIndex = events.indexOf(GameEvent.ObjectiveCompleted("protect"))
        val endedIndex = events.indexOf(GameEvent.GameEnded(BattleOutcome.VICTORY))
        assertThat(endedIndex).isGreaterThan(objectiveIndex)
    }
}
