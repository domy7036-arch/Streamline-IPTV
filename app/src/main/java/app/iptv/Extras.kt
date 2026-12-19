@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package app.iptv

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun dayLabel(at: Long): String {
    val cal = java.util.Calendar.getInstance()
    fun dayNum(t: Long): Long {
        cal.timeInMillis = t
        return cal.get(java.util.Calendar.YEAR) * 1000L + cal.get(java.util.Calendar.DAY_OF_YEAR)
    }
    val today = dayNum(System.currentTimeMillis())
    val d = dayNum(at)
    return when {
        d == today -> "Today"
        d == dayNum(System.currentTimeMillis() - 86400000L) -> "Yesterday"
        else -> SimpleDateFormat("EEEE d MMMM", Locale.getDefault()).format(Date(at))
    }
}

@Composable
fun HistoryScreen(history: List<HistEntry>, state: LazyListState, nav: Nav) {
    var confirm by remember { mutableStateOf(false) }
    LaunchedEffect(confirm) {
        if (confirm) {
            delay(4000)
            confirm = false
        }
    }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val groups = remember(history) { history.groupBy { dayLabel(it.at) }.toList() }
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Watch history", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.weight(1f))
            if (history.isNotEmpty()) {
                PrimaryButton(if (confirm) "Press again to clear" else "Clear history") {
                    if (confirm) {
                        confirm = false
                        nav.clearHist()
                    } else {
                        confirm = true
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        if (history.isEmpty()) {
            Text("Nothing here yet. Movies, episodes and channels you watch on this profile will show up here.", color = Muted, fontSize = 20.sp)
        } else {
            Text("Press OK to watch again · Hold OK to remove one item", color = Muted, fontSize = 16.sp)
            Spacer(Modifier.height(10.dp))
            LazyColumn(Modifier.fillMaxSize(), state = state) {
                groups.forEach { (day, list) ->
                    item(key = "d|" + day) {
                        Text(day, color = Blue, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
                    }
                    items(list, key = { it.kind + "|" + it.id }) { e ->
                        val key = "hist|" + e.kind + "|" + e.id
                        HistRow(e, timeFmt.format(Date(e.at)), nav.restoreKey == key, nav.onRestored, { nav.removeHist(e) }) {
                            nav.openHist(e, key)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HistRow(e: HistEntry, time: String, restore: Boolean, onRestored: () -> Unit, onLong: () -> Unit, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val fr = remember { FocusRequester() }
    RestoreFocus(restore, fr, onRestored)
    val live = e.kind == "live"
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(12.dp))
            .onFocusChanged { focused = it.isFocused }
            .border(if (focused) 3.dp else 0.dp, Blue, RoundedCornerShape(12.dp))
            .background(Panel)
            .focusRequester(fr)
            .okClick(onLong, onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(if (live) 72.dp else 48.dp, if (live) 44.dp else 70.dp).clip(RoundedCornerShape(8.dp)).background(Raised),
            contentAlignment = Alignment.Center
        ) {
            if (e.image.isNotBlank()) {
                AsyncImage(
                    model = e.image,
                    contentDescription = null,
                    contentScale = if (live) ContentScale.Fit else ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                e.title,
                color = Color.White,
                fontSize = 20.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(textDirection = TextDirection.Content)
            )
            Text(
                when (e.kind) {
                    "live" -> "Live channel"
                    "episode" -> "Episode"
                    else -> "Movie"
                },
                color = Muted,
                fontSize = 15.sp
            )
        }
        Text(time, color = if (focused) Color.White else Muted, fontSize = 17.sp)
    }
}

@Composable
fun MultiView(
    login: Login,
    slots: List<Chan?>,
    chans: List<Chan>,
    favs: Set<String>,
    onSet: (Int, Chan?) -> Unit,
    onFull: (Chan) -> Unit
) {
    val view = LocalView.current
    var active by remember { mutableStateOf(0) }
    var picking by remember { mutableStateOf<Int?>(null) }
    val frs = remember { List(4) { FocusRequester() } }
    val backTo = remember { intArrayOf(1) }
    BackHandler(enabled = picking != null) { picking = null }
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    LaunchedEffect(picking) {
        if (picking == null) {
            delay(80)
            try {
                frs[backTo[0]].requestFocus()
            } catch (e: Exception) {
            }
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (r in 0 until 2) {
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (k in 0 until 2) {
                        val i = r * 2 + k
                        MultiCell(
                            login = login,
                            chan = slots.getOrNull(i),
                            active = active == i,
                            fr = frs[i],
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            onFocus = { active = i },
                            onLong = {
                                backTo[0] = i
                                picking = i
                            }
                        ) {
                            val c = slots.getOrNull(i)
                            backTo[0] = i
                            if (c == null) picking = i else onFull(c)
                        }
                    }
                }
            }
        }
        val pk = picking
        if (pk != null) {
            ChannelPicker(
                chans = chans,
                favs = favs,
                canRemove = slots.getOrNull(pk) != null,
                modifier = Modifier.align(Alignment.CenterEnd)
            ) { c ->
                onSet(pk, c)
                picking = null
            }
        } else {
            Text(
                "OK on an empty box to add a channel · OK on a channel for full screen · Hold OK to change it · Sound comes from the selected box",
                color = Color.White,
                fontSize = 14.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 18.dp)
                    .background(Color(0xB3000000), RoundedCornerShape(10.dp))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
fun MultiCell(
    login: Login,
    chan: Chan?,
    active: Boolean,
    fr: FocusRequester,
    modifier: Modifier,
    onFocus: () -> Unit,
    onLong: () -> Unit,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .border(if (focused) 4.dp else 1.dp, if (focused) Blue else Raised, RoundedCornerShape(14.dp))
            .background(Ink)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocus()
            }
            .focusRequester(fr)
            .okClick(if (chan != null) onLong else null, onClick),
        contentAlignment = Alignment.Center
    ) {
        if (chan == null) {
            Text("＋  Add channel", color = if (focused) Blue else Muted, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        } else {
            CellPlayer(login, chan, active)
            Text(
                (if (chan.num > 0) "${chan.num}  " else "") + chan.name,
                color = Color.White,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(textDirection = TextDirection.Content),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .background(Color(0xB3000000), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
            if (active) {
                Text(
                    "🔊",
                    fontSize = 16.sp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .background(Color(0xB3000000), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
fun CellPlayer(login: Login, chan: Chan, active: Boolean) {
    val ctx = LocalContext.current
    var failed by remember(chan.id) { mutableStateOf(false) }
    val exo = remember(chan.id) {
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0")
            .setAllowCrossProtocolRedirects(true)
        ExoPlayer.Builder(ctx).setMediaSourceFactory(DefaultMediaSourceFactory(http)).build()
    }
    DisposableEffect(chan.id) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                failed = true
            }
        }
        exo.addListener(listener)
        exo.setMediaItem(MediaItem.fromUri(Xtream.liveUrl(login, chan.id, "ts")))
        exo.prepare()
        exo.playWhenReady = true
        onDispose {
            exo.removeListener(listener)
            exo.release()
        }
    }
    LaunchedEffect(active, chan.id) {
        exo.volume = if (active) 1f else 0f
    }
    key(chan.id) {
        AndroidView(
            factory = { c ->
                PlayerView(c).apply {
                    useController = false
                    player = exo
                    setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
                    isFocusable = false
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
    if (failed) {
        Text("Not working right now", color = Color(0xFFFF8A80), fontSize = 16.sp)
    }
}

@Composable
fun ChannelPicker(chans: List<Chan>, favs: Set<String>, canRemove: Boolean, modifier: Modifier, onPick: (Chan?) -> Unit) {
    val fr = remember { FocusRequester() }
    val list = remember(chans, favs) {
        val f = chans.filter { favs.contains(it.id) }
        f + chans.filter { !favs.contains(it.id) }
    }
    LaunchedEffect(Unit) {
        delay(80)
        try {
            fr.requestFocus()
        } catch (e: Exception) {
        }
    }
    Column(
        modifier
            .fillMaxHeight()
            .width(460.dp)
            .background(Color(0xF20D0F14))
            .padding(20.dp)
    ) {
        Text("Pick a channel", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("Favorites are at the top · Back to cancel", color = Muted, fontSize = 14.sp)
        Spacer(Modifier.height(10.dp))
        LazyColumn(Modifier.fillMaxSize()) {
            if (canRemove) {
                item {
                    PickRow("✕  Empty this box", false, Modifier.focusRequester(fr)) { onPick(null) }
                }
            }
            itemsIndexed(list, key = { _, c -> c.id }) { i, c ->
                PickRow(
                    (if (c.num > 0) "${c.num}  " else "") + c.name,
                    favs.contains(c.id),
                    if (!canRemove && i == 0) Modifier.focusRequester(fr) else Modifier
                ) { onPick(c) }
            }
        }
    }
}

@Composable
fun PickRow(label: String, fav: Boolean, modifier: Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(10.dp))
            .onFocusChanged { focused = it.isFocused }
            .background(if (focused) Blue else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            color = if (focused) Ink else Color.White,
            fontSize = 18.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(textDirection = TextDirection.Content),
            modifier = Modifier.weight(1f)
        )
        if (fav) Text("★", color = if (focused) Ink else Blue, fontSize = 18.sp)
    }
}
