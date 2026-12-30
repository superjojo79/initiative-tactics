package io.github.superjojo79.initiative.ui

import io.github.superjojo79.initiative.engine.catalog.Catalogue
import io.github.superjojo79.initiative.engine.model.Action
import io.github.superjojo79.initiative.engine.model.AttackPreview
import io.github.superjojo79.initiative.engine.model.BattleOutcome
import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.engine.model.Battlefield
import io.github.superjojo79.initiative.engine.model.DamageKind
import io.github.superjojo79.initiative.engine.model.Faction
import io.github.superjojo79.initiative.engine.model.Hex
import io.github.superjojo79.initiative.engine.model.PendingDecision.AfterMove
import io.github.superjojo79.initiative.engine.model.ReactionOption
import io.github.superjojo79.initiative.engine.model.ReactionType
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.model.TerrainType
import io.github.superjojo79.initiative.engine.model.Tile
import io.github.superjojo79.initiative.engine.model.UnitState
import io.github.superjojo79.initiative.engine.model.Weapon
import io.github.superjojo79.initiative.engine.text.Loc
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Tests des fonctions pures de logique d'interface de bataille (sans Android). */
class BattleLogicTest {

    private val catalog = Catalogue.jeu
    private val sampleArchetype = catalog.archetypes.values.first()
    private val origin = Hex(0, 0)
    private val otherHex = Hex(1, 0)
    private val farHex = Hex(2, 0)

    private fun testWeapon(): Weapon = Weapon(
        id = "w_test",
        name = Loc("Arme test", "Test weapon"),
        kind = DamageKind.SHOT,
        power = 3,
        minRange = 1,
        maxRange = 3,
    )

    private fun unit(id: Int, side: Side, hex: Hex, hp: Int = 10): UnitState = UnitState(
        id = id,
        archetypeId = sampleArchetype.id,
        faction = if (side == Side.PLAYER) Faction.CONCORDE else Faction.XYLAR,
        side = side,
        pos = hex,
        hp = hp,
        maxHp = 10,
        armor = 0,
        move = 3,
        sight = 5,
        initiative = 5,
        pa = 2,
        weapon = testWeapon(),
    )

    private fun state(
        units: Map<Int, UnitState> = emptyMap(),
        activeSide: Side = Side.PLAYER,
        activeUnitId: Int? = null,
        outcome: BattleOutcome? = null,
        pending: AfterMove? = null,
    ): BattleState = BattleState(
        battlefield = Battlefield(
            width = 5,
            height = 3,
            tiles = listOf(origin, otherHex, farHex).associateWith { Tile(TerrainType.PLAIN) },
        ),
        units = units,
        nextUnitId = units.size + 1,
        nextFeatureId = 1,
        round = 1,
        firstSide = Side.PLAYER,
        activeSide = activeSide,
        activeUnitId = activeUnitId,
        reactionPoints = mapOf(Side.PLAYER to 2, Side.ENEMY to 2),
        reactionMax = mapOf(Side.PLAYER to 2, Side.ENEMY to 2),
        pending = pending,
        outcome = outcome,
    )

    @Test
    fun `silhouetteOf couvre chaque branche et un archetype nul`() {
        assertEquals(UnitSilhouette.RANGED, silhouetteOf(null))
        assertEquals(UnitSilhouette.BOSS, silhouetteOf(sampleArchetype.copy(boss = true)))
        assertEquals(
            UnitSilhouette.SHIELD,
            silhouetteOf(sampleArchetype.copy(boss = false, shield = 4)),
        )
        assertEquals(
            UnitSilhouette.HEAVY,
            silhouetteOf(sampleArchetype.copy(boss = false, shield = 0, armor = 3, maxHp = 10)),
        )
        assertEquals(
            UnitSilhouette.HEAVY,
            silhouetteOf(sampleArchetype.copy(boss = false, shield = 0, armor = 0, maxHp = 20)),
        )
        val meleeWeapon = sampleArchetype.weapon.copy(maxRange = 1)
        assertEquals(
            UnitSilhouette.MELEE,
            silhouetteOf(
                sampleArchetype.copy(
                    boss = false,
                    shield = 0,
                    armor = 0,
                    maxHp = 10,
                    move = 2,
                    weapon = meleeWeapon,
                ),
            ),
        )
        assertEquals(
            UnitSilhouette.SCOUT,
            silhouetteOf(
                sampleArchetype.copy(
                    boss = false,
                    shield = 0,
                    armor = 0,
                    maxHp = 10,
                    move = 5,
                    weapon = sampleArchetype.weapon.copy(maxRange = 3),
                ),
            ),
        )
        assertEquals(
            UnitSilhouette.RANGED,
            silhouetteOf(
                sampleArchetype.copy(
                    boss = false,
                    shield = 0,
                    armor = 0,
                    maxHp = 10,
                    move = 2,
                    weapon = sampleArchetype.weapon.copy(maxRange = 3),
                ),
            ),
        )
    }

    @Test
    fun `previewLines signale un apercu indisponible`() {
        val lines = previewLines(null, "Cible X")
        assertEquals(listOf("Cible : Cible X", "Aperçu indisponible."), lines)
    }

    @Test
    fun `previewLines detaille degats PV restants et elimination`() {
        val preview = AttackPreview(
            targetUnitId = 2,
            targetHex = otherHex,
            power = 6,
            cover = 1,
            reduction = 1,
            armor = 2,
            shieldDamage = 2,
            hpDamage = 3,
            lethal = true,
            targetMaxHp = 5,
            targetHpAfter = 0,
        )
        val lines = previewLines(preview, "Beta")
        assertTrue(lines[0] == "Cible : Beta")
        assertTrue(lines.any { it == "Dégâts : 5 (bouclier 2, PV 3)" }, "ligne de dégâts absente : $lines")
        assertTrue(lines.any { it.contains("Puissance 6") && it.contains("Couvert 1") && it.contains("Armure 2") })
        assertTrue(lines.any { it == "PV après : 0 / 5" })
        assertTrue(lines.any { it == "Élimination garantie" })
    }

    @Test
    fun `previewLines omet les lignes PV et elimination si non pertinentes`() {
        val preview = AttackPreview(
            targetUnitId = 2,
            targetHex = otherHex,
            power = 2,
            cover = 0,
            reduction = 0,
            armor = 0,
            shieldDamage = 0,
            hpDamage = 1,
            lethal = false,
        )
        val lines = previewLines(preview, "Beta")
        assertFalse(lines.any { it.startsWith("PV après") })
        assertFalse(lines.any { it == "Élimination garantie" })
        assertEquals("Dégâts : 1 (bouclier 0, PV 1)", lines[1])
    }

    @Test
    fun `reactionOptionDetails resume cout et effets`() {
        assertEquals(
            "Coût 1 pt",
            reactionOptionDetails(ReactionOption(unitId = 1, type = ReactionType.OVERWATCH, cost = 1)),
        )
        assertEquals(
            "Coût 2 pts · Puissance 3 · Portée 4",
            reactionOptionDetails(
                ReactionOption(unitId = 1, type = ReactionType.OVERWATCH, cost = 2, power = 3, rangeMax = 4),
            ),
        )
        assertEquals(
            "Coût 1 pt · Réduction 2 · Bouclier +3",
            reactionOptionDetails(
                ReactionOption(unitId = 1, type = ReactionType.DODGE, cost = 1, reduction = 2, shieldGain = 3),
            ),
        )
    }

    @Test
    fun `resetUiAfterAction conserve le journal et recale la selection`() {
        val stale = BattleUiState(
            selectedUnitId = 9,
            selectedAbilityId = "x",
            interactMode = true,
            pendingConfirm = PendingConfirmation.Ability(
                abilityAction = Action.UseAbility(1, "x", otherHex),
                targetHex = otherHex,
                abilityName = "X",
                targetName = "Y",
                description = "",
            ),
            showLog = true,
        )
        val playerState = state(activeSide = Side.PLAYER, activeUnitId = 3)
        val afterPlayer = resetUiAfterAction(stale, playerState)
        assertEquals(3, afterPlayer.selectedUnitId)
        assertNull(afterPlayer.selectedAbilityId)
        assertFalse(afterPlayer.interactMode)
        assertNull(afterPlayer.pendingConfirm)
        assertTrue(afterPlayer.showLog)

        val enemyState = state(activeSide = Side.ENEMY, activeUnitId = 3)
        assertNull(resetUiAfterAction(stale, enemyState).selectedUnitId)
    }

    @Test
    fun `decideHexTap ignore si la bataille est terminee ou en attente de decision`() {
        val done = state(outcome = BattleOutcome.VICTORY)
        assertEquals(
            TapDecision.Ignore,
            decideHexTap(done, BattleUiState(), BattleHighlights(), origin, catalog),
        )
        val pending = state(pending = AfterMove(Side.PLAYER, movedUnitId = 1, options = emptyList()))
        assertEquals(
            TapDecision.Ignore,
            decideHexTap(pending, BattleUiState(), BattleHighlights(), origin, catalog),
        )
        val enemyTurn = state(activeSide = Side.ENEMY)
        assertEquals(
            TapDecision.Ignore,
            decideHexTap(enemyTurn, BattleUiState(), BattleHighlights(), origin, catalog),
        )
    }

    @Test
    fun `decideHexTap selectionne puis deselectionne une unite activable`() {
        val player = unit(1, Side.PLAYER, origin)
        val st = state(units = mapOf(1 to player), activeSide = Side.PLAYER, activeUnitId = null)
        val highlights = BattleHighlights(activatableUnitIds = listOf(1))

        assertEquals(
            TapDecision.SelectUnit(1),
            decideHexTap(st, BattleUiState(), highlights, origin, catalog),
        )
        assertEquals(
            TapDecision.Deselect,
            decideHexTap(st, BattleUiState(selectedUnitId = 1), highlights, origin, catalog),
        )
        // Une autre case sans unité activable est ignorée.
        assertEquals(
            TapDecision.Ignore,
            decideHexTap(st, BattleUiState(), highlights, otherHex, catalog),
        )
    }

    @Test
    fun `decideHexTap demande confirmation pour une attaque avec apercu`() {
        val acting = unit(1, Side.PLAYER, origin)
        val target = unit(2, Side.ENEMY, otherHex)
        val st = state(units = mapOf(1 to acting, 2 to target), activeSide = Side.PLAYER, activeUnitId = 1)
        val highlights = BattleHighlights(
            reachable = setOf(otherHex),
            attackTargets = setOf(otherHex),
        )
        val preview = AttackPreview(
            targetUnitId = 2,
            targetHex = otherHex,
            power = 4,
            cover = 0,
            reduction = 0,
            armor = 1,
            shieldDamage = 1,
            hpDamage = 2,
            lethal = false,
        )
        var previewCalls = 0
        val decision = decideHexTap(
            state = st,
            ui = BattleUiState(selectedUnitId = 1),
            highlights = highlights,
            hex = otherHex,
            catalog = catalog,
            targetName = { "Cible test" },
            preview = { _, _ ->
                previewCalls++
                preview
            },
        )
        assertTrue(decision is TapDecision.Confirm, "une attaque doit demander confirmation : $decision")
        val pending = (decision as TapDecision.Confirm).pending
        assertTrue(pending is PendingConfirmation.Attack)
        pending as PendingConfirmation.Attack
        assertEquals(Action.Attack(1, otherHex), pending.action)
        assertEquals(otherHex, pending.targetHex)
        assertEquals("Cible test", pending.targetName)
        assertEquals(preview, pending.preview)
        assertEquals(1, previewCalls)
    }

    @Test
    fun `decideHexTap tolerate un apercu qui echoue`() {
        val acting = unit(1, Side.PLAYER, origin)
        val st = state(units = mapOf(1 to acting), activeSide = Side.PLAYER, activeUnitId = 1)
        val highlights = BattleHighlights(attackTargets = setOf(otherHex))
        val decision = decideHexTap(
            state = st,
            ui = BattleUiState(),
            highlights = highlights,
            hex = otherHex,
            catalog = catalog,
            preview = { _, _ -> error("boom") },
        )
        assertTrue(decision is TapDecision.Confirm)
        val pending = (decision as TapDecision.Confirm).pending as PendingConfirmation.Attack
        assertNull(pending.preview)
    }

    @Test
    fun `decideHexTap applique directement un deplacement`() {
        val acting = unit(1, Side.PLAYER, origin)
        val st = state(units = mapOf(1 to acting), activeSide = Side.PLAYER, activeUnitId = 1)
        val highlights = BattleHighlights(reachable = setOf(otherHex))
        assertEquals(
            TapDecision.Apply(Action.Move(1, otherHex)),
            decideHexTap(st, BattleUiState(), highlights, otherHex, catalog),
        )
        assertEquals(
            TapDecision.Ignore,
            decideHexTap(st, BattleUiState(), highlights, farHex, catalog),
        )
    }

    @Test
    fun `decideHexTap confirme une aptitude ciblee avec son nom localise`() {
        val acting = unit(1, Side.PLAYER, origin)
        val st = state(units = mapOf(1 to acting), activeSide = Side.PLAYER, activeUnitId = 1)
        val abilityId = catalog.abilities.keys.first()
        val abilityName = catalog.abilities.getValue(abilityId).name.fr
        val highlights = BattleHighlights(abilityTargets = setOf(otherHex))
        val decision = decideHexTap(
            state = st,
            ui = BattleUiState(selectedAbilityId = abilityId),
            highlights = highlights,
            hex = otherHex,
            catalog = catalog,
            targetName = { "Zone" },
        )
        assertTrue(decision is TapDecision.Confirm)
        val pending = (decision as TapDecision.Confirm).pending as PendingConfirmation.Ability
        assertEquals(Action.UseAbility(1, abilityId, otherHex), pending.action)
        assertEquals(abilityName, pending.abilityName)
        assertEquals("Zone", pending.targetName)
        // Une case hors cibles est ignorée.
        assertEquals(
            TapDecision.Ignore,
            decideHexTap(
                st,
                BattleUiState(selectedAbilityId = abilityId),
                highlights,
                farHex,
                catalog,
            ),
        )
    }

    @Test
    fun `decideHexTap applique une interaction en mode interagir`() {
        val acting = unit(1, Side.PLAYER, origin)
        val st = state(units = mapOf(1 to acting), activeSide = Side.PLAYER, activeUnitId = 1)
        val highlights = BattleHighlights(interactTargets = setOf(otherHex))
        assertEquals(
            TapDecision.Apply(Action.Interact(1, otherHex)),
            decideHexTap(st, BattleUiState(interactMode = true), highlights, otherHex, catalog),
        )
        assertEquals(
            TapDecision.Ignore,
            decideHexTap(st, BattleUiState(interactMode = true), highlights, farHex, catalog),
        )
    }

    @Test
    fun `decideHexTap ignore une autre unite quand une unite est deja active`() {
        val first = unit(1, Side.PLAYER, origin)
        val second = unit(2, Side.PLAYER, farHex)
        val st = state(units = mapOf(1 to first, 2 to second), activeSide = Side.PLAYER, activeUnitId = 1)
        val highlights = BattleHighlights(activatableUnitIds = listOf(2))
        // Tant qu'une unité est active, seules ses cibles (aptitude, attaque, déplacement) réagissent.
        assertEquals(
            TapDecision.Ignore,
            decideHexTap(st, BattleUiState(), highlights, farHex, catalog),
        )
        // Une fois le ciblage terminé, l'unité active reste ignorée si elle n'est pas une cible.
        assertEquals(
            TapDecision.Ignore,
            decideHexTap(st, BattleUiState(selectedUnitId = 2), highlights, farHex, catalog),
        )
    }

    @Test
    fun `targetNameAt privilegie l'unite puis la case`() {
        val player = unit(1, Side.PLAYER, origin)
        val st = state(units = mapOf(1 to player))
        assertEquals(catalog.archetypes.getValue(sampleArchetype.id).name.fr, targetNameAt(st, origin, catalog))
        assertEquals("Case C2·L1", targetNameAt(st, otherHex, catalog))
    }
}
