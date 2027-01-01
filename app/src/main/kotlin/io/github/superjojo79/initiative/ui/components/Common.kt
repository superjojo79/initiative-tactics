package io.github.superjojo79.initiative.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.superjojo79.initiative.ui.theme.Palette

/** Hauteur minimale des cibles tactiles principales (confort sur téléphone). */
val TOUCH_MIN = 48.dp

/** Bouton d'action principal (accent bleu). */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    container: Color = Palette.Accent,
    contentColor: Color = Palette.OnAccent,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = TOUCH_MIN),
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = contentColor,
            disabledContainerColor = Palette.SurfaceHigh,
            disabledContentColor = Palette.TextMuted,
        ),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Bouton secondaire contouré. */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accent: Color = Palette.Accent,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = TOUCH_MIN),
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        border = BorderStroke(1.dp, if (enabled) accent.copy(alpha = 0.7f) else Palette.Border),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = Palette.TextPrimary,
            disabledContentColor = Palette.TextMuted,
        ),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Carte de section sombre avec bordure fine. */
@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    accent: Color = Palette.Accent,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Palette.Surface,
        border = BorderStroke(1.dp, Palette.Border),
    ) {
        Column(Modifier.padding(14.dp)) {
            if (title != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AccentBar(color = accent)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = Palette.TextPrimary,
                        modifier = Modifier.semantics { heading() },
                    )
                }
                Spacer(Modifier.height(10.dp))
            }
            content()
        }
    }
}

/** Petit trait vertical coloré décorant les titres. */
@Composable
private fun AccentBar(color: Color) {
    Spacer(
        Modifier
            .width(4.dp)
            .height(18.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(color),
    )
}

/** Pastille d'information compacte (texte ≥ 13 sp). */
@Composable
fun InfoPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = if (filled) color else color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = if (filled) 1f else 0.55f)),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (filled) Palette.OnAccent else color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

/** Pastille statistique « libellé : valeur ». */
@Composable
fun StatChip(
    label: String,
    value: String,
    color: Color = Palette.TextPrimary,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = Palette.SurfaceElevated,
        border = BorderStroke(1.dp, Palette.Border),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Palette.TextSecondary,
                maxLines = 1,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = color,
                maxLines = 1,
            )
        }
    }
}

/** En-tête d'écran avec bouton retour et titre. */
@Composable
fun ScreenHeader(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    backLabel: String = "Retour",
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(
            onClick = onBack,
            modifier = Modifier.heightIn(min = 44.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Text(
                text = "‹ $backLabel",
                style = MaterialTheme.typography.labelLarge,
                color = Palette.Accent,
            )
        }
        Spacer(Modifier.width(4.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = Palette.TextPrimary,
            modifier = Modifier.weight(1f),
        )
    }
}

/** Bandeau de message (erreur, info) avec bouton de fermeture. */
@Composable
fun MessageBanner(
    text: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Palette.Gold,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.6f)),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.TextPrimary,
                modifier = Modifier
                    .weight(1f)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minWidth = 44.dp, minHeight = 44.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text("OK", style = MaterialTheme.typography.labelMedium, color = color)
            }
        }
    }
}

/** Barre d'onglets simple (sélection par état). */
@Composable
fun TabBar(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        tabs.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = TOUCH_MIN)
                    .testTag("tab_$index")
                    .clip(RoundedCornerShape(12.dp))
                    .selectable(
                        selected = selected,
                        role = Role.Tab,
                        onClick = { onSelect(index) },
                    ),
                shape = RoundedCornerShape(12.dp),
                color = if (selected) Palette.Accent.copy(alpha = 0.22f) else Palette.Surface,
                border = BorderStroke(1.dp, if (selected) Palette.Accent else Palette.Border),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) Palette.Accent else Palette.TextSecondary,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Tuile sélectionnable générique (sélecteur de faction, carte de mission…). */
@Composable
fun SelectableTile(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accent: Color = Palette.Accent,
    onClickLabel: String? = null,
    role: Role = Role.RadioButton,
    exposeSelected: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val background = if (selected) accent.copy(alpha = 0.16f) else Palette.Surface
    val border = if (selected) accent else Palette.Border
    val interaction = modifier.clip(RoundedCornerShape(14.dp)).let { base ->
        if (exposeSelected) {
            base.selectable(
                selected = selected,
                enabled = enabled,
                role = role,
                onClick = onClick,
            )
        } else {
            base.clickable(
                enabled = enabled,
                role = role,
                onClickLabel = onClickLabel,
                onClick = onClick,
            )
        }
    }
    Surface(
        modifier = interaction,
        shape = RoundedCornerShape(14.dp),
        color = background,
        border = BorderStroke(if (selected) 2.dp else 1.dp, border),
    ) {
        Column(Modifier.padding(12.dp), content = content)
    }
}

/**
 * Rangée qui renvoie automatiquement ses enfants à la ligne lorsqu'ils dépassent la largeur disponible.
 * Aucune API expérimentale : chaque enfant est mesuré à sa largeur naturelle (bornée par le conteneur),
 * puis placé ligne par ligne avec les espacements demandés.
 */
@Composable
fun WrapRow(
    modifier: Modifier = Modifier,
    horizontalSpacing: Dp = 6.dp,
    verticalSpacing: Dp = 6.dp,
    content: @Composable () -> Unit,
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val hGap = horizontalSpacing.roundToPx().coerceAtLeast(0)
        val vGap = verticalSpacing.roundToPx().coerceAtLeast(0)
        val bounded = constraints.hasBoundedWidth
        val boundWidth = if (bounded) constraints.maxWidth else Int.MAX_VALUE
        val childConstraints = constraints.copy(minWidth = 0, minHeight = 0)
        val placeables = measurables.map { it.measure(childConstraints) }
        val positions = ArrayList<Pair<Int, Int>>(placeables.size)
        var cursorX = 0
        var cursorY = 0
        var lineHeight = 0
        var maxLineWidth = 0
        for (placeable in placeables) {
            if (cursorX > 0 && cursorX + placeable.width > boundWidth) {
                cursorX = 0
                cursorY += lineHeight + vGap
                lineHeight = 0
            }
            positions.add(cursorX to cursorY)
            cursorX += placeable.width + hGap
            maxLineWidth = maxOf(maxLineWidth, cursorX - hGap)
            lineHeight = maxOf(lineHeight, placeable.height)
        }
        val contentWidth = if (bounded) constraints.maxWidth else maxLineWidth
        val contentHeight = if (placeables.isEmpty()) 0 else cursorY + lineHeight
        val width = contentWidth.coerceIn(constraints.minWidth, constraints.maxWidth)
        val height = contentHeight.coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) {
            placeables.forEachIndexed { index, placeable ->
                val (x, y) = positions[index]
                placeable.placeRelative(x, y)
            }
        }
    }
}

/** Ligne libellé / valeur pour les fiches. */
@Composable
fun KeyValueRow(label: String, value: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.TextSecondary,
            modifier = Modifier.weight(0.42f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.TextPrimary,
            modifier = Modifier.weight(0.58f),
        )
    }
}

/** Bouton texte compact pour barres d'outils. */
@Composable
fun ToolbarTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean? = null,
    color: Color = Palette.Accent,
    role: Role = Role.Button,
) {
    val isSelected = selected == true
    val base = modifier
        .heightIn(min = 44.dp)
        .clip(RoundedCornerShape(10.dp))
    val interaction = if (selected != null) {
        base.selectable(
            selected = selected,
            role = role,
            onClick = onClick,
        )
    } else {
        base.clickable(role = role, onClickLabel = text, onClick = onClick)
    }
    Surface(
        modifier = interaction,
        shape = RoundedCornerShape(10.dp),
        color = if (isSelected) color.copy(alpha = 0.22f) else Palette.SurfaceElevated,
        border = BorderStroke(1.dp, if (isSelected) color else Palette.Border),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = if (isSelected) color else Palette.TextPrimary,
                textAlign = TextAlign.Center,
                maxLines = 2,
            )
        }
    }
}
