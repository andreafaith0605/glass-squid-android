package com.vsudcst.hayag.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vsudcst.hayag.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainScreenTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun welcomeScreenShowsAppNameAndMessage() {
        composeTestRule.onNodeWithText("Hayag").assertIsDisplayed()
        composeTestRule.onNodeWithText("Sign in with Google").assertIsDisplayed()
    }

    @Test
    fun signingInShowsProgress() {
        composeTestRule.setContent { MainScreen(SignInState.SigningIn) }
        composeTestRule.onNodeWithContentDescription("Signing in").assertIsDisplayed()
    }

    @Test
    fun authenticatedStateIsDisplayed() {
        composeTestRule.setContent { MainScreen(SignInState.Authenticated) }
        composeTestRule.onNodeWithText("Signed in with Google").assertIsDisplayed()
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
}
