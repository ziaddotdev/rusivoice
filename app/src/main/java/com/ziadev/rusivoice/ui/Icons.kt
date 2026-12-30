package com.ziadev.rusivoice.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Hand-drawn icons, so the app does not pull in the 10 MB icon pack. */

@Composable
fun MicIcon(iconSize: Dp = 34.dp, color: Color = Color.Black) {
    Canvas(Modifier.size(iconSize)) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.095f
        val capsuleWidth = w * 0.32f
        val capsuleHeight = h * 0.46f
        drawRoundRect(
            color = color,
            topLeft = Offset((w - capsuleWidth) / 2f, h * 0.06f),
            size = Size(capsuleWidth, capsuleHeight),
            cornerRadius = CornerRadius(capsuleWidth / 2f, capsuleWidth / 2f)
        )
        drawArc(
            color = color,
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.22f, h * 0.26f),
            size = Size(w * 0.56f, h * 0.42f),
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
        drawLine(
            color = color,
            start = Offset(w * 0.5f, h * 0.68f),
            end = Offset(w * 0.5f, h * 0.9f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun PlayIcon(iconSize: Dp = 18.dp, color: Color = Color.Black) {
    Canvas(Modifier.size(iconSize)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.26f, h * 0.16f)
            lineTo(w * 0.84f, h * 0.5f)
            lineTo(w * 0.26f, h * 0.84f)
            close()
        }
        drawPath(path, color)
    }
}

@Composable
fun StopIcon(iconSize: Dp = 18.dp, color: Color = Color.Black) {
    Canvas(Modifier.size(iconSize)) {
        val w = size.width
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.22f, w * 0.22f),
            size = Size(w * 0.56f, w * 0.56f),
            cornerRadius = CornerRadius(w * 0.1f, w * 0.1f)
        )
    }
}

@Composable
fun CopyIcon(iconSize: Dp = 18.dp, color: Color = Color.Yellow) {
    Canvas(Modifier.size(iconSize)) {
        val s = size.width
        val stroke = s * 0.085f
        drawRoundRect(
            color = color,
            topLeft = Offset(s * 0.08f, s * 0.08f),
            size = Size(s * 0.56f, s * 0.56f),
            cornerRadius = CornerRadius(s * 0.12f, s * 0.12f),
            style = Stroke(width = stroke)
        )
        drawRoundRect(
            color = color,
            topLeft = Offset(s * 0.34f, s * 0.34f),
            size = Size(s * 0.56f, s * 0.56f),
            cornerRadius = CornerRadius(s * 0.12f, s * 0.12f),
            style = Stroke(width = stroke)
        )
    }
}

@Composable
fun DownloadIcon(iconSize: Dp = 18.dp, color: Color = Color.Yellow) {
    Canvas(Modifier.size(iconSize)) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.09f
        drawLine(
            color = color,
            start = Offset(w * 0.5f, h * 0.12f),
            end = Offset(w * 0.5f, h * 0.62f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(color, Offset(w * 0.28f, h * 0.42f), Offset(w * 0.5f, h * 0.64f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.72f, h * 0.42f), Offset(w * 0.5f, h * 0.64f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(
            color = color,
            start = Offset(w * 0.2f, h * 0.88f),
            end = Offset(w * 0.8f, h * 0.88f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun ShareIcon(iconSize: Dp = 18.dp, color: Color = Color.Yellow) {
    Canvas(Modifier.size(iconSize)) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.08f
        val r = w * 0.1f
        val left = Offset(w * 0.22f, h * 0.5f)
        val topRight = Offset(w * 0.78f, h * 0.22f)
        val bottomRight = Offset(w * 0.78f, h * 0.78f)
        drawLine(color, left, topRight, strokeWidth = stroke)
        drawLine(color, left, bottomRight, strokeWidth = stroke)
        drawCircle(color, r, left)
        drawCircle(color, r, topRight)
        drawCircle(color, r, bottomRight)
    }
}
