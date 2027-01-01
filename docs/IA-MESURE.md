# Mesure des IA et des réactions

Ce document présente le harnais reproductible qui compare les trois niveaux d'IA (`RECRUIT`, `VETERAN`,
`ELITE`) sur des scénarios à graines fixes, ainsi que les résultats d'une exécution locale. Il répond à
l'issue #14 : documenter les différences entre niveaux, mesurer victoires, parties non terminées et temps
de décision, vérifier que les objectifs de mission et les réactions adverses sont exercés, et **ne rien
rééquilibrer sans données humaines**.

Aucune règle, aucun catalogue, aucune heuristique d'IA et aucun écran de l'application n'a été modifié.
Seuls le harnais de test, la tâche Gradle dédiée, le workflow manuel et la documentation ont été ajoutés
ou mis à jour.

## Méthodologie

### Commande et isolation de la CI

```text
cmd /c "gradlew.bat :engine:aiBenchmark --console=plain --max-workers=2 2>&1"
```

- Tâche Gradle dédiée `:engine:aiBenchmark` (type `JavaExec`), séparée de `:engine:test` et de `check`.
  Le harnais est un `main` Kotlin dans `engine/src/test/kotlin/.../ai/AiBenchmark.kt` : il n'est pas
  découvert par JUnit et n'allonge donc pas la CI de PR. `:engine:test` compile la classe sans
  l'exécuter.
- Le rapport complet est écrit dans `engine/build/reports/ai-benchmark.md` et affiché sur la sortie
  standard.
- Un workflow GitHub Actions manuel `.github/workflows/ai-benchmark.yml` (`workflow_dispatch`
  uniquement, permissions `contents: read`, actions officielles épinglées par SHA, aucune action hors
  `github-owned` et `gradle/actions/*`) permet de relancer la même commande et de récupérer le rapport
  en artefact. Il ne se déclenche ni sur `push` ni sur `pull_request`.

### Partie IA contre IA et permutations

Le harnais joue directement les décisions via `Rules.apply` (comme le fait `BattleSession` pour l'IA),
avec une IA distincte par camp et sans intervention humaine. Toute action rejetée ou toute réaction
hors des options proposées interrompt le benchmark par une erreur : aucune n'a été rencontrée.

Pour chaque scénario et chaque graine, les trois paires non ordonnées de niveaux (Recrue–Vétéran,
Recrue–Élite, Vétéran–Élite) sont jouées avec les **deux affectations de camps** : chaque paire joue
une partie avec le premier niveau en `PLAYER` et l'autre en `ENEMY`, puis la partie inverse. Cela donne
6 parties par graine et par scénario ; chaque niveau dispute donc 4 parties par graine (2 comme
`PLAYER`, 2 comme `ENEMY`). Les égalités et l'ordre de jeu restent entièrement déterministes.

Les factions de l'escarmouche sont permutées en cycle sur le catalogue : `CONCORDE` contre `XYLAR`,
`XYLAR` contre `REGISTRE`, puis `REGISTRE` contre `CONCORDE`. Chaque faction joue ainsi alternativement
`PLAYER` et `ENEMY` à travers la suite, tandis que la permutation des camps fait tourner les niveaux
d'IA sur les deux rôles.

Les missions réutilisent de vrais gabarits du catalogue (`MissionDef` copiés avec une graine de carte
différente pour chaque essai, à objectifs, placement, terrain et ennemis inchangés). Le roster de
référence est un roster Concorde de cinq unités standard sans talent ni équipement amélioré
(`legionnaire`, `sapeur`, `eclaireur`, `briseur`, puis un second `legionnaire` pour le cinquième
emplacement) ; m05 et m06 déploient les quatre premières unités (taille d'escouade 4), m08 les cinq.
`BattleFactory.mission` suppose le camp `PLAYER` côté Concorde et des ennemis Xylar ou Registre fixés
par la mission : les factions ne sont donc pas inversées dans les scénarios de mission.

### Scénarios et graines

| Scénario | Objectif | Factions / rôles | Graines fixes |
|---|---|---|---|
| `escarmouche_concorde_xylar` | `EliminateAll` (escarmouche) | CONCORDE (joueur) vs XYLAR (ennemi), miroir de factions non symétrique par faction | 3101–3110 (10) |
| `escarmouche_xylar_registre` | `EliminateAll` (escarmouche) | XYLAR (joueur) vs REGISTRE (ennemi) | 3201–3210 (10) |
| `escarmouche_registre_concorde` | `EliminateAll` (escarmouche) | REGISTRE (joueur) vs CONCORDE (ennemi) | 3301–3310 (10) |
| `mission_m05_console` | `HackConsole` (m05, console de pont) | Concorde (joueur) vs Xylar (ennemi) | 2505–2514 (10) |
| `mission_m06_protection` | `ProtectFeature` (m06, générateur-relais 6 manches) | Concorde (joueur) vs Xylar (ennemi) | 2606–2615 (10) |
| `mission_m08_elimination` | `EliminateAll` (m08) | Concorde (joueur) vs Registre (ennemi) | 2808–2817 (10) |

Chaque scénario produit 10 graines × 6 parties = 60 parties, soit **360 parties distinctes** et
**240 parties par niveau**. Les fenêtres de réaction sont actives des deux côtés : les choix de
réaction (esquive, brouillage, bouclier d'urgence, riposte, tir de garde, embuscade ou refus) sont
mesurés et comptés, ce qui vérifie que les réactions adverses sont bien exercées.

### Plafonds, issues et temps

- Une partie s'arrête dès que `state.outcome` est renseigné. En l'absence d'issue, le harnais coupe à
  **30 manches** ou **5000 décisions** (le premier des deux). Les parties coupées sont comptées
  « non terminées » et exclues du taux de victoire.
- `taux de victoire = victoires / (victoires + défaites)` ; une partie non terminée est comptée pour
  chaque niveau qui y participait dans les tableaux par niveau (deux niveaux par partie), d'où un total
  de lignes « non terminées » double du nombre de parties distinctes.
- Le temps mesure uniquement les appels `chooseAction` et `chooseReaction` (`System.nanoTime()`),
  hors `Rules.apply`, validation, journalisation et rendu. Sont rapportés le temps moyen par décision
  (`ms/décision`) et le temps IA cumulé par niveau et par partie (`ms/partie`).
- Trois parties d'échauffement JVM (graine 9001) sont jouées avant la mesure et ne sont pas comptées.
- Les issues et compteurs (victoires, défaites, non terminées, décisions, réactions) sont déterministes
  pour une révision et une configuration données. Les temps, eux, dépendent de la machine, de la JVM,
  de la charge et du moment.

### Machine et environnement de l'exécution consignée

Exécution locale du 1er janvier 2027 (UTC 01:33:29), branche `docs/ia-mesure` :

- CPU : AMD Ryzen AI 9 365 w/ Radeon 880M (10 cœurs physiques, 20 processeurs logiques)
- OS : Windows 11 10.0 (amd64)
- JVM : Eclipse Adoptium 25.0.5.1, mémoire max JVM 7944 Mio
- Processeurs logiques disponibles pour la JVM : 20
- Projet : Kotlin 2.4.21, Gradle 9.9.4 (configuration existante)
- Durée totale du harnais (échauffement et agrégation compris) : 4919,004 ms ; durée de la commande
  Gradle complète : environ 32 s (démarrage et configuration Gradle compris).

Le détail par scénario, niveau et camp (`PLAYER`/`ENEMY`, 36 lignes) est également produit dans
`engine/build/reports/ai-benchmark.md`.

## Résultats mesurés

### Synthèse par niveau

| Niveau | Parties | Victoires | Défaites | Non terminées (manches/déc.) | Taux de victoire | Décisions IA | ms/décision | ms/partie | Réactions jouées / fenêtres |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| RECRUIT | 240 | 49 | 171 | 20 (20/0) | 22,3 % | 10 182 | 0,016 | 0,666 | 866 / 4 283 |
| VETERAN | 240 | 131 | 78 | 31 (31/0) | 62,7 % | 11 472 | 0,144 | 6,883 | 1 941 / 3 124 |
| ELITE | 240 | 140 | 71 | 29 (29/0) | 66,4 % | 11 316 | 0,169 | 7,967 | 1 939 / 2 859 |

### Détail par scénario et niveau (camps `PLAYER` et `ENEMY` agrégés)

Chaque ligne agrège 10 graines × 4 parties du niveau (2 camps × 2 niveaux adverses), soit 40 parties.

| Scénario / niveau | Parties | Victoires | Défaites | Non terminées (manches/déc.) | Taux de victoire | Décisions IA | ms/décision | ms/partie | Réactions jouées / fenêtres |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| `escarmouche_concorde_xylar` / RECRUIT | 40 | 19 | 21 | 0 (0/0) | 47,5 % | 1 043 | 0,043 | 1,130 | 76 / 386 |
| `escarmouche_concorde_xylar` / VETERAN | 40 | 20 | 20 | 0 (0/0) | 50,0 % | 917 | 0,187 | 4,293 | 205 / 286 |
| `escarmouche_concorde_xylar` / ELITE | 40 | 21 | 19 | 0 (0/0) | 52,5 % | 893 | 0,227 | 5,072 | 211 / 278 |
| `escarmouche_xylar_registre` / RECRUIT | 40 | 13 | 27 | 0 (0/0) | 32,5 % | 1 199 | 0,016 | 0,484 | 130 / 508 |
| `escarmouche_xylar_registre` / VETERAN | 40 | 22 | 18 | 0 (0/0) | 55,0 % | 989 | 0,109 | 2,698 | 230 / 312 |
| `escarmouche_xylar_registre` / ELITE | 40 | 25 | 15 | 0 (0/0) | 62,5 % | 1 083 | 0,125 | 3,381 | 229 / 350 |
| `escarmouche_registre_concorde` / RECRUIT | 40 | 0 | 40 | 0 (0/0) | 0,0 % | 1 662 | 0,014 | 0,588 | 182 / 905 |
| `escarmouche_registre_concorde` / VETERAN | 40 | 29 | 10 | 1 (1/0) | 74,4 % | 2 278 | 0,148 | 8,417 | 433 / 766 |
| `escarmouche_registre_concorde` / ELITE | 40 | 30 | 9 | 1 (1/0) | 76,9 % | 2 314 | 0,174 | 10,064 | 462 / 672 |
| `mission_m05_console` / RECRUIT | 40 | 17 | 20 | 3 (3/0) | 45,9 % | 1 382 | 0,019 | 0,642 | 84 / 481 |
| `mission_m05_console` / VETERAN | 40 | 20 | 19 | 1 (1/0) | 51,3 % | 1 063 | 0,172 | 4,563 | 219 / 300 |
| `mission_m05_console` / ELITE | 40 | 20 | 18 | 2 (2/0) | 52,6 % | 1 031 | 0,224 | 5,776 | 212 / 269 |
| `mission_m06_protection` / RECRUIT | 40 | 0 | 24 | 16 (16/0) | 0,0 % | 2 215 | 0,011 | 0,606 | 115 / 621 |
| `mission_m06_protection` / VETERAN | 40 | 11 | 1 | 28 (28/0) | 91,7 % | 2 650 | 0,158 | 10,464 | 282 / 378 |
| `mission_m06_protection` / ELITE | 40 | 14 | 0 | 26 (26/0) | 100,0 % | 2 780 | 0,159 | 11,066 | 267 / 395 |
| `mission_m08_elimination` / RECRUIT | 40 | 0 | 39 | 1 (1/0) | 0,0 % | 2 681 | 0,008 | 0,548 | 279 / 1 382 |
| `mission_m08_elimination` / VETERAN | 40 | 29 | 10 | 1 (1/0) | 74,4 % | 3 575 | 0,122 | 10,864 | 572 / 1 082 |
| `mission_m08_elimination` / ELITE | 40 | 30 | 10 | 0 (0/0) | 75,0 % | 3 215 | 0,155 | 12,446 | 558 / 895 |

### Confrontations directes par paire

| Paire / niveau | Parties | Victoires | Défaites | Non terminées (manches/déc.) | Taux de victoire | Décisions IA | ms/décision | ms/partie | Réactions jouées / fenêtres |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| RECRUIT vs VETERAN / RECRUIT | 120 | 27 | 82 | 11 (11/0) | 24,8 % | 5 315 | 0,016 | 0,713 | 463 / 2 128 |
| RECRUIT vs VETERAN / VETERAN | 120 | 82 | 27 | 11 (11/0) | 75,2 % | 5 279 | 0,144 | 6,322 | 861 / 1 357 |
| RECRUIT vs ELITE / RECRUIT | 120 | 22 | 89 | 9 (9/0) | 19,8 % | 4 867 | 0,015 | 0,620 | 403 / 2 155 |
| RECRUIT vs ELITE / ELITE | 120 | 89 | 22 | 9 (9/0) | 80,2 % | 5 044 | 0,171 | 7,168 | 821 / 1 218 |
| VETERAN vs ELITE / VETERAN | 120 | 49 | 51 | 20 (20/0) | 49,0 % | 6 193 | 0,144 | 7,444 | 1 080 / 1 767 |
| VETERAN vs ELITE / ELITE | 120 | 51 | 49 | 20 (20/0) | 51,0 % | 6 272 | 0,168 | 8,767 | 1 118 / 1 641 |

### Lecture

- **Recrue est nettement dominée** par Vétéran et Élite : 22,3 % de victoires sur l'ensemble, 24,8 %
  face au Vétéran et 19,8 % face à l'Élite. Elle décide aussi beaucoup plus vite (0,016 ms/décision
  contre 0,144 et 0,169 ms), ce qui est cohérent avec son évaluation gloutonne sans score de position
  ni de réaction élaboré.
- **Vétéran et Élite ne se départagent pas** sur ce jeu de données : 62,7 % contre 66,4 % en synthèse,
  mais 49 % contre 51 % en confrontation directe (100 parties terminées, 20 non terminées, soit un
  écart de 2 victoires sur 100). Les écarts varient selon le scénario et le camp ; le benchmark ne
  permet pas de conclure à une supériorité nette de l'Élite dans ces conditions.
- **Parties non terminées** : 40 parties distinctes sur 360 (11,1 %) sont coupées au plafond de
  30 manches, aucune au plafond de décisions. Elles se concentrent très fortement sur
  `mission_m06_protection` (35 des 60 parties m06, soit 58,3 %, tous camps confondus), les cinq autres
  scénarios n'en comptant que 5 sur 300 (1,7 %). Le harnais rapporte fidèlement ces parties sans
  modifier les règles ni les objectifs ; elles illustrent une limite réelle de la mesure IA contre IA
  sur cet objectif de protection.
- **Réactions adverses** : 10 266 fenêtres de réaction ont été proposées et 4 746 réactions ont été
  jouées (866 pour la Recrue, 1 941 pour le Vétéran, 1 939 pour l'Élite), ce qui confirme que les
  réactions des deux camps sont exercées et mesurées, et pas seulement les attaques.
- **Temps** : les valeurs en millisecondes sont propres à cette machine et à cette JVM (voir la section
  limites) ; elles servent à comparer les ordres de grandeur, pas à garantir un temps sur appareil
  Android bas de gamme.

## Limites

- **Pas de parties humaines** : toutes les parties sont IA contre IA ; aucune conclusion sur le plaisir
  de jeu, la difficulté perçue ou l'équilibrage perçu par un joueur humain ne peut être tirée.
- **Heuristiques contre heuristiques** : les niveaux ne sont pas des agents optimaux ; leurs victoires
  dépendent du style des heuristiques adverses, des scénarios et des graines. Un classement fondé sur
  10 graines n'est pas une preuve statistique de supériorité, comme le montre l'écart Vétéran–Élite.
- **Factions et camps asymétriques** : l'escarmouche cycle les factions mais ne rejoue pas la même
  carte dans les deux orientations de factions ; les missions supposent Concorde côté `PLAYER` et
  Xylar/Registre côté `ENEMY`, avec un roster de référence unique sans talents ni équipement. Dans
  `TacticalBrain.buildFocus`, `ReachZone`, `HackConsole`, `DestroyFeature`, `KillArchetype` et
  `Survive` ne sont interprétés que pour le camp `PLAYER` ; `ProtectFeature` protège la feature pour
  `PLAYER` et la transforme en cible `destroy` pour `ENEMY`.
- **Objectifs de mission** : les gabarits m05, m06 et m08 sont copiés avec des graines de carte
  différentes ; les placements, ennemis et objectifs restent ceux du catalogue. Les résultats ne
  couvrent ni les dix missions, ni les talents, ni les paliers d'équipement, ni la progression de
  campagne.
- **Plafonds** : une partie sans issue à 30 manches est comptée non terminée ; le choix de 30 manches
  est un plafond de mesure, pas une règle du jeu. Aucune partie n'a atteint le plafond de 5000 décisions.
- **Temps dépendants de la machine** : processeur, charge parallèle, JVM, échauffement et compilation
  influencent les millisecondes ; une seule exécution a été consignée, et la JVM de bureau n'est pas
  représentative d'un appareil Android d'entrée de gamme.
- **Aucune analyse de cause racine des parties non terminées** : le harnais les mesure et les documente,
  mais ne modifie pas les règles pour les réduire.

## Conclusion

**Aucun rééquilibrage n'est effectué.** Les données recueillies sont reproductibles et montrent un
écart clair entre la Recrue et les deux autres niveaux, ainsi qu'une couverture effective des
objectifs de mission et des réactions adverses. Elles ne permettent pas de conclure que l'IA, le
catalogue ou les missions sont mal équilibrés : l'écart Vétéran–Élite est ambigu, les scénarios sont
asymétriques et aucune partie humaine n'est disponible. Les prochaines décisions d'équilibrage devront
être prises après ajout de parties humaines et, si nécessaire, après extension du harnais à d'autres
missions, factions et rosters.

## Reproduire

1. Depuis la racine du dépôt, lancer :

   ```text
   cmd /c "gradlew.bat :engine:aiBenchmark --console=plain --max-workers=2 2>&1"
   ```

2. Lire le rapport complet dans `engine/build/reports/ai-benchmark.md`.
3. Pour une exécution distante sans déclenchement sur PR, utiliser l'onglet Actions du dépôt, workflow
   « Benchmark IA », bouton « Run workflow » (workflow_dispatch uniquement), puis télécharger
   l'artefact `rapport-benchmark-ia`.
4. Vérifier que `:engine:test` reste rapide et n'exécute pas le benchmark : la classe `AiBenchmark`
   ne contient aucun test JUnit et n'est appelée que par la tâche `:engine:aiBenchmark`.
