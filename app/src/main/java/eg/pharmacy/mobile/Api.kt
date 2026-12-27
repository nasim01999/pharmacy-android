package eg.pharmacy.mobile

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException

class ApiException(
    val status: Int,
    val code: String,
    override val message: String,
    val fields: List<EditProblem> = emptyList(),
    val payload: JSONObject? = null,
    val timedOut: Boolean = false
) : Exception(message) {
    val isUnauthorized: Boolean get() = status == 401
    val isThrottled: Boolean get() = status == 429
}

/**
 * كل الطلبات للسيرفر اللي جوه برنامج الكمبيوتر (core/mobile_server.py).
 * نفس البروتوكول: Authorization: Bearer <كود الدخول>، والرد دايمًا {ok, ...} أو {ok:false, error, message}.
 */
class ApiClient(
    val base: String,
    val token: String,
    private val connectTimeoutMs: Int = 20_000,
    private val readTimeoutMs: Int = 150_000
) {

    // MARK: - بناء الطلب

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun url(path: String, query: Map<String, String>): String {
        if (query.isEmpty()) return base + path
        val qs = query.entries.joinToString("&") { "${encode(it.key)}=${encode(it.value)}" }
        return base + path + "?" + qs
    }

    private fun open(url: String, method: String, body: ByteArray?, authorized: Boolean): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.connectTimeout = connectTimeoutMs
        conn.readTimeout = readTimeoutMs
        conn.useCaches = false
        conn.instanceFollowRedirects = false
        conn.setRequestProperty("Accept", "application/json")
        conn.setRequestProperty("Cache-Control", "no-store")
        if (authorized) conn.setRequestProperty("Authorization", "Bearer $token")
        if (body != null) {
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.outputStream.use { it.write(body) }
        }
        return conn
    }

    private fun readText(conn: HttpURLConnection): Pair<Int, String> {
        val status = conn.responseCode
        val stream = if (status >= 400) conn.errorStream else conn.inputStream
        val text = try {
            stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
        } catch (e: Exception) {
            ""
        }
        conn.disconnect()
        return status to text
    }

    // MARK: - طلب JSON

    suspend fun call(
        path: String,
        method: String = "GET",
        query: Map<String, String> = emptyMap(),
        body: JSONObject? = null,
        authorized: Boolean = true
    ): JSONObject = withContext(Dispatchers.IO) {
        val bytes = body?.toString()?.toByteArray(Charsets.UTF_8)
        val conn: HttpURLConnection
        val status: Int
        val text: String
        try {
            conn = open(url(path, query), method, bytes, authorized)
            val pair = readText(conn)
            status = pair.first
            text = pair.second
        } catch (e: SocketTimeoutException) {
            throw ApiException(0, "unreachable", networkMessage(e), timedOut = true)
        } catch (e: IOException) {
            throw ApiException(0, "unreachable", networkMessage(e))
        } catch (e: Exception) {
            throw ApiException(0, "unreachable", "مش قادر أوصل للكمبيوتر")
        }

        val parsed = try {
            if (text.isBlank()) null else JSONObject(text)
        } catch (e: Exception) {
            null
        }
        if (parsed == null) {
            throw ApiException(status, "bad_response", "رد غير مفهوم من الكمبيوتر ($status)")
        }
        if (status >= 400 || !Json.bool(parsed.opt("ok"))) {
            val message = Json.str(parsed.opt("message")).trim()
            throw ApiException(
                status = status,
                code = Json.str(parsed.opt("error")),
                message = if (message.isEmpty()) "خطأ من الكمبيوتر ($status)" else message,
                fields = Json.list(parsed.opt("fields")).map { EditProblem.from(it) },
                payload = parsed
            )
        }
        parsed
    }

    // MARK: - الملفات

    suspend fun pdf(number: Int): ByteArray = withContext(Dispatchers.IO) {
        val url = base + "/api/invoice/$number/pdf"
        val conn: HttpURLConnection
        try {
            conn = open(url, "GET", null, true)
        } catch (e: IOException) {
            throw ApiException(0, "unreachable", networkMessage(e))
        }
        val status = conn.responseCode
        val bytes = try {
            val stream = if (status >= 400) conn.errorStream else conn.inputStream
            stream?.readBytes() ?: ByteArray(0)
        } catch (e: Exception) {
            ByteArray(0)
        } finally {
            conn.disconnect()
        }
        if (status >= 400 || bytes.isEmpty()) {
            val parsed = try {
                JSONObject(String(bytes, Charsets.UTF_8))
            } catch (e: Exception) {
                null
            }
            val message = if (parsed != null) Json.str(parsed.opt("message")) else ""
            throw ApiException(
                status = status,
                code = if (parsed != null) Json.str(parsed.opt("error")) else "",
                message = if (message.isEmpty()) "ملف الفاتورة مش موجود" else message
            )
        }
        bytes
    }

    companion object {
        fun networkMessage(e: Exception): String = when (e) {
            is SocketTimeoutException ->
                "الكمبيوتر مش بيرد. اتأكد إن البرنامج مفتوح وسيرفر الموبايل شغال."
            is UnknownHostException, is ConnectException, is NoRouteToHostException ->
                "مش قادر أوصل للكمبيوتر. اتأكد إنك على نفس الواي فاي وإن العنوان صح."
            else -> "مش قادر أوصل للكمبيوتر. جرّب تاني."
        }
    }
}

// MARK: - نفس الـ API بس بصيغة مفهومة للتطبيق

suspend fun ApiClient.ping(): ServerInfo = ServerInfo.from(call("/api/ping", authorized = false))

suspend fun ApiClient.memos(
    text: String,
    company: String,
    limit: Int = 60,
    date: String = ""
): List<Memo> {
    val query = LinkedHashMap<String, String>()
    query["limit"] = limit.toString()
    val clean = text.trim()
    if (clean.isNotEmpty()) query["q"] = clean
    if (company.isNotEmpty()) query["company"] = company
    // فلتر اليوم. لو النسخة على الكمبيوتر مابتعرفهوش، السيرفر بيتجاهله وبنفلتر على الموبايل
    if (date.isNotEmpty()) query["date"] = date
    val data = call("/api/fly/memos", query = query)
    return Json.list(data.opt("items")).map { Memo.from(it) }
}

/** صنف واحد بالباركود أو الكود */
suspend fun ApiClient.barcode(code: String): SaleItem {
    val data = call("/api/fly/barcode", query = mapOf("code" to code))
    return SaleItem.from(Json.obj(data.opt("item")))
}

/** الحسابات اللي ينفع عليها البيع الآجل */
suspend fun ApiClient.saleAccounts(): List<SaleAccount> {
    val data = call("/api/fly/sale/accounts")
    return Json.list(data.opt("items")).map { SaleAccount.from(it) }.filter { it.name.isNotEmpty() }
}

/** إعدادات شاشة المبيعات: هل التجربة جافة، وإيه الخطوات الناقصة */
suspend fun ApiClient.saleConfig(): SaleConfig =
    SaleConfig.from(call("/api/fly/sale/config"))

/** تسجيل بيعة: الكمبيوتر بيكتبها في شاشة المبيعات في Fly */
suspend fun ApiClient.submitSale(
    id: String,
    mode: String,
    account: String,
    note: String,
    lines: List<SaleLineInput>
): SaleResult {
    val array = JSONArray()
    lines.forEach { line ->
        array.put(
            JSONObject()
                .put("code", line.code)
                .put("qty", line.qty)
                .put("unit", line.unit)
        )
    }
    val body = JSONObject()
        .put("id", id)
        .put("mode", mode)
        .put("account", account)
        .put("note", note)
        .put("lines", array)
    return SaleResult.from(call("/api/fly/sale", method = "POST", body = body))
}

/** ملخص أيام فواتير Fly من البرنامج على الكمبيوتر (1.0.47+): الأحدث الأول، ومعاه تاريخ الكمبيوتر */
suspend fun ApiClient.flyDays(limit: Int = 30): FlyDaysResult {
    val data = call("/api/fly/days", query = mapOf("limit" to limit.toString()))
    return FlyDaysResult.from(data)
}

suspend fun ApiClient.accounts(): List<AccountFilter> {
    val data = call("/api/fly/accounts")
    return Json.list(data.opt("items")).map { AccountFilter.from(it) }.filter { it.name.isNotEmpty() }
}

suspend fun ApiClient.ticket(id: Int): TicketDetail =
    TicketDetail.from(call("/api/fly/ticket/$id"))

suspend fun ApiClient.createInvoice(
    ticketID: Int,
    rows: List<GeneralRow>,
    client: String,
    doPrint: Boolean,
    size: String
): CreatedInvoice {
    val body = JSONObject()
        .put("ticket_id", ticketID)
        .put("client", client)
        .put("print", doPrint)
        .put("size", size)
    if (rows.isNotEmpty()) body.put("rows", rowsToJson(rows))
    val data = call("/api/general/invoice", method = "POST", body = body)
    return CreatedInvoice.from(data)
}

suspend fun ApiClient.printInvoice(number: Int, size: String): String {
    val data = call("/api/invoice/$number/print", method = "POST", body = JSONObject().put("size", size))
    val message = Json.str(data.opt("message"))
    return if (message.isEmpty()) "اتبعتت للطابعة" else message
}

suspend fun ApiClient.history(limit: Int = 30): List<HistoryItem> {
    val data = call("/api/history", query = mapOf("limit" to limit.toString()))
    return Json.list(data.opt("items")).map { HistoryItem.from(it) }
}

/** الأيام اللي فيها فواتير (البرنامج على الكمبيوتر 1.0.42+) */
suspend fun ApiClient.days(limit: Int = 180): List<DaySummary> {
    val data = call("/api/days", query = mapOf("limit" to limit.toString()))
    return Json.list(data.opt("days")).map { DaySummary.from(it) }
}

/** يوم التحويل. من غير day = النهاردة على الكمبيوتر، وبـ day = اليوم اللي المستخدم اختاره. */
suspend fun ApiClient.today(day: String = "", manual: Boolean = true): TodayData {
    val query = LinkedHashMap<String, String>()
    if (manual) query["manual"] = "1"
    if (day.isNotEmpty()) query["date"] = day
    return TodayData.from(call("/api/today", query = query))
}

suspend fun ApiClient.invoiceDetail(number: Int): InvoiceDetail =
    InvoiceDetail.from(call("/api/invoice/$number"))

suspend fun ApiClient.printInvoices(numbers: List<Int>, size: String): PrintResult {
    val array = JSONArray()
    numbers.forEach { array.put(it) }
    val body = JSONObject().put("numbers", array).put("size", size)
    return PrintResult.from(call("/api/invoices/print", method = "POST", body = body))
}

/** تعديل فاتورة: بيتبعت اللي اتغيّر بس (patient / items) */
suspend fun ApiClient.updateInvoice(number: Int, body: JSONObject): InvoiceUpdate =
    InvoiceUpdate.from(call("/api/invoice/$number", method = "PUT", body = body))

/** أصناف الكمبيوتر اللي بتتكتب في صفحة General، عشان نقترحها وانت بتكتب */
suspend fun ApiClient.items(): List<ItemSuggestion> {
    val data = call("/api/items")
    return Json.list(data.opt("items"))
        .map { ItemSuggestion.from(it) }
        .filter { it.name.isNotEmpty() }
}

suspend fun ApiClient.autoStatus(): WatchStatus =
    WatchStatus.from(call("/api/auto/status"))

/** تحويل مجموعة مذكرات Fly مرة واحدة، وطباعة اللي يتحوّل */
suspend fun ApiClient.batchConvert(ticketIDs: List<Int>, doPrint: Boolean, size: String): BatchOutcome {
    val array = JSONArray()
    ticketIDs.forEach { array.put(it) }
    val body = JSONObject().put("ticket_ids", array).put("print", doPrint).put("size", size)
    return BatchOutcome.from(call("/api/fly/invoices", method = "POST", body = body))
}
