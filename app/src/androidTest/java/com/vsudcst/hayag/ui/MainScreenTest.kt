package com.vsudcst.hayag.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vsudcst.hayag.journey.HayagApi
import com.vsudcst.hayag.journey.HayagJourney
import com.vsudcst.hayag.journey.HayagSession
import com.vsudcst.hayag.journey.JourneyException
import com.vsudcst.hayag.journey.JourneyProblem
import com.vsudcst.hayag.journey.Organization
import com.vsudcst.hayag.journey.OrganizationPage
import com.vsudcst.hayag.journey.Pagination
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun welcomeScreenShowsAppNameAndMessage() {
        composeTestRule.setContent { MainScreen() }
        composeTestRule.onNodeWithText("Hayag").assertIsDisplayed()
        composeTestRule.onNodeWithText("Sign in with Google").assertIsDisplayed()
    }

    @Test
    fun signingInShowsProgress() {
        composeTestRule.setContent { MainScreen(SignInState.SigningIn) }
        composeTestRule.onNodeWithContentDescription("Signing in").assertIsDisplayed()
    }

    @Test
    fun authenticatedStateChecksHayagAccess() {
        composeTestRule.setContent { MainScreen(SignInState.Authenticated) }
        composeTestRule.onNodeWithText("Checking account").assertIsDisplayed()
    }

    @Test
    fun cancelledStateOffersRetry() {
        composeTestRule.setContent { MainScreen(SignInState.Cancelled) }
        composeTestRule.onNodeWithText("Sign-in was cancelled.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Try again").assertIsDisplayed()
    }

    @Test
    fun failureStateShowsSafeMessageAndRetry() {
        composeTestRule.setContent { MainScreen(SignInState.Failed("Sign-in failed safely.")) }
        composeTestRule.onNodeWithText("Sign-in failed safely.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Try again").assertIsDisplayed()
    }

    @Test
    fun signedInUserResolvesAnAccountAndSelectsAnOrganization() {
        val organization = Organization("12345678-0000-0000-0000-000000000001", "Hayag Test Organization")
        val api = object : HayagApi {
            override suspend fun readAccount(token: String) {
                throw JourneyException(JourneyProblem.NO_LINKED_ACCOUNT)
            }

            override suspend fun resolveAccount(token: String) = Unit

            override suspend fun organizations(token: String, page: Int, pageSize: Int) =
                OrganizationPage(listOf(organization), Pagination(page, pageSize, 1))
        }
        val session = object : HayagSession {
            override fun accessToken() = "test-access-token"
            override suspend fun refresh() = Unit
            override suspend fun clear() = Unit
            override suspend fun signOut() = Unit
        }
        composeTestRule.setContent {
            val scope = rememberCoroutineScope()
            val journey = remember(scope) { HayagJourney(scope, api, session) }
            val state by journey.state.collectAsState()
            val signedIn = remember { androidx.compose.runtime.mutableStateOf(false) }
            MainScreen(
                signInState = if (signedIn.value) SignInState.Authenticated else SignInState.Ready,
                journeyState = state,
                onGoogleSignIn = {
                    signedIn.value = true
                    journey.start()
                },
                onResolve = journey::resolve,
                onSelectOrganization = journey::select,
            )
        }

        composeTestRule.onNodeWithText("Sign in with Google").performClick()
        waitFor("Resolve account")
        composeTestRule.onNodeWithText("Resolve account").performClick()
        waitFor(organization.name)
        composeTestRule.onNodeWithText(organization.name).performClick()
        waitFor("Organization selected")
        composeTestRule.onNodeWithText(organization.name).assertIsDisplayed()
    }

    private fun waitFor(text: String) {
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
