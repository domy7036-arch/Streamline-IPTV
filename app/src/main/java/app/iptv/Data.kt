package app.iptv

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class Login(val server: String, val user: String, val pass: String)
data class Cat(val id: String, val name: String)
data class Profile(val id: String, val name: String, val color: Int)
data class Chan(val id: String, val num: Int, val name: String, val cat: String, val icon: String)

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
            Profile(o.getString("id"), o.getString("name"), o.optInt("color"))
        }
        return if (list.isEmpty()) listOf(Profile("p1", "You", 0)) else list
    }

    fun save(c: Context, list: List<Profile>) {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("id", it.id).put("name", it.name).put("color", it.color)) }
        prefs(c).edit().putString("profiles", a.toString()).apply()
    }
}

object Xtream {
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
            Chan(o.optString("stream_id"), o.optInt("num"), o.optString("name"), o.optString("category_id"), o.optString("stream_icon"))
        }
    }
}
