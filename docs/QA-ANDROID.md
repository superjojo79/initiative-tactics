# QA Android — parcours de fumée instrumenté

Ce document décrit le socle `app/src/androidTest/**` introduit pour l'issue #15 (« QA Android :
automatiser le parcours de fumée instrumenté »), enrichi avec les sémantiques d'accessibilité de
#12 et la reprise de bataille / rétention des sauvegardes de #13, les commandes pour l'exécuter
localement sur un émulateur dédié, les résultats obtenus et les procédures restantes (#4/#19 mise
à jour d'APK entre deux versions du même canal, conditionnée à la clé de signature stable décrite
dans `docs/RELEASE.md`).

Le parcours de fumée utilise **JUnit4** et `androidx.compose.ui:ui-test-junit4` (via la Compose BOM
`2026.12.00`, qui aligne `ui-test-junit4` sur `1.13.1`). Les tests unitaires de l'application
restent en JUnit Jupiter (JUnit 6) et ne sont pas modifiés. Le runner instrumenté configuré dans
`app/build.gradle.kts` est `androidx.test.runner.AndroidJUnitRunner`, avec les dépendances
`androidx.test.ext:junit:1.3.0`, `androidx.test:runner:1.7.0` et `androidx.test:core:1.7.0`
(alignées sur la fusion de #12). Après rebasage sur `main`, il n'existe qu'une seule définition de
ces versions dans `gradle/libs.versions.toml`.

## Fichiers ajoutés et modifiés

| Fichier | Rôle |
| --- | --- |
| `app/src/androidTest/kotlin/io/github/superjojo79/initiative/ParcoursFumeeTest.kt` | 4 scénarios de fumée sur l'activité réelle (`MainActivity` + `AppViewModel`), via le panneau accessible et un test tactile de non-régression |
| `app/src/androidTest/kotlin/io/github/superjojo79/initiative/AccessibiliteParcoursTest.kt` | Scénario d'accessibilité de bout en bout (#12) : panneau accessible, résumé de carte, fenêtre de réaction taguée |
| `app/src/androidTest/kotlin/io/github/superjojo79/initiative/PetitEcranGrandTexteTest.kt` | Essai petite taille d'écran / grand texte (320 × 480 dp, `fontScale = 2`), étendu à la bataille |
| `app/src/androidTest/kotlin/io/github/superjojo79/initiative/RepriseEtRetentionTest.kt` | 4 scénarios de reprise de bataille (#13), de garde contre une double récompense au redémarrage et de rétention d'une sauvegarde campagne v1 |
| `app/src/androidTest/kotlin/io/github/superjojo79/initiative/ParcoursQaSupport.kt` | Utilitaires partagés : attentes texte/tag/état, géométrie de la carte, appui sur un hexagone, clés `battle_checkpoint_v1` et `last_rewarded_attempt` |
| `app/src/androidTest/kotlin/io/github/superjojo79/initiative/accessibility/AccessibilitySemanticsTest.kt` | Tests de sémantique Compose de #12 (préexistant, non supprimé ; attente du tour joueur en escarmouche stabilisée pour décliner une éventuelle fenêtre de réaction) |
| `docs/QA-ANDROID.md` | Ce document |

Modifications de configuration associées : `app/build.gradle.kts` (runner instrumenté,
dépendances `androidTestImplementation` et `ui-test-manifest` en `debugImplementation`) et
`gradle/libs.versions.toml` (versions et bibliothèques de test). Aucun comportement de jeu n'a été
modifié.

## Inventaire des scénarios

### `ParcoursFumeeTest` — 4 tests

1. **`accueil_tutoriel_ouverture_puis_fermeture`**
   - Accueil d'une installation neuve : titre `INITIATIVE`, cartes `Tutoriel interactif`,
     `Campagne`, `Escarmouche`.
   - Ouverture du tutoriel : `Tutoriel · étape 1/8`, `Bienvenue dans Initiative`, étape
     `TutorialStep.INTRO` dans le ViewModel.
   - `Passer le tutoriel` masque le coach sans quitter la bataille (`dismissed == true`, bouton
     `Journal` présent).
   - `Menu` → `Quitter le tutoriel ?` → `Abandonner` : retour à l'accueil, préférences
     `campaign_json_v1` absentes et `tutorial_done == false`.
2. **`tutoriel_parcours_complet_deplacement_attaque_reaction_et_sortie`**
   - Étape 1 → 2 (`Activez une unité`).
   - Sélection du Légionnaire via le panneau de sélection accessible (#12) : bouton
     `open_accessible_panel` → panneau `accessible_panel`, titre de section
     `Unités à activer (3)`, choix `accessible_unit_1` (rôle RadioButton, état `selected`
     vérifié avant/après le clic), libellé `Activer Légionnaire…`.
   - Étape 3 (`Déplacez-vous`) : clic sur la destination `accessible_destination_<q>_<r>` du
     scénario déterministe ; le panneau se ferme, la position change et `PA == 1`.
   - Étape 4 (`Attaquez une cible`) : clic sur la cible ennemie `accessible_attack_<q>_<r>`,
     dialogue `Confirmer l'attaque` dans le panneau, `accessible_confirm_cancel` (retour aux
     choix), puis nouvelle sélection et `accessible_confirm_ok`.
   - L'IA résout sa réaction, le coach s'arrête à l'étape 6 (`Le tour adverse`) ; les PV de la
     cible ont baissé.
   - `Continuer` libère l'IA : fenêtre de réaction `reaction_window` avec `Ne rien faire`
     (`reaction_decline`) et les options taguées `reaction_option_0` à `reaction_option_2`
     (`Tir de garde`) ; clic sur la première.
   - La réserve de réactions du joueur passe de 3 à 2 (`Vos réactions 2/<capacité>`), l'IA termine
     son tour, le coach affiche l'étape 7 (`Le terrain et les éléments`).
   - Étape 8 (`À vous de jouer`) puis `Compris` : le coach est fermé (`FREE_PLAY`).
   - Sortie par `Menu` → `Quitter le tutoriel ?` → `Abandonner` : retour à l'accueil sans création
     de campagne (`campaign_json_v1` null, `tutorial_done == false`, `hasSave == false`).
3. **`escarmouche_deplacement_puis_campagne_inchangee`**
   - Préparation d'une campagne neuve encodée par `CampaignIo.encode(CampaignRules.newCampaign())`
     dans `initiative_campaign` / `campaign_json_v1`, avec `tutorial_done = true`.
   - Accueil : `Continuer la campagne`, `Crédits <n>`, `Mission suivante : <titre>`,
     `Rejouer le tutoriel`.
   - `Escarmouche` → difficulté `Recrue` → `Lancer l'escarmouche`.
   - Attente dynamique du tour du joueur (voir « Déterminisme » ci-dessous) : chaque fenêtre de
     réaction joueur éventuelle est vérifiée puis déclinée via `Ne rien faire`.
   - Sélection de la première unité joueur non activée et déplacement vers la première destination
     accessible (`sortedForAccessibility`, ordre de lecture), tous deux via les tags du panneau
     accessible (`accessible_unit_<id>`, `accessible_destination_<q>_<r>`) ; vérification de la
     position et du panneau `Unité active`.
   - Sortie par `Menu` → `Quitter la bataille ?` → `Abandonner`.
   - Vérification que la campagne est strictement inchangée : même chaîne JSON dans les
     préférences, `tutorial_done` toujours vrai, `vm.campaign == campagneInitiale`,
     `vm.hasSave`, pastilles `Crédits` et `Mission suivante` identiques, `Rejouer le tutoriel`
     toujours présent.
4. **`carte_tagguee_accepte_un_appui_geometrique_pour_le_deplacement`**
   - Non-régression du chemin tactile de la carte : tutoriel → étape 2 → sélection du Légionnaire
     via la tuile `battle_unit_tile_<id>` du panneau inférieur.
   - La carte porte le tag `battle_map` et son résumé sémantique contient
     `Carte de bataille hexagonale.` et `Panneau accessible`.
   - Un appui réel est injecté sur une case de `vm.highlights.reachable` via `HexLayout` et
     `performTouchInput`, puis le test vérifie le déplacement et le passage à l'étape 4
     (`Attaquez une cible`).

### `AccessibiliteParcoursTest` — 1 test

- **`tutoriel_jouable_via_le_panneau_accessible_et_la_fenetre_de_reaction`** : parcours
  d'accessibilité de bout en bout sur l'activité réelle, sans aucun appui géométrique.
  - Vérifie le résumé sémantique de `battle_map` : `Carte de bataille hexagonale.`, `Manche 1.`,
    `Tour du joueur.`, `3 unités à activer.`, `Panneau accessible`.
  - Ouvre le panneau via `open_accessible_panel`, vérifie `accessible_unit_1` non sélectionné puis
    sélectionné, la section `Destinations accessibles`, puis se déplace via
    `accessible_destination_<q>_<r>`.
  - Ouvre le panneau pour attaquer via `accessible_attack_<q>_<r>` et `accessible_confirm_ok`.
  - Attend l'étape 6, puis la fenêtre de réaction taguée `reaction_window` avec
    `reaction_decline`, `reaction_option_0` (`Tir de garde`), `reaction_option_1`,
    `reaction_option_2` ; choisit la première option et vérifie la réserve de réactions à 2.
  - Sort par `Menu` → `Abandonner` et vérifie l'absence de campagne créée et de panneau résiduel.

### `AccessibilitySemanticsTest` (#12) — 5 tests

Fichier préexistant du chantier #12 (package
`io.github.superjojo79.initiative.accessibility`), conservé et exécuté dans le passage complet :

- `escarmouche_expose_factions_et_difficulte_selectionnees` : rôles RadioButton et états
  sélectionnés des factions et difficultés.
- `campagne_expose_onglets_selectionnes` : rôles Tab et sélection des onglets de campagne.
- `fenetre_de_reaction_expose_options_et_refus` : options activées/désactivées et refus.
- `tutoriel_selection_deplacement_attaque_et_journal_accessibles` : résumé de carte, panneau
  accessible, confirmation d'attaque et bouton journal.
- `escarmouche_choix_unite_destination_via_panneau_accessible` : panneau accessible en
  escarmouche. L'attente du tour joueur a été stabilisée dans ce chantier : si le tour initial de
  l'IA ouvre une fenêtre de réaction joueur, le test la décline (`reaction_decline`) au lieu
  d'attendre indéfiniment un état qui ne peut pas survenir tant que la décision est en attente.

### `RepriseEtRetentionTest` (#13 et rétention) — 4 tests

Les tests ferment l'activité (`ActivityScenario.close()`) puis relancent `MainActivity` sur les
mêmes `SharedPreferences` : le `ViewModel` est recréé et l'état est relu depuis
`battle_checkpoint_v1`, ce qui simule une mort du processus dans le processus d'instrumentation.
Aucun abandon n'est utilisé pour fermer la bataille (l'abandon supprime volontairement le
checkpoint).

1. **`campagne_deplacement_puis_relance_propose_la_reprise_et_restitue_l_etat`**
   - Installation neuve → `Campagne` → première mission `Avant-poste silencieux` →
     `Lancer la mission` : la campagne est persistée et le checkpoint initial est écrit.
   - Action réelle via le panneau accessible : `open_accessible_panel`, sélection de la première
     unité joueur par identifiant (`accessible_unit_<id>`), vérification `selected`, choix de la
     destination déterministe (`accessible_destination_<q>_<r>`, ordre `q`/`r`), déplacement
     vérifié et panneau refermé.
   - Attente de la confirmation d'écriture du checkpoint (les écritures utilisent `commit()`),
     capture de l'état `BattleState` attendu, puis fermeture de l'activité.
   - Relance : l'accueil affiche la carte `Bataille en cours`, la mission, le détail
     `Manche N` (ou `Manche N — réaction attendue`), `Reprendre la bataille` et
     `Abandonner la bataille` ; `pendingResume` correspond à la manche et à l'état capturés.
   - `Reprendre la bataille` : l'état restitué est exactement égal à l'état sauvegardé (manche,
     côté actif, unité active, unités), la bannière `Bataille reprise : manche N.` apparaît, la
     campagne JSON est inchangée et le checkpoint toujours présent.
2. **`campagne_fenetre_de_reaction_puis_relance_restaure_les_options`**
   - Lancement de la même mission ; pour atteindre une fenêtre de réaction du joueur de façon
     déterministe, le test applique des fins d'activation via l'API publique du ViewModel
     (`performPlayerAction(Action.EndActivation(...))`, même principe que `BattleResumeTest`) en
     laissant l'IA réelle jouer de façon asynchrone, jusqu'à `pending.side == PLAYER` (au plus 24
     itérations).
   - Vérifie que `reactionOptions` n'est pas vide, attend l'écriture du checkpoint par la
     dernière salve IA, ferme l'activité puis relance.
   - L'accueil affiche `Manche N — réaction attendue` et `pendingResume.awaitingReaction == true`.
   - Après `Reprendre la bataille` : égalité exacte de `BattleState` et de `reactionOptions`,
     bannière de reprise, fenêtre `reaction_window` avec `Fenêtre de réaction`, toutes les
     options `reaction_option_<index>` et `reaction_decline` (`Ne rien faire`, activée) ; le clic
     sur `reaction_decline` referme la fenêtre et rend la main (`pending == null`, IA terminée).
3. **`checkpoint_deja_recompense_ecarte_sans_seconde_recompense_au_redemarrage`**
   - Prépare une campagne neuve encodée, `tutorial_done = true`, un checkpoint
     `BattleCheckpoint` valide (`attemptId = "tentative-qa-deja-recompensee"`, mission
     `m01_avant_poste`) et `last_rewarded_attempt` portant le même identifiant : situation d'un
     ancien checkpoint resté sur disque après une récompense déjà appliquée.
   - Au lancement : bannière d'avertissement
     `Récompense déjà appliquée pour cette bataille : la reprise n'est plus proposée.`, aucune
     carte `Bataille en cours`, aucun bouton `Reprendre la bataille`, aucun `storageError`,
     `Continuer la campagne` toujours proposé.
   - La campagne JSON est inchangée octet pour octet, `tutorial_done` reste vrai, le checkpoint
     est retiré, `last_rewarded_attempt` est conservé.
   - Seconde relance : aucune reprise, aucun avertissement, aucune erreur, campagne inchangée.
4. **`campagne_v1_et_tutoriel_termine_conserves_au_lancement_sans_erreur`**
   - Écrit une campagne au format `campaign_json_v1` (`CampaignRules.newCampaign().copy(credits =
     321, alloys = 42, cores = 7)`) et `tutorial_done = true`, sans checkpoint, comme une
     installation antérieure (#7).
   - Au lancement : `Continuer la campagne`, `Crédits 321`, `Mission suivante : …`,
     `Rejouer le tutoriel`, absence de `Bataille en cours` et de `Tutoriel interactif`, aucun
     `storageError`, `resumeNotice` ni `pendingResume`.
   - La chaîne JSON de campagne est conservée octet pour octet, `tutorial_done` reste vrai et
     aucun checkpoint n'est créé.
   - Seconde relance : `vm.campaign` décodée est égale à la campagne initiale, le drapeau
     tutoriel est conservé et le stockage reste inchangé.

### `PetitEcranGrandTexteTest` — 1 test

- **`accueil_escarmouche_et_tutoriel_accessibles_en_petit_ecran_et_grand_texte`** : l'application
  est rendue dans une zone de 320 × 480 dp avec `LocalDensity` à `fontScale = 2,0`.
  - Accueil : titre présent, `Escarmouche` atteignable au défilement, écran de configuration
    (`Recrue`, `Lancer l'escarmouche`, `‹ Retour`), ouverture du tutoriel (`Tutoriel · étape 1/8`,
    `Continuer`, `Passer le tutoriel`).
  - Extension bataille : `Continuer` mène à l'étape 2 (`Activez une unité`). À cette taille, coach
    affiché, le panneau inférieur de bataille n'occupe plus assez de hauteur pour que le bouton
    `open_accessible_panel` soit affiché ; le test ferme donc le coach via `Passer le tutoriel`
    (parcours utilisateur normal) puis vérifie que le panneau inférieur `open_accessible_panel`
    redevient affichable, ouvre `accessible_panel`, sélectionne le Légionnaire et joue un
    déplacement via `accessible_destination_<q>_<r>` jusqu'à `Unité active`.
  - Limite associée documentée ci-dessous : la cohabitation coach + panneau inférieur en
    320 × 480 dp / texte ×2 n'est pas rendue utilisable simultanément ; ce point de mise en page
    n'est pas corrigé dans #15 (aucun changement de comportement de jeu).

## Déterminisme et sémantique

- **Tutoriel = scénario déterministe de référence.** Le tutoriel utilise la première mission du
  catalogue, le trio de départ (Légionnaire, Sapeur, Éclaireur) et une IA `RECRUIT`. Le parcours
  déterministe (déplacement vers la case `(-1, 4)` choisie par ordre `q` puis `r`, attaque de
  l'unité ennemie en `(4, 4)`, puis fenêtre de réaction `Tir de garde` après `Continuer`) est
  conservé ; les sélections passent désormais par les tags du panneau accessible (#12). La
  destination est choisie dans le même ordre `q`/`r` qu'avant #12 pour retrouver exactement le
  scénario scripté (l'ordre de lecture du panneau `sortedForAccessibility` classe par ligne puis
  colonne et mène à une autre case) ; `AccessibilitySemanticsTest` exerce par ailleurs le premier
  choix dans l'ordre de lecture accessible.
- **Escarmouche = graine aléatoire non saisissable.** L'écran `SkirmishScreen` expose un bouton
  `Régénérer` mais aucun champ de saisie de graine ; la graine est tirée par l'application. Selon
  la graine, le joueur ou l'IA commence, et une fenêtre de réaction peut s'ouvrir. Les tests ne
  présupposent donc ni l'ordre de tour ni la présence d'une réaction : ils attendent que la main
  revienne au joueur (en déclinant toute fenêtre de réaction joueur via `Ne rien faire` ou
  `reaction_decline`) puis choisissent unité et destination à partir de l'état exposé par
  `AppViewModel`.
- **Sémantique de la carte et panneau accessible (#12).** `HexMapView` reste un `Canvas` sans
  sémantique par case, mais il porte le tag `battle_map` et un résumé `contentDescription` complet
  (`battleMapSummary` : manche, tour, unités à activer, destinations, cibles, mention du panneau
  accessible). Le panneau `AccessibleBattlePanel` expose des tags stables :
  - `accessible_panel`, titre `Panneau accessible`, `accessible_close` ;
  - `accessible_unit_<id>` (RadioButton sélectionnable, libellé `Activer … — PV … · PA …`) ;
  - `accessible_destination_<q>_<r>`, `accessible_attack_<q>_<r>`,
    `accessible_ability_target_<q>_<r>`, `accessible_interact_<q>_<r>`,
    `accessible_interact_button`, `accessible_cancel_targeting`, `accessible_end_activation` ;
  - confirmation intégrée : `accessible_confirm_cancel`, `accessible_confirm_ok` ;
  - fenêtre de réaction : `reaction_window`, `reaction_option_<index>`, `reaction_decline`.
  Le panneau accessible est le chemin principal des scénarios. Le test tactile géométrique est
  conservé pour la non-régression : `ParcoursQaSupport` retrouve le `Canvas` par son tag
  `battle_map`, recalcule la géométrie avec `HexLayout.fit(...)`, applique pan/zoom du ViewModel,
  filtre les cases hors cadre ou sous les boutons de zoom, puis injecte un appui réel. Aucun
  comportement de jeu n'est modifié.
- **Reprise et rétention (#13).** Le checkpoint `battle_checkpoint_v1` est un JSON versionné
  (`BattleCheckpoint` : `attemptId`, `missionId`, difficulté, escouade, journal d'actions) écrit
  après chaque action joueur et chaque salve IA ; les écritures passent par `SharedPreferences`
  en `commit()` synchrone. Les tests de reprise attendent explicitement que la chaîne du
  checkpoint change après l'action ou la salve IA (l'indicateur `aiThinking` est abaissé avant
  l'écriture du checkpoint), puis ferment l'activité et en relancent une nouvelle sur les mêmes
  préférences. La campagne reste `campaign_json_v1` et `tutorial_done` reste un booléen.
- **Attentes.** Aucune attente de durée arbitraire : `waitUntil` (délai maximal 30 s) et
  `waitForIdle` implicite de Compose sont utilisés pour attendre les transitions d'interface ou
  d'état. Les attentes par tag (`attendreTag`, `attendreAbsenceTag`) complètent les attentes par
  texte et par état du ViewModel.

## Commandes exactes (Windows / PowerShell 5.1)

Variables utilisées ci-dessous :

```powershell
$sdk = "$env:LOCALAPPDATA\Android\Sdk"
$adb = "$sdk\platform-tools\adb.exe"
$avdmanager = "$sdk\cmdline-tools\latest\bin\avdmanager.bat"
$emulator = "$sdk\emulator\emulator.exe"
```

### Créer l'AVD dédié (une fois)

```powershell
'no' | & $avdmanager create avd -n initiative-qa -k "system-images;android-36;google_apis;x86_64" -d pixel_7 --force
```

### Démarrer l'émulateur sur un port dédié

Le port `5570` est utilisé pour ce chantier ; ne jamais utiliser, tuer ou fermer les émulateurs
`emulator-5556` et `emulator-5558` (autres tâches). Démarrer l'émulateur en processus détaché :

```powershell
Invoke-CimMethod -ClassName Win32_Process -MethodName Create -Arguments @{
  CommandLine = 'cmd /c "' + $emulator + '" -avd initiative-qa -port 5570 -no-snapshot -no-audio -no-boot-anim > emulator-5570.log 2>&1'
  CurrentDirectory = (Get-Location).Path
}
& $adb -s emulator-5570 wait-for-device
& $adb -s emulator-5570 shell getprop sys.boot_completed   # attendre "1"
```

### Exécuter les tests instrumentés

```powershell
# Tous les tests instrumentés sur l'émulateur dédié uniquement (toutes classes)
cmd /c "set ANDROID_SERIAL=emulator-5570&& gradlew.bat :app:connectedDebugAndroidTest --console=plain --max-workers=2 2>&1"

# Une seule classe
cmd /c "set ANDROID_SERIAL=emulator-5570&& gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=io.github.superjojo79.initiative.ParcoursFumeeTest --console=plain --max-workers=2 2>&1"
cmd /c "set ANDROID_SERIAL=emulator-5570&& gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=io.github.superjojo79.initiative.AccessibiliteParcoursTest --console=plain --max-workers=2 2>&1"
cmd /c "set ANDROID_SERIAL=emulator-5570&& gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=io.github.superjojo79.initiative.PetitEcranGrandTexteTest --console=plain --max-workers=2 2>&1"
cmd /c "set ANDROID_SERIAL=emulator-5570&& gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=io.github.superjojo79.initiative.accessibility.AccessibilitySemanticsTest --console=plain --max-workers=2 2>&1"
cmd /c "set ANDROID_SERIAL=emulator-5570&& gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=io.github.superjojo79.initiative.RepriseEtRetentionTest --console=plain --max-workers=2 2>&1"

# Vérifications de non-régression (sans émulateur)
cmd /c "gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug --console=plain --max-workers=2 2>&1"
```

Le rapport HTML est écrit dans `app/build/reports/androidTests/connected/debug/index.html` et le
résultat XML dans `app/build/outputs/androidTest-results/connected/debug/TEST-initiative-qa(AVD) - 16.xml`.

## Résultats des exécutions locales

Troisième campagne locale du **1er janvier 2027** (heure locale Europe/Brussels ; horodatage UTC
dans le rapport XML : `2027-01-01T02:15:07` pour le passage complet final après intégration de
#12, #19 et #13, commit de base `033782f`).

- **Environnement** : AVD `initiative-qa`, API 36 (`android-36`, image `google_apis`, `x86_64`,
  profil `pixel_7`), Android 16, port `emulator-5570`, accélération WHPX active.
- **Outils** : AGP 9.5.3, Gradle 9.9.4, Kotlin 2.4.21, Compose BOM 2026.12.00
  (`ui-test-junit4` 1.13.1), `androidx.test.ext:junit` 1.3.0, `androidx.test:runner` 1.7.0,
  `androidx.test:core` 1.7.0.
- **Compilation** : `:app:assembleDebugAndroidTest` → `BUILD SUCCESSFUL` (avertissements de
  dépréciation `createEmptyComposeRule`/`createComposeRule` uniquement, aucune erreur).
- **Exécution des tests instrumentés (réellement exécutés sur l'émulateur)** : passage complet
  `:app:connectedDebugAndroidTest` → **15 tests réussis, 0 échec, 0 erreur, 0 ignoré**
  (`BUILD SUCCESSFUL in 2m 22s`), soit les 15 tests des cinq classes :
  - `ParcoursFumeeTest` (4 tests) : **4 réussis** (`tutoriel_parcours_complet…` 10,52 s,
    `accueil_tutoriel…` 5,38 s, `carte_tagguee…` 3,32 s,
    `escarmouche_deplacement_puis_campagne_inchangee` 7,41 s ; total 26,62 s).
  - `AccessibiliteParcoursTest` (1 test) : **1 réussi** (27,10 s).
  - `PetitEcranGrandTexteTest` (1 test) : **1 réussi** (6,04 s).
  - `RepriseEtRetentionTest` (4 tests) : **4 réussis**
    (`campagne_fenetre_de_reaction_puis_relance_restaure_les_options` 10,87 s,
    `checkpoint_deja_recompense_ecarte_sans_seconde_recompense_au_redemarrage` 8,72 s,
    `campagne_deplacement_puis_relance_propose_la_reprise_et_restitue_l_etat` 10,65 s,
    `campagne_v1_et_tutoriel_termine_conserves_au_lancement_sans_erreur` 6,40 s ; total 36,64 s).
  - `AccessibilitySemanticsTest` (5 tests) : **5 réussis** (total 25,28 s).
  - Remarque : la sortie Gradle a journalisé un `TimeoutException` ddmlib de lecture des
    propriétés de `emulator-5558` (autre AVD, non utilisé et non modifié) pendant la tâche
    `connectedDebugAndroidTest` ; l'exécution sur `emulator-5570` s'est terminée avec succès.
- **Non-régression** : `:app:testDebugUnitTest :app:lintDebug :app:assembleDebug` →
  `BUILD SUCCESSFUL` (1 min 1 s). Les 91 tests unitaires JUnit Jupiter de `:app` passent
  (`AccessibleBattleTest` 7, `AppStateTest` 5, `AppStorageTest` 7, `BattleLogFormatterTest` 11,
  `BattleLogicTest` 15, `BattleResumeTest` 8 issu de #13, `HexLayoutTest` 9,
  `TutorialFlowTest` 19, `TutorialHighlightsTest` 10). Aucun test unitaire existant n'a été
  modifié par ce chantier.

### Campagnes précédentes (même jour, avant fusion de #13)

- **Deuxième campagne** (après intégration de #12, horodatage UTC `2027-01-01T02:08:08`) :
  11 tests instrumentés réussis (total 1 min 9 s) — `ParcoursFumeeTest` 4,
  `AccessibiliteParcoursTest` 1, `PetitEcranGrandTexteTest` 1, `AccessibilitySemanticsTest` 5 ;
  83 tests unitaires ; lint et APK verts.
- **Première campagne** (avant fusion de #12, horodatage UTC `2027-01-01T01:43:52`) :
  4 tests instrumentés (3 `ParcoursFumeeTest`, 1 `PetitEcranGrandTexteTest`) réussis sur le même
  AVD ; 69 tests unitaires ; lint et APK verts.

## Ce qui relève de l'émulateur, de la lecture de code ou des tests unitaires

| Aspect | Vérifié par |
| --- | --- |
| Lancement réel de `MainActivity`, navigation Compose, dialogues, coach, persistance `SharedPreferences` | Tests instrumentés sur émulateur |
| Sémantique du panneau accessible, résumé de la carte, rôles/états sélectionnés, fenêtre de réaction taguée | Tests instrumentés sur émulateur (`AccessibilitySemanticsTest`, `AccessibiliteParcoursTest`, `ParcoursFumeeTest`) |
| Appuis réels sur la carte hexagonale (chemin tactile de non-régression), réactions, déroulement du tour | Tests instrumentés sur émulateur |
| Accessibilité au défilement en 320 × 480 dp et `fontScale = 2`, y compris l'entrée dans la bataille via le panneau accessible | Test instrumenté sur émulateur (`PetitEcranGrandTexteTest`) |
| Écriture et relecture du checkpoint `battle_checkpoint_v1`, carte d'accueil `Bataille en cours`, reprise exacte de l'état et des options de réaction après fermeture/relance de l'activité | Tests instrumentés sur émulateur (`RepriseEtRetentionTest`) |
| Refus explicite d'une reprise déjà récompensée (`last_rewarded_attempt`) et conservation de la campagne v1 + `tutorial_done` au lancement | Tests instrumentés sur émulateur (`RepriseEtRetentionTest`) |
| Idempotence complète de la récompense (double clôture de bataille, commit atomique campagne + suppression checkpoint + `last_rewarded_attempt`), encodage/décodage et limites d'un checkpoint illisible ou d'une version inconnue | Tests unitaires JUnit Jupiter (`BattleResumeTest` de #13 dans `:app:testDebugUnitTest`, `BattleCheckpointIoTest` dans `:engine:test`) et lecture du code (`AppViewModel`, `BattleCheckpointIo`) |
| Règles de bataille, tutoriel, encodage campagne, formatage du journal | Tests unitaires JUnit Jupiter existants (`:app:testDebugUnitTest`, `:engine:test`) |
| Choix de la géométrie `HexLayout.fit` et lecture de `mapPanX/mapZoom`, tirage aléatoire de la graine d'escarmouche, absence de saisie de graine | Lecture du code source (`HexMap.kt`, `HexLayout.kt`, `SkirmishScreen.kt`, `AppViewModel.kt`) |
| Mort réelle du processus par l'hôte (`adb shell am force-stop`) et mise à jour d'APK par `adb install -r` entre deux versions du même canal | Non exécutés ici : procédures documentées ci-dessous (relance d'activité pour #13 ; clé de signature stable requise pour #4/#19) |
| Qualité visuelle, contraste, TalkBack réel avec service d'accessibilité activé | Non couverts ici (voir Limites) |

## Limites connues

- **Petit écran / grand texte avec coach visible** : à 320 × 480 dp et `fontScale = 2`, la barre
  supérieure et le coach occupent l'essentiel de la hauteur ; le panneau inférieur de bataille
  n'est plus affiché, donc `open_accessible_panel` n'est pas atteignable tant que le coach reste
  ouvert. Le test vérifie l'étape 2 puis ferme le coach (`Passer le tutoriel`) pour tester la
  bataille. Ce défaut de mise en page préexiste à #15 et n'a pas été corrigé ici (aucun changement
  de comportement de jeu).
- **Graine d'escarmouche non contrôlable par l'interface** : aucun champ ne permet de fixer la
  graine ; les tests d'escarmouche s'adaptent dynamiquement à l'ordre de tour et aux fenêtres de
  réaction. Pour un scénario strictement reproductible, utiliser le tutoriel ou exposer plus tard
  une graine via un canal de test (#4).
- **Fenêtre de réaction en escarmouche** : elle n'est pas garantie pour toutes les graines ; le
  tutoriel est le scénario où elle est déterministe (`Tir de garde`). En escarmouche, les tests la
  déclinent si elle survient, sans l'exiger.
- **Carte sans sémantique par case** : le `Canvas` expose seulement le tag `battle_map` et son
  résumé. Les sélections passent par le panneau accessible ; le test tactile géométrique de
  non-régression dépend de `HexLayout` et de l'état pan/zoom du ViewModel. Toute évolution de
  `HexMapView`, des tags du panneau accessible ou de `AccessibleBattlePanel` nécessite d'adapter
  `ParcoursQaSupport.kt` et les tests.
- **Sémantique Compose ≠ TalkBack réel** : les tests vérifient rôles, états, textes et libellés
  d'action dans l'arbre sémantique Compose, sans activer le service TalkBack ni écouter la synthèse
  vocale sur appareil physique.
- **Mort réelle du processus non simulée par l'instrumentation** : tuer le processus de
  l'application depuis un test tuerait aussi le processus d'instrumentation. Les tests
  `RepriseEtRetentionTest` ferment proprement l'activité puis en relancent une nouvelle sur les
  mêmes `SharedPreferences`, ce qui recrée le `ViewModel` et relit le checkpoint, mais ne reproduit
  pas une terminaison brutale du système (processus tué par l'OS, perte de tâches en arrière-plan).
  La procédure hôte `am force-stop` en deux passes est décrite ci-dessous mais n'est pas
  automatisée dans un test unique.
- **Idempotence de récompense couverte en partie seulement sur émulateur** : le test instrumenté
  vérifie qu'un checkpoint resté sur disque après une récompense déjà appliquée est écarté au
  redémarrage sans retoucher la campagne ni accorder une seconde récompense. La clôture complète
  d'une mission via l'interface (combat long, aléas de l'IA), le double appel à `finishBattle`, les
  checkpoints illisibles ou de version inconnue et le commit atomique sont couverts par les tests
  unitaires `BattleResumeTest` (8 tests, #13) et `BattleCheckpointIoTest` (moteur).
- **Rétention v1 ≠ mise à jour d'APK** : le test de compatibilité v1 relance l'application sur des
  préférences existantes sans réinstallation d'APK ; il vérifie l'absence d'erreur et la
  conservation des données, mais pas le remplacement d'un binaire par un autre (`adb install -r`),
  qui reste conditionné à la clé de signature stable (voir #4/#19).
- **Pas de tests visuels** : aucune capture ni comparaison d'image ; les défauts purement visuels
  (contraste, troncatures) ne sont pas détectés.
- **CI actuelle inchangée** : le job « Moteur, tests, lint et APK de debug » n'exécute pas les
  tests instrumentés et aucun émulateur n'a été ajouté à la CI (décision mainteneur requise sur la
  liste blanche d'actions et le coût). Les vérifications ci-dessus ont été faites localement.
- **Oracle partiel** : les tests lisent l'état exposé par `AppViewModel` (`battleState`,
  `highlights`, `tutorialCoach`, `campaign`) pour choisir des cases et vérifier les transitions ;
  le comportement de jeu n'est pas modifié pour autant.

## Procédure d'intégration future des scénarios

### #12 — Accessibilité / TalkBack (intégré)

#12 est fusionné sur `main` (commit `7c94668`) et intégré dans ce chantier :

1. `ParcoursQaSupport.kt` s'appuie sur le tag `battle_map` (le résumé sémantique remplace l'ancienne
   description), et les appuis géométriques restent disponibles pour la non-régression.
2. `ParcoursFumeeTest` et `AccessibiliteParcoursTest` sélectionnent unité, destination et cible via
   les tags du panneau accessible, et la fenêtre de réaction via `reaction_window` /
   `reaction_option_<index>` / `reaction_decline`.
3. `AccessibilitySemanticsTest.kt` (package
   `io.github.superjojo79.initiative.accessibility`) est conservé et exécuté dans le passage
   complet ; son test d'escarmouche décline désormais une éventuelle fenêtre de réaction joueur en
   attente du tour joueur.
4. `PetitEcranGrandTexteTest` est étendu à la bataille (étape 2 puis panneau accessible après
   fermeture du coach, voir la limite ci-dessus).
5. Reste hors périmètre : validation avec TalkBack réel sur appareil, et éventuelle correction de
   la cohabitation coach / panneau inférieur en très petit écran avec grand texte.

### #13 — Reprise de bataille après mort du processus (intégré)

#13 est fusionné sur `main` (commit `033782f`) et intégré dans ce chantier :

1. Format et persistance : `BattleCheckpoint` (clé `battle_checkpoint_v1`, JSON versionné avec
   `attemptId`, `missionId`, difficulté, escouade et journal d'actions) est écrit après chaque
   action joueur et chaque salve IA. Au démarrage, `HomeScreen` affiche une carte « Bataille en
   cours » (mission, manche, réaction attendue ou terminée) avec « Reprendre la bataille » et
   « Abandonner la bataille » ; les cas illisibles, version inconnue, action refusée ou tentative
   déjà récompensée produisent un message `resumeNotice`. La récompense reste idempotente
   (`last_rewarded_attempt`, campagne et suppression du checkpoint dans un même commit) et la
   campagne conserve `campaign_json_v1` et `tutorial_done`.
2. Scénarios instrumentés (`RepriseEtRetentionTest`) : reprise après un déplacement réel via le
   panneau accessible ; reprise sur une fenêtre de réaction avec options restituées et déclin
   fonctionnel ; garde contre une seconde récompense sur checkpoint déjà récompensé ; rétention
   d'une campagne v1 et de `tutorial_done` au lancement. Le détail figure dans l'inventaire
   ci-dessus.
3. Cas « sauvegarde corrompue » / version inconnue / action refusée : couverts côté ViewModel et
   moteur par les tests unitaires de #13 (`BattleResumeTest`, `BattleCheckpointIoTest`) et par le
   message `resumeNotice` relu dans l'interface ; non rejoués un par un sur émulateur.
4. Mort réelle du processus : l'instrumentation s'exécutant dans le processus de l'application, un
   test unique ne peut pas tuer ce processus sans se tuer lui-même. Les tests ferment et relancent
   l'activité (le `ViewModel` est recréé et le checkpoint relu depuis les préférences). Procédure
   hôte complémentaire, non automatisée aujourd'hui (les tests actuels nettoient les préférences
   en `@Before`/`@After` et ne sont pas conçus pour être scindés en deux passes) :
   - **Passe 1** : un test dédié laisse une campagne et un checkpoint persistés sans les effacer.
   - **Hôte** : `adb -s emulator-5570 shell am force-stop io.github.superjojo79.initiative`.
   - **Passe 2** : un second test lancé séparément démarre `MainActivity`, vérifie la carte
     « Bataille en cours » puis la reprise et l'état restauré.
   Cette variante pourra s'appuyer sur un canal de test ou des préférences dédiées (#4) si elle
   doit être automatisée en CI.
5. L'abandon volontaire (`Abandonner la bataille` ou `abandonBattle()`) supprime le checkpoint à
   dessein : il ne doit pas être utilisé pour simuler une mort de processus.

### #4 / #19 — Mise à jour d'APK entre deux versions du même canal (procédure)

#19 est fusionné sur `main` (commit `a9d5c70`) : le workflow `.github/workflows/release.yml` est
isolé (job `build` en lecture seule, job `publish` sans checkout avec `GH_REPO` ajouté) et
`docs/RELEASE.md` décrit le protocole de test de mise à niveau entre deux APK du même canal. La
clé de signature stable n'est pas encore générée : le test `adb install -r` entre deux APK du même
canal reste donc **conditionné à la création de cette clé** (décision mainteneur). En attendant,
la compatibilité des données existantes est couverte sur émulateur par
`RepriseEtRetentionTest.campagne_v1_et_tutoriel_termine_conserves_au_lancement_sans_erreur`
(campagne `campaign_json_v1` et `tutorial_done` conservés sans erreur au lancement), sans
réinstallation d'APK. Une fois la clé disponible :

1. Suivre `docs/RELEASE.md` pour produire deux APK de debug/test installables l'un sur l'autre
   (même signature, même `applicationId`, version croissante) via le canal de test isolé.
2. Procédure manuelle ou scriptée sur l'émulateur dédié :
   - installer la version N : `adb -s emulator-5570 install -r app-vN.apk` ;
   - lancer l'application, créer ou avancer une campagne, noter les données affichées
     (crédits, mission suivante, unités) ;
   - installer la version N+1 par-dessus : `adb -s emulator-5570 install -r app-vN+1.apk` (ne pas
     désinstaller pour conserver les préférences) ;
   - relancer l'application et vérifier via l'UI et les préférences que la campagne est conservée,
     que le drapeau `tutorial_done` n'est pas perdu et qu'aucune migration destructive n'a eu lieu.
3. Automatisation future : deux tests instrumentés séparés par une réinstallation pilotée par
   l'hôte (même logique en deux temps que #13) ; à intégrer au futur job CI émulé une fois le canal
   de test #4 et la clé stable disponibles.

### Futur job CI avec émulateur (non ajouté maintenant)

Le job actuel « Moteur, tests, lint et APK de debug » ne lance pas les tests instrumentés. Pour
ajouter plus tard un job dédié (après décision mainteneur sur la liste blanche d'actions et le
coût) :

1. Utiliser un runner Linux avec KVM (par exemple `ubuntu-latest` avec
   `reactivecircus/android-emulator-runner` ou un démarrage manuel de l'émulateur) et une image
   système API 36 `google_apis` `x86_64` ; activer l'accélération KVM (`/dev/kvm`), sans quoi
   l'émulateur est inexploitable en CI.
2. Créer un AVD dédié dans le job, démarrer l'émulateur sans snapshot, attendre
   `adb wait-for-device` puis `sys.boot_completed = 1`.
3. Exécuter `./gradlew :app:connectedDebugAndroidTest --console=plain --max-workers=2` avec
   `ANDROID_SERIAL` pointant sur l'émulateur du job.
4. Publier les rapports `app/build/reports/androidTests/connected/**` et
   `app/build/outputs/androidTest-results/connected/**` en artefacts, et échouer le job si un test
   échoue.
5. Mettre en cache les dépendances Gradle et l'image système pour limiter le coût ; ne pas
   fusionner ce job avec le job actuel sans validation mainteneur.
