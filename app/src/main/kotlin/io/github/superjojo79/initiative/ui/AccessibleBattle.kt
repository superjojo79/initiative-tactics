package io.github.superjojo79.initiative.ui

import io.github.superjojo79.initiative.engine.catalog.Catalog
import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.engine.model.Hex
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.model.UnitState

/** Nature d'un choix proposé dans le panneau de sélection accessible. */
enum class AccessibleChoiceKind { UNIT, DESTINATION, ATTACK, ABILITY, INTERACT }

/** Choix d'unité activable, avec son état sélectionné pour la sémantique Compose. */
data class AccessibleUnitChoice(
    val unitId: Int,
    val label: String,
    val selected: Boolean,
)

/** Choix portant sur une case hexagonale (destination, cible ou élément interactif). */
data class AccessibleHexChoice(
    val kind: AccessibleChoiceKind,
    val hex: Hex,
    val label: String,
)

/** Ordonne les cases de la carte de haut en bas, puis de gauche à droite (lecture au lecteur d'écran). */
fun sortedForAccessibility(hexes: Set<Hex>): List<Hex> =
    hexes.sortedWith(compareBy<Hex>({ it.toOffset().row }, { it.toOffset().col }))

/** Libellé vocal d'une unité activable (nom, points de vie, points d'action). */
fun accessibleUnitLabel(unit: UnitState, catalog: Catalog): String = buildString {
    append("Activer ${unit.displayName(catalog)}")
    append(" — PV ${unit.hp}/${unit.maxHp}")
    append(" · PA ${unit.pa}/${unit.maxPa}")
    if ("chef" in unit.tags) append(" · chef d'escouade")
}

/** Libellé vocal d'une destination : coordonnée, terrain, hauteur et élément éventuel. */
fun accessibleDestinationLabel(state: BattleState, hex: Hex): String {
    val tile = state.battlefield.tile(hex)
    val terrain = tile?.terrain?.label() ?: "Terrain inconnu"
    val details = buildList {
        if (tile != null && tile.elevation > 0) add("hauteur ${tile.elevation}")
        tile?.feature?.let { add(it.type.label()) }
    }
    val suffix = if (details.isEmpty()) "" else " · ${details.joinToString(" · ")}"
    return "Aller en ${hexLabel(hex)} — $terrain$suffix"
}

/** Décrit la cible d'une attaque, d'une aptitude ou d'une interaction. */
private fun accessibleTargetLabel(state: BattleState, hex: Hex, catalog: Catalog): String {
    val unit = state.unitAt(hex)
    val name = targetNameAt(state, hex, catalog)
    return if (unit != null) "$name (PV ${unit.hp}/${unit.maxHp})" else name
}

/** Liste ordonnée des unités que le joueur peut activer. */
fun accessibleUnitChoices(
    state: BattleState,
    highlights: BattleHighlights,
    selectedUnitId: Int?,
    catalog: Catalog,
): List<AccessibleUnitChoice> = highlights.activatableUnitIds.mapNotNull { id ->
    val unit = state.units[id]?.takeIf { it.alive } ?: return@mapNotNull null
    AccessibleUnitChoice(
        unitId = id,
        label = accessibleUnitLabel(unit, catalog),
        selected = selectedUnitId == id,
    )
}

/** Liste ordonnée des destinations accessibles à l'unité sélectionnée ou active. */
fun accessibleDestinationChoices(
    state: BattleState,
    highlights: BattleHighlights,
): List<AccessibleHexChoice> = sortedForAccessibility(highlights.reachable).map { hex ->
    AccessibleHexChoice(AccessibleChoiceKind.DESTINATION, hex, accessibleDestinationLabel(state, hex))
}

/** Liste ordonnée des cibles d'attaque valides. */
fun accessibleAttackChoices(
    state: BattleState,
    highlights: BattleHighlights,
    catalog: Catalog,
): List<AccessibleHexChoice> = sortedForAccessibility(highlights.attackTargets).map { hex ->
    AccessibleHexChoice(
        kind = AccessibleChoiceKind.ATTACK,
        hex = hex,
        label = "Attaquer ${accessibleTargetLabel(state, hex, catalog)} en ${hexLabel(hex)}",
    )
}

/** Liste ordonnée des cibles valides pour l'aptitude en cours de ciblage. */
fun accessibleAbilityChoices(
    state: BattleState,
    highlights: BattleHighlights,
    catalog: Catalog,
    abilityId: String,
): List<AccessibleHexChoice> {
    val abilityName = catalog.abilities[abilityId]?.name?.fr ?: abilityId
    return sortedForAccessibility(highlights.abilityTargets).map { hex ->
        AccessibleHexChoice(
            kind = AccessibleChoiceKind.ABILITY,
            hex = hex,
            label = "Cibler ${accessibleTargetLabel(state, hex, catalog)} en ${hexLabel(hex)} avec « $abilityName »",
        )
    }
}

/** Liste ordonnée des éléments avec lesquels l'unité peut interagir. */
fun accessibleInteractChoices(
    state: BattleState,
    highlights: BattleHighlights,
    catalog: Catalog,
): List<AccessibleHexChoice> = sortedForAccessibility(highlights.interactTargets).map { hex ->
    AccessibleHexChoice(
        kind = AccessibleChoiceKind.INTERACT,
        hex = hex,
        label = "Interagir avec ${accessibleTargetLabel(state, hex, catalog)} en ${hexLabel(hex)}",
    )
}

/** Nombre de choix actuellement proposés dans le panneau accessible (pour le libellé du bouton). */
fun accessibleChoiceCount(
    state: BattleState,
    ui: BattleUiState,
    highlights: BattleHighlights,
): Int {
    var count = 0
    if (state.activeUnitId == null) count += highlights.activatableUnitIds.size
    val unitId = state.activeUnitId ?: ui.selectedUnitId
    if (unitId == null) return count
    return when {
        ui.selectedAbilityId != null -> count + highlights.abilityTargets.size
        ui.interactMode -> count + highlights.interactTargets.size
        else -> count +
            highlights.reachable.size +
            highlights.attackTargets.size +
            (if (highlights.interactTargets.isNotEmpty()) 1 else 0)
    }
}

private fun plural(count: Int): String = if (count > 1) "s" else ""

/**
 * Résumé vocal de la carte de bataille : manche, tour, unité active ou sélectionnée, mode de
 * ciblage et nombre de choix valides. Utilisé comme description sémantique de la carte Canvas.
 */
fun battleMapSummary(
    state: BattleState,
    ui: BattleUiState,
    highlights: BattleHighlights,
    catalog: Catalog,
): String {
    val parts = ArrayList<String>()
    parts += "Carte de bataille hexagonale."
    parts += "Manche ${state.round}."
    val pending = state.pending
    val turn = when {
        state.outcome != null -> "Bataille terminée."
        state.activeSide == Side.PLAYER -> "Tour du joueur."
        else -> "Tour de l'adversaire."
    }
    parts += turn
    if (pending != null && state.outcome == null) {
        parts += if (pending.side == Side.PLAYER) {
            "Fenêtre de réaction ouverte."
        } else {
            "L'adversaire envisage une réaction."
        }
    }

    val activeUnit = state.activeUnitId?.let { state.units[it] }?.takeIf { it.alive }
    if (activeUnit != null) {
        parts += "Unité active : ${activeUnit.displayName(catalog)}."
    }
    val selectedUnit = ui.selectedUnitId?.let { state.units[it] }?.takeIf { it.alive && it.id != activeUnit?.id }
    if (selectedUnit != null) {
        parts += "Unité sélectionnée : ${selectedUnit.displayName(catalog)}."
    }

    if (ui.pendingConfirm != null) {
        parts += "Action en attente de confirmation."
    }
    val abilityId = ui.selectedAbilityId
    when {
        abilityId != null -> {
            val abilityName = catalog.abilities[abilityId]?.name?.fr ?: abilityId
            val count = highlights.abilityTargets.size
            parts += "Aptitude en cours de ciblage : $abilityName, $count cible${plural(count)}."
        }
        ui.interactMode -> {
            val count = highlights.interactTargets.size
            parts += "Mode interaction : $count élément${plural(count)} à cibler."
        }
        else -> {
            val activatable = highlights.activatableUnitIds.size
            if (activatable > 0) parts += "$activatable unité${plural(activatable)} à activer."
            val destinations = highlights.reachable.size
            if (destinations > 0) parts += "$destinations destination${plural(destinations)} accessible${plural(destinations)}."
            val attacks = highlights.attackTargets.size
            if (attacks > 0) parts += "$attacks cible${plural(attacks)} d'attaque."
            val interactions = highlights.interactTargets.size
            if (interactions > 0 && ui.pendingConfirm == null) {
                parts += "$interactions élément${plural(interactions)} disponible${plural(interactions)} pour interagir."
            }
        }
    }
    if (state.outcome == null) {
        parts += "Utilisez le bouton Panneau accessible pour choisir une unité, une destination ou une cible."
    }
    return parts.joinToString(" ")
}
