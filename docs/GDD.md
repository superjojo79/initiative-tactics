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
