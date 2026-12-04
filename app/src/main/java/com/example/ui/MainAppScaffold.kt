package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.DonutLarge
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DonutLarge
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.data.StatusCallAndAdminRepository
import com.example.data.ThemePreferences
import com.example.data.UserAndChatRepository
import com.example.data.signOutUser
import com.example.model.CallSession
import com.example.model.CallType
import com.example.model.PublicProfile
import com.example.model.UiState
import com.example.notifications.NotificationHelper
import com.example.ui.admin.AdminDashboardScreen
import com.example.ui.calls.ActiveCallScreen
import com.example.ui.calls.CallsTabScreen
import com.example.ui.calls.IncomingCallOverlayScreen
import com.example.ui.chats.ChatRoomScreen
import com.example.ui.chats.ChatsTabScreen
import com.example.ui.chats.ContactDiscoveryScreen
import com.example.ui.chats.GroupCreationScreen
import com.example.ui.settings.SettingsAndProfileScreen
import com.example.ui.status.StatusTabScreen
import com.example.viewmodel.CallViewModel
import com.example.viewmodel.ChatDetailViewModel
import com.example.viewmodel.MainViewModel
import com.google.firebase.firestore.FirebaseFirestore

const val ROUTE_HOME = "home"
const val ROUTE_DISCOVERY = "discovery"
const val ROUTE_CREATE_GROUP = "create_group"
const val ROUTE_CHAT_ROOM = "chat_room"
const val ROUTE_ADMIN = "admin"

private data class HomeTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)

private data class PendingCallRequest(
    val outgoingPeer: PublicProfile? = null,
    val outgoingType: CallType = CallType.AUDIO,
    val incomingCall: CallSession? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainAppScaffold(
    currentUserId: String,
    onThemePreferenceChanged: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val mainViewModel: MainViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                MainViewModel(
                    userChatRepo = UserAndChatRepository(db),
                    statusCallAdminRepo = StatusCallAndAdminRepository(db),
                    themePrefs = ThemePreferences(app),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val callViewModel: CallViewModel = viewModel(
        key = "call_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                CallViewModel(
                    appContext = app,
                    repo = StatusCallAndAdminRepository(db),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val userPrivate by mainViewModel.currentUserPrivate.collectAsStateWithLifecycle()
    val publicProfile by mainViewModel.currentPublicProfile.collectAsStateWithLifecycle()
    val contactsState by mainViewModel.discoverableUsers.collectAsStateWithLifecycle()
    val chatsState by mainViewModel.chatsState.collectAsStateWithLifecycle()
    val statusesState by mainViewModel.statusesState.collectAsStateWithLifecycle()
    val callsState by mainViewModel.callsState.collectAsStateWithLifecycle()
    val incomingRingingCall by mainViewModel.incomingRingingCall.collectAsStateWithLifecycle()
    val isAdmin by mainViewModel.isAdmin.collectAsStateWithLifecycle()
    val themePref by mainViewModel.themePreference.collectAsStateWithLifecycle()
    val actionMessage by mainViewModel.actionMessage.collectAsStateWithLifecycle()
    val matchedContactsState by mainViewModel.matchedContactsState.collectAsStateWithLifecycle()
    val deviceContactsCount by mainViewModel.deviceContactsCount.collectAsStateWithLifecycle()
    val hasSyncedContacts by mainViewModel.hasSyncedContacts.collectAsStateWithLifecycle()

    val activeCall by callViewModel.activeCall.collectAsStateWithLifecycle()
    val connectionLabel by callViewModel.connectionLabel.collectAsStateWithLifecycle()
    val elapsedSeconds by callViewModel.elapsedSeconds.collectAsStateWithLifecycle()
    val micMuted by callViewModel.micMuted.collectAsStateWithLifecycle()
    val speakerOn by callViewModel.speakerOn.collectAsStateWithLifecycle()
    val cameraEnabled by callViewModel.cameraEnabled.collectAsStateWithLifecycle()
    val localVideoTrack by callViewModel.localVideoTrack.collectAsStateWithLifecycle()
    val remoteVideoTrack by callViewModel.remoteVideoTrack.collectAsStateWithLifecycle()
    val callError by callViewModel.callError.collectAsStateWithLifecycle()

    val contactsById = remember(contactsState) {
        (contactsState as? UiState.Success)?.data.orEmpty().associateBy { it.uid }
    }

    LaunchedEffect(currentUserId) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            mainViewModel.syncLocalContacts(context)
        }
    }

    LaunchedEffect(themePref) {
        onThemePreferenceChanged(themePref)
    }

    LaunchedEffect(actionMessage) {
        val msg = actionMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        mainViewModel.clearActionMessage()
    }

    LaunchedEffect(callError) {
        val msg = callError ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        callViewModel.clearError()
    }

    // Online presence tied to foreground/background lifecycle
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, currentUserId) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mainViewModel.setOnlinePresence(true)
                Lifecycle.Event.ON_STOP -> mainViewModel.setOnlinePresence(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Local notification dispatch for incoming ringing calls & new messages
    var lastNotifiedCallId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(incomingRingingCall?.id) {
        val call = incomingRingingCall ?: return@LaunchedEffect
        if (call.id != lastNotifiedCallId && (userPrivate?.notificationsEnabled != false)) {
            lastNotifiedCallId = call.id
            NotificationHelper.showIncomingCallNotification(
                context = context,
                callId = call.id,
                callerName = call.callerName,
                isVideo = CallType.fromWire(call.callType) == CallType.VIDEO
            )
        }
    }

    var pendingCallRequest by remember { mutableStateOf<PendingCallRequest?>(null) }
    val callPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val req = pendingCallRequest ?: return@rememberLauncherForActivityResult
        pendingCallRequest = null
        val hasAudio = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val hasCam = grants[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

        if (req.incomingCall != null) {
            callViewModel.acceptIncomingCall(req.incomingCall, userPrivate, hasAudio, hasCam)
        } else if (req.outgoingPeer != null) {
            callViewModel.startOutgoingCall(
                callerProfile = publicProfile,
                callerPrivate = userPrivate,
                callee = req.outgoingPeer,
                callType = req.outgoingType,
                hasAudioPermission = hasAudio,
                hasCameraPermission = hasCam
            )
        }
    }

    fun launchCallWithPermissions(request: PendingCallRequest) {
        val isVideo = if (request.incomingCall != null) {
            CallType.fromWire(request.incomingCall.callType) == CallType.VIDEO
        } else {
            request.outgoingType == CallType.VIDEO
        }
        val hasAudio = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val needed = buildList {
            if (!hasAudio) add(Manifest.permission.RECORD_AUDIO)
            if (isVideo && !hasCam) add(Manifest.permission.CAMERA)
        }
        if (needed.isEmpty()) {
            if (request.incomingCall != null) {
                callViewModel.acceptIncomingCall(request.incomingCall, userPrivate, hasAudio, hasCam)
            } else if (request.outgoingPeer != null) {
                callViewModel.startOutgoingCall(publicProfile, userPrivate, request.outgoingPeer, request.outgoingType, hasAudio, hasCam)
            }
        } else {
            pendingCallRequest = request
            callPermissionLauncher.launch(needed.toTypedArray())
        }
    }

    if (userPrivate?.suspended == true || publicProfile?.suspended == true) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(Icons.Filled.Block, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(64.dp))
            Spacer(modifier = Modifier.height(16.dp))
            Text("Account Suspended", style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "Your CONNECT NOW account has been suspended by an administrator.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(onClick = {
                signOutUser(credentialManager, scope, beforeSignOut = { mainViewModel.prepareSignOutCleanup() })
            }) {
                Text("Sign Out")
            }
        }
        return
    }

    val currentActiveCall = activeCall
    if (currentActiveCall != null) {
        ActiveCallScreen(
            call = currentActiveCall,
            currentUserId = currentUserId,
            connectionLabel = connectionLabel,
            elapsedSeconds = elapsedSeconds,
            micMuted = micMuted,
            speakerOn = speakerOn,
            cameraEnabled = cameraEnabled,
            eglContext = callViewModel.getEglContext(),
            localVideoTrack = localVideoTrack,
            remoteVideoTrack = remoteVideoTrack,
            onToggleMic = { callViewModel.toggleMic() },
            onToggleSpeaker = { callViewModel.toggleSpeaker() },
            onToggleCamera = { callViewModel.toggleCamera() },
            onSwitchCamera = { callViewModel.switchCamera() },
            onEndCall = { callViewModel.endActiveCall() }
        )
        return
    }

    val ringingCall = incomingRingingCall
    if (ringingCall != null) {
        IncomingCallOverlayScreen(
            call = ringingCall,
            onAccept = { launchCallWithPermissions(PendingCallRequest(incomingCall = ringingCall)) },
            onDecline = { mainViewModel.declineIncomingCall(ringingCall.id) }
        )
        return
    }

    val navController = rememberNavController()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf(
        HomeTab(stringResource(R.string.nav_chats), Icons.Filled.ChatBubble, Icons.Outlined.ChatBubbleOutline, "tab_chats"),
        HomeTab(stringResource(R.string.nav_status), Icons.Filled.DonutLarge, Icons.Outlined.DonutLarge, "tab_status"),
        HomeTab(stringResource(R.string.nav_calls), Icons.Filled.Call, Icons.Outlined.Call, "tab_calls"),
        HomeTab(stringResource(R.string.nav_settings), Icons.Filled.Settings, Icons.Outlined.Settings, "tab_settings")
    )

    NavHost(navController = navController, startDestination = ROUTE_HOME) {
        composable(ROUTE_HOME) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp

                val mainContent: @Composable (Modifier) -> Unit = { contentModifier ->
                    Box(modifier = contentModifier) {
                        when (selectedTab) {
                            0 -> ChatsTabScreen(
                                currentUserId = currentUserId,
                                chatsState = chatsState,
                                contactsState = contactsState,
                                blockedUids = userPrivate?.blockedUids.orEmpty(),
                                matchedContacts = (matchedContactsState as? UiState.Success)?.data.orEmpty(),
                                onOpenChat = { chatId -> navController.navigate("$ROUTE_CHAT_ROOM/$chatId") },
                                onStartDirectChat = { peerUid ->
                                    mainViewModel.startDirectChat(peerUid) { chatId ->
                                        navController.navigate("$ROUTE_CHAT_ROOM/$chatId")
                                    }
                                },
                                onOpenContactDiscovery = { navController.navigate(ROUTE_DISCOVERY) },
                                onOpenGroupCreator = { navController.navigate(ROUTE_CREATE_GROUP) }
                            )
                            1 -> StatusTabScreen(
                                currentUserId = currentUserId,
                                statusesState = statusesState,
                                blockedUids = userPrivate?.blockedUids.orEmpty(),
                                onPostStatus = { caption, type, data, bg -> mainViewModel.postStatus(caption, type, data, bg) },
                                onMarkViewed = { statusId -> mainViewModel.markStatusViewed(statusId) },
                                onDeleteStatus = { statusId -> mainViewModel.deleteStatus(statusId) }
                            )
                            2 -> CallsTabScreen(
                                currentUserId = currentUserId,
                                callsState = callsState,
                                contactsById = contactsById,
                                hasCustomTurn = !userPrivate?.turnServerUrl.isNullOrBlank(),
                                onRedial = { peer, callType ->
                                    launchCallWithPermissions(PendingCallRequest(outgoingPeer = peer, outgoingType = callType))
                                },
                                onDiscoverContacts = { navController.navigate(ROUTE_DISCOVERY) }
                            )
                            else -> SettingsAndProfileScreen(
                                userPrivate = userPrivate,
                                publicProfile = publicProfile,
                                contactsById = contactsById,
                                isAdmin = isAdmin,
                                themePreference = themePref,
                                matchedContactsCount = (matchedContactsState as? UiState.Success)?.data?.size ?: 0,
                                hasSyncedContacts = hasSyncedContacts,
                                onSyncLocalContacts = { mainViewModel.syncLocalContacts(context, showToastOnComplete = true) },
                                onSaveProfile = { name, handle, bio, phone, avatar ->
                                    mainViewModel.updateProfile(name, handle, bio, phone, avatar)
                                },
                                onSaveSettings = { online, receipts, notifs, discoverable, theme, turnUrl, turnUser, turnPass ->
                                    mainViewModel.updateSettings(online, receipts, notifs, discoverable, theme, turnUrl, turnUser, turnPass)
                                },
                                onUnblockUser = { uid -> mainViewModel.toggleBlockUser(uid) },
                                onOpenAdminDashboard = { navController.navigate(ROUTE_ADMIN) },
                                onSignOut = {
                                    signOutUser(
                                        credentialManager = credentialManager,
                                        scope = scope,
                                        beforeSignOut = { mainViewModel.prepareSignOutCleanup() }
                                    )
                                }
                            )
                        }
                    }
                }

                Scaffold(
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    topBar = {
                        TopAppBar(
                            title = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Image(
                                        painter = painterResource(id = R.drawable.ic_brand_logo),
                                        contentDescription = "CONNECT NOW",
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(RoundedCornerShape(8.dp)),
                                        contentScale = ContentScale.Crop
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = when (selectedTab) {
                                            0 -> "CONNECT NOW"
                                            1 -> "Status Updates"
                                            2 -> "Call History"
                                            else -> "Settings"
                                        },
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        )
                    },
                    bottomBar = {
                        if (!useRail) {
                            NavigationBar(windowInsets = WindowInsets(0, 0, 0, 0)) {
                                tabs.forEachIndexed { idx, tab ->
                                    NavigationBarItem(
                                        selected = selectedTab == idx,
                                        onClick = { selectedTab = idx },
                                        icon = {
                                            Icon(
                                                imageVector = if (selectedTab == idx) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label
                                            )
                                        },
                                        label = { Text(tab.label) },
                                        modifier = Modifier.testTag(tab.tag)
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    if (useRail) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            NavigationRail(modifier = Modifier.fillMaxHeight().statusBarsPadding()) {
                                tabs.forEachIndexed { idx, tab ->
                                    NavigationRailItem(
                                        selected = selectedTab == idx,
                                        onClick = { selectedTab = idx },
                                        icon = {
                                            Icon(
                                                imageVector = if (selectedTab == idx) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label
                                            )
                                        },
                                        label = { Text(tab.label) },
                                        modifier = Modifier.testTag(tab.tag)
                                    )
                                }
                            }
                            mainContent(Modifier.weight(1f).fillMaxHeight())
                        }
                    } else {
                        mainContent(Modifier.fillMaxSize().padding(innerPadding))
                    }
                }
            }
        }

        composable(ROUTE_DISCOVERY) {
            ContactDiscoveryScreen(
                currentUserId = currentUserId,
                contactsState = contactsState,
                blockedUids = userPrivate?.blockedUids.orEmpty(),
                matchedContactsState = matchedContactsState,
                hasSyncedContacts = hasSyncedContacts,
                deviceContactsCount = deviceContactsCount,
                onSyncLocalContacts = { mainViewModel.syncLocalContacts(context, showToastOnComplete = true) },
                onBack = { navController.popBackStack() },
                onStartDirectChat = { peer ->
                    mainViewModel.startDirectChat(peer.uid) { chatId ->
                        navController.navigate("$ROUTE_CHAT_ROOM/$chatId") {
                            popUpTo(ROUTE_DISCOVERY) { inclusive = true }
                        }
                    }
                },
                onStartCall = { peer, callType ->
                    launchCallWithPermissions(PendingCallRequest(outgoingPeer = peer, outgoingType = callType))
                }
            )
        }

        composable(ROUTE_CREATE_GROUP) {
            GroupCreationScreen(
                currentUserId = currentUserId,
                contactsState = contactsState,
                blockedUids = userPrivate?.blockedUids.orEmpty(),
                onBack = { navController.popBackStack() },
                onCreateGroup = { groupName, memberUids ->
                    mainViewModel.createGroupChat(groupName, memberUids) { chatId ->
                        navController.navigate("$ROUTE_CHAT_ROOM/$chatId") {
                            popUpTo(ROUTE_CREATE_GROUP) { inclusive = true }
                        }
                    }
                }
            )
        }

        composable(
            route = "$ROUTE_CHAT_ROOM/{chatId}",
            arguments = listOf(navArgument("chatId") { type = NavType.StringType })
        ) { backStackEntry ->
            val chatId = backStackEntry.arguments?.getString("chatId") ?: return@composable
            val chatDetailViewModel: ChatDetailViewModel = viewModel(
                key = "${currentUserId}_$chatId",
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY])
                        val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                        ChatDetailViewModel(UserAndChatRepository(db), chatId, currentUserId)
                    }
                }
            )
            val chat by chatDetailViewModel.chatState.collectAsStateWithLifecycle()
            val messagesState by chatDetailViewModel.messagesState.collectAsStateWithLifecycle()
            val sending by chatDetailViewModel.sending.collectAsStateWithLifecycle()
            val errorBanner by chatDetailViewModel.errorBanner.collectAsStateWithLifecycle()
            val senderName = publicProfile?.displayName ?: userPrivate?.displayName ?: "User"
            val readReceiptsEnabled = userPrivate?.readReceiptsEnabled ?: true

            ChatRoomScreen(
                currentUserId = currentUserId,
                currentUserName = senderName,
                readReceiptsEnabled = readReceiptsEnabled,
                chat = chat,
                messagesState = messagesState,
                contactsById = contactsById,
                blockedUids = userPrivate?.blockedUids.orEmpty(),
                sending = sending,
                errorBanner = errorBanner,
                onClearError = { chatDetailViewModel.clearError() },
                onBack = { navController.popBackStack() },
                onMarkMessagesRead = { msgs -> chatDetailViewModel.markMessagesRead(msgs, readReceiptsEnabled) },
                onSendText = { text -> chatDetailViewModel.sendTextMessage(senderName, text) },
                onSendImage = { caption, base64 -> chatDetailViewModel.sendImageMessage(senderName, caption, base64) },
                onSendAttachment = { caption, type, attachment ->
                    chatDetailViewModel.sendFileOrVideoMessage(senderName, caption, type, attachment)
                },
                onStartCall = { peer, callType ->
                    launchCallWithPermissions(PendingCallRequest(outgoingPeer = peer, outgoingType = callType))
                },
                onToggleBlock = { peerUid -> mainViewModel.toggleBlockUser(peerUid) },
                onReportUser = { uid, name, category, reason ->
                    mainViewModel.submitUserReport(uid, name, category, reason)
                },
                onUpdateGroup = { newName, members -> chatDetailViewModel.updateGroup(newName, members) }
            )
        }

        composable(ROUTE_ADMIN) {
            val adminUsersState by mainViewModel.adminUsersState.collectAsStateWithLifecycle()
            val adminReportsState by mainViewModel.adminReportsState.collectAsStateWithLifecycle()
            AdminDashboardScreen(
                currentUserId = currentUserId,
                usersState = adminUsersState,
                reportsState = adminReportsState,
                onBack = { navController.popBackStack() },
                onToggleSuspendUser = { uid, suspended -> mainViewModel.setUserSuspendedAdmin(uid, suspended) },
                onUpdateReportStatus = { reportId, status, note -> mainViewModel.resolveReportAdmin(reportId, status, note) }
            )
        }
    }
}
