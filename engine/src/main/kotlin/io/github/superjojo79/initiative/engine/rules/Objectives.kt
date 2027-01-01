package io.github.superjojo79.initiative.engine.rules

import io.github.superjojo79.initiative.engine.model.BattleOutcome
import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.engine.model.Console
import io.github.superjojo79.initiative.engine.model.GameEvent
import io.github.superjojo79.initiative.engine.model.ObjectiveDef
import io.github.superjojo79.initiative.engine.model.ObjectiveProgress
import io.github.superjojo79.initiative.engine.model.Side

/**
 * Évaluation des objectifs de mission et de la fin de partie.
 *
 * Choix d'interprétation :
 * - `Survive(n)` et `ProtectFeature(rounds = n)` sont accomplis quand la manche `n` est terminée
 *   (l'évaluation de fin de manche a lieu après l'incrément de `round`, soit `round > n`) ; leur
 *   compteur affiche les manches réellement terminées (`round - 1`, la manche en cours n'étant
 *   jamais comptée) : 0/N au départ, N/N à la réussite ;
 * - `KillArchetype` compte les destructions d'unités portant le tag `"arch:<archetypeId>"` via des
 *   marqueurs `"killarch:<archetypeId>:<unitId>"` ajoutés à `completedObjectives` (en plus du
 *   marqueur contractuel `"killed:<unitId>"`), et exige qu'aucune unité vivante de l'archétype ne
 *   subsiste ;
 * - la défaite (aucune unité PLAYER vivante, perte de l'unité porteuse d'un tag exigé par un
 *   objectif, ou disparition de l'élément protégé par un `ProtectFeature` non encore accompli) est
 *   prioritaire sur la victoire.
 */
internal object Objectives {

    private fun featureWithTagExists(state: BattleState, tag: String): Boolean =
        state.battlefield.tiles.values.any { it.feature?.tag == tag }

    private fun killedArchetypeCount(state: BattleState, archetypeId: String): Int =
        state.completedObjectives.count { it.startsWith("killarch:$archetypeId:") }

    /**
     * Manches réellement terminées, plafonnées à [cap]. `round` vaut 1 pendant la première manche :
     * la manche en cours n'est jamais comptée.
     */
    private fun completedRounds(state: BattleState, cap: Int): Int =
        (state.round - 1).coerceIn(0, cap)

    /** Vrai si l'objectif est accompli dans l'état [state]. */
    fun isDone(state: BattleState, objective: ObjectiveDef): Boolean = when (objective) {
        is ObjectiveDef.EliminateAll -> state.units.values.none { it.alive && it.side == Side.ENEMY }
        is ObjectiveDef.Survive -> state.round > objective.rounds
        is ObjectiveDef.ReachZone -> state.units.values.any { u ->
            u.alive && u.side == Side.PLAYER &&
                (objective.unitTag == null || objective.unitTag in u.tags) &&
                u.pos in objective.hexes
        }
        is ObjectiveDef.DestroyFeature -> !featureWithTagExists(state, objective.featureTag)
        is ObjectiveDef.HackConsole -> state.battlefield.tiles.values.any { tile ->
            val feature = tile.feature
            feature is Console && feature.tag == objective.featureTag && feature.used
        }
        is ObjectiveDef.ProtectFeature ->
            state.round > objective.rounds && featureWithTagExists(state, objective.featureTag)
        is ObjectiveDef.KillArchetype -> {
            val alive = state.units.values.any { it.alive && "arch:${objective.archetypeId}" in it.tags }
            !alive && killedArchetypeCount(state, objective.archetypeId) >= objective.count
        }
    }

    private fun progressFor(state: BattleState, objective: ObjectiveDef, computedDone: Boolean): ObjectiveProgress {
        val done = computedDone || objective.id in state.completedObjectives
        val current: Int
        val target: Int
        when (objective) {
            is ObjectiveDef.EliminateAll -> {
                current = state.units.values.count { it.alive && it.side == Side.ENEMY }
                target = 0
            }
            is ObjectiveDef.Survive -> {
                current = if (done) objective.rounds else completedRounds(state, objective.rounds)
                target = objective.rounds
            }
            is ObjectiveDef.ReachZone -> {
                current = if (computedDone) 1 else 0
                target = 1
            }
            is ObjectiveDef.DestroyFeature -> {
                current = if (featureWithTagExists(state, objective.featureTag)) 0 else 1
                target = 1
            }
            is ObjectiveDef.HackConsole -> {
                current = if (computedDone) 1 else 0
                target = 1
            }
            is ObjectiveDef.ProtectFeature -> {
                current = when {
                    done -> objective.rounds
                    !featureWithTagExists(state, objective.featureTag) -> 0
                    else -> completedRounds(state, objective.rounds)
                }
                target = objective.rounds
            }
            is ObjectiveDef.KillArchetype -> {
                current = killedArchetypeCount(state, objective.archetypeId).coerceAtMost(objective.count)
                target = objective.count
            }
        }
        return ObjectiveProgress(objective.id, objective.label, current, target, done)
    }

    /** Avancement de chaque objectif (pour l'affichage). */
    fun progress(state: BattleState): List<ObjectiveProgress> =
        state.objectives.map { objective ->
            progressFor(state, objective, isDone(state, objective))
        }

    /** Évalue les objectifs, émet les événements de complétion et de fin de partie. */
    fun evaluate(ctx: RuleContext) {
        if (ctx.state.outcome != null) return
        val initial = ctx.state
        for (objective in initial.objectives) {
            if (objective.id in ctx.state.completedObjectives) continue
            if (isDone(ctx.state, objective)) {
                ctx.state = ctx.state.copy(completedObjectives = ctx.state.completedObjectives + objective.id)
                ctx.emit(GameEvent.ObjectiveCompleted(objective.id))
            }
        }
        val state = ctx.state
        val anyPlayer = state.units.values.any { it.alive && it.side == Side.PLAYER }
        val tagLost = state.objectives.any { objective ->
            objective is ObjectiveDef.ReachZone && objective.unitTag != null &&
                !state.hasTag(objective.unitTag, Side.PLAYER)
        }
        // Un élément protégé détruit avant l'accomplissement de l'objectif scelle la défaite,
        // même si des unités du joueur survivent.
        val featureLost = state.objectives.any { objective ->
            objective is ObjectiveDef.ProtectFeature &&
                objective.id !in state.completedObjectives &&
                !featureWithTagExists(state, objective.featureTag)
        }
        val allDone = state.objectives.isNotEmpty() && state.objectives.all { it.id in state.completedObjectives }
        if (!anyPlayer || tagLost || featureLost) {
            endGame(ctx, BattleOutcome.DEFEAT)
        } else if (allDone) {
            endGame(ctx, BattleOutcome.VICTORY)
        }
    }

    private fun endGame(ctx: RuleContext, outcome: BattleOutcome) {
        ctx.state = ctx.state.copy(
            pending = null,
            outcome = outcome,
            activeUnitId = null,
        )
        ctx.emit(GameEvent.GameEnded(outcome))
    }
}
