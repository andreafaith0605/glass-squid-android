package com.vsudcst.hayag.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vsudcst.hayag.R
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
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 28.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                BrandHeader()

                ElevatedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        when (val state = signInState) {
                            SignInState.Ready -> {
                                Text(
                                    text = "Welcome to Hayag!",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    text = "Sign in with your Google account to access your organization workspace.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                PrimaryActionButton(
                                    label = "Sign in with Google",
                                    onClick = onGoogleSignIn,
                                )
                            }
                            SignInState.LoadingSession -> LoadingBlock(
                                label = "Restoring session",
                                progressDescription = "Restoring session",
                            )
                            SignInState.SigningIn -> LoadingBlock(
                                label = "Signing in with Google",
                                progressDescription = "Signing in",
                            )
                            SignInState.Authenticated -> JourneyContent(
                                state = journeyState,
                                onGoogleSignIn = onGoogleSignIn,
                                onResolve = onResolve,
                                onRetry = onRetry,
                                onSelectOrganization = onSelectOrganization,
                                onReloadOrganizations = onReloadOrganizations,
                                onSignOut = onSignOut,
                            )
                            SignInState.Cancelled -> {
                                StatusBanner(
                                    message = "Sign-in was cancelled.",
                                    isError = false,
                                )
                                PrimaryActionButton(
                                    label = "Try again",
                                    onClick = onGoogleSignIn,
                                )
                            }
                            is SignInState.Failed -> {
                                StatusBanner(
                                    message = state.message,
                                    isError = true,
                                )
                                PrimaryActionButton(
                                    label = "Try again",
                                    onClick = onGoogleSignIn,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BrandHeader() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_hayag_mark),
            contentDescription = null,
            modifier = Modifier.size(64.dp),
        )
        Text(
            text = "Hayag",
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = "Transparent student organization finances",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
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
        is JourneyState.Loading -> LoadingBlock(
            label = state.label,
            progressDescription = state.label,
        )
        JourneyState.SigningOut -> LoadingBlock(
            label = "Signing out",
            progressDescription = "Signing out",
        )
        JourneyState.NeedsResolution -> {
            JourneyMessage(
                message = "Your Google account isn’t linked to Hayag yet.",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "Link your verified Google account to check your organization memberships.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            PrimaryActionButton(
                label = "Resolve account",
                onClick = onResolve,
            )
        }
        JourneyState.PendingMembership -> {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    JourneyMessage(
                        message = "No organizations are available for your account yet.",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Text(
                        text = "Ask an organization officer or administrator to add your account, then check again.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            PrimaryActionButton(
                label = "Check again",
                onClick = onReloadOrganizations,
            )
        }
        is JourneyState.Organizations -> {
            JourneyMessage(
                message = if (state.items.size == 1) "Confirm your organization" else "Choose an organization",
                style = MaterialTheme.typography.titleMedium,
            )
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                for (organization in state.items) {
                    OutlinedCard(
                        onClick = { onSelectOrganization(organization) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        colors = CardDefaults.outlinedCardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = organization.name,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "Select",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
        is JourneyState.Selected -> {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                JourneyMessage(
                    message = "Organization selected",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
            Text(
                text = state.organization.name,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Your active workspace is ready for this organization.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            OutlinedButton(
                onClick = onReloadOrganizations,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("Change organization")
            }
        }
        is JourneyState.Failed -> {
            val message = when (state.problem) {
                JourneyProblem.ACCESS_DENIED -> "Hayag couldn’t grant access. Check that your Google email is verified."
                JourneyProblem.IDENTITY_CONFLICT -> "This account couldn’t be linked. Ask your Hayag administrator for help."
                JourneyProblem.NOT_CONFIGURED -> "The Hayag server is not configured on this build."
                JourneyProblem.INVALID_RESPONSE -> "Hayag returned an incomplete response. Please try again."
                else -> "Hayag is temporarily unavailable. Check your connection and try again."
            }
            StatusBanner(message = message, isError = true)
            if (state.problem in setOf(JourneyProblem.UNAVAILABLE, JourneyProblem.INVALID_RESPONSE)) {
                PrimaryActionButton(
                    label = "Try again",
                    onClick = onRetry,
                )
            }
        }
        JourneyState.SignInRequired -> {
            JourneyMessage(
                message = "Sign in to continue.",
                style = MaterialTheme.typography.titleMedium,
            )
            PrimaryActionButton(
                label = "Sign in with Google",
                onClick = onGoogleSignIn,
            )
        }
    }

    if (state !in setOf(JourneyState.SignInRequired, JourneyState.SigningOut) && state !is JourneyState.Loading) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        TextButton(
            onClick = onSignOut,
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text("Sign out")
        }
    }
}

@Composable
private fun PrimaryActionButton(
    label: String,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        shape = RoundedCornerShape(12.dp),
    ) {
        Text(text = label, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun LoadingBlock(
    label: String,
    progressDescription: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        CircularProgressIndicator(
            modifier = Modifier.semantics { contentDescription = progressDescription },
            color = MaterialTheme.colorScheme.primary,
        )
        JourneyMessage(
            message = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StatusBanner(
    message: String,
    isError: Boolean,
) {
    val containerColor = if (isError) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val contentColor = if (isError) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
    ) {
        JourneyMessage(
            message = message,
            style = MaterialTheme.typography.bodyMedium,
            color = contentColor,
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Composable
private fun JourneyMessage(
    message: String,
    modifier: Modifier = Modifier,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyMedium,
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
) {
    Text(
        text = message,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
        style = style,
        color = color,
        textAlign = TextAlign.Center,
    )
}
