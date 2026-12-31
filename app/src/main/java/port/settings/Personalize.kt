package port.settings

import com.coloros.lockscreen.R
import androidx.compose.ui.platform.LocalContext

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.ui.draw.drawWithContent
import com.airbnb.lottie.compose.*
import kotlin.math.sign
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.ui.draw.clip
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import kotlin.math.abs

/** A wallpaper is an asset id from assets/wallpapers, a File, an album Uri or a drawable id. */
private fun thumb(id: String): Any = "file:///android_asset/wallpapers/${id}_thumb.webp"

@Composable
private fun Wall(wall: Any, modifier: Modifier) =
    AsyncImage(if (wall is String) thumb(wall) else wall, null, modifier, contentScale = ContentScale.Crop)

@Composable
private fun wallpaperIds(): List<String> {
    val assets = LocalContext.current.assets
    return remember {
        assets.list("wallpapers").orEmpty().filter { it.endsWith("_thumb.webp") }
            .map { it.removeSuffix("_thumb.webp") }.sortedBy { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
    }
}

/* COUI springs are (bounce, response). */
private fun <T> coui(bounce: Float, response: Float, threshold: T? = null) =
    spring(1f - bounce, (2f * Math.PI.toFloat() / response).let { it * it }, threshold)

/**
 * COUI press feedback: the pressed scale grows with size, 0.85 (20dp square) to 0.97 (150dp square and up)
 * along bezier(0,0,0,1). Press spring (0, .25), release spring (.6, .5).
 */
private fun Modifier.press(click: () -> Unit): Modifier = composed {
    val scale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(click)
    graphicsLayer { scaleX = scale.value; scaleY = scale.value }.pointerInput(Unit) {
        detectTapGestures(onPress = {
            val area = size.width.toDp().value * size.height.toDp().value
            val t = ((area - 400f) / (22500f - 400f)).coerceIn(0f, 1f)
            val target = .85f + .12f * CubicBezierEasing(0f, 0f, 0f, 1f).transform(t)
            scope.launch { scale.animateTo(target, coui(0f, .25f)) }
            tryAwaitRelease()
            scope.launch { scale.animateTo(1f, coui(.6f, .5f)) }
        }, onTap = { latest() })
    }
}

/** "All Flux themes": animated light border, a spotlight under the finger and a stretch while held and dragged. */
@Composable
private fun FluxButton(modifier: Modifier, click: () -> Unit) {
    val scale = remember { Animatable(1f) }
    val pull = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val light = remember { Animatable(0f) }
    var finger by remember { mutableStateOf(Offset.Zero) }
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(click)
    val border by rememberLottieComposition(LottieCompositionSpec.Asset("settings_port/light_button_border.json"))
    Box(modifier.size(208.dp, 44.dp)
        .graphicsLayer {
            translationX = pull.value.x; translationY = pull.value.y
            scaleX = scale.value + abs(pull.value.x) / size.width
            scaleY = scale.value + abs(pull.value.y) / size.height
        }
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                finger = down.position
                scope.launch { scale.animateTo(.96f, coui(0f, .25f)) }
                scope.launch { light.animateTo(1f) }
                var moved = 0f
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        val inside = change.position.x in 0f..size.width.toFloat() && change.position.y in 0f..size.height.toFloat()
                        if (inside) latest()
                        break
                    }
                    finger = change.position
                    val delta = change.position - down.position
                    moved = maxOf(moved, delta.getDistance())
                    // Rubber band (RUBBER_BAND_C = 0.55), capped at 12dp.
                    val max = 12.dp.toPx()
                    fun band(x: Float) = sign(x) * (1f - 1f / (abs(x) * .55f / max + 1f)) * max
                    if (moved > viewConfiguration.touchSlop) change.consume()
                    scope.launch { pull.snapTo(Offset(band(delta.x), band(delta.y))) }
                }
                scope.launch { scale.animateTo(1f, coui(.6f, .5f)) }
                scope.launch { pull.animateTo(Offset.Zero, coui(.6f, .5f)) }
                scope.launch { light.animateTo(0f) }
            }
        }
        .clip(CircleShape).background(Color(0x24FFFFFF))
        .drawWithContent {
            drawContent()
            if (light.value > 0f) drawRect(Brush.radialGradient(
                listOf(Color.White.copy(alpha = .35f * light.value), Color.Transparent), finger, size.width * .4f))
        }, Alignment.Center) {
        LottieAnimation(border, iterations = LottieConstants.IterateForever, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        Text("All Flux themes", color = Color.White, fontWeight = FontWeight.Medium)
    }
}

/* ui/a.j(): scale 1 at centre, .88 for a neighbour, .8 for the second one, smoothstepped. */
private fun carouselScale(offset: Float): Float {
    fun smooth(x: Float) = x.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
    return if (offset <= 1f) 1f - .12f * smooth(offset) else .88f - .08f * smooth(offset - 1f)
}

@Composable
private fun Bar(title: String, background: Color = MaterialTheme.colorScheme.surfaceContainer, content: Color = MaterialTheme.colorScheme.onSurface) {
    val back = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    Row(Modifier.fillMaxWidth().background(background).padding(14.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundButton(R.drawable.sp_back) { back?.onBackPressed() }
        Text(title, Modifier.weight(1f).padding(horizontal = 12.dp), fontSize = 20.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis, color = content)
        RoundButton(R.drawable.sp_more) {}
    }
}

@Composable
private fun RoundButton(icon: Int, click: () -> Unit) =
    Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface).clickable(onClick = click), Alignment.Center) {
        Icon(painterResource(icon), null, tint = MaterialTheme.colorScheme.onSurface)
    }

@Composable
private fun Entry(icon: Int, title: String, summary: String = "", click: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clickable(onClick = click).padding(16.dp, 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(icon), null, Modifier.size(36.dp))
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(title, color = c.onSurface)
            if (summary.isNotEmpty()) Text(summary, fontSize = 14.sp, color = c.onSurfaceVariant)
        }
        Icon(painterResource(R.drawable.sp_next), null, tint = c.onSurfaceVariant)
    }
}

@Composable
private fun Sheet(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surface), content = content)

/* InspirationThemeDrawerLayout springs, given as (bounce, response). */
private fun drawerSpring(bounce: Float, response: Float) =
    spring(dampingRatio = 1f - bounce, stiffness = (2f * Math.PI.toFloat() / response).let { it * it }, visibilityThreshold = 1f)

/**
 * The card sheet rests 630dp from the top (drawer_top_default_height) and is dragged up over the Flux carousel.
 * A fling over 500px/s or a drag over 20% of the height moves it to the other stop.
 */
@Composable
private fun Drawer(title: String, hero: @Composable ColumnScope.() -> Unit, sheet: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    var onDrag by remember { mutableStateOf<(Float) -> Unit>({}) }
    var onStop by remember { mutableStateOf<(Float) -> Unit>({}) }
    BoxWithConstraints(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black, Color(0xFF1A0806))))
        .draggable(rememberDraggableState { onDrag(it) }, Orientation.Vertical, onDragStopped = { onStop(it) })) {
        val density = LocalDensity.current
        val statusBar = WindowInsets.statusBars.getTop(density)
        val top = statusBar + with(density) { 64.dp.toPx() }
        // Keep part of the sheet visible on short screens.
        val rest = with(density) { minOf(630.dp, maxHeight - 120.dp).toPx() }.coerceAtLeast(top)
        val slip = constraints.maxHeight * .2f
        var y by rememberSaveable { mutableFloatStateOf(-1f) }
        if (y < 0f) y = rest
        val scope = rememberCoroutineScope()
        var job by remember { mutableStateOf<Job?>(null) }
        var dragged by remember { mutableFloatStateOf(0f) }
        val scroll = rememberScrollState()

        fun drag(dy: Float): Float {
            job?.cancel()
            val old = y
            y = (y + dy).coerceIn(top, rest)
            dragged += y - old
            return y - old
        }
        fun settle(velocity: Float) {
            val fling = abs(velocity) > 500f
            val expand = when {
                fling -> velocity < 0
                dragged < -slip -> true
                dragged > slip -> false
                else -> y < (top + rest) / 2
            }
            dragged = 0f
            val spec = if (fling) drawerSpring(0f, .3f) else drawerSpring(if (expand) .3f else .2f, .45f)
            job = scope.launch { animate(y, if (expand) top else rest, velocity, spec) { v, _ -> y = v } }
        }
        SideEffect { onDrag = { drag(it) }; onStop = { settle(it) } }
        val nested = remember(top, rest) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource) =
                    if (available.y < 0 && y > top) Offset(0f, drag(available.y)) else Offset.Zero
                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) =
                    if (available.y > 0 && source == NestedScrollSource.UserInput) Offset(0f, drag(available.y)) else Offset.Zero
                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (y <= top || y >= rest) return Velocity.Zero
                    settle(available.y)
                    return available
                }
            }
        }
        val open = ((rest - y) / (rest - top).coerceAtLeast(1f)).coerceIn(0f, 1f)
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 78.dp), horizontalAlignment = Alignment.CenterHorizontally, content = hero)
        Box(
            Modifier.offset { IntOffset(0, y.roundToInt()) }.fillMaxWidth().height(maxHeight - with(density) { top.toDp() })
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(colors.surfaceContainer)
                .nestedScroll(nested)
        ) {
            Column(Modifier.fillMaxSize().verticalScroll(scroll).navigationBarsPadding(), content = sheet)
        }
        Box(Modifier.background(colors.surfaceContainer.copy(alpha = open)).statusBarsPadding()) {
            Bar(title, Color.Transparent, lerp(Color.White, colors.onSurface, open))
        }
    }
}

/** "Home screen, Lock screen & style" main page. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Personalize(inUse: Any, apply_: (Any, Boolean, Boolean) -> Unit, open: (String) -> Unit) {
    var apply by remember { mutableStateOf<Any?>(null) }
    val scope = rememberCoroutineScope()
    val ids = wallpaperIds()
    Box(Modifier.fillMaxSize()) {
        Drawer(
            title = "Home screen, Lock screen & style",
            hero = {
                    val walls = listOf<Any>(ids.getOrElse(0) { inUse }, inUse, ids.getOrElse(1) { inUse })
                    val pager = rememberPagerState(initialPage = 1) { walls.size }
                    // Item width 200dp (wallpaper_my_theme_item_width), spacing 12dp.
                    val fling = PagerDefaults.flingBehavior(pager,
                        pagerSnapDistance = PagerSnapDistance.atMost(3), snapAnimationSpec = coui(.1f, .45f, .5f))
                    BoxWithConstraints {
                        HorizontalPager(pager, pageSize = PageSize.Fixed(200.dp), pageSpacing = 12.dp, flingBehavior = fling,
                            contentPadding = PaddingValues(horizontal = (maxWidth - 200.dp) / 2)) { n ->
                            val offset = abs((pager.currentPage - n) + pager.currentPageOffsetFraction)
                            Box(Modifier.fillMaxWidth().height(390.dp), Alignment.Center) {
                                Box(Modifier.size(190.dp, 390.dp).graphicsLayer { val k = carouselScale(offset); scaleX = k; scaleY = k }
                                    .clip(RoundedCornerShape(20.dp))
                                    .clickable { if (n == pager.currentPage) apply = walls[n] else scope.launch { pager.animateScrollToPage(n, animationSpec = coui(.1f, .45f)) } }) {
                                    Wall(walls[n], Modifier.fillMaxSize())
                                    Text("19:21", Modifier.align(Alignment.TopCenter).padding(top = 34.dp), color = Color.White, fontSize = 64.sp, fontWeight = FontWeight.Light)
                                    if (n == 1) Text("In use", Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp)
                                        .clip(CircleShape).background(Color(0x55000000)).padding(14.dp, 4.dp), color = Color.White, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                    FluxButton(Modifier.padding(top = 22.dp)) { open("style/Themes") }
            }
        ) {
                // PersonalCardLayout: 2 columns, 3 rows of square cells, 12dp gap; wallpaper spans 2 rows.
                BoxWithConstraints(Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp)) {
                    val cell = (maxWidth - 12.dp) / 2
                    val tall = cell * 2 + 12.dp
                    Box(Modifier.fillMaxWidth().height(cell * 3 + 24.dp)) {
                        val at = { col: Int, row: Int -> Modifier.offset((cell + 12.dp) * col, (cell + 12.dp) * row) }
                        Card("Wallpapers", at(0, 0).size(cell, tall), Color.White, { open("style/Wallpapers") }) {
                            Wall(inUse, Modifier.fillMaxSize())
                        }
                        Card("Always-On Display", at(1, 0).size(cell), Color(0xFFF3D9C0), { open("style/Always-On Display") }) {
                            Box(Modifier.fillMaxSize().background(Color.Black), Alignment.Center) {
                                Image(painterResource(R.drawable.sp_aod_clock), null, Modifier.fillMaxWidth().padding(14.dp))
                            }
                        }
                        Card("Icons", at(1, 1).size(cell), click = { open("style/Icons") }) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                listOf(listOf(0xFFCCCCCC, 0xFF5AB4F0, 0xFFF5B400), listOf(0xFF34C759, 0xFF3B88FF, 0xFFFF7A45)).forEach { row ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        row.forEach { Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(11.dp)).background(Color(it))) }
                                    }
                                }
                            }
                        }
                        Card("Font", at(0, 2).size(cell), click = { open("style/Font") }) {
                            Text("Aa", Modifier.padding(18.dp), fontSize = 60.sp, color = MaterialTheme.colorScheme.onSurface)
                        }
                        Card("More", at(1, 2).size(cell), click = { open("style/Colors") }) {
                            Image(painterResource(R.drawable.sp_more_card), null, Modifier.align(Alignment.TopEnd).size(134.dp, 96.dp))
                        }
                    }
                }
                Text("Home screen & Lock screen", Modifier.padding(32.dp, 10.dp, 32.dp, 6.dp), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Sheet {
                    Entry(R.drawable.sp_home, "Home screen settings") { open("style/Home screen settings") }
                    Entry(R.drawable.sp_lock, "Lock screen settings") { open("style/Lock screen") }
                    Entry(R.drawable.sp_home, "Launcher settings") { open("style/Launcher") }
                    Entry(R.drawable.sp_home, "Gestures") { open("style/Gestures") }
                    Entry(R.drawable.sp_home, "Display size") { open("style/Font") }
                }
                Spacer(Modifier.height(30.dp))
        }
        ApplyScreen(apply, apply_) { apply = null }
    }
}

@Composable
private fun Card(label: String, modifier: Modifier, labelColor: Color = MaterialTheme.colorScheme.onSurface, click: () -> Unit, content: @Composable BoxScope.() -> Unit) =
    Box(modifier.press(click).clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surface)) {
        content()
        Text(label, Modifier.align(Alignment.BottomStart).padding(14.dp, 12.dp), color = labelColor, fontSize = 15.sp)
    }

@Composable
fun Wallpapers(apply_: (Any, Boolean, Boolean) -> Unit, open: (String) -> Unit) {
    var apply by remember { mutableStateOf<Any?>(null) }
    val album = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { if (it != null) apply = it }
    val ids = wallpaperIds()
    val c = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Bar("Wallpapers")
            Box(Modifier.weight(1f)) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 90.dp)) {
                    Sheet {
                        Entry(R.drawable.sp_album, "Choose from album", "Choose a photo, motion photo, or video.") { album.launch("image/*") }
                        Entry(R.drawable.sp_carousel, "Carousel wallpapers") { open("style/Carousel wallpapers") }
                    }
                    listOf("ColorOS" to ids).forEach { (name, set) ->
                        Row(Modifier.padding(18.dp, 20.dp, 18.dp, 8.dp)) {
                            Text("$name ", color = c.onSurface); Text("${set.size}", color = c.onSurfaceVariant)
                        }
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(set) { w -> Wall(w, Modifier.size(112.dp, 222.dp).press { apply = w }.clip(RoundedCornerShape(20.dp))) }
                        }
                    }
                }
                Button({ open("style/Carousel wallpapers") }, Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp).fillMaxWidth(.82f).height(46.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.surface, contentColor = c.onSurface),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 6.dp)) { Text("More wallpapers") }
            }
        }
        ApplyScreen(apply, apply_) { apply = null }
    }
}

/* coui_open_panel_fragment_*: scale .9 <-> 1 with fade, 350ms in, 150ms out */
private val ease = CubicBezierEasing(.3f, 0f, .1f, 1f)

@Composable
private fun ApplyScreen(wall: Any?, apply: (Any, Boolean, Boolean) -> Unit, close: () -> Unit) {
    var shown by remember { mutableStateOf<Any?>(null) }
    if (wall != null) shown = wall
    BackHandler(wall != null) { close() }
    AnimatedVisibility(wall != null,
        enter = scaleIn(tween(350, easing = ease), initialScale = .9f) + fadeIn(tween(350, easing = ease)),
        exit = scaleOut(tween(150, easing = ease), targetScale = .9f) + fadeOut(tween(150, easing = ease))) {
        val w = shown ?: return@AnimatedVisibility
        Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures {} }) {
            AsyncImage(if (w is String) "file:///android_asset/wallpapers/$w.webp" else w, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Text("19:21", Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 70.dp), color = Color.White, fontSize = 92.sp, fontWeight = FontWeight.Light)
            Box(Modifier.statusBarsPadding().padding(14.dp)) { RoundButton(R.drawable.sp_back, close) }
            Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(Triple("Lock screen", true, false), Triple("Home screen", false, true), Triple("Both", true, true), Triple("Always-On Display", false, false)).forEach { (label, lock, home) ->
                    Button({ close(); apply(w, lock, home) }, Modifier.fillMaxWidth().height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xE8FFFFFF), contentColor = Color(0xFF111111))) { Text(label) }
                }
            }
        }
    }
}
