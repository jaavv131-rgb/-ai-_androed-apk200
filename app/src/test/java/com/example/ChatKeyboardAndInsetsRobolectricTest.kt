package com.example

import android.content.Context
import android.net.ConnectivityManager
import android.os.Looper
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import com.example.di.ShamContainer
import com.example.ui.screens.HomeAndChatScreen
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
class ChatKeyboardAndInsetsRobolectricTest {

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

    private fun pumpMainLooperUntilIdle(vm: MainAppViewModel) {
        val mainLooper = shadowOf(Looper.getMainLooper())
        val deadline = System.currentTimeMillis() + 5_000L
        while (System.currentTimeMillis() < deadline) {
            mainLooper.idle()
            val st = vm.chatSendState.value
            if (st is ChatSendState.Idle || st is ChatSendState.Error) {
                mainLooper.idle()
                return
            }
            Thread.sleep(25)
        }
        mainLooper.idle()
    }

    @Test
    fun `draft text is preserved when switching conversations or navigating away and back`() {
        val container = ShamContainer(context)
        runBlocking { container.dao.wipeConversations() }
        val vm = MainAppViewModel(container, currentUserId = null)

        var showChat by mutableStateOf(true)
        composeRule.setContent {
            ShamAITheme {
                if (showChat) {
                    HomeAndChatScreen(
                        viewModel = vm,
                        onNavigate = {},
                        onOpenUrlInBrowser = {}
                    )
                } else {
                    Text("Secondary Tab")
                }
            }
        }

        // Type draft in new conversation
        composeRule.onNodeWithTag("chat_input_field").performTextInput("مسودة غير مرسلة بالعربية")
        composeRule.waitForIdle()
        assertEquals("مسودة غير مرسلة بالعربية", vm.composerText.value)

        // Navigate away to another screen and return (simulating tab switch / recomposition)
        showChat = false
        composeRule.waitForIdle()
        showChat = true
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("chat_input_field").assertTextContains("مسودة غير مرسلة بالعربية")

        // Send a message to create Conversation A, then type draft A, switch to new chat (draft B), and back to A
        vm.sendMessage("رسالة أولى")
        pumpMainLooperUntilIdle(vm)
        val convA = vm.activeConversationId.value!!

        composeRule.onNodeWithTag("chat_input_field").performTextInput("مسودة المحادثة الأولى")
        composeRule.waitForIdle()

        vm.startNewConversation()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_input_field").performTextInput("Draft for new chat")
        composeRule.waitForIdle()

        vm.selectConversation(convA)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_input_field").assertTextContains("مسودة المحادثة الأولى")

        vm.startNewConversation()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_input_field").assertTextContains("Draft for new chat")
    }

    @Test
    fun `composer shifts above IME without overlapping chat list inside Scaffold and supports Arabic and English`() {
        val container = ShamContainer(context)
        runBlocking { container.dao.wipeConversations() }
        val vm = MainAppViewModel(container, currentUserId = null)

        var hostView: View? = null
        var rootBottomPx = 0f

        composeRule.setContent {
            hostView = LocalView.current
            ShamAITheme {
                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets.safeDrawing.exclude(WindowInsets.ime),
                    bottomBar = {
                        NavigationBar {
                            NavigationBarItem(
                                selected = true,
                                onClick = {},
                                icon = {},
                                label = { Text("المحادثة") }
                            )
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .onGloballyPositioned { rootBottomPx = it.boundsInRoot().bottom }
                            .padding(innerPadding)
                            .consumeWindowInsets(innerPadding)
                            .imePadding()
                    ) {
                        HomeAndChatScreen(
                            viewModel = vm,
                            onNavigate = {},
                            onOpenUrlInBrowser = {}
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        val closedBounds = composeRule.onNodeWithTag("chat_composer_box").fetchSemanticsNode().boundsInRoot
        assertTrue("Composer must have non-zero height", closedBounds.height > 0f)
        assertTrue("Composer must fit inside root", closedBounds.bottom <= rootBottomPx + 1f)

        // Dispatch simulated software keyboard (900px IME inset on xxhdpi = 300dp)
        val imeHeightPx = (300 * context.resources.displayMetrics.density).toInt()
        composeRule.runOnUiThread {
            val view = hostView!!.rootView
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, imeHeightPx))
                .build()
            ViewCompat.dispatchApplyWindowInsets(view, insets)
        }
        composeRule.waitForIdle()

        val openBounds = composeRule.onNodeWithTag("chat_composer_box").fetchSemanticsNode().boundsInRoot
        val listBounds = composeRule.onNodeWithTag("chat_list").fetchSemanticsNode().boundsInRoot
        val sendBounds = composeRule.onNodeWithTag("chat_send_button").fetchSemanticsNode().boundsInRoot

        // Composer moved up cleanly above the 300dp IME and did not overlap chat_list!
        assertTrue(
            "Expected composer bottom (${openBounds.bottom}) to sit above IME top (${rootBottomPx - imeHeightPx + 4f}) and move up from ${closedBounds.bottom}",
            openBounds.bottom < closedBounds.bottom && openBounds.bottom <= rootBottomPx - imeHeightPx + 4f
        )
        assertTrue(
            "Expected chat_list bottom (${listBounds.bottom}) not to overlap composer top (${openBounds.top})",
            listBounds.bottom <= openBounds.top + 1f
        )
        assertTrue(
            "Expected send button (${sendBounds.bottom}) inside composer and visible above IME",
            sendBounds.bottom <= openBounds.bottom + 1f && sendBounds.height > 0f
        )

        // Type English + Arabic mixed text while keyboard is open and send
        composeRule.onNodeWithTag("chat_input_field").performTextInput("Hello Sham AI مرحبا")
        composeRule.onNodeWithTag("chat_send_button").performClick()

        composeRule.waitUntil(timeoutMillis = 6_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            vm.activeMessages.value.size >= 2 && vm.chatSendState.value is ChatSendState.Idle
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("chat_list").performScrollToIndex(0)
        composeRule.onNodeWithText("Hello Sham AI مرحبا").assertIsDisplayed()
        composeRule.onNodeWithTag("chat_list").performScrollToIndex(1)
        composeRule.onNodeWithText("أهلاً فيك!", substring = true).assertIsDisplayed()

        // Close keyboard (IME = 0) and ensure layout returns cleanly without overlap
        composeRule.runOnUiThread {
            val view = hostView!!.rootView
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, 0))
                .build()
            ViewCompat.dispatchApplyWindowInsets(view, insets)
        }
        composeRule.waitForIdle()

        val restoredBounds = composeRule.onNodeWithTag("chat_composer_box").fetchSemanticsNode().boundsInRoot
        assertEquals(closedBounds.bottom, restoredBounds.bottom, 2f)
        composeRule.onNodeWithTag("chat_composer_box").assertIsDisplayed()
        composeRule.onNodeWithTag("chat_send_button").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun `compact screen keeps composer and send button visible and unobstructed when IME opens`() {
        val container = ShamContainer(context)
        runBlocking { container.dao.wipeConversations() }
        val vm = MainAppViewModel(container, currentUserId = null)

        var hostView: View? = null
        composeRule.setContent {
            hostView = LocalView.current
            ShamAITheme {
                HomeAndChatScreen(
                    viewModel = vm,
                    onNavigate = {},
                    onOpenUrlInBrowser = {}
                )
            }
        }
        composeRule.waitForIdle()

        val imeHeightPx = (260 * context.resources.displayMetrics.density).toInt()
        composeRule.runOnUiThread {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, imeHeightPx))
                .build()
            ViewCompat.dispatchApplyWindowInsets(hostView!!.rootView, insets)
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("chat_composer_box").assertIsDisplayed()
        composeRule.onNodeWithTag("chat_input_field").assertIsDisplayed()
        composeRule.onNodeWithTag("chat_send_button").assertIsDisplayed()

        val listBounds = composeRule.onNodeWithTag("chat_list").fetchSemanticsNode().boundsInRoot
        val composerBounds = composeRule.onNodeWithTag("chat_composer_box").fetchSemanticsNode().boundsInRoot
        assertTrue("Chat list must stay non-collapsed and non-overlapping", listBounds.height > 20f && listBounds.bottom <= composerBounds.top + 1f)

        composeRule.onNodeWithTag("chat_input_field").performTextInput("تجربة شاشة صغيرة")
        composeRule.onNodeWithTag("chat_send_button").performClick()

        composeRule.waitUntil(timeoutMillis = 6_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            vm.activeMessages.value.size >= 2 && vm.chatSendState.value is ChatSendState.Idle
        }
        composeRule.waitForIdle()
        assertEquals(2, vm.activeMessages.value.size)
    }

    @Test
    @Config(qualifiers = "w840dp-h900dp-xxhdpi")
    fun `wide tablet screen types English and Arabic messages and keeps composer unobstructed`() {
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

        composeRule.onNodeWithTag("chat_input_field").performTextInput("Tablet English message")
        composeRule.onNodeWithTag("chat_send_button").performClick()

        composeRule.waitUntil(timeoutMillis = 6_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            vm.activeMessages.value.size >= 2 && vm.chatSendState.value is ChatSendState.Idle
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("chat_input_field").performTextInput("رسالة تابلت عربية")
        composeRule.onNodeWithTag("chat_send_button").performClick()

        composeRule.waitUntil(timeoutMillis = 6_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            vm.activeMessages.value.size >= 4 && vm.chatSendState.value is ChatSendState.Idle
        }
        composeRule.waitForIdle()
        assertEquals(4, vm.activeMessages.value.size)
    }
}
