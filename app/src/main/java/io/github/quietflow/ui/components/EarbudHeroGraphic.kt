package io.github.quietflow.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import io.github.quietflow.protocol.ConnectionStatus
import io.github.quietflow.protocol.NoiseControlMode

/**
 * Refined minimalist geometric TWS earbuds + V1 acoustic field animations.
 * Uses MaterialTheme.colorScheme tokens exclusively — zero gradients, zero raster assets.
 */
@Composable
fun EarbudHeroGraphic(
    noiseMode: NoiseControlMode,
    connectionStatus: ConnectionStatus,
    isOverEar: Boolean = false,
    isBluetoothOff: Boolean = false,
    showAcousticField: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val isConnected = connectionStatus == ConnectionStatus.CONNECTED

    val targetBodyColor = when {
        !isConnected -> colors.surfaceContainerHighest
        noiseMode == NoiseControlMode.OFF -> colors.secondaryContainer
        else -> colors.primaryContainer
    }
    val targetAccentColor = when {
        !isConnected -> colors.outlineVariant
        noiseMode == NoiseControlMode.OFF -> colors.outline
        else -> colors.primary
    }
    val targetDetailColor = when {
        !isConnected -> colors.onSurfaceVariant.copy(alpha = 0.45f)
        noiseMode == NoiseControlMode.OFF -> colors.onSecondaryContainer
        else -> colors.onPrimaryContainer
    }

    val bodyColor by animateColorAsState(
        targetValue = targetBodyColor,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "earbudBodyColor",
    )
    val accentColor by animateColorAsState(
        targetValue = targetAccentColor,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "earbudAccentColor",
    )
    val detailColor by animateColorAsState(
        targetValue = targetDetailColor,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "earbudDetailColor",
    )

    val ringIntensity by animateFloatAsState(
        targetValue = when {
            !isConnected -> 0f
            noiseMode == NoiseControlMode.DEEP_ANC -> 1.0f
            noiseMode == NoiseControlMode.COMFORT_ANC -> 0.72f
            noiseMode == NoiseControlMode.WIND_REDUCTION -> 0.88f
            noiseMode == NoiseControlMode.AMBIENT -> 0.92f
            else -> 0.15f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "ringIntensity",
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(132.dp),
    ) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val unit = size.minDimension / 132f

        // Acoustic field cues behind the earbuds
        if (showAcousticField && ringIntensity > 0.05f) {
            drawAcousticField(
                cx = cx,
                cy = cy,
                unit = unit,
                mode = noiseMode,
                intensity = ringIntensity,
                accentColor = accentColor,
                subtleColor = colors.outlineVariant,
            )
        }

        val highlightColor = colors.surfaceContainerLowest.copy(alpha = if (isConnected) 0.35f else 0.14f)
        if (connectionStatus == ConnectionStatus.DISCONNECTED) {
            drawDisconnectedGraphic(
                cx = cx,
                cy = cy,
                unit = unit,
                isBluetoothOff = isBluetoothOff,
                containerColor = colors.surfaceContainerHigh,
                ringColor = colors.outlineVariant,
                glyphColor = colors.onSurfaceVariant,
                slashColor = colors.error,
            )
        } else if (isOverEar) {
            drawOverEarHeadphones(
                cx = cx,
                cy = cy,
                unit = unit,
                bodyColor = bodyColor,
                highlightColor = highlightColor,
                accentColor = accentColor,
                detailColor = detailColor,
            )
        } else {
            // Refined V1 minimalist geometric TWS earbuds
            drawRefinedEarbud(
                center = Offset(cx - 46f * unit, cy),
                unit = unit,
                isLeft = true,
                bodyColor = bodyColor,
                highlightColor = highlightColor,
                accentColor = accentColor,
                detailColor = detailColor,
            )
            drawRefinedEarbud(
                center = Offset(cx + 46f * unit, cy),
                unit = unit,
                isLeft = false,
                bodyColor = bodyColor,
                highlightColor = highlightColor,
                accentColor = accentColor,
                detailColor = detailColor,
            )
        }
    }
}

private fun DrawScope.drawOverEarHeadphones(
    cx: Float,
    cy: Float,
    unit: Float,
    bodyColor: Color,
    highlightColor: Color,
    accentColor: Color,
    detailColor: Color,
) {
    // Minimalist headband arch connecting the twin earcups
    val archWidth = 76f * unit
    val archHeight = 72f * unit
    val archTopLeft = Offset(cx - archWidth / 2f, cy - 42f * unit)
    drawArc(
        color = bodyColor,
        startAngle = 192f,
        sweepAngle = 156f,
        useCenter = false,
        topLeft = archTopLeft,
        size = Size(archWidth, archHeight),
        style = Stroke(width = 7.5f * unit, cap = StrokeCap.Round),
    )
    drawArc(
        color = accentColor.copy(alpha = 0.65f),
        startAngle = 194f,
        sweepAngle = 152f,
        useCenter = false,
        topLeft = archTopLeft,
        size = Size(archWidth, archHeight),
        style = Stroke(width = 2.0f * unit, cap = StrokeCap.Round),
    )

    // Twin over-ear acoustic cups
    val cupW = 24f * unit
    val cupH = 42f * unit
    val padW = 10f * unit
    val padH = 30f * unit
    for (isLeft in listOf(true, false)) {
        val dir = if (isLeft) -1f else 1f
        val cupCenterX = cx + dir * 38f * unit
        val cupCenterY = cy + 6f * unit
        val cupTopLeft = Offset(cupCenterX - cupW / 2f, cupCenterY - cupH / 2f)

        rotate(degrees = if (isLeft) 8f else -8f, pivot = Offset(cupCenterX, cupCenterY)) {
            // Soft inner earpad cushion facing inward
            val padX = if (isLeft) cupTopLeft.x + cupW - padW * 0.45f else cupTopLeft.x - padW * 0.55f
            drawRoundRect(
                color = detailColor.copy(alpha = 0.22f),
                topLeft = Offset(padX, cupCenterY - padH / 2f),
                size = Size(padW, padH),
                cornerRadius = CornerRadius(5f * unit, 5f * unit),
            )

            // Outer earcup capsule shell
            drawRoundRect(
                color = bodyColor,
                topLeft = cupTopLeft,
                size = Size(cupW, cupH),
                cornerRadius = CornerRadius(12f * unit, 12f * unit),
            )
            // Subtle inner tonal highlight facet
            drawRoundRect(
                color = highlightColor,
                topLeft = Offset(
                    cupTopLeft.x + (if (isLeft) 3.5f else 12.5f) * unit,
                    cupTopLeft.y + 6f * unit,
                ),
                size = Size(8f * unit, cupH - 12f * unit),
                cornerRadius = CornerRadius(4f * unit, 4f * unit),
            )
            drawRoundRect(
                color = accentColor.copy(alpha = 0.68f),
                topLeft = cupTopLeft,
                size = Size(cupW, cupH),
                cornerRadius = CornerRadius(12f * unit, 12f * unit),
                style = Stroke(width = 1.6f * unit),
            )

        // Hinge stem accent
            val yokeX = cupCenterX - dir * 1f * unit
            drawLine(
                color = detailColor.copy(alpha = 0.55f),
                start = Offset(yokeX, cupTopLeft.y + 9f * unit),
                end = Offset(yokeX, cupTopLeft.y + 23f * unit),
                strokeWidth = 2.0f * unit,
                cap = StrokeCap.Round,
            )
        }
    }
}

private fun DrawScope.drawDisconnectedGraphic(
    cx: Float,
    cy: Float,
    unit: Float,
    isBluetoothOff: Boolean,
    containerColor: Color,
    ringColor: Color,
    glyphColor: Color,
    slashColor: Color,
) {
    // Dashed outer ring indicating standby / disconnected state
    drawCircle(
        color = ringColor.copy(alpha = if (isBluetoothOff) 0.45f else 0.7f),
        radius = 48f * unit,
        center = Offset(cx, cy),
        style = Stroke(
            width = 1.8f * unit,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f * unit, 5f * unit), 0f),
        ),
    )

    // Soft circular core container
    drawCircle(
        color = containerColor,
        radius = 36f * unit,
        center = Offset(cx, cy),
    )

    // Geometric Bluetooth rune
    val btPath = Path().apply {
        moveTo(cx - 7.5f * unit, cy - 8.5f * unit)
        lineTo(cx + 8.5f * unit, cy + 7.5f * unit)
        lineTo(cx, cy + 16f * unit)
        lineTo(cx, cy - 16f * unit)
        lineTo(cx + 8.5f * unit, cy - 7.5f * unit)
        lineTo(cx - 7.5f * unit, cy + 8.5f * unit)
    }
    drawPath(
        path = btPath,
        color = glyphColor.copy(alpha = if (isBluetoothOff) 0.5f else 0.85f),
        style = Stroke(
            width = 2.8f * unit,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        ),
    )

    if (isBluetoothOff) {
        // Bold diagonal slash for Bluetooth OFF
        drawLine(
            color = containerColor,
            start = Offset(cx - 17f * unit, cy - 15f * unit),
            end = Offset(cx + 17f * unit, cy + 15f * unit),
            strokeWidth = 5.4f * unit,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = slashColor.copy(alpha = 0.88f),
            start = Offset(cx - 16f * unit, cy - 14f * unit),
            end = Offset(cx + 16f * unit, cy + 14f * unit),
            strokeWidth = 2.8f * unit,
            cap = StrokeCap.Round,
        )
    } else {
        // Small detached link arc cues on left and right
        drawArc(
            color = ringColor,
            startAngle = 145f,
            sweepAngle = 70f,
            useCenter = false,
            topLeft = Offset(cx - 29f * unit, cy - 13f * unit),
            size = Size(16f * unit, 26f * unit),
            style = Stroke(width = 2.0f * unit, cap = StrokeCap.Round),
        )
        drawArc(
            color = ringColor,
            startAngle = -35f,
            sweepAngle = 70f,
            useCenter = false,
            topLeft = Offset(cx + 13f * unit, cy - 13f * unit),
            size = Size(16f * unit, 26f * unit),
            style = Stroke(width = 2.0f * unit, cap = StrokeCap.Round),
        )
    }
}

private fun DrawScope.drawAcousticField(
    cx: Float,
    cy: Float,
    unit: Float,
    mode: NoiseControlMode,
    intensity: Float,
    accentColor: Color,
    subtleColor: Color,
) {
    when (mode) {
        NoiseControlMode.DEEP_ANC, NoiseControlMode.COMFORT_ANC -> {
            val outerAlpha = 0.24f * intensity
            val innerAlpha = 0.42f * intensity
            val strokeW = 2.2f * unit
            drawCircle(
                color = accentColor.copy(alpha = outerAlpha),
                radius = (56f * unit) * (0.94f + 0.06f * intensity),
                center = Offset(cx, cy),
                style = Stroke(width = strokeW),
            )
            if (mode == NoiseControlMode.DEEP_ANC) {
                drawCircle(
                    color = accentColor.copy(alpha = innerAlpha),
                    radius = 40f * unit,
                    center = Offset(cx, cy),
                    style = Stroke(width = strokeW),
                )
            }
        }

        NoiseControlMode.WIND_REDUCTION -> {
            // V1 laminar horizontal airflow lines
            val strokeW = 2.4f * unit
            val waveColor = accentColor.copy(alpha = 0.48f * intensity)
            for (i in -1..1) {
                val yOffset = i * 16f * unit
                val path = Path().apply {
                    moveTo(cx - 88f * unit, cy + yOffset)
                    cubicTo(
                        cx - 32f * unit,
                        cy + yOffset - 10f * unit,
                        cx + 32f * unit,
                        cy + yOffset + 10f * unit,
                        cx + 88f * unit,
                        cy + yOffset,
                    )
                }
                drawPath(
                    path = path,
                    color = waveColor,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round),
                )
            }
        }

        NoiseControlMode.AMBIENT -> {
            // V1 outward open sound wave arcs
            val strokeW = 2.4f * unit
            val waveColor = accentColor.copy(alpha = 0.46f * intensity)
            for (step in 1..2) {
                val r = (18f + step * 11f) * unit
                drawArc(
                    color = waveColor,
                    startAngle = 140f,
                    sweepAngle = 80f,
                    useCenter = false,
                    topLeft = Offset(cx - 72f * unit - r, cy - r),
                    size = Size(r * 2f, r * 2f),
                    style = Stroke(width = strokeW, cap = StrokeCap.Round),
                )
                drawArc(
                    color = waveColor,
                    startAngle = -40f,
                    sweepAngle = 80f,
                    useCenter = false,
                    topLeft = Offset(cx + 72f * unit - r, cy - r),
                    size = Size(r * 2f, r * 2f),
                    style = Stroke(width = strokeW, cap = StrokeCap.Round),
                )
            }
        }

        NoiseControlMode.OFF -> {
            drawLine(
                color = subtleColor.copy(alpha = 0.35f),
                start = Offset(cx - 20f * unit, cy),
                end = Offset(cx + 20f * unit, cy),
                strokeWidth = 1.6f * unit,
                cap = StrokeCap.Round,
            )
        }
    }
}

private fun DrawScope.drawRefinedEarbud(
    center: Offset,
    unit: Float,
    isLeft: Boolean,
    bodyColor: Color,
    highlightColor: Color,
    accentColor: Color,
    detailColor: Color,
) {
    val tilt = if (isLeft) -6f else 6f
    val mirror = if (isLeft) 1f else -1f

    rotate(degrees = tilt, pivot = center) {
        // Sleek capsule stem (slightly slimmer and cleaner than raw V1)
        val stemWidth = 9.5f * unit
        val stemHeight = 42f * unit
        val stemTopLeft = Offset(
            x = center.x - stemWidth / 2f + mirror * 3.5f * unit,
            y = center.y - 2f * unit,
        )
        drawRoundRect(
            color = bodyColor,
            topLeft = stemTopLeft,
            size = Size(stemWidth, stemHeight),
            cornerRadius = CornerRadius(stemWidth / 2f, stemWidth / 2f),
        )
        drawRoundRect(
            color = accentColor.copy(alpha = 0.58f),
            topLeft = stemTopLeft,
            size = Size(stemWidth, stemHeight),
            cornerRadius = CornerRadius(stemWidth / 2f, stemWidth / 2f),
            style = Stroke(width = 1.5f * unit),
        )

        // Subtle inner ear-tip cushion angled inward
        val tipTopLeft = Offset(
            x = center.x + mirror * 3f * unit,
            y = center.y - 23f * unit,
        )
        drawRoundRect(
            color = detailColor.copy(alpha = 0.22f),
            topLeft = tipTopLeft,
            size = Size(13f * unit, 17f * unit),
            cornerRadius = CornerRadius(7f * unit, 7f * unit),
        )

        // Sleek vertical-squircle acoustic pod (replaces bulky circle so it won't look like a hammer)
        val podW = 24f * unit
        val podH = 30f * unit
        val podTopLeft = Offset(
            x = center.x - podW / 2f - mirror * 3f * unit,
            y = center.y - 30f * unit,
        )
        drawRoundRect(
            color = bodyColor,
            topLeft = podTopLeft,
            size = Size(podW, podH),
            cornerRadius = CornerRadius(12f * unit, 12f * unit),
        )
        // Subtle inner tonal highlight facet on outer pod edge
        drawRoundRect(
            color = highlightColor,
            topLeft = Offset(
                x = podTopLeft.x + (if (isLeft) 3f else 11f) * unit,
                y = podTopLeft.y + 4f * unit,
            ),
            size = Size(9f * unit, 18f * unit),
            cornerRadius = CornerRadius(4.5f * unit, 4.5f * unit),
        )
        drawRoundRect(
            color = accentColor.copy(alpha = 0.65f),
            topLeft = podTopLeft,
            size = Size(podW, podH),
            cornerRadius = CornerRadius(12f * unit, 12f * unit),
            style = Stroke(width = 1.6f * unit),
        )

        // Minimalist touch-sensor accent line along the stem
        val lineX = stemTopLeft.x + stemWidth / 2f
        drawLine(
            color = detailColor.copy(alpha = 0.65f),
            start = Offset(lineX, stemTopLeft.y + 11f * unit),
            end = Offset(lineX, stemTopLeft.y + 27f * unit),
            strokeWidth = 2.2f * unit,
            cap = StrokeCap.Round,
        )
    }
}
