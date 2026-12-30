package io.github.superjojo79.initiative.engine.catalog

import io.github.superjojo79.initiative.engine.model.DamageKind
import io.github.superjojo79.initiative.engine.model.Faction
import io.github.superjojo79.initiative.engine.model.ReactionType
import io.github.superjojo79.initiative.engine.model.UnitTrait
import io.github.superjojo79.initiative.engine.model.WeaponTrait
import io.github.superjojo79.initiative.engine.text.Loc

/** Archétypes du Registre : sentinelle, archiveur, lame et monolithe (boss). */
internal object ArchetypesRegistre {

    // --- Sentinelle (registre_sentinelle) ----------------------------------------------------------

    private fun sentinelleTalents(): List<TalentDef> = listOf(
        Talents.of(
            ArchetypeIds.REGISTRE_SENTINELLE, "s1", 1,
            Loc("Bouclier renforcé", "Reinforced shield"),
            Loc("+3 bouclier max et +1 régénération.", "+3 max shield and +1 regeneration."),
            listOf(UnitEffect.Stat(StatType.MAX_SHIELD, 3), UnitEffect.Stat(StatType.SHIELD_REGEN, 1)),
        ),
        Talents.of(
            ArchetypeIds.REGISTRE_SENTINELLE, "s2", 1,
            Loc("Rail surchargé", "Overcharged rail"),
            Loc("+1 dégât avec le rail léger.", "+1 damage with the light rail."),
            listOf(UnitEffect.WeaponPower(1)),
        ),
        Talents.of(
            ArchetypeIds.REGISTRE_SENTINELLE, "t1", 2,
            Loc("Bouclier d'urgence optimisé", "Optimized emergency shield"),
            Loc("Bouclier d'urgence : +1 bouclier et coût réduit (−1).", "Emergency shield: +1 shield and cheaper (−1)."),
            listOf(
                UnitEffect.ReactionPower(ReactionType.EMERGENCY_SHIELD, 1),
                UnitEffect.ReactionCost(ReactionType.EMERGENCY_SHIELD, -1),
            ),
        ),
        Talents.of(
            ArchetypeIds.REGISTRE_SENTINELLE, "t2", 2,
            Loc("Ligne de tir", "Firing line"),
            Loc("+1 portée et +1 initiative.", "+1 range and +1 initiative."),
            listOf(UnitEffect.WeaponRange(1), UnitEffect.Stat(StatType.INITIATIVE, 1)),
        ),
        Talents.of(
            ArchetypeIds.REGISTRE_SENTINELLE, "v1", 3,
            Loc("Égide", "Aegis"),
            Loc("+4 bouclier max et +1 armure.", "+4 max shield and +1 armor."),
            listOf(UnitEffect.Stat(StatType.MAX_SHIELD, 4), UnitEffect.Stat(StatType.ARMOR, 1)),
        ),
        Talents.of(
            ArchetypeIds.REGISTRE_SENTINELLE, "v2", 3,
            Loc("Sentinelle vétéran", "Veteran sentinel"),
            Loc("+4 PV et +1 dégât.", "+4 HP and +1 damage."),
            listOf(UnitEffect.Stat(StatType.MAX_HP, 4), UnitEffect.WeaponPower(1)),
        ),
    )

    val sentinelle: ArchetypeDef = ArchetypeDef(
        id = ArchetypeIds.REGISTRE_SENTINELLE,
        faction = Faction.REGISTRE,
        name = Loc("Sentinelle", "Sentinel"),
        role = Loc("Ligne à bouclier", "Shield line"),
        description = Loc(
            "Unité de ligne du Registre : rail léger précis, bouclier à régénération et surcharge défensive.",
            "Registre battle line: accurate light rail, regenerating shield and a defensive surge.",
        ),
        maxHp = 10,
        armor = 1,
        move = 3,
        sight = 4,
        initiative = 5,
        reactionMax = 2,
        weapon = WeaponDef(
            id = "light_rail",
            name = Loc("Rail léger", "Light rail"),
            kind = DamageKind.ENERGY,
            power = 4,
            minRange = 1,
            maxRange = 5,
        ),
        shield = 6,
        shieldRegen = 2,
        abilityIds = listOf(AbilityIds.SHIELD_SURGE),
        talents = sentinelleTalents(),
        equipPaths = EquipmentCatalog.pathsFor(Faction.REGISTRE),
        recruitCost = EquipCost(credits = 110, alloys = 15, cores = 5),
        standard = true,
    )

    // --- Archiveur (registre_archiveur) ------------------------------------------------------------

    private fun archiveurTalents(): List<TalentDef> = listOf(
        Talents.of(
            ArchetypeIds.REGISTRE_ARCHIVEUR, "s1", 1,
            Loc("Champ étendu", "Extended field"),
            Loc("+3 bouclier max.", "+3 max shield."),
            listOf(UnitEffect.Stat(StatType.MAX_SHIELD, 3)),
        ),
        Talents.of(
            ArchetypeIds.REGISTRE_ARCHIVEUR, "s2", 1,
            Loc("Faisceau focalisé", "Focused beam"),
            Loc("+1 dégât avec le faisceau.", "+1 damage with the beam."),
            listOf(UnitEffect.WeaponPower(1)),
        ),
        Talents.of(
            ArchetypeIds.REGISTRE_ARCHIVEUR, "t1", 2,
            Loc("Brouillage d'élite", "Elite jamming"),
            Loc("Brouillage : +1 réduction et coût réduit (−1).", "Jamming: +1 reduction and cheaper (−1)."),
            listOf(
                UnitEffect.ReactionPower(ReactionType.JAMMING, 1),
                UnitEffect.ReactionCost(ReactionType.JAMMING, -1),
            ),
        ),
        Talents.grantAbility(
            ArchetypeIds.REGISTRE_ARCHIVEUR, "t2", 2,
            Loc("Marquage tactique", "Tactical marking"),
            AbilityIds.MARK_TARGET,
        ),
        Talents.of(
            ArchetypeIds.REGISTRE_ARCHIVEUR, "v1", 3,
            Loc("Archive vivante", "Living archive"),
            Loc("+3 PV et +1 régénération de bouclier.", "+3 HP and +1 shield regeneration."),
            listOf(UnitEffect.Stat(StatType.MAX_HP, 3), UnitEffect.Stat(StatType.SHIELD_REGEN, 1)),
        ),
        Talents.of(
            ArchetypeIds.REGISTRE_ARCHIVEUR, "v2", 3,
            Loc("Perturbation", "Disruption"),
            Loc("+1 dégât et +1 portée.", "+1 damage and +1 range."),
            listOf(UnitEffect.WeaponPower(1), UnitEffect.WeaponRange(1)),
        ),
    )

    val archiveur: ArchetypeDef = ArchetypeDef(
        id = ArchetypeIds.REGISTRE_ARCHIVEUR,
        faction = Faction.REGISTRE,
        name = Loc("Archiveur", "Archivist"),
        role = Loc("Guerre électronique", "Electronic warfare"),
        description = Loc(
            "Spécialiste de la guerre électronique : brouille les attaques contre ses alliés et supprime les cibles en zone.",
            "Electronic warfare specialist: jams attacks against its allies and suppresses targets in an area.",
        ),
        maxHp = 7,
        armor = 0,
        move = 3,
        sight = 5,
        initiative = 5,
        reactionMax = 1,
        weapon = WeaponDef(
            id = "beam",
            name = Loc("Faisceau", "Beam"),
            kind = DamageKind.ENERGY,
            power = 3,
            minRange = 1,
            maxRange = 4,
        ),
        shield = 4,
        shieldRegen = 2,
        abilityIds = listOf(AbilityIds.JAM_PULSE),
        talents = archiveurTalents(),
        equipPaths = EquipmentCatalog.pathsFor(Faction.REGISTRE),
        traits = setOf(UnitTrait.EWAR),
        recruitCost = EquipCost(credits = 130, alloys = 15, cores = 10),
        standard = true,
    )

    // --- Lame (registre_lame) ----------------------------------------------------------------------

    private fun lameTalents(): List<TalentDef> = listOf(
        Talents.of(
            ArchetypeIds.REGISTRE_LAME, "s1", 1,
            Loc("Lame affûtée", "Honed blade"),
            Loc("+1 dégât avec la lame de phase.", "+1 damage with the phase blade."),
            listOf(UnitEffect.WeaponPower(1)),
        ),
        Talents.of(
            ArchetypeIds.REGISTRE_LAME, "s2", 1,
            Loc("Plaques de phase", "Phase plating"),
            Loc("+3 PV et +1 armure.", "+3 HP and +1 armor."),
            listOf(UnitEffect.Stat(StatType.MAX_HP, 3), UnitEffect.Stat(StatType.ARMOR, 1)),
        ),
        Talents.of(
            ArchetypeIds.REGISTRE_LAME, "t1", 2,
            Loc("Célérité", "Swiftness"),
            Loc("+1 mouvement et +1 initiative.", "+1 movement and +1 initiative."),
            listOf(UnitEffect.Stat(StatType.MOVE, 1), UnitEffect.Stat(StatType.INITIATIVE, 1)),
        ),
        Talents.of(
            ArchetypeIds.REGISTRE_LAME, "t2", 2,
            Loc("Riposte calculée", "Calculated riposte"),
            Loc("Riposte : +1 puissance et coût réduit (−1).", "Riposte: +1 power and cheaper (−1)."),
            listOf(
                UnitEffect.ReactionPower(ReactionType.RIPOSTE, 1),
                UnitEffect.ReactionCost(ReactionType.RIPOSTE, -1),
            ),
        ),
        Talents.of(
            ArchetypeIds.REGISTRE_LAME, "v1", 3,
            Loc("Lame de rupture", "Breach blade"),
            Loc("+2 dégâts avec la lame de phase.", "+2 damage with the phase blade."),
            listOf(UnitEffect.WeaponPower(2)),
        ),
        Talents.of(
            ArchetypeIds.REGISTRE_LAME, "v2", 3,
            Loc("Frappe fantôme", "Ghost strike"),
            Loc("+1 mouvement et +3 PV.", "+1 movement and +3 HP."),
            listOf(UnitEffect.Stat(StatType.MOVE, 1), UnitEffect.Stat(StatType.MAX_HP, 3)),
        ),
    )

    val lame: ArchetypeDef = ArchetypeDef(
        id = ArchetypeIds.REGISTRE_LAME,
        faction = Faction.REGISTRE,
        name = Loc("Lame", "Blade"),
        role = Loc("Assaut", "Assault"),
        description = Loc(
            "Assassin du Collectif : se téléporte par saut de phase pour frapper au corps à corps et riposter.",
            "Collective assassin: teleports with a phase jump to strike in melee and riposte.",
        ),
        maxHp = 8,
        armor = 0,
        move = 4,
        sight = 4,
        initiative = 8,
        reactionMax = 1,
        weapon = WeaponDef(
            id = "phase_blade",
            name = Loc("Lame de phase", "Phase blade"),
            kind = DamageKind.MELEE,
            power = 4,
            minRange = 1,
            maxRange = 1,
            traits = setOf(WeaponTrait.MELEE),
        ),
        abilityIds = listOf(AbilityIds.PHASE_JUMP),
        talents = lameTalents(),
        equipPaths = EquipmentCatalog.pathsFor(Faction.REGISTRE),
        recruitCost = EquipCost(credits = 120, alloys = 20, cores = 5),
        standard = true,
    )

    // --- Monolithe (registre_monolithe, boss) ------------------------------------------------------

    private fun monolitheTalents(): List<TalentDef> = listOf(
        Talents.of(
            ArchetypeIds.REGISTRE_MONOLITHE, "s1", 1,
            Loc("Bouclier colosse", "Colossal shield"),
            Loc("+4 bouclier max.", "+4 max shield."),
            listOf(UnitEffect.Stat(StatType.MAX_SHIELD, 4)),
        ),
        Talents.of(
            ArchetypeIds.REGISTRE_MONOLITHE, "s2", 1,
            Loc("Canon lourd surchargé", "Overcharged heavy cannon"),
            Loc("+1 dégât avec le canon lourd.", "+1 damage with the heavy cannon."),
            listOf(UnitEffect.WeaponPower(1)),
        ),
        Talents.of(
            ArchetypeIds.REGISTRE_MONOLITHE, "t1", 2,
            Loc("Champ de bataille", "Battlefield control"),
            Loc("+1 dégât et +1 portée.", "+1 damage and +1 range."),
            listOf(UnitEffect.WeaponPower(1), UnitEffect.WeaponRange(1)),
        ),
        Talents.of(
            ArchetypeIds.REGISTRE_MONOLITHE, "t2", 2,
            Loc("Aura de brouillage", "Jamming aura"),
            Loc("Brouillage +1 réduction et +4 PV.", "+1 jamming reduction and +4 HP."),
            listOf(UnitEffect.ReactionPower(ReactionType.JAMMING, 1), UnitEffect.Stat(StatType.MAX_HP, 4)),
        ),
        Talents.of(
            ArchetypeIds.REGISTRE_MONOLITHE, "v1", 3,
            Loc("Monolithe éternel", "Eternal monolith"),
            Loc("+1 armure et +4 bouclier max.", "+1 armor and +4 max shield."),
            listOf(UnitEffect.Stat(StatType.ARMOR, 1), UnitEffect.Stat(StatType.MAX_SHIELD, 4)),
        ),
        Talents.of(
            ArchetypeIds.REGISTRE_MONOLITHE, "v2", 3,
            Loc("Puissance de feu", "Firepower"),
            Loc("+2 dégâts avec le canon lourd.", "+2 damage with the heavy cannon."),
            listOf(UnitEffect.WeaponPower(2)),
        ),
    )

    val monolithe: ArchetypeDef = ArchetypeDef(
        id = ArchetypeIds.REGISTRE_MONOLITHE,
        faction = Faction.REGISTRE,
        name = Loc("Monolithe", "Monolith"),
        role = Loc("Boss", "Boss"),
        description = Loc(
            "Colosse du Registre : blindage et bouclier massifs, canon lourd, barrières d'énergie et brouillage défensif.",
            "Registre colossus: massive armor and shield, heavy cannon, energy barriers and defensive jamming.",
        ),
        maxHp = 20,
        armor = 2,
        move = 2,
        sight = 5,
        initiative = 4,
        reactionMax = 2,
        weapon = WeaponDef(
            id = "heavy_cannon",
            name = Loc("Canon lourd", "Heavy cannon"),
            kind = DamageKind.ENERGY,
            power = 5,
            minRange = 1,
            maxRange = 4,
        ),
        shield = 8,
        shieldRegen = 2,
        abilityIds = listOf(AbilityIds.ENERGY_BARRIER, AbilityIds.JAM_PULSE),
        talents = monolitheTalents(),
        equipPaths = EquipmentCatalog.pathsFor(Faction.REGISTRE),
        traits = setOf(UnitTrait.EWAR),
        recruitCost = null,
        standard = false,
        boss = true,
    )

    /** Les quatre archétypes du Registre (dont le boss). */
    val all: List<ArchetypeDef> = listOf(sentinelle, archiveur, lame, monolithe)
}
