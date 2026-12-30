package io.github.superjojo79.initiative.ui

import io.github.superjojo79.initiative.engine.model.BattleOutcome
import io.github.superjojo79.initiative.engine.model.FeatureType
import io.github.superjojo79.initiative.engine.model.GameEvent
import io.github.superjojo79.initiative.engine.model.GameEvent.BridgeToggled
import io.github.superjojo79.initiative.engine.model.GameEvent.Explosion
import io.github.superjojo79.initiative.engine.model.GameEvent.FeatureDamaged
import io.github.superjojo79.initiative.engine.model.GameEvent.FeatureDestroyed
import io.github.superjojo79.initiative.engine.model.GameEvent.GameEnded
import io.github.superjojo79.initiative.engine.model.GameEvent.HazardDamage
import io.github.superjojo79.initiative.engine.model.GameEvent.Healed
import io.github.superjojo79.initiative.engine.model.GameEvent.ObjectiveCompleted
import io.github.superjojo79.initiative.engine.model.GameEvent.ReactionDeclined
import io.github.superjojo79.initiative.engine.model.GameEvent.ReactionPoolRefilled
import io.github.superjojo79.initiative.engine.model.GameEvent.ReactionUsed
import io.github.superjojo79.initiative.engine.model.GameEvent.RoundEnded
import io.github.superjojo79.initiative.engine.model.GameEvent.RoundStarted
import io.github.superjojo79.initiative.engine.model.GameEvent.StatusApplied
import io.github.superjojo79.initiative.engine.model.GameEvent.UnitDestroyed
import io.github.superjojo79.initiative.engine.model.GameEvent.UnitMoved
import io.github.superjojo79.initiative.engine.model.GameEvent.UnitSpawned
import io.github.superjojo79.initiative.engine.model.Hex
import io.github.superjojo79.initiative.engine.model.ReactionType
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.model.StatusType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Tests du formatage français du journal de bataille (sans Android ni catalogue). */
class BattleLogFormatterTest {

    private val hex = Hex(0, 0)
    private val hex2 = Hex(1, 0)

    private val formatter = BattleLogFormatter(
        unitName = { id ->
            when (id) {
                1 -> "Alpha"
                2 -> "Beta"
                else -> null
            }
        },
        archetypeName = { id -> if (id == "arch_drone") "Drone" else null },
        objectiveLabel = { id -> if (id == "obj_1") "Éliminer tous les ennemis" else null },
    )

    @Test
    fun `deplacement et activation utilisent le nom de l'unite`() {
        val moved = formatter.format(UnitMoved(1, hex, hex2, listOf(hex, hex2)))
        assertEquals("Alpha se déplace en C2·L1.", moved.text)
        assertEquals(LogKind.INFO, moved.kind)

        val started = formatter.format(GameEvent.ActivationStarted(2))
        assertEquals("Beta commence son activation.", started.text)
        assertEquals(LogKind.INFO, started.kind)

        val ended = formatter.format(GameEvent.ActivationEnded(2))
        assertEquals("Beta termine son activation.", ended.text)
    }

    @Test
    fun `un nom d'unite inconnu retombe sur un libelle numerote`() {
        val moved = formatter.format(UnitMoved(9, hex, hex2, emptyList()))
        assertEquals("Unité #9 se déplace en C2·L1.", moved.text)
    }

    @Test
    fun `reactions utilisees ou declinees`() {
        val used = formatter.format(ReactionUsed(1, ReactionType.OVERWATCH, 1))
        assertEquals(LogKind.REACTION, used.kind)
        assertTrue(used.text.startsWith("Alpha utilise "), used.text)
        assertTrue(used.text.endsWith("(coût 1)."), used.text)

        val declinedPlayer = formatter.format(ReactionDeclined(Side.PLAYER))
        assertEquals("Vous ne réagissez pas.", declinedPlayer.text)
        assertEquals(LogKind.REACTION, declinedPlayer.kind)

        val declinedEnemy = formatter.format(ReactionDeclined(Side.ENEMY))
        assertEquals("L'adversaire ne réagit pas.", declinedEnemy.text)
    }

    @Test
    fun `attaque resolue sans degats ni destruction`() {
        val event = GameEvent.AttackResolved(
            attackerId = 1,
            targetHex = hex2,
            targetUnitId = 2,
            sourceId = "w_test",
            sourceName = "Lance",
            power = 4,
            cover = 1,
            reduction = 0,
            armorApplied = 1,
            shieldAbsorbed = 0,
            hpLost = 0,
            totalDamage = 0,
            targetDestroyed = false,
            isReaction = false,
            isRiposte = false,
        )
        val line = formatter.format(event)
        assertEquals(LogKind.ATTACK, line.kind)
        assertEquals("Attaque : Alpha → Beta avec Lance (puissance 4) : aucun dégât [couvert 1, armure 1].", line.text)
    }

    @Test
    fun `attaque resolue avec bouclier et cible detruite`() {
        val event = GameEvent.AttackResolved(
            attackerId = 1,
            targetHex = hex2,
            targetUnitId = 2,
            sourceId = "w_test",
            sourceName = "Lance",
            power = 6,
            cover = 0,
            reduction = 0,
            armorApplied = 0,
            shieldAbsorbed = 1,
            hpLost = 2,
            totalDamage = 3,
            targetDestroyed = true,
            isReaction = true,
            isRiposte = false,
        )
        val line = formatter.format(event)
        assertEquals(LogKind.DESTRUCTION, line.kind)
        assertEquals(
            "Réaction : Alpha → Beta avec Lance (puissance 6) : 3 dégâts (bouclier 1, PV 2). Cible détruite.",
            line.text,
        )
    }

    @Test
    fun `attaque en riposte contre une structure sans unite cible`() {
        val event = GameEvent.AttackResolved(
            attackerId = 1,
            targetHex = hex2,
            targetUnitId = null,
            sourceId = "w_test",
            sourceName = "Lance",
            power = 5,
            cover = 0,
            reduction = 1,
            armorApplied = 0,
            shieldAbsorbed = 0,
            hpLost = 4,
            totalDamage = 4,
            targetDestroyed = false,
            isReaction = true,
            isRiposte = true,
        )
        val line = formatter.format(event)
        assertEquals(LogKind.ATTACK, line.kind)
        assertEquals("Riposte : Alpha → structure C2·L1 avec Lance (puissance 5) : 4 dégâts [réduction 1].", line.text)
    }

    @Test
    fun `statut applique et destruction avec repli sur le nom d'archetype`() {
        val status = formatter.format(StatusApplied(1, StatusType.BURNING, 2))
        assertEquals(LogKind.INFO, status.kind)
        assertTrue(status.text.startsWith("Alpha reçoit "), status.text)
        assertTrue(status.text.endsWith("(2 manches)."), status.text)

        val destroyed = formatter.format(UnitDestroyed(unitId = 9, hex = hex2, archetypeId = "arch_drone"))
        assertEquals(LogKind.DESTRUCTION, destroyed.kind)
        assertEquals("Drone est détruite.", destroyed.text)

        val destroyedUnknown = formatter.format(UnitDestroyed(unitId = 9, hex = hex2, archetypeId = "inconnu"))
        assertEquals("Unité #9 est détruite.", destroyedUnknown.text)
    }

    @Test
    fun `structure endommagee detruite et explosee`() {
        val damaged = formatter.format(FeatureDamaged(hex, 3, FeatureType.EXPLOSIVE, 4, 1))
        assertEquals(LogKind.DAMAGE, damaged.kind)
        assertTrue(damaged.text.contains("4 → 1 PV."), damaged.text)

        assertEquals(LogKind.DESTRUCTION, formatter.format(FeatureDestroyed(hex, 3, FeatureType.EXPLOSIVE)).kind)

        val explosion = formatter.format(Explosion(hex, 2))
        assertEquals(LogKind.DAMAGE, explosion.kind)
        assertTrue(explosion.text.contains("rayon 2"), explosion.text)
    }

    @Test
    fun `soins bouclier et degats de hazard`() {
        val healed = formatter.format(Healed(1, 3, 8))
        assertEquals(LogKind.HEAL, healed.kind)
        assertEquals("Alpha récupère 3 PV (8 PV).", healed.text)

        val shield = formatter.format(GameEvent.ShieldGained(2, 2, 4))
        assertEquals(LogKind.HEAL, shield.kind)
        assertEquals("Beta gagne 2 bouclier (4 au total).", shield.text)

        val hazard = formatter.format(HazardDamage(1, hex, 2))
        assertEquals(LogKind.DAMAGE, hazard.kind)
        assertEquals("Alpha subit 2 dégâts en C1·L1.", hazard.text)
    }

    @Test
    fun `apparition pont et rechargement des reactions`() {
        val spawned = formatter.format(UnitSpawned(5, hex2, "arch_drone"))
        assertEquals(LogKind.INFO, spawned.kind)
        assertEquals("Apparition : Drone en C2·L1.", spawned.text)

        val spawnedUnknown = formatter.format(UnitSpawned(5, hex2, "inconnu"))
        assertEquals("Apparition : une nouvelle unité en C2·L1.", spawnedUnknown.text)

        val bridge = formatter.format(BridgeToggled(1, true))
        assertTrue(bridge.text.contains("activés"), bridge.text)
        val bridgeOff = formatter.format(BridgeToggled(1, false))
        assertTrue(bridgeOff.text.contains("désactivés"), bridgeOff.text)

        val refill = formatter.format(ReactionPoolRefilled(Side.PLAYER, 2))
        assertEquals(LogKind.SYSTEM, refill.kind)
        assertTrue(refill.text.startsWith("Réserve de réactions du joueur rechargée"), refill.text)
        assertTrue(refill.text.endsWith("(2 pts)."), refill.text)
    }

    @Test
    fun `manches objectifs et fin de bataille`() {
        val started = formatter.format(RoundStarted(2, Side.PLAYER))
        assertEquals(LogKind.ROUND, started.kind)
        assertTrue(started.text.contains("Manche 2"), started.text)
        assertTrue(started.text.contains("vous ouvrez la manche"), started.text)

        val startedEnemy = formatter.format(RoundStarted(2, Side.ENEMY))
        assertTrue(startedEnemy.text.contains("l'adversaire ouvre la manche"), startedEnemy.text)

        val ended = formatter.format(RoundEnded(2))
        assertEquals(LogKind.ROUND, ended.kind)
        assertTrue(ended.text.contains("Fin de la manche 2"), ended.text)

        val objective = formatter.format(ObjectiveCompleted("obj_1"))
        assertEquals(LogKind.OBJECTIVE, objective.kind)
        assertEquals("Objectif accompli : Éliminer tous les ennemis.", objective.text)

        val unknownObjective = formatter.format(ObjectiveCompleted("obj_inconnu"))
        assertEquals("Objectif accompli : obj_inconnu.", unknownObjective.text)

        val victory = formatter.format(GameEnded(BattleOutcome.VICTORY))
        assertEquals(LogKind.SYSTEM, victory.kind)
        assertEquals("Victoire.", victory.text)

        val defeat = formatter.format(GameEnded(BattleOutcome.DEFEAT))
        assertEquals("Défaite.", defeat.text)
    }
}
