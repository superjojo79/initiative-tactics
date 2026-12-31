package io.github.superjojo79.initiative.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.superjojo79.initiative.ui.AppViewModel
import io.github.superjojo79.initiative.ui.XpDisplay
import io.github.superjojo79.initiative.ui.components.InfoPill
import io.github.superjojo79.initiative.ui.components.KeyValueRow
import io.github.superjojo79.initiative.ui.components.MessageBanner
import io.github.superjojo79.initiative.ui.components.PrimaryButton
import io.github.superjojo79.initiative.ui.components.SecondaryButton
import io.github.superjojo79.initiative.ui.components.SectionCard
import io.github.superjojo79.initiative.ui.components.StatChip
import io.github.superjojo79.initiative.ui.components.WrapRow
import io.github.superjojo79.initiative.ui.label
import io.github.superjojo79.initiative.ui.shortLabel
import io.github.superjojo79.initiative.ui.theme.Palette

/** Écran de résultat de fin de bataille : verdict, butin, expérience et actions de suite. */
@Composable
fun ResultScreen(vm: AppViewModel) {
    val summary = vm.resultSummary
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Palette.SpaceBlack)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (summary == null) {
            Text(
                text = "Aucun résultat disponible.",
                style = MaterialTheme.typography.titleMedium,
                color = Palette.TextSecondary,
            )
            Spacer(Modifier.height(20.dp))
            PrimaryButton(text = "Menu principal", onClick = vm::goHome, modifier = Modifier.fillMaxWidth())
            return@Column
        }

        val verdictColor = if (summary.victory) Palette.Gold else Palette.Danger
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = verdictColor.copy(alpha = 0.14f),
            border = BorderStroke(2.dp, verdictColor),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = when {
                        summary.tutorialMode && summary.victory -> "Tutoriel terminé"
                        summary.tutorialMode -> "Entraînement manqué"
                        summary.victory -> "VICTOIRE"
                        else -> "DÉFAITE"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    color = verdictColor,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = if (summary.tutorialMode) 0.sp else 3.sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = summary.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Palette.TextPrimary,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Spacer(Modifier.height(14.dp))

        WrapRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalSpacing = 8.dp,
            verticalSpacing = 8.dp,
        ) {
            StatChip(label = "Manches", value = summary.rounds.toString(), color = Palette.Accent)
            StatChip(label = "Dégâts", value = summary.totalDamage.toString(), color = Palette.Danger)
            StatChip(label = "Éliminations", value = summary.kills.toString(), color = Palette.Gold)
        }
        Spacer(Modifier.height(14.dp))

        if (summary.campaignMode) {
            SectionCard(title = "Butin", accent = Palette.Gold) {
                KeyValueRow(label = "Crédits", value = "+${summary.credits}")
                KeyValueRow(label = "Alliages", value = "+${summary.alloys}")
                KeyValueRow(label = "Noyaux", value = "+${summary.cores}")
            }
            Spacer(Modifier.height(12.dp))
            SectionCard(title = "Expérience", accent = Palette.Accent) {
                if (summary.xpGains.isEmpty()) {
                    Text(
                        text = "Aucun gain d'expérience.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Palette.TextSecondary,
                    )
                } else {
                    summary.xpGains.forEachIndexed { index, gain ->
                        if (index > 0) Spacer(Modifier.height(8.dp))
                        XpRow(gain)
                    }
                }
            }
        } else if (summary.tutorialMode) {
            SectionCard(title = "Tutoriel", accent = Palette.Gold) {
                Text(
                    text = if (summary.victory) {
                        "Vous maîtrisez les bases : activation, déplacement, attaque et réactions. " +
                            "Lancez la campagne pour mettre ces réflexes à l'épreuve sur dix missions."
                    } else {
                        "Ce n'est qu'un entraînement : relancez le tutoriel ou consultez le Codex pour " +
                            "revoir les règles, puis tentez à nouveau."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.TextSecondary,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Aucune récompense ni progression de campagne n'est modifiée par le tutoriel.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.TextMuted,
                )
            }
        } else {
            SectionCard(title = "Escarmouche", accent = Palette.Cyan) {
                val config = summary.skirmishConfig
                if (config != null) {
                    KeyValueRow(label = "Votre faction", value = config.playerFaction.shortLabel())
                    KeyValueRow(label = "Faction adverse", value = config.enemyFaction.shortLabel())
                    KeyValueRow(label = "Difficulté de l'IA", value = config.difficulty.label())
                    KeyValueRow(label = "Graine de carte", value = config.seed.toString())
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Aucune progression n'est conservée en escarmouche.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.TextSecondary,
                )
            }
        }

        summary.note?.let { note ->
            Spacer(Modifier.height(12.dp))
            MessageBanner(text = note, onDismiss = {}, color = Palette.Warning)
        }

        Spacer(Modifier.height(20.dp))
        if (summary.campaignMode) {
            PrimaryButton(
                text = "Retour à la campagne",
                onClick = vm::goResultBack,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            SecondaryButton(
                text = "Menu principal",
                onClick = vm::goHome,
                modifier = Modifier.fillMaxWidth(),
            )
        } else if (summary.tutorialMode) {
            PrimaryButton(
                text = "Rejouer le tutoriel",
                onClick = vm::replayTutorial,
                modifier = Modifier.fillMaxWidth(),
            )
            if (summary.victory) {
                Spacer(Modifier.height(10.dp))
                SecondaryButton(
                    text = "Ouvrir la campagne",
                    onClick = vm::openCampaign,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(10.dp))
            SecondaryButton(
                text = "Retour à l'accueil",
                onClick = vm::goResultBack,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            PrimaryButton(
                text = "Rejouer (même carte)",
                onClick = vm::replaySkirmish,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            SecondaryButton(
                text = "Nouvelle escarmouche",
                onClick = vm::openSkirmishFromResult,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            SecondaryButton(
                text = "Menu principal",
                onClick = vm::goHome,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun XpRow(gain: XpDisplay) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = if (gain.leveledUp) Palette.Gold.copy(alpha = 0.10f) else Palette.SurfaceElevated,
        border = BorderStroke(1.dp, if (gain.leveledUp) Palette.Gold.copy(alpha = 0.6f) else Palette.Border),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = gain.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = Palette.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "+${gain.xp} XP",
                    style = MaterialTheme.typography.labelLarge,
                    color = Palette.Accent,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.height(4.dp))
            WrapRow(horizontalSpacing = 6.dp, verticalSpacing = 2.dp) {
                InfoPill(text = "Niveau ${gain.newLevel}", color = Palette.Accent)
                if (gain.leveledUp) {
                    Text(
                        text = "Montée de niveau",
                        style = MaterialTheme.typography.labelMedium,
                        color = Palette.Gold,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}
