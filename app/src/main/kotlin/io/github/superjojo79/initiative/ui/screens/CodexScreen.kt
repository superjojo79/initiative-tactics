package io.github.superjojo79.initiative.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.superjojo79.initiative.engine.catalog.AbilityDef
import io.github.superjojo79.initiative.engine.catalog.ArchetypeDef
import io.github.superjojo79.initiative.engine.catalog.Catalog
import io.github.superjojo79.initiative.engine.model.Faction
import io.github.superjojo79.initiative.engine.model.ReactionType
import io.github.superjojo79.initiative.ui.AppViewModel
import io.github.superjojo79.initiative.ui.blurb
import io.github.superjojo79.initiative.ui.components.InfoPill
import io.github.superjojo79.initiative.ui.components.ScreenHeader
import io.github.superjojo79.initiative.ui.components.SectionCard
import io.github.superjojo79.initiative.ui.components.StatChip
import io.github.superjojo79.initiative.ui.components.ToolbarTextButton
import io.github.superjojo79.initiative.ui.components.WrapRow
import io.github.superjojo79.initiative.ui.label
import io.github.superjojo79.initiative.ui.shortLabel
import io.github.superjojo79.initiative.ui.theme.Palette
import io.github.superjojo79.initiative.ui.theme.factionPrimary

/** Codex : factions, archétypes, aptitudes et réactions (consultation hors bataille). */
@Composable
fun CodexScreen(vm: AppViewModel) {
    val catalog = vm.catalog
    var filter by remember { mutableStateOf<Faction?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Palette.SpaceBlack)
            .safeDrawingPadding(),
    ) {
        ScreenHeader(title = "Codex", onBack = vm::goHome)
        WrapRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalSpacing = 8.dp,
            verticalSpacing = 6.dp,
        ) {
            CodexFilterChip(
                text = "Toutes",
                selected = filter == null,
                accent = Palette.Accent,
                onClick = { filter = null },
            )
            Faction.entries.forEach { faction ->
                CodexFilterChip(
                    text = faction.shortLabel(),
                    selected = filter == faction,
                    accent = factionPrimary(faction),
                    onClick = { filter = faction },
                )
            }
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val factions = Faction.entries.filter { filter == null || it == filter }
            factions.forEach { faction ->
                item(key = "header_${faction.name}") {
                    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FactionHexBadge(faction, 22.dp)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = faction.label(),
                                style = MaterialTheme.typography.titleLarge,
                                color = factionPrimary(faction),
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = faction.blurb(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Palette.TextSecondary,
                        )
                    }
                }
                val archetypes = catalog.archetypes.values
                    .filter { it.faction == faction }
                    .sortedWith(compareBy<ArchetypeDef> { it.boss }.thenBy { it.id })
                items(archetypes, key = { "arch_${it.id}" }) { archetype ->
                    ArchetypeCodexCard(archetype, catalog)
                }
            }

            item(key = "abilities_header") {
                Text(
                    text = "Aptitudes",
                    style = MaterialTheme.typography.titleLarge,
                    color = Palette.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            val abilities = catalog.abilities.values.sortedBy { it.kind.ordinal }
            items(abilities, key = { "ability_${it.id}" }) { ability ->
                AbilityCodexCard(ability)
            }

            item(key = "reactions_header") {
                Text(
                    text = "Réactions",
                    style = MaterialTheme.typography.titleLarge,
                    color = Palette.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            item(key = "reactions_card") {
                ReactionsReferenceCard()
            }
        }
    }
}

@Composable
private fun CodexFilterChip(
    text: String,
    selected: Boolean,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    ToolbarTextButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        selected = selected,
        color = accent,
        role = androidx.compose.ui.semantics.Role.RadioButton,
    )
}

/** Fiche d'archétype du codex. */
@Composable
private fun ArchetypeCodexCard(archetype: ArchetypeDef, catalog: Catalog) {
    val accent = factionPrimary(archetype.faction)
    SectionCard(accent = accent) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = archetype.name.fr,
                    style = MaterialTheme.typography.titleMedium,
                    color = Palette.TextPrimary,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = archetype.role.fr,
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.TextSecondary,
                )
            }
            if (archetype.boss) {
                InfoPill(text = "Boss", color = Palette.Gold)
            } else if (archetype.standard) {
                InfoPill(text = archetype.faction.shortLabel(), color = accent)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = archetype.description.fr,
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.TextSecondary,
        )
        Spacer(Modifier.height(10.dp))
        WrapRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalSpacing = 6.dp,
            verticalSpacing = 6.dp,
        ) {
            StatChip(label = "PV", value = archetype.maxHp.toString(), color = Palette.Success)
            StatChip(label = "Armure", value = archetype.armor.toString(), color = Palette.TextPrimary)
            StatChip(label = "Mvt", value = archetype.move.toString(), color = Palette.Cyan)
        }
        Spacer(Modifier.height(6.dp))
        WrapRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalSpacing = 6.dp,
            verticalSpacing = 6.dp,
        ) {
            StatChip(label = "Bouclier", value = "${archetype.shield}/${archetype.shieldRegen}", color = Palette.Cyan)
            StatChip(label = "Initiative", value = archetype.initiative.toString(), color = Palette.Gold)
            StatChip(label = "Réactions", value = archetype.reactionMax.toString(), color = Palette.Purple)
        }
        Spacer(Modifier.height(10.dp))
        StatLine(
            label = "Arme",
            value = "${archetype.weapon.name.fr} · ${archetype.weapon.kind.label()} · puissance ${archetype.weapon.power} · portée ${archetype.weapon.minRange}–${archetype.weapon.maxRange}",
        )
        if (archetype.weapon.traits.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Traits d'arme : ${archetype.weapon.traits.joinToString(", ") { it.label() }}",
                style = MaterialTheme.typography.bodySmall,
                color = Palette.TextSecondary,
            )
        }
        if (archetype.traits.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Traits d'unité : ${archetype.traits.joinToString(", ") { it.label() }}",
                style = MaterialTheme.typography.bodySmall,
                color = Palette.TextSecondary,
            )
        }
        if (archetype.abilityIds.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Aptitudes",
                style = MaterialTheme.typography.titleSmall,
                color = Palette.TextPrimary,
            )
            archetype.abilityIds.forEach { id ->
                val def = catalog.abilities[id]
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "• ${def?.name?.fr ?: id}" + (def?.let { " — ${it.description.fr}" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun AbilityCodexCard(ability: AbilityDef) {
    SectionCard(accent = Palette.Purple) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = ability.name.fr,
                style = MaterialTheme.typography.titleMedium,
                color = Palette.TextPrimary,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            InfoPill(text = ability.kind.label(), color = Palette.Purple)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = ability.description.fr,
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.TextSecondary,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = buildString {
                append("${ability.costPa} PA")
                if (ability.cooldown > 0) append(" · Rechargement ${ability.cooldown} manche${if (ability.cooldown > 1) "s" else ""}")
                if (!ability.selfOnly) append(" · Portée ${ability.minRange}–${ability.maxRange}")
                if (ability.aoe > 0) append(" · Zone ${ability.aoe}")
                if (ability.needsLos) append(" · Ligne de vue requise") else append(" · Sans ligne de vue")
            },
            style = MaterialTheme.typography.labelMedium,
            color = Palette.TextSecondary,
        )
    }
}

@Composable
private fun StatLine(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Palette.TextMuted,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = Palette.TextPrimary,
        )
    }
}

/** Aide-mémoire statique des six réactions. */
@Composable
private fun ReactionsReferenceCard() {
    SectionCard(title = "Réactions", accent = Palette.Gold) {
        Text(
            text = "Chaque camp dispose d'une réserve de points de réaction rechargée à chaque manche. " +
                "Les réactions se déclenchent hors de votre tour, dans une fenêtre de décision.",
            style = MaterialTheme.typography.bodySmall,
            color = Palette.TextSecondary,
        )
        Spacer(Modifier.height(8.dp))
        ReactionType.entries.forEachIndexed { index, type ->
            if (index > 0) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = Palette.Border,
                )
            }
            Text(
                text = type.label(),
                style = MaterialTheme.typography.titleSmall,
                color = Palette.Gold,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = reactionHelp(type),
                style = MaterialTheme.typography.bodySmall,
                color = Palette.TextSecondary,
            )
        }
    }
}

private fun reactionHelp(type: ReactionType): String = when (type) {
    ReactionType.OVERWATCH -> "Tir de garde : une unité ennemie termine son déplacement à portée de tir ; l'unité réagit avec une puissance réduite."
    ReactionType.DODGE -> "Esquive : réduit les dégâts de l'attaque en cours avant application du bouclier et des PV."
    ReactionType.RIPOSTE -> "Riposte : après avoir survécu à une attaque à portée, l'unité ciblée contre-attaque l'attaquant."
    ReactionType.JAMMING -> "Brouillage : un allié proche doté de la guerre électronique réduit les dégâts d'une attaque subie par un allié."
    ReactionType.AMBUSH -> "Embuscade : frappe une cible ennemie qui vient s'arrêter à 2 hexagones ou moins."
    ReactionType.EMERGENCY_SHIELD -> "Bouclier d'urgence : confère un bouclier temporaire avant la résolution de l'attaque."
}

