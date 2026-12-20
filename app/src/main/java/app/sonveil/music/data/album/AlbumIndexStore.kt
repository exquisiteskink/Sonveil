package app.sonveil.music.data.album

import android.content.Context
import app.sonveil.music.data.remote.AlbumID3
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class AlbumIndexSnapshot(
    val version: Int = 2,
    val scopeHash: String,
    val updatedAt: Long = 0L,
    val lastFullSyncAt: Long = 0L,
    val albums: List<AlbumID3> = emptyList(),
)

/** Persistence seam for the account-scoped album summary index. */
interface AlbumIndexStore {
    fun load(scopeHash: String): AlbumIndexSnapshot?
    fun save(snapshot: AlbumIndexSnapshot)
}

/** Keeps one summary snapshot per account scope in private SharedPreferences. */
class SharedPreferencesAlbumIndexStore(context: Context) : AlbumIndexStore {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
    }

    override fun load(scopeHash: String): AlbumIndexSnapshot? {
        val raw = prefs.getString(scopeHash, null) ?: return null
        return try {
            json.decodeFromString<AlbumIndexSnapshot>(raw).takeIf { it.scopeHash == scopeHash }
        } catch (_: Exception) {
            prefs.edit().remove(scopeHash).apply()
            null
        }
    }

    override fun save(snapshot: AlbumIndexSnapshot) {
        prefs.edit().putString(snapshot.scopeHash, json.encodeToString(snapshot)).apply()
    }

    private companion object {
        const val PREFS_NAME = "album_index_v1"
    }
}
