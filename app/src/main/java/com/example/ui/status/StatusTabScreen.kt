package com.example.ui.status

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.MediaCompression
import com.example.model.MediaType
import com.example.model.StatusUpdate
import com.example.model.UiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatTimestampShort
import kotlinx.coroutines.launch

private val STATUS_COLORS = listOf(
    "#0E7490",
    "#1D4ED8",
    "#6D28D9",
    "#047857",
    "#BE123C",
    "#1E293B"
)

@Composable
fun StatusTabScreen(
    currentUserId: String,
    statusesState: UiState<List<StatusUpdate>>,
    blockedUids: List<String>,
    onPostStatus: (caption: String, mediaType: MediaType, mediaData: String?, backgroundHex: String) -> Unit,
    onMarkViewed: (String) -> Unit,
    onDeleteStatus: (String) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var activeStatusViewer by remember { mutableStateOf<StatusUpdate?>(null) }

    Scaffold(
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showCreateDialog = true },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Add 24h Status") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_status_fab")
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Status updates automatically expire after 24 hours.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))

            when (statusesState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    EmptyStatePanel(title = "Unable to load statuses", subtitle = statusesState.message)
                }
                is UiState.Success -> {
                    val visibleStatuses = remember(statusesState.data, blockedUids) {
                        statusesState.data.filter { it.userId !in blockedUids }
                    }
                    if (visibleStatuses.isEmpty()) {
                        EmptyStatePanel(
                            title = stringResource(R.string.status_empty_title),
                            subtitle = stringResource(R.string.status_empty_subtitle),
                            actionLabel = "Post Status",
                            onAction = { showCreateDialog = true }
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = 96.dp)
                        ) {
                            items(visibleStatuses, key = { it.id }) { status ->
                                val isMine = status.userId == currentUserId
                                val isViewed = currentUserId in status.viewerUids
                                StatusCardItem(
                                    status = status,
                                    isMine = isMine,
                                    isViewed = isViewed,
                                    onClick = { activeStatusViewer = status },
                                    onDelete = { onDeleteStatus(status.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateStatusDialog(
            onDismiss = { showCreateDialog = false },
            onPost = { caption, mediaType, mediaData, bg ->
                showCreateDialog = false
                onPostStatus(caption, mediaType, mediaData, bg)
            }
        )
    }

    activeStatusViewer?.let { viewing ->
        LaunchedEffect(viewing.id) {
            if (viewing.userId != currentUserId && currentUserId !in viewing.viewerUids) {
                onMarkViewed(viewing.id)
            }
        }
        StatusViewerDialog(
            status = viewing,
            isMine = viewing.userId == currentUserId,
            onDismiss = { activeStatusViewer = null },
            onDelete = {
                activeStatusViewer = null
                onDeleteStatus(viewing.id)
            }
        )
    }
}

@Composable
private fun StatusCardItem(
    status: StatusUpdate,
    isMine: Boolean,
    isViewed: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val remainingHours = ((status.expiresAtEpochMs - System.currentTimeMillis()) / (1000L * 60L * 60L)).coerceAtLeast(0L)
    val ringColor = if (isViewed || isMine) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("status_item_${status.id}")
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .border(2.5.dp, ringColor, CircleShape)
                    .padding(3.dp)
            ) {
                UserAvatar(
                    name = status.authorName,
                    avatarBase64 = status.authorAvatarBase64,
                    size = 50.dp
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isMine) "${status.authorName} (My Status)" else status.authorName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = status.caption.ifBlank { "Photo update" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${formatTimestampShort(status.createdAt)} • ${remainingHours}h left • ${status.viewerUids.size} views",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (isMine) {
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete status", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun CreateStatusDialog(
    onDismiss: () -> Unit,
    onPost: (String, MediaType, String?, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var caption by remember { mutableStateOf("") }
    var selectedColor by remember { mutableStateOf(STATUS_COLORS.first()) }
    var imageBase64 by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                MediaCompression.compressImageToBase64(context, uri)
                    .onSuccess {
                        imageBase64 = it
                        errorMsg = null
                    }
                    .onFailure { errorMsg = it.localizedMessage ?: "Unable to load photo" }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New 24-Hour Status") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = it.take(500) },
                    label = { Text("Status Caption") },
                    placeholder = { Text("Share what's happening…") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("status_caption_input")
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    STATUS_COLORS.forEach { hex ->
                        val color = Color(android.graphics.Color.parseColor(hex))
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(
                                    width = if (selectedColor == hex) 3.dp else 1.dp,
                                    color = if (selectedColor == hex) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable { selectedColor = hex }
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Image, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (imageBase64 == null) "Attach Photo (Optional)" else "Photo Attached ✓")
                }

                if (!errorMsg.isNullOrBlank()) {
                    Text(errorMsg ?: "", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val type = if (!imageBase64.isNullOrBlank()) MediaType.IMAGE else MediaType.TEXT
                    onPost(caption, type, imageBase64, selectedColor)
                },
                enabled = caption.trim().isNotEmpty() || !imageBase64.isNullOrBlank(),
                modifier = Modifier.testTag("post_status_button")
            ) {
                Text("Post")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun StatusViewerDialog(
    status: StatusUpdate,
    isMine: Boolean,
    onDismiss: () -> Unit,
    onDelete: () -> Unit
) {
    val bgColor = remember(status.backgroundHex) {
        runCatching { Color(android.graphics.Color.parseColor(status.backgroundHex)) }
            .getOrDefault(Color(0xFF0E7490))
    }
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = status.mediaData) {
        value = MediaCompression.decodeBase64ToImageBitmapAsync(status.mediaData)
    }
    val decodedBitmap = bitmap

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                UserAvatar(
                    name = status.authorName,
                    avatarBase64 = status.authorAvatarBase64,
                    size = 36.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(status.authorName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = formatTimestampShort(status.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(bgColor),
                    contentAlignment = Alignment.Center
                ) {
                    if (decodedBitmap != null) {
                        Image(
                            bitmap = decodedBitmap,
                            contentDescription = status.caption,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }
                    if (status.caption.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(if (decodedBitmap != null) Alignment.BottomCenter else Alignment.Center)
                                .background(if (decodedBitmap != null) Color(0x99000000) else Color.Transparent)
                                .padding(16.dp)
                        ) {
                            Text(
                                text = status.caption,
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${status.viewerUids.size} views",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
        dismissButton = {
            if (isMine) {
                TextButton(onClick = onDelete) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    )
}
