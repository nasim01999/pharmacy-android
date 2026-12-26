package eg.pharmacy.mobile

import org.json.JSONArray
import org.json.JSONObject

/**
 * قراية الردود: السيرفر بيرجّع JSON بأرقام ونصوص مختلطة (نفس الحاجة في نسخة الآيفون).
 */
object Json {

    fun obj(v: Any?): JSONObject = v as? JSONObject ?: JSONObject()

    fun arr(v: Any?): JSONArray = v as? JSONArray ?: JSONArray()

    fun str(v: Any?): String = when (v) {
        null, JSONObject.NULL -> ""
        is String -> v
        is Double -> if (v == Math.rint(v) && !v.isInfinite()) v.toLong().toString() else v.toString()
        is Number -> v.toString()
        is Boolean -> if (v) "true" else "false"
        else -> v.toString()
    }

    fun int(v: Any?): Int = when (v) {
        is Number -> v.toInt()
        is String -> Format.number(v).toInt()
        is Boolean -> if (v) 1 else 0
        else -> 0
    }

    fun dbl(v: Any?): Double = when (v) {
        is Number -> v.toDouble()
        is String -> Format.number(v)
        is Boolean -> if (v) 1.0 else 0.0
        else -> 0.0
    }

    fun bool(v: Any?): Boolean = when (v) {
        is Boolean -> v
        is Number -> v.toInt() != 0
        is String -> v == "1" || v.equals("true", ignoreCase = true)
        else -> false
    }

    /** null لما الحقل مش موجود خالص، عشان مانخمّنش false/0 من الفراغ */
    fun boolOrNull(v: Any?): Boolean? = when (v) {
        null, JSONObject.NULL -> null
        is Boolean -> v
        is Number -> v.toInt() != 0
        is String -> when {
            v == "1" || v.equals("true", ignoreCase = true) -> true
            v == "0" || v.equals("false", ignoreCase = true) -> false
            else -> null
        }
        else -> null
    }

    fun intOrNull(v: Any?): Int? = when (v) {
        null, JSONObject.NULL -> null
        is Number -> v.toInt()
        is String -> if (v.isBlank()) null else Format.number(v).toInt()
        else -> null
    }

    fun strList(v: Any?): List<String> = when (v) {
        is JSONArray -> (0 until v.length()).map { str(v.opt(it)) }.filter { it.isNotEmpty() }
        is String -> if (v.isEmpty()) emptyList() else listOf(v)
        else -> emptyList()
    }

    fun intList(v: Any?): List<Int> = when (v) {
        is JSONArray -> (0 until v.length()).map { int(v.opt(it)) }
        is Number -> listOf(v.toInt())
        is String -> v.toIntOrNull()?.let { listOf(it) } ?: emptyList()
        else -> emptyList()
    }

    /** حقل «راجع» ممكن ييجي نص، أو {field, kind} */
    fun fieldNames(v: Any?): List<String> {
        if (v !is JSONArray) return strList(v)
        val out = ArrayList<String>()
        for (i in 0 until v.length()) {
            val item = v.opt(i)
            if (item is String) {
                if (item.isNotEmpty()) out.add(item)
            } else if (item is JSONObject) {
                val name = str(item.opt("field"))
                if (name.isNotEmpty()) out.add(name)
            }
        }
        return out
    }

    fun list(v: Any?): List<JSONObject> {
        if (v !is JSONArray) return emptyList()
        return (0 until v.length()).mapNotNull { v.optJSONObject(it) }
    }
}
