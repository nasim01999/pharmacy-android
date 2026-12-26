package eg.pharmacy.mobile

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel

/**
 * اقتراحات أسماء الأصناف: بتتجاب من الكمبيوتر مرة واحدة بعد الاتصال،
 * وبتتحدّث لما التطبيق يرجع للشاشة وبعد التحويل الجماعي.
 * الفلترة كلها على الموبايل، ومفيش أي طلب شبكة وانت بتكتب.
 */
class ItemsViewModel(app: Application) : AndroidViewModel(app) {

    var items by mutableStateOf<List<ItemSuggestion>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var lastLoadedAt by mutableStateOf("")
        private set

    /** بيجيب القايمة. لو فشلت، القايمة القديمة بتفضل زي ما هي ومفيش حاجة بتوقف الشاشة */
    suspend fun load(api: ApiClient, force: Boolean = false) {
        if (loading) return
        if (!force && items.isNotEmpty()) return
        loading = true
        try {
            val fresh = api.items()
            items = fresh
            lastLoadedAt = Format.nowStamp()
        } catch (e: Exception) {
            // ساكت: الاقتراحات رفاهية، مش هنوقف الشغل عشانها
        }
        loading = false
    }

    fun clear() {
        items = emptyList()
        lastLoadedAt = ""
    }
}

/**
 * اقتراحات لخانة اسم الصنف: من حرفين، بحث في أي مكان في الاسم، من غير حساسية لحالة الحرف.
 * مفيش اقتراحات لو القايمة فاضية أو الاسم مطابق بالظبط لحاجة موجودة.
 */
fun suggestionsFor(query: String, items: List<ItemSuggestion>, limit: Int = 6): List<ItemSuggestion> {
    val text = Format.cleanText(query).trim()
    if (text.length < 2 || items.isEmpty()) return emptyList()
    val needle = text.lowercase()
    if (items.any { it.name.trim().lowercase() == needle }) return emptyList()
    return items
        .filter { it.name.lowercase().contains(needle) }
        .sortedWith(
            compareByDescending<ItemSuggestion> { it.name.trim().lowercase().startsWith(needle) }
                .thenByDescending { it.count }
                .thenBy { it.name.length }
        )
        .take(limit)
}
