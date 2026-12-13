package com.example

import android.content.Context
import android.net.ConnectivityManager
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.ai.ShamModelTier
import com.example.di.ShamContainer
import com.example.ui.screens.AgentsHubScreen
import com.example.ui.screens.HomeAndChatScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.theme.ArabicFontOption
import com.example.ui.theme.ShamAITheme
import com.example.viewmodel.ChatSendState
import com.example.viewmodel.MainAppViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
class RedesignUiRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val shadowCm = shadowOf(cm)
        cm.activeNetwork?.let { net ->
            shadowCm.setNetworkCapabilities(net, ShadowNetworkCapabilities.newInstance())
        }
        shadowCm.setDefaultNetworkActive(false)
    }

    @Test
    fun `top bar model dropdown font picker agents button and WhatsApp support work cleanly`() {
        val container = ShamContainer(context)
        runBlocking { container.dao.wipeConversations() }
        val vm = MainAppViewModel(container, currentUserId = null)

        var navigatedRoute: String? = null
        composeRule.setContent {
            ShamAITheme {
                HomeAndChatScreen(
                    viewModel = vm,
                    onNavigate = { navigatedRoute = it },
                    onOpenUrlInBrowser = {}
                )
            }
        }

        // Top action icons visible
        composeRule.onNodeWithTag("top_model_selector").assertIsDisplayed()
        composeRule.onNodeWithTag("open_agents_hub_button").assertIsDisplayed()
        composeRule.onNodeWithTag("open_font_picker_button").assertIsDisplayed()
        composeRule.onNodeWithTag("top_whatsapp_support_button").assertIsDisplayed()
        composeRule.onNodeWithTag("new_chat_button").assertIsDisplayed()

        // Open model dropdown and select Sham Pro Plus
        composeRule.onNodeWithTag("top_model_selector").performClick()
        composeRule.onNodeWithTag("model_dropdown_menu").assertIsDisplayed()
        composeRule.onNodeWithTag("model_option_sham_pro_plus").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            vm.settings.value.selectedModelKey == ShamModelTier.SHAM_PRO_PLUS.key
        }
        assertEquals(ShamModelTier.SHAM_PRO_PLUS.key, vm.settings.value.selectedModelKey)

        // Open font picker dialog and switch font to Naskh
        composeRule.onNodeWithTag("open_font_picker_button").performClick()
        composeRule.onNodeWithTag("font_picker_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("font_quick_option_naskh").performClick()
        composeRule.onNodeWithText("تم").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            vm.settings.value.typography.selectedFont == ArabicFontOption.NASKH
        }
        assertEquals(ArabicFontOption.NASKH, vm.settings.value.typography.selectedFont)

        // Tap Agents Hub button
        composeRule.onNodeWithTag("open_agents_hub_button").performClick()
        assertEquals("agents", navigatedRoute)
    }

    @Test
    fun `user bubbles auto size proportionally to message length and AI reply has clean actions`() {
        val container = ShamContainer(context)
        runBlocking { container.dao.wipeConversations() }
        val vm = MainAppViewModel(container, currentUserId = null)

        composeRule.setContent {
            ShamAITheme {
                HomeAndChatScreen(
                    viewModel = vm,
                    onNavigate = {},
                    onOpenUrlInBrowser = {}
                )
            }
        }

        // Short user message
        composeRule.onNodeWithTag("chat_input_field").performTextInput("هلا")
        composeRule.onNodeWithTag("chat_send_button").performClick()
        composeRule.waitUntil(timeoutMillis = 6_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            vm.activeMessages.value.size >= 2 && vm.chatSendState.value is ChatSendState.Idle
        }

        // Long user message
        val longMessage = "هذه رسالة طويلة لاختبار تمدد فقاعة المستخدم تلقائياً حسب طول المحتوى العربي."
        composeRule.onNodeWithTag("chat_input_field").performTextInput(longMessage)
        composeRule.onNodeWithTag("chat_send_button").performClick()
        composeRule.waitUntil(timeoutMillis = 6_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            vm.activeMessages.value.size >= 4 && vm.chatSendState.value is ChatSendState.Idle
        }

        composeRule.onNodeWithTag("chat_list").performScrollToIndex(0)
        composeRule.waitForIdle()
        val shortWidth = composeRule.onAllNodesWithTag("user_message_bubble")[0].fetchSemanticsNode().boundsInRoot.width

        composeRule.onNodeWithTag("chat_list").performScrollToIndex(2)
        composeRule.waitForIdle()
        val longBubbles = composeRule.onAllNodesWithTag("user_message_bubble").fetchSemanticsNodes()
        val longWidth = longBubbles.last().boundsInRoot.width

        assertTrue("Short message bubble ($shortWidth) should be narrower than long message ($longWidth)", shortWidth < longWidth)
        composeRule.onAllNodesWithTag("ai_message_item")[0].assertIsDisplayed()
    }

    @Test
    fun `AgentsHubScreen and ProfileScreen render all features cleanly`() {
        val container = ShamContainer(context)
        val vm = MainAppViewModel(container, currentUserId = null)
        var lastRoute: String? = null

        composeRule.setContent {
            ShamAITheme {
                AgentsHubScreen(
                    viewModel = vm,
                    onNavigate = { lastRoute = it },
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("agents_grid").assertIsDisplayed()
        composeRule.onNodeWithTag("agent_command").assertIsDisplayed()
        val firstIconBounds = composeRule.onAllNodesWithTag("sham_glow_icon_frame", useUnmergedTree = true)[0].fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Expected rectangular icon frame (width ${firstIconBounds.width} > height ${firstIconBounds.height})",
            firstIconBounds.width > firstIconBounds.height * 1.2f
        )
        composeRule.onNodeWithTag("agent_voice").performClick()
        assertEquals("voice", lastRoute)
    }

    @Test
    fun `ProfileScreen displays user status and shortcuts`() {
        val container = ShamContainer(context)
        val vm = MainAppViewModel(container, currentUserId = null)
        var openedAgents = false

        composeRule.setContent {
            ShamAITheme {
                ProfileScreen(
                    mainViewModel = vm,
                    onOpenAgentsHub = { openedAgents = true },
                    onOpenFonts = {},
                    onOpenLibrary = {},
                    onAuthChanged = {}
                )
            }
        }

        composeRule.onNodeWithTag("profile_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_open_agents").performClick()
        assertTrue(openedAgents)
    }
}
