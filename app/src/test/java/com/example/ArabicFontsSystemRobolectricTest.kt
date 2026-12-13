package com.example

import android.content.Context
import android.net.ConnectivityManager
import android.os.Looper
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.font.FontFamily
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.SettingsDataStore
import com.example.di.ShamContainer
import com.example.ui.screens.HomeAndChatScreen
import com.example.ui.theme.ArabicFontOption
import com.example.ui.theme.ShamAITheme
import com.example.ui.theme.buildShamTypography
import com.example.viewmodel.ChatSendState
import com.example.viewmodel.MainAppViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
class ArabicFontsSystemRobolectricTest {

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
    fun `every Arabic font resource loads a valid distinct TTF Typeface and populates all 15 Typography roles`() {
        val loadedResIds = mutableSetOf<Int>()
        ArabicFontOption.entries.forEach { option ->
            assertTrue("Font resource id must be distinct for ${option.key}", loadedResIds.add(option.fontResId))
            val typeface = ResourcesCompat.getFont(context, option.fontResId)
            assertNotNull("TTF resource failed to load for ${option.key}", typeface)

            val typo = buildShamTypography(
                displayOption = option,
                bodyOption = option,
                applySelectedToAll = true
            )
            val expectedFamily = option.toFontFamily()
            listOf(
                typo.displayLarge, typo.displayMedium, typo.displaySmall,
                typo.headlineLarge, typo.headlineMedium, typo.headlineSmall,
                typo.titleLarge, typo.titleMedium, typo.titleSmall,
                typo.bodyLarge, typo.bodyMedium, typo.bodySmall,
                typo.labelLarge, typo.labelMedium, typo.labelSmall
            ).forEach { textStyle ->
                assertEquals("Typography role missed font ${option.key}", expectedFamily, textStyle.fontFamily)
            }
        }
        assertNotNull(ResourcesCompat.getFont(context, R.font.jetbrains_mono))
    }

    @Test
    fun `selecting each Arabic font updates live Compose Typography LocalTextStyle and chat immediately`() {
        val container = ShamContainer(context)
        runBlocking {
            container.dao.wipeConversations()
            container.settingsStore.restoreDefaultFont()
        }
        val vm = MainAppViewModel(container, currentUserId = null)

        var observedBodyFamily: FontFamily? = null
        var observedHeadlineFamily: FontFamily? = null
        var observedLabelFamily: FontFamily? = null
        var observedLocalTextFamily: FontFamily? = null

        composeRule.setContent {
            val settings by vm.settings.collectAsStateWithLifecycle()
            ShamAITheme(typographyPrefs = settings.typography) {
                observedBodyFamily = MaterialTheme.typography.bodyLarge.fontFamily
                observedHeadlineFamily = MaterialTheme.typography.headlineMedium.fontFamily
                observedLabelFamily = MaterialTheme.typography.labelLarge.fontFamily
                observedLocalTextFamily = LocalTextStyle.current.fontFamily
                HomeAndChatScreen(
                    viewModel = vm,
                    onNavigate = {},
                    onOpenUrlInBrowser = {}
                )
            }
        }

        // Send a message so user bubble + AI reply are visible in chat
        composeRule.onNodeWithTag("chat_input_field").performTextInput("مرحبا شام")
        composeRule.onNodeWithTag("chat_send_button").performClick()
        composeRule.waitUntil(timeoutMillis = 6_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            vm.activeMessages.value.size >= 2 && vm.chatSendState.value is ChatSendState.Idle
        }

        // Test every calligraphic and modern Arabic font via the quick font picker
        listOf(
            ArabicFontOption.THULUTH,
            ArabicFontOption.NASKH,
            ArabicFontOption.RUQAH,
            ArabicFontOption.DIWANI,
            ArabicFontOption.KUFI,
            ArabicFontOption.CAIRO,
            ArabicFontOption.TAJAWAL
        ).forEach { targetFont ->
            composeRule.onNodeWithTag("open_font_picker_button").performClick()
            composeRule.onNodeWithTag("font_picker_dialog").assertIsDisplayed()
            composeRule.onNodeWithTag("font_quick_option_${targetFont.key.lowercase()}")
                .performScrollTo()
                .performClick()

            composeRule.waitUntil(timeoutMillis = 5_000L) {
                shadowOf(Looper.getMainLooper()).idle()
                vm.settings.value.typography.selectedFont == targetFont &&
                    vm.settings.value.typography.applyToAllText &&
                    observedBodyFamily == targetFont.toFontFamily()
            }

            assertEquals("Font mismatch for ${targetFont.key}: prefs=${vm.settings.value.typography}", targetFont.toFontFamily(), observedBodyFamily)
            assertEquals(targetFont.toFontFamily(), observedHeadlineFamily)
            assertEquals(targetFont.toFontFamily(), observedLabelFamily)
            assertEquals(targetFont.toFontFamily(), observedLocalTextFamily)
            assertTrue(vm.settings.value.typography.applyToAllText)

            // Confirm & close dialog so next font cycle re-opens cleanly
            composeRule.onNodeWithText("تم").performClick()
            composeRule.waitForIdle()
        }

        // Verify quick Reset to Default button restores hybrid default
        composeRule.onNodeWithTag("open_font_picker_button").performClick()
        composeRule.onNodeWithTag("font_picker_restore_default").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            !vm.settings.value.typography.applyToAllText &&
                vm.settings.value.typography.selectedFont == ArabicFontOption.THULUTH &&
                observedHeadlineFamily == ArabicFontOption.THULUTH.toFontFamily() &&
                observedBodyFamily == ArabicFontOption.CAIRO.toFontFamily()
        }
        assertEquals(ArabicFontOption.THULUTH.toFontFamily(), observedHeadlineFamily)
        assertEquals(ArabicFontOption.CAIRO.toFontFamily(), observedBodyFamily)
    }

    @Test
    fun `selected font persists in DataStore across fresh instances and restores default cleanly`() = runBlocking {
        val store1 = SettingsDataStore(context)
        store1.setFontOption(ArabicFontOption.KUFI)

        val read1 = store1.settingsFlow.first()
        assertEquals(ArabicFontOption.KUFI, read1.typography.selectedFont)
        assertTrue(read1.typography.applyToAllText)
        assertFalse(read1.typography.applyThuluthToChats)

        // Fresh SettingsDataStore instance simulating app reopen
        val store2 = SettingsDataStore(context)
        val restored = store2.settingsFlow.first()
        assertEquals(ArabicFontOption.KUFI, restored.typography.selectedFont)
        assertTrue(restored.typography.applyToAllText)

        // Ensure another font overrides and persists cleanly too
        store2.setFontOption(ArabicFontOption.RUQAH)
        val afterRuqah = store2.settingsFlow.first()
        assertEquals(ArabicFontOption.RUQAH, afterRuqah.typography.selectedFont)
        assertNotEquals(ArabicFontOption.KUFI.toFontFamily(), afterRuqah.typography.selectedFont.toFontFamily())

        // Restore default font
        store2.restoreDefaultFont()
        val afterReset = store2.settingsFlow.first()
        assertEquals(ArabicFontOption.THULUTH, afterReset.typography.selectedFont)
        assertFalse(afterReset.typography.applyToAllText)
        assertEquals(1.0f, afterReset.typography.fontScale, 0.001f)
        assertEquals(400, afterReset.typography.fontWeightLevel)
    }
}
