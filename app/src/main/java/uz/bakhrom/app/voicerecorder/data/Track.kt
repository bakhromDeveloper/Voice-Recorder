package uz.bakhrom.app.voicerecorder.data

import org.json.JSONArray
import org.json.JSONObject
import uz.bakhrom.app.voicerecorder.audio.Fx
import uz.bakhrom.app.voicerecorder.audio.Style
import java.io.File

data class Track(
    val id: String,
    val title: String,
    val createdAt: Long,
    val durationMs: Long,
    val fileName: String,
    val favorite: Boolean = false,
    val imported: Boolean = false,
    val fx: Fx = Fx(),
) {
    /** Length that is actually played and exported, after trimming. */
    val playableMs: Long
        get() = (if (fx.trimEndMs < 0) durationMs else fx.trimEndMs) - fx.trimStartMs
}

/** Keeps the track list in a JSON file next to the audio files in app-private storage. */
class TrackStore(filesDir: File) {
    val dir = File(filesDir, "tracks").apply { mkdirs() }
    private val index = File(filesDir, "tracks.json")

    fun fileOf(track: Track) = File(dir, track.fileName)

    fun load(): List<Track> {
        if (!index.exists()) return emptyList()
        val array = runCatching { JSONArray(index.readText()) }.getOrNull() ?: return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            runCatching { fromJson(array.getJSONObject(i)) }.getOrNull()
        }.filter { fileOf(it).exists() }
    }

    fun save(tracks: List<Track>) {
        val array = JSONArray()
        tracks.forEach { array.put(toJson(it)) }
        index.writeText(array.toString())
    }

    private fun toJson(t: Track) = JSONObject().apply {
        put("id", t.id); put("title", t.title); put("createdAt", t.createdAt)
        put("durationMs", t.durationMs); put("fileName", t.fileName)
        put("favorite", t.favorite); put("imported", t.imported)
        put("fx", JSONObject().apply {
            put("enabled", t.fx.enabled); put("style", t.fx.style.name); put("noise", t.fx.noise)
            put("treble", t.fx.treble); put("mids", t.fx.mids); put("bass", t.fx.bass)
            put("boost", t.fx.boost); put("trimStartMs", t.fx.trimStartMs); put("trimEndMs", t.fx.trimEndMs)
        })
    }

    private fun fromJson(o: JSONObject): Track {
        val f = o.getJSONObject("fx")
        return Track(
            id = o.getString("id"),
            title = o.getString("title"),
            createdAt = o.getLong("createdAt"),
            durationMs = o.getLong("durationMs"),
            fileName = o.getString("fileName"),
            favorite = o.optBoolean("favorite"),
            imported = o.optBoolean("imported"),
            fx = Fx(
                enabled = f.optBoolean("enabled", true),
                style = runCatching { Style.valueOf(f.getString("style")) }.getOrDefault(Style.STANDARD),
                noise = f.optInt("noise", 5),
                treble = f.optInt("treble"), mids = f.optInt("mids"), bass = f.optInt("bass"),
                boost = f.optInt("boost"),
                trimStartMs = f.optLong("trimStartMs"), trimEndMs = f.optLong("trimEndMs", -1),
            ),
        )
    }
}
