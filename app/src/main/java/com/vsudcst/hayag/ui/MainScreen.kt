package com.vsudcst.hayag.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import com.vsudcst.hayag.journey.JourneyProblem
import com.vsudcst.hayag.journey.JourneyState
import com.vsudcst.hayag.journey.Organization

sealed interface SignInState {
    data object Ready : SignInState
    data object LoadingSession : SignInState
    data object SigningIn : SignInState
    data object Authenticated : SignInState
    data object Cancelled : SignInState
    data class Failed(val message: String) : SignInState
}

@Composable
fun MainScreen(
    signInState: SignInState = SignInState.Ready,
    onGoogleSignIn: () -> Unit = {},
    journeyState: JourneyState = JourneyState.Loading("Checking account"),
    onResolve: () -> Unit = {},
    onRetry: () -> Unit = {},
    onSelectOrganization: (Organization) -> Unit = {},
    onReloadOrganizations: () -> Unit = {},
    onSignOut: () -> Unit = {},
) {
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Hayag",
                modifier = Modifier.semantics { heading() },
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
                SignInState.Authenticated -> JourneyContent(
                    journeyState, onGoogleSignIn, onResolve, onRetry, onSelectOrganization,
                    onReloadOrganizations, onSignOut,
                )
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

@Composable
private fun JourneyContent(
    state: JourneyState,
    onGoogleSignIn: () -> Unit,
    onResolve: () -> Unit,
    onRetry: () -> Unit,
    onSelectOrganization: (Organization) -> Unit,
    onReloadOrganizations: () -> Unit,
    onSignOut: () -> Unit,
) {
    when (state) {
        is JourneyState.Loading -> {
            CircularProgressIndicator()
            JourneyMessage(state.label)
        }
        JourneyState.SigningOut -> JourneyMessage("Signing out")
        JourneyState.NeedsResolution -> {
            JourneyMessage("Your Google account isn’t linked to Hayag yet.")
            Button(onClick = onResolve) { Text("Resolve account") }
        }
        JourneyState.PendingMembership -> {
            JourneyMessage("No organizations are available for your account yet.")
            Button(onClick = onReloadOrganizations) { Text("Check again") }
        }
        is JourneyState.Organizations -> {
            JourneyMessage(if (state.items.size == 1) "Confirm your organization" else "Choose an organization")
            for (organization in state.items) {
                Button(modifier = Modifier.fillMaxWidth(), onClick = { onSelectOrganization(organization) }) {
                    Text(organization.name)
                }
            }
        }
        is JourneyState.Selected -> {
            JourneyMessage("Organization selected")
            Text(state.organization.name, style = MaterialTheme.typography.headlineSmall)
            TextButton(onClick = onReloadOrganizations) { Text("Change organization") }
        }
        is JourneyState.Failed -> {
            val message = when (state.problem) {
                JourneyProblem.ACCESS_DENIED -> "Hayag couldn’t grant access. Check that your Google email is verified."
                JourneyProblem.IDENTITY_CONFLICT -> "This account couldn’t be linked. Ask your Hayag administrator for help."
                JourneyProblem.NOT_CONFIGURED -> "The Hayag server is not configured on this build."
                JourneyProblem.INVALID_RESPONSE -> "Hayag returned an incomplete response. Please try again."
                else -> "Hayag is temporarily unavailable. Check your connection and try again."
            }
            JourneyMessage(message)
            if (state.problem in setOf(JourneyProblem.UNAVAILABLE, JourneyProblem.INVALID_RESPONSE)) {
                Button(onClick = onRetry) { Text("Try again") }
            }
        }
        JourneyState.SignInRequired -> {
            JourneyMessage("Sign in to continue.")
            Button(onClick = onGoogleSignIn) { Text("Sign in with Google") }
        }
    }
    if (state !in setOf(JourneyState.SignInRequired, JourneyState.SigningOut) && state !is JourneyState.Loading) {
        TextButton(onClick = onSignOut) { Text("Sign out") }
    }
}

@Composable
private fun JourneyMessage(message: String) {
    Text(message, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}
