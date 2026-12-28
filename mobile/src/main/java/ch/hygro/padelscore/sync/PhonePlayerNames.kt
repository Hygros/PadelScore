package ch.hygro.padelscore.sync

import android.content.Context
import androidx.core.content.edit
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import java.util.concurrent.TimeUnit

object PhonePlayerNames {
    const val PATH = "/padelscore/player-names"
    const val MAX_LENGTH = 14
    private const val PREFS_NAME = "player_names"
    private const val KEY_US_1 = "us1"
    private const val KEY_US_2 = "us2"
    private const val KEY_OPPONENT_1 = "opponent1"
    private const val KEY_OPPONENT_2 = "opponent2"

    data class Names(
        val us1: String = "",
        val us2: String = "",
        val opponent1: String = "",
        val opponent2: String = ""
    )

    fun sanitize(value: String): String = value
        .replace(Regex("[\\p{Cntrl}]+"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(MAX_LENGTH)

    fun load(context: Context): Names {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return Names(
            us1 = sanitize(prefs.getString(KEY_US_1, "") ?: ""),
            us2 = sanitize(prefs.getString(KEY_US_2, "") ?: ""),
            opponent1 = sanitize(prefs.getString(KEY_OPPONENT_1, "") ?: ""),
            opponent2 = sanitize(prefs.getString(KEY_OPPONENT_2, "") ?: "")
        )
    }

    fun save(context: Context, names: Names): Names {
        val clean = Names(
            us1 = sanitize(names.us1),
            us2 = sanitize(names.us2),
            opponent1 = sanitize(names.opponent1),
            opponent2 = sanitize(names.opponent2)
        )
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit(commit = true) {
            putString(KEY_US_1, clean.us1)
            putString(KEY_US_2, clean.us2)
            putString(KEY_OPPONENT_1, clean.opponent1)
            putString(KEY_OPPONENT_2, clean.opponent2)
        }
        return clean
    }

    /** Called off the main thread. Queues a DataItem; Wear OS delivers it when the watch connects. */
    fun publish(context: Context, names: Names) {
        val clean = Names(
            us1 = sanitize(names.us1),
            us2 = sanitize(names.us2),
            opponent1 = sanitize(names.opponent1),
            opponent2 = sanitize(names.opponent2)
        )
        val request = PutDataMapRequest.create(PATH).apply {
            dataMap.putString(KEY_US_1, clean.us1)
            dataMap.putString(KEY_US_2, clean.us2)
            dataMap.putString(KEY_OPPONENT_1, clean.opponent1)
            dataMap.putString(KEY_OPPONENT_2, clean.opponent2)
            dataMap.putLong("updatedAt", System.currentTimeMillis())
        }.asPutDataRequest().setUrgent()
        Tasks.await(Wearable.getDataClient(context.applicationContext).putDataItem(request), 15, TimeUnit.SECONDS)
    }
}
