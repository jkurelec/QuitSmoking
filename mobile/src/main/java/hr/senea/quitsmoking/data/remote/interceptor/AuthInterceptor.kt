package hr.senea.quitsmoking.data.remote.interceptor

import dagger.Lazy
import hr.senea.quitsmoking.data.auth.AuthApiService
import hr.senea.quitsmoking.data.local.TokenDataStore
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthInterceptor @Inject constructor(
    private val tokenDataStore: TokenDataStore,
    private val authApiService: Lazy<AuthApiService>
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()

        // Auth endpoints (login/register/refresh) never get a Bearer token attached
        if (originalRequest.url.encodedPath.contains("/auth/")) {
            return chain.proceed(originalRequest)
        }

        val token = runBlocking { tokenDataStore.getAccessTokenSync() }
        val response = chain.proceed(attachToken(originalRequest, token))

        if (response.code != 401) {
            return response
        }

        // Access token expired — refresh once, then retry the original request
        synchronized(this) {
            response.close()

            val newToken = runBlocking { refreshAccessToken() }

            return chain.proceed(attachToken(originalRequest, newToken))
            // If refresh failed, newToken is null — request goes out unauthenticated,
            // naturally comes back 401 again, and the repository layer decides what to do
            // (e.g. force logout) rather than the interceptor guessing.
        }
    }

    private fun attachToken(request: Request, token: String?): Request {
        return if (token != null) {
            request.newBuilder().addHeader("Authorization", "Bearer $token").build()
        } else {
            request
        }
    }

    private suspend fun refreshAccessToken(): String? {
        return try {
            val refreshResponse = authApiService.get().refresh()
            if (refreshResponse.isSuccessful) {
                val newToken = refreshResponse.body()?.accessToken
                newToken?.let { tokenDataStore.saveAccessToken(it) }
                newToken
            } else {
                tokenDataStore.clearAccessToken()
                null
            }
        } catch (e: Exception) {
            null
        }
    }
}
