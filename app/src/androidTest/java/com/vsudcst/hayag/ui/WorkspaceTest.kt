package com.vsudcst.hayag.ui

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.vsudcst.hayag.demo.DemoHayagRepository
import com.vsudcst.hayag.journey.*
import com.vsudcst.hayag.ui.theme.HayagTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class WorkspaceTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun workspaceNavigationAcrossTabsAndRoles() {
        val repo = DemoHayagRepository(storageDir = null)
        val summaries = repo.organizationSummaries()
        val officer = summaries[0].organization
        val member = summaries[1].organization
        val choices = JourneyState.Organizations(listOf(officer, member))
        var signedOut = false

        rule.setContent {
            var state by remember { mutableStateOf<JourneyState>(choices) }
            val activeWs = (state as? JourneyState.Selected)?.let { repo.workspaceFor(it.organization.uuid) }
            HayagTheme {
                MainScreen(
                    signInState = SignInState.Authenticated,
                    journeyState = state,
                    organizationSummaries = summaries,
                    activeWorkspace = activeWs,
                    onSelectOrganization = {
                        val ws = requireNotNull(repo.workspaceFor(it.uuid))
                        state = JourneyState.Selected(it, ws.dashboard)
                    },
                    onReloadOrganizations = { state = choices },
                    onSignOut = { signedOut = true },
                )
            }
        }

        rule.onNodeWithText("Choose an organization").assertIsDisplayed()
        rule.onNodeWithText(officer.name).performClick()
        rule.onNodeWithText("₱17,400.00").assertIsDisplayed()

        // Officer sees Review queue shortcut and navigates to Pending filter in Ledger
        rule.onNodeWithText("Open review queue").performClick()
        rule.onNodeWithText("Intramurals Water & Ice").assertIsDisplayed()

        // Budget tab shows only budget categories (no duplicated fines)
        rule.onNodeWithText("Budget").performClick()
        rule.onNodeWithText("Intramurals").assertIsDisplayed()
        rule.onNodeWithText("Outstanding").assertDoesNotExist()

        // Fines tab has its own dedicated home
        rule.onNodeWithText("Fines").performClick()
        rule.onNodeWithText("Outstanding").assertIsDisplayed()
        rule.onNodeWithText("Miguel Torres").assertIsDisplayed()

        // Switch to Member role and confirm officer controls are hidden
        rule.onNodeWithContentDescription("Open menu").performClick()
        rule.onNodeWithText("Switch organization").performClick()
        rule.onNodeWithText(member.name).performClick()
        rule.onNodeWithText("₱8,450.00").assertIsDisplayed()
        rule.onNodeWithText("Add transaction").assertDoesNotExist()
        rule.onNodeWithText("Open review queue").assertDoesNotExist()

        rule.onNodeWithContentDescription("Open menu").performClick()
        rule.onNodeWithText("Sign out").performClick()
        rule.runOnIdle { assertTrue(signedOut) }
    }
}
