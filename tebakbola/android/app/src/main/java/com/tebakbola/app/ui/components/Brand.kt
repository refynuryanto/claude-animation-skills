package com.tebakbola.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.tebakbola.app.ui.theme.Brand
import com.tebakbola.app.ui.theme.ScoreStyle

/** Rumput bergaris; [markings] menambah garis dan lingkaran tengah di sisi kanan. */
fun Modifier.pitch(markings: Boolean = true): Modifier = drawBehind {
    clipRect {
        drawRect(Brand.Pitch)
        val stripe = 44.dp.toPx()
        var x = 0f
        while (x < size.width) {
            drawRect(Brand.PitchStripe, Offset(x, 0f), Size(stripe, size.height))
            x += stripe * 2
        }
        if (!markings) return@clipRect
        val line = Color.White.copy(alpha = 0.09f)
        val center = Offset(size.width - 36.dp.toPx(), minOf(size.height, 420.dp.toPx()) / 2)
        drawCircle(line, 84.dp.toPx(), center, style = Stroke(2.dp.toPx()))
        drawCircle(line, 4.dp.toPx(), center)
        drawLine(line, Offset(center.x, 0f), Offset(center.x, size.height), 2.dp.toPx())
    }
}

/** Header semua layar: menggambar sampai ke belakang status bar. */
@Composable
fun PitchHeader(markings: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    CompositionLocalProvider(LocalContentColor provides Brand.OnPitch) {
        Column(Modifier.fillMaxWidth().pitch(markings).statusBarsPadding().padding(16.dp), content = content)
    }
}

@Composable
fun PitchTitle(title: String, subtitle: String? = null) {
    PitchHeader {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        if (subtitle != null) Text(subtitle, color = Brand.OnPitchMuted, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Tombol utama di atas latar lapangan. */
@Composable
fun LimeButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) = Button(
    onClick, modifier.heightIn(min = 48.dp), enabled, shape = MaterialTheme.shapes.medium,
    colors = ButtonDefaults.buttonColors(
        Brand.Lime, Brand.Ink,
        disabledContainerColor = Color.White.copy(alpha = 0.12f),
        disabledContentColor = Color.White.copy(alpha = 0.5f),
    ),
    content = content,
)

private object ShieldShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width
        val h = size.height
        return Outline.Generic(
            Path().apply {
                moveTo(w * .5f, 0f)
                cubicTo(w * .62f, h * .07f, w * .8f, h * .1f, w * .94f, h * .09f)
                lineTo(w * .94f, h * .52f)
                cubicTo(w * .94f, h * .76f, w * .74f, h * .9f, w * .5f, h)
                cubicTo(w * .26f, h * .9f, w * .06f, h * .76f, w * .06f, h * .52f)
                lineTo(w * .06f, h * .09f)
                cubicTo(w * .2f, h * .1f, w * .38f, h * .07f, w * .5f, 0f)
                close()
            },
        )
    }
}

private val crestColors = listOf(
    Color(0xFFC62828) to Color(0xFF9B1C1C), Color(0xFF1E5AA8) to Color(0xFF15427D),
    Color(0xFF2E7D4F) to Color(0xFF1F5C39), Color(0xFF6A3FA0) to Color(0xFF4E2C7A),
    Color(0xFFB8560B) to Color(0xFF8C3F05), Color(0xFF0F7285) to Color(0xFF0A5462),
    Color(0xFFA8275E) to Color(0xFF7D1A44), Color(0xFF37474F) to Color(0xFF232F35),
)

fun crestColor(name: String): Int = name.hashCode().mod(crestColors.size)

internal fun initials(name: String): String {
    val words = name.split(' ', '_').filter { it.isNotBlank() && it.uppercase() != "FC" }
    return if (words.size > 1) words.take(3).joinToString("") { it.take(1) }.uppercase()
    else words.firstOrNull().orEmpty().take(3).uppercase()
}

/** Logo klub, atau perisai dua warna berinisial bila admin tidak mengisi logo. */
@Composable
fun Crest(name: String, logoUrl: String?, size: Dp = 56.dp, color: Int = crestColor(name)) {
    // Perisai berinisial tampil sampai logo termuat, dan tetap tampil bila logo gagal.
    var loaded by remember(logoUrl) { mutableStateOf(false) }
    Box(Modifier.size(size)) {
        if (!loaded) Shield(name, size, color)
        if (logoUrl != null) {
            AsyncImage(
                logoUrl, contentDescription = null, Modifier.size(size), contentScale = ContentScale.Fit,
                onSuccess = { loaded = true },
            )
        }
    }
}

@Composable
private fun Shield(name: String, size: Dp, color: Int) {
    val (left, right) = crestColors[color]
    Box(
        Modifier.size(size).clip(ShieldShape).drawBehind {
            drawRect(left)
            drawRect(right, Offset(this.size.width / 2, 0f), Size(this.size.width / 2, this.size.height))
        },
        contentAlignment = Alignment.Center,
    ) { Text(initials(name), color = Color.White, style = scaled(size)) }
}

@Composable
fun Avatar(name: String, size: Dp = 40.dp) {
    Box(
        Modifier.size(size).clip(CircleShape).background(crestColors[crestColor(name)].first),
        contentAlignment = Alignment.Center,
    ) { Text(initials(name).take(2), color = Color.White, style = scaled(size)) }
}

private fun scaled(size: Dp): TextStyle = ScoreStyle.copy(
    fontSize = (size.value * 0.38f).sp, lineHeight = (size.value * 0.42f).sp,
)
