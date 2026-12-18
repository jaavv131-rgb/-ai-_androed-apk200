package com.example

import android.content.Context
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.remote.LOGIN_PENDING_MESSAGE_AR
import com.example.data.remote.LoginApprovalRequestDto
import com.example.data.remote.LoginApprovalStatus
import com.example.data.remote.LoginApprovalUiState
import com.example.data.remote.PLATFORM_OWNER_EMAIL
import com.example.data.remote.buildInitialLoginRequestMap
import com.example.data.remote.isPlatformOwnerEmail
import com.example.data.remote.mapApprovalRequestToUiState
import com.example.data.remote.sanitizeHttpsPhotoUrl
import com.example.ui.components.admin.LoginRequestFilter
import com.example.ui.components.admin.ownerLoginRequestsItems
import com.example.ui.screens.LoginApprovalGateScreen
import com.example.ui.theme.ShamAITheme
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class LoginApprovalRobolectricTest {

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
    fun `sanitizeHttpsPhotoUrl accepts https only and blocks unsafe schemes or oversized values`() {
        assertEquals(
            "https://lh3.googleusercontent.com/avatar.jpg",
            sanitizeHttpsPhotoUrl("  HTTPS://lh3.googleusercontent.com/avatar.jpg  ")
        )
        assertNull(sanitizeHttpsPhotoUrl(null))
        assertNull(sanitizeHttpsPhotoUrl(""))
        assertNull(sanitizeHttpsPhotoUrl("http://example.com/a.jpg"))
        assertNull(sanitizeHttpsPhotoUrl("javascript:alert(1)"))
        assertNull(sanitizeHttpsPhotoUrl("data:image/png;base64,abc"))
        assertNull(sanitizeHttpsPhotoUrl("https://example.com/" + "a".repeat(500)))
    }

    @Test
    fun `buildInitialLoginRequestMap forces pending status, omits nulls, excludes id and reviewer keys`() {
        val map = buildInitialLoginRequestMap(
            uid = "uid_abc",
            displayName = "   ",
            email = "  Ahmad@Example.COM ",
            emailVerified = true,
            photoUrl = "http://insecure.example.com/p.png",
            deviceInfo = "",
            timestampValue = "TS"
        )
        assertEquals("uid_abc", map["userId"])
        assertEquals("ahmad", map["displayName"])
        assertEquals("ahmad@example.com", map["email"])
        assertEquals(true, map["emailVerified"])
        assertEquals("pending", map["status"])
        assertEquals("TS", map["requestedAt"])
        assertEquals("TS", map["updatedAt"])
        assertFalse(map.containsKey("id"))
        assertFalse(map.containsKey("photoUrl"))
        assertFalse(map.containsKey("deviceInfo"))
        assertFalse(map.containsKey("reviewedBy"))
        assertFalse(map.containsKey("role"))
        assertFalse(map.containsKey("admin"))
    }

    @Test
    fun `platform owner helper preserves primary verified developer account only`() {
        assertTrue(isPlatformOwnerEmail(PLATFORM_OWNER_EMAIL, true))
        assertTrue(isPlatformOwnerEmail("  JAAVV131@GMAIL.COM  ", true))
        assertFalse(isPlatformOwnerEmail(PLATFORM_OWNER_EMAIL, false))
        assertFalse(isPlatformOwnerEmail("kkkbkbjbgvvhbh@gmail.com", true))
        assertFalse(isPlatformOwnerEmail("other@example.com", true))
        assertFalse(isPlatformOwnerEmail(null, true))
    }

    @Test
    fun `status parsing and state mapping default safely to pending for unknown values`() {
        assertEquals(LoginApprovalStatus.PENDING, LoginApprovalStatus.fromKey("unknown"))
        assertEquals(LoginApprovalStatus.APPROVED, LoginApprovalStatus.fromKey("approved"))
        assertEquals(LoginApprovalStatus.REJECTED, LoginApprovalStatus.fromKey("rejected"))
        assertEquals(LoginApprovalStatus.REVOKED, LoginApprovalStatus.fromKey("revoked"))

        val ownerState = mapApprovalRequestToUiState(null, isPlatformOwner = true)
        assertTrue(ownerState is LoginApprovalUiState.Approved && ownerState.isPlatformOwner)

        val missingUserState = mapApprovalRequestToUiState(null, isPlatformOwner = false)
        assertTrue(missingUserState is LoginApprovalUiState.Pending)

        val revokedState = mapApprovalRequestToUiState(
            LoginApprovalRequestDto(userId = "u1", status = "revoked"),
            isPlatformOwner = false
        )
        assertTrue(revokedState is LoginApprovalUiState.Revoked)
    }

    @Test
    fun `gate screen signed out shows Google button with no guest bypass`() {
        var clicked = false
        composeRule.setContent {
            ShamAITheme {
                LoginApprovalGateScreen(
                    state = LoginApprovalUiState.SignedOut,
                    onGoogleSignInClick = { clicked = true },
                    onRetry = {},
                    onSignOut = {}
                )
            }
        }
        composeRule.onNodeWithTag("login_gate_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("login_gate_google_btn").assertIsDisplayed().performClick()
        assertTrue(clicked)
        assertEquals(0, composeRule.onAllNodesWithTag("auth_continue_guest_btn").fetchSemanticsNodes().size)
    }

    @Test
    fun `gate screen displays pending, rejected, revoked, and error states accurately`() {
        var currentState by mutableStateOf<LoginApprovalUiState>(
            LoginApprovalUiState.Pending(
                LoginApprovalRequestDto(
                    userId = "u1",
                    displayName = "طارق",
                    email = "tariq@example.com",
                    status = "pending"
                )
            )
        )
        var retried = false
        var signedOut = false

        composeRule.setContent {
            ShamAITheme {
                LoginApprovalGateScreen(
                    state = currentState,
                    onGoogleSignInClick = {},
                    onRetry = { retried = true },
                    onSignOut = { signedOut = true }
                )
            }
        }

        // Pending
        composeRule.onNodeWithTag("login_gate_pending_card").assertIsDisplayed()
        composeRule.onNodeWithText(LOGIN_PENDING_MESSAGE_AR).assertIsDisplayed()
        composeRule.onNodeWithText("طارق").assertIsDisplayed()
        composeRule.onNodeWithText("tariq@example.com").assertIsDisplayed()
        composeRule.onNodeWithTag("login_gate_retry_btn").performClick()
        assertTrue(retried)

        // Rejected with developer note
        composeRule.runOnIdle {
            currentState = LoginApprovalUiState.Rejected(
                LoginApprovalRequestDto(
                    userId = "u1",
                    displayName = "طارق",
                    email = "tariq@example.com",
                    status = "rejected",
                    decisionNote = "غير مصرح حالياً"
                )
            )
        }
        composeRule.onNodeWithTag("login_gate_rejected_card").assertIsDisplayed()
        composeRule.onNodeWithText("غير مصرح حالياً").assertIsDisplayed()

        // Revoked with developer note
        composeRule.runOnIdle {
            currentState = LoginApprovalUiState.Revoked(
                LoginApprovalRequestDto(
                    userId = "u1",
                    displayName = "طارق",
                    email = "tariq@example.com",
                    status = "revoked",
                    decisionNote = "إيقاف مؤقت"
                )
            )
        }
        composeRule.onNodeWithTag("login_gate_revoked_card").assertIsDisplayed()
        composeRule.onNodeWithText("إيقاف مؤقت").assertIsDisplayed()
        composeRule.onNodeWithTag("login_gate_sign_out_btn").performClick()
        assertTrue(signedOut)

        // Error state
        composeRule.runOnIdle {
            currentState = LoginApprovalUiState.Error("تعذر الاتصال")
        }
        composeRule.onNodeWithTag("login_gate_error_card").assertIsDisplayed()
        composeRule.onNodeWithText("تعذر الاتصال").assertIsDisplayed()
    }

    @Test
    fun `ownerLoginRequestsItems filters pending vs approved and triggers approve reject revoke callbacks`() {
        val pendingReq = LoginApprovalRequestDto(userId = "u_pending", displayName = "نور", email = "noor@example.com", status = "pending")
        val approvedReq = LoginApprovalRequestDto(userId = "u_approved", displayName = "رامي", email = "rami@example.com", status = "approved")
        val rejectedReq = LoginApprovalRequestDto(userId = "u_rejected", displayName = "ليلى", email = "laila@example.com", status = "rejected")

        var filter by mutableStateOf(LoginRequestFilter.PENDING)
        val actions = mutableListOf<String>()

        composeRule.setContent {
            ShamAITheme {
                LazyColumn {
                    ownerLoginRequestsItems(
                        requests = listOf(pendingReq, approvedReq, rejectedReq),
                        selectedFilter = filter,
                        onFilterChange = { filter = it },
                        searchQuery = "",
                        onSearchChange = {},
                        isBusy = false,
                        onApprove = { actions.add("approve:${it.effectiveUid}") },
                        onReject = { actions.add("reject:${it.effectiveUid}") },
                        onRevoke = { actions.add("revoke:${it.effectiveUid}") },
                        onInspectDetails = { actions.add("details:${it.effectiveUid}") }
                    )
                }
            }
        }

        // Default PENDING filter shows only u_pending
        composeRule.onNodeWithTag("login_req_card_u_pending").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("login_req_card_u_approved").fetchSemanticsNodes().size)

        composeRule.onNodeWithTag("login_req_approve_u_pending").performClick()
        composeRule.onNodeWithTag("login_req_reject_u_pending").performClick()
        composeRule.onNodeWithTag("login_req_details_u_pending").performClick()

        // Switch to APPROVED filter -> revoke button visible
        composeRule.onNodeWithTag("login_req_filter_approved").performClick()
        composeRule.onNodeWithTag("login_req_card_u_approved").assertIsDisplayed()
        composeRule.onNodeWithTag("login_req_revoke_u_approved").performClick()

        assertEquals(
            listOf("approve:u_pending", "reject:u_pending", "details:u_pending", "revoke:u_approved"),
            actions
        )
    }
}
