package app.iptv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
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
import androidx.media3.common.Tracks
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Locked palette: black and electric blue. Only the ambient glow moves.
val Ink = Color(0xFF08090C)
val Blue = Color(0xFF3D8BFF)
val Muted = Color(0xFFA9B0BF)
val Panel = Color(0xFF12151C)
val Raised = Color(0xFF1C202A)
val Palette = listOf(Blue, Color(0xFF8CB8FF), Color(0xFF2A6FE0), Color(0xFFC5CCDC), Color(0xFF9AA3B8))
const val FAV = "__fav"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { App() }
    }

    override fun onStart() {
        super.onStart()
        Remote.start(this)
    }

    override fun onStop() {
        super.onStop()
        Remote.stop()
        Remote.detach(this)
    }
}

@Composable
fun App() {
    val ctx = LocalContext.current
    // One APK. TV installs keep the original layout; phones and tablets get the touch layout.
    if (!isTvInstall(ctx)) {
        PhoneApp()
        return
    }
    var login by remember { mutableStateOf(Store.load(ctx)) }
    var profiles by remember { mutableStateOf(ProfileStore.load(ctx)) }
    var profile by remember { mutableStateOf<Profile?>(null) }
    var mode by remember { mutableStateOf("pick") }
    var editTarget by remember { mutableStateOf<Profile?>(null) }
    var settings by remember { mutableStateOf(SettingsStore.load(ctx)) }
    var settingsOpen by remember { mutableStateOf(false) }
    var pinFor by remember { mutableStateOf<String?>(null) }
    var pinErr by remember { mutableStateOf(false) }

    var cats by remember { mutableStateOf<List<Cat>>(emptyList()) }
    var chans by remember { mutableStateOf<List<Chan>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var err by remember { mutableStateOf<String?>(null) }
    var updated by remember { mutableStateOf("") }
    var reload by remember { mutableStateOf(0) }
    var vodCats by remember { mutableStateOf<List<Cat>>(emptyList()) }
    var vods by remember { mutableStateOf<List<Vod>>(emptyList()) }
    var serCats by remember { mutableStateOf<List<Cat>>(emptyList()) }
    var seriesList by remember { mutableStateOf<List<Series>>(emptyList()) }
    var mediaLoading by remember { mutableStateOf(true) }
    var mediaErr by remember { mutableStateOf<String?>(null) }

    var tab by remember { mutableStateOf("Home") }
    var liveSel by remember { mutableStateOf<String?>(null) }
    var playing by remember { mutableStateOf<Chan?>(null) }
    var playList by remember { mutableStateOf<List<Chan>>(emptyList()) }
    var chanFrom by remember { mutableStateOf<String?>(null) }
    var movieOpen by remember { mutableStateOf<Vod?>(null) }
    var showOpen by remember { mutableStateOf<Series?>(null) }
    var showSeason by remember { mutableStateOf<Int?>(null) }
    var epRestore by remember { mutableStateOf<String?>(null) }
    var detailFrom by remember { mutableStateOf<String?>(null) }
    var restoreKey by remember { mutableStateOf<String?>(null) }
    var vodPlaying by remember { mutableStateOf<PlayItem?>(null) }
    var vodList by remember { mutableStateOf<List<PlayItem>>(emptyList()) }
    var vodStart by remember { mutableStateOf(0L) }
    var progVer by remember { mutableStateOf(0) }
    var favVer by remember { mutableStateOf(0) }
    var recentVer by remember { mutableStateOf(0) }
    var searchKind by remember { mutableStateOf<String?>(null) }
    var numMsg by remember { mutableStateOf<String?>(null) }
    var histVer by remember { mutableStateOf(0) }
    var multi by remember { mutableStateOf<List<Chan?>?>(null) }
    var multiFrom by remember { mutableStateOf<String?>(null) }
    var catchupChan by remember { mutableStateOf<Chan?>(null) }
    var catchupFrom by remember { mutableStateOf<String?>(null) }
    var cuRestore by remember { mutableStateOf<String?>(null) }
    var sleepEnd by remember { mutableStateOf(0L) }
    var sleepNow by remember { mutableStateOf(System.currentTimeMillis()) }
    var sleepMsg by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }

    val chanState = rememberLazyListState()
    val catState = rememberLazyListState()
    val homeState = rememberLazyListState()
    val histState = rememberLazyListState()
    val moviesState = rememberLazyListState()
    val showsState = rememberLazyListState()
    val searchList = rememberLazyListState()
    val searchGrid = rememberLazyGridState()
    val cuState = rememberLazyListState()
    val rows = remember { RowStates() }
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

    LaunchedEffect(restoreKey) {
        if (restoreKey != null) {
            delay(1500)
            restoreKey = null
        }
    }

    val p = profile
    val pid = p?.id ?: "none"
    val kids = p?.kids == true

    val vCats = remember(cats, settings, kids) { cats.filter { !settings.hides("live", it.id, kids) } }
    val vChans = remember(chans, settings, kids) { chans.filter { !settings.hides("live", it.cat, kids) } }
    val vVodCats = remember(vodCats, settings, kids) { vodCats.filter { !settings.hides("movie", it.id, kids) } }
    val vVods = remember(vods, settings, kids) { vods.filter { !settings.hides("movie", it.cat, kids) } }
    val vSerCats = remember(serCats, settings, kids) { serCats.filter { !settings.hides("show", it.id, kids) } }
    val vSeries = remember(seriesList, settings, kids) { seriesList.filter { !settings.hides("show", it.cat, kids) } }

    val cont = remember(pid, progVer) { if (p == null) emptyList() else contList(ProgressStore.all(ctx, pid)) }
    val favs = remember(pid, favVer) {
        Favs(FavStore.get(ctx, pid, "live"), FavStore.get(ctx, pid, "movie"), FavStore.get(ctx, pid, "show"))
    }
    val recentChans = remember(pid, recentVer, vChans) {
        val byId = vChans.associateBy { it.id }
        RecentStore.get(ctx, pid).mapNotNull { byId[it] }
    }

    val history = remember(pid, histVer) { if (p == null) emptyList() else HistoryStore.all(ctx, pid) }
    val becMovie = remember(history, vVods) {
        val last = history.firstOrNull { it.kind == "movie" }
        val src = last?.let { h -> vVods.firstOrNull { it.id == h.id } }
        if (src == null) null else {
            val seen = history.filter { it.kind == "movie" }.map { it.id }.toSet()
            val list = vVods.filter { it.cat == src.cat && !seen.contains(it.id) }.sortedByDescending { it.added }.take(20)
            if (list.isEmpty()) null else Pair(src.name, list)
        }
    }
    val becShow = remember(history, vSeries) {
        val last = history.firstOrNull { it.kind == "episode" }
        val src = last?.let { h -> vSeries.firstOrNull { it.id == h.seriesId } }
        if (src == null) null else {
            val seen = history.filter { it.kind == "episode" }.map { it.seriesId }.toSet()
            val list = vSeries.filter { it.cat == src.cat && !seen.contains(it.id) }.sortedByDescending { it.modified }.take(20)
            if (list.isEmpty()) null else Pair(src.name, list)
        }
    }

    val pl = playing
    LaunchedEffect(pl?.id) {
        if (pl != null && p != null) {
            RecentStore.add(ctx, pid, pl.id)
            recentVer++
            HistoryStore.add(ctx, pid, HistEntry("live", pl.id, pl.name, pl.icon, "", "", 0, System.currentTimeMillis()))
            histVer++
        }
    }
    val vpNow = vodPlaying
    LaunchedEffect(vpNow?.id) {
        if (vpNow != null && p != null && (vpNow.kind == "movie" || vpNow.kind == "episode")) {
            HistoryStore.add(
                ctx, pid,
                HistEntry(vpNow.kind, vpNow.id, vpNow.title, vpNow.image, vpNow.ext, vpNow.seriesId, vpNow.season, System.currentTimeMillis())
            )
            histVer++
        }
    }
    val skNow = searchKind
    DisposableEffect(skNow) {
        Remote.onText = if (skNow != null) ({ t: String -> query = t }) else null
        onDispose { Remote.onText = null }
    }

    fun doAction(a: String) {
        if (a == "settings") {
            settingsOpen = true
        } else if (a == "manage") {
            mode = "manage"
        } else if (a.startsWith("profile:")) {
            val id = a.removePrefix("profile:")
            profile = profiles.firstOrNull { it.id == id }
        }
    }

    fun needPin(a: String) {
        if (settings.pin.isBlank()) {
            doAction(a)
        } else {
            pinErr = false
            pinFor = a
        }
    }

    val backOn = pinFor != null || vodPlaying != null || multi != null || playing != null || catchupChan != null || movieOpen != null || showOpen != null ||
        settingsOpen || searchKind != null || profile != null || mode != "pick"
    BackHandler(enabled = backOn) {
        if (pinFor != null) {
            pinFor = null
        } else if (vodPlaying != null) {
            val v = vodPlaying
            if (v != null && v.kind == "catchup") {
                restoreKey = cuRestore
            } else if (v != null && v.kind == "episode") {
                epRestore = v.id
                showSeason = v.season
            } else if (movieOpen == null) {
                restoreKey = "banner|play"
            }
            vodPlaying = null
            progVer++
        } else if (multi != null) {
            restoreKey = multiFrom
            multi = null
        } else if (playing != null) {
            restoreKey = chanFrom
            playing = null
        } else if (catchupChan != null) {
            restoreKey = catchupFrom
            catchupChan = null
        } else if (movieOpen != null || showOpen != null) {
            restoreKey = detailFrom
            movieOpen = null
            showOpen = null
            showSeason = null
            progVer++
        } else if (settingsOpen) {
            settingsOpen = false
        } else if (searchKind != null) {
            searchKind = null
            query = ""
        } else if (profile != null) {
            profile = null
        } else if (mode != "pick") {
            mode = if (mode == "edit") "manage" else "pick"
        }
    }

    var ambient by remember { mutableStateOf(Color(0xFF16202E)) }
    var ambientUrl by remember { mutableStateOf("") }
    var moviesGrid by remember { mutableStateOf(false) }
    var showsGrid by remember { mutableStateOf(false) }
    LaunchedEffect(ambientUrl) {
        delay(200)
        val c = ambientOf(ambientUrl)
        if (c != null) ambient = c
    }
    val nav = Nav(
        restoreKey = restoreKey,
        onRestored = { restoreKey = null },
        openMovie = { v, from ->
            detailFrom = from
            movieOpen = v
        },
        openShow = { s, from ->
            detailFrom = from
            showSeason = null
            epRestore = null
            showOpen = s
        },
        openCont = { pr, from ->
            detailFrom = from
            if (pr.item.kind == "movie") {
                movieOpen = vods.find { it.id == pr.item.id } ?: Vod(pr.item.id, pr.item.title, pr.item.image, "", pr.item.ext, 0L)
            } else {
                showSeason = pr.item.season
                epRestore = pr.item.id
                showOpen = seriesList.find { it.id == pr.item.seriesId } ?: Series(pr.item.seriesId, pr.item.title, pr.item.image, "", "", 0L)
            }
        },
        playChan = { c, list, from ->
            chanFrom = from
            playList = list
            playing = c
        },
        playMovie = { v ->
            val pr = ProgressStore.get(ctx, pid, "movie", v.id)
            vodList = listOf(PlayItem("movie", v.id, v.name, v.icon, v.ext))
            vodStart = pr?.pos ?: 0L
            vodPlaying = vodList[0]
        },
        favs = favs,
        toggleFav = { kind, id ->
            FavStore.toggle(ctx, pid, kind, id)
            favVer++
        },
        rows = rows,
        login = l,
        removeCont = { pr ->
            ProgressStore.remove(ctx, pid, pr)
            progVer++
            numMsg = "Removed from Continue watching"
        },
        openHist = { e, from ->
            when (e.kind) {
                "live" -> {
                    val c = vChans.firstOrNull { it.id == e.id }
                    if (c != null) {
                        chanFrom = from
                        playList = vChans
                        playing = c
                    } else {
                        numMsg = "That channel isn't available anymore"
                    }
                }
                "movie" -> {
                    detailFrom = from
                    movieOpen = vods.find { it.id == e.id } ?: Vod(e.id, e.title, e.image, "", e.ext, 0L)
                }
                else -> {
                    detailFrom = from
                    showSeason = e.season
                    epRestore = e.id
                    showOpen = seriesList.find { it.id == e.seriesId } ?: Series(e.seriesId, e.title.substringBefore(" · "), e.image, "", "", 0L)
                }
            }
        },
        removeHist = { e ->
            HistoryStore.remove(ctx, pid, e)
            histVer++
            numMsg = "Removed from history"
        },
        clearHist = {
            HistoryStore.clear(ctx, pid)
            histVer++
            numMsg = "History cleared"
        },
        openCatchup = { c, from ->
            catchupFrom = from
            catchupChan = c
        },
        onAmbient = { ambientUrl = it }
    )

    var numBuf by remember { mutableStateOf("") }
    val byNum = remember(vChans) {
        if (vChans.any { it.num > 0 }) vChans.associateBy { it.num } else vChans.withIndex().associate { (i, c) -> (i + 1) to c }
    }
    LaunchedEffect(numBuf) {
        if (numBuf.isNotEmpty()) {
            delay(1500)
            val typed = numBuf
            val target = typed.toIntOrNull()?.let { byNum[it] }
            numBuf = ""
            if (target != null) {
                if (playing == null) chanFrom = "live|" + target.id
                if (playList.none { it.id == target.id }) playList = vChans
                playing = target
            } else {
                numMsg = "No channel $typed"
            }
        }
    }
    LaunchedEffect(numMsg) {
        if (numMsg != null) {
            delay(2000)
            numMsg = null
        }
    }
    val sleepLeft = if (sleepEnd > 0L) (sleepEnd - sleepNow).coerceAtLeast(0L) else 0L
    val sleepLabel = if (sleepEnd <= 0L) "Off" else ((sleepLeft + 59999L) / 60000L).toString() + " min left"
    val sleepWarn = sleepEnd > 0L && sleepLeft <= 60000L
    val onSleep: () -> Unit = {
        val steps = listOf(15, 30, 60, 90, 120)
        val curMin = if (sleepEnd <= 0L) 0L else (sleepEnd - System.currentTimeMillis() + 59999L) / 60000L
        val nextMin = steps.firstOrNull { it > curMin }
        sleepNow = System.currentTimeMillis()
        sleepEnd = if (nextMin == null) 0L else sleepNow + nextMin * 60000L
    }
    LaunchedEffect(sleepEnd) {
        while (sleepEnd > 0L) {
            sleepNow = System.currentTimeMillis()
            if (sleepNow >= sleepEnd) {
                sleepEnd = 0L
                vodPlaying = null
                playing = null
                progVer++
                (ctx as? android.app.Activity)?.moveTaskToBack(true)
                break
            }
            delay(1000)
        }
    }
    LaunchedEffect(sleepMsg) {
        if (sleepMsg != null) {
            delay(2500)
            sleepMsg = null
        }
    }

    val digitsOn = l != null && pinFor == null && vodPlaying == null && multi == null &&
        (playing != null || (profile != null && catchupChan == null && movieOpen == null && showOpen == null && !settingsOpen && searchKind == null && tab == "Live TV"))

    val vp = vodPlaying
    val mo = movieOpen
    val so = showOpen
    val sk = searchKind
    LaunchedEffect(mo?.id, so?.id) {
        val u = mo?.icon?.takeIf { it.isNotBlank() } ?: so?.cover?.takeIf { it.isNotBlank() }
        if (u != null) ambientUrl = u
    }
    val pf = pinFor
    Box(
        Modifier
            .fillMaxSize()
            .background(Ink)
            .onPreviewKeyEvent { e ->
                val d = digitOf(e.key)
                if (sleepWarn && (vodPlaying != null || playing != null)) {
                    if (e.type == KeyEventType.KeyDown) {
                        sleepEnd = 0L
                        sleepMsg = "Sleep timer cancelled"
                    }
                    true
                } else if (!digitsOn || d == null || e.type != KeyEventType.KeyDown) {
                    false
                } else {
                    if (numBuf.length < 4) numBuf += d
                    true
                }
            }
    ) {
        if (l != null && vp != null) {
            VodPlayer(l, pid, vp, vodStart, settings, sleepLabel, onSleep, { d ->
                val i = vodList.indexOfFirst { it.id == vp.id }
                val j = i + d
                if (i >= 0 && j >= 0 && j < vodList.size) {
                    val next = vodList[j]
                    vodStart = ProgressStore.get(ctx, pid, next.kind, next.id)?.pos ?: 0L
                    vodPlaying = next
                }
            }) {
                val i = vodList.indexOfFirst { it.id == vp.id }
                if (vp.kind == "episode" && settings.autoplay && i >= 0 && i + 1 < vodList.size) {
                    vodStart = 0L
                    vodPlaying = vodList[i + 1]
                } else {
                    if (vp.kind == "catchup") {
                        restoreKey = cuRestore
                    } else if (vp.kind == "episode") {
                        epRestore = vp.id
                        showSeason = vp.season
                    } else if (movieOpen == null) {
                        restoreKey = "banner|play"
                    }
                    vodPlaying = null
                    progVer++
                }
            }
        } else if (l != null && multi != null) {
            val slots = multi ?: emptyList()
            MultiView(
                login = l,
                slots = slots,
                chans = vChans,
                favs = favs.live,
                onSet = { i, c ->
                    multi = slots.mapIndexed { j, x -> if (j == i) c else x }
                }
            ) { c ->
                chanFrom = multiFrom
                if (playList.none { it.id == c.id }) playList = vChans
                multi = null
                playing = c
            }
        } else if (l != null && pl != null) {
            PlayerScreen(
                login = l,
                chan = pl,
                settings = settings,
                sleepLabel = sleepLabel,
                onSleep = onSleep,
                onMulti = {
                    multiFrom = chanFrom
                    multi = listOf(pl, null, null, null)
                    playing = null
                },
                onStep = { d ->
                    val i = playList.indexOfFirst { it.id == pl.id }
                    val j = i + d
                    if (i >= 0 && j >= 0 && j < playList.size) playing = playList[j]
                },
                onLast = {
                    val prevId = RecentStore.get(ctx, pid).firstOrNull { it != pl.id }
                    val prev = vChans.firstOrNull { it.id == prevId }
                    if (prev != null) {
                        if (playList.none { it.id == prev.id }) playList = vChans
                        playing = prev
                    } else {
                        numMsg = "No last channel yet"
                    }
                }
            )
        } else {
            Box(Modifier.fillMaxSize()) {
                Backdrop(ambient)
                Box(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 27.dp)) {
                when {
                    l == null -> LoginScreen { login = it }
                    pf != null -> PinPad(
                        title = "Enter your PIN",
                        note = if (pinErr) "Wrong PIN. Try again." else "Press Back to cancel."
                    ) { entered ->
                        if (entered == settings.pin) {
                            pinFor = null
                            doAction(pf)
                        } else {
                            pinErr = true
                        }
                    }
                    l != null && p != null && catchupChan != null -> {
                        val cc = catchupChan
                        if (cc != null) {
                            CatchupScreen(l, cc, restoreKey, { restoreKey = null }, cuState) { a ->
                                cuRestore = "cu|" + a.start
                                vodList = listOf(PlayItem("catchup", cc.id + "_" + a.start, cc.name + " · " + a.title, cc.icon, Xtream.timeshiftUrl(l, cc.id, a)))
                                vodStart = 0L
                                vodPlaying = vodList[0]
                            }
                        }
                    }
                    l != null && p != null && mo != null -> {
                        val pr = remember(mo.id, progVer) { ProgressStore.get(ctx, pid, "movie", mo.id) }
                        MovieDetails(l, mo, pr, favs.movie.contains(mo.id), { nav.toggleFav("movie", mo.id) }) { start ->
                            vodList = listOf(PlayItem("movie", mo.id, mo.name, mo.icon, mo.ext))
                            vodStart = start
                            vodPlaying = vodList[0]
                        }
                    }
                    l != null && p != null && so != null -> ShowDetails(
                        l, so, pid, showSeason, epRestore, progVer,
                        favs.show.contains(so.id), { nav.toggleFav("show", so.id) }, { epRestore = null }
                    ) { ep, all, start ->
                        vodList = all.map { e ->
                            PlayItem("episode", e.id, so.name + " · S" + e.season + " E" + e.num, so.cover, e.ext, so.id, e.season)
                        }
                        vodStart = start
                        vodPlaying = vodList.firstOrNull { it.id == ep.id }
                    }
                    l != null && p != null && settingsOpen -> SettingsScreen(
                        s = settings,
                        liveCats = cats,
                        movieCats = vodCats,
                        showCats = serCats,
                        server = l.server,
                        updated = updated,
                        onChange = {
                            settings = it
                            SettingsStore.save(ctx, it)
                        },
                        onSignOut = {
                            Store.clear(ctx)
                            settingsOpen = false
                            login = null
                            profile = null
                            cats = emptyList()
                            chans = emptyList()
                            vods = emptyList()
                            seriesList = emptyList()
                        }
                    )
                    p != null && sk != null -> SearchScreen(sk, query, { query = it }, vChans, vVods, vSeries, nav, searchList, searchGrid)
                    p != null -> Home(
                        profile = p,
                        tab = tab,
                        onTab = { tab = it },
                        cats = vCats,
                        chans = vChans,
                        loading = loading,
                        err = err,
                        sel = liveSel,
                        onSel = { liveSel = it },
                        chanState = chanState,
                        catState = catState,
                        media = MediaState(vVodCats, vVods, vSerCats, vSeries, mediaLoading, mediaErr, cont, recentChans, history, becMovie, becShow),
                        homeState = homeState,
                        histState = histState,
                        moviesState = moviesState,
                        showsState = showsState,
                        nav = nav,
                        onRefresh = { reload++ },
                        onSearch = {
                            query = ""
                            searchKind = it
                        },
                        onSettings = { needPin("settings") },
                        moviesGrid = moviesGrid,
                        onMoviesGrid = { moviesGrid = it },
                        showsGrid = showsGrid,
                        onShowsGrid = { showsGrid = it }
                    )
                    mode == "edit" -> ProfileEditor(
                        target = editTarget,
                        canDelete = editTarget != null && profiles.size > 1,
                        pinSet = settings.pin.isNotBlank(),
                        onSave = { name, color, isKids, isLocked ->
                            val t = editTarget
                            profiles = if (t == null) {
                                profiles + Profile(System.currentTimeMillis().toString(), name, color, isKids, isLocked)
                            } else {
                                profiles.map { if (it.id == t.id) Profile(t.id, name, color, isKids, isLocked) else it }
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
                                restoreKey = null
                                searchKind = null
                                if (it.locked && settings.pin.isNotBlank()) {
                                    needPin("profile:" + it.id)
                                } else {
                                    profile = it
                                }
                            }
                        },
                        onAdd = {
                            editTarget = null
                            mode = "edit"
                        },
                        onManage = {
                            if (mode == "manage") {
                                mode = "pick"
                            } else {
                                needPin("manage")
                            }
                        }
                    )
                }
                }
            }
        }
        if (numBuf.isNotEmpty()) {
            Text(
                numBuf,
                color = Color.White,
                fontSize = 56.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(40.dp)
                    .background(Color(0xCC000000), RoundedCornerShape(16.dp))
                    .padding(horizontal = 28.dp, vertical = 10.dp)
            )
        }
        val msg = numMsg
        if (msg != null) {
            Text(
                msg,
                color = Color.White,
                fontSize = 22.sp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(40.dp)
                    .background(Color(0xCC000000), RoundedCornerShape(14.dp))
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            )
        }
        val sm = sleepMsg
        if (sleepWarn && (vodPlaying != null || playing != null)) {
            Text(
                "Sleep timer: turning off in " + ((sleepLeft + 999L) / 1000L) + " seconds. Press any button to keep watching.",
                color = Color.White,
                fontSize = 22.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(48.dp)
                    .background(Color(0xE6101218), RoundedCornerShape(14.dp))
                    .padding(horizontal = 22.dp, vertical = 12.dp)
            )
        } else if (sm != null) {
            Text(
                sm,
                color = Color.White,
                fontSize = 22.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(48.dp)
                    .background(Color(0xCC000000), RoundedCornerShape(14.dp))
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            )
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
    val s = focusScale(focused, 1.05f)
    Box(
        modifier
            .scale(s)
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(50))
            .background(if (focused) Blue else GlassFill)
            .border(1.dp, if (focused) Color.White else GlassLine, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 26.dp, vertical = 12.dp)
    ) {
        Text(label, color = if (focused) Ink else Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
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
            profiles.forEach { p ->
                val tag = if (p.kids) "Kids" else if (p.locked) "Locked" else null
                Tile(p.name, Palette[p.color % Palette.size], managing, tag) { onPick(p) }
            }
            if (profiles.size < 6) Tile("Add profile", null, false, null) { onAdd() }
        }
        Spacer(Modifier.height(36.dp))
        PrimaryButton(if (managing) "Done" else "Manage profiles") { onManage() }
    }
}

@Composable
fun Tile(name: String, color: Color?, edit: Boolean, tag: String?, onClick: () -> Unit) {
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
        if (tag != null) Text(tag, color = Muted, fontSize = 15.sp)
        if (edit) Text("Edit", color = Blue, fontSize = 16.sp)
    }
}

@Composable
fun ProfileEditor(
    target: Profile?,
    canDelete: Boolean,
    pinSet: Boolean,
    onSave: (String, Int, Boolean, Boolean) -> Unit,
    onDelete: () -> Unit,
    onCancel: () -> Unit
) {
    var name by remember { mutableStateOf(target?.name ?: "") }
    var color by remember { mutableStateOf(target?.color ?: 0) }
    var kids by remember { mutableStateOf(target?.kids ?: false) }
    var locked by remember { mutableStateOf(target?.locked ?: false) }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(if (target == null) "New profile" else "Edit profile", color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(20.dp))
        Field("Name", name, { if (it.length <= 14) name = it })
        Text("Color", color = Muted, fontSize = 16.sp)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Palette.forEachIndexed { i, c -> Swatch(c, i == color) { color = i } }
        }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            PrimaryButton(if (kids) "Kids profile: On" else "Kids profile: Off") { kids = !kids }
            PrimaryButton(if (locked) "Lock with PIN: On" else "Lock with PIN: Off") { locked = !locked }
        }
        if (locked && !pinSet) {
            Spacer(Modifier.height(8.dp))
            Text("Set a PIN in Settings, Parental controls, for the lock to work.", color = Muted, fontSize = 16.sp)
        }
        Spacer(Modifier.height(22.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            PrimaryButton("Save") { if (name.isNotBlank()) onSave(name.trim(), color, kids, locked) }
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
    tab: String,
    onTab: (String) -> Unit,
    cats: List<Cat>,
    chans: List<Chan>,
    loading: Boolean,
    err: String?,
    sel: String?,
    onSel: (String?) -> Unit,
    chanState: LazyListState,
    catState: LazyListState,
    media: MediaState,
    homeState: LazyListState,
    histState: LazyListState,
    moviesState: LazyListState,
    showsState: LazyListState,
    nav: Nav,
    onRefresh: () -> Unit,
    onSearch: (String) -> Unit,
    onSettings: () -> Unit,
    moviesGrid: Boolean,
    onMoviesGrid: (Boolean) -> Unit,
    showsGrid: Boolean,
    onShowsGrid: (Boolean) -> Unit
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Box(Modifier.fillMaxWidth()) {
            GlassBar(Modifier.align(Alignment.Center)) {
                listOf("Home", "Live TV", "Shows", "Movies", "History").forEach { t -> TabPill(t, t == tab) { onTab(t) } }
                if (tab != "Home" && tab != "History") {
                    TabPill("Search", false) {
                        onSearch(
                            when (tab) {
                                "Live TV" -> "live"
                                "Shows" -> "show"
                                else -> "movie"
                            }
                        )
                    }
                }
                TabPill("Refresh", false) { onRefresh() }
                if (!profile.kids) TabPill("Settings", false) { onSettings() }
            }
            if (loading || media.loading) {
                Text("Updating…", color = OnGlassDim, fontSize = 13.sp, modifier = Modifier.align(Alignment.CenterStart))
            }
        }
        Spacer(Modifier.height(12.dp))
        when (tab) {
            "Live TV" -> LiveScreen(cats, chans, loading, err, sel, onSel, chanState, catState, nav)
            "Movies" -> MoviesScreen(media, moviesState, nav, moviesGrid, onMoviesGrid)
            "Shows" -> ShowsScreen(media, showsState, nav, showsGrid, onShowsGrid)
            "History" -> HistoryScreen(media.history, histState, nav)
            else -> HomeFeed(media, homeState, nav)
        }
    }
}

@Composable
fun TabPill(label: String, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val s = focusScale(focused, 1.06f)
    val on = focused || selected
    Box(
        Modifier
            .scale(s)
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(50))
            .background(if (on) Blue else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 7.dp)
    ) {
        Text(
            label,
            color = if (on) Ink else OnGlass,
            fontSize = 14.sp,
            fontWeight = if (on) FontWeight.Bold else FontWeight.Medium
        )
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
    nav: Nav
) {
    if (loading && chans.isEmpty()) {
        Text("Loading channels…", color = Muted, fontSize = 24.sp)
    } else if (err != null && chans.isEmpty()) {
        Text("Could not load channels: $err", color = Color(0xFFFF8A80), fontSize = 20.sp)
    } else {
        val favs = nav.favs.live
        val list = remember(sel, chans, favs) {
            when (sel) {
                null -> chans
                FAV -> chans.filter { favs.contains(it.id) }
                else -> chans.filter { it.cat == sel }
            }
        }
        var focusChan by remember { mutableStateOf<Chan?>(null) }
        LaunchedEffect(list) {
            if (list.none { it.id == focusChan?.id }) focusChan = list.firstOrNull()
        }
        val heroChan = focusChan ?: list.firstOrNull()
        LaunchedEffect(heroChan?.id, heroChan?.icon) {
            val h = heroChan
            if (h != null && h.icon.isNotBlank()) nav.onAmbient(h.icon)
        }
        val rk = nav.restoreKey
        LaunchedEffect(rk) {
            if (rk != null && rk.startsWith("live|")) {
                val i = list.indexOfFirst { "live|" + it.id == rk }
                if (i >= 0) chanState.scrollToItem(i)
            }
        }
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.width(236.dp).fillMaxHeight()) {
                Text(
                    "BROWSE",
                    color = OnGlassDim,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 16.dp, bottom = 8.dp)
                )
                LazyColumn(Modifier.fillMaxSize(), state = catState) {
                    item { CatRow("★ Favorites", sel == FAV) { onSel(FAV) } }
                    item { CatRow("All channels", sel == null) { onSel(null) } }
                    items(cats) { c -> CatRow(c.name, sel == c.id) { onSel(c.id) } }
                }
            }
            Spacer(Modifier.width(26.dp))
            Column(Modifier.weight(1f).fillMaxHeight()) {
                val h = heroChan
                if (h != null) {
                    ChannelHero(h, nav.login, nav.favs.live.contains(h.id)) {
                        if (list.none { it.id == h.id }) {
                            nav.playChan(h, chans, "live|" + h.id)
                        } else {
                            nav.playChan(h, list, "live|" + h.id)
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                    Text(
                        when (sel) {
                            null -> "All channels"
                            FAV -> "Favorites"
                            else -> cats.firstOrNull { it.id == sel }?.name ?: "Channels"
                        },
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "   " + list.size + " channels   ·   type a number to jump",
                        color = OnGlassDim,
                        fontSize = 12.sp
                    )
                }
                if (sel == FAV && list.isEmpty()) {
                    Text("No favorite channels yet. Hold OK on any channel to add it here.", color = Muted, fontSize = 18.sp)
                }
                LazyColumn(Modifier.fillMaxSize(), state = chanState) {
                    items(list) { c ->
                        val key = "live|" + c.id
                        ChanRow(
                            c, favs.contains(c.id), rk == key, nav.onRestored, { nav.toggleFav("live", c.id) }, nav.login,
                            if (c.archive > 0) ({ nav.openCatchup(c, key) }) else null,
                            { focusChan = c }
                        ) {
                            nav.playChan(c, list, key)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ChannelHero(c: Chan, login: Login?, fav: Boolean, onPlay: () -> Unit) {
    var epg by remember(c.id) { mutableStateOf(Epg.peek(c.id)) }
    if (login != null) {
        LaunchedEffect(c.id) {
            delay(250)
            epg = Epg.get(login, c.id)
        }
    }
    val now = epg.firstOrNull()
    val next = epg.getOrNull(1)
    val playFr = remember { FocusRequester() }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(GlassFill)
            .border(1.dp, GlassLine, RoundedCornerShape(20.dp))
            .padding(horizontal = 22.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(160.dp, 96.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Raised),
            contentAlignment = Alignment.Center
        ) {
            if (c.icon.isNotBlank()) {
                AsyncImage(
                    model = c.icon,
                    contentDescription = c.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(12.dp)
                )
            } else {
                Text(c.name.take(2), color = Muted, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.width(22.dp))
        Column(Modifier.weight(1f)) {
            Text(
                (if (c.num > 0) "CHANNEL " + c.num else "NOW PLAYING") + (if (fav) "   ★" else ""),
                color = Blue,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(6.dp))
            Text(
                c.name,
                color = Color.White,
                fontSize = 30.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(textDirection = TextDirection.Content)
            )
            Spacer(Modifier.height(8.dp))
            if (now != null) {
                Text(
                    "Now · " + now.title + "   " + clock(now.start) + "–" + clock(now.end),
                    color = Color.White,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(textDirection = TextDirection.Content)
                )
                val total = (now.end - now.start).coerceAtLeast(1L)
                val done = ((System.currentTimeMillis() / 1000 - now.start).toFloat() / total).coerceIn(0f, 1f)
                Box(Modifier.padding(top = 6.dp).fillMaxWidth(0.6f).height(4.dp).background(Color(0x33FFFFFF), RoundedCornerShape(2.dp))) {
                    Box(Modifier.fillMaxWidth(done).height(4.dp).background(Blue, RoundedCornerShape(2.dp)))
                }
                if (next != null) {
                    Text(
                        "Next · " + next.title + "   " + clock(next.start),
                        color = Muted,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp),
                        style = TextStyle(textDirection = TextDirection.Content)
                    )
                }
            } else {
                Text("No guide information for this channel", color = Muted, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.width(18.dp))
        HeroPlay("Watch", Modifier.focusRequester(playFr), onPlay)
    }
}

@Composable
fun CatRow(label: String, selected: Boolean, onFocus: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .scale(focusScale(focused, 1.03f))
            .clip(RoundedCornerShape(50))
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocus()
            }
            .background(if (focused) Blue else if (selected) GlassFill else Color.Transparent)
            .border(if (focused) 2.dp else 0.dp, Color.White, RoundedCornerShape(50))
            .clickable { onFocus() }
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(
            label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = if (focused) Ink else if (selected) Color.White else Muted,
            fontSize = 17.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            style = TextStyle(textDirection = TextDirection.Content)
        )
    }
}

fun clock(sec: Long): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(sec * 1000))

@Composable
fun ChanRow(
    c: Chan,
    fav: Boolean,
    restore: Boolean,
    onRestored: () -> Unit,
    onLong: (() -> Unit)?,
    login: Login?,
    onCatchup: (() -> Unit)?,
    onFocusChan: (Chan) -> Unit = {},
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val fr = remember { FocusRequester() }
    var epg by remember(c.id) { mutableStateOf(Epg.peek(c.id)) }
    RestoreFocus(restore, fr, onRestored)
    if (login != null) {
        LaunchedEffect(c.id) {
            delay(300)
            epg = Epg.get(login, c.id)
        }
    }
    val now = epg.firstOrNull()
    val next = epg.getOrNull(1)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .scale(focusScale(focused, 1.015f))
            .clip(RoundedCornerShape(14.dp))
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocusChan(c)
            }
            .border(if (focused) 2.dp else 0.dp, Blue, RoundedCornerShape(14.dp))
            .background(if (focused) GlassFill else Panel)
            .focusRequester(fr)
            .onPreviewKeyEvent { e ->
                if (onCatchup != null && e.key == Key.DirectionRight) {
                    if (e.type == KeyEventType.KeyDown) onCatchup()
                    true
                } else {
                    false
                }
            }
            .okClick(onLong, onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "${c.num}",
            color = if (focused) Blue else Muted,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(46.dp)
        )
        Box(
            Modifier
                .size(76.dp, 50.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (focused) Color(0x1FFFFFFF) else Raised),
            contentAlignment = Alignment.Center
        ) {
            if (c.icon.isNotBlank()) {
                AsyncImage(model = c.icon, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(6.dp))
            } else {
                Text(c.name.take(2), color = Muted, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                c.name,
                color = Color.White,
                fontSize = 21.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(textDirection = TextDirection.Content)
            )
            if (now != null) {
                Text(
                    "Now · " + now.title + "   " + clock(now.start) + "–" + clock(now.end),
                    color = if (focused) Color.White else Muted,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(textDirection = TextDirection.Content)
                )
                val total = (now.end - now.start).coerceAtLeast(1L)
                val done = ((System.currentTimeMillis() / 1000 - now.start).toFloat() / total).coerceIn(0f, 1f)
                Box(Modifier.padding(top = 4.dp).width(220.dp).height(3.dp).background(Color(0x33FFFFFF))) {
                    Box(Modifier.fillMaxWidth(done).height(3.dp).background(Blue))
                }
            }
            if (next != null && focused) {
                Text(
                    "Next · " + next.title + "   " + clock(next.start),
                    color = Muted,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(textDirection = TextDirection.Content)
                )
            }
        }
        if (onCatchup != null) {
            Text(
                if (focused) "Right ▸ Catch-up" else "Catch-up",
                color = if (focused) Blue else Muted,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 10.dp)
            )
        }
        if (fav) Text("★", color = Blue, fontSize = 22.sp)
    }
}

@Composable
fun PlayerScreen(
    login: Login,
    chan: Chan,
    settings: AppSettings,
    sleepLabel: String,
    onSleep: () -> Unit,
    onMulti: () -> Unit,
    onStep: (Int) -> Unit,
    onLast: () -> Unit
) {
    val ctx = LocalContext.current
    val view = LocalView.current
    var retries by remember(chan.id) { mutableStateOf(0) }
    var reload by remember(chan.id) { mutableStateOf(0) }
    var failed by remember(chan.id) { mutableStateOf(false) }
    var reconnecting by remember(chan.id) { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(true) }
    var infoTick by remember { mutableStateOf(0) }
    var infoLong by remember { mutableStateOf(false) }
    var epg by remember(chan.id) { mutableStateOf(Epg.peek(chan.id)) }
    val goodExt = remember(chan.id) { arrayOf("ts") }
    val lastExt = remember(chan.id) { arrayOf("ts") }
    val fr = remember { FocusRequester() }
    var tracks by remember { mutableStateOf(Tracks.EMPTY) }
    var options by remember { mutableStateOf(false) }
    var picture by remember { mutableStateOf(PictureStore.get(ctx)) }
    val okLong = remember { booleanArrayOf(false) }
    val exo = remember {
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0")
            .setAllowCrossProtocolRedirects(true)
        val player = ExoPlayer.Builder(ctx).setMediaSourceFactory(DefaultMediaSourceFactory(http)).build()
        applyLangs(player, settings)
        player
    }
    BackHandler(enabled = options) { options = false }
    LaunchedEffect(options) {
        if (!options) {
            okLong[0] = false
            delay(60)
            try {
                fr.requestFocus()
            } catch (e: Exception) {
            }
        }
    }
    fun reconnect() {
        if (retries < 6) {
            retries++
            reconnecting = true
            reload++
        } else {
            reconnecting = false
            failed = true
        }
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
                reconnect()
            }

            override fun onTracksChanged(t: Tracks) {
                tracks = t
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) {
                    goodExt[0] = lastExt[0]
                    retries = 0
                    reconnecting = false
                    failed = false
                }
            }
        }
        exo.addListener(listener)
        onDispose { exo.removeListener(listener) }
    }
    LaunchedEffect(chan.id, reload) {
        if (reload > 0) delay((1500L * retries).coerceAtMost(6000L))
        val ext = if (retries % 2 == 0) goodExt[0] else (if (goodExt[0] == "ts") "m3u8" else "ts")
        lastExt[0] = ext
        exo.setMediaItem(MediaItem.fromUri(Xtream.liveUrl(login, chan.id, ext)))
        exo.prepare()
        exo.playWhenReady = true
    }
    LaunchedEffect(chan.id) {
        var stuck = 0
        while (true) {
            delay(1000)
            if (exo.playWhenReady && exo.playbackState == Player.STATE_BUFFERING) stuck++ else stuck = 0
            if (stuck >= 20) {
                stuck = 0
                if (!failed) reconnect()
            }
        }
    }
    LaunchedEffect(chan.id) {
        epg = Epg.get(login, chan.id)
    }
    LaunchedEffect(chan.id, infoTick) {
        showInfo = true
        delay(if (infoLong) 5000 else 2000)
        showInfo = false
        infoLong = false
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
                if (options) {
                    false
                } else if (isOkKey(e.key)) {
                    if (e.type == KeyEventType.KeyDown) {
                        if (e.nativeKeyEvent.repeatCount == 1) {
                            okLong[0] = true
                            options = true
                        }
                    } else if (e.type == KeyEventType.KeyUp) {
                        if (!okLong[0]) {
                            infoLong = true
                            infoTick++
                        }
                        okLong[0] = false
                    }
                    true
                } else if (e.type == KeyEventType.KeyDown && isMenuKey(e.key)) {
                    options = true
                    true
                } else if (e.type == KeyEventType.KeyDown) {
                    when (e.key) {
                        Key.DirectionUp, Key(android.view.KeyEvent.KEYCODE_CHANNEL_UP) -> {
                            onStep(1)
                            true
                        }
                        Key.DirectionDown, Key(android.view.KeyEvent.KEYCODE_CHANNEL_DOWN) -> {
                            onStep(-1)
                            true
                        }
                        Key.DirectionLeft, Key(android.view.KeyEvent.KEYCODE_LAST_CHANNEL) -> {
                            onLast()
                            true
                        }
                        Key(android.view.KeyEvent.KEYCODE_INFO) -> {
                            infoLong = true
                            infoTick++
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
            update = { it.resizeMode = resizeModeOf(picture) },
            modifier = Modifier.fillMaxSize()
        )
        AnimatedVisibility(
            visible = showInfo && !options,
            modifier = Modifier.align(Alignment.TopStart),
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            val now = epg.firstOrNull()
            val next = epg.getOrNull(1)
            Column(
                Modifier
                    .padding(32.dp)
                    .widthIn(max = 620.dp)
                    .background(Color(0xB3000000), RoundedCornerShape(14.dp))
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text(
                    (if (chan.num > 0) "${chan.num}  " else "") + chan.name,
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(textDirection = TextDirection.Content)
                )
                if (now != null) {
                    Text(
                        "Now · " + now.title + "   " + clock(now.start) + "–" + clock(now.end),
                        color = Color.White,
                        fontSize = 17.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(textDirection = TextDirection.Content)
                    )
                }
                if (next != null) {
                    Text(
                        "Next · " + next.title + "   " + clock(next.start),
                        color = Muted,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(textDirection = TextDirection.Content)
                    )
                }
                if (infoLong) {
                    Spacer(Modifier.height(6.dp))
                    Text("Up and Down change channel · Left goes to your last channel · Type a number to jump · Hold OK for options", color = Muted, fontSize = 14.sp)
                }
            }
        }
        if (options) {
            PlayerOptions(
                exo = exo,
                tracks = tracks,
                picture = picture,
                onPicture = {
                    picture = it
                    PictureStore.set(ctx, it)
                },
                sleepLabel = sleepLabel,
                onSleep = onSleep,
                onClose = { options = false },
                fromHold = okLong[0],
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 40.dp),
                onMulti = {
                    options = false
                    onMulti()
                }
            )
        }
        if (reconnecting && !failed) {
            Text(
                "Reconnecting…",
                color = Color.White,
                fontSize = 20.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(40.dp)
                    .background(Color(0xB3000000), RoundedCornerShape(12.dp))
                    .padding(horizontal = 18.dp, vertical = 8.dp)
            )
        }
        if (failed) {
            Text(
                "This channel isn't working right now. Press Up or Down for another, or Back.",
                color = Color(0xFFFF8A80),
                fontSize = 24.sp,
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}
