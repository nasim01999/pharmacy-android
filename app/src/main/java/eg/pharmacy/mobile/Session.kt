package eg.pharmacy.mobile

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

data class SavedServer(val base: String, val token: String, val name: String)

enum class ConnectError { NONE, NETWORK, AUTH, OTHER }

/**
 * حالة الاتصال بالكمبيوتر: العنوان + كود الدخول + بيانات السيرفر (اسم الصيدلية، الوحدات، النسخة).
 */
class SessionViewModel(app: Application) : AndroidViewModel(app) {

    companion object {
        val defaultUnits = listOf(
            "Box", "Tablet", "Capsule", "Drop", "Cream", "Syrup", "Spray", "Strip",
            "Bottle", "Tube", "Sachet", "Piece", "Ampoule", "Vial", "Pack"
        )
        private const val PREFS = "pharmacy"
        private const val KEY_SAVED = "pharmacy_saved_servers"
    }

    var api by mutableStateOf<ApiClient?>(null)
        private set
    var connected by mutableStateOf(false)
        private set
    var connecting by mutableStateOf(false)
        private set
    var pharmacy by mutableStateOf("")
        private set
    var serverVersion by mutableStateOf("")
        private set
    var units by mutableStateOf(defaultUnits)
        private set
    var saved by mutableStateOf<List<SavedServer>>(emptyList())
        private set
    var lastAddress by mutableStateOf("")
        private set
    var lastCode by mutableStateOf("")
        private set
    var error by mutableStateOf<String?>(null)
        private set
    /** نقطة الاتصال في الشريط اللي فوق: null = لسه ماتعرفناش */
    var reachable by mutableStateOf<Boolean?>(null)
        private set
    var errorKind by mutableStateOf(ConnectError.NONE)
        private set
    /** الصلاحيات اللي الكمبيوتر مدّيها للجهاز: يوم / فواتير. السجل مفتوح دايمًا. */
    var allow by mutableStateOf(DeviceAllow.all())
        private set

    private val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** مقاس الورق بيتحفظ على الجهاز، عشان يفضل زي ما اختاره آخر مرة */
    var paperSize by mutableStateOf(prefs.getString("paper_size", "A5_ON_A4") ?: "A5_ON_A4")
        private set
    var batchSize by mutableStateOf(prefs.getString("batch_size", "A5_ON_A4") ?: "A5_ON_A4")
        private set

    fun savePaperSize(value: String) {
        paperSize = value
        prefs.edit().putString("paper_size", value).apply()
    }

    fun saveBatchSize(value: String) {
        batchSize = value
        prefs.edit().putString("batch_size", value).apply()
    }

    init {
        load()
    }

    // MARK: - التخزين

    private fun load() {
        val raw = prefs.getString(KEY_SAVED, null) ?: return
        try {
            val array = JSONArray(raw)
            val list = ArrayList<SavedServer>()
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                list.add(
                    SavedServer(
                        base = Json.str(item.opt("base")),
                        token = Json.str(item.opt("token")),
                        name = Json.str(item.opt("name"))
                    )
                )
            }
            saved = list
        } catch (e: Exception) {
            saved = emptyList()
        }
        saved.firstOrNull()?.let {
            lastAddress = it.base
            lastCode = it.token
        }
    }

    private fun persist() {
        val array = JSONArray()
        saved.forEach {
            array.put(JSONObject().put("base", it.base).put("token", it.token).put("name", it.name))
        }
        prefs.edit().putString(KEY_SAVED, array.toString()).apply()
    }

    private fun remember(entry: SavedServer) {
        val list = saved.filter { it.base != entry.base }.toMutableList()
        list.add(0, entry)
        saved = list.take(6)
        persist()
    }

    fun forget(entry: SavedServer) {
        saved = saved.filter { it.base != entry.base }
        persist()
    }

    // MARK: - الاتصال

    /** على أول فتح: بيجرّب آخر كمبيوتر اتحفظ من غير ما يسأل */
    fun bootstrap() {
        if (connected) return
        val first = saved.firstOrNull() ?: return
        viewModelScope.launch { connect(first.base, first.token, silent = true) }
    }

    suspend fun connect(address: String, code: String, silent: Boolean = false): Boolean {
        val base = Format.normalizeBase(address)
        val token = code.trim()
        if (base.isEmpty()) {
            if (!silent) error = "اكتب عنوان الكمبيوتر زي 192.168.1.5:38770"
            return false
        }
        if (token.isEmpty()) {
            if (!silent) error = "اكتب كود الدخول اللي في نافذة «الموبايل» جوه البرنامج"
            return false
        }
        connecting = true
        if (!silent) {
            error = null
            errorKind = ConnectError.NONE
        }
        val probe = ApiClient(base, token, connectTimeoutMs = 12_000, readTimeoutMs = 25_000)

        // 1) الكمبيوتر بيرد؟ (/api/ping من غير كود)
        val info: ServerInfo
        try {
            info = probe.ping()
        } catch (e: Exception) {
            val apiText = (e as? ApiException)?.message ?: ""
            val text = if (apiText.isEmpty()) "مفيش رد من الكمبيوتر." else apiText
            connecting = false
            if (!silent) {
                error = text
                errorKind = ConnectError.NETWORK
            } else {
                lastAddress = base
                lastCode = token
            }
            return false
        }

        // 2) الكود مقبول؟ (السجل مش محتاج Fly، فبيشتغل على كمبيوتر مفيهوش قاعدة بيانات)
        try {
            probe.history(limit = 1)
        } catch (e: ApiException) {
            if (e.isUnauthorized || e.isThrottled) {
                connecting = false
                val text = if (e.message.isEmpty()) "كود الدخول غلط أو ناقص" else e.message
                if (!silent) {
                    error = text
                    errorKind = ConnectError.AUTH
                }
                return false
            }
            // السيرفر رد بس الطلب ده فشل: مش مشكلة كود دخول، نكمّل عادي
        } catch (e: Exception) {
            // نفس الحاجة
        }

        // 3) تمام: متصل
        val client = ApiClient(base, token)
        client.deviceKey = prefs.getString(deviceKeyName(base), "") ?: ""
        client.onDeviceKey = { fresh -> prefs.edit().putString(deviceKeyName(base), fresh).apply() }
        api = client
        connected = true
        error = null
        errorKind = ConnectError.NONE
        lastAddress = base
        lastCode = token
        apply(info)
        remember(SavedServer(base, token, info.pharmacy))
        connecting = false
        registerDevice(client)
        return true
    }

    // MARK: - الجهاز (السيرفر 1.1.29+)

    private fun deviceKeyName(base: String) = "device_key_$base"

    /**
     * تسجيل الجهاز عند الكمبيوتر: بنبعت المفتاح المحفوظ (أو فاضي أول مرة)،
     * بنحفظ اللي بيرجع، وبنسأل عن الصلاحيات. لو الكمبيوتر قديم ومش بيعرف
     * الحاجات دي، بنكمّل زي الأول من غير ما نزعّل المستخدم.
     */
    private suspend fun registerDevice(client: ApiClient) {
        try {
            val hello = client.deviceHello(client.deviceKey)
            if (hello.key.isNotEmpty()) {
                client.deviceKey = hello.key
                prefs.edit().putString(deviceKeyName(client.base), hello.key).apply()
            }
            allow = hello.allow
        } catch (e: Exception) {
            return
        }
        refreshAllow(client)
    }

    /** الصلاحيات الحالية من الكمبيوتر */
    suspend fun refreshAllow(client: ApiClient? = api) {
        val target = client ?: return
        try {
            val me = target.deviceMe()
            allow = me.allow
        } catch (e: Exception) {
            // ساكت: بنكمل باللي عندنا
        }
    }

    fun disconnect() {
        api = null
        connected = false
        error = null
        reachable = null
    }

    /** الكمبيوتر بيرد؟ بيحدّث نقطة الاتصال ويرجّع النتيجة */
    suspend fun probe(): Boolean {
        val client = api ?: return false
        return try {
            client.ping()
            reachable = true
            true
        } catch (e: ApiException) {
            reachable = false
            if (e.isUnauthorized) {
                connected = false
                api = null
            }
            false
        } catch (e: Exception) {
            reachable = false
            false
        }
    }

    suspend fun refreshInfo() {
        val client = api ?: return
        try {
            apply(client.ping())
        } catch (e: Exception) {
            // ساكت زي نسخة الآيفون
        }
    }

    private fun apply(info: ServerInfo) {
        pharmacy = info.pharmacy
        serverVersion = info.version
        if (info.units.isNotEmpty()) units = info.units
    }

    // MARK: - الأخطاء

    /** بيحوّل الخطأ لنص عربي، ولو الكود بقى غلط بيرجّع المستخدم لشاشة الاتصال */
    fun message(e: Throwable): String {
        val apiError = e as? ApiException ?: return "حصل خطأ. جرّب تاني."
        if (apiError.code == "device_revoked") {
            return "الجهاز ده اتشال من البرنامج على الكمبيوتر. اعمل اتصال تاني."
        }
        if (apiError.code == "not_allowed") {
            DeviceAllow.from(apiError.payload?.optJSONObject("allow"))?.let { allow = it }
            return if (apiError.message.isEmpty()) "الجهاز مش مسموح له بالحاجة دي." else apiError.message
        }
        if (apiError.isUnauthorized) {
            connected = false
            api = null
            errorKind = ConnectError.AUTH
            error = if (apiError.message.isEmpty()) "كود الدخول غلط أو ناقص" else apiError.message
        }
        return if (apiError.message.isEmpty()) "حصل خطأ. جرّب تاني." else apiError.message
    }

    fun clearError() {
        error = null
        errorKind = ConnectError.NONE
    }
}
