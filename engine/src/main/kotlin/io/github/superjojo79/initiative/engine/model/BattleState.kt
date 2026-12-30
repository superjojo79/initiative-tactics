package io.github.superjojo79.initiative.engine.model

import io.github.superjojo79.initiative.engine.text.Loc

/** Objectif de mission, évalué par les règles après chaque action et en fin de manche. */
sealed interface ObjectiveDef {
    val id: String
    val label: Loc

    /** Toutes les forces ennemies détruites. */
    data class EliminateAll(
        override val id: String = "eliminate_all",
        override val label: Loc = Loc("Éliminer toutes les forces hostiles", "Eliminate all hostile forces"),
    ) : ObjectiveDef

    /** Tenir jusqu'à la fin de la manche [rounds]. */
    data class Survive(
        val rounds: Int,
        override val id: String = "survive",
        override val label: Loc = Loc("Tenir $rounds manches", "Hold for $rounds rounds"),
    ) : ObjectiveDef

    /** Une unité du camp du joueur (portant [unitTag] si défini) atteint une des cases [hexes]. */
    data class ReachZone(
        val hexes: List<Hex>,
        override val label: Loc,
        val unitTag: String? = null,
        override val id: String = "reach",
    ) : ObjectiveDef

    /** L'élément portant [featureTag] est détruit. */
    data class DestroyFeature(
        val featureTag: String,
        override val label: Loc,
        override val id: String = "destroy",
    ) : ObjectiveDef

    /** La console portant [featureTag] a été utilisée au moins une fois. */
    data class HackConsole(
        val featureTag: String,
        override val label: Loc,
        override val id: String = "hack",
    ) : ObjectiveDef

    /** L'élément portant [featureTag] est encore en place à la fin de la manche [rounds]. */
    data class ProtectFeature(
        val featureTag: String,
        val rounds: Int,
        override val label: Loc,
        override val id: String = "protect",
    ) : ObjectiveDef

    /** Au moins [count] unités ennemies de l'archétype [archetypeId] ont été détruites. */
    data class KillArchetype(
        val archetypeId: String,
        val count: Int = 1,
        override val label: Loc,
        override val id: String = "kill_arch",
    ) : ObjectiveDef
}

/** Avancement d'un objectif pour l'affichage. */
data class ObjectiveProgress(
    val id: String,
    val label: Loc,
    val current: Int,
    val target: Int,
    val done: Boolean,
)

/**
 * État complet d'une bataille. Immuable : les règles renvoient toujours un nouvel état.
 *
 * Invariants :
 * - `activeUnitId != null` implique que l'unité désignée appartient à `activeSide` et est vivante ;
 * - `pending != null` implique `outcome == null` (aucune décision n'est demandée sur une partie finie) ;
 * - `outcome != null` implique `pending == null`.
 */
data class BattleState(
    val battlefield: Battlefield,
    val units: Map<Int, UnitState>,
    val nextUnitId: Int,
    val nextFeatureId: Int,
    val round: Int,
    /** Camp qui ouvre la manche (initiative). */
    val firstSide: Side,
    /** Camp dont c'est l'activation en cours. */
    val activeSide: Side,
    /** Unité en cours d'activation, ou null si le camp actif doit en choisir une. */
    val activeUnitId: Int?,
    /** Réserve de réactions restante par camp pour la manche en cours. */
    val reactionPoints: Map<Side, Int>,
    /** Réserve maximale par camp (rechargée au début de chaque manche). */
    val reactionMax: Map<Side, Int>,
    val pending: PendingDecision? = null,
    val outcome: BattleOutcome? = null,
    val objectives: List<ObjectiveDef> = listOf(ObjectiveDef.EliminateAll()),
    val completedObjectives: Set<String> = emptySet(),
    val missionId: String? = null,
    val stats: Map<Int, UnitBattleStats> = emptyMap(),
) {
    fun unit(unitId: Int): UnitState? = units[unitId]

    fun unitAt(hex: Hex): UnitState? = units.values.firstOrNull { it.alive && it.pos == hex }

    fun featureAt(hex: Hex): Feature? = battlefield.tile(hex)?.feature

    fun unitsOf(side: Side): List<UnitState> = units.values.filter { it.side == side && it.alive }

    fun aliveUnits(): List<UnitState> = units.values.filter { it.alive }

    fun reactionPoints(side: Side): Int = reactionPoints[side] ?: 0

    fun reactionCap(side: Side): Int = reactionMax[side] ?: 0

    fun withUnit(updated: UnitState): BattleState = copy(units = units + (updated.id to updated))

    fun hasTag(tag: String, side: Side = Side.PLAYER): Boolean =
        units.values.any { it.alive && it.side == side && tag in it.tags }

    fun unitByTag(tag: String, side: Side = Side.PLAYER): UnitState? =
        units.values.firstOrNull { it.alive && it.side == side && tag in it.tags }

    fun featureByTag(tag: String): Feature? =
        battlefield.tiles.values.mapNotNull { it.feature }.firstOrNull { it.tag == tag }

    fun hexOfFeatureTag(tag: String): Hex? =
        battlefield.tiles.entries.firstOrNull { it.value.feature?.tag == tag }?.key
}

/** Constantes globales de règles. */
object RuleConstants {
    /** Réserve de réactions de base par camp et par manche. */
    const val REACTION_POOL_BASE: Int = 3

    /** Rayon maximal du brouillage (EWAR). */
    const val JAMMING_RANGE: Int = 3

    /** Réduction de dégâts de l'esquive. */
    const val DODGE_REDUCTION: Int = 2

    /** Réduction de dégâts du brouillage. */
    const val JAMMING_REDUCTION: Int = 3

    /** Bouclier conféré par le bouclier d'urgence. */
    const val EMERGENCY_SHIELD_GAIN: Int = 3

    /** Pénalité de puissance appliquée au tir de garde. */
    const val OVERWATCH_POWER_PENALTY: Int = 2

    /** Coûts de base des réactions. */
    fun reactionBaseCost(type: ReactionType): Int = when (type) {
        ReactionType.OVERWATCH -> 1
        ReactionType.DODGE -> 1
        ReactionType.RIPOSTE -> 2
        ReactionType.JAMMING -> 1
        ReactionType.AMBUSH -> 2
        ReactionType.EMERGENCY_SHIELD -> 1
    }

    /** Dégâts d'une explosion de caisse explosive et rayon. */
    const val EXPLOSIVE_DAMAGE: Int = 4
    const val EXPLOSIVE_RADIUS: Int = 1

    /** Dégâts du plasma (entrée et fin de manche). */
    const val PLASMA_DAMAGE: Int = 2

    /** Dégâts de brûlure en fin de manche. */
    const val BURNING_DAMAGE: Int = 2

    /** Bonus de dégâts contre une cible marquée. */
    const val MARKED_BONUS: Int = 2

    /** Déduction par point de couvert. */
    const val COVER_REDUCTION: Int = 2
}
