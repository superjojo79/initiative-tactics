package io.github.superjojo79.initiative

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import io.github.superjojo79.initiative.engine.model.Hex
import io.github.superjojo79.initiative.ui.AppViewModel
import io.github.superjojo79.initiative.ui.HexLayout

/**
 * Utilitaires partagés par les tests instrumentés de parcours (QA Android).
 *
 * Le parcours principal passe par le panneau accessible (#12) : boutons tagués pour les unités,
 * destinations et cibles. La carte de bataille reste un `Canvas` sans sémantique par case (elle
 * expose seulement un résumé `contentDescription` et le tag `battle_map`) : les helpers
 * géométriques calculent la position écran d'un hexagone avec [HexLayout] (le même calcul que la
 * vue) puis injectent un appui réel pour vérifier aussi le chemin tactile de la carte.
 * L'état exposé par [AppViewModel] sert d'oracle pour choisir des cases déterministes, sans lire ni
 * modifier le comportement de jeu.
 */

/** Tag du Canvas de la carte hexagonale (défini dans `HexMap.kt`, #12). */
internal const val TAG_CARTE: String = "battle_map"

/** Tag du panneau de sélection accessible et du bouton qui l'ouvre (#12). */
internal const val TAG_PANNEAU_ACCESSIBLE: String = "accessible_panel"
internal const val TAG_BOUTON_PANNEAU: String = "open_accessible_panel"

internal const val PREFS_CAMPAGNE: String = "initiative_campaign"
internal const val CLE_CAMPAGNE: String = "campaign_json_v1"
internal const val CLE_TUTORIEL_TERMINE: String = "tutorial_done"
internal const val CLE_CHECKPOINT: String = "battle_checkpoint_v1"
internal const val CLE_DERNIERE_TENTATIVE_RECOMPENSEE: String = "last_rewarded_attempt"

/** Délai maximal d'attente d'une transition d'interface sur émulateur (ms). */
internal const val DELAI_ATTENTE_MS: Long = 30_000

internal fun preferencesCampagne(context: Context): SharedPreferences =
    context.getSharedPreferences(PREFS_CAMPAGNE, Context.MODE_PRIVATE)

/** Attend qu'un texte soit présent dans l'arbre sémantique. */
internal fun ComposeTestRule.attendreTexte(
    texte: String,
    sousChaine: Boolean = false,
    delaiMs: Long = DELAI_ATTENTE_MS,
) {
    waitUntil(delaiMs) {
        onAllNodesWithText(texte, substring = sousChaine).fetchSemanticsNodes().isNotEmpty()
    }
}

/** Attend qu'un texte exact ait disparu de l'arbre sémantique. */
internal fun ComposeTestRule.attendreAbsenceTexte(
    texte: String,
    delaiMs: Long = DELAI_ATTENTE_MS,
) {
    waitUntil(delaiMs) {
        onAllNodesWithText(texte).fetchSemanticsNodes().isEmpty()
    }
}

/** Attend qu'un nœud portant [tag] soit présent dans l'arbre sémantique. */
internal fun ComposeTestRule.attendreTag(
    tag: String,
    delaiMs: Long = DELAI_ATTENTE_MS,
) {
    waitUntil(delaiMs) {
        onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }
}

/** Attend qu'un nœud portant [tag] ait disparu de l'arbre sémantique. */
internal fun ComposeTestRule.attendreAbsenceTag(
    tag: String,
    delaiMs: Long = DELAI_ATTENTE_MS,
) {
    waitUntil(delaiMs) {
        onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty()
    }
}

/** Attend qu'une condition d'état exposée par le ViewModel devienne vraie. */
internal fun ComposeTestRule.attendreEtat(
    delaiMs: Long = DELAI_ATTENTE_MS,
    condition: () -> Boolean,
) {
    waitUntil(delaiMs) { condition() }
}

/** Géométrie courante de la carte dessinée : nœud sémantique, disposition et densité. */
internal data class GeometrieCarte(
    val noeud: SemanticsNode,
    val layout: HexLayout,
    val largeur: Float,
    val hauteur: Float,
    val densite: Float,
)

/** Recalcule la disposition de la carte à partir de l'état courant (taille du Canvas, champ de bataille). */
internal fun ComposeTestRule.geometrieCarte(vm: AppViewModel): GeometrieCarte {
    val noeud = onNodeWithTag(TAG_CARTE).fetchSemanticsNode()
    val etat = checkNotNull(vm.battleState) { "Aucune bataille affichée" }
    val densite = noeud.layoutInfo.density.density
    val layout = HexLayout.fit(
        width = etat.battlefield.width,
        height = etat.battlefield.height,
        canvasWidth = noeud.size.width.toFloat(),
        canvasHeight = noeud.size.height.toFloat(),
        padding = 8f * densite,
    )
    return GeometrieCarte(noeud, layout, noeud.size.width.toFloat(), noeud.size.height.toFloat(), densite)
}

/** Position écran (repère local du Canvas) du centre de [hex], zoom et déplacement compris. */
internal fun GeometrieCarte.centreEcran(vm: AppViewModel, hex: Hex): Offset {
    val centre = layout.center(hex)
    return Offset(
        x = vm.mapPanX + vm.mapZoom * centre.x,
        y = vm.mapPanY + vm.mapZoom * centre.y,
    )
}

/**
 * Filtre les hexagones dont le centre tombe dans la zone utile du Canvas : ni sous les bords, ni
 * sous les boutons de zoom (en bas à droite). Retourne les hexagones triés par (q, r) pour rester
 * déterministe.
 */
internal fun ComposeTestRule.hexesTapables(vm: AppViewModel, hexes: Collection<Hex>): List<Hex> {
    val geo = geometrieCarte(vm)
    val marge = 14f * geo.densite
    val largeurZoom = 78f * geo.densite
    val hauteurZoom = 160f * geo.densite
    return hexes.mapNotNull { hex ->
        val point = geo.centreEcran(vm, hex)
        val dansCadre = point.x in marge..(geo.largeur - marge) && point.y in marge..(geo.hauteur - marge)
        val sousCommandesZoom = point.x > geo.largeur - largeurZoom && point.y > geo.hauteur - hauteurZoom
        if (dansCadre && !sousCommandesZoom) hex else null
    }.sortedWith(compareBy({ it.q }, { it.r }))
}

/** Injecte un appui réel sur le centre de [hex] dans le Canvas de la carte. */
internal fun ComposeTestRule.tapperHexe(vm: AppViewModel, hex: Hex) {
    val geo = geometrieCarte(vm)
    val point = geo.centreEcran(vm, hex)
    onNodeWithTag(TAG_CARTE).performTouchInput { click(point) }
}

/**
 * Choisit un hexagone cliquable parmi [hexes] (zone utile, ordre déterministe) et l'appuie.
 * Retourne l'hexagone effectivement touché.
 */
internal fun ComposeTestRule.tapperHexeSur(vm: AppViewModel, hexes: Collection<Hex>): Hex {
    require(hexes.isNotEmpty()) { "Aucun hexagone candidat à toucher" }
    val surs = hexesTapables(vm, hexes)
    val choisie = surs.firstOrNull()
        ?: hexes.sortedWith(compareBy({ it.q }, { it.r })).first()
    tapperHexe(vm, choisie)
    return choisie
}
