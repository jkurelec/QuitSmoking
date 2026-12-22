package hr.senea.quitsmoking.data.log

// Nicotine replacement products (for people quitting with patches, gum and the like).
enum class NrtType(val key: String) {
    PATCH("patch"),
    GUM("gum"),
    LOZENGE("lozenge"),
    INHALER("inhaler"),
    SPRAY("spray");

    companion object {
        fun fromKey(key: String?): NrtType? = entries.firstOrNull { it.key == key }
    }
}

// One use of a nicotine replacement product: when, and which.
data class NrtEntry(val atMillis: Long, val type: NrtType) {
    fun encode(): String = "$atMillis;${type.key}"

    companion object {
        fun decode(value: String): NrtEntry? {
            val parts = value.split(';')
            val at = parts.getOrNull(0)?.toLongOrNull() ?: return null
            val type = NrtType.fromKey(parts.getOrNull(1)) ?: return null
            return NrtEntry(at, type)
        }
    }
}
