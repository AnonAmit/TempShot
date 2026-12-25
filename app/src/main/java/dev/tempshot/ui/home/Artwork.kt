package dev.tempshot.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import dev.tempshot.ui.theme.LocalAccents

/** A small, resolution-independent stack of snapshots with an analog timer. */
@Composable
fun SnapshotArt(modifier: Modifier = Modifier) {
    val lime = LocalAccents.current.highlight
    Canvas(modifier) {
        val unit = minOf(size.width / 164f, size.height / 136f)
        scale(unit, unit, Offset.Zero) {
            val ink = Color(0xFF093F37)
            val green = Color(0xFF3F9880)
            val white = Color(0xFFF1FFED)
            val center = Offset(81f, 69f)
            drawCircle(Color(0x233AD9A6), 57f, center)
            drawCircle(Color(0x4554AE91), 65f, center, style = Stroke(1f))
            rotate(-16f, center) {
                drawRoundRect(ink, Offset(36f, 20f), Size(80f, 98f), CornerRadius(12f))
                drawRoundRect(Color(0xFFABA6E8), Offset(36f, 17f), Size(80f, 98f), CornerRadius(12f))
                drawRoundRect(Color(0xFFD6D6FF), Offset(40f, 21f), Size(72f, 90f), CornerRadius(9f), Stroke(1.3f))
            }
            rotate(9f, center) {
                drawRoundRect(Color(0x500A3A2A), Offset(49f, 22f), Size(85f, 97f), CornerRadius(12f))
                drawRoundRect(white, Offset(48f, 16f), Size(84f, 97f), CornerRadius(12f))
                drawRoundRect(Color(0xFFCBEEDC), Offset(54f, 22f), Size(72f, 67f), CornerRadius(7f))
                drawCircle(Color(0xFFFFCD75), 10f, Offset(76f, 40f))
                drawPath(Path().apply {
                    moveTo(54f, 70f)
                    lineTo(76f, 52f)
                    quadraticTo(79f, 49f, 82f, 52f)
                    lineTo(120f, 87f)
                    lineTo(61f, 89f)
                    quadraticTo(54f, 89f, 54f, 82f)
                    close()
                }, Color(0xFF74BA98))
                drawPath(Path().apply {
                    moveTo(54f, 79f)
                    quadraticTo(71f, 64f, 86f, 65f)
                    lineTo(102f, 47f)
                    quadraticTo(105f, 44f, 108f, 47f)
                    lineTo(126f, 66f)
                    lineTo(126f, 82f)
                    quadraticTo(126f, 89f, 119f, 89f)
                    lineTo(61f, 89f)
                    quadraticTo(54f, 89f, 54f, 82f)
                    close()
                }, green)
                drawLine(Color(0xFFA1D0BF), Offset(59f, 98f), Offset(90f, 98f), 4f, StrokeCap.Round)
                drawLine(Color(0xFFC0E5D7), Offset(59f, 105f), Offset(78f, 105f), 3f, StrokeCap.Round)
            }
            val clock = Offset(120f, 98f)
            drawCircle(ink, 30f, clock + Offset(0f, 2.5f))
            drawCircle(lime, 29f, clock)
            drawCircle(ink, 20f, clock, style = Stroke(2.8f))
            drawLine(ink, clock, clock + Offset(0f, -12f), 3.5f, StrokeCap.Round)
            drawLine(ink, clock, clock + Offset(9f, 5f), 3.5f, StrokeCap.Round)
            drawCircle(ink, 2.6f, clock)
            glint(19f, 41f, 9f, lime)
            glint(147f, 32f, 7.5f, white)
            glint(50f, 119f, 6.5f, white)
            drawCircle(lime, 2.6f, Offset(16f, 81f))
            drawCircle(white, 2f, Offset(132f, 10f))
        }
    }
}

private fun DrawScope.glint(x: Float, y: Float, r: Float, color: Color) {
    drawPath(Path().apply {
        moveTo(x, y - r)
        quadraticTo(x + 1, y - 1, x + r, y)
        quadraticTo(x + 1, y + 1, x, y + r)
        quadraticTo(x - 1, y + 1, x - r, y)
        quadraticTo(x - 1, y - 1, x, y - r)
        close()
    }, color)
}
