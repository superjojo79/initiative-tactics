package io.github.superjojo79.initiative.engine.catalog

import io.github.superjojo79.initiative.engine.model.Faction
import io.github.superjojo79.initiative.engine.text.Loc

/** Identifiants des archétypes du jeu. */
internal object ArchetypeIds {
    const val LEGIONNAIRE = "legionnaire"
    const val SAPEUR = "sapeur"
    const val ECLAIREUR = "eclaireur"
    const val BRISEUR = "briseur"
    const val XYLAR_GRUNT = "xylar_grunt"
    const val XYLAR_TRAQUEUR = "xylar_traqueur"
    const val XYLAR_SPONDEUR = "xylar_spondeur"
    const val XYLAR_REINE = "xylar_reine"
    const val XYLAR_ESSAIM = "xylar_essaim"
    const val REGISTRE_SENTINELLE = "registre_sentinelle"
    const val REGISTRE_ARCHIVEUR = "registre_archiveur"
    const val REGISTRE_LAME = "registre_lame"
    const val REGISTRE_MONOLITHE = "registre_monolithe"
}

/** Voies d'équipement : trois emplacements, trois paliers, effets standard identiques pour toutes les factions. */
internal object EquipmentCatalog {

    /** Palier 1 (base) : aucun coût, aucun bonus. */
    private fun baseTier(): EquipmentTier = EquipmentTier(
        cost = null,
        bonuses = emptyList(),
        summary = Loc("Équipement standard", "Standard issue"),
    )

    /** Voie d'arme : +1 dégât, puis +1 dégât et +1 portée. */
    internal fun weaponPath(faction: Faction): EquipmentPath {
        val names = when (faction) {
            Faction.CONCORDE -> listOf(
                Loc("Railgun d'impulsion", "Impulse railgun"),
                Loc("Railgun d'impulsion Mk II", "Impulse railgun Mk II"),
                Loc("Railgun d'impulsion Mk III", "Impulse railgun Mk III"),
            )
            Faction.XYLAR -> listOf(
                Loc("Chitine renforcée", "Reinforced chitin"),
                Loc("Chitine durcie", "Hardened chitin"),
                Loc("Chitine adamantine", "Adamantine chitin"),
            )
            Faction.REGISTRE -> listOf(
                Loc("Noyau d'arme", "Weapon core"),
                Loc("Noyau d'arme surchargé", "Overcharged weapon core"),
                Loc("Noyau d'arme optimal", "Optimized weapon core"),
            )
        }
        return EquipmentPath(
            id = "weapon", // identifiant d'emplacement, identique dans les trois factions
            slot = EquipSlot.WEAPON,
            name = names[0],
            tiers = listOf(
                baseTier(),
                EquipmentTier(
                    cost = EquipCost(credits = 120, alloys = 20),
                    bonuses = listOf(UnitEffect.WeaponPower(1)),
                    summary = Loc("Nom : ${names[1].fr} · +1 dégât", "Name: ${names[1].en} · +1 damage"),
                ),
                EquipmentTier(
                    cost = EquipCost(credits = 260, alloys = 45, cores = 10),
                    bonuses = listOf(UnitEffect.WeaponPower(1), UnitEffect.WeaponRange(1)),
                    summary = Loc(
                        "Nom : ${names[2].fr} · en plus : +1 dégât, +1 portée",
                        "Name: ${names[2].en} · on top: +1 damage, +1 range",
                    ),
                ),
            ),
        )
    }

    /** Voie d'armure : +3 PV, puis +3 PV et +1 armure. */
    internal fun armorPath(faction: Faction): EquipmentPath {
        val names = when (faction) {
            Faction.CONCORDE -> listOf(
                Loc("Plaques composites", "Composite plates"),
                Loc("Plaques alliées", "Alloyed plates"),
                Loc("Exo-plaques réactives", "Reactive exo-plates"),
            )
            Faction.XYLAR -> listOf(
                Loc("Carapace commune", "Common carapace"),
                Loc("Carapace épaisse", "Thick carapace"),
                Loc("Carapace de reine", "Queen's carapace"),
            )
            Faction.REGISTRE -> listOf(
                Loc("Cadre d'alliage", "Alloy frame"),
                Loc("Cadre densifié", "Densified frame"),
                Loc("Cadre monocristallin", "Monocrystalline frame"),
            )
        }
        return EquipmentPath(
            id = "armor", // identifiant d'emplacement, identique dans les trois factions
            slot = EquipSlot.ARMOR,
            name = names[0],
            tiers = listOf(
                baseTier(),
                EquipmentTier(
                    cost = EquipCost(credits = 100, alloys = 15),
                    bonuses = listOf(UnitEffect.Stat(StatType.MAX_HP, 3)),
                    summary = Loc("Nom : ${names[1].fr} · +3 PV", "Name: ${names[1].en} · +3 HP"),
                ),
                EquipmentTier(
                    cost = EquipCost(credits = 220, alloys = 35, cores = 10),
                    bonuses = listOf(UnitEffect.Stat(StatType.MAX_HP, 3), UnitEffect.Stat(StatType.ARMOR, 1)),
                    summary = Loc(
                        "Nom : ${names[2].fr} · en plus : +3 PV, +1 armure",
                        "Name: ${names[2].en} · on top: +3 HP, +1 armor",
                    ),
                ),
            ),
        )
    }

    /** Voie de module : +1 réactivité, puis +1 initiative. */
    internal fun modulePath(faction: Faction): EquipmentPath {
        val names = when (faction) {
            Faction.CONCORDE -> listOf(
                Loc("Module de ciblage", "Targeting module"),
                Loc("Module tactique", "Tactical module"),
                Loc("Module d'assaut", "Assault module"),
            )
            Faction.XYLAR -> listOf(
                Loc("Ganglion sensoriel", "Sensory ganglion"),
                Loc("Ganglion surdéveloppé", "Hyper-developed ganglion"),
                Loc("Ganglion de ruche", "Hive ganglion"),
            )
            Faction.REGISTRE -> listOf(
                Loc("Coprocesseur de tir", "Fire-control coprocessor"),
                Loc("Coprocesseur prédictif", "Predictive coprocessor"),
                Loc("Coprocesseur quantique", "Quantum coprocessor"),
            )
        }
        return EquipmentPath(
            id = "module", // identifiant d'emplacement, identique dans les trois factions
            slot = EquipSlot.MODULE,
            name = names[0],
            tiers = listOf(
                baseTier(),
                EquipmentTier(
                    cost = EquipCost(credits = 110, alloys = 10),
                    bonuses = listOf(UnitEffect.Stat(StatType.REACTION_MAX, 1)),
                    summary = Loc("Nom : ${names[1].fr} · +1 réactivité", "Name: ${names[1].en} · +1 reaction"),
                ),
                EquipmentTier(
                    cost = EquipCost(credits = 240, alloys = 25, cores = 10),
                    bonuses = listOf(UnitEffect.Stat(StatType.INITIATIVE, 1)),
                    summary = Loc(
                        "Nom : ${names[2].fr} · en plus : +1 initiative",
                        "Name: ${names[2].en} · on top: +1 initiative",
                    ),
                ),
            ),
        )
    }

    /** Les trois voies d'équipement d'une faction, dans l'ordre arme, armure, module. */
    fun pathsFor(faction: Faction): List<EquipmentPath> =
        listOf(weaponPath(faction), armorPath(faction), modulePath(faction))

    /** Voie correspondant à un emplacement, ou null si [faction] n'en possède pas. */
    fun pathFor(faction: Faction, slot: EquipSlot): EquipmentPath? =
        pathsFor(faction).firstOrNull { it.slot == slot }
}
