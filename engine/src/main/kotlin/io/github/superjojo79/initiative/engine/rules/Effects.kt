package io.github.superjojo79.initiative.engine.rules

import io.github.superjojo79.initiative.engine.catalog.AbilityDef
import io.github.superjojo79.initiative.engine.catalog.AbilityKind
import io.github.superjojo79.initiative.engine.catalog.Catalog
import io.github.superjojo79.initiative.engine.catalog.StatusFilter
import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.engine.model.GameEvent
import io.github.superjojo79.initiative.engine.model.Hex
import io.github.superjojo79.initiative.engine.model.PendingAttack
import io.github.superjojo79.initiative.engine.model.RuleConstants
import io.github.superjojo79.initiative.engine.model.RuleError
import io.github.superjojo79.initiative.engine.model.StatusType
import io.github.superjojo79.initiative.engine.model.TerrainType
import io.github.superjojo79.initiative.engine.model.UnitState
import io.github.superjojo79.initiative.engine.model.UnitTrait

/**
 * Résolution des aptitudes actives (les 15 `AbilityKind`), hors fenêtres de réaction qui sont
 * orchestrées par `Rules` / `Reactions`.
 *
 * Choix d'interprétation :
 * - une aptitude `selfOnly` exige `targetHex == caster.pos` ;
 * - la ligne de vue n'est jamais requise pour `ACID_SPIT`, `ROCKET_SALVO`, `JAM_PULSE` et
 *   `PHASE_JUMP` ; pour les autres types, `AbilityDef.needsLos` fait foi ;
 * - les placements (tourelle, barrière, essaim, saut de phase) exigent une case sans unité ni
 *   élément et franchissable par le terrain (un pont actif reste franchissable) ;
 * - `CHARGE` : si `dash` vaut 0, le budget de déplacement standard de l'unité est utilisé ; rester
 *   sur place est autorisé lorsque le lanceur est déjà adjacent à la cible.
 */
internal object Effects {

    /** Vrai si l'aptitude cible une unité (plutôt qu'un hexagone). */
    fun targetsUnit(kind: AbilityKind): Boolean = when (kind) {
        AbilityKind.MARK,
        AbilityKind.NANITE_REPAIR,
        AbilityKind.SHIELD_PROJECTION,
        AbilityKind.CHARGE,
        AbilityKind.ACID_SPIT,
        AbilityKind.PIERCING_SHOT,
        AbilityKind.SHIELD_SURGE,
        -> true
        else -> false
    }

    /** Ligne de vue requise pour cette aptitude. */
    private fun needsLos(ability: AbilityDef): Boolean = when (ability.kind) {
        AbilityKind.ACID_SPIT, AbilityKind.ROCKET_SALVO, AbilityKind.JAM_PULSE, AbilityKind.PHASE_JUMP -> false
        else -> ability.needsLos
    }

    private fun capacity(unit: UnitState, gain: Int): Int =
        if (unit.maxShield > 0) unit.maxShield + gain else gain

    /** Valide la cible de l'aptitude (null si valide). */
    fun targetError(state: BattleState, caster: UnitState, ability: AbilityDef, targetHex: Hex, catalog: Catalog): RuleError? {
        if (ability.selfOnly) return if (targetHex == caster.pos) null else RuleError.INVALID_TARGET
        val tile = state.battlefield.tile(targetHex) ?: return RuleError.INVALID_TARGET
        val dist = caster.pos.distanceTo(targetHex)
        if (dist < ability.minRange || dist > ability.maxRange) return RuleError.OUT_OF_RANGE
        val targetUnit = state.unitAt(targetHex)
        val losRequired = needsLos(ability)
        return when (ability.kind) {
            AbilityKind.MARK, AbilityKind.PIERCING_SHOT, AbilityKind.ACID_SPIT -> {
                val target = targetUnit ?: return RuleError.INVALID_TARGET
                if (target.side == caster.side) return RuleError.INVALID_TARGET
                if (losRequired && !Visibility.hasLineOfSight(state, caster.pos, targetHex)) {
                    RuleError.NO_LINE_OF_SIGHT
                } else {
                    null
                }
            }
            AbilityKind.CHARGE -> {
                val target = targetUnit ?: return RuleError.INVALID_TARGET
                if (target.side == caster.side) return RuleError.INVALID_TARGET
                if (losRequired && !Visibility.hasLineOfSight(state, caster.pos, targetHex)) {
                    return RuleError.NO_LINE_OF_SIGHT
                }
                if (chargeDestination(state, caster, target.pos, ability) == null) RuleError.UNREACHABLE else null
            }
            AbilityKind.NANITE_REPAIR, AbilityKind.SHIELD_PROJECTION -> {
                val target = targetUnit ?: return RuleError.INVALID_TARGET
                if (target.side != caster.side) return RuleError.INVALID_TARGET
                if (losRequired && !Visibility.hasLineOfSight(state, caster.pos, targetHex)) {
                    RuleError.NO_LINE_OF_SIGHT
                } else {
                    null
                }
            }
            AbilityKind.SHIELD_SURGE -> if (targetHex == caster.pos) null else RuleError.INVALID_TARGET
            AbilityKind.DEPLOY_TURRET, AbilityKind.ENERGY_BARRIER, AbilityKind.SPAWN_SWARM -> {
                if (targetUnit != null || tile.feature != null) return RuleError.INVALID_TARGET
                if (!Movement.isPassable(state, tile, null, false)) return RuleError.INVALID_TARGET
                if (ability.kind == AbilityKind.SPAWN_SWARM) {
                    val spawn = ability.spawnUnit
                    if (spawn == null || catalog.archetypes[spawn] == null) return RuleError.INVALID_TARGET
                }
                if (losRequired && !Visibility.hasLineOfSight(state, caster.pos, targetHex)) {
                    RuleError.NO_LINE_OF_SIGHT
                } else {
                    null
                }
            }
            AbilityKind.PHASE_JUMP -> {
                if (targetUnit != null) return RuleError.INVALID_TARGET
                if (!Movement.isPassable(state, tile, tile.feature, false)) return RuleError.INVALID_TARGET
                null
            }
            AbilityKind.AREA_SUPPRESSION -> {
                if (losRequired && !Visibility.hasLineOfSight(state, caster.pos, targetHex)) {
                    RuleError.NO_LINE_OF_SIGHT
                } else {
                    null
                }
            }
            AbilityKind.ROCKET_SALVO, AbilityKind.JAM_PULSE, AbilityKind.SHOCKWAVE -> null
        }
    }

    /** Cibles valides (hexagones) de l'aptitude pour [caster]. */
    fun abilityTargets(state: BattleState, caster: UnitState, ability: AbilityDef, catalog: Catalog): List<Hex> {
        if (!caster.alive) return emptyList()
        val candidates: List<Hex> = if (targetsUnit(ability.kind)) {
            state.units.values.filter { it.alive }.map { it.pos }.distinct()
        } else {
            val reach = if (ability.maxRange > 0) caster.pos.range(ability.maxRange) else listOf(caster.pos)
            reach.filter { state.battlefield.contains(it) }
        }
        val result = ArrayList<Hex>()
        for (hex in candidates) {
            if (targetError(state, caster, ability, hex, catalog) == null) result.add(hex)
        }
        return result.distinct().sortedWith(compareBy({ it.r }, { it.q }))
    }

    /** Hexagone libre adjacent à [targetPos] accessible en `dash` pas (le moins coûteux), ou null. */
    fun chargeDestination(state: BattleState, caster: UnitState, targetPos: Hex, ability: AbilityDef): Hex? {
        val budget = if (ability.dash > 0) ability.dash else Movement.moveBudget(caster)
        val candidates = ArrayList<Hex>()
        if (caster.pos.distanceTo(targetPos) == 1) candidates.add(caster.pos)
        candidates.addAll(
            targetPos.neighbors().filter { it != caster.pos && Movement.canEnter(state, caster, it) },
        )
        var best: Hex? = null
        var bestCost = Int.MAX_VALUE
        val ordered = candidates.distinct().sortedWith(compareBy({ it.r }, { it.q }))
        for (candidate in ordered) {
            val cost = Movement.pathCost(state, caster, candidate, budget) ?: continue
            if (cost < bestCost) {
                bestCost = cost
                best = candidate
            }
        }
        return best
    }

    /** Applique les dégâts de plasma si l'unité termine sur une case PLASMA (sauf CLIMBER). */
    fun applyPlasmaOnTile(ctx: RuleContext, unitId: Int): Boolean {
        val unit = ctx.unit(unitId) ?: return false
        if (unit.hasTrait(UnitTrait.CLIMBER)) return true
        val tile = ctx.state.battlefield.tile(unit.pos) ?: return true
        if (tile.terrain != TerrainType.PLASMA) return true
        return ctx.applyHazard(unitId, RuleConstants.PLASMA_DAMAGE, "plasma", "Plasma")
    }

    private fun statusFilterAccepts(filter: StatusFilter, caster: UnitState, target: UnitState): Boolean =
        when (filter) {
            StatusFilter.ALL -> true
            StatusFilter.ENEMIES -> target.side != caster.side
            StatusFilter.ALLIES -> target.side == caster.side
        }

    private fun addShield(ctx: RuleContext, unitId: Int, gain: Int, cap: Int) {
        val unit = ctx.unit(unitId) ?: return
        if (gain <= 0) return
        val newShield = minOf(cap, unit.shield + gain)
        val added = newShield - unit.shield
        if (added <= 0) return
        ctx.updateUnit(unit.copy(shield = newShield))
        ctx.emit(GameEvent.ShieldGained(unitId, added, newShield))
    }

    /**
     * Résout une aptitude déjà validée et payée (hors PA/recharge).
     * Renvoie l'attaque en attente si l'aptitude ouvre une fenêtre `IncomingAttack`, sinon null.
     */
    fun resolve(ctx: RuleContext, casterId: Int, ability: AbilityDef, targetHex: Hex): PendingAttack? {
        val caster = ctx.unit(casterId) ?: return null
        when (ability.kind) {
            AbilityKind.AREA_SUPPRESSION -> {
                val victims = ctx.state.units.values
                    .filter { it.alive && it.side != caster.side && it.pos.distanceTo(targetHex) <= ability.aoe }
                    .map { it.id }
                    .sorted()
                for (id in victims) {
                    val u = ctx.unit(id) ?: continue
                    ctx.applyZoneDamage(
                        attackerId = casterId,
                        target = u,
                        power = ability.power,
                        sourceId = ability.id,
                        sourceName = ability.name,
                        piercing = ability.piercing,
                        arc = false,
                    )
                }
                applyStatusToZone(ctx, caster, ability, targetHex)
                return null
            }
            AbilityKind.MARK -> {
                val target = ctx.state.unitAt(targetHex) ?: return null
                val status = ability.appliesStatus ?: StatusType.MARKED
                val duration = if (ability.statusDuration > 0) ability.statusDuration else 2
                ctx.applyStatus(target.id, status, duration)
                return null
            }
            AbilityKind.DEPLOY_TURRET -> {
                ctx.spawnTurret(caster, targetHex, ability)
                return null
            }
            AbilityKind.NANITE_REPAIR -> {
                val target = ctx.unit(ctx.state.unitAt(targetHex)?.id ?: return null) ?: return null
                val healed = minOf(ability.heal, target.maxHp - target.hp).coerceAtLeast(0)
                if (healed > 0) {
                    val after = target.hp + healed
                    ctx.updateUnit(target.copy(hp = after))
                    ctx.emit(GameEvent.Healed(target.id, healed, after))
                }
                return null
            }
            AbilityKind.ROCKET_SALVO -> {
                val victims = ctx.state.units.values
                    .filter { it.alive && it.pos.distanceTo(targetHex) <= ability.aoe }
                    .map { it.id }
                    .sorted()
                for (id in victims) {
                    val u = ctx.unit(id) ?: continue
                    ctx.applyZoneDamage(
                        attackerId = casterId,
                        target = u,
                        power = ability.power,
                        sourceId = ability.id,
                        sourceName = ability.name,
                        piercing = ability.piercing,
                        arc = false,
                    )
                }
                val hexes = targetHex.range(ability.aoe).sortedWith(compareBy({ it.r }, { it.q }))
                for (hex in hexes) {
                    val feature = ctx.state.battlefield.tile(hex)?.feature ?: continue
                    if (!Combat.isDestructible(feature)) continue
                    val damage = Combat.structurePower(
                        state = ctx.state,
                        attacker = ctx.unit(casterId),
                        attackerPos = caster.pos,
                        power = ability.power,
                        antiStructure = ability.antiStructure,
                        targetHex = hex,
                        reduction = 0,
                    )
                    ctx.applyPowerToFeature(casterId, hex, damage, ability.id, ability.name)
                }
                return null
            }
            AbilityKind.SHIELD_PROJECTION -> {
                val target = ctx.state.unitAt(targetHex) ?: return null
                val cap = capacity(target, ability.shieldGain)
                addShield(ctx, target.id, ability.shieldGain, cap)
                return null
            }
            AbilityKind.CHARGE -> {
                val target = ctx.state.unitAt(targetHex) ?: return null
                val destination = chargeDestination(ctx.state, caster, target.pos, ability) ?: return null
                if (destination != caster.pos) {
                    val path = Movement.pathTo(ctx.state, caster, destination, Int.MAX_VALUE) ?: listOf(caster.pos, destination)
                    val from = caster.pos
                    ctx.updateUnit(caster.copy(pos = destination))
                    ctx.emit(GameEvent.UnitMoved(caster.id, from, destination, path))
                }
                if (!applyPlasmaOnTile(ctx, caster.id)) return null
                if (ctx.unit(casterId) == null) return null
                return PendingAttack(
                    attackerId = casterId,
                    sourceId = ability.id,
                    targetHex = targetHex,
                    targetUnitId = target.id,
                    power = ability.power,
                    kind = ability.damageKind,
                    piercing = ability.piercing,
                    arc = ability.arc,
                    antiStructure = ability.antiStructure,
                    status = ability.appliesStatus,
                    statusDuration = ability.statusDuration,
                    statusToAllies = false,
                    push = ability.push,
                )
            }
            AbilityKind.ACID_SPIT -> {
                val target = ctx.state.unitAt(targetHex) ?: return null
                return PendingAttack(
                    attackerId = casterId,
                    sourceId = ability.id,
                    targetHex = targetHex,
                    targetUnitId = target.id,
                    power = ability.power,
                    kind = ability.damageKind,
                    piercing = ability.piercing,
                    arc = true,
                    antiStructure = ability.antiStructure,
                    status = ability.appliesStatus,
                    statusDuration = ability.statusDuration,
                    statusToAllies = false,
                )
            }
            AbilityKind.SPAWN_SWARM -> {
                val archetypeId = ability.spawnUnit ?: return null
                ctx.spawnUnit(caster.side, archetypeId, targetHex)
                return null
            }
            AbilityKind.SHOCKWAVE -> {
                val victims = ctx.state.units.values
                    .filter { it.alive && it.side != caster.side && it.pos.distanceTo(targetHex) <= ability.aoe }
                    .map { it.id }
                    .sorted()
                for (id in victims) {
                    val u = ctx.unit(id) ?: continue
                    ctx.applyZoneDamage(
                        attackerId = casterId,
                        target = u,
                        power = ability.power,
                        sourceId = ability.id,
                        sourceName = ability.name,
                        piercing = ability.piercing,
                        arc = false,
                    )
                }
                if (ability.push > 0) {
                    for (id in victims) {
                        if (ctx.unit(id) != null) ctx.pushUnit(id, caster.pos, ability.push)
                    }
                }
                return null
            }
            AbilityKind.JAM_PULSE -> {
                val status = ability.appliesStatus ?: return null
                val victims = ctx.state.units.values
                    .filter { it.alive && it.side != caster.side && it.pos.distanceTo(targetHex) <= ability.aoe }
                    .map { it.id }
                    .sorted()
                for (id in victims) {
                    ctx.applyStatus(id, status, ability.statusDuration)
                }
                return null
            }
            AbilityKind.PHASE_JUMP -> {
                ctx.teleportUnit(casterId, targetHex)
                return null
            }
            AbilityKind.ENERGY_BARRIER -> {
                ctx.spawnBarrier(targetHex, ability)
                return null
            }
            AbilityKind.SHIELD_SURGE -> {
                val unit = ctx.unit(casterId) ?: return null
                val cap = unit.maxShield + ability.shieldGain
                addShield(ctx, casterId, ability.shieldGain, cap)
                return null
            }
            AbilityKind.PIERCING_SHOT -> {
                val target = ctx.state.unitAt(targetHex) ?: return null
                return PendingAttack(
                    attackerId = casterId,
                    sourceId = ability.id,
                    targetHex = targetHex,
                    targetUnitId = target.id,
                    power = ability.power,
                    kind = ability.damageKind,
                    piercing = true,
                    arc = ability.arc,
                    antiStructure = ability.antiStructure,
                    status = ability.appliesStatus,
                    statusDuration = ability.statusDuration,
                    statusToAllies = false,
                )
            }
        }
    }

    /** Applique le statut d'une aptitude de zone aux unités de la zone selon son filtre. */
    private fun applyStatusToZone(ctx: RuleContext, caster: UnitState, ability: AbilityDef, center: Hex) {
        val status = ability.appliesStatus ?: return
        if (ability.statusDuration <= 0) return
        val ids = ctx.state.units.values
            .filter { it.alive && it.pos.distanceTo(center) <= ability.aoe }
            .filter { statusFilterAccepts(ability.statusTargets, caster, it) }
            .map { it.id }
            .sorted()
        for (id in ids) {
            ctx.applyStatus(id, status, ability.statusDuration)
        }
    }
}
