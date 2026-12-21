package hr.senea.quitsmoking.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore by preferencesDataStore(name = "auth_prefs")

@Singleton
class TokenDataStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val accessTokenKey = stringPreferencesKey("access_token")

    val accessToken: Flow<String?> = context.dataStore.data.map { it[accessTokenKey] }

    suspend fun getAccessTokenSync(): String? = accessToken.first()

    suspend fun saveAccessToken(token: String) {
        context.dataStore.edit { prefs -> prefs[accessTokenKey] = token }
    }

    suspend fun clearAccessToken() {
        context.dataStore.edit { prefs -> prefs.remove(accessTokenKey) }
    }
}
