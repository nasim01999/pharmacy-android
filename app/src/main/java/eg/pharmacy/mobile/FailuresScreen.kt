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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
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
 * أرشيف «فشل القراءة»: الملفات اللي المستخدم شالها من شاشة اليوم.
 * بيتقري من الكمبيوتر، فبتختفي من كل الأجهزة مع بعض.
 */
@Composable
fun FailuresScreen(session: SessionViewModel, today: TodayViewModel, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf("") }

    fun load() {
        val api = session.api ?: return
        scope.launch {
            loading = true
            error = null
            try {
                today.loadArchived(api)
            } catch (e: Exception) {
                error = session.message(e)
            }
            loading = false
        }
    }

    LaunchedEffect(Unit) { load() }

    Column(Modifier.fillMaxSize().background(Ph.bg)) {
        ScreenHeader(
            title = "فشل القراءة",
            subtitle = session.pharmacy,
            leading = { HeaderIcon(Icons.Filled.ArrowBack) { onBack() } },
            trailing = { HeaderIcon(Icons.Filled.Refresh, size = 20) { load() } }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            error?.let { text -> item { Banner(BannerKind.BAD, text) } }

            if (!loading && today.archived.isEmpty()) {
                item { EmptyCard(title = "مفيش فشل متشال", hint = "أي فشل تشيله من شاشة اليوم بيتحفظ هنا.") }
            }

            items(today.archived) { problem ->
                Card(padding = 12) {
                    Column(Modifier.fillMaxWidth()) {
                        Text(problem.file, style = txt(13f, FontWeight.Bold, Ph.ink), maxLines = 2)
                        if (problem.company.isNotEmpty()) {
                            Spacer(Modifier.height(3.dp))
                            Text(problem.company, style = txt(11.5f, FontWeight.SemiBold, Ph.muted), maxLines = 1)
                        }
                        if (problem.reason.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text(problem.reason, style = txt(12f, FontWeight.SemiBold, Ph.bad))
                        }
                        if (problem.time.isNotEmpty() || problem.date.isNotEmpty()) {
                            Spacer(Modifier.height(3.dp))
                            Text(
                                listOf(problem.date, Format.shortTime(problem.time))
                                    .filter { it.isNotEmpty() }
                                    .joinToString(" · "),
                                style = txt(10.5f, FontWeight.Normal, Ph.muted)
                            )
                        }
                        if (problem.dismissedAt.isNotEmpty()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "اتشال ${problem.dismissedAt}",
                                style = txt(10f, FontWeight.Normal, Ph.muted)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        if (busy == problem.key) {
                            SoftButton(text = "بيرجّعه...", enabled = false) {}
                        } else {
                            SoftButton(text = "رجّعه لليوم") {
                                val api = session.api ?: return@SoftButton
                                scope.launch {
                                    busy = problem.key
                                    today.restoreProblem(api, problem) { e -> session.message(e) }
                                    busy = ""
                                    load()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
