package app.iptv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import kotlinx.coroutines.delay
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val Ink = Color(0xFF08090C)
val Blue = Color(0xFF3D8BFF)
val Muted = Color(0xFFA9B0BF)
val Panel = Color(0xFF12151C)
val Raised = Color(0xFF1C202A)
val Palette = listOf(Blue, Color(0xFF8CB8FF), Color(0xFF2A6FE0), Color(0xFFC5CCDC), Color(0xFF9AA3B8))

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
    var profiles by remember { mutableStateOf(ProfileStore.load(ctx)) }
    var profile by remember { mutableStateOf<Profile?>(null) }
    var mode by remember { mutableStateOf("pick") }
    var editTarget by remember { mutableStateOf<Profile?>(null) }
    var playing by remember { mutableStateOf<Chan?>(null) }
    var cats by remember { mutableStateOf<List<Cat>>(emptyList()) }
    var chans by remember { mutableStateOf<List<Chan>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var err by remember { mutableStateOf<String?>(null) }
    var updated by remember { mutableStateOf("") }
    var reload by remember { mutableStateOf(0) }
    var tab by remember { mutableStateOf("Home") }
    var liveSel by remember { mutableStateOf<String?>(null) }
    var playList by remember { mutableStateOf<List<Chan>>(emptyList()) }
    var restoreId by remember { mutableStateOf<String?>(null) }
    val chanState = rememberLazyListState()
    val catState = rememberLazyListState()
    var vodCats by remember { mutableStateOf<List<Cat>>(emptyList()) }
    var vods by remember { mutableStateOf<List<Vod>>(emptyList()) }
    var serCats by remember { mutableStateOf<List<Cat>>(emptyList()) }
    var seriesList by remember { mutableStateOf<List<Series>>(emptyList()) }
    var mediaLoading by remember { mutableStateOf(true) }
    var mediaErr by remember { mutableStateOf<String?>(null) }
    var movieOpen by remember { mutableStateOf<Vod?>(null) }
    var showOpen by remember { mutableStateOf<Series?>(null) }
    var showSeason by remember { mutableStateOf<Int?>(null) }
    var epRestore by remember { mutableStateOf<String?>(null) }
    var posterRestore by remember { mutableStateOf<String?>(null) }
    var vodPlaying by remember { mutableStateOf<PlayItem?>(null) }
    var vodList by remember { mutableStateOf<List<PlayItem>>(emptyList()) }
    var vodStart by remember { mutableStateOf(0L) }
    var progVer by remember { mutableStateOf(0) }
    val homeState = rememberLazyListState()
    val moviesState = rememberLazyListState()
    val showsState = rememberLazyListState()
    val l = login

    LaunchedEffect(l, reload) {
        if (l != null) {
            loading = true
            err = null
            try {
                val r = withContext(Dispatchers.IO) { Pair(Xtream.liveCats(l), Xtream.liveStreams(l)) }
                cats = r.first
                chans = r.second
                updated = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            } catch (e: Exception) {
                err = e.message ?: "Could not load channels"
            }
            loading = false
            mediaLoading = true
            mediaErr = null
            try {
                val vc = withContext(Dispatchers.IO) { Xtream.vodCats(l) }
                val vs = withContext(Dispatchers.IO) { Xtream.vods(l) }
                val sc = withContext(Dispatchers.IO) { Xtream.seriesCats(l) }
                val ss = withContext(Dispatchers.IO) { Xtream.series(l) }
                vodCats = vc
                vods = vs
                serCats = sc
                seriesList = ss
            } catch (e: Exception) {
                mediaErr = e.message ?: "Could not load movies and shows"
            }
            mediaLoading = false
        }
    }

    val p = profile
    val pid = p?.id ?: "none"
    val cont = remember(pid, progVer) { if (p == null) emptyList() else contList(ProgressStore.all(ctx, pid)) }

    BackHandler(enabled = vodPlaying != null) {
        val v = vodPlaying
        if (v != null && v.kind == "episode") {
            epRestore = v.id
            showSeason = v.season
        }
        vodPlaying = null
        progVer++
    }
    BackHandler(enabled = vodPlaying == null && playing != null) {
        restoreId = playing?.id
        playing = null
    }
    BackHandler(enabled = vodPlaying == null && playing == null && (movieOpen != null || showOpen != null)) {
        posterRestore = movieOpen?.id ?: showOpen?.id
        movieOpen = null
        showOpen = null
        showSeason = null
        progVer++
    }
    BackHandler(enabled = vodPlaying == null && playing == null && movieOpen == null && showOpen == null && profile != null) {
        profile = null
    }
    BackHandler(enabled = playing == null && profile == null && mode != "pick") {
        mode = if (mode == "edit") "manage" else "pick"
    }

    val pl = playing
    val vp = vodPlaying
    val mo = movieOpen
    val so = showOpen
    Box(Modifier.fillMaxSize().background(Ink)) {
        if (l != null && vp != null) {
            VodPlayer(l, pid, vp, vodStart, { d ->
                val i = vodList.indexOfFirst { it.id == vp.id }
                val j = i + d
                if (i >= 0 && j >= 0 && j < vodList.size) {
                    val next = vodList[j]
                    vodStart = ProgressStore.get(ctx, pid, next.kind, next.id)?.pos ?: 0L
                    vodPlaying = next
                }
            }) {
                val i = vodList.indexOfFirst { it.id == vp.id }
                if (vp.kind == "episode" && i >= 0 && i + 1 < vodList.size) {
                    vodStart = 0L
                    vodPlaying = vodList[i + 1]
                } else {
                    vodPlaying = null
                    progVer++
                }
            }
        } else if (l != null && pl != null) {
            PlayerScreen(l, pl) { d ->
                val i = playList.indexOfFirst { it.id == pl.id }
                val j = i + d
                if (i >= 0 && j >= 0 && j < playList.size) playing = playList[j]
            }
        } else {
            Box(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 27.dp)) {
                when {
                    l == null -> LoginScreen { login = it }
                    p != null && mo != null -> {
                        val pr = remember(mo.id, progVer) { ProgressStore.get(ctx, pid, "movie", mo.id) }
                        MovieDetails(mo, pr) { start ->
                            vodList = listOf(PlayItem("movie", mo.id, mo.name, mo.icon, mo.ext))
                            vodStart = start
                            vodPlaying = vodList[0]
                        }
                    }
                    l != null && p != null && so != null -> ShowDetails(l, so, pid, showSeason, epRestore, progVer, { epRestore = null }) { ep, all, start ->
                        vodList = all.map { e ->
                            PlayItem("episode", e.id, so.name + " · S" + e.season + " E" + e.num, so.cover, e.ext, so.id, e.season)
                        }
                        vodStart = start
                        vodPlaying = vodList.firstOrNull { it.id == ep.id }
                    }
                    p != null -> Home(
                        profile = p,
                        cats = cats,
                        chans = chans,
                        loading = loading,
                        err = err,
                        updated = updated,
                        tab = tab,
                        onTab = { tab = it },
                        sel = liveSel,
                        onSel = { liveSel = it },
                        chanState = chanState,
                        catState = catState,
                        restoreId = restoreId,
                        onRestored = { restoreId = null },
                        onRefresh = { reload++ },
                        onPlay = { c, list ->
                            playList = list
                            playing = c
                        },
                        media = MediaState(vodCats, vods, serCats, seriesList, mediaLoading, mediaErr, cont),
                        homeState = homeState,
                        moviesState = moviesState,
                        showsState = showsState,
                        posterRestore = posterRestore,
                        onPosterRestored = { posterRestore = null },
                        onOpenMovie = { movieOpen = it },
                        onOpenShow = {
                            showSeason = null
                            epRestore = null
                            showOpen = it
                        },
                        onCont = { pr ->
                            if (pr.item.kind == "movie") {
                                movieOpen = vods.find { it.id == pr.item.id } ?: Vod(pr.item.id, pr.item.title, pr.item.image, "", pr.item.ext, 0L)
                            } else {
                                showSeason = pr.item.season
                                epRestore = pr.item.id
                                showOpen = seriesList.find { it.id == pr.item.seriesId } ?: Series(pr.item.seriesId, pr.item.title, pr.item.image, "", "", 0L)
                            }
                        },
                        onSignOut = {
                            Store.clear(ctx)
                            login = null
                            profile = null
                            cats = emptyList()
                            chans = emptyList()
                            vods = emptyList()
                            seriesList = emptyList()
                        }
                    )
                    mode == "edit" -> ProfileEditor(
                        target = editTarget,
                        canDelete = editTarget != null && profiles.size > 1,
                        onSave = { name, color ->
                            val t = editTarget
                            profiles = if (t == null) {
                                profiles + Profile(System.currentTimeMillis().toString(), name, color)
                            } else {
                                profiles.map { if (it.id == t.id) Profile(t.id, name, color) else it }
                            }
                            ProfileStore.save(ctx, profiles)
                            mode = "manage"
                        },
                        onDelete = {
                            val t = editTarget
                            if (t != null) {
                                profiles = profiles.filter { it.id != t.id }
                                ProfileStore.save(ctx, profiles)
                            }
                            mode = "manage"
                        },
                        onCancel = { mode = "manage" }
                    )
                    else -> Profiles(
                        profiles = profiles,
                        managing = mode == "manage",
                        onPick = {
                            if (mode == "manage") {
                                editTarget = it
                                mode = "edit"
                            } else {
                                profile = it
                            }
                        },
                        onAdd = {
                            editTarget = null
                            mode = "edit"
                        },
                        onManage = { mode = if (mode == "manage") "pick" else "manage" }
                    )
                }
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
fun PrimaryButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(50))
            .background(if (focused) Blue else Raised)
            .clickable(onClick = onClick)
            .padding(horizontal = 36.dp, vertical = 14.dp)
    ) {
        Text(label, color = if (focused) Ink else Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun Profiles(
    profiles: List<Profile>,
    managing: Boolean,
    onPick: (Profile) -> Unit,
    onAdd: () -> Unit,
    onManage: () -> Unit
) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(if (managing) "Manage profiles" else "Who’s watching?", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(40.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            profiles.forEach { p -> Tile(p.name, Palette[p.color % Palette.size], managing) { onPick(p) } }
            if (profiles.size < 5) Tile("Add profile", null, false) { onAdd() }
        }
        Spacer(Modifier.height(36.dp))
        PrimaryButton(if (managing) "Done" else "Manage profiles") { onManage() }
    }
}

@Composable
fun Tile(name: String, color: Color?, edit: Boolean, onClick: () -> Unit) {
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
                .size(112.dp)
                .clip(CircleShape)
                .background(color ?: Color.Transparent)
                .border(if (focused) 5.dp else if (color == null) 2.dp else 0.dp, if (focused) Color.White else Muted, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(if (color == null) "+" else name.first().uppercase(), color = if (color == null) Muted else Ink, fontSize = 46.sp, fontWeight = FontWeight.ExtraBold)
        }
        Spacer(Modifier.height(12.dp))
        Text(name, color = if (focused) Color.White else Muted, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        if (edit) Text("Edit", color = Blue, fontSize = 16.sp)
    }
}

@Composable
fun ProfileEditor(
    target: Profile?,
    canDelete: Boolean,
    onSave: (String, Int) -> Unit,
    onDelete: () -> Unit,
    onCancel: () -> Unit
) {
    var name by remember { mutableStateOf(target?.name ?: "") }
    var color by remember { mutableStateOf(target?.color ?: 0) }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(if (target == null) "New profile" else "Edit profile", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(28.dp))
        Field("Name", name, { if (it.length <= 14) name = it })
        Text("Color", color = Muted, fontSize = 16.sp)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Palette.forEachIndexed { i, c -> Swatch(c, i == color) { color = i } }
        }
        Spacer(Modifier.height(28.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            PrimaryButton("Save") { if (name.isNotBlank()) onSave(name.trim(), color) }
            PrimaryButton("Cancel") { onCancel() }
            if (canDelete) PrimaryButton("Delete") { onDelete() }
        }
    }
}

@Composable
fun Swatch(c: Color, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        Modifier
            .onFocusChanged { focused = it.isFocused }
            .size(44.dp)
            .clip(CircleShape)
            .background(c)
            .border(if (focused || selected) 4.dp else 0.dp, Color.White, CircleShape)
            .clickable(onClick = onClick)
    )
}

@Composable
fun Home(
    profile: Profile,
    cats: List<Cat>,
    chans: List<Chan>,
    loading: Boolean,
    err: String?,
    updated: String,
    tab: String,
    onTab: (String) -> Unit,
    sel: String?,
    onSel: (String?) -> Unit,
    chanState: LazyListState,
    catState: LazyListState,
    restoreId: String?,
    onRestored: () -> Unit,
    onRefresh: () -> Unit,
    onPlay: (Chan, List<Chan>) -> Unit,
    media: MediaState,
    homeState: LazyListState,
    moviesState: LazyListState,
    showsState: LazyListState,
    posterRestore: String?,
    onPosterRestored: () -> Unit,
    onOpenMovie: (Vod) -> Unit,
    onOpenShow: (Series) -> Unit,
    onCont: (Progress) -> Unit,
    onSignOut: () -> Unit
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf("Home", "Live TV", "Shows", "Movies").forEach { t -> TabPill(t, t == tab) { onTab(t) } }
            Spacer(Modifier.weight(1f))
            Text(if (loading || media.loading) "Updating…" else if (updated.isNotEmpty()) "Updated $updated" else "", color = Muted, fontSize = 16.sp)
            TabPill("Refresh", false) { onRefresh() }
            TabPill("Sign out", false) { onSignOut() }
        }
        Spacer(Modifier.height(20.dp))
        when (tab) {
            "Live TV" -> LiveScreen(cats, chans, loading, err, sel, onSel, chanState, catState, restoreId, onRestored, onPlay)
            "Movies" -> MoviesScreen(media, moviesState, posterRestore, onPosterRestored, onOpenMovie, onCont)
            "Shows" -> ShowsScreen(media, showsState, posterRestore, onPosterRestored, onOpenShow, onCont)
            else -> HomeFeed(profile.name, media, homeState, posterRestore, onPosterRestored, onOpenMovie, onOpenShow, onCont)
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
            .padding(horizontal = 18.dp, vertical = 8.dp)
    ) {
        Text(label, color = fg, fontSize = 18.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable
fun LiveScreen(
    cats: List<Cat>,
    chans: List<Chan>,
    loading: Boolean,
    err: String?,
    sel: String?,
    onSel: (String?) -> Unit,
    chanState: LazyListState,
    catState: LazyListState,
    restoreId: String?,
    onRestored: () -> Unit,
    onPlay: (Chan, List<Chan>) -> Unit
) {
    if (loading && chans.isEmpty()) {
        Text("Loading channels…", color = Muted, fontSize = 24.sp)
    } else if (err != null && chans.isEmpty()) {
        Text("Could not load channels: $err", color = Color(0xFFFF8A80), fontSize = 20.sp)
    } else {
        val list = remember(sel, chans) { if (sel == null) chans else chans.filter { it.cat == sel } }
        LaunchedEffect(restoreId) {
            if (restoreId != null) {
                val i = list.indexOfFirst { it.id == restoreId }
                if (i >= 0) chanState.scrollToItem(i)
            }
        }
        Row(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.width(300.dp).fillMaxHeight(), state = catState) {
                item { CatRow("All channels", sel == null) { onSel(null) } }
                items(cats) { c -> CatRow(c.name, sel == c.id) { onSel(c.id) } }
            }
            Spacer(Modifier.width(28.dp))
            LazyColumn(Modifier.weight(1f).fillMaxHeight(), state = chanState) {
                items(list) { c -> ChanRow(c, c.id == restoreId, onRestored) { onPlay(c, list) } }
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
fun ChanRow(c: Chan, restore: Boolean, onRestored: () -> Unit, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val fr = remember { FocusRequester() }
    LaunchedEffect(restore) {
        if (restore) {
            try {
                fr.requestFocus()
            } catch (e: Exception) {
            }
            onRestored()
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(12.dp))
            .onFocusChanged { focused = it.isFocused }
            .border(if (focused) 3.dp else 0.dp, Blue, RoundedCornerShape(12.dp))
            .background(Panel)
            .focusRequester(fr)
            .clickable(onClick = onClick)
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

@Composable
fun PlayerScreen(login: Login, chan: Chan, onStep: (Int) -> Unit) {
    val ctx = LocalContext.current
    val view = LocalView.current
    var attempt by remember(chan.id) { mutableStateOf(0) }
    var failed by remember(chan.id) { mutableStateOf(false) }
    var showTitle by remember(chan.id) { mutableStateOf(true) }
    val fr = remember { FocusRequester() }
    val exo = remember {
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0")
            .setAllowCrossProtocolRedirects(true)
        ExoPlayer.Builder(ctx).setMediaSourceFactory(DefaultMediaSourceFactory(http)).build()
    }
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = false
            exo.release()
        }
    }
    DisposableEffect(chan.id) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                if (attempt == 0) attempt = 1 else failed = true
            }
        }
        exo.addListener(listener)
        onDispose { exo.removeListener(listener) }
    }
    LaunchedEffect(chan.id, attempt) {
        failed = false
        exo.setMediaItem(MediaItem.fromUri(Xtream.liveUrl(login, chan.id, if (attempt == 0) "ts" else "m3u8")))
        exo.prepare()
        exo.playWhenReady = true
    }
    LaunchedEffect(chan.id) {
        showTitle = true
        delay(2000)
        showTitle = false
    }
    LaunchedEffect(Unit) {
        try {
            fr.requestFocus()
        } catch (e: Exception) {
        }
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(fr)
            .focusable()
            .onKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown) {
                    when (e.key) {
                        Key.DirectionUp -> {
                            onStep(1)
                            true
                        }
                        Key.DirectionDown -> {
                            onStep(-1)
                            true
                        }
                        else -> false
                    }
                } else {
                    false
                }
            }
    ) {
        AndroidView(
            factory = { c ->
                PlayerView(c).apply {
                    useController = false
                    player = exo
                    setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
                }
            },
            modifier = Modifier.fillMaxSize()
        )
        AnimatedVisibility(
            visible = showTitle,
            modifier = Modifier.align(Alignment.TopStart),
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Text(
                chan.name,
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(textDirection = TextDirection.Content),
                modifier = Modifier
                    .padding(32.dp)
                    .background(Color(0x99000000), RoundedCornerShape(10.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
        if (failed) {
            Text(
                "This channel could not be played. Press Up or Down for another, or Back.",
                color = Color(0xFFFF8A80),
                fontSize = 24.sp,
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}
