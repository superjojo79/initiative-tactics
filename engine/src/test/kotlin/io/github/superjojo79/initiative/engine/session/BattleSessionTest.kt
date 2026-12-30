package io.github.superjojo79.initiative.engine.session

import io.github.superjojo79.initiative.engine.ai.AiDifficulty
import io.github.superjojo79.initiative.engine.ai.AiFactory
import io.github.superjojo79.initiative.engine.battle.BattleFactory
import io.github.superjojo79.initiative.engine.battle.SkirmishConfig
import io.github.superjojo79.initiative.engine.catalog.Catalogue
import io.github.superjojo79.initiative.engine.model.Action
import io.github.superjojo79.initiative.engine.model.Faction
import io.github.superjojo79.initiative.engine.model.Side
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Tests d'orchestration de [BattleSession] : tour de l'IA, réactions du joueur, parties complètes. */
class BattleSessionTest {
    private val catalog = Catalogue.jeu

    private fun skirmish(seed: Long, difficulty: AiDifficulty = AiDifficulty.VETERAN): BattleSession {
        val state = BattleFactory.skirmish(
            catalog,
            SkirmishConfig(Faction.CONCORDE, Faction.XYLAR, difficulty, seed),
        )
        return BattleSession(catalog, state, Side.ENEMY, difficulty)
    }

    private fun playerTurnSession(): BattleSession {
        val base = skirmish(31L).state
        val state = base.copy(
            firstSide = Side.PLAYER,
            activeSide = Side.PLAYER,
            activeUnitId = null,
            pending = null,
        )
        return BattleSession(catalog, state, Side.ENEMY, AiDifficulty.VETERAN)
    }

    @Test
    fun `la difficulte demandee est exposee`() {
        val session = skirmish(5L, AiDifficulty.ELITE)
        assertThat(session.aiDifficulty()).isEqualTo(AiDifficulty.ELITE)
        assertThat(BattleSession(catalog, session.state).aiDifficulty()).isEqualTo(AiDifficulty.VETERAN)
    }

    @Test
    fun `stepAi et runAi ne font rien quand ce n'est pas au tour de l'IA`() {
        val session = playerTurnSession()
        assertThat(session.isAiTurn()).isFalse()
        assertThat(session.stepAi()).isNull()
        assertThat(session.runAi()).isEmpty()
        assertThat(session.playerReactionOptions()).isEmpty()
    }

    @Test
    fun `une action illegale est rejetee sans changer l'etat`() {
        val session = playerTurnSession()
        val avant = session.state
        val resultat = session.apply(Action.EndActivation(9999))
        assertThat(resultat.ok).isFalse()
        assertThat(resultat.error).isNotNull()
        assertThat(session.state).isSameAs(avant)
    }

    @Test
    fun `une partie IA contre IA se termine sur plusieurs graines`() {
        var reactionsJoueurTotal = 0
        for (seed in listOf(7L, 11L, 23L, 42L, 77L)) {
            val session = skirmish(seed, AiDifficulty.VETERAN)
            val iaJoueur = AiFactory.create(AiDifficulty.RECRUIT)
            var decisions = 0
            var reactionsJoueur = 0
            while (session.state.outcome == null && decisions < 6000) {
                if (session.isAiTurn()) {
                    val avant = session.state
                    val resultats = session.runAi()
                    assertThat(resultats).`as`("l'IA doit agir (graine %d)", seed).isNotEmpty()
                    assertThat(resultats).allMatch { it.ok }
                    decisions += resultats.size
                    assertThat(session.state).isNotSameAs(avant)
                } else {
                    val etat = session.state
                    val pending = etat.pending
                    val action = if (pending != null) {
                        // Fenêtre de réaction côté joueur : la session doit proposer exactement ces options.
                        assertThat(session.playerReactionOptions()).isEqualTo(pending.options)
                        assertThat(session.playerReactionOptions()).isNotEmpty()
                        val choix = iaJoueur.chooseReaction(etat, pending, catalog)
                        if (choix != null && choix in pending.options) {
                            reactionsJoueur++
                            Action.React(choix.unitId, choix.type)
                        } else {
                            Action.DeclineReaction
                        }
                    } else {
                        iaJoueur.chooseAction(etat, catalog)
                    }
                    val resultat = session.apply(action)
                    assertThat(resultat.ok).`as`("action joueur acceptee (graine %d, action %s)", seed, action).isTrue()
                    decisions++
                }
            }
            assertThat(decisions).`as`("borne de securite (graine %d)", seed).isLessThan(6000)
            assertThat(session.state.outcome).`as`("issue de la partie (graine %d)", seed).isNotNull()
            assertThat(session.isAiTurn()).isFalse()
            assertThat(session.stepAi()).isNull()
            reactionsJoueurTotal += reactionsJoueur
        }
        assertThat(reactionsJoueurTotal).`as`("des réactions ont été jouées côté joueur").isGreaterThan(0)
    }
}
