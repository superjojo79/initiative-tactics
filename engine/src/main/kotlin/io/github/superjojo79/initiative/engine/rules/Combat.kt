package io.github.superjojo79.initiative.engine.rules

import io.github.superjojo79.initiative.engine.catalog.Catalog
import io.github.superjojo79.initiative.engine.model.AttackPreview
import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.engine.model.Feature
import io.github.superjojo79.initiative.engine.model.Hex
import io.github.superjojo79.initiative.engine.model.PendingAttack
import io.github.superjojo79.initiative.engine.model.ReactionType
import io.github.superjojo79.initiative.engine.model.RuleConstants
import io.github.superjojo79.initiative.engine.model.RuleError
import io.github.superjojo79.initiative.engine.model.StatusType
import io.github.superjojo79.initiative.engine.model.UnitState
import io.github.superjojo79.initiative.engine.model.WeaponTrait
import io.github.superjojo79.initiative.engine.text.Loc

/**
 * Règles de combat : validation des cibles, formule de dégâts, résolution des attaques, aperçu.
 *
 * Formule (GDD §3.2) : puissance + 2 si cible MARKED − 1 si attaquant SUPPRESSED + 1 si attaquant en
 * hauteur − 2 × couvert − réduction de réaction − armure (sauf PIERCING), minimum 0. Les dégâts sur
 * les structures ignorent armure et couvert ; ANTI_STRUCTURE ajoute +2.
 */
internal object Combat {

    /** Formule de dégâts commune. */
    fun formula(
        basePower: Int,
        attackerSuppressed: Boolean,
        attackerHigher: Boolean,
        targetMarked: Boolean,
        cover: Int,
        reduction: Int,
        armor: Int,
        piercing: Boolean,
    ): Int {
        var damage = basePower
        if (targetMarked) damage += RuleConstants.MARKED_BONUS
        if (attackerSuppressed) damage -= 1
        if (attackerHigher) damage += 1
        damage -= RuleConstants.COVER_REDUCTION * cover
        damage -= reduction
        if (!piercing) damage -= armor
        return damage.coerceAtLeast(0)
    }

    /** Vrai si l'élément est une structure destructible (possède des PV). */
    fun isDestructible(feature: Feature?): Boolean = when (feature) {
        null -> false
        is io.github.superjojo79.initiative.engine.model.Explosive,
        is io.github.superjojo79.initiative.engine.model.Turret,
        is io.github.superjojo79.initiative.engine.model.Generator,
        is io.github.superjojo79.initiative.engine.model.Barrier,
        -> true
        else -> false
    }

    /** PV d'une structure destructible (null si l'élément n'a pas de PV). */
    fun featureHpOf(feature: Feature): Int? = when (feature) {
        is io.github.superjojo79.initiative.engine.model.Explosive -> feature.hp
        is io.github.superjojo79.initiative.engine.model.Turret -> feature.hp
        is io.github.superjojo79.initiative.engine.model.Generator -> feature.hp
        is io.github.superjojo79.initiative.engine.model.Barrier -> feature.hp
        else -> null
    }

    /** Nom localisé d'une source d'attaque (aptitude ou arme). */
    fun sourceName(catalog: Catalog, attacker: UnitState?, sourceId: String): Loc {
        catalog.abilities[sourceId]?.let { return it.name }
        val weapon = attacker?.weapon
        if (weapon != null && weapon.id == sourceId) return weapon.name
        return weapon?.name ?: Loc(sourceId, sourceId)
    }

    /** Valide la cible d'une attaque à l'arme de base ; null si valide. */
    fun weaponTargetError(state: BattleState, attacker: UnitState, targetHex: Hex): RuleError? {
        if (attacker.pos == targetHex) return RuleError.INVALID_TARGET
        val tile = state.battlefield.tile(targetHex) ?: return RuleError.INVALID_TARGET
        val target = state.unitAt(targetHex)
        val feature = tile.feature
        if (target != null) {
            if (target.side == attacker.side) return RuleError.INVALID_TARGET
        } else if (!isDestructible(feature)) {
            return RuleError.INVALID_TARGET
        }
        val weapon = attacker.weapon
        val dist = attacker.pos.distanceTo(targetHex)
        if (dist < weapon.minRange || dist > weapon.maxRange) return RuleError.OUT_OF_RANGE
        val arc = WeaponTrait.ARC in weapon.traits
        if (!arc && !Visibility.hasLineOfSight(state, attacker.pos, targetHex)) {
            return RuleError.NO_LINE_OF_SIGHT
        }
        return null
    }

    /** Construit l'attaque à l'arme de base (suppose la cible déjà validée). */
    fun buildWeaponAttack(state: BattleState, attacker: UnitState, targetHex: Hex): PendingAttack {
        val target = state.unitAt(targetHex)
        val weapon = attacker.weapon
        return PendingAttack(
            attackerId = attacker.id,
            sourceId = weapon.id,
            targetHex = targetHex,
            targetUnitId = target?.id,
            power = weapon.power,
            kind = weapon.kind,
            piercing = WeaponTrait.PIERCING in weapon.traits,
            arc = WeaponTrait.ARC in weapon.traits,
            antiStructure = WeaponTrait.ANTI_STRUCTURE in weapon.traits,
        )
    }

    /** Hexagones ciblables par l'attaque de base de l'unité. */
    fun attackTargets(state: BattleState, attacker: UnitState): List<Hex> {
        val result = ArrayList<Hex>()
        for (u in state.units.values) {
            if (!u.alive || u.side == attacker.side) continue
            if (weaponTargetError(state, attacker, u.pos) == null) result.add(u.pos)
        }
        for ((hex, tile) in state.battlefield.tiles) {
            if (tile.feature == null || !isDestructible(tile.feature)) continue
            if (state.unitAt(hex) != null) continue
            if (weaponTargetError(state, attacker, hex) == null) result.add(hex)
        }
        return result.distinct().sortedWith(compareBy({ it.r }, { it.q }))
    }

    /** Dégâts d'une attaque sur une structure (armure et couvert ignorés, bonus ANTI_STRUCTURE). */
    fun structurePower(
        state: BattleState,
        attacker: UnitState?,
        attackerPos: Hex,
        power: Int,
        antiStructure: Boolean,
        targetHex: Hex,
        reduction: Int,
    ): Int {
        val suppressed = attacker != null && attacker.status(StatusType.SUPPRESSED) > 0
        val higher = attacker != null && Visibility.elevation(state, attackerPos) > Visibility.elevation(state, targetHex)
        return formula(
            basePower = power + if (antiStructure) 2 else 0,
            attackerSuppressed = suppressed,
            attackerHigher = higher,
            targetMarked = false,
            cover = 0,
            reduction = reduction,
            armor = 0,
            piercing = true,
        )
    }

    /** Dégâts prévus sur une unité pour une attaque donnée. */
    fun damageAgainstUnit(
        state: BattleState,
        attackerId: Int?,
        attackerPos: Hex?,
        attack: PendingAttack,
        target: UnitState,
        reduction: Int,
    ): Int {
        val attacker = attackerId?.let { state.units[it] }
        val pos = attackerPos ?: attacker?.pos ?: target.pos
        val cover = if (attack.arc) 0 else Visibility.cover(state, pos, target.pos, target.side, false)
        val suppressed = attacker != null && attacker.status(StatusType.SUPPRESSED) > 0
        val higher = attacker != null && Visibility.elevation(state, pos) > Visibility.elevation(state, target.pos)
        return formula(
            basePower = attack.power,
            attackerSuppressed = suppressed,
            attackerHigher = higher,
            targetMarked = target.status(StatusType.MARKED) > 0,
            cover = cover,
            reduction = reduction,
            armor = target.armor,
            piercing = attack.piercing,
        )
    }

    /**
     * Résout une attaque (cible principale, zone éventuelle, statut, poussée).
     * [reduction] provient des réactions (esquive/brouillage) et ne s'applique qu'à la cible principale.
     */
    fun resolveAttack(ctx: RuleContext, attack: PendingAttack, reduction: Int = 0) {
        val attacker = ctx.unit(attack.attackerId)
        val nameLoc = sourceName(ctx.catalog, attacker, attack.sourceId)
        val state = ctx.state
        val attackerPos = attacker?.pos ?: attack.targetHex
        val primary = attack.targetUnitId?.let { ctx.unit(it) }
        val hitIds = ArrayList<Int>()
        if (primary != null) hitIds.add(primary.id)

        if (primary != null) {
            val cover = if (attack.arc) 0 else Visibility.cover(state, attackerPos, primary.pos, primary.side, false)
            val suppressed = attacker != null && attacker.status(StatusType.SUPPRESSED) > 0
            val higher = attacker != null && Visibility.elevation(state, attackerPos) > Visibility.elevation(state, primary.pos)
            val marked = primary.status(StatusType.MARKED) > 0
            val amount = formula(attack.power, suppressed, higher, marked, cover, reduction, primary.armor, attack.piercing)
            val updated = ctx.damageUnit(
                attackerId = attack.attackerId,
                target = primary,
                amount = amount,
                sourceId = attack.sourceId,
                sourceName = nameLoc.fr,
                power = attack.power,
                cover = cover,
                reduction = reduction,
                armorApplied = if (attack.piercing) 0 else primary.armor,
                isReaction = attack.isReaction,
                isRiposte = attack.isRiposte,
            )
            if (updated != null && attack.status != null && attack.statusDuration > 0) {
                val enemy = attacker == null || primary.side != attacker.side
                if (attack.statusToAllies || enemy) {
                    ctx.applyStatus(primary.id, attack.status, attack.statusDuration)
                }
            }
        } else {
            val feature = ctx.state.battlefield.tile(attack.targetHex)?.feature
            if (feature != null && isDestructible(feature)) {
                val structureDamage = structurePower(
                    state = state,
                    attacker = attacker,
                    attackerPos = attackerPos,
                    power = attack.power,
                    antiStructure = attack.antiStructure,
                    targetHex = attack.targetHex,
                    reduction = reduction,
                )
                ctx.applyPowerToFeature(
                    attackerId = attack.attackerId,
                    hex = attack.targetHex,
                    power = structureDamage,
                    sourceId = attack.sourceId,
                    sourceName = nameLoc,
                    isReaction = attack.isReaction,
                    isRiposte = attack.isRiposte,
                )
            }
        }

        if (attack.aoe > 0) {
            val center = attack.targetHex
            val zoneIds = ctx.state.units.values
                .filter { it.alive && it.id != primary?.id && it.pos.distanceTo(center) <= attack.aoe }
                .map { it.id }
                .sorted()
            for (id in zoneIds) {
                val u = ctx.unit(id) ?: continue
                val currentState = ctx.state
                val cover = if (attack.arc) 0 else Visibility.cover(currentState, attackerPos, u.pos, u.side, false)
                val suppressed = attacker != null && attacker.status(StatusType.SUPPRESSED) > 0
                val higher = attacker != null && Visibility.elevation(currentState, attackerPos) > Visibility.elevation(currentState, u.pos)
                val marked = u.status(StatusType.MARKED) > 0
                val amount = formula(attack.power, suppressed, higher, marked, cover, 0, u.armor, attack.piercing)
                val updated = ctx.damageUnit(
                    attackerId = attack.attackerId,
                    target = u,
                    amount = amount,
                    sourceId = attack.sourceId,
                    sourceName = nameLoc.fr,
                    power = attack.power,
                    cover = cover,
                    reduction = 0,
                    armorApplied = if (attack.piercing) 0 else u.armor,
                    isReaction = attack.isReaction,
                    isRiposte = attack.isRiposte,
                )
                hitIds.add(id)
                if (updated != null && attack.status != null && attack.statusDuration > 0) {
                    val enemy = attacker == null || u.side != attacker.side
                    if (attack.statusToAllies || enemy) {
                        ctx.applyStatus(u.id, attack.status, attack.statusDuration)
                    }
                }
            }
            if (attack.hitsStructures) {
                val structureHexes = center.range(attack.aoe)
                    .filter { it != attack.targetHex }
                    .sortedWith(compareBy({ it.r }, { it.q }))
                for (hex in structureHexes) {
                    val feature = ctx.state.battlefield.tile(hex)?.feature ?: continue
                    if (!isDestructible(feature)) continue
                    val structureDamage = structurePower(
                        state = ctx.state,
                        attacker = attacker,
                        attackerPos = attackerPos,
                        power = attack.power,
                        antiStructure = attack.antiStructure,
                        targetHex = hex,
                        reduction = 0,
                    )
                    ctx.applyPowerToFeature(
                        attackerId = attack.attackerId,
                        hex = hex,
                        power = structureDamage,
                        sourceId = attack.sourceId,
                        sourceName = nameLoc,
                    )
                }
            }
        }

        if (attack.push > 0 && attacker != null) {
            for (id in hitIds) {
                if (ctx.unit(id) != null) ctx.pushUnit(id, attacker.pos, attack.push)
            }
        }
    }

    /**
     * Aperçu de l'attaque de base sur [targetHex] (déduit les options de réaction réellement
     * disponibles pour le camp adverse, afin que l'affichage corresponde à la résolution).
     */
    fun previewAttack(state: BattleState, attackerId: Int, targetHex: Hex, catalog: Catalog): AttackPreview? {
        val attacker = state.unit(attackerId)?.takeIf { it.alive } ?: return null
        if (weaponTargetError(state, attacker, targetHex) != null) return null
        val attack = buildWeaponAttack(state, attacker, targetHex)
        var reduction = 0
        var extraShield = 0
        if (attack.targetUnitId != null) {
            val options = Reactions.incomingOptions(state, attacker, attack, catalog)
            var bestDodge = 0
            var bestJamming = 0
            var bestShield = 0
            for (o in options) {
                when (o.type) {
                    ReactionType.DODGE -> bestDodge = maxOf(bestDodge, o.reduction)
                    ReactionType.JAMMING -> bestJamming = maxOf(bestJamming, o.reduction)
                    ReactionType.EMERGENCY_SHIELD -> bestShield = maxOf(bestShield, o.shieldGain)
                    else -> {}
                }
            }
            reduction = maxOf(bestDodge, bestJamming)
            extraShield = bestShield
        }
        val target = attack.targetUnitId?.let { state.units[it] }
        val cover = if (attack.arc) 0 else Visibility.cover(state, attacker.pos, targetHex, target?.side ?: attacker.side.opponent(), false)
        if (target == null) {
            val feature = state.battlefield.tile(targetHex)?.feature
            if (!isDestructible(feature)) return null
            val dmg = structurePower(state, attacker, attacker.pos, attack.power, attack.antiStructure, targetHex, 0)
            val hp = feature?.let { featureHpOf(it) } ?: 0
            val hpDamage = minOf(hp, dmg)
            val hpAfter = (hp - hpDamage).coerceAtLeast(0)
            return AttackPreview(
                targetUnitId = null,
                targetHex = targetHex,
                power = attack.power,
                cover = 0,
                reduction = 0,
                armor = 0,
                shieldDamage = 0,
                hpDamage = hpDamage,
                lethal = hpAfter <= 0,
                targetMaxHp = hp,
                targetHpAfter = hpAfter,
            )
        }
        val amount = damageAgainstUnit(state, attackerId, attacker.pos, attack, target, reduction)
        val effectiveShield = target.shield + extraShield
        val shieldDamage = minOf(effectiveShield, amount)
        val hpDamage = minOf(target.hp, amount - shieldDamage)
        val hpAfter = (target.hp - hpDamage).coerceAtLeast(0)
        return AttackPreview(
            targetUnitId = target.id,
            targetHex = targetHex,
            power = attack.power,
            cover = cover,
            reduction = reduction,
            armor = if (attack.piercing) 0 else target.armor,
            shieldDamage = shieldDamage,
            hpDamage = hpDamage,
            lethal = hpAfter <= 0,
            targetMaxHp = target.maxHp,
            targetHpAfter = hpAfter,
        )
    }
}
