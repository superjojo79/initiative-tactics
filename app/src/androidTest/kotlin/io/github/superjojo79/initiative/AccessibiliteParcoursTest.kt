package io.github.superjojo79.initiative

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.ui.AppScreen
import io.github.superjojo79.initiative.ui.AppViewModel
import io.github.superjojo79.initiative.ui.TutorialStep
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Scénario d'accessibilité de bout en bout (#12) sur l'activité réelle : le tutoriel est joué
 * uniquement via le panneau de sélection accessible et la fenêtre de réaction taguée, sans aucun
 * appui géométrique sur la carte.
 *
 * Complète `AccessibilitySemanticsTest` (package `io.github.superjojo79.initiative.accessibility`),
 * qui vérifie les rôles et états sélectionnés des composants isolés ; ce test-ci valide que le
 * parcours complet fonctionne avec les seuls contrôles accessibles.
 */
@RunWith(AndroidJUnit4::class)
class AccessibiliteParcoursTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var vm: AppViewModel
    private val contexte: Context get() = ApplicationProvider.getApplicationContext()

    @Before
    fun preparer() {
        preferencesCampagne(contexte).edit().clear().commit()
    }

    @After
    fun fermer() {
        if (this::scenario.isInitialized) scenario.close()
        preferencesCampagne(contexte).edit().clear().commit()
    }

    @Test
    fun tutoriel_jouable_via_le_panneau_accessible_et_la_fenetre_de_reaction() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { activity ->
            vm = ViewModelProvider(activity)[AppViewModel::class.java]
        }
        composeRule.attendreTexte("INITIATIVE")

        // Ouverture du tutoriel : le résumé sémantique de la carte annonce manche, tour et choix.
        composeRule.onNodeWithText("Tutoriel interactif").performClick()
        composeRule.attendreTexte("Tutoriel · étape 1/8")
        composeRule.attendreTag(TAG_CARTE)
        composeRule.waitForIdle()
        val resume = composeRule.onNodeWithTag(TAG_CARTE).fetchSemanticsNode()
            .config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue(resume, resume.contains("Carte de bataille hexagonale."))
        assertTrue(resume, resume.contains("Manche 1."))
        assertTrue(resume, resume.contains("Tour du joueur."))
        assertTrue(resume, resume.contains("3 unités à activer."))
        assertTrue(resume, resume.contains("Panneau accessible"))

        // Étape 1 -> 2 : ouverture du panneau accessible et sélection de l'unité.
        composeRule.onNodeWithText("Continuer").performClick()
        composeRule.attendreTexte("Activez une unité")
        val legionnaire = vm.battleState!!.units.values
            .first { it.alive && it.side == Side.PLAYER && it.archetypeId == "legionnaire" }
        composeRule.onNodeWithTag(TAG_BOUTON_PANNEAU).performScrollTo().performClick()
        composeRule.attendreTag(TAG_PANNEAU_ACCESSIBLE)
        composeRule.attendreTexte("Unités à activer (3)")
        val tagLegionnaire = "accessible_unit_${legionnaire.id}"
        composeRule.attendreTag(tagLegionnaire)
        composeRule.onNodeWithTag(tagLegionnaire)
            .performScrollTo()
            .assertIsNotSelected()
            .performClick()
        composeRule.attendreEtat {
            vm.battleUi.selectedUnitId == legionnaire.id &&
                vm.tutorialCoach?.step == TutorialStep.MOVE &&
                vm.highlights.reachable.isNotEmpty()
        }
        composeRule.onNodeWithTag(tagLegionnaire).performScrollTo().assertIsSelected()
        composeRule.attendreTexte("Destinations accessibles", sousChaine = true)

        // Déplacement vers la case déterministe du scénario tutoriel (q puis r), via le panneau.
        val destination = vm.highlights.reachable.sortedWith(compareBy({ it.q }, { it.r })).first()
        val tagDestination = "accessible_destination_${destination.q}_${destination.r}"
        composeRule.attendreTag(tagDestination)
        composeRule.onNodeWithTag(tagDestination).performScrollTo().performClick()
        composeRule.attendreEtat {
            vm.battleState?.units?.get(legionnaire.id)?.pos == destination &&
                vm.tutorialCoach?.step == TutorialStep.ATTACK
        }
        composeRule.attendreAbsenceTag(TAG_PANNEAU_ACCESSIBLE)
        assertEquals(1, vm.battleState!!.units[legionnaire.id]!!.pa)
        composeRule.onNodeWithText("Attaquez une cible").assertExists()

        // Attaque sur une unité ennemie à portée via le panneau, puis confirmation intégrée.
        val ciblesUnites = vm.highlights.attackTargets.filter { hex ->
            vm.battleState!!.units.values.any { it.alive && it.side == Side.ENEMY && it.pos == hex }
        }
        assertTrue("Le tutoriel doit proposer une unité ennemie à portée", ciblesUnites.isNotEmpty())
        val cibleAttaque = ciblesUnites.sortedWith(compareBy({ it.q }, { it.r })).first()
        val tagAttaque = "accessible_attack_${cibleAttaque.q}_${cibleAttaque.r}"
        composeRule.onNodeWithTag(TAG_BOUTON_PANNEAU).performScrollTo().performClick()
        composeRule.attendreTag(TAG_PANNEAU_ACCESSIBLE)
        composeRule.attendreTexte("Cibles d'attaque", sousChaine = true)
        composeRule.attendreTag(tagAttaque)
        composeRule.onNodeWithTag(tagAttaque).performScrollTo().performClick()
        composeRule.attendreTexte("Confirmer l'attaque")
        composeRule.onNodeWithTag("accessible_confirm_ok").performScrollTo().performClick()

        // L'IA résout sa réaction ; le coach s'arrête sur « Le tour adverse ».
        composeRule.attendreEtat {
            vm.tutorialCoach?.step == TutorialStep.ENEMY_REACTIONS &&
                vm.tutorialCoach?.panelVisible == true &&
                vm.aiStartDeferred &&
                vm.battleState?.pending == null &&
                !vm.aiThinking
        }
        composeRule.attendreTexte("Le tour adverse")

        // La fenêtre de réaction (#12) expose ses options et le refus avec des tags stables.
        composeRule.onNodeWithText("Continuer").performClick()
        composeRule.attendreTexte("Fenêtre de réaction")
        composeRule.attendreTag("reaction_window")
        composeRule.attendreTag("reaction_option_0")
        composeRule.onNodeWithTag("reaction_decline").assertExists()
        composeRule.onNodeWithTag("reaction_option_0").assertTextContains("Tir de garde", substring = true)
        composeRule.onNodeWithTag("reaction_option_1").assertExists()
        composeRule.onNodeWithTag("reaction_option_2").assertExists()
        composeRule.onNodeWithTag("reaction_option_0").performScrollTo().performClick()

        composeRule.attendreEtat {
            vm.battleState?.pending == null &&
                !vm.aiThinking &&
                vm.tutorialCoach?.step == TutorialStep.ENVIRONMENT &&
                vm.tutorialCoach?.panelVisible == true
        }
        composeRule.attendreTexte("Le terrain et les éléments")
        assertEquals(2, vm.battleState!!.reactionPoints[Side.PLAYER])

        // Sortie de la bataille : retour à l'accueil sans création de campagne.
        composeRule.onNodeWithText("Menu").performClick()
        composeRule.attendreTexte("Quitter le tutoriel ?")
        composeRule.onNodeWithText("Abandonner").performClick()
        composeRule.attendreEtat { vm.screen == AppScreen.Home }
        composeRule.attendreTexte("INITIATIVE")
        assertNull(preferencesCampagne(contexte).getString(CLE_CAMPAGNE, null))
        assertEquals(
            0,
            composeRule.onAllNodesWithTag(TAG_PANNEAU_ACCESSIBLE).fetchSemanticsNodes().size,
        )
    }
}
