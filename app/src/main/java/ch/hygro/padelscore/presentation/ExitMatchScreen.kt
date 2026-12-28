package ch.hygro.padelscore.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import ch.hygro.padelscore.presentation.theme.ColorDestructive
import ch.hygro.padelscore.presentation.theme.ColorPrimary
import ch.hygro.padelscore.presentation.theme.ColorSecondary
import ch.hygro.padelscore.presentation.theme.PadelScoreTheme

@Composable
fun ExitMatchScreen(
    onContinueMatch: () -> Unit,
    onBackToHome: () -> Unit,
    onEndAndSave: (() -> Unit)? = null,
    onPauseMatch: (() -> Unit)? = null
) {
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
                        text = stringResource(R.string.exit_match_title),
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
                        .fillMaxWidth(if (isRound) 0.88f else 1f)
                        .transformedHeight(itemScope, transformationSpec)
                        .padding(vertical = 3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AutoSizeText(
                        text = stringResource(R.string.back_to_home_message),
                        color = Color.LightGray,
                        maxFontSize = 10.sp,
                        minFontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        maxLines = 5
                    )
                }
            }

            item {
                val itemScope = this
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(itemScope, transformationSpec)
                        .padding(top = 2.dp, bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp)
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
                        onClick = onContinueMatch
                    ) {
                        AutoSizeText(
                            text = stringResource(R.string.continue_match),
                            maxFontSize = 12.sp,
                            minFontSize = 8.sp,
                            maxLines = 1
                        )
                    }

                    if (onPauseMatch != null) {
                        Button(
                            modifier = Modifier
                                .fillMaxWidth(if (isRound) 0.84f else 0.88f)
                                .height(48.dp),
                            contentPadding = CompactButtonContentPadding,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ColorPrimary,
                                contentColor = Color.White
                            ),
                            onClick = onPauseMatch
                        ) {
                            AutoSizeText(
                                text = stringResource(R.string.pause_match),
                                maxFontSize = 12.sp,
                                minFontSize = 8.sp,
                                maxLines = 1
                            )
                        }
                    }

                    if (onEndAndSave != null) {
                        Button(
                            modifier = Modifier
                                .fillMaxWidth(if (isRound) 0.84f else 0.88f)
                                .height(48.dp),
                            contentPadding = CompactButtonContentPadding,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ColorPrimary,
                                contentColor = Color.White
                            ),
                            onClick = onEndAndSave
                        ) {
                            AutoSizeText(
                                text = stringResource(R.string.end_and_save),
                                maxFontSize = 12.sp,
                                minFontSize = 8.sp,
                                maxLines = 1
                            )
                        }
                    }

                    Button(
                        modifier = Modifier
                            .fillMaxWidth(if (isRound) 0.84f else 0.88f)
                            .height(48.dp),
                        contentPadding = CompactButtonContentPadding,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ColorDestructive,
                            contentColor = Color.White
                        ),
                        onClick = onBackToHome
                    ) {
                        AutoSizeText(
                            text = stringResource(R.string.back_to_home),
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

@WearPreviewDevices
@Composable
private fun ExitMatchScreenPreview() {
    PadelScoreTheme {
        ExitMatchScreen(
            onContinueMatch = {},
            onBackToHome = {}
        )
    }
}
