package io.github.superjojo79.initiative.engine.campaign

import io.github.superjojo79.initiative.engine.catalog.ArchetypeIds
import io.github.superjojo79.initiative.engine.catalog.Catalogue
import io.github.superjojo79.initiative.engine.catalog.Catalog
import io.github.superjojo79.initiative.engine.catalog.EquipCost
import io.github.superjojo79.initiative.engine.catalog.EquipSlot
import io.github.superjojo79.initiative.engine.catalog.MissionDef
import io.github.superjojo79.initiative.engine.catalog.TalentDef
import io.github.superjojo79.initiative.engine.model.BattleOutcome
import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.engine.model.Side
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Vétéran de campagne : archétype, expérience, talents choisis et paliers d'équipement. */
@Serializable
data class RosterUnit(
    val id: Int,
    val archetypeId: String,
    val name: String? = null,
    val xp: Int = 0,
    val talents: List<String> = emptyList(),
    /** Palier par emplacement : clés "WEAPON", "ARMOR", "MODULE" (valeurs 1..3, défaut 1). */
    val equip: Map<String, Int> = emptyMap(),
)

/** État persistant de la campagne « Front Stellaire ». */
@Serializable
data class CampaignState(
    val version: Int = 1,
    /** Index de la prochaine mission à jouer. */
    val missionIndex: Int = 0,
    val roster: List<RosterUnit>,
    /** Identifiants des unités déployées (≤ [CampaignRules.MAX_SQUAD]), dans l'ordre de déploiement. */
    val squad: List<Int>,
    val credits: Int,
    val alloys: Int,
    val cores: Int,
    val completedMissions: List<String> = emptyList(),
    val nextUnitId: Int,
)

/** Gain d'expérience d'une unité déployée lors d'une mission. */
data class XpGain(val unitId: Int, val xp: Int, val newLevel: Int, val leveledUp: Boolean)

/** Résultat complet d'une mission : nouvel état de campagne, butin et montées de niveau. */
data class MissionResult(
    val state: CampaignState,
    val victory: Boolean,
    val creditsGained: Int,
    val alloysGained: Int,
    val coresGained: Int,
    val xpGains: List<XpGain>,
    val leveledUpUnitIds: List<Int>,
)

/**
 * Règles de progression de la campagne (hors bataille) : niveaux, talents, équipement, recrutement,
 * composition d'escouade et application du résultat d'une mission. Aucune dépendance à `rules`.
 */
object CampaignRules {

    /** Taille maximale de l'escouade déployée. */
    const val MAX_SQUAD: Int = 5

    /** Taille maximale du roster (unités possédées). */
    const val MAX_ROSTER: Int = 8

    /** Niveau maximal d'un vétéran. */
    const val MAX_LEVEL: Int = 6

    /** Seuils d'XP cumulée des niveaux 1 à 6. */
    private val LEVEL_THRESHOLDS: IntArray = intArrayOf(0, 100, 220, 380, 600, 900)

    /** Niveau requis pour débloquer chacun des trois paliers de talent. */
    private val TALENT_TIER_LEVELS: IntArray = intArrayOf(2, 4, 6)

    /** Nombre de paliers de talents par archétype. */
    const val TALENT_TIERS: Int = 3

    /** Paliers d'équipement par emplacement. */
    const val EQUIP_TIERS: Int = 3

    /** Pourcentage d'XP conservé par une unité détruite en victoire. */
    private const val DESTROYED_XP_PERCENT: Int = 60

    /** Pourcentage de `xpBase` reçu par une unité survivante en défaite. */
    private const val DEFEAT_XP_PERCENT: Int = 25

    /** Préfixe du tag qui relie une unité de bataille à son vétéran de roster. */
    private const val ROSTER_TAG_PREFIX: String = "roster:"

    /** Campagne neuve : légionnaire, sapeur et éclaireur, sans ressource ni équipement amélioré. */
    fun newCampaign(): CampaignState {
        val roster = listOf(
            RosterUnit(id = 0, archetypeId = ArchetypeIds.LEGIONNAIRE),
            RosterUnit(id = 1, archetypeId = ArchetypeIds.SAPEUR),
            RosterUnit(id = 2, archetypeId = ArchetypeIds.ECLAIREUR),
        )
        return CampaignState(
            version = 1,
            missionIndex = 0,
            roster = roster,
            squad = roster.map { it.id },
            credits = 0,
            alloys = 0,
            cores = 0,
            completedMissions = emptyList(),
            nextUnitId = roster.size,
        )
    }

    /** Niveau (1..6) correspondant à une expérience cumulée [xp]. */
    fun levelOf(xp: Int): Int {
        val clamped = xp.coerceAtLeast(0)
        for (index in LEVEL_THRESHOLDS.indices.reversed()) {
            if (clamped >= LEVEL_THRESHOLDS[index]) return index + 1
        }
        return 1
    }

    /** Expérience cumulée nécessaire pour atteindre [level] (borné à 1..6 ; niveau 1 → 0). */
    fun xpForLevel(level: Int): Int = LEVEL_THRESHOLDS[level.coerceIn(1, MAX_LEVEL) - 1]

    /**
     * Paliers de talent (1..3) débloqués par le niveau de [unit] et encore sans choix.
     * Un palier est débloqué aux niveaux 2, 4 et 6 (paliers 1, 2 et 3).
     */
    fun availableTalentTiers(unit: RosterUnit, catalog: Catalog): List<Int> {
        val archetype = catalog.archetypes[unit.archetypeId] ?: return emptyList()
        val level = levelOf(unit.xp)
        val chosenTiers = archetype.talents
            .filter { it.id in unit.talents }
            .map { it.tier }
            .toSet()
        return (1..TALENT_TIERS).filter { tier ->
            level >= TALENT_TIER_LEVELS[tier - 1] &&
                tier !in chosenTiers &&
                archetype.talentsOfTier(tier).isNotEmpty()
        }
    }

    /**
     * Choisit le talent [talentId] pour l'unité [unitId] si son palier est débloqué et pas encore choisi.
     * Renvoie null si l'unité, le talent ou le palier sont invalides.
     */
    fun chooseTalent(state: CampaignState, unitId: Int, talentId: String, catalog: Catalog): CampaignState? {
        val unit = state.roster.firstOrNull { it.id == unitId } ?: return null
        val archetype = catalog.archetypes[unit.archetypeId] ?: return null
        val talent: TalentDef = archetype.talents.firstOrNull { it.id == talentId } ?: return null
        if (talent.tier !in availableTalentTiers(unit, catalog)) return null
        if (unit.talents.size >= TALENT_TIERS) return null
        val updated = unit.copy(talents = unit.talents + talentId)
        return state.copy(roster = state.roster.map { if (it.id == unitId) updated else it })
    }

    /** Palier d'équipement atteint (1..3) par [unit] sur l'emplacement [slot] ; 1 par défaut. */
    fun equipTier(unit: RosterUnit, slot: EquipSlot): Int =
        (unit.equip[slot.name] ?: 1).coerceIn(1, EQUIP_TIERS)

    /**
     * Achète le palier suivant de l'emplacement [slot] pour l'unité [unitId].
     * Renvoie null si l'emplacement est au palier maximal, la voie absente ou les ressources insuffisantes.
     */
    fun upgradeEquipment(state: CampaignState, unitId: Int, slot: EquipSlot, catalog: Catalog): CampaignState? {
        val unit = state.roster.firstOrNull { it.id == unitId } ?: return null
        val archetype = catalog.archetypes[unit.archetypeId] ?: return null
        val path = archetype.equipPaths.firstOrNull { it.slot == slot } ?: return null
        val currentTier = equipTier(unit, slot)
        if (currentTier >= EQUIP_TIERS || currentTier >= path.tiers.size) return null
        // La liste `tiers` est indexée à partir de 0 : le palier suivant se trouve à l'index `currentTier`.
        val nextTier = path.tiers[currentTier]
        val cost: EquipCost = nextTier.cost ?: return null
        if (!canAfford(state, cost)) return null
        val updated = unit.copy(equip = unit.equip + (slot.name to currentTier + 1))
        return state.copy(
            roster = state.roster.map { if (it.id == unitId) updated else it },
            credits = state.credits - cost.credits,
            alloys = state.alloys - cost.alloys,
            cores = state.cores - cost.cores,
        )
    }

    /**
     * Recrute un nouvel archétype (archétype standard recrutable, pas déjà présent au roster, roster non plein,
     * ressources suffisantes). Le vétéran rejoint l'escouade s'il reste une place, sinon le banc.
     */
    fun recruit(state: CampaignState, archetypeId: String, catalog: Catalog): CampaignState? {
        val archetype = catalog.archetypes[archetypeId] ?: return null
        if (!archetype.standard || archetype.boss) return null
        val cost: EquipCost = archetype.recruitCost ?: return null
        if (state.roster.size >= MAX_ROSTER) return null
        if (state.roster.any { it.archetypeId == archetypeId }) return null
        if (!canAfford(state, cost)) return null
        val recruit = RosterUnit(id = state.nextUnitId, archetypeId = archetypeId)
        val squad = if (state.squad.size < MAX_SQUAD) state.squad + recruit.id else state.squad
        return state.copy(
            roster = state.roster + recruit,
            squad = squad,
            credits = state.credits - cost.credits,
            alloys = state.alloys - cost.alloys,
            cores = state.cores - cost.cores,
            nextUnitId = state.nextUnitId + 1,
        )
    }

    /**
     * Remplace la composition de l'escouade par [unitIds] (ordonnés). Renvoie null si la liste est vide,
     * dépasse [MAX_SQUAD], contient un doublon ou un identifiant absent du roster.
     */
    fun setSquad(state: CampaignState, unitIds: List<Int>): CampaignState? {
        if (unitIds.isEmpty() || unitIds.size > MAX_SQUAD) return null
        if (unitIds.toSet().size != unitIds.size) return null
        val rosterIds = state.roster.map { it.id }.toSet()
        if (unitIds.any { it !in rosterIds }) return null
        return state.copy(squad = unitIds)
    }

    /** Unités de l'escouade, dans l'ordre de déploiement de `state.squad` (les identifiants orphelins sont ignorés). */
    fun squadUnits(state: CampaignState): List<RosterUnit> =
        state.squad.mapNotNull { id -> state.roster.firstOrNull { it.id == id } }

    /** Prochaine mission à jouer d'après `state.missionIndex`, ou null si la campagne est terminée. */
    fun nextMission(state: CampaignState, catalog: Catalog): MissionDef? =
        catalog.missionsTriees().firstOrNull { it.index == state.missionIndex }

    /**
     * Applique le résultat de [mission] jouée sur [battle] à l'état de campagne [state].
     *
     * En victoire : récompenses de `mission.rewards`, index de mission avancé, mission marquée accomplie, XP par
     * unité déployée = `xpBase + xpKill × éliminations + xpObjective` (60 % de ce montant, arrondi bas, pour une
     * unité détruite). En défaite : aucun butin, pas d'XP sauf 25 % de `xpBase` (arrondi bas) pour chaque unité
     * déployée encore en vie. Les montées de niveau sont déduites des seuils d'XP.
     */
    fun applyMissionResult(
        catalog: Catalog,
        state: CampaignState,
        mission: MissionDef,
        battle: BattleState,
    ): MissionResult {
        val victory = battle.outcome == BattleOutcome.VICTORY
        val deployed = deployedVeterans(state, mission, battle)

        val rewards = mission.rewards
        val creditsGained = if (victory) rewards.credits else 0
        val alloysGained = if (victory) rewards.alloys else 0
        val coresGained = if (victory) rewards.cores else 0

        val xpGains = ArrayList<XpGain>(deployed.size)
        val updatedRoster = state.roster.map { member ->
            val veteran = deployed[member.id] ?: return@map member
            val destroyed = veteran.destroyed
            val kills = veteran.battleUnitId?.let { battle.stats[it]?.kills } ?: 0
            val grossXp = when {
                victory -> rewards.xpBase + rewards.xpKill * kills + rewards.xpObjective
                destroyed -> 0
                else -> rewards.xpBase * DEFEAT_XP_PERCENT / 100
            }
            val gained = if (destroyed) grossXp * DESTROYED_XP_PERCENT / 100 else grossXp
            val previousLevel = levelOf(member.xp)
            val newXp = member.xp + gained
            val newLevel = levelOf(newXp)
            xpGains.add(
                XpGain(
                    unitId = member.id,
                    xp = gained,
                    newLevel = newLevel,
                    leveledUp = newLevel > previousLevel,
                ),
            )
            member.copy(xp = newXp)
        }

        val leveledUp = xpGains.filter { it.leveledUp }.map { it.unitId }
        val completed = if (victory && mission.id !in state.completedMissions) {
            state.completedMissions + mission.id
        } else {
            state.completedMissions
        }
        val newState = state.copy(
            missionIndex = if (victory) maxOf(state.missionIndex, mission.index + 1) else state.missionIndex,
            roster = updatedRoster,
            credits = state.credits + creditsGained,
            alloys = state.alloys + alloysGained,
            cores = state.cores + coresGained,
            completedMissions = completed,
        )
        return MissionResult(
            state = newState,
            victory = victory,
            creditsGained = creditsGained,
            alloysGained = alloysGained,
            coresGained = coresGained,
            xpGains = xpGains,
            leveledUpUnitIds = leveledUp,
        )
    }

    /** Vrai si [state] peut payer [cost]. */
    private fun canAfford(state: CampaignState, cost: EquipCost): Boolean =
        state.credits >= cost.credits && state.alloys >= cost.alloys && state.cores >= cost.cores

    /** Vétéran déployé : identifiant de son unité de bataille (null si retirée de `battle.units`) et sort. */
    private class Deployed(val battleUnitId: Int?, val destroyed: Boolean)

    /**
     * Vétérans déployés, indexés par identifiant de roster. Les unités de bataille du joueur sont reliées au
     * roster par le tag `"roster:<id>"` (qu'elles soient encore dans `battle.units`, vivantes ou à 0 PV, ou
     * qu'elles en aient été retirées après destruction). Si les règles retirent les unités détruites de
     * `battle.units`, les vétérans manquants parmi les `min(taille escouade, squadSize)` premières unités de
     * l'escouade sont considérés comme déployés puis détruits (convention d'identifiants : i-ème unité déployée
     * = identifiant de bataille `i + 1`).
     */
    private fun deployedVeterans(state: CampaignState, mission: MissionDef, battle: BattleState): Map<Int, Deployed> {
        val result = LinkedHashMap<Int, Deployed>()
        battle.units.values
            .filter { it.side == Side.PLAYER }
            .forEach { unit ->
                val rosterId = unit.tags
                    .firstOrNull { it.startsWith(ROSTER_TAG_PREFIX) }
                    ?.removePrefix(ROSTER_TAG_PREFIX)
                    ?.toIntOrNull()
                if (rosterId != null) result[rosterId] = Deployed(unit.id, destroyed = !unit.alive)
            }
        val squad = squadUnits(state)
        val deployCount = minOf(squad.size, mission.squadSize)
        for (index in 0 until deployCount) {
            val member = squad[index]
            if (member.id !in result) result[member.id] = Deployed(battleUnitId = null, destroyed = true)
        }
        return result
    }
}

/** Sérialisation JSON de l'état de campagne (sauvegarde locale). */
object CampaignIo {

    /** Version de format acceptée par [decode]. */
    const val VERSION: Int = 1

    private val format: Json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    /** Encode [state] en JSON compact. */
    fun encode(state: CampaignState): String = format.encodeToString(CampaignState.serializer(), state)

    /**
     * Décode une sauvegarde JSON. Renvoie null si le texte est vide, illisible ou incohérent
     * (version inconnue, index de mission hors bornes, ressources négatives, roster ou escouade invalides…).
     */
    fun decode(json: String): CampaignState? {
        val text = json.trim()
        if (text.isEmpty()) return null
        val state = try {
            format.decodeFromString(CampaignState.serializer(), text)
        } catch (e: Exception) { // JSON malformé, champs manquants ou de mauvais type
            return null
        }
        return state.takeIf { isValid(it) }
    }

    /** Vrai si [state] respecte les invariants de la campagne. */
    fun isValid(state: CampaignState): Boolean {
        if (state.version != VERSION) return false
        if (state.missionIndex < 0 || state.missionIndex > Catalogue.jeu.missions.size) return false
        if (state.credits < 0 || state.alloys < 0 || state.cores < 0) return false
        if (state.roster.isEmpty() || state.roster.size > CampaignRules.MAX_ROSTER) return false
        val rosterIds = state.roster.map { it.id }
        if (rosterIds.toSet().size != rosterIds.size) return false
        if (rosterIds.any { it < 0 || it >= state.nextUnitId }) return false
        val archetypes = Catalogue.jeu.archetypes
        if (state.roster.any { it.xp < 0 || it.archetypeId !in archetypes }) return false
        if (state.roster.any { unit -> unit.equip.values.any { it !in 1..CampaignRules.EQUIP_TIERS } }) return false
        if (state.squad.isEmpty() || state.squad.size > CampaignRules.MAX_SQUAD) return false
        if (state.squad.toSet().size != state.squad.size) return false
        val rosterIdSet = rosterIds.toSet()
        if (state.squad.any { it !in rosterIdSet }) return false
        return true
    }
}
