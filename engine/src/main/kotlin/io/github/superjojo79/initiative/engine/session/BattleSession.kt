package io.github.superjojo79.initiative.engine.session

import io.github.superjojo79.initiative.engine.ai.Ai
import io.github.superjojo79.initiative.engine.ai.AiDifficulty
import io.github.superjojo79.initiative.engine.ai.AiFactory
import io.github.superjojo79.initiative.engine.catalog.Catalog
import io.github.superjojo79.initiative.engine.model.Action
import io.github.superjojo79.initiative.engine.model.ApplyResult
import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.engine.model.ReactionOption
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.rules.Rules

/**
 * Orchestre une bataille entre le joueur (camp PLAYER) et l'IA ([aiSide]) : applique les actions,
 * détermine à qui il revient de décider et enchaîne les décisions de l'IA.
 *
 * La session ne duplique aucune règle : toute validation et toute résolution passent par [Rules.apply].
 */
class BattleSession(
    val catalog: Catalog,
    initialState: BattleState,
    val aiSide: Side = Side.ENEMY,
    val difficulty: AiDifficulty = AiDifficulty.VETERAN,
) {
    private val ai: Ai = AiFactory.create(difficulty)

    /** État courant de la bataille. */
    var state: BattleState = initialState
        private set

    /** Applique une action (joueur ou IA) ; l'état n'est remplacé qu'en cas de succès. */
    fun apply(action: Action): ApplyResult {
        val result = Rules.apply(state, action, catalog)
        val next = result.state
        if (result.ok && next != null) {
            state = next
        }
        return result
    }

    /** Vrai si l'IA doit décider maintenant (fenêtre de réaction de son camp, ou son tour d'activation). */
    fun isAiTurn(): Boolean {
        if (state.outcome != null) return false
        val pending = state.pending
        if (pending != null) return pending.side == aiSide
        return state.activeSide == aiSide
    }

    /** Décision d'IA appliquée : action choisie et résultat moteur associé. */
    data class AiStep(val action: Action, val result: ApplyResult)

    /**
     * Joue une décision de l'IA. Renvoie null si ce n'est pas à l'IA de décider ou si elle n'a plus
     * rien à activer. Si l'IA propose une action illégale, une fin d'activation de secours garantit
     * que la partie progresse malgré tout.
     */
    fun stepAi(): ApplyResult? = stepAiWithAction()?.result

    /**
     * Variante de [stepAi] exposant l'action effectivement appliquée (utile pour enregistrer le
     * journal de rejeu d'un checkpoint). Renvoie null dans les mêmes cas que [stepAi].
     */
    fun stepAiWithAction(): AiStep? {
        if (!isAiTurn()) return null
        val pending = state.pending
        if (pending != null) {
            val choice = ai.chooseReaction(state, pending, catalog)
            val action = if (choice != null && choice in pending.options) {
                Action.React(choice.unitId, choice.type)
            } else {
                Action.DeclineReaction
            }
            return AiStep(action, apply(action))
        }

        // Tour d'activation de l'IA : sans unité active, il faut au moins une unité activable.
        if (state.activeUnitId == null && Rules.activatableUnits(state, aiSide).isEmpty()) return null

        val proposed = ai.chooseAction(state, catalog)
        val result = apply(proposed)
        if (result.ok) return AiStep(proposed, result)

        // Plan B : terminer l'activation en cours pour ne jamais bloquer la manche.
        val activeId = state.activeUnitId
        if (activeId != null) {
            val fallbackAction = Action.EndActivation(activeId)
            val fallback = apply(fallbackAction)
            if (fallback.ok) return AiStep(fallbackAction, fallback)
        } else {
            val candidate = Rules.activatableUnits(state, aiSide).firstOrNull()
            if (candidate != null) {
                val fallbackAction = Action.EndActivation(candidate)
                val fallback = apply(fallbackAction)
                if (fallback.ok) return AiStep(fallbackAction, fallback)
            }
        }
        return AiStep(proposed, result)
    }

    /**
     * Enchaîne les décisions de l'IA jusqu'à ce que le joueur doive agir ou que la partie soit finie.
     * Une borne de sécurité protège contre une boucle anormale (règles incohérentes).
     */
    fun runAi(): List<ApplyResult> {
        val results = mutableListOf<ApplyResult>()
        var guard = 0
        while (isAiTurn() && guard < MAX_AI_STEPS) {
            val step = stepAi() ?: break
            results += step
            if (!step.ok) break
            guard++
        }
        return results
    }

    /** Options proposées au joueur dans la fenêtre de réaction en cours (vide s'il n'y en a pas). */
    fun playerReactionOptions(): List<ReactionOption> {
        val pending = state.pending ?: return emptyList()
        return if (pending.side == aiSide) emptyList() else pending.options
    }

    /** Difficulté de l'IA de cette session. */
    fun aiDifficulty(): AiDifficulty = difficulty

    private companion object {
        /** Nombre maximal de décisions IA enchaînées par [runAi] (une manche complète en compte quelques dizaines). */
        const val MAX_AI_STEPS = 2000
    }
}
