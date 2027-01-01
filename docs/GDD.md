# INITIATIVE — Front Stellaire : document de conception (GDD)

> Jeu de stratégie tactique au tour par tour sur hexagones, pour Android.
> Trois espèces s'affrontent autour des Balises d'une civilisation disparue.
> Particularité : chaque camp dispose d'une **réserve de réactions** à dépenser pendant le tour adverse.

## 1. Piliers de conception

1. **Réserve de réactions par manche.** Le camp qui ne joue pas peut dépenser des points de réaction
   pendant l'activation adverse (tir de garde, esquive, riposte, brouillage, embuscade, bouclier d'urgence).
   La réserve est rechargée au début de chaque manche ; les points non dépensés sont perdus.
2. **Déterminisme tactique.** Aucun jet de dés : les dégâts, les lignes de vue et les réactions sont
   entièrement prévisibles. Le talent du joueur et la qualité de l'IA font la différence. Le hasard ne sert
   qu'à la génération des cartes d'escarmouche (graine reproductible).
3. **Lecture immédiate sur mobile.** Space-opera lisible : couleurs franches, factions contrastées,
   silhouettes distinctes, une seule main suffit. Portait par défaut, grille hexagonale à plat.
4. **Un moteur profond, un contenu compact.** Peu d'unités mais chacune lisible, avec des rôles marqués,
   des talents à choix et un équipement évolutif. La profondeur vient des interactions (couvert directionnel,
   terrain, éléments destructibles, consoles, poussées, statuts).
5. **Durée de vie.** Campagne scénarisée de 10 missions, escarmouche rejouable (factions, difficultés,
   graines), codex consultable, sauvegarde de campagne, moteur testé et documenté pour accueillir du contenu.

## 2. Univers

Les **Balises** sont des relais laissés par les Bâtisseurs, une civilisation éteinte. Trois puissances se
les disputent dans le secteur du **Front Stellaire** :

| Faction | Identité | Couleur | Traits de jeu |
|---|---|---|---|
| **Concorde Terrienne** (humains) | Ligue pragmatique, discipline orbitale, drones et exo-armures | bleu `#4FA3FF`, or `#FFC857` | polyvalence, tir, soutien, brouillage par drone |
| **Ruche Xylar** (insectoïdes) | Essaim adaptatif, chitine, phéromones | ambre `#F5A63B`, acide `#B6F04A` | mêlée, mobilité, embuscade, contournement du couvert, essaims |
| **Registre** (synthétiques) | Collectif machine, archives et champs d'énergie | violet `#B07CFF`, cyan | boucliers, guerre électronique, téléportation, barrières |

La campagne met en scène un **Détachement de la Concorde** face aux Xylar puis au Registre.
Les trois factions sont jouables en escarmouche.

## 3. Structure d'une bataille

- **Manche (round)** : chaque camp active chacune de ses unités une fois, en alternance.
  Le camp qui ouvre la manche est celui dont la somme d'**initiative** des unités vivantes est la plus
  élevée (égalité : celui qui n'a pas ouvert la manche précédente, puis le joueur).
- **Activation** : une unité non activée est choisie par le camp actif. Elle dispose de **2 PA**
  (points d'action) pour : se déplacer (1 PA), attaquer (1 PA), utiliser une aptitude (1 ou 2 PA),
  interagir avec un élément (1 PA). Le joueur peut terminer l'activation à tout moment.
  Une unité étourdie saute son activation ; une unité supprimée commence avec 1 PA en moins.
- **Fin de manche** : brûlures et plasma appliquent leurs dégâts, les tourelles tirent, les statuts
  décrémentent, les recharges d'aptitudes décrémentent, les boucliers se régénèrent, les réserves de
  réactions se rechargent. Puis la manche suivante commence.
- **Victoire / défaite** : évaluées après chaque action et en fin de manche, d'après les objectifs de la
  mission (élimination, survie, zone à atteindre, console à pirater, élément à détruire ou à protéger,
  boss à abattre). La perte de toute l'escouade est une défaite ; la perte de l'unité « chef » quand un
  objectif l'exige est une défaite.

### 3.1 Réserve de réactions (mécanique signature)

Chaque camp possède une réserve de **3 points** par manche (modifiable par la mission). Seul le camp
qui n'est **pas** en train d'agir peut l'utiliser. Une unité ne peut réagir que si elle est vivante, non
étourdie, et a utilisé moins de `reactionMax` réactions dans la manche. Les réactions ne déclenchent
jamais de nouvelles fenêtres de réaction.

| Réaction | Coût | Déclencheur | Effet | Disponibilité |
|---|---|---|---|---|
| **Tir de garde** (OVERWATCH) | 1 | Une unité ennemie termine son déplacement à portée de l'arme et en vue | Attaque l'unité déplacée : puissance = arme − 2 (min 1) | Arme avec portée ≥ 2 |
| **Embuscade** (AMBUSH) | 2 | Une unité ennemie termine son déplacement à 2 hexes ou moins | Frappe à distance 2, sans couvert : puissance = arme ÷ 2 (min 1) | Trait AMBUSHER (Xylar) |
| **Esquive** (DODGE) | 1 | L'unité ciblée est sur le point d'être attaquée | Dégâts de cette attaque réduits de 2 | Toute unité |
| **Brouillage** (JAMMING) | 1 | Une attaque cible un allié à 3 hexes ou moins | Dégâts de cette attaque réduits de 3 | Trait EWAR (trait « guerre élec ») |
| **Bouclier d'urgence** (EMERGENCY_SHIELD) | 1 | L'unité ciblée est sur le point d'être attaquée | +3 bouclier avant résolution | Unité avec bouclier max > 0 |
| **Riposte** (RIPOSTE) | 2 | L'unité ciblée survit à une attaque | Attaque l'attaquant : puissance = arme ÷ 2 (min 1), si l'attaquant est à portée | Toute unité |

Règles de fenêtre :
- **Fenêtre `AfterMove`** ouverte après chaque déplacement (action `Move`, aptitude `CHARGE`, poussée non concernée) :
  options de tir de garde (une par unité éligible) et d'embuscade.
- **Fenêtre `IncomingAttack`** ouverte avant la résolution d'une attaque ciblant une unité (action `Attack`,
  `PIERCING_SHOT`, `ACID_SPIT`, `CHARGE`) : options d'esquive, de brouillage, de bouclier d'urgence et de riposte.
  Une seule option peut être choisie par fenêtre ; refuser (`DeclineReaction`) laisse l'attaque se résoudre
  normalement. Les aptitudes de zone (salves, roquettes, onde de choc, impulsion) ne laissent aucune fenêtre.
- Les dégâts d'une réaction sont comptés dans les statistiques de l'unité qui réagit.

### 3.2 Combat et couvert

- Une attaque touche si la cible est dans `[minRange, maxRange]`, avec ligne de vue (sauf trait `ARC`).
- **Ligne de vue** : hexagones `CRYSTAL`, `BLOCK`, barrières et générateurs (et toute structure bloqueuse)
  bloquent la vue. Le terrain et les débris ne bloquent pas la vue.
- **Couvert directionnel** : pour chaque hexagone voisin du défenseur plus proche de l'attaquant que ne
  l'est le défenseur, on relève la valeur de couvert du terrain (`DEBRIS` 1, `SPORES` 1, `EXPLOSIVE` 1,
  `CONSOLE` 1, `BARRIER` 1) ; on prend le maximum, +1 si le défenseur est en hauteur (élévation supérieure
  à celle de l'attaquant), +1 si un générateur actif de son camp est à portée (rayon 2). Couvert max : 3.
  Un tir `ARC` ignore le couvert.
- **Dégâts** = puissance
  + 2 si la cible est `MARKED`
  − 1 si l'attaquant est `SUPPRESSED`
  + 1 si l'attaquant est en hauteur et pas la cible
  − 2 × couvert
  − réduction de réaction (esquive/brouillage)
  − armure (sauf arme `PIERCING`), minimum 0.
  La cible `MARKED` subit aussi +2 sur les dégâts de zone ; la cible surélevée ne bénéficie pas du bonus de hauteur adverse.
  Le bouclier absorbe avant les PV. Les dégâts sur les structures ignorent armure et couvert ; une arme
  `ANTI_STRUCTURE` ajoute +2.
- **Mort** : à 0 PV l'unité est retirée. Les statistiques de l'unité attaquante enregistrent les dégâts
  effectifs et une élimination.

### 3.3 Statuts

| Statut | Effet | Durée type |
|---|---|---|
| `MARKED` | +2 dégâts subis | 2 manches |
| `SUPPRESSED` | −1 PA à la prochaine activation, −1 puissance infligée | 1 manche |
| `SLOWED` | −1 mouvement | 1 manche |
| `STUNNED` | saute la prochaine activation, ne peut pas réagir | 1 activation |
| `BURNING` | 2 dégâts en fin de manche | 2 manches |

### 3.4 Terrain et environnement

| Terrain | Coût | Couvert | Vue | Effet |
|---|---|---|---|---|
| `PLAIN` | 1 | 0 | — | — |
| `DEBRIS` | 2 | 1 | — | — |
| `SPORES` | 1 | 1 | — | — |
| `PLASMA` | 1 | 0 | — | 2 dégâts en entrant (fin du déplacement dessus) et en fin de manche ; `CLIMBER` immunisé |
| `CRYSTAL` | ∞ | — | bloque | infranchissable |
| `BLOCK` | ∞ | — | bloque | infranchissable |
| `VOID` | ∞ | — | — | traversable seulement via un pont actif (`BRIDGE`) |

Élévation : 0 ou 1. Passer d'une élévation inférieure à supérieure coûte +1 mouvement ; +1 dégâts
en attaquant depuis la hauteur, +1 couvert pour un défenseur en hauteur.

Éléments interactifs :

| Élément | Effet |
|---|---|
| `EXPLOSIVE` | Infranchissable, couvert 1. 4 PV. Détruit → explosion rayon 1 : 4 dégâts à toutes les unités et structures (couvert applicable), en chaîne ; le terrain devient `DEBRIS`. |
| `CONSOLE` | Infranchissable, couvert 1. Interagir (1 PA, unité adjacente) déclenche `effect` : `TOGGLE_BRIDGE` (bascule les ponts du groupe), `CAPTURE_TURRET` / `DISABLE_GENERATOR` (ciblent `targetFeatureId`). `reusable=false` → inutilisable ensuite ; `used` reste vrai. |
| `TURRET` | Infranchissable. 5 PV. En fin de manche, tire sur l'unité ennemie la plus proche à portée 4 (puissance 3, ligne de vue requise). Interagir au contact (1 PA) la pirate : elle change de camp. |
| `GENERATOR` | Infranchissable, bloque la vue, 8 PV. Champ actif : +1 couvert aux unités de son camp dans un rayon de 2. Détruit ou désactivé → inactif. |
| `BRIDGE` | Posé sur du vide ; traversable seulement si actif (couvert 0). |
| `BARRIER` | Infranchissable, bloque la vue, couvert 1, 6 PV. Déployée par aptitude. |
| `BEACON` | Traversable, décor/objectif. |

## 4. Factions et archétypes

Trois archétypes jouables par faction, plus un boss par faction et une unité invoquée Xylar (13 archétypes).

### Concorde Terrienne
- **Légionnaire** — ligne polyvalent. Fusil à impulsion (4, 1–5). Aptitude : *Salve de suppression*.
- **Sapeur** — soutien. Carabine (3, 1–4), trait `EWAR`. Aptitudes : *Tourelle sentinelle*, *Nanites réparatrices*.
- **Éclaireur** — éclaireur. Fusil de précision (4, 2–6), mobilité 4, réactivité 2. Aptitude : *Tir perforant*.
- **Briseur** (recrutable plus tard) — poids lourd. Canon à plasma (5, 1–3), 16 PV, armure 2. Aptitude : *Salve de roquettes*.

### Ruche Xylar
- **Chitine** — essaim de mêlée. Serres (4, 1), trait `AMBUSHER`.
- **Traqueur** — éclaireur de mêlée. Lames (3, 1), mobilité 4, réactivité 2, traits `CLIMBER`, `AMBUSHER`. Aptitude : *Charge*.
- **Spondeur** — tir en cloche. Crachat (3, 2–4, `ARC`), trait `AMBUSHER`. Aptitude : *Crachat acide*.
- **Reine** (boss) — 22 PV, griffes (5, 1), réactivité 2. Aptitudes : *Essaim*, *Onde de choc*.

### Registre
- **Sentinelle** — ligne à bouclier. Rail léger (4, 1–5), bouclier 6 (régén. 2), réactivité 2. Aptitude : *Surcharge de bouclier*.
- **Archiveur** — guerre électronique. Faisceau (3, 1–4), bouclier 4 (régén. 2), trait `EWAR`. Aptitude : *Impulsion de brouillage*.
- **Lame** — assaut. Lame de phase (4, 1), mobilité 4. Aptitude : *Saut de phase*.
- **Monolithe** (boss) — 20 PV, armure 2, bouclier 8 (régén. 2), canon lourd (5, 1–4), trait `EWAR`. Aptitudes : *Barrière d'énergie*, *Impulsion de brouillage*.

Les valeurs exactes sont dans le catalogue (`catalog/`), source de vérité pour l'équilibrage.

### 4.1 Évolutions : talents et équipement

- **Talents** : chaque archétype (hors unité invoquée) propose 6 talents, 2 par palier. Les paliers sont
  débloqués aux niveaux 2, 4 et 6 (XP cumulée : 0, 100, 220, 380, 600, 900). Un talent octroie des
  statistiques, des dégâts/portée d'arme, une aptitude, un trait ou améliore une réaction.
- **Équipement** : trois emplacements (arme, armure, module) à 3 paliers. Paliers 2 et 3 payés en crédits,
  alliages et noyaux gagnés en mission. Chaque faction a ses noms d'équipement ; les effets sont standard :
  arme (+1 dégât ; puis +1 dégât et +1 portée), armure (+3 PV ; puis +3 PV et +1 armure),
  module (+1 réactivité ; puis +1 initiative).

## 5. Campagne « Front Stellaire »

Dix missions contre les Xylar puis le Registre, avec progression d'escouade (recrutement, talents,
équipement) et récompenses (crédits, alliages, noyaux, XP). Objectifs variés : élimination, survie,
capture de console, destruction de générateur, protection de relais, extraction du chef, boss.
Entre les missions : écran d'escouade (jusqu'à 5 unités déployées sur 8 au roster).

## 6. Escarmouche

Partie indépendante : faction jouée, faction adverse, difficulté de l'IA (Recrue, Vétéran, Élite), carte
générée par graine. Quatre unités standard par camp, équipement de base. Aucune progression.

## 7. IA

- **Recrue** : évaluation gloutonne bruitée, réactions simplifiées.
- **Vétéran** : évaluation 1 pli (dégâts, éliminations, sécurité, couvert, objectifs, poussée vers l'objectif,
  ressources de réaction), choix des réactions par valeur.
- **Élite** : 1 pli élargi + regard sur la meilleure réaction adverse probable et la synergie d'escouade.
Toutes les IA raisonnent sur des états simulés par `Rules.apply` : aucune heuristique ne peut produire
d'action illégale, l'appelant retombe sur une action sûre en cas de rejet.

## 8. Interface (Android, Jetpack Compose)

- Menu principal → Campagne (carte des missions, escouade, briefing) / Escarmouche (paramétrage) /
  Codex / Options.
- Écran de bataille : barre supérieure (manche, camp actif, réserves de réactions, objectifs repliables),
  carte hexagonale dessinée sur `Canvas` (terrain, éléments, unités, portées, chemins, couvert),
  panneau inférieur (fiche d'unité, PA, boutons d'action contextuels), bandeau de réaction hors tour
  (options avec coût et cible), journal des événements.
- Écran de résultat (victoire/défaite, récompenses, montées de niveau).
- Tutoriel interactif : la première mission (« Avant-poste silencieux ») rejouée avec le trio de départ
  et l'IA Recrue, guidée par un panneau coach en 8 étapes — présentation, activation d'une unité,
  déplacement, attaque, fin d'activation, tour adverse et réactions, terrain et éléments, puis jeu
  libre. Le coach observe l'état moteur et les événements pour valider les étapes guidées ; il retient
  le démarrage de l'IA tant que l'étape « tour adverse » n'est pas acquittée, filtre les cases bleues
  à l'étape « déplacement » pour ne garder que celles qui laissent une attaque possible, et masque les
  déplacements à l'étape « attaque ». « Passer le tutoriel » referme le coach sans toucher à la
  partie. Le tutoriel n'écrit ni récompense ni progression de campagne ; sa réalisation est mémorisée
  dans les préférences de l'application (`tutorial_done`).
- Langues : français (défaut) et anglais ; bascule dans les options.

## 9. Risques techniques

État des risques à la version 0.2.0, classés par domaine. Chaque point indique la parade déjà en place
ou le plan à prévoir ; ils servent de liste de vigilance pour les évolutions du moteur et de l'application.

### 9.1 Chaîne d'outils, CI et publication

- **Décalage CodeQL / Kotlin** — le projet suit des versions très récentes (Kotlin 2.4.21, Gradle 9.9.4,
  AGP 9.5.3, JDK 25, compileSdk 37.1, build-tools 37.0.0). CodeQL 2.27.7 (dernière version publiée de
  `codeql-action`) refuse les compilateurs Kotlin supérieurs ou égaux à 2.4.30 : la montée vers Kotlin 2.5.0
  fait échouer l'analyse `java-kotlin` (« Kotlin version 2.5.0 is too recent »). Le support est en cours en
  amont (github/codeql#23167, github/codeql#23511) et attendu avec CodeQL 2.27.8. *Parade* : Kotlin est
  plafonné à 2.4.21, les autres montées (AGP, Gradle) sont intégrées séparément, et `.github/dependabot.yml`
  ignore `org.jetbrains.kotlin.*` à partir de 2.4.30 pour ne pas recréer de PR vouée à l'échec. À faire
  quand `codeql-action` embarque CodeQL 2.27.8 ou plus : retirer ce bloc `ignore`, mettre Kotlin à jour, et
  supprimer la note de plafond dans `gradle/libs.versions.toml`. Aucun contournement ne désactive l'analyse.
- **Ruptures d'écosystème** — Gradle 9 / AGP 9 / Compose BOM récentes imposent de suivre les notes de
  version à chaque montée. *Parade* : le build CI (ubuntu-latest, JDK 25 Temurin, SDK Android 37) est la
  référence et doit rester vert avant tout tag ; le workflow de release vérifie que le tag correspond
  exactement à `versionName`.
- **Incrément de version manuel** — `versionName` et `versionCode` sont édités à la main dans
  `app/build.gradle.kts` ; un oubli fait échouer le workflow de release (garde-fou) ou publie une
  préversion mal numérotée. *Parade* : garde-fou du tag, puis contrôle de la préversion publiée (nom,
  APK, empreinte SHA-256, installation de l'APK).
- **APK signé avec la clé de debug** — adapté aux tests fermés et aux préversions GitHub, mais pas
  publiable sur le Play Store ; l'empreinte de signature de la CI diffère de celle d'un poste de
  développement (désinstallation nécessaire pour installer un APK local par-dessus celui de la CI).
  *Parade* : prévoir une clé de release dédiée, un App Bundle et la signature Play avant toute
  diffusion publique.
- **R8 et réduction de ressources désactivés** (`isMinifyEnabled = false`) — APK d'environ 14 Mo, sans
  obfuscation. Acceptable pour une préversion ; *parade* : activer R8 avec les règles de conservation
  `kotlinx.serialization` avant une vraie release.
- **Graphe de dépendances Gradle invisible pour GitHub sans soumission** — GitHub ne détecte pas
  nativement les dépendances Gradle : sans soumission, le SBOM, les alertes Dependabot et la revue des
  dépendances ignorent `:app` et `:engine`. *Parade* : le workflow `dependency-submission` soumet le
  graphe résolu à chaque poussée sur `main` (jeton limité à `contents: write` dans ce seul job, jamais
  de code de PR ou de fork). L'évaluation du verrouillage des versions et de la vérification des
  artefacts Gradle, différés pour préserver le flux Dependabot, est détaillée dans `SECURITY.md`.

### 9.2 Persistance et compatibilité des sauvegardes

- **Format de sauvegarde non migré** — la campagne est stockée dans les SharedPreferences
  (`initiative_campaign.xml`, clé `campaign_json_v1`, JSON `kotlinx.serialization` avec un champ
  `version: 1`). `ignoreUnknownKeys` tolère des ajouts de champs, mais aucune migration n'existe en cas
  de changement incompatible (renommage ou suppression de champs, changement d'identifiants
  d'archétypes ou d'équipement). *Parade* : toute évolution du schéma `CampaignState` passe par une
  migration versionnée et des tests de `CampaignIo`.
- **Sauvegarde illisible ou invalide** — `CampaignIo.isValid` vérifie désormais aussi la taille du
  roster (`CampaignRules.MAX_ROSTER`) et l'appartenance des identifiants d'archétype au catalogue.
  En cas de lecture impossible ou de sauvegarde rejetée, le ViewModel retombe sur une campagne neuve
  et affiche un message (`storageError`) sur l'accueil et la campagne ; la sauvegarde en échec reste
  intacte jusqu'à la prochaine écriture. Limite : pas encore d'export/import de la sauvegarde.
- **`allowBackup="false"`** — choix délibéré pour éviter la restauration d'une sauvegarde incohérente
  avec la version installée ; conséquence : ni sauvegarde cloud, ni transfert d'appareil, progression
  perdue à la désinstallation. *Parade* : prévoir un export/import local de la campagne.
- **Écriture synchronisée** — les sauvegardes passent par `LocalStore.write` (`SharedPreferences`
  `commit()` transactionnel) : un échec d'écriture (stockage saturé) est détecté, signalé par
  `storageError`, et `hasSave` n'est pas modifié ; l'état en mémoire reste jouable.
- **Reprise d'une bataille de campagne (#13)** — une mission en cours est enregistrée dans un
  checkpoint versionné distinct de la campagne (clé `battle_checkpoint_v1`, JSON `BattleCheckpoint`
  avec `version: 1`, `attemptId`, `missionId`, difficulté, escouade déployée et journal ordonné des
  actions). Le moteur étant déterministe, la bataille est reconstruite en rejouant ces actions
  (`BattleCheckpointIo.resume`) jusqu'au tour exact, fenêtre de réaction du joueur comprise ; aucune
  sérialisation de l'état interne `BattleState` n'est nécessaire. Le checkpoint est réécrit après
  chaque action du joueur et chaque salve d'actions de l'IA. La sauvegarde de campagne
  `campaign_json_v1` reste au format v1 inchangé : une installation existante sans checkpoint reste
  pleinement compatible et ne se voit proposer aucune reprise. *Limites explicites* : la reprise est
  indisponible (message `resumeNotice` sur l'accueil) si le checkpoint est illisible, d'une version
  inconnue, si une action est refusée au rejeu, ou si son écriture échoue (`storageError` +
  `battleNotice`, bataille jouable sans reprise) ; un abandon de mission supprime le checkpoint sans
  toucher à la campagne.
- **Idempotence de la récompense de mission (#13)** — la validation d'une mission écrit dans un même
  `commit` la campagne mise à jour, la suppression du checkpoint et l'identifiant de tentative
  récompensée (`last_rewarded_attempt`). Au démarrage, un checkpoint dont la tentative figure déjà
  dans `last_rewarded_attempt` est écarté avec un message (« récompense déjà appliquée ») sans
  toucher à la campagne : une récompense n'est jamais appliquée deux fois, même si le processus meurt
  juste après la validation ou si un ancien checkpoint est rejoué.
- **Continuité de version (politique de mise à jour)** — les checkpoints portent leur propre numéro
  de version (`BattleCheckpointIo.VERSION`). Une version inconnue est refusée explicitement, jamais
  relue approximativement ; une future évolution incompatible devra soit incrémenter cette version
  avec une migration douce, soit déclarer la reprise indisponible. Comme pour `campaign_json_v1`, la
  règle est : pas de rétrocompatibilité en dessous d'une version déjà migrée, mais préservation des
  sauvegardes v1 existantes et message clair à chaque fois qu'une reprise ne peut pas être assurée.

### 9.3 Moteur, règles et performance

- **Pureté du moteur** — `Rules.apply` est pur et déterministe, le module `:engine` est du Kotlin/JVM
  sans Android et couvert par un seuil JaCoCo (80 % de lignes sur `rules/`, `battle/`, `campaign/`,
  `session/`) et environ 200 tests. Le risque résiduel se déplace vers l'application (ViewModel,
  écrans), couverte surtout par des tests unitaires de logique.
- **Synchronisation interface / moteur** — le ViewModel détient une session de bataille mutable ; les
  actions du joueur passent par `Rules.apply`, l'IA s'exécute sur `Dispatchers.Default` avec une garde
  de 2000 étapes et l'interface lit des instantanés d'état. *Parade* : le moteur reste la seule source
  de vérité, aucune mutation d'état depuis un composable.
- **Coût des aperçus et filtres** — `movesWithAttackFollowUp` simule `Rules.apply` pour chaque case
  atteignable afin de ne garder que celles qui laissent une attaque après un déplacement ;
  `computeHighlights` évalue portées et chemins à chaque changement d'état. Risque de latence sur un
  appareil d'entrée de gamme (minSdk 26). *Parade* : mesure sur appareil réel bas de gamme, mise en
  cache par état si nécessaire.
- **IA** — trois niveaux fondés sur l'évaluation d'états simulés par `Rules.apply` : aucune heuristique
  ne peut produire d'action illégale, l'appelant retombe sur une action sûre en cas de rejet. Risque
  résiduel de tours longs sur cartes chargées ou de choix sous-optimaux ; garde-fou `MAX_AI_STEPS`.
- **Déterminisme des cartes** — escarmouches et campagne reposent sur des graines ; toute modification
  de la génération change les cartes existantes. *Parade* : ne changer la génération qu'en
  incrémentant la version de format/graine et documenter l'impact.

### 9.4 Contenu, équilibrage et tutoriel

- **Équilibrage** — le catalogue (`catalog/`) est la source de vérité (13 archétypes, 15 aptitudes,
  6 talents par archétype hors unité invoquée, 3 paliers d'équipement par emplacement). Les
  combinaisons talents + équipement + réactions peuvent produire des pics de puissance. *Parade* :
  ajuster uniquement par le catalogue, couvrir les interactions par les tests du moteur, faire jouer
  les trois niveaux d'IA.
- **Tutoriel couplé à la première mission** — les repères du coach (cases de déplacement utiles,
  cibles à portée) dépendent de « Avant-poste silencieux », du trio Légionnaire / Sapeur / Éclaireur et
  de l'IA Recrue ; `TutorialHighlightsTest` fige les ensembles exacts. Toute retouche du catalogue, de
  la mission ou des règles casse volontairement ces tests et impose de rejouer le parcours guidé sur
  émulateur, qui reste la validation de référence.
- **Étape 5/8 sautée si l'attaque consomme le dernier PA** — constaté en QA : le coach passe de
  l'étape 4/8 à 6/8 car l'activation se termine d'elle-même. Sans impasse, mais l'étape « Terminer
  l'activation » n'est alors jamais montrée. *Parade* : fusionner ou conditionner cette étape lors
  d'une prochaine évolution du tutoriel.

### 9.5 Interface, accessibilité et langues

- **Interface non testée automatiquement** — pas de tests instrumentés dans la CI (pas de dossier
  `androidTest`) : les écrans Compose (carte `Canvas`, coach, bandeaux de réaction) sont validés par QA
  manuelle sur émulateur API 36 et par tests unitaires de la logique. *Parade* : captures de référence
  dans `docs/captures/`, à étendre ; envisager des tests Compose si la surface d'écrans grandit.
- **Pas de moteur graphique dédié** — la carte hexagonale est dessinée sur `Canvas` (choix d'un moteur
  Kotlin pur plutôt que Godot) : ergonomie du tap sur hexagone, zoom et glissement à surveiller sur
  petits écrans et en portrait. *Parade* : QA sur plusieurs tailles d'écran, `contentDescription` déjà
  présents sur la carte et les boutons de zoom.
- **Langue unique** — l'interface est en français uniquement (textes dans le code Compose et `Labels`),
  sans écran Options ni ressources localisées, alors que le §8 décrit un basculement français/anglais
  comme cible. *Parade* : extraire les textes en ressources `strings.xml` avant toute diffusion
  internationale, puis couvrir l'anglais.
- **Accessibilité** — contrastes de la palette sombre et tailles de texte non audités avec TalkBack et
  la mise à l'échelle système. *Parade* : audit d'accessibilité avant publication élargie.
