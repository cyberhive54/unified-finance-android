package com.ezfinance.app.ui.common

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Stroke icons missing from material-icons-core (mic, scan corners), drawn to match the mock. */
val MicIcon: ImageVector by lazy {
    ImageVector.Builder(name = "Mic", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            // capsule
            moveTo(9f, 11f)
            curveTo(9f, 5.5f, 9.8f, 3f, 12f, 3f)
            curveTo(14.2f, 3f, 15f, 5.5f, 15f, 11f)
            lineTo(15f, 12f)
            curveTo(15f, 14f, 14f, 15f, 12f, 15f)
            curveTo(10f, 15f, 9f, 14f, 9f, 12f)
            close()
            // cradle
            moveTo(5f, 11f)
            curveTo(5f, 16.5f, 8f, 19f, 12f, 19f)
            curveTo(16f, 19f, 19f, 16.5f, 19f, 11f)
            // stem + base
            moveTo(12f, 19f)
            lineTo(12f, 22f)
            moveTo(8.5f, 22f)
            lineTo(15.5f, 22f)
        }
    }.build()
}

val ScanIcon: ImageVector by lazy {
    ImageVector.Builder(name = "Scan", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(4f, 8f); lineTo(4f, 4f); lineTo(8f, 4f)
            moveTo(16f, 4f); lineTo(20f, 4f); lineTo(20f, 8f)
            moveTo(20f, 16f); lineTo(20f, 20f); lineTo(16f, 20f)
            moveTo(8f, 20f); lineTo(4f, 20f); lineTo(4f, 16f)
            moveTo(5f, 12f); lineTo(19f, 12f)
        }
    }.build()
}
