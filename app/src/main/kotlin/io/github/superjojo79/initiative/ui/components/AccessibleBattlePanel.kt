package io.github.superjojo79.initiative.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.ui.AppViewModel
import io.github.superjojo79.initiative.ui.PendingConfirmation
import io.github.superjojo79.initiative.ui.accessibleAbilityChoices
import io.github.superjojo79.initiative.ui.accessibleAttackChoices
import io.github.superjojo79.initiative.ui.accessibleDestinationChoices
import io.github.superjojo79.initiative.ui.accessibleInteractChoices
import io.github.superjojo79.initiative.ui.accessibleUnitChoices
import io.github.superjojo79.initiative.ui.displayName
import io.github.superjojo79.initiative.ui.label
import io.github.superjojo79.initiative.ui.previewLines
import io.github.superjojo79.initiative.ui.theme.Palette

/**
 * Panneau de sélection accessible pour la bataille : liste les unités activables, les destinations
 * valides, les cibles d'attaque ou d'aptitude et les éléments interactifs sous forme de boutons
 * textuels navigables au lecteur d'écran. La confirmation d'attaque et d'aptitude est intégrée au
 * panneau pour conserver le focus dans la boîte de dialogue.
 */
@Composable
fun AccessibleBattlePanel(
    vm: AppViewModel,
    state: BattleState,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            contentAlignment = Alignment.Center,
        ) {
            AccessibleBattlePanelContent(
                vm = vm,
                state = state,
                onDismiss = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
internal fun AccessibleBattlePanelContent(
    vm: AppViewModel,
    state: BattleState,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ui = vm.battleUi
    val highlights = vm.highlights
    val catalog = vm.catalog
    val pendingConfirm = ui.pendingConfirm
    val activeUnit = state.activeUnitId?.let { state.units[it] }?.takeIf { it.alive }
    val selectedUnit = ui.selectedUnitId?.let { state.units[it] }?.takeIf { it.alive }
    val focusedUnit = activeUnit ?: selectedUnit

    Surface(
        modifier = modifier
            .heightIn(max = 620.dp)
            .testTag("accessible_panel")
            .semantics { paneTitle = "Panneau de sélection accessible" },
        shape = RoundedCornerShape(20.dp),
        color = Palette.SurfaceElevated,
        border = BorderStroke(2.dp, Palette.Accent),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Panneau accessible",
                    style = MaterialTheme.typography.titleLarge,
                    color = Palette.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() },
                )
                ToolbarTextButton(
                    text = "Fermer",
                    onClick = onDismiss,
                    modifier = Modifier.testTag("accessible_close"),
                )
            }
            Spacer(Modifier.height(8.dp))

            if (pendingConfirm != null) {
                AccessibleConfirmContent(
                    pending = pendingConfirm,
                    onCancel = vm::onCancelPending,
                    onConfirm = {
                        vm.onConfirmPending()
                        onDismiss()
                    },
                )
            } else {
                if (activeUnit == null) {
                    val unitChoices = accessibleUnitChoices(
                        state = state,
                        highlights = highlights,
                        selectedUnitId = ui.selectedUnitId,
                        catalog = catalog,
                    )
                    if (unitChoices.isNotEmpty()) {
                        AccessibleSectionTitle("Unités à activer (${unitChoices.size})")
                        unitChoices.forEach { choice ->
                            AccessibleChoiceRow(
                                text = choice.label,
                                onClickLabel = choice.label,
                                tag = "accessible_unit_${choice.unitId}",
                                selected = choice.selected,
                                onClick = { vm.selectUnit(choice.unitId) },
                            )
                            Spacer(Modifier.height(6.dp))
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                }

                if (focusedUnit != null) {
                    Text(
                        text = buildString {
                            append(if (activeUnit != null) "Unité active : " else "Unité sélectionnée : ")
                            append(focusedUnit.displayName(catalog))
                            append(" — PV ${focusedUnit.hp}/${focusedUnit.maxHp}")
                            append(" · PA ${focusedUnit.pa}/${focusedUnit.maxPa}")
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = if (activeUnit != null) Palette.Gold else Palette.PlayerRing,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() },
                    )
                    Spacer(Modifier.height(8.dp))

                    val abilityId = ui.selectedAbilityId
                    when {
                        abilityId != null -> {
                            val choices = accessibleAbilityChoices(state, highlights, catalog, abilityId)
                            AccessibleSectionTitle("Cibles de l'aptitude (${choices.size})")
                            if (choices.isEmpty()) {
                                AccessibleEmptyText("Aucune cible valide pour cette aptitude.")
                            } else {
                                choices.forEach { choice ->
                                    AccessibleChoiceRow(
                                        text = choice.label,
                                        onClickLabel = choice.label,
                                        tag = "accessible_ability_target_${choice.hex.q}_${choice.hex.r}",
                                        onClick = { vm.onHexTapped(choice.hex) },
                                    )
                                    Spacer(Modifier.height(6.dp))
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            SecondaryButton(
                                text = "Annuler le ciblage",
                                onClick = vm::cancelTargeting,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("accessible_cancel_targeting"),
                                accent = Palette.Warning,
                            )
                        }
                        ui.interactMode -> {
                            val choices = accessibleInteractChoices(state, highlights, catalog)
                            AccessibleSectionTitle("Éléments avec lesquels interagir (${choices.size})")
                            if (choices.isEmpty()) {
                                AccessibleEmptyText("Aucun élément à portée d'interaction.")
                            } else {
                                choices.forEach { choice ->
                                    AccessibleChoiceRow(
                                        text = choice.label,
                                        onClickLabel = choice.label,
                                        tag = "accessible_interact_${choice.hex.q}_${choice.hex.r}",
                                        onClick = {
                                            vm.onHexTapped(choice.hex)
                                            onDismiss()
                                        },
                                    )
                                    Spacer(Modifier.height(6.dp))
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            SecondaryButton(
                                text = "Annuler le ciblage",
                                onClick = vm::cancelTargeting,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("accessible_cancel_targeting"),
                                accent = Palette.Warning,
                            )
                        }
                        else -> {
                            val destinations = accessibleDestinationChoices(state, highlights)
                            val attacks = accessibleAttackChoices(state, highlights, catalog)
                            val interactCount = highlights.interactTargets.size
                            if (destinations.isNotEmpty()) {
                                AccessibleSectionTitle("Destinations accessibles (${destinations.size})")
                                destinations.forEach { choice ->
                                    AccessibleChoiceRow(
                                        text = choice.label,
                                        onClickLabel = choice.label,
                                        tag = "accessible_destination_${choice.hex.q}_${choice.hex.r}",
                                        onClick = {
                                            vm.onHexTapped(choice.hex)
                                            onDismiss()
                                        },
                                    )
                                    Spacer(Modifier.height(6.dp))
                                }
                                Spacer(Modifier.height(4.dp))
                            }
                            if (attacks.isNotEmpty()) {
                                AccessibleSectionTitle("Cibles d'attaque (${attacks.size})")
                                attacks.forEach { choice ->
                                    AccessibleChoiceRow(
                                        text = choice.label,
                                        onClickLabel = choice.label,
                                        tag = "accessible_attack_${choice.hex.q}_${choice.hex.r}",
                                        onClick = { vm.onHexTapped(choice.hex) },
                                    )
                                    Spacer(Modifier.height(6.dp))
                                }
                                Spacer(Modifier.height(4.dp))
                            }
                            if (interactCount > 0) {
                                SecondaryButton(
                                    text = "Interagir ($interactCount élément${if (interactCount > 1) "s" else ""})",
                                    onClick = {
                                        vm.onInteractPressed()
                                        if (interactCount == 1) onDismiss()
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("accessible_interact_button"),
                                    accent = Palette.HighlightInteract,
                                )
                                Spacer(Modifier.height(6.dp))
                            }
                            if (destinations.isEmpty() && attacks.isEmpty() && interactCount == 0) {
                                AccessibleEmptyText("Aucune destination ni cible disponible pour cette unité.")
                            }
                        }
                    }

                    if (activeUnit != null) {
                        Spacer(Modifier.height(8.dp))
                        PrimaryButton(
                            text = "Terminer l'activation",
                            onClick = {
                                vm.onEndActivation()
                                onDismiss()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("accessible_end_activation"),
                        )
                    }
                } else if (activeUnit == null && highlights.activatableUnitIds.isEmpty()) {
                    AccessibleEmptyText("Aucune unité à activer.")
                }
            }
        }
    }
}

@Composable
private fun AccessibleSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = Palette.Accent,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .padding(bottom = 6.dp)
            .semantics { heading() },
    )
}

@Composable
private fun AccessibleEmptyText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = Palette.TextSecondary,
        modifier = Modifier.padding(vertical = 6.dp),
    )
}

@Composable
private fun AccessibleChoiceRow(
    text: String,
    onClickLabel: String,
    tag: String,
    selected: Boolean? = null,
    onClick: () -> Unit,
) {
    val base = Modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .testTag(tag)
        .clip(RoundedCornerShape(12.dp))
    val interaction = if (selected != null) {
        base.selectable(
            selected = selected,
            role = Role.RadioButton,
            onClick = onClick,
        )
    } else {
        base.clickable(
            role = Role.Button,
            onClickLabel = onClickLabel,
            onClick = onClick,
        )
    }
    Surface(
        modifier = interaction,
        shape = RoundedCornerShape(12.dp),
        color = if (selected == true) Palette.Gold.copy(alpha = 0.16f) else Palette.Surface,
        border = BorderStroke(1.dp, if (selected == true) Palette.Gold else Palette.Border),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.TextPrimary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun AccessibleConfirmContent(
    pending: PendingConfirmation,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    val title = when (pending) {
        is PendingConfirmation.Attack -> "Confirmer l'attaque"
        is PendingConfirmation.Ability -> "Confirmer « ${pending.abilityName} »"
    }
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = Palette.TextPrimary,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.semantics {
            heading()
            liveRegion = LiveRegionMode.Assertive
        },
    )
    Spacer(Modifier.height(6.dp))
    when (pending) {
        is PendingConfirmation.Attack -> {
            val lines = previewLines(pending.preview, pending.targetName)
            lines.forEach { line ->
                val lethal = line.contains("Élimination", ignoreCase = true)
                val unavailable = line.contains("indisponible", ignoreCase = true)
                Text(
                    text = "• $line",
                    style = MaterialTheme.typography.bodyMedium,
                    color = when {
                        lethal -> Palette.Danger
                        unavailable -> Palette.Warning
                        else -> Palette.TextPrimary
                    },
                    fontWeight = if (lethal) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
        is PendingConfirmation.Ability -> {
            Text(
                text = "Cible : ${pending.targetName}",
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.TextPrimary,
            )
            if (pending.description.isNotBlank()) {
                Text(
                    text = pending.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.TextSecondary,
                )
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SecondaryButton(
            text = "Annuler",
            onClick = onCancel,
            modifier = Modifier
                .weight(1f)
                .testTag("accessible_confirm_cancel"),
        )
        PrimaryButton(
            text = "Confirmer",
            onClick = onConfirm,
            modifier = Modifier
                .weight(1f)
                .testTag("accessible_confirm_ok"),
        )
    }
}
