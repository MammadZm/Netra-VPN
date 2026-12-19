package com.netra.vpn.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke

/**
 * NETRA brand mark: a stylized eye whose iris doubles as a network node,
 * drawn with the brand gradient.
 */
@Composable
fun NetraLogo(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokeWidth = w * 0.065f
        val brush: Brush = Brush.horizontalGradient(NetraColors.BrandGradient)

        val outline = Path().apply {
            moveTo(w * 0.06f, h * 0.5f)
            quadraticBezierTo(w * 0.5f, h * 0.02f, w * 0.94f, h * 0.5f)
            quadraticBezierTo(w * 0.5f, h * 0.98f, w * 0.06f, h * 0.5f)
            close()
        }
        drawPath(
            path = outline,
            brush = brush,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )

        drawCircle(
            brush = brush,
            radius = w * 0.18f,
            center = Offset(w * 0.5f, h * 0.5f),
            style = Stroke(width = strokeWidth),
        )
        drawCircle(
            color = NetraColors.LimeGreen,
            radius = w * 0.075f,
            center = Offset(w * 0.5f, h * 0.5f),
        )
        drawCircle(
            color = NetraColors.Teal,
            radius = w * 0.028f,
            center = Offset(w * 0.88f, h * 0.5f),
        )
        drawCircle(
            color = NetraColors.ElectricBlue,
            radius = w * 0.028f,
            center = Offset(w * 0.12f, h * 0.5f),
        )
    }
}
