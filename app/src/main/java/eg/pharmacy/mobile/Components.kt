package eg.pharmacy.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// MARK: - أيقونات (اللي مش موجودة في مجموعة الأيقونات الأساسية)

private fun vector(name: String, build: ImageVector.Builder.() -> Unit): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply(build).build()

private fun ImageVector.Builder.poly(vararg points: Pair<Float, Float>) {
    path(fill = SolidColor(Color.Black)) {
        moveTo(points[0].first, points[0].second)
        for (i in 1 until points.size) lineTo(points[i].first, points[i].second)
        close()
    }
}

private fun ImageVector.Builder.box(l: Float, t: Float, r: Float, b: Float) {
    poly(l to t, r to t, r to b, l to b)
}

object PhIcons {
    /** طابعة */
    val printer: ImageVector by lazy {
        vector("printer") {
            box(3f, 7f, 21f, 15f)
            box(7f, 3f, 17f, 7f)
            box(7f, 13f, 17f, 21f)
        }
    }

    /** ملف / PDF */
    val doc: ImageVector by lazy {
        vector("doc") {
            poly(6f to 2f, 14f to 2f, 18f to 6f, 18f to 22f, 6f to 22f)
            box(9f, 11f, 15f, 12.4f)
            box(9f, 14f, 15f, 15.4f)
            box(9f, 17f, 13f, 18.4f)
        }
    }

    /** نسختين ملف */
    val docOnDoc: ImageVector by lazy {
        vector("docOnDoc") {
            poly(8f to 2f, 16f to 2f, 16f to 16f, 8f to 16f)
            poly(4f to 6f, 12f to 6f, 12f to 22f, 4f to 22f)
        }
    }

    /** QR */
    val qr: ImageVector by lazy {
        vector("qr") {
            box(3f, 3f, 9f, 9f)
            box(15f, 3f, 21f, 9f)
            box(3f, 15f, 9f, 21f)
            box(11f, 11f, 13f, 13f)
            box(15f, 11f, 17f, 13f)
            box(19f, 11f, 21f, 13f)
            box(11f, 15f, 13f, 17f)
            box(15f, 15f, 17f, 17f)
            box(19f, 15f, 21f, 17f)
            box(11f, 19f, 13f, 21f)
            box(15f, 19f, 17f, 21f)
            box(19f, 19f, 21f, 21f)
        }
    }

    /** كمبيوتر */
    val computer: ImageVector by lazy {
        vector("computer") {
            box(2f, 4f, 22f, 17f)
            box(8f, 18f, 16f, 21f)
        }
    }

    /** قفل مفتوح */
    val lockOpen: ImageVector by lazy {
        vector("lockOpen") {
            box(4f, 11f, 20f, 22f)
            box(7f, 3f, 17f, 5f)
            box(15f, 5f, 17f, 11f)
        }
    }

    /** شمس */
    val sun: ImageVector by lazy {
        vector("sun") {
            box(9f, 9f, 15f, 15f)
            box(11f, 2f, 13f, 6f)
            box(11f, 18f, 13f, 22f)
            box(2f, 11f, 6f, 13f)
            box(18f, 11f, 22f, 13f)
        }
    }

    /** نقطة (للقوايم) */
    val dot: ImageVector by lazy {
        vector("dot") {
            box(10f, 10f, 14f, 14f)
        }
    }
}

// MARK: - كارت

@Composable
fun Card(
    modifier: Modifier = Modifier,
    padding: Int = 14,
    background: Color = Ph.card,
    borderColor: Color = Ph.line,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(2.dp, cardShape())
            .clip(cardShape())
            .background(background)
            .border(1.dp, borderColor, cardShape())
            .padding(padding.dp)
    ) {
        content()
    }
}

// MARK: - بوابة «راجع قبل الطباعة» (السيرفر 1.1.29+)

/** بيحوّل أسباب الكمبيوتر لنص واحد قصير: #12 اسم — سبب١ · سبب٢ */
fun reviewGateText(gate: PrintReviewGate): String {
    val lines = gate.items.map { item ->
        val who = when {
            item.number <= 0 -> ""
            item.patient.isEmpty() -> "#${item.number}"
            else -> "#${item.number} ${item.patient}"
        }
        when {
            item.reasons.isEmpty() -> who
            who.isEmpty() -> item.reasons.joinToString(" · ")
            else -> "$who — ${item.reasons.joinToString(" · ")}"
        }
    }.filter { it.isNotEmpty() }
    val parts = ArrayList<String>()
    if (gate.message.isNotEmpty()) parts.add(gate.message)
    parts.addAll(lines)
    if (parts.isEmpty()) parts.add("الفواتير دي محتاجة مراجعة قبل الطباعة.")
    return parts.joinToString("\n")
}

@Composable
fun PrintReviewAlert(gate: PrintReviewGate, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertBox(
        title = "راجع قبل الطباعة",
        message = reviewGateText(gate),
        confirmText = "اطبع برضه",
        dismissText = "رجوع",
        onConfirm = onConfirm,
        onDismiss = onDismiss
    )
}

/** زرار صغير «جرّب تاني» على ملف/فاتورة فشلت */
@Composable
fun RetryChip(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Ph.accent.copy(alpha = 0.10f))
            .clickable { onClick() }
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
    ) {
        Text("↻ جرّب تاني", style = txt(11.5f, FontWeight.Bold, Ph.accent), maxLines = 1)
    }
}

// MARK: - أزرار

// كل الأزرار بنفس المقاس: ارتفاع واحد وزوايا واحدة
private val buttonHeight = 50.dp
private val buttonShape = RoundedCornerShape(14.dp)

@Composable
fun PrimaryButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(buttonHeight)
            .clip(buttonShape)
            .background(if (enabled) Ph.accent else Ph.accent.copy(alpha = 0.45f))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (loading) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
        } else if (icon != null) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = txt(16f, FontWeight.Bold, Color.White), maxLines = 1)
    }
}

/** زر ثانوي: رمادي محايد، من غير لون التطبيق */
@Composable
fun SoftButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(buttonHeight)
            .clip(buttonShape)
            .background(if (enabled) Ph.soft else Ph.soft.copy(alpha = 0.5f))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (loading) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Ph.ink, strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
        } else if (icon != null) {
            Icon(icon, contentDescription = null, tint = Ph.ink, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = txt(15f, FontWeight.Bold, Ph.ink), maxLines = 1)
    }
}

/** زر بحدود: محايد برضه، عشان اللون يفضل للزر الأساسي بس */
@Composable
fun GhostButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(buttonHeight)
            .clip(buttonShape)
            .border(1.dp, if (enabled) Ph.line else Ph.line.copy(alpha = 0.6f), buttonShape)
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (loading) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Ph.ink, strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
        } else if (icon != null) {
            Icon(icon, contentDescription = null, tint = Ph.ink, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = txt(15f, FontWeight.Bold, Ph.ink), maxLines = 1)
    }
}

// MARK: - رسالة (نجاح / تحذير / خطأ)

enum class BannerKind { INFO, OK, WARN, BAD }

@Composable
fun Banner(kind: BannerKind = BannerKind.INFO, text: String, modifier: Modifier = Modifier) {
    val (bg, fg) = when (kind) {
        BannerKind.OK -> Ph.goodBG to Ph.good
        BannerKind.WARN -> Ph.warnBG to Ph.warn
        BannerKind.BAD -> Ph.badBG to Ph.bad
        BannerKind.INFO -> Ph.surface to Ph.ink
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            Modifier
                .padding(top = 5.dp)
                .size(6.dp)
                .clip(CircleShape)
                .background(fg)
        )
        Spacer(Modifier.width(8.dp))
        Text(text, style = txt(13.5f, FontWeight.SemiBold, fg))
    }
}

// MARK: - حالات فاضية وتحميل

@Composable
fun EmptyCard(title: String, hint: String = "", modifier: Modifier = Modifier) {
    Card(modifier = modifier, padding = 22) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(PhIcons.doc, contentDescription = null, tint = Ph.muted.copy(alpha = 0.55f), modifier = Modifier.size(34.dp))
            Spacer(Modifier.height(10.dp))
            Text(title, style = txt(14.5f, FontWeight.SemiBold, Ph.muted), textAlign = TextAlign.Center)
            if (hint.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(hint, style = txt(12.5f, FontWeight.Normal, Ph.muted.copy(alpha = 0.85f)), textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
fun SkeletonCard(lines: Int = 3, modifier: Modifier = Modifier) {
    Card(modifier = modifier) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SkeletonBar(width = 52, height = 14)
                Spacer(Modifier.width(8.dp))
                SkeletonBar(width = 90, height = 11)
                Spacer(Modifier.weight(1f))
                SkeletonBar(width = 66, height = 14)
            }
            for (index in 0 until maxOf(1, lines)) {
                Spacer(Modifier.height(10.dp))
                if (index == lines - 1) SkeletonBar(width = 150, height = 11) else SkeletonBar(height = 11)
            }
        }
    }
}

@Composable
private fun SkeletonBar(width: Int? = null, height: Int) {
    Box(
        Modifier
            .then(if (width != null) Modifier.width(width.dp) else Modifier.fillMaxWidth())
            .height(height.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Ph.line.copy(alpha = 0.75f))
    )
}

// MARK: - تاجات وعناوين

@Composable
fun Tag(text: String, color: Color = Ph.warn, showCheck: Boolean = false) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showCheck) {
            Text("✓", style = txt(8.5f, FontWeight.Black, color))
            Spacer(Modifier.width(3.dp))
        }
        Text(text, style = txt(10.5f, FontWeight.Black, color), maxLines = 1)
    }
}

@Composable
fun NumberBadge(text: String) {
    Text(
        text,
        style = txt(13f, FontWeight.Black, Ph.ink),
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(Ph.badgeBG)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        maxLines = 1
    )
}

@Composable
fun SectionLabel(text: String) {
    Text(text, style = txt(12f, FontWeight.Bold, Ph.muted))
}

@Composable
fun FieldLabel(text: String) {
    Text(text, style = txt(11.5f, FontWeight.Bold, Ph.muted))
}

@Composable
fun CheckBox(on: Boolean, side: Int = 23) {
    Box(
        Modifier
            .size(side.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (on) Ph.accent else Color.Transparent)
            .border(1.6.dp, if (on) Ph.accent else Ph.line, RoundedCornerShape(7.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (on) Text("✓", style = txt(12f, FontWeight.Black, Color.White))
    }
}

@Composable
fun DividerLine(modifier: Modifier = Modifier, color: Color = Ph.line) {
    Box(modifier.fillMaxWidth().height(1.dp).background(color))
}

// MARK: - مربع نص

@Composable
fun PhField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    style: androidx.compose.ui.text.TextStyle = txt(15f, FontWeight.SemiBold),
    keyboardType: KeyboardType = KeyboardType.Text,
    ltr: Boolean = false,
    imeAction: ImeAction = ImeAction.Done,
    onDone: (() -> Unit)? = null,
    singleLine: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    focusRequester: FocusRequester? = null,
    onFocusChange: ((Boolean) -> Unit)? = null
) {
    var focused by remember { mutableStateOf(false) }
    val content: @Composable () -> Unit = {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .clip(fieldShape())
                .background(Ph.bg)
                .border(1.dp, if (focused) Ph.accent else Ph.line, fieldShape())
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.weight(1f)) {
                if (value.isEmpty() && placeholder.isNotEmpty()) {
                    Text(placeholder, style = style.copy(color = Ph.muted.copy(alpha = 0.65f)), maxLines = 1)
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    textStyle = style,
                    singleLine = singleLine,
                    cursorBrush = SolidColor(Ph.accent),
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
                    keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                        .onFocusChanged {
                            focused = it.isFocused
                            onFocusChange?.invoke(it.isFocused)
                        }
                )
            }
            trailing?.invoke()
        }
    }
    if (ltr) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { content() }
    } else {
        content()
    }
}

// MARK: - اقتراحات اسم الصنف (بتترسم في التطبيق، مش على الكمبيوتر)

@Composable
fun SuggestionList(
    suggestions: List<ItemSuggestion>,
    onPick: (ItemSuggestion) -> Unit,
    modifier: Modifier = Modifier
) {
    if (suggestions.isEmpty()) return
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Ph.card)
            .border(1.dp, Ph.line, RoundedCornerShape(12.dp))
            .padding(vertical = 3.dp)
    ) {
        suggestions.forEach { item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPick(item) }
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    item.name,
                    style = txt(13f, FontWeight.SemiBold, Ph.ink),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (item.price > 0) {
                    Spacer(Modifier.width(8.dp))
                    Text("${Format.money(item.price)} ج", style = txt(12f, FontWeight.Bold, Ph.muted), maxLines = 1)
                }
            }
        }
    }
}

// MARK: - قايمة خيارات (شيت من تحت)

data class MenuSheetItem(
    val id: String,
    val title: String,
    val icon: ImageVector? = null,
    val tint: Color = Ph.ink,
    val isOn: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MenuSheet(
    title: String,
    items: List<MenuSheetItem>,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Ph.bg
    ) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                title,
                style = txt(15f, FontWeight.Bold, Ph.ink),
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp)
                    .padding(bottom = 20.dp)
            ) {
                items.forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Ph.card)
                            .clickable { onPick(item.id) }
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (item.icon != null) {
                            Icon(item.icon, contentDescription = null, tint = item.tint, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(10.dp))
                        }
                        Text(item.title, style = txt(15f, FontWeight.SemiBold, item.tint), maxLines = 1)
                        Spacer(Modifier.weight(1f))
                        if (item.isOn) {
                            Text("✓", style = txt(13f, FontWeight.Black, Ph.accent))
                        }
                    }
                }
            }
        }
    }
}

// MARK: - هيدر الشاشة (بدل شريط التنقل بتاع النظام)

@Composable
fun ScreenHeader(
    title: String,
    subtitle: String = "",
    leading: @Composable () -> Unit = {},
    trailing: @Composable () -> Unit = {}
) {
    Column(Modifier.fillMaxWidth().background(Ph.surface)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.width(96.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) { leading() }
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(title, style = txt(16f, FontWeight.Black, Ph.ink), maxLines = 1)
                if (subtitle.isNotEmpty()) {
                    Text(subtitle, style = txt(10.5f, FontWeight.SemiBold, Ph.muted), maxLines = 1)
                }
            }
            Box(Modifier.width(96.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) { trailing() }
            }
        }
        DividerLine()
    }
}

// MARK: - أيقونة قابلة للضغط

@Composable
fun HeaderIcon(icon: ImageVector, tint: Color = Ph.accent, size: Int = 22, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size.dp))
    }
}

// MARK: - نقطة الاتصال في الشريط اللي فوق

@Composable
fun ConnectionDot(session: SessionViewModel, onTap: () -> Unit) {
    val color = when (session.reachable) {
        true -> Ph.good
        false -> Ph.bad
        null -> Ph.muted
    }
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(9.dp))
            .clickable { onTap() },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(color))
    }
}

// MARK: - سحب لتحت للتحديث

@OptIn(androidx.compose.material.ExperimentalMaterialApi::class)
@Composable
fun RefreshBox(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    val state = rememberPullRefreshState(refreshing = refreshing, onRefresh = onRefresh)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .pullRefresh(state)
    ) {
        content()
        PullRefreshIndicator(
            refreshing = refreshing,
            state = state,
            modifier = Modifier.align(Alignment.TopCenter),
            contentColor = Ph.accent
        )
    }
}

// MARK: - هزّة خفيفة

@Composable
fun rememberHaptics(): Haptics {
    val feedback = LocalHapticFeedback.current
    return remember(feedback) {
        Haptics(
            tap = { feedback.performHapticFeedback(HapticFeedbackType.LongPress) },
            success = { feedback.performHapticFeedback(HapticFeedbackType.LongPress) },
            error = { feedback.performHapticFeedback(HapticFeedbackType.LongPress) }
        )
    }
}

class Haptics(
    val tap: () -> Unit,
    val success: () -> Unit,
    val error: () -> Unit
)
