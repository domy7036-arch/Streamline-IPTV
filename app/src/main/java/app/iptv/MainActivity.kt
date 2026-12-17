package app.iptv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val Ink = Color(0xFF08090C)
val Blue = Color(0xFF3D8BFF)
val Muted = Color(0xFFA9B0BF)
val Panel = Color(0xFF12151C)
val Raised = Color(0xFF1C202A)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { App() }
    }
}

@Composable
fun App() {
    val ctx = LocalContext.current
    var login by remember { mutableStateOf(Store.load(ctx)) }
    var profile by remember { mutableStateOf<String?>(null) }
    BackHandler(enabled = profile != null) { profile = null }
    Box(Modifier.fillMaxSize().background(Ink).padding(horizontal = 48.dp, vertical = 27.dp)) {
        val l = login
        val p = profile
        when {
            l == null -> LoginScreen { login = it }
            p == null -> Profiles { profile = it }
            else -> Home(p, l) {
                Store.clear(ctx)
                login = null
                profile = null
            }
        }
    }
}

@Composable
fun LoginScreen(onDone: (Login) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var server by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text("Connect your provider", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(8.dp))
        Text("Typed once. Saved only on this TV.", color = Muted, fontSize = 18.sp)
        Spacer(Modifier.height(28.dp))
        Field("Server address", server, { server = it })
        Field("Username", user, { user = it })
        Field("Password", pass, { pass = it }, secret = true)
        PrimaryButton(if (busy) "Connecting…" else "Connect") {
            if (!busy) {
                busy = true
                err = null
                scope.launch {
                    try {
                        val l = Login(server.trim(), user.trim(), pass.trim())
                        val ok = withContext(Dispatchers.IO) { Xtream.check(l) }
                        if (ok) {
                            Store.save(ctx, l)
                            onDone(l)
                        } else {
                            err = "Those details were not accepted."
                        }
                    } catch (e: Exception) {
                        err = "Could not connect: " + (e.message ?: "unknown error")
                    }
                    busy = false
                }
            }
        }
        val e = err
        if (e != null) {
            Spacer(Modifier.height(16.dp))
            Text(e, color = Color(0xFFFF8A80), fontSize = 18.sp)
        }
    }
}

@Composable
fun Field(label: String, value: String, onChange: (String) -> Unit, secret: Boolean = false) {
    var focused by remember { mutableStateOf(false) }
    Column(Modifier.width(560.dp)) {
        Text(label, color = Muted, fontSize = 16.sp)
        Spacer(Modifier.height(6.dp))
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = 22.sp),
            cursorBrush = SolidColor(Blue),
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused }
                .border(if (focused) 3.dp else 1.dp, if (focused) Blue else Muted, RoundedCornerShape(12.dp))
                .background(Panel, RoundedCornerShape(12.dp))
                .padding(14.dp)
        )
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
fun PrimaryButton(label: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        Modifier
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(50))
            .background(if (focused) Blue else Raised)
            .clickable(onClick = onClick)
            .padding(horizontal = 40.dp, vertical = 14.dp)
    ) {
        Text(label, color = if (focused) Ink else Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun Profiles(onPick: (String) -> Unit) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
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
fun Home(name: String, login: Login, onSignOut: () -> Unit) {
    var tab by remember { mutableStateOf("Home") }
    var cats by remember { mutableStateOf<List<Cat>>(emptyList()) }
    var chans by remember { mutableStateOf<List<Chan>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var err by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(login) {
        try {
            val r = withContext(Dispatchers.IO) { Pair(Xtream.liveCats(login), Xtream.liveStreams(login)) }
            cats = r.first
            chans = r.second
        } catch (e: Exception) {
            err = e.message ?: "Could not load channels"
        }
        loading = false
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf("Home", "Live TV", "Shows", "Movies").forEach { t -> TabPill(t, t == tab) { tab = t } }
            Spacer(Modifier.weight(1f))
            TabPill("Sign out", false) { onSignOut() }
        }
        Spacer(Modifier.height(24.dp))
        if (tab == "Live TV") {
            LiveScreen(cats, chans, loading, err)
        } else {
            Text("Hi $name — $tab comes in a later version.", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Text(if (loading) "Loading your channels…" else "${chans.size} live channels loaded.", color = Muted, fontSize = 20.sp)
        }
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

@Composable
fun LiveScreen(cats: List<Cat>, chans: List<Chan>, loading: Boolean, err: String?) {
    if (loading) {
        Text("Loading channels…", color = Muted, fontSize = 24.sp)
    } else if (err != null) {
        Text("Could not load channels: $err", color = Color(0xFFFF8A80), fontSize = 20.sp)
    } else {
        var sel by remember { mutableStateOf<String?>(null) }
        val list = remember(sel, chans) { if (sel == null) chans else chans.filter { it.cat == sel } }
        Row(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.width(300.dp).fillMaxHeight()) {
                item { CatRow("All channels", sel == null) { sel = null } }
                items(cats) { c -> CatRow(c.name, sel == c.id) { sel = c.id } }
            }
            Spacer(Modifier.width(28.dp))
            LazyColumn(Modifier.weight(1f).fillMaxHeight()) {
                items(list) { c -> ChanRow(c) }
            }
        }
    }
}

@Composable
fun CatRow(label: String, selected: Boolean, onFocus: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(12.dp))
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocus()
            }
            .background(if (focused) Blue else if (selected) Color(0x333D8BFF) else Color.Transparent)
            .clickable { onFocus() }
            .padding(horizontal = 18.dp, vertical = 12.dp)
    ) {
        Text(
            label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = if (focused) Ink else if (selected) Color.White else Muted,
            fontSize = 20.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            style = TextStyle(textDirection = TextDirection.Content)
        )
    }
}

@Composable
fun ChanRow(c: Chan) {
    var focused by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(12.dp))
            .onFocusChanged { focused = it.isFocused }
            .border(if (focused) 3.dp else 0.dp, Blue, RoundedCornerShape(12.dp))
            .background(Panel)
            .clickable { }
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("${c.num}", color = Muted, fontSize = 18.sp, modifier = Modifier.width(64.dp))
        Text(
            c.name,
            color = Color.White,
            fontSize = 22.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(textDirection = TextDirection.Content),
            modifier = Modifier.weight(1f)
        )
    }
}
