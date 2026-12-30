package io.github.superjojo79.initiative.engine.ai

import io.github.superjojo79.initiative.engine.catalog.AbilityDef
import io.github.superjojo79.initiative.engine.catalog.AbilityKind
import io.github.superjojo79.initiative.engine.catalog.Catalog
import io.github.superjojo79.initiative.engine.model.Action
import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.engine.model.Bridge
import io.github.superjojo79.initiative.engine.model.Console
import io.github.superjojo79.initiative.engine.model.ConsoleEffect
import io.github.superjojo79.initiative.engine.model.Explosive
import io.github.superjojo79.initiative.engine.model.FeatureType
import io.github.superjojo79.initiative.engine.model.Generator
import io.github.superjojo79.initiative.engine.model.Hex
import io.github.superjojo79.initiative.engine.model.ObjectiveDef
import io.github.superjojo79.initiative.engine.model.PendingAttack
import io.github.superjojo79.initiative.engine.model.PendingDecision
import io.github.superjojo79.initiative.engine.model.ReactionOption
import io.github.superjojo79.initiative.engine.model.ReactionType
import io.github.superjojo79.initiative.engine.model.RuleConstants
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.model.StatusType
import io.github.superjojo79.initiative.engine.model.TerrainType
import io.github.superjojo79.initiative.engine.model.Tile
import io.github.superjojo79.initiative.engine.model.Turret
import io.github.superjojo79.initiative.engine.model.UnitState
import io.github.superjojo79.initiative.engine.model.UnitTrait
import io.github.superjojo79.initiative.engine.model.WeaponTrait
import io.github.superjojo79.initiative.engine.rules.Rules

/** Cible de zone à atteindre (objectif ReachZone). */
internal data class ReachZoneTarget(val hex: Hex, val unitTag: String?)

/** Synthèse des objectifs de mission du point de vue d'un camp. */
internal data class ObjectiveFocus(
    val reachZones: List<ReachZoneTarget> = emptyList(),
    val hackHexes: List<Hex> = emptyList(),
    val destroyHexes: List<Hex> = emptyList(),
    val protectHexes: List<Hex> = emptyList(),
    val killArchetypes: Set<String> = emptySet(),
    val surviveRounds: Int? = null,
)

/** Vue en lecture seule d'un état de bataille pour un camp donné. */
internal class Board(val state: BattleState, val catalog: Catalog, val me: Side) {
    val units: List<UnitState> = AiSupport.orderedUnits(state)
    val allies: List<UnitState> = units.filter { it.side == me }
    val enemies: List<UnitState> = units.filter { it.side == me.opponent() }
    val focus: ObjectiveFocus = buildFocus(state, me)

    fun unitAt(hex: Hex): UnitState? = units.firstOrNull { it.alive && it.pos == hex }

    private companion object {
        fun buildFocus(state: BattleState, me: Side): ObjectiveFocus {
            val reach = mutableListOf<ReachZoneTarget>()
            val hack = mutableListOf<Hex>()
            val destroy = mutableListOf<Hex>()
            val protect = mutableListOf<Hex>()
            val killArchetypes = sortedSetOf<String>()
            var survive: Int? = null
            for (objective in state.objectives) {
                when (objective) {
                    is ObjectiveDef.EliminateAll -> Unit
                    is ObjectiveDef.Survive -> if (me == Side.PLAYER) survive = objective.rounds
                    is ObjectiveDef.ReachZone -> if (me == Side.PLAYER) {
                        for (hex in objective.hexes) {
                            if (state.battlefield.contains(hex)) {
                                reach.add(ReachZoneTarget(hex, objective.unitTag))
                            }
                        }
                    }
                    is ObjectiveDef.DestroyFeature -> if (me == Side.PLAYER) {
                        state.hexOfFeatureTag(objective.featureTag)?.let { destroy.add(it) }
                    }
                    is ObjectiveDef.HackConsole -> if (me == Side.PLAYER) {
                        state.hexOfFeatureTag(objective.featureTag)?.let { hack.add(it) }
                    }
                    is ObjectiveDef.ProtectFeature -> {
                        val hex = state.hexOfFeatureTag(objective.featureTag)
                        if (hex != null) {
                            if (me == Side.PLAYER) protect.add(hex) else destroy.add(hex)
                        }
                    }
                    is ObjectiveDef.KillArchetype -> if (me == Side.PLAYER) killArchetypes.add(objective.archetypeId)
                }
            }
            return ObjectiveFocus(
                reachZones = reach.distinctBy { it.hex to it.unitTag },
                hackHexes = hack.distinct(),
                destroyHexes = destroy.distinct(),
                protectHexes = protect.distinct(),
                killArchetypes = killArchetypes,
                surviveRounds = survive,
            )
        }
    }
}

/**
 * Cerveau tactique commun aux IA Vétéran et Élite : évaluation gloutonne notée d'actions légales
 * (fournies par les listes de `Rules`), choix des réactions par valeur et repli sûr.
 *
 * @param elite active les capacités propres à l'Élite : danger à portée de déplacement ennemie,
 *   priorisation des cibles et économie de la réserve de réactions.
 */
internal class TacticalBrain(private val elite: Boolean) : Ai {

    private data class ScoredAction(val action: Action, val score: Double, val tie: String)

    private val damageWeight: Double get() = if (elite) 4.6 else 4.0
    private val killBonusBase: Double get() = if (elite) 28.0 else 30.0
    private val killThreatFactor: Double get() = if (elite) 3.0 else 1.5
    private val focusWoundedBonus: Double get() = if (elite) 8.0 else 5.0
    private val approachWeight: Double get() = if (elite) 2.2 else 1.7
    private val futureAttackWeight: Double get() = if (elite) 0.85 else 0.65
    private val coverWeight: Double get() = if (elite) 2.0 else 1.3
    private val elevationWeight: Double get() = if (elite) 1.6 else 1.0
    private val dangerWeight: Double get() = if (elite) 0.9 else 0.55
    private val plasmaPenalty: Double get() = if (elite) 7.5 else 5.0
    private val objectiveWeight: Double get() = if (elite) 1.5 else 1.0
    private val reactionCostFactor: Double get() = if (elite) 3.4 else 2.8

    // ---------------------------------------------------------------------------------------------
    // chooseAction
    // ---------------------------------------------------------------------------------------------

    override fun chooseAction(state: BattleState, catalog: Catalog): Action {
        val side = state.activeSide
        val activeId = state.activeUnitId
        if (activeId != null) {
            val active = state.units[activeId]
            if (active == null || !active.alive) return fallbackAction(state)
            val board = Board(state, catalog, side)
            return bestActionForUnit(board, active).action
        }
        val activatable = Rules.activatableUnits(state, side).distinct().sorted()
        if (activatable.isEmpty()) return fallbackAction(state)
        val board = Board(state, catalog, side)
        var best: ScoredAction? = null
        for (id in activatable) {
            val unit = state.units[id] ?: continue
            if (!unit.alive || unit.side != side) continue
            val candidate = bestActionForUnit(board, unit)
            if (best == null || isBetter(candidate, best)) best = candidate
        }
        return best?.action ?: Action.EndActivation(activatable.first())
    }

    /** Repli sûr : termine l'activation en cours, ou celle d'une unité activable. */
    private fun fallbackAction(state: BattleState): Action {
        val active = state.activeUnitId
        if (active != null) return Action.EndActivation(active)
        val side = state.activeSide
        val activatable = Rules.activatableUnits(state, side).minOrNull()
        if (activatable != null) return Action.EndActivation(activatable)
        val anyAlly = state.units.values.filter { it.alive && it.side == side }.map { it.id }.minOrNull()
        return Action.EndActivation(anyAlly ?: 0)
    }

    private fun isBetter(candidate: ScoredAction, current: ScoredAction): Boolean {
        if (candidate.score > current.score + EPSILON) return true
        if (candidate.score < current.score - EPSILON) return false
        return candidate.tie < current.tie
    }

    private fun tieKey(action: Action): String = when (action) {
        is Action.EndActivation -> "0:${action.unitId}"
        is Action.Interact -> "1:${action.unitId}:${action.targetHex.r}:${action.targetHex.q}"
        is Action.UseAbility -> "2:${action.unitId}:${action.abilityId}:${action.targetHex.r}:${action.targetHex.q}"
        is Action.Attack -> "3:${action.unitId}:${action.targetHex.r}:${action.targetHex.q}"
        is Action.Move -> "4:${action.unitId}:${action.destination.r}:${action.destination.q}"
        is Action.React -> "5:${action.unitId}:${action.type.ordinal}"
        Action.DeclineReaction -> "6"
    }

    // ---------------------------------------------------------------------------------------------
    // Évaluation des actions d'une unité
    // ---------------------------------------------------------------------------------------------

    private fun bestActionForUnit(board: Board, unit: UnitState): ScoredAction {
        val end = Action.EndActivation(unit.id)
        var best = ScoredAction(end, 0.0, tieKey(end))
        if (unit.status(StatusType.STUNNED) > 0) return best
        val state = board.state
        val pa = Rules.paAvailable(state, unit.id)
        if (pa <= 0) return best

        fun consider(action: Action, score: Double) {
            if (score.isNaN() || score.isInfinite()) return
            val candidate = ScoredAction(action, score, tieKey(action))
            if (isBetter(candidate, best)) best = candidate
        }

        if (pa >= 1) {
            val targets = Rules.attackTargets(state, unit.id).distinct().sortedWith(AiSupport.HEX_ORDER)
            for (hex in targets) {
                val score = scoreAttack(board, unit, hex) ?: continue
                consider(Action.Attack(unit.id, hex), score)
            }
        }

        for (abilityId in unit.abilityIds.sorted()) {
            val def = board.catalog.abilities[abilityId] ?: continue
            if (def.costPa > pa) continue
            if ((unit.cooldowns[abilityId] ?: 0) > 0) continue
            val targets = Rules.abilityTargets(state, unit.id, abilityId, board.catalog)
                .distinct().sortedWith(AiSupport.HEX_ORDER)
            for (hex in targets) {
                val score = scoreAbility(board, unit, def, hex)
                consider(Action.UseAbility(unit.id, abilityId, hex), score)
            }
        }

        if (pa >= 1) {
            val targets = Rules.interactTargets(state, unit.id).distinct().sortedWith(AiSupport.HEX_ORDER)
            for (hex in targets) {
                consider(Action.Interact(unit.id, hex), scoreInteract(board, hex))
            }
        }

        if (pa >= 1) {
            val reachable = Rules.movementRange(state, unit.id)
            val destinations = reachable.keys.filter { it != unit.pos }.sortedWith(AiSupport.HEX_ORDER)
            val staging = stagingTarget(board, unit)
            val stagingDistance = staging?.let { unit.pos.distanceTo(it) } ?: 0
            for (dest in destinations) {
                var score = scoreMove(board, unit, dest)
                if (staging != null) {
                    val after = dest.distanceTo(staging)
                    if (after < stagingDistance) {
                        // Tir inefficace (régénération supérieure aux dégâts) depuis un point bas :
                        // rejoindre une position de tir dominante plutôt que s'acharner sans effet.
                        score += 15.0 + (stagingDistance - after) * 4.0
                    }
                }
                consider(Action.Move(unit.id, dest), score)
            }
            if (best.action == end) {
                // Aucune action rentable : progresser mesurablement vers l'objectif ou l'ennemi le plus
                // proche plutôt que passer, sans traverser volontairement un plasma létal.
                val currentDistance = progressDistance(board, unit, unit.pos)
                var fallback: ScoredAction? = null
                for (dest in destinations) {
                    val distance = progressDistance(board, unit, dest)
                    if (distance >= currentDistance) continue
                    var score = (currentDistance - distance) * 10.0
                    if (AiSupport.terrain(state, dest) == TerrainType.PLASMA && !unit.hasTrait(UnitTrait.CLIMBER)) {
                        score -= if (unit.hp <= RuleConstants.PLASMA_DAMAGE) 1000.0 else 2.0
                    }
                    score += positionValue(board, unit, dest).coerceIn(-20.0, 20.0) * 0.05
                    val action = Action.Move(unit.id, dest)
                    val candidate = ScoredAction(action, score, tieKey(action))
                    if (fallback == null || isBetter(candidate, fallback)) fallback = candidate
                }
                if (fallback != null && isBetter(fallback, best)) best = fallback
            }
        }

        return best
    }

    // ---------------------------------------------------------------------------------------------
    // Attaques de base
    // ---------------------------------------------------------------------------------------------

    private fun scoreAttack(board: Board, unit: UnitState, targetHex: Hex): Double? {
        val state = board.state
        val preview = Rules.previewAttack(state, unit.id, targetHex, board.catalog) ?: return null
        val target = preview.targetUnitId?.let { state.units[it] }?.takeIf { it.alive }
            ?: return scoreStructureAttack(board, targetHex, preview.totalDamage, preview.lethal)
        val weapon = unit.weapon
        // Dégâts bruts (avant réduction de réaction adverse) : l'aperçu officiel déduit l'esquive
        // optimale, ce qui sous-évaluerait une attaque utile ou létale si la cible ne réagit pas.
        val damage = AiSupport.estimatedDamageAt(
            state,
            unit.pos,
            unit.statuses,
            target,
            target.pos,
            weapon.power,
            WeaponTrait.PIERCING in weapon.traits,
            WeaponTrait.ARC in weapon.traits,
        )
        val lethal = damage >= target.hp + target.shield
        return damageValue(board, target, damage, lethal)
    }

    private fun scoreStructureAttack(board: Board, targetHex: Hex, damage: Int, lethal: Boolean): Double {
        if (damage <= 0) return 0.0
        val feature = board.state.featureAt(targetHex)
        var score = 0.0
        if (targetHex in board.focus.destroyHexes) {
            score += damage * 5.0 + if (lethal) 18.0 else 0.0
        }
        when (feature) {
            is Explosive -> score += if (lethal) explosionValue(board, targetHex) else damage * 0.8
            is Turret -> if (feature.side != board.me) {
                score += damage * 2.2 + if (lethal) 7.0 else 0.0
            }
            is Generator -> if (feature.side != board.me && feature.active) {
                score += damage * 1.8 + if (lethal) 7.0 else 0.0
            }
            else -> score += damage * 0.8
        }
        return score
    }

    private fun explosionValue(board: Board, hex: Hex): Double {
        val state = board.state
        var value = 0.0
        for (u in board.units) {
            if (u.pos == hex) continue
            if (u.pos.distanceTo(hex) > RuleConstants.EXPLOSIVE_RADIUS) continue
            val cover = AiSupport.coverFor(state, u.pos, hex, u.side)
            val marked = if (u.status(StatusType.MARKED) > 0) 2 else 0
            val damage = (RuleConstants.EXPLOSIVE_DAMAGE + marked - 2 * cover - u.armor).coerceAtLeast(0)
            if (damage <= 0) continue
            if (u.side == board.me) {
                var penalty = damage * damageWeight * 1.4
                if (damage >= u.hp + u.shield) {
                    penalty += killBonusBase + threatValue(u, board.catalog) * killThreatFactor
                }
                value -= penalty
            } else {
                value += damageValue(board, u, damage, damage >= u.hp + u.shield)
            }
        }
        return value
    }

    // ---------------------------------------------------------------------------------------------
    // Aptitudes
    // ---------------------------------------------------------------------------------------------

    private fun scoreAbility(board: Board, unit: UnitState, def: AbilityDef, targetHex: Hex): Double =
        when (def.kind) {
            AbilityKind.AREA_SUPPRESSION -> scoreAreaDamage(board, unit, def, targetHex)
            AbilityKind.MARK -> scoreMark(board, def, targetHex)
            AbilityKind.DEPLOY_TURRET -> scoreDeployTurret(board, def, targetHex)
            AbilityKind.NANITE_REPAIR -> scoreHeal(board, unit, def, targetHex)
            AbilityKind.ROCKET_SALVO -> scoreAreaAll(board, unit, def, targetHex)
            AbilityKind.SHIELD_PROJECTION -> scoreShieldAlly(board, unit, def, targetHex)
            AbilityKind.CHARGE -> scoreCharge(board, unit, def, targetHex)
            AbilityKind.ACID_SPIT -> scoreSingleAttackAbility(board, unit, def, targetHex, ignoreCover = true)
            AbilityKind.SPAWN_SWARM -> scoreSpawn(board, def, targetHex)
            AbilityKind.SHOCKWAVE -> scoreShockwave(board, unit, def, targetHex)
            AbilityKind.JAM_PULSE -> scoreJamPulse(board, def, targetHex)
            AbilityKind.PHASE_JUMP -> scorePhaseJump(board, unit, targetHex)
            AbilityKind.ENERGY_BARRIER -> scoreBarrier(board, def, targetHex)
            AbilityKind.SHIELD_SURGE -> scoreShieldSurge(board, unit, def)
            AbilityKind.PIERCING_SHOT -> scoreSingleAttackAbility(board, unit, def, targetHex, ignoreCover = def.arc)
        }

    private fun scoreAreaDamage(board: Board, unit: UnitState, def: AbilityDef, targetHex: Hex): Double {
        val state = board.state
        var total = 0.0
        for (enemy in board.enemies) {
            if (enemy.pos.distanceTo(targetHex) > def.aoe) continue
            val damage = AiSupport.estimatedDamageAt(state, unit.pos, unit.statuses, enemy, enemy.pos, def.power, def.piercing, def.arc)
            total += damageValue(board, enemy, damage, damage >= enemy.hp + enemy.shield)
            total += statusValue(board, enemy, def.appliesStatus, def.statusDuration)
        }
        return total
    }

    private fun scoreMark(board: Board, def: AbilityDef, targetHex: Hex): Double {
        val target = board.unitAt(targetHex) ?: return 0.0
        if (target.side != board.me.opponent()) return 0.0
        val duration = def.statusDuration.coerceAtLeast(2)
        val threat = threatValue(target, board.catalog)
        var value = 5.0 + threat * 0.55 + duration * 1.2
        if (elite) {
            value += targetPriority(target, board.catalog) * 0.8
            val shooters = board.allies.count { ally ->
                ally.id != target.id && target.pos.distanceTo(ally.pos) <= ally.weapon.maxRange &&
                    (WeaponTrait.ARC in ally.weapon.traits || AiSupport.hasLineOfSight(board.state, ally.pos, target.pos))
            }
            value += shooters.coerceAtMost(3) * 1.5
        }
        if (target.status(StatusType.MARKED) >= duration) value *= 0.15
        val status = def.appliesStatus
        if (status != null && status != StatusType.MARKED) {
            value += statusValue(board, target, status, def.statusDuration)
        }
        return value.coerceAtLeast(0.0)
    }

    private fun scoreDeployTurret(board: Board, def: AbilityDef, targetHex: Hex): Double {
        if (board.enemies.isEmpty()) return 0.0
        val state = board.state
        val range = def.featureRange.coerceAtLeast(1)
        var value = if (elite) 12.0 else 9.0
        val inRange = board.enemies.count {
            it.pos.distanceTo(targetHex) <= range && AiSupport.hasLineOfSight(state, targetHex, it.pos)
        }
        value += inRange.coerceAtMost(3) * (if (elite) 3.5 else 2.5)
        val nearest = board.enemies.minOf { it.pos.distanceTo(targetHex) }
        if (nearest > range + 3) value -= 4.0
        if (def.featureHp > 0 && board.enemies.any { it.pos.distanceTo(targetHex) <= 2 }) value -= 1.5
        return value.coerceAtLeast(0.0)
    }

    private fun scoreHeal(board: Board, unit: UnitState, def: AbilityDef, targetHex: Hex): Double {
        val ally = board.unitAt(targetHex) ?: return 0.0
        if (ally.side != board.me) return 0.0
        val missing = ally.maxHp - ally.hp
        if (missing <= 0) return 0.0
        val heal = def.heal.coerceAtLeast(1)
        val healed = heal.coerceAtMost(missing)
        var value = healed * (if (elite) 3.4 else 3.2)
        val ratio = ally.hp.toDouble() / ally.maxHp.coerceAtLeast(1)
        if (ratio <= 0.5) value += if (elite) 5.0 else 3.0
        if (ally.status(StatusType.BURNING) > 0) value += 1.5
        if (ally.id == unit.id) value *= 0.9
        return value
    }

    private fun scoreAreaAll(board: Board, unit: UnitState, def: AbilityDef, targetHex: Hex): Double {
        val state = board.state
        var total = 0.0
        for (u in board.units) {
            if (u.pos.distanceTo(targetHex) > def.aoe) continue
            val damage = AiSupport.estimatedDamageAt(state, unit.pos, unit.statuses, u, u.pos, def.power, def.piercing, def.arc)
            if (u.side == board.me) {
                if (damage > 0) {
                    var penalty = damage * damageWeight * 1.5
                    if (damage >= u.hp + u.shield) {
                        penalty += killBonusBase + threatValue(u, board.catalog) * killThreatFactor
                    }
                    total -= penalty
                }
            } else {
                total += damageValue(board, u, damage, damage >= u.hp + u.shield)
            }
        }
        val structureDamage = def.power + if (def.antiStructure) 2 else 0
        if (structureDamage > 0) {
            val sortedTiles = state.battlefield.tiles.entries
                .sortedWith(compareBy<Map.Entry<Hex, Tile>> { it.key.r }.thenBy { it.key.q })
            for ((hex, tile) in sortedTiles) {
                if (hex.distanceTo(targetHex) > def.aoe) continue
                val feature = tile.feature ?: continue
                when (feature) {
                    is Explosive -> {
                        total += if (structureDamage >= feature.hp) {
                            explosionValue(board, hex)
                        } else {
                            structureDamage * 0.6
                        }
                    }
                    is Turret -> if (feature.side != board.me) total += structureDamage * 1.2
                    is Generator -> if (feature.side != board.me && feature.active) total += structureDamage * 1.2
                    else -> if (feature.type == FeatureType.BARRIER) total += structureDamage * 0.4
                }
            }
        }
        return total.coerceAtLeast(0.0)
    }

    private fun scoreShieldAlly(board: Board, unit: UnitState, def: AbilityDef, targetHex: Hex): Double {
        val ally = board.unitAt(targetHex) ?: return 0.0
        if (ally.side != board.me) return 0.0
        val gain = def.shieldGain.coerceAtLeast(1)
        val cap = if (ally.maxShield > 0) ally.maxShield + gain else gain
        val effective = (cap - ally.shield).coerceIn(0, gain)
        if (effective <= 0) return 0.0
        var value = effective * (if (elite) 2.6 else 2.2)
        if (ally.hp <= ally.maxHp / 2) value += 2.0
        val threatened = board.enemies.any { enemy ->
            enemy.pos.distanceTo(ally.pos) <= enemy.weapon.maxRange + (if (elite) enemy.move else 0)
        }
        value += if (threatened) 3.0 else -1.5
        if (ally.id == unit.id) value *= 0.92
        return value.coerceAtLeast(0.0)
    }

    private fun scoreCharge(board: Board, unit: UnitState, def: AbilityDef, targetHex: Hex): Double {
        val target = board.unitAt(targetHex) ?: return 0.0
        if (target.side != board.me.opponent()) return 0.0
        val damage = AiSupport.estimatedDamageAt(
            board.state, unit.pos, unit.statuses, target, target.pos, def.power, def.piercing, false,
        )
        val lethal = damage >= target.hp + target.shield
        var value = damageValue(board, target, damage, lethal)
        value += statusValue(board, target, def.appliesStatus, def.statusDuration)
        value += if (elite) 2.5 else 1.5
        return value
    }

    private fun scoreSingleAttackAbility(
        board: Board,
        unit: UnitState,
        def: AbilityDef,
        targetHex: Hex,
        ignoreCover: Boolean,
    ): Double {
        val target = board.unitAt(targetHex) ?: return 0.0
        if (target.side != board.me.opponent()) return 0.0
        val arc = ignoreCover || def.arc
        val damage = AiSupport.estimatedDamageAt(
            board.state, unit.pos, unit.statuses, target, target.pos, def.power, def.piercing, arc,
        )
        val lethal = damage >= target.hp + target.shield
        var value = damageValue(board, target, damage, lethal)
        value += statusValue(board, target, def.appliesStatus, def.statusDuration)
        return value
    }

    private fun scoreSpawn(board: Board, def: AbilityDef, targetHex: Hex): Double {
        val spawnId = def.spawnUnit ?: return 0.0
        val state = board.state
        var value = if (elite) 13.0 else 10.0
        val nearestEnemy = board.enemies.minOfOrNull { it.pos.distanceTo(targetHex) }
        if (nearestEnemy != null) {
            if (nearestEnemy <= 5) value += 3.0
            if (nearestEnemy <= 1) value -= 2.0
        }
        if (AiSupport.terrain(state, targetHex) == TerrainType.PLASMA) value -= 3.0
        value += AiSupport.tileCover(state.battlefield.tile(targetHex)) * 0.5
        val archetype = board.catalog.archetypes[spawnId]
        if (archetype != null) value += archetype.weapon.power * 0.4
        return value.coerceAtLeast(0.0)
    }

    private fun scoreShockwave(board: Board, unit: UnitState, def: AbilityDef, targetHex: Hex): Double {
        val state = board.state
        var total = 0.0
        for (enemy in board.enemies) {
            if (enemy.pos.distanceTo(targetHex) > def.aoe) continue
            val damage = AiSupport.estimatedDamageAt(state, unit.pos, unit.statuses, enemy, enemy.pos, def.power, def.piercing, def.arc)
            total += damageValue(board, enemy, damage, damage >= enemy.hp + enemy.shield)
            total += statusValue(board, enemy, def.appliesStatus, def.statusDuration)
            if (def.push > 0) total += 1.2 * def.push
        }
        return total
    }

    private fun scoreJamPulse(board: Board, def: AbilityDef, targetHex: Hex): Double {
        val status = def.appliesStatus ?: return 0.0
        var total = 0.0
        for (enemy in board.enemies) {
            if (enemy.pos.distanceTo(targetHex) > def.aoe) continue
            total += statusValue(board, enemy, status, def.statusDuration)
        }
        return total
    }

    private fun scorePhaseJump(board: Board, unit: UnitState, targetHex: Hex): Double {
        if (targetHex == unit.pos) return 0.0
        val current = positionValue(board, unit, unit.pos)
        val destination = positionValue(board, unit, targetHex)
        return destination - current - 0.5
    }

    private fun scoreBarrier(board: Board, def: AbilityDef, targetHex: Hex): Double {
        val state = board.state
        var value = if (elite) 7.5 else 6.0
        if (targetHex in board.focus.protectHexes) value += 4.0
        if (board.allies.any { it.pos.distanceTo(targetHex) <= 1 }) value += 2.0
        if (board.enemies.any { it.pos.distanceTo(targetHex) <= 5 }) value += 1.0
        if (AiSupport.terrain(state, targetHex) == TerrainType.PLASMA) value -= 2.0
        if (def.featureHp <= 0) value -= 2.0
        return value.coerceAtLeast(0.0)
    }

    private fun scoreShieldSurge(board: Board, unit: UnitState, def: AbilityDef): Double {
        val gain = def.shieldGain.coerceAtLeast(1)
        val cap = if (unit.maxShield > 0) unit.maxShield + gain else gain
        val effective = (cap - unit.shield).coerceIn(0, gain)
        if (effective <= 0) return 0.0
        var value = effective * (if (elite) 2.4 else 2.0)
        val threatened = board.enemies.any { enemy ->
            enemy.pos.distanceTo(unit.pos) <= enemy.weapon.maxRange + (if (elite) enemy.move else 0)
        }
        value += if (threatened) 2.5 else -1.5
        return value.coerceAtLeast(0.0)
    }

    private fun statusValue(board: Board, target: UnitState, status: StatusType?, duration: Int): Double {
        if (status == null || duration <= 0) return 0.0
        val existing = target.status(status)
        if (existing >= duration && status != StatusType.BURNING) {
            return if (status == StatusType.MARKED) 1.5 else 0.5
        }
        val threat = threatValue(target, board.catalog)
        val d = duration.coerceAtLeast(1)
        return when (status) {
            StatusType.MARKED -> 5.0 + threat * 0.5 + (d - 1) * 1.0
            StatusType.SUPPRESSED -> 8.0 + threat * 0.4 + (d - 1) * 2.0
            StatusType.SLOWED -> 2.5 + (d - 1) * 1.0
            StatusType.STUNNED -> 13.0 + threat * 0.6 + (d - 1) * 4.0
            StatusType.BURNING -> 2.0 * d.coerceAtMost(2) * 1.8
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Interactions
    // ---------------------------------------------------------------------------------------------

    private fun scoreInteract(board: Board, targetHex: Hex): Double {
        val feature = board.state.featureAt(targetHex) ?: return 0.0
        val hackRelevant = targetHex in board.focus.hackHexes
        return when (feature) {
            is Console -> {
                if (feature.used && !feature.reusable) return 0.0
                var value = when (feature.effect) {
                    ConsoleEffect.TOGGLE_BRIDGE -> 3.0
                    ConsoleEffect.CAPTURE_TURRET -> if (elite) 16.0 else 12.0
                    ConsoleEffect.DISABLE_GENERATOR -> if (elite) 11.0 else 8.0
                }
                if (hackRelevant) value += if (elite) 22.0 else 15.0
                if (feature.effect == ConsoleEffect.TOGGLE_BRIDGE) value = toggleBridgeValue(board, value)
                value
            }
            is Turret -> if (feature.side != board.me) {
                (if (elite) 18.0 else 13.0) + (if (feature.active) 2.0 else 0.0)
            } else {
                0.0
            }
            else -> 0.0
        }
    }

    private fun toggleBridgeValue(board: Board, base: Double): Double {
        val bridges = board.state.battlefield.tiles.values.mapNotNull { it.feature }.filterIsInstance<Bridge>()
        if (bridges.isEmpty()) return 0.0
        if (bridges.none { !it.active }) return base * 0.3
        val contact = board.allies.any { ally -> board.enemies.any { it.pos.distanceTo(ally.pos) <= 4 } }
        return if (contact) base * 0.5 else base
    }

    // ---------------------------------------------------------------------------------------------
    // Déplacement et valeur de position
    // ---------------------------------------------------------------------------------------------

    private fun scoreMove(board: Board, unit: UnitState, dest: Hex): Double {
        val current = positionValue(board, unit, unit.pos)
        val target = positionValue(board, unit, dest)
        return target - current - 0.15
    }

    /**
     * Hexagone de tir dominant à rejoindre lorsque l'attaque actuelle ne produit aucun dégât durable :
     * cible la plus proche sous régénération de bouclier que l'unité ne peut épuiser depuis sa hauteur,
     * et cherche une case plus haute d'où ses attaques dépassent cette régénération.
     */
    private fun stagingTarget(board: Board, unit: UnitState): Hex? {
        val state = board.state
        val enemy = nearestEnemy(board, unit.pos) ?: return null
        if (enemy.shieldRegen <= 0) return null
        val enemyHeight = AiSupport.elevation(state, enemy.pos)
        if (AiSupport.elevation(state, unit.pos) >= enemyHeight) return null
        val maxPa = unit.maxPa.coerceAtLeast(1)
        val piercing = AiSupport.isPiercing(unit)
        val arc = AiSupport.isArc(unit)
        val currentRaw = AiSupport.estimatedDamageAt(
            state, unit.pos, unit.statuses, enemy, enemy.pos, unit.weapon.power, piercing, arc,
        )
        if (currentRaw * maxPa > enemy.shieldRegen) return null
        var best: Hex? = null
        var bestDistance = Int.MAX_VALUE
        for ((hex, tile) in state.battlefield.tiles) {
            if (tile.elevation < enemyHeight) continue
            if (tile.terrain == TerrainType.BLOCK || tile.terrain == TerrainType.CRYSTAL) continue
            if (board.unitAt(hex) != null) continue
            val distance = hex.distanceTo(enemy.pos)
            if (distance < unit.weapon.minRange || distance > unit.weapon.maxRange) continue
            if (!arc && !AiSupport.hasLineOfSight(state, hex, enemy.pos)) continue
            val raw = AiSupport.estimatedDamageAt(
                state, hex, unit.statuses, enemy, enemy.pos, unit.weapon.power, piercing, arc,
            )
            if (raw * maxPa <= enemy.shieldRegen) continue
            if (distance < bestDistance ||
                (distance == bestDistance && best != null && AiSupport.HEX_ORDER.compare(hex, best) < 0)
            ) {
                best = hex
                bestDistance = distance
            }
        }
        return best
    }

    private fun positionValue(board: Board, unit: UnitState, hex: Hex): Double {
        val state = board.state
        var value = 0.0
        if (AiSupport.terrain(state, hex) == TerrainType.PLASMA && !unit.hasTrait(UnitTrait.CLIMBER)) {
            value -= if (unit.hp <= RuleConstants.PLASMA_DAMAGE) plasmaPenalty * 3.0 else plasmaPenalty
        }
        value += objectivePositionValue(board, unit, hex)
        val nearest = nearestEnemy(board, hex) ?: return value
        val cover = AiSupport.coverFor(state, hex, nearest.pos, unit.side)
        value += cover * coverWeight
        val height = AiSupport.elevation(state, hex)
        if (height > AiSupport.elevation(state, nearest.pos)) {
            value += elevationWeight
        } else if (height > 0) {
            value += elevationWeight * 0.35
        }
        value -= hex.distanceTo(nearest.pos) * approachWeight
        // Toujours valoriser la possibilité d'attaquer depuis [hex], y compris après le dernier PA :
        // cela stabilise l'évaluation (même potentiel avant/après déplacement, pas de va-et-vient).
        value += futureAttackValue(board, unit, hex) * futureAttackWeight
        value -= dangerAt(board, unit, hex) * dangerWeight
        if (board.focus.surviveRounds != null && board.me == Side.PLAYER && unit.hp <= unit.maxHp / 2) {
            value -= dangerAt(board, unit, hex) * 0.4
        }
        return value
    }

    /** Distance à la cible la plus pertinente : objectif de mission applicable, sinon ennemi le plus proche. */
    private fun progressDistance(board: Board, unit: UnitState, hex: Hex): Int {
        val focus = board.focus
        val objectives = ArrayList<Hex>()
        if (board.me == Side.PLAYER) {
            for (zone in focus.reachZones) {
                if (zone.unitTag == null || zone.unitTag in unit.tags) objectives.add(zone.hex)
            }
            objectives.addAll(focus.hackHexes)
            objectives.addAll(focus.destroyHexes)
            objectives.addAll(focus.protectHexes)
        } else {
            objectives.addAll(focus.destroyHexes)
        }
        if (objectives.isNotEmpty()) return objectives.minOf { it.distanceTo(hex) }
        val enemy = nearestEnemy(board, hex) ?: return 0
        return enemy.pos.distanceTo(hex)
    }

    private fun nearestEnemy(board: Board, hex: Hex): UnitState? =
        board.enemies.minWithOrNull(compareBy<UnitState> { it.pos.distanceTo(hex) }.thenBy { it.id })

    private fun objectivePositionValue(board: Board, unit: UnitState, hex: Hex): Double {
        val focus = board.focus
        val ow = objectiveWeight
        var value = 0.0
        if (board.me == Side.PLAYER) {
            if (focus.reachZones.isNotEmpty()) {
                val zones = focus.reachZones.filter { it.unitTag == null || it.unitTag in unit.tags }
                if (zones.isNotEmpty()) {
                    val distance = zones.minOf { it.hex.distanceTo(hex) }
                    value -= distance * ow * 3.0
                    if (distance == 0) value += ow * 6.0
                }
            }
            if (focus.hackHexes.isNotEmpty()) {
                val distance = focus.hackHexes.minOf { it.distanceTo(hex) }
                value -= maxOf(0, distance - 1) * ow * 2.4
                if (distance <= 1) value += ow * 4.0
            }
            if (focus.destroyHexes.isNotEmpty()) {
                val distance = focus.destroyHexes.minOf { it.distanceTo(hex) }
                val range = unit.weapon.maxRange
                if (distance <= range) value += ow * 4.0 else value -= (distance - range) * ow * 2.0
            }
            if (focus.protectHexes.isNotEmpty()) {
                val distance = focus.protectHexes.minOf { it.distanceTo(hex) }
                value -= distance * ow * 1.0
                if (distance <= 2) value += ow * 1.5
            }
        } else if (focus.destroyHexes.isNotEmpty()) {
            val distance = focus.destroyHexes.minOf { it.distanceTo(hex) }
            val range = unit.weapon.maxRange
            if (distance <= range) value += ow * 3.0 else value -= (distance - range) * ow * 2.0
        }
        return value
    }

    private fun futureAttackValue(board: Board, unit: UnitState, fromHex: Hex): Double {
        val state = board.state
        val weapon = unit.weapon
        val arc = WeaponTrait.ARC in weapon.traits
        val piercing = WeaponTrait.PIERCING in weapon.traits
        var best = 0.0
        for (enemy in board.enemies) {
            val dist = fromHex.distanceTo(enemy.pos)
            if (dist < weapon.minRange || dist > weapon.maxRange) continue
            if (!arc && !AiSupport.hasLineOfSight(state, fromHex, enemy.pos)) continue
            val damage = AiSupport.estimatedDamageAt(state, fromHex, unit.statuses, enemy, enemy.pos, weapon.power, piercing, arc)
            if (damage <= 0) continue
            val value = damageValue(board, enemy, damage, damage >= enemy.hp + enemy.shield)
            if (value > best) best = value
        }
        return best
    }

    /** Danger estimé encouru par [unit] sur [hex] (dégâts potentiels des ennemis à portée). */
    private fun dangerAt(board: Board, unit: UnitState, hex: Hex): Double {
        val state = board.state
        var total = 0.0
        for (enemy in board.enemies) {
            if (enemy.status(StatusType.STUNNED) > 0) continue
            val weapon = enemy.weapon
            val dist = enemy.pos.distanceTo(hex)
            if (dist < weapon.minRange) continue
            val reach = if (elite) weapon.maxRange + enemy.move.coerceAtLeast(0) else weapon.maxRange
            if (dist > reach) continue
            val arc = WeaponTrait.ARC in weapon.traits
            val piercing = WeaponTrait.PIERCING in weapon.traits
            if (!arc && !AiSupport.hasLineOfSight(state, enemy.pos, hex)) continue
            val damage = AiSupport.estimatedDamageAt(state, enemy.pos, enemy.statuses, unit, hex, weapon.power, piercing, arc)
            if (dist <= weapon.maxRange) {
                total += damage.toDouble()
            } else {
                total += damage * 0.5
            }
        }
        val effectiveHp = unit.hp + unit.shield
        if (effectiveHp > 0 && total >= effectiveHp) {
            total += 5.0 + unit.hp * 0.4
        }
        return total
    }

    // ---------------------------------------------------------------------------------------------
    // Valeur des dégâts et des cibles
    // ---------------------------------------------------------------------------------------------

    private fun damageValue(board: Board, target: UnitState, damage: Int, canKill: Boolean): Double {
        if (damage <= 0) return 0.0
        val threshold = target.hp + target.shield
        val effective = damage.coerceAtMost(threshold)
        var value = effective * damageWeight
        if (canKill || damage >= threshold) {
            value += killBonusBase + threatValue(target, board.catalog) * killThreatFactor
            val maxEffective = (target.maxHp + target.maxShield).coerceAtLeast(1)
            value += (1.0 - threshold.toDouble() / maxEffective) * focusWoundedBonus
        } else {
            val wounded = 1.0 - target.hp.toDouble() / target.maxHp.coerceAtLeast(1)
            value += wounded * focusWoundedBonus * 0.6
        }
        if (elite) value += targetPriority(target, board.catalog) * 1.1
        if (target.archetypeId in board.focus.killArchetypes) value += 4.0
        return value
    }

    private fun targetPriority(target: UnitState, catalog: Catalog): Double {
        var priority = 0.0
        for (abilityId in target.abilityIds.sorted()) {
            val def = catalog.abilities[abilityId] ?: continue
            priority += when (def.kind) {
                AbilityKind.NANITE_REPAIR, AbilityKind.SHIELD_PROJECTION, AbilityKind.SHIELD_SURGE,
                AbilityKind.MARK, AbilityKind.SPAWN_SWARM, AbilityKind.JAM_PULSE, AbilityKind.DEPLOY_TURRET,
                -> 2.4
                AbilityKind.AREA_SUPPRESSION, AbilityKind.ROCKET_SALVO, AbilityKind.SHOCKWAVE,
                AbilityKind.ACID_SPIT, AbilityKind.PIERCING_SHOT, AbilityKind.CHARGE,
                -> 1.3
                AbilityKind.PHASE_JUMP, AbilityKind.ENERGY_BARRIER -> 0.4
            }
        }
        if (target.hasTrait(UnitTrait.EWAR)) priority += 1.8
        if (target.hasTrait(UnitTrait.AMBUSHER)) priority += 0.8
        if (target.hasTrait(UnitTrait.CLIMBER)) priority += 0.3
        priority += target.weapon.power * 0.35
        return priority
    }

    private fun threatValue(unit: UnitState, catalog: Catalog): Double =
        3.0 + unit.weapon.power * 1.2 + unit.maxHp * 0.18 + unit.maxShield * 0.15 + targetPriority(unit, catalog) * 0.8

    // ---------------------------------------------------------------------------------------------
    // chooseReaction
    // ---------------------------------------------------------------------------------------------

    override fun chooseReaction(state: BattleState, pending: PendingDecision, catalog: Catalog): ReactionOption? {
        if (pending.options.isEmpty()) return null
        val board = Board(state, catalog, pending.side)
        return when (pending) {
            is PendingDecision.AfterMove -> chooseAfterMove(board, pending)
            is PendingDecision.IncomingAttack -> chooseIncoming(board, pending)
        }
    }

    private fun chooseIncoming(board: Board, pending: PendingDecision.IncomingAttack): ReactionOption? {
        val state = board.state
        val attack = pending.attack
        val target = attack.targetUnitId?.let { state.units[it] } ?: return null
        if (!target.alive || target.side != pending.side) return null
        val raw = AiSupport.estimateIncoming(state, attack, target)
        if (raw.lethal && isMutualReactiveDeadlock(board, attack, target) &&
            target.id > attack.attackerId
        ) {
            // Duel verrouillé : les deux camps annulent toutes les attaques sans jamais progresser.
            // On tranche le tirage par un ordre déterministe (l'unité au plus grand identifiant cède).
            return null
        }
        val reserve = state.reactionPoints(pending.side)
        val remainingThreat = remainingThreatUnits(board)
        val options = pending.options.sortedWith(compareBy<ReactionOption> { it.unitId }.thenBy { it.type.ordinal })
        var best: ReactionOption? = null
        var bestScore = 0.0
        for (option in options) {
            if (option.cost > reserve) continue
            val score = scoreIncomingOption(board, pending, target, raw, option, reserve, remainingThreat)
            if (score <= 0.0) continue
            val current = best
            val better = current == null || score > bestScore + EPSILON ||
                (score >= bestScore - EPSILON && reactionTieKey(option) < reactionTieKey(current))
            if (better) {
                best = option
                bestScore = score
            }
        }
        return best
    }

    private fun scoreIncomingOption(
        board: Board,
        pending: PendingDecision.IncomingAttack,
        target: UnitState,
        raw: IncomingEstimate,
        option: ReactionOption,
        reserve: Int,
        remainingThreat: Int,
    ): Double {
        val state = board.state
        var value = 0.0
        if (option.type in CONSERVATIVE_REACTIONS && shouldConserveReaction(target, raw)) return 0.0
        when (option.type) {
            ReactionType.DODGE, ReactionType.JAMMING -> {
                val after = AiSupport.estimateIncoming(state, pending.attack, target, reduction = AiSupport.reductionOf(option))
                if (raw.lethal && after.lethal) return 0.0
                val preventedHp = raw.hpLoss - after.hpLoss
                val preventedTotal = raw.totalDamage - after.totalDamage
                val preventedShield = (preventedTotal - preventedHp).coerceAtLeast(0)
                value += preventedHp * 4.0 + preventedShield * 1.5
                if (raw.lethal && !after.lethal) {
                    value += 90.0 + threatValue(target, board.catalog) * 2.0
                }
            }
            ReactionType.EMERGENCY_SHIELD -> {
                val after = AiSupport.estimateIncoming(state, pending.attack, target, shieldGain = AiSupport.shieldGainOf(option))
                if (raw.lethal && after.lethal) return 0.0
                val preventedHp = raw.hpLoss - after.hpLoss
                val preventedTotal = raw.totalDamage - after.totalDamage
                val preventedShield = (preventedTotal - preventedHp).coerceAtLeast(0)
                value += preventedHp * 4.0 + preventedShield * 1.5
                if (raw.lethal && !after.lethal) {
                    value += 90.0 + threatValue(target, board.catalog) * 2.0
                }
            }
            ReactionType.RIPOSTE -> {
                if (raw.lethal) return 0.0
                val attacker = state.units[pending.attack.attackerId] ?: return 0.0
                if (!attacker.alive || attacker.side == pending.side) return 0.0
                val power = if (pending.ripostePower > 0) pending.ripostePower else option.power
                if (power <= 0) return 0.0
                val damage = AiSupport.estimatedDamageAt(
                    state,
                    attackerPos = target.pos,
                    attackerStatuses = target.statuses,
                    target = attacker,
                    targetPos = attacker.pos,
                    power = power,
                    piercing = AiSupport.isPiercing(target),
                    arc = AiSupport.isArc(target),
                )
                if (damage <= 0) return 0.0
                val lethal = damage >= attacker.hp + attacker.shield
                value += damageValue(board, attacker, damage, lethal) * 0.9
            }
            ReactionType.OVERWATCH, ReactionType.AMBUSH -> return 0.0
        }
        val penalty = reactionCostPenalty(option.cost, reserve, remainingThreat)
        return value - penalty
    }

    private fun chooseAfterMove(board: Board, pending: PendingDecision.AfterMove): ReactionOption? {
        val state = board.state
        val moved = state.units[pending.movedUnitId] ?: return null
        if (!moved.alive) return null
        val reserve = state.reactionPoints(pending.side)
        val remainingThreat = remainingThreatUnits(board)
        val options = pending.options.sortedWith(compareBy<ReactionOption> { it.unitId }.thenBy { it.type.ordinal })
        var best: ReactionOption? = null
        var bestScore = 0.0
        for (option in options) {
            if (option.cost > reserve) continue
            if (option.type != ReactionType.OVERWATCH && option.type != ReactionType.AMBUSH) continue
            val shooter = state.units[option.unitId] ?: continue
            if (!shooter.alive) continue
            val power = option.power
            if (power <= 0) continue
            val arc = option.type == ReactionType.AMBUSH || AiSupport.isArc(shooter)
            val piercing = AiSupport.isPiercing(shooter)
            val damage = AiSupport.estimatedDamageAt(
                state, shooter.pos, shooter.statuses, moved, moved.pos, power, piercing, arc,
            )
            if (damage <= 0) continue
            val threshold = moved.hp + moved.shield
            val effective = damage.coerceAtMost(threshold)
            val shieldPart = moved.shield.coerceAtMost(damage)
            val hpPart = (effective - shieldPart).coerceAtLeast(0)
            var value = hpPart * 4.0 + shieldPart * 1.5
            if (damage >= threshold) {
                value += killBonusBase + threatValue(moved, board.catalog) * killThreatFactor
            } else {
                val wounded = 1.0 - moved.hp.toDouble() / moved.maxHp.coerceAtLeast(1)
                value += wounded * focusWoundedBonus * 0.4
            }
            if (elite) value += targetPriority(moved, board.catalog) * 1.2
            val score = value - reactionCostPenalty(option.cost, reserve, remainingThreat)
            if (score <= 0.0) continue
            val current = best
            val better = current == null || score > bestScore + EPSILON ||
                (score >= bestScore - EPSILON && reactionTieKey(option) < reactionTieKey(current))
            if (better) {
                best = option
                bestScore = score
            }
        }
        return best
    }

    /** Nombre d'unités ennemies encore susceptibles d'agir dans la manche (pression sur la réserve). */
    private fun remainingThreatUnits(board: Board): Int = board.enemies.count { enemy ->
        enemy.alive && !enemy.activated && enemy.status(StatusType.STUNNED) == 0
    }

    /**
     * Vrai si la bataille se réduit à un duel où chaque camp peut esquiver toutes les attaques de
     * l'autre et où les dégâts résiduels ne dépassent pas la régénération de bouclier : aucune
     * progression n'est alors possible pour l'un ni pour l'autre (tirage structurel des règles).
     */
    private fun isMutualReactiveDeadlock(
        board: Board,
        attack: PendingAttack,
        target: UnitState,
    ): Boolean {
        val state = board.state
        val attacker = state.units[attack.attackerId] ?: return false
        if (!attacker.alive || attacker.side == target.side) return false
        val living = state.units.values.filter { it.alive }
        if (living.size != 2) return false
        if (living.count { it.side == Side.PLAYER } != 1) return false
        if (living.count { it.side == Side.ENEMY } != 1) return false
        if (target.shieldRegen <= 0 || attacker.shieldRegen <= 0) return false
        if (target.reactionMax < attacker.maxPa || attacker.reactionMax < target.maxPa) return false
        fun cannotProgress(from: UnitState, to: UnitState): Boolean {
            val rawDamage = AiSupport.estimatedDamageAt(
                state = state,
                attackerPos = from.pos,
                attackerStatuses = from.statuses,
                target = to,
                targetPos = to.pos,
                power = from.weapon.power,
                piercing = AiSupport.isPiercing(from),
                arc = AiSupport.isArc(from),
            )
            val afterDodge = (rawDamage - RuleConstants.DODGE_REDUCTION).coerceAtLeast(0)
            return afterDodge * from.maxPa <= to.shieldRegen
        }
        return cannotProgress(attacker, target) && cannotProgress(target, attacker)
    }

    /**
     * Évite de dépenser une réaction défensive pour un tir non létal dont les dégâts resteront dans
     * le bouclier courant + sa régénération de fin de manche (situations de duel interminable où
     * esquive et régénération s'annulent mutuellement).
     */
    private fun shouldConserveReaction(target: UnitState, raw: IncomingEstimate): Boolean {
        if (raw.lethal) return false
        if (target.shield <= 0 || target.shieldRegen <= 0) return false
        if (raw.hpLoss > 1) return false
        return raw.totalDamage <= target.shield + target.shieldRegen
    }

    private fun reactionCostPenalty(cost: Int, reserve: Int, remainingThreat: Int): Double {
        var penalty = cost * reactionCostFactor
        val after = reserve - cost
        if (elite) {
            if (remainingThreat > 0) {
                if (after == 0) penalty *= 1.55 else if (after == 1) penalty *= 1.15
            } else {
                // Dernière activation adverse de la manche : la réserve va être rechargée.
                penalty *= 0.55
            }
        } else if (remainingThreat == 0) {
            penalty *= 0.75
        }
        return penalty
    }

    private fun reactionTieKey(option: ReactionOption): String =
        "${option.type.ordinal}:${option.unitId}:${option.cost}"

    private companion object {
        const val EPSILON = 1e-9
        val CONSERVATIVE_REACTIONS = setOf(
            ReactionType.DODGE,
            ReactionType.JAMMING,
            ReactionType.EMERGENCY_SHIELD,
        )
    }
}
