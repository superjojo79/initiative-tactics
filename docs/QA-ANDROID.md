# QA Android — parcours de fumée instrumenté

Ce document décrit le socle `app/src/androidTest/**` introduit pour l'issue #15 (« QA Android :
automatiser le parcours de fumée instrumenté »), enrichi avec les sémantiques d'accessibilité de
#12, les commandes pour l'exécuter localement sur un émulateur dédié, les résultats obtenus et les
procédures d'intégration restantes (#13 reprise après mort du processus, #4/#19 mise à jour d'APK
entre deux versions du même canal).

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
| `app/src/androidTest/kotlin/io/github/superjojo79/initiative/ParcoursQaSupport.kt` | Utilitaires partagés : attentes texte/tag/état, géométrie de la carte, appui sur un hexagone |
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

# Vérifications de non-régression (sans émulateur)
cmd /c "gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug --console=plain --max-workers=2 2>&1"
```

Le rapport HTML est écrit dans `app/build/reports/androidTests/connected/debug/index.html` et le
résultat XML dans `app/build/outputs/androidTest-results/connected/debug/TEST-initiative-qa(AVD) - 16.xml`.

## Résultats des exécutions locales

Deuxième campagne locale du **1er janvier 2027** (heure locale Europe/Brussels ; horodatage UTC
dans les rapports XML : `2027-01-01T02:08:08` pour le passage complet final après intégration de
#12).

- **Environnement** : AVD `initiative-qa`, API 36 (`android-36`, image `google_apis`, `x86_64`,
  profil `pixel_7`), Android 16, port `emulator-5570`, accélération WHPX active.
- **Outils** : AGP 9.5.3, Gradle 9.9.4, Kotlin 2.4.21, Compose BOM 2026.12.00
  (`ui-test-junit4` 1.13.1), `androidx.test.ext:junit` 1.3.0, `androidx.test:runner` 1.7.0,
  `androidx.test:core` 1.7.0.
- **Compilation** : `:app:assembleDebugAndroidTest` → `BUILD SUCCESSFUL`.
- **Exécution des tests instrumentés (réellement exécutés sur l'émulateur)** : passage complet
  `:app:connectedDebugAndroidTest` → **11 tests réussis, 0 échec, 0 erreur, 0 ignoré**
  (`BUILD SUCCESSFUL in 1m 9s`).
  - `ParcoursFumeeTest` (4 tests) : **4 réussis** (`tutoriel_parcours_complet…` 6,07 s,
    `accueil_tutoriel…` 2,65 s, `carte_tagguee…` 3,37 s,
    `escarmouche_deplacement_puis_campagne_inchangee` 5,85 s ; total 17,94 s).
  - `AccessibiliteParcoursTest` (1 test) : **1 réussi** (9,22 s).
  - `PetitEcranGrandTexteTest` (1 test) : **1 réussi** (4,19 s).
  - `AccessibilitySemanticsTest` (5 tests) : **5 réussis** (total 16,68 s).
- **Non-régression** : `:app:testDebugUnitTest :app:lintDebug :app:assembleDebug` →
  `BUILD SUCCESSFUL` (48 s). Les 83 tests unitaires JUnit Jupiter de `:app` passent
  (`AccessibleBattleTest` 7, `AppStateTest` 5, `AppStorageTest` 7, `BattleLogFormatterTest` 11,
  `BattleLogicTest` 15, `HexLayoutTest` 9, `TutorialFlowTest` 19, `TutorialHighlightsTest` 10) ;
  ils n'ont pas été modifiés par ce chantier.
- **Première campagne** (avant fusion de #12, même jour, horodatage UTC
  `2027-01-01T01:43:52`) : 4 tests instrumentés (3 `ParcoursFumeeTest`, 1
  `PetitEcranGrandTexteTest`) réussis sur le même AVD ; 69 tests unitaires ; lint et APK verts.

## Ce qui relève de l'émulateur, de la lecture de code ou des tests unitaires

| Aspect | Vérifié par |
| --- | --- |
| Lancement réel de `MainActivity`, navigation Compose, dialogues, coach, persistance `SharedPreferences` | Tests instrumentés sur émulateur |
| Sémantique du panneau accessible, résumé de la carte, rôles/états sélectionnés, fenêtre de réaction taguée | Tests instrumentés sur émulateur (`AccessibilitySemanticsTest`, `AccessibiliteParcoursTest`, `ParcoursFumeeTest`) |
| Appuis réels sur la carte hexagonale (chemin tactile de non-régression), réactions, déroulement du tour | Tests instrumentés sur émulateur |
| Accessibilité au défilement en 320 × 480 dp et `fontScale = 2`, y compris l'entrée dans la bataille via le panneau accessible | Test instrumenté sur émulateur (`PetitEcranGrandTexteTest`) |
| Règles de bataille, tutoriel, encodage campagne, formatage du journal | Tests unitaires JUnit Jupiter existants (`:app:testDebugUnitTest`, `:engine:test`) |
| Choix de la géométrie `HexLayout.fit` et lecture de `mapPanX/mapZoom`, tirage aléatoire de la graine d'escarmouche, absence de saisie de graine | Lecture du code source (`HexMap.kt`, `HexLayout.kt`, `SkirmishScreen.kt`, `AppViewModel.kt`) |
| Qualité visuelle, contraste, TalkBack réel avec service d'accessibilité activé, mort de processus, mise à jour d'APK | Non couverts ici (voir Limites et procédures futures) |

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

### #13 — Reprise de bataille après mort du processus (non fusionné)

#13 est en cours chez `persist_dev`. La procédure restera à compléter lors de la dernière passe :

1. Attendre que #13 définisse le point de sauvegarde et le format de reprise.
2. Scénario en deux temps (l'instrumentation s'exécutant dans le processus de l'application, tuer
   le processus depuis un test unique n'est pas fiable) :
   - **Étape 1 (test instrumenté)** : démarrer une campagne ou une escarmouche, jouer un coup
     (sélection, déplacement, éventuellement réaction), attendre l'écriture de la sauvegarde, puis
     terminer le test en laissant l'état persisté.
   - **Étape 2 (orchestration hôte, script ou tâche Gradle)** : `adb -s emulator-5570 shell am
     force-stop io.github.superjojo79.initiative` pour simuler la mort du processus, puis lancer
     un second test instrumenté (ou une seconde classe) qui démarre `MainActivity`, vérifie la
     proposition de reprise et contrôle que la manche, les unités, les PV/PA et la campagne
     correspondent à l'état sauvegardé.
3. Alternative : exposer dans #4 un canal de test ou des préférences dédiées permettant de
   déclencher la sauvegarde à un point déterministe, sans modifier le comportement de jeu.
4. Vérifier aussi le cas « sauvegarde corrompue » (#7) : l'application doit rester démarrable et
   ne pas écraser la campagne.

### #4 / #19 — Mise à jour d'APK entre deux versions du même canal (procédure)

#19 est fusionné sur `main` (commit `a9d5c70`) : le workflow `.github/workflows/release.yml` est
isolé (job `build` en lecture seule, job `publish` sans checkout avec `GH_REPO` ajouté) et
`docs/RELEASE.md` décrit le protocole de test de mise à niveau entre deux APK du même canal. La
clé de signature stable n'est pas encore générée : le test `adb install -r` entre deux APK du même
canal reste donc **conditionné à la création de cette clé** (décision mainteneur). Une fois la clé
disponible :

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
