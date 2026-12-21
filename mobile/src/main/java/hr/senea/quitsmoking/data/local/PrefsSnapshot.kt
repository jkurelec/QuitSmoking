package hr.senea.quitsmoking.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import org.json.JSONObject

// Every value of a preferences DataStore, to and from JSON with its type, so a store can be put
// back exactly as it was. Used by the debug sample-data tool to back up the user's own data.
suspend fun DataStore<Preferences>.snapshotJson(): JSONObject {
    val json = JSONObject()
    data.first().asMap().forEach { (key, value) ->
        val type = when (value) {
            is String -> "s"
            is Int -> "i"
            is Long -> "l"
            is Double -> "d"
            is Float -> "f"
            is Boolean -> "b"
            else -> return@forEach
        }
        json.put(key.name, JSONObject().put("t", type).put("v", value))
    }
    return json
}

suspend fun DataStore<Preferences>.restoreJson(json: JSONObject) {
    edit { prefs ->
        prefs.clear()
        json.keys().forEach { name ->
            val entry = json.getJSONObject(name)
            when (entry.getString("t")) {
                "s" -> prefs[stringPreferencesKey(name)] = entry.getString("v")
                "i" -> prefs[intPreferencesKey(name)] = entry.getInt("v")
                "l" -> prefs[longPreferencesKey(name)] = entry.getLong("v")
                "d" -> prefs[doublePreferencesKey(name)] = entry.getDouble("v")
                "f" -> prefs[floatPreferencesKey(name)] = entry.getDouble("v").toFloat()
                "b" -> prefs[booleanPreferencesKey(name)] = entry.getBoolean("v")
            }
        }
    }
}
