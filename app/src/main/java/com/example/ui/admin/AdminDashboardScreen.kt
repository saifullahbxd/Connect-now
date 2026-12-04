package com.example.ui.admin

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.PublicProfile
import com.example.model.ReportStatus
import com.example.model.UiState
import com.example.model.UserReport
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatTimestampShort

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(
    currentUserId: String,
    usersState: UiState<List<PublicProfile>>,
    reportsState: UiState<List<UserReport>>,
    onBack: () -> Unit,
    onToggleSuspendUser: (targetUid: String, suspended: Boolean) -> Unit,
    onUpdateReportStatus: (reportId: String, status: ReportStatus, adminNote: String?) -> Unit
) {
    BackHandler { onBack() }
    var selectedTab by remember { mutableIntStateOf(0) }
    var userSearch by remember { mutableStateOf("") }
    var resolvingReport by remember { mutableStateOf<UserReport?>(null) }

    val usersList = (usersState as? UiState.Success)?.data.orEmpty()
    val reportsList = (reportsState as? UiState.Success)?.data.orEmpty()
    val openReportCount = reportsList.count { it.status == ReportStatus.OPEN.wire }
    val suspendedCount = usersList.count { it.suspended }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Admin Dashboard") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("admin_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricTile("Users", usersList.size.toString(), Modifier.weight(1f))
                MetricTile("Suspended", suspendedCount.toString(), Modifier.weight(1f))
                MetricTile("Open Reports", openReportCount.toString(), Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(12.dp))

            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Users (${usersList.size})") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Reports (${reportsList.size})") }
                )
            }
            Spacer(modifier = Modifier.height(12.dp))

            if (selectedTab == 0) {
                OutlinedTextField(
                    value = userSearch,
                    onValueChange = { userSearch = it },
                    placeholder = { Text("Search accounts…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))

                when (usersState) {
                    is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    is UiState.Error -> EmptyStatePanel(title = "Access denied", subtitle = usersState.message)
                    is UiState.Success -> {
                        val filtered = usersList.filter {
                            userSearch.isBlank() ||
                                it.displayName.contains(userSearch, ignoreCase = true) ||
                                it.handle.contains(userSearch, ignoreCase = true)
                        }
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 24.dp)
                        ) {
                            items(filtered, key = { it.uid }) { user ->
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        UserAvatar(
                                            name = user.displayName,
                                            avatarBase64 = user.avatarBase64,
                                            size = 44.dp,
                                            online = user.online
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(user.displayName, style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                text = "@${user.handle} • ${if (user.suspended) "SUSPENDED" else "Active"}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (user.suspended) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (user.uid != currentUserId) {
                                            OutlinedButton(
                                                onClick = { onToggleSuspendUser(user.uid, !user.suspended) },
                                                colors = ButtonDefaults.outlinedButtonColors(
                                                    contentColor = if (user.suspended) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                                )
                                            ) {
                                                Icon(
                                                    imageVector = if (user.suspended) Icons.Filled.CheckCircle else Icons.Filled.Block,
                                                    contentDescription = null
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(if (user.suspended) "Reinstate" else "Suspend")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                when (reportsState) {
                    is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    is UiState.Error -> EmptyStatePanel(title = "Access denied", subtitle = reportsState.message)
                    is UiState.Success -> {
                        if (reportsList.isEmpty()) {
                            EmptyStatePanel(
                                title = "No moderation reports",
                                subtitle = "User reports submitted from chats will appear here."
                            )
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(bottom = 24.dp)
                            ) {
                                items(reportsList, key = { it.id }) { report ->
                                    val status = ReportStatus.fromWire(report.status)
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "${report.reportedUserName} (${report.category.uppercase()})",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = status.label,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = if (status == ReportStatus.OPEN) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(report.reason, style = MaterialTheme.typography.bodyMedium)
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = "Reported by ${report.reporterName} • ${formatTimestampShort(report.createdAt)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (!report.adminNote.isNullOrBlank()) {
                                                Text(
                                                    text = "Note: ${report.adminNote}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Button(
                                                    onClick = { resolvingReport = report },
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                                ) {
                                                    Text("Review / Resolve")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    resolvingReport?.let { report ->
        var note by remember(report.id) { mutableStateOf(report.adminNote ?: "") }
        AlertDialog(
            onDismissRequest = { resolvingReport = null },
            title = { Text("Moderate Report") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Target: ${report.reportedUserName}\nReason: ${report.reason}")
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it.take(500) },
                        label = { Text("Admin Resolution Note") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    resolvingReport = null
                    onUpdateReportStatus(report.id, ReportStatus.RESOLVED, note)
                }) {
                    Text("Resolve")
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        resolvingReport = null
                        onUpdateReportStatus(report.id, ReportStatus.DISMISSED, note)
                    }) {
                        Text("Dismiss")
                    }
                    TextButton(onClick = { resolvingReport = null }) {
                        Text("Cancel")
                    }
                }
            }
        )
    }
}

@Composable
private fun MetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
