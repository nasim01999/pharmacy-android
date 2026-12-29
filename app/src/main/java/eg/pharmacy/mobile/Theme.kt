package eg.pharmacy.mobile

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** ألوان التطبيق: نفس تيل البرنامج على الكمبيوتر وصفحة الموبايل. */
object Ph {
    val accent = Color(0xFF0F766E)
    val accent2 = Color(0xFF0D9488)
    val ink = Color(0xFF16202A)
    val muted = Color(0xFF6B7A89)
    val line = Color(0xFFE2E8ED)
    val bg = Color(0xFFF2F5F7)
    val card = Color.White
    val good = Color(0xFF15803D)
    val goodBG = Color(0xFFE7F5EC)
    val bad = Color(0xFFB91C1C)
    val badBG = Color(0xFFFDEAEA)
    val warn = Color(0xFFB45309)
    val warnBG = Color(0xFFFDF3E3)
    /** فاتورة فيها صنف بدون كود: لون مميز عنها كلها */
    val alert = Color(0xFF6D28D9)
    val alertBG = Color(0xFFF4EEFF)
    val soft = Color(0xFFE9EFF1)
    val badgeBG = Color(0xFFEEF4F4)
    val numberBG = Color(0xFFF1F5F7)

    val radius = 16.dp
    val shadow = Color(0x12000000)
}

fun txt(
    size: Float,
    weight: FontWeight = FontWeight.Normal,
    color: Color = Ph.ink,
    lineHeight: Float? = null
): TextStyle = TextStyle(
    fontSize = size.sp,
    fontWeight = weight,
    color = color,
    lineHeight = (lineHeight ?: (size * 1.45f)).sp
)

fun cardShape() = RoundedCornerShape(Ph.radius)
fun fieldShape() = RoundedCornerShape(11.dp)
