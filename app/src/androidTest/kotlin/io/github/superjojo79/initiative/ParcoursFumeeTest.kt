package io.github.superjojo79.initiative

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.superjojo79.initiative.engine.ai.AiDifficulty
import io.github.superjojo79.initiative.engine.campaign.CampaignIo
import io.github.superjojo79.initiative.engine.campaign.CampaignRules
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.ui.AppScreen
import io.github.superjojo79.initiative.ui.AppViewModel
import io.github.superjojo79.initiative.ui.TutorialStep
import io.github.superjojo79.initiative.ui.displayName
import io.github.superjojo79.initiative.ui.sortedForAccessibility
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Parcours de fumée instrumenté de l'application (JUnit4 + Compose ui-test-junit4).
 *
 * Scénarios couverts :
 * 1. accueil, ouverture du tutoriel, passage du coach puis sortie de la bataille ;
 * 2. tutoriel déterministe complet via le panneau accessible (#12) : sélection, déplacement,
 *    attaque (annulation puis confirmation), fenêtre de réaction taguée (Tir de garde), retour au
 *    tour du joueur et sortie ;
 * 3. escarmouche (difficulté Recrue), sélection d'unité et déplacement via le panneau accessible,
 *    sortie, et vérification que la campagne persistée reste strictement inchangée ;
 * 4. non-régression du chemin tactile : appui géométrique sur la carte taguée `battle_map` pour
 *    déplacer le Légionnaire du tutoriel.
 *
 * Le tutoriel est le scénario déterministe de référence (première mission du catalogue, trio de
 * départ, IA recrue) : la fenêtre de réaction y survient à coup sûr au premier tour adverse. En
 * escarmouche, la graine est tirée au hasard par l'écran de configuration (aucun champ de saisie) :
 * le test s'adapte aux deux branches possibles (le joueur commence, ou l'IA commence et une
 * fenêtre de réaction peut s'ouvrir) en s'appuyant sur l'état exposé par le ViewModel.
 */
@RunWith(AndroidJUnit4::class)
class ParcoursFumeeTest {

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

    /** Lance l'activité réelle et récupère le ViewModel qu'elle utilise. */
    private fun lancerApplication() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { activity ->
            vm = ViewModelProvider(activity)[AppViewModel::class.java]
        }
        composeRule.attendreTexte("INITIATIVE")
    }

    @Test
    fun accueil_tutoriel_ouverture_puis_fermeture() {
        lancerApplication()

        // Accueil d'une installation neuve : titre, tutoriel mis en avant, campagne et modes.
        composeRule.onNodeWithText("INITIATIVE").assertExists()
        composeRule.onNodeWithText("Tutoriel interactif").assertExists()
        composeRule.onNodeWithText("Campagne").assertExists()
        composeRule.onNodeWithText("Escarmouche").assertExists()

        // Ouverture du tutoriel : première étape du coach affichée.
        composeRule.onNodeWithText("Tutoriel interactif").performClick()
        composeRule.attendreTexte("Tutoriel · étape 1/8")
        composeRule.onNodeWithText("Bienvenue dans Initiative").assertExists()
        composeRule.onNodeWithText("Continuer").assertExists()
        assertEquals(TutorialStep.INTRO, vm.tutorialCoach?.step)

        // « Passer le tutoriel » masque le coach sans quitter la bataille.
        composeRule.onNodeWithText("Passer le tutoriel").performClick()
        composeRule.attendreAbsenceTexte("Passer le tutoriel")
        composeRule.onNodeWithText("Journal").assertExists()
        assertEquals(true, vm.tutorialCoach?.dismissed)

        // Fermeture de la bataille via le menu : retour à l'accueil, aucun effet sur la campagne.
        composeRule.onNodeWithText("Menu").performClick()
        composeRule.attendreTexte("Quitter le tutoriel ?")
        composeRule.onNodeWithText("Abandonner").performClick()
        composeRule.attendreEtat { vm.screen == AppScreen.Home }
        composeRule.attendreTexte("INITIATIVE")

        assertNull(preferencesCampagne(contexte).getString(CLE_CAMPAGNE, null))
        assertFalse(preferencesCampagne(contexte).getBoolean(CLE_TUTORIEL_TERMINE, false))
        composeRule.onNodeWithText("Campagne").assertExists()
        composeRule.onNodeWithText("Tutoriel interactif").assertExists()
    }

    @Test
    fun tutoriel_parcours_complet_deplacement_attaque_reaction_et_sortie() {
        lancerApplication()
        composeRule.onNodeWithText("Tutoriel interactif").performClick()
        composeRule.attendreTexte("Tutoriel · étape 1/8")

        // Étape 1 (information) -> étape 2 (sélection).
        composeRule.onNodeWithText("Continuer").performClick()
        composeRule.attendreTexte("Activez une unité")
        composeRule.onNodeWithText("Tutoriel · étape 2/8").assertExists()

        // Sélection du Légionnaire via le panneau de sélection accessible (#12).
        val legionnaire = vm.battleState!!.units.values.first { it.alive && it.side == Side.PLAYER && it.archetypeId == "legionnaire" }
        val nomLegionnaire = legionnaire.displayName(vm.catalog)
        val tagLegionnaire = "accessible_unit_${legionnaire.id}"
        composeRule.onNodeWithTag(TAG_BOUTON_PANNEAU).performScrollTo().performClick()
        composeRule.attendreTag(TAG_PANNEAU_ACCESSIBLE)
        composeRule.onNodeWithTag(TAG_PANNEAU_ACCESSIBLE).assertExists()
        composeRule.attendreTexte("Unités à activer (3)")
        composeRule.onNodeWithText("Activer $nomLegionnaire", substring = true).assertExists()
        composeRule.attendreTag(tagLegionnaire)
        composeRule.onNodeWithTag(tagLegionnaire).performScrollTo().performClick()
        composeRule.attendreEtat {
            vm.battleUi.selectedUnitId == legionnaire.id &&
                vm.tutorialCoach?.step == TutorialStep.MOVE &&
                vm.highlights.reachable.isNotEmpty()
        }
        composeRule.onNodeWithTag(tagLegionnaire).performScrollTo().assertIsSelected()
        composeRule.onNodeWithText("Déplacez-vous").assertExists()
        composeRule.onNodeWithText("Tutoriel · étape 3/8").assertExists()

        // Déplacement vers la case déterministe du scénario tutoriel (ordre q puis r, comme avant
        // #12), choisie dans le panneau accessible via son tag.
        val positionInitiale = legionnaire.pos
        val destination = vm.highlights.reachable.sortedWith(compareBy({ it.q }, { it.r })).first()
        val tagDestination = "accessible_destination_${destination.q}_${destination.r}"
        composeRule.attendreTag(tagDestination)
        composeRule.onNodeWithTag(tagDestination).performScrollTo().performClick()
        composeRule.attendreEtat {
            vm.battleState?.units?.get(legionnaire.id)?.pos == destination &&
                vm.tutorialCoach?.step == TutorialStep.ATTACK
        }
        composeRule.onNodeWithTag(TAG_PANNEAU_ACCESSIBLE).assertDoesNotExist()
        composeRule.onNodeWithText("Attaquez une cible").assertExists()
        composeRule.onNodeWithText("Tutoriel · étape 4/8").assertExists()
        assertNotEquals(positionInitiale, destination)
        assertEquals(1, vm.battleState!!.units[legionnaire.id]!!.pa)

        // Attaque sur une unité ennemie à portée via le panneau, avec annulation puis confirmation.
        val ciblesUnites = vm.highlights.attackTargets.filter { hex ->
            vm.battleState!!.units.values.any { it.alive && it.side == Side.ENEMY && it.pos == hex }
        }
        assertTrue("Le tutoriel doit proposer une unité ennemie à portée", ciblesUnites.isNotEmpty())
        val cibleAttaque = ciblesUnites.sortedWith(compareBy({ it.q }, { it.r })).first()
        val uniteCiblee = vm.battleState!!.units.values.first { it.alive && it.side == Side.ENEMY && it.pos == cibleAttaque }
        val pvAvant = uniteCiblee.hp
        val tagAttaque = "accessible_attack_${cibleAttaque.q}_${cibleAttaque.r}"
        composeRule.onNodeWithTag(TAG_BOUTON_PANNEAU).performScrollTo().performClick()
        composeRule.attendreTag(TAG_PANNEAU_ACCESSIBLE)
        composeRule.attendreTag(tagAttaque)
        composeRule.onNodeWithTag(tagAttaque).performScrollTo().performClick()
        composeRule.attendreTexte("Confirmer l'attaque")
        composeRule.onNodeWithTag("accessible_confirm_cancel").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(TAG_PANNEAU_ACCESSIBLE).assertExists()
        composeRule.onNodeWithTag(tagAttaque).performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("accessible_confirm_ok").performScrollTo().performClick()

        // L'IA résout sa propre réaction, puis le coach s'arrête sur l'étape « tour adverse ».
        composeRule.attendreEtat {
            vm.tutorialCoach?.step == TutorialStep.ENEMY_REACTIONS &&
                vm.tutorialCoach?.panelVisible == true &&
                vm.aiStartDeferred &&
                vm.battleState?.pending == null &&
                !vm.aiThinking
        }
        composeRule.attendreTexte("Le tour adverse")
        composeRule.onNodeWithText("Tutoriel · étape 6/8").assertExists()
        val etatApresAttaque = vm.battleState!!
        assertTrue(
            "cible=$cibleAttaque id=${uniteCiblee.id} pvAvant=$pvAvant " +
                "unites=${etatApresAttaque.units.values.map { "${it.id}:${it.hp}/${it.maxHp}@${it.pos}" }}",
            etatApresAttaque.units[uniteCiblee.id]!!.hp < pvAvant,
        )

        // « Continuer » libère l'IA : son déplacement ouvre une fenêtre de réaction déterministe.
        composeRule.onNodeWithText("Continuer").performClick()
        composeRule.attendreTexte("Fenêtre de réaction")
        composeRule.attendreTag("reaction_window")
        composeRule.onNodeWithText("Ne rien faire").assertExists()
        composeRule.onNodeWithTag("reaction_option_0").assertTextContains("Tir de garde", substring = true)
        composeRule.onNodeWithTag("reaction_option_1").assertExists()
        composeRule.onNodeWithTag("reaction_option_2").assertExists()
        composeRule.onNodeWithTag("reaction_option_0").performScrollTo().performClick()

        // La réaction est consommée (réserve 3 -> 2), l'IA termine son tour, le joueur rejoue.
        composeRule.attendreEtat {
            vm.battleState?.pending == null &&
                !vm.aiThinking &&
                vm.tutorialCoach?.step == TutorialStep.ENVIRONMENT &&
                vm.tutorialCoach?.panelVisible == true
        }
        composeRule.attendreTexte("Le terrain et les éléments")
        composeRule.onNodeWithText("Tutoriel · étape 7/8").assertExists()
        assertEquals(2, vm.battleState!!.reactionPoints[Side.PLAYER])
        val capacite = vm.battleState!!.reactionCap(Side.PLAYER)
        composeRule.onNodeWithText("Vos réactions 2/$capacite").assertExists()

        // Dernière étape d'information puis fermeture du coach.
        composeRule.onNodeWithText("Continuer").performClick()
        composeRule.attendreTexte("À vous de jouer")
        composeRule.onNodeWithText("Tutoriel · étape 8/8").assertExists()
        composeRule.onNodeWithText("Compris").performClick()
        composeRule.attendreAbsenceTexte("Passer le tutoriel")
        assertEquals(TutorialStep.FREE_PLAY, vm.tutorialCoach?.step)

        // Sortie de la bataille par le menu.
        composeRule.onNodeWithText("Menu").performClick()
        composeRule.attendreTexte("Quitter le tutoriel ?")
        composeRule.onNodeWithText("Abandonner").performClick()
        composeRule.attendreEtat { vm.screen == AppScreen.Home }
        composeRule.attendreTexte("INITIATIVE")

        // Une bataille tutorielle abandonnée ne touche ni la campagne ni le drapeau de réussite.
        assertNull(preferencesCampagne(contexte).getString(CLE_CAMPAGNE, null))
        assertFalse(preferencesCampagne(contexte).getBoolean(CLE_TUTORIEL_TERMINE, false))
        assertFalse(vm.hasSave)
        assertFalse(vm.tutorialDone)
    }

    @Test
    fun escarmouche_deplacement_puis_campagne_inchangee() {
        // Campagne existante connue : on vérifie qu'elle reste identique octet pour octet.
        val campagneInitiale = CampaignRules.newCampaign()
        val jsonInitial = CampaignIo.encode(campagneInitiale)
        preferencesCampagne(contexte).edit()
            .putString(CLE_CAMPAGNE, jsonInitial)
            .putBoolean(CLE_TUTORIEL_TERMINE, true)
            .commit()

        lancerApplication()
        composeRule.onNodeWithText("Continuer la campagne").assertExists()
        composeRule.onNodeWithText("Crédits ${campagneInitiale.credits}").assertExists()
        composeRule.onNodeWithText("Rejouer le tutoriel").assertExists()
        val missionSuivante = vm.nextMissionTitle()
        composeRule.onNodeWithText("Mission suivante : $missionSuivante").assertExists()

        // Configuration d'une escarmouche : difficulté Recrue (graine aléatoire non modifiable par l'UI).
        composeRule.onNodeWithText("Escarmouche").performClick()
        composeRule.attendreEtat { vm.screen == AppScreen.Skirmish }
        composeRule.onNodeWithText("Recrue").performScrollTo().performClick()
        composeRule.attendreEtat { vm.skirmishConfig.difficulty == AiDifficulty.RECRUIT }
        composeRule.onNodeWithText("Lancer l'escarmouche").performScrollTo().performClick()
        composeRule.attendreEtat { vm.screen == AppScreen.Battle && vm.battleState != null }
        composeRule.attendreTexte("Manche 1")

        // Selon la graine, le premier camp actif peut être l'adversaire : on décline les fenêtres de
        // réaction éventuelles (documentées) jusqu'à ce que la main revienne au joueur.
        val fenetresDeReaction = attendreChoixUniteJoueur()

        val unite = vm.battleState!!.units.values
            .filter { it.alive && it.side == Side.PLAYER && !it.activated }
            .minBy { it.id }
        val nomUnite = unite.displayName(vm.catalog)
        val tagUnite = "accessible_unit_${unite.id}"
        composeRule.onNodeWithTag(TAG_BOUTON_PANNEAU).performScrollTo().performClick()
        composeRule.attendreTag(TAG_PANNEAU_ACCESSIBLE)
        composeRule.onNodeWithText("Activer $nomUnite", substring = true).assertExists()
        composeRule.attendreTag(tagUnite)
        composeRule.onNodeWithTag(tagUnite).performScrollTo().performClick()
        composeRule.attendreEtat { vm.battleUi.selectedUnitId == unite.id && vm.highlights.reachable.isNotEmpty() }
        composeRule.onNodeWithTag("accessible_unit_${unite.id}").performScrollTo().assertIsSelected()

        // Déplacement vers la première destination accessible (panneau accessible #12).
        val positionAvant = unite.pos
        val destination = sortedForAccessibility(vm.highlights.reachable).first()
        val tagDestination = "accessible_destination_${destination.q}_${destination.r}"
        composeRule.attendreTag(tagDestination)
        composeRule.onNodeWithTag(tagDestination).performScrollTo().performClick()
        composeRule.attendreEtat {
            vm.battleState?.units?.get(unite.id)?.pos == destination && !vm.aiThinking
        }
        composeRule.onNodeWithTag(TAG_PANNEAU_ACCESSIBLE).assertDoesNotExist()
        assertEquals(destination, vm.battleState!!.units[unite.id]!!.pos)
        assertNotEquals(positionAvant, destination)
        composeRule.onNodeWithText("Unité active").assertExists()

        // Sortie de l'escarmouche : retour à l'accueil.
        composeRule.onNodeWithText("Menu").performClick()
        composeRule.attendreTexte("Quitter la bataille ?")
        composeRule.onNodeWithText("Abandonner").performClick()
        composeRule.attendreEtat { vm.screen == AppScreen.Home }
        composeRule.attendreTexte("INITIATIVE")

        // La campagne (préférences + interface + ViewModel) est strictement inchangée.
        val prefs = preferencesCampagne(contexte)
        assertEquals(jsonInitial, prefs.getString(CLE_CAMPAGNE, null))
        assertTrue(prefs.getBoolean(CLE_TUTORIEL_TERMINE, false))
        assertEquals(campagneInitiale, vm.campaign)
        assertTrue(vm.hasSave)
        composeRule.onNodeWithText("Continuer la campagne").assertExists()
        composeRule.onNodeWithText("Crédits ${campagneInitiale.credits}").assertExists()
        composeRule.onNodeWithText("Mission suivante : $missionSuivante").assertExists()
        composeRule.onNodeWithText("Rejouer le tutoriel").assertExists()
        // Information de traçabilité (aucune assertion : dépend de la graine tirée par l'écran).
        println("Escarmouche QA : fenêtres de réaction déclinées = $fenetresDeReaction, difficulté = ${vm.skirmishConfig.difficulty}")
    }

    @Test
    fun carte_tagguee_accepte_un_appui_geometrique_pour_le_deplacement() {
        lancerApplication()
        composeRule.onNodeWithText("Tutoriel interactif").performClick()
        composeRule.attendreTexte("Tutoriel · étape 1/8")
        composeRule.onNodeWithText("Continuer").performClick()
        composeRule.attendreTexte("Activez une unité")

        val legionnaire = vm.battleState!!.units.values
            .first { it.alive && it.side == Side.PLAYER && it.archetypeId == "legionnaire" }
        composeRule.onNodeWithTag("battle_unit_tile_${legionnaire.id}").performScrollTo().performClick()
        composeRule.attendreEtat {
            vm.battleUi.selectedUnitId == legionnaire.id &&
                vm.tutorialCoach?.step == TutorialStep.MOVE &&
                vm.highlights.reachable.isNotEmpty()
        }

        // La carte expose désormais un résumé sémantique (#12) et reste utilisable au toucher.
        composeRule.attendreTag(TAG_CARTE)
        val resume = composeRule.onNodeWithTag(TAG_CARTE).fetchSemanticsNode()
            .config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue(resume.contains("Carte de bataille hexagonale."))
        assertTrue(resume.contains("Panneau accessible"))

        val destination = composeRule.tapperHexeSur(vm, vm.highlights.reachable)
        composeRule.attendreEtat {
            vm.battleState?.units?.get(legionnaire.id)?.pos == destination &&
                vm.tutorialCoach?.step == TutorialStep.ATTACK
        }
        assertNotEquals(legionnaire.pos, destination)
        composeRule.onNodeWithText("Attaquez une cible").assertExists()
    }

    /**
     * Attend que l'escarmouche rende la main au joueur (tour joueur, aucune unité active, aucune
     * décision en attente). Chaque fenêtre de réaction ouverte est vérifiée puis déclinée via
     * « Ne rien faire ». Retourne le nombre de fenêtres rencontrées.
     */
    private fun attendreChoixUniteJoueur(): Int {
        var fenetres = 0
        var iterations = 0
        while (iterations++ < 12) {
            composeRule.attendreEtat {
                val etat = vm.battleState
                vm.screen != AppScreen.Battle ||
                    vm.aiThinking ||
                    (etat != null && etat.pending?.side == Side.PLAYER) ||
                    (etat != null && !vm.aiThinking && etat.pending == null &&
                        etat.activeSide == Side.PLAYER && etat.activeUnitId == null)
            }
            if (vm.screen != AppScreen.Battle) break
            val etat = vm.battleState
            if (etat != null && etat.pending?.side == Side.PLAYER) {
                fenetres++
                composeRule.attendreTexte("Fenêtre de réaction")
                composeRule.onNodeWithText("Ne rien faire").assertExists()
                composeRule.onNodeWithText("Ne rien faire").performClick()
                continue
            }
            if (etat != null && !vm.aiThinking && etat.pending == null &&
                etat.activeSide == Side.PLAYER && etat.activeUnitId == null
            ) {
                composeRule.attendreTexte("Choisissez une unité à activer")
                return fenetres
            }
        }
        throw AssertionError("L'escarmouche n'a pas rendu la main au joueur (état : ${vm.screen}, ${vm.battleState?.activeSide}, pending=${vm.battleState?.pending})")
    }
}
