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

/** Privacy eye (Home redesign): outline eye, pupil as a stroked circle. */
val EyeIcon: ImageVector by lazy {
    ImageVector.Builder(name = "Eye", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(2f, 12f)
            curveTo(5.5f, 5.8f, 8.7f, 5.5f, 12f, 5.5f)
            curveTo(15.3f, 5.5f, 18.5f, 5.8f, 22f, 12f)
            curveTo(18.5f, 18.2f, 15.3f, 18.5f, 12f, 18.5f)
            curveTo(8.7f, 18.5f, 5.5f, 18.2f, 2f, 12f)
            close()
            moveTo(9f, 12f)
            curveTo(9f, 10.3f, 10.3f, 9f, 12f, 9f)
            curveTo(13.7f, 9f, 15f, 10.3f, 15f, 12f)
            curveTo(15f, 13.7f, 13.7f, 15f, 12f, 15f)
            curveTo(10.3f, 15f, 9f, 13.7f, 9f, 12f)
            close()
        }
    }.build()
}

/** Eye with slash: amounts hidden. */
val EyeOffIcon: ImageVector by lazy {
    ImageVector.Builder(name = "EyeOff", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(2f, 12f)
            curveTo(5.5f, 5.8f, 8.7f, 5.5f, 12f, 5.5f)
            curveTo(15.3f, 5.5f, 18.5f, 5.8f, 22f, 12f)
            curveTo(18.5f, 18.2f, 15.3f, 18.5f, 12f, 18.5f)
            curveTo(8.7f, 18.5f, 5.5f, 18.2f, 2f, 12f)
            close()
            moveTo(4f, 4f)
            lineTo(20f, 20f)
        }
    }.build()
}

/** Landmark/bank glyph for account cards (pediment, columns, base). */
val BankIcon: ImageVector by lazy {
    ImageVector.Builder(name = "Bank", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(3f, 10f)
            lineTo(12f, 4.5f)
            lineTo(21f, 10f)
            moveTo(4.5f, 11.5f)
            lineTo(19.5f, 11.5f)
            moveTo(6.5f, 13f)
            lineTo(6.5f, 18f)
            moveTo(12f, 13f)
            lineTo(12f, 18f)
            moveTo(17.5f, 13f)
            lineTo(17.5f, 18f)
            moveTo(3.5f, 20f)
            lineTo(20.5f, 20f)
        }
    }.build()
}

/** Download-to-tray glyph for the Import action. */
val DownloadIcon: ImageVector by lazy {
    ImageVector.Builder(name = "Download", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(12f, 4f)
            lineTo(12f, 14f)
            moveTo(8.5f, 10.5f)
            lineTo(12f, 14f)
            lineTo(15.5f, 10.5f)
            moveTo(4f, 16f)
            lineTo(4f, 19f)
            lineTo(20f, 19f)
            lineTo(20f, 16f)
        }
    }.build()
}

/** Alert circle for the unconverted-rates strip. */
val AlertIcon: ImageVector by lazy {
    ImageVector.Builder(name = "Alert", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(12f, 3.5f)
            curveTo(7f, 3.5f, 3.5f, 7f, 3.5f, 12f)
            curveTo(3.5f, 17f, 7f, 20.5f, 12f, 20.5f)
            curveTo(17f, 20.5f, 20.5f, 17f, 20.5f, 12f)
            curveTo(20.5f, 7f, 17f, 3.5f, 12f, 3.5f)
            close()
            moveTo(12f, 8f)
            lineTo(12f, 13f)
            moveTo(12f, 16.2f)
            lineTo(12f, 16.4f)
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

/** Paperclip for the Munim attachment action. */
val ClipIcon: ImageVector by lazy {
    ImageVector.Builder(name = "Clip", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(21.4f, 11.1f)
            lineTo(12.3f, 20.2f)
            curveTo(9.4f, 23.1f, 3.5f, 17.3f, 6.4f, 14.4f)
            lineTo(15.0f, 5.8f)
            curveTo(17.9f, 2.9f, 22.2f, 7.2f, 19.3f, 10.2f)
            lineTo(10.7f, 18.7f)
            curveTo(8.8f, 20.6f, 5.0f, 16.9f, 6.9f, 15.0f)
            lineTo(14.0f, 7.9f)
        }
    }.build()
}

/** Camera for the Munim capture action. */
val CameraIcon: ImageVector by lazy {
    ImageVector.Builder(name = "Camera", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(14.5f, 4f)
            lineTo(9.5f, 4f)
            lineTo(7f, 7f)
            lineTo(4f, 7f)
            curveTo(2.9f, 7f, 2f, 7.9f, 2f, 9f)
            lineTo(2f, 18f)
            curveTo(2f, 19.1f, 2.9f, 20f, 4f, 20f)
            lineTo(20f, 20f)
            curveTo(21.1f, 20f, 22f, 19.1f, 22f, 18f)
            lineTo(22f, 9f)
            curveTo(22f, 7.9f, 21.1f, 7f, 20f, 7f)
            lineTo(17f, 7f)
            lineTo(14.5f, 4f)
            close()
            moveTo(12f, 10f)
            curveTo(13.7f, 10f, 15f, 11.3f, 15f, 13f)
            curveTo(15f, 14.7f, 13.7f, 16f, 12f, 16f)
            curveTo(10.3f, 16f, 9f, 14.7f, 9f, 13f)
            curveTo(9f, 11.3f, 10.3f, 10f, 12f, 10f)
            close()
        }
    }.build()
}

/** Arrow-up send glyph for the merged Munim bar button. */
val SendArrowIcon: ImageVector by lazy {
    ImageVector.Builder(name = "SendArrow", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.0f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(12f, 19f)
            lineTo(12f, 5f)
            moveTo(6f, 11f)
            lineTo(12f, 5f)
            lineTo(18f, 11f)
        }
    }.build()
}

/** Filled square stop glyph for the listening state. */
val StopIcon: ImageVector by lazy {
    ImageVector.Builder(name = "Stop", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(7f, 7f)
            lineTo(17f, 7f)
            lineTo(17f, 17f)
            lineTo(7f, 17f)
            close()
        }
    }.build()
}
