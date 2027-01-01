package io.github.superjojo79.initiative.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.superjojo79.initiative.engine.battle.BattleFactory
import io.github.superjojo79.initiative.engine.campaign.CampaignRules
import io.github.superjojo79.initiative.engine.campaign.CampaignState
import io.github.superjojo79.initiative.engine.campaign.RosterUnit
import io.github.superjojo79.initiative.engine.catalog.ArchetypeDef
import io.github.superjojo79.initiative.engine.catalog.Catalog
import io.github.superjojo79.initiative.engine.catalog.EquipCost
import io.github.superjojo79.initiative.engine.catalog.EquipSlot
import io.github.superjojo79.initiative.engine.catalog.MissionDef
import io.github.superjojo79.initiative.engine.catalog.TalentDef
import io.github.superjojo79.initiative.engine.model.Hex
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.model.UnitState
import io.github.superjojo79.initiative.ui.AppViewModel
import io.github.superjojo79.initiative.ui.CampaignTab
import io.github.superjojo79.initiative.ui.components.InfoPill
import io.github.superjojo79.initiative.ui.components.KeyValueRow
import io.github.superjojo79.initiative.ui.components.MessageBanner
import io.github.superjojo79.initiative.ui.components.PrimaryButton
import io.github.superjojo79.initiative.ui.components.ScreenHeader
import io.github.superjojo79.initiative.ui.components.SecondaryButton
import io.github.superjojo79.initiative.ui.components.SectionCard
import io.github.superjojo79.initiative.ui.components.SelectableTile
import io.github.superjojo79.initiative.ui.components.StatChip
import io.github.superjojo79.initiative.ui.components.TabBar
import io.github.superjojo79.initiative.ui.components.WrapRow
import io.github.superjojo79.initiative.ui.displayName
import io.github.superjojo79.initiative.ui.format
import io.github.superjojo79.initiative.ui.label
import io.github.superjojo79.initiative.ui.shortLabel
import io.github.superjojo79.initiative.ui.theme.Palette
import io.github.superjojo79.initiative.ui.theme.factionPrimary
import io.github.superjojo79.initiative.ui.theme.factionSecondary
import kotlinx.coroutines.launch

/** Écran Campagne : missions, escouade (fiche, talents, équipement) et recrutement. */
@Composable
fun CampaignScreen(vm: AppViewModel) {
    val campaign = vm.campaign
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Palette.SpaceBlack)
            .safeDrawingPadding(),
    ) {
        ScreenHeader(title = "Campagne — Front Stellaire", onBack = vm::goHome)
        WrapRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalSpacing = 8.dp,
            verticalSpacing = 6.dp,
        ) {
            InfoPill(text = "Crédits ${campaign.credits}", color = Palette.Gold)
            InfoPill(text = "Alliages ${campaign.alloys}", color = Palette.Cyan)
            InfoPill(text = "Noyaux ${campaign.cores}", color = Palette.Purple)
        }
        Spacer(Modifier.height(8.dp))
        TabBar(
            tabs = CampaignTab.entries.map { it.label },
            selectedIndex = vm.campaignTab.ordinal,
            onSelect = { index -> vm.selectCampaignTab(CampaignTab.entries[index]) },
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        vm.storageError?.let { message ->
            Spacer(Modifier.height(4.dp))
            MessageBanner(
                text = message,
                onDismiss = vm::dismissStorageError,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                color = Palette.Danger,
            )
        }
        vm.campaignMessage?.let { message ->
            Spacer(Modifier.height(4.dp))
            MessageBanner(
                text = message,
                onDismiss = vm::dismissCampaignMessage,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                color = Palette.Gold,
            )
        }
        Spacer(Modifier.height(4.dp))
        when (vm.campaignTab) {
            CampaignTab.MISSIONS -> MissionsTab(vm)
            CampaignTab.SQUAD -> SquadTab(vm)
            CampaignTab.RECRUIT -> RecruitTab(vm)
        }
    }
}

// -------------------------------------------------------------------------------------------------
// Onglet Missions
// -------------------------------------------------------------------------------------------------

@Composable
private fun MissionsTab(vm: AppViewModel) {
    val campaign = vm.campaign
    val catalog = vm.catalog
    val missions = vm.missions()
    val selected: MissionDef? = missions.getOrNull(vm.selectedMissionIndex)
    var showResetDialog by remember { mutableStateOf(false) }
    // Choisir une mission fait défiler la liste jusqu'au briefing (et au bouton de lancement),
    // sinon celui-ci reste caché sous la liste des 10 missions.
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val briefingIndex = 1 + missions.size

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "missions_intro") {
            Text(
                text = "Front Stellaire — 10 missions. Chaque victoire verse un butin et de l'expérience à l'escouade déployée.",
                style = MaterialTheme.typography.bodySmall,
                color = Palette.TextSecondary,
            )
        }
        items(missions, key = { "mission_${it.id}" }) { mission ->
            val unlocked = vm.isMissionUnlocked(mission)
            val completed = vm.isMissionCompleted(mission)
            val selectedNow = selected?.id == mission.id
            SelectableTile(
                selected = selectedNow,
                onClick = {
                    vm.selectMission(mission.index)
                    scope.launch { listState.animateScrollToItem(briefingIndex) }
                },
                modifier = Modifier.fillMaxWidth(),
                accent = Palette.Accent,
                onClickLabel = "Afficher le briefing de la mission ${mission.index + 1}",
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${mission.index + 1}",
                        style = MaterialTheme.typography.titleLarge,
                        color = if (unlocked) Palette.Gold else Palette.TextMuted,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(end = 8.dp),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = mission.title.fr,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (unlocked) Palette.TextPrimary else Palette.TextSecondary,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "${mission.objectives.size} objectif${if (mission.objectives.size > 1) "s" else ""} · ${mission.enemies.size} hostile${if (mission.enemies.size > 1) "s" else ""} · ${mission.squadSize} place${if (mission.squadSize > 1) "s" else ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Palette.TextMuted,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    when {
                        completed -> InfoPill(text = "Terminée", color = Palette.Success)
                        unlocked -> InfoPill(text = "Disponible", color = Palette.Gold)
                        else -> InfoPill(text = "Verrouillée", color = Palette.TextMuted)
                    }
                }
            }
        }

        if (selected != null) {
            item(key = "briefing") {
                MissionBriefingCard(vm, selected, campaign, catalog)
            }
        }

        item(key = "reset") {
            Spacer(Modifier.height(6.dp))
            SecondaryButton(
                text = "Réinitialiser la campagne",
                onClick = { showResetDialog = true },
                modifier = Modifier.fillMaxWidth(),
                accent = Palette.Danger,
            )
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            containerColor = Palette.SurfaceElevated,
            titleContentColor = Palette.TextPrimary,
            textContentColor = Palette.TextSecondary,
            title = { Text("Réinitialiser la campagne ?") },
            text = {
                Text("La progression, le roster, les talents et l'équipement seront remplacés par une nouvelle campagne. Cette action est irréversible.")
            },
            confirmButton = {
                TextButton(onClick = {
                    showResetDialog = false
                    vm.resetCampaign()
                }) {
                    Text("Réinitialiser", color = Palette.Danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("Annuler", color = Palette.TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun MissionBriefingCard(
    vm: AppViewModel,
    mission: MissionDef,
    campaign: CampaignState,
    catalog: Catalog,
) {
    val unlocked = vm.isMissionUnlocked(mission)
    val squadSize = runCatching { CampaignRules.squadUnits(campaign).size }.getOrDefault(campaign.squad.size)
    val canLaunch = unlocked && squadSize > 0
    val rewardParts = buildList {
        if (mission.rewards.credits > 0) add("${mission.rewards.credits} crédits")
        if (mission.rewards.alloys > 0) add("${mission.rewards.alloys} alliages")
        if (mission.rewards.cores > 0) add("${mission.rewards.cores} noyaux")
    }
    SectionCard(title = "Briefing — ${mission.title.fr}", accent = Palette.Accent) {
        Text(
            text = mission.briefing.fr,
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.TextPrimary,
        )
        mission.hint?.let { hint ->
            Spacer(Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Palette.Gold.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, Palette.Gold.copy(alpha = 0.5f)),
            ) {
                Text(
                    text = "Indice : ${hint.fr}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.Gold,
                    modifier = Modifier.padding(10.dp),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Objectifs",
            style = MaterialTheme.typography.titleSmall,
            color = Palette.TextSecondary,
            fontWeight = FontWeight.Bold,
        )
        mission.objectives.forEach { objective ->
            Text(
                text = "• ${objective.label.fr}",
                style = MaterialTheme.typography.bodySmall,
                color = Palette.TextPrimary,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        KeyValueRow(
            label = "Récompenses",
            value = if (rewardParts.isEmpty()) "Aucune" else rewardParts.joinToString(" · "),
        )
        KeyValueRow(label = "XP de base", value = "${mission.rewards.xpBase} XP par unité déployée (+${mission.rewards.xpKill} par élimination)")
        KeyValueRow(label = "Escouade", value = "$squadSize unité${if (squadSize > 1) "s" else ""} déployée${if (squadSize > 1) "s" else ""} · ${mission.squadSize} place${if (mission.squadSize > 1) "s" else ""} sur le terrain")
        val tutorials = mission.tutorial
        if (tutorials) {
            Spacer(Modifier.height(4.dp))
            InfoPill(text = "Mission tutorielle", color = Palette.Cyan)
        }
        if (!unlocked) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Mission verrouillée : terminez la mission précédente pour l'ouvrir.",
                style = MaterialTheme.typography.bodySmall,
                color = Palette.Warning,
            )
        } else if (squadSize == 0) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Aucune unité déployée : composez votre escouade dans l'onglet Escouade.",
                style = MaterialTheme.typography.bodySmall,
                color = Palette.Warning,
            )
        }
        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            text = "Lancer la mission",
            onClick = vm::launchSelectedMission,
            modifier = Modifier.fillMaxWidth(),
            enabled = canLaunch,
        )
    }
}

// -------------------------------------------------------------------------------------------------
// Onglet Escouade
// -------------------------------------------------------------------------------------------------

@Composable
private fun SquadTab(vm: AppViewModel) {
    val campaign = vm.campaign
    val catalog = vm.catalog
    val selectedUnit: RosterUnit? = vm.selectedRosterUnitId?.let { id -> campaign.roster.firstOrNull { it.id == id } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "squad_summary") {
            Text(
                text = "Escouade déployée : ${campaign.squad.size}/${CampaignRules.MAX_SQUAD} · Roster : ${campaign.roster.size}/${CampaignRules.MAX_ROSTER}",
                style = MaterialTheme.typography.titleSmall,
                color = Palette.TextPrimary,
                fontWeight = FontWeight.Bold,
            )
        }
        items(campaign.roster, key = { "roster_${it.id}" }) { unit ->
            RosterRow(
                vm = vm,
                unit = unit,
                deployed = unit.id in campaign.squad,
                selected = vm.selectedRosterUnitId == unit.id,
                squadFull = campaign.squad.size >= CampaignRules.MAX_SQUAD,
            )
        }
        item(key = "detail") {
            if (selectedUnit != null) {
                RosterDetailCard(vm, selectedUnit, campaign, catalog)
            } else {
                SectionCard(title = "Fiche d'unité") {
                    Text(
                        text = "Touchez une unité de l'escouade pour consulter sa fiche, choisir ses talents et améliorer son équipement.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Palette.TextSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun RosterRow(
    vm: AppViewModel,
    unit: RosterUnit,
    deployed: Boolean,
    selected: Boolean,
    squadFull: Boolean,
) {
    val catalog = vm.catalog
    val archetype = catalog.archetypes[unit.archetypeId]
    val level = runCatching { CampaignRules.levelOf(unit.xp) }.getOrDefault(1)
    val accent = archetype?.let { factionPrimary(it.faction) } ?: Palette.Accent
    val canToggle = deployed || !squadFull
    SelectableTile(
        selected = selected,
        onClick = { vm.selectRosterUnit(unit.id) },
        modifier = Modifier.fillMaxWidth(),
        accent = accent,
        onClickLabel = "Ouvrir la fiche de ${unit.displayName(catalog)}",
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FactionHexBadge(archetype?.faction ?: io.github.superjojo79.initiative.engine.model.Faction.CONCORDE, 22.dp)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = unit.displayName(catalog),
                    style = MaterialTheme.typography.titleSmall,
                    color = Palette.TextPrimary,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "${archetype?.role?.fr ?: "Combattant"} · Niveau $level",
                    style = MaterialTheme.typography.labelSmall,
                    color = Palette.TextSecondary,
                )
            }
            if (deployed) {
                Spacer(Modifier.width(6.dp))
                InfoPill(text = "Déployée", color = Palette.Success)
            }
        }
        Spacer(Modifier.height(8.dp))
        SecondaryButton(
            text = when {
                deployed -> "Retirer de l'escouade"
                squadFull -> "Escouade complète"
                else -> "Déployer"
            },
            onClick = { vm.toggleSquad(unit.id) },
            modifier = Modifier.fillMaxWidth(),
            enabled = canToggle,
            accent = if (deployed) Palette.Warning else Palette.Accent,
        )
    }
}

@Composable
private fun RosterDetailCard(
    vm: AppViewModel,
    unit: RosterUnit,
    campaign: CampaignState,
    catalog: Catalog,
) {
    val archetype: ArchetypeDef? = catalog.archetypes[unit.archetypeId]
    val accent = archetype?.let { factionPrimary(it.faction) } ?: Palette.Accent
    val resolved: UnitState? = remember(unit, catalog) {
        runCatching {
            BattleFactory.resolveRosterUnit(catalog, unit, 0, Side.PLAYER, Hex(0, 0))
        }.getOrNull()
    }
    val level = runCatching { CampaignRules.levelOf(unit.xp) }.getOrDefault(1)
    val maxLevel = CampaignRules.MAX_LEVEL
    val currentLevelXp = runCatching { CampaignRules.xpForLevel(level) }.getOrDefault(0)
    val nextLevelXp = runCatching { CampaignRules.xpForLevel(level + 1) }.getOrDefault(0)
    val xpProgress = if (level >= maxLevel || nextLevelXp <= currentLevelXp) {
        1f
    } else {
        ((unit.xp - currentLevelXp).toFloat() / (nextLevelXp - currentLevelXp).toFloat()).coerceIn(0f, 1f)
    }
    val abilityName: (String) -> String? = { id -> catalog.abilities[id]?.name?.fr }

    SectionCard(title = "Fiche — ${unit.displayName(catalog)}", accent = accent) {
        // Identité
        Row(verticalAlignment = Alignment.CenterVertically) {
            FactionHexBadge(archetype?.faction ?: io.github.superjojo79.initiative.engine.model.Faction.CONCORDE, 24.dp)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = archetype?.name?.fr ?: unit.archetypeId,
                    style = MaterialTheme.typography.titleMedium,
                    color = Palette.TextPrimary,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "${archetype?.faction?.label() ?: "Faction inconnue"} · ${archetype?.role?.fr ?: "Combattant"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.TextSecondary,
                )
            }
            InfoPill(text = "Niv. $level", color = Palette.Accent)
        }
        Spacer(Modifier.height(8.dp))
        if (archetype != null) {
            Text(
                text = archetype.description.fr,
                style = MaterialTheme.typography.bodySmall,
                color = Palette.TextSecondary,
            )
            Spacer(Modifier.height(8.dp))
        }

        // Expérience
        Text(
            text = if (level >= maxLevel) {
                "Niveau maximal — ${unit.xp} XP"
            } else {
                "${unit.xp} XP · prochain niveau à $nextLevelXp XP (niveau ${level + 1})"
            },
            style = MaterialTheme.typography.labelMedium,
            color = Palette.TextSecondary,
        )
        Spacer(Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { xpProgress },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp),
            color = Palette.Accent,
            trackColor = Palette.SurfaceHigh,
        )

        // Statistiques résolues (talents + équipement)
        Spacer(Modifier.height(12.dp))
        val maxHp = resolved?.maxHp ?: archetype?.maxHp ?: 0
        val armor = resolved?.armor ?: archetype?.armor ?: 0
        val move = resolved?.move ?: archetype?.move ?: 0
        val sight = resolved?.sight ?: archetype?.sight ?: 0
        val initiative = resolved?.initiative ?: archetype?.initiative ?: 0
        val maxShield = resolved?.maxShield ?: archetype?.shield ?: 0
        val maxPa = resolved?.maxPa ?: archetype?.maxPa ?: 0
        val power = resolved?.weapon?.power ?: archetype?.weapon?.power ?: 0
        val minRange = resolved?.weapon?.minRange ?: archetype?.weapon?.minRange ?: 0
        val maxRange = resolved?.weapon?.maxRange ?: archetype?.weapon?.maxRange ?: 1
        StatRow {
            StatChip(label = "PV", value = maxHp.toString(), color = Palette.Success)
            StatChip(label = "Bouclier", value = maxShield.toString(), color = Palette.Cyan)
            StatChip(label = "Armure", value = armor.toString(), color = Palette.TextPrimary)
        }
        Spacer(Modifier.height(6.dp))
        StatRow {
            StatChip(label = "Mvt", value = move.toString(), color = Palette.Cyan)
            StatChip(label = "Vision", value = sight.toString(), color = Palette.TextSecondary)
            StatChip(label = "Init.", value = initiative.toString(), color = Palette.Gold)
        }
        Spacer(Modifier.height(6.dp))
        StatRow {
            StatChip(label = "PA", value = maxPa.toString(), color = Palette.Gold)
            StatChip(label = "Puiss.", value = power.toString(), color = Palette.Danger)
            StatChip(label = "Portée", value = "$minRange–$maxRange", color = Palette.Accent)
        }
        Spacer(Modifier.height(8.dp))
        val weaponDef = archetype?.weapon
        Text(
            text = "Arme : ${weaponDef?.name?.fr ?: "—"}" +
                (weaponDef?.let { " · ${it.kind.label()} · puissance ${resolved?.weapon?.power ?: it.power} · portée ${resolved?.weapon?.minRange ?: it.minRange}–${resolved?.weapon?.maxRange ?: it.maxRange}" } ?: "") +
                (weaponDef?.traits?.takeIf { it.isNotEmpty() }?.let { " · ${it.joinToString(", ") { t -> t.label() }}" } ?: ""),
            style = MaterialTheme.typography.bodySmall,
            color = Palette.TextPrimary,
        )
        if (resolved != null) {
            if (resolved.maxShield > 0) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Régénération de bouclier : ${resolved.shieldRegen} par manche",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.TextSecondary,
                )
            }
            val traits = resolved.traits
            if (traits.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Traits : ${traits.joinToString(", ") { it.label() }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.TextSecondary,
                )
            }
            if (resolved.abilityIds.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Aptitudes",
                    style = MaterialTheme.typography.titleSmall,
                    color = Palette.TextPrimary,
                    fontWeight = FontWeight.Bold,
                )
                resolved.abilityIds.forEach { id ->
                    val def = catalog.abilities[id]
                    Text(
                        text = "• ${def?.name?.fr ?: id}" + (def?.let { " — ${it.description.fr}" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = Palette.TextSecondary,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }

        // Talents
        if (archetype != null && archetype.talents.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Talents",
                style = MaterialTheme.typography.titleMedium,
                color = Palette.TextPrimary,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(6.dp))
            val availableTiers = remember(unit, catalog) {
                runCatching { CampaignRules.availableTalentTiers(unit, catalog) }.getOrDefault(emptyList())
            }
            for (tier in 1..CampaignRules.TALENT_TIERS) {
                val options: List<TalentDef> = archetype.talentsOfTier(tier)
                if (options.isEmpty()) continue
                val chosen = options.firstOrNull { it.id in unit.talents }
                TalentTierBlock(
                    tier = tier,
                    options = options,
                    chosen = chosen,
                    available = tier in availableTiers,
                    requiredLevel = 2 + 2 * (tier - 1),
                    abilityName = abilityName,
                    onChoose = { talentId -> vm.chooseTalent(unit.id, talentId) },
                )
                Spacer(Modifier.height(8.dp))
            }
        }

        // Équipement
        if (archetype != null && archetype.equipPaths.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Équipement",
                style = MaterialTheme.typography.titleMedium,
                color = Palette.TextPrimary,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(6.dp))
            EquipSlot.entries.forEach { slot ->
                val path = archetype.equipPaths.firstOrNull { it.slot == slot } ?: return@forEach
                EquipmentBlock(
                    vm = vm,
                    unit = unit,
                    slot = slot,
                    pathName = path.name.fr,
                    tierCount = path.tiers.size,
                    currentTier = runCatching { CampaignRules.equipTier(unit, slot) }.getOrDefault(1),
                    currentSummary = path.tiers.getOrNull(
                        (runCatching { CampaignRules.equipTier(unit, slot) }.getOrDefault(1) - 1).coerceAtLeast(0),
                    )?.summary?.fr,
                    nextSummary = path.tiers.getOrNull(runCatching { CampaignRules.equipTier(unit, slot) }.getOrDefault(1))?.summary?.fr,
                    nextCost = path.tiers.getOrNull(runCatching { CampaignRules.equipTier(unit, slot) }.getOrDefault(1))?.cost,
                    campaign = campaign,
                )
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun StatRow(content: @Composable () -> Unit) {
    WrapRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalSpacing = 6.dp,
        verticalSpacing = 6.dp,
        content = content,
    )
}

@Composable
private fun TalentTierBlock(
    tier: Int,
    options: List<TalentDef>,
    chosen: TalentDef?,
    available: Boolean,
    requiredLevel: Int,
    abilityName: (String) -> String?,
    onChoose: (String) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = Palette.SurfaceElevated,
        border = BorderStroke(1.dp, if (chosen != null) Palette.Gold.copy(alpha = 0.6f) else Palette.Border),
    ) {
        Column(Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Palier $tier",
                    style = MaterialTheme.typography.titleSmall,
                    color = Palette.Gold,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                if (chosen != null) {
                    InfoPill(text = "Choisi", color = Palette.Gold)
                } else if (available) {
                    InfoPill(text = "À choisir", color = Palette.Success)
                } else {
                    InfoPill(text = "Niveau $requiredLevel requis", color = Palette.TextMuted)
                }
            }
            Spacer(Modifier.height(6.dp))
            if (chosen != null) {
                Text(
                    text = chosen.name.fr,
                    style = MaterialTheme.typography.titleSmall,
                    color = Palette.TextPrimary,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = chosen.description.fr,
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.TextSecondary,
                )
                if (chosen.effects.isNotEmpty()) {
                    Text(
                        text = chosen.effects.joinToString(" · ") { it.label(abilityName) },
                        style = MaterialTheme.typography.labelSmall,
                        color = Palette.Gold,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            } else if (available) {
                Text(
                    text = "Choisissez un talent (définitif) :",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.TextSecondary,
                )
                Spacer(Modifier.height(6.dp))
                options.forEach { option ->
                    SelectableTile(
                        selected = false,
                        onClick = { onChoose(option.id) },
                        modifier = Modifier.fillMaxWidth(),
                        accent = Palette.Gold,
                        onClickLabel = "Choisir le talent ${option.name.fr}",
                        role = androidx.compose.ui.semantics.Role.Button,
                        exposeSelected = false,
                    ) {
                        Text(
                            text = option.name.fr,
                            style = MaterialTheme.typography.titleSmall,
                            color = Palette.TextPrimary,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = option.description.fr,
                            style = MaterialTheme.typography.bodySmall,
                            color = Palette.TextSecondary,
                        )
                        if (option.effects.isNotEmpty()) {
                            Text(
                                text = option.effects.joinToString(" · ") { it.label(abilityName) },
                                style = MaterialTheme.typography.labelSmall,
                                color = Palette.Gold,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            } else {
                Text(
                    text = "Verrouillé — débloqué au niveau $requiredLevel.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.TextMuted,
                )
            }
        }
    }
}

@Composable
private fun EquipmentBlock(
    vm: AppViewModel,
    unit: RosterUnit,
    slot: EquipSlot,
    pathName: String,
    tierCount: Int,
    currentTier: Int,
    currentSummary: String?,
    nextSummary: String?,
    nextCost: EquipCost?,
    campaign: CampaignState,
) {
    val maxTier = minOf(tierCount, CampaignRules.EQUIP_TIERS)
    val canUpgrade = currentTier < maxTier && nextCost != null &&
        campaign.credits >= nextCost.credits &&
        campaign.alloys >= nextCost.alloys &&
        campaign.cores >= nextCost.cores
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = Palette.SurfaceElevated,
        border = BorderStroke(1.dp, Palette.Border),
    ) {
        Column(Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = slot.label(),
                        style = MaterialTheme.typography.titleSmall,
                        color = Palette.TextPrimary,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = pathName,
                        style = MaterialTheme.typography.labelSmall,
                        color = Palette.TextSecondary,
                    )
                }
                InfoPill(text = "Palier $currentTier/$maxTier", color = Palette.Accent)
            }
            Spacer(Modifier.height(6.dp))
            if (currentSummary != null) {
                Text(
                    text = "Actuel : $currentSummary",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.TextSecondary,
                )
            }
            if (currentTier >= maxTier) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Palier maximal atteint.",
                    style = MaterialTheme.typography.labelMedium,
                    color = Palette.Success,
                )
            } else if (nextSummary != null && nextCost != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Palier ${currentTier + 1} : $nextSummary",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.TextPrimary,
                )
                Text(
                    text = "Coût : ${nextCost.format()}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (canUpgrade) Palette.Gold else Palette.Danger,
                )
                if (!canUpgrade) {
                    Text(
                        text = "Ressources insuffisantes.",
                        style = MaterialTheme.typography.labelSmall,
                        color = Palette.TextMuted,
                    )
                }
                Spacer(Modifier.height(8.dp))
                SecondaryButton(
                    text = "Améliorer ${slot.label().lowercase()}",
                    onClick = { vm.upgradeEquipment(unit.id, slot) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = canUpgrade,
                    accent = Palette.Gold,
                )
            }
        }
    }
}

// -------------------------------------------------------------------------------------------------
// Onglet Recrutement
// -------------------------------------------------------------------------------------------------

@Composable
private fun RecruitTab(vm: AppViewModel) {
    val campaign = vm.campaign
    val catalog = vm.catalog
    val recruitable = remember(catalog) {
        catalog.archetypes.values
            .filter { it.recruitCost != null && !it.boss && it.standard }
            .sortedWith(compareBy<ArchetypeDef> { it.faction.ordinal }.thenBy { it.id })
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "recruit_intro") {
            Text(
                text = "Recrutez de nouveaux combattants avec vos crédits, alliages et noyaux. Chaque archétype ne peut être recruté qu'une fois ; le roster compte ${CampaignRules.MAX_ROSTER} places.",
                style = MaterialTheme.typography.bodySmall,
                color = Palette.TextSecondary,
            )
        }
        items(recruitable, key = { "recruit_${it.id}" }) { archetype ->
            val cost = archetype.recruitCost
            val owned = campaign.roster.any { it.archetypeId == archetype.id }
            val rosterFull = campaign.roster.size >= CampaignRules.MAX_ROSTER
            val affordable = cost != null &&
                campaign.credits >= cost.credits &&
                campaign.alloys >= cost.alloys &&
                campaign.cores >= cost.cores
            val canRecruit = cost != null && !owned && !rosterFull && affordable
            val accent = factionPrimary(archetype.faction)
            SectionCard(accent = accent) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FactionHexBadge(archetype.faction, 24.dp)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = archetype.name.fr,
                            style = MaterialTheme.typography.titleMedium,
                            color = Palette.TextPrimary,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "${archetype.faction.shortLabel()} · ${archetype.role.fr}",
                            style = MaterialTheme.typography.labelSmall,
                            color = factionSecondary(archetype.faction),
                        )
                    }
                    if (owned) {
                        InfoPill(text = "Au roster", color = Palette.Success)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = archetype.description.fr,
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.TextSecondary,
                )
                Spacer(Modifier.height(8.dp))
                StatRow {
                    StatChip(label = "PV", value = archetype.maxHp.toString(), color = Palette.Success)
                    StatChip(label = "Armure", value = archetype.armor.toString(), color = Palette.TextPrimary)
                    StatChip(label = "Mvt", value = archetype.move.toString(), color = Palette.Cyan)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Arme : ${archetype.weapon.name.fr} · puissance ${archetype.weapon.power} · portée ${archetype.weapon.minRange}–${archetype.weapon.maxRange}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.TextPrimary,
                )
                if (archetype.abilityIds.isNotEmpty()) {
                    Text(
                        text = "Aptitudes : " + archetype.abilityIds.joinToString(", ") { id -> catalog.abilities[id]?.name?.fr ?: id },
                        style = MaterialTheme.typography.bodySmall,
                        color = Palette.TextSecondary,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = cost?.format() ?: "Non recrutable",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (affordable) Palette.Gold else Palette.Danger,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (!owned && !rosterFull && !affordable) {
                    Text(
                        text = "Ressources insuffisantes.",
                        style = MaterialTheme.typography.labelSmall,
                        color = Palette.TextMuted,
                    )
                } else if (!owned && rosterFull) {
                    Text(
                        text = "Roster complet (${CampaignRules.MAX_ROSTER} unités).",
                        style = MaterialTheme.typography.labelSmall,
                        color = Palette.TextMuted,
                    )
                }
                Spacer(Modifier.height(8.dp))
                PrimaryButton(
                    text = when {
                        owned -> "Déjà recruté"
                        else -> "Recruter"
                    },
                    onClick = { vm.recruit(archetype.id) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = canRecruit,
                )
            }
        }
    }
}
