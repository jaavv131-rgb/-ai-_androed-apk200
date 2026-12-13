package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.remote.AccountProviderType
import com.example.data.remote.AccountValidation
import com.example.data.remote.LinkedProviderInfo
import com.example.di.ShamContainer
import com.example.ui.screens.AccountInfoScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.theme.ShamAITheme
import com.example.viewmodel.AccountManagementViewModel
import com.example.viewmodel.MainAppViewModel
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class AccountManagementRobolectricTest {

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

    @Test
    fun `username, email, password, and display name validations enforce security invariants`() {
        assertTrue(AccountValidation.validateDisplayName("أحمد الشامي").isSuccess)
        assertTrue(AccountValidation.validateDisplayName("أ").isFailure)

        val validUser = AccountValidation.validateUsername("@Ahmad_Sham.99").getOrThrow()
        assertEquals("Ahmad_Sham.99", validUser.first)
        assertEquals("ahmad_sham.99", validUser.second)

        assertTrue(AccountValidation.validateUsername("ab").isFailure)
        assertTrue(AccountValidation.validateUsername("user name!").isFailure)
        assertTrue(AccountValidation.validateUsername(".ahmad").isFailure)
        assertTrue(AccountValidation.validateUsername("ahmad..sham").isFailure)

        assertEquals("user@sham.ai", AccountValidation.validateEmail(" USER@Sham.AI ").getOrThrow())
        assertTrue(AccountValidation.validateEmail("not-an-email").isFailure)

        assertTrue(AccountValidation.validatePasswordChange("StrongPass123", "StrongPass123", "OldPass000").isSuccess)
        assertTrue(AccountValidation.validatePasswordChange("1234567", "1234567", "OldPass").isFailure)
        assertTrue(AccountValidation.validatePasswordChange("StrongPass123", "Mismatch123", "OldPass").isFailure)
        assertTrue(AccountValidation.validatePasswordChange("SamePass123", "SamePass123", "SamePass123").isFailure)
    }

    @Test
    fun `unlink provider protection forbids removing the last remaining sign-in method`() {
        val singleGoogle = listOf(
            LinkedProviderInfo(AccountProviderType.GOOGLE, "google.com", "a@gmail.com", isLinked = true),
            LinkedProviderInfo(AccountProviderType.EMAIL_PASSWORD, "password", null, isLinked = false),
            LinkedProviderInfo(AccountProviderType.PHONE, "phone", null, isLinked = false)
        )
        assertTrue(AccountValidation.canUnlinkProvider(singleGoogle, "google.com").isFailure)
        assertTrue(AccountValidation.canUnlinkProvider(singleGoogle, "password").isFailure)

        val twoProviders = listOf(
            LinkedProviderInfo(AccountProviderType.GOOGLE, "google.com", "a@gmail.com", isLinked = true),
            LinkedProviderInfo(AccountProviderType.EMAIL_PASSWORD, "password", "a@gmail.com", isLinked = true),
            LinkedProviderInfo(AccountProviderType.PHONE, "phone", null, isLinked = false)
        )
        assertTrue(AccountValidation.canUnlinkProvider(twoProviders, "google.com").isSuccess)
        assertTrue(AccountValidation.canUnlinkProvider(twoProviders, "password").isSuccess)
    }

    @Test
    fun `device session epoch detects remote sign out from other devices`() = runBlocking {
        val container = ShamContainer(context)
        container.settingsStore.clearDeviceSessionEpoch()

        // First sign-in baseline adopts remote epoch = 2 without signing out
        val initialInvalidated = container.accountManagementRepository.checkAndSyncLocalSessionEpoch(2L, "uid_1")
        assertFalse(initialInvalidated)
        assertEquals(2L, container.settingsStore.settingsFlow.first().deviceSessionEpoch)

        // Same epoch does not sign out
        assertFalse(container.accountManagementRepository.checkAndSyncLocalSessionEpoch(2L, "uid_1"))

        // Remote epoch bumped by another device triggers local sign-out
        assertTrue(container.accountManagementRepository.checkAndSyncLocalSessionEpoch(3L, "uid_1"))
    }

    @Test
    fun `ProfileScreen navigates to AccountInfoScreen when card is tapped`() {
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

        composeRule.onNodeWithTag("profile_open_account_info").performClick()
        assertTrue(openedAccountInfo)
    }

    @Test
    fun `AccountInfoScreen shows guest gate when signed out`() {
        val container = ShamContainer(context)
        val accountVm = AccountManagementViewModel(container, currentUserId = null)

        composeRule.setContent {
            ShamAITheme {
                AccountInfoScreen(
                    viewModel = accountVm,
                    onAuthChanged = {},
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("account_info_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("account_guest_gate_card").assertIsDisplayed()
    }
}
