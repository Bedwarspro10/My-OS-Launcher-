package port.settings

import com.coloros.lockscreen.R
import androidx.compose.foundation.Image

import android.os.Bundle
import android.net.Uri
import android.widget.VideoView
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import coil.decode.SvgDecoder
import coil.request.ImageRequest
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.compose.animation.*
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.*
import com.airbnb.lottie.compose.*
import org.json.JSONObject

@Composable
fun Screen(data: JSONObject, id: String, values: MutableMap<String, Any>, system: (String) -> Boolean,
           summaries: Map<String, String>, open: (String) -> Unit) {
    val screen = data.getJSONObject(id)
    val items = screen.getJSONArray("items")
    var dialog by remember { mutableStateOf<Pair<String, JSONObject>?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    LazyColumn(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 16.dp)) {
        item { Text(screen.getString("title"), style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(8.dp, 32.dp, 8.dp, 16.dp)) }
        if (id == "top_level_settings_oplus") {
            item { SearchBar(query) { query = it } }
            if (query.isNotBlank()) {
                val hits = data.keys().asSequence().flatMap { s ->
                    val a = data.getJSONObject(s).getJSONArray("items")
                    (0 until a.length()).asSequence().map { s to a.getJSONObject(it) }
                }.filter { it.second.getString("type") !in listOf("header", "lottie") && it.second.getString("title").contains(query, true) }.take(50).toList()
                items(hits.size) { h ->
                    val (s, i) = hits[h]
                    Column(Modifier.fillMaxWidth().clickable { open(i.optString("target").ifEmpty { s }) }.padding(12.dp)) {
                        Text(i.getString("title"))
                        Text(data.getJSONObject(s).getString("title"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                return@LazyColumn
            }
        }
        if (id == "device_info") item { AboutCard() }
        items(items.length()) { n ->
            val i = items.getJSONObject(n)
            val key = "$id/$n"
            val type = i.getString("type")
            val title = i.getString("title")
            when (type) {
                "header" -> Text(title, Modifier.padding(8.dp, 12.dp, 8.dp, 4.dp), color = MaterialTheme.colorScheme.primary)
                "lottie" -> {
                    val c by rememberLottieComposition(LottieCompositionSpec.Asset("$title.json"))
                    LottieAnimation(c, iterations = LottieConstants.IterateForever, modifier = Modifier.fillMaxWidth().height(220.dp))
                }
                else -> {
                    fun row(k: Int) = k in 0 until items.length() && items.getJSONObject(k).getString("type") !in listOf("header", "lottie")
                    val top = if (row(n - 1)) 0.dp else 20.dp
                    val bottom = if (row(n + 1)) 0.dp else 20.dp
                    if (row(n - 1)) HorizontalDivider(Modifier.padding(horizontal = 16.dp), thickness = .5.dp)
                    else Spacer(Modifier.height(6.dp))
                    Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(top, top, bottom, bottom))
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable {
                            if (system(title)) Unit
                            else if (i.has("target")) open(i.getString("target"))
                            else if (type == "list") dialog = key to i
                            else if (type == "switch") values[key] = !(values[key] as? Boolean ?: false)
                        }.padding(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (i.has("icon")) PortIcon(i.getString("icon"))
                        Column(Modifier.weight(1f)) {
                            Text(title)
                            val sub = values[key] as? String ?: summaries[title] ?: i.optString("summary")
                            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall)
                        }
                        if (title == "Airplane mode") Switch(summaries["airplane"] == "on", null)
                        else if (type == "switch") Switch(values[key] as? Boolean ?: false, { values[key] = it })
                        else if (i.has("target")) Text("›", style = MaterialTheme.typography.titleLarge)
                    }
                    if (type == "slider") Slider(values[key] as? Float ?: .5f, { values[key] = it })
                    }
                }
            }
        }
    }
    dialog?.let { (key, i) ->
        val e = i.optJSONArray("entries")
        AlertDialog(onDismissRequest = { dialog = null }, confirmButton = {}, title = { Text(i.getString("title")) }, text = {
            LazyColumn {
                items(e?.length() ?: 0) { n ->
                    Text(e!!.getString(n), Modifier.fillMaxWidth().clickable { values[key] = e.getString(n); dialog = null }.padding(14.dp))
                }
            }
        })
    }
}

@Composable
fun PortIcon(name: String) {
    val context = LocalContext.current
    val file = remember(name) { context.assets.list("settings_port/icons")!!.first { it.substringBeforeLast('.') == name } }
    AsyncImage(
        ImageRequest.Builder(context).data("file:///android_asset/settings_port/icons/$file").decoderFactory(SvgDecoder.Factory()).build(),
        null, Modifier.padding(end = 14.dp).size(28.dp)
    )
}

/** COUI search bar: 40dp pill, 16dp side margins (from the screen padding), 15sp text. */
@Composable
fun SearchBar(query: String, change: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.padding(vertical = 6.dp).fillMaxWidth().height(40.dp).clip(RoundedCornerShape(20.dp))
            .background(colors.surface).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val gray = colors.onSurfaceVariant
        androidx.compose.foundation.Canvas(Modifier.size(18.dp)) {
            val w = 1.8.dp.toPx()
            drawCircle(gray, size.width * .34f, center * .84f, style = androidx.compose.ui.graphics.drawscope.Stroke(w))
            drawLine(gray, center * 1.32f, center * 1.8f, w)
        }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) Text("Search", color = gray, fontSize = 15.sp)
            BasicTextField(query, change, singleLine = true, cursorBrush = SolidColor(colors.primary),
                textStyle = TextStyle(color = colors.onSurface, fontSize = 15.sp), modifier = Modifier.fillMaxWidth())
        }
        if (query.isNotEmpty()) Text("✕", Modifier.clickable { change("") }.padding(4.dp), color = gray)
    }
}

/** About device top card. Press and hold to play the easter egg video; release to stop. */
@Composable
fun AboutCard() {
    var egg by remember { mutableStateOf(false) }
    Box(
        Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(20.dp)).pointerInput(Unit) {
            detectTapGestures(onLongPress = { egg = true }, onPress = { tryAwaitRelease(); egg = false })
        }
    ) {
        Image(painterResource(R.drawable.about_device_top_video_last_frame_17), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        val context = LocalContext.current
        val video = if (egg) R.raw.about_device_easter_egg_video else 0
        if (video != 0) key(video) {
            AndroidView({ c ->
                VideoView(c).apply {
                    setVideoURI(Uri.parse("android.resource://${c.packageName}/$video"))
                    setOnPreparedListener { it.isLooping = egg; if (!egg) it.setVolume(0f, 0f); start() }
                }
            }, Modifier.fillMaxSize(), onRelease = { it.stopPlayback() })
        }
    }
}
