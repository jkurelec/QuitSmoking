package hr.senea.quitsmoking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

// The phone and the watch each keep a copy of the paths and keys they talk with (WearContract);
// they must stay identical, or taps on the watch silently go nowhere.
class WearContractTest {

    private fun constants(path: String): Map<String, String> {
        val text = File(path).readText()
        val body = text.substringAfter("object WearContract").substringBefore("\n}")
        return Regex("""const val (\w+) = "([^"]*)"""").findAll(body).associate { it.groupValues[1] to it.groupValues[2] }
    }

    @Test
    fun phoneAndWatchAgree() {
        val phone = constants("src/main/java/hr/senea/quitsmoking/wear/WearSync.kt")
        val watch = constants("../wear/src/main/java/hr/senea/quitsmoking/data/WatchState.kt")
        assertTrue(phone.isNotEmpty())
        assertEquals(phone, watch)
    }
}
