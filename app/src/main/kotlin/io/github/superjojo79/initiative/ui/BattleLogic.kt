package io.github.superjojo79.initiative.ui

import io.github.superjojo79.initiative.engine.catalog.ArchetypeDef
import io.github.superjojo79.initiative.engine.catalog.Catalog
import io.github.superjojo79.initiative.engine.model.Action
import io.github.superjojo79.initiative.engine.model.AttackPreview
import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.engine.model.Hex
import io.github.superjojo79.initiative.engine.model.PendingDecision
import io.github.superjojo79.initiative.engine.model.ReactionOption
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.rules.Rules

/** État d'interface de l'écran de bataille (indépendant de l'état moteur). */
data class BattleUiState(
    /** Unité sélectionnée par le joueur (ou unité active). */
    val selectedUnitId: Int? = null,
    /** Aptitude en cours de ciblage, ou null. */
    val selectedAbilityId: String? = null,
    /** Mode « choisir un élément avec lequel interagir ». */
    val interactMode: Boolean = false,
    /** Action en attente de confirmation (attaque ou aptitude). */
    val pendingConfirm: PendingConfirmation? = null,
    /** Panneau journal ouvert. */
    val showLog: Boolean = false,
)

/** Action préparée mais pas encore confirmée par le joueur. */
sealed interface PendingConfirmation {
    val action: Action
    val targetHex: Hex

    data class Attack(
        val attackAction: Action.Attack,
        override val targetHex: Hex,
        val preview: AttackPreview?,
        val targetName: String,
    ) : PendingConfirmation {
        override val action: Action get() = attackAction
    }

    data class Ability(
        val abilityAction: Action.UseAbility,
        override val targetHex: Hex,
        val abilityName: String,
        val targetName: String,
        val description: String,
    ) : PendingConfirmation {
        override val action: Action get() = abilityAction
    }
}

/** Surlignages courants de la carte, dérivés des fonctions d'aide de [Rules]. */
data class BattleHighlights(
    val reachable: Set<Hex> = emptySet(),
    val attackTargets: Set<Hex> = emptySet(),
    val abilityTargets: Set<Hex> = emptySet(),
    val interactTargets: Set<Hex> = emptySet(),
    val activatableUnitIds: List<Int> = emptyList(),
)

/** Décision pure prise après un toucher d'hexagone. */
sealed interface TapDecision {
    data class Apply(val action: Action) : TapDecision
    data class SelectUnit(val unitId: Int) : TapDecision
    data class Confirm(val pending: PendingConfirmation) : TapDecision
    data object Deselect : TapDecision
    data object Ignore : TapDecision
}

/** Silhouette dessinée pour une unité, dérivée de son archétype. */
enum class UnitSilhouette { BOSS, SHIELD, HEAVY, SCOUT, MELEE, RANGED }

/** Choisit la silhouette d'un archétype (jamais null : repli sur un cercle). */
fun silhouetteOf(archetype: ArchetypeDef?): UnitSilhouette {
    if (archetype == null) return UnitSilhouette.RANGED
    if (archetype.boss) return UnitSilhouette.BOSS
    if (archetype.shield > 0) return UnitSilhouette.SHIELD
    if (archetype.armor >= 2 || archetype.maxHp >= 15) return UnitSilhouette.HEAVY
    if (archetype.weapon.maxRange <= 1) return UnitSilhouette.MELEE
    if (archetype.move >= 4) return UnitSilhouette.SCOUT
    return UnitSilhouette.RANGED
}

private inline fun <T> safe(block: () -> T): T? = try {
    block()
} catch (e: Exception) {
    null
}

/**
 * Parmi les cases [moveHexes], ne garde que celles qui laissent à l'unité [unitId] au moins un
 * point d'action et une cible d'attaque après le déplacement simulé.
 *
 * Utilisé par le tutoriel à l'étape « Déplacez-vous » pour ne proposer que des cases permettant
 * d'enchaîner sur l'étape « Attaquez une cible ». Chaque case est testée en simulant
 * `Rules.apply(state, Action.Move(unitId, hex), catalog)` ; une case refusée par les règles, dont
 * la simulation échoue ou qui ne laisse aucune cible est écartée. Ne lève jamais.
 */
fun movesWithAttackFollowUp(
    state: BattleState,
    unitId: Int,
    catalog: Catalog,
    moveHexes: Set<Hex>,
): Set<Hex> {
    if (moveHexes.isEmpty()) return emptySet()
    val result = LinkedHashSet<Hex>()
    for (hex in moveHexes) {
        val res = safe { Rules.apply(state, Action.Move(unitId, hex), catalog) } ?: continue
        val next = res.state ?: continue
        if (res.error != null) continue
        val pa = safe { Rules.paAvailable(next, unitId) } ?: 0
        if (pa < 1) continue
        val targets = safe { Rules.attackTargets(next, unitId) } ?: continue
        if (targets.isNotEmpty()) result.add(hex)
    }
    return result
}

/**
 * Recalcule les surlignages à partir de l'état moteur courant. Ne lève jamais.
 *
 * @param tutorialStep étape courante du coach de tutoriel (`null` hors tutoriel ou pour un
 *   comportement standard). À l'étape [TutorialStep.MOVE], les cases bleues sont restreintes à
 *   celles qui laissent une attaque possible ensuite ([movesWithAttackFollowUp]), avec repli sur
 *   toutes les cases atteignables si aucune ne convient. À l'étape [TutorialStep.ATTACK], aucune
 *   case bleue n'est affichée : seules les cibles rouges restent tactiles.
 */
fun computeHighlights(
    state: BattleState,
    ui: BattleUiState,
    catalog: Catalog,
    tutorialStep: TutorialStep? = null,
): BattleHighlights {
    if (state.outcome != null || state.pending != null) return BattleHighlights()
    if (state.activeSide != Side.PLAYER) return BattleHighlights()

    val activatable = if (state.activeUnitId == null) {
        safe { Rules.activatableUnits(state, Side.PLAYER) } ?: emptyList()
    } else {
        emptyList()
    }

    val unitId = state.activeUnitId ?: ui.selectedUnitId
        ?: return BattleHighlights(activatableUnitIds = activatable)
    val unit = state.units[unitId]?.takeIf { it.alive }
        ?: return BattleHighlights(activatableUnitIds = activatable)
    val pa = safe { Rules.paAvailable(state, unitId) } ?: 0

    val abilityId = ui.selectedAbilityId
    if (abilityId != null) {
        val def = catalog.abilities[abilityId]
        val cooldown = unit.cooldowns[abilityId] ?: 0
        val cost = def?.costPa ?: 1
        val targets = if (def != null && cooldown <= 0 && pa >= cost) {
            (safe { Rules.abilityTargets(state, unitId, abilityId) } ?: emptyList()).toSet()
        } else {
            emptySet()
        }
        return BattleHighlights(
            abilityTargets = targets,
            interactTargets = if (pa >= 1) {
                (safe { Rules.interactTargets(state, unitId) } ?: emptyList()).toSet()
            } else {
                emptySet()
            },
            activatableUnitIds = activatable,
        )
    }

    if (pa < 1) return BattleHighlights(activatableUnitIds = activatable)

    val rawReachable = safe { Rules.movementRange(state, unitId) }?.keys ?: emptySet()
    val attacks = (safe { Rules.attackTargets(state, unitId) } ?: emptyList()).toSet()
    val interacts = (safe { Rules.interactTargets(state, unitId) } ?: emptyList()).toSet()
    val reachable = when (tutorialStep) {
        // Tutoriel, étape « Déplacez-vous » : uniquement les cases qui laissent une attaque
        // possible derrière ; garde-fou, si aucune ne convient, on garde toutes les cases bleues.
        TutorialStep.MOVE -> movesWithAttackFollowUp(state, unitId, catalog, rawReachable).ifEmpty { rawReachable }
        // Tutoriel, étape « Attaquez une cible » : plus de cases bleues, seules les cibles rouges restent.
        TutorialStep.ATTACK -> emptySet()
        else -> rawReachable
    }
    return BattleHighlights(
        reachable = reachable,
        attackTargets = attacks,
        interactTargets = interacts,
        activatableUnitIds = activatable,
    )
}

/** Nom lisible de la cible située sur [hex] (unité, élément ou case). */
fun targetNameAt(state: BattleState, hex: Hex, catalog: Catalog): String {
    val unit = state.unitAt(hex)
    if (unit != null) return unit.displayName(catalog)
    val feature = state.featureAt(hex)
    if (feature != null) return feature.type.label()
    return "Case ${hexLabel(hex)}"
}

/**
 * Décide de l'effet d'un toucher sur [hex] lorsque c'est au joueur d'agir.
 * Fonction pure : aucune mutation, aucune exception ; les lectures d'aide sont précalculées dans [highlights].
 */
fun decideHexTap(
    state: BattleState,
    ui: BattleUiState,
    highlights: BattleHighlights,
    hex: Hex,
    catalog: Catalog,
    targetName: (Hex) -> String = { "Case ${hexLabel(it)}" },
    preview: (Int, Hex) -> AttackPreview? = { _, _ -> null },
): TapDecision {
    if (state.outcome != null || state.pending != null) return TapDecision.Ignore
    if (state.activeSide != Side.PLAYER) return TapDecision.Ignore

    val unitAtHex = state.unitAt(hex)
    val canPickUnit = state.activeUnitId == null &&
        unitAtHex != null &&
        unitAtHex.side == Side.PLAYER &&
        unitAtHex.id in highlights.activatableUnitIds

    val actingId = state.activeUnitId ?: ui.selectedUnitId
    if (actingId == null) {
        return if (canPickUnit) {
            if (ui.selectedUnitId == unitAtHex.id) TapDecision.Deselect else TapDecision.SelectUnit(unitAtHex.id)
        } else {
            TapDecision.Ignore
        }
    }

    val abilityId = ui.selectedAbilityId
    if (abilityId != null) {
        if (hex in highlights.abilityTargets) {
            val def = catalog.abilities[abilityId]
            return TapDecision.Confirm(
                PendingConfirmation.Ability(
                    abilityAction = Action.UseAbility(actingId, abilityId, hex),
                    targetHex = hex,
                    abilityName = def?.name?.fr ?: abilityId,
                    targetName = targetName(hex),
                    description = def?.description?.fr ?: "",
                ),
            )
        }
        if (canPickUnit) {
            return if (ui.selectedUnitId == unitAtHex.id) TapDecision.Deselect else TapDecision.SelectUnit(unitAtHex.id)
        }
        return TapDecision.Ignore
    }

    if (ui.interactMode) {
        if (hex in highlights.interactTargets) {
            return TapDecision.Apply(Action.Interact(actingId, hex))
        }
        if (canPickUnit) {
            return if (ui.selectedUnitId == unitAtHex.id) TapDecision.Deselect else TapDecision.SelectUnit(unitAtHex.id)
        }
        return TapDecision.Ignore
    }

    if (hex in highlights.attackTargets) {
        return TapDecision.Confirm(
            PendingConfirmation.Attack(
                attackAction = Action.Attack(actingId, hex),
                targetHex = hex,
                preview = safe { preview(actingId, hex) },
                targetName = targetName(hex),
            ),
        )
    }
    if (hex in highlights.reachable) {
        return TapDecision.Apply(Action.Move(actingId, hex))
    }
    if (canPickUnit) {
        return if (ui.selectedUnitId == unitAtHex.id) TapDecision.Deselect else TapDecision.SelectUnit(unitAtHex.id)
    }
    return TapDecision.Ignore
}

/** Réinitialise la sélection d'interface après une action résolue. */
fun resetUiAfterAction(ui: BattleUiState, state: BattleState): BattleUiState {
    val nextSelected = if (state.activeSide == Side.PLAYER) state.activeUnitId else null
    return ui.copy(
        selectedUnitId = nextSelected,
        selectedAbilityId = null,
        interactMode = false,
        pendingConfirm = null,
    )
}

/** Lignes d'aperçu d'une attaque avant confirmation. */
fun previewLines(preview: AttackPreview?, targetName: String): List<String> {
    if (preview == null) {
        return listOf("Cible : $targetName", "Aperçu indisponible.")
    }
    val lines = mutableListOf<String>()
    lines += "Cible : $targetName"
    lines += "Dégâts : ${preview.totalDamage} (bouclier ${preview.shieldDamage}, PV ${preview.hpDamage})"
    lines += "Puissance ${preview.power} · Couvert ${preview.cover} · Réduction ${preview.reduction} · Armure ${preview.armor}"
    if (preview.targetMaxHp > 0) {
        lines += "PV après : ${preview.targetHpAfter} / ${preview.targetMaxHp}"
    }
    if (preview.lethal) {
        lines += "Élimination garantie"
    }
    return lines
}

/** Texte contextuel de la fenêtre de réaction. */
fun reactionWindowText(state: BattleState, pending: PendingDecision, catalog: Catalog): String {
    fun name(id: Int): String = state.units[id]?.displayName(catalog) ?: "Unité #$id"
    return when (pending) {
        is PendingDecision.AfterMove ->
            "« ${name(pending.movedUnitId)} » vient de se déplacer. Dépensez des points de réaction ou laissez passer."
        is PendingDecision.IncomingAttack -> {
            val attack = pending.attack
            val target = attack.targetUnitId?.let { name(it) } ?: "structure ${hexLabel(attack.targetHex)}"
            "« ${name(attack.attackerId)} » attaque « $target » (puissance ${attack.power}). Réagissez ou laissez l'attaque se résoudre."
        }
    }
}

/** Détail chiffré d'une option de réaction. */
fun reactionOptionDetails(option: ReactionOption): String {
    val parts = mutableListOf("Coût ${option.cost} pt${if (option.cost > 1) "s" else ""}")
    if (option.power > 0) parts += "Puissance ${option.power}"
    if (option.reduction > 0) parts += "Réduction ${option.reduction}"
    if (option.shieldGain > 0) parts += "Bouclier +${option.shieldGain}"
    if (option.rangeMax > 0) parts += "Portée ${option.rangeMax}"
    return parts.joinToString(" · ")
}
