package com.ovium.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.ovium.app.data.remote.ApiClient
import com.ovium.app.ui.home.HomeScreen
import com.ovium.app.ui.inventario.FichaAnimalScreen
import com.ovium.app.ui.inventario.InventarioScreen
import com.ovium.app.ui.login.LoginScreen

private const val LOGIN = "login"

/** Va al login y borra el historial, para que "atrás" no regrese a pantallas con sesión. */
private fun NavHostController.irAlLogin() {
    navigate(LOGIN) {
        popUpTo(graph.id) { inclusive = true }
        launchSingleTop = true
    }
}

@Composable
fun OviumNavHost(
    navController: NavHostController = rememberNavController()
) {
    val destinoInicial = remember {
        if (ApiClient.tokenGuardado() != null) Routes.INICIO else LOGIN
    }

    // Si la API rechaza el token (sesión vencida), se regresa al login desde cualquier pantalla.
    val requiereLogin by ApiClient.requiereLogin.collectAsStateWithLifecycle()
    LaunchedEffect(requiereLogin) {
        if (requiereLogin && navController.currentDestination?.route != LOGIN) {
            navController.irAlLogin()
        }
    }

    NavHost(navController = navController, startDestination = destinoInicial) {
        composable(LOGIN) {
            LoginScreen(
                onLoginSuccess = {
                    navController.navigate(Routes.INICIO) {
                        popUpTo(LOGIN) { inclusive = true }
                    }
                }
            )
        }

        composable(Routes.INICIO) {
            HomeScreen(
                onInventario = { navController.navigate(Routes.INVENTARIO) },
                onCerrarSesion = {
                    ApiClient.cerrarSesion()
                    navController.irAlLogin()
                }
            )
        }

        composable(Routes.INVENTARIO) {
            InventarioScreen(
                onAnimal = { id -> navController.navigate(Routes.fichaAnimal(id)) },
                onVolver = { navController.popBackStack() }
            )
        }

        composable(Routes.FICHA_ANIMAL) { entrada ->
            val id = requireNotNull(entrada.arguments?.getString("animalId"))
            FichaAnimalScreen(
                animalId = id,
                onVolver = { navController.popBackStack() }
            )
        }
    }
}
