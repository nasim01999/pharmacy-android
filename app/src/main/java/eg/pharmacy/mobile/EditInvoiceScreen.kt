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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * تعديل فاتورة: اسم المريض والأصناف. بيتبعت للسيرفر اللي اتغيّر بس.
 */
@Composable
fun EditInvoiceScreen(
    number: Int,
    session: SessionViewModel,
    today: TodayViewModel,
    items: ItemsViewModel,
    onClose: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()

    var original by remember { mutableStateOf<InvoiceDetail?>(null) }
    var patient by remember { mutableStateOf("") }
    var rows by remember { mutableStateOf(listOf(GeneralRow())) }
    var saving by remember { mutableStateOf(false) }
    var problems by remember { mutableStateOf<List<EditProblem>>(emptyList()) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showLeave by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(number) {
        val api = session.api ?: return@LaunchedEffect
        try {
            val detail = api.invoiceDetail(number)
            original = detail
            patient = detail.patient
            val start = detail.items.map { GeneralRow.fromItem(it) }
            rows = if (start.isEmpty()) listOf(GeneralRow()) else start
        } catch (e: Exception) {
            loadError = session.message(e)
        }
    }

    val filledRows = rows.filter { it.name.trim().isNotEmpty() || it.price.trim().isNotEmpty() }
    val grandTotal = filledRows.sumOf { it.lineTotal }

    fun signature(list: List<GeneralRow>): String = list.joinToString("\n") {
        "${it.name.trim()}|${Format.number(it.qty)}|${it.type}|${Format.number(it.price)}"
    }

    val patientChanged = patient.trim() != (original?.patient ?: "").trim()
    val rowsChanged = signature(filledRows) != signature(original?.items?.map { GeneralRow.fromItem(it) } ?: emptyList())
    val dirty = patientChanged || rowsChanged

    fun indexNumber(id: Int): Int = filledRows.indexOfFirst { it.name == filledRows.getOrNull(id)?.name } + 1

    fun validate(): List<EditProblem> {
        val found = ArrayList<EditProblem>()
        val originalPatient = original?.patient?.trim() ?: ""
        // الاسم مطلوب بس لو اتغيّر أو كان موجود أصلاً (مش بنمنع تعديل الأصناف لو الاسم فاضي)
        if (patient.trim().isEmpty() && (patientChanged || originalPatient.isNotEmpty())) {
            found.add(EditProblem(0, "patient", "اسم المريض مطلوب"))
        }
        if (filledRows.isEmpty()) found.add(EditProblem(0, "items", "الفاتورة لازم يكون فيها صنف واحد على الأقل"))
        val originalRows = original?.items?.map { GeneralRow.fromItem(it) } ?: emptyList()
        filledRows.forEachIndexed { index, row ->
            val rowNumber = index + 1
            if (row.name.trim().isEmpty()) found.add(EditProblem(rowNumber, "name", "اكتب اسم الصنف"))
            val before = originalRows.getOrNull(index)
            val qtyChanged = before == null || before.qty.trim() != row.qty.trim()
            if (Format.isCompoundQty(row.qty)) {
                // «2/1» مش رقم واحد: نسيبها زي ما الكمبيوتر فهمها، ومش بنسمح نغيّرها لكمية مركّبة جديدة
                if (qtyChanged) {
                    found.add(
                        EditProblem(
                            rowNumber,
                            "qty",
                            "الكمية «${row.qty}» مش رقم واحد. اكتب رقم (مثال 2) أو سيبها زي ما هي."
                        )
                    )
                }
            } else if (!(Format.number(row.qty) > 0)) {
                found.add(EditProblem(rowNumber, "qty", "الكمية لازم تكون أكبر من صفر"))
            }
            if (!(Format.number(row.price) > 0)) found.add(EditProblem(rowNumber, "price", "السعر لازم يكون أكبر من صفر"))
        }
        return found
    }

    fun save() {
        val api = session.api ?: return
        if (saving) return
        val local = validate()
        if (local.isNotEmpty()) {
            problems = local
            errorText = "راجع الحقول اللي عليها أحمر."
            haptics.error()
            return
        }
        val body = JSONObject()
        if (patientChanged) body.put("patient", patient.trim())
        if (rowsChanged) {
            val array = JSONArray()
            filledRows.forEach { array.put(it.payload()) }
            body.put("items", array)
        }
        if (body.length() == 0) {
            onClose()
            return
        }
        scope.launch {
            saving = true
            problems = emptyList()
            errorText = null
            try {
                val update = api.updateInvoice(number, body)
                saving = false
                haptics.success()
                today.lastEdit = EditOutcome(number, update)
                onClose()
            } catch (e: ApiException) {
                saving = false
                if (e.isUnauthorized) {
                    // الكود بقى غلط: بنرجّعه لشاشة الاتصال
                    errorText = session.message(e)
                    haptics.error()
                    return@launch
                }
                problems = e.fields
                errorText = if (e.code == "not_found") {
                    "التعديل محتاج نسخة أحدث من البرنامج على الكمبيوتر (1.0.39 أو أحدث)."
                } else if (e.message.isEmpty()) {
                    "مش قادر أحفظ التعديل"
                } else {
                    e.message
                }
                haptics.error()
            } catch (e: Exception) {
                saving = false
                errorText = "مش قادر أحفظ التعديل. جرّب تاني."
                haptics.error()
            }
        }
    }

    Column(Modifier.fillMaxSize().background(Ph.bg)) {
        ScreenHeader(
            title = "تعديل #$number",
            subtitle = session.pharmacy,
            leading = {
                Text(
                    "إلغاء",
                    style = txt(14f, FontWeight.SemiBold, Ph.accent),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { if (dirty) showLeave = true else onClose() }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp)
                .padding(top = 10.dp, bottom = 20.dp)
        ) {
            val detail = original
            if (loadError != null) {
                Banner(BannerKind.BAD, loadError!!)
                Spacer(Modifier.height(10.dp))
            }
            if (detail == null && loadError == null) {
                SkeletonCard(lines = 3)
            } else if (detail != null) {
                if (detail.held) {
                    Card {
                        Column {
                            Text("الفاتورة دي محتجزة", style = txt(13.5f, FontWeight.Black, Ph.bad))
                            Spacer(Modifier.height(4.dp))
                            Text("فيها سطر «مبيعات غير مشفّرة»، مش هتتطبع.", style = txt(12f, FontWeight.Normal, Ph.ink))
                            detail.heldLines.forEach { line ->
                                Spacer(Modifier.height(5.dp))
                                Text("• ${line.name}", style = txt(12.5f, FontWeight.Bold, Ph.ink), maxLines = 2)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
                if (detail.printed) {
                    val clock = Format.clock(detail.printedAt)
                    val whenText = if (clock.isEmpty()) "الفاتورة دي اتطبعّت قبل كده." else "الفاتورة دي اتطبعّت الساعة $clock."
                    Banner(BannerKind.WARN, whenText + " الورقة اللي في إيدك هتفضل زي ما هي، وتقدر تطبعها تاني بعد الحفظ.")
                    Spacer(Modifier.height(10.dp))
                }
                errorText?.let {
                    Banner(BannerKind.BAD, it)
                    Spacer(Modifier.height(10.dp))
                }

                Card {
                    Column {
                        FieldLabel("اسم المريض")
                        Spacer(Modifier.height(6.dp))
                        PhField(
                            value = patient,
                            onValueChange = { patient = it },
                            placeholder = "اسم المريض على الفاتورة",
                            imeAction = ImeAction.Done
                        )
                        val patientProblem = problems.firstOrNull { it.row == 0 && (it.field == "patient" || it.field.isEmpty()) }
                        if (patientProblem != null && patientProblem.message.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text(patientProblem.message, style = txt(11.5f, FontWeight.SemiBold, Ph.bad))
                        }
                        if (detail.companyLine.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text("الشركة: ${detail.companyLine}", style = txt(11f, FontWeight.Normal, Ph.muted))
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionLabel("الأصناف")
                    Spacer(Modifier.width(6.dp))
                    Text("${filledRows.size}", style = txt(11f, FontWeight.Black, Ph.muted))
                }
                Spacer(Modifier.height(8.dp))

                rows.forEachIndexed { index, row ->
                    val rowNumber = filledRows.indexOfFirst { it === row } + 1
                    RowEditor(
                        row = row,
                        index = if (rowNumber > 0) rowNumber else index + 1,
                        units = session.units,
                        allItems = items.items,
                        onChange = { updated ->
                            rows = rows.toMutableList().also { it[index] = updated }
                        },
                        onDelete = {
                            val list = rows.toMutableList()
                            list.removeAt(index)
                            rows = if (list.isEmpty()) listOf(GeneralRow()) else list
                            problems = emptyList()
                            errorText = null
                        }
                    )
                    if (rowNumber > 0) {
                        problems.filter { it.row == rowNumber && it.message.isNotEmpty() }.forEach { problem ->
                            Text(
                                problem.displayText,
                                style = txt(11.5f, FontWeight.SemiBold, Ph.bad),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(9.dp))
                }

                GhostButton(
                    text = "إضافة صنف",
                    icon = Icons.Filled.Add,
                    onClick = {
                        haptics.tap()
                        rows = rows + GeneralRow()
                    }
                )
            }
        }

        Column(Modifier.fillMaxWidth().background(Ph.bg)) {
            DividerLine()
            Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("الإجمالي", style = txt(13f, FontWeight.Bold, Ph.ink))
                    Spacer(Modifier.weight(1f))
                    Text("${Format.money(grandTotal)} ج", style = txt(18f, FontWeight.Black, Ph.accent))
                }
                if (filledRows.any { Format.isCompoundQty(it.qty) }) {
                    Text(
                        "فيه كمية مركّبة (زي 2/1): الإجمالي الحقيقي بيتحسب على الكمبيوتر.",
                        style = txt(11f, FontWeight.SemiBold, Ph.warn)
                    )
                }
                Spacer(Modifier.height(8.dp))
                PrimaryButton(
                    text = if (saving) "بحفظ..." else "حفظ التعديل",
                    enabled = dirty && !saving,
                    loading = saving,
                    onClick = { save() }
                )
            }
        }
    }

    if (showLeave) {
        AlertBox(
            title = "فيه تعديلات مش محفوظة",
            message = "لو خرجت دلوقتي التعديلات هتضيع.",
            confirmText = "اترك",
            dismissText = "كمّل تعديل",
            onConfirm = {
                showLeave = false
                onClose()
            },
            onDismiss = { showLeave = false }
        )
    }
}

// MARK: - صف واحد في شاشة التعديل

@Composable
fun RowEditor(
    row: GeneralRow,
    index: Int,
    units: List<String>,
    onChange: (GeneralRow) -> Unit,
    onDelete: () -> Unit,
    allItems: List<ItemSuggestion> = emptyList()
) {
    var showUnits by remember { mutableStateOf(false) }
    var nameFocused by remember { mutableStateOf(false) }
    val qtyFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val suggestions = if (nameFocused) suggestionsFor(row.name, allItems) else emptyList()
    Card(padding = 11) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "$index",
                    style = txt(11f, FontWeight.Black, Ph.muted),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Ph.numberBG)
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                )
                Spacer(Modifier.width(8.dp))
                PhField(
                    value = row.name,
                    onValueChange = { onChange(row.copy(name = it)) },
                    placeholder = "اسم الصنف",
                    style = txt(14.5f, FontWeight.Bold),
                    modifier = Modifier.weight(1f),
                    onFocusChange = { nameFocused = it }
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(Ph.badBG)
                        .clickable { onDelete() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null, tint = Ph.bad, modifier = Modifier.size(16.dp))
                }
            }
            if (suggestions.isNotEmpty()) {
                Spacer(Modifier.height(7.dp))
                SuggestionList(suggestions = suggestions, onPick = { picked ->
                    // بيملا الاسم والسعر، وبعدين بينقل للكمية
                    onChange(
                        row.copy(
                            name = picked.name,
                            price = if (picked.price > 0) Format.money(picked.price) else row.price
                        )
                    )
                    nameFocused = false
                    qtyFocus.requestFocus()
                })
            }
            Spacer(Modifier.height(9.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Column {
                    FieldLabel("الكمية")
                    Spacer(Modifier.height(4.dp))
                    PhField(
                        value = row.qty,
                        onValueChange = { onChange(row.copy(qty = it)) },
                        placeholder = "0",
                        keyboardType = KeyboardType.Decimal,
                        modifier = Modifier.width(66.dp),
                        focusRequester = qtyFocus
                    )
                }
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    FieldLabel("النوع")
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(fieldShape())
                            .background(Ph.bg)
                            .clickable { showUnits = true }
                            .padding(horizontal = 9.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(row.type, style = txt(13.5f, FontWeight.SemiBold, Ph.ink), maxLines = 1)
                    }
                }
                Spacer(Modifier.width(8.dp))
                Column {
                    FieldLabel("سعر الوحدة")
                    Spacer(Modifier.height(4.dp))
                    PhField(
                        value = row.price,
                        onValueChange = { onChange(row.copy(price = it)) },
                        placeholder = "0",
                        keyboardType = KeyboardType.Decimal,
                        modifier = Modifier.width(86.dp)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("إجمالي الصنف", style = txt(11.5f, FontWeight.SemiBold, Ph.muted))
                Spacer(Modifier.weight(1f))
                Text(Format.money(row.lineTotal), style = txt(13f, FontWeight.Black, Ph.ink))
            }
        }
    }
    if (showUnits) {
        MenuSheet(
            title = "النوع",
            items = units.map { MenuSheetItem(id = it, title = it, isOn = it == row.type) },
            onPick = { picked ->
                showUnits = false
                onChange(row.copy(type = picked))
            },
            onDismiss = { showUnits = false }
        )
    }
}

@Composable
fun AlertBox(
    title: String,
    message: String,
    confirmText: String,
    dismissText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = txt(15f, FontWeight.Black, Ph.ink)) },
        text = { Text(message, style = txt(13f, FontWeight.Normal, Ph.ink)) },
        confirmButton = {
            Text(
                confirmText,
                style = txt(14f, FontWeight.Bold, Ph.bad),
                modifier = Modifier.clickable { onConfirm() }.padding(8.dp)
            )
        },
        dismissButton = {
            Text(
                dismissText,
                style = txt(14f, FontWeight.Bold, Ph.accent),
                modifier = Modifier.clickable { onDismiss() }.padding(8.dp)
            )
        }
    )
}
