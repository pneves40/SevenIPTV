package tv.seven.iptv.domain

import kotlinx.coroutines.flow.Flow

enum class Kind { LIVE, MOVIE, SERIES }
enum class SourceType { XTREAM, M3U }

data class Profile(val id: Long = 0, val name: String, val type: SourceType,
    val url: String, val user: String = "", val password: String = "")

data class Media(val id: String, val name: String, val kind: Kind, val category: String,
    val logo: String?, val url: String, val epgId: String? = null)

interface IptvRepository {
    fun profiles(): Flow<List<Profile>>
    suspend fun save(profile: Profile): Long
    suspend fun refresh(profile: Profile)
    fun categories(profileId: Long, kind: Kind): Flow<List<String>>
    fun media(profileId: Long, kind: Kind, category: String): Flow<List<Media>>
}
