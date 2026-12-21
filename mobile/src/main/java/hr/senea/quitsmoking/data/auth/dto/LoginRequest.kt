package hr.senea.quitsmoking.data.auth.dto

data class LoginRequest(
    val identifier: String,
    val password: String
)
