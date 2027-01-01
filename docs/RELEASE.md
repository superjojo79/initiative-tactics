# Politique de publication et de signature

Ce document décrit le fonctionnement du workflow de release, le statut des préversions
historiques, le plan de signature stable pour le canal de test et le protocole de mise à niveau
associé. Il complète [SECURITY.md](../SECURITY.md) et la section 9.1 de [GDD.md](GDD.md).

## Workflow de release

Le workflow `.github/workflows/release.yml` se déclenche sur la poussée d'un tag `vX.Y.Z`
(`v[0-9]+.[0-9]+.[0-9]+`) et produit une release GitHub **préliminaire** (`--prerelease`)
contenant `initiative-X.Y.Z.apk` et `initiative-X.Y.Z.apk.sha256`.

Les permissions par défaut du workflow sont `contents: read`. La publication est séparée en deux
jobs pour qu'aucun code compilé ne s'exécute avec des droits d'écriture :

1. **`build` — Construire et vérifier l'APK** (`permissions: contents: read` uniquement)
   - récupère le dépôt avec `fetch-depth: 0` et `persist-credentials: false` afin de disposer de
     l'historique complet sans laisser de jeton dans la configuration Git ;
   - vérifie que le tag correspond exactement à `versionName` dans `app/build.gradle.kts` ;
   - vérifie que le commit du tag appartient à `main` avec
     `git merge-base --is-ancestor "$(git rev-parse HEAD)" refs/remotes/origin/main` et échoue
     explicitement sinon ;
   - vérifie l'intégrité du wrapper Gradle, installe JDK 25, le SDK Android (`android-37.1`,
     build-tools `37.0.0`) sans cache Gradle, exécute les tests moteur et applicatifs, le seuil de
     couverture et `:app:assembleDebug` ;
   - vérifie la signature avec `apksigner verify --verbose --print-certs`, calcule le SHA-256 et
     transmet l'APK et son empreinte comme artefact via `actions/upload-artifact` (épinglé par SHA
     complet). L'action enregistre l'empreinte SHA-256 de l'artefact ;
   - expose `version` et `commit` (SHA du commit vérifié) comme sorties du job.

2. **`publish` — Attester et publier la release GitHub** (`needs: build`, environnement protégé
   `release`, permissions minimales `contents: write`, `attestations: write`, `id-token: write`)
   - télécharge l'artefact avec `actions/download-artifact` (épinglé par SHA complet). L'action
     vérifie l'empreinte de l'artefact et échoue en cas de divergence (`digest-mismatch: error` par
     défaut) ;
   - revérifie via l'API GitHub que le commit issu de `build` appartient toujours à `main`
     (`compare/main...<commit>` dont le statut doit être `behind` ou `identical`) ;
   - revérifie le SHA-256 (`sha256sum -c`) et la signature (`apksigner verify --verbose
     --print-certs`) de l'APK téléchargé ;
   - génère l'attestation de provenance avec `actions/attest-build-provenance` ;
   - crée la release avec `gh release create --verify-tag --prerelease` et des notes en français. Si
     la release existe déjà : un brouillon peut être complété (`gh release upload --clobber` puis
     `gh release edit --draft=false --prerelease`), mais une release **déjà publiée** n'est jamais
     modifiée : le job s'arrête sans remplacer ses fichiers. Le job n'ayant pas de `checkout`,
     l'étape fournit explicitement `GH_TOKEN` et `GH_REPO` à `gh` pour désigner le dépôt cible.

Le job `publish` n'exécute ni compilation ni code du dépôt : il ne manipule que l'artefact et des
outils de GitHub. L'environnement `release` n'autorise que les tags `v*` à y déployer (politique
définie côté dépôt, sans contournement administrateur).

### Vérifier une release

```bash
sha256sum -c initiative-X.Y.Z.apk.sha256
apksigner verify --verbose --print-certs initiative-X.Y.Z.apk
gh attestation verify initiative-X.Y.Z.apk --repo superjojo79/initiative-tactics
```

## Immuabilité et préversions historiques

- **Nouvelles releases** : une fois publiées, leurs fichiers sont immuables lorsque l'option
  d'immuabilité des releases du dépôt est active. Le workflow ne remplace jamais les fichiers d'une
  release publiée ; un brouillon reste complétable avant sa publication.
- **Préversions historiques `v0.1.0` et `v0.2.0`** : elles ont été publiées avant l'activation de
  l'immuabilité et de l'attestation de provenance. L'API GitHub les renvoie avec
  `immutable: false` : elles **restent mutables** et ne seront pas rendues rétroactivement
  immuables. Elles sont conservées comme historique des débuts du projet ; aucune garantie
  d'immuabilité ni d'attestation ne s'y applique, et elles ne doivent pas servir de référence pour
  vérifier la chaîne de publication actuelle.

## Signature actuelle des APK et conséquences

Le module `app` ne définit pas de configuration de signature dédiée : le workflow publie l'APK de
debug, signé avec la clé de debug Android générée automatiquement par chaque exécution d'un runner
CI. Cette clé est **éphémère** : chaque exécution produit un certificat différent, distinct aussi de
celui d'un poste de développement local.

La revue produit #10 des APK publics a établi que :

- `v0.1.0` et `v0.2.0` partagent le même `applicationId` (`io.github.superjojo79.initiative`) et
  suivent bien les `versionCode` 1 puis 2 ;
- leurs certificats de signature sont **distincts** (empreintes abrégées `70c0ba3e…` et
  `e66133e5…`), en schéma de signature **v2 uniquement** ;
- Android refuse donc la mise à jour en place d'un APK par l'autre
  (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`). La seule voie d'installation est la désinstallation
  préalable, qui **efface les données locales** : la campagne (`initiative_campaign.xml` dans les
  `SharedPreferences`) et les préférences (dont `tutorial_done`), sans sauvegarde système puisque
  `allowBackup="false"`.

Tant que la signature n'est pas stabilisée, toute nouvelle préversion publiée par le workflow aura
le même défaut : elle ne pourra pas remplacer en place une version antérieure (ni un build local),
et l'installation propre entraînera la perte de la campagne en cours. Les notes de release le
signalent explicitement.

## Signature stable pour le canal de test (plan)

Objectif : disposer d'une clé de release/test dédiée, stable et secrète, conservée dans les
secrets GitHub, et l'utiliser pour signer à la fois la release et le canal `debug-canary`. Deux APK
successifs d'un même canal, avec un `versionCode` croissant, partagent alors le même certificat et
peuvent se mettre à jour en place en conservant la campagne.

Plan prévu, à mettre en œuvre après décision du mainteneur :

1. **Générer la clé hors ligne** sur une machine de confiance (RSA 3072 ou EC P-256, validité
   longue, schémas de signature v2 et v3). Conserver une sauvegarde chiffrée hors du dépôt : la
   perte de la clé interdit toute mise à jour des installations existantes ; sa fuite permet
   d'usurper l'application.
2. **Stocker les secrets** dans GitHub : keystore encodé en base64, mot de passe du keystore, alias
   de clé et mot de passe de clé (par exemple `ANDROID_KEYSTORE_BASE64`,
   `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`). Le stockage privilégié
   est un secret d'environnement protégé restreint aux tags `v*` (par exemple un environnement
   dédié au job `build`), afin que la clé ne soit accessible que sur les tags autorisés ; le job
   `publish` n'a pas besoin de la clé.
3. **Adapter la signature dans `build`** : déchiffrer le keystore dans `$RUNNER_TEMP` avec des
   permissions restrictives et une suppression systématique en fin de job (piège `trap`), puis
   configurer Gradle pour signer les variantes release et debug-canary à partir des variables
   d'environnement. Sans secret défini, le comportement actuel (APK de debug signé par la clé
   éphémère du runner) doit rester strictement identique ; la signature stable doit être activée
   par une condition explicite, jamais par défaut.
4. **Publier et vérifier l'empreinte du certificat** : après signature, `apksigner verify
   --print-certs` doit correspondre à l'empreinte SHA-256 publique du certificat de la clé stable,
   consignée dans ce document et dans les notes de release (l'empreinte publique n'est pas un
   secret). Le SHA-256 de l'APK et l'attestation de provenance restent joints comme aujourd'hui.
5. **Définir le canal `debug-canary`** : builds de test réguliers signés par la même clé, avec un
   `versionCode` strictement croissant. Deux options à trancher : même `applicationId` (le canal
   canary remplace la release sur l'appareil) ou suffixe d'`applicationId` (cohabitation avec des
   données séparées). Ne jamais régénérer la clé sous le même `applicationId` ; une rotation
   imposerait une nouvelle désinstallation ou passera par la rotation de clé de signature de
   l'App Bundle / Play.
6. **Consigner les résultats** du test de mise à niveau ci-dessous avant toute diffusion plus
   large.

## Test de mise à niveau (bloqué en attente de la clé stable)

**Statut : bloqué par une décision du mainteneur.** Sans clé stable, il est impossible de produire
deux APK successifs portant le même certificat : aucun test de vraie mise à jour entre deux
versions publiées n'est possible aujourd'hui. Aucune clé, aucun secret, aucun tag et aucune release
ne doivent être créés pour ce test sans accord du mainteneur.

Protocole reproductible à exécuter dès que la clé stable est disponible (deux APK successifs `A` et
`B` du même canal, `versionCode` N puis N+1, tous deux issus d'un commit de `main`) :

1. **Contrôler les certificats et les versions** :

   ```bash
   apksigner verify --verbose --print-certs initiative-A.apk
   apksigner verify --verbose --print-certs initiative-B.apk
   ```

   Les deux empreintes SHA-256 de certificat doivent être identiques et correspondre à l'empreinte
   publique consignée. Vérifier aussi que `applicationId` est identique et que le `versionCode` de
   `B` est supérieur à celui de `A`.

2. **Installer la version de départ** sur un appareil ou émulateur API 26 ou plus (idéalement
   tester aussi API 36). Si une préversion historique ou un build local est installé, le désinstaller
   d'abord, sa signature étant différente :

   ```bash
   adb uninstall io.github.superjojo79.initiative
   adb install initiative-A.apk
   ```

3. **Créer une progression de campagne** : lancer l'application, commencer ou avancer la campagne
   (mission, recrutement, achat), terminer le tutoriel si nécessaire, puis fermer l'application
   (`adb shell am force-stop io.github.superjojo79.initiative`). Noter l'état attendu (mission
   courante, crédits, alliages, noyaux, roster, `tutorial_done`).

4. **Mettre à jour en place, sans désinstallation** :

   ```bash
   adb install -r initiative-B.apk
   ```

   Attendu : `Success`. Ne pas utiliser `-d` (rétrogradation). Vérifier la version installée
   (`adb shell dumpsys package io.github.superjojo79.initiative`), relancer l'application et
   contrôler que la campagne, la progression et les préférences sont intactes.

5. **Cas négatifs à consigner** :
   - installation d'une préversion historique (`v0.1.0` ou `v0.2.0`, certificat différent) par-dessus
     `A` ou `B` : refus attendu `INSTALL_FAILED_UPDATE_INCOMPATIBLE` ;
   - installation d'un APK signé par une autre clé (build local, ancienne clé éphémère) : refus
     attendu.
   - installation d'un APK `A` par-dessus `B` (rétrogradation) : refus attendu sans `-d`.

6. **Canal `debug-canary`** : répéter les étapes 1 à 4 entre deux builds canary successifs, puis
   vérifier le comportement entre canary et release selon l'option retenue (remplacement si même
   `applicationId`, cohabitation sinon). Consigner dans la PR ou l'issue de release : date, versions,
   `versionCode`, empreinte du certificat, appareil et API, résultat et état de la campagne observé.

Critère de succès : `adb install -r initiative-B.apk` réussit sans désinstallation, la campagne et
les préférences sont conservées, les certificats des deux APK sont identiques et le `versionCode`
est celui de `B`.

## Décisions à prendre par le mainteneur

- Génération, algorithme, durée de validité et sauvegarde hors ligne de la clé stable.
- Emplacement des secrets (environnement protégé restreint aux tags `v*` recommandé, ou secrets du
  dépôt) et activation de la signature stable dans `build`.
- Définition du canal `debug-canary` : `applicationId` partagé ou suffixé, rythme de publication.
- Sort des préversions historiques `v0.1.0` et `v0.2.0` : les conserver telles quelles (recommandé,
  mutables) ou les retirer ; ne pas les réécrire ni les rendre rétroactivement immuables.
- Politique de migration pour les joueurs ayant une campagne sur une préversion historique
  (avertissement, désinstallation obligatoire, éventuel export/import local de campagne).
- Calendrier : aucune publication signée de façon stable avant la mise en place de la clé et la
  réussite du test de mise à niveau.
- Validation de bout en bout du workflow `release.yml` au prochain tag `v*` autorisé, créé par le
  mainteneur (aucun tag n'est créé par la préparation en PR).
