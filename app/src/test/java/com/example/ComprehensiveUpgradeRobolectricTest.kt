package com.example

import android.content.Context
import android.net.ConnectivityManager
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.SyncedContactEntity
import com.example.data.remote.ShamChatRepository
import com.example.di.ShamContainer
import com.example.service.ShamNotificationHelper
import com.example.ui.components.ShamIntroSplashOverlay
import com.example.ui.components.ShamUnifiedIcon
import com.example.ui.screens.AgentsHubScreen
import com.example.ui.screens.SupportAndReportsScreen
import com.example.ui.theme.ShamAITheme
import com.example.utils.DeviceContactsHelper
import com.example.utils.QrCodeHelper
import com.example.utils.SearchRateLimiter
import com.example.viewmodel.MainAppViewModel
import com.example.viewmodel.ShamCommunityViewModel
import com.example.viewmodel.ToolsWorkspaceViewModel
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class ComprehensiveUpgradeRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context) ?: FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setApplicationId("1:000000000000:android:0000000000000000")
                    .setApiKey("test-api-key")
                    .setProjectId("test-project")
                    .build()
            )
        }
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val shadowCm = shadowOf(cm)
        cm.activeNetwork?.let { net ->
            shadowCm.setNetworkCapabilities(net, ShadowNetworkCapabilities.newInstance())
        }
        shadowCm.setDefaultNetworkActive(false)
    }

    @Test
    fun `QrCodeHelper generates valid scannable bitmap for WhatsApp support URL and rejects blank`() {
        val waUrl = context.getString(R.string.support_whatsapp_url)
        val bmp = QrCodeHelper.generateQrBitmap(waUrl, 256)
        assertNotNull("Expected valid QR bitmap for $waUrl", bmp)
        assertEquals(256, bmp!!.width)
        assertEquals(256, bmp.height)

        assertNull(QrCodeHelper.generateQrBitmap("   ", 256))
    }

    @Test
    fun `ShamChatRepository emailHash normalizes casing and whitespace deterministically`() {
        val container = ShamContainer(context)
        val repo: ShamChatRepository = container.shamChatRepository
        val h1 = repo.emailHash("User@Example.com")
        val h2 = repo.emailHash("  user@example.com ")
        val h3 = repo.emailHash("other@example.com")
        assertEquals(h1, h2)
        assertNotEquals(h1, h3)
        assertEquals(64, h1.length)
    }

    @Test
    fun `Room database v3 stores queries and clears SyncedContactEntity cleanly`() {
        val container = ShamContainer(context)
        runBlocking {
            container.dao.clearSyncedContacts()
            val sample = listOf(
                SyncedContactEntity(
                    id = "c1",
                    displayName = "أحمد علي",
                    rawPhone = "0991234567",
                    normalizedPhone = "+963991234567",
                    phoneHash = DeviceContactsHelper.sha256Hex("+963991234567"),
                    matchedUid = "uid_ahmed",
                    matchedDisplayName = "أحمد علي"
                ),
                SyncedContactEntity(
                    id = "c2",
                    displayName = "سارة محمد",
                    rawPhone = "0501234567",
                    normalizedPhone = "+966501234567",
                    phoneHash = DeviceContactsHelper.sha256Hex("+966501234567"),
                    matchedUid = null,
                    matchedDisplayName = null
                )
            )
            container.dao.upsertSyncedContacts(sample)
            val saved = container.dao.observeSyncedContacts().first()
            assertEquals(2, saved.size)
            assertEquals("uid_ahmed", saved.first().matchedUid)

            container.dao.clearSyncedContacts()
            val afterClear = container.dao.observeSyncedContacts().first()
            assertTrue(afterClear.isEmpty())
        }
    }

    @Test
    fun `DeviceContactsHelper normalizes phones hashes deterministically builds Arabic tokens and enforces search rate limits`() {
        assertEquals("+963991234567", DeviceContactsHelper.normalizePhoneNumber("0991 234 567", "+963"))
        assertEquals("+963991234567", DeviceContactsHelper.normalizePhoneNumber("٠٠٩٦٣٩٩١٢٣٤٥٦٧", "+963"))
        assertEquals("+966501234567", DeviceContactsHelper.normalizePhoneNumber("+966 50 123 4567", "+963"))
        assertNull(DeviceContactsHelper.normalizePhoneNumber("1234", "+963"))

        val h1 = DeviceContactsHelper.sha256Hex("+963991234567")
        val h2 = DeviceContactsHelper.sha256Hex(" +963991234567 ")
        assertEquals(64, h1.length)
        assertEquals(h1, h2)

        val tokens = DeviceContactsHelper.buildNameSearchTokens("أحمد الدمشقي")
        assertTrue(tokens.contains("احمد"))
        assertTrue(tokens.contains("اح"))
        assertTrue(tokens.contains("الدمشقي"))

        var now = 1_000L
        val limiter = SearchRateLimiter(maxCalls = 15, windowMillis = 30_000L, timeProvider = { now })
        repeat(15) {
            assertTrue("Call #$it should be allowed", limiter.tryAcquire())
        }
        assertFalse("16th call within 30s must be rate-limited", limiter.tryAcquire())
        now += 31_000L
        assertTrue("Call after window expires must succeed", limiter.tryAcquire())
    }

    @Test
    fun `ShamNotificationHelper masks chat title and body when hidePreview is true`() {
        val masked = ShamNotificationHelper.formatChatNotificationContent(
            rawTitle = "أحمد علي",
            rawBody = "مرحباً هل أنت متاح الآن؟",
            hidePreview = true
        )
        assertEquals("رسالة جديدة في Sham Chat", masked.first)
        assertEquals("تم إخفاء محتوى الرسالة للخصوصية", masked.second)
        assertFalse(masked.first.contains("أحمد"))
        assertFalse(masked.second.contains("متاح"))

        val visible = ShamNotificationHelper.formatChatNotificationContent(
            rawTitle = "أحمد علي",
            rawBody = "مرحباً",
            hidePreview = false
        )
        assertEquals("أحمد علي", visible.first)
        assertEquals("مرحباً", visible.second)
    }

    @Test
    fun `Social Manager requires explicit confirmation before publishing or deleting`() {
        val container = ShamContainer(context)
        val vm = ToolsWorkspaceViewModel(container, currentUserId = "test_user_uid")

        assertNull(vm.pendingSocialConfirmation.value)
        vm.requestSocialConfirmation(
            actionType = "publish",
            platformId = "instagram",
            platformName = "Instagram",
            caption = "مرحباً من Sham AI"
        )

        val pending = vm.pendingSocialConfirmation.value
        assertNotNull(pending)
        assertEquals("instagram", pending?.platformId)
        assertEquals("publish", pending?.actionType)

        vm.cancelPendingSocialAction()
        assertNull(vm.pendingSocialConfirmation.value)
    }

    @Test
    fun `ShamIntroSplashOverlay displays brand title slogan and handles skip`() {
        var finished = false
        composeRule.setContent {
            ShamAITheme {
                ShamIntroSplashOverlay(
                    visible = true,
                    onFinished = { finished = true }
                )
            }
        }

        composeRule.onNodeWithTag("sham_intro_splash").assertIsDisplayed()
        composeRule.onNodeWithText("تخطي").performClick()
        assertTrue(finished)
    }

    @Test
    fun `ShamUnifiedIcon renders cleanly with Outlined icon`() {
        composeRule.setContent {
            ShamAITheme {
                ShamUnifiedIcon(
                    icon = Icons.Outlined.AutoAwesome,
                    contentDescription = "أيقونة موحدة",
                    selected = true
                )
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun `SupportAndReportsScreen displays WhatsApp support and scannable QR code section`() {
        val container = ShamContainer(context)
        val communityVm = ShamCommunityViewModel(container, currentUserId = null)

        composeRule.setContent {
            ShamAITheme {
                SupportAndReportsScreen(
                    viewModel = communityVm,
                    initialTab = 0,
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithText("مركز الدعم الفني والبلاغات").assertIsDisplayed()
        composeRule.onNodeWithTag("open_support_whatsapp_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("support_qr_image").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `AgentsHubScreen exposes Maps to all and hides Admin for non-admins and Verification permanently`() {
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

        composeRule.onNodeWithTag("agents_grid").assertIsDisplayed()
        composeRule.onNodeWithTag("agent_admin").assertDoesNotExist()
        composeRule.onNodeWithTag("agent_verification").assertDoesNotExist()
        composeRule.onNodeWithTag("agents_grid").performScrollToNode(hasTestTag("agent_maps"))
        composeRule.onNodeWithTag("agent_maps").performClick()
        assertEquals("maps", navigatedRoute)
        composeRule.onNodeWithTag("agents_grid").performScrollToNode(hasTestTag("agent_sham_chat"))
        composeRule.onNodeWithTag("agent_sham_chat").performClick()
        assertEquals("sham_chat", navigatedRoute)
    }

    @Test
    fun `AgentsHubScreen reveals Admin Panel card only when isAdmin is true`() {
        val container = ShamContainer(context)
        val mainVm = MainAppViewModel(container, currentUserId = "admin_uid")
        var navigatedRoute: String? = null

        composeRule.setContent {
            ShamAITheme {
                AgentsHubScreen(
                    viewModel = mainVm,
                    isAdmin = true,
                    onNavigate = { navigatedRoute = it },
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("agents_grid").performScrollToNode(hasTestTag("agent_admin"))
        composeRule.onNodeWithTag("agent_admin").performClick()
        assertEquals("admin_panel", navigatedRoute)
    }
}
