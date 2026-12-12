package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

val PlusJakartaSans = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold),
    Font(R.font.plus_jakarta_sans, FontWeight.ExtraBold)
)

val DmSans = FontFamily(
    Font(R.font.dm_sans, FontWeight.Normal),
    Font(R.font.dm_sans, FontWeight.Medium),
    Font(R.font.dm_sans, FontWeight.SemiBold),
    Font(R.font.dm_sans, FontWeight.Bold)
)

fun buildMemoCareTypography(scale: Float = 1f): Typography {
    fun s(base: Float) = (base * scale).sp
    fun lh(base: Float) = (base * scale).sp

    return Typography(
        displaySmall = TextStyle(
            fontFamily = PlusJakartaSans,
            fontWeight = FontWeight.Bold,
            fontSize = s(32f),
            lineHeight = lh(38f),
            letterSpacing = (-0.5).sp
        ),
        headlineMedium = TextStyle(
            fontFamily = PlusJakartaSans,
            fontWeight = FontWeight.Bold,
            fontSize = s(24f),
            lineHeight = lh(30f),
            letterSpacing = (-0.3).sp
        ),
        headlineSmall = TextStyle(
            fontFamily = PlusJakartaSans,
            fontWeight = FontWeight.Bold,
            fontSize = s(20f),
            lineHeight = lh(26f),
            letterSpacing = (-0.2).sp
        ),
        titleLarge = TextStyle(
            fontFamily = PlusJakartaSans,
            fontWeight = FontWeight.Bold,
            fontSize = s(18f),
            lineHeight = lh(24f)
        ),
        titleMedium = TextStyle(
            fontFamily = PlusJakartaSans,
            fontWeight = FontWeight.SemiBold,
            fontSize = s(16f),
            lineHeight = lh(22f)
        ),
        titleSmall = TextStyle(
            fontFamily = PlusJakartaSans,
            fontWeight = FontWeight.SemiBold,
            fontSize = s(14f),
            lineHeight = lh(19f)
        ),
        bodyLarge = TextStyle(
            fontFamily = DmSans,
            fontWeight = FontWeight.Normal,
            fontSize = s(15f),
            lineHeight = lh(22f)
        ),
        bodyMedium = TextStyle(
            fontFamily = DmSans,
            fontWeight = FontWeight.Normal,
            fontSize = s(14f),
            lineHeight = lh(20f)
        ),
        bodySmall = TextStyle(
            fontFamily = DmSans,
            fontWeight = FontWeight.Normal,
            fontSize = s(12.5f),
            lineHeight = lh(18f)
        ),
        labelLarge = TextStyle(
            fontFamily = PlusJakartaSans,
            fontWeight = FontWeight.Bold,
            fontSize = s(14f),
            lineHeight = lh(18f)
        ),
        labelMedium = TextStyle(
            fontFamily = PlusJakartaSans,
            fontWeight = FontWeight.SemiBold,
            fontSize = s(12f),
            lineHeight = lh(16f)
        ),
        labelSmall = TextStyle(
            fontFamily = DmSans,
            fontWeight = FontWeight.Medium,
            fontSize = s(11f),
            lineHeight = lh(14f)
        )
    )
}

val Typography = buildMemoCareTypography(1f)
