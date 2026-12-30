package io.github.superjojo79.initiative.engine.battle

import io.github.superjojo79.initiative.engine.ai.AiDifficulty
import io.github.superjojo79.initiative.engine.campaign.RosterUnit
import io.github.superjojo79.initiative.engine.catalog.ArchetypeDef
import io.github.superjojo79.initiative.engine.catalog.Catalog
import io.github.superjojo79.initiative.engine.catalog.Cell
import io.github.superjojo79.initiative.engine.catalog.EquipSlot
import io.github.superjojo79.initiative.engine.catalog.FeaturePlacement
import io.github.superjojo79.initiative.engine.catalog.MapGenerator
import io.github.superjojo79.initiative.engine.catalog.MapTheme
import io.github.superjojo79.initiative.engine.catalog.MissionDef
import io.github.superjojo79.initiative.engine.catalog.StatType
import io.github.superjojo79.initiative.engine.catalog.TalentDef
import io.github.superjojo79.initiative.engine.catalog.UnitEffect
import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.engine.model.Battlefield
import io.github.superjojo79.initiative.engine.model.Faction
import io.github.superjojo79.initiative.engine.model.Hex
import io.github.superjojo79.initiative.engine.model.ObjectiveDef
import io.github.superjojo79.initiative.engine.model.ReactionType
import io.github.superjojo79.initiative.engine.model.RuleConstants
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.model.TerrainType
import io.github.superjojo79.initiative.engine.model.Tile
import io.github.superjojo79.initiative.engine.model.UnitState
import io.github.superjojo79.initiative.engine.model.UnitTrait
import io.github.superjojo79.initiative.engine.model.Weapon

/** Paramètres d'une partie d'escarmouche (hors campagne). */
data class SkirmishConfig(
    val playerFaction: Faction,
    val enemyFaction: Faction,
    val difficulty: AiDifficulty,
    val seed: Long,
)

/**
 * Fabrique d'états de bataille initiaux : missions de campagne, escarmouches et résolution des unités
 * (archétype nu, ou vétéran de campagne enrichi de ses talents et de son équipement).
 *
 * Ne dépend pas de `rules` : la création d'un état initial n'applique aucune règle.
 */
object BattleFactory {

    /** Nombre d'unités déployées par camp en escarmouche. */
    private const val SKIRMISH_SQUAD_SIZE: Int = 4

    /** Dimensions de la carte d'escarmouche. */
    private const val SKIRMISH_WIDTH: Int = 11
    private const val SKIRMISH_HEIGHT: Int = 9

    /** Terrain impossible à fouler pour une unité déployée (hormis pont actif). */
    private val BLOCKING_TERRAINS: Set<TerrainType> =
        setOf(TerrainType.CRYSTAL, TerrainType.BLOCK, TerrainType.VOID)

    /** Tag porté par tout vétéran de campagne déployé, préfixé par son identifiant de roster. */
    const val ROSTER_TAG_PREFIX: String = "roster:"

    /** Tag du chef d'escouade (première unité déployée). */
    const val CHIEF_TAG: String = "chef"

    /** Préfixe du tag d'archétype posé sur chaque unité (utilisé par l'objectif `KillArchetype`). */
    const val ARCHETYPE_TAG_PREFIX: String = "arch:"

    /**
     * État initial d'une mission : terrain généré par [MapGenerator] à partir de `mission.seed`, retouches de
     * terrain et éléments de la mission, puis placement des unités.
     *
     * [roster] est l'escouade ordonnée (typiquement `CampaignRules.squadUnits(state)`) : au plus
     * `mission.squadSize` unités sont déployées, la i-ème sur `mission.playerDeployment[i]`. La première reçoit
     * le tag `"chef"`, toutes reçoivent `"roster:<id>"` et `"arch:<archetypeId>"`.
     */
    fun mission(catalog: Catalog, roster: List<RosterUnit>, mission: MissionDef): BattleState {
        val deployCount = minOf(roster.size, mission.squadSize)
        require(deployCount >= 0 && mission.playerDeployment.size >= deployCount) {
            "Déploiement insuffisant pour la mission ${mission.id}"
        }

        var battlefield = MapGenerator.generate(mission.seed, mission.width, mission.height, mission.theme)

        // Retouches de terrain (après génération).
        mission.terrain.forEach { placement ->
            val hex = placement.cell.toHex()
            require(battlefield.contains(hex)) { "Retouche hors carte (${placement.cell}) dans ${mission.id}" }
            battlefield = battlefield.updateTile(hex) { tile ->
                tile.copy(terrain = placement.terrain, elevation = placement.elevation.coerceIn(0, 1))
            }
        }

        // Éléments de la mission (identifiants uniques garantis par le catalogue).
        mission.features.forEach { placement ->
            battlefield = battlefield.placeFeature(placement, mission.id)
        }

        // Déploiement : les cases des unités sont toujours dégagées (ni obstacle, ni élément, ni vide).
        val playerCells = (0 until deployCount).map { mission.playerDeployment[it] }
        val enemyCells = mission.enemies.map { it.cell }
        (playerCells + enemyCells).forEach { cell ->
            val hex = cell.toHex()
            require(battlefield.contains(hex)) { "Déploiement hors carte ($cell) dans ${mission.id}" }
            battlefield = battlefield.clearForUnit(hex)
        }

        val units = LinkedHashMap<Int, UnitState>()
        for (i in 0 until deployCount) {
            val veteran = roster[i]
            val pos = mission.playerDeployment[i].toHex()
            val tags = buildSet {
                add("$ROSTER_TAG_PREFIX${veteran.id}")
                if (i == 0) add(CHIEF_TAG)
            }
            val unit = resolveRosterUnit(catalog, veteran, i + 1, Side.PLAYER, pos, tags)
            require(units.put(unit.id, unit) == null) { "Identifiant d'unité en double : ${unit.id}" }
        }
        mission.enemies.forEachIndexed { index, placement ->
            val id = deployCount + index + 1
            val unit = resolveArchetype(
                catalog = catalog,
                archetypeId = placement.archetypeId,
                id = id,
                side = Side.ENEMY,
                pos = placement.cell.toHex(),
                tags = placement.tags,
            )
            require(units.put(unit.id, unit) == null) { "Identifiant d'unité en double : $id" }
        }
        val occupied = units.values.map { it.pos }
        require(occupied.toSet().size == occupied.size) { "Deux unités partagent la même case dans ${mission.id}" }

        val playerBonus = mission.reactionBonus[Side.PLAYER] ?: 0
        val enemyBonus = mission.reactionBonus[Side.ENEMY] ?: 0
        val reactionMax = mapOf(
            Side.PLAYER to (RuleConstants.REACTION_POOL_BASE + playerBonus).coerceAtLeast(0),
            Side.ENEMY to (RuleConstants.REACTION_POOL_BASE + enemyBonus).coerceAtLeast(0),
        )

        val nextFeatureId = (battlefield.tiles.values.mapNotNull { it.feature?.id }.maxOrNull() ?: 0) + 1

        return initialState(
            battlefield = battlefield,
            units = units,
            nextUnitId = (units.keys.maxOrNull() ?: 0) + 1,
            nextFeatureId = nextFeatureId,
            reactionMax = reactionMax,
            objectives = mission.objectives,
            missionId = mission.id,
        )
    }

    /**
     * État initial d'une escarmouche : carte générée par [SkirmishConfig.seed], quatre unités standard de
     * chaque faction, équipement de base, objectifs d'élimination, aucune progression.
     */
    fun skirmish(catalog: Catalog, config: SkirmishConfig): BattleState {
        val themes = MapTheme.entries
        val themeIndex = Math.floorMod(
            config.seed xor (config.playerFaction.ordinal * 31L + config.enemyFaction.ordinal),
            themes.size.toLong(),
        ).toInt()
        var battlefield = MapGenerator.generate(config.seed, SKIRMISH_WIDTH, SKIRMISH_HEIGHT, themes[themeIndex])

        // Quatre places de déploiement par camp, symétriques de part et d'autre de la carte.
        val playerCells = listOf(Cell(0, 3), Cell(0, 5), Cell(1, 4), Cell(1, 6))
        val enemyCells = listOf(
            Cell(SKIRMISH_WIDTH - 1, 3),
            Cell(SKIRMISH_WIDTH - 1, 5),
            Cell(SKIRMISH_WIDTH - 2, 4),
            Cell(SKIRMISH_WIDTH - 2, 6),
        )
        (playerCells + enemyCells).forEach { cell -> battlefield = battlefield.clearForUnit(cell.toHex()) }

        val playerLineup = standardLineup(catalog, config.playerFaction)
        val enemyBase = standardLineup(catalog, config.enemyFaction)
        // Miroir : l'adversaire joue la même liste dans l'ordre inverse pour éviter un face-à-face identique.
        val enemyLineup = if (config.playerFaction == config.enemyFaction) enemyBase.reversed() else enemyBase

        val units = LinkedHashMap<Int, UnitState>()
        playerLineup.forEachIndexed { index, archetype ->
            val unit = resolveArchetype(
                catalog = catalog,
                archetypeId = archetype.id,
                id = index + 1,
                side = Side.PLAYER,
                pos = playerCells[index].toHex(),
            )
            units[unit.id] = unit
        }
        enemyLineup.forEachIndexed { index, archetype ->
            val unit = resolveArchetype(
                catalog = catalog,
                archetypeId = archetype.id,
                id = SKIRMISH_SQUAD_SIZE + index + 1,
                side = Side.ENEMY,
                pos = enemyCells[index].toHex(),
            )
            units[unit.id] = unit
        }
        val occupied = units.values.map { it.pos }
        require(occupied.toSet().size == occupied.size) { "Déploiement d'escarmouche invalide" }

        val pool = RuleConstants.REACTION_POOL_BASE
        val reactionMax = mapOf(Side.PLAYER to pool, Side.ENEMY to pool)
        val nextFeatureId = (battlefield.tiles.values.mapNotNull { it.feature?.id }.maxOrNull() ?: 0) + 1

        return initialState(
            battlefield = battlefield,
            units = units,
            nextUnitId = (units.keys.maxOrNull() ?: 0) + 1,
            nextFeatureId = nextFeatureId,
            reactionMax = reactionMax,
            objectives = listOf(ObjectiveDef.EliminateAll()),
            missionId = null,
        )
    }

    /**
     * Résout un vétéran de campagne : statistiques de l'archétype, talents choisis (parmi
     * `archetype.talents`) et bonus cumulatifs des paliers d'équipement de 1 au palier atteint, pour chacun
     * des trois emplacements. Les identifiants de talents inconnus sont ignorés.
     */
    fun resolveRosterUnit(
        catalog: Catalog,
        unit: RosterUnit,
        id: Int,
        side: Side,
        pos: Hex,
        tags: Set<String> = emptySet(),
    ): UnitState {
        val archetype = catalog.archetype(unit.archetypeId)
        val effects = ArrayList<UnitEffect>()
        unit.talents.forEach { talentId ->
            val talent: TalentDef? = archetype.talents.firstOrNull { it.id == talentId }
            if (talent != null) effects.addAll(talent.effects)
        }
        EquipSlot.entries.forEach { slot ->
            val path = archetype.equipPaths.firstOrNull { it.slot == slot } ?: return@forEach
            val tier = equipTier(unit, slot).coerceIn(1, path.tiers.size)
            for (index in 0 until tier) {
                effects.addAll(path.tiers[index].bonuses)
            }
        }
        return buildUnit(
            archetype = archetype,
            id = id,
            side = side,
            pos = pos,
            customName = unit.name,
            tags = tags,
            effects = effects,
        )
    }

    /** Résout un archétype nu : statistiques de base du catalogue, sans talent ni équipement. */
    fun resolveArchetype(
        catalog: Catalog,
        archetypeId: String,
        id: Int,
        side: Side,
        pos: Hex,
        tags: Set<String> = emptySet(),
        customName: String? = null,
    ): UnitState = buildUnit(
        archetype = catalog.archetype(archetypeId),
        id = id,
        side = side,
        pos = pos,
        customName = customName,
        tags = tags,
        effects = emptyList(),
    )

    /** Palier d'équipement (1..3) d'une unité pour [slot] ; 1 par défaut. */
    private fun equipTier(unit: RosterUnit, slot: EquipSlot): Int = (unit.equip[slot.name] ?: 1).coerceIn(1, 3)

    /** Construit l'état de bataille initial à partir des unités, réserves et objectifs. */
    private fun initialState(
        battlefield: Battlefield,
        units: Map<Int, UnitState>,
        nextUnitId: Int,
        nextFeatureId: Int,
        reactionMax: Map<Side, Int>,
        objectives: List<ObjectiveDef>,
        missionId: String?,
    ): BattleState {
        val firstSide = if (initiativeTotal(units, Side.PLAYER) >= initiativeTotal(units, Side.ENEMY)) {
            Side.PLAYER
        } else {
            Side.ENEMY
        }
        return BattleState(
            battlefield = battlefield,
            units = units,
            nextUnitId = nextUnitId,
            nextFeatureId = nextFeatureId,
            round = 1,
            firstSide = firstSide,
            activeSide = firstSide,
            activeUnitId = null,
            reactionPoints = reactionMax,
            reactionMax = reactionMax,
            pending = null,
            outcome = null,
            objectives = objectives,
            completedObjectives = emptySet(),
            missionId = missionId,
            stats = emptyMap(),
        )
    }

    /** Somme d'initiative des unités vivantes d'un camp. */
    private fun initiativeTotal(units: Map<Int, UnitState>, side: Side): Int =
        units.values.filter { it.side == side && it.alive }.sumOf { it.initiative }

    /** Liste escarmouche : les archétypes standard de la faction, complétés par cycle jusqu'à 4 unités. */
    private fun standardLineup(catalog: Catalog, faction: Faction): List<ArchetypeDef> {
        val base = catalog.archetypesDe(faction).filter { it.standard && !it.boss }
        require(base.isNotEmpty()) { "Aucun archétype standard pour $faction" }
        return (0 until SKIRMISH_SQUAD_SIZE).map { base[it % base.size] }
    }

    /** Pose un élément sur sa case : terrain explicite, sinon terrain dégagé si la case était bloquante. */
    private fun Battlefield.placeFeature(placement: FeaturePlacement, missionId: String): Battlefield {
        val hex = placement.cell.toHex()
        val current = tile(hex) ?: error("Élément hors carte (${placement.cell}) dans $missionId")
        val terrain = when {
            placement.terrain != null -> placement.terrain
            current.terrain in BLOCKING_TERRAINS || current.terrain == TerrainType.PLASMA -> TerrainType.PLAIN
            else -> current.terrain
        }
        return withTile(hex, Tile(terrain = terrain, elevation = 0, feature = placement.feature))
    }

    /** Déblaie une case de déploiement : terrain bloquant remplacé par du régolithe, élément retiré. */
    private fun Battlefield.clearForUnit(hex: Hex): Battlefield = updateTile(hex) { tile ->
        val terrain = if (tile.terrain in BLOCKING_TERRAINS) TerrainType.PLAIN else tile.terrain
        tile.copy(terrain = terrain, feature = null)
    }

    /** Applique une liste d'effets à un archétype pour produire l'unité de bataille correspondante. */
    private fun buildUnit(
        archetype: ArchetypeDef,
        id: Int,
        side: Side,
        pos: Hex,
        customName: String?,
        tags: Set<String>,
        effects: List<UnitEffect>,
    ): UnitState {
        var maxHp = archetype.maxHp
        var armor = archetype.armor
        var move = archetype.move
        var sight = archetype.sight
        var initiative = archetype.initiative
        var reactionMax = archetype.reactionMax
        var maxShield = archetype.shield
        var shieldRegen = archetype.shieldRegen
        var maxPa = archetype.maxPa
        var weaponPower = archetype.weapon.power
        var weaponRange = archetype.weapon.maxRange

        val abilities = ArrayList<String>(archetype.abilityIds)
        val traits: LinkedHashSet<UnitTrait> = LinkedHashSet(archetype.traits)
        val costMods = LinkedHashMap<ReactionType, Int>()
        val powerBonus = LinkedHashMap<ReactionType, Int>()

        effects.forEach { effect ->
            when (effect) {
                is UnitEffect.Stat -> when (effect.stat) {
                    StatType.MAX_HP -> maxHp += effect.delta
                    StatType.ARMOR -> armor += effect.delta
                    StatType.MOVE -> move += effect.delta
                    StatType.SIGHT -> sight += effect.delta
                    StatType.INITIATIVE -> initiative += effect.delta
                    StatType.REACTION_MAX -> reactionMax += effect.delta
                    StatType.MAX_SHIELD -> maxShield += effect.delta
                    StatType.SHIELD_REGEN -> shieldRegen += effect.delta
                    StatType.MAX_PA -> maxPa += effect.delta
                }
                is UnitEffect.WeaponPower -> weaponPower += effect.delta
                is UnitEffect.WeaponRange -> weaponRange += effect.delta
                is UnitEffect.GrantAbility -> if (effect.abilityId !in abilities) abilities.add(effect.abilityId)
                is UnitEffect.ReactionCost -> costMods[effect.type] = (costMods[effect.type] ?: 0) + effect.delta
                is UnitEffect.ReactionPower -> powerBonus[effect.type] = (powerBonus[effect.type] ?: 0) + effect.delta
                is UnitEffect.GrantTrait -> traits.add(effect.trait)
            }
        }

        val resolvedMaxHp = maxHp.coerceAtLeast(1)
        val resolvedMaxShield = maxShield.coerceAtLeast(0)
        val resolvedShieldRegen = shieldRegen.coerceAtLeast(0)
        val resolvedWeapon = Weapon(
            id = archetype.weapon.id,
            name = archetype.weapon.name,
            kind = archetype.weapon.kind,
            power = weaponPower.coerceAtLeast(0),
            minRange = archetype.weapon.minRange.coerceAtLeast(0),
            maxRange = weaponRange.coerceAtLeast(archetype.weapon.minRange),
            traits = archetype.weapon.traits,
        )
        return UnitState(
            id = id,
            archetypeId = archetype.id,
            customName = customName,
            faction = archetype.faction,
            side = side,
            pos = pos,
            hp = resolvedMaxHp,
            maxHp = resolvedMaxHp,
            armor = armor.coerceAtLeast(0),
            shield = resolvedMaxShield,
            maxShield = resolvedMaxShield,
            shieldRegen = resolvedShieldRegen,
            move = move.coerceAtLeast(0),
            sight = sight.coerceAtLeast(0),
            initiative = initiative,
            maxPa = maxPa.coerceAtLeast(1),
            pa = 0,
            reactionMax = reactionMax.coerceAtLeast(0),
            reactionsUsed = 0,
            activated = false,
            weapon = resolvedWeapon,
            abilityIds = abilities.toList(),
            traits = traits.toSet(),
            statuses = emptyMap(),
            cooldowns = emptyMap(),
            reactionCostMods = costMods.toMap(),
            reactionPowerBonus = powerBonus.toMap(),
            tags = tags + "$ARCHETYPE_TAG_PREFIX${archetype.id}",
        )
    }
}
