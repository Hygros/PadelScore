package ch.hygro.padelscore.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import ch.hygro.padelscore.R
import ch.hygro.padelscore.logic.MatchPause
import ch.hygro.padelscore.model.MatchConfiguration
import ch.hygro.padelscore.model.MatchState
import ch.hygro.padelscore.presentation.theme.ColorTeamUs
import ch.hygro.padelscore.presentation.theme.PadelScoreTheme

@Composable
fun MatchFinishedScreen(
    matchState: MatchState,
    canUndo: Boolean,
    onUndo: () -> Unit,
    onNewMatch: () -> Unit
) {
    val weWon = matchState.ourSets > matchState.opponentSets
    val columnState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    val isRound = LocalConfiguration.current.isScreenRound

    ScreenScaffold(scrollState = columnState) { contentPadding ->
        TransformingLazyColumn(
            state = columnState,
            contentPadding = contentPadding,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                val itemScope = this
                ListHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(itemScope, transformationSpec),
                    transformation = with(itemScope) { SurfaceTransformation(transformationSpec) }
                ) {
                    AutoSizeText(
                        text = if (weWon) stringResource(R.string.match_won) else stringResource(R.string.match_lost),
                        color = if (weWon) Color(0xFF66E59A) else Color(0xFFFF7B72),
                        maxFontSize = 15.sp,
                        minFontSize = 10.sp,
                        maxLines = 1
                    )
                }
            }

            item {
                val itemScope = this
                Column(
                    modifier = Modifier
                        .fillMaxWidth(if (isRound) 0.88f else 1f)
                        .transformedHeight(itemScope, transformationSpec)
                        .padding(vertical = 3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AutoSizeText(
                        text = completedSetsText(matchState),
                        color = Color.White,
                        maxFontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 2
                    )

                    if (matchState.averageHeartRate != null) {
                        AutoSizeText(
                            text = stringResource(R.string.average_heart_rate, matchState.averageHeartRate),
                            color = Color.LightGray,
                            maxFontSize = 13.sp,
                            fontWeight = FontWeight.Normal,
                            textAlign = TextAlign.Center,
                            maxLines = 1
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Statistic(
                            modifier = Modifier.weight(1f),
                            label = stringResource(R.string.duration),
                            value = matchDurationText(matchState)
                        )
                        Statistic(
                            modifier = Modifier.weight(1f),
                            label = stringResource(R.string.points),
                            value = matchState.totalPointsPlayed.toString()
                        )
                        Statistic(
                            modifier = Modifier.weight(1f),
                            label = stringResource(R.string.games),
                            value = matchState.totalGamesPlayed.toString()
                        )
                    }
                }
            }

            item {
                val itemScope = this
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(itemScope, transformationSpec)
                        .padding(top = 4.dp, bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    FinishedActionButton(
                        text = stringResource(R.string.undo_last_point),
                        backgroundColor = if (canUndo) Color(0xFF3A3A3A) else Color(0xFF1B1B1B),
                        enabled = canUndo,
                        onClick = onUndo
                    )

                    FinishedActionButton(
                        text = stringResource(R.string.back_to_home),
                        backgroundColor = ColorTeamUs,
                        enabled = true,
                        onClick = onNewMatch
                    )
                }
            }
        }
    }
}

@Composable
private fun Statistic(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 1.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AutoSizeText(
            text = label,
            color = Color.LightGray,
            maxFontSize = 10.sp,
            minFontSize = 7.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            fallbackLines = 1
        )
        AutoSizeText(
            text = value,
            color = Color.White,
            maxFontSize = 15.sp,
            minFontSize = AbsoluteMinFontSize,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            fallbackLines = 1
        )
    }
}

@Composable
private fun FinishedActionButton(
    text: String,
    backgroundColor: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val isRound = LocalConfiguration.current.isScreenRound
    Button(
        modifier = Modifier
            .fillMaxWidth(if (isRound) 0.84f else 0.9f)
            .height(48.dp),
        onClick = onClick,
        enabled = enabled,
        contentPadding = CompactButtonContentPadding,
        colors = ButtonDefaults.buttonColors(
            containerColor = backgroundColor,
            disabledContainerColor = backgroundColor
        )
    ) {
        AutoSizeText(
            text = text,
            color = if (enabled) Color.White else Color.DarkGray,
            maxFontSize = 12.sp,
            minFontSize = 8.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun completedSetsText(state: MatchState): String {
    val normalSets = state.completedSets.joinToString(separator = "  ") { result ->
        "${result.ourGames}:${result.opponentGames}"
    }

    val matchTieBreak = if (
        state.opponentMatchTieBreakPoints > 0 ||
        state.ourMatchTieBreakPoints > 0
    ) {
        stringResource(
            R.string.match_tie_break_result,
            state.ourMatchTieBreakPoints,
            state.opponentMatchTieBreakPoints
        )
    } else {
        ""
    }

    return listOf(normalSets, matchTieBreak)
        .filter { it.isNotBlank() }
        .joinToString(separator = "  ")
        .ifBlank {
            stringResource(
                R.string.sets_result,
                state.ourSets,
                state.opponentSets
            )
        }
}

private fun matchDurationText(state: MatchState): String {
    if (state.startedAtEpochMillis <= 0L) return "--:--"

    val endTime = state.finishedAtEpochMillis ?: System.currentTimeMillis()
    val durationSeconds = (MatchPause.effectiveDurationMillis(
        state.startedAtEpochMillis,
        endTime,
        state.pausedDurationMillis
    ) / 1000L)
    val hours = durationSeconds / 3600L
    val minutes = (durationSeconds % 3600L) / 60L
    val secs = durationSeconds % 60L

    return if (hours > 0L) {
        "%d:%02d".format(hours, minutes)
    } else {
        "%02d:%02d".format(minutes, secs)
    }
}

@WearPreviewDevices
@Composable
private fun MatchFinishedScreenPreview() {
    PadelScoreTheme {
        MatchFinishedScreen(
            matchState = MatchState(configuration = MatchConfiguration.normalSet()),
            canUndo = true,
            onUndo = {},
            onNewMatch = {}
        )
    }
}
