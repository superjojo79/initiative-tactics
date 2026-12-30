package io.github.superjojo79.initiative.engine.catalog

/** Catalogue complet du jeu, construit une seule fois et validé à l'initialisation. */
object Catalogue {

    /** Tous les archétypes : Concorde, Xylar (dont la Reine et l'Essaim), Registre (dont le Monolithe). */
    private val archetypes: List<ArchetypeDef> =
        ArchetypesConcorde.all + ArchetypesXylar.all + ArchetypesRegistre.all

    /** Les quinze aptitudes, une par valeur de [io.github.superjojo79.initiative.engine.model.AbilityKind]. */
    private val abilities: List<AbilityDef> = AbilityCatalog.all

    /** Les dix missions de la campagne « Front Stellaire », dans l'ordre de jeu. */
    private val missions: List<MissionDef> = Missions.all

    /** Catalogue complet exposé au moteur, aux règles, à l'IA et à l'interface. */
    val jeu: Catalog = Catalog(
        archetypes = archetypes.associateBy { it.id },
        abilities = abilities.associateBy { it.id },
        missions = missions,
    )

    init {
        verifierIntegrite(jeu)
    }

    /** Vérifie les invariants du catalogue : identifiants uniques, références valides, complétude du contenu. */
    private fun verifierIntegrite(catalog: Catalog) {
        require(catalog.archetypes.size == archetypes.size) { "Identifiants d'archétypes en double" }
        require(catalog.abilities.size == abilities.size) { "Identifiants d'aptitudes en double" }
        require(catalog.missions.map { it.id }.toSet().size == catalog.missions.size) {
            "Identifiants de missions en double"
        }
        catalog.archetypes.values.forEach { archetype ->
            archetype.abilityIds.forEach { abilityId ->
                require(abilityId in catalog.abilities) { "Aptitude inconnue $abilityId pour ${archetype.id}" }
            }
            archetype.talents.forEach { talent ->
                talent.effects.forEach { effect ->
                    if (effect is UnitEffect.GrantAbility) {
                        require(effect.abilityId in catalog.abilities) {
                            "Talent ${talent.id} : aptitude inconnue ${effect.abilityId}"
                        }
                    }
                }
            }
            if (archetype.standard) {
                require(archetype.recruitCost != null) { "Archétype standard non recrutable : ${archetype.id}" }
            }
        }
        catalog.missions.forEach { mission ->
            require(mission.index in 0 until catalog.missions.size) { "Index de mission invalide : ${mission.id}" }
            require(mission.squadSize in 1..mission.playerDeployment.size) {
                "squadSize incohérent pour ${mission.id}"
            }
        }
    }
}
