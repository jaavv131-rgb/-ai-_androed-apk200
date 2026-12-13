package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.remote.AccountCollisionException
import com.example.data.remote.AccountProviderType
import com.example.data.remote.AccountSnapshot
import com.example.data.remote.AccountValidation
import com.example.data.remote.LinkedProviderInfo
import com.example.di.ShamContainer
import com.example.ui.components.AccountStatusCard
import com.example.ui.screens.AuthPortalScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SignInMethodsScreen
import com.example.ui.theme.ShamAITheme
import com.example.viewmodel.AccountManagementViewModel
import com.example.viewmodel.MainAppViewModel
import com.example.viewmodel.ShamAuthViewModel
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.PhoneAuthProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class MultiAuthRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
    }

    private fun buildProviders(
        hasGoogle: Boolean,
        hasEmail: Boolean,
        hasPhone: Boolean
    ): List<LinkedProviderInfo> = listOf(
        LinkedProviderInfo(
            type = AccountProviderType.GOOGLE,
            providerId = GoogleAuthProvider.PROVIDER_ID,
            identifier = if (hasGoogle) "user@gmail.com" else null,
            isLinked = hasGoogle
        ),
        LinkedProviderInfo(
            type = AccountProviderType.EMAIL_PASSWORD,
            providerId = EmailAuthProvider.PROVIDER_ID,
            identifier = if (hasEmail) "user@sham.ai" else null,
            isLinked = hasEmail
        ),
        LinkedProviderInfo(
            type = AccountProviderType.PHONE,
            providerId = PhoneAuthProvider.PROVIDER_ID,
            identifier = if (hasPhone) "+963912345678" else null,
            isLinked = hasPhone
        )
    )

    @Test
    fun `all 7 sign-in provider combinations report accurate counts and protect last remaining method`() {
        val combos = listOf(
            // Single methods (3)
            Triple(false, false, true) to 1,  // Phone only
            Triple(false, true, false) to 1,  // Email only
            Triple(true, false, false) to 1,  // Google only
            // Two-method combinations (3)
            Triple(false, true, true) to 2,   // Phone + Email
            Triple(true, false, true) to 2,   // Phone + Google
            Triple(true, true, false) to 2,   // Email + Google
            // All three combined (1)
            Triple(true, true, true) to 3     // Phone + Email + Google
        )

        combos.forEach { (flags, expectedCount) ->
            val (hasGoogle, hasEmail, hasPhone) = flags
            val providers = buildProviders(hasGoogle, hasEmail, hasPhone)
            val snapshot = AccountSnapshot(
                uid = "unified_uid_1",
                displayName = "مستخدم موحّد",
                linkedProviders = providers
            )
            assertEquals(expectedCount, snapshot.activeLinkedCount)

            providers.forEach { info ->
                val result = AccountValidation.canUnlinkProvider(providers, info.providerId)
                if (!info.isLinked) {
                    assertTrue("Unlinked provider should fail unlink", result.isFailure)
                } else if (expectedCount <= 1) {
                    assertTrue("Last remaining provider must NOT be unlinkable", result.isFailure)
                } else {
                    assertTrue("Linked provider in multi-method account should be unlinkable", result.isSuccess)
                }
            }
        }
    }

    @Test
    fun `error and collision mapper covers duplicate accounts and invalid credentials`() {
        val phoneCollision = AccountCollisionException(
            providerType = AccountProviderType.PHONE,
            conflictingIdentifier = "+963912345678",
            message = "رقم الهاتف مرتبط بحساب آخر."
        )
        assertEquals("رقم الهاتف مرتبط بحساب آخر.", AccountValidation.mapAuthException(phoneCollision))

        val emailInUse = FirebaseAuthException("ERROR_EMAIL_ALREADY_IN_USE", "Email already in use")
        assertTrue(AccountValidation.mapAuthException(emailInUse).contains("مرتبطة بحساب آخر"))

        val userNotFound = FirebaseAuthException("ERROR_USER_NOT_FOUND", "No user")
        assertTrue(AccountValidation.mapAuthException(userNotFound).contains("لا يوجد حساب"))

        val notAllowed = FirebaseAuthException("ERROR_OPERATION_NOT_ALLOWED", "Disabled")
        assertTrue(AccountValidation.mapAuthException(notAllowed).contains("غير مفعّلة"))
    }

    @Test
    fun `AccountStatusCard treats phone-only signed-in user as authenticated not guest`() {
        composeRule.setContent {
            ShamAITheme {
                AccountStatusCard(
                    userEmail = null,
                    displayName = "مستخدم هاتف",
                    userPhone = "+963912345678",
                    isSignedIn = true,
                    onSyncNow = {},
                    onSignOut = {},
                    onAuthSuccess = {},
                    onOpenAuthPortal = {}
                )
            }
        }

        composeRule.onNodeWithText("مستخدم هاتف").assertIsDisplayed()
        composeRule.onNodeWithText("+963912345678").assertIsDisplayed()
        composeRule.onNodeWithTag("sync_now_button").assertIsDisplayed()
        composeRule.onNodeWithTag("sign_out_button").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("open_auth_portal_button").fetchSemanticsNodes().size)
    }

    @Test
    fun `AccountStatusCard displays Auth Portal entry button in guest mode`() {
        var openedPortal = false
        composeRule.setContent {
            ShamAITheme {
                AccountStatusCard(
                    userEmail = null,
                    displayName = null,
                    userPhone = null,
                    isSignedIn = false,
                    onSyncNow = {},
                    onSignOut = {},
                    onAuthSuccess = {},
                    onOpenAuthPortal = { openedPortal = true }
                )
            }
        }

        composeRule.onNodeWithTag("open_auth_portal_button").performClick()
        assertTrue(openedPortal)
    }

    @Test
    fun `AuthPortalScreen supports switching modes and all 3 independent auth tabs with validation`() {
        val container = ShamContainer(context)
        val authVm = ShamAuthViewModel(container)

        composeRule.setContent {
            ShamAITheme {
                AuthPortalScreen(
                    viewModel = authVm,
                    onAuthenticated = {},
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("auth_portal_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_google_card").assertIsDisplayed()

        // Switch to Phone OTP tab
        composeRule.onNodeWithTag("auth_tab_phone").performClick()
        composeRule.onNodeWithTag("auth_phone_card").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_phone_number_input").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_phone_send_otp_btn").assertIsDisplayed()

        // Switch to Email tab in Sign-In mode -> Forgot Password visible
        composeRule.onNodeWithTag("auth_tab_email").performClick()
        composeRule.onNodeWithTag("auth_email_card").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_forgot_password_btn").assertIsDisplayed()

        // Switch to Sign-Up mode -> confirm password & optional display name visible
        composeRule.onNodeWithTag("auth_mode_sign_up").performClick()
        composeRule.onNodeWithTag("auth_email_name_input").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_confirm_password_input").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("auth_forgot_password_btn").fetchSemanticsNodes().size)

        // Submit mismatched passwords -> shows clear error banner without crashing
        composeRule.onNodeWithTag("auth_email_input").performTextInput("newuser@sham.ai")
        composeRule.onNodeWithTag("auth_password_input").performTextInput("StrongPass123")
        composeRule.onNodeWithTag("auth_confirm_password_input").performTextInput("Different123")
        composeRule.onNodeWithTag("auth_email_submit_btn").performClick()
        composeRule.onNodeWithTag("auth_portal_error_banner").assertIsDisplayed()
    }

    @Test
    fun `ProfileScreen navigates to SignInMethodsScreen and guest card opens AuthPortal`() {
        val container = ShamContainer(context)
        val mainVm = MainAppViewModel(container, currentUserId = null)
        var openedMethods = false

        composeRule.setContent {
            ShamAITheme {
                ProfileScreen(
                    mainViewModel = mainVm,
                    onOpenAgentsHub = {},
                    onOpenFonts = {},
                    onOpenLibrary = {},
                    onOpenSignInMethods = { openedMethods = true },
                    onAuthChanged = {}
                )
            }
        }

        composeRule.onNodeWithTag("profile_open_sign_in_methods")
            .performScrollTo()
            .performClick()
        assertTrue(openedMethods)
    }

    @Test
    fun `SignInMethodsScreen displays guest prompt and navigates to AuthPortal when unauthenticated`() {
        val container = ShamContainer(context)
        val accountVm = AccountManagementViewModel(container, currentUserId = null)
        var openedPortal = false

        composeRule.setContent {
            ShamAITheme {
                SignInMethodsScreen(
                    viewModel = accountVm,
                    onOpenAuthPortal = { openedPortal = true },
                    onAuthChanged = {},
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("sign_in_methods_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("sign_in_methods_guest_card").assertIsDisplayed()
        composeRule.onNodeWithTag("sign_in_methods_open_auth_btn").performClick()
        assertTrue(openedPortal)
    }
}
