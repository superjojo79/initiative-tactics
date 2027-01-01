# Contribuer

Merci de l'intérêt porté au projet. Quelques repères avant de proposer une modification.

## Mise en place

- JDK 25 et SDK Android (plateforme `android-37.1`, build-tools `37.0.0`).
- `./gradlew :engine:test :engine:jacocoTestCoverageVerification` pour le moteur.
- `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` pour l'application.

## Règles de travail

- Identifiants en anglais, KDoc et commentaires en français ; textes destinés au joueur via
  `Loc(fr, en)` dans le moteur, en français dans l'application.
- Le moteur compile avec `allWarningsAsErrors = true` : aucune tolérance pour les avertissements.
- Toute règle nouvelle ou modifiée dans `engine/rules` arrive avec ses tests JUnit 6 ; la couverture de
  lignes du paquet doit rester au moins égale à 80 % (`jacocoTestCoverageVerification`).
- Les règles sont pures et déterministes : aucune source d'aléa, aucune horloge, aucune mutation des
  entrées.
- L'interface n'applique jamais une action directement : elle passe par `BattleSession`.

## Releases

- La publication est réservée aux mainteneurs : un tag `vX.Y.Z` est créé sur un commit intégré à
  `main`, avec `versionName` et `versionCode` incrémentés dans `app/build.gradle.kts`. Le workflow
  `.github/workflows/release.yml` vérifie ces conditions avant de construire l'APK, puis de publier
  une release préliminaire.
- Ne pas remplacer les fichiers d'une release déjà publiée, ne pas contourner les contrôles et ne pas
  créer de tag ni de release sans accord du mainteneur.
- Politique d'immuabilité, de signature (clé de debug éphémère, clé stable à venir) et protocole de
  test de mise à niveau : [docs/RELEASE.md](docs/RELEASE.md).

## Pull requests

- Une branche par sujet, commit lisible, description du changement et de ses tests.
- La branche `main` est protégée : aucune poussée directe, toute modification passe par une pull
  request dont les contrôles doivent être verts (tests, couverture, lint, assemblage de l'APK, CodeQL,
  revue des dépendances).
- Les workflows épinglent chaque action par SHA complet ; le jeton `GITHUB_TOKEN` reste en lecture
  seule sauf permission explicitement déclarée par job.
- Ne jamais publier de secret ni de fichier local (`local.properties`, `dist/`, journaux) : la *push
  protection* bloque le secret, le `.gitignore` couvre le reste.
