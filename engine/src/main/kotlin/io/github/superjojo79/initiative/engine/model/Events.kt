package io.github.superjojo79.initiative.engine.model

/** Événements émis par le moteur : journal de bataille, animations et statistiques. */
sealed interface GameEvent {
    data class UnitMoved(val unitId: Int, val from: Hex, val to: Hex, val path: List<Hex>) : GameEvent

    data class ActivationStarted(val unitId: Int) : GameEvent

    data class ActivationEnded(val unitId: Int) : GameEvent

    data class ReactionUsed(val unitId: Int, val type: ReactionType, val cost: Int) : GameEvent

    data class ReactionDeclined(val side: Side) : GameEvent

    data class AttackResolved(
        val attackerId: Int,
        val targetHex: Hex,
        val targetUnitId: Int?,
        val sourceId: String,
        val sourceName: String,
        val power: Int,
        val cover: Int,
        val reduction: Int,
        val armorApplied: Int,
        val shieldAbsorbed: Int,
        val hpLost: Int,
        val totalDamage: Int,
        val targetDestroyed: Boolean,
        val isReaction: Boolean,
        val isRiposte: Boolean = false,
    ) : GameEvent

    data class StatusApplied(val unitId: Int, val status: StatusType, val duration: Int) : GameEvent

    data class UnitDestroyed(val unitId: Int, val hex: Hex, val archetypeId: String) : GameEvent

    data class FeatureDamaged(
        val hex: Hex,
        val featureId: Int,
        val type: FeatureType,
        val hpBefore: Int,
        val hpAfter: Int,
    ) : GameEvent

    data class FeatureDestroyed(val hex: Hex, val featureId: Int, val type: FeatureType) : GameEvent

    data class FeatureSpawned(val hex: Hex, val featureId: Int, val type: FeatureType) : GameEvent

    data class Explosion(val hex: Hex, val radius: Int) : GameEvent

    data class PushResolved(val unitId: Int, val from: Hex, val to: Hex) : GameEvent

    data class Healed(val unitId: Int, val amount: Int, val hpAfter: Int) : GameEvent

    data class ShieldGained(val unitId: Int, val amount: Int, val shieldAfter: Int) : GameEvent

    data class UnitSpawned(val unitId: Int, val hex: Hex, val archetypeId: String) : GameEvent

    data class Teleported(val unitId: Int, val from: Hex, val to: Hex) : GameEvent

    data class BridgeToggled(val group: Int, val active: Boolean) : GameEvent

    data class TurretCaptured(val hex: Hex, val featureId: Int, val side: Side) : GameEvent

    data class GeneratorDisabled(val hex: Hex, val featureId: Int) : GameEvent

    data class ConsoleUsed(val hex: Hex, val featureId: Int) : GameEvent

    data class HazardDamage(val unitId: Int, val hex: Hex, val amount: Int) : GameEvent

    data class RoundEnded(val round: Int) : GameEvent

    data class RoundStarted(val round: Int, val firstSide: Side) : GameEvent

    data class ReactionPoolRefilled(val side: Side, val points: Int) : GameEvent

    data class ObjectiveCompleted(val objectiveId: String) : GameEvent

    data class GameEnded(val outcome: BattleOutcome) : GameEvent
}
