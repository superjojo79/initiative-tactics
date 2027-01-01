package io.github.superjojo79.initiative.engine.campaign

import io.github.superjojo79.initiative.engine.ai.AiDifficulty
import io.github.superjojo79.initiative.engine.battle.BattleFactory
import io.github.superjojo79.initiative.engine.catalog.Catalogue
import io.github.superjojo79.initiative.engine.model.Action
import io.github.superjojo79.initiative.engine.model.Hex
import io.github.superjojo79.initiative.engine.model.ReactionType
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.rules.Rules
import io.github.superjojo79.initiative.engine.session.BattleSession
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * Tests du checkpoint versionné de bataille (#13) : format, validation, rejeu déterministe jusqu'à
 * une fenêtre de réaction du joueur et idempotence de la récompense.
 */
class BattleCheckpointIoTest {

    private val catalog = Catalogue.jeu
    private val mission = catalog.missions.first { it.id == "m01_avant_poste" }
    private val campaign = CampaignRules.newCampaign()
    private val squad = CampaignRules.squadUnits(campaign).ifEmpty { campaign.roster }

    private fun newSession(): BattleSession {
        val initial = BattleFactory.mission(catalog, squad, mission)
        return BattleSession(catalog, initial, aiSide = Side.ENEMY, difficulty = AiDifficulty.VETERAN)
    }

    /**
     * Joue la mission jusqu'à ce que le joueur doive réagir (fenêtre de réaction) ou que la bataille
     * soit terminée ; renvoie les actions appliquées dans l'ordre.
     */
    private fun playUntilPlayerReaction(session: BattleSession): List<Action> {
        val actions = mutableListOf<Action>()
        var guard = 0
        while (guard < 1500 && session.state.outcome == null) {
            val st = session.state
            val pending = st.pending
            if (pending != null && pending.side == Side.PLAYER) break
            when {
                pending != null -> {
                    val step = session.stepAiWithAction() ?: break
                    assertThat(step.result.ok).isTrue()
                    actions += step.action
                }
                session.isAiTurn() -> {
                    val step = session.stepAiWithAction() ?: break
                    assertThat(step.result.ok).isTrue()
                    actions += step.action
                }
                else -> {
                    val unitId = st.activeUnitId
                        ?: Rules.activatableUnits(st, Side.PLAYER).firstOrNull()
                        ?: break
                    val action = Action.EndActivation(unitId)
                    assertThat(session.apply(action).ok).isTrue()
                    actions += action
                }
            }
            guard++
        }
        return actions
    }

    private fun checkpoint(actions: List<Action>, attemptId: String = "tentative-1") = BattleCheckpoint(
        attemptId = attemptId,
        missionId = mission.id,
        difficulty = AiDifficulty.VETERAN.name,
        units = squad,
        actions = actions.map(BattleCheckpointIo::encodeAction),
    )

    @Test
    fun `encode puis decode conserve un checkpoint valide`() {
        val original = checkpoint(listOf(Action.EndActivation(1), Action.DeclineReaction))
        val decoded = BattleCheckpointIo.decode(BattleCheckpointIo.encode(original))
        assertThat(decoded).isEqualTo(CheckpointDecode.Valid(original))
        assertThat(original.version).isEqualTo(BattleCheckpointIo.VERSION)
    }

    @Test
    fun `decode rejette les checkpoints vides, illisibles, d'une autre version ou incoherents`() {
        assertThat(BattleCheckpointIo.decode("")).isInstanceOf(CheckpointDecode.Invalid::class.java)
        assertThat(BattleCheckpointIo.decode("   ")).isInstanceOf(CheckpointDecode.Invalid::class.java)
        assertThat(BattleCheckpointIo.decode("{pas du json")).isInstanceOf(CheckpointDecode.Invalid::class.java)

        val unknownVersion = checkpoint(emptyList()).copy(version = 99)
        val invalidVersion = BattleCheckpointIo.decode(BattleCheckpointIo.encode(unknownVersion))
        assertThat(invalidVersion).isEqualTo(CheckpointDecode.Invalid("version de checkpoint inconnue (99)"))

        val blankAttempt = checkpoint(emptyList()).copy(attemptId = " ")
        assertThat(BattleCheckpointIo.decode(BattleCheckpointIo.encode(blankAttempt)))
            .isEqualTo(CheckpointDecode.Invalid("identifiant de tentative manquant"))

        val blankMission = checkpoint(emptyList()).copy(missionId = "")
        assertThat(BattleCheckpointIo.decode(BattleCheckpointIo.encode(blankMission)))
            .isEqualTo(CheckpointDecode.Invalid("mission manquante"))

        val emptySquad = checkpoint(emptyList()).copy(units = emptyList())
        assertThat(BattleCheckpointIo.decode(BattleCheckpointIo.encode(emptySquad)))
            .isEqualTo(CheckpointDecode.Invalid("escouade invalide"))

        val tooMany = checkpoint(emptyList()).copy(
            units = List(CampaignRules.MAX_ROSTER + 1) { squad.first().copy(id = it) },
        )
        assertThat(BattleCheckpointIo.decode(BattleCheckpointIo.encode(tooMany)))
            .isEqualTo(CheckpointDecode.Invalid("escouade invalide"))

        val unknownArchetype = checkpoint(emptyList()).copy(
            units = listOf(squad.first().copy(archetypeId = "archetype_inconnu")),
        )
        assertThat(BattleCheckpointIo.decode(BattleCheckpointIo.encode(unknownArchetype)))
            .isEqualTo(CheckpointDecode.Invalid("archétype inconnu"))

        val tooLong = checkpoint(List(BattleCheckpointIo.MAX_ACTIONS + 1) { Action.DeclineReaction })
        assertThat(BattleCheckpointIo.decode(BattleCheckpointIo.encode(tooLong)))
            .isEqualTo(CheckpointDecode.Invalid("historique d'actions trop long"))
    }

    @Test
    fun `encodeAction et decodeAction font un aller-retour pour toutes les actions`() {
        val actions = listOf(
            Action.Move(3, Hex(2, -1)),
            Action.Attack(4, Hex(-2, 5)),
            Action.UseAbility(5, "tir_rafale", Hex(0, 0)),
            Action.Interact(6, Hex(1, 1)),
            Action.EndActivation(7),
            Action.React(8, ReactionType.OVERWATCH),
            Action.React(9, ReactionType.EMERGENCY_SHIELD),
            Action.DeclineReaction,
        )
        for (action in actions) {
            val token = BattleCheckpointIo.encodeAction(action)
            assertThat(token).doesNotContain("\n")
            assertThat(BattleCheckpointIo.decodeAction(token)).isEqualTo(action)
        }
        assertThat(BattleCheckpointIo.decodeAction("X|1")).isNull()
        assertThat(BattleCheckpointIo.decodeAction("M|1|2")).isNull()
        assertThat(BattleCheckpointIo.decodeAction("R|1|INCONNU")).isNull()
        assertThat(BattleCheckpointIo.decodeAction("U|1||0|0")).isNull()
        assertThat(BattleCheckpointIo.decodeAction("")).isNull()
    }

    @Test
    fun `resume rejette une mission, une difficulte ou des actions invalides`() {
        val base = checkpoint(emptyList())
        assertThat(BattleCheckpointIo.resume(catalog, base.copy(missionId = "inconnue")))
            .isEqualTo(CheckpointResume.Unavailable("mission inconnue"))
        assertThat(BattleCheckpointIo.resume(catalog, base.copy(difficulty = "DIVIN")))
            .isEqualTo(CheckpointResume.Unavailable("difficulté d'IA inconnue"))
        assertThat(BattleCheckpointIo.resume(catalog, base.copy(actions = listOf("n'importe quoi"))))
            .isEqualTo(CheckpointResume.Unavailable("action invalide à l'étape 1"))
        // Fin d'activation d'une unité inexistante : le moteur refuse l'action au rejeu.
        assertThat(BattleCheckpointIo.resume(catalog, base.copy(actions = listOf("E|9999"))))
            .isInstanceOf(CheckpointResume.Unavailable::class.java)
        // Version altérée : refusée avant tout rejeu.
        assertThat(BattleCheckpointIo.resume(catalog, base.copy(version = 7)))
            .isEqualTo(CheckpointResume.Unavailable("version de checkpoint inconnue (7)"))
    }

    @Test
    fun `resume reconstruit exactement la bataille a une fenetre de reaction du joueur`() {
        val original = newSession()
        val actions = playUntilPlayerReaction(original)
        val state = original.state
        // La mission m01 amène bien une fenêtre de réaction du joueur (surveillance ou esquive).
        assertThat(state.pending).isNotNull()
        assertThat(state.pending?.side).isEqualTo(Side.PLAYER)
        assertThat(original.playerReactionOptions()).isNotEmpty()
        assertThat(actions).isNotEmpty()

        // Rejeu complet : l'état reconstruit est identique, fenêtre de réaction comprise.
        val resumed = BattleCheckpointIo.resume(catalog, checkpoint(actions))
        assertThat(resumed).isInstanceOf(CheckpointResume.Ready::class.java)
        val ready = resumed as CheckpointResume.Ready
        assertThat(ready.mission.id).isEqualTo(mission.id)
        assertThat(ready.session.state).isEqualTo(state)
        assertThat(ready.session.state.pending).isEqualTo(state.pending)
        assertThat(ready.session.playerReactionOptions()).isEqualTo(original.playerReactionOptions())

        // Rejeu partiel (checkpoint écrit juste avant la dernière action) puis action finale :
        // même état, ce qui correspond à une mort du processus pendant la fenêtre de réaction.
        val prefix = actions.dropLast(1)
        val partial = BattleCheckpointIo.resume(catalog, checkpoint(prefix)) as CheckpointResume.Ready
        assertThat(partial.session.state).isNotEqualTo(state)
        assertThat(partial.session.apply(actions.last()).ok).isTrue()
        assertThat(partial.session.state).isEqualTo(state)
    }

    @Test
    fun `isAlreadyRewarded n'est vrai que pour la meme tentative non vide`() {
        assertThat(BattleCheckpointIo.isAlreadyRewarded("t-1", "t-1")).isTrue()
        assertThat(BattleCheckpointIo.isAlreadyRewarded("t-1", "t-2")).isFalse()
        assertThat(BattleCheckpointIo.isAlreadyRewarded(null, "t-1")).isFalse()
        assertThat(BattleCheckpointIo.isAlreadyRewarded("t-1", null)).isFalse()
        assertThat(BattleCheckpointIo.isAlreadyRewarded("t-1", " ")).isFalse()
        assertThat(BattleCheckpointIo.isAlreadyRewarded("", "")).isFalse()
    }
}
