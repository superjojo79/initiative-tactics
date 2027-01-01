package io.github.superjojo79.initiative.ui

import io.github.superjojo79.initiative.engine.battle.BattleFactory
import io.github.superjojo79.initiative.engine.catalog.Catalog
import io.github.superjojo79.initiative.engine.catalog.Catalogue
import io.github.superjojo79.initiative.engine.model.Action
import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.engine.model.Hex
import io.github.superjojo79.initiative.engine.model.PendingDecision
import io.github.superjojo79.initiative.engine.model.ReactionOption
import io.github.superjojo79.initiative.engine.model.ReactionType
import io.github.superjojo79.initiative.engine.model.Side
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Tests des libellés et des choix du panneau de sélection accessible (fonctions pures, sans
 * Compose). Les états sont de vrais états de la première mission du tutoriel.
 */
class AccessibleBattleTest {

    private val catalog: Catalog = Catalogue.jeu
    private val mission = catalog.missionsTriees().first()
    private val initial: BattleState = BattleFactory.mission(catalog, TutorialScenario.roster(), mission)
    private val start: BattleState =
        initial.copy(activeSide = Side.PLAYER, activeUnitId = null, pending = null, outcome = null)
    private val legionnaire = 1
    private val sapeur = 2
    private val eclaireur = 3

    @Test
    fun `tri des cases de haut en bas puis de gauche a droite`() {
        val sorted = sortedForAccessibility(setOf(Hex(0, 2), Hex(1, 0), Hex(-1, 1)))
        assertEquals(listOf(Hex(1, 0), Hex(-1, 1), Hex(0, 2)), sorted)
    }

    @Test
    fun `resume de carte annonce manche tour et unites activables`() {
        val ui = BattleUiState()
        val highlights = computeHighlights(start, ui, catalog)
        val summary = battleMapSummary(start, ui, highlights, catalog)

        assertTrue(summary.contains("Carte de bataille hexagonale."))
        assertTrue(summary.contains("Manche 1."))
        assertTrue(summary.contains("Tour du joueur."))
        assertTrue(summary.contains("3 unités à activer."))
        assertTrue(summary.contains("Panneau accessible"))
        assertEquals(3, accessibleChoiceCount(start, ui, highlights))
    }

    @Test
    fun `unites activables exposees avec nom PV PA et etat selectionne`() {
        val ui = BattleUiState(selectedUnitId = legionnaire)
        val highlights = computeHighlights(start, ui, catalog)
        val choices = accessibleUnitChoices(start, highlights, ui.selectedUnitId, catalog)

        assertEquals(setOf(legionnaire, sapeur, eclaireur), choices.map { it.unitId }.toSet())
        val selected = choices.single { it.selected }
        assertEquals(legionnaire, selected.unitId)
        assertTrue(choices.all { it.label.startsWith("Activer ") })
        assertTrue(choices.all { it.label.contains("PV ") && it.label.contains("PA ") })
        assertTrue(selected.label.contains(start.units.getValue(legionnaire).displayName(catalog)))
    }

    @Test
    fun `destinations accessibles ordonnees et libellees avec terrain`() {
        val ui = BattleUiState(selectedUnitId = legionnaire)
        val highlights = computeHighlights(start, ui, catalog, TutorialStep.MOVE)
        val choices = accessibleDestinationChoices(start, highlights)

        assertEquals(highlights.reachable.size, choices.size)
        assertEquals(sortedForAccessibility(highlights.reachable), choices.map { it.hex })
        assertEquals(6, choices.size)
        for (choice in choices) {
            assertEquals(AccessibleChoiceKind.DESTINATION, choice.kind)
            assertTrue(choice.label.startsWith("Aller en C"))
            val terrain = start.battlefield.tile(choice.hex)?.terrain?.label()
            assertTrue(terrain != null && choice.label.contains(terrain))
        }
        assertEquals(
            highlights.activatableUnitIds.size + choices.size + highlights.attackTargets.size,
            accessibleChoiceCount(start, ui, highlights),
        )
    }

    @Test
    fun `cibles d attaque libellees avec nom et PV`() {
        val ui = BattleUiState(selectedUnitId = legionnaire)
        val highlights = computeHighlights(start, ui, catalog, TutorialStep.MOVE)
        val choices = accessibleAttackChoices(start, highlights, catalog)

        assertTrue(choices.isNotEmpty(), "Garde-fou : le Légionnaire a des cibles d'attaque")
        assertEquals(sortedForAccessibility(highlights.attackTargets), choices.map { it.hex })
        for (choice in choices) {
            assertEquals(AccessibleChoiceKind.ATTACK, choice.kind)
            assertTrue(choice.label.startsWith("Attaquer "))
            assertTrue(choice.label.contains(" en C"))
            val unit = start.unitAt(choice.hex)
            if (unit != null) {
                assertTrue(choice.label.contains("PV ${unit.hp}/${unit.maxHp}"))
            }
        }
    }

    @Test
    fun `ciblage d aptitude et mode interaction`() {
        val abilityId = catalog.abilities.keys.sorted().first()
        val abilityName = catalog.abilities.getValue(abilityId).name.fr
        val abilityHighlights = BattleHighlights(abilityTargets = setOf(Hex(0, 2), Hex(-1, 1)))
        val abilityChoices = accessibleAbilityChoices(start, abilityHighlights, catalog, abilityId)
        assertEquals(listOf(Hex(-1, 1), Hex(0, 2)), abilityChoices.map { it.hex })
        assertTrue(abilityChoices.all { it.kind == AccessibleChoiceKind.ABILITY })
        assertTrue(abilityChoices.all { it.label.startsWith("Cibler ") && it.label.contains(abilityName) })

        val ui = BattleUiState(selectedUnitId = legionnaire, selectedAbilityId = abilityId)
        val abilitySummary = battleMapSummary(start, ui, abilityHighlights, catalog)
        assertTrue(abilitySummary.contains("Aptitude en cours de ciblage : $abilityName, 2 cibles."))
        assertTrue(abilitySummary.contains("Unité sélectionnée : ${start.units.getValue(legionnaire).displayName(catalog)}."))
        assertEquals(2, accessibleChoiceCount(start, ui, abilityHighlights))

        val interactHighlights = BattleHighlights(interactTargets = setOf(Hex(0, 2)))
        val interactChoices = accessibleInteractChoices(start, interactHighlights, catalog)
        assertEquals(1, interactChoices.size)
        assertEquals(AccessibleChoiceKind.INTERACT, interactChoices.single().kind)
        assertTrue(interactChoices.single().label.startsWith("Interagir avec "))
        assertTrue(interactChoices.single().label.contains(" en C"))
        val interactUi = BattleUiState(selectedUnitId = legionnaire, interactMode = true)
        val interactSummary = battleMapSummary(start, interactUi, interactHighlights, catalog)
        assertTrue(interactSummary.contains("Mode interaction : 1 élément à cibler."))
        assertEquals(1, accessibleChoiceCount(start, interactUi, interactHighlights))
    }

    @Test
    fun `resume signale confirmation en attente et fenetre de reaction`() {
        val confirmUi = BattleUiState(
            selectedUnitId = legionnaire,
            pendingConfirm = PendingConfirmation.Attack(
                attackAction = Action.Attack(legionnaire, Hex(0, 2)),
                targetHex = Hex(0, 2),
                preview = null,
                targetName = "Cible",
            ),
            selectedAbilityId = null,
        )
        val summary = battleMapSummary(start, confirmUi, BattleHighlights(), catalog)
        assertTrue(summary.contains("Action en attente de confirmation."))
        assertFalse(summary.contains("destination accessible"))

        val pending = PendingDecision.AfterMove(
            side = Side.PLAYER,
            movedUnitId = 4,
            options = listOf(ReactionOption(unitId = legionnaire, type = ReactionType.DODGE, cost = 1)),
        )
        val reactionState = start.copy(activeSide = Side.ENEMY, activeUnitId = null, pending = pending)
        val reactionSummary = battleMapSummary(reactionState, BattleUiState(), BattleHighlights(), catalog)
        assertTrue(reactionSummary.contains("Fenêtre de réaction ouverte."))
        assertTrue(reactionSummary.contains("Tour de l'adversaire."))
    }
}
