package com.example

import android.content.Context
import android.net.ConnectivityManager
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.remote.ChatDirectoryProfileDto
import com.example.data.remote.ShamSearchMode
import com.example.data.remote.UserProfileDto
import com.example.di.ShamContainer
import com.example.ui.components.AccountStatusCard
import com.example.ui.components.ContactsAndSearchTabContent
import com.example.ui.components.ShamStatusComposerDialog
import com.example.ui.components.UnverifiedPhoneEditorCard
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
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowNetworkCapabilities
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class ShamMapsAndChatIntegrationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        if (com.google.firebase.FirebaseApp.getApps(context).isEmpty()) {
            com.google.firebase.FirebaseApp.initializeApp(context) ?: com.google.firebase.FirebaseApp.initializeApp(
                context,
                com.google.firebase.FirebaseOptions.Builder()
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

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test
    fun `user bubbles always appear on physical left and Sham AI replies on physical right for Arabic and English`() {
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

        // 1. Short Arabic message
        composeRule.onNodeWithTag("chat_input_field").performTextInput("مرحبا شام")
        composeRule.onNodeWithTag("chat_send_button").performClick()
        composeRule.waitUntil(timeoutMillis = 6_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            vm.activeMessages.value.size >= 2 && vm.chatSendState.value is ChatSendState.Idle
        }

        // 2. Pure English message (must STILL stay on physical LEFT!)
        composeRule.onNodeWithTag("chat_input_field").performTextInput("Hello Sham AI")
        composeRule.onNodeWithTag("chat_send_button").performClick()
        composeRule.waitUntil(timeoutMillis = 6_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            vm.activeMessages.value.size >= 4 && vm.chatSendState.value is ChatSendState.Idle
        }

        // 3. Long wrapping Arabic message
        val longArabic = "هذه رسالة عربية طويلة جداً لاختبار التفاف النص التلقائي داخل فقاعة المستخدم دون أن يتجاوز حدود الفقاعة أو يتداخل مع الطرف المقابل في الشاشة."
        composeRule.onNodeWithTag("chat_input_field").performTextInput(longArabic)
        composeRule.onNodeWithTag("chat_send_button").performClick()
        composeRule.waitUntil(timeoutMillis = 6_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            vm.activeMessages.value.size >= 6 && vm.chatSendState.value is ChatSendState.Idle
        }

        val listBounds = composeRule.onNodeWithTag("chat_list").fetchSemanticsNode().boundsInRoot

        composeRule.onNodeWithTag("chat_list").performScrollToIndex(0)
        composeRule.waitForIdle()
        val arUserBounds = composeRule.onNode(
            hasTestTag("user_message_bubble") and hasAnyDescendant(hasText("مرحبا شام"))
        ).fetchSemanticsNode().boundsInRoot
        val arAiBounds = composeRule.onAllNodesWithTag("ai_message_bubble")
            .fetchSemanticsNodes()
            .minBy { it.boundsInRoot.top }
            .boundsInRoot

        assertTrue(
            "Arabic user bubble left=${arUserBounds.left} must sit near left edge & left of AI bubble left=${arAiBounds.left}",
            arUserBounds.left < arAiBounds.left && arUserBounds.right < arAiBounds.right
        )
        assertTrue(
            "Sham AI reply top=${arAiBounds.top} must follow user bubble bottom=${arUserBounds.bottom}",
            arAiBounds.top >= arUserBounds.bottom
        )

        composeRule.onAllNodesWithTag("user_copy_button")[0].assertIsDisplayed()
        composeRule.onAllNodesWithTag("user_share_button")[0].assertIsDisplayed()
        composeRule.onAllNodesWithTag("user_edit_button")[0].assertIsDisplayed()
        composeRule.onAllNodesWithTag("ai_copy_button")[0].assertIsDisplayed()
        composeRule.onAllNodesWithTag("ai_share_button")[0].assertIsDisplayed()
        composeRule.onAllNodesWithTag("ai_regenerate_button")[0].assertIsDisplayed()

        composeRule.onNodeWithTag("chat_list").performScrollToIndex(2)
        composeRule.waitForIdle()
        val enUserBounds = composeRule.onNode(
            hasTestTag("user_message_bubble") and hasAnyDescendant(hasText("Hello Sham AI"))
        ).fetchSemanticsNode().boundsInRoot
        val enAiBounds = composeRule.onAllNodesWithTag("ai_message_bubble")
            .fetchSemanticsNodes()
            .filter { it.boundsInRoot.top >= enUserBounds.bottom }
            .minBy { it.boundsInRoot.top }
            .boundsInRoot
        assertTrue(
            "English user bubble left=${enUserBounds.left} must stay on physical left (${arUserBounds.left} ± 8)",
            abs(enUserBounds.left - arUserBounds.left) <= 8f
        )
        assertTrue(
            "AI bubble right=${enAiBounds.right} must stay on physical right (${arAiBounds.right} ± 8)",
            abs(enAiBounds.right - arAiBounds.right) <= 8f
        )

        composeRule.onNodeWithTag("chat_list").performScrollToIndex(4)
        composeRule.waitForIdle()
        val longUserBounds = composeRule.onNode(
            hasTestTag("user_message_bubble") and hasAnyDescendant(hasText(longArabic))
        ).fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Long bubble (h=${longUserBounds.height}, w=${longUserBounds.width}) must wrap onto multiple lines vs short (h=${arUserBounds.height}, w=${arUserBounds.width})",
            longUserBounds.height > arUserBounds.height && longUserBounds.width > arUserBounds.width
        )
        assertTrue(
            "Long bubble width (${longUserBounds.width}) must stay capped within responsive max width (< ${listBounds.width * 0.85f})",
            longUserBounds.width < listBounds.width * 0.85f
        )
        assertTrue(
            "Long bubble must stay aligned on physical left (${longUserBounds.left} vs ${arUserBounds.left})",
            abs(longUserBounds.left - arUserBounds.left) <= 8f
        )
    }

    @Test
    fun `AccountStatusCard uses Google-only sign in and hides email-password inputs`() {
        composeRule.setContent {
            ShamAITheme {
                AccountStatusCard(
                    userEmail = null,
                    displayName = null,
                    photoUrl = null,
                    onSyncNow = {},
                    onSignOut = {},
                    onAuthSuccess = {}
                )
            }
        }

        composeRule.onNodeWithTag("google_sign_in_button").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_email_input").assertDoesNotExist()
        composeRule.onNodeWithTag("auth_password_input").assertDoesNotExist()
    }

    @Test
    fun `UnverifiedPhoneEditorCard displays unverified badge and accepts phone edit`() {
        var savedCountry = ""
        var savedRaw = ""
        var savedSearchable = false

        composeRule.setContent {
            ShamAITheme {
                UnverifiedPhoneEditorCard(
                    userProfile = UserProfileDto(
                        id = "u1",
                        userId = "u1",
                        displayName = "خالد",
                        phoneCountryCode = "+963",
                        phoneNumber = "+963991234567",
                        phoneVerified = false
                    ),
                    directoryProfile = ChatDirectoryProfileDto(
                        id = "u1",
                        userId = "u1",
                        displayName = "خالد",
                        searchableByPhone = false
                    ),
                    isBusy = false,
                    onSavePhone = { cc, raw, s ->
                        savedCountry = cc
                        savedRaw = raw
                        savedSearchable = s
                    },
                    onDeletePhone = {}
                )
            }
        }

        composeRule.onNodeWithTag("phone_verification_badge").assertIsDisplayed()
        composeRule.onNodeWithText("غير موثّق").assertIsDisplayed()
        composeRule.onNodeWithTag("phone_searchable_switch").performClick()
        composeRule.onNodeWithTag("save_phone_button").performClick()
        composeRule.waitForIdle()

        assertEquals("+963", savedCountry)
        assertEquals("991234567", savedRaw)
        assertTrue(savedSearchable)
    }

    @Test
    fun `ContactsAndSearchTabContent shows privacy disclosure dialog before contacts sync permission`() {
        composeRule.setContent {
            ShamAITheme {
                ContactsAndSearchTabContent(
                    uid = "u1",
                    userProfile = UserProfileDto(id = "u1", userId = "u1", displayName = "خالد"),
                    myProfile = ChatDirectoryProfileDto(id = "u1", userId = "u1", displayName = "خالد"),
                    savedContacts = emptyList(),
                    syncedContacts = emptyList(),
                    searchQuery = "",
                    searchMode = ShamSearchMode.AUTO,
                    searchResults = emptyList(),
                    isSearching = false,
                    searchError = null,
                    isBusy = false,
                    onSearchQueryChange = {},
                    onSearchModeChange = {},
                    onSearchSubmit = {},
                    onStartChatWithPeer = {},
                    onAddContact = {},
                    onStartChatWithSaved = { _, _ -> },
                    onRemoveSavedContact = {},
                    onSyncContacts = {},
                    onDisableContactsSyncAndDelete = {},
                    onSavePhone = { _, _, _ -> },
                    onDeletePhone = {},
                    onPermissionDeniedBanner = {}
                )
            }
        }

        composeRule.onNodeWithTag("sham_user_search_input").assertIsDisplayed()
        composeRule.onNodeWithTag("sync_contacts_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("contacts_sync_disclosure_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("contacts_disclosure_confirm_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("contacts_disclosure_cancel_btn").performClick()
    }

    @Test
    fun `ShamStatusComposerForm supports except audience exclusion list`() {
        var publishedMode = ""
        var publishedExcluded: List<String> = emptyList()

        composeRule.setContent {
            ShamAITheme {
                androidx.compose.material3.Surface {
                    com.example.ui.components.ShamStatusComposerForm(
                        initialIsMedia = false,
                        isVideo = false,
                        contactPairs = listOf("u2" to "أحمد", "u3" to "سارة"),
                        onPublish = { _, mode, list ->
                            publishedMode = mode
                            publishedExcluded = list
                        },
                        onDismiss = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("status_caption_input").performTextInput("صباح الخير")
        composeRule.onNodeWithTag("status_audience_except").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("أحمد").performClick()
        composeRule.onNodeWithTag("publish_status_confirm_btn").performClick()
        composeRule.waitForIdle()

        assertEquals("except", publishedMode)
        assertEquals(listOf("u2"), publishedExcluded)
    }

    @Test
    fun `ShamMapsRepository parses coordinates nominatim search osrm directions and polylines accurately`() {
        val parsed = com.example.data.remote.ShamMapsRepository.parseLocationCoordinates("33.513807, 36.276528")
        assertTrue(parsed != null)
        assertEquals(33.513807, parsed!!.first, 0.0001)
        assertEquals(36.276528, parsed.second, 0.0001)
        assertEquals(null, com.example.data.remote.ShamMapsRepository.parseLocationCoordinates("invalid"))

        val distMeters = com.example.data.remote.ShamMapsRepository.haversineMeters(33.5138, 36.2765, 36.2021, 37.1343)
        assertTrue("Damascus to Aleppo distance should exceed 300km, got $distMeters", distMeters > 300_000.0)

        val decoded = com.example.data.remote.ShamMapsRepository.decodePolyline("_p~iF~ps|U_ulLnnqC_mqNvxq`@")
        assertEquals(3, decoded.size)
        assertEquals(38.5, decoded[0].first, 0.01)
        assertEquals(-120.2, decoded[0].second, 0.01)

        val nominatimJson = """
            [
              {
                "osm_id": 1001,
                "lat": "33.5138",
                "lon": "36.2765",
                "name": "Umayyad Square",
                "display_name": "ساحة الأمويين، دمشق، سوريا",
                "class": "place",
                "type": "square",
                "namedetails": { "name:ar": "ساحة الأمويين" }
              }
            ]
        """.trimIndent()
        val places = com.example.data.remote.ShamMapsRepository.parseNominatimSearchJson(nominatimJson)
        assertEquals(1, places.size)
        assertEquals("ساحة الأمويين", places.first().label)

        val osrmJson = """
            {
              "code": "Ok",
              "routes": [
                {
                  "distance": 4200.0,
                  "duration": 660.0,
                  "geometry": "_p~iF~ps|U_ulLnnqC",
                  "legs": [
                    {
                      "summary": "طريق الثورة",
                      "steps": [
                        {
                          "name": "طريق الثورة",
                          "distance": 500.0,
                          "duration": 90.0,
                          "maneuver": {
                            "type": "depart",
                            "modifier": "straight",
                            "bearing_after": 90,
                            "location": [36.2765, 33.5138]
                          }
                        },
                        {
                          "name": "ساحة الأمويين",
                          "distance": 0.0,
                          "duration": 0.0,
                          "maneuver": {
                            "type": "arrive",
                            "location": [36.2850, 33.5138]
                          }
                        }
                      ]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()
        val routes = com.example.data.remote.ShamMapsRepository.parseOsrmRoutesJson(
            osrmJson,
            com.example.data.remote.ShamTravelMode.DRIVING
        )
        assertEquals(1, routes.size)
        assertEquals("4.2 كم", routes.first().distanceText)
        assertTrue(routes.first().steps.first().instruction.contains("طريق الثورة"))
    }

    @Test
    fun `ShamMapsScreen displays open-source map with layers and theme controls`() {
        val container = ShamContainer(context)
        val mapsVm = com.example.viewmodel.ShamMapsViewModel(container)

        composeRule.setContent {
            ShamAITheme {
                com.example.ui.screens.ShamMapsScreen(
                    viewModel = mapsVm,
                    canShareToShamChat = true,
                    onShareLocationToShamChat = { _, _, _ -> },
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("sham_maps_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("maps_search_input").assertIsDisplayed()
        composeRule.onNodeWithTag("maps_my_location_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("maps_layers_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("maps_layers_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("maps_theme_light").performClick()
        composeRule.onNodeWithTag("maps_style_terrain").performClick()
        composeRule.waitForIdle()
        assertEquals(com.example.maps.MapThemeMode.LIGHT, mapsVm.themeMode.value)
        assertEquals(com.example.maps.MapStyleOption.TERRAIN, mapsVm.mapStyle.value)
    }

    @Test
    fun `AdminPanelScreen blocks unauthorized non-admin user behind zero-trust guard`() {
        val container = ShamContainer(context)
        val adminVm = com.example.viewmodel.AdminPanelViewModel(container, currentUserId = null)

        composeRule.setContent {
            ShamAITheme {
                com.example.ui.screens.AdminPanelScreen(
                    viewModel = adminVm,
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("admin_panel_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_access_denied_card").assertIsDisplayed()
    }
}
