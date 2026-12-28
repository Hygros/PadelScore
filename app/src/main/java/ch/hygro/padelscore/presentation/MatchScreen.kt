package ch.hygro.padelscore.presentation

import android.app.Activity
import android.content.Context
import android.os.SystemClock
import android.text.format.DateFormat
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.AmbientMode
import androidx.wear.compose.foundation.AmbientTickEffect
import androidx.wear.compose.foundation.LocalAmbientModeManager
import androidx.wear.compose.material3.Text
import ch.hygro.padelscore.R
import ch.hygro.padelscore.billing.SupporterBillingState
import ch.hygro.padelscore.health.FitnessTrackingService
import ch.hygro.padelscore.logic.MatchCorrection
import ch.hygro.padelscore.logic.MatchPause
import ch.hygro.padelscore.logic.PadelScoreEngine
import ch.hygro.padelscore.logic.ServeCalculator
import ch.hygro.padelscore.minigame.PadelPongScreen
import ch.hygro.padelscore.model.MatchHistoryEntry
import ch.hygro.padelscore.model.MatchPhase
import ch.hygro.padelscore.model.MatchState
import ch.hygro.padelscore.model.PlayerNames
import ch.hygro.padelscore.model.PlayerSlot
import ch.hygro.padelscore.model.PointStake
import ch.hygro.padelscore.model.ServiceCourt
import ch.hygro.padelscore.model.Team
import ch.hygro.padelscore.presentation.theme.ColorTeamOpponent
import ch.hygro.padelscore.presentation.theme.ColorTeamUs
import ch.hygro.padelscore.storage.MatchHistoryRepository
import ch.hygro.padelscore.storage.MatchRepository
import ch.hygro.padelscore.storage.PlayerNamesRepository
import ch.hygro.padelscore.storage.SettingsRepository
import ch.hygro.padelscore.vibration.HapticFeedbackManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Date
import kotlin.time.Duration.Companion.milliseconds

private const val PADEL_INPUT_LOG_TAG = "PadelInput"

/**
 * Root composable of the watch UI. It owns the match state and the undo history and decides
 * which screen is shown.
 *
 * Screens are selected by the `show*` flags through early returns further down. The order of
 * those checks matters because several flags can be true at once (for example
 * `showConfiguration` together with `showPadelPong`).
 */
@Composable
fun PadelScoreContent(
    supporterBillingState: SupporterBillingState,
    resumeFromOngoing: Boolean,
    onResumeFromOngoingHandled: () -> Unit,
    onRefreshSupporterPurchases: () -> Unit,
    onLaunchSupporterPurchase: (Activity) -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val view = LocalView.current
    val hapticFeedbackManager = remember(view) {
        HapticFeedbackManager(view)
    }
    val coroutineScope = rememberCoroutineScope()
    val ambientModeManager = checkNotNull(LocalAmbientModeManager.current)
    val isAmbientMode = ambientModeManager.currentAmbientMode is AmbientMode.Ambient

    val matchRepository = remember(context) {
        MatchRepository(context.applicationContext)
    }
    val matchHistoryRepository = remember(context) {
        MatchHistoryRepository(context.applicationContext)
    }
    val settingsRepository = remember(context) {
        SettingsRepository(context.applicationContext)
    }
    val playerNamesRepository = remember(context) {
        PlayerNamesRepository(context.applicationContext)
    }
    val playerNames by playerNamesRepository.names.collectAsState()
    val initialSnapshot = remember { matchRepository.loadSnapshot() }
    val initialState = initialSnapshot.currentState

    var matchState by remember { mutableStateOf(initialState) }
    val initialPaused = initialState.pausedAtEpochMillis != null &&
        !PadelScoreEngine.isMatchFinished(initialState)
    var showPaused by remember { mutableStateOf(initialPaused) }
    var showResumePrompt by remember {
        mutableStateOf(!resumeFromOngoing && hasRunningSavedMatch(initialState) && !initialPaused)
    }
    var showConfiguration by remember {
        mutableStateOf(
            !hasRunningSavedMatch(initialState) && !matchHasStarted(initialState)
        )
    }
    val history = remember {
        mutableStateListOf<MatchState>().apply {
            addAll(initialSnapshot.undoHistory)
        }
    }
    var lastAcceptedPointAtMillis by remember { mutableLongStateOf(0L) }
    var showExitConfirmation by remember { mutableStateOf(false) }
    var showMatchHistory by remember { mutableStateOf(false) }
    var showCourtChange by remember { mutableStateOf(false) }
    var matchHistoryEntries by remember {
        mutableStateOf<List<MatchHistoryEntry>>(emptyList())
    }
    var showSupporter by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showPadelPong by remember { mutableStateOf(false) }
    var showServerCorrection by remember { mutableStateOf(false) }
    var showPointCorrection by remember { mutableStateOf(false) }
    var pendingFirstServerForUs by remember {
        mutableStateOf(initialState.nextServerForUs)
    }
    var pendingFirstServerForOpponent by remember {
        mutableStateOf(initialState.nextServerForOpponent)
    }
    var draftConfiguration by remember(settingsRepository) {
        mutableStateOf(
            settingsRepository.lastMatchConfiguration.value ?: initialState.configuration
        )
    }
    val bodySensorPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
        onResult = { permissions: Map<String, Boolean> ->
            val allGranted = permissions.entries.all { it.value }
            if (allGranted) {
                FitnessTrackingService.start(context, matchState.startedAtEpochMillis)
            } else {
                Log.d("FitnessTracker", "Body sensor permissions not granted")
            }
        }
    )

    fun updateMatch(newState: MatchState) {
        matchState = newState
        matchRepository.saveSnapshot(
            currentState = newState,
            undoHistory = history
        )
    }

    val matchFinished = PadelScoreEngine.isMatchFinished(matchState)

    fun saveCurrentStateToHistory() {
        history.add(matchState)
        if (history.size > MAX_HISTORY_SIZE) history.removeAt(0)
    }

    val saveMatchFailedMessage = stringResource(R.string.save_match_failed)
    val deleteMatchFailedMessage = stringResource(R.string.delete_match_failed)

    fun addPoint(team: Team) {
        if (PadelScoreEngine.isMatchFinished(matchState) || matchState.pausedAtEpochMillis != null) return

        val now = SystemClock.elapsedRealtime()
        if (now - lastAcceptedPointAtMillis < POINT_INPUT_LOCK_MILLIS) {
            if (Log.isLoggable(PADEL_INPUT_LOG_TAG, Log.DEBUG)) {
                Log.d(PADEL_INPUT_LOG_TAG, "point rejected: debounce team=$team")
            }
            return
        }
        if (Log.isLoggable(PADEL_INPUT_LOG_TAG, Log.DEBUG)) {
            Log.d(PADEL_INPUT_LOG_TAG, "point accepted team=$team ambient=$isAmbientMode")
        }

        val previousState = matchState
        val newState = PadelScoreEngine.awardPoint(previousState, team)
        val courtChange = ServeCalculator.isCourtChange(previousState, newState)

        val matchJustFinished = previousState.phase != MatchPhase.MATCH_FINISHED &&
            newState.phase == MatchPhase.MATCH_FINISHED
        if (matchJustFinished) {
            // The average heart rate is read from the service again for the stored match state
            // below; the two reads are deliberately kept separate.
            val completedState = newState.copy(averageHeartRate = FitnessTrackingService.averageHeartRate)
            try {
                matchHistoryRepository.saveCompletedMatch(completedState, completedState.averageHeartRate)
            } catch (exception: Exception) {
                Log.e("PadelScore", "Could not save completed match", exception)
                Toast.makeText(
                    context,
                    saveMatchFailedMessage,
                    Toast.LENGTH_LONG
                ).show()
                return
            }
        }

        lastAcceptedPointAtMillis = now
        saveCurrentStateToHistory()
        showCourtChange = courtChange
        updateMatch(
            if (matchJustFinished) {
                newState.copy(averageHeartRate = FitnessTrackingService.averageHeartRate)
            } else {
                newState
            }
        )
        performScoreHapticFeedback(
            previousState = previousState,
            newState = newState,
            manager = hapticFeedbackManager,
            scoringTeam = team,
            isCourtChange = courtChange
        )
    }

    // Pausing is not a scoring action; keep its accumulated time when undoing a point.
    fun restoreHistoryState(restored: MatchState): MatchState {
        return restored.copy(
            pausedAtEpochMillis = matchState.pausedAtEpochMillis,
            pausedDurationMillis = matchState.pausedDurationMillis
        )
    }

    fun undoLastPoint() {
        if (history.isNotEmpty()) {
            lastAcceptedPointAtMillis = 0L
            showCourtChange = false
            updateMatch(restoreHistoryState(history.removeAt(history.lastIndex)))
            hapticFeedbackManager.undo()
        }
    }

    fun endAndSaveMatch() {
        if (PadelScoreEngine.isMatchFinished(matchState) ||
            matchState.startedAtEpochMillis <= 0L
        ) return

        val now = System.currentTimeMillis()
        val stoppedState = MatchPause.finalizePause(matchState, now).copy(
            finishedAtEpochMillis = now,
            averageHeartRate = FitnessTrackingService.averageHeartRate
        )

        try {
            matchHistoryRepository.saveCompletedMatch(
                state = stoppedState,
                averageHeartRate = stoppedState.averageHeartRate,
                endedEarly = true
            )
        } catch (exception: Exception) {
            Log.e("PadelScore", "Could not save ended match", exception)
            Toast.makeText(
                context,
                saveMatchFailedMessage,
                Toast.LENGTH_LONG
            ).show()
            return
        }

        FitnessTrackingService.stop(context)
        history.clear()
        lastAcceptedPointAtMillis = 0L
        showCourtChange = false
        updateMatch(MatchState(configuration = stoppedState.configuration))
        showExitConfirmation = false
        showPaused = false
        showResumePrompt = false
        showConfiguration = true
    }

    fun resetMatch() {
        FitnessTrackingService.discard(context)
        val currentConfiguration = matchState.configuration
        lastAcceptedPointAtMillis = 0L
        showCourtChange = false
        history.clear()
        updateMatch(MatchState(configuration = currentConfiguration))
        showExitConfirmation = false
        showPaused = false
        showResumePrompt = false
        showConfiguration = true
    }

    val swipeGesturesEnabled by settingsRepository.swipeGesturesEnabled.collectAsState()
    val wristGesturesEnabled by settingsRepository.wristGesturesEnabled.collectAsState()
    val ambientModeEnabled by settingsRepository.ambientModeEnabled.collectAsState()
    val healthTrackingEnabled by settingsRepository.healthTrackingEnabled.collectAsState()

    val isActiveMatch = !showConfiguration && !showResumePrompt && !showPaused &&
            !showMatchHistory && !showSupporter && !showSettings && !showPadelPong &&
            !showPointCorrection && !matchFinished
    val isReducedDisplay = ambientModeEnabled && (
            isAmbientMode ||
                    (isActiveMatch && (activity as? MainActivity)?.wristLowered?.value == true)
            )

    DisposableEffect(activity, isActiveMatch, isAmbientMode, ambientModeEnabled) {
        val mainActivity = activity as? MainActivity
        mainActivity?.setWristDetectionEnabled(isActiveMatch && ambientModeEnabled && !isAmbientMode)
        mainActivity?.setKeepMatchScreenOn(isActiveMatch && !ambientModeEnabled)
        onDispose {
            mainActivity?.setWristDetectionEnabled(false)
            mainActivity?.setKeepMatchScreenOn(false)
        }
    }

    val currentAddPoint by androidx.compose.runtime.rememberUpdatedState(::addPoint)
    DisposableEffect(activity, isActiveMatch, isAmbientMode, wristGesturesEnabled, ambientModeEnabled) {
        val mainActivity = activity as? MainActivity
        val gesturesActive = isActiveMatch && wristGesturesEnabled && (!isAmbientMode || !ambientModeEnabled)
        mainActivity?.setWristGestureHandler(
            enabled = gesturesActive,
            onPoint = { team -> currentAddPoint(team) }
        )
        onDispose {
            mainActivity?.setWristGestureHandler(enabled = false, onPoint = null)
        }
    }

    LaunchedEffect(resumeFromOngoing) {
        if (resumeFromOngoing) {
            if (hasRunningSavedMatch(matchState)) {
                showResumePrompt = false
                showPaused = matchState.pausedAtEpochMillis != null &&
                    !PadelScoreEngine.isMatchFinished(matchState)
                showConfiguration = false
                showMatchHistory = false
                showSupporter = false
                showSettings = false
            }
            onResumeFromOngoingHandled()
        }
    }
    LaunchedEffect(matchHistoryRepository, showMatchHistory) {
        if (showMatchHistory) {
            matchHistoryEntries = withContext(Dispatchers.IO) {
                matchHistoryRepository.loadEntries()
            }
        }
    }
    LaunchedEffect(showConfiguration, showResumePrompt, showMatchHistory, showSupporter, showSettings) {
        if (showConfiguration && !showResumePrompt && !showMatchHistory && !showSupporter && !showSettings) {
            (activity as? MainActivity)?.requestNotificationsOnFirstStartScreen()
        }
    }
    // A saved match remains ongoing even when the resume prompt is visible.
    val hasOngoingMatch = !showConfiguration && !matchFinished &&
            (isActiveMatch || hasRunningSavedMatch(matchState))
    LaunchedEffect(hasOngoingMatch, matchState) {
        (activity as? MainActivity)?.updateOngoingMatch(hasOngoingMatch, matchState)
    }

    val isMatchRunning = !showConfiguration && !showResumePrompt && !matchFinished && matchState.startedAtEpochMillis > 0L
    val isPaused = matchState.pausedAtEpochMillis != null
    LaunchedEffect(isMatchRunning, isPaused, showResumePrompt, healthTrackingEnabled) {
        if (isMatchRunning && healthTrackingEnabled) {
            if (isPaused) {
                FitnessTrackingService.pause(context)
            } else {
                val missingPermissions = missingFitnessPermissions(context)
                if (missingPermissions.isEmpty()) {
                    FitnessTrackingService.start(context, matchState.startedAtEpochMillis)
                    FitnessTrackingService.resume(context)
                } else {
                    bodySensorPermissionsLauncher.launch(missingPermissions.toTypedArray())
                }
            }
        } else if (!showResumePrompt || !healthTrackingEnabled) {
            FitnessTrackingService.stop(context)
        }
    }

    // Do not cancel the ongoing notification in onPause or effect disposal.
    DisposableEffect(activity, isActiveMatch) {
        (activity as? MainActivity)?.setMatchQuietMode(isActiveMatch)
        onDispose { (activity as? MainActivity)?.setMatchQuietMode(false) }
    }
    var elapsedNowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    ambientModeManager.AmbientTickEffect {
        elapsedNowMillis = System.currentTimeMillis()
    }
    val elapsedTickerRunning = isActiveMatch &&
        matchState.startedAtEpochMillis > 0L &&
        matchState.pausedAtEpochMillis == null &&
        !matchFinished
    LaunchedEffect(elapsedTickerRunning, isReducedDisplay) {
        elapsedNowMillis = System.currentTimeMillis()
        if (!elapsedTickerRunning) return@LaunchedEffect
        while (true) {
            delay(if (isReducedDisplay) 15_000.milliseconds else 1_000.milliseconds)
            elapsedNowMillis = System.currentTimeMillis()
        }
    }
    val elapsedMillis = MatchPause.elapsedMillis(matchState, elapsedNowMillis)
    val elapsedText = formatElapsedMatchTime(elapsedMillis)
    val clockText = formatClock(context, elapsedNowMillis)
    val centerTimerText = "$clockText · $elapsedText"
    val elapsedMinutes = (elapsedMillis / 60_000L).coerceAtLeast(0L)
    val reducedElapsedText = if (elapsedMinutes >= 60L) {
        stringResource(R.string.hours_format, elapsedMinutes / 60L, elapsedMinutes % 60L)
    } else {
        stringResource(R.string.minutes_format, elapsedMinutes)
    }
    val reducedTimerText = "$clockText · $reducedElapsedText"

    if (showResumePrompt) {
        ResumeMatchScreen(
            matchState = matchState,
            onContinueMatch = { showResumePrompt = false },
            onDiscardMatch = {
                FitnessTrackingService.discard(context)
                val previousConfiguration = matchState.configuration
                history.clear()
                lastAcceptedPointAtMillis = 0L
                updateMatch(MatchState(configuration = previousConfiguration))
                showPaused = false
                showResumePrompt = false
                showConfiguration = true
            }
        )
        return
    }

    if (showSupporter) {
        BackHandler { showSupporter = false }
        SupporterScreen(
            state = supporterBillingState,
            onPurchase = { activity?.let(onLaunchSupporterPurchase) },
            onRestorePurchases = onRefreshSupporterPurchases,
            onBack = { showSupporter = false }
        )
        return
    }

    if (showMatchHistory) {
        BackHandler { showMatchHistory = false }
        MatchHistoryScreen(
            entries = matchHistoryEntries,
            onDeleteMatch = { matchId ->
                coroutineScope.launch {
                    try {
                        matchHistoryEntries = withContext(Dispatchers.IO) {
                            matchHistoryRepository.removeByMatchId(matchId)
                            matchHistoryRepository.loadEntries()
                        }
                    } catch (exception: Exception) {
                        Log.e("PadelScore", "Could not delete match", exception)
                        Toast.makeText(
                            context,
                            deleteMatchFailedMessage,
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            },
            onBack = { showMatchHistory = false }
        )
        return
    }

    if (showSettings) {
        BackHandler { showSettings = false }
        SettingsScreen(
            repository = settingsRepository,
            isSupporterActive = supporterBillingState.isSupporterActive,
            onOpenSupporter = {
                showSupporter = true
                onRefreshSupporterPurchases()
            },
            onBack = { showSettings = false }
        )
        return
    }

    if (showPadelPong && showConfiguration) {
        BackHandler { showPadelPong = false }
        PadelPongScreen(onExit = { showPadelPong = false })
        return
    }
    if (showConfiguration) {
        StartScreen(
            initialConfiguration = draftConfiguration,
            onConfigurationChanged = { draftConfiguration = it },
            playerNames = playerNames,
            onStartMatch = { configuration ->
                settingsRepository.setLastMatchConfiguration(configuration)
                draftConfiguration = configuration
                lastAcceptedPointAtMillis = 0L
                history.clear()
                showPaused = false
                updateMatch(
                    MatchState(
                        configuration = configuration,
                        servingTeam = configuration.firstServingTeam,
                        startedAtEpochMillis = System.currentTimeMillis()
                    )
                )
                showConfiguration = false
            },
            onOpenHistory = {
                showMatchHistory = true
            },
            onOpenSettings = {
                showSettings = true
            },
            onOpenPadelPong = {
                if (!hasRunningSavedMatch(matchState)) showPadelPong = true
            }
        )
        return
    }

    if (showPaused) {
        // Keep the pause screen explicit: back does not accidentally resume the match.
        BackHandler { }
        val canEndMatch = !matchFinished && matchState.startedAtEpochMillis > 0L
        PausedMatchScreen(
            matchState = matchState,
            onResume = {
                updateMatch(MatchPause.resume(matchState, System.currentTimeMillis()))
                showPaused = false
            },
            onEndAndSave = { if (canEndMatch) endAndSaveMatch() },
            onDiscard = { resetMatch() }
        )
        return
    }

    if (showPointCorrection) {
        val correctionEntries = MatchCorrection.revertTargets(matchState, history)
        PointCorrectionScreen(
            entries = correctionEntries,
            onRevert = { entry ->
                val remaining = MatchCorrection.historyAfterRevert(history, entry)
                history.clear()
                history.addAll(remaining)
                lastAcceptedPointAtMillis = 0L
                showCourtChange = false
                showPointCorrection = false
                updateMatch(MatchCorrection.restoredStateAfterRevert(matchState, entry))
                hapticFeedbackManager.undo()
            },
            onBack = { showPointCorrection = false }
        )
        return
    }

    BackHandler(enabled = !showExitConfirmation) {
        showExitConfirmation = true
    }
    BackHandler(enabled = showExitConfirmation) {
        showExitConfirmation = false
    }

    if (showExitConfirmation) {
        val canPauseOrEnd = !matchFinished && matchState.startedAtEpochMillis > 0L
        ExitMatchScreen(
            onContinueMatch = { showExitConfirmation = false },
            onBackToHome = { resetMatch() },
            onEndAndSave = if (canPauseOrEnd) {
                { endAndSaveMatch() }
            } else {
                null
            },
            onPauseMatch = if (canPauseOrEnd) {
                {
                    val pausedState = MatchPause.pause(matchState, System.currentTimeMillis())
                    if (pausedState.pausedAtEpochMillis != null) {
                        updateMatch(pausedState)
                        showExitConfirmation = false
                        showPaused = true
                    }
                }
            } else {
                null
            }
        )
        return
    }

    if (!matchState.setOpeningServersConfirmed) {
        SetServerOrderScreen(
            firstServingTeam = matchState.servingTeam,
            firstServerForUs = pendingFirstServerForUs,
            firstServerForOpponent = pendingFirstServerForOpponent,
            playerNames = playerNames,
            onFirstServerForUsChanged = {
                pendingFirstServerForUs = it
            },
            onFirstServerForOpponentChanged = {
                pendingFirstServerForOpponent = it
            },
            onConfirm = {
                updateMatch(
                    PadelScoreEngine.configureSetOpeningServers(
                        state = matchState,
                        firstServerForUs = pendingFirstServerForUs,
                        firstServerForOpponent = pendingFirstServerForOpponent
                    )
                )
            }
        )
        return
    }

    if (showServerCorrection) {
        ServerCorrectionScreen(
            servingTeam = matchState.servingTeam,
            servingPlayer = matchState.servingPlayer,
            playerNames = playerNames,
            onPlayerSelected = { player: PlayerSlot ->
                updateMatch(
                    PadelScoreEngine.correctServingPlayer(matchState, player)
                )
                showServerCorrection = false
            },
            onCancel = {
                showServerCorrection = false
            }
        )
        return
    }

    if (matchState.phase == MatchPhase.MATCH_FINISHED) {
        MatchFinishedScreen(
            matchState = matchState,
            canUndo = history.isNotEmpty(),
            onUndo = {
                if (history.isNotEmpty()) {
                    try {
                        matchHistoryRepository.removeByMatchId(
                            matchState.startedAtEpochMillis,
                            deleteHealthData = false
                        )
                    } catch (exception: Exception) {
                        Log.e("PadelScore", "Could not undo completed match", exception)
                        Toast.makeText(
                            context,
                            deleteMatchFailedMessage,
                            Toast.LENGTH_LONG
                        ).show()
                        return@MatchFinishedScreen
                    }
                    lastAcceptedPointAtMillis = 0L
                    updateMatch(restoreHistoryState(history.removeAt(history.lastIndex)))
                    hapticFeedbackManager.undo()
                }
            },
            onNewMatch = {
                val previousConfiguration = matchState.configuration
                history.clear()
                lastAcceptedPointAtMillis = 0L
                updateMatch(MatchState(configuration = previousConfiguration))
                showPaused = false
                showResumePrompt = false
                showConfiguration = true
            }
        )
        return
    }

    Column(
        modifier = Modifier.fillMaxSize().background(Color.Black).let {
            if (swipeGesturesEnabled && !matchFinished) {
                it.pointerInput(Unit) {
                    var totalDrag = 0f
                    detectVerticalDragGestures(
                        onDragStart = { totalDrag = 0f },
                        onDragEnd = {
                            if (totalDrag < -50f) {
                                addPoint(Team.OPPONENT)
                            } else if (totalDrag > 50f) {
                                addPoint(Team.US)
                            }
                        },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            totalDrag += dragAmount
                        }
                    )
                }
            } else {
                it
            }
        },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val serviceAssignment = ServeCalculator.serviceAssignment(matchState)
        val pointInputEnabled =
            serviceAssignment.court != ServiceCourt.RECEIVER_CHOICE
        val serverName = playerNames.nameFor(serviceAssignment.player).ifBlank { null }

        fun selectServiceCourt(court: ServiceCourt) {
            updateMatch(PadelScoreEngine.selectDecidingPointCourt(matchState, court))
        }

        ScoreArea(
            modifier = Modifier.fillMaxWidth().weight(1f),
            teamName = stringResource(R.string.opponent_short),
            pointText = pointText(matchState, Team.OPPONENT),
            sets = matchState.opponentSets,
            backgroundColor = ColorTeamOpponent,
            isServing = matchState.servingTeam == Team.OPPONENT,
            serviceCourt = serviceAssignment.court,
            servingPlayer = serviceAssignment.player,
            statsAtTop = true,
            enabled = !matchFinished && pointInputEnabled,
            swipeGesturesEnabled = swipeGesturesEnabled,
            ambient = isReducedDisplay,
            onServiceCourtSelected = ::selectServiceCourt,
            onServingPlayerLongClick = {
                showServerCorrection = true
            },
            onClick = { addPoint(Team.OPPONENT) },
            playerNames = playerNames
        )

        Box(
            modifier = Modifier.fillMaxWidth().height(52.dp),
            contentAlignment = Alignment.Center
        ) {
            CenterScoreArea(
                modifier = Modifier.fillMaxSize().alpha(if (isReducedDisplay) 0f else 1f),
                matchState = matchState,
                showCourtChange = showCourtChange,
                clockText = centerTimerText,
                canUndo = !isReducedDisplay && history.isNotEmpty(),
                onUndo = { if (!isReducedDisplay) undoLastPoint() },
                onReset = { if (!isReducedDisplay) showExitConfirmation = true },
                onScoreLongPress = if (!isReducedDisplay && history.isNotEmpty()) {
                    { showPointCorrection = true }
                } else {
                    null
                },
                serverName = serverName
            )
            if (isReducedDisplay) {
                if (PadelScoreEngine.pointStake(matchState) != PointStake.NONE) {
                    Text(
                        text = centerLabel(matchState, showCourtChange, serverName),
                        color = centerLabelColor(matchState, showCourtChange),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 2
                    )
                } else {
                    Text(text = reducedTimerText, color = Color.White, fontSize = 12.sp)
                }
            }
        }

        ScoreArea(
            modifier = Modifier.fillMaxWidth().weight(1f),
            teamName = stringResource(R.string.our_team),
            pointText = pointText(matchState, Team.US),
            sets = matchState.ourSets,
            backgroundColor = ColorTeamUs,
            isServing = matchState.servingTeam == Team.US,
            serviceCourt = serviceAssignment.court,
            servingPlayer = serviceAssignment.player,
            statsAtTop = false,
            enabled = !matchFinished && pointInputEnabled,
            swipeGesturesEnabled = swipeGesturesEnabled,
            ambient = isReducedDisplay,
            onServiceCourtSelected = ::selectServiceCourt,
            onServingPlayerLongClick = {
                showServerCorrection = true
            },
            onClick = { addPoint(Team.US) },
            playerNames = playerNames
        )
    }
}

private fun formatClock(context: Context, timeMillis: Long): String =
    DateFormat.getTimeFormat(context).format(Date(timeMillis))

private fun performScoreHapticFeedback(
    previousState: MatchState,
    newState: MatchState,
    manager: HapticFeedbackManager,
    scoringTeam: Team,
    isCourtChange: Boolean
) {
    if (isCourtChange) {
        manager.courtChange()
        return
    }
    when {
        newState.phase == MatchPhase.MATCH_FINISHED &&
                previousState.phase != MatchPhase.MATCH_FINISHED -> {
            manager.matchFinished()
        }
        newState.opponentSets != previousState.opponentSets ||
                newState.ourSets != previousState.ourSets -> {
            manager.setWon()
        }
        newState.totalGamesPlayed > previousState.totalGamesPlayed -> {
            manager.gameWon()
        }
        newState.totalPointsPlayed > previousState.totalPointsPlayed -> {
            if (scoringTeam == Team.US) manager.pointUs() else manager.pointOpponent()
            val newStake = PadelScoreEngine.pointStake(newState)
            if (newStake != PointStake.NONE &&
                newStake != PadelScoreEngine.pointStake(previousState)
            ) {
                manager.pointStake(newStake)
            }
        }
    }
}
