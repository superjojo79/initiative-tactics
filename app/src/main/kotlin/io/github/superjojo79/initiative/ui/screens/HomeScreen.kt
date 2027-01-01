package io.github.superjojo79.initiative.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.superjojo79.initiative.engine.campaign.CampaignState
import io.github.superjojo79.initiative.ui.AppViewModel
import io.github.superjojo79.initiative.ui.components.InfoPill
import io.github.superjojo79.initiative.ui.components.MessageBanner
import io.github.superjojo79.initiative.ui.components.PrimaryButton
import io.github.superjojo79.initiative.ui.components.SecondaryButton
import io.github.superjojo79.initiative.ui.components.SelectableTile
import io.github.superjojo79.initiative.ui.components.WrapRow
import io.github.superjojo79.initiative.ui.theme.Palette
import io.github.superjojo79.initiative.ui.theme.factionPrimary
import io.github.superjojo79.initiative.ui.theme.factionSecondary
import io.github.superjojo79.initiative.engine.model.Faction
import kotlin.math.cos
import kotlin.math.sin

/** Écran d'accueil : titre, emblème dessiné et accès aux modes de jeu. */
@Composable
fun HomeScreen(vm: AppViewModel) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Palette.SpaceBlack)
            .verticalScroll(rememberScrollState())
            .safeDrawingPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(8.dp))
        FactionEmblem()
        Spacer(Modifier.height(14.dp))
        Text(
            text = "INITIATIVE",
            style = MaterialTheme.typography.displaySmall,
            color = Palette.Gold,
            fontWeight = FontWeight.Bold,
            letterSpacing = 5.sp,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "Front Stellaire",
            style = MaterialTheme.typography.headlineSmall,
            color = Palette.Accent,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Stratégie tactique au tour par tour sur carte hexagonale. " +
                "Commandez la Concorde, contenez le Xylar, sondez le Registre.",
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.TextSecondary,
            textAlign = TextAlign.Center,
        )
        vm.storageError?.let { message ->
            Spacer(Modifier.height(12.dp))
            MessageBanner(
                text = message,
                onDismiss = vm::dismissStorageError,
                color = Palette.Danger,
            )
        }
        vm.resumeNotice?.let { message ->
            Spacer(Modifier.height(12.dp))
            MessageBanner(
                text = message,
                onDismiss = vm::dismissResumeNotice,
                color = Palette.Warning,
            )
        }
        vm.pendingResume?.let { resume ->
            Spacer(Modifier.height(16.dp))
            ResumeBattleCard(
                title = resume.missionTitle,
                detail = when {
                    resume.battleFinished -> "Bataille terminée — résultat à valider"
                    resume.awaitingReaction -> "Manche ${resume.round} — réaction attendue"
                    else -> "Manche ${resume.round}"
                },
                onResume = vm::resumeCampaignBattle,
                onDiscard = vm::discardPendingResume,
            )
        }
        Spacer(Modifier.height(28.dp))

        if (!vm.hasSave && !vm.tutorialDone) {
            TutorialCard(onClick = vm::startTutorial)
            Spacer(Modifier.height(14.dp))
        }

        if (vm.hasSave) {
            PrimaryButton(
                text = "Continuer la campagne",
                onClick = vm::openCampaign,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            val nextTitle = vm.nextMissionTitle()
            Text(
                text = if (nextTitle != null) {
                    "Mission suivante : $nextTitle"
                } else {
                    "Campagne terminée — toutes les missions sont accomplies."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.TextSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            ResourcesRow(vm.campaign)
        } else {
            PrimaryButton(
                text = "Campagne",
                onClick = vm::openCampaign,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Nouvelle campagne — 10 missions, escouade évolutive, talents et équipement.",
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.TextSecondary,
                textAlign = TextAlign.Center,
            )
        }

        Spacer(Modifier.height(22.dp))
        SecondaryButton(
            text = "Escarmouche",
            onClick = vm::openSkirmish,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        SecondaryButton(
            text = "Codex",
            onClick = vm::openCodex,
            modifier = Modifier.fillMaxWidth(),
        )
        if (vm.hasSave || vm.tutorialDone) {
            Spacer(Modifier.height(10.dp))
            SecondaryButton(
                text = if (vm.tutorialDone) "Rejouer le tutoriel" else "Tutoriel interactif",
                onClick = vm::startTutorial,
                modifier = Modifier.fillMaxWidth(),
                accent = Palette.Gold,
            )
        }
        Spacer(Modifier.height(28.dp))
        Text(
            text = "Jeu hors ligne · 3 factions · 15 aptitudes · 6 réactions",
            style = MaterialTheme.typography.labelSmall,
            color = Palette.TextMuted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
    }
}

/**
 * Carte de reprise d'une bataille de campagne interrompue (#13) : propose de reprendre au tour exact
 * (manche, éventuelle fenêtre de réaction) ou d'abandonner la bataille sans toucher à la campagne.
 */
@Composable
private fun ResumeBattleCard(
    title: String,
    detail: String,
    onResume: () -> Unit,
    onDiscard: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = Palette.SurfaceElevated,
        border = BorderStroke(1.dp, Palette.Accent.copy(alpha = 0.55f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Bataille en cours",
                style = MaterialTheme.typography.labelMedium,
                color = Palette.Accent,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = Palette.TextPrimary,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = Palette.TextSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            PrimaryButton(
                text = "Reprendre la bataille",
                onClick = onResume,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
            SecondaryButton(
                text = "Abandonner la bataille",
                onClick = onDiscard,
                modifier = Modifier.fillMaxWidth(),
                accent = Palette.Danger,
            )
        }
    }
}

/**
 * Carte d'accès mise en avant pour le tutoriel interactif : proposée en priorité à un nouveau
 * joueur qui n'a pas encore de sauvegarde de campagne ni terminé le tutoriel.
 */
@Composable
private fun TutorialCard(onClick: () -> Unit) {
    SelectableTile(
        selected = false,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        accent = Palette.Gold,
        onClickLabel = "Lancer le tutoriel interactif",
        role = androidx.compose.ui.semantics.Role.Button,
        exposeSelected = false,
    ) {
        Text(
            text = "Tutoriel interactif",
            style = MaterialTheme.typography.titleMedium,
            color = Palette.Gold,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Apprendre à jouer en 5 minutes, pas à pas",
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.TextSecondary,
        )
    }
}

/** Bandeau compact des ressources de la campagne. */
@Composable
private fun ResourcesRow(campaign: CampaignState) {
    WrapRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalSpacing = 8.dp,
        verticalSpacing = 6.dp,
    ) {
        InfoPill(text = "Crédits ${campaign.credits}", color = Palette.Gold)
        InfoPill(text = "Alliages ${campaign.alloys}", color = Palette.Cyan)
        InfoPill(text = "Noyaux ${campaign.cores}", color = Palette.Purple)
    }
}

/** Emblème décoratif : trois hexagones aux couleurs des factions. */
@Composable
private fun FactionEmblem() {
    val factions = listOf(Faction.CONCORDE, Faction.XYLAR, Faction.REGISTRE)
    Canvas(
        modifier = Modifier
            .size(width = 176.dp, height = 68.dp)
            .semantics { contentDescription = "Emblème des trois factions : Concorde, Xylar et Registre" },
    ) {
        val radius = size.height * 0.40f
        val centers = listOf(
            Offset(size.width * 0.5f, size.height * 0.5f),
            Offset(size.width * 0.5f - radius * 1.85f, size.height * 0.5f + radius * 0.18f),
            Offset(size.width * 0.5f + radius * 1.85f, size.height * 0.5f + radius * 0.18f),
        )
        val radii = listOf(radius, radius * 0.78f, radius * 0.78f)
        factions.forEachIndexed { index, faction ->
            val center = centers[index]
            val r = radii[index]
            val fill = factionPrimary(faction)
            val edge = factionSecondary(faction)
            val path = Path()
            for (i in 0 until 6) {
                val angle = Math.toRadians(60.0 * i - 90.0).toFloat()
                val x = center.x + r * cos(angle)
                val y = center.y + r * sin(angle)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, fill.copy(alpha = 0.28f))
            drawPath(path, edge, style = Stroke(width = (r * 0.16f).coerceAtLeast(1.5f)))
            drawCircle(fill, radius = r * 0.22f, center = center)
            // petit halo sombre pour la lisibilité
            drawCircle(Color(0x22000000), radius = r * 0.5f, center = center, style = Stroke(width = 1f))
        }
    }
}
