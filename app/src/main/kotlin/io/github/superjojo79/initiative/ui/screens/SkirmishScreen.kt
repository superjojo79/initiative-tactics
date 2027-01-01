package io.github.superjojo79.initiative.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.superjojo79.initiative.engine.ai.AiDifficulty
import io.github.superjojo79.initiative.engine.model.Faction
import io.github.superjojo79.initiative.ui.AppViewModel
import io.github.superjojo79.initiative.ui.blurb
import io.github.superjojo79.initiative.ui.components.InfoPill
import io.github.superjojo79.initiative.ui.components.MessageBanner
import io.github.superjojo79.initiative.ui.components.PrimaryButton
import io.github.superjojo79.initiative.ui.components.ScreenHeader
import io.github.superjojo79.initiative.ui.components.SecondaryButton
import io.github.superjojo79.initiative.ui.components.WrapRow
import io.github.superjojo79.initiative.ui.components.SectionCard
import io.github.superjojo79.initiative.ui.components.SelectableTile
import io.github.superjojo79.initiative.ui.description
import io.github.superjojo79.initiative.ui.label
import io.github.superjojo79.initiative.ui.shortLabel
import io.github.superjojo79.initiative.ui.theme.Palette
import io.github.superjojo79.initiative.ui.theme.factionPrimary
import io.github.superjojo79.initiative.ui.theme.factionSecondary
import kotlin.math.cos
import kotlin.math.sin

/** Configuration d'une escarmouche : factions, difficulté de l'IA et graine de carte. */
@Composable
fun SkirmishScreen(vm: AppViewModel) {
    val config = vm.skirmishConfig
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Palette.SpaceBlack)
            .safeDrawingPadding(),
    ) {
        ScreenHeader(title = "Escarmouche", onBack = vm::goHome)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionCard(title = "Votre faction", accent = factionPrimary(config.playerFaction)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Faction.entries.forEach { faction ->
                        SelectableTile(
                            selected = config.playerFaction == faction,
                            onClick = { vm.setPlayerFaction(faction) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("skirmish_player_faction_${faction.name}"),
                            accent = factionPrimary(faction),
                            onClickLabel = "Choisir ${faction.label()} comme faction joueur",
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                FactionHexBadge(faction, 26.dp)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = faction.shortLabel(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (config.playerFaction == faction) Palette.TextPrimary else Palette.TextSecondary,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = config.playerFaction.blurb(),
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.TextSecondary,
                )
            }

            SectionCard(title = "Faction adverse", accent = factionPrimary(config.enemyFaction)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Faction.entries.forEach { faction ->
                        SelectableTile(
                            selected = config.enemyFaction == faction,
                            onClick = { vm.setEnemyFaction(faction) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("skirmish_enemy_faction_${faction.name}"),
                            accent = factionPrimary(faction),
                            onClickLabel = "Choisir ${faction.label()} comme faction adverse",
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                FactionHexBadge(faction, 26.dp)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = faction.shortLabel(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (config.enemyFaction == faction) Palette.TextPrimary else Palette.TextSecondary,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = config.enemyFaction.blurb(),
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.TextSecondary,
                )
                if (config.playerFaction == config.enemyFaction) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Miroir : les deux camps alignent la même faction, avec un ordre de déploiement inversé.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Palette.Gold,
                    )
                }
            }

            SectionCard(title = "Difficulté de l'IA", accent = Palette.Warning) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AiDifficulty.entries.forEach { difficulty ->
                        val selected = config.difficulty == difficulty
                        SelectableTile(
                            selected = selected,
                            onClick = { vm.setDifficulty(difficulty) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("skirmish_difficulty_${difficulty.name}"),
                            accent = Palette.Warning,
                            onClickLabel = "Choisir la difficulté ${difficulty.label()}",
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = difficulty.label(),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) Palette.TextPrimary else Palette.TextSecondary,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = config.difficulty.description(),
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.TextSecondary,
                )
            }

            SectionCard(title = "Graine de carte", accent = Palette.Cyan) {
                WrapRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalSpacing = 8.dp,
                    verticalSpacing = 8.dp,
                ) {
                    InfoPill(text = "Graine ${config.seed}", color = Palette.Cyan)
                    SecondaryButton(
                        text = "Régénérer",
                        onClick = vm::regenerateSeed,
                        accent = Palette.Cyan,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Même graine = même carte. Chaque graine produit un terrain, des éléments et des objectifs identiques pour les deux camps.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.TextSecondary,
                )
            }

            Text(
                text = "Format : 4 unités standard par camp, équipement de base, aucune progression conservée.",
                style = MaterialTheme.typography.bodySmall,
                color = Palette.TextMuted,
            )

            vm.skirmishError?.let { error ->
                MessageBanner(text = error, onDismiss = vm::dismissSkirmishError, color = Palette.Danger)
            }

            PrimaryButton(
                text = "Lancer l'escarmouche",
                onClick = vm::launchSkirmish,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Petit hexagone aux couleurs d'une faction. */
@Composable
fun FactionHexBadge(faction: Faction, size: Dp, modifier: Modifier = Modifier) {
    val label = faction.label()
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "Faction $label" },
    ) {
        val r = this.size.minDimension * 0.46f
        val c = androidx.compose.ui.geometry.Offset(this.size.width / 2f, this.size.height / 2f)
        val path = Path()
        for (i in 0 until 6) {
            val angle = Math.toRadians(60.0 * i - 90.0).toFloat()
            val x = c.x + r * cos(angle)
            val y = c.y + r * sin(angle)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        drawPath(path, factionPrimary(faction))
        drawPath(path, factionSecondary(faction), style = Stroke(width = (r * 0.22f).coerceAtLeast(1.5f)))
    }
}
