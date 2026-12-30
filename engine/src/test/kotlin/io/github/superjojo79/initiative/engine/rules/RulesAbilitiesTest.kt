package io.github.superjojo79.initiative.engine.rules

import io.github.superjojo79.initiative.engine.catalog.AbilityDef
import io.github.superjojo79.initiative.engine.catalog.AbilityKind
import io.github.superjojo79.initiative.engine.catalog.Catalog
import io.github.superjojo79.initiative.engine.catalog.StatusFilter
import io.github.superjojo79.initiative.engine.model.Action
import io.github.superjojo79.initiative.engine.model.Barrier
import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.engine.model.DamageKind
import io.github.superjojo79.initiative.engine.model.FeatureType
import io.github.superjojo79.initiative.engine.model.GameEvent
import io.github.superjojo79.initiative.engine.model.Hex
import io.github.superjojo79.initiative.engine.model.PendingDecision
import io.github.superjojo79.initiative.engine.model.ReactionType
import io.github.superjojo79.initiative.engine.model.RuleError
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.model.StatusType
import io.github.superjojo79.initiative.engine.model.TerrainType
import io.github.superjojo79.initiative.engine.model.Turret
import io.github.superjojo79.initiative.engine.model.UnitState
import io.github.superjojo79.initiative.engine.model.UnitTrait
import io.github.superjojo79.initiative.engine.model.Weapon
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class RulesAbilitiesTest {

    private val melee = Fx.weapon(minRange = 1, maxRange = 1)
    private val rifle = Fx.weapon(power = 4, minRange = 1, maxRange = 4)

    private fun caster(
        ability: AbilityDef,
        pos: Hex = Fx.row(0),
        hp: Int = 10,
        maxHp: Int = hp,
        shield: Int = 0,
        maxShield: Int = 0,
        traits: Set<UnitTrait> = emptySet(),
        statuses: Map<StatusType, Int> = emptyMap(),
        cooldowns: Map<String, Int> = emptyMap(),
        maxPa: Int = 2,
        extraAbilities: List<String> = emptyList(),
    ): UnitState = Fx.unit(
        1,
        Side.PLAYER,
        pos,
        hp = hp,
        maxHp = maxHp,
        shield = shield,
        maxShield = maxShield,
        traits = traits,
        statuses = statuses,
        cooldowns = cooldowns,
        maxPa = maxPa,
        abilityIds = listOf(ability.id) + extraAbilities,
        weapon = rifle,
    )

    private fun enemy(
        id: Int = 2,
        pos: Hex = Fx.row(2),
        hp: Int = 10,
        maxHp: Int = hp,
        armor: Int = 0,
        shield: Int = 0,
        maxShield: Int = 0,
        weapon: Weapon = melee,
        statuses: Map<StatusType, Int> = emptyMap(),
        traits: Set<UnitTrait> = emptySet(),
    ): UnitState = Fx.unit(
        id,
        Side.ENEMY,
        pos,
        hp = hp,
        maxHp = maxHp,
        armor = armor,
        shield = shield,
        maxShield = maxShield,
        weapon = weapon,
        statuses = statuses,
        traits = traits,
    )

    private fun ally(
        id: Int = 3,
        pos: Hex = Fx.row(1),
        hp: Int = 10,
        maxHp: Int = hp,
        shield: Int = 0,
        maxShield: Int = 0,
        weapon: Weapon = melee,
        traits: Set<UnitTrait> = emptySet(),
    ): UnitState = Fx.unit(
        id,
        Side.PLAYER,
        pos,
        hp = hp,
        maxHp = maxHp,
        shield = shield,
        maxShield = maxShield,
        weapon = weapon,
        traits = traits,
    )

    private fun single(ability: AbilityDef, vararg archetypes: io.github.superjojo79.initiative.engine.catalog.ArchetypeDef): Catalog =
        Fx.catalog(ability, archetypes = archetypes.toList())

    // ---------------------------------------------------------------------------------------------
    // Validation commune
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `aptitude inconnue ou non apprise`() {
        val ability = Fx.ability("apt", AbilityKind.MARK)
        val catalog = single(ability)
        val state = Fx.state(caster(ability, extraAbilities = emptyList()), enemy())
        assertThat(Rules.apply(state, Action.UseAbility(1, "inconnue", Fx.row(2)), catalog).error)
            .isEqualTo(RuleError.UNKNOWN_ABILITY)
        val learned = state.copy(units = state.units + (1 to state.unit(1)!!.copy(abilityIds = listOf("fantome"))))
        assertThat(Rules.apply(learned, Action.UseAbility(1, "fantome", Fx.row(2)), catalog).error)
            .isEqualTo(RuleError.UNKNOWN_ABILITY)
    }

    @Test
    fun `cout en PA insuffisant et rechargement`() {
        val ability = Fx.ability("apt", AbilityKind.MARK, costPa = 3)
        val catalog = single(ability)
        val state = Fx.state(caster(ability, maxPa = 2), enemy())
        assertThat(Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(2)), catalog).error)
            .isEqualTo(RuleError.NOT_ENOUGH_PA)
        val cheap = Fx.ability("apt", AbilityKind.MARK)
        val cheapCatalog = single(cheap)
        val onCooldown = Fx.state(caster(cheap, cooldowns = mapOf("apt" to 1)), enemy())
        assertThat(Rules.apply(onCooldown, Action.UseAbility(1, "apt", Fx.row(2)), cheapCatalog).error)
            .isEqualTo(RuleError.ON_COOLDOWN)
    }

    @Test
    fun `utilisation stocke la recharge cooldown plus un`() {
        val ability = Fx.ability("apt", AbilityKind.MARK, cooldown = 2)
        val catalog = single(ability)
        val state = Fx.state(caster(ability), enemy())
        val result = Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(2)), catalog)
        assertThat(result.ok).isTrue()
        assertThat(result.state!!.unit(1)!!.cooldowns["apt"]).isEqualTo(3)
        // Une aptitude sans recharge n'écrit rien dans les recharges.
        val noCooldown = Fx.ability("apt2", AbilityKind.MARK, cooldown = 0)
        val state2 = Fx.state(caster(noCooldown), enemy())
        val result2 = Rules.apply(state2, Action.UseAbility(1, "apt2", Fx.row(2)), single(noCooldown))
        assertThat(result2.state!!.unit(1)!!.cooldowns).isEmpty()
    }

    @Test
    fun `ciblage d une unite ennemie - portee et ligne de vue`() {
        val ability = Fx.ability("apt", AbilityKind.MARK, minRange = 1, maxRange = 3)
        val catalog = single(ability)
        val state = Fx.state(caster(ability), enemy(pos = Fx.row(5)))
        assertThat(Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(5)), catalog).error)
            .isEqualTo(RuleError.OUT_OF_RANGE)
        val blocked = Fx.state(
            caster(ability), enemy(pos = Fx.row(3)),
            battlefield = Fx.field(Fx.row(1) to Fx.tile(TerrainType.CRYSTAL)),
        )
        assertThat(Rules.apply(blocked, Action.UseAbility(1, "apt", Fx.row(3)), catalog).error)
            .isEqualTo(RuleError.NO_LINE_OF_SIGHT)
        val wrongTarget = Fx.state(caster(ability), enemy(pos = Fx.row(2)), ally(pos = Fx.row(1)))
        assertThat(Rules.apply(wrongTarget, Action.UseAbility(1, "apt", Fx.row(1)), catalog).error)
            .isEqualTo(RuleError.INVALID_TARGET)
        assertThat(Rules.apply(wrongTarget, Action.UseAbility(1, "apt", Fx.row(3)), catalog).error)
            .isEqualTo(RuleError.INVALID_TARGET)
    }

    // ---------------------------------------------------------------------------------------------
    // Les 15 types d'aptitude
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `AREA_SUPPRESSION blesse et applique le statut aux ennemis de la zone`() {
        val ability = Fx.ability(
            "apt",
            AbilityKind.AREA_SUPPRESSION,
            minRange = 0,
            maxRange = 4,
            aoe = 1,
            power = 3,
            appliesStatus = StatusType.SLOWED,
            statusDuration = 1,
        )
        val catalog = single(ability)
        val state = Fx.state(
            caster(ability),
            enemy(2, Fx.row(2)),
            enemy(3, Fx.row(3)),
            ally(4, Fx.row(1)),
            reactionPoints = 0,
        )
        val result = Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(2)), catalog)
        assertThat(result.ok).isTrue()
        val after = result.state!!
        assertThat(after.unit(2)!!.hp).isEqualTo(7)
        assertThat(after.unit(3)!!.hp).isEqualTo(7)
        assertThat(after.unit(4)!!.hp).isEqualTo(10)
        assertThat(after.unit(2)!!.status(StatusType.SLOWED)).isEqualTo(1)
        assertThat(after.unit(3)!!.status(StatusType.SLOWED)).isEqualTo(1)
        assertThat(after.unit(4)!!.status(StatusType.SLOWED)).isEqualTo(0)
        assertThat(result.events).contains(GameEvent.StatusApplied(2, StatusType.SLOWED, 1))
        assertThat(result.events).contains(GameEvent.StatusApplied(3, StatusType.SLOWED, 1))
        assertThat(after.pending).isNull()
        assertThat(after.stats[1]!!.damageDealt).isEqualTo(6)
    }

    @Test
    fun `AREA_SUPPRESSION filtre les cibles du statut selon statusTargets`() {
        fun run(filter: StatusFilter): BattleState {
            val ability = Fx.ability(
                "apt",
                AbilityKind.AREA_SUPPRESSION,
                maxRange = 4,
                aoe = 1,
                power = 0,
                appliesStatus = StatusType.MARKED,
                statusDuration = 2,
                statusTargets = filter,
            )
            val state = Fx.state(caster(ability), enemy(2, Fx.row(2)), ally(4, Fx.row(1)), reactionPoints = 0)
            return Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(2)), single(ability)).state!!
        }
        val enemiesOnly = run(StatusFilter.ENEMIES)
        assertThat(enemiesOnly.unit(2)!!.status(StatusType.MARKED)).isEqualTo(2)
        assertThat(enemiesOnly.unit(4)!!.status(StatusType.MARKED)).isEqualTo(0)
        val alliesOnly = run(StatusFilter.ALLIES)
        assertThat(alliesOnly.unit(2)!!.status(StatusType.MARKED)).isEqualTo(0)
        assertThat(alliesOnly.unit(4)!!.status(StatusType.MARKED)).isEqualTo(2)
        val all = run(StatusFilter.ALL)
        assertThat(all.unit(2)!!.status(StatusType.MARKED)).isEqualTo(2)
        assertThat(all.unit(4)!!.status(StatusType.MARKED)).isEqualTo(2)
        // Sans statut configuré, aucun statut n'est appliqué.
        val noStatus = Fx.ability("apt", AbilityKind.AREA_SUPPRESSION, maxRange = 4, aoe = 1, power = 1)
        val noStatusState = Fx.state(caster(noStatus), enemy(2, Fx.row(2)), reactionPoints = 0)
        val result = Rules.apply(noStatusState, Action.UseAbility(1, "apt", Fx.row(2)), single(noStatus))
        assertThat(result.state!!.unit(2)!!.statuses).isEmpty()
    }

    @Test
    fun `MARK applique le statut sans degats ni fenetre de reaction`() {
        val ability = Fx.ability("apt", AbilityKind.MARK, maxRange = 4)
        val catalog = single(ability)
        val state = Fx.state(caster(ability), enemy(2, Fx.row(2), weapon = rifle), reactionPoints = 3)
        val result = Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(2)), catalog)
        assertThat(result.ok).isTrue()
        val after = result.state!!
        assertThat(after.unit(2)!!.hp).isEqualTo(10)
        assertThat(after.unit(2)!!.status(StatusType.MARKED)).isEqualTo(2)
        assertThat(after.pending).isNull()
        assertThat(result.events).contains(GameEvent.StatusApplied(2, StatusType.MARKED, 2))

        val custom = Fx.ability("apt", AbilityKind.MARK, maxRange = 4, appliesStatus = StatusType.SUPPRESSED, statusDuration = 3)
        val customState = Fx.state(caster(custom), enemy(2, Fx.row(2)))
        val customAfter = Rules.apply(customState, Action.UseAbility(1, "apt", Fx.row(2)), single(custom)).state!!
        assertThat(customAfter.unit(2)!!.status(StatusType.SUPPRESSED)).isEqualTo(3)
    }

    @Test
    fun `DEPLOY_TURRET cree une tourelle alliee et gere les cibles invalides`() {
        val ability = Fx.ability(
            "apt",
            AbilityKind.DEPLOY_TURRET,
            maxRange = 3,
            featureHp = 7,
            featurePower = 5,
            featureRange = 3,
        )
        val catalog = single(ability)
        val state = Fx.state(
            caster(ability), enemy(2, Fx.row(9)),
            battlefield = Fx.field(Fx.row(3) to Fx.tile(TerrainType.CRYSTAL)),
            nextFeatureId = 100,
        )
        val result = Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(2)), catalog)
        assertThat(result.ok).isTrue()
        val after = result.state!!
        val turret = after.featureAt(Fx.row(2)) as Turret
        assertThat(turret.id).isEqualTo(100)
        assertThat(turret.side).isEqualTo(Side.PLAYER)
        assertThat(turret.hp).isEqualTo(7)
        assertThat(turret.maxHp).isEqualTo(7)
        assertThat(turret.power).isEqualTo(5)
        assertThat(turret.range).isEqualTo(3)
        assertThat(turret.active).isTrue()
        assertThat(after.nextFeatureId).isEqualTo(101)
        assertThat(result.events).contains(GameEvent.FeatureSpawned(Fx.row(2), 100, FeatureType.TURRET))

        // Cible occupée, élément existant, terrain infranchissable ou hors portée.
        assertThat(Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(0)), catalog).error).isEqualTo(RuleError.INVALID_TARGET)
        assertThat(Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(3)), catalog).error).isEqualTo(RuleError.INVALID_TARGET)
        assertThat(Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(5)), catalog).error).isEqualTo(RuleError.OUT_OF_RANGE)
        val withAlly = Fx.state(
            caster(ability), enemy(2, Fx.row(9)), ally(4, Fx.row(2)),
            battlefield = Fx.field(Fx.row(3) to Fx.tile(feature = Barrier(9))),
        )
        assertThat(Rules.apply(withAlly, Action.UseAbility(1, "apt", Fx.row(2)), catalog).error)
            .isEqualTo(RuleError.INVALID_TARGET)
        assertThat(Rules.apply(withAlly, Action.UseAbility(1, "apt", Fx.row(3)), catalog).error)
            .isEqualTo(RuleError.INVALID_TARGET)

        // Valeurs par défaut de la tourelle.
        val defaults = Fx.ability("apt", AbilityKind.DEPLOY_TURRET, maxRange = 3)
        val defaultState = Fx.state(caster(defaults), enemy(2, Fx.row(9)))
        val defaultTurret = Rules.apply(defaultState, Action.UseAbility(1, "apt", Fx.row(1)), single(defaults))
            .state!!.featureAt(Fx.row(1)) as Turret
        assertThat(defaultTurret.hp).isEqualTo(5)
        assertThat(defaultTurret.power).isEqualTo(3)
        assertThat(defaultTurret.range).isEqualTo(4)
    }

    @Test
    fun `NANITE_REPAIR soigne l allie ou soi meme sans depasser les PV max`() {
        val ability = Fx.ability("apt", AbilityKind.NANITE_REPAIR, minRange = 0, maxRange = 3, heal = 4)
        val catalog = single(ability)
        val state = Fx.state(
            caster(ability, hp = 5, maxHp = 10),
            enemy(2, Fx.row(2)),
            ally(3, Fx.row(1), hp = 3, maxHp = 10),
        )
        val onAlly = Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(1)), catalog)
        assertThat(onAlly.ok).isTrue()
        assertThat(onAlly.state!!.unit(3)!!.hp).isEqualTo(7)
        assertThat(onAlly.events).contains(GameEvent.Healed(3, 4, 7))
        val onSelf = Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(0)), catalog)
        assertThat(onSelf.state!!.unit(1)!!.hp).isEqualTo(9)
        assertThat(onSelf.events).contains(GameEvent.Healed(1, 4, 9))
        // Soin plafonné : allié presque plein.
        val nearFull = state.copy(units = state.units + (3 to state.unit(3)!!.copy(hp = 9)))
        val capped = Rules.apply(nearFull, Action.UseAbility(1, "apt", Fx.row(1)), catalog)
        assertThat(capped.state!!.unit(3)!!.hp).isEqualTo(10)
        assertThat(capped.events).contains(GameEvent.Healed(3, 1, 10))
        // Plein : aucun événement de soin.
        val full = state.copy(units = state.units + (3 to state.unit(3)!!.copy(hp = 10)))
        val noHeal = Rules.apply(full, Action.UseAbility(1, "apt", Fx.row(1)), catalog)
        assertThat(noHeal.state!!.unit(3)!!.hp).isEqualTo(10)
        assertThat(noHeal.events).noneMatch { it is GameEvent.Healed }
        // Cible ennemie ou vide refusée.
        assertThat(Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(2)), catalog).error).isEqualTo(RuleError.INVALID_TARGET)
        assertThat(Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(3)), catalog).error).isEqualTo(RuleError.INVALID_TARGET)
    }

    @Test
    fun `ROCKET_SALVO touche toutes les unites et structures de la zone`() {
        val ability = Fx.ability(
            "apt",
            AbilityKind.ROCKET_SALVO,
            maxRange = 4,
            aoe = 1,
            power = 4,
            antiStructure = true,
        )
        val catalog = single(ability)
        val state = Fx.state(
            caster(ability),
            enemy(2, Fx.row(2)),
            enemy(5, Fx.row(6)),
            ally(4, Fx.row(1)),
            battlefield = Fx.field(Fx.row(3) to Fx.tile(feature = Barrier(9, hp = 6, maxHp = 6))),
            reactionPoints = 0,
        )
        val result = Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(2)), catalog)
        assertThat(result.ok).isTrue()
        val after = result.state!!
        // Les alliés dans la zone sont aussi touchés.
        assertThat(after.unit(4)!!.hp).isEqualTo(6)
        assertThat(after.unit(2)!!.hp).isEqualTo(6)
        assertThat(after.unit(5)!!.hp).isEqualTo(10)
        assertThat(after.unit(1)!!.hp).isEqualTo(10)
        // Structure : 4 + 2 (anti-structure) = 6 PV, détruite.
        assertThat(after.featureAt(Fx.row(3))).isNull()
        assertThat(result.events).contains(GameEvent.FeatureDestroyed(Fx.row(3), 9, FeatureType.BARRIER))
        assertThat(after.stats[1]!!.damageDealt).isEqualTo(14)
    }

    @Test
    fun `ROCKET_SALVO ignore la ligne de vue`() {
        val ability = Fx.ability("apt", AbilityKind.ROCKET_SALVO, maxRange = 4, aoe = 0, power = 3)
        val state = Fx.state(
            caster(ability), enemy(2, Fx.row(2)),
            battlefield = Fx.field(Fx.row(1) to Fx.tile(TerrainType.CRYSTAL)),
        )
        val result = Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(2)), single(ability))
        assertThat(result.ok).isTrue()
        assertThat(result.state!!.unit(2)!!.hp).isEqualTo(7)
    }

    @Test
    fun `SHIELD_PROJECTION ajoute du bouclier dans la limite du plafond`() {
        val ability = Fx.ability("apt", AbilityKind.SHIELD_PROJECTION, minRange = 0, maxRange = 3, shieldGain = 3)
        val catalog = single(ability)
        val state = Fx.state(
            caster(ability),
            enemy(2, Fx.row(2)),
            ally(3, Fx.row(1), maxShield = 5, shield = 0),
        )
        val result = Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(1)), catalog)
        assertThat(result.ok).isTrue()
        assertThat(result.state!!.unit(3)!!.shield).isEqualTo(3)
        assertThat(result.events).contains(GameEvent.ShieldGained(3, 3, 3))
        // Plafond maxShield + gain = 8.
        val nearCap = state.copy(units = state.units + (3 to state.unit(3)!!.copy(shield = 6)))
        val capped = Rules.apply(nearCap, Action.UseAbility(1, "apt", Fx.row(1)), catalog)
        assertThat(capped.state!!.unit(3)!!.shield).isEqualTo(8)
        assertThat(capped.events).contains(GameEvent.ShieldGained(3, 2, 8))
        // Allié sans bouclier de base : plafond = gain.
        val noBase = state.copy(units = state.units + (3 to state.unit(3)!!.copy(maxShield = 0, shield = 0)))
        val noBaseAfter = Rules.apply(noBase, Action.UseAbility(1, "apt", Fx.row(1)), catalog)
        assertThat(noBaseAfter.state!!.unit(3)!!.shield).isEqualTo(3)
        val alreadyCapped = noBase.copy(units = noBase.units + (3 to noBase.unit(3)!!.copy(shield = 3)))
        val cappedAgain = Rules.apply(alreadyCapped, Action.UseAbility(1, "apt", Fx.row(1)), catalog)
        assertThat(cappedAgain.state!!.unit(3)!!.shield).isEqualTo(3)
        assertThat(cappedAgain.events).noneMatch { it is GameEvent.ShieldGained }
        // Cible ennemie refusée.
        assertThat(Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(2)), catalog).error).isEqualTo(RuleError.INVALID_TARGET)
    }

    @Test
    fun `CHARGE deplace puis frappe avec fenetre de reaction`() {
        val ability = Fx.ability("apt", AbilityKind.CHARGE, minRange = 1, maxRange = 4, power = 4, dash = 2)
        val catalog = single(ability)
        val state = Fx.state(
            caster(ability),
            enemy(2, Fx.row(3), weapon = rifle),
            reactionPoints = 3,
        )
        val result = Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(3)), catalog)
        assertThat(result.ok).isTrue()
        val after = result.state!!
        // Le lanceur s'est déplacé en row(2), adjacent à la cible.
        assertThat(after.unit(1)!!.pos).isEqualTo(Fx.row(2))
        assertThat(after.unit(1)!!.pa).isEqualTo(1)
        assertThat(result.events).contains(GameEvent.UnitMoved(1, Fx.row(0), Fx.row(2), listOf(Fx.row(0), Fx.row(1), Fx.row(2))))
        // Fenêtre IncomingAttack ouverte, pas de fenêtre AfterMove.
        val pending = after.pending as PendingDecision.IncomingAttack
        assertThat(pending.attack.sourceId).isEqualTo("apt")
        assertThat(pending.attack.targetUnitId).isEqualTo(2)
        assertThat(pending.attack.power).isEqualTo(4)
        assertThat(pending.options.map { it.type }).contains(ReactionType.DODGE)
        // Refus : la frappe se résout normalement malgré la portée d'épée de l'ennemi.
        val declined = Rules.apply(after, Action.DeclineReaction, catalog)
        assertThat(declined.state!!.unit(2)!!.hp).isEqualTo(6)
    }

    @Test
    fun `CHARGE deja adjacent reste sur place et frappe`() {
        val ability = Fx.ability("apt", AbilityKind.CHARGE, minRange = 1, maxRange = 4, power = 4, dash = 2)
        val catalog = single(ability)
        val state = Fx.state(
            caster(ability),
            enemy(2, Fx.row(1), weapon = melee),
            reactionPoints = 0,
        )
        val result = Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(1)), catalog)
        assertThat(result.ok).isTrue()
        assertThat(result.events).noneMatch { it is GameEvent.UnitMoved }
        assertThat(result.state!!.unit(1)!!.pos).isEqualTo(Fx.row(0))
        assertThat(result.state.unit(2)!!.hp).isEqualTo(6)
        assertThat(result.state.pending).isNull()
    }

    @Test
    fun `CHARGE cible hors d atteinte`() {
        val ability = Fx.ability("apt", AbilityKind.CHARGE, minRange = 1, maxRange = 6, power = 4, dash = 1)
        val catalog = single(ability)
        val state = Fx.state(caster(ability), enemy(2, Fx.row(5)))
        assertThat(Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(5)), catalog).error).isEqualTo(RuleError.UNREACHABLE)
    }

    @Test
    fun `CHARGE sur plasma subit les degats de plasma`() {
        val ability = Fx.ability("apt", AbilityKind.CHARGE, minRange = 1, maxRange = 4, power = 4, dash = 2)
        val catalog = single(ability)
        val state = Fx.state(
            caster(ability, hp = 10),
            enemy(2, Fx.row(2), weapon = melee),
            ally(9, Fx.row(9)),
            battlefield = Fx.field(Fx.row(1) to Fx.tile(TerrainType.PLASMA)),
            reactionPoints = 0,
        )
        val result = Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(2)), catalog)
        assertThat(result.ok).isTrue()
        assertThat(result.state!!.unit(1)!!.pos).isEqualTo(Fx.row(1))
        assertThat(result.state.unit(1)!!.hp).isEqualTo(8)
        assertThat(result.state.unit(2)!!.hp).isEqualTo(6)
        assertThat(result.events).contains(GameEvent.HazardDamage(1, Fx.row(1), 2))
    }

    @Test
    fun `CHARGE mortel sur plasma n ouvre pas de fenetre`() {
        val ability = Fx.ability("apt", AbilityKind.CHARGE, minRange = 1, maxRange = 4, power = 4, dash = 2)
        val catalog = single(ability)
        val state = Fx.state(
            caster(ability, hp = 2),
            enemy(2, Fx.row(2), weapon = melee),
            ally(9, Fx.row(9)),
            battlefield = Fx.field(Fx.row(1) to Fx.tile(TerrainType.PLASMA)),
        )
        val result = Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(2)), catalog)
        assertThat(result.ok).isTrue()
        val after = result.state!!
        assertThat(after.unit(1)).isNull()
        assertThat(after.pending).isNull()
        assertThat(after.unit(2)!!.hp).isEqualTo(10)
        assertThat(result.events).contains(GameEvent.ActivationEnded(1))
    }

    @Test
    fun `ACID_SPIT ignore la ligne de vue et le couvert et applique le statut`() {
        val ability = Fx.ability(
            "apt",
            AbilityKind.ACID_SPIT,
            minRange = 1,
            maxRange = 4,
            power = 3,
            appliesStatus = StatusType.BURNING,
            statusDuration = 2,
        )
        val catalog = single(ability)
        // Cible en 2, débris en 1 : couvert ignoré par ACID_SPIT (arc = true).
        val state = Fx.state(
            caster(ability),
            enemy(2, Fx.row(2), weapon = melee),
            battlefield = Fx.field(Fx.row(1) to Fx.tile(TerrainType.DEBRIS)),
            reactionPoints = 0,
        )
        val result = Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(2)), catalog)
        assertThat(result.ok).isTrue()
        val after = result.state!!
        assertThat(after.unit(2)!!.hp).isEqualTo(7)
        assertThat(after.unit(2)!!.status(StatusType.BURNING)).isEqualTo(2)
        assertThat(result.events).contains(GameEvent.StatusApplied(2, StatusType.BURNING, 2))

        // Sans ligne de vue (cristal sur la ligne) : autorisé.
        val blockedState = Fx.state(
            caster(ability),
            enemy(2, Fx.row(2), weapon = melee),
            battlefield = Fx.field(Fx.row(1) to Fx.tile(TerrainType.CRYSTAL)),
            reactionPoints = 0,
        )
        val blockedResult = Rules.apply(blockedState, Action.UseAbility(1, "apt", Fx.row(2)), catalog)
        assertThat(blockedResult.ok).isTrue()
        assertThat(blockedResult.state!!.unit(2)!!.hp).isEqualTo(7)
    }

    @Test
    fun `ACID_SPIT ouvre une fenetre de reaction`() {
        val ability = Fx.ability("apt", AbilityKind.ACID_SPIT, minRange = 1, maxRange = 4, power = 3)
        val catalog = single(ability)
        val state = Fx.state(
            caster(ability),
            enemy(2, Fx.row(2), weapon = rifle),
            reactionPoints = 3,
        )
        val result = Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(2)), catalog)
        assertThat(result.ok).isTrue()
        val pending = result.state!!.pending as PendingDecision.IncomingAttack
        assertThat(pending.attack.arc).isTrue()
        assertThat(pending.attack.sourceId).isEqualTo("apt")
        assertThat(pending.options.map { it.type }).contains(ReactionType.DODGE)
        val reacted = Rules.apply(result.state, Action.React(2, ReactionType.DODGE), catalog)
        assertThat(reacted.state!!.unit(2)!!.hp).isEqualTo(9)
    }

    @Test
    fun `SPAWN_SWARM invoque une unite du meme camp deja activee`() {
        val ability = Fx.ability("apt", AbilityKind.SPAWN_SWARM, maxRange = 3, spawnUnit = "essaim")
        val archetype = Fx.archetypeDef("essaim", maxHp = 4, armor = 1, move = 2, initiative = 3)
        val catalog = Fx.catalog(ability, archetypes = listOf(archetype))
        val state = Fx.state(caster(ability), enemy(2, Fx.row(9)), nextUnitId = 50)
        val result = Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(2)), catalog)
        assertThat(result.ok).isTrue()
        val after = result.state!!
        val spawned = after.unit(50)!!
        assertThat(spawned.archetypeId).isEqualTo("essaim")
        assertThat(spawned.side).isEqualTo(Side.PLAYER)
        assertThat(spawned.pos).isEqualTo(Fx.row(2))
        assertThat(spawned.hp).isEqualTo(4)
        assertThat(spawned.maxHp).isEqualTo(4)
        assertThat(spawned.armor).isEqualTo(1)
        assertThat(spawned.activated).isTrue()
        assertThat(spawned.tags).contains("arch:essaim", "summoned")
        assertThat(after.nextUnitId).isEqualTo(51)
        assertThat(result.events).contains(GameEvent.UnitSpawned(50, Fx.row(2), "essaim"))
        // La cible occupée ou un archétype inconnu sont refusés.
        assertThat(Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(0)), catalog).error).isEqualTo(RuleError.INVALID_TARGET)
        val unknownSpawn = Fx.ability("apt2", AbilityKind.SPAWN_SWARM, maxRange = 3, spawnUnit = "inconnu")
        val unknownState = Fx.state(caster(unknownSpawn), enemy(2, Fx.row(9)))
        assertThat(Rules.apply(unknownState, Action.UseAbility(1, "apt2", Fx.row(1)), Fx.catalog(unknownSpawn)).error)
            .isEqualTo(RuleError.INVALID_TARGET)
        val noSpawn = Fx.ability("apt3", AbilityKind.SPAWN_SWARM, maxRange = 3, spawnUnit = null)
        val noSpawnState = Fx.state(caster(noSpawn), enemy(2, Fx.row(9)))
        assertThat(Rules.apply(noSpawnState, Action.UseAbility(1, "apt3", Fx.row(1)), Fx.catalog(noSpawn)).error)
            .isEqualTo(RuleError.INVALID_TARGET)
    }

    @Test
    fun `SHOCKWAVE blesse les ennemis et les repousse`() {
        val ability = Fx.ability("apt", AbilityKind.SHOCKWAVE, maxRange = 2, aoe = 1, power = 3, push = 1)
        val catalog = single(ability)
        val state = Fx.state(
            caster(ability),
            enemy(2, Fx.row(2)),
            enemy(5, Fx.row(9)),
            reactionPoints = 0,
        )
        val result = Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(2)), catalog)
        assertThat(result.ok).isTrue()
        val after = result.state!!
        assertThat(after.unit(2)!!.hp).isEqualTo(7)
        assertThat(after.unit(2)!!.pos).isEqualTo(Fx.row(3))
        assertThat(after.unit(5)!!.pos).isEqualTo(Fx.row(9))
        assertThat(result.events).contains(GameEvent.PushResolved(2, Fx.row(2), Fx.row(3)))
        assertThat(after.stats[1]!!.damageDealt).isEqualTo(3)
    }

    @Test
    fun `SHOCKWAVE ne pousse pas une cible tuee ou bloquee`() {
        val ability = Fx.ability("apt", AbilityKind.SHOCKWAVE, maxRange = 2, aoe = 0, power = 3, push = 1)
        val catalog = single(ability)
        val lethal = Fx.state(caster(ability), enemy(2, Fx.row(2), hp = 3), enemy(5, Fx.row(9)))
        val lethalAfter = Rules.apply(lethal, Action.UseAbility(1, "apt", Fx.row(2)), catalog).state!!
        assertThat(lethalAfter.unit(2)).isNull()
        assertThat(lethalAfter.stats[1]!!.kills).isEqualTo(1)
        val blocked = Fx.state(
            caster(ability), enemy(2, Fx.row(2)), enemy(5, Fx.row(9)),
            battlefield = Fx.field(Fx.row(3) to Fx.tile(TerrainType.CRYSTAL)),
        )
        val blockedResult = Rules.apply(blocked, Action.UseAbility(1, "apt", Fx.row(2)), catalog)
        assertThat(blockedResult.state!!.unit(2)!!.hp).isEqualTo(7)
        assertThat(blockedResult.state.unit(2)!!.pos).isEqualTo(Fx.row(2))
        assertThat(blockedResult.events).noneMatch { it is GameEvent.PushResolved }
    }

    @Test
    fun `JAM_PULSE applique un statut sans degats et ignore la ligne de vue`() {
        val ability = Fx.ability(
            "apt",
            AbilityKind.JAM_PULSE,
            maxRange = 4,
            aoe = 1,
            appliesStatus = StatusType.SUPPRESSED,
            statusDuration = 2,
        )
        val catalog = single(ability)
        val state = Fx.state(
            caster(ability),
            enemy(2, Fx.row(2)),
            enemy(5, Fx.row(3)),
            enemy(6, Fx.row(8)),
            ally(4, Fx.hex(2, 1)),
            battlefield = Fx.field(Fx.row(1) to Fx.tile(TerrainType.CRYSTAL)),
            reactionPoints = 0,
        )
        val result = Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(2)), catalog)
        assertThat(result.ok).isTrue()
        val after = result.state!!
        assertThat(after.unit(2)!!.hp).isEqualTo(10)
        assertThat(after.unit(2)!!.status(StatusType.SUPPRESSED)).isEqualTo(2)
        assertThat(after.unit(5)!!.status(StatusType.SUPPRESSED)).isEqualTo(2)
        assertThat(after.unit(6)!!.status(StatusType.SUPPRESSED)).isEqualTo(0)
        assertThat(after.unit(4)!!.status(StatusType.SUPPRESSED)).isEqualTo(0)
        assertThat(result.events.filterIsInstance<GameEvent.AttackResolved>()).isEmpty()
        assertThat(result.events.filterIsInstance<GameEvent.StatusApplied>()).hasSize(2)
        // Sans statut configuré, rien ne se passe.
        val noStatus = Fx.ability("apt", AbilityKind.JAM_PULSE, maxRange = 4, aoe = 1)
        val noStatusState = Fx.state(caster(noStatus), enemy(2, Fx.row(2)))
        assertThat(Rules.apply(noStatusState, Action.UseAbility(1, "apt", Fx.row(2)), single(noStatus)).ok).isTrue()
    }

    @Test
    fun `PHASE_JUMP teleporte le lanceur en ignorant les obstacles`() {
        val ability = Fx.ability("apt", AbilityKind.PHASE_JUMP, maxRange = 4)
        val catalog = single(ability)
        val state = Fx.state(
            caster(ability),
            enemy(2, Fx.row(9)),
            battlefield = Fx.field(
                Fx.row(1) to Fx.tile(TerrainType.CRYSTAL),
                Fx.row(2) to Fx.tile(TerrainType.BLOCK),
            ),
        )
        val result = Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(3)), catalog)
        assertThat(result.ok).isTrue()
        assertThat(result.state!!.unit(1)!!.pos).isEqualTo(Fx.row(3))
        assertThat(result.events).contains(GameEvent.Teleported(1, Fx.row(0), Fx.row(3)))
        assertThat(Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(1)), catalog).error).isEqualTo(RuleError.INVALID_TARGET)
        assertThat(Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(2)), catalog).error).isEqualTo(RuleError.INVALID_TARGET)
        assertThat(Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(5)), catalog).error).isEqualTo(RuleError.OUT_OF_RANGE)
    }

    @Test
    fun `ENERGY_BARRIER deploie une barriere avec ses PV`() {
        val ability = Fx.ability("apt", AbilityKind.ENERGY_BARRIER, maxRange = 3, featureHp = 8)
        val catalog = single(ability)
        val state = Fx.state(caster(ability), enemy(2, Fx.row(9)), nextFeatureId = 100)
        val result = Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(2)), catalog)
        assertThat(result.ok).isTrue()
        val barrier = result.state!!.featureAt(Fx.row(2)) as Barrier
        assertThat(barrier.id).isEqualTo(100)
        assertThat(barrier.hp).isEqualTo(8)
        assertThat(barrier.maxHp).isEqualTo(8)
        assertThat(result.state.nextFeatureId).isEqualTo(101)
        assertThat(result.events).contains(GameEvent.FeatureSpawned(Fx.row(2), 100, FeatureType.BARRIER))
        // Valeur par défaut : 6 PV.
        val defaults = Fx.ability("apt", AbilityKind.ENERGY_BARRIER, maxRange = 3)
        val defaultState = Fx.state(caster(defaults), enemy(2, Fx.row(9)))
        val defaultBarrier = Rules.apply(defaultState, Action.UseAbility(1, "apt", Fx.row(1)), single(defaults))
            .state!!.featureAt(Fx.row(1)) as Barrier
        assertThat(defaultBarrier.hp).isEqualTo(6)
        assertThat(Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(0)), catalog).error).isEqualTo(RuleError.INVALID_TARGET)
    }

    @Test
    fun `SHIELD_SURGE ajoute du bouclier au lanceur`() {
        val ability = Fx.ability("apt", AbilityKind.SHIELD_SURGE, selfOnly = true, maxRange = 0, shieldGain = 3)
        val catalog = single(ability)
        val state = Fx.state(caster(ability, maxShield = 5), enemy(2, Fx.row(9)))
        val result = Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(0)), catalog)
        assertThat(result.ok).isTrue()
        assertThat(result.state!!.unit(1)!!.shield).isEqualTo(3)
        assertThat(result.events).contains(GameEvent.ShieldGained(1, 3, 3))
        // Cible autre que soi refusée.
        assertThat(Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(1)), catalog).error).isEqualTo(RuleError.INVALID_TARGET)
        // Plafond maxShield + gain.
        val nearCap = state.copy(units = state.units + (1 to state.unit(1)!!.copy(shield = 6)))
        val capped = Rules.apply(nearCap, Action.UseAbility(1, "apt", Fx.row(0)), catalog)
        assertThat(capped.state!!.unit(1)!!.shield).isEqualTo(8)
        assertThat(capped.events).contains(GameEvent.ShieldGained(1, 2, 8))
        // Sans bouclier de base : plafond = gain.
        val noBase = Fx.state(caster(ability, maxShield = 0), enemy(2, Fx.row(9)))
        assertThat(Rules.apply(noBase, Action.UseAbility(1, "apt", Fx.row(0)), catalog).state!!.unit(1)!!.shield).isEqualTo(3)
        val alreadyCapped = noBase.copy(units = noBase.units + (1 to noBase.unit(1)!!.copy(shield = 3)))
        val noGain = Rules.apply(alreadyCapped, Action.UseAbility(1, "apt", Fx.row(0)), catalog)
        assertThat(noGain.events).noneMatch { it is GameEvent.ShieldGained }
    }

    @Test
    fun `PIERCING_SHOT perce l armure mais pas le couvert et ouvre une fenetre`() {
        val ability = Fx.ability(
            "apt",
            AbilityKind.PIERCING_SHOT,
            minRange = 1,
            maxRange = 4,
            power = 5,
            damageKind = DamageKind.SHOT,
        )
        val catalog = single(ability)
        val state = Fx.state(
            caster(ability),
            enemy(2, Fx.row(2), armor = 2, weapon = rifle),
            ally(9, Fx.row(9)),
            battlefield = Fx.field(Fx.row(1) to Fx.tile(TerrainType.DEBRIS)),
            reactionPoints = 3,
        )
        val result = Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(2)), catalog)
        assertThat(result.ok).isTrue()
        val pending = result.state!!.pending as PendingDecision.IncomingAttack
        assertThat(pending.attack.piercing).isTrue()
        assertThat(pending.attack.power).isEqualTo(5)
        val declined = Rules.apply(result.state, Action.DeclineReaction, catalog)
        val after = declined.state!!
        // 5 - 2 (couvert) - 0 (armure ignorée) = 3.
        assertThat(after.unit(2)!!.hp).isEqualTo(7)
        val attack = declined.events.filterIsInstance<GameEvent.AttackResolved>().single()
        assertThat(attack.cover).isEqualTo(1)
        assertThat(attack.armorApplied).isEqualTo(0)
        assertThat(attack.totalDamage).isEqualTo(3)
        // Ligne de vue requise.
        val blocked = Fx.state(
            caster(ability), enemy(2, Fx.row(2)), ally(9, Fx.row(9)),
            battlefield = Fx.field(Fx.row(1) to Fx.tile(TerrainType.CRYSTAL)),
        )
        assertThat(Rules.apply(blocked, Action.UseAbility(1, "apt", Fx.row(2)), catalog).error)
            .isEqualTo(RuleError.NO_LINE_OF_SIGHT)
    }

    // ---------------------------------------------------------------------------------------------
    // abilityTargets
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `abilityTargets pour les aptitudes ciblant une unite`() {
        val mark = Fx.ability("mark", AbilityKind.MARK, minRange = 1, maxRange = 4)
        val repair = Fx.ability("repair", AbilityKind.NANITE_REPAIR, minRange = 0, maxRange = 2, heal = 2)
        val surge = Fx.ability("surge", AbilityKind.SHIELD_SURGE, selfOnly = true, maxRange = 0, shieldGain = 2)
        val catalog = Fx.catalog(mark, repair, surge)
        val state = Fx.state(
            caster(mark),
            enemy(2, Fx.row(2), weapon = melee),
            enemy(5, Fx.row(7), weapon = melee),
            ally(4, Fx.row(1)),
        )
        assertThat(Rules.abilityTargets(state, 1, "mark", catalog)).containsExactly(Fx.row(2))
        assertThat(Rules.abilityTargets(state, 1, "repair", catalog)).containsExactly(Fx.row(0), Fx.row(1))
        assertThat(Rules.abilityTargets(state, 1, "surge", catalog)).containsExactly(Fx.row(0))
        assertThat(Rules.abilityTargets(state, 99, "mark", catalog)).isEmpty()
        assertThat(Rules.abilityTargets(state, 1, "inconnue", catalog)).isEmpty()
        assertThat(Rules.abilityTargets(state, 1, "aptitude_inexistante")).isEmpty()
    }

    @Test
    fun `abilityTargets pour les aptitudes de zone et de placement`() {
        val zone = Fx.ability("zone", AbilityKind.AREA_SUPPRESSION, minRange = 1, maxRange = 2, aoe = 1, power = 1)
        val salvo = Fx.ability("salvo", AbilityKind.ROCKET_SALVO, maxRange = 2, aoe = 1, power = 1)
        val jump = Fx.ability("jump", AbilityKind.PHASE_JUMP, maxRange = 2)
        val catalog = Fx.catalog(zone, salvo, jump)
        val state = Fx.state(
            caster(zone),
            enemy(2, Fx.row(8), weapon = melee),
            ally(4, Fx.hex(0, 1)),
            battlefield = Fx.field(Fx.row(1) to Fx.tile(TerrainType.CRYSTAL)),
        )
        val zoneTargets = Rules.abilityTargets(state, 1, "zone", catalog)
        // Cible en 1 : cristal (accepté comme hexagone cible). Cible en 2 : ligne de vue bloquée par le cristal.
        assertThat(zoneTargets).contains(Fx.row(1), Fx.hex(0, 1))
        assertThat(zoneTargets).doesNotContain(Fx.row(0), Fx.row(2))
        val salvoTargets = Rules.abilityTargets(state, 1, "salvo", catalog)
        assertThat(salvoTargets).contains(Fx.row(0), Fx.row(1), Fx.row(2))
        val jumpTargets = Rules.abilityTargets(state, 1, "jump", catalog)
        assertThat(jumpTargets).doesNotContain(Fx.row(0), Fx.row(1), Fx.hex(0, 1))
        assertThat(jumpTargets).contains(Fx.row(2))
    }

    @Test
    fun `ciblage d une unite alliee - portee et vue`() {
        val ability = Fx.ability("apt", AbilityKind.NANITE_REPAIR, minRange = 1, maxRange = 2, heal = 2)
        val catalog = single(ability)
        val state = Fx.state(
            caster(ability),
            enemy(2, Fx.row(9)),
            ally(3, Fx.row(3)),
        )
        assertThat(Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(3)), catalog).error).isEqualTo(RuleError.OUT_OF_RANGE)
        val blocked = Fx.state(
            caster(ability), enemy(2, Fx.row(9)), ally(3, Fx.row(2)),
            battlefield = Fx.field(Fx.row(1) to Fx.tile(TerrainType.CRYSTAL)),
        )
        assertThat(Rules.apply(blocked, Action.UseAbility(1, "apt", Fx.row(2)), catalog).error)
            .isEqualTo(RuleError.NO_LINE_OF_SIGHT)
        // Un hexagone hors carte est refusé.
        assertThat(Rules.apply(state, Action.UseAbility(1, "apt", Fx.row(99)), catalog).error).isEqualTo(RuleError.INVALID_TARGET)
    }
}
