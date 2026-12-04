package com.example.ui.chats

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.MatchedRegisteredContact
import com.example.model.Chat
import com.example.model.ChatType
import com.example.model.MediaType
import com.example.model.PublicProfile
import com.example.model.UiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatTimestampShort

@Composable
fun ChatsTabScreen(
    currentUserId: String,
    chatsState: UiState<List<Chat>>,
    contactsState: UiState<List<PublicProfile>>,
    blockedUids: List<String>,
    matchedContacts: List<MatchedRegisteredContact> = emptyList(),
    onOpenChat: (String) -> Unit,
    onStartDirectChat: (String) -> Unit,
    onOpenContactDiscovery: () -> Unit,
    onOpenGroupCreator: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val contacts = (contactsState as? UiState.Success)?.data.orEmpty()
    val contactsById = remember(contacts) { contacts.associateBy { it.uid } }
    val onlineContacts = remember(contacts, currentUserId, blockedUids) {
        contacts.filter { it.uid != currentUserId && it.uid !in blockedUids && it.online && it.showOnlineStatus }
    }
    val visibleMatchedContacts = remember(matchedContacts, currentUserId, blockedUids) {
        matchedContacts.filter { it.profile.uid != currentUserId && it.profile.uid !in blockedUids && !it.profile.suspended }
    }

    Scaffold(
        floatingActionButton = {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SmallFloatingActionButton(
                    onClick = onOpenGroupCreator,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.testTag("create_group_fab")
                ) {
                    Icon(Icons.Filled.GroupAdd, contentDescription = "Create group chat")
                }
                ExtendedFloatingActionButton(
                    onClick = onOpenContactDiscovery,
                    icon = { Icon(Icons.Filled.AddComment, contentDescription = null) },
                    text = { Text("New Chat") },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("new_chat_fab")
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search conversations or contacts…") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("chats_search_input")
            )

            if (onlineContacts.isNotEmpty()) {
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "ONLINE NOW",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(end = 8.dp)
                ) {
                    items(onlineContacts, key = { it.uid }) { peer ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(64.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onStartDirectChat(peer.uid) }
                                .padding(vertical = 4.dp)
                        ) {
                            UserAvatar(
                                name = peer.displayName,
                                avatarBase64 = peer.avatarBase64,
                                size = 50.dp,
                                online = true
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = peer.displayName.substringBefore(" "),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (visibleMatchedContacts.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "REGISTERED CONTACTS (${visibleMatchedContacts.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "See all",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenContactDiscovery)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(end = 8.dp)
                ) {
                    items(visibleMatchedContacts, key = { "synced_${it.profile.uid}" }) { item ->
                        val peer = item.profile
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(68.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onStartDirectChat(peer.uid) }
                                .padding(vertical = 4.dp)
                        ) {
                            UserAvatar(
                                name = item.deviceContactName,
                                avatarBase64 = peer.avatarBase64,
                                size = 46.dp,
                                online = peer.online && peer.showOnlineStatus
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = item.deviceContactName.substringBefore(" "),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            when (chatsState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    EmptyStatePanel(
                        title = "Unable to load chats",
                        subtitle = chatsState.message,
                        actionLabel = "Find Contacts",
                        onAction = onOpenContactDiscovery
                    )
                }
                is UiState.Success -> {
                    val filtered = remember(chatsState.data, searchQuery, contactsById, currentUserId, blockedUids) {
                        chatsState.data.filter { chat ->
                            val isDirect = ChatType.fromWire(chat.chatType) == ChatType.DIRECT
                            val peerUid = chat.memberUids.firstOrNull { it != currentUserId }
                            if (isDirect && peerUid != null && peerUid in blockedUids) return@filter false
                            if (searchQuery.isBlank()) return@filter true
                            val title = resolveChatTitle(chat, currentUserId, contactsById)
                            title.contains(searchQuery, ignoreCase = true) ||
                                chat.lastMessageText.contains(searchQuery, ignoreCase = true)
                        }
                    }

                    if (filtered.isEmpty()) {
                        EmptyStatePanel(
                            title = stringResource(R.string.chats_empty_title),
                            subtitle = stringResource(R.string.chats_empty_subtitle),
                            actionLabel = "Discover People",
                            onAction = onOpenContactDiscovery
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 96.dp)
                        ) {
                            items(filtered, key = { it.id }) { chat ->
                                val isGroup = ChatType.fromWire(chat.chatType) == ChatType.GROUP
                                val peerUid = chat.memberUids.firstOrNull { it != currentUserId }
                                val peer = peerUid?.let { contactsById[it] }
                                val title = resolveChatTitle(chat, currentUserId, contactsById)
                                ChatListItemCard(
                                    chat = chat,
                                    title = title,
                                    avatarBase64 = if (isGroup) chat.groupAvatarBase64 else peer?.avatarBase64,
                                    online = !isGroup && (peer?.online == true) && (peer.showOnlineStatus),
                                    isGroup = isGroup,
                                    onClick = { onOpenChat(chat.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatListItemCard(
    chat: Chat,
    title: String,
    avatarBase64: String?,
    online: Boolean,
    isGroup: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("chat_item_${chat.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            UserAvatar(
                name = title,
                avatarBase64 = avatarBase64,
                size = 52.dp,
                online = online,
                isGroup = isGroup
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = formatTimestampShort(chat.lastMessageAt ?: chat.updatedAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val mediaType = MediaType.fromWire(chat.lastMessageType)
                    when (mediaType) {
                        MediaType.IMAGE -> Icon(
                            Icons.Filled.Image,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        MediaType.VIDEO -> Icon(
                            Icons.Filled.Videocam,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        MediaType.FILE -> Icon(
                            Icons.Filled.InsertDriveFile,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        else -> Unit
                    }
                    if (mediaType in listOf(MediaType.IMAGE, MediaType.VIDEO, MediaType.FILE)) {
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Text(
                        text = chat.lastMessageText.ifBlank {
                            if (isGroup) "${chat.memberUids.size} members" else "Tap to start chatting"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

fun resolveChatTitle(
    chat: Chat,
    currentUserId: String,
    contactsById: Map<String, PublicProfile>
): String {
    if (ChatType.fromWire(chat.chatType) == ChatType.GROUP) {
        return chat.groupName?.takeIf { it.isNotBlank() } ?: "Group Chat"
    }
    val peerUid = chat.memberUids.firstOrNull { it != currentUserId }
    return peerUid?.let { contactsById[it]?.displayName } ?: "Direct Chat"
}
