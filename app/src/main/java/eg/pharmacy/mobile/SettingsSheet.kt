package eg.pharmacy.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(session: SessionViewModel, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var busy by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = Ph.bg) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp)
                .padding(bottom = 24.dp)
        ) {
            Text("الإعدادات", style = txt(15f, FontWeight.Bold, Ph.ink))
            Spacer(Modifier.height(10.dp))

            Card {
                Column {
                    SectionLabel("الكمبيوتر المتصل")
                    Spacer(Modifier.height(8.dp))
                    session.api?.let { SettingRow("العنوان", it.base, ltr = true) }
                    if (session.pharmacy.isNotEmpty()) SettingRow("الصيدلية", session.pharmacy)
                    if (session.serverVersion.isNotEmpty()) SettingRow("نسخة البرنامج", session.serverVersion, ltr = true)
                    SettingRow("أنواع الوحدات", "${session.units.size} نوع", ltr = true)
                }
            }

            Spacer(Modifier.height(10.dp))
            GhostButton(
                text = "تحديث بيانات الكمبيوتر",
                icon = Icons.Filled.Refresh,
                loading = busy,
                enabled = !busy,
                onClick = {
                    scope.launch {
                        busy = true
                        session.refreshInfo()
                        busy = false
                    }
                }
            )
            Spacer(Modifier.height(9.dp))
            SoftButton(
                text = "تغيير الكمبيوتر",
                icon = Icons.Filled.ExitToApp,
                onClick = {
                    session.disconnect()
                    onDismiss()
                }
            )

            Spacer(Modifier.height(12.dp))
            Card {
                Column {
                    SectionLabel("عن التطبيق")
                    Spacer(Modifier.height(6.dp))
                    SettingRow("الإصدار", appVersion(context), ltr = true)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "فاتورة بيقرا فواتير Fly اللي عليها ملاحظة، ويعملها فاتورة General على الكمبيوتر ويطبعها على طابعة الصيدلية. الطباعة نفسها بتتنفّذ على الكمبيوتر.",
                        style = txt(12f, FontWeight.Normal, Ph.muted)
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingRow(title: String, value: String, ltr: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, style = txt(12.5f, FontWeight.SemiBold, Ph.muted))
        Spacer(Modifier.width(8.dp))
        Box {
            if (ltr) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(value, style = txt(12.5f, FontWeight.Bold, Ph.ink))
                }
            } else {
                Text(value, style = txt(12.5f, FontWeight.Bold, Ph.ink))
            }
        }
    }
}
