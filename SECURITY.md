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
- **Dépendances** : alertes Dependabot, mises à jour de sécurité automatiques, revue des dépendances
  sur chaque pull request (blocage au niveau haute sévérité), Dependabot versionné chaque semaine.
- **Secrets** : *secret scanning* avec *push protection* pour bloquer tout secret détecté avant
  réception.
- **Chaîne d'outils** : actions GitHub restreintes aux actions GitHub et à une liste explicite
  (`gradle/actions/setup-gradle`, `gradle/actions/wrapper-validation`, `ossf/scorecard-action`),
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

## Vérifier une release

```bash
sha256sum -c initiative-X.Y.Z.apk.sha256
gh attestation verify initiative-X.Y.Z.apk --repo superjojo79/initiative-tactics
```
