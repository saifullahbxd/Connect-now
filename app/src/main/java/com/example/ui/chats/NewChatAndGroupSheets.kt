package com.example.ui.chats

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.MatchedRegisteredContact
import com.example.model.CallType
import com.example.model.PublicProfile
import com.example.model.UiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatPresenceSubtitle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactDiscoveryScreen(
    currentUserId: String,
    contactsState: UiState<List<PublicProfile>>,
    blockedUids: List<String>,
    matchedContactsState: UiState<List<MatchedRegisteredContact>> = UiState.Success(emptyList()),
    hasSyncedContacts: Boolean = false,
    deviceContactsCount: Int = 0,
    onSyncLocalContacts: () -> Unit = {},
    onBack: () -> Unit,
    onStartDirectChat: (PublicProfile) -> Unit,
    onStartCall: (PublicProfile, CallType) -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var hasContactsPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var contactsPermissionDenied by remember { mutableStateOf(false) }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasContactsPermission = granted
        contactsPermissionDenied = !granted
        if (granted) {
            onSyncLocalContacts()
        }
    }

    LaunchedEffect(hasContactsPermission, hasSyncedContacts) {
        if (hasContactsPermission && !hasSyncedContacts) {
            onSyncLocalContacts()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Discover Contacts") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("discovery_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (hasContactsPermission) {
                        IconButton(
                            onClick = onSyncLocalContacts,
                            modifier = Modifier.testTag("refresh_contacts_sync_button")
                        ) {
                            Icon(Icons.Filled.Sync, contentDescription = "Sync device contacts")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search by name, @handle, phone, or bio…") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("contact_search_input")
            )
            Spacer(modifier = Modifier.height(12.dp))

            if (!hasContactsPermission) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.Contacts,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Find friends from your address book",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (contactsPermissionDenied) {
                                        "Contacts permission was denied. You can still search manually or tap below to retry."
                                    } else {
                                        "Allow contacts access to match device phone numbers with registered CONNECT NOW users."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = {
                                contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sync_contacts_button")
                        ) {
                            Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Sync Local Contacts")
                        }
                    }
                }
            }

            val q = query.trim().lowercase()
            val matchedContacts = remember(matchedContactsState, q, currentUserId, blockedUids) {
                (matchedContactsState as? UiState.Success)?.data.orEmpty().filter { item ->
                    val p = item.profile
                    p.uid != currentUserId &&
                        !p.suspended &&
                        p.uid !in blockedUids &&
                        (q.isBlank() ||
                            item.deviceContactName.lowercase().contains(q) ||
                            item.matchedPhone.lowercase().contains(q) ||
                            p.displayName.lowercase().contains(q) ||
                            p.handle.lowercase().contains(q))
                }
            }
            val matchedUids = remember(matchedContacts) { matchedContacts.map { it.profile.uid }.toSet() }

            when (contactsState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    EmptyStatePanel(title = "Unable to search users", subtitle = contactsState.message)
                }
                is UiState.Success -> {
                    val peers = remember(contactsState.data, q, currentUserId, blockedUids, matchedUids) {
                        contactsState.data.filter { profile ->
                            profile.uid != currentUserId &&
                                !profile.suspended &&
                                profile.uid !in blockedUids &&
                                profile.uid !in matchedUids &&
                                (q.isBlank() ||
                                    profile.displayName.lowercase().contains(q) ||
                                    profile.handle.lowercase().contains(q) ||
                                    profile.bio.lowercase().contains(q) ||
                                    (profile.phoneNumber?.lowercase()?.contains(q) == true) ||
                                    profile.searchKeywords.any { it.startsWith(q) })
                        }
                    }

                    if (matchedContacts.isEmpty() && peers.isEmpty() && matchedContactsState !is UiState.Loading) {
                        EmptyStatePanel(
                            title = "No matching users found",
                            subtitle = "Other signed-in CONNECT NOW users with discovery enabled will appear here."
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = 24.dp)
                        ) {
                            if (matchedContactsState is UiState.Loading) {
                                item(key = "syncing_banner") {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text(
                                                "Matching device contacts with CONNECT NOW users…",
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                    }
                                }
                            } else if (matchedContactsState is UiState.Error) {
                                item(key = "sync_error_banner") {
                                    Text(
                                        text = matchedContactsState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }

                            if (matchedContacts.isNotEmpty()) {
                                item(key = "registered_contacts_header") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "REGISTERED DEVICE CONTACTS (${matchedContacts.size})",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        if (deviceContactsCount > 0) {
                                            Text(
                                                text = "$deviceContactsCount scanned",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                items(matchedContacts, key = { "matched_${it.profile.uid}" }) { item ->
                                    val peer = item.profile
                                    ContactPeerRow(
                                        peer = peer,
                                        primaryTitle = item.deviceContactName,
                                        secondarySubtitle = "${peer.displayName} • ${item.matchedPhone} • ${formatPresenceSubtitle(peer.online, peer.showOnlineStatus, peer.lastSeenAt)}",
                                        testTag = "matched_contact_row_${peer.uid}",
                                        onStartDirectChat = { onStartDirectChat(peer) },
                                        onStartCall = { type -> onStartCall(peer, type) }
                                    )
                                }
                            } else if (hasContactsPermission && hasSyncedContacts && deviceContactsCount > 0) {
                                item(key = "no_matched_contacts_note") {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                Icons.Filled.Contacts,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text(
                                                text = "Scanned $deviceContactsCount device contact(s) — none have added a matching phone number yet.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.weight(1f)
                                            )
                                            OutlinedButton(
                                                onClick = onSyncLocalContacts,
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                            ) {
                                                Text("Retry")
                                            }
                                        }
                                    }
                                }
                            }

                            if (peers.isNotEmpty()) {
                                item(key = "all_users_header") {
                                    Text(
                                        text = if (matchedContacts.isNotEmpty()) "OTHER CONNECT NOW USERS" else "ALL DISCOVERABLE USERS",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(top = 6.dp)
                                    )
                                }
                                items(peers, key = { it.uid }) { peer ->
                                    ContactPeerRow(
                                        peer = peer,
                                        primaryTitle = peer.displayName,
                                        secondarySubtitle = "@${peer.handle} • ${formatPresenceSubtitle(peer.online, peer.showOnlineStatus, peer.lastSeenAt)}",
                                        testTag = "contact_row_${peer.uid}",
                                        onStartDirectChat = { onStartDirectChat(peer) },
                                        onStartCall = { type -> onStartCall(peer, type) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContactPeerRow(
    peer: PublicProfile,
    primaryTitle: String,
    secondarySubtitle: String,
    testTag: String,
    onStartDirectChat: () -> Unit,
    onStartCall: (CallType) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onStartDirectChat)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            UserAvatar(
                name = primaryTitle,
                avatarBase64 = peer.avatarBase64,
                size = 48.dp,
                online = peer.online && peer.showOnlineStatus
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = primaryTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = secondarySubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onStartDirectChat) {
                Icon(Icons.Filled.ChatBubble, contentDescription = "Message $primaryTitle", tint = MaterialTheme.colorScheme.primary)
            }
            IconButton(onClick = { onStartCall(CallType.AUDIO) }) {
                Icon(Icons.Filled.Call, contentDescription = "Voice call $primaryTitle")
            }
            IconButton(onClick = { onStartCall(CallType.VIDEO) }) {
                Icon(Icons.Filled.Videocam, contentDescription = "Video call $primaryTitle")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupCreationScreen(
    currentUserId: String,
    contactsState: UiState<List<PublicProfile>>,
    blockedUids: List<String>,
    onBack: () -> Unit,
    onCreateGroup: (groupName: String, memberUids: List<String>) -> Unit
) {
    BackHandler { onBack() }
    var groupName by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    val selectedIds = remember { mutableStateListOf<String>() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Create Group") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("group_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { onCreateGroup(groupName, selectedIds.toList()) },
                    enabled = groupName.trim().isNotEmpty() && selectedIds.isNotEmpty(),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .height(52.dp)
                        .testTag("confirm_create_group_button")
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Create Group (${selectedIds.size} selected)")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            OutlinedTextField(
                value = groupName,
                onValueChange = { groupName = it.take(80) },
                label = { Text("Group Name") },
                placeholder = { Text("e.g. Product Launch Squad") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("group_name_input")
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Filter contacts…") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))

            val contacts = (contactsState as? UiState.Success)?.data.orEmpty()
                .filter { it.uid != currentUserId && !it.suspended && it.uid !in blockedUids }
                .filter {
                    search.isBlank() ||
                        it.displayName.contains(search, ignoreCase = true) ||
                        it.handle.contains(search, ignoreCase = true)
                }

            if (contacts.isEmpty()) {
                EmptyStatePanel(
                    title = "No contacts available",
                    subtitle = "Invite teammates to sign in to CONNECT NOW to add them to a group."
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(contacts, key = { it.uid }) { peer ->
                        val isSelected = peer.uid in selectedIds
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    if (isSelected) selectedIds.remove(peer.uid) else selectedIds.add(peer.uid)
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                UserAvatar(
                                    name = peer.displayName,
                                    avatarBase64 = peer.avatarBase64,
                                    size = 42.dp,
                                    online = peer.online && peer.showOnlineStatus
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(peer.displayName, style = MaterialTheme.typography.titleMedium)
                                    Text("@${peer.handle}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = { checked ->
                                        if (checked) {
                                            if (peer.uid !in selectedIds) selectedIds.add(peer.uid)
                                        } else {
                                            selectedIds.remove(peer.uid)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
