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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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

class MediaState(
    val vodCats: List<Cat>,
    val vods: List<Vod>,
    val serCats: List<Cat>,
    val series: List<Series>,
    val loading: Boolean,
    val err: String?,
    val cont: List<Progress>,
    val recentChans: List<Chan>,
    val history: List<HistEntry> = emptyList(),
    val becMovie: Pair<String, List<Vod>>? = null,
    val becShow: Pair<String, List<Series>>? = null
)

class RowStates {
    private val map = HashMap<String, LazyListState>()
    fun get(key: String): LazyListState = map.getOrPut(key) { LazyListState() }
}

class Nav(
    val restoreKey: String?,
    val onRestored: () -> Unit,
    val openMovie: (Vod, String) -> Unit,
    val openShow: (Series, String) -> Unit,
    val openCont: (Progress, String) -> Unit,
    val playChan: (Chan, List<Chan>, String) -> Unit,
    val playMovie: (Vod) -> Unit,
    val favs: Favs,
    val toggleFav: (String, String) -> Unit,
    val rows: RowStates,
    val login: Login?,
    val removeCont: (Progress) -> Unit,
    val openCatchup: (Chan, String) -> Unit,
    val openHist: (HistEntry, String) -> Unit,
    val removeHist: (HistEntry) -> Unit,
    val clearHist: () -> Unit,
    val onAmbient: (String) -> Unit = {}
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

fun applyLangs(exo: ExoPlayer, s: AppSettings) {
    var b = exo.trackSelectionParameters.buildUpon()
    if (s.audio.isNotBlank()) b = b.setPreferredAudioLanguage(s.audio)
    if (s.subs == "off") {
        b = b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
    } else if (s.subs.isNotBlank()) {
        b = b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).setPreferredTextLanguage(s.subs)
    }
    exo.trackSelectionParameters = b.build()
}

fun Modifier.okClick(onLong: (() -> Unit)?, onClick: () -> Unit): Modifier = composed {
    var longDone by remember { mutableStateOf(false) }
    val longCb by rememberUpdatedState(onLong)
    val clickCb by rememberUpdatedState(onClick)
    Modifier
        .onPreviewKeyEvent { e ->
            val ok = e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter
            val lc = longCb
            if (!ok || lc == null || e.type != KeyEventType.KeyDown) {
                false
            } else if (e.nativeKeyEvent.repeatCount == 1) {
                longDone = true
                lc()
                true
            } else {
                e.nativeKeyEvent.repeatCount > 1
            }
        }
        .clickable {
            if (longDone) {
                longDone = false
            } else {
                clickCb()
            }
        }
}

@Composable
fun RestoreFocus(active: Boolean, fr: FocusRequester, onDone: () -> Unit) {
    LaunchedEffect(active) {
        if (active) {
            delay(80)
            try {
                fr.requestFocus()
            } catch (e: Exception) {
            }
            onDone()
        }
    }
}

@Composable
fun <T> PosterRow(title: String, key: String, list: List<T>, nav: Nav, card: @Composable (T) -> Unit) {
    Column(Modifier.padding(bottom = 14.dp)) {
        Text(
            title,
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            style = TextStyle(textDirection = TextDirection.Content)
        )
        Spacer(Modifier.height(8.dp))
        LazyRow(
            state = nav.rows.get(key),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp)
        ) {
            items(list) { card(it) }
        }
    }
}

@Composable
fun PosterCard(
    title: String,
    image: String,
    progress: Float?,
    fav: Boolean,
    restore: Boolean,
    onRestored: () -> Unit,
    onLong: (() -> Unit)?,
    onFocusImage: (String) -> Unit = {},
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val fr = remember { FocusRequester() }
    RestoreFocus(restore, fr, onRestored)
    val s = focusScale(focused, 1.08f)
    Column(Modifier.width(96.dp)) {
        Box(
            Modifier
                .size(96.dp, 144.dp)
                .scale(s)
                .clip(RoundedCornerShape(10.dp))
                .background(Raised)
                .border(if (focused) 3.dp else 0.dp, Blue, RoundedCornerShape(10.dp))
                .onFocusChanged {
                    focused = it.isFocused
                    if (it.isFocused && image.isNotBlank()) onFocusImage(image)
                }
                .focusRequester(fr)
                .okClick(onLong, onClick)
        ) {
            if (image.isNotBlank()) {
                AsyncImage(model = image, contentDescription = title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Text(title.take(1), color = Muted, fontSize = 34.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Center))
            }
            if (fav) {
                Text(
                    "\u2605",
                    color = Blue,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .background(Color(0x99000000), CircleShape)
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
            if (progress != null) {
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color(0x66FFFFFF))) {
                    Box(Modifier.fillMaxWidth(progress).height(4.dp).background(Blue))
                }
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            title,
            color = if (focused) Color.White else OnGlassDim,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(textDirection = TextDirection.Content)
        )
    }
}

@Composable
fun MovieCard(v: Vod, row: String, nav: Nav) {
    val key = row + "|" + v.id
    PosterCard(v.name, v.icon, null, nav.favs.movie.contains(v.id), nav.restoreKey == key, nav.onRestored, { nav.toggleFav("movie", v.id) }, nav.onAmbient) {
        nav.openMovie(v, key)
    }
}

@Composable
fun ShowCard(s: Series, row: String, nav: Nav) {
    val key = row + "|" + s.id
    PosterCard(s.name, s.cover, null, nav.favs.show.contains(s.id), nav.restoreKey == key, nav.onRestored, { nav.toggleFav("show", s.id) }, nav.onAmbient) {
        nav.openShow(s, key)
    }
}

@Composable
fun ContCard(pr: Progress, row: String, nav: Nav) {
    val key = row + "|" + pr.item.kind + pr.item.id
    PosterCard(pr.item.title, pr.item.image, frac(pr), false, nav.restoreKey == key, nav.onRestored, { nav.removeCont(pr) }, nav.onAmbient) {
        nav.openCont(pr, key)
    }
}

@Composable
fun ChanCard(c: Chan, list: List<Chan>, row: String, nav: Nav) {
    var focused by remember { mutableStateOf(false) }
    val fr = remember { FocusRequester() }
    val key = row + "|" + c.id
    RestoreFocus(nav.restoreKey == key, fr, nav.onRestored)
    Column(Modifier.width(200.dp)) {
        Box(
            Modifier
                .size(200.dp, 112.dp)
                .scale(focusScale(focused, 1.06f))
                .clip(RoundedCornerShape(12.dp))
                .background(Raised)
                .border(if (focused) 3.dp else 0.dp, Blue, RoundedCornerShape(12.dp))
                .onFocusChanged {
                    focused = it.isFocused
                    if (it.isFocused && c.icon.isNotBlank()) nav.onAmbient(c.icon)
                }
                .focusRequester(fr)
                .okClick({ nav.toggleFav("live", c.id) }) { nav.playChan(c, list, key) },
            contentAlignment = Alignment.Center
        ) {
            if (c.icon.isNotBlank()) {
                AsyncImage(model = c.icon, contentDescription = c.name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(18.dp))
            } else {
                Text(c.name.take(2), color = Muted, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            c.name,
            color = if (focused) Color.White else OnGlassDim,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(textDirection = TextDirection.Content)
        )
    }
}

@Composable
fun Banner(featured: List<Vod>, nav: Nav, cats: List<Cat> = emptyList()) {
    var idx by remember(featured) { mutableStateOf(0) }
    LaunchedEffect(featured) {
        while (featured.size > 1) {
            delay(9000)
            idx = (idx + 1) % featured.size
        }
    }
    val v = featured[idx.coerceIn(0, featured.size - 1)]
    val playFr = remember { FocusRequester() }
    val infoFr = remember { FocusRequester() }
    val favFr = remember { FocusRequester() }
    RestoreFocus(nav.restoreKey == "banner|play", playFr, nav.onRestored)
    RestoreFocus(nav.restoreKey == "banner|info", infoFr, nav.onRestored)
    val catName = cats.firstOrNull { it.id == v.cat }?.name ?: ""
    val isFav = nav.favs.movie.contains(v.id)
    LaunchedEffect(v.id, v.icon) {
        if (v.icon.isNotBlank()) nav.onAmbient(v.icon)
    }
    Column(Modifier.fillMaxWidth().padding(bottom = 26.dp)) {
        Text(
            "New this week",
            color = OnGlassDim,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.5.sp
        )
        Spacer(Modifier.height(10.dp))
        Text(
            v.name,
            color = Color.White,
            fontSize = 44.sp,
            lineHeight = 46.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(textDirection = TextDirection.Content)
        )
        Spacer(Modifier.height(12.dp))
        Text(
            (if (catName.isNotBlank()) catName + "   \u2022   " else "") + "Movie",
            color = OnGlass,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            style = TextStyle(textDirection = TextDirection.Content)
        )
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            HeroPlay("Play", Modifier.focusRequester(playFr)) { nav.playMovie(v) }
            HeroCircle(if (isFav) "\u2605" else "+", Modifier.focusRequester(favFr)) { nav.toggleFav("movie", v.id) }
            HeroCircle("i", Modifier.focusRequester(infoFr)) { nav.openMovie(v, "banner|info") }
        }
    }
}

@Composable
fun HomeFeed(m: MediaState, state: LazyListState, nav: Nav) {
    val recentMovies = remember(m.vods) { m.vods.sortedByDescending { it.added }.take(20) }
    val featured = remember(recentMovies) { recentMovies.filter { it.icon.isNotBlank() }.take(5) }
    val recentAll = remember(m.vods, m.series) {
        val mix = ArrayList<Any>(m.vods.size + m.series.size)
        m.vods.forEach { mix.add(it) }
        m.series.forEach { mix.add(it) }
        fun stampOf(x: Any): Long = when (x) {
            is Vod -> x.added
            is Series -> x.modified
            else -> 0L
        }
        if (mix.any { stampOf(it) > 0L }) {
            mix.sortedByDescending { stampOf(it) }.take(10)
        } else {
            mix.takeLast(10).reversed()
        }
    }
    LazyColumn(Modifier.fillMaxSize(), state = state) {
        if (featured.isNotEmpty()) item { Banner(featured, nav, m.vodCats) }
        if (m.cont.isNotEmpty()) item {
            PosterRow("Continue watching  ·  hold OK to remove", "home:cont", m.cont, nav) { ContCard(it, "home:cont", nav) }
        }
        val bm = m.becMovie
        if (bm != null) item {
            PosterRow("Because you watched " + bm.first, "home:becm", bm.second, nav) { MovieCard(it, "home:becm", nav) }
        }
        val bs = m.becShow
        if (bs != null) item {
            PosterRow("Because you watched " + bs.first, "home:becs", bs.second, nav) { ShowCard(it, "home:becs", nav) }
        }
        if (m.recentChans.isNotEmpty()) item {
            PosterRow("Last watched channels", "home:ch", m.recentChans, nav) { ChanCard(it, m.recentChans, "home:ch", nav) }
        }
        if (recentAll.isNotEmpty()) item {
            PosterRow("Recently added", "home:recent", recentAll, nav) { one ->
                when (one) {
                    is Vod -> MovieCard(one, "home:recent", nav)
                    is Series -> ShowCard(one, "home:recent", nav)
                    else -> Unit
                }
            }
        }
        if (m.loading && m.vods.isEmpty()) item { Text("Loading movies and shows…", color = Muted, fontSize = 20.sp) }
        val e = m.err
        if (e != null && m.vods.isEmpty()) item { Text("Could not load movies and shows: $e", color = Color(0xFFFF8A80), fontSize = 18.sp) }
    }
}

@Composable
fun ScreenHeader(title: String, count: Int, grid: Boolean, onGrid: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
        Text("   " + count, color = Muted, fontSize = 13.sp)
        Spacer(Modifier.weight(1f))
        GlassBar {
            TabPill("Rows", !grid) { onGrid(false) }
            TabPill("Grid", grid) { onGrid(true) }
        }
    }
}

@Composable
fun <T> CategoryChips(cats: List<Cat>, sel: String, onSel: (String) -> Unit, labelOf: (Cat) -> String) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 8.dp)
    ) {
        item { TabPill("★ Favorites", sel == FAV) { onSel(FAV) } }
        item { TabPill("All", sel == "") { onSel("") } }
        items(cats) { c -> TabPill(labelOf(c), sel == c.id) { onSel(c.id) } }
    }
}

@Composable
fun MoviesScreen(
    m: MediaState,
    state: LazyListState,
    nav: Nav,
    grid: Boolean,
    onGrid: (Boolean) -> Unit
) {
    if (m.loading && m.vods.isEmpty()) {
        Text("Loading movies…", color = Muted, fontSize = 24.sp)
    } else if (m.err != null && m.vods.isEmpty()) {
        Text("Could not load movies: ${m.err}", color = Color(0xFFFF8A80), fontSize = 20.sp)
    } else {
        val byCat = remember(m.vods) { m.vods.groupBy { it.cat } }
        val rows = remember(m.vodCats, byCat) { m.vodCats.mapNotNull { c -> byCat[c.id]?.let { Pair(c, it) } } }
        val recent = remember(m.vods) { m.vods.sortedByDescending { it.added }.take(30) }
        val favSet = nav.favs.movie
        val favList = remember(m.vods, favSet) { m.vods.filter { favSet.contains(it.id) } }
        val cont = m.cont.filter { it.item.kind == "movie" }
        Column(Modifier.fillMaxSize()) {
            ScreenHeader("Movies", m.vods.size, grid, onGrid)
            if (grid) {
                MovieGrid(m.vods, m.vodCats, favSet, nav)
            } else {
                LazyColumn(Modifier.fillMaxSize(), state = state) {
                    if (favList.isNotEmpty()) {
                        item { PosterRow("My favorites", "movies:fav", favList, nav) { MovieCard(it, "movies:fav", nav) } }
                    } else {
                        item { Hint("Tip: hold OK on any movie to add it to My favorites.") }
                    }
                    if (cont.isNotEmpty()) item {
                        PosterRow("Continue watching  ·  hold OK to remove", "movies:cont", cont, nav) { ContCard(it, "movies:cont", nav) }
                    }
                    val bm = m.becMovie
                    if (bm != null) item {
                        PosterRow("Because you watched " + bm.first, "movies:bec", bm.second, nav) { MovieCard(it, "movies:bec", nav) }
                    }
                    item { PosterRow("Recently added", "movies:recent", recent, nav) { MovieCard(it, "movies:recent", nav) } }
                    items(rows) { r ->
                        val key = "movies:" + r.first.id
                        PosterRow(r.first.name, key, r.second, nav) { MovieCard(it, key, nav) }
                    }
                }
            }
        }
    }
}

@Composable
fun MovieGrid(vods: List<Vod>, cats: List<Cat>, favs: Set<String>, nav: Nav) {
    var sel by remember { mutableStateOf("") }
    val shown = remember(vods, sel, favs) {
        when (sel) {
            "" -> vods
            FAV -> vods.filter { favs.contains(it.id) }
            else -> vods.filter { it.cat == sel }
        }
    }
    val gs = rememberLazyGridState()
    Column(Modifier.fillMaxSize()) {
        CategoryChips(cats, sel, { sel = it }) { it.name }
        if (shown.isEmpty()) {
            Text("Nothing here yet.", color = Muted, fontSize = 18.sp)
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(7),
                state = gs,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 30.dp)
            ) {
                items(shown, key = { it.id }) { v -> MovieCard(v, "movies:grid", nav) }
            }
        }
    }
}

@Composable
fun ShowsScreen(
    m: MediaState,
    state: LazyListState,
    nav: Nav,
    grid: Boolean,
    onGrid: (Boolean) -> Unit
) {
    if (m.loading && m.series.isEmpty()) {
        Text("Loading shows…", color = Muted, fontSize = 24.sp)
    } else if (m.err != null && m.series.isEmpty()) {
        Text("Could not load shows: ${m.err}", color = Color(0xFFFF8A80), fontSize = 20.sp)
    } else {
        val byCat = remember(m.series) { m.series.groupBy { it.cat } }
        val rows = remember(m.serCats, byCat) { m.serCats.mapNotNull { c -> byCat[c.id]?.let { Pair(c, it) } } }
        val recent = remember(m.series) { m.series.sortedByDescending { it.modified }.take(30) }
        val favSet = nav.favs.show
        val favList = remember(m.series, favSet) { m.series.filter { favSet.contains(it.id) } }
        val cont = m.cont.filter { it.item.kind == "episode" }
        Column(Modifier.fillMaxSize()) {
            ScreenHeader("Shows", m.series.size, grid, onGrid)
            if (grid) {
                ShowGrid(m.series, m.serCats, favSet, nav)
            } else {
                LazyColumn(Modifier.fillMaxSize(), state = state) {
                    if (favList.isNotEmpty()) {
                        item { PosterRow("My favorites", "shows:fav", favList, nav) { ShowCard(it, "shows:fav", nav) } }
                    } else {
                        item { Hint("Tip: hold OK on any show to add it to My favorites.") }
                    }
                    if (cont.isNotEmpty()) item {
                        PosterRow("Continue watching  ·  hold OK to remove", "shows:cont", cont, nav) { ContCard(it, "shows:cont", nav) }
                    }
                    val bs = m.becShow
                    if (bs != null) item {
                        PosterRow("Because you watched " + bs.first, "shows:bec", bs.second, nav) { ShowCard(it, "shows:bec", nav) }
                    }
                    item { PosterRow("Recently added", "shows:recent", recent, nav) { ShowCard(it, "shows:recent", nav) } }
                    items(rows) { r ->
                        val key = "shows:" + r.first.id
                        PosterRow(r.first.name, key, r.second, nav) { ShowCard(it, key, nav) }
                    }
                }
            }
        }
    }
}

@Composable
fun ShowGrid(series: List<Series>, cats: List<Cat>, favs: Set<String>, nav: Nav) {
    var sel by remember { mutableStateOf("") }
    val shown = remember(series, sel, favs) {
        when (sel) {
            "" -> series
            FAV -> series.filter { favs.contains(it.id) }
            else -> series.filter { it.cat == sel }
        }
    }
    val gs = rememberLazyGridState()
    Column(Modifier.fillMaxSize()) {
        CategoryChips(cats, sel, { sel = it }) { it.name }
        if (shown.isEmpty()) {
            Text("Nothing here yet.", color = Muted, fontSize = 18.sp)
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(7),
                state = gs,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 30.dp)
            ) {
                items(shown, key = { it.id }) { v -> ShowCard(v, "shows:grid", nav) }
            }
        }
    }
}

@Composable
fun Hint(text: String) {
    Text(text, color = Muted, fontSize = 16.sp, modifier = Modifier.padding(bottom = 14.dp))
}

@Composable
fun SearchScreen(
    kind: String,
    query: String,
    onQuery: (String) -> Unit,
    chans: List<Chan>,
    vods: List<Vod>,
    series: List<Series>,
    nav: Nav,
    listState: LazyListState,
    gridState: LazyGridState
) {
    val fr = remember { FocusRequester() }
    val kb = LocalSoftwareKeyboardController.current
    val fm = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (query.isEmpty()) {
            delay(150)
            try {
                fr.requestFocus()
            } catch (e: Exception) {
            }
        }
    }
    val q = query.trim().lowercase()
    val title = when (kind) {
        "live" -> "Search channels"
        "show" -> "Search shows"
        else -> "Search movies"
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Text(title, color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(12.dp))
        BasicTextField(
            value = query,
            onValueChange = onQuery,
            singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = 24.sp, textDirection = TextDirection.Content),
            cursorBrush = SolidColor(Blue),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                kb?.hide()
                fm.moveFocus(FocusDirection.Down)
            }),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(fr)
                .onFocusChanged { focused = it.isFocused }
                .border(if (focused) 3.dp else 1.dp, if (focused) Blue else Muted, RoundedCornerShape(14.dp))
                .background(Panel, RoundedCornerShape(14.dp))
                .padding(16.dp),
            decorationBox = { inner ->
                Box {
                    if (query.isEmpty()) Text("Type a name…", color = Muted, fontSize = 24.sp)
                    inner()
                }
            }
        )
        Spacer(Modifier.height(16.dp))
        if (q.isEmpty()) {
            Text("Results show up as you type. Press Back to leave search.", color = Muted, fontSize = 18.sp)
        } else if (kind == "live") {
            val res = remember(q, chans) { chans.filter { it.name.lowercase().contains(q) }.take(200) }
            if (res.isEmpty()) {
                Text("No channels match “$query”.", color = Muted, fontSize = 20.sp)
            } else {
                LazyColumn(Modifier.fillMaxSize(), state = listState) {
                    items(res) { c ->
                        val key = "slive|" + c.id
                        ChanRow(
                            c, nav.favs.live.contains(c.id), nav.restoreKey == key, nav.onRestored, { nav.toggleFav("live", c.id) }, nav.login,
                            if (c.archive > 0) ({ nav.openCatchup(c, key) }) else null
                        ) {
                            nav.playChan(c, res, key)
                        }
                    }
                }
            }
        } else if (kind == "show") {
            val res = remember(q, series) { series.filter { it.name.lowercase().contains(q) }.take(200) }
            if (res.isEmpty()) {
                Text("No shows match “$query”.", color = Muted, fontSize = 20.sp)
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(160.dp),
                    state = gridState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    items(res) { s -> ShowCard(s, "search", nav) }
                }
            }
        } else {
            val res = remember(q, vods) { vods.filter { it.name.lowercase().contains(q) }.take(200) }
            if (res.isEmpty()) {
                Text("No movies match “$query”.", color = Muted, fontSize = 20.sp)
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(160.dp),
                    state = gridState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    items(res) { v -> MovieCard(v, "search", nav) }
                }
            }
        }
    }
}

fun openTrailer(ctx: android.content.Context, id: String): Boolean {
    val tries = listOf("vnd.youtube:" + id, "https://www.youtube.com/watch?v=" + id)
    for (u in tries) {
        try {
            val i = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(u))
            i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(i)
            return true
        } catch (e: Exception) {
        }
    }
    return false
}

@Composable
fun InfoBlock(info: Info?, kindLabel: String, plotFallback: String, plotLines: Int) {
    val facts = if (info == null) listOf(kindLabel) else listOf(
        kindLabel,
        info.year,
        info.duration,
        info.genre,
        if (info.rating.isNotEmpty()) "★ " + info.rating else ""
    ).filter { it.isNotBlank() }
    Text(facts.joinToString("   ·   "), color = Muted, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    val plot = info?.plot?.ifBlank { plotFallback } ?: plotFallback
    if (plot.isNotBlank()) {
        Spacer(Modifier.height(12.dp))
        Text(plot, color = Color.White, fontSize = 17.sp, maxLines = plotLines, overflow = TextOverflow.Ellipsis, style = TextStyle(textDirection = TextDirection.Content))
    }
    if (info != null && info.cast.isNotBlank()) {
        Spacer(Modifier.height(10.dp))
        Text("Cast: " + info.cast, color = Muted, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, style = TextStyle(textDirection = TextDirection.Content))
    }
    if (info != null && info.director.isNotBlank()) {
        Spacer(Modifier.height(4.dp))
        Text("Director: " + info.director, color = Muted, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(textDirection = TextDirection.Content))
    }
}

@Composable
fun MovieDetails(login: Login, v: Vod, progress: Progress?, fav: Boolean, onFav: () -> Unit, onPlay: (Long) -> Unit) {
    val ctx = LocalContext.current
    val fr = remember { FocusRequester() }
    var info by remember(v.id) { mutableStateOf<Info?>(null) }
    var trailerMsg by remember(v.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(v.id) {
        info = try {
            withContext(Dispatchers.IO) { Xtream.vodInfo(login, v.id) }
        } catch (e: Exception) {
            Info()
        }
    }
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
            Text(
                v.name,
                color = Color.White,
                fontSize = 40.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(textDirection = TextDirection.Content)
            )
            Spacer(Modifier.height(8.dp))
            InfoBlock(info, "Movie", "", 4)
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                if (progress != null) {
                    PrimaryButton("Resume from " + fmt(progress.pos), Modifier.focusRequester(fr)) { onPlay(progress.pos) }
                    PrimaryButton("Start over") { onPlay(0L) }
                } else {
                    PrimaryButton("Play", Modifier.focusRequester(fr)) { onPlay(0L) }
                }
                val t = info?.trailer ?: ""
                if (t.isNotEmpty()) {
                    PrimaryButton("▶ Trailer") {
                        if (!openTrailer(ctx, t)) trailerMsg = "YouTube isn't installed on this TV."
                    }
                }
                PrimaryButton(if (fav) "★ In favorites" else "Add to favorites") { onFav() }
            }
            val tm = trailerMsg
            if (tm != null) {
                Spacer(Modifier.height(10.dp))
                Text(tm, color = Color(0xFFFF8A80), fontSize = 16.sp)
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
    fav: Boolean,
    onFav: () -> Unit,
    onRestored: () -> Unit,
    onPlay: (Episode, List<Episode>, Long) -> Unit
) {
    val ctx = LocalContext.current
    var eps by remember(s.id) { mutableStateOf<List<Episode>>(emptyList()) }
    var loading by remember(s.id) { mutableStateOf(true) }
    var err by remember(s.id) { mutableStateOf<String?>(null) }
    var season by remember(s.id) { mutableStateOf(startSeason ?: -1) }
    var picking by remember { mutableStateOf(false) }
    var info by remember(s.id) { mutableStateOf<Info?>(null) }
    var trailerMsg by remember(s.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(s.id) {
        try {
            val all = withContext(Dispatchers.IO) { Xtream.seriesAll(login, s.id) }
            info = all.first
            eps = all.second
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
            Text(
                s.name,
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(textDirection = TextDirection.Content)
            )
            Spacer(Modifier.height(8.dp))
            val inf = info
            val facts = if (inf == null) emptyList() else listOf(inf.year, inf.genre, if (inf.rating.isNotEmpty()) "★ " + inf.rating else "").filter { it.isNotBlank() }
            if (facts.isNotEmpty()) {
                Text(facts.joinToString("  ·  "), color = Muted, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(6.dp))
            }
            Text(inf?.plot?.ifBlank { s.plot } ?: s.plot, color = Muted, fontSize = 15.sp, maxLines = 6, overflow = TextOverflow.Ellipsis, style = TextStyle(textDirection = TextDirection.Content))
            if (inf != null && inf.cast.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text("Cast: " + inf.cast, color = Muted, fontSize = 14.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, style = TextStyle(textDirection = TextDirection.Content))
            }
        }
        Spacer(Modifier.width(32.dp))
        Column(Modifier.weight(1f)) {
            val e = err
            if (loading) {
                Text("Loading episodes…", color = Muted, fontSize = 22.sp)
            } else if (e != null) {
                Text("Could not load episodes: $e", color = Color(0xFFFF8A80), fontSize = 20.sp)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    PrimaryButton(if (seasons.size > 1) "Season $cur  ▾" else "Season $cur") {
                        if (seasons.size > 1) picking = !picking
                    }
                    val t = info?.trailer ?: ""
                    if (t.isNotEmpty()) {
                        PrimaryButton("▶ Trailer") {
                            if (!openTrailer(ctx, t)) trailerMsg = "YouTube isn't installed on this TV."
                        }
                    }
                    PrimaryButton(if (fav) "★ In favorites" else "Add to favorites") { onFav() }
                }
                val tm = trailerMsg
                if (tm != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(tm, color = Color(0xFFFF8A80), fontSize = 16.sp)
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
                        EpisodeRow(ep, pr, ep.id == restoreEp, onRestored, s.cover) { onPlay(ep, eps, pr?.pos ?: 0L) }
                    }
                }
            }
        }
    }
}

@Composable
fun EpisodeRow(
    ep: Episode,
    p: Progress?,
    restore: Boolean,
    onRestored: () -> Unit,
    cover: String = "",
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val fr = remember { FocusRequester() }
    RestoreFocus(restore, fr, onRestored)
    val sc = focusScale(focused, 1.02f)
    val img = ep.image.ifBlank { cover }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
            .scale(sc)
            .clip(RoundedCornerShape(16.dp))
            .onFocusChanged { focused = it.isFocused }
            .border(
                if (focused) 2.dp else 1.dp,
                if (focused) Blue else Color(0x1AFFFFFF),
                RoundedCornerShape(16.dp)
            )
            .background(if (focused) GlassFill else Panel)
            .focusRequester(fr)
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(200.dp, 116.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(Raised)
        ) {
            if (img.isNotBlank()) {
                AsyncImage(
                    model = img,
                    contentDescription = ep.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    ep.title.take(1),
                    color = Muted,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
            Text(
                "E${ep.num}",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .background(Color(0xCC101014), RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            )
        }
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(
                ep.title,
                color = Color.White,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(textDirection = TextDirection.Content)
            )
            Spacer(Modifier.height(5.dp))
            Text(
                "Season " + ep.season + "  ·  Episode " + ep.num + (if (p != null) "  ·  " + fmt(p.pos) else ""),
                color = Muted,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (p != null && p.dur > 0) {
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier
                        .fillMaxWidth(0.75f)
                        .height(4.dp)
                        .background(Color(0x33FFFFFF), RoundedCornerShape(2.dp))
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(frac(p))
                            .height(4.dp)
                            .background(Blue, RoundedCornerShape(2.dp))
                    )
                }
            }
        }
    }
}

class TrackChoice(val label: String, val group: Tracks.Group?)

fun trackLabel(g: Tracks.Group, fallback: String): String {
    val f = g.getTrackFormat(0)
    val label = f.label
    if (!label.isNullOrBlank()) return label
    val lang = f.language
    if (lang != null && lang != "und") {
        val name = Locale.forLanguageTag(lang).displayLanguage
        if (name.isNotBlank()) return name
    }
    return fallback
}

fun audioChoices(t: Tracks): List<TrackChoice> =
    t.groups.filter { it.type == C.TRACK_TYPE_AUDIO }.mapIndexed { i, g -> TrackChoice(trackLabel(g, "Audio " + (i + 1)), g) }

fun textChoices(t: Tracks): List<TrackChoice> =
    listOf(TrackChoice("Off", null)) +
        t.groups.filter { it.type == C.TRACK_TYPE_TEXT }.mapIndexed { i, g -> TrackChoice(trackLabel(g, "Subtitles " + (i + 1)), g) }

fun pickTrack(exo: ExoPlayer, type: Int, g: Tracks.Group?) {
    val b = exo.trackSelectionParameters.buildUpon()
    if (g == null) {
        b.setTrackTypeDisabled(type, true)
    } else {
        b.setTrackTypeDisabled(type, false)
        b.setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, 0))
    }
    exo.trackSelectionParameters = b.build()
}

fun pictureName(i: Int): String = when (i) {
    1 -> "Fill"
    2 -> "Zoom"
    else -> "Fit"
}

fun resizeModeOf(i: Int): Int = when (i) {
    1 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
    2 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
}

fun isOkKey(k: Key): Boolean = k == Key.DirectionCenter || k == Key.Enter || k == Key.NumPadEnter

fun isMenuKey(k: Key): Boolean =
    k == Key(android.view.KeyEvent.KEYCODE_MENU) || k == Key(android.view.KeyEvent.KEYCODE_SETTINGS)

@Composable
fun OptionRow(label: String, value: String, modifier: Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .onFocusChanged { focused = it.isFocused }
            .background(if (focused) Blue else Raised)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = if (focused) Ink else Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        if (value.isNotEmpty()) {
            Text(value, color = if (focused) Ink else Muted, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun PlayerOptions(
    exo: ExoPlayer,
    tracks: Tracks,
    picture: Int,
    onPicture: (Int) -> Unit,
    sleepLabel: String,
    onSleep: () -> Unit,
    onClose: () -> Unit,
    fromHold: Boolean,
    modifier: Modifier,
    onMulti: (() -> Unit)? = null
) {
    val fr = remember { FocusRequester() }
    val armed = remember { booleanArrayOf(!fromHold) }
    LaunchedEffect(Unit) {
        delay(60)
        try {
            fr.requestFocus()
        } catch (e: Exception) {
        }
    }
    val audio = remember(tracks) { audioChoices(tracks) }
    val text = remember(tracks) { textChoices(tracks) }
    val ai = audio.indexOfFirst { it.group?.isSelected == true }.coerceAtLeast(0)
    val tiRaw = text.indexOfFirst { it.group?.isSelected == true }
    val ti = if (tiRaw < 0) 0 else tiRaw
    Column(
        modifier
            .width(440.dp)
            .onPreviewKeyEvent { e ->
                if (!armed[0] && isOkKey(e.key)) {
                    if (e.type == KeyEventType.KeyUp) armed[0] = true
                    true
                } else {
                    armed[0] = true
                    false
                }
            }
            .background(Color(0xE6101218), RoundedCornerShape(18.dp))
            .padding(20.dp)
    ) {
        Text("Options", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        OptionRow("Audio", if (audio.isEmpty()) "Default" else audio[ai].label, Modifier.focusRequester(fr)) {
            if (audio.size > 1) pickTrack(exo, C.TRACK_TYPE_AUDIO, audio[(ai + 1) % audio.size].group)
        }
        OptionRow("Subtitles", if (text.size == 1) "None available" else text[ti].label, Modifier) {
            if (text.size > 1) pickTrack(exo, C.TRACK_TYPE_TEXT, text[(ti + 1) % text.size].group)
        }
        OptionRow("Picture size", pictureName(picture), Modifier) { onPicture((picture + 1) % 3) }
        OptionRow("Sleep timer", sleepLabel, Modifier) { onSleep() }
        if (onMulti != null) OptionRow("Multi-view", "Up to 4 channels", Modifier) { onMulti() }
        OptionRow("Close", "", Modifier) { onClose() }
        Spacer(Modifier.height(6.dp))
        Text("Press OK on a row to change it.", color = Muted, fontSize = 14.sp)
    }
}

@Composable
fun VodPlayer(
    login: Login,
    profileId: String,
    item: PlayItem,
    startPos: Long,
    settings: AppSettings,
    sleepLabel: String,
    onSleep: () -> Unit,
    onStep: (Int) -> Unit,
    onEnded: () -> Unit
) {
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
    fun save() {
        if (item.kind == "catchup") return
        val d = exo.duration
        if (d != C.TIME_UNSET && d > 0) {
            ProgressStore.save(ctx, profileId, Progress(item, exo.currentPosition, d, System.currentTimeMillis()))
        }
    }
    BackHandler(enabled = options) { options = false }
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                failed = true
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) endCb()
            }

            override fun onTracksChanged(t: Tracks) {
                tracks = t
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
                            exo.playWhenReady = !exo.playWhenReady
                            uiTick++
                        }
                        okLong[0] = false
                    }
                    true
                } else if (e.type != KeyEventType.KeyDown) {
                    false
                } else if (isMenuKey(e.key)) {
                    options = true
                    true
                } else {
                    when (e.key) {
                        Key.MediaPlayPause -> {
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
            update = { it.resizeMode = resizeModeOf(picture) },
            modifier = Modifier.fillMaxSize()
        )
        AnimatedVisibility(
            visible = (showUi || paused) && !options,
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
                Text(
                    item.title,
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(textDirection = TextDirection.Content)
                )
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
                    if (item.kind == "episode") "OK pause · Hold OK for options · Left/Right skip 10s · Up next episode · Down previous"
                    else "OK pause · Hold OK for options · Left/Right skip 10s",
                    color = Muted,
                    fontSize = 14.sp
                )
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
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 40.dp)
            )
        }
        if (failed) {
            Text("This could not be played. Press Back.", color = Color(0xFFFF8A80), fontSize = 24.sp, modifier = Modifier.align(Alignment.Center))
        }
    }
}

@Composable
fun CatchupScreen(
    login: Login,
    chan: Chan,
    restoreKey: String?,
    onRestored: () -> Unit,
    state: LazyListState,
    onPlay: (ArchiveItem) -> Unit
) {
    var shows by remember(chan.id) { mutableStateOf<List<ArchiveItem>>(emptyList()) }
    var loading by remember(chan.id) { mutableStateOf(true) }
    var err by remember(chan.id) { mutableStateOf<String?>(null) }
    val firstFr = remember { FocusRequester() }
    LaunchedEffect(chan.id) {
        try {
            shows = withContext(Dispatchers.IO) { Xtream.archive(login, chan.id) }
        } catch (e: Exception) {
            err = e.message ?: "Could not load catch-up"
        }
        loading = false
    }
    LaunchedEffect(shows) {
        if (shows.isNotEmpty() && restoreKey == null) {
            state.scrollToItem(0)
            delay(120)
            try {
                firstFr.requestFocus()
            } catch (e: Exception) {
            }
        }
    }
    val dayFmt = remember { SimpleDateFormat("EEE d MMM", Locale.getDefault()) }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Text(
            "Catch-up · " + chan.name,
            color = Color.White,
            fontSize = 32.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(textDirection = TextDirection.Content)
        )
        Spacer(Modifier.height(6.dp))
        Text("Shows from the last ${chan.archive} days. Press OK to watch, Back to return.", color = Muted, fontSize = 17.sp)
        Spacer(Modifier.height(16.dp))
        val e = err
        if (loading) {
            Text("Loading past shows…", color = Muted, fontSize = 22.sp)
        } else if (e != null) {
            Text("Could not load catch-up: $e", color = Color(0xFFFF8A80), fontSize = 20.sp)
        } else if (shows.isEmpty()) {
            Text("No catch-up shows are available for this channel right now.", color = Muted, fontSize = 20.sp)
        } else {
            LazyColumn(Modifier.fillMaxSize(), state = state) {
                items(shows) { a ->
                    val key = "cu|" + a.start
                    val first = a === shows.first()
                    ArchiveRow(
                        dayFmt.format(Date(a.start * 1000)) + "  ·  " + timeFmt.format(Date(a.start * 1000)) + "–" + timeFmt.format(Date(a.end * 1000)),
                        a.title,
                        restoreKey == key,
                        onRestored,
                        if (first) Modifier.focusRequester(firstFr) else Modifier
                    ) { onPlay(a) }
                }
            }
        }
    }
}

@Composable
fun ArchiveRow(time: String, title: String, restore: Boolean, onRestored: () -> Unit, modifier: Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val fr = remember { FocusRequester() }
    RestoreFocus(restore, fr, onRestored)
    Row(
        modifier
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
        Text(time, color = Muted, fontSize = 16.sp, modifier = Modifier.width(250.dp))
        Text(
            title,
            color = Color.White,
            fontSize = 20.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(textDirection = TextDirection.Content),
            modifier = Modifier.weight(1f)
        )
    }
}
