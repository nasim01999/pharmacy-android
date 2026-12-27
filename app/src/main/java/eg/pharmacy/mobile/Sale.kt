package eg.pharmacy.mobile

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import java.util.UUID

/** سطر في سلة البيعة. scanned = اللي اتقرا بالكاميرا، code = كود الصنف اللي رجع من Fly */
data class CartLine(
    val scanned: String,
    val code: String = "",
    val name: String = "",
    val price: Double = 0.0,
    val qty: Int = 1,
    /** pack = علبة (بتتحسب في العبوات)، part = جزء (بتتحسب في أجزاء) */
    val unit: String = "pack",
    val stock: Double? = null,
    val loading: Boolean = false,
    val failed: String? = null
)

/** سطر جاهز للإرسال */
data class SaleLineInput(val code: String, val qty: Int, val unit: String)

/**
 * حالة شاشة البيعة: السلة، الحسابات، إعدادات الشاشة، والملاحظة.
 * رقم البيعة بيتولّد على الموبايل، فدوسة مرتين مش بتسجّل بيعتين.
 */
class SaleViewModel(app: Application) : AndroidViewModel(app) {

    var cart by mutableStateOf<List<CartLine>>(emptyList())
        private set
    var accounts by mutableStateOf<List<SaleAccount>>(emptyList())
        private set
    var config by mutableStateOf<SaleConfig?>(null)
        private set

    /** cash أو credit */
    var mode by mutableStateOf("cash")
        private set
    var account by mutableStateOf("")
        private set
    var note by mutableStateOf("")

    var saleId by mutableStateOf(UUID.randomUUID().toString())
        private set
    var busy by mutableStateOf(false)
        private set
    var result by mutableStateOf<SaleResult?>(null)
    var error by mutableStateOf<String?>(null)

    val total: Double get() = cart.sumOf { it.price * it.qty }
    val itemsCount: Int get() = cart.sumOf { it.qty }
    val canSend: Boolean
        get() = cart.isNotEmpty() && cart.none { it.loading || it.failed != null } &&
            (mode != "credit" || account.isNotEmpty()) && !busy

    fun chooseMode(value: String) {
        mode = value
        if (value != "credit") account = ""
    }

    fun chooseAccount(value: String) {
        account = value
        if (value.isNotEmpty()) mode = "credit"
    }

    suspend fun loadSetup(api: ApiClient) {
        try {
            accounts = api.saleAccounts()
        } catch (e: Exception) {
            // من غير حسابات: البيع نقدي بس
        }
        try {
            config = api.saleConfig()
        } catch (e: Exception) {
            config = null
        }
    }

    /** بيضيف كود للسلة: بيحطه وهو بيتحمّل، وبعدين يجيب الاسم والسعر من الكمبيوتر */
    suspend fun addCode(api: ApiClient, code: String) {
        val clean = Format.cleanText(code).trim()
        if (clean.isEmpty()) return
        val existing = cart.firstOrNull { it.scanned == clean }
        if (existing != null) {
            changeQty(clean, existing.qty + 1)
            return
        }
        cart = cart + CartLine(scanned = clean, loading = true)
        try {
            val item = api.barcode(clean)
            cart = cart.map {
                if (it.scanned == clean) {
                    it.copy(
                        code = if (item.code.isNotEmpty()) item.code else clean,
                        name = item.name,
                        price = item.price,
                        stock = item.stock,
                        loading = false,
                        failed = null
                    )
                } else it
            }
        } catch (e: Exception) {
            val text = (e as? ApiException)?.message ?: "مش قادر أجيب الصنف"
            cart = cart.map {
                if (it.scanned == clean) it.copy(loading = false, failed = if (text.isEmpty()) "مش لاقي الصنف" else text) else it
            }
        }
    }

    /** علبة ولا جزء */
    fun setUnit(scanned: String, unit: String) {
        cart = cart.map { if (it.scanned == scanned) it.copy(unit = unit) else it }
    }

    fun changeQty(scanned: String, qty: Int) {
        val safe = qty.coerceIn(1, 999)
        cart = cart.map { if (it.scanned == scanned) it.copy(qty = safe) else it }
    }

    fun remove(scanned: String) {
        cart = cart.filter { it.scanned != scanned }
    }

    fun clearCart() {
        cart = emptyList()
        note = ""
    }

    fun newSaleId() {
        saleId = UUID.randomUUID().toString()
    }

    suspend fun submit(api: ApiClient) {
        if (busy) return
        val lines = cart.filter { it.failed == null && !it.loading }
        if (lines.isEmpty()) return
        busy = true
        error = null
        try {
            val outcome = api.submitSale(
                id = saleId,
                mode = mode,
                account = if (mode == "credit") account else "",
                note = note.trim(),
                lines = lines.map {
                    SaleLineInput(
                        code = if (it.code.isNotEmpty()) it.code else it.scanned,
                        qty = it.qty,
                        unit = it.unit
                    )
                }
            )
            result = outcome
            // بيعة جديدة بعد النجاح: رقم جديد وسلة فاضية
            newSaleId()
            clearCart()
        } catch (e: Exception) {
            error = (e as? ApiException)?.message?.takeIf { it.isNotEmpty() } ?: "مش قادر أسجّل البيعة. جرّب تاني."
        }
        busy = false
    }
}
