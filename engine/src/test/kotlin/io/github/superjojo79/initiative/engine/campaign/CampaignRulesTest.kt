package io.github.superjojo79.initiative.engine.campaign

import io.github.superjojo79.initiative.engine.battle.BattleFactory
import io.github.superjojo79.initiative.engine.catalog.Catalog
import io.github.superjojo79.initiative.engine.catalog.Catalogue
import io.github.superjojo79.initiative.engine.catalog.EquipSlot
import io.github.superjojo79.initiative.engine.model.BattleOutcome
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.model.UnitBattleStats
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Tests des règles de campagne (progression, équipement, recrutement, résultats, sauvegarde). */
class CampaignRulesTest {

    private val catalog: Catalog = Catalogue.jeu

    private fun rich(state: CampaignState = CampaignRules.newCampaign()): CampaignState =
        state.copy(credits = 10_000, alloys = 1_000, cores = 1_000)

    private fun unit(state: CampaignState, unitId: Int): RosterUnit = state.roster.first { it.id == unitId }

    private fun notNull(state: CampaignState?, message: String = "état attendu non nul"): CampaignState =
        state ?: error(message)

    // --- Campagne neuve et niveaux -----------------------------------------------------------------

    @Test
    fun `newCampaign cree l'escouade de depart sans ressource`() {
        val state = CampaignRules.newCampaign()
        assertThat(state.version).isEqualTo(1)
        assertThat(state.missionIndex).isZero()
        assertThat(state.roster.map { it.id }).containsExactly(0, 1, 2)
        assertThat(state.roster.map { it.archetypeId }).containsExactly("legionnaire", "sapeur", "eclaireur")
        assertThat(state.roster.all { it.xp == 0 && it.talents.isEmpty() && it.equip.isEmpty() && it.name == null }).isTrue()
        assertThat(state.squad).containsExactly(0, 1, 2)
        assertThat(state.credits).isZero()
        assertThat(state.alloys).isZero()
        assertThat(state.cores).isZero()
        assertThat(state.completedMissions).isEmpty()
        assertThat(state.nextUnitId).isEqualTo(3)
        assertThat(CampaignRules.squadUnits(state).map { it.archetypeId })
            .containsExactly("legionnaire", "sapeur", "eclaireur")
        assertThat(CampaignIo.isValid(state)).isTrue()
        // Deux appels produisent des campagnes identiques.
        assertThat(CampaignRules.newCampaign()).isEqualTo(state)
    }

    @Test
    fun `levelOf et xpForLevel suivent les seuils de progression`() {
        assertThat(CampaignRules.MAX_SQUAD).isEqualTo(5)
        assertThat(CampaignRules.MAX_ROSTER).isEqualTo(8)
        assertThat(CampaignRules.MAX_LEVEL).isEqualTo(6)
        assertThat(CampaignRules.TALENT_TIERS).isEqualTo(3)
        assertThat(CampaignRules.EQUIP_TIERS).isEqualTo(3)

        val thresholds = (1..6).map { CampaignRules.xpForLevel(it) }
        assertThat(thresholds).containsExactly(0, 100, 220, 380, 600, 900)
        assertThat(thresholds).isSorted()
        assertThat(thresholds.toSet()).hasSize(6)
        // Bornes hors plage : nivelé aux extrémités.
        assertThat(CampaignRules.xpForLevel(0)).isZero()
        assertThat(CampaignRules.xpForLevel(-3)).isZero()
        assertThat(CampaignRules.xpForLevel(7)).isEqualTo(900)
        assertThat(CampaignRules.xpForLevel(99)).isEqualTo(900)

        assertThat(CampaignRules.levelOf(-10)).isEqualTo(1)
        assertThat(CampaignRules.levelOf(0)).isEqualTo(1)
        assertThat(CampaignRules.levelOf(99)).isEqualTo(1)
        assertThat(CampaignRules.levelOf(100)).isEqualTo(2)
        assertThat(CampaignRules.levelOf(219)).isEqualTo(2)
        assertThat(CampaignRules.levelOf(220)).isEqualTo(3)
        assertThat(CampaignRules.levelOf(379)).isEqualTo(3)
        assertThat(CampaignRules.levelOf(380)).isEqualTo(4)
        assertThat(CampaignRules.levelOf(599)).isEqualTo(4)
        assertThat(CampaignRules.levelOf(600)).isEqualTo(5)
        assertThat(CampaignRules.levelOf(899)).isEqualTo(5)
        assertThat(CampaignRules.levelOf(900)).isEqualTo(6)
        assertThat(CampaignRules.levelOf(100_000)).isEqualTo(6)
        // Cohérence seuil ↔ niveau.
        for (level in 1..CampaignRules.MAX_LEVEL) {
            val xp = CampaignRules.xpForLevel(level)
            assertThat(CampaignRules.levelOf(xp)).isEqualTo(level)
            if (level > 1) {
                assertThat(CampaignRules.levelOf(xp - 1)).isEqualTo(level - 1)
            }
        }
    }

    // --- Talents -----------------------------------------------------------------------------------

    @Test
    fun `availableTalentTiers debloque un palier tous les deux niveaux`() {
        val legionnaire = catalog.archetype("legionnaire")
        fun unitAt(xp: Int, talents: List<String> = emptyList()) =
            RosterUnit(id = 0, archetypeId = "legionnaire", xp = xp, talents = talents)

        // Les paliers se débloquent aux niveaux 2, 4 et 6, soit 100, 380 et 900 XP.
        assertThat(CampaignRules.availableTalentTiers(unitAt(0), catalog)).isEmpty()
        assertThat(CampaignRules.availableTalentTiers(unitAt(99), catalog)).isEmpty()
        assertThat(CampaignRules.availableTalentTiers(unitAt(100), catalog)).containsExactly(1)
        assertThat(CampaignRules.availableTalentTiers(unitAt(219), catalog)).containsExactly(1)
        assertThat(CampaignRules.availableTalentTiers(unitAt(220), catalog)).containsExactly(1)
        assertThat(CampaignRules.availableTalentTiers(unitAt(379), catalog)).containsExactly(1)
        assertThat(CampaignRules.availableTalentTiers(unitAt(380), catalog)).containsExactly(1, 2)
        assertThat(CampaignRules.availableTalentTiers(unitAt(599), catalog)).containsExactly(1, 2)
        assertThat(CampaignRules.availableTalentTiers(unitAt(600), catalog)).containsExactly(1, 2)
        assertThat(CampaignRules.availableTalentTiers(unitAt(899), catalog)).containsExactly(1, 2)
        assertThat(CampaignRules.availableTalentTiers(unitAt(900), catalog)).containsExactly(1, 2, 3)
        assertThat(CampaignRules.availableTalentTiers(unitAt(5_000), catalog)).containsExactly(1, 2, 3)

        val tier1 = legionnaire.talentsOfTier(1).map { it.id }
        val tier2 = legionnaire.talentsOfTier(2).map { it.id }
        // Un palier déjà choisi n'est plus proposé.
        assertThat(CampaignRules.availableTalentTiers(unitAt(100, listOf(tier1[0])), catalog)).isEmpty()
        assertThat(CampaignRules.availableTalentTiers(unitAt(220, listOf(tier1[0])), catalog)).isEmpty()
        assertThat(CampaignRules.availableTalentTiers(unitAt(380, listOf(tier1[0])), catalog)).containsExactly(2)
        assertThat(CampaignRules.availableTalentTiers(unitAt(600, listOf(tier1[0])), catalog)).containsExactly(2)
        assertThat(CampaignRules.availableTalentTiers(unitAt(900, listOf(tier1[0], tier2[1])), catalog)).containsExactly(3)
        assertThat(CampaignRules.availableTalentTiers(unitAt(900, listOf(tier1[0])), catalog)).containsExactly(2, 3)
        // Archétype sans talent (essaim) : aucun palier disponible.
        val essaim = RosterUnit(id = 0, archetypeId = "xylar_essaim", xp = 5_000)
        assertThat(CampaignRules.availableTalentTiers(essaim, catalog)).isEmpty()
        // Archétype inconnu : aucun palier.
        assertThat(CampaignRules.availableTalentTiers(RosterUnit(0, "inconnu", xp = 5_000), catalog)).isEmpty()
    }

    @Test
    fun `chooseTalent respecte les paliers debloques et les limites`() {
        val legionnaire = catalog.archetype("legionnaire")
        val t1 = legionnaire.talentsOfTier(1).map { it.id }
        val t2 = legionnaire.talentsOfTier(2).map { it.id }
        val t3 = legionnaire.talentsOfTier(3).map { it.id }
        val base = rich()

        // Aucun palier débloqué au niveau 1.
        assertThat(CampaignRules.chooseTalent(base, 0, t1[0], catalog)).isNull()
        // Unité ou talent inconnus.
        assertThat(CampaignRules.chooseTalent(base, 99, t1[0], catalog)).isNull()
        assertThat(CampaignRules.chooseTalent(base, 0, "legionnaire.inexistant", catalog)).isNull()
        assertThat(CampaignRules.chooseTalent(base, 0, "briseur.s1", catalog)).isNull()
        assertThat(CampaignRules.chooseTalent(base, 2, t1[0], catalog)).isNull() // l'éclaireur n'a pas ces talents

        // Niveau 2 (100 XP) : palier 1 disponible.
        val level2 = base.copy(roster = base.roster.map { if (it.id == 0) it.copy(xp = 100) else it })
        val afterT1 = CampaignRules.chooseTalent(level2, 0, t1[0], catalog)
        assertThat(afterT1).isNotNull()
        val chosen1 = notNull(afterT1)
        assertThat(unit(chosen1, 0).talents).containsExactly(t1[0])
        // Les autres unités ne changent pas.
        assertThat(unit(chosen1, 1).talents).isEmpty()
        assertThat(chosen1.squad).isEqualTo(level2.squad)
        // Même palier déjà choisi : refusé (même l'autre option ou le même talent).
        assertThat(CampaignRules.chooseTalent(chosen1, 0, t1[1], catalog)).isNull()
        assertThat(CampaignRules.chooseTalent(chosen1, 0, t1[0], catalog)).isNull()
        // Palier 2 non débloqué au niveau 2.
        assertThat(CampaignRules.chooseTalent(chosen1, 0, t2[0], catalog)).isNull()

        // Niveau 4 (380 XP) : palier 2 disponible, palier 3 non.
        val level4 = chosen1.copy(roster = chosen1.roster.map { if (it.id == 0) it.copy(xp = 380) else it })
        assertThat(CampaignRules.chooseTalent(level4, 0, t3[0], catalog)).isNull()
        val afterT2 = CampaignRules.chooseTalent(level4, 0, t2[1], catalog)
        assertThat(afterT2).isNotNull()
        val chosen2 = notNull(afterT2)
        assertThat(unit(chosen2, 0).talents).containsExactly(t1[0], t2[1])
        // Palier 1 et palier 2 déjà pourvus, palier 3 pas encore débloqué.
        assertThat(CampaignRules.chooseTalent(chosen2, 0, t1[1], catalog)).isNull()
        assertThat(CampaignRules.chooseTalent(chosen2, 0, t2[0], catalog)).isNull()
        assertThat(CampaignRules.chooseTalent(chosen2, 0, t3[0], catalog)).isNull()

        // Niveau 6 (900 XP) : palier 3 disponible, plafond de trois talents.
        val level6 = chosen2.copy(roster = chosen2.roster.map { if (it.id == 0) it.copy(xp = 900) else it })
        val afterT3 = CampaignRules.chooseTalent(level6, 0, t3[1], catalog)
        assertThat(afterT3).isNotNull()
        val chosen3 = notNull(afterT3)
        assertThat(unit(chosen3, 0).talents).containsExactly(t1[0], t2[1], t3[1])
        assertThat(CampaignRules.availableTalentTiers(unit(chosen3, 0), catalog)).isEmpty()
        // Plus de place : même un autre talent valide est refusé.
        assertThat(CampaignRules.chooseTalent(chosen3, 0, t3[0], catalog)).isNull()

        // Essaim : aucun talent choisissable.
        val withEssaim = rich(base.copy(roster = base.roster + RosterUnit(3, "xylar_essaim", xp = 900), nextUnitId = 4))
        assertThat(CampaignRules.chooseTalent(withEssaim, 3, "legionnaire.s1", catalog)).isNull()
        assertThat(CampaignRules.chooseTalent(withEssaim, 3, "xylar_essaim.s1", catalog)).isNull()
    }

    // --- Équipement --------------------------------------------------------------------------------

    @Test
    fun `upgradeEquipment achete les paliers successifs et debite les ressources`() {
        val legionnaire = catalog.archetype("legionnaire")
        val path = legionnaire.equipPaths.first { it.slot == EquipSlot.WEAPON }
        val cost2 = path.tiers[1].cost!!
        val cost3 = path.tiers[2].cost!!
        var state = rich()

        // Valeur par défaut : palier 1 sur les trois emplacements.
        assertThat(CampaignRules.equipTier(unit(state, 0), EquipSlot.WEAPON)).isEqualTo(1)
        assertThat(CampaignRules.equipTier(unit(state, 0), EquipSlot.ARMOR)).isEqualTo(1)
        assertThat(CampaignRules.equipTier(unit(state, 0), EquipSlot.MODULE)).isEqualTo(1)

        // Palier 2.
        val tier2 = CampaignRules.upgradeEquipment(state, 0, EquipSlot.WEAPON, catalog)
        assertThat(tier2).isNotNull()
        state = notNull(tier2)
        assertThat(CampaignRules.equipTier(unit(state, 0), EquipSlot.WEAPON)).isEqualTo(2)
        assertThat(unit(state, 0).equip).containsEntry(EquipSlot.WEAPON.name, 2)
        assertThat(state.credits).isEqualTo(10_000 - cost2.credits)
        assertThat(state.alloys).isEqualTo(1_000 - cost2.alloys)
        assertThat(state.cores).isEqualTo(1_000 - cost2.cores)
        // Les autres emplacements et les autres unités restent au palier 1.
        assertThat(CampaignRules.equipTier(unit(state, 0), EquipSlot.ARMOR)).isEqualTo(1)
        assertThat(unit(state, 1).equip).isEmpty()

        // Palier 3.
        val tier3 = CampaignRules.upgradeEquipment(state, 0, EquipSlot.WEAPON, catalog)
        assertThat(tier3).isNotNull()
        state = notNull(tier3)
        assertThat(CampaignRules.equipTier(unit(state, 0), EquipSlot.WEAPON)).isEqualTo(3)
        assertThat(state.credits).isEqualTo(10_000 - cost2.credits - cost3.credits)
        assertThat(state.alloys).isEqualTo(1_000 - cost2.alloys - cost3.alloys)
        assertThat(state.cores).isEqualTo(1_000 - cost2.cores - cost3.cores)

        // Palier maximal : refusé.
        assertThat(CampaignRules.upgradeEquipment(state, 0, EquipSlot.WEAPON, catalog)).isNull()

        // Les emplacements sont indépendants : armure et module s'améliorent aussi.
        val armored = notNull(CampaignRules.upgradeEquipment(state, 0, EquipSlot.ARMOR, catalog))
        assertThat(CampaignRules.equipTier(unit(armored, 0), EquipSlot.ARMOR)).isEqualTo(2)
        assertThat(CampaignRules.equipTier(unit(armored, 0), EquipSlot.WEAPON)).isEqualTo(3)
        val moduled = notNull(CampaignRules.upgradeEquipment(armored, 0, EquipSlot.MODULE, catalog))
        assertThat(CampaignRules.equipTier(unit(moduled, 0), EquipSlot.MODULE)).isEqualTo(2)
    }

    @Test
    fun `upgradeEquipment refuse les ressources insuffisantes, les unites inconnues et l'essaim`() {
        val path = catalog.archetype("legionnaire").equipPaths.first { it.slot == EquipSlot.ARMOR }
        val cost2 = path.tiers[1].cost!!
        val poor = CampaignRules.newCampaign().copy(credits = cost2.credits - 1, alloys = cost2.alloys, cores = cost2.cores)
        assertThat(CampaignRules.upgradeEquipment(poor, 0, EquipSlot.ARMOR, catalog)).isNull()
        val noAlloys = CampaignRules.newCampaign().copy(credits = cost2.credits, alloys = cost2.alloys - 1, cores = cost2.cores)
        assertThat(CampaignRules.upgradeEquipment(noAlloys, 0, EquipSlot.ARMOR, catalog)).isNull()
        val noCores = CampaignRules.newCampaign().copy(credits = cost2.credits, alloys = cost2.alloys, cores = cost2.cores - 1)
        assertThat(CampaignRules.upgradeEquipment(noCores, 0, EquipSlot.ARMOR, catalog)).isNull()
        // Exactement le coût : accepté, et les ressources tombent à zéro.
        val exact = CampaignRules.newCampaign().copy(credits = cost2.credits, alloys = cost2.alloys, cores = cost2.cores)
        val upgraded = CampaignRules.upgradeEquipment(exact, 0, EquipSlot.ARMOR, catalog)
        assertThat(upgraded).isNotNull()
        val paid = notNull(upgraded)
        assertThat(paid.credits).isZero()
        assertThat(paid.alloys).isZero()
        assertThat(paid.cores).isZero()
        // Unité inconnue.
        assertThat(CampaignRules.upgradeEquipment(rich(), 42, EquipSlot.ARMOR, catalog)).isNull()
        // Essaim : aucun équipement.
        val withEssaim = rich(
            CampaignRules.newCampaign().copy(
                roster = CampaignRules.newCampaign().roster + RosterUnit(3, "xylar_essaim"),
                nextUnitId = 4,
            ),
        )
        assertThat(CampaignRules.upgradeEquipment(withEssaim, 3, EquipSlot.WEAPON, catalog)).isNull()
        // equipTier borne les valeurs aberrantes d'une sauvegarde.
        val aberrant = RosterUnit(0, "legionnaire", equip = mapOf(EquipSlot.WEAPON.name to 99, EquipSlot.ARMOR.name to -2))
        assertThat(CampaignRules.equipTier(aberrant, EquipSlot.WEAPON)).isEqualTo(3)
        assertThat(CampaignRules.equipTier(aberrant, EquipSlot.ARMOR)).isEqualTo(1)
        assertThat(CampaignRules.equipTier(aberrant, EquipSlot.MODULE)).isEqualTo(1)
    }

    // --- Recrutement et escouade -------------------------------------------------------------------

    @Test
    fun `recruit debite le cout, ajoute l'unite au roster et a l'escouade s'il reste une place`() {
        val briseur = catalog.archetype("briseur")
        val cost = briseur.recruitCost!!
        val state = rich()
        val recruited = CampaignRules.recruit(state, "briseur", catalog)
        assertThat(recruited).isNotNull()
        val after = notNull(recruited)
        assertThat(after.roster.map { it.id }).containsExactly(0, 1, 2, 3)
        assertThat(unit(after, 3).archetypeId).isEqualTo("briseur")
        assertThat(unit(after, 3).xp).isZero()
        assertThat(unit(after, 3).talents).isEmpty()
        assertThat(unit(after, 3).equip).isEmpty()
        assertThat(after.nextUnitId).isEqualTo(4)
        assertThat(after.credits).isEqualTo(10_000 - cost.credits)
        assertThat(after.alloys).isEqualTo(1_000 - cost.alloys)
        assertThat(after.cores).isEqualTo(1_000 - cost.cores)
        // Ajouté à l'escouade (taille 3 < 5).
        assertThat(after.squad).containsExactly(0, 1, 2, 3)

        // Deuxième recrutement : l'escouade passe de 4 à 5 places.
        val second = CampaignRules.recruit(after, "xylar_grunt", catalog)
        assertThat(second).isNotNull()
        val withGrunt = notNull(second)
        assertThat(withGrunt.roster.map { it.id }).containsExactly(0, 1, 2, 3, 4)
        assertThat(withGrunt.squad).containsExactly(0, 1, 2, 3, 4)
        // Troisième recrutement : escouade pleine, l'unité reste au banc.
        val third = CampaignRules.recruit(withGrunt, "xylar_traqueur", catalog)
        assertThat(third).isNotNull()
        val withTraqueur = notNull(third)
        assertThat(withTraqueur.roster.map { it.id }).containsExactly(0, 1, 2, 3, 4, 5)
        assertThat(withTraqueur.squad).containsExactly(0, 1, 2, 3, 4)
        assertThat(unit(withTraqueur, 5).archetypeId).isEqualTo("xylar_traqueur")

        // Un archétype déjà présent au roster n'est pas recrutable une seconde fois.
        assertThat(CampaignRules.recruit(after, "briseur", catalog)).isNull()
        assertThat(CampaignRules.recruit(after, "legionnaire", catalog)).isNull()
        assertThat(CampaignRules.recruit(after, "sapeur", catalog)).isNull()
        assertThat(CampaignRules.recruit(after, "eclaireur", catalog)).isNull()
    }

    @Test
    fun `recruit refuse les archetypes non recrutables, les ressources insuffisantes et le roster plein`() {
        val base = rich()
        // Boss, essaim et archétype inconnu : jamais recrutables.
        listOf("xylar_reine", "xylar_essaim", "registre_monolithe", "archetype_inexistant").forEach { archetypeId ->
            assertThat(CampaignRules.recruit(base, archetypeId, catalog)).describedAs(archetypeId).isNull()
        }
        // Ressources insuffisantes (un seul manque).
        val cost = catalog.archetype("briseur").recruitCost!!
        assertThat(CampaignRules.recruit(base.copy(credits = cost.credits - 1), "briseur", catalog)).isNull()
        assertThat(CampaignRules.recruit(base.copy(alloys = cost.alloys - 1), "briseur", catalog)).isNull()
        assertThat(CampaignRules.recruit(base.copy(cores = cost.cores - 1), "briseur", catalog)).isNull()
        // Exactement le coût : accepté.
        val exact = CampaignRules.recruit(
            CampaignRules.newCampaign().copy(credits = cost.credits, alloys = cost.alloys, cores = cost.cores),
            "briseur", catalog,
        )
        assertThat(exact).isNotNull()
        val paid = notNull(exact)
        assertThat(paid.credits).isZero()
        assertThat(paid.alloys).isZero()
        assertThat(paid.cores).isZero()

        // Roster plein (8 unités) : le recrutement suivant est refusé.
        var state = base
        listOf("briseur", "xylar_grunt", "xylar_traqueur", "xylar_spondeur", "registre_sentinelle").forEach { archetypeId ->
            val next = CampaignRules.recruit(state, archetypeId, catalog)
            assertThat(next).describedAs("recrutement de $archetypeId").isNotNull()
            state = notNull(next)
        }
        assertThat(state.roster).hasSize(CampaignRules.MAX_ROSTER)
        assertThat(state.roster.map { it.archetypeId }).doesNotHaveDuplicates()
        assertThat(state.nextUnitId).isEqualTo(CampaignRules.MAX_ROSTER)
        assertThat(CampaignRules.recruit(state, "registre_archiveur", catalog)).isNull()
        // L'escouade n'a jamais dépassé MAX_SQUAD : les trois premiers recrutés y figurent, pas les suivants.
        assertThat(state.squad).hasSize(CampaignRules.MAX_SQUAD)
        assertThat(state.squad).containsExactly(0, 1, 2, 3, 4)
        // Tous les identifiants du roster restent uniques et inférieurs à nextUnitId.
        assertThat(state.roster.map { it.id }.toSet()).hasSize(CampaignRules.MAX_ROSTER)
        assertThat(state.roster.all { it.id < state.nextUnitId }).isTrue()
    }

    @Test
    fun `setSquad borne la composition et squadUnits conserve l'ordre`() {
        val state = rich()
        // Réordonnancement valide.
        val reordered = CampaignRules.setSquad(state, listOf(2, 0, 1))
        assertThat(reordered).isNotNull()
        val sorted = notNull(reordered)
        assertThat(sorted.squad).containsExactly(2, 0, 1)
        assertThat(CampaignRules.squadUnits(sorted).map { it.archetypeId })
            .containsExactly("eclaireur", "legionnaire", "sapeur")
        // Sous-ensemble valide.
        val partial = CampaignRules.setSquad(state, listOf(1))
        assertThat(partial).isNotNull()
        val single = notNull(partial)
        assertThat(single.squad).containsExactly(1)
        assertThat(CampaignRules.squadUnits(single).map { it.id }).containsExactly(1)

        // Liste vide, trop grande, doublons, identifiant inconnu : refusés.
        assertThat(CampaignRules.setSquad(state, emptyList())).isNull()
        assertThat(CampaignRules.setSquad(state, listOf(0, 1, 2, 3, 4, 5))).isNull()
        assertThat(CampaignRules.setSquad(state, listOf(0, 0, 1))).isNull()
        assertThat(CampaignRules.setSquad(state, listOf(0, 1, 99))).isNull()
        assertThat(CampaignRules.setSquad(state, listOf(-1))).isNull()
        // L'état d'origine n'est jamais modifié.
        assertThat(state.squad).containsExactly(0, 1, 2)

        // Exactement MAX_SQUAD unités du roster : accepté.
        val bigRoster = state.copy(
            roster = (0 until CampaignRules.MAX_SQUAD).map { RosterUnit(it, "legionnaire") },
            nextUnitId = CampaignRules.MAX_SQUAD,
        )
        val fullSquad = CampaignRules.setSquad(bigRoster, (0 until CampaignRules.MAX_SQUAD).toList())
        assertThat(fullSquad).isNotNull()
        assertThat(notNull(fullSquad).squad).hasSize(CampaignRules.MAX_SQUAD)

        // squadUnits ignore les identifiants orphelins.
        val orphan = state.copy(squad = listOf(2, 77, 0))
        assertThat(CampaignRules.squadUnits(orphan).map { it.id }).containsExactly(2, 0)
    }

    // --- Missions et résultats ---------------------------------------------------------------------

    @Test
    fun `nextMission suit missionIndex et renvoie null en fin de campagne`() {
        val state = CampaignRules.newCampaign()
        assertThat(CampaignRules.nextMission(state, catalog)?.id).isEqualTo(catalog.missionsTriees().first().id)
        assertThat(CampaignRules.nextMission(state, catalog)?.index).isZero()
        for (mission in catalog.missionsTriees()) {
            val advanced = state.copy(missionIndex = mission.index)
            assertThat(CampaignRules.nextMission(advanced, catalog)).isEqualTo(mission)
        }
        val finished = state.copy(missionIndex = catalog.missions.size)
        assertThat(CampaignRules.nextMission(finished, catalog)).isNull()
        assertThat(CampaignRules.nextMission(state.copy(missionIndex = 99), catalog)).isNull()
    }

    @Test
    fun `applyMissionResult en victoire accorde butin et XP selon les eliminations et la survie`() {
        val mission = catalog.missionsTriees().first()
        val rewards = mission.rewards
        val state = rich()
        val squad = CampaignRules.squadUnits(state)
        assertThat(squad).hasSize(mission.squadSize)
        val initial = BattleFactory.mission(catalog, squad, mission)

        // L'unité 1 (roster 0) a fait 2 éliminations, l'unité 2 (roster 1) une seule, l'unité 3 (roster 2) est détruite.
        val units = initial.units + (3 to initial.units.getValue(3).copy(hp = 0))
        val battle = initial.copy(
            units = units,
            outcome = BattleOutcome.VICTORY,
            stats = mapOf(
                1 to UnitBattleStats(kills = 2, damageDealt = 20),
                2 to UnitBattleStats(kills = 1, damageDealt = 10),
                3 to UnitBattleStats(damageDealt = 4),
            ),
        )
        val result = CampaignRules.applyMissionResult(catalog, state, mission, battle)

        assertThat(result.victory).isTrue()
        assertThat(result.creditsGained).isEqualTo(rewards.credits)
        assertThat(result.alloysGained).isEqualTo(rewards.alloys)
        assertThat(result.coresGained).isEqualTo(rewards.cores)
        assertThat(result.state.credits).isEqualTo(state.credits + rewards.credits)
        assertThat(result.state.alloys).isEqualTo(state.alloys + rewards.alloys)
        assertThat(result.state.cores).isEqualTo(state.cores + rewards.cores)
        assertThat(result.state.missionIndex).isEqualTo(mission.index + 1)
        assertThat(result.state.completedMissions).containsExactly(mission.id)
        // L'escouade, le roster et les identifiants ne changent pas.
        assertThat(result.state.squad).isEqualTo(state.squad)
        assertThat(result.state.nextUnitId).isEqualTo(state.nextUnitId)
        assertThat(result.state.roster.map { it.id }).containsExactlyElementsOf(state.roster.map { it.id })

        // XP : base + éliminations + objectif ; 60 % (arrondi bas) pour l'unité détruite.
        val fullA = rewards.xpBase + rewards.xpKill * 2 + rewards.xpObjective
        val fullB = rewards.xpBase + rewards.xpKill * 1 + rewards.xpObjective
        val fullC = rewards.xpBase + rewards.xpObjective
        val expectedC = fullC * 60 / 100
        assertThat(unit(result.state, 0).xp).isEqualTo(fullA)
        assertThat(unit(result.state, 1).xp).isEqualTo(fullB)
        assertThat(unit(result.state, 2).xp).isEqualTo(expectedC)
        assertThat(result.xpGains.map { it.unitId }).containsExactly(0, 1, 2)
        assertThat(result.xpGains[0].xp).isEqualTo(fullA)
        assertThat(result.xpGains[0].newLevel).isEqualTo(CampaignRules.levelOf(fullA))
        assertThat(result.xpGains[0].leveledUp).isEqualTo(CampaignRules.levelOf(fullA) > 1)
        assertThat(result.xpGains[1].xp).isEqualTo(fullB)
        assertThat(result.xpGains[2].xp).isEqualTo(expectedC)
        assertThat(result.xpGains[2].newLevel).isEqualTo(1)
        assertThat(result.xpGains[2].leveledUp).isFalse()
        assertThat(result.leveledUpUnitIds).isEqualTo(
            result.xpGains.filter { it.leveledUp }.map { it.unitId },
        )
        assertThat(result.leveledUpUnitIds).doesNotContain(2)
        // L'unité détruite reste au roster (blessée, pas perdue).
        assertThat(result.state.roster).hasSize(3)

        // La montée de niveau ouvre le palier 1 de talent pour les survivants assez expérimentés.
        result.xpGains.filter { it.leveledUp }.forEach { gain ->
            val veteran = unit(result.state, gain.unitId)
            assertThat(CampaignRules.availableTalentTiers(veteran, catalog)).contains(1)
        }
    }

    @Test
    fun `applyMissionResult gere les unites retirees de la bataille apres destruction`() {
        val mission = catalog.missionsTriees().first()
        val rewards = mission.rewards
        val state = CampaignRules.newCampaign()
        val initial = BattleFactory.mission(catalog, CampaignRules.squadUnits(state), mission)
        // Les règles retirent l'unité détruite (identifiant 3) de battle.units.
        val battle = initial.copy(
            units = initial.units.filterKeys { it != 3 },
            outcome = BattleOutcome.VICTORY,
        )
        val result = CampaignRules.applyMissionResult(catalog, state, mission, battle)
        assertThat(result.victory).isTrue()
        // L'unité manquante est considérée comme déployée puis détruite : 60 % de l'XP de base + objectif.
        val expectedDestroyed = (rewards.xpBase + rewards.xpObjective) * 60 / 100
        assertThat(result.xpGains.map { it.unitId }).containsExactly(0, 1, 2)
        assertThat(unit(result.state, 2).xp).isEqualTo(expectedDestroyed)
        // Les survivants touchent l'XP complet (sans élimination).
        val full = rewards.xpBase + rewards.xpObjective
        assertThat(unit(result.state, 0).xp).isEqualTo(full)
        assertThat(unit(result.state, 1).xp).isEqualTo(full)
    }

    @Test
    fun `applyMissionResult en defaite ne donne ni butin ni progression de mission`() {
        val mission = catalog.missionsTriees().first()
        val rewards = mission.rewards
        val state = rich()
        val initial = BattleFactory.mission(catalog, CampaignRules.squadUnits(state), mission)
        val units = initial.units + (3 to initial.units.getValue(3).copy(hp = 0))
        val battle = initial.copy(
            units = units,
            outcome = BattleOutcome.DEFEAT,
            stats = mapOf(1 to UnitBattleStats(kills = 2)),
        )
        val result = CampaignRules.applyMissionResult(catalog, state, mission, battle)
        assertThat(result.victory).isFalse()
        assertThat(result.creditsGained).isZero()
        assertThat(result.alloysGained).isZero()
        assertThat(result.coresGained).isZero()
        assertThat(result.state.credits).isEqualTo(state.credits)
        assertThat(result.state.alloys).isEqualTo(state.alloys)
        assertThat(result.state.cores).isEqualTo(state.cores)
        assertThat(result.state.missionIndex).isEqualTo(state.missionIndex)
        assertThat(result.state.completedMissions).isEmpty()
        // Les survivants reçoivent 25 % de l'XP de base (arrondi bas), les unités détruites rien.
        val survivorXp = rewards.xpBase * 25 / 100
        assertThat(unit(result.state, 0).xp).isEqualTo(survivorXp)
        assertThat(unit(result.state, 1).xp).isEqualTo(survivorXp)
        assertThat(unit(result.state, 2).xp).isZero()
        assertThat(result.xpGains.map { it.unitId }).containsExactly(0, 1, 2)
        assertThat(result.xpGains.map { it.xp }).containsExactly(survivorXp, survivorXp, 0)
        assertThat(result.leveledUpUnitIds).isEmpty()
        assertThat(result.state.roster).isEqualTo(
            state.roster.mapIndexed { index, member -> if (index < 2) member.copy(xp = survivorXp) else member },
        )
    }

    @Test
    fun `applyMissionResult n'ajoute pas deux fois une mission deja accomplie`() {
        val mission = catalog.missionsTriees().first()
        val state = CampaignRules.newCampaign()
        val initial = BattleFactory.mission(catalog, CampaignRules.squadUnits(state), mission)
        val victory = initial.copy(outcome = BattleOutcome.VICTORY)
        val first = CampaignRules.applyMissionResult(catalog, state, mission, victory)
        assertThat(first.state.completedMissions).containsExactly(mission.id)
        assertThat(first.state.missionIndex).isEqualTo(1)
        // Rejouer la même mission (victoire) : l'index ne recule pas et l'ID n'est pas dupliqué.
        val replayState = first.state.copy(credits = 0, alloys = 0, cores = 0)
        val replayBattle = BattleFactory.mission(catalog, CampaignRules.squadUnits(replayState), mission)
            .copy(outcome = BattleOutcome.VICTORY)
        val replay = CampaignRules.applyMissionResult(catalog, replayState, mission, replayBattle)
        assertThat(replay.state.completedMissions).containsExactly(mission.id)
        assertThat(replay.state.missionIndex).isEqualTo(1)
        assertThat(replay.creditsGained).isEqualTo(mission.rewards.credits)
        // Une défaite sur une mission déjà accomplie ne modifie pas l'index.
        val defeat = replayState.copy(missionIndex = 2)
        val defeatBattle = BattleFactory.mission(catalog, CampaignRules.squadUnits(defeat), mission)
            .copy(outcome = BattleOutcome.DEFEAT)
        val defeatResult = CampaignRules.applyMissionResult(catalog, defeat, mission, defeatBattle)
        assertThat(defeatResult.state.missionIndex).isEqualTo(2)
        assertThat(defeatResult.state.completedMissions).containsExactly(mission.id)

        // Progression complète : enchaîner les dix missions mène à missionIndex = 10 et nextMission null.
        var progress = CampaignRules.newCampaign()
        for (expected in catalog.missionsTriees()) {
            val next = CampaignRules.nextMission(progress, catalog)
            assertThat(next).isNotNull()
            val missionToPlay = next ?: error("mission attendue ${expected.id}")
            assertThat(missionToPlay.id).isEqualTo(expected.id)
            val alreadyDone = progress.completedMissions.contains(missionToPlay.id)
            val battle = BattleFactory.mission(catalog, CampaignRules.squadUnits(progress), missionToPlay)
                .copy(outcome = BattleOutcome.VICTORY)
            progress = CampaignRules.applyMissionResult(catalog, progress, missionToPlay, battle).state
            assertThat(progress.missionIndex).isEqualTo(expected.index + 1)
            assertThat(progress.completedMissions).doesNotHaveDuplicates()
            if (!alreadyDone) {
                assertThat(progress.completedMissions).contains(missionToPlay.id)
            }
        }
        assertThat(progress.missionIndex).isEqualTo(catalog.missions.size)
        assertThat(progress.completedMissions).hasSize(catalog.missions.size)
        assertThat(CampaignRules.nextMission(progress, catalog)).isNull()
        // Les dix missions accomplies rapportent l'essentiel du butin cumulé.
        val totalCredits = catalog.missions.sumOf { it.rewards.credits }
        assertThat(progress.credits).isEqualTo(totalCredits)
    }

    // --- Campagne liée à la bataille : intégration légère ------------------------------------------

    @Test
    fun `un veteran equipe et talentueux se deploie avec ses bonus en mission`() {
        val mission = catalog.missionsTriees().first()
        // Légionnaire niveau 6 : talents de palier 1 et 3, arme et armure au palier 2.
        var state = rich()
        state = state.copy(roster = state.roster.map { if (it.id == 0) it.copy(xp = 900) else it })
        state = notNull(CampaignRules.chooseTalent(state, 0, "legionnaire.s1", catalog))
        state = notNull(CampaignRules.chooseTalent(state, 0, "legionnaire.v1", catalog))
        state = notNull(CampaignRules.upgradeEquipment(state, 0, EquipSlot.WEAPON, catalog))
        state = notNull(CampaignRules.upgradeEquipment(state, 0, EquipSlot.ARMOR, catalog))
        val battle = BattleFactory.mission(catalog, CampaignRules.squadUnits(state), mission)
        val leader = battle.units.values.first { it.tags.contains("chef") }
        assertThat(leader.side).isEqualTo(Side.PLAYER)
        assertThat(leader.archetypeId).isEqualTo("legionnaire")
        assertThat(leader.tags).contains("roster:0")
        // Arme 4 + 1 (talent s1) + 1 (arme palier 2) = 6.
        assertThat(leader.weapon.power).isEqualTo(6)
        // PV 10 + 3 (armure palier 2) + 4 (talent v1) = 17 ; armure 1 + 1 (v1) = 2.
        assertThat(leader.maxHp).isEqualTo(17)
        assertThat(leader.hp).isEqualTo(17)
        assertThat(leader.armor).isEqualTo(2)
        assertThat(leader.abilityIds).containsExactly("suppression_salvo")
        // Les réserves de réaction proviennent de la mission, pas de l'équipement.
        assertThat(battle.reactionMax[Side.PLAYER])
            .isEqualTo(3 + (mission.reactionBonus[Side.PLAYER] ?: 0))

        // Second vétéran : bouclier cinétique (talent s2 de palier 1) avec un profil niveau 2.
        var shielded = rich()
        shielded = shielded.copy(roster = shielded.roster.map { if (it.id == 0) it.copy(xp = 100) else it })
        shielded = notNull(CampaignRules.chooseTalent(shielded, 0, "legionnaire.s2", catalog))
        val shieldedBattle = BattleFactory.mission(catalog, CampaignRules.squadUnits(shielded), mission)
        val warden = shieldedBattle.units.values.first { it.tags.contains("chef") }
        assertThat(warden.maxShield).isEqualTo(3)
        assertThat(warden.shield).isEqualTo(3)
        assertThat(warden.shieldRegen).isEqualTo(1)
        assertThat(warden.maxHp).isEqualTo(10)
        assertThat(warden.weapon.power).isEqualTo(4)
    }
}
