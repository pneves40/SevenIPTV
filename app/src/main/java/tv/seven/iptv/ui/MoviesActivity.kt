package tv.seven.iptv.ui

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import tv.seven.iptv.data.*
import tv.seven.iptv.domain.*

class MoviesActivity : MenuActivity() {
    private val repo by lazy { Repository.get(this) }

    /** Detalhes + Continuar / Do início. */
    private fun details(p: Profile, m: Media) = lifecycleScope.launch {
        val saved = repo.position(p.id, m)
        val text = repo.movieInfo(p, m.id)
        fun play(from: Long) {
            PlayerActivity.profile = p
            PlayerActivity.playlist = listOf(m)
            PlayerActivity.startMs = from
            startActivity(Intent(this@MoviesActivity, PlayerActivity::class.java))
        }
        val dialog = AlertDialog.Builder(this@MoviesActivity, tv.seven.iptv.R.style.SevenDialog)
            .setTitle(m.name).setMessage(text).setNegativeButton("Fechar", null)
        if (saved > 30_000) dialog.setPositiveButton("Retomar (" + android.text.format.DateUtils.formatElapsedTime(saved / 1000) + ")") { _, _ -> play(saved) }
            .setNeutralButton("Ver do início") { _, _ -> play(0) }
        else dialog.setPositiveButton("Ver") { _, _ -> play(0) }
        dialog.show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SevenTheme {
            val users = remember { repo.profiles() }.collectAsState(emptyList()).value
            val active = getSharedPreferences("app", 0).getLong("active", 0)
            val profile = users.firstOrNull { it.id == active } ?: users.lastOrNull()
            val parental = remember { Parental(this) }
            val locked = remember(profile?.id) { parental.locked(profile?.id ?: 0, Kind.MOVIE) }
            val categories = remember(profile?.id) {
                profile?.let { repo.categories(it.id, Kind.MOVIE) } ?: flowOf(emptyList())
            }.collectAsState(emptyList()).value
            var picked by remember { mutableStateOf<String?>(null) }
            var query by remember { mutableStateOf<String?>(null) }
            val category = picked?.takeIf { it in categories } ?: categories.firstOrNull()
            val movies = remember(profile?.id, category, query) {
                val q = query
                when {
                    profile == null -> flowOf(emptyList())
                    q != null -> repo.search(profile.id, Kind.MOVIE, q)
                    category != null -> repo.media(profile.id, Kind.MOVIE, category)
                    else -> flowOf(emptyList())
                }
            }.collectAsState(emptyList()).value
            val first = remember { FocusRequester() }
            LaunchedEffect(Unit) { withFrameNanos { }; runCatching { first.requestFocus() } }

            Row(Modifier.fillMaxSize().appBackground().padding(32.dp, 24.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                LazyColumn(Modifier.width(220.dp), contentPadding = PaddingValues(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FocusCard({ ask(this@MoviesActivity, "Pesquisar filmes", listOf("Nome")) {
                            query = it[0].ifEmpty { null }
                        } }, Modifier.fillMaxWidth().focusRequester(first)) {
                            Text("Pesquisar" + (query?.let { ": $it" } ?: ""), Modifier.padding(12.dp), maxLines = 1)
                        }
                    }
                    items(categories, key = { it }) { c ->
                        FocusCard({ picked = c; query = null }, Modifier.fillMaxWidth()) {
                            Text(c, Modifier.padding(12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = if (query == null && c == category) Seven.Text else Seven.Text2)
                        }
                    }
                }
                LazyVerticalGrid(GridCells.Adaptive(120.dp), Modifier.weight(1f), contentPadding = PaddingValues(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(movies, key = { it.id }) { m ->
                        val isLocked = m.id in locked
                        FocusCard({
                            val p = profile ?: return@FocusCard
                            if (isLocked) askPin(this@MoviesActivity, parental) { details(p, m) } else details(p, m)
                        }) {
                            Column {
                                AsyncImage(if (isLocked) null else m.logo, null,
                                    Modifier.fillMaxWidth().aspectRatio(2f / 3f), contentScale = ContentScale.Crop)
                                Text((if (isLocked) "🔒 " else "") + m.name, Modifier.padding(6.dp),
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        } }
    }
}
