package io.github.superjojo79.initiative.engine.ai

import io.github.superjojo79.initiative.engine.catalog.Catalog
import io.github.superjojo79.initiative.engine.model.Action
import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.engine.model.PendingDecision
import io.github.superjojo79.initiative.engine.model.ReactionOption

/**
 * Intelligence artificielle d'un camp. L'IA ne modifie jamais l'état : elle choisit une action légale
 * (ou une réaction) que l'appelant applique ensuite via `Rules.apply`.
 */
interface Ai {
    /** Choisit l'action suivante du camp actif (`state.activeSide`), y compris le choix de l'unité à activer. */
    fun chooseAction(state: BattleState, catalog: Catalog): Action

    /** Choisit une réaction dans la fenêtre [pending] (camp `pending.side`), ou null pour laisser passer. */
    fun chooseReaction(state: BattleState, pending: PendingDecision, catalog: Catalog): ReactionOption?
}

/** Niveau de difficulté de l'IA. */
enum class AiDifficulty { RECRUIT, VETERAN, ELITE }

/** Fabrique d'IA. Implémentée par le paquet `ai`. */
object AiFactory {
    fun create(difficulty: AiDifficulty): Ai = when (difficulty) {
        AiDifficulty.RECRUIT -> RecruitAi()
        AiDifficulty.VETERAN -> VeteranAi()
        AiDifficulty.ELITE -> EliteAi()
    }
}
