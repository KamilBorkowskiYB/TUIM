package com.g2jackob.tuim.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.g2jackob.tuim.ui.TuimViewModel

@Composable
fun LoginScreen(
    viewModel: TuimViewModel,
    onLogin: (String, String) -> Unit,
    onRegister: (String, String, String, String, String, () -> Unit) -> Unit,
    onLoggedIn: () -> Unit
) {
    val loggedIn by viewModel.isLoggedIn.collectAsState()
    val busy by viewModel.isBusy.collectAsState()
    val message by viewModel.message.collectAsState()
    var username by remember { mutableStateOf("") }
    var firstName by remember { mutableStateOf("") }
    var lastName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordConfirmation by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var registering by remember { mutableStateOf(false) }
    var validationMessage by remember { mutableStateOf("") }

    LaunchedEffect(loggedIn) {
        if (loggedIn) {
            username = ""
            password = ""
            onLoggedIn()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(if (registering) "TUIM - Rejestracja" else "TUIM - Logowanie")
        Text(
            if (registering) "Utwórz konto, aby zacząć korzystać z TUIM."
            else "Zaloguj się do swojego konta.",
            modifier = Modifier.padding(top = 8.dp, bottom = 16.dp)
        )
        OutlinedTextField(
            value = username,
            onValueChange = { username = it },
            label = { Text("Nazwa użytkownika lub e-mail") },
            singleLine = true,
            enabled = !busy,
            modifier = Modifier.fillMaxWidth()
        )
        if (registering) {
            OutlinedTextField(
                value = firstName,
                onValueChange = { firstName = it },
                label = { Text("Imię") },
                singleLine = true,
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )
            OutlinedTextField(
                value = lastName,
                onValueChange = { lastName = it },
                label = { Text("Nazwisko") },
                singleLine = true,
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("Adres e-mail") },
                singleLine = true,
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )
        }
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Hasło") },
            singleLine = true,
            enabled = !busy,
            visualTransformation = if (passwordVisible) {
                VisualTransformation.None
            } else {
                PasswordVisualTransformation()
            },
            trailingIcon = {
                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                    Icon(
                        imageVector = if (passwordVisible) {
                            Icons.Filled.VisibilityOff
                        } else {
                            Icons.Filled.Visibility
                        },
                        contentDescription = if (passwordVisible) {
                            "Ukryj hasło"
                        } else {
                            "Pokaż hasło"
                        }
                    )
                }
            },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        )
        if (registering) {
            OutlinedTextField(
                value = passwordConfirmation,
                onValueChange = { passwordConfirmation = it },
                label = { Text("Powtórz hasło") },
                singleLine = true,
                enabled = !busy,
                visualTransformation = if (passwordVisible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                trailingIcon = {
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(
                            imageVector = if (passwordVisible) {
                                Icons.Filled.VisibilityOff
                            } else {
                                Icons.Filled.Visibility
                            },
                            contentDescription = if (passwordVisible) {
                                "Ukryj hasło"
                            } else {
                                "Pokaż hasło"
                            }
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )
        }
        val visibleMessage = validationMessage.ifBlank { message }
        if (visibleMessage.isNotBlank()) {
            Text(visibleMessage, modifier = Modifier.padding(bottom = 8.dp))
        }
        if (busy) {
            CircularProgressIndicator()
        } else {
            Button(
                onClick = {
                    if (registering) {
                        val validationError = when {
                            username.trim().length < 3 -> "Nazwa użytkownika musi mieć co najmniej 3 znaki."
                            firstName.isBlank() -> "Podaj imię."
                            lastName.isBlank() -> "Podaj nazwisko."
                            !email.contains("@") -> "Podaj prawidłowy adres e-mail."
                            password.length < 8 -> "Hasło musi mieć co najmniej 8 znaków."
                            password != passwordConfirmation -> "Hasła nie są takie same."
                            else -> ""
                        }
                        if (validationError.isNotEmpty()) {
                            validationMessage = validationError
                        } else {
                            validationMessage = ""
                            onRegister(username, firstName, lastName, email, password) {
                                registering = false
                                firstName = ""
                                lastName = ""
                                password = ""
                                passwordConfirmation = ""
                                validationMessage = ""
                            }
                        }
                    } else {
                        onLogin(username, password)
                    }
                },
                enabled = username.isNotBlank() &&
                    password.isNotBlank() &&
                    (!registering || (email.isNotBlank() && passwordConfirmation.isNotBlank())),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            ) {
                Text(if (registering) "Utwórz konto" else "Zaloguj")
            }
        }
        androidx.compose.material3.TextButton(
            enabled = !busy,
            onClick = {
                registering = !registering
                validationMessage = ""
                viewModel.clearMessage()
            },
            modifier = Modifier.padding(top = 8.dp)
        ) {
            Text(if (registering) "Masz już konto? Zaloguj się" else "Nie masz konta? Zarejestruj się")
        }
    }
}
