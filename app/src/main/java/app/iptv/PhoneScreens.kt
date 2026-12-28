package app.iptv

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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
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

@Composable
fun PhoneChips(labels: List<Pair<String, String>>, sel: String, onSel: (String) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(labels) { pair: Pair<String, String> ->
            val id = pair.first
            val name = pair.second
            val on = id == sel
            Box(
                Modifier.height(32.dp).clip(RoundedCornerShape(16.dp))
                    .background(if (on) Color(0x293D8BFF) else Panel)
                    .border(1.dp, if (on) Color(0x8C3D8BFF) else Color.Transparent, RoundedCornerShape(16.dp))
                    .clickable { onSel(id) }.padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(name, color = if (on) Color.White else Muted, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun PhoneGridPoster(name: String, image: String, fav: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.675f).clip(RoundedCornerShape(12.dp)).background(Panel)) {
            AsyncImage(model = image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            if (fav) {
                Text(
                    "★", color = Blue, fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.TopEnd).padding(5.dp).clip(CircleShape)
                        .background(Color(0xB0000000)).padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(name, color = OnGlass, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun PhoneGrid(rows: List<List<Vod>>, favs: Set<String>, onClick: (Vod) -> Unit) {
    Column(Modifier.padding(horizontal = 18.dp)) {
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { v ->
                    Box(Modifier.weight(1f)) {
                        PhoneGridPoster(v.name, v.icon, v.id in favs) { onClick(v) }
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun PhoneShowGrid(rows: List<List<Series>>, favs: Set<String>, onClick: (Series) -> Unit) {
    Column(Modifier.padding(horizontal = 18.dp)) {
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { s ->
                    Box(Modifier.weight(1f)) {
                        PhoneGridPoster(s.name, s.cover, s.id in favs) { onClick(s) }
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun PhoneLive(data: PhoneData, nav: PhoneNav) {
    val cats = allowedCats(data.liveCats, data.settings, data.profile.kids, "live")
    var sel by remember { mutableStateOf("all") }
    var q by remember { mutableStateOf("") }
    val allowed = if (cats.isEmpty()) data.chans else data.chans.filter { c -> cats.any { it.id == c.cat } }
    val list = allowed
        .filter { sel == "all" || it.cat == sel }
        .filter { q.isBlank() || it.name.contains(q, true) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item { PhoneTopBar(cats.size.toString() + " categories") }
        item {
            PhoneSearchPill("Search " + allowed.size + " channels") { }
        }
        item {
            Spacer(Modifier.height(10.dp))
            PhoneChips(listOf("all" to "All") + cats.map { it.id to it.name }, sel) { sel = it }
            Spacer(Modifier.height(6.dp))
        }
        items(list) { c -> PhoneChannelRow(c, onPlay = { nav.playChan(c) }, onInfo = { nav.openChannel(c) }) }
        if (data.loading) {
            item {
                Row(Modifier.fillMaxWidth().padding(30.dp), horizontalArrangement = Arrangement.Center) {
                    CircularProgressIndicator(color = Blue, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}

@Composable
fun PhoneChannelRow(c: Chan, onPlay: () -> Unit, onInfo: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onPlay).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(width = 58.dp, height = 38.dp).clip(RoundedCornerShape(8.dp)).background(Panel),
            contentAlignment = Alignment.Center
        ) {
            if (c.icon.isNotBlank()) {
                AsyncImage(model = c.icon, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(5.dp))
            } else {
                Text(c.name.take(2).uppercase(), color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(c.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Channel " + c.num + (if (c.archive == 1) " · catch-up" else ""), color = Muted, fontSize = 11.sp)
        }
        Text("i", color = Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.clip(CircleShape).clickable(onClick = onInfo).padding(horizontal = 12.dp, vertical = 8.dp))
    }
}

@Composable
fun PhoneMovies(data: PhoneData, nav: PhoneNav) {
    val cats = allowedCats(data.vodCats, data.settings, data.profile.kids, "movie")
    var sel by remember { mutableStateOf("all") }
    var q by remember { mutableStateOf("") }
    val allowed = if (cats.isEmpty()) data.vods else data.vods.filter { v -> cats.any { it.id == v.cat } }
    val list = allowed
        .filter { sel == "all" || it.cat == sel }
        .filter { q.isBlank() || it.name.contains(q, true) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item { PhoneTopBar(allowed.size.toString() + " films") }
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(42.dp).clip(RoundedCornerShape(21.dp))
                    .background(GlassFill).border(1.dp, GlassLine, RoundedCornerShape(21.dp)).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
                    value = q, onValueChange = { q = it }, singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(Blue),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { }),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        if (q.isEmpty()) Text("Search films", color = Muted, fontSize = 14.sp)
                        inner()
                    }
                )
            }
            Spacer(Modifier.height(12.dp))
            PhoneChips(listOf("all" to "All") + cats.map { it.id to it.name }, sel) { sel = it }
            Spacer(Modifier.height(4.dp))
        }
        item { PhoneGrid(list.chunked(3), nav.favs.movie) { nav.openMovie(it) } }
        if (data.loading) {
            item {
                Row(Modifier.fillMaxWidth().padding(30.dp), horizontalArrangement = Arrangement.Center) {
                    CircularProgressIndicator(color = Blue, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}

@Composable
fun PhoneShows(data: PhoneData, nav: PhoneNav) {
    val cats = allowedCats(data.serCats, data.settings, data.profile.kids, "show")
    var sel by remember { mutableStateOf("all") }
    var q by remember { mutableStateOf("") }
    val allowed = if (cats.isEmpty()) data.series else data.series.filter { s -> cats.any { it.id == s.cat } }
    val list = allowed
        .filter { sel == "all" || it.cat == sel }
        .filter { q.isBlank() || it.name.contains(q, true) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item { PhoneTopBar(allowed.size.toString() + " shows") }
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(42.dp).clip(RoundedCornerShape(21.dp))
                    .background(GlassFill).border(1.dp, GlassLine, RoundedCornerShape(21.dp)).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
                    value = q, onValueChange = { q = it }, singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(Blue),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        if (q.isEmpty()) Text("Search shows", color = Muted, fontSize = 14.sp)
                        inner()
                    }
                )
            }
            Spacer(Modifier.height(12.dp))
            PhoneChips(listOf("all" to "All") + cats.map { it.id to it.name }, sel) { sel = it }
            Spacer(Modifier.height(4.dp))
        }
        item { PhoneShowGrid(list.chunked(3), nav.favs.show) { nav.openShow(it) } }
        if (data.loading) {
            item {
                Row(Modifier.fillMaxWidth().padding(30.dp), horizontalArrangement = Arrangement.Center) {
                    CircularProgressIndicator(color = Blue, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}

@Composable
fun PhoneSearch(data: PhoneData, nav: PhoneNav, onClose: () -> Unit) {
    var q by remember { mutableStateOf("") }
    val liveHits = if (q.length < 2) emptyList() else data.chans.filter { it.name.contains(q, true) }.take(12)
    val movieHits = if (q.length < 2) emptyList() else data.vods.filter { it.name.contains(q, true) }.take(24)
    val showHits = if (q.length < 2) emptyList() else data.series.filter { it.name.contains(q, true) }.take(24)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(22.dp))
                        .background(GlassFill).border(1.dp, GlassLine, RoundedCornerShape(22.dp)).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicTextField(
                        value = q, onValueChange = { q = it }, singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(Blue),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { }),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            if (q.isEmpty()) Text("Search everything", color = Muted, fontSize = 15.sp)
                            inner()
                        }
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text("Cancel", color = Muted, fontSize = 14.sp, modifier = Modifier.clickable(onClick = onClose).padding(8.dp))
            }
        }
        if (q.length < 2) {
            item { Text("Type at least two letters.", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(18.dp)) }
        }
        if (liveHits.isNotEmpty()) {
            item { PhoneRowTitle("Live TV") }
            items(liveHits) { c -> PhoneChannelRow(c, onPlay = { nav.playChan(c) }, onInfo = { nav.openChannel(c) }) }
        }
        if (movieHits.isNotEmpty()) {
            item { PhoneRowTitle("Films") }
            item { PhoneGrid(movieHits.chunked(3), nav.favs.movie) { nav.openMovie(it) } }
        }
        if (showHits.isNotEmpty()) {
            item { PhoneRowTitle("Shows") }
            item { PhoneShowGrid(showHits.chunked(3), nav.favs.show) { nav.openShow(it) } }
        }
        if (q.length >= 2 && liveHits.isEmpty() && movieHits.isEmpty() && showHits.isEmpty()) {
            item { Text("Nothing matched \"" + q + "\".", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(18.dp)) }
        }
    }
}

@Composable
fun PhoneMore(
    data: PhoneData,
    nav: PhoneNav,
    onRefresh: () -> Unit,
    updated: String,
    onSettings: () -> Unit,
    onSwitchProfile: () -> Unit,
    onSignOut: () -> Unit
) {
    val ctx = LocalContext.current
    val pid = data.profile.id
    var hist by remember { mutableStateOf(HistoryStore.all(ctx, pid)) }
    var prog by remember { mutableStateOf(ProgressStore.all(ctx, pid)) }
    val favMovies = data.vods.filter { it.id in nav.favs.movie }
    val favShows = data.series.filter { it.id in nav.favs.show }
    val favChans = data.chans.filter { it.id in nav.favs.live }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 20.dp)) {
        item { PhoneTopBar("Watching as " + data.profile.name) }
        if (favMovies.isNotEmpty()) {
            item { PhoneRowTitle("Favourite films") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(favMovies) { v -> PhonePosterCard(v.name, v.icon, false, true) { nav.openMovie(v) } }
                }
            }
        }
        if (favShows.isNotEmpty()) {
            item { PhoneRowTitle("Favourite shows") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(favShows) { s -> PhonePosterCard(s.name, s.cover, true, true) { nav.openShow(s) } }
                }
            }
        }
        if (favChans.isNotEmpty()) {
            item { PhoneRowTitle("Favourite channels") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(favChans) { c -> PhoneChanCard(c, nav) }
                }
            }
        }
        item { PhoneRowTitle("History") }
        if (hist.isEmpty()) {
            item { Text("Nothing watched yet.", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 18.dp)) }
        } else {
            items(hist.take(40)) { h ->
                Row(
                    Modifier.fillMaxWidth().clickable { nav.openHistory(h) }.padding(horizontal = 18.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(h.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            when (h.kind) {
                                "live" -> "Channel"
                                "episode" -> "Episode · season " + h.season
                                else -> "Film"
                            } + " · " + clock(h.at / 1000),
                            color = Muted, fontSize = 11.sp
                        )
                    }
                    Text("›", color = Muted, fontSize = 18.sp)
                }
            }
        }
        item {
            Spacer(Modifier.height(18.dp))
            PhoneRowTitle("Settings")
        }
        item { PhoneSettingRow("Refresh library", if (updated.isBlank()) "" else "Updated " + updated) { onRefresh() } }
        item { PhoneSettingRow("Player settings and PIN", data.settings.pin.isNotBlank().let { if (it) "PIN set" else "No PIN" }) { onSettings() } }
        item { PhoneSettingRow("Switch profile", data.profile.name) { onSwitchProfile() } }
        item { PhoneSettingRow("Sign out", data.login.server) { onSignOut() } }
        item {
            Column(Modifier.padding(18.dp)) {
                Spacer(Modifier.height(10.dp))
                Text("Streamline 1.7 · phone layout", color = Muted, fontSize = 12.sp)
                Text("Continue watching: " + contList(prog).size + " titles", color = Muted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
fun PhoneSettingRow(title: String, sub: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            if (sub.isNotBlank()) Text(sub, color = Muted, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("›", color = Muted, fontSize = 18.sp)
    }
}

@Composable
fun PhoneMovieDetail(data: PhoneData, nav: PhoneNav, v: Vod, pid: String) {
    val ctx = LocalContext.current
    var info by remember { mutableStateOf<Info?>(null) }
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(v.id) {
        nav.ambient(v.icon)
        info = withContext(Dispatchers.IO) {
            try { Xtream.vodInfo(data.login, v.id) } catch (e: Exception) { null }
        }
    }
    val pr = ProgressStore.get(ctx, pid, "movie", v.id)
    val resume = if (pr != null && pr.dur > 0 && pr.pos < pr.dur - 20000) pr.pos else 0L
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 26.dp)) {
        item {
            Box(Modifier.fillMaxWidth().height(270.dp)) {
                AsyncImage(model = v.icon, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x33000000), Color(0x9908090C), Color(0xFF08090C)))))
            }
        }
        item {
            Column(Modifier.padding(horizontal = 18.dp).offset(y = (-34).dp)) {
                Text(v.name, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 26.sp)
                val bits = listOfNotNull(
                    info?.year?.takeIf { it.isNotBlank() },
                    info?.genre?.takeIf { it.isNotBlank() },
                    info?.duration?.takeIf { it.isNotBlank() },
                    info?.rating?.takeIf { it.isNotBlank() && it != "0" }?.let { "★ " + it }
                )
                if (bits.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(bits.joinToString(" · "), color = Muted, fontSize = 12.5.sp)
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.height(44.dp).clip(RoundedCornerShape(22.dp)).background(Blue)
                            .clickable {
                                val item = PlayItem("movie", v.id, v.name, v.icon, v.ext)
                                nav.play(PhonePlay("movie", item, listOf(Xtream.vodUrl(data.login, item)), v.name, resume))
                            }.padding(horizontal = 26.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (resume > 0) "Resume" else "Play", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).background(GlassFill).border(1.dp, GlassLine, CircleShape)
                            .clickable { nav.toggleFav("movie", v.id) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (v.id in nav.favs.movie) "★" else "☆", color = if (v.id in nav.favs.movie) Blue else Color.White, fontSize = 18.sp)
                    }
                }
                if (resume > 0) {
                    Spacer(Modifier.height(8.dp))
                    Text("Resumes at " + fmt(resume), color = Muted, fontSize = 11.5.sp)
                }
                val plot = info?.plot?.takeIf { it.isNotBlank() }
                if (plot != null) {
                    Spacer(Modifier.height(14.dp))
                    Text(plot, color = OnGlass, fontSize = 13.5.sp, lineHeight = 19.sp, maxLines = if (open) 60 else 5, overflow = TextOverflow.Ellipsis)
                    Text(if (open) "Show less" else "More", color = Blue, fontSize = 12.5.sp,
                        modifier = Modifier.clickable { open = !open }.padding(vertical = 8.dp))
                }
                val cast = info?.cast?.takeIf { it.isNotBlank() }
                if (cast != null) {
                    Spacer(Modifier.height(10.dp))
                    Text("Cast: " + cast, color = Muted, fontSize = 12.sp, lineHeight = 17.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
fun PhoneShowDetail(data: PhoneData, nav: PhoneNav, s: Series, pid: String) {
    val ctx = LocalContext.current
    var info by remember { mutableStateOf<Info?>(null) }
    var eps by remember { mutableStateOf<List<Episode>>(emptyList()) }
    var season by remember { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(true) }
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(s.id) {
        nav.ambient(s.cover)
        busy = true
        val r = withContext(Dispatchers.IO) {
            try { Xtream.seriesAll(data.login, s.id) } catch (e: Exception) { null }
        }
        info = r?.first
        eps = r?.second ?: emptyList()
        season = eps.map { it.season }.distinct().minOrNull()
        busy = false
    }
    val seasons = eps.map { it.season }.distinct().sorted()
    val shown = eps.filter { season == null || it.season == season }.sortedBy { it.num }
    val last = ProgressStore.all(ctx, pid).filter { it.item.kind == "episode" && it.item.seriesId == s.id }
        .maxByOrNull { it.at }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 26.dp)) {
        item {
            Box(Modifier.fillMaxWidth().height(270.dp)) {
                AsyncImage(model = s.cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x33000000), Color(0x9908090C), Color(0xFF08090C)))))
            }
        }
        item {
            Column(Modifier.padding(horizontal = 18.dp).offset(y = (-34).dp)) {
                Text(s.name, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 26.sp)
                val bits = listOfNotNull(
                    info?.year?.takeIf { it.isNotBlank() },
                    info?.genre?.takeIf { it.isNotBlank() },
                    if (seasons.isEmpty()) null else (if (seasons.size == 1) "1 season" else seasons.size.toString() + " seasons"),
                    info?.rating?.takeIf { it.isNotBlank() && it != "0" }?.let { "★ " + it }
                )
                if (bits.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(bits.joinToString(" · "), color = Muted, fontSize = 12.5.sp)
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    val first = shown.firstOrNull()
                    if (first != null) {
                        val target: PlayItem = last?.item
                            ?: PlayItem("episode", first.id, first.title, first.image, first.ext, s.id, first.season)
                        val start = if (last != null && last.dur > 0 && last.pos < last.dur - 20000) last.pos else 0L
                        Box(
                            Modifier.height(44.dp).clip(RoundedCornerShape(22.dp)).background(Blue)
                                .clickable {
                                    nav.play(
                                        PhonePlay(
                                            "episode", target, listOf(Xtream.vodUrl(data.login, target)),
                                            target.title, start
                                        )
                                    )
                                }.padding(horizontal = 26.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(if (start > 0) "Resume" else "Play", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).background(GlassFill).border(1.dp, GlassLine, CircleShape)
                            .clickable { nav.toggleFav("show", s.id) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (s.id in nav.favs.show) "★" else "☆", color = if (s.id in nav.favs.show) Blue else Color.White, fontSize = 18.sp)
                    }
                }
                val plot = (info?.plot ?: s.plot).takeIf { it.isNotBlank() }
                if (plot != null) {
                    Spacer(Modifier.height(14.dp))
                    Text(plot, color = OnGlass, fontSize = 13.5.sp, lineHeight = 19.sp, maxLines = if (open) 60 else 4, overflow = TextOverflow.Ellipsis)
                    Text(if (open) "Show less" else "More", color = Blue, fontSize = 12.5.sp,
                        modifier = Modifier.clickable { open = !open }.padding(vertical = 8.dp))
                }
            }
        }
        if (seasons.size > 1) {
            item {
                Spacer(Modifier.height(4.dp))
                PhoneChips(seasons.map { it.toString() to "Season " + it }, (season ?: seasons.first()).toString()) { season = it.toIntOrNull() }
            }
        }
        if (busy) {
            item {
                Row(Modifier.fillMaxWidth().padding(30.dp), horizontalArrangement = Arrangement.Center) {
                    CircularProgressIndicator(color = Blue, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                }
            }
        }
        items(shown) { e ->
            val pr = ProgressStore.get(ctx, pid, "episode", e.id)
            val resumable = pr != null && pr.dur > 0 && pr.pos < pr.dur - 20000
            Row(
                Modifier.fillMaxWidth().clickable {
                    val item = PlayItem("episode", e.id, e.title, e.image, e.ext, s.id, e.season)
                    nav.play(PhonePlay("episode", item, listOf(Xtream.vodUrl(data.login, item)), e.title, if (resumable) pr!!.pos else 0L))
                }.padding(horizontal = 18.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(width = 96.dp, height = 56.dp).clip(RoundedCornerShape(8.dp)).background(Panel)) {
                    AsyncImage(model = e.image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    if (resumable) {
                        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color(0x55FFFFFF))) {
                            Box(Modifier.fillMaxWidth(frac(pr!!)).fillMaxHeight().background(Blue))
                        }
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(e.title, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        "S" + e.season + " E" + e.num + (if (resumable) " · " + fmt(pr!!.pos) + " of " + fmt(pr.dur) else ""),
                        color = Muted, fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
fun PhoneChannelDetail(data: PhoneData, nav: PhoneNav, c: Chan) {
    val ctx = LocalContext.current
    var epg by remember { mutableStateOf<List<EpgItem>>(emptyList()) }
    var arch by remember { mutableStateOf<List<ArchiveItem>>(emptyList()) }
    var busy by remember { mutableStateOf(true) }
    LaunchedEffect(c.id) {
        busy = true
        val r = withContext(Dispatchers.IO) {
            val e = try { Xtream.shortEpg(data.login, c.id) } catch (x: Exception) { emptyList<EpgItem>() }
            val a = if (c.archive == 1) try { Xtream.archive(data.login, c.id) } catch (x: Exception) { emptyList<ArchiveItem>() } else emptyList<ArchiveItem>()
            e to a
        }
        epg = r.first
        arch = r.second
        busy = false
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 26.dp)) {
        item {
            Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(width = 150.dp, height = 96.dp).clip(RoundedCornerShape(14.dp)).background(Panel),
                    contentAlignment = Alignment.Center
                ) {
                    if (c.icon.isNotBlank()) {
                        AsyncImage(model = c.icon, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(12.dp))
                    } else {
                        Text(c.name.take(2).uppercase(), color = Muted, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(c.name, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                Text("Channel " + c.num, color = Muted, fontSize = 12.sp)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        Modifier.height(44.dp).clip(RoundedCornerShape(22.dp)).background(Blue)
                            .clickable { nav.playChan(c) }.padding(horizontal = 26.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("Watch", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).background(GlassFill).border(1.dp, GlassLine, CircleShape)
                            .clickable { nav.toggleFav("live", c.id) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (c.id in nav.favs.live) "★" else "☆", color = if (c.id in nav.favs.live) Blue else Color.White, fontSize = 18.sp)
                    }
                }
            }
        }
        if (busy) {
            item {
                Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.Center) {
                    CircularProgressIndicator(color = Blue, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                }
            }
        }
        if (epg.isNotEmpty()) {
            item { PhoneRowTitle("On now and next") }
            items(epg) { e ->
                val now = System.currentTimeMillis() / 1000
                val live = now >= e.start && now < e.end
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(clock(e.start), color = if (live) Blue else Muted, fontSize = 12.sp, fontWeight = if (live) FontWeight.Bold else FontWeight.Normal)
                    Spacer(Modifier.width(12.dp))
                    Text(e.title, color = if (live) Color.White else OnGlass, fontSize = 13.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (arch.isNotEmpty()) {
            item { PhoneRowTitle("Catch-up") }
            items(arch) { a ->
                Row(
                    Modifier.fillMaxWidth().clickable {
                        val item = PlayItem("catchup", c.id, a.title, c.icon, Xtream.timeshiftUrl(data.login, c.id, a))
                        nav.play(PhonePlay("catchup", item, listOf(Xtream.timeshiftUrl(data.login, c.id, a)), a.title, 0L))
                    }.padding(horizontal = 18.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(a.startText, color = Muted, fontSize = 11.5.sp, modifier = Modifier.width(74.dp))
                    Text(a.title, color = OnGlass, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (!busy && epg.isEmpty() && arch.isEmpty()) {
            item { Text("No guide data for this channel.", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(18.dp)) }
        }
    }
}

@Composable
fun PhonePlayer(
    play: PhonePlay,
    settings: AppSettings,
    onExit: () -> Unit,
    onProgress: (PlayItem, Long, Long) -> Unit,
    onHistory: (PlayItem) -> Unit
) {
    val ctx = LocalContext.current
    var index by remember { mutableStateOf(0) }
    var problem by remember { mutableStateOf<String?>(null) }
    var started by remember { mutableStateOf(false) }
    val urls = play.urls.filter { it.isNotBlank() }
    val exo = remember {
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent("Streamline/1.7")
            .setAllowCrossProtocolRedirects(true)
        ExoPlayer.Builder(ctx).setMediaSourceFactory(DefaultMediaSourceFactory(http)).build()
    }
    DisposableEffect(Unit) {
        onHistory(play.item)
        onDispose {
            try { exo.stop(); exo.release() } catch (e: Exception) {}
        }
    }
    DisposableEffect(exo) {
        val l = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) started = true
            }
            override fun onPlayerError(error: PlaybackException) {
                if (index + 1 < urls.size) {
                    index += 1
                } else {
                    problem = "This stream did not start. It may be offline, or your provider may not allow it on this device."
                }
            }
        }
        exo.addListener(l)
        onDispose { exo.removeListener(l) }
    }
    LaunchedEffect(urls, index) {
        if (urls.isEmpty()) {
            problem = "No stream address for this title."
            return@LaunchedEffect
        }
        problem = null
        started = false
        exo.setMediaItem(MediaItem.fromUri(urls[index]))
        exo.prepare()
        exo.playWhenReady = true
        if (play.start > 0) exo.seekTo(play.start)
        applyLangs(exo, settings)
    }
    LaunchedEffect(play.item.id) {
        if (play.kind == "live") return@LaunchedEffect
        while (true) {
            delay(5000)
            val dur = exo.duration
            val pos = exo.currentPosition
            if (dur > 0 && pos > 0) onProgress(play.item, pos, dur)
        }
    }
    BackHandler { onExit() }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { c ->
                PlayerView(c).apply {
                    player = exo
                    useController = true
                    controllerAutoShow = true
                    setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                }
            },
            modifier = Modifier.fillMaxSize()
        )
        if (!started && problem == null) {
            Box(Modifier.align(Alignment.Center), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Blue, strokeWidth = 2.dp, modifier = Modifier.size(30.dp))
            }
        }
        Box(
            Modifier.align(Alignment.TopStart).systemBarsPadding().padding(12.dp)
                .size(38.dp).clip(CircleShape).background(Color(0x8C000000))
                .clickable { onExit() },
            contentAlignment = Alignment.Center
        ) {
            Text("‹", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        val trouble = problem
        if (trouble != null) {
            Column(
                Modifier.align(Alignment.Center).padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(trouble, color = OnGlass, fontSize = 14.sp, lineHeight = 20.sp)
                Spacer(Modifier.height(16.dp))
                PhoneButton("Close", filled = false, onClick = onExit)
            }
        }
    }
}
