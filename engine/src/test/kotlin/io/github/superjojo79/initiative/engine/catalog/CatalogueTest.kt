package io.github.superjojo79.initiative.engine.catalog

import io.github.superjojo79.initiative.engine.battle.BattleFactory
import io.github.superjojo79.initiative.engine.campaign.RosterUnit
import io.github.superjojo79.initiative.engine.model.Barrier
import io.github.superjojo79.initiative.engine.model.Beacon
import io.github.superjojo79.initiative.engine.model.Battlefield
import io.github.superjojo79.initiative.engine.model.Bridge
import io.github.superjojo79.initiative.engine.model.Console
import io.github.superjojo79.initiative.engine.model.Explosive
import io.github.superjojo79.initiative.engine.model.Faction
import io.github.superjojo79.initiative.engine.model.FeatureType
import io.github.superjojo79.initiative.engine.model.Generator
import io.github.superjojo79.initiative.engine.model.Hex
import io.github.superjojo79.initiative.engine.model.ObjectiveDef
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.model.TerrainType
import io.github.superjojo79.initiative.engine.model.Turret
import io.github.superjojo79.initiative.engine.model.UnitTrait
import io.github.superjojo79.initiative.engine.model.WeaponTrait
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Intégrité du catalogue : archétypes, aptitudes, talents, équipement et missions. */
class CatalogueTest {

    private val catalog: Catalog = Catalogue.jeu

    /** Escouade de départ agrandie pour les missions à 4 ou 5 places. */
    private fun starterRoster(size: Int): List<RosterUnit> = listOf(
        RosterUnit(id = 0, archetypeId = "legionnaire"),
        RosterUnit(id = 1, archetypeId = "sapeur"),
        RosterUnit(id = 2, archetypeId = "eclaireur"),
        RosterUnit(id = 3, archetypeId = "briseur"),
        RosterUnit(id = 4, archetypeId = "legionnaire"),
    ).take(size)

    // --- Archétypes --------------------------------------------------------------------------------

    @Test
    fun `le catalogue expose treize archetypes repartis sur trois factions`() {
        assertThat(catalog.archetypes.keys).containsExactlyInAnyOrder(
            "legionnaire", "sapeur", "eclaireur", "briseur",
            "xylar_grunt", "xylar_traqueur", "xylar_spondeur", "xylar_reine", "xylar_essaim",
            "registre_sentinelle", "registre_archiveur", "registre_lame", "registre_monolithe",
        )
        assertThat(catalog.archetypesDe(Faction.CONCORDE).map { it.id })
            .containsExactly("briseur", "eclaireur", "legionnaire", "sapeur")
        assertThat(catalog.archetypesDe(Faction.XYLAR).map { it.id })
            .containsExactly("xylar_essaim", "xylar_grunt", "xylar_reine", "xylar_spondeur", "xylar_traqueur")
        assertThat(catalog.archetypesDe(Faction.REGISTRE).map { it.id })
            .containsExactly("registre_archiveur", "registre_lame", "registre_monolithe", "registre_sentinelle")
        catalog.archetypes.values.forEach { archetype ->
            assertThat(archetype.name.fr).describedAs(archetype.id).isNotBlank()
            assertThat(archetype.name.en).describedAs(archetype.id).isNotBlank()
            assertThat(archetype.role.fr).isNotBlank()
            assertThat(archetype.role.en).isNotBlank()
            assertThat(archetype.description.fr).isNotBlank()
            assertThat(archetype.description.en).isNotBlank()
            assertThat(archetype.weapon.name.fr).isNotBlank()
            assertThat(archetype.weapon.name.en).isNotBlank()
            assertThat(archetype.maxHp).isGreaterThan(0)
            assertThat(archetype.move).isGreaterThan(0)
            assertThat(archetype.sight).isGreaterThan(0)
            assertThat(archetype.reactionMax).isGreaterThan(0)
            // Toute aptitude référencée existe dans le catalogue.
            archetype.abilityIds.forEach { abilityId ->
                assertThat(catalog.abilities).containsKey(abilityId)
            }
        }
    }

    @Test
    fun `les statistiques des archetypes respectent le GDD`() {
        val legionnaire = catalog.archetype("legionnaire")
        assertThat(legionnaire.faction).isEqualTo(Faction.CONCORDE)
        assertThat(legionnaire.weapon.power).isEqualTo(4)
        assertThat(legionnaire.weapon.minRange).isEqualTo(1)
        assertThat(legionnaire.weapon.maxRange).isEqualTo(5)
        assertThat(legionnaire.abilityIds).containsExactly("suppression_salvo")

        val sapeur = catalog.archetype("sapeur")
        assertThat(sapeur.weapon.power).isEqualTo(3)
        assertThat(sapeur.weapon.minRange).isEqualTo(1)
        assertThat(sapeur.weapon.maxRange).isEqualTo(4)
        assertThat(sapeur.traits).contains(UnitTrait.EWAR)
        assertThat(sapeur.abilityIds).containsExactlyInAnyOrder("sentinel_turret", "repair_nanites")

        val eclaireur = catalog.archetype("eclaireur")
        assertThat(eclaireur.weapon.power).isEqualTo(4)
        assertThat(eclaireur.weapon.minRange).isEqualTo(2)
        assertThat(eclaireur.weapon.maxRange).isEqualTo(6)
        assertThat(eclaireur.move).isEqualTo(4)
        assertThat(eclaireur.reactionMax).isEqualTo(2)
        assertThat(eclaireur.abilityIds).containsExactly("piercing_shot")

        val briseur = catalog.archetype("briseur")
        assertThat(briseur.weapon.power).isEqualTo(5)
        assertThat(briseur.weapon.minRange).isEqualTo(1)
        assertThat(briseur.weapon.maxRange).isEqualTo(3)
        assertThat(briseur.maxHp).isEqualTo(16)
        assertThat(briseur.armor).isEqualTo(2)
        assertThat(briseur.abilityIds).containsExactly("rocket_salvo")

        val grunt = catalog.archetype("xylar_grunt")
        assertThat(grunt.weapon.power).isEqualTo(4)
        assertThat(grunt.weapon.minRange).isEqualTo(1)
        assertThat(grunt.weapon.maxRange).isEqualTo(1)
        assertThat(grunt.traits).contains(UnitTrait.AMBUSHER)

        val traqueur = catalog.archetype("xylar_traqueur")
        assertThat(traqueur.weapon.power).isEqualTo(3)
        assertThat(traqueur.weapon.maxRange).isEqualTo(1)
        assertThat(traqueur.move).isEqualTo(4)
        assertThat(traqueur.reactionMax).isEqualTo(2)
        assertThat(traqueur.traits).contains(UnitTrait.CLIMBER, UnitTrait.AMBUSHER)
        assertThat(traqueur.abilityIds).containsExactly("charge")

        val spondeur = catalog.archetype("xylar_spondeur")
        assertThat(spondeur.weapon.power).isEqualTo(3)
        assertThat(spondeur.weapon.minRange).isEqualTo(2)
        assertThat(spondeur.weapon.maxRange).isEqualTo(4)
        assertThat(spondeur.weapon.traits).contains(WeaponTrait.ARC)
        assertThat(spondeur.traits).contains(UnitTrait.AMBUSHER)
        assertThat(spondeur.abilityIds).containsExactly("acid_spit")

        val reine = catalog.archetype("xylar_reine")
        assertThat(reine.maxHp).isEqualTo(22)
        assertThat(reine.weapon.power).isEqualTo(5)
        assertThat(reine.weapon.maxRange).isEqualTo(1)
        assertThat(reine.reactionMax).isEqualTo(2)
        assertThat(reine.abilityIds).containsExactlyInAnyOrder("spawn_swarm", "shockwave")
        assertThat(reine.boss).isTrue()
        assertThat(reine.standard).isFalse()
        assertThat(reine.recruitCost).isNull()

        val sentinelle = catalog.archetype("registre_sentinelle")
        assertThat(sentinelle.weapon.power).isEqualTo(4)
        assertThat(sentinelle.weapon.minRange).isEqualTo(1)
        assertThat(sentinelle.weapon.maxRange).isEqualTo(5)
        assertThat(sentinelle.shield).isEqualTo(6)
        assertThat(sentinelle.shieldRegen).isEqualTo(2)
        assertThat(sentinelle.reactionMax).isEqualTo(2)
        assertThat(sentinelle.abilityIds).containsExactly("shield_surge")

        val archiveur = catalog.archetype("registre_archiveur")
        assertThat(archiveur.weapon.power).isEqualTo(3)
        assertThat(archiveur.weapon.minRange).isEqualTo(1)
        assertThat(archiveur.weapon.maxRange).isEqualTo(4)
        assertThat(archiveur.shield).isEqualTo(4)
        assertThat(archiveur.shieldRegen).isEqualTo(2)
        assertThat(archiveur.traits).contains(UnitTrait.EWAR)
        assertThat(archiveur.abilityIds).containsExactly("jam_pulse")

        val lame = catalog.archetype("registre_lame")
        assertThat(lame.weapon.power).isEqualTo(4)
        assertThat(lame.weapon.maxRange).isEqualTo(1)
        assertThat(lame.move).isEqualTo(4)
        assertThat(lame.abilityIds).containsExactly("phase_jump")

        val monolithe = catalog.archetype("registre_monolithe")
        assertThat(monolithe.maxHp).isEqualTo(20)
        assertThat(monolithe.armor).isEqualTo(2)
        assertThat(monolithe.shield).isEqualTo(8)
        assertThat(monolithe.shieldRegen).isEqualTo(2)
        assertThat(monolithe.weapon.power).isEqualTo(5)
        assertThat(monolithe.weapon.minRange).isEqualTo(1)
        assertThat(monolithe.weapon.maxRange).isEqualTo(4)
        assertThat(monolithe.traits).contains(UnitTrait.EWAR)
        assertThat(monolithe.abilityIds).containsExactlyInAnyOrder("energy_barrier", "jam_pulse")
        assertThat(monolithe.boss).isTrue()
        assertThat(monolithe.standard).isFalse()
        assertThat(monolithe.recruitCost).isNull()

        val essaim = catalog.archetype("xylar_essaim")
        assertThat(essaim.standard).isFalse()
        assertThat(essaim.boss).isFalse()
        assertThat(essaim.recruitCost).isNull()
        assertThat(essaim.maxHp).isEqualTo(4)
    }

    @Test
    fun `les archetypes standard sont recrutables et les boss ou l'essaim ne le sont pas`() {
        val standard = catalog.archetypes.values.filter { it.standard }
        assertThat(standard.map { it.id }).containsExactlyInAnyOrder(
            "legionnaire", "sapeur", "eclaireur", "briseur",
            "xylar_grunt", "xylar_traqueur", "xylar_spondeur",
            "registre_sentinelle", "registre_archiveur", "registre_lame",
        )
        standard.forEach { archetype ->
            assertThat(archetype.boss).describedAs(archetype.id).isFalse()
            assertThat(archetype.recruitCost).describedAs(archetype.id).isNotNull()
            assertThat(archetype.recruitCost!!.credits).isGreaterThan(0)
        }
        val nonStandard = catalog.archetypes.values.filter { !it.standard }
        assertThat(nonStandard.map { it.id }).containsExactlyInAnyOrder(
            "xylar_reine", "xylar_essaim", "registre_monolithe",
        )
        nonStandard.forEach { assertThat(it.recruitCost).describedAs(it.id).isNull() }
    }

    // --- Aptitudes ---------------------------------------------------------------------------------

    @Test
    fun `les quinze aptitudes couvrent toutes les valeurs d'AbilityKind`() {
        assertThat(catalog.abilities).hasSize(15)
        assertThat(catalog.abilities.values.map { it.kind }.toSet())
            .containsExactlyInAnyOrderElementsOf(AbilityKind.entries.toList())
        catalog.abilities.values.forEach { ability ->
            assertThat(ability.name.fr).describedAs(ability.id).isNotBlank()
            assertThat(ability.name.en).describedAs(ability.id).isNotBlank()
            assertThat(ability.description.fr).describedAs(ability.id).isNotBlank()
            assertThat(ability.description.en).describedAs(ability.id).isNotBlank()
            assertThat(ability.costPa).describedAs(ability.id).isBetween(1, 2)
            assertThat(ability.cooldown).isGreaterThanOrEqualTo(0)
            if (ability.kind == AbilityKind.SPAWN_SWARM) {
                assertThat(ability.spawnUnit).isEqualTo("xylar_essaim")
                assertThat(catalog.archetypes).containsKey(ability.spawnUnit!!)
            }
        }
    }

    @Test
    fun `chaque aptitude est utilisee par au moins un archetype ou un talent`() {
        val granted = catalog.archetypes.values.flatMap { archetype ->
            archetype.abilityIds + archetype.talents.flatMap { talent ->
                talent.effects.filterIsInstance<UnitEffect.GrantAbility>().map { it.abilityId }
            }
        }.toSet()
        assertThat(granted).containsExactlyInAnyOrderElementsOf(catalog.abilities.keys)
    }

    // --- Talents et équipement ---------------------------------------------------------------------

    @Test
    fun `chaque archetype hors essaim offre six talents en deux choix par palier`() {
        catalog.archetypes.values.forEach { archetype ->
            if (archetype.id == "xylar_essaim") {
                assertThat(archetype.talents).isEmpty()
                assertThat(archetype.equipPaths).isEmpty()
                return@forEach
            }
            assertThat(archetype.talents).describedAs(archetype.id).hasSize(6)
            assertThat(archetype.talents.map { it.id }).doesNotHaveDuplicates()
            assertThat(archetype.talents.map { it.tier }.toSet()).containsExactlyInAnyOrder(1, 2, 3)
            for (tier in 1..3) {
                assertThat(archetype.talentsOfTier(tier)).describedAs("${archetype.id} palier $tier").hasSize(2)
            }
            archetype.talents.forEach { talent ->
                assertThat(talent.id).startsWith("${archetype.id}.")
                assertThat(talent.name.fr).isNotBlank()
                assertThat(talent.name.en).isNotBlank()
                assertThat(talent.description.fr).isNotBlank()
                assertThat(talent.description.en).isNotBlank()
                assertThat(talent.effects).describedAs(talent.id).isNotEmpty()
                talent.effects.filterIsInstance<UnitEffect.GrantAbility>().forEach { grant ->
                    assertThat(catalog.abilities).containsKey(grant.abilityId)
                }
            }
        }
    }

    @Test
    fun `chaque archetype evolutif possede trois emplacements d'equipement a trois paliers`() {
        catalog.archetypes.values.forEach { archetype ->
            if (archetype.id == "xylar_essaim") return@forEach
            assertThat(archetype.equipPaths).describedAs(archetype.id).hasSize(3)
            assertThat(archetype.equipPaths.map { it.slot }).containsExactlyInAnyOrder(
                EquipSlot.WEAPON, EquipSlot.ARMOR, EquipSlot.MODULE,
            )
            archetype.equipPaths.forEach { path ->
                assertThat(path.tiers).describedAs("${archetype.id}.${path.slot}").hasSize(3)
                assertThat(path.name.fr).isNotBlank()
                assertThat(path.name.en).isNotBlank()
                assertThat(path.tiers[0].cost).isNull()
                assertThat(path.tiers[0].bonuses).isEmpty()
                val tier2Cost = path.tiers[1].cost
                val tier3Cost = path.tiers[2].cost
                assertThat(tier2Cost).isNotNull()
                assertThat(tier3Cost).isNotNull()
                assertThat(tier2Cost!!.credits).isGreaterThan(0)
                assertThat(tier3Cost!!.credits).isGreaterThan(tier2Cost.credits)
                assertThat(tier3Cost.alloys).isGreaterThanOrEqualTo(tier2Cost.alloys)
                assertThat(tier3Cost.cores).isGreaterThanOrEqualTo(tier2Cost.cores)
                assertThat(path.tiers[1].bonuses).isNotEmpty()
                assertThat(path.tiers[2].bonuses).isNotEmpty()
                path.tiers.forEach { tier ->
                    assertThat(tier.summary.fr).isNotBlank()
                    assertThat(tier.summary.en).isNotBlank()
                }
            }
        }
        // Effets standard définis par le GDD.
        val legionnaire = catalog.archetype("legionnaire")
        val weapon = legionnaire.equipPaths.first { it.slot == EquipSlot.WEAPON }
        assertThat(weapon.tiers[1].bonuses).containsExactly(UnitEffect.WeaponPower(1))
        assertThat(weapon.tiers[2].bonuses)
            .containsExactly(UnitEffect.WeaponPower(1), UnitEffect.WeaponRange(1))
        val armor = legionnaire.equipPaths.first { it.slot == EquipSlot.ARMOR }
        assertThat(armor.tiers[1].bonuses).containsExactly(UnitEffect.Stat(StatType.MAX_HP, 3))
        assertThat(armor.tiers[2].bonuses)
            .containsExactly(UnitEffect.Stat(StatType.MAX_HP, 3), UnitEffect.Stat(StatType.ARMOR, 1))
        val module = legionnaire.equipPaths.first { it.slot == EquipSlot.MODULE }
        assertThat(module.tiers[1].bonuses).containsExactly(UnitEffect.Stat(StatType.REACTION_MAX, 1))
        assertThat(module.tiers[2].bonuses).containsExactly(UnitEffect.Stat(StatType.INITIATIVE, 1))
    }

    // --- Missions ----------------------------------------------------------------------------------

    @Test
    fun `les dix missions de campagne sont ordonnees, variees et de taille mobile`() {
        assertThat(catalog.missions).hasSize(10)
        assertThat(catalog.missions.map { it.id }).doesNotHaveDuplicates()
        assertThat(catalog.missions.map { it.index }).containsExactly(0, 1, 2, 3, 4, 5, 6, 7, 8, 9)
        assertThat(catalog.missionsTriees().map { it.id }).isEqualTo(catalog.missions.map { it.id })
        catalog.missions.forEach { mission ->
            assertThat(mission.title.fr).describedAs(mission.id).isNotBlank()
            assertThat(mission.title.en).isNotBlank()
            assertThat(mission.briefing.fr).isNotBlank()
            assertThat(mission.briefing.en).isNotBlank()
            assertThat(mission.width).describedAs(mission.id).isBetween(8, 13)
            assertThat(mission.height).isBetween(7, 10)
            assertThat(mission.playerDeployment).hasSizeGreaterThanOrEqualTo(mission.squadSize)
            assertThat(mission.squadSize).isBetween(1, 5)
            assertThat(mission.enemies).isNotEmpty()
            assertThat(mission.objectives).isNotEmpty()
        }
        // Les deux premières missions sont des tutoriels, les suivantes non.
        assertThat(catalog.missions[0].tutorial).isTrue()
        assertThat(catalog.missions[1].tutorial).isTrue()
        assertThat(catalog.missions.drop(2).map { it.tutorial }).containsOnly(false)
        // Les cinq thèmes de carte sont utilisés.
        assertThat(catalog.missions.map { it.theme }.toSet()).containsExactlyInAnyOrderElementsOf(MapTheme.entries)
        // Les sept types d'objectifs sont utilisés.
        val objectiveKinds = catalog.missions.flatMap { it.objectives }.map { it.javaClass.simpleName }.toSet()
        assertThat(objectiveKinds).containsExactlyInAnyOrder(
            "EliminateAll", "Survive", "ReachZone", "DestroyFeature", "HackConsole", "ProtectFeature", "KillArchetype",
        )
        // Récompenses croissantes (crédits strictement croissants, XP de base non décroissante).
        val credits = catalog.missions.map { it.rewards.credits }
        assertThat(credits).isSorted()
        assertThat(credits.toSet()).hasSize(credits.size)
        val xpBase = catalog.missions.map { it.rewards.xpBase }
        assertThat(xpBase).isSorted()
        assertThat(credits.last()).isGreaterThan(credits.first() * 3)
    }

    @Test
    fun `les placements des missions sont dans les bornes et coherents avec les objectifs`() {
        catalog.missions.forEach { mission ->
            val id = mission.id
            fun inBounds(cell: Cell): Boolean = cell.col in 0 until mission.width && cell.row in 0 until mission.height
            val width = mission.width
            val height = mission.height
            assertThat(mission.playerDeployment).describedAs(id).allMatch { it.col in 0 until width && it.row in 0 until height }
            assertThat(mission.playerDeployment.map { it.col to it.row }).doesNotHaveDuplicates()
            assertThat(mission.enemies.map { it.cell.col to it.cell.row }).describedAs(id).doesNotHaveDuplicates()
            mission.enemies.forEach { placement ->
                assertThat(catalog.archetypes).describedAs("$id ${placement.archetypeId}").containsKey(placement.archetypeId)
                assertThat(inBounds(placement.cell)).describedAs("$id ennemi $placement").isTrue()
            }
            mission.terrain.forEach { placement ->
                assertThat(inBounds(placement.cell)).describedAs("$id terrain $placement").isTrue()
                assertThat(placement.elevation).isBetween(0, 1)
            }
            // Identifiants d'éléments uniques, dans les bornes, sans collision avec les unités.
            val featureIds = mission.features.map { it.feature.id }
            assertThat(featureIds).describedAs(id).doesNotHaveDuplicates()
            assertThat(mission.features.map { it.cell.col to it.cell.row }).doesNotHaveDuplicates()
            val occupied = (mission.playerDeployment.take(mission.squadSize) + mission.enemies.map { it.cell })
                .map { it.col to it.row }.toSet()
            mission.features.forEach { placement ->
                assertThat(inBounds(placement.cell)).describedAs("$id élément ${placement.feature}").isTrue()
                assertThat(placement.cell.col to placement.cell.row).describedAs("$id élément sur unité").isNotIn(occupied)
            }

            val battle = BattleFactory.mission(catalog, starterRoster(mission.squadSize), mission)
            val battlefield = battle.battlefield

            // Objectifs cohérents avec le plateau construit.
            mission.objectives.forEach { objective ->
                assertThat(objective.label.fr).isNotBlank()
                assertThat(objective.label.en).isNotBlank()
                when (objective) {
                    is ObjectiveDef.ReachZone -> {
                        assertThat(objective.hexes).describedAs("$id zone").isNotEmpty()
                        objective.hexes.forEach { hex ->
                            assertThat(battlefield.contains(hex)).describedAs("$id zone hors carte $hex").isTrue()
                            val tile = battlefield.tile(hex)!!
                            assertThat(tile.terrain).isNotIn(TerrainType.CRYSTAL, TerrainType.BLOCK, TerrainType.VOID)
                            // Seule une balise (traversable) peut occuper une case de la zone ; aucun élément bloquant.
                            assertThat(tile.feature?.let { it is Beacon } ?: true)
                                .describedAs("$id zone : élément bloquant en $hex").isTrue()
                        }
                    }
                    is ObjectiveDef.DestroyFeature -> {
                        assertThat(mission.features.any { it.feature.tag == objective.featureTag })
                            .describedAs("$id élément ${objective.featureTag}").isTrue()
                    }
                    is ObjectiveDef.HackConsole -> {
                        val console = mission.features.map { it.feature }.filterIsInstance<Console>()
                            .firstOrNull { it.tag == objective.featureTag }
                        assertThat(console).describedAs("$id console ${objective.featureTag}").isNotNull()
                    }
                    is ObjectiveDef.ProtectFeature -> {
                        assertThat(mission.features.any { it.feature.tag == objective.featureTag })
                            .describedAs("$id élément ${objective.featureTag}").isTrue()
                        assertThat(objective.rounds).isGreaterThan(0)
                    }
                    is ObjectiveDef.KillArchetype -> {
                        assertThat(catalog.archetypes).containsKey(objective.archetypeId)
                        val present = mission.enemies.count { it.archetypeId == objective.archetypeId }
                        assertThat(present).describedAs("$id ${objective.archetypeId}").isGreaterThanOrEqualTo(objective.count)
                        assertThat(objective.count).isGreaterThan(0)
                    }
                    is ObjectiveDef.Survive -> assertThat(objective.rounds).isGreaterThan(0)
                    is ObjectiveDef.EliminateAll -> { /* toujours valide */ }
                }
            }
            // Les éléments référencés par les objectifs sont bien posés sur le plateau.
            mission.features.forEach { placement ->
                val tile = battlefield.tile(placement.cell.toHex())!!
                assertThat(tile.feature?.id).describedAs("$id élément ${placement.feature.id}").isEqualTo(placement.feature.id)
                assertThat(tile.feature?.type).isEqualTo(placement.feature.type)
            }
            // Les clés de types d'éléments existent (garde-fou contre une faute de frappe).
            assertThat(mission.features.map { it.feature.type }.toSet())
                .isSubsetOf(FeatureType.entries.toSet())
        }
    }

    @Test
    fun `chaque mission se construit avec une escouade de depart et des positions valides`() {
        catalog.missions.forEach { mission ->
            val roster = starterRoster(mission.squadSize)
            val battle = BattleFactory.mission(catalog, roster, mission)
            val players = battle.units.values.filter { it.side == Side.PLAYER }
            val enemies = battle.units.values.filter { it.side == Side.ENEMY }
            assertThat(players).describedAs(mission.id).hasSize(mission.squadSize)
            assertThat(enemies).describedAs(mission.id).hasSize(mission.enemies.size)
            assertThat(battle.units.values.map { it.pos }.toSet()).hasSize(battle.units.size)
            assertThat(battle.units.values.all { it.alive }).isTrue()
            // Positions du joueur = playerDeployment dans l'ordre du roster.
            players.sortedBy { it.id }.forEachIndexed { index, unit ->
                assertThat(unit.pos).isEqualTo(mission.playerDeployment[index].toHex())
                assertThat(unit.tags).contains("roster:${roster[index].id}")
            }
            // Positions ennemies = mission.enemies.
            enemies.sortedBy { it.id }.forEachIndexed { index, unit ->
                assertThat(unit.pos).isEqualTo(mission.enemies[index].cell.toHex())
                assertThat(unit.archetypeId).isEqualTo(mission.enemies[index].archetypeId)
            }
            // Cases de déploiement et ennemies : terrain traversable et sans élément bloquant.
            val battlefield = battle.battlefield
            (0 until mission.squadSize).map { mission.playerDeployment[it] }.plus(mission.enemies.map { it.cell })
                .forEach { cell ->
                    val tile = battlefield.tile(cell.toHex())!!
                    assertThat(tile.terrain).describedAs("${mission.id} $cell")
                        .isNotIn(TerrainType.CRYSTAL, TerrainType.BLOCK, TerrainType.VOID)
                    assertThat(tile.feature).describedAs("${mission.id} $cell").isNull()
                }
        }
    }

    @Test
    fun `les cartes des missions sont praticables depuis le deploiement`() {
        catalog.missions.forEach { mission ->
            val battle = BattleFactory.mission(catalog, starterRoster(mission.squadSize), mission)
            val battlefield = battle.battlefield
            val start = mission.playerDeployment[0].toHex()
            val reached = reachable(battlefield, start)
            val total = mission.width * mission.height
            assertThat(reached.size).describedAs("${mission.id} zone atteignable").isGreaterThanOrEqualTo(total / 2)
            // Toutes les cases de déploiement sont dans la même composante.
            (0 until mission.squadSize).forEach { index ->
                val hex = mission.playerDeployment[index].toHex()
                assertThat(reached).describedAs("${mission.id} déploiement $index").contains(hex)
            }
            // Les objectifs de portée sont atteignables.
            mission.objectives.forEach { objective ->
                when (objective) {
                    is ObjectiveDef.ReachZone -> {
                        val reachableZone = objective.hexes.filter { hex ->
                            val tile = battlefield.tile(hex)
                            tile != null && tile.terrain != TerrainType.CRYSTAL && tile.terrain != TerrainType.BLOCK &&
                                tile.terrain != TerrainType.VOID && tile.feature == null
                        }
                        assertThat(reachableZone).describedAs("${mission.id} zone").isNotEmpty()
                        assertThat(reachableZone.any { reached.contains(it) })
                            .describedAs("${mission.id} zone atteignable").isTrue()
                    }
                    is ObjectiveDef.HackConsole, is ObjectiveDef.DestroyFeature -> {
                        val tag = when (objective) {
                            is ObjectiveDef.HackConsole -> objective.featureTag
                            is ObjectiveDef.DestroyFeature -> objective.featureTag
                        }
                        val hex = battlefield.tiles.entries.firstOrNull { it.value.feature?.tag == tag }?.key
                        assertThat(hex).describedAs("${mission.id} élément $tag").isNotNull()
                        assertThat(hex!!.neighbors().any { reached.contains(it) })
                            .describedAs("${mission.id} élément $tag adjacent à une case atteignable").isTrue()
                    }
                    else -> { /* autres objectifs : pas de contrainte de voisinage */ }
                }
            }
        }
    }

    /** Cases traversables atteignables depuis [start] (les ponts, même inactifs, sont considérés franchissables). */
    private fun reachable(battlefield: Battlefield, start: Hex): Set<Hex> {
        val visited = HashSet<Hex>()
        val queue = ArrayDeque<Hex>()
        if (passable(battlefield, start)) {
            visited.add(start)
            queue.add(start)
        }
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            current.neighbors().forEach { next ->
                if (next !in visited && passable(battlefield, next)) {
                    visited.add(next)
                    queue.add(next)
                }
            }
        }
        return visited
    }

    /** Vrai si une unité peut fouler la case (pont sur vide autorisé, éléments bloquants refusés). */
    private fun passable(battlefield: Battlefield, hex: Hex): Boolean {
        val tile = battlefield.tile(hex) ?: return false
        val terrainOk = when (tile.terrain) {
            TerrainType.CRYSTAL, TerrainType.BLOCK -> false
            TerrainType.VOID -> tile.feature is Bridge
            TerrainType.PLAIN, TerrainType.DEBRIS, TerrainType.SPORES, TerrainType.PLASMA -> true
        }
        if (!terrainOk) return false
        return when (tile.feature) {
            is Explosive, is Console, is Turret, is Generator, is Barrier -> false
            else -> true
        }
    }
}
