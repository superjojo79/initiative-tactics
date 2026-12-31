package io.github.superjojo79.initiative.ui

import io.github.superjojo79.initiative.engine.campaign.RosterUnit
import io.github.superjojo79.initiative.engine.model.BattleState
import io.github.superjojo79.initiative.engine.model.GameEvent
import io.github.superjojo79.initiative.engine.model.Side

/**
 * Logique pure du tutoriel interactif : scénario joué, étapes, textes du coach et machine
 * d'avancement. Aucune dépendance Android : testable sur JVM avec des [BattleState] réels.
 */

/**
 * Scénario du tutoriel : première mission du catalogue (« Avant-poste silencieux ») jouée avec le
 * trio de départ de la campagne et une IA recrue. Déterministe : même carte, mêmes unités.
 */
object TutorialScenario {

    /** Titre affiché sur l'écran de résultat du tutoriel. */
    const val RESULT_TITLE: String = "Tutoriel — Avant-poste silencieux"

    // Identifiants d'archétypes du trio de départ (miroir de `ArchetypeIds`, interne au moteur).
    private const val ARCHETYPE_LEGIONNAIRE = "legionnaire"
    private const val ARCHETYPE_SAPEUR = "sapeur"
    private const val ARCHETYPE_ECLAIREUR = "eclaireur"

    /**
     * Roster de départ, identique à celui de `CampaignRules.newCampaign` :
     * Légionnaire (chef), Sapeur et Éclaireur. Aucune progression de campagne n'est lue ni écrite.
     */
    fun roster(): List<RosterUnit> = listOf(
        RosterUnit(id = 0, archetypeId = ARCHETYPE_LEGIONNAIRE),
        RosterUnit(id = 1, archetypeId = ARCHETYPE_SAPEUR),
        RosterUnit(id = 2, archetypeId = ARCHETYPE_ECLAIREUR),
    )
}

// Jalons observés, du moins avancé au plus avancé. Les niveaux sont strictement croissants : un
// jalon plus avancé valide implicitement toutes les étapes guidées précédentes.
private const val MILESTONE_NONE = 0
private const val MILESTONE_SELECTED = 1
private const val MILESTONE_MOVED = 2
private const val MILESTONE_ATTACK = 3
private const val MILESTONE_ACTIVATION_ENDED = 4
private const val MILESTONE_ENEMY_TURN = 5
private const val MILESTONE_ENEMY_TURN_OVER = 6

/**
 * Étapes du tutoriel, dans l'ordre de progression.
 *
 * @property guided `true` pour une étape validée automatiquement par une action réelle du joueur,
 *   `false` pour une étape d'information qui avance sur « Continuer ».
 */
enum class TutorialStep(val guided: Boolean) {
    /** Présentation de l'objectif et des trois unités. */
    INTRO(guided = false),

    /** Le joueur sélectionne (active) une de ses unités. */
    SELECT_UNIT(guided = true),

    /** Le joueur déplace une de ses unités. */
    MOVE(guided = true),

    /** Le joueur résout une attaque (hors attaque déclenchée par une réaction). */
    ATTACK(guided = true),

    /** L'activation du joueur se termine (PA épuisés ou bouton « Terminer l'activation »). */
    PA_END(guided = true),

    /** Tour adverse : réserve de réactions et fenêtre de réaction (l'IA attend « Continuer »). */
    ENEMY_REACTIONS(guided = false),

    /** Panorama du terrain et des éléments, affiché au retour du tour du joueur. */
    ENVIRONMENT(guided = false),

    /** Message final : la mission se termine librement. */
    FREE_PLAY(guided = false),
    ;

    /** Titre court affiché en tête du panneau coach. */
    val title: String
        get() = when (this) {
            INTRO -> "Bienvenue dans Initiative"
            SELECT_UNIT -> "Activez une unité"
            MOVE -> "Déplacez-vous"
            ATTACK -> "Attaquez une cible"
            PA_END -> "Terminez l'activation"
            ENEMY_REACTIONS -> "Le tour adverse"
            ENVIRONMENT -> "Le terrain et les éléments"
            FREE_PLAY -> "À vous de jouer"
        }

    /** Corps du message : 2 à 4 phrases courtes, sans jargon. */
    val body: String
        get() = when (this) {
            INTRO ->
                "Objectif : éliminer les trois Xylar. Vous commandez un trio : le Légionnaire (ligne), " +
                    "le Sapeur (soutien) et l'Éclaireur (tireur mobile). Chaque unité agit à votre tour, " +
                    "l'une après l'autre."
            SELECT_UNIT ->
                "Touchez une de vos unités, sur la carte ou dans la liste en bas, pour l'activer. " +
                    "Une unité activée dispose de 2 points d'action (PA) pour se déplacer, attaquer ou " +
                    "utiliser une aptitude."
            MOVE ->
                "Les cases bleues coûtent 1 PA : touchez-en une pour y déplacer l'unité active. " +
                    "Le couvert retire 2 dégâts par point, la hauteur en accorde 1, et les débris " +
                    "bloquent le passage."
            ATTACK ->
                "Les cibles rouges sont à portée : touchez-en une pour voir l'aperçu des dégâts au " +
                    "pire cas, réaction défensive adverse comprise, puis « Confirmer » ou « Annuler »."
            PA_END ->
                "Chaque unité n'agit qu'une fois par manche. Quand elle a fini, touchez « Terminer " +
                    "l'activation » ; sans PA restants, elle s'arrête toute seule."
            ENEMY_REACTIONS ->
                "L'adversaire agit à son tour. Vous avez 3 points de réaction par manche, à dépenser " +
                    "pendant ce tour : tir de garde 1 pt, esquive 1 pt (−2 dégâts), riposte 2 pts, " +
                    "brouillage 1 pt, bouclier d'urgence 1 pt, embuscade 2 pts. Quand il s'approche à " +
                    "portée ou vous attaque, choisissez une réaction dans la fenêtre, ou « Ne rien " +
                    "faire » pour garder vos points."
            ENVIRONMENT ->
                "Le plasma brûle les unités qui s'y arrêtent, les spores empoisonnent et les explosifs " +
                    "déclenchent des réactions en chaîne. Les consoles et les tourelles peuvent être " +
                    "utilisées ou capturées, et le vide ne se franchit que par les ponts. Le couvert " +
                    "retire 2 dégâts par point et la hauteur en accorde 1 en plus."
            FREE_PLAY ->
                "Vous connaissez l'essentiel : terminez la mission librement. En cas de doute, touchez " +
                    "une cible pour revoir l'aperçu des dégâts ou ouvrez le « Journal » pour relire les " +
                    "événements. Bonne bataille !"
        }

    /** Action attendue du joueur pour une étape guidée (`null` pour une étape d'information). */
    val actionHint: String?
        get() = when (this) {
            SELECT_UNIT -> "Touchez une unité bleue, sur la carte ou dans la liste."
            MOVE -> "Touchez une case bleue proche des ennemis pour vous déplacer."
            ATTACK -> "Touchez une cible rouge, puis confirmez l'attaque."
            PA_END -> "Touchez « Terminer l'activation » quand l'unité a fini."
            else -> null
        }

    /** Libellé du bouton principal des étapes d'information, ou `null` pour une étape guidée. */
    val buttonLabel: String?
        get() = when (this) {
            INTRO, ENEMY_REACTIONS, ENVIRONMENT -> "Continuer"
            FREE_PLAY -> "Compris"
            else -> null
        }

    /** `true` quand le bouton de l'étape referme le coach (message final) au lieu d'avancer. */
    val buttonIsDismiss: Boolean
        get() = this == FREE_PLAY

    /** Niveau de jalon qui valide cette étape guidée (`Int.MAX_VALUE` pour une étape d'information). */
    internal val requiredMilestone: Int
        get() = when (this) {
            SELECT_UNIT -> MILESTONE_SELECTED
            MOVE -> MILESTONE_MOVED
            ATTACK -> MILESTONE_ATTACK
            PA_END -> MILESTONE_ACTIVATION_ENDED
            else -> Int.MAX_VALUE
        }

    /** Étape suivante ; la dernière étape reste stable (bornes d'index). */
    fun nextStep(): TutorialStep {
        val all = entries
        return if (ordinal < all.lastIndex) all[ordinal + 1] else this
    }
}

/**
 * État immuable du coach de tutoriel.
 *
 * Le coach n'agit jamais sur la partie : il observe l'état de bataille, l'état d'interface et les
 * événements moteur, puis fait avancer l'étape courante. Les étapes guidées se valident seules dès
 * que leur jalon (ou un jalon plus avancé) est observé ; les étapes d'information avancent sur
 * [next]. Le coach s'arrête dès que la bataille a un résultat ([ended]) ou quand le joueur l'a passé
 * ([dismissed]).
 *
 * Le panneau [panelVisible] n'apparaît pas au même moment que le changement d'étape :
 * - [TutorialStep.ENEMY_REACTIONS] attend le premier tour adverse réel ([enemyTurnSeen]) ; c'est
 *   cette étape, encore non acquittée, qui retient le démarrage de l'IA ([shouldDeferAi]) ;
 * - [TutorialStep.ENVIRONMENT] attend le retour au tour du joueur après ce tour adverse
 *   ([MILESTONE_ENEMY_TURN_OVER]).
 *
 * @property step Étape courante.
 * @property maxMilestone Plus haut jalon observé depuis le début (strictement monotone).
 * @property enemyTurnSeen `true` dès qu'un état avec le camp adverse actif a été observé.
 * @property ended `true` dès qu'un camp a gagné ou perdu.
 * @property dismissed `true` quand le joueur a touché « Passer le tutoriel ».
 */
data class TutorialCoach(
    val step: TutorialStep = TutorialStep.INTRO,
    val maxMilestone: Int = MILESTONE_NONE,
    val enemyTurnSeen: Boolean = false,
    val ended: Boolean = false,
    val dismissed: Boolean = false,
) {

    /** Nombre total d'étapes du tutoriel. */
    val totalSteps: Int get() = TutorialStep.entries.size

    /** Index de l'étape courante, à partir de 1 (pour l'affichage « étape i/n »). */
    val stepIndex: Int get() = step.ordinal + 1

    /** `true` tant que le coach n'est ni passé ni arrêté par la fin de bataille. */
    val isActive: Boolean get() = !ended && !dismissed

    /** `true` quand le coach a fini son rôle (passé par le joueur ou bataille terminée). */
    val isFinished: Boolean get() = ended || dismissed

    /**
     * `true` si le panneau coach doit être affiché. L'étape [TutorialStep.ENEMY_REACTIONS] n'apparaît
     * qu'au premier tour adverse et [TutorialStep.ENVIRONMENT] seulement au retour du tour du joueur.
     */
    val panelVisible: Boolean
        get() = isActive && when (step) {
            TutorialStep.ENEMY_REACTIONS -> enemyTurnSeen
            TutorialStep.ENVIRONMENT -> maxMilestone >= MILESTONE_ENEMY_TURN_OVER
            else -> true
        }

    /**
     * `true` tant que le coach doit encore présenter l'étape [TutorialStep.ENEMY_REACTIONS] : l'IA ne
     * doit pas commencer son tour d'activation avant que le joueur n'ait lu cette étape.
     */
    fun holdsEnemyBriefing(): Boolean =
        isActive && step.ordinal in TutorialStep.SELECT_UNIT.ordinal..TutorialStep.ENEMY_REACTIONS.ordinal

    /**
     * `true` quand le démarrage de l'IA doit être retenu : c'est son tour d'activation, aucune
     * décision n'est en attente et l'étape [TutorialStep.ENEMY_REACTIONS] est affichée sans avoir
     * été acquittée par « Continuer ». L'IA reprend dès que [next] ou [skip] fait sortir de cette
     * étape.
     */
    fun shouldDeferAi(state: BattleState): Boolean =
        isActive &&
            step == TutorialStep.ENEMY_REACTIONS &&
            panelVisible &&
            state.outcome == null &&
            state.pending == null &&
            state.activeSide == Side.ENEMY

    /**
     * Observe un nouvel état de bataille et retourne un coach mis à jour (jamais de régression).
     *
     * @param state État moteur courant (après application des actions).
     * @param ui État d'interface courant (sélection, ciblage…).
     * @param events Événements moteur produits depuis la dernière observation.
     */
    fun observe(state: BattleState, ui: BattleUiState, events: List<GameEvent>): TutorialCoach {
        if (!isActive) return this
        if (state.outcome != null) return copy(ended = true)

        var level = maxMilestone
        var enemySeen = enemyTurnSeen

        // Unité joueur sélectionnée ou en cours d'activation.
        val selectedId = ui.selectedUnitId
        if (selectedId != null && state.units[selectedId]?.let { it.alive && it.side == Side.PLAYER } == true) {
            level = maxOf(level, MILESTONE_SELECTED)
        }
        val activeId = state.activeUnitId
        if (state.activeSide == Side.PLAYER &&
            activeId != null &&
            state.units[activeId]?.side == Side.PLAYER
        ) {
            level = maxOf(level, MILESTONE_SELECTED)
        }

        // Tour adverse : le camp actif est l'adversaire, ou un événement implique une unité adverse.
        if (state.activeSide == Side.ENEMY) {
            enemySeen = true
            level = maxOf(level, MILESTONE_ENEMY_TURN)
        }

        for (event in events) {
            when (event) {
                is GameEvent.ActivationStarted -> {
                    when (state.units[event.unitId]?.side) {
                        Side.PLAYER -> level = maxOf(level, MILESTONE_SELECTED)
                        Side.ENEMY -> level = maxOf(level, MILESTONE_ENEMY_TURN)
                        null -> Unit
                    }
                }
                is GameEvent.UnitMoved -> {
                    when (state.units[event.unitId]?.side) {
                        Side.PLAYER -> level = maxOf(level, MILESTONE_MOVED)
                        Side.ENEMY -> level = maxOf(level, MILESTONE_ENEMY_TURN)
                        null -> Unit
                    }
                }
                is GameEvent.AttackResolved -> {
                    val attackerSide = state.units[event.attackerId]?.side
                    // Une attaque déclenchée par une réaction (garde, riposte, embuscade) ne compte
                    // pas comme l'étape « attaquer ».
                    if (attackerSide == Side.PLAYER && !event.isReaction) {
                        level = maxOf(level, MILESTONE_ATTACK)
                    }
                    if (attackerSide == Side.ENEMY) level = maxOf(level, MILESTONE_ENEMY_TURN)
                }
                is GameEvent.ActivationEnded -> {
                    when (state.units[event.unitId]?.side) {
                        Side.PLAYER -> level = maxOf(level, MILESTONE_ACTIVATION_ENDED)
                        Side.ENEMY -> level = maxOf(level, MILESTONE_ENEMY_TURN)
                        null -> Unit
                    }
                }
                is GameEvent.ReactionUsed -> {
                    if (state.units[event.unitId]?.side == Side.ENEMY) {
                        level = maxOf(level, MILESTONE_ENEMY_TURN)
                    }
                }
                is GameEvent.ReactionDeclined -> {
                    if (event.side == Side.ENEMY) level = maxOf(level, MILESTONE_ENEMY_TURN)
                }
                else -> Unit
            }
        }

        // Retour au tour du joueur après un tour adverse réellement commencé et sans décision en
        // attente : le tour adverse est terminé, l'étape « terrain » pourra s'afficher.
        if (enemySeen && state.activeSide == Side.PLAYER && state.pending == null) {
            level = maxOf(level, MILESTONE_ENEMY_TURN_OVER)
        }

        val updated = if (level > maxMilestone || enemySeen != enemyTurnSeen) {
            copy(maxMilestone = level, enemyTurnSeen = enemySeen)
        } else {
            this
        }
        return updated.advanceGuided()
    }

    /**
     * « Continuer » : fait avancer les étapes d'information. Sans effet sur une étape guidée, une
     * étape finale déjà atteinte ou un coach inactif.
     */
    fun next(): TutorialCoach {
        if (!isActive) return this
        if (step.guided) return this
        val nextStep = step.nextStep()
        if (nextStep == step) return this
        return copy(step = nextStep).advanceGuided()
    }

    /**
     * « Passer le tutoriel » : masque le coach sans toucher à la partie. L'étape passe à
     * [TutorialStep.FREE_PLAY] et le coach est marqué [dismissed].
     */
    fun skip(): TutorialCoach {
        if (ended) return this
        return copy(step = TutorialStep.FREE_PLAY, dismissed = true)
    }

    /** Fait défiler les étapes guidées déjà satisfaites par le plus haut jalon observé. */
    private fun advanceGuided(): TutorialCoach {
        var current = step
        var guard = 0
        while (current.guided && maxMilestone >= current.requiredMilestone && guard < totalSteps) {
            val next = current.nextStep()
            if (next == current) break
            current = next
            guard++
        }
        return if (current == step) this else copy(step = current)
    }
}
