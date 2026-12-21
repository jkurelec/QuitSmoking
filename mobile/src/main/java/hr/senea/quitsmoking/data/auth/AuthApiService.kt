package hr.senea.quitsmoking.data.auth

import hr.senea.quitsmoking.data.auth.dto.AuthResponse
import hr.senea.quitsmoking.data.auth.dto.LoginRequest
import hr.senea.quitsmoking.data.auth.dto.RegisterRequest
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

interface AuthApiService {

    @POST("auth/login")
    suspend fun login(@Body request: LoginRequest): Response<AuthResponse>

    @POST("auth/register")
    suspend fun register(@Body request: RegisterRequest): Response<AuthResponse>

    @POST("auth/refresh")
    suspend fun refresh(): Response<AuthResponse>
}
