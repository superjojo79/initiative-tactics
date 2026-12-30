package io.github.superjojo79.initiative.engine.catalog

import io.github.superjojo79.initiative.engine.model.DamageKind
import io.github.superjojo79.initiative.engine.model.Faction
import io.github.superjojo79.initiative.engine.model.ReactionType
import io.github.superjojo79.initiative.engine.model.UnitTrait
import io.github.superjojo79.initiative.engine.model.WeaponTrait
import io.github.superjojo79.initiative.engine.text.Loc

/**
 * Fabrique de talents : deux choix par palier (paliers 1 à 3), identifiants `<archetypeId>.t<désignation>`.
 * Les descriptions des talents octroyant une aptitude reprennent automatiquement le texte de l'aptitude.
 */
internal object Talents {

    /** Construit un talent à partir de son identifiant court (ex. "s1" pour `<archetypeId>.s1`). */
    fun of(archetypeId: String, suffix: String, tier: Int, name: Loc, description: Loc, effects: List<UnitEffect>): TalentDef =
        TalentDef(
            id = "$archetypeId.$suffix",
            tier = tier,
            name = name,
            description = description,
            effects = effects,
        )

    /** Talent octroyant l'aptitude [abilityId] : le texte reprend la description de l'aptitude. */
    fun grantAbility(archetypeId: String, suffix: String, tier: Int, name: Loc, abilityId: String): TalentDef {
        val ability = AbilityCatalog.byId.getValue(abilityId)
        return of(
            archetypeId = archetypeId,
            suffix = suffix,
            tier = tier,
            name = name,
            description = Loc(
                fr = "Apprend l'aptitude ${ability.name.fr} : ${ability.description.fr}",
                en = "Learns the ${ability.name.en} ability: ${ability.description.en}",
            ),
            effects = listOf(UnitEffect.GrantAbility(abilityId)),
        )
    }
}

/** Archétypes de la Concorde Terrienne : légionnaire, sapeur, éclaireur, briseur (tous recrutables). */
internal object ArchetypesConcorde {

    // --- Légionnaire -------------------------------------------------------------------------------

    private fun legionnaireTalents(): List<TalentDef> = listOf(
        Talents.of(
            ArchetypeIds.LEGIONNAIRE, "s1", 1,
            Loc("Chargeur suralimenté", "Overcharged magazine"),
            Loc("+1 dégât avec le fusil à impulsion.", "+1 damage with the pulse rifle."),
            listOf(UnitEffect.WeaponPower(1)),
        ),
        Talents.of(
            ArchetypeIds.LEGIONNAIRE, "s2", 1,
            Loc("Bouclier cinétique", "Kinetic shield"),
            Loc("Gagne un bouclier de 3 (régénération 1 par manche).", "Gains a 3-point shield (regenerates 1 per round)."),
            listOf(
                UnitEffect.Stat(StatType.MAX_SHIELD, 3),
                UnitEffect.Stat(StatType.SHIELD_REGEN, 1),
            ),
        ),
        Talents.of(
            ArchetypeIds.LEGIONNAIRE, "t1", 2,
            Loc("Tir de barrage", "Barrage fire"),
            Loc("Tir de garde renforcé : coût divisé par deux, puissance +1.", "Stronger overwatch: half cost, +1 power."),
            listOf(
                UnitEffect.ReactionCost(ReactionType.OVERWATCH, -1),
                UnitEffect.ReactionPower(ReactionType.OVERWATCH, 1),
            ),
        ),
        Talents.grantAbility(
            ArchetypeIds.LEGIONNAIRE, "t2", 2,
            Loc("Marquage tactique", "Tactical marking"),
            AbilityIds.MARK_TARGET,
        ),
        Talents.of(
            ArchetypeIds.LEGIONNAIRE, "v1", 3,
            Loc("Vétéran du front", "Front veteran"),
            Loc("+4 PV et +1 d'armure.", "+4 HP and +1 armor."),
            listOf(UnitEffect.Stat(StatType.MAX_HP, 4), UnitEffect.Stat(StatType.ARMOR, 1)),
        ),
        Talents.of(
            ArchetypeIds.LEGIONNAIRE, "v2", 3,
            Loc("Salve lourde", "Heavy salvo"),
            Loc("+1 dégât à l'arme et +1 portée.", "+1 weapon damage and +1 range."),
            listOf(UnitEffect.WeaponPower(1), UnitEffect.WeaponRange(1)),
        ),
    )

    val legionnaire: ArchetypeDef = ArchetypeDef(
        id = ArchetypeIds.LEGIONNAIRE,
        faction = Faction.CONCORDE,
        name = Loc("Légionnaire", "Legionnaire"),
        role = Loc("Ligne", "Line"),
        description = Loc(
            "Fantassin polyvalent de la Concorde : fusil à impulsion fiable et salve de suppression pour verrouiller les couloirs.",
            "Versatile Concordia infantryman: reliable pulse rifle and suppression salvo to lock down corridors.",
        ),
        maxHp = 10,
        armor = 1,
        move = 3,
        sight = 4,
        initiative = 5,
        reactionMax = 1,
        weapon = WeaponDef(
            id = "pulse_rifle",
            name = Loc("Fusil à impulsion", "Pulse rifle"),
            kind = DamageKind.SHOT,
            power = 4,
            minRange = 1,
            maxRange = 5,
        ),
        abilityIds = listOf(AbilityIds.SUPPRESSION_SALVO),
        talents = legionnaireTalents(),
        equipPaths = EquipmentCatalog.pathsFor(Faction.CONCORDE),
        recruitCost = EquipCost(credits = 90, alloys = 10),
        standard = true,
    )

    // --- Sapeur ------------------------------------------------------------------------------------

    private fun sapeurTalents(): List<TalentDef> = listOf(
        Talents.of(
            ArchetypeIds.SAPEUR, "s1", 1,
            Loc("Fusil d'assaut", "Assault rifle"),
            Loc("+1 dégât à la carabine et +2 PV.", "+1 damage with the carbine and +2 HP."),
            listOf(UnitEffect.WeaponPower(1), UnitEffect.Stat(StatType.MAX_HP, 2)),
        ),
        Talents.of(
            ArchetypeIds.SAPEUR, "s2", 1,
            Loc("Brouilleur de proximité", "Close jammer"),
            Loc("Brouillage moins cher (−1) et plus efficace (+1).", "Cheaper jamming (−1) and more effective (+1)."),
            listOf(
                UnitEffect.ReactionCost(ReactionType.JAMMING, -1),
                UnitEffect.ReactionPower(ReactionType.JAMMING, 1),
            ),
        ),
        Talents.grantAbility(
            ArchetypeIds.SAPEUR, "t1", 2,
            Loc("Projection de bouclier", "Shield projection"),
            AbilityIds.SHIELD_PROJECTION,
        ),
        Talents.of(
            ArchetypeIds.SAPEUR, "t2", 2,
            Loc("Batterie auxiliaire", "Auxiliary battery"),
            Loc("+3 PV et +1 initiative.", "+3 HP and +1 initiative."),
            listOf(UnitEffect.Stat(StatType.MAX_HP, 3), UnitEffect.Stat(StatType.INITIATIVE, 1)),
        ),
        Talents.of(
            ArchetypeIds.SAPEUR, "v1", 3,
            Loc("Atelier de campagne", "Field workshop"),
            Loc("+1 réactivité et +4 PV.", "+1 reaction and +4 HP."),
            listOf(UnitEffect.Stat(StatType.REACTION_MAX, 1), UnitEffect.Stat(StatType.MAX_HP, 4)),
        ),
        Talents.of(
            ArchetypeIds.SAPEUR, "v2", 3,
            Loc("Ingénieur de combat", "Combat engineer"),
            Loc("+1 portée et +1 dégât à la carabine.", "+1 range and +1 damage with the carbine."),
            listOf(UnitEffect.WeaponRange(1), UnitEffect.WeaponPower(1)),
        ),
    )

    val sapeur: ArchetypeDef = ArchetypeDef(
        id = ArchetypeIds.SAPEUR,
        faction = Faction.CONCORDE,
        name = Loc("Sapeur", "Sapper"),
        role = Loc("Soutien", "Support"),
        description = Loc(
            "Spécialiste du soutien : déploie des tourelles, répare les exo-armures et brouille les systèmes ennemis.",
            "Support specialist: deploys turrets, repairs exo-armor and jams enemy systems.",
        ),
        maxHp = 9,
        armor = 1,
        move = 3,
        sight = 4,
        initiative = 4,
        reactionMax = 1,
        weapon = WeaponDef(
            id = "carbine",
            name = Loc("Carabine", "Carbine"),
            kind = DamageKind.SHOT,
            power = 3,
            minRange = 1,
            maxRange = 4,
        ),
        abilityIds = listOf(AbilityIds.SENTINEL_TURRET, AbilityIds.REPAIR_NANITES),
        talents = sapeurTalents(),
        equipPaths = EquipmentCatalog.pathsFor(Faction.CONCORDE),
        traits = setOf(UnitTrait.EWAR),
        recruitCost = EquipCost(credits = 100, alloys = 15),
        standard = true,
    )

    // --- Éclaireur ---------------------------------------------------------------------------------

    private fun eclaireurTalents(): List<TalentDef> = listOf(
        Talents.of(
            ArchetypeIds.ECLAIREUR, "s1", 1,
            Loc("Canon long", "Long barrel"),
            Loc("+1 dégât et +1 portée au fusil de précision.", "+1 damage and +1 range with the sniper rifle."),
            listOf(UnitEffect.WeaponPower(1), UnitEffect.WeaponRange(1)),
        ),
        Talents.of(
            ArchetypeIds.ECLAIREUR, "s2", 1,
            Loc("Esquive réflexe", "Reflex dodge"),
            Loc("Esquive moins chère (−1) et puissance de riposte +1.", "Cheaper dodge (−1) and +1 riposte power."),
            listOf(
                UnitEffect.ReactionCost(ReactionType.DODGE, -1),
                UnitEffect.ReactionPower(ReactionType.RIPOSTE, 1),
            ),
        ),
        Talents.of(
            ArchetypeIds.ECLAIREUR, "t1", 2,
            Loc("Tir de garde affûté", "Keen overwatch"),
            Loc("+1 dégât et +1 initiative.", "+1 damage and +1 initiative."),
            listOf(UnitEffect.WeaponPower(1), UnitEffect.Stat(StatType.INITIATIVE, 1)),
        ),
        Talents.of(
            ArchetypeIds.ECLAIREUR, "t2", 2,
            Loc("Pas léger", "Light step"),
            Loc("+1 mouvement et +2 PV.", "+1 movement and +2 HP."),
            listOf(UnitEffect.Stat(StatType.MOVE, 1), UnitEffect.Stat(StatType.MAX_HP, 2)),
        ),
        Talents.of(
            ArchetypeIds.ECLAIREUR, "v1", 3,
            Loc("Œil de lynx", "Lynx eye"),
            Loc("+2 portée et +1 dégât.", "+2 range and +1 damage."),
            listOf(UnitEffect.WeaponRange(2), UnitEffect.WeaponPower(1)),
        ),
        Talents.of(
            ArchetypeIds.ECLAIREUR, "v2", 3,
            Loc("Ombre du front", "Front shadow"),
            Loc("+1 réactivité et +2 PV.", "+1 reaction and +2 HP."),
            listOf(UnitEffect.Stat(StatType.REACTION_MAX, 1), UnitEffect.Stat(StatType.MAX_HP, 2)),
        ),
    )

    val eclaireur: ArchetypeDef = ArchetypeDef(
        id = ArchetypeIds.ECLAIREUR,
        faction = Faction.CONCORDE,
        name = Loc("Éclaireur", "Scout"),
        role = Loc("Éclaireur", "Scout"),
        description = Loc(
            "Tireur embusqué mobile : fusil de précision à longue portée, œil partout et tir perforant contre les cibles blindées.",
            "Mobile marksman: long-range sniper rifle, sharp eyes and a piercing shot against armored targets.",
        ),
        maxHp = 8,
        armor = 0,
        move = 4,
        sight = 5,
        initiative = 7,
        reactionMax = 2,
        weapon = WeaponDef(
            id = "sniper_rifle",
            name = Loc("Fusil de précision", "Sniper rifle"),
            kind = DamageKind.SHOT,
            power = 4,
            minRange = 2,
            maxRange = 6,
        ),
        abilityIds = listOf(AbilityIds.PIERCING_SHOT),
        talents = eclaireurTalents(),
        equipPaths = EquipmentCatalog.pathsFor(Faction.CONCORDE),
        recruitCost = EquipCost(credits = 110, alloys = 15),
        standard = true,
    )

    // --- Briseur -----------------------------------------------------------------------------------

    private fun briseurTalents(): List<TalentDef> = listOf(
        Talents.of(
            ArchetypeIds.BRISEUR, "s1", 1,
            Loc("Blindage réactif", "Reactive plating"),
            Loc("+1 armure et +3 PV.", "+1 armor and +3 HP."),
            listOf(UnitEffect.Stat(StatType.ARMOR, 1), UnitEffect.Stat(StatType.MAX_HP, 3)),
        ),
        Talents.of(
            ArchetypeIds.BRISEUR, "s2", 1,
            Loc("Canon surchauffé", "Superheated cannon"),
            Loc("+1 dégât au canon à plasma.", "+1 damage with the plasma cannon."),
            listOf(UnitEffect.WeaponPower(1)),
        ),
        Talents.of(
            ArchetypeIds.BRISEUR, "t1", 2,
            Loc("Bouclier d'urgence", "Emergency shield"),
            Loc("Bouclier d'urgence renforcé (+2) et moins cher (−1).", "Stronger emergency shield (+2) and cheaper (−1)."),
            listOf(
                UnitEffect.ReactionPower(ReactionType.EMERGENCY_SHIELD, 2),
                UnitEffect.ReactionCost(ReactionType.EMERGENCY_SHIELD, -1),
            ),
        ),
        Talents.of(
            ArchetypeIds.BRISEUR, "t2", 2,
            Loc("Brise-siège", "Siege breaker"),
            Loc("+1 portée et +1 dégât au canon.", "+1 range and +1 damage with the cannon."),
            listOf(UnitEffect.WeaponRange(1), UnitEffect.WeaponPower(1)),
        ),
        Talents.of(
            ArchetypeIds.BRISEUR, "v1", 3,
            Loc("Colosse", "Colossus"),
            Loc("+5 PV et +1 armure.", "+5 HP and +1 armor."),
            listOf(UnitEffect.Stat(StatType.MAX_HP, 5), UnitEffect.Stat(StatType.ARMOR, 1)),
        ),
        Talents.of(
            ArchetypeIds.BRISEUR, "v2", 3,
            Loc("Exo-réacteur", "Exo-reactor"),
            Loc("+1 initiative et +1 dégât.", "+1 initiative and +1 damage."),
            listOf(UnitEffect.Stat(StatType.INITIATIVE, 1), UnitEffect.WeaponPower(1)),
        ),
    )

    val briseur: ArchetypeDef = ArchetypeDef(
        id = ArchetypeIds.BRISEUR,
        faction = Faction.CONCORDE,
        name = Loc("Briseur", "Breaker"),
        role = Loc("Poids lourd", "Heavy"),
        description = Loc(
            "Exo-armure lourde de la Concorde : blindage épais, canon à plasma dévastateur à courte portée et salve de roquettes.",
            "Heavy Concordia exo-armor: thick plating, devastating short-range plasma cannon and a rocket salvo.",
        ),
        maxHp = 16,
        armor = 2,
        move = 2,
        sight = 4,
        initiative = 3,
        reactionMax = 1,
        weapon = WeaponDef(
            id = "plasma_cannon",
            name = Loc("Canon à plasma", "Plasma cannon"),
            kind = DamageKind.ENERGY,
            power = 5,
            minRange = 1,
            maxRange = 3,
        ),
        abilityIds = listOf(AbilityIds.ROCKET_SALVO),
        talents = briseurTalents(),
        equipPaths = EquipmentCatalog.pathsFor(Faction.CONCORDE),
        recruitCost = EquipCost(credits = 160, alloys = 30, cores = 10),
        standard = true,
    )

    /** Les quatre archétypes de la Concorde. */
    val all: List<ArchetypeDef> = listOf(legionnaire, sapeur, eclaireur, briseur)
}
