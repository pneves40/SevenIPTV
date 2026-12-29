package tv.seven.iptv.ui

import android.app.AlertDialog
import android.os.*
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.media3.common.*
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout as Ratio
import androidx.media3.ui.PlayerView
import tv.seven.iptv.domain.Media
import tv.seven.iptv.data.Repository
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

@androidx.annotation.OptIn(UnstableApi::class)
fun newPlayer(context: android.content.Context): ExoPlayer = ExoPlayer.Builder(context)
    .setMediaSourceFactory(DefaultMediaSourceFactory(context)
        .setDataSourceFactory(DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true)))
    .build()

@androidx.annotation.OptIn(UnstableApi::class)
class PlayerActivity : ComponentActivity() {
    companion object { var playlist: List<Media> = emptyList(); var profile: tv.seven.iptv.domain.Profile? = null; var startMs = 0L }
    private val vod get() = playlist[index].kind == tv.seven.iptv.domain.Kind.MOVIE   // demasiado grande para um Intent

    private lateinit var view: PlayerView
    private var player: ExoPlayer? = null
    private var index = 0
    private var retries = 0
    private val handler = Handler(Looper.getMainLooper())
    private val reconnect = Runnable { player?.run { if (vod) stop() else seekToDefaultPosition(); prepare() } }

    private val saver = object : Runnable {
        override fun run() {
            player?.let { if (vod && it.isPlaying) remember(it) }
            handler.postDelayed(this, 10_000)
        }
    }

    private fun remember(p: ExoPlayer) {
        if (p.currentPosition <= 0) return
        startMs = p.currentPosition
        val finished = p.duration > 0 && startMs > p.duration * 0.95
        savePosition(if (finished) 0 else startMs)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (playlist.isEmpty()) return finish()
        index = savedInstanceState?.getInt("index") ?: intent.getIntExtra("index", 0)
        window.setFormat(android.graphics.PixelFormat.OPAQUE)
        view = (layoutInflater.inflate(tv.seven.iptv.R.layout.player, null) as PlayerView).apply {
            keepScreenOn = true
            controllerAutoShow = false
            setShowSubtitleButton(true)
            setShowNextButton(false); setShowPreviousButton(false)
            setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
        }
        // fundo preto: a imagem da app não pode aparecer à volta do vídeo
        window.setBackgroundDrawableResource(android.R.color.black)
        view.setBackgroundColor(android.graphics.Color.BLACK)
        setContentView(android.widget.FrameLayout(this).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
            addView(view)
        })
    }

    override fun onStart() {
        super.onStart()
        if (playlist.isEmpty()) return
        player = newPlayer(this).also {
                view.player = it
                it.addListener(object : Player.Listener {
                    override fun onPlayerError(error: PlaybackException) = retry()
                    override fun onPlaybackStateChanged(state: Int) {
                        if (state == Player.STATE_READY) retries = 0
                        if (state == Player.STATE_ENDED) {
                            val cut = vod && it.duration > 0 && it.currentPosition < it.duration * 0.95
                            if (!vod || cut) retry()
                            else { savePosition(0); it.seekTo(0); it.stop(); finish() }
                        }
                    }
                })
            }
        play(index)
        view.requestFocus()
        handler.postDelayed(saver, 10_000)
    }

    override fun onStop() {
        handler.removeCallbacks(reconnect)
        handler.removeCallbacks(saver)
        player?.let { if (vod) remember(it) }
        player?.release(); player = null
        super.onStop()
    }

    override fun onSaveInstanceState(out: Bundle) { out.putInt("index", index); super.onSaveInstanceState(out) }

    private fun play(i: Int) {
        handler.removeCallbacks(reconnect); retries = 0
        index = (i % playlist.size + playlist.size) % playlist.size
        player?.run { setMediaItem(MediaItem.fromUri(playlist[index].url), if (vod) startMs else C.TIME_UNSET); prepare(); playWhenReady = true }
        info()
    }

    private var epgJob: kotlinx.coroutines.Job? = null

    /** Nome do canal + agora/a seguir. */
    private fun info() {
        val m = playlist[index]
        toast(m.name)
        epgJob?.cancel()
        if (vod) return
        epgJob = lifecycleScope.launch {
            val lines = profile?.let { Repository.get(this@PlayerActivity).nowNext(it, m) }.orEmpty().take(2)
            if (lines.isNotEmpty()) Toast.makeText(this@PlayerActivity,
                (listOf(m.name) + lines).joinToString("\n"), Toast.LENGTH_LONG).show()
        }
    }

    private fun savePosition(ms: Long) {
        val p = profile ?: return
        val m = playlist[index]
        val repo = Repository.get(this)
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { repo.savePosition(p.id, m, ms) }
    }

    private fun retry() {
        handler.removeCallbacks(reconnect)
        if (retries == 5) return toast("Canal indisponível")
        handler.postDelayed(reconnect, 1500L * ++retries)
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun channelList() {
        AlertDialog.Builder(this, tv.seven.iptv.R.style.SevenDialog)
            .setSingleChoiceItems(playlist.map { it.name }.toTypedArray(), index) { d, i -> d.dismiss(); play(i) }
            .show()
    }

    private fun nextRatio() {
        val (mode, name) = when (view.resizeMode) {
            Ratio.RESIZE_MODE_FIT -> Ratio.RESIZE_MODE_FILL to "Esticar"
            Ratio.RESIZE_MODE_FILL -> Ratio.RESIZE_MODE_ZOOM to "Zoom"
            else -> Ratio.RESIZE_MODE_FIT to "Ajustar"
        }
        view.resizeMode = mode; toast(name)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val open = view.isControllerFullyVisible
        if (vod && !open && event.keyCode in listOf(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT)) {
            if (event.action == KeyEvent.ACTION_DOWN) player?.run {
                if (event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) seekBack() else seekForward()
                view.showController()
            }
            return true
        }
        val action: (() -> Unit)? = when (event.keyCode) {
            KeyEvent.KEYCODE_CHANNEL_UP -> { { play(index + 1) } }
            KeyEvent.KEYCODE_CHANNEL_DOWN -> { { play(index - 1) } }
            KeyEvent.KEYCODE_MENU -> ::nextRatio
            KeyEvent.KEYCODE_DPAD_UP -> if (open) null else { { play(index + 1) } }
            KeyEvent.KEYCODE_DPAD_DOWN -> if (open) null else { { play(index - 1) } }
            KeyEvent.KEYCODE_DPAD_LEFT -> if (open) null else ::channelList
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER ->
                if (open) null else { { view.showController(); info() } }
            else -> null
        }
        if (action == null) return super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) action()
        return true
    }
}
