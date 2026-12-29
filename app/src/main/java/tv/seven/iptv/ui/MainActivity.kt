package tv.seven.iptv.ui

import android.app.AlertDialog
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.tv.material3.Text
import java.text.SimpleDateFormat
import java.util.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tv.seven.iptv.R
import tv.seven.iptv.data.*
import tv.seven.iptv.domain.*

private val PT = Locale("pt", "PT")
private fun format(pattern: String, date: Date = Date()) = SimpleDateFormat(pattern, PT).format(date)

@Composable
private fun T(text: String, size: Int, color: androidx.compose.ui.graphics.Color = Seven.Text) =
    Text(text, color = color, fontSize = size.sp, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic)

class MainActivity : MenuActivity() {
    private val repo by lazy { Repository.get(this) }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun run(done: String, block: suspend () -> Unit) = lifecycleScope.launch {
        toast(runCatching { block() }.fold({ done }, { "Falhou. Verifica a ligação e os dados." }))
    }

    private fun addAccount() = ask(this, "Conta Xtream", listOf("Nome", "URL do servidor", "Utilizador", "Palavra-passe")) { v ->
        if (v[1].isEmpty() || v[2].isEmpty()) return@ask toast("Faltam o URL ou o utilizador")
        val url = if ("://" in v[1]) v[1] else "http://${v[1]}"
        val p = Profile(name = v[0].ifEmpty { v[2] }, type = SourceType.XTREAM, url = url, user = v[2], password = v[3])
        run("Utilizador adicionado") {
            val id = repo.save(p); repo.refresh(p.copy(id = id))
            getSharedPreferences("app", 0).edit().putLong("active", id).apply(); recreate()
        }
    }

    private fun usersMenu(users: List<Profile>, select: (Long) -> Unit) {
        val names = users.map { it.name } + "+ Adicionar utilizador"
        AlertDialog.Builder(this, tv.seven.iptv.R.style.SevenDialog).setTitle("Utilizadores")
            .setItems(names.toTypedArray()) { _, i ->
                if (i == users.size) addAccount()
                else { getSharedPreferences("app", 0).edit().putLong("active", users[i].id).apply(); select(users[i].id) }
            }.show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getPreferences(MODE_PRIVATE)
        setContent { SevenTheme {
            var splash by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(true) }
            LaunchedEffect(Unit) { if (splash) { delay(3000); splash = false } }
            if (splash) Splash() else Dashboard(prefs.getString("city", "").orEmpty()) { prefs.edit().putString("city", it).apply() }
        } }
    }

    @Composable
    private fun Dashboard(savedCity: String, saveCity: (String) -> Unit) {
        val users = remember { repo.profiles() }.collectAsState(emptyList()).value
        var active by remember { mutableStateOf(getSharedPreferences("app", 0).getLong("active", 0)) }
        val profile = users.firstOrNull { it.id == active } ?: users.lastOrNull()
        var city by remember { mutableStateOf(savedCity) }
        var weather by remember { mutableStateOf<Weather?>(null) }
        var time by remember { mutableStateOf(format("HH:mm")) }
        var expiry by remember { mutableStateOf<Long?>(null) }
        val first = remember { FocusRequester() }

        androidx.activity.compose.BackHandler {
            AlertDialog.Builder(this@MainActivity, tv.seven.iptv.R.style.SevenDialog)
                .setTitle("Sair da Seven IPTV?")
                .setPositiveButton("Sair") { _, _ -> finish() }
                .setNegativeButton("Cancelar", null).show()
        }
        var ages by remember { mutableStateOf(emptyMap<Kind, String>()) }
        LaunchedEffect(profile) {   // texto "há X h" em cada botão
            while (true) {
                ages = Kind.entries.associateWith { k ->
                    val last = profile?.let { repo.lastUpdated(it, k.name) } ?: 0
                    val hours = (System.currentTimeMillis() - last) / 3_600_000
                    if (last == 0L) "" else if (hours < 1) " · há <1 h" else " · há $hours h"
                }
                delay(1000)
            }
        }
        LaunchedEffect(profile) {   // atualização automática, só com o ecrã inicial visível
            val p = profile ?: return@LaunchedEffect
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) { repo.refreshStale(p); delay(15 * 60_000L) }
            }
        }
        LaunchedEffect(Unit) { first.requestFocus(); while (true) { delay(1000); time = format("HH:mm") } }
        LaunchedEffect(city) {
            weather = null
            while (city.isNotEmpty()) {
                runCatching { loadWeather(city) }.onSuccess { weather = it }
                delay(30 * 60_000L)
            }
        }
        LaunchedEffect(profile) { expiry = profile?.let { runCatching { repo.expiry(it) }.getOrNull() } }

        Box(Modifier.fillMaxSize().appBackground().padding(horizontal = 40.dp, vertical = 24.dp)) {
            Row(Modifier.align(Alignment.TopStart), verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.logo), "Seven IPTV", Modifier.height(64.dp))
            }
            Box(Modifier.align(Alignment.TopCenter).offset(y = 40.dp)) { weather?.let {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WeatherIcon(it.code, 36.dp); Spacer(Modifier.width(8.dp)); T("${it.temp}°C", 28)
                }
            }  }
            Row(Modifier.align(Alignment.TopEnd), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(horizontalAlignment = Alignment.End) { T(time, 28); T(format("d MMMM yyyy"), 13) }
                FocusCard({
                    AlertDialog.Builder(this@MainActivity, tv.seven.iptv.R.style.SevenDialog)
                        .setItems(arrayOf("Utilizadores", "PIN parental", "Cidade da meteorologia")) { _, i ->
                            when (i) {
                                0 -> usersMenu(users) { active = it }
                                1 -> parentalMenu(profile)
                                else -> ask(this@MainActivity, "Cidade", listOf("Ex.: Porto")) { city = it[0]; saveCity(it[0]) }
                            }
                        }.show()
                }) { Text("⚙", Modifier.padding(10.dp), fontSize = 22.sp) }
            }

            Column(Modifier.align(Alignment.Center).glow(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                    listOf(Triple(Kind.LIVE, "▣", "TV"), Triple(Kind.MOVIE, "▶", "Filmes"), Triple(Kind.SERIES, "▤", "Séries"))
                        .forEach { (kind, symbol, label) ->
                            Column(Modifier.width(210.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                FocusCard({
                                    if (profile == null) addAccount()
                                    else { toast("A atualizar $label…"); run("$label: atualizado") { repo.refreshKind(profile, kind) } }
                                }, Modifier.fillMaxWidth().height(34.dp)) {
                                    Box(Modifier.fillMaxSize(), Alignment.Center) { T("Actualizar" + ages[kind].orEmpty(), 14) }
                                }
                                FocusCard({
                                    if (kind == Kind.LIVE) startActivity(android.content.Intent(this@MainActivity, LiveActivity::class.java))
                                    else if (kind == Kind.MOVIE) startActivity(android.content.Intent(this@MainActivity, MoviesActivity::class.java))
                                    else toast("Lista de $label: próxima fase")
                                }, Modifier.fillMaxWidth().height(130.dp)
                                    .then(if (kind == Kind.LIVE) Modifier.focusRequester(first) else Modifier)) {
                                    Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
                                        T(symbol, 40); T(label, 24)
                                    }
                                }
                            }
                        }
                }
            }
            Box(Modifier.align(Alignment.BottomEnd)) {
                T("v" + packageManager.getPackageInfo(packageName, 0).versionName, 11, Seven.Text2)
            }
            Column(Modifier.align(Alignment.BottomCenter), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.height(100.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    weather?.days?.forEach { d ->
                        Column(Modifier.width(72.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            val date = SimpleDateFormat("yyyy-MM-dd", PT).parse(d.date)!!
                            T(format("EEEE", date).substringBefore("-").replaceFirstChar { it.uppercase() }, 13)
                            WeatherIcon(d.code, 28.dp); T("${d.max}°", 15); T("${d.min}°", 13, Seven.Text2)
                        }
                    } ?: T(if (city.isEmpty()) "Define a cidade em ⚙" else "Meteorologia indisponível", 13, Seven.Text2)
                }
            expiry?.let {
                Box {
                    T("Validade: " + format("d 'de' MMMM 'de' yyyy", Date(it * 1000)), 14)
                }
            }
            }
        }
    }
}
