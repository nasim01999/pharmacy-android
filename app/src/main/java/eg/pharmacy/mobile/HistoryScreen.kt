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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun HistoryScreen(session: SessionViewModel, invoices: InvoicesViewModel, today: TodayViewModel) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val haptics = rememberHaptics()
    var refreshing by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    var noteKind by remember { mutableStateOf(BannerKind.INFO) }
    var busyNumber by remember { mutableStateOf<Int?>(null) }
    var menuItem by remember { mutableStateOf<HistoryItem?>(null) }
    var previewTitle by remember { mutableStateOf("") }
    var previewPdf by remember { mutableStateOf<ByteArray?>(null) }
    /** بوابة «راجع قبل الطباعة» */
    var printGate by remember { mutableStateOf<PrintReviewGate?>(null) }
    var pendingPrint by remember { mutableStateOf<HistoryItem?>(null) }
    var previewError by remember { mutableStateOf<String?>(null) }
    var showPreview by remember { mutableStateOf(false) }

    fun load(quiet: Boolean) {
        val api = session.api ?: return
        scope.launch {
            if (quiet) refreshing = true
            invoices.loadHistory(api, quiet)
            session.probe()
            refreshing = false
        }
    }

    // كل ما التاب يظهر بنحدّث، عشان علامة «تم الطباعة» تبقى صح
    LaunchedEffect(Unit) {
        load(invoices.historyState != LoadState.Idle)
    }

    fun printItem(item: HistoryItem, confirm: Boolean = false) {
        val api = session.api ?: return
        scope.launch {
            busyNumber = item.number
            try {
                val message = api.printInvoice(item.number, today.size, confirm = confirm)
                noteKind = BannerKind.OK
                note = "فاتورة ${item.number}: $message"
                haptics.success()
                invoices.loadHistory(api, quiet = true)
            } catch (e: Exception) {
                if ((e as? ApiException)?.code == "review_confirm") {
                    printGate = PrintReviewGate.from((e as ApiException).payload)
                    pendingPrint = item
                } else {
                    noteKind = BannerKind.BAD
                    note = session.message(e)
                    haptics.error()
                }
            }
            busyNumber = null
        }
    }

    printGate?.let { gate ->
        PrintReviewAlert(
            gate = gate,
            onConfirm = {
                printGate = null
                val item = pendingPrint
                pendingPrint = null
                if (item != null) printItem(item, confirm = true)
            },
            onDismiss = {
                printGate = null
                pendingPrint = null
            }
        )
    }


    fun openPdf(item: HistoryItem) {
        val api = session.api ?: return
        previewTitle = "فاتورة #${item.number}"
        previewPdf = null
        previewError = null
        showPreview = true
        scope.launch {
            busyNumber = item.number
            try {
                previewPdf = api.pdf(item.number)
            } catch (e: Exception) {
                previewError = session.message(e)
            }
            busyNumber = null
        }
    }

    fun openApproval(item: HistoryItem) {
        val api = session.api ?: return
        val approval = item.approval ?: return
        previewTitle = "موافقة #${item.number}"
        previewPdf = null
        previewError = null
        showPreview = true
        scope.launch {
            busyNumber = item.number
            try {
                previewPdf = api.pdfFrom(approval.url)
            } catch (e: Exception) {
                val apiError = e as? ApiException
                if (apiError != null && apiError.status == 404) {
                    previewError = "الموافقة مش موجودة خلاص"
                    noteKind = BannerKind.WARN
                    note = "الموافقة مش موجودة خلاص، والقايمة بتتحدّث."
                    // بنعيد تحميل السجل عشان السطر يختفي من القايمة
                    invoices.loadHistory(api, quiet = true)
                } else {
                    previewError = session.message(e)
                }
            }
            busyNumber = null
        }
    }

    Column(Modifier.fillMaxSize().background(Ph.bg)) {
        ScreenHeader(
            title = "السجل",
            subtitle = session.pharmacy,
            trailing = {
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
                    note?.let { text ->
                        item { Banner(noteKind, text) }
                    }
                    if (invoices.history.isNotEmpty()) {
                        item {
                            Text(
                                "آخر ${InvoicesViewModel.HISTORY_LIMIT} فاتورة · الظاهر ${invoices.history.size}",
                                style = txt(11f, FontWeight.SemiBold, Ph.muted)
                            )
                        }
                    }
                    when (val state = invoices.historyState) {
                        is LoadState.Failed -> item {
                            Column {
                                Banner(BannerKind.BAD, state.message)
                                Spacer(Modifier.height(10.dp))
                                SoftButton(text = "جرّب تاني") { load(false) }
                            }
                        }
                        else -> {
                            if (invoices.history.isEmpty()) {
                                if (state == LoadState.Loaded) {
                                    item {
                                        EmptyCard(title = "مفيش فواتير في السجل")
                                    }
                                } else {
                                    items(3) { SkeletonCard(lines = 2) }
                                }
                            } else {
                                items(invoices.history, key = { it.number }) { item ->
                                    HistoryRow(
                                        item = item,
                                        busy = busyNumber == item.number,
                                        onMenu = {
                                            haptics.tap()
                                            menuItem = item
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPreview) {
        PdfPreviewSheet(
            title = previewTitle,
            pdf = previewPdf,
            error = previewError,
            onDismiss = {
                showPreview = false
                previewPdf = null
                previewError = null
            }
        )
    }

    menuItem?.let { item ->
        MenuSheet(
            title = "فاتورة #${item.number}",
            items = buildList {
                add(MenuSheetItem(id = "print", title = "اطبع على طابعة الصيدلية", icon = PhIcons.printer))
                add(MenuSheetItem(id = "pdf", title = "معاينة فاتورة التحويل", icon = PhIcons.doc))
                val approval = item.approval
                if (approval != null) {
                    add(
                        MenuSheetItem(
                            id = "approval",
                            title = if (approval.hint.isEmpty()) "معاينة الموافقة" else "معاينة الموافقة · ${approval.hint}",
                            icon = PhIcons.doc,
                            tint = if (approval.daysLeft <= 2) Ph.warn else Ph.ink
                        )
                    )
                }
            },
            onPick = { picked ->
                menuItem = null
                when (picked) {
                    "print" -> printItem(item)
                    "approval" -> openApproval(item)
                    else -> openPdf(item)
                }
            },
            onDismiss = { menuItem = null }
        )
    }
}

@Composable
private fun HistoryRow(item: HistoryItem, busy: Boolean, onMenu: () -> Unit) {
    Card(padding = 12) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NumberBadge("#${item.number}")
                    Spacer(Modifier.width(8.dp))
                    Text(item.date, style = txt(11.5f, FontWeight.SemiBold, Ph.muted))
                }
                if (item.patient.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(item.patient, style = txt(14f, FontWeight.Bold, Ph.ink), maxLines = 1)
                }
                Spacer(Modifier.height(4.dp))
                Text(Format.shortTime(item.time), style = txt(11f, FontWeight.Normal, Ph.muted))
            }
            Column(horizontalAlignment = Alignment.End) {
                if (item.printed) Tag("تم الطباعة", Ph.good, showCheck = true)
                Spacer(Modifier.height(6.dp))
                Text("${Format.money(item.total)} ج", style = txt(14.5f, FontWeight.Black, Ph.accent))
                Spacer(Modifier.height(6.dp))
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Ph.accent, strokeWidth = 2.dp)
                } else {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .clickable { onMenu() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.MoreVert, contentDescription = null, tint = Ph.accent, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}
