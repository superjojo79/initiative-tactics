# Gouvernance et revue des modifications sensibles

Ce document décrit le circuit de revue du dépôt, les fichiers considérés comme sensibles et
la procédure pour activer une approbation indépendante le jour où un deuxième relecteur autorisé
sera confirmé. Il répond à l'issue #8 de l'audit de sécurité.

## 1. État actuel (vérifié sur le dépôt)

- **Branche `main`** : ruleset actif « Protection de main », sans aucun acteur exempté :
  pull request obligatoire, quatre contrôles requis (« Moteur, tests, lint et APK de debug »,
  « Analyse (java-kotlin) », « Analyse (actions) », « Revue des dépendances »), résolution des
  fils de discussion, suppression et réécriture d'historique interdites, analyse Code scanning
  bloquante au niveau haute sévérité ou plus.
- **Approbation indépendante** : `required_approving_review_count = 0`, `require_code_owner_review = false`.
  Aucune approbation n'est exigée aujourd'hui.
- **Tags `v*`** : ruleset « Protection des tags de release » (suppression, déplacement et mise à jour
  interdits). L'environnement `release` n'accepte que les tags `v*`.
- **Collaborateurs** : un seul mainteneur (`superjojo79`). Aucun autre relecteur autorisé n'est
  identifié à ce jour.

## 2. Pourquoi l'approbation obligatoire n'est pas activée

Avec un seul mainteneur, exiger une approbation d'un tiers bloquerait toutes les pull requests,
y compris celles du mainteneur lui-même, et pousserait à contourner la règle (ajout d'un acteur
exempté ou fusion sans revue). Le dépôt reste protégé par les quatre contrôles automatiques, qui
sont obligatoires pour tout le monde, et par l'impossibilité de pousser directement sur `main`.

L'approbation indépendante sera activée dès qu'un deuxième relecteur autorisé aura été confirmé
par le mainteneur (voir §5). Scorecard relève l'absence de revue (check `Code-Review`) : ce constat
est assumé et documenté tant que le dépôt n'a qu'un mainteneur.

## 3. Propriétaires des fichiers sensibles

Le fichier [`.github/CODEOWNERS`](../.github/CODEOWNERS) déclare les propriétaires proposés.
Tant que le ruleset n'exige ni revue des propriétaires de code ni approbation, il sert de
documentation et de demande de relecture automatique sur les pull requests concernées.

| Périmètre | Fichiers | Propriétaire | Pourquoi |
| --- | --- | --- | --- |
| Workflows CI/CD | `.github/workflows/**`, `.github/actions/**` | `@superjojo79` | Exécutent du code avec le jeton du dépôt et les permissions des jobs |
| Dépendances | `gradle/libs.versions.toml`, `gradle/wrapper/**`, `gradlew`, `gradlew.bat`, `.github/dependabot.yml` | `@superjojo79` | Chaîne d'approvisionnement, wrapper Gradle, actions épinglées |
| Release | `docs/RELEASE.md`, `SECURITY.md` | `@superjojo79` | Publication, signature, attestations, canal de signalement privé |
| Gouvernance | `docs/GOUVERNANCE.md`, `.github/CODEOWNERS` | `@superjojo79` | Circuit de revue et protections du dépôt |

Le code de jeu (`app/`, `engine/`, `docs/GDD.md`, `docs/ARCHITECTURE.md`) suit le circuit normal
de pull request avec contrôles, sans propriétaire distinct.

## 4. Circuit de revue

1. Toute modification passe par une branche dédiée et une pull request vers `main` ; aucun push
   direct, aucun acteur exempté du ruleset.
2. Les quatre contrôles requis doivent être verts sur le même état de la pull request ; les fils
   de discussion doivent être résolus.
3. Les modifications touchant un périmètre sensible demandent la relecture d'un propriétaire
   distinct de l'auteur dès qu'un tel relecteur existe. Les approbations devenues obsolètes après
   un nouveau push sont invalidées automatiquement (`dismiss_stale_reviews_on_push`).
4. Les releases ne partent que d'un tag `v*` protégé, via l'environnement `release` ; le workflow
   vérifie que le commit du tag appartient à `main` avant toute publication.
5. Les secrets et clés de signature ne sont jamais commités ; ils vivent dans les secrets GitHub
   et leur création ou rotation reste une décision du mainteneur.

## 5. Activer l'approbation indépendante (procédure)

Prérequis : un deuxième relecteur autorisé est confirmé par le mainteneur (personne de confiance
ayant accepté ce rôle, avec accès en écriture ou en lecture au dépôt selon la politique choisie).

1. Inviter le relecteur comme collaborateur (`write` ou `triage` selon le niveau d'accès retenu).
2. L'ajouter dans `.github/CODEOWNERS` sur les périmètres du §3.
3. Mettre à jour le ruleset « Protection de main » :
   - `required_approving_review_count = 1` ;
   - `require_code_owner_review = true` ;
   - `dismiss_stale_reviews_on_push = true` (déjà actif) ;
   - `require_last_push_approval = true` si le relecteur n'est pas l'auteur du dernier push.
4. Vérifier avec une pull request de test (voir §6) que la fusion reste bloquée sans approbation
   du relecteur, puis fusionner une fois l'approbation obtenue.
5. Mettre à jour ce document et l'issue #8 pour refléter l'activation.

Tant que ces prérequis ne sont pas réunis, ne pas activer `require_code_owner_review` ni
d'approbation obligatoire, et ne pas ajouter d'acteur exempté au ruleset.

## 6. Vérification par une pull request de test

Sans contournement du ruleset :

1. Créer une branche de test à partir de `main` avec une modification triviale (par exemple un
   commentaire dans ce document) et ouvrir une pull request.
2. Constater que la fusion est bloquée tant que les quatre contrôles ne sont pas verts
   (`mergeStateStatus` = `BLOCKED`), et qu'un push direct sur `main` est refusé.
3. Une fois les contrôles verts, constater que la fusion redevient possible (`CLEAN`) puis fermer
   la pull request de test sans la fusionner.

La pull request de documentation de ce fichier a servi de première vérification du parcours :
fusion bloquée pendant l'exécution des contrôles, puis autorisée une fois les quatre contrôles verts.

## 7. Suivi

- Issue de suivi : #8 (« Gouvernance : préparer la revue indépendante des modifications sensibles »).
- Audit parent : #3 (« Audit de sécurité : suivi du durcissement du dépôt et de l'application »).
- Décision restante : identification d'un deuxième relecteur autorisé (mainteneur).
