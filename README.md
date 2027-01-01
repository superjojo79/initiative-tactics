# INITIATIVE — Front Stellaire

Jeu Android de stratégie tactique au tour par tour, sur carte hexagonale : des escouades humaines,
insectoïdes et synthétiques s'affrontent sur des épaves, des ruines et des réacteurs orbitaux. Le moteur
est écrit en Kotlin pur (testable sans Android), l'interface en Jetpack Compose.

## La mécanique signature : la réserve de réactions

Chaque camp dispose, à chaque manche, d'une **réserve de réactions** (3 points de base, modulée par la
mission). Elle se dépense **pendant le tour de l'adversaire** :

| Réaction | Coût | Effet | Conditions |
|---|---|---|---|
| Garde (OVERWATCH) | 1 | Tir de puissance arme − 2 sur l'ennemi qui termine son déplacement à portée et en vue | Arme à distance |
| Embuscade (AMBUSH) | 2 | Frappe de puissance arme ÷ 2 qui ignore le couvert, sur l'ennemi qui termine son déplacement à 2 hexes ou moins | Trait AMBUSHER |
| Esquive (DODGE) | 1 | −2 dégâts sur l'attaque entrante | Unité ciblée |
| Brouillage (JAMMING) | 1 | −3 dégâts sur l'attaque visant un allié à 3 hexes ou moins | Trait EWAR |
| Bouclier d'urgence | 1 | +3 points de bouclier avant résolution | Bouclier max > 0 |
| Riposte (RIPOSTE) | 2 | Après avoir survécu à l'attaque, frappe l'attaquant (puissance arme ÷ 2) s'il est à portée | Unité ciblée |

Chaque unité ne peut réagir qu'un nombre limité de fois par manche (`reactionMax`), ce qui oblige à
choisir quelles menaces traiter et à économiser sa réserve. Les aptitudes de zone n'ouvrent aucune
fenêtre de réaction : elles sont la réponse aux défenses réactives.

## Contenu

- **Tutoriel interactif** : la première mission jouée pas à pas en 8 étapes — sélection d'une unité,
  déplacement, attaque avec aperçu, fin d'activation, tour adverse et fenêtre de réaction, terrain et
  éléments. Un coach explique chaque écran, met le tour adverse en pause le temps de la lecture, ne
  propose que des actions utiles et se laisse passer à tout moment. Aucune progression de campagne
  n'est modifiée ; il se rejoue depuis l'accueil.
- **3 factions** : Concorde Terrienne (humains), Ruche Xylar (insectoïdes), Registre (synthétiques).
- **13 archétypes** aux rôles distincts (ligne, éclaireur, sapeur de guerre électronique, briseur, reine
  xylar, monolithe du Registre, essaim…), chacun avec une arme, des traits, des aptitudes et 6 talents.
- **15 aptitudes** : suppression de zone, marquage, déploiement de tourelle, réparation nanite, salve de
  roquettes, projection de bouclier, charge, crachat acide, ponte d'essaim, onde de choc, impulsion de
  brouillage, saut de phase, barrière d'énergie, surtension de bouclier, tir perforant.
- **Évolutions** : XP par mission (niveaux 1 à 6, paliers de talents aux niveaux 2, 4 et 6) et
  équipement sur 3 emplacements (arme, armure, module) et 3 paliers chacun, achetés avec crédits,
  alliages et noyaux.
- **Campagne « Front Stellaire »** : 10 missions à objectifs variés (élimination, survie, prise de zone,
  sabotage, piratage de console, protection, élimination ciblée), escouade de 5 unités maximum pour un
  roster de 8, butin croissant, sauvegarde automatique.
- **Mode escarmouche** : choix des factions, de la difficulté (Recrue, Vétéran, Élite) et de la graine,
  carte générée de façon reproductible.
- **Environnement interactif** : couvert et élévation, plasma brûlant, spores, débris, cristaux, vide
  franchissable par ponts, explosifs à réaction en chaîne, consoles (ponts, tourelles, générateurs),
  tourelles automatiques capturables, générateurs à aura de couvert, barrières et balises.
- **IA** à trois niveaux : Recrue (simple), Vétéran (concentre le feu, utilise le couvert et les
  aptitudes, réagit avec discernement) et Élite (prise en compte des objectifs, des menaces et de
  l'économie de réactions).

## Captures

Captures prises sur émulateur Android (Pixel 7, API 36), dans `docs/captures/` (accueil et tutoriel : version 0.2.0) :

| Accueil | Campagne — missions | Briefing de mission |
|---|---|---|
| <img src="docs/captures/accueil.png" width="220" alt="Écran d'accueil"> | <img src="docs/captures/campagne-missions.png" width="220" alt="Liste des missions de la campagne"> | <img src="docs/captures/campagne-briefing.png" width="220" alt="Briefing et lancement de mission"> |

| Bataille (escarmouche) | Escouade | Recrutement |
|---|---|---|
| <img src="docs/captures/bataille.png" width="220" alt="Carte hexagonale, réactions et sélection d'unité"> | <img src="docs/captures/escouade.png" width="220" alt="Gestion de l'escouade et fiche de combattant"> | <img src="docs/captures/recrutement.png" width="220" alt="Recrutement contre crédits, alliages et noyaux"> |

| Escarmouche — réglages | Codex |
|---|---|
| <img src="docs/captures/escarmouche.png" width="220" alt="Choix des factions, difficulté et graine"> | <img src="docs/captures/codex.png" width="220" alt="Codex des archétypes"> |

| Tutoriel — déplacement guidé | Tutoriel — attaque | Tutoriel — tour adverse |
|---|---|---|
| <img src="docs/captures/tutoriel-deplacement.png" width="220" alt="Tutoriel, étape 3 : seules les cases de déplacement offrant une attaque ensuite sont proposées"> | <img src="docs/captures/tutoriel-attaque.png" width="220" alt="Tutoriel, étape 4 : cibles rouges à portée du Légionnaire"> | <img src="docs/captures/tutoriel-tour-adverse.png" width="220" alt="Tutoriel, étape 6 : tour adverse mis en pause le temps de la lecture"> |

| Tutoriel — fenêtre de réaction | Tutoriel — victoire |
|---|---|
| <img src="docs/captures/tutoriel-reaction.png" width="220" alt="Tutoriel : fenêtre de réaction avec tirs de garde"> | <img src="docs/captures/tutoriel-victoire.png" width="220" alt="Écran de fin du tutoriel : aucune récompense de campagne"> |

## Architecture

```
:engine  Kotlin/JVM pur (sans Android), publié dans le même dépôt
  model/    état immuable : Hex, Battlefield, UnitState, BattleState, Action, GameEvent, objectifs
  rules/    Rules.apply et lectures (portée, chemin, cibles, aperçu, objectifs) — pur, déterministe
  catalog/  définitions + catalogue de contenu (archétypes, aptitudes, talents, équipement, missions)
            et générateur de cartes reproductible
  battle/   BattleFactory : mission, escarmouche, résolution d'unité
  campaign/ CampaignState, CampaignRules (progression), CampaignIo (JSON)
  ai/       RecruitAi, VeteranAi, EliteAi derrière l'interface Ai
  session/  BattleSession : orchestration joueur / IA
:app     Application Android Jetpack Compose (Material 3), carte hexagonale dessinée au Canvas
```

Le détail des règles et le contrat des paquets sont dans [docs/GDD.md](docs/GDD.md) et
[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Construire et tester

Prérequis : JDK 25, SDK Android avec la plateforme `android-37.1` et les build-tools `37.0.0`.

```powershell
# Tests du moteur et seuil de couverture (80 % de lignes sur rules/, battle/, campaign/, session/)
.\gradlew.bat :engine:test :engine:jacocoTestCoverageVerification

# Application
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

L'APK de debug est produit dans `app/build/outputs/apk/debug/app-debug.apk`.

## Intégration continue

- **CI** (`.github/workflows/ci.yml`) : wrapper Gradle vérifié, JDK 25, SDK Android, tests moteur,
  seuil de couverture, tests unitaires de l'application, lint bloquant, assemblage de l'APK de debug,
  publication des rapports et de l'APK en artefacts.
- **CodeQL** (`.github/workflows/codeql.yml`) : analyse `java-kotlin` (compilation complète) et
  `actions`, requêtes `security-extended`, à chaque poussée, pull request et chaque lundi.
- **Release** (`.github/workflows/release.yml`) : chaque tag `vX.Y.Z` publié déclenche deux jobs
  séparés. `build` (lecture seule) vérifie que le tag correspond à `versionName` et que son commit
  appartient à `main`, construit et teste l'APK, puis le transmet comme artefact vérifié. `publish`
  (environnement `release`, droits d'écriture minimaux) revérifie l'empreinte SHA-256 et la
  signature, atteste la provenance et publie la release GitHub préliminaire sans jamais remplacer
  les fichiers d'une release déjà publiée. Politique d'immuabilité, de signature et de mise à
  niveau : [docs/RELEASE.md](docs/RELEASE.md).
- **Revue des dépendances** : ajoutée à la CI sur chaque pull request (blocage au niveau haute sévérité).
- **Scorecard** (`.github/workflows/scorecard.yml`) : analyse hebdomadaire de la posture de sécurité
  (OpenSSF Scorecard) publiée dans l'onglet Sécurité.
- **Dependabot** : mises à jour groupées des dépendances Gradle et des actions GitHub, chaque semaine,
  alertes et mises à jour de sécurité automatiques activées.
- **Sécurité du dépôt** : voir [SECURITY.md](SECURITY.md) — branche `main` et tags `v*` protégés,
  secret scanning avec push protection, signalement privé de vulnérabilités, actions épinglées par SHA
  et restreintes à une liste explicite, attestation de provenance des APK publiés.

## Feuille de route

- Campagne étendue (missions secondaires, événements) et davantage de graines d'escarmouche.
- Nouvelles espèces, armements et réactions, ainsi qu'un mode multijoueur asynchrone.
- Mode difficulté personnalisable et bonus quotidiens.

## Licence

[MIT](LICENSE).
