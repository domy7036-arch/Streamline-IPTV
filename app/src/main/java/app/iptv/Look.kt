package app.iptv

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// ---------- shared look ----------
// Chrome stays the locked black and electric blue. Only the ambient glow changes,
// and it is taken from the artwork of whatever is featured or focused right now.
val GlassFill = Color(0x1FFFFFFF)    // glass panel fill
val GlassLine = Color(0x33FFFFFF)    // glass panel edge
val OnGlass = Color(0xFFD9DDD7)      // text on glass
val OnGlassDim = Color(0xFFA9B0BF)   // secondary text on glass

@Composable
fun focusScale(focused: Boolean, amount: Float = 1.05f): Float {
    val s by animateFloatAsState(
        targetValue = if (focused) amount else 1f,
        animationSpec = tween(durationMillis = 140),
        label = "focusScale"
    )
    return s
}

// One colour per poster, remembered so moving back and forth costs nothing.
private val ambientCache = java.util.concurrent.ConcurrentHashMap<String, Color>()

// Pulls one usable colour out of a poster. Returns null when the image cannot be read.
suspend fun ambientOf(url: String): Color? = withContext(Dispatchers.IO) {
    if (url.isBlank()) return@withContext null
    ambientCache[url]?.let { return@withContext it }
    try {
        val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        conn.connectTimeout = 6000
        conn.readTimeout = 6000
        conn.setRequestProperty("User-Agent", "Mozilla/5.0")
        val opts = android.graphics.BitmapFactory.Options()
        opts.inSampleSize = 8
        val bytes = conn.inputStream.use { it.readBytes() }
        conn.disconnect()
        val bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        if (bmp == null) {
            null
        } else {
            val w = 8
            val h = 8
            val small = android.graphics.Bitmap.createScaledBitmap(bmp, w, h, true)
            val px = IntArray(w * h)
            small.getPixels(px, 0, w, 0, 0, w, h)
            var r = 0.0
            var g = 0.0
            var b = 0.0
            var n = 0
            for (p in px) {
                if (android.graphics.Color.alpha(p) < 40) continue
                r += android.graphics.Color.red(p)
                g += android.graphics.Color.green(p)
                b += android.graphics.Color.blue(p)
                n++
            }
            if (n == 0) {
                null
            } else {
                val hsv = FloatArray(3)
                android.graphics.Color.RGBToHSV((r / n).toInt(), (g / n).toInt(), (b / n).toInt(), hsv)
                hsv[1] = (hsv[1] * 1.7f).coerceIn(0.35f, 0.9f)
                hsv[2] = 0.60f
                val out = Color(android.graphics.Color.HSVToColor(hsv))
                if (ambientCache.size > 400) ambientCache.clear()
                ambientCache[url] = out
                out
            }
        }
    } catch (e: Exception) {
        null
    }
}

// Full-screen ambient wash. The glow colour fades as it changes, so moving between
// posters shifts the whole screen's tint instead of snapping.
@Composable
fun Backdrop(glow: Color) {
    val g by animateColorAsState(targetValue = glow, animationSpec = tween(420), label = "ambient")
    Canvas(Modifier.fillMaxSize()) {
        drawRect(color = Ink)
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(g.copy(alpha = 0.62f), g.copy(alpha = 0.22f), Color.Transparent),
                center = Offset(size.width * 0.62f, size.height * 0.22f),
                radius = size.height * 1.05f
            )
        )
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Transparent, Ink.copy(alpha = 0.45f), Ink),
                startY = size.height * 0.34f,
                endY = size.height
            )
        )
    }
}

// Glass container used for the top menu and rails.
@Composable
fun GlassBar(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(GlassFill)
            .border(1.dp, GlassLine, RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

// Blue Play pill for the hero.
@Composable
fun HeroPlay(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val s = focusScale(focused, 1.06f)
    Row(
        modifier
            .scale(s)
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(50))
            .background(Blue)
            .border(if (focused) 2.dp else 0.dp, Color.White, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 26.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("\u25B6", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text("  " + label, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
}

// Round glass buttons for the hero (plus and info).
@Composable
fun HeroCircle(symbol: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val s = focusScale(focused, 1.10f)
    Box(
        modifier
            .scale(s)
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(50))
            .background(if (focused) Blue else GlassFill)
            .border(1.dp, if (focused) Color.White else GlassLine, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 17.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(symbol, color = if (focused) Ink else Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
}
