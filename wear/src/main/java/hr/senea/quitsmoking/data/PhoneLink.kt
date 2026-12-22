package hr.senea.quitsmoking.data

import android.content.ComponentName
import android.content.Context
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import hr.senea.quitsmoking.complication.MainComplicationService
import hr.senea.quitsmoking.tile.MainTileService
import kotlinx.coroutines.tasks.await

object PhoneLink {
    // Sends to the phone(s) connected now; false if none could be reached.
    suspend fun send(context: Context, path: String, atMillis: Long = System.currentTimeMillis()): Boolean = try {
        val nodes = Wearable.getNodeClient(context).connectedNodes.await()
        val client = Wearable.getMessageClient(context)
        nodes.map { node -> runCatching { client.sendMessage(node.id, path, atMillis.toString().toByteArray()).await() }.isSuccess }
            .any { it }
    } catch (e: Exception) {
        false
    }

    // The phone's current state, straight from the data layer (when the app opens).
    suspend fun refresh(context: Context) {
        try {
            val items = Wearable.getDataClient(context).dataItems.await()
            try {
                items.firstOrNull { it.uri.path == WearContract.PATH_TODAY }?.let { item ->
                    store(context, WatchState.from(DataMapItem.fromDataItem(item).dataMap))
                }
            } finally {
                items.release()
            }
        } catch (e: Exception) {
            // Not connected: keep showing the last known state.
        }
    }

    fun store(context: Context, state: WatchState) {
        WatchStateCache.save(context, state)
        TileService.getUpdater(context).requestUpdate(MainTileService::class.java)
        ComplicationDataSourceUpdateRequester.create(context, ComponentName(context, MainComplicationService::class.java))
            .requestUpdateAll()
    }
}

// Receives the phone's updates even when the watch app isn't open.
class WatchListenerService : WearableListenerService() {
    override fun onDataChanged(events: DataEventBuffer) {
        events.forEach { event ->
            if (event.type == DataEvent.TYPE_CHANGED && event.dataItem.uri.path == WearContract.PATH_TODAY) {
                PhoneLink.store(this, WatchState.from(DataMapItem.fromDataItem(event.dataItem).dataMap))
            }
        }
    }
}
