package io.github.superjojo79.initiative.engine.ai

import io.github.superjojo79.initiative.engine.battle.BattleFactory
import io.github.superjojo79.initiative.engine.battle.SkirmishConfig
import io.github.superjojo79.initiative.engine.campaign.RosterUnit
import io.github.superjojo79.initiative.engine.catalog.ArchetypeIds
import io.github.superjojo79.initiative.engine.catalog.Catalog
import io.github.superjojo79.initiative.engine.catalog.Catalogue
import io.github.superjojo79.initiative.engine.model.Action
import io.github.superjojo79.initiative.engine.model.BattleOutcome
import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.engine.model.Faction
import io.github.superjojo79.initiative.engine.model.PendingDecision
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.rules.Rules
import java.io.File
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Harnais de mesure reproductible des trois niveaux d'IA (Recrue, Vétéran, Élite).
 *
 * Le harnais n'est pas un test JUnit : il s'exécute via la tâche Gradle dédiée `:engine:aiBenchmark`
 * et n'allonge donc pas `:engine:test`. Il compare les niveaux deux à deux, avec permutation des camps
 * (PLAYER/ENEMY) et des factions sur des graines fixes, sur des escarmouches et des missions à objectifs
 * (élimination, protection, piratage de console). Pour chaque niveau il mesure victoires, défaites,
 * parties non terminées sous plafond de manches/décisions, temps de décision de l'IA et réactions.
 *
 * Les résultats sont purement déterministes pour les issues et les compteurs ; seuls les temps dépendent
 * de la machine, de la JVM et de la charge. Aucun rééquilibrage n'est déduit de ces mesures.
 */
private const val DEFAULT_SEEDS_PER_SCENARIO: Int = 10
private const val MAX_ROUNDS: Int = 30
private const val MAX_DECISIONS: Int = 5000
private const val NANOS_PER_MILLI: Double = 1_000_000.0

/** Camps de bataille, utilisés pour agréger les mesures par niveau et par camp. */
private enum class Camp { PLAYER, ENEMY }

/** Scénario reproductible : une fabrique d'état initial et une liste de graines fixes. */
private data class Scenario(
    val id: String,
    val objective: String,
    val factions: String,
    val seeds: List<Long>,
    val createInitialState: (Catalog, Long) -> BattleState,
)

/** Mesures cumulées des décisions d'une IA pendant une partie (côté PLAYER ou ENEMY). */
private data class SideMeasure(
    var actionCalls: Int = 0,
    var reactionCalls: Int = 0,
    var decisionNanos: Long = 0L,
    var maxDecisionNanos: Long = 0L,
    var reactionsChosen: Int = 0,
    var outgoingReactions: Int = 0,
    var incomingReactions: Int = 0,
    var incomingWindows: Int = 0,
    var afterMoveWindows: Int = 0,
) {
    fun recordDecision(elapsedNanos: Long, reaction: Boolean) {
        decisionNanos += elapsedNanos
        if (elapsedNanos > maxDecisionNanos) maxDecisionNanos = elapsedNanos
        if (reaction) {
            reactionCalls++
        } else {
            actionCalls++
        }
    }

    val decisionCalls: Int get() = actionCalls + reactionCalls
    val reactionWindows: Int get() = incomingWindows + afterMoveWindows
}

/** Résultat d'une partie : issue éventuelle, raison d'arrêt et mesures par camp. */
private data class GameResult(
    val unfinished: Boolean,
    val unfinishedReason: String?,
    val winner: Camp?,
    val decisions: Int,
    val rounds: Int,
    val metrics: Map<Camp, SideMeasure>,
)

/** Agrégat par niveau (et éventuellement par scénario, camp ou paire de niveaux). */
private class LevelAccumulator {
    var games: Int = 0
    var wins: Int = 0
    var losses: Int = 0
    var unfinished: Int = 0
    var unfinishedRoundCap: Int = 0
    var unfinishedDecisionCap: Int = 0
    var actionCalls: Int = 0
    var reactionCalls: Int = 0
    var decisionNanos: Long = 0L
    var reactionsChosen: Int = 0
    var outgoingReactions: Int = 0
    var incomingReactions: Int = 0
    var incomingWindows: Int = 0
    var afterMoveWindows: Int = 0

    fun add(result: GameResult, camp: Camp) {
        val measure = result.metrics.getValue(camp)
        games++
        when {
            result.unfinished -> {
                unfinished++
                if (result.unfinishedReason?.contains("manches") == true) {
                    unfinishedRoundCap++
                } else {
                    unfinishedDecisionCap++
                }
            }
            result.winner == camp -> wins++
            else -> losses++
        }
        actionCalls += measure.actionCalls
        reactionCalls += measure.reactionCalls
        decisionNanos += measure.decisionNanos
        reactionsChosen += measure.reactionsChosen
        outgoingReactions += measure.outgoingReactions
        incomingReactions += measure.incomingReactions
        incomingWindows += measure.incomingWindows
        afterMoveWindows += measure.afterMoveWindows
    }

    val decisions: Int get() = actionCalls + reactionCalls
    val reactionWindows: Int get() = incomingWindows + afterMoveWindows
    val finishedGames: Int get() = games - unfinished
    val winRate: Double? get() = finishedGames.takeIf { it > 0 }?.let { wins.toDouble() / it }
    val avgMsPerDecision: Double? get() = decisions.takeIf { it > 0 }?.let { decisionNanos / NANOS_PER_MILLI / it }
    val avgMsPerGame: Double? get() = games.takeIf { it > 0 }?.let { decisionNanos / NANOS_PER_MILLI / it }
}

fun main(args: Array<String>) {
    var seedCount = DEFAULT_SEEDS_PER_SCENARIO
    var reportPath: String? = null
    var index = 0
    while (index < args.size) {
        when (val arg = args[index]) {
            "--seeds" -> {
                require(index + 1 < args.size) { "Valeur manquante pour --seeds" }
                seedCount = args[index + 1].toInt().also { require(it > 0) { "--seeds doit être positif" } }
                index += 2
            }
            "--report" -> {
                require(index + 1 < args.size) { "Valeur manquante pour --report" }
                reportPath = args[index + 1]
                index += 2
            }
            else -> error("Argument inconnu : $arg")
        }
    }

    val report = runBenchmark(seedCount)
    print(report)
    if (reportPath != null) {
        val file = File(reportPath)
        file.parentFile?.mkdirs()
        file.writeText(report, Charsets.UTF_8)
    }
}

private fun runBenchmark(seedCount: Int): String {
    val catalog = Catalogue.jeu
    val harnessStart = System.nanoTime()
    val scenarios = buildScenarios(catalog, seedCount)
    val difficulties = AiDifficulty.entries

    // Échauffement JVM non mesuré : trois parties d'escarmouche déterministes.
    warmUp(catalog)

    val overall = difficulties.associateWith { LevelAccumulator() }
    val byScenario: MutableMap<Pair<String, AiDifficulty>, LevelAccumulator> = linkedMapOf()
    val byScenarioCamp: MutableMap<Triple<String, AiDifficulty, Camp>, LevelAccumulator> = linkedMapOf()
    val byPair: MutableMap<Pair<String, AiDifficulty>, LevelAccumulator> = linkedMapOf()

    val pairs = listOf(
        AiDifficulty.RECRUIT to AiDifficulty.VETERAN,
        AiDifficulty.RECRUIT to AiDifficulty.ELITE,
        AiDifficulty.VETERAN to AiDifficulty.ELITE,
    )

    for (scenario in scenarios) {
        for ((scenarioId, difficulty) in difficulties.map { scenario.id to it }) {
            byScenario.getOrPut(scenarioId to difficulty) { LevelAccumulator() }
        }
        for (seed in scenario.seeds) {
            val initialState = scenario.createInitialState(catalog, seed)
            for ((first, second) in pairs) {
                val pairLabel = "${first.name} vs ${second.name}"
                for (swap in 0..1) {
                    val playerDifficulty = if (swap == 0) first else second
                    val enemyDifficulty = if (swap == 0) second else first
                    val result = playGame(
                        initialState = initialState,
                        catalog = catalog,
                        playerAi = AiFactory.create(playerDifficulty),
                        enemyAi = AiFactory.create(enemyDifficulty),
                    )
                    for (difficulty in listOf(playerDifficulty, enemyDifficulty)) {
                        val camp = if (difficulty == playerDifficulty) Camp.PLAYER else Camp.ENEMY
                        overall.getValue(difficulty).add(result, camp)
                        byScenario.getValue(scenario.id to difficulty).add(result, camp)
                        byScenarioCamp.getOrPut(Triple(scenario.id, difficulty, camp)) { LevelAccumulator() }
                            .add(result, camp)
                        byPair.getOrPut(pairLabel to difficulty) { LevelAccumulator() }.add(result, camp)
                    }
                }
            }
        }
    }

    val harnessNanos = System.nanoTime() - harnessStart
    return buildReport(
        seedCount = seedCount,
        scenarios = scenarios,
        overall = overall,
        byScenario = byScenario,
        byScenarioCamp = byScenarioCamp,
        byPair = byPair,
        harnessNanos = harnessNanos,
    )
}

private fun buildScenarios(catalog: Catalog, seedCount: Int): List<Scenario> {
    val missionHack = catalog.missions.first { it.id == "m05_pont_energie" }
    val missionProtect = catalog.missions.first { it.id == "m06_balise" }
    val missionEliminate = catalog.missions.first { it.id == "m08_premier_contact" }

    // Roster de référence : archétypes standard de la Concorde, sans talent ni équipement amélioré.
    // Le cinquième emplacement reprend le Légionnaire pour couvrir la taille d'escouade de m08.
    val roster = listOf(
        RosterUnit(id = 0, archetypeId = ArchetypeIds.LEGIONNAIRE),
        RosterUnit(id = 1, archetypeId = ArchetypeIds.SAPEUR),
        RosterUnit(id = 2, archetypeId = ArchetypeIds.ECLAIREUR),
        RosterUnit(id = 3, archetypeId = ArchetypeIds.BRISEUR),
        RosterUnit(id = 4, archetypeId = ArchetypeIds.LEGIONNAIRE),
    )

    fun skirmish(
        id: String,
        playerFaction: Faction,
        enemyFaction: Faction,
        baseSeed: Long,
    ): Scenario = Scenario(
        id = id,
        objective = "ÉliminateAll (escarmouche)",
        factions = "${playerFaction.name} (joueur) vs ${enemyFaction.name} (ennemi)",
        seeds = (0 until seedCount).map { baseSeed + it },
        createInitialState = { currentCatalog, seed ->
            BattleFactory.skirmish(
                currentCatalog,
                SkirmishConfig(
                    playerFaction = playerFaction,
                    enemyFaction = enemyFaction,
                    difficulty = AiDifficulty.VETERAN,
                    seed = seed,
                ),
            )
        },
    )

    return listOf(
        skirmish(
            id = "escarmouche_concorde_xylar",
            playerFaction = Faction.CONCORDE,
            enemyFaction = Faction.XYLAR,
            baseSeed = 3101L,
        ),
        skirmish(
            id = "escarmouche_xylar_registre",
            playerFaction = Faction.XYLAR,
            enemyFaction = Faction.REGISTRE,
            baseSeed = 3201L,
        ),
        skirmish(
            id = "escarmouche_registre_concorde",
            playerFaction = Faction.REGISTRE,
            enemyFaction = Faction.CONCORDE,
            baseSeed = 3301L,
        ),
        Scenario(
            id = "mission_m05_console",
            objective = "HackConsole (m05)",
            factions = "Concorde (joueur) vs Xylar (ennemi)",
            seeds = (0 until seedCount).map { 2505L + it },
            createInitialState = { currentCatalog, seed ->
                BattleFactory.mission(currentCatalog, roster, missionHack.copy(seed = seed))
            },
        ),
        Scenario(
            id = "mission_m06_protection",
            objective = "ProtectFeature (m06)",
            factions = "Concorde (joueur) vs Xylar (ennemi)",
            seeds = (0 until seedCount).map { 2606L + it },
            createInitialState = { currentCatalog, seed ->
                BattleFactory.mission(currentCatalog, roster, missionProtect.copy(seed = seed))
            },
        ),
        Scenario(
            id = "mission_m08_elimination",
            objective = "EliminateAll (m08)",
            factions = "Concorde (joueur) vs Registre (ennemi)",
            seeds = (0 until seedCount).map { 2808L + it },
            createInitialState = { currentCatalog, seed ->
                BattleFactory.mission(currentCatalog, roster, missionEliminate.copy(seed = seed))
            },
        ),
    )
}

/** Parties d'échauffement non comptabilisées pour stabiliser l'interprétation JVM. */
private fun warmUp(catalog: Catalog) {
    val initialState = BattleFactory.skirmish(
        catalog,
        SkirmishConfig(
            playerFaction = Faction.CONCORDE,
            enemyFaction = Faction.XYLAR,
            difficulty = AiDifficulty.VETERAN,
            seed = 9001L,
        ),
    )
    for (difficulty in AiDifficulty.entries) {
        playGame(
            initialState = initialState,
            catalog = catalog,
            playerAi = AiFactory.create(difficulty),
            enemyAi = AiFactory.create(AiDifficulty.VETERAN),
        )
    }
}

/**
 * Joue une partie complète IA contre IA en appelant directement [Rules.apply], avec une IA distincte par camp.
 * Vérifie qu'aucune action proposée n'est rejetée (échec immédiat sinon) et s'arrête sans issue au-delà de
 * [MAX_ROUNDS] manches ou [MAX_DECISIONS] décisions.
 */
private fun playGame(
    initialState: BattleState,
    catalog: Catalog,
    playerAi: Ai,
    enemyAi: Ai,
): GameResult {
    var state = initialState
    val metrics = mapOf(Camp.PLAYER to SideMeasure(), Camp.ENEMY to SideMeasure())
    var decisions = 0
    var unfinishedReason: String? = null

    while (state.outcome == null) {
        if (state.round > MAX_ROUNDS) {
            unfinishedReason = "plafond de $MAX_ROUNDS manches"
            break
        }
        if (decisions >= MAX_DECISIONS) {
            unfinishedReason = "plafond de $MAX_DECISIONS décisions"
            break
        }

        val pending = state.pending
        val action: Action
        if (pending != null) {
            val camp = pending.side.toCamp()
            val ai = if (pending.side == Side.PLAYER) playerAi else enemyAi
            val measure = metrics.getValue(camp)
            when (pending) {
                is PendingDecision.IncomingAttack -> measure.incomingWindows++
                is PendingDecision.AfterMove -> measure.afterMoveWindows++
            }
            val startedAt = System.nanoTime()
            val choice = ai.chooseReaction(state, pending, catalog)
            val elapsed = System.nanoTime() - startedAt
            measure.recordDecision(elapsed, reaction = true)
            if (choice != null && choice !in pending.options) {
                error("Réaction hors options [${pending::class.simpleName}] : $choice")
            }
            if (choice != null) {
                measure.reactionsChosen++
                if (pending is PendingDecision.IncomingAttack) {
                    measure.incomingReactions++
                } else if (pending is PendingDecision.AfterMove) {
                    measure.outgoingReactions++
                }
                action = Action.React(choice.unitId, choice.type)
            } else {
                action = Action.DeclineReaction
            }
        } else {
            val camp = state.activeSide.toCamp()
            val ai = if (state.activeSide == Side.PLAYER) playerAi else enemyAi
            val startedAt = System.nanoTime()
            action = ai.chooseAction(state, catalog)
            val elapsed = System.nanoTime() - startedAt
            metrics.getValue(camp).recordDecision(elapsed, reaction = false)
        }

        val result = Rules.apply(state, action, catalog)
        check(result.ok) { "Action rejetée : $action (${result.error})" }
        state = result.state!!
        decisions++
    }

    val winner = when (state.outcome) {
        BattleOutcome.VICTORY -> Camp.PLAYER
        BattleOutcome.DEFEAT -> Camp.ENEMY
        null -> null
    }
    return GameResult(
        unfinished = state.outcome == null,
        unfinishedReason = unfinishedReason,
        winner = winner,
        decisions = decisions,
        rounds = state.round,
        metrics = metrics,
    )
}

private fun Side.toCamp(): Camp = if (this == Side.PLAYER) Camp.PLAYER else Camp.ENEMY

private fun buildReport(
    seedCount: Int,
    scenarios: List<Scenario>,
    overall: Map<AiDifficulty, LevelAccumulator>,
    byScenario: Map<Pair<String, AiDifficulty>, LevelAccumulator>,
    byScenarioCamp: Map<Triple<String, AiDifficulty, Camp>, LevelAccumulator>,
    byPair: Map<Pair<String, AiDifficulty>, LevelAccumulator>,
    harnessNanos: Long,
): String {
    val out = StringBuilder()
    out.appendLine("# Résultats du benchmark IA")
    out.appendLine()
    out.appendLine("Généré par `:engine:aiBenchmark` (${seedCount} graines par scénario, plafonds " +
        "${MAX_ROUNDS} manches et ${MAX_DECISIONS} décisions, échauffement JVM non mesuré).")
    out.appendLine()
    out.appendLine("## Environnement d'exécution")
    out.appendLine()
    out.appendLine("- Date UTC : ${Instant.now().truncatedTo(ChronoUnit.SECONDS)}")
    out.appendLine("- OS : ${System.getProperty("os.name")} ${System.getProperty("os.version")} " +
        "(${System.getProperty("os.arch")})")
    out.appendLine("- Processeurs logiques disponibles : ${Runtime.getRuntime().availableProcessors()}")
    out.appendLine("- Identifiant processeur : ${System.getenv("PROCESSOR_IDENTIFIER") ?: "non disponible"}")
    out.appendLine("- JVM : ${System.getProperty("java.version")} (${System.getProperty("java.vendor")})")
    out.appendLine("- Mémoire max JVM : ${Runtime.getRuntime().maxMemory() / (1024 * 1024)} Mio")
    out.appendLine("- Durée totale du harnais (échauffement et agrégation compris) : " +
        "${formatMillis(harnessNanos)} ms")
    out.appendLine()
    out.appendLine("## Scénarios et graines")
    out.appendLine()
    out.appendLine("| Scénario | Objectif | Factions / rôles | Graines |")
    out.appendLine("|---|---|---|---|")
    for (scenario in scenarios) {
        out.appendLine("| ${scenario.id} | ${scenario.objective} | ${scenario.factions} | " +
            "${formatSeedRange(scenario.seeds)} |")
    }
    out.appendLine()
    out.appendLine("Chaque paire de niveaux non ordonnée (Recrue–Vétéran, Recrue–Élite, Vétéran–Élite) est jouée " +
        "sur chaque graine avec les deux affectations de camps possibles, soit 6 parties par graine et par " +
        "scénario. Un niveau donné dispute donc 4 parties par graine : deux comme PLAYER et deux comme ENEMY.")
    out.appendLine()

    out.appendLine("## Synthèse par niveau")
    out.appendLine()
    appendTableHeader(out)
    for (difficulty in AiDifficulty.entries) {
        appendAccumulatorRow(out, difficulty.name, overall.getValue(difficulty))
    }
    out.appendLine()

    out.appendLine("## Détail par scénario et niveau")
    out.appendLine()
    appendTableHeader(out)
    for (scenario in scenarios) {
        for (difficulty in AiDifficulty.entries) {
            appendAccumulatorRow(
                out,
                "${scenario.id} / ${difficulty.name}",
                byScenario.getValue(scenario.id to difficulty),
            )
        }
    }
    out.appendLine()

    out.appendLine("## Détail par scénario, niveau et camp")
    out.appendLine()
    appendTableHeader(out)
    for (scenario in scenarios) {
        for (difficulty in AiDifficulty.entries) {
            for (camp in Camp.entries) {
                val accumulator = byScenarioCamp.getValue(Triple(scenario.id, difficulty, camp))
                appendAccumulatorRow(out, "${scenario.id} / ${difficulty.name} / ${camp.name}", accumulator)
            }
        }
    }
    out.appendLine()

    out.appendLine("## Confrontations directes par paire")
    out.appendLine()
    appendTableHeader(out)
    val pairKeys = byPair.keys.map { it.first }.distinct()
    for (pair in pairKeys) {
        for (difficulty in AiDifficulty.entries) {
            val accumulator = byPair[pair to difficulty] ?: continue
            appendAccumulatorRow(out, "$pair / ${difficulty.name}", accumulator)
        }
    }
    out.appendLine()

    out.appendLine("## Lecture des colonnes")
    out.appendLine()
    out.appendLine("- **Non terminées (manches/déc.)** : parties sans issue au plafond de $MAX_ROUNDS manches " +
        "ou au plafond de $MAX_DECISIONS décisions.")
    out.appendLine("- **Taux de victoire** : victoires divisées par parties terminées (hors parties non terminées).")
    out.appendLine("- **Décisions IA** : appels à `chooseAction` et `chooseReaction` ; **ms/décision** et " +
        "**ms/partie** ne mesurent que le temps passé dans ces appels (hors `Rules.apply` et journalisation).")
    out.appendLine("- **Réactions jouées / fenêtres** : options de réaction effectivement choisies (dont ripostes, " +
        "tirs de garde, embuscades, esquives, brouillage et boucliers d'urgence) sur l'ensemble des fenêtres " +
        "de décision proposées, acceptées ou non.")
    out.appendLine("- Les issues et compteurs sont déterministes ; les temps varient selon la machine, la JVM et la charge.")
    return out.toString()
}

private fun appendTableHeader(out: StringBuilder) {
    out.appendLine(
        "| Libellé | Parties | Victoires | Défaites | Non terminées (manches/déc.) | Taux victoire | " +
            "Décisions IA | ms/décision | ms/partie | Réactions jouées / fenêtres |",
    )
    out.appendLine("|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|")
}

private fun appendAccumulatorRow(out: StringBuilder, label: String, accumulator: LevelAccumulator) {
    val rate = accumulator.winRate?.let { String.format(Locale.ROOT, "%.1f %%", it * 100.0) } ?: "n/a"
    val perDecision = accumulator.avgMsPerDecision?.let { formatDecimal(it) } ?: "n/a"
    val perGame = accumulator.avgMsPerGame?.let { formatDecimal(it) } ?: "n/a"
    val unfinished = "${accumulator.unfinished} (${accumulator.unfinishedRoundCap}/" +
        "${accumulator.unfinishedDecisionCap})"
    out.appendLine(
        "| $label | ${accumulator.games} | ${accumulator.wins} | ${accumulator.losses} | " +
            "$unfinished | $rate | ${accumulator.decisions} | $perDecision | $perGame | " +
            "${accumulator.reactionsChosen} / ${accumulator.reactionWindows} |",
    )
}

private fun formatSeedRange(seeds: List<Long>): String =
    if (seeds.isEmpty()) "aucune" else "${seeds.first()}–${seeds.last()} (${seeds.size})"

private fun formatMillis(nanos: Long): String = formatDecimal(nanos / NANOS_PER_MILLI)

private fun formatDecimal(value: Double): String = String.format(Locale.ROOT, "%.3f", value)
