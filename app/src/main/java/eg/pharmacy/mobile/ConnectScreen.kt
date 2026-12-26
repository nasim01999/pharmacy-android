package eg.pharmacy.mobile

import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.launch

@Composable
fun ConnectScreen(session: SessionViewModel) {
    var address by remember { mutableStateOf(session.lastAddress) }
    var code by remember { mutableStateOf(session.lastCode) }
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()

    fun submit() {
        scope.launch {
            haptics.tap()
            val ok = session.connect(address, code)
            if (ok) haptics.success() else haptics.error()
        }
    }

    fun handleScan(text: String) {
        val parsed = Format.parseQR(text)
        if (parsed.first.isNotEmpty()) address = parsed.first
        if (parsed.second.isNotEmpty()) code = parsed.second
        if (parsed.first.isNotEmpty() && parsed.second.isNotEmpty()) submit()
    }

    val scanLauncher = rememberLauncherForActivityResult(ScanContract()) { result ->
        val contents = result.contents
        if (!contents.isNullOrBlank()) handleScan(contents)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Ph.bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 28.dp, bottom = 30.dp)
    ) {
        // الهيدر
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(82.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(Ph.accent, Ph.accent2))),
                contentAlignment = Alignment.Center
            ) {
                Text("+", style = txt(42f, FontWeight.Bold, Color.White))
            }
            Spacer(Modifier.height(10.dp))
            Text("فاتورة", style = txt(27f, FontWeight.Black, Ph.ink))
            Spacer(Modifier.height(6.dp))
            Text(
                "فواتير Fly اللي عليها ملاحظة، تتعدّل وتتطبع من الموبايل",
                style = txt(13.5f, FontWeight.Normal, Ph.muted),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
        }

        // كارت الاتصال
        Card(padding = 16) {
            Column {
                FieldLabel("عنوان الكمبيوتر")
                Spacer(Modifier.height(6.dp))
                PhField(
                    value = address,
                    onValueChange = { address = it },
                    placeholder = "192.168.1.5:38770",
                    style = txt(16f, FontWeight.SemiBold),
                    keyboardType = KeyboardType.Uri,
                    ltr = true,
                    imeAction = ImeAction.Next
                )
                Spacer(Modifier.height(14.dp))
                FieldLabel("كود الدخول")
                Spacer(Modifier.height(6.dp))
                PhField(
                    value = code,
                    onValueChange = { code = it },
                    placeholder = "XXXX-XXXX",
                    style = txt(17f, FontWeight.Bold),
                    keyboardType = KeyboardType.Ascii,
                    ltr = true,
                    imeAction = ImeAction.Go,
                    onDone = { submit() }
                )
                Spacer(Modifier.height(14.dp))
                PrimaryButton(
                    text = if (session.connecting) "بجرّب الاتصال..." else "اتصل",
                    enabled = !session.connecting,
                    loading = session.connecting,
                    onClick = { submit() }
                )
            }
        }

        val error = session.error
        if (!error.isNullOrEmpty()) {
            Spacer(Modifier.height(12.dp))
            Banner(kind = BannerKind.BAD, text = error)
        }

        Spacer(Modifier.height(12.dp))
        GhostButton(
            text = "امسح الـ QR من شاشة الكمبيوتر",
            icon = PhIcons.qr,
            onClick = {
                scanLauncher.launch(
                    ScanOptions()
                        .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                        .setPrompt("وجّه الكاميرا على الـ QR اللي في نافذة «الموبايل» جوه البرنامج")
                        .setBeepEnabled(false)
                        .setOrientationLocked(false)
                )
            }
        )

        if (session.saved.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Card(padding = 12) {
                Column {
                    SectionLabel("الكمبيوترات المحفوظة")
                    Spacer(Modifier.height(8.dp))
                    session.saved.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Ph.bg)
                                .clickable {
                                    address = item.base
                                    code = item.token
                                    submit()
                                }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(PhIcons.computer, contentDescription = null, tint = Ph.accent, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (item.name.isEmpty()) item.base else item.name,
                                    style = txt(14f, FontWeight.Bold, Ph.ink),
                                    maxLines = 1
                                )
                                Text(item.base, style = txt(11.5f, FontWeight.Normal, Ph.muted), maxLines = 1)
                            }
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable { session.forget(item) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.Clear, contentDescription = null, tint = Ph.muted, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
