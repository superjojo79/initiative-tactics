package io.github.superjojo79.initiative.engine.model

import io.github.superjojo79.initiative.engine.text.Loc

/** Arme résolue d'une unité en bataille (valeurs déjà augmentées par l'équipement et les talents). */
data class Weapon(
    val id: String,
    val name: Loc,
    val kind: DamageKind,
    val power: Int,
    val minRange: Int,
    val maxRange: Int,
    val traits: Set<WeaponTrait> = emptySet(),
)

/** État complet d'une unité en bataille. Immuable : toute évolution passe par [copy]. */
data class UnitState(
    val id: Int,
    val archetypeId: String,
    /** Nom propre éventuel (vétéran de campagne) ; sinon le nom de l'archétype localisé est utilisé. */
    val customName: String? = null,
    val faction: Faction,
    val side: Side,
    val pos: Hex,
    val hp: Int,
    val maxHp: Int,
    val armor: Int,
    val shield: Int = 0,
    val maxShield: Int = 0,
    val shieldRegen: Int = 0,
    val move: Int,
    val sight: Int,
    val initiative: Int,
    val maxPa: Int = 2,
    /** PA restants de l'activation en cours (0 hors activation). */
    val pa: Int = 0,
    /** Nombre maximal de réactions par manche pour cette unité. */
    val reactionMax: Int = 1,
    val reactionsUsed: Int = 0,
    /** L'unité a déjà activé durant la manche en cours. */
    val activated: Boolean = false,
    val weapon: Weapon,
    val abilityIds: List<String> = emptyList(),
    val traits: Set<UnitTrait> = emptySet(),
    /** Statuts actifs et nombre de manches restantes. */
    val statuses: Map<StatusType, Int> = emptyMap(),
    /** Recharges d'aptitudes : id d'aptitude → manches restantes. */
    val cooldowns: Map<String, Int> = emptyMap(),
    /** Modificateurs de coût de réaction (talents). */
    val reactionCostMods: Map<ReactionType, Int> = emptyMap(),
    /** Bonus de puissance des réactions (talents). */
    val reactionPowerBonus: Map<ReactionType, Int> = emptyMap(),
    /** Étiquettes de scénario (« chef », « roster:3 »…). */
    val tags: Set<String> = emptySet(),
) {
    val alive: Boolean get() = hp > 0

    fun hasTrait(trait: UnitTrait): Boolean = trait in traits

    fun status(type: StatusType): Int = statuses[type] ?: 0

    fun reactionCost(type: ReactionType, base: Int): Int =
        (base + (reactionCostMods[type] ?: 0)).coerceAtLeast(0)

    fun reactionBonus(type: ReactionType): Int = reactionPowerBonus[type] ?: 0
}

/** Statistiques de bataille d'une unité (récompenses de campagne, écran de résultats). */
data class UnitBattleStats(
    val damageDealt: Int = 0,
    val kills: Int = 0,
    val reactionsUsed: Int = 0,
)
