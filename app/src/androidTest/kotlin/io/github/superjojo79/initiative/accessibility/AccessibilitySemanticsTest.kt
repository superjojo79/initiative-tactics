package io.github.superjojo79.initiative.accessibility

import android.app.Application
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.superjojo79.initiative.engine.ai.AiDifficulty
import io.github.superjojo79.initiative.engine.battle.BattleFactory
import io.github.superjojo79.initiative.engine.catalog.Catalogue
import io.github.superjojo79.initiative.engine.model.Action
import io.github.superjojo79.initiative.engine.model.DamageKind
import io.github.superjojo79.initiative.engine.model.Faction
import io.github.superjojo79.initiative.engine.model.PendingAttack
import io.github.superjojo79.initiative.engine.model.PendingDecision
import io.github.superjojo79.initiative.engine.model.ReactionOption
import io.github.superjojo79.initiative.engine.model.ReactionType
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.rules.Rules
import io.github.superjojo79.initiative.ui.AppViewModel
import io.github.superjojo79.initiative.ui.CampaignTab
import io.github.superjojo79.initiative.ui.TutorialScenario
import io.github.superjojo79.initiative.ui.TutorialStep
import io.github.superjojo79.initiative.ui.sortedForAccessibility
import io.github.superjojo79.initiative.ui.screens.BattleScreen
import io.github.superjojo79.initiative.ui.screens.CampaignScreen
import io.github.superjojo79.initiative.ui.screens.ReactionWindowContent
import io.github.superjojo79.initiative.ui.screens.SkirmishScreen
import io.github.superjojo79.initiative.ui.theme.InitiativeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Assertions de sémantique Compose pour l'accessibilité TalkBack (issue #12).
 *
 * Ces tests instrumentés vérifient l'état sélectionné exposé par les composants (factions,
 * difficultés, onglets, réactions), le résumé de la carte et le parcours complet de sélection
 * d'unité, de destination et de cible dans le panneau accessible.
 *
 * Ils nécessitent un émulateur ou un appareil et ne sont pas exécutés par la CI actuelle
 * (`:app:testDebugUnitTest` est purement JVM).
 */
@RunWith(AndroidJUnit4::class)
class AccessibilitySemanticsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var vm: AppViewModel

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        // Repart d'une campagne vierge : le ViewModel lit les préférences au démarrage.
        app.getSharedPreferences("initiative_campaign", Context.MODE_PRIVATE).edit().clear().commit()
        vm = AppViewModel(app)
    }

    private fun setContent(content: @Composable () -> Unit) {
        composeRule.setContent { InitiativeTheme { content() } }
    }

    /** Attend l'apparition d'un nœud (les services d'accessibilité ralentissent la composition). */
    private fun waitForTag(tag: String, timeoutMillis: Long = 10_000) {
        composeRule.waitUntil(timeoutMillis) {
            composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun assertRole(tag: String, role: Role) {
        composeRule.onNodeWithTag(tag)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, role))
    }

    private fun mapDescription(): String {
        composeRule.waitForIdle()
        return composeRule.onNodeWithTag("battle_map").fetchSemanticsNode()
            .config[SemanticsProperties.ContentDescription].joinToString(" ")
    }

    @Test
    fun escarmouche_expose_factions_et_difficulte_selectionnees() {
        vm.openSkirmish()
        setContent { SkirmishScreen(vm) }
        waitForTag("skirmish_player_faction_CONCORDE")

        composeRule.onNodeWithTag("skirmish_player_faction_CONCORDE")
            .assertIsSelected()
            .assertTextContains("Concorde", substring = true)
        assertRole("skirmish_player_faction_CONCORDE", Role.RadioButton)
        composeRule.onNodeWithTag("skirmish_player_faction_XYLAR").assertIsNotSelected()
        composeRule.onNodeWithTag("skirmish_enemy_faction_XYLAR").assertIsSelected()
        assertRole("skirmish_enemy_faction_XYLAR", Role.RadioButton)

        composeRule.onNodeWithTag("skirmish_difficulty_VETERAN")
            .performScrollTo()
            .assertIsSelected()
            .assertTextContains("Vétéran", substring = true)
        assertRole("skirmish_difficulty_VETERAN", Role.RadioButton)
        composeRule.onNodeWithTag("skirmish_difficulty_ELITE")
            .performScrollTo()
            .assertIsNotSelected()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("skirmish_difficulty_ELITE").assertIsSelected()
        composeRule.onNodeWithTag("skirmish_difficulty_VETERAN").assertIsNotSelected()
        assertEquals(AiDifficulty.ELITE, vm.skirmishConfig.difficulty)

        composeRule.onNodeWithTag("skirmish_player_faction_XYLAR")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("skirmish_player_faction_XYLAR").assertIsSelected()
        composeRule.onNodeWithTag("skirmish_player_faction_CONCORDE").assertIsNotSelected()
        assertEquals(Faction.XYLAR, vm.skirmishConfig.playerFaction)
    }

    @Test
    fun campagne_expose_onglets_selectionnes() {
        vm.openCampaign()
        setContent { CampaignScreen(vm) }
        waitForTag("tab_0")

        composeRule.onNodeWithTag("tab_0").assertIsSelected()
        assertRole("tab_0", Role.Tab)
        composeRule.onNodeWithTag("tab_1").assertIsNotSelected()
        assertRole("tab_1", Role.Tab)
        composeRule.onNodeWithTag("tab_2").assertIsNotSelected()

        composeRule.onNodeWithTag("tab_1").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("tab_1").assertIsSelected()
        composeRule.onNodeWithTag("tab_0").assertIsNotSelected()
        assertEquals(CampaignTab.SQUAD, vm.campaignTab)

        composeRule.onNodeWithTag("tab_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tab_2").assertIsSelected()
        assertEquals(CampaignTab.RECRUIT, vm.campaignTab)
    }

    @Test
    fun fenetre_de_reaction_expose_options_et_refus() {
        val catalog = Catalogue.jeu
        val mission = catalog.missionsTriees().first()
        val initial = BattleFactory.mission(catalog, TutorialScenario.roster(), mission)
        val target = initial.units.values.first { it.side == Side.PLAYER && it.alive }
        val options = listOf(
            ReactionOption(unitId = target.id, type = ReactionType.DODGE, cost = 1, reduction = 2),
            ReactionOption(unitId = target.id, type = ReactionType.RIPOSTE, cost = 2, power = 3),
        )
        val pending = PendingDecision.IncomingAttack(
            side = Side.PLAYER,
            attack = PendingAttack(
                attackerId = initial.units.values.first { it.side == Side.ENEMY && it.alive }.id,
                sourceId = "test",
                targetHex = target.pos,
                targetUnitId = target.id,
                power = 4,
                kind = DamageKind.SHOT,
            ),
            options = options,
            ripostePower = 3,
            riposteRange = 1,
        )
        val state = initial.copy(
            activeSide = Side.ENEMY,
            activeUnitId = null,
            pending = pending,
            reactionPoints = mapOf(Side.PLAYER to 1, Side.ENEMY to 0),
        )
        var chosen: ReactionOption? = null
        var declined = false

        setContent {
            ReactionWindowContent(
                state = state,
                pending = pending,
                catalog = catalog,
                onChoose = { chosen = it },
                onDecline = { declined = true },
            )
        }

        waitForTag("reaction_window")
        composeRule.onNodeWithTag("reaction_window").assertExists()
        composeRule.onNodeWithText("Fenêtre de réaction").assertExists()
        composeRule.onNodeWithTag("reaction_option_0").assertIsEnabled()
        composeRule.onNodeWithTag("reaction_option_1").assertIsNotEnabled()
        composeRule.onNodeWithTag("reaction_decline").assertIsEnabled()

        // Options désactivées lorsque la réserve est insuffisante (coût 2 > 1 point).
        composeRule.onNodeWithTag("reaction_option_0").performClick()
        assertEquals(options[0], chosen)
        composeRule.onNodeWithTag("reaction_option_1").performClick()
        assertEquals(options[0], chosen)
        composeRule.onNodeWithTag("reaction_decline").performClick()
        assertTrue(declined)
    }

    @Test
    fun tutoriel_selection_deplacement_attaque_et_journal_accessibles() {
        vm.startTutorial()
        setContent { BattleScreen(vm) }
        waitForTag("battle_map")
        waitForTag("tutorial_coach")
        composeRule.waitForIdle()

        val initialDescription = mapDescription()
        assertTrue(initialDescription.contains("Carte de bataille hexagonale."))
        assertTrue(initialDescription.contains("Manche 1."))
        assertTrue(initialDescription.contains("Tour du joueur."))
        assertTrue(initialDescription.contains("3 unités à activer."))
        assertTrue(initialDescription.contains("Panneau accessible"))

        composeRule.onNodeWithTag("tutorial_coach").assertExists()
        composeRule.onNodeWithText("Tutoriel · étape 1/8").assertExists()
        composeRule.onNodeWithText("Bienvenue dans Initiative").assertExists()
        composeRule.onNodeWithText("Continuer").performClick()
        composeRule.waitForIdle()
        assertEquals(TutorialStep.SELECT_UNIT, vm.tutorialCoach?.step)
        composeRule.onNodeWithText("Activez une unité").assertExists()

        // Sélection d'unité via le panneau accessible.
        waitForTag("open_accessible_panel")
        composeRule.onNodeWithTag("open_accessible_panel").performClick()
        waitForTag("accessible_panel")
        waitForTag("accessible_unit_1")
        composeRule.onNodeWithTag("accessible_unit_1").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("accessible_unit_1").assertIsSelected()
        assertEquals(TutorialStep.MOVE, vm.tutorialCoach?.step)
        assertNotNull(vm.battleUi.selectedUnitId)

        // Déplacement vers la première destination accessible (ordre de lecture).
        val destination = sortedForAccessibility(vm.highlights.reachable).first()
        val destinationTag = "accessible_destination_${destination.q}_${destination.r}"
        waitForTag(destinationTag)
        composeRule.onNodeWithTag(destinationTag).performScrollTo().assertExists().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("accessible_panel").assertDoesNotExist()
        assertEquals(TutorialStep.ATTACK, vm.tutorialCoach?.step)
        val afterMove = vm.battleState!!
        assertEquals(destination, afterMove.units.getValue(1).pos)
        assertEquals(1, Rules.paAvailable(afterMove, 1))

        // Ciblage puis confirmation d'une attaque via le panneau accessible.
        composeRule.onNodeWithTag("open_accessible_panel").performClick()
        waitForTag("accessible_panel")
        val attackHex = sortedForAccessibility(vm.highlights.attackTargets).first()
        val attackTag = "accessible_attack_${attackHex.q}_${attackHex.r}"
        waitForTag(attackTag)
        composeRule.onNodeWithTag(attackTag).performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("accessible_confirm_ok").assertExists().assertIsEnabled()
        composeRule.onNodeWithTag("accessible_confirm_cancel").assertExists()
        assertNotNull(vm.battleUi.pendingConfirm)

        // Annulation : retour aux choix sans quitter le panneau.
        composeRule.onNodeWithTag("accessible_confirm_cancel").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(null, vm.battleUi.pendingConfirm)
        composeRule.onNodeWithTag("accessible_panel").assertExists()
        composeRule.onNodeWithTag(attackTag).performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("accessible_confirm_ok").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            vm.tutorialCoach?.step != TutorialStep.ATTACK
        }
        composeRule.onNodeWithTag("accessible_panel").assertDoesNotExist()
        val step = vm.tutorialCoach?.step
        assertNotNull(step)
        assertTrue("Étape après attaque : $step", step!!.ordinal >= TutorialStep.PA_END.ordinal)
        // La fin d'activation bascule côté adverse ; le coach retient l'IA tant qu'il n'est pas acquitté.
        if (step == TutorialStep.ENEMY_REACTIONS) {
            assertTrue(vm.aiStartDeferred)
            assertFalse(vm.aiThinking)
        }

        // Bouton journal : état sélectionné exposé.
        composeRule.onNodeWithTag("battle_journal_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("battle_journal_toggle").assertIsSelected()
        composeRule.onNodeWithTag("battle_journal_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("battle_journal_toggle").assertIsNotSelected()
    }

    @Test
    fun escarmouche_choix_unite_destination_via_panneau_accessible() {
        vm.openSkirmish()
        vm.launchSkirmish()
        setContent { BattleScreen(vm) }
        waitForTag("battle_map")
        // Selon l'initiative, l'IA peut jouer le premier tour avant que le joueur choisisse une
        // unité. Si ce tour ouvre une fenêtre de réaction joueur, elle est déclinée pour rendre la
        // main (sinon l'attente ne se termine jamais sur les graines qui déclenchent une attaque).
        var fenetresReaction = 0
        while (fenetresReaction < 12) {
            composeRule.waitUntil(timeoutMillis = 30_000) {
                vm.battleState?.pending?.side == Side.PLAYER ||
                    (!vm.aiThinking &&
                        vm.battleState?.activeSide == Side.PLAYER &&
                        vm.highlights.activatableUnitIds.isNotEmpty())
            }
            if (!vm.aiThinking && vm.battleState?.pending?.side == Side.PLAYER) {
                waitForTag("reaction_decline")
                composeRule.onNodeWithTag("reaction_decline").performScrollTo().performClick()
                fenetresReaction++
                composeRule.waitForIdle()
                continue
            }
            if (!vm.aiThinking &&
                vm.battleState?.activeSide == Side.PLAYER &&
                vm.highlights.activatableUnitIds.isNotEmpty()
            ) {
                break
            }
        }
        waitForTag("battle_unit_tile_1")
        composeRule.waitForIdle()

        val summary = mapDescription()
        assertTrue(summary.contains("Carte de bataille hexagonale."))
        assertTrue(summary.contains("Panneau accessible"))

        // Les tuiles d'unité de la liste du bas exposent leur rôle et leur sélection.
        composeRule.onNodeWithTag("battle_unit_tile_1").assertIsNotSelected()
        assertRole("battle_unit_tile_1", Role.RadioButton)

        composeRule.onNodeWithTag("open_accessible_panel").performClick()
        waitForTag("accessible_panel")
        waitForTag("accessible_unit_1")
        composeRule.onNodeWithTag("accessible_unit_1").performScrollTo().performClick()
        composeRule.waitForIdle()

        val before = vm.battleState!!
        val unitBefore = before.units.getValue(1)
        val destination = sortedForAccessibility(vm.highlights.reachable).first()
        val destinationTag = "accessible_destination_${destination.q}_${destination.r}"
        waitForTag(destinationTag)
        composeRule
            .onNodeWithTag(destinationTag)
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("accessible_panel").assertDoesNotExist()
        val after = vm.battleState!!
        assertEquals(destination, after.units.getValue(1).pos)
        assertEquals(Rules.paAvailable(before, 1) - 1, Rules.paAvailable(after, 1))
        assertTrue(after.units.getValue(1).pos != unitBefore.pos)
    }
}
