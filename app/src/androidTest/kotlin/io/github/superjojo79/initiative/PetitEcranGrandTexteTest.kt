package io.github.superjojo79.initiative

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.superjojo79.initiative.engine.ai.AiDifficulty
import io.github.superjojo79.initiative.ui.AppScreen
import io.github.superjojo79.initiative.ui.AppViewModel
import io.github.superjojo79.initiative.ui.InitiativeApp
import io.github.superjojo79.initiative.ui.theme.InitiativeTheme
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Essai « petite taille d'écran / grand texte » : l'application est rendue dans une zone de
 * 320 × 480 dp avec un facteur de police de 2,0 (au lieu de la fenêtre complète de l'appareil),
 * puis les contrôles clés doivent rester atteignables au défilement.
 *
 * Ce test ne remplace pas une validation visuelle sur appareil réel : il détecte les crashes, les
 * contrôles absents de la composition et les zones non défilables. Les défauts de contraste ou de
 * retour à la ligne restent du ressort de #12 (accessibilité TalkBack) et d'une revue visuelle.
 */
@RunWith(AndroidJUnit4::class)
class PetitEcranGrandTexteTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var vm: AppViewModel

    @Before
    fun preparer() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        preferencesCampagne(application).edit().clear().commit()
        vm = AppViewModel(application)
    }

    @After
    fun nettoyer() {
        preferencesCampagne(ApplicationProvider.getApplicationContext()).edit().clear().commit()
    }

    @Test
    fun accueil_escarmouche_et_tutoriel_accessibles_en_petit_ecran_et_grand_texte() {
        composeRule.setContent {
            val densiteCourante = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(densiteCourante.density, fontScale = 2f)) {
                InitiativeTheme {
                    Box(Modifier.requiredSize(320.dp, 480.dp)) {
                        InitiativeApp(vm = vm)
                    }
                }
            }
        }

        // Accueil : le titre et les modes restent présents et atteignables au défilement.
        composeRule.onNodeWithText("INITIATIVE").assertExists()
        composeRule.onNodeWithText("Escarmouche").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitUntil(DELAI_ATTENTE_MS) { vm.screen == AppScreen.Skirmish }
        composeRule.onNodeWithText("Votre faction").assertExists()

        // Écran d'escarmouche : difficulté et bouton de lancement restent cliquables.
        composeRule.onNodeWithText("Recrue").performScrollTo().performClick()
        composeRule.waitUntil(DELAI_ATTENTE_MS) { vm.skirmishConfig.difficulty == AiDifficulty.RECRUIT }
        composeRule.onNodeWithText("Lancer l'escarmouche").performScrollTo().assertIsDisplayed()

        // Retour à l'accueil via l'en-tête, puis ouverture du tutoriel.
        composeRule.onNodeWithText("‹ Retour").performClick()
        composeRule.waitUntil(DELAI_ATTENTE_MS) { vm.screen == AppScreen.Home }
        composeRule.onNodeWithText("Tutoriel interactif").performScrollTo().performClick()
        composeRule.waitUntil(DELAI_ATTENTE_MS) { vm.screen == AppScreen.Battle && vm.tutorialCoach != null }
        composeRule.onNodeWithText("Tutoriel · étape 1/8").assertExists()
        composeRule.onNodeWithText("Continuer").assertExists()
        composeRule.onNodeWithText("Passer le tutoriel").assertExists()
    }
}
