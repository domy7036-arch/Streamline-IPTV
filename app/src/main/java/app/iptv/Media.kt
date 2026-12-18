package app.iptv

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class MediaState(
    val vodCats: List<Cat>,
    val vods: List<Vod>,
    val serCats: List<Cat>,
    val series: List<Series>,
    val loading: Boolean,
    val err: String?,
    val cont: List<Progress>
)

fun contList(all: List<Progress>): List<Progress> =
    all.distinctBy { if (it.item.kind == "episode") "s" + it.item.seriesId else "m" + it.item.id }

fun frac(p: Progress): Float = if (p.dur > 0) (p.pos.toFloat() / p.dur).coerceIn(0f, 1f) else 0f

fun fmt(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0L)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

@Composable
fun <T> PosterRow(title: String, list: List<T>, card: @Composable (T) -> Unit) {
    Column(Modifier.padding(bottom = 18.dp)) {
        Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, style = TextStyle(textDirection = TextDirection.Content))
        Spacer(Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)) {
            items(list) { card(it) }
        }
    }
}

@Composable
fun PosterCard(title: String, image: String, progress: Float?, restore: Boolean, onRestored: () -> Unit, onClick: () -> Unit) {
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
    Column(Modifier.width(150.dp)) {
        Box(
            Modifier
                .size(150.dp, 225.dp)
                .scale(if (focused) 1.06f else 1f)
                .clip(RoundedCornerShape(14.dp))
                .background(Raised)
                .border(if (focused) 3.dp else 0.dp, Blue, RoundedCornerShape(14.dp))
                .onFocusChanged { focused = it.isFocused }
                .focusRequester(fr)
                .clickable(onClick = onClick)
        ) {
            if (image.isNotBlank()) {
                AsyncImage(model = image, contentDescription = title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Text(title.take(1), color = Muted, fontSize = 48.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Center))
            }
            if (progress != null) {
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(5.dp).background(Color(0x66FFFFFF))) {
                    Box(Modifier.fillMaxWidth(progress).height(5.dp).background(Blue))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            title,
            color = if (focused) Color.White else Muted,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(textDirection = TextDirection.Content)
        )
    }
}

@Composable
fun HomeFeed(
    name: String,
    m: MediaState,
    state: LazyListState,
    restoreId: String?,
    onRestored: () -> Unit,
    onOpenMovie: (Vod) -> Unit,
    onOpenShow: (Series) -> Unit,
    onCont: (Progress) -> Unit
) {
    val recentMovies = remember(m.vods) { m.vods.sortedByDescending { it.added }.take(20) }
    val recentShows = remember(m.series) { m.series.sortedByDescending { it.modified }.take(20) }
    LazyColumn(Modifier.fillMaxSize(), state = state) {
        item {
            Text("Welcome back, $name", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(16.dp))
        }
        if (m.cont.isNotEmpty()) item {
            PosterRow("Continue watching", m.cont) { p -> PosterCard(p.item.title, p.item.image, frac(p), false, onRestored) { onCont(p) } }
        }
        if (recentMovies.isNotEmpty()) item {
            PosterRow("Recently added movies", recentMovies) { v -> PosterCard(v.name, v.icon, null, v.id == restoreId, onRestored) { onOpenMovie(v) } }
        }
        if (recentShows.isNotEmpty()) item {
            PosterRow("Recently added shows", recentShows) { s -> PosterCard(s.name, s.cover, null, s.id == restoreId, onRestored) { onOpenShow(s) } }
        }
        if (m.loading && m.vods.isEmpty()) item { Text("Loading movies and shows…", color = Muted, fontSize = 20.sp) }
        val e = m.err
        if (e != null && m.vods.isEmpty()) item { Text("Could not load movies and shows: $e", color = Color(0xFFFF8A80), fontSize = 18.sp) }
    }
}

@Composable
fun MoviesScreen(m: MediaState, state: LazyListState, restoreId: String?, onRestored: () -> Unit, onOpen: (Vod) -> Unit, onCont: (Progress) -> Unit) {
    if (m.loading && m.vods.isEmpty()) {
        Text("Loading movies…", color = Muted, fontSize = 24.sp)
    } else if (m.err != null && m.vods.isEmpty()) {
        Text("Could not load movies: ${m.err}", color = Color(0xFFFF8A80), fontSize = 20.sp)
    } else {
        val byCat = remember(m.vods) { m.vods.groupBy { it.cat } }
        val rows = remember(m.vodCats, byCat) { m.vodCats.mapNotNull { c -> byCat[c.id]?.let { Pair(c.name, it) } } }
        val recent = remember(m.vods) { m.vods.sortedByDescending { it.added }.take(30) }
        val cont = m.cont.filter { it.item.kind == "movie" }
        LazyColumn(Modifier.fillMaxSize(), state = state) {
            if (cont.isNotEmpty()) item {
                PosterRow("Continue watching", cont) { p -> PosterCard(p.item.title, p.item.image, frac(p), false, onRestored) { onCont(p) } }
            }
            item { PosterRow("Recently added", recent) { v -> PosterCard(v.name, v.icon, null, v.id == restoreId, onRestored) { onOpen(v) } } }
            items(rows) { r -> PosterRow(r.first, r.second) { v -> PosterCard(v.name, v.icon, null, v.id == restoreId, onRestored) { onOpen(v) } } }
        }
    }
}

@Composable
fun ShowsScreen(m: MediaState, state: LazyListState, restoreId: String?, onRestored: () -> Unit, onOpen: (Series) -> Unit, onCont: (Progress) -> Unit) {
    if (m.loading && m.series.isEmpty()) {
        Text("Loading shows…", color = Muted, fontSize = 24.sp)
    } else if (m.err != null && m.series.isEmpty()) {
        Text("Could not load shows: ${m.err}", color = Color(0xFFFF8A80), fontSize = 20.sp)
    } else {
        val byCat = remember(m.series) { m.series.groupBy { it.cat } }
        val rows = remember(m.serCats, byCat) { m.serCats.mapNotNull { c -> byCat[c.id]?.let { Pair(c.name, it) } } }
        val recent = remember(m.series) { m.series.sortedByDescending { it.modified }.take(30) }
        val cont = m.cont.filter { it.item.kind == "episode" }
        LazyColumn(Modifier.fillMaxSize(), state = state) {
            if (cont.isNotEmpty()) item {
                PosterRow("Continue watching", cont) { p -> PosterCard(p.item.title, p.item.image, frac(p), false, onRestored) { onCont(p) } }
            }
            item { PosterRow("Recently added", recent) { s -> PosterCard(s.name, s.cover, null, s.id == restoreId, onRestored) { onOpen(s) } } }
            items(rows) { r -> PosterRow(r.first, r.second) { s -> PosterCard(s.name, s.cover, null, s.id == restoreId, onRestored) { onOpen(s) } } }
        }
    }
}

@Composable
fun MovieDetails(v: Vod, progress: Progress?, onPlay: (Long) -> Unit) {
    val fr = remember { FocusRequester() }
    LaunchedEffect(v.id, progress?.pos) {
        delay(150)
        try {
            fr.requestFocus()
        } catch (e: Exception) {
        }
    }
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(260.dp, 390.dp).clip(RoundedCornerShape(18.dp)).background(Raised)) {
            if (v.icon.isNotBlank()) {
                AsyncImage(model = v.icon, contentDescription = v.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Spacer(Modifier.width(48.dp))
        Column {
            Text(v.name, color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis, style = TextStyle(textDirection = TextDirection.Content))
            Spacer(Modifier.height(8.dp))
            Text("Movie", color = Muted, fontSize = 18.sp)
            Spacer(Modifier.height(28.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                if (progress != null) {
                    PrimaryButton("Resume from " + fmt(progress.pos), Modifier.focusRequester(fr)) { onPlay(progress.pos) }
                    PrimaryButton("Start over") { onPlay(0L) }
                } else {
                    PrimaryButton("Play", Modifier.focusRequester(fr)) { onPlay(0L) }
                }
            }
        }
    }
}

@Composable
fun ShowDetails(
    login: Login,
    s: Series,
    profileId: String,
    startSeason: Int?,
    restoreEp: String?,
    progressVersion: Int,
    onRestored: () -> Unit,
    onPlay: (Episode, List<Episode>, Long) -> Unit
) {
    val ctx = LocalContext.current
    var eps by remember(s.id) { mutableStateOf<List<Episode>>(emptyList()) }
    var loading by remember(s.id) { mutableStateOf(true) }
    var err by remember(s.id) { mutableStateOf<String?>(null) }
    var season by remember(s.id) { mutableStateOf(startSeason ?: -1) }
    var picking by remember { mutableStateOf(false) }
    LaunchedEffect(s.id) {
        try {
            eps = withContext(Dispatchers.IO) { Xtream.episodes(login, s.id) }
        } catch (e: Exception) {
            err = e.message ?: "Could not load episodes"
        }
        loading = false
    }
    val seasons = remember(eps) { eps.map { it.season }.distinct().sorted() }
    val cur = if (season in seasons) season else if (seasons.contains(1)) 1 else (seasons.firstOrNull() ?: 1)
    val shown = remember(eps, cur) { eps.filter { it.season == cur } }
    val prog = remember(profileId, progressVersion) {
        ProgressStore.all(ctx, profileId).filter { it.item.kind == "episode" }.associateBy { it.item.id }
    }
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.width(240.dp)) {
            Box(Modifier.size(220.dp, 330.dp).clip(RoundedCornerShape(16.dp)).background(Raised)) {
                if (s.cover.isNotBlank()) {
                    AsyncImage(model = s.cover, contentDescription = s.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(s.name, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, style = TextStyle(textDirection = TextDirection.Content))
            Spacer(Modifier.height(8.dp))
            Text(s.plot, color = Muted, fontSize = 15.sp, maxLines = 6, overflow = TextOverflow.Ellipsis, style = TextStyle(textDirection = TextDirection.Content))
        }
        Spacer(Modifier.width(32.dp))
        Column(Modifier.weight(1f)) {
            val e = err
            if (loading) {
                Text("Loading episodes…", color = Muted, fontSize = 22.sp)
            } else if (e != null) {
                Text("Could not load episodes: $e", color = Color(0xFFFF8A80), fontSize = 20.sp)
            } else {
                PrimaryButton(if (seasons.size > 1) "Season $cur  ▾" else "Season $cur") {
                    if (seasons.size > 1) picking = !picking
                }
                if (picking) {
                    Spacer(Modifier.height(12.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(seasons) { n ->
                            TabPill("Season $n", n == cur) {
                                season = n
                                picking = false
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                LazyColumn(Modifier.fillMaxSize()) {
                    items(shown) { ep ->
                        val pr = prog[ep.id]
                        EpisodeRow(ep, pr, ep.id == restoreEp, onRestored) { onPlay(ep, eps, pr?.pos ?: 0L) }
                    }
                }
            }
        }
    }
}

@Composable
fun EpisodeRow(ep: Episode, p: Progress?, restore: Boolean, onRestored: () -> Unit, onClick: () -> Unit) {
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
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .onFocusChanged { focused = it.isFocused }
            .border(if (focused) 3.dp else 0.dp, Blue, RoundedCornerShape(12.dp))
            .background(Panel)
            .focusRequester(fr)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("E${ep.num}", color = Muted, fontSize = 18.sp, modifier = Modifier.width(64.dp))
            Text(ep.title, color = Color.White, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(textDirection = TextDirection.Content), modifier = Modifier.weight(1f))
            if (p != null) Text(fmt(p.pos), color = Muted, fontSize = 15.sp)
        }
        if (p != null && p.dur > 0) {
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(4.dp).background(Color(0x33FFFFFF))) {
                Box(Modifier.fillMaxWidth(frac(p)).height(4.dp).background(Blue))
            }
        }
    }
}

@Composable
fun VodPlayer(login: Login, profileId: String, item: PlayItem, startPos: Long, onStep: (Int) -> Unit, onEnded: () -> Unit) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val fr = remember { FocusRequester() }
    val endCb by rememberUpdatedState(onEnded)
    var failed by remember { mutableStateOf(false) }
    var showUi by remember { mutableStateOf(true) }
    var uiTick by remember { mutableStateOf(0) }
    var pos by remember { mutableStateOf(0L) }
    var dur by remember { mutableStateOf(0L) }
    var paused by remember { mutableStateOf(false) }
    val exo = remember {
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0")
            .setAllowCrossProtocolRedirects(true)
        ExoPlayer.Builder(ctx).setMediaSourceFactory(DefaultMediaSourceFactory(http)).build()
    }
    fun save() {
        val d = exo.duration
        if (d != C.TIME_UNSET && d > 0) {
            ProgressStore.save(ctx, profileId, Progress(item, exo.currentPosition, d, System.currentTimeMillis()))
        }
    }
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                failed = true
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) endCb()
            }
        }
        exo.addListener(listener)
        onDispose {
            view.keepScreenOn = false
            exo.removeListener(listener)
            exo.release()
        }
    }
    DisposableEffect(item.id) {
        onDispose { save() }
    }
    LaunchedEffect(item.id) {
        failed = false
        exo.setMediaItem(MediaItem.fromUri(Xtream.vodUrl(login, item)))
        exo.prepare()
        if (startPos > 0) exo.seekTo(startPos)
        exo.playWhenReady = true
        uiTick++
        while (true) {
            delay(10000)
            save()
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            pos = exo.currentPosition
            val d = exo.duration
            dur = if (d == C.TIME_UNSET || d < 0) 0L else d
            paused = !exo.playWhenReady
            delay(500)
        }
    }
    LaunchedEffect(uiTick) {
        showUi = true
        delay(3500)
        showUi = false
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
                if (e.type != KeyEventType.KeyDown) {
                    false
                } else {
                    when (e.key) {
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.MediaPlayPause -> {
                            exo.playWhenReady = !exo.playWhenReady
                            uiTick++
                            true
                        }
                        Key.MediaPlay -> {
                            exo.playWhenReady = true
                            uiTick++
                            true
                        }
                        Key.MediaPause -> {
                            exo.playWhenReady = false
                            uiTick++
                            true
                        }
                        Key.DirectionRight, Key.MediaFastForward -> {
                            val target = exo.currentPosition + 10000
                            exo.seekTo(if (dur > 0) target.coerceAtMost(dur) else target)
                            uiTick++
                            true
                        }
                        Key.DirectionLeft, Key.MediaRewind -> {
                            exo.seekTo((exo.currentPosition - 10000).coerceAtLeast(0L))
                            uiTick++
                            true
                        }
                        Key.DirectionUp -> {
                            save()
                            onStep(1)
                            true
                        }
                        Key.DirectionDown -> {
                            save()
                            onStep(-1)
                            true
                        }
                        else -> false
                    }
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
            visible = showUi || paused,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xDD000000))))
                    .padding(horizontal = 48.dp, vertical = 32.dp)
            ) {
                Text(item.title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(textDirection = TextDirection.Content))
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x44FFFFFF))) {
                    Box(Modifier.fillMaxWidth(if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f).height(6.dp).background(Blue))
                }
                Spacer(Modifier.height(10.dp))
                Row {
                    Text(if (paused) "Paused" else "Playing", color = Blue, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Text(fmt(pos) + " / " + fmt(dur), color = Muted, fontSize = 16.sp)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    if (item.kind == "episode") "OK pause or play · Left and Right skip 10 seconds · Up next episode · Down previous episode"
                    else "OK pause or play · Left and Right skip 10 seconds",
                    color = Muted,
                    fontSize = 14.sp
                )
            }
        }
        if (failed) {
            Text("This could not be played. Press Back.", color = Color(0xFFFF8A80), fontSize = 24.sp, modifier = Modifier.align(Alignment.Center))
        }
    }
}
