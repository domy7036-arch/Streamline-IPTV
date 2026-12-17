package app.iptv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Ink = Color(0xFF08090C)
val Blue = Color(0xFF3D8BFF)
val Muted = Color(0xFFA9B0BF)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { App() }
    }
}

@Composable
fun App() {
    var profile by remember { mutableStateOf<String?>(null) }
    BackHandler(enabled = profile != null) { profile = null }
    Box(Modifier.fillMaxSize().background(Ink).padding(horizontal = 48.dp, vertical = 27.dp)) {
        val p = profile
        if (p == null) Profiles { profile = it } else Home(p)
    }
}

@Composable
fun Profiles(onPick: (String) -> Unit) {
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Who’s watching?", color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(48.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(48.dp)) {
            listOf("You", "Family", "Kids").forEach { name -> Tile(name) { onPick(name) } }
        }
    }
}

@Composable
fun Tile(name: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Column(
        Modifier
            .onFocusChanged { focused = it.isFocused }
            .scale(if (focused) 1.1f else 1f)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(140.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(Color(0xFF8CB8FF), Blue)))
                .border(if (focused) 5.dp else 0.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(name.first().toString(), color = Ink, fontSize = 56.sp, fontWeight = FontWeight.ExtraBold)
        }
        Spacer(Modifier.height(14.dp))
        Text(name, color = if (focused) Color.White else Muted, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun Home(name: String) {
    var tab by remember { mutableStateOf("Home") }
    Column(Modifier.fillMaxSize().padding(horizontal = 64.dp, vertical = 32.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf("Home", "Live TV", "Shows", "Movies").forEach { t -> TabPill(t, t == tab) { tab = t } }
        }
        Spacer(Modifier.height(48.dp))
        Text("Hi $name — this is the first test build.", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Text("Current tab: $tab. Press Back to change profile.", color = Muted, fontSize = 20.sp)
    }
}

@Composable
fun TabPill(label: String, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val bg = if (focused) Blue else Color.Transparent
    val fg = if (focused) Ink else if (selected) Color.White else Muted
    Box(
        Modifier
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(50))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 10.dp)
    ) {
        Text(label, color = fg, fontSize = 20.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
    }
}
