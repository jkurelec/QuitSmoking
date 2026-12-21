package hr.senea.quitsmoking.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.onboardingDataStore by preferencesDataStore(name = "onboarding")

// Remembers that the first-run welcome (sign in / register / skip) has been dealt with, so it's
// only offered once. Signing in later goes through the account screen instead.
@Singleton
class OnboardingStore @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    private val welcomeDoneKey = booleanPreferencesKey("welcome_done")

    val welcomeDone: Flow<Boolean> = context.onboardingDataStore.data.map { it[welcomeDoneKey] ?: false }

    suspend fun markWelcomeDone() {
        context.onboardingDataStore.edit { it[welcomeDoneKey] = true }
    }
}
