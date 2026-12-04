package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.data.MatchedRegisteredContact
import com.example.model.CallSession
import com.example.model.CallStatus
import com.example.model.CallType
import com.example.model.Chat
import com.example.model.ChatMessage
import com.example.model.ChatType
import com.example.model.MediaType
import com.example.model.PublicProfile
import com.example.model.ReportCategory
import com.example.model.ReportStatus
import com.example.model.StatusUpdate
import com.example.model.UiState
import com.example.model.UserPrivate
import com.example.model.UserReport
import com.example.ui.admin.AdminDashboardScreen
import com.example.ui.auth.AuthScreen
import com.example.ui.calls.CallsTabScreen
import com.example.ui.chats.ChatRoomScreen
import com.example.ui.chats.ChatsTabScreen
import com.example.ui.chats.ContactDiscoveryScreen
import com.example.ui.chats.GroupCreationScreen
import com.example.ui.settings.SettingsAndProfileScreen
import com.example.ui.status.StatusTabScreen
import com.example.ui.theme.ConnectNowTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ConnectNowUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun authScreen_rendersBrandingAndGoogleSignInButton() {
        composeTestRule.setContent {
            ConnectNowTheme(themePreference = "dark") {
                AuthScreen(onAuthSuccess = {})
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("CONNECT NOW").assertIsDisplayed()
        composeTestRule.onNodeWithTag("google_sign_in_button")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsEnabled()
    }

    @Test
    fun chatsTab_filtersChatsAndOpensDiscoveryAndChat() {
        var openedChatId: String? = null
        var openedDiscovery = false
        val peer = PublicProfile(uid = "u2", displayName = "Bob Builder", handle = "bob_b", online = true)
        val chat = Chat(
            id = "dm_u1_u2",
            chatType = ChatType.DIRECT.wire,
            memberUids = listOf("u1", "u2"),
            adminUids = listOf("u1"),
            lastMessageText = "Hey, meeting at 3?",
            lastMessageSenderId = "u2",
            lastMessageType = MediaType.TEXT.wire
        )

        composeTestRule.setContent {
            ConnectNowTheme(themePreference = "light") {
                ChatsTabScreen(
                    currentUserId = "u1",
                    chatsState = UiState.Success(listOf(chat)),
                    contactsState = UiState.Success(listOf(peer)),
                    blockedUids = emptyList(),
                    onOpenChat = { openedChatId = it },
                    onStartDirectChat = {},
                    onOpenContactDiscovery = { openedDiscovery = true },
                    onOpenGroupCreator = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Bob Builder").assertIsDisplayed()
        composeTestRule.onNodeWithTag("chat_item_dm_u1_u2").performClick()
        assertEquals("dm_u1_u2", openedChatId)

        composeTestRule.onNodeWithTag("new_chat_fab").performClick()
        assertTrue(openedDiscovery)
    }

    @Test
    fun chatRoomScreen_sendsMessageAndDisplaysExistingMessages() {
        var sentText: String? = null
        val peer = PublicProfile(uid = "u2", displayName = "Maya Lin", handle = "maya", online = true)
        val chat = Chat(
            id = "dm_u1_u2",
            chatType = ChatType.DIRECT.wire,
            memberUids = listOf("u1", "u2"),
            adminUids = listOf("u1")
        )
        val existingMsg = ChatMessage(
            id = "m1",
            chatId = "dm_u1_u2",
            senderId = "u2",
            senderName = "Maya Lin",
            memberUids = listOf("u1", "u2"),
            text = "Welcome to CONNECT NOW!"
        )

        composeTestRule.setContent {
            ConnectNowTheme(themePreference = "dark") {
                ChatRoomScreen(
                    currentUserId = "u1",
                    currentUserName = "Alice",
                    readReceiptsEnabled = true,
                    chat = chat,
                    messagesState = UiState.Success(listOf(existingMsg)),
                    contactsById = mapOf("u2" to peer),
                    blockedUids = emptyList(),
                    sending = false,
                    errorBanner = null,
                    onClearError = {},
                    onBack = {},
                    onMarkMessagesRead = {},
                    onSendText = { sentText = it },
                    onSendImage = { _, _ -> },
                    onSendAttachment = { _, _, _ -> },
                    onStartCall = { _, _ -> },
                    onToggleBlock = {},
                    onReportUser = { _, _, _, _ -> },
                    onUpdateGroup = { _, _ -> }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Welcome to CONNECT NOW!").assertIsDisplayed()
        composeTestRule.onNodeWithTag("message_composer_input").performTextInput("Hello Maya!")
        composeTestRule.onNodeWithTag("send_message_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals("Hello Maya!", sentText)
    }

    @Test
    fun groupCreationScreen_createsGroupWithSelectedMembers() {
        var createdName: String? = null
        var createdMembers: List<String> = emptyList()
        val peer = PublicProfile(uid = "u2", displayName = "Samir Patel", handle = "samir")

        composeTestRule.setContent {
            ConnectNowTheme {
                GroupCreationScreen(
                    currentUserId = "u1",
                    contactsState = UiState.Success(listOf(peer)),
                    blockedUids = emptyList(),
                    onBack = {},
                    onCreateGroup = { name, members ->
                        createdName = name
                        createdMembers = members
                    }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("group_name_input").performTextInput("Engineering Team")
        composeTestRule.onNodeWithText("Samir Patel").performClick()
        composeTestRule.onNodeWithTag("confirm_create_group_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals("Engineering Team", createdName)
        assertEquals(listOf("u2"), createdMembers)
    }

    @Test
    fun adminDashboardScreen_rendersUsersAndReports() {
        val users = listOf(PublicProfile(uid = "u2", displayName = "Spammer", handle = "spammer", suspended = false))
        val reports = listOf(
            UserReport(
                id = "r1",
                reporterId = "u1",
                reporterName = "Alice",
                reportedUserId = "u2",
                reportedUserName = "Spammer",
                category = ReportCategory.SPAM.wire,
                reason = "Sending repeated ads",
                status = ReportStatus.OPEN.wire
            )
        )

        composeTestRule.setContent {
            ConnectNowTheme(themePreference = "dark") {
                AdminDashboardScreen(
                    currentUserId = "admin1",
                    usersState = UiState.Success(users),
                    reportsState = UiState.Success(reports),
                    onBack = {},
                    onToggleSuspendUser = { _, _ -> },
                    onUpdateReportStatus = { _, _, _ -> }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Open Reports").assertIsDisplayed()
        composeTestRule.onNodeWithText("Spammer").assertIsDisplayed()
    }

    @Test
    fun statusTabScreen_displaysStatusesAndPostsNew24HourStatus() {
        var postedCaption: String? = null
        val existingStatus = StatusUpdate(
            id = "st1",
            userId = "u2",
            authorName = "Maya Lin",
            caption = "Shipping CONNECT NOW today!",
            expiresAtEpochMs = System.currentTimeMillis() + 3_600_000L
        )

        composeTestRule.setContent {
            ConnectNowTheme(themePreference = "dark") {
                StatusTabScreen(
                    currentUserId = "u1",
                    statusesState = UiState.Success(listOf(existingStatus)),
                    blockedUids = emptyList(),
                    onPostStatus = { caption, _, _, _ -> postedCaption = caption },
                    onMarkViewed = {},
                    onDeleteStatus = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Shipping CONNECT NOW today!").assertIsDisplayed()
        composeTestRule.onNodeWithTag("add_status_fab").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("status_caption_input").performTextInput("Live from Android!")
        composeTestRule.onNodeWithTag("post_status_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals("Live from Android!", postedCaption)
    }

    @Test
    fun callsTabScreen_rendersHistoryAndRedialsPeer() {
        var redialedPeerId: String? = null
        var redialedType: CallType? = null
        val peer = PublicProfile(uid = "u2", displayName = "Samir Patel", handle = "samir", online = true)
        val call = CallSession(
            id = "call1",
            callerId = "u1",
            callerName = "Alice",
            calleeId = "u2",
            calleeName = "Samir Patel",
            participantUids = listOf("u1", "u2"),
            callType = CallType.VIDEO.wire,
            status = CallStatus.ENDED.wire,
            durationSeconds = 95
        )

        composeTestRule.setContent {
            ConnectNowTheme(themePreference = "light") {
                CallsTabScreen(
                    currentUserId = "u1",
                    callsState = UiState.Success(listOf(call)),
                    contactsById = mapOf("u2" to peer),
                    hasCustomTurn = false,
                    onRedial = { target, type ->
                        redialedPeerId = target.uid
                        redialedType = type
                    },
                    onDiscoverContacts = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Samir Patel").assertIsDisplayed()
        composeTestRule.onNodeWithTag("call_history_item_call1").performClick()
        composeTestRule.waitForIdle()
        assertEquals("u2", redialedPeerId)
        assertEquals(CallType.VIDEO, redialedType)
    }

    @Test
    fun contactDiscoveryScreen_showsSyncButtonAndMatchedRegisteredContacts() {
        val matchedPeer = PublicProfile(
            uid = "u2",
            displayName = "Maya Lin",
            handle = "maya",
            phoneNumber = "+1 555 987 6543",
            normalizedPhone = "15559876543",
            online = true
        )
        val otherPeer = PublicProfile(uid = "u3", displayName = "Samir Patel", handle = "samir")
        var chattedPeerId: String? = null

        composeTestRule.setContent {
            ConnectNowTheme(themePreference = "dark") {
                ContactDiscoveryScreen(
                    currentUserId = "u1",
                    contactsState = UiState.Success(listOf(matchedPeer, otherPeer)),
                    blockedUids = emptyList(),
                    matchedContactsState = UiState.Success(
                        listOf(
                            MatchedRegisteredContact(
                                profile = matchedPeer,
                                deviceContactName = "Work Bestie",
                                matchedPhone = "+1 555 987 6543"
                            )
                        )
                    ),
                    hasSyncedContacts = true,
                    deviceContactsCount = 5,
                    onBack = {},
                    onStartDirectChat = { chattedPeerId = it.uid },
                    onStartCall = { _, _ -> }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sync_contacts_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("REGISTERED DEVICE CONTACTS (1)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Work Bestie").assertIsDisplayed()
        composeTestRule.onNodeWithTag("matched_contact_row_u2").performClick()
        assertEquals("u2", chattedPeerId)
    }

    @Test
    fun settingsScreen_editsAndSavesPhoneNumber() {
        var savedPhone: String? = null
        val userPrivate = UserPrivate(uid = "u1", email = "alice@example.com", displayName = "Alice")
        val publicProfile = PublicProfile(uid = "u1", displayName = "Alice", handle = "alice_v", bio = "Hey")

        composeTestRule.setContent {
            ConnectNowTheme(themePreference = "light") {
                SettingsAndProfileScreen(
                    userPrivate = userPrivate,
                    publicProfile = publicProfile,
                    contactsById = emptyMap(),
                    isAdmin = false,
                    themePreference = "light",
                    onSaveProfile = { _, _, _, phone, _ -> savedPhone = phone },
                    onSaveSettings = { _, _, _, _, _, _, _, _ -> },
                    onUnblockUser = {},
                    onOpenAdminDashboard = {},
                    onSignOut = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("edit_profile_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("profile_phone_input").performTextInput("+1 555 234 5678")
        composeTestRule.onNodeWithTag("save_profile_dialog_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals("+1 555 234 5678", savedPhone)
    }
}
