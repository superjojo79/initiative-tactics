package io.github.superjojo79.initiative.engine.catalog

import io.github.superjojo79.initiative.engine.model.DamageKind
import io.github.superjojo79.initiative.engine.model.Feature
import io.github.superjojo79.initiative.engine.model.FeatureType
import io.github.superjojo79.initiative.engine.model.Faction
import io.github.superjojo79.initiative.engine.model.Hex
import io.github.superjojo79.initiative.engine.model.ObjectiveDef
import io.github.superjojo79.initiative.engine.model.ReactionType
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.model.StatusType
import io.github.superjojo79.initiative.engine.model.TerrainType
import io.github.superjojo79.initiative.engine.model.UnitTrait
import io.github.superjojo79.initiative.engine.model.WeaponTrait
import io.github.superjojo79.initiative.engine.text.Loc

/** Statistique modifiable par un talent ou un équipement. */
enum class StatType { MAX_HP, ARMOR, MOVE, SIGHT, INITIATIVE, REACTION_MAX, MAX_SHIELD, SHIELD_REGEN, MAX_PA }

/** Effet déclaratif d'un talent ou d'un palier d'équipement, appliqué à la résolution de l'unité. */
sealed interface UnitEffect {
    data class Stat(val stat: StatType, val delta: Int) : UnitEffect

    /** +delta à la puissance de l'arme de base. */
    data class WeaponPower(val delta: Int) : UnitEffect

    /** +delta à la portée maximale de l'arme de base. */
    data class WeaponRange(val delta: Int) : UnitEffect

    /** Octroie une aptitude supplémentaire. */
    data class GrantAbility(val abilityId: String) : UnitEffect

    /** Modifie le coût d'une réaction (négatif = moins cher). */
    data class ReactionCost(val type: ReactionType, val delta: Int) : UnitEffect

    /** Modifie la puissance d'une réaction (tir de garde, riposte, embuscade) ou sa réduction (esquive, brouillage) ou son bouclier (bouclier d'urgence). */
    data class ReactionPower(val type: ReactionType, val delta: Int) : UnitEffect

    /** Octroie un trait d'unité. */
    data class GrantTrait(val trait: UnitTrait) : UnitEffect
}

/** Arme définie dans le catalogue. */
data class WeaponDef(
    val id: String,
    val name: Loc,
    val kind: DamageKind,
    val power: Int,
    val minRange: Int,
    val maxRange: Int,
    val traits: Set<WeaponTrait> = emptySet(),
)

/**
 * Comportement d'une aptitude active. Chaque valeur de [AbilityKind] a une sémantique fixée par les règles :
 *
 * - [AREA_SUPPRESSION] : hexagone cible dans [minRange]..[maxRange], ligne de vue requise ; toutes les unités
 *   ennemies dans un rayon [aoe] autour de la cible subissent [power] dégâts (type [damageKind]) et reçoivent
 *   le statut [appliesStatus] pendant [statusDuration] manches. Les alliés ne sont pas touchés.
 * - [MARK] : unité ennemie ciblée dans la portée, ligne de vue requise ; applique [appliesStatus] (MARQUE) ;
 *   aucun dégât, aucune fenêtre de réaction.
 * - [DEPLOY_TURRET] : hexagone libre et traversable dans la portée ; déploie une tourelle alliée
 *   (PV [featureHp], puissance [featurePower], portée [featureRange]).
 * - [NANITE_REPAIR] : unité alliée (ou soi-même) dans la portée ; rend [heal] PV (sans dépasser les PV max).
 * - [ROCKET_SALVO] : hexagone cible dans la portée (la ligne de vue n'est pas requise) ; toutes les unités et
 *   structures destructibles dans un rayon [aoe] subissent [power] dégâts (les alliés aussi).
 * - [SHIELD_PROJECTION] : unité alliée (ou soi-même) dans la portée ; ajoute [shieldGain] bouclier
 *   (plafond : maxShield + [shieldGain], ou [shieldGain] si l'unité n'a pas de bouclier de base).
 * - [CHARGE] : unité ennemie dans la portée ; l'unité se déplace vers un hexagone libre adjacent à la cible
 *   (coût de déplacement ≤ [dash]) puis frappe au corps à corps avec [power] ; fenêtre de réaction ouverte.
 * - [ACID_SPIT] : unité ennemie dans la portée, ligne de vue non requise et couvert ignoré (`arc`), dégâts
 *   [power] + statut [appliesStatus] ; fenêtre de réaction ouverte.
 * - [SPAWN_SWARM] : hexagone libre et traversable dans la portée ; invoque une unité de l'archétype [spawnUnit]
 *   du même camp ; l'unité invoquée est marquée `activated = true` (elle n'agit pas avant la manche suivante).
 * - [SHOCKWAVE] : hexagone cible dans la portée (≤ 1) ; unités dans un rayon [aoe] subissent [power] dégâts
 *   (ennemies uniquement) et sont repoussées de [push] hexes à l'opposé du lanceur.
 * - [JAM_PULSE] : hexagone cible dans la portée (ligne de vue non requise) ; unités ennemies dans un rayon
 *   [aoe] reçoivent [appliesStatus] pendant [statusDuration] (aucun dégât).
 * - [PHASE_JUMP] : hexagone libre et traversable dans la portée ; téléporte le lanceur (ignore les obstacles).
 * - [ENERGY_BARRIER] : hexagone libre et traversable dans la portée ; déploie une barrière (PV [featureHp]).
 * - [SHIELD_SURGE] : soi-même ; ajoute [shieldGain] bouclier (plafond : maxShield + [shieldGain]).
 * - [PIERCING_SHOT] : unité ennemie dans la portée, ligne de vue requise ; dégâts [power] perforants ;
 *   fenêtre de réaction ouverte.
 *
 * Sauf mention contraire, la cible est l'hexagone [targetHex] de l'action `UseAbility`.
 */
enum class AbilityKind {
    AREA_SUPPRESSION,
    MARK,
    DEPLOY_TURRET,
    NANITE_REPAIR,
    ROCKET_SALVO,
    SHIELD_PROJECTION,
    CHARGE,
    ACID_SPIT,
    SPAWN_SWARM,
    SHOCKWAVE,
    JAM_PULSE,
    PHASE_JUMP,
    ENERGY_BARRIER,
    SHIELD_SURGE,
    PIERCING_SHOT,
}

/** Filtre des cibles d'un statut appliqué par une aptitude. */
enum class StatusFilter { ENEMIES, ALLIES, ALL }

/** Aptitude active. */
data class AbilityDef(
    val id: String,
    val name: Loc,
    val description: Loc,
    val kind: AbilityKind,
    val costPa: Int = 1,
    /** Rechargement en manches (0 = utilisable à chaque activation). */
    val cooldown: Int = 0,
    val minRange: Int = 0,
    val maxRange: Int = 0,
    val needsLos: Boolean = true,
    val aoe: Int = 0,
    val power: Int = 0,
    val damageKind: DamageKind = DamageKind.SHOT,
    val piercing: Boolean = false,
    val arc: Boolean = false,
    val antiStructure: Boolean = false,
    val appliesStatus: StatusType? = null,
    val statusDuration: Int = 0,
    val statusTargets: StatusFilter = StatusFilter.ENEMIES,
    val heal: Int = 0,
    val shieldGain: Int = 0,
    val push: Int = 0,
    val dash: Int = 0,
    val spawnUnit: String? = null,
    val spawnFeature: FeatureType? = null,
    val featureHp: Int = 0,
    val featurePower: Int = 0,
    val featureRange: Int = 0,
    val canTargetEmptyHex: Boolean = false,
    val selfOnly: Boolean = false,
)

/** Talent débloqué par palier (2 choix par palier : paliers 1, 2, 3 aux niveaux 2, 4, 6). */
data class TalentDef(
    val id: String,
    val tier: Int,
    val name: Loc,
    val description: Loc,
    val effects: List<UnitEffect>,
)

enum class EquipSlot { WEAPON, ARMOR, MODULE }

data class EquipCost(val credits: Int, val alloys: Int = 0, val cores: Int = 0)

/** Palier d'équipement : coût pour l'atteindre (null pour le palier de base) et bonus cumulatifs. */
data class EquipmentTier(
    val cost: EquipCost?,
    val bonuses: List<UnitEffect>,
    val summary: Loc,
)

/** Voie d'évolution d'un emplacement d'équipement (palier 1 = base, puis paliers 2 et 3). */
data class EquipmentPath(
    val id: String,
    val slot: EquipSlot,
    val name: Loc,
    val tiers: List<EquipmentTier>,
)

/** Définition d'un archétype de combattant. */
data class ArchetypeDef(
    val id: String,
    val faction: Faction,
    val name: Loc,
    val role: Loc,
    val description: Loc,
    val maxHp: Int,
    val armor: Int,
    val move: Int,
    val sight: Int,
    val initiative: Int,
    val reactionMax: Int,
    val weapon: WeaponDef,
    val shield: Int = 0,
    val shieldRegen: Int = 0,
    val maxPa: Int = 2,
    val abilityIds: List<String> = emptyList(),
    val talents: List<TalentDef> = emptyList(),
    val equipPaths: List<EquipmentPath> = emptyList(),
    val traits: Set<UnitTrait> = emptySet(),
    val reactionCosts: Map<ReactionType, Int> = emptyMap(),
    /** Coût de recrutement en campagne (null = non recrutable). */
    val recruitCost: EquipCost? = null,
    /** Incluse dans les compositions d'escarmouche et les vagues ennemies. */
    val standard: Boolean = true,
    /** Archétype de boss (affiché comme tel, exclu des compositions standard). */
    val boss: Boolean = false,
) {
    /** Talents du palier [tier] (1..3), deux options attendues. */
    fun talentsOfTier(tier: Int): List<TalentDef> = talents.filter { it.tier == tier }
}

/** Placement d'une retouche de terrain sur une cellule offset. */
data class TerrainPlacement(val cell: Cell, val terrain: TerrainType, val elevation: Int = 0)

/** Placement d'un élément sur une cellule offset (l'identifiant de l'élément est conservé). */
data class FeaturePlacement(val cell: Cell, val feature: Feature, val terrain: TerrainType? = null)

/** Placement d'une unité sur une cellule offset. */
data class UnitPlacement(val archetypeId: String, val cell: Cell, val tags: Set<String> = emptySet())

/** Cellule offset « odd-r ». */
data class Cell(val col: Int, val row: Int) {
    fun toHex(): Hex = Hex.fromOffset(col, row)
}

/** Thème de génération de carte. */
enum class MapTheme { ASTEROID, RUINS, HIVE, REACTOR, NEBULA }

/** Récompenses et barème d'XP d'une mission. */
data class MissionRewards(
    val credits: Int = 0,
    val alloys: Int = 0,
    val cores: Int = 0,
    val xpBase: Int = 60,
    val xpKill: Int = 20,
    val xpObjective: Int = 40,
)

/** Définition complète d'une mission de campagne. */
data class MissionDef(
    val id: String,
    val index: Int,
    val title: Loc,
    val briefing: Loc,
    val hint: Loc? = null,
    val seed: Long,
    val width: Int,
    val height: Int,
    val theme: MapTheme,
    /** Retouches de terrain appliquées après la génération procédurale. */
    val terrain: List<TerrainPlacement> = emptyList(),
    /** Éléments placés après la génération (leurs identifiants doivent être uniques). */
    val features: List<FeaturePlacement> = emptyList(),
    /** Cellules de déploiement du joueur, dans l'ordre de l'escouade. */
    val playerDeployment: List<Cell>,
    /** Nombre de places de déploiement utilisées (≤ taille de l'escouade). */
    val squadSize: Int,
    val enemies: List<UnitPlacement>,
    val objectives: List<ObjectiveDef>,
    /** Ajustement de la réserve de réactions par camp (tutoriel). */
    val reactionBonus: Map<Side, Int> = emptyMap(),
    val rewards: MissionRewards = MissionRewards(),
    /** Les unités du joueur commencent avec ce bonus de PV (facultatif). */
    val tutorial: Boolean = false,
)

/** Catalogue complet du jeu : archétypes, aptitudes, missions. */
data class Catalog(
    val archetypes: Map<String, ArchetypeDef>,
    val abilities: Map<String, AbilityDef>,
    val missions: List<MissionDef>,
) {
    fun archetype(id: String): ArchetypeDef =
        archetypes[id] ?: error("Archétype inconnu : $id")

    fun ability(id: String): AbilityDef =
        abilities[id] ?: error("Aptitude inconnue : $id")

    fun mission(id: String): MissionDef? = missions.firstOrNull { it.id == id }

    fun missionsTriees(): List<MissionDef> = missions.sortedBy { it.index }

    fun archetypesDe(faction: Faction): List<ArchetypeDef> =
        archetypes.values.filter { it.faction == faction }.sortedBy { it.id }
}
