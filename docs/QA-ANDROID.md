# QA Android — parcours de fumée instrumenté

Ce document décrit le socle `app/src/androidTest/**` introduit pour l'issue #15 (« QA Android :
automatiser le parcours de fumée instrumenté »), les commandes pour l'exécuter localement sur un
émulateur dédié, les résultats obtenus et la procédure d'intégration des scénarios à venir
(#12 accessibilité/TalkBack, #13 reprise après mort du processus, #4 mise à jour d'APK entre deux
versions du même canal).

Le parcours de fumée utilise **JUnit4** et `androidx.compose.ui:ui-test-junit4` (via la Compose BOM
`2026.12.00`, qui aligne `ui-test-junit4` sur `1.13.1`). Les tests unitaires de l'application
restent en JUnit Jupiter (JUnit 6) et ne sont pas modifiés. Le runner instrumenté configuré dans
`app/build.gradle.kts` est `androidx.test.runner.AndroidJUnitRunner`, avec
`androidx.test.ext:junit:1.3.0` et `androidx.test:runner:1.7.0`.

## Fichiers ajoutés

| Fichier | Rôle |
| --- | --- |
| `app/src/androidTest/kotlin/io/github/superjojo79/initiative/ParcoursFumeeTest.kt` | Scénarios de fumée sur l'activité réelle (`MainActivity` + `AppViewModel`) |
| `app/src/androidTest/kotlin/io/github/superjojo79/initiative/PetitEcranGrandTexteTest.kt` | Essai petite taille d'écran / grand texte (320 × 480 dp, `fontScale = 2`) |
| `app/src/androidTest/kotlin/io/github/superjojo79/initiative/ParcoursQaSupport.kt` | Utilitaires partagés : attentes/état, géométrie de la carte, appui sur un hexagone |
| `docs/QA-ANDROID.md` | Ce document |

Modifications de configuration associées : `app/build.gradle.kts` (runner instrumenté,
dépendances `androidTestImplementation` et `ui-test-manifest` en `debugImplementation`) et
`gradle/libs.versions.toml` (nouvelles versions et bibliothèques de test uniquement).

## Inventaire des scénarios

### `ParcoursFumeeTest` — 3 tests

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
   - Étape 1 → 2 (`Activez une unité`), sélection du Légionnaire dans la liste des unités
     activables (texte du nom d'affichage + action de clic).
   - Étape 3 (`Déplacez-vous`) : appui réel sur une case bleue de la carte hexagonale (choisie
     parmi `vm.highlights.reachable`), vérification du déplacement et de `PA == 1`.
   - Étape 4 (`Attaquez une cible`) : appui sur une case ennemie à portée
     (`vm.highlights.attackTargets`), dialogue `Confirmer l'attaque`, clic sur `Confirmer`.
   - L'IA résout sa réaction, le coach s'arrête à l'étape 6 (`Le tour adverse`) ; les PV de la
     cible ont baissé.
   - `Continuer` libère l'IA : fenêtre de réaction déterministe `Fenêtre de réaction` avec
     `Ne rien faire` et exactement 3 options `Tir de garde` ; clic sur la première.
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
   - Sélection de la première unité joueur non activée (plus petit identifiant), déplacement sur une
     case bleue de la carte, vérification de la position et du panneau `Unité active`.
   - Sortie par `Menu` → `Quitter la bataille ?` → `Abandonner`.
   - Vérification que la campagne est strictement inchangée : même chaîne JSON dans les
     préférences, `tutorial_done` toujours vrai, `vm.campaign == campagneInitiale`,
     `vm.hasSave`, pastilles `Crédits` et `Mission suivante` identiques, `Rejouer le tutoriel`
     toujours présent.

### `PetitEcranGrandTexteTest` — 1 test

- **`accueil_escarmouche_et_tutoriel_accessibles_en_petit_ecran_et_grand_texte`** : l'application
  est rendue dans une zone de 320 × 480 dp avec `LocalDensity` à `fontScale = 2,0`. Vérifie que le
  titre de l'accueil existe, que `Escarmouche` reste atteignable au défilement et ouvre l'écran de
  configuration, que `Recrue` et `Lancer l'escarmouche` restent cliquables, que `‹ Retour` ramène à
  l'accueil et que `Tutoriel interactif` ouvre le tutoriel (`Tutoriel · étape 1/8`, `Continuer`,
  `Passer le tutoriel` présents). Ce test ne couvre pas la bataille complète en grand texte ni le
  contraste (voir Limites).

## Déterminisme et sémantique

- **Tutoriel = scénario déterministe de référence.** Le tutoriel utilise la première mission du
  catalogue, le trio de départ (Légionnaire, Sapeur, Éclaireur) et une IA `RECRUIT`. Le parcours
  décrit ci-dessus (déplacement sur la case bleue `(-1, 4)`, attaque de l'unité ennemie en
  `(4, 4)`, puis fenêtre de réaction `Tir de garde` après `Continuer`) a été vérifié sur le moteur
  réel. La fenêtre de réaction y est donc garantie, avec 3 options `Tir de garde`.
- **Escarmouche = graine aléatoire non saisissable.** L'écran `SkirmishScreen` expose un bouton
  `Régénérer` mais aucun champ de saisie de graine ; la graine est tirée par l'application. Selon
  la graine, le joueur ou l'IA commence, et une fenêtre de réaction peut s'ouvrir ou non. Le test
  ne présuppose donc ni l'ordre de tour ni la présence d'une réaction : il attend que la main
  revienne au joueur (en déclinant toute fenêtre de réaction joueur via `Ne rien faire`) puis
  choisit l'unité et la destination à partir de l'état exposé par `AppViewModel`.
- **Pas de sémantique par case sur la carte.** `HexMapView` est un `Canvas` avec une seule
  `contentDescription` (« Carte de bataille hexagonale. Pincez pour zoomer, glissez pour déplacer
  la vue. ») et une détection de gestes. Pour taper une case, `ParcoursQaSupport` recalcule la
  géométrie avec `HexLayout.fit(...)` (même calcul que la vue), applique le pan et le zoom courants
  (`vm.mapPanX`, `vm.mapPanY`, `vm.mapZoom`), filtre les cases hors cadre et sous les boutons de
  zoom, puis injecte un appui réel via `performTouchInput { click(point) }`. Aucun comportement de
  jeu n'est modifié. Les changements de sémantique relèvent de #12 ; seuls les helpers de
  `ParcoursQaSupport.kt` devront être adaptés pour utiliser les nouvelles sémantiques.
- **Sélection par libellés.** Les unités de la liste d'activation sont cliquées par leur nom
  d'affichage (`displayName(catalog)`) ; les boutons et dialogues sont ciblés par leur texte exact
  (`Menu`, `Continuer`, `Confirmer`, `Ne rien faire`, etc.).
- **Attentes.** Aucune attente de durée arbitraire : `waitUntil` (délai maximal 30 s) et
  `waitForIdle` implicite de Compose sont utilisés pour attendre les transitions d'interface ou
  d'état. Les tests complets s'exécutent en quelques secondes sur l'émulateur.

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
# Tous les tests instrumentés sur l'émulateur dédié uniquement
cmd /c "set ANDROID_SERIAL=emulator-5570&& gradlew.bat :app:connectedDebugAndroidTest --console=plain --max-workers=2 2>&1"

# Un seul test ou une seule classe
cmd /c "set ANDROID_SERIAL=emulator-5570&& gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=io.github.superjojo79.initiative.ParcoursFumeeTest --console=plain --max-workers=2 2>&1"
cmd /c "set ANDROID_SERIAL=emulator-5570&& gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=io.github.superjojo79.initiative.PetitEcranGrandTexteTest --console=plain --max-workers=2 2>&1"

# Vérifications de non-régression (sans émulateur)
cmd /c "gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug --console=plain --max-workers=2 2>&1"
```

Le rapport HTML est écrit dans `app/build/reports/androidTests/connected/debug/index.html` et le
résultat XML dans `app/build/outputs/androidTest-results/connected/debug/TEST-initiative-qa(AVD) - 16.xml`.

## Résultats des exécutions locales

Exécution du **1er janvier 2027** (heure locale Europe/Brussels ; horodatage UTC dans les rapports
XML : `2027-01-01T01:43:52`).

- **Environnement** : AVD `initiative-qa`, API 36 (`android-36`, image `google_apis`, `x86_64`,
  profil `pixel_7`), Android 16, port `emulator-5570`, accélération WHPX active.
- **Outils** : AGP 9.5.3, Gradle 9.9.4, Kotlin 2.4.21, Compose BOM 2026.12.00
  (`ui-test-junit4` 1.13.1), `androidx.test.ext:junit` 1.3.0, `androidx.test:runner` 1.7.0.
- **Compilation** : `:app:assembleDebugAndroidTest` → `BUILD SUCCESSFUL`.
- **Exécution des tests instrumentés (réellement exécutés sur l'émulateur)** :
  - `ParcoursFumeeTest` (3 tests) : **3 réussis, 0 échec, 0 erreur** (15,35 s au premier passage,
    11,20 s au passage complet).
  - `PetitEcranGrandTexteTest` (1 test) : **1 réussi, 0 échec** (8,20 s isolé, 2,27 s en passage
    complet).
  - Passage complet `:app:connectedDebugAndroidTest` : **4 tests réussis, 0 échec, 0 erreur,
    0 ignoré** (13,46 s).
- **Non-régression** : `:app:testDebugUnitTest :app:lintDebug :app:assembleDebug` →
  `BUILD SUCCESSFUL` (1 min 27 s). Les 69 tests unitaires JUnit Jupiter existants passent
  (5 `AppStateTest`, 11 `BattleLogFormatterTest`, 15 `BattleLogicTest`, 9 `HexLayoutTest`,
  19 `TutorialFlowTest`, 10 `TutorialHighlightsTest`) ; ils n'ont pas été modifiés.

## Ce qui relève de l'émulateur, de la lecture de code ou des tests unitaires

| Aspect | Vérifié par |
| --- | --- |
| Lancement réel de `MainActivity`, navigation Compose, dialogues, coach, persistance `SharedPreferences` | Tests instrumentés sur émulateur |
| Appuis réels sur la carte hexagonale, réactions, déroulement du tour | Tests instrumentés sur émulateur |
| Accessibilité au défilement en 320 × 480 dp et `fontScale = 2` | Test instrumenté sur émulateur |
| Règles de bataille, tutoriel, encodage campagne, formatage du journal | Tests unitaires JUnit Jupiter existants (`:app:testDebugUnitTest`, `:engine:test`) |
| Choix de la géométrie `HexLayout.fit` et lecture de `mapPanX/mapZoom`, tirage aléatoire de la graine d'escarmouche, absence de saisie de graine | Lecture du code source (`HexMap.kt`, `HexLayout.kt`, `SkirmishScreen.kt`, `AppViewModel.kt`) |
| Qualité visuelle, contraste, TalkBack réel, mort de processus, mise à jour d'APK | Non couverts ici (voir Limites et procédures futures) |

## Limites connues

- **Graine d'escarmouche non contrôlable par l'interface** : aucun champ ne permet de fixer la
  graine ; le test d'escarmouche s'adapte dynamiquement à l'ordre de tour et aux fenêtres de
  réaction. Pour un scénario strictement reproductible, utiliser le tutoriel ou exposer plus tard une
  graine via un canal de test (#4).
- **Fenêtre de réaction en escarmouche** : elle n'est pas garantie pour toutes les graines ; le
  tutoriel est le scénario où elle est déterministe (`Tir de garde`). En escarmouche, le test la
  décline si elle survient, sans l'exiger.
- **Carte sans sémantique par case** : les appuis reposent sur un calcul de coordonnées couplé à
  `HexLayout` et à l'état de pan/zoom du ViewModel. Les tests n'utilisent pas le zoom ; les marges
  et la zone des boutons de zoom sont exclues. Toute évolution de `HexMapView` (taille, zoom,
  pan) ou l'ajout de sémantiques par #12 nécessite d'adapter `ParcoursQaSupport.kt`.
- **Petit écran / grand texte** : la contrainte 320 × 480 dp et `fontScale = 2` est simulée dans une
  boîte Compose, pas dans une vraie fenêtre d'appareil ; le parcours vérifie l'atteignabilité des
  contrôles clés (accueil, configuration d'escarmouche, ouverture du tutoriel) mais pas une
  bataille complète, ni le contraste ou les troncatures de texte.
- **Pas de tests visuels** : aucune capture ni comparaison d'image ; les défauts purement visuels
  ne sont pas détectés.
- **CI actuelle inchangée** : le job « Moteur, tests, lint et APK de debug » n'exécute pas les
  tests instrumentés et aucun émulateur n'a été ajouté à la CI (décision mainteneur requise sur la
  liste blanche d'actions et le coût). Les vérifications ci-dessus ont été faites localement.
- **Oracle partiel** : les tests lisent l'état exposé par `AppViewModel` (`battleState`,
  `highlights`, `tutorialCoach`, `campaign`) pour choisir des cases et vérifier les transitions ;
  le comportement de jeu n'est pas modifié pour autant.

## Procédure d'intégration future des scénarios

### #12 — Accessibilité / TalkBack

1. Quand #12 sera fusionné, remplacer dans `ParcoursQaSupport.kt` l'appui calculé sur le `Canvas`
   par les sémantiques de cases ajoutées (par exemple `onNodeWithTag`/`contentDescription` par
   hexagone), ou conserver les deux approches pour la non-régression.
2. Ajouter des scénarios instrumentés d'accessibilité : parcours des onglets et de la sélection au
   clavier/TalkBack (sémantique `selected`, `role`, `contentDescription`, libellés d'action),
   vérification des annonces de sélection d'unité et de fenêtre de réaction.
3. Étendre `PetitEcranGrandTexteTest` à la bataille (panneau inférieur défilable, boutons
   `Terminer l'activation`, `Annuler`, `Confirmer`) et vérifier que les nouveaux libellés
   sémantiques ne changent pas les textes attendus par `ParcoursFumeeTest`.
4. Adapter les sélecteurs par texte si #12 modifie les libellés ou ajoute des descriptions
   sémantiques.

### #13 — Reprise de bataille après mort du processus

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

### #4 — Mise à jour d'APK entre deux versions du même canal

1. S'appuyer sur #4 (isolation release et canal de test) pour disposer de deux APK de debug/test
   installables l'un sur l'autre (même signature, même `applicationId`, version croissante).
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
   de test #4 disponible.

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
