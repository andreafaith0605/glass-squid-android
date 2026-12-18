package com.vsudcst.hayag.ui

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vsudcst.hayag.journey.HayagApi
import com.vsudcst.hayag.journey.HayagJourney
import com.vsudcst.hayag.journey.HayagSession
import com.vsudcst.hayag.journey.JourneyException
import com.vsudcst.hayag.journey.JourneyProblem
import com.vsudcst.hayag.journey.JourneyState
import com.vsudcst.hayag.journey.Organization
import com.vsudcst.hayag.journey.OrganizationPage
import com.vsudcst.hayag.journey.Pagination
import com.vsudcst.hayag.ui.theme.HayagTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun welcomeScreenShowsAppNameAndMessage() {
        composeTestRule.setContent { HayagTheme { MainScreen() } }
        composeTestRule.onNodeWithText("Hayag").assertIsDisplayed()
        composeTestRule.onNodeWithText("Sign in with Google").assertIsDisplayed()
    }

    @Test
    fun signingInShowsProgress() {
        composeTestRule.setContent { HayagTheme { MainScreen(SignInState.SigningIn) } }
        composeTestRule.onNodeWithContentDescription("Signing in").assertIsDisplayed()
    }

    @Test
    fun authenticatedStateChecksHayagAccess() {
        composeTestRule.setContent { HayagTheme { MainScreen(SignInState.Authenticated) } }
        composeTestRule.onNodeWithText("Checking account").assertIsDisplayed()
    }

    @Test
    fun cancelledStateOffersRetry() {
        composeTestRule.setContent { HayagTheme { MainScreen(SignInState.Cancelled) } }
        composeTestRule.onNodeWithText("Sign-in was cancelled.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Try again").assertIsDisplayed()
    }

    @Test
    fun failureStateShowsSafeMessageAndRetry() {
        composeTestRule.setContent { HayagTheme { MainScreen(SignInState.Failed("Sign-in failed safely.")) } }
        composeTestRule.onNodeWithText("Sign-in failed safely.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Try again").assertIsDisplayed()
    }

    @Test
    fun pendingMembershipStateShowsEmptyMessageAndCheckAgain() {
        var reloaded = false
        composeTestRule.setContent {
            HayagTheme {
                MainScreen(
                    signInState = SignInState.Authenticated,
                    journeyState = JourneyState.PendingMembership,
                    onReloadOrganizations = { reloaded = true },
                )
            }
        }
        composeTestRule.onNodeWithText("No organizations are available for your account yet.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Check again").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithText("Sign out").assertIsDisplayed()
        assertTrue(reloaded)
    }

    @Test
    fun retryableJourneyFailureShowsTryAgainAndSignOut() {
        var retried = false
        composeTestRule.setContent {
            HayagTheme {
                MainScreen(
                    signInState = SignInState.Authenticated,
                    journeyState = JourneyState.Failed(JourneyProblem.UNAVAILABLE),
                    onRetry = { retried = true },
                )
            }
        }
        composeTestRule.onNodeWithText("Hayag is temporarily unavailable. Check your connection and try again.")
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Try again").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithText("Sign out").assertIsDisplayed()
        assertTrue(retried)
    }

    @Test
    fun nonRetryableJourneyFailureHidesTryAgain() {
        composeTestRule.setContent {
            HayagTheme {
                MainScreen(
                    signInState = SignInState.Authenticated,
                    journeyState = JourneyState.Failed(JourneyProblem.ACCESS_DENIED),
                )
            }
        }
        composeTestRule.onNodeWithText("Hayag couldn’t grant access. Check that your Google email is verified.")
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Try again").assertDoesNotExist()
        composeTestRule.onNodeWithText("Sign out").assertIsDisplayed()
    }

    @Test
    fun signInRequiredStateOffersGoogleSignInWithoutSignOut() {
        composeTestRule.setContent {
            HayagTheme {
                MainScreen(
                    signInState = SignInState.Authenticated,
                    journeyState = JourneyState.SignInRequired,
                )
            }
        }
        composeTestRule.onNodeWithText("Sign in to continue.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Sign in with Google").assertIsDisplayed()
        composeTestRule.onNodeWithText("Sign out").assertDoesNotExist()
    }

    @Test
    fun accessibilitySemanticsExposeHeadingAndLiveRegion() {
        composeTestRule.setContent {
            HayagTheme {
                MainScreen(
                    signInState = SignInState.Authenticated,
                    journeyState = JourneyState.NeedsResolution,
                )
            }
        }
        composeTestRule.onNodeWithText("Hayag")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        composeTestRule.onNodeWithText("Your Google account isn’t linked to Hayag yet.")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }

    @Test
    fun signedInUserResolvesAnAccountAndSelectsAndChangesOrganization() {
        val orgA = Organization("12345678-0000-0000-0000-000000000001", "Hayag Test Organization")
        val orgB = Organization("12345678-0000-0000-0000-000000000002", "CSIT Student Council")
        val api = object : HayagApi {
            override suspend fun dashboard(token: String, uuid: String) =
                com.vsudcst.hayag.journey.Dashboard(uuid, 0, 0, 0, 0, 0, 0, 0, 0, emptyList(), "member", emptyList())
            override suspend fun readAccount(token: String) {
                throw JourneyException(JourneyProblem.NO_LINKED_ACCOUNT)
            }

            override suspend fun resolveAccount(token: String) = Unit

            override suspend fun organizations(token: String, page: Int, pageSize: Int) =
                OrganizationPage(listOf(orgA, orgB), Pagination(page, pageSize, 2))
        }
        val session = object : HayagSession {
            override fun accessToken() = "test-access-token"
            override suspend fun refresh() = Unit
            override suspend fun clear() = Unit
            override suspend fun signOut() = Unit
        }
        composeTestRule.setContent {
            HayagTheme {
                val scope = rememberCoroutineScope()
                val journey = remember(scope) { HayagJourney(scope, api, session) }
                val state by journey.state.collectAsState()
                val signedIn = remember { mutableStateOf(false) }
                MainScreen(
                    signInState = if (signedIn.value) SignInState.Authenticated else SignInState.Ready,
                    journeyState = state,
                    onGoogleSignIn = {
                        signedIn.value = true
                        journey.start()
                    },
                    onResolve = journey::resolve,
                    onSelectOrganization = journey::select,
                    onReloadOrganizations = journey::changeOrganization,
                    onSignOut = journey::signOut,
                )
            }
        }

        composeTestRule.onNodeWithText("Sign in with Google").performClick()
        waitFor("Resolve account")
        composeTestRule.onNodeWithText("Resolve account").performClick()
        waitFor(orgA.name)
        composeTestRule.onNodeWithText(orgA.name).performClick()
        waitFor("Fund balance")
        composeTestRule.onNodeWithText(orgA.name + " · Member").assertIsDisplayed()

        composeTestRule.onNodeWithContentDescription("Open menu").performClick()
        composeTestRule.onNodeWithText("Switch organization").performClick()
        waitFor(orgB.name)
        composeTestRule.onNodeWithText(orgB.name).performClick()
        waitFor("Fund balance")
        composeTestRule.onNodeWithText(orgB.name + " · Member").assertIsDisplayed()
    }

    @Test
    fun manyOrganizationsRemainScrollableToSignOut() {
        val items = (1..12).map { index ->
            Organization("12345678-0000-0000-0000-%012d".format(index), "Student Organization $index")
        }
        var selected: Organization? = null
        composeTestRule.setContent {
            HayagTheme {
                MainScreen(
                    signInState = SignInState.Authenticated,
                    journeyState = JourneyState.Organizations(items),
                    onSelectOrganization = { selected = it },
                )
            }
        }
        composeTestRule.onNodeWithText("Student Organization 1").assertIsDisplayed()
        composeTestRule.onNodeWithText("Sign out").assertIsDisplayed()
        composeTestRule.onNodeWithText("Student Organization 12").performScrollTo().performClick()
        assertTrue(selected == items.last())
    }

    private fun waitFor(text: String) {
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
