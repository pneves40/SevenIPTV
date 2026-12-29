package tv.seven.iptv.ui

import android.content.Intent
import android.view.ViewGroup
import android.widget.Toast
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import tv.seven.iptv.data.Parental
import tv.seven.iptv.domain.Media
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import tv.seven.iptv.data.Repository
import tv.seven.iptv.domain.Kind
import kotlinx.coroutines.flow.flowOf

class LiveActivity : MenuActivity() {
    private var preview by mutableStateOf<Media?>(null)
    private var player by mutableStateOf<ExoPlayer?>(null)

    private fun show(m: Media) {
        preview = m
        player?.run { setMediaItem(MediaItem.fromUri(m.url)); prepare(); play() }
    }
    private fun release() { player?.release(); player = null }
    override fun onStart() { super.onStart(); player = newPlayer(this); preview?.let { show(it) } }
    override fun onStop() {
        release()
        // um canal bloqueado não volta sozinho: exige o PIN outra vez
        preview?.let { m -> if (Parental(this).locked(PlayerActivity.profile?.id ?: 0).contains(m.id)) preview = null }
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repo = Repository.get(this)
        setContent { SevenTheme {
            val users = remember { repo.profiles() }.collectAsState(emptyList()).value
            val active = getSharedPreferences("app", 0).getLong("active", 0)
            val profile = users.firstOrNull { it.id == active } ?: users.lastOrNull()
            val parental = remember { Parental(this) }
            PlayerActivity.profile = profile
            var epg by remember { mutableStateOf(emptyList<String>()) }
            LaunchedEffect(preview?.id, profile?.id) {
                epg = emptyList()
                val m = preview
                if (m != null && profile != null) epg = repo.nowNext(profile, m)
            }
            var locked by remember(profile?.id) { mutableStateOf(parental.locked(profile?.id ?: 0)) }
            val categories = remember(profile?.id) {
                profile?.let { repo.categories(it.id, Kind.LIVE) } ?: flowOf(emptyList())
            }.collectAsState(emptyList()).value
            var picked by remember { mutableStateOf<String?>(null) }
            val category = picked?.takeIf { it in categories } ?: categories.firstOrNull()
            val channels = remember(profile?.id, category) {
                if (profile != null && category != null) repo.media(profile.id, Kind.LIVE, category)
                else flowOf(emptyList())
            }.collectAsState(emptyList()).value
            val first = remember { FocusRequester() }

            LaunchedEffect(categories.isNotEmpty()) {
                withFrameNanos { }
                runCatching { first.requestFocus() }
            }

            Row(Modifier.fillMaxSize().appBackground().padding(32.dp, 24.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                LazyColumn(Modifier.width(200.dp), contentPadding = PaddingValues(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(categories, key = { _, c -> c }) { i, c ->
                        FocusCard({ picked = c }, Modifier.fillMaxWidth()
                            .then(if (i == 0) Modifier.focusRequester(first) else Modifier)) {
                            Text(c, Modifier.padding(12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = if (c == category) Seven.Text else Seven.Text2)
                        }
                    }
                }
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp, 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(channels, key = { it.id }) { m ->
                        val open = {
                            if (preview?.id != m.id) show(m) else {
                                release()   // liberta o descodificador antes do ecrã inteiro
                                val visible = channels.filter { it.id !in locked || it.id == m.id }
                                PlayerActivity.playlist = visible
                                startActivity(Intent(this@LiveActivity, PlayerActivity::class.java)
                                    .putExtra("index", visible.indexOf(m)))
                            }
                        }
                        FocusCard(
                            { if (m.id in locked && preview?.id != m.id) askPin(this@LiveActivity, parental) { open() } else open() },
                            Modifier.fillMaxWidth(),
                            onLong = {
                                if (!parental.hasPin) Toast.makeText(this@LiveActivity, "Define primeiro o PIN em ⚙", Toast.LENGTH_SHORT).show()
                                else askPin(this@LiveActivity, parental) {
                                    locked = parental.toggle(profile!!.id, m.id)
                                    if (m.id in locked && preview?.id == m.id) { preview = null; player?.stop() }
                                }
                            }) {
                            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                AsyncImage(m.logo, null, Modifier.size(32.dp))
                                Spacer(Modifier.width(12.dp))
                                Text((if (m.id in locked) "🔒 " else "") + m.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                Column(Modifier.width(300.dp)) {
                    AndroidView(
                        factory = { PlayerView(it).apply {
                            useController = false; isFocusable = false
                            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                        } },
                        update = { it.player = player },
                        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                    Spacer(Modifier.height(10.dp))
                    Text(preview?.let { "${it.name}\nOK outra vez: ecrã inteiro" } ?: "OK num canal para pré-visualizar",
                        color = Seven.Text2)
                    // ocupa a altura que sobra; o que não couber é cortado
                    LazyColumn(Modifier.weight(1f).padding(top = 8.dp), userScrollEnabled = false,
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(epg) { i, line ->
                            Text(line, color = if (i == 0) Seven.Text else Seven.Text2,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        } }
    }
}
