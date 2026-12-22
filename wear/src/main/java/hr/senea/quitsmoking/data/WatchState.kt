package hr.senea.quitsmoking.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.google.android.gms.wearable.DataMap
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

// Must match the phone app's WearContract.
object WearContract {
    const val PATH_TODAY = "/qs/today"
    const val PATH_SMOKE = "/qs/smoke"
    const val PATH_CRAVING = "/qs/craving"

    const val KEY_HAS_PLAN = "has_plan"
    const val KEY_GRADUAL = "gradual"
    const val KEY_SMOKE_FREE_SINCE = "smoke_free_since"
    const val KEY_SMOKED = "smoked"
    const val KEY_LIMIT = "limit"
    const val KEY_STATUS = "status"
    const val KEY_NEXT_AT = "next_at"
    const val KEY_RESISTED = "resisted"
    const val KEY_UPDATED = "updated"

    const val STATUS_ALLOWED = "allowed"
    const val STATUS_NEXT = "next"
    const val STATUS_DONE = "done"
    const val STATUS_OVER = "over"
    const val STATUS_SMOKE_FREE = "smoke_free"
}

// Today as the phone last published it. The phone is the ground truth; the watch only shows this
// and sends what the user does back.
data class WatchState(
    val hasPlan: Boolean,
    val gradual: Boolean,
    val smokeFreeSince: Long,
    val smoked: Int,
    val limit: Int,
    val status: String,
    val nextAt: Long,
    val resisted: Int,
    val updated: Long
) {
    val smokeFree: Boolean get() = status == WearContract.STATUS_SMOKE_FREE

    // The phone said "next at …"; once that time has passed, one is allowed.
    fun effectiveStatus(nowMillis: Long): String =
        if (status == WearContract.STATUS_NEXT && nextAt in 1..nowMillis) WearContract.STATUS_ALLOWED else status

    companion object {
        fun from(map: DataMap) = WatchState(
            hasPlan = map.getBoolean(WearContract.KEY_HAS_PLAN),
            gradual = map.getBoolean(WearContract.KEY_GRADUAL),
            smokeFreeSince = map.getLong(WearContract.KEY_SMOKE_FREE_SINCE),
            smoked = map.getInt(WearContract.KEY_SMOKED),
            limit = map.getInt(WearContract.KEY_LIMIT),
            status = map.getString(WearContract.KEY_STATUS) ?: "",
            nextAt = map.getLong(WearContract.KEY_NEXT_AT),
            resisted = map.getInt(WearContract.KEY_RESISTED),
            updated = map.getLong(WearContract.KEY_UPDATED)
        )
    }
}

// The last state, kept on the watch so the app, tile and complication can show it straight away.
object WatchStateCache {
    private const val PREFS = "watch_state"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun save(context: Context, state: WatchState) = prefs(context).edit {
        putBoolean(WearContract.KEY_HAS_PLAN, state.hasPlan)
        putBoolean(WearContract.KEY_GRADUAL, state.gradual)
        putLong(WearContract.KEY_SMOKE_FREE_SINCE, state.smokeFreeSince)
        putInt(WearContract.KEY_SMOKED, state.smoked)
        putInt(WearContract.KEY_LIMIT, state.limit)
        putString(WearContract.KEY_STATUS, state.status)
        putLong(WearContract.KEY_NEXT_AT, state.nextAt)
        putInt(WearContract.KEY_RESISTED, state.resisted)
        putLong(WearContract.KEY_UPDATED, state.updated)
    }

    fun load(context: Context): WatchState? {
        val p = prefs(context)
        if (!p.contains(WearContract.KEY_UPDATED)) return null
        return WatchState(
            hasPlan = p.getBoolean(WearContract.KEY_HAS_PLAN, false),
            gradual = p.getBoolean(WearContract.KEY_GRADUAL, false),
            smokeFreeSince = p.getLong(WearContract.KEY_SMOKE_FREE_SINCE, 0L),
            smoked = p.getInt(WearContract.KEY_SMOKED, 0),
            limit = p.getInt(WearContract.KEY_LIMIT, 0),
            status = p.getString(WearContract.KEY_STATUS, "") ?: "",
            nextAt = p.getLong(WearContract.KEY_NEXT_AT, 0L),
            resisted = p.getInt(WearContract.KEY_RESISTED, 0),
            updated = p.getLong(WearContract.KEY_UPDATED, 0L)
        )
    }

    fun flow(context: Context): Flow<WatchState?> = callbackFlow {
        val p = prefs(context)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(load(context)) }
        p.registerOnSharedPreferenceChangeListener(listener)
        trySend(load(context))
        awaitClose { p.unregisterOnSharedPreferenceChangeListener(listener) }
    }
}
