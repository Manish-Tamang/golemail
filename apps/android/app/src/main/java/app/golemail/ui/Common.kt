package app.golemail.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val AvatarColors = listOf(
    Color(0xFF4F7CFF),
    Color(0xFF2FBF71),
    Color(0xFFF0AB00),
    Color(0xFFFF8A2A),
    Color(0xFFFF4D5E),
    Color(0xFF9B6BFF),
    Color(0xFF3A63E6),
    Color(0xFF22A35D),
    Color(0xFFE83A4B),
    Color(0xFF8452F0),
)

fun avatarColor(seed: String): Color =
    AvatarColors[(seed.lowercase().hashCode() and Int.MAX_VALUE) % AvatarColors.size]

@Composable
fun SenderAvatar(name: String, size: Dp = 40.dp, modifier: Modifier = Modifier) {
    val initial = name.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "?"
    Box(
        modifier = modifier.size(size).clip(CircleShape).background(avatarColor(name)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            initial,
            color = Color.White,
            fontWeight = FontWeight.Medium,
            fontSize = (size.value * 0.45f).sp,
        )
    }
}
