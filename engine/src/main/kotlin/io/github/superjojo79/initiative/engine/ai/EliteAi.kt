package io.github.superjojo79.initiative.engine.ai

import io.github.superjojo79.initiative.engine.catalog.Catalog
import io.github.superjojo79.initiative.engine.model.Action
import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.engine.model.PendingDecision
import io.github.superjojo79.initiative.engine.model.ReactionOption

/**
 * IA de niveau Élite : évaluation élargie avec anticipation des réactions adverses, danger à portée
 * de déplacement ennemie, priorisation des cibles (soutiens, unités blessées, objectifs), suivi des
 * objectifs de mission et économie de la réserve de réactions.
 */
class EliteAi : Ai {
    private val brain = TacticalBrain(elite = true)

    override fun chooseAction(state: BattleState, catalog: Catalog): Action = brain.chooseAction(state, catalog)

    override fun chooseReaction(state: BattleState, pending: PendingDecision, catalog: Catalog): ReactionOption? =
        brain.chooseReaction(state, pending, catalog)
}
