package com.g2jackob.tuim

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.g2jackob.tuim.ui.FeatureViewModel
import com.g2jackob.tuim.ui.TuimViewModel
import com.g2jackob.tuim.ui.screens.DetailScreen
import com.g2jackob.tuim.ui.screens.FeaturesScreen
import com.g2jackob.tuim.ui.screens.ListsScreen
import com.g2jackob.tuim.ui.screens.LoginScreen
import com.g2jackob.tuim.ui.theme.TuimTheme
import com.g2jackob.tuim.data.network.RegisterRequest
import java.io.IOException
import kotlinx.coroutines.launch
import retrofit2.HttpException
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    private val appContainer
        get() = (application as TuimApplication).container

    private val viewModel: TuimViewModel by viewModels {
        TuimViewModel.Factory(appContainer.repository)
    }

    private val featureViewModel: FeatureViewModel by viewModels {
        FeatureViewModel.Factory(appContainer.api)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TuimTheme {
                val loggedIn by viewModel.isLoggedIn.collectAsState()
                val lists by viewModel.lists.collectAsState(initial = emptyList())
                val navController = rememberNavController()
                var previousLoggedIn by remember { mutableStateOf(loggedIn) }
                LaunchedEffect(loggedIn) {
                    if (previousLoggedIn && !loggedIn) {
                        navController.navigate("login") {
                            popUpTo(navController.graph.id) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                    previousLoggedIn = loggedIn
                }
                NavHost(
                    navController = navController,
                    startDestination = if (loggedIn) "lists" else "login"
                ) {
                    composable("login") {
                        LoginScreen(
                            viewModel = viewModel,
                            onLogin = ::login,
                            onRegister = { username, firstName, lastName, email, password, complete ->
                                register(
                                    username,
                                    firstName,
                                    lastName,
                                    email,
                                    password,
                                    complete
                                )
                            },
                            onLoggedIn = {
                                navController.navigate("lists") {
                                    popUpTo("login") { inclusive = true }
                                }
                            }
                        )
                    }
                    composable("lists") {
                        ListsScreen(
                            viewModel = viewModel,
                            featureViewModel = featureViewModel,
                            tokenStore = appContainer.tokenStore,
                            onOpenList = { listId -> navController.navigate("list/$listId") },
                            onLogout = viewModel::logout,
                            onOpenFeatures = { navController.navigate("features") },
                            onCopyList = viewModel::copyList
                        )
                    }
                    composable("list/{listId}") { backStackEntry ->
                        val listId = backStackEntry.arguments?.getString("listId").orEmpty()
                        DetailScreen(
                            viewModel = viewModel,
                            featureViewModel = featureViewModel,
                            listId = listId,
                            tokenStore = appContainer.tokenStore,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable("features") {
                        FeaturesScreen(
                            viewModel = featureViewModel,
                            lists = lists,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }

    private fun login(username: String, password: String) {
        viewModel.authStarted()
        lifecycleScope.launch {
            runCatching {
                val config = appContainer.api.getAuthConfig()
                appContainer.tokenStore.saveConfiguration(config.tokenEndpoint, config.clientId)
                appContainer.api.loginWithPassword(
                    tokenEndpoint = config.tokenEndpoint,
                    clientId = config.clientId,
                    username = username.trim(),
                    password = password
                )
            }.onSuccess { tokens ->
                val accessToken = tokens.accessToken
                if (accessToken.isNullOrBlank()) {
                    viewModel.authFailed("Keycloak nie zwrócił tokenu logowania")
                } else {
                    viewModel.completeLogin(accessToken, tokens.refreshToken)
                }
            }.onFailure { error ->
                viewModel.authFailed(authFailureMessage(error, registering = false))
            }
        }
    }

    private fun register(
        username: String,
        firstName: String,
        lastName: String,
        email: String,
        password: String,
        onRegistered: () -> Unit
    ) {
        viewModel.authStarted()
        lifecycleScope.launch {
            runCatching {
                appContainer.api.register(
                    RegisterRequest(
                        username.trim(),
                        firstName.trim(),
                        lastName.trim(),
                        email.trim(),
                        password
                    )
                )
            }.onSuccess { result ->
                viewModel.authFailed(result.detail)
                onRegistered()
            }.onFailure { error ->
                viewModel.authFailed(authFailureMessage(error, registering = true))
            }
        }
    }

    private fun authFailureMessage(error: Throwable, registering: Boolean): String {
        val httpError = error as? HttpException ?: return when (error) {
            is IOException ->
                "Nie można połączyć się z serwerem. Sprawdź Wi-Fi i spróbuj ponownie."
            else -> if (registering) {
                "Nie udało się utworzyć konta. Spróbuj ponownie."
            } else {
                "Nie udało się zalogować. Spróbuj ponownie."
            }
        }
        val retrySeconds = httpError.response()
            ?.headers()
            ?.get("Retry-After")
            ?.toLongOrNull()
        val detail = httpError.response()
            ?.errorBody()
            ?.string()
            ?.let { body ->
                runCatching {
                    val json = JSONObject(body)
                    listOf("detail", "error_description", "error")
                        .firstNotNullOfOrNull { key ->
                            json.optString(key).takeIf { it.isNotBlank() && it != "null" }
                        }
                }.getOrNull()
            }

        return when (httpError.code()) {
            429 -> {
                val wait = retrySeconds?.let {
                    " Spróbuj ponownie za ${((it + 59) / 60).coerceAtLeast(1)} min."
                } ?: " Odczekaj przed kolejną próbą."
                "Zbyt wiele prób ${if (registering) "rejestracji" else "logowania"}.$wait"
            }
            401 -> if (registering) {
                detail ?: "Serwer odrzucił dane rejestracji."
            } else {
                "Nieprawidłowa nazwa użytkownika lub hasło."
            }
            409 -> "Konto z tą nazwą użytkownika lub adresem e-mail już istnieje."
            503 -> detail ?: "Usługa jest chwilowo niedostępna. Spróbuj później."
            else -> detail ?: if (registering) {
                "Nie udało się utworzyć konta. Sprawdź dane."
            } else {
                "Nie udało się zalogować. Spróbuj ponownie."
            }
        }
    }
}
