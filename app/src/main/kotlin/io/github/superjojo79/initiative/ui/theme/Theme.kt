package io.github.superjojo79.initiative.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.superjojo79.initiative.engine.model.Faction
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.model.StatusType
import io.github.superjojo79.initiative.engine.model.TerrainType

/** Palette spatiale sombre et lisible de l'application. */
object Palette {
    val SpaceBlack = Color(0xFF060913)
    val MapBackdrop = Color(0xFF04070E)
    val Surface = Color(0xFF0D1428)
    val SurfaceElevated = Color(0xFF131D3A)
    val SurfaceHigh = Color(0xFF1A2748)
    val Border = Color(0xFF2A3A66)

    val TextPrimary = Color(0xFFE8EEF9)
    val TextSecondary = Color(0xFF9FB0CE)
    val TextMuted = Color(0xFF7B8CAE)

    val Accent = Color(0xFF4FA3FF)
    val AccentDark = Color(0xFF1E4A85)
    val Gold = Color(0xFFFFC857)
    val Success = Color(0xFF7BE08A)
    val Danger = Color(0xFFFF5A6E)
    val DangerDark = Color(0xFF5A1E2A)
    val Warning = Color(0xFFF5A63B)
    val Purple = Color(0xFFB07CFF)
    val Cyan = Color(0xFF5CE1E6)
    val Acid = Color(0xFFB6F04A)
    val OnAccent = Color(0xFF04101F)

    /** Couleur de contour des unités du joueur (allié). */
    val PlayerRing = Color(0xFFE6F2FF)

    /** Couleur de contour des unités ennemies. */
    val EnemyRing = Color(0xFFFF4D6A)

    val HexBorder = Color(0xFF2E3E68)
    val HighlightMove = Color(0xFF4FA3FF)
    val HighlightAttack = Color(0xFFFF5A6E)
    val HighlightAbility = Color(0xFFD08BFF)
    val HighlightInteract = Color(0xFFB6F04A)
}

/** Couleur principale d'une faction. */
fun factionPrimary(faction: Faction): Color = when (faction) {
    Faction.CONCORDE -> Color(0xFF4FA3FF)
    Faction.XYLAR -> Color(0xFFF5A63B)
    Faction.REGISTRE -> Color(0xFFB07CFF)
}

/** Couleur secondaire (accent) d'une faction. */
fun factionSecondary(faction: Faction): Color = when (faction) {
    Faction.CONCORDE -> Color(0xFFFFC857)
    Faction.XYLAR -> Color(0xFFB6F04A)
    Faction.REGISTRE -> Color(0xFF5CE1E6)
}

/** Couleur d'un camp. */
fun sideColor(side: Side): Color = when (side) {
    Side.PLAYER -> Palette.Accent
    Side.ENEMY -> Palette.Danger
}

/** Couleur d'un statut. */
fun statusColor(status: StatusType): Color = when (status) {
    StatusType.MARKED -> Color(0xFFFF8A4C)
    StatusType.SUPPRESSED -> Color(0xFFFFD166)
    StatusType.SLOWED -> Color(0xFF5CE1E6)
    StatusType.STUNNED -> Color(0xFFC08BFF)
    StatusType.BURNING -> Color(0xFFFF5A4C)
}

/** Couleur de remplissage d'une case de terrain. */
fun terrainFill(type: TerrainType): Color = when (type) {
    TerrainType.PLAIN -> Color(0xFF1A2542)
    TerrainType.DEBRIS -> Color(0xFF3A3D4C)
    TerrainType.CRYSTAL -> Color(0xFF14405C)
    TerrainType.BLOCK -> Color(0xFF2D3349)
    TerrainType.SPORES -> Color(0xFF1E4034)
    TerrainType.PLASMA -> Color(0xFF4A1B52)
    TerrainType.VOID -> Color(0xFF03050C)
}

private val InitiativeDarkColors = darkColorScheme(
    primary = Palette.Accent,
    onPrimary = Palette.OnAccent,
    primaryContainer = Palette.AccentDark,
    onPrimaryContainer = Palette.TextPrimary,
    secondary = Palette.Gold,
    onSecondary = Palette.OnAccent,
    secondaryContainer = Color(0xFF4A3A12),
    onSecondaryContainer = Palette.TextPrimary,
    tertiary = Palette.Purple,
    onTertiary = Palette.OnAccent,
    background = Palette.SpaceBlack,
    onBackground = Palette.TextPrimary,
    surface = Palette.Surface,
    onSurface = Palette.TextPrimary,
    surfaceVariant = Palette.SurfaceElevated,
    onSurfaceVariant = Palette.TextSecondary,
    outline = Palette.Border,
    outlineVariant = Palette.Border,
    error = Palette.Danger,
    onError = Color.White,
    errorContainer = Palette.DangerDark,
    onErrorContainer = Palette.TextPrimary,
    scrim = Color(0xCC000000),
)

private val InitiativeTypography = Typography(
    displaySmall = TextStyle(fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold),
    headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium),
)

/** Thème Compose de l'application (sombre uniquement). */
@Composable
fun InitiativeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = InitiativeDarkColors,
        typography = InitiativeTypography,
        content = content,
    )
}
