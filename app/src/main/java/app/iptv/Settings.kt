package app.iptv

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

fun langName(code: String): String = when (code) {
    "ar" -> "Arabic"
    "en" -> "English"
    "off" -> "Off"
    else -> "Automatic"
}

fun nextOf(cur: String, options: List<String>): String {
    val i = options.indexOf(cur)
    return options[(i + 1) % options.size]
}

fun hostOf(server: String): String = Uri.parse(Xtream.base(server)).host ?: server

@Composable
fun SettingsScreen(
    s: AppSettings,
    liveCats: List<Cat>,
    movieCats: List<Cat>,
    showCats: List<Cat>,
    server: String,
    updated: String,
    onChange: (AppSettings) -> Unit,
    onSignOut: () -> Unit
) {
    var section by remember { mutableStateOf("Playback") }
    var choosingPin by remember { mutableStateOf(false) }
    var firstPin by remember { mutableStateOf("") }
    var pinMsg by remember { mutableStateOf<String?>(null) }
    var catKind by remember { mutableStateOf("live") }
    BackHandler(enabled = choosingPin) {
        choosingPin = false
        firstPin = ""
        pinMsg = null
    }
    if (choosingPin) {
        PinPad(
            title = if (firstPin.isEmpty()) "Choose a 4-digit PIN" else "Type the same PIN again",
            note = pinMsg ?: "Press Back to cancel."
        ) { pin ->
            if (firstPin.isEmpty()) {
                firstPin = pin
                pinMsg = null
            } else if (pin == firstPin) {
                onChange(s.copy(pin = pin))
                choosingPin = false
                firstPin = ""
                pinMsg = null
            } else {
                firstPin = ""
                pinMsg = "The two PINs didn't match. Start again."
            }
        }
        return
    }
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.width(250.dp)) {
            Text("Settings", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(18.dp))
            listOf("Playback", "Parental controls", "Categories", "Phone remote", "Account").forEach { sec ->
                CatRow(sec, section == sec) { section = sec }
            }
        }
        Spacer(Modifier.width(32.dp))
        Column(Modifier.weight(1f).fillMaxHeight()) {
            when (section) {
                "Playback" -> {
                    SectionTitle("Playback")
                    SettingRow("Auto-play next episode", if (s.autoplay) "On" else "Off") { onChange(s.copy(autoplay = !s.autoplay)) }
                    SettingRow("Audio language", langName(s.audio)) { onChange(s.copy(audio = nextOf(s.audio, listOf("", "ar", "en")))) }
                    SettingRow("Subtitles", langName(s.subs)) { onChange(s.copy(subs = nextOf(s.subs, listOf("", "off", "ar", "en")))) }
                    Note("Press OK on a row to change it. Languages only switch when the movie or channel has that audio or subtitle track.")
                }
                "Parental controls" -> {
                    SectionTitle("Parental controls")
                    if (s.pin.isBlank()) {
                        SettingRow("PIN", "Not set") { choosingPin = true }
                    } else {
                        SettingRow("Change PIN", "") { choosingPin = true }
                        SettingRow("Remove PIN", "") { onChange(s.copy(pin = "")) }
                    }
                    Note(
                        "With a PIN set, it's asked before opening Settings, managing profiles, and opening profiles you lock. " +
                            "Kids profiles never see Settings, and they skip any category you mark \"Hidden for kids\" under Categories."
                    )
                }
                "Categories" -> {
                    SectionTitle("Categories")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TabPill("Live TV", catKind == "live") { catKind = "live" }
                        TabPill("Movies", catKind == "movie") { catKind = "movie" }
                        TabPill("Shows", catKind == "show") { catKind = "show" }
                    }
                    Note("Press OK on a category to switch between Shown, Hidden for kids, and Hidden for everyone.")
                    val list = when (catKind) {
                        "live" -> liveCats
                        "movie" -> movieCats
                        else -> showCats
                    }
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(list) { c ->
                            val key = catKind + ":" + c.id
                            val v = s.hidden[key] ?: 0
                            SettingRow(
                                c.name,
                                when (v) {
                                    1 -> "Hidden for kids"
                                    2 -> "Hidden for everyone"
                                    else -> "Shown"
                                }
                            ) {
                                val nv = (v + 1) % 3
                                val m = s.hidden.toMutableMap()
                                if (nv == 0) {
                                    m.remove(key)
                                } else {
                                    m[key] = nv
                                }
                                onChange(s.copy(hidden = m))
                            }
                        }
                    }
                }
                "Phone remote" -> {
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    var on by remember { mutableStateOf(Remote.enabled(ctx)) }
                    var link by remember { mutableStateOf(Remote.link(ctx)) }
                    SectionTitle("Phone remote")
                    SettingRow("Phone remote", if (on) "On" else "Off") {
                        on = !on
                        val a = ctx as? android.app.Activity
                        if (a != null) Remote.setEnabled(a, on)
                        link = Remote.link(ctx)
                    }
                    if (on) {
                        Spacer(Modifier.height(14.dp))
                        Text("On your phone's browser, open:", color = Muted, fontSize = 18.sp)
                        Spacer(Modifier.height(6.dp))
                        Text(link, color = Blue, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
                        Spacer(Modifier.height(10.dp))
                    }
                    Note("Your phone must be on the same Wi-Fi as the TV. It works while Streamline is open. The 4-digit code at the end keeps other people's phones out. Tip: add the page to your phone's home screen.")
                }
                else -> {
                    SectionTitle("Account")
                    SettingRow("Provider", hostOf(server)) { }
                    SettingRow("Last updated", if (updated.isBlank()) "—" else updated) { }
                    SettingRow("App version", "1.4.1") { }
                    SettingRow("Sign out", "") { onSignOut() }
                    Note("Signing out removes your provider login from this TV. Profiles, favorites and resume points stay.")
                }
            }
        }
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(text, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(14.dp))
}

@Composable
fun Note(text: String) {
    Spacer(Modifier.height(10.dp))
    Text(text, color = Muted, fontSize = 16.sp)
    Spacer(Modifier.height(10.dp))
}

@Composable
fun SettingRow(label: String, value: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .onFocusChanged { focused = it.isFocused }
            .border(if (focused) 3.dp else 0.dp, Blue, RoundedCornerShape(12.dp))
            .background(Panel)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            color = Color.White,
            fontSize = 20.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(textDirection = TextDirection.Content),
            modifier = Modifier.weight(1f)
        )
        if (value.isNotEmpty()) {
            Spacer(Modifier.width(16.dp))
            Text(value, color = if (focused) Blue else Muted, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

fun digitOf(k: Key): String? = when (k) {
    Key.Zero, Key.NumPad0 -> "0"
    Key.One, Key.NumPad1 -> "1"
    Key.Two, Key.NumPad2 -> "2"
    Key.Three, Key.NumPad3 -> "3"
    Key.Four, Key.NumPad4 -> "4"
    Key.Five, Key.NumPad5 -> "5"
    Key.Six, Key.NumPad6 -> "6"
    Key.Seven, Key.NumPad7 -> "7"
    Key.Eight, Key.NumPad8 -> "8"
    Key.Nine, Key.NumPad9 -> "9"
    else -> null
}

@Composable
fun PinPad(title: String, note: String, onDone: (String) -> Unit) {
    var entered by remember(title) { mutableStateOf("") }
    val doneCb by rememberUpdatedState(onDone)
    val fr = remember { FocusRequester() }
    LaunchedEffect(title) {
        delay(120)
        try {
            fr.requestFocus()
        } catch (e: Exception) {
        }
    }
    fun press(d: String) {
        if (entered.length < 4) {
            entered += d
            if (entered.length == 4) {
                val pin = entered
                entered = ""
                doneCb(pin)
            }
        }
    }
    Column(
        Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) {
                    false
                } else {
                    val d = digitOf(e.key)
                    if (d != null) {
                        press(d)
                        true
                    } else {
                        false
                    }
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(title, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            repeat(4) { i ->
                Box(Modifier.size(26.dp).clip(CircleShape).background(if (i < entered.length) Blue else Raised))
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(note, color = Muted, fontSize = 17.sp)
        Spacer(Modifier.height(22.dp))
        val keys = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("Clear", "0", "Delete"))
        keys.forEach { rowKeys ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                rowKeys.forEach { k ->
                    KeyButton(k, if (k == "1") Modifier.focusRequester(fr) else Modifier) {
                        if (k == "Clear") {
                            entered = ""
                        } else if (k == "Delete") {
                            entered = entered.dropLast(1)
                        } else {
                            press(k)
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
fun KeyButton(label: String, modifier: Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier
            .size(96.dp, 58.dp)
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(14.dp))
            .background(if (focused) Blue else Raised)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (focused) Ink else Color.White, fontSize = if (label.length > 1) 17.sp else 24.sp, fontWeight = FontWeight.Bold)
    }
}
