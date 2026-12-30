# Architecture et contrat du moteur

## Modules Gradle

| Module | Rôle | Dépendances |
|---|---|---|
| `:engine` | Moteur de jeu en Kotlin/JVM pur (aucune dépendance Android) : modèle, règles, catalogue, IA, campagne, session. | kotlinx-serialization-json |
| `:app` | Application Android (Jetpack Compose, Material 3) : écrans, rendu de la carte, persistance, ViewModel. | `:engine`, AndroidX, Compose |

Le moteur est la source de vérité : l'interface n'applique jamais de règle elle-même. Toute mutation de
`BattleState` passe par `Rules.apply` (ou par la fabrique de bataille).

## Conventions de code

- Identifiants (classes, fonctions, propriétés) en **anglais** ; KDoc et commentaires en **français**.
- Les textes destinés au joueur passent par `Loc(fr, en)` (contenu) ou par la table de chaînes de l'app.
- Code immuable : `data class` + `copy`, aucune mutation de collection exposée.
- Le moteur compile avec `allWarningsAsErrors = true` et `jvmTarget = 17`.
- Tests : JUnit 6 (Jupiter), AssertJ. Les tests du moteur vivent dans `engine/src/test/kotlin/...`.
- Formatage : 4 espaces, pas de tabulation, lignes ≤ 120 caractères si possible.

## Paquets du moteur (`io.github.superjojo79.initiative.engine`)

| Paquet | Contenu | Propriétaire |
|---|---|---|
| `text` | `Lang`, `Loc` | contrat |
| `model` | `Hex`, `Battlefield`/`Feature`/`Tile`, `UnitState`, `BattleState`, `Action`, `PendingDecision`, `GameEvent`, `ObjectiveDef`, `AttackPreview`, `RuleError`, `RuleConstants` | contrat (§ ci-dessous, à ne pas modifier sans coordination) |
| `catalog` | définitions (`Defs.kt`, contrat) + **contenu** (`Catalogue`, archétypes, aptitudes, talents, équipement, missions), `MapGenerator` | contenu |
| `rules` | `Rules` et sous-objets (`Combat`, `Movement`, `Visibility`, `Reactions`, `Objectives`, `Effects`) | règles |
| `battle` | `BattleFactory` (création d'une `BattleState` de mission ou d'escarmouche, résolution d'unité) | contenu |
| `campaign` | `CampaignState`, `RosterUnit`, `CampaignRules`, `CampaignIo` | contenu |
| `ai` | `Ai`, `AiDifficulty`, `AiFactory` + implémentations | IA |
| `session` | `BattleSession` (orchestration joueur/IA, application des actions, boucle IA) | intégration |
| `demo` | (facultatif) utilitaires de démonstration | intégration |

## API publiques attendues (contrats)

### `rules.Rules` (paquet `rules`)

```kotlin
object Rules {
    fun apply(state: BattleState, action: Action, catalog: Catalog): ApplyResult

    /** Hexagones atteignables en 1 PA de déplacement (coût de chemin le moins coûteux). */
    fun movementRange(state: BattleState, unitId: Int): Map<Hex, Int>

    /** Chemin le moins coûteux vers [destination] (bornes incluses), ou null si inaccessible. */
    fun pathTo(state: BattleState, unitId: Int, destination: Hex): List<Hex>?

    /** Cibles valides de l'action Attack (unités ennemies à portée/vue, structures destructibles). */
    fun attackTargets(state: BattleState, unitId: Int): List<Hex>

    /** Cibles valides de l'aptitude [abilityId] pour cette unité. */
    fun abilityTargets(state: BattleState, unitId: Int, abilityId: String): List<Hex>

    /** Éléments interactifs adjacents utilisables par l'unité (consoles, tourelles à pirater). */
    fun interactTargets(state: BattleState, unitId: Int): List<Hex>

    /** Unités du camp [side] qui peuvent encore être activées dans la manche (hors unité active). */
    fun activatableUnits(state: BattleState, side: Side): List<Int>

    /** PA dont disposerait l'unité si elle commençait son activation maintenant (ou PA restants si active). */
    fun paAvailable(state: BattleState, unitId: Int): Int

    /** Vrai si l'unité peut encore réagir (vivante, non étourdie, quota de réactions non épuisé). */
    fun canReact(state: BattleState, unitId: Int): Boolean

    /** Aperçu des dégâts de l'action Attack sur [targetHex] (null si cible invalide). */
    fun previewAttack(state: BattleState, attackerId: Int, targetHex: Hex, catalog: Catalog): AttackPreview?

    /** Avancement des objectifs de la mission. */
    fun objectives(state: BattleState): List<ObjectiveProgress>
}
```

Toutes les fonctions sont pures : elles ne modifient jamais `state` et ne lèvent pas d'exception pour une
action invalide (elles renvoient `ApplyResult.rejected(...)` ou `null`).

### `ai.Ai` / `ai.AiFactory` (paquet `ai`)

Déjà déclarés dans `ai/Ai.kt` : `Ai.chooseAction`, `Ai.chooseReaction`, `AiDifficulty { RECRUIT, VETERAN, ELITE }`,
`AiFactory.create(difficulty)`. Implémentations attendues : `RecruitAi`, `VeteranAi`, `EliteAi`.

### `battle.BattleFactory` (paquet `battle`)

```kotlin
data class SkirmishConfig(
    val playerFaction: Faction,
    val enemyFaction: Faction,
    val difficulty: AiDifficulty,
    val seed: Long,
)

object BattleFactory {
    /** État initial d'une mission : terrain généré (MapGenerator) + retouches + éléments, unités placées. */
    fun mission(catalog: Catalog, roster: List<RosterUnit>, mission: MissionDef): BattleState

    /** État initial d'une escarmouche : carte générée par [SkirmishConfig.seed], 4 unités standard par camp. */
    fun skirmish(catalog: Catalog, config: SkirmishConfig): BattleState

    /** Résout un vétéran de campagne (talents + paliers d'équipement) en unité de bataille. */
    fun resolveRosterUnit(catalog: Catalog, unit: RosterUnit, id: Int, side: Side, pos: Hex, tags: Set<String> = emptySet()): UnitState

    /** Résout un archétype nu (ennemis, escarmouche). */
    fun resolveArchetype(catalog: Catalog, archetypeId: String, id: Int, side: Side, pos: Hex, tags: Set<String> = emptySet(), customName: String? = null): UnitState
}
```

Conventions de `BattleFactory` :
- unité du joueur : `side = PLAYER`, tag `"roster:<RosterUnit.id>"` ; la première unité déployée reçoit aussi `"chef"` ;
- escouade : `roster` est déjà filtré/ordonné par `CampaignRules.squadUnits(state)` ; la i-ème unité va sur
  `mission.playerDeployment[i]` ; les ennemis viennent de `mission.enemies` (`side = ENEMY`) ;
- `round = 1`, `firstSide` = camp avec la plus grande somme d'initiative (égalité → `PLAYER`),
  `activeSide = firstSide`, `activeUnitId = null`, `reactionMax = RuleConstants.REACTION_POOL_BASE + bonus`,
  `reactionPoints = reactionMax`, `outcome = null`, `pending = null`, `stats` vide, `objectives = mission.objectives`,
  `nextUnitId` > max id d'unité, `nextFeatureId` > max id d'élément ;
- les unités ennemies reçoivent les tags de `UnitPlacement.tags`.

### `catalog.Catalogue` et `catalog.MapGenerator`

```kotlin
object Catalogue { val jeu: Catalog }   // catalogue complet construit une seule fois

object MapGenerator {
    /** Génère un champ de bataille reproductible (mêmes entrées → même carte), sans éléments. */
    fun generate(seed: Long, width: Int, height: Int, theme: MapTheme): Battlefield
}
```

### `campaign` (paquet `campaign`)

```kotlin
@Serializable data class RosterUnit(
    val id: Int, val archetypeId: String, val name: String? = null,
    val xp: Int = 0, val talents: List<String> = emptyList(),
    /** palier par emplacement : clés "WEAPON", "ARMOR", "MODULE" (valeurs 1..3, défaut 1). */
    val equip: Map<String, Int> = emptyMap(),
)

@Serializable data class CampaignState(
    val version: Int = 1,
    val missionIndex: Int = 0,              // index de la prochaine mission à jouer
    val roster: List<RosterUnit>,
    val squad: List<Int>,                   // ids d'unités déployées (≤ MAX_SQUAD)
    val credits: Int, val alloys: Int, val cores: Int,
    val completedMissions: List<String> = emptyList(),
    val nextUnitId: Int,
)

data class XpGain(val unitId: Int, val xp: Int, val newLevel: Int, val leveledUp: Boolean)
data class MissionResult(
    val state: CampaignState, val victory: Boolean,
    val creditsGained: Int, val alloysGained: Int, val coresGained: Int,
    val xpGains: List<XpGain>, val leveledUpUnitIds: List<Int>,
)

object CampaignRules {
    const val MAX_SQUAD: Int = 5
    fun newCampaign(): CampaignState
    fun levelOf(xp: Int): Int                  // 1..6
    fun xpForLevel(level: Int): Int            // seuil cumulé (niveau 1 → 0)
    fun availableTalentTiers(unit: RosterUnit, catalog: Catalog): List<Int>  // paliers débloqués non choisis (1..3)
    fun chooseTalent(state: CampaignState, unitId: Int, talentId: String, catalog: Catalog): CampaignState?
    fun upgradeEquipment(state: CampaignState, unitId: Int, slot: EquipSlot, catalog: Catalog): CampaignState?
    fun equipTier(unit: RosterUnit, slot: EquipSlot): Int
    fun recruit(state: CampaignState, archetypeId: String, catalog: Catalog): CampaignState?
    fun setSquad(state: CampaignState, unitIds: List<Int>): CampaignState?
    fun squadUnits(state: CampaignState): List<RosterUnit>   // unités de state.squad, dans l'ordre
    fun nextMission(state: CampaignState, catalog: Catalog): MissionDef?
    fun applyMissionResult(catalog: Catalog, state: CampaignState, mission: MissionDef, battle: BattleState): MissionResult
}

object CampaignIo {
    fun encode(state: CampaignState): String
    fun decode(json: String): CampaignState?   // null si illisible ou invalide
}
```

`applyMissionResult` : mappe les unités de `battle` vers le roster via le tag `"roster:<id>"`. En victoire :
récompenses de `mission.rewards` (crédits, alliages, noyaux), `missionIndex = max(missionIndex, mission.index + 1)`,
`completedMissions += mission.id`, XP par unité déployée = `xpBase + xpKill × éliminations + xpObjective`
(les unités détruites ne reçoivent que 60 % de l'XP, arrondi bas). En défaite : aucun butin, pas d'XP
(hormis 25 % de `xpBase` par unité survivante). Les niveaux sont recalculés (`leveledUpUnitIds`).

## Boucle de jeu et ordre de résolution (`Rules.apply`)

1. **Garde** : `state.outcome != null` → `GAME_OVER`. `state.pending != null` → seule `React`/`DeclineReaction`
   est acceptée (`REACTION_NOT_AVAILABLE` sinon).
2. **Réactions** : `React` valide l'option dans `pending.options`, débite `reactionPoints[pending.side]`,
   incrémente `reactionsUsed` et `stats[unitId].reactionsUsed`, puis résout la fenêtre (attaque de garde,
   d'embuscade, ou attaque entrante modifiée + riposte éventuelle). `DeclineReaction` : pour `AfterMove`,
   néant ; pour `IncomingAttack`, l'attaque se résout sans modificateur. Ensuite `pending = null`,
   évaluation des objectifs.
3. **Activation** : pour `Move`/`Attack`/`UseAbility`/`Interact`, l'unité doit appartenir à `state.activeSide`,
   être vivante. Si `activeUnitId == null`, l'activation démarre automatiquement : `activated = true`,
   `pa = maxPa` (moins 1 si `SUPPRESSED`, minimum 0), `activeUnitId = unitId`. Si l'unité est `STUNNED` :
   consommer le statut, émettre les événements, terminer l'activation sans autre effet (l'action demandée
   est rejetée avec `NOT_ENOUGH_PA`, l'état renvoyé reste celui après le saut — utiliser `ApplyResult.success`).
   Si `activeUnitId != null` et ≠ `unitId` → `NOT_YOUR_ACTIVATION`. Si l'unité est déjà activée et inactif → `ALREADY_ACTIVATED`.
4. **Move** : destination dans `movementRange` (coût ≤ mouvement ; `movementRange` renvoie les hex atteignables pour 1 PA).
   Déduire 1 PA. Déplacer via `pathTo`. Appliquer les dégâts de `PLASMA` si l'unité termine sur du plasma (sauf `CLIMBER`).
   Si l'unité survit : ouvrir la fenêtre `AfterMove` si le camp adverse a des options (`Reactions.afterMove`).
   Si plus de PA : fin d'activation automatique (voir 8).
5. **Attack** : cible dans `attackTargets`. Déduire 1 PA, construire `PendingAttack` (voir `Combat`), appeler
   `Reactions.incomingAttack` ; si options non vides → `pending = IncomingAttack(...)` SANS résoudre l'attaque
   (le PA est déjà débité). Sinon résoudre immédiatement l'attaque. Après résolution : fin d'activation
   automatique si PA = 0, puis évaluation des objectifs.
6. **UseAbility** : aptitude connue, PA suffisants, pas en recharge, cible dans `abilityTargets`.
   Déduire les PA, poser la recharge (`cooldowns[abilityId] = cooldown + 1` ; décrémenté en fin de manche → la
   valeur `cooldown` signifie « indisponible pendant N manches suivantes », donc stocker `cooldown + 1`).
   Résoudre selon `AbilityKind`. Pour `PIERCING_SHOT`, `ACID_SPIT`, `CHARGE` : construire `PendingAttack` et
   ouvrir la fenêtre `IncomingAttack` comme pour `Attack`. Pour `CHARGE`, le déplacement du lanceur a lieu
   immédiatement (avec dégâts de plasma éventuels) avant la fenêtre ; aucune fenêtre `AfterMove` n'est ouverte
   pour le lanceur (c'est son propre tour).
7. **Interact** : cible dans `interactTargets` (hex adjacent) ; 1 PA ; console → effet ; tourelle → piratage.
8. **Fin d'activation** (explicite `EndActivation`, ou automatique quand `pa == 0`) : `activeUnitId = null`,
   `pa = 0` pour l'unité. Le camp actif passe à l'adversaire s'il a des unités activables ; sinon, s'il en reste
   au camp courant, il les joue ; sinon **fin de manche** :
   - `RoundEnded(round)` ;
   - dégâts `BURNING` (2) puis `PLASMA` (2) aux unités concernées (sauf `CLIMBER` pour le plasma) ;
   - tourelles actives : tir automatique sur l'unité ennemie la plus proche à portée (puissance de la tourelle,
     vue requise ; égalité → la plus proche du centre ou id le plus petit) ; les dégâts comptent dans `stats` ? Non
     (pas d'unité attribuée) ;
   - décrément des statuts (`duration - 1`, suppression à 0), des recharges ; régénération du bouclier
     (`shield = min(maxShield, shield + shieldRegen)`) ;
   - `round + 1`, `activated = false`, `reactionsUsed = 0`, `pa = 0`, `activeUnitId = null` ;
   - `firstSide` = camp à la plus grande initiative cumulée (égalité → `firstSide.opponent()`), `activeSide = firstSide` ;
   - `reactionPoints = reactionMax`, `RoundStarted(round, firstSide)`, `ReactionPoolRefilled` pour chaque camp ;
   - évaluation des objectifs. Si la partie continue, vérifier que le camp actif a des unités activables
     (sinon basculer — cas pathologique).
9. **Objectifs** (`Objectives.evaluate`) : `EliminateAll` (aucune unité ennemie vivante), `Survive(n)`
   (vrai en fin de manche quand `round >= n`), `ReachZone` (une unité PLAYER vivante — avec le tag `unitTag`
   si fourni — sur une des cases), `DestroyFeature` (plus d'élément avec ce tag), `HackConsole` (console de ce
   tag avec `used == true`), `ProtectFeature` (élément encore présent en fin de manche quand `round >= rounds`),
   `KillArchetype` (compteur de destructions : `stats` ne suffit pas → compter les unités de cet archétype
   absentes de `units` n'est pas fiable ; utiliser `completedObjectives` ? Non : dériver de
   `unit.tags` ? Le plus simple : les unités ennemies détruites sont retirées de `units` ; la fabrique pose
   sur chaque unité ennemie le tag `"arch:<archetypeId>"` et les règles tiennent le compte via
   `state.stats`… **Implémentation retenue** : lors d'une destruction, incrémenter un compteur stocké dans
   les stats de l'attaquant n'est pas par unité ; à la place, `Objectives` considère `KillArchetype` comme
   accompli quand `battle.units` ne contient plus d'unité vivante de cet archétype ET qu'au moins `count`
   unités de cet archétype ont existé — la fabrique ajoute le tag `"arch:<id>"` à chaque unité et
   `KillArchetype.count` vaut par défaut le nombre d'unités de cet archétype présentes au départ ; les règles
   mémorisent les identifiants d'unités détruites dans `completedObjectives` sous la forme `"killed:<unitId>"`).
   - Victoire quand tous les objectifs sont accomplis. Défaite si aucune unité PLAYER vivante, ou si un
     objectif `ReachZone` (ou tout objectif) référence `unitTag` et qu'aucune unité PLAYER vivante ne porte ce tag.
   - Émettre `ObjectiveCompleted` à la première complétion, puis `GameEnded(outcome)` : `pending = null`,
     `outcome = outcome`, `activeUnitId = null`.
10. **Statistiques** : chaque dégât infligé par une unité incrémente `stats[attaquant].damageDealt` du total
    (bouclier + PV) ; chaque unité ennemie détruite incrémente `stats[attaquant].kills`.

### `session.BattleSession` (paquet `session`, fourni par l'intégration)

```kotlin
class BattleSession(
    val catalog: Catalog,
    initialState: BattleState,
    val aiSide: Side = Side.ENEMY,
    val difficulty: AiDifficulty = AiDifficulty.VETERAN,
) {
    val state: BattleState
    /** Applique une action du joueur (ou n'importe quelle action autorisée par l'état). */
    fun apply(action: Action): ApplyResult
    /** Vrai si l'IA doit agir (camp actif = IA sans décision en attente, ou réaction en attente côté IA). */
    fun isAiTurn(): Boolean
    /** Joue une décision de l'IA. Renvoie null si ce n'est pas au tour de l'IA. */
    fun stepAi(): ApplyResult?
    /** Enchaîne les décisions de l'IA jusqu'à ce que le joueur doive agir ou que la partie soit finie. */
    fun runAi(): List<ApplyResult>
    /** Options de réaction à présenter au joueur (vide sinon). */
    fun playerReactionOptions(): List<ReactionOption>
    fun aiDifficulty(): AiDifficulty
}
```

## Tests

- Chaque paquet livré arrive avec ses tests JUnit 6 : `rules` (couvert, ligne de vue, dégâts, réactions,
  statuts, terrain, éléments, objectifs, fins de manche), `catalog`/`battle`/`campaign` (intégrité du
  catalogue, reproductibilité des cartes, fabrique, progression), `ai` (légalité, non-régression tactique).
- Les tests doivent être déterministes et rapides (< 30 s pour `:engine:test`).
