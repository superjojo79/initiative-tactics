package io.github.superjojo79.initiative.ui

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.superjojo79.initiative.engine.ai.AiDifficulty
import io.github.superjojo79.initiative.engine.battle.BattleFactory
import io.github.superjojo79.initiative.engine.battle.SkirmishConfig
import io.github.superjojo79.initiative.engine.campaign.BattleCheckpoint
import io.github.superjojo79.initiative.engine.campaign.BattleCheckpointIo
import io.github.superjojo79.initiative.engine.campaign.CampaignIo
import io.github.superjojo79.initiative.engine.campaign.CampaignRules
import io.github.superjojo79.initiative.engine.campaign.CampaignState
import io.github.superjojo79.initiative.engine.campaign.CheckpointDecode
import io.github.superjojo79.initiative.engine.campaign.CheckpointResume
import io.github.superjojo79.initiative.engine.campaign.RosterUnit
import io.github.superjojo79.initiative.engine.catalog.Catalog
import io.github.superjojo79.initiative.engine.catalog.Catalogue
import io.github.superjojo79.initiative.engine.catalog.EquipSlot
import io.github.superjojo79.initiative.engine.catalog.MissionDef
import io.github.superjojo79.initiative.engine.model.Action
import io.github.superjojo79.initiative.engine.model.ApplyResult
import io.github.superjojo79.initiative.engine.model.BattleOutcome
import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.engine.model.Faction
import io.github.superjojo79.initiative.engine.model.GameEvent
import io.github.superjojo79.initiative.engine.model.Hex
import io.github.superjojo79.initiative.engine.model.ObjectiveProgress
import io.github.superjojo79.initiative.engine.model.ReactionOption
import io.github.superjojo79.initiative.engine.model.Side
import io.github.superjojo79.initiative.engine.rules.Rules
import io.github.superjojo79.initiative.engine.session.BattleSession
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * ViewModel unique de l'application : navigation, campagne persistée, configuration d'escarmouche et
 * orchestration de la bataille (session moteur + état d'interface).
 *
 * Toutes les mutations de [BattleSession] sont sérialisées : les actions du joueur s'appliquent sur le
 * thread principal, la boucle IA s'exécute sur [Dispatchers.Default] pendant que [aiThinking] désactive
 * les entrées. L'interface ne lit jamais directement la session : elle observe les instantanés exposés.
 *
 * Une mission de campagne en cours est sauvegardée dans un checkpoint versionné (voir
 * [BattleCheckpoint]) après chaque action : si le processus meurt, la bataille est proposée à la
 * reprise au démarrage ([pendingResume]) et rejouée jusqu'au même état par le moteur déterministe.
 *
 * @param store stockage local clé/valeur (SharedPreferences en production, mémoire en test).
 * @param battleScope portée des coroutines de bataille (`null` → `viewModelScope` ; injectable pour
 *   les tests JVM sans `Dispatchers.Main`).
 * @param aiDispatcher exécuteur de la boucle IA (`Dispatchers.Default` en production ; `Unconfined`
 *   dans les tests synchrones).
 */
class AppViewModel @JvmOverloads constructor(
    application: Application,
    private val store: LocalStore = SharedPreferencesStore(
        application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
    ),
    private val battleScope: CoroutineScope? = null,
    private val aiDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : AndroidViewModel(application) {

    val catalog: Catalog = Catalogue.jeu

    // Navigation
    var screen by mutableStateOf<AppScreen>(AppScreen.Home); private set

    // Campagne
    var campaign by mutableStateOf(CampaignRules.newCampaign()); private set
    var hasSave by mutableStateOf(false); private set
    var campaignTab by mutableStateOf(CampaignTab.MISSIONS); private set
    var selectedMissionIndex by mutableStateOf(0); private set
    var selectedRosterUnitId by mutableStateOf<Int?>(null); private set
    var campaignMessage by mutableStateOf<String?>(null); private set

    /**
     * Message visible signalant qu'une lecture ou une écriture de sauvegarde locale a échoué
     * (`null` quand le stockage est sain). Le repli reste sûr : une campagne neuve est proposée en
     * cas de sauvegarde illisible et l'état en mémoire reste jouable si l'écriture échoue.
     */
    var storageError by mutableStateOf<String?>(null); private set

    // Reprise de bataille de campagne
    /**
     * Bataille de campagne interrompue proposée à la reprise au démarrage (`null` si aucune).
     * Tant que l'utilisateur n'a ni repris ni abandonné, la sauvegarde de campagne reste intacte.
     */
    var pendingResume by mutableStateOf<PendingBattleResume?>(null); private set

    /**
     * Message explicite quand une reprise est indisponible (checkpoint illisible, version inconnue,
     * récompense déjà appliquée, bataille refusée au rejeu…).
     */
    var resumeNotice by mutableStateOf<String?>(null); private set

    /** Session reconstruite à partir du checkpoint en attente, prête à être reprise. */
    private var preparedResume: PreparedResume? = null

    /** Tentative de mission courante (identifiant d'idempotence de la récompense). */
    private var battleAttemptId: String? = null

    /** Dernière tentative dont le résultat de mission a été appliqué et persisté. */
    private var lastRewardedAttemptId: String? = null

    /** `true` si le résultat de la mission courante a déjà été appliqué dans ce processus. */
    private var missionRewardSettled = false

    /** `true` quand la bataille de campagne courante est enregistrée par checkpoint. */
    private var checkpointTracking = false

    /** Escouade figée au lancement (ou reprise) de la mission, base de reconstruction initiale. */
    private val checkpointUnits = mutableListOf<RosterUnit>()

    /** Journal ordonné des actions appliquées depuis l'état initial (format checkpoint). */
    private val checkpointActions = mutableListOf<String>()

    /** Session et mission reconstruites à partir du checkpoint en attente. */
    private class PreparedResume(
        val checkpoint: BattleCheckpoint,
        val session: BattleSession,
        val mission: MissionDef,
    )

    // Escarmouche
    var skirmishConfig by mutableStateOf(
        SkirmishConfig(Faction.CONCORDE, Faction.XYLAR, AiDifficulty.VETERAN, randomSeed()),
    ); private set
    var skirmishError by mutableStateOf<String?>(null); private set

    // Bataille
    private var session: BattleSession? = null
    private var battleOrigin: BattleOrigin? = null
    private var aiJob: Job? = null
    private val unitNames = mutableMapOf<Int, String>()

    var battleSerial by mutableStateOf(0); private set
    var battleState by mutableStateOf<BattleState?>(null); private set
    var battleUi by mutableStateOf(BattleUiState()); private set
    var highlights by mutableStateOf(BattleHighlights()); private set
    var objectives by mutableStateOf<List<ObjectiveProgress>>(emptyList()); private set
    var reactionOptions by mutableStateOf<List<ReactionOption>>(emptyList()); private set
    var aiThinking by mutableStateOf(false); private set
    var battleNotice by mutableStateOf<String?>(null); private set
    var showAbandonDialog by mutableStateOf(false); private set
    val logEntries = mutableStateListOf<LogLine>()

    // Tutoriel
    /** `true` quand le tutoriel a déjà été terminé par une victoire (persisté). */
    var tutorialDone by mutableStateOf(false); private set

    /** Coach du tutoriel en cours (`null` hors tutoriel). */
    var tutorialCoach by mutableStateOf<TutorialCoach?>(null); private set

    /** `true` quand la bataille en cours est celle du tutoriel (aucune incidence sur la campagne). */
    var tutorialBattle by mutableStateOf(false); private set

    /**
     * `true` quand le démarrage de l'IA est retenu par l'étape d'information « tour adverse » : elle
     * reprend au « Continuer » ou au « Passer le tutoriel ».
     */
    var aiStartDeferred by mutableStateOf(false); private set
    private val coachEvents = mutableListOf<GameEvent>()

    // Transformation de la carte (survit aux rotations)
    var mapZoom by mutableStateOf(1f); private set
    var mapPanX by mutableStateOf(0f); private set
    var mapPanY by mutableStateOf(0f); private set
    private var mapViewWidth = 0f
    private var mapViewHeight = 0f

    // Résultat
    var resultSummary by mutableStateOf<BattleResultSummary?>(null); private set

    init {
        val loaded = loadCampaign()
        if (loaded != null) {
            campaign = loaded
            hasSave = true
        }
        selectedMissionIndex = campaign.missionIndex.coerceIn(0, lastMissionIndex())
        selectedRosterUnitId = campaign.roster.firstOrNull()?.id
        tutorialDone = readTutorialDone()
        lastRewardedAttemptId = readLastRewardedAttempt()
        loadBattleCheckpoint()
    }

    // ---------------------------------------------------------------------------------------------
    // Persistance
    // ---------------------------------------------------------------------------------------------

    /**
     * Lit la campagne persistée. Renvoie `null` sans lever d'exception si la lecture échoue ou si la
     * sauvegarde est illisible/invalide ; [storageError] est alors renseigné pour l'utilisateur.
     */
    private fun loadCampaign(): CampaignState? {
        val json = try {
            store.get(KEY_CAMPAIGN)
        } catch (e: Exception) {
            storageError = MSG_LOAD_FAILED
            return null
        } ?: return null
        val state = runCatching { CampaignIo.decode(json) }.getOrNull()
        if (state == null) {
            storageError = MSG_SAVE_INVALID
            return null
        }
        return state
    }

    /**
     * Lit le drapeau du tutoriel au format booléen historique (`putBoolean`). Compatible avec les
     * installations existantes : la clé n'est jamais relue comme une chaîne.
     */
    private fun readTutorialDone(): Boolean = try {
        store.getBoolean(KEY_TUTORIAL_DONE) ?: false
    } catch (e: Exception) {
        storageError = MSG_LOAD_FAILED
        false
    }

    /**
     * Persiste la campagne courante. Renvoie `true` si l'écriture a été validée ; sinon
     * [storageError] est renseigné et [hasSave] n'est pas modifié (l'état en mémoire reste jouable).
     */
    private fun saveCampaign(): Boolean {
        val json = runCatching { CampaignIo.encode(campaign) }.getOrNull()
        if (json == null) {
            storageError = MSG_SAVE_FAILED
            return false
        }
        val ok = runCatching { store.write(KEY_CAMPAIGN to json) }.getOrDefault(false)
        if (!ok) {
            storageError = MSG_SAVE_FAILED
            return false
        }
        hasSave = true
        storageError = null
        return true
    }

    /** Marque le tutoriel comme réussi et persiste le drapeau (sans toucher à la campagne). */
    private fun markTutorialDone() {
        tutorialDone = true
        val ok = runCatching { store.writeBoolean(KEY_TUTORIAL_DONE, true) }.getOrDefault(false)
        if (!ok) storageError = MSG_SAVE_FAILED
    }

    /** Efface le message d'erreur de stockage après prise de connaissance par l'utilisateur. */
    fun dismissStorageError() {
        storageError = null
    }

    // ---------------------------------------------------------------------------------------------
    // Checkpoints de bataille de campagne (#13)
    // ---------------------------------------------------------------------------------------------

    /** Lit la dernière tentative récompensée (idempotence des récompenses), `null` si absente. */
    private fun readLastRewardedAttempt(): String? = try {
        store.get(KEY_LAST_REWARDED_ATTEMPT)
    } catch (e: Exception) {
        storageError = MSG_LOAD_FAILED
        null
    }

    /**
     * Charge le checkpoint de bataille éventuel et prépare la reprise proposée à l'accueil.
     * Un checkpoint inutilisable (illisible, version inconnue, action refusée au rejeu) n'est jamais
     * silencieux : [resumeNotice] explique pourquoi la reprise est indisponible.
     */
    private fun loadBattleCheckpoint() {
        val raw = try {
            store.get(KEY_CHECKPOINT)
        } catch (e: Exception) {
            storageError = MSG_LOAD_FAILED
            resumeNotice = MSG_RESUME_UNAVAILABLE
            return
        } ?: return
        when (val decoded = BattleCheckpointIo.decode(raw)) {
            is CheckpointDecode.Invalid -> {
                resumeNotice = "${MSG_RESUME_UNAVAILABLE} (${decoded.reason})"
                return
            }
            is CheckpointDecode.Valid -> {
                val checkpoint = decoded.checkpoint
                if (BattleCheckpointIo.isAlreadyRewarded(lastRewardedAttemptId, checkpoint.attemptId)) {
                    // La récompense de cette tentative a déjà été appliquée (par exemple si le
                    // processus est mort juste après la validation) : jamais de seconde application.
                    clearStaleCheckpoint()
                    resumeNotice = MSG_ALREADY_REWARDED
                    return
                }
                when (val resumed = BattleCheckpointIo.resume(catalog, checkpoint)) {
                    is CheckpointResume.Unavailable -> {
                        resumeNotice = "${MSG_RESUME_UNAVAILABLE} (${resumed.reason})"
                    }
                    is CheckpointResume.Ready -> {
                        val state = resumed.session.state
                        preparedResume = PreparedResume(checkpoint, resumed.session, resumed.mission)
                        pendingResume = PendingBattleResume(
                            missionId = resumed.mission.id,
                            missionTitle = resumed.mission.title.fr,
                            round = state.round,
                            awaitingReaction = state.pending?.side == Side.PLAYER,
                            battleFinished = state.outcome != null,
                        )
                    }
                }
            }
        }
    }

    /** Reprend la bataille de campagne interrompue au tour exact où elle s'était arrêtée. */
    fun resumeCampaignBattle() {
        val prepared = preparedResume ?: return
        preparedResume = null
        pendingResume = null
        resumeNotice = null
        battleAttemptId = prepared.checkpoint.attemptId
        checkpointUnits.clear()
        checkpointUnits.addAll(prepared.checkpoint.units)
        checkpointActions.clear()
        checkpointActions.addAll(prepared.checkpoint.actions)
        checkpointTracking = true
        missionRewardSettled = false
        beginBattle(BattleOrigin.CampaignMission(prepared.mission), prepared.session)
        if (screen == AppScreen.Battle) {
            battleNotice = "Bataille reprise : manche ${prepared.session.state.round}."
        }
    }

    /** Abandonne la bataille de campagne en attente de reprise sans toucher à la campagne. */
    fun discardPendingResume() {
        preparedResume = null
        pendingResume = null
        checkpointTracking = false
        battleAttemptId = null
        removeCheckpoint()
    }

    /**
     * Efface le message de reprise indisponible. Un checkpoint inutilisable est retiré du stockage
     * pour ne plus être relu au prochain démarrage.
     */
    fun dismissResumeNotice() {
        resumeNotice = null
        if (pendingResume == null && preparedResume == null) removeCheckpoint()
    }

    /** Écrit le checkpoint courant (campagne uniquement) ; renvoie `true` si l'écriture a réussi. */
    private fun persistCheckpoint(): Boolean {
        if (!checkpointTracking) return false
        val attemptId = battleAttemptId ?: return false
        val origin = battleOrigin as? BattleOrigin.CampaignMission ?: return false
        val checkpoint = BattleCheckpoint(
            attemptId = attemptId,
            missionId = origin.mission.id,
            difficulty = AiDifficulty.VETERAN.name,
            units = checkpointUnits.toList(),
            actions = checkpointActions.toList(),
        )
        val json = runCatching { BattleCheckpointIo.encode(checkpoint) }.getOrNull()
        val ok = json != null && runCatching { store.write(KEY_CHECKPOINT to json) }.getOrDefault(false)
        if (!ok) {
            // La bataille reste jouable ; chaque action retente l'écriture et signale l'échec.
            storageError = MSG_SAVE_FAILED
            battleNotice = MSG_CHECKPOINT_UNAVAILABLE
            return false
        }
        if (pendingResume != null || preparedResume != null) {
            pendingResume = null
            preparedResume = null
        }
        if (storageError == MSG_SAVE_FAILED) storageError = null
        return true
    }

    /** Ajoute [action] au journal de rejeu du checkpoint courant (sans écrire sur disque). */
    private fun recordAction(action: Action) {
        if (!checkpointTracking) return
        checkpointActions += BattleCheckpointIo.encodeAction(action)
    }

    /** Supprime le checkpoint ; signale l'échec d'écriture éventuel. */
    private fun removeCheckpoint() {
        checkpointTracking = false
        checkpointActions.clear()
        val ok = runCatching { store.write(KEY_CHECKPOINT to null) }.getOrDefault(false)
        if (!ok) storageError = MSG_SAVE_FAILED
    }

    /** Retire un checkpoint obsolète (tentative déjà récompensée). */
    private fun clearStaleCheckpoint() = removeCheckpoint()

    // ---------------------------------------------------------------------------------------------
    // Navigation
    // ---------------------------------------------------------------------------------------------

    fun goHome() {
        clearTutorialState()
        screen = AppScreen.Home
    }

    /** Oublie le coach et le mode tutoriel en quittant le contexte de bataille. */
    private fun clearTutorialState() {
        tutorialBattle = false
        tutorialCoach = null
        aiStartDeferred = false
        coachEvents.clear()
    }

    fun openCampaign() {
        clearTutorialState()
        screen = AppScreen.Campaign
        campaignTab = CampaignTab.MISSIONS
        selectedMissionIndex = campaign.missionIndex.coerceIn(0, lastMissionIndex())
        if (campaign.roster.none { it.id == selectedRosterUnitId }) {
            selectedRosterUnitId = campaign.roster.firstOrNull()?.id
        }
        campaignMessage = null
    }

    fun openSkirmish() {
        clearTutorialState()
        skirmishError = null
        screen = AppScreen.Skirmish
    }

    fun openCodex() {
        clearTutorialState()
        screen = AppScreen.Codex
    }

    /** Gère le bouton retour système selon l'écran courant. */
    fun handleBack() {
        when (screen) {
            AppScreen.Home -> Unit
            AppScreen.Campaign, AppScreen.Skirmish, AppScreen.Codex -> screen = AppScreen.Home
            AppScreen.Battle -> requestAbandon()
            AppScreen.Result -> goResultBack()
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Campagne
    // ---------------------------------------------------------------------------------------------

    fun missions(): List<MissionDef> = catalog.missionsTriees()

    private fun lastMissionIndex(): Int = maxOf(0, catalog.missionsTriees().lastIndex)

    fun isMissionUnlocked(mission: MissionDef): Boolean = mission.index <= campaign.missionIndex

    fun isMissionCompleted(mission: MissionDef): Boolean = mission.id in campaign.completedMissions

    /** Titre de la prochaine mission à jouer (ou message de fin de campagne). */
    fun nextMissionTitle(): String? {
        val list = missions()
        return list.firstOrNull { it.index == campaign.missionIndex }?.title?.fr
            ?: if (list.isNotEmpty() && campaign.missionIndex >= list.size) "Campagne terminée" else null
    }

    fun selectCampaignTab(tab: CampaignTab) {
        campaignTab = tab
        campaignMessage = null
    }

    fun selectMission(index: Int) {
        selectedMissionIndex = index.coerceIn(0, lastMissionIndex())
        campaignMessage = null
    }

    fun selectRosterUnit(unitId: Int) {
        selectedRosterUnitId = unitId
        campaignMessage = null
    }

    /** Efface le message d'erreur de l'écran Escarmouche. */
    fun dismissSkirmishError() {
        skirmishError = null
    }

    fun dismissCampaignMessage() {
        campaignMessage = null
    }

    /** Réinitialise la campagne (après confirmation dans l'interface). */
    fun resetCampaign() {
        campaign = CampaignRules.newCampaign()
        campaignTab = CampaignTab.MISSIONS
        selectedMissionIndex = campaign.missionIndex.coerceIn(0, lastMissionIndex())
        selectedRosterUnitId = campaign.roster.firstOrNull()?.id
        campaignMessage = "Nouvelle campagne initialisée."
        // Une nouvelle campagne rend caduque toute bataille en attente de reprise.
        preparedResume = null
        pendingResume = null
        resumeNotice = null
        battleAttemptId = null
        missionRewardSettled = false
        checkpointTracking = false
        checkpointActions.clear()
        saveCampaign()
        val hadCheckpoint = runCatching { store.get(KEY_CHECKPOINT) != null }.getOrDefault(false)
        if (hadCheckpoint) removeCheckpoint()
    }

    /** Ajoute ou retire une unité de l'escouade déployée (5 unités au maximum). */
    fun toggleSquad(unitId: Int) {
        if (campaign.roster.none { it.id == unitId }) return
        val current = campaign.squad
        val next = when {
            unitId in current -> current - unitId
            current.size >= CampaignRules.MAX_SQUAD -> {
                campaignMessage = "Escouade complète : ${CampaignRules.MAX_SQUAD} unités au maximum."
                return
            }
            else -> current + unitId
        }
        val updated = runCatching { CampaignRules.setSquad(campaign, next) }.getOrNull()
        if (updated == null) {
            campaignMessage = "Impossible de modifier l'escouade."
            return
        }
        campaign = updated
        campaignMessage = null
        saveCampaign()
    }

    /** Choisit un talent pour une unité du roster. */
    fun chooseTalent(unitId: Int, talentId: String) {
        val updated = runCatching { CampaignRules.chooseTalent(campaign, unitId, talentId, catalog) }.getOrNull()
        if (updated == null) {
            campaignMessage = "Talent indisponible."
            return
        }
        campaign = updated
        campaignMessage = null
        saveCampaign()
    }

    /** Améliore un emplacement d'équipement au palier suivant. */
    fun upgradeEquipment(unitId: Int, slot: EquipSlot) {
        val updated = runCatching { CampaignRules.upgradeEquipment(campaign, unitId, slot, catalog) }.getOrNull()
        if (updated == null) {
            campaignMessage = "Amélioration impossible : palier maximal ou ressources insuffisantes."
            return
        }
        campaign = updated
        campaignMessage = null
        saveCampaign()
    }

    /** Recrute une nouvelle unité dans le roster. */
    fun recruit(archetypeId: String) {
        val before = campaign.roster.map { it.id }.toSet()
        val updated = runCatching { CampaignRules.recruit(campaign, archetypeId, catalog) }.getOrNull()
        if (updated == null) {
            campaignMessage = "Recrutement impossible : ressources insuffisantes ou roster complet."
            return
        }
        campaign = updated
        val newUnit = updated.roster.firstOrNull { it.id !in before }
        if (newUnit != null) selectedRosterUnitId = newUnit.id
        saveCampaign()
        val name = catalog.archetypes[archetypeId]?.name?.fr ?: archetypeId
        campaignMessage = "Unité recrutée : $name."
    }

    /** Lance la mission sélectionnée dans l'onglet Missions. */
    fun launchSelectedMission() {
        val mission = missions().getOrNull(selectedMissionIndex) ?: return
        launchMission(mission)
    }

    /** Prépare et démarre une mission de campagne (IA Vétéran). */
    fun launchMission(mission: MissionDef) {
        if (!isMissionUnlocked(mission)) {
            campaignMessage = "Mission verrouillée : terminez d'abord les missions précédentes."
            return
        }
        val squad = runCatching { CampaignRules.squadUnits(campaign) }.getOrDefault(emptyList())
        if (squad.isEmpty()) {
            campaignMessage = "Sélectionnez au moins une unité dans l'onglet Escouade."
            return
        }
        val initial = runCatching { BattleFactory.mission(catalog, squad, mission) }.getOrNull()
        if (initial == null) {
            campaignMessage = "Impossible de préparer la mission."
            return
        }
        saveCampaign()
        // Prépare le checkpoint de la nouvelle tentative : il remplace tout ancien checkpoint.
        preparedResume = null
        pendingResume = null
        resumeNotice = null
        battleAttemptId = UUID.randomUUID().toString()
        checkpointUnits.clear()
        checkpointUnits.addAll(squad)
        checkpointActions.clear()
        checkpointTracking = true
        missionRewardSettled = false
        startBattle(BattleOrigin.CampaignMission(mission), initial, AiDifficulty.VETERAN)
        if (screen == AppScreen.Battle) {
            // Écrit le checkpoint initial. En cas d'échec, storageError et battleNotice le signalent
            // et la bataille reste jouable (nouvel essai d'écriture à chaque action).
            persistCheckpoint()
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Tutoriel interactif
    // ---------------------------------------------------------------------------------------------

    /**
     * Démarre (ou redémarre) le tutoriel interactif depuis zéro : première mission du catalogue,
     * trio de départ de la campagne, IA recrue et coach ramené à la première étape. La campagne et
     * sa sauvegarde ne sont ni lues ni modifiées.
     */
    fun startTutorial() {
        val mission = missions().firstOrNull() ?: return
        val initial = runCatching {
            BattleFactory.mission(catalog, TutorialScenario.roster(), mission)
        }.getOrNull() ?: return
        startBattle(BattleOrigin.Tutorial, initial, AiDifficulty.RECRUIT)
    }

    /**
     * « Continuer » du coach : fait avancer les étapes d'information du tutoriel et relance l'IA si
     * elle était retenue par l'étape « tour adverse ».
     */
    fun tutorialNext() {
        tutorialCoach = tutorialCoach?.next()
        refreshHighlights()
        releaseDeferredAiIfNeeded()
    }

    /**
     * « Passer le tutoriel » : masque le coach, relance l'IA si elle était retenue, et laisse la
     * bataille jouable librement.
     */
    fun tutorialSkip() {
        tutorialCoach = tutorialCoach?.skip()
        refreshHighlights()
        releaseDeferredAiIfNeeded()
    }

    /**
     * Étape du coach à transmettre à [computeHighlights] pour le filtrage pédagogique des cases
     * bleues (`null` hors tutoriel ou quand le coach est inactif : comportement standard).
     */
    private fun tutorialHighlightStep(): TutorialStep? {
        if (!tutorialBattle) return null
        val coach = tutorialCoach ?: return null
        return if (coach.isActive) coach.step else null
    }

    /** Relance l'IA retenue par l'étape « tour adverse » dès que le coach ne la retient plus. */
    private fun releaseDeferredAiIfNeeded() {
        if (!aiStartDeferred) return
        val s = session ?: return
        val coach = tutorialCoach
        if (coach != null && coach.shouldDeferAi(s.state)) return
        aiStartDeferred = false
        runAiAsync()
    }

    /** « Rejouer le tutoriel » depuis l'écran de résultat : relance le tutoriel depuis zéro. */
    fun replayTutorial() {
        startTutorial()
    }

    /**
     * Met à jour le coach à partir de l'état courant et des événements moteur accumulés depuis la
     * dernière observation. Sans effet hors tutoriel.
     */
    private fun updateTutorialCoach(state: BattleState) {
        if (!tutorialBattle) return
        val coach = tutorialCoach ?: return
        val events = if (coachEvents.isEmpty()) emptyList() else coachEvents.toList()
        coachEvents.clear()
        tutorialCoach = runCatching { coach.observe(state, battleUi, events) }.getOrDefault(coach)
    }

    // ---------------------------------------------------------------------------------------------
    // Escarmouche
    // ---------------------------------------------------------------------------------------------

    fun setPlayerFaction(faction: Faction) {
        val c = skirmishConfig
        skirmishConfig = SkirmishConfig(faction, c.enemyFaction, c.difficulty, c.seed)
        skirmishError = null
    }

    fun setEnemyFaction(faction: Faction) {
        val c = skirmishConfig
        skirmishConfig = SkirmishConfig(c.playerFaction, faction, c.difficulty, c.seed)
        skirmishError = null
    }

    fun setDifficulty(difficulty: AiDifficulty) {
        val c = skirmishConfig
        skirmishConfig = SkirmishConfig(c.playerFaction, c.enemyFaction, difficulty, c.seed)
    }

    fun regenerateSeed() {
        val c = skirmishConfig
        skirmishConfig = SkirmishConfig(c.playerFaction, c.enemyFaction, c.difficulty, randomSeed())
    }

    /** Lance une escarmouche avec la configuration courante (difficulté d'IA choisie). */
    fun launchSkirmish() {
        val config = skirmishConfig
        val initial = runCatching { BattleFactory.skirmish(catalog, config) }.getOrNull()
        if (initial == null) {
            skirmishError = "Impossible de générer la carte d'escarmouche."
            return
        }
        skirmishError = null
        startBattle(BattleOrigin.SkirmishBattle(config), initial, config.difficulty)
    }

    // ---------------------------------------------------------------------------------------------
    // Démarrage / boucle de bataille
    // ---------------------------------------------------------------------------------------------

    private fun startBattle(origin: BattleOrigin, initial: BattleState, difficulty: AiDifficulty) {
        aiJob?.cancel()
        aiJob = null
        battleSerial++
        val newSession = runCatching {
            BattleSession(catalog, initial, aiSide = Side.ENEMY, difficulty = difficulty)
        }.getOrNull()
        if (newSession == null) {
            when (origin) {
                is BattleOrigin.CampaignMission -> {
                    campaignMessage = "Impossible de démarrer la bataille."
                    screen = AppScreen.Campaign
                    if (checkpointTracking) {
                        checkpointTracking = false
                        battleAttemptId = null
                        removeCheckpoint()
                    }
                }
                is BattleOrigin.SkirmishBattle -> {
                    skirmishError = "Impossible de démarrer la bataille."
                    screen = AppScreen.Skirmish
                }
                BattleOrigin.Tutorial -> screen = AppScreen.Home
            }
            return
        }
        beginBattle(origin, newSession)
    }

    /**
     * Installe [newSession] comme bataille courante (démarrage ou reprise de checkpoint) et
     * synchronise l'interface. Hors mission de campagne, aucun checkpoint n'est suivi.
     */
    private fun beginBattle(origin: BattleOrigin, newSession: BattleSession) {
        if (origin !is BattleOrigin.CampaignMission) {
            checkpointTracking = false
        }
        session = newSession
        battleOrigin = origin
        missionRewardSettled = false
        clearTutorialState()
        if (origin == BattleOrigin.Tutorial) {
            tutorialBattle = true
            tutorialCoach = TutorialCoach()
        }
        unitNames.clear()
        logEntries.clear()
        battleNotice = null
        aiThinking = false
        showAbandonDialog = false
        resultSummary = null
        battleUi = BattleUiState()
        highlights = BattleHighlights()
        reactionOptions = emptyList()
        objectives = emptyList()
        mapZoom = 1f
        mapPanX = 0f
        mapPanY = 0f
        battleState = newSession.state
        registerNames(newSession.state)
        screen = AppScreen.Battle
        syncFromSession()
        if (newSession.state.outcome != null) {
            finishBattle()
            return
        }
        if (newSession.isAiTurn()) {
            runAiAsync()
        }
    }

    /** Enregistre les noms des unités présentes pour le journal et les dialogues. */
    private fun registerNames(state: BattleState) {
        for (unit in state.units.values) {
            unitNames[unit.id] = unit.displayName(catalog)
        }
    }

    /** Met à jour les instantanés d'interface à partir de la session (thread principal uniquement). */
    private fun syncFromSession() {
        val s = session ?: return
        val st = s.state
        battleState = st
        registerNames(st)
        reactionOptions = runCatching { s.playerReactionOptions() }.getOrDefault(emptyList())
        objectives = runCatching { Rules.objectives(st) }.getOrDefault(emptyList())
        // Le coach est mis à jour avant les surlignages pour que le filtrage pédagogique des cases
        // bleues (étapes MOVE/ATTACK) corresponde toujours à l'étape réellement affichée.
        updateTutorialCoach(st)
        highlights = runCatching {
            computeHighlights(st, battleUi, catalog, tutorialHighlightStep())
        }.getOrDefault(BattleHighlights())
    }

    private fun refreshHighlights() {
        if (aiThinking) return
        val st = session?.state ?: battleState ?: return
        updateTutorialCoach(st)
        highlights = runCatching {
            computeHighlights(st, battleUi, catalog, tutorialHighlightStep())
        }.getOrDefault(BattleHighlights())
    }

    /**
     * Lance l'IA en arrière-plan ; l'indicateur [aiThinking] désactive les entrées pendant le calcul.
     *
     * @param holdForBriefing `true` pour interrompre la boucle avant le tour d'activation adverse
     *   lorsque le tutoriel doit d'abord laisser le joueur lire l'étape « tour adverse ».
     */
    private fun runAiAsync(holdForBriefing: Boolean = true) {
        val s = session ?: return
        if (s.state.outcome != null) {
            finishBattle()
            return
        }
        if (!s.isAiTurn()) {
            syncFromSession()
            return
        }
        if (aiThinking) return
        val coach = tutorialCoach
        if (tutorialBattle && coach != null && coach.shouldDeferAi(s.state)) {
            aiStartDeferred = true
            return
        }
        val hold = holdForBriefing && tutorialBattle && coach?.holdsEnemyBriefing() == true
        aiThinking = true
        val token = battleSerial
        val scope = battleScope ?: viewModelScope
        aiJob = scope.launch {
            val outcome = withContext(aiDispatcher) { runAiSteps(s, hold) }
            if (token != battleSerial || session !== s) return@launch
            for (result in outcome.results) {
                result.state?.let(::registerNames)
                appendEvents(result.events, result.state ?: s.state)
            }
            outcome.actions.forEach(::recordAction)
            // Sécurité : si l'IA n'a pas réussi à terminer son tour, on débloque sans jamais boucler.
            // Une pause volontaire pour le briefing du tutoriel n'est pas un blocage.
            if (!outcome.pausedForBriefing && s.state.outcome == null && s.isAiTurn()) {
                tryUnblockAi(s)
            }
            aiThinking = false
            battleUi = resetUiAfterAction(battleUi, s.state)
            syncFromSession()
            if (s.state.outcome != null) {
                finishBattle()
                return@launch
            }
            // Checkpoint après chaque salve d'actions : la reprise retombe sur ce tour exact.
            persistCheckpoint()
            if (outcome.pausedForBriefing) {
                val st = s.state
                if (tutorialBattle && tutorialCoach?.shouldDeferAi(st) == true) {
                    aiStartDeferred = true
                } else if (s.isAiTurn()) {
                    // Le briefing n'est plus attendu (coach passé entre-temps) : l'IA reprend.
                    aiStartDeferred = false
                    runAiAsync(holdForBriefing = false)
                }
            }
        }
    }

    /** Résultat d'une boucle IA exécutée hors du thread principal. */
    private class AiRunOutcome(
        val results: List<ApplyResult>,
        val actions: List<Action>,
        val pausedForBriefing: Boolean,
    )

    /**
     * Enchaîne les décisions de l'IA comme `BattleSession.runAi`, mais s'arrête avant le tour
     * d'activation adverse lorsque [pauseAtEnemyTurn] est vrai (le tutoriel présente d'abord l'étape
     * « tour adverse »). Une décision adverse en attente (réaction de l'IA à une action du joueur)
     * est toujours résolue avant la pause. Renvoie aussi les actions effectivement appliquées pour
     * le journal de rejeu du checkpoint (les actions refusées ne sont pas enregistrées).
     */
    private fun runAiSteps(s: BattleSession, pauseAtEnemyTurn: Boolean): AiRunOutcome {
        val results = mutableListOf<ApplyResult>()
        val actions = mutableListOf<Action>()
        var paused = false
        try {
            var guard = 0
            while (s.isAiTurn() && guard < MAX_AI_STEPS) {
                val st = s.state
                if (pauseAtEnemyTurn && st.pending == null && st.activeSide == Side.ENEMY) {
                    paused = true
                    break
                }
                val step = s.stepAiWithAction() ?: break
                results += step.result
                if (!step.result.ok) break
                actions += step.action
                guard++
            }
        } catch (e: Exception) {
            // Les décisions déjà appliquées restent valides : on conserve leurs événements.
        }
        return AiRunOutcome(results, actions, paused)
    }

    /** Tentatives bornées pour débloquer une tour d'IA anormalement bloqué. */
    private fun tryUnblockAi(s: BattleSession) {
        var guard = 0
        while (s.state.outcome == null && s.isAiTurn() && guard < 4) {
            val st = s.state
            val action: Action = when {
                st.pending != null -> Action.DeclineReaction
                st.activeUnitId != null -> Action.EndActivation(st.activeUnitId!!)
                else -> {
                    val candidate = runCatching { Rules.activatableUnits(st, s.aiSide).firstOrNull() }.getOrNull()
                    if (candidate != null) Action.EndActivation(candidate) else break
                }
            }
            val res = runCatching { s.apply(action) }.getOrNull() ?: break
            res.state?.let(::registerNames)
            appendEvents(res.events, res.state ?: s.state)
            if (!res.ok) break
            recordAction(action)
            guard++
        }
    }

    /** Ajoute les événements au journal avec des noms d'unités résolus. */
    private fun appendEvents(events: List<GameEvent>, state: BattleState) {
        if (events.isEmpty()) return
        if (tutorialBattle) coachEvents += events
        val labels = LinkedHashMap<String, String>()
        state.objectives.forEach { labels[it.id] = it.label.fr }
        battleState?.objectives?.forEach { if (it.id !in labels) labels[it.id] = it.label.fr }
        val formatter = BattleLogFormatter(
            unitName = { id -> unitNames[id] },
            archetypeName = { id -> catalog.archetypes[id]?.name?.fr },
            objectiveLabel = { id -> labels[id] },
        )
        for (event in events) {
            val line = runCatching { formatter.format(event) }
                .getOrElse { LogLine("Événement de bataille.", LogKind.SYSTEM) }
            logEntries += line
        }
        while (logEntries.size > MAX_LOG_LINES) {
            logEntries.removeAt(0)
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Interactions du joueur en bataille
    // ---------------------------------------------------------------------------------------------

    /** Toucher d'un hexagone de la carte. */
    fun onHexTapped(hex: Hex) {
        val st = battleState ?: return
        if (aiThinking) return
        if (st.outcome != null || st.pending != null) return
        if (st.activeSide != Side.PLAYER) return
        val decision = runCatching {
            decideHexTap(
                state = st,
                ui = battleUi,
                highlights = highlights,
                hex = hex,
                catalog = catalog,
                targetName = { h -> targetNameAt(st, h, catalog) },
                preview = { unitId, target ->
                    runCatching { Rules.previewAttack(st, unitId, target, catalog) }.getOrNull()
                },
            )
        }.getOrNull() ?: return

        when (decision) {
            is TapDecision.SelectUnit -> {
                battleUi = battleUi.copy(
                    selectedUnitId = decision.unitId,
                    selectedAbilityId = null,
                    interactMode = false,
                    pendingConfirm = null,
                )
                battleNotice = null
                refreshHighlights()
            }
            is TapDecision.Deselect -> {
                if (st.activeUnitId == null) {
                    battleUi = battleUi.copy(
                        selectedUnitId = null,
                        selectedAbilityId = null,
                        interactMode = false,
                        pendingConfirm = null,
                    )
                    refreshHighlights()
                }
            }
            is TapDecision.Confirm -> {
                battleUi = battleUi.copy(pendingConfirm = decision.pending)
                battleNotice = null
            }
            is TapDecision.Apply -> performPlayerAction(decision.action)
            TapDecision.Ignore -> Unit
        }
    }

    /** Sélectionne une unité à activer (liste de l'unité active). */
    fun selectUnit(unitId: Int) {
        val st = battleState ?: return
        if (aiThinking || st.outcome != null || st.pending != null) return
        if (st.activeSide != Side.PLAYER || st.activeUnitId != null) return
        if (unitId !in highlights.activatableUnitIds) return
        battleUi = battleUi.copy(
            selectedUnitId = if (battleUi.selectedUnitId == unitId) null else unitId,
            selectedAbilityId = null,
            interactMode = false,
            pendingConfirm = null,
        )
        battleNotice = null
        refreshHighlights()
    }

    /** Active ou désactive le ciblage d'une aptitude de l'unité qui agit. */
    fun toggleAbility(abilityId: String) {
        val st = battleState ?: return
        if (aiThinking || st.outcome != null || st.pending != null) return
        if (st.activeSide != Side.PLAYER) return
        val unitId = st.activeUnitId ?: battleUi.selectedUnitId ?: return
        val unit = st.units[unitId]?.takeIf { it.alive } ?: return

        if (battleUi.selectedAbilityId == abilityId && battleUi.pendingConfirm == null) {
            battleUi = battleUi.copy(selectedAbilityId = null, interactMode = false, pendingConfirm = null)
            battleNotice = null
            refreshHighlights()
            return
        }
        val def = catalog.abilities[abilityId] ?: return
        val cooldown = unit.cooldowns[abilityId] ?: 0
        if (cooldown > 0) {
            battleNotice = "Aptitude en recharge ($cooldown manche${if (cooldown > 1) "s" else ""})."
            return
        }
        val pa = runCatching { Rules.paAvailable(st, unitId) }.getOrDefault(0)
        if (pa < def.costPa) {
            battleNotice = "Points d'action insuffisants."
            return
        }
        battleNotice = null
        battleUi = if (def.selfOnly) {
            battleUi.copy(
                selectedAbilityId = null,
                interactMode = false,
                pendingConfirm = PendingConfirmation.Ability(
                    abilityAction = Action.UseAbility(unitId, abilityId, unit.pos),
                    targetHex = unit.pos,
                    abilityName = def.name.fr,
                    targetName = unit.displayName(catalog),
                    description = def.description.fr,
                ),
            )
        } else {
            battleUi.copy(selectedAbilityId = abilityId, interactMode = false, pendingConfirm = null)
        }
        refreshHighlights()
    }

    /** Annule le ciblage ou la confirmation en cours. */
    fun cancelTargeting() {
        if (aiThinking) return
        battleUi = battleUi.copy(selectedAbilityId = null, interactMode = false, pendingConfirm = null)
        battleNotice = null
        refreshHighlights()
    }

    /** Bouton « Interagir » : applique directement s'il n'y a qu'une cible, sinon passe en mode ciblage. */
    fun onInteractPressed() {
        val st = battleState ?: return
        if (aiThinking || st.outcome != null || st.pending != null) return
        if (st.activeSide != Side.PLAYER) return
        val unitId = st.activeUnitId ?: battleUi.selectedUnitId ?: return
        val targets = highlights.interactTargets
        if (targets.isEmpty()) return
        if (targets.size == 1) {
            performPlayerAction(Action.Interact(unitId, targets.first()))
        } else {
            battleUi = battleUi.copy(interactMode = true, selectedAbilityId = null, pendingConfirm = null)
            battleNotice = null
            refreshHighlights()
        }
    }

    /** Termine l'activation de l'unité active (ou saute celle d'une unité étourdie sélectionnée). */
    fun onEndActivation() {
        val st = battleState ?: return
        if (aiThinking || st.outcome != null || st.pending != null) return
        if (st.activeSide != Side.PLAYER) return
        val unitId = st.activeUnitId ?: battleUi.selectedUnitId ?: return
        performPlayerAction(Action.EndActivation(unitId))
    }

    fun onConfirmPending() {
        val pending = battleUi.pendingConfirm ?: return
        performPlayerAction(pending.action)
    }

    fun onCancelPending() {
        if (aiThinking) return
        battleUi = battleUi.copy(pendingConfirm = null)
        battleNotice = null
    }

    fun onReactionChosen(option: ReactionOption) {
        performPlayerAction(Action.React(option.unitId, option.type))
    }

    fun onDeclineReaction() {
        performPlayerAction(Action.DeclineReaction)
    }

    /** Applique une action du joueur via la session, journalise, puis relance l'IA si nécessaire. */
    fun performPlayerAction(action: Action) {
        if (aiThinking) return
        val s = session ?: return
        if (s.state.outcome != null) return
        battleUi = battleUi.copy(pendingConfirm = null)
        val before = s.state
        registerNames(before)
        val result = runCatching { s.apply(action) }.getOrNull()
        if (result == null) {
            battleNotice = "Action impossible."
            return
        }
        if (!result.ok) {
            battleNotice = result.error?.let { "Action impossible : ${it.label()}" } ?: "Action impossible."
            return
        }
        battleNotice = null
        result.state?.let(::registerNames)
        appendEvents(result.events, result.state ?: before)
        // Journal de rejeu : l'action du joueur est enregistrée avant toute décision IA.
        recordAction(action)
        val st = s.state
        battleUi = resetUiAfterAction(battleUi, st)
        syncFromSession()
        if (st.outcome != null) {
            finishBattle()
            return
        }
        // Checkpoint immédiat : une mort du processus pendant la réflexion de l'IA reprend ici.
        persistCheckpoint()
        // Tutoriel : l'IA attend que le joueur ait lu l'étape « tour adverse » avant d'agir.
        if (tutorialBattle && tutorialCoach?.shouldDeferAi(st) == true) {
            aiStartDeferred = true
            return
        }
        runAiAsync()
    }

    fun toggleLog() {
        battleUi = battleUi.copy(showLog = !battleUi.showLog)
    }

    fun dismissBattleNotice() {
        battleNotice = null
    }

    // ---------------------------------------------------------------------------------------------
    // Transformation de la carte
    // ---------------------------------------------------------------------------------------------

    fun onMapSizeChanged(width: Int, height: Int) {
        mapViewWidth = width.toFloat()
        mapViewHeight = height.toFloat()
    }

    /** Pinch-zoom et glissement : le point sous [centroid] reste fixe pendant le zoom. */
    fun transformMap(centroid: Offset, pan: Offset, zoomChange: Float) {
        val old = mapZoom
        if (old <= 0f || zoomChange <= 0f) return
        val target = (old * zoomChange).coerceIn(MIN_ZOOM, MAX_ZOOM)
        val ratio = target / old
        mapPanX = centroid.x - (centroid.x - mapPanX) * ratio + pan.x
        mapPanY = centroid.y - (centroid.y - mapPanY) * ratio + pan.y
        mapZoom = target
    }

    private fun mapCenter(): Offset {
        val w = if (mapViewWidth > 0f) mapViewWidth else 1080f
        val h = if (mapViewHeight > 0f) mapViewHeight else 1080f
        return Offset(w / 2f, h / 2f)
    }

    fun zoomIn() {
        transformMap(mapCenter(), Offset.Zero, 1.25f)
    }

    fun zoomOut() {
        transformMap(mapCenter(), Offset.Zero, 0.8f)
    }

    fun resetMapTransform() {
        mapZoom = 1f
        mapPanX = 0f
        mapPanY = 0f
    }

    // ---------------------------------------------------------------------------------------------
    // Abandon et fin de bataille
    // ---------------------------------------------------------------------------------------------

    fun requestAbandon() {
        showAbandonDialog = true
    }

    fun dismissAbandonDialog() {
        showAbandonDialog = false
    }

    /** Abandonne la bataille en cours sans modifier la campagne. */
    fun abandonBattle() {
        showAbandonDialog = false
        val origin = battleOrigin
        aiJob?.cancel()
        aiJob = null
        battleSerial++
        session = null
        battleState = null
        battleUi = BattleUiState()
        highlights = BattleHighlights()
        reactionOptions = emptyList()
        objectives = emptyList()
        aiThinking = false
        battleNotice = null
        clearTutorialState()
        // Abandonner une mission de campagne invalide sa reprise (aucune récompense appliquée).
        val wasCampaign = origin is BattleOrigin.CampaignMission
        preparedResume = null
        pendingResume = null
        battleAttemptId = null
        missionRewardSettled = false
        if (wasCampaign) {
            removeCheckpoint()
        } else {
            checkpointTracking = false
            checkpointActions.clear()
        }
        when (origin) {
            is BattleOrigin.CampaignMission -> openCampaign()
            is BattleOrigin.SkirmishBattle, BattleOrigin.Tutorial, null -> screen = AppScreen.Home
        }
    }

    /**
     * Enregistre la campagne et solde la tentative de façon atomique : campagne mise à jour,
     * checkpoint effacé et identifiant de tentative récompensée écrit ensemble. Ainsi un processus
     * tué juste après la validation ne peut ni rejouer la récompense ni reproposer la bataille.
     */
    private fun commitMissionResult(attemptId: String?): Boolean {
        val json = runCatching { CampaignIo.encode(campaign) }.getOrNull()
        if (json == null) {
            storageError = MSG_SAVE_FAILED
            return false
        }
        val entries: Array<Pair<String, String?>> = if (attemptId != null) {
            arrayOf(
                KEY_CAMPAIGN to json,
                KEY_CHECKPOINT to null,
                KEY_LAST_REWARDED_ATTEMPT to attemptId,
            )
        } else {
            arrayOf(KEY_CAMPAIGN to json, KEY_CHECKPOINT to null)
        }
        val ok = runCatching { store.write(*entries) }.getOrDefault(false)
        if (!ok) {
            storageError = MSG_SAVE_FAILED
            return false
        }
        hasSave = true
        if (storageError == MSG_SAVE_FAILED) storageError = null
        return true
    }

    /** Calcule le résultat (butin, XP, sauvegarde) et bascule sur l'écran de résultat. */
    internal fun finishBattle() {
        val s = session ?: return
        val st = s.state
        val outcome = st.outcome ?: return
        val origin = battleOrigin
        val victory = outcome == BattleOutcome.VICTORY
        val stats = st.stats.values
        var summary = BattleResultSummary(
            victory = victory,
            title = when (origin) {
                is BattleOrigin.CampaignMission -> origin.mission.title.fr
                is BattleOrigin.SkirmishBattle ->
                    "Escarmouche — ${origin.config.playerFaction.shortLabel()} contre ${origin.config.enemyFaction.shortLabel()}"
                BattleOrigin.Tutorial -> TutorialScenario.RESULT_TITLE
                null -> "Bataille"
            },
            campaignMode = origin is BattleOrigin.CampaignMission,
            rounds = st.round,
            totalDamage = stats.sumOf { it.damageDealt },
            kills = stats.sumOf { it.kills },
            skirmishConfig = (origin as? BattleOrigin.SkirmishBattle)?.config,
            missionId = when (origin) {
                is BattleOrigin.CampaignMission -> origin.mission.id
                BattleOrigin.Tutorial -> st.missionId
                else -> null
            },
            tutorialMode = origin == BattleOrigin.Tutorial,
        )
        if (origin == BattleOrigin.Tutorial) {
            // Tutoriel : aucune récompense, aucune sauvegarde de campagne, seul le drapeau
            // « tutoriel réussi » est mémorisé en cas de victoire.
            if (victory) markTutorialDone()
        }
        if (origin is BattleOrigin.CampaignMission) {
            val attemptId = battleAttemptId
            val alreadyRewarded = missionRewardSettled ||
                BattleCheckpointIo.isAlreadyRewarded(lastRewardedAttemptId, attemptId)
            if (alreadyRewarded) {
                // Idempotence : le résultat de cette tentative a déjà été appliqué (double appel
                // ou rejeu d'une tentative soldée). On ne touche ni à la campagne ni au stockage.
                if (resultSummary != null) return
                summary = summary.copy(note = MSG_ALREADY_REWARDED)
                checkpointTracking = false
                checkpointActions.clear()
            } else {
                val result = runCatching {
                    CampaignRules.applyMissionResult(catalog, campaign, origin.mission, st)
                }.getOrNull()
                if (result != null) {
                    campaign = result.state
                    // Solde atomique : campagne + suppression du checkpoint + tentative récompensée.
                    val committed = commitMissionResult(attemptId)
                    if (attemptId != null) {
                        missionRewardSettled = true
                        if (committed) lastRewardedAttemptId = attemptId
                    }
                    val rosterById = campaign.roster.associateBy { it.id }
                    val xp = result.xpGains.map { gain ->
                        val member = rosterById[gain.unitId]
                        XpDisplay(
                            unitId = gain.unitId,
                            name = member?.displayName(catalog) ?: "Unité #${gain.unitId}",
                            xp = gain.xp,
                            newLevel = gain.newLevel,
                            leveledUp = gain.leveledUp,
                        )
                    }
                    summary = summary.copy(
                        credits = result.creditsGained,
                        alloys = result.alloysGained,
                        cores = result.coresGained,
                        xpGains = xp,
                        note = if (committed) null else "Résultat de mission non enregistré.",
                    )
                } else {
                    summary = summary.copy(note = "Résultat de mission non enregistré.")
                }
                checkpointTracking = false
                checkpointActions.clear()
                battleAttemptId = null
                preparedResume = null
                pendingResume = null
            }
            selectedMissionIndex = campaign.missionIndex.coerceIn(0, lastMissionIndex())
            selectedRosterUnitId = campaign.roster.firstOrNull()?.id
        }
        aiThinking = false
        resultSummary = summary
        screen = AppScreen.Result
    }

    /** Retour depuis l'écran de résultat : campagne, tutoriel ou menu principal. */
    fun goResultBack() {
        val summary = resultSummary
        when {
            summary?.campaignMode == true -> openCampaign()
            summary?.tutorialMode == true -> goHome()
            else -> {
                clearTutorialState()
                screen = AppScreen.Home
            }
        }
    }

    /** Rejoue l'escarmouche avec la même configuration (même carte). */
    fun replaySkirmish() {
        val config = resultSummary?.skirmishConfig ?: return
        skirmishConfig = config
        launchSkirmish()
    }

    /** Ouvre l'écran de configuration d'escarmouche avec une nouvelle graine. */
    fun openSkirmishFromResult() {
        val config = resultSummary?.skirmishConfig
        if (config != null) {
            skirmishConfig = SkirmishConfig(config.playerFaction, config.enemyFaction, config.difficulty, randomSeed())
        }
        skirmishError = null
        screen = AppScreen.Skirmish
    }

    internal companion object {
        const val PREFS_NAME = "initiative_campaign"
        const val KEY_CAMPAIGN = "campaign_json_v1"
        const val KEY_TUTORIAL_DONE = "tutorial_done"

        /** Checkpoint versionné de la bataille de campagne en cours (voir `BattleCheckpoint`). */
        const val KEY_CHECKPOINT = "battle_checkpoint_v1"

        /** Identifiant de la dernière tentative de mission dont la récompense a été appliquée. */
        const val KEY_LAST_REWARDED_ATTEMPT = "last_rewarded_attempt"
        const val MSG_RESUME_UNAVAILABLE = "Reprise de la bataille indisponible"
        const val MSG_ALREADY_REWARDED =
            "Récompense déjà appliquée pour cette bataille : la reprise n'est plus proposée."
        const val MSG_CHECKPOINT_UNAVAILABLE =
            "Sauvegarde de la bataille impossible : la reprise après fermeture n'est plus disponible."
        const val MSG_LOAD_FAILED =
            "Lecture de la sauvegarde locale impossible : une nouvelle campagne est proposée."
        const val MSG_SAVE_INVALID =
            "Sauvegarde locale illisible ou invalide : une nouvelle campagne est proposée."
        const val MSG_SAVE_FAILED =
            "Écriture de la sauvegarde locale impossible : la progression récente n'est pas enregistrée."
        const val MAX_LOG_LINES = 300
        const val MAX_AI_STEPS = 2000
        const val MIN_ZOOM = 0.85f
        const val MAX_ZOOM = 4f
    }
}
