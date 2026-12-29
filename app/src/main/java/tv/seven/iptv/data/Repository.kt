package tv.seven.iptv.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.xmlpull.v1.XmlPullParser
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import tv.seven.iptv.domain.*

class Repository(private val context: Context, private val db: SevenDb,
                 private val http: OkHttpClient = OkHttpClient.Builder()
                     .readTimeout(60, java.util.concurrent.TimeUnit.SECONDS).build()) : IptvRepository {
    private val dao = db.dao()

    companion object {
        private const val DAY = 24 * 60 * 60_000L
        @Volatile private var instance: Repository? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: context.applicationContext.let { app ->
                Repository(app, androidx.room.Room.databaseBuilder(app, SevenDb::class.java, "seven.db").build())
            }.also { instance = it }
        }
    }

    override fun profiles() = dao.profiles().map { list -> list.map {
        Profile(it.id, it.name, SourceType.valueOf(it.type), Crypto.decrypt(it.url), it.user, Crypto.decrypt(it.password))
    } }
    override suspend fun save(profile: Profile) = withContext(Dispatchers.IO) { with(profile) {
        dao.save(ProfileRow(id, name, type.name, Crypto.encrypt(url), user, Crypto.encrypt(password)))
    } }
    override fun categories(profileId: Long, kind: Kind) = dao.categories(profileId, kind.name)
    override fun media(profileId: Long, kind: Kind, category: String) =
        dao.media(profileId, kind.name, category).map { rows -> rows.map {
            Media(it.id, it.name, Kind.valueOf(it.kind), it.category, it.logo, it.url, it.epgId)
        } }

    // Transação única: se a atualização falhar, a cache anterior mantém-se.
    private val lock = Mutex()
    private val stamps = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
    fun lastUpdated(p: Profile, what: String) = stamps.getLong("${p.id}_$what", 0)
    private fun mark(p: Profile, what: String) = stamps.edit().putLong("${p.id}_$what", System.currentTimeMillis()).apply()
    private fun stale(p: Profile, what: String) = System.currentTimeMillis() - lastUpdated(p, what) >= DAY

    override suspend fun refresh(profile: Profile) = lock.withLock {
        refreshAll(profile)
        if (profile.type == SourceType.XTREAM) runCatching { refreshEpg(profile) }
        Unit
    }

    /** Atualiza só o que tem mais de 24 horas. Uma falha não impede o resto. */
    suspend fun refreshStale(p: Profile) = lock.withLock {
        Kind.entries.forEach { if (stale(p, it.name)) runCatching { updateKind(p, it) } }
        if (p.type == SourceType.XTREAM && stale(p, "EPG")) runCatching { refreshEpg(p) }
        Unit
    }

    suspend fun refreshKind(p: Profile, kind: Kind) = lock.withLock {
        updateKind(p, kind)
        if (kind == Kind.LIVE && p.type == SourceType.XTREAM) runCatching { refreshEpg(p) }
        Unit
    }

    /** XMLTV lido em fluxo; guarda só as próximas 24 horas. */
    private suspend fun refreshEpg(p: Profile) = withContext(Dispatchers.IO) {
        val url = (p.url.trimEnd('/') + "/xmltv.php").toHttpUrl().newBuilder()
            .addQueryParameter("username", p.user).addQueryParameter("password", p.password).build()
        http.newCall(Request.Builder().url(url).build()).execute().use { response ->
            check(response.isSuccessful) { "HTTP ${response.code}" }
            val xml = android.util.Xml.newPullParser().apply { setInput(response.body!!.byteStream(), null) }
            val date = java.text.SimpleDateFormat("yyyyMMddHHmmss Z", java.util.Locale.ROOT)
            fun time(k: String) = xml.getAttributeValue(null, k)?.let { runCatching { date.parse(it)?.time }.getOrNull() }
            val now = System.currentTimeMillis()
            db.withTransaction {
                dao.clearEpg(p.id)
                val batch = mutableListOf<EpgRow>()
                var channel: String? = null; var start = 0L; var end = 0L
                while (xml.next() != XmlPullParser.END_DOCUMENT) {
                    if (xml.eventType != XmlPullParser.START_TAG) continue
                    if (xml.name == "programme") {
                        channel = xml.getAttributeValue(null, "channel")
                        start = time("start") ?: 0; end = time("stop") ?: 0
                    } else if (xml.name == "title") {
                        val c = channel ?: continue
                        if (end > now && start < now + DAY) batch += EpgRow(p.id, c, start, end, xml.nextText())
                        channel = null
                        if (batch.size >= 500) { dao.insertEpg(batch.toList()); batch.clear() }
                    }
                }
                dao.insertEpg(batch)
            }
        }
        mark(p, "EPG")
    }

    private suspend fun updateKind(p: Profile, kind: Kind) {
        if (p.type == SourceType.M3U) return refreshAll(p)   // M3U é um só ficheiro
        withContext(Dispatchers.IO) {
            val items = api(p).load(p, kind)
            db.withTransaction { dao.clearKind(p.id, kind.name); items.chunked(500).forEach { insert(p.id, it) } }
        }
        mark(p, kind.name)
    }

    private suspend fun refreshAll(profile: Profile): Unit = withContext(Dispatchers.IO) {
        if (profile.type == SourceType.XTREAM) {
            val api = Retrofit.Builder().baseUrl(profile.url.trimEnd('/') + "/").client(http)
                .addConverterFactory(Json.asConverterFactory("application/json".toMediaType()))
                .build().create(XtreamApi::class.java)
            val all = Kind.entries.flatMap { api.load(profile, it) }
            db.withTransaction { dao.clear(profile.id); all.chunked(500).forEach { insert(profile.id, it) } }
        } else {
            val stream = if (profile.url.startsWith("http"))
                http.newCall(Request.Builder().url(profile.url).build()).execute().let {
                    if (!it.isSuccessful) { it.close(); error("HTTP ${it.code}") }
                    it.body!!.byteStream()
                }
            else context.contentResolver.openInputStream(Uri.parse(profile.url)) ?: error("Ficheiro inacessível")
            stream.bufferedReader().use { reader ->
                db.withTransaction {
                    dao.clear(profile.id)
                    M3uParser.parse(reader.lineSequence()).chunked(500).forEach { insert(profile.id, it) }
                }
            }
        }
        Kind.entries.forEach { mark(profile, it.name) }
    }

    private fun api(p: Profile) = Retrofit.Builder().baseUrl(p.url.trimEnd('/') + "/").client(http)
        .addConverterFactory(Json.asConverterFactory("application/json".toMediaType()))
        .build().create(XtreamApi::class.java)

    /** Fim da subscrição (epoch em segundos), se o painel o indicar. */
    suspend fun expiry(p: Profile): Long? = withContext(Dispatchers.IO) {
        if (p.type != SourceType.XTREAM) null else
            (api(p).account(p.user, p.password)["user_info"]?.jsonObject?.get("exp_date") as? JsonPrimitive)
                ?.contentOrNull?.toLongOrNull()
    }

    /** Programas das próximas 24 h; recorre ao guia curto se o XMLTV não tiver o canal. */
    suspend fun nowNext(p: Profile, m: Media): List<String> = withContext(Dispatchers.IO) {
        val clock = java.text.SimpleDateFormat("HH:mm", java.util.Locale.ROOT)
        fun line(ms: Long, title: String) = clock.format(java.util.Date(ms)) + "  " + title
        val saved = m.epgId?.let { dao.upcoming(p.id, it, System.currentTimeMillis()) }.orEmpty()
        if (saved.isNotEmpty()) saved.map { line(it.start, it.title) }
        else if (p.type != SourceType.XTREAM) emptyList()
        else runCatching {
            api(p).shortEpg(p.user, p.password, m.id)["epg_listings"]!!.jsonArray.map { item ->
                fun text(k: String) = item.jsonObject[k]!!.jsonPrimitive.content
                line(text("start_timestamp").toLong() * 1000,
                    String(android.util.Base64.decode(text("title"), android.util.Base64.DEFAULT)))
            }
        }.getOrDefault(emptyList())
    }

    fun search(profileId: Long, kind: Kind, query: String) = dao.search(profileId, kind.name, query).map { rows ->
        rows.map { Media(it.id, it.name, Kind.valueOf(it.kind), it.category, it.logo, it.url, it.epgId) }
    }
    suspend fun position(profileId: Long, m: Media) = dao.position(profileId, m.kind.name, m.id) ?: 0L
    suspend fun savePosition(profileId: Long, m: Media, ms: Long) =
        dao.watched(HistoryRow(profileId, m.kind.name, m.id, ms, System.currentTimeMillis()))

    suspend fun movieInfo(p: Profile, id: String): String = withContext(Dispatchers.IO) {
        if (p.type != SourceType.XTREAM) "" else runCatching {
            val info = api(p).vodInfo(p.user, p.password, id)["info"]!!.jsonObject
            fun text(k: String) = (info[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
            listOf(listOf(text("releasedate"), text("duration"), text("rating")).filter { it.isNotBlank() }
                .joinToString("  |  "), text("plot")).filter { it.isNotBlank() }.joinToString("\n\n")
        }.getOrDefault("")
    }

    private suspend fun insert(p: Long, items: List<Media>) = dao.insert(items.map {
        MediaRow(p, it.id, it.name, it.kind.name, it.category, it.logo, it.url, it.epgId)
    })
}
