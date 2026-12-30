package io.github.superjojo79.initiative.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Tests des modèles d'état d'écran et des petites fonctions utilitaires. */
class AppStateTest {

    @Test
    fun `randomSeed reste dans les bornes positives lisibles`() {
        repeat(200) {
            val seed = randomSeed()
            assertTrue(seed in 1L until 1_000_000_000L, "graine hors bornes : $seed")
        }
    }

    @Test
    fun `les ecrans scelles sont distincts`() {
        val screens: List<AppScreen> = listOf(
            AppScreen.Home,
            AppScreen.Campaign,
            AppScreen.Skirmish,
            AppScreen.Codex,
            AppScreen.Battle,
            AppScreen.Result,
        )
        assertEquals(6, screens.toSet().size)
        assertNotEquals(AppScreen.Home, AppScreen.Battle)
        assertEquals(AppScreen.Home, AppScreen.Home)
    }

    @Test
    fun `les onglets de campagne sont libelles en francais`() {
        assertEquals(listOf("Missions", "Escouade", "Recrutement"), CampaignTab.entries.map { it.label })
    }

    @Test
    fun `le resume de resultat a des valeurs par defaut neutres`() {
        val summary = BattleResultSummary(
            victory = true,
            title = "Test",
            campaignMode = false,
            rounds = 3,
            totalDamage = 12,
            kills = 2,
        )
        assertEquals(0, summary.credits)
        assertEquals(0, summary.alloys)
        assertEquals(0, summary.cores)
        assertTrue(summary.xpGains.isEmpty())
        assertEquals(null, summary.skirmishConfig)
        assertEquals(null, summary.missionId)
        assertEquals(null, summary.note)
    }

    @Test
    fun `xp display conserve le niveau et la montee`() {
        val xp = XpDisplay(unitId = 4, name = "Sergent", xp = 150, newLevel = 3, leveledUp = true)
        assertEquals(4, xp.unitId)
        assertEquals(150, xp.xp)
        assertEquals(3, xp.newLevel)
        assertTrue(xp.leveledUp)
    }
}
