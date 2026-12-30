package io.github.superjojo79.initiative.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.superjojo79.initiative.ui.screens.BattleScreen
import io.github.superjojo79.initiative.ui.screens.CampaignScreen
import io.github.superjojo79.initiative.ui.screens.CodexScreen
import io.github.superjojo79.initiative.ui.screens.HomeScreen
import io.github.superjojo79.initiative.ui.screens.ResultScreen
import io.github.superjojo79.initiative.ui.screens.SkirmishScreen
import io.github.superjojo79.initiative.ui.theme.Palette

/**
 * Racine de l'interface : navigation manuelle entre les écrans (état scellé porté par [AppViewModel]).
 * Le bouton retour système est intercepté pour chaque écran autre que l'accueil.
 */
@Composable
fun InitiativeApp(vm: AppViewModel = viewModel()) {
    BackHandler(enabled = vm.screen != AppScreen.Home) {
        vm.handleBack()
    }
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Palette.SpaceBlack,
    ) {
        when (vm.screen) {
            is AppScreen.Home -> HomeScreen(vm)
            is AppScreen.Campaign -> CampaignScreen(vm)
            is AppScreen.Skirmish -> SkirmishScreen(vm)
            is AppScreen.Codex -> CodexScreen(vm)
            is AppScreen.Battle -> BattleScreen(vm)
            is AppScreen.Result -> ResultScreen(vm)
        }
    }
}
