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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
fun DoneScreen(
    number: Int,
    session: SessionViewModel,
    invoices: InvoicesViewModel,
    today: TodayViewModel,
    onBackToList: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val haptics = rememberHaptics()
    var note by remember { mutableStateOf<String?>(null) }
    var noteKind by remember { mutableStateOf(BannerKind.INFO) }
    var busy by remember { mutableStateOf(false) }
    var showPreview by remember { mutableStateOf(false) }
    var previewPdf by remember { mutableStateOf<ByteArray?>(null) }
    var previewError by remember { mutableStateOf<String?>(null) }
    /** بوابة «راجع قبل الطباعة» */
    var printGate by remember { mutableStateOf<PrintReviewGate?>(null) }

    val invoice = invoices.createdInvoice(number)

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

    fun printAgain(confirm: Boolean = false) {
        val api = session.api ?: return
        scope.launch {
            busy = true
            try {
                val message = api.printInvoice(number, today.size, confirm = confirm)
                noteKind = BannerKind.OK
                note = message
                haptics.success()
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
                printAgain(confirm = true)
            },
            onDismiss = { printGate = null }
        )
    }


    Column(Modifier.fillMaxSize().background(Ph.bg)) {
        ScreenHeader(title = "تمت الفاتورة", subtitle = session.pharmacy)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp)
                .padding(top = 16.dp, bottom = 24.dp)
        ) {
            Card(padding = 20) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier.size(66.dp).clip(CircleShape).background(Ph.goodBG),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null, tint = Ph.good, modifier = Modifier.size(30.dp))
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        if (invoice?.duplicate == true) "الفاتورة دي معمولة قبل كده" else "تم إنشاء الفاتورة",
                        style = txt(17f, FontWeight.Black, Ph.ink)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text("رقم $number", style = txt(26f, FontWeight.Black, Ph.accent))
                    if (invoice != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "الإجمالي ${Format.money(invoice.total)} ج · ${invoice.items} صنف",
                            style = txt(13.5f, FontWeight.SemiBold, Ph.muted)
                        )
                    }
                    if (invoice?.duplicate == true) {
                        Spacer(Modifier.height(8.dp))
                        Banner(BannerKind.WARN, "السيرفر رجّع نفس الفاتورة اللي اتعملت من دقيقتين، مش نسخة جديدة.")
                    }
                    if (invoice != null) {
                        Spacer(Modifier.height(8.dp))
                        when {
                            invoice.printRequested -> Banner(
                                if (invoice.printOK) BannerKind.OK else BannerKind.BAD,
                                if (invoice.printOK) {
                                    if (invoice.printMessage.isEmpty()) "اتبعتت للطابعة" else invoice.printMessage
                                } else {
                                    "الطباعة: " + (if (invoice.printMessage.isEmpty()) "فشلت" else invoice.printMessage)
                                }
                            )
                            invoice.skipped > 0 -> Banner(BannerKind.WARN, "${invoice.skipped} سطر ماتحمّلش من فاتورة Fly")
                            else -> Banner(BannerKind.INFO, "الفاتورة اتحفظت في السجل، ولسه ماتطبعتش.")
                        }
                    }
                }
            }

            note?.let {
                Spacer(Modifier.height(12.dp))
                Banner(noteKind, it)
            }

            if (showPreview) {
                PdfPreviewSheet(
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

        // الأزرار ثابتة تحت الشاشة
        Column(Modifier.fillMaxWidth().background(Ph.bg)) {
            DividerLine()
            Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                PrimaryButton(text = "اطبع تاني", icon = PhIcons.printer, enabled = !busy) { printAgain() }
                Spacer(Modifier.height(8.dp))
                Row {
                    Box(Modifier.weight(1f)) {
                        GhostButton(
                            text = "عرض الـ PDF",
                            icon = PhIcons.doc,
                            loading = busy,
                            enabled = !busy,
                            onClick = { openPdf() }
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) {
                        SoftButton(text = "فاتورة تانية") {
                            haptics.tap()
                            onBackToList()
                        }
                    }
                }
            }
        }
    }
}
