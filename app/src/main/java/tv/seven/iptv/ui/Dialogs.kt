package tv.seven.iptv.ui

import android.app.AlertDialog
import android.content.Context
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout

/** Diálogo nativo: teclado e D-pad funcionam sem gestão de foco própria. */
fun ask(context: Context, title: String, hints: List<String>, onOk: (List<String>) -> Unit) {
    val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 16, 48, 0) }
    val fields = hints.map { h ->
        EditText(context).apply {
            hint = h; setSingleLine()
            if (h == "Palavra-passe") inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            if ("PIN" in h) inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            box.addView(this)
        }
    }
    AlertDialog.Builder(context, tv.seven.iptv.R.style.SevenDialog).setTitle(title).setView(box)
        .setPositiveButton("Guardar") { _, _ -> onOk(fields.map { it.text.toString().trim() }) }
        .setNegativeButton("Cancelar", null).show()
}

fun askPin(context: Context, parental: tv.seven.iptv.data.Parental, onOk: () -> Unit) =
    ask(context, "PIN parental", listOf("PIN")) {
        if (parental.check(it[0])) onOk()
        else android.widget.Toast.makeText(context, "PIN errado", android.widget.Toast.LENGTH_SHORT).show()
    }
