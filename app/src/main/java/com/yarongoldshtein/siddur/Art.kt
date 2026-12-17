package com.yarongoldshtein.siddur

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val Cover = Color(0xFF1F3A68)
private val Page = Color(0xFFFFFBF2)
private val PageShade = Color(0xFFEDE3CF)
private val Line = Color(0xFFC9B99A)
private val Sun = Color(0xFFF4B740)
private val Moon = Color(0xFFF6E7B0)
private val Face = Color(0xFF4A3B2A)
private val Cheek = Color(0xFFF2A7A0)

/**
 * A smiling open siddur under the sky of the current service: a rising sun for
 * Shacharit, a low afternoon sun for Mincha, a moon and stars for Arvit.
 * Tapping it turns a page and makes the sky twinkle.
 */
@Composable
fun SiddurArt(service: Service, background: Color, modifier: Modifier = Modifier) {
    val flip = remember { Animatable(0f) }
    val twinkle = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    Canvas(
        modifier
            .semantics { contentDescription = "סידור פתוח. הקשה מדפדפת דף" }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                scope.launch {
                    launch { twinkle.snapTo(0f); twinkle.animateTo(1f, tween(900)) }
                    flip.snapTo(0f)
                    flip.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
                    flip.snapTo(0f)
                }
            },
    ) {
        val w = size.width
        val h = size.height
        drawSky(service, w, h, twinkle.value, background)
        drawBook(w, h, flip.value)
    }
}

private fun DrawScope.drawSky(service: Service, w: Float, h: Float, twinkle: Float, background: Color) {
    val glow = 1f + 0.25f * sin(twinkle * PI.toFloat())
    when (service) {
        Service.SHACHARIT -> {
            val c = Offset(w * 0.5f, h * 0.30f)
            drawRays(c, h * 0.12f * glow, h * 0.20f * glow, 12, Sun.copy(alpha = 0.7f))
            drawCircle(Sun, h * 0.11f, c)
        }
        Service.MINCHA -> {
            val c = Offset(w * 0.78f, h * 0.30f)
            drawRays(c, h * 0.10f * glow, h * 0.16f * glow, 10, Color(0xFFF08A3C).copy(alpha = 0.7f))
            drawCircle(Color(0xFFF08A3C), h * 0.09f, c)
        }
        Service.ARVIT -> {
            val c = Offset(w * 0.75f, h * 0.24f)
            drawCircle(Moon, h * 0.10f, c)
            // A crescent: cover part of the moon with the background.
            drawCircle(background, h * 0.09f, Offset(c.x + h * 0.05f, c.y - h * 0.03f))
            listOf(0.2f to 0.15f, 0.32f to 0.32f, 0.12f to 0.40f, 0.55f to 0.12f, 0.9f to 0.42f).forEachIndexed { i, (x, y) ->
                val r = h * (0.018f + 0.01f * sin((twinkle + i * 0.2f) * PI.toFloat()).coerceAtLeast(0f))
                drawStar(Offset(w * x, h * y), r, Moon)
            }
        }
        else -> Unit // the blessings have no picture
    }
}

private fun DrawScope.drawRays(c: Offset, from: Float, to: Float, count: Int, color: Color) {
    repeat(count) { i ->
        val a = (2 * PI * i / count).toFloat()
        drawLine(color, Offset(c.x + from * cos(a), c.y + from * sin(a)), Offset(c.x + to * cos(a), c.y + to * sin(a)), strokeWidth = to * 0.12f)
    }
}

private fun DrawScope.drawStar(c: Offset, r: Float, color: Color) {
    val p = Path()
    for (i in 0 until 10) {
        val radius = if (i % 2 == 0) r else r * 0.45f
        val a = (PI / 2 + i * PI / 5).toFloat()
        val x = c.x + radius * cos(a)
        val y = c.y - radius * sin(a)
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    p.close()
    drawPath(p, color)
}

private fun DrawScope.drawBook(w: Float, h: Float, flip: Float) {
    val bookW = w.coerceAtMost(h * 1.6f) * 0.7f
    val pageW = bookW / 2
    val pageH = h * 0.42f
    val top = h * 0.50f
    val mid = w / 2
    // Cover behind the pages.
    drawRoundRect(Cover, Offset(mid - pageW - pageW * 0.05f, top - pageH * 0.02f), Size(bookW + pageW * 0.1f, pageH * 1.08f), androidx.compose.ui.geometry.CornerRadius(pageH * 0.06f))
    // Left and right pages, curved at the spine.
    drawPage(mid, top, -pageW, pageH)
    drawPage(mid, top, pageW, pageH)
    // The turning page: it sweeps from the right page over to the left.
    if (flip > 0f) {
        val scaleX = cos(flip * PI.toFloat())
        withTransform({ scale(scaleX, 1f, pivot = Offset(mid, top)) }) {
            drawPage(mid, top, pageW, pageH, shade = true)
        }
    }
    // A face on the left page.
    val fc = Offset(mid - pageW * 0.5f, top + pageH * 0.5f)
    val eye = pageH * 0.045f
    drawCircle(Face, eye, Offset(fc.x - pageW * 0.16f, fc.y - pageH * 0.08f))
    drawCircle(Face, eye, Offset(fc.x + pageW * 0.16f, fc.y - pageH * 0.08f))
    drawCircle(Cheek.copy(alpha = 0.7f), eye * 1.3f, Offset(fc.x - pageW * 0.28f, fc.y + pageH * 0.04f))
    drawCircle(Cheek.copy(alpha = 0.7f), eye * 1.3f, Offset(fc.x + pageW * 0.28f, fc.y + pageH * 0.04f))
    drawArc(Face, 20f, 140f, false, Offset(fc.x - pageW * 0.14f, fc.y - pageH * 0.02f), Size(pageW * 0.28f, pageH * 0.16f), style = Stroke(width = eye * 0.8f))
    // Lines of text on the right page.
    for (i in 0 until 5) {
        val y = top + pageH * (0.22f + i * 0.14f)
        drawLine(Line, Offset(mid + pageW * 0.15f, y), Offset(mid + pageW * (if (i == 4) 0.6f else 0.85f), y), strokeWidth = pageH * 0.035f)
    }
}

private fun DrawScope.drawPage(mid: Float, top: Float, width: Float, height: Float, shade: Boolean = false) {
    val p = Path().apply {
        moveTo(mid, top + height * 0.06f)
        quadraticTo(mid + width * 0.5f, top - height * 0.06f, mid + width, top)
        lineTo(mid + width, top + height)
        quadraticTo(mid + width * 0.5f, top + height * 0.94f, mid, top + height * 1.04f)
        close()
    }
    drawPath(p, if (shade) PageShade else Page)
    drawPath(p, Line, style = Stroke(width = height * 0.012f))
}
