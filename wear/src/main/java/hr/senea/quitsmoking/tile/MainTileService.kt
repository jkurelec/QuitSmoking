package hr.senea.quitsmoking.tile

import android.content.Context
import android.text.format.DateFormat
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders.Resources
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.material3.Typography
import androidx.wear.protolayout.material3.materialScope
import androidx.wear.protolayout.material3.primaryLayout
import androidx.wear.protolayout.material3.text
import androidx.wear.protolayout.material3.textEdgeButton
import androidx.wear.protolayout.types.layoutString
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.RequestBuilders.ResourcesRequest
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import hr.senea.quitsmoking.R
import hr.senea.quitsmoking.data.WatchState
import hr.senea.quitsmoking.data.WatchStateCache
import hr.senea.quitsmoking.data.WearContract
import hr.senea.quitsmoking.presentation.MainActivity
import java.util.Date

private const val RESOURCES_VERSION = "1"

// Today at a glance: the count against the limit (or days smoke-free) and when the next one is
// allowed; tapping opens the app, where the buttons are.
class MainTileService : TileService() {
    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> =
        Futures.immediateFuture(tile(requestParams, this, WatchStateCache.load(this), System.currentTimeMillis()))

    override fun onTileResourcesRequest(requestParams: ResourcesRequest): ListenableFuture<Resources> =
        Futures.immediateFuture(Resources.Builder().setVersion(RESOURCES_VERSION).build())
}

private fun openApp(context: Context): ModifiersBuilders.Clickable =
    ModifiersBuilders.Clickable.Builder()
        .setId("open")
        .setOnClick(
            ActionBuilders.LaunchAction.Builder()
                .setAndroidActivity(
                    ActionBuilders.AndroidActivity.Builder()
                        .setPackageName(context.packageName)
                        .setClassName(MainActivity::class.java.name)
                        .build()
                )
                .build()
        )
        .build()

private fun tile(requestParams: RequestBuilders.TileRequest, context: Context, state: WatchState?, now: Long): TileBuilders.Tile {
    val (big, small) = when {
        state == null -> context.getString(R.string.app_name) to context.getString(R.string.watch_no_data)
        !state.hasPlan -> context.getString(R.string.app_name) to context.getString(R.string.watch_no_plan)
        state.smokeFree -> {
            val days = ((now - state.smokeFreeSince) / 86_400_000L).toInt()
            context.resources.getQuantityString(R.plurals.watch_days, days, days) to context.getString(R.string.watch_smoke_free)
        }
        else -> context.getString(R.string.watch_count, state.smoked, state.limit) to when (state.effectiveStatus(now)) {
            WearContract.STATUS_ALLOWED -> context.getString(R.string.watch_allowed)
            WearContract.STATUS_NEXT -> context.getString(
                R.string.watch_next_at, DateFormat.getTimeFormat(context).format(Date(state.nextAt))
            )
            WearContract.STATUS_OVER -> context.getString(R.string.watch_over)
            else -> context.getString(R.string.watch_done)
        }
    }
    val layout = materialScope(context, requestParams.deviceConfiguration) {
        primaryLayout(
            titleSlot = { text(context.getString(R.string.watch_today).layoutString) },
            mainSlot = {
                LayoutElementBuilders.Column.Builder()
                    .addContent(text(big.layoutString, typography = Typography.DISPLAY_SMALL))
                    .addContent(text(small.layoutString, typography = Typography.BODY_MEDIUM, maxLines = 2))
                    .build()
            },
            bottomSlot = {
                textEdgeButton(onClick = openApp(context)) { text(context.getString(R.string.watch_open).layoutString) }
            }
        )
    }
    return TileBuilders.Tile.Builder()
        .setResourcesVersion(RESOURCES_VERSION)
        // Re-read at least every 15 minutes, so "next at" turns into "allowed now" without a push.
        .setFreshnessIntervalMillis(15 * 60 * 1000L)
        .setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(layout))
        .build()
}
