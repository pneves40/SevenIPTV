package tv.seven.iptv.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.paint
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import tv.seven.iptv.R

/** Imagem de fundo: só nos menus, nunca no player. */
@Composable
fun Modifier.appBackground() = paint(painterResource(R.drawable.background),
    sizeToIntrinsics = false, contentScale = ContentScale.FillBounds)

fun Modifier.glow() = drawBehind {
    val radius = size.width * .65f
    scale(1f, .55f, center) {
        drawCircle(Brush.radialGradient(listOf(Color(0x60FFFFFF), Color.Transparent), center, radius), radius, center)
    }
}

@Composable
fun Splash() = Image(painterResource(R.drawable.splash), "Seven IPTV", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
