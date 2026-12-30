package io.github.superjojo79.initiative.engine.battle

import io.github.superjojo79.initiative.engine.ai.AiDifficulty
import io.github.superjojo79.initiative.engine.campaign.RosterUnit
import io.github.superjojo79.initiative.engine.catalog.Catalog
import io.github.superjojo79.initiative.engine.catalog.Catalogue
import io.github.superjojo79.initiative.engine.catalog.Cell
import io.github.superjojo79.initiative.engine.catalog.EquipSlot
import io.github.superjojo79.initiative.engine.catalog.FeaturePlacement
import io.github.superjojo79.initiative.engine.catalog.MapTheme
import io.github.superjojo79.initiative.engine.catalog.MissionDef
import io.github.superjojo79.initiative.engine.catalog.StatType
import io.github.superjojo79.initiative.engine.catalog.TerrainPlacement
import io.github.superjojo79.initiative.engine.catalog.UnitEffect
import io.github.superjojo79.initiative.engine.catalog.UnitPlacement
import io.github.superjojo79.initiative.engine.model.Beacon
import io.github.superjojo79.initiative.engine.model.Explosive
import io.github.superjojo79.initiative.engine.model.Faction
import io.github.superjojo79.initiative.engine.model.Hex
import io.github.superjojo79.initiative.engine.model.ObjectiveDef
import io.github.superjojo79.initiative.engine.model.ReactionType
import io.github.superjojo79.initiative.engine.model.RuleConstants
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.model.TerrainType
import io.github.superjojo79.initiative.engine.text.Loc
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test

/** Tests de la fabrique d'états de bataille initiaux. */
class BattleFactoryTest {

    private val catalog: Catalog = Catalogue.jeu

    private val pos0 = Hex.fromOffset(0, 3)
    private val pos1 = Hex.fromOffset(1, 3)

    /** Mission synthétique minimale pour tester des cas ciblés. */
    private fun syntheticMission(
        id: String = "test",
        width: Int = 9,
        height: Int = 7,
        deployment: List<Cell> = listOf(Cell(0, 3), Cell(0, 5)),
        squadSize: Int = 2,
        enemies: List<UnitPlacement> = listOf(
            UnitPlacement("xylar_grunt", Cell(7, 3), setOf("vague:1", "marqueur")),
            UnitPlacement("xylar_spondeur", Cell(8, 4)),
        ),
        reactionBonus: Map<Side, Int> = emptyMap(),
        objectives: List<ObjectiveDef> = listOf(ObjectiveDef.EliminateAll()),
        terrain: List<TerrainPlacement> = emptyList(),
        features: List<FeaturePlacement> = emptyList(),
    ): MissionDef = MissionDef(
        id = id,
        index = 0,
        title = Loc("Test", "Test"),
        briefing = Loc("Mission de test", "Test mission"),
        seed = 77L,
        width = width,
        height = height,
        theme = MapTheme.ASTEROID,
        terrain = terrain,
        features = features,
        playerDeployment = deployment,
        squadSize = squadSize,
        enemies = enemies,
        objectives = objectives,
        reactionBonus = reactionBonus,
    )

    private fun starterRoster(): List<RosterUnit> = listOf(
        RosterUnit(id = 0, archetypeId = "legionnaire"),
        RosterUnit(id = 1, archetypeId = "sapeur"),
    )

    // --- mission() ---------------------------------------------------------------------------------

    @Test
    fun `mission produit un etat initial coherent pour toutes les missions du catalogue`() {
        val roster = listOf(
            RosterUnit(id = 0, archetypeId = "legionnaire"),
            RosterUnit(id = 1, archetypeId = "sapeur"),
            RosterUnit(id = 2, archetypeId = "eclaireur"),
            RosterUnit(id = 3, archetypeId = "briseur"),
            RosterUnit(id = 4, archetypeId = "legionnaire"),
        )
        catalog.missions.forEach { mission ->
            val battle = BattleFactory.mission(catalog, roster.take(mission.squadSize), mission)
            assertThat(battle.round).describedAs(mission.id).isEqualTo(1)
            assertThat(battle.activeUnitId).isNull()
            assertThat(battle.pending).isNull()
            assertThat(battle.outcome).isNull()
            assertThat(battle.stats).isEmpty()
            assertThat(battle.completedObjectives).isEmpty()
            assertThat(battle.missionId).isEqualTo(mission.id)
            assertThat(battle.objectives).isEqualTo(mission.objectives)
            assertThat(battle.battlefield.width).isEqualTo(mission.width)
            assertThat(battle.battlefield.height).isEqualTo(mission.height)
            assertThat(battle.battlefield.tiles).hasSize(mission.width * mission.height)
            // Réserves de réactions : base + bonus de la mission.
            for (side in Side.entries) {
                val expected = (RuleConstants.REACTION_POOL_BASE + (mission.reactionBonus[side] ?: 0)).coerceAtLeast(0)
                assertThat(battle.reactionMax[side]).describedAs("${mission.id} max $side").isEqualTo(expected)
                assertThat(battle.reactionPoints[side]).describedAs("${mission.id} points $side").isEqualTo(expected)
            }
            // Identifiants neufs.
            assertThat(battle.nextUnitId).isEqualTo((battle.units.keys.maxOrNull() ?: 0) + 1)
            val maxFeatureId = battle.battlefield.tiles.values.mapNotNull { it.feature?.id }.maxOrNull() ?: 0
            assertThat(battle.nextFeatureId).isEqualTo(maxFeatureId + 1)
            // Ouverture de manche par l'initiative.
            val playerInit = battle.units.values.filter { it.side == Side.PLAYER }.sumOf { it.initiative }
            val enemyInit = battle.units.values.filter { it.side == Side.ENEMY }.sumOf { it.initiative }
            assertThat(battle.firstSide).describedAs(mission.id).isEqualTo(if (playerInit >= enemyInit) Side.PLAYER else Side.ENEMY)
            assertThat(battle.activeSide).isEqualTo(battle.firstSide)
            // État initial des unités.
            battle.units.values.forEach { unit ->
                assertThat(unit.pa).isZero()
                assertThat(unit.activated).isFalse()
                assertThat(unit.reactionsUsed).isZero()
                assertThat(unit.hp).isEqualTo(unit.maxHp)
                assertThat(unit.shield).isEqualTo(unit.maxShield)
                assertThat(unit.statuses).isEmpty()
                assertThat(unit.cooldowns).isEmpty()
                assertThat(unit.tags).contains("arch:${unit.archetypeId}")
            }
            // Le chef est la première unité du joueur, et elle seule.
            val players = battle.units.values.filter { it.side == Side.PLAYER }.sortedBy { it.id }
            assertThat(players.first().tags).contains(BattleFactory.CHIEF_TAG)
            players.drop(1).forEach { assertThat(it.tags).doesNotContain(BattleFactory.CHIEF_TAG) }
            // Les identifiants du joueur sont 1..squadSize, ceux de l'ennemi suivent.
            assertThat(players.map { it.id }).containsExactlyElementsOf((1..mission.squadSize).toList())
            val enemies = battle.units.values.filter { it.side == Side.ENEMY }.sortedBy { it.id }
            assertThat(enemies.map { it.id })
                .containsExactlyElementsOf((1..mission.enemies.size).map { mission.squadSize + it })
            // Aucune unité sur un terrain infranchissable ou un élément.
            battle.units.values.forEach { unit ->
                val tile = battle.battlefield.tile(unit.pos)!!
                assertThat(tile.terrain).describedAs("${mission.id} ${unit.pos}")
                    .isNotIn(TerrainType.CRYSTAL, TerrainType.BLOCK, TerrainType.VOID)
                assertThat(tile.feature).describedAs("${mission.id} ${unit.pos}").isNull()
            }
        }
    }

    @Test
    fun `mission applique les tags roster chef et archetype`() {
        val mission = syntheticMission(reactionBonus = mapOf(Side.ENEMY to -2, Side.PLAYER to 3))
        val roster = listOf(
            RosterUnit(id = 4, archetypeId = "legionnaire", name = "Kira"),
            RosterUnit(id = 9, archetypeId = "eclaireur"),
        )
        val battle = BattleFactory.mission(catalog, roster, mission)
        val player1 = battle.units.getValue(1)
        val player2 = battle.units.getValue(2)
        assertThat(player1.tags).containsExactlyInAnyOrder("roster:4", "chef", "arch:legionnaire")
        assertThat(player2.tags).containsExactlyInAnyOrder("roster:9", "arch:eclaireur")
        assertThat(player1.archetypeId).isEqualTo("legionnaire")
        assertThat(player2.archetypeId).isEqualTo("eclaireur")
        assertThat(player1.customName).isEqualTo("Kira")
        assertThat(player2.customName).isNull()
        assertThat(player1.pos).isEqualTo(mission.playerDeployment[0].toHex())
        assertThat(player2.pos).isEqualTo(mission.playerDeployment[1].toHex())
        // Les ennemis conservent leurs tags de placement et reçoivent le tag d'archétype.
        val enemy1 = battle.units.getValue(3)
        val enemy2 = battle.units.getValue(4)
        assertThat(enemy1.archetypeId).isEqualTo("xylar_grunt")
        assertThat(enemy1.tags).containsExactlyInAnyOrder("vague:1", "marqueur", "arch:xylar_grunt")
        assertThat(enemy2.archetypeId).isEqualTo("xylar_spondeur")
        assertThat(enemy2.tags).containsExactly("arch:xylar_spondeur")
        assertThat(enemy1.pos).isEqualTo(mission.enemies[0].cell.toHex())
        assertThat(enemy2.pos).isEqualTo(mission.enemies[1].cell.toHex())
        assertThat(battle.nextUnitId).isEqualTo(5)
        assertThat(battle.nextFeatureId).isEqualTo(1)
        // Bonus de réaction de la mission (tutoriel).
        assertThat(battle.reactionMax[Side.PLAYER]).isEqualTo(RuleConstants.REACTION_POOL_BASE + 3)
        assertThat(battle.reactionMax[Side.ENEMY]).isEqualTo(RuleConstants.REACTION_POOL_BASE - 2)
        assertThat(battle.reactionPoints).isEqualTo(battle.reactionMax)
        assertThat(battle.missionId).isEqualTo("test")
        assertThat(battle.objectives).containsExactly(ObjectiveDef.EliminateAll())
    }

    @Test
    fun `mission ne deploie que squadSize unites et respecte l'ordre du roster`() {
        val mission = syntheticMission(
            deployment = listOf(Cell(0, 2), Cell(0, 3), Cell(0, 4)),
            squadSize = 2,
        )
        val roster = listOf(
            RosterUnit(id = 0, archetypeId = "legionnaire"),
            RosterUnit(id = 1, archetypeId = "sapeur"),
            RosterUnit(id = 2, archetypeId = "eclaireur"),
        )
        val battle = BattleFactory.mission(catalog, roster, mission)
        val players = battle.units.values.filter { it.side == Side.PLAYER }.sortedBy { it.id }
        assertThat(players).hasSize(2)
        assertThat(players.map { it.archetypeId }).containsExactly("legionnaire", "sapeur")
        assertThat(players.map { it.tags }).anySatisfy { assertThat(it).contains("roster:0") }
        assertThat(players.map { it.tags }).noneSatisfy { assertThat(it).contains("roster:2") }
        assertThat(battle.units.values.map { it.pos }).doesNotContain(mission.playerDeployment[2].toHex())
    }

    @Test
    fun `l'ouverture de manche depend de la somme d'initiative et les egalites vont au joueur`() {
        // Légionnaire (5) contre grunt (5) : égalité → le joueur ouvre.
        val tieMission = syntheticMission(
            deployment = listOf(Cell(0, 3)),
            squadSize = 1,
            enemies = listOf(UnitPlacement("xylar_grunt", Cell(8, 3))),
        )
        val tie = BattleFactory.mission(catalog, listOf(RosterUnit(0, "legionnaire")), tieMission)
        assertThat(tie.firstSide).isEqualTo(Side.PLAYER)
        assertThat(tie.activeSide).isEqualTo(Side.PLAYER)

        // Sapeur (4) contre grunt (5) : l'ennemi ouvre.
        val enemyOpens = BattleFactory.mission(catalog, listOf(RosterUnit(0, "sapeur")), tieMission)
        assertThat(enemyOpens.firstSide).isEqualTo(Side.ENEMY)
        assertThat(enemyOpens.activeSide).isEqualTo(Side.ENEMY)

        // Éclaireur (7) + légionnaire (5) contre traqueur (8) : le joueur ouvre (12 > 8).
        val duoMission = tieMission.copy(
            playerDeployment = listOf(Cell(0, 3), Cell(0, 5)),
            squadSize = 2,
            enemies = listOf(UnitPlacement("xylar_traqueur", Cell(8, 3))),
        )
        val playerOpens = BattleFactory.mission(
            catalog,
            listOf(RosterUnit(0, "eclaireur"), RosterUnit(1, "legionnaire")),
            duoMission,
        )
        assertThat(playerOpens.firstSide).isEqualTo(Side.PLAYER)
        // Briseur (3) + sapeur (4) contre traqueur (8) : l'ennemi ouvre (8 > 7).
        val enemyDuo = BattleFactory.mission(
            catalog,
            listOf(RosterUnit(0, "briseur"), RosterUnit(1, "sapeur")),
            duoMission,
        )
        assertThat(enemyDuo.firstSide).isEqualTo(Side.ENEMY)
    }

    @Test
    fun `mission applique retouches de terrain, elements et degage les cases de deploiement`() {
        val objectives = listOf(ObjectiveDef.Survive(rounds = 3))
        val voidCell = Cell(4, 3)
        val explosiveCell = Cell(4, 2)
        val beaconCell = Cell(6, 5)
        val mission = syntheticMission(
            objectives = objectives,
            terrain = listOf(TerrainPlacement(voidCell, TerrainType.VOID)),
            features = listOf(
                FeaturePlacement(explosiveCell, Explosive(id = 5, tag = "caisse")),
                // Une balise posée sur une case de déploiement est retirée pour laisser la place à l'unité.
                FeaturePlacement(Cell(0, 5), Beacon(id = 8, tag = "relais")),
                FeaturePlacement(beaconCell, Beacon(id = 7, tag = "repere")),
            ),
        )
        val battle = BattleFactory.mission(catalog, starterRoster(), mission)
        assertThat(battle.objectives).isEqualTo(objectives)
        // Retouche de terrain respectée.
        assertThat(battle.battlefield.tile(voidCell.toHex())!!.terrain).isEqualTo(TerrainType.VOID)
        // Éléments posés avec leur identifiant et leur tag.
        val explosive = battle.battlefield.tile(explosiveCell.toHex())!!.feature
        assertThat(explosive).isInstanceOf(Explosive::class.java)
        assertThat(explosive!!.id).isEqualTo(5)
        assertThat(explosive.tag).isEqualTo("caisse")
        val beacon = battle.battlefield.tile(beaconCell.toHex())!!.feature
        assertThat(beacon).isInstanceOf(Beacon::class.java)
        assertThat(beacon!!.id).isEqualTo(7)
        assertThat(beacon.tag).isEqualTo("repere")
        // La case de déploiement occupée par une balise a été dégagée.
        val deploymentTile = battle.battlefield.tile(Cell(0, 5).toHex())!!
        assertThat(deploymentTile.feature).isNull()
        // L'identifiant d'élément suivant dépasse le plus grand identifiant posé (7), la balise 8 ayant été retirée.
        assertThat(battle.nextFeatureId).isEqualTo(8)
        // Les unités ne se tiennent jamais sur un élément ou un terrain infranchissable.
        battle.units.values.forEach { unit ->
            val tile = battle.battlefield.tile(unit.pos)!!
            assertThat(tile.feature).isNull()
            assertThat(tile.terrain).isNotIn(TerrainType.CRYSTAL, TerrainType.BLOCK, TerrainType.VOID)
        }
        // Une unité déployée sur une case rendue infranchissable par une retouche est dégagée.
        val blocked = syntheticMission(
            terrain = listOf(TerrainPlacement(Cell(0, 3), TerrainType.CRYSTAL)),
        )
        val blockedBattle = BattleFactory.mission(catalog, starterRoster(), blocked)
        assertThat(blockedBattle.battlefield.tile(Cell(0, 3).toHex())!!.terrain).isEqualTo(TerrainType.PLAIN)
        assertThat(blockedBattle.battlefield.tile(Cell(0, 5).toHex())!!.terrain)
            .isNotIn(TerrainType.CRYSTAL, TerrainType.BLOCK, TerrainType.VOID)
        // Un élément posé sur une case bloquante est posé sur du régolithe.
        val featureOnBlock = syntheticMission(
            terrain = listOf(TerrainPlacement(explosiveCell, TerrainType.CRYSTAL)),
            features = listOf(FeaturePlacement(explosiveCell, Explosive(id = 1))),
        )
        val featureOnBlockBattle = BattleFactory.mission(catalog, starterRoster(), featureOnBlock)
        val tile = featureOnBlockBattle.battlefield.tile(explosiveCell.toHex())!!
        assertThat(tile.terrain).isEqualTo(TerrainType.PLAIN)
        assertThat(tile.feature?.id).isEqualTo(1)
        assertThat(tile.elevation).isZero()
        // Une mission dont le déploiement sort de la carte est refusée.
        val outOfBounds = syntheticMission(deployment = listOf(Cell(0, 3), Cell(30, 3)))
        assertThatThrownBy { BattleFactory.mission(catalog, starterRoster(), outOfBounds) }
            .isInstanceOf(IllegalArgumentException::class.java)
        // Deux unités sur la même case : refusé.
        val collision = syntheticMission(
            enemies = listOf(UnitPlacement("xylar_grunt", Cell(7, 3)), UnitPlacement("xylar_grunt", Cell(7, 3))),
        )
        assertThatThrownBy { BattleFactory.mission(catalog, starterRoster(), collision) }
            .isInstanceOf(IllegalArgumentException::class.java)
        // Un ennemi placé sur une case de déploiement du joueur : refusé.
        val overlap = syntheticMission(enemies = listOf(UnitPlacement("xylar_grunt", Cell(0, 3))))
        assertThatThrownBy { BattleFactory.mission(catalog, starterRoster(), overlap) }
            .isInstanceOf(IllegalArgumentException::class.java)
        // Un ennemi hors carte : refusé.
        val outside = syntheticMission(enemies = listOf(UnitPlacement("xylar_grunt", Cell(9, 3))))
        assertThatThrownBy { BattleFactory.mission(catalog, starterRoster(), outside) }
            .isInstanceOf(IllegalArgumentException::class.java)
    }

    // --- resolveRosterUnit() et resolveArchetype() -------------------------------------------------

    @Test
    fun `resolveArchetype applique les statistiques de base de l'archetype`() {
        catalog.archetypes.values.forEach { archetype ->
            val unit = BattleFactory.resolveArchetype(catalog, archetype.id, id = 3, side = Side.ENEMY, pos = pos1)
            assertThat(unit.id).isEqualTo(3)
            assertThat(unit.archetypeId).isEqualTo(archetype.id)
            assertThat(unit.faction).isEqualTo(archetype.faction)
            assertThat(unit.side).isEqualTo(Side.ENEMY)
            assertThat(unit.pos).isEqualTo(pos1)
            assertThat(unit.hp).isEqualTo(archetype.maxHp)
            assertThat(unit.maxHp).isEqualTo(archetype.maxHp)
            assertThat(unit.armor).isEqualTo(archetype.armor)
            assertThat(unit.move).isEqualTo(archetype.move)
            assertThat(unit.sight).isEqualTo(archetype.sight)
            assertThat(unit.initiative).isEqualTo(archetype.initiative)
            assertThat(unit.reactionMax).isEqualTo(archetype.reactionMax)
            assertThat(unit.maxShield).isEqualTo(archetype.shield)
            assertThat(unit.shield).isEqualTo(archetype.shield)
            assertThat(unit.shieldRegen).isEqualTo(archetype.shieldRegen)
            assertThat(unit.maxPa).isEqualTo(archetype.maxPa)
            assertThat(unit.pa).isZero()
            assertThat(unit.weapon.id).isEqualTo(archetype.weapon.id)
            assertThat(unit.weapon.power).isEqualTo(archetype.weapon.power)
            assertThat(unit.weapon.minRange).isEqualTo(archetype.weapon.minRange)
            assertThat(unit.weapon.maxRange).isEqualTo(archetype.weapon.maxRange)
            assertThat(unit.weapon.kind).isEqualTo(archetype.weapon.kind)
            assertThat(unit.weapon.traits).isEqualTo(archetype.weapon.traits)
            assertThat(unit.abilityIds).containsExactlyElementsOf(archetype.abilityIds)
            assertThat(unit.traits).containsExactlyInAnyOrderElementsOf(archetype.traits)
            assertThat(unit.tags).containsExactly("arch:${archetype.id}")
            assertThat(unit.customName).isNull()
            assertThat(unit.activated).isFalse()
            assertThat(unit.statuses).isEmpty()
            assertThat(unit.reactionCostMods).isEmpty()
            assertThat(unit.reactionPowerBonus).isEmpty()
        }
    }

    @Test
    fun `resolveArchetype conserve les tags fournis et le nom personnalise`() {
        val unit = BattleFactory.resolveArchetype(
            catalog = catalog,
            archetypeId = "registre_monolithe",
            id = 7,
            side = Side.ENEMY,
            pos = pos0,
            tags = setOf("boss", "coeur"),
            customName = "Gardien",
        )
        assertThat(unit.tags).containsExactlyInAnyOrder("boss", "coeur", "arch:registre_monolithe")
        assertThat(unit.customName).isEqualTo("Gardien")
        assertThat(unit.hp).isEqualTo(20)
        assertThat(unit.maxShield).isEqualTo(8)
        assertThat(unit.shield).isEqualTo(8)
        assertThat(unit.abilityIds).containsExactlyInAnyOrder("energy_barrier", "jam_pulse")
    }

    @Test
    fun `resolveArchetype refuse un archetype inconnu`() {
        assertThatThrownBy {
            BattleFactory.resolveArchetype(catalog, "archetype_inexistant", 1, Side.PLAYER, pos0)
        }.isInstanceOf(IllegalStateException::class.java)
    }

    @Test
    fun `un veteran sans talent ni equipement equivaut a l'archetype nu`() {
        val tags = setOf("roster:0", "chef")
        catalog.archetypes.keys.forEach { archetypeId ->
            val fromRoster = BattleFactory.resolveRosterUnit(
                catalog, RosterUnit(id = 0, archetypeId = archetypeId), id = 5, side = Side.PLAYER, pos = pos0, tags = tags,
            )
            val fromArchetype = BattleFactory.resolveArchetype(
                catalog, archetypeId, id = 5, side = Side.PLAYER, pos = pos0, tags = tags,
            )
            assertThat(fromRoster).describedAs(archetypeId).isEqualTo(fromArchetype)
        }
    }

    @Test
    fun `resolveRosterUnit applique les talents choisis et ignore les inconnus`() {
        // Talent de palier 1 : +1 puissance d'arme.
        val boosted = BattleFactory.resolveRosterUnit(
            catalog, RosterUnit(0, "legionnaire", talents = listOf("legionnaire.s1")), 1, Side.PLAYER, pos0,
        )
        assertThat(boosted.weapon.power).isEqualTo(5)
        assertThat(boosted.weapon.maxRange).isEqualTo(5)
        assertThat(boosted.maxHp).isEqualTo(10)
        assertThat(boosted.tags).containsExactly("arch:legionnaire")

        // Talent de palier 1 : bouclier 3, régénération 1.
        val shielded = BattleFactory.resolveRosterUnit(
            catalog, RosterUnit(0, "legionnaire", talents = listOf("legionnaire.s2")), 1, Side.PLAYER, pos0,
        )
        assertThat(shielded.maxShield).isEqualTo(3)
        assertThat(shielded.shield).isEqualTo(3)
        assertThat(shielded.shieldRegen).isEqualTo(1)

        // Talent de palier 2 : octroi d'aptitude.
        val marked = BattleFactory.resolveRosterUnit(
            catalog, RosterUnit(0, "legionnaire", talents = listOf("legionnaire.t2")), 1, Side.PLAYER, pos0,
        )
        assertThat(marked.abilityIds).containsExactlyInAnyOrder("suppression_salvo", "mark_target")

        // Talent de palier 2 : modificateurs de réaction.
        val overwatch = BattleFactory.resolveRosterUnit(
            catalog, RosterUnit(0, "legionnaire", talents = listOf("legionnaire.t1")), 1, Side.PLAYER, pos0,
        )
        assertThat(overwatch.reactionCostMods).containsEntry(ReactionType.OVERWATCH, -1)
        assertThat(overwatch.reactionPowerBonus).containsEntry(
            ReactionType.OVERWATCH, 1,
        )

        // Talent de palier 3 : +4 PV, +1 armure.
        val veteran = BattleFactory.resolveRosterUnit(
            catalog, RosterUnit(0, "legionnaire", talents = listOf("legionnaire.v1")), 1, Side.PLAYER, pos0,
        )
        assertThat(veteran.maxHp).isEqualTo(14)
        assertThat(veteran.hp).isEqualTo(14)
        assertThat(veteran.armor).isEqualTo(2)

        // Talent de palier 3 : +1 dégât, +1 portée.
        val salvo = BattleFactory.resolveRosterUnit(
            catalog, RosterUnit(0, "legionnaire", talents = listOf("legionnaire.v2")), 1, Side.PLAYER, pos0,
        )
        assertThat(salvo.weapon.power).isEqualTo(5)
        assertThat(salvo.weapon.maxRange).isEqualTo(6)

        // Talents inconnus ou d'un autre archétype : ignorés.
        val unknown = BattleFactory.resolveRosterUnit(
            catalog,
            RosterUnit(0, "legionnaire", talents = listOf("inexistant.s1", "briseur.v1", "legionnaire.s1")),
            1, Side.PLAYER, pos0,
        )
        assertThat(unknown.weapon.power).isEqualTo(5)
        assertThat(unknown.maxHp).isEqualTo(10)
        assertThat(unknown.armor).isEqualTo(1)

        // Cumul de plusieurs talents (paliers différents).
        val stacked = BattleFactory.resolveRosterUnit(
            catalog,
            RosterUnit(0, "legionnaire", talents = listOf("legionnaire.s1", "legionnaire.v2")),
            1, Side.PLAYER, pos0,
        )
        assertThat(stacked.weapon.power).isEqualTo(6)
        assertThat(stacked.weapon.maxRange).isEqualTo(6)

        // Aptitude octroyée déjà connue : pas de doublon.
        val sapeur = BattleFactory.resolveRosterUnit(
            catalog,
            RosterUnit(0, "sapeur", talents = listOf("sapeur.t1")),
            1, Side.PLAYER, pos0,
        )
        assertThat(sapeur.abilityIds).containsExactlyInAnyOrder("sentinel_turret", "repair_nanites", "shield_projection")
    }

    @Test
    fun `resolveRosterUnit cumule les paliers d'equipement de 1 au palier atteint`() {
        // Arme : palier 2 → +1 puis palier 3 → +1 dégât et +1 portée (cumul : +2 dégâts, +1 portée).
        fun legionnaireAt(slot: EquipSlot, tier: Int, talents: List<String> = emptyList()) = BattleFactory.resolveRosterUnit(
            catalog,
            RosterUnit(0, "legionnaire", talents = talents, equip = mapOf(slot.name to tier)),
            1, Side.PLAYER, pos0,
        )
        val weapon2 = legionnaireAt(EquipSlot.WEAPON, 2)
        assertThat(weapon2.weapon.power).isEqualTo(5)
        assertThat(weapon2.weapon.maxRange).isEqualTo(5)
        val weapon3 = legionnaireAt(EquipSlot.WEAPON, 3)
        assertThat(weapon3.weapon.power).isEqualTo(6)
        assertThat(weapon3.weapon.maxRange).isEqualTo(6)

        // Armure : palier 2 → +3 PV puis palier 3 → +3 PV et +1 armure.
        val armor2 = legionnaireAt(EquipSlot.ARMOR, 2)
        assertThat(armor2.maxHp).isEqualTo(13)
        assertThat(armor2.hp).isEqualTo(13)
        assertThat(armor2.armor).isEqualTo(1)
        val armor3 = legionnaireAt(EquipSlot.ARMOR, 3)
        assertThat(armor3.maxHp).isEqualTo(16)
        assertThat(armor3.hp).isEqualTo(16)
        assertThat(armor3.armor).isEqualTo(2)

        // Module : palier 2 → +1 réactivité puis palier 3 → +1 initiative.
        val module2 = legionnaireAt(EquipSlot.MODULE, 2)
        assertThat(module2.reactionMax).isEqualTo(2)
        assertThat(module2.initiative).isEqualTo(5)
        val module3 = legionnaireAt(EquipSlot.MODULE, 3)
        assertThat(module3.reactionMax).isEqualTo(2)
        assertThat(module3.initiative).isEqualTo(6)

        // Palier 1 ou valeur hors bornes : borné à 1..3.
        val base = legionnaireAt(EquipSlot.WEAPON, 1)
        assertThat(base).isEqualTo(BattleFactory.resolveArchetype(catalog, "legionnaire", 1, Side.PLAYER, pos0))
        assertThat(legionnaireAt(EquipSlot.WEAPON, 0)).isEqualTo(base)
        assertThat(legionnaireAt(EquipSlot.WEAPON, 9)).isEqualTo(weapon3)

        // Cumul équipement + talents : arme 2 et talent s1 → +2 dégâts au total.
        val combined = legionnaireAt(EquipSlot.WEAPON, 2, talents = listOf("legionnaire.s1"))
        assertThat(combined.weapon.power).isEqualTo(6)
        assertThat(combined.weapon.maxRange).isEqualTo(5)

        // Les trois emplacements se cumulent indépendamment.
        val full = BattleFactory.resolveRosterUnit(
            catalog,
            RosterUnit(
                0, "legionnaire",
                talents = listOf("legionnaire.s1", "legionnaire.s2", "legionnaire.v1"),
                equip = mapOf(EquipSlot.WEAPON.name to 3, EquipSlot.ARMOR.name to 3, EquipSlot.MODULE.name to 3),
            ),
            1, Side.PLAYER, pos0,
        )
        // PV : 10 + 3 (armure 2) + 3 (armure 3) + 4 (v1) = 20 ; armure : 1 + 1 + 1 = 3.
        assertThat(full.maxHp).isEqualTo(20)
        assertThat(full.armor).isEqualTo(3)
        // Arme : 4 + 1 (arme 2) + 1 (arme 3) + 1 (s1) = 7 ; portée : 5 + 1 = 6.
        assertThat(full.weapon.power).isEqualTo(7)
        assertThat(full.weapon.maxRange).isEqualTo(6)
        // Bouclier : 3 (s2) ; régénération 1 ; réactivité 1 + 1 (module 2) = 2 ; initiative 5 + 1 (module 3) = 6.
        assertThat(full.maxShield).isEqualTo(3)
        assertThat(full.shieldRegen).isEqualTo(1)
        assertThat(full.reactionMax).isEqualTo(2)
        assertThat(full.initiative).isEqualTo(6)
    }

    @Test
    fun `resolveRosterUnit applique les talents et equipements des autres factions`() {
        // Reine Xylar : talents et équipement propres à son archétype.
        val reine = catalog.archetype("xylar_reine")
        val talent = reine.talents.first { it.tier == 1 }
        // Effets du talent choisi, pour calculer les statistiques attendues sans les coder en dur.
        val talentEffects = talent.effects
        fun statDelta(stat: StatType): Int =
            talentEffects.filterIsInstance<UnitEffect.Stat>().filter { it.stat == stat }.sumOf { it.delta }
        val talentWeaponDelta = talentEffects.filterIsInstance<UnitEffect.WeaponPower>().sumOf { it.delta }
        val plain = BattleFactory.resolveRosterUnit(catalog, RosterUnit(0, "xylar_reine"), 1, Side.ENEMY, pos0)
        val upgraded = BattleFactory.resolveRosterUnit(
            catalog,
            RosterUnit(
                0, "xylar_reine",
                talents = listOf(talent.id),
                equip = mapOf(EquipSlot.ARMOR.name to 3, EquipSlot.WEAPON.name to 2),
            ),
            1, Side.ENEMY, pos0,
        )
        assertThat(plain.maxHp).isEqualTo(22)
        assertThat(upgraded.maxHp).isEqualTo(plain.maxHp + 6 + statDelta(StatType.MAX_HP))
        assertThat(upgraded.armor).isEqualTo(plain.armor + 1 + statDelta(StatType.ARMOR))
        assertThat(upgraded.weapon.power).isEqualTo(plain.weapon.power + 1 + talentWeaponDelta)
        // Sans talent, l'équipement seul s'applique : l'armure palier 3 donne +6 PV et +1 armure.
        val equippedOnly = BattleFactory.resolveRosterUnit(
            catalog,
            RosterUnit(0, "xylar_reine", equip = mapOf(EquipSlot.ARMOR.name to 3, EquipSlot.WEAPON.name to 2)),
            1, Side.ENEMY, pos0,
        )
        assertThat(equippedOnly.maxHp).isEqualTo(28)
        assertThat(equippedOnly.armor).isEqualTo(2)
        assertThat(equippedOnly.weapon.power).isEqualTo(6)

        // Un vétéran du Registre avec nom et équipement de base reste valide.
        val sentinelle = BattleFactory.resolveRosterUnit(
            catalog, RosterUnit(0, "registre_sentinelle", name = "OR-7"), 2, Side.PLAYER, pos1,
        )
        assertThat(sentinelle.customName).isEqualTo("OR-7")
        assertThat(sentinelle.maxShield).isEqualTo(6)
        assertThat(sentinelle.shield).isEqualTo(6)

        // L'essaim (sans talent ni équipement) se résout comme l'archétype nu.
        val essaim = BattleFactory.resolveRosterUnit(catalog, RosterUnit(0, "xylar_essaim"), 9, Side.ENEMY, pos1)
        assertThat(essaim).isEqualTo(BattleFactory.resolveArchetype(catalog, "xylar_essaim", 9, Side.ENEMY, pos1))
    }

    @Test
    fun `resolveRosterUnit refuse un archetype inconnu`() {
        assertThatThrownBy {
            BattleFactory.resolveRosterUnit(catalog, RosterUnit(0, "archetype_inexistant"), 1, Side.PLAYER, pos0)
        }.isInstanceOf(IllegalStateException::class.java)
    }

    // --- skirmish() --------------------------------------------------------------------------------

    @Test
    fun `skirmish construit une escarmouche equilibree pour toutes les factions`() {
        val factions = Faction.entries
        factions.forEach { playerFaction ->
            factions.forEach { enemyFaction ->
                val config = SkirmishConfig(playerFaction, enemyFaction, AiDifficulty.entries.first(), seed = 100L)
                val battle = BattleFactory.skirmish(catalog, config)
                val label = "$playerFaction vs $enemyFaction"
                assertThat(battle.missionId).describedAs(label).isNull()
                assertThat(battle.round).isEqualTo(1)
                assertThat(battle.activeUnitId).isNull()
                assertThat(battle.pending).isNull()
                assertThat(battle.outcome).isNull()
                assertThat(battle.stats).isEmpty()
                assertThat(battle.completedObjectives).isEmpty()
                assertThat(battle.objectives).containsExactly(ObjectiveDef.EliminateAll())
                assertThat(battle.battlefield.width).isEqualTo(11)
                assertThat(battle.battlefield.height).isEqualTo(9)
                assertThat(battle.battlefield.tiles).hasSize(99)
                val players = battle.units.values.filter { it.side == Side.PLAYER }.sortedBy { it.id }
                val enemies = battle.units.values.filter { it.side == Side.ENEMY }.sortedBy { it.id }
                assertThat(players).describedAs(label).hasSize(4)
                assertThat(enemies).describedAs(label).hasSize(4)
                assertThat(players.map { it.id }).containsExactly(1, 2, 3, 4)
                assertThat(enemies.map { it.id }).containsExactly(5, 6, 7, 8)
                assertThat(battle.nextUnitId).isEqualTo(9)
                assertThat(battle.nextFeatureId).isEqualTo(1)
                // Toutes les unités sont standard, non boss, de la bonne faction.
                (players + enemies).forEach { unit ->
                    val archetype = catalog.archetype(unit.archetypeId)
                    assertThat(archetype.standard).describedAs(label).isTrue()
                    assertThat(archetype.boss).describedAs(label).isFalse()
                    assertThat(unit.hp).isEqualTo(archetype.maxHp)
                    assertThat(unit.tags).containsExactly("arch:${archetype.id}")
                }
                players.forEach { assertThat(it.faction).describedAs(label).isEqualTo(playerFaction) }
                enemies.forEach { assertThat(it.faction).describedAs(label).isEqualTo(enemyFaction) }
                // Positions distinctes, sur des cases traversables et sans élément.
                val positions = battle.units.values.map { it.pos }
                assertThat(positions.toSet()).hasSize(8)
                positions.forEach { hex ->
                    assertThat(battle.battlefield.contains(hex)).isTrue()
                    val tile = battle.battlefield.tile(hex)!!
                    assertThat(tile.terrain).isNotIn(TerrainType.CRYSTAL, TerrainType.BLOCK, TerrainType.VOID)
                    assertThat(tile.feature).isNull()
                }
                // Réserves de réaction symétriques.
                for (side in Side.entries) {
                    assertThat(battle.reactionMax[side]).isEqualTo(RuleConstants.REACTION_POOL_BASE)
                    assertThat(battle.reactionPoints[side]).isEqualTo(RuleConstants.REACTION_POOL_BASE)
                }
                // Ouverture de manche par l'initiative.
                val playerInit = players.sumOf { it.initiative }
                val enemyInit = enemies.sumOf { it.initiative }
                assertThat(battle.firstSide).isEqualTo(if (playerInit >= enemyInit) Side.PLAYER else Side.ENEMY)
                assertThat(battle.activeSide).isEqualTo(battle.firstSide)
            }
        }
    }

    @Test
    fun `skirmish est deterministe pour une meme configuration et varie avec la graine`() {
        val config = SkirmishConfig(Faction.CONCORDE, Faction.XYLAR, AiDifficulty.entries.first(), seed = 2024L)
        val first = BattleFactory.skirmish(catalog, config)
        val second = BattleFactory.skirmish(catalog, config.copy())
        assertThat(second).isEqualTo(first)
        val otherSeed = BattleFactory.skirmish(catalog, config.copy(seed = 2025L))
        assertThat(otherSeed.battlefield).isNotEqualTo(first.battlefield)
        assertThat(otherSeed.units.keys).containsExactlyElementsOf(first.units.keys)
        // Les unités déployées restent valides quelle que soit la carte générée.
        assertThat(otherSeed.units.values.map { it.pos }.toSet()).hasSize(8)
    }

    @Test
    fun `skirmish conserve la liste standard et inverse l'ordre en miroir`() {
        val config = SkirmishConfig(Faction.XYLAR, Faction.XYLAR, AiDifficulty.entries.first(), seed = 5L)
        val battle = BattleFactory.skirmish(catalog, config)
        val playerIds = (1..4).map { battle.units.getValue(it).archetypeId }
        val enemyIds = (5..8).map { battle.units.getValue(it).archetypeId }
        assertThat(playerIds).containsExactly("xylar_grunt", "xylar_spondeur", "xylar_traqueur", "xylar_grunt")
        assertThat(enemyIds).containsExactlyElementsOf(playerIds.reversed())
        // La reine et l'essaim n'apparaissent jamais en escarmouche.
        assertThat(battle.units.values.map { it.archetypeId })
            .doesNotContain("xylar_reine", "xylar_essaim", "registre_monolithe")
    }

    @Test
    fun `les constantes de tags sont exposees`() {
        assertThat(BattleFactory.ROSTER_TAG_PREFIX).isEqualTo("roster:")
        assertThat(BattleFactory.CHIEF_TAG).isEqualTo("chef")
        assertThat(BattleFactory.ARCHETYPE_TAG_PREFIX).isEqualTo("arch:")
    }

    @Test
    fun `les effets d'equipement de reference correspondent au catalogue`() {
        // Garde-fou : le palier 2 du module accorde bien ReactionMax +1 et le palier 3 Initiative +1.
        val module = catalog.archetype("legionnaire").equipPaths.first { it.slot == EquipSlot.MODULE }
        assertThat(module.tiers[1].bonuses).contains(UnitEffect.Stat(StatType.REACTION_MAX, 1))
        assertThat(module.tiers[2].bonuses).contains(UnitEffect.Stat(StatType.INITIATIVE, 1))
        val unit = BattleFactory.resolveRosterUnit(
            catalog,
            RosterUnit(0, "legionnaire", equip = mapOf(EquipSlot.MODULE.name to 3)),
            1, Side.PLAYER, pos0,
        )
        assertThat(unit.reactionMax).isEqualTo(2)
        assertThat(unit.initiative).isEqualTo(6)
    }
}
