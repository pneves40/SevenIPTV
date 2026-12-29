package tv.seven.iptv.data

import android.content.Context
import tv.seven.iptv.domain.Kind
import java.security.MessageDigest

class Parental(context: Context) {
    private val prefs = context.getSharedPreferences("parental", Context.MODE_PRIVATE)
    private fun hash(pin: String) = MessageDigest.getInstance("SHA-256").digest(pin.toByteArray()).joinToString("") { "%02x".format(it) }
    val hasPin get() = prefs.contains("pin")
    fun set(pin: String) = prefs.edit().putString("pin", hash(pin)).apply()
    fun check(pin: String) = prefs.getString("pin", null) == hash(pin)
    private fun key(p: Long, kind: Kind) = if (kind == Kind.LIVE) "locked_$p" else "locked_${p}_${kind.name}"
    fun locked(profile: Long, kind: Kind = Kind.LIVE): Set<String> =
        prefs.getStringSet(key(profile, kind), emptySet())!!.toSet()
    fun save(profile: Long, kind: Kind, ids: Set<String>) = prefs.edit().putStringSet(key(profile, kind), ids).apply()
    fun toggle(profile: Long, id: String): Set<String> {
        val next = locked(profile).let { if (id in it) it - id else it + id }
        save(profile, Kind.LIVE, next)
        return next
    }
}
