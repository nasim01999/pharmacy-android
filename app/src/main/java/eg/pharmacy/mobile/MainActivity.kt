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
import androidx.compose.material.icons.filled.ShoppingCart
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
    val sale: SaleViewModel = viewModel()
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) { session.bootstrap() }

    // قايمة الأصناف بتتجاب مرة واحدة بعد الاتصال
    LaunchedEffect(session.connected) {
        if (session.connected) session.api?.let { items.load(it) }
    }

    // ولما التطبيق يرجع للشاشة بنحدّثها في الخلفية من غير ما نوقف حاجة
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val api = session.api
        if (api != null) scope.launch { items.load(api, force = true) }
    }

    Box(Modifier.fillMaxSize().background(Ph.bg)) {
        if (session.connected) {
            MainTabs(session, invoices, today, items, sale)
        } else {
            ConnectScreen(session)
        }
    }
}

private val tabRoutes = listOf("today", "memos", "sale", "history")

@Composable
private fun MainTabs(
    session: SessionViewModel,
    invoices: InvoicesViewModel,
    today: TodayViewModel,
    items: ItemsViewModel,
    sale: SaleViewModel
) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val showBar = route == null || route in tabRoutes

    Scaffold(
        containerColor = Ph.bg,
        bottomBar = {
            if (showBar) {
                NavigationBar(containerColor = Ph.card) {
                    NavigationBarItem(
                        selected = route == "today",
                        onClick = {
                            nav.navigate("today") {
                                popUpTo("today") { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { TabIcon(PhIcons.sun) },
                        label = { Text("اليوم", style = txt(11f, FontWeight.Bold, if (route == "today") Ph.accent else Ph.muted)) }
                    )
                    NavigationBarItem(
                        selected = route == "memos",
                        onClick = {
                            nav.navigate("memos") {
                                popUpTo("today") { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { TabIcon(PhIcons.doc) },
                        label = { Text("الفواتير", style = txt(11f, FontWeight.Bold, if (route == "memos") Ph.accent else Ph.muted)) }
                    )
                    NavigationBarItem(
                        selected = route == "sale",
                        onClick = {
                            nav.navigate("sale") {
                                popUpTo("today") { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { TabIcon(Icons.Filled.ShoppingCart) },
                        label = { Text("بيعة", style = txt(11f, FontWeight.Bold, if (route == "sale") Ph.accent else Ph.muted)) }
                    )
                    NavigationBarItem(
                        selected = route == "history",
                        onClick = {
                            nav.navigate("history") {
                                popUpTo("today") { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { TabIcon(Icons.Filled.DateRange) },
                        label = { Text("السجل", style = txt(11f, FontWeight.Bold, if (route == "history") Ph.accent else Ph.muted)) }
                    )
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            NavHost(navController = nav, startDestination = "today", modifier = Modifier.fillMaxSize()) {
                composable("today") {
                    TodayScreen(session, today, invoices) { number ->
                        nav.navigate("invoice/$number")
                    }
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
                composable("sale") {
                    SaleScreen(session, sale)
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
