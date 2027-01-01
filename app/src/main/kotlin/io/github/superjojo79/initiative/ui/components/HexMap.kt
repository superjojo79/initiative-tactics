package io.github.superjojo79.initiative.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.superjojo79.initiative.engine.catalog.ArchetypeDef
import io.github.superjojo79.initiative.engine.catalog.Catalog
import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.engine.model.Barrier
import io.github.superjojo79.initiative.engine.model.Beacon
import io.github.superjojo79.initiative.engine.model.Bridge
import io.github.superjojo79.initiative.engine.model.Console
import io.github.superjojo79.initiative.engine.model.Explosive
import io.github.superjojo79.initiative.engine.model.Feature
import io.github.superjojo79.initiative.engine.model.Generator
import io.github.superjojo79.initiative.engine.model.Hex
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.model.TerrainType
import io.github.superjojo79.initiative.engine.model.Tile
import io.github.superjojo79.initiative.engine.model.Turret
import io.github.superjojo79.initiative.engine.model.UnitState
import io.github.superjojo79.initiative.ui.AppViewModel
import io.github.superjojo79.initiative.ui.BattleHighlights
import io.github.superjojo79.initiative.ui.BattleUiState
import io.github.superjojo79.initiative.ui.HexLayout
import io.github.superjojo79.initiative.ui.Pt
import io.github.superjojo79.initiative.ui.UnitSilhouette
import io.github.superjojo79.initiative.ui.battleMapSummary
import io.github.superjojo79.initiative.ui.silhouetteOf
import io.github.superjojo79.initiative.ui.theme.Palette
import io.github.superjojo79.initiative.ui.theme.factionPrimary
import io.github.superjojo79.initiative.ui.theme.factionSecondary
import io.github.superjojo79.initiative.ui.theme.statusColor
import io.github.superjojo79.initiative.ui.theme.terrainFill
import kotlin.math.cos
import kotlin.math.sin

/**
 * Carte de bataille hexagonale dessinée sur Canvas : terrain, éléments, unités, surlignages.
 * Le pinch-zoom et le glissement sont gérés par gestes tactiles ; les boutons de zoom complètent
 * l'accessibilité.
 */
@Composable
fun HexMapView(vm: AppViewModel, state: BattleState, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val bf = state.battlefield
    val paddingPx = with(density) { 8.dp.toPx() }
    val layout = remember(canvasSize, bf.width, bf.height, paddingPx) {
        HexLayout.fit(
            width = bf.width,
            height = bf.height,
            canvasWidth = canvasSize.width.toFloat(),
            canvasHeight = canvasSize.height.toFloat(),
            padding = paddingPx,
        )
    }
    val zoom = vm.mapZoom
    val panX = vm.mapPanX
    val panY = vm.mapPanY
    val ui = vm.battleUi
    val highlights = vm.highlights
    val serial = vm.battleSerial
    val mapSummary = remember(state, ui, highlights, vm.catalog) {
        battleMapSummary(state, ui, highlights, vm.catalog)
    }

    Canvas(
        modifier = modifier
            .onSizeChanged {
                canvasSize = it
                vm.onMapSizeChanged(it.width, it.height)
            }
            .testTag("battle_map")
            .semantics {
                contentDescription = mapSummary
            }
            .pointerInput(canvasSize, bf.width, bf.height, serial) {
                detectTransformGestures { centroid, pan, zoomChange, _ ->
                    vm.transformMap(centroid, pan, zoomChange)
                }
            }
            .pointerInput(canvasSize, bf.width, bf.height, serial) {
                detectTapGestures { offset ->
                    val z = vm.mapZoom.coerceAtLeast(0.01f)
                    val mapX = (offset.x - vm.mapPanX) / z
                    val mapY = (offset.y - vm.mapPanY) / z
                    val hex = layout.hexAt(mapX, mapY)
                    if (hex != null && bf.contains(hex)) {
                        vm.onHexTapped(hex)
                    }
                }
            },
    ) {
        drawRect(color = Palette.MapBackdrop)
        if (layout.hexSize <= 0f) return@Canvas
        withTransform({
            translate(left = panX, top = panY)
            scale(scaleX = zoom, scaleY = zoom, pivot = Offset.Zero)
        }) {
            drawBattlefield(state, layout, ui, highlights, textMeasurer, vm.catalog)
        }
    }
}

/** Boutons de zoom et de recentrage (accessibles, cibles ≥ 44 dp). */
@Composable
fun MapZoomControls(
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Palette.Surface.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, Palette.Border),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            MapControlButton("+", "Zoom avant", onZoomIn)
            MapControlButton("−", "Zoom arrière", onZoomOut)
            MapControlButton("1:1", "Recentrer la carte", onReset)
        }
    }
}

@Composable
private fun MapControlButton(symbol: String, description: String, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(46.dp)
            .semantics { contentDescription = description },
    ) {
        Text(
            text = symbol,
            color = Palette.TextPrimary,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

// -------------------------------------------------------------------------------------------------
// Dessin
// -------------------------------------------------------------------------------------------------

private fun DrawScope.drawBattlefield(
    state: BattleState,
    layout: HexLayout,
    ui: BattleUiState,
    highlights: BattleHighlights,
    textMeasurer: TextMeasurer,
    catalog: Catalog,
) {
    val size = layout.hexSize
    val abilityMode = ui.selectedAbilityId != null
    val interactMode = ui.interactMode && !abilityMode
    val normalMode = !abilityMode && !interactMode

    // 1. Cases (terrain, texture, élévation, bordure)
    state.battlefield.tiles.forEach { (hex, tile) ->
        drawTile(hex, tile, layout)
    }

    // 2. Remplissages des surlignages
    if (normalMode) {
        fillHexes(highlights.reachable, layout, Palette.HighlightMove.copy(alpha = 0.24f))
        fillHexes(highlights.attackTargets, layout, Palette.HighlightAttack.copy(alpha = 0.28f))
    }
    if (abilityMode) {
        fillHexes(highlights.abilityTargets, layout, Palette.HighlightAbility.copy(alpha = 0.30f))
    }
    if (interactMode) {
        fillHexes(highlights.interactTargets, layout, Palette.HighlightInteract.copy(alpha = 0.28f))
    }

    // 3. Éléments
    state.battlefield.tiles.forEach { (hex, tile) ->
        tile.feature?.let { drawFeature(hex, it, layout) }
    }

    // 4. Contours des surlignages
    if (normalMode) {
        strokeHexes(highlights.reachable, layout, Palette.HighlightMove.copy(alpha = 0.85f), size * 0.09f)
        strokeHexes(highlights.attackTargets, layout, Palette.HighlightAttack, size * 0.12f)
    }
    if (abilityMode) {
        strokeHexes(highlights.abilityTargets, layout, Palette.HighlightAbility, size * 0.12f)
    }
    if (interactMode) {
        strokeHexes(highlights.interactTargets, layout, Palette.HighlightInteract, size * 0.12f)
    }

    // 5. Unités
    drawUnits(state, layout, ui, highlights, textMeasurer, catalog)

    // 6. Cible en attente de confirmation
    ui.pendingConfirm?.targetHex?.let { target ->
        val path = hexPath(layout, target)
        if (path != null) {
            drawPath(path, Palette.Gold.copy(alpha = 0.22f))
            drawPath(
                path,
                Palette.Gold,
                style = Stroke(width = (size * 0.17f).coerceAtLeast(2.5f), cap = StrokeCap.Round),
            )
        }
    }
}

private fun hexPath(layout: HexLayout, hex: Hex): Path? {
    val corners = layout.corners(hex)
    if (corners.size != 6) return null
    return Path().apply {
        moveTo(corners[0].x, corners[0].y)
        for (i in 1 until corners.size) lineTo(corners[i].x, corners[i].y)
        close()
    }
}

private fun polygonPath(center: Offset, radius: Float, sides: Int, startDeg: Float): Path {
    val path = Path()
    for (i in 0 until sides) {
        val angle = Math.toRadians((startDeg + 360.0 * i / sides)).toFloat()
        val x = center.x + radius * cos(angle)
        val y = center.y + radius * sin(angle)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

private fun starPath(center: Offset, outer: Float, inner: Float, points: Int, startDeg: Float): Path {
    val path = Path()
    val total = points * 2
    for (i in 0 until total) {
        val r = if (i % 2 == 0) outer else inner
        val angle = Math.toRadians((startDeg + 180.0 * i / points)).toFloat()
        val x = center.x + r * cos(angle)
        val y = center.y + r * sin(angle)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

private fun DrawScope.fillHexes(hexes: Set<Hex>, layout: HexLayout, color: Color) {
    for (hex in hexes) {
        val path = hexPath(layout, hex) ?: continue
        drawPath(path, color)
    }
}

private fun DrawScope.strokeHexes(hexes: Set<Hex>, layout: HexLayout, color: Color, width: Float) {
    val stroke = Stroke(width = width.coerceAtLeast(1.2f), cap = StrokeCap.Round)
    for (hex in hexes) {
        val path = hexPath(layout, hex) ?: continue
        drawPath(path, color, style = stroke)
    }
}

private fun DrawScope.drawTile(hex: Hex, tile: Tile, layout: HexLayout) {
    val size = layout.hexSize
    val path = hexPath(layout, hex) ?: return
    val c = layout.center(hex)
    val cx = c.x
    val cy = c.y

    drawPath(path, terrainFill(tile.terrain))

    when (tile.terrain) {
        TerrainType.PLAIN -> Unit
        TerrainType.DEBRIS -> {
            val debrisColor = Color(0xCC7E88A3)
            drawRoundRect(
                color = debrisColor,
                topLeft = Offset(cx - size * 0.40f, cy - size * 0.26f),
                size = Size(size * 0.32f, size * 0.16f),
                cornerRadius = CornerRadius(2f, 2f),
            )
            drawRoundRect(
                color = debrisColor.copy(alpha = 0.7f),
                topLeft = Offset(cx + size * 0.06f, cy - size * 0.02f),
                size = Size(size * 0.36f, size * 0.14f),
                cornerRadius = CornerRadius(2f, 2f),
            )
            drawRoundRect(
                color = debrisColor.copy(alpha = 0.85f),
                topLeft = Offset(cx - size * 0.22f, cy + size * 0.22f),
                size = Size(size * 0.26f, size * 0.13f),
                cornerRadius = CornerRadius(2f, 2f),
            )
        }
        TerrainType.SPORES -> {
            drawCircle(Color(0xCC6FD08C), radius = size * 0.12f, center = Offset(cx - size * 0.24f, cy - size * 0.16f))
            drawCircle(Color(0xAA8FE3A6), radius = size * 0.085f, center = Offset(cx + size * 0.24f, cy - size * 0.02f))
            drawCircle(Color(0xBB6FD08C), radius = size * 0.14f, center = Offset(cx + size * 0.02f, cy + size * 0.26f))
            drawCircle(Color(0x887FD89A), radius = size * 0.06f, center = Offset(cx - size * 0.05f, cy - size * 0.30f))
        }
        TerrainType.PLASMA -> {
            drawCircle(Color(0x44E060C0), radius = size * 0.40f, center = Offset(cx, cy))
            val wave = Path().apply {
                moveTo(cx - size * 0.55f, cy - size * 0.06f)
                quadraticTo(cx - size * 0.20f, cy - size * 0.34f, cx, cy - size * 0.06f)
                quadraticTo(cx + size * 0.20f, cy + size * 0.22f, cx + size * 0.55f, cy - size * 0.04f)
            }
            drawPath(wave, Color(0xEEFF7AE0), style = Stroke(width = (size * 0.10f).coerceAtLeast(1.6f), cap = StrokeCap.Round))
            val wave2 = Path().apply {
                moveTo(cx - size * 0.48f, cy + size * 0.26f)
                quadraticTo(cx - size * 0.10f, cy + size * 0.04f, cx + size * 0.10f, cy + size * 0.28f)
                quadraticTo(cx + size * 0.26f, cy + size * 0.42f, cx + size * 0.48f, cy + size * 0.24f)
            }
            drawPath(wave2, Color(0x99FFB0F0), style = Stroke(width = (size * 0.07f).coerceAtLeast(1.2f), cap = StrokeCap.Round))
        }
        TerrainType.CRYSTAL -> {
            val shard1 = Path().apply {
                moveTo(cx - size * 0.34f, cy + size * 0.34f)
                lineTo(cx - size * 0.12f, cy - size * 0.42f)
                lineTo(cx + size * 0.10f, cy + size * 0.32f)
                close()
            }
            drawPath(shard1, Color(0xCC7FD9FF))
            drawPath(shard1, Color(0xFFD9F7FF), style = Stroke(width = (size * 0.05f).coerceAtLeast(1f)))
            val shard2 = Path().apply {
                moveTo(cx + size * 0.04f, cy + size * 0.36f)
                lineTo(cx + size * 0.28f, cy - size * 0.22f)
                lineTo(cx + size * 0.44f, cy + size * 0.28f)
                close()
            }
            drawPath(shard2, Color(0x99B6EEFF))
            drawPath(shard2, Color(0xFFD9F7FF).copy(alpha = 0.8f), style = Stroke(width = (size * 0.04f).coerceAtLeast(1f)))
        }
        TerrainType.BLOCK -> {
            val outer = polygonPath(Offset(cx, cy), size * 0.68f, 6, -90f)
            drawPath(outer, Color(0xFF3B4360))
            drawPath(outer, Color(0xFF556290), style = Stroke(width = (size * 0.06f).coerceAtLeast(1.2f)))
            val inner = polygonPath(Offset(cx, cy), size * 0.40f, 6, -90f)
            drawPath(inner, Color(0xFF4B5678), style = Stroke(width = (size * 0.05f).coerceAtLeast(1f)))
        }
        TerrainType.VOID -> {
            drawCircle(Color(0x99DFE8FF), radius = (size * 0.035f).coerceAtLeast(1f), center = Offset(cx - size * 0.28f, cy - size * 0.22f))
            drawCircle(Color(0x77DFE8FF), radius = (size * 0.028f).coerceAtLeast(0.8f), center = Offset(cx + size * 0.30f, cy + size * 0.12f))
            drawCircle(Color(0x88DFE8FF), radius = (size * 0.03f).coerceAtLeast(0.8f), center = Offset(cx + size * 0.04f, cy - size * 0.36f))
        }
    }

    // Élévation : voile chaud + liseré interne
    if (tile.elevation > 0) {
        drawPath(path, Color(0x26FFE7A8))
        val inner = polygonPath(Offset(cx, cy), size * 0.78f, 6, -90f)
        drawPath(
            inner,
            Color(0xAAFFE7A8),
            style = Stroke(width = (size * 0.085f).coerceAtLeast(1.5f)),
        )
    }

    // Indice de couvert pour les terrains à demi-couvert (débris, spores)
    if (tile.terrain == TerrainType.DEBRIS || tile.terrain == TerrainType.SPORES) {
        val mx = cx + size * 0.46f
        val my = cy - size * 0.46f
        val w = (size * 0.07f).coerceAtLeast(1.4f)
        val markColor = Color(0xDDDDE8FF)
        drawLine(markColor, Offset(mx - size * 0.13f, my), Offset(mx, my - size * 0.13f), strokeWidth = w, cap = StrokeCap.Round)
        drawLine(markColor, Offset(mx, my - size * 0.13f), Offset(mx + size * 0.13f, my), strokeWidth = w, cap = StrokeCap.Round)
    }

    val borderColor = when (tile.terrain) {
        TerrainType.VOID -> Color(0xFF192645)
        TerrainType.CRYSTAL, TerrainType.BLOCK -> Color(0xFF3D5286)
        else -> Palette.HexBorder
    }
    drawPath(path, borderColor, style = Stroke(width = (size * 0.055f).coerceAtLeast(1f)))
}

private fun DrawScope.drawFeature(hex: Hex, feature: Feature, layout: HexLayout) {
    val size = layout.hexSize
    val c = layout.center(hex)
    val cx = c.x
    val cy = c.y

    when (feature) {
        is Explosive -> {
            val side = size * 0.78f
            drawRoundRect(
                color = Color(0xFFD9482B),
                topLeft = Offset(cx - side / 2f, cy - side / 2f),
                size = Size(side, side),
                cornerRadius = CornerRadius(size * 0.10f, size * 0.10f),
            )
            drawRoundRect(
                color = Color(0xFFFFC29A),
                topLeft = Offset(cx - side / 2f, cy - side / 2f),
                size = Size(side, side),
                cornerRadius = CornerRadius(size * 0.10f, size * 0.10f),
                style = Stroke(width = (size * 0.06f).coerceAtLeast(1.2f)),
            )
            val w = (size * 0.07f).coerceAtLeast(1.4f)
            drawLine(Color(0xFFFFE3CC), Offset(cx - side * 0.24f, cy - side * 0.24f), Offset(cx + side * 0.24f, cy + side * 0.24f), strokeWidth = w, cap = StrokeCap.Round)
            drawLine(Color(0xFFFFE3CC), Offset(cx + side * 0.24f, cy - side * 0.24f), Offset(cx - side * 0.24f, cy + side * 0.24f), strokeWidth = w, cap = StrokeCap.Round)
            drawMiniBar(cx, cy + size * 0.64f, size * 0.66f, ratio(feature.hp, feature.maxHp), Palette.Warning)
        }
        is Console -> {
            val used = feature.used
            val body = if (used) Color(0xFF3A4356) else Color(0xFF1C6E8C)
            val screen = if (used) Color(0xFF5A637B) else Color(0xFF59E1FF)
            val w = size * 0.86f
            val h = size * 0.66f
            drawRoundRect(
                color = body,
                topLeft = Offset(cx - w / 2f, cy - h / 2f),
                size = Size(w, h),
                cornerRadius = CornerRadius(size * 0.08f, size * 0.08f),
            )
            drawRoundRect(
                color = screen.copy(alpha = if (used) 0.7f else 0.92f),
                topLeft = Offset(cx - w * 0.36f, cy - h * 0.32f),
                size = Size(w * 0.72f, h * 0.50f),
                cornerRadius = CornerRadius(size * 0.04f, size * 0.04f),
            )
            drawRoundRect(
                color = if (used) Color(0xFF6B7693) else Color(0xFFB8F3FF),
                topLeft = Offset(cx - w / 2f, cy - h / 2f),
                size = Size(w, h),
                cornerRadius = CornerRadius(size * 0.08f, size * 0.08f),
                style = Stroke(width = (size * 0.055f).coerceAtLeast(1.1f)),
            )
            if (!used) {
                drawLine(
                    Color(0xFF0B3B4D),
                    Offset(cx - w * 0.22f, cy - h * 0.10f),
                    Offset(cx + w * 0.22f, cy - h * 0.10f),
                    strokeWidth = (size * 0.05f).coerceAtLeast(1f),
                    cap = StrokeCap.Round,
                )
            }
        }
        is Turret -> {
            val baseColor = if (feature.active) Color(0xFF59637E) else Color(0xFF333B4F)
            val sideC = if (feature.side == Side.PLAYER) Palette.PlayerRing else Palette.EnemyRing
            drawCircle(baseColor, radius = size * 0.36f, center = Offset(cx, cy))
            drawCircle(sideC, radius = size * 0.36f, center = Offset(cx, cy), style = Stroke(width = (size * 0.075f).coerceAtLeast(1.4f)))
            val barrelEnd = Offset(cx + size * 0.44f, cy - size * 0.30f)
            drawLine(
                if (feature.active) Color(0xFFD5DEF5) else Color(0xFF6A748F),
                Offset(cx, cy),
                barrelEnd,
                strokeWidth = (size * 0.16f).coerceAtLeast(2.4f),
                cap = StrokeCap.Round,
            )
            drawCircle(if (feature.active) Color(0xFF9FE3FF) else Color(0xFF6A748F), radius = size * 0.10f, center = Offset(cx, cy))
            drawMiniBar(cx, cy + size * 0.62f, size * 0.66f, ratio(feature.hp, feature.maxHp), Palette.Danger)
        }
        is Generator -> {
            val glow = if (feature.active) Color(0x55C79BFF) else Color(0x00000000)
            drawCircle(glow, radius = size * 0.62f, center = Offset(cx, cy))
            val body = polygonPath(Offset(cx, cy), size * 0.48f, 6, -90f)
            drawPath(body, if (feature.active) Color(0xFF4B2E86) else Color(0xFF33344A))
            drawPath(
                body,
                if (feature.active) Color(0xFFD6B8FF) else Color(0xFF7A7C99),
                style = Stroke(width = (size * 0.065f).coerceAtLeast(1.3f)),
            )
            drawCircle(
                if (feature.active) Color(0xFFC79BFF) else Color(0xFF7A7C99),
                radius = size * 0.16f,
                center = Offset(cx, cy),
            )
            drawMiniBar(cx, cy + size * 0.66f, size * 0.66f, ratio(feature.hp, feature.maxHp), Palette.Purple)
        }
        is Barrier -> {
            val w = (size * 0.17f).coerceAtLeast(2.5f)
            drawLine(Color(0xFF123A44), Offset(cx - size * 0.46f, cy + size * 0.34f), Offset(cx + size * 0.46f, cy - size * 0.34f), strokeWidth = w * 1.7f, cap = StrokeCap.Round)
            drawLine(Color(0xFF67F0FF), Offset(cx - size * 0.46f, cy + size * 0.34f), Offset(cx + size * 0.46f, cy - size * 0.34f), strokeWidth = w, cap = StrokeCap.Round)
            drawMiniBar(cx, cy + size * 0.64f, size * 0.66f, ratio(feature.hp, feature.maxHp), Palette.Cyan)
        }
        is Beacon -> {
            drawCircle(Color(0x33FFC857), radius = size * 0.42f, center = Offset(cx, cy))
            drawCircle(Color(0x55FFC857), radius = size * 0.26f, center = Offset(cx, cy))
            val diamond = Path().apply {
                moveTo(cx, cy - size * 0.26f)
                lineTo(cx + size * 0.18f, cy)
                lineTo(cx, cy + size * 0.26f)
                lineTo(cx - size * 0.18f, cy)
                close()
            }
            drawPath(diamond, Palette.Gold)
            drawPath(diamond, Color(0xFFFFF2CC), style = Stroke(width = (size * 0.04f).coerceAtLeast(1f)))
        }
        is Bridge -> {
            val active = feature.active
            val deck = if (active) Color(0xFFE7A84B) else Color(0x66707C99)
            if (active) {
                hexPath(layout, hex)?.let { drawPath(it, Color(0x33E7A84B)) }
            } else {
                hexPath(layout, hex)?.let {
                    drawPath(
                        it,
                        Color(0x88707C99),
                        style = Stroke(
                            width = (size * 0.06f).coerceAtLeast(1.2f),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(size * 0.18f, size * 0.14f)),
                        ),
                    )
                }
            }
            for (i in -1..1) {
                val y = cy + i * size * 0.22f
                val half = size * 0.60f * (1f - 0.22f * kotlin.math.abs(i))
                drawLine(deck, Offset(cx - half, y), Offset(cx + half, y), strokeWidth = (size * 0.10f).coerceAtLeast(2f), cap = StrokeCap.Round)
            }
        }
    }
}

private fun ratio(value: Int, max: Int): Float = if (max <= 0) 0f else value.toFloat() / max.toFloat()

private fun DrawScope.drawMiniBar(cx: Float, cy: Float, width: Float, fraction: Float, color: Color) {
    val h = (width * 0.17f).coerceAtLeast(3f)
    val left = cx - width / 2f
    val top = cy - h / 2f
    drawRoundRect(
        color = Color(0xDD03060F),
        topLeft = Offset(left, top),
        size = Size(width, h),
        cornerRadius = CornerRadius(h / 2f, h / 2f),
    )
    val f = fraction.coerceIn(0f, 1f)
    if (f > 0f) {
        drawRoundRect(
            color = color,
            topLeft = Offset(left, top),
            size = Size(width * f, h),
            cornerRadius = CornerRadius(h / 2f, h / 2f),
        )
    }
    drawRoundRect(
        color = Color(0x66FFFFFF),
        topLeft = Offset(left, top),
        size = Size(width, h),
        cornerRadius = CornerRadius(h / 2f, h / 2f),
        style = Stroke(width = 1f),
    )
}

private fun DrawScope.drawUnits(
    state: BattleState,
    layout: HexLayout,
    ui: BattleUiState,
    highlights: BattleHighlights,
    textMeasurer: TextMeasurer,
    catalog: Catalog,
) {
    val size = layout.hexSize
    val playerCanChoose = state.activeSide == Side.PLAYER &&
        state.activeUnitId == null &&
        state.pending == null &&
        state.outcome == null
    val activatable = if (playerCanChoose) highlights.activatableUnitIds.toSet() else emptySet()
    val units = state.units.values
        .filter { it.alive }
        .sortedBy { unit ->
            when {
                unit.id == state.activeUnitId -> 2
                unit.side == Side.PLAYER && unit.id == ui.selectedUnitId -> 1
                else -> 0
            }
        }
    for (unit in units) {
        if (unit.id in activatable) {
            val path = hexPath(layout, unit.pos)
            if (path != null) {
                drawPath(path, Palette.Gold.copy(alpha = 0.30f))
                drawPath(
                    path,
                    Palette.Gold.copy(alpha = 0.85f),
                    style = Stroke(width = (size * 0.09f).coerceAtLeast(1.6f), cap = StrokeCap.Round),
                )
            }
        }
        val isActive = unit.id == state.activeUnitId
        val isSelected = unit.side == Side.PLAYER && unit.id == ui.selectedUnitId
        drawUnit(unit, layout.center(unit.pos), size, isActive, isSelected, textMeasurer, catalog)
    }
}

private fun DrawScope.drawUnit(
    unit: UnitState,
    center: Pt,
    size: Float,
    isActive: Boolean,
    isSelected: Boolean,
    textMeasurer: TextMeasurer,
    catalog: Catalog,
) {
    val cx = center.x
    val cy = center.y
    val arch: ArchetypeDef? = catalog.archetypes[unit.archetypeId]
    val main = factionPrimary(unit.faction)
    val second = factionSecondary(unit.faction)
    val dim = unit.activated && !isActive
    val alpha = if (dim) 0.55f else 1f
    val radius = size * (if (arch?.boss == true) 0.50f else 0.43f)
    val shapeCenter = Offset(cx, cy - size * 0.08f)

    // Halo et anneau de l'unité active
    if (isActive) {
        drawCircle(Palette.Gold.copy(alpha = 0.20f), radius = radius * 1.95f, center = shapeCenter)
        drawCircle(
            Palette.Gold,
            radius = radius * 1.62f,
            center = shapeCenter,
            style = Stroke(width = (size * 0.08f).coerceAtLeast(2f)),
        )
    }
    // Anneau de sélection (unité choisie hors activation)
    if (isSelected && !isActive) {
        drawCircle(
            Color.White.copy(alpha = 0.9f),
            radius = radius * 1.62f,
            center = shapeCenter,
            style = Stroke(
                width = (size * 0.065f).coerceAtLeast(1.5f),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(size * 0.16f, size * 0.12f)),
            ),
        )
    }

    // Silhouette du rôle
    drawSilhouette(
        shape = silhouetteOf(arch),
        c = shapeCenter,
        r = radius,
        fill = main.copy(alpha = alpha),
        accent = second.copy(alpha = alpha),
    )

    // Contour de camp (allié clair / ennemi rouge)
    val ringColor = (if (unit.side == Side.PLAYER) Palette.PlayerRing else Palette.EnemyRing).copy(alpha = alpha)
    drawCircle(
        ringColor,
        radius = radius * 1.14f,
        center = shapeCenter,
        style = Stroke(width = (size * 0.07f).coerceAtLeast(1.4f)),
    )

    // Jauge de PV (anneau autour de l'unité)
    val hpFraction = ratio(unit.hp, unit.maxHp)
    val hpColor = when {
        hpFraction > 0.6f -> Palette.Success
        hpFraction > 0.3f -> Palette.Warning
        else -> Palette.Danger
    }
    drawRingGauge(shapeCenter, radius * 1.34f, hpFraction, hpColor.copy(alpha = alpha), (size * 0.09f).coerceAtLeast(2f))

    // Jauge de bouclier (anneau externe cyan)
    if (unit.maxShield > 0) {
        val shieldFraction = ratio(unit.shield, unit.maxShield)
        drawRingGauge(shapeCenter, radius * 1.56f, shieldFraction, Palette.Cyan.copy(alpha = alpha), (size * 0.07f).coerceAtLeast(1.6f))
    }

    // Initiale de l'archétype au centre
    val initial = (arch?.name?.fr ?: unit.archetypeId).firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    val fontSizePx = (radius * 1.02f).coerceAtLeast(5f)
    val style = TextStyle(
        color = Color.White.copy(alpha = (if (dim) 0.75f else 1f)),
        fontSize = fontSizePx.toSp(),
        fontWeight = FontWeight.Bold,
    )
    val measured = textMeasurer.measure(initial, style)
    drawText(
        textLayoutResult = measured,
        topLeft = Offset(shapeCenter.x - measured.size.width / 2f, shapeCenter.y - measured.size.height / 2f),
    )

    // Pastilles de statut au-dessus de l'unité
    val statuses = unit.statuses.keys.take(5).toList()
    if (statuses.isNotEmpty()) {
        val dotR = (size * 0.085f).coerceAtLeast(2.4f)
        val step = dotR * 2.4f
        val total = step * (statuses.size - 1)
        var sx = cx - total / 2f
        val sy = cy - size * 0.80f
        for (status in statuses) {
            drawCircle(Color(0xEE050912), radius = dotR * 1.35f, center = Offset(sx, sy))
            drawCircle(statusColor(status), radius = dotR, center = Offset(sx, sy))
            sx += step
        }
    }

    // Badge « chef »
    if ("chef" in unit.tags) {
        drawChefBadge(Offset(cx - size * 0.44f, cy - size * 0.46f), size * 0.15f)
    }
}

private fun DrawScope.drawRingGauge(c: Offset, radius: Float, fraction: Float, color: Color, width: Float) {
    drawCircle(Color(0xAA030810), radius = radius, center = c, style = Stroke(width = width))
    val f = fraction.coerceIn(0f, 1f)
    if (f > 0f) {
        drawArc(
            color = color,
            startAngle = -90f,
            sweepAngle = 360f * f,
            useCenter = false,
            topLeft = Offset(c.x - radius, c.y - radius),
            size = Size(radius * 2f, radius * 2f),
            style = Stroke(width = width, cap = StrokeCap.Round),
        )
    }
}

private fun DrawScope.drawSilhouette(shape: UnitSilhouette, c: Offset, r: Float, fill: Color, accent: Color) {
    val strokeW = (r * 0.20f).coerceAtLeast(1.4f)
    when (shape) {
        UnitSilhouette.RANGED -> {
            drawCircle(fill, radius = r, center = c)
            drawCircle(accent, radius = r * 0.60f, center = c, style = Stroke(strokeW))
        }
        UnitSilhouette.HEAVY -> {
            val side = r * 1.76f
            drawRoundRect(
                color = fill,
                topLeft = Offset(c.x - side / 2f, c.y - side / 2f),
                size = Size(side, side),
                cornerRadius = CornerRadius(r * 0.22f, r * 0.22f),
            )
            val inner = r * 0.44f
            drawRoundRect(
                color = accent,
                topLeft = Offset(c.x - inner, c.y - inner),
                size = Size(inner * 2f, inner * 2f),
                cornerRadius = CornerRadius(r * 0.12f, r * 0.12f),
                style = Stroke(strokeW * 0.8f),
            )
        }
        UnitSilhouette.SCOUT -> {
            val outer = Path().apply {
                moveTo(c.x, c.y - r * 1.10f)
                lineTo(c.x + r * 0.98f, c.y + r * 0.82f)
                lineTo(c.x - r * 0.98f, c.y + r * 0.82f)
                close()
            }
            drawPath(outer, fill)
            val inner = Path().apply {
                moveTo(c.x, c.y - r * 0.48f)
                lineTo(c.x + r * 0.44f, c.y + r * 0.38f)
                lineTo(c.x - r * 0.44f, c.y + r * 0.38f)
                close()
            }
            drawPath(inner, accent, style = Stroke(strokeW * 0.75f))
        }
        UnitSilhouette.MELEE -> {
            val outer = Path().apply {
                moveTo(c.x, c.y - r * 1.08f)
                lineTo(c.x + r * 0.94f, c.y)
                lineTo(c.x, c.y + r * 1.08f)
                lineTo(c.x - r * 0.94f, c.y)
                close()
            }
            drawPath(outer, fill)
            val inner = Path().apply {
                moveTo(c.x, c.y - r * 0.52f)
                lineTo(c.x + r * 0.46f, c.y)
                lineTo(c.x, c.y + r * 0.52f)
                lineTo(c.x - r * 0.46f, c.y)
                close()
            }
            drawPath(inner, accent, style = Stroke(strokeW * 0.75f))
        }
        UnitSilhouette.SHIELD -> {
            val outer = polygonPath(c, r * 1.06f, 6, -90f)
            drawPath(outer, fill)
            drawPath(polygonPath(c, r * 0.62f, 6, -90f), accent, style = Stroke(strokeW * 0.9f))
        }
        UnitSilhouette.BOSS -> {
            val outer = starPath(c, r * 1.18f, r * 0.64f, 8, -90f)
            drawPath(outer, fill)
            drawCircle(accent.copy(alpha = 0.45f), radius = r * 0.44f, center = c)
            drawPath(outer, accent, style = Stroke(strokeW * 0.7f))
        }
    }
}

private fun DrawScope.drawChefBadge(center: Offset, r: Float) {
    val path = Path().apply {
        moveTo(center.x - r, center.y + r * 0.8f)
        lineTo(center.x - r, center.y - r * 0.3f)
        lineTo(center.x - r * 0.4f, center.y + r * 0.2f)
        lineTo(center.x, center.y - r * 0.9f)
        lineTo(center.x + r * 0.4f, center.y + r * 0.2f)
        lineTo(center.x + r, center.y - r * 0.3f)
        lineTo(center.x + r, center.y + r * 0.8f)
        close()
    }
    drawPath(path, Palette.Gold)
    drawPath(path, Color(0xFF6B4A00), style = Stroke(width = (r * 0.22f).coerceAtLeast(1f)))
}

