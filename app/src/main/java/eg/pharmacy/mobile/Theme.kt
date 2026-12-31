package eg.pharmacy.mobile

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** ألوان التطبيق: نفس ألوان برنامج الكمبيوتر (أزرق ورمادي). */
object Ph {
    /** الأكسنت والتمييز */
    val accent = Color(0xFF2563EB)
    val accent2 = Color(0xFF3B82F6)
    /** النص الأساسي */
    val ink = Color(0xFF0F1F3D)
    val muted = Color(0xFF5B6B82)
    val line = Color(0xFFD5DDE8)
    /** خلفية الشاشة */
    val bg = Color(0xFFE8ECF2)
    /** الأسطح: الشريط اللي فوق، شريط التابات، البانرات المحايدة */
    val surface = Color(0xFFEEF1F6)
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
    /** الزرار الفاتح */
    val soft = Color(0xFFD3E3F8)
    val badgeBG = Color(0xFFE8EEF8)
    val numberBG = Color(0xFFF1F5F9)

    val radius = 16.dp
    val shadow = Color(0x1A0F1F3D)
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
