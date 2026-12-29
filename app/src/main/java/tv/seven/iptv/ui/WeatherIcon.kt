package tv.seven.iptv.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import kotlin.math.*

/** Ícones desenhados (branco/cinza): iguais em qualquer versão do Fire OS. */
@Composable
fun WeatherIcon(code: Int, size: Dp) = Canvas(Modifier.size(size)) {
    val u = this.size.width / 24f
    fun p(x: Float, y: Float) = Offset(x * u, y * u)
    fun line(a: Offset, b: Offset, c: Color = Seven.Text) = drawLine(c, a, b, 1.6f * u, StrokeCap.Round)
    fun DrawScope.sun(c: Offset, r: Float) {
        drawCircle(Seven.Text, r * u, c)
        repeat(8) {
            val d = Offset(cos(it * PI / 4).toFloat(), sin(it * PI / 4).toFloat())
            line(c + d * ((r + 2) * u), c + d * ((r + 4) * u))
        }
    }
    fun cloud() {
        val c = Seven.Text2
        drawCircle(c, 4 * u, p(7f, 11f)); drawCircle(c, 6 * u, p(13f, 9f)); drawCircle(c, 4 * u, p(18f, 11f))
        drawRect(c, p(7f, 10f), androidx.compose.ui.geometry.Size(11 * u, 5 * u))
    }
    when (code) {
        0 -> sun(p(12f, 12f), 5f)
        1, 2 -> { sun(p(16f, 7f), 3f); cloud() }
        3, 45, 48 -> cloud()
        in 71..77, 85, 86 -> { cloud(); listOf(7f, 12f, 17f).forEach { drawCircle(Seven.Text, 1.5f * u, p(it, 19f)) } }
        in 95..99 -> { cloud(); line(p(13f, 15f), p(10f, 19f)); line(p(10f, 19f), p(13f, 19f)); line(p(13f, 19f), p(10f, 23f)) }
        else -> { cloud(); listOf(8f, 13f, 18f).forEach { line(p(it, 17f), p(it - 2, 22f)) } }
    }
}
