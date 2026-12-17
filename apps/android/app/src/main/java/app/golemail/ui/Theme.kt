package app.golemail.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import android.text.format.DateUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

val Brand = Color(0xFF1D4ED8)
val Ink = Color(0xFF0F172A)
val Muted = Color(0xFF64748B)
val Hairline = Color(0xFFE2E8F0)
val Wash = Color(0xFFF6F8FB)

private val colors = lightColorScheme(
    primary = Brand,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBE6FE),
    onPrimaryContainer = Color(0xFF0B2A7A),
    secondaryContainer = Color(0xFFDBE6FE),
    onSecondaryContainer = Color(0xFF0B2A7A),
    background = Color.White,
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = Wash,
    onSurfaceVariant = Muted,
    surfaceContainer = Wash,
    surfaceContainerLow = Wash,
    surfaceContainerHigh = Color(0xFFEEF2F7),
    outline = Hairline,
    outlineVariant = Hairline,
)

private val typography = Typography(
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.025).em),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.01).em),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun GolemailTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography, content = content)
}

fun shortDate(millis: Long): String {
    if (millis <= 0) return ""
    if (DateUtils.isToday(millis)) return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(millis))
    val then = Calendar.getInstance().apply { timeInMillis = millis }
    val now = Calendar.getInstance()
    val pattern = if (then.get(Calendar.YEAR) == now.get(Calendar.YEAR)) "d MMM" else "d MMM yyyy"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(millis))
}

fun longDate(millis: Long): String =
    SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(Date(millis))
