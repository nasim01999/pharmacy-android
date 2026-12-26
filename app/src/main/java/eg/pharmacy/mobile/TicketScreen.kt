package eg.pharmacy.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun TicketScreen(
    ticketID: Int,
    session: SessionViewModel,
    invoices: InvoicesViewModel,
    onBack: () -> Unit,
    onUseInGeneral: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var detail by remember { mutableStateOf<TicketDetail?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }

    fun load(force: Boolean) {
        val api = session.api ?: return
        scope.launch {
            loading = true
            try {
                detail = invoices.ticket(api, ticketID, force)
                error = null
            } catch (e: Exception) {
                error = session.message(e)
            }
            loading = false
        }
    }

    LaunchedEffect(ticketID) { load(false) }

    Column(Modifier.fillMaxSize().background(Ph.bg)) {
        ScreenHeader(
            title = "الفاتورة",
            subtitle = session.pharmacy,
            leading = { HeaderIcon(Icons.Filled.ArrowBack) { onBack() } }
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp)
                .padding(top = 10.dp, bottom = 20.dp)
        ) {
            error?.let {
                Banner(BannerKind.BAD, it)
                Spacer(Modifier.height(10.dp))
                SoftButton(text = "جرّب تاني", height = 44) { load(true) }
                Spacer(Modifier.height(10.dp))
            }
            val current = detail
            if (loading && current == null) {
                SkeletonCard()
                Spacer(Modifier.height(10.dp))
                SkeletonCard(lines = 4)
            } else if (current != null) {
                TicketHeaderCard(current)
                Spacer(Modifier.height(12.dp))
                TicketLinesCard(current)
                val notes = warnings(current)
                if (notes.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Card {
                        Column {
                            notes.forEach { note ->
                                Row(verticalAlignment = Alignment.Top) {
                                    Icon(Icons.Filled.Warning, contentDescription = null, tint = Ph.warn, modifier = Modifier.size(13.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(note, style = txt(12.5f, FontWeight.SemiBold, Ph.warn))
                                }
                                Spacer(Modifier.height(6.dp))
                            }
                        }
                    }
                }
            }
        }
        if (detail?.rows?.isNotEmpty() == true) {
            Column(Modifier.fillMaxWidth().background(Ph.bg)) {
                DividerLine()
                Box(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    PrimaryButton(text = "استخدم في General", icon = PhIcons.docOnDoc) { onUseInGeneral() }
                }
            }
        }
    }
}

private fun warnings(detail: TicketDetail): List<String> {
    val notes = ArrayList<String>()
    if (detail.rows.isEmpty()) notes.add("الفاتورة دي مفيهاش أصناف تتحمّل على صفحة General")
    if (detail.skipped > 0) notes.add("${detail.skipped} سطر ماتحمّلش (كمية صفر أو سالبة، أو من غير سعر)")
    if (detail.returned) notes.add("فاتورة مرتجع: هتتعمل «مرتجع»")
    if (detail.isTwin) notes.add("حساب مستشفى/تأمين: هتتطبع أصل + صورة واسم الحساب تحت «فاتورة»")
    return notes
}

@Composable
private fun TicketHeaderCard(detail: TicketDetail) {
    Card {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NumberBadge("Fly #${detail.head.id}")
                if (detail.head.isReturn) {
                    Spacer(Modifier.width(8.dp))
                    Tag("مرتجع")
                }
                if (detail.isTwin) {
                    Spacer(Modifier.width(8.dp))
                    Tag("أصل + صورة", Ph.accent)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(Format.shortTime(detail.head.time), style = txt(12f, FontWeight.SemiBold, Ph.muted))
            if (detail.head.customer.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(detail.head.customer, style = txt(15.5f, FontWeight.Bold, Ph.ink))
            }
            if (detail.memo.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    detail.memo,
                    style = txt(13f, FontWeight.Normal, Ph.ink.copy(alpha = 0.85f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Ph.warnBG)
                        .padding(9.dp)
                )
            }
        }
    }
}

@Composable
private fun TicketLinesCard(detail: TicketDetail) {
    Card(padding = 12) {
        Column {
            Row {
                Text("الصنف", style = txt(10.5f, FontWeight.Bold, Ph.muted), modifier = Modifier.weight(1f))
                Text("علب", style = txt(10.5f, FontWeight.Bold, Ph.muted), modifier = Modifier.width(34.dp), textAlign = TextAlign.Center)
                Text("وحدات", style = txt(10.5f, FontWeight.Bold, Ph.muted), modifier = Modifier.width(42.dp), textAlign = TextAlign.Center)
                Text("السعر", style = txt(10.5f, FontWeight.Bold, Ph.muted), modifier = Modifier.width(54.dp), textAlign = TextAlign.Center)
                Text("القيمة", style = txt(10.5f, FontWeight.Bold, Ph.muted), modifier = Modifier.width(58.dp), textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(7.dp))
            DividerLine()
            if (detail.lines.isEmpty()) {
                Text(
                    "الفاتورة دي مفيهاش أصناف",
                    style = txt(13f, FontWeight.Normal, Ph.muted),
                    modifier = Modifier.padding(vertical = 18.dp)
                )
            } else {
                detail.lines.forEach { line ->
                    Row(Modifier.padding(vertical = 7.dp), verticalAlignment = Alignment.Top) {
                        Text(line.name, style = txt(12.5f, FontWeight.SemiBold, Ph.ink), modifier = Modifier.weight(1f), maxLines = 2)
                        Text(
                            if (line.packs > 0) "${line.packs}" else "-",
                            style = txt(11.5f, FontWeight.Normal, Ph.ink),
                            modifier = Modifier.width(34.dp),
                            textAlign = TextAlign.Center
                        )
                        Text(
                            if (line.units > 0) "${line.units}" else "-",
                            style = txt(11.5f, FontWeight.Normal, Ph.ink),
                            modifier = Modifier.width(42.dp),
                            textAlign = TextAlign.Center
                        )
                        Text(
                            Format.money(line.price),
                            style = txt(11.5f, FontWeight.Normal, Ph.ink),
                            modifier = Modifier.width(54.dp),
                            textAlign = TextAlign.Center
                        )
                        Text(
                            Format.money(line.value),
                            style = txt(11.5f, FontWeight.Normal, Ph.ink),
                            modifier = Modifier.width(58.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                    DividerLine(color = Ph.line.copy(alpha = 0.7f))
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("إجمالي الأصناف", style = txt(13.5f, FontWeight.Bold, Ph.ink))
                Spacer(Modifier.weight(1f))
                Text("${Format.money(detail.total)} ج", style = txt(17f, FontWeight.Black, Ph.accent))
            }
        }
    }
}
