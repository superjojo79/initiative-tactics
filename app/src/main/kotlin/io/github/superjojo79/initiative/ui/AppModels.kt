package io.github.superjojo79.initiative.ui

import io.github.superjojo79.initiative.engine.battle.SkirmishConfig
import io.github.superjojo79.initiative.engine.catalog.MissionDef
import kotlin.random.Random

/** Écrans de l'application (navigation manuelle par état scellé). */
sealed interface AppScreen {
    data object Home : AppScreen
    data object Campaign : AppScreen
    data object Skirmish : AppScreen
    data object Codex : AppScreen
    data object Battle : AppScreen
    data object Result : AppScreen
}

/** Onglets de l'écran Campagne. */
enum class CampaignTab(val label: String) {
    MISSIONS("Missions"),
    SQUAD("Escouade"),
    RECRUIT("Recrutement"),
}

/** Origine d'une bataille en cours (campagne, escarmouche ou tutoriel). */
sealed interface BattleOrigin {
    data class CampaignMission(val mission: MissionDef) : BattleOrigin
    data class SkirmishBattle(val config: SkirmishConfig) : BattleOrigin
    /** Bataille guidée du tutoriel : aucune incidence sur la campagne. */
    data object Tutorial : BattleOrigin
}

/** Gain d'XP affiché sur l'écran de résultat. */
data class XpDisplay(
    val unitId: Int,
    val name: String,
    val xp: Int,
    val newLevel: Int,
    val leveledUp: Boolean,
)

/** Résumé affiché sur l'écran de résultat. */
data class BattleResultSummary(
    val victory: Boolean,
    val title: String,
    val campaignMode: Boolean,
    val rounds: Int,
    val totalDamage: Int,
    val kills: Int,
    val credits: Int = 0,
    val alloys: Int = 0,
    val cores: Int = 0,
    val xpGains: List<XpDisplay> = emptyList(),
    val skirmishConfig: SkirmishConfig? = null,
    val missionId: String? = null,
    val note: String? = null,
    val tutorialMode: Boolean = false,
)

/**
 * Bataille de campagne interrompue, proposée à la reprise au démarrage (#13).
 *
 * @property missionId identifiant de la mission à reprendre.
 * @property missionTitle titre lisible de la mission.
 * @property round manche à laquelle la bataille reprendra.
 * @property awaitingReaction `true` si la reprise retombe sur une fenêtre de réaction du joueur.
 * @property battleFinished `true` si la bataille était terminée sans que la récompense soit réglée.
 */
data class PendingBattleResume(
    val missionId: String,
    val missionTitle: String,
    val round: Int,
    val awaitingReaction: Boolean,
    val battleFinished: Boolean = false,
)

/** Génère une graine de carte positive et lisible. */
fun randomSeed(): Long = Random.nextLong(1L, 1_000_000_000L)
