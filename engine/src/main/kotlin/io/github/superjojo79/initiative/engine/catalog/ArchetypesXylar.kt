package io.github.superjojo79.initiative.engine.catalog

import io.github.superjojo79.initiative.engine.model.DamageKind
import io.github.superjojo79.initiative.engine.model.Faction
import io.github.superjojo79.initiative.engine.model.ReactionType
import io.github.superjojo79.initiative.engine.model.UnitTrait
import io.github.superjojo79.initiative.engine.model.WeaponTrait
import io.github.superjojo79.initiative.engine.text.Loc

/** Archétypes de la Ruche Xylar : chitine, traqueur, spondeur, reine (boss) et essaim invoqué. */
internal object ArchetypesXylar {

    // --- Chitine (xylar_grunt) ---------------------------------------------------------------------

    private fun gruntTalents(): List<TalentDef> = listOf(
        Talents.of(
            ArchetypeIds.XYLAR_GRUNT, "s1", 1,
            Loc("Chitine épaisse", "Thick chitin"),
            Loc("+2 PV.", "+2 HP."),
            listOf(UnitEffect.Stat(StatType.MAX_HP, 2)),
        ),
        Talents.of(
            ArchetypeIds.XYLAR_GRUNT, "s2", 1,
            Loc("Serres acérées", "Razor talons"),
            Loc("+1 dégât avec les serres.", "+1 damage with the talons."),
            listOf(UnitEffect.WeaponPower(1)),
        ),
        Talents.of(
            ArchetypeIds.XYLAR_GRUNT, "t1", 2,
            Loc("Embuscade mortelle", "Deadly ambush"),
            Loc("Embuscade : +2 puissance.", "Ambush: +2 power."),
            listOf(UnitEffect.ReactionPower(ReactionType.AMBUSH, 2)),
        ),
        Talents.of(
            ArchetypeIds.XYLAR_GRUNT, "t2", 2,
            Loc("Fureur d'essaim", "Swarm fury"),
            Loc("+1 dégât et +1 mouvement.", "+1 damage and +1 movement."),
            listOf(UnitEffect.WeaponPower(1), UnitEffect.Stat(StatType.MOVE, 1)),
        ),
        Talents.of(
            ArchetypeIds.XYLAR_GRUNT, "v1", 3,
            Loc("Carapace durcie", "Hardened carapace"),
            Loc("+4 PV et +1 armure.", "+4 HP and +1 armor."),
            listOf(UnitEffect.Stat(StatType.MAX_HP, 4), UnitEffect.Stat(StatType.ARMOR, 1)),
        ),
        Talents.of(
            ArchetypeIds.XYLAR_GRUNT, "v2", 3,
            Loc("Prédateur", "Predator"),
            Loc("+1 mouvement, +1 initiative et +1 dégât.", "+1 movement, +1 initiative and +1 damage."),
            listOf(
                UnitEffect.Stat(StatType.MOVE, 1),
                UnitEffect.Stat(StatType.INITIATIVE, 1),
                UnitEffect.WeaponPower(1),
            ),
        ),
    )

    val grunt: ArchetypeDef = ArchetypeDef(
        id = ArchetypeIds.XYLAR_GRUNT,
        faction = Faction.XYLAR,
        name = Loc("Chitine", "Chitin"),
        role = Loc("Essaim de mêlée", "Melee swarm"),
        description = Loc(
            "Combattant de base de la Ruche : serres tranchantes et embuscade quand un intrus s'approche à deux cases.",
            "Hive rank-and-file: slashing talons and an ambush when an intruder comes within two tiles.",
        ),
        maxHp = 6,
        armor = 0,
        move = 3,
        sight = 3,
        initiative = 5,
        reactionMax = 1,
        weapon = WeaponDef(
            id = "talons",
            name = Loc("Serres", "Talons"),
            kind = DamageKind.MELEE,
            power = 4,
            minRange = 1,
            maxRange = 1,
            traits = setOf(WeaponTrait.MELEE),
        ),
        talents = gruntTalents(),
        equipPaths = EquipmentCatalog.pathsFor(Faction.XYLAR),
        traits = setOf(UnitTrait.AMBUSHER),
        recruitCost = EquipCost(credits = 60, alloys = 5),
        standard = true,
    )

    // --- Traqueur (xylar_traqueur) -----------------------------------------------------------------

    private fun traqueurTalents(): List<TalentDef> = listOf(
        Talents.of(
            ArchetypeIds.XYLAR_TRAQUEUR, "s1", 1,
            Loc("Lames aiguisées", "Sharpened blades"),
            Loc("+1 dégât avec les lames.", "+1 damage with the blades."),
            listOf(UnitEffect.WeaponPower(1)),
        ),
        Talents.of(
            ArchetypeIds.XYLAR_TRAQUEUR, "s2", 1,
            Loc("Agilité chitineuse", "Chitinous agility"),
            Loc("+1 mouvement et +1 initiative.", "+1 movement and +1 initiative."),
            listOf(UnitEffect.Stat(StatType.MOVE, 1), UnitEffect.Stat(StatType.INITIATIVE, 1)),
        ),
        Talents.of(
            ArchetypeIds.XYLAR_TRAQUEUR, "t1", 2,
            Loc("Embuscade sournoise", "Sly ambush"),
            Loc("Embuscade moins chère (−1).", "Cheaper ambush (−1)."),
            listOf(UnitEffect.ReactionCost(ReactionType.AMBUSH, -1)),
        ),
        Talents.of(
            ArchetypeIds.XYLAR_TRAQUEUR, "t2", 2,
            Loc("Charge brutale", "Brutal charge"),
            Loc("+1 dégât et embuscade +1 puissance.", "+1 damage and +1 ambush power."),
            listOf(UnitEffect.WeaponPower(1), UnitEffect.ReactionPower(ReactionType.AMBUSH, 1)),
        ),
        Talents.of(
            ArchetypeIds.XYLAR_TRAQUEUR, "v1", 3,
            Loc("Mante prédatrice", "Predator mantis"),
            Loc("+1 dégât et +3 PV.", "+1 damage and +3 HP."),
            listOf(UnitEffect.WeaponPower(1), UnitEffect.Stat(StatType.MAX_HP, 3)),
        ),
        Talents.of(
            ArchetypeIds.XYLAR_TRAQUEUR, "v2", 3,
            Loc("Vitesse d'essaim", "Swarm speed"),
            Loc("+1 mouvement et +1 réactivité.", "+1 movement and +1 reaction."),
            listOf(UnitEffect.Stat(StatType.MOVE, 1), UnitEffect.Stat(StatType.REACTION_MAX, 1)),
        ),
    )

    val traqueur: ArchetypeDef = ArchetypeDef(
        id = ArchetypeIds.XYLAR_TRAQUEUR,
        faction = Faction.XYLAR,
        name = Loc("Traqueur", "Stalker"),
        role = Loc("Éclaireur de mêlée", "Melee scout"),
        description = Loc(
            "Éclaireur grimpeur qui ignore les reliefs et fond sur sa proie avec sa charge avant de disparaître dans l'ombre.",
            "Climbing scout that ignores terrain and pounces on its prey with a charge before vanishing into cover.",
        ),
        maxHp = 7,
        armor = 0,
        move = 4,
        sight = 4,
        initiative = 8,
        reactionMax = 2,
        weapon = WeaponDef(
            id = "stalker_blades",
            name = Loc("Lames", "Blades"),
            kind = DamageKind.MELEE,
            power = 3,
            minRange = 1,
            maxRange = 1,
            traits = setOf(WeaponTrait.MELEE),
        ),
        abilityIds = listOf(AbilityIds.CHARGE),
        talents = traqueurTalents(),
        equipPaths = EquipmentCatalog.pathsFor(Faction.XYLAR),
        traits = setOf(UnitTrait.CLIMBER, UnitTrait.AMBUSHER),
        recruitCost = EquipCost(credits = 80, alloys = 10),
        standard = true,
    )

    // --- Spondeur (xylar_spondeur) -----------------------------------------------------------------

    private fun spondeurTalents(): List<TalentDef> = listOf(
        Talents.of(
            ArchetypeIds.XYLAR_SPONDEUR, "s1", 1,
            Loc("Glande acide", "Acid gland"),
            Loc("+1 dégât avec le crachat.", "+1 damage with the spit."),
            listOf(UnitEffect.WeaponPower(1)),
        ),
        Talents.of(
            ArchetypeIds.XYLAR_SPONDEUR, "s2", 1,
            Loc("Portée d'arc", "Arc range"),
            Loc("+1 portée au crachat.", "+1 range with the spit."),
            listOf(UnitEffect.WeaponRange(1)),
        ),
        Talents.of(
            ArchetypeIds.XYLAR_SPONDEUR, "t1", 2,
            Loc("Embuscade toxique", "Toxic ambush"),
            Loc("Embuscade moins chère (−1) et +1 puissance.", "Cheaper ambush (−1) and +1 power."),
            listOf(
                UnitEffect.ReactionCost(ReactionType.AMBUSH, -1),
                UnitEffect.ReactionPower(ReactionType.AMBUSH, 1),
            ),
        ),
        Talents.of(
            ArchetypeIds.XYLAR_SPONDEUR, "t2", 2,
            Loc("Robustesse", "Hardiness"),
            Loc("+3 PV et +1 initiative.", "+3 HP and +1 initiative."),
            listOf(UnitEffect.Stat(StatType.MAX_HP, 3), UnitEffect.Stat(StatType.INITIATIVE, 1)),
        ),
        Talents.of(
            ArchetypeIds.XYLAR_SPONDEUR, "v1", 3,
            Loc("Cracheur d'élite", "Elite spitter"),
            Loc("+1 dégât et +1 portée.", "+1 damage and +1 range."),
            listOf(UnitEffect.WeaponPower(1), UnitEffect.WeaponRange(1)),
        ),
        Talents.of(
            ArchetypeIds.XYLAR_SPONDEUR, "v2", 3,
            Loc("Sens de la ruche", "Hive senses"),
            Loc("+1 vision et +2 PV.", "+1 sight and +2 HP."),
            listOf(UnitEffect.Stat(StatType.SIGHT, 1), UnitEffect.Stat(StatType.MAX_HP, 2)),
        ),
    )

    val spondeur: ArchetypeDef = ArchetypeDef(
        id = ArchetypeIds.XYLAR_SPONDEUR,
        faction = Faction.XYLAR,
        name = Loc("Spondeur", "Spitter"),
        role = Loc("Tir en cloche", "Arcing fire"),
        description = Loc(
            "Tireur embusqué de la Ruche : son crachat acide passe par-dessus les couverts et embrase sa cible.",
            "Hive skirmisher: its acid spit arcs over cover and sets its target ablaze.",
        ),
        maxHp = 7,
        armor = 0,
        move = 3,
        sight = 4,
        initiative = 5,
        reactionMax = 1,
        weapon = WeaponDef(
            id = "acid_spit",
            name = Loc("Crachat", "Spit"),
            kind = DamageKind.ACID,
            power = 3,
            minRange = 2,
            maxRange = 4,
            traits = setOf(WeaponTrait.ARC),
        ),
        abilityIds = listOf(AbilityIds.ACID_SPIT),
        talents = spondeurTalents(),
        equipPaths = EquipmentCatalog.pathsFor(Faction.XYLAR),
        traits = setOf(UnitTrait.AMBUSHER),
        recruitCost = EquipCost(credits = 95, alloys = 10),
        standard = true,
    )

    // --- Reine (xylar_reine, boss) -----------------------------------------------------------------

    private fun reineTalents(): List<TalentDef> = listOf(
        Talents.of(
            ArchetypeIds.XYLAR_REINE, "s1", 1,
            Loc("Chitine royale", "Royal chitin"),
            Loc("+1 armure et +4 PV.", "+1 armor and +4 HP."),
            listOf(UnitEffect.Stat(StatType.ARMOR, 1), UnitEffect.Stat(StatType.MAX_HP, 4)),
        ),
        Talents.of(
            ArchetypeIds.XYLAR_REINE, "s2", 1,
            Loc("Griffes de reine", "Queen's claws"),
            Loc("+1 dégât avec les griffes.", "+1 damage with the claws."),
            listOf(UnitEffect.WeaponPower(1)),
        ),
        Talents.of(
            ArchetypeIds.XYLAR_REINE, "t1", 2,
            Loc("Couvée renforcée", "Reinforced brood"),
            Loc("+4 PV et +1 dégât.", "+4 HP and +1 damage."),
            listOf(UnitEffect.Stat(StatType.MAX_HP, 4), UnitEffect.WeaponPower(1)),
        ),
        Talents.of(
            ArchetypeIds.XYLAR_REINE, "t2", 2,
            Loc("Fureur royale", "Royal fury"),
            Loc("+1 initiative et +1 mouvement.", "+1 initiative and +1 movement."),
            listOf(UnitEffect.Stat(StatType.INITIATIVE, 1), UnitEffect.Stat(StatType.MOVE, 1)),
        ),
        Talents.of(
            ArchetypeIds.XYLAR_REINE, "v1", 3,
            Loc("Reine immortelle", "Undying queen"),
            Loc("+1 armure et +5 PV.", "+1 armor and +5 HP."),
            listOf(UnitEffect.Stat(StatType.ARMOR, 1), UnitEffect.Stat(StatType.MAX_HP, 5)),
        ),
        Talents.of(
            ArchetypeIds.XYLAR_REINE, "v2", 3,
            Loc("Griffes mortelles", "Deadly claws"),
            Loc("+2 dégâts avec les griffes.", "+2 damage with the claws."),
            listOf(UnitEffect.WeaponPower(2)),
        ),
    )

    val reine: ArchetypeDef = ArchetypeDef(
        id = ArchetypeIds.XYLAR_REINE,
        faction = Faction.XYLAR,
        name = Loc("Reine", "Queen"),
        role = Loc("Boss", "Boss"),
        description = Loc(
            "Matriarche de la Ruche : griffes dévastatrices, onde de choc et pontes d'essaims qui submergent l'escouade.",
            "Hive matriarch: devastating claws, a shockwave and swarm spawns that overwhelm the squad.",
        ),
        maxHp = 22,
        armor = 1,
        move = 3,
        sight = 5,
        initiative = 6,
        reactionMax = 2,
        weapon = WeaponDef(
            id = "queen_claws",
            name = Loc("Griffes", "Claws"),
            kind = DamageKind.MELEE,
            power = 5,
            minRange = 1,
            maxRange = 1,
            traits = setOf(WeaponTrait.MELEE),
        ),
        abilityIds = listOf(AbilityIds.SPAWN_SWARM, AbilityIds.SHOCKWAVE),
        talents = reineTalents(),
        equipPaths = EquipmentCatalog.pathsFor(Faction.XYLAR),
        traits = setOf(UnitTrait.AMBUSHER),
        recruitCost = null,
        standard = false,
        boss = true,
    )

    // --- Essaim (xylar_essaim, invoqué) ------------------------------------------------------------

    val essaim: ArchetypeDef = ArchetypeDef(
        id = ArchetypeIds.XYLAR_ESSAIM,
        faction = Faction.XYLAR,
        name = Loc("Essaim", "Swarm"),
        role = Loc("Invoqué", "Summoned"),
        description = Loc(
            "Rejeton pondu par la Reine : fragile, rapide, mais mordeur. Il n'agit jamais la manche de sa ponte.",
            "Hatchling spawned by the Queen: frail, fast and biting. It never acts on the round it is spawned.",
        ),
        maxHp = 4,
        armor = 0,
        move = 4,
        sight = 3,
        initiative = 4,
        reactionMax = 1,
        weapon = WeaponDef(
            id = "swarm_mandibles",
            name = Loc("Morsures", "Bites"),
            kind = DamageKind.MELEE,
            power = 2,
            minRange = 1,
            maxRange = 1,
            traits = setOf(WeaponTrait.MELEE),
        ),
        talents = emptyList(),
        equipPaths = emptyList(),
        traits = setOf(UnitTrait.AMBUSHER),
        recruitCost = null,
        standard = false,
    )

    /** Les cinq archétypes Xylar (dont le boss et l'essaim invoqué). */
    val all: List<ArchetypeDef> = listOf(grunt, traqueur, spondeur, reine, essaim)
}
