package io.github.superjojo79.initiative.engine.ai

import io.github.superjojo79.initiative.engine.catalog.Catalog
import io.github.superjojo79.initiative.engine.model.Action
import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.engine.model.PendingDecision
import io.github.superjojo79.initiative.engine.model.ReactionOption

/**
 * IA de niveau Vétéran : évaluation à un pli (dégâts, éliminations, couvert, élévation, sécurité,
 * poussée vers l'objectif) et réactions choisies par valeur (tir de garde, esquive, brouillage,
 * bouclier d'urgence, riposte).
 */
class VeteranAi : Ai {
    private val brain = TacticalBrain(elite = false)

    override fun chooseAction(state: BattleState, catalog: Catalog): Action = brain.chooseAction(state, catalog)

    override fun chooseReaction(state: BattleState, pending: PendingDecision, catalog: Catalog): ReactionOption? =
        brain.chooseReaction(state, pending, catalog)
}
