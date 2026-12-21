package hr.senea.quitsmoking.util

import android.util.Base64
import org.json.JSONObject

object JwtUtils {

    private const val CLAIM_NAME = "http://schemas.xmlsoap.org/ws/2005/05/identity/claims/name"
    private const val CLAIM_ROLE = "http://schemas.microsoft.com/ws/2008/06/identity/claims/role"

    fun decodePayload(jwt: String): JSONObject? {
        return try {
            val parts = jwt.split(".")
            if (parts.size < 2) return null

            val payload = Base64.decode(
                parts[1],
                Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
            )
            JSONObject(String(payload, Charsets.UTF_8))
        } catch (e: Exception) {
            null
        }
    }

    fun getUsername(jwt: String): String? =
        decodePayload(jwt)?.takeIf { it.has(CLAIM_NAME) }?.optString(CLAIM_NAME)

    fun getUserId(jwt: String): Int? =
        decodePayload(jwt)?.optString("sub")?.toIntOrNull()

    fun getRole(jwt: String): Int? =
        decodePayload(jwt)?.optString(CLAIM_ROLE)?.toIntOrNull()
}
