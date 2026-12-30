package io.github.superjojo79.initiative.engine.rules

import io.github.superjojo79.initiative.engine.catalog.AbilityDef
import io.github.superjojo79.initiative.engine.catalog.Catalog
import io.github.superjojo79.initiative.engine.catalog.Catalogue
import io.github.superjojo79.initiative.engine.model.Action
import io.github.superjojo79.initiative.engine.model.ApplyResult
import io.github.superjojo79.initiative.engine.model.AttackPreview
import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.engine.model.Bridge
import io.github.superjojo79.initiative.engine.model.Console
import io.github.superjojo79.initiative.engine.model.ConsoleEffect
import io.github.superjojo79.initiative.engine.model.GameEvent
import io.github.superjojo79.initiative.engine.model.Generator
import io.github.superjojo79.initiative.engine.model.Hex
import io.github.superjojo79.initiative.engine.model.ObjectiveProgress
import io.github.superjojo79.initiative.engine.model.PendingDecision
import io.github.superjojo79.initiative.engine.model.RuleConstants
import io.github.superjojo79.initiative.engine.model.RuleError
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.model.StatusType
import io.github.superjojo79.initiative.engine.model.TerrainType
import io.github.superjojo79.initiative.engine.model.Turret
import io.github.superjojo79.initiative.engine.model.UnitState
import io.github.superjojo79.initiative.engine.model.UnitTrait

/**
 * Façade publique des règles du jeu.
 *
 * Toutes les fonctions publiques sont pures : elles ne mutent jamais `state` et ne lèvent pas
 * d'exception pour une action invalide (rejet via [RuleError] ou valeur nulle).
 *
 * Ordre de résolution de [apply] (ARCHITECTURE.md § « Boucle de jeu et ordre de résolution ») :
 * garde partie finie / décision en attente, réactions, activation automatique (SUPPRESSED/STUNNED),
 * action, fin d'activation automatique, fin de manche, objectifs et fin de partie.
 *
 * Choix d'interprétation notables :
 * - une unité étourdie qui reçoit une action d'activation est consommée (statut retiré, activation
 *   sautée, camp suivant / fin de manche éventuelle) ; le résultat porte l'état après le saut et
 *   l'erreur `NOT_ENOUGH_PA` (l'état n'est pas nul, contrairement à un rejet ordinaire) ;
 * - `EndActivation` sur une unité non encore activée démarre puis termine son activation (repli
 *   utilisé par l'IA pour passer une unité étourdie ou sans action utile) ;
 * - une unité `SUPPRESSED` commence son activation avec 1 PA en moins ;
 * - les PA ne se rechargent qu'au début de l'activation suivante (pas d'action gratuite hors activation).
 */
object Rules {

    // ---------------------------------------------------------------------------------------------
    // API publique
    // ---------------------------------------------------------------------------------------------

    fun apply(state: BattleState, action: Action, catalog: Catalog): ApplyResult {
        if (state.outcome != null) return ApplyResult.rejected(RuleError.GAME_OVER)
        val pending = state.pending
        if (pending != null) {
            return when (action) {
                is Action.React -> applyReact(state, action, catalog)
                Action.DeclineReaction -> applyDecline(state, catalog)
                else -> ApplyResult.rejected(RuleError.REACTION_NOT_AVAILABLE)
            }
        }
        return when (action) {
            is Action.Move -> applyMove(state, action, catalog)
            is Action.Attack -> applyAttack(state, action, catalog)
            is Action.UseAbility -> applyUseAbility(state, action, catalog)
            is Action.Interact -> applyInteract(state, action, catalog)
            is Action.EndActivation -> applyEndActivation(state, action, catalog)
            is Action.React -> ApplyResult.rejected(RuleError.NO_PENDING_REACTION)
            Action.DeclineReaction -> ApplyResult.rejected(RuleError.NO_PENDING_REACTION)
        }
    }

    /** Hexagones atteignables en 1 PA de déplacement (coût de chemin le moins coûteux). */
    fun movementRange(state: BattleState, unitId: Int): Map<Hex, Int> {
        val unit = state.unit(unitId)?.takeIf { it.alive } ?: return emptyMap()
        return Movement.movementRange(state, unit)
    }

    /** Chemin le moins coûteux vers [destination] (bornes incluses), ou null si inaccessible. */
    fun pathTo(state: BattleState, unitId: Int, destination: Hex): List<Hex>? {
        val unit = state.unit(unitId)?.takeIf { it.alive } ?: return null
        return Movement.pathTo(state, unit, destination)
    }

    /** Cibles valides de l'action Attack (unités ennemies à portée/vue, structures destructibles). */
    fun attackTargets(state: BattleState, unitId: Int): List<Hex> {
        val attacker = state.unit(unitId)?.takeIf { it.alive } ?: return emptyList()
        return Combat.attackTargets(state, attacker)
    }

    /**
     * Cibles valides de l'aptitude [abilityId] pour cette unité.
     * Variante utilisant le catalogue global [Catalogue.jeu] (signature contractuelle).
     */
    fun abilityTargets(state: BattleState, unitId: Int, abilityId: String): List<Hex> =
        abilityTargets(state, unitId, abilityId, Catalogue.jeu)

    /** Variante de [abilityTargets] avec un catalogue explicite (tests, outils). */
    fun abilityTargets(state: BattleState, unitId: Int, abilityId: String, catalog: Catalog): List<Hex> {
        val unit = state.unit(unitId)?.takeIf { it.alive } ?: return emptyList()
        val ability = catalog.abilities[abilityId] ?: return emptyList()
        return Effects.abilityTargets(state, unit, ability, catalog)
    }

    /** Éléments interactifs adjacents utilisables par l'unité (consoles, tourelles à pirater). */
    fun interactTargets(state: BattleState, unitId: Int): List<Hex> {
        val unit = state.unit(unitId)?.takeIf { it.alive } ?: return emptyList()
        val result = ArrayList<Hex>()
        for (hex in unit.pos.neighbors()) {
            val feature = state.battlefield.tile(hex)?.feature ?: continue
            when (feature) {
                is Console -> if (!feature.used || feature.reusable) result.add(hex)
                is Turret -> if (feature.hp > 0 && feature.side != unit.side) result.add(hex)
                else -> {}
            }
        }
        return result.sortedWith(compareBy({ it.r }, { it.q }))
    }

    /** Unités du camp [side] qui peuvent encore être activées dans la manche (hors unité active). */
    fun activatableUnits(state: BattleState, side: Side): List<Int> =
        state.units.values
            .filter { it.alive && it.side == side && !it.activated && it.id != state.activeUnitId }
            .map { it.id }
            .sorted()

    /** PA dont disposerait l'unité si elle commençait son activation maintenant (ou PA restants si active). */
    fun paAvailable(state: BattleState, unitId: Int): Int {
        val unit = state.unit(unitId)?.takeIf { it.alive } ?: return 0
        if (state.activeUnitId == unitId) return unit.pa
        if (unit.activated) return 0
        return startPa(unit)
    }

    /** Vrai si l'unité peut encore réagir (vivante, non étourdie, quota de réactions non épuisé). */
    fun canReact(state: BattleState, unitId: Int): Boolean {
        val unit = state.unit(unitId)?.takeIf { it.alive } ?: return false
        return Reactions.canUnitReact(unit)
    }

    /** Aperçu des dégâts de l'action Attack sur [targetHex] (null si cible invalide). */
    fun previewAttack(state: BattleState, attackerId: Int, targetHex: Hex, catalog: Catalog): AttackPreview? =
        Combat.previewAttack(state, attackerId, targetHex, catalog)

    /** Avancement des objectifs de la mission. */
    fun objectives(state: BattleState): List<ObjectiveProgress> = Objectives.progress(state)

    // ---------------------------------------------------------------------------------------------
    // Activation
    // ---------------------------------------------------------------------------------------------

    private sealed interface BeginOutcome {
        data class Continue(val unit: UnitState) : BeginOutcome
        data class Reject(val error: RuleError) : BeginOutcome
        data class Skipped(val result: ApplyResult) : BeginOutcome
    }

    private fun startPa(unit: UnitState): Int {
        if (unit.status(StatusType.STUNNED) > 0) return 0
        var pa = unit.maxPa
        if (unit.status(StatusType.SUPPRESSED) > 0) pa -= 1
        return pa.coerceAtLeast(0)
    }

    private fun checkActivation(state: BattleState, unitId: Int): RuleError? {
        val unit = state.unit(unitId)?.takeIf { it.alive } ?: return RuleError.UNKNOWN_UNIT
        if (state.activeUnitId != null && state.activeUnitId != unitId) return RuleError.NOT_YOUR_ACTIVATION
        if (unit.side != state.activeSide) return RuleError.NOT_YOUR_ACTIVATION
        if (state.activeUnitId == null && unit.activated) return RuleError.ALREADY_ACTIVATED
        return null
    }

    /**
     * Démarre l'activation de [unitId] si nécessaire (déjà active → continue ; unité étourdie →
     * statut consommé et activation sautée).
     */
    private fun beginActivation(ctx: RuleContext, unitId: Int): BeginOutcome {
        val state = ctx.state
        val error = checkActivation(state, unitId)
        if (error != null) return BeginOutcome.Reject(error)
        val unit = state.units[unitId] ?: return BeginOutcome.Reject(RuleError.UNKNOWN_UNIT)
        if (state.activeUnitId == unitId) return BeginOutcome.Continue(unit)
        if (unit.status(StatusType.STUNNED) > 0) {
            ctx.emit(GameEvent.ActivationStarted(unitId))
            ctx.updateUnit(unit.copy(statuses = unit.statuses - StatusType.STUNNED, activated = true, pa = 0))
            ctx.emit(GameEvent.ActivationEnded(unitId))
            ctx.state = ctx.state.copy(activeUnitId = null)
            advanceAfterActivation(ctx)
            Objectives.evaluate(ctx)
            return BeginOutcome.Skipped(ApplyResult.success(ctx.state, ctx.events))
        }
        val updated = unit.copy(activated = true, pa = startPa(unit))
        ctx.updateUnit(updated)
        ctx.state = ctx.state.copy(activeUnitId = unitId)
        ctx.emit(GameEvent.ActivationStarted(unitId))
        return BeginOutcome.Continue(updated)
    }

    /** Transforme un échec de [beginActivation] en résultat (état conservé uniquement pour un saut STUNNED). */
    private fun beginFailure(outcome: BeginOutcome): ApplyResult = when (outcome) {
        is BeginOutcome.Reject -> ApplyResult.rejected(outcome.error)
        is BeginOutcome.Skipped -> {
            val skipped = outcome.result
            ApplyResult(state = skipped.state, events = skipped.events, error = RuleError.NOT_ENOUGH_PA)
        }
        is BeginOutcome.Continue -> ApplyResult.rejected(RuleError.INVALID_TARGET)
    }

    /** Termine l'activation de [unitId], émet `ActivationEnded` et fait avancer la manche. */
    private fun finishActivation(ctx: RuleContext, unitId: Int) {
        val unit = ctx.state.units[unitId]?.takeIf { it.alive }
        if (unit != null) ctx.updateUnit(unit.copy(pa = 0))
        ctx.state = ctx.state.copy(activeUnitId = null)
        ctx.emit(GameEvent.ActivationEnded(unitId))
        advanceAfterActivation(ctx)
    }

    /** Passe au camp adverse s'il a des unités activables, sinon relance le camp courant, sinon fin de manche. */
    private fun advanceAfterActivation(ctx: RuleContext) {
        val state = ctx.state
        val current = state.activeSide
        val opponent = current.opponent()
        if (activatableUnits(state, opponent).isNotEmpty()) {
            ctx.state = state.copy(activeSide = opponent)
            return
        }
        if (activatableUnits(state, current).isNotEmpty()) {
            ctx.state = state.copy(activeSide = current)
            return
        }
        endRound(ctx)
    }

    /**
     * Après résolution d'une action ou fermeture d'une fenêtre de réaction : termine l'activation
     * si l'unité active est morte ou n'a plus de PA.
     */
    private fun settleActivation(ctx: RuleContext) {
        val activeId = ctx.state.activeUnitId ?: return
        val active = ctx.unit(activeId)
        if (active == null) {
            ctx.state = ctx.state.copy(activeUnitId = null)
            ctx.emit(GameEvent.ActivationEnded(activeId))
            advanceAfterActivation(ctx)
        } else if (active.pa <= 0) {
            finishActivation(ctx, activeId)
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Actions d'activation
    // ---------------------------------------------------------------------------------------------

    private fun applyMove(state: BattleState, action: Action.Move, catalog: Catalog): ApplyResult {
        val ctx = RuleContext(catalog, state)
        val begin = beginActivation(ctx, action.unitId)
        if (begin !is BeginOutcome.Continue) return beginFailure(begin)
        val unit = ctx.unit(action.unitId) ?: return ApplyResult.rejected(RuleError.UNKNOWN_UNIT)
        if (unit.pa < 1) return ApplyResult.rejected(RuleError.NOT_ENOUGH_PA)
        if (action.destination == unit.pos) return ApplyResult.rejected(RuleError.INVALID_DESTINATION)
        val tile = ctx.state.battlefield.tile(action.destination)
            ?: return ApplyResult.rejected(RuleError.INVALID_DESTINATION)
        if (!Movement.canEnter(ctx.state, unit, action.destination)) {
            return ApplyResult.rejected(RuleError.INVALID_DESTINATION)
        }
        val path = Movement.pathTo(ctx.state, unit, action.destination)
            ?: return ApplyResult.rejected(RuleError.UNREACHABLE)
        val from = unit.pos
        ctx.updateUnit(unit.copy(pos = action.destination, pa = unit.pa - 1))
        ctx.emit(GameEvent.UnitMoved(unit.id, from, action.destination, path))
        if (!Effects.applyPlasmaOnTile(ctx, unit.id)) {
            settleActivation(ctx)
            Objectives.evaluate(ctx)
            return ApplyResult.success(ctx.state, ctx.events)
        }
        val decision = Reactions.afterMoveDecision(ctx.state, unit.id, catalog)
        if (decision != null) {
            ctx.state = ctx.state.copy(pending = decision)
            return ApplyResult.success(ctx.state, ctx.events)
        }
        settleActivation(ctx)
        Objectives.evaluate(ctx)
        return ApplyResult.success(ctx.state, ctx.events)
    }

    private fun applyAttack(state: BattleState, action: Action.Attack, catalog: Catalog): ApplyResult {
        val ctx = RuleContext(catalog, state)
        val begin = beginActivation(ctx, action.unitId)
        if (begin !is BeginOutcome.Continue) return beginFailure(begin)
        val unit = ctx.unit(action.unitId) ?: return ApplyResult.rejected(RuleError.UNKNOWN_UNIT)
        if (unit.pa < 1) return ApplyResult.rejected(RuleError.NOT_ENOUGH_PA)
        Combat.weaponTargetError(ctx.state, unit, action.targetHex)?.let { return ApplyResult.rejected(it) }
        ctx.updateUnit(unit.copy(pa = unit.pa - 1))
        val attacker = ctx.unit(action.unitId) ?: return ApplyResult.rejected(RuleError.UNKNOWN_UNIT)
        val attack = Combat.buildWeaponAttack(ctx.state, attacker, action.targetHex)
        val decision = Reactions.incomingDecision(ctx.state, attacker, attack, catalog)
        if (decision != null) {
            ctx.state = ctx.state.copy(pending = decision)
            return ApplyResult.success(ctx.state, ctx.events)
        }
        Combat.resolveAttack(ctx, attack, 0)
        settleActivation(ctx)
        Objectives.evaluate(ctx)
        return ApplyResult.success(ctx.state, ctx.events)
    }

    private fun applyUseAbility(state: BattleState, action: Action.UseAbility, catalog: Catalog): ApplyResult {
        val ctx = RuleContext(catalog, state)
        val begin = beginActivation(ctx, action.unitId)
        if (begin !is BeginOutcome.Continue) return beginFailure(begin)
        val unit = ctx.unit(action.unitId) ?: return ApplyResult.rejected(RuleError.UNKNOWN_UNIT)
        if (action.abilityId !in unit.abilityIds) return ApplyResult.rejected(RuleError.UNKNOWN_ABILITY)
        val ability: AbilityDef = catalog.abilities[action.abilityId]
            ?: return ApplyResult.rejected(RuleError.UNKNOWN_ABILITY)
        if (unit.pa < ability.costPa) return ApplyResult.rejected(RuleError.NOT_ENOUGH_PA)
        if ((unit.cooldowns[action.abilityId] ?: 0) > 0) return ApplyResult.rejected(RuleError.ON_COOLDOWN)
        Effects.targetError(ctx.state, unit, ability, action.targetHex, catalog)?.let {
            return ApplyResult.rejected(it)
        }
        var updated = unit.copy(pa = unit.pa - ability.costPa)
        if (ability.cooldown > 0) {
            updated = updated.copy(cooldowns = updated.cooldowns + (ability.id to ability.cooldown + 1))
        }
        ctx.updateUnit(updated)
        val pendingAttack = Effects.resolve(ctx, unit.id, ability, action.targetHex)
        if (pendingAttack != null) {
            val attacker = ctx.unit(unit.id)
            if (attacker != null) {
                val decision = Reactions.incomingDecision(ctx.state, attacker, pendingAttack, catalog)
                if (decision != null) {
                    ctx.state = ctx.state.copy(pending = decision)
                    return ApplyResult.success(ctx.state, ctx.events)
                }
                Combat.resolveAttack(ctx, pendingAttack, 0)
            }
        }
        settleActivation(ctx)
        Objectives.evaluate(ctx)
        return ApplyResult.success(ctx.state, ctx.events)
    }

    private fun applyInteract(state: BattleState, action: Action.Interact, catalog: Catalog): ApplyResult {
        val ctx = RuleContext(catalog, state)
        val begin = beginActivation(ctx, action.unitId)
        if (begin !is BeginOutcome.Continue) return beginFailure(begin)
        val unit = ctx.unit(action.unitId) ?: return ApplyResult.rejected(RuleError.UNKNOWN_UNIT)
        if (unit.pa < 1) return ApplyResult.rejected(RuleError.NOT_ENOUGH_PA)
        val tile = ctx.state.battlefield.tile(action.targetHex)
            ?: return ApplyResult.rejected(RuleError.NO_FEATURE)
        val feature = tile.feature ?: return ApplyResult.rejected(RuleError.NO_FEATURE)
        if (action.targetHex.distanceTo(unit.pos) != 1) {
            return ApplyResult.rejected(RuleError.INTERACTION_UNAVAILABLE)
        }
        when (feature) {
            is Console -> {
                if (feature.used && !feature.reusable) {
                    return ApplyResult.rejected(RuleError.INTERACTION_UNAVAILABLE)
                }
                ctx.updateUnit(unit.copy(pa = unit.pa - 1))
                applyConsole(ctx, ctx.unit(unit.id) ?: unit, action.targetHex, feature)
            }
            is Turret -> {
                if (feature.side == unit.side || feature.hp <= 0) {
                    return ApplyResult.rejected(RuleError.INTERACTION_UNAVAILABLE)
                }
                ctx.updateUnit(unit.copy(pa = unit.pa - 1))
                ctx.setFeature(action.targetHex, feature.copy(side = unit.side))
                ctx.emit(GameEvent.TurretCaptured(action.targetHex, feature.id, unit.side))
            }
            else -> return ApplyResult.rejected(RuleError.INTERACTION_UNAVAILABLE)
        }
        settleActivation(ctx)
        Objectives.evaluate(ctx)
        return ApplyResult.success(ctx.state, ctx.events)
    }

    private fun applyConsole(ctx: RuleContext, unit: UnitState, hex: Hex, console: Console) {
        when (console.effect) {
            ConsoleEffect.TOGGLE_BRIDGE -> {
                val bridges = ctx.state.battlefield.tiles.entries
                    .filter { (it.value.feature as? Bridge)?.group == console.group }
                if (bridges.isNotEmpty()) {
                    val currentlyActive = bridges.any { (it.value.feature as? Bridge)?.active == true }
                    val newActive = !currentlyActive
                    for ((bridgeHex, bridgeTile) in bridges) {
                        val bridge = bridgeTile.feature as? Bridge ?: continue
                        ctx.state = ctx.state.copy(
                            battlefield = ctx.state.battlefield.updateTile(bridgeHex) { it.copy(feature = bridge.copy(active = newActive)) },
                        )
                    }
                    ctx.emit(GameEvent.BridgeToggled(console.group, newActive))
                }
            }
            ConsoleEffect.CAPTURE_TURRET -> {
                val targetId = console.targetFeatureId
                val entry = ctx.state.battlefield.tiles.entries.firstOrNull { it.value.feature?.id == targetId }
                val turret = entry?.value?.feature as? Turret
                if (entry != null && turret != null) {
                    ctx.setFeature(entry.key, turret.copy(side = unit.side))
                    ctx.emit(GameEvent.TurretCaptured(entry.key, turret.id, unit.side))
                }
            }
            ConsoleEffect.DISABLE_GENERATOR -> {
                val targetId = console.targetFeatureId
                val entry = ctx.state.battlefield.tiles.entries.firstOrNull { it.value.feature?.id == targetId }
                val generator = entry?.value?.feature as? Generator
                if (entry != null && generator != null) {
                    ctx.setFeature(entry.key, generator.copy(active = false))
                    ctx.emit(GameEvent.GeneratorDisabled(entry.key, generator.id))
                }
            }
        }
        val current = ctx.state.battlefield.tile(hex)?.feature as? Console
        if (current != null) ctx.setFeature(hex, current.copy(used = true))
        ctx.emit(GameEvent.ConsoleUsed(hex, console.id))
    }

    private fun applyEndActivation(state: BattleState, action: Action.EndActivation, catalog: Catalog): ApplyResult {
        val ctx = RuleContext(catalog, state)
        val begin = beginActivation(ctx, action.unitId)
        return when (begin) {
            is BeginOutcome.Reject -> ApplyResult.rejected(begin.error)
            is BeginOutcome.Skipped -> {
                // Unité étourdie : l'activation a déjà été sautée et consommée.
                ApplyResult.success(ctx.state, ctx.events)
            }
            is BeginOutcome.Continue -> {
                finishActivation(ctx, action.unitId)
                Objectives.evaluate(ctx)
                ApplyResult.success(ctx.state, ctx.events)
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Réactions
    // ---------------------------------------------------------------------------------------------

    private fun applyDecline(state: BattleState, catalog: Catalog): ApplyResult {
        val pending = state.pending ?: return ApplyResult.rejected(RuleError.NO_PENDING_REACTION)
        val ctx = RuleContext(catalog, state)
        ctx.emit(GameEvent.ReactionDeclined(pending.side))
        when (pending) {
            is PendingDecision.AfterMove -> {}
            is PendingDecision.IncomingAttack -> Combat.resolveAttack(ctx, pending.attack, 0)
        }
        ctx.state = ctx.state.copy(pending = null)
        settleActivation(ctx)
        Objectives.evaluate(ctx)
        return ApplyResult.success(ctx.state, ctx.events)
    }

    private fun applyReact(state: BattleState, action: Action.React, catalog: Catalog): ApplyResult {
        val pending = state.pending ?: return ApplyResult.rejected(RuleError.NO_PENDING_REACTION)
        val reactor = state.units[action.unitId]?.takeIf { it.alive }
            ?: return ApplyResult.rejected(RuleError.UNKNOWN_UNIT)
        val option = pending.options.firstOrNull { it.unitId == action.unitId && it.type == action.type }
            ?: return ApplyResult.rejected(RuleError.REACTION_NOT_AVAILABLE)
        if (!Reactions.canUnitReact(reactor)) return ApplyResult.rejected(RuleError.REACTION_NOT_AVAILABLE)
        val pool = state.reactionPoints(pending.side)
        if (option.cost > pool) return ApplyResult.rejected(RuleError.REACTION_NOT_AVAILABLE)
        val ctx = RuleContext(catalog, state)
        ctx.state = ctx.state.copy(
            reactionPoints = ctx.state.reactionPoints + (pending.side to pool - option.cost),
        )
        ctx.updateUnit(reactor.copy(reactionsUsed = reactor.reactionsUsed + 1))
        ctx.addStats(reactor.id, 0, 0, reactions = 1)
        ctx.emit(GameEvent.ReactionUsed(reactor.id, option.type, option.cost))
        Reactions.resolveOption(ctx, pending, option)
        ctx.state = ctx.state.copy(pending = null)
        settleActivation(ctx)
        Objectives.evaluate(ctx)
        return ApplyResult.success(ctx.state, ctx.events)
    }

    // ---------------------------------------------------------------------------------------------
    // Fin de manche
    // ---------------------------------------------------------------------------------------------

    private fun endRound(ctx: RuleContext) {
        val oldRound = ctx.state.round
        ctx.emit(GameEvent.RoundEnded(oldRound))

        // Brûlures puis plasma.
        val burningIds = ctx.state.units.values
            .filter { it.alive && it.status(StatusType.BURNING) > 0 }
            .map { it.id }
            .sorted()
        for (id in burningIds) {
            if (ctx.unit(id) != null) ctx.applyHazard(id, RuleConstants.BURNING_DAMAGE, "burning", "Brûlure")
        }
        val plasmaIds = ctx.state.units.values.filter { it.alive }.map { it.id }.sorted()
        for (id in plasmaIds) {
            val u = ctx.unit(id) ?: continue
            if (u.hasTrait(UnitTrait.CLIMBER)) continue
            val tile = ctx.state.battlefield.tile(u.pos) ?: continue
            if (tile.terrain == TerrainType.PLASMA) {
                ctx.applyHazard(id, RuleConstants.PLASMA_DAMAGE, "plasma", "Plasma")
            }
        }

        fireTurrets(ctx)

        // Décrément des statuts et recharges, régénération des boucliers, réinitialisation.
        val survivors = ctx.state.units.values.filter { it.alive }.sortedBy { it.id }.toList()
        for (u in survivors) {
            val newStatuses = LinkedHashMap<StatusType, Int>()
            for ((type, duration) in u.statuses) {
                if (duration - 1 > 0) newStatuses[type] = duration - 1
            }
            val newCooldowns = LinkedHashMap<String, Int>()
            for ((abilityId, remaining) in u.cooldowns) {
                if (remaining - 1 > 0) newCooldowns[abilityId] = remaining - 1
            }
            val newShield = minOf(u.maxShield, u.shield + u.shieldRegen).coerceAtLeast(0)
            ctx.updateUnit(
                u.copy(
                    statuses = newStatuses,
                    cooldowns = newCooldowns,
                    shield = newShield,
                    activated = false,
                    reactionsUsed = 0,
                    pa = 0,
                ),
            )
        }

        val newRound = oldRound + 1
        val playerInit = ctx.state.unitsOf(Side.PLAYER).sumOf { it.initiative }
        val enemyInit = ctx.state.unitsOf(Side.ENEMY).sumOf { it.initiative }
        val newFirst = when {
            playerInit > enemyInit -> Side.PLAYER
            enemyInit > playerInit -> Side.ENEMY
            else -> ctx.state.firstSide.opponent()
        }
        var next = ctx.state.copy(
            round = newRound,
            firstSide = newFirst,
            activeSide = newFirst,
            activeUnitId = null,
            pending = null,
            reactionPoints = ctx.state.reactionMax,
        )
        if (activatableUnits(next, next.activeSide).isEmpty() &&
            activatableUnits(next, next.activeSide.opponent()).isNotEmpty()
        ) {
            next = next.copy(activeSide = next.activeSide.opponent())
        }
        ctx.state = next
        ctx.emit(GameEvent.RoundStarted(newRound, newFirst))
        for (side in listOf(Side.PLAYER, Side.ENEMY)) {
            ctx.emit(GameEvent.ReactionPoolRefilled(side, next.reactionCap(side)))
        }
    }

    private fun fireTurrets(ctx: RuleContext) {
        val turrets = ctx.state.battlefield.tiles.entries
            .mapNotNull { (hex, tile) ->
                val turret = tile.feature as? Turret
                if (turret != null && turret.active && turret.hp > 0) hex to turret else null
            }
            .sortedBy { it.second.id }
        val center = Hex.fromOffset(ctx.state.battlefield.width / 2, ctx.state.battlefield.height / 2)
        for ((turretHex, _) in turrets) {
            val state = ctx.state
            val turret = state.battlefield.tile(turretHex)?.feature as? Turret ?: continue
            if (!turret.active || turret.hp <= 0) continue
            val target = state.units.values
                .filter { u ->
                    u.alive && u.side != turret.side &&
                        u.pos.distanceTo(turretHex) <= turret.range &&
                        Visibility.hasLineOfSight(state, turretHex, u.pos)
                }
                .sortedWith(compareBy({ it.pos.distanceTo(turretHex) }, { it.pos.distanceTo(center) }, { it.id }))
                .firstOrNull() ?: continue
            val cover = Visibility.cover(state, turretHex, target.pos, target.side, arc = false)
            val amount = Combat.formula(
                basePower = turret.power,
                attackerSuppressed = false,
                attackerHigher = false,
                targetMarked = target.status(StatusType.MARKED) > 0,
                cover = cover,
                reduction = 0,
                armor = target.armor,
                piercing = false,
            )
            ctx.damageUnit(
                attackerId = null,
                target = target,
                amount = amount,
                sourceId = "turret:${turret.id}",
                sourceName = "Tourelle",
                power = turret.power,
                cover = cover,
                reduction = 0,
                armorApplied = target.armor,
            )
        }
    }
}
