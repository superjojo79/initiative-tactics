package io.github.superjojo79.initiative.engine.rules

import io.github.superjojo79.initiative.engine.catalog.Catalog
import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.engine.model.GameEvent
import io.github.superjojo79.initiative.engine.model.PendingAttack
import io.github.superjojo79.initiative.engine.model.PendingDecision
import io.github.superjojo79.initiative.engine.model.ReactionOption
import io.github.superjojo79.initiative.engine.model.ReactionType
import io.github.superjojo79.initiative.engine.model.RuleConstants
import io.github.superjojo79.initiative.engine.model.StatusType
import io.github.superjojo79.initiative.engine.model.UnitState
import io.github.superjojo79.initiative.engine.model.UnitTrait
import io.github.superjojo79.initiative.engine.model.WeaponTrait

/**
 * Réactions hors tour : construction des options (fenêtres `AfterMove` et `IncomingAttack`) et effets.
 *
 * Choix d'interprétation :
 * - EMBUSCADE ignore le couvert (`arc = true`) et ne vérifie pas la ligne de vue ;
 * - RIPOSTE exige que l'attaquant soit à portée de l'arme du riposteur (min..max) et en vue
 *   (sauf arme ARC) ;
 * - une option n'est proposée que si la réserve du camp peut en payer le coût.
 */
internal object Reactions {

    /** Vrai si l'unité peut encore réagir dans la manche (vivante, non étourdie, quota non épuisé). */
    fun canUnitReact(unit: UnitState): Boolean =
        unit.alive && unit.status(StatusType.STUNNED) == 0 && unit.reactionsUsed < unit.reactionMax

    /** Options de la fenêtre `AfterMove` après le déplacement de [movedUnitId]. */
    fun afterMoveOptions(state: BattleState, movedUnitId: Int, catalog: Catalog): List<ReactionOption> {
        val moved = state.unit(movedUnitId)?.takeIf { it.alive } ?: return emptyList()
        val side = moved.side.opponent()
        val pool = state.reactionPoints(side)
        val options = ArrayList<ReactionOption>()
        val reactors = state.units.values
            .filter { it.alive && it.side == side && canUnitReact(it) }
            .sortedBy { it.id }
        for (u in reactors) {
            val dist = u.pos.distanceTo(moved.pos)
            val weapon = u.weapon
            if (weapon.maxRange >= 2) {
                val cost = u.reactionCost(ReactionType.OVERWATCH, RuleConstants.reactionBaseCost(ReactionType.OVERWATCH))
                val inRange = dist >= weapon.minRange && dist <= weapon.maxRange
                val visible = inRange &&
                    (WeaponTrait.ARC in weapon.traits || Visibility.hasLineOfSight(state, u.pos, moved.pos))
                if (cost <= pool && visible) {
                    val power = (weapon.power - RuleConstants.OVERWATCH_POWER_PENALTY).coerceAtLeast(1) +
                        u.reactionBonus(ReactionType.OVERWATCH)
                    options.add(
                        ReactionOption(
                            unitId = u.id,
                            type = ReactionType.OVERWATCH,
                            cost = cost,
                            power = power,
                            rangeMax = weapon.maxRange,
                        ),
                    )
                }
            }
            if (u.hasTrait(UnitTrait.AMBUSHER) && dist <= 2) {
                val cost = u.reactionCost(ReactionType.AMBUSH, RuleConstants.reactionBaseCost(ReactionType.AMBUSH))
                if (cost <= pool) {
                    val power = (weapon.power / 2).coerceAtLeast(1) + u.reactionBonus(ReactionType.AMBUSH)
                    options.add(
                        ReactionOption(
                            unitId = u.id,
                            type = ReactionType.AMBUSH,
                            cost = cost,
                            power = power,
                            rangeMax = 2,
                        ),
                    )
                }
            }
        }
        return options
    }

    /** Fenêtre `AfterMove` si le camp adverse a au moins une option. */
    fun afterMoveDecision(state: BattleState, movedUnitId: Int, catalog: Catalog): PendingDecision.AfterMove? {
        val moved = state.unit(movedUnitId)?.takeIf { it.alive } ?: return null
        val options = afterMoveOptions(state, movedUnitId, catalog)
        if (options.isEmpty()) return null
        return PendingDecision.AfterMove(moved.side.opponent(), movedUnitId, options)
    }

    /** Options de la fenêtre `IncomingAttack` pour l'attaque [attack]. */
    fun incomingOptions(state: BattleState, attacker: UnitState?, attack: PendingAttack, catalog: Catalog): List<ReactionOption> {
        val targetId = attack.targetUnitId ?: return emptyList()
        val target = state.units[targetId]?.takeIf { it.alive } ?: return emptyList()
        val side = target.side
        val pool = state.reactionPoints(side)
        val options = ArrayList<ReactionOption>()
        if (canUnitReact(target)) {
            val dodgeCost = target.reactionCost(ReactionType.DODGE, RuleConstants.reactionBaseCost(ReactionType.DODGE))
            if (dodgeCost <= pool) {
                val reduction = RuleConstants.DODGE_REDUCTION + target.reactionBonus(ReactionType.DODGE)
                options.add(
                    ReactionOption(
                        unitId = target.id,
                        type = ReactionType.DODGE,
                        cost = dodgeCost,
                        reduction = reduction,
                    ),
                )
            }
            if (target.maxShield > 0) {
                val shieldCost = target.reactionCost(
                    ReactionType.EMERGENCY_SHIELD,
                    RuleConstants.reactionBaseCost(ReactionType.EMERGENCY_SHIELD),
                )
                if (shieldCost <= pool) {
                    val gain = RuleConstants.EMERGENCY_SHIELD_GAIN + target.reactionBonus(ReactionType.EMERGENCY_SHIELD)
                    options.add(
                        ReactionOption(
                            unitId = target.id,
                            type = ReactionType.EMERGENCY_SHIELD,
                            cost = shieldCost,
                            shieldGain = gain,
                        ),
                    )
                }
            }
            val riposteCost = target.reactionCost(ReactionType.RIPOSTE, RuleConstants.reactionBaseCost(ReactionType.RIPOSTE))
            if (attacker != null && riposteCost <= pool) {
                val dist = target.pos.distanceTo(attacker.pos)
                val inRange = dist >= target.weapon.minRange && dist <= target.weapon.maxRange
                val visible = inRange &&
                    (WeaponTrait.ARC in target.weapon.traits || Visibility.hasLineOfSight(state, target.pos, attacker.pos))
                if (visible) {
                    val power = (target.weapon.power / 2).coerceAtLeast(1) + target.reactionBonus(ReactionType.RIPOSTE)
                    options.add(
                        ReactionOption(
                            unitId = target.id,
                            type = ReactionType.RIPOSTE,
                            cost = riposteCost,
                            power = power,
                            rangeMax = target.weapon.maxRange,
                        ),
                    )
                }
            }
        }
        val allies = state.units.values
            .filter { it.alive && it.side == target.side && it.id != target.id && it.hasTrait(UnitTrait.EWAR) && canUnitReact(it) }
            .sortedBy { it.id }
        for (u in allies) {
            if (u.pos.distanceTo(target.pos) > RuleConstants.JAMMING_RANGE) continue
            val jamCost = u.reactionCost(ReactionType.JAMMING, RuleConstants.reactionBaseCost(ReactionType.JAMMING))
            if (jamCost > pool) continue
            val reduction = RuleConstants.JAMMING_REDUCTION + u.reactionBonus(ReactionType.JAMMING)
            options.add(
                ReactionOption(
                    unitId = u.id,
                    type = ReactionType.JAMMING,
                    cost = jamCost,
                    reduction = reduction,
                    rangeMax = RuleConstants.JAMMING_RANGE,
                ),
            )
        }
        return options
    }

    /** Fenêtre `IncomingAttack` si le camp ciblé a au moins une option. */
    fun incomingDecision(
        state: BattleState,
        attacker: UnitState?,
        attack: PendingAttack,
        catalog: Catalog,
    ): PendingDecision.IncomingAttack? {
        val target = attack.targetUnitId?.let { state.units[it] }?.takeIf { it.alive } ?: return null
        val options = incomingOptions(state, attacker, attack, catalog)
        if (options.isEmpty()) return null
        val riposte = options.firstOrNull { it.type == ReactionType.RIPOSTE }
        return PendingDecision.IncomingAttack(
            side = target.side,
            attack = attack,
            options = options,
            ripostePower = riposte?.power ?: 0,
            riposteRange = riposte?.rangeMax ?: 0,
        )
    }

    /** Résout l'effet d'une option de réaction choisie (hors débit de points et statistiques). */
    fun resolveOption(ctx: RuleContext, pending: PendingDecision, option: ReactionOption) {
        when (pending) {
            is PendingDecision.AfterMove -> resolveAfterMove(ctx, pending, option)
            is PendingDecision.IncomingAttack -> resolveIncoming(ctx, pending, option)
        }
    }

    private fun resolveAfterMove(ctx: RuleContext, pending: PendingDecision.AfterMove, option: ReactionOption) {
        val reactor = ctx.unit(option.unitId) ?: return
        val moved = ctx.unit(pending.movedUnitId) ?: return
        val weapon = reactor.weapon
        val arc = if (option.type == ReactionType.AMBUSH) true else WeaponTrait.ARC in weapon.traits
        val attack = PendingAttack(
            attackerId = reactor.id,
            sourceId = weapon.id,
            targetHex = moved.pos,
            targetUnitId = moved.id,
            power = option.power,
            kind = weapon.kind,
            piercing = WeaponTrait.PIERCING in weapon.traits,
            arc = arc,
            antiStructure = WeaponTrait.ANTI_STRUCTURE in weapon.traits,
            isReaction = true,
        )
        Combat.resolveAttack(ctx, attack)
    }

    private fun resolveIncoming(ctx: RuleContext, pending: PendingDecision.IncomingAttack, option: ReactionOption) {
        val attack = pending.attack
        when (option.type) {
            ReactionType.DODGE, ReactionType.JAMMING -> {
                Combat.resolveAttack(ctx, attack, option.reduction)
            }
            ReactionType.EMERGENCY_SHIELD -> {
                val targetId = attack.targetUnitId
                val target = targetId?.let { ctx.unit(it) }
                if (target != null && option.shieldGain > 0) {
                    val newShield = target.shield + option.shieldGain
                    ctx.updateUnit(target.copy(shield = newShield))
                    ctx.emit(GameEvent.ShieldGained(target.id, option.shieldGain, newShield))
                }
                Combat.resolveAttack(ctx, attack, 0)
            }
            ReactionType.RIPOSTE -> {
                Combat.resolveAttack(ctx, attack, 0)
                val reactorId = option.unitId
                val attackerId = attack.attackerId
                val reactor = ctx.unit(reactorId)
                val attacker = ctx.unit(attackerId)
                if (reactor != null && attacker != null) {
                    val dist = reactor.pos.distanceTo(attacker.pos)
                    val inRange = dist >= reactor.weapon.minRange && dist <= reactor.weapon.maxRange
                    val arc = WeaponTrait.ARC in reactor.weapon.traits
                    val visible = arc || Visibility.hasLineOfSight(ctx.state, reactor.pos, attacker.pos)
                    if (inRange && visible) {
                        val riposte = PendingAttack(
                            attackerId = reactor.id,
                            sourceId = reactor.weapon.id,
                            targetHex = attacker.pos,
                            targetUnitId = attacker.id,
                            power = option.power,
                            kind = reactor.weapon.kind,
                            piercing = WeaponTrait.PIERCING in reactor.weapon.traits,
                            arc = arc,
                            antiStructure = WeaponTrait.ANTI_STRUCTURE in reactor.weapon.traits,
                            isReaction = true,
                            isRiposte = true,
                        )
                        Combat.resolveAttack(ctx, riposte)
                    }
                }
            }
            else -> {}
        }
    }
}
