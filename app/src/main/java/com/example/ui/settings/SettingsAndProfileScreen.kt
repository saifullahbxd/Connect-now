package com.example.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.MediaCompression
import com.example.model.PublicProfile
import com.example.model.UserPrivate
import com.example.model.normalizePhoneNumber
import com.example.ui.components.UserAvatar
import kotlinx.coroutines.launch

@Composable
fun SettingsAndProfileScreen(
    userPrivate: UserPrivate?,
    publicProfile: PublicProfile?,
    contactsById: Map<String, PublicProfile>,
    isAdmin: Boolean,
    themePreference: String,
    matchedContactsCount: Int = 0,
    hasSyncedContacts: Boolean = false,
    onSyncLocalContacts: () -> Unit = {},
    onSaveProfile: (displayName: String, handle: String, bio: String, phoneNumber: String?, avatarBase64: String?) -> Unit,
    onSaveSettings: (
        showOnlineStatus: Boolean,
        readReceiptsEnabled: Boolean,
        notificationsEnabled: Boolean,
        discoverable: Boolean,
        darkThemePreference: String,
        turnServerUrl: String?,
        turnUsername: String?,
        turnCredential: String?
    ) -> Unit,
    onUnblockUser: (String) -> Unit,
    onOpenAdminDashboard: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var displayName by remember { mutableStateOf("") }
    var handle by remember { mutableStateOf("") }
    var bio by remember { mutableStateOf("") }
    var phoneNumber by remember { mutableStateOf("") }
    var pendingAvatar by remember { mutableStateOf<String?>(null) }
    var showProfileEditor by remember { mutableStateOf(false) }
    var showTurnDialog by remember { mutableStateOf(false) }
    var mediaError by remember { mutableStateOf<String?>(null) }
    var contactsPermissionDenied by remember { mutableStateOf(false) }

    LaunchedEffect(publicProfile, userPrivate) {
        if (publicProfile != null) {
            displayName = publicProfile.displayName
            handle = publicProfile.handle
            bio = publicProfile.bio
        }
        val latestPhone = publicProfile?.phoneNumber ?: userPrivate?.phoneNumber
        if (latestPhone != null) {
            phoneNumber = latestPhone
        } else if (publicProfile != null || userPrivate != null) {
            phoneNumber = ""
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            contactsPermissionDenied = false
            onSyncLocalContacts()
        } else {
            contactsPermissionDenied = true
        }
    }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                MediaCompression.compressImageToBase64(
                    context = context,
                    uri = uri,
                    maxDimension = 360,
                    maxBase64Chars = 150_000
                ).onSuccess { base64 ->
                    pendingAvatar = base64
                    onSaveProfile(
                        displayName.ifBlank { publicProfile?.displayName ?: "User" },
                        handle.ifBlank { publicProfile?.handle ?: "user" },
                        bio,
                        phoneNumber.ifBlank { null },
                        base64
                    )
                }.onFailure { err ->
                    mediaError = err.localizedMessage ?: "Failed to update photo"
                }
            }
        }
    }

    val showOnline = userPrivate?.showOnlineStatus ?: true
    val readReceipts = userPrivate?.readReceiptsEnabled ?: true
    val notifications = userPrivate?.notificationsEnabled ?: true
    val discoverable = publicProfile?.discoverable ?: true
    val blockedUids = userPrivate?.blockedUids.orEmpty()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    UserAvatar(
                        name = publicProfile?.displayName ?: userPrivate?.displayName ?: "User",
                        avatarBase64 = pendingAvatar ?: publicProfile?.avatarBase64,
                        size = 66.dp,
                        online = showOnline
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = publicProfile?.displayName ?: userPrivate?.displayName ?: "Connect User",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "@${publicProfile?.handle ?: "connect_user"}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = userPrivate?.email ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val displayedPhone = publicProfile?.phoneNumber?.takeIf { it.isNotBlank() }
                            ?: userPrivate?.phoneNumber?.takeIf { it.isNotBlank() }
                        Text(
                            text = displayedPhone ?: "Tap Edit to add phone number",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (displayedPhone != null) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    Column {
                        OutlinedButton(
                            onClick = {
                                avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Filled.CameraAlt, contentDescription = "Change avatar")
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = { showProfileEditor = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("edit_profile_button")
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = "Edit profile")
                        }
                    }
                }
            }
        }

        if (!mediaError.isNullOrBlank()) {
            item {
                Text(mediaError ?: "", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }

        item {
            SectionTitle("Appearance")
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    listOf("system" to "System", "dark" to "Dark", "light" to "Light").forEach { (key, label) ->
                        FilterChip(
                            selected = themePreference == key,
                            onClick = {
                                onSaveSettings(
                                    showOnline,
                                    readReceipts,
                                    notifications,
                                    discoverable,
                                    key,
                                    userPrivate?.turnServerUrl,
                                    userPrivate?.turnUsername,
                                    userPrivate?.turnCredential
                                )
                            },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }

        item {
            SectionTitle("Privacy & Messaging")
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    SettingsSwitchRow(
                        title = "Online & Last Seen Indicator",
                        subtitle = "Share when you are active on CONNECT NOW",
                        checked = showOnline,
                        onCheckedChange = { next ->
                            onSaveSettings(next, readReceipts, notifications, discoverable, themePreference, userPrivate?.turnServerUrl, userPrivate?.turnUsername, userPrivate?.turnCredential)
                        }
                    )
                    SettingsSwitchRow(
                        title = "Read Receipts",
                        subtitle = "Show double cyan ticks when you read messages",
                        checked = readReceipts,
                        onCheckedChange = { next ->
                            onSaveSettings(showOnline, next, notifications, discoverable, themePreference, userPrivate?.turnServerUrl, userPrivate?.turnUsername, userPrivate?.turnCredential)
                        }
                    )
                    SettingsSwitchRow(
                        title = "Discoverable in User Search",
                        subtitle = "Allow other users to find you by name or @handle",
                        checked = discoverable,
                        onCheckedChange = { next ->
                            onSaveSettings(showOnline, readReceipts, notifications, next, themePreference, userPrivate?.turnServerUrl, userPrivate?.turnUsername, userPrivate?.turnCredential)
                        }
                    )
                    SettingsSwitchRow(
                        title = "Push & Local Notifications",
                        subtitle = "Alert for incoming messages and WebRTC calls",
                        checked = notifications,
                        onCheckedChange = { next ->
                            if (next && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            onSaveSettings(showOnline, readReceipts, next, discoverable, themePreference, userPrivate?.turnServerUrl, userPrivate?.turnUsername, userPrivate?.turnCredential)
                        }
                    )
                }
            }
        }

        item {
            val hasContactsPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_CONTACTS
            ) == PackageManager.PERMISSION_GRANTED
            SectionTitle("Local Contacts Sync")
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (hasContactsPerm) {
                            onSyncLocalContacts()
                        } else {
                            contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                        }
                    }
                    .testTag("settings_sync_contacts_card")
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Contacts, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Sync Device Contacts", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = when {
                                contactsPermissionDenied -> "Permission denied. Tap to retry granting Contacts access."
                                hasContactsPerm && hasSyncedContacts -> "$matchedContactsCount registered contact(s) matched. Tap to refresh."
                                hasContactsPerm -> "Contacts permission granted. Tap to scan & match registered users."
                                else -> "Match phone numbers in your address book with CONNECT NOW users."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(Icons.Filled.Sync, contentDescription = "Sync contacts", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }

        item {
            SectionTitle("WebRTC Calling Relay (TURN)")
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showTurnDialog = true }
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Router, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Configure TURN Server", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = userPrivate?.turnServerUrl?.takeIf { it.isNotBlank() }
                                ?: "Using Google STUN (free). Tap to add TURN for symmetric NATs.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (blockedUids.isNotEmpty()) {
            item {
                SectionTitle("Blocked Contacts (${blockedUids.size})")
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        blockedUids.forEach { uid ->
                            val name = contactsById[uid]?.displayName ?: uid.take(10)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(name, style = MaterialTheme.typography.bodyMedium)
                                TextButton(onClick = { onUnblockUser(uid) }) {
                                    Text("Unblock")
                                }
                            }
                        }
                    }
                }
            }
        }

        if (isAdmin) {
            item {
                Button(
                    onClick = onOpenAdminDashboard,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("open_admin_dashboard_button")
                ) {
                    Icon(Icons.Filled.AdminPanelSettings, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Open Admin Moderation Dashboard")
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onSignOut,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Sign Out")
            }
        }
    }

    if (showProfileEditor) {
        val phoneTrimmed = phoneNumber.trim()
        val isPhoneInvalid = phoneTrimmed.isNotEmpty() && normalizePhoneNumber(phoneTrimmed).isEmpty()
        AlertDialog(
            onDismissRequest = { showProfileEditor = false },
            title = { Text("Edit Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it.take(60) },
                        label = { Text("Display Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = handle,
                        onValueChange = { handle = it.take(40) },
                        label = { Text("Username Handle") },
                        prefix = { Text("@") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = phoneNumber,
                        onValueChange = { phoneNumber = it.take(32) },
                        label = { Text("Phone Number") },
                        placeholder = { Text("+1 555 234 5678") },
                        leadingIcon = { Icon(Icons.Filled.Phone, contentDescription = null) },
                        supportingText = {
                            Text(
                                if (isPhoneInvalid) {
                                    "Enter at least 7 digits or leave blank"
                                } else {
                                    "Allows contacts with your number to find you automatically"
                                }
                            )
                        },
                        isError = isPhoneInvalid,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_phone_input")
                    )
                    OutlinedTextField(
                        value = bio,
                        onValueChange = { bio = it.take(200) },
                        label = { Text("Status Bio") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showProfileEditor = false
                        onSaveProfile(
                            displayName,
                            handle,
                            bio,
                            phoneTrimmed.ifBlank { null },
                            pendingAvatar
                        )
                    },
                    enabled = displayName.trim().isNotEmpty() && handle.trim().length >= 2 && !isPhoneInvalid,
                    modifier = Modifier.testTag("save_profile_dialog_button")
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showProfileEditor = false }) { Text("Cancel") }
            }
        )
    }

    if (showTurnDialog) {
        var turnUrl by remember { mutableStateOf(userPrivate?.turnServerUrl ?: "") }
        var turnUser by remember { mutableStateOf(userPrivate?.turnUsername ?: "") }
        var turnPass by remember { mutableStateOf(userPrivate?.turnCredential ?: "") }

        AlertDialog(
            onDismissRequest = { showTurnDialog = false },
            title = { Text("TURN Relay Server") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Optional external TURN server URI (e.g. turn:turn.example.com:3478) for calls across symmetric NATs.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = turnUrl,
                        onValueChange = { turnUrl = it.take(300) },
                        label = { Text("TURN URI") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = turnUser,
                        onValueChange = { turnUser = it.take(128) },
                        label = { Text("Username") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = turnPass,
                        onValueChange = { turnPass = it.take(128) },
                        label = { Text("Credential / Password") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    showTurnDialog = false
                    onSaveSettings(showOnline, readReceipts, notifications, discoverable, themePreference, turnUrl, turnUser, turnPass)
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTurnDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(bottom = 6.dp)
    )
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
