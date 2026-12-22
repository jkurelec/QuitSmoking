package hr.senea.quitsmoking.complication

import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import hr.senea.quitsmoking.R
import hr.senea.quitsmoking.data.WatchStateCache

// Short text for a watch face: today's count against the limit ("3/12"), or days smoke-free.
class MainComplicationService : SuspendingComplicationDataSourceService() {

    override fun getPreviewData(type: ComplicationType): ComplicationData? =
        if (type == ComplicationType.SHORT_TEXT) data("3/12", getString(R.string.complication_label)) else null

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val state = WatchStateCache.load(this)
        val text = when {
            state == null || !state.hasPlan -> "–"
            state.smokeFree -> getString(R.string.complication_days, ((System.currentTimeMillis() - state.smokeFreeSince) / 86_400_000L).toInt())
            else -> "${state.smoked}/${state.limit}"
        }
        return data(text, getString(R.string.complication_label))
    }

    private fun data(text: String, description: String) =
        ShortTextComplicationData.Builder(
            text = PlainComplicationText.Builder(text).build(),
            contentDescription = PlainComplicationText.Builder(description).build()
        ).build()
}
