package eg.pharmacy.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** نتيجة «حوّل واطبع» لمجموعة مذكرات: اللي اتطبع، واللي محتجز ومحتاج تعديل. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchResultSheet(
    outcome: BatchOutcome,
    onOpen: (Int) -> Unit,
    onConfirmDuplicates: (List<Int>) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = Ph.bg) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp)
                .padding(bottom = 24.dp)
        ) {
            Card(padding = 18) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val heroColor = when {
                        outcome.printed > 0 -> Ph.good
                        outcome.held > 0 -> Ph.warn
                        else -> Ph.bad
                    }
                    val heroBG = when {
                        outcome.printed > 0 -> Ph.goodBG
                        outcome.held > 0 -> Ph.warnBG
                        else -> Ph.badBG
                    }
                    Box(
                        modifier = Modifier.size(62.dp).clip(CircleShape).background(heroBG),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (outcome.printed > 0) PhIcons.printer else PhIcons.lockOpen,
                            contentDescription = null,
                            tint = heroColor,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(Modifier.height(9.dp))
                    Text(
                        when {
                            outcome.printed > 0 -> "اتحوّلت واتطبعت"
                            outcome.converted > 0 -> "اتحوّلت بس ماتطبعتش"
                            else -> "مفيش حاجة اتطبعت"
                        },
                        style = txt(16f, FontWeight.Black, Ph.ink),
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(4.dp))
                    val bits = ArrayList<String>()
                    if (outcome.printed > 0) bits.add("${outcome.printed} فاتورة اتبعتت للطابعة")
                    if (outcome.sheets > 0) bits.add("${outcome.sheets} ورقة")
                    if (outcome.sizeLabel.isNotEmpty()) bits.add(outcome.sizeLabel)
                    Text(
                        if (bits.isEmpty()) "راجع التفاصيل تحت." else bits.joinToString(" · "),
                        style = txt(13f, FontWeight.SemiBold, Ph.muted),
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(9.dp))
                    Row {
                        if (outcome.printed > 0) StatPill("اتطبع ${outcome.printed}", Ph.good)
                        if (outcome.converted > 0) StatPill("اتحوّل ${outcome.converted}", Ph.accent)
                        if (outcome.held > 0) StatPill("محتجز ${outcome.held}", Ph.warn)
                        if (outcome.failed > 0) StatPill("فشل ${outcome.failed}", Ph.bad)
                    }
                }
            }

            if (outcome.heldRows.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Card {
                    Column {
                        Text("${outcome.held} فاتورة محتجزة", style = txt(14f, FontWeight.Black, Ph.warn))
                    }
                }
                outcome.heldRows.forEach { row ->
                    Spacer(Modifier.height(9.dp))
                    Card(padding = 12) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                NumberBadge("#${row.number}")
                                Spacer(Modifier.width(7.dp))
                                Text(
                                    if (row.patient.isEmpty()) "بدون اسم" else row.patient,
                                    style = txt(14f, FontWeight.Bold, Ph.ink),
                                    maxLines = 1
                                )
                                Spacer(Modifier.weight(1f))
                                Text("${Format.money(row.total)} ج", style = txt(13f, FontWeight.Black, Ph.muted))
                            }
                            if (row.company.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                Text(row.company, style = txt(11.5f, FontWeight.SemiBold, Ph.muted))
                            }
                            row.heldLines.forEach { line ->
                                Spacer(Modifier.height(5.dp))
                                Column {
                                    Text(line.name, style = txt(12.5f, FontWeight.Bold, Ph.ink), maxLines = 2)
                                    if (line.detailText.isNotEmpty()) {
                                        Text(line.detailText, style = txt(11f, FontWeight.Normal, Ph.muted))
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            SoftButton(text = "افتح وعدّلها", icon = PhIcons.docOnDoc) {
                                onOpen(row.number)
                            }
                        }
                    }
                }
            }

            if (outcome.duplicateRows.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Card {
                    Column {
                        Text("${outcome.duplicateRows.size} مذكرة معمول لها فاتورة قبل كده", style = txt(13.5f, FontWeight.Black, Ph.warn))
                        outcome.duplicateRows.forEach { row ->
                            Spacer(Modifier.height(6.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Ph.warnBG)
                                    .padding(9.dp)
                            ) {
                                Text(
                                    if (row.number > 0) "مذكرة #${row.ticketID} · فاتورة #${row.number}" else "مذكرة #${row.ticketID}",
                                    style = txt(12.5f, FontWeight.Bold, Ph.ink)
                                )
                                if (row.patient.isNotEmpty()) {
                                    Text(row.patient, style = txt(11.5f, FontWeight.Normal, Ph.muted))
                                }
                            }
                        }
                        Spacer(Modifier.height(9.dp))
                        SoftButton(text = "اعملهم برضه") {
                            onConfirmDuplicates(outcome.duplicateRows.map { it.ticketID })
                        }
                    }
                }
            }

            if (outcome.failedRows.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Card {
                    Column {
                        Text("${outcome.failed} فاتورة ماحصلتش", style = txt(13.5f, FontWeight.Black, Ph.bad))
                        outcome.failedRows.forEach { row ->
                            Spacer(Modifier.height(6.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Ph.badBG)
                                    .padding(9.dp)
                            ) {
                                Text("مذكرة #${row.ticketID}", style = txt(12.5f, FontWeight.Bold, Ph.ink))
                                if (row.patient.isNotEmpty()) {
                                    Text(row.patient, style = txt(11.5f, FontWeight.Normal, Ph.muted))
                                }
                                if (row.problemText.isNotEmpty()) {
                                    Text(row.problemText, style = txt(11.5f, FontWeight.SemiBold, Ph.bad))
                                }
                            }
                        }
                    }
                }
            }

            if (outcome.message.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Banner(BannerKind.INFO, outcome.message)
            }

            Spacer(Modifier.height(12.dp))
            PrimaryButton(text = "تمام") { onDismiss() }
        }
    }
}

@Composable
private fun StatPill(text: String, color: androidx.compose.ui.graphics.Color) {
    Text(
        text,
        style = txt(11f, FontWeight.Black, color),
        modifier = Modifier
            .padding(end = 6.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    )
}
