package com.ezfinance.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.ezfinance.app.R

/**
 * Inter (OFL-1.1) is bundled as one variable font; weights are selected through
 * variation settings. DESIGN.md §3 locks the scale, tracking and leading.
 */
private val Inter = FontFamily(
    Font(
        R.font.inter_variable,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400)),
    ),
    Font(
        R.font.inter_variable,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500)),
    ),
    Font(
        R.font.inter_variable,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600)),
    ),
    Font(
        R.font.inter_variable,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700)),
    ),
)

private fun style(
    size: Int,
    weight: FontWeight,
    trackingEm: Float,
    leading: Float,
) = TextStyle(
    fontFamily = Inter,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = (size * leading).sp,
    letterSpacing = (size * trackingEm).sp,
)

private val Display = style(32, FontWeight.SemiBold, -0.02f, 1.15f)
private val Heading = style(24, FontWeight.SemiBold, -0.01f, 1.15f)
private val Title = style(20, FontWeight.SemiBold, -0.005f, 1.3f)
private val Subhead = style(18, FontWeight.Medium, -0.005f, 1.4f)
private val Body = style(16, FontWeight.Normal, 0f, 1.5f)
private val BodyStrong = style(16, FontWeight.SemiBold, 0f, 1.5f)
private val Small = style(14, FontWeight.Normal, 0f, 1.5f)
private val SmallStrong = style(14, FontWeight.Medium, 0f, 1.5f)
private val Caption = style(12, FontWeight.Medium, 0.01f, 1.4f)

val EZFinanceTypography = Typography(
    displayLarge = Display,
    displayMedium = Display,
    displaySmall = Heading,
    headlineLarge = Heading,
    headlineMedium = Heading,
    headlineSmall = Title,
    titleLarge = Title,
    titleMedium = BodyStrong,
    titleSmall = SmallStrong,
    bodyLarge = Body,
    bodyMedium = Body,
    bodySmall = Small,
    labelLarge = SmallStrong,
    labelMedium = Caption,
    labelSmall = Caption,
)
