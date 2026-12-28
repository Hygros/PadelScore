package ch.hygro.padelscore.presentation

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ProgressIndicatorDefaults
import androidx.wear.compose.material3.Text
import ch.hygro.padelscore.R
import ch.hygro.padelscore.model.MatchState
import ch.hygro.padelscore.model.PlayerNames
import ch.hygro.padelscore.model.PlayerSlot
import ch.hygro.padelscore.model.ServiceCourt
import ch.hygro.padelscore.presentation.theme.ColorResetButtonBg
import ch.hygro.padelscore.presentation.theme.ColorResetButtonBgHolding
import ch.hygro.padelscore.presentation.theme.ColorServeIndicator
import ch.hygro.padelscore.presentation.theme.ColorUndoButtonBgDisabled
import ch.hygro.padelscore.presentation.theme.ColorUndoButtonBgEnabled
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun ScoreArea(
    modifier: Modifier,
    teamName: String,
    pointText: String,
    sets: Int,
    backgroundColor: Color,
    isServing: Boolean,
    serviceCourt: ServiceCourt,
    servingPlayer: PlayerSlot,
    statsAtTop: Boolean,
    enabled: Boolean,
    swipeGesturesEnabled: Boolean = false,
    ambient: Boolean,
    onServiceCourtSelected: (ServiceCourt) -> Unit = {},
    onServingPlayerLongClick: () -> Unit = {},
    playerNames: PlayerNames = PlayerNames(),
    onClick: () -> Unit
) {
    val configuration = LocalConfiguration.current
    val isRound = configuration.isScreenRound
    val screenHeightDp = configuration.screenHeightDp
    val displayedBackgroundColor = when {
        ambient -> Color.Black
        enabled -> backgroundColor
        else -> backgroundColor.copy(alpha = 0.58f)
    }
    val shape = RectangleShape
    // Small round watches need a slightly smaller score so it stays centred
    // with a visible gap to the team/sets label.
    val scoreFontSize = when {
        ambient -> 35.sp
        screenHeightDp <= 192 -> 43.sp
        screenHeightDp <= 205 -> 45.sp
        else -> 48.sp
    }

    Box(
        modifier = modifier
            .background(color = displayedBackgroundColor, shape = shape)
            .clickable(enabled = enabled && !swipeGesturesEnabled, onClick = onClick)
    ) {
        // Center the score between the team/sets label (its ink ends about 17 dp from
        // the outer edge) and the inner coloured edge next to the centre strip.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = if (statsAtTop) 17.dp else 0.dp,
                    bottom = if (statsAtTop) 0.dp else 17.dp
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = pointText,
                color = if (enabled) Color.White else Color.White.copy(alpha = 0.70f),
                style = TextStyle(
                    fontSize = scoreFontSize,
                    lineHeight = scoreFontSize,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                    lineHeightStyle = LineHeightStyle(
                        alignment = LineHeightStyle.Alignment.Center,
                        trim = LineHeightStyle.Trim.Both
                    )
                ),
                maxLines = 1,
                softWrap = false
            )
        }

        // Team and set count sit at the outer edge without consuming score space.
        SetCountLabel(
            teamName = teamName,
            sets = sets,
            ambient = ambient,
            isRound = isRound,
            modifier = Modifier
                .align(if (statsAtTop) Alignment.TopCenter else Alignment.BottomCenter)
                .padding(
                    top = if (statsAtTop) 6.dp else 0.dp,
                    bottom = if (statsAtTop) 0.dp else 6.dp
                )
        )

        if (isServing) {
            val customName = playerNames.nameFor(servingPlayer).trim()
            val playerLabel = playerNames.serveIndicatorLabels().getValue(servingPlayer)
            val fallbackName = when (servingPlayer) {
                PlayerSlot.US_1 -> stringResource(R.string.player_me)
                PlayerSlot.US_2 -> stringResource(R.string.player_partner)
                PlayerSlot.OPPONENT_1 -> stringResource(R.string.player_opponent_1)
                PlayerSlot.OPPONENT_2 -> stringResource(R.string.player_opponent_2)
            }
            val playerName = customName.ifBlank { fallbackName }
            val deuceOnRight = !statsAtTop
            val showBoth = serviceCourt == ServiceCourt.RECEIVER_CHOICE

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        top = if (statsAtTop) 24.dp else 0.dp,
                        bottom = if (statsAtTop) 0.dp else 24.dp
                    ),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.width(46.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val leftCourt = if (deuceOnRight) {
                        ServiceCourt.ADVANTAGE
                    } else {
                        ServiceCourt.DEUCE
                    }
                    if (showBoth || serviceCourt == leftCourt) {
                        val courtName = if (leftCourt == ServiceCourt.DEUCE) {
                            stringResource(R.string.deuce)
                        } else {
                            stringResource(R.string.advantage)
                        }
                        ServeIndicator(
                            label = playerLabel,
                            contentDescription = "$playerName · $courtName",
                            ambient = ambient,
                            selectable = showBoth,
                            onClick = { onServiceCourtSelected(leftCourt) },
                            onLongClick = onServingPlayerLongClick
                        )
                    }
                }

                Spacer(modifier = Modifier.width(82.dp))

                Box(
                    modifier = Modifier.width(46.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val rightCourt = if (deuceOnRight) {
                        ServiceCourt.DEUCE
                    } else {
                        ServiceCourt.ADVANTAGE
                    }
                    if (showBoth || serviceCourt == rightCourt) {
                        val courtName = if (rightCourt == ServiceCourt.DEUCE) {
                            stringResource(R.string.deuce)
                        } else {
                            stringResource(R.string.advantage)
                        }
                        ServeIndicator(
                            label = playerLabel,
                            contentDescription = "$playerName · $courtName",
                            ambient = ambient,
                            selectable = showBoth,
                            onClick = { onServiceCourtSelected(rightCourt) },
                            onLongClick = onServingPlayerLongClick
                        )
                    }
                }
            }
        }

    }
}

@Composable
private fun ServeIndicator(
    label: String,
    contentDescription: String,
    ambient: Boolean,
    selectable: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val clickLabel = if (selectable) stringResource(R.string.choose_return_side) else null
    val longClickLabel = stringResource(R.string.correct_server)
    val indicatorDescription = contentDescription
    Box(
        modifier = Modifier
            .size(46.dp)
            .combinedClickable(
                enabled = !ambient,
                onClickLabel = clickLabel,
                onLongClickLabel = longClickLabel,
                role = Role.Button,
                onClick = { if (selectable) onClick() },
                onLongClick = onLongClick
            )
            .semantics { this.contentDescription = indicatorDescription },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .background(
                    color = if (ambient) Color.White else ColorServeIndicator,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            AutoSizeText(
                text = label,
                color = Color.Black,
                maxFontSize = 12.sp,
                minFontSize = 7.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                fallbackLines = 1
            )
        }
    }
}

@Composable
private fun SetCountLabel(
    teamName: String,
    sets: Int,
    ambient: Boolean = false,
    isRound: Boolean = false,
    modifier: Modifier = Modifier
) {
    val statsFontSize = if (ambient) 10.sp else if (isRound) 11.sp else 13.sp
    val statsColor = if (ambient) Color.White else Color.White.copy(alpha = 0.95f)
    val setsLabel = stringResource(R.string.sets_with_count, sets)
    val label = if (teamName.isBlank()) setsLabel else "$teamName · $setsLabel"
    Box(
        // On round screens the top/bottom edge is narrow, so keep the row inside the circle.
        modifier = modifier
            .fillMaxWidth(if (isRound) 0.6f else 1f)
            .height(16.dp),
        contentAlignment = Alignment.Center
    ) {
        AutoSizeText(
            text = label,
            color = statsColor,
            maxFontSize = statsFontSize,
            minFontSize = 8.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            fallbackLines = 1
        )
    }
}

@Composable
fun CenterScoreArea(
    modifier: Modifier,
    matchState: MatchState,
    showCourtChange: Boolean,
    clockText: String,
    canUndo: Boolean,
    onUndo: () -> Unit,
    onReset: () -> Unit,
    onScoreLongPress: (() -> Unit)? = null,
    serverName: String? = null
) {
    val hapticFeedback = LocalHapticFeedback.current
    var isResetHolding by remember { mutableStateOf(false) }
    var resetPerformed by remember { mutableStateOf(false) }

    // Track hold duration to animate the progress indicator
    var holdDuration by remember { mutableLongStateOf(0L) }

    LaunchedEffect(isResetHolding) {
        if (isResetHolding) {
            resetPerformed = false
            holdDuration = 0L
            val startTime = SystemClock.elapsedRealtime()
            while (holdDuration < RESET_HOLD_DURATION_MILLIS && isResetHolding) {
                delay(33.milliseconds) // ~30fps is sufficient for the small watch indicator.
                holdDuration = SystemClock.elapsedRealtime() - startTime
            }
            if (isResetHolding) {
                resetPerformed = true
                onReset()
                hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                isResetHolding = false
            }
        } else {
            holdDuration = 0L
        }
    }

    Row(
        modifier = modifier.padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(48.dp)
                .background(
                    color = if (canUndo) ColorUndoButtonBgEnabled else ColorUndoButtonBgDisabled,
                    shape = CircleShape
                )
                .clickable(enabled = canUndo, onClick = onUndo),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_undo),
                contentDescription = stringResource(R.string.undo),
                tint = if (canUndo) Color.White else Color.DarkGray,
                modifier = Modifier.padding(10.dp)
            )
        }

        val scoreLongClickLabel = stringResource(R.string.correct_points_title)
        Column(
            modifier = Modifier.width(82.dp).then(
                if (onScoreLongPress != null) {
                    Modifier.combinedClickable(
                        onClickLabel = null,
                        onLongClickLabel = scoreLongClickLabel,
                        role = Role.Button,
                        onClick = {},
                        onLongClick = onScoreLongPress
                    )
                } else {
                    Modifier
                }
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            val labelText = centerLabel(matchState, showCourtChange, serverName)
            val baseFontSize = centerLabelFontSize(matchState)
            val started = matchHasStarted(matchState)

            AutoSizeText(
                text = clockText,
                color = Color.White.copy(alpha = 0.7f),
                maxFontSize = 10.sp,
                minFontSize = AbsoluteMinFontSize,
                lineHeight = 11.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                fallbackLines = 1
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.requiredWidth(94.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Label ends at the center line, games start at the center line.
                Box(
                    modifier = Modifier.weight(1f).padding(end = 3.dp),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    // Shrinks, then wraps (never inside a word) instead of being cut off.
                    AutoSizeText(
                        text = labelText,
                        color = centerLabelColor(matchState, showCourtChange),
                        maxFontSize = baseFontSize,
                        minFontSize = 7.sp,
                        lineHeight = 1.1.em,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        fallbackLines = 2
                    )
                }
                Box(
                    modifier = Modifier.weight(1f).padding(start = 3.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    AutoSizeText(
                        text = if (started) {
                            "${matchState.ourGames} : ${matchState.opponentGames}"
                        } else {
                            scoringModeLabel(matchState.configuration.scoringMode)
                        },
                        color = Color.White,
                        maxFontSize = if (started) 15.sp else 11.sp,
                        minFontSize = AbsoluteMinFontSize,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Start,
                        maxLines = 1,
                        fallbackLines = 1
                    )
                }
            }
        }

        Box(
            modifier = Modifier.size(48.dp)
                .background(
                    color = ColorResetButtonBg,
                    shape = CircleShape
                )
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            resetPerformed = false
                            isResetHolding = true
                            tryAwaitRelease()
                            if (!resetPerformed) {
                                isResetHolding = false
                            }
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            if (isResetHolding) {
                CircularProgressIndicator(
                    progress = { (holdDuration.toFloat() / RESET_HOLD_DURATION_MILLIS.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxSize(),
                    colors = ProgressIndicatorDefaults.colors(
                        indicatorColor = Color.White,
                        trackColor = ColorResetButtonBgHolding
                    ),
                    strokeWidth = 3.dp
                )
            }
            AutoSizeText(
                text = stringResource(R.string.reset),
                modifier = Modifier.padding(horizontal = 4.dp),
                color = Color.White,
                maxFontSize = 9.sp,
                minFontSize = AbsoluteMinFontSize,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                fallbackLines = 1
            )
        }
    }
}
