package io.github.superjojo79.initiative.engine.rules

import io.github.superjojo79.initiative.engine.catalog.AbilityDef
import io.github.superjojo79.initiative.engine.catalog.Catalog
import io.github.superjojo79.initiative.engine.model.Barrier
import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.engine.model.Explosive
import io.github.superjojo79.initiative.engine.model.Feature
import io.github.superjojo79.initiative.engine.model.GameEvent
import io.github.superjojo79.initiative.engine.model.Generator
import io.github.superjojo79.initiative.engine.model.Hex
import io.github.superjojo79.initiative.engine.model.RuleConstants
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.model.StatusType
import io.github.superjojo79.initiative.engine.model.TerrainType
import io.github.superjojo79.initiative.engine.model.Turret
import io.github.superjojo79.initiative.engine.model.UnitBattleStats
import io.github.superjojo79.initiative.engine.model.UnitState
import io.github.superjojo79.initiative.engine.model.UnitTrait
import io.github.superjojo79.initiative.engine.text.Loc

/**
 * Contexte mutable interne d'une résolution de `Rules.apply`.
 *
 * Les fonctions publiques de `Rules` créent toujours un contexte neuf à partir de l'état d'entrée
 * (jamais modifié) et renvoient l'état final. Le contexte accumule les événements dans l'ordre.
 */
internal class RuleContext(val catalog: Catalog, initialState: BattleState) {

    var state: BattleState = initialState

    val events: List<GameEvent> get() = eventList
    private val eventList: ArrayList<GameEvent> = ArrayList()

    /** Vrai si au moins une unité a été détruite (déclencheur d'une évaluation des objectifs). */
    var anyKill: Boolean = false

    fun emit(event: GameEvent) {
        eventList.add(event)
    }

    fun unit(id: Int): UnitState? = state.units[id]?.takeIf { it.alive }

    /** Met à jour une unité déjà présente dans l'état. */
    fun updateUnit(updated: UnitState) {
        state = state.withUnit(updated)
    }

    /** Incrémente les statistiques de bataille d'une unité. */
    fun addStats(unitId: Int, damage: Int, kills: Int, reactions: Int = 0) {
        val current = state.stats[unitId] ?: UnitBattleStats()
        val updated = current.copy(
            damageDealt = current.damageDealt + damage,
            kills = current.kills + kills,
            reactionsUsed = current.reactionsUsed + reactions,
        )
        state = state.copy(stats = state.stats + (unitId to updated))
    }

    /** Applique un statut à une unité (durée cumulée par maximum). Renvoie l'unité mise à jour. */
    fun applyStatus(unitId: Int, status: StatusType, duration: Int): UnitState? {
        val u = unit(unitId) ?: return null
        if (duration <= 0) return u
        val newDuration = maxOf(u.status(status), duration)
        val updated = u.copy(statuses = u.statuses + (status to newDuration))
        updateUnit(updated)
        emit(GameEvent.StatusApplied(unitId, status, newDuration))
        return updated
    }

    /** PV actuels d'un élément destructible (null s'il ne peut pas être endommagé). */
    fun featureHp(feature: Feature): Int? = when (feature) {
        is Explosive -> feature.hp
        is Turret -> feature.hp
        is Generator -> feature.hp
        is Barrier -> feature.hp
        else -> null
    }

    private fun withFeatureHp(feature: Feature, hp: Int): Feature = when (feature) {
        is Explosive -> feature.copy(hp = hp)
        is Turret -> feature.copy(hp = hp)
        is Generator -> feature.copy(hp = hp)
        is Barrier -> feature.copy(hp = hp)
        else -> feature
    }

    /** Remplace l'élément d'une case. */
    fun setFeature(hex: Hex, feature: Feature?) {
        state = state.copy(
            battlefield = state.battlefield.updateTile(hex) { it.copy(feature = feature) },
        )
    }

    /**
     * Applique [power] dégâts à la structure présente sur [hex] (déjà modulés par l'appelant).
     * Renvoie vrai si une structure destructible a été endommagée ou détruite.
     */
    fun applyPowerToFeature(
        attackerId: Int?,
        hex: Hex,
        power: Int,
        sourceId: String,
        sourceName: Loc,
        isReaction: Boolean = false,
        isRiposte: Boolean = false,
    ): Boolean {
        val tile = state.battlefield.tile(hex) ?: return false
        val feature = tile.feature ?: return false
        val hp = featureHp(feature) ?: return false
        val dmg = power.coerceAtLeast(0)
        if (dmg <= 0) return false
        val hpAfter = (hp - dmg).coerceAtLeast(0)
        val lost = hp - hpAfter
        emit(GameEvent.FeatureDamaged(hex, feature.id, feature.type, hp, hpAfter))
        if (attackerId != null && lost > 0) addStats(attackerId, lost, 0)
        if (hpAfter > 0) {
            setFeature(hex, withFeatureHp(feature, hpAfter))
            emit(
                GameEvent.AttackResolved(
                    attackerId = attackerId ?: -1,
                    targetHex = hex,
                    targetUnitId = null,
                    sourceId = sourceId,
                    sourceName = sourceName.fr,
                    power = power,
                    cover = 0,
                    reduction = 0,
                    armorApplied = 0,
                    shieldAbsorbed = 0,
                    hpLost = lost,
                    totalDamage = lost,
                    targetDestroyed = false,
                    isReaction = isReaction,
                    isRiposte = isRiposte,
                ),
            )
            return true
        }
        // Destruction : l'élément disparaît (le terrain devient DEBRIS pour une caisse explosive).
        state = state.copy(
            battlefield = state.battlefield.updateTile(hex) { t ->
                if (feature is Explosive) t.copy(feature = null, terrain = TerrainType.DEBRIS)
                else t.copy(feature = null)
            },
        )
        emit(GameEvent.FeatureDestroyed(hex, feature.id, feature.type))
        emit(
            GameEvent.AttackResolved(
                attackerId = attackerId ?: -1,
                targetHex = hex,
                targetUnitId = null,
                sourceId = sourceId,
                sourceName = sourceName.fr,
                power = power,
                cover = 0,
                reduction = 0,
                armorApplied = 0,
                shieldAbsorbed = 0,
                hpLost = lost,
                totalDamage = lost,
                targetDestroyed = true,
                isReaction = isReaction,
                isRiposte = isRiposte,
            ),
        )
        if (feature is Explosive) {
            explode(hex, RuleConstants.EXPLOSIVE_DAMAGE, RuleConstants.EXPLOSIVE_RADIUS)
        }
        return true
    }

    /**
     * Explosion de zone : inflige [damage] aux unités et structures dans le rayon [radius] autour de
     * [center], couvert applicable, en chaîne (les caisses explosives détruites explosent à leur tour).
     * Aucun dégât n'est attribué à une unité.
     */
    fun explode(center: Hex, damage: Int, radius: Int) {
        emit(GameEvent.Explosion(center, radius))
        val unitIds = state.units.values
            .filter { it.alive && it.pos.distanceTo(center) <= radius }
            .map { it.id }
            .sorted()
        for (id in unitIds) {
            val target = state.units[id] ?: continue
            if (!target.alive) continue
            val cover = Visibility.cover(state, center, target.pos, target.side, arc = false)
            val amount = Combat.formula(
                basePower = damage,
                attackerSuppressed = false,
                attackerHigher = false,
                targetMarked = target.status(StatusType.MARKED) > 0,
                cover = cover,
                reduction = 0,
                armor = target.armor,
                piercing = false,
            )
            damageUnit(
                attackerId = null,
                target = target,
                amount = amount,
                sourceId = "explosion",
                sourceName = "Explosion",
                power = damage,
                cover = cover,
                reduction = 0,
                armorApplied = target.armor,
            )
        }
        val hexes = center.range(radius).sortedWith(compareBy({ it.r }, { it.q }))
        for (h in hexes) {
            if (h == center) continue
            val feature = state.battlefield.tile(h)?.feature ?: continue
            val hp = featureHp(feature) ?: continue
            val cover = Visibility.structuralCover(state, center, h)
            val amount = (damage - RuleConstants.COVER_REDUCTION * cover).coerceAtLeast(0)
            if (amount > 0 && hp > 0) {
                applyPowerToFeature(null, h, amount, "explosion", Loc("Explosion", "Explosion"))
            }
        }
    }

    /**
     * Applique des dégâts finaux [amount] à [target] : bouclier puis PV, statistiques, événement
     * `AttackResolved` et destruction éventuelle. Renvoie l'unité mise à jour (ou null si détruite).
     */
    fun damageUnit(
        attackerId: Int?,
        target: UnitState,
        amount: Int,
        sourceId: String,
        sourceName: String,
        power: Int,
        cover: Int = 0,
        reduction: Int = 0,
        armorApplied: Int = 0,
        isReaction: Boolean = false,
        isRiposte: Boolean = false,
    ): UnitState? {
        val dmg = amount.coerceAtLeast(0)
        val absorbed = minOf(target.shield, dmg)
        val hpLost = minOf(target.hp, dmg - absorbed)
        val updated = target.copy(shield = target.shield - absorbed, hp = (target.hp - hpLost).coerceAtLeast(0))
        state = state.withUnit(updated)
        val total = absorbed + hpLost
        if (attackerId != null && total > 0) addStats(attackerId, total, 0)
        if (updated.hp <= 0) {
            state = state.copy(units = state.units - target.id)
            if (attackerId != null && attackerId != target.id) addStats(attackerId, 0, 1)
            val markers = HashSet<String>()
            markers.add("killed:${target.id}")
            for (tag in target.tags) {
                if (tag.startsWith("arch:")) markers.add("killarch:${tag.removePrefix("arch:")}:${target.id}")
            }
            state = state.copy(completedObjectives = state.completedObjectives + markers)
            anyKill = true
            emit(
                GameEvent.AttackResolved(
                    attackerId = attackerId ?: -1,
                    targetHex = target.pos,
                    targetUnitId = target.id,
                    sourceId = sourceId,
                    sourceName = sourceName,
                    power = power,
                    cover = cover,
                    reduction = reduction,
                    armorApplied = armorApplied,
                    shieldAbsorbed = absorbed,
                    hpLost = hpLost,
                    totalDamage = total,
                    targetDestroyed = true,
                    isReaction = isReaction,
                    isRiposte = isRiposte,
                ),
            )
            emit(GameEvent.UnitDestroyed(target.id, target.pos, target.archetypeId))
            return null
        }
        emit(
            GameEvent.AttackResolved(
                attackerId = attackerId ?: -1,
                targetHex = target.pos,
                targetUnitId = target.id,
                sourceId = sourceId,
                sourceName = sourceName,
                power = power,
                cover = cover,
                reduction = reduction,
                armorApplied = armorApplied,
                shieldAbsorbed = absorbed,
                hpLost = hpLost,
                totalDamage = total,
                targetDestroyed = false,
                isReaction = isReaction,
                isRiposte = isRiposte,
            ),
        )
        return updated
    }

    /** Dégâts de zone sur une unité (couvert et armure appliqués, pas de réduction). */
    fun applyZoneDamage(
        attackerId: Int?,
        target: UnitState,
        power: Int,
        sourceId: String,
        sourceName: Loc,
        piercing: Boolean,
        arc: Boolean,
        kindBonusMarked: Boolean = true,
    ) {
        val attacker = attackerId?.let { unit(it) }
        val attackerPos = attacker?.pos ?: target.pos
        val cover = if (arc) 0 else Visibility.cover(state, attackerPos, target.pos, target.side, arc = false)
        val suppressed = attacker?.status(StatusType.SUPPRESSED) ?: 0
        val higher = if (attacker != null) Visibility.elevation(state, attackerPos) > Visibility.elevation(state, target.pos) else false
        val marked = kindBonusMarked && target.status(StatusType.MARKED) > 0
        val amount = Combat.formula(
            basePower = power,
            attackerSuppressed = suppressed > 0,
            attackerHigher = higher,
            targetMarked = marked,
            cover = cover,
            reduction = 0,
            armor = target.armor,
            piercing = piercing,
        )
        damageUnit(
            attackerId = attackerId,
            target = target,
            amount = amount,
            sourceId = sourceId,
            sourceName = sourceName.fr,
            power = power,
            cover = cover,
            reduction = 0,
            armorApplied = if (piercing) 0 else target.armor,
        )
    }

    /** Repousse l'unité [unitId] de [steps] hexes à l'opposé de [from]. */
    fun pushUnit(unitId: Int, from: Hex, steps: Int) {
        val target = unit(unitId) ?: return
        if (steps <= 0) return
        var cur = target.pos
        var moved = 0
        while (moved < steps) {
            val candidates = cur.neighbors().filter { it.distanceTo(from) > cur.distanceTo(from) }
            val next = candidates.maxByOrNull { it.distanceTo(from) } ?: break
            if (!canPushInto(target, next)) break
            cur = next
            moved++
        }
        if (cur != target.pos) {
            updateUnit(target.copy(pos = cur))
            emit(GameEvent.PushResolved(target.id, target.pos, cur))
        }
    }

    private fun canPushInto(unit: UnitState, hex: Hex): Boolean {
        val tile = state.battlefield.tile(hex) ?: return false
        val occupiedByOther = state.units.values.any { it.alive && it.id != unit.id && it.pos == hex }
        return Movement.isPassable(state, tile, tile.feature, occupiedByOther)
    }

    /** Applique des dégâts environnementaux (plasma, brûlure) sans armure ni attribution. */
    fun applyHazard(unitId: Int, amount: Int, sourceId: String, sourceName: String): Boolean {
        val u = unit(unitId) ?: return false
        emit(GameEvent.HazardDamage(unitId, u.pos, amount))
        damageUnit(
            attackerId = null,
            target = u,
            amount = amount,
            sourceId = sourceId,
            sourceName = sourceName,
            power = amount,
        )
        return state.units[unitId]?.alive == true
    }

    /** Téléporte une unité vers [destination] (ignore les obstacles). */
    fun teleportUnit(unitId: Int, destination: Hex) {
        val unit = unit(unitId) ?: return
        if (unit.pos == destination) return
        val from = unit.pos
        updateUnit(unit.copy(pos = destination))
        emit(GameEvent.Teleported(unitId, from, destination))
    }

    /** Déploie une tourelle alliée sur [hex]. */
    fun spawnTurret(owner: UnitState, hex: Hex, ability: AbilityDef) {
        val id = state.nextFeatureId
        val hp = if (ability.featureHp > 0) ability.featureHp else 5
        val turret = Turret(
            id = id,
            side = owner.side,
            hp = hp,
            maxHp = hp,
            power = if (ability.featurePower > 0) ability.featurePower else 3,
            range = if (ability.featureRange > 0) ability.featureRange else 4,
            active = true,
        )
        state = state.copy(nextFeatureId = id + 1, battlefield = state.battlefield.updateTile(hex) { it.copy(feature = turret) })
        emit(GameEvent.FeatureSpawned(hex, turret.id, turret.type))
    }

    /** Déploie une barrière sur [hex]. */
    fun spawnBarrier(hex: Hex, ability: AbilityDef) {
        val id = state.nextFeatureId
        val hp = if (ability.featureHp > 0) ability.featureHp else 6
        val barrier = Barrier(id = id, hp = hp, maxHp = hp)
        state = state.copy(nextFeatureId = id + 1, battlefield = state.battlefield.updateTile(hex) { it.copy(feature = barrier) })
        emit(GameEvent.FeatureSpawned(hex, barrier.id, barrier.type))
    }

    /** Invoque une unité de l'archétype [archetypeId] pour le camp [side] sur [hex]. */
    fun spawnUnit(side: Side, archetypeId: String, hex: Hex) {
        val def = catalog.archetypes[archetypeId] ?: return
        val id = state.nextUnitId
        val unit = UnitState(
            id = id,
            archetypeId = def.id,
            faction = def.faction,
            side = side,
            pos = hex,
            hp = def.maxHp,
            maxHp = def.maxHp,
            armor = def.armor,
            shield = def.shield,
            maxShield = def.shield,
            shieldRegen = def.shieldRegen,
            move = def.move,
            sight = def.sight,
            initiative = def.initiative,
            maxPa = def.maxPa,
            pa = 0,
            reactionMax = def.reactionMax,
            activated = true,
            weapon = io.github.superjojo79.initiative.engine.model.Weapon(
                id = def.weapon.id,
                name = def.weapon.name,
                kind = def.weapon.kind,
                power = def.weapon.power,
                minRange = def.weapon.minRange,
                maxRange = def.weapon.maxRange,
                traits = def.weapon.traits,
            ),
            abilityIds = def.abilityIds,
            traits = def.traits,
            tags = setOf("arch:${def.id}", "summoned"),
        )
        state = state.copy(nextUnitId = id + 1, units = state.units + (id to unit))
        emit(GameEvent.UnitSpawned(id, hex, def.id))
    }

    companion object {
        /** Vrai si l'unité peut être ciblée comme ennemie par [caster]. */
        fun isEnemyOf(caster: UnitState, other: UnitState): Boolean = other.side != caster.side

        /** Vrai si l'unité partage le camp de [caster]. */
        fun isAllyOf(caster: UnitState, other: UnitState): Boolean = other.side == caster.side

        /** Traits utiles aux règles de terrain (plasma). */
        fun immuneToPlasma(unit: UnitState): Boolean = unit.hasTrait(UnitTrait.CLIMBER)
    }
}
