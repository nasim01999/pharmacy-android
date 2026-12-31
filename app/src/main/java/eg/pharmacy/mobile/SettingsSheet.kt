package eg.pharmacy.mobile

import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.LaunchedEffect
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
import java.io.File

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
                }
            }

            Spacer(Modifier.height(10.dp))
            UpdateSection()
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


// MARK: - تحديث التطبيق من جوه نفسه

@Composable
private fun UpdateSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var checking by remember { mutableStateOf(false) }
    var checkedOnce by remember { mutableStateOf(false) }
    var release by remember { mutableStateOf<Updater.Release?>(null) }
    var latestName by remember { mutableStateOf("") }
    var percent by remember { mutableStateOf(-1) }
    var file by remember { mutableStateOf<File?>(null) }
    var allowed by remember { mutableStateOf(Updater.canInstall(context)) }
    var error by remember { mutableStateOf<String?>(null) }

    fun check() {
        if (checking) return
        scope.launch {
            checking = true
            error = null
            try {
                val found = Updater.latest(context)
                latestName = found.versionName
                release = if (found.versionCode > Updater.installedCode(context)) found else null
                if (release == null) Updater.clean(context)
            } catch (e: Exception) {
                error = (e as? ApiException)?.message ?: "مش قادر أتحقق من التحديث"
            }
            checking = false
            checkedOnce = true
        }
    }

    fun download() {
        val found = release ?: return
        scope.launch {
            percent = 0
            error = null
            try {
                val target = Updater.download(context, found) { value -> percent = value }
                percent = 100
                val problem = Updater.verify(context, target, found)
                if (problem != null) {
                    error = problem
                    file = null
                    percent = -1
                } else {
                    file = target
                    percent = -1
                    allowed = Updater.canInstall(context)
                }
            } catch (e: Exception) {
                error = (e as? ApiException)?.message ?: "التنزيل فشل. جرّب تاني"
                percent = -1
            }
        }
    }

    LaunchedEffect(Unit) { check() }

    val busyDownloading = percent >= 0
    val state = when {
        checking -> "بيتحقق من التحديث..."
        busyDownloading -> "بينزّل $percent٪"
        file != null && !allowed -> "محتاج تسمح بالتثبيت"
        file != null -> "جاهز للتثبيت"
        release != null -> "فيه تحديث $latestName"
        checkedOnce && error == null -> "آخر نسخة"
        checkedOnce && error != null -> "مش قادر أتحقق"
        else -> "لسه ماتحققناش"
    }
    val stateColor = when {
        file != null || release != null -> Ph.accent
        error != null -> Ph.bad
        else -> Ph.muted
    }

    Card {
        Column {
            SectionLabel("تحديث التطبيق")
            Spacer(Modifier.height(6.dp))
            SettingRow("الحالة", state, ltr = false)
            if (latestName.isNotEmpty()) SettingRow("آخر نسخة على GitHub", latestName, ltr = true)
            error?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, style = txt(11.5f, FontWeight.SemiBold, Ph.bad))
            }
            Spacer(Modifier.height(10.dp))
            when {
                busyDownloading -> {
                    Text(state, style = txt(12.5f, FontWeight.Bold, stateColor))
                    Spacer(Modifier.height(6.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Ph.line)
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(percent.coerceIn(0, 100) / 100f)
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Ph.accent)
                        )
                    }
                }
                file != null && !allowed -> PrimaryButton(text = "اسمح بالتثبيت") {
                    Updater.openInstallSettings(context)
                }
                file != null -> PrimaryButton(text = "ثبّت التحديث") {
                    val target = file ?: return@PrimaryButton
                    if (!Updater.canInstall(context)) {
                        allowed = false
                        Updater.openInstallSettings(context)
                    } else {
                        try {
                            Updater.install(context, target)
                        } catch (e: Exception) {
                            error = "مش قادر أفتح المسطّب: ${e.message ?: ""}"
                        }
                    }
                }
                release != null -> PrimaryButton(text = "تحديث إلى $latestName") { download() }
                else -> SoftButton(
                    text = if (checking) "بيتحقق..." else "تحقق من التحديث",
                    enabled = !checking,
                    loading = checking
                ) { check() }
            }
        }
    }
}
