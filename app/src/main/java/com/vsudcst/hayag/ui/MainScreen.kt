package com.vsudcst.hayag.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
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
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BrandHeader()
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            // Start at the heading after leaving a scrolled organization list.
            key(signInState::class, journeyState::class) {
                BoxWithConstraints(
                    modifier = Modifier
                        .widthIn(max = 960.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 22.dp, vertical = 32.dp),
                ) {
                    val narrow = Modifier.widthIn(max = 540.dp).fillMaxWidth().align(Alignment.TopCenter)
                    if (signInState == SignInState.Authenticated) {
                        Column(narrow, verticalArrangement = Arrangement.spacedBy(20.dp)) {
                            Eyebrow("Organization access")
                            JourneyContent(
                                state = journeyState,
                                onGoogleSignIn = onGoogleSignIn,
                                onResolve = onResolve,
                                onRetry = onRetry,
                                onSelectOrganization = onSelectOrganization,
                                onReloadOrganizations = onReloadOrganizations,
                                onSignOut = onSignOut,
                            )
                        }
                    } else if (maxWidth >= 730.dp) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(36.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Welcome(signInState, onGoogleSignIn, true, Modifier.weight(1f))
                            DashboardPreview(Modifier.weight(1.1f))
                        }
                    } else {
                        Column(narrow, verticalArrangement = Arrangement.spacedBy(32.dp)) {
                            Welcome(signInState, onGoogleSignIn, false)
                            DashboardPreview()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BrandHeader() {
    Row(
        modifier = Modifier.widthIn(max = 960.dp).fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_hayag_mark),
            contentDescription = null,
            modifier = Modifier.size(37.dp),
        )
        Text(
            text = "Hayag",
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.ExtraBold,
        )
    }
}

@Composable
private fun Eyebrow(label: String) {
    Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun Welcome(
    state: SignInState,
    onGoogleSignIn: () -> Unit,
    wide: Boolean,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Eyebrow("Student organization finances")
        Text(
            text = buildAnnotatedString {
                append("Where do your ")
                withStyle(SpanStyle(color = accent)) { append("student funds") }
                append(" go?")
            },
            style = if (wide) MaterialTheme.typography.displayMedium else MaterialTheme.typography.displaySmall,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = "Sign in with Google to find your student organizations and choose which one to open.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        when (state) {
            SignInState.Ready -> PrimaryActionButton("Sign in with Google", onGoogleSignIn)
            SignInState.LoadingSession -> LoadingBlock("Restoring session", "Restoring session")
            SignInState.SigningIn -> LoadingBlock("Signing in with Google", "Signing in")
            SignInState.Cancelled, is SignInState.Failed -> {
                StatusBanner(
                    message = if (state is SignInState.Failed) state.message else "Sign-in was cancelled.",
                    isError = state is SignInState.Failed,
                )
                PrimaryActionButton("Try again", onGoogleSignIn)
            }
            SignInState.Authenticated -> Unit
        }
    }
}

// Only the signed-out landing page shows the website's masked examples.
@Composable
private fun DashboardPreview(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.surfaceVariant,
        border = BorderStroke(1.dp, colors.outlineVariant),
        shadowElevation = 3.dp,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Member dashboard preview", style = MaterialTheme.typography.titleLarge, color = colors.onSurface)
            Surface(shape = MaterialTheme.shapes.medium, color = colors.tertiary) {
                Row(Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
                    for (label in listOf("Fund balance", "Verified expenses")) {
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(label, style = MaterialTheme.typography.bodySmall)
                            Text("₱ ••••", style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
            }
            Text("Example transactions", style = MaterialTheme.typography.labelLarge, color = colors.onSurface)
            Surface(
                shape = MaterialTheme.shapes.small,
                color = colors.surface,
                border = BorderStroke(1.dp, colors.outlineVariant),
            ) {
                Column {
                    PreviewEntry("Outreach transport", "Pending", colors.onSecondaryContainer)
                    HorizontalDivider(color = colors.outlineVariant)
                    PreviewEntry("Workshop materials", "Verified", colors.primary)
                }
            }
        }
    }
}

@Composable
private fun PreviewEntry(name: String, status: String, color: androidx.compose.ui.graphics.Color) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
        Text(status, color = color, style = MaterialTheme.typography.labelMedium)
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
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                text = "Link your verified Google account to check your organization memberships.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            PrimaryActionButton(
                label = "Resolve account",
                onClick = onResolve,
            )
        }
        JourneyState.PendingMembership -> {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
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
                style = MaterialTheme.typography.headlineSmall,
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
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        colors = CardDefaults.outlinedCardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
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
                                modifier = Modifier.weight(1f).padding(end = 12.dp),
                            )
                            Text(
                                text = "Select →",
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
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.tertiary,
            ) {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    JourneyMessage(
                        message = "Organization selected",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onTertiary,
                    )
                    Text(
                        text = state.organization.name,
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.semantics { heading() },
                    )
                }
            }
            PrimaryActionButton("Change organization", onReloadOrganizations)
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
                style = MaterialTheme.typography.headlineSmall,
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
        shape = MaterialTheme.shapes.small,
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
        shape = MaterialTheme.shapes.medium,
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
    )
}
