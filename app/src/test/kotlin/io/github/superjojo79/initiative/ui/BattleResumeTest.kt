package io.github.superjojo79.initiative.ui

import android.app.Application
import io.github.superjojo79.initiative.engine.campaign.BattleCheckpoint
import io.github.superjojo79.initiative.engine.campaign.BattleCheckpointIo
import io.github.superjojo79.initiative.engine.campaign.CampaignIo
import io.github.superjojo79.initiative.engine.campaign.CampaignRules
import io.github.superjojo79.initiative.engine.campaign.CheckpointDecode
import io.github.superjojo79.initiative.engine.catalog.Catalogue
import io.github.superjojo79.initiative.engine.model.Action
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.rules.Rules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Tests JVM de la reprise de bataille de campagne (#13), sans Android ni Robolectric : le
 * ViewModel est reconstruit sur le même stockage mémoire pour simuler une mort du processus, et la
 * boucle IA s'exécute de façon synchrone (`Dispatchers.Unconfined`).
 */
class BattleResumeTest {

    private class MemoryStore(initial: Map<String, String> = emptyMap()) : LocalStore {
        val data: MutableMap<String, String> = initial.toMutableMap()
        var failReads = false
        var failWrites = false
        var rejectCheckpointWrites = false

        override fun get(key: String): String? {
            if (failReads) throw IllegalStateException("lecture impossible")
            return data[key]
        }

        override fun getBoolean(key: String): Boolean? {
            if (failReads) throw IllegalStateException("lecture impossible")
            return when (val raw = data[key]) {
                "true" -> true
                "false" -> false
                else -> null
            }
        }

        override fun write(vararg entries: Pair<String, String?>): Boolean {
            if (failWrites) return false
            if (rejectCheckpointWrites && entries.any { it.first == AppViewModel.KEY_CHECKPOINT && it.second != null }) {
                return false
            }
            for ((key, value) in entries) {
                if (value == null) data.remove(key) else data[key] = value
            }
            return true
        }

        override fun writeBoolean(key: String, value: Boolean): Boolean {
            if (failWrites) return false
            data[key] = value.toString()
            return true
        }
    }

    private fun newVm(store: LocalStore): AppViewModel = AppViewModel(
        Application(),
        store,
        CoroutineScope(Dispatchers.Unconfined),
        Dispatchers.Unconfined,
    )

    private fun mission() = Catalogue.jeu.missions.first { it.id == "m01_avant_poste" }

    /** Joue des fins d'activation jusqu'à ce que le joueur doive réagir (fenêtre de réaction). */
    private fun driveToPlayerReaction(vm: AppViewModel) {
        var guard = 0
        while (guard < 2000 && vm.screen == AppScreen.Battle && vm.reactionOptions.isEmpty()) {
            val st = vm.battleState ?: break
            if (st.pending?.side == Side.PLAYER) break
            if (st.activeSide == Side.PLAYER) {
                val unitId = st.activeUnitId
                    ?: Rules.activatableUnits(st, Side.PLAYER).firstOrNull()
                    ?: break
                vm.performPlayerAction(Action.EndActivation(unitId))
            } else {
                break
            }
            guard++
        }
    }

    /** Termine la bataille en cours en passant toutes les activations et réactions du joueur. */
    private fun autoPlayToEnd(vm: AppViewModel) {
        var guard = 0
        while (guard < 4000 && vm.screen == AppScreen.Battle) {
            val st = vm.battleState ?: break
            if (vm.reactionOptions.isNotEmpty() || st.pending?.side == Side.PLAYER) {
                vm.onDeclineReaction()
            } else if (st.activeSide == Side.PLAYER) {
                val unitId = st.activeUnitId
                    ?: Rules.activatableUnits(st, Side.PLAYER).firstOrNull()
                    ?: break
                vm.performPlayerAction(Action.EndActivation(unitId))
            } else {
                break
            }
            guard++
        }
    }

    @Test
    fun `une mission de campagne ecrit un checkpoint versionne des le lancement`() {
        val store = MemoryStore()
        val vm = newVm(store)
        vm.launchMission(mission())
        assertEquals(AppScreen.Battle, vm.screen)
        val raw = store.data[AppViewModel.KEY_CHECKPOINT]
        assertNotNull(raw)
        val decoded = BattleCheckpointIo.decode(raw!!)
        assertTrue(decoded is CheckpointDecode.Valid)
        val checkpoint = (decoded as CheckpointDecode.Valid).checkpoint
        assertEquals(BattleCheckpointIo.VERSION, checkpoint.version)
        assertEquals(mission().id, checkpoint.missionId)
        assertFalse(checkpoint.attemptId.isBlank())
        assertEquals(CampaignRules.squadUnits(vm.campaign), checkpoint.units)
        assertNull(vm.storageError)
    }

    @Test
    fun `mort du processus a une fenetre de reaction puis reprise exacte sur le meme stockage`() {
        val store = MemoryStore()
        val vm = newVm(store)
        vm.launchMission(mission())
        driveToPlayerReaction(vm)
        assertTrue(vm.reactionOptions.isNotEmpty(), "la mission doit amener une fenêtre de réaction du joueur")
        val expectedState = vm.battleState!!
        val expectedOptions = vm.reactionOptions
        assertNotNull(expectedState.pending)
        assertEquals(Side.PLAYER, expectedState.pending?.side)
        assertNotNull(store.data[AppViewModel.KEY_CHECKPOINT])

        // Mort du processus : nouveau ViewModel sur les mêmes fichiers.
        val revived = newVm(store)
        val pending = revived.pendingResume
        assertNotNull(pending)
        assertEquals(mission().id, pending!!.missionId)
        assertEquals(expectedState.round, pending.round)
        assertTrue(pending.awaitingReaction)
        assertFalse(pending.battleFinished)
        assertNull(revived.resumeNotice)
        // Tant que l'utilisateur n'a pas repris, la bataille n'est pas relancée.
        assertEquals(AppScreen.Home, revived.screen)
        assertNull(revived.battleState)

        revived.resumeCampaignBattle()
        assertEquals(AppScreen.Battle, revived.screen)
        assertEquals(expectedState, revived.battleState)
        assertEquals(expectedOptions, revived.reactionOptions)
        assertNull(revived.pendingResume)
        assertNotNull(revived.battleNotice)

        // La fenêtre de réaction reste pleinement jouable après reprise.
        revived.onDeclineReaction()
        assertEquals(AppScreen.Battle, revived.screen)
        assertTrue(revived.reactionOptions.isEmpty())
        // Le checkpoint a progressé avec l'action du joueur (et la riposte IA éventuelle).
        assertNotNull(store.data[AppViewModel.KEY_CHECKPOINT])
    }

    @Test
    fun `abandonner une bataille en attente retire le checkpoint sans toucher la campagne`() {
        val store = MemoryStore()
        val vm = newVm(store)
        vm.launchMission(mission())
        driveToPlayerReaction(vm)
        val campaignBefore = CampaignIo.encode(vm.campaign)

        val revived = newVm(store)
        assertNotNull(revived.pendingResume)
        revived.discardPendingResume()
        assertNull(revived.pendingResume)
        assertNull(store.data[AppViewModel.KEY_CHECKPOINT])
        assertNull(revived.storageError)

        val again = newVm(store)
        assertNull(again.pendingResume)
        assertNull(again.resumeNotice)
        assertEquals(campaignBefore, CampaignIo.encode(again.campaign))
    }

    @Test
    fun `la recompense de mission n'est jamais appliquee deux fois`() {
        val store = MemoryStore()
        val vm = newVm(store)
        vm.launchMission(mission())
        driveToPlayerReaction(vm)
        // Checkpoint intermédiaire conservé pour simuler une mort avant suppression.
        val checkpointDuringBattle = store.data[AppViewModel.KEY_CHECKPOINT]!!
        autoPlayToEnd(vm)
        assertEquals(AppScreen.Result, vm.screen, "la bataille doit se terminer en mode automatique")
        val campaignAfter = CampaignIo.encode(vm.campaign)
        val storedCampaign = store.data[AppViewModel.KEY_CAMPAIGN]
        assertEquals(campaignAfter, storedCampaign)
        val attemptId = store.data[AppViewModel.KEY_LAST_REWARDED_ATTEMPT]
        assertNotNull(attemptId)
        assertNull(store.data[AppViewModel.KEY_CHECKPOINT], "le checkpoint est soldé avec la récompense")

        // Double appel dans le même processus : aucun nouvel effet.
        vm.finishBattle()
        assertEquals(campaignAfter, CampaignIo.encode(vm.campaign))
        assertEquals(storedCampaign, store.data[AppViewModel.KEY_CAMPAIGN])

        // Mort du processus juste après l'application de la récompense, avec un checkpoint encore
        // présent (écriture non atomique d'une ancienne version) : la reprise est refusée et la
        // campagne n'est pas modifiée une seconde fois.
        store.data[AppViewModel.KEY_CHECKPOINT] = checkpointDuringBattle
        val revived = newVm(store)
        assertNull(revived.pendingResume)
        assertNotNull(revived.resumeNotice)
        assertTrue(revived.resumeNotice!!.contains("déjà appliquée"))
        assertEquals(campaignAfter, CampaignIo.encode(revived.campaign))
        assertNull(store.data[AppViewModel.KEY_CHECKPOINT])
        assertNull(revived.storageError)
        // Aucune bataille ne peut être relancée depuis ce checkpoint.
        revived.resumeCampaignBattle()
        assertEquals(AppScreen.Home, revived.screen)
    }

    @Test
    fun `une sauvegarde v1 sans checkpoint reste compatible et ne propose aucune reprise`() {
        val existing = CampaignIo.encode(CampaignRules.newCampaign())
        val store = MemoryStore(mapOf(AppViewModel.KEY_CAMPAIGN to existing))
        val vm = newVm(store)
        assertTrue(vm.hasSave)
        assertNull(vm.pendingResume)
        assertNull(vm.resumeNotice)
        assertNull(vm.storageError)
    }

    @Test
    fun `un checkpoint illisible ou d'une version inconnue signale explicitement la reprise indisponible`() {
        val corrupt = MemoryStore(mapOf(AppViewModel.KEY_CHECKPOINT to "{illisible"))
        val vmCorrupt = newVm(corrupt)
        assertNull(vmCorrupt.pendingResume)
        assertTrue(vmCorrupt.resumeNotice!!.startsWith(AppViewModel.MSG_RESUME_UNAVAILABLE))
        assertNull(vmCorrupt.storageError)

        val futureVersion = BattleCheckpoint(
            version = 99,
            attemptId = "t-99",
            missionId = mission().id,
            units = CampaignRules.squadUnits(CampaignRules.newCampaign()),
        )
        val storeFuture = MemoryStore(
            mapOf(AppViewModel.KEY_CHECKPOINT to BattleCheckpointIo.encode(futureVersion)),
        )
        val vmFuture = newVm(storeFuture)
        assertNull(vmFuture.pendingResume)
        assertTrue(vmFuture.resumeNotice!!.contains("version de checkpoint inconnue (99)"))

        // Fermer le message retire le checkpoint inutilisable pour ne plus le relire.
        vmFuture.dismissResumeNotice()
        assertNull(vmFuture.resumeNotice)
        assertNull(storeFuture.data[AppViewModel.KEY_CHECKPOINT])
    }

    @Test
    fun `echec d'ecriture du checkpoint coordonne storageError et battleNotice`() {
        val store = MemoryStore()
        val vm = newVm(store)
        vm.launchMission(mission())
        val checkpointBefore = store.data[AppViewModel.KEY_CHECKPOINT]
        assertNotNull(checkpointBefore)

        store.rejectCheckpointWrites = true
        driveToPlayerReaction(vm)
        // L'échec est visible (erreur de stockage + avis de bataille) et la bataille reste jouable.
        assertEquals(AppViewModel.MSG_SAVE_FAILED, vm.storageError)
        assertEquals(AppViewModel.MSG_CHECKPOINT_UNAVAILABLE, vm.battleNotice)
        assertEquals(AppScreen.Battle, vm.screen)
        // Le checkpoint précédent reste sur disque (reprise possible à l'état antérieur).
        assertEquals(checkpointBefore, store.data[AppViewModel.KEY_CHECKPOINT])

        // Une écriture ultérieure réussie efface storageError et remet le checkpoint à jour.
        store.rejectCheckpointWrites = false
        val st = vm.battleState!!
        if (vm.reactionOptions.isNotEmpty() || st.pending?.side == Side.PLAYER) {
            vm.onDeclineReaction()
        } else {
            val unitId = st.activeUnitId
                ?: Rules.activatableUnits(st, Side.PLAYER).firstOrNull()
                ?: error("aucune action joueur disponible")
            vm.performPlayerAction(Action.EndActivation(unitId))
        }
        assertNull(vm.storageError)
        assertNull(vm.battleNotice)
        assertNotNull(store.data[AppViewModel.KEY_CHECKPOINT])
    }

    @Test
    fun `la reprise d'une mission echouee au rejeu est explicitement refusee`() {
        val squad = CampaignRules.squadUnits(CampaignRules.newCampaign())
        val bad = BattleCheckpoint(
            attemptId = "t-bad",
            missionId = mission().id,
            units = squad,
            actions = listOf("E|9999"),
        )
        val store = MemoryStore(mapOf(AppViewModel.KEY_CHECKPOINT to BattleCheckpointIo.encode(bad)))
        val vm = newVm(store)
        assertNull(vm.pendingResume)
        assertTrue(vm.resumeNotice!!.startsWith(AppViewModel.MSG_RESUME_UNAVAILABLE))
        assertTrue(vm.resumeNotice!!.contains("action refusée au rejeu"))
        assertNull(vm.storageError)
    }
}
