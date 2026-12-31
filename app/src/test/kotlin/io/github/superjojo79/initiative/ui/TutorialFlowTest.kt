package io.github.superjojo79.initiative.ui

import io.github.superjojo79.initiative.engine.battle.BattleFactory
import io.github.superjojo79.initiative.engine.catalog.Catalog
import io.github.superjojo79.initiative.engine.catalog.Catalogue
import io.github.superjojo79.initiative.engine.model.BattleOutcome
import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.engine.model.DamageKind
import io.github.superjojo79.initiative.engine.model.GameEvent
import io.github.superjojo79.initiative.engine.model.Hex
import io.github.superjojo79.initiative.engine.model.PendingAttack
import io.github.superjojo79.initiative.engine.model.PendingDecision
import io.github.superjojo79.initiative.engine.model.ReactionOption
import io.github.superjojo79.initiative.engine.model.ReactionType
import io.github.superjojo79.initiative.engine.model.Side
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Tests de la machine d'étapes du tutoriel interactif ([TutorialCoach] et [TutorialStep]).
 * Les états de bataille sont de vrais états produits par [BattleFactory.mission] sur la première
 * mission du catalogue, sans fixture du moteur.
 */
class TutorialFlowTest {

    private val catalog: Catalog = Catalogue.jeu
    private val mission = catalog.missionsTriees().first()
    private val initial: BattleState = BattleFactory.mission(catalog, TutorialScenario.roster(), mission)

    // Unités joueur : ids 1 à 3 (Légionnaire, Sapeur, Éclaireur) ; adversaires : ids 4 à 6.
    private val playerUnitId = 1
    private val enemyUnitId = 4

    private fun playerTurn(activeUnitId: Int? = null): BattleState =
        initial.copy(activeSide = Side.PLAYER, activeUnitId = activeUnitId)

    private fun enemyTurn(pending: PendingDecision? = null): BattleState =
        initial.copy(activeSide = Side.ENEMY, activeUnitId = null, pending = pending)

    private fun moveEvent(unitId: Int): GameEvent.UnitMoved =
        GameEvent.UnitMoved(unitId, Hex(0, 2), Hex(1, 2), listOf(Hex(1, 2)))

    private fun attackEvent(
        attackerId: Int,
        isReaction: Boolean = false,
    ): GameEvent.AttackResolved = GameEvent.AttackResolved(
        attackerId = attackerId,
        targetHex = Hex(1, 2),
        targetUnitId = null,
        sourceId = "test",
        sourceName = "Test",
        power = 3,
        cover = 0,
        reduction = 0,
        armorApplied = 0,
        shieldAbsorbed = 0,
        hpLost = 2,
        totalDamage = 2,
        targetDestroyed = false,
        isReaction = isReaction,
    )

    private fun enemyReactionEvent(): GameEvent.ReactionUsed =
        GameEvent.ReactionUsed(unitId = enemyUnitId, type = ReactionType.DODGE, cost = 1)

    private fun playerWindow(
        options: List<ReactionOption> = listOf(
            ReactionOption(unitId = playerUnitId, type = ReactionType.DODGE, cost = 1, reduction = 2),
        ),
    ): PendingDecision.AfterMove = PendingDecision.AfterMove(
        side = Side.PLAYER,
        movedUnitId = enemyUnitId,
        options = options,
    )

    private fun enemyWindow(): PendingDecision.IncomingAttack {
        // Fenêtre de réaction adverse (l'IA doit décider) : ne doit jamais retarder l'IA.
        val attack = PendingAttack(
            attackerId = playerUnitId,
            sourceId = "test",
            targetHex = Hex(0, 2),
            targetUnitId = enemyUnitId,
            power = 3,
            kind = DamageKind.SHOT,
        )
        return PendingDecision.IncomingAttack(
            side = Side.ENEMY,
            attack = attack,
            options = listOf(ReactionOption(unitId = enemyUnitId, type = ReactionType.DODGE, cost = 1)),
        )
    }

    /** Coach avancé jusqu'à l'étape MOVE (intro passée, unité joueur sélectionnée). */
    private fun coachAtMove(): TutorialCoach = TutorialCoach()
        .next()
        .observe(
            state = playerTurn(),
            ui = BattleUiState(selectedUnitId = playerUnitId),
            events = emptyList(),
        )

    /** Coach avancé jusqu'à l'étape ATTACK (déplacement joueur observé). */
    private fun coachAtAttack(): TutorialCoach = coachAtMove()
        .observe(
            state = playerTurn(),
            ui = BattleUiState(selectedUnitId = playerUnitId),
            events = listOf(moveEvent(playerUnitId)),
        )

    /** Coach avancé jusqu'à l'étape PA_END (attaque joueur résolue). */
    private fun coachAtPaEnd(): TutorialCoach = coachAtAttack()
        .observe(
            state = playerTurn(),
            ui = BattleUiState(selectedUnitId = playerUnitId),
            events = listOf(attackEvent(playerUnitId)),
        )

    /** Coach arrivé à l'étape ENEMY_REACTIONS, affichée au premier tour adverse. */
    private fun coachAtEnemyBriefing(): TutorialCoach = coachAtPaEnd()
        .observe(
            state = playerTurn(),
            ui = BattleUiState(selectedUnitId = playerUnitId),
            events = listOf(GameEvent.ActivationEnded(playerUnitId)),
        )
        .observe(state = enemyTurn(), ui = BattleUiState(), events = emptyList())

    /** Coach à l'étape ENVIRONMENT, panneau visible au retour du tour du joueur. */
    private fun coachAtEnvironment(): TutorialCoach = coachAtEnemyBriefing()
        .next()
        .observe(state = playerTurn(), ui = BattleUiState(), events = emptyList())

    @Test
    fun scenario_uses_first_mission_and_starter_trio() {
        assertEquals("m01_avant_poste", mission.id)
        assertEquals("Avant-poste silencieux", mission.title.fr)
        assertEquals(9, initial.battlefield.width)
        assertEquals(7, initial.battlefield.height)
        val players = initial.units.values.filter { it.side == Side.PLAYER }.map { it.id }.sorted()
        val enemies = initial.units.values.filter { it.side == Side.ENEMY }.map { it.id }.sorted()
        assertEquals(listOf(1, 2, 3), players)
        assertEquals(listOf(4, 5, 6), enemies)
        assertEquals(Side.PLAYER, initial.activeSide)
        assertEquals(3, TutorialScenario.roster().size)
        assertEquals("Tutoriel — Avant-poste silencieux", TutorialScenario.RESULT_TITLE)
        assertEquals(8, TutorialCoach().totalSteps)
    }

    @Test
    fun nominal_sequence_reaches_free_play() {
        // Départ : étape d'information INTRO, panneau visible.
        var coach = TutorialCoach()
        assertEquals(TutorialStep.INTRO, coach.step)
        assertEquals(1, coach.stepIndex)
        assertEquals(TutorialStep.entries.size, coach.totalSteps)
        assertTrue(coach.panelVisible)
        assertFalse(coach.isFinished)

        // L'observation seule ne fait pas avancer une étape d'information.
        coach = coach.observe(playerTurn(), BattleUiState(), emptyList())
        assertEquals(TutorialStep.INTRO, coach.step)

        // « Continuer » → sélection de l'unité.
        coach = coach.next()
        assertEquals(TutorialStep.SELECT_UNIT, coach.step)
        coach = coach.observe(playerTurn(), BattleUiState(selectedUnitId = playerUnitId), emptyList())
        assertEquals(TutorialStep.MOVE, coach.step)

        // Déplacement joueur.
        coach = coach.observe(
            playerTurn(),
            BattleUiState(selectedUnitId = playerUnitId),
            listOf(moveEvent(playerUnitId)),
        )
        assertEquals(TutorialStep.ATTACK, coach.step)

        // Attaque joueur résolue.
        coach = coach.observe(
            playerTurn(),
            BattleUiState(selectedUnitId = playerUnitId),
            listOf(attackEvent(playerUnitId)),
        )
        assertEquals(TutorialStep.PA_END, coach.step)

        // Fin d'activation : l'étape ENEMY_REACTIONS est préparée mais reste masquée tant que le
        // tour adverse n'a pas réellement commencé.
        coach = coach.observe(
            playerTurn(),
            BattleUiState(selectedUnitId = playerUnitId),
            listOf(GameEvent.ActivationEnded(playerUnitId)),
        )
        assertEquals(TutorialStep.ENEMY_REACTIONS, coach.step)
        assertFalse(coach.panelVisible)
        assertFalse(coach.shouldDeferAi(playerTurn()))

        // Premier tour adverse : l'info s'affiche et l'IA est retenue tant que « Continuer » n'a
        // pas été touché.
        coach = coach.observe(enemyTurn(), BattleUiState(), emptyList())
        assertEquals(TutorialStep.ENEMY_REACTIONS, coach.step)
        assertTrue(coach.panelVisible)
        assertTrue(coach.shouldDeferAi(enemyTurn()))

        // « Continuer » : ENVIRONMENT devient l'étape courante mais reste masquée ; l'IA peut agir.
        coach = coach.next()
        assertEquals(TutorialStep.ENVIRONMENT, coach.step)
        assertFalse(coach.panelVisible)
        assertFalse(coach.shouldDeferAi(enemyTurn()))

        // L'IA joue : l'étape reste masquée pendant tout le tour adverse.
        coach = coach.observe(enemyTurn(), BattleUiState(), listOf(moveEvent(enemyUnitId)))
        assertEquals(TutorialStep.ENVIRONMENT, coach.step)
        assertFalse(coach.panelVisible)

        // Retour au tour du joueur : le panneau ENVIRONMENT apparaît.
        coach = coach.observe(playerTurn(), BattleUiState(), emptyList())
        assertEquals(TutorialStep.ENVIRONMENT, coach.step)
        assertTrue(coach.panelVisible)
        coach = coach.observe(playerTurn(), BattleUiState(), listOf(moveEvent(playerUnitId)))
        assertTrue(coach.panelVisible)

        // Info environnement puis message final.
        coach = coach.next()
        assertEquals(TutorialStep.FREE_PLAY, coach.step)
        assertEquals(coach.totalSteps, coach.stepIndex)
        assertTrue(coach.panelVisible)
        assertFalse(coach.isFinished)
        assertFalse(coach.shouldDeferAi(enemyTurn()))

        // « Compris » referme le coach sans toucher à la bataille.
        assertEquals(TutorialStep.FREE_PLAY, coach.next().step)
        val closed = coach.skip()
        assertEquals(TutorialStep.FREE_PLAY, closed.step)
        assertTrue(closed.dismissed)
        assertTrue(closed.isFinished)
        assertFalse(closed.panelVisible)
        assertFalse(closed.ended)
    }

    @Test
    fun attack_before_move_validates_move_and_attack() {
        val coach = coachAtMove()
        assertEquals(TutorialStep.MOVE, coach.step)
        val afterAttack = coach.observe(
            playerTurn(),
            BattleUiState(selectedUnitId = playerUnitId),
            listOf(attackEvent(playerUnitId)),
        )
        // Le jalon « attaque » (plus avancé que « déplacement ») valide MOVE et ATTACK d'un coup.
        assertEquals(TutorialStep.PA_END, afterAttack.step)
        assertEquals(3, afterAttack.maxMilestone)
    }

    @Test
    fun attack_before_move_while_intro_still_shown_cascades_after_continue() {
        var coach = TutorialCoach()
        coach = coach.observe(
            playerTurn(),
            BattleUiState(selectedUnitId = playerUnitId),
            listOf(attackEvent(playerUnitId), GameEvent.ActivationEnded(playerUnitId)),
        )
        // Étape d'information : rien ne change tant que le joueur n'a pas touché « Continuer ».
        assertEquals(TutorialStep.INTRO, coach.step)
        assertEquals(4, coach.maxMilestone)
        // « Continuer » traverse ensuite toutes les étapes guidées déjà satisfaites.
        val afterContinue = coach.next()
        assertEquals(TutorialStep.ENEMY_REACTIONS, afterContinue.step)
        assertEquals(4, afterContinue.maxMilestone)
        assertFalse(afterContinue.panelVisible)
        assertFalse(afterContinue.shouldDeferAi(playerTurn()))
        // Au premier tour adverse, le briefing s'affiche et retient l'IA.
        val onEnemyTurn = afterContinue.observe(enemyTurn(), BattleUiState(), emptyList())
        assertTrue(onEnemyTurn.panelVisible)
        assertTrue(onEnemyTurn.shouldDeferAi(enemyTurn()))
    }

    @Test
    fun reaction_attack_does_not_count_as_player_attack() {
        val coach = coachAtMove()
        val afterReaction = coach.observe(
            playerTurn(),
            BattleUiState(selectedUnitId = playerUnitId),
            listOf(attackEvent(playerUnitId, isReaction = true)),
        )
        assertEquals(TutorialStep.MOVE, afterReaction.step)
        assertEquals(1, afterReaction.maxMilestone)
    }

    @Test
    fun enemy_briefing_waits_for_actual_enemy_turn() {
        // Une réaction adverse pendant le tour du joueur ne montre pas le briefing « tour adverse »
        // et ne vaut pas retour au tour du joueur après le tour adverse.
        val duringPlayerTurn = coachAtPaEnd().observe(
            playerTurn(),
            BattleUiState(selectedUnitId = playerUnitId),
            listOf(enemyReactionEvent(), GameEvent.ActivationEnded(playerUnitId)),
        )
        assertEquals(TutorialStep.ENEMY_REACTIONS, duringPlayerTurn.step)
        assertEquals(5, duringPlayerTurn.maxMilestone)
        assertFalse(duringPlayerTurn.enemyTurnSeen)
        assertFalse(duringPlayerTurn.panelVisible)
        assertFalse(duringPlayerTurn.shouldDeferAi(playerTurn()))

        // Dès que le tour adverse commence réellement, le panneau s'affiche et l'IA est retenue.
        val onEnemyTurn = duringPlayerTurn.observe(enemyTurn(), BattleUiState(), emptyList())
        assertTrue(onEnemyTurn.enemyTurnSeen)
        assertTrue(onEnemyTurn.panelVisible)
        assertTrue(onEnemyTurn.shouldDeferAi(enemyTurn()))
        // L'étape reste ENEMY_REACTIONS tant que le joueur n'a pas touché « Continuer ».
        val stillBriefing = onEnemyTurn.observe(enemyTurn(), BattleUiState(), listOf(moveEvent(enemyUnitId)))
        assertEquals(TutorialStep.ENEMY_REACTIONS, stillBriefing.step)
        assertTrue(stillBriefing.shouldDeferAi(enemyTurn()))
    }

    @Test
    fun defer_ai_only_on_unacknowledged_enemy_briefing() {
        val briefing = coachAtEnemyBriefing()
        assertEquals(TutorialStep.ENEMY_REACTIONS, briefing.step)
        assertTrue(briefing.panelVisible)
        assertTrue(briefing.shouldDeferAi(enemyTurn()))

        // Une décision en attente (réaction du joueur ou de l'IA) n'est jamais retardée.
        assertFalse(briefing.shouldDeferAi(enemyTurn(pending = playerWindow())))
        assertFalse(briefing.shouldDeferAi(enemyTurn(pending = enemyWindow())))
        // Pas de maintien pendant le tour du joueur ni une fois la bataille terminée.
        assertFalse(briefing.shouldDeferAi(playerTurn()))
        assertFalse(briefing.shouldDeferAi(enemyTurn().copy(outcome = BattleOutcome.VICTORY)))
        assertFalse(briefing.shouldDeferAi(enemyTurn().copy(outcome = BattleOutcome.DEFEAT)))

        // Aucun maintien sur les autres étapes.
        assertFalse(TutorialCoach().shouldDeferAi(enemyTurn()))
        assertFalse(coachAtMove().shouldDeferAi(enemyTurn()))
        assertFalse(coachAtAttack().shouldDeferAi(enemyTurn()))
        assertFalse(coachAtPaEnd().shouldDeferAi(enemyTurn()))
        assertFalse(coachAtEnvironment().shouldDeferAi(enemyTurn()))
        val freePlay = coachAtEnvironment().next()
        assertEquals(TutorialStep.FREE_PLAY, freePlay.step)
        assertFalse(freePlay.shouldDeferAi(enemyTurn()))

        // Ni sur un coach passé ou arrêté.
        assertFalse(briefing.skip().shouldDeferAi(enemyTurn()))
        assertFalse(briefing.observe(enemyTurn().copy(outcome = BattleOutcome.VICTORY), BattleUiState(), emptyList()).shouldDeferAi(enemyTurn()))
    }

    @Test
    fun briefing_hold_scope_covers_guided_steps_until_acknowledged() {
        assertFalse(TutorialCoach().holdsEnemyBriefing())
        assertTrue(TutorialCoach().next().holdsEnemyBriefing())
        assertTrue(coachAtMove().holdsEnemyBriefing())
        assertTrue(coachAtAttack().holdsEnemyBriefing())
        assertTrue(coachAtPaEnd().holdsEnemyBriefing())
        val briefing = coachAtEnemyBriefing()
        assertTrue(briefing.holdsEnemyBriefing())
        assertEquals(TutorialStep.ENVIRONMENT, briefing.next().step)
        assertFalse(briefing.next().holdsEnemyBriefing())
        assertFalse(briefing.next().next().holdsEnemyBriefing())
        assertFalse(briefing.skip().holdsEnemyBriefing())
        val ended = briefing.observe(enemyTurn().copy(outcome = BattleOutcome.DEFEAT), BattleUiState(), emptyList())
        assertFalse(ended.holdsEnemyBriefing())
    }

    @Test
    fun next_on_enemy_briefing_releases_ai_but_gates_environment_until_player_turn_returns() {
        val briefing = coachAtEnemyBriefing()
        val afterContinue = briefing.next()
        assertEquals(TutorialStep.ENVIRONMENT, afterContinue.step)
        assertEquals(5, afterContinue.maxMilestone)
        assertFalse(afterContinue.panelVisible)
        assertFalse(afterContinue.shouldDeferAi(enemyTurn()))

        // Tour adverse avec fenêtre de réaction du joueur : ENVIRONMENT reste masquée.
        val window = afterContinue.observe(enemyTurn(pending = playerWindow()), BattleUiState(), emptyList())
        assertEquals(TutorialStep.ENVIRONMENT, window.step)
        assertFalse(window.panelVisible)
        assertEquals(5, window.maxMilestone)

        // Décision prise, le tour adverse continue : toujours masquée.
        val decided = window.observe(enemyTurn(pending = null), BattleUiState(), listOf(moveEvent(enemyUnitId)))
        assertEquals(TutorialStep.ENVIRONMENT, decided.step)
        assertFalse(decided.panelVisible)

        // Retour au tour du joueur : le panneau apparaît enfin.
        val backToPlayer = decided.observe(playerTurn(), BattleUiState(), emptyList())
        assertEquals(TutorialStep.ENVIRONMENT, backToPlayer.step)
        assertEquals(6, backToPlayer.maxMilestone)
        assertTrue(backToPlayer.panelVisible)
        // Puis « Continuer » mène au message final.
        val freePlay = backToPlayer.next()
        assertEquals(TutorialStep.FREE_PLAY, freePlay.step)
        assertTrue(freePlay.panelVisible)
    }

    @Test
    fun skip_on_enemy_briefing_dismisses_coach_and_releases_ai() {
        val skipped = coachAtEnemyBriefing().skip()
        assertEquals(TutorialStep.FREE_PLAY, skipped.step)
        assertTrue(skipped.dismissed)
        assertTrue(skipped.isFinished)
        assertFalse(skipped.isActive)
        assertFalse(skipped.panelVisible)
        assertFalse(skipped.holdsEnemyBriefing())
        assertFalse(skipped.shouldDeferAi(enemyTurn()))
        // Le joueur peut passer dès la première étape.
        val fromIntro = TutorialCoach().skip()
        assertTrue(fromIntro.isFinished)
        assertFalse(fromIntro.shouldDeferAi(enemyTurn()))
    }

    @Test
    fun environment_never_shows_before_enemy_turn_and_player_return() {
        // Même avec un jalon « tour adverse » atteint par événement, sans tour adverse réellement
        // observé, ENVIRONMENT reste masquée au retour du tour joueur.
        val noRealEnemyTurn = coachAtPaEnd()
            .observe(
                playerTurn(),
                BattleUiState(selectedUnitId = playerUnitId),
                listOf(enemyReactionEvent(), GameEvent.ActivationEnded(playerUnitId)),
            )
            .next()
        assertEquals(TutorialStep.ENVIRONMENT, noRealEnemyTurn.step)
        assertEquals(5, noRealEnemyTurn.maxMilestone)
        assertFalse(noRealEnemyTurn.panelVisible)
        val stillPlayer = noRealEnemyTurn.observe(playerTurn(), BattleUiState(), emptyList())
        assertEquals(5, stillPlayer.maxMilestone)
        assertFalse(stillPlayer.panelVisible)

        // Le tour adverse commence (panneau toujours masqué), puis se termine : il s'affiche.
        val enemyStarts = stillPlayer.observe(enemyTurn(), BattleUiState(), emptyList())
        assertEquals(5, enemyStarts.maxMilestone)
        assertFalse(enemyStarts.panelVisible)
        val enemyOver = enemyStarts.observe(playerTurn(), BattleUiState(), emptyList())
        assertEquals(6, enemyOver.maxMilestone)
        assertTrue(enemyOver.panelVisible)
        // Une fois l'étape révélée, elle ne redevient jamais masquée.
        val nextRound = enemyOver.observe(enemyTurn(), BattleUiState(), emptyList())
        assertEquals(TutorialStep.ENVIRONMENT, nextRound.step)
        assertTrue(nextRound.panelVisible)
    }

    @Test
    fun outcome_stops_coach_and_hides_panel_even_during_enemy_turn() {
        // Fin de bataille pendant le tour adverse, puis pendant l'attente du briefing.
        val briefing = coachAtEnemyBriefing()
        val endedDuringBriefing = briefing.observe(
            enemyTurn().copy(outcome = BattleOutcome.VICTORY),
            BattleUiState(),
            emptyList(),
        )
        assertTrue(endedDuringBriefing.ended)
        assertTrue(endedDuringBriefing.isFinished)
        assertFalse(endedDuringBriefing.isActive)
        assertFalse(endedDuringBriefing.panelVisible)
        assertFalse(endedDuringBriefing.shouldDeferAi(enemyTurn()))
        assertEquals(TutorialStep.ENEMY_REACTIONS, endedDuringBriefing.step)
        assertEquals(endedDuringBriefing, endedDuringBriefing.next())
        assertEquals(endedDuringBriefing, endedDuringBriefing.skip())

        // Fin de bataille alors qu'ENVIRONMENT attendait le retour du tour joueur.
        val waiting = briefing.next()
        assertFalse(waiting.panelVisible)
        val endedWaiting = waiting.observe(
            enemyTurn().copy(outcome = BattleOutcome.DEFEAT),
            BattleUiState(),
            emptyList(),
        )
        assertTrue(endedWaiting.ended)
        assertFalse(endedWaiting.panelVisible)
        assertFalse(endedWaiting.holdsEnemyBriefing())
        assertEquals(
            endedWaiting,
            endedWaiting.observe(
                playerTurn(),
                BattleUiState(selectedUnitId = playerUnitId),
                listOf(moveEvent(playerUnitId), attackEvent(playerUnitId)),
            ),
        )

        // Fin de bataille en cours d'étape guidée : l'étape est conservée mais le coach est figé.
        val atMove = coachAtMove()
        val endedMove = atMove.observe(
            playerTurn().copy(outcome = BattleOutcome.VICTORY),
            BattleUiState(),
            emptyList(),
        )
        assertTrue(endedMove.ended)
        assertFalse(endedMove.panelVisible)
        assertEquals(TutorialStep.MOVE, endedMove.step)
        assertEquals(endedMove, endedMove.next())
        assertEquals(endedMove, endedMove.skip())
    }

    @Test
    fun deal_with_reaction_window_during_enemy_turn_keeps_environment_hidden() {
        // Le joueur vit sa première fenêtre de réaction alors que le coach est déjà passé à
        // ENVIRONMENT (masquée) : aucune régression ni affichage prématuré.
        val waiting = coachAtEnemyBriefing().next()
        val window = waiting.observe(enemyTurn(pending = playerWindow()), BattleUiState(), emptyList())
        assertEquals(TutorialStep.ENVIRONMENT, window.step)
        assertFalse(window.panelVisible)
        assertFalse(window.shouldDeferAi(enemyTurn(pending = playerWindow())))
        val afterReact = window.observe(
            enemyTurn(pending = null),
            BattleUiState(),
            listOf(GameEvent.ReactionUsed(playerUnitId, ReactionType.DODGE, 1)),
        )
        assertEquals(TutorialStep.ENVIRONMENT, afterReact.step)
        assertFalse(afterReact.panelVisible)
        val restored = afterReact.observe(playerTurn(), BattleUiState(), emptyList())
        assertTrue(restored.panelVisible)
    }

    @Test
    fun continue_only_advances_information_steps() {
        val atSelect = TutorialCoach().next()
        assertEquals(TutorialStep.SELECT_UNIT, atSelect.step)
        // Étape guidée : « Continuer » n'a aucun effet.
        assertEquals(TutorialStep.SELECT_UNIT, atSelect.next().step)

        val atMove = coachAtMove()
        assertEquals(TutorialStep.MOVE, atMove.next().step)
        val atAttack = coachAtAttack()
        assertEquals(TutorialStep.ATTACK, atAttack.next().step)
        val atPaEnd = coachAtPaEnd()
        assertEquals(TutorialStep.PA_END, atPaEnd.next().step)

        val atEnvironment = coachAtEnvironment()
        assertEquals(TutorialStep.ENVIRONMENT, atEnvironment.step)
        val atFreePlay = atEnvironment.next()
        assertEquals(TutorialStep.FREE_PLAY, atFreePlay.step)
        // Dernière étape : « Continuer » reste borné à FREE_PLAY.
        assertEquals(TutorialStep.FREE_PLAY, atFreePlay.next().step)
    }

    @Test
    fun skip_dismisses_coach_and_freezes_progress() {
        val coach = coachAtAttack()
        val skipped = coach.skip()
        assertEquals(TutorialStep.FREE_PLAY, skipped.step)
        assertEquals(skipped.totalSteps, skipped.stepIndex)
        assertTrue(skipped.dismissed)
        assertTrue(skipped.isFinished)
        assertFalse(skipped.isActive)
        assertFalse(skipped.panelVisible)
        assertFalse(skipped.ended)

        // Plus aucune observation ni action ne modifie un coach passé.
        val afterAll = skipped.observe(
            enemyTurn(pending = playerWindow()),
            BattleUiState(selectedUnitId = playerUnitId),
            listOf(moveEvent(playerUnitId), attackEvent(playerUnitId), GameEvent.ActivationEnded(playerUnitId)),
        )
        assertEquals(skipped, afterAll)
        assertEquals(skipped, skipped.next())
        assertEquals(skipped, skipped.skip())
    }

    @Test
    fun step_never_regresses() {
        val atAttack = coachAtAttack()
        assertEquals(TutorialStep.ATTACK, atAttack.step)
        assertEquals(2, atAttack.maxMilestone)

        // Observation neutre (plus de sélection, aucun événement) : l'étape reste ATTACK.
        val afterNeutral = atAttack.observe(playerTurn(), BattleUiState(), emptyList())
        assertEquals(TutorialStep.ATTACK, afterNeutral.step)
        assertEquals(2, afterNeutral.maxMilestone)

        // Observation d'un jalon antérieur (déplacement seul) : aucune régression non plus.
        val afterMove = afterNeutral.observe(
            playerTurn(),
            BattleUiState(selectedUnitId = playerUnitId),
            listOf(moveEvent(playerUnitId)),
        )
        assertEquals(TutorialStep.ATTACK, afterMove.step)
        assertEquals(2, afterMove.maxMilestone)

        // Retour au tour du joueur après ENVIRONMENT : l'étape et le jalon ne régressent jamais.
        val env = coachAtEnvironment()
        val backToEnemy = env.observe(enemyTurn(), BattleUiState(), emptyList())
        assertEquals(TutorialStep.ENVIRONMENT, backToEnemy.step)
        assertEquals(6, backToEnemy.maxMilestone)
        val neutral = backToEnemy.observe(playerTurn(), BattleUiState(), emptyList())
        assertEquals(TutorialStep.ENVIRONMENT, neutral.step)
        assertEquals(6, neutral.maxMilestone)
    }

    @Test
    fun enemy_unit_selection_does_not_validate_select_step() {
        val atSelect = TutorialCoach().next()
        assertEquals(TutorialStep.SELECT_UNIT, atSelect.step)
        val afterEnemySelected = atSelect.observe(
            playerTurn(),
            BattleUiState(selectedUnitId = enemyUnitId),
            emptyList(),
        )
        assertEquals(TutorialStep.SELECT_UNIT, afterEnemySelected.step)
        assertEquals(0, afterEnemySelected.maxMilestone)

        // Une unité joueur activée (activeUnitId) valide aussi la sélection.
        val afterActivation = afterEnemySelected.observe(
            playerTurn(activeUnitId = playerUnitId),
            BattleUiState(),
            emptyList(),
        )
        assertEquals(TutorialStep.MOVE, afterActivation.step)
        assertEquals(1, afterActivation.maxMilestone)
    }

    @Test
    fun index_bounds_stay_within_total_steps() {
        val total = TutorialCoach().totalSteps
        assertEquals(TutorialStep.entries.size, total)
        assertEquals(8, total)

        var coach = TutorialCoach()
        val visited = mutableListOf<TutorialStep>()
        repeat(20) {
            visited += coach.step
            assertTrue(coach.stepIndex in 1..total, "Index hors bornes : ${coach.stepIndex}")
            assertEquals(coach.step.ordinal + 1, coach.stepIndex)
            coach = coach.next()
        }
        // Sans jalon observé, seules les étapes d'information traversent INTRO puis SELECT_UNIT.
        assertEquals(listOf(TutorialStep.INTRO, TutorialStep.SELECT_UNIT), visited.distinct())
        assertEquals(TutorialStep.SELECT_UNIT, coach.step)

        // Toutes les étapes sont numérotées de 1 à n sans trou.
        assertEquals((1..total).toList(), TutorialStep.entries.map { it.ordinal + 1 })
    }

    @Test
    fun step_texts_cover_required_content() {
        // L'étape « tour adverse » couvre la réserve de réactions et la fenêtre de réaction.
        val briefing = TutorialStep.ENEMY_REACTIONS.body
        assertTrue(briefing.contains("3 points de réaction"))
        assertTrue(briefing.contains("tir de garde 1 pt"))
        assertTrue(briefing.contains("esquive 1 pt (−2 dégâts)"))
        assertTrue(briefing.contains("riposte 2 pts"))
        assertTrue(briefing.contains("brouillage 1 pt"))
        assertTrue(briefing.contains("bouclier d'urgence 1 pt"))
        assertTrue(briefing.contains("embuscade 2 pts"))
        assertTrue(briefing.contains("Ne rien faire"))
        // Les étapes d'information ont un bouton, les étapes guidées un indice.
        for (step in TutorialStep.entries) {
            if (step.guided) {
                assertTrue(step.buttonLabel == null, "Étape guidée sans bouton : $step")
                assertTrue(step.actionHint != null, "Étape guidée avec indice : $step")
            } else {
                assertTrue(step.buttonLabel != null, "Étape d'information avec bouton : $step")
            }
        }
        assertEquals("Compris", TutorialStep.FREE_PLAY.buttonLabel)
        assertTrue(TutorialStep.FREE_PLAY.buttonIsDismiss)
        assertEquals("Continuer", TutorialStep.ENVIRONMENT.buttonLabel)
        assertFalse(TutorialStep.ENVIRONMENT.buttonIsDismiss)
    }
}
