package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.ui.theme.TradingDeskTheme
import com.example.viewmodel.TradingDeskViewModel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w1280dp-h800dp-land")
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Trading Desk", appName)
    }

    @Test
    fun `desktop widescreen terminal renders triage and navigation rail`() {
        val viewModel = TradingDeskViewModel()
        composeTestRule.setContent {
            TradingDeskTheme {
                TradingDeskApp(viewModel = viewModel)
            }
        }

        composeTestRule.onNodeWithTag("nav_rail_terminal").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_rail_pipeline").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_rail_workspace").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_rail_agents").assertIsDisplayed()
        composeTestRule.onNodeWithTag("triage_escalate_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("GROK BOT AGENTS // DESKTOP TERMINAL").assertIsDisplayed()

        // Switch to 3-pane Ledger explorer
        composeTestRule.onNodeWithTag("nav_rail_workspace").performClick()
        composeTestRule.onNodeWithText("LEDGER INSPECTOR").assertIsDisplayed()
    }
}
