package eg.pharmacy.mobile

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

data class EditOutcome(val number: Int, val update: InvoiceUpdate)

sealed class LoadState {
    object Idle : LoadState()
    object Loading : LoadState()
    object Loaded : LoadState()
    data class Failed(val message: String) : LoadState()
}

/**
 * بيانات القوايم: فواتير Fly اللي عليها ملاحظات، الحسابات، السجل، والفاتورة المفتوحة.
 */
class InvoicesViewModel(app: Application) : AndroidViewModel(app) {

    var memos by mutableStateOf<List<Memo>>(emptyList())
        private set
    var accounts by mutableStateOf<List<AccountFilter>>(emptyList())
        private set
    var listState by mutableStateOf<LoadState>(LoadState.Idle)
        private set
    var query by mutableStateOf("")
    var company by mutableStateOf("")

    /** «كل البيعات»: مفعّل = كل المبيعات، مقفول (الافتراضي) = اللي فيها ملاحظات بس */
    var allSales by mutableStateOf(false)

    /** تاريخ الكمبيوتر زي ما /api/fly/days بيقوله (أصدق من تاريخ الموبايل) */
    var serverToday by mutableStateOf(Format.todayKey())
        private set
    /** اليوم المعروض في صفحة فواتير Fly (YYYY-MM-DD). الافتراضي النهاردة */
    var memoDay by mutableStateOf(Format.todayKey())
        private set
    /** هل المستخدم اختار يوم بنفسه؟ لو لأ، بنمشي على تاريخ الكمبيوتر */
    private var dayChosen = false
    var memoDays by mutableStateOf<List<DaySummary>>(emptyList())
        private set

    /** المذكرات زي ما جت من الكمبيوتر، قبل فلتر اليوم */
    private var rawMemos: List<Memo> = emptyList()

    val isTodayMemos: Boolean get() = memoDay == serverToday

    val memoDayLabel: String get() = if (isTodayMemos) "النهاردة" else Format.dayLabel(memoDay)

    /** لو ولا مذكرة ليها تاريخ مفهوم، بنعرض الكل بدل ما الشاشة تبقى فاضية */
    private val canFilterByDay: Boolean get() = rawMemos.any { Format.dateKey(it.time).isNotEmpty() }

    fun openMemoDay(day: String) {
        memoDay = day
        dayChosen = true
        applyDayFilter()
    }

    /** رجوع للنهاردة بتاع الكمبيوتر */
    fun backToToday() {
        memoDay = serverToday
        dayChosen = false
        applyDayFilter()
    }

    private fun applyDayFilter() {
        memos = if (canFilterByDay) rawMemos.filter { Format.dateKey(it.time) == memoDay } else rawMemos
    }

    /** ملخص الأيام من /api/fly/days، ولو النسخة قديمة (404) بنبنيه من المذكرات اللي معانا */
    suspend fun loadMemoDays(api: ApiClient) {
        try {
            val result = api.flyDays(limit = 30)
            if (result.days.isNotEmpty() || result.today.isNotEmpty()) {
                if (result.today.isNotEmpty()) {
                    serverToday = result.today
                    // لسه ماختارش يوم بنفسه: بنفتح على تاريخ الكمبيوتر
                    if (!dayChosen) memoDay = result.today
                }
                memoDays = result.days.map { it.summary() }.sortedByDescending { it.date }
                daysAt = System.currentTimeMillis()
                if (memoDays.isEmpty()) {
                    memoDays = listOf(
                        DaySummary(serverToday, 0, 0.0, 0, 0, true)
                    )
                }
                return
            }
        } catch (e: ApiException) {
            // 404 = نسخة قديمة من البرنامج: بنكمّل بالبناء المحلي
            // 401 = الكود بقى غلط، وده بيتعالج في الشاشة
            if (e.isUnauthorized) throw e
        } catch (e: Exception) {
            // أي حاجة تانية: برضه بنكمّل محليًا
        }
        buildMemoDaysLocally()
    }

    private fun buildMemoDaysLocally() {
        val rows = LinkedHashMap<String, Int>()
        rawMemos.forEach { memo ->
            val key = Format.dateKey(memo.time)
            if (key.isEmpty()) return@forEach
            rows[key] = (rows[key] ?: 0) + 1
        }
        val today = serverToday
        if (!rows.containsKey(today)) rows[today] = 0
        memoDays = rows.entries
            .map {
                DaySummary(
                    date = it.key,
                    count = it.value,
                    total = 0.0,
                    printed = 0,
                    unprinted = 0,
                    authoritative = false
                )
            }
            .sortedByDescending { it.date }
    }

    var history by mutableStateOf<List<HistoryItem>>(emptyList())
        private set
    var historyState by mutableStateOf<LoadState>(LoadState.Idle)
        private set

    companion object {
        /** آخر N مذكرة بتتحمّل مرة واحدة، ومكتوب على الشاشة إنها آخر N */
        const val MEMOS_LIMIT = 200
        const val HISTORY_LIMIT = 100
    }

    private val details = HashMap<Int, TicketDetail>()
    private val created = HashMap<Int, CreatedInvoice>()

    // MARK: - القايمة

    // كاش قصير (دقيقتين) للعملاء والأيام: الرجوع للتاب يبقى فوري
    private var accountsAt = 0L
    private var daysAt = 0L

    private fun fresh(at: Long): Boolean =
        at > 0 && System.currentTimeMillis() - at < 120_000L

    /**
     * تحميل تاب الفواتير: العملاء والأيام والمذكرات مع بعض (مش ورا بعض)،
     * والقايمة بتظهر أول ما المذكرات توصل.
     */
    suspend fun loadMemosTab(api: ApiClient, quiet: Boolean = false, force: Boolean = false) {
        coroutineScope {
            if (force || !fresh(accountsAt)) launch { runCatching { loadAccounts(api) } }
            if (force || !fresh(daysAt)) launch { runCatching { loadMemoDays(api) } }
            launch { runCatching { loadMemos(api, quiet) } }
        }
        // لو تاريخ الكمبيوتر وصل بعد القايمة، بنعيد فلتر اليوم محلياً (من غير طلب جديد)
        applyDayFilter()
    }

    suspend fun loadMemos(api: ApiClient, quiet: Boolean = false) {
        if (!quiet) listState = LoadState.Loading
        try {
            rawMemos = api.memos(
                query,
                company,
                limit = MEMOS_LIMIT,
                date = memoDay,
                allSales = allSales
            )
            applyDayFilter()
            listState = LoadState.Loaded
        } catch (e: Exception) {
            val text = (e as? ApiException)?.message ?: "مش قادر أجيب الفواتير"
            listState = LoadState.Failed(if (text.isEmpty()) "مش قادر أجيب الفواتير" else text)
        }
    }

    suspend fun loadAccounts(api: ApiClient) {
        val items = try {
            api.accounts()
        } catch (e: Exception) {
            return
        }
        accounts = items
        accountsAt = System.currentTimeMillis()
        if (company.isNotEmpty() && items.none { it.name == company }) company = ""
    }

    // MARK: - السجل

    suspend fun loadHistory(api: ApiClient, quiet: Boolean = false) {
        if (!quiet) historyState = LoadState.Loading
        try {
            history = api.history(limit = HISTORY_LIMIT)
            historyState = LoadState.Loaded
        } catch (e: Exception) {
            val text = (e as? ApiException)?.message ?: "مش قادر أجيب السجل"
            historyState = LoadState.Failed(if (text.isEmpty()) "مش قادر أجيب السجل" else text)
        }
    }

    // MARK: - الفاتورة

    suspend fun ticket(api: ApiClient, id: Int, force: Boolean = false): TicketDetail {
        if (!force) {
            details[id]?.let { return it }
        }
        val fresh = api.ticket(id)
        details[id] = fresh
        return fresh
    }

    fun invalidate(id: Int) {
        details.remove(id)
    }

    fun remember(invoice: CreatedInvoice) {
        created[invoice.number] = invoice
    }

    fun createdInvoice(number: Int): CreatedInvoice? = created[number]
}

/**
 * حالة شاشة اليوم.
 */
class TodayViewModel(app: Application) : AndroidViewModel(app) {

    var data by mutableStateOf<TodayData?>(null)
        private set
    var state by mutableStateOf<LoadState>(LoadState.Idle)
        private set
    var selected by mutableStateOf<Set<Int>>(emptySet())
    var company by mutableStateOf("")
    var size by mutableStateOf("A5_ON_A4")
    var printing by mutableStateOf(false)
        private set
    var result by mutableStateOf<PrintResult?>(null)
    var printError by mutableStateOf<String?>(null)
    /** بوابة «راجع قبل الطباعة»: الكمبيوتر رجّع أسباب قبل ما يطبع */
    var reviewGate by mutableStateOf<PrintReviewGate?>(null)
    /** حارس المراقبة: النهاردة مفيش PDF خالص */
    var guard by mutableStateOf<GuardAlert?>(null)
    /** نتيجة «جرّب تاني» على ملف/فاتورة فشلت */
    var retryNote by mutableStateOf<String?>(null)

    // MARK: - أرشيف «فشل القراءة» (على الكمبيوتر)

    /** مفاتيح اللي اتشال في الجلسة دي (عشان يختفي على طول قبل ما الكمبيوتر يرد) */
    var dismissedProblems by mutableStateOf<Set<String>>(emptySet())
        private set

    /** اللي في الأرشيف على الكمبيوتر */
    var archived by mutableStateOf<List<TodayProblem>>(emptyList())
        private set

    /** قايمة الأرشيف اتقرت مرة على الأقل: بعدها القايمة هي المصدر مش عدّاد اليوم */
    var archivedLoaded by mutableStateOf(false)
        private set

    /** مفتاح الفشل: معرّف الكمبيوتر لو موجود، وإلا اسم الملف + الوقت + السبب */
    fun problemKey(problem: TodayProblem): String = problem.key

    fun isProblemDismissed(problem: TodayProblem): Boolean =
        dismissedProblems.contains(problemKey(problem))

    fun visibleProblems(list: List<TodayProblem>): List<TodayProblem> =
        list.filter { !isProblemDismissed(it) }

    /** بيشيل الفشل من «اليوم» ويحفظه في أرشيف الكمبيوتر */
    suspend fun dismissProblem(api: ApiClient, problem: TodayProblem, messageFor: (Throwable) -> String) {
        if (!problem.canDismiss) {
            retryNote = "الكمبيوتر مابعتش معرّف السطر ده. حدّث البرنامج على الكمبيوتر."
            return
        }
        val key = problemKey(problem)
        val before = dismissedProblems
        dismissedProblems = dismissedProblems + key
        try {
            api.dismissFailure(problem.id, problem.path, dismissed = true)
            loadArchived(api)
        } catch (e: Exception) {
            dismissedProblems = before
            retryNote = messageFor(e)
        }
    }

    /** رجّع فشل من الأرشيف لشاشة اليوم */
    suspend fun restoreProblem(api: ApiClient, problem: TodayProblem, messageFor: (Throwable) -> String) {
        try {
            api.dismissFailure(problem.id, problem.path, dismissed = false)
            dismissedProblems = dismissedProblems - problemKey(problem)
            loadArchived(api)
        } catch (e: Exception) {
            retryNote = messageFor(e)
        }
    }

    /** قايمة الأرشيف من الكمبيوتر (لو الكمبيوتر مش عارفها، بنسكت) */
    suspend fun loadArchived(api: ApiClient) {
        try {
            val list = api.dismissedFailures()
            archived = list
            archivedLoaded = true
            // اللي في الأرشيف مش بيظهر في اليوم (والرجوع بيشيله من القايمة دي)
            dismissedProblems = dismissedProblems + list.map { problemKey(it) }
        } catch (e: Exception) {
            // نسخة قديمة من البرنامج: مفيش أرشيف
        }
    }

    /** عدد اللي في الأرشيف: القايمة لو اتقرت، وإلا عدّادات اليوم */
    val archivedCount: Int
        get() {
            if (archivedLoaded) return archived.size
            val data = data
            return (data?.problemsDismissed ?: 0) + (data?.unknownDismissed ?: 0)
        }
    var retrying by mutableStateOf(false)
        private set

    /** وقت آخر تحميل ناجح، عشان لو التحديث فشل نقول الأرقام دي من إمتى */
    var lastGoodAt by mutableStateOf("")
        private set

    fun clearSelection() {
        selected = emptySet()
    }

    /** نتيجة آخر تعديل من شاشة التعديل (عشان شاشة الفاتورة تحدّث نفسها) */
    var lastEdit by mutableStateOf<EditOutcome?>(null)

    fun consumeEdit(): EditOutcome? {
        val value = lastEdit
        lastEdit = null
        return value
    }

    /** فاضي = النهاردة، وغير كده YYYY-MM-DD ليوم قديم اختاره من قايمة الأيام */
    var day by mutableStateOf("")
        private set
    var days by mutableStateOf<List<DaySummary>>(emptyList())
        private set

    val isToday: Boolean get() = day.isEmpty()
    val dayLabel: String get() = if (day.isEmpty()) "النهاردة" else Format.dayLabel(day)

    suspend fun load(api: ApiClient, quiet: Boolean = false, messageFor: (Throwable) -> String) {
        if (!quiet) state = LoadState.Loading
        try {
            val fresh = api.today(day)
            if (day.isNotEmpty() && fresh.date.isNotEmpty() && fresh.date != day) {
                // الكمبيوتر رجّع يوم تاني: نسخته قديمة وبتتجاهل تاريخ اليوم
                data = null
                state = LoadState.Failed("البرنامج على الكمبيوتر مش بيرجّع الأيام القديمة. حدّثه.")
                return
            }
            data = fresh
            state = LoadState.Loaded
            lastGoodAt = Format.nowStamp()
            // حارس المراقبة (السيرفر 1.1.29+): لو الكمبيوتر مش بيعرفه، بنسكت
            try {
                guard = api.watchHealth()
            } catch (e: Exception) {
                guard = null
            }
            // المحدد بيتصفّى من اللي مش موجود خلاص
            val numbers = fresh.invoices.map { it.number }.toSet()
            selected = selected.intersect(numbers)
            if (day.isEmpty()) rememberToday(fresh)
        } catch (e: Exception) {
            state = LoadState.Failed(messageFor(e))
        }
    }

    /** يبدّل اليوم ويعيد التحميل (فاضي = النهاردة) */
    suspend fun open(newDay: String, api: ApiClient, messageFor: (Throwable) -> String) {
        // نفس اليوم اللي معروض: بنعيد التحميل بس لو آخر محاولة فشلت
        if (day == newDay && state !is LoadState.Failed) return
        day = newDay
        data = null
        selected = emptySet()
        company = ""
        printError = null
        state = LoadState.Loading
        load(api, messageFor = messageFor)
    }

    /** قايمة الأيام اللي فيها فواتير، الأحدث الأول. */
    suspend fun loadDays(api: ApiClient) {
        try {
            val list = api.days()
            val clean = list.filter { it.date.isNotEmpty() }
            if (clean.isNotEmpty()) {
                days = clean.sortedByDescending { it.date }
                return
            }
        } catch (e: Exception) {
            // منكمل بالتاريخ من السجل تحت
        }
        val items = try {
            api.history(limit = 400)
        } catch (e: Exception) {
            return
        }
        val rows = LinkedHashMap<String, DaySummary>()
        for (item in items) {
            val key = dayKey(item)
            if (key.isEmpty()) continue
            val old = rows[key]
            if (old == null) {
                rows[key] = DaySummary(
                    date = key,
                    count = 1,
                    total = item.total,
                    printed = if (item.printed) 1 else 0,
                    unprinted = if (item.printed) 0 else 1,
                    authoritative = false
                )
            } else {
                rows[key] = old.copy(
                    count = old.count + 1,
                    total = old.total + item.total,
                    printed = old.printed + if (item.printed) 1 else 0,
                    unprinted = old.unprinted + if (item.printed) 0 else 1
                )
            }
        }
        val current = data
        if (current != null && current.date.isNotEmpty() && !rows.containsKey(current.date)) {
            rows[current.date] = DaySummary(current.date, current.count, current.total, 0, 0, false)
        }
        days = rows.values.sortedByDescending { it.date }
    }

    private fun rememberToday(fresh: TodayData) {
        if (fresh.date.isEmpty()) return
        val list = days.toMutableList()
        val index = list.indexOfFirst { it.date == fresh.date }
        val summary = DaySummary(
            date = fresh.date,
            count = fresh.count,
            total = fresh.total,
            printed = fresh.printedCount,
            unprinted = fresh.waitingCount,
            authoritative = false
        )
        if (index >= 0) list[index] = summary else list.add(0, summary)
        days = list
    }

    // MARK: - التحديد والطباعة

    val visibleInvoices: List<TodayInvoice>
        get() {
            val all = data?.invoices ?: return emptyList()
            if (company.isEmpty()) return all
            return all.filter { it.company == company }
        }

    /**
     * اللي «تحديد الكل» بياخده: اللي لسه ماتطبعش بس.
     * المطبوع والمحتجز والملغي مش بيتحددوا مع الكل، لكن المطبوع ليه علبة اختيار عادي
     * عشان لو حب يحدده بإيده ويطبعه تاني (زي الكمبيوتر في 1.0.76).
     */
    val unprintedVisible: List<TodayInvoice>
        get() = visibleInvoices.filter { !it.printed && !it.held && !it.cancelled }

    val heldCount: Int get() = visibleInvoices.count { it.held }
    val unprintedVisibleCount: Int get() = unprintedVisible.size

    /** كل اللي ممكن يتحدد مع الكل متحدد فعلاً */
    val allSelectableSelected: Boolean
        get() = unprintedVisible.isNotEmpty() && unprintedVisible.all { selected.contains(it.number) }

    val selectedCount: Int get() = visibleInvoices.count { selected.contains(it.number) }
    val selectedTotal: Double get() = visibleInvoices.filter { selected.contains(it.number) }.sumOf { it.total }

    /** كام واحدة من المحدد ده كانت مطبوعة قبل كده (اتحددت بالإيد) */
    val selectedPrintedCount: Int get() = visibleInvoices.count { selected.contains(it.number) && it.printed }

    fun toggle(number: Int) {
        val invoice = visibleInvoices.firstOrNull { it.number == number } ?: return
        if (invoice.held || invoice.cancelled) return
        selected = if (selected.contains(number)) selected - number else selected + number
    }

    /** تحديد الكل = غير المطبوعة بس. الإلغاء بيمسح كل المحدد (حتى اللي اتحدد بالإيد). */
    fun setAllVisible(on: Boolean) {
        val current = selected.toMutableSet()
        if (on) {
            unprintedVisible.forEach { current.add(it.number) }
        } else {
            visibleInvoices.forEach { current.remove(it.number) }
        }
        selected = current
    }

    fun selectUnprinted() {
        val current = selected.toMutableSet()
        unprintedVisible.forEach { current.add(it.number) }
        selected = current
    }

    fun numbersToPrint(): List<Int> =
        visibleInvoices.filter { selected.contains(it.number) }.map { it.number }.sorted()

    /** جرّب تاني على ملف/فاتورة فشلت في التحويل (auto أو fly) */
    suspend fun retryProblem(api: ApiClient, spec: RetrySpec, messageFor: (Throwable) -> String) {
        if (retrying) return
        if (!spec.usable) {
            retryNote = "الكمبيوتر مابعتش تفاصيل الملف المطلوب، افتحه من الكمبيوتر وجرّب."
            return
        }
        retrying = true
        retryNote = null
        try {
            val message = api.retryFailed(spec)
            retryNote = if (message.isEmpty()) "اتطلب التحويل تاني." else message
            load(api, quiet = true, messageFor = messageFor)
        } catch (e: Exception) {
            retryNote = messageFor(e)
        }
        retrying = false
    }

    suspend fun printSelected(api: ApiClient, messageFor: (Throwable) -> String, confirm: Boolean = false) {
        val numbers = numbersToPrint()
        if (numbers.isEmpty() || printing) return
        printing = true
        printError = null
        reviewGate = null
        val asked = size
        var printedOK = false
        try {
            val outcome = api.printInvoices(numbers, asked, confirm = confirm)
            // الشاشة بتعرض المقاس اللي اتطلب (requested)؛ لو السيرفر مابعتوش بنحط اللي طلبناه
            result = if (outcome.requested.isEmpty()) outcome.copy(requested = asked) else outcome
            printedOK = true
        } catch (e: ApiException) {
            if (e.code == "review_confirm") {
                // الكمبيوتر عايز تأكيد قبل الطباعة: بنعرض الأسباب ونستنى موافقته
                reviewGate = PrintReviewGate.from(e.payload)
                printing = false
                return
            }
            if (e.code == "invoice_held") {
                val payload = e.payload
                val partial = payload?.let { PrintResult.from(it) }
                if (partial != null && (partial.printed > 0 || partial.numbers.isNotEmpty())) {
                    result = if (partial.requested.isEmpty()) partial.copy(requested = asked) else partial
                } else {
                    val held = partial?.held ?: emptyList()
                    printError = if (held.isEmpty()) {
                        "فيه فواتير محتجزة مش هتتطبع. افتحها وعدّل السطر المشفّر الأول."
                    } else {
                        "مش هتتطبع، محتجزة: " + held.joinToString(" · ") { "#$it" }
                    }
                }
            } else if (e.timedOut) {
                printError = "الطباعة واخدة وقت والكمبيوتر ماردّش. الورق ممكن يكون طلع فعلاً، بص على الطابعة قبل ما تطبع تاني."
            } else {
                printError = if (e.message.isEmpty()) "الطباعة فشلت" else e.message
            }
        } catch (e: Exception) {
            printError = "الطباعة فشلت. جرّب تاني."
        }
        // بنعيد التحميل بعد المحاولة، نجحت أو فشلت، عشان الحالة ماتفضلش قديمة
        load(api, quiet = true, messageFor = messageFor)
        if (printedOK) selected = emptySet()
        printing = false
    }

    companion object {
        /** تاريخ السجل: يا «YYYY-MM-DD» جاهز، يا أول ١٠ حروف من الوقت */
        fun dayKey(item: HistoryItem): String {
            val date = item.date.trim()
            if (date.length == 10 && date.split("-").size == 3) return date
            val stamp = item.time.trim()
            return if (stamp.length >= 10) stamp.substring(0, 10) else ""
        }
    }
}
