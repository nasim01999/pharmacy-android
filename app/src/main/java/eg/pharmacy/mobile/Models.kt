package eg.pharmacy.mobile

import org.json.JSONArray
import org.json.JSONObject

// MARK: - فاتورة عليها مذكرة في Fly

data class Memo(
    val id: Int,
    val time: String,
    val customer: String,
    val memo: String,
    val net: Double,
    val total: Double,
    val discount: Double,
    val isReturn: Boolean,
    val printed: Boolean,
    val printedAt: String,
    val invoiceNumber: Int
) {
    companion object {
        fun from(json: JSONObject): Memo {
            val printedAt = Json.str(json.opt("printed_at"))
            return Memo(
                id = Json.int(json.opt("id")),
                time = Json.str(json.opt("time")),
                customer = Json.str(json.opt("customer")),
                memo = Json.str(json.opt("memo")),
                net = Json.dbl(json.opt("net")),
                total = Json.dbl(json.opt("total")),
                discount = Json.dbl(json.opt("discount")),
                isReturn = Json.bool(json.opt("is_return")),
                printed = Json.boolOrNull(json.opt("printed")) ?: printedAt.isNotEmpty(),
                printedAt = printedAt,
                invoiceNumber = Json.int(json.opt("number"))
            )
        }
    }
}

// MARK: - سطر في فاتورة Fly

data class TicketLine(
    val name: String,
    val packs: Int,
    val units: Int,
    val price: Double,
    val value: Double
) {
    companion object {
        fun from(json: JSONObject) = TicketLine(
            name = Json.str(json.opt("name")),
            packs = Json.int(json.opt("packs")),
            units = Json.int(json.opt("units")),
            price = Json.dbl(json.opt("price")),
            value = Json.dbl(json.opt("value"))
        )
    }
}

data class TicketHead(
    val id: Int,
    val time: String,
    val customer: String,
    val memo: String,
    val net: Double,
    val total: Double,
    val isReturn: Boolean
) {
    companion object {
        fun from(json: JSONObject) = TicketHead(
            id = Json.int(json.opt("id")),
            time = Json.str(json.opt("time")),
            customer = Json.str(json.opt("customer")),
            memo = Json.str(json.opt("memo")),
            net = Json.dbl(json.opt("net")),
            total = Json.dbl(json.opt("total")),
            isReturn = Json.bool(json.opt("is_return"))
        )
    }
}

// MARK: - صف في صفحة General (بيتعدّل على الموبايل)

data class GeneralRow(
    val name: String = "",
    val qty: String = "1",
    val type: String = "Box",
    val price: String = ""
) {
    val lineTotal: Double
        get() {
            val q = Format.number(qty)
            val p = Format.number(price)
            return if (q > 0 && p > 0) q * p else 0.0
        }

    fun payload(): JSONObject = JSONObject()
        .put("name", name.trim())
        .put("qty", if (qty.isEmpty()) "0" else qty)
        .put("type", type)
        .put("price", if (price.isEmpty()) "0" else price)

    companion object {
        fun fromItem(item: InvoiceItem): GeneralRow {
            val quantity = Format.clean(item.qty)
            val type = item.type.trim()
            return GeneralRow(
                name = item.name,
                qty = if (quantity.isEmpty()) "1" else quantity,
                type = if (type.isEmpty()) "Box" else type,
                price = Format.clean(Format.money(item.price))
            )
        }

        fun from(json: JSONObject): GeneralRow {
            val q = Format.clean(Json.str(json.opt("qty")))
            val t = Json.str(json.opt("type")).trim()
            return GeneralRow(
                name = Json.str(json.opt("name")),
                qty = if (q.isEmpty()) "1" else q,
                type = if (t.isEmpty()) "Box" else t,
                price = Format.clean(Json.str(json.opt("price")))
            )
        }
    }
}

// MARK: - الفاتورة كاملة زي ما السيرفر بيرجّعها

data class TicketDetail(
    val head: TicketHead,
    val memo: String,
    val account: String,
    val lines: List<TicketLine>,
    val rows: List<GeneralRow>,
    val skipped: Int,
    val isTwin: Boolean,
    val returned: Boolean,
    val isReturn: Boolean,
    val total: Double
) {
    /** اسم العميل الافتراضي: اسم المريض (المذكرة) لحسابات المستشفى/التأمين، وإلا اسم الحساب */
    val clientDefault: String
        get() {
            val memoText = memo.trim()
            if (isTwin && memoText.isNotEmpty()) return memoText
            return account.trim()
        }

    companion object {
        fun from(json: JSONObject) = TicketDetail(
            head = TicketHead.from(Json.obj(json.opt("ticket"))),
            memo = Json.str(json.opt("memo")),
            account = Json.str(json.opt("account")),
            lines = Json.list(json.opt("lines")).map { TicketLine.from(it) },
            rows = Json.list(json.opt("rows")).map { GeneralRow.from(it) },
            skipped = Json.int(json.opt("skipped")),
            isTwin = Json.bool(json.opt("is_twin")),
            returned = Json.bool(json.opt("returned")),
            isReturn = Json.bool(json.opt("is_return")),
            total = Json.dbl(json.opt("total"))
        )
    }
}

// MARK: - حارس التكرار (البرنامج 1.0.67+)

data class DuplicateInfo(val kind: String, val number: Int, val patient: String, val time: String) {
    /** سطر قصير يوضّح الفاتورة القديمة */
    val detail: String
        get() {
            val bits = ArrayList<String>()
            if (number > 0) bits.add("فاتورة #$number")
            if (patient.isNotEmpty()) bits.add(patient)
            if (time.isNotEmpty()) bits.add(Format.shortTime(time))
            return bits.joinToString(" · ")
        }

    companion object {
        fun from(json: JSONObject?): DuplicateInfo? {
            if (json == null) return null
            return DuplicateInfo(
                kind = Json.str(json.opt("kind")),
                number = Json.int(json.opt("number")),
                patient = Json.str(json.opt("patient")),
                time = Json.str(json.opt("time"))
            )
        }
    }
}

// MARK: - نتيجة الإنشاء

data class CreatedInvoice(
    val number: Int,
    val total: Double,
    val items: Int,
    val duplicate: Boolean,
    val skipped: Int,
    val printRequested: Boolean,
    val printOK: Boolean,
    val printMessage: String
) {
    companion object {
        fun from(json: JSONObject): CreatedInvoice {
            val printed = json.opt("print") as? JSONObject
            return CreatedInvoice(
                number = Json.int(json.opt("number")),
                total = Json.dbl(json.opt("total")),
                items = Json.int(json.opt("items")),
                duplicate = Json.bool(json.opt("duplicate")),
                skipped = Json.int(json.opt("skipped")),
                printRequested = printed != null,
                printOK = printed != null && Json.bool(printed.opt("ok")),
                printMessage = if (printed != null) Json.str(printed.opt("message")) else ""
            )
        }
    }
}

// MARK: - ملف الموافقة اللي على الفاتورة (البرنامج 1.0.65+)

data class Approval(val name: String, val size: Long, val daysLeft: Int, val url: String) {
    /** الموافقة بتتشال بعد 15 يوم، فبنحذّر قبل ما تخلص */
    val hint: String
        get() = when {
            daysLeft <= 0 -> "آخر يوم"
            daysLeft == 1 -> "فاضل يوم"
            daysLeft == 2 -> "فاضل يومين"
            else -> ""
        }

    companion object {
        fun from(json: JSONObject?): Approval? {
            if (json == null || json == JSONObject.NULL) return null
            val url = Json.str(json.opt("url"))
            val name = Json.str(json.opt("name"))
            if (url.isEmpty() && name.isEmpty()) return null
            return Approval(
                name = name,
                size = Json.dbl(json.opt("size")).toLong(),
                daysLeft = Json.int(json.opt("days_left")),
                url = url
            )
        }
    }
}

// MARK: - السجل (آخر الفواتير)

data class HistoryItem(
    val number: Int,
    val patient: String,
    val date: String,
    val time: String,
    val total: Double,
    val exists: Boolean,
    val printed: Boolean,
    val printedAt: String,
    val approval: Approval? = null
) {
    companion object {
        fun from(json: JSONObject): HistoryItem {
            val printedAt = Json.str(json.opt("printed_at"))
            return HistoryItem(
                number = Json.int(json.opt("number")),
                patient = Json.str(json.opt("patient")),
                date = Json.str(json.opt("date")),
                time = Json.str(json.opt("time")),
                total = Json.dbl(json.opt("total")),
                exists = Json.boolOrNull(json.opt("exists")) ?: true,
                printed = Json.boolOrNull(json.opt("printed")) ?: printedAt.isNotEmpty(),
                printedAt = printedAt,
                approval = Approval.from(json.opt("approval") as? JSONObject)
            )
        }
    }
}

// MARK: - الحسابات اللي عليها مذكرات (زراير الفلتر)

data class AccountFilter(val name: String, val count: Int) {
    companion object {
        fun from(json: JSONObject) = AccountFilter(
            name = Json.str(json.opt("name")),
            count = Json.int(json.opt("count"))
        )
    }
}

// MARK: - بيانات السيرفر

data class ServerInfo(
    val app: String,
    val version: String,
    val pharmacy: String,
    val units: List<String>,
    val time: String
) {
    companion object {
        fun from(json: JSONObject) = ServerInfo(
            app = Json.str(json.opt("app")),
            version = Json.str(json.opt("version")),
            pharmacy = Json.str(json.opt("pharmacy")),
            units = Json.strList(json.opt("units")),
            time = Json.str(json.opt("time"))
        )
    }
}

// MARK: - حالة المراقبة

data class WatchStatus(
    val on: Boolean,
    val folder: String,
    val lastScan: String,
    val mode: String,
    val phone: Boolean
) {
    /** الوضع الصامت = الملفات بتتحوّل لوحدها من غير نافذة على الكمبيوتر */
    val isSilent: Boolean get() = mode.lowercase() == "silent"

    companion object {
        fun from(json: JSONObject) = WatchStatus(
            on = Json.bool(json.opt("on")),
            folder = Json.str(json.opt("folder")),
            lastScan = Json.str(json.opt("last_scan")),
            mode = Json.str(json.opt("mode")),
            phone = Json.bool(json.opt("phone"))
        )
        fun empty() = WatchStatus(false, "", "", "", false)
    }
}

// MARK: - يوم التحويل

data class TodayCompany(val name: String, val count: Int, val total: Double, val patients: List<String>) {
    companion object {
        fun from(json: JSONObject) = TodayCompany(
            name = Json.str(json.opt("name")),
            count = Json.int(json.opt("count")),
            total = Json.dbl(json.opt("total")),
            patients = Json.strList(json.opt("patients"))
        )
    }
}

data class TodayInvoice(
    val number: Int,
    val company: String,
    val companyKey: String,
    val subCompany: String,
    val patient: String,
    val total: Double,
    val time: String,
    val approvalNo: String,
    val cardNo: String,
    val items: Int,
    val invoiceDate: String,
    val auto: Boolean,
    val review: List<String>,
    val printed: Boolean,
    val printedAt: String,
    val editedAt: String,
    val changedAfterPrint: Boolean,
    val held: Boolean,
    /** الاسم العربي اتحوّل بحرف مش متأكد منه (البرنامج 1.0.48+) */
    val nameGuess: Boolean,
    /** فاتورة ملغية: مش بتتحدد ولا بتتطبع */
    val cancelled: Boolean,
    /** أسماء الأصناف اللي من غير كود (الكمبيوتر 1.0.77+). فاضية = مفيش صنف بدون كود. */
    val heldItems: List<String>,
    /** ممكن نجرّب تحويلها تاني (السيرفر 1.1.29+) */
    val canRetry: Boolean = false,
    val retry: RetrySpec = RetrySpec.none
) {
    /** محتجزة بسبب صنف من غير كود: ليها علامة تانية غير «محتجز» */
    val uncoded: Boolean get() = held && heldItems.isNotEmpty()

    /** «تم الطباعة · 18:22» أو «تم الطباعة» لو الوقت مش موجود */
    val printedTag: String
        get() {
            val clock = Format.clock(printedAt)
            return if (clock.isEmpty()) "تم الطباعة" else "تم الطباعة · $clock"
        }

    val companyLine: String
        get() {
            if (subCompany.isEmpty() || subCompany == company) return company
            if (company.isEmpty()) return subCompany
            return "$company · $subCompany"
        }

    companion object {
        fun from(json: JSONObject) = TodayInvoice(
            number = Json.int(json.opt("number")),
            company = Json.str(json.opt("company")),
            companyKey = Json.str(json.opt("company_key")),
            subCompany = Json.str(json.opt("sub_company")),
            patient = Json.str(json.opt("patient")),
            total = Json.dbl(json.opt("total")),
            time = Json.str(json.opt("time")),
            approvalNo = Json.str(json.opt("approval_no")),
            cardNo = Json.str(json.opt("card_no")),
            items = Json.int(json.opt("items")),
            invoiceDate = Json.str(json.opt("invoice_date")),
            auto = Json.bool(json.opt("auto")),
            review = Json.fieldNames(json.opt("review")),
            printed = Json.boolOrNull(json.opt("printed")) ?: Json.str(json.opt("printed_at")).isNotEmpty(),
            printedAt = Json.str(json.opt("printed_at")),
            editedAt = Json.str(json.opt("edited_at")),
            changedAfterPrint = Json.bool(json.opt("changed_after_print")),
            held = Json.bool(json.opt("held")),
            nameGuess = Json.bool(json.opt("name_guess")),
            cancelled = Json.bool(json.opt("cancelled")),
            heldItems = Json.strList(json.opt("held_items")),
            canRetry = Json.bool(json.opt("can_retry")),
            retry = RetrySpec.from(json)
        )
    }
}

data class TodayProblem(
    val file: String,
    val company: String,
    val reason: String,
    val time: String,
    /** السيرفر بيقول إن الملف ده ممكن نجرّبه تاني */
    val canRetry: Boolean = false,
    val retry: RetrySpec = RetrySpec.none,
    /** معرّف السطر عند الكمبيوتر: هو اللي بنشيل بيه (البرنامج 1.1.34+) */
    val id: String = "",
    val date: String = "",
    val path: String = "",
    val dismissed: Boolean = false,
    val dismissedAt: String = ""
) {
    /** مفتاح العرض: المعرّف لو موجود، وإلا اسم الملف + الوقت + السبب */
    val key: String get() = if (id.isNotEmpty()) "id:$id" else "f:$file|$time|$reason|$company"

    /** نقدر نشيله لو الكمبيوتر باعت id أو مسار */
    val canDismiss: Boolean get() = id.isNotEmpty() || path.isNotEmpty()

    companion object {
        fun from(json: JSONObject) = TodayProblem(
            file = Json.str(json.opt("file")),
            company = Json.str(json.opt("company")),
            reason = Json.str(json.opt("reason")),
            time = Json.str(json.opt("time")),
            canRetry = Json.bool(json.opt("can_retry")),
            retry = RetrySpec.from(json),
            id = Json.str(json.opt("id")),
            date = Json.str(json.opt("date")),
            path = Json.str(json.opt("path")),
            dismissed = Json.bool(json.opt("dismissed")),
            dismissedAt = Json.str(json.opt("dismissed_at"))
        )
    }
}

data class TodayUnknown(val file: String, val time: String) {
    companion object {
        fun from(json: JSONObject) = TodayUnknown(
            file = Json.str(json.opt("file")),
            time = Json.str(json.opt("time"))
        )
    }
}

data class TodayReview(val number: Int, val patient: String, val company: String, val fields: List<String>) {
    companion object {
        fun from(json: JSONObject) = TodayReview(
            number = Json.int(json.opt("number")),
            patient = Json.str(json.opt("patient")),
            company = Json.str(json.opt("company")),
            fields = Json.fieldNames(json.opt("fields"))
        )
    }
}

data class TodayData(
    val date: String,
    val count: Int,
    val autoCount: Int,
    val manualCount: Int,
    val total: Double,
    val companies: List<TodayCompany>,
    val invoices: List<TodayInvoice>,
    val review: List<TodayReview>,
    val problems: List<TodayProblem>,
    /** كام فشل متشال في الأرشيف (عدّادات الكمبيوتر) */
    val problemsDismissed: Int = 0,
    val unknownDismissed: Int = 0,
    val unknown: List<TodayUnknown>,
    val watch: WatchStatus,
    val printer: String,
    /** هل السيرفر بعت حالة المراقبة أصلاً؟ من غيرها مش بنقول إنها متوقفة */
    val hasWatch: Boolean
) {
    val reviewCount: Int get() = review.size
    val heldCount: Int get() = invoices.count { it.held }
    val printedCount: Int get() = invoices.count { it.printed }
    val waitingCount: Int get() = invoices.count { !it.printed && !it.held && !it.cancelled }

    companion object {
        fun from(json: JSONObject): TodayData {
            val invoices = Json.list(json.opt("invoices")).map { TodayInvoice.from(it) }
            var review = Json.list(json.opt("review")).map { TodayReview.from(it) }
            if (review.isEmpty()) {
                review = invoices.filter { it.review.isNotEmpty() }.map {
                    TodayReview(it.number, it.patient, it.company, it.review)
                }
            }
            var count = Json.int(json.opt("count"))
            if (count == 0 && invoices.isNotEmpty()) count = invoices.size
            return TodayData(
                date = Json.str(json.opt("date")),
                count = count,
                autoCount = Json.int(json.opt("auto_count")),
                manualCount = Json.int(json.opt("manual_count")),
                total = Json.dbl(json.opt("total")),
                companies = Json.list(json.opt("companies")).map { TodayCompany.from(it) }.filter { it.name.isNotEmpty() },
                invoices = invoices,
                review = review,
                problems = Json.list(json.opt("problems")).map { TodayProblem.from(it) },
                problemsDismissed = Json.int(json.opt("problems_dismissed")),
                unknownDismissed = Json.int(json.opt("unknown_dismissed")),
                unknown = Json.list(json.opt("unknown")).map { TodayUnknown.from(it) },
                watch = WatchStatus.from(Json.obj(json.opt("watch"))),
                printer = printerName(json.opt("printer")),
                hasWatch = json.opt("watch") is JSONObject
            )
        }

        /** الطابعة ممكن تيجي نص أو {name: ...} */
        private fun printerName(value: Any?): String {
            if (value is String) return value
            val dict = Json.obj(value)
            if (dict.length() == 0) return ""
            val name = Json.str(dict.opt("name"))
            return if (name.isEmpty()) Json.str(dict.opt("printer")) else name
        }
    }
}

// MARK: - يوم في قايمة الأيام

data class DaySummary(
    val date: String,
    val count: Int,
    val total: Double,
    val printed: Int,
    val unprinted: Int,
    val authoritative: Boolean
) {
    val label: String get() = Format.dayLabel(date)

    /** «3 مستنية»: بنعرضها لما نبقى عارفين مين اتطبع فعلاً */
    val waitingText: String
        get() {
            if (unprinted <= 0 || !(authoritative || printed > 0)) return ""
            return if (unprinted == 1) "واحدة مستنية" else "$unprinted مستنية"
        }

    companion object {
        fun from(json: JSONObject) = DaySummary(
            date = Json.str(json.opt("date")),
            count = Json.int(json.opt("count")),
            total = Json.dbl(json.opt("total")),
            printed = Json.int(json.opt("printed")),
            unprinted = Json.int(json.opt("unprinted")),
            authoritative = true
        )
    }
}

// MARK: - ملخص أيام فواتير Fly (البرنامج على الكمبيوتر 1.0.47+)

data class FlyDay(
    val date: String,
    val count: Int,
    val total: Double,
    val converted: Int,
    val printed: Int,
    val unprinted: Int
) {
    /** بنحوّله لشكل اليوم اللي شاشة الأيام بتفهمه */
    fun summary(): DaySummary = DaySummary(
        date = date,
        count = count,
        total = total,
        printed = printed,
        unprinted = unprinted,
        authoritative = true
    )

    companion object {
        fun from(json: JSONObject) = FlyDay(
            date = Json.str(json.opt("date")),
            count = Json.int(json.opt("count")),
            total = Json.dbl(json.opt("total")),
            converted = Json.int(json.opt("converted")),
            printed = Json.int(json.opt("printed")),
            unprinted = Json.int(json.opt("unprinted"))
        )
    }
}

data class FlyDaysResult(val today: String, val days: List<FlyDay>) {
    companion object {
        fun from(json: JSONObject) = FlyDaysResult(
            today = Json.str(json.opt("today")),
            days = Json.list(json.opt("days")).map { FlyDay.from(it) }.filter { it.date.isNotEmpty() }
        )
    }
}

// MARK: - تعديل الفاتورة

data class EditProblem(
    val row: Int = 0,
    val field: String = "",
    val message: String = ""
) {
    val fieldLabel: String
        get() = when (this.field.lowercase()) {
            "name" -> "اسم الصنف"
            "qty" -> "الكمية"
            "price" -> "السعر"
            "total" -> "الإجمالي"
            "patient" -> "اسم المريض"
            "items" -> "الأصناف"
            else -> this.field
        }

    /** نص جاهز للعرض: مع رقم السطر لو المشكلة في سطر */
    val displayText: String
        get() = if (row > 0) {
            if (message.isEmpty()) "سطر $row: $fieldLabel" else "سطر $row: $message"
        } else {
            if (message.isEmpty()) fieldLabel else message
        }

    companion object {
        fun from(json: JSONObject) = EditProblem(
            row = Json.int(json.opt("row")),
            field = Json.str(json.opt("field")),
            message = Json.str(json.opt("message"))
        )
    }
}

data class InvoiceUpdate(val invoice: InvoiceDetail, val changed: List<String>) {
    companion object {
        fun from(json: JSONObject) = InvoiceUpdate(
            invoice = InvoiceDetail.from(json),
            changed = Json.strList(json.opt("changed"))
        )
    }
}

// MARK: - فاتورة واحدة

data class InvoiceItem(
    val name: String,
    val qty: String,
    val type: String,
    val price: Double,
    val total: Double
) {
    companion object {
        fun from(json: JSONObject) = InvoiceItem(
            name = Json.str(json.opt("name")),
            qty = Json.str(json.opt("qty")),
            type = Json.str(json.opt("type")),
            price = Json.dbl(json.opt("price")),
            total = Json.dbl(json.opt("total"))
        )
    }
}

data class ReviewField(val field: String, val kind: String) {
    val label: String
        get() = when (this.field.lowercase()) {
            "patient", "patient_name" -> "اسم المريض"
            "total" -> "الإجمالي"
            "company" -> "الشركة"
            "sub_company" -> "الجهة"
            "approval_no" -> "رقم الموافقة"
            "card_no" -> "رقم الكارت"
            "items" -> "الأصناف"
            "date", "invoice_date" -> "التاريخ"
            "qty" -> "الكمية"
            "price" -> "السعر"
            "name" -> "اسم الصنف"
            "type" -> "النوع"
            else -> this.field
        }

    companion object {
        fun from(json: JSONObject) = ReviewField(
            field = Json.str(json.opt("field")),
            kind = Json.str(json.opt("kind"))
        )
    }
}

data class InvoiceDetail(
    val number: Int,
    val patient: String,
    val company: String,
    val subCompany: String,
    val total: Double,
    val time: String,
    val date: String,
    val approvalNo: String,
    val cardNo: String,
    val auto: Boolean,
    val exists: Boolean,
    val printed: Boolean,
    val printedAt: String,
    val editedAt: String,
    val changedAfterPrint: Boolean,
    val held: Boolean,
    val heldLines: List<HeldLine>,
    val edits: List<String>,
    val itemsCount: Int,
    val review: List<ReviewField>,
    val items: List<InvoiceItem>,
    val pdfURL: String
) {
    val printedTag: String
        get() {
            val clock = Format.clock(printedAt)
            return if (clock.isEmpty()) "تم الطباعة" else "تم الطباعة · $clock"
        }

    val isEdited: Boolean get() = editedAt.isNotEmpty()

    val companyLine: String
        get() {
            if (subCompany.isEmpty() || subCompany == company) return company
            if (company.isEmpty()) return subCompany
            return "$company · $subCompany"
        }

    companion object {
        fun from(json: JSONObject): InvoiceDetail {
            // الحقول ممكن تكون جوه invoice أو جنبه
            var source = Json.obj(json.opt("invoice"))
            if (source.length() == 0) source = json
            fun value(key: String): Any? = if (source.has(key)) source.opt(key) else json.opt(key)

            var date = Json.str(value("invoice_date"))
            if (date.isEmpty()) date = Json.str(value("date"))

            return InvoiceDetail(
                number = Json.int(value("number")),
                patient = Json.str(value("patient")),
                company = Json.str(value("company")),
                subCompany = Json.str(value("sub_company")),
                total = Json.dbl(value("total")),
                time = Json.str(value("time")),
                date = date,
                approvalNo = Json.str(value("approval_no")),
                cardNo = Json.str(value("card_no")),
                auto = Json.bool(value("auto")),
                exists = if (value("exists") == null) true else Json.bool(value("exists")),
                printed = Json.bool(value("printed")),
                printedAt = Json.str(value("printed_at")),
                editedAt = Json.str(value("edited_at")),
                changedAfterPrint = Json.bool(value("changed_after_print")),
                held = Json.bool(value("held")),
                heldLines = Json.list(value("held_lines")).map { HeldLine.from(it) },
                edits = Json.strList(value("edits")),
                itemsCount = Json.int(value("items_count")),
                review = Json.list(value("review")).map { ReviewField.from(it) },
                items = Json.list(value("items")).map { InvoiceItem.from(it) },
                pdfURL = Json.str(value("pdf_url"))
            )
        }
    }
}

// MARK: - نتيجة الطباعة

data class PrintResult(
    val printed: Int,
    val numbers: List<Int>,
    val missing: List<Int>,
    val review: List<Int>,
    val size: String,
    val sheets: Int,
    val message: String,
    val held: List<Int>,
    /** اللي الموبايل طلبه */
    val requested: String = "",
    /** الورقة الفعلية */
    val paper: String = ""
) {
    /** المقاس اللي بيتعرض: اللي اتطلب، ولو مش موجود بنعرض مقاس الـ PDF */
    val sizeLabel: String get() = paperLabel(if (requested.isNotEmpty()) requested else size)

    companion object {
        fun from(json: JSONObject): PrintResult {
            val numbers = Json.intList(json.opt("numbers"))
            val printed = Json.intOrNull(json.opt("printed")) ?: numbers.size
            return PrintResult(
                printed = printed,
                numbers = numbers,
                missing = Json.intList(json.opt("missing")),
                review = Json.intList(json.opt("review")),
                size = Json.str(json.opt("size")),
                sheets = Json.int(json.opt("sheets")),
                message = Json.str(json.opt("message")),
                held = Json.list(json.opt("held")).map { Json.int(it.opt("number")) }.filter { it > 0 },
                requested = Json.str(json.opt("requested")),
                paper = Json.str(json.opt("paper"))
            )
        }
    }
}

// MARK: - سطر محتجز (مبيعات غير مشفّرة)

data class HeldLine(
    val name: String,
    val packs: Int,
    val units: Int,
    val price: Double,
    val qty: String = ""
) {
    val detailText: String
        get() {
            val bits = ArrayList<String>()
            if (qty.isNotEmpty()) {
                bits.add("الكمية: $qty")
            } else {
                if (packs > 0) bits.add("$packs علبة")
                if (units > 0) bits.add("$units وحدة")
            }
            if (price > 0) bits.add("${Format.money(price)} ج")
            return bits.joinToString(" · ")
        }

    companion object {
        fun from(json: JSONObject) = HeldLine(
            name = Json.str(json.opt("name")),
            packs = Json.int(json.opt("packs")),
            units = Json.int(json.opt("units")),
            price = Json.dbl(json.opt("price")),
            qty = Json.str(json.opt("qty")).trim()
        )
    }
}

// MARK: - صف نتيجة تحويل مجموعة مذكرات

data class BatchResultRow(
    val ticketID: Int,
    val status: String,
    val number: Int,
    val patient: String,
    val company: String,
    val total: Double,
    val duplicate: Boolean,
    val heldLines: List<HeldLine>,
    val reason: String,
    val error: String
) {
    val isHeld: Boolean get() = status == "held"
    val isFailed: Boolean get() = status == "failed"
    val isPrinted: Boolean get() = status == "printed"
    /** اتحوّلت قبل كده: الكمبيوتر مردّش يعملها لوحده */
    val isDuplicate: Boolean get() = status == "duplicate"
    val problemText: String get() = if (error.isNotEmpty()) error else reason

    companion object {
        fun from(json: JSONObject) = BatchResultRow(
            ticketID = Json.int(json.opt("ticket_id")),
            status = Json.str(json.opt("status")),
            number = Json.int(json.opt("number")),
            patient = Json.str(json.opt("patient")),
            company = Json.str(json.opt("company")),
            total = Json.dbl(json.opt("total")),
            duplicate = Json.bool(json.opt("duplicate")),
            heldLines = Json.list(json.opt("held_lines")).map { HeldLine.from(it) },
            reason = Json.str(json.opt("reason")),
            error = Json.str(json.opt("error"))
        )
    }
}

data class BatchOutcome(
    val results: List<BatchResultRow>,
    val printed: Int,
    val converted: Int,
    val held: Int,
    val failed: Int,
    val size: String,
    val sheets: Int,
    val message: String,
    val requested: String = "",
    val paper: String = ""
) {
    val heldRows: List<BatchResultRow> get() = results.filter { it.status == "held" }
    val failedRows: List<BatchResultRow> get() = results.filter { it.status == "failed" }
    val duplicateRows: List<BatchResultRow> get() = results.filter { it.status == "duplicate" }

    val sizeLabel: String get() = paperLabel(if (requested.isNotEmpty()) requested else size)

    companion object {
        fun from(json: JSONObject): BatchOutcome {
            val results = Json.list(json.opt("results")).map { BatchResultRow.from(it) }
            // لو السيرفر مابعتش العدادات، بنحسبها من الصفوف (صفر صريح بيفضل صفر)
            val printed = Json.intOrNull(json.opt("printed")) ?: results.count { it.status == "printed" }
            val converted = Json.intOrNull(json.opt("converted")) ?: results.count { it.status == "converted" }
            val held = Json.intOrNull(json.opt("held")) ?: results.count { it.status == "held" }
            val failed = Json.intOrNull(json.opt("failed")) ?: results.count { it.status == "failed" }
            return BatchOutcome(
                results = results,
                printed = printed,
                converted = converted,
                held = held,
                failed = failed,
                size = Json.str(json.opt("size")),
                sheets = Json.int(json.opt("sheets")),
                message = Json.str(json.opt("message")),
                requested = Json.str(json.opt("requested")),
                paper = Json.str(json.opt("paper"))
            )
        }
    }
}

// MARK: - اقتراح اسم الصنف (من /api/items على الكمبيوتر)

data class ItemSuggestion(
    val name: String,
    val price: Double,
    val count: Int,
    val lastUsed: String
) {
    companion object {
        fun from(json: JSONObject) = ItemSuggestion(
            name = Json.str(json.opt("name")).trim(),
            price = Json.dbl(json.opt("price")),
            count = Json.int(json.opt("count")),
            lastUsed = Json.str(json.opt("last_used"))
        )
    }
}

// MARK: - قوايم جاهزة

fun rowsToJson(rows: List<GeneralRow>): JSONArray {
    val array = JSONArray()
    rows.forEach { array.put(it.payload()) }
    return array
}


// MARK: - مفاتيح الجهاز (السيرفر 1.1.29+)

/** الصلاحيات اللي الكمبيوتر مدّيها للجهاز ده */
data class DeviceAllow(val today: Boolean, val invoices: Boolean) {
    val any: Boolean get() = today || invoices

    companion object {
        fun all() = DeviceAllow(true, true)

        fun from(json: JSONObject?): DeviceAllow? {
            if (json == null || json.length() == 0) return null
            return DeviceAllow(
                today = Json.bool(json.opt("today")),
                invoices = Json.bool(json.opt("invoices"))
            )
        }
    }
}

data class DeviceHello(val key: String, val allow: DeviceAllow) {
    companion object {
        fun from(json: JSONObject) = DeviceHello(
            key = Json.str(json.opt("key")),
            allow = DeviceAllow.from(json.optJSONObject("allow")) ?: DeviceAllow.all()
        )
    }
}

// MARK: - بوابة «راجع قبل الطباعة»

data class PrintReviewItem(val number: Int, val patient: String, val reasons: List<String>)

data class PrintReviewGate(val message: String, val items: List<PrintReviewItem>) {
    companion object {
        fun from(json: JSONObject?): PrintReviewGate {
            val message = Json.str(json?.opt("message"))
            val items = ArrayList<PrintReviewItem>()
            val raw = json?.opt("review")
            if (raw is JSONArray) {
                for (i in 0 until raw.length()) {
                    val value = raw.opt(i)
                    if (value is JSONObject) {
                        val reasons = when {
                            Json.strList(value.opt("reasons")).isNotEmpty() -> Json.strList(value.opt("reasons"))
                            Json.strList(value.opt("fields")).isNotEmpty() -> Json.strList(value.opt("fields"))
                            Json.str(value.opt("reason")).isNotEmpty() -> listOf(Json.str(value.opt("reason")))
                            else -> emptyList()
                        }
                        items.add(
                            PrintReviewItem(
                                number = Json.int(value.opt("number")),
                                patient = Json.str(value.opt("patient")),
                                reasons = reasons
                            )
                        )
                    } else {
                        val number = Json.int(value)
                        if (number > 0) items.add(PrintReviewItem(number, "", emptyList()))
                    }
                }
            }
            return PrintReviewGate(message, items)
        }
    }
}

// MARK: - حارس المراقبة

data class GuardAlert(
    val noPdfToday: Boolean,
    /** من الساعة كام وهو مفيش PDF */
    val from: String,
    val folder: String,
    val lastPdfAt: String
) {
    companion object {
        fun from(json: JSONObject): GuardAlert {
            val guard = json.optJSONObject("guard")
            return GuardAlert(
                noPdfToday = Json.bool(guard?.opt("no_pdf_today")) || Json.bool(json.opt("no_pdf_today")),
                from = Json.str(guard?.opt("from")),
                folder = Json.str(json.opt("folder")),
                lastPdfAt = Json.str(json.opt("last_pdf_at"))
            )
        }
    }
}

// MARK: - شاشة المراجعة

data class ReviewEntry(
    val number: Int,
    val patient: String,
    val company: String,
    val date: String,
    val approvalNo: String,
    /** أسباب المراجعة نصوص جاهزة من الكمبيوتر */
    val reasons: List<String>
) {
    companion object {
        fun from(json: JSONObject) = ReviewEntry(
            number = Json.int(json.opt("number")),
            patient = Json.str(json.opt("patient")),
            company = Json.str(json.opt("company")),
            date = Json.str(json.opt("date")),
            approvalNo = Json.str(json.opt("approval_no")),
            reasons = Json.strList(json.opt("reasons"))
        )
    }
}

/**
 * تفاصيل «جرّب تاني» من /api/today: إما ملف (path) أو مذكرات Fly (ticket_ids).
 * auto بيروح /api/auto/retry بـ {"path": ...}، وfly بيروح /api/fly/retry بـ {"ticket_ids": [...]}.
 */
data class RetrySpec(val kind: String, val path: String, val ticketIds: List<Int>) {
    val isFly: Boolean get() = ticketIds.isNotEmpty() || kind.lowercase().contains("fly")
    /** بنعرض الزرار بس لو عندنا اللي السيرفر محتاجه */
    val usable: Boolean get() = if (isFly) ticketIds.isNotEmpty() else path.isNotEmpty()

    companion object {
        val none = RetrySpec("", "", emptyList())

        fun from(json: JSONObject): RetrySpec = when (val raw = json.opt("retry")) {
            is JSONObject -> {
                val path = Json.str(raw.opt("path"))
                val ids = Json.intList(raw.opt("ticket_ids"))
                var kind = Json.str(raw.opt("kind"))
                if (kind.isEmpty()) kind = if (path.isNotEmpty()) "auto" else "fly"
                RetrySpec(kind, path, ids)
            }
            is String -> RetrySpec(raw, "", emptyList())
            else -> none
        }
    }
}
