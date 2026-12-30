package io.github.superjojo79.initiative.engine.model

import io.github.superjojo79.initiative.engine.text.Loc

/** Action de jeu envoyée au moteur. Chaque action est validée puis résolue par les règles. */
sealed interface Action {
    /** Déplacement jusqu'à [destination] (coût 1 PA, chemin le moins coûteux). */
    data class Move(val unitId: Int, val destination: Hex) : Action

    /** Attaque avec l'arme de base sur l'unité ennemie ou la structure présente sur [targetHex]. */
    data class Attack(val unitId: Int, val targetHex: Hex) : Action

    /** Utilise une aptitude connue de l'unité. */
    data class UseAbility(val unitId: Int, val abilityId: String, val targetHex: Hex) : Action

    /** Interagit avec l'élément présent sur [targetHex] (console à pirater, tourelle à capturer). */
    data class Interact(val unitId: Int, val targetHex: Hex) : Action

    /** Termine l'activation de l'unité active. */
    data class EndActivation(val unitId: Int) : Action

    /** Dépense la réserve de réactions pour jouer l'option (unité + type) de la fenêtre en attente. */
    data class React(val unitId: Int, val type: ReactionType) : Action

    /** Refuse toutes les réactions proposées dans la fenêtre en attente. */
    data object DeclineReaction : Action
}

/** Option de réaction proposée au camp qui n'est pas en train d'agir. */
data class ReactionOption(
    val unitId: Int,
    val type: ReactionType,
    val cost: Int,
    /** Puissance de l'attaque déclenchée (OVERWATCH, RIPOSTE, AMBUSH). */
    val power: Int = 0,
    /** Réduction de dégâts (DODGE, JAMMING). */
    val reduction: Int = 0,
    /** Bouclier conféré avant résolution (EMERGENCY_SHIELD). */
    val shieldGain: Int = 0,
    /** Portée maximale utilisée par l'option (information d'affichage). */
    val rangeMax: Int = 0,
)

/** Description complète d'une attaque en attente de résolution (éventuellement soumise à réaction). */
data class PendingAttack(
    val attackerId: Int,
    /** Identifiant de l'arme ou de l'aptitude à l'origine de l'attaque. */
    val sourceId: String,
    val targetHex: Hex,
    /** Unité ciblée, ou null si la cible est une structure. */
    val targetUnitId: Int?,
    /** Puissance de base (avant couvert, armure et modificateurs de réaction). */
    val power: Int,
    val kind: DamageKind,
    val piercing: Boolean = false,
    val arc: Boolean = false,
    val antiStructure: Boolean = false,
    /** Rayon de zone autour de [targetHex] (0 = hex unique). */
    val aoe: Int = 0,
    /** Statut appliqué aux unités touchées. */
    val status: StatusType? = null,
    val statusDuration: Int = 0,
    /** Ciblage du statut : true = toutes les unités de la zone, false = ennemis du lanceur uniquement. */
    val statusToAllies: Boolean = false,
    /** Recule les unités touchées de N hexes à l'opposé du lanceur. */
    val push: Int = 0,
    /** L'attaque provient d'une réaction (aucune nouvelle fenêtre de réaction ne s'ouvre). */
    val isReaction: Boolean = false,
    val isRiposte: Boolean = false,
    /** Dégâts également appliqués aux structures de la zone (hors cible principale). */
    val hitsStructures: Boolean = false,
)

/** Fenêtre de décision hors tour : le camp [side] peut dépenser sa réserve de réactions. */
sealed interface PendingDecision {
    val side: Side
    val options: List<ReactionOption>

    /** Une unité ennemie vient de terminer son déplacement : Garde / Embuscade possibles. */
    data class AfterMove(
        override val side: Side,
        val movedUnitId: Int,
        override val options: List<ReactionOption>,
    ) : PendingDecision

    /** Une attaque portant sur une unité est sur le point d'être résolue. */
    data class IncomingAttack(
        override val side: Side,
        val attack: PendingAttack,
        override val options: List<ReactionOption>,
        /** Puissance de la riposte si l'option RIPOSTE est choisie (0 sinon). */
        val ripostePower: Int = 0,
        /** Portée maximale de la cible pour riposter (0 si indisponible). */
        val riposteRange: Int = 0,
    ) : PendingDecision
}

enum class BattleOutcome { VICTORY, DEFEAT }

/** Motifs de rejet d'une action. */
enum class RuleError {
    GAME_OVER,
    UNKNOWN_UNIT,
    NOT_YOUR_ACTIVATION,
    ALREADY_ACTIVATED,
    NOT_ENOUGH_PA,
    OUT_OF_RANGE,
    NO_LINE_OF_SIGHT,
    INVALID_TARGET,
    UNREACHABLE,
    ON_COOLDOWN,
    UNKNOWN_ABILITY,
    REACTION_NOT_AVAILABLE,
    NO_PENDING_REACTION,
    INVALID_DESTINATION,
    NO_FEATURE,
    INTERACTION_UNAVAILABLE,
}

/** Résultat d'une action : nouvel état + événements, ou rejet sans changement d'état. */
data class ApplyResult(
    val state: BattleState?,
    val events: List<GameEvent>,
    val error: RuleError?,
) {
    val ok: Boolean get() = error == null && state != null

    companion object {
        fun rejected(error: RuleError): ApplyResult = ApplyResult(null, emptyList(), error)

        fun success(state: BattleState, events: List<GameEvent>): ApplyResult = ApplyResult(state, events, null)
    }
}

/** Aperçu des dégâts d'une attaque (affichage avant confirmation). */
data class AttackPreview(
    val targetUnitId: Int?,
    val targetHex: Hex,
    val power: Int,
    val cover: Int,
    val reduction: Int,
    val armor: Int,
    val shieldDamage: Int,
    val hpDamage: Int,
    val lethal: Boolean,
    val targetMaxHp: Int = 0,
    val targetHpAfter: Int = 0,
) {
    val totalDamage: Int get() = shieldDamage + hpDamage
}

/** Source d'une attaque résolue, pour l'affichage des événements. */
data class AttackSource(val id: String, val name: Loc)
