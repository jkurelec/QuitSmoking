package hr.senea.quitsmoking.data.remote.cookie

import android.content.Context
import android.content.SharedPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PersistentCookieJar @Inject constructor(
    @ApplicationContext context: Context
) : CookieJar {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("cookie_prefs", Context.MODE_PRIVATE)

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        val editor = prefs.edit()
        cookies.forEach { cookie ->
            editor.putString(cookie.name, cookie.toString())
        }
        editor.apply()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val cookies = mutableListOf<Cookie>()
        prefs.all.values.forEach { value ->
            val cookieString = value as? String ?: return@forEach
            Cookie.parse(url, cookieString)?.let { cookies.add(it) }
        }
        return cookies
    }

    fun clear() {
        prefs.edit().clear().apply()
    }
}
