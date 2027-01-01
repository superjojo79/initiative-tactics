package io.github.superjojo79.initiative.engine.campaign

import io.github.superjojo79.initiative.engine.catalog.Catalogue
import io.github.superjojo79.initiative.engine.catalog.EquipSlot
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Tests de validation et de compatibilité de `CampaignIo` (sauvegarde locale de la campagne). */
class CampaignIoTest {

    /** Sauvegarde valide du format v1 telle que produite par l'application avant renforcement. */
    private val fixtureV1 = """
        {"version":1,"missionIndex":2,"roster":[{"id":0,"archetypeId":"legionnaire","name":null,
        "xp":240,"talents":["legionnaire.s1"],"equip":{"WEAPON":2}},{"id":1,"archetypeId":"sapeur",
        "name":null,"xp":40,"talents":[],"equip":{}},{"id":2,"archetypeId":"eclaireur","name":null,
        "xp":130,"talents":[],"equip":{}},{"id":3,"archetypeId":"briseur","name":null,"xp":0,
        "talents":[],"equip":{}}],"squad":[0,1,2,3],"credits":450,"alloys":120,"cores":30,
        "completedMissions":["m01_avant_poste","m02_embuscade_asteroide"],"nextUnitId":4}
    """.trimIndent().replace("\n", "")

    private fun validState(): CampaignState = CampaignRules.newCampaign()

    /** Construit un état valide à [rosterSize] unités (identifiants 0..rosterSize-1). */
    private fun stateWithRoster(rosterSize: Int, archetypeId: String = "legionnaire"): CampaignState {
        val archetypes = listOf("legionnaire", "sapeur", "eclaireur", "briseur")
        val roster = (0 until rosterSize).map { index ->
            RosterUnit(id = index, archetypeId = if (index == 0) archetypeId else archetypes[index % archetypes.size])
        }
        return CampaignState(
            version = CampaignIo.VERSION,
            missionIndex = 0,
            roster = roster,
            squad = listOf(0),
            credits = 0,
            alloys = 0,
            cores = 0,
            completedMissions = emptyList(),
            nextUnitId = rosterSize,
        )
    }

    @Test
    fun `une sauvegarde valide du format v1 reste relisible`() {
        val decoded = CampaignIo.decode(fixtureV1)
        assertThat(decoded).isNotNull()
        val state = decoded ?: error("sauvegarde v1 attendue valide")
        assertThat(state.version).isEqualTo(1)
        assertThat(state.missionIndex).isEqualTo(2)
        assertThat(state.roster.map { it.id }).containsExactly(0, 1, 2, 3)
        assertThat(state.roster.map { it.archetypeId })
            .containsExactly("legionnaire", "sapeur", "eclaireur", "briseur")
        assertThat(state.roster.first().xp).isEqualTo(240)
        assertThat(state.roster.first().talents).containsExactly("legionnaire.s1")
        assertThat(state.roster.first().equip).containsEntry("WEAPON", 2)
        assertThat(state.squad).containsExactly(0, 1, 2, 3)
        assertThat(state.credits).isEqualTo(450)
        assertThat(state.alloys).isEqualTo(120)
        assertThat(state.cores).isEqualTo(30)
        assertThat(state.completedMissions)
            .containsExactly("m01_avant_poste", "m02_embuscade_asteroide")
        assertThat(state.nextUnitId).isEqualTo(4)
        // Le ré-encodage conserve exactement le format existant.
        assertThat(CampaignIo.encode(state)).isEqualTo(fixtureV1)
    }

    @Test
    fun `une campagne neuve et une campagne recrutee restent relisibles`() {
        val fresh = validState()
        assertThat(CampaignIo.isValid(fresh)).isTrue()
        assertThat(CampaignIo.decode(CampaignIo.encode(fresh))).isEqualTo(fresh)

        val rich = fresh.copy(credits = 100_000, alloys = 100_000, cores = 100_000)
        val recruited = CampaignRules.recruit(rich, "briseur", Catalogue.jeu) ?: error("recrutement attendu")
        val leveled = recruited.copy(roster = recruited.roster.map { if (it.id == 0) it.copy(xp = 900) else it })
        val withTalent = CampaignRules.chooseTalent(leveled, 0, "legionnaire.s1", Catalogue.jeu)
            ?: error("talent attendu")
        val withEquip = CampaignRules.upgradeEquipment(withTalent, 0, EquipSlot.WEAPON, Catalogue.jeu)
            ?: error("équipement attendu")
        assertThat(CampaignIo.isValid(withEquip)).isTrue()
        assertThat(CampaignIo.decode(CampaignIo.encode(withEquip))).isEqualTo(withEquip)
    }

    @Test
    fun `la taille du roster est bornee par MAX_ROSTER`() {
        val max = stateWithRoster(CampaignRules.MAX_ROSTER)
        assertThat(CampaignIo.isValid(max)).isTrue()
        assertThat(CampaignIo.decode(CampaignIo.encode(max))).isEqualTo(max)

        val tooBig = stateWithRoster(CampaignRules.MAX_ROSTER + 1)
        assertThat(CampaignIo.isValid(tooBig)).isFalse()
        assertThat(CampaignIo.decode(CampaignIo.encode(tooBig))).isNull()
    }

    @Test
    fun `un identifiant d archetype inconnu ou vide invalide la sauvegarde`() {
        val valid = stateWithRoster(4)
        assertThat(CampaignIo.isValid(valid)).isTrue()

        val unknown = stateWithRoster(4, archetypeId = "archetype_inexistant")
        assertThat(CampaignIo.isValid(unknown)).isFalse()
        assertThat(CampaignIo.decode(CampaignIo.encode(unknown))).isNull()

        val blank = stateWithRoster(4, archetypeId = "")
        assertThat(CampaignIo.isValid(blank)).isFalse()
        assertThat(CampaignIo.decode(CampaignIo.encode(blank))).isNull()

        // Un archétype du catalogue non standard (Xylar) reste un identifiant du catalogue.
        val known = stateWithRoster(4, archetypeId = "xylar_grunt")
        assertThat(CampaignIo.isValid(known)).isTrue()
    }

    @Test
    fun `une sauvegarde corrompue ou vide est rejetee sans exception`() {
        assertThat(CampaignIo.decode("")).isNull()
        assertThat(CampaignIo.decode("   ")).isNull()
        assertThat(CampaignIo.decode("{")).isNull()
        assertThat(CampaignIo.decode("[]")).isNull()
        assertThat(CampaignIo.decode("""{"version":99}""")).isNull()
    }
}
