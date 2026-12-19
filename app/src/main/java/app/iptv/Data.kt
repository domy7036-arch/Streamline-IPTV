package app.iptv

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class Info(
    val plot: String = "",
    val cast: String = "",
    val director: String = "",
    val genre: String = "",
    val year: String = "",
    val rating: String = "",
    val duration: String = "",
    val trailer: String = ""
)
data class HistEntry(
    val kind: String,
    val id: String,
    val title: String,
    val image: String,
    val ext: String,
    val seriesId: String,
    val season: Int,
    val at: Long
)

data class Login(val server: String, val user: String, val pass: String)
data class Cat(val id: String, val name: String)
data class Vod(val id: String, val name: String, val icon: String, val cat: String, val ext: String, val added: Long)
data class Series(val id: String, val name: String, val cover: String, val cat: String, val plot: String, val modified: Long)
data class Episode(val id: String, val num: Int, val title: String, val ext: String, val season: Int, val image: String)
data class PlayItem(val kind: String, val id: String, val title: String, val image: String, val ext: String, val seriesId: String = "", val season: Int = 0)
data class Progress(val item: PlayItem, val pos: Long, val dur: Long, val at: Long)
data class Profile(val id: String, val name: String, val color: Int, val kids: Boolean = false, val locked: Boolean = false)
data class EpgItem(val title: String, val start: Long, val end: Long)
data class Favs(val live: Set<String>, val movie: Set<String>, val show: Set<String>)
data class AppSettings(
    val autoplay: Boolean = true,
    val pin: String = "",
    val audio: String = "",
    val subs: String = "",
    val hidden: Map<String, Int> = emptyMap()
)

fun AppSettings.hides(kind: String, catId: String, kids: Boolean): Boolean {
    val v = hidden[kind + ":" + catId] ?: 0
    return v == 2 || (kids && v == 1)
}
data class Chan(val id: String, val num: Int, val name: String, val cat: String, val icon: String, val archive: Int = 0)
data class ArchiveItem(val title: String, val start: Long, val end: Long, val startText: String)

object Store {
    private fun prefs(c: Context) = c.getSharedPreferences("iptv", Context.MODE_PRIVATE)

    fun load(c: Context): Login? {
        val p = prefs(c)
        val s = p.getString("server", null) ?: return null
        return Login(s, p.getString("user", "") ?: "", p.getString("pass", "") ?: "")
    }

    fun save(c: Context, l: Login) {
        prefs(c).edit().putString("server", l.server).putString("user", l.user).putString("pass", l.pass).apply()
    }

    fun clear(c: Context) {
        prefs(c).edit().remove("server").remove("user").remove("pass").apply()
    }
}

object ProfileStore {
    private fun prefs(c: Context) = c.getSharedPreferences("iptv", Context.MODE_PRIVATE)

    fun load(c: Context): List<Profile> {
        val s = prefs(c).getString("profiles", null) ?: return listOf(Profile("p1", "You", 0))
        val a = JSONArray(s)
        val list = (0 until a.length()).map {
            val o = a.getJSONObject(it)
            Profile(o.getString("id"), o.getString("name"), o.optInt("color"), o.optBoolean("kids"), o.optBoolean("locked"))
        }
        return if (list.isEmpty()) listOf(Profile("p1", "You", 0)) else list
    }

    fun save(c: Context, list: List<Profile>) {
        val a = JSONArray()
        list.forEach {
            a.put(JSONObject().put("id", it.id).put("name", it.name).put("color", it.color).put("kids", it.kids).put("locked", it.locked))
        }
        prefs(c).edit().putString("profiles", a.toString()).apply()
    }
}

object SettingsStore {
    private fun prefs(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun load(c: Context): AppSettings {
        val p = prefs(c)
        val h = mutableMapOf<String, Int>()
        try {
            val o = JSONObject(p.getString("hidden", "{}") ?: "{}")
            val keys = o.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                h[k] = o.optInt(k)
            }
        } catch (e: Exception) {
        }
        return AppSettings(
            p.getBoolean("autoplay", true),
            p.getString("pin", "") ?: "",
            p.getString("audio", "") ?: "",
            p.getString("subs", "") ?: "",
            h
        )
    }

    fun save(c: Context, s: AppSettings) {
        val o = JSONObject()
        s.hidden.forEach { (k, v) -> if (v > 0) o.put(k, v) }
        prefs(c).edit()
            .putBoolean("autoplay", s.autoplay)
            .putString("pin", s.pin)
            .putString("audio", s.audio)
            .putString("subs", s.subs)
            .putString("hidden", o.toString())
            .apply()
    }
}

object FavStore {
    private fun prefs(c: Context) = c.getSharedPreferences("favorites", Context.MODE_PRIVATE)

    fun get(c: Context, profileId: String, kind: String): Set<String> =
        prefs(c).getStringSet(profileId + "_" + kind, null)?.toSet() ?: emptySet()

    fun toggle(c: Context, profileId: String, kind: String, id: String) {
        val cur = get(c, profileId, kind).toMutableSet()
        if (!cur.add(id)) cur.remove(id)
        prefs(c).edit().putStringSet(profileId + "_" + kind, cur).apply()
    }
}

object RecentStore {
    private fun prefs(c: Context) = c.getSharedPreferences("recent", Context.MODE_PRIVATE)

    fun get(c: Context, profileId: String): List<String> =
        (prefs(c).getString("r_" + profileId, "") ?: "").split(",").filter { it.isNotBlank() }

    fun add(c: Context, profileId: String, id: String) {
        val list = (listOf(id) + get(c, profileId).filter { it != id }).take(15)
        prefs(c).edit().putString("r_" + profileId, list.joinToString(",")).apply()
    }
}

object Epg {
    private val cache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, List<EpgItem>>>()
    private val gate = Semaphore(4)

    fun text(s: String): String {
        if (s.isBlank()) return s
        return try {
            val t = String(android.util.Base64.decode(s, android.util.Base64.DEFAULT), Charsets.UTF_8).trim()
            if (t.isEmpty() || t.contains('\uFFFD')) s else t
        } catch (e: Exception) {
            s
        }
    }

    private fun upcoming(list: List<EpgItem>): List<EpgItem> {
        val now = System.currentTimeMillis() / 1000
        return list.filter { it.end > now }.take(2)
    }

    fun peek(id: String): List<EpgItem> = upcoming(cache[id]?.second ?: emptyList())

    suspend fun get(l: Login, id: String): List<EpgItem> {
        val hit = cache[id]
        if (hit != null && System.currentTimeMillis() - hit.first < 10 * 60 * 1000) return upcoming(hit.second)
        val list = try {
            gate.withPermit { withContext(Dispatchers.IO) { Xtream.shortEpg(l, id) } }
        } catch (e: Exception) {
            emptyList()
        }
        cache[id] = Pair(System.currentTimeMillis(), list)
        return upcoming(list)
    }
}

object ProgressStore {
    private fun prefs(c: Context) = c.getSharedPreferences("progress", Context.MODE_PRIVATE)

    fun all(c: Context, profileId: String): List<Progress> {
        val s = prefs(c).getString("p_$profileId", null) ?: return emptyList()
        return try {
            val a = JSONArray(s)
            (0 until a.length()).map {
                val o = a.getJSONObject(it)
                Progress(
                    PlayItem(o.optString("kind"), o.optString("id"), o.optString("title"), o.optString("image"), o.optString("ext"), o.optString("seriesId"), o.optInt("season")),
                    o.optLong("pos"), o.optLong("dur"), o.optLong("at")
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun get(c: Context, profileId: String, kind: String, id: String): Progress? =
        all(c, profileId).firstOrNull { it.item.kind == kind && it.item.id == id }

    fun save(c: Context, profileId: String, p: Progress) {
        val done = p.dur > 0 && p.pos >= p.dur * 95 / 100
        if (!done && p.pos < 20000) return
        val rest = all(c, profileId).filter { !(it.item.kind == p.item.kind && it.item.id == p.item.id) }
        val list = (if (done) rest else listOf(p) + rest).take(60)
        val a = JSONArray()
        list.forEach { x ->
            a.put(
                JSONObject().put("kind", x.item.kind).put("id", x.item.id).put("title", x.item.title)
                    .put("image", x.item.image).put("ext", x.item.ext).put("seriesId", x.item.seriesId)
                    .put("season", x.item.season).put("pos", x.pos).put("dur", x.dur).put("at", x.at)
            )
        }
        prefs(c).edit().putString("p_$profileId", a.toString()).apply()
    }

    fun remove(c: Context, profileId: String, p: Progress) {
        val rest = all(c, profileId).filter {
            if (p.item.kind == "episode") {
                !(it.item.kind == "episode" && it.item.seriesId == p.item.seriesId)
            } else {
                !(it.item.kind == p.item.kind && it.item.id == p.item.id)
            }
        }
        val a = JSONArray()
        rest.forEach { x ->
            a.put(
                JSONObject().put("kind", x.item.kind).put("id", x.item.id).put("title", x.item.title)
                    .put("image", x.item.image).put("ext", x.item.ext).put("seriesId", x.item.seriesId)
                    .put("season", x.item.season).put("pos", x.pos).put("dur", x.dur).put("at", x.at)
            )
        }
        prefs(c).edit().putString("p_$profileId", a.toString()).apply()
    }
}

object HistoryStore {
    private fun prefs(c: Context) = c.getSharedPreferences("history", Context.MODE_PRIVATE)

    fun all(c: Context, profileId: String): List<HistEntry> {
        val raw = prefs(c).getString("h_$profileId", null) ?: return emptyList()
        return try {
            val a = JSONArray(raw)
            (0 until a.length()).map {
                val o = a.getJSONObject(it)
                HistEntry(o.optString("kind"), o.optString("id"), o.optString("title"), o.optString("image"),
                    o.optString("ext"), o.optString("seriesId"), o.optInt("season"), o.optLong("at"))
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun write(c: Context, profileId: String, list: List<HistEntry>) {
        val a = JSONArray()
        list.forEach { x ->
            a.put(
                JSONObject().put("kind", x.kind).put("id", x.id).put("title", x.title).put("image", x.image)
                    .put("ext", x.ext).put("seriesId", x.seriesId).put("season", x.season).put("at", x.at)
            )
        }
        prefs(c).edit().putString("h_$profileId", a.toString()).apply()
    }

    fun add(c: Context, profileId: String, e: HistEntry) {
        val rest = all(c, profileId).filter { !(it.kind == e.kind && it.id == e.id) }
        write(c, profileId, (listOf(e) + rest).take(200))
    }

    fun remove(c: Context, profileId: String, e: HistEntry) {
        write(c, profileId, all(c, profileId).filter { !(it.kind == e.kind && it.id == e.id) })
    }

    fun clear(c: Context, profileId: String) {
        prefs(c).edit().remove("h_$profileId").apply()
    }
}

object PictureStore {
    private fun prefs(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun get(c: Context): Int = prefs(c).getInt("picture", 0)

    fun set(c: Context, v: Int) {
        prefs(c).edit().putInt("picture", v).apply()
    }
}

object Xtream {
    fun vodUrl(l: Login, item: PlayItem): String =
        if (item.kind == "catchup") item.ext else base(l.server) + (if (item.kind == "movie") "/movie/" else "/series/") + Uri.encode(l.user) + "/" +
            Uri.encode(l.pass) + "/" + item.id + "." + item.ext.ifBlank { "mp4" }

    private fun catList(l: Login, action: String): List<Cat> {
        val a = JSONArray(get(l, action))
        return (0 until a.length()).map {
            val o = a.getJSONObject(it)
            Cat(o.optString("category_id"), o.optString("category_name"))
        }
    }

    fun vodCats(l: Login) = catList(l, "get_vod_categories")
    fun seriesCats(l: Login) = catList(l, "get_series_categories")

    fun vods(l: Login): List<Vod> {
        val a = JSONArray(get(l, "get_vod_streams"))
        return (0 until a.length()).map {
            val o = a.getJSONObject(it)
            Vod(o.optString("stream_id"), o.optString("name"), o.optString("stream_icon"), o.optString("category_id"),
                o.optString("container_extension").ifBlank { "mp4" }, o.optString("added").toLongOrNull() ?: 0L)
        }
    }

    fun series(l: Login): List<Series> {
        val a = JSONArray(get(l, "get_series"))
        return (0 until a.length()).map {
            val o = a.getJSONObject(it)
            Series(o.optString("series_id"), o.optString("name"), o.optString("cover"), o.optString("category_id"),
                o.optString("plot"), o.optString("last_modified").toLongOrNull() ?: 0L)
        }
    }

    fun archive(l: Login, streamId: String): List<ArchiveItem> {
        val j = JSONObject(get(l, "get_simple_data_table&stream_id=" + streamId))
        val a = j.optJSONArray("epg_listings") ?: return emptyList()
        val now = System.currentTimeMillis() / 1000
        val out = mutableListOf<ArchiveItem>()
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            if (o.optInt("has_archive") != 1) continue
            val start = o.optString("start_timestamp").toLongOrNull() ?: continue
            val end = o.optString("stop_timestamp").toLongOrNull() ?: continue
            if (end > now) continue
            out.add(ArchiveItem(Epg.text(o.optString("title")), start, end, o.optString("start")))
        }
        return out.sortedByDescending { it.start }.take(200)
    }

    fun timeshiftUrl(l: Login, streamId: String, item: ArchiveItem): String {
        val minutes = ((item.end - item.start) / 60).coerceAtLeast(1L)
        val parts = item.startText.trim().split(" ")
        val when0 = if (parts.size >= 2 && parts[0].length == 10) {
            parts[0] + ":" + parts[1].take(5).replace(":", "-")
        } else {
            java.text.SimpleDateFormat("yyyy-MM-dd:HH-mm", java.util.Locale.US).format(java.util.Date(item.start * 1000))
        }
        return base(l.server) + "/timeshift/" + Uri.encode(l.user) + "/" + Uri.encode(l.pass) + "/" +
            minutes + "/" + when0 + "/" + streamId + ".ts"
    }

    fun shortEpg(l: Login, streamId: String): List<EpgItem> {
        val j = JSONObject(get(l, "get_short_epg&stream_id=" + streamId + "&limit=4"))
        val a = j.optJSONArray("epg_listings") ?: return emptyList()
        val out = mutableListOf<EpgItem>()
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            val start = o.optString("start_timestamp").toLongOrNull() ?: continue
            val end = o.optString("stop_timestamp").toLongOrNull() ?: o.optString("end_timestamp").toLongOrNull() ?: continue
            out.add(EpgItem(Epg.text(o.optString("title")), start, end))
        }
        return out.sortedBy { it.start }
    }

    fun infoFrom(o: JSONObject?): Info {
        if (o == null) return Info()
        fun pick(vararg keys: String): String {
            for (k in keys) {
                val v = o.optString(k).trim()
                if (v.isNotEmpty() && v != "null") return v
            }
            return ""
        }
        val date = pick("releasedate", "release_date", "releaseDate", "year")
        val yt = pick("youtube_trailer", "trailer")
        val trailer = when {
            yt.isEmpty() -> ""
            yt.contains("v=") -> yt.substringAfter("v=").substringBefore("&")
            yt.contains("youtu.be/") -> yt.substringAfter("youtu.be/").substringBefore("?")
            yt.contains("/") -> yt.substringAfterLast("/")
            else -> yt
        }
        val r = pick("rating", "rating_5based")
        val rating = r.toDoubleOrNull()?.let { if (it <= 0.0) "" else "%.1f".format(java.util.Locale.US, it) } ?: r
        return Info(
            plot = pick("plot", "description"),
            cast = pick("cast", "actors"),
            director = pick("director"),
            genre = pick("genre"),
            year = date.take(4),
            rating = rating,
            duration = pick("duration"),
            trailer = trailer
        )
    }

    fun vodInfo(l: Login, id: String): Info {
        val j = JSONObject(get(l, "get_vod_info&vod_id=" + id))
        return infoFrom(j.optJSONObject("info"))
    }

    fun seriesAll(l: Login, seriesId: String): Pair<Info, List<Episode>> {
        val j = JSONObject(get(l, "get_series_info&series_id=" + seriesId))
        return Pair(infoFrom(j.optJSONObject("info")), episodesFrom(j))
    }

    fun episodes(l: Login, seriesId: String): List<Episode> =
        episodesFrom(JSONObject(get(l, "get_series_info&series_id=" + seriesId)))

    private fun episodesFrom(j: JSONObject): List<Episode> {
        val out = mutableListOf<Episode>()
        fun addArr(a: JSONArray, seasonKey: Int?) {
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                val info = o.optJSONObject("info")
                val season = if (o.has("season")) o.optInt("season") else (seasonKey ?: 1)
                out.add(Episode(o.optString("id"), o.optInt("episode_num"), o.optString("title"),
                    o.optString("container_extension").ifBlank { "mp4" }, season, info?.optString("movie_image") ?: ""))
            }
        }
        val obj = j.optJSONObject("episodes")
        if (obj != null) {
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val a = obj.optJSONArray(k) ?: continue
                addArr(a, k.toIntOrNull())
            }
        } else {
            val arr = j.optJSONArray("episodes")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val a = arr.optJSONArray(i) ?: continue
                    addArr(a, i + 1)
                }
            }
        }
        return out.sortedWith(compareBy<Episode>({ it.season }, { it.num }))
    }
    fun liveUrl(l: Login, id: String, ext: String): String =
        base(l.server) + "/live/" + Uri.encode(l.user) + "/" + Uri.encode(l.pass) + "/" + id + "." + ext

    fun base(server: String): String {
        var s = server.trim().trimEnd('/')
        if (!s.startsWith("http://") && !s.startsWith("https://")) s = "http://$s"
        return s
    }

    private fun get(l: Login, action: String?): String {
        val q = "username=" + URLEncoder.encode(l.user, "UTF-8") +
            "&password=" + URLEncoder.encode(l.pass, "UTF-8") +
            (if (action != null) "&action=$action" else "")
        val c = URL(base(l.server) + "/player_api.php?" + q).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 60000
        c.setRequestProperty("User-Agent", "Mozilla/5.0")
        try {
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    fun check(l: Login): Boolean {
        val j = JSONObject(get(l, null))
        return j.optJSONObject("user_info")?.optString("auth") == "1"
    }

    fun liveCats(l: Login): List<Cat> {
        val a = JSONArray(get(l, "get_live_categories"))
        return (0 until a.length()).map {
            val o = a.getJSONObject(it)
            Cat(o.optString("category_id"), o.optString("category_name"))
        }
    }

    fun liveStreams(l: Login): List<Chan> {
        val a = JSONArray(get(l, "get_live_streams"))
        return (0 until a.length()).map {
            val o = a.getJSONObject(it)
            val days = if (o.optInt("tv_archive") == 1) o.optInt("tv_archive_duration").coerceAtLeast(1) else 0
            Chan(o.optString("stream_id"), o.optInt("num"), o.optString("name"), o.optString("category_id"), o.optString("stream_icon"), days)
        }
    }
}
