package tv.seven.iptv.ui

import android.app.AlertDialog
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import tv.seven.iptv.data.*
import tv.seven.iptv.domain.*

private fun ComponentActivity.toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
private fun ComponentActivity.dialog() = AlertDialog.Builder(this, tv.seven.iptv.R.style.SevenDialog)
private fun ComponentActivity.pick(title: String, items: List<String>, onPick: (Int) -> Unit) {
    dialog().setTitle(title).setItems(items.toTypedArray()) { _, i -> onPick(i) }.show()
}

fun ComponentActivity.parentalMenu(profile: Profile?) {
    val parental = Parental(this)
    fun newPin(then: () -> Unit) = ask(this, "Novo PIN", listOf("Novo PIN (4 dígitos)")) {
        if (it[0].length == 4) { parental.set(it[0]); toast("PIN guardado"); then() } else toast("O PIN tem 4 dígitos")
    }
    fun choose() = if (profile == null) toast("Adiciona primeiro um utilizador") else chooseLocks(parental, profile)
    if (!parental.hasPin) newPin { choose() }
    else askPin(this, parental) {
        pick("Controlo parental", listOf("Escolher bloqueios", "Alterar PIN")) { if (it == 0) choose() else newPin { } }
    }
}

private fun ComponentActivity.chooseLocks(parental: Parental, profile: Profile) {
    val kinds = listOf(Kind.LIVE to "Canais de TV", Kind.MOVIE to "Filmes", Kind.SERIES to "Séries")
    val repo = Repository.get(this)
    pick("O que bloquear?", kinds.map { it.second }) { k ->
        val kind = kinds[k].first
        lifecycleScope.launch {
            val categories = repo.categories(profile.id, kind).first()
            if (categories.isEmpty()) return@launch toast("Lista vazia: carrega primeiro em Actualizar")
            pick("Categoria", categories) { c ->
                lifecycleScope.launch {
                    val items = repo.media(profile.id, kind, categories[c]).first()
                    val locked = parental.locked(profile.id, kind)
                    val checked = BooleanArray(items.size) { items[it].id in locked }
                    fun save(chosen: List<Media>) {
                        parental.save(profile.id, kind, locked - items.map { it.id }.toSet() + chosen.map { it.id })
                        toast("Bloqueios guardados")
                    }
                    dialog().setTitle(categories[c])
                        .setMultiChoiceItems(items.map { it.name }.toTypedArray(), checked) { _, i, on -> checked[i] = on }
                        .setPositiveButton("Guardar") { _, _ -> save(items.filterIndexed { i, _ -> checked[i] }) }
                        .setNeutralButton("Bloquear todos") { _, _ -> save(items) }
                        .setNegativeButton("Cancelar", null).show()
                }
            }
        }
    }
}
