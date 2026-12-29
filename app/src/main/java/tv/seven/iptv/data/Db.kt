package tv.seven.iptv.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "profiles")
data class ProfileRow(@PrimaryKey(autoGenerate = true) val id: Long, val name: String, val type: String,
    val url: String, val user: String, val password: String)

@Entity(tableName = "media", primaryKeys = ["profileId", "kind", "id"],
    indices = [Index("profileId", "kind", "category")])
data class MediaRow(val profileId: Long, val id: String, val name: String, val kind: String,
    val category: String, val logo: String?, val url: String, val epgId: String?)

// Separadas de "media" para sobreviverem à atualização da playlist
@Entity(tableName = "favorites", primaryKeys = ["profileId", "kind", "id"])
data class FavoriteRow(val profileId: Long, val kind: String, val id: String)

@Entity(tableName = "history", primaryKeys = ["profileId", "kind", "id"])
data class HistoryRow(val profileId: Long, val kind: String, val id: String, val positionMs: Long, val watchedAt: Long)

@Entity(tableName = "epg", primaryKeys = ["profileId", "channelId", "start"])
data class EpgRow(val profileId: Long, val channelId: String, val start: Long, val end: Long, val title: String)

@Dao
interface IptvDao {
    @Query("SELECT * FROM profiles") fun profiles(): Flow<List<ProfileRow>>
    @Upsert suspend fun save(p: ProfileRow): Long
    @Query("SELECT category FROM media WHERE profileId=:p AND kind=:k GROUP BY category ORDER BY MIN(rowid)")
    fun categories(p: Long, k: String): Flow<List<String>>
    @Query("SELECT * FROM media WHERE profileId=:p AND kind=:k AND category=:c ORDER BY rowid")
    fun media(p: Long, k: String, c: String): Flow<List<MediaRow>>
    @Query("DELETE FROM media WHERE profileId=:p") suspend fun clear(p: Long)
    @Query("DELETE FROM media WHERE profileId=:p AND kind=:k") suspend fun clearKind(p: Long, k: String)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(rows: List<MediaRow>)
    @Query("DELETE FROM epg WHERE profileId=:p") suspend fun clearEpg(p: Long)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertEpg(rows: List<EpgRow>)
    @Query("SELECT * FROM epg WHERE profileId=:p AND channelId=:c AND `end`>:now ORDER BY start LIMIT 40")
    suspend fun upcoming(p: Long, c: String, now: Long): List<EpgRow>
    @Upsert suspend fun favorite(f: FavoriteRow)
    @Delete suspend fun unfavorite(f: FavoriteRow)
    @Upsert suspend fun watched(h: HistoryRow)
    @Query("SELECT positionMs FROM history WHERE profileId=:p AND kind=:k AND id=:id")
    suspend fun position(p: Long, k: String, id: String): Long?
    @Query("SELECT * FROM media WHERE profileId=:p AND kind=:k AND name LIKE '%' || :q || '%' ORDER BY rowid LIMIT 200")
    fun search(p: Long, k: String, q: String): Flow<List<MediaRow>>
}

@Database(entities = [ProfileRow::class, MediaRow::class, FavoriteRow::class, HistoryRow::class, EpgRow::class],
    version = 1, exportSchema = false)
abstract class SevenDb : RoomDatabase() { abstract fun dao(): IptvDao }
