package com.example.githubwidget.ui.onboarding

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h640dp")
class OnboardingScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun firstScreenIntroducesTheAppAndAcceptsAUsername() {
        compose.setContent {
            OnboardingScreen(changingAccount = false, onDone = {}, onCancel = {})
        }

        compose.onNodeWithText("GitHub on your home screen").assertExists()
        compose.onNodeWithText("Example widget").assertExists()
        compose.onNodeWithText("Get started", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Find my profile").assertIsNotEnabled()

        compose.onNode(hasSetTextAction()).performTextInput("octocat")

        compose.onNodeWithText("Find my profile").assertIsEnabled()
    }

    @Test fun changingProfileOffersCancelWithoutRepeatingTheIntroduction() {
        var cancelled = false
        compose.setContent {
            OnboardingScreen(changingAccount = true, onDone = {}, onCancel = { cancelled = true })
        }

        compose.onNodeWithText("GitHub on your home screen").assertDoesNotExist()
        compose.onNodeWithText("Change GitHub profile").assertExists()
        compose.onNodeWithContentDescription("Cancel").performClick()
        assertTrue(cancelled)
    }
}
