package hr.senea.quitsmoking.util

object Validators {

    private val usernameRegex = Regex("^[a-zA-Z0-9]+\$")
    private val nameRegex = Regex("^[a-zA-Z]+\$")
    private val passwordRegex = Regex(
        "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[!@#\$%^&*(),.?\":{}|<>]).{8,}\$"
    )

    fun isValidUsername(value: String): Boolean =
        value.length in 4..15 && usernameRegex.matches(value)

    fun isValidFirstname(value: String): Boolean =
        value.length in 3..15 && nameRegex.matches(value)

    fun isValidLastname(value: String): Boolean =
        value.length in 3..15 && nameRegex.matches(value)

    fun isValidPassword(value: String): Boolean =
        passwordRegex.matches(value)

    // Forces just the first character to uppercase as the user types, leaving the rest of what
    // they typed untouched (not a full title-case/every-word transform).
    fun capitalizeFirst(value: String): String =
        value.replaceFirstChar { it.uppercase() }
}
