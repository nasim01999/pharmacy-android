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

    fun printItem(item: HistoryItem) {
        val api = session.api ?: return
        scope.launch {
            busyNumber = item.number
            try {
                val message = api.printInvoice(item.number, today.size)
                noteKind = BannerKind.OK
                note = "فاتورة ${item.number}: $message"
                haptics.success()
                invoices.loadHistory(api, quiet = true)
            } catch (e: Exception) {
                noteKind = BannerKind.BAD
                note = session.message(e)
                haptics.error()
            }
            busyNumber = null
        }
    }

    fun openPdf(item: HistoryItem) {
        val api = session.api ?: return
        scope.launch {
            busyNumber = item.number
            try {
                val bytes = api.pdf(item.number)
                val error = Pdf.open(context, bytes, item.number)
                if (error != null) {
                    noteKind = BannerKind.BAD
                    note = error
                } else {
                    note = null
                }
            } catch (e: Exception) {
                noteKind = BannerKind.BAD
                note = session.message(e)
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
                                SoftButton(text = "جرّب تاني", height = 44) { load(false) }
                            }
                        }
                        else -> {
                            if (invoices.history.isEmpty()) {
                                if (state == LoadState.Loaded) {
                                    item {
                                        EmptyCard(
                                            title = "مفيش فواتير في السجل",
                                            hint = "كل فاتورة بتتعمل من البرنامج أو من الموبايل بتتحفظ هنا."
                                        )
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

    menuItem?.let { item ->
        MenuSheet(
            title = "فاتورة #${item.number}",
            items = listOf(
                MenuSheetItem(id = "print", title = "اطبع على طابعة الصيدلية", icon = PhIcons.printer),
                MenuSheetItem(id = "pdf", title = "عرض الـ PDF", icon = PhIcons.doc)
            ),
            onPick = { picked ->
                menuItem = null
                if (picked == "print") printItem(item) else openPdf(item)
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
