package io.github.superjojo79.initiative.engine.rules

import io.github.superjojo79.initiative.engine.model.Action
import io.github.superjojo79.initiative.engine.model.Barrier
import io.github.superjojo79.initiative.engine.model.BattleOutcome
import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.engine.model.Explosive
import io.github.superjojo79.initiative.engine.model.FeatureType
import io.github.superjojo79.initiative.engine.model.GameEvent
import io.github.superjojo79.initiative.engine.model.ObjectiveDef
import io.github.superjojo79.initiative.engine.model.PendingDecision
import io.github.superjojo79.initiative.engine.model.ReactionType
import io.github.superjojo79.initiative.engine.model.RuleError
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.model.StatusType
import io.github.superjojo79.initiative.engine.model.TerrainType
import io.github.superjojo79.initiative.engine.model.UnitTrait
import io.github.superjojo79.initiative.engine.model.Weapon
import io.github.superjojo79.initiative.engine.model.WeaponTrait
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class RulesAttackTest {

    private val catalog = Fx.catalog()
    private val melee = Fx.weapon(minRange = 1, maxRange = 1)
    private val rifle = Fx.weapon(power = 4, minRange = 1, maxRange = 4)

    private fun duel(
        targetHp: Int = 10,
        targetArmor: Int = 0,
        targetShield: Int = 0,
        targetMaxShield: Int = 0,
        targetWeapon: Weapon = rifle,
        targetStatuses: Map<StatusType, Int> = emptyMap(),
        enemyPoints: Int = 3,
        battlefield: io.github.superjojo79.initiative.engine.model.Battlefield =
            io.github.superjojo79.initiative.engine.model.Battlefield.grid(10, 10),
        objectives: List<ObjectiveDef> = emptyList(),
    ): BattleState = Fx.state(
        Fx.unit(1, Side.PLAYER, Fx.row(0), weapon = rifle),
        Fx.unit(
            2,
            Side.ENEMY,
            Fx.row(2),
            hp = targetHp,
            armor = targetArmor,
            shield = targetShield,
            maxShield = targetMaxShield,
            weapon = targetWeapon,
            statuses = targetStatuses,
        ),
        battlefield = battlefield,
        reactionPoints = enemyPoints,
        objectives = objectives,
    )

    @Test
    fun `erreurs de ciblage a l attaque`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), weapon = rifle),
            Fx.unit(2, Side.PLAYER, Fx.row(1), weapon = melee),
            Fx.unit(3, Side.ENEMY, Fx.row(2), weapon = melee),
            Fx.unit(4, Side.ENEMY, Fx.row(8), weapon = melee),
            battlefield = Fx.field(Fx.row(5) to Fx.tile(TerrainType.CRYSTAL)),
        )
        assertThat(Rules.apply(state, Action.Attack(1, Fx.row(0)), catalog).error).isEqualTo(RuleError.INVALID_TARGET)
        assertThat(Rules.apply(state, Action.Attack(1, Fx.row(1)), catalog).error).isEqualTo(RuleError.INVALID_TARGET)
        assertThat(Rules.apply(state, Action.Attack(1, Fx.row(4)), catalog).error).isEqualTo(RuleError.INVALID_TARGET)
        assertThat(Rules.apply(state, Action.Attack(1, Fx.row(8)), catalog).error).isEqualTo(RuleError.OUT_OF_RANGE)
        assertThat(Rules.apply(state, Action.Attack(1, Fx.row(6)), catalog).error).isEqualTo(RuleError.INVALID_TARGET)
        val blocked = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), weapon = rifle),
            Fx.unit(3, Side.ENEMY, Fx.row(3), weapon = melee),
            battlefield = Fx.field(Fx.row(1) to Fx.tile(TerrainType.CRYSTAL)),
        )
        assertThat(Rules.apply(blocked, Action.Attack(1, Fx.row(3)), catalog).error).isEqualTo(RuleError.NO_LINE_OF_SIGHT)
        val noPa = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), weapon = rifle, maxPa = 0),
            Fx.unit(3, Side.ENEMY, Fx.row(2), weapon = melee),
        )
        assertThat(Rules.apply(noPa, Action.Attack(1, Fx.row(2)), catalog).error).isEqualTo(RuleError.NOT_ENOUGH_PA)
    }

    @Test
    fun `attaque sans reaction applique la formule et les statistiques`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), weapon = rifle),
            Fx.unit(2, Side.ENEMY, Fx.row(1), weapon = rifle),
            reactionPoints = 0,
        )
        val result = Rules.apply(state, Action.Attack(1, Fx.row(1)), catalog)
        assertThat(result.ok).isTrue()
        val after = result.state!!
        assertThat(after.unit(2)!!.hp).isEqualTo(6)
        assertThat(after.unit(1)!!.pa).isEqualTo(1)
        assertThat(after.activeUnitId).isEqualTo(1)
        assertThat(after.stats[1]!!.damageDealt).isEqualTo(4)
        val attack = result.events.filterIsInstance<GameEvent.AttackResolved>().single()
        assertThat(attack.attackerId).isEqualTo(1)
        assertThat(attack.targetUnitId).isEqualTo(2)
        assertThat(attack.power).isEqualTo(4)
        assertThat(attack.cover).isEqualTo(0)
        assertThat(attack.armorApplied).isEqualTo(0)
        assertThat(attack.hpLost).isEqualTo(4)
        assertThat(attack.totalDamage).isEqualTo(4)
        assertThat(attack.targetDestroyed).isFalse()
        assertThat(attack.isReaction).isFalse()
    }

    @Test
    fun `eliminer le dernier ennemi declenche la victoire`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), weapon = rifle),
            Fx.unit(2, Side.ENEMY, Fx.row(1), hp = 4, weapon = Fx.weapon(maxRange = 1)),
            reactionPoints = 0,
            objectives = listOf(ObjectiveDef.EliminateAll()),
        )
        val result = Rules.apply(state, Action.Attack(1, Fx.row(1)), catalog)
        assertThat(result.ok).isTrue()
        val after = result.state!!
        assertThat(after.unit(2)).isNull()
        assertThat(after.outcome).isEqualTo(BattleOutcome.VICTORY)
        assertThat(after.completedObjectives).contains("eliminate_all")
        assertThat(result.events).contains(GameEvent.ObjectiveCompleted("eliminate_all"))
        assertThat(result.events).contains(GameEvent.GameEnded(BattleOutcome.VICTORY))
        assertThat(after.stats[1]!!.kills).isEqualTo(1)
        assertThat(after.activeUnitId).isNull()
    }

    @Test
    fun `attaque sur structure destructible et recul de PV`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), weapon = rifle),
            Fx.unit(2, Side.ENEMY, Fx.row(9), weapon = melee),
            battlefield = Fx.field(Fx.row(2) to Fx.tile(feature = Barrier(7, hp = 6, maxHp = 6))),
        )
        val result = Rules.apply(state, Action.Attack(1, Fx.row(2)), catalog)
        assertThat(result.ok).isTrue()
        val barrier = result.state!!.featureAt(Fx.row(2)) as Barrier
        assertThat(barrier.hp).isEqualTo(2)
        assertThat(result.events).contains(GameEvent.FeatureDamaged(Fx.row(2), 7, FeatureType.BARRIER, 6, 2))
        val attack = result.events.filterIsInstance<GameEvent.AttackResolved>().single()
        assertThat(attack.targetUnitId).isNull()
        assertThat(attack.hpLost).isEqualTo(4)
        assertThat(attack.targetDestroyed).isFalse()
        assertThat(result.state.stats[1]!!.damageDealt).isEqualTo(4)
    }

    @Test
    fun `arme anti structure detruit une barriere`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), weapon = Fx.weapon(power = 4, maxRange = 4, traits = setOf(WeaponTrait.ANTI_STRUCTURE))),
            Fx.unit(2, Side.ENEMY, Fx.row(9), weapon = melee),
            battlefield = Fx.field(Fx.row(2) to Fx.tile(feature = Barrier(7, hp = 6, maxHp = 6))),
        )
        val result = Rules.apply(state, Action.Attack(1, Fx.row(2)), catalog)
        assertThat(result.ok).isTrue()
        assertThat(result.state!!.featureAt(Fx.row(2))).isNull()
        assertThat(result.events).contains(GameEvent.FeatureDestroyed(Fx.row(2), 7, FeatureType.BARRIER))
        val attack = result.events.filterIsInstance<GameEvent.AttackResolved>().single()
        assertThat(attack.targetDestroyed).isTrue()
    }

    @Test
    fun `caisse explosive detruite explose et change le terrain en debris`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), weapon = rifle),
            Fx.unit(2, Side.ENEMY, Fx.row(9), weapon = melee),
            battlefield = Fx.field(Fx.row(2) to Fx.tile(feature = Explosive(5, hp = 4, maxHp = 4))),
        )
        val result = Rules.apply(state, Action.Attack(1, Fx.row(2)), catalog)
        assertThat(result.ok).isTrue()
        val after = result.state!!
        assertThat(after.featureAt(Fx.row(2))).isNull()
        assertThat(after.battlefield.tile(Fx.row(2))!!.terrain).isEqualTo(TerrainType.DEBRIS)
        assertThat(result.events).contains(GameEvent.FeatureDestroyed(Fx.row(2), 5, FeatureType.EXPLOSIVE))
        assertThat(result.events).contains(GameEvent.Explosion(Fx.row(2), 1))
        // L'explosion n'atteint pas le tireur (distance 2).
        assertThat(after.unit(1)!!.hp).isEqualTo(10)
        // Aucun dégât d'explosion attribué au tireur.
        assertThat(after.stats[1]!!.damageDealt).isEqualTo(4)
    }

    @Test
    fun `explosion en chaine destructive et degats aux unites`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), weapon = rifle),
            Fx.unit(2, Side.ENEMY, Fx.row(1), hp = 10, weapon = melee),
            Fx.unit(3, Side.ENEMY, Fx.row(9), weapon = melee),
            battlefield = Fx.field(
                Fx.row(2) to Fx.tile(feature = Explosive(5, hp = 4, maxHp = 4)),
                Fx.row(3) to Fx.tile(feature = Explosive(6, hp = 4, maxHp = 4)),
            ),
        )
        val result = Rules.apply(state, Action.Attack(1, Fx.row(2)), catalog)
        assertThat(result.ok).isTrue()
        val after = result.state!!
        assertThat(after.featureAt(Fx.row(2))).isNull()
        assertThat(after.featureAt(Fx.row(3))).isNull()
        assertThat(result.events.filterIsInstance<GameEvent.Explosion>()).hasSize(2)
        assertThat(result.events.filterIsInstance<GameEvent.FeatureDestroyed>()).hasSize(2)
        // L'ennemi en 1 est dans le rayon de la première explosion : 4 dégâts (pas d'armure, pas de couvert).
        assertThat(after.unit(2)!!.hp).isEqualTo(6)
        assertThat(after.unit(1)!!.hp).isEqualTo(10)
    }

    @Test
    fun `explosion endommage les structures voisines sans les detruire forcement`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), weapon = rifle),
            Fx.unit(2, Side.ENEMY, Fx.row(9), weapon = melee),
            battlefield = Fx.field(
                Fx.row(2) to Fx.tile(feature = Explosive(5, hp = 2, maxHp = 4)),
                Fx.row(3) to Fx.tile(feature = Barrier(8, hp = 6, maxHp = 6)),
            ),
        )
        val result = Rules.apply(state, Action.Attack(1, Fx.row(2)), catalog)
        assertThat(result.ok).isTrue()
        // La barrière voisine perd 4 PV (couvert structurel 0 car le centre est la case explosive).
        val barrier = result.state!!.featureAt(Fx.row(3)) as Barrier
        assertThat(barrier.hp).isEqualTo(2)
    }

    @Test
    fun `fenetre IncomingAttack ouverte et PA deja debite`() {
        val state = duel()
        val result = Rules.apply(state, Action.Attack(1, Fx.row(2)), catalog)
        assertThat(result.ok).isTrue()
        val after = result.state!!
        val pending = after.pending as PendingDecision.IncomingAttack
        assertThat(pending.side).isEqualTo(Side.ENEMY)
        assertThat(pending.attack.attackerId).isEqualTo(1)
        assertThat(pending.attack.targetUnitId).isEqualTo(2)
        assertThat(pending.ripostePower).isEqualTo(2)
        assertThat(pending.riposteRange).isEqualTo(4)
        assertThat(pending.options.map { it.type }).containsExactly(ReactionType.DODGE, ReactionType.RIPOSTE)
        assertThat(after.unit(1)!!.pa).isEqualTo(1)
        assertThat(after.activeUnitId).isEqualTo(1)
        assertThat(after.unit(2)!!.hp).isEqualTo(10)
    }

    @Test
    fun `esquive reduit les degats de 2`() {
        val pendingState = Rules.apply(duel(), Action.Attack(1, Fx.row(2)), catalog).state!!
        val result = Rules.apply(pendingState, Action.React(2, ReactionType.DODGE), catalog)
        assertThat(result.ok).isTrue()
        val after = result.state!!
        assertThat(after.pending).isNull()
        assertThat(after.unit(2)!!.hp).isEqualTo(8)
        assertThat(after.reactionPoints(Side.ENEMY)).isEqualTo(2)
        assertThat(after.unit(2)!!.reactionsUsed).isEqualTo(1)
        assertThat(after.stats[2]!!.reactionsUsed).isEqualTo(1)
        assertThat(after.stats[1]!!.damageDealt).isEqualTo(2)
        assertThat(result.events).contains(GameEvent.ReactionUsed(2, ReactionType.DODGE, 1))
        val attack = result.events.filterIsInstance<GameEvent.AttackResolved>().single()
        assertThat(attack.reduction).isEqualTo(2)
        assertThat(attack.totalDamage).isEqualTo(2)
        assertThat(attack.isReaction).isFalse()
    }

    @Test
    fun `brouillage EWAR d un allie proche reduit les degats de 3`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), weapon = rifle),
            Fx.unit(2, Side.ENEMY, Fx.row(2), weapon = rifle),
            Fx.unit(3, Side.ENEMY, Fx.row(3), weapon = melee, traits = setOf(UnitTrait.EWAR)),
            Fx.unit(4, Side.ENEMY, Fx.row(7), weapon = melee, traits = setOf(UnitTrait.EWAR)),
            reactionPoints = 3,
        )
        val pendingState = Rules.apply(state, Action.Attack(1, Fx.row(2)), catalog).state!!
        val pending = pendingState.pending as PendingDecision.IncomingAttack
        assertThat(pending.options.map { it.unitId to it.type }).contains(
            (2 to ReactionType.DODGE),
            (2 to ReactionType.RIPOSTE),
            (3 to ReactionType.JAMMING),
        )
        // L'EWAR en 7 est à 5 hexes de la cible : hors rayon de brouillage.
        assertThat(pending.options.none { it.unitId == 4 }).isTrue()
        val result = Rules.apply(pendingState, Action.React(3, ReactionType.JAMMING), catalog)
        assertThat(result.ok).isTrue()
        val after = result.state!!
        assertThat(after.unit(2)!!.hp).isEqualTo(9)
        assertThat(after.unit(3)!!.reactionsUsed).isEqualTo(1)
        assertThat(after.reactionPoints(Side.ENEMY)).isEqualTo(2)
        val attack = result.events.filterIsInstance<GameEvent.AttackResolved>().single()
        assertThat(attack.reduction).isEqualTo(3)
        assertThat(attack.totalDamage).isEqualTo(1)
        assertThat(after.stats[3]!!.reactionsUsed).isEqualTo(1)
    }

    @Test
    fun `bouclier d urgence absorbe avant les PV`() {
        val state = duel(targetMaxShield = 5)
        val pendingState = Rules.apply(state, Action.Attack(1, Fx.row(2)), catalog).state!!
        val pending = pendingState.pending as PendingDecision.IncomingAttack
        val shieldOption = pending.options.single { it.type == ReactionType.EMERGENCY_SHIELD }
        assertThat(shieldOption.shieldGain).isEqualTo(3)
        val result = Rules.apply(pendingState, Action.React(2, ReactionType.EMERGENCY_SHIELD), catalog)
        assertThat(result.ok).isTrue()
        val after = result.state!!
        assertThat(after.unit(2)!!.shield).isEqualTo(0)
        assertThat(after.unit(2)!!.hp).isEqualTo(9)
        assertThat(result.events).contains(GameEvent.ShieldGained(2, 3, 3))
        val attack = result.events.filterIsInstance<GameEvent.AttackResolved>().single()
        assertThat(attack.shieldAbsorbed).isEqualTo(3)
        assertThat(attack.hpLost).isEqualTo(1)
        assertThat(attack.totalDamage).isEqualTo(4)
    }

    @Test
    fun `riposte frappe l attaquant qui survit`() {
        val pendingState = Rules.apply(duel(), Action.Attack(1, Fx.row(2)), catalog).state!!
        val result = Rules.apply(pendingState, Action.React(2, ReactionType.RIPOSTE), catalog)
        assertThat(result.ok).isTrue()
        val after = result.state!!
        assertThat(after.unit(2)!!.hp).isEqualTo(6)
        assertThat(after.unit(1)!!.hp).isEqualTo(8)
        assertThat(after.reactionPoints(Side.ENEMY)).isEqualTo(1)
        assertThat(after.stats[1]!!.damageDealt).isEqualTo(4)
        assertThat(after.stats[2]!!.damageDealt).isEqualTo(2)
        val attacks = result.events.filterIsInstance<GameEvent.AttackResolved>()
        assertThat(attacks).hasSize(2)
        assertThat(attacks[0].attackerId).isEqualTo(1)
        assertThat(attacks[0].isReaction).isFalse()
        assertThat(attacks[1].attackerId).isEqualTo(2)
        assertThat(attacks[1].targetUnitId).isEqualTo(1)
        assertThat(attacks[1].power).isEqualTo(2)
        assertThat(attacks[1].isReaction).isTrue()
        assertThat(attacks[1].isRiposte).isTrue()
    }

    @Test
    fun `pas de riposte si la cible meurt ou si l attaquant est hors de portee`() {
        val lethal = duel(targetHp = 2)
        val pendingLethal = Rules.apply(lethal, Action.Attack(1, Fx.row(2)), catalog).state!!
        val resultLethal = Rules.apply(pendingLethal, Action.React(2, ReactionType.RIPOSTE), catalog)
        assertThat(resultLethal.ok).isTrue()
        val afterLethal = resultLethal.state!!
        assertThat(afterLethal.unit(2)).isNull()
        assertThat(afterLethal.unit(1)!!.hp).isEqualTo(10)
        assertThat(resultLethal.events.filterIsInstance<GameEvent.AttackResolved>()).hasSize(1)

        // Cible avec arme de mêlée à 2 hexes de l'attaquant : riposte non proposée.
        val outOfReach = duel(targetWeapon = melee)
        val pendingOut = Rules.apply(outOfReach, Action.Attack(1, Fx.row(2)), catalog).state!!
        val options = (pendingOut.pending as PendingDecision.IncomingAttack).options
        assertThat(options.map { it.type }).containsExactly(ReactionType.DODGE)
    }

    @Test
    fun `riposte non proposee si la ligne de vue est bloquee`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), weapon = Fx.weapon(power = 4, maxRange = 4, traits = setOf(WeaponTrait.ARC))),
            Fx.unit(2, Side.ENEMY, Fx.row(2), weapon = rifle),
            battlefield = Fx.field(Fx.row(1) to Fx.tile(TerrainType.CRYSTAL)),
        )
        val pendingState = Rules.apply(state, Action.Attack(1, Fx.row(2)), catalog).state!!
        val options = (pendingState.pending as PendingDecision.IncomingAttack).options
        assertThat(options.map { it.type }).containsExactly(ReactionType.DODGE)
    }

    @Test
    fun `refuser une attaque entrante la resout normalement`() {
        val pendingState = Rules.apply(duel(), Action.Attack(1, Fx.row(2)), catalog).state!!
        val result = Rules.apply(pendingState, Action.DeclineReaction, catalog)
        assertThat(result.ok).isTrue()
        assertThat(result.state!!.unit(2)!!.hp).isEqualTo(6)
        assertThat(result.events).contains(GameEvent.ReactionDeclined(Side.ENEMY))
        assertThat(result.state.pending).isNull()
    }

    @Test
    fun `options de reaction d une cible etourdie ou epuisee`() {
        val stunned = duel(targetStatuses = mapOf(StatusType.STUNNED to 1))
        val stunnedPending = Rules.apply(stunned, Action.Attack(1, Fx.row(2)), catalog).state!!
        // Aucune option (cible étourdie, pas d'EWAR) : l'attaque se résout immédiatement.
        assertThat(stunnedPending.pending).isNull()
        assertThat(stunnedPending.unit(2)!!.hp).isEqualTo(6)

        val noPool = duel(enemyPoints = 0)
        val noPoolState = Rules.apply(noPool, Action.Attack(1, Fx.row(2)), catalog).state!!
        assertThat(noPoolState.pending).isNull()
        assertThat(noPoolState.unit(2)!!.hp).isEqualTo(6)
    }

    @Test
    fun `apercu de l attaque sur unite et structure`() {
        val state = duel()
        val preview = Rules.previewAttack(state, 1, Fx.row(2), catalog)!!
        assertThat(preview.targetUnitId).isEqualTo(2)
        assertThat(preview.power).isEqualTo(4)
        assertThat(preview.reduction).isEqualTo(2)
        assertThat(preview.armor).isEqualTo(0)
        assertThat(preview.shieldDamage).isEqualTo(0)
        assertThat(preview.hpDamage).isEqualTo(2)
        assertThat(preview.lethal).isFalse()
        assertThat(preview.targetMaxHp).isEqualTo(10)
        assertThat(preview.targetHpAfter).isEqualTo(8)
        assertThat(preview.totalDamage).isEqualTo(2)

        // Sans réaction disponible : dégâts complets.
        val noReact = duel(enemyPoints = 0)
        val full = Rules.previewAttack(noReact, 1, Fx.row(2), catalog)!!
        assertThat(full.reduction).isEqualTo(0)
        assertThat(full.hpDamage).isEqualTo(4)
        assertThat(full.lethal).isFalse()

        // Cible avec bouclier et bouclier d'urgence.
        val shielded = duel(targetHp = 3, targetShield = 1, targetMaxShield = 5)
        val shieldedPreview = Rules.previewAttack(shielded, 1, Fx.row(2), catalog)!!
        assertThat(shieldedPreview.reduction).isEqualTo(2)
        assertThat(shieldedPreview.shieldDamage).isEqualTo(2)
        assertThat(shieldedPreview.hpDamage).isEqualTo(0)
        assertThat(shieldedPreview.lethal).isFalse()

        // Cible létale.
        val lethal = duel(targetHp = 2)
        val lethalPreview = Rules.previewAttack(lethal, 1, Fx.row(2), catalog)!!
        assertThat(lethalPreview.hpDamage).isEqualTo(2)
        assertThat(lethalPreview.lethal).isTrue()
        assertThat(lethalPreview.targetHpAfter).isEqualTo(0)
    }

    @Test
    fun `apercu structure et cas invalides`() {
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), weapon = rifle),
            Fx.unit(2, Side.ENEMY, Fx.row(9), weapon = melee),
            battlefield = Fx.field(
                Fx.row(1) to Fx.tile(feature = Explosive(8, hp = 4, maxHp = 4)),
                Fx.row(2) to Fx.tile(feature = Barrier(7, hp = 6, maxHp = 6)),
            ),
        )
        val barrierPreview = Rules.previewAttack(state, 1, Fx.row(2), catalog)!!
        assertThat(barrierPreview.targetUnitId).isNull()
        assertThat(barrierPreview.hpDamage).isEqualTo(4)
        assertThat(barrierPreview.lethal).isFalse()
        assertThat(barrierPreview.targetMaxHp).isEqualTo(6)
        assertThat(barrierPreview.targetHpAfter).isEqualTo(2)
        val explosivePreview = Rules.previewAttack(state, 1, Fx.row(1), catalog)!!
        assertThat(explosivePreview.hpDamage).isEqualTo(4)
        assertThat(explosivePreview.lethal).isTrue()
        assertThat(explosivePreview.targetHpAfter).isEqualTo(0)
        assertThat(Rules.previewAttack(state, 1, Fx.row(0), catalog)).isNull()
        assertThat(Rules.previewAttack(state, 99, Fx.row(2), catalog)).isNull()
        assertThat(Rules.previewAttack(state, 2, Fx.row(0), catalog)).isNull()
    }

    @Test
    fun `armes perforante et en cloche`() {
        val piercing = Fx.weapon(power = 4, maxRange = 4, traits = setOf(WeaponTrait.PIERCING))
        val state = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), weapon = piercing),
            Fx.unit(2, Side.ENEMY, Fx.row(2), armor = 2, weapon = melee),
            battlefield = Fx.field(Fx.row(1) to Fx.tile(TerrainType.DEBRIS)),
            reactionPoints = 0,
        )
        val after = Rules.apply(state, Action.Attack(1, Fx.row(2)), catalog).state!!
        // Couvert 1 (débris en 1, plus proche de l'attaquant) : 4 - 2 = 2, armure ignorée.
        assertThat(after.unit(2)!!.hp).isEqualTo(8)
        val attack = after.let { Rules.apply(state, Action.Attack(1, Fx.row(2)), catalog).events }
            .filterIsInstance<GameEvent.AttackResolved>().single()
        assertThat(attack.cover).isEqualTo(1)
        assertThat(attack.armorApplied).isEqualTo(0)

        val arc = Fx.weapon(power = 4, maxRange = 4, traits = setOf(WeaponTrait.ARC))
        val arcState = Fx.state(
            Fx.unit(1, Side.PLAYER, Fx.row(0), weapon = arc),
            Fx.unit(2, Side.ENEMY, Fx.row(2), armor = 2, weapon = melee),
            battlefield = Fx.field(
                Fx.row(1) to Fx.tile(TerrainType.DEBRIS),
                Fx.row(2) to Fx.tile(TerrainType.PLAIN),
            ),
            reactionPoints = 0,
        )
        val arcAfter = Rules.apply(arcState, Action.Attack(1, Fx.row(2)), catalog).state!!
        // ARC ignore le couvert : 4 - 2 (armure) = 2.
        assertThat(arcAfter.unit(2)!!.hp).isEqualTo(8)
    }
}
