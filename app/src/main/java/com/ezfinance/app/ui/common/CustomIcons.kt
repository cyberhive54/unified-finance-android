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

/** Wallet for the Finance hub (audit L7): rounded body, card slot and dot. */
val WalletIcon: ImageVector by lazy {
    ImageVector.Builder(name = "Wallet", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(6f, 6f)
            lineTo(18.5f, 6f)
            curveTo(19.9f, 6f, 21f, 7.1f, 21f, 8.5f)
            lineTo(21f, 15.5f)
            curveTo(21f, 16.9f, 19.9f, 18f, 18.5f, 18f)
            lineTo(6f, 18f)
            curveTo(4.6f, 18f, 3.5f, 16.9f, 3.5f, 15.5f)
            lineTo(3.5f, 8.5f)
            curveTo(3.5f, 7.1f, 4.6f, 6f, 6f, 6f)
            close()
            moveTo(14.5f, 10.5f)
            lineTo(18f, 10.5f)
            moveTo(15.6f, 14f)
            curveTo(16.5f, 14f, 17.2f, 13.3f, 17.2f, 12.4f)
            curveTo(17.2f, 11.5f, 16.5f, 10.8f, 15.6f, 10.8f)
            curveTo(14.7f, 10.8f, 14f, 11.5f, 14f, 12.4f)
            curveTo(14f, 13.3f, 14.7f, 14f, 15.6f, 14f)
            close()
        }
    }.build()
}

/** Two-person group glyph for the Splitee hub (audit L7). */
val GroupPeopleIcon: ImageVector by lazy {
    ImageVector.Builder(name = "GroupPeople", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            // main head
            moveTo(9f, 5.6f)
            curveTo(11f, 5.6f, 12.2f, 6.9f, 12.2f, 8.5f)
            curveTo(12.2f, 10.1f, 11f, 11.4f, 9f, 11.4f)
            curveTo(7f, 11.4f, 5.8f, 10.1f, 5.8f, 8.5f)
            curveTo(5.8f, 6.9f, 7f, 5.6f, 9f, 5.6f)
            close()
            // main shoulders
            moveTo(3.5f, 19.5f)
            curveTo(3.5f, 15.8f, 6.2f, 14f, 9f, 14f)
            curveTo(11.8f, 14f, 14.5f, 15.8f, 14.5f, 19.5f)
            // second head (right, slightly smaller/behind)
            moveTo(17.2f, 6.8f)
            curveTo(18.6f, 6.8f, 19.7f, 7.9f, 19.7f, 9.3f)
            curveTo(19.7f, 10.7f, 18.6f, 11.8f, 17.2f, 11.8f)
            curveTo(15.8f, 11.8f, 14.7f, 10.7f, 14.7f, 9.3f)
            curveTo(14.7f, 7.9f, 15.8f, 6.8f, 17.2f, 6.8f)
            close()
            // second shoulders
            moveTo(15.8f, 19.5f)
            curveTo(16.1f, 16.6f, 18.3f, 15.2f, 20.5f, 15.6f)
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

/** Arrow up-right (money out). */
val ArrowOutIcon: ImageVector by lazy {
    ImageVector.Builder(name = "ArrowOut", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(7f, 17f)
            lineTo(17f, 7f)
            moveTo(8f, 7f)
            lineTo(17f, 7f)
            lineTo(17f, 16f)
        }
    }.build()
}

/** Arrow down-left (money in). */
val ArrowInIcon: ImageVector by lazy {
    ImageVector.Builder(name = "ArrowIn", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(17f, 7f)
            lineTo(7f, 17f)
            moveTo(16f, 17f)
            lineTo(7f, 17f)
            lineTo(7f, 8f)
        }
    }.build()
}

/** Single person (ledger contact). */
val PersonIcon: ImageVector by lazy {
    ImageVector.Builder(name = "Person", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(12f, 4.5f)
            curveTo(13.9f, 4.5f, 15.5f, 6.1f, 15.5f, 8f)
            curveTo(15.5f, 9.9f, 13.9f, 11.5f, 12f, 11.5f)
            curveTo(10.1f, 11.5f, 8.5f, 9.9f, 8.5f, 8f)
            curveTo(8.5f, 6.1f, 10.1f, 4.5f, 12f, 4.5f)
            close()
            moveTo(5f, 20f)
            curveTo(5f, 16.1f, 8.1f, 14f, 12f, 14f)
            curveTo(15.9f, 14f, 19f, 16.1f, 19f, 20f)
        }
    }.build()
}

/** Target/bullseye (goals). */
val TargetIcon: ImageVector by lazy {
    ImageVector.Builder(name = "Target", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(12f, 3f)
            curveTo(17f, 3f, 21f, 7f, 21f, 12f)
            curveTo(21f, 17f, 17f, 21f, 12f, 21f)
            curveTo(7f, 21f, 3f, 17f, 3f, 12f)
            curveTo(3f, 7f, 7f, 3f, 12f, 3f)
            close()
            moveTo(12f, 7.5f)
            curveTo(14.7f, 7.5f, 16.5f, 9.3f, 16.5f, 12f)
            curveTo(16.5f, 14.7f, 14.7f, 16.5f, 12f, 16.5f)
            curveTo(9.3f, 16.5f, 7.5f, 14.7f, 7.5f, 12f)
            curveTo(7.5f, 9.3f, 9.3f, 7.5f, 12f, 7.5f)
            close()
        }
    }.build()
}

/** Bars (budgets/analytics). */
val ChartIcon: ImageVector by lazy {
    ImageVector.Builder(name = "Chart", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round) {
            moveTo(6f, 20f)
            lineTo(6f, 14f)
            moveTo(12f, 20f)
            lineTo(12f, 6f)
            moveTo(18f, 20f)
            lineTo(18f, 11f)
        }
    }.build()
}

/** Left-right swap (transfers). */
val SwapIcon: ImageVector by lazy {
    ImageVector.Builder(name = "Swap", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(4f, 8f)
            lineTo(17f, 8f)
            moveTo(14f, 5f)
            lineTo(17f, 8f)
            lineTo(14f, 11f)
            moveTo(20f, 16f)
            lineTo(7f, 16f)
            moveTo(10f, 13f)
            lineTo(7f, 16f)
            lineTo(10f, 19f)
        }
    }.build()
}

/** Curved repeat (settle up). */
val RepeatIcon: ImageVector by lazy {
    ImageVector.Builder(name = "Repeat", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(17f, 2f)
            lineTo(21f, 6f)
            lineTo(17f, 10f)
            moveTo(3f, 11f)
            lineTo(3f, 9f)
            curveTo(3f, 5.7f, 5.7f, 3f, 9f, 3f)
            lineTo(21f, 3f)
            moveTo(7f, 22f)
            lineTo(3f, 18f)
            lineTo(7f, 14f)
            moveTo(21f, 13f)
            lineTo(21f, 15f)
            curveTo(21f, 18.3f, 18.3f, 21f, 15f, 21f)
            lineTo(3f, 21f)
        }
    }.build()
}

/** Price tag (categories). */
val TagIcon: ImageVector by lazy {
    ImageVector.Builder(name = "Tag", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(12f, 3f)
            lineTo(4f, 3f)
            lineTo(4f, 11f)
            lineTo(12.5f, 20.5f)
            curveTo(13.5f, 21.5f, 15.2f, 21.5f, 16.2f, 20.5f)
            lineTo(20.5f, 16.2f)
            curveTo(21.5f, 15.2f, 21.5f, 13.5f, 20.5f, 12.5f)
            lineTo(12f, 3f)
            close()
            moveTo(8f, 8f)
            lineTo(8f, 8.2f)
        }
    }.build()
}

/** Flag (priorities). */
val FlagIcon: ImageVector by lazy {
    ImageVector.Builder(name = "Flag", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(5f, 21f)
            lineTo(5f, 4f)
            moveTo(5f, 4f)
            lineTo(18f, 4f)
            lineTo(15.5f, 8f)
            lineTo(18f, 12f)
            lineTo(5f, 12f)
        }
    }.build()
}

/** Receipt (scans). */
val ReceiptIcon: ImageVector by lazy {
    ImageVector.Builder(name = "Receipt", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(6f, 2.5f)
            lineTo(18f, 2.5f)
            lineTo(18f, 21.5f)
            lineTo(16f, 20f)
            lineTo(14f, 21.5f)
            lineTo(12f, 20f)
            lineTo(10f, 21.5f)
            lineTo(8f, 20f)
            lineTo(6f, 21.5f)
            close()
            moveTo(9f, 8f)
            lineTo(15f, 8f)
            moveTo(9f, 12f)
            lineTo(15f, 12f)
        }
    }.build()
}
