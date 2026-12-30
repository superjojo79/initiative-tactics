package io.github.superjojo79.initiative.ui

import io.github.superjojo79.initiative.engine.catalog.AbilityKind
import io.github.superjojo79.initiative.engine.catalog.Catalog
import io.github.superjojo79.initiative.engine.catalog.EquipCost
import io.github.superjojo79.initiative.engine.catalog.EquipSlot
import io.github.superjojo79.initiative.engine.catalog.StatType
import io.github.superjojo79.initiative.engine.catalog.UnitEffect
import io.github.superjojo79.initiative.engine.campaign.RosterUnit
import io.github.superjojo79.initiative.engine.model.DamageKind
import io.github.superjojo79.initiative.engine.model.Faction
import io.github.superjojo79.initiative.engine.model.FeatureType
import io.github.superjojo79.initiative.engine.model.Hex
import io.github.superjojo79.initiative.engine.model.ReactionType
import io.github.superjojo79.initiative.engine.model.RuleError
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.model.StatusType
import io.github.superjojo79.initiative.engine.model.TerrainType
import io.github.superjojo79.initiative.engine.model.UnitState
import io.github.superjojo79.initiative.engine.model.UnitTrait
import io.github.superjojo79.initiative.engine.model.WeaponTrait
import io.github.superjojo79.initiative.engine.ai.AiDifficulty
import io.github.superjojo79.initiative.engine.model.BattleOutcome

/**
 * Libellés français de l'interface. Les textes de contenu du moteur (noms, descriptions) restent
 * dans [io.github.superjojo79.initiative.engine.text.Loc] et sont lus en français.
 */

/** Étiquette lisible d'une faction. */
fun Faction.label(): String = when (this) {
    Faction.CONCORDE -> "Concorde Terrienne"
    Faction.XYLAR -> "Ruche Xylar"
    Faction.REGISTRE -> "Registre"
}

/** Nom court d'une faction (boutons compacts). */
fun Faction.shortLabel(): String = when (this) {
    Faction.CONCORDE -> "Concorde"
    Faction.XYLAR -> "Xylar"
    Faction.REGISTRE -> "Registre"
}

/** Description d'ambiance d'une faction (Codex, accueil). */
fun Faction.blurb(): String = when (this) {
    Faction.CONCORDE -> "Ligue pragmatique, discipline orbitale, drones et exo-armures. Polyvalence, tir et soutien."
    Faction.XYLAR -> "Essaim adaptatif à la chitine et aux phéromones. Mêlée, mobilité, embuscade et contournement."
    Faction.REGISTRE -> "Collectif de synthétiques voué aux archives et aux champs d'énergie. Boucliers et guerre électronique."
}

/** Libellé d'un camp. */
fun Side.label(): String = when (this) {
    Side.PLAYER -> "Joueur"
    Side.ENEMY -> "Adversaire"
}

/** Libellé d'un terrain. */
fun TerrainType.label(): String = when (this) {
    TerrainType.PLAIN -> "Plaine"
    TerrainType.DEBRIS -> "Débris"
    TerrainType.CRYSTAL -> "Cristaux"
    TerrainType.BLOCK -> "Bloc"
    TerrainType.SPORES -> "Spores"
    TerrainType.PLASMA -> "Plasma"
    TerrainType.VOID -> "Vide"
}

/** Libellé d'un élément. */
fun FeatureType.label(): String = when (this) {
    FeatureType.EXPLOSIVE -> "Explosif"
    FeatureType.CONSOLE -> "Console"
    FeatureType.TURRET -> "Tourelle"
    FeatureType.GENERATOR -> "Générateur"
    FeatureType.BEACON -> "Balise"
    FeatureType.BRIDGE -> "Pont"
    FeatureType.BARRIER -> "Barrière"
}

/** Libellé d'un statut. */
fun StatusType.label(): String = when (this) {
    StatusType.MARKED -> "Marqué"
    StatusType.SUPPRESSED -> "Supprimé"
    StatusType.SLOWED -> "Ralenti"
    StatusType.STUNNED -> "Étourdi"
    StatusType.BURNING -> "Brûlure"
}

/** Libellé d'une réaction. */
fun ReactionType.label(): String = when (this) {
    ReactionType.OVERWATCH -> "Tir de garde"
    ReactionType.DODGE -> "Esquive"
    ReactionType.RIPOSTE -> "Riposte"
    ReactionType.JAMMING -> "Brouillage"
    ReactionType.AMBUSH -> "Embuscade"
    ReactionType.EMERGENCY_SHIELD -> "Bouclier d'urgence"
}

/** Libellé d'une difficulté d'IA. */
fun AiDifficulty.label(): String = when (this) {
    AiDifficulty.RECRUIT -> "Recrue"
    AiDifficulty.VETERAN -> "Vétéran"
    AiDifficulty.ELITE -> "Élite"
}

/** Description courte d'une difficulté d'IA. */
fun AiDifficulty.description(): String = when (this) {
    AiDifficulty.RECRUIT -> "IA approximative, réactions simplifiées."
    AiDifficulty.VETERAN -> "IA tactique (évaluation à 1 pli), réactions choisies par valeur."
    AiDifficulty.ELITE -> "IA avancée : anticipe vos réactions et joue en escouade."
}

/** Libellé d'un emplacement d'équipement. */
fun EquipSlot.label(): String = when (this) {
    EquipSlot.WEAPON -> "Arme"
    EquipSlot.ARMOR -> "Armure"
    EquipSlot.MODULE -> "Module"
}

/** Libellé d'un trait d'arme. */
fun WeaponTrait.label(): String = when (this) {
    WeaponTrait.PIERCING -> "Perforant"
    WeaponTrait.MELEE -> "Corps à corps"
    WeaponTrait.ARC -> "Tir en cloche"
    WeaponTrait.ANTI_STRUCTURE -> "Anti-structure"
}

/** Libellé d'un trait d'unité. */
fun UnitTrait.label(): String = when (this) {
    UnitTrait.CLIMBER -> "Grimpeur"
    UnitTrait.EWAR -> "Guerre élec."
    UnitTrait.AMBUSHER -> "Embuscade"
}

/** Libellé d'un type de dégâts. */
fun DamageKind.label(): String = when (this) {
    DamageKind.SHOT -> "Tir"
    DamageKind.MELEE -> "Mêlée"
    DamageKind.EXPLOSIVE -> "Explosif"
    DamageKind.ACID -> "Acide"
    DamageKind.ENERGY -> "Énergie"
}

/** Libellé d'une statistique. */
fun StatType.label(): String = when (this) {
    StatType.MAX_HP -> "PV max"
    StatType.ARMOR -> "Armure"
    StatType.MOVE -> "Mouvement"
    StatType.SIGHT -> "Vision"
    StatType.INITIATIVE -> "Initiative"
    StatType.REACTION_MAX -> "Réactions max"
    StatType.MAX_SHIELD -> "Bouclier max"
    StatType.SHIELD_REGEN -> "Régén. bouclier"
    StatType.MAX_PA -> "PA max"
}

/** Libellé d'un type d'aptitude. */
fun AbilityKind.label(): String = when (this) {
    AbilityKind.AREA_SUPPRESSION -> "Zone de suppression"
    AbilityKind.MARK -> "Marquage"
    AbilityKind.DEPLOY_TURRET -> "Déploiement de tourelle"
    AbilityKind.NANITE_REPAIR -> "Réparation"
    AbilityKind.ROCKET_SALVO -> "Salve de roquettes"
    AbilityKind.SHIELD_PROJECTION -> "Projection de bouclier"
    AbilityKind.CHARGE -> "Charge"
    AbilityKind.ACID_SPIT -> "Crachat acide"
    AbilityKind.SPAWN_SWARM -> "Invocation d'essaim"
    AbilityKind.SHOCKWAVE -> "Onde de choc"
    AbilityKind.JAM_PULSE -> "Impulsion de brouillage"
    AbilityKind.PHASE_JUMP -> "Saut de phase"
    AbilityKind.ENERGY_BARRIER -> "Barrière d'énergie"
    AbilityKind.SHIELD_SURGE -> "Surcharge de bouclier"
    AbilityKind.PIERCING_SHOT -> "Tir perforant"
}

/** Libellé d'un message de rejet des règles. */
fun RuleError.label(): String = when (this) {
    RuleError.GAME_OVER -> "La bataille est terminée."
    RuleError.UNKNOWN_UNIT -> "Unité inconnue."
    RuleError.NOT_YOUR_ACTIVATION -> "Ce n'est pas l'unité active."
    RuleError.ALREADY_ACTIVATED -> "Cette unité a déjà agi ce tour."
    RuleError.NOT_ENOUGH_PA -> "Points d'action insuffisants."
    RuleError.OUT_OF_RANGE -> "Cible hors de portée."
    RuleError.NO_LINE_OF_SIGHT -> "Ligne de vue obstruée."
    RuleError.INVALID_TARGET -> "Cible invalide."
    RuleError.UNREACHABLE -> "Destination inaccessible."
    RuleError.ON_COOLDOWN -> "Aptitude en recharge."
    RuleError.UNKNOWN_ABILITY -> "Aptitude inconnue."
    RuleError.REACTION_NOT_AVAILABLE -> "Réaction indisponible."
    RuleError.NO_PENDING_REACTION -> "Aucune réaction en attente."
    RuleError.INVALID_DESTINATION -> "Destination invalide."
    RuleError.NO_FEATURE -> "Aucun élément sur cette case."
    RuleError.INTERACTION_UNAVAILABLE -> "Interaction indisponible."
}

/** Libellé d'une issue de bataille. */
fun BattleOutcome.label(): String = when (this) {
    BattleOutcome.VICTORY -> "Victoire"
    BattleOutcome.DEFEAT -> "Défaite"
}

/** Signe explicite d'une variation numérique. */
fun signed(value: Int): String = if (value >= 0) "+$value" else value.toString()

/**
 * Décrit un effet de talent ou d'équipement en français.
 * [abilityName] résout le nom d'une aptitude octroyée (repli sur l'identifiant).
 */
fun UnitEffect.label(abilityName: (String) -> String? = { null }): String = when (this) {
    is UnitEffect.Stat -> "${stat.label()} ${signed(delta)}"
    is UnitEffect.WeaponPower -> "Puissance d'arme ${signed(delta)}"
    is UnitEffect.WeaponRange -> "Portée d'arme ${signed(delta)}"
    is UnitEffect.GrantAbility -> "Aptitude : ${abilityName(abilityId) ?: abilityId}"
    is UnitEffect.ReactionCost -> "Coût ${type.label()} ${signed(delta)}"
    is UnitEffect.ReactionPower -> "${type.label()} ${signed(delta)}"
    is UnitEffect.GrantTrait -> "Trait : ${trait.label()}"
}

/** Formate un coût en ressources. */
fun EquipCost.format(): String {
    val parts = buildList {
        if (credits > 0) add("$credits crédits")
        if (alloys > 0) add("$alloys alliages")
        if (cores > 0) add("$cores noyaux")
    }
    return if (parts.isEmpty()) "Gratuit" else parts.joinToString(" · ")
}

/** Coordonnées offset (1-indexées) d'un hexagone, lisibles par le joueur. */
fun hexLabel(hex: Hex): String {
    val offset = hex.toOffset()
    return "C${offset.col + 1}·L${offset.row + 1}"
}

/** Nom affiché d'une unité en bataille. */
fun UnitState.displayName(catalog: Catalog): String =
    customName?.takeIf { it.isNotBlank() }
        ?: catalog.archetypes[archetypeId]?.name?.fr
        ?: archetypeId

/** Nom affiché d'un vétéran du roster. */
fun RosterUnit.displayName(catalog: Catalog): String =
    name?.takeIf { it.isNotBlank() }
        ?: catalog.archetypes[archetypeId]?.name?.fr
        ?: archetypeId
