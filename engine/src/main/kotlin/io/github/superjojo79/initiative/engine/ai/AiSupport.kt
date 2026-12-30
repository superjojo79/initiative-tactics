package io.github.superjojo79.initiative.engine.ai

import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.engine.model.FeatureType
import io.github.superjojo79.initiative.engine.model.Generator
import io.github.superjojo79.initiative.engine.model.Hex
import io.github.superjojo79.initiative.engine.model.PendingAttack
import io.github.superjojo79.initiative.engine.model.ReactionOption
import io.github.superjojo79.initiative.engine.model.ReactionType
import io.github.superjojo79.initiative.engine.model.RuleConstants
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.model.StatusType
import io.github.superjojo79.initiative.engine.model.TerrainType
import io.github.superjojo79.initiative.engine.model.Tile
import io.github.superjojo79.initiative.engine.model.UnitState
import io.github.superjojo79.initiative.engine.model.WeaponTrait

/** Estimation de l'attaque entrante sur une unité (avant application des réactions). */
internal data class IncomingEstimate(
    /** Dégâts totaux effectifs (bouclier + PV) après réduction et armure. */
    val totalDamage: Int,
    /** PV réellement perdus. */
    val hpLoss: Int,
    /** Vrai si l'unité meurt de cette attaque. */
    val lethal: Boolean,
)

/**
 * Fonctions utilitaires pures (lecture seule) partagées par les IA : géométrie hexagonale, couvert,
 * ligne de vue et estimations de dégâts. Aucune ne modifie l'état ni n'appelle `Rules.apply`.
 */
internal object AiSupport {

    /** Ordre déterministe des hexagones (ligne puis colonne). */
    val HEX_ORDER: Comparator<Hex> = compareBy<Hex> { it.r }.thenBy { it.q }

    /** Unités vivantes triées par identifiant (itération déterministe). */
    fun orderedUnits(state: BattleState): List<UnitState> =
        state.units.values.filter { it.alive }.sortedBy { it.id }

    fun unitsOf(state: BattleState, side: Side): List<UnitState> =
        state.units.values.filter { it.alive && it.side == side }.sortedBy { it.id }

    fun unitAt(units: List<UnitState>, hex: Hex): UnitState? =
        units.firstOrNull { it.alive && it.pos == hex }

    fun elevation(state: BattleState, hex: Hex): Int = state.battlefield.tile(hex)?.elevation ?: 0

    fun terrain(state: BattleState, hex: Hex): TerrainType =
        state.battlefield.tile(hex)?.terrain ?: TerrainType.PLAIN

    /** Vrai si la case bloque la ligne de vue (CRYSTAL, BLOCK, barrière, générateur). */
    fun blocksView(tile: Tile?): Boolean {
        if (tile == null) return false
        if (tile.terrain == TerrainType.CRYSTAL || tile.terrain == TerrainType.BLOCK) return true
        val feature = tile.feature ?: return false
        return feature.type == FeatureType.GENERATOR || feature.type == FeatureType.BARRIER
    }

    /** Ligne de vue simplifiée : aucun hexagone intermédiaire bloquant (bornes exclues). */
    fun hasLineOfSight(state: BattleState, from: Hex, to: Hex): Boolean {
        if (from == to) return true
        val line = from.lineTo(to)
        for (i in 1 until line.size - 1) {
            val hex = line[i]
            if (hex == from || hex == to) continue
            if (blocksView(state.battlefield.tile(hex))) return false
        }
        return true
    }

    /** Couvert intrinsèque d'une case (terrain ou élément offrant un demi-couvert). */
    fun tileCover(tile: Tile?): Int {
        val t = tile ?: return 0
        var cover = when (t.terrain) {
            TerrainType.DEBRIS, TerrainType.SPORES -> 1
            else -> 0
        }
        val feature = t.feature
        if (feature != null && (
                feature.type == FeatureType.EXPLOSIVE ||
                    feature.type == FeatureType.CONSOLE ||
                    feature.type == FeatureType.BARRIER
                )
        ) {
            cover = maxOf(cover, 1)
        }
        return cover
    }

    /**
     * Couvert directionnel estimé du défenseur sur [defenderHex] face à un attaquant sur [attackerHex].
     * Reproduit la règle du GDD : meilleur couvert des voisins plus proches de l'attaquant, +1 en hauteur,
     * +1 grâce à un générateur actif allié, plafonné à 3.
     */
    fun coverFor(state: BattleState, defenderHex: Hex, attackerHex: Hex, defenderSide: Side): Int {
        if (defenderHex == attackerHex) return 0
        val defenderDistance = defenderHex.distanceTo(attackerHex)
        var best = 0
        for (neighbor in defenderHex.neighbors()) {
            if (neighbor == attackerHex) continue
            if (!state.battlefield.contains(neighbor)) continue
            if (neighbor.distanceTo(attackerHex) >= defenderDistance) continue
            val cover = tileCover(state.battlefield.tile(neighbor))
            if (cover > best) best = cover
        }
        var total = best
        if (elevation(state, defenderHex) > elevation(state, attackerHex)) total += 1
        if (generatorCovers(state, defenderHex, defenderSide)) total += 1
        return total.coerceIn(0, 3)
    }

    /** Vrai si un générateur actif du camp [side] est à portée de [hex]. */
    private fun generatorCovers(state: BattleState, hex: Hex, side: Side): Boolean {
        for ((genHex, tile) in state.battlefield.tiles) {
            val feature = tile.feature
            if (feature is Generator && feature.active && feature.side == side) {
                if (genHex.distanceTo(hex) <= feature.radius) return true
            }
        }
        return false
    }

    /** Estimation des dégâts d'une attaque de puissance [power] depuis [attackerPos] sur [target]. */
    fun estimatedDamageAt(
        state: BattleState,
        attackerPos: Hex,
        attackerStatuses: Map<StatusType, Int>,
        target: UnitState,
        targetPos: Hex,
        power: Int,
        piercing: Boolean,
        arc: Boolean,
    ): Int {
        val cover = if (arc) 0 else coverFor(state, targetPos, attackerPos, target.side)
        val height = if (elevation(state, attackerPos) > elevation(state, targetPos)) 1 else 0
        val marked = if (target.status(StatusType.MARKED) > 0) 2 else 0
        val suppressed = if ((attackerStatuses[StatusType.SUPPRESSED] ?: 0) > 0) 1 else 0
        val armor = if (piercing) 0 else target.armor
        return (power + marked + height - suppressed - 2 * cover - armor).coerceAtLeast(0)
    }

    /** Estimation des dégâts d'une attaque entrante (réduction de réaction et bouclier additionnel inclus). */
    fun estimateIncoming(
        state: BattleState,
        attack: PendingAttack,
        target: UnitState,
        reduction: Int = 0,
        shieldGain: Int = 0,
    ): IncomingEstimate {
        val attacker = state.units[attack.attackerId]
        val attackerPos = attacker?.pos ?: target.pos
        val cover = if (attack.arc) 0 else coverFor(state, target.pos, attackerPos, target.side)
        val height = if (elevation(state, attackerPos) > elevation(state, target.pos)) 1 else 0
        val marked = if (target.status(StatusType.MARKED) > 0) 2 else 0
        val suppressed = if (attacker != null && attacker.status(StatusType.SUPPRESSED) > 0) 1 else 0
        val base = attack.power + marked + height - suppressed - 2 * cover
        val armor = if (attack.piercing) 0 else target.armor
        val total = (base - reduction - armor).coerceAtLeast(0)
        val shield = target.shield + shieldGain
        val hpLoss = (total - shield).coerceIn(0, target.hp)
        return IncomingEstimate(totalDamage = total, hpLoss = hpLoss, lethal = hpLoss >= target.hp)
    }

    /** Réduction effective d'une option défensive (DODGE / JAMMING), valeurs par défaut comprises. */
    fun reductionOf(option: ReactionOption): Int = when (option.type) {
        ReactionType.DODGE -> if (option.reduction > 0) option.reduction else RuleConstants.DODGE_REDUCTION
        ReactionType.JAMMING -> if (option.reduction > 0) option.reduction else RuleConstants.JAMMING_REDUCTION
        else -> option.reduction
    }

    /** Bouclier conféré par une option EMERGENCY_SHIELD (valeur par défaut comprise). */
    fun shieldGainOf(option: ReactionOption): Int =
        if (option.shieldGain > 0) option.shieldGain else RuleConstants.EMERGENCY_SHIELD_GAIN

    /** Vrai si l'option de réaction permet à la cible de survivre à l'attaque entrante. */
    fun survivesIncoming(state: BattleState, attack: PendingAttack, target: UnitState, option: ReactionOption): Boolean {
        val estimate = when (option.type) {
            ReactionType.DODGE, ReactionType.JAMMING ->
                estimateIncoming(state, attack, target, reduction = reductionOf(option))
            ReactionType.EMERGENCY_SHIELD ->
                estimateIncoming(state, attack, target, shieldGain = shieldGainOf(option))
            else -> estimateIncoming(state, attack, target)
        }
        return !estimate.lethal
    }

    fun isPiercing(unit: UnitState): Boolean = WeaponTrait.PIERCING in unit.weapon.traits

    fun isArc(unit: UnitState): Boolean = WeaponTrait.ARC in unit.weapon.traits
}
