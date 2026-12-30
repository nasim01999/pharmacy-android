package eg.pharmacy.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * شاشة المراجعة (السيرفر 1.1.29+): الفواتير اللي محتاجة مراجعة، وكل واحدة ليها «تم».
 */
@Composable
fun ReviewScreen(session: SessionViewModel, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    var items by remember { mutableStateOf<List<ReviewEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var busyNumber by remember { mutableStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf<String?>(null) }

    fun load(quiet: Boolean = false) {
        val api = session.api ?: return
        scope.launch {
            if (!quiet) loading = true
            try {
                items = api.reviewList()
                error = null
            } catch (e: Exception) {
                error = session.message(e)
            }
            loading = false
        }
    }

    fun markDone(number: Int) {
        val api = session.api ?: return
        scope.launch {
            busyNumber = number
            note = null
            try {
                api.reviewDone(number)
                haptics.success()
                note = "تمت مراجعة #$number"
                load(quiet = true)
            } catch (e: Exception) {
                haptics.error()
                error = session.message(e)
            }
            busyNumber = 0
        }
    }

    LaunchedEffect(Unit) { load() }

    Column(Modifier.fillMaxSize().background(Ph.bg)) {
        ScreenHeader(
            title = "مراجعة",
            subtitle = session.pharmacy,
            leading = { HeaderIcon(Icons.Filled.ArrowBack) { onBack() } },
            trailing = { HeaderIcon(Icons.Filled.Refresh, size = 20) { load() } }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            error?.let { text -> item { Banner(BannerKind.BAD, text) } }
            note?.let { text -> item { Banner(BannerKind.OK, text) } }

            if (loading) {
                item {
                    Row(Modifier.fillMaxWidth().padding(top = 30.dp), horizontalArrangement = Arrangement.Center) {
                        CircularProgressIndicator(color = Ph.accent)
                    }
                }
            } else if (items.isEmpty()) {
                item { EmptyCard(title = "مفيش فواتير محتاجة مراجعة") }
            } else {
                items(items, key = { it.number }) { entry ->
                    Card(padding = 12) {
                        Column(Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                NumberBadge("#${entry.number}")
                                Spacer(Modifier.width(7.dp))
                                Text(
                                    if (entry.patient.isEmpty()) "بدون اسم" else entry.patient,
                                    style = txt(14f, FontWeight.Bold, Ph.ink),
                                    maxLines = 1
                                )
                                Spacer(Modifier.weight(1f))
                                if (entry.date.isNotEmpty()) {
                                    Text(entry.date, style = txt(10.5f, FontWeight.Normal, Ph.muted), maxLines = 1)
                                }
                            }
                            if (entry.company.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                Text(entry.company, style = txt(11.5f, FontWeight.SemiBold, Ph.muted), maxLines = 1)
                            }
                            if (entry.approvalNo.isNotEmpty()) {
                                Spacer(Modifier.height(2.dp))
                                Text("موافقة ${entry.approvalNo}", style = txt(10.5f, FontWeight.Normal, Ph.muted), maxLines = 1)
                            }
                            if (entry.reasons.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    entry.reasons.joinToString(" · "),
                                    style = txt(12f, FontWeight.SemiBold, Ph.warn)
                                )
                            }
                            Spacer(Modifier.height(9.dp))
                            if (busyNumber == entry.number) {
                                SoftButton(text = "بيسجّل...", enabled = false) {}
                            } else {
                                SoftButton(text = "تم") { markDone(entry.number) }
                            }
                        }
                    }
                }
            }
        }
    }
}
