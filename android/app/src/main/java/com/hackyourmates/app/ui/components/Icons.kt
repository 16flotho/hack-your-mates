package com.hackyourmates.app.ui.components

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
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hackyourmates.app.ui.theme.Ink

@Composable
fun ShieldIcon(
    tint: Color = Ink,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    checked: Boolean = false,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.1f
        val path = Path().apply {
            moveTo(w * 0.5f, h * 0.1f)
            lineTo(w * 0.16f, h * 0.24f)
            lineTo(w * 0.16f, h * 0.52f)
            cubicTo(w * 0.16f, h * 0.72f, w * 0.30f, h * 0.86f, w * 0.5f, h * 0.92f)
            cubicTo(w * 0.70f, h * 0.86f, w * 0.84f, h * 0.72f, w * 0.84f, h * 0.52f)
            lineTo(w * 0.84f, h * 0.24f)
            close()
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        if (checked) {
            val check = Path().apply {
                moveTo(w * 0.36f, h * 0.52f)
                lineTo(w * 0.46f, h * 0.62f)
                lineTo(w * 0.66f, h * 0.42f)
            }
            drawPath(
                path = check,
                color = tint,
                style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}

@Composable
fun MailIcon(
    tint: Color = Ink,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.095f
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.12f, h * 0.22f),
            size = Size(w * 0.76f, h * 0.56f),
            cornerRadius = CornerRadius(w * 0.1f, w * 0.1f),
            style = Stroke(width = stroke, join = StrokeJoin.Round),
        )
        val flap = Path().apply {
            moveTo(w * 0.15f, h * 0.28f)
            lineTo(w * 0.50f, h * 0.56f)
            lineTo(w * 0.85f, h * 0.28f)
        }
        drawPath(
            path = flap,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@Composable
fun VideoIcon(
    tint: Color = Ink,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.095f
        // Camera body
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.12f, h * 0.30f),
            size = Size(w * 0.52f, h * 0.40f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
            style = Stroke(width = stroke, join = StrokeJoin.Round),
        )
        // Lens triangle
        val lens = Path().apply {
            moveTo(w * 0.70f, h * 0.44f)
            lineTo(w * 0.86f, h * 0.33f)
            lineTo(w * 0.86f, h * 0.67f)
            lineTo(w * 0.70f, h * 0.56f)
            close()
        }
        drawPath(
            path = lens,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@Composable
fun PhoneIcon(
    tint: Color = Ink,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.1f
        val handset = Path().apply {
            moveTo(w * 0.27f, h * 0.16f)
            lineTo(w * 0.39f, h * 0.16f)
            lineTo(w * 0.44f, h * 0.35f)
            lineTo(w * 0.34f, h * 0.43f)
            cubicTo(w * 0.39f, h * 0.54f, w * 0.46f, h * 0.61f, w * 0.57f, h * 0.66f)
            lineTo(w * 0.65f, h * 0.56f)
            lineTo(w * 0.84f, h * 0.61f)
            lineTo(w * 0.84f, h * 0.73f)
            cubicTo(w * 0.84f, h * 0.81f, w * 0.77f, h * 0.86f, w * 0.69f, h * 0.85f)
            cubicTo(w * 0.38f, h * 0.82f, w * 0.18f, h * 0.62f, w * 0.15f, h * 0.31f)
            cubicTo(w * 0.14f, h * 0.23f, w * 0.19f, h * 0.16f, w * 0.27f, h * 0.16f)
            close()
        }
        drawPath(
            path = handset,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@Composable
fun PhoneOffIcon(
    tint: Color = Ink,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.1f
        val arc = Path().apply {
            moveTo(w * 0.14f, h * 0.56f)
            cubicTo(w * 0.28f, h * 0.34f, w * 0.72f, h * 0.34f, w * 0.86f, h * 0.56f)
            lineTo(w * 0.78f, h * 0.67f)
            lineTo(w * 0.64f, h * 0.60f)
            lineTo(w * 0.64f, h * 0.50f)
            cubicTo(w * 0.55f, h * 0.47f, w * 0.45f, h * 0.47f, w * 0.36f, h * 0.50f)
            lineTo(w * 0.36f, h * 0.60f)
            lineTo(w * 0.22f, h * 0.67f)
            close()
        }
        drawPath(
            path = arc,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@Composable
fun TargetIcon(
    tint: Color = Ink,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.09f
        val center = Offset(w * 0.5f, h * 0.5f)
        drawCircle(color = tint, radius = w * 0.36f, center = center, style = Stroke(width = stroke))
        drawCircle(color = tint, radius = w * 0.18f, center = center, style = Stroke(width = stroke))
        drawCircle(color = tint, radius = w * 0.06f, center = center)
        drawLine(tint, Offset(w * 0.5f, h * 0.06f), Offset(w * 0.5f, h * 0.22f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.5f, h * 0.78f), Offset(w * 0.5f, h * 0.94f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.06f, h * 0.5f), Offset(w * 0.22f, h * 0.5f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.78f, h * 0.5f), Offset(w * 0.94f, h * 0.5f), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

@Composable
fun HookIcon(
    tint: Color = Ink,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.1f
        drawCircle(
            color = tint,
            radius = w * 0.09f,
            center = Offset(w * 0.58f, h * 0.18f),
            style = Stroke(width = stroke),
        )
        val hook = Path().apply {
            moveTo(w * 0.58f, h * 0.27f)
            lineTo(w * 0.58f, h * 0.66f)
            cubicTo(w * 0.58f, h * 0.86f, w * 0.24f, h * 0.86f, w * 0.24f, h * 0.64f)
            lineTo(w * 0.24f, h * 0.54f)
            lineTo(w * 0.34f, h * 0.60f)
        }
        drawPath(
            path = hook,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@Composable
fun FishIcon(
    tint: Color = Ink,
    filled: Boolean = false,
    modifier: Modifier = Modifier,
    size: Dp = 26.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.085f
        val body = Path().apply {
            moveTo(w * 0.14f, h * 0.5f)
            cubicTo(w * 0.32f, h * 0.22f, w * 0.62f, h * 0.22f, w * 0.74f, h * 0.5f)
            lineTo(w * 0.90f, h * 0.30f)
            lineTo(w * 0.90f, h * 0.70f)
            lineTo(w * 0.74f, h * 0.5f)
            cubicTo(w * 0.62f, h * 0.78f, w * 0.32f, h * 0.78f, w * 0.14f, h * 0.5f)
            close()
        }
        if (filled) {
            drawPath(path = body, color = tint)
        }
        drawPath(
            path = body,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawCircle(
            color = if (filled) Color.White else tint,
            radius = w * 0.045f,
            center = Offset(w * 0.31f, h * 0.46f),
        )
    }
}

@Composable
fun MicIcon(
    tint: Color = Ink,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.095f
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.36f, h * 0.12f),
            size = Size(w * 0.28f, h * 0.44f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
            style = Stroke(width = stroke),
        )
        val cradle = Path().apply {
            moveTo(w * 0.24f, h * 0.46f)
            cubicTo(w * 0.24f, h * 0.74f, w * 0.76f, h * 0.74f, w * 0.76f, h * 0.46f)
        }
        drawPath(
            path = cradle,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        drawLine(tint, Offset(w * 0.5f, h * 0.68f), Offset(w * 0.5f, h * 0.86f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.34f, h * 0.86f), Offset(w * 0.66f, h * 0.86f), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

@Composable
fun CheckIcon(
    tint: Color = Ink,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.20f, h * 0.52f)
            lineTo(w * 0.42f, h * 0.74f)
            lineTo(w * 0.82f, h * 0.28f)
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = w * 0.13f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@Composable
fun AlertTriangleIcon(
    tint: Color = Ink,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.095f
        val tri = Path().apply {
            moveTo(w * 0.5f, h * 0.14f)
            lineTo(w * 0.88f, h * 0.84f)
            lineTo(w * 0.12f, h * 0.84f)
            close()
        }
        drawPath(
            path = tri,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawLine(tint, Offset(w * 0.5f, h * 0.38f), Offset(w * 0.5f, h * 0.58f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawCircle(tint, radius = w * 0.055f, center = Offset(w * 0.5f, h * 0.71f))
    }
}

@Composable
fun LockIcon(
    tint: Color = Ink,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.095f
        val shackle = Path().apply {
            moveTo(w * 0.32f, h * 0.44f)
            lineTo(w * 0.32f, h * 0.30f)
            cubicTo(w * 0.32f, h * 0.14f, w * 0.68f, h * 0.14f, w * 0.68f, h * 0.30f)
            lineTo(w * 0.68f, h * 0.44f)
        }
        drawPath(
            path = shackle,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.22f, h * 0.44f),
            size = Size(w * 0.56f, h * 0.42f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
            style = Stroke(width = stroke, join = StrokeJoin.Round),
        )
        drawCircle(tint, radius = w * 0.055f, center = Offset(w * 0.5f, h * 0.65f))
    }
}

@Composable
fun ArrowRightIcon(
    tint: Color = Ink,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.11f
        drawLine(tint, Offset(w * 0.18f, h * 0.5f), Offset(w * 0.80f, h * 0.5f), strokeWidth = stroke, cap = StrokeCap.Round)
        val head = Path().apply {
            moveTo(w * 0.56f, h * 0.26f)
            lineTo(w * 0.82f, h * 0.5f)
            lineTo(w * 0.56f, h * 0.74f)
        }
        drawPath(head, tint, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun BackIcon(
    tint: Color = Ink,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.11f
        drawLine(tint, Offset(w * 0.82f, h * 0.5f), Offset(w * 0.20f, h * 0.5f), strokeWidth = stroke, cap = StrokeCap.Round)
        val head = Path().apply {
            moveTo(w * 0.44f, h * 0.26f)
            lineTo(w * 0.18f, h * 0.5f)
            lineTo(w * 0.44f, h * 0.74f)
        }
        drawPath(head, tint, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun HomeIcon(
    tint: Color = Ink,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.1f
        val roof = Path().apply {
            moveTo(w * 0.12f, h * 0.48f)
            lineTo(w * 0.5f, h * 0.14f)
            lineTo(w * 0.88f, h * 0.48f)
        }
        drawPath(
            path = roof,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.22f, h * 0.43f),
            end = Offset(w * 0.22f, h * 0.86f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.78f, h * 0.43f),
            end = Offset(w * 0.78f, h * 0.86f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.22f, h * 0.86f),
            end = Offset(w * 0.78f, h * 0.86f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.43f, h * 0.86f),
            end = Offset(w * 0.43f, h * 0.61f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.57f, h * 0.86f),
            end = Offset(w * 0.57f, h * 0.61f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.43f, h * 0.61f),
            end = Offset(w * 0.57f, h * 0.61f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
fun BookIcon(
    tint: Color = Ink,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.095f
        val leftPage = Path().apply {
            moveTo(w * 0.14f, h * 0.22f)
            lineTo(w * 0.48f, h * 0.26f)
            lineTo(w * 0.48f, h * 0.82f)
            lineTo(w * 0.14f, h * 0.78f)
            close()
        }
        val rightPage = Path().apply {
            moveTo(w * 0.86f, h * 0.22f)
            lineTo(w * 0.52f, h * 0.26f)
            lineTo(w * 0.52f, h * 0.82f)
            lineTo(w * 0.86f, h * 0.78f)
            close()
        }
        drawPath(leftPage, tint, style = Stroke(width = stroke, join = StrokeJoin.Round))
        drawPath(rightPage, tint, style = Stroke(width = stroke, join = StrokeJoin.Round))
    }
}

@Composable
fun UsersIcon(
    tint: Color = Ink,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.095f
        drawCircle(tint, radius = w * 0.14f, center = Offset(w * 0.36f, h * 0.34f), style = Stroke(width = stroke))
        val arc1 = Path().apply {
            moveTo(w * 0.14f, h * 0.80f)
            cubicTo(w * 0.14f, h * 0.56f, w * 0.58f, h * 0.56f, w * 0.58f, h * 0.80f)
        }
        drawPath(arc1, tint, style = Stroke(width = stroke, cap = StrokeCap.Round))
        drawCircle(tint, radius = w * 0.11f, center = Offset(w * 0.68f, h * 0.38f), style = Stroke(width = stroke))
        val arc2 = Path().apply {
            moveTo(w * 0.64f, h * 0.58f)
            cubicTo(w * 0.76f, h * 0.58f, w * 0.86f, h * 0.66f, w * 0.86f, h * 0.80f)
        }
        drawPath(arc2, tint, style = Stroke(width = stroke, cap = StrokeCap.Round))
    }
}

@Composable
fun SettingsIcon(
    tint: Color = Ink,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.095f
        val cx = w * 0.5f
        val cy = h * 0.5f
        val teeth = 8
        val outerR = w * 0.45f
        val innerR = w * 0.33f
        val step = (2 * Math.PI / teeth).toFloat()
        val toothHalf = step * 0.20f // half angular width of a tooth tip
        val rootHalf = step * 0.30f // half angular width of a tooth base
        val gear = Path()
        for (i in 0 until teeth) {
            val a = i * step - (Math.PI / 2).toFloat()
            fun pt(angle: Float, r: Float) =
                Offset(cx + r * kotlin.math.cos(angle), cy + r * kotlin.math.sin(angle))
            val p1 = pt(a - rootHalf, innerR)
            val p2 = pt(a - toothHalf, outerR)
            val p3 = pt(a + toothHalf, outerR)
            val p4 = pt(a + rootHalf, innerR)
            if (i == 0) gear.moveTo(p1.x, p1.y) else gear.lineTo(p1.x, p1.y)
            gear.lineTo(p2.x, p2.y)
            gear.lineTo(p3.x, p3.y)
            gear.lineTo(p4.x, p4.y)
            // connect along the body to the next tooth's root
            val next = a + step - rootHalf
            val mid = pt((a + rootHalf + next) / 2f, innerR)
            gear.lineTo(mid.x, mid.y)
        }
        gear.close()
        drawPath(
            gear,
            tint,
            style = Stroke(width = stroke * 0.9f, join = StrokeJoin.Round, cap = StrokeCap.Round),
        )
        drawCircle(tint, radius = w * 0.13f, center = Offset(cx, cy), style = Stroke(width = stroke))
    }
}

@Composable
fun ShareIcon(
    tint: Color = Ink,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.095f
        drawCircle(tint, radius = w * 0.11f, center = Offset(w * 0.72f, h * 0.22f), style = Stroke(width = stroke))
        drawCircle(tint, radius = w * 0.11f, center = Offset(w * 0.26f, h * 0.50f), style = Stroke(width = stroke))
        drawCircle(tint, radius = w * 0.11f, center = Offset(w * 0.72f, h * 0.78f), style = Stroke(width = stroke))
        drawLine(tint, Offset(w * 0.36f, h * 0.44f), Offset(w * 0.62f, h * 0.28f), strokeWidth = stroke)
        drawLine(tint, Offset(w * 0.36f, h * 0.56f), Offset(w * 0.62f, h * 0.72f), strokeWidth = stroke)
    }
}

@Composable
fun VolumeIcon(
    tint: Color = Ink,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.095f
        val speaker = Path().apply {
            moveTo(w * 0.16f, h * 0.40f)
            lineTo(w * 0.32f, h * 0.40f)
            lineTo(w * 0.52f, h * 0.22f)
            lineTo(w * 0.52f, h * 0.78f)
            lineTo(w * 0.32f, h * 0.60f)
            lineTo(w * 0.16f, h * 0.60f)
            close()
        }
        drawPath(speaker, tint, style = Stroke(width = stroke, join = StrokeJoin.Round))
        val wave1 = Path().apply {
            moveTo(w * 0.66f, h * 0.36f)
            cubicTo(w * 0.74f, h * 0.44f, w * 0.74f, h * 0.56f, w * 0.66f, h * 0.64f)
        }
        val wave2 = Path().apply {
            moveTo(w * 0.78f, h * 0.26f)
            cubicTo(w * 0.90f, h * 0.40f, w * 0.90f, h * 0.60f, w * 0.78f, h * 0.74f)
        }
        drawPath(wave1, tint, style = Stroke(width = stroke, cap = StrokeCap.Round))
        drawPath(wave2, tint, style = Stroke(width = stroke, cap = StrokeCap.Round))
    }
}

@Composable
fun ChevronIcon(
    tint: Color = Ink,
    rotated: Boolean = false,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.11f
        val path = if (rotated) {
            Path().apply {
                moveTo(w * 0.26f, h * 0.36f)
                lineTo(w * 0.50f, h * 0.64f)
                lineTo(w * 0.74f, h * 0.36f)
            }
        } else {
            Path().apply {
                moveTo(w * 0.36f, h * 0.26f)
                lineTo(w * 0.64f, h * 0.50f)
                lineTo(w * 0.36f, h * 0.74f)
            }
        }
        drawPath(path, tint, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun SparkIcon(
    tint: Color = Ink,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.50f, h * 0.10f)
            lineTo(w * 0.60f, h * 0.40f)
            lineTo(w * 0.90f, h * 0.50f)
            lineTo(w * 0.60f, h * 0.60f)
            lineTo(w * 0.50f, h * 0.90f)
            lineTo(w * 0.40f, h * 0.60f)
            lineTo(w * 0.10f, h * 0.50f)
            lineTo(w * 0.40f, h * 0.40f)
            close()
        }
        drawPath(path, tint)
    }
}
