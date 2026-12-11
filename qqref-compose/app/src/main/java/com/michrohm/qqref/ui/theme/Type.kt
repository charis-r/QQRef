package com.michrohm.qqref.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.michrohm.qqref.R

val LpmqFontFamily = FontFamily(
    Font(R.font.lpmq, FontWeight.Normal)
)

val ArabicTextStyle = TextStyle(
    fontFamily = LpmqFontFamily,
    fontSize = 24.sp,
    lineHeight = 42.sp,
    fontWeight = FontWeight.Normal
)

val Typography = Typography(
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.5.sp
    )
)
