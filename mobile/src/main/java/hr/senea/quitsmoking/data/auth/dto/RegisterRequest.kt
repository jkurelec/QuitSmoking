package hr.senea.quitsmoking.data.auth.dto

data class RegisterRequest(
    val username: String,
    val firstname: String,
    val lastname: String,
    val email: String,
    val password: String
)
