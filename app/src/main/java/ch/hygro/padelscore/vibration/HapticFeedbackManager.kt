package ch.hygro.padelscore.vibration

import android.os.Handler
import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.View
import ch.hygro.padelscore.model.PointStake

class HapticFeedbackManager(
    private val view: View
) {
    private val handler = Handler(Looper.getMainLooper())

    fun pointUs() {
        perform(HapticFeedbackConstants.CONFIRM)
    }

    fun pointOpponent() {
        perform(HapticFeedbackConstants.CONFIRM)
        performDelayed(
            feedbackConstant = HapticFeedbackConstants.CONFIRM,
            delayMillis = 110L
        )
    }

    fun courtChange() {
        perform(HapticFeedbackConstants.LONG_PRESS)
        performDelayed(
            feedbackConstant = HapticFeedbackConstants.CONFIRM,
            delayMillis = 150L
        )
        performDelayed(
            feedbackConstant = HapticFeedbackConstants.CONFIRM,
            delayMillis = 280L
        )
    }

    fun gameWon() {
        perform(HapticFeedbackConstants.LONG_PRESS)
        performDelayed(
            feedbackConstant = HapticFeedbackConstants.CONFIRM,
            delayMillis = 120L
        )
    }

    fun setWon() {
        perform(HapticFeedbackConstants.LONG_PRESS)
        performDelayed(
            feedbackConstant = HapticFeedbackConstants.LONG_PRESS,
            delayMillis = 180L
        )
    }

    fun matchFinished() {
        perform(HapticFeedbackConstants.LONG_PRESS)
        performDelayed(
            feedbackConstant = HapticFeedbackConstants.CONFIRM,
            delayMillis = 170L
        )
        performDelayed(
            feedbackConstant = HapticFeedbackConstants.LONG_PRESS,
            delayMillis = 340L
        )
    }

    fun undo() {
        perform(HapticFeedbackConstants.CONFIRM)
    }

    /**
     * Extra cue after the point feedback: one pulse for game point, two for set point
     * and three for match point. Delayed so the point result is felt first.
     */
    fun pointStake(stake: PointStake) {
        when (stake) {
            PointStake.NONE -> Unit
            PointStake.GAME_POINT -> {
                performDelayed(HapticFeedbackConstants.LONG_PRESS, 200L)
            }
            PointStake.SET_POINT -> {
                performDelayed(HapticFeedbackConstants.LONG_PRESS, 200L)
                performDelayed(HapticFeedbackConstants.LONG_PRESS, 380L)
            }
            PointStake.MATCH_POINT -> {
                performDelayed(HapticFeedbackConstants.LONG_PRESS, 200L)
                performDelayed(HapticFeedbackConstants.LONG_PRESS, 380L)
                performDelayed(HapticFeedbackConstants.LONG_PRESS, 560L)
            }
        }
    }

    private fun perform(feedbackConstant: Int) {
        view.performHapticFeedback(feedbackConstant)
    }

    private fun performDelayed(
        feedbackConstant: Int,
        delayMillis: Long
    ) {
        handler.postDelayed(
            { perform(feedbackConstant) },
            delayMillis
        )
    }
}
