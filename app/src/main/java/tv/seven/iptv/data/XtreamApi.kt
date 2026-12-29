package tv.seven.iptv.data

import kotlinx.serialization.json.*
import retrofit2.http.*
import tv.seven.iptv.domain.*

interface XtreamApi {
    @GET("player_api.php?action=get_vod_info")
    suspend fun vodInfo(@Query("username") user: String, @Query("password") pass: String,
                        @Query("vod_id") id: String): JsonObject

    @GET("player_api.php?action=get_short_epg&limit=40")
    suspend fun shortEpg(@Query("username") user: String, @Query("password") pass: String,
                         @Query("stream_id") id: String): JsonObject

    @GET("player_api.php")
    suspend fun account(@Query("username") user: String, @Query("password") pass: String): JsonObject

    @GET("player_api.php")
    suspend fun list(@Query("username") user: String, @Query("password") pass: String,
                     @Query("action") action: String): JsonArray
}

// Os painéis Xtream alternam entre números e texto: ler tudo como texto.
private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull

suspend fun XtreamApi.load(p: Profile, kind: Kind): List<Media> {
    val (cats, streams, path) = when (kind) {
        Kind.LIVE -> Triple("get_live_categories", "get_live_streams", "live")
        Kind.MOVIE -> Triple("get_vod_categories", "get_vod_streams", "movie")
        Kind.SERIES -> Triple("get_series_categories", "get_series", "series")
    }
    val names = list(p.user, p.password, cats).map { it.jsonObject }
        .associate { it.str("category_id") to it.str("category_name") }
    val order = names.values.withIndex().associate { it.value to it.index }   // ordem do fornecedor
    val base = p.url.trimEnd('/')
    return list(p.user, p.password, streams).map { it.jsonObject }.mapNotNull { o ->
        val id = o.str(if (kind == Kind.SERIES) "series_id" else "stream_id") ?: return@mapNotNull null
        val ext = if (kind == Kind.LIVE) "ts" else o.str("container_extension") ?: "mp4"
        // séries: o URL é resolvido por episódio (get_series_info)
        val url = if (kind == Kind.SERIES) "" else "$base/$path/${p.user}/${p.password}/$id.$ext"
        Media(id, o.str("name").orEmpty(), kind, names[o.str("category_id")] ?: "Sem categoria",
            o.str("stream_icon") ?: o.str("cover"), url, o.str("epg_channel_id"))
    }.sortedBy { order[it.category] ?: Int.MAX_VALUE }
}
