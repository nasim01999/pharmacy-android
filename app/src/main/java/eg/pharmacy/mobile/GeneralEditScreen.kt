package eg.pharmacy.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** صفحة General: تعديل الأصناف واسم العميل والمقاس، وبعدين طباعة أو إنشاء بدون طباعة. */
@Composable
fun GeneralEditScreen(
    ticketID: Int,
    session: SessionViewModel,
    invoices: InvoicesViewModel,
    today: TodayViewModel,
    items: ItemsViewModel,
    onBack: () -> Unit,
    onDone: (Int) -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()

    var detail by remember { mutableStateOf<TicketDetail?>(null) }
    var rows by remember { mutableStateOf(listOf(GeneralRow())) }
    var client by remember { mutableStateOf("") }
    var size by remember { mutableStateOf("A4") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var alertText by remember { mutableStateOf<String?>(null) }
    var loadedOnce by remember { mutableStateOf(false) }
    var duplicate by remember { mutableStateOf<DuplicateInfo?>(null) }
    var duplicatePrint by remember { mutableStateOf(true) }
    /** بوابة «راجع قبل الطباعة» */
    var printGate by remember { mutableStateOf<PrintReviewGate?>(null) }
    var printGateAsk by remember { mutableStateOf(true) }
    /** الموافقة على التكرار اللي كانت مع الطلب اللي وقف على بوابة المراجعة */
    var printGateDup by remember { mutableStateOf(false) }
    /** الموافقة على الطباعة اللي كانت مع الطلب اللي وقف على حارس التكرار */
    var duplicateConfirmPrint by remember { mutableStateOf(false) }

    fun load(force: Boolean) {
        val api = session.api ?: return
        if (!force && loadedOnce) return
        loadedOnce = true
        scope.launch {
            try {
                val fresh = invoices.ticket(api, ticketID, force)
                detail = fresh
                client = fresh.clientDefault
                rows = if (fresh.rows.isEmpty()) listOf(GeneralRow()) else fresh.rows
                error = null
            } catch (e: Exception) {
                error = session.message(e)
            }
        }
    }

    LaunchedEffect(ticketID) { load(false) }

    val grandTotal = rows.sumOf { it.lineTotal }

    fun submit(doPrint: Boolean, confirmDuplicate: Boolean = false, confirmPrint: Boolean = false) {
        val api = session.api ?: return
        if (busy) return
        val payload = ArrayList<GeneralRow>()
        for (row in rows) {
            val name = row.name.trim()
            val price = row.price.trim()
            if (name.isEmpty() && price.isEmpty()) continue
            if (name.isEmpty()) {
                alertText = "فيه صنف من غير اسم. اكتب اسمه أو امسحه."
                return
            }
            if (Format.number(price) <= 0) {
                alertText = "فيه صنف من غير سعر: $name"
                return
            }
            if (!Format.isCompoundQty(row.qty) && !(Format.number(row.qty) > 0)) {
                alertText = "الكمية لازم تكون أكبر من صفر: $name"
                return
            }
            payload.add(row)
        }
        if (payload.isEmpty()) {
            alertText = "مفيش أصناف في الفاتورة."
            return
        }
        scope.launch {
            busy = true
            error = null
            haptics.tap()
            try {
                val made = api.createInvoice(
                    ticketID = ticketID,
                    rows = payload,
                    client = client.trim(),
                    doPrint = doPrint,
                    size = size,
                    confirmDuplicate = confirmDuplicate,
                    confirmPrint = confirmPrint
                )
                invoices.remember(made)
                invoices.invalidate(ticketID)
                busy = false
                haptics.success()
                // الفاتورة الجديدة لازم تبان في اليوم وفي قايمة المذكرات
                invoices.loadMemos(api, quiet = true)
                today.load(api, quiet = true) { err -> session.message(err) }
                onDone(made.number)
            } catch (e: ApiException) {
                busy = false
                if (e.code == "review_confirm") {
                    printGate = PrintReviewGate.from(e.payload)
                    printGateAsk = doPrint
                    printGateDup = confirmDuplicate
                    haptics.tap()
                    return@launch
                }
                if (e.status == 409 && (e.code == "duplicate_invoice" ||
                        e.payload?.optJSONObject("duplicate") != null)) {
                    // الكمبيوتر شاف نفس الموافقة/البصمة قبل كده: بنسأله الأول
                    duplicate = DuplicateInfo.from(e.payload?.optJSONObject("duplicate"))
                        ?: DuplicateInfo("", 0, "", "")
                    duplicatePrint = doPrint
                    duplicateConfirmPrint = confirmPrint
                    haptics.tap()
                    return@launch
                }
                haptics.error()
                error = session.message(e)
            } catch (e: Exception) {
                busy = false
                haptics.error()
                error = session.message(e)
            }
        }
    }

    Column(Modifier.fillMaxSize().background(Ph.bg)) {
        ScreenHeader(
            title = "صفحة General",
            subtitle = session.pharmacy,
            leading = { HeaderIcon(Icons.Filled.ArrowBack) { onBack() } }
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp)
                .padding(top = 10.dp, bottom = 24.dp)
        ) {
            Card {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NumberBadge("Fly #${detail?.head?.id ?: ticketID}")
                        if (detail?.head?.isReturn == true) {
                            Spacer(Modifier.width(8.dp))
                            Tag("مرتجع")
                        }
                        if (detail?.isTwin == true) {
                            Spacer(Modifier.width(8.dp))
                            Tag("أصل + صورة", Ph.accent)
                        }
                    }
                    val memo = detail?.memo ?: ""
                    if (memo.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text("ملاحظة: $memo", style = txt(12.5f, FontWeight.SemiBold, Ph.warn))
                    }
                }
            }
            error?.let {
                Spacer(Modifier.height(10.dp))
                Banner(BannerKind.BAD, it)
                Spacer(Modifier.height(8.dp))
                SoftButton(text = "جرّب تاني") { load(true) }
            }
            Spacer(Modifier.height(10.dp))
            Card {
                Column {
                    FieldLabel("اسم العميل")
                    Spacer(Modifier.height(6.dp))
                    PhField(
                        value = client,
                        onValueChange = { client = it },
                        placeholder = "اسم العميل على الفاتورة",
                        imeAction = ImeAction.Done
                    )
                    Spacer(Modifier.height(10.dp))
                    FieldLabel("مقاس الورق")
                    Spacer(Modifier.height(6.dp))
                    Row {
                        listOf("A4" to "A4", "A5" to "A5", "A5_ON_A4" to "A5/A4", "RECEIPT" to "إيصال").forEach { option ->
                            val selected = size == option.first
                            Text(
                                option.second,
                                style = txt(12.5f, FontWeight.Bold, if (selected) androidx.compose.ui.graphics.Color.White else Ph.ink),
                                modifier = Modifier
                                    .padding(end = 6.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (selected) Ph.accent else Ph.card)
                                    .clickable { size = option.first }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionLabel("الأصناف")
                Spacer(Modifier.width(6.dp))
                Text("${rows.size}", style = txt(11f, FontWeight.Black, Ph.muted))
            }
            Spacer(Modifier.height(8.dp))
            rows.forEachIndexed { index, row ->
                RowEditor(
                    row = row,
                    index = index + 1,
                    units = session.units,
                    allItems = items.items,
                    onChange = { updated -> rows = rows.toMutableList().also { it[index] = updated } },
                    onDelete = {
                        val list = rows.toMutableList()
                        list.removeAt(index)
                        rows = if (list.isEmpty()) listOf(GeneralRow()) else list
                    }
                )
                Spacer(Modifier.height(9.dp))
            }
            GhostButton(text = "إضافة صنف", icon = Icons.Filled.Add) {
                haptics.tap()
                rows = rows + GeneralRow()
            }
        }

        Column(Modifier.fillMaxWidth().background(Ph.bg)) {
            DividerLine()
            Column(Modifier.padding(horizontal = 14.dp, vertical = 9.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("الإجمالي", style = txt(14f, FontWeight.Bold, Ph.ink))
                    Spacer(Modifier.weight(1f))
                    Text("${Format.money(grandTotal)} ج", style = txt(19f, FontWeight.Black, Ph.accent))
                }
                Spacer(Modifier.height(9.dp))
                PrimaryButton(
                    text = if (busy) "شغّال..." else "اطبع الفاتورة",
                    enabled = !busy,
                    loading = busy,
                    icon = PhIcons.printer,
                    onClick = { submit(true) }
                )
                Spacer(Modifier.height(9.dp))
                SoftButton(text = "إنشاء بدون طباعة", enabled = !busy) { submit(false) }
            }
        }
    }

    printGate?.let { gate ->
        PrintReviewAlert(
            gate = gate,
            onConfirm = {
                printGate = null
                submit(printGateAsk, confirmDuplicate = printGateDup, confirmPrint = true)
            },
            onDismiss = { printGate = null }
        )
    }

    duplicate?.let { info ->
        AlertBox(
            title = "فاتورة مكررة",
            message = if (info.detail.isEmpty())
                "الفاتورة دي اتعملت قبل كده. تعملها تاني؟"
            else
                "الفاتورة دي اتعملت قبل كده: ${info.detail}. تعملها تاني؟",
            confirmText = "اعملها برضه",
            dismissText = "سيبها",
            onConfirm = {
                duplicate = null
                submit(duplicatePrint, confirmDuplicate = true, confirmPrint = duplicateConfirmPrint)
            },
            onDismiss = { duplicate = null }
        )
    }

    alertText?.let { text ->
        AlertBox(
            title = "مش ناقص غير كده",
            message = text,
            confirmText = "تمام",
            dismissText = "رجوع",
            onConfirm = { alertText = null },
            onDismiss = { alertText = null }
        )
    }
}
