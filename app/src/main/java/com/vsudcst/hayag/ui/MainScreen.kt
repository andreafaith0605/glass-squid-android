package com.vsudcst.hayag.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.unit.sp
import com.vsudcst.hayag.R
import com.vsudcst.hayag.demo.DemoActionResult
import com.vsudcst.hayag.demo.OrgWorkspace
import com.vsudcst.hayag.demo.OrganizationSummary
import com.vsudcst.hayag.journey.DemoFeedback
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

data class WorkspaceActions(
    val onRecordTransaction: (
        orgUuid: String,
        income: Boolean,
        description: String,
        category: String,
        payee: String,
        amountCentavos: Long,
        receiptNumber: String,
        receiptIssuer: String,
        onComplete: (DemoActionResult) -> Unit,
    ) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
    val onVerifyTransaction: (orgUuid: String, txId: String, onComplete: (DemoActionResult) -> Unit) -> Unit = { _, _, _ -> },
    val onRejectTransaction: (orgUuid: String, txId: String, reason: String, onComplete: (DemoActionResult) -> Unit) -> Unit = { _, _, _, _ -> },
    val onVoidTransaction: (orgUuid: String, txId: String, reason: String, onComplete: (DemoActionResult) -> Unit) -> Unit = { _, _, _, _ -> },
    val onRecordFine: (orgUuid: String, member: String, reason: String, amountCentavos: Long, onComplete: (DemoActionResult) -> Unit) -> Unit = { _, _, _, _, _ -> },
    val onMarkFinePaid: (orgUuid: String, fineId: String, onComplete: (DemoActionResult) -> Unit) -> Unit = { _, _, _ -> },
    val onResetDemoData: () -> Unit = {},
    val onDismissFeedback: () -> Unit = {},
)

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
    organizationSummaries: List<OrganizationSummary> = emptyList(),
    activeWorkspace: OrgWorkspace? = null,
    feedback: DemoFeedback? = null,
    workspaceActions: WorkspaceActions = WorkspaceActions(),
) {
    if (signInState == SignInState.Authenticated &&
        (journeyState is JourneyState.Organizations || journeyState is JourneyState.Selected)
    ) {
        Workspace(
            state = journeyState,
            summaries = organizationSummaries,
            activeWorkspace = activeWorkspace,
            feedback = feedback,
            select = onSelectOrganization,
            switch = onReloadOrganizations,
            signOut = onSignOut,
            refresh = onRetry,
            actions = workspaceActions,
        )
        return
    }
    Scaffold(
        containerColor = HayagPalette.Surface,
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BrandHeader()
            HorizontalDivider(color = HayagPalette.Border)
            key(signInState::class, journeyState::class) {
                BoxWithConstraints(
                    modifier = Modifier
                        .widthIn(max = 920.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 28.dp),
                ) {
                    val narrow = Modifier
                        .widthIn(max = 500.dp)
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                    if (signInState == SignInState.Authenticated) {
                        Column(narrow, verticalArrangement = Arrangement.spacedBy(18.dp)) {
                            Eyebrow("Organization access")
                            JourneyContent(
                                state = journeyState,
                                onGoogleSignIn = onGoogleSignIn,
                                onResolve = onResolve,
                                onRetry = onRetry,
                                onReloadOrganizations = onReloadOrganizations,
                                onSignOut = onSignOut,
                            )
                        }
                    } else if (maxWidth >= 730.dp) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(36.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Welcome(signInState, onGoogleSignIn, wide = true, modifier = Modifier.weight(1f))
                            LedgerSnapshotPreview(Modifier.weight(1f))
                        }
                    } else {
                        Column(narrow, verticalArrangement = Arrangement.spacedBy(24.dp)) {
                            WelcomeHeadline(wide = false)
                            LedgerSnapshotPreview()
                            SignInActionBlock(signInState, onGoogleSignIn)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun BrandHeader(trailing: (@Composable () -> Unit)? = null) {
    Row(
        modifier = Modifier
            .widthIn(max = 920.dp)
            .fillMaxWidth()
            .height(58.dp)
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_hayag_mark),
                contentDescription = null,
                modifier = Modifier.size(30.dp),
            )
            Text(
                text = "Hayag",
                modifier = Modifier.semantics { heading() },
                fontSize = 20.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp,
                color = HayagPalette.Ink,
            )
        }
        trailing?.invoke()
    }
}

@Composable
private fun Eyebrow(label: String) {
    Text(
        text = label,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold,
        color = HayagPalette.Teal,
    )
}

@Composable
private fun Welcome(
    state: SignInState,
    onGoogleSignIn: () -> Unit,
    wide: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        WelcomeHeadline(wide = wide)
        SignInActionBlock(state, onGoogleSignIn)
    }
}

@Composable
private fun WelcomeHeadline(wide: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Eyebrow("Student organization finances")
        Text(
            text = buildAnnotatedString {
                append("Where do your ")
                withStyle(SpanStyle(color = HayagPalette.Teal)) { append("student funds") }
                append(" go?")
            },
            fontSize = if (wide) 40.sp else 30.sp,
            lineHeight = if (wide) 46.sp else 36.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.9).sp,
            color = HayagPalette.Ink,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = "Track organization budgets, expenses, and receipts in one simple place.",
            fontSize = 15.sp,
            lineHeight = 22.sp,
            color = HayagPalette.InkSecondary,
        )
    }
}

@Composable
private fun SignInActionBlock(
    state: SignInState,
    onGoogleSignIn: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
        if (state == SignInState.Ready || state == SignInState.Cancelled || state is SignInState.Failed) {
            Text(
                text = "Sign in with your Google account to explore sample organizations.",
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = HayagPalette.InkMuted,
            )
        }
    }
}

@Composable
private fun LedgerSnapshotPreview(modifier: Modifier = Modifier) {
    LedgerPanel(modifier = modifier, color = HayagPalette.Canvas) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = ControlRadius,
                color = HayagPalette.LedgerTeal,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Fund balance", fontSize = 12.sp, color = Color.White.copy(alpha = 0.8f))
                        TabularText("₱ ••••••", fontSize = 18.sp, color = Color.White)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Verified expenses", fontSize = 12.sp, color = Color.White.copy(alpha = 0.8f))
                        TabularText("₱ ••••••", fontSize = 18.sp, color = Color.White)
                    }
                }
            }
            LedgerPanel(color = HayagPalette.Surface) {
                PreviewEntry("Intramurals Water & Ice", "Intramurals · OR-4821", "Pending", HayagPalette.PendingInk)
                HorizontalDivider(color = HayagPalette.Border)
                PreviewEntry("Organization Shirts Printing", "Merchandise · OR-4765", "Verified", HayagPalette.Teal)
            }
        }
    }
}

@Composable
private fun PreviewEntry(title: String, meta: String, status: String, statusTint: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = HayagPalette.Ink)
            Text(meta, fontSize = 12.sp, color = HayagPalette.InkMuted)
        }
        Text(status, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = statusTint)
    }
}

@Composable
private fun JourneyContent(
    state: JourneyState,
    onGoogleSignIn: () -> Unit,
    onResolve: () -> Unit,
    onRetry: () -> Unit,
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
                color = HayagPalette.InkSecondary,
            )
            PrimaryActionButton(label = "Resolve account", onClick = onResolve)
        }
        JourneyState.PendingMembership -> {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = ControlRadius,
                color = HayagPalette.PendingBg,
                border = BorderStroke(1.dp, HayagPalette.PendingInk.copy(alpha = 0.2f)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    JourneyMessage(
                        message = "No organizations are available for your account yet.",
                        style = MaterialTheme.typography.titleSmall,
                        color = HayagPalette.PendingInk,
                    )
                    Text(
                        text = "Ask an organization officer or administrator to add your account, then check again.",
                        style = MaterialTheme.typography.bodySmall,
                        color = HayagPalette.InkSecondary,
                    )
                }
            }
            PrimaryActionButton(label = "Check again", onClick = onReloadOrganizations)
        }
        is JourneyState.Organizations, is JourneyState.Selected -> return
        is JourneyState.Failed -> {
            val message = when (state.problem) {
                JourneyProblem.UNAUTHORIZED_TESTER ->
                    "Your account is not authorized to access the application during the testing phase."
                JourneyProblem.ACCESS_DENIED -> "Hayag couldn’t grant access. Check that your Google email is verified."
                JourneyProblem.IDENTITY_CONFLICT -> "This account couldn’t be linked. Ask your Hayag administrator for help."
                JourneyProblem.NOT_CONFIGURED -> "The Hayag server is not configured on this build."
                JourneyProblem.INVALID_RESPONSE -> "Hayag returned an incomplete response. Please try again."
                else -> "Hayag is temporarily unavailable. Check your connection and try again."
            }
            StatusBanner(message = message, isError = true)
            if (state.problem in setOf(JourneyProblem.UNAVAILABLE, JourneyProblem.INVALID_RESPONSE)) {
                PrimaryActionButton(label = "Try again", onClick = onRetry)
            }
        }
        JourneyState.SignInRequired -> {
            JourneyMessage(
                message = "Sign in to continue.",
                style = MaterialTheme.typography.headlineSmall,
            )
            PrimaryActionButton(label = "Sign in with Google", onClick = onGoogleSignIn)
        }
    }

    if (state !in setOf(JourneyState.SignInRequired, JourneyState.SigningOut) && state !is JourneyState.Loading) {
        Spacer(Modifier.height(4.dp))
        HorizontalDivider(color = HayagPalette.Border)
        TextButton(
            onClick = onSignOut,
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text("Sign out", color = HayagPalette.InkSecondary)
        }
    }
}

@Composable
internal fun PrimaryActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        shape = ControlRadius,
        colors = ButtonDefaults.buttonColors(
            containerColor = HayagPalette.Teal,
            contentColor = Color.White,
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
    ) {
        Text(text = label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun LoadingBlock(
    label: String,
    progressDescription: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CircularProgressIndicator(
            modifier = Modifier.semantics { contentDescription = progressDescription },
            color = HayagPalette.Teal,
            strokeWidth = 2.5.dp,
        )
        JourneyMessage(
            message = label,
            style = MaterialTheme.typography.bodyMedium,
            color = HayagPalette.InkSecondary,
        )
    }
}

@Composable
internal fun StatusBanner(
    message: String,
    isError: Boolean,
) {
    val containerColor = if (isError) HayagPalette.DangerBg else HayagPalette.Canvas
    val contentColor = if (isError) HayagPalette.Danger else HayagPalette.InkSecondary
    val borderColor = if (isError) HayagPalette.Danger.copy(alpha = 0.25f) else HayagPalette.Border
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = ControlRadius,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        JourneyMessage(
            message = message,
            style = MaterialTheme.typography.bodyMedium,
            color = contentColor,
            modifier = Modifier.padding(14.dp),
        )
    }
}

@Composable
private fun JourneyMessage(
    message: String,
    modifier: Modifier = Modifier,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = HayagPalette.Ink,
) {
    Text(
        text = message,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
        style = style,
        color = color,
    )
}
