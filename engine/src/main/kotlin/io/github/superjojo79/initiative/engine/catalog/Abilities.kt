package io.github.superjojo79.initiative.engine.catalog

import io.github.superjojo79.initiative.engine.model.DamageKind
import io.github.superjojo79.initiative.engine.model.FeatureType
import io.github.superjojo79.initiative.engine.model.StatusType
import io.github.superjojo79.initiative.engine.text.Loc

/** Identifiants des aptitudes référencés par les archétypes, les talents et les tests. */
internal object AbilityIds {
    const val SUPPRESSION_SALVO = "suppression_salvo"
    const val SENTINEL_TURRET = "sentinel_turret"
    const val REPAIR_NANITES = "repair_nanites"
    const val PIERCING_SHOT = "piercing_shot"
    const val ROCKET_SALVO = "rocket_salvo"
    const val MARK_TARGET = "mark_target"
    const val SHIELD_PROJECTION = "shield_projection"
    const val CHARGE = "charge"
    const val ACID_SPIT = "acid_spit"
    const val SPAWN_SWARM = "spawn_swarm"
    const val SHOCKWAVE = "shockwave"
    const val JAM_PULSE = "jam_pulse"
    const val PHASE_JUMP = "phase_jump"
    const val ENERGY_BARRIER = "energy_barrier"
    const val SHIELD_SURGE = "shield_surge"
}

/** Définitions des quinze aptitudes du jeu : une par valeur de [AbilityKind]. */
internal object AbilityCatalog {

    /** Salve de suppression du légionnaire : dégâts de zone et statut Supprimé. */
    val suppressionSalvo: AbilityDef = AbilityDef(
        id = AbilityIds.SUPPRESSION_SALVO,
        name = Loc("Salve de suppression", "Suppression salvo"),
        description = Loc(
            "Arrose une zone (rayon 1) à portée 5 : 1 dégât aux ennemis et statut Supprimé pendant 1 manche.",
            "Sprays an area (radius 1) within range 5: 1 damage to enemies and Suppressed for 1 round.",
        ),
        kind = AbilityKind.AREA_SUPPRESSION,
        costPa = 1,
        cooldown = 1,
        minRange = 1,
        maxRange = 5,
        needsLos = true,
        aoe = 1,
        power = 1,
        damageKind = DamageKind.SHOT,
        appliesStatus = StatusType.SUPPRESSED,
        statusDuration = 1,
        statusTargets = StatusFilter.ENEMIES,
        canTargetEmptyHex = true,
    )

    /** Tourelle sentinelle du sapeur. */
    val sentinelTurret: AbilityDef = AbilityDef(
        id = AbilityIds.SENTINEL_TURRET,
        name = Loc("Tourelle sentinelle", "Sentinel turret"),
        description = Loc(
            "Déploie une tourelle alliée (5 PV, puissance 3, portée 4) sur une case libre à portée 3.",
            "Deploys an allied turret (5 HP, power 3, range 4) on a free tile within range 3.",
        ),
        kind = AbilityKind.DEPLOY_TURRET,
        costPa = 1,
        cooldown = 2,
        minRange = 1,
        maxRange = 3,
        needsLos = false,
        spawnFeature = FeatureType.TURRET,
        featureHp = 5,
        featurePower = 3,
        featureRange = 4,
        canTargetEmptyHex = true,
    )

    /** Nanites réparatrices du sapeur. */
    val repairNanites: AbilityDef = AbilityDef(
        id = AbilityIds.REPAIR_NANITES,
        name = Loc("Nanites réparatrices", "Repair nanites"),
        description = Loc(
            "Rend 5 PV à une unité alliée (ou à soi-même) à portée 3.",
            "Restores 5 HP to an allied unit (or self) within range 3.",
        ),
        kind = AbilityKind.NANITE_REPAIR,
        costPa = 1,
        cooldown = 2,
        minRange = 0,
        maxRange = 3,
        needsLos = true,
        heal = 5,
    )

    /** Tir perforant de l'éclaireur. */
    val piercingShot: AbilityDef = AbilityDef(
        id = AbilityIds.PIERCING_SHOT,
        name = Loc("Tir perforant", "Piercing shot"),
        description = Loc(
            "Tir perforant à portée 2–6 : 5 dégâts qui ignorent l'armure.",
            "Piercing shot at range 2–6: 5 damage that ignores armor.",
        ),
        kind = AbilityKind.PIERCING_SHOT,
        costPa = 1,
        cooldown = 1,
        minRange = 2,
        maxRange = 6,
        needsLos = true,
        power = 5,
        damageKind = DamageKind.SHOT,
        piercing = true,
    )

    /** Salve de roquettes du briseur. */
    val rocketSalvo: AbilityDef = AbilityDef(
        id = AbilityIds.ROCKET_SALVO,
        name = Loc("Salve de roquettes", "Rocket salvo"),
        description = Loc(
            "Tir de roquettes sur une zone (rayon 1) à portée 5 : 4 dégâts à toutes les unités et structures, alliés compris.",
            "Rocket barrage on an area (radius 1) within range 5: 4 damage to all units and structures, allies included.",
        ),
        kind = AbilityKind.ROCKET_SALVO,
        costPa = 2,
        cooldown = 2,
        minRange = 2,
        maxRange = 5,
        needsLos = false,
        aoe = 1,
        power = 4,
        damageKind = DamageKind.EXPLOSIVE,
        antiStructure = true,
        canTargetEmptyHex = true,
    )

    /** Marquage tactique, octroyé par certains talents. */
    val markTarget: AbilityDef = AbilityDef(
        id = AbilityIds.MARK_TARGET,
        name = Loc("Marquage tactique", "Tactical marking"),
        description = Loc(
            "Désigne un ennemi à portée 6 : il est Marqué (+2 dégâts subis) pendant 2 manches.",
            "Designates an enemy within range 6: it is Marked (+2 damage taken) for 2 rounds.",
        ),
        kind = AbilityKind.MARK,
        costPa = 1,
        cooldown = 1,
        minRange = 1,
        maxRange = 6,
        needsLos = true,
        appliesStatus = StatusType.MARKED,
        statusDuration = 2,
        statusTargets = StatusFilter.ENEMIES,
    )

    /** Projection de bouclier, octroyée par certains talents. */
    val shieldProjection: AbilityDef = AbilityDef(
        id = AbilityIds.SHIELD_PROJECTION,
        name = Loc("Projection de bouclier", "Shield projection"),
        description = Loc(
            "Projette un champ protecteur sur une unité alliée (ou soi-même) à portée 3 : +3 bouclier.",
            "Projects a protective field onto an allied unit (or self) within range 3: +3 shield.",
        ),
        kind = AbilityKind.SHIELD_PROJECTION,
        costPa = 1,
        cooldown = 2,
        minRange = 0,
        maxRange = 3,
        needsLos = true,
        shieldGain = 3,
    )

    /** Charge du traqueur Xylar. */
    val charge: AbilityDef = AbilityDef(
        id = AbilityIds.CHARGE,
        name = Loc("Charge", "Charge"),
        description = Loc(
            "Fonce sur un ennemi à portée 4 (déplacement jusqu'à 4 cases) et frappe pour 4 dégâts au corps à corps.",
            "Rushes an enemy within range 4 (up to 4 tiles) and strikes for 4 melee damage.",
        ),
        kind = AbilityKind.CHARGE,
        costPa = 1,
        cooldown = 2,
        minRange = 2,
        maxRange = 4,
        needsLos = true,
        power = 4,
        damageKind = DamageKind.MELEE,
        dash = 4,
    )

    /** Crachat acide du spondeur Xylar. */
    val acidSpit: AbilityDef = AbilityDef(
        id = AbilityIds.ACID_SPIT,
        name = Loc("Crachat acide", "Acid spit"),
        description = Loc(
            "Crachat en cloche (portée 2–4, ignore couvert et vue) : 3 dégâts d'acide et Brûlure pendant 2 manches.",
            "Arcing spit (range 2–4, ignores cover and line of sight): 3 acid damage and Burning for 2 rounds.",
        ),
        kind = AbilityKind.ACID_SPIT,
        costPa = 1,
        cooldown = 1,
        minRange = 2,
        maxRange = 4,
        needsLos = false,
        arc = true,
        power = 3,
        damageKind = DamageKind.ACID,
        appliesStatus = StatusType.BURNING,
        statusDuration = 2,
        statusTargets = StatusFilter.ENEMIES,
    )

    /** Pont d'essaim de la reine Xylar. */
    val spawnSwarm: AbilityDef = AbilityDef(
        id = AbilityIds.SPAWN_SWARM,
        name = Loc("Essaim", "Swarm"),
        description = Loc(
            "Pond un Essaim (4 PV) sur une case libre à portée 3 ; il n'agit pas avant la manche suivante.",
            "Spawns a Swarm (4 HP) on a free tile within range 3; it cannot act until the next round.",
        ),
        kind = AbilityKind.SPAWN_SWARM,
        costPa = 1,
        cooldown = 2,
        minRange = 1,
        maxRange = 3,
        needsLos = false,
        spawnUnit = ArchetypeIds.XYLAR_ESSAIM,
        canTargetEmptyHex = true,
    )

    /** Onde de choc de la reine Xylar. */
    val shockwave: AbilityDef = AbilityDef(
        id = AbilityIds.SHOCKWAVE,
        name = Loc("Onde de choc", "Shockwave"),
        description = Loc(
            "Onde de choc autour d'une case à portée 1 (rayon 1) : 3 dégâts aux ennemis, repoussés d'une case.",
            "Shockwave around a tile within range 1 (radius 1): 3 damage to enemies, pushed back 1 tile.",
        ),
        kind = AbilityKind.SHOCKWAVE,
        costPa = 2,
        cooldown = 3,
        minRange = 0,
        maxRange = 1,
        needsLos = false,
        aoe = 1,
        power = 3,
        damageKind = DamageKind.EXPLOSIVE,
        push = 1,
        canTargetEmptyHex = true,
    )

    /** Surcharge de bouclier de la sentinelle du Registre. */
    val shieldSurge: AbilityDef = AbilityDef(
        id = AbilityIds.SHIELD_SURGE,
        name = Loc("Surcharge de bouclier", "Shield surge"),
        description = Loc(
            "Surcharge son bouclier : +4 bouclier, au-delà de son maximum habituel.",
            "Overcharges its shield: +4 shield, above its usual maximum.",
        ),
        kind = AbilityKind.SHIELD_SURGE,
        costPa = 1,
        cooldown = 2,
        needsLos = false,
        shieldGain = 4,
        selfOnly = true,
    )

    /** Impulsion de brouillage de l'archiveur et du monolithe. */
    val jamPulse: AbilityDef = AbilityDef(
        id = AbilityIds.JAM_PULSE,
        name = Loc("Impulsion de brouillage", "Jam pulse"),
        description = Loc(
            "Impulsion électronique sur une zone (rayon 1, portée 4) : les ennemis sont Supprimés pendant 2 manches.",
            "Electronic pulse on an area (radius 1, range 4): enemies are Suppressed for 2 rounds.",
        ),
        kind = AbilityKind.JAM_PULSE,
        costPa = 1,
        cooldown = 2,
        minRange = 1,
        maxRange = 4,
        needsLos = false,
        aoe = 1,
        appliesStatus = StatusType.SUPPRESSED,
        statusDuration = 2,
        statusTargets = StatusFilter.ENEMIES,
        canTargetEmptyHex = true,
    )

    /** Saut de phase de la lame du Registre. */
    val phaseJump: AbilityDef = AbilityDef(
        id = AbilityIds.PHASE_JUMP,
        name = Loc("Saut de phase", "Phase jump"),
        description = Loc(
            "Se téléporte sur une case libre à portée 4 en ignorant les obstacles.",
            "Teleports to a free tile within range 4, ignoring obstacles.",
        ),
        kind = AbilityKind.PHASE_JUMP,
        costPa = 1,
        cooldown = 2,
        minRange = 1,
        maxRange = 4,
        needsLos = false,
        canTargetEmptyHex = true,
    )

    /** Barrière d'énergie du monolithe. */
    val energyBarrier: AbilityDef = AbilityDef(
        id = AbilityIds.ENERGY_BARRIER,
        name = Loc("Barrière d'énergie", "Energy barrier"),
        description = Loc(
            "Déploie une barrière d'énergie (6 PV) sur une case libre à portée 3.",
            "Deploys an energy barrier (6 HP) on a free tile within range 3.",
        ),
        kind = AbilityKind.ENERGY_BARRIER,
        costPa = 1,
        cooldown = 2,
        minRange = 1,
        maxRange = 3,
        needsLos = false,
        spawnFeature = FeatureType.BARRIER,
        featureHp = 6,
        canTargetEmptyHex = true,
    )

    /** Toutes les aptitudes du catalogue, dans un ordre stable. */
    val all: List<AbilityDef> = listOf(
        suppressionSalvo,
        sentinelTurret,
        repairNanites,
        piercingShot,
        rocketSalvo,
        markTarget,
        shieldProjection,
        charge,
        acidSpit,
        spawnSwarm,
        shockwave,
        shieldSurge,
        jamPulse,
        phaseJump,
        energyBarrier,
    )

    /** Index par identifiant (utilisé par les descriptions de talents). */
    val byId: Map<String, AbilityDef> = all.associateBy { it.id }
}
