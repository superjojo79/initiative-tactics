package io.github.superjojo79.initiative.engine.ai

import io.github.superjojo79.initiative.engine.battle.BattleFactory
import io.github.superjojo79.initiative.engine.battle.SkirmishConfig
import io.github.superjojo79.initiative.engine.catalog.Catalogue
import io.github.superjojo79.initiative.engine.catalog.Catalog
import io.github.superjojo79.initiative.engine.model.Action
import io.github.superjojo79.initiative.engine.model.BattleOutcome
import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.engine.model.Faction
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.rules.Rules
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * Tests de contrat et de non-régression des IA : toutes les actions proposées doivent être acceptées par
 * [Rules.apply], les parties IA contre IA doivent se terminer, les décisions doivent être déterministes, et
 * l'IA Élite doit battre nettement l'IA Recrue sur un tournoi à graines fixées.
 */
class AiTest {

    private data class GameRecord(val state: BattleState, val decisions: Int)

    private fun newSkirmish(
        catalog: Catalog,
        seed: Long,
        playerFaction: Faction = Faction.CONCORDE,
        enemyFaction: Faction = Faction.XYLAR,
    ): BattleState = BattleFactory.skirmish(
        catalog,
        SkirmishConfig(
            playerFaction = playerFaction,
            enemyFaction = enemyFaction,
            difficulty = AiDifficulty.VETERAN,
            seed = seed,
        ),
    )

    /**
     * Joue une partie complète IA contre IA en pilotant directement les règles, ce qui permet de donner une IA
     * différente à chaque camp. Vérifie à chaque décision la légalité de l'action proposée et son acceptation par
     * [Rules.apply]. Échoue si la partie ne se termine pas avant [maxDecisions].
     */
    private fun playGame(
        playerAi: Ai,
        enemyAi: Ai,
        seed: Long,
        maxDecisions: Int = 5000,
        playerFaction: Faction = Faction.CONCORDE,
        enemyFaction: Faction = Faction.XYLAR,
    ): GameRecord {
        val catalog = Catalogue.jeu
        var state = newSkirmish(catalog, seed, playerFaction, enemyFaction)
        var decisions = 0
        while (state.outcome == null && decisions < maxDecisions) {
            val pending = state.pending
            val action: Action
            if (pending != null) {
                val ai = if (pending.side == Side.PLAYER) playerAi else enemyAi
                val choice = ai.chooseReaction(state, pending, catalog)
                if (choice != null) {
                    assertThat(pending.options)
                        .describedAs("Réaction %s absente des options %s (graine %s)", choice, pending.options, seed)
                        .contains(choice)
                }
                action = if (choice != null) Action.React(choice.unitId, choice.type) else Action.DeclineReaction
            } else {
                val ai = if (state.activeSide == Side.PLAYER) playerAi else enemyAi
                val before = state.copy()
                action = ai.chooseAction(state, catalog)
                assertThat(state)
                    .describedAs("chooseAction ne doit pas muter l'état")
                    .isEqualTo(before)
            }
            val result = Rules.apply(state, action, catalog)
            assertThat(result.ok)
                .describedAs(
                    "Action rejetée [%s] pour le camp %s (graine %s, décision %s) : %s",
                    action,
                    pending?.side ?: state.activeSide,
                    seed,
                    decisions,
                    result.error,
                )
                .isTrue()
            state = result.state!!
            decisions++
        }
        assertThat(state.outcome)
            .describedAs("Partie non terminée après %s décisions (graine %s)", decisions, seed)
            .isNotNull()
        return GameRecord(state, decisions)
    }

    @Test
    fun `les actions de chaque niveau d'IA sont legales et les parties se terminent`() {
        val matchups = listOf(
            Triple(AiDifficulty.RECRUIT, AiDifficulty.RECRUIT, 11L),
            Triple(AiDifficulty.VETERAN, AiDifficulty.VETERAN, 12L),
            Triple(AiDifficulty.ELITE, AiDifficulty.ELITE, 13L),
            Triple(AiDifficulty.ELITE, AiDifficulty.RECRUIT, 14L),
        )
        for ((playerDifficulty, enemyDifficulty, seed) in matchups) {
            val record = playGame(
                AiFactory.create(playerDifficulty),
                AiFactory.create(enemyDifficulty),
                seed,
            )
            assertThat(record.state.outcome)
                .describedAs("Issue attendue VICTORY ou DEFEAT")
                .isIn(BattleOutcome.VICTORY, BattleOutcome.DEFEAT)
            assertThat(record.decisions).isLessThan(5000)
        }
    }

    @Test
    fun `meme etat produit la meme action`() {
        val catalog = Catalogue.jeu
        val initial = newSkirmish(catalog, 4242L)
        for (difficulty in AiDifficulty.entries) {
            val first = AiFactory.create(difficulty)
            val second = AiFactory.create(difficulty)
            val action1 = first.chooseAction(initial, catalog)
            val action2 = second.chooseAction(initial, catalog)
            assertThat(action2)
                .describedAs("Déterminisme de chooseAction (%s)", difficulty)
                .isEqualTo(action1)
        }

        // On joue quelques décisions pour rencontrer des décisions en attente (réactions) et comparer aussi celles-ci.
        val elite = EliteAi()
        val veteran = VeteranAi()
        var state = initial
        var steps = 0
        while (state.outcome == null && steps < 120) {
            val pending = state.pending
            if (pending != null) {
                val ai = if (pending.side == Side.PLAYER) elite else veteran
                val other = if (pending.side == Side.PLAYER) EliteAi() else VeteranAi()
                val choice1 = ai.chooseReaction(state, pending, catalog)
                val choice2 = other.chooseReaction(state, pending, catalog)
                assertThat(choice2)
                    .describedAs("Déterminisme de chooseReaction (étape %s)", steps)
                    .isEqualTo(choice1)
                if (choice1 != null) {
                    assertThat(pending.options).contains(choice1)
                }
                val reaction = if (choice1 != null) {
                    Action.React(choice1.unitId, choice1.type)
                } else {
                    Action.DeclineReaction
                }
                val result = Rules.apply(state, reaction, catalog)
                assertThat(result.ok).describedAs("Réaction rejetée : %s", result.error).isTrue()
                state = result.state!!
            } else {
                val activeIsPlayer = state.activeSide == Side.PLAYER
                val action1 = (if (activeIsPlayer) elite else veteran).chooseAction(state, catalog)
                val action2 = (if (activeIsPlayer) EliteAi() else VeteranAi()).chooseAction(state, catalog)
                assertThat(action2)
                    .describedAs("Déterminisme de chooseAction en cours de partie (étape %s)", steps)
                    .isEqualTo(action1)
                val result = Rules.apply(state, action1, catalog)
                assertThat(result.ok).describedAs("Action rejetée : %s", result.error).isTrue()
                state = result.state!!
            }
            steps++
        }
    }

    @Test
    fun `elite bat recrue significativement plus souvent`() {
        val seeds = listOf(101L, 102L, 103L, 104L, 105L, 106L)
        var eliteWins = 0
        var recruitWins = 0
        for ((index, seed) in seeds.withIndex()) {
            // Miroir CONCORDE contre CONCORDE pour neutraliser l'asymétrie de faction, avec alternance du camp
            // de l'Élite : PLAYER sur les graines paires, ENEMY sur les impaires.
            val eliteIsPlayer = index % 2 == 0
            val playerAi: Ai = if (eliteIsPlayer) EliteAi() else RecruitAi()
            val enemyAi: Ai = if (eliteIsPlayer) RecruitAi() else EliteAi()
            val record = playGame(
                playerAi,
                enemyAi,
                seed,
                playerFaction = Faction.CONCORDE,
                enemyFaction = Faction.CONCORDE,
            )
            val playerWon = record.state.outcome == BattleOutcome.VICTORY
            val eliteWon = if (eliteIsPlayer) playerWon else !playerWon
            if (eliteWon) eliteWins++ else recruitWins++
        }
        assertThat(eliteWins)
            .describedAs("Victoires de l'Élite sur %s parties (Recrue : %s)", seeds.size, recruitWins)
            .isGreaterThanOrEqualTo(4)
        assertThat(eliteWins).isGreaterThan(recruitWins)
    }
}
