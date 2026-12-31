package io.github.superjojo79.initiative.ui

import io.github.superjojo79.initiative.engine.battle.BattleFactory
import io.github.superjojo79.initiative.engine.catalog.Catalog
import io.github.superjojo79.initiative.engine.catalog.Catalogue
import io.github.superjojo79.initiative.engine.model.Action
import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.engine.model.Hex
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.rules.Rules
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Tests du filtrage pédagogique des cases de déplacement du tutoriel
 * ([movesWithAttackFollowUp] et [computeHighlights] avec `tutorialStep`).
 *
 * Les états de bataille sont de vrais états produits par [BattleFactory.mission] sur la première
 * mission du catalogue avec le trio du tutoriel : aucune fixture du moteur.
 */
class TutorialHighlightsTest {

    private val catalog: Catalog = Catalogue.jeu
    private val mission = catalog.missionsTriees().first()
    private val initial: BattleState = BattleFactory.mission(catalog, TutorialScenario.roster(), mission)

    /** État de départ du tour du joueur (aucune activation en cours, aucune décision en attente). */
    private val start: BattleState =
        initial.copy(activeSide = Side.PLAYER, activeUnitId = null, pending = null, outcome = null)

    // Unités joueur : ids 1 à 3 (Légionnaire, Sapeur, Éclaireur) ; adversaires : ids 4 à 6.
    private val legionnaire = 1
    private val sapeur = 2
    private val eclaireur = 3

    private fun rawReachable(state: BattleState, unitId: Int): Set<Hex> =
        Rules.movementRange(state, unitId).keys

    /** Vérifie que le déplacement simulé vers [hex] laisse bien des PA et au moins une cible. */
    private fun assertAttackFollowUpAvailable(state: BattleState, unitId: Int, hex: Hex) {
        val res = Rules.apply(state, Action.Move(unitId, hex), catalog)
        assertNull(res.error, "Déplacement simulé accepté vers $hex")
        val next = res.state
        assertTrue(next != null, "État simulé présent après déplacement vers $hex")
        assertTrue(
            Rules.paAvailable(next!!, unitId) >= 1,
            "Au moins 1 PA restant après déplacement vers $hex",
        )
        assertTrue(
            Rules.attackTargets(next, unitId).isNotEmpty(),
            "Au moins une cible d'attaque après déplacement vers $hex",
        )
    }

    @Test
    fun `legionnaire - seules les six cases qui laissent une attaque sont proposees`() {
        val raw = rawReachable(start, legionnaire)
        val good = movesWithAttackFollowUp(start, legionnaire, catalog, raw)

        val expectedGood = setOf(Hex(0, 2), Hex(1, 2), Hex(0, 3), Hex(1, 3), Hex(-1, 4), Hex(0, 4))
        val excluded = setOf(Hex(0, 0), Hex(1, 0), Hex(0, 1), Hex(1, 1))
        assertEquals(6, good.size)
        assertEquals(expectedGood, good)
        assertTrue(good.none { it in excluded }, "Les cases sans suite d'attaque sont écartées")
        assertEquals(excluded, raw - good)
        for (hex in good) assertAttackFollowUpAvailable(start, legionnaire, hex)
    }

    @Test
    fun `sapeur - neuf cases retenues et les sept mauvaises exclues`() {
        val raw = rawReachable(start, sapeur)
        val good = movesWithAttackFollowUp(start, sapeur, catalog, raw)

        val excluded = setOf(
            Hex(0, 0),
            Hex(1, 0),
            Hex(0, 1),
            Hex(1, 1),
            Hex(-2, 5),
            Hex(-3, 6),
            Hex(-2, 6),
        )
        assertEquals(9, good.size)
        assertTrue(raw.containsAll(excluded), "Les cases exclues font partie des cases atteignables")
        assertEquals(excluded, raw - good)
        for (hex in good) assertAttackFollowUpAvailable(start, sapeur, hex)
    }

    @Test
    fun `eclaireur - seules les cases sans suite d'attaque sont exclues`() {
        val raw = rawReachable(start, eclaireur)
        val good = movesWithAttackFollowUp(start, eclaireur, catalog, raw)

        val excluded = setOf(Hex(0, 1), Hex(1, 1))
        assertTrue(raw.containsAll(excluded), "Les cases exclues font partie des cases atteignables")
        assertEquals(excluded, raw - good)
        assertEquals(raw.size - excluded.size, good.size)
        for (hex in good) assertAttackFollowUpAvailable(start, eclaireur, hex)
    }

    @Test
    fun `movesWithAttackFollowUp ne leve jamais et renvoie vide pour une unite ou une case invalide`() {
        val raw = rawReachable(start, legionnaire)
        assertTrue(movesWithAttackFollowUp(start, 999, catalog, raw).isEmpty())
        assertTrue(movesWithAttackFollowUp(start, legionnaire, catalog, setOf(Hex(50, 50))).isEmpty())
        assertTrue(movesWithAttackFollowUp(start, legionnaire, catalog, emptySet()).isEmpty())
    }

    @Test
    fun `computeHighlights en etape MOVE ne surligne que des cases avec une attaque possible`() {
        for (unitId in listOf(legionnaire, sapeur, eclaireur)) {
            val raw = rawReachable(start, unitId)
            val ui = BattleUiState(selectedUnitId = unitId)
            val highlights = computeHighlights(start, ui, catalog, TutorialStep.MOVE)

            assertTrue(highlights.reachable.isNotEmpty(), "Garde-fou : au moins une case bleue (unité $unitId)")
            assertTrue(highlights.reachable.all { it in raw }, "Cases bleues incluses dans les cases atteignables")
            for (hex in raw) {
                val res = Rules.apply(start, Action.Move(unitId, hex), catalog)
                val next = res.state?.takeIf { res.error == null }
                val hasFollowUp = next != null &&
                    Rules.paAvailable(next, unitId) >= 1 &&
                    Rules.attackTargets(next, unitId).isNotEmpty()
                assertEquals(
                    hasFollowUp,
                    hex in highlights.reachable,
                    "Case $hex surlignée si et seulement si elle laisse une attaque possible (unité $unitId)",
                )
            }
            for (hex in highlights.reachable) assertAttackFollowUpAvailable(start, unitId, hex)
        }
    }

    @Test
    fun `computeHighlights en etape MOVE pour le legionnaire correspond aux six bonnes cases`() {
        val ui = BattleUiState(selectedUnitId = legionnaire)
        val highlights = computeHighlights(start, ui, catalog, TutorialStep.MOVE)

        val expectedGood = setOf(Hex(0, 2), Hex(1, 2), Hex(0, 3), Hex(1, 3), Hex(-1, 4), Hex(0, 4))
        assertEquals(expectedGood, highlights.reachable)
        assertTrue(highlights.reachable.none { it in setOf(Hex(0, 0), Hex(1, 0), Hex(0, 1), Hex(1, 1)) })
        assertTrue(highlights.attackTargets.isNotEmpty(), "Les cibles d'attaque restent inchangées")
        assertEquals(
            computeHighlights(start, ui, catalog).activatableUnitIds,
            highlights.activatableUnitIds,
            "Les unités activables restent inchangées",
        )
    }

    @Test
    fun `garde-fou - sans aucune cible a portee, toutes les cases atteignables restent bleues`() {
        // État synthétique : aucun adversaire et aucune structure destructible sur la carte.
        val noTargets = start.copy(
            units = start.units.filterValues { it.side == Side.PLAYER },
            battlefield = start.battlefield.copy(
                tiles = start.battlefield.tiles.mapValues { (_, tile) -> tile.copy(feature = null) },
            ),
        )
        val raw = rawReachable(noTargets, legionnaire)
        assertTrue(raw.isNotEmpty())
        assertTrue(
            movesWithAttackFollowUp(noTargets, legionnaire, catalog, raw).isEmpty(),
            "Aucune case ne laisse de cible d'attaque",
        )

        val highlights = computeHighlights(
            noTargets,
            BattleUiState(selectedUnitId = legionnaire),
            catalog,
            TutorialStep.MOVE,
        )
        assertEquals(raw, highlights.reachable)
        assertTrue(highlights.reachable.isNotEmpty(), "Le joueur n'est jamais sans case bleue")
    }

    @Test
    fun `computeHighlights en etape ATTACK masque les cases bleues et garde les cibles rouges`() {
        val res = Rules.apply(start, Action.Move(legionnaire, Hex(0, 2)), catalog)
        assertNull(res.error)
        val moved = res.state!!.copy(pending = null)
        assertEquals(Side.PLAYER, moved.activeSide)
        assertEquals(legionnaire, moved.activeUnitId)

        val highlights = computeHighlights(moved, BattleUiState(), catalog, TutorialStep.ATTACK)
        assertTrue(highlights.reachable.isEmpty(), "Plus aucune case bleue à l'étape Attaquez une cible")
        assertTrue(highlights.attackTargets.isNotEmpty(), "Les cibles d'attaque restent tactiles")

        // Hors étape ATTACK, les cases bleues réapparaissent pour la même position.
        val normal = computeHighlights(moved, BattleUiState(), catalog)
        assertTrue(normal.reachable.isNotEmpty())
        assertEquals(normal.attackTargets, highlights.attackTargets)

        // Toucher une ancienne case bleue ne déclenche aucun déplacement.
        assertEquals(
            TapDecision.Ignore,
            decideHexTap(moved, BattleUiState(), highlights, Hex(0, 2), catalog),
        )
        val oldBlue = setOf(Hex(1, 2), Hex(0, 3), Hex(1, 3), Hex(-1, 4), Hex(0, 4))
            .first { it !in highlights.attackTargets && moved.unitAt(it) == null }
        assertEquals(
            TapDecision.Ignore,
            decideHexTap(moved, BattleUiState(), highlights, oldBlue, catalog),
        )
        // Une cible rouge, elle, ouvre bien la confirmation d'attaque.
        val redTarget = highlights.attackTargets.first()
        assertTrue(
            decideHexTap(moved, BattleUiState(), highlights, redTarget, catalog) is TapDecision.Confirm,
            "Une cible rouge reste tactile à l'étape Attaquez une cible",
        )
    }

    @Test
    fun `tutorialStep nul ou autres etapes - comportement standard inchange`() {
        val ui = BattleUiState(selectedUnitId = legionnaire)
        val raw = rawReachable(start, legionnaire)
        val normal = computeHighlights(start, ui, catalog)

        assertEquals(raw, normal.reachable)
        assertTrue(normal.reachable.isNotEmpty())
        assertEquals(normal, computeHighlights(start, ui, catalog, null))
        assertEquals(normal, computeHighlights(start, ui, catalog, TutorialStep.INTRO))
        assertEquals(normal, computeHighlights(start, ui, catalog, TutorialStep.SELECT_UNIT))
        assertEquals(normal, computeHighlights(start, ui, catalog, TutorialStep.PA_END))
        assertEquals(normal, computeHighlights(start, ui, catalog, TutorialStep.ENEMY_REACTIONS))
        assertEquals(normal, computeHighlights(start, ui, catalog, TutorialStep.ENVIRONMENT))
        assertEquals(normal, computeHighlights(start, ui, catalog, TutorialStep.FREE_PLAY))
    }

    @Test
    fun `en etape MOVE ordinaire - decideHexTap applique encore un deplacement vers une case bleue`() {
        val ui = BattleUiState(selectedUnitId = legionnaire)
        val highlights = computeHighlights(start, ui, catalog, TutorialStep.MOVE)
        val blue = highlights.reachable.first()
        val decision = decideHexTap(start, ui, highlights, blue, catalog)
        assertEquals(TapDecision.Apply(Action.Move(legionnaire, blue)), decision)
    }
}
