package app.iptv

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder

object Remote {
    private val PORTS = listOf(8765, 8766, 8899, 9123)
    @Volatile
    private var port = 8765
    private var server: ServerSocket? = null
    private var activity: Activity? = null
    private val main = Handler(Looper.getMainLooper())

    @Volatile
    var onText: ((String) -> Unit)? = null

    private fun prefs(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun enabled(c: Context): Boolean = prefs(c).getBoolean("remote_on", false)

    fun code(c: Context): String {
        val p = prefs(c)
        var code = p.getString("remote_code", "") ?: ""
        if (code.length != 4) {
            code = (1000..9999).random().toString()
            p.edit().putString("remote_code", code).apply()
        }
        return code
    }

    fun setEnabled(a: Activity, on: Boolean) {
        prefs(a).edit().putBoolean("remote_on", on).apply()
        if (on) start(a) else stop()
    }

    fun address(): String {
        try {
            for (ni in NetworkInterface.getNetworkInterfaces()) {
                if (!ni.isUp || ni.isLoopback) continue
                for (ad in ni.inetAddresses) {
                    if (ad is Inet4Address && !ad.isLoopbackAddress && ad.isSiteLocalAddress) return ad.hostAddress ?: ""
                }
            }
        } catch (e: Exception) {
        }
        return ""
    }

    fun link(c: Context): String {
        val ip = address()
        return if (ip.isEmpty()) "Not connected to Wi-Fi" else "http://$ip:$port/" + code(c)
    }

    @Synchronized
    fun start(a: Activity) {
        activity = a
        if (server != null || !enabled(a)) return
        val code = code(a)
        var opened: ServerSocket? = null
        for (pt in PORTS) {
            try {
                opened = ServerSocket(pt)
                port = pt
                break
            } catch (e: Exception) {
            }
        }
        val ss = opened ?: return
        server = ss
        Thread {
            while (!ss.isClosed) {
                val sock = try {
                    ss.accept()
                } catch (e: Exception) {
                    break
                }
                Thread { handle(sock, code) }.start()
            }
        }.start()
    }

    @Synchronized
    fun stop() {
        try {
            server?.close()
        } catch (e: Exception) {
        }
        server = null
    }

    fun detach(a: Activity) {
        if (activity === a) activity = null
    }

    private fun keyCode(k: String): Int? = when (k) {
        "up" -> KeyEvent.KEYCODE_DPAD_UP
        "down" -> KeyEvent.KEYCODE_DPAD_DOWN
        "left" -> KeyEvent.KEYCODE_DPAD_LEFT
        "right" -> KeyEvent.KEYCODE_DPAD_RIGHT
        "ok" -> KeyEvent.KEYCODE_DPAD_CENTER
        "back" -> KeyEvent.KEYCODE_BACK
        "menu" -> KeyEvent.KEYCODE_MENU
        "playpause" -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        "chup" -> KeyEvent.KEYCODE_CHANNEL_UP
        "chdown" -> KeyEvent.KEYCODE_CHANNEL_DOWN
        else -> if (k.length == 1 && k[0] in '0'..'9') KeyEvent.KEYCODE_0 + (k[0] - '0') else null
    }

    private fun press(code: Int, hold: Boolean) {
        main.post {
            val a = activity ?: return@post
            val t = SystemClock.uptimeMillis()
            a.dispatchKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0))
            if (hold) {
                a.dispatchKeyEvent(KeyEvent(t, t + 600, KeyEvent.ACTION_DOWN, code, 1))
                a.dispatchKeyEvent(KeyEvent(t, t + 700, KeyEvent.ACTION_DOWN, code, 2))
            }
            a.dispatchKeyEvent(KeyEvent(t, SystemClock.uptimeMillis() + (if (hold) 800 else 0), KeyEvent.ACTION_UP, code, 0))
        }
    }

    private fun handle(sock: Socket, code: String) {
        try {
            sock.soTimeout = 5000
            val r = BufferedReader(InputStreamReader(sock.getInputStream()))
            val first = r.readLine() ?: return
            while (true) {
                val line = r.readLine() ?: break
                if (line.isEmpty()) break
            }
            val path = first.split(" ").getOrNull(1) ?: "/"
            val route = path.substringBefore("?")
            val query = path.substringAfter("?", "")
            val params = query.split("&").filter { it.contains("=") }.associate {
                it.substringBefore("=") to URLDecoder.decode(it.substringAfter("="), "UTF-8")
            }
            val parts = route.trim('/').split("/")
            if (parts.getOrNull(0) != code) {
                reply(sock, 404, "text/plain", "Not found")
                return
            }
            when (parts.getOrNull(1) ?: "") {
                "" -> reply(sock, 200, "text/html; charset=utf-8", page(code))
                "key" -> {
                    val kc = keyCode(params["k"] ?: "")
                    if (kc != null) press(kc, params["hold"] == "1")
                    reply(sock, 200, "text/plain", "ok")
                }
                "text" -> {
                    val t = params["t"] ?: ""
                    val cb = onText
                    if (cb != null) main.post { cb(t) }
                    reply(sock, 200, "text/plain", if (cb != null) "ok" else "nosearch")
                }
                else -> reply(sock, 404, "text/plain", "Not found")
            }
        } catch (e: Exception) {
        } finally {
            try {
                sock.close()
            } catch (e: Exception) {
            }
        }
    }

    private fun reply(sock: Socket, status: Int, type: String, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val head = "HTTP/1.1 $status " + (if (status == 200) "OK" else "Not Found") + "\r\n" +
            "Content-Type: $type\r\nContent-Length: ${bytes.size}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n"
        val out = sock.getOutputStream()
        out.write(head.toByteArray(Charsets.UTF_8))
        out.write(bytes)
        out.flush()
    }

    private fun page(code: String): String = """<!DOCTYPE html>
<html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1,user-scalable=no">
<title>Streamline Remote</title>
<style>
*{box-sizing:border-box;-webkit-tap-highlight-color:transparent;user-select:none}
body{margin:0;background:#181E1C;color:#fff;font-family:system-ui,sans-serif;display:flex;flex-direction:column;align-items:center;padding:18px 16px 30px;min-height:100vh}
h1{font-size:20px;letter-spacing:2px;margin:4px 0 14px}h1 span{color:#F2F3F0}
button{background:#2A312D;color:#fff;border:0;border-radius:16px;font-size:20px;font-weight:600;touch-action:manipulation}
button:active{background:#F2F3F0;color:#181E1C}
.pad{display:grid;grid-template-columns:repeat(3,84px);grid-template-rows:repeat(3,84px);gap:10px;margin:6px 0 14px}
.pad .ok{background:#F2F3F0;color:#181E1C;border-radius:50%}
.row{display:flex;gap:10px;margin-bottom:10px;width:272px}.row button{flex:1;height:56px}
.nums{display:grid;grid-template-columns:repeat(3,84px);gap:10px;margin:6px 0 16px}.nums button{height:56px}
.type{width:272px;display:flex;gap:8px}input{flex:1;background:#20261F;border:2px solid #2A312D;border-radius:14px;color:#fff;font-size:18px;padding:12px;user-select:text}
input:focus{outline:none;border-color:#F2F3F0}.type button{padding:0 16px;height:52px}
p{color:#AEB5AE;font-size:13px;width:272px;text-align:center;margin:8px 0 0}
</style></head><body>
<h1>STREAM<span>LINE</span></h1>
<div class="pad">
<span></span><button data-k="up">▲</button><span></span>
<button data-k="left">◀</button><button class="ok" data-k="ok">OK</button><button data-k="right">▶</button>
<span></span><button data-k="down">▼</button><span></span>
</div>
<div class="row"><button data-k="back">Back</button><button data-k="ok" data-hold="1">Hold OK</button><button data-k="playpause">⏯</button></div>
<div class="row"><button data-k="chdown">CH −</button><button data-k="chup">CH +</button></div>
<div class="nums">
<button data-k="1">1</button><button data-k="2">2</button><button data-k="3">3</button>
<button data-k="4">4</button><button data-k="5">5</button><button data-k="6">6</button>
<button data-k="7">7</button><button data-k="8">8</button><button data-k="9">9</button>
<span></span><button data-k="0">0</button><span></span>
</div>
<div class="type"><input id="t" placeholder="Type to search…" autocomplete="off"><button id="send">Go</button></div>
<p id="msg">Open Search on the TV first, then type here.</p>
<script>
var base='/$code/';
document.querySelectorAll('button[data-k]').forEach(function(b){
 b.addEventListener('click',function(){fetch(base+'key?k='+b.dataset.k+(b.dataset.hold?'&hold=1':'')).catch(function(){});if(navigator.vibrate)navigator.vibrate(15);});
});
var t=document.getElementById('t'),msg=document.getElementById('msg'),timer=null;
function send(){fetch(base+'text?t='+encodeURIComponent(t.value)).then(function(r){return r.text()}).then(function(x){
 msg.textContent=x=='nosearch'?'Open Search on the TV first, then type here.':'Sent to the TV.';}).catch(function(){msg.textContent='Could not reach the TV.';});}
t.addEventListener('input',function(){clearTimeout(timer);timer=setTimeout(send,350);});
document.getElementById('send').addEventListener('click',send);
</script></body></html>"""
}
