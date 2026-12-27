package eg.pharmacy.mobile

import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.launch

@Composable
fun SaleScreen(session: SessionViewModel, sale: SaleViewModel) {
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    var manualCode by remember { mutableStateOf("") }
    var showAccounts by remember { mutableStateOf(false) }

    fun add(code: String) {
        val api = session.api ?: return
        if (code.isBlank()) return
        haptics.tap()
        scope.launch { sale.addCode(api, code) }
    }

    val scanLauncher = rememberLauncherForActivityResult(ScanContract()) { result ->
        val contents = result.contents
        if (!contents.isNullOrBlank()) add(contents)
    }

    fun scan() {
        scanLauncher.launch(
            ScanOptions()
                .setDesiredBarcodeFormats(ScanOptions.PRODUCT_CODE_TYPES)
                .setPrompt("باركود العلبة")
                .setBeepEnabled(false)
                .setOrientationLocked(false)
        )
    }

    LaunchedEffect(Unit) {
        val api = session.api ?: return@LaunchedEffect
        sale.loadSetup(api)
    }

    Column(Modifier.fillMaxSize().background(Ph.bg)) {
        ScreenHeader(
            title = "بيعة",
            subtitle = session.pharmacy,
            leading = { HeaderIcon(PhIcons.qr, onClick = { scan() }) },
            trailing = {
                HeaderIcon(Icons.Filled.Refresh, size = 20) {
                    val api = session.api
                    if (api != null) scope.launch { sale.loadSetup(api) }
                }
            }
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 14.dp)
                .padding(top = 8.dp)
        ) {
            val config = sale.config
            if (config != null && config.dryRun) {
                Banner(BannerKind.WARN, "تجربة جافة: مفيش حاجة بتتكتب في Fly")
                Spacer(Modifier.height(8.dp))
            } else if (config != null && config.missingSteps.isNotEmpty()) {
                Banner(BannerKind.WARN, "ناقص مفاتيح: " + config.missingSteps.joinToString(" · "))
                Spacer(Modifier.height(8.dp))
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    PhField(
                        value = manualCode,
                        onValueChange = { manualCode = it },
                        placeholder = "الكود أو الباركود",
                        style = txt(15f, FontWeight.SemiBold),
                        keyboardType = KeyboardType.Text,
                        ltr = true,
                        imeAction = ImeAction.Done,
                        onDone = {
                            add(manualCode)
                            manualCode = ""
                        }
                    )
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Ph.accent)
                        .clickable {
                            add(manualCode)
                            manualCode = ""
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                }
            }

            Spacer(Modifier.height(10.dp))

            if (sale.cart.isEmpty()) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    EmptyCard(title = "السلة فاضية")
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(sale.cart, key = { it.scanned }) { line ->
                        CartRow(
                            line = line,
                            onPlus = { sale.changeQty(line.scanned, line.qty + 1) },
                            onMinus = { sale.changeQty(line.scanned, line.qty - 1) },
                            onDelete = { sale.remove(line.scanned) },
                            onUnit = { sale.setUnit(line.scanned, it) }
                        )
                    }
                }
            }
        }

        Column(Modifier.fillMaxWidth().background(Ph.bg)) {
            DividerLine()
            Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                sale.error?.let {
                    Banner(BannerKind.BAD, it)
                    Spacer(Modifier.height(8.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${sale.itemsCount} علبة", style = txt(12.5f, FontWeight.Bold, Ph.muted))
                    Spacer(Modifier.weight(1f))
                    Text("${Format.money(sale.total)} ج", style = txt(19f, FontWeight.Black, Ph.accent))
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (sale.mode == "cash") Ph.accent else Ph.soft)
                            .clickable { sale.chooseMode("cash") }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            "نقدي",
                            style = txt(12.5f, FontWeight.Bold, if (sale.mode == "cash") Color.White else Ph.ink)
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (sale.mode == "credit") Ph.accent else Ph.soft)
                            .clickable {
                                sale.chooseMode("credit")
                                showAccounts = true
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (sale.account.isEmpty()) "آجل" else sale.account,
                            style = txt(12.5f, FontWeight.Bold, if (sale.mode == "credit") Color.White else Ph.ink),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(3.dp))
                        Icon(
                            Icons.Filled.KeyboardArrowDown,
                            contentDescription = null,
                            tint = if (sale.mode == "credit") Color.White else Ph.ink,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                PhField(
                    value = sale.note,
                    onValueChange = { sale.note = it },
                    placeholder = "ملاحظة (اختياري)",
                    style = txt(13.5f, FontWeight.Normal),
                    imeAction = ImeAction.Done
                )
                Spacer(Modifier.height(8.dp))
                PrimaryButton(
                    text = if (sale.busy) "بسجّل..." else "سجّل البيعة",
                    enabled = sale.canSend,
                    loading = sale.busy,
                    onClick = {
                        val api = session.api ?: return@PrimaryButton
                        haptics.tap()
                        scope.launch {
                            sale.submit(api)
                            if (sale.result != null) haptics.success() else haptics.error()
                        }
                    }
                )
            }
        }
    }

    if (showAccounts) {
        val items = ArrayList<MenuSheetItem>()
        items.add(MenuSheetItem(id = "cash", title = "نقدي", isOn = sale.mode == "cash"))
        sale.accounts.forEach { account ->
            items.add(MenuSheetItem(id = account.name, title = account.name, isOn = sale.account == account.name))
        }
        MenuSheet(
            title = "الحساب",
            items = items,
            onPick = { picked ->
                showAccounts = false
                if (picked == "cash") sale.chooseMode("cash") else sale.chooseAccount(picked)
            },
            onDismiss = { showAccounts = false }
        )
    }

    sale.result?.let { result ->
        SaleResultSheet(result) { sale.result = null }
    }
}

@Composable
private fun CartRow(
    line: CartLine,
    onPlus: () -> Unit,
    onMinus: () -> Unit,
    onDelete: () -> Unit,
    onUnit: (String) -> Unit
) {
    Card(padding = 11) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        when {
                            line.loading -> "بيدوّر…"
                            line.failed != null -> line.code
                            else -> line.name
                        },
                        style = txt(14f, FontWeight.Bold, Ph.ink),
                        maxLines = 2
                    )
                    if (!line.loading && line.failed == null) {
                        Spacer(Modifier.height(2.dp))
                        Text(line.scanned, style = txt(11f, FontWeight.Normal, Ph.muted), maxLines = 1)
                    }
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(Ph.badBG)
                        .clickable { onDelete() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null, tint = Ph.bad, modifier = Modifier.size(15.dp))
                }
            }

            if (line.loading) {
                Spacer(Modifier.height(6.dp))
                CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Ph.accent, strokeWidth = 2.dp)
            } else if (line.failed != null) {
                Spacer(Modifier.height(6.dp))
                Text(line.failed, style = txt(11.5f, FontWeight.SemiBold, Ph.bad))
            } else {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    UnitToggle(line.unit, onUnit)
                    Spacer(Modifier.width(8.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(Ph.soft)
                            .clickable { onMinus() }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("−", style = txt(15f, FontWeight.Black, Ph.ink))
                    }
                    Text(
                        "${line.qty}",
                        style = txt(15f, FontWeight.Black, Ph.ink),
                        modifier = Modifier.padding(horizontal = 14.dp)
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(Ph.soft)
                            .clickable { onPlus() }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("+", style = txt(15f, FontWeight.Black, Ph.ink))
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        "${Format.money(line.price * line.qty)} ج",
                        style = txt(14f, FontWeight.Black, Ph.accent)
                    )
                }
                if (line.stock != null) {
                    Spacer(Modifier.height(4.dp))
                    Text("المخزون ${Format.clean(Format.money(line.stock))}", style = txt(10.5f, FontWeight.Normal, Ph.muted))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaleResultSheet(result: SaleResult, onDismiss: () -> Unit) {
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
                            .background(if (result.dryRun) Ph.warnBG else Ph.goodBG),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("✓", style = txt(26f, FontWeight.Black, if (result.dryRun) Ph.warn else Ph.good))
                    }
                    Spacer(Modifier.height(9.dp))
                    Text(
                        result.message.ifEmpty { if (result.dryRun) "تجربة جافة" else "اتسجلت" },
                        style = txt(15f, FontWeight.Black, Ph.ink)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${result.lines.sumOf { it.qty }} علبة · ${result.lines.size} صنف" +
                            (if (result.account.isNotEmpty()) " · ${result.account}" else " · نقدي"),
                        style = txt(12.5f, FontWeight.SemiBold, Ph.muted)
                    )
                }
            }
            if (result.steps.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Card {
                    Column {
                        SectionLabel("الخطوات")
                        Spacer(Modifier.height(6.dp))
                        result.steps.forEach { step ->
                            Text(step, style = txt(11.5f, FontWeight.Normal, Ph.ink), maxLines = 2)
                            Spacer(Modifier.height(3.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            PrimaryButton(text = "تمام") { onDismiss() }
        }
    }
}

/** علبة / جزء */
@Composable
private fun UnitToggle(unit: String, onChange: (String) -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(Ph.soft)
            .padding(2.dp)
    ) {
        listOf("pack" to "علبة", "part" to "جزء").forEach { option ->
            val selected = unit == option.first
            Text(
                option.second,
                style = txt(11.5f, FontWeight.Bold, if (selected) Color.White else Ph.ink),
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (selected) Ph.accent else Color.Transparent)
                    .clickable { onChange(option.first) }
                    .padding(horizontal = 9.dp, vertical = 5.dp)
            )
        }
    }
}
