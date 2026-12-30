package io.github.superjojo79.initiative.ui

import io.github.superjojo79.initiative.engine.model.BattleOutcome
import io.github.superjojo79.initiative.engine.model.GameEvent
import io.github.superjojo79.initiative.engine.model.Side

/** Catégorie d'une ligne de journal (utilisée pour la coloration). */
enum class LogKind { INFO, ROUND, ATTACK, DAMAGE, DESTRUCTION, HEAL, REACTION, OBJECTIVE, SYSTEM }

/** Ligne du journal de bataille. */
data class LogLine(val text: String, val kind: LogKind)

/**
 * Traduit les événements du moteur en phrases françaises lisibles.
 * Les résolveurs de noms sont injectés pour rester testables sans catalogue ni Android.
 */
class BattleLogFormatter(
    private val unitName: (Int) -> String?,
    private val archetypeName: (String) -> String? = { null },
    private val objectiveLabel: (String) -> String? = { null },
) {
    private fun unit(id: Int): String =
        unitName(id)?.takeIf { it.isNotBlank() } ?: "Unité #$id"

    private fun sideName(side: Side): String = if (side == Side.PLAYER) "vous" else "l'adversaire"

    /** Formate un événement du moteur. Ne lève jamais. */
    fun format(event: GameEvent): LogLine = when (event) {
        is GameEvent.UnitMoved -> LogLine(
            "${unit(event.unitId)} se déplace en ${hexLabel(event.to)}.",
            LogKind.INFO,
        )

        is GameEvent.ActivationStarted -> LogLine(
            "${unit(event.unitId)} commence son activation.",
            LogKind.INFO,
        )

        is GameEvent.ActivationEnded -> LogLine(
            "${unit(event.unitId)} termine son activation.",
            LogKind.INFO,
        )

        is GameEvent.ReactionUsed -> LogLine(
            "${unit(event.unitId)} utilise ${event.type.label()} (coût ${event.cost}).",
            LogKind.REACTION,
        )

        is GameEvent.ReactionDeclined -> LogLine(
            if (event.side == Side.PLAYER) "Vous ne réagissez pas." else "L'adversaire ne réagit pas.",
            LogKind.REACTION,
        )

        is GameEvent.AttackResolved -> formatAttack(event)

        is GameEvent.StatusApplied -> LogLine(
            "${unit(event.unitId)} reçoit ${event.status.label()} (${event.duration} manche${if (event.duration > 1) "s" else ""}).",
            LogKind.INFO,
        )

        is GameEvent.UnitDestroyed -> {
            val display = unit(event.unitId).let { if (it.startsWith("Unité #")) archetypeName(event.archetypeId) ?: it else it }
            LogLine("$display est détruite.", LogKind.DESTRUCTION)
        }

        is GameEvent.FeatureDamaged -> LogLine(
            "${event.type.label()} en ${hexLabel(event.hex)} : ${event.hpBefore} → ${event.hpAfter} PV.",
            LogKind.DAMAGE,
        )

        is GameEvent.FeatureDestroyed -> LogLine(
            "${event.type.label()} en ${hexLabel(event.hex)} détruit(e).",
            LogKind.DESTRUCTION,
        )

        is GameEvent.FeatureSpawned -> LogLine(
            "${event.type.label()} déployé en ${hexLabel(event.hex)}.",
            LogKind.INFO,
        )

        is GameEvent.Explosion -> LogLine(
            "Explosion en ${hexLabel(event.hex)} (rayon ${event.radius}).",
            LogKind.DAMAGE,
        )

        is GameEvent.PushResolved -> LogLine(
            "${unit(event.unitId)} est repoussée de ${hexLabel(event.from)} à ${hexLabel(event.to)}.",
            LogKind.INFO,
        )

        is GameEvent.Healed -> LogLine(
            "${unit(event.unitId)} récupère ${event.amount} PV (${event.hpAfter} PV).",
            LogKind.HEAL,
        )

        is GameEvent.ShieldGained -> LogLine(
            "${unit(event.unitId)} gagne ${event.amount} bouclier (${event.shieldAfter} au total).",
            LogKind.HEAL,
        )

        is GameEvent.UnitSpawned -> {
            val arch = archetypeName(event.archetypeId) ?: "une nouvelle unité"
            LogLine("Apparition : $arch en ${hexLabel(event.hex)}.", LogKind.INFO)
        }

        is GameEvent.Teleported -> LogLine(
            "${unit(event.unitId)} se téléporte de ${hexLabel(event.from)} à ${hexLabel(event.to)}.",
            LogKind.INFO,
        )

        is GameEvent.BridgeToggled -> LogLine(
            "Ponts du groupe ${event.group} : ${if (event.active) "activés" else "désactivés"}.",
            LogKind.INFO,
        )

        is GameEvent.TurretCaptured -> LogLine(
            "Tourelle en ${hexLabel(event.hex)} piratée (contrôlée par ${if (event.side == Side.PLAYER) "vous" else "l'adversaire"}).",
            LogKind.INFO,
        )

        is GameEvent.GeneratorDisabled -> LogLine(
            "Générateur en ${hexLabel(event.hex)} désactivé.",
            LogKind.INFO,
        )

        is GameEvent.ConsoleUsed -> LogLine(
            "Console en ${hexLabel(event.hex)} utilisée.",
            LogKind.INFO,
        )

        is GameEvent.HazardDamage -> LogLine(
            "${unit(event.unitId)} subit ${event.amount} dégâts en ${hexLabel(event.hex)}.",
            LogKind.DAMAGE,
        )

        is GameEvent.RoundEnded -> LogLine(
            "— Fin de la manche ${event.round} —",
            LogKind.ROUND,
        )

        is GameEvent.RoundStarted -> LogLine(
            if (event.firstSide == Side.PLAYER) {
                "— Manche ${event.round} — vous ouvrez la manche —"
            } else {
                "— Manche ${event.round} — l'adversaire ouvre la manche —"
            },
            LogKind.ROUND,
        )

        is GameEvent.ReactionPoolRefilled -> LogLine(
            "Réserve de réactions ${if (event.side == Side.PLAYER) "du joueur" else "de l'adversaire"} rechargée (${event.points} pt${if (event.points > 1) "s" else ""}).",
            LogKind.SYSTEM,
        )

        is GameEvent.ObjectiveCompleted -> {
            val label = objectiveLabel(event.objectiveId) ?: event.objectiveId
            LogLine("Objectif accompli : $label.", LogKind.OBJECTIVE)
        }

        is GameEvent.GameEnded -> LogLine(
            when (event.outcome) {
                BattleOutcome.VICTORY -> "Victoire."
                BattleOutcome.DEFEAT -> "Défaite."
            },
            LogKind.SYSTEM,
        )
    }

    private fun formatAttack(event: GameEvent.AttackResolved): LogLine {
        val attacker = unit(event.attackerId)
        val target = event.targetUnitId?.let { unit(it) } ?: "structure ${hexLabel(event.targetHex)}"
        val prefix = when {
            event.isRiposte -> "Riposte"
            event.isReaction -> "Réaction"
            else -> "Attaque"
        }
        val modifiers = buildList {
            if (event.cover > 0) add("couvert ${event.cover}")
            if (event.reduction > 0) add("réduction ${event.reduction}")
            if (event.armorApplied > 0) add("armure ${event.armorApplied}")
        }
        val modifierText = if (modifiers.isEmpty()) "" else " [${modifiers.joinToString(", ")}]"
        val damageText = if (event.totalDamage <= 0) {
            "aucun dégât"
        } else {
            "${event.totalDamage} dégât${if (event.totalDamage > 1) "s" else ""}"
        }
        val detail = if (event.shieldAbsorbed > 0) {
            " (bouclier ${event.shieldAbsorbed}, PV ${event.hpLost})"
        } else {
            ""
        }
        val destroyed = if (event.targetDestroyed) " Cible détruite." else ""
        val text = "$prefix : $attacker → $target avec ${event.sourceName} (puissance ${event.power}) : " +
            "$damageText$detail$modifierText.$destroyed"
        return LogLine(
            text,
            if (event.targetDestroyed) LogKind.DESTRUCTION else LogKind.ATTACK,
        )
    }
}
