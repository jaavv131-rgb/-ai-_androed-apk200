package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.remote.AccountProviderType
import com.example.data.remote.AccountSnapshot
import com.example.data.remote.AccountValidation
import com.example.data.remote.LinkedProviderInfo
import com.example.data.remote.RecentLoginRequiredException
import com.example.di.ShamContainer
import com.example.ui.components.AccountStatusCard
import com.example.ui.screens.AuthPortalScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.theme.ShamAITheme
import com.example.viewmodel.MainAppViewModel
import com.example.viewmodel.ShamAuthViewModel
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.GoogleAuthProvider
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
            FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setApplicationId("1:000000000000:android:0000000000000000")
                    .setApiKey("test-api-key")
                    .setProjectId("test-project")
                    .build()
            )
        }
    }

    @Test
    fun `standalone app enforces Google Sign-In as the single authentication provider`() {
        assertEquals(listOf(AccountProviderType.GOOGLE), AccountProviderType.entries)
        val snapshot = AccountSnapshot(
            uid = "google_uid_1",
            displayName = "مستخدم Google",
            email = "user@gmail.com",
            linkedProviders = listOf(
                LinkedProviderInfo(
                    type = AccountProviderType.GOOGLE,
                    providerId = GoogleAuthProvider.PROVIDER_ID,
                    identifier = "user@gmail.com",
                    isLinked = true
                )
            )
        )
        assertEquals(1, snapshot.linkedProviders.count { it.isLinked })
        assertEquals(GoogleAuthProvider.PROVIDER_ID, snapshot.linkedProviders.first().providerId)
    }

    @Test
    fun `AccountValidation error mapper covers Google auth errors cleanly`() {
        val recentLogin = RecentLoginRequiredException()
        assertTrue(AccountValidation.mapAuthException(recentLogin).contains("Google"))

        val collision = FirebaseAuthUserCollisionException("ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL", "Exists")
        assertTrue(AccountValidation.mapAuthException(collision).contains("مرتبط"))

        val notAllowed = FirebaseAuthException("ERROR_OPERATION_NOT_ALLOWED", "Disabled")
        assertTrue(AccountValidation.mapAuthException(notAllowed).contains("غير مفعّل"))

        val disabled = FirebaseAuthException("ERROR_USER_DISABLED", "Disabled")
        assertTrue(AccountValidation.mapAuthException(disabled).contains("تعطيل"))
    }

    @Test
    fun `AccountStatusCard shows Google info and sync actions when signed in`() {
        composeRule.setContent {
            ShamAITheme {
                AccountStatusCard(
                    userEmail = "user@gmail.com",
                    displayName = "أحمد الشامي",
                    isSignedIn = true,
                    onSyncNow = {},
                    onSignOut = {},
                    onAuthSuccess = {}
                )
            }
        }

        composeRule.onNodeWithText("أحمد الشامي").assertIsDisplayed()
        composeRule.onNodeWithText("user@gmail.com").assertIsDisplayed()
        composeRule.onNodeWithTag("sync_now_button").assertIsDisplayed()
        composeRule.onNodeWithTag("sign_out_button").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("google_sign_in_button").fetchSemanticsNodes().size)
    }

    @Test
    fun `AccountStatusCard displays Guest badge and Google Sign-In CTA when signed out`() {
        composeRule.setContent {
            ShamAITheme {
                AccountStatusCard(
                    userEmail = null,
                    displayName = null,
                    isSignedIn = false,
                    onSyncNow = {},
                    onSignOut = {},
                    onAuthSuccess = {}
                )
            }
        }

        composeRule.onNodeWithTag("google_sign_in_button").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("sync_now_button").fetchSemanticsNodes().size)
    }

    @Test
    fun `AuthPortalScreen displays Google-only authentication and continue-as-guest action`() {
        val container = ShamContainer(context)
        val authVm = ShamAuthViewModel(container)
        var continuedAsGuest = false

        composeRule.setContent {
            ShamAITheme {
                AuthPortalScreen(
                    viewModel = authVm,
                    onAuthenticated = {},
                    onBack = { continuedAsGuest = true }
                )
            }
        }

        composeRule.onNodeWithTag("auth_portal_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_google_card").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_portal_google_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_continue_guest_btn").assertIsDisplayed().performClick()
        assertTrue(continuedAsGuest)

        assertEquals(0, composeRule.onAllNodesWithTag("auth_tab_phone").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("auth_tab_email").fetchSemanticsNodes().size)
    }

    @Test
    fun `ProfileScreen renders without guest delete button and opens AccountInfo when signed out`() {
        val container = ShamContainer(context)
        val mainVm = MainAppViewModel(container, currentUserId = null)
        var openedAccountInfo = false

        composeRule.setContent {
            ShamAITheme {
                ProfileScreen(
                    mainViewModel = mainVm,
                    onOpenAgentsHub = {},
                    onOpenFonts = {},
                    onOpenLibrary = {},
                    onOpenAccountInfo = { openedAccountInfo = true },
                    onAuthChanged = {}
                )
            }
        }

        assertEquals(0, composeRule.onAllNodesWithTag("profile_delete_guest_session_btn").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("profile_open_account_info").performClick()
        assertTrue(openedAccountInfo)
    }
}
