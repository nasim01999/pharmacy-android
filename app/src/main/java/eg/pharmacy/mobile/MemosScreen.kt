package eg.pharmacy.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun MemosScreen(
    session: SessionViewModel,
    invoices: InvoicesViewModel,
    today: TodayViewModel,
    items: ItemsViewModel,
    onOpenTicket: (Int) -> Unit,
    onOpenInvoice: (Int) -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val context = LocalContext.current

    var search by remember { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }

    var selecting by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var batchSize by remember { mutableStateOf(session.batchSize) }
    var showSizeMenu by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    var batchError by remember { mutableStateOf<String?>(null) }
    var outcome by remember { mutableStateOf<BatchOutcome?>(null) }
    var showDays by remember { mutableStateOf(false) }
    /** بوابة «راجع قبل الطباعة» على التحويل الجماعي */
    var printGate by remember { mutableStateOf<PrintReviewGate?>(null) }
    var pendingIds by remember { mutableStateOf<List<Int>>(emptyList()) }
    var pendingDup by remember { mutableStateOf(false) }

    fun load(quiet: Boolean) {
        val api = session.api ?: return
        scope.launch {
            if (quiet) refreshing = true
            // العملاء والأيام والمذكرات مع بعض، والقايمة بتظهر أول ما المذكرات توصل
            invoices.loadMemosTab(api, quiet)
            session.probe()
            refreshing = false
        }
    }

    LaunchedEffect(Unit) {
        if (invoices.listState == LoadState.Idle) {
            // التلاتة مع بعض: القايمة ماتستناش الأيام والعملاء
            load(false)
        }
    }

    // بحث بعد ما المستخدم يبطّل كتابة (زي نسخة الآيفون)
    LaunchedEffect(search) {
        if (search == invoices.query) return@LaunchedEffect
        delay(420)
        invoices.query = search
        load(true)
    }

    fun runBatch(
        confirmDuplicates: Boolean = false,
        onlyIds: List<Int>? = null,
        confirmPrint: Boolean = false
    ) {
        val api = session.api ?: return
        val ids = onlyIds ?: picked.sorted()
        if (running || ids.isEmpty()) return
        if (ids.size > 50) {
            batchError = "أقصى عدد في المرة الواحدة 50 مذكرة. قلّل التحديد وجرّب تاني."
            return
        }
        scope.launch {
            running = true
            batchError = null
            try {
                val result = api.batchConvert(
                    ids,
                    doPrint = true,
                    size = batchSize,
                    confirmDuplicate = confirmDuplicates,
                    confirmPrint = confirmPrint
                )
                running = false
                outcome = result
                selecting = false
                picked = emptySet()
                haptics.success()
                invoices.loadMemos(api, quiet = true)
                invoices.loadAccounts(api)
                invoices.loadMemoDays(api)
                today.load(api, quiet = true) { e -> session.message(e) }
                // بعد التحويل الجماعي الأسعار و«آخر استخدام» بيتغيّروا على الكمبيوتر
                items.load(api, force = true)
            } catch (e: Exception) {
                if ((e as? ApiException)?.code == "review_confirm") {
                    // الكمبيوتر عايز تأكيد قبل الطباعة: بنعرض الأسباب ونسأله
                    running = false
                    printGate = PrintReviewGate.from((e as ApiException).payload)
                    pendingIds = ids
                    pendingDup = confirmDuplicates
                    return@launch
                }
                running = false
                haptics.error()
                val text = session.message(e)
                batchError = "$text راجع علامات «تم الطباعة» / «اتعملت» على المذكرات قبل ما تجرّب تاني."
                // بنعيد تحميل المذكرات واليوم عشان نعرف إيه اللي اتعمل فعلاً وإيه اللي لأ
                invoices.loadMemos(api, quiet = true)
                invoices.loadAccounts(api)
                today.load(api, quiet = true) { err -> session.message(err) }
            }
        }
    }

    printGate?.let { gate ->
        PrintReviewAlert(
            gate = gate,
            onConfirm = {
                printGate = null
                val ids = pendingIds
                pendingIds = emptyList()
                runBatch(confirmDuplicates = pendingDup, onlyIds = ids, confirmPrint = true)
            },
            onDismiss = {
                printGate = null
                pendingIds = emptyList()
            }
        )
    }

    Column(Modifier.fillMaxSize().background(Ph.bg)) {
        ScreenHeader(
            title = "فواتير Fly",
            subtitle = session.pharmacy,
            leading = { HeaderIcon(Icons.Filled.Settings, onClick = { showSettings = true }) },
            trailing = {
                if (invoices.memos.isNotEmpty()) {
                    Text(
                        if (selecting) "إلغاء" else "تحديد",
                        style = txt(14f, FontWeight.Bold, Ph.accent),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                haptics.tap()
                                selecting = !selecting
                                if (!selecting) picked = emptySet()
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
                ConnectionDot(session) { load(true) }
                HeaderIcon(Icons.Filled.Refresh, size = 20) { load(true) }
            }
        )

        Box(Modifier.weight(1f)) {
            RefreshBox(refreshing = refreshing, onRefresh = { load(true) }) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 26.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        MemosDayBar(
                            invoices = invoices,
                            onOpenDays = {
                                scope.launch {
                                    session.api?.let { invoices.loadMemoDays(it) }
                                    showDays = true
                                }
                            },
                            onToday = {
                                invoices.backToToday()
                                picked = emptySet()
                                load(true)
                            }
                        )
                    }
                    item { SearchBar(search) { search = it } }
                    item {
                        AllSalesToggle(invoices.allSales) { on ->
                            haptics.tap()
                            invoices.allSales = on
                            load(true)
                        }
                    }
                    val converted = invoices.memos.filter { !it.printed && it.invoiceNumber > 0 }
                    if (selecting && picked.isNotEmpty()) {
                        val risky = converted.filter { picked.contains(it.id) }
                        if (risky.isNotEmpty()) {
                            item {
                                Banner(
                                    BannerKind.WARN,
                                    "منهم ${risky.size} مذكرة معمول لها فاتورة قبل كده: " +
                                        risky.take(4).joinToString(" · ") { "#${it.invoiceNumber}" } +
                                        ". لو حوّلتهم تاني هتتعمل فاتورة جديدة."
                                )
                            }
                        }
                    }
                    if (invoices.memos.isNotEmpty()) {
                        item {
                            Text(
                                if (invoices.isTodayMemos)
                                    "${invoices.memos.size} مذكرة النهاردة"
                                else
                                    "${invoices.memos.size} مذكرة في ${invoices.memoDayLabel}",
                                style = txt(11f, FontWeight.SemiBold, Ph.muted)
                            )
                        }
                    }
                    if (invoices.accounts.isNotEmpty()) {
                        item { AccountChips(invoices) { load(true) } }
                    }
                    batchError?.let { text -> item { Banner(BannerKind.BAD, text) } }

                    when (val state = invoices.listState) {
                        is LoadState.Failed -> item {
                            Column {
                                if (invoices.memos.isEmpty()) {
                                    Banner(BannerKind.BAD, state.message)
                                    Spacer(Modifier.height(10.dp))
                                    SoftButton(text = "جرّب تاني") { load(false) }
                                } else {
                                    Banner(BannerKind.WARN, state.message)
                                }
                            }
                        }
                        else -> {
                            if (invoices.memos.isEmpty()) {
                                if (state == LoadState.Loaded) {
                                    item {
                                        EmptyCard(
                                            title = when {
                                                invoices.query.isNotEmpty() -> "مفيش فاتورة مذكرتها فيها «${invoices.query}»"
                                                invoices.isTodayMemos -> "مفيش فواتير عليها ملاحظات النهاردة"
                                                else -> "مفيش مذكرات في ${invoices.memoDayLabel}"
                                            }
                                        )
                                    }
                                } else {
                                    items(3) { SkeletonCard() }
                                }
                            } else {
                                items(invoices.memos, key = { it.id }) { memo ->
                                    if (selecting) {
                                        Row(
                                            modifier = Modifier.clickable {
                                                haptics.tap()
                                                picked = if (picked.contains(memo.id)) picked - memo.id else picked + memo.id
                                            },
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Box(Modifier.padding(top = 13.dp)) { CheckBox(picked.contains(memo.id)) }
                                            Spacer(Modifier.width(9.dp))
                                            Box(Modifier.weight(1f)) { MemoCard(memo) }
                                        }
                                    } else {
                                        Box(Modifier.clickable { onOpenTicket(memo.id) }) { MemoCard(memo) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (selecting) {
            Column(Modifier.fillMaxWidth().background(Ph.bg)) {
                DividerLine()
                Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("المحدد: ${picked.size}", style = txt(12.5f, FontWeight.Bold, Ph.ink))
                        Spacer(Modifier.width(10.dp))
                        val allPicked = invoices.memos.isNotEmpty() && invoices.memos.all { picked.contains(it.id) }
                        Text(
                            if (allPicked) "إلغاء التحديد" else "تحديد الكل (${invoices.memos.size})",
                            style = txt(12f, FontWeight.Bold, Ph.accent),
                            modifier = Modifier.clickable {
                                picked = if (allPicked) emptySet() else invoices.memos.map { it.id }.toSet()
                            }
                        )
                        Spacer(Modifier.weight(1f))
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .background(Ph.soft)
                                .clickable { showSizeMenu = true }
                                .padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(PhIcons.docOnDoc, contentDescription = null, tint = Ph.ink, modifier = Modifier.size(12.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(paperLabel(batchSize), style = txt(12f, FontWeight.Bold, Ph.ink))
                            Spacer(Modifier.width(2.dp))
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = Ph.ink, modifier = Modifier.size(14.dp))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    PrimaryButton(
                        text = if (running) "بحوّل وبطبع..." else "حوّل واطبع (${picked.size})",
                        enabled = picked.isNotEmpty() && !running,
                        loading = running,
                        icon = PhIcons.printer,
                        onClick = { runBatch() }
                    )
                }
            }
        }
    }

    if (showSettings) SettingsSheet(session) { showSettings = false }

    if (showSizeMenu) {
        MenuSheet(
            title = "مقاس الورق",
            items = listOf("A5_ON_A4", "A4", "A5").map { size ->
                MenuSheetItem(id = size, title = paperLabel(size), icon = PhIcons.docOnDoc, isOn = size == batchSize)
            },
            onPick = { pickedSize ->
                batchSize = pickedSize
                session.saveBatchSize(pickedSize)
                showSizeMenu = false
            },
            onDismiss = { showSizeMenu = false }
        )
    }

    if (showDays) {
        DaysSheet(
            days = invoices.memoDays,
            selected = invoices.memoDay,
            todayDate = invoices.serverToday,
            onPick = { day ->
                showDays = false
                invoices.openMemoDay(day)
                picked = emptySet()
                load(true)
            },
            onDismiss = { showDays = false }
        )
    }

    outcome?.let { result ->
        BatchResultSheet(
            outcome = result,
            onOpen = { number ->
                outcome = null
                selecting = false
                picked = emptySet()
                onOpenInvoice(number)
            },
            onConfirmDuplicates = { ids ->
                outcome = null
                runBatch(confirmDuplicates = true, onlyIds = ids)
            },
            onDismiss = { outcome = null }
        )
    }
}

@Composable
private fun SearchBar(value: String, onChange: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Ph.card)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.Search, contentDescription = null, tint = Ph.muted, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text("دوّر في نص الملاحظة", style = txt(14.5f, FontWeight.Normal, Ph.muted.copy(alpha = 0.65f)))
            }
            BasicTextField(
                value = value,
                onValueChange = onChange,
                textStyle = txt(14.5f, FontWeight.Normal),
                singleLine = true,
                cursorBrush = SolidColor(Ph.accent),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (value.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clickable { onChange("") },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Clear, contentDescription = null, tint = Ph.muted, modifier = Modifier.size(17.dp))
            }
        }
    }
}

@Composable
private fun AccountChips(invoices: InvoicesViewModel, onChanged: () -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        item {
            AccountChip("الكل", null, invoices.company.isEmpty()) {
                invoices.company = ""
                onChanged()
            }
        }
        items(invoices.accounts, key = { it.name }) { account ->
            AccountChip(account.name, account.count, invoices.company == account.name) {
                invoices.company = if (invoices.company == account.name) "" else account.name
                onChanged()
            }
        }
    }
}

@Composable
private fun AccountChip(title: String, count: Int?, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) Ph.accent else Ph.card)
            .clickable { onClick() }
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            style = txt(12.5f, FontWeight.Bold, if (selected) androidx.compose.ui.graphics.Color.White else Ph.ink),
            maxLines = 1
        )
        if (count != null) {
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
}

@Composable
private fun MemoCard(memo: Memo) {
    Card {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NumberBadge("#${memo.id}")
                Spacer(Modifier.width(8.dp))
                Text(Format.shortTime(memo.time), style = txt(11.5f, FontWeight.SemiBold, Ph.muted), maxLines = 1)
                Spacer(Modifier.weight(1f))
                if (memo.printed) {
                    Tag("تم الطباعة", Ph.good, showCheck = true)
                    Spacer(Modifier.width(6.dp))
                } else if (memo.invoiceNumber > 0) {
                    Tag("اتعملت #${memo.invoiceNumber}", Ph.accent)
                    Spacer(Modifier.width(6.dp))
                }
                Text("${Format.money(memo.net)} ج", style = txt(15f, FontWeight.Black, Ph.accent), maxLines = 1)
            }
            if (memo.customer.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(memo.customer, style = txt(14.5f, FontWeight.Bold, Ph.ink), maxLines = 1)
                    if (memo.isReturn) {
                        Spacer(Modifier.width(6.dp))
                        Tag("مرتجع")
                    }
                }
            }
            if (memo.memo.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(memo.memo, style = txt(12.5f, FontWeight.Normal, Ph.muted), maxLines = 2)
            }
        }
    }
}

// MARK: - شريط اليوم في صفحة فواتير Fly

@Composable
private fun MemosDayBar(
    invoices: InvoicesViewModel,
    onOpenDays: () -> Unit,
    onToday: () -> Unit
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(Ph.accent.copy(alpha = 0.10f))
                .clickable { onOpenDays() }
                .padding(horizontal = 11.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.DateRange, contentDescription = null, tint = Ph.accent, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(5.dp))
            Text(invoices.memoDayLabel, style = txt(13f, FontWeight.Bold, Ph.accent), maxLines = 1)
            Spacer(Modifier.width(3.dp))
            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = Ph.accent, modifier = Modifier.size(14.dp))
        }
        Spacer(Modifier.weight(1f))
        if (!invoices.isTodayMemos) {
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


// MARK: - «كل البيعات» / «اللي فيها ملاحظات بس»

@Composable
private fun AllSalesToggle(on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!on) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CheckBox(on)
        Spacer(Modifier.width(7.dp))
        Text(
            if (on) "كل البيعات" else "اللي فيها ملاحظات بس",
            style = txt(12.5f, FontWeight.Bold, Ph.ink)
        )
    }
}
