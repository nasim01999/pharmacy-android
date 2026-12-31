package eg.pharmacy.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            // العربي من اليمين للشمال على مستوى التطبيق كله
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme {
                    App()
                }
            }
        }
    }
}

@Composable
fun App() {
    val session: SessionViewModel = viewModel()
    val invoices: InvoicesViewModel = viewModel()
    val today: TodayViewModel = viewModel()
    val items: ItemsViewModel = viewModel()
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) { session.bootstrap() }

    // قايمة الأصناف بتتجاب مرة واحدة بعد الاتصال
    LaunchedEffect(session.connected) {
        if (session.connected) {
            session.api?.let { items.load(it) }
            // الصلاحيات بتتقرا من الكمبيوتر كل مرة بنفتح
            session.refreshAllow()
        }
    }

    // ولما التطبيق يرجع للشاشة بنحدّثها في الخلفية من غير ما نوقف حاجة
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val api = session.api
        if (api != null) scope.launch { items.load(api, force = true) }
    }

    Box(Modifier.fillMaxSize().background(Ph.bg)) {
        if (session.connected) {
            MainTabs(session, invoices, today, items)
        } else {
            ConnectScreen(session)
        }
    }
}

private val tabRoutes = listOf("today", "memos", "history")

@Composable
private fun MainTabs(
    session: SessionViewModel,
    invoices: InvoicesViewModel,
    today: TodayViewModel,
    items: ItemsViewModel
) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val showBar = route == null || route in tabRoutes

    // الصلاحيات من الكمبيوتر: اليوم والفواتير ممكن يتقفلوا، والسجل مفتوح دايمًا
    val allowToday = session.allow.today
    val allowInvoices = session.allow.invoices
    val startRoute = when {
        allowToday -> "today"
        allowInvoices -> "memos"
        else -> "history"
    }

    // لو صلاحية اتقفلت وإحنا واقفين على تابها، بنروح لأول تاب مسموح
    LaunchedEffect(allowToday, allowInvoices) {
        val stuck = (route == "today" && !allowToday) || (route == "memos" && !allowInvoices)
        if (stuck) nav.navigate(startRoute) { popUpTo(0) }
    }

    fun goTab(target: String) {
        nav.navigate(target) {
            popUpTo(startRoute) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        containerColor = Ph.bg,
        bottomBar = {
            if (showBar) {
                NavigationBar(containerColor = Ph.surface) {
                    if (allowToday) {
                        NavigationBarItem(
                            selected = route == "today",
                            onClick = { goTab("today") },
                            icon = { TabIcon(PhIcons.sun) },
                            label = { Text("اليوم", style = txt(11f, FontWeight.Bold, if (route == "today") Ph.accent else Ph.muted)) }
                        )
                    }
                    if (allowInvoices) {
                        NavigationBarItem(
                            selected = route == "memos",
                            onClick = { goTab("memos") },
                            icon = { TabIcon(PhIcons.doc) },
                            label = { Text("الفواتير", style = txt(11f, FontWeight.Bold, if (route == "memos") Ph.accent else Ph.muted)) }
                        )
                    }
                    NavigationBarItem(
                        selected = route == "history",
                        onClick = { goTab("history") },
                        icon = { TabIcon(Icons.Filled.DateRange) },
                        label = { Text("السجل", style = txt(11f, FontWeight.Bold, if (route == "history") Ph.accent else Ph.muted)) }
                    )
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (!allowToday && !allowInvoices) {
                Banner(
                    BannerKind.WARN,
                    "الجهاز ده مسموح له بالسجل بس. البرنامج على الكمبيوتر مقفّل شاشة اليوم والفواتير.",
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
            NavHost(navController = nav, startDestination = startRoute, modifier = Modifier.fillMaxSize()) {
                composable("today") {
                    TodayScreen(session, today, invoices, onOpenInvoice = { number ->
                        nav.navigate("invoice/$number")
                    }, onOpenReview = { nav.navigate("review") },
                        onOpenFailures = { nav.navigate("failures") })
                }
                composable("review") {
                    ReviewScreen(session, onBack = { nav.popBackStack() })
                }
                composable("failures") {
                    FailuresScreen(session, today, onBack = { nav.popBackStack() })
                }
                composable("memos") {
                    MemosScreen(
                        session = session,
                        invoices = invoices,
                        today = today,
                        items = items,
                        onOpenTicket = { id -> nav.navigate("ticket/$id") },
                        onOpenInvoice = { number -> nav.navigate("invoice/$number") }
                    )
                }
                composable("history") {
                    HistoryScreen(session, invoices, today)
                }
                composable(
                    route = "ticket/{id}",
                    arguments = listOf(navArgument("id") { type = NavType.IntType })
                ) { entry ->
                    val id = entry.arguments?.getInt("id") ?: 0
                    TicketScreen(
                        ticketID = id,
                        session = session,
                        invoices = invoices,
                        onBack = { nav.popBackStack() },
                        onUseInGeneral = { nav.navigate("general/$id") }
                    )
                }
                composable(
                    route = "general/{id}",
                    arguments = listOf(navArgument("id") { type = NavType.IntType })
                ) { entry ->
                    val id = entry.arguments?.getInt("id") ?: 0
                    GeneralEditScreen(
                        ticketID = id,
                        session = session,
                        invoices = invoices,
                        today = today,
                        items = items,
                        onBack = { nav.popBackStack() },
                        onDone = { number ->
                            nav.navigate("done/$number") {
                                popUpTo("memos")
                            }
                        }
                    )
                }
                composable(
                    route = "done/{number}",
                    arguments = listOf(navArgument("number") { type = NavType.IntType })
                ) { entry ->
                    val number = entry.arguments?.getInt("number") ?: 0
                    DoneScreen(
                        number = number,
                        session = session,
                        invoices = invoices,
                        today = today,
                        onBackToList = { nav.popBackStack("memos", inclusive = false) }
                    )
                }
                composable(
                    route = "invoice/{number}",
                    arguments = listOf(navArgument("number") { type = NavType.IntType })
                ) { entry ->
                    val number = entry.arguments?.getInt("number") ?: 0
                    TodayInvoiceScreen(
                        number = number,
                        session = session,
                        today = today,
                        onBack = { nav.popBackStack() },
                        onEdit = { nav.navigate("edit/$number") }
                    )
                }
                composable(
                    route = "edit/{number}",
                    arguments = listOf(navArgument("number") { type = NavType.IntType })
                ) { entry ->
                    val number = entry.arguments?.getInt("number") ?: 0
                    EditInvoiceScreen(
                        number = number,
                        session = session,
                        today = today,
                        items = items,
                        onClose = { nav.popBackStack() }
                    )
                }
            }
        }
    }
}

@Composable
private fun TabIcon(icon: ImageVector) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
}
