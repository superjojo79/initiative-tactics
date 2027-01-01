package io.github.superjojo79.initiative

import android.content.Context
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.superjojo79.initiative.engine.campaign.BattleCheckpoint
import io.github.superjojo79.initiative.engine.campaign.BattleCheckpointIo
import io.github.superjojo79.initiative.engine.campaign.CampaignIo
import io.github.superjojo79.initiative.engine.campaign.CampaignRules
import io.github.superjojo79.initiative.engine.model.Action
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.rules.Rules
import io.github.superjojo79.initiative.ui.AppScreen
import io.github.superjojo79.initiative.ui.AppViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Scénarios instrumentés de reprise de bataille (#13) et de rétention des sauvegardes.
 *
 * La mort réelle du processus ne peut pas être provoquée depuis le processus d'instrumentation
 * lui-même (elle le tuerait avec l'application cible). La relance est donc simulée en fermant
 * l'activité (le ViewModel et sa session sont détruits) puis en relançant [MainActivity] sur les
 * mêmes préférences partagées : tout l'état doit être relu depuis `battle_checkpoint_v1`. La
 * procédure hôte complémentaire `adb shell am force-stop` en deux passes est décrite dans
 * `docs/QA-ANDROID.md`.
 *
 * Ces tests nécessitent un émulateur ou un appareil et ne sont pas exécutés par la CI actuelle
 * (`:app:testDebugUnitTest` est purement JVM).
 */
@RunWith(AndroidJUnit4::class)
class RepriseEtRetentionTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private var scenario: ActivityScenario<MainActivity>? = null
    private lateinit var vm: AppViewModel
    private val contexte: Context get() = ApplicationProvider.getApplicationContext()

    private val preferences get() = preferencesCampagne(contexte)

    @Before
    fun preparer() {
        preferences.edit().clear().commit()
    }

    @After
    fun fermer() {
        scenario?.close()
        scenario = null
        preferences.edit().clear().commit()
    }

    /** Lance l'activité réelle et récupère le ViewModel qu'elle utilise. */
    private fun lancerApplication() {
        val activite = ActivityScenario.launch(MainActivity::class.java)
        scenario = activite
        activite.onActivity { activity ->
            vm = ViewModelProvider(activity)[AppViewModel::class.java]
        }
        composeRule.attendreTexte("INITIATIVE")
    }

    /** Ferme l'activité (destruction du ViewModel) pour simuler la mort du processus. */
    private fun fermerApplication() {
        scenario?.close()
        scenario = null
        composeRule.waitForIdle()
    }

    /** Ouvre la campagne depuis l'accueil, sélectionne la première mission et la lance. */
    private fun lancerPremiereMissionCampagne() {
        composeRule.onNodeWithText("Campagne").performClick()
        composeRule.attendreTexte("Campagne — Front Stellaire")
        composeRule.attendreTexte("Avant-poste silencieux")
        composeRule.onNodeWithText("Avant-poste silencieux").performScrollTo().performClick()
        composeRule.attendreTexte("Lancer la mission")
        composeRule.onNodeWithText("Lancer la mission").performScrollTo().performClick()
        composeRule.attendreEtat { vm.screen == AppScreen.Battle && vm.battleState != null && !vm.aiThinking }
        composeRule.attendreTexte("Manche 1")
    }

    private fun lireCheckpoint(): String? = preferences.getString(CLE_CHECKPOINT, null)

    @Test
    fun campagne_deplacement_puis_relance_propose_la_reprise_et_restitue_l_etat() {
        lancerApplication()
        lancerPremiereMissionCampagne()

        val campagneJson = preferences.getString(CLE_CAMPAGNE, null)
        assertNotNull("La campagne doit être persistée au lancement de la mission", campagneJson)
        val checkpointInitial = lireCheckpoint()
        assertNotNull("Le checkpoint initial doit être écrit dès le lancement", checkpointInitial)

        // Une action réelle via le panneau accessible (#12) : sélection puis déplacement.
        val etatInitial = vm.battleState!!
        val unite = etatInitial.units.values
            .filter { it.alive && it.side == Side.PLAYER }
            .minBy { it.id }
        val tagUnite = "accessible_unit_${unite.id}"
        composeRule.onNodeWithTag(TAG_BOUTON_PANNEAU).performScrollTo().performClick()
        composeRule.attendreTag(TAG_PANNEAU_ACCESSIBLE)
        composeRule.attendreTag(tagUnite)
        composeRule.onNodeWithTag(tagUnite).performScrollTo().performClick()
        composeRule.attendreEtat {
            vm.battleUi.selectedUnitId == unite.id && vm.highlights.reachable.isNotEmpty()
        }
        composeRule.onNodeWithTag(tagUnite).performScrollTo().assertIsSelected()

        val destination = vm.highlights.reachable.sortedWith(compareBy({ it.q }, { it.r })).first()
        val tagDestination = "accessible_destination_${destination.q}_${destination.r}"
        composeRule.attendreTag(tagDestination)
        composeRule.onNodeWithTag(tagDestination).performScrollTo().performClick()
        composeRule.attendreEtat {
            vm.battleState?.units?.get(unite.id)?.pos == destination && !vm.aiThinking
        }
        composeRule.onNodeWithTag(TAG_PANNEAU_ACCESSIBLE).assertDoesNotExist()

        // La confirmation d'écriture est synchrone (commit) : le checkpoint contient l'action.
        composeRule.attendreEtat {
            val brut = lireCheckpoint()
            brut != null && brut != checkpointInitial
        }
        val checkpointApresAction = lireCheckpoint()
        val etatAttendu = vm.battleState!!
        assertEquals(destination, etatAttendu.units.getValue(unite.id).pos)

        // Mort simulée du processus : fermeture de l'activité, puis nouvelle activité sur le même
        // stockage. Aucun abandon n'est déclenché (il invaliderait le checkpoint à dessein).
        fermerApplication()
        assertEquals(
            "Le checkpoint doit survivre à la destruction de l'activité",
            checkpointApresAction,
            lireCheckpoint(),
        )
        assertEquals(campagneJson, preferences.getString(CLE_CAMPAGNE, null))

        lancerApplication()
        composeRule.attendreTexte("Bataille en cours")
        assertEquals(AppScreen.Home, vm.screen)
        assertNull(vm.battleState)
        val reprise = vm.pendingResume
        assertNotNull("La carte de reprise doit être proposée au redémarrage", reprise)
        assertEquals("m01_avant_poste", reprise!!.missionId)
        assertEquals(etatAttendu.round, reprise.round)
        assertEquals(etatAttendu.pending?.side == Side.PLAYER, reprise.awaitingReaction)
        assertFalse(reprise.battleFinished)
        assertNull(vm.storageError)

        val detail = if (reprise.awaitingReaction) {
            "Manche ${reprise.round} — réaction attendue"
        } else {
            "Manche ${reprise.round}"
        }
        composeRule.onNodeWithText("Avant-poste silencieux").assertExists()
        composeRule.onNodeWithText(detail).assertExists()
        composeRule.onNodeWithText("Reprendre la bataille").assertExists()
        composeRule.onNodeWithText("Abandonner la bataille").assertExists()

        composeRule.onNodeWithText("Reprendre la bataille").performClick()
        composeRule.attendreEtat { vm.screen == AppScreen.Battle && vm.battleState != null }
        assertEquals("La reprise doit restituer exactement l'état sauvegardé", etatAttendu, vm.battleState)
        assertEquals(etatAttendu.round, vm.battleState!!.round)
        assertEquals(etatAttendu.activeSide, vm.battleState!!.activeSide)
        assertEquals(etatAttendu.activeUnitId, vm.battleState!!.activeUnitId)
        assertEquals(etatAttendu.units.getValue(unite.id), vm.battleState!!.units.getValue(unite.id))
        assertNull(vm.pendingResume)
        composeRule.attendreTexte("Bataille reprise : manche ${etatAttendu.round}.", sousChaine = true)
        // La campagne n'est ni récompensée ni modifiée par une simple reprise.
        assertEquals(campagneJson, preferences.getString(CLE_CAMPAGNE, null))
        assertNotNull(lireCheckpoint())
    }

    @Test
    fun campagne_fenetre_de_reaction_puis_relance_restaure_les_options() {
        lancerApplication()
        lancerPremiereMissionCampagne()

        // Avance de façon déterministe jusqu'à une fenêtre de réaction du joueur : les fins
        // d'activation sont appliquées via l'API publique du ViewModel (même boucle que
        // BattleResumeTest), puis l'IA réelle s'exécute de façon asynchrone.
        var checkpointDerniereAction: String? = lireCheckpoint()
        var iterations = 0
        while (iterations++ < 24) {
            composeRule.attendreEtat { vm.screen != AppScreen.Battle || !vm.aiThinking }
            if (vm.screen != AppScreen.Battle) break
            val etat = vm.battleState ?: break
            if (etat.pending?.side == Side.PLAYER) break
            if (etat.pending != null) {
                composeRule.waitForIdle()
                continue
            }
            if (etat.activeSide == Side.PLAYER) {
                val uniteId = etat.activeUnitId
                    ?: Rules.activatableUnits(etat, Side.PLAYER).firstOrNull()
                    ?: break
                checkpointDerniereAction = lireCheckpoint()
                scenario?.onActivity { vm.performPlayerAction(Action.EndActivation(uniteId)) }
                composeRule.waitForIdle()
                composeRule.attendreEtat {
                    vm.screen != AppScreen.Battle ||
                        vm.aiThinking ||
                        vm.battleState?.pending != null ||
                        vm.battleState?.activeUnitId != etat.activeUnitId ||
                        vm.battleState?.activeSide != etat.activeSide ||
                        lireCheckpoint() != checkpointDerniereAction
                }
            } else {
                composeRule.attendreEtat {
                    vm.screen != AppScreen.Battle ||
                        vm.aiThinking ||
                        vm.battleState?.pending != null ||
                        vm.battleState?.activeSide == Side.PLAYER
                }
            }
        }

        composeRule.attendreEtat { vm.screen == AppScreen.Battle && !vm.aiThinking }
        val etatReaction = vm.battleState
        assertNotNull(etatReaction)
        assertEquals(
            "La mission de campagne doit ouvrir une fenêtre de réaction du joueur (itérations=$iterations)",
            Side.PLAYER,
            etatReaction!!.pending?.side,
        )
        val optionsAttendues = vm.reactionOptions
        assertTrue("Des options de réaction doivent être proposées", optionsAttendues.isNotEmpty())

        // Attend la confirmation d'écriture du checkpoint par la dernière salve IA.
        composeRule.attendreEtat {
            val brut = lireCheckpoint()
            brut != null && brut != checkpointDerniereAction
        }
        val checkpointReaction = lireCheckpoint()
        assertNotNull(checkpointReaction)

        fermerApplication()
        assertEquals(checkpointReaction, lireCheckpoint())

        lancerApplication()
        composeRule.attendreTexte("Bataille en cours")
        val reprise = vm.pendingResume
        assertNotNull("La carte de reprise doit signaler la bataille interrompue", reprise)
        assertEquals("m01_avant_poste", reprise!!.missionId)
        assertEquals(etatReaction.round, reprise.round)
        assertTrue("La carte doit signaler la réaction attendue", reprise.awaitingReaction)
        assertFalse(reprise.battleFinished)
        composeRule.onNodeWithText("Manche ${reprise.round} — réaction attendue").assertExists()

        composeRule.onNodeWithText("Reprendre la bataille").performClick()
        composeRule.attendreEtat { vm.screen == AppScreen.Battle && vm.battleState != null }
        assertEquals(etatReaction, vm.battleState)
        assertEquals(optionsAttendues, vm.reactionOptions)
        composeRule.attendreTexte("Bataille reprise : manche ${etatReaction.round}.", sousChaine = true)

        // La fenêtre de réaction est restituée et reste jouable après la reprise.
        composeRule.attendreTag("reaction_window")
        composeRule.onNodeWithText("Fenêtre de réaction").assertExists()
        optionsAttendues.indices.forEach { index ->
            composeRule.onNodeWithTag("reaction_option_$index").assertExists()
        }
        composeRule.onNodeWithTag("reaction_decline").assertExists().assertIsEnabled()
        composeRule.onNodeWithText("Ne rien faire").assertExists()
        composeRule.onNodeWithTag("reaction_decline").performScrollTo().performClick()
        composeRule.attendreEtat { vm.battleState?.pending == null && !vm.aiThinking }
    }

    @Test
    fun checkpoint_deja_recompense_ecarte_sans_seconde_recompense_au_redemarrage() {
        // État persisté après une récompense déjà appliquée (campagne soldée) dont un ancien
        // checkpoint de la même tentative serait resté sur disque : au redémarrage, la reprise est
        // refusée explicitement, le checkpoint est retiré et la campagne n'est pas retouchée.
        val campagne = CampaignRules.newCampaign()
        val jsonCampagne = CampaignIo.encode(campagne)
        val tentative = "tentative-qa-deja-recompensee"
        val checkpoint = BattleCheckpoint(
            attemptId = tentative,
            missionId = "m01_avant_poste",
            units = CampaignRules.squadUnits(campagne),
            actions = emptyList(),
        )
        preferences.edit()
            .putString(CLE_CAMPAGNE, jsonCampagne)
            .putBoolean(CLE_TUTORIEL_TERMINE, true)
            .putString(CLE_CHECKPOINT, BattleCheckpointIo.encode(checkpoint))
            .putString(CLE_DERNIERE_TENTATIVE_RECOMPENSEE, tentative)
            .commit()

        lancerApplication()
        composeRule.attendreTexte(
            "Récompense déjà appliquée pour cette bataille : la reprise n'est plus proposée.",
            sousChaine = true,
        )
        assertEquals(AppScreen.Home, vm.screen)
        assertNull(vm.pendingResume)
        assertNull(vm.battleState)
        assertNull(vm.storageError)
        composeRule.onNodeWithText("Bataille en cours").assertDoesNotExist()
        composeRule.onNodeWithText("Reprendre la bataille").assertDoesNotExist()
        composeRule.onNodeWithText("Continuer la campagne").assertExists()

        assertEquals("La campagne ne doit pas être modifiée", jsonCampagne, preferences.getString(CLE_CAMPAGNE, null))
        assertTrue(preferences.getBoolean(CLE_TUTORIEL_TERMINE, false))
        assertNull("Le checkpoint soldé doit être retiré", lireCheckpoint())
        assertEquals(tentative, preferences.getString(CLE_DERNIERE_TENTATIVE_RECOMPENSEE, null))

        // Une seconde relance ne réapplique rien et ne repropose ni reprise ni alerte.
        fermerApplication()
        lancerApplication()
        composeRule.waitForIdle()
        assertNull(vm.pendingResume)
        assertNull(vm.resumeNotice)
        assertNull(vm.storageError)
        composeRule.onNodeWithText("Bataille en cours").assertDoesNotExist()
        assertEquals(jsonCampagne, preferences.getString(CLE_CAMPAGNE, null))
    }

    @Test
    fun campagne_v1_et_tutoriel_termine_conserves_au_lancement_sans_erreur() {
        // Sauvegarde au format campagne v1 (#7), sans checkpoint ni clé de reprise : une mise à
        // jour d'installation doit conserver les données et démarrer sans erreur.
        val campagne = CampaignRules.newCampaign().copy(credits = 321, alloys = 42, cores = 7)
        val jsonCampagne = CampaignIo.encode(campagne)
        preferences.edit()
            .putString(CLE_CAMPAGNE, jsonCampagne)
            .putBoolean(CLE_TUTORIEL_TERMINE, true)
            .commit()

        lancerApplication()
        composeRule.attendreTexte("Continuer la campagne")
        assertEquals(AppScreen.Home, vm.screen)
        assertTrue(vm.hasSave)
        assertTrue(vm.tutorialDone)
        assertNull(vm.storageError)
        assertNull(vm.resumeNotice)
        assertNull(vm.pendingResume)
        assertNull(vm.battleState)
        composeRule.onNodeWithText("Crédits 321").assertExists()
        composeRule.onNodeWithText("Mission suivante : ${vm.nextMissionTitle()}").assertExists()
        composeRule.onNodeWithText("Rejouer le tutoriel").assertExists()
        composeRule.onNodeWithText("Bataille en cours").assertDoesNotExist()
        composeRule.onNodeWithText("Tutoriel interactif").assertDoesNotExist()

        assertEquals(
            "La sauvegarde v1 doit être conservée octet pour octet",
            jsonCampagne,
            preferences.getString(CLE_CAMPAGNE, null),
        )
        assertTrue(preferences.getBoolean(CLE_TUTORIEL_TERMINE, false))
        assertNull(lireCheckpoint())

        // Une relance ultérieure conserve toujours la campagne et le drapeau du tutoriel.
        fermerApplication()
        lancerApplication()
        composeRule.attendreTexte("Continuer la campagne")
        assertEquals(campagne, vm.campaign)
        assertTrue(vm.tutorialDone)
        assertNull(vm.storageError)
        assertEquals(jsonCampagne, preferences.getString(CLE_CAMPAGNE, null))
        assertNull(preferences.getString(CLE_CHECKPOINT, null))
    }
}
