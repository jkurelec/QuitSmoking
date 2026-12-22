package hr.senea.quitsmoking.data.log

// What went with a cigarette or a craving, picked (optionally) when recording it. The key is what's
// stored, so it must never change; labels and icons live in the UI (ui/log/TriggerUi.kt).
enum class Trigger(val key: String) {
    COFFEE("coffee"),
    MEAL("meal"),
    STRESS("stress"),
    BREAK("break"),
    SOCIAL("social"),
    ALCOHOL("alcohol"),
    BOREDOM("boredom"),
    DRIVING("driving"),
    OTHER("other");

    companion object {
        fun fromKey(key: String?): Trigger? = entries.firstOrNull { it.key == key }
    }
}
