package hr.senea.quitsmoking.data.auth

import hr.senea.quitsmoking.data.auth.dto.LoginRequest
import hr.senea.quitsmoking.data.auth.dto.RegisterRequest
import hr.senea.quitsmoking.data.local.TokenDataStore
import hr.senea.quitsmoking.data.remote.cookie.PersistentCookieJar
import hr.senea.quitsmoking.util.JwtUtils
import javax.inject.Inject

sealed class AuthResult {
    data class Success(val username: String) : AuthResult()
    data class Error(val message: String) : AuthResult()
}

class AuthRepository @Inject constructor(
    private val api: AuthApiService,
    private val tokenDataStore: TokenDataStore,
    private val cookieJar: PersistentCookieJar
) {

    suspend fun login(dto: LoginRequest): AuthResult {
        return try {
            val response = api.login(dto)
            if (response.isSuccessful && response.body() != null) {
                val token = response.body()!!.accessToken
                tokenDataStore.saveAccessToken(token)
                val username = JwtUtils.getUsername(token) ?: dto.identifier
                AuthResult.Success(username)
            } else {
                AuthResult.Error("Invalid username or password")
            }
        } catch (e: Exception) {
            AuthResult.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun register(dto: RegisterRequest): AuthResult {
        return try {
            val response = api.register(dto)
            if (response.isSuccessful && response.body() != null) {
                val token = response.body()!!.accessToken
                tokenDataStore.saveAccessToken(token)
                val username = JwtUtils.getUsername(token) ?: dto.username
                AuthResult.Success(username)
            } else {
                AuthResult.Error("Registration failed — username or email may already be taken")
            }
        } catch (e: Exception) {
            AuthResult.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun logout() {
        tokenDataStore.clearAccessToken()
        cookieJar.clear()
    }

    suspend fun hasActiveSession(): Boolean {
        return tokenDataStore.getAccessTokenSync() != null
    }
}
