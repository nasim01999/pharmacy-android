package eg.pharmacy.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun TodayInvoiceScreen(
    number: Int,
    session: SessionViewModel,
    today: TodayViewModel,
    onBack: () -> Unit,
    onEdit: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val haptics = rememberHaptics()

    var detail by remember { mutableStateOf<InvoiceDetail?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var savedNote by remember { mutableStateOf<String?>(null) }
    var justUnheld by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    var noteKind by remember { mutableStateOf(BannerKind.INFO) }
    var busy by remember { mutableStateOf(false) }
    /** بوابة «راجع قبل الطباعة» */
    var printGate by remember { mutableStateOf<PrintReviewGate?>(null) }
    var showPreview by remember { mutableStateOf(false) }
    var previewPdf by remember { mutableStateOf<ByteArray?>(null) }
    var previewError by remember { mutableStateOf<String?>(null) }

    fun load() {
        val api = session.api ?: return
        scope.launch {
            loading = true
            try {
                detail = api.invoiceDetail(number)
                error = null
            } catch (e: Exception) {
                error = session.message(e)
            }
            loading = false
        }
    }

    LaunchedEffect(number) { load() }

    // نتيجة التعديل جاية من شاشة التعديل
    LaunchedEffect(today.lastEdit) {
        val outcome = today.lastEdit
        if (outcome != null && outcome.number == number) {
            today.consumeEdit()
            val wasHeld = detail?.held ?: false
            val updated = outcome.update.invoice
            detail = updated
            note = null
            justUnheld = wasHeld && !updated.held
            savedNote = when {
                justUnheld -> "اتحفظ التعديل، والحجز اتشال."
                updated.changedAfterPrint -> "اتحفظ التعديل. الفاتورة دي اتطبعّت قبل التعديل، اطبعها تاني لو محتاج."
                else -> "اتحفظ التعديل."
            }
            session.api?.let { api ->
                today.load(api, quiet = true) { e -> session.message(e) }
            }
        }
    }

    fun reprint(confirm: Boolean = false) {
        val api = session.api ?: return
        scope.launch {
            busy = true
            note = null
            savedNote = null
            try {
                val message = api.printInvoice(number, today.size, confirm = confirm)
                noteKind = BannerKind.OK
                note = message
                haptics.success()
                justUnheld = false
                try {
                    detail = api.invoiceDetail(number)
                } catch (e: Exception) {
                    // سيب القديم
                }
                today.load(api, quiet = true) { e -> session.message(e) }
            } catch (e: Exception) {
                if ((e as? ApiException)?.code == "review_confirm") {
                    printGate = PrintReviewGate.from((e as ApiException).payload)
                } else {
                    noteKind = BannerKind.BAD
                    note = session.message(e)
                    haptics.error()
                }
            }
            busy = false
        }
    }

    printGate?.let { gate ->
        PrintReviewAlert(
            gate = gate,
            onConfirm = {
                printGate = null
                reprint(confirm = true)
            },
            onDismiss = { printGate = null }
        )
    }


    fun openPdf() {
        val api = session.api ?: return
        previewPdf = null
        previewError = null
        showPreview = true
        scope.launch {
            busy = true
            try {
                previewPdf = api.pdf(number)
            } catch (e: Exception) {
                previewError = session.message(e)
            }
            busy = false
        }
    }

    Column(Modifier.fillMaxSize().background(Ph.bg)) {
        ScreenHeader(
            title = "فاتورة #$number",
            subtitle = session.pharmacy,
            leading = { HeaderIcon(Icons.Filled.ArrowBack) { onBack() } },
            trailing = {
                if (detail != null) {
                    Text(
                        "تعديل",
                        style = txt(14f, FontWeight.SemiBold, Ph.accent),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onEdit() }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp)
                .padding(top = 10.dp, bottom = 24.dp)
        ) {
            savedNote?.let {
                Banner(BannerKind.OK, it)
                Spacer(Modifier.height(10.dp))
            }
            note?.let {
                Banner(noteKind, it)
                Spacer(Modifier.height(10.dp))
            }
            error?.let {
                Banner(BannerKind.BAD, it)
                Spacer(Modifier.height(10.dp))
                SoftButton(text = "جرّب تاني") { load() }
                Spacer(Modifier.height(10.dp))
            }
            val current = detail
            if (loading && current == null) {
                SkeletonCard(lines = 3)
                Spacer(Modifier.height(10.dp))
                SkeletonCard(lines = 4)
            } else if (current != null) {
                HeaderCard(current, number)
                if (current.held) {
                    Spacer(Modifier.height(10.dp))
                    HeldCard(current)
                }
                if (justUnheld) {
                    Spacer(Modifier.height(10.dp))
                    UnheldCard()
                }
                if (current.changedAfterPrint) {
                    Spacer(Modifier.height(10.dp))
                    ReprintCard()
                }
                if (current.review.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    ReviewFieldsCard(current.review)
                }
                Spacer(Modifier.height(10.dp))
                ItemsCard(current)
                if (current.held || justUnheld || current.changedAfterPrint) {
                    Spacer(Modifier.height(12.dp))
                    GhostButton(
                        text = "عرض الـ PDF",
                        icon = PhIcons.doc,
                        loading = busy,
                        enabled = !busy && current.exists,
                        onClick = { openPdf() }
                    )
                }
                InvoicePreviewHost(
                    show = showPreview,
                    title = "فاتورة #$number",
                    pdf = previewPdf,
                    error = previewError,
                    onDismiss = {
                        showPreview = false
                        previewPdf = null
                        previewError = null
                    }
                )
            }
        }

        // الزر الأساسي ثابت تحت الشاشة، في متناول الإبهام
        val bottom = detail
        if (bottom != null) {
            Column(Modifier.fillMaxWidth().background(Ph.bg)) {
                DividerLine()
                Box(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    when {
                        bottom.held -> PrimaryButton(text = "عدّلها", icon = PhIcons.docOnDoc) { onEdit() }
                        justUnheld -> PrimaryButton(
                            text = "اطبعها دلوقتي",
                            loading = busy,
                            enabled = !busy,
                            icon = PhIcons.printer
                        ) { reprint() }
                        bottom.changedAfterPrint -> PrimaryButton(
                            text = "اطبعها تاني",
                            loading = busy,
                            enabled = !busy,
                            icon = PhIcons.printer
                        ) { reprint() }
                        else -> PrimaryButton(
                            text = "عرض الـ PDF",
                            loading = busy,
                            enabled = !busy && bottom.exists,
                            icon = PhIcons.doc
                        ) { openPdf() }
                    }
                }
            }
        }
    }
}

@Composable
private fun InvoicePreviewHost(
    show: Boolean,
    title: String,
    pdf: ByteArray?,
    error: String?,
    onDismiss: () -> Unit
) {
    if (show) PdfPreviewSheet(title = title, pdf = pdf, error = error, onDismiss = onDismiss)
}

@Composable
private fun HeaderCard(detail: InvoiceDetail, number: Int) {
    Card {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NumberBadge("#${if (detail.number == 0) number else detail.number}")
                if (detail.printed) {
                    Spacer(Modifier.width(7.dp))
                    Tag(detail.printedTag, if (detail.changedAfterPrint) Ph.warn else Ph.good, showCheck = true)
                }
                if (detail.isEdited) {
                    Spacer(Modifier.width(7.dp))
                    Tag("اتعدّلت", Ph.warn)
                }
                if (detail.review.isNotEmpty()) {
                    Spacer(Modifier.width(7.dp))
                    Tag("راجع")
                }
            }
            Spacer(Modifier.height(7.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (detail.patient.isEmpty()) "بدون اسم" else detail.patient,
                    style = txt(16f, FontWeight.Black, if (detail.patient.isEmpty()) Ph.muted else Ph.ink),
                    modifier = Modifier.weight(1f),
                    maxLines = 2
                )
                Spacer(Modifier.width(6.dp))
                Text("${Format.money(detail.total)} ج", style = txt(17f, FontWeight.Black, Ph.accent))
            }
            if (detail.companyLine.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(detail.companyLine, style = txt(12.5f, FontWeight.SemiBold, Ph.muted))
            }
            Spacer(Modifier.height(6.dp))
            Row {
                if (detail.time.isNotEmpty()) {
                    Text(Format.shortTime(detail.time), style = txt(11.5f, FontWeight.Normal, Ph.muted))
                    Spacer(Modifier.width(10.dp))
                }
                if (detail.date.isNotEmpty()) {
                    Text(detail.date, style = txt(11.5f, FontWeight.Normal, Ph.muted))
                }
            }
            if (detail.approvalNo.isNotEmpty() || detail.cardNo.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Row {
                    if (detail.approvalNo.isNotEmpty()) {
                        Text("موافقة ${detail.approvalNo}", style = txt(11f, FontWeight.SemiBold, Ph.muted))
                        Spacer(Modifier.width(10.dp))
                    }
                    if (detail.cardNo.isNotEmpty()) {
                        Text("كارت ${detail.cardNo}", style = txt(11f, FontWeight.SemiBold, Ph.muted))
                    }
                }
            }
            if (!detail.exists) {
                Spacer(Modifier.height(8.dp))
                Banner(BannerKind.WARN, "ملف الـ PDF مش موجود على الكمبيوتر")
            }
        }
    }
}

@Composable
private fun HeldCard(detail: InvoiceDetail) {
    Card {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("محتجزة، مش هتتطبع", style = txt(14f, FontWeight.Black, Ph.bad))
            }
            Spacer(Modifier.height(6.dp))
            Text("فيها سطر «مبيعات غير مشفّرة»، مش هتتطبع.", style = txt(12f, FontWeight.Normal, Ph.ink))
            detail.heldLines.forEach { line ->
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.Top) {
                    Box(Modifier.padding(top = 6.dp).size(5.dp).clip(CircleShape).background(Ph.bad))
                    Spacer(Modifier.width(6.dp))
                    Column {
                        Text(line.name, style = txt(12.5f, FontWeight.Bold, Ph.ink), maxLines = 2)
                        if (line.detailText.isNotEmpty()) {
                            Text(line.detailText, style = txt(11f, FontWeight.Normal, Ph.muted))
                        }
                    }
                }
            }

        }
    }
}

@Composable
private fun UnheldCard() {
    Card {
        Text("اتشالت الحجز، بقت جاهزة للطباعة", style = txt(13.5f, FontWeight.Black, Ph.good))
    }
}

@Composable
private fun ReprintCard() {
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = Ph.warn, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text("اتعدّلت بعد الطباعة", style = txt(13.5f, FontWeight.Black, Ph.warn))
        }
    }
}

@Composable
private fun ReviewFieldsCard(fields: List<ReviewField>) {
    Card {
        Column {
            Text("حقول محتاجة مراجعة", style = txt(13.5f, FontWeight.Black, Ph.warn))
            fields.forEach { field ->
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(5.dp).clip(CircleShape).background(Ph.warn))
                    Spacer(Modifier.width(7.dp))
                    Text(field.label, style = txt(12.5f, FontWeight.SemiBold, Ph.ink))
                    if (field.kind.isNotEmpty()) {
                        Spacer(Modifier.width(6.dp))
                        Text(field.kind, style = txt(10.5f, FontWeight.SemiBold, Ph.muted))
                    }
                }
            }
        }
    }
}

@Composable
private fun ItemsCard(detail: InvoiceDetail) {
    Card(padding = 12) {
        Column {
            Row {
                Text("الصنف", style = txt(10.5f, FontWeight.Bold, Ph.muted), modifier = Modifier.weight(1f))
                Text("كمية", style = txt(10.5f, FontWeight.Bold, Ph.muted), modifier = Modifier.width(38.dp), textAlign = TextAlign.Center)
                Text("سعر", style = txt(10.5f, FontWeight.Bold, Ph.muted), modifier = Modifier.width(56.dp), textAlign = TextAlign.Center)
                Text("قيمة", style = txt(10.5f, FontWeight.Bold, Ph.muted), modifier = Modifier.width(60.dp), textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(7.dp))
            DividerLine()
            if (detail.items.isEmpty()) {
                Text(
                    "مفيش أصناف في الفاتورة",
                    style = txt(12.5f, FontWeight.Normal, Ph.muted),
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                detail.items.forEach { item ->
                    Row(Modifier.padding(vertical = 7.dp), verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f)) {
                            Text(item.name, style = txt(12.5f, FontWeight.SemiBold, Ph.ink), maxLines = 2)
                            if (item.type.isNotEmpty()) {
                                Text(item.type, style = txt(10f, FontWeight.Normal, Ph.muted))
                            }
                        }
                        Text(item.qty, style = txt(11.5f, FontWeight.Normal, Ph.ink), modifier = Modifier.width(38.dp), textAlign = TextAlign.Center)
                        Text(Format.money(item.price), style = txt(11.5f, FontWeight.Normal, Ph.ink), modifier = Modifier.width(56.dp), textAlign = TextAlign.Center)
                        Text(Format.money(item.total), style = txt(11.5f, FontWeight.Normal, Ph.ink), modifier = Modifier.width(60.dp), textAlign = TextAlign.Center)
                    }
                    DividerLine(color = Ph.line.copy(alpha = 0.7f))
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("الإجمالي", style = txt(13.5f, FontWeight.Bold, Ph.ink))
                Spacer(Modifier.weight(1f))
                Text("${Format.money(detail.total)} ج", style = txt(16f, FontWeight.Black, Ph.accent))
            }
        }
    }
}
