package app.iptv

import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

// One codebase, one APK. A TV install (leanback feature or television UI mode) keeps the
// original layout in MainActivity/Media; everything else gets the touch layout below.
fun isTvInstall(ctx: android.content.Context): Boolean {
    val pm = ctx.packageManager
    if (pm.hasSystemFeature(PackageManager.FEATURE_TELEVISION) ||
        pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    ) return true
    val ui = ctx.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK
    return ui == Configuration.UI_MODE_TYPE_TELEVISION
}

data class PhonePlay(
    val kind: String,
    val item: PlayItem,
    val urls: List<String>,
    val title: String,
    val start: Long,
    val live: Chan? = null
)

class PhoneNav(
    val go: (String) -> Unit,
    val openMovie: (Vod) -> Unit,
    val openShow: (Series) -> Unit,
    val openChannel: (Chan) -> Unit,
    val playChan: (Chan) -> Unit,
    val play: (PhonePlay) -> Unit,
    val openHistory: (HistEntry) -> Unit,
    val ambient: (String) -> Unit,
    val favs: Favs,
    val toggleFav: (String, String) -> Unit
)

class PhoneData(
    val login: Login,
    val profile: Profile,
    val settings: AppSettings,
    val liveCats: List<Cat>,
    val chans: List<Chan>,
    val vodCats: List<Cat>,
    val vods: List<Vod>,
    val serCats: List<Cat>,
    val series: List<Series>,
    val loading: Boolean,
    val err: String?
)

@Composable
fun PhoneApp() {
    val ctx = LocalContext.current
    var login by remember { mutableStateOf(Store.load(ctx)) }
    var profiles by remember { mutableStateOf(ProfileStore.load(ctx)) }
    var profile by remember { mutableStateOf<Profile?>(null) }
    var settings by remember { mutableStateOf(SettingsStore.load(ctx)) }
    var screen by remember { mutableStateOf("home") }
    var ambient by remember { mutableStateOf(Blue) }
    var ambientUrl by remember { mutableStateOf("") }
    var movie by remember { mutableStateOf<Vod?>(null) }
    var show by remember { mutableStateOf<Series?>(null) }
    var chan by remember { mutableStateOf<Chan?>(null) }
    var playing by remember { mutableStateOf<PhonePlay?>(null) }
    var progVersion by remember { mutableStateOf(0) }
    var hist by remember { mutableStateOf<HistEntry?>(null) }

    var liveCats by remember { mutableStateOf<List<Cat>>(emptyList()) }
    var chans by remember { mutableStateOf<List<Chan>>(emptyList()) }
    var vodCats by remember { mutableStateOf<List<Cat>>(emptyList()) }
    var vods by remember { mutableStateOf<List<Vod>>(emptyList()) }
    var serCats by remember { mutableStateOf<List<Cat>>(emptyList()) }
    var series by remember { mutableStateOf<List<Series>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var err by remember { mutableStateOf<String?>(null) }
    var updated by remember { mutableStateOf("") }
    var reload by remember { mutableStateOf(0) }

    LaunchedEffect(ambientUrl) {
        if (ambientUrl.isBlank()) return@LaunchedEffect
        delay(180)
        val c = ambientOf(ambientUrl)
        if (c != null) ambient = c
    }

    LaunchedEffect(login, reload) {
        val l = login ?: return@LaunchedEffect
        loading = true
        err = null
        val r = withContext(Dispatchers.IO) {
            try {
                coroutineScope {
                    val a = async { Xtream.liveCats(l) }
                    val b = async { Xtream.liveStreams(l) }
                    val c = async { Xtream.vodCats(l) }
                    val d = async { Xtream.vods(l) }
                    val e = async { Xtream.seriesCats(l) }
                    val f = async { Xtream.series(l) }
                    listOf(a.await(), b.await(), c.await(), d.await(), e.await(), f.await())
                }
            } catch (t: Throwable) {
                null
            }
        }
        if (r == null) {
            err = "Could not reach the server. Check the connection and pull to refresh."
        } else {
            liveCats = r[0] as List<Cat>
            chans = r[1] as List<Chan>
            vodCats = r[2] as List<Cat>
            vods = r[3] as List<Vod>
            serCats = r[4] as List<Cat>
            series = r[5] as List<Series>
            updated = java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale.getDefault())
                .format(java.util.Date())
        }
        loading = false
    }

    val pid = profile?.id ?: ""
    var favLive by remember(pid) { mutableStateOf(FavStore.get(ctx, pid, "live")) }
    var favMovie by remember(pid) { mutableStateOf(FavStore.get(ctx, pid, "movie")) }
    var favShow by remember(pid) { mutableStateOf(FavStore.get(ctx, pid, "show")) }
    fun toggle(kind: String, id: String) {
        FavStore.toggle(ctx, pid, kind, id)
        when (kind) {
            "live" -> favLive = FavStore.get(ctx, pid, "live")
            "movie" -> favMovie = FavStore.get(ctx, pid, "movie")
            else -> favShow = FavStore.get(ctx, pid, "show")
        }
    }

    val data = login?.let { l ->
        profile?.let { p ->
            PhoneData(l, p, settings, liveCats, chans, vodCats, vods, serCats, series, loading, err)
        }
    }
    val favs = Favs(favLive, favMovie, favShow)
    val nav = PhoneNav(
        go = { screen = it; movie = null; show = null; chan = null; hist = null },
        openMovie = { movie = it },
        openShow = { show = it },
        openChannel = { chan = it },
        playChan = { c ->
            val l = login
            if (l != null) {
                playing = PhonePlay(
                    "live", PlayItem("live", c.id, c.name, c.icon, "ts"),
                    listOf(Xtream.liveUrl(l, c.id, "m3u8"), Xtream.liveUrl(l, c.id, "ts")),
                    c.name, 0L, c
                )
            }
        },
        play = { playing = it },
        openHistory = { h ->
            hist = h
            when (h.kind) {
                "live" -> {
                    val c = chans.firstOrNull { it.id == h.id }
                    if (c != null) chan = c
                }
                "movie" -> vods.firstOrNull { it.id == h.id }?.let { movie = it }
                "episode" -> series.firstOrNull { it.id == h.seriesId }?.let { show = it }
            }
        },
        ambient = { ambientUrl = it },
        favs = favs,
        toggleFav = { k, id -> toggle(k, id) }
    )

    Box(Modifier.fillMaxSize().background(Ink)) {
        Backdrop(ambient)
        when {
            login == null -> PhoneLogin { l ->
                Store.save(ctx, l)
                login = l
                profiles = ProfileStore.load(ctx)
            }
            profile == null -> PhoneProfileGate(
                profiles = profiles,
                settings = settings,
                onPick = { p -> profile = p },
                onProfilesChanged = { list -> profiles = list; ProfileStore.save(ctx, list) }
            )
            data != null -> {
                val now = playing
                if (now != null) {
                    PhonePlayer(
                        play = now,
                        settings = settings,
                        onExit = { playing = null; progVersion += 1 },
                        onProgress = { item, pos, dur ->
                            if (dur > 0) {
                                ProgressStore.save(ctx, pid, Progress(item, pos, dur, System.currentTimeMillis()))
                            }
                        },
                        onHistory = { item ->
                            HistoryStore.add(ctx, pid, HistEntry(item.kind, item.id, item.title, item.image, item.ext, item.seriesId, item.season, System.currentTimeMillis()))
                        }
                    )
                } else {
                    PhoneShell(
                        data = data,
                        nav = nav,
                        screen = screen,
                        onScreen = { screen = it },
                        movie = movie,
                        show = show,
                        chan = chan,
                        hist = hist,
                        onBack = {
                            when {
                                hist != null -> hist = null
                                chan != null -> chan = null
                                movie != null -> movie = null
                                show != null -> show = null
                                screen != "home" -> screen = "home"
                            }
                        },
                        onCloseDetail = { movie = null; show = null; chan = null; hist = null },
                        onRefresh = { reload++ },
                        updated = updated,
                        onSettings = { s -> settings = s; SettingsStore.save(ctx, s) },
                        onSignOut = {
                            Store.clear(ctx)
                            login = null
                            profile = null
                        },
                        onSwitchProfile = { profile = null },
                        progVersion = progVersion
                    )
                }
            }
        }
    }
}

@Composable
fun PhoneLogin(onDone: (Login) -> Unit) {
    LoginScreen(onDone)
}

@Composable
fun PhoneProfileGate(
    profiles: List<Profile>,
    settings: AppSettings,
    onPick: (Profile) -> Unit,
    onProfilesChanged: (List<Profile>) -> Unit
) {
    var askPin by remember { mutableStateOf<Profile?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf<Profile?>(null) }
    var adding by remember { mutableStateOf(false) }

    if (adding || target != null) {
        ProfileEditor(
            target = target,
            canDelete = profiles.size > 1 && target != null,
            pinSet = settings.pin.isNotBlank(),
            onSave = { name, color, kids, locked ->
                val cur = profiles.toMutableList()
                val t = target
                if (t == null) {
                    cur.add(Profile("p" + (System.currentTimeMillis() % 100000), name.ifBlank { "Profile" }, color, kids, locked))
                } else {
                    val i = cur.indexOfFirst { it.id == t.id }
                    if (i >= 0) cur[i] = t.copy(name = name.ifBlank { "Profile" }, color = color, kids = kids, locked = locked)
                }
                onProfilesChanged(cur)
                adding = false
                target = null
            },
            onDelete = {
                val t = target
                if (t != null) onProfilesChanged(profiles.filter { it.id != t.id })
                adding = false
                target = null
            },
            onCancel = { adding = false; target = null }
        )
        return
    }

    val pin = askPin
    if (pin != null) {
        PhonePin(
            title = "Enter PIN for " + pin.name,
            error = err,
            onCancel = { askPin = null; err = null },
            onDone = { entered ->
                if (entered == settings.pin) {
                    askPin = null
                    err = null
                    onPick(pin)
                } else {
                    err = "Wrong PIN"
                }
            }
        )
        return
    }

    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 22.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("Who's watching?", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(18.dp))
        var i = 0
        while (i < profiles.size) {
            val a = profiles[i]
            val b = profiles.getOrNull(i + 1)
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PhoneProfileTile(a, Modifier.weight(1f)) {
                    if (a.locked && settings.pin.isNotBlank()) askPin = a else onPick(a)
                }
                if (b != null) {
                    PhoneProfileTile(b, Modifier.weight(1f)) {
                        if (b.locked && settings.pin.isNotBlank()) askPin = b else onPick(b)
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }
            }
            i += 2
        }
        if (profiles.size < 6) {
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PhoneProfileTile(Profile("add", "Add profile", 0), Modifier.weight(1f)) { adding = true }
                Spacer(Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            if (editing) "Tap a profile to edit it" else "Tap Manage to rename, delete or lock profiles",
            color = Muted, fontSize = 13.sp
        )
        Spacer(Modifier.height(14.dp))
        PhoneButton(if (editing) "Done" else "Manage", Modifier.fillMaxWidth()) {
            editing = !editing
        }
        if (editing) {
            Spacer(Modifier.height(10.dp))
            profiles.forEach { p ->
                Text(
                    p.name + (if (p.kids) " · Kids" else "") + (if (p.locked) " · Locked" else ""),
                    color = OnGlass, fontSize = 14.sp,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .clickable { target = p }.padding(vertical = 10.dp, horizontal = 12.dp)
                )
            }
        }
    }
}

@Composable
fun PhoneProfileTile(p: Profile, modifier: Modifier, onClick: () -> Unit) {
    val tint = if (p.id == "add") Raised else Palette[p.color % Palette.size]
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel)
            .border(1.dp, GlassLine, RoundedCornerShape(16.dp)).clickable(onClick = onClick)
            .padding(vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(46.dp).clip(CircleShape).background(if (p.id == "add") Raised else tint.copy(alpha = 0.28f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                if (p.id == "add") "+" else p.name.take(1).uppercase(),
                color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(p.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (p.kids || p.locked) {
            Text(if (p.kids) "Kids" else "Locked", color = Muted, fontSize = 11.sp)
        }
    }
}

@Composable
fun PhonePin(title: String, error: String?, onCancel: () -> Unit, onDone: (String) -> Unit) {
    var v by remember { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(4) { i ->
                Box(
                    Modifier.size(16.dp).clip(CircleShape)
                        .background(if (i < v.length) Blue else Raised)
                )
            }
        }
        if (error != null) {
            Spacer(Modifier.height(12.dp))
            Text(error, color = Color(0xFFFF7A7A), fontSize = 13.sp)
        }
        Spacer(Modifier.height(26.dp))
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0", "del")
        var r = 0
        while (r < 4) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(bottom = 14.dp)) {
                keys.subList(r * 3, r * 3 + 3).forEach { k ->
                    if (k.isEmpty()) {
                        Spacer(Modifier.size(74.dp))
                    } else {
                        Box(
                            Modifier.size(74.dp).clip(CircleShape).background(Raised)
                                .clickable {
                                    if (k == "del") {
                                        if (v.isNotEmpty()) v = v.dropLast(1)
                                    } else if (v.length < 4) {
                                        v += k
                                        if (v.length == 4) onDone(v)
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(if (k == "del") "⌫" else k, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            r++
        }
        Spacer(Modifier.height(8.dp))
        Text("Cancel", color = Muted, fontSize = 15.sp, modifier = Modifier.clickable(onClick = onCancel).padding(12.dp))
    }
}

@Composable
fun PhoneButton(label: String, modifier: Modifier = Modifier, filled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.height(50.dp).clip(RoundedCornerShape(14.dp))
            .background(if (filled) Blue else Raised)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label, color = if (filled) Color.White else OnGlass, fontSize = 15.sp,
            fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 18.dp)
        )
    }
}

@Composable
fun PhoneBottomBar(current: String, onPick: (String) -> Unit) {
    val items = listOf("home" to "Home", "live" to "Live", "movies" to "Movies", "shows" to "Shows", "more" to "More")
    Row(
        Modifier.fillMaxWidth().background(Color(0xF0101218)).padding(top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { (key, label) ->
            val on = key == current
            Column(
                Modifier.clip(RoundedCornerShape(12.dp)).clickable { onPick(key) }.padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(label, color = if (on) Color.White else Muted, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
                Spacer(Modifier.height(5.dp))
                Box(Modifier.size(width = 18.dp, height = 3.dp).clip(CircleShape).background(if (on) Blue else Color.Transparent))
            }
        }
    }
}

fun allowedCats(cats: List<Cat>, s: AppSettings, kids: Boolean, kind: String): List<Cat> =
    cats.filter { !s.hides(kind, it.id, kids) }

@Composable
fun PhoneShell(
    data: PhoneData,
    nav: PhoneNav,
    screen: String,
    onScreen: (String) -> Unit,
    movie: Vod?,
    show: Series?,
    chan: Chan?,
    hist: HistEntry?,
    onBack: () -> Unit,
    onCloseDetail: () -> Unit,
    onRefresh: () -> Unit,
    updated: String,
    onSettings: (AppSettings) -> Unit,
    onSignOut: () -> Unit,
    onSwitchProfile: () -> Unit,
    progVersion: Int
) {
    val ctx = LocalContext.current
    val pid = data.profile.id
    var settingsOpen by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(ProgressStore.all(ctx, pid)) }
    LaunchedEffect(pid, movie, show, screen, progVersion) { progress = ProgressStore.all(ctx, pid) }
    val detailOpen = movie != null || show != null || chan != null
    BackHandler(enabled = true) {
        when {
            settingsOpen -> settingsOpen = false
            detailOpen -> onCloseDetail()
            else -> onBack()
        }
    }
    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        Box(Modifier.weight(1f)) {
            when {
                settingsOpen -> SettingsScreen(
                    data.settings, data.liveCats, data.vodCats, data.serCats,
                    data.login.server, updated, onSettings, onSignOut
                )
                movie != null -> PhoneMovieDetail(data, nav, movie, pid)
                show != null -> PhoneShowDetail(data, nav, show, pid)
                chan != null -> PhoneChannelDetail(data, nav, chan)
                screen == "live" -> PhoneLive(data, nav)
                screen == "movies" -> PhoneMovies(data, nav)
                screen == "shows" -> PhoneShows(data, nav)
                screen == "search" -> PhoneSearch(data, nav, onClose = { onScreen("home") })
                screen == "more" -> PhoneMore(data, nav, onRefresh, updated, onSettings = { settingsOpen = true }, onSwitchProfile = onSwitchProfile, onSignOut = onSignOut)
                else -> PhoneHome(data, nav, progress, onSearch = { onScreen("search") }, onRefresh = onRefresh)
            }
        }
        if (!settingsOpen && !detailOpen) PhoneBottomBar(screen, onScreen)
    }
}

@Composable
fun PhoneTopBar(title: String? = null, trailing: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Streamline", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
        if (title != null) {
            Spacer(Modifier.width(10.dp))
            Text(title, color = Muted, fontSize = 13.sp)
        }
        Spacer(Modifier.weight(1f))
        trailing()
    }
}

@Composable
fun PhoneSearchPill(hint: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(22.dp))
            .background(GlassFill).border(1.dp, GlassLine, RoundedCornerShape(22.dp))
            .clickable(onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(hint, color = Muted, fontSize = 14.sp)
    }
}

@Composable
fun PhoneHome(
    data: PhoneData,
    nav: PhoneNav,
    progress: List<Progress>,
    onSearch: () -> Unit,
    onRefresh: () -> Unit
) {
    val ctx = LocalContext.current
    val kids = data.profile.kids
    val movieCats = allowedCats(data.vodCats, data.settings, kids, "movie")
    val showCats = allowedCats(data.serCats, data.settings, kids, "show")
    val movies = data.vods.filter { movieCats.any { c -> c.id == it.cat } || movieCats.isEmpty() }
    val shows = data.series.filter { showCats.any { c -> c.id == it.cat } || showCats.isEmpty() }
    val recent = movies.sortedByDescending { it.added }.take(12)
    val cont = contList(progress).filter { it.item.kind != "live" }.take(10)
    val liveNow = data.chans.take(14)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 20.dp)) {
        item {
            PhoneTopBar {
                Text(
                    "Search", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(Raised)
                        .clickable(onClick = onSearch).padding(horizontal = 16.dp, vertical = 9.dp)
                )
            }
        }
        item {
            val hero = recent.firstOrNull()
            if (hero != null) {
                PhoneHero(hero, nav) {
                    val pr = ProgressStore.get(ctx, data.profile.id, "movie", hero.id)
                    nav.play(
                        PhonePlay(
                            "movie", PlayItem("movie", hero.id, hero.name, hero.icon, hero.ext),
                            listOf(Xtream.vodUrl(data.login, PlayItem("movie", hero.id, hero.name, hero.icon, hero.ext))),
                            hero.name, pr?.pos ?: 0L
                        )
                    )
                }
            }
        }
        if (cont.isNotEmpty()) {
            item { PhoneRowTitle("Continue watching") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(cont) { p -> PhoneContCard(p, nav, data.login) }
                }
            }
        }
        if (recent.isNotEmpty()) {
            item { PhoneRowTitle("Recently added") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(recent) { v -> PhonePosterCard(v.name, v.icon, false, v.id in nav.favs.movie) { nav.openMovie(v) } }
                }
            }
        }
        if (shows.isNotEmpty()) {
            item { PhoneRowTitle("TV shows") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(shows.take(14)) { s -> PhonePosterCard(s.name, s.cover, true, s.id in nav.favs.show) { nav.openShow(s) } }
                }
            }
        }
        if (liveNow.isNotEmpty()) {
            item { PhoneRowTitle("Live now") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(liveNow) { c -> PhoneChanCard(c, nav) }
                }
            }
        }
        if (data.loading) {
            item {
                Row(Modifier.fillMaxWidth().padding(40.dp), horizontalArrangement = Arrangement.Center) {
                    CircularProgressIndicator(color = Blue, strokeWidth = 2.dp, modifier = Modifier.size(26.dp))
                }
            }
        }
        if (data.err != null) {
            item {
                Column(Modifier.fillMaxWidth().padding(22.dp)) {
                    Text(data.err ?: "", color = OnGlass, fontSize = 14.sp)
                    Spacer(Modifier.height(12.dp))
                    PhoneButton("Try again", Modifier.fillMaxWidth(), filled = false, onClick = onRefresh)
                }
            }
        }
    }
}

@Composable
fun PhoneRowTitle(text: String) {
    Text(
        text, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 20.dp, bottom = 10.dp)
    )
}

@Composable
fun PhoneHero(v: Vod, nav: PhoneNav, onPlay: () -> Unit) {
    LaunchedEffect(v.id, v.icon) { if (v.icon.isNotBlank()) nav.ambient(v.icon) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp)) {
        Box(
            Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(18.dp)).background(Panel)
        ) {
            AsyncImage(
                model = v.icon, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(Color(0x22000000), Color(0xE608090C)))
                )
            )
            Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                Text(v.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Text("Featured film", color = OnGlassDim, fontSize = 12.sp)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.height(42.dp).clip(RoundedCornerShape(21.dp)).background(Blue)
                            .clickable(onClick = onPlay).padding(horizontal = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Play", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(
                        Modifier.size(42.dp).clip(CircleShape).background(GlassFill)
                            .border(1.dp, GlassLine, CircleShape)
                            .clickable { nav.toggleFav("movie", v.id) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (v.id in nav.favs.movie) "★" else "☆", color = if (v.id in nav.favs.movie) Blue else Color.White, fontSize = 18.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun PhonePosterCard(name: String, image: String, isShow: Boolean, fav: Boolean, onClick: () -> Unit) {
    Column(Modifier.width(112.dp).clickable(onClick = onClick)) {
        Box(Modifier.width(112.dp).height(164.dp).clip(RoundedCornerShape(12.dp)).background(Panel)) {
            AsyncImage(model = image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            if (fav) {
                Text(
                    "★", color = Blue, fontSize = 13.sp,
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).clip(CircleShape)
                        .background(Color(0xB0000000)).padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(name, color = OnGlass, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 15.sp)
    }
}

@Composable
fun PhoneContCard(p: Progress, nav: PhoneNav, login: Login) {
    Column(Modifier.width(150.dp).clickable {
        nav.play(
            PhonePlay(
                p.item.kind, p.item,
                listOf(Xtream.vodUrl(login, p.item)),
                p.item.title, p.pos
            )
        )
    }) {
        Box(Modifier.width(150.dp).height(86.dp).clip(RoundedCornerShape(10.dp)).background(Panel)) {
            AsyncImage(model = p.item.image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color(0x55FFFFFF))) {
                Box(Modifier.fillMaxWidth(frac(p)).fillMaxHeight().background(Blue))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(p.item.title, color = OnGlass, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(fmt(p.pos) + " of " + fmt(p.dur), color = Muted, fontSize = 10.sp)
    }
}

@Composable
fun PhoneChanCard(c: Chan, nav: PhoneNav) {
    Column(Modifier.width(132.dp).clickable { nav.playChan(c) }) {
        Box(Modifier.width(132.dp).height(78.dp).clip(RoundedCornerShape(10.dp)).background(Panel), contentAlignment = Alignment.Center) {
            if (c.icon.isNotBlank()) {
                AsyncImage(model = c.icon, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(12.dp))
            } else {
                Text(c.name.take(2).uppercase(), color = Muted, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(c.name, color = OnGlass, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
