package com.example.ui.chats

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.MediaCompression
import com.example.model.CallType
import com.example.model.Chat
import com.example.model.ChatMessage
import com.example.model.ChatType
import com.example.model.MediaType
import com.example.model.PublicProfile
import com.example.model.ReportCategory
import com.example.model.UiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.MediaImagePreviewDialog
import com.example.ui.components.MessageStatusTicks
import com.example.ui.components.ReportUserDialog
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatPresenceSubtitle
import com.example.ui.components.formatTimestampShort
import com.example.ui.theme.LocalConnectNowColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatRoomScreen(
    currentUserId: String,
    currentUserName: String,
    readReceiptsEnabled: Boolean,
    chat: Chat?,
    messagesState: UiState<List<ChatMessage>>,
    contactsById: Map<String, PublicProfile>,
    blockedUids: List<String>,
    sending: Boolean,
    errorBanner: String?,
    onClearError: () -> Unit,
    onBack: () -> Unit,
    onMarkMessagesRead: (List<ChatMessage>) -> Unit,
    onSendText: (String) -> Unit,
    onSendImage: (caption: String, base64: String) -> Unit,
    onSendAttachment: (caption: String, type: MediaType, attachment: com.example.data.SelectedAttachment) -> Unit,
    onStartCall: (PublicProfile, CallType) -> Unit,
    onToggleBlock: (String) -> Unit,
    onReportUser: (uid: String, name: String, category: ReportCategory, reason: String) -> Unit,
    onUpdateGroup: (newName: String, memberUids: List<String>) -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var draft by remember { mutableStateOf("") }
    var showAttachMenu by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var showGroupDialog by remember { mutableStateOf(false) }
    var previewImageBase64 by remember { mutableStateOf<String?>(null) }
    var localMediaError by remember { mutableStateOf<String?>(null) }

    val isGroup = chat != null && ChatType.fromWire(chat.chatType) == ChatType.GROUP
    val peerUid = chat?.memberUids?.firstOrNull { it != currentUserId }
    val peerProfile = peerUid?.let { contactsById[it] }
    val chatTitle = if (chat != null) resolveChatTitle(chat, currentUserId, contactsById) else "Conversation"
    val subtitle = when {
        chat == null -> "Loading…"
        isGroup -> "${chat.memberUids.size} members"
        peerProfile != null -> formatPresenceSubtitle(
            peerProfile.online,
            peerProfile.showOnlineStatus,
            peerProfile.lastSeenAt
        )
        else -> "Direct message"
    }
    val isPeerBlocked = !isGroup && peerUid != null && peerUid in blockedUids

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                MediaCompression.compressImageToBase64(context, uri)
                    .onSuccess { base64 ->
                        onSendImage(draft, base64)
                        draft = ""
                    }
                    .onFailure { err -> localMediaError = err.localizedMessage ?: "Failed to process image" }
            }
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                MediaCompression.readFileAttachment(context, uri)
                    .onSuccess { attachment ->
                        onSendAttachment(draft, MediaType.VIDEO, attachment)
                        draft = ""
                    }
                    .onFailure { err -> localMediaError = err.localizedMessage ?: "Failed to attach video" }
            }
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                MediaCompression.readFileAttachment(context, uri)
                    .onSuccess { attachment ->
                        onSendAttachment(draft, MediaType.FILE, attachment)
                        draft = ""
                    }
                    .onFailure { err -> localMediaError = err.localizedMessage ?: "Failed to attach file" }
            }
        }
    }

    val messagesList = (messagesState as? UiState.Success)?.data.orEmpty()
    LaunchedEffect(messagesList.size, readReceiptsEnabled) {
        if (messagesList.isNotEmpty()) {
            onMarkMessagesRead(messagesList)
            listState.animateScrollToItem(messagesList.size - 1)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to chats")
                    }
                },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        UserAvatar(
                            name = chatTitle,
                            avatarBase64 = if (isGroup) chat?.groupAvatarBase64 else peerProfile?.avatarBase64,
                            size = 38.dp,
                            online = !isGroup && peerProfile?.online == true && peerProfile.showOnlineStatus,
                            isGroup = isGroup
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = chatTitle,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    if (!isGroup && peerProfile != null && !isPeerBlocked) {
                        IconButton(
                            onClick = { onStartCall(peerProfile, CallType.AUDIO) },
                            modifier = Modifier.testTag("voice_call_button")
                        ) {
                            Icon(Icons.Filled.Call, contentDescription = "Voice call")
                        }
                        IconButton(
                            onClick = { onStartCall(peerProfile, CallType.VIDEO) },
                            modifier = Modifier.testTag("video_call_button")
                        ) {
                            Icon(Icons.Filled.Videocam, contentDescription = "Video call")
                        }
                    }
                    Box {
                        IconButton(onClick = { showOverflowMenu = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Chat options")
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            if (isGroup && chat != null) {
                                DropdownMenuItem(
                                    text = { Text("Group Members & Info") },
                                    leadingIcon = { Icon(Icons.Filled.Group, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        showGroupDialog = true
                                    }
                                )
                            }
                            if (!isGroup && peerUid != null) {
                                DropdownMenuItem(
                                    text = { Text(if (isPeerBlocked) "Unblock User" else "Block User") },
                                    leadingIcon = { Icon(Icons.Filled.Block, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        onToggleBlock(peerUid)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Report User") },
                                    leadingIcon = { Icon(Icons.Filled.Flag, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        showReportDialog = true
                                    }
                                )
                            }
                        }
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 3.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                Column {
                    val activeError = localMediaError ?: errorBanner
                    if (!activeError.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    localMediaError = null
                                    onClearError()
                                }
                        ) {
                            Text(
                                text = activeError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                            )
                        }
                    }
                    if (isPeerBlocked) {
                        Text(
                            text = "You blocked this contact. Unblock from the menu to resume messaging.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(16.dp)
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box {
                                IconButton(
                                    onClick = { showAttachMenu = true },
                                    modifier = Modifier.testTag("attach_media_button")
                                ) {
                                    Icon(Icons.Filled.AttachFile, contentDescription = "Attach media or file")
                                }
                                DropdownMenu(
                                    expanded = showAttachMenu,
                                    onDismissRequest = { showAttachMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Photo (Photo Picker)") },
                                        leadingIcon = { Icon(Icons.Filled.Image, contentDescription = null) },
                                        onClick = {
                                            showAttachMenu = false
                                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Video Clip") },
                                        leadingIcon = { Icon(Icons.Filled.Videocam, contentDescription = null) },
                                        onClick = {
                                            showAttachMenu = false
                                            videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Document / File") },
                                        leadingIcon = { Icon(Icons.Filled.InsertDriveFile, contentDescription = null) },
                                        onClick = {
                                            showAttachMenu = false
                                            filePicker.launch(arrayOf("*/*"))
                                        }
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = draft,
                                onValueChange = { draft = it.take(4000) },
                                placeholder = { Text("Message…") },
                                maxLines = 4,
                                shape = RoundedCornerShape(22.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("message_composer_input")
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        val msg = draft
                                        draft = ""
                                        onSendText(msg)
                                    },
                                    enabled = draft.isNotBlank() && !sending && chat != null,
                                    modifier = Modifier.testTag("send_message_button")
                                ) {
                                    if (sending) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(
                                            Icons.AutoMirrored.Filled.Send,
                                            contentDescription = "Send message",
                                            tint = MaterialTheme.colorScheme.onPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (messagesState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    EmptyStatePanel(title = "Unable to load messages", subtitle = messagesState.message)
                }
                is UiState.Success -> {
                    if (messagesList.isEmpty()) {
                        EmptyStatePanel(
                            title = "Say hello to $chatTitle",
                            subtitle = "Messages, photos, videos, and files appear here in real time."
                        )
                    } else {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(messagesList, key = { it.id }) { message ->
                                MessageBubble(
                                    message = message,
                                    isMine = message.senderId == currentUserId,
                                    isGroup = isGroup,
                                    otherMemberCount = (chat?.memberUids?.size ?: 2) - 1,
                                    onImageClick = { base64 -> previewImageBase64 = base64 }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (previewImageBase64 != null) {
        MediaImagePreviewDialog(
            base64Data = previewImageBase64 ?: "",
            title = "Shared Photo",
            onDismiss = { previewImageBase64 = null }
        )
    }

    if (showReportDialog && peerProfile != null) {
        ReportUserDialog(
            targetUserName = peerProfile.displayName,
            onDismiss = { showReportDialog = false },
            onSubmit = { category, reason ->
                showReportDialog = false
                onReportUser(peerProfile.uid, peerProfile.displayName, category, reason)
            }
        )
    }

    if (showGroupDialog && chat != null) {
        GroupInfoDialog(
            chat = chat,
            currentUserId = currentUserId,
            contactsById = contactsById,
            isAdmin = currentUserId in chat.adminUids,
            onDismiss = { showGroupDialog = false },
            onSave = { newName, members ->
                showGroupDialog = false
                onUpdateGroup(newName, members)
            }
        )
    }
}

@Composable
private fun MessageBubble(
    message: ChatMessage,
    isMine: Boolean,
    isGroup: Boolean,
    otherMemberCount: Int,
    onImageClick: (String) -> Unit
) {
    val extended = LocalConnectNowColors.current
    val bubbleColor = if (isMine) extended.outgoingBubble else extended.incomingBubble
    val textColor = if (isMine) extended.onOutgoingBubble else extended.onIncomingBubble
    val mediaType = MediaType.fromWire(message.mediaType)

    val deliveredCount = message.deliveredTo.count { it != message.senderId }
    val readCount = message.readBy.count { it != message.senderId }
    val isDelivered = deliveredCount > 0
    val isRead = if (otherMemberCount <= 1) readCount > 0 else readCount >= otherMemberCount

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = bubbleColor,
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isMine) 18.dp else 4.dp,
                bottomEnd = if (isMine) 4.dp else 18.dp
            ),
            modifier = Modifier.widthIn(max = 300.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                if (!isMine && isGroup) {
                    Text(
                        text = message.senderName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                }

                if (mediaType == MediaType.IMAGE && !message.mediaData.isNullOrBlank()) {
                    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = message.mediaData) {
                        value = MediaCompression.decodeBase64ToImageBitmapAsync(message.mediaData)
                    }
                    val decodedBitmap = bitmap
                    if (decodedBitmap != null) {
                        Image(
                            bitmap = decodedBitmap,
                            contentDescription = message.mediaName ?: "Shared photo",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(190.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onImageClick(message.mediaData) },
                            contentScale = ContentScale.Crop
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                } else if (mediaType == MediaType.VIDEO || mediaType == MediaType.FILE) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (mediaType == MediaType.VIDEO) Icons.Filled.Videocam else Icons.Filled.InsertDriveFile,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = message.mediaName ?: "Attachment",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = textColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val sizeLabel = message.mediaSizeBytes?.let { MediaCompression.formatByteSize(it) } ?: ""
                                val storageNote = if (message.mediaData.isNullOrBlank() && message.mediaUrl.isNullOrBlank()) {
                                    " • Metadata synced"
                                } else {
                                    " • Attached"
                                }
                                Text(
                                    text = "$sizeLabel$storageNote",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = textColor.copy(alpha = 0.75f)
                                )
                            }
                        }
                    }
                }

                if (message.text.isNotBlank()) {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = textColor
                    )
                }

                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = formatTimestampShort(message.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = textColor.copy(alpha = 0.68f)
                    )
                    if (isMine) {
                        MessageStatusTicks(isDelivered = isDelivered, isRead = isRead)
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupInfoDialog(
    chat: Chat,
    currentUserId: String,
    contactsById: Map<String, PublicProfile>,
    isAdmin: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, List<String>) -> Unit
) {
    var name by remember { mutableStateOf(chat.groupName ?: "Group") }
    val selectedMembers = remember { mutableStateListOf<String>().apply { addAll(chat.memberUids) } }
    val allUsers = contactsById.values.toList()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Group Info") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (isAdmin) name = it.take(80) },
                    label = { Text("Group Name") },
                    enabled = isAdmin,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Members (${selectedMembers.size})", style = MaterialTheme.typography.labelMedium)
                LazyColumn(modifier = Modifier.height(180.dp)) {
                    items(allUsers, key = { it.uid }) { user ->
                        val isMember = user.uid in selectedMembers
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Checkbox(
                                checked = isMember,
                                enabled = isAdmin && user.uid != currentUserId,
                                onCheckedChange = { checked ->
                                    if (checked && user.uid !in selectedMembers) selectedMembers.add(user.uid)
                                    else if (!checked && selectedMembers.size > 2) selectedMembers.remove(user.uid)
                                }
                            )
                            Text(
                                text = if (user.uid == currentUserId) "${user.displayName} (You)" else user.displayName,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (isAdmin) {
                Button(
                    onClick = { onSave(name, selectedMembers.toList()) },
                    enabled = name.trim().isNotEmpty() && selectedMembers.size >= 2
                ) {
                    Text("Save")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
