package hr.senea.quitsmoking.ui.auth

import android.content.Context
import android.util.Patterns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import hr.senea.quitsmoking.R
import hr.senea.quitsmoking.data.auth.AuthRepository
import hr.senea.quitsmoking.data.auth.AuthResult
import hr.senea.quitsmoking.data.auth.dto.LoginRequest
import hr.senea.quitsmoking.data.auth.dto.RegisterRequest
import hr.senea.quitsmoking.util.Validators
import kotlinx.coroutines.launch
import javax.inject.Inject

// Registration is split over two pages so neither is crammed: personal details, then password.
enum class RegisterStep { DETAILS, PASSWORD }

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val repository: AuthRepository,
    @param:ApplicationContext private val context: Context
) : ViewModel() {

    var loginIdentifier by mutableStateOf("")
        private set

    var username by mutableStateOf("")
        private set

    var password by mutableStateOf("")
        private set

    var confirmPassword by mutableStateOf("")
        private set

    var firstname by mutableStateOf("")
        private set

    var lastname by mutableStateOf("")
        private set

    var email by mutableStateOf("")
        private set

    var isRegister by mutableStateOf(false)
        private set

    var registerStep by mutableStateOf(RegisterStep.DETAILS)
        private set

    var loading by mutableStateOf(false)
        private set

    var errorMessage by mutableStateOf<String?>(null)
        private set

    var loginSuccess by mutableStateOf(false)
        private set

    val usernameError: Boolean
        get() = isRegister && username.isNotBlank() && !Validators.isValidUsername(username)

    val firstnameError: Boolean
        get() = isRegister && firstname.isNotBlank() && !Validators.isValidFirstname(firstname.trim())

    val lastnameError: Boolean
        get() = isRegister && lastname.isNotBlank() && !Validators.isValidLastname(lastname.trim())

    val emailError: Boolean
        get() = isRegister && email.isNotBlank() && !isValidEmail(email.trim())

    val passwordError: Boolean
        get() = isRegister && password.isNotBlank() && !Validators.isValidPassword(password)

    val confirmPasswordError: Boolean
        get() = isRegister && confirmPassword.isNotBlank() && confirmPassword != password

    // Editing any field clears the form-level error: it described the previous attempt, and
    // leaving it up after the field was fixed reads as still wrong. Names are stored as typed and
    // capitalized on submit; rewriting the text on every keystroke fights the keyboard.
    fun onLoginIdentifierChanged(value: String) { loginIdentifier = value; errorMessage = null }
    fun onUsernameChanged(value: String) { username = value; errorMessage = null }
    fun onPasswordChanged(value: String) { password = value; errorMessage = null }
    fun onConfirmPasswordChanged(value: String) { confirmPassword = value; errorMessage = null }
    fun onFirstnameChanged(value: String) { firstname = value; errorMessage = null }
    fun onLastnameChanged(value: String) { lastname = value; errorMessage = null }
    fun onEmailChanged(value: String) { email = value; errorMessage = null }

    fun switchMode(register: Boolean) {
        isRegister = register
        registerStep = RegisterStep.DETAILS
        errorMessage = null
        confirmPassword = ""
    }

    // Register page 1 -> 2: only lets the user on to the password page once the details are valid.
    fun continueToPassword() {
        val detailsError = validateDetails()
        errorMessage = detailsError
        if (detailsError == null) registerStep = RegisterStep.PASSWORD
    }

    fun backToDetails() {
        registerStep = RegisterStep.DETAILS
        errorMessage = null
    }

    private fun validateDetails(): String? = when {
        !Validators.isValidUsername(username) -> context.getString(R.string.auth_error_username)
        !Validators.isValidFirstname(firstname.trim()) -> context.getString(R.string.auth_error_firstname)
        !Validators.isValidLastname(lastname.trim()) -> context.getString(R.string.auth_error_lastname)
        !isValidEmail(email.trim()) -> context.getString(R.string.invalid_email)
        else -> null
    }

    private fun isValidEmail(email: String): Boolean {
        return Patterns.EMAIL_ADDRESS.matcher(email).matches()
    }

    fun login() {
        if (loading) return
        viewModelScope.launch {
            loading = true
            errorMessage = null

            when (val result = repository.login(LoginRequest(loginIdentifier, password))) {
                is AuthResult.Success -> loginSuccess = true
                is AuthResult.Error -> errorMessage = result.message
            }

            loading = false
        }
    }

    fun register() {
        if (loading) return
        validateDetails()?.let {
            registerStep = RegisterStep.DETAILS
            errorMessage = it
            return
        }
        if (!Validators.isValidPassword(password)) {
            errorMessage = context.getString(R.string.auth_error_password)
            return
        }
        if (password != confirmPassword) {
            errorMessage = context.getString(R.string.passwords_do_not_match)
            return
        }

        viewModelScope.launch {
            loading = true
            errorMessage = null

            val result = repository.register(
                RegisterRequest(
                    username = username,
                    password = password,
                    firstname = Validators.capitalizeFirst(firstname.trim()),
                    lastname = Validators.capitalizeFirst(lastname.trim()),
                    email = email.trim()
                )
            )

            when (result) {
                is AuthResult.Success -> loginSuccess = true
                is AuthResult.Error -> errorMessage = result.message
            }

            loading = false
        }
    }
}
