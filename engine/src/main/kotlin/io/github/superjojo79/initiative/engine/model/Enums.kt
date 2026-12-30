package io.github.superjojo79.initiative.engine.model

/** Camp au sein d'une bataille. */
enum class Side {
    PLAYER,
    ENEMY;

    fun opponent(): Side = if (this == PLAYER) ENEMY else PLAYER
}

/** Espèce / faction d'origine. */
enum class Faction { CONCORDE, XYLAR, REGISTRE }

enum class TerrainType {
    /** Régolithe plat : coût 1, aucun couvert. */
    PLAIN,

    /** Débris métalliques : coût 2, demi-couvert (1). */
    DEBRIS,

    /** Cristaux : infranchissable, bloque la vue. */
    CRYSTAL,

    /** Bloc / structure : infranchissable, bloque la vue. */
    BLOCK,

    /** Spores : coût 1, demi-couvert (1). */
    SPORES,

    /** Nappe de plasma : coût 1, 2 dégâts au passage et en fin de manche. */
    PLASMA,

    /** Vide : infranchissable sauf pont actif. */
    VOID,
}

enum class FeatureType { EXPLOSIVE, CONSOLE, TURRET, GENERATOR, BEACON, BRIDGE, BARRIER }

enum class StatusType {
    /** +2 dégâts subis. */
    MARKED,

    /** -1 PA à la prochaine activation, -1 puissance infligée. */
    SUPPRESSED,

    /** -1 mouvement. */
    SLOWED,

    /** Saute la prochaine activation, ne peut pas réagir. */
    STUNNED,

    /** 2 dégâts en fin de manche. */
    BURNING,
}

enum class ReactionType {
    /** Tir de garde déclenché par un déplacement ennemi à portée. */
    OVERWATCH,

    /** Esquive : réduit les dégâts de l'attaque en cours. */
    DODGE,

    /** Riposte après avoir survécu à une attaque. */
    RIPOSTE,

    /** Guerre électronique : réduit les dégâts d'une attaque subie par un allié proche. */
    JAMMING,

    /** Embuscade : frappe une cible qui vient s'arrêter à 2 hexes ou moins. */
    AMBUSH,

    /** Bouclier d'urgence : gain de bouclier avant résolution de l'attaque. */
    EMERGENCY_SHIELD,
}

enum class DamageKind { SHOT, MELEE, EXPLOSIVE, ACID, ENERGY }

enum class WeaponTrait {
    /** Ignore l'armure de la cible. */
    PIERCING,

    /** Arme de corps à corps (portée 1). */
    MELEE,

    /** Tir en cloche : ignore la ligne de vue et le couvert. */
    ARC,

    /** +2 dégâts contre les structures. */
    ANTI_STRUCTURE,
}

enum class UnitTrait {
    /** Ignore les surcoûts de terrain et les dégâts de plasma. */
    CLIMBER,

    /** Autorise la réaction BROUILLAGE (rayon 3). */
    EWAR,

    /** Autorise la réaction EMBUSCADE (cible à 2 hexes ou moins). */
    AMBUSHER,
}

enum class ConsoleEffect { TOGGLE_BRIDGE, CAPTURE_TURRET, DISABLE_GENERATOR }

/** Types de dégâts de zone / éléments de terrain appliqués à une explosion. */
enum class ExplosionSource { EXPLOSIVE, ABILITY }
