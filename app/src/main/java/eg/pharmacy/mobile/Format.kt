package eg.pharmacy.mobile

import java.net.URI
import java.net.URLDecoder
import java.util.Calendar
import java.util.Locale

/**
 * أرقام ونصوص: بيقبل أرقام عربي و«12,5» كفاصلة عشرية زي البرنامج على الكمبيوتر.
 */
object Format {

    fun number(raw: String): Double {
        val sb = StringBuilder()
        for (ch in raw.trim()) {
            val v = ch.code
            when {
                v in 0x0660..0x0669 -> sb.append(('0' + (v - 0x0660)))   // ٠-٩
                v in 0x06F0..0x06F9 -> sb.append(('0' + (v - 0x06F0)))   // ۰-۹
                ch == '\u066C' || ch == '\u00A0' || ch == ' ' ||
                    ch == '\u200F' || ch == '\u200E' -> Unit           // فاصلة الآلاف والمسافات
                ch == '\u066B' -> sb.append('.')                          // ٫
                else -> sb.append(ch)
            }
        }
        var s = sb.toString()
        if (s.isEmpty()) return 0.0
        if (s.contains(",") && s.contains(".")) {
            s = s.replace(",", "")
        } else if (s.contains(",")) {
            val parts = s.split(",")
            s = if (parts.size == 2 && parts[1].length != 3) s.replace(",", ".") else s.replace(",", "")
        }
        return s.toDoubleOrNull() ?: 0.0
    }

    fun money(value: Double): String = String.format(Locale.US, "%.2f", value)

    fun moneyText(text: String): String = money(number(text))

    /** «250.0» -> «250» عشان خانات التعديل تبقى نضيفة */
    fun clean(raw: String): String {
        val t = raw.trim()
        if (t.isEmpty()) return ""
        val d = number(t)
        if (d == 0.0 && t != "0" && t != "0.0") return t
        if (d == Math.rint(d) && !d.isInfinite()) return d.toLong().toString()
        return money(d)
    }

    /** عنوان الكمبيوتر: بيضيف http:// وبورت 38770 لو ناقصين */
    fun normalizeBase(raw: String): String {
        var s = raw.trim()
        if (s.isEmpty()) return ""
        s = s.replace(" ", "")
        val lower = s.lowercase()
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) s = "http://$s"
        return try {
            val uri = URI(s)
            val host = uri.host ?: return ""
            if (host.isEmpty()) return ""
            val scheme = uri.scheme ?: "http"
            val port = if (uri.port > 0) uri.port else 38770
            "$scheme://$host:$port"
        } catch (e: Exception) {
            ""
        }
    }

    /** الـ QR فيه الرابط الجاهز http://192.168.1.5:38770/?t=XXXX-XXXX */
    fun parseQR(raw: String): Pair<String, String> {
        val text = raw.trim()
        if (text.isEmpty()) return "" to ""
        if (text.lowercase().contains("://")) {
            return try {
                val uri = URI(text)
                val host = uri.host
                if (host.isNullOrEmpty()) return "" to text
                var token = ""
                val query = uri.rawQuery ?: ""
                for (item in query.split("&")) {
                    if (item.isEmpty()) continue
                    val bits = item.split("=", limit = 2)
                    val name = bits[0].lowercase()
                    if (name == "t" || name == "token" || name == "code") {
                        val value = if (bits.size > 1) URLDecoder.decode(bits[1], "UTF-8") else ""
                        token = value.trim()
                    }
                }
                val scheme = uri.scheme ?: "http"
                val port = if (uri.port > 0) uri.port else 38770
                "$scheme://$host:$port" to token
            } catch (e: Exception) {
                "" to text
            }
        }
        val base = normalizeBase(text)
        if (base.isEmpty()) return "" to text
        return base to ""
    }

    /** «2026-12-25 18:22:05» -> «18:22» (للتاجات القصيرة) */
    fun clock(raw: String): String {
        val text = raw.trim()
        if (text.isEmpty()) return ""
        val parts = text.split(" ")
        val time = if (parts.size >= 2) parts[1] else parts[0]
        val bits = time.split(":")
        if (bits.size < 2) return time
        return "${bits[0]}:${bits[1]}"
    }

    /** «2026-12-25 18:40» -> «25/12 · 6:40 م» */
    fun shortTime(raw: String): String {
        val parts = raw.split(" ")
        if (parts.size != 2) return raw
        val dateBits = parts[0].split("-")
        val timeBits = parts[1].split(":")
        if (dateBits.size != 3 || timeBits.size < 2) return raw
        val hour = timeBits[0].toIntOrNull() ?: return raw
        val minute = timeBits[1].toIntOrNull() ?: return raw
        val suffix = if (hour < 12) "ص" else "م"
        val h12 = if (hour % 12 == 0) 12 else hour % 12
        return "${dateBits[2]}/${dateBits[1]} · $h12:${String.format(Locale.US, "%02d", minute)} $suffix"
    }

    /** «2026-12-24» -> «النهاردة» / «امبارح» / «الأربعاء 24 ديسمبر» */
    fun dayLabel(raw: String): String {
        val text = raw.trim()
        val parts = text.split("-")
        if (parts.size != 3) return text
        val year = parts[0].toIntOrNull() ?: return text
        val month = parts[1].toIntOrNull() ?: return text
        val day = parts[2].toIntOrNull() ?: return text
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val today = Calendar.getInstance()
        if (sameDay(cal, today)) return "النهاردة"
        val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, -1) }
        if (sameDay(cal, yesterday)) return "امبارح"
        val weekdays = listOf("الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت")
        val months = listOf(
            "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
            "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
        )
        val weekday = cal.get(Calendar.DAY_OF_WEEK) // 1 = الأحد
        val name = weekdays[(weekday - 1).coerceIn(0, 6)]
        val monthName = months[(month - 1).coerceIn(0, 11)]
        return if (today.get(Calendar.YEAR) == year) "$name $day $monthName" else "$name $day $monthName $year"
    }

    private fun sameDay(a: Calendar, b: Calendar): Boolean =
        a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)

    /** تاريخ النهاردة بصيغة YYYY-MM-DD (نفس اللي السيرفر بيستخدمه) */
    fun todayKey(): String {
        val cal = Calendar.getInstance()
        return String.format(
            Locale.US, "%04d-%02d-%02d",
            cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH)
        )
    }
}
