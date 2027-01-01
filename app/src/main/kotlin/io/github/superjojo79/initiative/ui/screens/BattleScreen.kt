package io.github.superjojo79.initiative.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.superjojo79.initiative.engine.catalog.AbilityDef
import io.github.superjojo79.initiative.engine.catalog.Catalog
import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.engine.model.ObjectiveProgress
import io.github.superjojo79.initiative.engine.model.PendingDecision
import io.github.superjojo79.initiative.engine.model.ReactionOption
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.model.StatusType
import io.github.superjojo79.initiative.engine.model.UnitState
import io.github.superjojo79.initiative.engine.rules.Rules
import io.github.superjojo79.initiative.ui.AppViewModel
import io.github.superjojo79.initiative.ui.BattleUiState
import io.github.superjojo79.initiative.ui.LogKind
import io.github.superjojo79.initiative.ui.PendingConfirmation
import io.github.superjojo79.initiative.ui.TutorialCoach
import io.github.superjojo79.initiative.ui.accessibleChoiceCount
import io.github.superjojo79.initiative.ui.components.AccessibleBattlePanel
import io.github.superjojo79.initiative.ui.components.HexMapView
import io.github.superjojo79.initiative.ui.components.InfoPill
import io.github.superjojo79.initiative.ui.components.MapZoomControls
import io.github.superjojo79.initiative.ui.components.MessageBanner
import io.github.superjojo79.initiative.ui.components.PrimaryButton
import io.github.superjojo79.initiative.ui.components.SecondaryButton
import io.github.superjojo79.initiative.ui.components.SelectableTile
import io.github.superjojo79.initiative.ui.components.StatChip
import io.github.superjojo79.initiative.ui.components.ToolbarTextButton
import io.github.superjojo79.initiative.ui.components.WrapRow
import io.github.superjojo79.initiative.ui.displayName
import io.github.superjojo79.initiative.ui.label
import io.github.superjojo79.initiative.ui.previewLines
import io.github.superjojo79.initiative.ui.reactionOptionDetails
import io.github.superjojo79.initiative.ui.reactionWindowText
import io.github.superjojo79.initiative.ui.theme.Palette
import io.github.superjojo79.initiative.ui.theme.sideColor
import io.github.superjojo79.initiative.ui.theme.statusColor

/** Écran de bataille : carte hexagonale, barre d'état, panneau contextuel et fenêtres de décision. */
@Composable
fun BattleScreen(vm: AppViewModel) {
    val state = vm.battleState
    var showAccessiblePanel by remember { mutableStateOf(false) }
    val pending = state?.pending?.takeIf { it.side == Side.PLAYER && state.outcome == null }
    LaunchedEffect(vm.battleSerial, state?.pending, state?.outcome, vm.aiThinking) {
        if (state?.pending != null || state?.outcome != null || vm.aiThinking) {
            showAccessiblePanel = false
        }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Palette.SpaceBlack)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        BattleTopBar(vm, state)
        val coach = vm.tutorialCoach
        if (vm.tutorialBattle && coach != null && coach.panelVisible) {
            TutorialCoachCard(coach = coach, onNext = vm::tutorialNext, onSkip = vm::tutorialSkip)
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            if (state == null) {
                Text(
                    text = "Chargement de la bataille…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.TextSecondary,
                    modifier = Modifier.align(Alignment.Center),
                )
            } else {
                HexMapView(vm = vm, state = state, modifier = Modifier.fillMaxSize())

                if (vm.aiThinking) {
                    AiThinkingBadge(modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp))
                }

                vm.battleNotice?.let { notice ->
                    MessageBanner(
                        text = notice,
                        onDismiss = vm::dismissBattleNotice,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .fillMaxWidth(0.92f),
                        color = Palette.Warning,
                    )
                }

                MapZoomControls(
                    onZoomIn = vm::zoomIn,
                    onZoomOut = vm::zoomOut,
                    onReset = vm::resetMapTransform,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 10.dp, bottom = 10.dp),
                )

                if (vm.battleUi.showLog) {
                    BattleLogOverlay(
                        vm = vm,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }
        if (state != null) {
            BattleBottomPanel(
                vm = vm,
                state = state,
                onOpenAccessiblePanel = { showAccessiblePanel = true },
            )
        }
    }

    if (state != null && pending != null && !vm.aiThinking) {
        ReactionDialog(vm, state, pending)
    }
    if (state != null && showAccessiblePanel && pending == null && state.outcome == null && !vm.aiThinking) {
        AccessibleBattlePanel(vm = vm, state = state, onDismiss = { showAccessiblePanel = false })
    }
    if (vm.showAbandonDialog) {
        AbandonDialog(vm)
    }
}

// -------------------------------------------------------------------------------------------------
// Barre supérieure
// -------------------------------------------------------------------------------------------------

@Composable
private fun BattleTopBar(vm: AppViewModel, state: BattleState?) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Palette.Surface,
        border = BorderStroke(1.dp, Palette.Border),
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                WrapRow(
                    modifier = Modifier.weight(1f),
                    horizontalSpacing = 6.dp,
                    verticalSpacing = 4.dp,
                ) {
                    if (state != null) {
                        InfoPill(text = "Manche ${state.round}", color = Palette.Accent)
                        InfoPill(
                            text = if (state.activeSide == Side.PLAYER) "À vous" else "Adversaire",
                            color = sideColor(state.activeSide),
                        )
                    } else {
                        InfoPill(text = "Bataille", color = Palette.Accent)
                    }
                }
                ToolbarTextButton(
                    text = "Journal",
                    onClick = vm::toggleLog,
                    modifier = Modifier.testTag("battle_journal_toggle"),
                    selected = vm.battleUi.showLog,
                )
                ToolbarTextButton(
                    text = "Menu",
                    onClick = vm::requestAbandon,
                    color = Palette.Danger,
                )
            }
            if (state != null) {
                Spacer(Modifier.height(6.dp))
                WrapRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalSpacing = 6.dp,
                    verticalSpacing = 4.dp,
                ) {
                    InfoPill(
                        text = "Vos réactions ${state.reactionPoints(Side.PLAYER)}/${state.reactionCap(Side.PLAYER)}",
                        color = Palette.Accent,
                    )
                    InfoPill(
                        text = "Réactions IA ${state.reactionPoints(Side.ENEMY)}/${state.reactionCap(Side.ENEMY)}",
                        color = Palette.Danger,
                    )
                }
                // Les objectifs occupent leur propre ligne (retour à la ligne autorisé) pour rester lisibles en entier.
                if (vm.objectives.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    WrapRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalSpacing = 6.dp,
                        verticalSpacing = 4.dp,
                    ) {
                        vm.objectives.forEach { objective ->
                            ObjectivePill(objective)
                        }
                    }
                }
            }
        }
    }
}

/** Pastille d'objectif : libellé complet, retour à la ligne sur deux lignes au besoin. */
@Composable
private fun ObjectivePill(objective: ObjectiveProgress) {
    val color = if (objective.done) Palette.Success else Palette.Purple
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.55f)),
    ) {
        // Un objectif à cible 0 (ex. éliminer toutes les forces) compte les ennemis restants :
        // on affiche « 4 restants » plutôt qu'un « 4/0 » trompeur.
        val progress = when {
            objective.done -> ""
            objective.target <= 0 -> " — ${objective.current} restant" + if (objective.current > 1) "s" else ""
            else -> " ${objective.current}/${objective.target}"
        }
        Text(
            text = (if (objective.done) "✓ " else "") + objective.label.fr + progress,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun AiThinkingBadge(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = Palette.SurfaceElevated,
        border = BorderStroke(1.dp, Palette.Gold),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = Palette.Gold,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "L'IA réfléchit…",
                style = MaterialTheme.typography.labelLarge,
                color = Palette.TextPrimary,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

// -------------------------------------------------------------------------------------------------
// Journal
// -------------------------------------------------------------------------------------------------

@Composable
private fun BattleLogOverlay(vm: AppViewModel, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .fillMaxHeight(0.55f),
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
        color = Palette.Surface.copy(alpha = 0.97f),
        border = BorderStroke(1.dp, Palette.Border),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Journal de bataille",
                    style = MaterialTheme.typography.titleMedium,
                    color = Palette.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                ToolbarTextButton(text = "Fermer", onClick = vm::toggleLog)
            }
            Spacer(Modifier.height(6.dp))
            val entries = vm.logEntries
            if (entries.isEmpty()) {
                Text(
                    text = "Aucun événement.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.TextSecondary,
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(count = entries.size) { index ->
                        val line = entries[entries.size - 1 - index]
                        Text(
                            text = line.text,
                            style = MaterialTheme.typography.bodySmall,
                            color = logColor(line.kind),
                        )
                    }
                }
            }
        }
    }
}

private fun logColor(kind: LogKind): Color = when (kind) {
    LogKind.INFO -> Palette.TextSecondary
    LogKind.ROUND -> Palette.Accent
    LogKind.ATTACK -> Palette.TextPrimary
    LogKind.DAMAGE -> Palette.Warning
    LogKind.DESTRUCTION -> Palette.Danger
    LogKind.HEAL -> Palette.Success
    LogKind.REACTION -> Palette.Purple
    LogKind.OBJECTIVE -> Palette.Gold
    LogKind.SYSTEM -> Palette.TextMuted
}

// -------------------------------------------------------------------------------------------------
// Panneau inférieur contextuel
// -------------------------------------------------------------------------------------------------

@Composable
private fun BattleBottomPanel(
    vm: AppViewModel,
    state: BattleState,
    onOpenAccessiblePanel: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Palette.Surface,
        border = BorderStroke(1.dp, Palette.Border),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 380.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            val ui = vm.battleUi
            val activeUnit = state.activeUnitId?.let { state.units[it] }?.takeIf { it.alive }
            val pendingConfirm = ui.pendingConfirm
            val pending = state.pending
            val selectedUnit = ui.selectedUnitId?.let { state.units[it] }?.takeIf { it.alive }

            when {
                pendingConfirm != null -> ConfirmBlock(vm, pendingConfirm)
                state.outcome != null -> {
                    Text(
                        text = "Bataille terminée.",
                        style = MaterialTheme.typography.titleMedium,
                        color = Palette.TextPrimary,
                    )
                }
                vm.aiThinking -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Palette.Gold,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "L'IA réfléchit…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Palette.TextPrimary,
                        )
                    }
                }
                vm.aiStartDeferred -> {
                    Text(
                        text = "Lisez le conseil ci-dessus, puis touchez « Continuer » pour laisser agir l'adversaire.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Palette.Gold,
                    )
                }
                pending != null -> {
                    if (pending.side == Side.PLAYER) {
                        Text(
                            text = "Fenêtre de réaction ouverte — choisissez une option.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Palette.Gold,
                        )
                    } else {
                        Text(
                            text = "L'adversaire envisage une réaction…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Palette.TextSecondary,
                        )
                    }
                }
                activeUnit != null && state.activeSide == Side.PLAYER -> {
                    UnitActionPanel(
                        vm = vm,
                        state = state,
                        ui = ui,
                        unit = activeUnit,
                        isActive = true,
                        onOpenAccessiblePanel = onOpenAccessiblePanel,
                    )
                }
                activeUnit != null -> {
                    Text(
                        text = "L'unité adverse « ${activeUnit.displayName(vm.catalog)} » est en cours d'activation…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Palette.TextSecondary,
                    )
                }
                selectedUnit != null -> {
                    UnitActionPanel(
                        vm = vm,
                        state = state,
                        ui = ui,
                        unit = selectedUnit,
                        isActive = false,
                        onOpenAccessiblePanel = onOpenAccessiblePanel,
                    )
                }
                else -> {
                    ChooseUnitPanel(vm, state, onOpenAccessiblePanel)
                }
            }
        }
    }
}

/** Confirmation d'attaque ou d'aptitude avant application. */
@Composable
private fun ConfirmBlock(vm: AppViewModel, pending: PendingConfirmation) {
    when (pending) {
        is PendingConfirmation.Attack -> {
            Text(
                text = "Confirmer l'attaque",
                style = MaterialTheme.typography.titleMedium,
                color = Palette.TextPrimary,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                },
            )
            Spacer(Modifier.height(6.dp))
            val lines = previewLines(pending.preview, pending.targetName)
            lines.forEach { line ->
                val lethal = line.contains("Élimination", ignoreCase = true)
                val unavailable = line.contains("indisponible", ignoreCase = true)
                Text(
                    text = "• $line",
                    style = MaterialTheme.typography.bodySmall,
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
                text = "Confirmer « ${pending.abilityName} »",
                style = MaterialTheme.typography.titleMedium,
                color = Palette.TextPrimary,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                },
            )
            Spacer(Modifier.height(6.dp))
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
    Spacer(Modifier.height(10.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SecondaryButton(
            text = "Annuler",
            onClick = vm::onCancelPending,
            modifier = Modifier
                .weight(1f)
                .testTag("bottom_confirm_cancel"),
        )
        PrimaryButton(
            text = "Confirmer",
            onClick = vm::onConfirmPending,
            modifier = Modifier
                .weight(1f)
                .testTag("bottom_confirm_ok"),
        )
    }
}

/** Détail d'une unité active ou sélectionnée, avec ses actions. */
@Composable
private fun UnitActionPanel(
    vm: AppViewModel,
    state: BattleState,
    ui: BattleUiState,
    unit: UnitState,
    isActive: Boolean,
    onOpenAccessiblePanel: () -> Unit,
) {
    val catalog = vm.catalog
    val archetype = catalog.archetypes[unit.archetypeId]
    val paAvailable = remember(state, unit.id) {
        runCatching { Rules.paAvailable(state, unit.id) }.getOrDefault(unit.pa)
    }
    val hpRatio = if (unit.maxHp > 0) unit.hp.toFloat() / unit.maxHp else 0f
    val hpColor = when {
        hpRatio > 0.6f -> Palette.Success
        hpRatio > 0.3f -> Palette.Warning
        else -> Palette.Danger
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            WrapRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalSpacing = 6.dp,
                verticalSpacing = 2.dp,
            ) {
                Text(
                    text = unit.displayName(catalog),
                    style = MaterialTheme.typography.titleMedium,
                    color = Palette.TextPrimary,
                    fontWeight = FontWeight.Bold,
                )
                if ("chef" in unit.tags) {
                    InfoPill(text = "Chef", color = Palette.Gold)
                }
            }
            Text(
                text = "${unit.faction.label()} · ${archetype?.role?.fr ?: "Combattant"} · ${unit.side.label()}",
                style = MaterialTheme.typography.labelSmall,
                color = Palette.TextSecondary,
            )
        }
        InfoPill(
            text = if (isActive) "Unité active" else "Sélectionnée",
            color = if (isActive) Palette.Gold else Palette.PlayerRing,
        )
    }
    Spacer(Modifier.height(8.dp))

    // Statistiques sur plusieurs lignes si nécessaire : aucune valeur n'est coupée au bord de l'écran.
    WrapRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalSpacing = 6.dp,
        verticalSpacing = 6.dp,
    ) {
        StatChip(label = "PV", value = "${unit.hp}/${unit.maxHp}", color = hpColor)
        if (unit.maxShield > 0) {
            StatChip(label = "Bouclier", value = "${unit.shield}/${unit.maxShield}", color = Palette.Cyan)
        }
        StatChip(label = "PA", value = "$paAvailable/${unit.maxPa}", color = Palette.Gold)
        StatChip(label = "Armure", value = unit.armor.toString(), color = Palette.TextPrimary)
        StatChip(label = "Mvt", value = unit.move.toString(), color = Palette.Cyan)
        StatChip(label = "Portée", value = "${unit.weapon.minRange}–${unit.weapon.maxRange}", color = Palette.Accent)
        StatChip(label = "Puiss.", value = unit.weapon.power.toString(), color = Palette.Danger)
        StatChip(label = "Init.", value = unit.initiative.toString(), color = Palette.TextPrimary)
    }

    if (unit.statuses.isNotEmpty()) {
        Spacer(Modifier.height(6.dp))
        WrapRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalSpacing = 6.dp,
            verticalSpacing = 4.dp,
        ) {
            unit.statuses.forEach { (status, duration) ->
                InfoPill(text = "${status.label()} $duration", color = statusColor(status))
            }
        }
    }

    if (unit.abilityIds.isNotEmpty()) {
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            unit.abilityIds.forEach { abilityId ->
                val def = catalog.abilities[abilityId] ?: return@forEach
                val cooldown = unit.cooldowns[abilityId] ?: 0
                val affordable = paAvailable >= def.costPa
                val enabled = cooldown <= 0 && affordable && !vm.aiThinking
                AbilityButton(
                    ability = def,
                    cooldown = cooldown,
                    affordable = affordable,
                    enabled = enabled,
                    selected = ui.selectedAbilityId == abilityId,
                    onClick = { vm.toggleAbility(abilityId) },
                )
            }
        }
    }

    Spacer(Modifier.height(8.dp))
    val selectedAbilityId = ui.selectedAbilityId
    val hint = when {
        selectedAbilityId != null -> {
            val def = catalog.abilities[selectedAbilityId]
            val count = vm.highlights.abilityTargets.size
            if (count == 0) {
                "Aucune cible valide pour « ${def?.name?.fr ?: selectedAbilityId} »."
            } else {
                "Choisissez une cible violette pour « ${def?.name?.fr ?: selectedAbilityId} » ($count case${if (count > 1) "s" else ""})."
            }
        }
        ui.interactMode -> "Choisissez un élément à cibler (cases vertes)."
        paAvailable <= 0 && isActive -> "Plus de points d'action — terminez l'activation."
        isActive -> "Touchez une case bleue pour déplacer, une cible rouge pour attaquer."
        else -> "Touchez une case bleue pour activer cette unité et la déplacer, une cible rouge pour attaquer."
    }
    Text(
        text = hint,
        style = MaterialTheme.typography.bodySmall,
        color = if (selectedAbilityId != null || ui.interactMode) Palette.HighlightAbility else Palette.TextSecondary,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
    Spacer(Modifier.height(8.dp))

    val choiceCount = accessibleChoiceCount(state, ui, vm.highlights)
    SecondaryButton(
        text = if (choiceCount > 0) "Panneau accessible ($choiceCount choix)" else "Panneau accessible",
        onClick = onOpenAccessiblePanel,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("open_accessible_panel"),
        accent = Palette.Accent,
    )
    Spacer(Modifier.height(8.dp))

    val stunned: Boolean = (unit.statuses[StatusType.STUNNED] ?: 0) > 0
    val targeting = selectedAbilityId != null || ui.interactMode
    when {
        targeting -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SecondaryButton(
                    text = "Annuler",
                    onClick = vm::cancelTargeting,
                    modifier = Modifier.weight(1f),
                    accent = Palette.Warning,
                )
                PrimaryButton(
                    text = if (isActive) "Terminer l'activation" else "Passer l'activation",
                    onClick = vm::onEndActivation,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        isActive -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (vm.highlights.interactTargets.isNotEmpty()) {
                    SecondaryButton(
                        text = "Interagir",
                        onClick = vm::onInteractPressed,
                        modifier = Modifier.weight(1f),
                        accent = Palette.HighlightInteract,
                    )
                }
                PrimaryButton(
                    text = "Terminer l'activation",
                    onClick = vm::onEndActivation,
                    modifier = Modifier.weight(1f),
                    enabled = !vm.aiThinking,
                )
            }
        }
        else -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (vm.highlights.interactTargets.isNotEmpty()) {
                    SecondaryButton(
                        text = "Interagir",
                        onClick = vm::onInteractPressed,
                        modifier = Modifier.weight(1f),
                        accent = Palette.HighlightInteract,
                    )
                }
                if (stunned) {
                    PrimaryButton(
                        text = "Sauter l'activation (étourdie)",
                        onClick = vm::onEndActivation,
                        modifier = Modifier.weight(1f),
                        container = Palette.Warning,
                        contentColor = Palette.OnAccent,
                    )
                }
                SecondaryButton(
                    text = "Désélectionner",
                    onClick = { vm.selectUnit(unit.id) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** Bouton d'aptitude compact défilant horizontalement : nom, coût, portée et recharge. */
@Composable
private fun AbilityButton(
    ability: AbilityDef,
    cooldown: Int,
    affordable: Boolean,
    enabled: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val borderColor = when {
        selected -> Palette.Gold
        enabled -> Palette.Border
        else -> Palette.Border.copy(alpha = 0.6f)
    }
    val nameColor = when {
        selected -> Palette.Gold
        enabled -> Palette.TextPrimary
        else -> Palette.TextMuted
    }
    Surface(
        modifier = Modifier
            .widthIn(min = 128.dp, max = 200.dp)
            .clip(RoundedCornerShape(12.dp))
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            ),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) Palette.Gold.copy(alpha = 0.16f) else Palette.SurfaceElevated,
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = ability.name.fr,
                style = MaterialTheme.typography.labelLarge,
                color = nameColor,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = buildString {
                    append("${ability.costPa} PA")
                    if (!ability.selfOnly) append(" · ${ability.minRange}–${ability.maxRange}")
                    if (ability.cooldown > 0) append(" · Rech. ${ability.cooldown}")
                },
                style = MaterialTheme.typography.labelSmall,
                color = Palette.TextSecondary,
                maxLines = 2,
            )
            when {
                cooldown > 0 -> {
                    Text(
                        text = "Recharge : $cooldown manche${if (cooldown > 1) "s" else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Palette.Danger,
                    )
                }
                !affordable -> {
                    Text(
                        text = "PA insuffisants",
                        style = MaterialTheme.typography.labelSmall,
                        color = Palette.Warning,
                    )
                }
            }
        }
    }
}

/** Liste des unités encore activables pendant le tour du joueur. */
@Composable
private fun ChooseUnitPanel(
    vm: AppViewModel,
    state: BattleState,
    onOpenAccessiblePanel: () -> Unit,
) {
    Text(
        text = "Choisissez une unité à activer",
        style = MaterialTheme.typography.titleMedium,
        color = Palette.TextPrimary,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(8.dp))
    val ids = vm.highlights.activatableUnitIds
    if (ids.isEmpty()) {
        Text(
            text = "Aucune unité à activer.",
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.TextSecondary,
        )
        return
    }
    SecondaryButton(
        text = "Panneau accessible",
        onClick = onOpenAccessiblePanel,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("open_accessible_panel"),
        accent = Palette.Accent,
    )
    Spacer(Modifier.height(8.dp))
    // Grille fluide : les cartes passent à la ligne suivante et restent toutes accessibles au toucher.
    WrapRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalSpacing = 8.dp,
        verticalSpacing = 8.dp,
    ) {
        ids.forEach { id ->
            val unit = state.units[id]?.takeIf { it.alive } ?: return@forEach
            val selected = vm.battleUi.selectedUnitId == id
            SelectableTile(
                selected = selected,
                onClick = { vm.selectUnit(id) },
                modifier = Modifier
                    .width(170.dp)
                    .testTag("battle_unit_tile_$id"),
                accent = Palette.Gold,
                onClickLabel = "Sélectionner ${unit.displayName(vm.catalog)}",
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = unit.displayName(vm.catalog),
                        style = MaterialTheme.typography.titleSmall,
                        color = Palette.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if ("chef" in unit.tags) {
                        Spacer(Modifier.width(6.dp))
                        InfoPill(text = "Chef", color = Palette.Gold)
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "PV ${unit.hp}/${unit.maxHp}" +
                        (if (unit.maxShield > 0) " · Bouclier ${unit.shield}" else "") +
                        " · PA ${unit.maxPa}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Palette.TextSecondary,
                )
                val stunned = (unit.statuses[StatusType.STUNNED] ?: 0) > 0
                if (stunned) {
                    Text(
                        text = "Étourdie",
                        style = MaterialTheme.typography.labelSmall,
                        color = Palette.Warning,
                    )
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    Text(
        text = "Touchez une unité sur la carte ou dans la liste pour l'inspecter et agir avec elle.",
        style = MaterialTheme.typography.bodySmall,
        color = Palette.TextMuted,
    )
}

// -------------------------------------------------------------------------------------------------
// Fenêtre de réaction
// -------------------------------------------------------------------------------------------------

@Composable
private fun ReactionDialog(vm: AppViewModel, state: BattleState, pending: PendingDecision) {
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            ReactionWindowContent(
                state = state,
                pending = pending,
                catalog = vm.catalog,
                onChoose = vm::onReactionChosen,
                onDecline = vm::onDeclineReaction,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Contenu de la fenêtre de réaction, isolé du [Dialog] pour les tests de sémantique Compose. */
@Composable
internal fun ReactionWindowContent(
    state: BattleState,
    pending: PendingDecision,
    catalog: Catalog,
    onChoose: (ReactionOption) -> Unit,
    onDecline: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val options = pending.options
    val pool = state.reactionPoints(Side.PLAYER)
    val cap = state.reactionCap(Side.PLAYER)
    Surface(
        modifier = modifier
            .heightIn(max = 560.dp)
            .testTag("reaction_window")
            .semantics { paneTitle = "Fenêtre de réaction" },
        shape = RoundedCornerShape(20.dp),
        color = Palette.SurfaceElevated,
        border = BorderStroke(2.dp, Palette.Gold),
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
                    text = "Fenêtre de réaction",
                    style = MaterialTheme.typography.titleLarge,
                    color = Palette.Gold,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .weight(1f)
                        .semantics {
                            heading()
                            liveRegion = LiveRegionMode.Polite
                        },
                )
                InfoPill(text = "Réserve $pool/$cap", color = Palette.Accent)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = reactionWindowText(state, pending, catalog),
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.TextPrimary,
            )
            Spacer(Modifier.height(12.dp))

            if (options.isEmpty()) {
                Text(
                    text = "Aucune réaction disponible.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.TextSecondary,
                )
            } else {
                options.forEachIndexed { index, option ->
                    val enabled = option.cost <= pool
                    val unitName = state.units[option.unitId]?.displayName(catalog) ?: "Unité #${option.unitId}"
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reaction_option_$index")
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(
                                enabled = enabled,
                                role = Role.Button,
                                onClickLabel = "Réaction ${option.type.label()}",
                            ) { onChoose(option) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (enabled) Palette.Surface else Palette.Surface.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, if (enabled) Palette.Gold.copy(alpha = 0.6f) else Palette.Border),
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = option.type.label(),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (enabled) Palette.TextPrimary else Palette.TextMuted,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                )
                                InfoPill(
                                    text = "${option.cost} pt${if (option.cost > 1) "s" else ""}",
                                    color = if (enabled) Palette.Gold else Palette.Danger,
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = unitName,
                                style = MaterialTheme.typography.labelMedium,
                                color = Palette.TextSecondary,
                            )
                            Text(
                                text = reactionOptionDetails(option),
                                style = MaterialTheme.typography.labelSmall,
                                color = Palette.TextSecondary,
                            )
                            if (!enabled) {
                                Text(
                                    text = "Réserve insuffisante.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Palette.Danger,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }

            Spacer(Modifier.height(4.dp))
            OutlinedButton(
                onClick = onDecline,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("reaction_decline"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Palette.Border),
            ) {
                Text(
                    text = "Ne rien faire",
                    style = MaterialTheme.typography.labelLarge,
                    color = Palette.TextPrimary,
                )
            }
        }
    }
}

/** Hauteur maximale du panneau coach : tout le contenu tient à font_scale 1.0, le reste défile. */
private val COACH_MAX_HEIGHT = 320.dp

/**
 * Panneau du coach de tutoriel : carte insérée dans le flux entre la barre supérieure et la carte
 * hexagonale (elle ne recouvre ni la carte ni les boutons d'action du bas). À font_scale 1.0,
 * chaque étape (badge, titre, texte, indice et bouton) tient intégralement sans défilement ; le
 * défilement interne n'est qu'un secours pour les grandes polices (font_scale 2.0). Le défilement
 * repart du haut à chaque changement d'étape. La fenêtre de réaction, affichée dans un [Dialog],
 * garde le dessus sur le coach.
 */
@Composable
private fun TutorialCoachCard(
    coach: TutorialCoach,
    onNext: () -> Unit,
    onSkip: () -> Unit,
) {
    val scroll = rememberScrollState()
    LaunchedEffect(coach.step) { scroll.scrollTo(0) }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .testTag("tutorial_coach"),
        shape = RoundedCornerShape(14.dp),
        color = Palette.SurfaceElevated,
        border = BorderStroke(2.dp, Palette.Gold),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = COACH_MAX_HEIGHT)
                .verticalScroll(scroll)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            WrapRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalSpacing = 8.dp,
                verticalSpacing = 0.dp,
            ) {
                InfoPill(
                    text = "Tutoriel · étape ${coach.stepIndex}/${coach.totalSteps}",
                    color = Palette.Gold,
                )
                Text(
                    text = "Passer le tutoriel",
                    style = MaterialTheme.typography.labelMedium,
                    color = Palette.TextMuted,
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(
                            role = Role.Button,
                            onClickLabel = "Passer le tutoriel",
                            onClick = onSkip,
                        )
                        .padding(horizontal = 6.dp, vertical = 10.dp),
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = coach.step.title,
                style = MaterialTheme.typography.titleSmall,
                color = Palette.TextPrimary,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                },
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = coach.step.body,
                style = MaterialTheme.typography.bodySmall,
                color = Palette.TextSecondary,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            val hint = coach.step.actionHint
            if (hint != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "→ $hint",
                    style = MaterialTheme.typography.labelMedium,
                    color = Palette.Accent,
                    fontWeight = FontWeight.Bold,
                )
            }
            val buttonLabel = coach.step.buttonLabel
            if (buttonLabel != null) {
                Spacer(Modifier.height(6.dp))
                if (coach.step.buttonIsDismiss) {
                    SecondaryButton(text = buttonLabel, onClick = onSkip)
                } else {
                    PrimaryButton(text = buttonLabel, onClick = onNext)
                }
            }
        }
    }
}

@Composable
private fun AbandonDialog(vm: AppViewModel) {
    val tutorial = vm.tutorialBattle
    AlertDialog(
        onDismissRequest = vm::dismissAbandonDialog,
        containerColor = Palette.SurfaceElevated,
        titleContentColor = Palette.TextPrimary,
        textContentColor = Palette.TextSecondary,
        title = { Text(if (tutorial) "Quitter le tutoriel ?" else "Quitter la bataille ?") },
        text = {
            Text(
                if (tutorial) {
                    "Le tutoriel en cours sera abandonné et vous retournerez à l'accueil. " +
                        "Votre campagne et sa sauvegarde ne sont pas modifiées."
                } else {
                    "La bataille en cours sera abandonnée. En campagne, la progression et la sauvegarde restent intactes : vous pourrez relancer la mission."
                },
            )
        },
        confirmButton = {
            TextButton(onClick = vm::abandonBattle) {
                Text("Abandonner", color = Palette.Danger, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = vm::dismissAbandonDialog) {
                Text("Continuer", color = Palette.TextSecondary)
            }
        },
    )
}
