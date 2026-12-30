package io.github.superjojo79.initiative.engine.ai

import io.github.superjojo79.initiative.engine.catalog.AbilityKind
import io.github.superjojo79.initiative.engine.catalog.Catalog
import io.github.superjojo79.initiative.engine.model.Action
import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.engine.model.Hex
import io.github.superjojo79.initiative.engine.model.PendingDecision
import io.github.superjojo79.initiative.engine.model.ReactionOption
import io.github.superjojo79.initiative.engine.model.ReactionType
import io.github.superjojo79.initiative.engine.model.StatusType
import io.github.superjojo79.initiative.engine.model.TerrainType
import io.github.superjojo79.initiative.engine.model.UnitState
import io.github.superjojo79.initiative.engine.model.UnitTrait
import io.github.superjojo79.initiative.engine.rules.Rules

/**
 * IA de niveau Recrue : comportement simple mais légal. Chaque unité approche l'ennemi le plus proche,
 * attaque une cible à portée, utilise parfois un soin ou une aptitude, et ne réagit qu'à une attaque
 * mortelle évidente (esquive ou bouclier d'urgence).
 */
class RecruitAi : Ai {

    override fun chooseAction(state: BattleState, catalog: Catalog): Action {
        val side = state.activeSide
        val activeId = state.activeUnitId
        if (activeId != null) {
            val active = state.units[activeId]
            if (active == null || !active.alive) return fallbackAction(state)
            return recruitAction(state, active, catalog)
        }
        val activatable = Rules.activatableUnits(state, side).distinct().sorted()
        if (activatable.isEmpty()) return fallbackAction(state)
        val unit = activatable.firstNotNullOfOrNull { id ->
            state.units[id]?.takeIf { it.alive && it.side == side }
        } ?: return Action.EndActivation(activatable.first())
        return recruitAction(state, unit, catalog)
    }

    override fun chooseReaction(state: BattleState, pending: PendingDecision, catalog: Catalog): ReactionOption? {
        if (pending.options.isEmpty()) return null
        return when (pending) {
            is PendingDecision.AfterMove -> null
            is PendingDecision.IncomingAttack -> {
                val attack = pending.attack
                val target = attack.targetUnitId?.let { state.units[it] } ?: return null
                if (!target.alive || target.side != pending.side) return null
                val raw = AiSupport.estimateIncoming(state, attack, target)
                if (!raw.lethal) return null
                val reserve = state.reactionPoints(pending.side)
                val candidates = pending.options.filter { option ->
                    option.cost <= reserve &&
                        (option.type == ReactionType.DODGE || option.type == ReactionType.JAMMING ||
                            option.type == ReactionType.EMERGENCY_SHIELD) &&
                        AiSupport.survivesIncoming(state, attack, target, option)
                }
                candidates.minWithOrNull(
                    compareBy<ReactionOption> { it.cost }
                        .thenBy { it.unitId }
                        .thenBy { it.type.ordinal }
                )
            }
        }
    }

    private fun fallbackAction(state: BattleState): Action {
        val active = state.activeUnitId
        if (active != null) return Action.EndActivation(active)
        val side = state.activeSide
        val candidate = Rules.activatableUnits(state, side).minOrNull()
            ?: state.units.values.filter { it.alive && it.side == side }.map { it.id }.minOrNull()
            ?: 0
        return Action.EndActivation(candidate)
    }

    private fun recruitAction(state: BattleState, unit: UnitState, catalog: Catalog): Action {
        val end = Action.EndActivation(unit.id)
        if (unit.status(StatusType.STUNNED) > 0) return end
        val pa = Rules.paAvailable(state, unit.id)
        if (pa <= 0) return end
        val units = AiSupport.orderedUnits(state)
        val enemies = AiSupport.unitsOf(state, unit.side.opponent())

        // 1. Attaque de base sur la cible à portée la plus proche.
        if (pa >= 1) {
            val targets = Rules.attackTargets(state, unit.id).distinct()
            if (targets.isNotEmpty()) {
                val bestTarget = targets.minWithOrNull(
                    compareBy<Hex> { hex -> targetDistance(unit.pos, enemies, hex) }
                        .thenBy { hex -> AiSupport.unitAt(units, hex)?.hp ?: Int.MAX_VALUE }
                        .thenBy { it.r }
                        .thenBy { it.q }
                )
                if (bestTarget != null) return Action.Attack(unit.id, bestTarget)
            }
        }

        // 2. Soin d'un allié blessé (ou de soi-même), une fois sur deux.
        for (abilityId in unit.abilityIds.sorted()) {
            val def = catalog.abilities[abilityId] ?: continue
            if (def.kind != AbilityKind.NANITE_REPAIR) continue
            if (def.costPa > pa || (unit.cooldowns[abilityId] ?: 0) > 0) continue
            val targets = Rules.abilityTargets(state, unit.id, abilityId, catalog)
                .distinct().sortedWith(AiSupport.HEX_ORDER)
            val best = targets
                .mapNotNull { hex ->
                    AiSupport.unitAt(units, hex)
                        ?.takeIf { it.side == unit.side && it.hp < it.maxHp }
                        ?.let { it to hex }
                }
                .minWithOrNull(
                    compareBy<Pair<UnitState, Hex>> { it.first.hp }.thenBy { it.second.r }.thenBy { it.second.q }
                )
            if (best != null && ((state.round + unit.id) % 2 == 0 || best.first.id == unit.id)) {
                return Action.UseAbility(unit.id, abilityId, best.second)
            }
        }

        // 3. Aptitude offensive simple, utilisée par intermittence.
        for (abilityId in unit.abilityIds.sorted()) {
            val def = catalog.abilities[abilityId] ?: continue
            if (def.kind == AbilityKind.NANITE_REPAIR) continue
            if (def.costPa > pa || (unit.cooldowns[abilityId] ?: 0) > 0) continue
            if (!isOffensive(def.kind)) continue
            val targets = Rules.abilityTargets(state, unit.id, abilityId, catalog).distinct()
            if (targets.isEmpty()) continue
            if ((state.round + unit.id) % 3 != 0 && unit.hp * 2 > unit.maxHp) continue
            val target = targets.minWithOrNull(
                compareBy<Hex> { hex -> enemies.minOfOrNull { it.pos.distanceTo(hex) } ?: Int.MAX_VALUE }
                    .thenBy { it.r }
                    .thenBy { it.q }
            )
            if (target != null) return Action.UseAbility(unit.id, abilityId, target)
        }

        // 4. Interaction adjacente éventuelle (console ou tourelle).
        if (pa >= 1) {
            val interact = Rules.interactTargets(state, unit.id).distinct().sortedWith(AiSupport.HEX_ORDER).firstOrNull()
            if (interact != null) return Action.Interact(unit.id, interact)
        }

        // 5. Déplacement vers l'ennemi le plus proche, en évitant de finir sur du plasma.
        if (pa >= 1) {
            val nearestNow = enemies.minOfOrNull { it.pos.distanceTo(unit.pos) }
            if (nearestNow != null) {
                val reachable = Rules.movementRange(state, unit.id)
                val best = reachable.keys
                    .asSequence()
                    .filter { it != unit.pos }
                    .minWithOrNull(
                        compareBy<Hex> { hex -> enemies.minOfOrNull { it.pos.distanceTo(hex) } ?: Int.MAX_VALUE }
                            .thenBy { hex -> if (isPlasmaHazard(state, unit, hex)) 1 else 0 }
                            .thenBy { it.r }
                            .thenBy { it.q }
                    )
                if (best != null) {
                    val nearestBest = enemies.minOf { it.pos.distanceTo(best) }
                    val onPlasmaNow = isPlasmaHazard(state, unit, unit.pos)
                    val better = nearestBest < nearestNow ||
                        (onPlasmaNow && !isPlasmaHazard(state, unit, best) && nearestBest <= nearestNow)
                    if (better) return Action.Move(unit.id, best)
                }
            }
        }
        return end
    }

    private fun isOffensive(kind: AbilityKind): Boolean = when (kind) {
        AbilityKind.AREA_SUPPRESSION, AbilityKind.ROCKET_SALVO, AbilityKind.SHOCKWAVE,
        AbilityKind.ACID_SPIT, AbilityKind.PIERCING_SHOT, AbilityKind.CHARGE, AbilityKind.MARK,
        AbilityKind.JAM_PULSE -> true
        else -> false
    }

    private fun targetDistance(unitPos: Hex, enemies: List<UnitState>, hex: Hex): Int {
        val enemy = enemies.firstOrNull { it.alive && it.pos == hex }
        return enemy?.pos?.distanceTo(unitPos) ?: hex.distanceTo(unitPos)
    }

    private fun isPlasmaHazard(state: BattleState, unit: UnitState, hex: Hex): Boolean =
        AiSupport.terrain(state, hex) == TerrainType.PLASMA && !unit.hasTrait(UnitTrait.CLIMBER)
}
