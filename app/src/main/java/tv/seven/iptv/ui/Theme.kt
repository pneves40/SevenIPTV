package tv.seven.iptv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.*

object Seven {
    val Bg = Color(0xFF0A0A0A); val Surface = Color(0xFF1C1C1E); val Raised = Color(0xFF242426)
    val Line = Color(0xFF323236); val Focus = Color(0xFFF5F5F7)
    val Text = Color.White; val Text2 = Color(0xFFA1A1A6); val Disabled = Color(0xFF636366)
}

@Composable
fun SevenTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(
        primary = Seven.Focus, onPrimary = Seven.Bg, background = Seven.Bg, onBackground = Seven.Text,
        surface = Seven.Surface, onSurface = Seven.Text, surfaceVariant = Seven.Raised,
        onSurfaceVariant = Seven.Text2, border = Seven.Line
    ), content = content
)

/** Cartão focável: anel claro e escala 1.04. */
@Composable
fun FocusCard(onClick: () -> Unit, modifier: Modifier = Modifier, onLong: (() -> Unit)? = null, content: @Composable () -> Unit) = Card(
    onClick = onClick, onLongClick = onLong, modifier = modifier,
    colors = CardDefaults.colors(containerColor = Seven.Surface, focusedContainerColor = Seven.Raised,
        contentColor = Seven.Text, focusedContentColor = Seven.Text),
    shape = CardDefaults.shape(RoundedCornerShape(16.dp)),
    scale = CardDefaults.scale(focusedScale = 1.04f),
    border = CardDefaults.border(border = Border(BorderStroke(1.dp, Seven.Line)), focusedBorder = Border(BorderStroke(2.dp, Seven.Focus)))
) { content() }
