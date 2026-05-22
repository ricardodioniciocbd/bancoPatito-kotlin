package com.cbd.bancopatitov1.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.cbd.bancopatitov1.security.SessionManager
import com.cbd.bancopatitov1.ui.airtime.AirtimeScreen
import com.cbd.bancopatitov1.ui.apartados.ApartadosScreen
import com.cbd.bancopatitov1.ui.cards.CardsScreen
import com.cbd.bancopatitov1.ui.dashboard.DashboardScreen
import com.cbd.bancopatitov1.ui.deposit.DepositScreen
import com.cbd.bancopatitov1.ui.history.HistoryScreen
import com.cbd.bancopatitov1.ui.login.LoginScreen
import com.cbd.bancopatitov1.ui.profile.ChangePasswordScreen
import com.cbd.bancopatitov1.ui.transfer.TransferScreen
import com.cbd.bancopatitov1.ui.withdraw.WithdrawScreen

/**
 * Routes — Catálogo de rutas de navegación de la app.
 *
 * Las rutas con parámetros usan la sintaxis de Jetpack Navigation:
 *   "history/{idCuenta}" → la llave entre {} es el nombre del argumento
 *
 * Las funciones de conveniencia (transfer(id), history(id), etc.) generan
 * la URL completa para navegar con un ID específico:
 *   Routes.history(3) → "history/3"
 *
 * Esto evita concatenaciones de strings dispersas en el código y centraliza
 * cualquier cambio en el esquema de rutas en este único objeto.
 */
object Routes {
    // Rutas sin parámetros
    const val LOGIN           = "login"
    const val DASHBOARD       = "dashboard"
    const val CHANGE_PASSWORD = "change_password"
    const val CARDS           = "cards"

    // Rutas con parámetro idCuenta (Int)
    // La parte {idCuenta} es el placeholder que Jetpack Navigation reemplaza con el ID real
    const val TRANSFER  = "transfer/{idCuenta}"
    const val DEPOSIT   = "deposit/{idCuenta}"
    const val WITHDRAW  = "withdraw/{idCuenta}"
    const val HISTORY   = "history/{idCuenta}"
    const val APARTADOS = "apartados/{idCuenta}"
    const val AIRTIME   = "airtime/{idCuenta}"

    // Funciones de conveniencia para generar URLs con el ID concreto
    // Ejemplo: Routes.transfer(1) → "transfer/1"
    fun transfer(id: Int)  = "transfer/$id"
    fun deposit(id: Int)   = "deposit/$id"
    fun withdraw(id: Int)  = "withdraw/$id"
    fun history(id: Int)   = "history/$id"
    fun apartados(id: Int) = "apartados/$id"
    fun airtime(id: Int)   = "airtime/$id"
}

/**
 * BancoPatitNavGraph — Grafo de navegación completo de la aplicación.
 *
 * Implementa la navegación tipo "single-activity" de Android Compose:
 *   • Una sola Activity (MainActivity) contiene TODO el NavHost.
 *   • Cada pantalla es un Composable registrado con composable(route) { }.
 *   • La navegación es por rutas de texto, no por intents ni fragmentos.
 *
 * Decisión de pantalla inicial:
 *   Si el usuario ya tiene un token guardado (sessionManager.isLoggedIn()),
 *   arranca en Dashboard para no obligarle a loguearse de nuevo.
 *   Si no hay token, arranca en Login.
 *
 * Gestión de sesión expirada (goLogin):
 *   Todas las pantallas reciben `onUnauthorized` que llama a goLogin().
 *   goLogin() navega a Login limpiando todo el back stack (popUpTo(0))
 *   para que el usuario no pueda volver atrás con el botón Atrás del sistema.
 *
 * @param sessionManager Se usa SOLO para decidir la pantalla inicial.
 *                       Cada ViewModel tiene su propia instancia de SessionManager.
 */
@Composable
fun BancoPatitNavGraph(sessionManager: SessionManager) {
    // navController gestiona el back stack y la navegación entre composables
    val navController: NavHostController = rememberNavController()

    // Decidir la pantalla inicial según si hay sesión activa
    // isLoggedIn() comprueba si existe un token JWT en EncryptedSharedPreferences
    val start = if (sessionManager.isLoggedIn()) Routes.DASHBOARD else Routes.LOGIN

    // Función local para ir al Login y limpiar TODO el back stack.
    // popUpTo(0) { inclusive = true } elimina todos los destinos del back stack,
    // incluyendo el Dashboard. Así el usuario no puede regresar al Dashboard
    // después de un logout o sesión expirada.
    fun goLogin() = navController.navigate(Routes.LOGIN) {
        popUpTo(0) { inclusive = true }
    }

    // NavHost es el contenedor que renderiza el composable correspondiente a la ruta actual
    NavHost(navController = navController, startDestination = start) {

        // ── Login ─────────────────────────────────────────────────────────────
        composable(Routes.LOGIN) {
            LoginScreen(onLoginSuccess = {
                // Navegar al Dashboard y remover Login del back stack
                // (el usuario no debe poder volver al Login con Atrás desde el Dashboard)
                navController.navigate(Routes.DASHBOARD) {
                    popUpTo(Routes.LOGIN) { inclusive = true }
                }
            })
        }

        // ── Dashboard ─────────────────────────────────────────────────────────
        // Pantalla principal: recibe callbacks para navegar a cada operación.
        // Los IDs de cuenta (idCuenta) vienen de la respuesta del endpoint /sync.php
        composable(Routes.DASHBOARD) {
            DashboardScreen(
                onNavigateToTransfer       = { navController.navigate(Routes.transfer(it)) },
                onNavigateToDeposit        = { navController.navigate(Routes.deposit(it)) },
                onNavigateToWithdraw       = { navController.navigate(Routes.withdraw(it)) },
                onNavigateToHistory        = { navController.navigate(Routes.history(it)) },
                onNavigateToApartados      = { navController.navigate(Routes.apartados(it)) },
                onNavigateToAirtime        = { navController.navigate(Routes.airtime(it)) },
                onNavigateToCards          = { navController.navigate(Routes.CARDS) },
                onNavigateToChangePassword = { navController.navigate(Routes.CHANGE_PASSWORD) },
                onLogout                   = { goLogin() } // Logout: limpiar back stack y volver a Login
            )
        }

        // ── Pantallas que requieren idCuenta como argumento ───────────────────
        // NavType.IntType garantiza que el argumento se trate como Int, no como String.
        // Si el argumento falta o es inválido, se usa 0 como valor por defecto.

        composable(
            Routes.TRANSFER,
            arguments = listOf(navArgument("idCuenta") { type = NavType.IntType })
        ) {
            TransferScreen(
                idCuenta = it.arguments?.getInt("idCuenta") ?: 0,
                onBack = { navController.popBackStack() }, // Volver al Dashboard
                onUnauthorized = { goLogin() }             // Token expirado → Login
            )
        }

        composable(
            Routes.DEPOSIT,
            arguments = listOf(navArgument("idCuenta") { type = NavType.IntType })
        ) {
            DepositScreen(
                idCuenta = it.arguments?.getInt("idCuenta") ?: 0,
                onBack = { navController.popBackStack() },
                onUnauthorized = { goLogin() }
            )
        }

        composable(
            Routes.WITHDRAW,
            arguments = listOf(navArgument("idCuenta") { type = NavType.IntType })
        ) {
            WithdrawScreen(
                idCuenta = it.arguments?.getInt("idCuenta") ?: 0,
                onBack = { navController.popBackStack() },
                onUnauthorized = { goLogin() }
            )
        }

        composable(
            Routes.HISTORY,
            arguments = listOf(navArgument("idCuenta") { type = NavType.IntType })
        ) {
            HistoryScreen(
                idCuenta = it.arguments?.getInt("idCuenta") ?: 0,
                onBack = { navController.popBackStack() },
                onUnauthorized = { goLogin() }
            )
        }

        composable(
            Routes.APARTADOS,
            arguments = listOf(navArgument("idCuenta") { type = NavType.IntType })
        ) {
            ApartadosScreen(
                idCuenta = it.arguments?.getInt("idCuenta") ?: 0,
                onBack = { navController.popBackStack() },
                onUnauthorized = { goLogin() }
            )
        }

        composable(
            Routes.AIRTIME,
            arguments = listOf(navArgument("idCuenta") { type = NavType.IntType })
        ) {
            AirtimeScreen(
                idCuenta = it.arguments?.getInt("idCuenta") ?: 0,
                onBack = { navController.popBackStack() },
                onUnauthorized = { goLogin() }
            )
        }

        // ── Pantallas sin idCuenta ────────────────────────────────────────────

        composable(Routes.CHANGE_PASSWORD) {
            ChangePasswordScreen(
                onBack = { navController.popBackStack() },
                onUnauthorized = { goLogin() }
            )
        }

        composable(Routes.CARDS) {
            CardsScreen(
                onBack = { navController.popBackStack() },
                onUnauthorized = { goLogin() }
            )
        }
    }
}
