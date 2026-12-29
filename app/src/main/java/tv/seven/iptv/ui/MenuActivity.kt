package tv.seven.iptv.ui

import android.view.View
import androidx.activity.ComponentActivity

/** Esconde o menu (e a imagem de fundo) enquanto outro ecrã está por cima; o foco mantém-se. */
open class MenuActivity : ComponentActivity() {
    override fun onResume() { super.onResume(); findViewById<View>(android.R.id.content).alpha = 1f }
    override fun onPause() { findViewById<View>(android.R.id.content).alpha = 0f; super.onPause() }
}
