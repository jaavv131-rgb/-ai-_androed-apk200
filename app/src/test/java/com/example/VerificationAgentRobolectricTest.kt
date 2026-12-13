package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ShamDatabase
import com.example.data.remote.EndpointConnectionState
import com.example.data.remote.OkHttpVerificationTransport
import com.example.data.remote.OtpDeliveryChannel
import com.example.data.remote.OtpDeliveryPushEvent
import com.example.data.remote.ShamVerificationAgent
import com.example.data.remote.VerificationAgentConfigStore
import com.example.data.remote.VerificationPurpose
import com.example.data.remote.VerificationRequestStatus
import com.example.data.remote.VerificationSecurityUtils
import com.example.di.ShamContainer
import com.example.ui.screens.AgentsHubScreen
import com.example.ui.screens.AuthPortalScreen
import com.example.ui.screens.SettingsAndSupportScreen
import com.example.ui.screens.VerificationAgentSettingsScreen
import com.example.ui.theme.ShamAITheme
import com.example.utils.DeviceContactsHelper
import com.example.viewmodel.MainAppViewModel
import com.example.viewmodel.ShamAuthViewModel
import com.example.viewmodel.ToolsWorkspaceViewModel
import com.example.viewmodel.VerificationAgentViewModel
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class VerificationAgentRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: ShamDatabase
    private lateinit var configStore: VerificationAgentConfigStore

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        db = Room.inMemoryDatabaseBuilder(context, ShamDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        configStore = VerificationAgentConfigStore(context)
        configStore.clearStoredTokens()
        configStore.saveConfig(
            otpAgentBaseUrl = "https://otp-agent.sham.test",
            verifyServerBaseUrl = "https://verify-server.sham.test",
            otpAgentTokenInput = "otp-secret-token-123",
            verifyServerTokenInput = "verify-secret-token-456",
            agentClientId = "sham-test-client",
            fcmStatusSyncEnabled = true
        ).getOrThrow()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun buildTransportHarness(
        handler: (url: String, method: String, headers: Map<String, String>, body: String) -> Pair<Int, String>
    ): OkHttpVerificationTransport {
        val interceptor = Interceptor { chain ->
            val req = chain.request()
            val bodyStr = req.body?.let { rb ->
                Buffer().also { rb.writeTo(it) }.readUtf8()
            }.orEmpty()
            val headers = mutableMapOf<String, String>()
            for (i in 0 until req.headers.size) {
                headers[req.headers.name(i)] = req.headers.value(i)
            }
            val (code, json) = handler(req.url.toString(), req.method, headers, bodyStr)
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("MockHTTP")
                .body(json.toResponseBody("application/json; charset=utf-8".toMediaType()))
                .build()
        }
        val client = OkHttpClient.Builder().addInterceptor(interceptor).build()
        return OkHttpVerificationTransport(client)
    }

    @Test
    fun `agent dispatches OTP to Sham OTP Agent and verifies strictly via Central Server across SMS WhatsApp and Email`() = runBlocking {
        var now = 1_700_000_000_000L
        val recordedCalls = mutableListOf<Pair<String, String>>()

        val transport = buildTransportHarness { url, _, headers, body ->
            recordedCalls += url to body
            when {
                url == "https://otp-agent.sham.test/health" -> {
                    assertEquals("Bearer otp-secret-token-123", headers["Authorization"])
                    200 to """{"status":"ok"}"""
                }
                url == "https://verify-server.sham.test/health" -> {
                    assertEquals("Bearer verify-secret-token-456", headers["Authorization"])
                    200 to """{"status":"ok"}"""
                }
                url == "https://otp-agent.sham.test/v1/otp/dispatch" -> {
                    assertEquals("Bearer otp-secret-token-123", headers["Authorization"])
                    assertTrue(!headers["X-Sham-Signature"].isNullOrBlank())
                    val reqJson = JSONObject(body)
                    assertFalse(reqJson.has("otpCode")) // Agent never generates OTP
                    200 to """{
                        "accepted": true,
                        "dispatchId": "disp-${reqJson.getString("channel")}",
                        "status": "dispatched",
                        "message": "تم الإرسال عبر ${reqJson.getString("channel")}",
                        "expiresAtEpochSeconds": ${(now / 1000L) + 300},
                        "maxAttempts": 5,
                        "resendCooldownSeconds": 60
                    }"""
                }
                url == "https://verify-server.sham.test/v1/verification/verify" -> {
                    assertEquals("Bearer verify-secret-token-456", headers["Authorization"])
                    val reqJson = JSONObject(body)
                    val code = reqJson.getString("otpCode")
                    if (code == "482910") {
                        200 to """{
                            "verified": true,
                            "status": "verified",
                            "message": "تم التحقق من الرمز بنجاح",
                            "verificationProofToken": "proof-jwt-xyz",
                            "firebaseCustomToken": "custom-fb-token"
                        }"""
                    } else {
                        422 to """{"verified":false,"status":"failed","message":"رمز غير صحيح","remainingAttempts":4}"""
                    }
                }
                else -> 404 to "{}"
            }
        }

        val agent = ShamVerificationAgent(db.shamDao(), configStore, transport) { now }
        val health = agent.testConnections()
        assertTrue(health.verificationAgentReady)
        assertEquals(EndpointConnectionState.CONNECTED, health.otpAgentProbe.state)
        assertEquals(EndpointConnectionState.CONNECTED, health.verifyServerProbe.state)

        val targets = listOf(
            Triple(OtpDeliveryChannel.SMS, "+963912345678", VerificationPurpose.SIGN_UP),
            Triple(OtpDeliveryChannel.WHATSAPP, "+963987654321", VerificationPurpose.SIGN_IN),
            Triple(OtpDeliveryChannel.EMAIL, "ahmad@sham.ai", VerificationPurpose.SIGN_UP)
        )

        targets.forEach { (channel, dest, purpose) ->
            val norm = VerificationSecurityUtils.validateAndNormalizeDestination(channel, "+963", dest).getOrThrow()
            val scopeKey = VerificationSecurityUtils.computeUserScopeKey(null, "sess-1", purpose, DeviceContactsHelper.sha256Hex(norm))

            val dispatched = agent.requestOtp(channel, "+963", dest, purpose, scopeKey).getOrThrow()
            assertEquals(channel.wireKey, dispatched.channel)
            assertEquals("disp-${channel.wireKey}", dispatched.otpAgentDispatchId)

            // Simulate FCM push updating delivery status to DELIVERED
            agent.onDeliveryPushReceived(
                OtpDeliveryPushEvent(
                    requestId = dispatched.requestId,
                    dispatchId = dispatched.otpAgentDispatchId,
                    status = VerificationRequestStatus.DELIVERED,
                    message = "تم التسليم للمستلم"
                )
            )
            val afterPush = db.shamDao().getVerificationRequestOnce(dispatched.requestId)!!
            assertEquals(VerificationRequestStatus.DELIVERED.wireKey, afterPush.status)

            // Verify via Central Server ONLY
            val proof = agent.verifyOtpCode(
                requestId = dispatched.requestId,
                rawOtpCode = "482910",
                expectedUserScopeKey = scopeKey,
                expectedPurpose = purpose,
                normalizedDestination = norm
            ).getOrThrow()
            assertEquals("custom-fb-token", proof.firebaseCustomToken)
            assertEquals("proof-jwt-xyz", proof.verificationProofToken)

            // Anti-replay: reusing same request/OTP must fail
            val replay = agent.verifyOtpCode(
                requestId = dispatched.requestId,
                rawOtpCode = "482910",
                expectedUserScopeKey = scopeKey,
                expectedPurpose = purpose,
                normalizedDestination = norm
            )
            assertTrue(replay.isFailure)

            // Verify plaintext OTP is NOT persisted anywhere in Room entity
            val persisted = db.shamDao().getVerificationRequestOnce(dispatched.requestId)!!
            assertTrue(persisted.consumed)
            assertFalse(persisted.toString().contains("482910"))
        }

        // Verify strict endpoint separation (OTP Agent never receives /verify, Verify Server never receives /dispatch)
        assertTrue(recordedCalls.none { it.first.startsWith("https://otp-agent.sham.test") && it.first.contains("verify") })
        assertTrue(recordedCalls.none { it.first.startsWith("https://verify-server.sham.test") && it.first.contains("dispatch") })
    }

    @Test
    fun `agent enforces wrong OTP attempt limits, expiration, resend cooldown, and cross-scope isolation`() = runBlocking {
        var now = 1_700_000_000_000L
        var cancelCalls = 0

        val transport = buildTransportHarness { url, _, _, body ->
            when {
                url.endsWith("/dispatch") -> {
                    val req = JSONObject(body)
                    200 to """{
                        "accepted": true,
                        "dispatchId": "d-${req.getString("requestId").take(6)}",
                        "status": "dispatched",
                        "message": "تم الإرسال",
                        "expiresAtEpochSeconds": ${(now / 1000L) + 120},
                        "maxAttempts": 2,
                        "resendCooldownSeconds": 60
                    }"""
                }
                url.endsWith("/cancel") -> {
                    cancelCalls++
                    200 to """{"cancelled":true}"""
                }
                url.endsWith("/verify") -> {
                    422 to """{"verified":false,"status":"failed","message":"رمز التحقق غير صحيح"}"""
                }
                else -> 404 to "{}"
            }
        }

        val agent = ShamVerificationAgent(db.shamDao(), configStore, transport) { now }
        val norm = "+963912345678"
        val destHash = DeviceContactsHelper.sha256Hex(norm)
        val scopeUserA = VerificationSecurityUtils.computeUserScopeKey("uid-A", "s1", VerificationPurpose.SIGN_IN, destHash)
        val scopeUserB = VerificationSecurityUtils.computeUserScopeKey("uid-B", "s1", VerificationPurpose.SIGN_IN, destHash)

        val req1 = agent.requestOtp(OtpDeliveryChannel.SMS, "+963", norm, VerificationPurpose.SIGN_IN, scopeUserA).getOrThrow()

        // Cross-user / cross-purpose rejection
        val crossUserAttempt = agent.verifyOtpCode(req1.requestId, "111111", scopeUserB, VerificationPurpose.SIGN_IN, norm)
        assertTrue(crossUserAttempt.isFailure)
        val crossPurposeAttempt = agent.verifyOtpCode(req1.requestId, "111111", scopeUserA, VerificationPurpose.SIGN_UP, norm)
        assertTrue(crossPurposeAttempt.isFailure)

        // Attempt 1 (wrong OTP)
        val bad1 = agent.verifyOtpCode(req1.requestId, "111111", scopeUserA, VerificationPurpose.SIGN_IN, norm)
        assertTrue(bad1.isFailure)
        assertTrue(bad1.exceptionOrNull()?.message?.contains("1") == true)

        // Resend before cooldown (60s) must fail
        val earlyResend = agent.resendOtp(req1.requestId, OtpDeliveryChannel.SMS, "+963", norm, VerificationPurpose.SIGN_IN, scopeUserA)
        assertTrue(earlyResend.isFailure)

        // Resend active req1 after cooldown -> req1 becomes SUPERSEDED & /cancel is sent, issuing req2
        now += 61_000L
        val req2 = agent.resendOtp(req1.requestId, OtpDeliveryChannel.SMS, "+963", norm, VerificationPurpose.SIGN_IN, scopeUserA).getOrThrow()
        assertTrue(req2.requestId != req1.requestId)
        assertEquals(1, req2.resendCount)
        assertEquals(VerificationRequestStatus.SUPERSEDED.wireKey, db.shamDao().getVerificationRequestOnce(req1.requestId)?.status)
        assertEquals(1, cancelCalls)

        // Exhaust all attempts on req2 -> LOCKED_OUT
        val bad2 = agent.verifyOtpCode(req2.requestId, "222222", scopeUserA, VerificationPurpose.SIGN_IN, norm)
        assertTrue(bad2.isFailure)
        val bad3 = agent.verifyOtpCode(req2.requestId, "333333", scopeUserA, VerificationPurpose.SIGN_IN, norm)
        assertTrue(bad3.isFailure)
        assertEquals(VerificationRequestStatus.LOCKED_OUT.wireKey, db.shamDao().getVerificationRequestOnce(req2.requestId)?.status)

        // Further verification attempts while locked must fail cleanly
        val lockedRetry = agent.verifyOtpCode(req2.requestId, "482910", scopeUserA, VerificationPurpose.SIGN_IN, norm)
        assertTrue(lockedRetry.isFailure)

        // After cooldown, a fresh resend issues req3 while keeping req2's terminal LOCKED_OUT record
        now += 61_000L
        val req3 = agent.resendOtp(req2.requestId, OtpDeliveryChannel.SMS, "+963", norm, VerificationPurpose.SIGN_IN, scopeUserA).getOrThrow()
        assertEquals(VerificationRequestStatus.LOCKED_OUT.wireKey, db.shamDao().getVerificationRequestOnce(req2.requestId)?.status)

        // Advance past expiration (121s) -> expired locally & rejected
        now += 121_000L
        val expiredAttempt = agent.verifyOtpCode(req3.requestId, "482910", scopeUserA, VerificationPurpose.SIGN_IN, norm)
        assertTrue(expiredAttempt.isFailure)
        assertEquals(VerificationRequestStatus.EXPIRED.wireKey, db.shamDao().getVerificationRequestOnce(req3.requestId)?.status)
    }

    @Test
    fun `agent handles network disconnect gracefully without falsely verifying or locking out`() = runBlocking {
        var simulateDisconnect = false
        val transport = buildTransportHarness { url, _, _, body ->
            if (simulateDisconnect) {
                throw IOException("Network unreachable")
            }
            when {
                url.endsWith("/health") -> 200 to """{"status":"ok"}"""
                url.endsWith("/dispatch") -> 200 to """{"accepted":true,"dispatchId":"d-1","status":"dispatched","message":"تم الإرسال"}"""
                url.endsWith("/verify") -> {
                    val code = JSONObject(body).getString("otpCode")
                    if (code == "998877") 200 to """{"verified":true,"status":"verified","message":"تم"}"""
                    else 422 to """{"verified":false,"status":"failed","message":"خطأ"}"""
                }
                else -> 404 to "{}"
            }
        }

        val agent = ShamVerificationAgent(db.shamDao(), configStore, transport)
        val norm = "user@sham.ai"
        val scope = VerificationSecurityUtils.computeUserScopeKey(null, "s-net", VerificationPurpose.SIGN_IN, DeviceContactsHelper.sha256Hex(norm))
        val req = agent.requestOtp(OtpDeliveryChannel.EMAIL, "", norm, VerificationPurpose.SIGN_IN, scope).getOrThrow()

        // Drop network during verification & health probe
        simulateDisconnect = true
        val verifyDisconnected = agent.verifyOtpCode(req.requestId, "998877", scope, VerificationPurpose.SIGN_IN, norm)
        assertTrue(verifyDisconnected.isFailure)

        val disconnectedHealth = agent.testConnections()
        assertFalse(disconnectedHealth.verificationAgentReady)
        assertEquals(EndpointConnectionState.UNREACHABLE, disconnectedHealth.otpAgentProbe.state)
        assertEquals(EndpointConnectionState.UNREACHABLE, disconnectedHealth.verifyServerProbe.state)

        // Reconnect network -> same valid request succeeds (attempt count wasn't burned by IO outage)
        simulateDisconnect = false
        val recovered = agent.verifyOtpCode(req.requestId, "998877", scope, VerificationPurpose.SIGN_IN, norm)
        assertTrue(recovered.isSuccess)
    }

    @Test
    fun `security utilities block insecure HTTP localhost private IPs and mask PII`() {
        assertTrue(VerificationSecurityUtils.validateHttpsEndpoint("http://otp.sham.test").isFailure)
        assertTrue(VerificationSecurityUtils.validateHttpsEndpoint("https://localhost/otp").isFailure)
        assertTrue(VerificationSecurityUtils.validateHttpsEndpoint("https://127.0.0.1/otp").isFailure)
        assertTrue(VerificationSecurityUtils.validateHttpsEndpoint("https://169.254.169.254/latest").isFailure)
        assertTrue(VerificationSecurityUtils.validateHttpsEndpoint("https://192.168.1.10/otp").isFailure)
        assertTrue(VerificationSecurityUtils.validateHttpsEndpoint("https://otp.sham.ai/").isSuccess)

        assertEquals("+963••••678", VerificationSecurityUtils.maskDestination(OtpDeliveryChannel.SMS, "+963912345678"))
        assertEquals("ah•••@sham.ai", VerificationSecurityUtils.maskDestination(OtpDeliveryChannel.EMAIL, "ahmad@sham.ai"))
    }

    @Test
    fun `VerificationAgentSettingsScreen saves config and navigates cleanly from Settings and AgentsHub`() {
        val container = ShamContainer(context)
        val agentVm = VerificationAgentViewModel(container)

        composeRule.setContent {
            ShamAITheme {
                VerificationAgentSettingsScreen(
                    viewModel = agentVm,
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("verification_agent_settings_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("verification_health_card").assertIsDisplayed()
        composeRule.onNodeWithTag("status_verification_agent").assertIsDisplayed()
        composeRule.onNodeWithTag("status_otp_agent").assertIsDisplayed()
        composeRule.onNodeWithTag("status_central_verify_server").assertIsDisplayed()
        composeRule.onNodeWithTag("verification_test_connection_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("verification_metrics_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("verification_config_card").performScrollTo().assertIsDisplayed()

        // Attempt saving non-HTTPS URL -> shows security error banner
        composeRule.onNodeWithTag("verification_otp_agent_url_input").performScrollTo().performTextInput("http://insecure.test")
        composeRule.onNodeWithTag("verification_save_config_btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("verification_agent_error_banner").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `AuthPortalScreen renders Sham Verification Agent tab with SMS WhatsApp and Email channels`() {
        val container = ShamContainer(context)
        val authVm = ShamAuthViewModel(container)
        var openedAgentSettings = false

        composeRule.setContent {
            ShamAITheme {
                AuthPortalScreen(
                    viewModel = authVm,
                    onAuthenticated = {},
                    onOpenVerificationAgentSettings = { openedAgentSettings = true },
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("auth_tab_verification_agent").performClick()
        composeRule.onNodeWithTag("auth_verification_agent_card").assertIsDisplayed()
        composeRule.onNodeWithTag("va_channel_sms").assertIsDisplayed()
        composeRule.onNodeWithTag("va_channel_whatsapp").assertIsDisplayed()
        composeRule.onNodeWithTag("va_channel_email").assertIsDisplayed()
        composeRule.onNodeWithTag("va_send_otp_btn").assertIsDisplayed()

        composeRule.onNodeWithTag("va_channel_whatsapp").performClick()
        composeRule.onNodeWithTag("va_channel_email").performClick()
        composeRule.onNodeWithTag("va_open_settings_btn").performClick()
        assertTrue(openedAgentSettings)
    }

    @Test
    fun `Settings and AgentsHub expose working entry points to Sham Verification Agent`() {
        val container = ShamContainer(context)
        val mainVm = MainAppViewModel(container, currentUserId = null)
        val toolsVm = ToolsWorkspaceViewModel(container, currentUserId = null)
        var openedFromSettings = false

        composeRule.setContent {
            ShamAITheme {
                SettingsAndSupportScreen(
                    mainViewModel = mainVm,
                    toolsViewModel = toolsVm,
                    onOpenFontsScreen = {},
                    onOpenMerchantScreen = {},
                    onOpenVerificationAgent = { openedFromSettings = true },
                    onAuthChanged = {},
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("settings_open_verification_agent").performScrollTo().performClick()
        assertTrue(openedFromSettings)
    }

    @Test
    fun `AgentsHubScreen navigates to verification_agent route when card clicked`() {
        val container = ShamContainer(context)
        val mainVm = MainAppViewModel(container, currentUserId = null)
        var navigatedRoute: String? = null

        composeRule.setContent {
            ShamAITheme {
                AgentsHubScreen(
                    viewModel = mainVm,
                    isAdmin = false,
                    onNavigate = { navigatedRoute = it },
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("agent_verification").performScrollTo().performClick()
        assertEquals("verification_agent", navigatedRoute)
    }
}
