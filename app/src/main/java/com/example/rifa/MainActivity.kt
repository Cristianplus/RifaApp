package com.example.rifa

import android.content.pm.ApplicationInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var resetSignal by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        // Si el sistema mató el proceso y lo restaura, se descarta el estado guardado: arranca en el tablero.
        val restoredAfterKill = savedInstanceState != null && !processStarted
        processStarted = true
        super.onCreate(if (restoredAfterKill) null else savedInstanceState)
        setContent { RifaTheme { AppRoot(resetSignal) } }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) leftApp = true
    }

    override fun onStart() {
        super.onStart()
        if (leftApp) { leftApp = false; resetSignal++ }
    }

    private companion object {
        var processStarted = false
        var leftApp = false
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RifaApp(vm: RifaViewModel, resetSignal: Int, user: String, onLogout: () -> Unit) {
    val nav = rememberNavController()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val isDebug = remember { (ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0 }
    val appName = stringResource(R.string.app_name)

    val ready by vm.ready.collectAsState()   // los datos guardados se leen en segundo plano
    val participants by vm.participants.collectAsState()
    val payments by vm.payments.collectAsState()
    val groups by vm.groups.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }

    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: "main"
    val isSettingsArea = route == "settings" || route == "cuentas" || route == "calibrate"
    val isDetail = route.startsWith("ticket") || route.startsWith("edit") || route == "add"
    val title = when {
        route == "add" -> "Agregar"
        route == "settings" -> "Configuración"
        route == "cuentas" -> "Cuentas"
        route == "calibrate" -> "Calibrar"
        route.startsWith("ticket") -> "Boleta"
        route.startsWith("edit") -> "Editar"
        else -> appName
    }

    // Al volver a la app desde segundo plano: tablero y búsqueda limpia
    LaunchedEffect(resetSignal) {
        if (resetSignal > 0) {
            drawerState.close()
            nav.popBackStack("main", false)
            query = ""
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                NumbersDrawerContent(
                    participants = participants,
                    payments = payments,
                    query = query,
                    onQueryChange = { query = it },
                    onOpenSettings = {
                        scope.launch { drawerState.close() }
                        nav.navigate("settings") { popUpTo("main"); launchSingleTop = true }
                    },
                    onNumberClick = { n ->
                        scope.launch { drawerState.close() }
                        nav.navigate("ticket/$n") { popUpTo("main") }
                    }
                )
            }
        }
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(title) },
                    navigationIcon = {
                        when {
                            isSettingsArea -> IconButton(onClick = { nav.popBackStack("main", false) }) {
                                Icon(Icons.Default.Home, contentDescription = "Inicio")
                            }
                            isDetail -> IconButton(onClick = { nav.popBackStack() }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Atrás")
                            }
                            else -> IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                Icon(Icons.Default.Menu, contentDescription = "Menú")
                            }
                        }
                    },
                    actions = {
                        if (route == "main") {
                            IconButton(onClick = { scope.launch { shareBoard(ctx, participants.keys.toSet()) } }) {
                                Icon(Icons.Default.Share, contentDescription = "Compartir")
                            }
                        }
                    }
                )
            }
        ) { inner ->
            NavHost(nav, startDestination = "main", modifier = Modifier.padding(inner)) {
                composable("main") {
                    // Se espera a que carguen los datos para dibujar el tablero una sola vez, ya con sus tapas
                    if (ready) BoardScreen(participants, onAdd = { nav.navigate("add") { launchSingleTop = true } })
                }
                composable("add") {
                    FormScreen(vm, originalNumber = null, buttonText = "Agregar") { first ->
                        nav.navigate("ticket/$first") { popUpTo("main") }
                    }
                }
                composable("settings") {
                    SettingsScreen(
                        user = user,
                        showCalibrate = isDebug,
                        onCuentas = { nav.navigate("cuentas") },
                        onCalibrar = { nav.navigate("calibrate") },
                        onLogout = onLogout
                    )
                }
                composable("cuentas") { CuentasScreen(participants, payments) }
                composable("calibrate") { CalibrationScreen() }
                composable("ticket/{n}", arguments = listOf(navArgument("n") { type = NavType.IntType })) { e ->
                    val n = e.arguments!!.getInt("n")
                    TicketScreen(
                        participants = participants,
                        payments = payments,
                        number = n,
                        reservation = reservationOf(n, groups, participants),
                        onEdit = { nav.navigate("edit/$n") },
                        onDelete = { vm.delete(n); nav.popBackStack() },
                        onMarkPaid = { m -> vm.markPaid(n, m) },
                        onMarkPending = { vm.markPending(n) }
                    )
                }
                composable("edit/{n}", arguments = listOf(navArgument("n") { type = NavType.IntType })) { e ->
                    val n = e.arguments!!.getInt("n")
                    FormScreen(vm, originalNumber = n, buttonText = "Guardar") { saved ->
                        nav.navigate("ticket/$saved") { popUpTo("main") }
                    }
                }
            }
        }
    }
}