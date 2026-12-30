package eg.pharmacy.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun TodayScreen(
    session: SessionViewModel,
    today: TodayViewModel,
    invoices: InvoicesViewModel,
    onOpenInvoice: (Int) -> Unit,
    onOpenReview: () -> Unit,
    onOpenFailures: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val context = LocalContext.current
    var showSettings by remember { mutableStateOf(false) }
    var showDays by remember { mutableStateOf(false) }
    var showSizeMenu by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }

    val messageFor: (Throwable) -> String = { e ->
        val generic = if (today.isToday) "مش قادر أجيب فواتير النهاردة" else "مش قادر أجيب فواتير اليوم ده"
        val apiError = e as? ApiException
        when {
            apiError == null -> generic
            // الكود بقى غلط: نرجّعه لشاشة الاتصال
            apiError.isUnauthorized -> session.message(e)
            apiError.code == "not_found" || (apiError.status == 404 && apiError.code.isEmpty()) ->
                "شاشة اليوم محتاجة نسخة أحدث من البرنامج على الكمبيوتر (آخر نسخة ${Format.PC_VERSION})."
            apiError.message.isEmpty() -> generic
            else -> apiError.message
        }
    }

    fun load(quiet: Boolean) {
        val api = session.api ?: return
        scope.launch {
            if (quiet) refreshing = true
            today.load(api, quiet = quiet, messageFor = messageFor)
            today.loadArchived(api)
            session.probe()
            refreshing = false
        }
    }

    LaunchedEffect(Unit) {
        today.size = session.paperSize
        if (today.state == LoadState.Idle) load(false)
    }

    // تحديث تلقائي كل ١٠ ثواني طول ما الشاشة دي هي الظاهرة
    LaunchedEffect(Unit) {
        while (true) {
            delay(10_000)
            val api = session.api ?: continue
            if (today.printing) continue
            today.load(api, quiet = true, messageFor = messageFor)
            session.probe()
        }
    }

    Column(Modifier.fillMaxSize().background(Ph.bg)) {
        ScreenHeader(
            title = "اليوم",
            subtitle = session.pharmacy,
            leading = {
                ConnectionDot(session) { load(true) }
                Spacer(Modifier.width(2.dp))
                HeaderIcon(Icons.Filled.Settings, onClick = { showSettings = true })
                Spacer(Modifier.width(6.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Ph.good.copy(alpha = 0.12f))
                        .clickable { showSettings = true }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(Ph.good))
                    Spacer(Modifier.width(4.dp))
                    Text(appVersionName(context), style = txt(10.5f, FontWeight.Black, Ph.good), maxLines = 1)
                }
            },
            trailing = {
                HeaderIcon(Icons.Filled.Refresh, size = 20) { load(true) }
            }
        )

        Box(Modifier.weight(1f)) {
            RefreshBox(refreshing = refreshing, onRefresh = { load(true) }) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    val printError = today.printError
                    if (!printError.isNullOrEmpty()) {
                        item { Banner(kind = BannerKind.BAD, text = printError) }
                    }
                    val guard = today.guard
                    if (guard != null && guard.noPdfToday) {
                        item {
                            Banner(
                                BannerKind.WARN,
                                if (guard.from.isEmpty())
                                    "المراقبة شغالة بس النهاردة مفيش أي PDF. اتأكد إن الملفات بتنزل في الفولدر."
                                else
                                    "المراقبة شغالة بس مفيش أي PDF من ${guard.from}. اتأكد إن الملفات بتنزل في الفولدر."
                            )
                        }
                    }
                    today.retryNote?.let { note -> item { Banner(BannerKind.INFO, note) } }
                    item { DayBar(today, onOpenDays = { scope.launch { session.api?.let { today.loadDays(it) }; showDays = true } }, onToday = {
                        val api = session.api
                        if (api != null) scope.launch { today.open("", api, messageFor) }
                    }) }

                    val data = today.data
                    if (data != null && today.state is LoadState.Failed) {
                        val failed = today.state as LoadState.Failed
                        item {
                            Column {
                                Banner(
                                    BannerKind.WARN,
                                    "آخر تحديث ناجح: ${Format.clock(today.lastGoodAt)}"
                                )
                                Spacer(Modifier.height(6.dp))
                                Banner(BannerKind.BAD, failed.message)
                                Spacer(Modifier.height(8.dp))
                                SoftButton(text = "جرّب تاني") { load(false) }
                            }
                        }
                    }
                    if (data == null) {
                        val state = today.state
                        if (state is LoadState.Failed) {
                            item {
                                Column {
                                    Banner(kind = BannerKind.BAD, text = state.message)
                                    Spacer(Modifier.height(10.dp))
                                    SoftButton(text = "جرّب تاني") { load(false) }
                                }
                            }
                        } else {
                            item { SkeletonCard(lines = 2) }
                            item { SkeletonCard(lines = 4) }
                            item { SkeletonCard(lines = 3) }
                        }
                    } else {
                        item { SummaryCard(data) }
                        if (today.isToday && data.hasWatch && !data.watch.on) item { WatchCard(data) }
                        val problems = today.visibleProblems(data.problems)
                        if (today.isToday && problems.isNotEmpty()) item {
                            ProblemsCard(
                                problems = problems,
                                onRetry = { spec ->
                                    val api = session.api
                                    if (api != null) scope.launch { today.retryProblem(api, spec, messageFor) }
                                },
                                onDismiss = { problem ->
                                    val api = session.api
                                    if (api != null) scope.launch {
                                        today.dismissProblem(api, problem, messageFor)
                                    }
                                }
                            )
                        }
                        if (today.isToday && data.unknown.isNotEmpty()) item { UnknownCard(data.unknown) }
                        if (today.isToday && data.reviewCount > 0) item { ReviewCard(data.reviewCount, onOpenReview) }
                        if (today.archivedCount > 0) item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenFailures() }
                                    .padding(vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "فشل القراءة (${today.archivedCount})",
                                    style = txt(12f, FontWeight.Bold, Ph.accent)
                                )
                                Spacer(Modifier.weight(1f))
                                Text("افتح", style = txt(11.5f, FontWeight.Bold, Ph.muted))
                            }
                        }

                        if (data.invoices.isEmpty()) {
                            item {
                                EmptyCard(
                                    title = if (today.isToday) "مفيش فواتير اتحوّلت النهاردة" else "مفيش فواتير في اليوم ده"
                                )
                            }
                        } else {
                            if (data.companies.size > 1) item { CompanyChips(today) }
                            item { SelectRow(today, haptics) }
                            items(today.visibleInvoices, key = { it.number }) { invoice ->
                                TodayInvoiceRow(
                                    invoice = invoice,
                                    selected = today.selected.contains(invoice.number),
                                    onToggle = { today.toggle(invoice.number) },
                                    onOpen = { onOpenInvoice(invoice.number) },
                                    onRetry = { spec ->
                                        val api = session.api
                                        if (api != null) scope.launch { today.retryProblem(api, spec, messageFor) }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        val data = today.data
        if (data != null && data.invoices.isNotEmpty()) {
            PrintBar(
                today = today,
                onPickSize = { showSizeMenu = true },
                onPrint = {
                    val api = session.api ?: return@PrintBar
                    haptics.tap()
                    scope.launch {
                        today.printSelected(api, messageFor)
                        if (today.result != null) haptics.success() else if (today.printError != null) haptics.error()
                    }
                },
                onPrintRest = {
                    val api = session.api ?: return@PrintBar
                    haptics.tap()
                    today.selectUnprinted()
                    scope.launch {
                        today.printSelected(api, messageFor)
                        if (today.result != null) haptics.success() else if (today.printError != null) haptics.error()
                    }
                }
            )
        }
    }

    if (showSettings) {
        SettingsSheet(session) { showSettings = false }
    }

    if (showSizeMenu) {
        MenuSheet(
            title = "مقاس الورق",
            items = listOf("A5_ON_A4", "A4", "A5").map { size ->
                MenuSheetItem(id = size, title = paperLabel(size), icon = PhIcons.docOnDoc, isOn = size == today.size)
            },
            onPick = { picked ->
                today.size = picked
                session.savePaperSize(picked)
                showSizeMenu = false
            },
            onDismiss = { showSizeMenu = false }
        )
    }

    today.result?.let { result ->
        PrintResultSheet(result) {
            today.result = null
            today.clearSelection()
        }
    }

    today.reviewGate?.let { gate ->
        PrintReviewAlert(
            gate = gate,
            onConfirm = {
                today.reviewGate = null
                val api = session.api
                if (api != null) scope.launch { today.printSelected(api, messageFor, confirm = true) }
            },
            onDismiss = { today.reviewGate = null }
        )
    }

    if (showDays) {
        DaysSheet(
            days = today.days,
            selected = today.day,
            todayDate = today.data?.date ?: "",
            onPick = { picked ->
                showDays = false
                val api = session.api ?: return@DaysSheet
                scope.launch { today.open(picked, api, messageFor) }
            },
            onDismiss = { showDays = false }
        )
    }
}

fun paperLabel(size: String): String = when (size) {
    "A4" -> "A4"
    "A5" -> "A5"
    "A5_ON_A4" -> "A5 على A4"
    else -> size
}

// MARK: - شريط اليوم

@Composable
private fun DayBar(today: TodayViewModel, onOpenDays: () -> Unit, onToday: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(Ph.accent.copy(alpha = 0.10f))
                .clickable { onOpenDays() }
                .padding(horizontal = 11.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(PhIcons.sun, contentDescription = null, tint = Ph.accent, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(5.dp))
            Text(today.dayLabel, style = txt(13f, FontWeight.Bold, Ph.accent), maxLines = 1)
            Spacer(Modifier.width(3.dp))
            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = Ph.accent, modifier = Modifier.size(14.dp))
        }
        Spacer(Modifier.weight(1f))
        if (!today.isToday) {
            Text(
                "النهاردة",
                style = txt(12f, FontWeight.Bold, Ph.ink),
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(Ph.soft)
                    .clickable { onToday() }
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            )
        }
    }
}

// MARK: - كارت الملخص

@Composable
private fun SummaryCard(data: TodayData) {
    Card {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(PhIcons.sun, contentDescription = null, tint = Ph.warn, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(7.dp))
                Text(dayText(data.date), style = txt(13f, FontWeight.Bold, Ph.ink), maxLines = 1)
                Spacer(Modifier.weight(1f))
                if (data.watch.on && data.watch.mode.isNotEmpty()) {
                    Text(
                        if (data.watch.isSilent) "صامت" else "عادي",
                        style = txt(10f, FontWeight.Black, if (data.watch.isSilent) Ph.good else Ph.muted),
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background((if (data.watch.isSilent) Ph.good else Ph.muted).copy(alpha = 0.12f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                if (data.autoCount > 0 || data.manualCount > 0) {
                    Spacer(Modifier.width(6.dp))
                    Text("تلقائي ${data.autoCount} · يدوي ${data.manualCount}", style = txt(10.5f, FontWeight.SemiBold, Ph.muted), maxLines = 1)
                }
            }
            Spacer(Modifier.height(12.dp))
            Metric("${data.count}", "فاتورة اتحوّلت")
            if (data.heldCount > 0) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(PhIcons.lockOpen, contentDescription = null, tint = Ph.bad, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "${data.heldCount} فاتورة محتجزة محتاجة تعديل قبل الطباعة",
                        style = txt(12f, FontWeight.Bold, Ph.bad)
                    )
                }
            }
            if (data.printer.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(PhIcons.printer, contentDescription = null, tint = Ph.muted, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(data.printer, style = txt(11f, FontWeight.SemiBold, Ph.muted), maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun Metric(value: String, title: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(value, style = txt(22f, FontWeight.Black, Ph.accent), maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(title, style = txt(11f, FontWeight.SemiBold, Ph.muted))
    }
}

private fun dayText(raw: String): String {
    val parts = raw.split("-")
    return if (parts.size == 3) "${Format.dayLabel(raw)} · ${parts[2]}/${parts[1]}/${parts[0]}"
    else if (raw.isEmpty()) "النهاردة" else raw
}

// MARK: - كروت التنبيه

@Composable
private fun WatchCard(data: TodayData) {
    Card {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Warning, contentDescription = null, tint = Ph.bad, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("مراقبة المجلد متوقفة", style = txt(14f, FontWeight.Black, Ph.bad))
            }
            if (data.watch.folder.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(data.watch.folder, style = txt(11f, FontWeight.Normal, Ph.muted), maxLines = 2)
            }
            if (data.watch.lastScan.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text("آخر فحص: ${data.watch.lastScan}", style = txt(11f, FontWeight.Normal, Ph.muted))
            }
        }
    }
}

@Composable
private fun ProblemsCard(
    problems: List<TodayProblem>,
    onRetry: (RetrySpec) -> Unit,
    onDismiss: (TodayProblem) -> Unit
) {
    Card {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Warning, contentDescription = null, tint = Ph.warn, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("ملفات ماتحوّلتش (${problems.size})", style = txt(13.5f, FontWeight.Black, Ph.warn))
            }
            Spacer(Modifier.height(8.dp))
            problems.forEach { problem ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Ph.warnBG)
                        .padding(9.dp)
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        Text(
                            problem.file,
                            style = txt(12.5f, FontWeight.Bold, Ph.ink),
                            maxLines = 2,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onDismiss(problem) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "شيل",
                                tint = Ph.muted,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    if (problem.company.isNotEmpty()) {
                        Text(problem.company, style = txt(11f, FontWeight.Normal, Ph.muted))
                    }
                    if (problem.reason.isNotEmpty()) {
                        Text(problem.reason, style = txt(11.5f, FontWeight.SemiBold, Ph.bad))
                    }
                    if (problem.time.isNotEmpty()) {
                        Text(Format.shortTime(problem.time), style = txt(10.5f, FontWeight.Normal, Ph.muted))
                    }
                    if (problem.canRetry && problem.retry.usable) {
                        Spacer(Modifier.height(6.dp))
                        RetryChip { onRetry(problem.retry) }
                    }
                }
            }
        }
    }
}

@Composable
private fun UnknownCard(files: List<TodayUnknown>) {
    Card {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(PhIcons.doc, contentDescription = null, tint = Ph.muted, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("ملفات مش معروفة (${files.size})", style = txt(13.5f, FontWeight.Black, Ph.ink))
            }
            Spacer(Modifier.height(6.dp))
            files.forEach { file ->
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(file.file, style = txt(12f, FontWeight.SemiBold, Ph.ink), maxLines = 2, modifier = Modifier.weight(1f))
                    if (file.time.isNotEmpty()) {
                        Spacer(Modifier.width(4.dp))
                        Text(Format.shortTime(file.time), style = txt(10.5f, FontWeight.Normal, Ph.muted))
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewCard(count: Int, onOpen: () -> Unit) {
    Card {
        Row(
            modifier = Modifier.fillMaxWidth().clickable { onOpen() },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = Ph.warn, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(9.dp))
            Text("$count فاتورة محتاجة مراجعة", style = txt(13.5f, FontWeight.Black, Ph.warn), modifier = Modifier.weight(1f))
            Text("راجع", style = txt(12f, FontWeight.Bold, Ph.accent))
        }
    }
}

// MARK: - زراير الشركات

@Composable
private fun CompanyChips(today: TodayViewModel) {
    val data = today.data ?: return
    LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        item {
            CompanyChip("الكل", data.count, today.company.isEmpty()) { today.company = "" }
        }
        items(data.companies, key = { it.name }) { company ->
            CompanyChip(company.name, company.count, today.company == company.name) {
                today.company = if (today.company == company.name) "" else company.name
            }
        }
    }
}

@Composable
private fun CompanyChip(title: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) Ph.accent else Ph.card)
            .clickable { onClick() }
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = txt(12.5f, FontWeight.Bold, if (selected) androidx.compose.ui.graphics.Color.White else Ph.ink), maxLines = 1)
        Spacer(Modifier.width(5.dp))
        Text(
            "$count",
            style = txt(10.5f, FontWeight.Black, if (selected) androidx.compose.ui.graphics.Color.White else Ph.ink),
            modifier = Modifier
                .clip(RoundedCornerShape(5.dp))
                .background((if (selected) androidx.compose.ui.graphics.Color.White else Ph.muted).copy(alpha = 0.22f))
                .padding(horizontal = 5.dp, vertical = 1.dp)
        )
    }
}

// MARK: - سطر التحديد

@Composable
private fun SelectRow(today: TodayViewModel, haptics: Haptics) {
    val selectable = today.unprintedVisibleCount
    val title = when {
        selectable == 0 -> "كله مطبوع"
        today.allSelectableSelected -> "إلغاء التحديد"
        else -> "تحديد غير المطبوعة ($selectable)"
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.clickable(enabled = selectable > 0) {
                haptics.tap()
                if (today.allSelectableSelected) today.setAllVisible(false) else today.selectUnprinted()
            },
            verticalAlignment = Alignment.CenterVertically
        ) {
            CheckBox(today.allSelectableSelected)
            Spacer(Modifier.width(7.dp))
            Text(title, style = txt(12.5f, FontWeight.Bold, Ph.ink))
        }
        Spacer(Modifier.weight(1f))
        Text("المحدد: ${today.selectedCount}", style = txt(12f, FontWeight.SemiBold, Ph.muted))
    }
}

// MARK: - صف فاتورة

@Composable
private fun TodayInvoiceRow(
    invoice: TodayInvoice,
    selected: Boolean,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
    onRetry: (RetrySpec) -> Unit
) {
    Card(
        padding = 12,
        background = if (invoice.uncoded) Ph.alertBG else Ph.card,
        borderColor = if (invoice.uncoded) Ph.alert.copy(alpha = 0.55f) else Ph.line
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                modifier = Modifier
                    .clickable(enabled = !invoice.held && !invoice.cancelled) { onToggle() }
                    .padding(top = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                if (invoice.held || invoice.cancelled) {
                    Box(Modifier.size(23.dp).clip(RoundedCornerShape(7.dp)).background(Ph.line.copy(alpha = 0.5f)))
                } else {
                    CheckBox(selected)
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f).clickable { onOpen() }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NumberBadge("#${invoice.number}")
                    if (invoice.time.isNotEmpty()) {
                        Spacer(Modifier.width(7.dp))
                        Text(Format.shortTime(invoice.time), style = txt(11f, FontWeight.SemiBold, Ph.muted), maxLines = 1)
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        "${Format.money(invoice.total)} ج",
                        style = txt(14f, FontWeight.Black, if (invoice.printed) Ph.muted else Ph.accent),
                        maxLines = 1
                    )
                }
                Spacer(Modifier.height(5.dp))
                Text(
                    if (invoice.patient.isEmpty()) "بدون اسم" else invoice.patient,
                    style = txt(14f, FontWeight.Bold, if (invoice.patient.isEmpty() || invoice.printed) Ph.muted else Ph.ink),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
                val tags = invoiceTags(invoice)
                if (tags.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    InvoiceTags(tags)
                }
                if (invoice.companyLine.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(invoice.companyLine, style = txt(11.5f, FontWeight.SemiBold, Ph.muted), maxLines = 1)
                }
                if (invoice.canRetry && invoice.retry.usable) {
                    Spacer(Modifier.height(6.dp))
                    RetryChip { onRetry(invoice.retry) }
                }
            }
        }
    }
}

// MARK: - شريط الطباعة

@Composable
private fun PrintBar(
    today: TodayViewModel,
    onPickSize: () -> Unit,
    onPrint: () -> Unit,
    onPrintRest: () -> Unit
) {
    Column(Modifier.fillMaxWidth().background(Ph.bg)) {
        DividerLine()
        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("المحدد: ${today.selectedCount}", style = txt(12.5f, FontWeight.Bold, Ph.ink))
                if (today.selectedCount > 0) {
                    Text(" · ${Format.money(today.selectedTotal)} ج", style = txt(12.5f, FontWeight.Bold, Ph.accent))
                }
                Spacer(Modifier.weight(1f))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(Ph.soft)
                        .clickable { onPickSize() }
                        .padding(horizontal = 9.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(PhIcons.docOnDoc, contentDescription = null, tint = Ph.ink, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(paperLabel(today.size), style = txt(12f, FontWeight.Bold, Ph.ink), maxLines = 1)
                    Spacer(Modifier.width(2.dp))
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = Ph.ink, modifier = Modifier.size(14.dp))
                }
            }
            if (today.selectedPrintedCount > 0) {
                Spacer(Modifier.height(5.dp))
                Text(
                    "منهم ${today.selectedPrintedCount} مطبوعين قبل كده — هيطبعوا تاني",
                    style = txt(11f, FontWeight.Bold, Ph.warn),
                    maxLines = 2
                )
            }
            Spacer(Modifier.height(8.dp))
            Row {
                Box(Modifier.weight(1f)) {
                    PrimaryButton(
                        text = when {
                            today.printing -> "ببعت للطابعة..."
                            today.selectedCount == 0 -> "اطبع المحدد"
                            else -> "اطبع المحدد (${today.selectedCount})"
                        },
                        enabled = today.selectedCount > 0 && !today.printing,
                        loading = today.printing,
                        icon = PhIcons.printer,
                        onClick = onPrint
                    )
                }
                if (today.unprintedVisibleCount > 0) {
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) {
                        SoftButton(
                            text = "اطبع اللي لسه (${today.unprintedVisibleCount})",
                            enabled = !today.printing,
                            icon = PhIcons.printer,
                            onClick = onPrintRest
                        )
                    }
                }
            }
        }
    }
}

// MARK: - شيت نتيجة الطباعة

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrintResultSheet(result: PrintResult, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = Ph.bg) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp)
                .padding(bottom = 24.dp)
        ) {
            Card(padding = 18) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(60.dp)
                            .clip(CircleShape)
                            .background(if (result.printed > 0) Ph.goodBG else Ph.badBG),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            PhIcons.printer,
                            contentDescription = null,
                            tint = if (result.printed > 0) Ph.good else Ph.bad,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Spacer(Modifier.height(9.dp))
                    Text(
                        if (result.printed > 0) "اتبعتت للطابعة" else "مفيش حاجة اتبعتت",
                        style = txt(16f, FontWeight.Black, Ph.ink)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${result.printed} فاتورة" + (if (result.sheets > 0) " · ${result.sheets} ورقة" else ""),
                        style = txt(13f, FontWeight.SemiBold, Ph.muted)
                    )
                    if (result.sizeLabel.isNotEmpty()) {
                        Text("المقاس: ${result.sizeLabel}", style = txt(12f, FontWeight.Normal, Ph.muted))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            if (result.missing.isNotEmpty()) {
                Banner(BannerKind.BAD, "مش موجودة على الكمبيوتر: ${numbersText(result.missing)}")
                Spacer(Modifier.height(8.dp))
            }
            if (result.held.isNotEmpty()) {
                Banner(BannerKind.WARN, "محتاجة تعديل (محتجزة) وماتطبعتش: ${numbersText(result.held)}")
                Spacer(Modifier.height(8.dp))
            }
            if (result.review.isNotEmpty()) {
                Banner(BannerKind.WARN, "محتاجة مراجعة قبل الطباعة: ${numbersText(result.review)}")
                Spacer(Modifier.height(8.dp))
            }
            if (result.message.isNotEmpty()) {
                Banner(BannerKind.INFO, result.message)
                Spacer(Modifier.height(8.dp))
            }
            PrimaryButton(text = "تمام") { onDismiss() }
        }
    }
}

private fun numbersText(numbers: List<Int>): String = numbers.joinToString(" · ") { "#$it" }

// MARK: - شيت قايمة الأيام

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DaysSheet(
    days: List<DaySummary>,
    selected: String,
    todayDate: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = Ph.bg) {
        Column(Modifier.fillMaxWidth()) {
            Text("الأيام", style = txt(15f, FontWeight.Bold, Ph.ink), modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp)
                    .padding(bottom = 24.dp)
            ) {
                if (days.isEmpty()) {
                    EmptyCard(title = "مفيش أيام في السجل")
                    Spacer(Modifier.height(8.dp))
                }
                days.forEach { day ->
                    // علامة الصح على اليوم اللي معروض فعلاً، مش على أول يوم في القايمة
                    val picked = if (selected.isEmpty()) day.date == todayDate else day.date == selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Ph.card)
                            .clickable { onPick(day.date) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(day.label, style = txt(14f, FontWeight.Bold, Ph.ink))
                            Text(
                                "${day.count} فاتورة · ${Format.money(day.total)} ج",
                                style = txt(11.5f, FontWeight.SemiBold, Ph.muted)
                            )
                        }
                        if (day.waitingText.isNotEmpty()) {
                            Text(
                                day.waitingText,
                                style = txt(10.5f, FontWeight.Black, Ph.accent),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(Ph.accent.copy(alpha = 0.12f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        if (picked) {
                            Spacer(Modifier.width(6.dp))
                            Text("✓", style = txt(13f, FontWeight.Black, Ph.accent))
                        }
                    }
                }
            }
        }
    }
}

// MARK: - تاجات صف الفاتورة (بتلف على السطر لو المساحة ضيقة)

private data class RowTag(val text: String, val color: Color, val check: Boolean)

private fun invoiceTags(invoice: TodayInvoice): List<RowTag> {
    val tags = ArrayList<RowTag>()
    if (invoice.uncoded) tags.add(RowTag("غير مكود", Ph.alert, false))
    if (invoice.review.isNotEmpty()) tags.add(RowTag("راجع", Ph.warn, false))
    if (invoice.nameGuess) tags.add(RowTag("اسم تقريبي", Ph.warn, false))
    when {
        invoice.cancelled -> tags.add(RowTag("ملغية", Ph.muted, false))
        invoice.uncoded -> {} // العلامة فوق أصلاً: «غير مكود» بدل «محتجز»
        invoice.held -> tags.add(RowTag("محتجز", Ph.bad, false))
        invoice.printed && invoice.changedAfterPrint -> tags.add(RowTag("تم الطباعة · اتعدّلت", Ph.warn, true))
        invoice.printed -> tags.add(RowTag(invoice.printedTag, Ph.good, true))
        else -> {
            if (invoice.editedAt.isNotEmpty()) tags.add(RowTag("اتعدّلت", Ph.warn, false))
            if (invoice.auto) tags.add(RowTag("تلقائي", Ph.accent, false))
        }
    }
    return tags
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InvoiceTags(tags: List<RowTag>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        tags.forEach { Tag(it.text, it.color, showCheck = it.check) }
    }
}
