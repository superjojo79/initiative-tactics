package io.github.superjojo79.initiative.engine.campaign

import io.github.superjojo79.initiative.engine.ai.AiDifficulty
import io.github.superjojo79.initiative.engine.battle.BattleFactory
import io.github.superjojo79.initiative.engine.catalog.Catalog
import io.github.superjojo79.initiative.engine.catalog.Catalogue
import io.github.superjojo79.initiative.engine.catalog.MissionDef
import io.github.superjojo79.initiative.engine.model.Action
import io.github.superjojo79.initiative.engine.model.Hex
import io.github.superjojo79.initiative.engine.model.ReactionType
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.session.BattleSession
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Point de reprise versionné d'une bataille de campagne.
 *
 * Le moteur étant pur et déterministe, l'état complet d'une bataille se reconstruit à partir de
 * l'état initial (mission + escouade déployée, tous deux figés dans le checkpoint) et de la suite
 * ordonnée des actions appliquées (joueur et IA). Le checkpoint ne contient donc aucune sérialisation
 * du modèle interne `BattleState` : seules des données stables et versionnées sont écrites.
 *
 * @property version version du format de checkpoint ([BattleCheckpointIo.VERSION]).
 * @property attemptId identifiant unique de la tentative de mission (idempotence de la récompense).
 * @property missionId identifiant de la mission de campagne jouée.
 * @property difficulty nom de la difficulté d'IA utilisée (campagne : `VETERAN`).
 * @property units escouade déployée au lancement, dans l'ordre de déploiement.
 * @property actions actions appliquées depuis l'état initial, encodées par [BattleCheckpointIo.encodeAction].
 */
@Serializable
data class BattleCheckpoint(
    val version: Int = BattleCheckpointIo.VERSION,
    val attemptId: String,
    val missionId: String,
    val difficulty: String = AiDifficulty.VETERAN.name,
    val units: List<RosterUnit>,
    val actions: List<String> = emptyList(),
)

/** Résultat du décodage d'un checkpoint : valide, ou invalide avec une raison lisible. */
sealed interface CheckpointDecode {
    data class Valid(val checkpoint: BattleCheckpoint) : CheckpointDecode
    data class Invalid(val reason: String) : CheckpointDecode
}

/** Résultat d'une tentative de reprise : session prête, ou reprise indisponible avec une raison. */
sealed interface CheckpointResume {
    data class Ready(val session: BattleSession, val mission: MissionDef) : CheckpointResume
    data class Unavailable(val reason: String) : CheckpointResume
}

/**
 * Sérialisation et rejeu des checkpoints de bataille de campagne.
 *
 * Le format est versionné indépendamment de la sauvegarde de campagne (`campaign_json_v1`) : un
 * checkpoint d'une version inconnue est refusé avec une raison explicite sans toucher à la campagne.
 */
object BattleCheckpointIo {

    /** Version courante du format de checkpoint. */
    const val VERSION: Int = 1

    /** Nombre maximal d'actions rejouables dans un checkpoint (garde-fou de taille). */
    const val MAX_ACTIONS: Int = 10_000

    private val format: Json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    /** Encode [checkpoint] en JSON compact. */
    fun encode(checkpoint: BattleCheckpoint): String =
        format.encodeToString(BattleCheckpoint.serializer(), checkpoint)

    /**
     * Décode et valide un checkpoint. Renvoie [CheckpointDecode.Invalid] avec une raison explicite
     * si le texte est vide, malformé, d'une version inconnue ou incohérent (escouade vide ou trop
     * grande, archétype inconnu, historique trop long…).
     */
    fun decode(json: String): CheckpointDecode {
        val text = json.trim()
        if (text.isEmpty()) return CheckpointDecode.Invalid("checkpoint vide")
        val checkpoint = try {
            format.decodeFromString(BattleCheckpoint.serializer(), text)
        } catch (e: Exception) {
            return CheckpointDecode.Invalid("checkpoint illisible")
        }
        val problem = validate(checkpoint, Catalogue.jeu)
        return if (problem == null) CheckpointDecode.Valid(checkpoint) else CheckpointDecode.Invalid(problem)
    }

    /** Vrai si [attemptId] correspond déjà à la tentative dont la récompense a été appliquée. */
    fun isAlreadyRewarded(lastRewardedAttemptId: String?, attemptId: String?): Boolean =
        !attemptId.isNullOrBlank() && attemptId == lastRewardedAttemptId

    /**
     * Reconstruit la session de bataille décrite par [checkpoint] en rejouant ses actions.
     * Renvoie [CheckpointResume.Unavailable] si la mission, la difficulté ou une action ne sont plus
     * valides (contenu modifié entre deux versions, checkpoint altéré…).
     */
    fun resume(catalog: Catalog, checkpoint: BattleCheckpoint): CheckpointResume {
        val problem = validate(checkpoint, catalog)
        if (problem != null) return CheckpointResume.Unavailable(problem)
        val mission = catalog.missions.firstOrNull { it.id == checkpoint.missionId }
            ?: return CheckpointResume.Unavailable("mission inconnue")
        val difficulty = AiDifficulty.entries.firstOrNull { it.name == checkpoint.difficulty }
            ?: return CheckpointResume.Unavailable("difficulté d'IA inconnue")
        val initial = try {
            BattleFactory.mission(catalog, checkpoint.units, mission)
        } catch (e: Exception) {
            return CheckpointResume.Unavailable("état initial impossible à reconstruire")
        }
        val session = try {
            BattleSession(catalog, initial, aiSide = Side.ENEMY, difficulty = difficulty)
        } catch (e: Exception) {
            return CheckpointResume.Unavailable("session de bataille impossible à recréer")
        }
        for ((index, token) in checkpoint.actions.withIndex()) {
            val action = decodeAction(token)
                ?: return CheckpointResume.Unavailable("action invalide à l'étape ${index + 1}")
            val result = try {
                session.apply(action)
            } catch (e: Exception) {
                return CheckpointResume.Unavailable("action refusée au rejeu (étape ${index + 1})")
            }
            if (!result.ok || result.state == null) {
                return CheckpointResume.Unavailable("action refusée au rejeu (étape ${index + 1})")
            }
        }
        return CheckpointResume.Ready(session, mission)
    }

    /** Vérifie les invariants du checkpoint ; renvoie une raison lisible, ou `null` s'il est valide. */
    private fun validate(checkpoint: BattleCheckpoint, catalog: Catalog): String? {
        if (checkpoint.version != VERSION) return "version de checkpoint inconnue (${checkpoint.version})"
        if (checkpoint.attemptId.isBlank()) return "identifiant de tentative manquant"
        if (checkpoint.missionId.isBlank()) return "mission manquante"
        if (checkpoint.units.isEmpty() || checkpoint.units.size > CampaignRules.MAX_ROSTER) {
            return "escouade invalide"
        }
        val archetypes = catalog.archetypes
        if (checkpoint.units.any { it.archetypeId !in archetypes }) return "archétype inconnu"
        if (checkpoint.actions.size > MAX_ACTIONS) return "historique d'actions trop long"
        return null
    }

    /** Encode une [Action] en jeton texte compact et stable (une ligne). */
    fun encodeAction(action: Action): String = when (action) {
        is Action.Move -> "M|${action.unitId}|${action.destination.q}|${action.destination.r}"
        is Action.Attack -> "A|${action.unitId}|${action.targetHex.q}|${action.targetHex.r}"
        is Action.UseAbility ->
            "U|${action.unitId}|${action.abilityId}|${action.targetHex.q}|${action.targetHex.r}"
        is Action.Interact -> "I|${action.unitId}|${action.targetHex.q}|${action.targetHex.r}"
        is Action.EndActivation -> "E|${action.unitId}"
        is Action.React -> "R|${action.unitId}|${action.type.name}"
        Action.DeclineReaction -> "D"
    }

    /** Décode un jeton produit par [encodeAction] ; renvoie `null` si le jeton est invalide. */
    fun decodeAction(token: String): Action? {
        val parts = token.trim().split('|')
        return when (parts.firstOrNull()) {
            "M" -> {
                if (parts.size != 4) return null
                val unitId = parts[1].toIntOrNull() ?: return null
                val q = parts[2].toIntOrNull() ?: return null
                val r = parts[3].toIntOrNull() ?: return null
                Action.Move(unitId, Hex(q, r))
            }
            "A" -> {
                if (parts.size != 4) return null
                val unitId = parts[1].toIntOrNull() ?: return null
                val q = parts[2].toIntOrNull() ?: return null
                val r = parts[3].toIntOrNull() ?: return null
                Action.Attack(unitId, Hex(q, r))
            }
            "U" -> {
                if (parts.size != 5) return null
                val unitId = parts[1].toIntOrNull() ?: return null
                val abilityId = parts[2].takeIf { it.isNotBlank() } ?: return null
                val q = parts[3].toIntOrNull() ?: return null
                val r = parts[4].toIntOrNull() ?: return null
                Action.UseAbility(unitId, abilityId, Hex(q, r))
            }
            "I" -> {
                if (parts.size != 4) return null
                val unitId = parts[1].toIntOrNull() ?: return null
                val q = parts[2].toIntOrNull() ?: return null
                val r = parts[3].toIntOrNull() ?: return null
                Action.Interact(unitId, Hex(q, r))
            }
            "E" -> {
                if (parts.size != 2) return null
                val unitId = parts[1].toIntOrNull() ?: return null
                Action.EndActivation(unitId)
            }
            "R" -> {
                if (parts.size != 3) return null
                val unitId = parts[1].toIntOrNull() ?: return null
                val type = ReactionType.entries.firstOrNull { it.name == parts[2] } ?: return null
                Action.React(unitId, type)
            }
            "D" -> if (parts.size == 1) Action.DeclineReaction else null
            else -> null
        }
    }
}
