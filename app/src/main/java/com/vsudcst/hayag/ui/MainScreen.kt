package com.vsudcst.hayag.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

sealed interface SignInState {
    data object Ready : SignInState
    data object LoadingSession : SignInState
    data object SigningIn : SignInState
    data object Authenticated : SignInState
    data object Cancelled : SignInState
    data class Failed(val message: String) : SignInState
}

@Composable
fun MainScreen(signInState: SignInState = SignInState.Ready, onGoogleSignIn: () -> Unit = {}) {
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Hayag",
                style = MaterialTheme.typography.headlineLarge
            )
            Spacer(modifier = Modifier.height(8.dp))
            when (val state = signInState) {
                SignInState.Ready -> {
                    Text(text = "Welcome to Hayag!")
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(onClick = onGoogleSignIn) { Text("Sign in with Google") }
                }
                SignInState.LoadingSession -> CircularProgressIndicator(
                    modifier = Modifier.semantics { contentDescription = "Restoring session" }
                )
                SignInState.SigningIn -> CircularProgressIndicator(
                    modifier = Modifier.semantics { contentDescription = "Signing in" }
                )
                SignInState.Authenticated -> Text("Signed in with Google")
                SignInState.Cancelled -> {
                    Text("Sign-in was cancelled.")
                    Button(onClick = onGoogleSignIn) { Text("Try again") }
                }
                is SignInState.Failed -> {
                    Text(state.message)
                    Button(onClick = onGoogleSignIn) { Text("Try again") }
                }
            }
        }
    }
}
