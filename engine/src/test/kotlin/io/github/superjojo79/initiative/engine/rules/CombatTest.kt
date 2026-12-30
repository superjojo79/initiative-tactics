package io.github.superjojo79.initiative.engine.rules

import io.github.superjojo79.initiative.engine.catalog.AbilityKind
import io.github.superjojo79.initiative.engine.model.Barrier
import io.github.superjojo79.initiative.engine.model.Explosive
import io.github.superjojo79.initiative.engine.model.PendingAttack
import io.github.superjojo79.initiative.engine.model.RuleError
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.model.StatusType
import io.github.superjojo79.initiative.engine.model.TerrainType
import io.github.superjojo79.initiative.engine.model.WeaponTrait
import io.github.superjojo79.initiative.engine.text.Loc
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class CombatTest {

    @Test
    fun `formule de degats nominale et modificateurs`() {
        assertThat(
            Combat.formula(4, attackerSuppressed = false, attackerHigher = false, targetMarked = false, cover = 0, reduction = 0, armor = 0, piercing = false),
        ).isEqualTo(4)
        assertThat(
            Combat.formula(4, attackerSuppressed = false, attackerHigher = false, targetMarked = true, cover = 0, reduction = 0, armor = 0, piercing = false),
        ).isEqualTo(6)
        assertThat(
            Combat.formula(4, attackerSuppressed = true, attackerHigher = false, targetMarked = false, cover = 0, reduction = 0, armor = 0, piercing = false),
        ).isEqualTo(3)
        assertThat(
            Combat.formula(4, attackerSuppressed = false, attackerHigher = true, targetMarked = false, cover = 0, reduction = 0, armor = 0, piercing = false),
        ).isEqualTo(5)
        assertThat(
            Combat.formula(4, attackerSuppressed = false, attackerHigher = false, targetMarked = false, cover = 1, reduction = 0, armor = 0, piercing = false),
        ).isEqualTo(2)
        assertThat(
            Combat.formula(4, attackerSuppressed = false, attackerHigher = false, targetMarked = false, cover = 0, reduction = 3, armor = 0, piercing = false),
        ).isEqualTo(1)
        assertThat(
            Combat.formula(4, attackerSuppressed = false, attackerHigher = false, targetMarked = false, cover = 0, reduction = 0, armor = 2, piercing = false),
        ).isEqualTo(2)
        assertThat(
            Combat.formula(4, attackerSuppressed = false, attackerHigher = false, targetMarked = false, cover = 0, reduction = 0, armor = 2, piercing = true),
        ).isEqualTo(4)
        assertThat(
            Combat.formula(1, attackerSuppressed = true, attackerHigher = false, targetMarked = false, cover = 1, reduction = 0, armor = 2, piercing = false),
        ).isEqualTo(0)
    }

    @Test
    fun `nom localise de la source`() {
        val catalog = Fx.catalog(Fx.ability("tir", AbilityKind.PIERCING_SHOT, power = 5))
        val attacker = Fx.unit(1, Side.PLAYER, Fx.row(0))
        assertThat(Combat.sourceName(catalog, attacker, "tir").fr).isEqualTo("Aptitude tir")
        assertThat(Combat.sourceName(catalog, attacker, "arme").fr).isEqualTo("Arme")
        assertThat(Combat.sourceName(catalog, attacker, "arme_inconnue").fr).isEqualTo("Arme")
        assertThat(Combat.sourceName(catalog, null, "arme_inconnue")).isEqualTo(Loc("arme_inconnue", "arme_inconnue"))
    }

    @Test
    fun `structures destructibles et PV`() {
        assertThat(Combat.isDestructible(null)).isFalse()
        assertThat(Combat.isDestructible(Explosive(1))).isTrue()
        assertThat(Combat.isDestructible(Barrier(1))).isTrue()
        assertThat(Combat.featureHpOf(Explosive(1, hp = 3))).isEqualTo(3)
        assertThat(Combat.featureHpOf(Barrier(2))).isEqualTo(6)
    }

    @Test
    fun `degats sur structure ignores couvert et armure avec bonus anti structure`() {
        val attacker = Fx.unit(1, Side.PLAYER, Fx.row(0), weapon = Fx.weapon(power = 4))
        val state = Fx.state(attacker)
        assertThat(Combat.structurePower(state, attacker, attacker.pos, 4, antiStructure = false, targetHex = Fx.row(1), reduction = 0)).isEqualTo(4)
        assertThat(Combat.structurePower(state, attacker, attacker.pos, 4, antiStructure = true, targetHex = Fx.row(1), reduction = 0)).isEqualTo(6)
        assertThat(Combat.structurePower(state, attacker, attacker.pos, 4, antiStructure = false, targetHex = Fx.row(1), reduction = 1)).isEqualTo(3)
        val suppressed = attacker.copy(statuses = mapOf(StatusType.SUPPRESSED to 1))
        assertThat(Combat.structurePower(state, suppressed, suppressed.pos, 4, antiStructure = false, targetHex = Fx.row(1), reduction = 0)).isEqualTo(3)
        val elevatedState = Fx.state(attacker, battlefield = Fx.field(Fx.row(0) to Fx.tile(elevation = 1)))
        assertThat(Combat.structurePower(elevatedState, attacker, attacker.pos, 4, antiStructure = false, targetHex = Fx.row(1), reduction = 0)).isEqualTo(5)
        assertThat(Combat.structurePower(state, null, attacker.pos, 4, antiStructure = false, targetHex = Fx.row(1), reduction = 0)).isEqualTo(4)
    }

    @Test
    fun `degats contre unite selon couvert arc et perforation`() {
        val attacker = Fx.unit(1, Side.PLAYER, Fx.row(4), weapon = Fx.weapon(power = 4))
        val target = Fx.unit(2, Side.ENEMY, Fx.row(1), armor = 2)
        val coverState = Fx.state(
            attacker, target,
            battlefield = Fx.field(Fx.row(2) to Fx.tile(TerrainType.DEBRIS)),
        )
        val base = PendingAttack(1, "arme", Fx.row(1), 2, 4, Fx.weapon().kind)
        // Couvert 1 : 4 - 2 (couvert) - 2 (armure) = 0.
        assertThat(Combat.damageAgainstUnit(coverState, 1, attacker.pos, base, target, 0)).isEqualTo(0)
        // ARC ignore le couvert : 4 - 2 (armure) = 2.
        val arcAttack = base.copy(arc = true)
        assertThat(Combat.damageAgainstUnit(coverState, 1, attacker.pos, arcAttack, target, 0)).isEqualTo(2)
        // PIERCING ignore l'armure mais pas le couvert : 4 - 2 = 2.
        val piercingAttack = base.copy(piercing = true)
        assertThat(Combat.damageAgainstUnit(coverState, 1, attacker.pos, piercingAttack, target, 0)).isEqualTo(2)
        // Réduction de réaction et attaquant inconnu (pas de position d'attaquant).
        assertThat(Combat.damageAgainstUnit(coverState, null, null, arcAttack, target, 1)).isEqualTo(1)
        // Cible marquée : +2.
        val marked = target.copy(statuses = mapOf(StatusType.MARKED to 1))
        assertThat(Combat.damageAgainstUnit(coverState, 1, attacker.pos, arcAttack, marked, 0)).isEqualTo(4)
    }

    @Test
    fun `ciblage a l arme de base`() {
        val attacker = Fx.unit(1, Side.PLAYER, Fx.row(0), weapon = Fx.weapon(power = 4, minRange = 1, maxRange = 5))
        val ally = Fx.unit(2, Side.PLAYER, Fx.row(1))
        val enemy = Fx.unit(3, Side.ENEMY, Fx.row(2))
        val state = Fx.state(
            attacker, ally, enemy,
            battlefield = Fx.field(
                Fx.row(4) to Fx.tile(feature = Explosive(9)),
                Fx.row(5) to Fx.tile(TerrainType.CRYSTAL),
            ),
        )
        assertThat(Combat.weaponTargetError(state, attacker, attacker.pos)).isEqualTo(RuleError.INVALID_TARGET)
        assertThat(Combat.weaponTargetError(state, attacker, Fx.row(1))).isEqualTo(RuleError.INVALID_TARGET)
        assertThat(Combat.weaponTargetError(state, attacker, Fx.row(3))).isEqualTo(RuleError.INVALID_TARGET)
        assertThat(Combat.weaponTargetError(state, attacker, Fx.row(2))).isNull()
        assertThat(Combat.weaponTargetError(state, attacker, Fx.row(4))).isNull()
        assertThat(Combat.weaponTargetError(state, attacker, Fx.row(5))).isEqualTo(RuleError.INVALID_TARGET)
        val shortAttacker = attacker.copy(weapon = Fx.weapon(minRange = 1, maxRange = 3))
        assertThat(Combat.weaponTargetError(state, shortAttacker, Fx.row(4))).isEqualTo(RuleError.OUT_OF_RANGE)
        assertThat(Combat.attackTargets(state, attacker)).containsExactly(Fx.row(2), Fx.row(4))
        // Ligne de vue bloquée par un cristal.
        val losState = state.copy(
            battlefield = state.battlefield.withTile(Fx.row(1), Fx.tile(TerrainType.CRYSTAL)),
        )
        val farAttacker = Fx.unit(1, Side.PLAYER, Fx.row(0), weapon = Fx.weapon(maxRange = 5))
        val blocked = Fx.unit(3, Side.ENEMY, Fx.row(3))
        val losUnits = losState.copy(units = mapOf(1 to farAttacker, 3 to blocked))
        assertThat(Combat.weaponTargetError(losUnits, farAttacker, Fx.row(3))).isEqualTo(RuleError.NO_LINE_OF_SIGHT)
        val arcAttacker = farAttacker.copy(weapon = Fx.weapon(maxRange = 5, traits = setOf(WeaponTrait.ARC)))
        assertThat(Combat.weaponTargetError(losUnits, arcAttacker, Fx.row(3))).isNull()
    }
}
