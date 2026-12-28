package ch.hygro.padelscore.presentation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import ch.hygro.padelscore.R
import ch.hygro.padelscore.logic.RevertTarget
import ch.hygro.padelscore.model.Team
import ch.hygro.padelscore.presentation.theme.ColorDestructive
import ch.hygro.padelscore.presentation.theme.ColorSecondary
import ch.hygro.padelscore.presentation.theme.ColorTeamOpponentText
import ch.hygro.padelscore.presentation.theme.ColorTeamUsText

@Composable
fun PointCorrectionScreen(
    entries: List<RevertTarget>,
    onRevert: (RevertTarget) -> Unit,
    onBack: () -> Unit
) {
    var pendingHistoryIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    val pendingEntry = entries.firstOrNull { it.historyIndex == pendingHistoryIndex }

    BackHandler {
        if (pendingEntry != null) pendingHistoryIndex = null else onBack()
    }

    if (pendingEntry != null) {
        RevertPointConfirmation(
            entry = pendingEntry,
            onConfirm = { onRevert(pendingEntry) },
            onCancel = { pendingHistoryIndex = null }
        )
    } else {
        PointCorrectionList(
            entries = entries,
            onSelect = { pendingHistoryIndex = it.historyIndex },
            onBack = onBack
        )
    }
}

@Composable
private fun PointCorrectionList(
    entries: List<RevertTarget>,
    onSelect: (RevertTarget) -> Unit,
    onBack: () -> Unit
) {
    val columnState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    val isRound = LocalConfiguration.current.isScreenRound

    ScreenScaffold(scrollState = columnState) { _ ->
        TransformingLazyColumn(
            state = columnState,
            contentPadding = PaddingValues(top = 10.dp, bottom = 14.dp, start = 8.dp, end = 8.dp),
            modifier = Modifier.fillMaxSize().background(Color.Black),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                val itemScope = this
                ListHeader(
                    modifier = Modifier.fillMaxWidth().transformedHeight(itemScope, transformationSpec),
                    transformation = with(itemScope) { SurfaceTransformation(transformationSpec) }
                ) {
                    AutoSizeText(
                        text = stringResource(R.string.correct_points_title),
                        color = Color.White,
                        maxFontSize = 13.sp,
                        minFontSize = 10.sp,
                        maxLines = 1
                    )
                }
            }
            item {
                val itemScope = this
                Box(
                    modifier = Modifier
                        .fillMaxWidth(if (isRound) 0.78f else 0.92f)
                        .transformedHeight(itemScope, transformationSpec)
                        .padding(bottom = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AutoSizeText(
                        text = stringResource(R.string.correct_points_hint),
                        color = Color.LightGray,
                        maxFontSize = 9.5.sp,
                        minFontSize = 8.sp,
                        fontWeight = FontWeight.Normal,
                        textAlign = TextAlign.Center,
                        maxLines = 4
                    )
                }
            }
            items(entries, key = { it.historyIndex }) { entry ->
                val itemScope = this
                Box(
                    modifier = Modifier
                        .fillMaxWidth(if (isRound) 0.9f else 1f)
                        .transformedHeight(itemScope, transformationSpec)
                        .padding(vertical = 3.dp)
                ) {
                    PointCorrectionCard(entry = entry, onClick = { onSelect(entry) })
                }
            }
            item {
                val itemScope = this
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(itemScope, transformationSpec)
                        .padding(top = 8.dp, bottom = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Button(
                        modifier = Modifier
                            .fillMaxWidth(if (isRound) 0.84f else 0.88f)
                            .height(48.dp),
                        contentPadding = CompactButtonContentPadding,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ColorSecondary,
                            contentColor = Color.White
                        ),
                        onClick = onBack
                    ) {
                        AutoSizeText(
                            text = stringResource(R.string.back),
                            maxFontSize = 12.sp,
                            minFontSize = 8.sp,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PointCorrectionCard(
    entry: RevertTarget,
    onClick: () -> Unit
) {
    val teamLabel = stringResource(
        if (entry.point.scoringTeam == Team.US) R.string.our_team else R.string.opponent_short
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF292929), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        AutoSizeText(
            text = stringResource(R.string.point_number_format, entry.point.number) + " · " + teamLabel,
            color = if (entry.point.scoringTeam == Team.US) {
                ColorTeamUsText
            } else {
                ColorTeamOpponentText
            },
            maxFontSize = 11.sp,
            minFontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
        AutoSizeText(
            text = stringResource(
                R.string.set_game_title,
                entry.point.setNumber,
                entry.point.gameNumber
            ),
            color = Color.LightGray,
            maxFontSize = 9.sp,
            minFontSize = 7.5.sp,
            fontWeight = FontWeight.Normal,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

@Composable
private fun RevertPointConfirmation(
    entry: RevertTarget,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    val columnState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    val isRound = LocalConfiguration.current.isScreenRound

    ScreenScaffold(scrollState = columnState) { _ ->
        TransformingLazyColumn(
            state = columnState,
            contentPadding = PaddingValues(top = 10.dp, bottom = 14.dp, start = 8.dp, end = 8.dp),
            modifier = Modifier.fillMaxSize().background(Color.Black),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                val itemScope = this
                ListHeader(
                    modifier = Modifier.fillMaxWidth().transformedHeight(itemScope, transformationSpec),
                    transformation = with(itemScope) { SurfaceTransformation(transformationSpec) }
                ) {
                    AutoSizeText(
                        text = stringResource(R.string.correct_points_title),
                        color = Color.White,
                        maxFontSize = 13.sp,
                        minFontSize = 10.sp,
                        maxLines = 1
                    )
                }
            }
            item {
                val itemScope = this
                Column(
                    modifier = Modifier
                        .fillMaxWidth(if (isRound) 0.84f else 1f)
                        .transformedHeight(itemScope, transformationSpec)
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AutoSizeText(
                        text = stringResource(R.string.revert_points_message, entry.point.number),
                        color = Color.White,
                        maxFontSize = 11.sp,
                        minFontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        maxLines = 4
                    )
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
                    Button(
                        modifier = Modifier
                            .fillMaxWidth(if (isRound) 0.84f else 0.88f)
                            .height(48.dp),
                        contentPadding = CompactButtonContentPadding,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ColorDestructive,
                            contentColor = Color.White
                        ),
                        onClick = onConfirm
                    ) {
                        AutoSizeText(
                            text = stringResource(R.string.revert_points),
                            maxFontSize = 12.sp,
                            minFontSize = 8.sp,
                            maxLines = 1
                        )
                    }
                    Button(
                        modifier = Modifier
                            .fillMaxWidth(if (isRound) 0.84f else 0.88f)
                            .height(48.dp),
                        contentPadding = CompactButtonContentPadding,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ColorSecondary,
                            contentColor = Color.White
                        ),
                        onClick = onCancel
                    ) {
                        AutoSizeText(
                            text = stringResource(R.string.cancel),
                            maxFontSize = 12.sp,
                            minFontSize = 8.sp,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
