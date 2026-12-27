package eg.pharmacy.mobile

import java.net.URI
import java.net.URLDecoder
import java.util.Calendar
import java.util.Locale

/**
 * أرقام ونصوص: بيقبل أرقام عربي و«12,5» كفاصلة عشرية زي البرنامج على الكمبيوتر.
 */
object Format {

    /** آخر نسخة من البرنامج على الكمبيوتر. رسايل الأخطاء بتشاور عليها. */
    const val PC_VERSION = "1.0.43"

    /** بيشيل علامات الاتجاه (LRM/RLM) اللي بتيجي في نصوص السيرفر */
    fun cleanText(raw: String): String {
        val sb = StringBuilder()
        for (ch in raw) {
            val v = ch.code
            if (v == 0x200E || v == 0x200F || v == 0x061C || v in 0x202A..0x202E || v in 0x2066..0x2069) continue
            sb.append(ch)
        }
        return sb.toString()
    }

    /** كمية مركّبة زي «2/1» (علبة/وحدة) مش رقم واحد */
    fun isCompoundQty(raw: String): Boolean =
        Regex("^\\s*\\d+\\s*/\\s*\\d+\\s*$").matches(cleanText(raw))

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

    /** «2026-12-25 18:22:05» أو «25/12/2026 18:22» -> «18:22» (للتاجات القصيرة) */
    fun clock(raw: String): String {
        val text = cleanText(raw).trim()
        if (text.isEmpty()) return ""
        val parts = text.split(" ").filter { it.isNotEmpty() }
        val time = if (parts.size >= 2) parts[1] else parts[0]
        val bits = time.split(":")
        if (bits.size < 2) return ""
        return bits[0].trim() + ":" + bits[1].trim()
    }

    private fun hourMinute(time: String): String? {
        val bits = time.split(":")
        if (bits.size < 2) return null
        val hour = bits[0].trim().toIntOrNull() ?: return null
        val minute = bits[1].trim().take(2).toIntOrNull() ?: return null
        val suffix = if (hour < 12) "ص" else "م"
        val h12 = if (hour % 12 == 0) 12 else hour % 12
        return "$h12:" + String.format(Locale.US, "%02d", minute) + " " + suffix
    }

    /** بيقبل «2026-12-25 18:40» و«25/12/2026 18:40» -> «25/12 · 6:40 م» */
    fun shortTime(raw: String): String {
        val text = cleanText(raw).trim()
        if (text.isEmpty()) return raw
        val parts = text.split(" ", "T").filter { it.isNotEmpty() }
        if (parts.size < 2) return text
        val date = parts[0]
        val hm = hourMinute(parts[1]) ?: return text
        val slash = date.split("/")
        if (slash.size == 3) return "${slash[0].trim()}/${slash[1].trim()} · $hm"
        val dash = date.split("-")
        if (dash.size == 3) return "${dash[2].trim()}/${dash[1].trim()} · $hm"
        return text
    }

    /** النهاردة بصيغة ISO زي ما السيرفر بيستخدمها */
    fun nowStamp(): String {
        val cal = Calendar.getInstance()
        return String.format(
            Locale.US, "%04d-%02d-%02d %02d:%02d",
            cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH),
            cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE)
        )
    }

    /** «2026-12-24» -> «النهاردة» / «امبارح» / «الأربعاء 24 ديسمبر» */
    fun dayLabel(raw: String): String {
        val text = cleanText(raw).trim()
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

    /** تاريخ أي وقت السيرفر بيبعته -> YYYY-MM-DD (بيقبل 26/12/2026 و 2026-12-26) */
    fun dateKey(raw: String): String {
        val text = cleanText(raw).trim()
        if (text.isEmpty()) return ""
        val datePart = text.split(" ", "T").firstOrNull() ?: return ""
        val slash = datePart.split("/")
        if (slash.size == 3) {
            val day = slash[0].trim().toIntOrNull() ?: return ""
            val month = slash[1].trim().toIntOrNull() ?: return ""
            val year = slash[2].trim().toIntOrNull() ?: return ""
            return String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
        }
        val dash = datePart.split("-")
        if (dash.size == 3) {
            val year = dash[0].trim().toIntOrNull() ?: return ""
            val month = dash[1].trim().toIntOrNull() ?: return ""
            val day = dash[2].trim().toIntOrNull() ?: return ""
            return String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
        }
        return ""
    }

    /** تاريخ النهاردة بصيغة YYYY-MM-DD (نفس اللي السيرفر بيستخدمه) */
    fun todayKey(): String {
        val cal = Calendar.getInstance()
        return String.format(
            Locale.US, "%04d-%02d-%02d",
            cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH)
        )
    }
}
