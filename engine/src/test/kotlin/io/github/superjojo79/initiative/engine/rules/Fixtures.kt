package io.github.superjojo79.initiative.engine.rules

import io.github.superjojo79.initiative.engine.catalog.AbilityDef
import io.github.superjojo79.initiative.engine.catalog.AbilityKind
import io.github.superjojo79.initiative.engine.catalog.ArchetypeDef
import io.github.superjojo79.initiative.engine.catalog.Catalog
import io.github.superjojo79.initiative.engine.catalog.StatusFilter
import io.github.superjojo79.initiative.engine.catalog.WeaponDef
import io.github.superjojo79.initiative.engine.model.BattleOutcome
import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.engine.model.Battlefield
import io.github.superjojo79.initiative.engine.model.DamageKind
import io.github.superjojo79.initiative.engine.model.Faction
import io.github.superjojo79.initiative.engine.model.Feature
import io.github.superjojo79.initiative.engine.model.Hex
import io.github.superjojo79.initiative.engine.model.ObjectiveDef
import io.github.superjojo79.initiative.engine.model.PendingDecision
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.model.StatusType
import io.github.superjojo79.initiative.engine.model.TerrainType
import io.github.superjojo79.initiative.engine.model.Tile
import io.github.superjojo79.initiative.engine.model.UnitState
import io.github.superjojo79.initiative.engine.model.UnitTrait
import io.github.superjojo79.initiative.engine.model.Weapon
import io.github.superjojo79.initiative.engine.model.WeaponTrait
import io.github.superjojo79.initiative.engine.text.Loc

/** Fabriques locales de fixtures pour les tests du paquet rules (sans dépendre du Catalogue réel). */
internal object Fx {
    fun loc(text: String): Loc = Loc(text, text)

    /** Hexagone de la ligne 0 (voisins directs en q croissant) : `row(0)`..`row(9)`. */
    fun row(q: Int): Hex = Hex(q, 0)

    /** Hexagone désigné par une cellule offset « odd-r ». */
    fun cell(col: Int, row: Int): Hex = Hex.fromOffset(col, row)

    /** Alias de [cell] pour la lisibilité des tests. */
    fun hex(col: Int, row: Int): Hex = Hex.fromOffset(col, row)

    fun weapon(
        id: String = "arme",
        power: Int = 4,
        minRange: Int = 1,
        maxRange: Int = 4,
        traits: Set<WeaponTrait> = emptySet(),
        kind: DamageKind = DamageKind.SHOT,
    ): Weapon = Weapon(id, loc("Arme"), kind, power, minRange, maxRange, traits)

    fun unit(
        id: Int,
        side: Side,
        pos: Hex,
        hp: Int = 10,
        maxHp: Int = hp,
        armor: Int = 0,
        shield: Int = 0,
        maxShield: Int = 0,
        shieldRegen: Int = 0,
        move: Int = 3,
        sight: Int = 4,
        initiative: Int = 5,
        maxPa: Int = 2,
        pa: Int = 0,
        reactionMax: Int = 1,
        reactionsUsed: Int = 0,
        activated: Boolean = false,
        weapon: Weapon = weapon(),
        abilityIds: List<String> = emptyList(),
        traits: Set<UnitTrait> = emptySet(),
        statuses: Map<StatusType, Int> = emptyMap(),
        cooldowns: Map<String, Int> = emptyMap(),
        tags: Set<String> = emptySet(),
        archetypeId: String = "test",
    ): UnitState = UnitState(
        id = id,
        archetypeId = archetypeId,
        faction = Faction.CONCORDE,
        side = side,
        pos = pos,
        hp = hp,
        maxHp = maxHp,
        armor = armor,
        shield = shield,
        maxShield = maxShield,
        shieldRegen = shieldRegen,
        move = move,
        sight = sight,
        initiative = initiative,
        maxPa = maxPa,
        pa = pa,
        reactionMax = reactionMax,
        reactionsUsed = reactionsUsed,
        activated = activated,
        weapon = weapon,
        abilityIds = abilityIds,
        traits = traits,
        statuses = statuses,
        cooldowns = cooldowns,
        tags = tags,
    )

    fun ability(
        id: String,
        kind: AbilityKind,
        costPa: Int = 1,
        cooldown: Int = 0,
        minRange: Int = 0,
        maxRange: Int = 4,
        needsLos: Boolean = true,
        aoe: Int = 0,
        power: Int = 0,
        damageKind: DamageKind = DamageKind.SHOT,
        piercing: Boolean = false,
        arc: Boolean = false,
        antiStructure: Boolean = false,
        appliesStatus: StatusType? = null,
        statusDuration: Int = 0,
        statusTargets: StatusFilter = StatusFilter.ENEMIES,
        heal: Int = 0,
        shieldGain: Int = 0,
        push: Int = 0,
        dash: Int = 0,
        spawnUnit: String? = null,
        featureHp: Int = 0,
        featurePower: Int = 0,
        featureRange: Int = 0,
        selfOnly: Boolean = false,
    ): AbilityDef = AbilityDef(
        id = id,
        name = loc("Aptitude $id"),
        description = loc("Description $id"),
        kind = kind,
        costPa = costPa,
        cooldown = cooldown,
        minRange = minRange,
        maxRange = maxRange,
        needsLos = needsLos,
        aoe = aoe,
        power = power,
        damageKind = damageKind,
        piercing = piercing,
        arc = arc,
        antiStructure = antiStructure,
        appliesStatus = appliesStatus,
        statusDuration = statusDuration,
        statusTargets = statusTargets,
        heal = heal,
        shieldGain = shieldGain,
        push = push,
        dash = dash,
        spawnUnit = spawnUnit,
        featureHp = featureHp,
        featurePower = featurePower,
        featureRange = featureRange,
        selfOnly = selfOnly,
    )

    fun archetypeDef(
        id: String,
        maxHp: Int = 4,
        armor: Int = 0,
        move: Int = 2,
        initiative: Int = 3,
        weaponDef: WeaponDef = WeaponDef("arme_essaim", loc("Arme"), DamageKind.MELEE, 2, 1, 1),
    ): ArchetypeDef = ArchetypeDef(
        id = id,
        faction = Faction.XYLAR,
        name = loc("Archétype $id"),
        role = loc("Rôle"),
        description = loc("Description"),
        maxHp = maxHp,
        armor = armor,
        move = move,
        sight = 4,
        initiative = initiative,
        reactionMax = 1,
        weapon = weaponDef,
    )

    fun catalog(
        vararg abilities: AbilityDef,
        archetypes: List<ArchetypeDef> = emptyList(),
    ): Catalog = Catalog(
        archetypes = archetypes.associateBy { it.id },
        abilities = abilities.associateBy { it.id },
        missions = emptyList(),
    )

    fun tile(
        terrain: TerrainType = TerrainType.PLAIN,
        elevation: Int = 0,
        feature: Feature? = null,
    ): Tile = Tile(terrain, elevation, feature)

    fun field(
        vararg tiles: Pair<Hex, Tile>,
        width: Int = 10,
        height: Int = 10,
    ): Battlefield {
        var bf = Battlefield.grid(width, height)
        for ((hex, t) in tiles) bf = bf.withTile(hex, t)
        return bf
    }

    fun state(
        vararg units: UnitState,
        battlefield: Battlefield = Battlefield.grid(10, 10),
        round: Int = 1,
        firstSide: Side = Side.PLAYER,
        activeSide: Side = Side.PLAYER,
        activeUnitId: Int? = null,
        reactionPoints: Int = 3,
        reactionMax: Int = 3,
        objectives: List<ObjectiveDef> = emptyList(),
        completedObjectives: Set<String> = emptySet(),
        pending: PendingDecision? = null,
        outcome: BattleOutcome? = null,
        nextUnitId: Int = (units.maxOfOrNull { it.id } ?: 0) + 1,
        nextFeatureId: Int = 100,
    ): BattleState = BattleState(
        battlefield = battlefield,
        units = units.associateBy { it.id },
        nextUnitId = nextUnitId,
        nextFeatureId = nextFeatureId,
        round = round,
        firstSide = firstSide,
        activeSide = activeSide,
        activeUnitId = activeUnitId,
        reactionPoints = mapOf(Side.PLAYER to reactionPoints, Side.ENEMY to reactionPoints),
        reactionMax = mapOf(Side.PLAYER to reactionMax, Side.ENEMY to reactionMax),
        pending = pending,
        outcome = outcome,
        objectives = objectives,
        completedObjectives = completedObjectives,
    )
}
