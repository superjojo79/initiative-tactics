package io.github.superjojo79.initiative.engine.catalog

import io.github.superjojo79.initiative.engine.model.Beacon
import io.github.superjojo79.initiative.engine.model.Bridge
import io.github.superjojo79.initiative.engine.model.Console
import io.github.superjojo79.initiative.engine.model.ConsoleEffect
import io.github.superjojo79.initiative.engine.model.Explosive
import io.github.superjojo79.initiative.engine.model.Generator
import io.github.superjojo79.initiative.engine.model.Hex
import io.github.superjojo79.initiative.engine.model.ObjectiveDef
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.model.TerrainType
import io.github.superjojo79.initiative.engine.text.Loc

/** Fabrique les dix missions de la campagne « Front Stellaire » (Concorde contre Xylar, puis Registre). */
internal object Missions {

    /** Zone rectangulaire de cases offset (colonnes × rangées), utilisée pour les objectifs d'atteinte. */
    private fun zone(cols: IntRange, rows: IntRange): List<Hex> =
        cols.flatMap { col -> rows.map { row -> Hex.fromOffset(col, row) } }

    // ---------------------------------------------------------------------------------------------
    // Mission 1 — tutoriel : élimination simple sur un astéroïde.
    // ---------------------------------------------------------------------------------------------

    private val m01: MissionDef = MissionDef(
        id = "m01_avant_poste",
        index = 0,
        title = Loc("Avant-poste silencieux", "Silent Outpost"),
        briefing = Loc(
            "Un détachement de la Concorde patrouille sur l'astéroïde K-7 lorsqu'un essaim Xylar surgit des ruines " +
                "d'un avant-poste. Repoussez-les avant qu'ils ne gagnent la balise.",
            "A Concordia detachment patrols asteroid K-7 when a Xylar swarm bursts out of an outpost's ruins. " +
                "Push them back before they reach the beacon.",
        ),
        hint = Loc(
            "Chaque unité dispose de 2 PA : déplacez-vous puis attaquez. Le couvert réduit les dégâts de 2 par point ; " +
                "la hauteur en accorde un en plus.",
            "Each unit has 2 AP: move then attack. Cover reduces damage by 2 per point; high ground grants one more.",
        ),
        seed = 1101L,
        width = 9,
        height = 7,
        theme = MapTheme.ASTEROID,
        terrain = listOf(
            TerrainPlacement(Cell(3, 2), TerrainType.DEBRIS, elevation = 1),
            TerrainPlacement(Cell(5, 2), TerrainType.DEBRIS, elevation = 1),
            TerrainPlacement(Cell(4, 4), TerrainType.PLASMA),
            TerrainPlacement(Cell(6, 5), TerrainType.DEBRIS),
        ),
        features = listOf(
            FeaturePlacement(Cell(4, 2), Explosive(id = 1)),
            FeaturePlacement(Cell(7, 5), Beacon(id = 2)),
        ),
        playerDeployment = listOf(Cell(0, 2), Cell(0, 3), Cell(0, 4), Cell(1, 2), Cell(1, 4)),
        squadSize = 3,
        enemies = listOf(
            UnitPlacement(ArchetypeIds.XYLAR_GRUNT, Cell(6, 2)),
            UnitPlacement(ArchetypeIds.XYLAR_GRUNT, Cell(6, 4)),
            UnitPlacement(ArchetypeIds.XYLAR_SPONDEUR, Cell(7, 3)),
        ),
        objectives = listOf(ObjectiveDef.EliminateAll()),
        reactionBonus = mapOf(Side.ENEMY to -1),
        rewards = MissionRewards(credits = 120, alloys = 20, cores = 0, xpBase = 60, xpKill = 20, xpObjective = 40),
        tutorial = true,
    )

    // ---------------------------------------------------------------------------------------------
    // Mission 2 — tutoriel : tenir position face à une embuscade.
    // ---------------------------------------------------------------------------------------------

    private val m02: MissionDef = MissionDef(
        id = "m02_embuscade_asteroide",
        index = 1,
        title = Loc("Embuscade sur K-7", "Ambush on K-7"),
        briefing = Loc(
            "Les Xylar reviennent en nombre pour reprendre leur avant-poste. Tenez quatre manches, le temps que " +
                "le relais orbital verrouille la zone.",
            "The Xylar return in force to reclaim their outpost. Hold for four rounds while the orbital relay " +
                "locks down the area.",
        ),
        hint = Loc(
            "Hors de votre tour, dépensez votre réserve de réactions : tir de garde après un déplacement ennemi, " +
                "esquive ou riposte quand vous êtes visé.",
            "Outside your turn, spend your reaction pool: overwatch after an enemy move, dodge or riposte when targeted.",
        ),
        seed = 1202L,
        width = 10,
        height = 8,
        theme = MapTheme.RUINS,
        terrain = listOf(
            TerrainPlacement(Cell(4, 2), TerrainType.DEBRIS, elevation = 1),
            TerrainPlacement(Cell(5, 5), TerrainType.DEBRIS, elevation = 1),
            TerrainPlacement(Cell(5, 0), TerrainType.CRYSTAL),
            TerrainPlacement(Cell(5, 7), TerrainType.CRYSTAL),
            TerrainPlacement(Cell(3, 6), TerrainType.DEBRIS),
        ),
        features = listOf(
            FeaturePlacement(Cell(2, 3), Beacon(id = 1, tag = "relais")),
        ),
        playerDeployment = listOf(Cell(0, 3), Cell(0, 4), Cell(1, 2), Cell(1, 5), Cell(2, 4)),
        squadSize = 3,
        enemies = listOf(
            UnitPlacement(ArchetypeIds.XYLAR_GRUNT, Cell(8, 2)),
            UnitPlacement(ArchetypeIds.XYLAR_GRUNT, Cell(8, 5)),
            UnitPlacement(ArchetypeIds.XYLAR_TRAQUEUR, Cell(9, 3)),
            UnitPlacement(ArchetypeIds.XYLAR_SPONDEUR, Cell(7, 6)),
        ),
        objectives = listOf(
            ObjectiveDef.Survive(rounds = 4, label = Loc("Tenir 4 manches", "Hold for 4 rounds")),
        ),
        reactionBonus = mapOf(Side.PLAYER to 1),
        rewards = MissionRewards(credits = 150, alloys = 25, cores = 0, xpBase = 60, xpKill = 20, xpObjective = 40),
        tutorial = true,
    )

    // ---------------------------------------------------------------------------------------------
    // Mission 3 — franchir un gouffre en basculant un pont d'énergie.
    // ---------------------------------------------------------------------------------------------

    private val m03: MissionDef = MissionDef(
        id = "m03_relais_brise",
        index = 2,
        title = Loc("Le relais brisé", "The Broken Relay"),
        briefing = Loc(
            "Une balise de l'avant-poste émet encore, de l'autre côté d'un gouffre. Piratez la console pour " +
                "déployer le pont d'énergie, traversez et atteignez la balise.",
            "A beacon in the outpost still broadcasts from across a chasm. Hack the console to deploy the energy " +
                "bridge, cross over and reach the beacon.",
        ),
        hint = Loc(
            "Approchez une unité de la console et utilisez l'interaction (1 PA) pour basculer les ponts. " +
                "Les Xylar du Spondeur passent par-dessus le gouffre : ne restez pas groupés.",
            "Move a unit next to the console and interact (1 AP) to toggle the bridges. " +
                "The Spitters' acid arcs over the chasm: do not stay clustered.",
        ),
        seed = 1303L,
        width = 10,
        height = 8,
        theme = MapTheme.ASTEROID,
        terrain = listOf(
            TerrainPlacement(Cell(5, 2), TerrainType.VOID),
            TerrainPlacement(Cell(5, 3), TerrainType.VOID),
            TerrainPlacement(Cell(5, 4), TerrainType.VOID),
            TerrainPlacement(Cell(5, 5), TerrainType.VOID),
            TerrainPlacement(Cell(5, 6), TerrainType.VOID),
            TerrainPlacement(Cell(5, 7), TerrainType.VOID),
            TerrainPlacement(Cell(5, 0), TerrainType.VOID),
            TerrainPlacement(Cell(5, 1), TerrainType.VOID),
            TerrainPlacement(Cell(3, 2), TerrainType.DEBRIS, elevation = 1),
            TerrainPlacement(Cell(3, 5), TerrainType.DEBRIS, elevation = 1),
            TerrainPlacement(Cell(7, 3), TerrainType.DEBRIS),
            TerrainPlacement(Cell(7, 6), TerrainType.DEBRIS),
        ),
        features = listOf(
            FeaturePlacement(
                Cell(4, 3),
                Console(id = 1, tag = "console", effect = ConsoleEffect.TOGGLE_BRIDGE, group = 0, reusable = false),
            ),
            FeaturePlacement(Cell(5, 2), Bridge(id = 2, group = 0, active = false)),
            FeaturePlacement(Cell(5, 4), Bridge(id = 3, group = 0, active = false)),
            FeaturePlacement(Cell(5, 6), Bridge(id = 4, group = 0, active = false)),
            FeaturePlacement(Cell(8, 4), Beacon(id = 5, tag = "relais")),
        ),
        playerDeployment = listOf(Cell(0, 2), Cell(0, 4), Cell(1, 3), Cell(1, 5), Cell(0, 6)),
        squadSize = 4,
        enemies = listOf(
            UnitPlacement(ArchetypeIds.XYLAR_GRUNT, Cell(7, 2)),
            UnitPlacement(ArchetypeIds.XYLAR_SPONDEUR, Cell(8, 3)),
            UnitPlacement(ArchetypeIds.XYLAR_GRUNT, Cell(7, 5)),
            UnitPlacement(ArchetypeIds.XYLAR_SPONDEUR, Cell(9, 5)),
        ),
        objectives = listOf(
            ObjectiveDef.ReachZone(
                hexes = zone(8..9, 2..5),
                label = Loc("Atteindre le relais au-delà du gouffre", "Reach the relay beyond the chasm"),
            ),
        ),
        rewards = MissionRewards(credits = 180, alloys = 30, cores = 5, xpBase = 65, xpKill = 20, xpObjective = 50),
    )

    // ---------------------------------------------------------------------------------------------
    // Mission 4 — détruire un générateur de champ.
    // ---------------------------------------------------------------------------------------------

    private val m04: MissionDef = MissionDef(
        id = "m04_generateur",
        index = 3,
        title = Loc("Le générateur", "The Generator"),
        briefing = Loc(
            "Les Xylar ont bricolé un générateur de champ autour d'un réacteur abandonné ; il protège leurs " +
                "guerriers. Détruisez-le pour rouvrir la voie au convoi.",
            "The Xylar have rigged a field generator around an abandoned reactor; it shields their warriors. " +
                "Destroy it to reopen the way for the convoy.",
        ),
        hint = Loc(
            "Les dégâts sur les structures ignorent armure et couvert. Une caisse explosive voisine du générateur " +
                "peut vous faire gagner du temps.",
            "Damage to structures ignores armor and cover. An explosive crate next to the generator can save you time.",
        ),
        seed = 1404L,
        width = 11,
        height = 8,
        theme = MapTheme.REACTOR,
        terrain = listOf(
            TerrainPlacement(Cell(3, 2), TerrainType.DEBRIS, elevation = 1),
            TerrainPlacement(Cell(6, 2), TerrainType.DEBRIS, elevation = 1),
            TerrainPlacement(Cell(4, 4), TerrainType.PLASMA),
            TerrainPlacement(Cell(5, 4), TerrainType.PLASMA),
            TerrainPlacement(Cell(5, 6), TerrainType.DEBRIS),
            TerrainPlacement(Cell(8, 1), TerrainType.CRYSTAL),
            TerrainPlacement(Cell(8, 6), TerrainType.CRYSTAL),
        ),
        features = listOf(
            FeaturePlacement(Cell(9, 3), Generator(id = 1, tag = "generator", side = Side.ENEMY)),
            FeaturePlacement(Cell(8, 3), Explosive(id = 2)),
            FeaturePlacement(Cell(6, 5), Explosive(id = 3)),
        ),
        playerDeployment = listOf(Cell(0, 3), Cell(0, 4), Cell(1, 2), Cell(1, 5), Cell(1, 6)),
        squadSize = 4,
        enemies = listOf(
            UnitPlacement(ArchetypeIds.XYLAR_GRUNT, Cell(10, 2)),
            UnitPlacement(ArchetypeIds.XYLAR_GRUNT, Cell(10, 4)),
            UnitPlacement(ArchetypeIds.XYLAR_SPONDEUR, Cell(10, 3)),
            UnitPlacement(ArchetypeIds.XYLAR_SPONDEUR, Cell(9, 5)),
        ),
        objectives = listOf(
            ObjectiveDef.DestroyFeature(
                featureTag = "generator",
                label = Loc("Détruire le générateur xylar", "Destroy the Xylar generator"),
            ),
        ),
        rewards = MissionRewards(credits = 220, alloys = 35, cores = 10, xpBase = 70, xpKill = 20, xpObjective = 50),
    )

    // ---------------------------------------------------------------------------------------------
    // Mission 5 — pirater une console pour déployer un pont, ou contourner par la console.
    // ---------------------------------------------------------------------------------------------

    private val m05: MissionDef = MissionDef(
        id = "m05_pont_energie",
        index = 4,
        title = Loc("Le pont d'énergie", "The Energy Bridge"),
        briefing = Loc(
            "Dans la nébuleuse, un champ de vide coupe l'épave en deux. Une console encore alimentée commande un " +
                "pont d'énergie : prenez-la au contrôle avant que les Xylar ne referment le passage.",
            "Inside the nebula, a void field splits the wreck in two. A still-powered console controls an energy " +
                "bridge: seize it before the Xylar seal the crossing.",
        ),
        hint = Loc(
            "La console se pirate depuis une case adjacente (1 PA). Une fois le pont actif, il reste déployé.",
            "The console is hacked from an adjacent tile (1 AP). Once active, the bridge stays deployed.",
        ),
        seed = 1505L,
        width = 11,
        height = 8,
        theme = MapTheme.NEBULA,
        terrain = listOf(
            TerrainPlacement(Cell(6, 1), TerrainType.VOID),
            TerrainPlacement(Cell(6, 2), TerrainType.VOID),
            TerrainPlacement(Cell(6, 3), TerrainType.VOID),
            TerrainPlacement(Cell(6, 4), TerrainType.VOID),
            TerrainPlacement(Cell(6, 5), TerrainType.VOID),
            TerrainPlacement(Cell(6, 6), TerrainType.VOID),
            TerrainPlacement(Cell(4, 2), TerrainType.DEBRIS, elevation = 1),
            TerrainPlacement(Cell(4, 5), TerrainType.DEBRIS, elevation = 1),
            TerrainPlacement(Cell(8, 3), TerrainType.SPORES),
            TerrainPlacement(Cell(8, 5), TerrainType.SPORES),
        ),
        features = listOf(
            FeaturePlacement(
                Cell(5, 4),
                Console(id = 1, tag = "console", effect = ConsoleEffect.TOGGLE_BRIDGE, group = 1, reusable = false),
            ),
            FeaturePlacement(Cell(6, 2), Bridge(id = 2, group = 1, active = false)),
            FeaturePlacement(Cell(6, 4), Bridge(id = 3, group = 1, active = false)),
            FeaturePlacement(Cell(6, 6), Bridge(id = 4, group = 1, active = false)),
            FeaturePlacement(Cell(9, 4), Beacon(id = 5, tag = "relais")),
        ),
        playerDeployment = listOf(Cell(0, 2), Cell(0, 4), Cell(1, 3), Cell(1, 5), Cell(1, 6)),
        squadSize = 4,
        enemies = listOf(
            UnitPlacement(ArchetypeIds.XYLAR_GRUNT, Cell(8, 2)),
            UnitPlacement(ArchetypeIds.XYLAR_TRAQUEUR, Cell(7, 4)),
            UnitPlacement(ArchetypeIds.XYLAR_GRUNT, Cell(8, 6)),
            UnitPlacement(ArchetypeIds.XYLAR_SPONDEUR, Cell(9, 3)),
            UnitPlacement(ArchetypeIds.XYLAR_SPONDEUR, Cell(10, 5)),
        ),
        objectives = listOf(
            ObjectiveDef.HackConsole(
                featureTag = "console",
                label = Loc("Pirater la console du pont d'énergie", "Hack the energy bridge console"),
            ),
        ),
        rewards = MissionRewards(credits = 260, alloys = 40, cores = 10, xpBase = 70, xpKill = 20, xpObjective = 60),
    )

    // ---------------------------------------------------------------------------------------------
    // Mission 6 — protéger un générateur-relais.
    // ---------------------------------------------------------------------------------------------

    private val m06: MissionDef = MissionDef(
        id = "m06_balise",
        index = 5,
        title = Loc("La balise assiégée", "The Besieged Beacon"),
        briefing = Loc(
            "Le générateur-relais qui alimente la balise est exposé. Les Xylar veulent le détruire pour aveugler " +
                "la Concorde : défendez-le six manches.",
            "The relay generator powering the beacon is exposed. The Xylar want it destroyed to blind Concordia: " +
                "defend it for six rounds.",
        ),
        hint = Loc(
            "Le générateur fournit un couvert supplémentaire à vos unités dans un rayon de 2 cases. " +
                "Interposez-vous entre les Xylar et lui.",
            "The generator grants extra cover to your units within 2 tiles. " +
                "Put yourself between the Xylar and the generator.",
        ),
        seed = 1606L,
        width = 12,
        height = 9,
        theme = MapTheme.ASTEROID,
        terrain = listOf(
            TerrainPlacement(Cell(3, 3), TerrainType.DEBRIS, elevation = 1),
            TerrainPlacement(Cell(3, 6), TerrainType.DEBRIS, elevation = 1),
            TerrainPlacement(Cell(6, 2), TerrainType.DEBRIS, elevation = 1),
            TerrainPlacement(Cell(6, 6), TerrainType.DEBRIS, elevation = 1),
            TerrainPlacement(Cell(7, 4), TerrainType.SPORES),
            TerrainPlacement(Cell(8, 3), TerrainType.SPORES),
        ),
        features = listOf(
            FeaturePlacement(Cell(4, 4), Generator(id = 1, tag = "relais", side = Side.PLAYER)),
        ),
        playerDeployment = listOf(Cell(0, 3), Cell(0, 4), Cell(0, 5), Cell(1, 2), Cell(1, 6)),
        squadSize = 4,
        enemies = listOf(
            UnitPlacement(ArchetypeIds.XYLAR_GRUNT, Cell(10, 2)),
            UnitPlacement(ArchetypeIds.XYLAR_GRUNT, Cell(10, 6)),
            UnitPlacement(ArchetypeIds.XYLAR_TRAQUEUR, Cell(11, 3)),
            UnitPlacement(ArchetypeIds.XYLAR_TRAQUEUR, Cell(9, 5)),
            UnitPlacement(ArchetypeIds.XYLAR_SPONDEUR, Cell(11, 5)),
        ),
        objectives = listOf(
            ObjectiveDef.ProtectFeature(
                featureTag = "relais",
                rounds = 6,
                label = Loc("Protéger le générateur-relais 6 manches", "Protect the relay generator for 6 rounds"),
            ),
        ),
        rewards = MissionRewards(credits = 320, alloys = 50, cores = 15, xpBase = 75, xpKill = 25, xpObjective = 60),
    )

    // ---------------------------------------------------------------------------------------------
    // Mission 7 — abattre la Reine Xylar.
    // ---------------------------------------------------------------------------------------------

    private val m07: MissionDef = MissionDef(
        id = "m07_couvoir_reine",
        index = 6,
        title = Loc("Le couvoir de la Reine", "The Queen's Hatchery"),
        briefing = Loc(
            "Au cœur de la ruche, la Reine Xylar pond des essaims sans relâche. Abattez-la pour briser la " +
                "coordination de toute la colonie.",
            "Deep in the hive, the Xylar Queen spawns swarms relentlessly. Bring her down to break the " +
                "coordination of the whole colony.",
        ),
        hint = Loc(
            "La Reine invoque des Essaims et projette une onde de choc qui repousse. Concentrez vos tirs sur elle " +
                "sans la laisser s'approcher de trop près.",
            "The Queen spawns Swarms and unleashes a pushing shockwave. Focus your fire on her without letting " +
                "her get too close.",
        ),
        seed = 1707L,
        width = 12,
        height = 9,
        theme = MapTheme.HIVE,
        terrain = listOf(
            TerrainPlacement(Cell(5, 3), TerrainType.SPORES, elevation = 1),
            TerrainPlacement(Cell(5, 5), TerrainType.SPORES, elevation = 1),
            TerrainPlacement(Cell(6, 4), TerrainType.SPORES),
            TerrainPlacement(Cell(7, 2), TerrainType.DEBRIS),
            TerrainPlacement(Cell(7, 6), TerrainType.DEBRIS),
            TerrainPlacement(Cell(3, 1), TerrainType.CRYSTAL),
            TerrainPlacement(Cell(3, 7), TerrainType.CRYSTAL),
        ),
        features = listOf(
            FeaturePlacement(Cell(8, 4), Explosive(id = 1)),
            FeaturePlacement(Cell(9, 2), Explosive(id = 2)),
        ),
        playerDeployment = listOf(Cell(0, 3), Cell(0, 4), Cell(0, 5), Cell(1, 2), Cell(1, 6)),
        squadSize = 4,
        enemies = listOf(
            UnitPlacement(ArchetypeIds.XYLAR_GRUNT, Cell(10, 3)),
            UnitPlacement(ArchetypeIds.XYLAR_GRUNT, Cell(10, 5)),
            UnitPlacement(ArchetypeIds.XYLAR_TRAQUEUR, Cell(9, 4)),
            UnitPlacement(ArchetypeIds.XYLAR_TRAQUEUR, Cell(9, 7)),
            UnitPlacement(ArchetypeIds.XYLAR_SPONDEUR, Cell(11, 2)),
            UnitPlacement(ArchetypeIds.XYLAR_REINE, Cell(11, 4)),
        ),
        objectives = listOf(
            ObjectiveDef.KillArchetype(
                archetypeId = ArchetypeIds.XYLAR_REINE,
                count = 1,
                label = Loc("Abattre la Reine Xylar", "Bring down the Xylar Queen"),
            ),
        ),
        rewards = MissionRewards(credits = 440, alloys = 70, cores = 25, xpBase = 80, xpKill = 25, xpObjective = 70),
    )

    // ---------------------------------------------------------------------------------------------
    // Mission 8 — premier contact avec le Registre.
    // ---------------------------------------------------------------------------------------------

    private val m08: MissionDef = MissionDef(
        id = "m08_premier_contact",
        index = 7,
        title = Loc("Premier contact", "First Contact"),
        briefing = Loc(
            "Les Xylar ne sont plus la seule menace : des synthétiques du Registre ont investi les ruines. " +
                "Éliminez cette patrouille pour ouvrir la route des archives.",
            "The Xylar are no longer the only threat: Registre synthetics have occupied the ruins. " +
                "Eliminate this patrol to open the road to the archives.",
        ),
        hint = Loc(
            "Les boucliers du Registre se régénèrent en fin de manche : concentrez vos tirs pour percer avant " +
                "qu'ils ne se restaurent. Les armes perforantes ignorent l'armure.",
            "Registre shields regenerate at the end of each round: focus your fire to break through before they " +
                "recover. Piercing weapons ignore armor.",
        ),
        seed = 1808L,
        width = 12,
        height = 9,
        theme = MapTheme.RUINS,
        terrain = listOf(
            TerrainPlacement(Cell(6, 2), TerrainType.CRYSTAL),
            TerrainPlacement(Cell(6, 6), TerrainType.CRYSTAL),
            TerrainPlacement(Cell(5, 4), TerrainType.DEBRIS, elevation = 1),
            TerrainPlacement(Cell(4, 1), TerrainType.DEBRIS),
            TerrainPlacement(Cell(7, 4), TerrainType.DEBRIS),
            TerrainPlacement(Cell(8, 7), TerrainType.DEBRIS, elevation = 1),
        ),
        features = listOf(
            FeaturePlacement(Cell(8, 2), Explosive(id = 1)),
            FeaturePlacement(Cell(9, 6), Beacon(id = 2, tag = "archive")),
        ),
        playerDeployment = listOf(Cell(0, 3), Cell(0, 4), Cell(0, 5), Cell(1, 2), Cell(1, 6)),
        squadSize = 5,
        enemies = listOf(
            UnitPlacement(ArchetypeIds.REGISTRE_SENTINELLE, Cell(10, 3)),
            UnitPlacement(ArchetypeIds.REGISTRE_SENTINELLE, Cell(10, 5)),
            UnitPlacement(ArchetypeIds.REGISTRE_ARCHIVEUR, Cell(11, 2)),
            UnitPlacement(ArchetypeIds.REGISTRE_ARCHIVEUR, Cell(11, 6)),
            UnitPlacement(ArchetypeIds.REGISTRE_LAME, Cell(9, 4)),
        ),
        objectives = listOf(
            ObjectiveDef.EliminateAll(label = Loc("Éliminer la patrouille du Registre", "Eliminate the Registre patrol")),
        ),
        rewards = MissionRewards(credits = 500, alloys = 80, cores = 30, xpBase = 85, xpKill = 25, xpObjective = 60),
    )

    // ---------------------------------------------------------------------------------------------
    // Mission 9 — pirater le terminal et détruire le générateur du sanctuaire.
    // ---------------------------------------------------------------------------------------------

    private val m09: MissionDef = MissionDef(
        id = "m09_archives",
        index = 8,
        title = Loc("Les Archives", "The Archives"),
        briefing = Loc(
            "Le sanctuaire des Archives est protégé par un générateur de champ et une console de contrôle. " +
                "Prenez la console pour couper le champ, puis détruisez le générateur.",
            "The Archives sanctuary is shielded by a field generator and a control console. " +
                "Seize the console to cut the field, then destroy the generator.",
        ),
        hint = Loc(
            "La console désactive le champ du générateur mais ne le détruit pas : il faudra l'attaquer ensuite. " +
                "Le Monolithe n'est pas encore là, mais ses gardes sont coriaces.",
            "The console disables the generator's field but does not destroy it: you will still have to attack it. " +
                "The Monolith is not here yet, but its guards are tough.",
        ),
        seed = 1909L,
        width = 12,
        height = 9,
        theme = MapTheme.REACTOR,
        terrain = listOf(
            TerrainPlacement(Cell(4, 2), TerrainType.DEBRIS, elevation = 1),
            TerrainPlacement(Cell(4, 6), TerrainType.DEBRIS, elevation = 1),
            TerrainPlacement(Cell(6, 4), TerrainType.PLASMA),
            TerrainPlacement(Cell(7, 4), TerrainType.PLASMA),
            TerrainPlacement(Cell(9, 2), TerrainType.CRYSTAL),
            TerrainPlacement(Cell(9, 6), TerrainType.CRYSTAL),
        ),
        features = listOf(
            FeaturePlacement(Cell(10, 4), Generator(id = 1, tag = "generator", side = Side.ENEMY)),
            FeaturePlacement(
                Cell(8, 3),
                Console(
                    id = 2,
                    tag = "console",
                    effect = ConsoleEffect.DISABLE_GENERATOR,
                    group = 0,
                    targetFeatureId = 1,
                    reusable = false,
                ),
            ),
            FeaturePlacement(Cell(8, 5), Explosive(id = 3)),
        ),
        playerDeployment = listOf(Cell(0, 3), Cell(0, 4), Cell(0, 5), Cell(1, 2), Cell(1, 6)),
        squadSize = 5,
        enemies = listOf(
            UnitPlacement(ArchetypeIds.REGISTRE_SENTINELLE, Cell(10, 2)),
            UnitPlacement(ArchetypeIds.REGISTRE_SENTINELLE, Cell(10, 6)),
            UnitPlacement(ArchetypeIds.REGISTRE_ARCHIVEUR, Cell(11, 2)),
            UnitPlacement(ArchetypeIds.REGISTRE_ARCHIVEUR, Cell(9, 4)),
            UnitPlacement(ArchetypeIds.REGISTRE_LAME, Cell(11, 6)),
        ),
        objectives = listOf(
            ObjectiveDef.HackConsole(
                featureTag = "console",
                label = Loc("Pirater le terminal des Archives", "Hack the Archives terminal"),
            ),
            ObjectiveDef.DestroyFeature(
                featureTag = "generator",
                label = Loc("Détruire le générateur du sanctuaire", "Destroy the sanctuary generator"),
            ),
        ),
        rewards = MissionRewards(credits = 580, alloys = 95, cores = 35, xpBase = 90, xpKill = 25, xpObjective = 70),
    )

    // ---------------------------------------------------------------------------------------------
    // Mission 10 — vaincre le Monolithe.
    // ---------------------------------------------------------------------------------------------

    private val m10: MissionDef = MissionDef(
        id = "m10_monolithe",
        index = 9,
        title = Loc("Le Monolithe", "The Monolith"),
        briefing = Loc(
            "Au sommet des Archives veille le Monolithe, gardien du cœur de données. Détruisez-le pour rendre " +
                "les Balises du Front Stellaire à la Concorde.",
            "At the top of the Archives stands the Monolith, guardian of the data core. Destroy it to return " +
                "the Beacon of the Stellar Front to Concordia.",
        ),
        hint = Loc(
            "Le Monolithe déploie des barrières et brouille les attaques contre ses alliés. Son bouclier se " +
                "régénère : enchaînez les assauts dans la même manche.",
            "The Monolith deploys barriers and jams attacks against its allies. Its shield regenerates: chain " +
                "your assaults within the same round.",
        ),
        seed = 2010L,
        width = 13,
        height = 10,
        theme = MapTheme.NEBULA,
        terrain = listOf(
            TerrainPlacement(Cell(7, 1), TerrainType.CRYSTAL),
            TerrainPlacement(Cell(7, 8), TerrainType.CRYSTAL),
            TerrainPlacement(Cell(6, 3), TerrainType.DEBRIS, elevation = 1),
            TerrainPlacement(Cell(6, 6), TerrainType.DEBRIS, elevation = 1),
            TerrainPlacement(Cell(8, 4), TerrainType.PLASMA),
            TerrainPlacement(Cell(8, 5), TerrainType.PLASMA),
            TerrainPlacement(Cell(5, 4), TerrainType.DEBRIS),
            TerrainPlacement(Cell(5, 5), TerrainType.DEBRIS),
        ),
        features = listOf(
            FeaturePlacement(Cell(10, 3), Explosive(id = 1)),
            FeaturePlacement(Cell(10, 6), Explosive(id = 2)),
            FeaturePlacement(Cell(12, 4), Beacon(id = 3, tag = "coeur")),
        ),
        playerDeployment = listOf(Cell(0, 3), Cell(0, 4), Cell(0, 5), Cell(1, 2), Cell(1, 6)),
        squadSize = 5,
        enemies = listOf(
            UnitPlacement(ArchetypeIds.REGISTRE_SENTINELLE, Cell(10, 4)),
            UnitPlacement(ArchetypeIds.REGISTRE_SENTINELLE, Cell(10, 5)),
            UnitPlacement(ArchetypeIds.REGISTRE_ARCHIVEUR, Cell(11, 2)),
            UnitPlacement(ArchetypeIds.REGISTRE_ARCHIVEUR, Cell(11, 7)),
            UnitPlacement(ArchetypeIds.REGISTRE_LAME, Cell(9, 4)),
            UnitPlacement(ArchetypeIds.REGISTRE_MONOLITHE, Cell(11, 4)),
        ),
        objectives = listOf(
            ObjectiveDef.KillArchetype(
                archetypeId = ArchetypeIds.REGISTRE_MONOLITHE,
                count = 1,
                label = Loc("Détruire le Monolithe", "Destroy the Monolith"),
            ),
        ),
        rewards = MissionRewards(credits = 800, alloys = 130, cores = 50, xpBase = 100, xpKill = 30, xpObjective = 80),
    )

    /** Les dix missions de la campagne, dans l'ordre de leur index. */
    val all: List<MissionDef> = listOf(m01, m02, m03, m04, m05, m06, m07, m08, m09, m10)
}
