package com.example

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkInfo
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ConversationEntity
import com.example.data.local.MessageEntity
import com.example.data.local.ShamDatabase
import com.example.di.ShamContainer
import com.example.ui.screens.HomeAndChatScreen
import com.example.ui.theme.ShamAITheme
import com.example.viewmodel.ChatSendState
import com.example.viewmodel.MainAppViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
class ChatSendFlowRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: ShamDatabase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, ShamDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        setNetworkOnline(false)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Suppress("DEPRECATION")
    private fun setNetworkOnline(online: Boolean) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val shadowCm = shadowOf(cm)
        val network = cm.activeNetwork
        if (!online) {
            if (network != null) {
                shadowCm.setNetworkCapabilities(network, ShadowNetworkCapabilities.newInstance())
            }
            shadowCm.setDefaultNetworkActive(false)
        } else {
            shadowCm.setDefaultNetworkActive(true)
            val targetNetwork = cm.activeNetwork
            if (targetNetwork != null) {
                val caps = ShadowNetworkCapabilities.newInstance()
                val shadowCaps = shadowOf(caps)
                shadowCaps.addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                shadowCaps.addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                shadowCm.setNetworkCapabilities(targetNetwork, caps)
            }
        }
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
    fun `saveMessageWithConversation inserts parent before child and preserves messages on update`() = runBlocking {
        val dao = db.shamDao()
        val convId = "conv-1"

        val conv1 = ConversationEntity(
            id = convId,
            title = "مرحبا",
            modelTier = "SHAM",
            lastPreview = "مرحبا",
            messageCount = 1
        )
        val msg1 = MessageEntity(
            id = "m1",
            conversationId = convId,
            role = "user",
            content = "مرحبا شام",
            modelUsed = "Sham"
        )
        dao.saveMessageWithConversation(conv1, msg1)

        val conv2 = conv1.copy(lastPreview = "أهلاً بك!", messageCount = 2)
        val msg2 = MessageEntity(
            id = "m2",
            conversationId = convId,
            role = "model",
            content = "أهلاً بك!",
            modelUsed = "Sham"
        )
        dao.saveMessageWithConversation(conv2, msg2)

        val conv3 = conv2.copy(lastPreview = "رسالة ثالثة", messageCount = 3)
        val msg3 = MessageEntity(
            id = "m3",
            conversationId = convId,
            role = "user",
            content = "رسالة ثالثة",
            modelUsed = "Sham"
        )
        dao.saveMessageWithConversation(conv3, msg3)

        val allMsgs = dao.getMessagesOnce(convId)
        assertEquals(3, allMsgs.size)
        assertEquals(listOf("مرحبا شام", "أهلاً بك!", "رسالة ثالثة"), allMsgs.map { it.content })
    }

    @Test
    fun `MainAppViewModel sends consecutive and long messages offline without crashing`() = runBlocking {
        setNetworkOnline(false)
        val container = ShamContainer(context)
        container.dao.wipeConversations()
        val vm = MainAppViewModel(container, currentUserId = null)

        // 1. First message (previously crashed with SQLiteConstraintException!)
        vm.sendMessage("مرحبا شلونك يا شام")
        // Attempt duplicate send immediately while busy — should be ignored
        vm.sendMessage("رسالة مكررة أثناء الإرسال")
        pumpMainLooperUntilIdle(vm)

        val convId = vm.activeConversationId.value
        assertNotNull(convId)
        var msgs = container.dao.getMessagesOnce(convId!!)
        assertEquals(2, msgs.size)
        assertEquals("user", msgs[0].role)
        assertEquals("مرحبا شلونك يا شام", msgs[0].content)
        assertEquals("model", msgs[1].role)

        // 2. Second consecutive message (math offline)
        vm.sendMessage("احسب 25 * 4")
        pumpMainLooperUntilIdle(vm)
        msgs = container.dao.getMessagesOnce(convId)
        assertEquals(4, msgs.size)
        assertTrue(msgs[3].content.contains("100"))

        // 3. Long message (4500 chars)
        val longText = "اختبار رسالة طويلة جداً باللغة العربية مع شام AI. ".repeat(90)
        vm.sendMessage(longText)
        pumpMainLooperUntilIdle(vm)
        msgs = container.dao.getMessagesOnce(convId)
        assertEquals(6, msgs.size)
        assertTrue(vm.chatSendState.value is ChatSendState.Idle)
        assertEquals("مرحبا شلونك يا شام", container.dao.getConversationOnce(convId)?.title)
    }

    @Test
    fun `MainAppViewModel catches cloud failure cleanly preserves prompt and succeeds on retry`() = runBlocking {
        setNetworkOnline(true)
        val container = ShamContainer(context)
        container.dao.wipeConversations()
        val vm = MainAppViewModel(container, currentUserId = null)
        assertTrue("Expected test network to report online", vm.isOnline())

        // Online without initialized Firebase fails safely into ChatSendState.Error instead of crashing
        vm.sendMessage("مرحبا من الإنترنت")
        pumpMainLooperUntilIdle(vm)

        val errState = vm.chatSendState.value as? ChatSendState.Error
        assertNotNull("Expected ChatSendState.Error, got ${vm.chatSendState.value}", errState)
        assertEquals("مرحبا من الإنترنت", errState?.failedPrompt)

        val convId = vm.activeConversationId.value!!
        var msgs = container.dao.getMessagesOnce(convId)
        // User message was preserved in Room!
        assertEquals(1, msgs.size)
        assertEquals("مرحبا من الإنترنت", msgs[0].content)

        // Switch offline and retry — should succeed without duplicating user message
        setNetworkOnline(false)
        vm.retryLastFailedSend()
        pumpMainLooperUntilIdle(vm)

        assertTrue(vm.chatSendState.value is ChatSendState.Idle)
        msgs = container.dao.getMessagesOnce(convId)
        assertEquals(2, msgs.size)
        assertEquals("user", msgs[0].role)
        assertEquals("model", msgs[1].role)
    }

    @Test
    fun `Compose HomeAndChatScreen typing and clicking Send delivers reply and supports retry without crash`() {
        setNetworkOnline(false)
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

        composeRule.onNodeWithTag("chat_input_field").performTextInput("مرحبا شلونك")
        composeRule.onNodeWithTag("chat_send_button").performClick()

        composeRule.waitUntil(timeoutMillis = 6_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            vm.activeMessages.value.size >= 2 && vm.chatSendState.value is ChatSendState.Idle
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("chat_list").performScrollToIndex(0)
        composeRule.onNodeWithText("مرحبا شلونك").assertIsDisplayed()
        composeRule.onNodeWithTag("chat_list").performScrollToIndex(1)
        composeRule.onNodeWithText("أهلاً فيك!", substring = true).assertIsDisplayed()
        assertFalse(vm.isSendingBusy())

        // Send a second consecutive message via UI
        composeRule.onNodeWithTag("chat_input_field").performTextInput("احسب 10 + 15")
        composeRule.onNodeWithTag("chat_send_button").performClick()

        composeRule.waitUntil(timeoutMillis = 6_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            vm.activeMessages.value.size >= 4 && vm.chatSendState.value is ChatSendState.Idle
        }
        composeRule.waitForIdle()
        assertEquals(4, vm.activeMessages.value.size)
        composeRule.onNodeWithTag("chat_list").performScrollToIndex(3)
        composeRule.onNodeWithText("25", substring = true).assertIsDisplayed()

        // Simulate network error -> error card displayed -> switch offline -> click Retry button
        setNetworkOnline(true)
        composeRule.onNodeWithTag("chat_input_field").performTextInput("رسالة مع انقطاع")
        composeRule.onNodeWithTag("chat_send_button").performClick()

        composeRule.waitUntil(timeoutMillis = 6_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            vm.chatSendState.value is ChatSendState.Error
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_list").performScrollToIndex(5)
        composeRule.onNodeWithTag("chat_error_card").assertIsDisplayed()
        composeRule.onNodeWithTag("chat_retry_button").assertIsDisplayed()

        setNetworkOnline(false)
        composeRule.onNodeWithTag("chat_retry_button").performClick()

        composeRule.waitUntil(timeoutMillis = 6_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            vm.activeMessages.value.size >= 6 && vm.chatSendState.value is ChatSendState.Idle
        }
        composeRule.waitForIdle()
        assertEquals(6, vm.activeMessages.value.size)
    }
}
