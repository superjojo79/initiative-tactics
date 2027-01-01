# Politique de sécurité

## Versions prises en charge

Seule la dernière version publiée (dernier tag `vX.Y.Z` et branche `main`) reçoit des correctifs de
sécurité.

## Signaler une vulnérabilité

Merci de **ne pas** ouvrir d'issue publique pour une vulnérabilité. Le signalement privé GitHub
(*Private vulnerability reporting*) est activé sur le dépôt : utilisez
[Report a vulnerability](https://github.com/superjojo79/initiative-tactics/security/advisories/new)
pour ouvrir un avis privé.

Décrivez si possible : le problème, les étapes de reproduction, la version concernée et l'impact
estimé. Une réponse est visée sous 7 jours ouvrés ; une correction et une divulgation coordonnée
suivent dès que possible. Les avis publiés apparaissent dans les
[avis de sécurité](https://github.com/superjojo79/initiative-tactics/security/advisories) du dépôt.

## Périmètre

- Le code du moteur (`engine/`) et de l'application (`app/`).
- Les workflows GitHub Actions du dépôt (actions épinglées par SHA, permissions minimales).

L'APK publié dans les releases GitHub est signé avec la clé de debug Android éphémère du runner CI :
il est destiné aux tests et ne doit pas être considéré comme une distribution de production. Comme
chaque exécution génère un certificat différent, Android refuse la mise à jour en place entre deux
préversions ; la désinstallation préalable efface les données locales. Les données du jeu (sauvegarde
de campagne) restent locales à l'appareil ; l'application ne demande aucune permission à l'utilisateur
et n'effectue aucun appel réseau. La politique de signature et le plan de clé stable sont décrits
dans [docs/RELEASE.md](docs/RELEASE.md).

## Mesures de sécurité du dépôt

- **Protection de la branche `main`** (règles GitHub) : toute modification passe par une pull request,
  les contrôles CI (`Moteur, tests, lint et APK de debug`, `Analyse (java-kotlin)`, `Analyse
  (actions)`, `Revue des dépendances`) doivent être verts sur une branche à jour avec `main`. Aucune
  alerte CodeQL de sévérité haute ou critique ni d'erreur ne
  doit être ouverte, et les réécritures d'historique (force push) comme les suppressions de branche
  sont bloquées.
- **Tags de version `v*` protégés** : les comptes autorisés peuvent les créer ; la modification et la
  suppression sont bloquées.
- **Environnement `release`** : seuls les tags `v*` peuvent y déployer, sans contournement administrateur.
- **Analyse du code** : CodeQL (`security-extended`) sur `java-kotlin` et `actions` à chaque poussée,
  pull request et chaque semaine ; OpenSSF Scorecard hebdomadaire publié dans l'onglet Sécurité.
- **Dépendances** : graphe Gradle résolu (`:app` et `:engine`, dépendances transitives, plugins et
  tests compris) soumis à GitHub à chaque poussée sur `main` par le workflow `dependency-submission` ;
  alertes Dependabot, mises à jour de sécurité automatiques, revue des dépendances
  sur chaque pull request (blocage au niveau haute sévérité), Dependabot versionné chaque semaine.
- **Secrets** : *secret scanning* avec *push protection* pour bloquer tout secret détecté avant
  réception.
- **Chaîne d'outils** : actions GitHub restreintes aux actions GitHub et à une liste explicite
  (`gradle/actions/setup-gradle`, `gradle/actions/wrapper-validation`,
  `gradle/actions/dependency-submission`, `ossf/scorecard-action`),
  épinglage par SHA complet obligatoire, jeton
  `GITHUB_TOKEN` en lecture seule par défaut, wrapper Gradle vérifié à chaque build.
- **Publication isolée** : la compilation (`build`, `contents: read`) est séparée de la publication
  (`publish`, environnement `release`, permissions minimales `contents: write`, `attestations: write`,
  `id-token: write`). Le commit du tag doit appartenir à `main` (vérifié par `git merge-base` pendant
  la compilation puis de nouveau via l'API avant publication) et le tag doit correspondre à
  `versionName`. L'artefact passe par `upload-artifact`/`download-artifact` avec contrôle de son
  empreinte, puis le SHA-256 et la signature de l'APK sont revérifiés avant l'attestation et la
  publication.
- **Intégrité des releases** : empreinte SHA-256 jointe à chaque release et attestation de provenance
  vérifiable générée par GitHub Actions pour les nouvelles publications. L'immuabilité protège les
  fichiers associés aux nouvelles releases une fois publiées ; le workflow ne remplace jamais les
  fichiers d'une release déjà publiée. Les préversions `v0.1.0` et `v0.2.0` ont été publiées avant
  l'activation de l'immuabilité et de l'attestation : elles restent mutables, sans rétroactivité, et
  ont des certificats de signature distincts. Détail dans [docs/RELEASE.md](docs/RELEASE.md).

## Dépendances Gradle : graphe, verrouillage et vérification

### Soumission du graphe résolu

GitHub ne détecte pas nativement les dépendances Gradle : sans soumission, le SBOM et les alertes
Dependabot ne couvrent que les actions des workflows. Le workflow `Graphe des dépendances`
(`.github/workflows/dependency-submission.yml`) résout toutes les dépendances de `:app` et `:engine`
(plugins, tests et dépendances transitives compris) avec `gradle/actions/dependency-submission`
(épinglé par SHA complet) puis soumet le snapshot via l'API Dependency Submission.

- **Contexte de confiance** : déclenché uniquement par `push` sur `main` et `workflow_dispatch` filtré
  sur `refs/heads/main` ; jamais sur `pull_request`. Le jeton `GITHUB_TOKEN` reste en lecture seule par
  défaut et seul ce job demande `contents: write`, unique permission requise par l'API Dependency
  Submission. `actions/checkout` utilise `persist-credentials: false` et le wrapper Gradle est vérifié
  avant toute exécution.
- **Pull requests de forks** : elles ne déclenchent jamais ce workflow ; aucun code de fork ne reçoit
  de jeton en écriture. Le motif officiel en deux workflows (`pull_request` en mode
  `generate-and-upload` avec `contents: read`, puis `workflow_run` en mode `download-and-submit` avec
  `contents: write`) n'est pas retenu pour l'instant : il soumettrait avec un jeton en écriture un
  artefact produit par du code non approuvé, ce qui permettrait de fausser le graphe du dépôt.
- **PR Dependabot et revue des dépendances** : une PR Dependabot ne soumet pas de snapshot pour son
  commit de tête. La revue des dépendances compare le graphe de la base (`main`) à celui de la tête de
  la PR (`GET /repos/{owner}/{repo}/dependency-graph/compare/{base}...{head}`) ; sans snapshot de tête,
  elle ne voit aucun changement Gradle et ne détecte donc pas une version vulnérable introduite dans
  `gradle/libs.versions.toml` (constat sur la PR #16 : job vert sans aucun changement de dépendance
  affiché). Les PR Dependabot restent couvertes par les contrôles CI/CodeQL et par Dependabot
  lui-même ; après fusion, le snapshot de `main` est soumis et alimente les alertes Dependabot. Les
  alertes sur dépendances transitives sont créées, mais Dependabot ne propose de mise à jour de sécurité
  automatique que lorsqu'une dépendance directe est déclarée dans `libs.versions.toml` (limite
  documentée par GitHub pour Gradle).
- **Vérification après fusion** :

  ```bash
  gh api repos/superjojo79/initiative-tactics/dependency-graph/sbom \
    --jq '.sbom.packages[] | select(.name | test("org.jetbrains.kotlin|androidx|kotlinx"; "i")) | "\(.name) \(.versionInfo)"'
  ```

### Verrouillage des versions et vérification des artefacts

Les deux mécanismes Gradle ont été évalués et ne sont pas activés pour l'instant, afin de conserver un
flux Dependabot fluide ; le compromis est assumé et documenté ici.

- **Vérification des dépendances** (`gradle/verification-metadata.xml`, empreintes SHA-256 et
  signatures PGP) : bloquerait un artefact altéré servi par un dépôt compromis. Mais Dependabot ne
  régénère pas ce fichier : chaque PR Gradle (catalogue de versions ou wrapper) échouerait en CI tant
  qu'un mainteneur n'aurait pas régénéré les métadonnées sur la branche et relu les empreintes. Le
  plugin `github-dependency-graph-gradle-plugin`, injecté par l'action de soumission depuis le portail
  Gradle, devrait aussi y figurer et être mis à jour à chaque montée de `gradle/actions`. Le risque de
  validation automatique (empreintes acceptées sans vrai contrôle) réduirait l'intérêt du dispositif.
  *Compromis* : friction élevée et PR Dependabot cassées contre une défense contre la compromission
  d'un dépôt, partiellement couverte par l'épinglage des actions, la somme SHA-256 du wrapper et
  `gradle/actions/wrapper-validation`.
- **Verrouillage des versions** (`gradle.lockfile`) : fige les versions transitives résolues.
  Dependabot prend en charge la mise à jour de `gradle.lockfile`, mais ne crée pas de lockfile absent.
  Sur ce projet Android, les configurations par variante de `:app` et du plugin AGP produisent des
  lockfiles volumineux et bruités, et chaque montée d'outillage très récente (AGP 9.5.3, Gradle 9.9.4,
  JDK 25, SDK 37.1, plafond Kotlin) exigerait leur régénération dans la même PR, avec un risque
  d'échec de la régénération par Dependabot dans cet environnement très récent. Les versions directes
  sont déjà figées dans `libs.versions.toml` (aucune version dynamique).
- **Décision** : ne pas activer la vérification ni le verrouillage tant que le flux Dependabot n'est
  pas compatible sans intervention manuelle. À réévaluer si un bot capable de régénérer et faire relire
  les métadonnées est adopté, ou avant une diffusion plus large ; activer alors le verrouillage sur les
  configurations résolvables de `:app` et `:engine` (pas toutes les configurations), générer les
  lockfiles dans l'environnement CI (JDK 25, SDK 37.1) et vérifier qu'une PR Dependabot les met bien à
  jour.

## Vérifier une release

```bash
sha256sum -c initiative-X.Y.Z.apk.sha256
gh attestation verify initiative-X.Y.Z.apk --repo superjojo79/initiative-tactics
```
